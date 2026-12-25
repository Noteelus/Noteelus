package com.melanoxy.noteelus.core.notee

// Moving a block of the note up or down, and writing a new one after a block, as the rendered pane
// does with its handle and its +. A block is any run of whole lines the parser reads as one part:
// from its start to the end of its last line, its line break left out. A picture alone between
// blank lines is a paragraph of its own, so it moves alone; one inside a paragraph moves with it

// The edits that move the block at moved next to the block at target, after it or before it. Both
// are ranges the parser gave for this text, and both must be parts of the same list: the same note,
// or the same ::: section, so that a block never leaves its section. The moved lines are written as
// they are, byte for byte, with one blank line on each side, in the note's own line end. Null when
// the ranges are not two parts of one list as this text reads, or when the block would land where
// it already is
fun noteeBlockMoveEdits(text: String, moved: IntRange, target: IntRange, after: Boolean): List<NoteeEdit>? {
    val siblings = siblingsOf(parseNoteeBlocks(text), moved, target) ?: return null
    val index = siblings.indexOfFirst { it.start == moved.first }
    val targetIndex = siblings.indexOfFirst { it.start == target.first }
    if (index == targetIndex) return null
    // Just after the part before it, or just before the part after it: where it already is
    if (after && targetIndex == index - 1 || !after && targetIndex == index + 1) return null
    // A ``` or ::: line that opens or closes nothing would change how the lines around it read
    if (siblings[index] is NoteeBlock.UnclosedFence || siblings[index] is NoteeBlock.ContainerCard) return null

    val start = moved.first
    val end = lineEndAt(text, moved.last + 1)
    val lines = text.substring(start, end)
    val cut = cutOf(text, siblings, index, start, end)
    val place = siblings[targetIndex]
    val put = if (after) insertionAfter(text, place, lines) else insertionBefore(text, place, lines)
    val edits = listOf(cut, put).sortedBy { it.start }

    // The note is read again: the moved lines must be the same part, in a list of as many parts, so
    // that a move never changes how the lines around it read
    val movedText = text.withNoteeEdits(edits)
    val newStart = put.start + put.text.indexOf(lines) - if (cut.start < put.start) cut.end - cut.start - cut.text.length else 0
    val newRange = newStart until newStart + moved.last + 1 - moved.first
    val newSiblings = siblingsOf(parseNoteeBlocks(movedText), newRange, newRange) ?: return null
    val isTheSamePart = newSiblings.size == siblings.size &&
        newSiblings.first { it.isAt(newRange) }::class == siblings[index]::class
    return edits.takeIf { isTheSamePart }
}

// The edit that takes the block at range out of its list as a move does, as a picture alone that
// joins a gallery: the larger gap around it stays between its neighbours. Null when range is no
// part of the text, or the only one
fun noteeBlockTakenOutEdit(text: String, range: IntRange): NoteeEdit? {
    val siblings = siblingsOf(parseNoteeBlocks(text), range, range) ?: return null
    val index = siblings.indexOfFirst { it.isAt(range) }
    if (index < 0 || siblings.size < 2) return null
    return cutOf(text, siblings, index, range.first, lineEndAt(text, range.last + 1))
}

// The block from start to end goes with one of the gaps around it, and the other stays between its
// two neighbours: the larger one, the one under it when they are as large, so that the empty lines
// the writer left there stay (4.2) and the neighbours never join into one paragraph. When neither
// gap has a blank line, the neighbours get one (principle 8)
private fun cutOf(text: String, siblings: List<NoteeBlock>, index: Int, start: Int, end: Int): NoteeEdit {
    val previous = siblings.getOrNull(index - 1)
    val next = siblings.getOrNull(index + 1)
    val blanksAfter = blankLinesAfter(text, end)
    val blanksBefore = blankLinesBefore(text, start)
    val isTight = blanksAfter == 0 && blanksBefore == 0
    val kept = if (previous != null && next != null && isTight) lineEndOf(text, start) else ""
    val withTheGapBefore = next == null || previous != null && blanksBefore <= blanksAfter
    return if (withTheGapBefore) {
        NoteeEdit(lineEndAt(text, previous!!.end), end, kept)
    } else {
        NoteeEdit(start, next!!.start, kept)
    }
}

// The edit that writes a new block after the block at after, with one blank line on each side, and
// where the new block starts in the text once written. Null when after is no part of this text
fun noteeBlockInsertEdit(text: String, after: IntRange, block: String): Pair<NoteeEdit, Int>? {
    val place = partAt(parseNoteeBlocks(text), after) ?: return null
    // A new fence or section under a ``` or ::: line that opens nothing could pair with it
    if (place is NoteeBlock.UnclosedFence || place is NoteeBlock.ContainerCard) return null
    val edit = insertionAfter(text, place, block)
    return edit to edit.start + lineEndOf(text, edit.start).length * 2
}

// The edit that writes a new block before the block at before, with one blank line on each side,
// and where the new block starts in the text once written. Null when before is no part of this text
fun noteeBlockInsertBeforeEdit(text: String, before: IntRange, block: String): Pair<NoteeEdit, Int>? {
    val place = partAt(parseNoteeBlocks(text), before) ?: return null
    if (place is NoteeBlock.UnclosedFence || place is NoteeBlock.ContainerCard) return null
    val edit = insertionBefore(text, place, block)
    return edit to edit.start + edit.text.length - block.length - lineEndOf(text, edit.start).length * 2
}

/**
 * Returns a zero-width insertion `(offset, insertedText, blockStart)` inside an empty [NoteeBlock.Container]
 * immediately after its opener line, or `null` when the container is missing or non-empty.
 */
fun noteeBlockInsertInContainerEdit(text: String, container: IntRange, block: String): Triple<Int, String, Int>? {
    val place = partAt(parseNoteeBlocks(text), container) as? NoteeBlock.Container ?: return null
    if (place.blocks.any { it !is NoteeBlock.Blank }) return null
    val at = lineEndAt(text, place.start)
    val nl = lineEndOf(text, at)
    return Triple(at, nl + block, at + nl.length)
}

// The edit that writes a new block on the blank line at lineStart, keeping a blank line on each
// side where another block sits directly above or below it, and where the new block starts once
// written. Null when lineStart is not the start of a blank line in text
fun noteeBlockInsertAtEmptyLineEdit(text: String, lineStart: Int, block: String): Pair<NoteeEdit, Int>? {
    if (lineStart < noteeFirstLineStart(text) || lineStart > text.length || !isNoteeLineStart(text, lineStart)) return null
    val lineEnd = lineEndAt(text, lineStart)
    for (i in lineStart until lineEnd) if (!text[i].isNoteeSpace()) return null
    val nl = lineEndOf(text, lineStart)
    val head = if (hasABlankLineOrNothingBefore(text, lineStart)) "" else nl
    val tail = if (hasABlankLineOrNothingAfter(text, lineEnd)) "" else nl
    val edit = NoteeEdit(lineStart, lineEnd, head + block + tail)
    return edit to (lineStart + head.length)
}

// The edit that writes a new block right after the line ending at lineEnd (splitting a multi-line
// paragraph at that line), with a blank line on each side where content sits, and where the new
// block starts once written. Null when lineEnd is not a line end in text
fun noteeBlockInsertAfterLineEdit(text: String, lineEnd: Int, block: String): Pair<NoteeEdit, Int>? {
    if (lineEnd < noteeFirstLineStart(text) || lineEnd > text.length || !isNoteeLineEnd(text, lineEnd)) return null
    val nl = lineEndOf(text, lineEnd)
    val breakLen = when {
        text.startsWith("\r\n", lineEnd) -> 2
        lineEnd < text.length && (text[lineEnd] == '\n' || text[lineEnd] == '\r') -> 1
        else -> 0
    }
    val afterBreak = lineEnd + breakLen
    val head = nl + nl
    val tail = when {
        afterBreak >= text.length -> ""
        hasABlankLineOrNothingAfter(text, lineEnd) -> nl
        else -> nl + nl
    }
    val edit = NoteeEdit(lineEnd, afterBreak, head + block + tail)
    return edit to (lineEnd + head.length)
}

// After the place: a blank line, then the lines. One more line end when the place had no blank line
// under it, so that the lines never join what follows
internal fun insertionAfter(text: String, place: NoteeBlock, lines: String): NoteeEdit {
    val at = lineEndAt(text, place.end)
    val nl = lineEndOf(text, at)
    val tail = if (hasABlankLineOrNothingAfter(text, at)) "" else nl
    return NoteeEdit(at, at, nl + nl + lines + tail)
}

// Before the place: the lines, then a blank line. One more line end before them when the place had
// a line just above it, as a section's opener
internal fun insertionBefore(text: String, place: NoteeBlock, lines: String): NoteeEdit {
    val at = place.start
    val nl = lineEndOf(text, at)
    val head = if (hasABlankLineOrNothingBefore(text, at)) "" else nl
    return NoteeEdit(at, at, head + lines + nl + nl)
}

// The list of parts that holds both ranges, the blank lines left out, or null
internal fun siblingsOf(blocks: List<NoteeBlock>, moved: IntRange, target: IntRange): List<NoteeBlock>? {
    val parts = blocks.filter { it !is NoteeBlock.Blank }
    if (parts.any { it.isAt(moved) } && parts.any { it.isAt(target) }) return parts
    // The parser puts 8 containers at most one inside the other: this goes 8 times deep at most
    return parts.filterIsInstance<NoteeBlock.Container>().firstNotNullOfOrNull { siblingsOf(it.blocks, moved, target) }
}

private fun partAt(blocks: List<NoteeBlock>, range: IntRange): NoteeBlock? =
    blocks.firstOrNull { it !is NoteeBlock.Blank && it.isAt(range) }
        ?: blocks.filterIsInstance<NoteeBlock.Container>().firstNotNullOfOrNull { partAt(it.blocks, range) }

internal fun NoteeBlock.isAt(range: IntRange) = start == range.first && end == range.last + 1

// The end of the line that holds offset
fun lineEndAt(text: String, offset: Int): Int {
    var end = offset
    while (!isNoteeLineEnd(text, end)) end++
    return end
}

// The line end the note uses there: the one of the line at offset, else the note's first one, else \n
private fun lineEndOf(text: String, offset: Int): String = lineBreakAt(text, offset)

// The same, for the moves of a line or an item
internal fun lineBreakAt(text: String, offset: Int): String {
    val end = lineEndAt(text, offset)
    return when {
        text.startsWith("\r\n", end) -> "\r\n"
        end < text.length -> text[end].toString()
        else -> Regex("\r\n|\r|\n").find(text)?.value ?: "\n"
    }
}

// Whether a blank line, or the end of the note, comes before the next line that holds something
private fun hasABlankLineOrNothingAfter(text: String, lineEnd: Int): Boolean {
    var offset = lineEnd
    var ends = 0
    while (offset < text.length) {
        val char = text[offset]
        when {
            char == '\r' && text.getOrNull(offset + 1) == '\n' -> { ends++; offset += 2 }
            char == '\n' || char == '\r' -> { ends++; offset++ }
            char.isNoteeSpace() -> offset++
            else -> return ends >= 2
        }
    }
    return true
}

// Whether a blank line, or the start of the note, comes after the last line above that holds something
private fun hasABlankLineOrNothingBefore(text: String, lineStart: Int): Boolean {
    var offset = lineStart
    var ends = 0
    val first = noteeFirstLineStart(text)
    while (offset > first) {
        val char = text[offset - 1]
        when {
            char == '\n' && text.getOrNull(offset - 2) == '\r' -> { ends++; offset -= 2 }
            char == '\n' || char == '\r' -> { ends++; offset-- }
            char.isNoteeSpace() -> offset--
            else -> return ends >= 2
        }
    }
    return true
}

// How many blank lines come before the next line that holds something, or the end of the note
private fun blankLinesAfter(text: String, lineEnd: Int): Int {
    var offset = lineEnd
    var ends = 0
    while (offset < text.length) {
        val char = text[offset]
        when {
            char == '\r' && text.getOrNull(offset + 1) == '\n' -> { ends++; offset += 2 }
            char == '\n' || char == '\r' -> { ends++; offset++ }
            char.isNoteeSpace() -> offset++
            else -> return ends - 1
        }
    }
    return ends
}

// How many blank lines come after the last line above that holds something, or the start of the note
private fun blankLinesBefore(text: String, lineStart: Int): Int {
    var offset = lineStart
    var ends = 0
    val first = noteeFirstLineStart(text)
    while (offset > first) {
        val char = text[offset - 1]
        when {
            char == '\n' && text.getOrNull(offset - 2) == '\r' -> { ends++; offset -= 2 }
            char == '\n' || char == '\r' -> { ends++; offset-- }
            char.isNoteeSpace() -> offset--
            else -> return ends - 1
        }
    }
    return ends
}
