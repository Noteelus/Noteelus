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
import com.melanoxy.noteelus.data.local.domain.model.KeyShortcut
import com.melanoxy.noteelus.ui.components.items.noteeTab.AdditionalTabAction
import com.melanoxy.noteelus.ui.screens.composition.CompositionScreen
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val LINE_COUNT = 100

// The find bar of the real editor screen, with real keys typed in it, on a note longer than
// the screen
class FindBarTest {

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

    // 'target' on line 40, 'targets' on line 90, far below the screen
    private val longNote = (1..LINE_COUNT).joinToString("\n") { line ->
        when (line) {
            40 -> "a target here"
            90 -> "the targets end"
            else -> "line $line"
        }
    }

    @AfterTest
    fun closeApp() {
        screen.close()
        app.close()
    }

    private val isTheNote: (SemanticsNode) -> Boolean = {
        it.config.getOrNull(SemanticsProperties.EditableText)?.text == longNote
    }

    // Whether the whole line is inside the part of the editor on the screen
    private fun isLineShown(line: Int): Boolean {
        val shown = checkNotNull(screen.boundsOf(isTheNote)) { "The note is not on the screen" }
        val whole = checkNotNull(screen.fullBoundsOf(isTheNote))
        val lineHeight = whole.height / LINE_COUNT
        val top = whole.top + (line - 1) * lineHeight
        return top >= shown.top && top + lineHeight <= shown.bottom
    }

    // The bar has the focus, with the cursor after the query typed in it
    private fun assertTheBarHasTheFocus(query: String) {
        assertEquals(TextRange(query.length), screen.focusedFieldSelection)
        val bar = screen.boundsOf { it.config.getOrNull(SemanticsProperties.EditableText)?.text == query }
        assertEquals(bar, screen.focusedBounds)
    }

    // The scene's clock stands still: it is moved on once the animations have started
    private suspend fun showTheAnimationsToTheEnd() {
        app.settle()
        screen.clockMillis += 5_000
        app.settle()
    }

    private suspend fun openTheLongNote() {
        val (folder, notes) = app.folder("Folder", "Long" to longNote)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(longNote)
        app.settle()
    }

    // A key at a time, each one shown before the next, as the user types
    private suspend fun typeInTheBar(text: String) {
        text.forEach { char ->
            val query = app.searchQuery + char
            screen.typeText(char.toString())
            app.waitUntil("the query is '$query', it is '${app.searchQuery}'") { app.searchQuery == query }
            app.settle()
        }
    }

    private suspend fun waitForCounter(counter: String) {
        app.waitUntil("the counter shows '$counter', it shows '${app.searchCounter}'") {
            app.searchCounter == counter
        }
    }

    // As soon as it matches, the match is the one shown, and the note scrolls to it. The keys
    // still go to the bar: each one searches again
    @Test
    fun aQueryTypedInTheBarScrollsToItsMatchAndKeepsTheFocus() = runBlocking {
        openTheLongNote()
        assertFalse(isLineShown(40))

        app.ui { app.editorViewModel.onKeyShortcutPressed(KeyShortcut.FIND) }
        showTheAnimationsToTheEnd()
        typeInTheBar("target")
        waitForCounter("1/2")
        showTheAnimationsToTheEnd()

        assertTheBarHasTheFocus("target")
        assertTrue(isLineShown(40), "The match on line 40 is not on the screen")

        typeInTheBar("s")
        waitForCounter("1/1")
        showTheAnimationsToTheEnd()

        assertTheBarHasTheFocus("targets")
        assertTrue(isLineShown(90), "The match on line 90 is not on the screen")
    }

    // The user is in the note, past the first match, and opens the bar with Cmd+F: the search
    // starts where the cursor was left
    @Test
    fun aQueryStartsWhereTheUserLeftTheCursor() = runBlocking {
        openTheLongNote()
        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        app.waitUntil("the note has the focus") { screen.focusedFieldSelection == TextRange("line 1".length) }
        val line50 = longNote.indexOf("line 50")
        app.select(TextRange(line50))
        app.waitUntil("the cursor is on line 50") { screen.focusedFieldSelection == TextRange(line50) }

        screen.pressKey(Key.F, withCommandKey = true)
        showTheAnimationsToTheEnd()
        typeInTheBar("target")
        waitForCounter("2/2")
        showTheAnimationsToTheEnd()

        assertTheBarHasTheFocus("target")
        val line90 = longNote.indexOf("targets")
        assertEquals(TextRange(line90, line90 + "target".length), app.selection)
        assertTrue(isLineShown(90), "The match on line 90 is not on the screen")
    }

    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        app.settle()
    }

    @Test
    fun aQueryWithFindShortcutStartsFromTheStartOfASelection() = runBlocking {
        openNote("chat chat chat")
        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        app.waitUntil("the note has the focus") { screen.focusedFieldSelection != null }
        val secondChat = TextRange(5, 9)
        app.select(secondChat)
        app.waitUntil("the second chat is selected") { screen.focusedFieldSelection == secondChat }

        screen.pressKey(Key.F, withCommandKey = true)
        showTheAnimationsToTheEnd()
        assertTheBarHasTheFocus("")

        typeInTheBar("chat")
        waitForCounter("2/3")
        showTheAnimationsToTheEnd()

        assertTheBarHasTheFocus("chat")
        assertEquals(secondChat, app.selection)
    }

    @Test
    fun aQueryWithSearchButtonStartsFromTheStartOfASelection() = runBlocking {
        openNote("chat chat chat")
        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        app.waitUntil("the note has the focus") { screen.focusedFieldSelection != null }
        val secondChat = TextRange(5, 9)
        app.select(secondChat)
        app.waitUntil("the second chat is selected") { screen.focusedFieldSelection == secondChat }

        app.ui {
            app.editorViewModel.editorUiState.noteeTabUiState.onAdditionalTabAction(
                AdditionalTabAction.OnToggleSearchBarForEditorClicked
            )
        }
        showTheAnimationsToTheEnd()
        assertTheBarHasTheFocus("")

        typeInTheBar("chat")
        waitForCounter("2/3")
        showTheAnimationsToTheEnd()

        assertTheBarHasTheFocus("chat")
        assertEquals(secondChat, app.selection)
    }

    @Test
    fun cmdFWorksInPrettyViewAndScrollsToItsMatch() = runBlocking {
        val blocksNote = (1..60).joinToString("\n\n") { index ->
            when (index) {
                35 -> "a target here"
                55 -> ":::details[Cache]\nthe targets end\n:::"
                else -> "block $index"
            }
        }
        TestScene {
            CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(800.dp, 600.dp)) {
                NoteeTheme {
                    CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
                }
            }
        }.use { pane ->
            openNote(blocksNote)
            app.waitUntil("the pane shows the first block") { pane.texts.any { it.first == "block 1" } }
            app.settle()
            assertFalse(pane.texts.any { it.first == "a target here" })

            pane.pressKey(Key.F, withCommandKey = true)
            app.settle()
            pane.clockMillis += 5_000
            app.settle()
            assertEquals(TextRange(0), pane.focusedFieldSelection)

            "target".forEach { char ->
                val query = app.searchQuery + char
                pane.typeText(char.toString())
                app.waitUntil("the query is '$query'") { app.searchQuery == query }
                app.settle()
            }
            waitForCounter("1/2")
            pane.clockMillis += 5_000
            app.settle()

            assertEquals(TextRange("target".length), pane.focusedFieldSelection)
            assertTrue(pane.texts.any { it.first == "a target here" }, "The first match in Pretty view is not on the screen")

            pane.typeText("s")
            waitForCounter("1/1")
            pane.clockMillis += 5_000
            app.settle()

            assertEquals(TextRange("targets".length), pane.focusedFieldSelection)
            assertTrue(pane.texts.any { it.first == "the targets end" }, "The match inside the closed details section is not shown")

            pane.pressKey(Key.F, withCommandKey = true)
            app.settle()
            pane.clockMillis += 5_000
            app.settle()
            assertFalse(app.editorViewModel.editorUiState.searchBarEditorUiState.isSearchBarEditorVisible.value)
        }
    }

    @Test
    fun cmdFInPrettyViewStartsWhereTheUserLeftTheCursorInAParagraph() = runBlocking {
        val text = "chat un\n\nchat deux\n\nchat trois"
        TestScene {
            CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(800.dp, 600.dp)) {
                NoteeTheme {
                    CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
                }
            }
        }.use { pane ->
            openNote(text)
            app.waitUntil("the pane shows the second paragraph") { pane.texts.any { it.first == "chat deux" } }
            app.settle()

            val second = pane.texts.first { it.first == "chat deux" }.second
            pane.clickAt(second.left + 2f, second.center.y)
            app.waitUntil("the second paragraph has the focus") {
                pane.renderFrame()
                pane.focusedFieldText == "chat deux"
            }

            pane.pressKey(Key.F, withCommandKey = true)
            app.settle()
            pane.clockMillis += 5_000
            app.settle()

            "chat".forEach { char ->
                val query = app.searchQuery + char
                pane.typeText(char.toString())
                app.waitUntil("the query is '$query'") { app.searchQuery == query }
                app.settle()
            }
            waitForCounter("2/3")
            val expectedStart = text.indexOf("chat deux")
            assertEquals(TextRange(expectedStart, expectedStart + 4), app.selection)
        }
    }
}
