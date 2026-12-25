package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.crypto.sha256Hex
import kotlinx.serialization.Serializable

/**
 * Prefix for device-local external comic entries stored in `comic_reading_state` so cloud/LAN
 * sync cleanly excludes them while preserving local reading progress, bookmarks, and metadata.
 */
const val EXTERNAL_COMIC_KEY_PREFIX = "ext_"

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
    val includePdfs: Boolean = false,
    val addedAtMillis: Long = 0L,
    val lastScannedAtMillis: Long = 0L,
    val itemCount: Int = 0,
    val isAccessible: Boolean = true,
)

data class ComicExternalFileEntry(
    val sourceId: String,
    val relativePath: String,
    val uriOrPath: String,
    val fileName: String,
    val format: ComicFormat,
    val sizeBytes: Long?,
    val lastModifiedMillis: Long,
) {
    val key: String get() = externalComicKey(sourceId, relativePath)
    val parentFolderName: String? get() = parentFolderNameOfRelativePath(relativePath)
}

data class ComicExternalScanResult(
    val entries: List<ComicExternalFileEntry>,
    val isAccessible: Boolean,
    val resolvedDisplayName: String? = null,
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

    suspend fun scanFolder(
        source: ComicExternalSource,
        includePdfs: Boolean = source.includePdfs,
    ): ComicExternalScanResult

    suspend fun openRandomAccess(
        entry: ComicExternalFileEntry,
        source: ComicExternalSource,
    ): RandomAccessByteSource?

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

    suspend fun releaseFolder(source: ComicExternalSource) {}

    fun formatDisplayPath(source: ComicExternalSource): String = source.path
}

object UnsupportedComicExternalFolderAccess : ComicExternalFolderAccess {
    override val isSupported: Boolean = false
    override suspend fun pickFolder(): ComicExternalSource? = null
    override suspend fun scanFolder(source: ComicExternalSource, includePdfs: Boolean): ComicExternalScanResult =
        ComicExternalScanResult(emptyList(), isAccessible = false)
    override suspend fun openRandomAccess(entry: ComicExternalFileEntry, source: ComicExternalSource): RandomAccessByteSource? = null
    override suspend fun openComicSession(
        entry: ComicExternalFileEntry,
        source: ComicExternalSource,
        opener: ComicBookOpener,
    ): ComicBookSession? = null
}
