package com.melanoxy.noteelus.core.notee

// The colours of a table's cells (4.11): a cell may end with a {bg=<colour>} group, after a space,
// with the names of the text colours. What reads it, and the pure functions the pane writes with

// The keys of a cell's background colour and explicit size
const val NOTEE_CELL_BACKGROUND = "bg"
const val NOTEE_CELL_WIDTH = "w"
const val NOTEE_CELL_HEIGHT = "h"
const val NOTEE_TABLE_MIN_COLUMN_WIDTH_DP = 40
const val NOTEE_TABLE_MAX_COLUMN_WIDTH_DP = 1200
const val NOTEE_TABLE_MIN_ROW_HEIGHT_DP = 24
const val NOTEE_TABLE_MAX_ROW_HEIGHT_DP = 800

private fun parseBoundedDp(text: String, min: Int, max: Int): Int? {
    if (text.isEmpty() || text.length > 5) return null
    for (i in text.indices) {
        if (text[i] !in '0'..'9') return null
    }
    val value = text.toIntOrNull() ?: return null
    return value.takeIf { it in min..max }
}

// The settings that end the cell written from textStart to textEnd, its spaces left out: a {…} after
// a space, or alone in the cell, that reads as attributes. A { right after a character, as in ${x}
// or :red[x]{…}, starts none. Null when there are none. Column widths (w=<dp>) are only read on
// header cells; row heights (h=<dp>) are read on both header and body cells
internal fun noteeCellSettingsOf(
    text: String,
    textStart: Int,
    textEnd: Int,
    isHeader: Boolean = false,
): NoteeCellSettings? {
    if (textEnd <= textStart || text[textEnd - 1] != '}') return null
    val open = text.lastIndexOf('{', textEnd - 1).takeIf { it >= textStart } ?: return null
    if (open > textStart && !text[open - 1].isNoteeSpace()) return null
    val group = readNoteeAttributeGroup(text.substring(open, textEnd)) ?: return null
    var background: NoteeColor? = null
    var widthDp: Int? = null
    var heightDp: Int? = null
    var hasIgnoredKeys = group.hasReservedWords
    var hasBackground = false
    var hasWidth = false
    var hasHeight = false
    group.attributes.forEach { attribute ->
        val rawValue = attribute.value?.takeIf { it.kind == NoteeValueKind.Bare || it.kind == NoteeValueKind.Quoted }?.text
        when {
            attribute.name.equals(NOTEE_CELL_BACKGROUND, ignoreCase = true) && !hasBackground -> {
                hasBackground = true
                val colour = rawValue?.let { NoteeColor.fromCode(it) }
                if (colour != null) background = colour else hasIgnoredKeys = true
            }
            isHeader && attribute.name.equals(NOTEE_CELL_WIDTH, ignoreCase = true) && !hasWidth -> {
                hasWidth = true
                val parsed = rawValue?.let { parseBoundedDp(it, NOTEE_TABLE_MIN_COLUMN_WIDTH_DP, NOTEE_TABLE_MAX_COLUMN_WIDTH_DP) }
                if (parsed != null) widthDp = parsed else hasIgnoredKeys = true
            }
            attribute.name.equals(NOTEE_CELL_HEIGHT, ignoreCase = true) && !hasHeight -> {
                hasHeight = true
                val parsed = rawValue?.let { parseBoundedDp(it, NOTEE_TABLE_MIN_ROW_HEIGHT_DP, NOTEE_TABLE_MAX_ROW_HEIGHT_DP) }
                if (parsed != null) heightDp = parsed else hasIgnoredKeys = true
            }
            else -> hasIgnoredKeys = true
        }
    }
    return NoteeCellSettings(open, textEnd, background, hasIgnoredKeys, widthDp, heightDp)
}

// The group of a cell with its bg key set to this colour, or taken out when it is null. The other
// keys stay as typed. Empty when nothing is left in it
internal fun noteeCellGroupWith(group: String?, colour: NoteeColor?): String =
    noteeCellGroupWithKey(group, NOTEE_CELL_BACKGROUND, colour?.code)

// The group of a cell with `key` set to `value`, or removed when `value` is null. Other keys stay
// as typed. Returns empty string when no attributes or reserved words remain
internal fun noteeCellGroupWithKey(group: String?, key: String, value: String?): String {
    if (group == null) return value?.let { "{$key=$it}" } ?: ""
    val read = readNoteeAttributeGroup(group) ?: return group
    val held = read.attributes.firstOrNull { it.name.equals(key, ignoreCase = true) }
    if (value == null) {
        if (held == null) return group
        var start = held.start
        var end = held.value?.end ?: (held.start + held.name.length)
        while (start > 1 && group[start - 1].isNoteeSpace()) start--
        // The first of the group takes the spaces after it instead, so that { stays where it was
        if (start == 1) while (end < group.length - 1 && group[end].isNoteeSpace()) end++
        val left = group.substring(0, start) + group.substring(end)
        val after = readNoteeAttributeGroup(left)
        return if (after != null && after.attributes.isEmpty() && !after.hasReservedWords) "" else left
    }
    val pair = "$key=$value"
    return when {
        held?.value != null -> group.replaceRange(held.value.start, held.value.end, value)
        // A flag, {bg}: its name becomes the key and its value
        held != null -> group.replaceRange(held.start, held.start + held.name.length, pair)
        read.attributes.isNotEmpty() -> read.attributes.last().let { last ->
            val after = last.value?.end ?: (last.start + last.name.length)
            group.replaceRange(after, after, " $pair")
        }
        // Only a #word or a .word: after them, since one right after the { would be glued to it
        read.hasReservedWords -> {
            val close = group.length - 1
            group.replaceRange(close, close, (if (group[close - 1].isNoteeSpace()) "" else " ") + pair)
        }
        else -> "{$pair}"
    }
}

// The cells of the rectangle with this background, or with none when it is null, each keeping its
// text, the spaces around it and its other settings. Null when the table would not read as meant
fun noteeCellsColoured(table: String, rect: NoteeCellRect, colour: NoteeColor?): List<NoteeEdit>? {
    val read = tableOf(table) ?: return null
    val top = maxOf(rect.top, 0)
    val bottom = minOf(rect.bottom, read.rows.lastIndex)
    val left = maxOf(rect.left, 0)
    val right = minOf(rect.right, read.columns.lastIndex)
    if (top > bottom || left > right) return null
    val colours = mutableMapOf<Pair<Int, Int>, NoteeColor?>()
    for (row in top..bottom) for (column in left..right) colours[row to column] = colour
    return noteeCellsWritten(table, read, writes = emptyMap(), colours = colours)
}

// Every cell of the row with this background, or with none
fun noteeRowColoured(table: String, row: Int, colour: NoteeColor?): List<NoteeEdit>? {
    val read = tableOf(table) ?: return null
    if (row !in read.rows.indices) return null
    return noteeCellsColoured(table, NoteeCellRect(row, 0, row, read.columns.lastIndex), colour)
}

// Every cell of the column, its header included, with this background, or with none
fun noteeColumnColoured(table: String, column: Int, colour: NoteeColor?): List<NoteeEdit>? {
    val read = tableOf(table) ?: return null
    if (column !in read.columns.indices) return null
    val colours = mutableMapOf<Pair<Int, Int>, NoteeColor?>(NOTEE_HEADER_ROW to column to colour)
    for (row in read.rows.indices) colours[row to column] = colour
    return noteeCellsWritten(table, read, writes = emptyMap(), colours = colours)
}

// A single cell (header when row == NOTEE_HEADER_ROW, or body row) with this background, or none
fun noteeCellColoured(table: String, row: Int, column: Int, colour: NoteeColor?): List<NoteeEdit>? {
    val read = tableOf(table) ?: return null
    if (column !in read.columns.indices) return null
    if (row != NOTEE_HEADER_ROW && row !in read.rows.indices) return null
    return noteeCellsWritten(table, read, writes = emptyMap(), colours = mapOf(row to column to colour))
}

// Every cell of the header row with this background, or none
fun noteeHeaderRowColoured(table: String, colour: NoteeColor?): List<NoteeEdit>? {
    val read = tableOf(table) ?: return null
    val colours = read.columns.indices.associate { col -> (NOTEE_HEADER_ROW to col) to colour }
    return noteeCellsWritten(table, read, writes = emptyMap(), colours = colours)
}
