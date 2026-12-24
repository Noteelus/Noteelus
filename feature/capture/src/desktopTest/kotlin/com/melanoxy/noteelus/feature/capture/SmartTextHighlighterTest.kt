package com.melanoxy.noteelus.feature.capture

import com.melanoxy.noteelus.core.platform.ImageTextBox
import com.melanoxy.noteelus.core.platform.ImageTextLine
import com.melanoxy.noteelus.feature.capture.ui.computeSmartTextHighlights
import com.melanoxy.noteelus.feature.capture.ui.computeWordHighlightAt
import com.melanoxy.noteelus.feature.capture.ui.findTextLineAt
import com.melanoxy.noteelus.feature.capture.ui.normalizeTextLinesForHighlighting
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SmartTextHighlighterTest {

    private fun wordBoxes(
        text: String,
        startX: Float,
        top: Float,
        bottom: Float,
        charW: Float,
        spaceW: Float = charW,
    ): ImageTextLine {
        val segs = mutableListOf<ImageTextBox>()
        var x = startX
        var wordIdx = 0
        var inWord = false
        for (ch in text) {
            if (ch == ' ') {
                if (inWord) {
                    wordIdx++
                    inWord = false
                }
                x += spaceW
            } else {
                inWord = true
                segs += ImageTextBox(x, top, x + charW, bottom, wordIndex = wordIdx)
                x += charW
            }
        }
        return ImageTextLine(
            bounds = ImageTextBox(segs.minOf { it.left }, top, segs.maxOf { it.right }, bottom),
            segments = segs,
        )
    }

    @Test
    fun mergesSameRowFragmentsWhileKeepingDistantColumnsSeparate() {
        val mac = wordBoxes("macOS", startX = 0.10f, top = 0.60f, bottom = 0.64f, charW = 0.015f)
        val win = wordBoxes("Windows", startX = 0.21f, top = 0.60f, bottom = 0.64f, charW = 0.015f)
        val linux = wordBoxes("Linux", startX = 0.35f, top = 0.60f, bottom = 0.64f, charW = 0.015f)
        val farCol = wordBoxes("Sidebar", startX = 0.78f, top = 0.60f, bottom = 0.64f, charW = 0.015f)

        val merged = normalizeTextLinesForHighlighting(listOf(farCol, linux, mac, win))
        assertEquals(2, merged.size)
        assertEquals(0.10f, merged[0].bounds.left, 1e-4f)
        assertEquals(linux.bounds.right, merged[0].bounds.right, 1e-4f)
        // Distinct word indices after merge
        assertEquals(setOf(0, 1, 2), merged[0].segments.map { it.wordIndex }.toSet())
        assertEquals(0.78f, merged[1].bounds.left, 1e-4f)
    }

    @Test
    fun singleLineLeftToRightDragSnapsToCharactersAndLineHeight() {
        val line = wordBoxes("macOS Windows Linux", startX = 0.10f, top = 0.70f, bottom = 0.74f, charW = 0.015f)
        val lines = normalizeTextLinesForHighlighting(listOf(line))

        val hl = computeSmartTextHighlights(
            startX = 0.10f,
            startY = 0.72f,
            endX = 0.174f,
            endY = 0.72f,
            anchorLineIndex = 0,
            lines = lines,
            colorArgb = 0xFFFFD60A.toInt(),
            strokeRatio = 0.005f,
            baseId = 10L,
        )
        assertEquals(1, hl.size)
        val box = hl[0]
        assertTrue(box.left < 0.10f && box.left > 0.09f)
        assertTrue(box.right > 0.175f && box.right < 0.19f)
        assertTrue(box.top < 0.70f && box.bottom > 0.74f)
    }

    @Test
    fun reverseDragOnHeadingAdaptsToLargerHeight() {
        val headingLeft = wordBoxes("prête à", startX = 0.12f, top = 0.30f, bottom = 0.44f, charW = 0.03f)
        val headingRight = wordBoxes("prendre vie.", startX = 0.38f, top = 0.30f, bottom = 0.44f, charW = 0.03f)
        val caption = wordBoxes("macOS Windows", startX = 0.12f, top = 0.72f, bottom = 0.75f, charW = 0.015f)
        val lines = normalizeTextLinesForHighlighting(listOf(headingLeft, headingRight, caption))

        val headingIdx = findTextLineAt(0.32f, 0.37f, lines)!!
        val hlHeading = computeSmartTextHighlights(
            startX = 0.33f,
            startY = 0.37f,
            endX = 0.12f,
            endY = 0.37f,
            anchorLineIndex = headingIdx,
            lines = lines,
            colorArgb = 0xFFE53935.toInt(),
            strokeRatio = 0.005f,
            baseId = 1L,
        )
        assertEquals(1, hlHeading.size)
        val headingH = hlHeading[0].bottom - hlHeading[0].top
        val captionH = caption.bounds.height
        assertTrue(headingH > captionH * 4f, "Expected heading highlight height ($headingH) to match large heading")
        assertTrue(abs(hlHeading[0].left - 0.108f) < 0.01f)
    }

    @Test
    fun multiLineDragForwardAndBackwardProducesOneHighlightPerLine() {
        val l1 = wordBoxes("First line of text", startX = 0.10f, top = 0.20f, bottom = 0.24f, charW = 0.02f)
        val l2 = wordBoxes("Second line here", startX = 0.10f, top = 0.28f, bottom = 0.32f, charW = 0.02f)
        val l3 = wordBoxes("Third line end", startX = 0.10f, top = 0.36f, bottom = 0.40f, charW = 0.02f)
        val lines = normalizeTextLinesForHighlighting(listOf(l1, l2, l3))

        val forward = computeSmartTextHighlights(
            startX = 0.22f,
            startY = 0.22f,
            endX = 0.20f,
            endY = 0.38f,
            anchorLineIndex = 0,
            lines = lines,
            colorArgb = 0xFFFFD60A.toInt(),
            strokeRatio = 0.005f,
            baseId = 100L,
        )
        assertEquals(3, forward.size)
        assertTrue(forward[0].left > l1.bounds.left)
        assertEquals(l2.bounds.left, forward[1].left, 0.01f)
        assertTrue(forward[2].right < l3.bounds.right)

        val backward = computeSmartTextHighlights(
            startX = 0.20f,
            startY = 0.38f,
            endX = 0.22f,
            endY = 0.22f,
            anchorLineIndex = 2,
            lines = lines,
            colorArgb = 0xFFFFD60A.toInt(),
            strokeRatio = 0.005f,
            baseId = 200L,
        )
        assertEquals(3, backward.size)
        assertEquals(forward[0].left, backward[0].left, 1e-4f)
        assertEquals(forward[0].right, backward[0].right, 1e-4f)
        assertEquals(forward[2].left, backward[2].left, 1e-4f)
        assertEquals(forward[2].right, backward[2].right, 1e-4f)
    }

    @Test
    fun doubleClickWordHighlightSelectsExactWordAndEmptySpaceReturnsNull() {
        val line = wordBoxes("alpha beta gamma", startX = 0.10f, top = 0.50f, bottom = 0.54f, charW = 0.02f)
        val lines = normalizeTextLinesForHighlighting(listOf(line))

        // "alpha" is 0.10..0.20, space 0.20..0.22, "beta" is 0.22..0.30, space 0.30..0.32, "gamma" is 0.32..0.42
        val hl = computeWordHighlightAt(0.26f, 0.52f, lines, 0xFFFFD60A.toInt(), 0.005f, 42L)
        assertNotNull(hl)
        assertEquals(42L, hl.id)
        assertTrue(hl.left in 0.208f..0.222f, "Unexpected left: ${hl.left}")
        assertTrue(hl.right in 0.298f..0.312f, "Unexpected right: ${hl.right}")

        assertNull(findTextLineAt(0.85f, 0.10f, lines))
        assertNull(computeWordHighlightAt(0.85f, 0.10f, lines, 0xFFFFD60A.toInt(), 0.005f, 43L))
    }
}
