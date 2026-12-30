package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.platform.CONTENT_FINGERPRINT_KEY_PREFIX
import com.melanoxy.noteelus.core.platform.EXTERNAL_COMIC_KEY_PREFIX
import com.melanoxy.noteelus.core.platform.ComicBookMetadata
import com.melanoxy.noteelus.core.platform.ComicBookOpener
import com.melanoxy.noteelus.core.platform.ComicExternalFileEntry
import com.melanoxy.noteelus.core.platform.ComicExternalFolderAccess
import com.melanoxy.noteelus.core.platform.ComicExternalSource
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.ComicMangaMode
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.encodeComicBitmapToJpeg
import com.melanoxy.noteelus.core.platform.parentFolderNameOfRelativePath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock

internal const val COMIC_EXTERNAL_SOURCES_FILE = "comic-external-sources.json"
internal const val COMIC_EXTERNAL_INDEX_FILE = "comic-external-index.json"
private const val COVER_THUMB_WIDTH_PX = 320
private const val COVER_THUMB_JPEG_QUALITY = 80
private const val INDEX_SAVE_BATCH_SIZE = 50
private const val INDEX_PARALLELISM = 4
private const val DEFAULT_AUTO_REFRESH_INTERVAL_MS = 30_000L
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
    private var loadedFromDisk = false
    private var lastCompletedRescanMillis = 0L
    private var activeScanJob: Job? = null
    private var activeScanSourceId: String? = null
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

    suspend fun loadCached(force: Boolean = false) = withContext(Dispatchers.Default) {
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
        scope?.launch(Dispatchers.Default) { addFolder() }
    }

    fun launchRescanSource(sourceId: String) {
        scope?.launch(Dispatchers.Default) { rescanSource(sourceId) }
    }

    fun launchRescanAll() {
        val appScope = scope ?: return
        appScope.launch(Dispatchers.Default) {
            val running = scanControlMutex.withLock { activeScanJob?.isActive == true }
            if (!running) rescanAll()
        }
    }

    fun launchRemoveFolder(sourceId: String) {
        scope?.launch(Dispatchers.Default) { removeFolder(sourceId) }
    }

    suspend fun addFolder(): ComicExternalSource? {
        if (!access.isSupported) return null
        val picked = access.pickFolder() ?: return null
        val target = mutex.withLock {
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
        val jobToCancel = scanControlMutex.withLock {
            removingSourceIds += sourceId
            if (activeScanSourceId == sourceId || activeScanSourceId == null) activeScanJob else null
        }
        jobToCancel?.cancel()
        try {
            mutex.withLock {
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

    private suspend fun rescanSourceLocked(source: ComicExternalSource) = withContext(Dispatchers.Default) {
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

        // Phase 1: fast in-memory diff against cached index + single directory listing of covers.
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
            } else {
                workIndices += idx
            }
        }

        var resolvedCount = total - workIndices.size
        var changedSinceLastWrite = 0
        var dirtyEntriesProcessed = 0
        var anyMetadataOrPathChanged = false

        suspend fun isSourceRemoved(): Boolean = scanControlMutex.withLock { source.id in removingSourceIds }

        suspend fun flushCheckpoint(count: Int, includeRemaining: Boolean) {
            if (isSourceRemoved()) return
            if (newCoverPaths.isNotEmpty()) {
                _coverPaths.value = _coverPaths.value + newCoverPaths
                newCoverPaths.clear()
            }
            val mergedForSource = ArrayList<ComicExternalIndexEntry>(
                count + if (includeRemaining) remainingPrevByRelPath.size else 0,
            )
            for (item in resolvedByIndex) {
                if (item != null) mergedForSource += item
            }
            if (includeRemaining) {
                mergedForSource.addAll(remainingPrevByRelPath.values)
            }
            val merged = otherEntries + mergedForSource
            _entries.value = merged
            writeIndexToDisk(merged)
            val checkpointSource = source.copy(
                displayName = scan.resolvedDisplayName?.takeIf { it.isNotBlank() } ?: source.displayName,
                itemCount = mergedForSource.size,
                isAccessible = true,
            )
            _sources.value = _sources.value.map { if (it.id == source.id) checkpointSource else it }
            writeSourcesToDisk(_sources.value)
            changedSinceLastWrite = 0
        }

        // Phase 2: only process files that are new, changed, moved, legacy-keyed, or missing cache.
        // Uses single-open indexEntry() and bounded parallelism (INDEX_PARALLELISM = 4).
        if (workIndices.isNotEmpty()) {
            val workTotal = workIndices.size
            val stateMutex = Mutex()
            val semaphore = Semaphore(INDEX_PARALLELISM)
            var completedWork = 0
            _indexingProgress.value = 0 to workTotal
            try {
                coroutineScope {
                    workIndices.map { idx ->
                        async(Dispatchers.Default) {
                            semaphore.withPermit {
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

                                val infoReady = sameContent && (prev.pageCount > 0 || prev.infoFailed)
                                val coverExists = migratedCoverPath != null || stateMutex.withLock { resolvedKey in existingCovers }
                                val coverReady = coverExists || (sameContent && prev.coverFailed)
                                val parentFolder = parentFolderNameOfRelativePath(fileEntry.relativePath)

                                val indexedEntry: ComicExternalIndexEntry
                                val entryModified: Boolean
                                var savedCoverPath: String? = migratedCoverPath

                                if (infoReady && coverReady) {
                                    val reused = prev.copy(
                                        key = resolvedKey,
                                        relativePath = fileEntry.relativePath,
                                        uriOrPath = fileEntry.uriOrPath,
                                        fileName = fileEntry.fileName,
                                        formatName = fileEntry.format.name,
                                        sizeBytes = fileEntry.sizeBytes,
                                        lastModifiedMillis = fileEntry.lastModifiedMillis,
                                        parentFolderName = parentFolder,
                                    )
                                    indexedEntry = reused
                                    entryModified = reused != prev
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

                                    var pageCount = if (sameContent) prev.pageCount else 0
                                    var metaDto = if (sameContent) prev.metadata else null
                                    var infoFailed = if (sameContent) prev.infoFailed else false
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

                                    var coverFailed = if (sameContent) prev.coverFailed else false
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

                                stateMutex.withLock {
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
                                    _indexingProgress.value = completedWork to workTotal
                                    if (changedSinceLastWrite >= INDEX_SAVE_BATCH_SIZE) {
                                        flushCheckpoint(count = resolvedCount, includeRemaining = true)
                                    }
                                }
                            }
                        }
                    }.awaitAll()
                }
            } finally {
                _indexingProgress.value = null
                val shouldFlush = stateMutex.withLock { changedSinceLastWrite > 0 && resolvedCount < total }
                if (shouldFlush) {
                    withContext(NonCancellable) {
                        stateMutex.withLock {
                            flushCheckpoint(count = resolvedCount, includeRemaining = true)
                        }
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
    }

    suspend fun getOrCacheCoverPath(
        entry: ComicExternalIndexEntry,
        maxWidthPx: Int = COVER_THUMB_WIDTH_PX,
    ): String? {
        _coverPaths.value[entry.key]?.let { return it }
        if (runCatching { storage.comicCoverExists(entry.key) }.getOrDefault(false)) {
            return storage.comicCoverPathOf(entry.key).also {
                _coverPaths.value = _coverPaths.value + (entry.key to it)
            }
        }
        val source = _sources.value.firstOrNull { it.id == entry.sourceId } ?: return null
        return cacheCoverInternal(entry.key, entry.toFileEntry(), source, maxWidthPx)?.also {
            _coverPaths.value = _coverPaths.value + (entry.key to it)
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
