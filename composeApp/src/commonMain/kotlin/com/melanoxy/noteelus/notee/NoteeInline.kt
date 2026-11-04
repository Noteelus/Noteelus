package com.melanoxy.noteelus.notee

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

    // <red::text>
    data class Colored(override val start: Int, override val end: Int, val color: NoteeColor) : NoteeSpan()

    // [label](https://...) or a bare https://...
    data class Link(override val start: Int, override val end: Int, val url: String) : NoteeSpan()

}

// The colours of <red::text>, the ones the toolbar offers
enum class NoteeColor(val code: String) {
    Red("red"),
    Green("green"),
    Blue("blue")
}

// Reads the marks of a paragraph, a title, a quote or an item of a list. A mark that is not closed
// is shown as typed, and each line is read on its own: no mark runs over the end of its line
fun parseNoteeInline(text: String): NoteeInline = NoteeInlineParser(text).parse()

// What a web address cannot hold, as the platforms read it: an address stops before them
private const val NOT_IN_AN_ADDRESS = "\"<>\\^`{|}[]"

// What ends a sentence after a bare address, without being part of it
private const val PUNCTUATION_AFTER_AN_ADDRESS = ".,;:!?'"

// A mark inside this many styles is shown as typed: the reading goes one step deeper for each style
// it is inside, and the thread of a phone has little room for that
private const val MAX_DEPTH = 16

private class NoteeInlineParser(private val text: String) {

    private val shown = StringBuilder()
    private val spans = mutableListOf<NoteeSpan>()

    // Where a search for a closing mark found none, and up to where it looked: from there to that
    // limit, it would find none again. Without it, a line of marks that never close would take a
    // time that grows with its length squared
    private val noCloserFrom = mutableMapOf<String, Pair<Int, Int>>()

    // The ] of the last label that made no link, and the end of the text it was read in. Without it,
    // a run of [ before a ] would take a time that grows with its length squared
    private var noLinkBefore = -1 to -1

    // Where the mark of bold, italic or strike that opens at an offset is closed
    private val emphasisClosers = mutableMapOf<Int, Int>()

    // How many styles the text being read is inside
    private var depth = 0

    fun parse(): NoteeInline {
        var start = 0
        while (true) {
            var end = start
            while (!isNoteeLineEnd(text, end)) end++
            readLine(start, end)
            if (end == text.length) break
            // \n, \r\n and \r all end a line, and are shown as typed
            val next = if (text.startsWith("\r\n", end)) end + 2 else end + 1
            shown.append(text, end, next)
            start = next
        }
        return NoteeInline(shown.toString(), spans)
    }

    // Reads a line without its line break, once its marks of bold, italic and strike are paired
    private fun readLine(from: Int, to: Int) {
        pairEmphasis(from, to)
        read(from, to, canLink = true)
    }

    // Reads from until to into what is shown, its marks into styles. A link holds no other link
    private fun read(from: Int, to: Int, canLink: Boolean) {
        var index = from
        while (index < to) {
            index = readMarkAt(index, to, canLink) ?: run {
                shown.append(text[index])
                index + 1
            }
        }
    }

    // Reads what starts at index and gives where it ends, or null when nothing special starts there,
    // or when it is inside too many styles already
    private fun readMarkAt(index: Int, to: Int, canLink: Boolean): Int? = if (depth >= MAX_DEPTH) null else when (text[index]) {
        '\\' -> readEscape(index, to)
        '-' -> readArrow(index, to)
        '`' -> readCode(index, to)
        '*', '~' -> readEmphasis(index, to, canLink)
        '<' -> readColor(index, to, canLink)
        '[' -> if (canLink) readLink(index, to) else null
        'h', 'H' -> if (canLink) readAddress(index, to) else null
        else -> null
    }

    // Shows what read adds with a style over it. The styles are kept in the order they open
    private fun styled(span: (start: Int, end: Int) -> NoteeSpan, read: () -> Unit) {
        val position = spans.size
        val start = shown.length
        depth++
        read()
        depth--
        spans.add(position, span(start, shown.length))
    }

    // How many times the character at index follows itself, up to to
    private fun runLength(index: Int, to: Int): Int {
        var end = index
        while (end < to && text[end] == text[index]) end++
        return end - index
    }

    private fun isWordCharAt(index: Int) = text.getOrNull(index)?.isLetterOrDigit() == true

    private fun startsWithAt(prefix: String, index: Int, to: Int) =
        index + prefix.length <= to && text.startsWith(prefix, index, ignoreCase = true)

    // The closing mark that find looks for, from from to to, with what earlier searches found none
    private fun closerOf(mark: String, from: Int, to: Int, find: () -> Int?): Int? {
        noCloserFrom[mark]?.let { (start, limit) -> if (from >= start && to <= limit) return null }
        return find() ?: run {
            noCloserFrom[mark] = from to to
            null
        }
    }

    // ---- ESCAPE ----

    // A \ before a punctuation mark of ASCII shows the mark as typed, as \* or \$: as in markdown, the
    // mark then means nothing. Before any other character, a \ is a \
    private fun readEscape(index: Int, to: Int): Int? {
        if (!isEscapeAt(index, to)) return null
        shown.append(text[index + 1])
        return index + 2
    }

    private fun isEscapeAt(index: Int, to: Int) = text[index] == '\\' && index + 1 < to && text[index + 1] in ASCII_PUNCTUATION

    // ---- ARROW ----

    // -> and a space at the start of a line is shown as an arrow
    private fun readArrow(index: Int, to: Int): Int? {
        val isAtALineStart = index == 0 || text[index - 1] == '\n'
        if (!isAtALineStart || !startsWithAt("-> ", index, to)) return null
        shown.append('→')
        return index + 2
    }

    // ---- CODE ----

    // `code`, or ``code`` to hold a `. Nothing inside it is read
    private fun readCode(index: Int, to: Int): Int {
        val length = runLength(index, to)
        val after = codeEnd(index, length, to)
        if (after == null) {
            shown.append(text, index, index + length)
            return index + length
        }
        styled(NoteeSpan::Code) { shown.append(text, index + length, after - length) }
        return after
    }

    // Just after the backticks that close the code opened at index by length of them, or null when
    // none open there: a space after them, or no closing ones
    private fun codeEnd(index: Int, length: Int, to: Int): Int? {
        val from = index + length
        if (from >= to || text[from].isWhitespace()) return null
        val closing = closerOf("`$length", from, to) {
            var at = from
            while (at < to && !(text[at] == '`' && runLength(at, to) == length)) {
                at += if (text[at] == '`') runLength(at, to) else 1
            }
            at.takeIf { it < to }
        }
        return closing?.let { it + length }
    }

    // ---- BOLD, ITALIC, STRIKE ----

    // **bold**, *italic* and ~~strike~~, with what they hold, once pairEmphasis has paired
    // them. A mark it left alone, or whose pair is not in what is being read, is shown as typed
    private fun readEmphasis(index: Int, to: Int, canLink: Boolean): Int {
        val mark = text[index]
        val run = runLength(index, to)
        val length = if (run == 3) 2 else run // *** is ** with a * inside it
        val closing = emphasisClosers[index]?.takeIf { it + length <= to }
        if (closing == null) {
            shown.append(text, index, index + run)
            return index + run
        }
        styled({ start, end ->
            when {
                mark == '~' -> NoteeSpan.Strike(start, end)
                length == 2 -> NoteeSpan.Bold(start, end)
                else -> NoteeSpan.Italic(start, end)
            }
        }) { read(index + length, closing, canLink) }
        return closing + length
    }

    // Pairs the marks from from to to as markdown does: a mark that closes takes the nearest mark of
    // its kind still open before it, and the marks left open between them stay as typed. So in
    // **a **b** c only b is bold. A mark inside code pairs with none
    private fun pairEmphasis(from: Int, to: Int) {
        // Where the marks still open start, by kind
        val open = mutableMapOf<String, MutableList<Int>>()
        var at = from
        while (at < to) {
            when (text[at]) {
                '\\' -> at += if (isEscapeAt(at, to)) 2 else 1
                '`' -> {
                    val run = runLength(at, to)
                    at = codeEnd(at, run, to) ?: (at + run)
                }
                '*', '~' -> {
                    val run = runLength(at, to)
                    pairRun(at, run, from, to, open)
                    at += run
                }
                else -> at++
            }
        }
    }

    // Pairs the run of marks at at with the ones still open, or leaves it open. A mark opens before a
    // character that is not a space or a ), ] or }, and not just after a letter or a digit. It closes
    // the other way round: 2*3*4 and (*) stay as typed. A _ is no mark, so that name_of_variable stays
    // as typed too
    private fun pairRun(at: Int, run: Int, from: Int, to: Int, open: MutableMap<String, MutableList<Int>>) {
        val mark = text[at]
        val kinds = when {
            mark == '*' && run == 3 -> listOf("**", "*") // *** opens as ** with a * inside it
            mark == '*' && run <= 2 || mark == '~' && run == 2 -> listOf(text.substring(at, at + run))
            else -> return
        }
        val closes = at > from && !text[at - 1].isWhitespace() && text[at - 1] !in "([{" && !isWordCharAt(at + run)
        val opens = at + run < to && !text[at + run].isWhitespace() && text[at + run] !in ")]}" && !isWordCharAt(at - 1)

        // In a *** that closes, the kind opened last closes first
        val closed = if (!closes) emptyList() else {
            kinds.filter { open[it].orEmpty().isNotEmpty() }.sortedByDescending { open.getValue(it).last() }
        }
        var end = at
        closed.forEach { kind ->
            val opener = open.getValue(kind).let { it.removeAt(it.lastIndex) }
            emphasisClosers[opener] = end
            end += kind.length
            // The marks left open after it stay as typed
            open.values.forEach { openers ->
                while (openers.isNotEmpty() && openers.last() > opener) openers.removeAt(openers.lastIndex)
            }
        }
        if (closed.isEmpty() && opens) {
            var start = at
            kinds.forEach { kind ->
                open.getOrPut(kind) { mutableListOf() } += start
                start += kind.length
            }
        }
    }

    // ---- COLOURS ----

    // <red::text>, in one of the colours of the toolbar
    private fun readColor(index: Int, to: Int, canLink: Boolean): Int? {
        var nameEnd = index + 1
        while (nameEnd < to && text[nameEnd].isLetter()) nameEnd++
        val name = text.substring(index + 1, nameEnd)
        val color = NoteeColor.entries.firstOrNull { it.code.equals(name, ignoreCase = true) } ?: return null
        if (!startsWithAt("::", nameEnd, to)) return null

        val from = nameEnd + 2
        val closing = closerOf(">", from, to) { (from until to).firstOrNull { text[it] == '>' } } ?: return null
        if (closing == from) return null
        styled({ start, end -> NoteeSpan.Colored(start, end, color) }) { read(from, closing, canLink) }
        return closing + 1
    }

    // ---- LINKS ----

    // [label](https://...): the label is read for its marks, the address must be a web one
    private fun readLink(index: Int, to: Int): Int? {
        // A [ before the ] of a label that made no link makes none either: its label ends at that ]
        if (index < noLinkBefore.first && to == noLinkBefore.second) return null
        val labelEnd = closerOf("]", index + 1, to) { (index + 1 until to).firstOrNull { text[it] == ']' } } ?: return null
        val closingBracket = linkEnd(labelEnd, to)
        if (labelEnd == index + 1 || closingBracket == null) {
            noLinkBefore = labelEnd to to
            return null
        }

        val address = text.substring(labelEnd + 2, closingBracket).withSchemeInSmallLetters()
        styled({ start, end -> NoteeSpan.Link(start, end, address) }) { read(index + 1, labelEnd, canLink = false) }
        return closingBracket + 1
    }

    // Where the ) is that ends the web address in brackets just after the ] of a label, or null when
    // no such address follows it
    private fun linkEnd(labelEnd: Int, to: Int): Int? {
        if (!startsWithAt("(", labelEnd + 1, to)) return null
        val closingBracket = addressEnd(labelEnd + 2, to)
        val isAWebAddress = startsWithAt(")", closingBracket, to) && text.substring(labelEnd + 2, closingBracket).isWebAddress()
        return closingBracket.takeIf { isAWebAddress }
    }

    // An address on its own, as https://example.com, without the dot or the comma after it
    private fun readAddress(index: Int, to: Int): Int? {
        val hasAScheme = startsWithAt("http://", index, to) || startsWithAt("https://", index, to)
        if (!hasAScheme || isWordCharAt(index - 1)) return null
        var stop = addressEnd(index, to)
        while (stop > index && text[stop - 1] in PUNCTUATION_AFTER_AN_ADDRESS) stop--
        val address = text.substring(index, stop)
        if (!address.isWebAddress()) return null

        styled({ start, end -> NoteeSpan.Link(start, end, address.withSchemeInSmallLetters()) }) { shown.append(address) }
        return stop
    }

    // Where the address that starts at index ends: at a space, at a character an address cannot
    // hold, or at a ) that closes no ( of the address
    private fun addressEnd(index: Int, to: Int): Int {
        var end = index
        var openBrackets = 0
        while (end < to) {
            val char = text[end]
            if (char.isWhitespace() || char in NOT_IN_AN_ADDRESS) break
            if (char == '(') openBrackets++
            if (char == ')') {
                if (openBrackets == 0) break
                openBrackets--
            }
            end++
        }
        return end
    }

    // http:// or https:// and something after it: no other kind of address opens from a note
    private fun String.isWebAddress(): Boolean {
        val scheme = listOf("https://", "http://").firstOrNull { startsWith(it, ignoreCase = true) } ?: return false
        return length > scheme.length
    }

    // The web address with its scheme in small letters, for the link to open. Android finds what
    // opens a link by its scheme in small letters only, and a phone keyboard types Https:// at the
    // start of a line
    private fun String.withSchemeInSmallLetters() = substringBefore("://").lowercase() + "://" + substringAfter("://")
}
