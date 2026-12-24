package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.core.notee.NOTEE_CAPTION_ROW
import com.melanoxy.noteelus.core.notee.NOTEE_HEADER_ROW
import com.melanoxy.noteelus.core.notee.NoteeTableAlignment
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.items.noteeTable.NoteeCellWritten
import com.melanoxy.noteelus.feature.pane.items.noteeTable.NoteeTableAction
import com.melanoxy.noteelus.feature.pane.typed
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// The row and column actions of a table through the pane's writer: the note's exact text after each,
// then after one Annuler, and the cell that takes the focus
class TableActionsTest {

    private val app = EditorTestApp()

    @AfterTest
    fun close() = app.close()

    private val tables get() = app.renderedItems.filterIsInstance<CompositionItem.Table>()

    private var opened = 0

    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("Folder ${opened++}", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        // The table of this note, not the one of the note opened before
        app.waitUntil("the table is rendered") { tables.singleOrNull()?.key?.startsWith("${app.bufferId}:") == true }
    }

    // Runs the action, checks the note after it and after one Annuler, and gives the cell it focuses
    private suspend fun runs(sameNote: String, action: NoteeTableAction, sameExpected: String): Pair<Int, Int>? {
        // Each run has a note of its own: the pane could not tell two notes of the same text apart
        val note = sameNote.replace("Après", "Après ${opened}")
        val expected = sameExpected.replace("Après", "Après ${opened}")
        openNote(note)
        val state = tables.single().uiState
        var focus: Pair<Int, Int>? = null
        app.ui { focus = state.onAction!!(action) }
        app.waitForEditorText(expected)
        app.ui { state.onUndo() }
        app.waitForEditorText(note)
        return focus
    }

    private val table = "Avant\n| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |\nAprès"

    @Test
    fun aRowIsInsertedAndTheFocusGoesToItsFirstCell() = runBlocking {
        assertEquals(0 to 0, runs(table, NoteeTableAction.InsertRow(0, below = false), "Avant\n| Quoi | Prix |\n|---|---|\n|  |  |\n| Musée | 12 |\n| Café | 3 |\nAprès"))
        assertEquals(2 to 0, runs(table, NoteeTableAction.InsertRow(1, below = true), "Avant\n| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |\n|  |  |\nAprès"))
    }

    @Test
    fun aRowIsDuplicatedDeletedAndMovedInOneStepEach() = runBlocking {
        assertEquals(1 to 0, runs(table, NoteeTableAction.DuplicateRow(0), "Avant\n| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Musée | 12 |\n| Café | 3 |\nAprès"))
        assertNull(runs(table, NoteeTableAction.DeleteRow(1), "Avant\n| Quoi | Prix |\n|---|---|\n| Musée | 12 |\nAprès"))
        assertNull(runs(table, NoteeTableAction.MoveRow(0, down = true), "Avant\n| Quoi | Prix |\n|---|---|\n| Café | 3 |\n| Musée | 12 |\nAprès"))
    }

    @Test
    fun aRowIsAddedBeforeTheFooterInANoteWithWindowsLineEnds() = runBlocking {
        val note = "Table: t\r\n| qté | prix |\r\n|---|---|\r\n| 2 | 3 |\r\n| Total | =sum(t.prix) |\r\nAprès"
        val expected = "Table: t\r\n| qté | prix |\r\n|---|---|\r\n| 2 | 3 |\r\n|  |  |\r\n| Total | =sum(t.prix) |\r\nAprès"
        assertEquals(1 to 0, runs(note, NoteeTableAction.AddRow, expected))
    }

    @Test
    fun aColumnIsInsertedDeletedMovedAndAlignedAndTheFocusGoesToTheNewHeader() = runBlocking {
        assertEquals(NOTEE_HEADER_ROW to 1, runs(table, NoteeTableAction.InsertColumn(0, right = true), "Avant\n| Quoi |  | Prix |\n|---|---|---|\n| Musée |  | 12 |\n| Café |  | 3 |\nAprès"))
        assertNull(runs(table, NoteeTableAction.DeleteColumn(0), "Avant\n| Prix |\n|---|\n| 12 |\n| 3 |\nAprès"))
        assertNull(runs(table, NoteeTableAction.MoveColumn(1, right = false), "Avant\n| Prix | Quoi |\n|---|---|\n| 12 | Musée |\n| 3 | Café |\nAprès"))
        assertNull(runs(table, NoteeTableAction.AlignColumn(1, NoteeTableAlignment.Right), "Avant\n| Quoi | Prix |\n|---|---:|\n| Musée | 12 |\n| Café | 3 |\nAprès"))
    }

    @Test
    fun anActionOnATableThatChangedUnderneathWritesNothing() = runBlocking {
        openNote(table)
        val state = tables.single().uiState
        val changed = "Avant\n| Quoi | Prix |\n|---|---|\n| Musée | 14 |\n| Café | 3 |\nAprès"
        app.type(changed)
        var focus: Pair<Int, Int>? = null
        app.ui { focus = state.onAction!!(NoteeTableAction.DeleteRow(0)) }
        app.settle()
        assertEquals(changed, app.editorText)
        assertNull(focus)
    }

    @Test
    fun anActionRightAfterTypingInACellIsAStepOfItsOwn() = runBlocking {
        openNote(table)
        app.ui { tables.single().uiState.onCellChange!!(0, 1, "12", "14") }
        val typed = table.replace("| 12 |", "| 14 |")
        app.waitForEditorText(typed)
        app.waitUntil("the pane reads the typed cell") { tables.single().uiState.sources.getOrNull(0)?.getOrNull(1) == "14" }
        // Aligner adds one character, which a burst of keys would take in
        app.ui { tables.single().uiState.onAction!!(NoteeTableAction.AlignColumn(1, NoteeTableAlignment.Right)) }
        app.waitForEditorText(typed.replace("|---|---|", "|---|---:|"))
        app.ui { tables.single().uiState.onUndo() }
        app.waitForEditorText(typed)
    }

    @Test
    fun anActionOnATableInsideASectionWritesAtItsPlace() = runBlocking {
        val inSection = ":::details[Voir]{open}\nAvant\n\n| a | b |\n|---|---|\n| 1 | 2 |\n:::\nAprès"
        val (folder, notes) = app.folder("Folder ${opened++}", "Note" to inSection)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(inSection)
        val nested = {
            app.renderedItems.filterIsInstance<CompositionItem.Details>().singleOrNull()?.items?.filterIsInstance<CompositionItem.Table>()?.singleOrNull()
        }
        app.waitUntil("the table in the section is rendered") { nested()?.key?.startsWith("${app.bufferId}:") == true }
        val state = nested()!!.uiState
        app.ui { state.onAction!!(NoteeTableAction.DeleteColumn(0)) }
        app.waitForEditorText(":::details[Voir]{open}\nAvant\n\n| b |\n|---|\n| 2 |\n:::\nAprès")
        app.ui { state.onUndo() }
        app.waitForEditorText(inSection)
    }

    @Test
    fun aNoteOfANewerVersionHasNoActions() = runBlocking {
        openNote("::notee{v=99}\n| a |\n|---|\n| 1 |")
        assertNull(tables.single().uiState.onAction)
    }

    @Test
    fun aHeaderAndTheCaptionAreWrittenAsCellsAndSayWhoReadsThem() = runBlocking {
        val note = "Table: t\n| qté | prix | total |\n|---|---|---|\n| 2 | 3 | =qté * prix |\n| 1 | 4 | =qté * prix |\n\nTable: u\n| z |\n|---|\n| =sum(t.prix) |"
        val (folder, notes) = app.folder("Folder ${opened++}", "Note" to note)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(note)
        app.waitUntil("the tables are rendered") { tables.size == 2 }
        val state = tables.first().uiState
        assertEquals(3, state.readers(NOTEE_HEADER_ROW, 1))
        assertEquals(1, state.readers(NOTEE_CAPTION_ROW, 0))
        assertEquals(listOf("qté", "prix", "total"), state.headerSources)
        assertEquals("t", state.captionSource)

        var written: NoteeCellWritten? = null
        app.ui { written = state.onCellChange!!(NOTEE_HEADER_ROW, 1, "prix", "coût") }
        assertEquals("coût", (written as NoteeCellWritten.Written).text)
        app.waitForEditorText(note.replaceFirst("| prix |", "| coût |"))
        app.ui { state.onUndo() }
        app.waitForEditorText(note)

        app.ui { written = tables.first().uiState.onCellChange!!(NOTEE_CAPTION_ROW, 0, "t", "tab") }
        app.waitForEditorText(note.replaceFirst("Table: t\n", "Table: tab\n"))
        // The formulas are never rewritten
        assertEquals(true, app.editorText.contains("=sum(t.prix)"))
    }
}
