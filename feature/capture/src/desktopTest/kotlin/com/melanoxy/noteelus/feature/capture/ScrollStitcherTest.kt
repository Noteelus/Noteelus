package com.melanoxy.noteelus.feature.capture

import com.melanoxy.noteelus.feature.capture.data.ScrollFrame
import com.melanoxy.noteelus.feature.capture.data.ScrollStitcher
import com.melanoxy.noteelus.feature.capture.data.StitchStepResult
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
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

    /**
     * Simulates a realistic predominantly-white webpage (>90% white background) with distinct
     * dark text lines separated by white margins and blank gaps between paragraphs.
     */
    private fun makeWhiteTextWebpage(width: Int, totalRows: Int, topBlankRows: Int = 44): IntArray {
        val white = 0xFFFFFFFF.toInt()
        val ink = 0xFF1A1D21.toInt()
        val pixels = IntArray(width * totalRows) { white }
        var lineIdx = 0
        var y = topBlankRows
        while (y + 12 < totalRows) {
            val rng = Random(lineIdx * 7919 + 1337)
            val lineLen = rng.nextInt(60, (width - 52).coerceAtLeast(61))
            val startX = if (lineIdx % 5 == 0) 24 else 32
            for (dy in 0 until 10) {
                val rowOff = (y + dy) * width
                var x = startX
                while (x < (startX + lineLen).coerceAtMost(width - 28)) {
                    val wordW = rng.nextInt(8, 26)
                    for (wx in 0 until wordW) {
                        val px = x + wx
                        if (px >= width - 28) break
                        if (rng.nextInt(3) == 0) {
                            pixels[rowOff + px] = ink
                        }
                    }
                    x += wordW + rng.nextInt(4, 10)
                }
            }
            lineIdx++
            // Extra blank gap every 5 lines (paragraph break)
            y += if (lineIdx % 5 == 0) 34 else 18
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
        scrollbarThumbTop: Int = -1,
    ): ScrollFrame {
        val frame = IntArray(width * viewportHeight)
        val totalDocRows = doc.size / width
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
                    if (srcY in 0 until totalDocRows) {
                        System.arraycopy(doc, srcY * width, frame, y * width, width)
                    } else {
                        // Overscroll gray background
                        for (x in 0 until width) frame[y * width + x] = 0xFFE8EAED.toInt()
                    }
                }
            }
        }
        if (scrollbarThumbTop >= 0) {
            val thumbH = 36
            val barLeft = (width - 10).coerceAtLeast(0)
            for (y in scrollbarThumbTop until (scrollbarThumbTop + thumbH).coerceAtMost(viewportHeight)) {
                for (x in barLeft until width - 2) {
                    frame[y * width + x] = 0xFF666A70.toInt()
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
        assertEquals((0xFF shl 24) or (0x20 shl 16) or (0x40 shl 8) or 0x80, combined[0])
        assertEquals(doc[0], combined[header * w])
        assertEquals((0xFF shl 24) or (0x10 shl 16) or (0x20 shl 8) or 0x30, combined[(stitcher.currentTotalHeight - 1) * w])
    }

    @Test
    fun backAndForthScrollingNeverDuplicatesContent() {
        val w = 240
        val viewportH = 220
        val doc = makeWhiteTextWebpage(w, 900, topBlankRows = 36)
        val stitcher = ScrollStitcher()

        val sequence = listOf(
            0, 45, 95, 160,
            // Scroll back up repeatedly
            120, 70, 25,
            // Wiggle back and forth inside already-captured territory
            65, 40, 110, 155,
            // Finally advance past previous high-water mark (160)
            210, 265,
            // Scroll back up again and stop there
            180,
        )
        for (offset in sequence) {
            stitcher.addFrame(sliceViewport(doc, w, scrollOffset = offset, viewportHeight = viewportH))
        }

        val expectedHeight = viewportH + 265
        assertEquals(expectedHeight, stitcher.currentTotalHeight)
        val combined = stitcher.buildCombinedPixels()!!
        val expectedPixels = doc.copyOfRange(0, expectedHeight * w)
        assertContentEquals(expectedPixels, combined)
    }

    @Test
    fun blankTopMarginOnWhiteWebpageIsNotMistakenForStickyHeader() {
        val w = 320
        val viewportH = 260
        val doc = makeWhiteTextWebpage(w, 900, topBlankRows = 48)
        val stitcher = ScrollStitcher()

        stitcher.addFrame(sliceViewport(doc, w, scrollOffset = 0, viewportHeight = viewportH))
        val r1 = stitcher.addFrame(sliceViewport(doc, w, scrollOffset = 30, viewportHeight = viewportH))
        assertTrue(r1 is StitchStepResult.Appended, "Expected Appended, got $r1")
        assertEquals(30, r1.dy)

        val r2 = stitcher.addFrame(sliceViewport(doc, w, scrollOffset = 90, viewportHeight = viewportH))
        assertTrue(r2 is StitchStepResult.Appended, "Expected Appended, got $r2")
        assertEquals(60, r2.dy)

        val expectedHeight = viewportH + 90
        assertEquals(expectedHeight, stitcher.currentTotalHeight)
        assertContentEquals(doc.copyOfRange(0, expectedHeight * w), stitcher.buildCombinedPixels()!!)
    }

    @Test
    fun blinkingCursorBeforeFirstScrollDoesNotPoisonStickyMargins() {
        val w = 240
        val viewportH = 200
        val doc = makeWhiteTextWebpage(w, 700, topBlankRows = 16)
        val stitcher = ScrollStitcher()

        val f0 = sliceViewport(doc, w, scrollOffset = 0, viewportHeight = viewportH)
        stitcher.addFrame(f0)

        // Simulate a blinking caret (2x14px black rectangle) in the middle of frame 0 without scrolling
        val blinkedPixels = f0.pixels.copyOf()
        for (y in 90 until 104) {
            blinkedPixels[y * w + 100] = 0xFF000000.toInt()
            blinkedPixels[y * w + 101] = 0xFF000000.toInt()
        }
        val blinkRes = stitcher.addFrame(ScrollFrame(w, viewportH, blinkedPixels))
        assertTrue(blinkRes is StitchStepResult.Unchanged, "Expected Unchanged for blinking caret, got $blinkRes")

        // Now scroll down cleanly — full viewport height should participate (no falsely locked 25% margins)
        val r1 = stitcher.addFrame(sliceViewport(doc, w, scrollOffset = 50, viewportHeight = viewportH))
        assertTrue(r1 is StitchStepResult.Appended, "Expected Appended after real scroll, got $r1")
        assertEquals(50, r1.dy)
        assertEquals(viewportH + 50, stitcher.currentTotalHeight)
    }

    @Test
    fun movingRightEdgeScrollbarDoesNotCorruptAlignment() {
        val w = 300
        val viewportH = 220
        val doc = makeWhiteTextWebpage(w, 800, topBlankRows = 20)
        val stitcher = ScrollStitcher()

        stitcher.addFrame(sliceViewport(doc, w, scrollOffset = 0, viewportHeight = viewportH, scrollbarThumbTop = 4))
        val r1 = stitcher.addFrame(sliceViewport(doc, w, scrollOffset = 42, viewportHeight = viewportH, scrollbarThumbTop = 28))
        assertTrue(r1 is StitchStepResult.Appended, "Expected Appended, got $r1")
        assertEquals(42, r1.dy)

        val r2 = stitcher.addFrame(sliceViewport(doc, w, scrollOffset = 90, viewportHeight = viewportH, scrollbarThumbTop = 58))
        assertTrue(r2 is StitchStepResult.Appended, "Expected Appended, got $r2")
        assertEquals(48, r2.dy)

        assertEquals(viewportH + 90, stitcher.currentTotalHeight)
    }

    @Test
    fun recoversCleanlyAfterTooFastScrollJumpWithoutDuplication() {
        val w = 240
        val viewportH = 200
        val doc = makeWhiteTextWebpage(w, 1200, topBlankRows = 16)
        val stitcher = ScrollStitcher()

        stitcher.addFrame(sliceViewport(doc, w, scrollOffset = 0, viewportHeight = viewportH))
        val r1 = stitcher.addFrame(sliceViewport(doc, w, scrollOffset = 60, viewportHeight = viewportH))
        assertTrue(r1 is StitchStepResult.Appended)
        assertEquals(60, r1.dy)

        // Huge jump with zero overlap -> NoMatch, height stays untouched
        val lost = stitcher.addFrame(sliceViewport(doc, w, scrollOffset = 500, viewportHeight = viewportH))
        assertTrue(lost is StitchStepResult.NoMatch, "Expected NoMatch on huge jump, got $lost")
        assertEquals(viewportH + 60, stitcher.currentTotalHeight)

        // User scrolls back into overlap at offset = 110 -> stitcher recovers directly against canvas
        val recovered = stitcher.addFrame(sliceViewport(doc, w, scrollOffset = 110, viewportHeight = viewportH))
        assertTrue(recovered is StitchStepResult.Appended, "Expected recovery Appended, got $recovered")
        assertEquals(50, recovered.dy)
        assertEquals(viewportH + 110, stitcher.currentTotalHeight)

        // Continue scrolling normally
        val r3 = stitcher.addFrame(sliceViewport(doc, w, scrollOffset = 165, viewportHeight = viewportH))
        assertTrue(r3 is StitchStepResult.Appended)
        assertEquals(55, r3.dy)
        assertEquals(viewportH + 165, stitcher.currentTotalHeight)
        assertContentEquals(doc.copyOfRange(0, (viewportH + 165) * w), stitcher.buildCombinedPixels()!!)
    }

    @Test
    fun topRubberBandOverscrollAndSlowStartWithStickyHeader() {
        val w = 200
        val viewportH = 180
        val header = 22
        val doc = makeVirtualDocument(w, 700)
        val stitcher = ScrollStitcher()

        stitcher.addFrame(sliceViewport(doc, w, scrollOffset = 0, viewportHeight = viewportH, stickyHeaderRows = header))

        // Slow incremental steps at start (3px, 6px, 12px) should still cleanly detect sticky header
        assertTrue(stitcher.addFrame(sliceViewport(doc, w, scrollOffset = 3, viewportHeight = viewportH, stickyHeaderRows = header)) is StitchStepResult.Unchanged)
        assertTrue(stitcher.addFrame(sliceViewport(doc, w, scrollOffset = 6, viewportHeight = viewportH, stickyHeaderRows = header)) is StitchStepResult.Unchanged)
        val r12 = stitcher.addFrame(sliceViewport(doc, w, scrollOffset = 12, viewportHeight = viewportH, stickyHeaderRows = header))
        assertTrue(r12 is StitchStepResult.Appended, "Expected Appended at 12px, got $r12")
        assertEquals(12, r12.dy)
        assertEquals(viewportH + 12, stitcher.currentTotalHeight)

        // Rubber-band bounce back above top (-15px) then return to 0 and continue to +40px
        val bounce = stitcher.addFrame(sliceViewport(doc, w, scrollOffset = -15, viewportHeight = viewportH, stickyHeaderRows = header))
        assertTrue(bounce is StitchStepResult.Rewound, "Expected Rewound on top bounce, got $bounce")
        assertEquals(viewportH + 12, stitcher.currentTotalHeight)

        stitcher.addFrame(sliceViewport(doc, w, scrollOffset = 0, viewportHeight = viewportH, stickyHeaderRows = header))
        assertEquals(viewportH + 12, stitcher.currentTotalHeight)

        val r40 = stitcher.addFrame(sliceViewport(doc, w, scrollOffset = 40, viewportHeight = viewportH, stickyHeaderRows = header))
        assertTrue(r40 is StitchStepResult.Appended)
        assertEquals(28, r40.dy)
        assertEquals(viewportH + 40, stitcher.currentTotalHeight)
    }

    /**
     * Simulates a 2x Retina webpage downscaled to 1x (as `captureRectBgra` delivers on macOS)
     * with fractional 0.5px scroll offsets (odd Retina pixels) plus rapid 60%-viewport steps.
     */
    @Test
    fun handlesSubPixelRetinaScrollPhaseShiftsAndFastScroll() {
        val w2x = 600
        val h2x = 2400
        val doc2x = makeWhiteTextWebpage(w2x, h2x, topBlankRows = 40)

        fun captureDownscaled1x(scrollOffset2x: Int, viewportH1x: Int): ScrollFrame {
            val w1x = w2x / 2
            val out = IntArray(w1x * viewportH1x)
            for (y in 0 until viewportH1x) {
                val y2 = scrollOffset2x + y * 2
                for (x in 0 until w1x) {
                    val x2 = x * 2
                    val p00 = doc2x[y2 * w2x + x2]
                    val p01 = doc2x[y2 * w2x + x2 + 1]
                    val p10 = doc2x[(y2 + 1) * w2x + x2]
                    val p11 = doc2x[(y2 + 1) * w2x + x2 + 1]
                    val r = (((p00 ushr 16) and 0xFF) + ((p01 ushr 16) and 0xFF) + ((p10 ushr 16) and 0xFF) + ((p11 ushr 16) and 0xFF) + 2) ushr 2
                    val g = (((p00 ushr 8) and 0xFF) + ((p01 ushr 8) and 0xFF) + ((p10 ushr 8) and 0xFF) + ((p11 ushr 8) and 0xFF) + 2) ushr 2
                    val b = ((p00 and 0xFF) + (p01 and 0xFF) + (p10 and 0xFF) + (p11 and 0xFF) + 2) ushr 2
                    out[y * w1x + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            return ScrollFrame(w1x, viewportH1x, out)
        }

        val viewportH1x = 220
        val stitcher = ScrollStitcher()
        // Mix of odd Retina offsets (0.5px phase shifts at 1x) + fast jumps (~130px = ~60% viewport) + back-and-forth
        val offsets2x = listOf(0, 61, 137, 295, 541, 413, 541, 799, 1045)
        for ((idx, off2x) in offsets2x.withIndex()) {
            val res = stitcher.addFrame(captureDownscaled1x(off2x, viewportH1x))
            assertTrue(
                res !is StitchStepResult.NoMatch,
                "Step #$idx (offset2x=$off2x) unexpectedly lost tracking: $res",
            )
        }
        val expected1x = viewportH1x + (1045 / 2)
        assertTrue(
            kotlin.math.abs(stitcher.currentTotalHeight - expected1x) <= 2,
            "Expected total height near $expected1x (±2px), got ${stitcher.currentTotalHeight}",
        )
    }

    @Test
    fun healsDirtyBottomEdgeAndForcesOpaquePngAlpha() {
        val w = 200
        val viewportH = 180
        val doc = makeVirtualDocument(w, 600)
        val stitcher = ScrollStitcher()

        fun frameWithCorruptedBottomRow(offset: Int): ScrollFrame {
            val base = sliceViewport(doc, w, scrollOffset = offset, viewportHeight = viewportH)
            val bgra = ByteArray(w * viewportH * 4)
            for (i in base.pixels.indices) {
                val p = base.pixels[i]
                val o = i * 4
                bgra[o] = (p and 0xFF).toByte()
                bgra[o + 1] = ((p ushr 8) and 0xFF).toByte()
                bgra[o + 2] = ((p ushr 16) and 0xFF).toByte()
                bgra[o + 3] = 0xFF.toByte()
            }
            // Corrupt the very last row (y = viewportH - 1) as transparent black (simulating SCK letterbox)
            val lastRowOff = (viewportH - 1) * w * 4
            for (i in 0 until w * 4) bgra[lastRowOff + i] = 0
            return ScrollFrame.fromBgraBytes(w, viewportH, bgra)
        }

        for (offset in listOf(0, 30, 65, 105, 145)) {
            stitcher.addFrame(frameWithCorruptedBottomRow(offset))
        }

        val combined = stitcher.buildCombinedPixels()!!
        val totalH = stitcher.currentTotalHeight
        assertEquals(viewportH + 145, totalH)

        // Every interior row (all rows before the very last bottom row of the final frame) must match doc cleanly
        // with zero horizontal stripe artifacts and 100% opaque alpha.
        for (y in 0 until totalH - 1) {
            for (x in 0 until w) {
                val p = combined[y * w + x]
                assertEquals(0xFF, (p ushr 24) and 0xFF, "Pixel ($x,$y) must be opaque")
                assertEquals(doc[y * w + x], p, "Interior row $y should be healed of bottom-edge stripe")
            }
        }
        val png = stitcher.renderPngBytes()
        assertNotNull(png)
        assertTrue(png.isNotEmpty())
    }
}
