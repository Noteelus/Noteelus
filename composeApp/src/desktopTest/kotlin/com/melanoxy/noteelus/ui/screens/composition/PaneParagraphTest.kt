package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.AnnotatedString
import com.melanoxy.noteelus.core.notee.NoteeShownValue
import com.melanoxy.noteelus.core.notee.noteeSharedBlocksOf
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.feature.editor.composition.NoteeParagraphWriter
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.feature.pane.NoteePaneBlock
import com.melanoxy.noteelus.feature.pane.NoteeShownWritten
import com.melanoxy.noteelus.feature.pane.typed
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_menu_edit_in_editor
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// A paragraph typed in in the rendered pane, in its laid-out look (docs/design/pane-editable.md)
class PaneParagraphTest {

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession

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
    }

    // A field holding the budget, so that $budget shows 80
    private val budget = "::var[Budget]{budget=80}"

    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
    }

    private val paragraphs get() = app.renderedItems.filterIsInstance<CompositionItem.Text>()

    // What the paragraph with the focus shows
    private val field get() = scene.focusedFieldText

    // A click just after the end of the last line of the paragraph that shows this
    private suspend fun clickAtTheEndOf(shown: String) {
        app.waitUntil("'$shown' is drawn") { scene.texts.any { it.first == shown } }
        val bounds = scene.texts.first { it.first == shown }.second
        scene.clickAt(bounds.right - 2, bounds.bottom - 4)
        waitForField(shown)
        app.waitUntil("the caret is at the end of '$shown'") { scene.focusedFieldSelection == TextRange(shown.length) }
    }

    private suspend fun waitForField(text: String) {
        app.waitUntil("the paragraph with the focus shows '$text', it shows '$field'") { field == text }
    }

    private fun left(times: Int = 1) = repeat(times) { scene.pressKey(Key.DirectionLeft); scene.renderFrame() }

    // ---- THE DESIGN'S EXAMPLES ----

    @Test
    fun e1TextTypedAtTheEndIsWrittenThereAndTheValueStaysAName() = runBlocking {
        openNote("$budget\n\nSur \$budget €, il reste")
        clickAtTheEndOf("Sur 80 €, il reste")
        scene.typeText(" encore")
        app.waitForEditorText("$budget\n\nSur \$budget €, il reste encore")
        waitForField("Sur 80 €, il reste encore")
    }

    @Test
    fun e2TypedTextTakesTheStyleOfTheCharacterBeforeIt() = runBlocking {
        openNote("avant **midi**")
        clickAtTheEndOf("avant midi")
        scene.typeText("!")
        app.waitForEditorText("avant **midi!**")
    }

    @Test
    fun e3AStyleLeftEmptyLosesItsMarks() = runBlocking {
        openNote("a **b** c")
        clickAtTheEndOf("a b c")
        left(2)
        scene.pressKey(Key.Backspace)
        app.waitForEditorText("a  c")
        waitForField("a  c")
    }

    @Test
    fun e4TheCaretStepsOverAValueAndABackspaceTakesItWhole() = runBlocking {
        openNote("$budget\n\nSur \$budget €")
        clickAtTheEndOf("Sur 80 €")
        left(2)
        assertEquals(TextRange(6), scene.focusedFieldSelection)
        // One key to the left goes over « 80 »
        left()
        assertEquals(TextRange(4), scene.focusedFieldSelection)
        scene.pressKey(Key.DirectionRight)
        scene.renderFrame()
        app.waitUntil("the caret is after « 80 »") { scene.focusedFieldSelection == TextRange(6) }
        scene.pressKey(Key.Backspace)
        app.waitForEditorText("$budget\n\nSur  €")
        waitForField("Sur  €")
    }

    @Test
    fun e5ATypedListMarkStaysAParagraphOpenedBelowTheLastBlock() = runBlocking {
        openNote("# Courses")
        app.waitUntil("the title is drawn") { scene.texts.any { it.first == "Courses" } }
        // Below the last block: an empty paragraph, and nothing written yet
        scene.clickAt(400f, 500f)
        app.waitUntil("an empty paragraph has the focus") { field == "" }
        app.settle()
        assertEquals("# Courses", app.editorText)

        scene.typeText("- à voir")
        app.waitForEditorText("# Courses\n\n\\- à voir")
        waitForField("- à voir")
        assertEquals(TextRange(8), scene.focusedFieldSelection)
        // The paragraph the parse reads keeps the item, its focus and its caret
        app.waitUntil("the pane reads the new paragraph") { paragraphs.size == 1 }
        scene.typeText("!")
        // Still the burst that wrote the mark: its punctuation is all escaped
        app.waitForEditorText("# Courses\n\n\\- à voir\\!")
    }

    @Test
    fun anEmptyParagraphLeftWithoutAKeyWritesNothing() = runBlocking {
        openNote("abc")
        app.waitUntil("the paragraph is drawn") { scene.texts.any { it.first == "abc" } }
        scene.clickAt(400f, 500f)
        app.waitUntil("an empty paragraph has the focus") { field == "" }
        clickAtTheEndOf("abc")
        app.settle()
        assertEquals("abc", app.editorText)
        assertEquals(1, scene.textFields.size)
        assertEquals("abc", field)
    }

    @Test
    fun e6ATypedNameShowsAsTypedAndIsWrittenEscaped() = runBlocking {
        openNote("$budget\n\nPrix")
        clickAtTheEndOf("Prix")
        scene.typeText(" \$budget")
        app.waitForEditorText("$budget\n\nPrix \\\$budget")
        waitForField("Prix \$budget")
        // A new burst, once the caret moved: a $ that is already text is written as typed
        left()
        scene.pressKey(Key.DirectionRight)
        scene.renderFrame()
        scene.typeText(" 5 \$")
        app.waitForEditorText("$budget\n\nPrix \\\$budget 5 \$")
    }

    @Test
    fun e7TypedStarsMakeNoBold() = runBlocking {
        openNote("x")
        clickAtTheEndOf("x")
        scene.typeText(" *a*")
        app.waitForEditorText("x \\*a\\*")
        waitForField("x *a*")
    }

    @Test
    fun e8AKeyThatWouldReadAnotherNameIsRefusedAndTheTextStays() = runBlocking {
        // A $ typed on its own is text; a b typed after it, in another change, would make it a name
        openNote("$budget\n\n\$")
        clickAtTheEndOf("\$")
        scene.typeText("b")
        scene.renderFrame()
        app.settle()
        assertEquals("$budget\n\n\$", app.editorText)
        assertEquals("\$", field)
        assertEquals(TextRange(1), scene.focusedFieldSelection)

        // A new burst after the refusal
        scene.typeText(" €")
        app.waitForEditorText("$budget\n\n\$ €")
    }

    @Test
    fun anEmptiedParagraphKeepsTheFocusAndItsPlace() = runBlocking {
        openNote("a\n\nb\n\nc")
        clickAtTheEndOf("b")
        scene.pressKey(Key.DirectionLeft, withShift = true)
        scene.renderFrame()
        scene.pressKey(Key.Backspace)
        app.waitForEditorText("a\n\n\n\nc")
        // Three blank lines: the usual gap and two empty lines, the emptied paragraph the first (4.2)
        app.waitUntil("the pane reads the emptied note") { paragraphs.map { it.text.text } == listOf("a", "", "", "c") }
        scene.renderFrame()
        assertEquals("", field)
        assertEquals(listOf("a", "c"), scene.texts.map { it.first }.filter { it == "a" || it == "c" })

        scene.typeText("x")
        app.waitForEditorText("a\n\nx\n\nc")
    }

    // ---- ENTER ----

    @Test
    fun enterWritesOneLineEndAndOnAnEmptyLastLineStartsANewParagraph() = runBlocking {
        openNote("# T\n\na")
        clickAtTheEndOf("a")
        scene.pressKey(Key.Enter)
        app.waitForEditorText("# T\n\na\n")
        scene.typeText("b")
        app.waitForEditorText("# T\n\na\nb")
        scene.pressKey(Key.Enter)
        scene.pressKey(Key.Enter)
        app.waitForEditorText("# T\n\na\nb\n\n")
        scene.typeText("c")
        app.waitForEditorText("# T\n\na\nb\n\nc")
        // One paragraph field holds both while it has the focus
        waitForField("a\nb\n\nc")
        assertEquals(1, scene.textFields.size)
    }

    @Test
    fun aTypedLineEndIsTheNotesOwn() = runBlocking {
        openNote("# T\r\n\r\na")
        clickAtTheEndOf("a")
        scene.pressKey(Key.Enter)
        scene.typeText("b")
        app.waitForEditorText("# T\r\n\r\na\r\nb")
    }

    // ---- UNDO ----

    @Test
    fun aBurstIsOneStepAndCmdZBringsBackTheExactBytes() = runBlocking {
        val note = "$budget\r\n\r\nSur \$budget €\r\n\r\n# Fin"
        openNote(note)
        clickAtTheEndOf("Sur 80 €")
        scene.typeText(" \$x")
        val typed = "$budget\r\n\r\nSur \$budget € \\\$x\r\n\r\n# Fin"
        app.waitForEditorText(typed)

        scene.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(note)
        waitForField("Sur 80 €")

        scene.pressKey(Key.Z, withCommandKey = true, withShift = true)
        app.waitForEditorText(typed)
        waitForField("Sur 80 € \$x")
    }

    @Test
    fun theToolbarsAnnulerShowsTheNotesTextInTheParagraph() = runBlocking {
        openNote("abc")
        clickAtTheEndOf("abc")
        scene.typeText("d")
        app.waitForEditorText("abcd")
        waitForField("abcd")
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText("abc")
        waitForField("abc")
        // A key before the pane has read the undone note is not written over it, as in a cell
        app.waitUntil("the pane reads the undone note") { paragraphs.single().text.text == "abc" }
        scene.renderFrame()
        scene.typeText("e")
        app.waitForEditorText("abce")
    }

    // ---- CHANGES UNDERNEATH ----

    @Test
    fun aChangeInTheEditorShowsInTheParagraphThatHasTheFocus() = runBlocking {
        openNote("abc")
        clickAtTheEndOf("abc")
        app.type("abc xyz")
        waitForField("abc xyz")
        // The caret stays where it was in the text
        scene.typeText("!")
        app.waitForEditorText("abc! xyz")
    }

    @Test
    fun aParagraphKeepsTheFocusAndItsCaretWhenAParagraphIsWrittenAboveIt() = runBlocking {
        openNote("abc")
        clickAtTheEndOf("abc")
        scene.typeText("d")
        app.waitForEditorText("abcd")
        val keyBefore = paragraphs.single().key

        app.ui { session.edit(app.bufferId) { value -> TextFieldValue("Avant\n\n" + value.text, TextRange.Zero) } }
        app.waitUntil("the pane shows both paragraphs") { paragraphs.size == 2 }
        scene.renderFrame()

        assertEquals(keyBefore, paragraphs[1].key)
        waitForField("abcd")
        assertEquals(TextRange(4), scene.focusedFieldSelection)
        scene.typeText("e")
        app.waitForEditorText("Avant\n\nabcde")
    }

    @Test
    fun aBurstBegunWhenAValueShowedOtherwiseWritesNothing() = runBlocking {
        val note = "$budget\n\nSur \$budget €"
        openNote(note)
        val paragraph = "Sur \$budget €"
        var result: NoteeShownWritten? = null
        // « Sur 80 € » was seen, the budget now shows 1200: an offset in what was seen is elsewhere now
        app.ui {
            result = NoteeParagraphWriter(session).write(
                app.bufferId, NoteePaneBlock(note.indexOf(paragraph), paragraph), paragraph, "Sur 80 €", 8, 8, "!", Any(),
                valueOf = { NoteeShownValue("1200", isChip = false) }, styled = { AnnotatedString(it) }, writing = {},
            )
        }
        assertEquals(NoteeShownWritten.Stale, result)
        assertEquals(note, app.editorText)
    }

    @Test
    fun aKeyInThePaneLeavesTheEditorsCursorOnItsCharacter() = runBlocking {
        openNote("abc def")
        // The editor's cursor after « abc d »
        app.ui { session.edit(app.bufferId) { value -> value.copy(selection = TextRange(5)) } }
        clickAtTheEndOf("abc def")
        left(7)
        scene.typeText("X")
        app.waitForEditorText("Xabc def")
        assertEquals(TextRange(6), session.editorStateFlow.value.textFieldValue.selection)
    }

    // ---- MENUS ----

    // A right click in a paragraph typed in opens the item's menu, with what its caret offers first
    // (the backlog's row R, PaneTextMenuTest), and the paragraph keeps the caret and the keys
    @Test
    fun aRightClickInAParagraphTypedInOpensTheItemsMenuAndKeepsTheCaret() = runBlocking {
        val editInEditor = getString(Res.string.composition_menu_edit_in_editor)
        openNote("abc def")
        app.waitUntil("the paragraph is drawn") { scene.texts.any { it.first == "abc def" } }
        val bounds = scene.texts.first { it.first == "abc def" }.second
        clickAtTheEndOf("abc def")
        scene.rightClickAt(bounds.left + 10, bounds.center.y)
        app.waitUntil("the item's menu is open") { scene.renderFrame(); scene.popupTexts.any { it.first == editInEditor } }
        assertEquals("abc def", field)
    }

    // ---- READ-ONLY ----

    @Test
    fun aParagraphOfANoteOfANewerVersionTakesNoCaret() = runBlocking {
        openNote("::notee{v=99}\nabc")
        app.waitUntil("the paragraph is drawn") { scene.texts.any { it.first == "abc" } }
        assertNull(paragraphs.single().editing)
        val bounds = scene.texts.first { it.first == "abc" }.second
        scene.clickAt(bounds.right - 2, bounds.center.y)
        app.settle()
        assertNull(field)
    }

    @Test
    fun enterAtStartOfFirstOrSecondParagraphNeverDuplicatesOrAddsExtraGap() = runBlocking {
        for ((initial, target, expectedWritten, expectedPrefixAfterUnfocus) in listOf(
            Quad("Hello", "Hello", "\nA\n\nBHello", "A"),
            Quad("First\n\nSecond", "Second", "First\n\n\nA\n\nBSecond", "A"),
        )) {
            openNote(initial)
            app.waitUntil("'$target' is drawn") { scene.texts.any { it.first == target } }
            val bounds = scene.texts.first { it.first == target }.second
            scene.clickAt(bounds.left + 1f, bounds.top + 4f)
            waitForField(target)
            scene.selectInFocusedField(0, 0)
            scene.renderFrame()

            scene.pressKey(Key.Enter)
            scene.typeText("A")
            scene.pressKey(Key.Enter)
            scene.pressKey(Key.Enter)
            scene.typeText("B")
            app.waitForEditorText(expectedWritten)
            app.settle()
            scene.renderFrame()

            assertEquals(1, scene.textFields.size)
            assertEquals("\nA\n\nB$target", field)
            assertEquals(0, scene.texts.count { it.first.contains("B$target") || it.first == target }, "Duplicate text drawn: ${scene.texts}")

            if (initial == "First\n\nSecond") {
                val firstBounds = scene.texts.first { it.first == "First" }.second
                scene.clickAt(firstBounds.right - 1f, firstBounds.center.y)
                waitForField("First")
                app.waitUntil("pane splits into First, empty, A, BSecond") {
                    paragraphs.map { it.text.text } == listOf("First", "", expectedPrefixAfterUnfocus, "BSecond")
                }
            }
        }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    @Test
    fun enterAtStartOfParagraphInsideOpenDetailsSectionNeverDuplicates() = runBlocking {
        openNote(":::details[S]{open}\n\nHello\n\n:::")
        app.waitUntil("'Hello' is drawn") { scene.texts.any { it.first == "Hello" } }
        val bounds = scene.texts.first { it.first == "Hello" }.second
        scene.clickAt(bounds.left + 1f, bounds.top + 4f)
        waitForField("Hello")
        scene.selectInFocusedField(0, 0)
        scene.renderFrame()

        scene.pressKey(Key.Enter)
        app.waitForEditorText(":::details[S]{open}\n\n\nHello\n\n:::")
        app.settle()
        scene.renderFrame()
        assertEquals(1, scene.textFields.size)
        assertEquals("\nHello", field)
        assertEquals(0, scene.texts.count { it.first == "Hello" }, "Duplicate text drawn in details: ${scene.texts}")
    }
}

class PaneParagraphSlowParseTest {

    private val delayMs = java.util.concurrent.atomic.AtomicLong(0L)
    private val app = EditorTestApp(notePaneParser = { text ->
        val pause = delayMs.get()
        if (pause > 0L) Thread.sleep(pause)
        noteeSharedBlocksOf(text)
    })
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
    }

    @Test
    fun fastTypeAndUndoBeforeSlowParseCompletesRevertsFieldCleanly() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "abc")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("abc")
        app.waitUntil("'abc' is drawn") { scene.texts.any { it.first == "abc" } }
        val bounds = scene.texts.first { it.first == "abc" }.second
        scene.clickAt(bounds.right - 2, bounds.bottom - 4)
        app.waitUntil("field shows 'abc'") { scene.focusedFieldText == "abc" }

        delayMs.set(250L)
        scene.typeText("d")
        app.waitForEditorText("abcd")
        app.ui { app.noteRepository.noteEditorSession.undo(app.bufferId!!) }
        app.waitForEditorText("abc")
        delayMs.set(0L)

        app.waitUntil("field reverts to 'abc'") {
            scene.renderFrame()
            scene.focusedFieldText == "abc"
        }
    }
}
