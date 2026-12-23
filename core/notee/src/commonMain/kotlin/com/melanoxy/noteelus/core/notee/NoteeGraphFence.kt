package com.melanoxy.noteelus.core.notee

// A ```graph, ```graph-line, ```graph-bar or ```graph-pie fence: the title on its fence line, then
// an x: line and a y: line per series, each holding a formula that gives a list: a literal list, as
// [8, 12, 16] or ["lun", "mar"], or a column, as courses.total

// The kind of graph a fence draws, from its language: graph alone is a line graph. null for any other
// fence
fun noteeGraphKindOf(language: String): String? = when (language) {
    "graph", "graph-line" -> "line"
    "graph-bar" -> "bar"
    "graph-pie" -> "pie"
    else -> null
}

// The title of a graph: what follows its fence word, without the {settings} that may end it, read as
// the attributes of a directive. A {…} that holds no settings, as {2026}, is part of the title. The
// settings are read by readNoteeGraphSettings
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
    // The name of each series: the last part of its formula, as total for courses.total, empty for a
    // list, which has none
    val seriesNames: List<String> = emptyList(),
)

// Why a line of a graph is not drawn, with what the chip names, or the chip of its formula
data class NoteeGraphChip(val kind: NoteeGraphChipKind, val args: List<String> = emptyList(), val error: NoteeData.Error? = null)

enum class NoteeGraphChipKind {
    DecimalComma, // a , between two digits, as in [8,12]: the number before it, the digits after it
    UnclosedList, // a [ that its line never closes
    NotANumber, // a string in a y: line: the string
    ListExpected, // a formula that gives no list, as 3
    Formula, // a formula that gives a chip of its own: its error
    Waiting, // a formula that reads an api not answered yet on this device: « … »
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
// Blank lines are left out. valueOf computes the formula of a line with the names of the note
fun readNoteeGraph(body: String, kind: String = "line", valueOf: (String) -> NoteeData = ::valueWithoutNames): NoteeGraphLines {
    val chips = mutableListOf<NoteeGraphChip>()
    var hasXLine = false
    var x: List<ListItem>? = null
    val ys = mutableListOf<List<Double>?>()
    val names = mutableListOf<String>()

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
            axis == 'y' -> {
                ys += itemsOf(list, valueOf, chips)?.let { numbersOf(it, chips) }
                names += seriesNameOf(list)
            }
            hasXLine -> chips += NoteeGraphChip(NoteeGraphChipKind.SecondXLine)
            else -> {
                hasXLine = true
                x = itemsOf(list, valueOf, chips)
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
        seriesNames = names,
    )
}

private object NoNames : NoteeNames() {
    override fun valueOf(name: String): NoteeData? = null
}

private fun valueWithoutNames(source: String) = readNoteeFormula(source).valueIn(NoNames)

// The name of a series: the last name of courses.total or $meteo.hourly.time, empty for any other
// formula
private fun seriesNameOf(formula: String): String {
    val path = formula.removePrefix("$").split('.')
    val isAPath = path.all { part -> part.isNotEmpty() && (part[0].isLetter() || part[0] == '_') && part.all { it.isLetterOrDigit() || it == '_' } }
    return if (isAPath) path.last() else ""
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

// An item of a list under a graph: its label, and its number when it is one
private class ListItem(val label: String, val number: Double?)

// The numbers of a y: line, or null with its chip when it holds something else
private fun numbersOf(items: List<ListItem>, chips: MutableList<NoteeGraphChip>): List<Double>? {
    val string = items.firstOrNull { it.number == null }
    if (string != null) {
        chips += NoteeGraphChip(NoteeGraphChipKind.NotANumber, listOf(string.label))
        return null
    }
    return items.mapNotNull { it.number }
}

// The items of the list a formula gives: a string as written between its quotes, a number as 4.7
// shows it. null, with the chip that says why, when it gives no list: [8,12] has a decimal comma, a
// [ never closed stays open, and any other chip of a formula is shown as the formula gives it
private fun itemsOf(formula: String, valueOf: (String) -> NoteeData, chips: MutableList<NoteeGraphChip>): List<ListItem>? {
    // A list of which an item gives a chip, as [a, b] where a names nothing, shows that chip
    val value = valueOf(formula).let { value -> (value as? NoteeData.Items)?.items?.firstOrNull { it is NoteeData.Error } ?: value }
    if (value is NoteeData.Items) return value.items.map { item ->
        when (item) {
            is NoteeData.Number -> ListItem(noteeShownNumber(item), item.value)
            is NoteeData.Text -> ListItem(item.text, null)
            else -> ListItem(argOf(item), null)
        }
    }
    chips += when {
        value is NoteeData.Error && value.problem == NoteeFormulaProblem.DecimalComma ->
            NoteeGraphChip(NoteeGraphChipKind.DecimalComma, value.args.single().split(',', limit = 2))
        value is NoteeData.Error && value.problem == NoteeFormulaProblem.NeverClosed && value.args == listOf("[") ->
            NoteeGraphChip(NoteeGraphChipKind.UnclosedList)
        value is NoteeData.Error -> NoteeGraphChip(NoteeGraphChipKind.Formula, error = value)
        value == NoteeData.Waiting -> NoteeGraphChip(NoteeGraphChipKind.Waiting, listOf("…"))
        else -> NoteeGraphChip(NoteeGraphChipKind.ListExpected)
    }
    return null
}

private fun String.indexAfterNoteeSpaces(from: Int): Int {
    var index = from
    while (index < length && this[index].isNoteeSpace()) index++
    return index
}
