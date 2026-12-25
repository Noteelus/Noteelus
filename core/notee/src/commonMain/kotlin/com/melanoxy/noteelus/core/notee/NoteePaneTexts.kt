package com.melanoxy.noteelus.core.notee

import kotlin.concurrent.Volatile

// One range of a block's text, from start until end
data class NoteeTextRange(val start: Int, val end: Int)

// Where the text a block shows sits in its lines: one range per line, in the block's offsets, each
// to the end of its line but for the last, which may stop before it, as the label of a section. The
// text reads these ranges with the line ends between them, the marks before them left out: the
// quote "> a⏎> b" holds the text "a⏎b"
class NoteeTextLines(
    val ranges: List<NoteeTextRange>,
    // What a line typed in the text starts with, as "> " in a quote; null when no line end may be typed
    val newLinePrefix: String?,
    // What goes around text typed where there was none: the space after [!tip], the [ ] of a label
    val emptyBefore: String = "",
    val emptyAfter: String = "",
) {

    // The text the block holds, its line ends as the block writes them
    fun textOf(block: String): String = buildString {
        ranges.forEachIndexed { index, range ->
            append(block, range.start, range.end)
            if (index < ranges.lastIndex) append(block, range.end, ranges[index + 1].start - prefixLengthOf(block, index + 1))
        }
    }

    // How long the marks before the text of a line are, from the start of that line
    private fun prefixLengthOf(block: String, line: Int): Int {
        var start = ranges[line].start
        while (start > 0 && block[start - 1] != '\n' && block[start - 1] != '\r') start--
        return ranges[line].start - start
    }

    // Where an offset of the text is in the block. One at the end of a line is at the end of its
    // text, one at the start of the next line after its marks. Formatting on the pane's selection
    // (lot 6k) maps a shown offset to the text with NoteeShownMap, then to the block with this
    fun blockOffsetOf(block: String, offset: Int): Int {
        var at = 0
        ranges.forEachIndexed { index, range ->
            val length = range.end - range.start
            if (offset <= at + length) return range.start + (offset - at)
            at += length
            if (index < ranges.lastIndex) {
                val lineEnd = ranges[index + 1].start - prefixLengthOf(block, index + 1) - range.end
                if (offset < at + lineEnd) return range.end + (offset - at)
                at += lineEnd
            }
        }
        return ranges.last().end
    }

    // The change of the block that makes its text take edit, a change of the text. A line end typed
    // gets the marks of a new line after it. Null when a line end is typed where none may be
    fun blockEditOf(block: String, edit: NoteeSourceEdit): NoteeEdit? {
        val hasLineEnds = edit.text.any { it == '\n' || it == '\r' }
        if (hasLineEnds && newLinePrefix == null) return null
        val text = if (!hasLineEnds) edit.text else buildString {
            var index = 0
            while (index < edit.text.length) {
                val char = edit.text[index]
                append(char)
                val isLineEnd = char == '\n' || (char == '\r' && edit.text.getOrNull(index + 1) != '\n')
                if (isLineEnd) append(newLinePrefix)
                index++
            }
        }
        val start = blockOffsetOf(block, edit.start)
        val end = blockOffsetOf(block, edit.end)
        val wasEmpty = ranges.all { it.start == it.end }
        return NoteeEdit(start, end, if (wasEmpty && text.isNotEmpty()) emptyBefore + text + emptyAfter else text)
    }
}

// A text of a block that the pane writes into, and how its block must still read once written
sealed class NoteePaneText {

    // Where its text is in the block's lines, null when the block holds no such text
    abstract fun linesOf(block: String): NoteeTextLines?

    // Whether the block read at the same place once written is still of this kind, as it was
    abstract fun keepsKind(before: NoteeBlock?, after: NoteeBlock?): Boolean

    // Written as typed, never read for marks: the body of a code block
    open val isPlain: Boolean get() = false

    // # Courses: the text after the # and the spaces after them
    data object Title : NoteePaneText() {
        override fun linesOf(block: String): NoteeTextLines? {
            if (block.any { it == '\n' || it == '\r' }) return null
            var index = 0
            while (index < block.length && block[index] == '#') index++
            if (index !in 1..6 || index < block.length && !block[index].isNoteeSpace()) return null
            while (index < block.length && block[index].isNoteeSpace()) index++
            return NoteeTextLines(listOf(NoteeTextRange(index, block.length)), newLinePrefix = null)
        }

        override fun keepsKind(before: NoteeBlock?, after: NoteeBlock?) =
            before is NoteeBlock.Title && after is NoteeBlock.Title && before.level == after.level
    }

    // > a: each line after its > and the space after it. A typed line is a > line
    data object Quote : NoteePaneText() {
        override fun linesOf(block: String): NoteeTextLines? =
            quoteLinesOf(block, from = 0)?.let { NoteeTextLines(it, newLinePrefix = "> ") }

        override fun keepsKind(before: NoteeBlock?, after: NoteeBlock?) =
            before is NoteeBlock.Quote && after is NoteeBlock.Quote && readNoteeCallout(after.text) == null
    }

    // > [!tip] Sacs: what follows the marker on the first line. Typed where there is none, it goes
    // after a space
    data object CalloutTitle : NoteePaneText() {
        override fun linesOf(block: String): NoteeTextLines? {
            val lines = quoteLinesOf(block, from = 0) ?: return null
            val first = lines.first()
            if (!block.startsWith("[!", first.start)) return null
            val close = block.indexOf(']', first.start)
            if (close < 0 || close >= first.end) return null
            var start = close + 1
            if (start < first.end && (block[start] == '+' || block[start] == '-')) start++
            while (start < first.end && block[start].isNoteeSpace()) start++
            if (readNoteeCallout(quoteTextOf(block, lines)) == null) return null
            return NoteeTextLines(
                listOf(NoteeTextRange(start, first.end)),
                newLinePrefix = null,
                emptyBefore = if (block[start - 1] == ']') " " else "",
            )
        }

        override fun keepsKind(before: NoteeBlock?, after: NoteeBlock?) = isTheSameCallout(before, after)
    }

    // The lines of a callout under its marker, edited as a quote
    data object CalloutBody : NoteePaneText() {
        override fun linesOf(block: String): NoteeTextLines? {
            val lines = quoteLinesOf(block, from = 0) ?: return null
            if (lines.size < 2 || readNoteeCallout(quoteTextOf(block, lines)) == null) return null
            return NoteeTextLines(lines.drop(1), newLinePrefix = "> ")
        }

        override fun keepsKind(before: NoteeBlock?, after: NoteeBlock?) = isTheSameCallout(before, after)
    }

    // The item at index of a list, whose block is the whole list: what follows its mark and its box,
    // then the lines that go on with it, after their spaces. No line end is typed in it
    data class ListItem(val index: Int) : NoteePaneText() {
        override fun linesOf(block: String): NoteeTextLines? {
            val list = noteeListOf(block) ?: return null
            val item = list.items.getOrNull(index) ?: return null
            val firstLine = item.text.substringBefore('\n')
            val ranges = mutableListOf(NoteeTextRange(item.end - firstLine.length, item.end))
            val end = list.items.getOrNull(index + 1)?.let { lineEndBefore(block, it.start) } ?: block.length
            var lineEnd = item.end
            while (lineEnd < end) {
                val lineStart = lineEnd + if (block.startsWith("\r\n", lineEnd)) 2 else 1
                lineEnd = lineStart
                while (!isNoteeLineEnd(block, lineEnd)) lineEnd++
                var start = lineStart
                while (start < lineEnd && block[start].isNoteeSpace()) start++
                ranges += NoteeTextRange(start, lineEnd)
            }
            return NoteeTextLines(ranges, newLinePrefix = null)
        }

        override fun keepsKind(before: NoteeBlock?, after: NoteeBlock?): Boolean {
            if (before !is NoteeBlock.ItemList || after !is NoteeBlock.ItemList || before.items.size != after.items.size) return false
            val was = before.items.getOrNull(index) ?: return false
            val now = after.items[index]
            return was.level == now.level && was.number == now.number && (was.box == null) == (now.box == null) && was.isChecked == now.isChecked
        }
    }

    // :::details[Titre]: the label between the [ ]. Typed where there is none, it goes in a [ ] after
    // the name. Its block is the opener's line
    data object DetailsLabel : NoteePaneText() {
        override fun linesOf(block: String): NoteeTextLines? {
            if (block.any { it == '\n' || it == '\r' }) return null
            var index = 0
            while (index < block.length && block[index] == ':') index++
            if (index < 3 || index >= block.length || !block[index].isAsciiLetter()) return null
            while (index < block.length && (block[index].isAsciiLetter() || block[index] in '0'..'9' || block[index] == '-' || block[index] == '_')) index++
            while (block[index - 1] == '-' || block[index - 1] == '_') index--
            if (index >= block.length || block[index] != '[') {
                return NoteeTextLines(listOf(NoteeTextRange(index, index)), newLinePrefix = null, emptyBefore = "[", emptyAfter = "]")
            }
            val close = labelEndOf(block, index) ?: return null
            return NoteeTextLines(listOf(NoteeTextRange(index + 1, close)), newLinePrefix = null)
        }

        override fun keepsKind(before: NoteeBlock?, after: NoteeBlock?) =
            before is NoteeBlock.Container && after is NoteeBlock.Container && before.name == after.name &&
                before.colons == after.colons &&
                // Where each attribute is moves with the label typed before it
                before.attributes.map { it.copy(start = 0) } == after.attributes.map { it.copy(start = 0) }
    }

    // The lines between the fences of a code block, each as typed. A block with no line between
    // its fences has no text to type in
    data object Code : NoteePaneText() {
        override val isPlain get() = true

        override fun linesOf(block: String): NoteeTextLines? {
            val starts = lineStartsOf(block)
            if (starts.size == 2) {
                var openerEnd = 0
                while (!isNoteeLineEnd(block, openerEnd)) openerEnd++
                val lineEnd = block.substring(openerEnd, starts[1])
                if (lineEnd.isEmpty()) return null
                return NoteeTextLines(listOf(NoteeTextRange(openerEnd, openerEnd)), newLinePrefix = "", emptyBefore = lineEnd)
            }
            if (starts.size < 3) return null
            val ranges = (1 until starts.lastIndex).map { line ->
                var end = starts[line]
                while (!isNoteeLineEnd(block, end)) end++
                NoteeTextRange(starts[line], end)
            }
            return NoteeTextLines(ranges, newLinePrefix = "")
        }

        override fun keepsKind(before: NoteeBlock?, after: NoteeBlock?) =
            before is NoteeBlock.Code && after is NoteeBlock.Code && before.language == after.language && before.title == after.title
    }

    // A contiguous group of non-embed text lines inside a paragraph split by embed lines.
    // Its index matches the segment counter incremented by attachmentItemsOf in endText().
    data class ParagraphSegment(val index: Int) : NoteePaneText() {
        override fun linesOf(block: String): NoteeTextLines? {
            val ranges = noteeParagraphTextSegments(block).getOrNull(index) ?: return null
            return NoteeTextLines(ranges, newLinePrefix = "")
        }

        override fun keepsKind(before: NoteeBlock?, after: NoteeBlock?): Boolean =
            before is NoteeBlock.Paragraph && after is NoteeBlock.Paragraph
    }
}

// Groups contiguous non-embed lines inside a paragraph block into text segments separated by embed lines.
fun noteeParagraphTextSegments(block: String): List<List<NoteeTextRange>> {
    val segments = mutableListOf<List<NoteeTextRange>>()
    var current = mutableListOf<NoteeTextRange>()
    var start = 0
    while (true) {
        var end = start
        while (!isNoteeLineEnd(block, end)) end++
        val embeds = readNoteeEmbeds(block.substring(start, end))
        if (embeds == null) {
            current += NoteeTextRange(start, end)
        } else if (current.isNotEmpty()) {
            segments += current
            current = mutableListOf()
        }
        if (end == block.length) break
        start = if (block.startsWith("\r\n", end)) end + 2 else end + 1
    }
    if (current.isNotEmpty()) segments += current
    return segments
}

// What the pane writes into the block of note from start, text, when the text of that kind it
// shows has from until to replaced by typed: the block once written and its text then, or null when
// nothing may be written. As a paragraph (docs/design/pane-editable.md): typed text takes the style
// before it and gets a \ when its marks would change what is seen, and the note must read the same
// once written, but for the text typed: the blocks around as they were, and this one of its kind.
// blocksOf reads a note, the same notes again and again while keys are typed
fun noteePaneTextEditOf(
    note: String,
    start: Int,
    block: String,
    kind: NoteePaneText,
    from: Int,
    to: Int,
    typed: String,
    valueOf: ((String) -> NoteeShownValue)? = null,
    blocksOf: (String) -> List<NoteeBlock> = ::parseNoteeBlocks,
): Pair<String, String>? {
    val lines = kind.linesOf(block) ?: return null
    val text = lines.textOf(block)
    val lineEnd = noteeLineEndOf(note)
    var typedHere = typed.withNoteeLineEnds(lineEnd)
    // The parser skips every space after an item's mark, so its text cannot start with one: when a key
    // at the start of the text would leave a space there, the space goes with the key (typed text
    // loses its leading spaces, a deletion takes the spaces that follow it)
    var to = to
    if (kind is NoteePaneText.ListItem && from == 0) {
        val shownText = parseNoteeInline(text, valueOf).text
        if (typedHere.isEmpty()) {
            while (to < shownText.length && shownText[to].isNoteeSpace()) to++
        } else if (typedHere.any { !it.isNoteeSpace() }) {
            typedHere = typedHere.trimStart { it.isNoteeSpace() }
        }
    }
    val before = blocksOf(note)
    var written: Pair<String, String>? = null

    fun reads(changed: String): Boolean {
        val edit = lines.blockEditOf(block, noteeChangeOf(text, changed)) ?: return false
        val newBlock = block.replaceRange(edit.start, edit.end, edit.text)
        val newNote = note.substring(0, start) + newBlock + note.substring(start + block.length)
        val after = blocksOf(newNote)
        val isOfItsKind = kind.linesOf(newBlock)?.textOf(newBlock) == changed &&
            noteeKeepsTheBlocksAround(before, after, start, start + block.length, start + newBlock.length) &&
            kind.keepsKind(noteeBlockAt(before, start), noteeBlockAt(after, start))
        if (isOfItsKind) written = newBlock to changed
        return isOfItsKind
    }

    if (kind.isPlain) {
        if (from !in 0..to || to > text.length) return null
        return if (reads(text.replaceRange(from, to, typedHere))) written else null
    }
    noteeSourceEditOf(text, from, to, typedHere, valueOf, keepsKind = ::reads) ?: return null
    return written
}

// Whether a note, read as before, reads the same once the whole lines from start, which ended at
// oldEnd, end at newEnd: the blocks before them as they were, those after them as they were but
// moved, and the blocks that hold them, or that they hold, longer or shorter. What a block is
// inside them is checked on its own
fun noteeKeepsTheBlocksAround(before: List<NoteeBlock>, after: List<NoteeBlock>, start: Int, oldEnd: Int, newEnd: Int): Boolean {
    val shift = newEnd - oldEnd
    val expected = ArrayList<String>()
    noteeBlocksFlattened(before) { block ->
        expected += when {
            block.end <= start && block.start < start -> kindAt(block, block.start, block.end)
            block.start >= oldEnd && block.start > start -> kindAt(block, block.start + shift, block.end + shift)
            else -> kindAt(block, block.start, block.end + shift)
        }
    }
    val found = ArrayList<String>()
    noteeBlocksFlattened(after) { block -> found += kindAt(block, block.start, block.end) }
    return expected == found
}

private fun kindAt(block: NoteeBlock, start: Int, end: Int) = "${block::class.simpleName} $start $end"

// The block that starts at start, the outermost one, blank lines left out
fun noteeBlockAt(blocks: List<NoteeBlock>, start: Int): NoteeBlock? {
    var found: NoteeBlock? = null
    noteeBlocksFlattened(blocks) { block -> if (found == null && block.start == start) found = block }
    return found
}

// The blocks but the blank lines, those inside a container after it
private inline fun noteeBlocksFlattened(blocks: List<NoteeBlock>, each: (NoteeBlock) -> Unit) {
    val stack = ArrayDeque<NoteeBlock>()
    blocks.asReversed().forEach(stack::addLast)
    while (stack.isNotEmpty()) {
        val block = stack.removeLast()
        if (block is NoteeBlock.Blank) continue
        each(block)
        if (block is NoteeBlock.Container) block.blocks.asReversed().forEach(stack::addLast)
    }
}

// ---- WHAT A KEY OR A MENU WRITES ----

// An empty line for a new paragraph in place of the line from lineStart until lineEnd, with a blank
// line above it and one below it where a line holds something there (principle 8). Gives the change
// of the note and where the empty line starts once written
fun noteeParagraphInPlaceOf(note: String, lineStart: Int, lineEnd: Int): Pair<NoteeEdit, Int> {
    val lineEndText = noteeLineEndOf(note)
    val isUnderSomething = lineStart > noteeFirstLineStart(note) && !isBlankLineBefore(note, lineStart)
    val isOverSomething = lineEnd < note.length && !isBlankLineAfter(note, lineEnd)
    val above = if (isUnderSomething) lineEndText else ""
    val below = if (isOverSomething) lineEndText else ""
    return NoteeEdit(lineStart, lineEnd, above + below) to lineStart + above.length
}

// A new paragraph under the line that ends at lineEnd, a blank line between them, and one under it
// when a line follows that holds something. Gives the change and where the empty line starts
fun noteeParagraphAfter(note: String, lineEnd: Int): Pair<NoteeEdit, Int> {
    val lineEndText = noteeLineEndOf(note)
    val below = if (lineEnd < note.length && !isBlankLineAfter(note, lineEnd)) lineEndText else ""
    return NoteeEdit(lineEnd, lineEnd, lineEndText + lineEndText + below) to lineEnd + 2 * lineEndText.length
}

// An empty line added above the line that starts at lineStart, with a blank line above it where a
// line holds something right there (4.2), so that one empty line shows above it
fun noteeEmptyLineBefore(note: String, lineStart: Int): NoteeEdit {
    val lineEndText = noteeLineEndOf(note)
    val isUnderSomething = lineStart > noteeFirstLineStart(note) && !isBlankLineBefore(note, lineStart)
    return NoteeEdit(lineStart, lineStart, if (isUnderSomething) lineEndText + lineEndText else lineEndText)
}

// The shown empty line right above the line that starts at lineStart taken out, or null when no
// empty line shows above it (the first blank line under a block is the usual gap, 4.2)
fun noteeEmptyLineBeforeRemoved(note: String, lineStart: Int): NoteeEdit? {
    if (lineStart <= noteeFirstLineStart(note) || !isBlankLineBefore(note, lineStart)) return null
    val prevEnd = lineEndBefore(note, lineStart)
    var prevStart = prevEnd
    while (prevStart > 0 && note[prevStart - 1] != '\n' && note[prevStart - 1] != '\r') prevStart--
    if (prevStart > noteeFirstLineStart(note) && !isBlankLineBefore(note, prevStart)) return null
    return noteeEmptyLineRemoved(note, prevStart)
}

// Whether the line before the one that starts at lineStart is blank
private fun isBlankLineBefore(note: String, lineStart: Int): Boolean {
    val end = lineEndBefore(note, lineStart)
    var start = end
    while (start > 0 && note[start - 1] != '\n' && note[start - 1] != '\r') start--
    return (start until end).all { note[it].isNoteeSpace() }
}

// Whether the line after the one that ends at lineEnd is blank
private fun isBlankLineAfter(note: String, lineEnd: Int): Boolean {
    var at = lineEnd + if (note.startsWith("\r\n", lineEnd)) 2 else 1
    while (at < note.length && !isNoteeLineEnd(note, at)) {
        if (!note[at].isNoteeSpace()) return false
        at++
    }
    return true
}

// A new item under the item at index of the list block: the same indent and mark, the next number,
// and an empty box when it has a box. Gives the change of the block and where the new item starts
fun noteeItemAddedAfter(block: String, index: Int, lineEnd: String): Pair<NoteeEdit, Int>? {
    val list = noteeListOf(block) ?: return null
    val item = list.items.getOrNull(index) ?: return null
    val end = list.items.getOrNull(index + 1)?.let { lineEndBefore(block, it.start) } ?: block.length
    var indent = item.start
    while (block[indent].isNoteeSpace()) indent++
    val number = item.number?.let { number ->
        val next = number.dropLast(1).toInt() + 1
        if (next > 999) return null
        "$next${number.last()}"
    }
    val line = block.substring(item.start, indent) + (number ?: block[indent].toString()) + " " + (if (item.box != null) "[ ] " else "")
    val edit = NoteeEdit(end, end, lineEnd + line)
    return edit.takeIf { isAListOf(block.withEdit(edit), list.items.size + 1) }?.let { it to end + lineEnd.length }
}

// A new empty item above the item at index of the list block, as Enter at the start of its text
// writes: the same indent and mark, its number while the item takes the next one, and an empty box
// when it has a box
fun noteeItemAddedBefore(block: String, index: Int, lineEnd: String): NoteeEdit? {
    val list = noteeListOf(block) ?: return null
    val item = list.items.getOrNull(index) ?: return null
    var indent = item.start
    while (block[indent].isNoteeSpace()) indent++
    val prefix = block.substring(item.start, indent)
    val edit = if (item.number != null) {
        val next = item.number.dropLast(1).toInt() + 1
        if (next > 999) return null
        val box = if (item.box != null) "[ ] " else ""
        NoteeEdit(
            item.start,
            indent + item.number.length,
            "$prefix${item.number} $box$lineEnd$prefix$next${item.number.last()}",
        )
    } else {
        val line = "$prefix${block[indent]} " + (if (item.box != null) "[ ] " else "")
        NoteeEdit(item.start, item.start, line + lineEnd)
    }
    return edit.takeIf { isAListOf(block.withEdit(edit), list.items.size + 1) }
}

// The item at index of the list block taken out, its lines and the line end before them. Not the
// first item, which has no line end before it in the block
fun noteeItemRemoved(block: String, index: Int): NoteeEdit? {
    val list = noteeListOf(block) ?: return null
    if (index < 1 || index > list.items.lastIndex) return null
    val item = list.items[index]
    val end = list.items.getOrNull(index + 1)?.let { lineEndBefore(block, it.start) } ?: block.length
    val edit = NoteeEdit(lineEndBefore(block, item.start), end, "")
    return edit.takeIf { isAListOf(block.withEdit(edit), list.items.size - 1) }
}

// The item at index joined to the end of the one above it, as Backspace at its start does in a text
// editor: its mark and the line end before it go, and its text goes on where the other's ends. Null
// for the first item, and when the list would not then read as one item less whose joined item shows
// the two texts one after the other (two marks that meet, `*a*` and `*b*`, cannot be merged)
fun noteeItemJoinedToTheOneAbove(block: String, index: Int): NoteeEdit? {
    val list = noteeListOf(block) ?: return null
    if (index < 1 || index > list.items.lastIndex) return null
    val aboveKind = NoteePaneText.ListItem(index - 1)
    val above = aboveKind.linesOf(block) ?: return null
    val lines = NoteePaneText.ListItem(index).linesOf(block) ?: return null
    val aboveInline = parseNoteeInline(above.textOf(block))
    val underInline = parseNoteeInline(lines.textOf(block))
    val shows = aboveInline.text + underInline.text

    val edit = NoteeEdit(above.ranges.last().end, lines.ranges.first().start, "")
    val joined = block.withEdit(edit)
    val directText = aboveKind.linesOf(joined)?.textOf(joined)
    if (directText != null && isAListOf(joined, list.items.size - 1) && parseNoteeInline(directText).text == shows) return edit

    // Where a mark cannot open or close beside a letter, separate the two texts with one space and
    // delete it as a key in the pane does so that the neighbouring word joins the style
    val spaced = block.withEdit(NoteeEdit(edit.start, edit.end, " "))
    if (!isAListOf(spaced, list.items.size - 1)) return null
    val spacedText = aboveKind.linesOf(spaced)?.textOf(spaced) ?: return null
    if (!keepsSeparatedTextAndStyles(aboveInline, underInline, parseNoteeInline(spacedText))) return null
    val (rewritten, text) = noteePaneTextEditOf(spaced, 0, spaced, aboveKind, aboveInline.text.length, aboveInline.text.length + 1, "") ?: return null
    if (!isAListOf(rewritten, list.items.size - 1) || parseNoteeInline(text).text != shows) return null
    val change = noteeChangeOf(block, rewritten)
    return NoteeEdit(change.start, change.end, change.text)
}

// The paragraph that starts at start in the note joined to the end of the paragraph above it: the
// empty lines between them go. With where the paragraph above starts, which the joined one starts at.
// Null when what is above is no paragraph, and when the two would not read as one paragraph that
// shows the two texts one after the other
fun noteeParagraphJoinedToTheOneAbove(note: String, start: Int): Pair<NoteeEdit, Int>? {
    if (start !in 1..note.length) return null
    var aboveEnd = start
    while (aboveEnd > 0 && note[aboveEnd - 1].let { it == '\n' || it == '\r' || it == ' ' || it == '\t' }) aboveEnd--
    if (aboveEnd == 0 || !note.substring(aboveEnd, start).contains('\n')) return null
    // The paragraph above begins after the nearest empty line over it, or with the note
    var aboveStart = note.lastIndexOf('\n', aboveEnd - 1) + 1
    while (aboveStart > 0) {
        val lineStart = note.lastIndexOf('\n', aboveStart - 2) + 1
        if (note.substring(lineStart, aboveStart).isBlank()) break
        aboveStart = lineStart
    }
    var end = note.length
    Regex("\\r?\\n[ \\t]*\\r?\\n").find(note, start)?.let { end = it.range.first }
    val above = note.substring(aboveStart, aboveEnd)
    val under = note.substring(start, end).trimEnd('\n', '\r')
    fun isOneParagraph(text: String) = parseNoteeBlocks(text).let { blocks -> blocks.size == 1 && blocks[0] is NoteeBlock.Paragraph }
    if (!isOneParagraph(above) || !isOneParagraph(under)) return null
    val aboveInline = parseNoteeInline(above)
    val underInline = parseNoteeInline(under)
    val shows = aboveInline.text + underInline.text
    if (isOneParagraph(above + under) && parseNoteeInline(above + under).text == shows) {
        return NoteeEdit(aboveEnd, start, "") to aboveStart
    }

    // Where a mark cannot open or close beside a letter, separate the two texts with one space and
    // delete it as a key in the pane does so that the neighbouring word joins the style
    val spaced = "$above $under"
    if (!isOneParagraph(spaced) || !keepsSeparatedTextAndStyles(aboveInline, underInline, parseNoteeInline(spaced))) return null
    val sourceEdit = noteeSourceEditOf(spaced, aboveInline.text.length, aboveInline.text.length + 1, "", keepsKind = ::readsAsNoteeParagraphs) ?: return null
    val joined = spaced.replaceRange(sourceEdit.start, sourceEdit.end, sourceEdit.text)
    if (!isOneParagraph(joined) || parseNoteeInline(joined).text != shows) return null
    val underEnd = start + under.length
    val change = noteeChangeOf(note.substring(aboveStart, underEnd), joined)
    val edit = NoteeEdit(aboveStart + change.start, aboveStart + change.end, change.text)
    if (!keepsJoinedParagraphNote(note, note.withEdit(edit), aboveStart, start, underEnd, aboveStart + joined.length)) return null
    return edit to aboveStart
}

// Whether placing a space between above and under keeps both shown texts and every style intact
private fun keepsSeparatedTextAndStyles(above: NoteeInline, under: NoteeInline, spaced: NoteeInline): Boolean =
    spaced.text == "${above.text} ${under.text}" &&
        noteeShownStylesOf(spaced) == noteeShownStylesOf(above) + listOf(emptySet()) + noteeShownStylesOf(under)

// Whether joining the two paragraphs leaves the note with one block less and every other block unchanged
private fun keepsJoinedParagraphNote(
    note: String,
    newNote: String,
    aboveStart: Int,
    underStart: Int,
    underEnd: Int,
    newEnd: Int,
): Boolean {
    val before = parseNoteeBlocks(note)
    val after = parseNoteeBlocks(newNote)
    val shift = newEnd - underEnd
    val expected = ArrayList<String>()
    var sawAbove = false
    var sawUnder = false
    noteeBlocksFlattened(before) { block ->
        when {
            block.start == underStart && block is NoteeBlock.Paragraph -> sawUnder = true
            block.start == aboveStart && block is NoteeBlock.Paragraph -> {
                sawAbove = true
                expected += kindAt(block, aboveStart, newEnd)
            }
            block.end <= aboveStart && block.start < aboveStart -> expected += kindAt(block, block.start, block.end)
            block.start >= underEnd && block.start > aboveStart -> expected += kindAt(block, block.start + shift, block.end + shift)
            else -> expected += kindAt(block, block.start, block.end + shift)
        }
    }
    val found = ArrayList<String>()
    noteeBlocksFlattened(after) { block -> found += kindAt(block, block.start, block.end) }
    return sawAbove && sawUnder && expected == found
}

// The item at index two spaces deeper, or up to two spaces less deep. Null when that would not keep
// as many items, as the first one, which no item is above
fun noteeItemIndented(block: String, index: Int, isDeeper: Boolean): NoteeEdit? {
    val list = noteeListOf(block) ?: return null
    val item = list.items.getOrNull(index) ?: return null
    var spaces = 0
    while (spaces < 2 && block.getOrNull(item.start + spaces) == ' ') spaces++
    val edit = if (isDeeper) NoteeEdit(item.start, item.start, "  ") else NoteeEdit(item.start, item.start + spaces, "")
    if (edit.start == edit.end && edit.text.isEmpty()) return null
    val changed = block.withEdit(edit)
    return edit.takeIf { isAListOf(changed, list.items.size) && noteeListOf(changed)!!.items[index].level != item.level }
}

// Whether the item at index of the list block holds no text
fun isNoteeItemEmpty(block: String, index: Int): Boolean =
    NoteePaneText.ListItem(index).linesOf(block)?.let { it.ranges.size == 1 && it.textOf(block).isEmpty() } == true

// The # run of a title written for another level, 1 to 6
fun noteeTitleLevelEdit(line: String, level: Int): NoteeEdit? {
    if (level !in 1..6 || NoteePaneText.Title.linesOf(line) == null) return null
    val run = line.takeWhile { it == '#' }.length
    return if (run == level) null else NoteeEdit(0, run, "#".repeat(level))
}

// The word of a callout's marker written for another type, in the case it was typed in: [!tip] to
// [!warning], [!TIP] to [!WARNING]
fun noteeCalloutTypeEdit(quote: String, type: NoteeCalloutType): NoteeEdit? {
    if (NoteePaneText.CalloutTitle.linesOf(quote) == null) return null
    val open = quote.indexOf("[!") + 2
    val close = quote.indexOf(']', open)
    val word = quote.substring(open, close)
    val written = if (word.isNotEmpty() && word.all { !it.isLetter() || it.isUpperCase() }) type.name.uppercase() else type.name.lowercase()
    return if (word == written || NoteeCalloutType.entries.firstOrNull { it.name.equals(word, ignoreCase = true) } == type) null
    else NoteeEdit(open, close, written)
}

// The line from lineStart until lineEnd of the note taken out with its line end, so that one blank
// line stays between the blocks around it: where blank lines were on both sides, the one below goes
// too, and where none was, the line stays, empty
fun noteeLineRemoved(note: String, lineStart: Int, lineEnd: Int): NoteeEdit {
    val first = noteeFirstLineStart(note)
    val isFirst = lineStart <= first
    val isLast = lineEnd >= note.length
    val isBlankAbove = isFirst || isBlankLineBefore(note, lineStart)
    val isBlankBelow = isLast || isBlankLineAfter(note, lineEnd)
    fun nextLineStart(end: Int) = end + if (note.startsWith("\r\n", end)) 2 else 1
    return when {
        isFirst && isLast -> NoteeEdit(lineStart, lineEnd, "")
        !isBlankAbove && !isBlankBelow -> NoteeEdit(lineStart, lineEnd, "")
        // The last line goes with the line end before it, and the blank line above it too
        isLast -> {
            val start = lineEndBefore(note, lineStart)
            var blankStart = start
            while (blankStart > 0 && note[blankStart - 1] != '\n' && note[blankStart - 1] != '\r') blankStart--
            NoteeEdit(if (isBlankAbove && blankStart > first) lineEndBefore(note, blankStart) else start, lineEnd, "")
        }
        isBlankAbove && isBlankBelow -> {
            var end = nextLineStart(lineEnd)
            while (!isNoteeLineEnd(note, end)) end++
            NoteeEdit(lineStart, if (end < note.length) nextLineStart(end) else nextLineStart(lineEnd), "")
        }
        else -> NoteeEdit(lineStart, nextLineStart(lineEnd), "")
    }
}

// ---- LISTS AND LINES ----

// The list a block is, read alone: one list over the whole block, or null
fun noteeListOf(block: String): NoteeBlock.ItemList? {
    // Each item of a list reads the same list: it is read once for all of them
    lastList?.let { (text, list) -> if (text === block || text == block) return list }
    val list = (parseNoteeBlocks(block).singleOrNull() as? NoteeBlock.ItemList)?.takeIf { it.start == 0 && it.end == block.length }
    lastList = block to list
    return list
}

@Volatile
private var lastList: Pair<String, NoteeBlock.ItemList?>? = null

private fun isAListOf(block: String, items: Int) = noteeListOf(block)?.items?.size == items

// Where the line end before the line that starts at lineStart starts
private fun lineEndBefore(text: String, lineStart: Int) =
    lineStart - if (lineStart >= 2 && text.startsWith("\r\n", lineStart - 2)) 2 else 1

private fun lineStartsOf(text: String): List<Int> {
    val starts = mutableListOf(0)
    var at = 0
    while (true) {
        while (!isNoteeLineEnd(text, at)) at++
        if (at >= text.length) return starts
        at += if (text.startsWith("\r\n", at)) 2 else 1
        starts += at
    }
}

// Each line of a quote after its > and the one space after it, from the line from on, null when a
// line starts with no >
private fun quoteLinesOf(block: String, from: Int): List<NoteeTextRange>? = lineStartsOf(block).drop(from).map { start ->
    if (block.getOrNull(start) != '>') return null
    val textStart = start + if (block.getOrNull(start + 1) == ' ') 2 else 1
    var end = minOf(textStart, block.length)
    while (!isNoteeLineEnd(block, end)) end++
    NoteeTextRange(minOf(textStart, end), end)
}

// The text of a quote as the parser gives it: its lines without their marks, apart by \n
private fun quoteTextOf(block: String, lines: List<NoteeTextRange>) = lines.joinToString("\n") { block.substring(it.start, it.end) }

private fun isTheSameCallout(before: NoteeBlock?, after: NoteeBlock?): Boolean {
    if (before !is NoteeBlock.Quote || after !is NoteeBlock.Quote) return false
    val type = readNoteeCallout(before.text)?.type ?: return false
    return readNoteeCallout(after.text)?.type == type
}

// Where the ] that closes the [ at open is, the [ ] inside counted and a \ escaping the next mark, as
// the label of a directive reads
private fun labelEndOf(text: String, open: Int): Int? {
    var depth = 0
    var index = open
    while (index < text.length) {
        when (text[index]) {
            '\\' -> if (index + 1 < text.length && text[index + 1] in ASCII_PUNCTUATION) index++
            '[' -> depth++
            ']' -> if (--depth == 0) return index
        }
        index++
    }
    return null
}

private fun String.withEdit(edit: NoteeEdit) = replaceRange(edit.start, edit.end, edit.text)

// The typed line ends as the note writes its own
fun String.withNoteeLineEnds(lineEnd: String): String =
    if (none { it == '\n' || it == '\r' }) this else replace("\r\n", "\n").replace('\r', '\n').replace("\n", lineEnd)

// The smallest change from old to new: what lies between what they start and end with
fun noteeChangeOf(old: String, new: String): NoteeSourceEdit {
    var start = 0
    while (start < old.length && start < new.length && old[start] == new[start]) start++
    var end = 0
    while (end < old.length - start && end < new.length - start && old[old.length - 1 - end] == new[new.length - 1 - end]) end++
    return NoteeSourceEdit(start, old.length - end, new.substring(start, new.length - end))
}
