package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.filekit.core.platform.util.Platform
import com.melanoxy.noteelus.core.filekit.core.platform.util.PlatformUtil
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Font
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Surface
import org.jetbrains.skia.TextLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopImageTextLayoutReaderTest {

    @Test
    fun parsesVisionLayoutLinesAndCharacterWordIndices() {
        val raw = """
            L	0.1000	0.2000	0.6000	0.2800
            C	0.1000	0.2000	0.1500	0.2800	0
            C	0.1550	0.2000	0.2100	0.2800	0
            C	0.2500	0.2000	0.3100	0.2800	1
            L	0.1000	0.5000	0.4000	0.5400
        """.trimIndent()

        val lines = parseVisionTextLayout(raw)
        assertEquals(2, lines.size)
        assertEquals(3, lines[0].segments.size)
        assertEquals(0, lines[0].segments[0].wordIndex)
        assertEquals(0, lines[0].segments[1].wordIndex)
        assertEquals(1, lines[0].segments[2].wordIndex)
        assertEquals(1, lines[1].segments.size)
        assertEquals(lines[1].bounds, lines[1].segments[0])
    }

    @Test
    fun parsesTesseractTsvLayoutGroupingByLine() {
        val tsv = listOf(
            "level\tpage_num\tblock_num\tpar_num\tline_num\tword_num\tleft\ttop\twidth\theight\tconf\ttext",
            "1\t1\t0\t0\t0\t0\t0\t0\t1000\t500\t-1\t",
            "5\t1\t1\t1\t1\t1\t100\t50\t80\t40\t95\tHello",
            "5\t1\t1\t1\t1\t2\t200\t50\t100\t40\t96\tWorld",
            "5\t1\t1\t1\t2\t1\t100\t150\t120\t20\t90\tSecond",
        ).joinToString("\n")

        val lines = parseTesseractTsvLayout(tsv, imgW = 1000, imgH = 500)
        assertEquals(2, lines.size)
        assertEquals(2, lines[0].segments.size)
        assertEquals(0, lines[0].segments[0].wordIndex)
        assertEquals(1, lines[0].segments[1].wordIndex)
        assertEquals(0.1f, lines[0].bounds.left, 1e-4f)
        assertEquals(0.3f, lines[0].bounds.right, 1e-4f)
        assertEquals(1, lines[1].segments.size)
        assertEquals(0.3f, lines[1].bounds.top, 1e-4f)
    }

    @Test
    fun parsesWindowsOcrLayout() {
        val raw = """
            D	800	400
            L
            W	80	40	120	40
            W	220	40	80	40
            L
            W	80	200	100	20
        """.trimIndent()

        val lines = parseWindowsOcrLayout(raw)
        assertEquals(2, lines.size)
        assertEquals(2, lines[0].segments.size)
        assertEquals(0.1f, lines[0].bounds.left, 1e-4f)
        assertEquals(0.375f, lines[0].bounds.right, 1e-4f)
        assertEquals(1, lines[1].segments.size)
        assertEquals(0.5f, lines[1].bounds.top, 1e-4f)
    }

    @Test
    fun macOsVisionDetectsHeadingAndCaptionWithProportionalHeights() = runBlocking {
        if (PlatformUtil.current != Platform.MacOS) return@runBlocking
        if (MacCaptureNativeLoader.lib == null) return@runBlocking

        val pngBytes = Surface.makeRasterN32Premul(1000, 420).use { surface ->
            val canvas = surface.canvas
            canvas.clear(0xFF14181F.toInt())
            Paint().apply {
                color = 0xFFFFFFFF.toInt()
                isAntiAlias = true
            }.use { paint ->
                Font(null, 68f).use { headingFont ->
                    TextLine.make("Noteelus Smart Highlight", headingFont).use { line ->
                        canvas.drawTextLine(line, 70f, 150f, paint)
                    }
                }
                Font(null, 24f).use { captionFont ->
                    TextLine.make("macOS Windows Linux Android Web", captionFont).use { line ->
                        canvas.drawTextLine(line, 70f, 320f, paint)
                    }
                }
            }
            surface.makeImageSnapshot().use { img ->
                img.encodeToData(EncodedImageFormat.PNG)!!.bytes
            }
        }

        val lines = DesktopImageTextLayoutReader().readLayout(pngBytes).sortedBy { it.bounds.top }
        assertTrue(lines.size >= 2, "Expected at least 2 text lines from Vision layout, got ${lines.size}: $lines")
        val heading = lines.first()
        val caption = lines.last()
        assertTrue(heading.segments.size >= 5, "Expected character boxes on heading line, got ${heading.segments.size}")
        assertTrue(caption.segments.size >= 5, "Expected character boxes on caption line, got ${caption.segments.size}")
        assertTrue(
            heading.bounds.height > caption.bounds.height * 1.6f,
            "Expected heading height (${heading.bounds.height}) > 1.6 * caption height (${caption.bounds.height})",
        )
        assertTrue(heading.bounds.top < caption.bounds.top, "Expected top-to-bottom coordinates")
    }
}
