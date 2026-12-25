package com.melanoxy.noteelus.data.notes.services

import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.platform.ComicBookInfo
import com.melanoxy.noteelus.core.platform.ComicBookOpener
import com.melanoxy.noteelus.core.platform.ComicBookSession
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.platform.ComicPageType
import com.melanoxy.noteelus.core.platform.sniffComicFormat
import com.melanoxy.noteelus.data.notes.vault.ContainerVault

/**
 * Wraps a platform [ComicBookOpener] so comic archives inside an encrypted [ContainerVault] are
 * decrypted on-the-fly in memory via [ContainerVault.openSealedFileReader] for random-access
 * formats (`.cbz`, `.cbt`, `.pdf`), or via [ContainerVault.openedCopyOf] when a native decoder
 * requires a file path (`.cbr`, `.cb7`).
 */
class SealedComicBookOpener(
    val opener: ComicBookOpener,
    private val vault: () -> ContainerVault?,
) : ComicBookOpener {

    override fun supportsFormat(format: ComicFormat): Boolean = opener.supportsFormat(format)

    override suspend fun infoOf(path: String, fileName: String?): ComicBookInfo? {
        val targetVault = vault()
        if (targetVault != null && targetVault.isSealedPath(path)) {
            return open(path, fileName)?.use { session ->
                val firstDim = if (session.pageCount > 0) session.probePageDimensions(0) else null
                val ratio = firstDim?.let { (w, h) -> if (w > 0 && h > 0) w / h.toFloat() else null }
                ComicBookInfo(
                    format = session.format,
                    pageCount = session.pageCount,
                    firstPageAspectRatio = ratio,
                    metadata = session.metadata,
                )
            }
        }
        return opener.infoOf(path, fileName)
    }

    override suspend fun renderCover(path: String, maxWidthPx: Int, fileName: String?): ComicPageImage? {
        val targetVault = vault()
        if (targetVault != null && targetVault.isSealedPath(path)) {
            return open(path, fileName)?.use { session ->
                if (session.pageCount <= 0) return@use null
                val coverIdx = session.pages.indexOfFirst { it.pageType == ComicPageType.FRONT_COVER }
                    .takeIf { it >= 0 } ?: 0
                session.renderPage(coverIdx, maxWidthPx)
            }
        }
        return opener.renderCover(path, maxWidthPx, fileName)
    }

    override suspend fun open(path: String, fileName: String?): ComicBookSession? {
        val targetVault = vault()
        if (targetVault != null && targetVault.isSealedPath(path)) {
            val hint = ComicFormat.fromFileName(fileName ?: path) ?: ComicFormat.CBZ
            if (hint == ComicFormat.PDF) {
                // Delegate directly: underlying PdfDocumentRenderer is already SealedPdfDocumentRenderer
                return opener.open(path, fileName)
            }
            val reader = targetVault.openSealedFileReader(path)
            if (reader != null) {
                val byteSource = object : RandomAccessByteSource {
                    override val size: Long = reader.size
                    override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                        val n = reader.readAt(position, buffer, offset, length)
                        return if (n < 0) 0 else n
                    }
                    override fun close() = reader.close()
                }
                val detected = sniffComicFormat(byteSource) ?: hint
                if (detected == ComicFormat.CBZ || detected == ComicFormat.CBT ||
                    detected == ComicFormat.CBR || detected == ComicFormat.CB7
                ) {
                    val session = opener.openSource(byteSource, detected, fileName)
                    if (session != null) return session
                }
                runCatching { byteSource.close() }
            }
            // Fallback for native archive decoders that require a filesystem path (e.g. iOS RAR)
            val opened = targetVault.openedCopyOf(path) ?: return null
            return opener.open(opened, fileName ?: path.substringAfterLast('/'))
        }
        return opener.open(path, fileName)
    }

    override suspend fun openSource(
        source: RandomAccessByteSource,
        format: ComicFormat,
        fileName: String?,
    ): ComicBookSession? = opener.openSource(source, format, fileName)
}
