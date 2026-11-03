package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val EDITOR_FIRST_LINE_X = 300f
private const val EDITOR_FIRST_LINE_Y = 38f

// What only exists inside the text field, like the undo history, takes the real editor screen
// with real key events.
class NoteTextFieldTest {

    private val app = EditorTestApp()
    private val screen = TestScene {
        CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(800.dp, 600.dp)) {
            EditorScreen(
                editorUiState = app.editorViewModel.editorUiState,
                onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed
            )
        }
    }

    @AfterTest
    fun closeApp() {
        screen.close()
        app.close()
    }

    @Test
    fun loss2_undoAfterSwitchingTabsLeavesTheNoteAlone() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "alpha text", "Two" to "beta text")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("alpha text")
        app.waitForTabs(2)

        delay(5_600) // the field records undo steps 5 seconds apart
        app.ui { app.clickTab(1) }
        app.waitForEditorText("beta text")
        app.settle()

        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        app.waitUntil("the click put the cursor in the text, so the field has the focus") {
            app.cursor == "beta text".length
        }

        screen.pressKey(Key.Z, withCommandKey = true)
        app.settle()
        screen.pressKey(Key.Z, withCommandKey = true)
        app.settle()

        assertEquals("beta text", app.editorText)
        assertEquals("beta text", app.databaseText(notes[1].id))
        assertEquals("alpha text", app.databaseText(notes[0].id))
    }

    @Test
    fun undoStillWorksWithinANote() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "alpha text")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("alpha text")
        app.settle()
        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        app.waitUntil("the field has the focus") { app.cursor == "alpha text".length }

        delay(5_600)
        app.type("alpha text, edited")
        app.settle()
        screen.pressKey(Key.Z, withCommandKey = true)

        app.waitForEditorText("alpha text")
        app.waitForDatabaseText(notes[0].id, "alpha text")
    }

    @Test
    fun aKeyMeetingTheFieldOfThePreviousNoteIsDropped() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "alpha text", "Two" to "beta")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("alpha text")
        app.waitForTabs(2)
        app.settle()
        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        app.waitUntil("the field has the focus") { app.cursor == "alpha text".length }

        app.ui { screen.isFrozen = true }
        app.ui { app.clickTab(1) }
        app.waitForEditorText("beta")
        app.settle()
        screen.pressKey(Key.DirectionLeft) // sends the text of the first note back, with a new cursor
        app.settle()
        app.ui { screen.isFrozen = false }
        app.settle()

        assertEquals("beta", app.editorText)
        app.noteRepository.noteEditorSession.flush()
        assertEquals("beta", app.databaseText(notes[1].id))
        assertEquals("alpha text", app.databaseText(notes[0].id))
    }

    // Rebuilding the field here would drop the focus and close the keyboard while the user types
    @Test
    fun aDraftKeepsItsFieldWhenItBecomesANote() = runBlocking {
        app.settle()
        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        app.settle()

        app.type("draft")
        app.settle()
        screen.pressKey(Key.DirectionLeft)
        app.waitUntil("the field has the focus") { app.cursor == "draft".length - 1 }

        app.waitUntil("the draft is a note") { app.openNoteId != null }
        app.settle()
        screen.pressKey(Key.DirectionLeft)
        app.waitUntil("the field still has the focus") { app.cursor == "draft".length - 2 }
    }
}
