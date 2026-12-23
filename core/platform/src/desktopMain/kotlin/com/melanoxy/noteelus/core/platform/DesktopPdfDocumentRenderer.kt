package com.melanoxy.noteelus.core.platform

import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import java.io.File
import kotlin.math.max

private const val MAX_PDF_RENDER_PX = 2400

class DesktopPdfDocumentRenderer : PdfDocumentRenderer {

    override val isSupported: Boolean = true
    override val supportsBytes: Boolean = true

    override suspend fun infoOf(path: String): PdfDocumentInfo? = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.isFile) return@withContext null
        runCatching {
            Loader.loadPDF(file).use(::extractInfo)
        }.getOrNull()
    }

    override suspend fun renderPage(path: String, pageIndex: Int, maxWidthPx: Int): PdfPageImage? =
        withContext(Dispatchers.IO) {
            val file = File(path)
            if (!file.isFile) return@withContext null
            runCatching {
                Loader.loadPDF(file).use { doc -> renderPageFromDocument(doc, pageIndex, maxWidthPx) }
            }.getOrNull()
        }

    override suspend fun infoOfBytes(bytes: ByteArray): PdfDocumentInfo? = withContext(Dispatchers.Default) {
        if (bytes.isEmpty()) return@withContext null
        runCatching {
            Loader.loadPDF(bytes).use(::extractInfo)
        }.getOrNull()
    }

    override suspend fun renderPageBytes(bytes: ByteArray, pageIndex: Int, maxWidthPx: Int): PdfPageImage? =
        withContext(Dispatchers.Default) {
            if (bytes.isEmpty()) return@withContext null
            runCatching {
                Loader.loadPDF(bytes).use { doc -> renderPageFromDocument(doc, pageIndex, maxWidthPx) }
            }.getOrNull()
        }

    private fun extractInfo(doc: PDDocument): PdfDocumentInfo? {
        val count = doc.numberOfPages
        if (count <= 0) return null
        val page = doc.getPage(0)
        val box = page.cropBox ?: page.mediaBox
        val rawW = box?.width ?: 0f
        val rawH = box?.height ?: 0f
        val rot = ((page.rotation % 360) + 360) % 360
        val (w, h) = if (rot == 90 || rot == 270) rawH to rawW else rawW to rawH
        val ratio = if (w > 0f && h > 0f) w / h else null
        return PdfDocumentInfo(pageCount = count, firstPageAspectRatio = ratio)
    }

    private fun renderPageFromDocument(doc: PDDocument, pageIndex: Int, maxWidthPx: Int): PdfPageImage? {
        if (pageIndex < 0 || pageIndex >= doc.numberOfPages) return null
        val page = doc.getPage(pageIndex)
        val box = page.cropBox ?: page.mediaBox ?: return null
        val rot = ((page.rotation % 360) + 360) % 360
        val pageW = if (rot == 90 || rot == 270) box.height else box.width
        val pageH = if (rot == 90 || rot == 270) box.width else box.height
        if (pageW <= 0f || pageH <= 0f) return null

        val targetMax = maxWidthPx.coerceIn(64, MAX_PDF_RENDER_PX)
        val longestSide = max(pageW, pageH)
        val scale = (targetMax / longestSide).coerceIn(0.15f, 4f)
        val buffered = PDFRenderer(doc).renderImage(pageIndex, scale, ImageType.RGB)
        return PdfPageImage(
            picture = buffered.toComposeImageBitmap(),
            width = buffered.width,
            height = buffered.height,
        )
    }
}
