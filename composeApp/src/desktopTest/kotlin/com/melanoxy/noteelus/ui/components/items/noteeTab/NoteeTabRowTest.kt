package com.melanoxy.noteelus.ui.components.items.noteeTab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

// The row of tabs brings the selected tab into view. The owner's case of 14 November: a fourth note
// opened in a narrow editor, where three tabs fitted: the scroll was asked before the row knew it had
// grown, went nowhere, and the tab stayed out of sight past the row's end, its line showing under the
// buttons beside the row
class NoteeTabRowTest {
    private var titles by mutableStateOf(listOf("Liste de lecture", "Notes sur le Comte", "Note 3"))
    private var selected by mutableStateOf(0)
    // Three tabs of 130 dp fit; the fourth does not: until then the row had nothing to scroll
    private val rowWidth = 400

    private val scene = TestScene(600, 80) {
        Box(Modifier.width(rowWidth.dp)) {
            NoteeTabRow(selectedIndex = selected, accentColor = Color.Blue) {
                titles.forEach { title -> Box(Modifier.width(130.dp)) { Text(title) } }
            }
        }
    }

    @AfterTest
    fun close() = scene.close()

    private fun settle() = repeat(40) {
        scene.clockMillis += 50
        scene.renderFrame()
    }

    private fun assertInTheRow(title: String) {
        val bounds = assertNotNull(scene.texts.firstOrNull { it.first == title }?.second, "'$title' is not drawn")
        assertTrue(bounds.left >= 0f && bounds.left + 130f * scene.density <= rowWidth * scene.density + 1f, "'$title' at $bounds is not whole in the row of $rowWidth dp")
    }

    @Test
    fun aTabSelectedBeforeItHasAPlaceComesIntoView() {
        settle()
        assertInTheRow("Liste de lecture")
        // The new note is selected a moment before its tab is in the row, as it can be in the app
        selected = 3
        settle()
        titles = titles + "Note 4"
        settle()
        assertInTheRow("Note 4")
        // And back to the first
        selected = 0
        settle()
        assertInTheRow("Liste de lecture")
    }

    private fun redAt(
        rowWidthDp: Int = 200,
        tabCount: Int,
        tabWidthDp: Int,
        selectedIndex: Int,
        trailing: (@Composable () -> Unit)? = null,
        x: Int,
        y: Int = 14,
    ): Int {
        TestScene(rowWidthDp, 40) {
            Box(Modifier.width(rowWidthDp.dp).height(30.dp).background(Color.White)) {
                NoteeTabRow(
                    selectedIndex = selectedIndex,
                    accentColor = Color.Black,
                    trailing = trailing,
                ) {
                    repeat(tabCount) {
                        Box(Modifier.width(tabWidthDp.dp).height(28.dp).background(Color.Black))
                    }
                }
            }
        }.use { scene ->
            repeat(40) {
                scene.clockMillis += 50
                scene.renderFrame()
            }
            val image = ImageIO.read(ByteArrayInputStream(scene.png()))
            return (image.getRGB(x, y) shr 16) and 0xFF
        }
    }

    @Test
    fun overflowingTabsFadeAtRightCutEdgeAndNotLeft() {
        val left = redAt(rowWidthDp = 200, tabCount = 4, tabWidthDp = 100, selectedIndex = 0, x = 2)
        val middle = redAt(rowWidthDp = 200, tabCount = 4, tabWidthDp = 100, selectedIndex = 0, x = 100)
        val midFade = redAt(rowWidthDp = 200, tabCount = 4, tabWidthDp = 100, selectedIndex = 0, x = 200 - 18)
        val right = redAt(rowWidthDp = 200, tabCount = 4, tabWidthDp = 100, selectedIndex = 0, x = 200 - 2)
        assertTrue(left < 10, "left edge should be crisp at scroll 0, red=$left")
        assertTrue(middle < 10, "middle should be unfaded, red=$middle")
        assertTrue(midFade in 20..235, "mid-fade should be partially faded, red=$midFade")
        assertTrue(right > 240, "right cut edge should fade cleanly to white, red=$right")
    }

    @Test
    fun scrolledTabsFadeAtCutEdgesOnly() {
        // Middle tab selected: overflows on both left and right
        val midLeft = redAt(rowWidthDp = 200, tabCount = 5, tabWidthDp = 100, selectedIndex = 2, x = 2)
        val midCenter = redAt(rowWidthDp = 200, tabCount = 5, tabWidthDp = 100, selectedIndex = 2, x = 100)
        val midRight = redAt(rowWidthDp = 200, tabCount = 5, tabWidthDp = 100, selectedIndex = 2, x = 200 - 2)
        assertTrue(midLeft > 240, "left cut edge should fade to white when scrolled to middle, red=$midLeft")
        assertTrue(midCenter < 10, "middle should stay unfaded when scrolled to middle, red=$midCenter")
        assertTrue(midRight > 240, "right cut edge should fade to white when scrolled to middle, red=$midRight")

        // Last tab selected: overflows on left only
        val lastLeft = redAt(rowWidthDp = 200, tabCount = 5, tabWidthDp = 100, selectedIndex = 4, x = 2)
        val lastRight = redAt(rowWidthDp = 200, tabCount = 5, tabWidthDp = 100, selectedIndex = 4, x = 200 - 2)
        assertTrue(lastLeft > 240, "left cut edge should fade to white when scrolled to last tab, red=$lastLeft")
        assertTrue(lastRight < 10, "right edge should stay crisp at last tab, red=$lastRight")
    }

    @Test
    fun tabsThatFitAreNotFadedEvenWithTrailingSlot() {
        // Tabs total 190dp inside a 200dp row; an empty 32dp trailing slot overflows to 222dp
        val lastTabEdge = redAt(
            rowWidthDp = 200,
            tabCount = 2,
            tabWidthDp = 95,
            selectedIndex = 0,
            trailing = { Box(Modifier.width(32.dp).height(24.dp)) },
            x = 188,
        )
        assertTrue(lastTabEdge < 10, "fitting tabs must not fade just because trailing slot overflows, red=$lastTabEdge")
    }
}
