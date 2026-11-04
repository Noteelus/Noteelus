package com.melanoxy.noteelus.notee

// Reads a note line by line into the parts the rendered pane shows. A part starts at the start of
// a line, so a #, a | or a --- inside a sentence stays in its sentence
fun parseNoteeBlocks(text: String): List<NoteeBlock> = NoteeBlockParser(text).parse()

// Whether a line of the note starts at offset. The first line starts after the BOM some editors
// save at the start of a text
fun isNoteeLineStart(text: String, offset: Int): Boolean =
    offset == firstLineStart(text) || (offset > 0 && endsALine(text, offset - 1))

private fun firstLineStart(text: String) = if (text.startsWith(BOM)) 1 else 0

private const val BOM = '\uFEFF'

// Whether the character at index ends a line: \n, \r\n and \r all end one, as in markdown
private fun endsALine(text: String, index: Int) =
    text[index] == '\n' || (text[index] == '\r' && text.getOrNull(index + 1) != '\n')

// Whether a line of the note ends at offset, just before its line break or at the end of the note
fun isNoteeLineEnd(text: String, offset: Int): Boolean =
    offset == text.length || text[offset] == '\n' || text[offset] == '\r'

// A space, the same one everywhere in a note: a space, a tab, or a no-break space as ⌥ types them
// on a Mac. Any other space of Unicode is a character of the text
fun Char.isNoteeSpace() = this == ' ' || this == '\t' || this == '\u00A0' || this == '\u202F'

// What a box holds between its [ ]: a space when it is not ticked, x or X when it is
fun Char.isNoteeBoxMark() = isNoteeSpace() || this == 'x' || this == 'X'

internal fun String.trimNoteeSpaces() = trim { it.isNoteeSpace() }

// Whether the language of a fence names a component of a newer version of Notee: a word under one of
// the roots Notee keeps for its own fences, as data-csv, that names none of the components of Notee
// 1. The ones of Notee 1 that are not drawn yet, as graph-pie, are code blocks until they are
fun isUnknownNoteeComponent(language: String): Boolean =
    language.substringBefore('-') in NOTEE_FENCE_ROOTS && language !in NOTEE_FENCES

// So that a code block never becomes a component of Notee later
private val NOTEE_FENCE_ROOTS = setOf("graph", "api", "data", "form")

private val NOTEE_FENCES = setOf("graph", "graph-line", "graph-bar", "graph-pie", "api")

// Where the tag that starts at start ends: just after the } that closes it. The braces are counted
// and the "strings" skipped, so that a } in a string does not end the tag, and a tag can run over
// several lines. null when no tag starts there, or when its braces are never closed
fun noteeTagEnd(text: String, start: Int): Int? {
    var index = tagBraceIndex(text, start)
    if (index < 0) return null

    var depth = 0
    var isInString = false
    while (index < text.length) {
        when (text[index]) {
            '"' -> isInString = !isInString
            '{' -> if (!isInString) depth++
            '}' -> if (!isInString && --depth == 0) return index + 1
        }
        index++
    }
    return null
}

// Where the { of the tag that starts at start is, as in @var-edit-str{, or -1 when no tag starts there
private fun tagBraceIndex(text: String, start: Int): Int {
    if (text.getOrNull(start) != '@') return -1
    var index = start + 1
    while (index < text.length && text[index].isTagNameChar()) index++
    return if (index > start + 1 && text.getOrNull(index) == '{') index else -1
}

// Letters, digits, _ and -, as the old pattern @[\w-]+ read them
private fun Char.isTagNameChar() =
    this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9' || this == '_' || this == '-'

// How many levels a list has at most: the reading of what is nested goes no deeper
private const val MAX_LIST_LEVELS = 8

// What a \ escapes, as in markdown: a \| is a | in its cell
private const val ASCII_PUNCTUATION = "!\"#$%&'()*+,-./:;<=>?@[\\]^_`{|}~"

private class NoteeBlockParser(private val text: String) {

    // Where each line starts, just after the line break before it, or after the BOM for the first
    // one. The text is never rewritten: the offsets count every line break and the BOM
    private val lineStarts: List<Int> = buildList {
        add(firstLineStart(text))
        text.indices.forEach { index -> if (endsALine(text, index)) add(index + 1) }
    }

    private val lineCount = lineStarts.size

    private val blocks = mutableListOf<NoteeBlock>()

    fun parse(): List<NoteeBlock> {
        var line = 0
        while (line < lineCount) {
            line = readBlockAt(line)
        }
        return blocks
    }

    private fun lineStart(line: Int) = lineStarts[line]

    // Just after the last character of the line, its line break left out
    private fun lineEnd(line: Int): Int {
        if (line + 1 >= lineCount) return text.length
        val next = lineStarts[line + 1]
        return if (text[next - 1] == '\n' && text.getOrNull(next - 2) == '\r') next - 2 else next - 1
    }

    private fun indexAfterSpaces(from: Int, to: Int): Int {
        var index = from
        while (index < to && text[index].isNoteeSpace()) index++
        return index
    }

    private fun indexBeforeSpaces(from: Int, to: Int): Int {
        var index = to
        while (index > from && text[index - 1].isNoteeSpace()) index--
        return index
    }

    // ---- ONE PART ----

    // Reads the part that starts on this line, and gives the line after it. A line that could start
    // two kinds of part starts the first of them in this order
    private fun readBlockAt(line: Int): Int {
        if (isBlank(line)) return readBlank(line)
        if (fenceLength(line) > 0) return readCode(line)
        tagLineAt(line)?.let { (tag, nextLine) ->
            blocks += tag
            return nextLine
        }
        titleLevel(line).takeIf { it > 0 }?.let { level -> return readTitle(line, level) }
        if (isDivider(line)) {
            blocks += NoteeBlock.Divider(lineStart(line), lineEnd(line))
            return line + 1
        }
        if (isTableStart(line)) return readTable(line)
        if (isQuoteLine(line)) return readQuote(line)
        if (listItemAt(line, isUnderAnItem = false) != null) return readList(line)
        return readParagraph(line)
    }

    // Whether this line starts a part of its own, which ends the paragraph above it. A | line ends it
    // only when it starts a table
    private fun startsABlock(line: Int) = startsABlockButATable(line) || isTableStart(line)

    // Whether this line starts a part of its own other than a table, which ends the table above it
    private fun startsABlockButATable(line: Int) =
        fenceLength(line) > 0 || tagLineAt(line) != null || titleLevel(line) > 0 || isDivider(line) ||
            isQuoteLine(line) || listItemAt(line, isUnderAnItem = false) != null

    private fun isBlank(line: Int) = indexAfterSpaces(lineStart(line), lineEnd(line)) == lineEnd(line)

    private fun readBlank(line: Int): Int {
        var last = line
        while (last + 1 < lineCount && isBlank(last + 1)) last++
        blocks += NoteeBlock.Blank(lineStart(line), lineEnd(last))
        return last + 1
    }

    private fun readParagraph(line: Int): Int {
        var last = line
        while (last + 1 < lineCount && !isBlank(last + 1) && !startsABlock(last + 1)) last++
        blocks += NoteeBlock.Paragraph(lineStart(line), lineEnd(last))
        return last + 1
    }

    // ---- TITLES AND DIVIDERS ----

    // How many # start this line as a title, 0 when it is not one: 1 to 6 of them, as in markdown,
    // then a space or the end of the line. # alone is a title being typed
    private fun titleLevel(line: Int): Int {
        val start = lineStart(line)
        val end = lineEnd(line)
        var index = start
        while (index < end && text[index] == '#') index++
        val isFollowedByASpace = index == end || text[index].isNoteeSpace()
        return if (index - start in 1..6 && isFollowedByASpace) index - start else 0
    }

    private fun readTitle(line: Int, level: Int): Int {
        val title = text.substring(lineStart(line) + level, lineEnd(line)).trimNoteeSpaces()
        blocks += NoteeBlock.Title(lineStart(line), lineEnd(line), level, title)
        return line + 1
    }

    // Three -, * or _ or more alone on their line, all the same, with or without spaces between them,
    // as in markdown: ---, ***, - - -. An em dash or an en dash weighs two -, so that the —- a phone
    // makes of --- is one too. The first mark starts the line
    private fun isDivider(line: Int): Boolean {
        val start = lineStart(line)
        val end = lineEnd(line)
        if (start == end) return false
        val mark = dividerMarkOf(text[start]) ?: return false
        var weight = 0
        for (index in start until end) {
            val char = text[index]
            if (char.isNoteeSpace()) continue
            if (dividerMarkOf(char) != mark) return false
            weight += if (char == '—' || char == '–') 2 else 1
        }
        return weight >= 3
    }

    // The mark a divider is made of: an em dash and an en dash are dashes
    private fun dividerMarkOf(char: Char) = when (char) {
        '-', '—', '–' -> '-'
        '*', '_' -> char
        else -> null
    }

    // ---- QUOTES AND TABLES ----

    // > is the only mark of a quote, as in markdown
    private fun isQuoteLine(line: Int) = lineStart(line) < lineEnd(line) && text[lineStart(line)] == '>'

    private fun readQuote(line: Int): Int {
        var last = line
        while (last + 1 < lineCount && isQuoteLine(last + 1) && !isTableStart(last + 1)) last++
        // Each line without its > and the space after it
        val quote = (line..last).joinToString("\n") { text.substring(lineStart(it) + 1, lineEnd(it)).removePrefix(" ") }
        blocks += NoteeBlock.Quote(lineStart(line), lineEnd(last), quote)
        return last + 1
    }

    // A line with a | in it, with a |---|:-:| line of as many cells under it, as in GFM. Neither needs
    // a | at its start or at its end: a | b, then --- | ---. The first one starts its line, as every
    // part but an item, so that a line indented under an item goes on with its text
    private fun isTableStart(line: Int): Boolean {
        if (line + 1 >= lineCount || text.getOrNull(lineStart(line))?.isNoteeSpace() == true) return false
        val cells = cellsOf(line)
        if (cells.isEmpty()) return false
        val delimiters = cellsOf(line + 1)
        return delimiters.size == cells.size && delimiters.all { (start, end) -> isDelimiterCell(start, end) }
    }

    // The first line, the |---| line, and the lines that follow them with a | in them, a row each,
    // with or without a | at its start. A line that starts another part ends the table
    private fun readTable(line: Int): Int {
        var last = line + 1
        while (last + 1 < lineCount && cellPipesOf(last + 1).isNotEmpty() && !startsABlockButATable(last + 1)) last++
        blocks += NoteeBlock.Table(lineStart(line), lineEnd(last))
        return last + 1
    }

    // The cells of this line in a table, each from its start until its end, its spaces in. None when
    // no | cuts the line. A | at its start or at its end only opens or closes the row: | a | b |
    private fun cellsOf(line: Int): List<Pair<Int, Int>> {
        val cuts = cellPipesOf(line).toMutableList()
        if (cuts.isEmpty()) return emptyList()
        var start = indexAfterSpaces(lineStart(line), lineEnd(line))
        var end = indexBeforeSpaces(start, lineEnd(line))
        if (cuts.first() == start) {
            cuts.removeAt(0)
            start++
        }
        if (cuts.lastOrNull() == end - 1) {
            cuts.removeAt(cuts.lastIndex)
            end--
        }
        val cells = mutableListOf<Pair<Int, Int>>()
        var cellStart = start
        cuts.forEach { cut ->
            cells += cellStart to cut
            cellStart = cut + 1
        }
        cells += cellStart to end
        return cells
    }

    // Where the | that cut this line into cells are: the ones that no \ escapes and that are out of
    // `code`. A run of ` holds code up to the next run of as many ` on the line, as in markdown. A
    // plain loop, so that a row of any width takes no room on the stack
    private fun cellPipesOf(line: Int): List<Int> {
        val start = lineStart(line)
        val end = lineEnd(line)
        // Most lines hold no |: looked for on this line only, not on the rest of the note
        var index = start
        while (index < end && text[index] != '|') index++
        if (index == end) return emptyList()

        val pipes = mutableListOf<Int>()
        val runs = mutableListOf<Int>() // where each run of ` starts
        index = start
        while (index < end) {
            when (text[index]) {
                '\\' -> if (index + 1 < end && text[index + 1] in ASCII_PUNCTUATION) index++
                '|' -> pipes += index
                '`' -> {
                    runs += index
                    while (index + 1 < end && text[index + 1] == '`') index++
                }
            }
            index++
        }
        if (runs.isEmpty()) return pipes

        // The run that closes the code each run opens: the next one of its length, found from the
        // end of the line so that each run is looked at once. -1 when there is none
        val closing = IntArray(runs.size)
        val nextOfLength = mutableMapOf<Int, Int>()
        for (run in runs.indices.reversed()) {
            val length = runLength(runs[run], end)
            closing[run] = nextOfLength[length] ?: -1
            nextOfLength[length] = run
        }

        // The pipes before the next code, then past it
        val pipesOutOfCode = mutableListOf<Int>()
        var pipe = 0
        var run = 0
        while (pipe < pipes.size) {
            while (run < runs.size && closing[run] < 0) run++
            when {
                run == runs.size || pipes[pipe] < runs[run] -> pipesOutOfCode += pipes[pipe++]
                pipes[pipe] < runs[closing[run]] -> pipe++
                else -> run = closing[run] + 1
            }
        }
        return pipesOutOfCode
    }

    // How many ` follow each other from index
    private fun runLength(index: Int, end: Int): Int {
        var after = index
        while (after < end && text[after] == '`') after++
        return after - index
    }

    // Whether this cell of the line under the first one of a table is a delimiter: dashes, with a :
    // before or after them or not, and spaces around. An em dash or an en dash is a dash, as a
    // phone types it
    private fun isDelimiterCell(start: Int, end: Int): Boolean {
        var index = indexAfterSpaces(start, end)
        val last = indexBeforeSpaces(index, end)
        if (index < last && text[index] == ':') index++
        val dashes = index
        while (index < last && text[index] in "-—–") index++
        if (index == dashes) return false
        if (index < last && text[index] == ':') index++
        return index == last
    }

    // ---- TAGS ----

    // A tag alone on the lines it takes, or the line that starts a tag never closed, with the line
    // after it. null for anything else, a tag with text after it included
    private fun tagLineAt(line: Int): Pair<NoteeBlock, Int>? {
        val start = indexAfterSpaces(lineStart(line), lineEnd(line))
        if (tagBraceIndex(text, start) < 0) return null
        val end = noteeTagEnd(text, start)
            ?: return NoteeBlock.UnclosedTag(start, lineEnd(line)) to line + 1

        var lastLine = line
        while (lastLine + 1 < lineCount && lineStart(lastLine + 1) < end) lastLine++
        val isAloneOnItsLines = indexAfterSpaces(end, lineEnd(lastLine)) == lineEnd(lastLine)
        return if (isAloneOnItsLines) NoteeBlock.Tag(start, end) to lastLine + 1 else null
    }

    // ---- LISTS ----

    // The item this line is, or null when it is none: "- ", "* ", "1. " or "1) " at the start of the
    // line, or after spaces under another item. A number has 1 to 3 digits, so that a year starts no
    // list, and a + is no mark. A [ ], [x] or [X] after the mark makes it a task. Its level is the one
    // readList gives it
    private fun listItemAt(line: Int, isUnderAnItem: Boolean): NoteeListItem? {
        val start = lineStart(line)
        val end = lineEnd(line)
        val markStart = indexAfterSpaces(start, end)
        if (markStart > start && !isUnderAnItem) return null

        var markEnd = markStart
        while (markEnd < end && text[markEnd] in '0'..'9') markEnd++
        val digits = markEnd - markStart
        markEnd = when {
            digits == 0 && markEnd < end && (text[markEnd] == '-' || text[markEnd] == '*') -> markEnd + 1
            digits in 1..3 && markEnd < end && (text[markEnd] == '.' || text[markEnd] == ')') -> markEnd + 1
            else -> return null
        }
        if (markEnd >= end || !text[markEnd].isNoteeSpace()) return null

        val textStart = markEnd + 1
        val hasABox = textStart + 3 <= end && text[textStart] == '[' && text[textStart + 1].isNoteeBoxMark() &&
            text[textStart + 2] == ']' && (textStart + 3 == end || text[textStart + 3].isNoteeSpace())
        return NoteeListItem(
            start = start,
            end = end,
            level = 0,
            number = if (digits > 0) text.substring(markStart, markEnd) else null,
            box = if (hasABox) textStart + 1 else null,
            isChecked = hasABox && !text[textStart + 1].isNoteeSpace(),
            text = text.substring(if (hasABox) minOf(textStart + 4, end) else textStart, end),
        )
    }

    // The items that follow each other, from this line on. An item indented two spaces or more past
    // the one above it is its child, up to 8 levels: a deeper one shows at the 8th. An item indented
    // less is at the level of the item above it indented as much or less. A divider or the first
    // line of a table is no item: - - - ends the list.
    // An item holds text only: a line under it indented two spaces or more, that is no item, goes on
    // with its text on a line of its own
    private fun readList(line: Int): Int {
        val items = mutableListOf<NoteeListItem>()
        // The text of the last item, with the lines that go on with it
        val lastText = StringBuilder()
        // The indent of the item each level is under, from level 0: a list starts at the start of a line
        val indents = mutableListOf(0)
        var next = line
        while (next < lineCount && !isDivider(next) && !isTableStart(next)) {
            val item = listItemAt(next, isUnderAnItem = items.isNotEmpty())
            val indent = indentOf(next)
            if (item != null) {
                if (items.isNotEmpty()) items[items.lastIndex] = items.last().copy(text = lastText.toString())
                while (indents.size > 1 && indent < indents.last()) indents.removeAt(indents.lastIndex)
                if (indent >= indents.last() + 2 && indents.size < MAX_LIST_LEVELS) indents += indent
                items += item.copy(level = indents.size - 1)
                lastText.clear().append(item.text)
            } else if (indent >= 2 && !isBlank(next)) {
                lastText.append('\n').append(text, indexAfterSpaces(lineStart(next), lineEnd(next)), lineEnd(next))
            } else {
                break
            }
            next++
        }
        items[items.lastIndex] = items.last().copy(text = lastText.toString())
        blocks += NoteeBlock.ItemList(lineStart(line), lineEnd(next - 1), items)
        return next
    }

    // How far this line is indented, a tab counting as four spaces
    private fun indentOf(line: Int): Int {
        var indent = 0
        var index = lineStart(line)
        while (index < lineEnd(line) && text[index].isNoteeSpace()) indent += if (text[index++] == '\t') 4 else 1
        return indent
    }

    // ---- CODE ----

    // How many ` open a code block on this line, 0 when it does not open one. As in markdown, a ` after
    // the language makes it text: ```code``` on one line does not turn the rest of the note into code
    private fun fenceLength(line: Int): Int {
        val start = lineStart(line)
        val end = lineEnd(line)
        var index = start
        while (index < end && text[index] == '`') index++
        val length = index - start
        return if (length >= 3 && (index until end).none { text[it] == '`' }) length else 0
    }

    // How many ` close a code block on this line: the ones it holds alone, with spaces around them
    // or not. 0 when it holds anything else
    private fun closerLength(line: Int): Int {
        val end = lineEnd(line)
        val start = indexAfterSpaces(lineStart(line), end)
        var index = start
        while (index < end && text[index] == '`') index++
        return if (indexAfterSpaces(index, end) == end) index - start else 0
    }

    // For each line, the longest run of ` that closes a code block on a line below it. Built once
    // from the end of the note, so that a fence never closed is found without reading the rest of
    // the note for each one
    private val longestCloserBelow: IntArray by lazy {
        val longest = IntArray(lineCount)
        for (line in lineCount - 2 downTo 0) longest[line] = maxOf(longest[line + 1], closerLength(line + 1))
        longest
    }

    // A fence, then the lines up to the first one below it of as many ` or more, which closes it.
    // Without such a line, the fence is a card on its own line and the next lines are read as usual:
    // a typo does not turn the rest of the note into code
    private fun readCode(line: Int): Int {
        val fence = fenceLength(line)
        if (longestCloserBelow[line] < fence) {
            blocks += NoteeBlock.UnclosedFence(lineStart(line), lineEnd(line))
            return line + 1
        }
        val info = text.substring(lineStart(line) + fence, lineEnd(line)).trimNoteeSpaces()
        val language = info.takeWhile { !it.isNoteeSpace() }
        val title = info.substring(language.length).trimNoteeSpaces()

        var closing = line + 1
        while (closerLength(closing) < fence) closing++

        val code = if (closing > line + 1) text.substring(lineStart(line + 1), lineEnd(closing - 1)) else ""
        blocks += NoteeBlock.Code(lineStart(line), lineEnd(closing), language.lowercase(), title, code)
        return closing + 1
    }
}
