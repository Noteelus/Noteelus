package com.melanoxy.noteelus.notee

// What the rendered pane writes into a table: pure functions from the table's text to the edits

// What a cell writes: the edits to the table's text, none when the cell already holds it, and the
// text the cell shows, which can have a \ more than what was typed
class NoteeCellWrite(val edits: List<NoteeEdit>, val text: String)

// Writes typed into the cell at row and column of the table that is this text, as the parser
// gives its range: the spaces around it stay, so that another device sees a one-cell change, and
// the spaces around what is typed are left out, as the parser leaves them out. A line end is
// written as a space, a | that would cut the row as \|, and a ` that would cross a cell border
// as \`. Null when what is typed would still change another cell or the shape of the table:
// nothing is written then
fun noteeCellWrite(table: String, row: Int, column: Int, typed: String): NoteeCellWrite? =
    tableOf(table)?.let { read -> noteeCellWrite(table, read, row, column, typed) }

// The same with read, the table this text is, already in hand. A text that cannot change how the
// row reads is not read back, so that a key typed in a cell reads no table. checksAll reads every
// write back, for the test that holds both ways to the same writes
internal fun noteeCellWrite(table: String, read: NoteeBlock.Table, row: Int, column: Int, typed: String, checksAll: Boolean = false): NoteeCellWrite? {
    if (row == NOTEE_HEADER_ROW) return noteeHeaderWrite(table, read, column, typed)
    if (column !in read.rows.getOrNull(row)?.cells?.indices ?: return null) return null
    val cell = read.rows[row].cells[column]
    return firstValidCellWrite(cell.text, typed) { shown ->
        val text = shown.trimNoteeSpaces()
        val edits = cellEditsOf(table, read.rows[row], column, text)
        val ok = if (edits.isEmpty()) {
            true
        } else if (!checksAll) {
            readsAlike(table, read.rows[row], column, text) ||
                rowReadsBack(table, read, row, column, text, edits)
                ?: readsBack(tableOf(table.withNoteeEdits(edits)), read, row, column, text)
        } else {
            readsBack(tableOf(table.withNoteeEdits(edits)), read, row, column, text)
        }
        if (ok) NoteeCellWrite(edits, shown) else null
    }
}

// Whether the table reads the same once text replaces the cell's text, but for that cell: a cell
// its line writes, with or without {settings}, on a line that starts with a |, so that no text of
// it can start another part, and a text without what cuts or reads a row: | \ ` { } and line ends.
// The | around the cell then cut the line where they did. Any other write is read back
internal fun readsAlike(table: String, row: NoteeTableRow, column: Int, text: String): Boolean {
    val cell = row.cells.getOrNull(column) ?: return false
    if (text.isEmpty() || column >= row.writtenCells || table.getOrNull(row.start) != '|') return false
    if (cell.settings != null && cell.text.isEmpty()) return false
    return text.none { it == '|' || it == '\\' || it == '`' || it == '{' || it == '}' || it < ' ' }
}

// Verifies a single-row cell edit against a minimal synthetic 1-row table instead of re-parsing the
// entire table. Returns null if the edit spans outside the row or introduces line breaks, so the
// caller falls back to full readsBack.
private fun rowReadsBack(
    table: String,
    before: NoteeBlock.Table,
    row: Int,
    column: Int,
    text: String,
    edits: List<NoteeEdit>,
): Boolean? {
    val rowObj = before.rows[row]
    if (edits.any { it.start < rowObj.start || it.end > rowObj.end || '\n' in it.text || '\r' in it.text }) {
        return null
    }
    val rowLine = table.substring(rowObj.start, rowObj.end)
    if ('\n' in rowLine || '\r' in rowLine) return null
    val shiftedEdits = edits.map { NoteeEdit(it.start - rowObj.start, it.end - rowObj.start, it.text) }
    val editedRowLine = rowLine.withNoteeEdits(shiftedEdits)
    val colCount = before.columns.size
    val synthetic = buildString(colCount * 10 + editedRowLine.length + 8) {
        append('|')
        repeat(colCount) { append(" h |") }
        append('\n')
        append('|')
        repeat(colCount) { append(" --- |") }
        append('\n')
        append(editedRowLine)
    }
    val written = parseNoteeBlocksUnprobed(synthetic).singleOrNull() as? NoteeBlock.Table ?: return false
    if (written.columns.size != colCount || written.rows.size != 1) return false
    val writtenCells = written.rows[0].cells
    if (writtenCells.size != rowObj.cells.size) return false
    val expectedEdited = text.trimNoteeSpaces()
    for (at in writtenCells.indices) {
        val expected = if (at == column) expectedEdited else rowObj.cells[at].text
        if (writtenCells[at].text != expected) return false
    }
    return true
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
    return firstValidCellWrite(header.text, typed) { shown ->
        val text = shown.trimNoteeSpaces()
        val edits = if (header.text == text) emptyList() else listOf(contentEditOf(table, header, text))
        if (edits.isEmpty() || headerReadsBack(tableOf(table.withNoteeEdits(edits)), read, column, text)) {
            NoteeCellWrite(edits, shown)
        } else {
            null
        }
    }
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
    var colon = -1
    for (i in 0 until end) if (table[i] == ':') { colon = i; break }
    if (colon < 0) return null
    var start = colon + 1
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

// Tries plain (with whole \| units preserved), then pipe-escaped, and only after both fail,
// pipe-escaped with bare backticks escaped so an open ` never swallows a cell border
private inline fun firstValidCellWrite(
    held: String,
    typed: String,
    tryCandidate: (shown: String) -> NoteeCellWrite?,
): NoteeCellWrite? {
    val plain = noteeCellWithWholePipeUnits(held, typed.withLineEndsAsSpaces())
    tryCandidate(plain)?.let { return it }
    val pipeEscaped = plain.withEscapedNoteePipes()
    if (pipeEscaped != plain) tryCandidate(pipeEscaped)?.let { return it }
    for (candidate in noteeBacktickCandidates(held, pipeEscaped)) {
        tryCandidate(candidate)?.let { return it }
    }
    return null
}

// Keeps every \| unit of held whole when typed edits only one half of it: deleting or replacing a
// half takes the whole unit, and an insertion between \ and | goes before the unit
internal fun noteeCellWithWholePipeUnits(held: String, typed: String): String {
    if ('|' !in held || '\\' !in held) return typed
    val unitStarts = pipeUnitStartsOf(held)
    if (unitStarts.isEmpty()) return typed

    val (prefix, suffix) = commonPrefixSuffix(held, typed)
    if (!splitsPipeUnit(held.length, prefix, suffix, unitStarts)) return typed

    // Keep typed as is when matching from the end leaves every unit of held intact
    val (suffixPrefix, suffixFirst) = commonSuffixPrefix(held, typed)
    if (!splitsPipeUnit(held.length, suffixPrefix, suffixFirst, unitStarts)) return typed

    val start = prefix
    val end = held.length - suffix
    val replacement = typed.substring(prefix, typed.length - suffix)
    if (start == end) return held.replaceRange(start - 1, start - 1, replacement)
    val widenedStart = if ((start - 1) in unitStarts) start - 1 else start
    val widenedEnd = if ((end - 1) in unitStarts) end + 1 else end
    return held.replaceRange(widenedStart, widenedEnd, replacement)
}

// Candidate strings for text with some of its bare backticks escaped, tried when bare backticks
// cross a cell pipe: changed range first, each remaining bare backtick alone, then all of them
private fun noteeBacktickCandidates(held: String, text: String): List<String> {
    if ('`' !in text) return emptyList()
    val bare = bareBacktickIndicesOf(text)
    if (bare.isEmpty()) return emptyList()

    val (prefix, suffix) = commonPrefixSuffix(held, text)
    val changedRange = prefix until (text.length - suffix)
    val inRange = bare.filter { it in changedRange }
    val outsideRange = bare.filter { it !in changedRange }

    val candidates = ArrayList<String>(8)
    if (inRange.isNotEmpty()) candidates += withEscapedBackticksAt(text, inRange)
    for (index in outsideRange) {
        if (candidates.size >= 7) break
        val candidate = withEscapedBackticksAt(text, listOf(index))
        if (candidate !in candidates) candidates += candidate
    }
    val allEscaped = withEscapedBackticksAt(text, bare)
    if (allEscaped !in candidates) candidates += allEscaped
    return candidates
}

private fun splitsPipeUnit(heldLength: Int, prefix: Int, suffix: Int, unitStarts: List<Int>): Boolean {
    val start = prefix
    val end = heldLength - suffix
    return if (start == end) (start - 1) in unitStarts else (start - 1) in unitStarts || (end - 1) in unitStarts
}

private fun commonPrefixSuffix(a: String, b: String): Pair<Int, Int> {
    var prefix = 0
    val minLength = minOf(a.length, b.length)
    while (prefix < minLength && a[prefix] == b[prefix]) prefix++
    var suffix = 0
    while (suffix < minLength - prefix && a[a.length - 1 - suffix] == b[b.length - 1 - suffix]) suffix++
    return prefix to suffix
}

private fun commonSuffixPrefix(a: String, b: String): Pair<Int, Int> {
    var suffix = 0
    val minLength = minOf(a.length, b.length)
    while (suffix < minLength && a[a.length - 1 - suffix] == b[b.length - 1 - suffix]) suffix++
    var prefix = 0
    while (prefix < minLength - suffix && a[prefix] == b[prefix]) prefix++
    return prefix to suffix
}

private inline fun scanCellPairs(text: String, onEscape: (index: Int) -> Unit, onPlain: (index: Int) -> Unit) {
    var index = 0
    while (index < text.length) {
        if (text[index] == '\\' && index + 1 < text.length && text[index + 1] in ASCII_PUNCTUATION) {
            onEscape(index)
            index += 2
        } else {
            onPlain(index)
            index++
        }
    }
}

private fun pipeUnitStartsOf(text: String): List<Int> {
    val starts = mutableListOf<Int>()
    scanCellPairs(text, onEscape = { if (text[it + 1] == '|') starts += it }, onPlain = {})
    return starts
}

private fun bareBacktickIndicesOf(text: String): List<Int> {
    val indices = mutableListOf<Int>()
    scanCellPairs(text, onEscape = {}, onPlain = { if (text[it] == '`') indices += it })
    return indices
}

private fun withEscapedBackticksAt(text: String, indices: List<Int>): String {
    val set = indices.toSet()
    return buildString(text.length + set.size) {
        text.forEachIndexed { index, ch ->
            if (index in set) append('\\')
            append(ch)
        }
    }
}
