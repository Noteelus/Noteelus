package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Density
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.DefaultTextSize
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.math.roundToInt
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// Reproduces and guards "Cmd+Z after typing on an empty line of the pane drops the caret" across
// single and grouped empty lines, after tables and pictures, inside sections, repeated typing, and
// Redo (Cmd+Shift+Z).
class PaneUndoCaretTest {

    private val app = EditorTestApp()
    private val folder = Files.createTempDirectory("pane-undo-caret").toFile()

    init {
        app.fileStorageManager.folder = folder.path
        val image = BufferedImage(400, 200, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        graphics.color = java.awt.Color(90, 90, 200)
        graphics.fillRect(0, 0, 400, 200)
        graphics.dispose()
        val file = File(folder, "q.png")
        ImageIO.write(image, "png", file)
        app.fileStorageManager.files["${folder.path}/q.png"] = file.readBytes()
    }

    private val platformUriHandler = object : UriHandler {
        override fun openUri(uri: String) {}
    }

    private val scene = TestScene {
        CompositionLocalProvider(LocalUriHandler provides platformUriHandler) {
            NoteeTheme {
                CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
            }
        }
    }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
        folder.deleteRecursively()
    }

    private val line = with(Density(1f)) { (DefaultTextSize * 1.2).toPx().roundToInt() }
    private val gap = with(Density(1f)) { MediumPadding.toPx() }
    private val field get() = scene.focusedFieldText
    private var notes = 0

    private suspend fun openNote(text: String) {
        val (explorerFolder, notesList) = app.folder("Folder ${notes++}", "Note" to text)
        app.ui { app.clickNote(explorerFolder, notesList[0]) }
        app.waitForEditorText(text)
        settled()
    }

    private suspend fun drawn(text: String) =
        app.waitUntil("'$text' is drawn") { scene.renderFrame(); scene.texts.any { it.first == text } }

    private fun boundsOf(text: String): Rect {
        scene.renderFrame()
        return scene.texts.first { it.first == text }.second
    }

    private suspend fun settled() = repeat(3) { scene.renderFrame(); app.settle() }

    private fun undoKey() = scene.pressKey(Key.Z, withCommandKey = true)

    private fun redoKey() = scene.pressKey(Key.Z, withCommandKey = true, withShift = true)

    private suspend fun assertCaretOnEmptyLine() {
        app.waitUntil("the empty line keeps focus, got '$field'") {
            scene.renderFrame()
            field == "" && scene.focusedFieldSelection == TextRange(0)
        }
        settled()
        assertEquals("", field)
        assertEquals(TextRange(0), scene.focusedFieldSelection)
    }

    // One empty line between two paragraphs: Cmd+Z leaves the caret on it, Cmd+Shift+Z restores it.
    @Test
    fun undoAndRedoOnAnEmptyLineKeepTheCaret() = runBlocking {
        val note = "Haut\n\n\nBas"
        openNote(note)
        drawn("Haut")
        drawn("Bas")
        settled()
        scene.clickAt(200f, boundsOf("Haut").bottom + gap + (line - gap) / 2f)
        assertCaretOnEmptyLine()

        scene.typeText("x")
        app.waitForEditorText("Haut\n\nx\n\nBas")
        settled()

        undoKey()
        app.waitForEditorText(note)
        assertCaretOnEmptyLine()

        scene.typeText("y")
        app.waitForEditorText("Haut\n\ny\n\nBas")
        settled()

        undoKey()
        app.waitForEditorText(note)
        assertCaretOnEmptyLine()

        redoKey()
        app.waitForEditorText("Haut\n\ny\n\nBas")
        app.waitUntil("redo focuses the restored paragraph, got '$field' ${scene.focusedFieldSelection}") {
            scene.renderFrame()
            field == "y"
        }
        settled()
        undoKey()
        app.waitForEditorText(note)
        assertCaretOnEmptyLine()
    }

    // Empty line reached with the Down arrow (without clicking it directly): Cmd+Z keeps the caret.
    @Test
    fun undoOnAnEmptyLineReachedByArrowKeepsTheCaret() = runBlocking {
        val note = "Haut\n\n\nBas"
        openNote(note)
        drawn("Haut")
        settled()
        val bounds = boundsOf("Haut")
        scene.clickAt(bounds.right - 1f, bounds.center.y)
        app.waitUntil("« Haut » has focus") { scene.renderFrame(); field == "Haut" && scene.focusedFieldSelection == TextRange(4) }
        settled()
        scene.pressKey(Key.DirectionDown)
        assertCaretOnEmptyLine()

        scene.typeText("x")
        app.waitForEditorText("Haut\n\nx\n\nBas")
        settled()
        undoKey()
        app.waitForEditorText(note)
        assertCaretOnEmptyLine()

        scene.typeText("y")
        app.waitForEditorText("Haut\n\ny\n\nBas")
    }

    // Empty line at the end of the note: typing and Cmd+Z keep the caret on it.
    @Test
    fun undoOnAnEmptyLineAtTheEndKeepsTheCaret() = runBlocking {
        val note = "Haut\n\n\n"
        openNote(note)
        drawn("Haut")
        settled()
        scene.clickAt(200f, boundsOf("Haut").bottom + gap + (line - gap) / 2f)
        assertCaretOnEmptyLine()

        scene.typeText("x")
        app.waitForEditorText("Haut\n\nx\n")
        settled()
        undoKey()
        app.waitForEditorText(note)
        assertCaretOnEmptyLine()

        scene.typeText("y")
        app.waitForEditorText("Haut\n\ny\n")
    }

    // The first of several consecutive empty lines keeps the caret on Cmd+Z and accepts further typing.
    @Test
    fun undoOnTheFirstOfSeveralEmptyLinesKeepsTheCaretOnThatLine() = runBlocking {
        val note = "Haut\n\n\n\n\nBas"
        openNote(note)
        drawn("Haut")
        drawn("Bas")
        settled()
        scene.clickAt(200f, boundsOf("Haut").bottom + gap + (line - gap) / 2f)
        assertCaretOnEmptyLine()

        scene.typeText("a")
        app.waitForEditorText("Haut\n\na\n\n\nBas")
        settled()

        undoKey()
        app.waitForEditorText(note)
        assertCaretOnEmptyLine()

        scene.typeText("b")
        app.waitForEditorText("Haut\n\nb\n\n\nBas")
    }

    // Typing a letter twice on an empty line and pressing Cmd+Z restores the empty line with caret.
    @Test
    fun undoAfterTypingALetterTwiceOnAnEmptyLineKeepsTheCaret() = runBlocking {
        val note = "Haut\n\n\nBas"
        openNote(note)
        drawn("Haut")
        drawn("Bas")
        settled()
        scene.clickAt(200f, boundsOf("Haut").bottom + gap + (line - gap) / 2f)
        assertCaretOnEmptyLine()

        scene.typeText("a")
        app.waitForEditorText("Haut\n\na\n\nBas")
        settled()
        scene.typeText("a")
        app.waitForEditorText("Haut\n\naa\n\nBas")
        settled()

        undoKey()
        app.waitForEditorText(note)
        assertCaretOnEmptyLine()

        scene.typeText("z")
        app.waitForEditorText("Haut\n\nz\n\nBas")
    }

    // Empty line right after a picture: typing and Cmd+Z keep the caret on the empty line.
    @Test
    fun undoOnAnEmptyLineRightAfterAPictureKeepsTheCaret() = runBlocking {
        val note = "Haut\n\n![a](q.png){w=30%}\n\n\nBas"
        openNote(note)
        app.waitUntil("the picture is read") { app.renderedItems.any { it is CompositionItem.Attachment } }
        repeat(3) { app.settle(); scene.renderFrame(); Thread.sleep(100) }
        drawn("Bas")
        settled()
        scene.clickAt(200f, boundsOf("Bas").top - gap - (line - gap) / 2f)
        assertCaretOnEmptyLine()

        scene.typeText("x")
        app.waitForEditorText("Haut\n\n![a](q.png){w=30%}\n\nx\n\nBas")
        settled()

        undoKey()
        app.waitForEditorText(note)
        assertCaretOnEmptyLine()

        scene.typeText("y")
        app.waitForEditorText("Haut\n\n![a](q.png){w=30%}\n\ny\n\nBas")
    }
}
