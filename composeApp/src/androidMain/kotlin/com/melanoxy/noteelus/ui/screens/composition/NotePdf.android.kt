package com.melanoxy.noteelus.ui.screens.composition

import android.graphics.pdf.PdfDocument
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.CancellationException
import java.io.ByteArrayOutputStream

// Android writes PDFs itself, with Skia: its text stays text, in the fonts of the note, which it
// embeds, and its shapes stay shapes
internal actual val DRAWS_PDF = true

// A layer drawn on the canvas of a PDF page, which is not the GPU's, draws what it holds again as
// it drew it the first time: text with its glyphs, shapes with their paths. A picture the GPU
// holds cannot be drawn there, as a photo Coil decoded: that note is written of pictures instead
internal actual suspend fun drawnPdfOf(content: GraphicsLayer, raster: NoteRaster, pageEnds: List<Int>): ByteArray? {
    val perDp = content.size.width.toFloat() / raster.width
    val size = Size(content.size.width.toFloat(), content.size.height.toFloat())
    val document = PdfDocument()
    try {
        var top = 0
        pageEnds.forEachIndexed { index, end ->
            val info = PdfDocument.PageInfo.Builder(PDF_PAGE_WIDTH.toInt(), PDF_PAGE_HEIGHT.toInt(), index + 1).create()
            val page = document.startPage(info)
            page.canvas.apply {
                translate(PDF_SIDE_MARGIN, PDF_TOP_MARGIN)
                scale(PDF_SCALE / perDp, PDF_SCALE / perDp)
                translate(0f, -top * perDp)
                clipRect(0f, top * perDp, size.width, end * perDp)
            }
            CanvasDrawScope().draw(Density(perDp), LayoutDirection.Ltr, Canvas(page.canvas), size) { drawLayer(content) }
            document.finishPage(page)
            top = end
        }
        return ByteArrayOutputStream().also { document.writeTo(it) }.toByteArray()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        return null
    } finally {
        document.close()
    }
}
