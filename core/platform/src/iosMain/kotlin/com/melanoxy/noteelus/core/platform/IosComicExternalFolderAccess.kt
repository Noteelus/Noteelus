package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.common.randomUUID
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.filekit.core.FileKit
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.FileHandle
import okio.Path.Companion.toPath
import okio.buffer
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSDirectoryEnumerationSkipsHiddenFiles
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.bookmarkDataWithOptions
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

    override suspend fun pickFolder(): ComicExternalSource? {
        val picked = runCatching { FileKit.pickDirectory() }.getOrNull() ?: return null
        val nsUrl = picked.nsUrl
        val accessed = nsUrl.startAccessingSecurityScopedResource()
        return try {
            val bookmarkBytes = nsUrl.bookmarkDataWithOptions(
                options = 0uL,
                includingResourceValuesForKeys = null,
                relativeToURL = null,
                error = null,
            )?.toByteArray()
            val path = nsUrl.path ?: nsUrl.absoluteString ?: return null
            val display = nsUrl.lastPathComponent?.takeIf { it.isNotBlank() } ?: path.substringAfterLast('/')
            ComicExternalSource(
                id = externalComicSourceId(path),
                displayName = display.ifBlank { "Comics" },
                path = path,
                bookmarkBase64 = bookmarkBytes?.let { Base64.encode(it) },
                addedAtMillis = Clock.System.now().toEpochMilliseconds(),
            )
        } finally {
            if (accessed) nsUrl.stopAccessingSecurityScopedResource()
        }
    }

    override suspend fun scanFolder(
        source: ComicExternalSource,
    ): ComicExternalScanResult = withContext(Dispatchers.Default) {
        val url = resolveUrl(source)
            ?: return@withContext ComicExternalScanResult(emptyList(), isAccessible = false)
        val accessed = url.startAccessingSecurityScopedResource()
        try {
            val rootPath = url.path?.trimEnd('/') ?: return@withContext ComicExternalScanResult(emptyList(), isAccessible = false)
            val fm = NSFileManager.defaultManager
            if (!fm.fileExistsAtPath(rootPath)) {
                return@withContext ComicExternalScanResult(emptyList(), isAccessible = false)
            }
            val entries = mutableListOf<ComicExternalFileEntry>()
            walkIosDir(
                fm = fm,
                sourceId = source.id,
                rootPath = rootPath,
                currentPath = rootPath,
                depth = 0,
                out = entries,
            )
            entries.sortWith { a, b -> ComicEntryNaturalComparator.compare(a.relativePath, b.relativePath) }
            ComicExternalScanResult(
                entries = entries,
                isAccessible = true,
                resolvedDisplayName = url.lastPathComponent?.takeIf { it.isNotBlank() } ?: source.displayName,
            )
        } finally {
            if (accessed) url.stopAccessingSecurityScopedResource()
        }
    }

    private fun walkIosDir(
        fm: NSFileManager,
        sourceId: String,
        rootPath: String,
        currentPath: String,
        depth: Int,
        out: MutableList<ComicExternalFileEntry>,
    ) {
        if (depth > MAX_IOS_EXTERNAL_SCAN_DEPTH) return
        val dirUrl = NSURL.fileURLWithPath(currentPath, isDirectory = true)
        val children = fm.contentsOfDirectoryAtURL(
            url = dirUrl,
            includingPropertiesForKeys = null,
            options = NSDirectoryEnumerationSkipsHiddenFiles,
            error = null,
        ) ?: return

        for (raw in children) {
            val childUrl = raw as? NSURL ?: continue
            val name = childUrl.lastPathComponent?.takeIf { it.isNotBlank() } ?: continue
            if (name.startsWith('.')) continue
            val childPath = childUrl.path ?: continue
            val attrs = fm.attributesOfItemAtPath(childPath, error = null)
            val isDir = attrs?.get("NSFileType") == "NSFileTypeDirectory"
            if (isDir) {
                walkIosDir(fm, sourceId, rootPath, childPath, depth + 1, out)
            } else {
                val format = ComicFormat.fromFileName(name) ?: continue
                val rel = childPath.removePrefix(rootPath).trimStart('/')
                val size = (attrs?.get(NSFileSize) as? NSNumber)?.longValue
                val modMillis = ((attrs?.get(NSFileModificationDate) as? NSDate)?.timeIntervalSince1970?.times(1000.0))?.toLong() ?: 0L
                out += ComicExternalFileEntry(
                    sourceId = sourceId,
                    relativePath = rel,
                    uriOrPath = childPath,
                    fileName = name,
                    format = format,
                    sizeBytes = size,
                    lastModifiedMillis = modMillis,
                )
            }
        }
    }

    override suspend fun openRandomAccess(
        entry: ComicExternalFileEntry,
        source: ComicExternalSource,
    ): RandomAccessByteSource? = withContext(Dispatchers.Default) {
        val url = resolveUrl(source) ?: return@withContext null
        val accessed = url.startAccessingSecurityScopedResource()
        val handle = runCatching { platformFileSystem.openReadOnly(entry.uriOrPath.toPath()) }.getOrNull()
        if (handle == null) {
            if (accessed) url.stopAccessingSecurityScopedResource()
            return@withContext null
        }
        IosScopedRandomAccessSource(handle) {
            if (accessed) url.stopAccessingSecurityScopedResource()
        }
    }

    override suspend fun openComicSession(
        entry: ComicExternalFileEntry,
        source: ComicExternalSource,
        opener: ComicBookOpener,
    ): ComicBookSession? = withContext(Dispatchers.Default) {
        val url = resolveUrl(source) ?: return@withContext null
        val accessed = url.startAccessingSecurityScopedResource()
        val session = runCatching { opener.open(entry.uriOrPath, entry.fileName) }.getOrNull()
        if (session == null) {
            if (accessed) url.stopAccessingSecurityScopedResource()
            return@withContext null
        }
        IosScopedComicBookSession(session) {
            if (accessed) url.stopAccessingSecurityScopedResource()
        }
    }

    private fun resolveUrl(source: ComicExternalSource): NSURL? {
        val b64 = source.bookmarkBase64
        if (!b64.isNullOrBlank()) {
            val bytes = runCatching { Base64.decode(b64) }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) {
                val nsData = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
                val resolved = NSURL.URLByResolvingBookmarkData(
                    bookmarkData = nsData,
                    options = 0uL,
                    relativeToURL = null,
                    bookmarkDataIsStale = null,
                    error = null,
                )
                if (resolved != null) return resolved
            }
        }
        return if (source.path.isNotBlank()) NSURL.fileURLWithPath(source.path, isDirectory = true) else null
    }

    override suspend fun readPortableIndexBytes(source: ComicExternalSource): ByteArray? = withContext(Dispatchers.Default) {
        val url = resolveUrl(source) ?: return@withContext null
        val accessed = url.startAccessingSecurityScopedResource()
        try {
            val rootPath = url.path?.trimEnd('/') ?: return@withContext null
            val indexPath = "$rootPath/$PORTABLE_COMIC_CACHE_DIR/$PORTABLE_COMIC_INDEX_FILE".toPath()
            val meta = runCatching { platformFileSystem.metadataOrNull(indexPath) }.getOrNull() ?: return@withContext null
            val size = meta.size ?: return@withContext null
            if (!meta.isRegularFile || size <= 0L || size > MAX_PORTABLE_INDEX_BYTES) return@withContext null
            runCatching { platformFileSystem.read(indexPath) { readByteArray() } }.getOrNull()
        } finally {
            if (accessed) url.stopAccessingSecurityScopedResource()
        }
    }

    override suspend fun writePortableIndexBytes(source: ComicExternalSource, bytes: ByteArray): Boolean = withContext(Dispatchers.Default) {
        if (bytes.size.toLong() > MAX_PORTABLE_INDEX_BYTES) return@withContext false
        val url = resolveUrl(source) ?: return@withContext false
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
        val url = resolveUrl(source) ?: return@withContext 0
        val accessed = url.startAccessingSecurityScopedResource()
        try {
            val rootPath = url.path?.trimEnd('/') ?: return@withContext 0
            val coversPath = "$rootPath/$PORTABLE_COMIC_CACHE_DIR/$PORTABLE_COMIC_COVERS_FILE".toPath()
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
        val url = resolveUrl(source) ?: return@withContext false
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
