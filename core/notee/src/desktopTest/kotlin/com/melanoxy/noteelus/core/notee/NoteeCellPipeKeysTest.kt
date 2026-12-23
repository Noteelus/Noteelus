package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

// A \| unit acts as one character when edited from a field, and a backtick that would cross a border is escaped
class NoteeCellPipeKeysTest {

    private val table = """
        | P \| U | x |
        |---|---|
        | 3 \| 5 | `code` |
        | 5 | `code` |
        | a | b |
    """.trimIndent()

    private fun writeCell(source: String, row: Int, column: Int, typed: String): NoteeCellWrite =
        assertNotNull(noteeCellWrite(source, row, column, typed), "expected write for '$typed' at ($row, $column)")

    private fun assertTableKeepsShapeAndCell(
        source: String,
        row: Int,
        column: Int,
        typed: String,
        expectedWrittenText: String,
        expectedCellText: String = expectedWrittenText.trimNoteeSpaces(),
    ) {
        val before = assertNotNull(tableOf(source))
        val write = writeCell(source, row, column, typed)
        assertEquals(expectedWrittenText, write.text)

        val updated = source.withNoteeEdits(write.edits)
        val after = assertNotNull(tableOf(updated))
        assertEquals(before.caption?.text, after.caption?.text)
        assertEquals(before.columns.size, after.columns.size)
        assertEquals(before.rows.size, after.rows.size)
        for (c in before.columns.indices) {
            val expectedHeader = if (row == NOTEE_HEADER_ROW && c == column) expectedCellText else before.columns[c].header.text
            assertEquals(expectedHeader, after.columns[c].header.text)
            assertEquals(before.columns[c].alignment, after.columns[c].alignment)
        }
        for (r in before.rows.indices) {
            for (c in before.columns.indices) {
                val expected = if (r == row && c == column) expectedCellText else before.rows[r].cells[c].text
                assertEquals(expected, after.rows[r].cells[c].text)
            }
        }
    }

    @Test
    fun backspaceOrDeleteOnEitherHalfOfPipeUnitRemovesBoth() {
        // Backspace after \| deletes |; Backspace on \ deletes \
        assertTableKeepsShapeAndCell(table, 0, 0, "3 \\ 5", "3  5")
        assertTableKeepsShapeAndCell(table, 0, 0, "3 | 5", "3  5")

        // Delete on \ deletes \; Delete between \ and | deletes |
        assertTableKeepsShapeAndCell(table, 0, 0, "3 | 5", "3  5")
        assertTableKeepsShapeAndCell(table, 0, 0, "3 \\ 5", "3  5")
    }

    @Test
    fun letterBetweenBackslashAndPipeMovesBeforeUnitWhileOuterLettersStay() {
        assertTableKeepsShapeAndCell(table, 0, 0, "3 \\x| 5", "3 x\\| 5")
        assertTableKeepsShapeAndCell(table, 0, 0, "3 x\\| 5", "3 x\\| 5")
        assertTableKeepsShapeAndCell(table, 0, 0, "3 \\|x 5", "3 \\|x 5")
    }

    @Test
    fun replacementTouchingHalfTakesWholeUnit() {
        assertTableKeepsShapeAndCell(table, 0, 0, "3 ab| 5", "3 ab 5")
        assertTableKeepsShapeAndCell(table, 0, 0, "3 \\ab 5", "3 ab 5")
        assertTableKeepsShapeAndCell(table, 0, 0, "ab| 5", "ab 5")
        assertTableKeepsShapeAndCell(table, 0, 0, "3 \\ab", "3 ab")
    }

    @Test
    fun headerTreatsPipeUnitTheSameWay() {
        assertTableKeepsShapeAndCell(table, NOTEE_HEADER_ROW, 0, "P \\ U", "P  U")
        assertTableKeepsShapeAndCell(table, NOTEE_HEADER_ROW, 0, "P | U", "P  U")
        assertTableKeepsShapeAndCell(table, NOTEE_HEADER_ROW, 0, "P \\x| U", "P x\\| U")
        assertTableKeepsShapeAndCell(table, NOTEE_HEADER_ROW, 0, "P x\\| U", "P x\\| U")
        assertTableKeepsShapeAndCell(table, NOTEE_HEADER_ROW, 0, "P \\|x U", "P \\|x U")
        assertTableKeepsShapeAndCell(table, NOTEE_HEADER_ROW, 0, "P ab| U", "P ab U")
        assertTableKeepsShapeAndCell(table, NOTEE_HEADER_ROW, 0, "P \\ab U", "P ab U")
    }

    @Test
    fun cellWithNoUnitIsWrittenAsBefore() {
        assertTableKeepsShapeAndCell(table, 2, 0, "ab", "ab")
        assertTableKeepsShapeAndCell(table, 2, 0, "1 | 2", "1 \\| 2")
        assertTableKeepsShapeAndCell(table, 2, 0, "\\=prix", "\\=prix")
        assertTableKeepsShapeAndCell(table, 2, 0, "", "")
    }

    @Test
    fun backtickBeforeCodeCellIsEscapedAndKeepsTableShape() {
        assertTableKeepsShapeAndCell(table, 1, 0, "`5", "\\`5")
        assertTableKeepsShapeAndCell(table, 1, 0, "5`", "5\\`")
        assertTableKeepsShapeAndCell(table, 0, 0, "3 \\|` 5", "3 \\|\\` 5")

        val headerWithCode = "| P \\| U | `code` |\n|---|---|\n| 1 | 2 |"
        assertTableKeepsShapeAndCell(headerWithCode, NOTEE_HEADER_ROW, 0, "`P \\| U", "\\`P \\| U")

        // Only the newly typed backtick is escaped when the cell already holds paired code
        val pairedRow = "| `x` | `code` |\n|---|---|\n| 1 | 2 |"
        assertTableKeepsShapeAndCell(pairedRow, NOTEE_HEADER_ROW, 0, "`x``", "`x`\\`")
        // Deleting the closing backtick leaves one unpaired backtick, so the remaining one is escaped
        assertTableKeepsShapeAndCell(pairedRow, NOTEE_HEADER_ROW, 0, "`x", "\\`x")
    }

    @Test
    fun backtickWithNoCodeAfterItIsWrittenAsTyped() {
        val plainTable = "| a | b |\n|---|---|\n| c | d |"
        assertTableKeepsShapeAndCell(plainTable, 0, 0, "`c", "`c")
        assertTableKeepsShapeAndCell(table, 2, 0, "`a", "`a")
        // A cell after `code` cannot pair across a pipe behind it
        val afterCode = "| `code` | a |\n|---|---|\n| 1 | 2 |"
        assertTableKeepsShapeAndCell(afterCode, NOTEE_HEADER_ROW, 1, "`a", "`a")
    }
}
