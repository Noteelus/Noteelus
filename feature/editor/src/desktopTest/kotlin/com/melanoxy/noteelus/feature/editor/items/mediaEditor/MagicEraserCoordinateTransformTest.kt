package com.melanoxy.noteelus.feature.editor.items.mediaEditor

import androidx.compose.ui.geometry.Offset
import com.melanoxy.noteelus.core.platform.ImageEditSpec
import com.melanoxy.noteelus.data.localai.InpaintStrokePoint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertTrue

class MagicEraserCoordinateTransformTest {

    private val eps = 1e-5f

    private fun assertNear(expected: Float, actual: Float, context: String) {
        assertTrue(
            abs(expected - actual) <= eps,
            "$context: expected $expected, got $actual",
        )
    }

    /**
     * Independent ground-truth forward transform matching Compose's rendering in ImageEditorContent:
     * inner Image rotates clockwise by `rotationZ` around (0.5, 0.5), then outer Box flips X/Y.
     */
    private fun referenceSourceToDisplay(sx: Float, sy: Float, spec: ImageEditSpec): Offset {
        val rad = spec.normalizedRotation * PI / 180.0
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        val cx = sx - 0.5f
        val cy = sy - 0.5f
        // Clockwise rotation in screen coords (+X right, +Y down)
        var dx = cx * c - cy * s + 0.5f
        var dy = cx * s + cy * c + 0.5f
        if (spec.flipHorizontal) dx = 1f - dx
        if (spec.flipVertical) dy = 1f - dy
        return Offset(dx, dy)
    }

    @Test
    fun roundTripAndReferenceMatchAcrossAll16RotationFlipCombinations() {
        val rotations = listOf(0, 90, 180, 270)
        val flips = listOf(false to false, true to false, false to true, true to true)
        val testPoints = listOf(
            0f to 0f,
            1f to 0f,
            0f to 1f,
            1f to 1f,
            0.5f to 0.5f,
            0.2f to 0.7f,
            0.83f to 0.14f,
        )

        var combinationsTested = 0
        for (rot in rotations) {
            for ((fh, fv) in flips) {
                combinationsTested++
                val spec = ImageEditSpec(
                    rotationDegrees = rot,
                    flipHorizontal = fh,
                    flipVertical = fv,
                )
                for ((x, y) in testPoints) {
                    val ctx = "rot=$rot flipH=$fh flipV=$fv pt=($x,$y)"

                    // 1. sourceToDisplayNorm matches independent rotationZ + scaleX/scaleY matrix
                    val srcPt = InpaintStrokePoint(x, y)
                    val actualDisp = sourceToDisplayNorm(srcPt, spec)
                    val expectedDisp = referenceSourceToDisplay(x, y, spec)
                    assertNear(expectedDisp.x, actualDisp.x, "sourceToDisplay.x $ctx")
                    assertNear(expectedDisp.y, actualDisp.y, "sourceToDisplay.y $ctx")

                    // 2. source -> display -> source round-trip
                    val backToSrc = displayToSourceNorm(actualDisp.x, actualDisp.y, spec)
                    assertNear(x, backToSrc.xNorm, "src->disp->src.x $ctx")
                    assertNear(y, backToSrc.yNorm, "src->disp->src.y $ctx")

                    // 3. display -> source -> display round-trip
                    val toSrc = displayToSourceNorm(x, y, spec)
                    val backToDisp = sourceToDisplayNorm(toSrc, spec)
                    assertNear(x, backToDisp.x, "disp->src->disp.x $ctx")
                    assertNear(y, backToDisp.y, "disp->src->disp.y $ctx")
                }
            }
        }
        assertTrue(combinationsTested == 16, "Expected 16 transforms, tested $combinationsTested")
    }

    @Test
    fun spotCheckExactCornersForKeyTransforms() {
        // 90 deg CW, no flip: source top-left (0,0) appears at display top-right (1,0)
        val rot90 = ImageEditSpec(rotationDegrees = 90)
        val d90 = sourceToDisplayNorm(InpaintStrokePoint(0f, 0f), rot90)
        assertNear(1f, d90.x, "rot90 TL->TR x")
        assertNear(0f, d90.y, "rot90 TL->TR y")
        val s90 = displayToSourceNorm(1f, 0f, rot90)
        assertNear(0f, s90.xNorm, "rot90 inv TR->TL x")
        assertNear(0f, s90.yNorm, "rot90 inv TR->TL y")

        // 270 deg CW, no flip: source top-left (0,0) appears at display bottom-left (0,1)
        val rot270 = ImageEditSpec(rotationDegrees = 270)
        val d270 = sourceToDisplayNorm(InpaintStrokePoint(0f, 0f), rot270)
        assertNear(0f, d270.x, "rot270 TL->BL x")
        assertNear(1f, d270.y, "rot270 TL->BL y")

        // 90 deg CW + flipHorizontal: source top-left (0,0) -> rot90 (1,0) -> flipH (0,0)
        val rot90FlipH = ImageEditSpec(rotationDegrees = 90, flipHorizontal = true)
        val d90fh = sourceToDisplayNorm(InpaintStrokePoint(0f, 0f), rot90FlipH)
        assertNear(0f, d90fh.x, "rot90+flipH TL->TL x")
        assertNear(0f, d90fh.y, "rot90+flipH TL->TL y")

        // Non-canonical negative/overflow rotations normalize identically to 270 / 90
        val neg90 = ImageEditSpec(rotationDegrees = -90, flipVertical = true)
        val pos270 = ImageEditSpec(rotationDegrees = 270, flipVertical = true)
        assertNear(
            displayToSourceNorm(0.25f, 0.8f, pos270).xNorm,
            displayToSourceNorm(0.25f, 0.8f, neg90).xNorm,
            "neg90 == pos270 x",
        )
        assertNear(
            displayToSourceNorm(0.25f, 0.8f, pos270).yNorm,
            displayToSourceNorm(0.25f, 0.8f, neg90).yNorm,
            "neg90 == pos270 y",
        )
    }

    @Test
    fun clampsOutOfBoundsCoordinatesToUnitSquare() {
        val spec = ImageEditSpec(rotationDegrees = 90, flipHorizontal = true, flipVertical = true)
        val clampedSrc = displayToSourceNorm(-0.25f, 1.4f, spec)
        assertTrue(clampedSrc.xNorm in 0f..1f && clampedSrc.yNorm in 0f..1f)
        val clampedDisp = sourceToDisplayNorm(InpaintStrokePoint(-0.5f, 1.5f), spec)
        assertTrue(clampedDisp.x in 0f..1f && clampedDisp.y in 0f..1f)
    }
}
