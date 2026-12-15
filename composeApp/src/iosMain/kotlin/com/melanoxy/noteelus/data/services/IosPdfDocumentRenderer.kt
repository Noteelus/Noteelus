@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.melanoxy.noteelus.data.services

import androidx.compose.ui.graphics.asComposeImageBitmap
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSURL
import platform.PDFKit.PDFDocument
import platform.PDFKit.kPDFDisplayBoxCropBox
import platform.UIKit.UIImagePNGRepresentation
import kotlin.math.max
import kotlin.math.roundToInt

private const val MAX_IOS_PDF_RENDER_PX = 2048

class IosPdfDocumentRenderer : PdfDocumentRenderer {

    override val isSupported: Boolean = true
    override val supportsBytes: Boolean = true

    override suspend fun infoOf(path: String): PdfDocumentInfo? = withContext(Dispatchers.Default) {
        runCatching {
            val doc = PDFDocument(uRL = NSURL.fileURLWithPath(path))
            extractInfo(doc)
        }.getOrNull()
    }

    override suspend fun renderPage(path: String, pageIndex: Int, maxWidthPx: Int): PdfPageImage? =
        withContext(Dispatchers.Default) {
            runCatching {
                val doc = PDFDocument(uRL = NSURL.fileURLWithPath(path))
                renderPageFromDocument(doc, pageIndex, maxWidthPx)
            }.getOrNull()
        }

    override suspend fun infoOfBytes(bytes: ByteArray): PdfDocumentInfo? = withContext(Dispatchers.Default) {
        if (bytes.isEmpty()) return@withContext null
        runCatching {
            val doc = PDFDocument(data = bytes.toNSData())
            extractInfo(doc)
        }.getOrNull()
    }

    override suspend fun renderPageBytes(bytes: ByteArray, pageIndex: Int, maxWidthPx: Int): PdfPageImage? =
        withContext(Dispatchers.Default) {
            if (bytes.isEmpty()) return@withContext null
            runCatching {
                val doc = PDFDocument(data = bytes.toNSData())
                renderPageFromDocument(doc, pageIndex, maxWidthPx)
            }.getOrNull()
        }

    private fun extractInfo(doc: PDFDocument): PdfDocumentInfo? {
        val count = doc.pageCount.toInt()
        if (count <= 0) return null
        val page = doc.pageAtIndex(0u) ?: return PdfDocumentInfo(pageCount = count, firstPageAspectRatio = null)
        val (rawW, rawH) = page.boundsForBox(kPDFDisplayBoxCropBox).useContents { size.width to size.height }
        val rot = ((page.rotation.toInt() % 360) + 360) % 360
        val (w, h) = if (rot == 90 || rot == 270) rawH to rawW else rawW to rawH
        val ratio = if (w > 0.0 && h > 0.0) (w / h).toFloat() else null
        return PdfDocumentInfo(pageCount = count, firstPageAspectRatio = ratio)
    }

    private fun renderPageFromDocument(doc: PDFDocument, pageIndex: Int, maxWidthPx: Int): PdfPageImage? {
        val count = doc.pageCount.toInt()
        if (pageIndex < 0 || pageIndex >= count) return null
        val page = doc.pageAtIndex(pageIndex.toULong()) ?: return null
        val (rawW, rawH) = page.boundsForBox(kPDFDisplayBoxCropBox).useContents { size.width to size.height }
        val rot = ((page.rotation.toInt() % 360) + 360) % 360
        val pageW = if (rot == 90 || rot == 270) rawH else rawW
        val pageH = if (rot == 90 || rot == 270) rawW else rawH
        if (pageW <= 0.0 || pageH <= 0.0) return null

        val targetMax = maxWidthPx.coerceIn(64, MAX_IOS_PDF_RENDER_PX)
        val scale = (targetMax.toDouble() / max(pageW, pageH)).coerceIn(0.15, 4.0)
        val outW = (pageW * scale).roundToInt().coerceAtLeast(1)
        val outH = (pageH * scale).roundToInt().coerceAtLeast(1)
        val thumbnail = page.thumbnailOfSize(CGSizeMake(outW.toDouble(), outH.toDouble()), forBox = kPDFDisplayBoxCropBox)
        val pngData = UIImagePNGRepresentation(thumbnail) ?: return null
        val skiaImg = Image.makeFromEncoded(pngData.toByteArray())
        val bitmap = Bitmap.makeFromImage(skiaImg).asComposeImageBitmap()
        return PdfPageImage(picture = bitmap, width = bitmap.width, height = bitmap.height)
    }
}
