package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

// A trailing odd run of \ typed against a cell's closing | must keep that | from reading escaped
class NoteeCellBackslashTest {

    private fun assertBackslashWritten(table: String, row: Int, column: Int, typed: String = "\\"): String {
        val before = assertNotNull(tableOf(table))
        val write = assertNotNull(noteeCellWrite(table, row, column, typed))
        assertEquals(typed, write.text)

        val updated = table.withNoteeEdits(write.edits)
        val after = assertNotNull(tableOf(updated))
        assertEquals(before.caption?.text, after.caption?.text)
        assertEquals(
            before.columns.mapIndexed { col, info -> (if (row == NOTEE_HEADER_ROW && col == column) typed else info.header.text) to info.alignment },
            after.columns.map { it.header.text to it.alignment },
        )
        assertEquals(before.rows.size, after.rows.size)
        for (r in before.rows.indices) {
            val expectedRow = before.rows[r].cells.mapIndexed { c, cell -> if (r == row && c == column) typed else cell.text }
            assertEquals(expectedRow, after.rows[r].cells.map { it.text })
        }
        assertEquals(typed, noteeCellText(updated, row, column))
        return updated
    }

    @Test
    fun loneBackslashInEmptyCellsKeepsTableShapeAndOtherCells() {
        val noPadding = "| a | b | c |\n|---|---|---|\n|1||3|"
        assertEquals("| a | b | c |\n|---|---|---|\n|1|\\ |3|", assertBackslashWritten(noPadding, 0, 1))

        val twoSpaces = "| a | b | c |\n|---|---|---|\n| 1 |  | 3 |"
        assertEquals("| a | b | c |\n|---|---|---|\n| 1 |  \\ | 3 |", assertBackslashWritten(twoSpaces, 0, 1))

        val oneSpace = "| a | b |\n|---|---|\n| x | |"
        assertEquals("| a | b |\n|---|---|\n| x | \\ |", assertBackslashWritten(oneSpace, 0, 1))
    }

    @Test
    fun headerAndRepeatedBackslashesInEmptyCellsKeepTableShape() {
        val emptyHeader = "Table: suivi\n|a||c|\n|:---|---:|---|\n| 1 | 2 | 3 |"
        assertEquals(
            "Table: suivi\n|a|\\ |c|\n|:---|---:|---|\n| 1 | 2 | 3 |",
            assertBackslashWritten(emptyHeader, NOTEE_HEADER_ROW, 1),
        )

        val noPadding = "| a | b | c |\n|---|---|---|\n|1||3|"
        assertBackslashWritten(noPadding, 0, 1, "\\\\")
        assertBackslashWritten(noPadding, 0, 1, "\\\\\\")
    }
}
