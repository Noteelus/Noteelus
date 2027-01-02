package com.melanoxy.noteelus.core.notee

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.core.notee.format.TextAndSelection

// Formatting on the text selected in the pane (docs/design/pane-editable.md, lot 6k): the toolbar's
// own functions run on the text a block shows, and the pane writes what they change into the block

// The range of a text of the pane that a toolbar function acts on, for a selection of what it shows.
// A selection runs from the source of its first character until the source of its last, inside the
// marks around them, and a value or a chip it cuts is taken whole, since each of its characters comes
// from the whole of it. A caret goes next to the letter it touches, so that the function finds the
// word, or takes the value it touches. Null at a caret that touches neither: the editor would write an
// empty pair of marks there, which the pane never shows
fun noteeFormatRangeOf(text: String, shown: TextRange, valueOf: ((String) -> NoteeShownValue)?): TextRange? {
    val (inline, map) = parseNoteeInlineWithMap(text, valueOf)
    val size = minOf(inline.text.length, map.size)
    val from = shown.min.coerceIn(0, size)
    val to = shown.max.coerceIn(0, size)
    if (from < to) return TextRange(map.sourceStart(from), map.sourceEnd(to - 1))
    fun isLetter(index: Int) = index in 0 until size && !map.isAtomic(index) && inline.text[index].isLetterOrDigit()
    fun isValue(index: Int) = index in 0 until size && map.isAtomic(index)
    return when {
        isLetter(from - 1) -> TextRange(map.sourceEnd(from - 1))
        isLetter(from) -> TextRange(map.sourceStart(from))
        isValue(from - 1) -> TextRange(map.sourceStart(from - 1), map.sourceEnd(from - 1))
        isValue(from) -> TextRange(map.sourceStart(from), map.sourceEnd(from))
        else -> null
    }
}

// What a toolbar function writes into the block of note from start, for a selection of the text of
// that kind it shows: the block once written and its text then, or null when nothing may be written.
// The function runs on that text alone, so that it never touches the marks of the block, as the # of
// a title or the > of a quote. The pane must show the same text once written, its styles only
// changed, and the note must read the same around it: else nothing is written. Code is never
// formatted. kind is null for a paragraph, whose block is all its text. A function that writes text,
// as a link with its text typed, gets the caret as it is at any place, and may change what is shown:
// it checks that itself. The caret it gives back is told as an offset of the shown text
fun noteePaneFormatEditOf(
    note: String,
    start: Int,
    block: String,
    kind: NoteePaneText?,
    shown: TextRange,
    format: (TextAndSelection) -> TextAndSelection,
    valueOf: ((String) -> NoteeShownValue)? = null,
    blocksOf: (String) -> List<NoteeBlock> = ::parseNoteeBlocks,
    writesText: Boolean = false,
): NoteePaneFormatted? {
    if (kind?.isPlain == true) return null
    val lines = if (kind == null) NoteeTextLines(listOf(NoteeTextRange(0, block.length)), newLinePrefix = "") else kind.linesOf(block) ?: return null
    val text = lines.textOf(block)
    val range = (if (writesText) noteeCaretRangeOf(text, shown, valueOf) else noteeFormatRangeOf(text, shown, valueOf)) ?: return null
    val result = format(TextAndSelection(text, range))
    val formatted = result.text
    if (formatted == text) return null
    if (!writesText) {
        val before = parseNoteeInline(text, valueOf)
        val after = parseNoteeInline(formatted, valueOf)
        // A mark that changes no style of what is shown would only leave marks in the note that
        // nobody sees, as :red[:red[rouge]] for a colour asked from the space before a red word
        if (after.text != before.text || noteeShownStylesOf(after) == noteeShownStylesOf(before)) return null
    }
    val edit = lines.blockEditOf(block, noteeChangeOf(text, formatted)) ?: return null
    val newBlock = block.replaceRange(edit.start, edit.end, edit.text)
    val newNote = note.substring(0, start) + newBlock + note.substring(start + block.length)
    val before = blocksOf(note)
    val after = blocksOf(newNote)
    val oldEnd = start + block.length
    val newEnd = start + newBlock.length
    val keeps = if (kind == null) noteeKeepsItsBlocks(before, after, start, oldEnd, newEnd) else
        kind.linesOf(newBlock)?.textOf(newBlock) == formatted && noteeKeepsTheBlocksAround(before, after, start, oldEnd, newEnd) &&
            kind.keepsKind(noteeBlockAt(before, start), noteeBlockAt(after, start))
    if (!keeps) return null
    val (_, map) = parseNoteeInlineWithMap(formatted, valueOf)
    val caret = (0 until map.size).count { map.sourceEnd(it) <= result.selection.max }
    return NoteePaneFormatted(newBlock, formatted, caret)
}

// What a toolbar function wrote into a block of the pane: the block, its text, and the caret it gave
// as an offset of the text shown
data class NoteePaneFormatted(val block: String, val text: String, val caret: Int)

// The range a function that writes text acts on: a selection as for a mark, a value it cuts taken
// whole, and a caret where it is, just after the character before it
private fun noteeCaretRangeOf(text: String, shown: TextRange, valueOf: ((String) -> NoteeShownValue)?): TextRange? {
    if (!shown.collapsed) return noteeFormatRangeOf(text, shown, valueOf)
    val (inline, map) = parseNoteeInlineWithMap(text, valueOf)
    val size = minOf(inline.text.length, map.size)
    val at = shown.min.coerceIn(0, size)
    return TextRange(
        when {
            at > 0 -> map.sourceEnd(at - 1)
            size > 0 -> map.sourceStart(0)
            else -> text.length
        }
    )
}

// What a toolbar function makes of the text of a cell, which the cell shows as typed while it has the
// focus, and the selection it gives: the same rules as in the other texts of the pane, a value cut
// taken whole, a caret by no letter or value refused, and the same text shown once written. A
// formula is never formatted, since its marks would be read as part of it. Null when nothing changes
fun noteeFormattedCellOf(cell: String, selection: TextRange, format: (TextAndSelection) -> TextAndSelection): TextAndSelection? {
    if (cell.trimStart().startsWith('=')) return null
    val (inline, map) = parseNoteeInlineWithMap(cell, ::anyValue)
    val values = (0 until map.size).filter(map::isAtomic).map { map.sourceStart(it) until map.sourceEnd(it) }.distinct()
    var from = selection.min.coerceIn(0, cell.length)
    var to = selection.max.coerceIn(0, cell.length)
    if (from == to) {
        val value = values.firstOrNull { from in it.first..it.last + 1 }
        when {
            value != null -> { from = value.first; to = value.last + 1 }
            cell.getOrNull(from - 1)?.isLetterOrDigit() != true && cell.getOrNull(from)?.isLetterOrDigit() != true -> return null
        }
    } else {
        values.forEach { value ->
            if (from in value.first + 1..value.last) from = value.first
            if (to in value.first + 1..value.last) to = value.last + 1
        }
    }
    val formatted = format(TextAndSelection(cell, TextRange(from, to)))
    if (formatted.text == cell || parseNoteeInline(formatted.text, ::anyValue).text != inline.text) return null
    // A number in marks is a text, and the formulas that add it up would read it no more
    if (noteeCellValueOf(cell.trim()) is NoteeData.Number && noteeCellValueOf(formatted.text.trim()) !is NoteeData.Number) return null
    return formatted
}

// Whether a cell of the header (row -1) or the Table: line (row -2) still gives the name formulas
// read it by once formatted: bold keeps prix, a colour would make it red_prix. A row's cell names
// nothing
fun noteeFormatKeepsTheName(row: Int, before: String, after: String): Boolean = when (row) {
    NOTEE_HEADER_ROW -> noteeColumnNamesOf(listOf(before)) == noteeColumnNamesOf(listOf(after))
    NOTEE_CAPTION_ROW -> noteeTableNameOf(before) == noteeTableNameOf(after)
    else -> true
}

// Any value: only where the values of a cell are matters, not what they show
@Suppress("UNUSED_PARAMETER")
private fun anyValue(source: String) = NoteeShownValue("0", isChip = false)

// Where an offset of what a block of this kind shows starts in the note
fun noteeSourceOffsetOf(
    start: Int,
    block: String,
    kind: NoteePaneText?,
    shownOffset: Int,
    valueOf: ((String) -> NoteeShownValue)? = null,
): Int? {
    val lines = if (kind == null) NoteeTextLines(listOf(NoteeTextRange(0, block.length)), newLinePrefix = "") else kind.linesOf(block) ?: return null
    val text = lines.textOf(block)
    val textOffset = if (kind?.isPlain == true) {
        shownOffset.coerceIn(0, text.length)
    } else {
        val (_, map) = parseNoteeInlineWithMap(text, valueOf)
        val at = shownOffset.coerceIn(0, map.size)
        if (at < map.size) map.sourceStart(at) else text.length
    }
    return start + lines.blockOffsetOf(block, textOffset)
}

// Where a selection (or collapsed caret) of what a block of this kind shows maps in the note's source.
// Non-collapsed selections stay inside surrounding inline marks when strictly contained (so replacing
// "bold" inside "**bold**" preserves the marks), and expand across any mark whose opening or closing
// delimiter sits on one side of the selection boundary so partial-delimiter slices are avoided.
fun noteeSourceRangeOf(
    start: Int,
    block: String,
    kind: NoteePaneText?,
    shown: TextRange,
    valueOf: ((String) -> NoteeShownValue)? = null,
): TextRange? {
    val lines = if (kind == null) NoteeTextLines(listOf(NoteeTextRange(0, block.length)), newLinePrefix = "") else kind.linesOf(block) ?: return null
    val text = lines.textOf(block)
    if (kind?.isPlain == true) {
        val from = shown.min.coerceIn(0, text.length)
        val to = shown.max.coerceIn(from, text.length)
        return TextRange(
            start + lines.blockOffsetOf(block, from),
            start + lines.blockOffsetOf(block, to),
        )
    }
    val (_, map) = parseNoteeInlineWithMap(text, valueOf)
    val from = shown.min.coerceIn(0, map.size)
    val to = shown.max.coerceIn(from, map.size)
    if (from == to) {
        val textOffset = if (from < map.size) map.sourceStart(from) else text.length
        return TextRange(start + lines.blockOffsetOf(block, textOffset))
    }
    var srcFrom = map.sourceStart(from)
    var srcTo = map.sourceEnd(to - 1)
    var changed = true
    while (changed) {
        changed = false
        for (style in map.styles) {
            val openFrom = style[0]
            val openTo = style[1]
            val closeFrom = style[2]
            val closeTo = style[3]
            if (srcFrom <= openFrom && srcTo >= closeFrom && srcTo < closeTo) {
                srcTo = closeTo
                changed = true
            }
            if (srcTo >= closeTo && srcFrom > openFrom && srcFrom <= openTo) {
                srcFrom = openFrom
                changed = true
            }
        }
    }
    return TextRange(
        start + lines.blockOffsetOf(block, srcFrom),
        start + lines.blockOffsetOf(block, srcTo),
    )
}
