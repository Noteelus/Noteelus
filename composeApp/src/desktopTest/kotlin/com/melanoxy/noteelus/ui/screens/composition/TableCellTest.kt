package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.data.notes.repository.noteRepository.EditKind
import com.melanoxy.noteelus.core.notee.NoteeEdit
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.feature.pane.NoteePaneBlock
import com.melanoxy.noteelus.feature.pane.items.noteeTable.NoteeCellWritten
import com.melanoxy.noteelus.feature.pane.noteePaneBlockOf
import com.melanoxy.noteelus.feature.pane.typed
import com.melanoxy.noteelus.feature.pane.writeIntoBlock
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

// A cell of a table edited in the rendered pane, and the one writer every write of the pane goes through
class TableCellTest {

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

    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
    }

    private val tables get() = app.renderedItems.filterIsInstance<CompositionItem.Table>()

    // The text field of the cell that has the focus: the only field of these notes
    private val field get() = scene.textFields.singleOrNull()?.first

    private suspend fun clickCell(shown: String) {
        app.waitUntil("the cell '$shown' is drawn") { scene.texts.any { it.first == shown } }
        val cell = scene.texts.first { it.first == shown }.second
        scene.clickAt(cell.center.x, cell.center.y)
    }

    private suspend fun waitForField(text: String) {
        app.waitUntil("the cell with the focus shows '$text', it shows '$field'") { field == text }
    }

    // ---- THE CELL ----

    @Test
    fun aCellWithTheFocusShowsItsOwnTextAndWritesWhatIsTyped() = runBlocking {
        openNote("Table: t\n| qté | prix | total |\n|---|---|---|\n| 2 | 3 | =qté * prix |\n| **Total** | | =sum(t.total) |")
        clickCell("6")
        waitForField("=qté * prix")
        // A key moves the focus away: the formula is written nowhere, nor is its value
        scene.pressKey(Key.Tab)
        waitForField("**Total**")
        assertEquals("Table: t\n| qté | prix | total |\n|---|---|---|\n| 2 | 3 | =qté * prix |\n| **Total** | | =sum(t.total) |", app.editorText)

        scene.pressKey(Key.Tab, withShift = true)
        waitForField("=qté * prix")
        scene.pressKey(Key.Tab, withShift = true)
        waitForField("3")
        scene.typeText("5")
        app.waitForEditorText("Table: t\n| qté | prix | total |\n|---|---|---|\n| 2 | 35 | =qté * prix |\n| **Total** | | =sum(t.total) |")
        waitForField("35")

        // Without the focus, a cell shows its value again: Esc in a cell left as it was leaves it
        scene.pressKey(Key.Tab)
        waitForField("=qté * prix")
        scene.pressKey(Key.Escape)
        app.waitUntil("the cells show their values") { field == null && scene.texts.any { it.first == "70" } }
    }

    @Test
    fun tabShiftTabAndEnterMoveBetweenTheCells() = runBlocking {
        openNote("| a | b |\n|---|---|\n| 1 | 2 |\n| 3 | 4 |")
        clickCell("1")
        waitForField("1")
        scene.pressKey(Key.Tab)
        waitForField("2")
        scene.pressKey(Key.Tab)
        waitForField("3")
        scene.pressKey(Key.Tab, withShift = true)
        waitForField("2")
        scene.pressKey(Key.Enter)
        waitForField("4")
        // At an end of the table the focus stays where it is
        scene.pressKey(Key.Tab)
        scene.pressKey(Key.Enter)
        waitForField("4")
        assertEquals("| a | b |\n|---|---|\n| 1 | 2 |\n| 3 | 4 |", app.editorText)
    }

    @Test
    fun escGivesBackTheTextTheCellHadWhenItTookTheFocus() = runBlocking {
        openNote("| a |\n|---|\n| 12 |")
        clickCell("12")
        waitForField("12")
        scene.typeText("34")
        app.waitForEditorText("| a |\n|---|\n| 1234 |")

        scene.pressKey(Key.Escape)

        app.waitForEditorText("| a |\n|---|\n| 12 |")
        waitForField("12")
    }

    @Test
    fun aTypedPipeIsWrittenEscapedAndTheCellShowsIt() = runBlocking {
        openNote("| a | b |\n|---|---|\n| x | y |")
        clickCell("x")
        waitForField("x")
        scene.typeText("|z")

        app.waitForEditorText("| a | b |\n|---|---|\n| x\\|z | y |")
        waitForField("x\\|z")
        assertEquals(TextRange(4), scene.focusedFieldSelection)
    }

    // ---- UNDO ----

    @Test
    fun cmdZAndCmdShiftZInACellGoToTheNoteAndBringBackItsExactBytes() = runBlocking {
        val note = "Avant\r\n| a | b |\r\n|---|---|\r\n| 12 | \\| |\r\n| c |\r\nAprès"
        openNote(note)
        clickCell("12")
        waitForField("12")
        // Typed in a burst: one step of Annuler
        scene.typeText("45")
        val typed = "Avant\r\n| a | b |\r\n|---|---|\r\n| 1245 | \\| |\r\n| c |\r\nAprès"
        app.waitForEditorText(typed)

        scene.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(note)
        waitForField("12")

        scene.pressKey(Key.Z, withCommandKey = true, withShift = true)
        app.waitForEditorText(typed)
        waitForField("1245")

        // A cell the short row lacks, then undone: the note is byte for byte what it was
        scene.pressKey(Key.Enter)
        waitForField("c")
        scene.pressKey(Key.Tab)
        waitForField("")
        scene.typeText("d")
        app.waitForEditorText("Avant\r\n| a | b |\r\n|---|---|\r\n| 1245 | \\| |\r\n| c | d |\r\nAprès")
        scene.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(typed)
        scene.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(note)
    }

    // ---- FOCUS ----

    @Test
    fun aCellKeepsTheFocusAndItsCaretWhenATableIsWrittenAboveIt() = runBlocking {
        openNote("| a |\n|---|\n| 12 |")
        clickCell("12")
        waitForField("12")
        scene.typeText("3")
        app.waitForEditorText("| a |\n|---|\n| 123 |")
        val keyBefore = tables.single().key

        // Written from elsewhere, as Drive would: the cell's table is now the second one
        app.ui {
            session.edit(app.bufferId) { value -> TextFieldValue("| n |\n|---|\n| 0 |\n\n" + value.text, TextRange.Zero) }
        }
        app.waitUntil("the pane shows both tables") { tables.size == 2 }
        scene.renderFrame()

        assertEquals(keyBefore, tables[1].key)
        waitForField("123")
        assertEquals(TextRange(3), scene.focusedFieldSelection)
        scene.typeText("4")
        app.waitForEditorText("| n |\n|---|\n| 0 |\n\n| a |\n|---|\n| 1234 |")
    }

    @Test
    fun aCellKeepsItsCaretInsideItsTextOnceThePaneHasReadTheNoteAgain() = runBlocking {
        openNote("| a |\n|---|\n| 12 |")
        clickCell("12")
        waitForField("12")
        scene.pressKey(Key.DirectionLeft)
        scene.renderFrame()
        scene.pressKey(Key.DirectionLeft)
        app.waitUntil("the caret is at the start of the cell") { scene.focusedFieldSelection == TextRange(0) }
        scene.typeText("3")
        app.waitForEditorText("| a |\n|---|\n| 312 |")
        app.waitUntil("the pane reads the cell again") { tables.single().uiState.sources.single() == listOf("312") }
        scene.renderFrame()

        assertEquals(TextRange(1), scene.focusedFieldSelection)
        scene.typeText("4")
        app.waitForEditorText("| a |\n|---|\n| 3412 |")
    }

    @Test
    fun aCellKeepsTheFocusAndItsCaretWhenItsColumnWidens() = runBlocking {
        openNote("| a | b |\n|---|---|\n| 1 | 2 |")
        clickCell("1")
        waitForField("1")
        val long = " et encore un texte bien plus long que la colonne"
        scene.typeText(long)

        app.waitForEditorText("| a | b |\n|---|---|\n| 1$long | 2 |")
        waitForField("1$long")
        assertEquals(TextRange(1 + long.length), scene.focusedFieldSelection)
        assertNotNull(scene.focusedBounds)
        Unit
    }

    @Test
    fun aCellWhoseRowMovedUnderneathWritesNothingIntoTheRowThatTookItsPlace() = runBlocking {
        openNote("| a |\n|---|\n| x |\n| b |")
        clickCell("b")
        waitForField("b")

        // A row written above it from elsewhere, as Drive would: the cell's place now holds z
        app.ui { session.edit(app.bufferId) { value -> TextFieldValue(value.text.replace("| x |\n", "| x |\n| z |\n"), TextRange.Zero) } }
        app.waitUntil("the pane reads the new row") { tables.singleOrNull()?.uiState?.sources?.getOrNull(1) == listOf("z") }
        scene.renderFrame()
        scene.typeText("y")

        // The key typed on b is not written over z: the cell shows the note's text again
        waitForField("z")
        assertEquals("| a |\n|---|\n| x |\n| z |\n| b |", app.editorText)

        // Nor does Esc give z the text b had when the cell took the focus
        scene.pressKey(Key.Escape)
        app.settle()
        assertEquals("| a |\n|---|\n| x |\n| z |\n| b |", app.editorText)
    }

    @Test
    fun aKeyAfterTheToolbarsAnnulerDoesNotWriteTheUndoneTextBack() = runBlocking {
        openNote("| a |\n|---|\n| 12 |")
        clickCell("12")
        waitForField("12")
        scene.typeText("3")
        app.waitForEditorText("| a |\n|---|\n| 123 |")

        // Annuler from the toolbar, while the cell keeps the focus
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText("| a |\n|---|\n| 12 |")
        scene.renderFrame()
        scene.typeText("4")
        waitForField("12")
        assertEquals("| a |\n|---|\n| 12 |", app.editorText)

        // The cell now types on the note's text
        scene.typeText("5")
        app.waitForEditorText("| a |\n|---|\n| 125 |")
    }

    // ---- READ-ONLY ----

    @Test
    fun aCellOfANoteOfANewerVersionTakesNoFocus() = runBlocking {
        openNote("::notee{v=99}\n| a |\n|---|\n| 1 |")
        app.waitUntil("the table is rendered") { tables.size == 1 }
        assertNull(tables.single().uiState.onCellChange)
        clickCell("1")
        app.settle()
        assertNull(field)
    }

    // ---- THE WRITER ----

    @Test
    fun aCellWhoseTableChangedUnderneathWritesNothing() = runBlocking {
        openNote("| a | b |\n|---|---|\n| 1 | 2 |")
        app.waitUntil("the table is rendered") { tables.size == 1 }
        val ofTheOldPane = tables.single().uiState

        // Another cell typed in the editor before the pane has read the note again
        app.type("| a | b |\n|---|---|\n| 1 | 5 |")
        var written: NoteeCellWritten? = null
        app.ui { written = ofTheOldPane.onCellChange!!(0, 0, "1", "9") }

        assertEquals(NoteeCellWritten.Stale, written)
        app.settle()
        assertEquals("| a | b |\n|---|---|\n| 1 | 5 |", app.editorText)
    }

    @Test
    fun aFieldWhoseLineChangedUnderneathWritesNothing() = runBlocking {
        openNote("::var[Age]{age=4}")
        app.waitUntil("the field is rendered") { app.openVariable?.uiState?.value == "4" }
        val ofTheOldPane = app.openVariable!!.uiState

        app.type("::var[Âge]{age=4}")
        app.ui { ofTheOldPane.onValueChange("5") }

        app.settle()
        assertEquals("::var[Âge]{age=4}", app.editorText)
    }

    @Test
    fun aBurstOfKeysFromOneParseWritesEveryKey() = runBlocking {
        openNote("| a |\n|---|\n| 1 |")
        app.waitUntil("the table is rendered") { tables.size == 1 }
        val table = tables.single().uiState

        // Before the pane has read the note again: the block follows its own writes
        app.ui {
            table.onCellChange!!(0, 0, "1", "12")
            table.onCellChange!!(0, 0, "12", "123")
        }

        app.waitForEditorText("| a |\n|---|\n| 123 |")
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText("| a |\n|---|\n| 1 |")
    }

    @Test
    fun theWriterWritesSeveralRangesInOneStepAndKeepsTheCursor() = runBlocking {
        val note = "x\n| a | b |\n|---|---|\n| 1 | 2 |\ny"
        openNote(note)
        app.select(TextRange(note.length))
        val block = noteePaneBlockOf(note, 2, note.length - 2)

        var written: String? = null
        app.ui {
            written = session.writeIntoBlock(app.bufferId, block, kind = EditKind.Step) { lines ->
                val one = lines.indexOf('1')
                listOf(NoteeEdit(one + 4, one + 5, "22"), NoteeEdit(one, one + 1, "11"))
            }
        }

        assertEquals("| a | b |\n|---|---|\n| 11 | 22 |", written)
        app.waitForEditorText("x\n| a | b |\n|---|---|\n| 11 | 22 |\ny")
        assertEquals(TextRange(note.length + 2), app.selection)
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText(note)
    }

    @Test
    fun theWriterWritesNothingWhenTheBlockChangedAnywhereOrTheEditsOverlap() = runBlocking {
        val note = "| a | b |\n|---|---|\n| 1 | 2 |"
        openNote(note)
        val block = noteePaneBlockOf(note, 0, note.length)
        app.type("| a | b |\n|---|---|\n| 1 | 5 |")
        app.waitForEditorText("| a | b |\n|---|---|\n| 1 | 5 |")

        var written: String? = "?"
        // Without a range of its own, the whole block must be as seen
        app.ui { written = session.writeIntoBlock(app.bufferId, block) { listOf(NoteeEdit(2, 3, "x")) } }
        assertNull(written)

        // Two edits over one range are never written
        val now = noteePaneBlockOf(app.editorText, 0, app.editorText.length)
        app.ui { written = session.writeIntoBlock(app.bufferId, now) { listOf(NoteeEdit(2, 5, "x"), NoteeEdit(3, 4, "y")) } }
        assertNull(written)
        app.settle()
        assertEquals("| a | b |\n|---|---|\n| 1 | 5 |", app.editorText)
    }

    @Test
    fun theWriterWritesNothingIntoANoteOfANewerVersionNorIntoABlockThatMoved() = runBlocking {
        val note = "::notee{v=99}\n| a |\n|---|\n| 1 |"
        openNote(note)
        val start = note.indexOf("| a")
        var written: String? = "?"
        app.ui {
            written = session.writeIntoBlock(app.bufferId, noteePaneBlockOf(note, start, note.length)) { listOf(NoteeEdit(0, 0, "x")) }
        }
        assertNull(written)

        app.type("| a |\n|---|\n| 1 |")
        app.waitForEditorText("| a |\n|---|\n| 1 |")
        app.ui {
            // The same lines, but one line further up than they were seen
            written = session.writeIntoBlock(app.bufferId, NoteePaneBlock(1, "| a |")) { listOf(NoteeEdit(0, 0, "x")) }
        }
        assertNull(written)
        app.settle()
        assertEquals("| a |\n|---|\n| 1 |", app.editorText)
    }

    @Test
    fun aTableWithImagesAndCheckboxesRendersTogglesAndRecomputesSum() = runBlocking {
        val cover = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa.jpg"
        val note = "Table: arran\n| Cover | Title | Lu |\n|---|---|:---:|\n| ![Elfes T01]($cover) | Elfes T01 | [ ] |\n| ![Nains T01]($cover) | Nains T01 | [x] |\n| | **Total** | =sum(arran.lu) |"
        openNote(note)
        app.waitUntil("the table renders checkboxes and image slots") {
            val state = tables.singleOrNull()?.uiState
            state != null && state.cellImages.size == 3 && state.cellCheckboxes.size == 3
        }
        val initial = tables.single().uiState
        assertEquals(false, initial.cellCheckboxes[0][2])
        assertEquals(true, initial.cellCheckboxes[1][2])
        assertEquals(null, initial.cellCheckboxes[2][2])
        assertEquals(cover, initial.cellImages[0][0]?.file?.name)
        assertEquals("1", initial.rows[2][2].text)

        app.ui { initial.onCheckboxToggle?.invoke(0, 2, true) }
        app.waitForEditorText(note.replace("| [ ] |", "| [x] |"))
        app.waitUntil("sum updates to 2") { tables.single().uiState.rows[2][2].text == "2" }

        app.ui { tables.single().uiState.onCheckboxToggle?.invoke(1, 2, false) }
        app.waitForEditorText(
            "Table: arran\n| Cover | Title | Lu |\n|---|---|:---:|\n| ![Elfes T01]($cover) | Elfes T01 | [x] |\n| ![Nains T01]($cover) | Nains T01 | [ ] |\n| | **Total** | =sum(arran.lu) |"
        )
        app.waitUntil("sum updates to 1") { tables.single().uiState.rows[2][2].text == "1" }
    }
}
