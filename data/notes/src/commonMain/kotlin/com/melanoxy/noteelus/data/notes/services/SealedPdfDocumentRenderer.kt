package com.melanoxy.noteelus.data.notes.services

import com.melanoxy.noteelus.core.platform.PdfDocumentInfo
import com.melanoxy.noteelus.core.platform.PdfDocumentRenderer
import com.melanoxy.noteelus.core.platform.PdfPageImage
import com.melanoxy.noteelus.data.notes.vault.ContainerVault

/**
 * Wraps a platform [PdfDocumentRenderer] so files stored inside an encrypted [ContainerVault] are
 * decrypted in memory when [PdfDocumentRenderer.supportsBytes] is true, or opened via a temporary
 * copy otherwise.
 */
class SealedPdfDocumentRenderer(
    val renderer: PdfDocumentRenderer,
    private val vault: () -> ContainerVault?,
) : PdfDocumentRenderer {

    override val isSupported: Boolean get() = renderer.isSupported
    override val supportsBytes: Boolean get() = renderer.supportsBytes

    override suspend fun infoOf(path: String): PdfDocumentInfo? {
        if (!renderer.isSupported) return null
        val targetVault = vault()
        if (targetVault != null && targetVault.isSealedPath(path)) {
            if (renderer.supportsBytes) {
                val bytes = targetVault.openPicture(path) ?: return null
                return renderer.infoOfBytes(bytes)
            }
            val opened = targetVault.openedCopyOf(path) ?: return null
            return renderer.infoOf(opened)
        }
        return renderer.infoOf(path)
    }

    override suspend fun renderPage(path: String, pageIndex: Int, maxWidthPx: Int): PdfPageImage? {
        if (!renderer.isSupported) return null
        val targetVault = vault()
        if (targetVault != null && targetVault.isSealedPath(path)) {
            if (renderer.supportsBytes) {
                val bytes = targetVault.openPicture(path) ?: return null
                return renderer.renderPageBytes(bytes, pageIndex, maxWidthPx)
            }
            val opened = targetVault.openedCopyOf(path) ?: return null
            return renderer.renderPage(opened, pageIndex, maxWidthPx)
        }
        return renderer.renderPage(path, pageIndex, maxWidthPx)
    }

    override suspend fun infoOfBytes(bytes: ByteArray): PdfDocumentInfo? = renderer.infoOfBytes(bytes)

    override suspend fun renderPageBytes(bytes: ByteArray, pageIndex: Int, maxWidthPx: Int): PdfPageImage? =
        renderer.renderPageBytes(bytes, pageIndex, maxWidthPx)
}
