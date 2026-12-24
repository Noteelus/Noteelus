package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.typed
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_move_block
import com.melanoxy.noteelus.core.resources.composition_move_item
import com.melanoxy.noteelus.core.resources.composition_move_line
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// After a drag by a handle of the pane, or of a row of the explorer, the keys are where they were
// before it: in the editor, or in the paragraph of the pane being typed in. No click is needed
class DragKeepsTheKeysTest {

    private val app = EditorTestApp()
    private lateinit var screen: TestScene

    @AfterTest
    fun close() {
        if (::screen.isInitialized) screen.close()
        app.close()
    }

    private val note = "Un\nDeux\nTrois\n\n- a\n- b\n\nFin\n\nAutre"

    private val line = runBlocking { getString(Res.string.composition_move_line) }
    private val item = runBlocking { getString(Res.string.composition_move_item) }
    private val block = runBlocking { getString(Res.string.composition_move_block) }

    private fun isDescribed(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
    }

    private fun boundsOf(text: String): Rect = screen.texts.first { it.first == text || it.first.startsWith("$text\n") }.second

    private suspend fun open(text: String = note) {
        screen = TestScene(width = 1200, height = 800) { App(AppConfiguration(1200.dp, 800.dp)) }
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.folder("Other", "Elsewhere" to "x")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        app.waitUntil("the pane is drawn") { screen.renderFrame(); screen.texts.any { it.first == "Fin" } }
    }

    // The caret at the end of the editor's first line
    private suspend fun intoTheEditor() {
        val editor = screen.textFields.first { it.first == app.editorText }.second
        screen.clickAt(editor.x, editor.y)
        app.waitUntil("the editor has the keys") { screen.focusedFieldText == app.editorText }
    }

    private suspend fun handlesUnder(at: Offset, label: String): List<Rect> {
        screen.hoverAt(at.x, at.y)
        var found = emptyList<Rect>()
        app.waitUntil("the handles '$label' show") {
            screen.clockMillis += 100
            screen.renderFrame()
            found = screen.allBoundsOf(isDescribed(label)).sortedBy { it.top }
            found.isNotEmpty()
        }
        return found
    }

    private fun dragFrom(from: Offset, to: Offset) = screen.drag(listOf(from, Offset(from.x, from.y + 8f), to), steps = 12)

    // A key typed now lands where the keys were: one Z in the note, in the field that had them
    private suspend fun theKeysAreIn(field: () -> String?, expected: String) {
        app.waitUntil("the keys are back in $expected, they are in ${field()}") { screen.renderFrame(); field() == expected }
        val before = app.editorText
        screen.typeText("Z")
        app.waitUntil("Z is written") { app.editorText.count { it == 'Z' } == before.count { it == 'Z' } + 1 }
        app.ui { app.noteRepository.noteEditorSession.undo(app.bufferId!!) }
        app.waitForEditorText(before)
    }

    private suspend fun undoTo(text: String) {
        app.ui { app.noteRepository.noteEditorSession.undo(app.bufferId!!) }
        app.waitForEditorText(text)
        app.settle()
    }

    @Test
    fun eachHandleLeavesTheKeysInTheEditor() = runBlocking {
        open()
        intoTheEditor()
        // The single handle of a block of one line
        val fin = boundsOf("Fin")
        dragFrom(handlesUnder(fin.center, block).first().center, Offset(fin.center.x, boundsOf("Autre").bottom - 2f))
        app.waitForEditorText(note.replace("Fin\n\nAutre", "Autre\nFin"))
        theKeysAreIn({ screen.focusedFieldText }, app.editorText)
        undoTo(note)

        // A line of the paragraph
        val paragraph = boundsOf("Un")
        val lines = handlesUnder(Offset(paragraph.center.x, paragraph.top + paragraph.height / 2f), line)
        dragFrom(lines[0].center, Offset(paragraph.center.x, paragraph.bottom - 2f))
        app.waitForEditorText(note.replace("Un\nDeux\nTrois", "Deux\nTrois\nUn"))
        theKeysAreIn({ screen.focusedFieldText }, app.editorText)
        undoTo(note)

        // An item of the list, then the grip of the whole list
        val a = boundsOf("a")
        val items = handlesUnder(a.center, item)
        dragFrom(items[0].center, Offset(items[0].center.x, boundsOf("b").bottom - 2f))
        app.waitForEditorText(note.replace("- a\n- b", "- b\n- a"))
        theKeysAreIn({ screen.focusedFieldText }, app.editorText)
        undoTo(note)

        val listTop = boundsOf("a").center.y
        val grip = handlesUnder(boundsOf("a").center, block).single { listTop in it.top..it.bottom }
        dragFrom(grip.center, Offset(grip.center.x, boundsOf("Un").top - 4f))
        app.waitForEditorText("- a\n- b\n\nUn\nDeux\nTrois\n\nFin\n\nAutre")
        theKeysAreIn({ screen.focusedFieldText }, app.editorText)
    }

    // The caret at the end of a paragraph of the pane, which then has the keys
    private suspend fun intoThePane(text: String) {
        val paragraph = boundsOf(text)
        screen.clickAt(paragraph.right - 1f, paragraph.center.y)
        app.waitUntil("« $text » is typed in, the keys are in ${screen.focusedFieldText}") { screen.renderFrame(); screen.focusedFieldText == text }
    }

    private suspend fun dragALine(paragraph: Rect = boundsOf("Un")) {
        val lines = handlesUnder(Offset(paragraph.center.x, paragraph.top + paragraph.height / 2f), line)
        dragFrom(lines[0].center, Offset(paragraph.center.x, paragraph.bottom - 2f))
        app.waitForEditorText(note.replace("Un\nDeux\nTrois", "Deux\nTrois\nUn"))
    }

    private suspend fun dragAnItem() {
        val items = handlesUnder(boundsOf("a").center, item)
        dragFrom(items[0].center, Offset(items[0].center.x, boundsOf("b").bottom - 2f))
        app.waitForEditorText(note.replace("- a\n- b", "- b\n- a"))
    }

    private suspend fun dragTheGrip() {
        val listTop = boundsOf("a").center.y
        val grip = handlesUnder(boundsOf("a").center, block).single { listTop in it.top..it.bottom }
        dragFrom(grip.center, Offset(grip.center.x, boundsOf("Un").top - 4f))
        app.waitForEditorText("- a\n- b\n\nUn\nDeux\nTrois\n\nFin\n\nAutre")
    }

    // Each of the three drags of a block's pieces, the keys first in the editor, then in another
    // paragraph of the pane: after the drop a field has them, the one that had them before
    private fun theKeysStayThrough(drag: suspend () -> Unit) = runBlocking {
        open()
        intoTheEditor()
        drag()
        theKeysAreIn({ screen.focusedFieldText }, app.editorText)
        undoTo(note)
        intoThePane("Fin")
        drag()
        theKeysAreIn({ screen.focusedFieldText }, "Fin")
    }

    @Test
    fun aLinesHandleLeavesTheKeysWhereTheyWere() = theKeysStayThrough { dragALine() }

    @Test
    fun anItemsHandleLeavesTheKeysWhereTheyWere() = theKeysStayThrough { dragAnItem() }

    @Test
    fun theGripLeavesTheKeysWhereTheyWere() = theKeysStayThrough { dragTheGrip() }

    // The paragraph typed in is itself the one whose line is taken: the keys are still in it after
    @Test
    fun aLineOfTheParagraphTypedInLeavesTheKeysInIt() = runBlocking {
        open()
        val paragraph = boundsOf("Un")
        screen.clickAt(paragraph.right - 1f, paragraph.bottom - 4f)
        app.waitUntil("the paragraph is typed in, the keys are in ${screen.focusedFieldText}") { screen.renderFrame(); screen.focusedFieldText == "Un\nDeux\nTrois" }
        // Typed in, the paragraph is a field, where it was
        dragALine(paragraph)
        theKeysAreIn({ screen.focusedFieldText }, "Deux\nTrois\nUn")
    }

    @Test
    fun escDuringADragCancelsItAndTheEditorKeepsTheKeys() = runBlocking {
        open()
        intoTheEditor()
        val fin = boundsOf("Fin")
        val handle = handlesUnder(fin.center, block).first().center
        val to = Offset(fin.center.x, boundsOf("Autre").bottom - 2f)
        screen.press(handle)
        screen.moveHeld(handle, to, steps = 12)
        screen.pressKey(Key.Escape)
        screen.release(to)
        app.settle()
        assertEquals(note, app.editorText, "Esc moved nothing")
        theKeysAreIn({ screen.focusedFieldText }, note)
    }

    @Test
    fun aParagraphTypedInKeepsTheKeysThroughAnotherBlocksDrag() = runBlocking {
        open()
        val fin = boundsOf("Fin")
        screen.clickAt(fin.right - 1f, fin.center.y)
        app.waitUntil("Fin is typed in") { screen.focusedFieldText == "Fin" }
        val paragraph = boundsOf("Un")
        val lines = handlesUnder(Offset(paragraph.center.x, paragraph.top + paragraph.height / 2f), line)
        dragFrom(lines[0].center, Offset(paragraph.center.x, paragraph.bottom - 2f))
        app.waitForEditorText(note.replace("Un\nDeux\nTrois", "Deux\nTrois\nUn"))
        theKeysAreIn({ screen.focusedFieldText }, "Fin")
    }

    @Test
    fun aRowDraggedInTheExplorerLeavesTheKeysInTheEditor() = runBlocking {
        open()
        screen.clickOn(isDescribed("Ouvrir ou fermer l'explorateur"))
        app.waitUntil("the explorer shows Other") { screen.renderFrame(); screen.texts.any { it.first == "Other" } }
        repeat(10) { screen.clockMillis += 500; screen.renderFrame() }
        // The folder opened, its note's row under it, left of the editor
        val folder = boundsOf("Folder")
        screen.clickAt(folder.center.x, folder.center.y)
        app.waitUntil("the note's row shows") {
            screen.renderFrame()
            screen.texts.any { it.first == "Note" && it.second.left < folder.right + 100f }
        }
        app.settle()
        intoTheEditor()
        val row = screen.texts.filter { it.first == "Note" }.minBy { it.second.left }.second
        val other = boundsOf("Other")
        screen.drag(listOf(row.center, Offset(row.center.x, row.center.y + 8f), other.center), steps = 20)
        app.waitUntil("the note moved into Other") {
            app.noteRepository.getNotesTreeFlow().first().folders.first { it.folder.name == "Other" }.notes.any { it.title == "Note" }
        }
        theKeysAreIn({ screen.focusedFieldText }, note)
    }

    @Test
    fun aPictureMovedByItsHandleLeavesTheKeysInTheEditor() = runBlocking {
        val folder = java.nio.file.Files.createTempDirectory("drag-keys").toFile()
        try {
            app.fileStorageManager.folder = folder.path
            val file = java.io.File(folder, "q.png")
            javax.imageio.ImageIO.write(java.awt.image.BufferedImage(400, 200, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", file)
            app.fileStorageManager.files["${folder.path}/q.png"] = file.readBytes()
            val withPicture = "Avant\n\n![a](q.png)\n\nMilieu\n\nFin"
            open(withPicture)
            app.waitUntil("the picture shows") { app.renderedItems.any { it is CompositionItem.Attachment } }
            app.settle()
            intoTheEditor()
            // The handle of the picture's block, beside it
            val avant = boundsOf("Avant")
            val picture = Offset(avant.left + 150f, (avant.bottom + boundsOf("Milieu").top) / 2)
            val handle = handlesUnder(picture, block).single { it.center.y in avant.bottom..boundsOf("Milieu").top }
            dragFrom(handle.center, Offset(picture.x, boundsOf("Fin").top - 6f))
            app.waitForEditorText("Avant\n\nMilieu\n\n![a](q.png)\n\nFin")
            theKeysAreIn({ screen.focusedFieldText }, app.editorText)
        } finally {
            folder.deleteRecursively()
        }
    }
}
