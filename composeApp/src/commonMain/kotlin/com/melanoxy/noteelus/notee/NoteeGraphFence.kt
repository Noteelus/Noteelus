package com.melanoxy.noteelus.notee

// A ```graph, ```graph-line, ```graph-bar or ```graph-pie fence: the title on its fence line, then
// an x: line and a y: line per series, each holding a literal list, as [8, 12, 16] or ["lun", "mar"].
// Formulas in these lines come with M4

// The kind of graph a fence draws, from its language: graph alone is a line graph. null for any other
// fence
fun noteeGraphKindOf(language: String): String? = when (language) {
    "graph", "graph-line" -> "line"
    "graph-bar" -> "bar"
    "graph-pie" -> "pie"
    else -> null
}

// The title of a graph: what follows its fence word, without the {settings} that may end it, read as
// the attributes of a directive. A {…} that holds no settings, as {2026}, is part of the title. A
// graph has no setting yet
fun noteeGraphTitleOf(fenceTitle: String): String = fenceTitle.withoutNoteeSettings()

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
    NegativeSlice, // a negative number in the y: line of a pie, which gets no slice: the number
    NoSlice, // a pie whose numbers add up to 0 or less: nothing to draw
}

// The lines of a graph of this kind (line, bar or pie), the body of its fence. Only a line graph
// can have a number axis: the items of a bar or a pie are always labels. A pie needs no x: line, and
// draws its first y: line. Each line that cannot be drawn gets a chip, in the
// order of the lines, then each y: line of another length than x, then the lines that are missing.
// Blank lines are left out
fun readNoteeGraph(body: String, kind: String = "line"): NoteeGraphLines {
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
        if (y == null) return@map null
        // A pie without an x: line has a slice for each number
        if (xItems == null) return@map y.takeIf { kind == "pie" }
        if (y.size != xItems.size) chips += NoteeGraphChip(NoteeGraphChipKind.DifferentLengths, listOf("${xItems.size}", "${y.size}"))
        y.take(xItems.size)
    }
    if (kind == "pie") series.firstOrNull()?.let { chips += pieChips(it) }
    if (!hasXLine && kind != "pie") chips += NoteeGraphChip(NoteeGraphChipKind.NoXLine)
    if (ys.isEmpty()) chips += NoteeGraphChip(NoteeGraphChipKind.NoYLine)

    val isANumberAxis = kind == "line" && xItems.orEmpty().all { it.number != null }
    return NoteeGraphLines(
        xValues = xItems.orEmpty().mapIndexed { index, item -> if (isANumberAxis) item.number ?: 0.0 else index.toDouble() },
        xLabels = xItems?.takeUnless { isANumberAxis }?.map { it.label },
        series = series,
        chips = chips,
    )
}

// Why the numbers of a pie cannot all be slices: a chip for the first negative one, which gets no
// slice, and one when what is left adds up to 0 or to more than a Double holds
private fun pieChips(numbers: List<Double>): List<NoteeGraphChip> {
    val chips = mutableListOf<NoteeGraphChip>()
    numbers.firstOrNull { it < 0 }?.let { chips += NoteeGraphChip(NoteeGraphChipKind.NegativeSlice, listOf(it.toString().removeSuffix(".0"))) }
    val total = numbers.filter { it > 0 }.sum()
    if (total <= 0 || !total.isFinite()) chips += NoteeGraphChip(NoteeGraphChipKind.NoSlice)
    return chips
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
        if (list[index] in NOTEE_OPENING_QUOTES) {
            val (string, stringEnd) = readNoteeString(list, index) ?: return chip(NoteeGraphChipKind.UnclosedList)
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

private fun String.indexAfterNoteeSpaces(from: Int): Int {
    var index = from
    while (index < length && this[index].isNoteeSpace()) index++
    return index
}
