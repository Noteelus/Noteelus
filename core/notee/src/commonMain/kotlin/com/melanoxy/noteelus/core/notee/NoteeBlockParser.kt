package com.melanoxy.noteelus.core.notee

import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

// Reads a note line by line into the parts the rendered pane shows. A part starts at the start of
// a line, so a #, a | or a --- inside a sentence stays in its sentence
fun parseNoteeBlocks(text: String): List<NoteeBlock> {
    noteeParseProbe?.invoke(text.length)
    return NoteeBlockParser(text).parse()
}

// Told of every reading of a whole note, with its length, for the test that measures the app's
// work. Always null in the app
@kotlin.concurrent.Volatile
var noteeParseProbe: ((length: Int) -> Unit)? = null

// The parts of the note, and what the editor says about the lines a table nearly holds, from one
// reading of it. The pane and the editor's hints both ask for each text the editor holds, at the
// same moment and off the main thread: the one that comes second waits for the other's reading
// rather than reading the note again
@OptIn(ExperimentalAtomicApi::class)
internal fun noteeBlocksAndHintsOf(text: String): Pair<List<NoteeBlock>, List<NoteeEditorHint>> {
    while (true) {
        val known = sharedReadings.load()
        known.firstOrNull { it.text === text || (it.text.length == text.length && it.text == text) }?.let { return it.reading }
        val reading = SharedReading(text)
        if (sharedReadings.compareAndSet(known, listOf(reading) + known.take(SHARED_READINGS - 1))) return reading.reading
    }
}

// The parts of the note, from the reading the editor's hints share
fun noteeSharedBlocksOf(text: String): List<NoteeBlock> = noteeBlocksAndHintsOf(text).first

// A text and its reading, made once by the first that asks for it
private class SharedReading(val text: String) {
    val reading by lazy {
        noteeParseProbe?.invoke(text.length)
        val parser = NoteeBlockParser(text)
        parser.parse() to parser.hints
    }
}

// The texts last read, the newest first: the open note, and a few notes it links to
@OptIn(ExperimentalAtomicApi::class)
private val sharedReadings = AtomicReference<List<SharedReading>>(emptyList())

private const val SHARED_READINGS = 4

// The cells of one line of a table, each from its start until its end with its spaces in, as the
// parser cuts them: a | at the start or at the end of the line only opens or closes it, a \| and a
// | inside `code` cut nothing. None when no | cuts the line
internal fun noteeTableLineCells(line: String): List<Pair<Int, Int>> =
    cellsOfLine(line, 0, line.length, relativeToStart = true)

internal fun noteeTableLineCells(text: String, lineStart: Int, lineEnd: Int): List<Pair<Int, Int>> =
    cellsOfLine(text, lineStart, lineEnd, relativeToStart = true)

private fun indexAfterNoteeSpaces(text: String, from: Int, to: Int): Int {
    var index = from
    while (index < to && text[index].isNoteeSpace()) index++
    return index
}

private fun indexBeforeNoteeSpaces(text: String, from: Int, to: Int): Int {
    var index = to
    while (index > from && text[index - 1].isNoteeSpace()) index--
    return index
}

private fun cellsOfLine(text: String, lineStart: Int, lineEnd: Int, relativeToStart: Boolean): List<Pair<Int, Int>> {
    val cuts = cellPipesOfLine(text, lineStart, lineEnd)
    if (cuts.isEmpty()) return emptyList()
    var firstCut = 0
    var lastCutExclusive = cuts.size
    var start = indexAfterNoteeSpaces(text, lineStart, lineEnd)
    var end = indexBeforeNoteeSpaces(text, start, lineEnd)
    if (cuts[0] == start) {
        firstCut = 1
        start++
    }
    if (lastCutExclusive > firstCut && cuts[lastCutExclusive - 1] == end - 1) {
        lastCutExclusive--
        end--
    }
    val cellCount = (lastCutExclusive - firstCut) + 1
    val cells = ArrayList<Pair<Int, Int>>(cellCount)
    val base = if (relativeToStart) lineStart else 0
    var cellStart = start
    for (i in firstCut until lastCutExclusive) {
        val cut = cuts[i]
        cells += (cellStart - base) to (cut - base)
        cellStart = cut + 1
    }
    cells += (cellStart - base) to (end - base)
    return cells
}

private fun cellPipesOfLine(text: String, start: Int, end: Int): IntArray {
    // Most lines hold no |: looked for on this line only, not on the rest of the note
    var index = start
    while (index < end && text[index] != '|') index++
    if (index == end) return EMPTY_INT_ARRAY

    var pipes = IntArray(8)
    var pipeCount = 0
    var runs: IntArray? = null
    var runCount = 0
    index = start
    while (index < end) {
        when (text[index]) {
            '\\' -> if (index + 1 < end && text[index + 1] in ASCII_PUNCTUATION) index++
            '|' -> {
                if (pipeCount == pipes.size) pipes = pipes.copyOf(pipes.size * 2)
                pipes[pipeCount++] = index
            }
            '`' -> {
                val r = runs ?: IntArray(8).also { runs = it }
                if (runCount == r.size) runs = r.copyOf(r.size * 2)
                runs!![runCount++] = index
                while (index + 1 < end && text[index + 1] == '`') index++
            }
        }
        index++
    }
    if (runCount == 0) return if (pipeCount == pipes.size) pipes else pipes.copyOf(pipeCount)

    val runArr = runs!!
    val closing = IntArray(runCount)
    val nextOfLength = HashMap<Int, Int>()
    for (run in runCount - 1 downTo 0) {
        var after = runArr[run]
        while (after < end && text[after] == '`') after++
        val length = after - runArr[run]
        closing[run] = nextOfLength[length] ?: -1
        nextOfLength[length] = run
    }

    val out = IntArray(pipeCount)
    var outCount = 0
    var pipe = 0
    var run = 0
    while (pipe < pipeCount) {
        while (run < runCount && closing[run] < 0) run++
        when {
            run == runCount || pipes[pipe] < runArr[run] -> out[outCount++] = pipes[pipe++]
            pipes[pipe] < runArr[closing[run]] -> pipe++
            else -> run = closing[run] + 1
        }
    }
    return if (outCount == out.size) out else out.copyOf(outCount)
}

private val EMPTY_INT_ARRAY = IntArray(0)

// Reads a slice holding a table from its Table: or header line down to the caret's row, without
// triggering noteeParseProbe
internal fun parseNoteeTableSlice(slice: String): NoteeBlock.Table? =
    NoteeBlockParser(slice).parse().lastOrNull() as? NoteeBlock.Table

// Reads blocks for background schema extraction (e.g. Drive INDEX.md) without triggering noteeParseProbe
fun parseNoteeBlocksUnprobed(text: String): List<NoteeBlock> =
    NoteeBlockParser(text).parse()

// Whether a line of the note starts at offset. The first line starts after the BOM some editors
// save at the start of a text
fun isNoteeLineStart(text: String, offset: Int): Boolean =
    offset == noteeFirstLineStart(text) || (offset > 0 && endsALine(text, offset - 1))

// Where the first line of a note starts: after the BOM, when there is one
fun noteeFirstLineStart(text: String) = if (text.startsWith(BOM)) 1 else 0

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

fun String.trimNoteeSpaces() = trim { it.isNoteeSpace() }

// Whether the language of a fence names a component of a newer version of Notee: a word under one of
// the roots Notee keeps for its own fences, as data-csv, that names none of the graphs of Notee 1.
// graph-pie, which M5 draws, is a code block until then. An api comes with M7
fun isUnknownNoteeComponent(language: String): Boolean =
    language.substringBefore('-') in NOTEE_FENCE_ROOTS && language !in NOTEE_GRAPH_FENCES && language !in NOTEE_MAP_FENCES

// So that a code block never becomes a component of Notee later
private val NOTEE_FENCE_ROOTS = setOf("graph", "map", "api", "data", "form")

val NOTEE_GRAPH_FENCES = setOf("graph", "graph-line", "graph-bar", "graph-pie")

// How many levels a list has at most: the reading of what is nested goes no deeper
private const val MAX_LIST_LEVELS = 8

// How many ::: containers go one inside the other at most. A deeper opener is a card, so that what
// shows a note goes no deeper either
const val MAX_NOTEE_CONTAINER_DEPTH = 8

// What a \ escapes, as in markdown: a \| is a | in its cell
const val ASCII_PUNCTUATION = "!\"#$%&'()*+,-./:;<=>?@[\\]^_`{|}~"

private class NoteeBlockParser(private val text: String) {

    // Where each line starts, just after the line break before it, or after the BOM for the first
    // one. The text is never rewritten: the offsets count every line break and the BOM
    private val lineStarts: IntArray = computeLineStarts(text)

    private val lineCount = lineStarts.size

    private fun computeLineStarts(text: String): IntArray {
        var cap = maxOf(16, text.length / 32 + 2)
        var starts = IntArray(cap)
        var size = 0
        starts[size++] = noteeFirstLineStart(text)
        for (index in 0 until text.length) {
            if (endsALine(text, index)) {
                if (size == cap) {
                    cap *= 2
                    starts = starts.copyOf(cap)
                }
                starts[size++] = index + 1
            }
        }
        return if (size == starts.size) starts else starts.copyOf(size)
    }

    // A ::: container whose closer has not come yet, with the blocks read inside it so far
    private class OpenContainer(
        val line: Int,
        val colons: Int,
        val mark: String, // its colons and its name as typed, for its card
        val name: String,
        val label: String?,
        val attributes: List<NoteeAttribute>,
    ) {
        val blocks = mutableListOf<NoteeBlock>()
    }

    // The containers open at the line being read, the innermost last. The first one is the note
    // itself. A list, not the stack of the parser: a note of any depth takes no room on it
    private val open = mutableListOf(OpenContainer(line = -1, colons = 0, mark = "", name = "", label = null, attributes = emptyList()))

    // Where the part being read goes: into the innermost container open
    private val blocks get() = open.last().blocks

    // What the editor says about the lines read, in the order of the note
    val hints = mutableListOf<NoteeEditorHint>()

    fun parse(): List<NoteeBlock> {
        var line = 0
        while (line < lineCount) {
            line = readBlockAt(line)
        }
        // A container still open at the end of the note is a card, and its blocks move up into the
        // container around it
        while (open.size > 1) leaveOpen(open.removeAt(open.lastIndex))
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
        if (isContainerCloser(line)) return readContainerCloser(line)
        if (isContainerOpener(line)) return readContainerOpener(line)
        readNoteeDirective(text, lineStart(line), lineEnd(line))?.let { directive ->
            blocks += directive
            return line + 1
        }
        titleLevel(line).takeIf { it > 0 }?.let { level -> return readTitle(line, level) }
        if (isDivider(line)) {
            blocks += NoteeBlock.Divider(lineStart(line), lineEnd(line))
            return line + 1
        }
        if (isTableStart(line)) return readTable(line, caption = null)
        if (startsACaptionedTable(line)) return readTable(line + 1, caption = captionAt(line))
        if (isQuoteLine(line)) return readQuote(line)
        if (listItemAt(line, isUnderAnItem = false) != null) return readList(line)
        return readParagraph(line)
    }

    // Whether this line starts a part of its own, which ends the paragraph above it. A | line ends it
    // only when it starts a table, and a Table: line when a table starts under it
    private fun startsABlock(line: Int) = startsABlockButATable(line) || isTableStart(line) || startsACaptionedTable(line)

    // Whether this line starts a part of its own other than a table, which ends the table above it
    private fun startsABlockButATable(line: Int) =
        fenceLength(line) > 0 || isContainerCloser(line) || isContainerOpener(line) || isNoteeDirectiveLine(text, lineStart(line), lineEnd(line)) || titleLevel(line) > 0 || isDivider(line) ||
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
        hintTheTableLinesOf(line, last)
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
    // with or without a | at its start. A line that starts another part ends the table. The caption
    // is the one of the Table: line just above the first line, which is then part of the table
    private fun readTable(line: Int, caption: NoteeTableCaption?): Int {
        var last = line + 1
        while (last + 1 < lineCount && cellPipesOf(last + 1).isNotEmpty() && !startsABlockButATable(last + 1)) last++

        val headerCells = cellsOf(line)
        val headers = ArrayList<NoteeTableCell>(headerCells.size)
        for ((start, end) in headerCells) headers += cellOf(start, end, isHeader = true)
        val delimiters = cellsOf(line + 1)
        val names = noteeColumnNamesOf(headers.map { it.text })
        val columns = ArrayList<NoteeTableColumn>(headers.size)
        for (index in headers.indices) {
            columns += NoteeTableColumn(headers[index], alignmentOf(delimiters[index].first, delimiters[index].second), names[index])
        }
        val colCount = columns.size
        // A short row gets empty cells at the end of its line, and the cells past the header are left out
        val rows = ArrayList<NoteeTableRow>(last - line - 1)
        for (row in line + 2..last) {
            val lineStart = lineStart(row)
            val lineEnd = lineEnd(row)
            val rawCells = cellsOf(row)
            val writtenCount = minOf(rawCells.size, colCount)
            val allCells = ArrayList<NoteeTableCell>(colCount)
            for (c in 0 until writtenCount) {
                val (cs, ce) = rawCells[c]
                allCells += cellOf(cs, ce)
            }
            for (c in writtenCount until colCount) {
                allCells += NoteeTableCell(lineEnd, lineEnd, "")
            }
            rows += NoteeTableRow(lineStart, lineEnd, allCells, isNoteeTableFooter(allCells, names, caption?.name), writtenCells = writtenCount)
        }

        if (caption == null) hintACaptionAbove(line)
        rows.forEachIndexed { index, row -> hintANumberForAColumn(line + 2 + index, row, headers, names) }
        val start = if (caption == null) lineStart(line) else lineStart(line - 1)
        blocks += NoteeBlock.Table(start, lineEnd(last), caption, columns, rows)
        return last + 1
    }

    // A cell without the spaces around it, and without the {settings} that may end it after a space
    private fun cellOf(start: Int, end: Int, isHeader: Boolean = false): NoteeTableCell {
        val textStart = indexAfterSpaces(start, end)
        val textEnd = indexBeforeSpaces(textStart, end)
        val settings = noteeCellSettingsOf(text, textStart, textEnd, isHeader = isHeader)
            ?: return NoteeTableCell(textStart, textEnd, text.substring(textStart, textEnd))
        val contentEnd = indexBeforeSpaces(textStart, settings.start)
        return NoteeTableCell(textStart, contentEnd, text.substring(textStart, contentEnd), settings)
    }

    // How a column lines up, from its cell of the |---| line: a : on the left, on the right, or both
    private fun alignmentOf(start: Int, end: Int): NoteeTableAlignment {
        val cell = cellOf(start, end).text
        return when {
            cell.startsWith(':') && cell.endsWith(':') && cell.length > 1 -> NoteeTableAlignment.Center
            cell.startsWith(':') -> NoteeTableAlignment.Left
            cell.endsWith(':') -> NoteeTableAlignment.Right
            else -> NoteeTableAlignment.None
        }
    }

    // ---- TABLE: LINES ----

    // Table: and a caption, as Table: courses, in any case, with spaces before the : or not, and one
    // after it at least: the line names the table that starts just under it. null for any other line
    private fun captionAt(line: Int): NoteeTableCaption? {
        val start = lineStart(line)
        val end = lineEnd(line)
        if (!text.regionMatches(start, "table", 0, 5, ignoreCase = true)) return null
        val colon = indexAfterSpaces(start + 5, end)
        if (colon == end || text[colon] != ':') return null
        val captionStart = indexAfterSpaces(colon + 1, end)
        val captionEnd = indexBeforeSpaces(captionStart, end)
        if (captionStart == colon + 1 || captionStart == captionEnd) return null
        val caption = text.substring(captionStart, captionEnd).withoutNoteeSettings()
        return NoteeTableCaption(caption, noteeTableNameOf(caption))
    }

    private fun startsACaptionedTable(line: Int) = isTableStart(line + 1) && captionAt(line) != null

    // A formula of the row that writes a number a header is: under 2025, =2026 - 2025 subtracts two
    // numbers, and the column is _2025. The first such number of the row is hinted
    private fun hintANumberForAColumn(line: Int, row: NoteeTableRow, headers: List<NoteeTableCell>, names: List<String?>) {
        for (cell in row.cells) {
            if (!cell.isFormula) continue
            val number = noteeNumbersOf(cell.text).firstOrNull { number ->
                headers.indices.any { headers[it].text.withoutNoteeSettings() == number && names[it] == "_$number" }
            } ?: continue
            hint(line, line, NoteeEditorHintKind.NumberForAColumn, number, "_$number")
            return
        }
    }

    // ---- WHAT THE EDITOR SAYS ----

    private fun hint(firstLine: Int, lastLine: Int, kind: NoteeEditorHintKind, vararg args: String) {
        hints += NoteeEditorHint(lineStart(firstLine), lineEnd(lastLine), kind, args.toList())
    }

    // In a paragraph from line to last: a header over a |---| line of another number of cells, and a
    // first line of cells just after a table and a blank line, so that the editor says why neither is
    // part of a table
    private fun hintTheTableLinesOf(line: Int, last: Int) {
        if (cellPipesOf(line).isNotEmpty() && blocks.lastOrNull() is NoteeBlock.Blank && blocks.getOrNull(blocks.size - 2) is NoteeBlock.Table) {
            hint(line, line, NoteeEditorHintKind.RowAfterBlankLine)
        }
        for (header in line until last) {
            if (text[lineStart(header)].isNoteeSpace()) continue
            val headers = cellsOf(header)
            val delimiters = cellsOf(header + 1)
            val isADelimiterRow = delimiters.isNotEmpty() && delimiters.all { (start, end) -> isDelimiterCell(start, end) }
            if (headers.isNotEmpty() && isADelimiterRow && headers.size != delimiters.size) {
                hint(header, header + 1, NoteeEditorHintKind.CellCounts, headers.size.toString(), delimiters.size.toString())
            }
        }
    }

    // A Table: line that ends the paragraph just before the blank lines above this table names
    // nothing: the editor says so
    private fun hintACaptionAbove(line: Int) {
        val paragraph = blocks.getOrNull(blocks.size - 2) as? NoteeBlock.Paragraph ?: return
        if (blocks.last() !is NoteeBlock.Blank) return
        val captionLine = lineOf(paragraph.end)
        if (captionAt(captionLine) != null) hint(captionLine, line, NoteeEditorHintKind.CaptionAfterBlankLine)
    }

    // The line that holds this offset
    private fun lineOf(offset: Int): Int {
        var low = 0
        var high = lineCount - 1
        while (low <= high) {
            val mid = (low + high) ushr 1
            val midVal = lineStarts[mid]
            if (midVal < offset) low = mid + 1
            else if (midVal > offset) high = mid - 1
            else return mid
        }
        return low - 1
    }

    // The cells of this line in a table, each from its start until its end, its spaces in. None when
    // no | cuts the line. A | at its start or at its end only opens or closes the row: | a | b |
    private fun cellsOf(line: Int): List<Pair<Int, Int>> =
        cellsOfLine(text, lineStart(line), lineEnd(line), relativeToStart = false)

    // Where the | that cut this line into cells are: the ones that no \ escapes and that are out of
    // `code`. A run of ` holds code up to the next run of as many ` on the line, as in markdown. A
    // plain loop, so that a row of any width takes no room on the stack
    private fun cellPipesOf(line: Int): IntArray =
        cellPipesOfLine(text, lineStart(line), lineEnd(line))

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

    // ---- LISTS ----

    // The item this line is, or null when it is none: "- ", "* ", "1. " or "1) " at the start of the
    // line, or after spaces under another item. A number has 1 to 3 digits, so that a year starts no
    // list, and a + is no mark. A [ ], [x] or [X] after the mark makes it a task. Any number of spaces
    // go after the mark and after the box. Its level is the one readList gives it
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

        val textStart = indexAfterSpaces(markEnd, end)
        val hasABox = textStart + 3 <= end && text[textStart] == '[' && text[textStart + 1].isNoteeBoxMark() &&
            text[textStart + 2] == ']' && (textStart + 3 == end || text[textStart + 3].isNoteeSpace())
        return NoteeListItem(
            start = start,
            end = end,
            level = 0,
            number = if (digits > 0) text.substring(markStart, markEnd) else null,
            box = if (hasABox) textStart + 1 else null,
            isChecked = hasABox && !text[textStart + 1].isNoteeSpace(),
            text = text.substring(if (hasABox) indexAfterSpaces(textStart + 3, end) else textStart, end),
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

    // ---- CONTAINERS ----

    // How many : start this line, when they are three or more: a ::: line opens or closes a container
    private fun containerColonsOf(line: Int): Int {
        val start = lineStart(line)
        var index = start
        while (index < lineEnd(line) && text[index] == ':') index++
        return if (index - start >= 3) index - start else 0
    }

    // ::: alone on its line, or more colons, with spaces after them or not
    private fun isContainerCloser(line: Int): Boolean {
        val colons = containerColonsOf(line)
        return colons > 0 && indexAfterSpaces(lineStart(line) + colons, lineEnd(line)) == lineEnd(line)
    }

    // ::: or more colons, then a letter: the name of the container
    private fun isContainerOpener(line: Int): Boolean {
        val colons = containerColonsOf(line)
        return colons > 0 && text.getOrNull(lineStart(line) + colons)?.isAsciiLetter() == true
    }

    // A container opens on this line: :::name[label]{attributes}, read as a ::name line is. One that
    // does not read is the card of a ::name line that says why, and opens nothing. One inside 8
    // others is a card too
    private fun readContainerOpener(line: Int): Int {
        val start = lineStart(line)
        val colons = containerColonsOf(line)
        when (val read = readNoteeDirective(text, start + colons - 2, lineEnd(line))) {
            is NoteeBlock.Directive -> {
                val mark = text.substring(start, start + colons + read.name.length)
                if (open.size - 1 >= MAX_NOTEE_CONTAINER_DEPTH) {
                    blocks += NoteeBlock.ContainerCard(start, lineEnd(line), NoteeContainerProblem.TooDeep, mark)
                } else {
                    open += OpenContainer(line, colons, mark, read.name, read.label, read.attributes)
                }
            }
            // Never null: the line holds :: and a letter from there
            else -> blocks += (read as NoteeBlock.DirectiveError).copy(start = start)
        }
        return line + 1
    }

    // A closer closes the innermost container open whose opener has as many colons or fewer, as in
    // MyST: to put one inside another, give the outer one more colons. The containers opened inside
    // it and still open are cards, and their blocks stay where they are. With none to close, the
    // closer is a card
    private fun readContainerCloser(line: Int): Int {
        val colons = containerColonsOf(line)
        val closed = open.indexOfLast { it.colons in 1..colons }
        if (closed < 1) {
            blocks += NoteeBlock.ContainerCard(lineStart(line), lineEnd(line), NoteeContainerProblem.NothingToClose, ":".repeat(colons))
            return line + 1
        }
        while (open.lastIndex > closed) leaveOpen(open.removeAt(open.lastIndex))
        val container = open.removeAt(open.lastIndex)
        blocks += NoteeBlock.Container(
            start = lineStart(container.line),
            end = lineEnd(line),
            colons = container.colons,
            name = container.name,
            label = container.label,
            attributes = container.attributes,
            blocks = container.blocks,
        )
        return line + 1
    }

    // A container that no closer closes: a card on its opener line, then its blocks, in the container
    // around it, so that a typo never hides the rest of the note
    private fun leaveOpen(container: OpenContainer) {
        blocks += NoteeBlock.ContainerCard(
            lineStart(container.line), lineEnd(container.line), NoteeContainerProblem.NeverClosed, container.mark
        )
        blocks += container.blocks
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
