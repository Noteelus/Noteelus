package com.melanoxy.noteelus.notee

// What the pane writes for a rectangle of a table's cells, and how it reads and writes the
// clipboard's tab-separated text: pure functions, as for the table's other edits

// A rectangle of a table's rows, its four sides included. Rows count from 0 under the header
data class NoteeCellRect(val top: Int, val left: Int, val bottom: Int, val right: Int) {
    operator fun contains(cell: Pair<Int, Int>) = cell.first in top..bottom && cell.second in left..right

    companion object {
        // The rectangle between two cells, whichever way they lie
        fun between(a: Pair<Int, Int>, b: Pair<Int, Int>) =
            NoteeCellRect(minOf(a.first, b.first), minOf(a.second, b.second), maxOf(a.first, b.first), maxOf(a.second, b.second))
    }
}

// ---- THE CLIPBOARD ----

// The cells of tab-separated text, line by line, as a spreadsheet copies them. A cell that starts
// with " is quoted as Excel and Numbers write it: "" is one ", and a tab or a line end inside it is
// its own. A quote that is never closed is text. \r\n, \r and \n each end a line, and the line end
// that ends the text ends its last line: it starts no empty one
fun noteePastedCells(text: String): List<List<String>> {
    if (text.isEmpty()) return emptyList()
    val lines = mutableListOf<List<String>>()
    var line = mutableListOf<String>()
    var index = 0
    while (true) {
        val (cell, end) = if (text.getOrNull(index) == '"') quotedCellAt(text, index) ?: plainCellAt(text, index) else plainCellAt(text, index)
        line += cell
        index = end
        if (index >= text.length) {
            lines += line
            break
        }
        if (text[index] == '\t') {
            index++
            continue
        }
        // A line end
        index += if (text.startsWith("\r\n", index)) 2 else 1
        lines += line
        line = mutableListOf()
        if (index >= text.length) break
    }
    return lines
}

// A cell up to the next tab or line end, as it is
private fun plainCellAt(text: String, start: Int): Pair<String, Int> {
    var end = start
    while (end < text.length && text[end] != '\t' && text[end] != '\n' && text[end] != '\r') end++
    return text.substring(start, end) to end
}

// A cell between quotes, from its opening one, and where it ends: what follows its closing quote up
// to the next tab or line end is its own too, as Excel reads it. Null when no quote closes it
private fun quotedCellAt(text: String, start: Int): Pair<String, Int>? {
    val cell = StringBuilder()
    var index = start + 1
    while (index < text.length) {
        val char = text[index]
        if (char == '"') {
            if (text.startsWith("\"\"", index)) {
                cell.append('"')
                index += 2
                continue
            }
            val (rest, end) = plainCellAt(text, index + 1)
            return cell.append(rest).toString() to end
        }
        cell.append(char)
        index++
    }
    return null
}

// The cells as tab-separated lines, as a spreadsheet reads them. A cell that holds a quote, a tab
// or a line end is quoted, its quotes doubled, so that it pastes back as one cell
fun noteeCopiedCells(cells: List<List<String>>): String =
    cells.joinToString("\n") { line ->
        line.joinToString("\t") { cell ->
            if (cell.any { it == '"' || it == '\t' || it == '\n' || it == '\r' }) "\"" + cell.replace("\"", "\"\"") + "\"" else cell
        }
    }

// ---- WRITES ----

// The cells pasted from the cell at row and column, rightwards and downwards, one cell each. The
// columns past the table's last one are left out: a paste never adds one. The rows past the
// table's are added, empty but for what is pasted, before its footer when it has one, so that the
// totals stay last: a paste that starts above the footer never writes into it. A pasted cell holds
// one line: its line ends and tabs are spaces, and a | is written \|. Null when the table would not
// read as the paste means: nothing is written then, not part of it
fun noteeCellsPasted(table: String, row: Int, column: Int, cells: List<List<String>>): List<NoteeEdit>? {
    val read = tableOf(table) ?: return null
    if (row !in read.rows.indices || column !in read.columns.indices) return null
    val width = read.columns.size - column
    val lines = cells.map { line -> line.take(width).map { it.asPastedCell() } }
    // The rows a paste can write into: up to the footer when it starts above it
    val footer = noteeRowAddedIndex(table) ?: return null
    val end = if (row < footer) footer else read.rows.size
    val existing = minOf(lines.size, end - row)
    val writes = mutableMapOf<Pair<Int, Int>, String>()
    for (line in 0 until existing) {
        lines[line].forEachIndexed { at, text -> writes[row + line to column + at] = text }
    }
    val added = lines.drop(existing).map { line -> List(read.columns.size) { at -> line.getOrNull(at - column) ?: "" } }
    return cellsWritten(table, read, writes, added, addedAt = end)
}

// The rows under the rectangle's top one get its text, column by column, as it is typed: a formula
// reads its own row's columns, so =qté * prix works on every row
fun noteeCellsFilledDown(table: String, rect: NoteeCellRect): List<NoteeEdit>? {
    val read = tableOf(table) ?: return null
    val area = rect.within(read) ?: return null
    val writes = mutableMapOf<Pair<Int, Int>, String>()
    for (column in area.left..area.right) {
        val top = read.rows[area.top].cells[column].text
        for (row in area.top + 1..area.bottom) writes[row to column] = top
    }
    return cellsWritten(table, read, writes)
}

// The rectangle's cells emptied
fun noteeCellsCleared(table: String, rect: NoteeCellRect): List<NoteeEdit>? {
    val read = tableOf(table) ?: return null
    val area = rect.within(read) ?: return null
    val writes = mutableMapOf<Pair<Int, Int>, String>()
    for (row in area.top..area.bottom) for (column in area.left..area.right) writes[row to column] = ""
    return cellsWritten(table, read, writes)
}

// The part of the rectangle the table has, null when it has none of it: an Annuler can take rows
// away under a selection
private fun NoteeCellRect.within(read: NoteeBlock.Table): NoteeCellRect? {
    val area = NoteeCellRect(maxOf(top, 0), maxOf(left, 0), minOf(bottom, read.rows.lastIndex), minOf(right, read.columns.lastIndex))
    return area.takeIf { it.top <= it.bottom && it.left <= it.right }
}

// A pasted cell as one cell of a row: a line end or a tab is a space, a | is \|, and the spaces
// around it are left out, as the parser leaves them out
private fun String.asPastedCell(): String =
    replace("\r\n", " ").map { if (it == '\n' || it == '\r' || it == '\t') ' ' else it }.joinToString("")
        .withEscapedNoteePipes().trimNoteeSpaces()

// The edits that write each cell its text, row and column, and add the rows after the row at addedAt
// (its number once added), each as many cells as there are columns. One edit per cell the lines
// already write, as typing in it does; the cells a short row lacks are added at the end of its line,
// in its style, up to its last one that is not empty; the added rows are one edit. Null when the
// table, written, would not read as these cells: its caption, its columns and every other cell as
// they were. Empty when every cell already holds its text
private fun cellsWritten(
    table: String,
    read: NoteeBlock.Table,
    writes: Map<Pair<Int, Int>, String>,
    added: List<List<String>> = emptyList(),
    addedAt: Int = read.rows.size,
): List<NoteeEdit>? {
    val edits = mutableListOf<NoteeEdit>()
    writes.keys.map { it.first }.distinct().sorted().forEach { row ->
        val line = read.rows[row]
        val beyond = mutableMapOf<Int, String>()
        writes.filterKeys { it.first == row }.forEach { (cell, text) ->
            val column = cell.second
            if (column < line.writtenCells) {
                val written = line.cells[column]
                if (written.text != text) edits += cellEdit(table, written, text)
            } else if (text.isNotEmpty()) {
                beyond[column] = text
            }
        }
        if (beyond.isNotEmpty()) {
            val missing = (line.writtenCells..beyond.keys.max()).map { beyond[it] ?: "" }
            // After the last cell its line writes, spaces apart, a | closes the row or nothing does
            var after = line.cells[line.writtenCells - 1].end
            while (after < line.end && table[after].isNoteeSpace()) after++
            val isClosed = after < line.end && table[after] == '|'
            val cells = missing.map { if (it.isEmpty()) " " else " $it" }
            edits += NoteeEdit(line.end, line.end, if (isClosed) cells.joinToString("") { "$it |" } else cells.joinToString("") { " |$it" })
        }
    }
    if (added.isNotEmpty()) {
        val eol = lineEndOf(table)
        val lines = added.joinToString(eol) { cells -> "|" + cells.joinToString("|") { if (it.isEmpty()) "  " else " $it " } + "|" }
        edits += if (addedAt < read.rows.size) {
            NoteeEdit(read.rows[addedAt].start, read.rows[addedAt].start, lines + eol)
        } else {
            NoteeEdit(read.rows.last().end, read.rows.last().end, eol + lines)
        }
    }
    // The added rows after the last row land where its missing cells do: one edit, cells first
    val merged = edits.sortedBy { it.start }.fold(mutableListOf<NoteeEdit>()) { list, edit ->
        val last = list.lastOrNull()
        if (last != null && last.start == last.end && edit.start == edit.end && last.start == edit.start) {
            list[list.lastIndex] = NoteeEdit(last.start, last.end, last.text + edit.text)
        } else {
            list += edit
        }
        list
    }
    if (merged.isEmpty()) return merged
    if (!merged.areApartWithin(table.length)) return null
    val written = tableOf(table.withNoteeEdits(merged)) ?: return null
    val expected = read.rows.mapIndexed { row, line ->
        line.cells.mapIndexed { column, cell -> writes[row to column] ?: cell.text }
    }.toMutableList().apply { addAll(addedAt, added) }
    val isAsMeant = written.caption?.text == read.caption?.text &&
        written.columns.map { it.header.text to it.alignment } == read.columns.map { it.header.text to it.alignment } &&
        written.rows.map { line -> line.cells.map { it.text } } == expected
    return merged.takeIf { isAsMeant }
}

// The cell's text replaced. An empty cell, as |  |, gets its text between its two spaces, as | x |,
// and not after them
private fun cellEdit(table: String, cell: NoteeTableCell, text: String): NoteeEdit {
    val isBetweenSpaces = cell.start == cell.end && cell.start >= 2 && table[cell.start - 1] == ' ' && table[cell.start - 2] == ' '
    return if (isBetweenSpaces && text.isNotEmpty()) NoteeEdit(cell.start - 1, cell.end, "$text ") else NoteeEdit(cell.start, cell.end, text)
}

// The table's own line end, for the lines it adds
private fun lineEndOf(table: String): String {
    val at = table.indexOfFirst { it == '\n' || it == '\r' }
    return if (at < 0) "\n" else if (table.startsWith("\r\n", at)) "\r\n" else table[at].toString()
}
