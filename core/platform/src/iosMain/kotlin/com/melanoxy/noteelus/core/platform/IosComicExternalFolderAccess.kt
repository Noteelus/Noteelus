package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.common.randomUUID
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.filekit.core.FileKit
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.BooleanVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.FileHandle
import okio.Path.Companion.toPath
import okio.buffer
import okio.use
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSDirectoryEnumerationSkipsHiddenFiles
import platform.Foundation.NSError
import platform.Foundation.NSFileCoordinator
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSFileSize
import platform.Foundation.NSFileType
import platform.Foundation.NSFileTypeDirectory
import platform.Foundation.NSLock
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.NSURLAddedToDirectoryDateKey
import platform.Foundation.NSURLBookmarkCreationMinimalBookmark
import platform.Foundation.NSURLContentModificationDateKey
import platform.Foundation.NSURLCreationDateKey
import platform.Foundation.NSURLFileSizeKey
import platform.Foundation.NSURLIsDirectoryKey
import platform.Foundation.create
import platform.Foundation.timeIntervalSince1970
import platform.posix.memcpy
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.time.Clock

private const val MAX_IOS_EXTERNAL_SCAN_DEPTH = 12

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class, ExperimentalEncodingApi::class)
class IosComicExternalFolderAccess : ComicExternalFolderAccess {
    override val isSupported: Boolean = true

    private val sessionUrlsLock = NSLock()
    private val sessionUrls = mutableMapOf<String, NSURL>()

    private data class ResolvedScopedUrl(
        val url: NSURL,
        val refreshedBookmarkBase64: String? = null,
        val refreshedPath: String? = null,
    )

    private fun storeSessionUrl(sourceId: String, url: NSURL) {
        sessionUrlsLock.lock()
        try {
            sessionUrls[sourceId] = url
        } finally {
            sessionUrlsLock.unlock()
        }
    }

    private fun getSessionUrl(sourceId: String): NSURL? {
        sessionUrlsLock.lock()
        return try {
            sessionUrls[sourceId]
        } finally {
            sessionUrlsLock.unlock()
        }
    }

    private fun removeSessionUrl(sourceId: String) {
        sessionUrlsLock.lock()
        try {
            sessionUrls.remove(sourceId)
        } finally {
            sessionUrlsLock.unlock()
        }
    }

    private fun <T> coordinateReading(nsUrl: NSURL, block: (NSURL) -> T): T {
        if (!nsUrl.isFileURL()) return block(nsUrl)
        val coordinator = NSFileCoordinator(filePresenter = null)
        var hasResult = false
        var result: T? = null
        var blockFailure: Throwable? = null
        memScoped {
            val errorPtr = alloc<ObjCObjectVar<NSError?>>().ptr
            coordinator.coordinateReadingItemAtURL(
                url = nsUrl,
                options = 0u,
                error = errorPtr,
            ) { coordinatedUrl ->
                if (coordinatedUrl != null) {
                    try {
                        result = block(coordinatedUrl)
                        hasResult = true
                    } catch (t: Throwable) {
                        blockFailure = t
                    }
                }
            }
        }
        blockFailure?.let { throw it }
        if (hasResult) {
            @Suppress("UNCHECKED_CAST")
            return result as T
        }
        return block(nsUrl)
    }

    private fun tryCreateBookmark(url: NSURL, options: ULong): Pair<ByteArray?, String?> {
        return memScoped {
            val errPtr = alloc<ObjCObjectVar<NSError?>>().ptr
            val data = url.bookmarkDataWithOptions(
                options = options,
                includingResourceValuesForKeys = null,
                relativeToURL = null,
                error = errPtr,
            )
            if (data != null) {
                data.toByteArray().takeIf { it.isNotEmpty() } to null
            } else {
                null to errPtr.pointed.value?.localizedDescription
            }
        }
    }

    private fun createBookmarkBytes(url: NSURL): ByteArray? {
        var lastError: String? = null
        val (full, err1) = tryCreateBookmark(url, 0uL)
        if (full != null) return full
        if (err1 != null) lastError = err1

        val (minimal, err2) = tryCreateBookmark(url, NSURLBookmarkCreationMinimalBookmark)
        if (minimal != null) return minimal
        if (err2 != null) lastError = err2

        val coordinated = runCatching {
            coordinateReading(url) { coordUrl ->
                val (cFull, cErr1) = tryCreateBookmark(coordUrl, 0uL)
                if (cFull != null) return@coordinateReading cFull to null
                val (cMin, cErr2) = tryCreateBookmark(coordUrl, NSURLBookmarkCreationMinimalBookmark)
                cMin to (cErr2 ?: cErr1)
            }
        }.getOrNull()
        if (coordinated?.first != null) return coordinated.first
        if (coordinated?.second != null) lastError = coordinated.second

        AppDiagnostics.recordError(
            tag = "comic",
            event = "ios_bookmark_create_failed",
            details = lastError ?: "bookmarkDataWithOptions returned null",
        )
        return null
    }

    override suspend fun pickFolder(): ComicExternalSource? {
        val picked = runCatching { FileKit.pickDirectory() }.getOrNull() ?: return null
        val nsUrl = picked.nsUrl
        return withContext(Dispatchers.Default) {
            val accessed = nsUrl.startAccessingSecurityScopedResource()
            try {
                val bookmarkBytes = createBookmarkBytes(nsUrl)
                val rawPath = nsUrl.path ?: nsUrl.absoluteString ?: return@withContext null
                val normalizedPath = rawPath.trimEnd('/').ifBlank { rawPath }
                val display = nsUrl.lastPathComponent?.takeIf { it.isNotBlank() }
                    ?: normalizedPath.substringAfterLast('/')
                val sourceId = externalComicSourceId(normalizedPath)
                storeSessionUrl(sourceId, nsUrl)
                ComicExternalSource(
                    id = sourceId,
                    displayName = display.ifBlank { "Comics" },
                    path = normalizedPath,
                    bookmarkBase64 = bookmarkBytes?.let { Base64.encode(it) },
                    addedAtMillis = Clock.System.now().toEpochMilliseconds(),
                )
            } finally {
                if (accessed) nsUrl.stopAccessingSecurityScopedResource()
            }
        }
    }

    override suspend fun probeAccessible(source: ComicExternalSource): Boolean = withContext(Dispatchers.Default) {
        val fm = NSFileManager.defaultManager
        val candidates = buildList {
            resolveScopedUrl(source)?.url?.let { add(it) }
            getSessionUrl(source.id)?.let { session ->
                if (none { it.path == session.path }) add(session)
            }
        }
        for (url in candidates) {
            val accessed = url.startAccessingSecurityScopedResource()
            try {
                val rootPath = url.path?.trimEnd('/') ?: continue
                val existsDir = memScoped {
                    val isDir = alloc<BooleanVar>()
                    val exists = fm.fileExistsAtPath(rootPath, isDirectory = isDir.ptr)
                    exists && isDir.value
                }
                if (existsDir && fm.isReadableFileAtPath(rootPath)) {
                    return@withContext true
                }
            } finally {
                if (accessed) url.stopAccessingSecurityScopedResource()
            }
        }
        false
    }

    override suspend fun scanFolder(
        source: ComicExternalSource,
    ): ComicExternalScanResult = withContext(Dispatchers.Default) {
        val primary = resolveScopedUrl(source)
        val sessionFallback = getSessionUrl(source.id)
        val candidates = buildList {
            if (primary != null) add(primary)
            if (sessionFallback != null && primary?.url?.path != sessionFallback.path) {
                add(ResolvedScopedUrl(url = sessionFallback))
            }
        }
        if (candidates.isEmpty()) {
            return@withContext ComicExternalScanResult(emptyList(), isAccessible = false)
        }

        val fm = NSFileManager.defaultManager
        for (candidate in candidates) {
            val url = candidate.url
            val accessed = url.startAccessingSecurityScopedResource()
            try {
                val scanOutcome = coordinateReading(url) { coordinatedUrl ->
                    val rootPath = coordinatedUrl.path?.trimEnd('/')
                        ?: return@coordinateReading null
                    val existsDir = memScoped {
                        val isDir = alloc<BooleanVar>()
                        val exists = fm.fileExistsAtPath(rootPath, isDirectory = isDir.ptr)
                        exists && isDir.value
                    }
                    if (!existsDir) return@coordinateReading null
                    val entries = mutableListOf<ComicExternalFileEntry>()
                    val ok = walkIosDir(
                        fm = fm,
                        sourceId = source.id,
                        dirUrl = coordinatedUrl,
                        relativePrefix = "",
                        depth = 0,
                        out = entries,
                    )
                    if (!ok) return@coordinateReading null
                    entries to coordinatedUrl
                }
                if (scanOutcome != null) {
                    val (entries, resolvedUrl) = scanOutcome
                    entries.sortWith { a, b -> ComicEntryNaturalComparator.compare(a.relativePath, b.relativePath) }
                    val refreshedPath = candidate.refreshedPath
                        ?: resolvedUrl.path?.trimEnd('/')?.takeIf {
                            it.isNotBlank() && it != source.path.trimEnd('/')
                        }
                    return@withContext ComicExternalScanResult(
                        entries = entries,
                        isAccessible = true,
                        resolvedDisplayName = resolvedUrl.lastPathComponent?.takeIf { it.isNotBlank() }
                            ?: url.lastPathComponent?.takeIf { it.isNotBlank() }
                            ?: source.displayName,
                        refreshedBookmarkBase64 = candidate.refreshedBookmarkBase64,
                        refreshedPath = refreshedPath,
                    )
                }
            } finally {
                if (accessed) url.stopAccessingSecurityScopedResource()
            }
        }

        ComicExternalScanResult(emptyList(), isAccessible = false)
    }

    private fun walkIosDir(
        fm: NSFileManager,
        sourceId: String,
        dirUrl: NSURL,
        relativePrefix: String,
        depth: Int,
        out: MutableList<ComicExternalFileEntry>,
    ): Boolean {
        if (depth > MAX_IOS_EXTERNAL_SCAN_DEPTH) return true
        val children = fm.contentsOfDirectoryAtURL(
            url = dirUrl,
            includingPropertiesForKeys = listOf(
                NSURLIsDirectoryKey,
                NSURLFileSizeKey,
                NSURLContentModificationDateKey,
                NSURLAddedToDirectoryDateKey,
                NSURLCreationDateKey,
            ),
            options = NSDirectoryEnumerationSkipsHiddenFiles,
            error = null,
        ) ?: return false

        for (raw in children) {
            val childUrl = raw as? NSURL ?: continue
            val name = childUrl.lastPathComponent?.takeIf { it.isNotBlank() } ?: continue
            if (name.startsWith('.')) continue
            val childPath = childUrl.path ?: continue
            val relPath = if (relativePrefix.isEmpty()) name else "$relativePrefix/$name"

            val dirFlag = resourceValue(childUrl, NSURLIsDirectoryKey) as? NSNumber
            val isDir = if (dirFlag != null) {
                dirFlag.boolValue
            } else {
                val attrs = fm.attributesOfItemAtPath(childPath, error = null)
                attrs?.get(NSFileType) == NSFileTypeDirectory
            }
            if (isDir) {
                walkIosDir(fm, sourceId, childUrl, relPath, depth + 1, out)
            } else {
                val format = ComicFormat.fromFileName(name) ?: continue
                val sizeFromUrl = (resourceValue(childUrl, NSURLFileSizeKey) as? NSNumber)?.longValue
                val modFromUrl = (resourceValue(childUrl, NSURLContentModificationDateKey) as? NSDate)
                    ?.timeIntervalSince1970?.times(1000.0)?.toLong()
                val attrs = if (sizeFromUrl == null || modFromUrl == null) {
                    fm.attributesOfItemAtPath(childPath, error = null)
                } else {
                    null
                }
                val size = sizeFromUrl ?: (attrs?.get(NSFileSize) as? NSNumber)?.longValue
                val modMillis = modFromUrl
                    ?: ((attrs?.get(NSFileModificationDate) as? NSDate)?.timeIntervalSince1970?.times(1000.0))?.toLong()
                    ?: 0L
                val addedFromUrl = (resourceValue(childUrl, NSURLAddedToDirectoryDateKey) as? NSDate)
                    ?.timeIntervalSince1970?.times(1000.0)?.toLong()?.takeIf { it > 0L }
                val createdFromUrl = (resourceValue(childUrl, NSURLCreationDateKey) as? NSDate)
                    ?.timeIntervalSince1970?.times(1000.0)?.toLong()?.takeIf { it > 0L }
                val addedMillis = addedFromUrl ?: maxOf(createdFromUrl ?: 0L, modMillis)
                out += ComicExternalFileEntry(
                    sourceId = sourceId,
                    relativePath = relPath,
                    uriOrPath = childPath,
                    fileName = name,
                    format = format,
                    sizeBytes = size,
                    lastModifiedMillis = modMillis,
                    addedAtMillis = addedMillis,
                )
            }
        }
        return true
    }

    private fun resourceValue(url: NSURL, key: String?): Any? {
        if (key == null) return null
        return memScoped {
            val valuePtr = alloc<ObjCObjectVar<Any?>>().ptr
            val errPtr = alloc<ObjCObjectVar<NSError?>>().ptr
            if (url.getResourceValue(valuePtr, key, errPtr)) valuePtr.pointed.value else null
        }
    }

    override suspend fun releaseFolder(source: ComicExternalSource) {
        removeSessionUrl(source.id)
    }

    override fun formatDisplayPath(source: ComicExternalSource): String {
        val raw = source.path.trimEnd('/')
        if (raw.isBlank()) return source.displayName
        val cloudMarker = "/com~apple~CloudDocs/"
        val cloudIdx = raw.indexOf(cloudMarker)
        if (cloudIdx >= 0) {
            val rel = raw.substring(cloudIdx + cloudMarker.length).trim('/')
            return if (rel.isEmpty()) "iCloud Drive" else "iCloud Drive/$rel"
        }
        if (raw.endsWith("/com~apple~CloudDocs")) return "iCloud Drive"

        val fpMarker = "/File Provider Storage/"
        val fpIdx = raw.indexOf(fpMarker)
        if (fpIdx >= 0) {
            val rel = raw.substring(fpIdx + fpMarker.length).trim('/')
            if (rel.isNotEmpty()) return rel
        }

        val docsMarker = "/Documents/"
        val docsIdx = raw.indexOf(docsMarker)
        if (docsIdx >= 0) {
            val rel = raw.substring(docsIdx + docsMarker.length).trim('/')
            return if (rel.isEmpty()) "On My iPad" else "On My iPad/$rel"
        }
        if (raw.endsWith("/Documents")) return "On My iPad"

        return source.displayName.ifBlank { raw.substringAfterLast('/') }
    }

    private fun resolveEntryUrl(rootUrl: NSURL, entry: ComicExternalFileEntry): NSURL? {
        val rel = entry.relativePath.replace('\\', '/').trim('/')
        if (rel.isNotEmpty()) {
            var current: NSURL? = rootUrl
            val segments = rel.split('/')
            for (i in segments.indices) {
                val seg = segments[i]
                if (seg.isEmpty() || seg == "." || seg == "..") continue
                val isLast = i == segments.lastIndex
                current = current?.URLByAppendingPathComponent(seg, isDirectory = !isLast)
            }
            if (current != null) return current
        }
        return entry.uriOrPath.takeIf { it.isNotBlank() }?.let { NSURL.fileURLWithPath(it) }
    }

    override suspend fun openRandomAccess(
        entry: ComicExternalFileEntry,
        source: ComicExternalSource,
    ): RandomAccessByteSource? = withContext(Dispatchers.Default) {
        val rootUrl = resolveScopedUrl(source)?.url ?: return@withContext null
        val accessed = rootUrl.startAccessingSecurityScopedResource()
        val entryUrl = resolveEntryUrl(rootUrl, entry)
        if (entryUrl == null) {
            if (accessed) rootUrl.stopAccessingSecurityScopedResource()
            return@withContext null
        }
        val handle = runCatching {
            coordinateReading(entryUrl) { coordinatedUrl ->
                val path = coordinatedUrl.path ?: return@coordinateReading null
                platformFileSystem.openReadOnly(path.toPath())
            }
        }.getOrNull()
        if (handle == null) {
            if (accessed) rootUrl.stopAccessingSecurityScopedResource()
            return@withContext null
        }
        IosScopedRandomAccessSource(handle) {
            if (accessed) rootUrl.stopAccessingSecurityScopedResource()
        }
    }

    override suspend fun openComicSession(
        entry: ComicExternalFileEntry,
        source: ComicExternalSource,
        opener: ComicBookOpener,
    ): ComicBookSession? = withContext(Dispatchers.Default) {
        val rootUrl = resolveScopedUrl(source)?.url ?: return@withContext null
        val accessed = rootUrl.startAccessingSecurityScopedResource()
        val entryUrl = resolveEntryUrl(rootUrl, entry)
        if (entryUrl == null) {
            if (accessed) rootUrl.stopAccessingSecurityScopedResource()
            return@withContext null
        }
        val session = runCatching {
            val resolvedPath = coordinateReading(entryUrl) { it.path } ?: entry.uriOrPath
            opener.open(resolvedPath, entry.fileName)
        }.getOrNull()
        if (session == null) {
            if (accessed) rootUrl.stopAccessingSecurityScopedResource()
            return@withContext null
        }
        IosScopedComicBookSession(session) {
            if (accessed) rootUrl.stopAccessingSecurityScopedResource()
        }
    }

    private fun resolveScopedUrl(source: ComicExternalSource): ResolvedScopedUrl? {
        val b64 = source.bookmarkBase64
        if (!b64.isNullOrBlank()) {
            val bytes = runCatching { Base64.decode(b64) }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) {
                val nsData = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
                val resolvedPair = memScoped {
                    val isStale = alloc<BooleanVar>()
                    val errPtr = alloc<ObjCObjectVar<NSError?>>().ptr
                    val resolved = NSURL.URLByResolvingBookmarkData(
                        bookmarkData = nsData,
                        options = 0uL,
                        relativeToURL = null,
                        bookmarkDataIsStale = isStale.ptr,
                        error = errPtr,
                    )
                    resolved to isStale.value
                }
                val resolved = resolvedPair.first
                if (resolved != null) {
                    var refreshedBookmark: String? = null
                    if (resolvedPair.second) {
                        val accessed = resolved.startAccessingSecurityScopedResource()
                        try {
                            refreshedBookmark = createBookmarkBytes(resolved)?.let { Base64.encode(it) }
                        } finally {
                            if (accessed) resolved.stopAccessingSecurityScopedResource()
                        }
                    }
                    val refreshedPath = resolved.path?.trimEnd('/')?.takeIf {
                        it.isNotBlank() && it != source.path.trimEnd('/')
                    }
                    storeSessionUrl(source.id, resolved)
                    return ResolvedScopedUrl(
                        url = resolved,
                        refreshedBookmarkBase64 = refreshedBookmark,
                        refreshedPath = refreshedPath,
                    )
                }
            }
        }

        val sessionUrl = getSessionUrl(source.id)
        if (sessionUrl != null) {
            var refreshedBookmark: String? = null
            if (source.bookmarkBase64.isNullOrBlank()) {
                val accessed = sessionUrl.startAccessingSecurityScopedResource()
                try {
                    refreshedBookmark = createBookmarkBytes(sessionUrl)?.let { Base64.encode(it) }
                } finally {
                    if (accessed) sessionUrl.stopAccessingSecurityScopedResource()
                }
            }
            return ResolvedScopedUrl(
                url = sessionUrl,
                refreshedBookmarkBase64 = refreshedBookmark,
            )
        }

        return if (source.path.isNotBlank()) {
            ResolvedScopedUrl(url = NSURL.fileURLWithPath(source.path, isDirectory = true))
        } else {
            null
        }
    }

    override suspend fun readPortableIndexBytes(source: ComicExternalSource): ByteArray? = withContext(Dispatchers.Default) {
        val url = resolveScopedUrl(source)?.url ?: return@withContext null
        val accessed = url.startAccessingSecurityScopedResource()
        try {
            val rootPath = url.path?.trimEnd('/') ?: return@withContext null
            val indexUrl = url.URLByAppendingPathComponent(PORTABLE_COMIC_CACHE_DIR, isDirectory = true)
                ?.URLByAppendingPathComponent(PORTABLE_COMIC_INDEX_FILE, isDirectory = false)
                ?: NSURL.fileURLWithPath("$rootPath/$PORTABLE_COMIC_CACHE_DIR/$PORTABLE_COMIC_INDEX_FILE")
            runCatching {
                coordinateReading(indexUrl) { coordinatedUrl ->
                    val indexPath = (coordinatedUrl.path ?: return@coordinateReading null).toPath()
                    val meta = platformFileSystem.metadataOrNull(indexPath) ?: return@coordinateReading null
                    val size = meta.size ?: return@coordinateReading null
                    if (!meta.isRegularFile || size <= 0L || size > MAX_PORTABLE_INDEX_BYTES) return@coordinateReading null
                    platformFileSystem.read(indexPath) { readByteArray() }
                }
            }.getOrNull()
        } finally {
            if (accessed) url.stopAccessingSecurityScopedResource()
        }
    }

    override suspend fun writePortableIndexBytes(source: ComicExternalSource, bytes: ByteArray): Boolean = withContext(Dispatchers.Default) {
        if (bytes.size.toLong() > MAX_PORTABLE_INDEX_BYTES) return@withContext false
        val url = resolveScopedUrl(source)?.url ?: return@withContext false
        val accessed = url.startAccessingSecurityScopedResource()
        try {
            val rootPath = url.path?.trimEnd('/') ?: return@withContext false
            val cacheDir = "$rootPath/$PORTABLE_COMIC_CACHE_DIR".toPath()
            val partPath = "$rootPath/$PORTABLE_COMIC_CACHE_DIR/$PORTABLE_COMIC_INDEX_FILE.$randomUUID.part".toPath()
            val targetPath = "$rootPath/$PORTABLE_COMIC_CACHE_DIR/$PORTABLE_COMIC_INDEX_FILE".toPath()
            runCatching {
                platformFileSystem.createDirectories(cacheDir)
                platformFileSystem.write(partPath) { write(bytes) }
                try {
                    platformFileSystem.atomicMove(partPath, targetPath)
                } catch (_: Exception) {
                    platformFileSystem.delete(targetPath, mustExist = false)
                    platformFileSystem.copy(partPath, targetPath)
                    platformFileSystem.delete(partPath, mustExist = false)
                }
                true
            }.onFailure {
                runCatching { platformFileSystem.delete(partPath, mustExist = false) }
            }.getOrDefault(false)
        } finally {
            if (accessed) url.stopAccessingSecurityScopedResource()
        }
    }

    override suspend fun streamPortableCovers(
        source: ComicExternalSource,
        shouldDecode: (key: String) -> Boolean,
        onCover: suspend (key: String, jpegBytes: ByteArray) -> Unit,
    ): Int = withContext(Dispatchers.Default) {
        val url = resolveScopedUrl(source)?.url ?: return@withContext 0
        val accessed = url.startAccessingSecurityScopedResource()
        try {
            val rootPath = url.path?.trimEnd('/') ?: return@withContext 0
            val coversUrl = url.URLByAppendingPathComponent(PORTABLE_COMIC_CACHE_DIR, isDirectory = true)
                ?.URLByAppendingPathComponent(PORTABLE_COMIC_COVERS_FILE, isDirectory = false)
                ?: NSURL.fileURLWithPath("$rootPath/$PORTABLE_COMIC_CACHE_DIR/$PORTABLE_COMIC_COVERS_FILE")
            val coversPath = runCatching { coordinateReading(coversUrl) { it.path } }.getOrNull()?.toPath()
                ?: return@withContext 0
            val meta = runCatching { platformFileSystem.metadataOrNull(coversPath) }.getOrNull() ?: return@withContext 0
            if (!meta.isRegularFile) return@withContext 0
            runCatching {
                platformFileSystem.source(coversPath).buffer().use { buffered ->
                    readPortableCoversStream(buffered, shouldDecode, onCover)
                }
            }.getOrDefault(0)
        } finally {
            if (accessed) url.stopAccessingSecurityScopedResource()
        }
    }

    override suspend fun writePortableCovers(
        source: ComicExternalSource,
        keys: List<String>,
        readCoverBytes: suspend (key: String) -> ByteArray?,
    ): Boolean = withContext(Dispatchers.Default) {
        val url = resolveScopedUrl(source)?.url ?: return@withContext false
        val accessed = url.startAccessingSecurityScopedResource()
        try {
            val rootPath = url.path?.trimEnd('/') ?: return@withContext false
            val cacheDir = "$rootPath/$PORTABLE_COMIC_CACHE_DIR".toPath()
            val partPath = "$rootPath/$PORTABLE_COMIC_CACHE_DIR/$PORTABLE_COMIC_COVERS_FILE.$randomUUID.part".toPath()
            val targetPath = "$rootPath/$PORTABLE_COMIC_CACHE_DIR/$PORTABLE_COMIC_COVERS_FILE".toPath()
            runCatching {
                platformFileSystem.createDirectories(cacheDir)
                platformFileSystem.sink(partPath).buffer().use { buffered ->
                    writePortableCoversStream(buffered, keys, readCoverBytes)
                }
                try {
                    platformFileSystem.atomicMove(partPath, targetPath)
                } catch (_: Exception) {
                    platformFileSystem.delete(targetPath, mustExist = false)
                    platformFileSystem.copy(partPath, targetPath)
                    platformFileSystem.delete(partPath, mustExist = false)
                }
                true
            }.onFailure {
                runCatching { platformFileSystem.delete(partPath, mustExist = false) }
            }.getOrDefault(false)
        } finally {
            if (accessed) url.stopAccessingSecurityScopedResource()
        }
    }

    private fun NSData.toByteArray(): ByteArray {
        val len = length.toInt()
        if (len <= 0) return ByteArray(0)
        val out = ByteArray(len)
        val src = bytes ?: return ByteArray(0)
        out.usePinned { pinned ->
            memcpy(pinned.addressOf(0), src, length)
        }
        return out
    }
}

private class IosScopedRandomAccessSource(
    private val handle: FileHandle,
    private val onClose: () -> Unit,
) : RandomAccessByteSource {
    override val size: Long = handle.size()

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
        if (length <= 0 || position < 0L || position >= size) return 0
        val n = handle.read(position, buffer, offset, length)
        return if (n < 0) 0 else n
    }

    override fun close() {
        try {
            handle.close()
        } finally {
            onClose()
        }
    }
}

private class IosScopedComicBookSession(
    private val delegate: ComicBookSession,
    private val onClose: () -> Unit,
) : ComicBookSession by delegate {
    override fun close() {
        try {
            delegate.close()
        } finally {
            onClose()
        }
    }
}
