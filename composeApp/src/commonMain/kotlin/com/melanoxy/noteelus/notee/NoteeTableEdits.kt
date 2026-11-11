package com.melanoxy.noteelus.notee

// What the rendered pane writes into a table: pure functions from the table's text to the edits

// What a cell writes: the edits to the table's text, none when the cell already holds it, and the
// text the cell shows, which can have a \ more than what was typed
class NoteeCellWrite(val edits: List<NoteeEdit>, val text: String)

// Writes typed into the cell at row and column of the table that is this text, as the parser
// gives its range: the spaces around it stay, so that another device sees a one-cell change, and
// the spaces around what is typed are left out, as the parser leaves them out. A line end is
// written as a space, and a | that would cut the row as \|. Null when what is typed would still
// change another cell or the shape of the table, as a ` that opens code over the next |: nothing
// is written then
fun noteeCellWrite(table: String, row: Int, column: Int, typed: String): NoteeCellWrite? {
    val read = tableOf(table) ?: return null
    if (column !in read.rows.getOrNull(row)?.cells?.indices ?: return null) return null
    val plain = typed.withLineEndsAsSpaces()
    // As typed first, so that a | inside `code` stays as it is, then with each | escaped
    for (shown in listOf(plain, plain.withEscapedPipes()).distinct()) {
        val text = shown.trimNoteeSpaces()
        val edits = cellEditsOf(table, read.rows[row], column, text)
        if (edits.isEmpty() || readsBack(tableOf(table.withNoteeEdits(edits)), read, row, column, text)) {
            return NoteeCellWrite(edits, shown)
        }
    }
    return null
}

// What the cell at row and column of the table that is this text holds, as the parser reads it: \|
// and \= in, without the spaces around it. Null when there is no such cell
fun noteeCellText(table: String, row: Int, column: Int): String? =
    tableOf(table)?.rows?.getOrNull(row)?.cells?.getOrNull(column)?.text

// The table this text is, alone
private fun tableOf(text: String): NoteeBlock.Table? =
    parseNoteeBlocks(text).filter { it !is NoteeBlock.Blank }.singleOrNull() as? NoteeBlock.Table

// The cell's range replaced. A cell past the ones its line writes gets the missing cells first, at
// the end of the line, where the parser puts them, in the row's own style: | a | + x in the third
// column is | a |  | x |, and a | b + x in the third column is a | b | x
private fun cellEditsOf(table: String, row: NoteeTableRow, column: Int, text: String): List<NoteeEdit> {
    val cell = row.cells[column]
    if (column < row.writtenCells) {
        return if (cell.text == text) emptyList() else listOf(NoteeEdit(cell.start, cell.end, text))
    }
    if (text.isEmpty()) return emptyList()
    val missing = column - row.writtenCells // the empty cells before this one
    // After the last cell its line writes, spaces apart, a | closes the row or nothing does
    var after = row.cells[row.writtenCells - 1].end
    while (after < row.end && table[after].isNoteeSpace()) after++
    val isClosed = after < row.end && table[after] == '|'
    val added = if (isClosed) "  |".repeat(missing) + " $text |" else " |" + "  |".repeat(missing) + " $text"
    return listOf(NoteeEdit(row.end, row.end, added))
}

// Whether the table, written, still has its caption, its columns and its rows, every cell as it
// was but this one, which holds text without the spaces around it
private fun readsBack(written: NoteeBlock.Table?, before: NoteeBlock.Table, row: Int, column: Int, text: String): Boolean {
    if (written == null || written.caption != before.caption || written.rows.size != before.rows.size) return false
    if (written.columns.map { it.header.text to it.alignment } != before.columns.map { it.header.text to it.alignment }) return false
    return written.rows.indices.all { index ->
        val expected = before.rows[index].cells.mapIndexed { at, cell -> if (index == row && at == column) text.trimNoteeSpaces() else cell.text }
        written.rows[index].cells.map { it.text } == expected
    }
}

// A line end, of any of the three kinds, as one space: a cell holds one line
private fun String.withLineEndsAsSpaces() = replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ')

// Each | with a \ before it, but the ones a \ already escapes
private fun String.withEscapedPipes(): String = buildString {
    var index = 0
    while (index < this@withEscapedPipes.length) {
        val char = this@withEscapedPipes[index]
        when {
            char == '\\' && index + 1 < this@withEscapedPipes.length && this@withEscapedPipes[index + 1] in ASCII_PUNCTUATION -> {
                append(char).append(this@withEscapedPipes[index + 1])
                index++
            }
            char == '|' -> append("\\|")
            else -> append(char)
        }
        index++
    }
}
