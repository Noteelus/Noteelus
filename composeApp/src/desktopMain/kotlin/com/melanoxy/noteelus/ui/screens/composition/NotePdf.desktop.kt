package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import coil3.request.ImageRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import noteelus.composeapp.generated.resources.Res
import org.jetbrains.skia.Data
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.OutputWStream
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Typeface
import org.jetbrains.skia.svg.SVGCanvas
import java.io.ByteArrayOutputStream

// The Skia of the desktop writes no PDF, but it writes SVG: the note is drawn twice as SVG, once
// with its text as text and once with its text as the outlines of its glyphs, and the PDF is
// written from both by SvgPdf
internal actual val DRAWS_PDF = true

// The fonts the app ships, which the system may not have: a PDF draws its text in them
private val BUNDLED_FONTS = listOf(
    "inter_light", "inter_regular", "inter_medium", "inter_semi_bold", "inter_bold",
    "literata_regular", "literata_medium", "literata_semi_bold", "literata_bold",
    "nunito_light", "nunito_regular", "nunito_semi_bold", "nunito_bold",
    "jetbrains_mono_regular", "space_mono_regular", "cascadia_code_regular",
)
private var bundledTypefaces: List<Typeface>? = null

// The layer is drawn again as SVG, which needs nothing recorded
internal actual fun ContentDrawScope.recordedForPdf(): Any? = null

// Skia draws the pictures on the CPU here
internal actual fun ImageRequest.Builder.drawableInPdf(): ImageRequest.Builder = this

// A note the SVG could not describe, or that SvgPdf could not read, is written of pictures
internal actual suspend fun drawnPdfOf(content: GraphicsLayer, recorded: Any?, raster: NoteRaster, spec: PdfPageSpec): ByteArray? {
    val perDp = content.size.width.toFloat() / raster.width
    val size = Size(content.size.width.toFloat(), content.size.height.toFloat())
    val pages = spec.bandsFor(raster)
    if (pages.isEmpty()) return null
    return try {
        val withText = svgOf(content, size, textAsOutlines = false)
        val withOutlines = svgOf(content, size, textAsOutlines = true)
        val fonts = bundledTypefaces ?: BUNDLED_FONTS.map {
            FontMgr.default.makeFromData(Data.makeFromBytes(Res.readBytes("font/$it.ttf")), 0) ?: error("Skia cannot read the font $it")
        }.also { bundledTypefaces = it }
        withContext(Dispatchers.Default) {
            SvgPdf(fonts).pdfOf(withText, withOutlines, size.width, pages, perDp, spec.scalePtPerDp / perDp, spec)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}

// The SVG Skia writes of what the layer draws, at its size in pixels. It is complete once its
// canvas is closed
private fun svgOf(content: GraphicsLayer, size: Size, textAsOutlines: Boolean): ByteArray {
    val bytes = ByteArrayOutputStream()
    val stream = OutputWStream(bytes)
    val canvas = SVGCanvas.make(Rect(0f, 0f, size.width, size.height), stream, textAsOutlines, false)
    try {
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas.asComposeCanvas(), size) { drawLayer(content) }
    } finally {
        canvas.close()
        stream.close()
    }
    return bytes.toByteArray()
}
