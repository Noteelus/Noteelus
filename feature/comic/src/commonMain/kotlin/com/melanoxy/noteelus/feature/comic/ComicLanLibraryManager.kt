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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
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
    private val hiddenMatcherProvider: () -> ComicHiddenMatcher? = { null },
    private val comicStateProvider: (String) -> com.melanoxy.noteelus.core.database.entities.comic.ComicReadingStateEntity? = { null },
    private val exportSemanticVectors: (suspend () -> ComicLanSemanticPayload)? = null,
    private val importSemanticVectors: (suspend (ComicLanSemanticPayload) -> Unit)? = null,
    private val clock: Clock = Clock.System,
    private val enableClientWatchdog: Boolean = false,
    private val clientWatchdogIntervalMillis: Long = 12_000L,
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
    private var connectedServerId: String? = null
    @kotlin.concurrent.Volatile
    private var manuallyDisconnected: Boolean = false
    @kotlin.concurrent.Volatile
    private var connectedPeerSeenInDiscovery: Boolean = false
    @kotlin.concurrent.Volatile
    private var lastConnectedBeaconAtMillis: Long = 0L
    private var lastBeaconTriggeredSyncSig: String = ""
    private var lastBeaconTriggeredSyncAtMillis: Long = 0L
    private var lastAutoReconnectAtMillis: Long = 0L
    private var lastAutoReconnectKey: String = ""
    @kotlin.concurrent.Volatile
    private var lastResumeRefreshAtMillis: Long = 0L
    @kotlin.concurrent.Volatile
    private var lastLocalProbeAtMillis: Long = 0L
    private val catalogRefreshMutex = Mutex()
    private val discoveryLock = Mutex()
    private var explicitDiscoveryHolders: Int = 0
    @kotlin.concurrent.Volatile
    private var discoveryListening: Boolean = false
    @kotlin.concurrent.Volatile
    private var readerActive: Boolean = false
    private var clientWatchdogJob: Job? = null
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
                    if (current is ComicLanClientState.Connected) {
                        val match = peers.firstOrNull { peer ->
                            (connectedServerId != null && peer.serverId == connectedServerId) ||
                                (current.serverName.isNotBlank() && peer.serverName.equals(current.serverName, ignoreCase = true)) ||
                                (peer.host == current.endpoint.host && peer.port == current.endpoint.port)
                        }
                        if (match != null) {
                            val now = clock.now().toEpochMilliseconds()
                            connectedPeerSeenInDiscovery = true
                            lastConnectedBeaconAtMillis = now
                            val endpointChanged = match.host != current.endpoint.host || match.port != current.endpoint.port
                            if (endpointChanged) {
                                val nextName = match.serverName.ifBlank { current.serverName }
                                val updatedEndpoint = current.endpoint.copy(
                                    host = match.host,
                                    port = match.port,
                                    serverName = nextName,
                                )
                                _clientState.value = current.copy(
                                    endpoint = updatedEndpoint,
                                    serverName = nextName,
                                )
                                val saved = _savedEndpoint.value
                                if (saved != null &&
                                    (
                                        (saved.serverName.isNotBlank() && saved.serverName.equals(nextName, ignoreCase = true)) ||
                                            (saved.host == current.endpoint.host && saved.port == current.endpoint.port)
                                        )
                                ) {
                                    _savedEndpoint.value = updatedEndpoint
                                    preferences?.saveLanClientEndpoint(updatedEndpoint)
                                }
                                refreshRemoteCatalog()
                            } else {
                                val catalogChanged = (match.catalogEtag.isNotEmpty() && match.catalogEtag != cachedRemoteEtag) ||
                                    match.itemCount != current.itemCount ||
                                    match.sourceCount != current.sourceCount
                                if (catalogChanged) {
                                    val sig = "${match.catalogEtag}|${match.itemCount}|${match.sourceCount}"
                                    if (sig != lastBeaconTriggeredSyncSig || now - lastBeaconTriggeredSyncAtMillis >= 1_000L) {
                                        lastBeaconTriggeredSyncSig = sig
                                        lastBeaconTriggeredSyncAtMillis = now
                                        refreshRemoteCatalog()
                                    }
                                }
                            }
                        } else if (connectedPeerSeenInDiscovery) {
                            connectedPeerSeenInDiscovery = false
                            refreshRemoteCatalog()
                        }
                        return@collect
                    }

                    val canAutoRetry = (current is ComicLanClientState.Disconnected && !manuallyDisconnected) ||
                        (current is ComicLanClientState.Error && current.reason == ComicLanConnectError.UNREACHABLE)
                    if (!canAutoRetry) return@collect
                    val saved = _savedEndpoint.value ?: return@collect
                    val match = peers.firstOrNull { peer ->
                        (connectedServerId != null && peer.serverId == connectedServerId) ||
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
            host.refreshHostAddress()
            val liveHost = host.state.value.host ?: st.host ?: return@startAdvertising null
            val catalog = currentCatalog()
            val count = catalog.entries.size
            val srcCount = catalog.sources.size
            if (count != st.itemCount || srcCount != st.sourceCount) {
                host.notifyCatalogUpdated(count, srcCount)
            }
            ComicLanBeacon(
                serverId = deviceIdProvider().ifBlank { "local" },
                serverName = deviceNameProvider().ifBlank { "Noteelus" },
                host = liveHost,
                port = host.state.value.port,
                itemCount = count,
                sourceCount = srcCount,
                catalogEtag = catalog.etag,
            )
        }
    }

    private fun syncDiscoveryListening() {
        if (!discovery.isSupported || !clientSupported) return
        val shouldListen = explicitDiscoveryHolders > 0 ||
            (!readerActive && (
                _clientState.value is ComicLanClientState.Connected ||
                    (_savedEndpoint.value != null && !manuallyDisconnected)
                ))
        if (shouldListen && !discoveryListening) {
            discoveryListening = true
            discovery.startListening(selfServerId = { deviceIdProvider().ifBlank { "local" } })
        } else if (!shouldListen && discoveryListening) {
            discoveryListening = false
            discovery.stopListening()
        }
    }

    private fun ensureClientWatchdogRunning() {
        if (!enableClientWatchdog || !clientSupported) return
        if (readerActive || _clientState.value !is ComicLanClientState.Connected) {
            clientWatchdogJob?.cancel()
            clientWatchdogJob = null
            return
        }
        if (clientWatchdogJob?.isActive == true) return
        clientWatchdogJob = scope.launch(IoDispatcher) {
            try {
                while (isActive && !readerActive && _clientState.value is ComicLanClientState.Connected) {
                    val interval = clientWatchdogIntervalMillis.coerceAtLeast(1_000L)
                    delay(interval)
                    if (readerActive || _clientState.value !is ComicLanClientState.Connected) break
                    val now = clock.now().toEpochMilliseconds()
                    if (now - lastConnectedBeaconAtMillis >= (interval - 2_000L).coerceAtLeast(0L)) {
                        runCatching { refreshRemoteCatalog() }
                    }
                }
            } finally {
                clientWatchdogJob = null
            }
        }
    }

    /**
     * Pauses steady-state UDP discovery listening and watchdog polling while a comic is open in
     * the reader so the tablet Wi-Fi radio can sleep between page turns.
     */
    fun setReaderActive(active: Boolean) {
        val wasActive = readerActive
        readerActive = active
        if (wasActive && !active && _clientState.value is ComicLanClientState.Connected) {
            lastConnectedBeaconAtMillis = clock.now().toEpochMilliseconds()
        }
        scope.launch(IoDispatcher) {
            discoveryLock.withLock {
                syncDiscoveryListening()
            }
        }
        ensureClientWatchdogRunning()
    }

    fun startDiscovery() {
        if (!discovery.isSupported || !clientSupported) return
        scope.launch(IoDispatcher) {
            discoveryLock.withLock {
                explicitDiscoveryHolders += 1
                syncDiscoveryListening()
            }
        }
    }

    fun stopDiscovery() {
        if (!discovery.isSupported || !clientSupported) return
        scope.launch(IoDispatcher) {
            discoveryLock.withLock {
                explicitDiscoveryHolders = (explicitDiscoveryHolders - 1).coerceAtLeast(0)
                syncDiscoveryListening()
            }
        }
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
        manuallyDisconnected = false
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
        syncDiscoveryListening()
        if (clientSupported && saved != null && !manuallyDisconnected) {
            scope.launch(IoDispatcher) {
                connectInternal(saved, persist = false, silentFailure = true)
            }
        }
    }

    suspend fun autoConnectIfSaved() {
        if (!clientSupported || manuallyDisconnected) return
        val current = _clientState.value
        if (current is ComicLanClientState.Connecting) return
        if (current is ComicLanClientState.Connected) {
            refreshRemoteCatalog()
            return
        }
        val saved = _savedEndpoint.value ?: preferences?.loadLanClientEndpoint() ?: return
        _savedEndpoint.value = saved
        syncDiscoveryListening()
        connectInternal(saved, persist = false, silentFailure = true)
    }

    suspend fun refreshOrReconnectOnResume() {
        val now = clock.now().toEpochMilliseconds()
        if (now - lastLocalProbeAtMillis >= 1_500L) {
            lastLocalProbeAtMillis = now
            runCatching { store.probeLocalSourcesAccessibility() }
        }
        if (host.state.value.isRunning) {
            host.refreshHostAddress()
            notifyLocalCatalogChanged()
        }
        if (!clientSupported || manuallyDisconnected) return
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
        scope.launch(IoDispatcher) {
            evictInaccessibleSessions()
        }
        if (!host.state.value.isRunning) return
        host.refreshHostAddress()
        val catalog = currentCatalog()
        host.notifyCatalogUpdated(catalog.entries.size, catalog.sources.size)
        discovery.notifyBeaconChanged()
    }

    fun notifyLocalCatalogChangedAsync() {
        scope.launch(IoDispatcher) {
            notifyLocalCatalogChanged()
        }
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
        manuallyDisconnected = false
        return connectInternal(endpoint, persist = true, silentFailure = false)
    }

    suspend fun reconnectSaved(): Boolean {
        val saved = _savedEndpoint.value ?: preferences?.loadLanClientEndpoint() ?: return false
        manuallyDisconnected = false
        return connectInternal(saved, persist = false, silentFailure = false)
    }

    suspend fun refreshRemoteCatalog(): Boolean = catalogRefreshMutex.withLock {
        val current = _clientState.value as? ComicLanClientState.Connected ?: return@withLock reconnectSaved()
        val etag = if (store.hasLanRemoteCatalog) cachedRemoteEtag else null
        val ok = when (val result = client.fetchCatalog(current.endpoint, ifNoneMatch = etag)) {
            is ComicLanCatalogResult.NotModified -> {
                launchRemoteSemanticSync(current.endpoint)
                true
            }
            is ComicLanCatalogResult.Updated -> {
                cachedRemoteEtag = result.payload.etag.takeIf { it.isNotBlank() }
                if (result.payload.serverId.isNotBlank()) {
                    connectedServerId = result.payload.serverId
                }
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
                connectedServerId = null
                connectedPeerSeenInDiscovery = false
                clientWatchdogJob?.cancel()
                clientWatchdogJob = null
                _clientState.value = ComicLanClientState.Error(
                    endpoint = current.endpoint,
                    reason = ComicLanConnectError.WRONG_CODE,
                    savedAvailable = _savedEndpoint.value != null,
                )
                false
            }
            ComicLanCatalogResult.Unreachable -> {
                cachedRemoteEtag = null
                connectedPeerSeenInDiscovery = false
                clientWatchdogJob?.cancel()
                clientWatchdogJob = null
                store.setLanRemoteCatalog(null)
                _clientState.value = ComicLanClientState.Error(
                    endpoint = current.endpoint,
                    reason = ComicLanConnectError.UNREACHABLE,
                    savedAvailable = _savedEndpoint.value != null,
                )
                false
            }
        }
        syncDiscoveryListening()
        ensureClientWatchdogRunning()
        ok
    }

    suspend fun disconnect(forget: Boolean = true) {
        manuallyDisconnected = true
        cachedRemoteEtag = null
        cachedRemoteSemanticEtag = null
        connectedServerId = null
        connectedPeerSeenInDiscovery = false
        lastConnectedBeaconAtMillis = 0L
        lastBeaconTriggeredSyncSig = ""
        clientWatchdogJob?.cancel()
        clientWatchdogJob = null
        store.setLanRemoteCatalog(null)
        if (forget) {
            _savedEndpoint.value = null
            preferences?.saveLanClientEndpoint(null)
        }
        _clientState.value = ComicLanClientState.Disconnected
        syncDiscoveryListening()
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
        val ok = when (val ping = client.ping(endpoint)) {
            is ComicLanPingResult.Ok -> {
                val withName = endpoint.copy(serverName = ping.info.serverName)
                val etag = if (store.hasLanRemoteCatalog) cachedRemoteEtag else null
                when (val cat = client.fetchCatalog(withName, ifNoneMatch = etag)) {
                    is ComicLanCatalogResult.Updated -> {
                        cachedRemoteEtag = cat.payload.etag.takeIf { it.isNotBlank() }
                        connectedServerId = cat.payload.serverId.ifBlank { ping.info.serverId }.takeIf { it.isNotBlank() }
                        lastConnectedBeaconAtMillis = clock.now().toEpochMilliseconds()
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
                        true
                    }
                    ComicLanCatalogResult.NotModified -> {
                        connectedServerId = ping.info.serverId.takeIf { it.isNotBlank() }
                        lastConnectedBeaconAtMillis = clock.now().toEpochMilliseconds()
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
                        true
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
                        false
                    }
                    ComicLanCatalogResult.Unreachable -> {
                        _clientState.value = ComicLanClientState.Error(
                            endpoint = withName,
                            reason = ComicLanConnectError.UNREACHABLE,
                            savedAvailable = _savedEndpoint.value != null || !persist,
                        )
                        false
                    }
                }
            }
            ComicLanPingResult.WrongCode -> {
                _clientState.value = ComicLanClientState.Error(
                    endpoint = endpoint,
                    reason = ComicLanConnectError.WRONG_CODE,
                    savedAvailable = _savedEndpoint.value != null,
                )
                false
            }
            ComicLanPingResult.RateLimited -> {
                _clientState.value = ComicLanClientState.Error(
                    endpoint = endpoint,
                    reason = ComicLanConnectError.RATE_LIMITED,
                    savedAvailable = _savedEndpoint.value != null,
                )
                false
            }
            ComicLanPingResult.Unreachable -> {
                _clientState.value = ComicLanClientState.Error(
                    endpoint = endpoint,
                    reason = ComicLanConnectError.UNREACHABLE,
                    savedAvailable = _savedEndpoint.value != null || !persist,
                )
                false
            }
        }
        syncDiscoveryListening()
        ensureClientWatchdogRunning()
        return ok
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
        val info = client.openComic(endpoint, comicKey)
        if (info == null) {
            scope.launch(IoDispatcher) {
                refreshRemoteCatalog()
            }
            return@withContext null
        }
        LanRemoteComicBookSession(
            client = client,
            endpoint = endpoint,
            comicKey = comicKey,
            info = info,
        )
    }

    fun shutdown() {
        clientWatchdogJob?.cancel()
        clientWatchdogJob = null
        store.stopDiskMonitor()
        explicitDiscoveryHolders = 0
        discoveryListening = false
        discovery.stopListening()
        discovery.stopAdvertising()
        host.stop()
        closeIdleSessions()
        client.close()
    }

    // ---- ComicLanServerProvider ----

    private fun isKeyBlockedByHidden(comicKey: String): Boolean {
        val matcher = hiddenMatcherProvider()?.takeIf { !it.isEmpty } ?: return false
        val (entry, source) = store.findAccessibleLocalEntry(comicKey) ?: return false
        return matcher.isExternalEntryHidden(entry, source.displayName, comicStateProvider(comicKey))
    }

    override fun currentCatalog(): ComicLanCatalogPayload =
        store.exportAccessibleLanCatalog(
            serverName = deviceNameProvider().ifBlank { "Noteelus" },
            serverId = deviceIdProvider().ifBlank { "local" },
            hiddenMatcher = hiddenMatcherProvider(),
            comicStateProvider = comicStateProvider,
        )

    override suspend fun currentSemanticVectors(): ComicLanSemanticPayload =
        withContext(IoDispatcher) {
            runCatching { exportSemanticVectors?.invoke() }.getOrNull() ?: ComicLanSemanticPayload()
        }

    override suspend fun embedSemanticQuery(query: String): Pair<String, ByteArray>? =
        runCatching { semanticQueryEmbedder?.invoke(query) }.getOrNull()

    override suspend fun readCoverJpeg(comicKey: String, maxWidthPx: Int): ByteArray? = withContext(IoDispatcher) {
        if (isKeyBlockedByHidden(comicKey)) return@withContext null
        val (entry, _) = store.findAccessibleLocalEntry(comicKey) ?: return@withContext null
        storage.readComicCoverBytes(comicKey)?.let { return@withContext it }
        val existingPath = store.getOrCacheCoverPath(entry, maxWidthPx) ?: return@withContext null
        runCatching { storage.readFile(existingPath) }.getOrNull()
    }

    override suspend fun openComicInfo(comicKey: String): ComicLanOpenResponse? = withContext(IoDispatcher) {
        if (isKeyBlockedByHidden(comicKey)) return@withContext null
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
        if (isKeyBlockedByHidden(comicKey)) return@withContext null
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
                evictSessionAsync(comicKey)
                scope.launch(IoDispatcher) { runCatching { store.probeLocalSourcesAccessibility() } }
                null
            } ?: run {
                if (store.findAccessibleLocalEntry(comicKey) == null) {
                    evictSessionAsync(comicKey)
                }
                return@withLock null
            }
            val jpeg = encodeComicBitmapToJpeg(img.picture, normalizedCrop = null, quality = 88) ?: return@withLock null
            "image/jpeg" to jpeg
        }
    }

    override suspend fun probeComicPageDimensions(
        comicKey: String,
        pageIndex: Int,
    ): Pair<Int, Int>? = withContext(IoDispatcher) {
        if (isKeyBlockedByHidden(comicKey)) return@withContext null
        val cached = getOrOpenServerSession(comicKey) ?: return@withContext null
        cached.opMutex.withLock {
            cached.lastUsedAtMillis = clock.now().toEpochMilliseconds()
            val s = cached.session
            if (pageIndex < 0 || pageIndex >= s.pageCount) return@withLock null
            val result = try {
                s.probePageDimensions(pageIndex)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                evictSessionAsync(comicKey)
                scope.launch(IoDispatcher) { runCatching { store.probeLocalSourcesAccessibility() } }
                null
            }
            if (result == null && store.findAccessibleLocalEntry(comicKey) == null) {
                evictSessionAsync(comicKey)
            }
            result
        }
    }

    override suspend fun listComicTranslations(comicKey: String): List<String> {
        if (isKeyBlockedByHidden(comicKey)) return emptyList()
        return com.melanoxy.noteelus.data.comictranslation.ComicTranslationBridge.readOnlyStore
            ?.listLanguages(comicKey).orEmpty()
    }

    override suspend fun readTranslationManifestJson(comicKey: String, lang: String): ByteArray? {
        if (isKeyBlockedByHidden(comicKey)) return null
        return com.melanoxy.noteelus.data.comictranslation.ComicTranslationBridge.readOnlyStore
            ?.readRawManifestJson(comicKey, lang)
    }

    override suspend fun readTranslationPageJson(comicKey: String, lang: String, pageIndex: Int): ByteArray? {
        if (isKeyBlockedByHidden(comicKey)) return null
        return com.melanoxy.noteelus.data.comictranslation.ComicTranslationBridge.readOnlyStore
            ?.readRawPageJson(comicKey, lang, pageIndex)
    }

    override suspend fun readTranslationPatchPng(comicKey: String, lang: String, patchName: String): ByteArray? {
        if (isKeyBlockedByHidden(comicKey)) return null
        return com.melanoxy.noteelus.data.comictranslation.ComicTranslationBridge.readOnlyStore
            ?.readPatch(comicKey, lang, patchName)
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

    private fun evictSessionAsync(comicKey: String) {
        scope.launch(IoDispatcher) {
            sessionsMutex.withLock {
                openSessions.remove(comicKey)?.let { removed ->
                    runCatching { removed.session.close() }
                }
            }
        }
    }

    private suspend fun evictInaccessibleSessions() {
        val toClose = sessionsMutex.withLock {
            val staleKeys = openSessions.keys.filter { store.findAccessibleLocalEntry(it) == null }
            staleKeys.mapNotNull { openSessions.remove(it) }
        }
        for (entry in toClose) {
            runCatching { entry.session.close() }
        }
    }

    private suspend fun getOrOpenServerSession(comicKey: String): CachedServerSession? {
        val keyMutex = sessionsMutex.withLock {
            evictExpiredLocked()
            val existing = openSessions[comicKey]
            if (existing != null) {
                if (store.findAccessibleLocalEntry(comicKey) != null) {
                    existing.lastUsedAtMillis = clock.now().toEpochMilliseconds()
                    return existing
                } else {
                    openSessions.remove(comicKey)
                    runCatching { existing.session.close() }
                    return null
                }
            }
            sessionKeyMutexes.getOrPut(comicKey) { Mutex() }
        }
        return keyMutex.withLock {
            sessionsMutex.withLock {
                val existing = openSessions[comicKey]
                if (existing != null) {
                    if (store.findAccessibleLocalEntry(comicKey) != null) {
                        existing.lastUsedAtMillis = clock.now().toEpochMilliseconds()
                        return@withLock existing
                    } else {
                        openSessions.remove(comicKey)
                        runCatching { existing.session.close() }
                        return@withLock null
                    }
                }
            }
            val (entry, source) = store.findAccessibleLocalEntry(comicKey) ?: return@withLock null
            val opened = try {
                access.openComicSession(entry.toFileEntry(), source, opener)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                null
            }
            if (opened == null) {
                scope.launch(IoDispatcher) {
                    runCatching { store.probeLocalSourcesAccessibility() }
                }
                return@withLock null
            }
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
