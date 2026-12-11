package com.melanoxy.noteelus.capture

import com.melanoxy.noteelus.data.capture.ScrollFrame
import com.melanoxy.noteelus.data.capture.ScrollStitcher
import com.melanoxy.noteelus.data.capture.StitchStepResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ScrollStitcherTest {

    private fun makeVirtualDocument(width: Int, totalRows: Int): IntArray {
        val pixels = IntArray(width * totalRows)
        for (y in 0 until totalRows) {
            for (x in 0 until width) {
                val r = ((y * 17 + (y / 8) * 41) and 0xFF)
                val g = ((y * 29 + x * 5) and 0xFF)
                val b = ((y * 53 + (x / 4) * 19) and 0xFF)
                pixels[y * width + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return pixels
    }

    private fun sliceViewport(
        doc: IntArray,
        width: Int,
        scrollOffset: Int,
        viewportHeight: Int,
        stickyHeaderRows: Int = 0,
        stickyFooterRows: Int = 0,
    ): ScrollFrame {
        val frame = IntArray(width * viewportHeight)
        for (y in 0 until viewportHeight) {
            when {
                y < stickyHeaderRows -> {
                    for (x in 0 until width) {
                        frame[y * width + x] = (0xFF shl 24) or (0x20 shl 16) or (0x40 shl 8) or 0x80
                    }
                }
                y >= viewportHeight - stickyFooterRows -> {
                    for (x in 0 until width) {
                        frame[y * width + x] = (0xFF shl 24) or (0x10 shl 16) or (0x20 shl 8) or 0x30
                    }
                }
                else -> {
                    val srcY = scrollOffset + (y - stickyHeaderRows)
                    System.arraycopy(doc, srcY * width, frame, y * width, width)
                }
            }
        }
        return ScrollFrame(width, viewportHeight, frame)
    }

    @Test
    fun stitchesMultipleManualScrollFramesAndIgnoresUnchanged() {
        val w = 120
        val viewportH = 160
        val doc = makeVirtualDocument(w, 600)
        val stitcher = ScrollStitcher()

        val f0 = sliceViewport(doc, w, scrollOffset = 0, viewportHeight = viewportH)
        assertTrue(stitcher.addFrame(f0) is StitchStepResult.Initialized)
        assertEquals(160, stitcher.currentTotalHeight)

        // Duplicate frame is ignored
        assertTrue(stitcher.addFrame(f0) is StitchStepResult.Unchanged)
        assertEquals(160, stitcher.currentTotalHeight)

        // Scroll down by 40px
        val f1 = sliceViewport(doc, w, scrollOffset = 40, viewportHeight = viewportH)
        val r1 = stitcher.addFrame(f1)
        assertTrue(r1 is StitchStepResult.Appended)
        assertEquals(40, r1.dy)
        assertEquals(200, stitcher.currentTotalHeight)

        // Scroll down by 55px
        val f2 = sliceViewport(doc, w, scrollOffset = 95, viewportHeight = viewportH)
        val r2 = stitcher.addFrame(f2)
        assertTrue(r2 is StitchStepResult.Appended)
        assertEquals(55, r2.dy)
        assertEquals(255, stitcher.currentTotalHeight)

        val png = stitcher.renderPngBytes()
        assertNotNull(png)
        assertTrue(png.isNotEmpty())
    }

    @Test
    fun detectsAndDeduplicatesStickyHeaderAndFooter() {
        val w = 120
        val viewportH = 160
        val header = 20
        val footer = 16
        val doc = makeVirtualDocument(w, 600)
        val stitcher = ScrollStitcher()

        val f0 = sliceViewport(doc, w, scrollOffset = 0, viewportHeight = viewportH, stickyHeaderRows = header, stickyFooterRows = footer)
        stitcher.addFrame(f0)

        val f1 = sliceViewport(doc, w, scrollOffset = 35, viewportHeight = viewportH, stickyHeaderRows = header, stickyFooterRows = footer)
        val r1 = stitcher.addFrame(f1)
        assertTrue(r1 is StitchStepResult.Appended)
        assertEquals(35, r1.dy)
        assertEquals(viewportH + 35, stitcher.currentTotalHeight)

        val combined = stitcher.buildCombinedPixels()!!
        // Verify header appears once at row 0 and body row at header+0 matches doc[0]
        assertEquals((0xFF shl 24) or (0x20 shl 16) or (0x40 shl 8) or 0x80, combined[0])
        assertEquals(doc[0], combined[header * w])
        // Verify footer appears at the very end
        assertEquals((0xFF shl 24) or (0x10 shl 16) or (0x20 shl 8) or 0x30, combined[(stitcher.currentTotalHeight - 1) * w])
    }
}
