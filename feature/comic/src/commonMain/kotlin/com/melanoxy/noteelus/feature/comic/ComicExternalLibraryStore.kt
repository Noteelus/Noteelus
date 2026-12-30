package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.platform.CONTENT_FINGERPRINT_KEY_PREFIX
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
private const val INDEX_SAVE_BATCH_SIZE = 8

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
        val loadedEntries = readIndexFromDisk().filter { entry ->
            loadedSources.any { it.id == entry.sourceId }
        }
        val covers = mutableMapOf<String, String>()
        for (entry in loadedEntries) {
            if (runCatching { storage.comicCoverExists(entry.key) }.getOrDefault(false)) {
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

    suspend fun setIncludePdfs(sourceId: String, includePdfs: Boolean) {
        val current = _sources.value.firstOrNull { it.id == sourceId } ?: return
        if (current.includePdfs == includePdfs) return
        val updated = current.copy(includePdfs = includePdfs)
        val nextSources = _sources.value.map { if (it.id == sourceId) updated else it }
        _sources.value = nextSources
        writeSourcesToDisk(nextSources)
        rescanSource(sourceId)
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
        runCatching { storage.pruneComicCovers(keepKeys) }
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

    private suspend fun rescanSourceLocked(source: ComicExternalSource) {
        val scan = try {
            access.scanFolder(source, includePdfs = source.includePdfs)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            AppDiagnostics.recordError(
                tag = "comic",
                event = "library_scan_failed",
                throwable = t,
                reportToTelemetry = true,
            )
            return
        }

        val now = clock.now().toEpochMilliseconds()
        if (!scan.isAccessible) {
            val updatedSource = source.copy(isAccessible = false)
            _sources.value = _sources.value.map { if (it.id == source.id) updatedSource else it }
            writeSourcesToDisk(_sources.value)
            return
        }

        val sourceEntries = _entries.value.filter { it.sourceId == source.id }
        val prevByRelPath = sourceEntries.associateBy { it.relativePath }
        val prevByKey = sourceEntries.associateBy { it.key }
        val total = scan.entries.size
        val nextForSource = ArrayList<ComicExternalIndexEntry>(total)
        val pendingPersist = mutableListOf<ComicExternalIndexEntry>()
        val otherEntries = _entries.value.filterNot { it.sourceId == source.id }
        var changedSinceLastWrite = 0

        if (total > 0) _indexingProgress.value = 0 to total
        try {
            for ((idx, fileEntry) in scan.entries.withIndex()) {
                val prev = prevByRelPath[fileEntry.relativePath] ?: prevByKey[fileEntry.key]
                val statsUnchanged = prev != null &&
                    prev.sizeBytes == fileEntry.sizeBytes &&
                    prev.lastModifiedMillis == fileEntry.lastModifiedMillis &&
                    prev.pageCount > 0

                val resolvedKey = if (statsUnchanged && prev.key.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX)) {
                    prev.key
                } else {
                    try {
                        access.computeFingerprint(fileEntry, source) ?: fileEntry.key
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        fileEntry.key
                    }
                }

                // Automatically migrate legacy `ext_...` entries (and their cached covers) to `fp_...`.
                val keyMigrated = prev != null && prev.key != resolvedKey
                if (keyMigrated) {
                    val oldCoverExists = runCatching { storage.comicCoverExists(prev.key) }.getOrDefault(false)
                    val newCoverExists = runCatching { storage.comicCoverExists(resolvedKey) }.getOrDefault(false)
                    if (oldCoverExists && !newCoverExists) {
                        val oldBytes = runCatching { storage.readFile(storage.comicCoverPathOf(prev.key)) }.getOrNull()
                        if (oldBytes != null) {
                            val copiedPath = runCatching { storage.saveComicCover(resolvedKey, oldBytes) }.getOrNull()
                            if (copiedPath != null) {
                                _coverPaths.value = _coverPaths.value + (resolvedKey to copiedPath)
                            }
                        }
                    }
                    runCatching { onMigrateComicKey?.invoke(prev.key, resolvedKey) }
                }

                val hasCachedCover = runCatching { storage.comicCoverExists(resolvedKey) }.getOrDefault(false)

                val indexedEntry = if (statsUnchanged && hasCachedCover) {
                    prev.copy(key = resolvedKey, uriOrPath = fileEntry.uriOrPath).also {
                        if (keyMigrated) changedSinceLastWrite++
                    }
                } else {
                    var pageCount = if (statsUnchanged) prev.pageCount else 0
                    var metaDto = if (statsUnchanged) prev.metadata else null
                    if (!statsUnchanged) {
                        val info = try {
                            access.infoOf(fileEntry, source, opener)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            null
                        }
                        if (info != null) {
                            pageCount = info.pageCount
                            metaDto = info.metadata?.toExternalDto()
                        }
                    }
                    if (!hasCachedCover) {
                        val coverPath = cacheCoverInternal(resolvedKey, fileEntry, source)
                        if (coverPath != null) {
                            _coverPaths.value = _coverPaths.value + (resolvedKey to coverPath)
                        }
                    }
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
                        parentFolderName = parentFolderNameOfRelativePath(fileEntry.relativePath),
                    ).also { changedSinceLastWrite++ }
                }

                nextForSource += indexedEntry
                pendingPersist += indexedEntry
                _indexingProgress.value = (idx + 1) to total

                if (changedSinceLastWrite >= INDEX_SAVE_BATCH_SIZE) {
                    val remainingPrev = prevByKey.filterKeys { k -> nextForSource.none { it.key == k } }.values
                    val merged = otherEntries + pendingPersist + remainingPrev
                    _entries.value = merged
                    writeIndexToDisk(merged)
                    changedSinceLastWrite = 0
                }
            }
        } finally {
            _indexingProgress.value = null
        }

        val finalEntries = otherEntries + nextForSource
        val updatedSource = source.copy(
            displayName = scan.resolvedDisplayName?.takeIf { it.isNotBlank() } ?: source.displayName,
            lastScannedAtMillis = now,
            itemCount = nextForSource.size,
            isAccessible = true,
        )
        _entries.value = finalEntries
        _sources.value = _sources.value.map { if (it.id == source.id) updatedSource else it }
        writeIndexToDisk(finalEntries)
        writeSourcesToDisk(_sources.value)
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
        runCatching { storage.pruneComicCovers(keepKeys) }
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
