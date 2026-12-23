package com.melanoxy.noteelus.core.notee

// What the rendered pane writes to add, remove, move or align the rows and columns of a table: pure
// functions from the table's own text to the edits, in its offsets. A table is its text alone, from
// its Table: line or its header line to its last row, with no line end at the end. Each function
// keeps the table's style, and gives null when the action is impossible or when the table written
// would not read as the action means. An empty list means the table is already as asked

// ---- ROWS ----

// A new empty row above or below the row. Its pipes are always written at both ends, since an
// empty cell cannot be told from a missing one without them
fun noteeRowInserted(table: String, row: Int, below: Boolean): List<NoteeEdit>? {
    val shape = shapeOf(table) ?: return null
    val at = shape.block.rows.getOrNull(row) ?: return null
    val line = shape.emptyRow()
    val edit = if (below) NoteeEdit(at.end, at.end, shape.eol + line) else NoteeEdit(at.start, at.start, line + shape.eol)
    return shape.checked(listOf(edit), rows = shape.block.rows.size + 1)
}

// The row repeated under itself, as it is
fun noteeRowDuplicated(table: String, row: Int): List<NoteeEdit>? {
    val shape = shapeOf(table) ?: return null
    val at = shape.block.rows.getOrNull(row) ?: return null
    return shape.checked(listOf(NoteeEdit(at.end, at.end, shape.eol + table.substring(at.start, at.end))), rows = shape.block.rows.size + 1)
}

// The row's line and one line end: the one after it, or the one before it for the last line
fun noteeRowDeleted(table: String, row: Int): List<NoteeEdit>? {
    val shape = shapeOf(table) ?: return null
    val rows = shape.block.rows
    val at = rows.getOrNull(row) ?: return null
    val edit = if (row + 1 < rows.size) NoteeEdit(at.start, rows[row + 1].start, "")
    else NoteeEdit(at.start - (if (table.startsWith("\r\n", at.start - 2)) 2 else 1), at.end, "")
    return shape.checked(listOf(edit), rows = rows.size - 1)
}

// The row swapped with the one below it or above it
fun noteeRowMoved(table: String, row: Int, down: Boolean): List<NoteeEdit>? {
    val shape = shapeOf(table) ?: return null
    val upper = if (down) row else row - 1
    val a = shape.block.rows.getOrNull(upper) ?: return null
    val b = shape.block.rows.getOrNull(upper + 1) ?: return null
    if (row !in shape.block.rows.indices) return null
    return shape.checked(listOf(NoteeEdit(a.start, a.end, table.substring(b.start, b.end)), NoteeEdit(b.start, b.end, table.substring(a.start, a.end))))
}

// « + ligne »: a new empty row at the end of the table, or before its footer when it has one
fun noteeRowAdded(table: String): List<NoteeEdit>? {
    val shape = shapeOf(table) ?: return null
    val rows = shape.block.rows
    val index = shape.addedRowIndex()
    val line = shape.emptyRow()
    val edit = when {
        index < rows.size -> NoteeEdit(rows[index].start, rows[index].start, line + shape.eol)
        rows.isEmpty() -> NoteeEdit(shape.delimiter.last + 1, shape.delimiter.last + 1, shape.eol + line)
        else -> NoteeEdit(rows.last().end, rows.last().end, shape.eol + line)
    }
    return shape.checked(listOf(edit), rows = rows.size + 1)
}

// The number the row that « + ligne » adds will have among the rows
fun noteeRowAddedIndex(table: String): Int? = shapeOf(table)?.addedRowIndex()

// ---- COLUMNS ----

// A new empty column left or right of the column: one cell on the header line, one on the delimiter
// line, and one on every row that is long enough to reach it, the right end included
fun noteeColumnInserted(table: String, column: Int, right: Boolean): List<NoteeEdit>? {
    val shape = shapeOf(table) ?: return null
    if (column !in shape.block.columns.indices) return null
    val position = if (right) column + 1 else column
    val edits = shape.lines().mapNotNull { line ->
        val cells = line.cells
        val empty = if (line.isDelimiter) "---" else "  "
        when {
            position < cells.size -> {
                val start = cells[position].first
                if (position == 0 && !line.hasLeadingPipe) NoteeEdit(start, start, "|$empty| ") else NoteeEdit(start, start, "$empty|")
            }
            // A row too short to reach the new column is left as it is: its missing cells read as
            // empty ones. A full row gets its cell, also at the right end, so that the table stays
            // a rectangle in the note's text
            position > cells.size -> null
            line.hasTrailingPipe -> NoteeEdit(cells.last().second, cells.last().second, "|$empty")
            else -> NoteeEdit(line.textEndOf(cells.size - 1), line.textEndOf(cells.size - 1), " |$empty|")
        }
    }
    return shape.checked(edits, columns = shape.block.columns.size + 1)
}

// The column's cell on every line, with one pipe
fun noteeColumnDeleted(table: String, column: Int): List<NoteeEdit>? {
    val shape = shapeOf(table) ?: return null
    if (column !in shape.block.columns.indices || shape.block.columns.size == 1) return null
    val edits = shape.lines().mapNotNull { line ->
        val cells = line.cells
        val count = cells.size
        when {
            column >= count -> null
            // Its only cell: the line keeps its pipes, and the cell is emptied
            count == 1 -> line.textRangeOf(0).let { NoteeEdit(it.first, it.last + 1, "") }
            // As a | b: the pipe stays, so that the line is still a line of a table
            count == 2 && !line.hasLeadingPipe && !line.hasTrailingPipe ->
                if (column == 0) NoteeEdit(cells[0].first, cells[0].second, "") else NoteeEdit(cells[0].second + 1, cells[1].second, "")
            // Without a pipe at its start, the line must not start with the spaces of the next cell
            column == 0 && !line.hasLeadingPipe -> NoteeEdit(cells[0].first, line.textRangeOf(1).first, "")
            column < count - 1 -> NoteeEdit(cells[column].first, cells[column + 1].first, "")
            line.hasTrailingPipe -> NoteeEdit(cells[column - 1].second, cells[column].second, "")
            else -> NoteeEdit(line.textEndOf(column - 1), cells[column].second, "")
        }
    }
    return shape.checked(edits, columns = shape.block.columns.size - 1)
}

// The column swapped with the one right of it or left of it, on every line, its alignment with it
fun noteeColumnMoved(table: String, column: Int, right: Boolean): List<NoteeEdit>? {
    val shape = shapeOf(table) ?: return null
    if (column !in shape.block.columns.indices) return null
    val a = if (right) column else column - 1
    val b = a + 1
    if (a < 0 || b >= shape.block.columns.size) return null
    val edits = mutableListOf<NoteeEdit>()
    shape.lines().forEachIndexed { index, line ->
        val written = if (line.isRow) shape.block.rows[index - 2].writtenCells else line.cells.size
        when {
            written > b -> {
                val ra = line.textRangeOf(a)
                val rb = line.textRangeOf(b)
                val textA = table.substring(ra.first, ra.last + 1)
                val textB = table.substring(rb.first, rb.last + 1)
                if (textA != textB) {
                    edits += NoteeEdit(ra.first, ra.last + 1, textB)
                    edits += NoteeEdit(rb.first, rb.last + 1, textA)
                }
            }
            // Its last cell goes to the next column, which the line does not write yet
            written == b -> {
                val ra = line.textRangeOf(a)
                val textA = table.substring(ra.first, ra.last + 1)
                if (textA.isNotEmpty()) {
                    edits += NoteeEdit(ra.first, ra.last + 1, "")
                    edits += cellEditsOf(table, shape.block.rows[index - 2], b, textA)
                }
            }
        }
    }
    return shape.checked(edits)
}

// The column's cell of the delimiter line rewritten for this alignment, with as many dashes as it
// has, three at least
fun noteeColumnAligned(table: String, column: Int, alignment: NoteeTableAlignment): List<NoteeEdit>? {
    val shape = shapeOf(table) ?: return null
    if (alignment == NoteeTableAlignment.None || column !in shape.block.columns.indices) return null
    val line = shape.lineAt(shape.delimiter, isDelimiter = true)
    if (column >= line.cells.size) return null
    val range = line.textRangeOf(column)
    val current = table.substring(range.first, range.last + 1)
    val dashes = "-".repeat(maxOf(3, current.count { it in "-—–" }))
    val text = when (alignment) {
        NoteeTableAlignment.Left -> ":$dashes"
        NoteeTableAlignment.Center -> ":$dashes:"
        else -> "$dashes:"
    }
    return shape.checked(if (text == current) emptyList() else listOf(NoteeEdit(range.first, range.last + 1, text)))
}

// ---- THE LINES OF A TABLE ----

private class TableShape(val text: String, val block: NoteeBlock.Table) {
    // The table's own line end, for the lines it adds
    val eol: String = run {
        val at = text.indexOfFirst { it == '\n' || it == '\r' }
        if (at < 0) "\n" else if (text.startsWith("\r\n", at)) "\r\n" else text[at].toString()
    }

    // The header line and the delimiter line under it, as the characters they cover
    val header: IntRange = lineIncluding(block.columns.first().header.start)
    val delimiter: IntRange = lineIncluding(header.last + 1 + eolLengthAt(header.last + 1))

    fun lineIncluding(offset: Int): IntRange {
        var start = offset
        while (start > 0 && text[start - 1] != '\n' && text[start - 1] != '\r') start--
        var end = offset
        while (end < text.length && text[end] != '\n' && text[end] != '\r') end++
        return start until end
    }

    private fun eolLengthAt(offset: Int) = if (text.startsWith("\r\n", offset)) 2 else 1

    fun emptyRow() = "|" + "  |".repeat(block.columns.size)

    // The first of the footers at the end of the table, else after the last row
    fun addedRowIndex(): Int {
        var index = block.rows.size
        while (index > 0 && block.rows[index - 1].isFooter) index--
        return index
    }

    fun lineAt(range: IntRange, isDelimiter: Boolean = false, isRow: Boolean = false) = TableLine(text, range, isDelimiter, isRow)

    // The header line, the delimiter line and the rows' lines, in this order
    fun lines(): List<TableLine> =
        listOf(lineAt(header), lineAt(delimiter, isDelimiter = true)) + block.rows.map { lineAt(it.start until it.end, isRow = true) }

    // The edits, when the table written reads as the action means: the same caption, and this many
    // columns and rows. Sorted by their start
    fun checked(edits: List<NoteeEdit>, columns: Int = block.columns.size, rows: Int = block.rows.size): List<NoteeEdit>? {
        val sorted = edits.sortedBy { it.start }
        if (!sorted.areApartWithin(text.length)) return null
        if (sorted.isEmpty()) return sorted
        val written = tableOf(text.withNoteeEdits(sorted)) ?: return null
        return sorted.takeIf { written.caption?.text == block.caption?.text && written.columns.size == columns && written.rows.size == rows }
    }
}

private fun shapeOf(table: String): TableShape? = tableOf(table)?.let { TableShape(table, it) }

// One line of the table with its cells, from their start until their end in the table's offsets,
// spaces in, as the parser cuts them
private class TableLine(val text: String, val range: IntRange, val isDelimiter: Boolean, val isRow: Boolean) {
    val cells: List<Pair<Int, Int>> = noteeTableLineCells(text.substring(range.first, range.last + 1)).map { (start, end) ->
        range.first + start to range.first + end
    }

    // A | before the first cell, or after the last one
    val hasLeadingPipe: Boolean get() = cells.isNotEmpty() && text.substring(range.first, cells.first().first).contains('|')
    val hasTrailingPipe: Boolean get() = cells.isNotEmpty() && text.substring(cells.last().second, range.last + 1).contains('|')

    // The cell's text, without the spaces around it
    fun textRangeOf(index: Int): IntRange {
        var start = cells[index].first
        var end = cells[index].second
        while (start < end && text[start].isNoteeSpace()) start++
        while (end > start && text[end - 1].isNoteeSpace()) end--
        return start until end
    }

    fun textEndOf(index: Int) = textRangeOf(index).last + 1
}
