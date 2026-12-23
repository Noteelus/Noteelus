package com.melanoxy.noteelus.core.notee

// Moving one line of a paragraph, or one item of a list with the items indented under it, as the
// pane's handles do. Each keeps its kind: a line joins a paragraph, between two of its lines or at
// one of its edges, or stands between two blocks as a paragraph of its own; an item joins a list at
// the level asked, or stands between two blocks as a list of its own. Its text is written as it is,
// byte for byte, but for an item's indent, which takes the level it lands at: its mark, its number
// and its box go as typed, and no list is renumbered (4.2). A piece never leaves its section

// What a handle takes
sealed class NoteePiece {
    // The part that holds it, as the parser gave it
    abstract val block: IntRange

    // The line at line of the paragraph at block, from 0
    data class Line(override val block: IntRange, val line: Int) : NoteePiece()

    // The item at item of the list at block, from 0, with the items indented under it
    data class Item(override val block: IntRange, val item: Int) : NoteePiece()
}

// Where it lands, next to or into a part of the same list of parts
sealed class NoteePieceLanding {
    abstract val block: IntRange

    // Between two blocks, after the part at block or before it: a paragraph of one line, or a list
    // of one item at the first level, with one empty line between it and that part
    data class NextTo(override val block: IntRange, val after: Boolean) : NoteePieceLanding()

    // Into the paragraph at block, before its line at before, or after its last for its line count
    data class IntoParagraph(override val block: IntRange, val before: Int) : NoteePieceLanding()

    // Into the list at block, before its item at before, or after its last for its item count, at
    // this level. Before the item itself or just after the items it takes, at another level, it stays
    // where it is with another indent
    data class IntoList(override val block: IntRange, val before: Int, val level: Int) : NoteePieceLanding()
}

// The deepest level a list reads, from 0 (4.2): a deeper item shows there
private const val DEEPEST_LEVEL = 7

// The one edit of whole lines that moves the piece, or null when the ranges are no parts of one
// list of this text, when it would land where it is, or when the note would read otherwise than
// the move means, as two parts joining or a table appearing
fun noteePieceMoveEdits(text: String, piece: NoteePiece, landing: NoteePieceLanding): List<NoteeEdit>? =
    noteePieceMoved(text, piece, landing)?.let { listOf(editBetween(text, it)) }

// The note once the piece moved, or null as above. The note is read again, and every part of it
// must read as before but for the two the move changes
fun noteePieceMoved(text: String, piece: NoteePiece, landing: NoteePieceLanding): String? {
    val blocks = parseNoteeBlocks(text)
    val siblings = siblingsOf(blocks, piece.block, landing.block) ?: return null
    val source = siblings.firstOrNull { it.isAt(piece.block) } ?: return null
    val target = siblings.firstOrNull { it.isAt(landing.block) } ?: return null
    val taken = takenOf(text, source, piece) ?: return null
    // A paragraph of one line, or a list taken whole, between two blocks: the block itself moves
    if (taken.isWhole && landing is NoteePieceLanding.NextTo) {
        return noteeBlockMoveEdits(text, piece.block, landing.block, landing.after)?.let(text::withNoteeEdits)
    }
    val cut = if (taken.isWhole) noteeBlockTakenOutEdit(text, piece.block) ?: return null else taken.cut
    val put = putOf(text, source, target, taken, piece, landing) ?: return null
    val moved = if (put.isInPlace) text.replaceRange(taken.start, taken.end, put.text) else joined(text, cut, put) ?: return null
    if (moved == text) return null
    val expected = shapesOf(text, blocks, siblings) { expectedShapes(text, siblings, source, target, taken, put, landing) }
    return moved.takeIf { shapesOf(it, parseNoteeBlocks(it), null) { emptyList() } == expected }
}

// The lines a handle takes, from the start of the first to the end of the last, its line end left
// out, and what leaves the note with them: the lines and one line end
private class Taken(
    val start: Int,
    val end: Int,
    val cut: NoteeEdit,
    // Its whole part: a paragraph of one line, or the first item of a list with every other under it
    val isWhole: Boolean,
    // The rank of the line, or of the first and last items it takes, and the level of the first
    val first: Int,
    val last: Int,
    val level: Int,
    // How each line taken reads: a line's text, or each item's shape at its level
    val items: List<NoteeListItem> = emptyList(),
)

private fun takenOf(text: String, source: NoteeBlock, piece: NoteePiece): Taken? = when (piece) {
    is NoteePiece.Line -> (source as? NoteeBlock.Paragraph)?.let { paragraph -> takenLineOf(text, paragraph, piece.line) }
    is NoteePiece.Item -> (source as? NoteeBlock.ItemList)?.let { list -> takenItemOf(text, list, piece.item) }
}

private fun takenLineOf(text: String, paragraph: NoteeBlock.Paragraph, line: Int): Taken? {
    val lines = linesOf(text, paragraph.start, paragraph.end)
    if (line !in lines.indices) return null
    val (start, end) = lines[line]
    // The line end under it goes with it; the last line's goes with the line end above it
    val cut = when {
        line < lines.lastIndex -> NoteeEdit(start, lines[line + 1].first, "")
        line > 0 -> NoteeEdit(lines[line - 1].second, end, "")
        else -> NoteeEdit(start, end, "")
    }
    return Taken(start, end, cut, isWhole = lines.size == 1, first = line, last = line, level = 0)
}

private fun takenItemOf(text: String, list: NoteeBlock.ItemList, item: Int): Taken? {
    val items = list.items
    if (item !in items.indices) return null
    var last = item
    while (last < items.lastIndex && items[last + 1].level > items[item].level) last++
    val start = items[item].start
    // An item's lines run to the line above the next item, the lines that go on with its text in
    val end = if (last < items.lastIndex) endOfLineBefore(text, items[last + 1].start) else list.end
    val cut = when {
        last < items.lastIndex -> NoteeEdit(start, items[last + 1].start, "")
        item > 0 -> NoteeEdit(endOfLineBefore(text, start), end, "")
        else -> NoteeEdit(start, end, "")
    }
    return Taken(start, end, cut, isWhole = item == 0 && last == items.lastIndex, first = item, last = last, level = items[item].level, items = items)
}

// What the move writes: at at, text; or, in place, the lines taken with another indent. rank is
// where it goes among the lines or the items of the part it joins, once the piece left it, and
// level the level of its first item there
private class Put(val at: Int, val text: String, val rank: Int = 0, val level: Int = 0, val isInPlace: Boolean = false)

private fun putOf(text: String, source: NoteeBlock, target: NoteeBlock, taken: Taken, piece: NoteePiece, landing: NoteePieceLanding): Put? =
    when (landing) {
        is NoteePieceLanding.NextTo -> {
            // A ``` or ::: line that opens or closes nothing could pair with what lands next to it
            if (target is NoteeBlock.UnclosedFence || target is NoteeBlock.ContainerCard) null else {
                val written = if (piece is NoteePiece.Item) reindented(text, taken, to = 0) else text.substring(taken.start, taken.end)
                val edit = if (landing.after) insertionAfter(text, target, written) else insertionBefore(text, target, written)
                Put(edit.start, edit.text)
            }
        }
        is NoteePieceLanding.IntoParagraph -> (target as? NoteeBlock.Paragraph)?.takeIf { piece is NoteePiece.Line }?.let { paragraph ->
            intoParagraph(text, paragraph, isOwn = target === source, taken, landing.before)
        }
        is NoteePieceLanding.IntoList -> (target as? NoteeBlock.ItemList)?.takeIf { piece is NoteePiece.Item }?.let { list ->
            intoList(text, list, isOwn = target === source, taken, landing.before, landing.level)
        }
    }

private fun intoParagraph(text: String, paragraph: NoteeBlock.Paragraph, isOwn: Boolean, taken: Taken, before: Int): Put? {
    val lines = linesOf(text, paragraph.start, paragraph.end)
    if (before !in 0..lines.size) return null
    // Just above itself or just under itself: where it is
    if (isOwn && (before == taken.first || before == taken.first + 1)) return null
    val written = text.substring(taken.start, taken.end)
    val rank = if (isOwn && before > taken.first) before - 1 else before
    return if (before < lines.size) {
        val at = lines[before].first
        Put(at, written + lineBreakAt(text, at), rank)
    } else {
        Put(paragraph.end, lineBreakAt(text, paragraph.end) + written, rank)
    }
}

private fun intoList(text: String, list: NoteeBlock.ItemList, isOwn: Boolean, taken: Taken, before: Int, level: Int): Put? {
    val items = list.items
    if (before !in 0..items.size || isOwn && before in taken.first + 1..taken.last) return null
    // The list around the place, the items taken left out
    val remaining = if (isOwn) items.subList(0, taken.first) + items.subList(taken.last + 1, items.size) else items
    val rank = if (isOwn && before > taken.last) before - (taken.last - taken.first + 1) else before
    val above = remaining.getOrNull(rank - 1)
    val below = remaining.getOrNull(rank)
    // As deep as the item under it at least, so that it adopts none of its neighbours, and one level
    // deeper than the item above it at most, as Tab makes it
    val lowest = below?.level ?: 0
    val deepest = minOf(DEEPEST_LEVEL, above?.let { it.level + 1 } ?: 0)
    if (level !in lowest..deepest) return null
    val isInPlace = isOwn && rank == taken.first
    if (isInPlace && level == taken.level) return null
    val written = reindented(text, taken, to = indentFor(text, remaining, rank, level))
    return when {
        isInPlace -> Put(taken.start, written, rank, level, isInPlace = true)
        below != null -> Put(below.start, written + lineBreakAt(text, below.start), rank, level)
        else -> Put(list.end, lineBreakAt(text, list.end) + written, rank, level)
    }
}

// The indent that reads as level at rank in this list: the one of the item under it or of the item
// above it at that level, else two spaces past the item it goes under, as Tab writes
private fun indentFor(text: String, items: List<NoteeListItem>, rank: Int, level: Int): Int {
    if (level == 0) return 0
    items.getOrNull(rank)?.takeIf { it.level == level }?.let { return indentAt(text, it.start) }
    for (index in rank - 1 downTo 0) {
        val item = items[index]
        if (item.level == level) return indentAt(text, item.start)
        if (item.level < level) return indentAt(text, item.start) + 2
    }
    return 0
}

// The lines taken, the first item's indent made to columns and the others moved as much: an item
// keeps its children and the lines that go on with its text, which keep two spaces at least. Byte
// for byte when the indent stays
private fun reindented(text: String, taken: Taken, to: Int): String {
    val delta = to - indentAt(text, taken.start)
    if (delta == 0 || taken.items.isEmpty()) return text.substring(taken.start, taken.end)
    val itemStarts = (taken.first..taken.last).map { taken.items[it].start }.toSet()
    return linesOf(text, taken.start, taken.end).joinToString("") { (start, end) ->
        var textStart = start
        while (textStart < end && text[textStart].isNoteeSpace()) textStart++
        val least = if (start in itemStarts) 0 else 2
        val line = " ".repeat(maxOf(least, indentAt(text, start) + delta)) + text.substring(textStart, end)
        line + text.substring(end, nextLineStart(text, end).coerceAtMost(taken.end))
    }
}

// How far the line at start is indented, a tab counting as four spaces
private fun indentAt(text: String, start: Int): Int {
    var indent = 0
    var index = start
    while (index < text.length && text[index].isNoteeSpace()) indent += if (text[index++] == '\t') 4 else 1
    return indent
}

// The text with the cut made and the lines written at put.at, which is never inside the cut
private fun joined(text: String, cut: NoteeEdit, put: Put): String? = when {
    put.at <= cut.start -> text.substring(0, put.at) + put.text + text.substring(put.at, cut.start) + cut.text + text.substring(cut.end)
    put.at >= cut.end -> text.substring(0, cut.start) + cut.text + text.substring(cut.end, put.at) + put.text + text.substring(put.at)
    else -> null
}

// ---- THE CHECK ----

// How the parts of the note read, in order, the parts of each section in it: a paragraph by its
// lines, a list by each item's level and lines, any other part by its text. The parts of group, when
// it is met, read as groupShapes says instead
private fun shapesOf(text: String, blocks: List<NoteeBlock>, group: List<NoteeBlock>?, groupShapes: () -> List<String>): List<String> {
    val parts = blocks.filter { it !is NoteeBlock.Blank }
    if (group != null && parts.size == group.size && parts.indices.all { parts[it] === group[it] }) return groupShapes()
    return parts.flatMap { part ->
        if (part is NoteeBlock.Container) {
            listOf("::: " + text.substring(part.start, lineEndAt(text, part.start))) + shapesOf(text, part.blocks, group, groupShapes) + ":::"
        } else shapesOf(text, part)
    }
}

private fun shapesOf(text: String, part: NoteeBlock): List<String> = when (part) {
    is NoteeBlock.Blank -> emptyList()
    is NoteeBlock.Container -> shapesOf(text, listOf(part), null) { emptyList() }
    is NoteeBlock.Paragraph -> listOf(paragraphShape(paragraphLines(text, part)))
    is NoteeBlock.ItemList -> listOf(listShape(part.items.map { itemShape(text, it, it.level) }))
    else -> listOf((part::class.simpleName ?: "") + " " + text.substring(part.start, part.end))
}

private fun paragraphLines(text: String, paragraph: NoteeBlock): List<String> =
    linesOf(text, paragraph.start, paragraph.end).map { (start, end) -> text.substring(start, end) }

private fun paragraphShape(lines: List<String>) = "paragraph " + lines.joinToString("\u0000")

private fun listShape(items: List<String>) = "list " + items.joinToString("\u0000")

// An item by its level, its line without its indent, and its text with the lines that go on with it
private fun itemShape(text: String, item: NoteeListItem, level: Int): String {
    var start = item.start
    while (start < item.end && text[start].isNoteeSpace()) start++
    return "$level\u0001${text.substring(start, item.end)}\u0001${item.text}"
}

// The parts of the list that holds the piece, as the move means them to read
private fun expectedShapes(
    text: String, siblings: List<NoteeBlock>, source: NoteeBlock, target: NoteeBlock, taken: Taken, put: Put, landing: NoteePieceLanding,
): List<String> {
    val isLine = source is NoteeBlock.Paragraph
    val movedLine = text.substring(taken.start, taken.end)
    // The items taken at the level they land at: the first item's, or the first level between blocks.
    // Its own items keep their depth under it: one that would go past the deepest level would show
    // at it, beside its parent, and the note would read otherwise
    val landsAt = if (landing is NoteePieceLanding.IntoList) landing.level else 0
    val movedItems = if (isLine) emptyList() else (taken.first..taken.last).map { index ->
        val item = taken.items[index]
        itemShape(text, item, item.level - taken.level + landsAt)
    }
    return siblings.flatMap { part ->
        val lines = if (part is NoteeBlock.Paragraph) paragraphLines(text, part).toMutableList() else null
        val items = if (part is NoteeBlock.ItemList) part.items.map { itemShape(text, it, it.level) }.toMutableList() else null
        if (part === source) {
            if (isLine) lines?.removeAt(taken.first) else repeat(taken.last - taken.first + 1) { items?.removeAt(taken.first) }
        }
        val isGone = part === source && taken.isWhole
        val own = when {
            isGone -> emptyList()
            lines != null -> listOf(paragraphShape(lines))
            items != null -> listOf(listShape(items))
            else -> shapesOf(text, part)
        }
        if (part !== target) own else when (landing) {
            is NoteePieceLanding.NextTo -> {
                val alone = if (isLine) paragraphShape(listOf(movedLine)) else listShape(movedItems)
                if (landing.after) own + alone else listOf(alone) + own
            }
            is NoteePieceLanding.IntoParagraph -> listOf(paragraphShape(lines.orEmpty().toMutableList().apply { add(put.rank, movedLine) }))
            is NoteePieceLanding.IntoList -> listOf(listShape(items.orEmpty().toMutableList().apply { addAll(put.rank, movedItems) }))
        }
    }
}

// ---- LINES ----

// How many lines a text holds: \r\n, \r and \n each end one
fun noteeLineCountOf(text: String): Int {
    var count = 1
    text.forEachIndexed { index, char ->
        if (char == '\n' || char == '\r' && text.getOrNull(index + 1) != '\n') count++
    }
    return count
}

// The lines from start to end, each from its start to its end, its line end left out
private fun linesOf(text: String, start: Int, end: Int): List<Pair<Int, Int>> {
    val lines = mutableListOf<Pair<Int, Int>>()
    var lineStart = start
    while (true) {
        var lineEnd = lineStart
        while (lineEnd < end && text[lineEnd] != '\n' && text[lineEnd] != '\r') lineEnd++
        lines += lineStart to lineEnd
        if (lineEnd >= end) return lines
        lineStart = nextLineStart(text, lineEnd)
    }
}

// Where the next line starts, after the line end at lineEnd
private fun nextLineStart(text: String, lineEnd: Int): Int = when {
    lineEnd >= text.length -> lineEnd
    text.startsWith("\r\n", lineEnd) -> lineEnd + 2
    else -> lineEnd + 1
}

// Where the line above the line that starts at lineStart ends, its line end left out
private fun endOfLineBefore(text: String, lineStart: Int): Int =
    if (lineStart >= 2 && text.startsWith("\r\n", lineStart - 2)) lineStart - 2 else lineStart - 1

// The one edit that turns text into result: from the first character where they differ to the last,
// never between the \r and the \n of one line end
private fun editBetween(text: String, result: String): NoteeEdit {
    val shortest = minOf(text.length, result.length)
    var start = 0
    while (start < shortest && text[start] == result[start]) start++
    if (start > 0 && text[start - 1] == '\r' && text.getOrNull(start) == '\n') start--
    var tail = 0
    while (tail < shortest - start && text[text.length - 1 - tail] == result[result.length - 1 - tail]) tail++
    if (tail > 0 && text[text.length - tail] == '\n' && text.getOrNull(text.length - tail - 1) == '\r') tail--
    return NoteeEdit(start, text.length - tail, result.substring(start, result.length - tail))
}
