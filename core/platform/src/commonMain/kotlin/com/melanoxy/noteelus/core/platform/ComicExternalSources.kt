package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.crypto.sha256
import com.melanoxy.noteelus.core.crypto.sha256Hex
import kotlinx.serialization.Serializable

/**
 * Prefix for legacy path-dependent external comic entries stored in `comic_reading_state`.
 * Cloud/LAN sync excludes these because they are derived from local source IDs and paths.
 */
const val EXTERNAL_COMIC_KEY_PREFIX = "ext_"

/**
 * Prefix for volume-independent content fingerprints computed from file size + head/mid/tail
 * samples (`fp_<24-hex>`). Safe for Drive/LAN sync and cover caching because they contain no
 * local filesystem path information.
 */
const val CONTENT_FINGERPRINT_KEY_PREFIX = "fp_"
private const val FINGERPRINT_SAMPLE_BYTES = 64 * 1024

private fun ByteArray.toLowerHex(limit: Int = size): String = buildString(limit * 2) {
    val hex = "0123456789abcdef"
    val count = minOf(limit, this@toLowerHex.size)
    for (i in 0 until count) {
        val b = this@toLowerHex[i].toInt() and 0xFF
        append(hex[b ushr 4])
        append(hex[b and 0x0F])
    }
}

private suspend fun readFingerprintChunk(
    source: RandomAccessByteSource,
    offset: Long,
    length: Int,
): ByteArray {
    if (length <= 0) return ByteArray(0)
    val buffer = ByteArray(length)
    var filled = 0
    while (filled < length) {
        val read = source.readAt(offset + filled, buffer, filled, length - filled)
        if (read <= 0) break
        filled += read
    }
    return if (filled == buffer.size) buffer else buffer.copyOf(filled)
}

/**
 * Computes a fast (<1 ms) volume-independent content fingerprint (`fp_<24-hex>`) from file size
 * plus up to three 64 KiB samples (head, middle, tail). Moving a folder across drives/volumes or
 * renaming the file preserves the exact same fingerprint.
 */
suspend fun computeComicContentFingerprint(source: RandomAccessByteSource): String {
    val size = source.size
    if (size <= 0L) {
        return "$CONTENT_FINGERPRINT_KEY_PREFIX${sha256("v1:0".encodeToByteArray()).toLowerHex(12)}"
    }
    val header = "v1:$size\u0000".encodeToByteArray()
    val headLen = minOf(FINGERPRINT_SAMPLE_BYTES.toLong(), size).toInt()
    val head = readFingerprintChunk(source, 0L, headLen)
    val mid = if (size > FINGERPRINT_SAMPLE_BYTES * 2L) {
        val midOffset = (size - FINGERPRINT_SAMPLE_BYTES) / 2L
        readFingerprintChunk(source, midOffset, FINGERPRINT_SAMPLE_BYTES)
    } else {
        ByteArray(0)
    }
    val tail = if (size > FINGERPRINT_SAMPLE_BYTES.toLong()) {
        readFingerprintChunk(source, size - FINGERPRINT_SAMPLE_BYTES, FINGERPRINT_SAMPLE_BYTES)
    } else {
        ByteArray(0)
    }
    val combined = ByteArray(header.size + head.size + mid.size + tail.size)
    var pos = 0
    header.copyInto(combined, pos); pos += header.size
    head.copyInto(combined, pos); pos += head.size
    mid.copyInto(combined, pos); pos += mid.size
    tail.copyInto(combined, pos)
    return "$CONTENT_FINGERPRINT_KEY_PREFIX${sha256(combined).toLowerHex(12)}"
}

fun externalComicKey(sourceId: String, relativePath: String): String {
    val normRel = relativePath.replace('\\', '/').trimStart('/')
    return "$EXTERNAL_COMIC_KEY_PREFIX${sha256Hex("$sourceId\u0000$normRel").take(24)}"
}

fun externalComicSourceId(handle: String): String =
    "src_${sha256Hex(handle.trim()).take(16)}"

fun parentFolderNameOfRelativePath(relativePath: String): String? {
    val norm = relativePath.replace('\\', '/').trimStart('/')
    val slash = norm.lastIndexOf('/')
    if (slash <= 0) return null
    val parentDir = norm.substring(0, slash)
    return parentDir.substringAfterLast('/').takeIf { it.isNotBlank() }
}

@Serializable
data class ComicExternalSource(
    val id: String,
    val displayName: String,
    val path: String,
    val bookmarkBase64: String? = null,
    val addedAtMillis: Long = 0L,
    val lastScannedAtMillis: Long = 0L,
    val itemCount: Int = 0,
    val isAccessible: Boolean = true,
    val isCloudSynced: Boolean = false,
    val isLanRemote: Boolean = false,
)

data class ComicExternalFileEntry(
    val sourceId: String,
    val relativePath: String,
    val uriOrPath: String,
    val fileName: String,
    val format: ComicFormat,
    val sizeBytes: Long?,
    val lastModifiedMillis: Long,
    val addedAtMillis: Long = 0L,
) {
    val key: String get() = externalComicKey(sourceId, relativePath)
    val parentFolderName: String? get() = parentFolderNameOfRelativePath(relativePath)
}

data class ComicExternalScanResult(
    val entries: List<ComicExternalFileEntry>,
    val isAccessible: Boolean,
    val resolvedDisplayName: String? = null,
    val refreshedBookmarkBase64: String? = null,
    val refreshedPath: String? = null,
)

data class ComicExternalIndexedMeta(
    val info: ComicBookInfo?,
    val cover: ComicPageImage?,
)

/**
 * Platform bridge for user-selected external comic source folders (outside Noteelus's own storage):
 * - Desktop: real filesystem paths + `Files.walk`
 * - Android: Storage Access Framework tree URIs with `takePersistableUriPermission` + zero-copy PFD
 * - iOS: security-scoped `NSURL` bookmarks + recursive `NSFileManager` enumeration
 * - Web: unsupported
 */
interface ComicExternalFolderAccess {
    val isSupported: Boolean

    suspend fun pickFolder(): ComicExternalSource?

    /** Fast (<1 ms) accessibility check without walking the folder tree; `null` if unknown. */
    suspend fun probeAccessible(source: ComicExternalSource): Boolean? = null

    suspend fun scanFolder(
        source: ComicExternalSource,
    ): ComicExternalScanResult

    suspend fun openRandomAccess(
        entry: ComicExternalFileEntry,
        source: ComicExternalSource,
    ): RandomAccessByteSource?

    suspend fun computeFingerprint(
        entry: ComicExternalFileEntry,
        source: ComicExternalSource,
    ): String? = openRandomAccess(entry, source)?.use { computeComicContentFingerprint(it) }

    suspend fun openComicSession(
        entry: ComicExternalFileEntry,
        source: ComicExternalSource,
        opener: ComicBookOpener,
    ): ComicBookSession?

    suspend fun infoOf(
        entry: ComicExternalFileEntry,
        source: ComicExternalSource,
        opener: ComicBookOpener,
    ): ComicBookInfo? = openComicSession(entry, source, opener)?.use { session ->
        val firstDim = if (session.pageCount > 0) session.probePageDimensions(0) else null
        val ratio = firstDim?.let { (w, h) -> if (w > 0 && h > 0) w / h.toFloat() else null }
        ComicBookInfo(
            format = session.format,
            pageCount = session.pageCount,
            firstPageAspectRatio = ratio,
            metadata = session.metadata,
        )
    }

    suspend fun renderCover(
        entry: ComicExternalFileEntry,
        source: ComicExternalSource,
        opener: ComicBookOpener,
        maxWidthPx: Int,
    ): ComicPageImage? = openComicSession(entry, source, opener)?.use { session ->
        if (session.pageCount <= 0) return@use null
        val coverIdx = session.pages.indexOfFirst { it.pageType == ComicPageType.FRONT_COVER }
            .takeIf { it >= 0 } ?: 0
        session.renderPage(coverIdx, maxWidthPx)
    }

    /**
     * Extracts [ComicBookInfo] and/or renders the cover thumbnail in a single archive open when
     * both are requested. Falls back to [infoOf]/[renderCover] when [openComicSession] returns null
     * (for instance, in lightweight test fakes).
     */
    suspend fun indexEntry(
        entry: ComicExternalFileEntry,
        source: ComicExternalSource,
        opener: ComicBookOpener,
        needInfo: Boolean,
        needCover: Boolean,
        coverMaxWidthPx: Int,
    ): ComicExternalIndexedMeta {
        if (!needInfo && !needCover) return ComicExternalIndexedMeta(null, null)
        if (needInfo && needCover) {
            val session = runCatching { openComicSession(entry, source, opener) }.getOrNull()
            if (session != null) {
                return session.use { s ->
                    val firstDim = if (s.pageCount > 0) s.probePageDimensions(0) else null
                    val ratio = firstDim?.let { (w, h) -> if (w > 0 && h > 0) w / h.toFloat() else null }
                    val info = ComicBookInfo(
                        format = s.format,
                        pageCount = s.pageCount,
                        firstPageAspectRatio = ratio,
                        metadata = s.metadata,
                    )
                    val cover = if (s.pageCount > 0) {
                        val coverIdx = s.pages.indexOfFirst { it.pageType == ComicPageType.FRONT_COVER }
                            .takeIf { it >= 0 } ?: 0
                        s.renderPage(coverIdx, coverMaxWidthPx)
                    } else null
                    ComicExternalIndexedMeta(info = info, cover = cover)
                }
            }
        }
        val info = if (needInfo) infoOf(entry, source, opener) else null
        val cover = if (needCover) renderCover(entry, source, opener, coverMaxWidthPx) else null
        return ComicExternalIndexedMeta(info = info, cover = cover)
    }

    suspend fun releaseFolder(source: ComicExternalSource) {}

    fun formatDisplayPath(source: ComicExternalSource): String = source.path

    suspend fun readPortableIndexBytes(source: ComicExternalSource): ByteArray? = null

    suspend fun writePortableIndexBytes(source: ComicExternalSource, bytes: ByteArray): Boolean = false

    suspend fun streamPortableCovers(
        source: ComicExternalSource,
        shouldDecode: (key: String) -> Boolean,
        onCover: suspend (key: String, jpegBytes: ByteArray) -> Unit,
    ): Int = 0

    suspend fun writePortableCovers(
        source: ComicExternalSource,
        keys: List<String>,
        readCoverBytes: suspend (key: String) -> ByteArray?,
    ): Boolean = false

    val canDeleteFiles: Boolean get() = false

    suspend fun deleteFile(
        entry: ComicExternalFileEntry,
        source: ComicExternalSource,
    ): Boolean = false
}

object UnsupportedComicExternalFolderAccess : ComicExternalFolderAccess {
    override val isSupported: Boolean = false
    override suspend fun pickFolder(): ComicExternalSource? = null
    override suspend fun scanFolder(source: ComicExternalSource): ComicExternalScanResult =
        ComicExternalScanResult(emptyList(), isAccessible = false)
    override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
    override suspend fun openComicSession(
        entry: ComicExternalFileEntry,
        source: ComicExternalSource,
        opener: ComicBookOpener,
    ): ComicBookSession? = null
}
