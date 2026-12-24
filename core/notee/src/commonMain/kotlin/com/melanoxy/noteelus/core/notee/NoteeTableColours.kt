package com.melanoxy.noteelus.core.notee

// The colours of a table's cells (4.11): a cell may end with a {bg=<colour>} group, after a space,
// with the names of the text colours. What reads it, and the pure functions the pane writes with

// The key of a cell's background colour
const val NOTEE_CELL_BACKGROUND = "bg"

// The settings that end the cell written from textStart to textEnd, its spaces left out: a {…} after
// a space, or alone in the cell, that reads as attributes. A { right after a character, as in ${x}
// or :red[x]{…}, starts none. Null when there are none
internal fun noteeCellSettingsOf(text: String, textStart: Int, textEnd: Int): NoteeCellSettings? {
    if (textEnd <= textStart || text[textEnd - 1] != '}') return null
    val open = text.lastIndexOf('{', textEnd - 1).takeIf { it >= textStart } ?: return null
    if (open > textStart && !text[open - 1].isNoteeSpace()) return null
    val group = readNoteeAttributeGroup(text.substring(open, textEnd)) ?: return null
    var background: NoteeColor? = null
    var hasIgnoredKeys = group.hasReservedWords
    var hasBackground = false
    group.attributes.forEach { attribute ->
        // The first bg is the one read; a second one, a flag or a name not known is ignored
        val isFirst = attribute.name.equals(NOTEE_CELL_BACKGROUND, ignoreCase = true) && !hasBackground
        val colour = attribute.value?.takeIf { it.kind == NoteeValueKind.Bare || it.kind == NoteeValueKind.Quoted }
            ?.let { value -> NoteeColor.fromCode(value.text) }
        if (isFirst) hasBackground = true
        if (isFirst && colour != null) background = colour else hasIgnoredKeys = true
    }
    return NoteeCellSettings(open, textEnd, background, hasIgnoredKeys)
}

// The group of a cell with its bg key set to this colour, or taken out when it is null. The other
// keys stay as typed. Empty when nothing is left in it
internal fun noteeCellGroupWith(group: String?, colour: NoteeColor?): String {
    if (group == null) return colour?.let { "{$NOTEE_CELL_BACKGROUND=${it.code}}" } ?: ""
    val read = readNoteeAttributeGroup(group) ?: return group
    val held = read.attributes.firstOrNull { it.name.equals(NOTEE_CELL_BACKGROUND, ignoreCase = true) }
    if (colour == null) {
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
    val pair = "$NOTEE_CELL_BACKGROUND=${colour.code}"
    return when {
        held?.value != null -> group.replaceRange(held.value.start, held.value.end, colour.code)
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
