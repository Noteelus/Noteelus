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
fun noteeCellWrite(table: String, row: Int, column: Int, typed: String): NoteeCellWrite? =
    tableOf(table)?.let { read -> noteeCellWrite(table, read, row, column, typed) }

// The same with read, the table this text is, already in hand. A text that cannot change how the
// row reads is not read back, so that a key typed in a cell reads no table. checksAll reads every
// write back, for the test that holds both ways to the same writes
internal fun noteeCellWrite(table: String, read: NoteeBlock.Table, row: Int, column: Int, typed: String, checksAll: Boolean = false): NoteeCellWrite? {
    if (row == NOTEE_HEADER_ROW) return noteeHeaderWrite(table, read, column, typed)
    if (column !in read.rows.getOrNull(row)?.cells?.indices ?: return null) return null
    val plain = typed.withLineEndsAsSpaces()
    // As typed first, so that a | inside `code` stays as it is, then with each | escaped
    for (shown in listOf(plain, plain.withEscapedNoteePipes()).distinct()) {
        val text = shown.trimNoteeSpaces()
        val edits = cellEditsOf(table, read.rows[row], column, text)
        if (edits.isEmpty() || !checksAll && readsAlike(table, read.rows[row], column, text) ||
            readsBack(tableOf(table.withNoteeEdits(edits)), read, row, column, text)
        ) {
            return NoteeCellWrite(edits, shown)
        }
    }
    return null
}

// Whether the table reads the same once text replaces the cell's text, but for that cell: a cell
// its line writes, without {settings}, on a line that starts with a |, so that no text of it can
// start another part, and a text without what cuts or reads a row: | \ ` { } and line ends. The |
// around the cell then cut the line where they did. Any other write is read back
internal fun readsAlike(table: String, row: NoteeTableRow, column: Int, text: String): Boolean {
    val cell = row.cells.getOrNull(column) ?: return false
    return text.isNotEmpty() && column < row.writtenCells && cell.settings == null && table.getOrNull(row.start) == '|' &&
        text.none { it == '|' || it == '\\' || it == '`' || it == '{' || it == '}' || it < ' ' }
}

// What the cell at row and column of the table that is this text holds, as the parser reads it: \|
// and \= in, without the spaces around it. Null when there is no such cell
fun noteeCellText(table: String, row: Int, column: Int): String? = tableOf(table)?.let { read -> noteeCellText(read, row, column) }

// The same with read, the table, already in hand
internal fun noteeCellText(read: NoteeBlock.Table, row: Int, column: Int): String? {
    return if (row == NOTEE_HEADER_ROW) read.columns.getOrNull(column)?.header?.text else read.rows.getOrNull(row)?.cells?.getOrNull(column)?.text
}

// The row number of the header, which is written as a cell: the rows under it count from 0
const val NOTEE_HEADER_ROW = -1

// The row number the pane gives the Table: line, which is written as a cell too
const val NOTEE_CAPTION_ROW = -2

// A header cell is written as a body cell is. An empty header is fine: the column has no name then
private fun noteeHeaderWrite(table: String, read: NoteeBlock.Table, column: Int, typed: String): NoteeCellWrite? {
    val header = read.columns.getOrNull(column)?.header ?: return null
    val plain = typed.withLineEndsAsSpaces()
    for (shown in listOf(plain, plain.withEscapedNoteePipes()).distinct()) {
        val text = shown.trimNoteeSpaces()
        val edits = if (header.text == text) emptyList() else listOf(contentEditOf(table, header, text))
        if (edits.isEmpty() || headerReadsBack(tableOf(table.withNoteeEdits(edits)), read, column, text)) return NoteeCellWrite(edits, shown)
    }
    return null
}

// Whether the table, written, is the one it was but for the header of this column
private fun headerReadsBack(written: NoteeBlock.Table?, before: NoteeBlock.Table, column: Int, text: String): Boolean {
    if (written == null || written.caption != before.caption || written.rows.size != before.rows.size) return false
    if (written.columns.size != before.columns.size) return false
    val headers = before.columns.mapIndexed { at, it -> if (at == column) text else it.header.text }
    if (written.columns.map { it.header.text } != headers) return false
    if (written.columns.map { it.alignment } != before.columns.map { it.alignment }) return false
    return written.rows.indices.all { index -> written.rows[index].cells.map { it.text } == before.rows[index].cells.map { it.text } }
}

// Writes typed as the text of the Table: line, its {settings} included, as the line holds it. Null
// when the table has no caption, when nothing is typed (the line would stop being a caption), or
// when the table would not read as it did
fun noteeCaptionWrite(table: String, typed: String): NoteeCellWrite? {
    val read = tableOf(table) ?: return null
    val range = noteeCaptionRange(table) ?: return null
    val shown = typed.withLineEndsAsSpaces()
    val text = shown.trimNoteeSpaces()
    if (text.isEmpty()) return null
    if (table.substring(range.first, range.last + 1) == text) return NoteeCellWrite(emptyList(), shown)
    val edit = NoteeEdit(range.first, range.last + 1, text)
    val written = tableOf(table.withNoteeEdits(listOf(edit))) ?: return null
    val isSame = written.caption?.text == text.withoutNoteeSettings() && written.columns.size == read.columns.size &&
        written.rows.size == read.rows.size &&
        written.columns.map { it.header.text to it.alignment } == read.columns.map { it.header.text to it.alignment } &&
        written.rows.indices.all { row -> written.rows[row].cells.map { it.text } == read.rows[row].cells.map { it.text } }
    return if (isSame) NoteeCellWrite(listOf(edit), shown) else null
}

// What the Table: line holds after its colon, as typed, without the spaces around it
fun noteeCaptionText(table: String): String? = noteeCaptionText(table, tableOf(table))

// The same with read, the table this text is, already in hand
internal fun noteeCaptionText(table: String, read: NoteeBlock.Table?): String? =
    noteeCaptionRange(table, read)?.let { table.substring(it.first, it.last + 1) }

// Where the text of the Table: line is, null when the table has no such line
fun noteeCaptionRange(table: String): IntRange? = noteeCaptionRange(table, tableOf(table))

internal fun noteeCaptionRange(table: String, read: NoteeBlock.Table?): IntRange? {
    if (read?.caption == null) return null
    var end = 0
    while (end < table.length && table[end] != '\n' && table[end] != '\r') end++
    var start = table.indexOf(':').takeIf { it in 0 until end }?.plus(1) ?: return null
    while (start < end && table[start].isNoteeSpace()) start++
    while (end > start && table[end - 1].isNoteeSpace()) end--
    return start until end
}

// The table this text is, alone
internal fun tableOf(text: String): NoteeBlock.Table? =
    parseNoteeBlocks(text).filter { it !is NoteeBlock.Blank }.singleOrNull() as? NoteeBlock.Table

// The cell's range replaced. A cell past the ones its line writes gets the missing cells first, at
// the end of the line, where the parser puts them, in the row's own style: | a | + x in the third
// column is | a |  | x |, and a | b + x in the third column is a | b | x
internal fun cellEditsOf(table: String, row: NoteeTableRow, column: Int, text: String): List<NoteeEdit> {
    val cell = row.cells[column]
    if (column < row.writtenCells) {
        return if (cell.text == text) emptyList() else listOf(contentEditOf(table, cell, text))
    }
    if (text.isEmpty()) return emptyList()
    val missing = column - row.writtenCells // the empty cells before this one
    // After the last cell its line writes, spaces apart, a | closes the row or nothing does
    var after = row.cells[row.writtenCells - 1].writtenEnd
    while (after < row.end && table[after].isNoteeSpace()) after++
    val isClosed = after < row.end && table[after] == '|'
    val added = if (isClosed) "  |".repeat(missing) + " $text |" else " |" + "  |".repeat(missing) + " $text"
    return listOf(NoteeEdit(row.end, row.end, added))
}

// The cell's text replaced. A cell with settings keeps them, a space apart from its text, and
// a closing odd run of \ directly before | gets a space so it never escapes the cell's pipe
private fun contentEditOf(table: String, cell: NoteeTableCell, text: String): NoteeEdit {
    if (cell.settings != null) return cellEdit(table, cell, text)
    val written = if (table.getOrNull(cell.end) == '|' && text.endsWithOddBackslashes()) "$text " else text
    return NoteeEdit(cell.start, cell.end, written)
}

private fun String.endsWithOddBackslashes(): Boolean {
    var count = 0
    var index = length - 1
    while (index >= 0 && this[index] == '\\') {
        count++
        index--
    }
    return count % 2 == 1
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
internal fun String.withEscapedNoteePipes(): String = buildString {
    var index = 0
    while (index < this@withEscapedNoteePipes.length) {
        val char = this@withEscapedNoteePipes[index]
        when {
            char == '\\' && index + 1 < this@withEscapedNoteePipes.length && this@withEscapedNoteePipes[index + 1] in ASCII_PUNCTUATION -> {
                append(char).append(this@withEscapedNoteePipes[index + 1])
                index++
            }
            char == '|' -> append("\\|")
            else -> append(char)
        }
        index++
    }
}
