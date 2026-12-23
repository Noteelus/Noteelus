package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The {bg=…} that ends a cell (4.11): what the parser reads of it, and the exact text each write
// leaves, the colour's own writers and the other writes of a table that must keep it
class NoteeTableColoursTest {

    private fun edit(table: String, edits: List<NoteeEdit>?) = edits?.let { table.withNoteeEdits(it) }

    private fun cell(table: String, row: Int, column: Int) = tableOf(table)!!.let {
        if (row == NOTEE_HEADER_ROW) it.columns[column].header else it.rows[row].cells[column]
    }

    private val t = "| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |"

    // ---- READING ----

    @Test
    fun aGroupAfterASpaceIsTheCellsColourAndNotItsText() {
        val table = "| Quoi {bg=blue} | Prix |\n|---|---|\n| Musée {bg=red} | 12 {BG=Green} |\n| {bg=blue} | 3 |"
        assertEquals("Quoi", cell(table, NOTEE_HEADER_ROW, 0).text)
        assertEquals(NoteeColor.Blue, cell(table, NOTEE_HEADER_ROW, 0).background)
        assertEquals("Musée", cell(table, 0, 0).text)
        assertEquals(NoteeColor.Red, cell(table, 0, 0).background)
        assertEquals("12", cell(table, 0, 1).text)
        assertEquals(NoteeColor.Green, cell(table, 0, 1).background)
        // An empty cell with a colour: its text is empty, just before its group
        val empty = cell(table, 1, 0)
        assertEquals("", empty.text)
        assertEquals(NoteeColor.Blue, empty.background)
        assertEquals(empty.settings!!.start, empty.start)
        assertNull(cell(table, 1, 1).settings)
    }

    @Test
    fun aBraceRightAfterACharacterOrThatHoldsNoSettingsIsText() {
        val table = "| a |\n|---|\n| \${x} |\n| a{bg=red} |\n| :red[x]{} |\n| total {2026} |\n| \\{bg=red} |"
        listOf("\${x}", "a{bg=red}", ":red[x]{}", "total {2026}", "\\{bg=red}").forEachIndexed { row, text ->
            assertEquals(text, cell(table, row, 0).text)
            assertNull(cell(table, row, 0).settings)
        }
    }

    @Test
    fun anUnknownNameOrKeyIsKeptAndIgnoredWithTheWarningDot() {
        val table = "| a |\n|---|\n| 1 {bg=yellow} |\n| 2 {bg=red w=2} |\n| 3 {bg} |\n| 4 {bg=red bg=blue} |\n| 5 {#x} |\n| 6 {bg=red} |"
        val read = (0..5).map { cell(table, it, 0) }
        assertEquals(listOf(null, NoteeColor.Red, null, NoteeColor.Red, null, NoteeColor.Red), read.map { it.background })
        assertEquals(listOf(true, true, true, true, true, false), read.map { it.settings!!.hasIgnoredKeys })
        assertEquals(listOf("1", "2", "3", "4", "5", "6"), read.map { it.text })
    }

    @Test
    fun formulasNamesAndFootersReadTheCellsWithoutTheirGroup() {
        val table = "Table: t\n| Qté {bg=red} | Prix |\n|---|---|\n| 2 {bg=blue} | 3 |\n| Total {bg=green} | =sum(t.prix) {bg=green} |"
        val read = tableOf(table)!!
        assertEquals(listOf("qté", "prix"), read.columns.map { it.name })
        assertTrue(read.rows[1].cells[1].isFormula)
        assertEquals("=sum(t.prix)", read.rows[1].cells[1].text)
        assertTrue(read.rows[1].isFooter)
        assertEquals("2", noteeCellText(table, 0, 0))
    }

    // ---- THE GROUP ----

    @Test
    fun theGroupKeepsItsOtherKeysAsTyped() {
        assertEquals("{bg=red}", noteeCellGroupWith(null, NoteeColor.Red))
        assertEquals("", noteeCellGroupWith(null, null))
        assertEquals("{bg=blue}", noteeCellGroupWith("{bg=red}", NoteeColor.Blue))
        assertEquals("{w=2 bg=red}", noteeCellGroupWith("{w=2}", NoteeColor.Red))
        assertEquals("{bg=red}", noteeCellGroupWith("{bg}", NoteeColor.Red))
        assertEquals("{#x bg=red}", noteeCellGroupWith("{#x}", NoteeColor.Red))
        assertEquals("{bg=red}", noteeCellGroupWith("{}", NoteeColor.Red))
        assertEquals("", noteeCellGroupWith("{bg=red}", null))
        assertEquals("{w=2}", noteeCellGroupWith("{bg=red w=2}", null))
        assertEquals("{w=2}", noteeCellGroupWith("{w=2 bg=red}", null))
        assertEquals("{w=2}", noteeCellGroupWith("{w=2}", null))
    }

    // ---- THE COLOUR'S WRITERS ----

    @Test
    fun aRectangleIsColouredKeepingEachCellsTextAndSpaces() {
        assertEquals(
            "| Quoi | Prix |\n|---|---|\n| Musée {bg=red} |  12 {bg=red} |\n| Café | 3 |",
            edit("| Quoi | Prix |\n|---|---|\n| Musée |  12 |\n| Café | 3 |", noteeCellsColoured("| Quoi | Prix |\n|---|---|\n| Musée |  12 |\n| Café | 3 |", NoteeCellRect(0, 0, 0, 1), NoteeColor.Red)),
        )
        val coloured = "| Quoi | Prix |\n|---|---|\n| Musée {bg=red} | 12 |\n| Café | 3 {bg=green} |"
        assertEquals(
            "| Quoi | Prix |\n|---|---|\n| Musée {bg=blue} | 12 {bg=blue} |\n| Café {bg=blue} | 3 {bg=blue} |",
            edit(coloured, noteeCellsColoured(coloured, NoteeCellRect(0, 0, 1, 1), NoteeColor.Blue)),
        )
        assertEquals(t, edit(coloured, noteeCellsColoured(coloured, NoteeCellRect(0, 0, 1, 1), null)))
        // A cell already of that colour is not written
        assertEquals(1, noteeCellsColoured(coloured, NoteeCellRect(0, 0, 0, 1), NoteeColor.Red)!!.size)
        assertEquals(emptyList(), noteeCellsColoured(t, NoteeCellRect(0, 0, 1, 1), null))
    }

    // A write that would not read back as meant writes nothing at all: « Aucune » on a cell whose
    // second bg would then be read leaves the note as it is
    @Test
    fun aColourThatWouldNotReadBackWritesNothing() {
        val table = "| a | b |\n|---|---|\n| 1 {bg=red bg=blue} | 2 {bg=red} |"
        assertNull(noteeCellsColoured(table, NoteeCellRect(0, 0, 0, 1), null))
    }

    @Test
    fun anEmptyCellGetsItsColourBetweenItsSpaces() {
        val table = "| a | b |\n|---|---|\n|  | 1 |"
        assertEquals("| a | b |\n|---|---|\n| {bg=red} | 1 |", edit(table, noteeCellsColoured(table, NoteeCellRect(0, 0, 0, 0), NoteeColor.Red)))
        val coloured = "| a | b |\n|---|---|\n| {bg=red} | 1 |"
        assertEquals(table, edit(coloured, noteeCellsColoured(coloured, NoteeCellRect(0, 0, 0, 0), null)))
    }

    @Test
    fun aRowIsColouredToItsLastColumnAndAColumnWithItsHeader() {
        val short = "| a | b | c |\n|---|---|---|\n| 1 |\n| 2 | 3 |"
        assertEquals(
            "| a | b | c |\n|---|---|---|\n| 1 {bg=red} | {bg=red} | {bg=red} |\n| 2 | 3 |",
            edit(short, noteeRowColoured(short, 0, NoteeColor.Red)),
        )
        // A short row with no | at its end: its last cell and the cells it lacks meet at the line's end
        val unclosed = "| a | b |\n|---|---|\n| 1"
        assertEquals("| a | b |\n|---|---|\n| 1 {bg=red} | {bg=red}", edit(unclosed, noteeRowColoured(unclosed, 0, NoteeColor.Red)))
        val open = "a | b\n--- | ---\n1 | 2"
        assertEquals("a {bg=green} | b\n--- | ---\n1 {bg=green} | 2", edit(open, noteeColumnColoured(open, 0, NoteeColor.Green)))
        assertEquals(
            "| a | b {bg=blue} | c |\n|---|---|---|\n| 1 | {bg=blue} |\n| 2 | 3 {bg=blue} |",
            edit(short, noteeColumnColoured(short, 1, NoteeColor.Blue)),
        )
        assertNull(noteeRowColoured(short, 5, NoteeColor.Red))
        assertNull(noteeColumnColoured(short, 3, NoteeColor.Red))
    }

    // ---- THE OTHER WRITES KEEP IT ----

    @Test
    fun typingInAColouredCellKeepsItsColour() {
        val table = "| a | b |\n|---|---|\n| Musée {bg=red} | {bg=blue} |"
        fun typed(column: Int, text: String) = edit(table, noteeCellWrite(table, 0, column, text)!!.edits)
        assertEquals("| a | b |\n|---|---|\n| Musées {bg=red} | {bg=blue} |", typed(0, "Musées"))
        assertEquals("| a | b |\n|---|---|\n| {bg=red} | {bg=blue} |", typed(0, ""))
        assertEquals("| a | b |\n|---|---|\n| Musée {bg=red} | x {bg=blue} |", typed(1, "x"))
        // A header too
        val header = "| a {bg=red} |\n|---|\n| 1 |"
        assertEquals("| ab {bg=red} |\n|---|\n| 1 |", edit(header, noteeCellWrite(header, NOTEE_HEADER_ROW, 0, "ab")!!.edits))
    }

    @Test
    fun aCellTypedPastAColouredLastCellIsAddedAfterItsGroup() {
        val closed = "| a | b |\n|---|---|\n| 1 {bg=red} |"
        assertEquals("| a | b |\n|---|---|\n| 1 {bg=red} | x |", edit(closed, noteeCellWrite(closed, 0, 1, "x")!!.edits))
        val open = "a | b\n--- | ---\n| 1 {bg=red}"
        assertEquals("a | b\n--- | ---\n| 1 {bg=red} | x", edit(open, noteeCellWrite(open, 0, 1, "x")!!.edits))
        assertEquals("| a | b |\n|---|---|\n| 1 {bg=red} | x |", edit(closed, noteeCellsPasted(closed, 0, 1, listOf(listOf("x")))))
    }

    @Test
    fun clearingEmptiesTheTextAndKeepsTheColour() {
        val table = "| a | b |\n|---|---|\n| Musée {bg=red} | 12 |"
        assertEquals("| a | b |\n|---|---|\n| {bg=red} |  |", edit(table, noteeCellsCleared(table, NoteeCellRect(0, 0, 0, 1))))
    }

    @Test
    fun aPasteOfCellsCopiedInTheAppGivesThemTheirColours() {
        val table = "| a | b |\n|---|---|\n| 1 {bg=green} | 2 |"
        // Without colours, from a spreadsheet: each cell keeps its own
        assertEquals("| a | b |\n|---|---|\n| x {bg=green} | y |", edit(table, noteeCellsPasted(table, 0, 0, listOf(listOf("x", "y")))))
        // With the colours of the copy, none included
        assertEquals(
            "| a | b |\n|---|---|\n| x | y {bg=red} |",
            edit(table, noteeCellsPasted(table, 0, 0, listOf(listOf("x", "y")), listOf(listOf(null, NoteeColor.Red)))),
        )
        // The rows a paste adds take theirs too
        assertEquals(
            "| a | b |\n|---|---|\n| 1 {bg=green} | x {bg=blue} |\n|  | y {bg=red} |",
            edit(table, noteeCellsPasted(table, 0, 1, listOf(listOf("x"), listOf("y")), listOf(listOf(NoteeColor.Blue), listOf(NoteeColor.Red)))),
        )
    }

    @Test
    fun rowsAndColumnsMovedDuplicatedOrDeletedTakeTheirColours() {
        val table = "| a | b {bg=red} |\n|---|---|\n| 1 {bg=blue} | 2 |\n| 3 | 4 {bg=green} |"
        assertEquals(
            "| a | b {bg=red} |\n|---|---|\n| 3 | 4 {bg=green} |\n| 1 {bg=blue} | 2 |",
            edit(table, noteeRowMoved(table, 0, down = true)),
        )
        assertEquals(
            "| a | b {bg=red} |\n|---|---|\n| 1 {bg=blue} | 2 |\n| 1 {bg=blue} | 2 |\n| 3 | 4 {bg=green} |",
            edit(table, noteeRowDuplicated(table, 0)),
        )
        assertEquals("| a | b {bg=red} |\n|---|---|\n| 3 | 4 {bg=green} |", edit(table, noteeRowDeleted(table, 0)))
        assertEquals(
            "| b {bg=red} | a |\n|---|---|\n| 2 | 1 {bg=blue} |\n| 4 {bg=green} | 3 |",
            edit(table, noteeColumnMoved(table, 0, right = true)),
        )
        val short = "| a | b |\n|---|---|\n| 1 {bg=blue} |"
        assertEquals("| b | a |\n|---|---|\n|  | 1 {bg=blue} |", edit(short, noteeColumnMoved(short, 0, right = true)))
        assertFalse(edit(table, noteeColumnDeleted(table, 1))!!.contains("bg=red"))
    }
}
