package com.melanoxy.noteelus.ui.components.items.toolbar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// A toolbar that scrolls sideways shows that it does, and at rest never ends on half an icon (the
// Pixel pass, 14 November: the explorer's tool row cut « Descendre » at 411 dp, the editor's toolbar
// its last icon)
class ToolbarRestTest {

    private val icon = 33.6.dp
    private val deviceLocale = Locale.getDefault()

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun asItWas() = Locale.setDefault(deviceLocale)

    // ---- THE GAP AT REST ----

    // An icon of 34 pixels and a dot of 13, as a phone's 33.6 dp and its 0.4 give at a density of 1
    private fun gap(spacers: List<Boolean>, room: Int) = toolbarRestGapPx(spacers, room, iconPx = 34, dotPx = 13)

    private fun widthOf(spacers: List<Boolean>) = spacers.sumOf { if (it) 13 else 34 }

    @Test
    fun itemsThatAllFitAreSpreadAsTheyWere() {
        assertNull(gap(List(5) { false }, 400))
        assertNull(gap(List(5) { false }, 170))
    }

    // The items that fit whole share the room left over to the pixel: the last of them ends at the edge
    @Test
    fun theLeftOverRoomIsSharedBetweenTheItemsThatFitWhole() {
        // Icons, a dot, icons, as the explorer's row: 331 pixels
        val items = List(6) { false } + true + List(4) { false } + true + List(3) { false }
        val room = 331
        val gap = checkNotNull(gap(items, room))
        // Ten items fit whole (the tenth ends at 319): their nine gaps share the 12 left, 3 of them a pixel wider
        val shown = items.take(10)
        assertEquals(319, widthOf(shown))
        assertEquals(ToolbarRestGap(gapPx = 1, extraPx = 3), gap)
        assertEquals(room, widthOf(shown) + gap.gapPx * (shown.size - 1) + gap.extraPx, "the visible part does not end on the tenth item")
    }

    @Test
    fun theVisiblePartNeverEndsOnADot() {
        // Five icons end at 170, the dot would end at 183: with room for it, the part stops on the icon
        val items = List(5) { false } + true + List(5) { false }
        val gap = checkNotNull(gap(items, 190))
        val shown = items.take(5)
        assertEquals(ToolbarRestGap(gapPx = 5, extraPx = 0), gap)
        assertEquals(190, widthOf(shown) + gap.gapPx * (shown.size - 1) + gap.extraPx)
    }

    @Test
    fun aRoomThatHoldsOneItemAtMostLeavesNoGap() {
        assertEquals(ToolbarRestGap(0, 0), gap(List(5) { false }, 50))
        assertEquals(ToolbarRestGap(0, 0), gap(List(5) { false }, 10))
    }

    // ---- ON THE SCREEN ----

    private fun TestScene.iconsDescribed(): List<androidx.compose.ui.geometry.Rect> {
        val found = mutableListOf<androidx.compose.ui.geometry.Rect>()
        allBoundsOf { node ->
            if (node.config.getOrNull(SemanticsProperties.ContentDescription) != null && node.boundsInRoot.width > 0f) found += node.boundsInRoot
            false
        }
        return found
    }

    private fun toolbarAt(width: Int, items: List<ToolbarItem>): TestScene = TestScene(width, 120) {
        NoteeTheme {
            Box(Modifier.fillMaxSize().background(Color.White)) {
                ResponsiveToolbar(
                    modifier = Modifier.width(width.dp),
                    responsiveToolbarStyle = DefaultResponsiveToolbarStyle().copy(
                        iconSize = icon,
                        iconTint = Color.Black,
                        backgroundToolbarColor = Color.White,
                    ),
                    contentAlignment = Alignment.CenterEnd,
                    items = items,
                    isFocusable = false,
                    isTouch = true,
                )
            }
        }
    }

    // At 360, 411 and 430 dp: every icon on the row is whole or beyond its edge, none is cut. Before,
    // the last one that fit began and was cut
    @Test
    fun noIconOfAScrollingToolbarIsCutAtRest() = runBlocking<Unit> {
        val app = EditorTestApp()
        try {
            val explorer = app.sharedComponentViewModel.actionBarUiState.explorerToolItem
            val editor = app.editorViewModel.editorUiState.toolbarItemList.value
            for ((name, items) in listOf("explorer" to explorer, "editor" to editor)) for (width in listOf(286, 331, 347, 360, 411, 430)) {
                toolbarAt(width, items).use { scene ->
                    app.settle()
                    val icons = scene.iconsDescribed()
                    assertTrue(icons.isNotEmpty(), "no icon on the $name's row at $width dp")
                    // The drawing of an icon is as wide as the widest shown: a cut one is narrower
                    val whole = icons.maxOf { it.width }
                    icons.forEach { bounds ->
                        assertTrue(
                            abs(bounds.width - whole) < 0.5f,
                            "an icon of the $name's row is cut at $width dp: $bounds (a whole one is $whole wide); all: $icons",
                        )
                    }
                    // And the row does scroll: some icons are not shown at all
                    assertTrue(icons.size < items.count { !it.isSpacer }, "the $name's row fits at $width dp, which this test is not about")
                }
            }
        } finally {
            app.close()
        }
    }

    // The row is faded where it is cut: the last pixels of its right edge are the background's, not an
    // icon's strokes
    @Test
    fun aScrollingToolbarFadesWhereItIsCut() = runBlocking<Unit> {
        val app = EditorTestApp()
        try {
            val explorer = app.sharedComponentViewModel.actionBarUiState.explorerToolItem
            toolbarAt(331, explorer).use { scene ->
                app.settle()
                scene.renderFrame()
                val bounds = scene.iconsDescribed()
                val image = ImageIO.read(ByteArrayInputStream(scene.png()))
                val top = bounds.minOf { it.top }.toInt()
                val bottom = bounds.maxOf { it.bottom }.toInt()
                val edge = 330
                var darkest = 255
                for (y in top until bottom) {
                    val rgb = image.getRGB(edge, y)
                    darkest = minOf(darkest, ((rgb shr 16) and 0xFF), ((rgb shr 8) and 0xFF), (rgb and 0xFF))
                }
                assertTrue(darkest >= 225, "the right edge of the row is not faded: a pixel of $darkest on 255")
            }
        } finally {
            app.close()
        }
    }
}
