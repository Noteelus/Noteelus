package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

// Guards arrow entry from adjacent text into a table by caret x, stepping between rows inside the
// table, leaving at its first/last row, skipping tables behind another block, and keeping
// Left/Right/Backspace/Delete jumping over tables.
class PaneArrowIntoTableTest {

    private val app = EditorTestApp()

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

    private val note = "Avant\n\n| a | bbbbbbbb | c |\n|---|---|---|\n| 1 | 2 | 3 |\n| 4 | 5 | 6 |\n\nAprès"
    private val field get() = scene.focusedFieldText
    private var notes = 0

    private suspend fun openNote(text: String = note) {
        val (folder, opened) = app.folder("Folder ${notes++}", "Note" to text)
        app.ui { app.clickNote(folder, opened[0]) }
        app.waitForEditorText(text)
        settled()
    }

    private suspend fun drawn(text: String) =
        app.waitUntil("'$text' is drawn") { scene.renderFrame(); scene.texts.any { it.first == text } }

    private fun boundsOf(text: String): Rect {
        scene.renderFrame()
        return scene.texts.first { it.first == text }.second
    }

    private suspend fun settled() = repeat(3) { scene.renderFrame(); app.settle() }

    private suspend fun focusText(text: String, atEnd: Boolean) {
        drawn(text)
        settled()
        val bounds = boundsOf(text)
        val x = if (atEnd) bounds.right - 1f else bounds.left + 1f
        val expectedCaret = if (atEnd) text.length else 0
        scene.clickAt(x, bounds.center.y)
        app.waitUntil("'$text' has focus at ${if (atEnd) "end" else "start"}") {
            scene.renderFrame()
            field == text && scene.focusedFieldSelection == TextRange(expectedCaret)
        }
        settled()
    }

    private suspend fun awaitFocusedCell(expectedText: String) {
        app.waitUntil("cell '$expectedText' has focus at end, got '$field' ${scene.focusedFieldSelection}") {
            scene.renderFrame()
            field == expectedText && scene.focusedFieldSelection == TextRange(expectedText.length)
        }
        settled()
    }

    private fun undoKey() = scene.pressKey(Key.Z, withCommandKey = true)

    // Down from the start vs end of « Avant » enters the table's header row in the column under the
    // caret's x, with the caret at the end of that cell's text.
    @Test
    fun downFromAboveEntersFirstRowAtCaretX() = runBlocking {
        openNote()

        // Start of « Avant » sits over the first column « a ».
        focusText("Avant", atEnd = false)
        scene.pressKey(Key.DirectionDown)
        awaitFocusedCell("a")
        val firstColumnCell = field

        scene.typeText("x")
        app.waitForEditorText(note.replace("| a |", "| ax |"))
        settled()
        undoKey()
        app.waitForEditorText(note)
        settled()

        // End of « Avant » reaches past column 0 into column 1 (« bbbbbbbb »).
        focusText("Avant", atEnd = true)
        scene.pressKey(Key.DirectionDown)
        awaitFocusedCell("bbbbbbbb")
        val endColumnCell = field
        assertNotEquals(firstColumnCell, endColumnCell)

        scene.typeText("x")
        app.waitForEditorText(note.replace("| bbbbbbbb |", "| bbbbbbbbx |"))
        settled()
        undoKey()
        app.waitForEditorText(note)
    }

    // Up from « Après » enters the table's last row in the column matching the caret's x.
    @Test
    fun upFromUnderEntersLastRowAtCaretX() = runBlocking {
        openNote()

        focusText("Après", atEnd = false)
        scene.pressKey(Key.DirectionUp)
        awaitFocusedCell("4")

        scene.typeText("x")
        app.waitForEditorText(note.replace("| 4 |", "| 4x |"))
        settled()
        undoKey()
        app.waitForEditorText(note)
        settled()

        focusText("Après", atEnd = true)
        scene.pressKey(Key.DirectionUp)
        awaitFocusedCell("5")

        scene.typeText("x")
        app.waitForEditorText(note.replace("| 5 |", "| 5x |"))
        settled()
        undoKey()
        app.waitForEditorText(note)
    }

    // Inside a table, Up and Down move row by row and leave at the top or bottom row to the
    // adjacent text at the right end.
    @Test
    fun arrowsStepThroughTableRowsAndLeaveToAdjacentText() = runBlocking {
        openNote()

        focusText("Avant", atEnd = true)
        scene.pressKey(Key.DirectionDown)
        awaitFocusedCell("bbbbbbbb")

        scene.pressKey(Key.DirectionDown)
        awaitFocusedCell("2")

        scene.pressKey(Key.DirectionDown)
        awaitFocusedCell("5")

        scene.pressKey(Key.DirectionDown)
        app.waitUntil("Down on last row leaves to start of 'Après', got '$field'") {
            scene.renderFrame()
            field == "Après" && scene.focusedFieldSelection == TextRange(0)
        }
        settled()
        scene.typeText("x")
        app.waitForEditorText(note.replace("\n\nAprès", "\n\nxAprès"))
        settled()
        undoKey()
        app.waitForEditorText(note)
        app.waitUntil("'Après' keeps focus after undo, got '$field'") { scene.renderFrame(); field == "Après" }
        settled()

        scene.selectInFocusedField("Après".length, "Après".length)
        settled()
        scene.pressKey(Key.DirectionUp)
        awaitFocusedCell("5")

        scene.pressKey(Key.DirectionUp)
        awaitFocusedCell("2")

        scene.pressKey(Key.DirectionUp)
        awaitFocusedCell("bbbbbbbb")

        scene.pressKey(Key.DirectionUp)
        app.waitUntil("Up on first row leaves to end of 'Avant', got '$field'") {
            scene.renderFrame()
            field == "Avant" && scene.focusedFieldSelection == TextRange("Avant".length)
        }
        settled()
        scene.typeText("x")
        app.waitForEditorText(note.replace("Avant\n\n", "Avantx\n\n"))
        settled()
        undoKey()
        app.waitForEditorText(note)
    }

    // With another block between the text and the table (such as an absent picture), Down goes to
    // the nearest text rather than entering the table.
    @Test
    fun pictureBetweenTextAndTableKeepsJumpingToNearestText() = runBlocking {
        val withPictureAbove = "Avant\n\n![a](absent.png)\n\n| a | bbbbbbbb | c |\n|---|---|---|\n| 1 | 2 | 3 |\n| 4 | 5 | 6 |\n\nAprès"
        openNote(withPictureAbove)

        focusText("Avant", atEnd = true)
        scene.pressKey(Key.DirectionDown)
        app.waitUntil("Down skips picture and table to 'Après', got '$field'") {
            scene.renderFrame()
            field == "Après" && scene.focusedFieldSelection == TextRange(0)
        }
        assertEquals(withPictureAbove, app.editorText)

        val withPictureBelow = "Avant\n\n| a | bbbbbbbb | c |\n|---|---|---|\n| 1 | 2 | 3 |\n| 4 | 5 | 6 |\n\n![a](absent.png)\n\nAprès"
        openNote(withPictureBelow)

        focusText("Après", atEnd = false)
        scene.pressKey(Key.DirectionUp)
        app.waitUntil("Up skips picture and table to 'Avant', got '$field'") {
            scene.renderFrame()
            field == "Avant" && scene.focusedFieldSelection == TextRange("Avant".length)
        }
        assertEquals(withPictureBelow, app.editorText)
    }

    // Left, Right, Backspace and Delete at a text's edge keep jumping over a neighbouring table to
    // the next text rather than entering the table.
    @Test
    fun horizontalArrowsAndDeletesSkipTable() = runBlocking {
        openNote()

        focusText("Avant", atEnd = true)
        scene.pressKey(Key.DirectionRight)
        app.waitUntil("Right at end of 'Avant' skips table to 'Après'") {
            scene.renderFrame()
            field == "Après" && scene.focusedFieldSelection == TextRange(0)
        }

        scene.pressKey(Key.DirectionLeft)
        app.waitUntil("Left at start of 'Après' skips table to 'Avant'") {
            scene.renderFrame()
            field == "Avant" && scene.focusedFieldSelection == TextRange("Avant".length)
        }

        scene.pressKey(Key.Delete)
        app.waitUntil("Delete at end of 'Avant' skips table to 'Après'") {
            scene.renderFrame()
            field == "Après" && scene.focusedFieldSelection == TextRange(0)
        }

        scene.pressKey(Key.Backspace)
        app.waitUntil("Backspace at start of 'Après' skips table to 'Avant'") {
            scene.renderFrame()
            field == "Avant" && scene.focusedFieldSelection == TextRange("Avant".length)
        }
        assertEquals(note, app.editorText)
    }
}
