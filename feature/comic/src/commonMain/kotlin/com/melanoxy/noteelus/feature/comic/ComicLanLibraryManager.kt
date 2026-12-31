package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.common.IoDispatcher
import com.melanoxy.noteelus.core.platform.ComicBookMetadata
import com.melanoxy.noteelus.core.platform.ComicBookOpener
import com.melanoxy.noteelus.core.platform.ComicBookSession
import com.melanoxy.noteelus.core.platform.ComicExternalFolderAccess
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.ComicMangaMode
import com.melanoxy.noteelus.core.platform.ComicPageEntry
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.platform.ComicPageType
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.decodeComicImageBitmap
import com.melanoxy.noteelus.core.platform.encodeComicBitmapToJpeg
import com.melanoxy.noteelus.data.lan.COMIC_LAN_DEFAULT_PORT
import com.melanoxy.noteelus.data.lan.ComicLanBeacon
import com.melanoxy.noteelus.data.lan.ComicLanCatalogPayload
import com.melanoxy.noteelus.data.lan.ComicLanCatalogResult
import com.melanoxy.noteelus.data.lan.ComicLanClient
import com.melanoxy.noteelus.data.lan.ComicLanDiscovery
import com.melanoxy.noteelus.data.lan.ComicLanEndpoint
import com.melanoxy.noteelus.data.lan.ComicLanHost
import com.melanoxy.noteelus.data.lan.ComicLanMetadataDto
import com.melanoxy.noteelus.data.lan.ComicLanOpenResponse
import com.melanoxy.noteelus.data.lan.ComicLanPageDto
import com.melanoxy.noteelus.data.lan.ComicLanPingResult
import com.melanoxy.noteelus.data.lan.ComicLanSemanticPayload
import com.melanoxy.noteelus.data.lan.ComicLanSemanticResult
import com.melanoxy.noteelus.data.lan.ComicLanServerProvider
import com.melanoxy.noteelus.data.lan.ComicLanServerState
import com.melanoxy.noteelus.data.lan.DiscoveredComicLanServer
import com.melanoxy.noteelus.data.lan.UnavailableComicLanDiscovery
import com.melanoxy.noteelus.data.lan.generateComicLanAccessCode
import com.melanoxy.noteelus.data.lan.parseComicLanHostPort
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.time.Clock

private const val MAX_OPEN_LAN_SESSIONS = 4
private const val LAN_SESSION_IDLE_MS = 5 * 60 * 1000L
private const val MAX_RAW_PAGE_BYTES = 6 * 1024 * 1024
private const val LAN_COVER_FETCH_PARALLELISM = 6

enum class ComicLanConnectError {
    INVALID_ADDRESS,
    WRONG_CODE,
    RATE_LIMITED,
    UNREACHABLE,
}

sealed interface ComicLanClientState {
    data object Disconnected : ComicLanClientState
    data class Connecting(val endpoint: ComicLanEndpoint) : ComicLanClientState
    data class Connected(
        val endpoint: ComicLanEndpoint,
        val serverName: String,
        val itemCount: Int,
        val sourceCount: Int,
    ) : ComicLanClientState
    data class Error(
        val endpoint: ComicLanEndpoint?,
        val reason: ComicLanConnectError,
        val savedAvailable: Boolean = false,
    ) : ComicLanClientState
}

/**
 * Coordinates both sides of LAN Comic Library distribution:
 * - **Host**: serves this device's accessible external comic folders over local Wi-Fi/Ethernet,
 *   caching up to [MAX_OPEN_LAN_SESSIONS] open archives so page turns from an iPad/tablet are instant.
 * - **Client**: connects to a peer Noteelus host (e.g. a Mac with the hard drive plugged in),
 *   publishes its catalog into [ComicExternalLibraryStore], caches covers locally, and opens
 *   streaming [ComicBookSession]s over HTTP.
 */
class ComicLanLibraryManager(
    private val store: ComicExternalLibraryStore,
    private val access: ComicExternalFolderAccess,
    private val opener: ComicBookOpener,
    private val storage: FileStorageManager,
    private val host: ComicLanHost,
    private val client: ComicLanClient,
    private val discovery: ComicLanDiscovery = UnavailableComicLanDiscovery,
    private val preferences: ComicReaderPreferences?,
    private val scope: CoroutineScope,
    private val deviceNameProvider: () -> String = { "Noteelus" },
    private val deviceIdProvider: () -> String = { "local" },
    private val exportSemanticVectors: (suspend () -> ComicLanSemanticPayload)? = null,
    private val importSemanticVectors: (suspend (ComicLanSemanticPayload) -> Unit)? = null,
    private val clock: Clock = Clock.System,
) : ComicLanServerProvider {

    @kotlin.concurrent.Volatile
    var semanticQueryEmbedder: (suspend (String) -> Pair<String, ByteArray>?)? = null

    val hostSupported: Boolean get() = host.isSupported && access.isSupported
    val clientSupported: Boolean get() = client.isSupported
    val serverState: StateFlow<ComicLanServerState> get() = host.state
    val discoveredServers: StateFlow<List<DiscoveredComicLanServer>> get() = discovery.discoveredServers

    private val _clientState = MutableStateFlow<ComicLanClientState>(ComicLanClientState.Disconnected)
    val clientState: StateFlow<ComicLanClientState> = _clientState.asStateFlow()

    private val _savedEndpoint = MutableStateFlow<ComicLanEndpoint?>(preferences?.loadLanClientEndpoint())
    val savedEndpoint: StateFlow<ComicLanEndpoint?> = _savedEndpoint.asStateFlow()

    private var cachedRemoteEtag: String? = null
    private var cachedRemoteSemanticEtag: String? = null
    private var lastAutoReconnectAtMillis: Long = 0L
    private var lastAutoReconnectKey: String = ""
    @kotlin.concurrent.Volatile
    private var lastResumeRefreshAtMillis: Long = 0L
    private val coverFetchSemaphore = Semaphore(LAN_COVER_FETCH_PARALLELISM)
    private val sessionsMutex = Mutex()
    private val sessionKeyMutexes = HashMap<String, Mutex>()

    private data class CachedServerSession(
        val key: String,
        val session: ComicBookSession,
        val format: ComicFormat,
        var lastUsedAtMillis: Long,
        val opMutex: Mutex = Mutex(),
    )

    private val openSessions = LinkedHashMap<String, CachedServerSession>()

    init {
        if (discovery.isSupported && clientSupported) {
            scope.launch(IoDispatcher) {
                discovery.discoveredServers.collect { peers ->
                    val current = _clientState.value
                    val canAutoRetry = current is ComicLanClientState.Disconnected ||
                        (current is ComicLanClientState.Error && current.reason == ComicLanConnectError.UNREACHABLE)
                    if (!canAutoRetry) return@collect
                    val saved = _savedEndpoint.value ?: return@collect
                    val match = peers.firstOrNull { peer ->
                        (saved.serverName.isNotBlank() && peer.serverName.equals(saved.serverName, ignoreCase = true)) ||
                            (saved.serverName.isBlank() && peer.host == saved.host)
                    } ?: return@collect
                    val targetKey = "${match.host}:${match.port}"
                    val now = clock.now().toEpochMilliseconds()
                    val endpointChanged = match.host != saved.host || match.port != saved.port
                    if (!endpointChanged && targetKey == lastAutoReconnectKey && now - lastAutoReconnectAtMillis < 10_000L) {
                        return@collect
                    }
                    lastAutoReconnectKey = targetKey
                    lastAutoReconnectAtMillis = now
                    val updated = saved.copy(host = match.host, port = match.port, serverName = match.serverName)
                    val shouldPersist = endpointChanged || match.serverName != saved.serverName
                    connectInternal(updated, persist = shouldPersist, silentFailure = true)
                }
            }
        }
    }

    private fun startBeaconAdvertising() {
        if (!discovery.isSupported) return
        discovery.startAdvertising {
            val st = host.state.value
            if (!st.isRunning) return@startAdvertising null
            ComicLanBeacon(
                serverId = deviceIdProvider().ifBlank { "local" },
                serverName = deviceNameProvider().ifBlank { "Noteelus" },
                host = st.host ?: return@startAdvertising null,
                port = st.port,
                itemCount = st.itemCount,
                sourceCount = st.sourceCount,
            )
        }
    }

    fun startDiscovery() {
        if (!discovery.isSupported || !clientSupported) return
        discovery.startListening(selfServerId = { deviceIdProvider().ifBlank { "local" } })
    }

    fun stopDiscovery() {
        discovery.stopListening()
    }

    suspend fun connectToDiscovered(server: DiscoveredComicLanServer, accessCode: String): Boolean {
        if (!clientSupported) return false
        val cleanCode = accessCode.trim()
        if (cleanCode.isEmpty()) return false
        val endpoint = ComicLanEndpoint(
            host = server.host,
            port = server.port,
            accessCode = cleanCode,
            serverName = server.serverName,
        )
        return connectInternal(endpoint, persist = true, silentFailure = false)
    }

    suspend fun startFromPreferences() {
        if (hostSupported && preferences?.loadLanServerEnabled() == true) {
            store.loadCached()
            val code = preferences.loadOrCreateLanAccessCode()
            if (host.start(COMIC_LAN_DEFAULT_PORT, code, this)) {
                startBeaconAdvertising()
            }
        }
        val saved = preferences?.loadLanClientEndpoint()
        _savedEndpoint.value = saved
        if (clientSupported && saved != null) {
            scope.launch(IoDispatcher) {
                connectInternal(saved, persist = false, silentFailure = true)
            }
        }
    }

    suspend fun autoConnectIfSaved() {
        if (!clientSupported) return
        val current = _clientState.value
        if (current is ComicLanClientState.Connecting) return
        if (current is ComicLanClientState.Connected) {
            refreshRemoteCatalog()
            return
        }
        val saved = _savedEndpoint.value ?: preferences?.loadLanClientEndpoint() ?: return
        _savedEndpoint.value = saved
        connectInternal(saved, persist = false, silentFailure = true)
    }

    suspend fun refreshOrReconnectOnResume() {
        if (!clientSupported) return
        val now = clock.now().toEpochMilliseconds()
        if (now - lastResumeRefreshAtMillis < 5_000L) return
        lastResumeRefreshAtMillis = now
        autoConnectIfSaved()
    }

    suspend fun setServerEnabled(enabled: Boolean): Boolean {
        if (!hostSupported) return false
        preferences?.saveLanServerEnabled(enabled)
        return if (enabled) {
            store.loadCached()
            val code = preferences?.loadOrCreateLanAccessCode() ?: generateComicLanAccessCode()
            val ok = host.start(COMIC_LAN_DEFAULT_PORT, code, this)
            if (ok) startBeaconAdvertising()
            ok
        } else {
            discovery.stopAdvertising()
            host.stop()
            true
        }
    }

    fun regenerateAccessCode(): String {
        val code = generateComicLanAccessCode()
        preferences?.saveLanAccessCode(code)
        host.updateAccessCode(code)
        return code
    }

    fun notifyLocalCatalogChanged() {
        if (!host.state.value.isRunning) return
        val catalog = currentCatalog()
        host.notifyCatalogUpdated(catalog.entries.size, catalog.sources.size)
        discovery.notifyBeaconChanged()
    }

    suspend fun connect(hostPortRaw: String, accessCode: String): Boolean {
        if (!clientSupported) return false
        val parsed = parseComicLanHostPort(hostPortRaw, COMIC_LAN_DEFAULT_PORT)
        val cleanCode = accessCode.trim()
        if (parsed == null || cleanCode.isEmpty()) {
            _clientState.value = ComicLanClientState.Error(
                endpoint = null,
                reason = ComicLanConnectError.INVALID_ADDRESS,
                savedAvailable = _savedEndpoint.value != null,
            )
            return false
        }
        val endpoint = ComicLanEndpoint(
            host = parsed.first,
            port = parsed.second,
            accessCode = cleanCode,
        )
        return connectInternal(endpoint, persist = true, silentFailure = false)
    }

    suspend fun reconnectSaved(): Boolean {
        val saved = _savedEndpoint.value ?: preferences?.loadLanClientEndpoint() ?: return false
        return connectInternal(saved, persist = false, silentFailure = false)
    }

    suspend fun refreshRemoteCatalog(): Boolean {
        val current = _clientState.value as? ComicLanClientState.Connected ?: return reconnectSaved()
        val etag = if (store.hasLanRemoteCatalog) cachedRemoteEtag else null
        return when (val result = client.fetchCatalog(current.endpoint, ifNoneMatch = etag)) {
            is ComicLanCatalogResult.NotModified -> {
                launchRemoteSemanticSync(current.endpoint)
                true
            }
            is ComicLanCatalogResult.Updated -> {
                cachedRemoteEtag = result.payload.etag.takeIf { it.isNotBlank() }
                store.setLanRemoteCatalog(result.payload)
                _clientState.value = ComicLanClientState.Connected(
                    endpoint = current.endpoint.copy(serverName = result.payload.serverName),
                    serverName = result.payload.serverName,
                    itemCount = result.payload.entries.size,
                    sourceCount = result.payload.sources.size,
                )
                launchRemoteSemanticSync(current.endpoint)
                true
            }
            ComicLanCatalogResult.WrongCode -> {
                store.setLanRemoteCatalog(null)
                cachedRemoteEtag = null
                _clientState.value = ComicLanClientState.Error(
                    endpoint = current.endpoint,
                    reason = ComicLanConnectError.WRONG_CODE,
                    savedAvailable = _savedEndpoint.value != null,
                )
                false
            }
            ComicLanCatalogResult.Unreachable -> {
                cachedRemoteEtag = null
                store.setLanRemoteCatalog(null)
                _clientState.value = ComicLanClientState.Error(
                    endpoint = current.endpoint,
                    reason = ComicLanConnectError.UNREACHABLE,
                    savedAvailable = _savedEndpoint.value != null,
                )
                false
            }
        }
    }

    suspend fun disconnect(forget: Boolean = true) {
        cachedRemoteEtag = null
        cachedRemoteSemanticEtag = null
        store.setLanRemoteCatalog(null)
        if (forget) {
            _savedEndpoint.value = null
            preferences?.saveLanClientEndpoint(null)
        }
        _clientState.value = ComicLanClientState.Disconnected
    }

    private fun launchRemoteSemanticSync(endpoint: ComicLanEndpoint) {
        val importer = importSemanticVectors ?: return
        scope.launch(IoDispatcher) {
            when (val result = client.fetchSemanticVectors(endpoint, ifNoneMatch = cachedRemoteSemanticEtag)) {
                is ComicLanSemanticResult.Updated -> {
                    cachedRemoteSemanticEtag = result.payload.etag.takeIf { it.isNotBlank() }
                    runCatching { importer(result.payload) }
                }
                else -> Unit
            }
        }
    }

    suspend fun requestRemoteQueryEmbedding(query: String): Pair<String, ByteArray>? {
        val connected = _clientState.value as? ComicLanClientState.Connected ?: return null
        return client.embedSemanticQuery(connected.endpoint, query)
    }

    private suspend fun connectInternal(
        endpoint: ComicLanEndpoint,
        persist: Boolean,
        silentFailure: Boolean,
    ): Boolean {
        _clientState.value = ComicLanClientState.Connecting(endpoint)
        when (val ping = client.ping(endpoint)) {
            is ComicLanPingResult.Ok -> {
                val withName = endpoint.copy(serverName = ping.info.serverName)
                val etag = if (store.hasLanRemoteCatalog) cachedRemoteEtag else null
                when (val cat = client.fetchCatalog(withName, ifNoneMatch = etag)) {
                    is ComicLanCatalogResult.Updated -> {
                        cachedRemoteEtag = cat.payload.etag.takeIf { it.isNotBlank() }
                        store.setLanRemoteCatalog(cat.payload)
                        if (persist) {
                            _savedEndpoint.value = withName
                            preferences?.saveLanClientEndpoint(withName)
                        }
                        _clientState.value = ComicLanClientState.Connected(
                            endpoint = withName,
                            serverName = cat.payload.serverName.ifBlank { ping.info.serverName },
                            itemCount = cat.payload.entries.size,
                            sourceCount = cat.payload.sources.size,
                        )
                        launchRemoteSemanticSync(withName)
                        return true
                    }
                    ComicLanCatalogResult.NotModified -> {
                        if (persist) {
                            _savedEndpoint.value = withName
                            preferences?.saveLanClientEndpoint(withName)
                        }
                        _clientState.value = ComicLanClientState.Connected(
                            endpoint = withName,
                            serverName = ping.info.serverName,
                            itemCount = ping.info.itemCount,
                            sourceCount = ping.info.sourceCount,
                        )
                        launchRemoteSemanticSync(withName)
                        return true
                    }
                    ComicLanCatalogResult.WrongCode -> {
                        if (!silentFailure) {
                            _clientState.value = ComicLanClientState.Error(
                                endpoint = withName,
                                reason = ComicLanConnectError.WRONG_CODE,
                                savedAvailable = _savedEndpoint.value != null,
                            )
                        } else {
                            _clientState.value = ComicLanClientState.Error(
                                endpoint = withName,
                                reason = ComicLanConnectError.WRONG_CODE,
                                savedAvailable = true,
                            )
                        }
                        return false
                    }
                    ComicLanCatalogResult.Unreachable -> {
                        _clientState.value = ComicLanClientState.Error(
                            endpoint = withName,
                            reason = ComicLanConnectError.UNREACHABLE,
                            savedAvailable = _savedEndpoint.value != null || !persist,
                        )
                        return false
                    }
                }
            }
            ComicLanPingResult.WrongCode -> {
                _clientState.value = ComicLanClientState.Error(
                    endpoint = endpoint,
                    reason = ComicLanConnectError.WRONG_CODE,
                    savedAvailable = _savedEndpoint.value != null,
                )
                return false
            }
            ComicLanPingResult.RateLimited -> {
                _clientState.value = ComicLanClientState.Error(
                    endpoint = endpoint,
                    reason = ComicLanConnectError.RATE_LIMITED,
                    savedAvailable = _savedEndpoint.value != null,
                )
                return false
            }
            ComicLanPingResult.Unreachable -> {
                _clientState.value = ComicLanClientState.Error(
                    endpoint = endpoint,
                    reason = ComicLanConnectError.UNREACHABLE,
                    savedAvailable = _savedEndpoint.value != null || !persist,
                )
                return false
            }
        }
    }

    suspend fun fetchAndDecodeCover(comicKey: String, maxWidthPx: Int = 320): ComicPageImage? = withContext(IoDispatcher) {
        val coverCache = store.coverMemoryCache
        val knownPath = store.coverPaths.value[comicKey]
        coverCache.getIfSufficient(comicKey, maxWidthPx, knownPath)?.let { return@withContext it }

        val targetWidth = if (maxWidthPx <= 0) 0 else coverWidthBucket(maxWidthPx)
        coverCache.getOrLoadCoverWithSourcePath(
            storedName = comicKey,
            requestedWidthPx = maxWidthPx,
            sourcePath = knownPath,
            loaderWidthPx = targetWidth,
        ) { loadWidth ->
            val diskBytes = runCatching { storage.readComicCoverBytes(comicKey) }.getOrNull()
            if (diskBytes != null) {
                val diskPath = storage.comicCoverPathOf(comicKey)
                store.registerCachedCoverPath(comicKey, diskPath)
                val img = decodeComicImageBitmap(diskBytes, loadWidth) ?: return@getOrLoadCoverWithSourcePath null
                return@getOrLoadCoverWithSourcePath img to diskPath
            }
            val endpoint = (_clientState.value as? ComicLanClientState.Connected)?.endpoint
                ?: return@getOrLoadCoverWithSourcePath null
            coverFetchSemaphore.withPermit {
                val recheckBytes = runCatching { storage.readComicCoverBytes(comicKey) }.getOrNull()
                if (recheckBytes != null) {
                    val diskPath = storage.comicCoverPathOf(comicKey)
                    store.registerCachedCoverPath(comicKey, diskPath)
                    val img = decodeComicImageBitmap(recheckBytes, loadWidth) ?: return@withPermit null
                    return@withPermit img to diskPath
                }
                val bytes = client.fetchCoverJpeg(endpoint, comicKey, loadWidth) ?: return@withPermit null
                val saved = runCatching { storage.saveComicCover(comicKey, bytes) }.getOrNull() ?: return@withPermit null
                store.registerCachedCoverPath(comicKey, saved)
                val img = decodeComicImageBitmap(bytes, loadWidth) ?: return@withPermit null
                img to saved
            }
        }
    }

    suspend fun fetchAndCacheCover(comicKey: String, maxWidthPx: Int = 320): String? = withContext(IoDispatcher) {
        if (runCatching { storage.comicCoverExists(comicKey) }.getOrDefault(false)) {
            val path = storage.comicCoverPathOf(comicKey)
            store.registerCachedCoverPath(comicKey, path)
            return@withContext path
        }
        val endpoint = (_clientState.value as? ComicLanClientState.Connected)?.endpoint ?: return@withContext null
        coverFetchSemaphore.withPermit {
            if (runCatching { storage.comicCoverExists(comicKey) }.getOrDefault(false)) {
                val path = storage.comicCoverPathOf(comicKey)
                store.registerCachedCoverPath(comicKey, path)
                return@withPermit path
            }
            val bytes = client.fetchCoverJpeg(endpoint, comicKey, maxWidthPx) ?: return@withPermit null
            val saved = runCatching { storage.saveComicCover(comicKey, bytes) }.getOrNull() ?: return@withPermit null
            store.registerCachedCoverPath(comicKey, saved)
            saved
        }
    }

    suspend fun openRemoteSession(comicKey: String): ComicBookSession? = withContext(IoDispatcher) {
        val endpoint = (_clientState.value as? ComicLanClientState.Connected)?.endpoint ?: return@withContext null
        val info = client.openComic(endpoint, comicKey) ?: return@withContext null
        LanRemoteComicBookSession(
            client = client,
            endpoint = endpoint,
            comicKey = comicKey,
            info = info,
        )
    }

    fun shutdown() {
        discovery.stopListening()
        discovery.stopAdvertising()
        host.stop()
        closeIdleSessions()
        client.close()
    }

    // ---- ComicLanServerProvider ----

    override fun currentCatalog(): ComicLanCatalogPayload =
        store.exportAccessibleLanCatalog(
            serverName = deviceNameProvider().ifBlank { "Noteelus" },
            serverId = deviceIdProvider().ifBlank { "local" },
        )

    override suspend fun currentSemanticVectors(): ComicLanSemanticPayload =
        withContext(IoDispatcher) {
            runCatching { exportSemanticVectors?.invoke() }.getOrNull() ?: ComicLanSemanticPayload()
        }

    override suspend fun embedSemanticQuery(query: String): Pair<String, ByteArray>? =
        runCatching { semanticQueryEmbedder?.invoke(query) }.getOrNull()

    override suspend fun readCoverJpeg(comicKey: String, maxWidthPx: Int): ByteArray? = withContext(IoDispatcher) {
        val (entry, _) = store.findAccessibleLocalEntry(comicKey) ?: return@withContext null
        storage.readComicCoverBytes(comicKey)?.let { return@withContext it }
        val existingPath = store.getOrCacheCoverPath(entry, maxWidthPx) ?: return@withContext null
        runCatching { storage.readFile(existingPath) }.getOrNull()
    }

    override suspend fun openComicInfo(comicKey: String): ComicLanOpenResponse? = withContext(IoDispatcher) {
        val cached = getOrOpenServerSession(comicKey) ?: return@withContext null
        cached.opMutex.withLock {
            cached.lastUsedAtMillis = clock.now().toEpochMilliseconds()
            val s = cached.session
            ComicLanOpenResponse(
                formatName = s.format.name,
                pageCount = s.pageCount,
                pages = s.pages.map { p ->
                    ComicLanPageDto(
                        index = p.index,
                        entryName = p.entryName,
                        pageType = p.pageType.name,
                        isDoublePage = p.isDoublePage,
                        imageWidth = p.imageWidth,
                        imageHeight = p.imageHeight,
                    )
                },
                metadata = s.metadata?.toLanDto(),
            )
        }
    }

    override suspend fun renderComicPageBytes(
        comicKey: String,
        pageIndex: Int,
        maxWidthPx: Int,
    ): Pair<String, ByteArray>? = withContext(IoDispatcher) {
        val cached = getOrOpenServerSession(comicKey) ?: return@withContext null
        cached.opMutex.withLock {
            cached.lastUsedAtMillis = clock.now().toEpochMilliseconds()
            val s = cached.session
            if (pageIndex < 0 || pageIndex >= s.pageCount) return@withLock null

            // Prefer lossless original bytes for native archives at high/full width
            if (cached.format.isNativeComicArchive && (maxWidthPx <= 0 || maxWidthPx >= 1800)) {
                val raw = runCatching { s.readPageBytes(pageIndex) }.getOrNull()
                if (raw != null && raw.size in 32..MAX_RAW_PAGE_BYTES) {
                    val mime = sniffImageMime(raw)
                    if (mime != null) return@withLock mime to raw
                }
            }

            val targetWidth = if (maxWidthPx <= 0) 1800 else maxWidthPx
            val img = try {
                s.renderPage(pageIndex, targetWidth)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                null
            } ?: return@withLock null
            val jpeg = encodeComicBitmapToJpeg(img.picture, normalizedCrop = null, quality = 88) ?: return@withLock null
            "image/jpeg" to jpeg
        }
    }

    override suspend fun probeComicPageDimensions(
        comicKey: String,
        pageIndex: Int,
    ): Pair<Int, Int>? = withContext(IoDispatcher) {
        val cached = getOrOpenServerSession(comicKey) ?: return@withContext null
        cached.opMutex.withLock {
            cached.lastUsedAtMillis = clock.now().toEpochMilliseconds()
            val s = cached.session
            if (pageIndex < 0 || pageIndex >= s.pageCount) return@withLock null
            runCatching { s.probePageDimensions(pageIndex) }.getOrNull()
        }
    }

    override fun closeIdleSessions() {
        scope.launch(IoDispatcher) {
            sessionsMutex.withLock {
                for (entry in openSessions.values) {
                    runCatching { entry.session.close() }
                }
                openSessions.clear()
            }
        }
    }

    private suspend fun getOrOpenServerSession(comicKey: String): CachedServerSession? {
        val keyMutex = sessionsMutex.withLock {
            evictExpiredLocked()
            openSessions[comicKey]?.let {
                it.lastUsedAtMillis = clock.now().toEpochMilliseconds()
                return it
            }
            sessionKeyMutexes.getOrPut(comicKey) { Mutex() }
        }
        return keyMutex.withLock {
            sessionsMutex.withLock {
                openSessions[comicKey]?.let {
                    it.lastUsedAtMillis = clock.now().toEpochMilliseconds()
                    return@withLock it
                }
            }
            val (entry, source) = store.findAccessibleLocalEntry(comicKey) ?: return@withLock null
            val opened = try {
                access.openComicSession(entry.toFileEntry(), source, opener)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                null
            } ?: return@withLock null
            val cached = CachedServerSession(
                key = comicKey,
                session = opened,
                format = entry.format,
                lastUsedAtMillis = clock.now().toEpochMilliseconds(),
            )
            sessionsMutex.withLock {
                while (openSessions.size >= MAX_OPEN_LAN_SESSIONS) {
                    val eldestKey = openSessions.entries.minByOrNull { it.value.lastUsedAtMillis }?.key ?: break
                    val removed = openSessions.remove(eldestKey)
                    if (removed != null) runCatching { removed.session.close() }
                }
                openSessions[comicKey] = cached
            }
            cached
        }
    }

    private fun evictExpiredLocked() {
        val cutoff = clock.now().toEpochMilliseconds() - LAN_SESSION_IDLE_MS
        val expired = openSessions.entries.filter { it.value.lastUsedAtMillis < cutoff }.map { it.key }
        for (k in expired) {
            val removed = openSessions.remove(k)
            if (removed != null) runCatching { removed.session.close() }
        }
    }
}

private class LanRemoteComicBookSession(
    private val client: ComicLanClient,
    private val endpoint: ComicLanEndpoint,
    private val comicKey: String,
    info: ComicLanOpenResponse,
) : ComicBookSession {
    override val format: ComicFormat =
        runCatching { ComicFormat.valueOf(info.formatName) }.getOrDefault(ComicFormat.CBZ)
    override val pageCount: Int = info.pageCount
    override val pages: List<ComicPageEntry> = info.pages.map { p ->
        ComicPageEntry(
            index = p.index,
            entryName = p.entryName,
            pageType = runCatching { ComicPageType.valueOf(p.pageType) }.getOrDefault(ComicPageType.STORY),
            isDoublePage = p.isDoublePage,
            imageWidth = p.imageWidth,
            imageHeight = p.imageHeight,
        )
    }
    override val metadata: ComicBookMetadata? = info.metadata?.toModel()

    override suspend fun readPageBytes(pageIndex: Int): ByteArray? =
        client.fetchPageBytes(endpoint, comicKey, pageIndex, maxWidthPx = 0)

    override suspend fun renderPage(pageIndex: Int, maxWidthPx: Int): ComicPageImage? {
        val bytes = client.fetchPageBytes(endpoint, comicKey, pageIndex, maxWidthPx) ?: return null
        return decodeComicImageBitmap(bytes, maxWidthPx)
    }

    override suspend fun probePageDimensions(pageIndex: Int): Pair<Int, Int>? =
        client.probePageDimensions(endpoint, comicKey, pageIndex)

    override fun close() = Unit
}

private fun sniffImageMime(bytes: ByteArray): String? {
    if (bytes.size < 12) return null
    // JPEG: FF D8 FF
    if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) {
        return "image/jpeg"
    }
    // PNG: 89 50 4E 47
    if (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()) {
        return "image/png"
    }
    // WebP: RIFF....WEBP
    if (bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
        bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() && bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
    ) {
        return "image/webp"
    }
    return null
}

private fun ComicBookMetadata.toLanDto(): ComicLanMetadataDto = ComicLanMetadataDto(
    title = title,
    series = series,
    number = number,
    volume = volume,
    count = count,
    summary = summary,
    writer = writer,
    penciller = penciller,
    inker = inker,
    colorist = colorist,
    publisher = publisher,
    year = year,
    genre = genre,
    languageIso = languageIso,
    manga = manga.name,
    pageCount = pageCount,
)

private fun ComicLanMetadataDto.toModel(): ComicBookMetadata = ComicBookMetadata(
    title = title,
    series = series,
    number = number,
    volume = volume,
    count = count,
    summary = summary,
    writer = writer,
    penciller = penciller,
    inker = inker,
    colorist = colorist,
    publisher = publisher,
    year = year,
    genre = genre,
    languageIso = languageIso,
    manga = runCatching { ComicMangaMode.valueOf(manga) }.getOrDefault(ComicMangaMode.UNKNOWN),
    pageCount = pageCount,
)
