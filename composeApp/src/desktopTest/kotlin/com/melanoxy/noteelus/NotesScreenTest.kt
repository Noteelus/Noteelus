package com.melanoxy.noteelus

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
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

    // An animation starts at the first frame it meets: one frame at the time it was asked, then a
    // jump of the clock to its end
    private suspend fun showTheAnimationsToTheEnd() {
        app.settle()
        screen!!.clockMillis += 5_000
        app.settle()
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
        assertEquals(listOf(folder.copy(spaceId = app.noteRepository.activeSpaceIdFlow.value)), app.liveFolders())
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

    // The explorer opened by its button shows its search bar, which leaves the focus alone: the
    // user did not ask to search
    @Test
    fun openingTheExplorerLeavesTheFocusAlone() = runBlocking {
        val screen = launch()
        screen.waitForBothPanes()

        screen.clickOn(withDescription("Ouvrir ou fermer l'explorateur"))
        app.waitUntil("the explorer is open") {
            screen.has { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Noteelus" } == true }
        }
        showTheAnimationsToTheEnd()

        assertEquals(null, screen.focusedFieldSelection)
    }

    // The user reads far down a long note, its cursor still on the first line, and goes to full
    // screen and back: the note is shown where they left it
    @Test
    fun theEditorComesBackFromFullScreenScrolledAsItWas() = runBlocking {
        val text = (1..300).joinToString("\n") { "line $it" }
        val (folder, notes) = app.folder("Folder", "One" to text)
        val screen = launch()
        app.ui { app.clickNote(folder, notes[0]) }
        screen.waitForBothPanes()
        app.waitUntil("the note is in the editor") { screen.showsEditorWith(text) }
        val editor: (SemanticsNode) -> Boolean = {
            it.config.getOrNull(SemanticsProperties.EditableText)?.text == text
        }
        // The panes at their place at last: a new layout of the note brings its cursor back in sight
        showTheAnimationsToTheEnd()
        val top = screen.fullBoundsOf(editor)!!.top
        screen.scrollBy(editor, 1_500f)
        showTheAnimationsToTheEnd()
        val scrolledTo = screen.fullBoundsOf(editor)!!.top
        assertEquals(top - 1_500f, scrolledTo, "The note did not scroll as asked")

        clickFullScreenButton()
        app.waitUntil("the rendered pane is alone") { !screen.showsEditorWith(text) }
        screen.pressKey(Key.Escape)
        app.waitUntil("the editor is back") { screen.showsEditorWith(text) }
        // To the end of anything that would scroll it
        showTheAnimationsToTheEnd()

        assertEquals(scrolledTo, screen.fullBoundsOf(editor)!!.top, "The note came back scrolled elsewhere")
    }

    // Full screen asked for with the cursor in the note: the note is out of sight, and what the
    // user types then goes nowhere
    @Test
    fun keysTypedInFullScreenLeaveTheNoteAlone() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "alpha text")
        val screen = launch()
        app.ui { app.clickNote(folder, notes[0]) }
        screen.waitForBothPanes()
        app.waitUntil("the note is in the editor") { screen.showsEditorWith("alpha text") }
        screen.clickOn { it.config.getOrNull(SemanticsProperties.EditableText)?.text == "alpha text" }
        app.waitUntil("the note has the focus") { screen.focusedFieldSelection != null }

        app.ui { app.noteeManager.toggleIsCompositionScreenMaximized() }
        app.waitUntil("the rendered pane is alone") { !screen.showsEditorWith("alpha text") }
        screen.typeText("x")
        // Nor through the keys that move the focus
        repeat(12) {
            screen.pressKey(Key.Tab)
            screen.typeText("y")
        }
        app.settle()

        assertEquals("alpha text", app.editorText)
    }

    @Test
    fun editingInFullScreenAndLeavingMovesEditorToEditedLine() = runBlocking {
        val text = (1..120).joinToString("\n\n") { "Paragraphe $it" }
        val (folder, notes) = app.folder("Folder", "Long" to text)
        val screen = launch()
        app.ui { app.clickNote(folder, notes[0]) }
        screen.waitForBothPanes()
        app.waitUntil("the note is in the editor") { screen.showsEditorWith(text) }
        showTheAnimationsToTheEnd()

        clickFullScreenButton()
        app.waitUntil("the rendered pane is alone") { !screen.showsEditorWith(text) }
        showTheAnimationsToTheEnd()

        val paneScroller: (SemanticsNode) -> Boolean = {
            it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null &&
                it.config.getOrNull(SemanticsActions.ScrollBy) != null
        }
        repeat(20) {
            if (screen.showsRendered("Paragraphe 90")) return@repeat
            screen.scrollBy(paneScroller, 500f)
            showTheAnimationsToTheEnd()
        }
        val target = screen.fullBoundsOf {
            it.config.getOrNull(SemanticsProperties.Text)?.any { s -> s.text == "Paragraphe 90" } == true
        }!!
        screen.clickAt(target.right - 2f, target.center.y)
        app.waitUntil("paragraph 90 has focus") { screen.focusedFieldText == "Paragraphe 90" }
        screen.typeText(" edite")
        app.waitUntil("edit is in note") { "Paragraphe 90 edite" in app.editorText }

        screen.pressKey(Key.Escape)
        screen.waitForBothPanes()
        showTheAnimationsToTheEnd()

        val editedStart = app.editorText.indexOf("Paragraphe 90 edite")
        val editedEnd = editedStart + "Paragraphe 90 edite".length
        assertTrue(app.cursor in editedStart..editedEnd, "expected cursor in $editedStart..$editedEnd, was ${app.cursor}")
        val editorNode: (SemanticsNode) -> Boolean = {
            it.config.getOrNull(SemanticsProperties.EditableText)?.text == app.editorText
        }
        val editorBounds = screen.boundsOf(editorNode)!!
        val line90 = screen.boundsOf {
            it.config.getOrNull(SemanticsProperties.Text)?.any { s -> s.text == " 179" } == true
        }
        assertTrue(line90 != null && line90.top >= editorBounds.top - 5f && line90.bottom <= editorBounds.bottom + 5f, "line 179 at $line90, editor at $editorBounds")
    }
}
