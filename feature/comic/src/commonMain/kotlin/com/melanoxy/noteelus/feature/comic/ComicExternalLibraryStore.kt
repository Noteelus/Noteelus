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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock

internal const val COMIC_EXTERNAL_SOURCES_FILE = "comic-external-sources.json"
internal const val COMIC_EXTERNAL_INDEX_FILE = "comic-external-index.json"
private const val COVER_THUMB_WIDTH_PX = 320
private const val COVER_THUMB_JPEG_QUALITY = 80
private const val INDEX_SAVE_BATCH_SIZE = 50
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
    private val onMigrateComicKey: (suspend (oldKey: String, newKey: String) -> Unit)? = null,
) {
    private val mutex = Mutex()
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

    suspend fun loadCached() = withContext(Dispatchers.Default) {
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
    }

    suspend fun addFolder(): ComicExternalSource? {
        if (!access.isSupported) return null
        val picked = access.pickFolder() ?: return null
        val existing = _sources.value.firstOrNull { it.id == picked.id || it.path == picked.path }
        val target = existing ?: picked
        if (existing == null) {
            val nextSources = _sources.value + picked
            _sources.value = nextSources
            writeSourcesToDisk(nextSources)
        }
        rescanSource(target.id)
        return _sources.value.firstOrNull { it.id == target.id } ?: target
    }

    suspend fun removeFolder(sourceId: String) {
        val removed = _sources.value.firstOrNull { it.id == sourceId } ?: return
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

    suspend fun rescanAll() = mutex.withLock {
        val snapshot = _sources.value
        if (snapshot.isEmpty()) return@withLock
        for (source in snapshot) {
            rescanSourceLocked(source)
        }
        pruneOrphanCovers()
    }

    suspend fun rescanSource(sourceId: String) = mutex.withLock {
        val source = _sources.value.firstOrNull { it.id == sourceId } ?: return@withLock
        rescanSourceLocked(source)
        pruneOrphanCovers()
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

        suspend fun flushCheckpoint(count: Int, includeRemaining: Boolean) {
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
        if (workIndices.isNotEmpty()) {
            val workTotal = workIndices.size
            _indexingProgress.value = 0 to workTotal
            try {
                for ((workPos, idx) in workIndices.withIndex()) {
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
                    if (keyMigrated) {
                        val oldCoverExists = prev.key in existingCovers
                        val newCoverExists = resolvedKey in existingCovers
                        if (oldCoverExists && !newCoverExists) {
                            val oldBytes = runCatching { storage.readFile(storage.comicCoverPathOf(prev.key)) }.getOrNull()
                            if (oldBytes != null) {
                                val copiedPath = runCatching { storage.saveComicCover(resolvedKey, oldBytes) }.getOrNull()
                                if (copiedPath != null) {
                                    existingCovers += resolvedKey
                                    newCoverPaths[resolvedKey] = copiedPath
                                }
                            }
                        }
                        runCatching { onMigrateComicKey?.invoke(prev.key, resolvedKey) }
                    }

                    val infoReady = sameContent && (prev.pageCount > 0 || prev.infoFailed)
                    val coverExists = resolvedKey in existingCovers
                    val coverReady = coverExists || (sameContent && prev.coverFailed)
                    val parentFolder = parentFolderNameOfRelativePath(fileEntry.relativePath)

                    val indexedEntry = if (infoReady && coverReady) {
                        if (coverExists && resolvedKey !in currentCoverPaths) {
                            newCoverPaths[resolvedKey] = storage.comicCoverPathOf(resolvedKey)
                        }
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
                        if (reused != prev) {
                            anyMetadataOrPathChanged = true
                            changedSinceLastWrite++
                            dirtyEntriesProcessed++
                        }
                        reused
                    } else {
                        var pageCount = if (sameContent) prev.pageCount else 0
                        var metaDto = if (sameContent) prev.metadata else null
                        var infoFailed = if (sameContent) prev.infoFailed else false
                        if (!infoReady) {
                            val info = try {
                                access.infoOf(fileEntry, source, opener)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Throwable) {
                                null
                            }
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
                            val coverPath = cacheCoverInternal(resolvedKey, fileEntry, source)
                            if (coverPath != null) {
                                existingCovers += resolvedKey
                                newCoverPaths[resolvedKey] = coverPath
                                coverFailed = false
                            } else {
                                coverFailed = true
                            }
                        } else if (coverExists && resolvedKey !in currentCoverPaths) {
                            newCoverPaths[resolvedKey] = storage.comicCoverPathOf(resolvedKey)
                        }

                        anyMetadataOrPathChanged = true
                        changedSinceLastWrite++
                        dirtyEntriesProcessed++
                        ComicExternalIndexEntry(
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
                    }

                    resolvedByIndex[idx] = indexedEntry
                    resolvedCount++
                    if (prev != null) {
                        remainingPrevByRelPath.remove(prev.relativePath)
                    }
                    _indexingProgress.value = (workPos + 1) to workTotal

                    if (changedSinceLastWrite >= INDEX_SAVE_BATCH_SIZE) {
                        flushCheckpoint(count = resolvedCount, includeRemaining = true)
                    }
                }
            } finally {
                _indexingProgress.value = null
                if (changedSinceLastWrite > 0 && resolvedCount < total) {
                    withContext(NonCancellable) {
                        flushCheckpoint(count = resolvedCount, includeRemaining = true)
                    }
                }
            }
        }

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
