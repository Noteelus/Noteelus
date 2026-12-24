package com.melanoxy.noteelus.core.notee

import kotlin.concurrent.Volatile

// Which kind of line of an editor-recognised table the caret or pointer is on
enum class NoteeEditorTableLineKind {
    Header,
    Delimiter,
    Row,
}

// Assisted table actions offered in the raw editor, matching the rendered pane's own writers
sealed interface NoteeEditorTableAction {
    data class InsertRow(val below: Boolean) : NoteeEditorTableAction
    data object AddRow : NoteeEditorTableAction
    data object DeleteRow : NoteeEditorTableAction
    data class MoveRow(val down: Boolean) : NoteeEditorTableAction
    data class InsertColumn(val right: Boolean) : NoteeEditorTableAction
    data object DeleteColumn : NoteeEditorTableAction
    data class MoveColumn(val right: Boolean) : NoteeEditorTableAction
    data class AlignColumn(val alignment: NoteeTableAlignment) : NoteeEditorTableAction
    data class ColourCell(val colour: NoteeColor?) : NoteeEditorTableAction
    data class ColourRow(val colour: NoteeColor?) : NoteeEditorTableAction
    data class ColourColumn(val colour: NoteeColor?) : NoteeEditorTableAction
    data object DeleteTable : NoteeEditorTableAction
}

// Where inside an editor-recognised table a note offset sits, and the slice passed to writers
data class NoteeEditorTableTarget(
    val tableStart: Int,
    val blockStart: Int,
    val end: Int,
    val lineKind: NoteeEditorTableLineKind,
    val row: Int,
    val rowCount: Int,
    val column: Int,
    val columnCount: Int,
    val alignment: NoteeTableAlignment,
    val tableText: String,
    val cellColour: NoteeColor? = null,
    val rowColours: List<NoteeColor?> = emptyList(),
    val columnColours: List<NoteeColor?> = emptyList(),
) {
    // Whether this line and table shape allow the action (matching NoteeTableStructure's guards)
    fun allows(action: NoteeEditorTableAction): Boolean = when (action) {
        is NoteeEditorTableAction.InsertRow -> lineKind == NoteeEditorTableLineKind.Row || action.below
        NoteeEditorTableAction.DeleteRow -> lineKind == NoteeEditorTableLineKind.Row
        is NoteeEditorTableAction.MoveRow -> lineKind == NoteeEditorTableLineKind.Row &&
            if (action.down) row < rowCount - 1 else row > 0
        NoteeEditorTableAction.DeleteColumn -> columnCount > 1
        is NoteeEditorTableAction.MoveColumn ->
            if (action.right) column < columnCount - 1 else column > 0
        is NoteeEditorTableAction.AlignColumn -> action.alignment != NoteeTableAlignment.None
        is NoteeEditorTableAction.ColourCell -> lineKind != NoteeEditorTableLineKind.Delimiter
        is NoteeEditorTableAction.ColourRow -> lineKind != NoteeEditorTableLineKind.Delimiter
        is NoteeEditorTableAction.ColourColumn -> true
        NoteeEditorTableAction.AddRow,
        is NoteeEditorTableAction.InsertColumn,
        NoteeEditorTableAction.DeleteTable,
        -> true
    }
}

// Result of a table edit or navigation step: updated note text and where the caret lands
data class NoteeEditorTableChange(
    val text: String,
    val caret: Int,
)

// Deletes the table span (start..end, including its Table: line when it has one) together with one
// line end so surrounding lines neither glue together nor gain an unwanted blank line
fun noteeTableDeleted(text: String, start: Int, end: Int): NoteeEdit {
    val first = noteeFirstLineStart(text)
    val eolAfter = endAfterEol(text, end)
    if (eolAfter > end) return NoteeEdit(start, eolAfter, "")
    val eolBefore = startBeforeEol(text, first, start)
    return NoteeEdit(eolBefore, end, "")
}

// Locates the table, line kind and column for offset in text. Returns null at once without parsing
// when the offset's line does not start with | after optional spaces
fun noteeEditorTableTargetAt(text: String, offset: Int): NoteeEditorTableTarget? {
    val resolved = resolveTarget(text, offset) ?: return null
    return resolved.target
}

// Applies an assisted table action at offset (with optional separate caret for AlignColumn), writing
// through NoteeTableStructure's own functions and placing the caret by re-reading with tableOf
fun noteeEditorTableApply(
    text: String,
    offset: Int,
    action: NoteeEditorTableAction,
    caret: Int = offset,
): NoteeEditorTableChange? {
    val resolved = resolveTarget(text, offset) ?: return null
    val target = resolved.target
    if (!target.allows(action)) return null

    if (action == NoteeEditorTableAction.DeleteTable) {
        val edit = noteeTableDeleted(text, target.blockStart, target.end)
        val newText = text.replaceRange(edit.start, edit.end, edit.text)
        return NoteeEditorTableChange(newText, target.blockStart.coerceAtMost(newText.length))
    }

    val table = target.tableText
    val edits = structureEditsFor(table, target, action) ?: return null
    val newTable = table.withNoteeEdits(edits)
    val newText = text.replaceRange(target.blockStart, target.end, newTable)

    if (action is NoteeEditorTableAction.AlignColumn ||
        action is NoteeEditorTableAction.ColourCell ||
        action is NoteeEditorTableAction.ColourRow ||
        action is NoteeEditorTableAction.ColourColumn
    ) {
        return NoteeEditorTableChange(newText, shiftCaretAcrossEdits(caret.coerceIn(0, text.length), target.blockStart, edits))
    }

    val landing = landingPlaceFor(table, target, action, newTable) ?: return null
    val localCaret = caretOffsetInTable(newTable, landing.lineKind, landing.row, landing.column)
    return NoteeEditorTableChange(newText, (target.blockStart + localCaret).coerceIn(0, newText.length))
}

// Moves the caret to the next (or previous with backward = true) cell across the table, skipping the
// delimiter line; from the last cell of the last row, appends a row via noteeRowAdded
fun noteeEditorTableTab(text: String, caret: Int, backward: Boolean = false): NoteeEditorTableChange? {
    val resolved = resolveTarget(text, caret) ?: return null
    val target = resolved.target
    val parsed = resolved.parsed
    val rowCount = target.rowCount
    val columnCount = target.columnCount

    if (!backward) {
        when (target.lineKind) {
            NoteeEditorTableLineKind.Header -> {
                if (target.column + 1 < columnCount) {
                    return moveCaretInTable(text, target, NoteeEditorTableLineKind.Header, -1, target.column + 1)
                }
                if (rowCount > 0) {
                    return moveCaretInTable(text, target, NoteeEditorTableLineKind.Row, 0, 0)
                }
                return noteeEditorTableApply(text, caret, NoteeEditorTableAction.AddRow, caret)
            }
            NoteeEditorTableLineKind.Delimiter -> {
                return if (rowCount > 0) {
                    moveCaretInTable(text, target, NoteeEditorTableLineKind.Row, 0, 0)
                } else {
                    noteeEditorTableApply(text, caret, NoteeEditorTableAction.AddRow, caret)
                }
            }
            NoteeEditorTableLineKind.Row -> {
                val writtenCols = parsed.rows[target.row].writtenCells.coerceIn(1, columnCount)
                if (target.column + 1 < writtenCols) {
                    return moveCaretInTable(text, target, NoteeEditorTableLineKind.Row, target.row, target.column + 1)
                }
                if (target.row + 1 < rowCount) {
                    return moveCaretInTable(text, target, NoteeEditorTableLineKind.Row, target.row + 1, 0)
                }
                return noteeEditorTableApply(text, caret, NoteeEditorTableAction.AddRow, caret)
            }
        }
    } else {
        when (target.lineKind) {
            NoteeEditorTableLineKind.Header -> {
                val nextCol = (target.column - 1).coerceAtLeast(0)
                return moveCaretInTable(text, target, NoteeEditorTableLineKind.Header, -1, nextCol)
            }
            NoteeEditorTableLineKind.Delimiter -> {
                return moveCaretInTable(text, target, NoteeEditorTableLineKind.Header, -1, columnCount - 1)
            }
            NoteeEditorTableLineKind.Row -> {
                if (target.column > 0) {
                    return moveCaretInTable(text, target, NoteeEditorTableLineKind.Row, target.row, target.column - 1)
                }
                if (target.row > 0) {
                    val prevCols = parsed.rows[target.row - 1].writtenCells.coerceIn(1, columnCount)
                    return moveCaretInTable(text, target, NoteeEditorTableLineKind.Row, target.row - 1, prevCols - 1)
                }
                return moveCaretInTable(text, target, NoteeEditorTableLineKind.Header, -1, columnCount - 1)
            }
        }
    }
}

// Inserts a row below on Enter inside a table, or leaves the table on an empty last body row, which
// becomes an empty line with the caret on the line under it
fun noteeEditorTableEnter(text: String, caret: Int): NoteeEditorTableChange? {
    val resolved = resolveTarget(text, caret) ?: return null
    val target = resolved.target
    val parsed = resolved.parsed
    if (target.lineKind == NoteeEditorTableLineKind.Row && target.row == target.rowCount - 1) {
        val row = parsed.rows[target.row]
        if (row.cells.all { it.text.isEmpty() && it.settings == null }) {
            val lineStart = target.blockStart + row.start
            val lineEnd = tableLineEndAt(text, lineStart)
            // The caret leaves on a line of its own with an empty line between it and the table: what is
            // typed next is a paragraph, not a line stuck under the table's last row
            val lineEndText = noteeLineEndOf(text)
            val newText = text.replaceRange(lineStart, lineEnd, lineEndText)
            return NoteeEditorTableChange(newText, lineStart + lineEndText.length)
        }
    }
    return noteeEditorTableApply(text, caret, NoteeEditorTableAction.InsertRow(below = true), caret)
}

private data class ResolvedTarget(
    val target: NoteeEditorTableTarget,
    val parsed: NoteeBlock.Table,
)

private data class CaretLanding(
    val lineKind: NoteeEditorTableLineKind,
    val row: Int,
    val column: Int,
)

// The tables of the text asked last: the pointer moving over a table, and each drawing of its « + »
// marks, ask for the same text again and again, and reading its tables reads the whole note
private class TablesOfAText(val text: String, val tables: List<NoteeEditorTable>)

private class ParsedTableCache(
    val text: String,
    val blockStart: Int,
    val end: Int,
    val tableText: String,
    val parsed: NoteeBlock.Table,
)

@Volatile
private var lastTables: TablesOfAText? = null

@Volatile
private var lastParsedTable: ParsedTableCache? = null

private fun tablesOf(text: String): List<NoteeEditorTable> {
    lastTables?.takeIf { it.text === text }?.let { return it.tables }
    return noteeEditorTablesOf(text).also { lastTables = TablesOfAText(text, it) }
}

private fun resolveTarget(text: String, offset: Int): ResolvedTarget? {
    if (text.isEmpty()) return null
    val first = noteeFirstLineStart(text)
    val pos = offset.coerceIn(first, text.length)
    val curStart = lineStartAt(text, first, pos)
    val curEnd = tableLineEndAt(text, curStart)
    if (!startsWithPipeAfterSpaces(text, curStart, curEnd)) return null

    val editorTable = tablesOf(text).firstOrNull { pos in it.start..it.end } ?: return null
    val blockStart = captionLineStartAbove(text, first, editorTable) ?: editorTable.start
    val cached = lastParsedTable?.takeIf { it.text === text && it.blockStart == blockStart && it.end == editorTable.end }
    val tableText: String
    val parsed: NoteeBlock.Table
    if (cached != null) {
        tableText = cached.tableText
        parsed = cached.parsed
    } else {
        tableText = text.substring(blockStart, editorTable.end)
        parsed = tableOf(tableText) ?: return null
        lastParsedTable = ParsedTableCache(text, blockStart, editorTable.end, tableText, parsed)
    }
    val columnCount = parsed.columns.size
    if (columnCount == 0) return null

    val (lineKind, rowIndex) = classifyTableLine(text, editorTable.start, curStart) ?: return null
    if (lineKind == NoteeEditorTableLineKind.Row && rowIndex !in parsed.rows.indices) return null

    val cells = noteeTableLineCells(text.substring(curStart, curEnd))
    if (cells.isEmpty()) return null
    val maxCol = minOf(cells.size, columnCount) - 1
    val offsetInLine = pos - curStart
    var col = maxCol
    for (c in 0..maxCol) {
        if (offsetInLine <= cells[c].second) {
            col = c
            break
        }
    }

    val cellColour = when (lineKind) {
        NoteeEditorTableLineKind.Header -> parsed.columns[col].header.background
        NoteeEditorTableLineKind.Row -> parsed.rows[rowIndex].cells[col].background
        NoteeEditorTableLineKind.Delimiter -> null
    }
    val rowColours = when (lineKind) {
        NoteeEditorTableLineKind.Header -> parsed.columns.map { it.header.background }
        NoteeEditorTableLineKind.Row -> parsed.rows[rowIndex].cells.map { it.background }
        NoteeEditorTableLineKind.Delimiter -> emptyList()
    }
    val columnColours = listOf(parsed.columns[col].header.background) + parsed.rows.map { it.cells[col].background }

    val target = NoteeEditorTableTarget(
        tableStart = editorTable.start,
        blockStart = blockStart,
        end = editorTable.end,
        lineKind = lineKind,
        row = rowIndex,
        rowCount = parsed.rows.size,
        column = col,
        columnCount = columnCount,
        alignment = parsed.columns[col].alignment,
        tableText = tableText,
        cellColour = cellColour,
        rowColours = rowColours,
        columnColours = columnColours,
    )
    return ResolvedTarget(target, parsed)
}

private fun captionLineStartAbove(text: String, first: Int, editorTable: NoteeEditorTable): Int? {
    if (editorTable.start <= first) return null
    val prevEnd = startBeforeEol(text, first, editorTable.start)
    if (prevEnd == editorTable.start) return null
    val prevStart = lineStartAt(text, first, prevEnd)
    if (prevEnd - prevStart < 6 || !text.regionMatches(prevStart, "table", 0, 5, ignoreCase = true)) return null
    val candidate = text.substring(prevStart, editorTable.end)
    return if (parseNoteeTableSlice(candidate)?.caption != null) prevStart else null
}

private fun classifyTableLine(text: String, headerStart: Int, targetLineStart: Int): Pair<NoteeEditorTableLineKind, Int>? {
    if (targetLineStart < headerStart) return null
    var lineIndex = 0
    var cursor = headerStart
    while (cursor < targetLineStart) {
        val end = tableLineEndAt(text, cursor)
        val next = endAfterEol(text, end)
        if (next <= cursor) return null
        cursor = next
        lineIndex++
    }
    if (cursor != targetLineStart) return null
    return when (lineIndex) {
        0 -> NoteeEditorTableLineKind.Header to -1
        1 -> NoteeEditorTableLineKind.Delimiter to -1
        else -> NoteeEditorTableLineKind.Row to (lineIndex - 2)
    }
}

private fun structureEditsFor(
    table: String,
    target: NoteeEditorTableTarget,
    action: NoteeEditorTableAction,
): List<NoteeEdit>? = when (action) {
    is NoteeEditorTableAction.InsertRow -> when (target.lineKind) {
        NoteeEditorTableLineKind.Row -> noteeRowInserted(table, target.row, below = action.below)
        NoteeEditorTableLineKind.Header, NoteeEditorTableLineKind.Delimiter -> {
            if (!action.below) null
            else if (target.rowCount == 0) noteeRowAdded(table)
            else noteeRowInserted(table, 0, below = false)
        }
    }
    NoteeEditorTableAction.AddRow -> noteeRowAdded(table)
    NoteeEditorTableAction.DeleteRow -> noteeRowDeleted(table, target.row)
    is NoteeEditorTableAction.MoveRow -> noteeRowMoved(table, target.row, down = action.down)
    is NoteeEditorTableAction.InsertColumn -> noteeColumnInserted(table, target.column, right = action.right)
    NoteeEditorTableAction.DeleteColumn -> noteeColumnDeleted(table, target.column)
    is NoteeEditorTableAction.MoveColumn -> noteeColumnMoved(table, target.column, right = action.right)
    is NoteeEditorTableAction.AlignColumn -> noteeColumnAligned(table, target.column, action.alignment)
    is NoteeEditorTableAction.ColourCell -> noteeCellColoured(
        table,
        if (target.lineKind == NoteeEditorTableLineKind.Header) NOTEE_HEADER_ROW else target.row,
        target.column,
        action.colour,
    )
    is NoteeEditorTableAction.ColourRow -> if (target.lineKind == NoteeEditorTableLineKind.Header) {
        noteeHeaderRowColoured(table, action.colour)
    } else {
        noteeRowColoured(table, target.row, action.colour)
    }
    is NoteeEditorTableAction.ColourColumn -> noteeColumnColoured(table, target.column, action.colour)
    NoteeEditorTableAction.DeleteTable -> null
}

private fun landingPlaceFor(
    oldTable: String,
    target: NoteeEditorTableTarget,
    action: NoteeEditorTableAction,
    newTable: String,
): CaretLanding? = when (action) {
    is NoteeEditorTableAction.InsertRow -> {
        val newRow = when (target.lineKind) {
            NoteeEditorTableLineKind.Row -> if (action.below) target.row + 1 else target.row
            NoteeEditorTableLineKind.Header, NoteeEditorTableLineKind.Delimiter -> 0
        }
        CaretLanding(NoteeEditorTableLineKind.Row, newRow, 0)
    }
    NoteeEditorTableAction.AddRow -> {
        val addedRow = noteeRowAddedIndex(oldTable) ?: return null
        CaretLanding(NoteeEditorTableLineKind.Row, addedRow, 0)
    }
    NoteeEditorTableAction.DeleteRow -> {
        val newRowCount = target.rowCount - 1
        if (newRowCount <= 0) CaretLanding(NoteeEditorTableLineKind.Header, -1, target.column)
        else CaretLanding(NoteeEditorTableLineKind.Row, minOf(target.row, newRowCount - 1), target.column)
    }
    is NoteeEditorTableAction.MoveRow -> {
        val movedRow = if (action.down) target.row + 1 else target.row - 1
        CaretLanding(NoteeEditorTableLineKind.Row, movedRow, target.column)
    }
    is NoteeEditorTableAction.InsertColumn -> {
        val newCol = if (action.right) target.column + 1 else target.column
        val parsedNew = tableOf(newTable) ?: return null
        val kind = when {
            target.lineKind == NoteeEditorTableLineKind.Delimiter -> NoteeEditorTableLineKind.Header
            target.lineKind == NoteeEditorTableLineKind.Row && newCol >= parsedNew.rows[target.row].writtenCells ->
                NoteeEditorTableLineKind.Header
            else -> target.lineKind
        }
        CaretLanding(kind, if (kind == NoteeEditorTableLineKind.Row) target.row else -1, newCol)
    }
    NoteeEditorTableAction.DeleteColumn -> {
        val replacementCol = minOf(target.column, target.columnCount - 2)
        CaretLanding(target.lineKind, target.row, replacementCol)
    }
    is NoteeEditorTableAction.MoveColumn -> {
        val movedCol = if (action.right) target.column + 1 else target.column - 1
        CaretLanding(target.lineKind, target.row, movedCol)
    }
    is NoteeEditorTableAction.AlignColumn,
    is NoteeEditorTableAction.ColourCell,
    is NoteeEditorTableAction.ColourRow,
    is NoteeEditorTableAction.ColourColumn,
    NoteeEditorTableAction.DeleteTable,
    -> null
}

private fun moveCaretInTable(
    text: String,
    target: NoteeEditorTableTarget,
    lineKind: NoteeEditorTableLineKind,
    row: Int,
    column: Int,
): NoteeEditorTableChange {
    val local = caretOffsetInTable(target.tableText, lineKind, row, column)
    return NoteeEditorTableChange(text, (target.blockStart + local).coerceIn(0, text.length))
}

// Finds the caret offset within a table slice by re-reading with tableOf: at end of text (or
// before {settings}), and between the two spaces in an empty |  | cell
private fun caretOffsetInTable(
    table: String,
    lineKind: NoteeEditorTableLineKind,
    row: Int,
    column: Int,
): Int {
    val parsed = tableOf(table) ?: return 0
    val headerLineStart = headerLineStartIn(table, parsed.caption != null)
    return when (lineKind) {
        NoteeEditorTableLineKind.Header -> {
            val col = column.coerceIn(0, parsed.columns.lastIndex)
            val cell = parsed.columns[col].header
            if (cell.text.isNotEmpty() || cell.settings != null) cell.end
            else emptyCellCaretInLine(table, headerLineStart, col)
        }
        NoteeEditorTableLineKind.Delimiter -> {
            val headerEnd = tableLineEndAt(table, headerLineStart)
            val delimStart = endAfterEol(table, headerEnd)
            val delimEnd = tableLineEndAt(table, delimStart)
            val delimLine = table.substring(delimStart, delimEnd)
            val cells = noteeTableLineCells(delimLine)
            if (cells.isEmpty()) return delimEnd
            val raw = cells[column.coerceIn(0, cells.lastIndex)]
            var end = raw.second
            while (end > raw.first && delimLine[end - 1].isNoteeSpace()) end--
            delimStart + end
        }
        NoteeEditorTableLineKind.Row -> {
            val safeRow = row.coerceIn(0, parsed.rows.lastIndex)
            val rowObj = parsed.rows[safeRow]
            val col = column.coerceIn(0, (rowObj.writtenCells - 1).coerceAtLeast(0))
            val cell = rowObj.cells[col]
            if (cell.text.isNotEmpty() || cell.settings != null) cell.end
            else emptyCellCaretInLine(table, rowObj.start, col)
        }
    }
}

private fun emptyCellCaretInLine(table: String, lineStart: Int, column: Int): Int {
    val lineEnd = tableLineEndAt(table, lineStart)
    val cells = noteeTableLineCells(table.substring(lineStart, lineEnd))
    if (cells.isEmpty()) return lineEnd
    val raw = cells[column.coerceIn(0, cells.lastIndex)]
    return lineStart + minOf(raw.second, raw.first + 1)
}

private fun headerLineStartIn(table: String, hasCaption: Boolean): Int {
    if (!hasCaption) return 0
    val firstEnd = tableLineEndAt(table, 0)
    return endAfterEol(table, firstEnd)
}

private fun shiftCaretAcrossEdits(caret: Int, blockStart: Int, edits: List<NoteeEdit>): Int {
    var shifted = caret
    for (edit in edits.sortedBy { it.start }) {
        val start = blockStart + edit.start
        val end = blockStart + edit.end
        val delta = edit.text.length - (edit.end - edit.start)
        when {
            end <= caret -> shifted += delta
            start < caret -> shifted = (shifted + delta).coerceIn(start, end + delta)
        }
    }
    return shifted
}

private fun startsWithPipeAfterSpaces(text: String, lineStart: Int, lineEnd: Int): Boolean {
    var index = lineStart
    while (index < lineEnd && text[index].isNoteeSpace()) index++
    return index < lineEnd && text[index] == '|'
}

private fun lineStartAt(text: String, first: Int, offset: Int): Int {
    if (offset <= first) return first
    var index = offset
    if (index < text.length && text[index] == '\n' && text[index - 1] == '\r') index--
    while (index > first && text[index - 1] != '\n' && text[index - 1] != '\r') index--
    return index
}

private fun tableLineEndAt(text: String, lineStart: Int): Int {
    var index = lineStart
    while (index < text.length && text[index] != '\n' && text[index] != '\r') index++
    return index
}

private fun endAfterEol(text: String, lineEnd: Int): Int {
    if (lineEnd >= text.length) return lineEnd
    return when {
        text[lineEnd] == '\r' && text.getOrNull(lineEnd + 1) == '\n' -> lineEnd + 2
        text[lineEnd] == '\n' || text[lineEnd] == '\r' -> lineEnd + 1
        else -> lineEnd
    }
}

private fun startBeforeEol(text: String, first: Int, lineStart: Int): Int {
    if (lineStart <= first) return lineStart
    val prev = text[lineStart - 1]
    return when {
        prev == '\n' && lineStart - 2 >= first && text[lineStart - 2] == '\r' -> lineStart - 2
        prev == '\n' || prev == '\r' -> lineStart - 1
        else -> lineStart
    }
}
