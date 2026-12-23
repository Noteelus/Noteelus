package com.melanoxy.noteelus.core.notee.format

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeMark
import com.melanoxy.noteelus.core.notee.findNoteeStyleMarks
import com.melanoxy.noteelus.core.notee.isNoteeLineEnd
import com.melanoxy.noteelus.core.notee.isNoteeSpace
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.readNoteeCallout

// The Clear formatting button. On the lines the selection touches, or on the cursor's line, it takes
// out the marks that change how the text looks and keeps what they hold: bold, italic, strike,
// underline, the colours, the highlight, the # of a title, the > of a quote and the [!type] of a
// callout. Lists and their boxes, links, code, fields, tables and the rest stay as typed.
//
// A mark goes only where the rendered pane shows its style, as the readers of the pane find it: the
// * of 2*3*4, a \*, a ** in code or one that is not closed stay. Nothing else changes, line breaks
// included, and the selection still covers the same text
fun TextAndSelection.clearFormatting(): TextAndSelection {
    val input = this
    val text = input.text
    val marks = MarksToClear(text, input.selection).find()
    if (marks.isEmpty()) return input

    val cleared = buildString {
        var at = 0
        marks.forEach { mark ->
            append(text, at, mark.start)
            at = mark.end
        }
        append(text, at, text.length)
    }
    // An offset inside a mark goes to where the mark was
    fun moved(offset: Int) = offset - marks.sumOf { mark -> (minOf(offset, mark.end) - mark.start).coerceAtLeast(0) }
    return TextAndSelection(cleared, TextRange(moved(input.selection.start), moved(input.selection.end)))
}

// The marks to take out of the lines a selection touches, in the order of the text. Each line is read
// as the pane reads it: the part it is in says which of its marks are styles, then the line's own
// reader finds them in what the pane shows of it
private class MarksToClear(private val text: String, selection: TextRange) {

    // From the start of the first line the selection touches until the end of the last one
    private val from: Int
    private val to: Int

    private val marks = mutableListOf<NoteeMark>()

    init {
        val min = outOfALineBreak(selection.min.coerceIn(0, text.length))
        var max = outOfALineBreak(selection.max.coerceIn(0, text.length))
        // A selection that ends at the start of a line ends with the line before it, its line break in:
        // the line it ends at the start of is not touched
        if (max > min && (text[max - 1] == '\n' || text[max - 1] == '\r')) max = outOfALineBreak(max - 1)
        var start = min
        while (start > 0 && text[start - 1] != '\n' && text[start - 1] != '\r') start--
        var end = max
        while (!isNoteeLineEnd(text, end)) end++
        from = start
        to = end
    }

    // An offset between the \r and the \n of a line break, as just before the \r: it touches the line
    // the break ends
    private fun outOfALineBreak(offset: Int) =
        if (offset in 1 until text.length && text[offset - 1] == '\r' && text[offset] == '\n') offset - 1 else offset

    fun find(): List<NoteeMark> {
        parseNoteeBlocks(text).forEach { block ->
            if (block.start > to || block.end < from) return@forEach
            when (block) {
                is NoteeBlock.Paragraph -> forEachLineOf(block) { start, end -> styles(start, end) }
                is NoteeBlock.Title -> title(block)
                is NoteeBlock.Quote -> quote(block)
                is NoteeBlock.ItemList -> list(block)
                // A field, a table, code, a divider and a line that reads as nothing are shown as they
                // are, with no style to take out
                else -> Unit
            }
        }
        return marks
    }

    // Calls onLine with the start and the end of each line of the part that the selection touches, its
    // line break left out
    private inline fun forEachLineOf(block: NoteeBlock, onLine: (start: Int, end: Int) -> Unit) {
        var start = block.start
        while (start <= to) {
            var end = start
            while (!isNoteeLineEnd(text, end)) end++
            if (end >= from) onLine(start, end)
            if (end >= block.end) return
            start = if (text.startsWith("\r\n", end)) end + 2 else end + 1
        }
    }

    // A mark at the start of a line, from start until end
    private fun lineMark(start: Int, end: Int) {
        if (end > start) marks += NoteeMark(start, end)
    }

    // The marks of the styles the pane shows in the text from start until end, on one line
    private fun styles(start: Int, end: Int) {
        findNoteeStyleMarks(text.substring(start, end)).forEach { mark ->
            marks += NoteeMark(start + mark.start, start + mark.end)
        }
    }

    // A title loses its # and the one space after them, as the Heading button writes them. Other
    // spaces are the user's own, like an indent the line had before it became a title, so they stay
    private fun title(block: NoteeBlock.Title) {
        val markEnd = block.start + block.level
        val oneSpace = if (markEnd < block.end && text[markEnd].isNoteeSpace()) 1 else 0
        lineMark(block.start, markEnd + oneSpace)
        val textStart = afterSpaces(markEnd, block.end)
        styles(textStart, textStart + block.text.length)
    }

    // Each line of a quote loses its > and the one space after it, as the pane shows it. The first line
    // of a callout loses its [!type] too, up to its title, or all of it when it has none
    private fun quote(block: NoteeBlock.Quote) {
        val callout = readNoteeCallout(block.text)
        forEachLineOf(block) { start, end ->
            if (callout != null && start == block.start) {
                val title = callout.title.orEmpty()
                val titleStart = if (callout.title == null) end else beforeSpaces(start, end) - title.length
                lineMark(start, titleStart)
                styles(titleStart, titleStart + title.length)
            } else {
                val textStart = if (start + 1 < end && text[start + 1] == ' ') start + 2 else start + 1
                lineMark(start, textStart)
                styles(textStart, end)
            }
        }
    }

    // An item keeps its mark and its box: only its text is read, and so is each line that goes on with
    // it, past the spaces it is indented with
    private fun list(block: NoteeBlock.ItemList) {
        val items = block.items.associateBy { it.start }
        forEachLineOf(block) { start, end ->
            val item = items[start]
            val textStart = if (item != null) end - item.text.substringBefore('\n').length else afterSpaces(start, end)
            styles(textStart, end)
        }
    }

    private fun afterSpaces(from: Int, to: Int): Int {
        var index = from
        while (index < to && text[index].isNoteeSpace()) index++
        return index
    }

    private fun beforeSpaces(from: Int, to: Int): Int {
        var index = to
        while (index > from && text[index - 1].isNoteeSpace()) index--
        return index
    }
}
