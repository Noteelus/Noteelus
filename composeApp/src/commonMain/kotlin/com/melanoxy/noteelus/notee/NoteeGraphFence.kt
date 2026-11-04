package com.melanoxy.noteelus.notee

// A ```graph, ```graph-line or ```graph-bar fence, as M1 reads it: the title on its fence line, then
// an x: line and a y: line per series, each holding a literal list, as [8, 12, 16] or ["lun", "mar"].
// Formulas in these lines come with M4. Bars and ```graph-pie come with M5: until then a bar graph is
// drawn as a line, and a ```graph-pie fence is a code block

// The kind of graph a fence draws, from its language: graph alone is a line graph. null for any other
// fence
fun noteeGraphKindOf(language: String): String? = when (language) {
    "graph", "graph-line" -> "line"
    "graph-bar" -> "bar"
    else -> null
}

// The title of a graph: what follows its fence word, without the {settings} that may end it. A {…}
// that holds no settings, as {2026}, is part of the title. A graph has no setting yet
fun noteeGraphTitleOf(fenceTitle: String): String {
    val open = fenceTitle.lastIndexOf('{')
    val hasSettings = open >= 0 && fenceTitle.endsWith('}') && isNoteeSettings(fenceTitle.substring(open + 1, fenceTitle.length - 1))
    return if (hasSettings) fenceTitle.substring(0, open).trimNoteeSpaces() else fenceTitle
}

// What the x: and y: lines of a graph draw
data class NoteeGraphLines(
    // The x of each point: the numbers of the x: line, or 0, 1, 2… when it holds a string
    val xValues: List<Double>,
    // The label of each point when the x: line holds a string: a string as written between its
    // quotes, a number as typed with a decimal comma. null when the x: line holds numbers only
    val xLabels: List<String>?,
    // The numbers of each y: line, up to as many as x has. null for a line that cannot be drawn: its
    // chip says why, or the one of the x: line
    val series: List<List<Double>?>,
    val chips: List<NoteeGraphChip>,
)

// Why a line of a graph is not drawn, with what the chip names
data class NoteeGraphChip(val kind: NoteeGraphChipKind, val args: List<String> = emptyList())

enum class NoteeGraphChipKind {
    DecimalComma, // a , between two digits, as in [8,12]: the number before it, the digits after it
    UnclosedList, // a [ that its line never closes
    NotANumber, // a string in a y: line: the string
    ListExpected, // anything but a literal list, as a formula until M4
    DifferentLengths, // a y: line of another length than the x: line: their two lengths
    SecondXLine, // an x: line after the first one, the one that is drawn
    OtherLine, // a line that is no x: or y: line: the line
    NoXLine,
    NoYLine,
}

// The lines of a graph, the body of its fence. Each line that cannot be drawn gets a chip, in the
// order of the lines, then each y: line of another length than x, then the lines that are missing.
// Blank lines are left out
fun readNoteeGraph(body: String): NoteeGraphLines {
    val chips = mutableListOf<NoteeGraphChip>()
    var hasXLine = false
    var x: List<ListItem>? = null
    val ys = mutableListOf<List<Double>?>()

    body.lines().forEach { typed ->
        val line = typed.trimNoteeSpaces()
        if (line.isEmpty()) return@forEach
        // x: or y:, in any case, with spaces before the : or not
        val axis = line[0].lowercaseChar()
        val colon = line.indexAfterNoteeSpaces(1)
        if ((axis != 'x' && axis != 'y') || line.getOrNull(colon) != ':') {
            chips += NoteeGraphChip(NoteeGraphChipKind.OtherLine, listOf(line))
            return@forEach
        }
        val list = line.substring(colon + 1).trimNoteeSpaces()
        when {
            axis == 'y' -> ys += readList(list, chips)?.let { numbersOf(it, chips) }
            hasXLine -> chips += NoteeGraphChip(NoteeGraphChipKind.SecondXLine)
            else -> {
                hasXLine = true
                x = readList(list, chips)
            }
        }
    }

    val xItems = x
    // Paired with x by rank: the points past the end of the shorter list are not drawn
    val series = ys.map { y ->
        if (xItems == null || y == null) return@map null
        if (y.size != xItems.size) chips += NoteeGraphChip(NoteeGraphChipKind.DifferentLengths, listOf("${xItems.size}", "${y.size}"))
        y.take(xItems.size)
    }
    if (!hasXLine) chips += NoteeGraphChip(NoteeGraphChipKind.NoXLine)
    if (ys.isEmpty()) chips += NoteeGraphChip(NoteeGraphChipKind.NoYLine)

    val isANumberAxis = xItems.orEmpty().all { it.number != null }
    return NoteeGraphLines(
        xValues = xItems.orEmpty().mapIndexed { index, item -> if (isANumberAxis) item.number ?: 0.0 else index.toDouble() },
        xLabels = xItems?.takeUnless { isANumberAxis }?.map { it.label },
        series = series,
        chips = chips,
    )
}

// An item of a literal list: as it is written under a graph, and its number when it is one
private class ListItem(val label: String, val number: Double?)

// The numbers of a y: line, or null with its chip when it holds a string
private fun numbersOf(items: List<ListItem>, chips: MutableList<NoteeGraphChip>): List<Double>? {
    val string = items.firstOrNull { it.number == null }
    if (string != null) {
        chips += NoteeGraphChip(NoteeGraphChipKind.NotANumber, listOf(string.label))
        return null
    }
    return items.mapNotNull { it.number }
}

// The items of a literal list, as a formula writes it: [, the items between commas, then ]. An item
// is a number, as 12 or -1.5, or a string. null, with the chip that says why, for anything else
private fun readList(list: String, chips: MutableList<NoteeGraphChip>): List<ListItem>? {
    fun chip(kind: NoteeGraphChipKind, vararg args: String): List<ListItem>? {
        chips += NoteeGraphChip(kind, args.toList())
        return null
    }
    if (list.firstOrNull() != '[') return chip(NoteeGraphChipKind.ListExpected)

    val items = mutableListOf<ListItem>()
    var index = list.indexAfterNoteeSpaces(1)
    // [] holds no item
    var closing = if (list.getOrNull(index) == ']') index else -1
    while (closing < 0) {
        if (index == list.length) return chip(NoteeGraphChipKind.UnclosedList)
        val end: Int
        if (list[index] in OPENING_QUOTES) {
            val (string, stringEnd) = readString(list, index) ?: return chip(NoteeGraphChipKind.UnclosedList)
            items += ListItem(string, null)
            end = stringEnd
        } else {
            end = numberEnd(list, index) ?: return chip(NoteeGraphChipKind.ListExpected)
            val number = list.substring(index, end)
            items += ListItem(number.replace('.', ','), number.toDouble())
        }

        val after = list.indexAfterNoteeSpaces(end)
        when (list.getOrNull(after)) {
            null -> return chip(NoteeGraphChipKind.UnclosedList)
            ']' -> closing = after
            ',' -> {
                // 8,12 is a decimal comma, or two numbers without a space: neither is read
                if (after == end && list.isDigitAt(end - 1) && list.isDigitAt(after + 1)) {
                    val digits = list.substring(after + 1).takeWhile { it in '0'..'9' }
                    return chip(NoteeGraphChipKind.DecimalComma, list.substring(index, end), digits)
                }
                index = list.indexAfterNoteeSpaces(after + 1)
            }
            else -> return chip(NoteeGraphChipKind.ListExpected)
        }
    }
    // Nothing goes after the list until formulas come with M4
    return if (list.indexAfterNoteeSpaces(closing + 1) == list.length) items else chip(NoteeGraphChipKind.ListExpected)
}

// Where the number that starts at start ends: a - or not, digits, then a point and digits or not, as
// 12 or -1.5. null when no number starts there
private fun numberEnd(list: String, start: Int): Int? {
    var index = if (list[start] == '-') start + 1 else start
    val digits = index
    while (list.isDigitAt(index)) index++
    if (index == digits) return null
    if (list.getOrNull(index) == '.' && list.isDigitAt(index + 1)) {
        index++
        while (list.isDigitAt(index)) index++
    }
    return index
}

private fun String.isDigitAt(index: Int) = getOrNull(index)?.let { it in '0'..'9' } == true

// ", “ and ” open and close one kind of string, in any order, « and » another
private const val OPENING_QUOTES = "\"“”«"

// What the string that starts at start holds, and where it ends, just after its closing quote. A \
// before a closing quote of its kind or before a \ is an escape, any other \ is a \. The spaces just
// inside « » are left out. null when its line never closes it
private fun readString(text: String, start: Int): Pair<String, Int>? {
    val closing = if (text[start] == '«') "»" else "\"“”"
    val string = StringBuilder()
    var index = start + 1
    while (index < text.length) {
        val char = text[index]
        when {
            char in closing -> {
                val held = if (text[start] == '«') string.toString().trimNoteeSpaces() else string.toString()
                return held to index + 1
            }
            char == '\\' && index + 1 < text.length && (text[index + 1] in closing || text[index + 1] == '\\') -> {
                string.append(text[index + 1])
                index++
            }
            else -> string.append(char)
        }
        index++
    }
    return null
}

// Whether text is settings, as the braces of {height=200 hidden} hold them: names apart, each alone
// or with = and a value. A name is letters, digits and _, and starts with no digit. A value is strings
// and characters that are no space, no quote, no brace and no `, and starts with no =. #word and
// .word are kept for later
private fun isNoteeSettings(text: String): Boolean {
    var index = text.indexAfterNoteeSpaces(0)
    while (index < text.length) {
        if (text[index] == '#' || text[index] == '.') {
            while (index < text.length && !text[index].isNoteeSpace()) index++
        } else {
            if (!text[index].isLetter() && text[index] != '_') return false
            while (index < text.length && (text[index].isLetter() || text[index] in '0'..'9' || text[index] == '_')) index++
            val equals = text.indexAfterNoteeSpaces(index)
            if (text.getOrNull(equals) == '=') {
                index = text.indexAfterNoteeSpaces(equals + 1)
                if (text.getOrNull(index) == '=') return false
                while (index < text.length && !text[index].isNoteeSpace()) {
                    index = when (text[index]) {
                        in OPENING_QUOTES -> readString(text, index)?.second ?: return false
                        '»', '{', '}', '`' -> return false
                        else -> index + 1
                    }
                }
            }
            if (index < text.length && !text[index].isNoteeSpace()) return false
        }
        index = text.indexAfterNoteeSpaces(index)
    }
    return true
}

private fun String.indexAfterNoteeSpaces(from: Int): Int {
    var index = from
    while (index < length && this[index].isNoteeSpace()) index++
    return index
}
