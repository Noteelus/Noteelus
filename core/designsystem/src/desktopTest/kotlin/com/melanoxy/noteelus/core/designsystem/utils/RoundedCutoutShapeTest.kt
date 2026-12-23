package com.melanoxy.noteelus.core.designsystem.utils

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.asSkiaPath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// The phone bar's outline: the pill, the notch for the orange button and the thin foot under it. The
// foot's end must be a clean half-round cap at every bar width and density: the curves of the old end
// crossed (the strip is a sixth of the bar's height, shorter than two corner radii) and left a sliver
class RoundedCutoutShapeTest {

    // The bar's box is the screen's width less 4 dp each side, and 42 dp tall (the bar's 50 dp less 4 dp each side)
    private data class Case(val widthDp: Float, val density: Float) {
        val width = widthDp * density
        val height = 42f * density
    }

    private val cases = listOf(
        Case(352f, 2f),      // 360 dp phone, the emulator
        Case(422f, 2f),      // 430 dp phone
        Case(403f, 2.625f),  // the owner's Pixel 6a: 411 dp at 2.625 px to the dp
        Case(800f, 2f),      // a tablet
        Case(352f, 1f),      // a low density, where the strip is 7 px
    )

    private fun pathOf(c: Case) = RoundedCutoutShape().createOutline(
        Size(c.width, c.height), LayoutDirection.Ltr, Density(c.density)
    ).let { (it as Outline.Generic).path }

    @Test
    fun theOutlineStaysInsideItsBox() {
        for (c in cases) {
            val b = pathOf(c).getBounds()
            // Skia's bounds include the control points: a curve that goes under the bottom (the old
            // end's, 2 px below it at 2 px to the dp) shows here
            assertEquals(0f, b.left, 0.01f, "left at $c")
            assertEquals(0f, b.top, 0.01f, "top at $c")
            assertEquals(c.width, b.right, 0.01f, "right at $c")
            assertEquals(c.height, b.bottom, 0.01f, "bottom at $c")
        }
    }

    @Test
    fun theFootEndsInAHalfRoundCap() {
        for (c in cases) {
            val skia = pathOf(c).asSkiaPath()
            val noteTop = c.height / 1.2f
            val strip = c.height - noteTop
            val r = strip / 2f
            val cx = c.width - r
            val cy = noteTop + r

            // The pill, the strip and the cap's inside are filled; the notch is not
            assertTrue(skia.contains(c.width * 0.35f, c.height / 2f), "pill at $c")
            assertTrue(skia.contains(c.width * 0.85f, cy), "strip at $c")
            assertFalse(skia.contains(c.width * 0.85f, noteTop / 2f), "notch at $c")
            assertTrue(skia.contains(c.width - 0.5f, cy), "the cap's tip at $c")
            assertTrue(skia.contains(cx, cy), "the cap's centre at $c")

            // The cap's two corners are cut away: a quarter of a circle is missing from the box
            assertFalse(skia.contains(c.width - 0.2f * r, noteTop + 0.2f * r), "cap's top corner at $c")
            assertFalse(skia.contains(c.width - 0.2f * r, c.height - 0.2f * r), "cap's bottom corner at $c")

            // Row by row, the strip is one filled run that stops on the circle: no hole, no sliver,
            // nothing left of the cap that the curve crossed
            val runStart = c.width * 0.7f + 2f * 16f
            var y = noteTop + 0.5f
            while (y < c.height) {
                val dy = y - cy
                val edge = cx + sqrt((r * r - dy * dy).coerceAtLeast(0f))
                assertTrue(skia.contains(edge - 0.4f, y), "inside the circle at $c, row $y")
                assertFalse(skia.contains(edge + 0.4f, y), "outside the circle at $c, row $y")
                var x = runStart
                while (x < edge - 0.4f) {
                    assertTrue(skia.contains(x, y), "hole in the strip at $c, ($x, $y)")
                    x += 1f
                }
                y += 1f
            }
        }
    }

    @Test
    fun theInnerCornerWhereTheNotchTurnsIntoTheStripIsRounded() {
        for (c in cases) {
            val skia = pathOf(c).asSkiaPath()
            val x = c.width * 0.7f
            val y = c.height / 1.2f
            // The empty notch's corner is filled in near the vertex and open further out
            assertTrue(skia.contains(x + 3f, y - 3f), "near the vertex at $c")
            assertFalse(skia.contains(x + 8f, y - 8f), "away from the vertex at $c")
            // The strip's top edge starts straight after the corner
            assertTrue(skia.contains(x + 17f, y + 1f), "the strip under the corner at $c")
            assertFalse(skia.contains(x + 17f, y - 1f), "the notch above the strip at $c")
        }
    }
}
