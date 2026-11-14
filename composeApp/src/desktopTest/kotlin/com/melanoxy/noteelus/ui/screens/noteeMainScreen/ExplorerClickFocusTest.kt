package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

private const val INDENT = 16f

// The whole app on the Mac: a click on a note of the explorer takes the user into it, the keys
// he types next go into the note
class ExplorerClickFocusTest {

    private val app = EditorTestApp()
    private val screen = TestScene { App(AppConfiguration(800.dp, 600.dp)) }

    @AfterTest
    fun closeApp() {
        screen.close()
        app.close()
    }

    // The menu button opens the explorer, at the left of the notes
    private suspend fun openTheExplorer() {
        app.waitUntil("the menu button is there") { screen.boundsOf(withDescription("Ouvrir ou fermer l'explorateur")) != null }
        screen.clickOn(withDescription("Ouvrir ou fermer l'explorateur"))
        app.waitUntil("the explorer is open") { screen.texts.any { it.first == "Noteelus" } }
        showTheAnimationsToTheEnd()
    }

    private fun withDescription(description: String): (SemanticsNode) -> Boolean = {
        it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(description) == true
    }

    // An animation starts at the first frame it meets: one frame at the time it was asked, then a
    // jump of the clock to its end
    private suspend fun showTheAnimationsToTheEnd() {
        app.settle()
        screen.clockMillis += 5_000
        app.settle()
    }

    // The row of the explorer, on the left: the tabs show the same titles
    private suspend fun clickRow(name: String, depth: Int = 0) {
        app.waitUntil("the explorer shows '$name'") { screen.texts.any { it.first == name } }
        val bounds = screen.texts.filter { it.first == name }.minBy { it.second.left }.second
        screen.clickAt(bounds.left + 10f + depth * INDENT, bounds.center.y)
    }

    // The editor has the focus, on the note open, with this cursor
    private suspend fun waitForTheEditorToHaveTheFocus(note: NoteEntity, caret: TextRange) {
        app.waitForEditorText(note.content)
        app.waitUntil("the editor has the focus with $caret, the field focused has ${screen.focusedFieldSelection}") {
            val editor = screen.boundsOf { it.config.getOrNull(SemanticsProperties.EditableText)?.text == note.content }
            screen.focusedFieldSelection == caret && editor != null && screen.focusedBounds == editor
        }
    }

    @Test
    fun aClickOnANoteOpensItWithTheFocusAtItsEnd() = runBlocking {
        val (_, notes) = app.folder("Folder", "One" to "alpha text", "Two" to "beta text")
        openTheExplorer()
        clickRow("Folder")

        clickRow("Two", depth = 1)

        waitForTheEditorToHaveTheFocus(notes[1], TextRange("beta text".length))
        assertFalse(app.noteRepository.noteEditorSession.editorStateFlow.value.undoHistory.canUndo)
        screen.typeText("!")
        app.waitForEditorText("beta text!")
    }

    // Each note keeps the caret the user left in it in this run
    @Test
    fun aClickOnANoteBringsItsCaretBack() = runBlocking {
        val (_, notes) = app.folder("Folder", "One" to "alpha text", "Two" to "beta text")
        openTheExplorer()
        clickRow("Folder")
        clickRow("Two", depth = 1)
        waitForTheEditorToHaveTheFocus(notes[1], TextRange("beta text".length))
        app.select(TextRange(4))

        clickRow("One", depth = 1) // opened at its start by the click on its folder
        waitForTheEditorToHaveTheFocus(notes[0], TextRange(0))
        clickRow("Two", depth = 1)

        waitForTheEditorToHaveTheFocus(notes[1], TextRange(4))
    }

    // The note is open already: the click still takes the user into it, the caret where it is
    @Test
    fun aClickOnTheNoteOpenMovesTheFocusIntoIt() = runBlocking {
        val (_, notes) = app.folder("Folder", "One" to "alpha text")
        openTheExplorer()
        clickRow("Folder")
        app.waitForEditorText("alpha text")
        app.settle()
        assertEquals(null, screen.focusedFieldSelection)
        app.select(TextRange(3))

        clickRow("One", depth = 1)

        waitForTheEditorToHaveTheFocus(notes[0], TextRange(3))
    }
}
