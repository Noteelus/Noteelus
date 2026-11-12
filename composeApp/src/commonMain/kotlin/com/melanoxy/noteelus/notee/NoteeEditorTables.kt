package com.melanoxy.noteelus.notee

// The raw editor shows a note's tables with their columns lined up: the same text, with spaces and
// dashes on the screen that the note does not hold. Pure functions of the text: nothing here writes
// to the note. The editor's font is monospaced, so a column is a number of characters, a wide one
// (CJK, most emoji) counting two and a combining mark none

// ---- WHAT THE EDITOR SHOWS ----

// Text the editor shows at a point of the note that the note does not hold. The caret at that point
// is drawn between before and after, so that it stays beside the cell's own text
class NoteeShownPad(val at: Int, val before: String, val after: String) {
    val length: Int get() = before.length + after.length
}

// A table lined up: its pads in the table's own offsets, and how many columns its widest line
// takes with them
class NoteeAlignedTable(val pads: List<NoteeShownPad>, val width: Int)

// The lines of a table the editor may line up: from the start of its header line to the end of
// its last row, the line end left out
data class NoteeEditorTable(val start: Int, val end: Int)

// The note as the editor shows it, its pads in, and the way between the note's offsets and the
// shown text's. Every offset of the note has one place in the shown text; every place in a pad
// goes back to the point of the note it stands at, so a click on a pad puts the caret there
class NoteeShownText(val note: String, pads: List<NoteeShownPad>) {
    private val count = pads.size
    private val at = IntArray(count) { pads[it].at }
    private val beforeLength = IntArray(count) { pads[it].before.length }
    private val padLength = IntArray(count) { pads[it].length }
    // The length of the pads before pad i, and where pad i starts in the shown text
    private val padsBefore = IntArray(count + 1)
    private val shownStart = IntArray(count)

    val text: String

    init {
        val shown = StringBuilder(note.length + pads.sumOf { it.length })
        var from = 0
        pads.forEachIndexed { index, pad ->
            require(pad.at >= from && pad.at <= note.length && (index == 0 || pad.at > pads[index - 1].at)) { "pads out of order" }
            shown.append(note, from, pad.at)
            shownStart[index] = shown.length
            shown.append(pad.before).append(pad.after)
            padsBefore[index + 1] = padsBefore[index] + pad.length
            from = pad.at
        }
        shown.append(note, from, note.length)
        text = shown.toString()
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

    // Where the caret at this offset of the note is drawn: between the two parts of a pad there
    fun toShown(offset: Int): Int {
        val pad = padFrom(offset)
        val shifted = offset + padsBefore[pad]
        return if (pad < count && at[pad] == offset) shifted + beforeLength[pad] else shifted
    }

    // The offset of the note a place of the shown text stands for: inside a pad or at either of its
    // ends, the point the pad is at
    fun toNote(shown: Int): Int {
        // The last pad that starts at or before this place
        var low = 0
        var high = count
        while (low < high) {
            val middle = (low + high) ushr 1
            if (shownStart[middle] <= shown) low = middle + 1 else high = middle
        }
        val pad = low - 1
        if (pad < 0) return shown
        if (shown <= shownStart[pad] + padLength[pad]) return at[pad]
        return shown - padsBefore[pad + 1]
    }

    // The start and the end of a colour or a mark of the note in the shown text: a pad at either
    // end stays out of it, one inside it takes it
    fun startToShown(offset: Int): Int {
        val pad = padFrom(offset)
        val shifted = offset + padsBefore[pad]
        return if (pad < count && at[pad] == offset) shifted + padLength[pad] else shifted
    }

    fun endToShown(offset: Int): Int = offset + padsBefore[padFrom(offset)]

    // Whether a pad stands at this point of the note
    fun hasPadAt(offset: Int): Boolean {
        val pad = padFrom(offset)
        return pad < count && at[pad] == offset
    }

    val padCount: Int get() = count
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
            val isInDoubt = after < lines.count && noteeTableLineCells(lines.lineText(after)).isNotEmpty()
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
private class EditorLines(val text: String) {
    private val starts: IntArray
    private val ends: IntArray

    init {
        val startList = ArrayList<Int>()
        val endList = ArrayList<Int>()
        var start = if (text.startsWith('\uFEFF')) 1 else 0
        var index = start
        while (index < text.length) {
            val char = text[index]
            if (char == '\n' || char == '\r') {
                startList += start
                endList += index
                index += if (char == '\r' && text.getOrNull(index + 1) == '\n') 2 else 1
                start = index
            } else {
                index++
            }
        }
        startList += start
        endList += text.length
        starts = startList.toIntArray()
        ends = endList.toIntArray()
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
        val cells = noteeTableLineCells(lineText(line))
        if (cells.isEmpty()) return false
        val delimiter = lineText(line + 1)
        val delimiters = noteeTableLineCells(delimiter)
        return delimiters.size == cells.size && delimiters.all { (start, end) -> isNoteeDelimiterCell(delimiter, start, end) }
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
// see noteeDisplayWidth
fun noteeAlignedTableOf(table: String, widthOf: NoteeCharacterWidth? = null): NoteeAlignedTable? {
    // A \r alone ends a line for the parser, maybe not on the screen
    for (index in table.indices) if (table[index] == '\r' && table.getOrNull(index + 1) != '\n') return null
    val lines = EditorLines(table)
    if (lines.count < 2) return null
    val header = alignedLineOf(table, lines.start(0), lines.end(0), isDelimiter = false, widthOf) ?: return null
    val delimiter = alignedLineOf(table, lines.start(1), lines.end(1), isDelimiter = true, widthOf) ?: return null
    val columns = header.cells.size
    if (delimiter.cells.size != columns) return null
    val rows = (2 until lines.count).map { line ->
        alignedLineOf(table, lines.start(line), lines.end(line), isDelimiter = false, widthOf)?.takeIf { it.cells.size <= columns }
    }
    val aligned = listOf(header, delimiter) + rows.filterNotNull()

    // Each column as wide as its widest cell, a space on each side of a cell's text
    val widths = IntArray(columns)
    for (line in aligned) line.cells.forEachIndexed { column, cell -> widths[column] = maxOf(widths[column], cell.width) }
    val alignments = delimiter.cells.map { cell ->
        val mark = table.substring(cell.start, cell.end).trim { it.isNoteeSpace() }
        when {
            mark.length > 1 && mark.startsWith(':') && mark.endsWith(':') -> NoteeTableAlignment.Center
            mark.endsWith(':') -> NoteeTableAlignment.Right
            else -> NoteeTableAlignment.Left
        }
    }

    val pads = mutableListOf<NoteeShownPad>()
    for (line in aligned) {
        line.cells.forEachIndexed { column, cell ->
            if (line === delimiter) cell.dashPad(widths[column])?.let { pads += it }
            else pads += cell.pads(widths[column], alignments[column])
        }
    }
    pads.sortBy { it.at }
    return NoteeAlignedTable(pads, 1 + widths.sumOf { it + 1 })
}

// A line of a table cut into its cells, each between two |
private class AlignedLine(val cells: List<AlignedCell>)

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

    // The columns the cell takes at least: its text and a space on each side, or a |---| cell as it is
    val width: Int get() = if (isDelimiter) coreWidth else coreWidth + 2

    // The spaces that line the cell up: the air the note does not have, and the padding on the side
    // of the column's alignment. Beside a cell's text the caret stays next to it; in an empty cell
    // it stands where the text typed will be
    fun pads(width: Int, alignment: NoteeTableAlignment): List<NoteeShownPad> {
        val extra = width - coreWidth - 2
        val left = when (alignment) {
            NoteeTableAlignment.Right -> extra
            NoteeTableAlignment.Center -> extra / 2
            else -> 0
        }
        val right = extra - left
        val leftSpaces = " ".repeat(left + if (hasLeftAir) 0 else 1)
        val rightSpaces = " ".repeat(right + if (hasRightAir) 0 else 1)
        if (coreStart == coreEnd) {
            return if (leftSpaces.isEmpty() && rightSpaces.isEmpty()) emptyList() else listOf(NoteeShownPad(coreStart, leftSpaces, rightSpaces))
        }
        return listOfNotNull(
            NoteeShownPad(coreStart, leftSpaces, "").takeIf { leftSpaces.isNotEmpty() },
            NoteeShownPad(coreEnd, "", rightSpaces).takeIf { rightSpaces.isNotEmpty() },
        )
    }

    // A |---| cell's dashes stretched to the column's width, inside its colons, after its last dash.
    // The caret there stands after them
    fun dashPad(width: Int): NoteeShownPad? {
        if (width <= coreWidth) return null
        var index = start
        while (index < end && table[index].isNoteeSpace()) index++
        if (index < end && table[index] == ':') index++
        while (index < end && table[index].isNoteeDash()) index++
        return NoteeShownPad(index, "-".repeat(width - coreWidth), "")
    }
}

// The cells of the line from start to end in the table, when it can be lined up: a | at its start
// and one at its end, spaces after it allowed, and characters whose width is known
private fun alignedLineOf(table: String, start: Int, end: Int, isDelimiter: Boolean, widthOf: NoteeCharacterWidth?): AlignedLine? {
    if (start >= end || table[start] != '|') return null
    val line = table.substring(start, end)
    val cuts = noteeTableLineCells(line)
    if (cuts.isEmpty()) return null
    // The parser takes the | at the start and the one at the end as the row's ends, not as cuts
    if (cuts.first().first != 1) return null
    val lastEnd = cuts.last().second
    if (lastEnd >= line.length || line[lastEnd] != '|') return null
    for (index in lastEnd + 1 until line.length) if (!line[index].isNoteeSpace() || line[index] == '\t') return null
    val cells = cuts.map { (cellStart, cellEnd) ->
        val from = start + cellStart
        val to = start + cellEnd
        if (isDelimiter) {
            val width = noteeDisplayWidth(table, from, to, widthOf) ?: return null
            AlignedCell(table, from, to, from, to, width, isDelimiter = true)
        } else {
            val hasLeftAir = from < to && table[from].isAirSpace()
            val hasRightAir = to - 1 >= from + (if (hasLeftAir) 1 else 0) && table[to - 1].isAirSpace()
            val coreStart = if (hasLeftAir) from + 1 else from
            val coreEnd = if (hasRightAir) to - 1 else to
            // An air that is a tab has no width to count on
            if (from < to && (table[from] == '\t' || table[to - 1] == '\t')) return null
            val width = noteeDisplayWidth(table, coreStart, coreEnd, widthOf) ?: return null
            AlignedCell(table, from, to, coreStart, coreEnd, width, isDelimiter = false)
        }
    }
    return AlignedLine(cells)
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
    var isAfterEmoji = false // the last character drawn was an emoji, which a joiner or a tone joins
    var isJoining = false // a zero width joiner came after an emoji
    var isFlagOpen = false // a regional indicator waits for the second one of its flag
    var lastWidth = 0 // the width of the last character that took some
    var lastCode = 0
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

// ---- THE TABLES OF THE NOTE THE EDITOR HOLDS ----

// The note as the editor shows it, its tables lined up: each table is lined up once for its own
// lines, so a key typed outside the tables reads the note's lines and nothing more, and a key in a
// table lines up that table alone. Null when nothing is padded. maxColumns is the editor's width:
// a table wider than that once lined up is shown as it is. Used on the main thread only
class NoteeTableAligner(private val widthOf: NoteeCharacterWidth? = null) {
    private var tables = HashMap<String, NoteeAlignedTable?>()
    private var lastText: String? = null
    private var lastColumns = -1
    private var lastShown: NoteeShownText? = null

    // How many tables were lined up, for the tests: a key outside them lines up none again
    internal var linedUp = 0
        private set

    fun shownOf(text: String, maxColumns: Int): NoteeShownText? {
        if (text === lastText && maxColumns == lastColumns) return lastShown
        val known = HashMap<String, NoteeAlignedTable?>()
        val pads = ArrayList<NoteeShownPad>()
        for (table in noteeEditorTablesOf(text)) {
            val lines = text.substring(table.start, table.end)
            val aligned = when {
                lines in known -> known[lines]
                lines in tables -> tables[lines]
                else -> noteeAlignedTableOf(lines, widthOf).also { linedUp++ }
            }
            known[lines] = aligned
            if (aligned != null && aligned.width <= maxColumns) {
                for (pad in aligned.pads) pads += NoteeShownPad(table.start + pad.at, pad.before, pad.after)
            }
        }
        tables = known
        lastText = text
        lastColumns = maxColumns
        lastShown = if (pads.isEmpty()) null else NoteeShownText(text, pads)
        return lastShown
    }
}
