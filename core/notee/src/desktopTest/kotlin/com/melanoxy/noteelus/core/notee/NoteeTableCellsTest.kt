package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// What a rectangle of cells copies, and what a paste, a fill down and a clear write, as the table's
// own text before and after
class NoteeTableCellsTest {

    private fun edit(table: String, edits: List<NoteeEdit>?) = edits?.let { table.withNoteeEdits(it) }

    private val t1 = "| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |"

    @Test
    fun tabsAndLineEndsCutThePastedText() {
        assertEquals(listOf(listOf("a", "b"), listOf("c", "d")), noteePastedCells("a\tb\nc\td"))
        assertEquals(listOf(listOf("a", "b"), listOf("c", "d")), noteePastedCells("a\tb\r\nc\td"))
        assertEquals(listOf(listOf("a"), listOf("b")), noteePastedCells("a\rb"))
        assertEquals(listOf(listOf("a", "", "c")), noteePastedCells("a\t\tc"))
        assertEquals(listOf(listOf("a", "")), noteePastedCells("a\t"))
        assertEquals(emptyList(), noteePastedCells(""))
    }

    @Test
    fun theLineEndThatEndsThePasteStartsNoEmptyLine() {
        assertEquals(listOf(listOf("12")), noteePastedCells("12\r\n"))
        assertEquals(listOf(listOf("a", "b"), listOf("c", "d")), noteePastedCells("a\tb\nc\td\n"))
        // Only the last one: a blank line before it is an empty line of the paste
        assertEquals(listOf(listOf("a"), listOf("")), noteePastedCells("a\n\n"))
    }

    @Test
    fun aQuotedCellHoldsItsTabsLineEndsAndQuotesAsASpreadsheetWritesThem() {
        assertEquals(listOf(listOf("a\tb", "c")), noteePastedCells("\"a\tb\"\tc"))
        assertEquals(listOf(listOf("ligne 1\nligne 2", "x"), listOf("y", "z")), noteePastedCells("\"ligne 1\nligne 2\"\tx\r\ny\tz\r\n"))
        assertEquals(listOf(listOf("dit \"oui\"")), noteePastedCells("\"dit \"\"oui\"\"\""))
        // A quote inside a cell, not at its start, is text
        assertEquals(listOf(listOf("12\" écran", "b")), noteePastedCells("12\" écran\tb"))
        // A quote never closed is text too
        assertEquals(listOf(listOf("\"a", "b")), noteePastedCells("\"a\tb"))
        // What follows a closing quote is the cell's, as Excel reads it
        assertEquals(listOf(listOf("ab", "c")), noteePastedCells("\"a\"b\tc"))
    }

    @Test
    fun copiedCellsPasteBackAsTheSameCells() {
        val cells = listOf(listOf("Musée", "12,5"), listOf("a\tb", "dit \"oui\""), listOf("deux\nlignes", ""))
        val copied = noteeCopiedCells(cells)
        assertEquals("Musée\t12,5\n\"a\tb\"\t\"dit \"\"oui\"\"\"\n\"deux\nlignes\"\t", copied)
        assertEquals(cells, noteePastedCells(copied))
    }

    @Test
    fun aPasteWritesOneCellEachFromTheCellRightwardsAndDownwards() {
        val edits = noteeCellsPasted(t1, 0, 0, listOf(listOf("Gare", "4"), listOf("Bus", "2")))
        assertEquals("| Quoi | Prix |\n|---|---|\n| Gare | 4 |\n| Bus | 2 |", edit(t1, edits))
        assertEquals(4, edits!!.size)
        assertEquals("| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 9 |", edit(t1, noteeCellsPasted(t1, 1, 1, listOf(listOf("9")))))
    }

    @Test
    fun aPasteWiderThanTheTableAddsNoColumn() {
        assertEquals(
            "| Quoi | Prix |\n|---|---|\n| Musée | 1 |\n| Café | 3 |",
            edit(t1, noteeCellsPasted(t1, 0, 1, listOf(listOf("1", "2", "3")))),
        )
    }

    @Test
    fun aPasteLongerThanTheTableAddsItsRowsInTheirStyle() {
        assertEquals(
            "| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Thé | 3 |\n| Pain |  |\n| Lait | 2 |",
            edit(t1, noteeCellsPasted(t1, 1, 0, listOf(listOf("Thé"), listOf("Pain"), listOf("Lait", "2")))),
        )
        val crlf = t1.replace("\n", "\r\n")
        assertEquals(
            "| Quoi | Prix |\r\n|---|---|\r\n| Musée | 12 |\r\n| Café | 7 |\r\n|  | 8 |",
            edit(crlf, noteeCellsPasted(crlf, 1, 1, listOf(listOf("7"), listOf("8")))),
        )
    }

    @Test
    fun theRowsAPasteAddsGoBeforeTheFooter() {
        val table = "Table: t\n| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| **Total** | =sum(t.prix) |"
        assertEquals(
            "Table: t\n| Quoi | Prix |\n|---|---|\n| Gare | 4 |\n| Bus | 2 |\n| **Total** | =sum(t.prix) |",
            edit(table, noteeCellsPasted(table, 0, 0, listOf(listOf("Gare", "4"), listOf("Bus", "2")))),
        )
    }

    @Test
    fun aPasteIntoAShortRowAddsItsMissingCellsInItsStyle() {
        val short = "| a | b | c |\n|---|---|---|\n| x |"
        assertEquals("| a | b | c |\n|---|---|---|\n| y |  | z |", edit(short, noteeCellsPasted(short, 0, 0, listOf(listOf("y", "", "z")))))
        val pipeless = "a | b | c\n--- | --- | ---\nx | y"
        assertEquals("a | b | c\n--- | --- | ---\nx | 1 | 2", edit(pipeless, noteeCellsPasted(pipeless, 0, 1, listOf(listOf("1", "2")))))
        // The last row's missing cells and the rows added after it are one edit
        val edits = noteeCellsPasted(short, 0, 1, listOf(listOf("1", "2"), listOf("3")))
        assertEquals("| a | b | c |\n|---|---|---|\n| x | 1 | 2 |\n|  | 3 |  |", edit(short, edits))
        assertEquals(1, edits!!.size)
    }

    @Test
    fun aPastedPipeIsEscapedAndAPastedLineEndIsASpace() {
        assertEquals(
            "| Quoi | Prix |\n|---|---|\n| a \\| b | 12 |\n| c d | 3 |",
            edit(t1, noteeCellsPasted(t1, 0, 0, listOf(listOf("a | b"), listOf("c\nd")))),
        )
    }

    @Test
    fun aPasteOutsideTheTableWritesNothing() {
        assertNull(noteeCellsPasted(t1, 2, 0, listOf(listOf("x"))))
        assertNull(noteeCellsPasted(t1, 0, 2, listOf(listOf("x"))))
        assertEquals(emptyList(), noteeCellsPasted(t1, 0, 0, listOf(listOf("Musée", "12"))))
    }

    @Test
    fun fillDownWritesTheTopCellsTextFormulasAsTheyAre() {
        val table = "| qté | prix | total |\n|---|---|---|\n| 2 | 3 | =qté * prix |\n| 1 | 4 |  |\n| 5 | 6 | 0 |"
        assertEquals(
            "| qté | prix | total |\n|---|---|---|\n| 2 | 3 | =qté * prix |\n| 1 | 4 | =qté * prix |\n| 5 | 6 | =qté * prix |",
            edit(table, noteeCellsFilledDown(table, NoteeCellRect(0, 2, 2, 2))),
        )
        val escaped = "| a | b |\n|---|---|\n| x \\| y | \\=1 |\n| z | w |"
        assertEquals(
            "| a | b |\n|---|---|\n| x \\| y | \\=1 |\n| x \\| y | \\=1 |",
            edit(escaped, noteeCellsFilledDown(escaped, NoteeCellRect(0, 0, 1, 1))),
        )
        // A short row gets the top text in its missing cells
        val short = "| a | b |\n|---|---|\n| x | y |\n| z |"
        assertEquals("| a | b |\n|---|---|\n| x | y |\n| z | y |", edit(short, noteeCellsFilledDown(short, NoteeCellRect(0, 1, 1, 1))))
    }

    @Test
    fun clearEmptiesTheCellsAndWritesNothingForAShortRowsMissingOnes() {
        assertEquals("| Quoi | Prix |\n|---|---|\n|  |  |\n| Café |  |", edit(t1, noteeCellsCleared(t1, NoteeCellRect(0, 0, 0, 1))!!.let { first ->
            noteeCellsCleared(t1, NoteeCellRect(1, 1, 1, 1))!! + first
        }))
        assertEquals("| Quoi | Prix |\n|---|---|\n|  |  |\n|  |  |", edit(t1, noteeCellsCleared(t1, NoteeCellRect(0, 0, 1, 1))))
        val short = "| a | b | c |\n|---|---|---|\n| x |"
        assertEquals("| a | b | c |\n|---|---|---|\n|  |", edit(short, noteeCellsCleared(short, NoteeCellRect(0, 0, 0, 2))))
        assertEquals(emptyList(), noteeCellsCleared(short, NoteeCellRect(0, 1, 0, 2)))
    }

    @Test
    fun aRectanglePastTheTableIsCutToIt() {
        assertEquals("| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n|  |  |", edit(t1, noteeCellsCleared(t1, NoteeCellRect(1, 0, 5, 7))))
        assertNull(noteeCellsCleared(t1, NoteeCellRect(4, 0, 5, 1)))
    }

    // A paste the table would not read back as meant writes nothing, not a broken row
    @Test
    fun aPasteThatWouldNotReadBackWritesNothing() {
        val tight = "|a|b|\n|-|-|\n|x|y|"
        assertNull(noteeCellsPasted(tight, 0, 0, listOf(listOf("z\\"))))
    }
}
