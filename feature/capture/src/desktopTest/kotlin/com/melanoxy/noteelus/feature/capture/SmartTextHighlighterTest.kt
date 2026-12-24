package com.melanoxy.noteelus.feature.capture

import com.melanoxy.noteelus.core.platform.ImageTextBox
import com.melanoxy.noteelus.core.platform.ImageTextLine
import com.melanoxy.noteelus.feature.capture.data.AnnotationStrokeSize
import com.melanoxy.noteelus.feature.capture.ui.computeHighlightBrushPreview
import com.melanoxy.noteelus.feature.capture.ui.computeHighlighterBandStroke
import com.melanoxy.noteelus.feature.capture.ui.computeWordHighlightAt
import com.melanoxy.noteelus.feature.capture.ui.defaultHighlightHeightNorm
import com.melanoxy.noteelus.feature.capture.ui.findTextLineAt
import com.melanoxy.noteelus.feature.capture.ui.normalizeTextLinesForHighlighting
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
        assertEquals(setOf(0, 1, 2), merged[0].segments.map { it.wordIndex }.toSet())
        assertEquals(0.78f, merged[1].bounds.left, 1e-4f)
    }

    @Test
    fun brushPreviewAdaptsToTextHeightUsesStrokeSizeOffTextAndHidesInFreeBoxMode() {
        val heading = wordBoxes("prête à", startX = 0.12f, top = 0.30f, bottom = 0.44f, charW = 0.03f)
        val caption = wordBoxes("macOS Windows", startX = 0.12f, top = 0.72f, bottom = 0.75f, charW = 0.015f)
        val lines = normalizeTextLinesForHighlighting(listOf(heading, caption))

        val onHeading = computeHighlightBrushPreview(0.20f, 0.37f, lines, AnnotationStrokeSize.MEDIUM)
        assertNotNull(onHeading)
        assertTrue(onHeading.snappedToText)

        val onCaption = computeHighlightBrushPreview(0.20f, 0.735f, lines, AnnotationStrokeSize.MEDIUM)
        assertNotNull(onCaption)
        assertTrue(onCaption.snappedToText)
        assertTrue(onHeading.height > onCaption.height * 3f)

        val offTextThin = computeHighlightBrushPreview(0.85f, 0.12f, lines, AnnotationStrokeSize.THIN)
        val offTextThick = computeHighlightBrushPreview(0.85f, 0.12f, lines, AnnotationStrokeSize.THICK)
        assertNotNull(offTextThin)
        assertNotNull(offTextThick)
        assertFalse(offTextThin.snappedToText)
        assertEquals(defaultHighlightHeightNorm(AnnotationStrokeSize.THIN), offTextThin.height, 1e-4f)
        assertEquals(defaultHighlightHeightNorm(AnnotationStrokeSize.THICK), offTextThick.height, 1e-4f)
        assertTrue(offTextThick.height > offTextThin.height)

        assertNull(computeHighlightBrushPreview(0.20f, 0.37f, lines, AnnotationStrokeSize.MEDIUM, freeBoxMode = true))
    }

    @Test
    fun textLockedSwipeStaysSmoothAndLockedToLineHeightEvenWithVerticalDrift() {
        val heading = wordBoxes("prête à", startX = 0.12f, top = 0.30f, bottom = 0.44f, charW = 0.03f)
        val lines = normalizeTextLinesForHighlighting(listOf(heading))
        val preview = computeHighlightBrushPreview(0.32f, 0.37f, lines, AnnotationStrokeSize.MEDIUM)!!

        val ltr = computeHighlighterBandStroke(
            startX = 0.15f,
            startY = 0.37f,
            endX = 0.40f,
            endY = 0.58f, // vertical drift onto another line must NOT jump or grow box
            anchorTop = preview.top,
            anchorBottom = preview.bottom,
            snappedToText = true,
            baseW = 1000f,
            baseH = 600f,
            colorArgb = 0xFFE53935.toInt(),
            strokeRatio = 0.005f,
            id = 1L,
        )
        assertEquals(preview.top, ltr.top, 1e-4f)
        assertEquals(preview.bottom, ltr.bottom, 1e-4f)
        assertTrue(ltr.left < 0.15f && ltr.right > 0.40f)

        val rtl = computeHighlighterBandStroke(
            startX = 0.40f,
            startY = 0.37f,
            endX = 0.15f,
            endY = 0.20f,
            anchorTop = preview.top,
            anchorBottom = preview.bottom,
            snappedToText = true,
            baseW = 1000f,
            baseH = 600f,
            colorArgb = 0xFFE53935.toInt(),
            strokeRatio = 0.005f,
            id = 2L,
        )
        assertEquals(ltr.left, rtl.left, 1e-4f)
        assertEquals(ltr.right, rtl.right, 1e-4f)
        assertEquals(ltr.top, rtl.top, 1e-4f)
        assertEquals(ltr.bottom, rtl.bottom, 1e-4f)
    }

    @Test
    fun nonTextSwipeStaysBandHorizontallyAndExpandsToFreeBoxVertically() {
        val preview = computeHighlightBrushPreview(0.20f, 0.50f, emptyList(), AnnotationStrokeSize.MEDIUM)!!

        val horiz = computeHighlighterBandStroke(
            startX = 0.20f,
            startY = 0.50f,
            endX = 0.55f,
            endY = 0.51f,
            anchorTop = preview.top,
            anchorBottom = preview.bottom,
            snappedToText = false,
            baseW = 1000f,
            baseH = 600f,
            colorArgb = 0xFFFFD60A.toInt(),
            strokeRatio = 0.005f,
            id = 10L,
        )
        assertEquals(preview.top, horiz.top, 1e-4f)
        assertEquals(preview.bottom, horiz.bottom, 1e-4f)

        val verticalBox = computeHighlighterBandStroke(
            startX = 0.20f,
            startY = 0.30f,
            endX = 0.60f,
            endY = 0.70f,
            anchorTop = preview.top,
            anchorBottom = preview.bottom,
            snappedToText = false,
            baseW = 1000f,
            baseH = 600f,
            colorArgb = 0xFFFFD60A.toInt(),
            strokeRatio = 0.005f,
            id = 11L,
        )
        assertEquals(0.20f, verticalBox.left, 1e-4f)
        assertEquals(0.30f, verticalBox.top, 1e-4f)
        assertEquals(0.60f, verticalBox.right, 1e-4f)
        assertEquals(0.70f, verticalBox.bottom, 1e-4f)
    }

    @Test
    fun doubleClickWordHighlightSelectsExactWordAndEmptySpaceReturnsNull() {
        val line = wordBoxes("alpha beta gamma", startX = 0.10f, top = 0.50f, bottom = 0.54f, charW = 0.02f)
        val lines = normalizeTextLinesForHighlighting(listOf(line))

        val hl = computeWordHighlightAt(0.26f, 0.52f, lines, 0xFFFFD60A.toInt(), 0.005f, 42L)
        assertNotNull(hl)
        assertEquals(42L, hl.id)
        assertTrue(hl.left in 0.208f..0.222f, "Unexpected left: ${hl.left}")
        assertTrue(hl.right in 0.298f..0.312f, "Unexpected right: ${hl.right}")

        assertNull(findTextLineAt(0.85f, 0.10f, lines))
        assertNull(computeWordHighlightAt(0.85f, 0.10f, lines, 0xFFFFD60A.toInt(), 0.005f, 43L))
    }
}
