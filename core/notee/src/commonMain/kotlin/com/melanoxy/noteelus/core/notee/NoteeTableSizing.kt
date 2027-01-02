package com.melanoxy.noteelus.core.notee

// Pure writers for resizing a table's column widths ({w=<dp>} on header cells) and row heights
// ({h=<dp>} on header or body row cells), keeping all other cell text, spaces and attributes intact.

fun noteeColumnResized(table: String, column: Int, widthDp: Int?): List<NoteeEdit>? {
    val read = tableOf(table) ?: return null
    val col = read.columns.getOrNull(column) ?: return null
    val clamped = widthDp?.coerceIn(NOTEE_TABLE_MIN_COLUMN_WIDTH_DP, NOTEE_TABLE_MAX_COLUMN_WIDTH_DP)
    val header = col.header
    if (header.widthDp == clamped) return emptyList()
    val existingGroup = header.settings?.let { table.substring(it.start, it.end) }
    val newGroup = noteeCellGroupWithKey(existingGroup, NOTEE_CELL_WIDTH, clamped?.toString())
    val edit = cellRewritten(table, header, header.text, newGroup)
    val edits = listOf(edit)
    val ok = headerResizeReadsBack(table, read, column, clamped, edits)
        ?: fullColumnResizeReadsBack(table, read, column, clamped, edits)
    return if (ok) edits else null
}

fun noteeAllColumnsResized(table: String, widthDp: Int?): List<NoteeEdit>? {
    val read = tableOf(table) ?: return null
    if (read.columns.isEmpty()) return null
    val clamped = widthDp?.coerceIn(NOTEE_TABLE_MIN_COLUMN_WIDTH_DP, NOTEE_TABLE_MAX_COLUMN_WIDTH_DP)
    val edits = mutableListOf<NoteeEdit>()
    for (col in read.columns) {
        val header = col.header
        if (header.widthDp != clamped) {
            val existingGroup = header.settings?.let { table.substring(it.start, it.end) }
            val newGroup = noteeCellGroupWithKey(existingGroup, NOTEE_CELL_WIDTH, clamped?.toString())
            edits += cellRewritten(table, header, header.text, newGroup)
        }
    }
    if (edits.isEmpty()) return emptyList()
    val sorted = edits.sortedBy { it.start }
    if (!sorted.areApartWithin(table.length)) return null
    val ok = allColumnsResizeReadsBack(table, read, clamped, sorted)
        ?: fullAllColumnsResizeReadsBack(table, read, clamped, sorted)
    return if (ok) sorted else null
}

private fun appendRowResizeEdits(
    table: String,
    cells: List<NoteeTableCell>,
    writtenCount: Int,
    clamped: Int?,
    edits: MutableList<NoteeEdit>,
) {
    if (clamped == null) {
        for (cell in cells) {
            if (cell.heightDp != null) {
                val existingGroup = cell.settings?.let { table.substring(it.start, it.end) }
                val newGroup = noteeCellGroupWithKey(existingGroup, NOTEE_CELL_HEIGHT, null)
                edits += cellRewritten(table, cell, cell.text, newGroup)
            }
        }
    } else {
        val targetIndex = cells.indexOfFirst { it.heightDp != null }.takeIf { it >= 0 } ?: 0
        val effectiveTarget = if (targetIndex < writtenCount) targetIndex else 0
        val targetCell = cells[effectiveTarget]
        if (targetCell.heightDp != clamped) {
            val existingGroup = targetCell.settings?.let { table.substring(it.start, it.end) }
            val newGroup = noteeCellGroupWithKey(existingGroup, NOTEE_CELL_HEIGHT, clamped.toString())
            edits += cellRewritten(table, targetCell, targetCell.text, newGroup)
        }
        for (i in cells.indices) {
            if (i != effectiveTarget && cells[i].heightDp != null) {
                val cell = cells[i]
                val existingGroup = cell.settings?.let { table.substring(it.start, it.end) }
                val newGroup = noteeCellGroupWithKey(existingGroup, NOTEE_CELL_HEIGHT, null)
                edits += cellRewritten(table, cell, cell.text, newGroup)
            }
        }
    }
}

fun noteeRowResized(table: String, row: Int, heightDp: Int?): List<NoteeEdit>? {
    val read = tableOf(table) ?: return null
    val cells = when (row) {
        NOTEE_HEADER_ROW -> read.columns.map { it.header }
        in read.rows.indices -> read.rows[row].cells
        else -> return null
    }
    if (cells.isEmpty()) return null
    val writtenCount = if (row == NOTEE_HEADER_ROW) cells.size else read.rows[row].writtenCells
    val clamped = heightDp?.coerceIn(NOTEE_TABLE_MIN_ROW_HEIGHT_DP, NOTEE_TABLE_MAX_ROW_HEIGHT_DP)
    val edits = mutableListOf<NoteeEdit>()
    appendRowResizeEdits(table, cells, writtenCount, clamped, edits)
    if (edits.isEmpty()) return emptyList()
    val sorted = edits.sortedBy { it.start }
    if (!sorted.areApartWithin(table.length)) return null
    val ok = rowResizeReadsBack(table, read, row, clamped, sorted)
        ?: fullRowResizeReadsBack(table, read, row, clamped, sorted)
    return if (ok) sorted else null
}

fun noteeAllRowsResized(table: String, heightDp: Int?): List<NoteeEdit>? {
    val read = tableOf(table) ?: return null
    if (read.rows.isEmpty()) return emptyList()
    val clamped = heightDp?.coerceIn(NOTEE_TABLE_MIN_ROW_HEIGHT_DP, NOTEE_TABLE_MAX_ROW_HEIGHT_DP)
    val edits = mutableListOf<NoteeEdit>()
    for (r in read.rows.indices) {
        val rowObj = read.rows[r]
        if (rowObj.cells.isNotEmpty()) {
            appendRowResizeEdits(table, rowObj.cells, rowObj.writtenCells, clamped, edits)
        }
    }
    if (edits.isEmpty()) return emptyList()
    val sorted = edits.sortedBy { it.start }
    if (!sorted.areApartWithin(table.length)) return null
    return if (fullAllRowsResizeReadsBack(table, read, clamped, sorted)) sorted else null
}

private fun lineRangeAt(text: String, offset: Int): IntRange {
    var start = offset.coerceIn(0, text.length)
    while (start > 0 && text[start - 1] != '\n' && text[start - 1] != '\r') start--
    var end = offset.coerceIn(0, text.length)
    while (end < text.length && text[end] != '\n' && text[end] != '\r') end++
    return start until end
}

private fun syntheticDelimiter(colCount: Int): String = buildString(colCount * 6 + 2) {
    append('|')
    repeat(colCount) { append(" --- |") }
}

private fun syntheticHeader(colCount: Int): String = buildString(colCount * 4 + 2) {
    append('|')
    repeat(colCount) { append(" h |") }
}

private fun headerResizeReadsBack(
    table: String,
    before: NoteeBlock.Table,
    column: Int,
    expectedWidth: Int?,
    edits: List<NoteeEdit>,
): Boolean? {
    val firstHeader = before.columns.firstOrNull()?.header ?: return null
    val headerRange = lineRangeAt(table, firstHeader.start)
    val headerEndExclusive = headerRange.last + 1
    if (edits.any { it.start < headerRange.first || it.end > headerEndExclusive || '\n' in it.text || '\r' in it.text }) {
        return null
    }
    val headerLine = table.substring(headerRange.first, headerEndExclusive)
    val shifted = edits.map { NoteeEdit(it.start - headerRange.first, it.end - headerRange.first, it.text) }
    val editedHeaderLine = headerLine.withNoteeEdits(shifted)
    val synthetic = "$editedHeaderLine\n${syntheticDelimiter(before.columns.size)}"
    val written = parseNoteeBlocksUnprobed(synthetic).singleOrNull() as? NoteeBlock.Table ?: return false
    if (written.columns.size != before.columns.size) return false
    for (c in before.columns.indices) {
        val oldH = before.columns[c].header
        val newH = written.columns[c].header
        val expectedW = if (c == column) expectedWidth else oldH.widthDp
        if (newH.text != oldH.text || newH.background != oldH.background || newH.widthDp != expectedW || newH.heightDp != oldH.heightDp) {
            return false
        }
    }
    return true
}

private fun fullColumnResizeReadsBack(
    table: String,
    before: NoteeBlock.Table,
    column: Int,
    expectedWidth: Int?,
    edits: List<NoteeEdit>,
): Boolean {
    val written = tableOf(table.withNoteeEdits(edits)) ?: return false
    if (written.caption?.text != before.caption?.text || written.columns.size != before.columns.size || written.rows.size != before.rows.size) {
        return false
    }
    for (c in before.columns.indices) {
        val oldCol = before.columns[c]
        val newCol = written.columns[c]
        val expectedW = if (c == column) expectedWidth else oldCol.widthDp
        if (newCol.alignment != oldCol.alignment ||
            newCol.header.text != oldCol.header.text ||
            newCol.header.background != oldCol.header.background ||
            newCol.widthDp != expectedW ||
            newCol.header.heightDp != oldCol.header.heightDp
        ) {
            return false
        }
    }
    return true
}

private fun rowResizeReadsBack(
    table: String,
    before: NoteeBlock.Table,
    row: Int,
    expectedHeight: Int?,
    edits: List<NoteeEdit>,
): Boolean? {
    val colCount = before.columns.size
    if (row == NOTEE_HEADER_ROW) {
        val firstHeader = before.columns.firstOrNull()?.header ?: return null
        val headerRange = lineRangeAt(table, firstHeader.start)
        val headerEndExclusive = headerRange.last + 1
        if (edits.any { it.start < headerRange.first || it.end > headerEndExclusive || '\n' in it.text || '\r' in it.text }) {
            return null
        }
        val headerLine = table.substring(headerRange.first, headerEndExclusive)
        val shifted = edits.map { NoteeEdit(it.start - headerRange.first, it.end - headerRange.first, it.text) }
        val editedLine = headerLine.withNoteeEdits(shifted)
        val synthetic = "$editedLine\n${syntheticDelimiter(colCount)}"
        val written = parseNoteeBlocksUnprobed(synthetic).singleOrNull() as? NoteeBlock.Table ?: return false
        if (written.columns.size != colCount || written.headerHeightDp != expectedHeight) return false
        for (c in 0 until colCount) {
            val oldH = before.columns[c].header
            val newH = written.columns[c].header
            if (newH.text != oldH.text || newH.background != oldH.background || newH.widthDp != oldH.widthDp) {
                return false
            }
        }
        return true
    }
    val rowObj = before.rows[row]
    if (edits.any { it.start < rowObj.start || it.end > rowObj.end || '\n' in it.text || '\r' in it.text }) {
        return null
    }
    val rowLine = table.substring(rowObj.start, rowObj.end)
    if ('\n' in rowLine || '\r' in rowLine) return null
    val shifted = edits.map { NoteeEdit(it.start - rowObj.start, it.end - rowObj.start, it.text) }
    val editedRowLine = rowLine.withNoteeEdits(shifted)
    val synthetic = "${syntheticHeader(colCount)}\n${syntheticDelimiter(colCount)}\n$editedRowLine"
    val written = parseNoteeBlocksUnprobed(synthetic).singleOrNull() as? NoteeBlock.Table ?: return false
    if (written.columns.size != colCount || written.rows.size != 1) return false
    val writtenRow = written.rows[0]
    if (writtenRow.cells.size != rowObj.cells.size || writtenRow.heightDp != expectedHeight) return false
    for (c in writtenRow.cells.indices) {
        if (writtenRow.cells[c].text != rowObj.cells[c].text || writtenRow.cells[c].background != rowObj.cells[c].background) {
            return false
        }
    }
    return true
}

private fun fullRowResizeReadsBack(
    table: String,
    before: NoteeBlock.Table,
    row: Int,
    expectedHeight: Int?,
    edits: List<NoteeEdit>,
): Boolean {
    val written = tableOf(table.withNoteeEdits(edits)) ?: return false
    if (written.caption?.text != before.caption?.text || written.columns.size != before.columns.size || written.rows.size != before.rows.size) {
        return false
    }
    if (row == NOTEE_HEADER_ROW) {
        if (written.headerHeightDp != expectedHeight) return false
        return before.columns.indices.all { c ->
            val oldCol = before.columns[c]
            val newCol = written.columns[c]
            newCol.alignment == oldCol.alignment &&
                newCol.header.text == oldCol.header.text &&
                newCol.header.background == oldCol.header.background &&
                newCol.widthDp == oldCol.widthDp
        }
    }
    val oldRow = before.rows[row]
    val newRow = written.rows[row]
    if (newRow.heightDp != expectedHeight || newRow.cells.size != oldRow.cells.size) return false
    return oldRow.cells.indices.all { c ->
        newRow.cells[c].text == oldRow.cells[c].text && newRow.cells[c].background == oldRow.cells[c].background
    }
}

private fun allColumnsResizeReadsBack(
    table: String,
    before: NoteeBlock.Table,
    expectedWidth: Int?,
    edits: List<NoteeEdit>,
): Boolean? {
    val firstHeader = before.columns.firstOrNull()?.header ?: return null
    val headerRange = lineRangeAt(table, firstHeader.start)
    val headerEndExclusive = headerRange.last + 1
    if (edits.any { it.start < headerRange.first || it.end > headerEndExclusive || '\n' in it.text || '\r' in it.text }) {
        return null
    }
    val headerLine = table.substring(headerRange.first, headerEndExclusive)
    val shifted = edits.map { NoteeEdit(it.start - headerRange.first, it.end - headerRange.first, it.text) }
    val editedHeaderLine = headerLine.withNoteeEdits(shifted)
    val synthetic = "$editedHeaderLine\n${syntheticDelimiter(before.columns.size)}"
    val written = parseNoteeBlocksUnprobed(synthetic).singleOrNull() as? NoteeBlock.Table ?: return false
    if (written.columns.size != before.columns.size) return false
    for (c in before.columns.indices) {
        val oldH = before.columns[c].header
        val newH = written.columns[c].header
        if (newH.text != oldH.text || newH.background != oldH.background || newH.widthDp != expectedWidth || newH.heightDp != oldH.heightDp) {
            return false
        }
    }
    return true
}

private fun fullAllColumnsResizeReadsBack(
    table: String,
    before: NoteeBlock.Table,
    expectedWidth: Int?,
    edits: List<NoteeEdit>,
): Boolean {
    val written = tableOf(table.withNoteeEdits(edits)) ?: return false
    if (written.caption?.text != before.caption?.text || written.columns.size != before.columns.size || written.rows.size != before.rows.size) {
        return false
    }
    for (c in before.columns.indices) {
        val oldCol = before.columns[c]
        val newCol = written.columns[c]
        if (newCol.alignment != oldCol.alignment ||
            newCol.header.text != oldCol.header.text ||
            newCol.header.background != oldCol.header.background ||
            newCol.widthDp != expectedWidth ||
            newCol.header.heightDp != oldCol.header.heightDp
        ) {
            return false
        }
    }
    return true
}

private fun fullAllRowsResizeReadsBack(
    table: String,
    before: NoteeBlock.Table,
    expectedHeight: Int?,
    edits: List<NoteeEdit>,
): Boolean {
    val written = parseNoteeBlocksUnprobed(table.withNoteeEdits(edits)).singleOrNull() as? NoteeBlock.Table ?: return false
    if (written.caption?.text != before.caption?.text ||
        written.columns.size != before.columns.size ||
        written.rows.size != before.rows.size ||
        written.headerHeightDp != before.headerHeightDp
    ) {
        return false
    }
    for (c in before.columns.indices) {
        val oldCol = before.columns[c]
        val newCol = written.columns[c]
        if (newCol.alignment != oldCol.alignment ||
            newCol.header.text != oldCol.header.text ||
            newCol.header.background != oldCol.header.background ||
            newCol.widthDp != oldCol.widthDp ||
            newCol.header.heightDp != oldCol.header.heightDp
        ) {
            return false
        }
    }
    for (r in before.rows.indices) {
        val oldRow = before.rows[r]
        val newRow = written.rows[r]
        if (newRow.heightDp != expectedHeight || newRow.cells.size != oldRow.cells.size) return false
        for (c in oldRow.cells.indices) {
            if (newRow.cells[c].text != oldRow.cells[c].text || newRow.cells[c].background != oldRow.cells[c].background) {
                return false
            }
        }
    }
    return true
}
