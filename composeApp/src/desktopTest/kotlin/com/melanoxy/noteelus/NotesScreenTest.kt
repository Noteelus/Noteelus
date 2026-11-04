package com.melanoxy.noteelus

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.data.local.domain.entities.folder.FOLDER_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.note.NOTE_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.repository.noteRepository.AUTOSAVE_DEBOUNCE_MILLIS
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.window_control_button_collapse_composition_screen
import noteelus.composeapp.generated.resources.window_control_button_maximize_minimize_composition_screen
import org.jetbrains.compose.resources.getString
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// The whole app as it opens on the desktop, on a database of its own
class NotesScreenTest {

    private val app = EditorTestApp()
    private var screen: TestScene? = null

    // A Back or an Esc that nothing in the app took, as the system would get it
    private val backsLeftToTheSystem = AtomicInteger()

    @AfterTest
    fun closeApp() {
        screen?.close()
        app.close()
    }

    private fun launch(): TestScene {
        return TestScene {
            NavigationBackHandler(
                rememberNavigationEventState(NavigationEventInfo.None),
                onBackCompleted = { backsLeftToTheSystem.incrementAndGet() }
            )
            App(AppConfiguration(800.dp, 600.dp))
        }.also { screen = it }
    }

    private val isFullScreen get() = app.noteeManager.isCompositionScreenMaximizedStateFlow.value

    private fun TestScene.has(matches: (SemanticsNode) -> Boolean) = boundsOf(matches) != null

    private fun withDescription(description: String): (SemanticsNode) -> Boolean = {
        it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(description) == true
    }

    private fun TestScene.showsEditorWith(text: String) = has {
        it.config.getOrNull(SemanticsProperties.EditableText)?.text == text
    }

    private fun TestScene.showsRendered(text: String) = has {
        it.config.getOrNull(SemanticsProperties.Text)?.any { shown -> shown.text == text } == true
    }

    // Both panes, the rendered one with its fold button, which full screen does not have
    private suspend fun TestScene.waitForBothPanes() {
        val fold = getString(Res.string.window_control_button_collapse_composition_screen)
        app.waitUntil("both panes are shown") { has(withDescription(fold)) }
    }

    private suspend fun clickFullScreenButton() {
        screen!!.clickOn(withDescription(getString(Res.string.window_control_button_maximize_minimize_composition_screen)))
    }

    @Test
    fun theAppOpensOnTheNotes() = runBlocking {
        val screen = launch()

        screen.waitForBothPanes()
        assertFalse(isFullScreen)
    }

    // Nobody typed anything: there is no note to save, and the database stays as it was
    @Test
    fun aLaunchAddsNoNoteToAnEmptyDatabase() = runBlocking {
        val screen = launch()
        screen.waitForBothPanes()
        delay(AUTOSAVE_DEBOUNCE_MILLIS * 2)
        app.noteRepository.noteEditorSession.flush()

        assertEquals(0, app.rowCount(NOTE_TABLE_NAME))
        assertEquals(0, app.rowCount(FOLDER_TABLE_NAME))
    }

    @Test
    fun aLaunchAddsNoNoteNextToTheOthers() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "alpha text")
        val screen = launch()
        screen.waitForBothPanes()
        delay(AUTOSAVE_DEBOUNCE_MILLIS * 2)
        app.noteRepository.noteEditorSession.flush()

        assertEquals(1, app.rowCount(NOTE_TABLE_NAME))
        assertEquals(1, app.rowCount(FOLDER_TABLE_NAME))
        assertEquals(listOf(folder), app.liveFolders())
        assertEquals("alpha text", app.databaseText(notes[0].id))
    }

    // There is nothing behind the notes: Esc is left to the system, the notes stay
    @Test
    fun escOnTheNotesLeavesThemShown() = runBlocking {
        val screen = launch()
        screen.waitForBothPanes()

        screen.pressKey(Key.Escape)
        app.settle()

        assertEquals(1, backsLeftToTheSystem.get())
        screen.waitForBothPanes()
        assertFalse(isFullScreen)
    }

    // Full screen is the rendered pane alone. Its button and Esc both leave it, and what is shown
    // always follows the flag
    @Test
    fun fullScreenComesAndGoesByItsButtonAndByEsc() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "alpha text")
        val screen = launch()
        app.ui { app.clickNote(folder, notes[0]) }
        screen.waitForBothPanes()
        app.waitUntil("the note is in both panes") {
            screen.showsEditorWith("alpha text") && screen.showsRendered("alpha text")
        }

        clickFullScreenButton()
        app.waitUntil("the rendered pane is alone") {
            !screen.showsEditorWith("alpha text") && screen.showsRendered("alpha text")
        }
        assertTrue(isFullScreen)

        screen.pressKey(Key.Escape)
        screen.waitForBothPanes()
        app.waitUntil("the editor is back") { screen.showsEditorWith("alpha text") }
        assertFalse(isFullScreen)
        assertEquals(0, backsLeftToTheSystem.get())

        clickFullScreenButton()
        app.waitUntil("the rendered pane is alone again") { !screen.showsEditorWith("alpha text") }
        assertTrue(isFullScreen)
        // The same button, now drawn to leave
        clickFullScreenButton()
        screen.waitForBothPanes()
        app.waitUntil("the editor is back again") { screen.showsEditorWith("alpha text") }
        assertFalse(isFullScreen)

        // Two Escs before the screen is drawn again both meet full screen: it is left, not entered again
        clickFullScreenButton()
        app.waitUntil("full screen once more") { isFullScreen && !screen.showsEditorWith("alpha text") }
        screen.isFrozen = true
        screen.pressKey(Key.Escape)
        screen.pressKey(Key.Escape)
        screen.isFrozen = false
        screen.waitForBothPanes()
        assertFalse(isFullScreen)
        assertEquals(0, backsLeftToTheSystem.get())
    }
}
