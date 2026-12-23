package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.testing.fixtures.RepoPaths
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Data
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.Image
import org.jetbrains.skia.OutputWStream
import org.jetbrains.skia.Paint
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import org.jetbrains.skia.svg.SVGCanvas
import java.io.ByteArrayOutputStream
import java.util.zip.Inflater
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// SvgPdf draws a photo as a photo: Coil draws it scaled into its box and cropped by its rounded
// corners, which the SVG writes as a picture placed by a matrix under a clip
class SvgPdfTest {

    private val inter = FontMgr.default.makeFromData(
        Data.makeFromBytes(RepoPaths.composeResource("font/inter_regular.ttf").readBytes()), 0,
    )!!

    // A photo of 300 × 200 pixels, red on its left half and blue on its right
    private val photo: Image = Surface.makeRasterN32Premul(300, 200).let { surface ->
        Paint().use { paint ->
            paint.color = 0xFFE03020.toInt()
            surface.canvas.drawRect(Rect(0f, 0f, 150f, 200f), paint)
            paint.color = 0xFF2050E0.toInt()
            surface.canvas.drawRect(Rect(150f, 0f, 300f, 200f), paint)
        }
        surface.makeImageSnapshot()
    }

    private fun svgOf(textAsOutlines: Boolean, draw: (Canvas) -> Unit): ByteArray {
        val bytes = ByteArrayOutputStream()
        val stream = OutputWStream(bytes)
        val canvas = SVGCanvas.make(Rect(0f, 0f, 400f, 400f), stream, textAsOutlines, false)
        draw(canvas)
        canvas.close()
        stream.close()
        return bytes.toByteArray()
    }

    @Test
    fun aCroppedPhotoIsAPictureOfItsOwnPixelsUnderItsText() {
        val draw: (Canvas) -> Unit = { canvas ->
            canvas.save()
            canvas.clipRRect(RRect.makeXYWH(20f, 20f, 200f, 200f, 12f), true)
            // Cropped to its middle, as ContentScale.Crop draws it into a square
            canvas.drawImageRect(photo, Rect(50f, 0f, 250f, 200f), Rect(20f, 20f, 220f, 220f))
            canvas.restore()
            Paint().use { paint -> canvas.drawString("Légende", 20f, 260f, org.jetbrains.skia.Font(inter, 20f), paint) }
        }

        val pdf = SvgPdf(listOf(inter, inter)).pdfOf(svgOf(false, draw), svgOf(true, draw), 400f, listOf(400f), 1f)

        val text = String(pdf, Charsets.ISO_8859_1)
        assertTrue("/Subtype /Type3" in text, "the caption is text")
        val pictures = Regex("/Subtype /Image /Width (\\d+) /Height (\\d+)").findAll(text).map { it.groupValues[1].toInt() to it.groupValues[2].toInt() }.toList()
        assertTrue(pictures.any { (width, height) -> width >= 200 && height >= 200 }, "the photo at its pixels: $pictures")
        assertTrue("/DCTDecode" in text, "an opaque photo is a JPEG")
        // Placed where it was drawn, under the clip of its corners
        val page = pageContentOf(pdf)
        assertTrue(Regex(" re W n\n").findAll(page).count() == 1, "the band of the page")
        assertTrue("\nW n\n" in page.substringAfter(" re W n\n"), "the corners clip the photo: $page")
        // Its 300 × 200 pixels across 300 × 200 points, its middle in the square
        assertTrue("300 0 0 -200 -30 220 cm\n/I0 Do\n" in page, page)
        assertEquals(1, Regex("BT\n").findAll(page).count(), "one run of text")
    }

    private fun pageContentOf(pdf: ByteArray): String {
        val text = String(pdf, Charsets.ISO_8859_1)
        val page = Regex("/Contents (\\d+) 0 R").find(text)!!.groupValues[1]
        val stream = Regex("\n$page 0 obj\n<< .*?/Length (\\d+) >>\nstream\n").find(text)!!
        val start = stream.range.last + 1
        val inflater = Inflater()
        inflater.setInput(pdf, start, stream.groupValues[1].toInt())
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(1 shl 16)
        while (!inflater.finished()) out.write(buffer, 0, inflater.inflate(buffer))
        inflater.end()
        return out.toString(Charsets.ISO_8859_1)
    }
}
