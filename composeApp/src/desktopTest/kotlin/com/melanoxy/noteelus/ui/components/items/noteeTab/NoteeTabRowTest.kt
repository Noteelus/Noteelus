package com.melanoxy.noteelus.ui.components.items.noteeTab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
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
}
