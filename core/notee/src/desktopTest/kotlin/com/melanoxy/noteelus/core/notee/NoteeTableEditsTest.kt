package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// What a cell of the pane writes into its table: its own range only, and never a text that breaks the row
class NoteeTableEditsTest {

    // The table once typed is written into the cell at row and column, or null when nothing is
    private fun written(table: String, row: Int, column: Int, typed: String): String? =
        noteeCellWrite(table, row, column, typed)?.let { table.withNoteeEdits(it.edits) }

    @Test
    fun aCellChangesOnlyItsRangeAndKeepsItsSpaces() {
        assertEquals("| Quoi | Prix |\n|---|---|\n| Musée | 14 |", written("| Quoi | Prix |\n|---|---|\n| Musée | 12 |", 0, 1, "14"))
        assertEquals("| Quoi | Prix |\n|---|---|\n| Musée   |    14  |", written("| Quoi | Prix |\n|---|---|\n| Musée   |    12  |", 0, 1, "14"))
    }

    @Test
    fun anEmptyTextEmptiesTheCell() {
        assertEquals("| a | b |\n|---|---|\n| Concert |  |", written("| a | b |\n|---|---|\n| Concert | 9 |", 0, 1, ""))
    }

    @Test
    fun aTypedPipeIsWrittenEscapedAndALineEndAsASpace() {
        val table = "| a | b |\n|---|---|\n| x | y |"
        assertEquals("| a | b |\n|---|---|\n| 1 \\| 2 | y |", written(table, 0, 0, "1 | 2"))
        assertEquals("| a | b |\n|---|---|\n| 1 2 3 4 | y |", written(table, 0, 0, "1\n2\r\n3\r4"))
        assertEquals("1 \\| 2", noteeCellWrite(table, 0, 0, "1 | 2")!!.text)
    }

    @Test
    fun aCellHoldingAnEscapedPipeKeepsItAsItIs() {
        val table = "| a | b |\n|---|---|\n| x \\| y | z |"
        assertEquals("| a | b |\n|---|---|\n| x \\| yy | z |", written(table, 0, 0, "x \\| yy"))
        // A pipe inside code cuts nothing: it stays as typed
        assertEquals("| a | b |\n|---|---|\n| `b|c` | z |", written(table, 0, 0, "`b|c`"))
    }

    @Test
    fun aFormulaIsWrittenAsTypedAndNothingComputed() {
        val table = "Table: t\n| qté | prix | total |\n|---|---|---|\n| 2 | 3 | 1 |"
        assertEquals("Table: t\n| qté | prix | total |\n|---|---|---|\n| 2 | 3 | =qté * prix |", written(table, 0, 2, "=qté * prix"))
        assertEquals("Table: t\n| qté | prix | total |\n|---|---|---|\n| 2 | 3 | \\=x |", written(table, 0, 2, "\\=x"))
    }

    @Test
    fun aTableWithoutPipesAtTheEndsWritesItsCells() {
        val table = "a | b\n--- | ---\nc | d\ne | f"
        assertEquals("a | b\n--- | ---\nc | d\ne | ff", written(table, 1, 1, "ff"))
        assertEquals("a | b\n--- | ---\nc | d\nee | f", written(table, 1, 0, "ee"))
    }

    @Test
    fun aShortRowGetsItsMissingCellsAtTheEndOfItsLineInItsOwnStyle() {
        assertEquals("| a | b | c |\n|---|---|---|\n| a |  | x |", written("| a | b | c |\n|---|---|---|\n| a |", 0, 2, "x"))
        assertEquals("| a | b | c |\n|---|---|---|\n| a | x |", written("| a | b | c |\n|---|---|---|\n| a |", 0, 1, "x"))
        assertEquals("a | b | c\n---|---|---\nd |  | x |", written("a | b | c\n---|---|---\nd |", 0, 2, "x"))
        assertEquals("a | b | c | d\n---|---|---|---\nd | e |  | x", written("a | b | c | d\n---|---|---|---\nd | e", 0, 3, "x"))
        // Nothing typed in a missing cell writes nothing
        assertEquals(emptyList(), noteeCellWrite("| a | b |\n|---|---|\n| a |", 0, 1, "")!!.edits)
    }

    @Test
    fun aTextThatWouldBreakTheRowIsNotWritten() {
        // A ` that would open code over the next | of the row is escaped so the row stays whole
        assertEquals("| a | b |\n|---|---|\n| \\`x | `y |", written("| a | b |\n|---|---|\n| x | `y |", 0, 0, "`x"))
        // A first cell that starts a list item: the row would leave the table
        assertNull(written("a | b\n--- | ---\nc | d", 0, 0, "- c"))
        // A trailing \ before the | of an unpadded cell gets a space so it never escapes the closing |
        assertEquals("|a|b|\n|---|---|\n|x\\ |y|", written("|a|b|\n|---|---|\n|x|y|", 0, 0, "x\\"))
    }

    @Test
    fun aCellPastTheTableIsNotWritten() {
        assertNull(written("| a |\n|---|\n| x |", 1, 0, "y"))
        assertNull(written("| a |\n|---|\n| x |", 0, 1, "y"))
        assertNull(written("not a table", 0, 0, "y"))
    }

    @Test
    fun aHeaderIsWrittenAsACell() {
        val table = "| Quoi | Prix |\n|---|---|\n| Musée | 12 |"
        assertEquals("| Quoi | Coût |\n|---|---|\n| Musée | 12 |", written(table, -1, 1, "Coût"))
        assertEquals("| Quoi | A \\| B |\n|---|---|\n| Musée | 12 |", written(table, -1, 1, "A | B"))
        assertEquals("| Quoi |  |\n|---|---|\n| Musée | 12 |", written(table, -1, 1, ""))
        assertEquals("Quoi", noteeCellText(table, -1, 0))
        assertNull(written(table, -1, 2, "x"))
    }

    @Test
    fun theCaptionIsWrittenWhereTheTableLineHoldsIt() {
        val table = "Table: courses\n| a |\n|---|\n| 1 |"
        assertEquals("Table: dépenses\n| a |\n|---|\n| 1 |", table.withNoteeEdits(noteeCaptionWrite(table, "dépenses")!!.edits))
        assertEquals("dépenses", noteeCaptionWrite(table, "dépenses")!!.text)
        val withSettings = "table : x {id=1}\n| a |\n|---|\n| 1 |"
        assertEquals("table : y\n| a |\n|---|\n| 1 |", withSettings.withNoteeEdits(noteeCaptionWrite(withSettings, "y")!!.edits))
        assertNull(noteeCaptionWrite(table, ""))
        assertNull(noteeCaptionWrite("| a |\n|---|\n| 1 |", "x"))
        assertEquals("courses", noteeCaptionText(table))
    }

    // A key typed in a cell is not read back when it cannot change how the table reads. Whatever the
    // table and whatever is typed, that gives the very writes that reading every one back gives
    @Test
    fun aWriteNotReadBackIsTheOneReadingItBackGives() {
        val random = kotlin.random.Random(12)
        val pieces = listOf("a", "Café", "12", "=qté * prix", " ", "|", "\\|", "\\", "`", "``", "`x`", "{bg=red}", " {bg=blue}", "#", "- ", "> ", "::", ":::", "---", "1. ", "*", "**x**", "\$", "é", "\t", "{", "}", "[", "]")
        fun cellText() = (0 until random.nextInt(0, 4)).joinToString("") { pieces.random(random) }
        var fast = 0
        repeat(3_000) {
            val columns = random.nextInt(1, 4)
            val leading = random.nextBoolean()
            val closing = random.nextBoolean()
            fun line(cells: List<String>) = (if (leading) "| " else "") + cells.joinToString(" | ") + (if (closing) " |" else "")
            val rows = (0 until random.nextInt(1, 4)).map { line((0 until random.nextInt(1, columns + 1)).map { cellText() }) }
            val table = (listOf(line((1..columns).map { "h$it" }), line((1..columns).map { "---" })) + rows).joinToString("\n")
            val read = tableOf(table) ?: return@repeat
            read.rows.forEachIndexed { row, cells ->
                cells.cells.indices.forEach { column ->
                    val typed = cellText()
                    val trusted = noteeCellWrite(table, read, row, column, typed)
                    val checked = noteeCellWrite(table, read, row, column, typed, checksAll = true)
                    assertEquals(checked?.edits, trusted?.edits, "'$typed' in $row, $column of\n$table")
                    assertEquals(checked?.text, trusted?.text, "'$typed' in $row, $column of\n$table")
                    if (trusted != null && trusted.edits.isNotEmpty() && readsAlike(table, cells, column, trusted.text.trimNoteeSpaces())) fast++
                }
            }
        }
        // Most keys are letters typed between two |: they are the ones not read back
        assert(fast > 1_000) { "only $fast writes were not read back" }
    }

    // The same on tables of every shape: \r\n, \r or \n between the lines, a Table: line, a row
    // indented, cut by | of any spacing, with or without its first and last |, cells with settings,
    // and texts typed with the spaces the parser leaves out, line ends, escapes and code
    @Test
    fun aWriteNotReadBackIsTheOneReadingItBackGivesOnTablesOfEveryShape() {
        val random = kotlin.random.Random(73)
        val pieces = listOf(
            "a", "Café", "12", "=qté * prix", "=a|b", " ", "  ", "\u00A0", "\u202F", "\t", "|", "\\|", "\\", "\\=", "\\`", "`", "``", "`x`", "``y``",
            "`a|b`", "{bg=red}", " {bg=blue}", "{", "}", "{x", "#", "- ", "> ", "::", ":::", "---", ":--", "1. ", "*", "**x**", "\$", "\$x", "\${a}",
            "é", "😀", "[", "]", "[l](u)", "<!--", "-->", "~~~", "```", "Table: x", "\r", "\n", "\r\n", "\uFEFF", "\u2028", "\u0085",
        )
        fun cellText() = (0 until random.nextInt(0, 5)).joinToString("") { pieces.random(random) }
        var fast = 0
        var tables = 0
        repeat(4_000) {
            val columns = random.nextInt(1, 5)
            val end = listOf("\n", "\r\n", "\r").random(random)
            fun pad() = listOf("", " ", "  ").random(random)
            fun line(cells: List<String>, leading: Boolean, closing: Boolean, indent: String = "") = buildString {
                append(indent)
                if (leading) append("|").append(pad())
                cells.forEachIndexed { index, cell ->
                    if (index > 0) append(pad()).append("|").append(pad())
                    append(cell)
                }
                if (closing) append(pad()).append("|")
            }
            val head = line((1..columns).map { "h$it" }, random.nextBoolean(), random.nextBoolean())
            val delimiter = line((1..columns).map { listOf("---", ":--", "--:", ":-:").random(random) }, random.nextBoolean(), random.nextBoolean())
            val rows = (0 until random.nextInt(1, 5)).map {
                // Cells with no line end in them, as a row holds them: one more cell than the header at times
                val cells = (0 until random.nextInt(1, columns + 2)).map { cellText().replace("\r", "").replace("\n", "") }
                line(cells, random.nextInt(4) != 0, random.nextBoolean(), indent = if (random.nextInt(8) == 0) " " else "")
            }
            val caption = if (random.nextInt(3) == 0) listOf("Table: courses${if (random.nextBoolean()) " {w=50%}" else ""}") else emptyList()
            val table = (caption + listOf(head, delimiter) + rows).joinToString(end)
            val read = tableOf(table) ?: return@repeat
            tables++
            read.rows.forEachIndexed { row, cells ->
                cells.cells.indices.forEach { column ->
                    val typed = cellText()
                    val trusted = noteeCellWrite(table, read, row, column, typed)
                    val checked = noteeCellWrite(table, read, row, column, typed, checksAll = true)
                    val shown = "'$typed' in $row, $column of\n$table".replace("\r", "\\r")
                    assertEquals(checked?.edits, trusted?.edits, shown)
                    assertEquals(checked?.text, trusted?.text, shown)
                    if (trusted != null && trusted.edits.isNotEmpty() && readsAlike(table, cells, column, trusted.text.trimNoteeSpaces())) fast++
                }
            }
        }
        assert(tables > 2_000) { "only $tables tables were read" }
        assert(fast > 1_000) { "only $fast writes were not read back" }
    }
}
