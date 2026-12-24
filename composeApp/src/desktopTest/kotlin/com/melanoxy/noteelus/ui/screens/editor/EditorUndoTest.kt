package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.feature.editor.EditorScreen
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.feature.pane.CompositionItem
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.toolbar_redo
import com.melanoxy.noteelus.core.resources.toolbar_undo
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

// Annuler and Rétablir: one history for the open note, kept by the session, with the buttons of the
// toolbar and the keys of the real editor screen
class EditorUndoTest {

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

    private suspend fun openNote(vararg notes: Pair<String, String>): List<Long> {
        val (folder, entities) = app.folder("Folder", *notes)
        app.ui { app.clickNote(folder, entities[0]) }
        app.waitForEditorText(entities[0].content)
        app.settle()
        return entities.map { it.id }
    }

    // ---- THE BUTTONS ----

    private fun toolbarButton(label: StringResource) =
        app.editorViewModel.editorUiState.toolbarItemList.value.single { it.labelResourceId == label }

    private fun clickUndo() = app.ui { toolbarButton(Res.string.toolbar_undo).action!!() }
    private fun clickRedo() = app.ui { toolbarButton(Res.string.toolbar_redo).action!!() }

    private suspend fun waitForButtons(canUndo: Boolean, canRedo: Boolean) {
        app.waitUntil("Undo is ${if (canUndo) "on" else "off"} and Redo ${if (canRedo) "on" else "off"}") {
            toolbarButton(Res.string.toolbar_undo).isEnabled == canUndo &&
                toolbarButton(Res.string.toolbar_redo).isEnabled == canRedo
        }
    }

    @Test
    fun theButtonsAreOnOnlyWithAStepToGoTo() = runBlocking {
        val notes = openNote("One" to "alpha", "Two" to "beta")
        waitForButtons(canUndo = false, canRedo = false)

        app.type("alpha, edited")
        waitForButtons(canUndo = true, canRedo = false)

        clickUndo()
        app.waitForEditorText("alpha")
        waitForButtons(canUndo = false, canRedo = true)

        clickRedo()
        app.waitForEditorText("alpha, edited")
        waitForButtons(canUndo = true, canRedo = false)

        app.ui { app.clickTab(1) }
        app.waitForEditorText("beta")
        waitForButtons(canUndo = false, canRedo = false)
        app.waitForDatabaseText(notes[0], "alpha, edited")
    }

    private val tasks get() = app.renderedItems.filterIsInstance<CompositionItem.ItemList>().flatMap { it.uiState.items }

    @Test
    fun aBoxTickedInThePaneIsAStepOfItsOwn() = runBlocking {
        val notes = openNote("Note" to "- [ ] a")

        app.type("- [ ] ab")
        app.waitUntil("the pane shows the item 'ab'") { tasks.singleOrNull()?.text?.text == "ab" }
        app.ui { tasks.single().onCheckedChange(true) }
        app.waitForEditorText("- [x] ab")

        clickUndo()
        app.waitForEditorText("- [ ] ab")
        clickUndo()
        app.waitForEditorText("- [ ] a")
        clickRedo()
        app.waitForEditorText("- [ ] ab")
        clickRedo()
        app.waitForEditorText("- [x] ab")
        app.waitForDatabaseText(notes[0], "- [x] ab")
    }

    @Test
    fun aFieldWrittenInThePaneIsOneStep() = runBlocking {
        val notes = openNote("Note" to "::var[Age]{age=42}")
        app.waitUntil("the pane shows the field") { app.openVariable != null }

        app.ui { app.openVariable!!.uiState.onValueChange("4") }
        app.waitForEditorText("::var[Age]{age=4}")
        app.ui { app.openVariable!!.uiState.onValueChange("43") }
        app.waitForEditorText("::var[Age]{age=43}")

        clickUndo()
        app.waitForEditorText("::var[Age]{age=42}")
        waitForButtons(canUndo = false, canRedo = true)
        clickRedo()
        app.waitForEditorText("::var[Age]{age=43}")
        app.waitForDatabaseText(notes[0], "::var[Age]{age=43}")
    }

    // ---- ON THE SCREEN ----

    private fun SemanticsNode.isLabelled(label: String) =
        config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true

    private suspend fun isShownOff(label: StringResource): Boolean {
        val text = getString(label)
        assertNotNull(screen.boundsOf { it.isLabelled(text) }, "No button '$text' on the screen")
        return screen.boundsOf { it.isLabelled(text) && SemanticsProperties.Disabled in it.config } != null
    }

    private suspend fun clickOnScreen(label: StringResource) {
        val text = getString(label)
        screen.clickOn { it.isLabelled(text) }
    }

    // On desktop the click takes the focus from the note, and the field drops its cursor first:
    // what can be redone must outlive that
    @Test
    fun theButtonsOnTheScreenShowWhetherTheyCanBeClickedAndUndoAndRedo() = runBlocking {
        openNote("Note" to "alpha")
        app.waitUntil("Undo and Redo are shown off") { isShownOff(Res.string.toolbar_undo) && isShownOff(Res.string.toolbar_redo) }
        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        waitForTheFieldToHaveTheFocus("alpha")

        screen.typeText(" beta")
        app.waitForEditorText("alpha beta")
        app.waitUntil("Undo is shown on") { !isShownOff(Res.string.toolbar_undo) }
        assertTrue(isShownOff(Res.string.toolbar_redo))

        clickOnScreen(Res.string.toolbar_undo)
        app.waitForEditorText("alpha")
        app.waitUntil("Redo is shown on") { !isShownOff(Res.string.toolbar_redo) }
        assertTrue(isShownOff(Res.string.toolbar_undo))

        clickOnScreen(Res.string.toolbar_redo)
        app.waitForEditorText("alpha beta")
        app.settle()
        assertEquals("alpha beta", app.editorText)
    }

    // The field keeps a history of its own that no key may reach: here it would go back to the
    // text it had when composed, past the step the session goes back to. Had both acted, the
    // field's undo would land as a new edit, and nothing would be left to redo
    @Test
    fun theKeysUndoAndRedoInTheSessionAndNeverInTheField() = runBlocking {
        openNote("Note" to "alpha")
        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        waitForTheFieldToHaveTheFocus("alpha")
        app.type("alpha beta")
        app.type("alpha beta gamma")
        app.settle()

        pressAndWaitFor("alpha beta", Key.Z, withCommandKey = true)
        app.settle()
        assertEquals("alpha beta", app.editorText)
        assertEquals(TextRange("alpha beta".length), app.selection)
        pressAndWaitFor("alpha beta gamma", Key.Z, withCommandKey = true, withShift = true)

        // Ctrl as well, as on Windows, Android and an iPad
        pressAndWaitFor("alpha beta", Key.Z, withControlKey = true)
        pressAndWaitFor("alpha beta gamma", Key.Y, withControlKey = true)
        pressAndWaitFor("alpha beta", Key.Z, withControlKey = true)
        pressAndWaitFor("alpha beta gamma", Key.Z, withControlKey = true, withShift = true)
        pressAndWaitFor("alpha beta", Key.Z, withCommandKey = true)
        pressAndWaitFor("alpha beta gamma", Key.Y, withCommandKey = true)
        app.settle()
        assertEquals("alpha beta gamma", app.editorText)
    }

    // The keys typed in a row are one step, the cursor goes back where they started
    @Test
    fun keysTypedInARowInTheFieldAreUndoneAtOnce() = runBlocking {
        val notes = openNote("Note" to "alpha")
        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        waitForTheFieldToHaveTheFocus("alpha")

        screen.typeText(" beta")
        app.waitForEditorText("alpha beta")
        pressAndWaitFor("alpha", Key.Z, withCommandKey = true)

        app.waitUntil("the field shows the cursor after 'alpha'") { screen.focusedFieldSelection == TextRange(5) }
        app.waitForDatabaseText(notes[0], "alpha")
        app.waitUntil("Redo is shown on") { !isShownOff(Res.string.toolbar_redo) }
    }

    private suspend fun pressAndWaitFor(
        text: String,
        key: Key,
        withCommandKey: Boolean = false,
        withControlKey: Boolean = false,
        withShift: Boolean = false,
    ) {
        screen.pressKey(key, withCommandKey = withCommandKey, withControlKey = withControlKey, withShift = withShift)
        app.waitForEditorText(text)
    }

    private suspend fun waitForTheFieldToHaveTheFocus(text: String) {
        app.waitUntil("the field has the focus, with the cursor after '$text'") {
            screen.focusedFieldSelection == TextRange(text.length)
        }
    }
}
