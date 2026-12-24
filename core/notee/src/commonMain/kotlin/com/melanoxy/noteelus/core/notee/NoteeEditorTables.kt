package com.melanoxy.noteelus.core.notee

// The raw editor shows a note's tables with their columns lined up: the same text, with spaces and
// dashes on the screen that the note does not hold. Pure functions of the text: nothing here writes
// to the note. The editor's font is monospaced, so a column is a number of characters, a wide one
// (CJK, most emoji) counting two and a combining mark none

// ---- WHAT THE EDITOR SHOWS ----

// Text the editor shows at a point of the note that the note does not hold. The caret at that point
// is drawn between before and after, so that it stays beside the cell's own text. marks are the
// parts of it that are a formula's result, in the pad's own text, before then after
class NoteeShownPad(val at: Int, val before: String, val after: String, val marks: List<NoteePadMark> = emptyList()) {
    val length: Int get() = before.length + after.length
}

// A part of a pad that is a formula's result, from and to in the pad's text: drawn faint, an error in
// the error's colour
class NoteePadMark(val from: Int, val to: Int, val isError: Boolean)

// Text of the note the editor does not show: what a table cut to the editor's width leaves out on
// each side. A place at the cut stands for landsAt, the edge of what is shown
class NoteeHiddenText(val from: Int, val to: Int, val landsAt: Int)

// A table lined up: its pads in the table's own offsets, how many columns its widest line takes with
// them, and the formulas hidden behind their results
class NoteeAlignedTable(
    val pads: List<NoteeShownPad>,
    val width: Int,
    val hidden: List<NoteeHiddenText> = emptyList(),
    // The results it does not show: in a row shown as typed, or of a width that cannot be told
    val leftOut: List<NoteeTableResult> = emptyList(),
)

// The lines of a table the editor may line up: from the start of its header line to the end of
// its last row, the line end left out
data class NoteeEditorTable(val start: Int, val end: Int)

// The note as the editor shows it, its pads in and its hidden text out, and the way between the
// note's offsets and the shown text's. Every offset of the note has one place in the shown text;
// every place in a pad goes back to the point of the note it stands at, so a click on a pad puts the
// caret there. Every offset of a hidden text is shown at the cut, and the cut goes back to the edge
// of what is shown. A pad stands at either end of a hidden text, never inside it
class NoteeShownText(val note: String, pads: List<NoteeShownPad>, hidden: List<NoteeHiddenText> = emptyList()) {
    private val count = pads.size
    private val at = IntArray(count) { pads[it].at }
    private val beforeLength = IntArray(count) { pads[it].before.length }
    private val padLength = IntArray(count) { pads[it].length }
    // The length of the pads before pad i, and where pad i starts in the shown text
    private val padsBefore = IntArray(count + 1)
    private val shownStart = IntArray(count)

    private val hiddenCount = hidden.size
    private val hiddenFrom = IntArray(hiddenCount) { hidden[it].from }
    private val hiddenTo = IntArray(hiddenCount) { hidden[it].to }
    private val landsAt = IntArray(hiddenCount) { hidden[it].landsAt }
    // The length of the hidden texts before hidden text i, and where it is cut out of the shown text
    private val hiddenBefore = IntArray(hiddenCount + 1)
    private val cutAt = IntArray(hiddenCount)

    // The results' places in the shown text: start, end, and 1 for an error, three ints each
    private val markPlaces: IntArray

    val text: String

    init {
        val shown = StringBuilder(note.length + pads.sumOf { it.length })
        var from = 0
        var pad = 0
        var cut = 0
        val places = ArrayList<Int>()
        while (pad < count || cut < hiddenCount) {
            // A pad at the start of a hidden text comes before it
            if (pad < count && (cut >= hiddenCount || at[pad] <= hiddenFrom[cut])) {
                val shownPad = pads[pad]
                require(shownPad.at >= from && shownPad.at <= note.length && (pad == 0 || shownPad.at > at[pad - 1])) { "pads out of order" }
                shown.append(note, from, shownPad.at)
                shownStart[pad] = shown.length
                for (mark in shownPad.marks) {
                    places += shown.length + mark.from
                    places += shown.length + mark.to
                    places += if (mark.isError) 1 else 0
                }
                shown.append(shownPad.before).append(shownPad.after)
                padsBefore[pad + 1] = padsBefore[pad] + shownPad.length
                from = shownPad.at
                pad++
            } else {
                val hiddenText = hidden[cut]
                require(hiddenText.from >= from && hiddenText.to > hiddenText.from && hiddenText.to <= note.length) { "hidden text out of order" }
                shown.append(note, from, hiddenText.from)
                cutAt[cut] = shown.length
                hiddenBefore[cut + 1] = hiddenBefore[cut] + hiddenText.to - hiddenText.from
                from = hiddenText.to
                cut++
            }
        }
        shown.append(note, from, note.length)
        text = shown.toString()
        markPlaces = places.toIntArray()
    }

    val noteLength: Int get() = note.length
    val shownLength: Int get() = text.length

    // The first pad at or after the offset of the note
    private fun padFrom(offset: Int): Int {
        var low = 0
        var high = count
        while (low < high) {
            val middle = (low + high) ushr 1
            if (at[middle] < offset) low = middle + 1 else high = middle
        }
        return low
    }

    // How many characters of the note before this offset are hidden
    private fun hiddenFromAfter(offset: Int): Int {
        var low = 0
        var high = hiddenCount
        while (low < high) {
            val middle = (low + high) ushr 1
            if (hiddenFrom[middle] < offset) low = middle + 1 else high = middle
        }
        return low
    }

    private fun hiddenBeforeOffset(offset: Int): Int {
        val last = hiddenFromAfter(offset) - 1
        if (last < 0) return 0
        return hiddenBefore[last] + minOf(offset, hiddenTo[last]) - hiddenFrom[last]
    }

    // Monotonic cursor for mapping sorted spans without repeated binary searches.
    // Falls back to binary search whenever an offset moves backward.
    class RangeMapper internal constructor(private val shown: NoteeShownText) {
        private var padIdx = 0
        private var hiddenIdx = 0
        private var lastOffset = -1

        private fun advanceOrSeek(offset: Int) {
            if (offset < lastOffset) {
                padIdx = shown.padFrom(offset)
                hiddenIdx = shown.hiddenFromAfter(offset)
            } else {
                while (padIdx < shown.count && shown.at[padIdx] < offset) padIdx++
                while (hiddenIdx < shown.hiddenCount && shown.hiddenFrom[hiddenIdx] < offset) hiddenIdx++
            }
            lastOffset = offset
        }

        private fun hiddenBeforeAt(offset: Int): Int {
            val last = hiddenIdx - 1
            if (last < 0) return 0
            return shown.hiddenBefore[last] + minOf(offset, shown.hiddenTo[last]) - shown.hiddenFrom[last]
        }

        fun toShown(offset: Int): Int {
            advanceOrSeek(offset)
            val shifted = offset + shown.padsBefore[padIdx] - hiddenBeforeAt(offset)
            return if (padIdx < shown.count && shown.at[padIdx] == offset) shifted + shown.beforeLength[padIdx] else shifted
        }

        fun startToShown(offset: Int): Int {
            advanceOrSeek(offset)
            val shifted = offset + shown.padsBefore[padIdx] - hiddenBeforeAt(offset)
            return if (padIdx < shown.count && shown.at[padIdx] == offset) shifted + shown.padLength[padIdx] else shifted
        }

        fun endToShown(offset: Int): Int {
            advanceOrSeek(offset)
            return offset + shown.padsBefore[padIdx] - hiddenBeforeAt(offset)
        }
    }

    fun rangeMapper(): RangeMapper = RangeMapper(this)

    // Where the caret at this offset of the note is drawn: between the two parts of a pad there, at
    // the cut in a hidden text
    fun toShown(offset: Int): Int {
        val pad = padFrom(offset)
        val shifted = offset + padsBefore[pad] - hiddenBeforeOffset(offset)
        return if (pad < count && at[pad] == offset) shifted + beforeLength[pad] else shifted
    }

    // The offset of the note a place of the shown text stands for: inside a pad or at either of its
    // ends, the point the pad is at; at a cut, the edge of what is shown
    fun toNote(shown: Int): Int {
        // The last pad that starts at or before this place
        var low = 0
        var high = count
        while (low < high) {
            val middle = (low + high) ushr 1
            if (shownStart[middle] <= shown) low = middle + 1 else high = middle
        }
        val pad = low - 1
        if (pad >= 0 && shown <= shownStart[pad] + padLength[pad]) return at[pad]
        // The last cut at or before this place
        low = 0
        high = hiddenCount
        while (low < high) {
            val middle = (low + high) ushr 1
            if (cutAt[middle] <= shown) low = middle + 1 else high = middle
        }
        val cut = low - 1
        if (cut >= 0 && cutAt[cut] == shown) return landsAt[cut]
        return shown - padsBefore[pad + 1] + hiddenBefore[cut + 1]
    }

    // The start and the end of a colour or a mark of the note in the shown text: a pad at either
    // end stays out of it, one inside it takes it
    fun startToShown(offset: Int): Int {
        val pad = padFrom(offset)
        val shifted = offset + padsBefore[pad] - hiddenBeforeOffset(offset)
        return if (pad < count && at[pad] == offset) shifted + padLength[pad] else shifted
    }

    fun endToShown(offset: Int): Int = offset + padsBefore[padFrom(offset)] - hiddenBeforeOffset(offset)

    // Whether a pad stands at this point of the note
    fun hasPadAt(offset: Int): Boolean {
        val pad = padFrom(offset)
        return pad < count && at[pad] == offset
    }

    // Whether the character at this offset of the note is hidden by a fold or a wide-table cut
    fun isHidden(offset: Int): Boolean {
        var low = 0
        var high = hiddenCount
        while (low < high) {
            val middle = (low + high) ushr 1
            if (hiddenFrom[middle] <= offset) low = middle + 1 else high = middle
        }
        return low > 0 && offset < hiddenTo[low - 1]
    }

    val padCount: Int get() = count

    // Whether the text shown is the note's, as typed
    val isTheNote: Boolean get() = count == 0 && hiddenCount == 0

    // Each result in the shown text: start, end and whether it is an error
    fun forEachResult(action: (start: Int, end: Int, isError: Boolean) -> Unit) {
        for (index in markPlaces.indices step 3) action(markPlaces[index], markPlaces[index + 1], markPlaces[index + 2] == 1)
    }
}

// ---- THE TABLES OF A NOTE ----

// The tables of the note the editor may line up, in its order. The rules are the parser's, kept
// stricter: a table's header and its |---| line both start with a |, its rows go on while a line
// starts with a |, and a table inside a fenced block is code. A line just after the last row that
// holds a | the parser could read as one more row makes the table one to leave as it is
fun noteeEditorTablesOf(text: String): List<NoteeEditorTable> {
    val lines = EditorLines(text)
    val tables = mutableListOf<NoteeEditorTable>()
    var line = 0
    while (line < lines.count) {
        val fence = lines.fenceLength(line)
        if (fence > 0) {
            // A fence closed below holds code up to its closer; one never closed is its own line
            if (lines.longestCloserBelow(line) >= fence) {
                var closing = line + 1
                while (lines.closerLength(closing) < fence) closing++
                line = closing + 1
            } else {
                line++
            }
            continue
        }
        if (lines.startsAPipedTable(line)) {
            var last = line + 1
            while (last + 1 < lines.count && lines.startsWithAPipe(last + 1)) last++
            val after = last + 1
            val isInDoubt = after < lines.count && noteeTableLineCells(text, lines.start(after), lines.end(after)).isNotEmpty()
            if (!isInDoubt) tables += NoteeEditorTable(lines.start(line), lines.end(last))
            line = after
            continue
        }
        line++
    }
    return tables
}

// The lines of a text as the parser cuts them: \n, \r\n and \r each end one, and the first starts
// after the BOM some editors save
internal class EditorLines(val text: String) {
    private val starts: IntArray
    private val ends: IntArray

    init {
        var cap = maxOf(16, text.length / 32 + 2)
        var sArr = IntArray(cap)
        var eArr = IntArray(cap)
        var size = 0
        var start = if (text.startsWith('\uFEFF')) 1 else 0
        var index = start
        while (index < text.length) {
            val char = text[index]
            if (char == '\n' || char == '\r') {
                if (size == cap) {
                    cap *= 2
                    sArr = sArr.copyOf(cap)
                    eArr = eArr.copyOf(cap)
                }
                sArr[size] = start
                eArr[size] = index
                size++
                index += if (char == '\r' && index + 1 < text.length && text[index + 1] == '\n') 2 else 1
                start = index
            } else {
                index++
            }
        }
        if (size == cap) {
            cap += 1
            sArr = sArr.copyOf(cap)
            eArr = eArr.copyOf(cap)
        }
        sArr[size] = start
        eArr[size] = text.length
        size++
        starts = if (size == sArr.size) sArr else sArr.copyOf(size)
        ends = if (size == eArr.size) eArr else eArr.copyOf(size)
    }

    val count: Int get() = starts.size

    fun start(line: Int) = starts[line]
    fun end(line: Int) = ends[line]
    fun lineText(line: Int) = text.substring(starts[line], ends[line])

    fun startsWithAPipe(line: Int) = starts[line] < ends[line] && text[starts[line]] == '|'

    // A header that starts with a | over a |---| line that does too, of as many cells, as the
    // parser starts a table
    fun startsAPipedTable(line: Int): Boolean {
        if (line + 1 >= count || !startsWithAPipe(line) || !startsWithAPipe(line + 1)) return false
        val cells = noteeTableLineCells(text, starts[line], ends[line])
        if (cells.isEmpty()) return false
        val dStart = starts[line + 1]
        val dEnd = ends[line + 1]
        val delimiters = noteeTableLineCells(text, dStart, dEnd)
        return delimiters.size == cells.size && delimiters.all { (start, end) -> isNoteeDelimiterCell(text, dStart + start, dStart + end) }
    }

    // How many ` open a fenced block on this line, 0 when it opens none: three at least, at the
    // start of the line, and no other ` after them
    fun fenceLength(line: Int): Int {
        val start = starts[line]
        val end = ends[line]
        var index = start
        while (index < end && text[index] == '`') index++
        val length = index - start
        if (length < 3) return 0
        for (at in index until end) if (text[at] == '`') return 0
        return length
    }

    // How many ` close a fenced block on this line: the ones it holds alone, spaces around them
    fun closerLength(line: Int): Int {
        if (line >= count) return Int.MAX_VALUE // past the last line: the search below ends
        val end = ends[line]
        var start = starts[line]
        while (start < end && text[start].isNoteeSpace()) start++
        var index = start
        while (index < end && text[index] == '`') index++
        var after = index
        while (after < end && text[after].isNoteeSpace()) after++
        return if (after == end) index - start else 0
    }

    // The longest closer below each line, built once from the end of the text
    private val closersBelow: IntArray by lazy {
        val longest = IntArray(count)
        for (line in count - 2 downTo 0) longest[line] = maxOf(longest[line + 1], closerLength(line + 1))
        longest
    }

    fun longestCloserBelow(line: Int) = closersBelow[line]
}

// Whether this cell of a |---| line is a delimiter: dashes, a : before or after them or not, spaces
// around. An em dash or an en dash is a dash, as a phone types it
private fun isNoteeDelimiterCell(line: String, start: Int, end: Int): Boolean {
    var index = start
    while (index < end && line[index].isNoteeSpace()) index++
    var last = end
    while (last > index && line[last - 1].isNoteeSpace()) last--
    if (index < last && line[index] == ':') index++
    val dashes = index
    while (index < last && line[index].isNoteeDash()) index++
    if (index == dashes) return false
    if (index < last && line[index] == ':') index++
    return index == last
}

private fun Char.isNoteeDash() = this == '-' || this == '—' || this == '–'

// ---- ONE TABLE LINED UP ----

// The pads that line up this table's columns, its text from its header line to its last row: null
// when it cannot be lined up. Each | of a column is at the same column of every line. A cell shows
// one space on each side of what it holds, the note's own when it has one there, and is padded on
// the side its column's alignment says: left by default, right for ---:, both for :---:. The |---|
// line's dashes are stretched to the column's width, its colons and spaces kept. A row that cannot
// be lined up (no | at its end, more cells than the header, a tab, a character of unknown width or
// of a right-to-left script) is shown as it is, and the others around it are lined up
// widthOf, when given, tells how many columns a character takes in the editor's own font, as drawn:
// see noteeDisplayWidth. results are what the editor shows of the table's formulas, in the table's
// offsets: a cell is as wide as what it shows, and its column keeps the room of a result shown in
// place of its formula whether it shows or not, so that the columns stay put as the caret moves
private val SPACE_STRINGS = Array(129) { if (it == 0) "" else " ".repeat(it) }
private val DASH_STRINGS = Array(129) { if (it == 0) "" else "-".repeat(it) }

internal fun spacesOf(count: Int): String = if (count in 0..128) SPACE_STRINGS[count] else " ".repeat(count)
internal fun dashesOf(count: Int): String = if (count in 0..128) DASH_STRINGS[count] else "-".repeat(count)

internal class CachedRowCell(
    val startOffset: Int,
    val endOffset: Int,
    val coreStartOffset: Int,
    val coreEndOffset: Int,
    val coreWidth: Int,
)

internal class CachedParsedRow(
    val cells: List<CachedRowCell>?, // null if the row cannot be aligned
    val hasTrailingSpaces: Boolean = false,
)

internal class AlignedTableResult(
    val aligned: NoteeAlignedTable,
    val widths: IntArray,
    val alignments: List<NoteeTableAlignment>,
    val hasUnalignedRow: Boolean,
    val hasTrailingSpaces: Boolean,
)

fun noteeAlignedTableOf(table: String, widthOf: NoteeCharacterWidth? = null, results: List<NoteeTableResult> = emptyList()): NoteeAlignedTable? =
    noteeAlignedTableWithMetaOf(table, widthOf, results, null, null, null, null)?.aligned

internal fun noteeAlignedTableWithMetaOf(
    table: String,
    widthOf: NoteeCharacterWidth?,
    results: List<NoteeTableResult>,
    prevRowCache: Map<String, CachedParsedRow>?,
    prevDelimCache: Map<String, CachedParsedRow>?,
    nextRowCache: MutableMap<String, CachedParsedRow>?,
    nextDelimCache: MutableMap<String, CachedParsedRow>?,
): AlignedTableResult? {
    // A \r alone ends a line for the parser, maybe not on the screen
    for (index in 0 until table.length) {
        if (table[index] == '\r' && (index + 1 >= table.length || table[index + 1] != '\n')) return null
    }
    val lines = EditorLines(table)
    if (lines.count < 2) return null

    fun parseRowCached(lineIdx: Int, isDelimiter: Boolean): AlignedLine? {
        val start = lines.start(lineIdx)
        val end = lines.end(lineIdx)
        if (start >= end || table[start] != '|') return null
        if (prevRowCache != null && nextRowCache != null) {
            val rowText = table.substring(start, end)
            val cache = if (isDelimiter) prevDelimCache else prevRowCache
            val nextCache = if (isDelimiter) nextDelimCache else nextRowCache
            val cached = nextCache?.get(rowText) ?: cache?.get(rowText)
            if (cached != null) {
                nextCache?.put(rowText, cached)
                val cachedCells = cached.cells ?: return null
                val cells = ArrayList<AlignedCell>(cachedCells.size)
                for (c in cachedCells) {
                    cells += AlignedCell(
                        table = table,
                        start = start + c.startOffset,
                        end = start + c.endOffset,
                        coreStart = start + c.coreStartOffset,
                        coreEnd = start + c.coreEndOffset,
                        coreWidth = c.coreWidth,
                        isDelimiter = isDelimiter,
                    )
                }
                return AlignedLine(cells, cached.hasTrailingSpaces)
            }
            val parsed = alignedLineOf(table, start, end, isDelimiter, widthOf)
            val entry = if (parsed == null) {
                CachedParsedRow(null)
            } else {
                CachedParsedRow(
                    parsed.cells.map { c ->
                        CachedRowCell(
                            startOffset = c.start - start,
                            endOffset = c.end - start,
                            coreStartOffset = c.coreStart - start,
                            coreEndOffset = c.coreEnd - start,
                            coreWidth = c.coreWidth,
                        )
                    },
                    hasTrailingSpaces = parsed.hasTrailingSpaces,
                )
            }
            nextCache?.put(rowText, entry)
            return parsed
        }
        return alignedLineOf(table, start, end, isDelimiter, widthOf)
    }

    val header = parseRowCached(0, isDelimiter = false) ?: return null
    val delimiter = parseRowCached(1, isDelimiter = true) ?: return null
    val columns = header.cells.size
    if (delimiter.cells.size != columns) return null

    val aligned = ArrayList<AlignedLine>(lines.count)
    aligned += header
    aligned += delimiter
    var hasUnalignedRow = false
    var hasTrailingSpaces = header.hasTrailingSpaces || delimiter.hasTrailingSpaces
    for (line in 2 until lines.count) {
        val parsed = parseRowCached(line, isDelimiter = false)
        if (parsed != null && parsed.cells.size <= columns) {
            aligned += parsed
            if (parsed.hasTrailingSpaces) hasTrailingSpaces = true
        } else {
            hasUnalignedRow = true
        }
    }

    // The results in the cells they are in: a result in a row shown as typed is not shown
    var shownResultsSet: HashSet<NoteeTableResult>? = null
    if (results.isNotEmpty()) {
        val sortedResults = if (isSortedByStart(results)) results else results.sortedBy { it.start }
        var rIdx = 0
        val rCount = sortedResults.size
        for (line in aligned) {
            if (line === delimiter || rIdx >= rCount) continue
            val cells = line.cells
            if (cells.isEmpty()) continue
            val lineEnd = cells.last().end
            while (rIdx < rCount && sortedResults[rIdx].start < cells.first().start) rIdx++
            var cellIdx = 0
            while (rIdx < rCount && sortedResults[rIdx].start < lineEnd) {
                val res = sortedResults[rIdx]
                if (res.start < res.end) {
                    while (cellIdx < cells.size && cells[cellIdx].coreEnd <= res.start) cellIdx++
                    if (cellIdx < cells.size) {
                        val cell = cells[cellIdx]
                        if (res.start >= cell.coreStart && res.end <= cell.coreEnd) {
                            if (cell.takeSingleResult(res, widthOf)) {
                                (shownResultsSet ?: HashSet<NoteeTableResult>().also { shownResultsSet = it }) += res
                            }
                        }
                    }
                }
                rIdx++
            }
        }
    }

    // Each column as wide as its widest cell, a space on each side of a cell's text
    val widths = IntArray(columns)
    for (line in aligned) {
        val cells = line.cells
        for (column in 0 until cells.size) {
            val w = cells[column].roomWidth
            if (w > widths[column]) widths[column] = w
        }
    }
    val alignments = ArrayList<NoteeTableAlignment>(columns)
    for (cell in delimiter.cells) {
        var s = cell.start
        var e = cell.end
        while (s < e && table[s].isNoteeSpace()) s++
        while (e > s && table[e - 1].isNoteeSpace()) e--
        alignments += when {
            e - s > 1 && table[s] == ':' && table[e - 1] == ':' -> NoteeTableAlignment.Center
            e > s && table[e - 1] == ':' -> NoteeTableAlignment.Right
            else -> NoteeTableAlignment.Left
        }
    }

    val pads = NoteePadsBuilder()
    val hidden = mutableListOf<NoteeHiddenText>()
    for (line in aligned) {
        val cells = line.cells
        for (column in 0 until cells.size) {
            val cell = cells[column]
            if (line === delimiter) {
                cell.addDashPadTo(pads, widths[column])
            } else {
                cell.addPadsTo(pads, widths[column], alignments[column])
                val sr = cell.shownResults
                if (sr != null) {
                    for (result in sr) {
                        if (result.way.hidesItsSource) {
                            val landsAt = if (result.text.isEmpty() && result.end == cell.coreEnd) result.start else result.end
                            hidden += NoteeHiddenText(result.start, result.end, landsAt = landsAt)
                        }
                        if (result.text.isNotEmpty()) {
                            pads.addResult(result.end, result.text, result.isError, result.isBefore)
                        }
                    }
                }
            }
        }
    }
    if (hidden.size > 1) hidden.sortBy { it.from }
    val leftOut = if (results.isEmpty()) emptyList() else {
        val shownSet = shownResultsSet
        if (shownSet == null) results else results.filter { it !in shownSet }
    }
    var totalWidth = 1
    for (w in widths) totalWidth += w + 1
    return AlignedTableResult(
        NoteeAlignedTable(pads.build(), totalWidth, hidden, leftOut),
        widths,
        alignments,
        hasUnalignedRow,
        hasTrailingSpaces,
    )
}

private fun isSortedByStart(results: List<NoteeTableResult>): Boolean {
    for (i in 1 until results.size) {
        if (results[i].start < results[i - 1].start) return false
    }
    return true
}

// How the editor shows a formula's result: after it. Fold: an identifier folded, its name shown in
// its place whatever the caret does, its column as wide as what shows
enum class NoteeResultWay(val hidesItsSource: Boolean) { After(false), Fold(true) }

// A formula's result as a table shows it, in the table's offsets: start and end are the formula's
// source, the result drawn at its end. isBefore: drawn before the caret at its end, as for ${…},
// which typing after it does not change
data class NoteeTableResult(val start: Int, val end: Int, val text: String, val isError: Boolean, val isBefore: Boolean, val way: NoteeResultWay)

// Pads gathered in any order, those at one place joined: the results next to the caret, the spaces
// that line them up outside them
internal class NoteePadsBuilder {
    private class Pad(
        var simpleBefore: String = "",
        var simpleAfter: String = "",
        var beforeBuilder: StringBuilder? = null,
        var afterBuilder: StringBuilder? = null,
        var results: ArrayList<IntArray>? = null,
    ) {
        fun addPad(before: String, after: String) {
            if (before.isNotEmpty()) {
                val bb = beforeBuilder
                if (bb != null) {
                    bb.insert(0, before)
                } else if (simpleBefore.isEmpty()) {
                    simpleBefore = before
                } else {
                    beforeBuilder = StringBuilder(before.length + simpleBefore.length).append(before).append(simpleBefore)
                    simpleBefore = ""
                }
                results?.let { list ->
                    for (result in list) if (result[3] == 0) { result[0] += before.length; result[1] += before.length }
                }
            }
            if (after.isNotEmpty()) {
                val ab = afterBuilder
                if (ab != null) {
                    ab.append(after)
                } else if (simpleAfter.isEmpty()) {
                    simpleAfter = after
                } else {
                    afterBuilder = StringBuilder(simpleAfter.length + after.length).append(simpleAfter).append(after)
                    simpleAfter = ""
                }
            }
        }

        fun beforeLength(): Int = beforeBuilder?.length ?: simpleBefore.length

        fun appendBefore(text: String) {
            val bb = beforeBuilder ?: StringBuilder(simpleBefore).also { beforeBuilder = it; simpleBefore = "" }
            bb.append(text)
        }

        fun insertAfterZero(text: String) {
            val ab = afterBuilder ?: StringBuilder(simpleAfter).also { afterBuilder = it; simpleAfter = "" }
            ab.insert(0, text)
        }

        fun toShownPad(at: Int): NoteeShownPad? {
            val before = beforeBuilder?.toString() ?: simpleBefore
            val after = afterBuilder?.toString() ?: simpleAfter
            if (before.isEmpty() && after.isEmpty()) return null
            val res = results
            val marks = if (res == null || res.isEmpty()) emptyList() else {
                res.map { (from, to, isError, isAfter) ->
                    val shift = if (isAfter == 1) before.length else 0
                    NoteePadMark(from + shift, to + shift, isError == 1)
                }.sortedBy { it.from }
            }
            return NoteeShownPad(at, before, after, marks)
        }
    }

    private val pads = HashMap<Int, Pad>()

    fun add(pad: NoteeShownPad) {
        addParts(pad.at, pad.before, pad.after)
    }

    fun addParts(at: Int, before: String, after: String) {
        if (before.isEmpty() && after.isEmpty()) return
        pads.getOrPut(at) { Pad() }.addPad(before, after)
    }

    fun addResult(at: Int, text: String, isError: Boolean, isBefore: Boolean) {
        val joined = pads.getOrPut(at) { Pad() }
        val res = joined.results ?: ArrayList<IntArray>(2).also { joined.results = it }
        if (isBefore) {
            val bLen = joined.beforeLength()
            res += intArrayOf(bLen, bLen + text.length, if (isError) 1 else 0, 0)
            joined.appendBefore(text)
        } else {
            for (result in res) if (result[3] == 1) { result[0] += text.length; result[1] += text.length }
            res += intArrayOf(0, text.length, if (isError) 1 else 0, 1)
            joined.insertAfterZero(text)
        }
    }

    fun build(): List<NoteeShownPad> {
        if (pads.isEmpty()) return emptyList()
        val keys = pads.keys.sorted()
        val out = ArrayList<NoteeShownPad>(keys.size)
        for (at in keys) {
            pads.getValue(at).toShownPad(at)?.let { out += it }
        }
        return out
    }
}

// A line of a table cut into its cells, each between two |
private class AlignedLine(val cells: List<AlignedCell>, val hasTrailingSpaces: Boolean = false)

// A cell from just after its | to just before the next one, in the table's offsets. Its text is
// what is between the space of air on each side, when the note has one there
private class AlignedCell(
    val table: String,
    val start: Int,
    val end: Int,
    val coreStart: Int,
    val coreEnd: Int,
    val coreWidth: Int,
    val isDelimiter: Boolean,
) {
    val hasLeftAir: Boolean get() = coreStart > start
    val hasRightAir: Boolean get() = coreEnd < end

    // The results of the formulas in the cell, and the columns they add to what it shows and to the
    // room it keeps
    var shownResults: ArrayList<NoteeTableResult>? = null
    private var shownExtra = 0
    private var roomExtra = 0

    // The columns the cell shows: its text, its results, a space on each side; a |---| cell as it is
    private val shownWidth: Int get() = if (isDelimiter) coreWidth else coreWidth + shownExtra + 2

    // The columns its column keeps for it
    val roomWidth: Int get() = if (isDelimiter) coreWidth else coreWidth + roomExtra + 2

    // The results whose formula is in the cell's text. One of a width that cannot be told is not shown
    fun takeSingleResult(result: NoteeTableResult, widthOf: NoteeCharacterWidth?): Boolean {
        val resultWidth = noteeDisplayWidth(result.text, widthOf = widthOf) ?: return false
        val sourceWidth = noteeDisplayWidth(table, result.start, result.end, widthOf) ?: return false
        when (result.way) {
            NoteeResultWay.After -> { shownExtra += resultWidth; roomExtra += resultWidth }
            NoteeResultWay.Fold -> { shownExtra += resultWidth - sourceWidth; roomExtra += resultWidth - sourceWidth }
        }
        (shownResults ?: ArrayList<NoteeTableResult>(2).also { shownResults = it }) += result
        return true
    }

    // The spaces that line the cell up: the air the note does not have, and the padding on the side
    // of the column's alignment. Beside a cell's text the caret stays next to it; in an empty cell
    // it stands where the text typed will be
    fun addPadsTo(pads: NoteePadsBuilder, width: Int, alignment: NoteeTableAlignment) {
        val extra = width - shownWidth
        val left = when (alignment) {
            NoteeTableAlignment.Right -> extra
            NoteeTableAlignment.Center -> extra / 2
            else -> 0
        }
        val right = extra - left
        val leftSpaces = spacesOf(left + if (hasLeftAir) 0 else 1)
        val rightSpaces = spacesOf(right + if (hasRightAir) 0 else 1)
        val trailingHiddenStart = shownResults?.lastOrNull()
            ?.takeIf { it.way == NoteeResultWay.Fold && it.text.isEmpty() && it.end == coreEnd }
            ?.start
        val effectiveCoreEnd = trailingHiddenStart ?: coreEnd
        if (coreStart == effectiveCoreEnd) {
            if (leftSpaces.isNotEmpty() || rightSpaces.isNotEmpty()) {
                pads.addParts(coreStart, leftSpaces, rightSpaces)
            }
            return
        }
        if (leftSpaces.isNotEmpty()) pads.addParts(coreStart, leftSpaces, "")
        if (rightSpaces.isNotEmpty()) pads.addParts(effectiveCoreEnd, "", rightSpaces)
    }

    // A |---| cell's dashes stretched to the column's width, inside its colons, after its last dash.
    // The caret there stands after them
    fun addDashPadTo(pads: NoteePadsBuilder, width: Int) {
        if (width <= coreWidth) return
        var index = start
        while (index < end && table[index].isNoteeSpace()) index++
        if (index < end && table[index] == ':') index++
        while (index < end && table[index].isNoteeDash()) index++
        pads.addParts(index, dashesOf(width - coreWidth), "")
    }
}

// The cells of the line from start to end in the table, when it can be lined up: a | at its start
// and one at its end, spaces after it allowed, and characters whose width is known
private fun alignedLineOf(table: String, start: Int, end: Int, isDelimiter: Boolean, widthOf: NoteeCharacterWidth?): AlignedLine? {
    if (start >= end || table[start] != '|') return null
    val cuts = noteeTableLineCells(table, start, end)
    if (cuts.isEmpty()) return null
    // The parser takes the | at the start and the one at the end as the row's ends, not as cuts
    if (cuts.first().first != 1) return null
    val lineLen = end - start
    val lastEnd = cuts.last().second
    if (lastEnd >= lineLen || table[start + lastEnd] != '|') return null
    var hasTrailingSpaces = false
    for (index in lastEnd + 1 until lineLen) {
        val ch = table[start + index]
        if (!ch.isNoteeSpace() || ch == '\t') return null
        hasTrailingSpaces = true
    }
    val cells = ArrayList<AlignedCell>(cuts.size)
    for ((cellStart, cellEnd) in cuts) {
        val from = start + cellStart
        val to = start + cellEnd
        if (isDelimiter) {
            val width = noteeDisplayWidth(table, from, to, widthOf) ?: return null
            cells += AlignedCell(table, from, to, from, to, width, isDelimiter = true)
        } else {
            val hasLeftAir = from < to && table[from].isAirSpace()
            val hasRightAir = to - 1 >= from + (if (hasLeftAir) 1 else 0) && table[to - 1].isAirSpace()
            val coreStart = if (hasLeftAir) from + 1 else from
            val coreEnd = if (hasRightAir) to - 1 else to
            // An air that is a tab has no width to count on
            if (from < to && (table[from] == '\t' || table[to - 1] == '\t')) return null
            val width = noteeDisplayWidth(table, coreStart, coreEnd, widthOf) ?: return null
            cells += AlignedCell(table, from, to, coreStart, coreEnd, width, isDelimiter = false)
        }
    }
    return AlignedLine(cells, hasTrailingSpaces)
}

// A space of air around a cell's text: a space or a no-break one, one column each
private fun Char.isAirSpace() = this == ' ' || this == '\u00A0'

// ---- WIDTHS ----

// How many columns the text from start to end takes in a monospaced font: a wide character (CJK,
// most emoji) two, a combining mark, a joiner or a variation selector none, an emoji sequence or a
// flag as one emoji. Null when a character's width cannot be told: a tab, a control character, a
// right-to-left script, a script whose letters join into shapes of their own, or the narrow
// no-break space, which the editor's font draws half a column wide.
//
// Those are the widths a monospaced font should give. The editor's font has no glyph for most of the
// wide characters and the emoji, and the system draws them with another font, which on a Mac draws a
// CJK character or an emoji about 1.7 columns wide: no spaces can line that up. Given widthOf, which
// measures a character in the editor's own font, each character beyond ASCII takes the columns it is
// drawn over, and one drawn over a part of a column, an emoji's sequence or a flag has no width
// that can be told
fun noteeDisplayWidth(text: String, start: Int = 0, end: Int = text.length, widthOf: NoteeCharacterWidth? = null): Int? {
    var width = 0
    var index = start
    while (index < end) {
        val c = text[index].code
        if (c in 0x20..0x7E) {
            width++
            index++
        } else break
    }
    if (index == end) return width
    var isAfterEmoji = false // the last character drawn was an emoji, which a joiner or a tone joins
    var isJoining = false // a zero width joiner came after an emoji
    var isFlagOpen = false // a regional indicator waits for the second one of its flag
    var lastWidth = if (index > start) 1 else 0 // the width of the last character that took some
    var lastCode = if (index > start) text[index - 1].code else 0
    while (index < end) {
        val char = text[index]
        val code: Int
        if (char.isHighSurrogate() && index + 1 < end && text[index + 1].isLowSurrogate()) {
            code = 0x10000 + ((char.code - 0xD800) shl 10) + (text[index + 1].code - 0xDC00)
            index += 2
        } else {
            code = char.code
            index++
        }
        if (code == 0x200D) {
            isJoining = isAfterEmoji
            if (widthOf != null && isAfterEmoji) return null
            continue
        }
        if (isJoining && isEmojiCode(code)) {
            // Drawn as one with the emoji before it
            isJoining = false
            isAfterEmoji = true
            continue
        }
        isJoining = false
        when {
            code < 0x20 || code in 0x7F..0x9F || code == 0x202F -> return null
            isRightToLeft(code) || isComplexScript(code) -> return null
            // Measured in the editor's font: an emoji's form, its skin tone or a flag cannot be
            widthOf != null && code >= 0x80 && (code in 0xFE00..0xFE0F || code in 0x1F3FB..0x1F3FF || code in 0x1F1E6..0x1F1FF) -> return null
            widthOf != null && code >= 0x80 && !isZeroWidth(code) -> {
                val wide = widthOf.columnsOf(code) ?: return null
                width += wide
                lastWidth = wide
                lastCode = code
                isAfterEmoji = isEmojiCode(code)
                isFlagOpen = false
            }
            code in 0x1F3FB..0x1F3FF && isAfterEmoji -> {} // a skin tone, on the emoji before it
            code in 0xFE00..0xFE0F -> {
                // An emoji's form: a symbol drawn one column wide becomes an emoji of two
                if (code == 0xFE0F && lastWidth == 1 && isEmojiCapable(lastCode)) {
                    width += 1
                    lastWidth = 2
                    isAfterEmoji = true
                }
            }
            isZeroWidth(code) -> {}
            code in 0x1F1E6..0x1F1FF -> {
                if (isFlagOpen) {
                    isFlagOpen = false
                } else {
                    width += 2
                    isFlagOpen = true
                    isAfterEmoji = true
                }
                lastWidth = 2
                lastCode = code
            }
            else -> {
                val wide = isWide(code)
                width += if (wide) 2 else 1
                lastWidth = if (wide) 2 else 1
                lastCode = code
                isAfterEmoji = isEmojiCode(code)
                isFlagOpen = false
            }
        }
    }
    return width
}

// Hebrew, Arabic and the scripts written right to left: the line would be reordered on the screen
private fun isRightToLeft(code: Int) =
    code in 0x0590..0x08FF || code in 0xFB1D..0xFDFF || code in 0xFE70..0xFEFF || code in 0x10800..0x10FFF ||
        code in 0x1E800..0x1EFFF || code in 0x200E..0x200F || code in 0x202A..0x202E || code in 0x2066..0x2069

// Scripts whose letters and marks join into shapes a monospaced font does not keep to columns
private fun isComplexScript(code: Int) =
    code in 0x0900..0x0DFF || code in 0x0F00..0x109F || code in 0x1780..0x17FF || code in 0x1A00..0x1AAF ||
        code in 0x1B00..0x1BFF || code in 0xA800..0xA95F || code in 0xA980..0xABFF

// A character drawn with no width of its own: a combining mark, a joiner, a soft hyphen, the BOM
private fun isZeroWidth(code: Int): Boolean {
    if (code in 0x0300..0x036F || code in 0x1AB0..0x1AFF || code in 0x1DC0..0x1DFF || code in 0x20D0..0x20FF || code in 0xFE20..0xFE2F) return true
    if (code == 0x00AD || code in 0x200B..0x200F || code in 0x2060..0x2064 || code == 0xFEFF) return true
    if (code in 0xE0000..0xE007F) return true // tags, as in the flags of England or Scotland
    if (code > 0xFFFF) return false
    return when (code.toChar().category) {
        CharCategory.NON_SPACING_MARK, CharCategory.ENCLOSING_MARK, CharCategory.FORMAT -> true
        else -> false
    }
}

// An emoji a joiner can join to the one before it
private fun isEmojiCode(code: Int) =
    code in 0x1F300..0x1FAFF || code in 0x2600..0x27BF || code in 0x2B00..0x2BFF || code in 0x1F000..0x1F2FF

// A symbol that an emoji's form draws as an emoji: the keycaps' digits, # and *, and the symbols
private fun isEmojiCapable(code: Int) =
    code == 0x23 || code == 0x2A || code in 0x30..0x39 || code == 0xA9 || code == 0xAE || code in 0x2000..0x2BFF || code in 0x3030..0x303D || code in 0x3297..0x3299

// The characters drawn two columns wide: the East Asian wide and full-width ones, and the emoji
// drawn as emoji by default
private fun isWide(code: Int): Boolean = when {
    code < 0x1100 -> false
    code <= 0x115F -> true
    code in 0x231A..0x231B || code in 0x2329..0x232A || code in 0x23E9..0x23EC || code == 0x23F0 || code == 0x23F3 -> true
    code in 0x25FD..0x25FE || code in 0x2614..0x2615 || code in 0x2648..0x2653 || code == 0x267F || code == 0x2693 -> true
    code == 0x26A1 || code in 0x26AA..0x26AB || code in 0x26BD..0x26BE || code in 0x26C4..0x26C5 || code == 0x26CE -> true
    code == 0x26D4 || code == 0x26EA || code in 0x26F2..0x26F3 || code == 0x26F5 || code == 0x26FA || code == 0x26FD -> true
    code == 0x2705 || code in 0x270A..0x270B || code == 0x2728 || code == 0x274C || code == 0x274E -> true
    code in 0x2753..0x2755 || code == 0x2757 || code in 0x2795..0x2797 || code == 0x27B0 || code == 0x27BF -> true
    code in 0x2B1B..0x2B1C || code == 0x2B50 || code == 0x2B55 -> true
    code in 0x2E80..0x303E || code in 0x3041..0x33FF || code in 0x3400..0x4DBF || code in 0x4E00..0x9FFF -> true
    code in 0xA000..0xA4CF || code in 0xA960..0xA97F || code in 0xAC00..0xD7A3 || code in 0xF900..0xFAFF -> true
    code in 0xFE10..0xFE19 || code in 0xFE30..0xFE6F || code in 0xFF00..0xFF60 || code in 0xFFE0..0xFFE6 -> true
    code in 0x16FE0..0x16FE4 || code in 0x17000..0x18AFF || code in 0x1B000..0x1B2FF -> true
    code == 0x1F004 || code == 0x1F0CF || code == 0x1F18E || code in 0x1F191..0x1F19A || code in 0x1F200..0x1F2FF -> true
    code in 0x1F300..0x1F64F || code in 0x1F680..0x1F6FF || code in 0x1F7E0..0x1F7FF || code in 0x1F900..0x1F9FF || code in 0x1FA70..0x1FAFF -> true
    code in 0x20000..0x2FFFD || code in 0x30000..0x3FFFD -> true
    else -> false
}

// How many columns of the editor's font a character beyond ASCII is drawn over, null when it is
// drawn over a part of one
fun interface NoteeCharacterWidth {
    fun columnsOf(code: Int): Int?
}

// ---- THE NOTE AS THE EDITOR SHOWS IT ----

// A formula's result the editor shows, in the note's offsets: start and end are its source, the
// result drawn at its end as a table's is (see NoteeTableResult)
data class NoteeShownResult(val start: Int, val end: Int, val text: String, val isError: Boolean, val isBefore: Boolean, val way: NoteeResultWay)

// The note as the editor shows it, null when it shows the note as typed, and the tables wider than
// the editor that it shows cut to its width
class NoteeEditorShown(val shown: NoteeShownText?, val wideTables: List<NoteeWideTable>)

// A table wider than the editor, shown cut to its width: its rank among the note's tables, where its
// lines are in the note, how many columns its widest line takes, how many the editor shows, and the
// first one it shows
class NoteeWideTable(val rank: Int, val start: Int, val end: Int, val width: Int, val columns: Int, val scroll: Int) {
    val maxScroll: Int get() = (width - columns).coerceAtLeast(0)
}

// The note as the editor shows it: its tables lined up, those wider than the editor cut to its width
// at the column each one is scrolled to, and the results of its formulas. Each table is lined up once
// for its own lines and results, so a key typed outside the tables reads the note's lines and
// nothing more, and a key in a table lines up that table alone. maxColumns is the editor's width in
// columns of its font, 0 for tables shown as typed (another font, or Réglages). Used on the main
// thread only
class NoteeTableAligner(private val widthOf: NoteeCharacterWidth? = null) {

    private data class TableKey(val lines: String, val results: List<NoteeTableResult>)

    private data class WindowCacheConfig(
        val widths: List<Int>,
        val alignments: List<NoteeTableAlignment>,
        val scroll: Int,
        val maxColumns: Int,
    )

    private class TableWindowCache(
        var rows: HashMap<String, NoteeRowWindowCacheEntry> = HashMap(),
        var delimRow: Pair<String, NoteeRowWindowCacheEntry>? = null,
    )

    // A table lined up, with what is known of it once: the width of its widest line as shown, and
    // its lines cut at each column it was scrolled to
    private class Lined(
        val aligned: NoteeAlignedTable?,
        val widths: List<Int> = emptyList(),
        val alignments: List<NoteeTableAlignment> = emptyList(),
        initialFullWidth: Int = -1,
    ) {
        var fullWidth = initialFullWidth
        val windows = HashMap<Long, NoteeAlignedTable>()
        private var cachedLines: EditorLines? = null

        fun editorLines(tableLines: String): EditorLines = cachedLines ?: EditorLines(tableLines).also { cachedLines = it }
    }

    // A table of the note, where it is, its results and its lining up
    private class Placed(val rank: Int, val start: Int, val end: Int, val lines: String, val results: List<NoteeTableResult>, val lined: Lined)

    // What a text, a width and results give before the tables are scrolled
    private class Layout(val text: String, val maxColumns: Int, val results: List<NoteeShownResult>, val tables: List<Placed>, val loose: List<NoteeShownResult>)

    private var tables = HashMap<TableKey, Lined>()
    private var rowParseCache = HashMap<String, CachedParsedRow>()
    private var delimParseCache = HashMap<String, CachedParsedRow>()
    private var windowRowCaches = HashMap<WindowCacheConfig, TableWindowCache>()
    private var lastLayout: Layout? = null
    private var lastScrolls: List<Int>? = null
    private var lastShown: NoteeEditorShown? = null

    // How many times a note was shown as typed because its pads did not fit together: never, the
    // tests say
    internal var shownAsTyped = 0
        private set

    // How many tables were lined up, for the tests: a key outside them lines up none again
    var linedUp = 0
        private set

    // The note as the editor shows it, null when nothing is padded, its wide tables at their start
    fun shownOf(text: String, maxColumns: Int): NoteeShownText? = viewOf(text, maxColumns).shown

    fun viewOf(text: String, maxColumns: Int, results: List<NoteeShownResult> = emptyList(), scrollOf: (rank: Int) -> Int = { 0 }): NoteeEditorShown {
        val layout = layoutOf(text, maxColumns, results)
        val wide = ArrayList<NoteeWideTable>()
        val scrolls = ArrayList<Int>()
        for (table in layout.tables) {
            val aligned = table.lined.aligned ?: continue
            if (aligned.width <= maxColumns) continue
            val width = fullWidthOf(table)
            val scroll = scrollOf(table.rank).coerceIn(0, (width - maxColumns).coerceAtLeast(0))
            wide += NoteeWideTable(table.rank, table.start, table.end, width, maxColumns, scroll)
            scrolls += scroll
        }
        lastShown?.let { if (lastLayout === layout && lastScrolls == scrolls) return it }
        val pads = ArrayList<NoteeShownPad>()
        val hidden = ArrayList<NoteeHiddenText>()
        var nextWide = 0
        val nextWindowCaches = HashMap<WindowCacheConfig, TableWindowCache>()
        for (table in layout.tables) {
            val aligned = table.lined.aligned ?: continue
            val shownTable = if (aligned.width <= maxColumns) aligned else {
                val scroll = scrolls[nextWide++]
                val winKey = scroll.toLong() shl 32 or maxColumns.toLong()
                table.lined.windows.getOrPut(winKey) {
                    val cfg = WindowCacheConfig(table.lined.widths, table.lined.alignments, scroll, maxColumns)
                    val prevCache = windowRowCaches[cfg]
                    val tableLines = table.lined.editorLines(table.lines)
                    if (prevCache != null || table.lined.windows.isEmpty()) {
                        val nextRows = HashMap<String, NoteeRowWindowCacheEntry>()
                        var nextDelim: Pair<String, NoteeRowWindowCacheEntry>? = null
                        val windowed = noteeWindowOfCached(
                            table = table.lines,
                            aligned = aligned,
                            widthOf = widthOf,
                            scroll = scroll,
                            columns = maxColumns,
                            tableResults = table.results,
                            prevRowCache = prevCache?.rows ?: emptyMap(),
                            prevDelimRow = prevCache?.delimRow,
                            nextRowCache = nextRows,
                            onDelimRow = { rowText, entry -> nextDelim = rowText to entry },
                            lines = tableLines,
                        )
                        nextWindowCaches[cfg] = TableWindowCache(nextRows, nextDelim)
                        windowed
                    } else {
                        noteeWindowOf(table.lines, aligned, widthOf, scroll, maxColumns, lines = tableLines)
                    }
                }
            }
            for (pad in shownTable.pads) pads += NoteeShownPad(table.start + pad.at, pad.before, pad.after, pad.marks)
            for (cut in shownTable.hidden) hidden += NoteeHiddenText(table.start + cut.from, table.start + cut.to, table.start + cut.landsAt)
        }
        if (nextWindowCaches.isNotEmpty()) {
            // Retain active configs and replace stale entries to keep cache bounded
            for ((cfg, cache) in nextWindowCaches) windowRowCaches[cfg] = cache
            if (windowRowCaches.size > 16) {
                windowRowCaches.keys.retainAll(nextWindowCaches.keys)
            }
        }
        // Virtual alignment for indented key: value lines inside ```map blocks (in monospace mode)
        if (maxColumns > 0 && "```" in text) {
            val existingAt = pads.mapTo(HashSet()) { it.at }
            for (pad in noteeMapKeyPadsOf(text)) {
                if (pad.at !in existingAt) {
                    pads += pad
                    existingAt += pad.at
                }
            }
            pads.sortBy { it.at }
        }
        // The results outside the tables lined up, after their formula, and the names of the folds
        if (layout.loose.isNotEmpty()) {
            val loose = NoteePadsBuilder()
            for (result in layout.loose) {
                if (result.way.hidesItsSource) hidden += NoteeHiddenText(result.start, result.end, landsAt = result.end)
                loose.addResult(result.end, result.text, result.isError, result.isBefore)
            }
            pads += loose.build()
            pads.sortBy { it.at }
            hidden.sortBy { it.from }
        }
        // The editor is where the note is typed: pads or hidden texts that do not fit together must
        // never close the app. The note then shows as typed, and the tests count it
        val view = try {
            NoteeEditorShown(if (pads.isEmpty() && hidden.isEmpty()) null else NoteeShownText(text, pads, hidden), wide)
        } catch (e: IllegalArgumentException) {
            shownAsTyped++
            NoteeEditorShown(null, emptyList())
        }
        return view.also {
            lastScrolls = scrolls
            lastShown = it
        }
    }

    // The column the caret at this offset is drawn at, in a line of a table the editor shows cut to
    // its width, and that table's rank; null when the offset is in no such table
    fun columnOf(text: String, maxColumns: Int, results: List<NoteeShownResult>, offset: Int): Pair<Int, Int>? {
        val layout = layoutOf(text, maxColumns, results)
        val table = layout.tables.firstOrNull { offset >= it.start && offset <= it.end } ?: return null
        val aligned = table.lined.aligned ?: return null
        if (aligned.width <= maxColumns) return null
        return table.rank to noteeColumnAt(table.lines, aligned, widthOf, offset - table.start)
    }

    private fun fullWidthOf(table: Placed): Int {
        val lined = table.lined
        if (lined.fullWidth < 0) lined.fullWidth = maxOf(lined.aligned!!.width, noteeWidestLine(table.lines, lined.aligned, widthOf))
        return lined.fullWidth
    }

    private fun layoutOf(text: String, maxColumns: Int, results: List<NoteeShownResult>): Layout {
        lastLayout?.let { if (it.text === text && it.maxColumns == maxColumns && it.results === results) return it }
        val known = HashMap<TableKey, Lined>()
        val nextRowCache = HashMap<String, CachedParsedRow>()
        val nextDelimCache = HashMap<String, CachedParsedRow>()
        val placed = ArrayList<Placed>()
        val inTables = HashSet<NoteeShownResult>()
        if (maxColumns > 0) {
            var next = 0
            noteeEditorTablesOf(text).forEachIndexed { rank, table ->
                while (next < results.size && results[next].start < table.start) next++
                val tableResults = ArrayList<NoteeTableResult>()
                var index = next
                while (index < results.size && results[index].end <= table.end) {
                    val result = results[index++]
                    tableResults += NoteeTableResult(result.start - table.start, result.end - table.start, result.text, result.isError, result.isBefore, result.way)
                }
                val lines = text.substring(table.start, table.end)
                val key = TableKey(lines, tableResults)
                val lined = known[key] ?: tables[key] ?: run {
                    val meta = noteeAlignedTableWithMetaOf(
                        lines, widthOf, tableResults,
                        rowParseCache, delimParseCache,
                        nextRowCache, nextDelimCache,
                    )
                    linedUp++
                    if (meta == null) Lined(null)
                    else {
                        val knownFullWidth = if (!meta.hasUnalignedRow && !meta.hasTrailingSpaces && meta.aligned.leftOut.isEmpty()) meta.aligned.width else -1
                        Lined(meta.aligned, meta.widths.toList(), meta.alignments, knownFullWidth)
                    }
                }
                known[key] = lined
                placed += Placed(rank, table.start, table.end, lines, tableResults, lined)
                // A result shown by its table; one it could not show is shown as outside it. Not in a
                // table cut to the width: what such a table leaves out (a row with a tab or an emoji,
                // shown as typed) is cut with the row, and a result or a name put there by the note's
                // offsets would stand inside what the cut hides. That row shows its text alone
                lined.aligned?.let { aligned ->
                    val isCut = aligned.width > maxColumns
                    for (at in next until index) {
                        val result = results[at]
                        val inTable = tableResults[at - next]
                        if (isCut || inTable !in aligned.leftOut) inTables += result
                    }
                }
                next = index
            }
        }
        tables = known
        if (nextRowCache.isNotEmpty()) rowParseCache = nextRowCache
        if (nextDelimCache.isNotEmpty()) delimParseCache = nextDelimCache
        val loose = if (inTables.isEmpty()) results else results.filter { it !in inTables }
        return Layout(text, maxColumns, results, placed, loose).also {
            lastLayout = it
            lastShown = null
        }
    }
}

// Virtually aligns indented YAML key: value lines inside closed ```map blocks so values line up
// vertically in the monospace editor without adding spaces to the saved note text.
private fun noteeMapKeyPadsOf(text: String): List<NoteeShownPad> {
    val lines = EditorLines(text)
    val pads = ArrayList<NoteeShownPad>()
    var line = 0
    while (line < lines.count) {
        val fence = lines.fenceLength(line)
        if (fence > 0 && lines.longestCloserBelow(line) >= fence) {
            var closing = line + 1
            while (lines.closerLength(closing) < fence) closing++
            val header = text.substring(lines.start(line) + fence, lines.end(line)).trimStart { it == ' ' || it == '\t' }
            val lang = header.takeWhile { it != ' ' && it != '\t' && it != '\r' }
            if (noteeMapKindOf(lang) != null) {
                // Collect indented key: lines in this map fence and align their value column
                val entries = ArrayList<Pair<Int, Int>>() // (offset after colon+1 space, key length)
                var maxKeyLen = 0
                for (b in line + 1 until closing) {
                    val s = lines.start(b)
                    val e = lines.end(b)
                    if (s >= e) continue
                    val raw = text.substring(s, e)
                    if (!isMapIndentedLine(raw)) continue
                    var p = s
                    while (p < e && (text[p] == ' ' || text[p] == '\t')) p++
                    val colon = text.indexOf(':', p)
                    if (colon !in (p + 1) until e) continue
                    val key = text.substring(p, colon).trim().lowercase()
                    if (key !in NOTEE_MAP_YAML_KEYS) continue
                    val keyLen = colon - p
                    if (keyLen > maxKeyLen) maxKeyLen = keyLen
                    val padAt = if (colon + 1 < e && text[colon + 1] == ' ') colon + 2 else colon + 1
                    entries += padAt to keyLen
                }
                if (entries.size >= 2) {
                    for ((padAt, keyLen) in entries) {
                        val extra = maxKeyLen - keyLen
                        if (extra > 0) {
                            pads += NoteeShownPad(at = padAt, before = "", after = " ".repeat(extra))
                        }
                    }
                }
            }
            line = closing + 1
        } else {
            line++
        }
    }
    return pads
}
