package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertNull
import androidx.compose.ui.unit.Density
import com.melanoxy.noteelus.core.designsystem.theme.DefaultTextSize
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.toolbar_table

// A caret before and after a picture (docs/design/pane-pictures.md): a click in the gap above or
// under it, or the arrows from the paragraph next to it, open a line of its own there, written with
// its first key, in one step of Annuler; left empty, nothing is written
class PictureCaretTest {

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession
    private val folder = Files.createTempDirectory("picture-caret").toFile()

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

    private suspend fun openNote(text: String) {
        val (explorerFolder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(explorerFolder, notes[0]) }
        app.waitForEditorText(text)
        app.waitUntil("the picture is read") { app.renderedItems.any { it is CompositionItem.Attachment } }
        repeat(3) { app.settle(); scene.renderFrame(); Thread.sleep(100) }
    }

    private suspend fun undo(note: String) {
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText(note)
    }

    private fun boundsOfText(value: String): Rect = scene.texts.first { it.first == value }.second

    // The picture is 230 by 115 under Avant, 8 points under it, and 8 points over Après
    private val note = "Avant\n\n![a](q.png){w=30%}\n\nAprès"

    private suspend fun typeInTheNewLine(text: String) {
        app.waitUntil("a new line has the focus") { scene.renderFrame(); app.compositionViewModel.compositionUiState.placedParagraphStateFlow.value != null }
        app.settle()
        scene.renderFrame()
        scene.typeText(text)
    }

    @Test
    fun aClickInTheGapUnderAPictureOpensALineAfterIt() = runBlocking {
        openNote(note)
        scene.clickAt(400f, boundsOfText("Après").top - 4f)
        typeInTheNewLine("Milieu")
        app.waitForEditorText("Avant\n\n![a](q.png){w=30%}\n\nMilieu\n\nAprès")
        undo(note)
    }

    @Test
    fun aClickInTheGapOverAPictureOpensALineBeforeIt() = runBlocking {
        openNote(note)
        scene.clickAt(400f, boundsOfText("Avant").bottom + 4f)
        typeInTheNewLine("Milieu")
        app.waitForEditorText("Avant\n\nMilieu\n\n![a](q.png){w=30%}\n\nAprès")
        undo(note)
    }

    // Down on the last line of the paragraph over the picture goes past it
    @Test
    fun downFromTheParagraphOverAPictureOpensALineAfterIt() = runBlocking {
        openNote(note)
        val avant = boundsOfText("Avant")
        scene.clickAt(avant.right - 2f, avant.center.y)
        app.settle()
        scene.renderFrame()
        scene.pressKey(Key.DirectionDown)
        typeInTheNewLine("X")
        app.waitForEditorText("Avant\n\n![a](q.png){w=30%}\n\nX\n\nAprès")
        undo(note)
    }

    // Up on the first line of the paragraph under the picture goes past it
    @Test
    fun upFromTheParagraphUnderAPictureOpensALineBeforeIt() = runBlocking {
        openNote(note)
        val apres = boundsOfText("Après")
        scene.clickAt(apres.left + 2f, apres.center.y)
        app.settle()
        scene.renderFrame()
        scene.pressKey(Key.DirectionUp)
        typeInTheNewLine("X")
        app.waitForEditorText("Avant\n\nX\n\n![a](q.png){w=30%}\n\nAprès")
        undo(note)
    }

    // A picture first in the note: a tap above it opens a line before it
    @Test
    fun aTapAboveAPictureFirstInTheNoteOpensALineBeforeIt() = runBlocking {
        val first = "![a](q.png){w=30%}\n\nAprès"
        openNote(first)
        // The pane starts 36 points down, under its bar, and its first block 16 points lower
        scene.clickAt(400f, 44f)
        typeInTheNewLine("Titre")
        app.waitForEditorText("Titre\n\n![a](q.png){w=30%}\n\nAprès")
        undo(first)
    }

    // A line opened and left empty writes nothing, and goes
    @Test
    fun aLineLeftEmptyWritesNothing() = runBlocking {
        openNote(note)
        scene.clickAt(400f, boundsOfText("Après").top - 4f)
        app.waitUntil("a new line has the focus") { scene.renderFrame(); app.compositionViewModel.compositionUiState.placedParagraphStateFlow.value != null }
        // Esc or a click elsewhere: the focus goes to Avant
        val avant = boundsOfText("Avant")
        scene.clickAt(avant.right - 2f, avant.center.y)
        app.waitUntil("the line went") { scene.renderFrame(); app.compositionViewModel.compositionUiState.placedParagraphStateFlow.value == null }
        app.settle()
        assertEquals(note, app.editorText)
    }

    // ---- WITH EMPTY LINES AROUND THE PICTURE (4.2) ----

    // Where the picture has empty lines next to it, the caret goes on them, and no line is opened:
    // the lines before and after a picture are those the note has, and only where it has none is one
    // opened

    private val line = with(Density(1f)) { (DefaultTextSize * 1.2).toPx() }
    private val field get() = scene.focusedFieldText
    private val placed get() = app.compositionViewModel.compositionUiState.placedParagraphStateFlow.value

    private suspend fun onTheEmptyLine() {
        app.waitUntil("an empty line has the caret, the focus shows '$field'") { scene.renderFrame(); field == "" }
        repeat(3) { scene.renderFrame(); app.settle() }
        assertNull(placed, "no line is opened")
    }

    // An empty line under the picture: Down from the paragraph over it goes onto that line
    @Test
    fun downFromAboveAPictureGoesOnTheEmptyLineUnderIt() = runBlocking {
        val note = "Avant\n\n![a](q.png){w=30%}\n\n\nAprès"
        openNote(note)
        val avant = boundsOfText("Avant")
        scene.clickAt(avant.right - 2f, avant.center.y)
        app.waitUntil("« Avant » has the caret at its end") { scene.renderFrame(); field == "Avant" && scene.focusedFieldSelection?.start == 5 }
        app.settle()
        scene.renderFrame()
        scene.pressKey(Key.DirectionDown)
        onTheEmptyLine()
        scene.typeText("X")
        app.waitForEditorText("Avant\n\n![a](q.png){w=30%}\n\nX\n\nAprès")
        undo(note)
    }

    // An empty line over the picture: Up from the paragraph under it goes onto that line
    @Test
    fun upFromUnderAPictureGoesOnTheEmptyLineOverIt() = runBlocking {
        val note = "Avant\n\n\n![a](q.png){w=30%}\n\nAprès"
        openNote(note)
        val apres = boundsOfText("Après")
        scene.clickAt(apres.left + 1f, apres.center.y)
        app.waitUntil("« Après » has the caret at its start") { scene.renderFrame(); field == "Après" && scene.focusedFieldSelection?.start == 0 }
        app.settle()
        scene.renderFrame()
        scene.pressKey(Key.DirectionUp)
        onTheEmptyLine()
        scene.typeText("X")
        app.waitForEditorText("Avant\n\nX\n\n![a](q.png){w=30%}\n\nAprès")
        undo(note)
    }

    // On the empty line over a picture with none under it, Down opens a line past the picture
    @Test
    fun downFromTheEmptyLineOverAPictureOpensALineAfterIt() = runBlocking {
        val note = "Avant\n\n\n![a](q.png){w=30%}\n\nAprès"
        openNote(note)
        scene.clickAt(400f, boundsOfText("Avant").bottom + 8f + (line - 8f) / 2f)
        onTheEmptyLine()
        scene.pressKey(Key.DirectionDown)
        typeInTheNewLine("X")
        app.waitForEditorText("Avant\n\n\n![a](q.png){w=30%}\n\nX\n\nAprès")
        undo(note)
    }

    // A click in the gap under a picture with an empty line under it puts the caret on that line
    @Test
    fun aClickInTheGapUnderAPictureGoesOnTheEmptyLineUnderIt() = runBlocking {
        val note = "Avant\n\n![a](q.png){w=30%}\n\n\nAprès"
        openNote(note)
        // The picture is 115 high, 8 points under « Avant »: the upper half of the gap under it
        scene.clickAt(400f, boundsOfText("Avant").bottom + 8f + 115f + 2f)
        onTheEmptyLine()
        scene.typeText("X")
        app.waitForEditorText("Avant\n\n![a](q.png){w=30%}\n\nX\n\nAprès")
        undo(note)
    }

    // A gap inside a section is no gap of the pane's own list: a note that starts with empty lines
    // over a picture does not send the caret up to them from there
    @Test
    fun aClickInAGapInsideASectionPutsNoCaretOnTheEmptyLinesAtTheTop() = runBlocking {
        val note = "\n\n![a](q.png){w=30%}\n\n:::details[S]{open}\nUn\n\nDeux\n:::"
        openNote(note)
        app.waitUntil("the section shows") { scene.renderFrame(); scene.texts.any { it.first == "Deux" } }
        scene.clickAt(400f, boundsOfText("Un").bottom + 3f)
        repeat(3) { scene.renderFrame(); app.settle() }
        assertTrue(field != "", "no empty line has the caret, the focus shows '$field'")
        assertNull(placed, "no line is opened")
        assertEquals(note, app.editorText)
    }

    // ---- ANOTHER ELEMENT ----

    // A table from the toolbar, with the caret on the line under the picture, goes right under it
    @Test
    fun aTableFromTheToolbarOnTheLineUnderAPictureGoesRightUnderIt() = runBlocking {
        openNote(note)
        scene.clickAt(400f, boundsOfText("Après").top - 4f)
        app.waitUntil("the new line has the toolbar") { scene.renderFrame(); session.paneFocus != null && app.compositionViewModel.compositionUiState.placedParagraphStateFlow.value != null }
        clickTable()
        app.waitUntil("the table is written") { "|" in app.editorText }
        assertTrue(app.editorText.startsWith("Avant\n\n![a](q.png){w=30%}\n\n|"), app.editorText)
        assertTrue(app.editorText.endsWith("|\n\nAprès"), app.editorText)
        undo(note)
    }

    @Test
    fun aTableFromTheToolbarOnTheLineOverAPictureGoesRightOverIt() = runBlocking {
        openNote(note)
        scene.clickAt(400f, boundsOfText("Avant").bottom + 4f)
        app.waitUntil("the new line has the toolbar") { scene.renderFrame(); session.paneFocus != null && app.compositionViewModel.compositionUiState.placedParagraphStateFlow.value != null }
        clickTable()
        app.waitUntil("the table is written") { "|" in app.editorText }
        assertTrue(app.editorText.startsWith("Avant\n\n|"), app.editorText)
        assertTrue(app.editorText.endsWith("|\n\n![a](q.png){w=30%}\n\nAprès"), app.editorText)
        undo(note)
    }

    private suspend fun clickTable() {
        val table = app.editorViewModel.editorUiState.toolbarItemList.value.first { it.labelResourceId == Res.string.toolbar_table }
        app.ui { table.action!!() }
    }
}
