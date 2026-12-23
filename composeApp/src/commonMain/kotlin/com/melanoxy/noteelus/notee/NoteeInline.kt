package com.melanoxy.noteelus.notee

import com.melanoxy.noteelus.core.common.normalizeHexColor

// A paragraph, a title, a quote or an item of a list once its marks are read: the text it shows,
// without its marks, and the styles of its parts
data class NoteeInline(
    val text: String,
    val spans: List<NoteeSpan>,
)

// A style from start until end, offsets in the text shown
sealed class NoteeSpan {

    abstract val start: Int
    abstract val end: Int

    // **bold**
    data class Bold(override val start: Int, override val end: Int) : NoteeSpan()

    // *italic*
    data class Italic(override val start: Int, override val end: Int) : NoteeSpan()

    // ~~strike~~
    data class Strike(override val start: Int, override val end: Int) : NoteeSpan()

    // `code`
    data class Code(override val start: Int, override val end: Int) : NoteeSpan()

    // :red[text], :green[text] or :blue[text]
    data class Colored(override val start: Int, override val end: Int, val color: NoteeColor) : NoteeSpan()

    // :hl[text]
    data class Highlight(override val start: Int, override val end: Int) : NoteeSpan()

    // :u[text]
    data class Underline(override val start: Int, override val end: Int) : NoteeSpan()

    // :name[text] of a name Notee 1 does not know, as a newer version of Notee writes one: its text
    data class UnknownDirective(override val start: Int, override val end: Int, val name: String) : NoteeSpan()

    // [label](https://...) or a bare https://...
    data class Link(override val start: Int, override val end: Int, val url: String) : NoteeSpan()

    // The value of a $name or of a ${formula}, or the chip that says why it has none
    data class Value(override val start: Int, override val end: Int, val isChip: Boolean) : NoteeSpan()

}

// The styles each character of a text shows, whatever marks give them: the colour of a colour, the
// address of a link, the class of any other style. The pane and the toolbar's marks write nothing
// that leaves them as they were. Each span is gone through once: a whole note selected is read in a
// time that grows with its length
internal fun noteeShownStylesOf(inline: NoteeInline): List<Set<Any>> {
    val styles = arrayOfNulls<MutableSet<Any>>(inline.text.length)
    inline.spans.forEach { span ->
        val style: Any = when (span) {
            is NoteeSpan.Colored -> span.color
            is NoteeSpan.Link -> "link " + span.url
            is NoteeSpan.UnknownDirective -> "directive " + span.name
            is NoteeSpan.Value -> "value " + span.isChip
            else -> span::class
        }
        for (index in maxOf(span.start, 0) until minOf(span.end, styles.size)) {
            (styles[index] ?: mutableSetOf<Any>().also { styles[index] = it }) += style
        }
    }
    return styles.map { it ?: emptySet() }
}

// What a $name or a ${formula} of the text shows: its value, or a chip
data class NoteeShownValue(val text: String, val isChip: Boolean)

// The colours of :red[text], :green[text], :blue[text] and custom :c-rrggbb[text] directives.
sealed class NoteeColor(val code: String) {
    data object Red : NoteeColor("red")
    data object Green : NoteeColor("green")
    data object Blue : NoteeColor("blue")
    data class Custom(val hex: String) : NoteeColor("c-${(normalizeHexColor(hex) ?: "#EA312C").removePrefix("#").lowercase()}") {
        override fun equals(other: Any?): Boolean =
            other is Custom && code.equals(other.code, ignoreCase = true)

        override fun hashCode(): Int = code.lowercase().hashCode()
    }

    companion object {
        val entries: List<NoteeColor> by lazy { listOf(Red, Green, Blue) }

        fun fromCode(raw: String?): NoteeColor? {
            val cleaned = raw?.trim()?.lowercase() ?: return null
            entries.firstOrNull { it.code == cleaned }?.let { return it }
            return normalizeHexColor(cleaned)?.let(::Custom)
        }
    }
}

// A mark of bold, italic, strike, underline, colour or highlight, from start until end in the text
// as typed: the two ** of **bold**, or the :red[ and the ] of :red[text]
data class NoteeMark(val start: Int, val end: Int)

// Reads the marks of a paragraph, a title, a quote or an item of a list. A mark that is not closed
// is shown as typed, and each line is read on its own: no mark runs over the end of its line.
// valueOf gives what a $name or a ${formula} shows, from its source: budget for $budget, reste / 3
// for ${reste / 3}. Without it, they show as typed
fun parseNoteeInline(text: String, valueOf: ((String) -> NoteeShownValue)? = null): NoteeInline =
    if (!mayHaveNoteeInlineMarkup(text)) NoteeInline(text, emptyList())
    else readNoteeInline(text, valueOf, map = null) { _, _ -> }

// Reads the text as parseNoteeInline does, and tells where each character it shows comes from in it
fun parseNoteeInlineWithMap(text: String, valueOf: ((String) -> NoteeShownValue)? = null): Pair<NoteeInline, NoteeShownMap> {
    val map = NoteeShownMap()
    return readNoteeInline(text, valueOf, map) { _, _ -> } to map
}

// Where the marks of bold, italic, strike, underline, colours and highlight are in a text, in the
// order of the text: two for each of these styles parseNoteeInline gives, and no other. So the * of
// 2*3*4, a \*, a ** in code or one that is not closed are not in it, and neither are a link or a
// :name[ Notee 1 does not know, though the marks inside them are. The ] of a directive comes with
// the {attributes} after it, which are hidden with it
fun findNoteeStyleMarks(text: String): List<NoteeMark> {
    if (!mayHaveNoteeInlineMarkup(text)) return emptyList()
    val marks = mutableListOf<NoteeMark>()
    readNoteeInline(text, valueOf = null, map = null) { start, end -> marks += NoteeMark(start, end) }
    return marks
}

internal fun mayHaveNoteeInlineMarkup(text: String): Boolean {
    val len = text.length
    if (len == 0) return false
    if (len == 3 && text[0] == '[' && text[2] == ']' && (text[1] == ' ' || text[1] == 'x' || text[1] == 'X')) return false
    var sawOpenBracket = false
    var i = 0
    while (i < len) {
        when (text[i]) {
            '\\', '`', '*', '~', ':', '$' -> return true
            '-' -> if (i + 1 < len && text[i + 1] == '>') return true
            'h', 'H' -> if ((i + 7 < len && text.regionMatches(i, "http://", 0, 7, ignoreCase = true)) ||
                (i + 8 < len && text.regionMatches(i, "https://", 0, 8, ignoreCase = true))
            ) return true
            '[' -> sawOpenBracket = true
            ']' -> if (sawOpenBracket && i + 1 < len && text[i + 1] == '(') return true
        }
        i++
    }
    return false
}

private fun hasDollarInRange(text: String, start: Int, end: Int): Boolean {
    for (i in start until end) if (text[i] == '$') return true
    return false
}

// Where each $name and ${formula} the pane shows as its value is in a text, with its source: name
// for $name, the formula for ${formula}. Only the lines that hold a $ are read
fun findNoteeValues(text: String): List<NoteeValueSite> {
    if ('$' !in text) return emptyList()
    val sites = mutableListOf<NoteeValueSite>()
    var start = 0
    while (true) {
        var end = start
        while (!isNoteeLineEnd(text, end)) end++
        if (hasDollarInRange(text, start, end)) {
            val lineStart = start
            NoteeLineReader(text.substring(start, end), StringBuilder(), mutableListOf(), valueOf = null, map = null, onMark = { _, _ -> }) { from, to, source ->
                sites += NoteeValueSite(lineStart + from, lineStart + to, source, isBraced = text[lineStart + from + 1] == '{')
            }.read()
        }
        if (end == text.length) break
        start = if (text.startsWith("\r\n", end)) end + 2 else end + 1
    }
    return sites
}

// A $name or a ${formula} of a text: from its $ to its end, and its source
data class NoteeValueSite(val start: Int, val end: Int, val source: String, val isBraced: Boolean)

// Reads the text line by line, and tells onMark where each mark of a style is
private fun readNoteeInline(
    text: String,
    valueOf: ((String) -> NoteeShownValue)?,
    map: NoteeShownMap?,
    onMark: (start: Int, end: Int) -> Unit,
): NoteeInline {
    val shown = StringBuilder()
    val spans = mutableListOf<NoteeSpan>()
    var start = 0
    while (true) {
        var end = start
        while (!isNoteeLineEnd(text, end)) end++
        val lineStart = start
        map?.lineStart = lineStart
        val lineStr = if (start == 0 && end == text.length) text else text.substring(start, end)
        NoteeLineReader(lineStr, shown, spans, valueOf, map, onMark = { from, to -> onMark(lineStart + from, lineStart + to) }).read()
        if (end == text.length) break
        // \n, \r\n and \r all end a line, and are shown as typed
        val next = if (text.startsWith("\r\n", end)) end + 2 else end + 1
        shown.append(text, end, next)
        map?.run { for (index in end until next) copied(index - lineStart, index - lineStart + 1) }
        start = next
    }
    return NoteeInline(shown.toString(), spans)
}

// What a bare address drops at its end, as GFM does: the punctuation of the sentence and the marks
// around it, and the quotes that close around it
private const val NOT_AT_THE_END_OF_AN_ADDRESS = "?!.,:*_~;»”’'\""

// What java.net.URI, which opens a link on desktop, takes in no path, query or fragment
private const val NOT_IN_A_URI_PATH = "\"<>\\^`{|}[]"

// How many labels deep a label is read at most, as the one of :blue[…] in :red[:blue[…]]: deeper,
// the label and its directive are text. Each label is read one step deeper, and the thread of a phone
// has little room for that
private const val MAX_LABEL_DEPTH = 8

// Reads one line, without its line break, into what is shown and its styles, and tells onMark where
// each mark of bold, italic, strike, underline, colour or highlight is in the line.
//
// First a pre-pass finds, once for the whole line, its escapes, its code and the brackets and braces
// that close each other. Then each scope is read on its own: the line, and the label of each link or
// directive. A scope finds what starts in it, pairs its marks of bold, italic and strike, and is then
// written. What a link, a directive, an address or code holds is not part of the scope around it, so
// a mark in it pairs with none outside it. Plain loops, and a table lookup where a search would be: a
// line of any length is read in a time that grows with its length
private class NoteeLineReader(
    private val line: String,
    private val shown: StringBuilder,
    private val spans: MutableList<NoteeSpan>,
    private val valueOf: ((String) -> NoteeShownValue)?,
    private val map: NoteeShownMap?,
    private val onMark: (start: Int, end: Int) -> Unit,
    // Where each value is, with its source
    private val onValue: ((start: Int, end: Int, source: String) -> Unit)? = null,
) {

    // Whether the character at an offset is a \ that shows the next one as typed
    private val isEscape = BooleanArray(line.length)

    // Where the code that opens at an offset ends, just after its closing backticks, or -1
    private val codeEnd = IntArray(line.length) { -1 }

    // Where the [, the ( or the { at an offset is closed, or -1
    private val closer = IntArray(line.length) { -1 }

    // Where the first space at an offset or after it is, or the end of the line
    private val nextSpace = IntArray(line.length + 1).also { next ->
        next[line.length] = line.length
        for (index in line.length - 1 downTo 0) next[index] = if (line[index].isNoteeSpace()) index else next[index + 1]
    }

    // From where on the line no string of each kind closes, once a search found none: no other search
    // is needed then
    private var noQuoteFrom = Int.MAX_VALUE
    private var noGuillemetFrom = Int.MAX_VALUE

    // What starts at an offset, found when the scope it is in is read
    private val constructs = HashMap<Int, Construct>()

    // The marks of bold, italic and strike that pair, by the offset they start at
    private val marks = HashMap<Int, Mark>()

    // The styles of the line, each with the order it opened in: the one that opens first is listed
    // first, as the one around the others
    private val styles = mutableListOf<Pair<Int, NoteeSpan>>()
    private var opened = 0

    fun read() {
        findEscapesAndCode()
        pairBraces()
        pairBrackets()
        readScope(0, line.length, depth = 0, canLink = true)
        styles.sortedBy { it.first }.forEach { spans += it.second }
    }

    // How many times the character at index follows itself, up to to
    private fun runLength(index: Int, to: Int = line.length): Int {
        var end = index
        while (end < to && line[end] == line[index]) end++
        return end - index
    }

    // ---- THE PRE-PASS ----

    // The escapes, and the code: a run of backticks opens code when a run of as many backticks closes
    // it further on the line. Nothing inside code is read, not even a \
    private fun findEscapesAndCode() {
        val runs = backtickRuns()
        var at = 0
        while (at < line.length) {
            when {
                line[at] == '\\' && at + 1 < line.length && line[at + 1] in ASCII_PUNCTUATION -> {
                    isEscape[at] = true
                    at += 2
                }
                line[at] == '`' -> {
                    val length = runLength(at)
                    // A run after a \ that escapes its first backtick holds one backtick fewer than
                    // the run counted, which then has no run of its length
                    val closing = runs[length]?.firstFrom(at + length)
                    if (closing != null) codeEnd[at] = closing + length
                    at = codeEnd[at].takeIf { it >= 0 } ?: (at + length)
                }
                else -> at++
            }
        }
    }

    // Where each run of backticks of the line starts, by how many backticks it holds
    private fun backtickRuns(): Map<Int, ArrayDeque<Int>> {
        val runs = mutableMapOf<Int, ArrayDeque<Int>>()
        var at = 0
        while (at < line.length) {
            if (line[at] != '`') {
                at++
                continue
            }
            runs.getOrPut(runLength(at)) { ArrayDeque() }.addLast(at)
            at += runLength(at)
        }
        return runs
    }

    // The first of these runs that starts at from or after it. The line is read from its start, so the
    // ones before from are of use to no later search, and are dropped
    private fun ArrayDeque<Int>.firstFrom(from: Int): Int? {
        while (firstOrNull()?.let { it < from } == true) removeFirst()
        return firstOrNull()
    }

    // Pairs each { with the } that closes it, outside code and escapes. While a { is open, a string is
    // skipped whole, so that a } inside it closes nothing: {t="a}b"}
    private fun pairBraces() {
        val braces = ArrayList<Int>()
        var at = 0
        while (at < line.length) {
            at = when {
                isEscape[at] -> at + 2
                codeEnd[at] >= 0 -> codeEnd[at]
                line[at] == '{' -> {
                    braces += at
                    at + 1
                }
                line[at] == '}' -> {
                    braces.removeLastOrNull()?.let { closer[it] = at }
                    at + 1
                }
                braces.isNotEmpty() && line[at] in NOTEE_OPENING_QUOTES -> stringEnd(at) ?: (at + 1)
                else -> at + 1
            }
        }
    }

    // Just after the string that opens at at, or null when the line never closes it
    private fun stringEnd(at: Int): Int? {
        val isGuillemet = line[at] == '«'
        if (at >= if (isGuillemet) noGuillemetFrom else noQuoteFrom) return null
        return readNoteeString(line, at)?.second ?: run {
            if (isGuillemet) noGuillemetFrom = at else noQuoteFrom = at
            null
        }
    }

    // Pairs each [ with the ] that closes it, and each ( with its ), outside code and escapes, and
    // outside the {attributes} just after a ] and the ${formula} after a $, whose strings may hold any
    // bracket
    private fun pairBrackets() {
        val brackets = ArrayList<Int>()
        val parentheses = ArrayList<Int>()
        var at = 0
        while (at < line.length) {
            when {
                isEscape[at] -> at += 2
                codeEnd[at] >= 0 -> at = codeEnd[at]
                line[at] == '{' && closer[at] >= 0 && (line.getOrNull(at - 1) == ']' || line.getOrNull(at - 1) == '$') -> at = closer[at] + 1
                else -> {
                    when (line[at]) {
                        '[' -> brackets += at
                        '(' -> parentheses += at
                        ']' -> brackets.removeLastOrNull()?.let { closer[it] = at }
                        ')' -> parentheses.removeLastOrNull()?.let { closer[it] = at }
                    }
                    at++
                }
            }
        }
    }

    // ---- A SCOPE ----

    // What starts at an offset of a scope and is read as a whole
    private sealed class Construct(val end: Int) {
        // A \ and the mark after it
        class Escape(end: Int) : Construct(end)
        class Code(end: Int, val from: Int, val to: Int) : Construct(end)
        class Link(end: Int, val labelFrom: Int, val labelTo: Int, val address: String) : Construct(end)
        class Directive(end: Int, val name: String, val labelFrom: Int, val labelTo: Int) : Construct(end)
        // A bare address, shown as typed
        class Address(end: Int, val address: String) : Construct(end)
        class Arrow(end: Int) : Construct(end)
        // $name or ${formula}: source is name or formula
        class Value(end: Int, val source: String) : Construct(end)
    }

    // Reads from until to, a scope inside depth labels: what starts in it, then its marks, then what it
    // shows
    private fun readScope(from: Int, to: Int, depth: Int, canLink: Boolean) {
        val runs = mutableListOf<Int>()
        var at = from
        while (at < to) {
            val construct = constructAt(at, to, depth, canLink)
            when {
                construct != null -> {
                    constructs[at] = construct
                    at = construct.end
                }
                line[at] == '*' || line[at] == '~' -> {
                    runs += at
                    at += runLength(at, to)
                }
                else -> at++
            }
        }
        pairMarks(runs, to)
        write(from, to, depth, canLink)
    }

    // What starts at at and ends before to, or null when nothing does. A link holds no other link.
    // Code that opens in a label and closes after it is text: a string in braces can hide its opening
    // backticks from the brackets, and the ] that closes the label is then inside the code
    private fun constructAt(at: Int, to: Int, depth: Int, canLink: Boolean): Construct? = when {
        isEscape[at] -> Construct.Escape(at + 2)
        codeEnd[at] >= 0 -> if (codeEnd[at] <= to) codeAt(at) else null
        line[at] == ':' && depth < MAX_LABEL_DEPTH -> directiveAt(at, to)
        line[at] == '[' && canLink && depth < MAX_LABEL_DEPTH -> linkAt(at, to)
        (line[at] == 'h' || line[at] == 'H') && canLink -> addressAt(at, to)
        line[at] == '-' -> arrowAt(at, to)
        line[at] == '$' -> valueAt(at, to)
        else -> null
    }

    // Writes from until to into what is shown, each mark and each construct into its style
    private fun write(from: Int, to: Int, depth: Int, canLink: Boolean) {
        var at = from
        while (at < to) {
            val mark = marks[at]
            val construct = constructs[at]
            at = when {
                mark != null -> {
                    if (mark.opens) mark.style.open(at, mark.end) else mark.style.close(at, mark.end)
                    onMark(at, mark.end)
                    mark.end
                }
                construct != null -> {
                    write(at, construct, depth, canLink)
                    construct.end
                }
                else -> {
                    shown.append(line[at])
                    map?.copied(at, at + 1)
                    at + 1
                }
            }
        }
    }

    private fun write(at: Int, construct: Construct, depth: Int, canLink: Boolean) {
        when (construct) {
            // The \ goes with the mark it shows, so that deleting the mark deletes both
            is Construct.Escape -> {
                shown.append(line[at + 1])
                map?.copied(at, at + 2)
            }
            is Construct.Code -> {
                styled(NoteeSpan::Code) { shown.append(line, construct.from, construct.to) }
                map?.run {
                    for (index in construct.from until construct.to) copied(index, index + 1)
                    style(at, construct.from, construct.to, construct.end)
                }
            }
            is Construct.Link -> {
                styled({ start, end -> NoteeSpan.Link(start, end, construct.address) }) {
                    readScope(construct.labelFrom, construct.labelTo, depth + 1, canLink = false)
                }
                map?.style(at, construct.labelFrom, construct.labelTo, construct.end)
                map?.linkEnd(shown.length, construct.end)
            }
            is Construct.Directive -> {
                // One Notee 1 does not know shows its label, as one of a newer version of Notee
                val style = styleOf(construct.name)
                if (style != null) onMark(at, construct.labelFrom)
                val shownFrom = shown.length
                styled(style ?: { start, end -> NoteeSpan.UnknownDirective(start, end, construct.name) }) {
                    readScope(construct.labelFrom, construct.labelTo, depth + 1, canLink)
                }
                if (style != null) onMark(construct.labelTo, construct.end)
                // The label of one Notee 1 does not know is kept whole: it may mean more to a newer version
                if (style != null) map?.style(at, construct.labelFrom, construct.labelTo, construct.end)
                else map?.atomic(at, construct.end, shownFrom, shown.length)
            }
            is Construct.Address -> {
                styled({ start, end -> NoteeSpan.Link(start, end, construct.address) }) {
                    shown.append(line, at, construct.end)
                }
                map?.run { for (index in at until construct.end) copied(index, index + 1) }
            }
            is Construct.Arrow -> {
                shown.append('→')
                map?.atomic(at, construct.end, shown.length - 1, shown.length)
            }
            is Construct.Value -> {
                onValue?.invoke(at, construct.end, construct.source)
                val shownFrom = shown.length
                if (valueOf == null) shown.append(line, at, construct.end) else {
                    val value = valueOf.invoke(construct.source)
                    styled({ start, end -> NoteeSpan.Value(start, end, value.isChip) }) { shown.append(value.text) }
                }
                map?.atomic(at, construct.end, shownFrom, shown.length)
            }
        }
    }

    // ---- VALUES ----

    // ${formula}, its braces paired, or $name with the keys after it, as $meteo.current.temperature_2m
    // or $a[0]. A . goes on only before a letter or a _: in « il reste $reste. » the point is text.
    // A $ before anything else, as in 5$ or $5, is text
    private fun valueAt(at: Int, to: Int): Construct.Value? {
        val next = at + 1
        if (next < to && line[next] == '{') {
            val close = closer[next]
            return if (close in next + 1 until to) Construct.Value(close + 1, line.substring(next + 1, close)) else null
        }
        if (next >= to || !line[next].isNameStart()) return null
        var end = nameEnd(next, to)
        while (end < to) {
            end = when {
                line[end] == '.' && end + 1 < to && line[end + 1].isNameStart() -> nameEnd(end + 1, to)
                line[end] == '[' && end + 1 < to && line[end + 1] in '0'..'9' -> {
                    var digits = end + 1
                    while (digits < to && line[digits] in '0'..'9') digits++
                    if (digits < to && line[digits] == ']') digits + 1 else break
                }
                else -> break
            }
        }
        return Construct.Value(end, line.substring(next, end))
    }

    private fun Char.isNameStart() = isLetter() || this == '_'

    private fun nameEnd(from: Int, to: Int): Int {
        var end = from
        while (end < to && (line[end].isLetterOrDigit() || line[end] == '_')) end++
        return end
    }

    // Shows what write adds with a style over it
    private fun styled(span: (start: Int, end: Int) -> NoteeSpan, write: () -> Unit) {
        val order = opened++
        val start = shown.length
        write()
        styles += order to span(start, shown.length)
    }

    // ---- CODE ----

    // The code that opens at at. As in markdown, one space at each of its ends is left out when both
    // have one, so that `` ` `` shows a backtick
    private fun codeAt(at: Int): Construct.Code {
        var from = at + runLength(at)
        var to = codeEnd[at] - runLength(at)
        if (to - from >= 2 && line[from] == ' ' && line[to - 1] == ' ' && (from until to).any { line[it] != ' ' }) {
            from++
            to--
        }
        return Construct.Code(codeEnd[at], from, to)
    }

    // ---- ARROW ----

    // -> with a space or the edge of the line on each side is shown as an arrow, wherever it is: a -> b.
    // a->b and --> stay as typed
    private fun arrowAt(at: Int, to: Int): Construct.Arrow? {
        val isAnArrow = at + 2 <= to && line.startsWith("->", at) &&
            (at == 0 || line[at - 1].isNoteeSpace()) && (at + 2 == line.length || line[at + 2].isNoteeSpace())
        return if (isAnArrow) Construct.Arrow(at + 2) else null
    }

    // ---- BOLD, ITALIC, STRIKE ----

    // A style of bold, italic or strike, from the mark that opens it to the one that closes it
    private inner class Emphasis(private val span: (start: Int, end: Int) -> NoteeSpan) {
        private var order = 0
        private var start = 0
        private var markFrom = 0
        private var markTo = 0

        fun open(from: Int, to: Int) {
            order = opened++
            start = shown.length
            markFrom = from
            markTo = to
        }

        fun close(from: Int, to: Int) {
            styles += order to span(start, shown.length)
            map?.style(markFrom, markTo, from, to)
        }
    }

    // A mark that pairs: where it ends, its style, and whether it opens or closes it
    private class Mark(val end: Int, val style: Emphasis, val opens: Boolean)

    // A run of * or ~ of a scope, and how much of it pairs
    private class Run(val start: Int, val length: Int, val mark: Char) {
        // How many of its marks are still open, at its end
        var open = length

        // How many of its marks close, from its start
        var closed = 0
    }

    // Pairs the runs of * and ~ of a scope as markdown does: a mark that closes takes the nearest mark
    // of its kind still open before it, and the marks left open between them stay as typed. So in
    // **a **b** c only b is bold. A * closes a *, a ** a ** and a ~~ a ~~, and *** is a ** and a *
    //
    // A mark opens before a character that is not a space or a ), ] or }, and not just after a letter
    // or a digit. It closes the other way round: 2*3*4 and (*) stay as typed. A _ is no mark, so that
    // name_of_variable stays as typed too
    private fun pairMarks(runs: List<Int>, to: Int) {
        // The runs still open that a * can close, that a ** can close, and that a ~~ can close
        val ones = ArrayList<Run>()
        val twos = ArrayList<Run>()
        val tildes = ArrayList<Run>()
        runs.forEach { at ->
            val run = Run(at, runLength(at, to), line[at])
            // ****, ~ and ~~~ are no marks
            if (!(run.mark == '*' && run.length <= 3 || run.mark == '~' && run.length == 2)) return@forEach
            val before = line.getOrNull(at - 1)
            val after = line.getOrNull(at + run.length)
            val closes = before != null && !before.isNoteeSpace() && before !in "([{" && after?.isLetterOrDigit() != true
            val opens = after != null && !after.isNoteeSpace() && after !in ")]}" && before?.isLetterOrDigit() != true

            if (closes) close(run, ones, twos, tildes)
            if (run.closed == 0 && opens) when {
                run.mark == '~' -> tildes += run
                else -> {
                    if (run.length != 2) ones += run
                    if (run.length != 1) twos += run
                }
            }
        }
    }

    // Closes with the run what it can close, the nearest mark still open first
    private fun close(run: Run, ones: ArrayList<Run>, twos: ArrayList<Run>, tildes: ArrayList<Run>) {
        while (run.closed < run.length) {
            val left = run.length - run.closed
            val opener = when {
                run.mark == '~' -> tildes.lastOrNull()
                left == 1 -> ones.lastOrNull()
                left == 2 -> twos.lastOrNull()
                else -> listOfNotNull(ones.lastOrNull(), twos.lastOrNull()).maxByOrNull { it.start }
            } ?: return

            // The marks left open after it stay as typed
            listOf(ones, twos, tildes).forEach { openers ->
                while (openers.isNotEmpty() && openers.last().start > opener.start) openers.removeAt(openers.lastIndex)
            }
            val count = when {
                run.mark == '~' -> 2
                // ***a*** is bold around italic
                left == 3 && opener.open == 3 -> 1
                left == 3 -> opener.open
                else -> left
            }
            pair(opener, run, count)

            // What is left open of the opener is still open to the marks of its kind
            if (opener.open != 1 && opener.open != 3 && ones.lastOrNull() === opener) ones.removeAt(ones.lastIndex)
            if (opener.open != 2 && opener.open != 3 && twos.lastOrNull() === opener) twos.removeAt(twos.lastIndex)
            if (opener.open == 0 && tildes.lastOrNull() === opener) tildes.removeAt(tildes.lastIndex)
        }
    }

    // Pairs count marks of the opener, the last of those still open, with as many of the closing run,
    // the first of those that do not close yet. So an opening *** gives its inner marks to the mark
    // that closes first: in ***a** b*, the italic is around the bold
    private fun pair(opener: Run, closing: Run, count: Int) {
        val style = Emphasis { start, end ->
            when {
                opener.mark == '~' -> NoteeSpan.Strike(start, end)
                count == 2 -> NoteeSpan.Bold(start, end)
                else -> NoteeSpan.Italic(start, end)
            }
        }
        opener.open -= count
        val opensAt = opener.start + opener.open
        marks[opensAt] = Mark(opensAt + count, style, opens = true)
        val closesAt = closing.start + closing.closed
        marks[closesAt] = Mark(closesAt + count, style, opens = false)
        closing.closed += count
    }

    // ---- DIRECTIVES ----

    // :name[label]{attributes} inside a line, as :red[mot]. The : starts the line or follows a
    // character that is no letter, digit, : or \, a name follows it at once, and a [ the name, so that
    // 10:30, Note:red[x], :smile: and a::b[1] stay as typed. The label holds what a line holds
    private fun directiveAt(at: Int, to: Int): Construct.Directive? {
        val before = line.getOrNull(at - 1)
        if (before != null && (before.isLetterOrDigit() || before == ':' || before == '\\')) return null
        // The name: letters of ASCII, digits, - and _, from a letter to a letter or a digit
        var open = at + 1
        while (open < to && (line[open].isAsciiLetter() || line[open] in '0'..'9' || line[open] == '-' || line[open] == '_')) open++
        val isAName = open > at + 1 && line[at + 1].isAsciiLetter() && line[open - 1] != '-' && line[open - 1] != '_'
        if (!isAName || open == to || line[open] != '[' || closer[open] !in open + 2 until to) return null

        val close = closer[open]
        return Construct.Directive(attributesEnd(close + 1, to) ?: (close + 1), line.substring(at + 1, open).lowercase(), open + 1, close)
    }

    // Just after the {attributes} that open at at, or null when none read there. Notee 1 defines none
    // inside a line, after a directive or a link, so they are kept in the note and not shown
    private fun attributesEnd(at: Int, to: Int): Int? {
        if (at >= to || line[at] != '{' || closer[at] !in at + 1 until to) return null
        return (closer[at] + 1).takeIf { isNoteeAttributes(line, at, it) }
    }

    // The style of a directive by its name, or null for a name Notee 1 does not know
    private fun styleOf(name: String): ((start: Int, end: Int) -> NoteeSpan)? {
        val color = NoteeColor.fromCode(name)
        return when {
            color != null -> { start, end -> NoteeSpan.Colored(start, end, color) }
            name == "hl" -> NoteeSpan::Highlight
            name == "u" -> NoteeSpan::Underline
            else -> null
        }
    }

    // ---- LINKS ----

    // [label](https://...){attributes}: the label is read for its marks, the address must be a web
    // one, and the attributes are kept in the note and not shown, as after a directive. The address is
    // looked at where it is, and taken from the line only once it makes a link: one that runs to the
    // end of the line around many others is read as quickly as a short one
    private fun linkAt(at: Int, to: Int): Construct.Link? {
        val labelEnd = closer[at]
        if (labelEnd <= at + 1 || labelEnd + 1 >= to || line[labelEnd + 1] != '(') return null
        val closingBracket = closer[labelEnd + 1]
        if (closingBracket < 0 || closingBracket >= to) return null
        val from = labelEnd + 2
        if (nextSpace[from] < closingBracket || !isWebAddress(from, closingBracket)) return null
        // A \ before a punctuation mark shows the mark as typed: the link opens the mark, without the \
        val address = buildString { for (index in from until closingBracket) if (!isEscape[index]) append(line[index]) }
        val end = attributesEnd(closingBracket + 1, to) ?: (closingBracket + 1)
        return Construct.Link(end, at + 1, labelEnd, address.toLinkAddress())
    }

    // An address on its own, as https://example.com, read as GFM reads it. It ends at a space or a <,
    // then drops the punctuation and the quotes at its end, and a ) while it holds more ) than (
    private fun addressAt(at: Int, to: Int): Construct.Address? {
        val hasAScheme = line.startsWith("http://", at, ignoreCase = true) || line.startsWith("https://", at, ignoreCase = true)
        if (!hasAScheme || line.getOrNull(at - 1)?.isLetterOrDigit() == true) return null
        var end = at
        var opened = 0
        var closed = 0
        while (end < to && !line[end].isNoteeSpace() && line[end] != '<') {
            if (line[end] == '(') opened++
            if (line[end] == ')') closed++
            end++
        }
        while (end > at) {
            val last = line[end - 1]
            if (last == ')' && closed > opened) closed-- else if (last !in NOT_AT_THE_END_OF_AN_ADDRESS) break
            end--
        }
        if (!isWebAddress(at, end)) return null
        return Construct.Address(end, line.substring(at, end).toLinkAddress())
    }

    // Whether the line from from until to is http:// or https:// and something after it: no other
    // kind of address opens from a note
    private fun isWebAddress(from: Int, to: Int): Boolean {
        val scheme = listOf("https://", "http://").firstOrNull { line.startsWith(it, from, ignoreCase = true) } ?: return false
        return to - from > scheme.length
    }

    // The web address as its link opens it. Its scheme is in small letters: Android finds what opens a
    // link by its scheme in small letters only, and a phone keyboard types Https:// at the start of a
    // line. After its host, what java.net.URI takes in no path is written %xx, as a browser does, so
    // that desktop opens it too. So is a space of Unicode that is no space to Notee, in UTF-8
    private fun String.toLinkAddress(): String {
        val hostStart = indexOf("://") + 3
        val pathStart = indexOfAny(charArrayOf('/', '?', '#'), hostStart).takeIf { it >= 0 } ?: length
        return buildString {
            append(this@toLinkAddress.substring(0, hostStart).lowercase())
            append(this@toLinkAddress, hostStart, pathStart)
            for (char in this@toLinkAddress.substring(pathStart)) when {
                char in NOT_IN_A_URI_PATH -> append('%').append(char.code.toString(16).uppercase())
                char.isWhitespace() -> char.toString().encodeToByteArray().forEach { byte ->
                    append('%').append((byte.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0'))
                }
                else -> append(char)
            }
        }
    }
}
