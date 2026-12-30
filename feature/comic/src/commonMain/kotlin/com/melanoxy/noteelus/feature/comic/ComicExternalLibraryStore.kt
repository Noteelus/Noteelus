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
import com.melanoxy.noteelus.core.platform.encodeComicBitmapToJpeg
import com.melanoxy.noteelus.core.platform.isValidPortableComicKey
import com.melanoxy.noteelus.core.platform.parentFolderNameOfRelativePath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
private const val COVER_THUMB_WIDTH_PX = 320
private const val COVER_THUMB_JPEG_QUALITY = 80
private const val INDEX_SAVE_BATCH_SIZE = 200
private const val CHECKPOINT_MIN_INTERVAL_MS = 10_000L
private const val PROGRESS_EMIT_INTERVAL_MS = 250L
private const val INDEX_PARALLELISM = 2
private const val COVER_RENDER_PARALLELISM = 2
private const val DEFAULT_AUTO_REFRESH_INTERVAL_MS = 5 * 60_000L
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

    fun toFileEntry(): ComicExternalFileEntry = ComicExternalFileEntry(
        sourceId = sourceId,
        relativePath = relativePath,
        uriOrPath = uriOrPath,
        fileName = fileName,
        format = format,
        sizeBytes = sizeBytes,
        lastModifiedMillis = lastModifiedMillis,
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
    val pageCount: Int = 0,
    val metadata: ComicExternalMetadataDto? = null,
    val infoFailed: Boolean = false,
    val coverFailed: Boolean = false,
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
) {
    private val mutex = Mutex()
    private val scanControlMutex = Mutex()
    private val checkpointDiskMutex = Mutex()
    private val portableExportMutex = Mutex()
    private val coverRenderSemaphore = Semaphore(COVER_RENDER_PARALLELISM)
    private var loadedFromDisk = false
    private var lastCompletedRescanMillis = 0L
    private var activeScanJob: Job? = null
    private var activeScanSourceId: String? = null
    private val portableExportJobs = mutableMapOf<String, Job>()
    private val removingSourceIds = mutableSetOf<String>()

    private val _sources = MutableStateFlow<List<ComicExternalSource>>(emptyList())
    val sources: StateFlow<List<ComicExternalSource>> = _sources.asStateFlow()

    private val _entries = MutableStateFlow<List<ComicExternalIndexEntry>>(emptyList())
    val entries: StateFlow<List<ComicExternalIndexEntry>> = _entries.asStateFlow()

    private val _coverPaths = MutableStateFlow<Map<String, String>>(emptyMap())
    val coverPaths: StateFlow<Map<String, String>> = _coverPaths.asStateFlow()

    private val _indexingProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val indexingProgress: StateFlow<Pair<Int, Int>?> = _indexingProgress.asStateFlow()

    val isSupported: Boolean get() = access.isSupported

    fun formatDisplayPath(source: ComicExternalSource): String = access.formatDisplayPath(source)

    suspend fun loadCached(force: Boolean = false) = mutex.withLock {
        loadCachedLocked(force)
    }

    private suspend fun loadCachedLocked(force: Boolean = false) = withContext(IoDispatcher) {
        if (loadedFromDisk && !force) return@withContext
        val loadedSources = readSourcesFromDisk()
        val sourceIds = loadedSources.mapTo(HashSet(loadedSources.size)) { it.id }
        val loadedEntries = readIndexFromDisk().filter { entry -> entry.sourceId in sourceIds }
        val existingCovers = runCatching { storage.existingComicCoverKeys() }.getOrDefault(emptySet())
        val covers = HashMap<String, String>(minOf(loadedEntries.size, existingCovers.size))
        for (entry in loadedEntries) {
            if (entry.key in existingCovers) {
                covers[entry.key] = storage.comicCoverPathOf(entry.key)
            }
        }
        _sources.value = loadedSources
        _entries.value = loadedEntries
        _coverPaths.value = covers
        loadedFromDisk = true
    }

    suspend fun ensureLoadedAndRefresh(minIntervalMillis: Long = DEFAULT_AUTO_REFRESH_INTERVAL_MS) {
        loadCached()
        val now = clock.now().toEpochMilliseconds()
        val scanAlreadyRunning = scanControlMutex.withLock { activeScanJob?.isActive == true }
        if (scanAlreadyRunning) return
        if (lastCompletedRescanMillis > 0L && now - lastCompletedRescanMillis < minIntervalMillis) return
        val appScope = scope
        if (appScope != null) {
            launchRescanAll()
        } else {
            rescanAll()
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

    suspend fun addFolder(): ComicExternalSource? {
        if (!access.isSupported) return null
        val picked = access.pickFolder() ?: return null
        val target = mutex.withLock {
            loadCachedLocked()
            val existing = _sources.value.firstOrNull { it.id == picked.id || it.path == picked.path }
            if (existing != null) {
                existing
            } else {
                val nextSources = _sources.value + picked
                _sources.value = nextSources
                writeSourcesToDisk(nextSources)
                picked
            }
        }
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
        try {
            mutex.withLock {
                loadCachedLocked()
                val removed = _sources.value.firstOrNull { it.id == sourceId } ?: return@withLock
                runCatching { access.releaseFolder(removed) }
                val nextSources = _sources.value.filterNot { it.id == sourceId }
                val nextEntries = _entries.value.filterNot { it.sourceId == sourceId }
                _sources.value = nextSources
                _entries.value = nextEntries
                val keepKeys = nextEntries.mapTo(mutableSetOf()) { it.key }
                _coverPaths.value = _coverPaths.value.filterKeys { it in keepKeys }
                writeSourcesToDisk(nextSources)
                writeIndexToDisk(nextEntries)
                runCatching { storage.pruneComicCovers(keepKeys, onlyPrefixes = EXTERNAL_COVER_PREFIXES) }
            }
        } finally {
            scanControlMutex.withLock { removingSourceIds -= sourceId }
        }
    }

    suspend fun rescanAll() = coroutineScope {
        val selfJob = coroutineContext[Job]
        mutex.withLock {
            scanControlMutex.withLock {
                activeScanJob = selfJob
                activeScanSourceId = null
            }
            try {
                loadCachedLocked()
                val snapshot = _sources.value
                if (snapshot.isEmpty()) return@withLock
                for (source in snapshot) {
                    val isRemoving = scanControlMutex.withLock { source.id in removingSourceIds }
                    if (isRemoving) continue
                    scanControlMutex.withLock { activeScanSourceId = source.id }
                    rescanSourceLocked(source)
                }
                pruneOrphanCovers()
                lastCompletedRescanMillis = clock.now().toEpochMilliseconds()
            } finally {
                scanControlMutex.withLock {
                    if (activeScanJob === selfJob) {
                        activeScanJob = null
                        activeScanSourceId = null
                    }
                }
            }
        }
    }

    suspend fun rescanSource(sourceId: String) = coroutineScope {
        val selfJob = coroutineContext[Job]
        mutex.withLock {
            loadCachedLocked()
            val isRemoving = scanControlMutex.withLock { sourceId in removingSourceIds }
            if (isRemoving) return@withLock
            val source = _sources.value.firstOrNull { it.id == sourceId } ?: return@withLock
            scanControlMutex.withLock {
                activeScanJob = selfJob
                activeScanSourceId = sourceId
            }
            try {
                rescanSourceLocked(source)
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
    }

    private suspend fun rescanSourceLocked(source: ComicExternalSource) = withContext(IoDispatcher) {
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
            return@withContext
        }

        val now = clock.now().toEpochMilliseconds()
        if (!scan.isAccessible) {
            if (source.isAccessible) {
                val updatedSource = source.copy(isAccessible = false)
                _sources.value = _sources.value.map { if (it.id == source.id) updatedSource else it }
                writeSourcesToDisk(_sources.value)
            }
            return@withContext
        }

        val existingCovers = runCatching { storage.existingComicCoverKeys() }
            .getOrDefault(emptySet())
            .toMutableSet()
        val currentCoverPaths = _coverPaths.value
        val newCoverPaths = HashMap<String, String>()

        // Load portable sidecar index (`.noteelus-comics/index.json`) once if present on the drive.
        val portablePayload = runCatching {
            val bytes = access.readPortableIndexBytes(source) ?: return@runCatching null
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

        val allEntries = _entries.value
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
        val resolvedByIndex = arrayOfNulls<ComicExternalIndexEntry>(total)
        val workIndices = ArrayList<Int>()
        val portableSeeded = ArrayList<Pair<Int, ComicExternalIndexEntry>>()
        val neededPortableCoverKeys = HashSet<String>()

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
                resolvedByIndex[idx] = prev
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
                        source = source,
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
        var anyMetadataOrPathChanged = false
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
                _coverPaths.value = _coverPaths.value + newCoverPaths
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
            _entries.value = merged
            val checkpointSource = source.copy(
                displayName = scan.resolvedDisplayName?.takeIf { it.isNotBlank() } ?: source.displayName,
                itemCount = mergedForSource.size,
                isAccessible = true,
            )
            val nextSources = _sources.value.map { if (it.id == source.id) checkpointSource else it }
            _sources.value = nextSources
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
                }
            } else if (checkpointDiskMutex.tryLock()) {
                try {
                    if (!isSourceRemoved()) {
                        writeIndexToDisk(snapshot.entries)
                        writeSourcesToDisk(snapshot.sources)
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
                                        access.computeFingerprint(fileEntry, source) ?: fileEntry.key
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
                                val keyMigrated = prev != null && prev.key != resolvedKey
                                var migratedCoverPath: String? = null
                                if (keyMigrated) {
                                    val needsCopy = stateMutex.withLock {
                                        prev.key in existingCovers && resolvedKey !in existingCovers
                                    }
                                    if (needsCopy) {
                                        val oldBytes = runCatching { storage.readFile(storage.comicCoverPathOf(prev.key)) }.getOrNull()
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
                                val coverExists = migratedCoverPath != null || stateMutex.withLock { resolvedKey in existingCovers }
                                val coverReady = coverExists ||
                                    (sameContent && prev.coverFailed) ||
                                    (portableMatch != null && portableMatch.coverFailed)
                                val parentFolder = parentFolderNameOfRelativePath(fileEntry.relativePath)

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
                                            source = source,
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

        if (isSourceRemoved()) return@withContext

        if (newCoverPaths.isNotEmpty()) {
            _coverPaths.value = _coverPaths.value + newCoverPaths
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
            source.displayName != resolvedDisplay

        if (entriesChanged) {
            val finalEntries = otherEntries + finalForSource
            _entries.value = finalEntries
            writeIndexToDisk(finalEntries)
        }
        if (entriesChanged || sourceMetaChanged) {
            val updatedSource = source.copy(
                displayName = resolvedDisplay,
                lastScannedAtMillis = now,
                itemCount = finalForSource.size,
                isAccessible = true,
            )
            _sources.value = _sources.value.map { if (it.id == source.id) updatedSource else it }
            writeSourcesToDisk(_sources.value)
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
                                    source = source,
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
                    source = source,
                    finalForSource = finalForSource,
                    existingCovers = existingCoversSnapshot,
                    portablePayload = portablePayload,
                )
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
                    runCatching { storage.readFile(storage.comicCoverPathOf(key)) }.getOrNull()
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
                _coverPaths.value = _coverPaths.value + (entry.key to it)
            }
        }
        val source = _sources.value.firstOrNull { it.id == entry.sourceId } ?: return@withContext null
        coverRenderSemaphore.withPermit {
            yield()
            _coverPaths.value[entry.key]?.let { return@withPermit it }
            cacheCoverInternal(entry.key, entry.toFileEntry(), source, maxWidthPx)?.also {
                _coverPaths.value = _coverPaths.value + (entry.key to it)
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

    private suspend fun pruneOrphanCovers() {
        val keepKeys = _entries.value.mapTo(mutableSetOf()) { it.key }
        _coverPaths.value = _coverPaths.value.filterKeys { it in keepKeys }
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
}
