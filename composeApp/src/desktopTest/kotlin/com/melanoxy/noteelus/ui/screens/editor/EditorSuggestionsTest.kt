package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// The list of choices of the real editor screen, with real keys: the arrows, Enter, Tab, Esc and a
// click, what a choice writes and where it leaves the caret, Annuler, and the keys it leaves alone
class EditorSuggestionsTest {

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

    // The first line is where the keys go, the field below it names budget and bureau
    private val fields = "\n::var[Budget]{budget=80}\n::var[Bureau]{bureau=\"B12\"}"

    // Opens a note whose first line is firstLine, with the caret at its end
    private suspend fun openNote(firstLine: String) {
        val (folder, entities) = app.folder("Folder", "Note" to firstLine + fields)
        app.ui { app.clickNote(folder, entities[0]) }
        app.waitForEditorText(entities[0].content)
        app.settle()
        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        app.waitUntil("the field has the focus after '$firstLine'") { screen.focusedFieldSelection == TextRange(firstLine.length) }
    }

    private val shownLabels get() = screen.popupTexts.map { it.first }

    private suspend fun waitForTheList(vararg labels: String) {
        app.waitUntil("the list shows ${labels.toList()}, it shows $shownLabels") { labels.all { it in shownLabels } }
        // The menu opens with an animation, which the scene's clock moves to its end
        screen.clockMillis += 1_000
        app.settle()
    }

    private suspend fun waitForNoList() {
        app.waitUntil("no list shows, it shows $shownLabels") { screen.popupCount == 0 }
    }

    private suspend fun waitForText(firstLine: String, caret: Int) {
        app.waitForEditorText(firstLine + fields)
        app.waitUntil("the caret is at $caret, it is at ${app.selection}") { app.selection == TextRange(caret) }
        // The field shows it too before the next key, which it types into what it shows
        app.waitUntil("the field shows it") { screen.focusedFieldText == firstLine + fields && screen.focusedFieldSelection == TextRange(caret) }
    }

    @Test
    fun enterTakesTheLitChoiceAndAnnulerTakesItBack() = runBlocking {
        openNote("Reste ")
        screen.typeText("\${bu")
        waitForTheList("budget", "bureau")

        screen.pressKey(Key.Enter)
        waitForText("Reste \${budget", 14)
        waitForNoList()

        screen.pressKey(Key.Z, withCommandKey = true)
        waitForText("Reste \${bu", 10)
    }

    @Test
    fun aChoiceOfOneLetterIsAStepOfItsOwnToo() = runBlocking {
        // budge to budget is one letter, as a key: it still does not join the keys typed before it
        openNote("Reste ")
        screen.typeText("\${budge")
        waitForTheList("budget")
        screen.pressKey(Key.Enter)
        waitForText("Reste \${budget", 14)
        screen.pressKey(Key.Z, withCommandKey = true)
        waitForText("Reste \${budge", 13)
    }

    @Test
    fun escReopensOnceTheCaretHasLeftTheTrigger() = runBlocking {
        openNote("Reste ")
        screen.typeText("\${b")
        waitForTheList("budget", "bureau")
        screen.pressKey(Key.Escape)
        waitForNoList()
        repeat(3) { screen.pressKey(Key.DirectionLeft); app.settle() }
        app.waitUntil("the caret left the trigger, it is at ${app.selection}") { app.selection == TextRange(6) }
        app.settle()
        repeat(3) { screen.pressKey(Key.DirectionRight); app.settle() }
        app.waitUntil("the caret is back, it is at ${app.selection}") { app.selection == TextRange(9) }
        waitForTheList("budget", "bureau")
    }

    @Test
    fun aLineScrolledAwayHidesTheListAndLeavesItsKeysToTheNote() = runBlocking {
        val text = "Reste $fields\n" + (1..80).joinToString("\n") { "Ligne $it" }
        val (folder, entities) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, entities[0]) }
        app.waitForEditorText(text)
        app.settle()
        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        app.waitUntil("the field has the focus") { screen.focusedFieldSelection == TextRange(6) }
        screen.typeText("\${bu")
        waitForTheList("budget", "bureau")

        // The scroll goes as an animation does: the clock takes it to its end
        val field = { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.EditableText) != null }
        val top = screen.fullBoundsOf(field)!!.top
        app.settle()
        screen.scrollBy(field, 600f)
        app.settle()
        screen.clockMillis += 5_000
        app.settle()
        app.waitUntil("the editor scrolled") { screen.fullBoundsOf(field)!!.top < top - 500f }
        waitForNoList()
        screen.pressKey(Key.Enter)
        app.waitForEditorText(text.replaceFirst("Reste ", "Reste \${bu\n"))
    }

    @Test
    fun theArrowsMoveTheLitChoiceAndTabTakesIt() = runBlocking {
        openNote("Reste ")
        screen.typeText("\${bu")
        waitForTheList("budget", "bureau")

        screen.pressKey(Key.DirectionDown)
        screen.pressKey(Key.Tab)
        waitForText("Reste \${bureau", 14)

        // Up from the first goes round to the last
        screen.typeText(" + ")
        app.settle()
        screen.typeText("bu")
        waitForTheList("budget", "bureau")
        screen.pressKey(Key.DirectionUp)
        screen.pressKey(Key.Enter)
        waitForText("Reste \${bureau + bureau", 23)
    }

    @Test
    fun aFunctionLeavesTheCaretBetweenItsParentheses() = runBlocking {
        openNote("Reste ")
        screen.typeText("\${su")
        waitForTheList("sum")
        screen.pressKey(Key.Enter)
        waitForText("Reste \${sum()", 12)
        // Inside, the names of the note are offered, none lit yet
        waitForTheList("budget", "bureau")
    }

    @Test
    fun aClickTakesAChoice() = runBlocking {
        openNote("Reste ")
        screen.typeText("\${bu")
        waitForTheList("budget", "bureau")
        screen.clickOn { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "bureau" } == true }
        waitForText("Reste \${bureau", 14)
    }

    @Test
    fun aClickElsewhereInTheNoteMovesTheCaretAndClosesTheList() = runBlocking {
        openNote("Reste ")
        screen.typeText("\${bu")
        waitForTheList("budget", "bureau")
        // The second line, at its end
        screen.clickAt(EDITOR_FIRST_LINE_X + 200f, EDITOR_FIRST_LINE_Y + 17f)
        app.waitUntil("the caret is on the second line, it is at ${app.selection}") { app.selection.start > "Reste \${bu".length }
        waitForNoList()
    }

    @Test
    fun escClosesTheListUntilTheCaretLeavesIt() = runBlocking {
        openNote("Reste ")
        screen.typeText("\${b")
        waitForTheList("budget", "bureau")
        screen.pressKey(Key.Escape)
        waitForNoList()
        screen.typeText("u")
        app.waitForEditorText("Reste \${bu$fields")
        app.settle()
        assertEquals(0, screen.popupCount)
        // Enter, the list closed, is a new line
        screen.pressKey(Key.Enter)
        app.waitForEditorText("Reste \${bu\n$fields")
    }

    @Test
    fun withNothingLitEnterAndTabGoToTheNote() = runBlocking {
        openNote("Reste ")
        screen.typeText("\${")
        waitForTheList("budget", "bureau")
        screen.pressKey(Key.Enter)
        app.waitForEditorText("Reste \${\n$fields")
    }

    @Test
    fun proseOpensNothingAndKeepsItsKeys() = runBlocking {
        openNote("À 10:30, payé 5 $ ")
        screen.typeText("Voici : la liste")
        app.waitForEditorText("À 10:30, payé 5 $ Voici : la liste$fields")
        app.settle()
        assertEquals(0, screen.popupCount)
        screen.pressKey(Key.Tab)
        app.waitForEditorText("À 10:30, payé 5 $ Voici : la liste\t$fields")
        screen.pressKey(Key.Enter)
        app.waitForEditorText("À 10:30, payé 5 $ Voici : la liste\t\n$fields")
        screen.pressKey(Key.Escape)
        app.settle()
        assertEquals(0, screen.popupCount)
    }
}
