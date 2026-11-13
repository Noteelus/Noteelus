package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.geometry.Rect
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

// A title of level 6 has the body's size: it stands apart from the paragraph under it by its muted
// colour, where a level 5 title has the text's own
class TitleLevelSixTest {

    private val app = EditorTestApp()
    private val scene = TestScene {
        NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
    }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
    }

    // The darkest pixel of a text, as a grey level: its ink
    private fun inkOf(bounds: Rect): Int {
        val image = ImageIO.read(ByteArrayInputStream(scene.png()))
        var darkest = 255
        for (x in bounds.left.toInt() until bounds.right.toInt()) for (y in bounds.top.toInt() until bounds.bottom.toInt()) {
            val c = java.awt.Color(image.getRGB(x, y))
            darkest = minOf(darkest, (c.red + c.green + c.blue) / 3)
        }
        return darkest
    }

    @Test
    fun aLevelSixTitleIsMutedAndALevelFiveIsNot() = runBlocking {
        val note = "##### Cinq\n\n###### Six\n\nLe corps du texte"
        val (folder, notes) = app.folder("F", "N" to note)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(note)
        app.waitUntil("the pane is drawn") { scene.renderFrame(); scene.texts.any { it.first == "Le corps du texte" } }
        fun boundsOf(text: String) = scene.texts.first { it.first == text }.second
        val body = inkOf(boundsOf("Le corps du texte"))
        val five = inkOf(boundsOf("Cinq"))
        val six = inkOf(boundsOf("Six"))
        assertTrue(five <= body + 10, "level 5 has the text's ink: $five, the body $body")
        assertTrue(six > body + 40, "level 6 is muted: $six, the body $body")
    }
}
