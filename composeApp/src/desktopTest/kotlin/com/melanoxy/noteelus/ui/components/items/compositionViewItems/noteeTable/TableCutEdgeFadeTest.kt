package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.screens.composition.CompositionScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

// A table wider than its pane fades where it is cut, on the side where more is hidden; one that fits
// is drawn as it is
class TableCutEdgeFadeTest {

    private fun redAt(contentWidth: Int, x: Int): Int {
        TestScene(200, 40) {
            val scroll = rememberScrollState()
            Box(Modifier.size(200.dp, 40.dp).background(Color.White)) {
                Box(Modifier.fadedAtTheCutEdges(scroll).horizontalScroll(scroll)) {
                    Box(Modifier.size(contentWidth.dp, 40.dp).background(Color.Black))
                }
            }
        }.use { scene ->
            scene.renderFrame()
            Thread.sleep(200)
            scene.renderFrame()
            val image = ImageIO.read(ByteArrayInputStream(scene.png()))
            return (image.getRGB(x, 20) shr 16) and 0xFF
        }
    }

    @Test
    fun aWideTableFadesAtItsRightEdgeAndNotInItsMiddle() {
        assertTrue(redAt(600, 100) < 10, "the middle is faded")
        assertTrue(redAt(600, 198) > 150, "the cut edge does not fade")
        // Nothing is hidden on the left before a scroll: that edge is drawn as it is
        assertTrue(redAt(600, 1) < 10, "the left edge fades with nothing hidden there")
    }

    @Test
    fun aTableThatFitsIsNotFaded() {
        assertTrue(redAt(150, 148) < 10, "a table that fits is faded")
    }

    // The pane's own table, at a phone's width: its tinted cells fade into the page at the cut edge
    @Test
    fun theWideTableOfAPaneFadesAtItsCutEdge() = runBlocking {
        val cells = (1..8).joinToString(" | ", "| ", " |") { "Colonne $it {bg=red}" }
        val note = "$cells\n${(1..8).joinToString("|", "|", "|") { "---" }}\n${(1..8).joinToString(" | ", "| ", " |") { "valeur $it {bg=red}" }}"
        val app = EditorTestApp()
        val scene = TestScene(400, 600) { NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) } }
        try {
            val (folder, notes) = app.folder("Folder", "Note" to note)
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText(note)
            app.waitUntil("the table is drawn") { scene.texts.any { it.first == "valeur 1" } }
            val viewport = scene.allBoundsOf { node ->
                node.config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange) != null &&
                    node.config.getOrNull(SemanticsActions.ScrollBy) != null
            }.single()
            val y = scene.texts.first { it.first == "valeur 1" }.second.bottom.toInt() + 2
            val page = scene.colorAt(viewport.right.toInt() + 4, y)
            fun Color.isPage() = abs(red - page.red) < 0.02f && abs(green - page.green) < 0.02f && abs(blue - page.blue) < 0.02f
            assertTrue(!scene.colorAt(viewport.center.x.toInt(), y).isPage(), "the cells are not tinted")
            assertTrue(scene.colorAt(viewport.right.toInt() - 1, y).isPage(), "the cut edge does not fade")
        } finally {
            scene.close()
            app.close()
        }
    }
}
