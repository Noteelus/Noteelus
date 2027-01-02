package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.common.IoDispatcher
import com.melanoxy.noteelus.core.crypto.sha256Hex
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.platform.CONTENT_FINGERPRINT_KEY_PREFIX
import com.melanoxy.noteelus.core.platform.EXTERNAL_COMIC_KEY_PREFIX
import com.melanoxy.noteelus.core.platform.MAX_PORTABLE_INDEX_BYTES
import com.melanoxy.noteelus.core.platform.ComicBookMetadata
import com.melanoxy.noteelus.core.platform.ComicBookOpener
import com.melanoxy.noteelus.core.platform.ComicExternalFileEntry
import com.melanoxy.noteelus.core.platform.ComicExternalFolderAccess
import com.melanoxy.noteelus.core.platform.ComicExternalSource
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.ComicMangaMode
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.downscaleComicJpeg
import com.melanoxy.noteelus.core.platform.encodeComicBitmapToJpeg
import com.melanoxy.noteelus.core.platform.isValidPortableComicKey
import com.melanoxy.noteelus.core.platform.parentFolderNameOfRelativePath
import com.melanoxy.noteelus.data.drive.CloudComicCatalogPayload
import com.melanoxy.noteelus.data.drive.CloudComicEntryDto
import com.melanoxy.noteelus.data.drive.CloudComicMetadataDto
import com.melanoxy.noteelus.data.drive.CloudComicSourceCatalogDto
import com.melanoxy.noteelus.data.drive.ComicCatalogSyncBridge
import com.melanoxy.noteelus.data.drive.ComicCoverSyncBridge
import com.melanoxy.noteelus.data.drive.LocalComicUploadSource
import com.melanoxy.noteelus.data.drive.isSafeComicCoverKey
import com.melanoxy.noteelus.data.lan.ComicLanCatalogPayload
import com.melanoxy.noteelus.data.lan.ComicLanEntryDto
import com.melanoxy.noteelus.data.lan.ComicLanMetadataDto
import com.melanoxy.noteelus.data.lan.ComicLanSourceDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.time.Clock

internal const val COMIC_EXTERNAL_SOURCES_FILE = "comic-external-sources.json"
internal const val COMIC_EXTERNAL_INDEX_FILE = "comic-external-index.json"
internal const val COMIC_EXTERNAL_CLOUD_CATALOG_FILE = "comic-external-cloud-catalog.json"
internal const val COMIC_EXTERNAL_TOMBSTONES_FILE = "comic-external-tombstones.json"
private const val COVER_THUMB_WIDTH_PX = 320
private const val COVER_THUMB_JPEG_QUALITY = 80
private const val INDEX_SAVE_BATCH_SIZE = 200
private const val CHECKPOINT_MIN_INTERVAL_MS = 10_000L
private const val PROGRESS_EMIT_INTERVAL_MS = 250L
private const val INDEX_PARALLELISM = 2
private const val COVER_RENDER_PARALLELISM = 2
private const val PORTABLE_MTIME_TOLERANCE_MS = 2_500L
private val EXTERNAL_COVER_PREFIXES = setOf(CONTENT_FINGERPRINT_KEY_PREFIX, EXTERNAL_COMIC_KEY_PREFIX)

private val externalJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

@Serializable
data class ComicExternalMetadataDto(
    val title: String? = null,
    val series: String? = null,
    val number: String? = null,
    val volume: String? = null,
    val count: Int? = null,
    val summary: String? = null,
    val writer: String? = null,
    val penciller: String? = null,
    val inker: String? = null,
    val colorist: String? = null,
    val publisher: String? = null,
    val year: Int? = null,
    val genre: String? = null,
    val languageIso: String? = null,
    val manga: String = ComicMangaMode.UNKNOWN.name,
    val pageCount: Int? = null,
) {
    fun toModel(): ComicBookMetadata = ComicBookMetadata(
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
}

fun ComicBookMetadata.toExternalDto(): ComicExternalMetadataDto = ComicExternalMetadataDto(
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

@Serializable
data class ComicExternalIndexEntry(
    val key: String,
    val sourceId: String,
    val relativePath: String,
    val uriOrPath: String,
    val fileName: String,
    val formatName: String,
    val sizeBytes: Long? = null,
    val lastModifiedMillis: Long = 0L,
    val addedAtMillis: Long = 0L,
    val pageCount: Int = 0,
    val metadata: ComicExternalMetadataDto? = null,
    val parentFolderName: String? = null,
    val infoFailed: Boolean = false,
    val coverFailed: Boolean = false,
) {
    val format: ComicFormat
        get() = runCatching { ComicFormat.valueOf(formatName) }.getOrDefault(ComicFormat.CBZ)

    val uniqueKey: String
        get() = "ext|$sourceId|$relativePath|$key"

    val effectiveAddedAtMillis: Long
        get() = if (addedAtMillis > 0L) addedAtMillis else lastModifiedMillis

    fun toFileEntry(): ComicExternalFileEntry = ComicExternalFileEntry(
        sourceId = sourceId,
        relativePath = relativePath,
        uriOrPath = uriOrPath,
        fileName = fileName,
        format = format,
        sizeBytes = sizeBytes,
        lastModifiedMillis = lastModifiedMillis,
        addedAtMillis = addedAtMillis,
    )
}

@Serializable
private data class ComicExternalSourcesPayload(
    val schemaVersion: Int = 1,
    val sources: List<ComicExternalSource> = emptyList(),
)

@Serializable
private data class ComicExternalIndexPayload(
    val schemaVersion: Int = 1,
    val entries: List<ComicExternalIndexEntry> = emptyList(),
)

/**
 * Strictly device-independent portable index entry written into `.noteelus-comics/index.json`
 * inside an external comic folder. Contains zero local paths or device source IDs.
 */
@Serializable
private data class PortableComicIndexEntry(
    val key: String,
    val relativePath: String,
    val fileName: String,
    val formatName: String,
    val sizeBytes: Long? = null,
    val lastModifiedMillis: Long = 0L,
    val addedAtMillis: Long = 0L,
    val pageCount: Int = 0,
    val metadata: ComicExternalMetadataDto? = null,
    val infoFailed: Boolean = false,
    val coverFailed: Boolean = false,
)

@Serializable
private data class ComicExternalTombstonesPayload(
    val deletedAtBySourceId: Map<String, Long> = emptyMap(),
)

@Serializable
private data class PortableComicIndexPayload(
    val schemaVersion: Int = 1,
    val coverKeysHash: String = "",
    val entries: List<PortableComicIndexEntry> = emptyList(),
)

private fun portableEntriesEquivalent(
    existing: List<PortableComicIndexEntry>,
    current: List<PortableComicIndexEntry>,
): Boolean {
    if (existing.size != current.size) return false
    for (i in existing.indices) {
        val a = existing[i]
        val b = current[i]
        if (a.key != b.key ||
            a.relativePath != b.relativePath ||
            a.fileName != b.fileName ||
            a.formatName != b.formatName ||
            a.sizeBytes != b.sizeBytes ||
            abs(a.lastModifiedMillis - b.lastModifiedMillis) > PORTABLE_MTIME_TOLERANCE_MS ||
            abs(a.addedAtMillis - b.addedAtMillis) > PORTABLE_MTIME_TOLERANCE_MS ||
            a.pageCount != b.pageCount ||
            a.metadata != b.metadata ||
            a.infoFailed != b.infoFailed ||
            a.coverFailed != b.coverFailed
        ) {
            return false
        }
    }
    return true
}

private fun resolveNewEntryAddedAtMillis(
    fileEntry: ComicExternalFileEntry,
    portableAddedAtMillis: Long,
    isIncrementalRescan: Boolean,
    lastScannedAtMillis: Long,
    nowMillis: Long,
): Long {
    if (portableAddedAtMillis > 0L) return portableAddedAtMillis
    val fsAddedAt = fileEntry.addedAtMillis.takeIf { it > 0L } ?: fileEntry.lastModifiedMillis
    if (!isIncrementalRescan) return fsAddedAt
    if (lastScannedAtMillis > 0L && fileEntry.addedAtMillis > lastScannedAtMillis && fileEntry.addedAtMillis <= nowMillis) {
        return fileEntry.addedAtMillis
    }
    return nowMillis
}

/**
 * Manages user-selected external comic source folders strictly on this device:
 * - Persists folder paths / Android SAF tree URIs / iOS security-scoped bookmarks in app storage.
 * - Persists the scanned index (file metadata, `ComicInfo.xml`, page counts) for instant startup.
 * - Caches rendered JPEG cover thumbnails under `comic-covers/` and prunes orphans on cleanup.
 */
class ComicExternalLibraryStore(
    private val storage: FileStorageManager,
    private val access: ComicExternalFolderAccess,
    private val opener: ComicBookOpener,
    private val clock: Clock = Clock.System,
    private val scope: CoroutineScope? = null,
    private val onMigrateComicKey: (suspend (oldKey: String, newKey: String) -> Unit)? = null,
    private val onCatalogChanged: (() -> Unit)? = null,
    private val onLocalSourcesChanged: (() -> Unit)? = null,
    private val enableDiskMonitor: Boolean = false,
    private val diskMonitorIntervalMillis: Long = 3_000L,
) : ComicCatalogSyncBridge, ComicCoverSyncBridge {
    private val mutex = Mutex()
    private val pickFolderMutex = Mutex()
    private val scanControlMutex = Mutex()
    private val monitorControlMutex = Mutex()
    private val checkpointDiskMutex = Mutex()
    private val portableExportMutex = Mutex()
    private val coverRenderSemaphore = Semaphore(COVER_RENDER_PARALLELISM)
    private var loadedFromDisk = false
    private var activeScanJob: Job? = null
    private var activeScanSourceId: String? = null
    private var diskMonitorJob: Job? = null
    private val portableExportJobs = mutableMapOf<String, Job>()
    private val removingSourceIds = mutableSetOf<String>()

    // Strictly device-local sources/entries (persisted to COMIC_EXTERNAL_*_FILE)
    private var localSources: List<ComicExternalSource> = emptyList()
    private var localEntries: List<ComicExternalIndexEntry> = emptyList()
    private data class LocalCatalogSnapshot(
        val sources: List<ComicExternalSource>,
        val entries: List<ComicExternalIndexEntry>,
    )
    private data class CachedLanCatalog(
        val serverName: String,
        val serverId: String,
        val sourcesRef: List<ComicExternalSource>,
        val entriesRef: List<ComicExternalIndexEntry>,
        val hiddenKeys: Set<String>,
        val payload: ComicLanCatalogPayload,
    )
    @kotlin.concurrent.Volatile
    private var localSnapshot = LocalCatalogSnapshot(emptyList(), emptyList())
    @kotlin.concurrent.Volatile
    private var accessibleLocalEntryByKey: Map<String, Pair<ComicExternalIndexEntry, ComicExternalSource>> = emptyMap()
    @kotlin.concurrent.Volatile
    private var cachedLanCatalog: CachedLanCatalog? = null
    private var lastNotifiedLocalSources: List<ComicExternalSource>? = null
    private var lastNotifiedLocalEntries: List<ComicExternalIndexEntry>? = null
    // Cloud-anchored catalog synced via Google Drive (`comics-catalog.json`)
    private var cloudCatalogSources: List<CloudComicSourceCatalogDto> = emptyList()
    // Ephemeral LAN-served catalog from a connected peer host (e.g., Mac with external drive)
    private var lanRemoteCatalog: ComicLanCatalogPayload? = null
    private var removedTombstones: Map<String, Long> = emptyMap()
    private var syncedCatalogHash: String? = null
    private var localCatalogDirty = false

    private val _sources = MutableStateFlow<List<ComicExternalSource>>(emptyList())
    val sources: StateFlow<List<ComicExternalSource>> = _sources.asStateFlow()

    private val _entries = MutableStateFlow<List<ComicExternalIndexEntry>>(emptyList())
    val entries: StateFlow<List<ComicExternalIndexEntry>> = _entries.asStateFlow()

    private val _lanAvailableKeys = MutableStateFlow<Set<String>>(emptySet())
    val lanAvailableKeys: StateFlow<Set<String>> = _lanAvailableKeys.asStateFlow()

    private val _coverPaths = MutableStateFlow<Map<String, String>>(emptyMap())
    val coverPaths: StateFlow<Map<String, String>> = _coverPaths.asStateFlow()

    private val _indexingProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val indexingProgress: StateFlow<Pair<Int, Int>?> = _indexingProgress.asStateFlow()

    private val _isLoaded = MutableStateFlow(false)
    val isLoaded: StateFlow<Boolean> = _isLoaded.asStateFlow()

    val hasLanRemoteCatalog: Boolean get() = lanRemoteCatalog != null

    internal val uiCache = ComicLibrarySessionCache()
    internal val coverMemoryCache: ComicCoverMemoryCache get() = uiCache.coverMemoryCache

    private fun updateLocalStateLocked(
        sources: List<ComicExternalSource> = localSources,
        entries: List<ComicExternalIndexEntry> = localEntries,
    ) {
        localSources = sources
        localEntries = entries
        localSnapshot = LocalCatalogSnapshot(sources, entries)
        cachedLanCatalog = null
    }

    val isSupported: Boolean get() = access.isSupported

    val canDeleteExternalFiles: Boolean get() = access.canDeleteFiles

    fun formatDisplayPath(source: ComicExternalSource): String = access.formatDisplayPath(source)

    suspend fun loadCached(force: Boolean = false) = mutex.withLock {
        loadCachedLocked(force)
    }

    private suspend fun loadCachedLocked(force: Boolean = false) = withContext(IoDispatcher) {
        if (loadedFromDisk && !force) return@withContext
        val loadedSources = readSourcesFromDisk().filterNot { it.isCloudSynced }.map { src ->
            val probed = runCatching { access.probeAccessible(src) }.getOrNull()
            if (probed != null && probed != src.isAccessible) src.copy(isAccessible = probed) else src
        }
        val sourceIds = loadedSources.mapTo(HashSet(loadedSources.size)) { it.id }
        val loadedEntries = readIndexFromDisk().filter { entry -> entry.sourceId in sourceIds }
        val loadedCloud = readCloudCatalogFromDisk()
        val loadedTombstones = readTombstonesFromDisk()
        updateLocalStateLocked(sources = loadedSources, entries = loadedEntries)
        cloudCatalogSources = loadedCloud
        removedTombstones = loadedTombstones
        publishCombinedStateLocked(notifyLocalChanged = true)
        loadedFromDisk = true
        _isLoaded.value = true
        syncDiskMonitorState()
    }

    private fun syncDiskMonitorState() {
        if (!enableDiskMonitor || !access.isSupported) return
        val appScope = scope ?: return
        val hasLocalSources = localSnapshot.sources.any { !it.isCloudSynced && !it.isLanRemote }
        appScope.launch(IoDispatcher) {
            monitorControlMutex.withLock {
                if (!hasLocalSources) {
                    diskMonitorJob?.cancel()
                    diskMonitorJob = null
                    return@withLock
                }
                if (diskMonitorJob?.isActive == true) return@withLock
                diskMonitorJob = appScope.launch(IoDispatcher) {
                    try {
                        while (isActive) {
                            delay(diskMonitorIntervalMillis.coerceAtLeast(1_000L))
                            if (localSnapshot.sources.none { !it.isCloudSynced && !it.isLanRemote }) {
                                break
                            }
                            runCatching { probeLocalSourcesAccessibility() }
                        }
                    } finally {
                        monitorControlMutex.withLock {
                            diskMonitorJob = null
                        }
                    }
                }
            }
        }
    }

    fun stopDiskMonitor() {
        val job = diskMonitorJob
        diskMonitorJob = null
        job?.cancel()
    }

    /**
     * Quickly probes every local external comic folder outside the main lock and updates
     * accessibility state immediately if a drive was unplugged or reconnected.
     * Returns `true` only when at least one source transitioned between accessible and offline.
     */
    suspend fun probeLocalSourcesAccessibility(): Boolean = withContext(IoDispatcher) {
        if (scanControlMutex.withLock { activeScanJob?.isActive == true }) return@withContext false
        val targets = localSnapshot.sources.filter { !it.isCloudSynced && !it.isLanRemote }
        if (targets.isEmpty()) return@withContext false

        val probedById = HashMap<String, Boolean>(targets.size)
        var anyChanged = false
        for (src in targets) {
            val probed = runCatching { access.probeAccessible(src) }.getOrNull() ?: continue
            probedById[src.id] = probed
            if (probed != src.isAccessible) {
                anyChanged = true
            }
        }
        if (!anyChanged) return@withContext false

        mutex.withLock {
            if (!loadedFromDisk) return@withLock false
            var transitioned = false
            val nextSources = localSources.map { src ->
                if (src.isCloudSynced || src.isLanRemote) return@map src
                val probed = probedById[src.id] ?: return@map src
                if (probed != src.isAccessible) {
                    transitioned = true
                    src.copy(isAccessible = probed)
                } else {
                    src
                }
            }
            if (!transitioned) return@withLock false
            updateLocalStateLocked(sources = nextSources)
            writeSourcesToDisk(nextSources)
            publishCombinedStateLocked(notifyLocalChanged = true)
            true
        }
    }

    private suspend fun publishCombinedStateLocked(notifyLocalChanged: Boolean = true) {
        val (accessibleLocalSources, inaccessibleLocalSources) = localSources.partition { it.isAccessible }
        val localEntriesBySrc = localEntries.groupBy { it.sourceId }
        val accessibleLocalIds = accessibleLocalSources.mapTo(HashSet(accessibleLocalSources.size)) { it.id }
        val accessibleById = HashMap<String, ComicExternalSource>(accessibleLocalSources.size * 2)
        for (src in accessibleLocalSources) {
            if (!src.isCloudSynced && !src.isLanRemote) {
                accessibleById[src.id] = src
            }
        }
        val nextAccessibleByKey = HashMap<String, Pair<ComicExternalIndexEntry, ComicExternalSource>>(
            if (accessibleById.isEmpty()) 0 else localEntries.size,
        )
        if (accessibleById.isNotEmpty()) {
            for (e in localEntries) {
                val src = accessibleById[e.sourceId] ?: continue
                if (e.key !in nextAccessibleByKey) {
                    nextAccessibleByKey[e.key] = e to src
                }
            }
        }
        accessibleLocalEntryByKey = nextAccessibleByKey
        val accessibleLocalFpKeys = HashSet<String>()

        val combinedSources = ArrayList<ComicExternalSource>(
            localSources.size + (lanRemoteCatalog?.sources?.size ?: 0) + cloudCatalogSources.size,
        )
        val combinedEntries = ArrayList<ComicExternalIndexEntry>(
            localEntries.size + (lanRemoteCatalog?.entries?.size ?: 0),
        )

        // 1. Accessible local sources always take top priority.
        for (src in accessibleLocalSources) {
            val sEntries = localEntriesBySrc[src.id].orEmpty()
            combinedSources += src
            combinedEntries.addAll(sEntries)
            for (e in sEntries) {
                if (e.key.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX)) {
                    accessibleLocalFpKeys += e.key
                }
            }
        }

        // 2. Live LAN remote catalog supersedes any unplugged/inaccessible local cache so
        //    deleted/renamed entries do not appear as phantom offline tomes while connected.
        val lanIds = HashSet<String>()
        val lanFpKeys = HashSet<String>()
        val remote = lanRemoteCatalog
        if (remote != null && remote.sources.isNotEmpty() && remote.entries.isNotEmpty()) {
            val entriesBySrc = remote.entries.groupBy { it.sourceId }
            val activeLanKeys = HashSet<String>(remote.entries.size)
            for (ls in remote.sources) {
                val srcEntries = entriesBySrc[ls.id].orEmpty()
                if (srcEntries.isEmpty()) continue
                for (le in srcEntries) {
                    activeLanKeys += le.key
                }
                if (ls.id in accessibleLocalIds) continue
                val overlapsAccessibleLocal = srcEntries.any {
                    it.key.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX) && it.key in accessibleLocalFpKeys
                }
                if (overlapsAccessibleLocal) continue
                lanIds += ls.id
                combinedSources += ComicExternalSource(
                    id = ls.id,
                    displayName = ls.displayName,
                    path = "",
                    addedAtMillis = ls.updatedAtMillis,
                    lastScannedAtMillis = ls.updatedAtMillis,
                    itemCount = srcEntries.size,
                    isAccessible = true,
                    isCloudSynced = false,
                    isLanRemote = true,
                )
                for (le in srcEntries) {
                    if (le.key.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX)) lanFpKeys += le.key
                    combinedEntries += ComicExternalIndexEntry(
                        key = le.key,
                        sourceId = ls.id,
                        relativePath = le.relativePath,
                        uriOrPath = "",
                        fileName = le.fileName,
                        formatName = le.formatName,
                        sizeBytes = le.sizeBytes,
                        lastModifiedMillis = le.lastModifiedMillis,
                        addedAtMillis = le.addedAtMillis,
                        pageCount = le.pageCount,
                        metadata = le.metadata?.toExternalMetadataDto(),
                        parentFolderName = parentFolderNameOfRelativePath(le.relativePath),
                        infoFailed = false,
                        coverFailed = false,
                    )
                }
            }
            _lanAvailableKeys.value = activeLanKeys
        } else {
            _lanAvailableKeys.value = emptySet()
        }

        // Precompute fingerprint keys for inaccessible local sources to compare against Cloud.
        val inaccessibleFpKeysBySource = HashMap<String, Set<String>>(inaccessibleLocalSources.size)
        for (src in inaccessibleLocalSources) {
            val fps = localEntriesBySrc[src.id].orEmpty()
                .asSequence()
                .map { it.key }
                .filter { it.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX) }
                .toHashSet()
            inaccessibleFpKeysBySource[src.id] = fps
        }

        // 3. Drive Cloud catalog fills in when neither accessible local nor live LAN covers it,
        //    and supersedes strictly older unplugged/inaccessible local caches.
        val cloudIds = HashSet<String>()
        val cloudFpKeys = HashSet<String>()
        for (cloud in cloudCatalogSources) {
            if (cloud.deletedAtMillis != null || cloud.entries.isEmpty()) continue
            if (cloud.sourceId in accessibleLocalIds || cloud.sourceId in lanIds) continue
            if (cloud.sourceId in removedTombstones) continue
            val cloudEntryFps = cloud.entries.asSequence()
                .map { it.key }
                .filter { it.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX) }
                .toHashSet()
            val overlapsLive = cloudEntryFps.any { it in accessibleLocalFpKeys || it in lanFpKeys }
            if (overlapsLive) continue
            val matchingInaccessible = inaccessibleLocalSources.filter { loc ->
                loc.id == cloud.sourceId ||
                    inaccessibleFpKeysBySource[loc.id].orEmpty().any { it in cloudEntryFps }
            }
            if (matchingInaccessible.isNotEmpty()) {
                val maxLocalTs = matchingInaccessible.maxOf { maxOf(it.lastScannedAtMillis, it.addedAtMillis) }
                if (cloud.updatedAtMillis <= maxLocalTs) continue
            }
            cloudIds += cloud.sourceId
            cloudFpKeys.addAll(cloudEntryFps)
            combinedSources += ComicExternalSource(
                id = cloud.sourceId,
                displayName = cloud.displayName,
                path = "",
                addedAtMillis = cloud.updatedAtMillis,
                lastScannedAtMillis = cloud.updatedAtMillis,
                itemCount = cloud.entries.size,
                isAccessible = false,
                isCloudSynced = true,
            )
            for (ce in cloud.entries) {
                combinedEntries += ComicExternalIndexEntry(
                    key = ce.key,
                    sourceId = cloud.sourceId,
                    relativePath = ce.relativePath,
                    uriOrPath = "",
                    fileName = ce.fileName,
                    formatName = ce.formatName,
                    sizeBytes = ce.sizeBytes,
                    lastModifiedMillis = ce.lastModifiedMillis,
                    addedAtMillis = ce.addedAtMillis,
                    pageCount = ce.pageCount,
                    metadata = ce.metadata?.toExternalMetadataDto(),
                    parentFolderName = parentFolderNameOfRelativePath(ce.relativePath),
                    infoFailed = false,
                    coverFailed = false,
                )
            }
        }

        // 4. Keep inaccessible local sources only when not superseded by live LAN or newer Cloud.
        for (loc in inaccessibleLocalSources) {
            val locFps = inaccessibleFpKeysBySource[loc.id].orEmpty()
            val supersededByLan = loc.id in lanIds || locFps.any { it in lanFpKeys }
            val supersededByCloud = loc.id in cloudIds || locFps.any { it in cloudFpKeys }
            if (supersededByLan || supersededByCloud) continue
            combinedSources += loc
            combinedEntries.addAll(localEntriesBySrc[loc.id].orEmpty())
        }

        val existingCovers = runCatching { storage.existingComicCoverKeys() }.getOrDefault(emptySet())
        val covers = HashMap<String, String>(minOf(combinedEntries.size, existingCovers.size))
        for (entry in combinedEntries) {
            if (entry.key in existingCovers) {
                covers[entry.key] = storage.comicCoverPathOf(entry.key)
            }
        }
        _sources.value = combinedSources
        _entries.value = combinedEntries
        _coverPaths.value = covers
        val localChanged = notifyLocalChanged &&
            (lastNotifiedLocalSources !== localSources || lastNotifiedLocalEntries !== localEntries)
        if (localChanged) {
            lastNotifiedLocalSources = localSources
            lastNotifiedLocalEntries = localEntries
            onLocalSourcesChanged?.invoke()
        }
    }

    suspend fun setLanRemoteCatalog(catalog: ComicLanCatalogPayload?) = mutex.withLock {
        loadCachedLocked()
        lanRemoteCatalog = catalog
        publishCombinedStateLocked(notifyLocalChanged = false)
    }

    fun exportAccessibleLanCatalog(
        serverName: String,
        serverId: String,
        hiddenMatcher: ComicHiddenMatcher? = null,
        comicStateProvider: (String) -> com.melanoxy.noteelus.core.database.entities.comic.ComicReadingStateEntity? = { null },
    ): ComicLanCatalogPayload {
        val snap = localSnapshot
        val activeHidden = hiddenMatcher?.takeIf { !it.isEmpty }
        val hiddenKeys = activeHidden?.activeKeys ?: emptySet()
        val cached = cachedLanCatalog
        if (cached != null &&
            cached.serverName == serverName &&
            cached.serverId == serverId &&
            cached.sourcesRef === snap.sources &&
            cached.entriesRef === snap.entries &&
            cached.hiddenKeys == hiddenKeys
        ) {
            return cached.payload
        }
        val accessibleSources = snap.sources.filter { src ->
            src.isAccessible && !src.isCloudSynced && !src.isLanRemote &&
                (activeHidden == null || !activeHidden.isSourceHidden(src.displayName))
        }
        val payload = if (accessibleSources.isEmpty()) {
            ComicLanCatalogPayload(serverName = serverName, serverId = serverId, etag = "empty")
        } else {
            val entriesBySrc = snap.entries.groupBy { it.sourceId }
            val sourcesDto = ArrayList<ComicLanSourceDto>(accessibleSources.size)
            val entriesDto = ArrayList<ComicLanEntryDto>(snap.entries.size)
            val hiddenBatch = activeHidden?.createBatchEvaluator()
            var maxUpdated = 0L
            for (src in accessibleSources) {
                val rawEntries = entriesBySrc[src.id].orEmpty()
                val sEntries = if (hiddenBatch == null) {
                    rawEntries
                } else {
                    rawEntries.filterNot { e ->
                        hiddenBatch.isExternalEntryHidden(e, src.displayName, comicStateProvider(e.key))
                    }
                }
                if (sEntries.isEmpty()) continue
                val ts = maxOf(src.lastScannedAtMillis, src.addedAtMillis)
                if (ts > maxUpdated) maxUpdated = ts
                sourcesDto += ComicLanSourceDto(
                    id = src.id,
                    displayName = src.displayName,
                    itemCount = sEntries.size,
                    updatedAtMillis = ts,
                )
                for (e in sEntries) {
                    entriesDto += ComicLanEntryDto(
                        key = e.key,
                        sourceId = src.id,
                        relativePath = e.relativePath,
                        fileName = e.fileName,
                        formatName = e.formatName,
                        sizeBytes = e.sizeBytes,
                        lastModifiedMillis = e.lastModifiedMillis,
                        addedAtMillis = e.effectiveAddedAtMillis,
                        pageCount = e.pageCount,
                        metadata = e.metadata?.toLanMetadataDto(),
                    )
                }
            }
            entriesDto.sortWith(compareBy<ComicLanEntryDto> { it.sourceId }.thenBy { it.relativePath }.thenBy { it.key })
            val sig = buildString(entriesDto.size * 24 + 64) {
                append(serverId).append('|').append(maxUpdated).append('|').append(entriesDto.size)
                for (e in entriesDto) {
                    append('|').append(e.key).append(':').append(e.relativePath).append(':').append(e.lastModifiedMillis).append(':').append(e.addedAtMillis).append(':').append(e.pageCount)
                }
            }
            ComicLanCatalogPayload(
                serverName = serverName,
                serverId = serverId,
                etag = sha256Hex(sig).take(24),
                updatedAtMillis = maxUpdated,
                sources = sourcesDto,
                entries = entriesDto,
            )
        }
        cachedLanCatalog = CachedLanCatalog(
            serverName = serverName,
            serverId = serverId,
            sourcesRef = snap.sources,
            entriesRef = snap.entries,
            hiddenKeys = hiddenKeys,
            payload = payload,
        )
        return payload
    }

    fun findAccessibleLocalEntry(comicKey: String): Pair<ComicExternalIndexEntry, ComicExternalSource>? =
        accessibleLocalEntryByKey[comicKey]

    fun registerCachedCoverPath(comicKey: String, path: String) {
        if (_coverPaths.value[comicKey] == path) return
        _coverPaths.update { cur ->
            if (cur[comicKey] == path) cur else cur + (comicKey to path)
        }
    }

    fun registerCachedCoverPathsBatch(addedPaths: Map<String, String>) {
        if (addedPaths.isEmpty()) return
        _coverPaths.update { cur ->
            var anyChange = false
            for ((k, v) in addedPaths) {
                if (cur[k] != v) {
                    anyChange = true
                    break
                }
            }
            if (!anyChange) cur else cur + addedPaths
        }
    }

    private fun canonicalCloudSourceIdForLocal(
        source: ComicExternalSource,
        sourceEntries: List<ComicExternalIndexEntry>,
    ): String {
        val localFpKeys = sourceEntries.asSequence()
            .map { it.key }
            .filter { it.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX) }
            .toHashSet()
        if (localFpKeys.isNotEmpty()) {
            val match = cloudCatalogSources.firstOrNull { cloud ->
                cloud.deletedAtMillis == null &&
                    cloud.entries.any { it.key.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX) && it.key in localFpKeys }
            }
            if (match != null) return match.sourceId
        }
        return source.id
    }

    override suspend fun exportLocalCatalogSources(): List<CloudComicSourceCatalogDto> = mutex.withLock {
        loadCachedLocked()
        val entriesBySource = localEntries.groupBy { it.sourceId }
        val result = ArrayList<CloudComicSourceCatalogDto>(localSources.size + removedTombstones.size)
        val activeIds = HashSet<String>()

        for (source in localSources) {
            val sEntries = entriesBySource[source.id].orEmpty()
            if (sEntries.isEmpty()) continue
            val canonicalId = canonicalCloudSourceIdForLocal(source, sEntries)
            activeIds += canonicalId
            val cloudEntries = sEntries
                .map { entry ->
                    CloudComicEntryDto(
                        key = entry.key,
                        relativePath = entry.relativePath,
                        fileName = entry.fileName,
                        formatName = entry.formatName,
                        sizeBytes = entry.sizeBytes,
                        lastModifiedMillis = entry.lastModifiedMillis,
                        addedAtMillis = entry.effectiveAddedAtMillis,
                        pageCount = entry.pageCount,
                        metadata = entry.metadata?.toCloudMetadataDto(),
                    )
                }
                .sortedWith(compareBy<CloudComicEntryDto> { it.relativePath }.thenBy { it.key })
            result += CloudComicSourceCatalogDto(
                sourceId = canonicalId,
                displayName = source.displayName,
                updatedAtMillis = maxOf(source.lastScannedAtMillis, source.addedAtMillis),
                deletedAtMillis = null,
                entries = cloudEntries,
            )
        }

        for ((tombstoneId, deletedAt) in removedTombstones) {
            if (tombstoneId in activeIds) continue
            result += CloudComicSourceCatalogDto(
                sourceId = tombstoneId,
                displayName = "",
                updatedAtMillis = deletedAt,
                deletedAtMillis = deletedAt,
                entries = emptyList(),
            )
        }
        result
    }

    override suspend fun currentSyncedCatalogHash(): String? = mutex.withLock {
        loadCachedLocked()
        if (localCatalogDirty) null else syncedCatalogHash
    }

    override suspend fun applyMergedCloudCatalog(
        sources: List<CloudComicSourceCatalogDto>,
        mergedHash: String,
    ): Boolean = mutex.withLock {
        loadCachedLocked()
        val prevSources = _sources.value
        val prevEntries = _entries.value
        val cloudChanged = sources != cloudCatalogSources
        if (cloudChanged) {
            cloudCatalogSources = sources
            writeCloudCatalogToDisk(sources)
        }
        // Drop local tombstones superseded by a strictly newer live remote source.
        if (removedTombstones.isNotEmpty()) {
            val byId = sources.associateBy { it.sourceId }
            val nextTombstones = removedTombstones.filter { (id, deletedAt) ->
                val remote = byId[id]
                remote == null || remote.deletedAtMillis != null || remote.updatedAtMillis <= deletedAt
            }
            if (nextTombstones.size != removedTombstones.size) {
                removedTombstones = nextTombstones
                writeTombstonesToDisk(nextTombstones)
            }
        }
        syncedCatalogHash = mergedHash
        localCatalogDirty = false
        publishCombinedStateLocked(notifyLocalChanged = false)
        _sources.value != prevSources || _entries.value != prevEntries
    }

    suspend fun ensureLoadedAndRefresh(autoRefresh: Boolean = true) {
        loadCached()
        if (!autoRefresh) {
            probeLocalSourcesAccessibility()
            return
        }
        val scanAlreadyRunning = scanControlMutex.withLock { activeScanJob?.isActive == true }
        if (scanAlreadyRunning) return
        val appScope = scope
        if (appScope != null) {
            launchRescanAll()
        } else {
            rescanAll()
        }
    }

    fun triggerBackgroundRefresh() {
        val appScope = scope ?: return
        appScope.launch(IoDispatcher) {
            loadCached()
            if (mutex.withLock { localSources.isEmpty() }) return@launch
            val running = scanControlMutex.withLock { activeScanJob?.isActive == true }
            if (!running) rescanAll()
        }
    }

    fun launchAddFolder() {
        scope?.launch(IoDispatcher) { addFolder() }
    }

    fun launchRescanSource(sourceId: String) {
        scope?.launch(IoDispatcher) { rescanSource(sourceId) }
    }

    fun launchRescanAll() {
        val appScope = scope ?: return
        appScope.launch(IoDispatcher) {
            val running = scanControlMutex.withLock { activeScanJob?.isActive == true }
            if (!running) rescanAll()
        }
    }

    fun launchRemoveFolder(sourceId: String) {
        scope?.launch(IoDispatcher) { removeFolder(sourceId) }
    }

    suspend fun deleteDuplicateEntries(targets: List<ComicExternalIndexEntry>): Int {
        if (targets.isEmpty() || !access.canDeleteFiles) return 0
        var deletedCount = 0
        var catalogChanged = false
        mutex.withLock {
            loadCachedLocked()
            val sourcesById = localSources.associateBy { it.id }
            val deletedIds = HashSet<Pair<String, String>>()
            for (target in targets) {
                if (target.uriOrPath.isBlank()) continue
                val source = sourcesById[target.sourceId] ?: continue
                if (!source.isAccessible) continue
                val ok = runCatching { access.deleteFile(target.toFileEntry(), source) }.getOrDefault(false)
                if (ok) {
                    deletedIds += target.sourceId to target.relativePath
                }
            }
            if (deletedIds.isNotEmpty()) {
                val nextEntries = localEntries.filterNot { (it.sourceId to it.relativePath) in deletedIds }
                val countsBySource = nextEntries.groupingBy { it.sourceId }.eachCount()
                val nextSources = localSources.map { src ->
                    val nextCount = countsBySource[src.id] ?: 0
                    if (nextCount != src.itemCount) src.copy(itemCount = nextCount) else src
                }
                updateLocalStateLocked(sources = nextSources, entries = nextEntries)
                localCatalogDirty = true
                syncedCatalogHash = null
                writeSourcesToDisk(nextSources)
                writeIndexToDisk(nextEntries)
                publishCombinedStateLocked(notifyLocalChanged = true)
                deletedCount = deletedIds.size
                catalogChanged = true
            }
        }
        if (catalogChanged) onCatalogChanged?.invoke()
        return deletedCount
    }

    suspend fun addFolder(): ComicExternalSource? {
        if (!access.isSupported) return null
        if (!pickFolderMutex.tryLock()) return null
        val picked = try {
            access.pickFolder()
        } finally {
            pickFolderMutex.unlock()
        } ?: return null
        val target = mutex.withLock {
            loadCachedLocked()
            val normalizedPickedPath = picked.path.trimEnd('/')
            val existing = localSources.firstOrNull {
                it.id == picked.id ||
                    (normalizedPickedPath.isNotEmpty() && it.path.trimEnd('/') == normalizedPickedPath)
            }
            if (existing != null) {
                val refreshed = existing.copy(
                    displayName = picked.displayName.ifBlank { existing.displayName },
                    path = picked.path,
                    bookmarkBase64 = picked.bookmarkBase64 ?: existing.bookmarkBase64,
                    isAccessible = true,
                )
                val nextSources = localSources.map { if (it.id == existing.id) refreshed else it }
                updateLocalStateLocked(sources = nextSources)
                if (existing.id in removedTombstones) {
                    removedTombstones = removedTombstones - existing.id
                    writeTombstonesToDisk(removedTombstones)
                }
                localCatalogDirty = true
                syncedCatalogHash = null
                writeSourcesToDisk(nextSources)
                publishCombinedStateLocked(notifyLocalChanged = true)
                refreshed
            } else {
                val nextSources = localSources + picked
                updateLocalStateLocked(sources = nextSources)
                if (picked.id in removedTombstones) {
                    removedTombstones = removedTombstones - picked.id
                    writeTombstonesToDisk(removedTombstones)
                }
                localCatalogDirty = true
                syncedCatalogHash = null
                writeSourcesToDisk(nextSources)
                publishCombinedStateLocked(notifyLocalChanged = true)
                picked
            }
        }
        syncDiskMonitorState()
        rescanSource(target.id)
        return _sources.value.firstOrNull { it.id == target.id } ?: target
    }

    suspend fun removeFolder(sourceId: String) {
        val (jobToCancel, exportJobToCancel) = scanControlMutex.withLock {
            removingSourceIds += sourceId
            val scanJob = if (activeScanSourceId == sourceId || activeScanSourceId == null) activeScanJob else null
            val exportJob = portableExportJobs.remove(sourceId)
            scanJob to exportJob
        }
        jobToCancel?.cancel()
        exportJobToCancel?.cancel()
        var catalogChanged = false
        try {
            mutex.withLock {
                loadCachedLocked()
                val removedLocal = localSources.firstOrNull { it.id == sourceId }
                val removedCloud = cloudCatalogSources.firstOrNull { it.sourceId == sourceId }
                if (removedLocal == null && removedCloud == null) return@withLock
                val now = clock.now().toEpochMilliseconds()
                val tombstoneIds = mutableSetOf(sourceId)
                if (removedLocal != null) {
                    val removedEntries = localEntries.filter { it.sourceId == sourceId }
                    tombstoneIds += canonicalCloudSourceIdForLocal(removedLocal, removedEntries)
                    runCatching { access.releaseFolder(removedLocal) }
                    updateLocalStateLocked(
                        sources = localSources.filterNot { it.id == sourceId },
                        entries = localEntries.filterNot { it.sourceId == sourceId },
                    )
                    writeSourcesToDisk(localSources)
                    writeIndexToDisk(localEntries)
                }
                val nextTombstones = removedTombstones.toMutableMap()
                for (id in tombstoneIds) nextTombstones[id] = now
                removedTombstones = nextTombstones
                writeTombstonesToDisk(nextTombstones)

                val nextCloud = cloudCatalogSources.filterNot { it.sourceId in tombstoneIds }
                if (nextCloud.size != cloudCatalogSources.size) {
                    cloudCatalogSources = nextCloud
                    writeCloudCatalogToDisk(nextCloud)
                }

                localCatalogDirty = true
                syncedCatalogHash = null
                publishCombinedStateLocked(notifyLocalChanged = removedLocal != null)
                val keepKeys = _entries.value.mapTo(mutableSetOf()) { it.key }
                runCatching { storage.pruneComicCovers(keepKeys, onlyPrefixes = EXTERNAL_COVER_PREFIXES) }
                catalogChanged = true
            }
        } finally {
            scanControlMutex.withLock { removingSourceIds -= sourceId }
        }
        syncDiskMonitorState()
        if (catalogChanged) onCatalogChanged?.invoke()
    }

    suspend fun rescanAll() = coroutineScope {
        val selfJob = coroutineContext[Job]
        var anyCatalogChanged = false
        mutex.withLock {
            scanControlMutex.withLock {
                activeScanJob = selfJob
                activeScanSourceId = null
            }
            try {
                loadCachedLocked()
                val snapshot = localSources.toList()
                if (snapshot.isEmpty()) return@withLock
                for (source in snapshot) {
                    if (source.isCloudSynced) continue
                    val isRemoving = scanControlMutex.withLock { source.id in removingSourceIds }
                    if (isRemoving) continue
                    scanControlMutex.withLock { activeScanSourceId = source.id }
                    if (rescanSourceLocked(source, showScanningIndicator = (source.lastScannedAtMillis == 0L))) anyCatalogChanged = true
                }
                pruneOrphanCovers()
            } finally {
                scanControlMutex.withLock {
                    if (activeScanJob === selfJob) {
                        activeScanJob = null
                        activeScanSourceId = null
                    }
                }
            }
        }
        if (anyCatalogChanged) onCatalogChanged?.invoke()
    }

    suspend fun rescanSource(sourceId: String) = coroutineScope {
        val selfJob = coroutineContext[Job]
        var catalogChanged = false
        mutex.withLock {
            loadCachedLocked()
            val isRemoving = scanControlMutex.withLock { sourceId in removingSourceIds }
            if (isRemoving) return@withLock
            val source = localSources.firstOrNull { it.id == sourceId } ?: return@withLock
            if (source.isCloudSynced) return@withLock
            scanControlMutex.withLock {
                activeScanJob = selfJob
                activeScanSourceId = sourceId
            }
            try {
                catalogChanged = rescanSourceLocked(source, showScanningIndicator = true)
                pruneOrphanCovers()
            } finally {
                scanControlMutex.withLock {
                    if (activeScanJob === selfJob) {
                        activeScanJob = null
                        activeScanSourceId = null
                    }
                }
            }
        }
        if (catalogChanged) onCatalogChanged?.invoke()
    }

    private suspend fun rescanSourceLocked(
        source: ComicExternalSource,
        showScanningIndicator: Boolean = false,
    ): Boolean = withContext(IoDispatcher) {
        if (showScanningIndicator && _indexingProgress.value == null) {
            _indexingProgress.value = 0 to 0
        }
        try {
        val scan = try {
            access.scanFolder(source)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            AppDiagnostics.recordError(
                tag = "comic",
                event = "library_scan_failed",
                throwable = t,
                reportToTelemetry = true,
            )
            return@withContext false
        }

        val now = clock.now().toEpochMilliseconds()
        if (!scan.isAccessible) {
            if (source.isAccessible) {
                val updatedSource = source.copy(isAccessible = false)
                updateLocalStateLocked(sources = localSources.map { if (it.id == source.id) updatedSource else it })
                writeSourcesToDisk(localSources)
                publishCombinedStateLocked(notifyLocalChanged = true)
            }
            return@withContext false
        }

        val resolvedBookmark = scan.refreshedBookmarkBase64?.takeIf { it.isNotBlank() } ?: source.bookmarkBase64
        val resolvedPath = scan.refreshedPath?.takeIf { it.isNotBlank() } ?: source.path
        val effectiveSource = if (resolvedBookmark != source.bookmarkBase64 || resolvedPath != source.path) {
            source.copy(path = resolvedPath, bookmarkBase64 = resolvedBookmark)
        } else {
            source
        }

        val existingCovers = runCatching { storage.existingComicCoverKeys() }
            .getOrDefault(emptySet())
            .toMutableSet()
        val currentCoverPaths = _coverPaths.value
        val newCoverPaths = HashMap<String, String>()

        // Load portable sidecar index (`.noteelus-comics/index.json`) once if present on the drive.
        val portablePayload = runCatching {
            val bytes = access.readPortableIndexBytes(effectiveSource) ?: return@runCatching null
            if (bytes.size.toLong() > MAX_PORTABLE_INDEX_BYTES) return@runCatching null
            externalJson.decodeFromString<PortableComicIndexPayload>(bytes.decodeToString())
        }.getOrNull()
        val portableByRelPath = HashMap<String, PortableComicIndexEntry>()
        val portableByKey = HashMap<String, PortableComicIndexEntry>()
        if (portablePayload != null) {
            for (pe in portablePayload.entries) {
                if (!isValidPortableComicKey(pe.key)) continue
                portableByRelPath[pe.relativePath] = pe
                portableByKey[pe.key] = pe
            }
        }

        val allEntries = localEntries
        val sourceEntries = allEntries.filter { it.sourceId == source.id }
        val otherEntries = allEntries.filterNot { it.sourceId == source.id }
        val prevByRelPath = HashMap<String, ComicExternalIndexEntry>(sourceEntries.size * 2)
        val prevByKey = HashMap<String, ComicExternalIndexEntry>(sourceEntries.size * 2)
        val remainingPrevByRelPath = LinkedHashMap<String, ComicExternalIndexEntry>(sourceEntries.size * 2)
        for (entry in sourceEntries) {
            prevByRelPath[entry.relativePath] = entry
            prevByKey[entry.key] = entry
            remainingPrevByRelPath[entry.relativePath] = entry
        }

        val total = scan.entries.size
        val isIncrementalRescan = source.lastScannedAtMillis > 0L || sourceEntries.isNotEmpty()
        val resolvedByIndex = arrayOfNulls<ComicExternalIndexEntry>(total)
        val workIndices = ArrayList<Int>()
        val portableSeeded = ArrayList<Pair<Int, ComicExternalIndexEntry>>()
        val neededPortableCoverKeys = HashSet<String>()
        var anyMetadataOrPathChanged = false

        // Phase 1: fast in-memory diff against local index, then portable sidecar index.
        for (idx in 0 until total) {
            val fileEntry = scan.entries[idx]
            val prev = prevByRelPath[fileEntry.relativePath]
            val hasInfo = prev != null && (prev.pageCount > 0 || prev.infoFailed)
            val hasCover = prev != null && (prev.key in existingCovers || prev.coverFailed)
            val statsMatch = prev != null &&
                prev.sizeBytes == fileEntry.sizeBytes &&
                prev.lastModifiedMillis == fileEntry.lastModifiedMillis
            if (statsMatch && prev.key.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX) && hasInfo && hasCover) {
                val resolvedAddedAt = if (prev.addedAtMillis > 0L) {
                    prev.addedAtMillis
                } else {
                    fileEntry.addedAtMillis.takeIf { it > 0L }
                        ?: portableByRelPath[fileEntry.relativePath]?.addedAtMillis?.takeIf { it > 0L }
                        ?: fileEntry.lastModifiedMillis
                }
                resolvedByIndex[idx] = if (prev.uriOrPath != fileEntry.uriOrPath || prev.addedAtMillis != resolvedAddedAt) {
                    anyMetadataOrPathChanged = true
                    prev.copy(uriOrPath = fileEntry.uriOrPath, addedAtMillis = resolvedAddedAt)
                } else {
                    prev
                }
                remainingPrevByRelPath.remove(prev.relativePath)
                if (prev.key in existingCovers && prev.key !in currentCoverPaths) {
                    newCoverPaths[prev.key] = storage.comicCoverPathOf(prev.key)
                }
                continue
            }

            if (prev == null) {
                val portable = portableByRelPath[fileEntry.relativePath]
                val portableMatches = portable != null &&
                    portable.sizeBytes == fileEntry.sizeBytes &&
                    abs(portable.lastModifiedMillis - fileEntry.lastModifiedMillis) <= PORTABLE_MTIME_TOLERANCE_MS &&
                    (portable.pageCount > 0 || portable.infoFailed)
                if (portableMatches) {
                    val seeded = ComicExternalIndexEntry(
                        key = portable.key,
                        sourceId = source.id,
                        relativePath = fileEntry.relativePath,
                        uriOrPath = fileEntry.uriOrPath,
                        fileName = fileEntry.fileName,
                        formatName = fileEntry.format.name,
                        sizeBytes = fileEntry.sizeBytes,
                        lastModifiedMillis = fileEntry.lastModifiedMillis,
                        addedAtMillis = resolveNewEntryAddedAtMillis(
                            fileEntry = fileEntry,
                            portableAddedAtMillis = portable.addedAtMillis,
                            isIncrementalRescan = isIncrementalRescan,
                            lastScannedAtMillis = source.lastScannedAtMillis,
                            nowMillis = now,
                        ),
                        pageCount = portable.pageCount,
                        metadata = portable.metadata,
                        parentFolderName = parentFolderNameOfRelativePath(fileEntry.relativePath),
                        infoFailed = portable.infoFailed,
                        coverFailed = portable.coverFailed,
                    )
                    portableSeeded += idx to seeded
                    if (portable.key !in existingCovers && !portable.coverFailed) {
                        neededPortableCoverKeys += portable.key
                    }
                    continue
                }
            }
            workIndices += idx
        }

        // Stream any needed covers directly from `.noteelus-comics/covers.ncov` in a single sequential pass.
        if (neededPortableCoverKeys.isNotEmpty()) {
            val coverTotal = neededPortableCoverKeys.size
            var importedCovers = 0
            var lastProgressEmitMillis = clock.now().toEpochMilliseconds()
            _indexingProgress.value = 0 to coverTotal
            try {
                runCatching {
                    access.streamPortableCovers(
                        source = effectiveSource,
                        shouldDecode = { key -> key in neededPortableCoverKeys && key !in existingCovers },
                        onCover = { key, jpegBytes ->
                            val savedPath = runCatching { storage.saveComicCover(key, jpegBytes) }.getOrNull()
                            if (savedPath != null) {
                                existingCovers += key
                                newCoverPaths[key] = savedPath
                                importedCovers++
                                val nowEmit = clock.now().toEpochMilliseconds()
                                if (importedCovers == coverTotal || nowEmit - lastProgressEmitMillis >= PROGRESS_EMIT_INTERVAL_MS) {
                                    lastProgressEmitMillis = nowEmit
                                    _indexingProgress.value = importedCovers to coverTotal
                                }
                            }
                            yield()
                        },
                    )
                }
            } finally {
                _indexingProgress.value = null
            }
        }

        var resolvedCount = total - workIndices.size - portableSeeded.size
        var changedSinceLastWrite = 0
        var dirtyEntriesProcessed = 0
        var lastCheckpointMillis = clock.now().toEpochMilliseconds()

        for ((idx, seeded) in portableSeeded) {
            val hasSeededCover = seeded.key in existingCovers || seeded.coverFailed
            if (hasSeededCover) {
                resolvedByIndex[idx] = seeded
                resolvedCount++
                anyMetadataOrPathChanged = true
                if (seeded.key in existingCovers && seeded.key !in currentCoverPaths && seeded.key !in newCoverPaths) {
                    newCoverPaths[seeded.key] = storage.comicCoverPathOf(seeded.key)
                }
            } else {
                workIndices += idx
            }
        }

        suspend fun isSourceRemoved(): Boolean = scanControlMutex.withLock { source.id in removingSourceIds }

        data class CheckpointSnapshot(
            val entries: List<ComicExternalIndexEntry>,
            val sources: List<ComicExternalSource>,
        )

        fun buildCheckpointSnapshotLocked(includeRemaining: Boolean): CheckpointSnapshot {
            if (newCoverPaths.isNotEmpty()) {
                registerCachedCoverPathsBatch(newCoverPaths)
                newCoverPaths.clear()
            }
            val mergedForSource = ArrayList<ComicExternalIndexEntry>(
                resolvedCount + if (includeRemaining) remainingPrevByRelPath.size else 0,
            )
            for (item in resolvedByIndex) {
                if (item != null) mergedForSource += item
            }
            if (includeRemaining) {
                mergedForSource.addAll(remainingPrevByRelPath.values)
            }
            val merged = otherEntries + mergedForSource
            val checkpointSource = source.copy(
                displayName = scan.resolvedDisplayName?.takeIf { it.isNotBlank() } ?: source.displayName,
                path = resolvedPath,
                bookmarkBase64 = resolvedBookmark,
                itemCount = mergedForSource.size,
                isAccessible = true,
            )
            val nextSources = localSources.map { if (it.id == source.id) checkpointSource else it }
            updateLocalStateLocked(sources = nextSources, entries = merged)
            changedSinceLastWrite = 0
            lastCheckpointMillis = clock.now().toEpochMilliseconds()
            return CheckpointSnapshot(entries = merged, sources = nextSources)
        }

        suspend fun writeCheckpointSnapshot(snapshot: CheckpointSnapshot, forceWait: Boolean) {
            if (forceWait) {
                checkpointDiskMutex.withLock {
                    if (isSourceRemoved()) return
                    writeIndexToDisk(snapshot.entries)
                    writeSourcesToDisk(snapshot.sources)
                    publishCombinedStateLocked()
                }
            } else if (checkpointDiskMutex.tryLock()) {
                try {
                    if (!isSourceRemoved()) {
                        writeIndexToDisk(snapshot.entries)
                        writeSourcesToDisk(snapshot.sources)
                        publishCombinedStateLocked()
                    }
                } finally {
                    checkpointDiskMutex.unlock()
                }
            }
        }

        // Phase 2: only process files that are new, changed, moved, legacy-keyed, or missing cache.
        // Uses single-open indexEntry() and bounded parallelism (INDEX_PARALLELISM = 2) on IoDispatcher.
        if (workIndices.isNotEmpty()) {
            val workTotal = workIndices.size
            val stateMutex = Mutex()
            val semaphore = Semaphore(INDEX_PARALLELISM)
            var completedWork = 0
            var lastProgressEmitMillis = clock.now().toEpochMilliseconds()
            _indexingProgress.value = 0 to workTotal
            try {
                coroutineScope {
                    workIndices.map { idx ->
                        async(IoDispatcher) {
                            semaphore.withPermit {
                                yield()
                                if (isSourceRemoved()) return@withPermit
                                val fileEntry = scan.entries[idx]
                                val prevByPath = prevByRelPath[fileEntry.relativePath]
                                val pathStatsUnchanged = prevByPath != null &&
                                    prevByPath.sizeBytes == fileEntry.sizeBytes &&
                                    prevByPath.lastModifiedMillis == fileEntry.lastModifiedMillis

                                val resolvedKey = if (pathStatsUnchanged && prevByPath.key.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX)) {
                                    prevByPath.key
                                } else {
                                    try {
                                        access.computeFingerprint(fileEntry, effectiveSource) ?: fileEntry.key
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Throwable) {
                                        fileEntry.key
                                    }
                                }

                                val prev = prevByPath ?: prevByKey[resolvedKey]
                                val sameContent = prev != null &&
                                    prev.sizeBytes == fileEntry.sizeBytes &&
                                    if (prev === prevByPath) {
                                        prev.lastModifiedMillis == fileEntry.lastModifiedMillis
                                    } else {
                                        prev.key == resolvedKey && resolvedKey.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX)
                                    }

                                // Automatically migrate legacy `ext_...` entries (and their cached covers) to `fp_...`.
                                // When an already-fingerprinted archive is edited in place (new fingerprint at the same
                                // path), keep migrating reading state/metadata but re-extract the new cover instead of
                                // copying the stale cover from the old archive.
                                val contentModifiedAtSamePath = prev != null &&
                                    prev === prevByPath &&
                                    !sameContent &&
                                    prev.key.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX)
                                val keyMigrated = prev != null && prev.key != resolvedKey
                                var migratedCoverPath: String? = null
                                if (keyMigrated) {
                                    val shouldCopyOldCover = !contentModifiedAtSamePath && stateMutex.withLock {
                                        prev.key in existingCovers && resolvedKey !in existingCovers
                                    }
                                    if (shouldCopyOldCover) {
                                        val oldBytes = runCatching { storage.readComicCoverBytes(prev.key) }.getOrNull()
                                        if (oldBytes != null) {
                                            migratedCoverPath = runCatching { storage.saveComicCover(resolvedKey, oldBytes) }.getOrNull()
                                        }
                                    }
                                    runCatching { onMigrateComicKey?.invoke(prev.key, resolvedKey) }
                                }

                                val portableMatch = if (prev == null) {
                                    portableByKey[resolvedKey]?.takeIf { it.sizeBytes == fileEntry.sizeBytes }
                                } else {
                                    null
                                }
                                val infoReady = (sameContent && (prev.pageCount > 0 || prev.infoFailed)) ||
                                    (portableMatch != null && (portableMatch.pageCount > 0 || portableMatch.infoFailed))
                                val coverExists = !contentModifiedAtSamePath &&
                                    (migratedCoverPath != null || stateMutex.withLock { resolvedKey in existingCovers })
                                val coverReady = coverExists ||
                                    (sameContent && prev.coverFailed) ||
                                    (portableMatch != null && portableMatch.coverFailed)
                                val parentFolder = parentFolderNameOfRelativePath(fileEntry.relativePath)
                                val resolvedAddedAt = when {
                                    prev != null && prev.addedAtMillis > 0L -> prev.addedAtMillis
                                    prev != null ->
                                        fileEntry.addedAtMillis.takeIf { it > 0L }
                                            ?: portableMatch?.addedAtMillis?.takeIf { it > 0L }
                                            ?: fileEntry.lastModifiedMillis
                                    else -> resolveNewEntryAddedAtMillis(
                                        fileEntry = fileEntry,
                                        portableAddedAtMillis = portableMatch?.addedAtMillis ?: 0L,
                                        isIncrementalRescan = isIncrementalRescan,
                                        lastScannedAtMillis = source.lastScannedAtMillis,
                                        nowMillis = now,
                                    )
                                }

                                val indexedEntry: ComicExternalIndexEntry
                                val entryModified: Boolean
                                var savedCoverPath: String? = migratedCoverPath

                                if (infoReady && coverReady) {
                                    val reused = if (prev != null) {
                                        prev.copy(
                                            key = resolvedKey,
                                            relativePath = fileEntry.relativePath,
                                            uriOrPath = fileEntry.uriOrPath,
                                            fileName = fileEntry.fileName,
                                            formatName = fileEntry.format.name,
                                            sizeBytes = fileEntry.sizeBytes,
                                            lastModifiedMillis = fileEntry.lastModifiedMillis,
                                            addedAtMillis = resolvedAddedAt,
                                            parentFolderName = parentFolder,
                                        )
                                    } else {
                                        val pm = portableMatch!!
                                        ComicExternalIndexEntry(
                                            key = resolvedKey,
                                            sourceId = source.id,
                                            relativePath = fileEntry.relativePath,
                                            uriOrPath = fileEntry.uriOrPath,
                                            fileName = fileEntry.fileName,
                                            formatName = fileEntry.format.name,
                                            sizeBytes = fileEntry.sizeBytes,
                                            lastModifiedMillis = fileEntry.lastModifiedMillis,
                                            addedAtMillis = resolvedAddedAt,
                                            pageCount = pm.pageCount,
                                            metadata = pm.metadata,
                                            parentFolderName = parentFolder,
                                            infoFailed = pm.infoFailed,
                                            coverFailed = pm.coverFailed,
                                        )
                                    }
                                    indexedEntry = reused
                                    entryModified = prev == null || reused != prev
                                } else {
                                    val metaResult = try {
                                        access.indexEntry(
                                            entry = fileEntry,
                                            source = effectiveSource,
                                            opener = opener,
                                            needInfo = !infoReady,
                                            needCover = !coverReady,
                                            coverMaxWidthPx = COVER_THUMB_WIDTH_PX,
                                        )
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Throwable) {
                                        null
                                    }

                                    var pageCount = when {
                                        sameContent -> prev.pageCount
                                        portableMatch != null -> portableMatch.pageCount
                                        else -> 0
                                    }
                                    var metaDto = when {
                                        sameContent -> prev.metadata
                                        portableMatch != null -> portableMatch.metadata
                                        else -> null
                                    }
                                    var infoFailed = when {
                                        sameContent -> prev.infoFailed
                                        portableMatch != null -> portableMatch.infoFailed
                                        else -> false
                                    }
                                    if (!infoReady) {
                                        val info = metaResult?.info
                                        if (info != null && info.pageCount > 0) {
                                            pageCount = info.pageCount
                                            metaDto = info.metadata?.toExternalDto()
                                            infoFailed = false
                                        } else {
                                            if (info != null) {
                                                pageCount = info.pageCount
                                                metaDto = info.metadata?.toExternalDto()
                                            }
                                            infoFailed = true
                                        }
                                    }

                                    var coverFailed = when {
                                        sameContent -> prev.coverFailed
                                        portableMatch != null -> portableMatch.coverFailed
                                        else -> false
                                    }
                                    if (!coverReady) {
                                        val coverImg = metaResult?.cover
                                        val jpeg = coverImg?.let {
                                            encodeComicBitmapToJpeg(it.picture, normalizedCrop = null, quality = COVER_THUMB_JPEG_QUALITY)
                                        }
                                        val storedPath = jpeg?.let { bytes ->
                                            runCatching { storage.saveComicCover(resolvedKey, bytes) }.getOrNull()
                                        }
                                        if (storedPath != null) {
                                            savedCoverPath = storedPath
                                            coverFailed = false
                                        } else {
                                            coverFailed = true
                                        }
                                    }

                                    indexedEntry = ComicExternalIndexEntry(
                                        key = resolvedKey,
                                        sourceId = source.id,
                                        relativePath = fileEntry.relativePath,
                                        uriOrPath = fileEntry.uriOrPath,
                                        fileName = fileEntry.fileName,
                                        formatName = fileEntry.format.name,
                                        sizeBytes = fileEntry.sizeBytes,
                                        lastModifiedMillis = fileEntry.lastModifiedMillis,
                                        addedAtMillis = resolvedAddedAt,
                                        pageCount = pageCount,
                                        metadata = metaDto,
                                        parentFolderName = parentFolder,
                                        infoFailed = infoFailed,
                                        coverFailed = coverFailed,
                                    )
                                    entryModified = true
                                }

                                val pendingSnapshot = stateMutex.withLock {
                                    if (savedCoverPath != null) {
                                        existingCovers += resolvedKey
                                        newCoverPaths[resolvedKey] = savedCoverPath
                                    } else if (coverExists && resolvedKey !in currentCoverPaths) {
                                        newCoverPaths[resolvedKey] = storage.comicCoverPathOf(resolvedKey)
                                    }
                                    if (entryModified) {
                                        anyMetadataOrPathChanged = true
                                        changedSinceLastWrite++
                                        dirtyEntriesProcessed++
                                    }
                                    resolvedByIndex[idx] = indexedEntry
                                    resolvedCount++
                                    if (prev != null) {
                                        remainingPrevByRelPath.remove(prev.relativePath)
                                    }
                                    completedWork++
                                    val nowEmit = clock.now().toEpochMilliseconds()
                                    if (completedWork == workTotal || nowEmit - lastProgressEmitMillis >= PROGRESS_EMIT_INTERVAL_MS) {
                                        lastProgressEmitMillis = nowEmit
                                        _indexingProgress.value = completedWork to workTotal
                                    }
                                    if (changedSinceLastWrite >= INDEX_SAVE_BATCH_SIZE &&
                                        nowEmit - lastCheckpointMillis >= CHECKPOINT_MIN_INTERVAL_MS &&
                                        !isSourceRemoved()
                                    ) {
                                        buildCheckpointSnapshotLocked(includeRemaining = true)
                                    } else {
                                        null
                                    }
                                }
                                if (pendingSnapshot != null) {
                                    writeCheckpointSnapshot(pendingSnapshot, forceWait = false)
                                }
                            }
                        }
                    }.awaitAll()
                }
            } finally {
                _indexingProgress.value = null
                val finalSnapshot = stateMutex.withLock {
                    if (changedSinceLastWrite > 0 && resolvedCount < total && !isSourceRemoved()) {
                        buildCheckpointSnapshotLocked(includeRemaining = true)
                    } else {
                        null
                    }
                }
                if (finalSnapshot != null) {
                    withContext(NonCancellable) {
                        writeCheckpointSnapshot(finalSnapshot, forceWait = true)
                    }
                }
            }
        }

        if (isSourceRemoved()) return@withContext false

        if (newCoverPaths.isNotEmpty()) {
            registerCachedCoverPathsBatch(newCoverPaths)
            newCoverPaths.clear()
        }

        val finalForSource = ArrayList<ComicExternalIndexEntry>(total)
        for (item in resolvedByIndex) {
            if (item != null) finalForSource += item
        }
        val entriesChanged = anyMetadataOrPathChanged ||
            dirtyEntriesProcessed > 0 ||
            total != sourceEntries.size ||
            remainingPrevByRelPath.isNotEmpty()
        val resolvedDisplay = scan.resolvedDisplayName?.takeIf { it.isNotBlank() } ?: source.displayName
        val sourceMetaChanged = !source.isAccessible ||
            source.itemCount != finalForSource.size ||
            source.displayName != resolvedDisplay ||
            resolvedBookmark != source.bookmarkBase64 ||
            resolvedPath != source.path

        val nextFinalEntries = if (entriesChanged) {
            (otherEntries + finalForSource).also { writeIndexToDisk(it) }
        } else {
            localEntries
        }
        if (entriesChanged || sourceMetaChanged) {
            val updatedSource = source.copy(
                displayName = resolvedDisplay,
                path = resolvedPath,
                bookmarkBase64 = resolvedBookmark,
                lastScannedAtMillis = now,
                itemCount = finalForSource.size,
                isAccessible = true,
            )
            val nextSources = localSources.map { if (it.id == source.id) updatedSource else it }
            updateLocalStateLocked(sources = nextSources, entries = nextFinalEntries)
            writeSourcesToDisk(localSources)
            if (entriesChanged) {
                localCatalogDirty = true
                syncedCatalogHash = null
            }
            publishCombinedStateLocked(notifyLocalChanged = true)
        }

        // Best-effort export of portable sidecar cache (`.noteelus-comics/`) so other devices
        // connecting this same drive import entries and cover thumbnails in seconds.
        // In production (scope != null), run detached in the background so scanning finishes immediately.
        if (!isSourceRemoved() && finalForSource.isNotEmpty()) {
            val existingCoversSnapshot = HashSet(existingCovers)
            val appScope = scope
            if (appScope != null) {
                scanControlMutex.withLock {
                    portableExportJobs.remove(source.id)?.cancel()
                    if (source.id !in removingSourceIds) {
                        lateinit var job: Job
                        job = appScope.launch(IoDispatcher) {
                            try {
                                exportPortableCacheIfNeeded(
                                    source = effectiveSource,
                                    finalForSource = finalForSource,
                                    existingCovers = existingCoversSnapshot,
                                    portablePayload = portablePayload,
                                )
                            } finally {
                                scanControlMutex.withLock {
                                    if (portableExportJobs[source.id] === job) {
                                        portableExportJobs.remove(source.id)
                                    }
                                }
                            }
                        }
                        portableExportJobs[source.id] = job
                    }
                }
            } else {
                exportPortableCacheIfNeeded(
                    source = effectiveSource,
                    finalForSource = finalForSource,
                    existingCovers = existingCoversSnapshot,
                    portablePayload = portablePayload,
                )
            }
        }
        entriesChanged
        } finally {
            if (_indexingProgress.value == (0 to 0)) {
                _indexingProgress.value = null
            }
        }
    }

    private suspend fun exportPortableCacheIfNeeded(
        source: ComicExternalSource,
        finalForSource: List<ComicExternalIndexEntry>,
        existingCovers: Set<String>,
        portablePayload: PortableComicIndexPayload?,
    ) = portableExportMutex.withLock {
        suspend fun isRemoved(): Boolean = scanControlMutex.withLock { source.id in removingSourceIds }
        if (isRemoved()) return@withLock

        val currentPortableEntries = finalForSource.mapNotNull { entry ->
            if (!isValidPortableComicKey(entry.key)) return@mapNotNull null
            PortableComicIndexEntry(
                key = entry.key,
                relativePath = entry.relativePath,
                fileName = entry.fileName,
                formatName = entry.formatName,
                sizeBytes = entry.sizeBytes,
                lastModifiedMillis = entry.lastModifiedMillis,
                addedAtMillis = entry.effectiveAddedAtMillis,
                pageCount = entry.pageCount,
                metadata = entry.metadata,
                infoFailed = entry.infoFailed,
                coverFailed = entry.coverFailed,
            )
        }
        if (currentPortableEntries.isEmpty() || isRemoved()) return@withLock

        val currentCoverKeys = currentPortableEntries.asSequence()
            .map { it.key }
            .filter { it in existingCovers }
            .distinct()
            .sorted()
            .toList()
        val currentCoverKeysHash = sha256Hex(currentCoverKeys.joinToString("\n"))
        val coversNeedWrite = portablePayload == null || portablePayload.coverKeysHash != currentCoverKeysHash
        var effectiveCoverKeysHash = portablePayload?.coverKeysHash.orEmpty()
        if (coversNeedWrite) {
            var readCounter = 0
            val wroteCovers = runCatching {
                access.writePortableCovers(source, currentCoverKeys) { key ->
                    if (isRemoved()) return@writePortableCovers null
                    if ((++readCounter and 7) == 0) yield()
                    runCatching { storage.readComicCoverBytes(key) }.getOrNull()
                }
            }.getOrDefault(false)
            if (wroteCovers) {
                effectiveCoverKeysHash = currentCoverKeysHash
            }
        } else {
            effectiveCoverKeysHash = currentCoverKeysHash
        }
        if (isRemoved()) return@withLock

        val indexNeedsWrite = portablePayload == null ||
            portablePayload.coverKeysHash != effectiveCoverKeysHash ||
            !portableEntriesEquivalent(portablePayload.entries, currentPortableEntries)
        if (indexNeedsWrite) {
            val payloadBytes = externalJson.encodeToString(
                PortableComicIndexPayload.serializer(),
                PortableComicIndexPayload(
                    schemaVersion = 1,
                    coverKeysHash = effectiveCoverKeysHash,
                    entries = currentPortableEntries,
                ),
            ).encodeToByteArray()
            if (!isRemoved()) {
                runCatching { access.writePortableIndexBytes(source, payloadBytes) }
            }
        }
    }

    suspend fun getOrCacheCoverPath(
        entry: ComicExternalIndexEntry,
        maxWidthPx: Int = COVER_THUMB_WIDTH_PX,
    ): String? = withContext(IoDispatcher) {
        _coverPaths.value[entry.key]?.let { return@withContext it }
        if (runCatching { storage.comicCoverExists(entry.key) }.getOrDefault(false)) {
            return@withContext storage.comicCoverPathOf(entry.key).also {
                registerCachedCoverPath(entry.key, it)
            }
        }
        val source = _sources.value.firstOrNull { it.id == entry.sourceId } ?: return@withContext null
        if (source.isCloudSynced || !source.isAccessible) return@withContext null
        coverRenderSemaphore.withPermit {
            yield()
            _coverPaths.value[entry.key]?.let { return@withPermit it }
            cacheCoverInternal(entry.key, entry.toFileEntry(), source, maxWidthPx)?.also {
                registerCachedCoverPath(entry.key, it)
            }
        }
    }

    private suspend fun cacheCoverInternal(
        cacheKey: String,
        fileEntry: ComicExternalFileEntry,
        source: ComicExternalSource,
        maxWidthPx: Int = COVER_THUMB_WIDTH_PX,
    ): String? {
        val img = try {
            access.renderCover(fileEntry, source, opener, maxWidthPx)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        } ?: return null
        val jpeg = encodeComicBitmapToJpeg(img.picture, normalizedCrop = null, quality = COVER_THUMB_JPEG_QUALITY)
            ?: return null
        return runCatching { storage.saveComicCover(cacheKey, jpeg) }.getOrNull()
    }

    // ---- Cloud-backing local file opener ----

    suspend fun openLocalComicForCloudUpload(comicKey: String): LocalComicUploadSource? = withContext(IoDispatcher) {
        if (!comicKey.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX)) return@withContext null
        val candidates = mutex.withLock {
            loadCachedLocked()
            val sourcesById = localSources
                .filter { !it.isCloudSynced && !it.isLanRemote }
                .associateBy { it.id }
            if (sourcesById.isEmpty()) return@withLock emptyList()
            localEntries.mapNotNull { entry ->
                if (entry.key != comicKey) return@mapNotNull null
                val src = sourcesById[entry.sourceId] ?: return@mapNotNull null
                entry to src
            }
        }
        for ((entry, source) in candidates) {
            val accessible = runCatching { access.probeAccessible(source) }.getOrNull() ?: source.isAccessible
            if (!accessible) continue
            val randomAccess = runCatching { access.openRandomAccess(entry.toFileEntry(), source) }.getOrNull()
                ?: continue
            if (randomAccess.size <= 0L) {
                runCatching { randomAccess.close() }
                continue
            }
            val ext = entry.format.extension.ifBlank {
                entry.fileName.substringAfterLast('.', "cbz").lowercase()
            }
            return@withContext LocalComicUploadSource(
                comicKey = comicKey,
                fileName = entry.fileName,
                ext = ext,
                sizeBytes = randomAccess.size,
                randomAccess = randomAccess,
            )
        }
        null
    }

    suspend fun resolveIgnoredOngoingComicKeys(ignoredContinueKeys: Set<String>): Set<String> = mutex.withLock {
        if (ignoredContinueKeys.isEmpty()) return@withLock emptySet()
        loadCachedLocked()
        val ignored = HashSet<String>()
        fun checkEntry(key: String, sourceId: String, relativePath: String) {
            if (!key.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX)) return
            if (isContinueKeyIgnored("item:$key", ignoredContinueKeys)) {
                ignored += key
                return
            }
            val rel = relativePath.replace('\\', '/')
            val slash = rel.lastIndexOf('/')
            if (slash > 0) {
                val seriesKey = "series:$sourceId|${rel.substring(0, slash).lowercase()}"
                if (isContinueKeyIgnored(seriesKey, ignoredContinueKeys)) {
                    ignored += key
                }
            }
        }
        for (entry in localEntries) checkEntry(entry.key, entry.sourceId, entry.relativePath)
        for (cloud in cloudCatalogSources) {
            if (cloud.deletedAtMillis != null) continue
            for (entry in cloud.entries) checkEntry(entry.key, cloud.sourceId, entry.relativePath)
        }
        ignored
    }

    // ---- ComicCoverSyncBridge ----

    override suspend fun listLocalCoverKeysPrioritized(): List<String> {
        val existingKeys = existingLocalCoverKeys()
        return listLocalCoverKeysPrioritized(existingKeys)
    }

    override suspend fun listLocalCoverKeysPrioritized(existingKeys: Set<String>): List<String> = mutex.withLock {
        loadCachedLocked()
        if (existingKeys.isEmpty()) return@withLock emptyList()
        // Include locally cached covers even when an external drive is currently unplugged:
        // existingKeys guarantees every key is physically present in local SSD storage.
        val localSourceIds = localSources
            .filter { !it.isCloudSynced && !it.isLanRemote }
            .mapTo(HashSet()) { it.id }
        if (localSourceIds.isEmpty()) return@withLock emptyList()

        val candidates = localEntries
            .filter { it.sourceId in localSourceIds && it.key in existingKeys && isSafeComicCoverKey(it.key) }
            .sortedWith(compareBy<ComicExternalIndexEntry> { it.relativePath }.thenBy { it.key })

        val seenSeries = HashSet<String>()
        val seenKeys = HashSet<String>()
        val leads = ArrayList<String>()
        val rest = ArrayList<String>()
        for (entry in candidates) {
            if (!seenKeys.add(entry.key)) continue
            val groupKey = entry.metadata?.series?.takeIf { it.isNotBlank() }
                ?: entry.parentFolderName?.takeIf { it.isNotBlank() }
                ?: entry.relativePath
            if (seenSeries.add(groupKey.lowercase())) {
                leads += entry.key
            } else {
                rest += entry.key
            }
        }
        leads + rest
    }

    override suspend fun readCoverBytesForCloudPack(comicKey: String): ByteArray? = withContext(IoDispatcher) {
        if (!isSafeComicCoverKey(comicKey)) return@withContext null
        val raw = try {
            storage.readComicCoverBytes(comicKey)
        } catch (c: CancellationException) {
            throw c
        } catch (_: Throwable) {
            null
        } ?: return@withContext null
        if (raw.isEmpty()) return@withContext null
        if (raw.size <= 20_000) return@withContext raw
        val compact = runCatching { downscaleComicJpeg(raw, maxWidthPx = 220, quality = 72) }.getOrNull()
        if (compact != null && compact.isNotEmpty() && compact.size < raw.size) compact else raw
    }

    override suspend fun existingLocalCoverKeys(): Set<String> =
        runCatching { storage.existingComicCoverKeys() }.getOrDefault(emptySet())

    override suspend fun saveCloudCoversBatch(covers: Map<String, ByteArray>): Int = withContext(IoDispatcher) {
        if (covers.isEmpty()) return@withContext 0
        val valid = HashMap<String, ByteArray>(covers.size)
        for ((key, bytes) in covers) {
            if (isSafeComicCoverKey(key) && bytes.isNotEmpty()) {
                valid[key] = bytes
            }
        }
        if (valid.isEmpty()) return@withContext 0
        val knownExistingKeys = _coverPaths.value.keys
        val savedPaths = try {
            storage.saveComicCoverBatch(valid, existingKeys = knownExistingKeys)
        } catch (c: CancellationException) {
            throw c
        } catch (_: Throwable) {
            emptyMap()
        }
        if (savedPaths.isNotEmpty()) {
            registerCachedCoverPathsBatch(savedPaths)
        }
        savedPaths.size
    }

    override suspend fun knownLiveCatalogCoverKeys(): Set<String>? = mutex.withLock {
        loadCachedLocked()
        if (localSources.isEmpty() && cloudCatalogSources.isEmpty() && lanRemoteCatalog == null) {
            return@withLock null
        }
        val keys = HashSet<String>(localEntries.size + 64)
        for (entry in localEntries) keys += entry.key
        for (cloud in cloudCatalogSources) {
            if (cloud.deletedAtMillis != null) continue
            for (ce in cloud.entries) keys += ce.key
        }
        lanRemoteCatalog?.entries?.forEach { keys += it.key }
        keys
    }

    private suspend fun pruneOrphanCovers() {
        val keepKeys = _entries.value.mapTo(mutableSetOf()) { it.key }
        _coverPaths.update { it.filterKeys { k -> k in keepKeys } }
        runCatching { storage.pruneComicCovers(keepKeys, onlyPrefixes = EXTERNAL_COVER_PREFIXES) }
    }

    private suspend fun readSourcesFromDisk(): List<ComicExternalSource> {
        val bytes = runCatching { storage.readFile("${storage.getStoragePath()}/$COMIC_EXTERNAL_SOURCES_FILE") }.getOrNull()
            ?: return emptyList()
        return runCatching {
            externalJson.decodeFromString<ComicExternalSourcesPayload>(bytes.decodeToString()).sources
        }.getOrDefault(emptyList())
    }

    private suspend fun writeSourcesToDisk(sources: List<ComicExternalSource>) {
        val payload = ComicExternalSourcesPayload(sources = sources)
        val bytes = externalJson.encodeToString(ComicExternalSourcesPayload.serializer(), payload).encodeToByteArray()
        runCatching { storage.saveFileNamed(COMIC_EXTERNAL_SOURCES_FILE, bytes) }
    }

    private suspend fun readIndexFromDisk(): List<ComicExternalIndexEntry> {
        val bytes = runCatching { storage.readFile("${storage.getStoragePath()}/$COMIC_EXTERNAL_INDEX_FILE") }.getOrNull()
            ?: return emptyList()
        return runCatching {
            externalJson.decodeFromString<ComicExternalIndexPayload>(bytes.decodeToString()).entries
        }.getOrDefault(emptyList())
    }

    private suspend fun writeIndexToDisk(entries: List<ComicExternalIndexEntry>) {
        val payload = ComicExternalIndexPayload(entries = entries)
        val bytes = externalJson.encodeToString(ComicExternalIndexPayload.serializer(), payload).encodeToByteArray()
        runCatching { storage.saveFileNamed(COMIC_EXTERNAL_INDEX_FILE, bytes) }
    }

    private suspend fun readCloudCatalogFromDisk(): List<CloudComicSourceCatalogDto> {
        val bytes = runCatching { storage.readFile("${storage.getStoragePath()}/$COMIC_EXTERNAL_CLOUD_CATALOG_FILE") }.getOrNull()
            ?: return emptyList()
        return runCatching {
            externalJson.decodeFromString<CloudComicCatalogPayload>(bytes.decodeToString()).sources
        }.getOrDefault(emptyList())
    }

    private suspend fun writeCloudCatalogToDisk(sources: List<CloudComicSourceCatalogDto>) {
        val payload = CloudComicCatalogPayload(sources = sources)
        val bytes = externalJson.encodeToString(CloudComicCatalogPayload.serializer(), payload).encodeToByteArray()
        runCatching { storage.saveFileNamed(COMIC_EXTERNAL_CLOUD_CATALOG_FILE, bytes) }
    }

    private suspend fun readTombstonesFromDisk(): Map<String, Long> {
        val bytes = runCatching { storage.readFile("${storage.getStoragePath()}/$COMIC_EXTERNAL_TOMBSTONES_FILE") }.getOrNull()
            ?: return emptyMap()
        return runCatching {
            externalJson.decodeFromString<ComicExternalTombstonesPayload>(bytes.decodeToString()).deletedAtBySourceId
        }.getOrDefault(emptyMap())
    }

    private suspend fun writeTombstonesToDisk(tombstones: Map<String, Long>) {
        val payload = ComicExternalTombstonesPayload(deletedAtBySourceId = tombstones)
        val bytes = externalJson.encodeToString(ComicExternalTombstonesPayload.serializer(), payload).encodeToByteArray()
        runCatching { storage.saveFileNamed(COMIC_EXTERNAL_TOMBSTONES_FILE, bytes) }
    }
}

private fun ComicExternalMetadataDto.toCloudMetadataDto(): CloudComicMetadataDto = CloudComicMetadataDto(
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
    manga = manga,
    pageCount = pageCount,
)

private fun ComicExternalMetadataDto.toLanMetadataDto(): ComicLanMetadataDto = ComicLanMetadataDto(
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
    manga = manga,
    pageCount = pageCount,
)

private fun ComicLanMetadataDto.toExternalMetadataDto(): ComicExternalMetadataDto = ComicExternalMetadataDto(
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
    manga = manga,
    pageCount = pageCount,
)

private fun CloudComicMetadataDto.toExternalMetadataDto(): ComicExternalMetadataDto = ComicExternalMetadataDto(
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
    manga = manga,
    pageCount = pageCount,
)
