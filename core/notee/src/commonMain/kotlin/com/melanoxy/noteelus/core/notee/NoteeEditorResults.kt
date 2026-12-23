package com.melanoxy.noteelus.core.notee

// The results of a note's formulas, for the raw editor to show beside them: a cell's =formula, a
// ${formula} or a $name of a text, a ::var line's computed value. They come from the values the pane
// computed for its own build, never computed again for the editor: the editor only finds where each
// one is, and moves them with what was typed until the next build

// What a formula gives, where it is in the note: start and end are its source (=a + b, ${…}, $name,
// or the ::var line), text the value as the pane shows it or the short code of its chip.
// isOpenAtEnd: typing at its end changes it, as for a cell's formula or a $name; a ${…} and a line
// are closed, and what is typed after them is not theirs
class NoteeEditorResult(val start: Int, val end: Int, val text: String, val isError: Boolean, val isOpenAtEnd: Boolean)

// The results of the note of bufferId, for the text they were computed of
class NoteeEditorResults(val bufferId: Long, val text: String, val results: List<NoteeEditorResult>) {

    private var lastText: String? = null
    private var lastResults: List<NoteeEditorResult> = emptyList()

    // The results for the text the editor holds now, a key or a few ahead of the one they were
    // computed of: moved by what was typed since, and those whose formula it changed left out until
    // they come again, so that an old value never stands beside a new formula
    fun resultsFor(current: String): List<NoteeEditorResult> {
        if (current === lastText) return lastResults
        val found = if (current == text) results else shifted(current)
        lastText = current
        lastResults = found
        return found
    }

    private fun shifted(current: String): List<NoteeEditorResult> {
        val most = minOf(text.length, current.length)
        var prefix = 0
        while (prefix < most && text[prefix] == current[prefix]) prefix++
        var suffix = 0
        while (suffix < most - prefix && text[text.length - 1 - suffix] == current[current.length - 1 - suffix]) suffix++
        // What changed: from prefix to editEnd in the old text
        val editEnd = text.length - suffix
        val delta = current.length - text.length
        return results.mapNotNull { result ->
            when {
                result.end < prefix || result.end == prefix && !result.isOpenAtEnd -> result
                result.start >= editEnd && !(result.start == prefix && result.end == prefix) ->
                    NoteeEditorResult(result.start + delta, result.end + delta, result.text, result.isError, result.isOpenAtEnd)
                else -> null
            }
        }
    }
}

// The longest a result is shown: a long text is cut, with … at its end
private const val RESULT_MOST = 40

// A value as the editor shows it, on one line, or null for an empty one, which shows nothing
private fun resultText(text: String): String? {
    if (text.isEmpty()) return null
    val oneLine = buildString(text.length) { for (char in text) append(if (char == '\n' || char == '\r' || char == '\t') ' ' else char) }
    return if (oneLine.length <= RESULT_MOST) oneLine else oneLine.take(RESULT_MOST - 1) + "…"
}

// The results of the note's formulas, in its order. values are the pane's; textOf gives a value as
// the pane shows it, inlineOf a $name's or a ${formula}'s, from the values the pane's build already
// computed
fun noteeEditorResultsOf(
    text: String,
    blocks: List<NoteeBlock>,
    values: NoteeNoteValues,
    textOf: (NoteeData) -> String,
    inlineOf: (String) -> NoteeShownValue,
): List<NoteeEditorResult> {
    val results = ArrayList<NoteeEditorResult>()

    fun add(start: Int, end: Int, value: NoteeData, isOpenAtEnd: Boolean) {
        if (value is NoteeData.Error) results += NoteeEditorResult(start, end, value.problem.code, isError = true, isOpenAtEnd)
        else resultText(textOf(value))?.let { results += NoteeEditorResult(start, end, it, isError = false, isOpenAtEnd) }
    }

    // The values of a text of the note, from start to end
    fun valuesIn(start: Int, end: Int) {
        if (start >= end || !hasCharInRange(text, '$', start, end)) return
        for (site in findNoteeValues(text.substring(start, end))) {
            val shown = inlineOf(site.source)
            val siteStart = start + site.start
            val siteEnd = start + site.end
            if (shown.isChip) results += NoteeEditorResult(siteStart, siteEnd, shown.text.substringBefore(' '), isError = true, isOpenAtEnd = !site.isBraced)
            else resultText(shown.text)?.let { results += NoteeEditorResult(siteStart, siteEnd, it, isError = false, isOpenAtEnd = !site.isBraced) }
        }
    }

    val toSee = ArrayDeque<Iterator<NoteeBlock>>()
    toSee.addLast(blocks.iterator())
    while (toSee.isNotEmpty()) {
        val blocksLeft = toSee.last()
        if (!blocksLeft.hasNext()) {
            toSee.removeLast()
            continue
        }
        when (val block = blocksLeft.next()) {
            is NoteeBlock.Container -> toSee.addLast(block.blocks.iterator())
            is NoteeBlock.Table -> block.rows.forEachIndexed { row, cells ->
                cells.cells.forEachIndexed { column, cell ->
                    if (cell.isFormula) values.valueOfCell(block, row, column)?.let { add(cell.start, cell.end, it, isOpenAtEnd = true) }
                    else valuesIn(cell.start, cell.end)
                }
            }
            is NoteeBlock.Directive -> {
                val field = values.valueOfField(block)
                if (field != null && hasDollarBraceInRange(text, block.start, block.end)) add(block.start, block.end, field, isOpenAtEnd = false)
            }
            is NoteeBlock.Paragraph, is NoteeBlock.Title, is NoteeBlock.Quote, is NoteeBlock.ItemList -> valuesIn(block.start, block.end)
            else -> {}
        }
    }
    results.sortBy { it.start }
    return results
}

private fun hasCharInRange(text: String, ch: Char, start: Int, end: Int): Boolean {
    for (i in start until end) if (text[i] == ch) return true
    return false
}

private fun hasDollarBraceInRange(text: String, start: Int, end: Int): Boolean {
    val limit = end - 1
    for (i in start until limit) {
        if (text[i] == '$' && text[i + 1] == '{') return true
    }
    return false
}
