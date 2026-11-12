package com.melanoxy.noteelus.ui.screens.composition

import android.graphics.Picture
import android.os.Build
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.draw
import androidx.compose.ui.graphics.layer.GraphicsLayer
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.ceil

// Android writes the PDF itself: each page's canvas draws its band of the note, its text as text in
// the app's fonts, which the platform embeds, its shapes as shapes and its pictures as pictures
internal actual val DRAWS_PDF = true

// The layer holds a RenderNode, which a PDF page's canvas cannot draw: drawn there it would run the
// note's drawing again, and drawContent throws outside the frame that drew it. So the note is drawn
// once more in its frame, into a Picture, a list of drawing commands that any canvas plays later
internal actual fun ContentDrawScope.recordedForPdf(): Any? {
    val picture = Picture()
    val canvas = Canvas(picture.beginRecording(ceil(size.width).toInt(), ceil(size.height).toInt()))
    try {
        draw(this, layoutDirection, canvas, size) { this@recordedForPdf.drawContent() }
    } finally {
        picture.endRecording()
    }
    return picture
}

// A picture in the GPU's memory cannot be drawn on a PDF's canvas, and the screen's decoded picture
// may be one: the PDF's is decoded again, into the CPU's memory
internal actual fun ImageRequest.Builder.drawableInPdf(): ImageRequest.Builder =
    allowHardware(false).memoryCachePolicy(CachePolicy.DISABLED)

// A note whose drawing was not recorded, or that the platform could not write, is written of pictures
internal actual suspend fun drawnPdfOf(content: GraphicsLayer, recorded: Any?, raster: NoteRaster, pageEnds: List<Int>): ByteArray? {
    val picture = recorded as? Picture ?: return null
    // A picture of the GPU's memory would throw on the PDF's canvas. Android 8 cannot say: there,
    // the exception it throws gives the PDF of pictures
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && picture.requiresHardwareAcceleration()) return null
    // The picture is in pixels, the bands in dp
    val perDp = content.size.width.toFloat() / raster.width
    val scale = PDF_SCALE / perDp
    return try {
        withContext(Dispatchers.Default) {
            val document = PdfDocument()
            try {
                pdfPageBandsOf(pageEnds).forEachIndexed { index, band ->
                    val info = PdfDocument.PageInfo.Builder(PDF_PAGE_WIDTH.toInt(), PDF_PAGE_HEIGHT.toInt(), index + 1).create()
                    val page = document.startPage(info)
                    page.canvas.apply {
                        translate(band.xOnPage(0f), band.yOnPage(0f))
                        scale(scale, scale)
                        clipRect(0f, band.top * perDp, content.size.width.toFloat(), band.end * perDp)
                        drawPicture(picture)
                    }
                    document.finishPage(page)
                }
                ByteArrayOutputStream().also { document.writeTo(it) }.toByteArray()
            } finally {
                document.close()
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}
