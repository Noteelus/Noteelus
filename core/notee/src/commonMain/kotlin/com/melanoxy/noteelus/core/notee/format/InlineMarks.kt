package com.melanoxy.noteelus.core.notee.format

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.core.notee.NoteeColor
import com.melanoxy.noteelus.core.notee.NoteeInline
import com.melanoxy.noteelus.core.notee.NoteeShownMap
import com.melanoxy.noteelus.core.notee.NoteeSpan
import com.melanoxy.noteelus.core.notee.noteeShownStylesOf
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import com.melanoxy.noteelus.core.notee.parseNoteeInlineWithMap
import com.melanoxy.noteelus.core.common.normalizeHexColor

// The colours the toolbar offers for text coloring, written :red[text], :green[text], :blue[text], or :c-rrggbb[text].
sealed class TextColor(val code: String) {
    data object Red : TextColor("red")
    data object Green : TextColor("green")
    data object Blue : TextColor("blue")
    data class Custom(val hex: String) : TextColor("c-${(normalizeHexColor(hex) ?: "#EA312C").removePrefix("#").lowercase()}") {
        override fun equals(other: Any?): Boolean =
            other is Custom && code.equals(other.code, ignoreCase = true)

        override fun hashCode(): Int = code.lowercase().hashCode()
    }

    val name: String get() = code

    companion object {
        val entries: List<TextColor> by lazy { listOf(Red, Green, Blue) }

        fun fromCode(raw: String?): TextColor? = NoteeColor.fromCode(raw)?.let {
            when (it) {
                NoteeColor.Red -> Red
                NoteeColor.Green -> Green
                NoteeColor.Blue -> Blue
                is NoteeColor.Custom -> Custom(it.hex)
            }
        }
    }
}

private fun enclosingColorCode(text: String, innerStart: Int, innerEnd: Int): Pair<String, Int>? {
    if (text.getOrNull(innerEnd) != ']' || innerStart < 3) return null
    val openBracket = innerStart - 1
    if (text[openBracket] != '[') return null
    val colon = text.lastIndexOf(':', openBracket - 1)
    if (colon < 0 || !isValidDirectiveOpener(text, colon)) return null
    val name = text.substring(colon + 1, openBracket).lowercase()
    if (NoteeColor.fromCode(name) == null) return null
    return name to (innerStart - colon)
}

private fun innerColorCode(slice: String): String? {
    if (!slice.startsWith(":") || !slice.endsWith("]")) return null
    val openBracket = slice.indexOf('[')
    if (openBracket <= 1) return null
    val name = slice.substring(1, openBracket).lowercase()
    return name.takeIf { NoteeColor.fromCode(it) != null }
}

// ---- Public functions for the inline mark buttons ----

// Toggles bold (**text**) around the selection or the word under the cursor.
fun TextAndSelection.toggleBold(): TextAndSelection =
    toggleInlineMark(this, MarkKind.Bold)

// Toggles italic (*text*) around the selection or the word under the cursor. Never _.
fun TextAndSelection.toggleItalic(): TextAndSelection =
    toggleInlineMark(this, MarkKind.Italic)

// Toggles strikethrough (~~text~~) around the selection or the word under the cursor.
fun TextAndSelection.toggleStrikethrough(): TextAndSelection =
    toggleInlineMark(this, MarkKind.Strikethrough)

// Toggles underline (:u[text]) around the selection or the word under the cursor.
fun TextAndSelection.toggleUnderline(): TextAndSelection =
    toggleInlineMark(this, MarkKind.Underline)

// Toggles highlight (:hl[text]) around the selection or the word under the cursor.
fun TextAndSelection.toggleHighlight(): TextAndSelection =
    toggleInlineMark(this, MarkKind.Highlight)

// Toggles text color (:red[text], etc.) around the selection or the word under the cursor.
fun TextAndSelection.toggleTextColor(color: TextColor): TextAndSelection =
    toggleInlineMark(this, MarkKind.Color(color))

// ---- Internal implementation ----

private sealed class MarkKind {
    data object Bold : MarkKind()
    data object Italic : MarkKind()
    data object Strikethrough : MarkKind()
    data object Underline : MarkKind()
    data object Highlight : MarkKind()
    data class Color(val color: TextColor) : MarkKind()
}

// A space in Notee: space, tab, no-break space, or narrow no-break space.
private fun Char.isNoteeSpace(): Boolean =
    this == ' ' || this == '\t' || this == '\u00A0' || this == '\u202F'

// Verifies that a directive opener (:name[) is preceded by line start or a non-word, non-escape character.
private fun isValidDirectiveOpener(text: String, colonOffset: Int): Boolean {
    if (colonOffset == 0) return true
    val before = text[colonOffset - 1]
    return !before.isLetterOrDigit() && before != ':' && before != '\\'
}

// Finds the maximal run of letter or digit characters around the cursor.
private fun findWordAt(text: String, cursor: Int): IntRange? {
    if (text.isEmpty()) return null
    if (cursor < text.length && text[cursor].isLetterOrDigit()) {
        var start = cursor
        while (start > 0 && text[start - 1].isLetterOrDigit()) start--
        var end = cursor
        while (end < text.length && text[end].isLetterOrDigit()) end++
        return start until end
    }
    if (cursor > 0 && text[cursor - 1].isLetterOrDigit()) {
        var start = cursor - 1
        while (start > 0 && text[start - 1].isLetterOrDigit()) start--
        var end = cursor
        while (end < text.length && text[end].isLetterOrDigit()) end++
        return start until end
    }
    return null
}

// Counts identical runs of 1 to 3 asterisks immediately hugging start..end on both sides.
// 2*3*4 style text is not treated as marks when preceded or followed by word characters.
private fun countStarsAround(text: String, start: Int, end: Int): Int {
    var left = 0
    while (start - 1 - left >= 0 && text[start - 1 - left] == '*') left++
    var right = 0
    while (end + right < text.length && text[end + right] == '*') right++
    if (left == right && left in 1..3) {
        val precededByWord = start - left > 0 && text[start - left - 1].isLetterOrDigit()
        val followedByWord = end + right < text.length && text[end + right].isLetterOrDigit()
        if (precededByWord || followedByWord) return 0
        return left
    }
    return 0
}

// Counts identical runs of 1 to 3 asterisks on both outer edges inside a selected text.
private fun countStarsInside(text: String): Int {
    var left = 0
    while (left < text.length && text[left] == '*') left++
    var right = 0
    while (right < text.length && text[text.length - 1 - right] == '*') right++
    if (left == right && left in 1..3 && text.length >= left * 2) {
        return left
    }
    return 0
}

// Expands a word's bounds to include any immediate inner marks (stars or tildes).
private fun findEnclosingRange(text: String, wordStart: Int, wordEnd: Int): Pair<Int, Int> {
    var start = wordStart
    var end = wordEnd
    val stars = countStarsAround(text, start, end)
    if (stars in 1..3) {
        start -= stars
        end += stars
    }
    if (start >= 2 && text.substring(start - 2, start) == "~~" &&
        end + 2 <= text.length && text.substring(end, end + 2) == "~~" &&
        text.getOrNull(start - 3) != '~' && text.getOrNull(end + 2) != '~'
    ) {
        start -= 2
        end += 2
    }
    return start to end
}

// A toggle as the toolbar, its keys and the pane run it. It writes nothing that puts a mark inside a
// mark of its kind, as **a ***b*** c**: what writeInlineMark cannot write otherwise is not written.
// Nor marks around a text that change nothing it shows. A toggle that only takes marks out is
// written, and so is the empty pair at a caret by no word, which shows nothing until typed in
private fun toggleInlineMark(target: TextAndSelection, kind: MarkKind): TextAndSelection {
    val result = writeInlineMark(target, kind)
    if (result === Unwritten) return target
    if (result.text == target.text) return result
    val (linesBefore, linesAfter) = touchedLines(target.text, result.text)
    val before = parseNoteeInline(linesBefore)
    val after = parseNoteeInline(linesAfter)
    if (nestedMarksOf(after) > nestedMarksOf(before)) return target
    val addsMarks = result.text.length > target.text.length
    if (addsMarks && actsOnText(target) && after.text == before.text && noteeShownStylesOf(after) == noteeShownStylesOf(before)) return target
    return result
}

// What a toggle that writes nothing gives back to toggleInlineMark, which gives back what it was given
private val Unwritten = TextAndSelection("", TextRange.Zero)

// Whether a toggle acts on a text: a selection with more than spaces, or a caret on a word
private fun actsOnText(target: TextAndSelection): Boolean {
    val text = target.text
    val from = target.selection.min.coerceIn(0, text.length)
    val to = target.selection.max.coerceIn(0, text.length)
    return text.substring(from, to).any { !it.isNoteeSpace() } || findWordAt(text, from) != null
}

// The lines a change touched, before and after it: a mark never runs over the end of its line, so
// they alone read differently
private fun touchedLines(before: String, after: String): Pair<String, String> {
    val most = minOf(before.length, after.length)
    var start = 0
    while (start < most && before[start] == after[start]) start++
    var kept = 0
    while (kept < most - start && before[before.length - 1 - kept] == after[after.length - 1 - kept]) kept++
    while (start > 0 && before[start - 1] != '\n' && before[start - 1] != '\r') start--
    while (kept > 0 && before[before.length - kept] != '\n' && before[before.length - kept] != '\r') kept--
    return before.substring(start, before.length - kept) to after.substring(start, after.length - kept)
}

// How many spans of bold, italic, strike, underline, highlight or a colour lie inside a span of the
// same style, as the b of **a **b** c** or of :red[a :red[b] c]
private fun nestedMarksOf(inline: NoteeInline): Int = inline.spans
    .filter { it.end > it.start }
    .mapNotNull { span -> markStyleOf(span)?.let { it to span } }
    .groupBy({ it.first }, { it.second })
    .values.sumOf { spans ->
        var reach = -1
        spans.sortedWith(compareBy<NoteeSpan> { it.start }.thenByDescending { it.end }).count { span ->
            (span.end <= reach).also { reach = maxOf(reach, span.end) }
        }
    }

// The style of a span of a toolbar mark, as noteeShownStylesOf tells it, or null for any other span
private fun markStyleOf(span: NoteeSpan): Any? = when (span) {
    is NoteeSpan.Colored -> span.color
    is NoteeSpan.Bold, is NoteeSpan.Italic, is NoteeSpan.Strike, is NoteeSpan.Underline, is NoteeSpan.Highlight -> span::class
    else -> null
}

// The style a mark gives, as noteeShownStylesOf tells it
private fun MarkKind.style(): Any = when (this) {
    is MarkKind.Bold -> NoteeSpan.Bold::class
    is MarkKind.Italic -> NoteeSpan.Italic::class
    is MarkKind.Strikethrough -> NoteeSpan.Strike::class
    is MarkKind.Underline -> NoteeSpan.Underline::class
    is MarkKind.Highlight -> NoteeSpan.Highlight::class
    is MarkKind.Color -> NoteeColor.fromCode(color.code) ?: NoteeColor.Red
}

// ---- A mark taken out of part of its span ----

// A pair of marks of a line as Notee reads it: where its opening mark and its closing one are in the
// line, the style it gives (null for code and a link), and the characters it shows
private class MarkPair(
    val openFrom: Int,
    val openTo: Int,
    val closeFrom: Int,
    val closeTo: Int,
    val style: Any?,
    val shownStart: Int,
    val shownEnd: Int,
)

// The line of the part from start until end, read: what it shows, its pairs of marks, and the
// characters shown from..to that come from the part
private class LineRead(text: String, start: Int, end: Int) {
    val lineStart: Int
    val lineEnd: Int
    val line: String
    val inline: NoteeInline
    val map: NoteeShownMap
    val pairs: List<MarkPair>
    val from: Int
    val to: Int

    init {
        var first = start
        while (first > 0 && text[first - 1] != '\n' && text[first - 1] != '\r') first--
        var last = end
        while (last < text.length && text[last] != '\n' && text[last] != '\r') last++
        lineStart = first
        lineEnd = last
        line = text.substring(first, last)
        val read = parseNoteeInlineWithMap(line)
        inline = read.first
        map = read.second
        pairs = map.styles.map { (openFrom, openTo, closeFrom, closeTo) ->
            val opener = line.substring(openFrom, openTo)
            val style: Any? = when {
                opener == "**" -> NoteeSpan.Bold::class
                opener == "*" -> NoteeSpan.Italic::class
                opener == "~~" -> NoteeSpan.Strike::class
                opener.startsWith(':') -> when (val name = opener.substring(1, opener.length - 1).lowercase()) {
                    "u" -> NoteeSpan.Underline::class
                    "hl" -> NoteeSpan.Highlight::class
                    else -> NoteeColor.fromCode(name)
                }
                else -> null
            }
            MarkPair(openFrom, openTo, closeFrom, closeTo, style, shownAt(openTo), shownAt(closeFrom))
        }
        from = shownAt(start - first)
        var until = from
        while (until < map.size && map.sourceEnd(until) <= end - first) until++
        to = until
    }

    // The first character shown from at on in the line
    private fun shownAt(at: Int): Int {
        var index = 0
        while (index < map.size && map.sourceStart(index) < at) index++
        return index
    }

    // The spans of the mark that hold every character of the part
    fun holdersOf(kind: MarkKind): List<MarkPair> =
        if (from >= to) emptyList() else pairs.filter { it.style == kind.style() && it.shownStart <= from && to <= it.shownEnd }

    // Where a mark may go before the character shown at index, or at the end of the line: straight
    // inside span, past the marks that close before that character, before those that open on it.
    // Null when each place there is inside another pair, as when the character is the second word of
    // a link, or a bold word inside italic
    fun placeIn(span: MarkPair, index: Int): Int? {
        val first = maxOf(if (index > 0) map.sourceEnd(index - 1) else 0, span.openTo)
        val last = minOf(if (index < map.size) map.sourceStart(index) else line.length, span.closeFrom)
        val inner = pairs.filter { it !== span && it.openFrom >= span.openTo && it.closeTo <= span.closeFrom }
        return (first..last).firstOrNull { at -> inner.none { at > it.openFrom && at < it.closeTo } }
    }
}

// Whether a span of the mark holds the whole part from start until end of a line
private fun isInsideSpanOf(text: String, start: Int, end: Int, kind: MarkKind): Boolean =
    LineRead(text, start, end).holdersOf(kind).isNotEmpty()

// Whether a span of the mark shares a character with the part from start until end of a line
private fun touchesSpanOf(text: String, start: Int, end: Int, kind: MarkKind): Boolean {
    val read = LineRead(text, start, end)
    return read.pairs.any { it.style == kind.style() && it.shownStart < read.to && read.from < it.shownEnd }
}

// Another colour right around or inside a part that a span of the asked colour holds, as :blue[b] in
// :red[a :blue[b] c] with red asked: whether written, that colour taken out, shows the line the same,
// the part without that colour, so in the asked one. Else the colour is renamed, as before
private fun dropsTheOtherColour(text: String, start: Int, end: Int, kind: MarkKind, other: String, written: String): Boolean =
    isInsideSpanOf(text, start, end, kind) &&
        showsTheSame(text, start, end, written) { styles -> styles - (NoteeColor.fromCode(other) ?: return@showsTheSame styles) }

// A part of a line wholly inside a span of the mark, as b in **a b c**: the mark is taken out of the
// part, closed before it and opened again after it, the spaces between outside the marks, so that
// each still opens and closes as Notee reads it: **a** b **c**. A side with nothing but spaces keeps
// no mark. The selection covers the same characters shown; a caret stays where it was among them.
// Null when no span of the mark holds the part. Unwritten when the line, once written, would not
// show the same text with the mark gone from the part alone: another mark, a link or a value cut by
// the split, a mark Notee would not read where it has to go, or a span of the mark inside another
private fun splitOut(text: String, start: Int, end: Int, kind: MarkKind, caret: Int? = null): TextAndSelection? {
    val read = LineRead(text, start, end)
    val holders = read.holdersOf(kind)
    val span = holders.singleOrNull() ?: return if (holders.isEmpty()) null else Unwritten
    val line = read.line
    val shown = read.inline.text
    val opening = line.substring(span.openFrom, span.openTo)
    val wholeClosing = line.substring(span.closeFrom, span.closeTo)
    // A directive's {attributes} stay with its last part
    val closing = if (opening.startsWith(':')) "]" else wholeClosing
    var leftEnd = read.from
    while (leftEnd > span.shownStart && shown[leftEnd - 1].isNoteeSpace() && !read.map.isAtomic(leftEnd - 1)) leftEnd--
    var rightStart = read.to
    while (rightStart < span.shownEnd && shown[rightStart].isNoteeSpace() && !read.map.isAtomic(rightStart)) rightStart++
    val keepsLeft = leftEnd > span.shownStart
    val keepsRight = rightStart < span.shownEnd

    // Each change of the line: from, to, and what is written there
    val changes = mutableListOf<Triple<Int, Int, String>>()
    if (keepsLeft) {
        val at = read.placeIn(span, leftEnd) ?: return Unwritten
        changes += Triple(at, at, if (keepsRight) closing else wholeClosing)
    } else {
        changes += Triple(span.openFrom, span.openTo, "")
    }
    if (keepsRight) {
        val at = read.placeIn(span, rightStart) ?: return Unwritten
        changes += Triple(at, at, opening)
    } else {
        changes += Triple(span.closeFrom, span.closeTo, "")
    }
    val written = StringBuilder(line)
    changes.sortedByDescending { it.first }.forEach { (from, to, mark) -> written.setRange(from, to, mark) }
    val newLine = written.toString()

    // The line shows the same text, and every character the same styles but the part and the spaces
    // around it, which lose the mark
    val (after, map) = parseNoteeInlineWithMap(newLine)
    val stylesBefore = noteeShownStylesOf(read.inline)
    val stylesAfter = noteeShownStylesOf(after)
    val style = kind.style()
    val isRight = after.text == shown && stylesAfter.indices.all { index ->
        stylesAfter[index] == if (index in leftEnd until rightStart) stylesBefore[index] - style else stylesBefore[index]
    }
    if (!isRight) return Unwritten

    val offset = read.lineStart
    val selection = if (caret != null) {
        val shownCaret = (0 until read.map.size).count { read.map.sourceEnd(it) <= caret - offset }.coerceIn(read.from, read.to)
        TextRange(offset + if (shownCaret > read.from) map.sourceEnd(shownCaret - 1) else map.sourceStart(read.from))
    } else {
        TextRange(offset + map.sourceStart(read.from), offset + map.sourceEnd(read.to - 1))
    }
    return TextAndSelection(text.substring(0, offset) + newLine + text.substring(read.lineEnd), selection)
}

// The spans of the mark wholly inside a part of a line, as **b** in a part a **b** c: their marks
// are taken out, so that the mark then goes once around the whole part, never around itself. The
// text without them and the part in it; null when no span of the mark is inside the part; Unwritten
// when the line, without them, would not show the same text with the mark gone from them alone
private fun withoutSpansInside(text: String, start: Int, end: Int, kind: MarkKind): TextAndSelection? {
    val read = LineRead(text, start, end)
    if (read.from >= read.to) return null
    val style = kind.style()
    val inside = read.pairs.filter { it.style == style && it.shownStart >= read.from && it.shownEnd <= read.to }
    if (inside.isEmpty()) return null
    val cuts = inside.flatMap { listOf(it.openFrom until it.openTo, it.closeFrom until it.closeTo) }
    val written = StringBuilder(read.line)
    cuts.sortedByDescending { it.first }.forEach { written.deleteRange(it.first, it.last + 1) }
    val (after, _) = parseNoteeInlineWithMap(written.toString())
    val stylesBefore = noteeShownStylesOf(read.inline)
    val stylesAfter = noteeShownStylesOf(after)
    val isRight = after.text == read.inline.text && stylesAfter.indices.all { index ->
        stylesAfter[index] == if (inside.any { index in it.shownStart until it.shownEnd }) stylesBefore[index] - style else stylesBefore[index]
    }
    if (!isRight) return Unwritten
    // Where an offset of the line goes once the cuts are out
    fun moved(at: Int) = at - cuts.sumOf { cut -> (minOf(at, cut.last + 1) - cut.first).coerceAtLeast(0) }
    val offset = read.lineStart
    return TextAndSelection(
        text.substring(0, offset) + written + text.substring(read.lineEnd),
        TextRange(offset + moved(start - offset), offset + moved(end - offset)),
    )
}

// Whether the line of the part from start until end, once written, shows the same text, the part
// with the mark and every other character the styles it had
private fun marksThePart(text: String, start: Int, end: Int, written: String, kind: MarkKind): Boolean =
    showsTheSame(text, start, end, written) { styles -> styles + kind.style() }

// Whether the line of the part from start until end, once written, shows the same text, each
// character of the part the styles part makes of those it had, and every other one those it had
private fun showsTheSame(text: String, start: Int, end: Int, written: String, part: (Set<Any>) -> Set<Any>): Boolean {
    val read = LineRead(text, start, end)
    var lineEnd = read.lineStart
    while (lineEnd < written.length && written[lineEnd] != '\n' && written[lineEnd] != '\r') lineEnd++
    if (written.length - lineEnd != text.length - read.lineEnd) return false
    val after = parseNoteeInline(written.substring(read.lineStart, lineEnd))
    val stylesBefore = noteeShownStylesOf(read.inline)
    val stylesAfter = noteeShownStylesOf(after)
    return after.text == read.inline.text && stylesAfter.indices.all { index ->
        stylesAfter[index] == if (index in read.from until read.to) part(stylesBefore[index]) else stylesBefore[index]
    }
}

// Master dispatch function for toggling an inline mark.
private fun writeInlineMark(target: TextAndSelection, kind: MarkKind): TextAndSelection {
    val text = target.text
    var selStart = minOf(target.selection.start, target.selection.end).coerceIn(0, text.length)
    var selEnd = maxOf(target.selection.start, target.selection.end).coerceIn(0, text.length)

    // Ensure surrogate pairs are never split
    if (selStart > 0 && selStart < text.length && text[selStart - 1].isHighSurrogate() && text[selStart].isLowSurrogate()) {
        selStart--
    }
    if (selEnd > 0 && selEnd < text.length && text[selEnd - 1].isHighSurrogate() && text[selEnd].isLowSurrogate()) {
        selEnd++
    }

    // Multiline selection check
    val selectedSlice = text.substring(selStart, selEnd)
    if ('\n' in selectedSlice || '\r' in selectedSlice) {
        return toggleMultiline(text, selStart, selEnd, kind)
    }

    // Collapsed cursor
    if (selStart == selEnd) {
        return toggleCollapsed(text, selStart, kind)
    }

    // A selected part that is only spaces behaves like the cursor at its start.
    if (selectedSlice.all { it.isNoteeSpace() }) {
        return toggleCollapsed(text, selStart, kind)
    }

    // Single-line selection with non-spaces:
    // 1. Trim spaces at both ends of the selected part
    var start = selStart
    var end = selEnd
    while (start < end && text[start].isNoteeSpace()) start++
    while (end > start && text[end - 1].isNoteeSpace()) end--

    // 2. Expand to word boundaries if adjacent to a letter or digit
    var lineStart = start
    while (lineStart > 0 && text[lineStart - 1] != '\n' && text[lineStart - 1] != '\r') lineStart--
    var lineEnd = end
    while (lineEnd < text.length && text[lineEnd] != '\n' && text[lineEnd] != '\r') lineEnd++

    if (start > lineStart && text[start - 1].isLetterOrDigit()) {
        while (start > lineStart && text[start - 1].isLetterOrDigit()) {
            start--
        }
    }
    if (end < lineEnd && text[end].isLetterOrDigit()) {
        while (end < lineEnd && text[end].isLetterOrDigit()) {
            end++
        }
    }

    // Ensure surrogate pairs are never split
    if (start > lineStart && start < lineEnd && text[start - 1].isHighSurrogate() && text[start].isLowSurrogate()) {
        start--
    }
    if (end > lineStart && end < lineEnd && text[end - 1].isHighSurrogate() && text[end].isLowSurrogate()) {
        end++
    }

    return toggleSingleLine(text, start, end, kind)
}

// Handles collapsed cursor: acts on word under cursor, removes empty mark, or inserts empty mark.
private fun toggleCollapsed(text: String, pos: Int, kind: MarkKind): TextAndSelection {
    // 1. Check if the cursor is sitting between the two halves of an empty mark.
    when (kind) {
        is MarkKind.Bold -> {
            var leftStars = 0
            while (pos - 1 - leftStars >= 0 && text[pos - 1 - leftStars] == '*') leftStars++
            var rightStars = 0
            while (pos + rightStars < text.length && text[pos + rightStars] == '*') rightStars++
            if (leftStars == rightStars && leftStars in 2..3) {
                // Removing bold from empty pair
                val newText = text.removeRange(pos, pos + 2).removeRange(pos - 2, pos)
                return TextAndSelection(newText, TextRange(pos - 2))
            }
        }
        is MarkKind.Italic -> {
            var leftStars = 0
            while (pos - 1 - leftStars >= 0 && text[pos - 1 - leftStars] == '*') leftStars++
            var rightStars = 0
            while (pos + rightStars < text.length && text[pos + rightStars] == '*') rightStars++
            if (leftStars == rightStars && (leftStars == 1 || leftStars == 3)) {
                // Removing italic from empty pair
                val newText = text.removeRange(pos, pos + 1).removeRange(pos - 1, pos)
                return TextAndSelection(newText, TextRange(pos - 1))
            } else if (leftStars == rightStars && leftStars == 2) {
                // Adding italic to empty bold pair gives ***|***
                val newText = text.substring(0, pos - 2) + "***" + "***" + text.substring(pos + 2)
                return TextAndSelection(newText, TextRange(pos + 1))
            }
        }
        is MarkKind.Strikethrough -> {
            if (pos >= 2 && pos + 2 <= text.length &&
                text.substring(pos - 2, pos) == "~~" && text.substring(pos, pos + 2) == "~~" &&
                text.getOrNull(pos - 3) != '~' && text.getOrNull(pos + 2) != '~'
            ) {
                val newText = text.removeRange(pos, pos + 2).removeRange(pos - 2, pos)
                return TextAndSelection(newText, TextRange(pos - 2))
            }
        }
        is MarkKind.Underline -> {
            if (pos >= 3 && pos < text.length && text.substring(pos - 3, pos) == ":u[" && text[pos] == ']' &&
                isValidDirectiveOpener(text, pos - 3)
            ) {
                val newText = text.removeRange(pos, pos + 1).removeRange(pos - 3, pos)
                return TextAndSelection(newText, TextRange(pos - 3))
            }
        }
        is MarkKind.Highlight -> {
            if (pos >= 4 && pos < text.length && text.substring(pos - 4, pos) == ":hl[" && text[pos] == ']' &&
                isValidDirectiveOpener(text, pos - 4)
            ) {
                val newText = text.removeRange(pos, pos + 1).removeRange(pos - 4, pos)
                return TextAndSelection(newText, TextRange(pos - 4))
            }
        }
        is MarkKind.Color -> {
            val targetColor = kind.color.name.lowercase()
            for (c in listOf("red", "green", "blue")) {
                val opener = ":$c["
                if (pos >= opener.length && pos < text.length &&
                    text.substring(pos - opener.length, pos) == opener && text[pos] == ']' &&
                    isValidDirectiveOpener(text, pos - opener.length)
                ) {
                    if (c == targetColor) {
                        // Same color removes it
                        val newText = text.removeRange(pos, pos + 1).removeRange(pos - opener.length, pos)
                        return TextAndSelection(newText, TextRange(pos - opener.length))
                    } else {
                        // Different color replaces the name only
                        val newOpener = ":$targetColor["
                        val newText = text.substring(0, pos - opener.length) + newOpener + text.substring(pos)
                        val delta = newOpener.length - opener.length
                        return TextAndSelection(newText, TextRange(pos + delta))
                    }
                }
            }
        }
    }

    // 2. Check if cursor is on a word.
    val wordRange = findWordAt(text, pos)
    if (wordRange == null) {
        // Outside a word: insert empty pair with cursor between the two halves.
        val (opener, closer) = when (kind) {
            is MarkKind.Bold -> "**" to "**"
            is MarkKind.Italic -> "*" to "*"
            is MarkKind.Strikethrough -> "~~" to "~~"
            is MarkKind.Underline -> ":u[" to "]"
            is MarkKind.Highlight -> ":hl[" to "]"
            is MarkKind.Color -> ":${kind.color.name.lowercase()}[" to "]"
        }
        val newText = text.substring(0, pos) + opener + closer + text.substring(pos)
        return TextAndSelection(newText, TextRange(pos + opener.length))
    }

    // 3. Word under cursor: apply or remove mark around the word.
    val wordStart = wordRange.first
    val wordEnd = wordRange.last + 1
    val (innerStart, innerEnd) = findEnclosingRange(text, wordStart, wordEnd)

    // A word inside a span of the mark, with none of its marks right around it: the mark leaves the
    // word. A colour right around it is dealt with below
    val hugged = when (kind) {
        is MarkKind.Bold, is MarkKind.Italic, is MarkKind.Strikethrough -> isLinePartMarkedAround(text, wordStart, wordEnd, kind)
        is MarkKind.Underline, is MarkKind.Highlight -> isLinePartMarkedAround(text, innerStart, innerEnd, kind)
        is MarkKind.Color -> enclosingColorCode(text, innerStart, innerEnd) != null
    }
    if (!hugged) splitOut(text, wordStart, wordEnd, kind, caret = pos)?.let { return it }

    return when (kind) {
        is MarkKind.Bold -> {
            val stars = countStarsAround(text, wordStart, wordEnd)
            if (stars in 2..3) {
                // Remove bold (2 stars on each side)
                val newText = text.removeRange(wordEnd, wordEnd + 2).removeRange(wordStart - 2, wordStart)
                TextAndSelection(newText, TextRange(pos - 2))
            } else if (stars == 1) {
                // Italic is present: add 2 stars on each side to make it ***word***
                val newText = text.substring(0, wordStart - 1) + "***" + text.substring(wordStart, wordEnd) + "***" + text.substring(wordEnd + 1)
                TextAndSelection(newText, TextRange(pos + 2))
            } else {
                // Add bold
                val newText = text.substring(0, wordStart) + "**" + text.substring(wordStart, wordEnd) + "**" + text.substring(wordEnd)
                TextAndSelection(newText, TextRange(pos + 2))
            }
        }
        is MarkKind.Italic -> {
            val stars = countStarsAround(text, wordStart, wordEnd)
            if (stars == 1 || stars == 3) {
                // Remove italic (1 star on each side)
                val newText = text.removeRange(wordEnd, wordEnd + 1).removeRange(wordStart - 1, wordStart)
                TextAndSelection(newText, TextRange(pos - 1))
            } else if (stars == 2) {
                // Bold is present: add 1 star on each side to make it ***word***
                val newText = text.substring(0, wordStart - 2) + "***" + text.substring(wordStart, wordEnd) + "***" + text.substring(wordEnd + 2)
                TextAndSelection(newText, TextRange(pos + 1))
            } else {
                // Add italic
                val newText = text.substring(0, wordStart) + "*" + text.substring(wordStart, wordEnd) + "*" + text.substring(wordEnd)
                TextAndSelection(newText, TextRange(pos + 1))
            }
        }
        is MarkKind.Strikethrough -> {
            if (wordStart >= 2 && text.substring(wordStart - 2, wordStart) == "~~" &&
                wordEnd + 2 <= text.length && text.substring(wordEnd, wordEnd + 2) == "~~" &&
                text.getOrNull(wordStart - 3) != '~' && text.getOrNull(wordEnd + 2) != '~'
            ) {
                val newText = text.removeRange(wordEnd, wordEnd + 2).removeRange(wordStart - 2, wordStart)
                TextAndSelection(newText, TextRange(pos - 2))
            } else {
                val newText = text.substring(0, wordStart) + "~~" + text.substring(wordStart, wordEnd) + "~~" + text.substring(wordEnd)
                TextAndSelection(newText, TextRange(pos + 2))
            }
        }
        is MarkKind.Underline -> {
            if (innerStart >= 3 && text.substring(innerStart - 3, innerStart) == ":u[" &&
                text.getOrNull(innerEnd) == ']' && isValidDirectiveOpener(text, innerStart - 3)
            ) {
                val newText = text.removeRange(innerEnd, innerEnd + 1).removeRange(innerStart - 3, innerStart)
                TextAndSelection(newText, TextRange(pos - 3))
            } else {
                val newText = text.substring(0, innerStart) + ":u[" + text.substring(innerStart, innerEnd) + "]" + text.substring(innerEnd)
                TextAndSelection(newText, TextRange(pos + 3))
            }
        }
        is MarkKind.Highlight -> {
            if (innerStart >= 4 && text.substring(innerStart - 4, innerStart) == ":hl[" &&
                text.getOrNull(innerEnd) == ']' && isValidDirectiveOpener(text, innerStart - 4)
            ) {
                val newText = text.removeRange(innerEnd, innerEnd + 1).removeRange(innerStart - 4, innerStart)
                TextAndSelection(newText, TextRange(pos - 4))
            } else {
                val newText = text.substring(0, innerStart) + ":hl[" + text.substring(innerStart, innerEnd) + "]" + text.substring(innerEnd)
                TextAndSelection(newText, TextRange(pos + 4))
            }
        }
        is MarkKind.Color -> {
            val targetColor = kind.color.code.lowercase()
            val found = enclosingColorCode(text, innerStart, innerEnd)
            val existingColor = found?.first
            val openerLen = found?.second ?: 0

            val removed = if (existingColor != null) text.removeRange(innerEnd, innerEnd + 1).removeRange(innerStart - openerLen, innerStart) else text
            // Another colour inside a span of this one: it goes, and the word shows this one
            if (existingColor == targetColor || existingColor != null && dropsTheOtherColour(text, innerStart, innerEnd, kind, existingColor, removed)) {
                // Same color removes it
                TextAndSelection(removed, TextRange(pos - openerLen))
            } else if (existingColor != null) {
                // Different color replaces the name only
                val newOpener = ":$targetColor["
                val newText = text.substring(0, innerStart - openerLen) + newOpener + text.substring(innerStart)
                val delta = newOpener.length - openerLen
                TextAndSelection(newText, TextRange(pos + delta))
            } else {
                val newOpener = ":$targetColor["
                val newText = text.substring(0, innerStart) + newOpener + text.substring(innerStart, innerEnd) + "]" + text.substring(innerEnd)
                TextAndSelection(newText, TextRange(pos + newOpener.length))
            }
        }
    }
}

// Handles a non-empty selection on a single line.
private fun toggleSingleLine(text: String, selStart: Int, selEnd: Int, kind: MarkKind): TextAndSelection {
    val selected = text.substring(selStart, selEnd)

    // Inside a span of the mark, with none of its marks right around or inside the selection: the
    // mark leaves the selection. A colour right around or inside it is dealt with below
    val marked = if (kind is MarkKind.Color) {
        enclosingColorCode(text, selStart, selEnd) != null || innerColorCode(selected) != null
    } else isLinePartMarked(text, selStart, selEnd, kind)
    if (!marked) {
        splitOut(text, selStart, selEnd, kind)?.let { return it }
        // Spans of the mark inside the selection lose their marks, which then go around it all
        withoutSpansInside(text, selStart, selEnd, kind)?.let { joined ->
            if (joined === Unwritten) return joined
            val result = writeInlineMark(joined, kind)
            return if (result !== Unwritten && marksThePart(text, selStart, selEnd, result.text, kind)) result else Unwritten
        }
    }

    return when (kind) {
        is MarkKind.Bold -> {
            val starsAround = countStarsAround(text, selStart, selEnd)
            val starsInside = countStarsInside(selected)

            if (starsAround in 2..3) {
                // Marks sit right around selection: remove bold
                val newText = text.removeRange(selEnd, selEnd + 2).removeRange(selStart - 2, selStart)
                TextAndSelection(newText, TextRange(selStart - 2, selEnd - 2))
            } else if (starsInside in 2..3) {
                // Selection covers marks themselves: remove bold
                val inner = selected.substring(2, selected.length - 2)
                val newText = text.substring(0, selStart) + inner + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart, selEnd - 4))
            } else if (starsAround == 1) {
                // Italic around selection: add bold -> ***«word»***
                val newText = text.substring(0, selStart - 1) + "***" + selected + "***" + text.substring(selEnd + 1)
                TextAndSelection(newText, TextRange(selStart + 2, selEnd + 2))
            } else if (starsInside == 1) {
                // Italic inside selection: wrap with ** -> «***word***»
                val newText = text.substring(0, selStart) + "**" + selected + "**" + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart, selEnd + 4))
            } else {
                // Add bold
                val newText = text.substring(0, selStart) + "**" + selected + "**" + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart + 2, selEnd + 2))
            }
        }
        is MarkKind.Italic -> {
            val starsAround = countStarsAround(text, selStart, selEnd)
            val starsInside = countStarsInside(selected)

            if (starsAround == 1 || starsAround == 3) {
                // Marks sit right around selection: remove italic
                val newText = text.removeRange(selEnd, selEnd + 1).removeRange(selStart - 1, selStart)
                TextAndSelection(newText, TextRange(selStart - 1, selEnd - 1))
            } else if (starsInside == 1 || starsInside == 3) {
                // Selection covers marks themselves: remove italic
                val inner = selected.substring(1, selected.length - 1)
                val newText = text.substring(0, selStart) + inner + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart, selEnd - 2))
            } else if (starsAround == 2) {
                // Bold around selection: add italic -> ***«word»***
                val newText = text.substring(0, selStart - 2) + "***" + selected + "***" + text.substring(selEnd + 2)
                TextAndSelection(newText, TextRange(selStart + 1, selEnd + 1))
            } else if (starsInside == 2) {
                // Bold inside selection: wrap with * -> «***word***»
                val newText = text.substring(0, selStart) + "*" + selected + "*" + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart, selEnd + 2))
            } else {
                // Add italic
                val newText = text.substring(0, selStart) + "*" + selected + "*" + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart + 1, selEnd + 1))
            }
        }
        is MarkKind.Strikethrough -> {
            val around = selStart >= 2 && text.substring(selStart - 2, selStart) == "~~" &&
                selEnd + 2 <= text.length && text.substring(selEnd, selEnd + 2) == "~~" &&
                text.getOrNull(selStart - 3) != '~' && text.getOrNull(selEnd + 2) != '~'
            val inside = selected.startsWith("~~") && selected.endsWith("~~") && selected.length >= 4 &&
                !selected.startsWith("~~~") && !selected.endsWith("~~~")

            if (around) {
                val newText = text.removeRange(selEnd, selEnd + 2).removeRange(selStart - 2, selStart)
                TextAndSelection(newText, TextRange(selStart - 2, selEnd - 2))
            } else if (inside) {
                val inner = selected.substring(2, selected.length - 2)
                val newText = text.substring(0, selStart) + inner + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart, selEnd - 4))
            } else {
                val newText = text.substring(0, selStart) + "~~" + selected + "~~" + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart + 2, selEnd + 2))
            }
        }
        is MarkKind.Underline -> {
            val around = selStart >= 3 && text.substring(selStart - 3, selStart) == ":u[" &&
                text.getOrNull(selEnd) == ']' && isValidDirectiveOpener(text, selStart - 3)
            val inside = selected.startsWith(":u[") && selected.endsWith("]") && selected.length >= 4

            if (around) {
                val newText = text.removeRange(selEnd, selEnd + 1).removeRange(selStart - 3, selStart)
                TextAndSelection(newText, TextRange(selStart - 3, selEnd - 3))
            } else if (inside) {
                val inner = selected.substring(3, selected.length - 1)
                val newText = text.substring(0, selStart) + inner + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart, selEnd - 4))
            } else {
                val newText = text.substring(0, selStart) + ":u[" + selected + "]" + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart + 3, selEnd + 3))
            }
        }
        is MarkKind.Highlight -> {
            val around = selStart >= 4 && text.substring(selStart - 4, selStart) == ":hl[" &&
                text.getOrNull(selEnd) == ']' && isValidDirectiveOpener(text, selStart - 4)
            val inside = selected.startsWith(":hl[") && selected.endsWith("]") && selected.length >= 5

            if (around) {
                val newText = text.removeRange(selEnd, selEnd + 1).removeRange(selStart - 4, selStart)
                TextAndSelection(newText, TextRange(selStart - 4, selEnd - 4))
            } else if (inside) {
                val inner = selected.substring(4, selected.length - 1)
                val newText = text.substring(0, selStart) + inner + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart, selEnd - 5))
            } else {
                val newText = text.substring(0, selStart) + ":hl[" + selected + "]" + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart + 4, selEnd + 4))
            }
        }
        is MarkKind.Color -> {
            val targetColor = kind.color.code.lowercase()
            val foundAround = enclosingColorCode(text, selStart, selEnd)
            val aroundColor = foundAround?.first
            val aroundLen = foundAround?.second ?: 0
            val insideColor = innerColorCode(selected)

            if (aroundColor != null) {
                val removed = text.removeRange(selEnd, selEnd + 1).removeRange(selStart - aroundLen, selStart)
                // Another colour inside a span of this one: it goes, and the selection shows this one
                if (aroundColor == targetColor || dropsTheOtherColour(text, selStart, selEnd, kind, aroundColor, removed)) {
                    // Same color removes it
                    TextAndSelection(removed, TextRange(selStart - aroundLen, selEnd - aroundLen))
                } else {
                    // Different color replaces name
                    val newOpener = ":$targetColor["
                    val newText = text.substring(0, selStart - aroundLen) + newOpener + text.substring(selStart)
                    val delta = newOpener.length - aroundLen
                    TextAndSelection(newText, TextRange(selStart + delta, selEnd + delta))
                }
            } else if (insideColor != null) {
                val prefix = ":$insideColor["
                val removed = text.substring(0, selStart) + selected.substring(prefix.length, selected.length - 1) + text.substring(selEnd)
                if (insideColor == targetColor || dropsTheOtherColour(text, selStart, selEnd, kind, insideColor, removed)) {
                    // Same color removes it
                    TextAndSelection(removed, TextRange(selStart, selEnd - (prefix.length + 1)))
                } else {
                    // Different color replaces prefix
                    val newPrefix = ":$targetColor["
                    val inner = selected.substring(prefix.length)
                    val newSelected = newPrefix + inner
                    val newText = text.substring(0, selStart) + newSelected + text.substring(selEnd)
                    val delta = newPrefix.length - prefix.length
                    TextAndSelection(newText, TextRange(selStart, selEnd + delta))
                }
            } else {
                val opener = ":$targetColor["
                val newText = text.substring(0, selStart) + opener + selected + "]" + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart + opener.length, selEnd + opener.length))
            }
        }
    }
}

// Checks if a slice of a single line has the mark sitting around it.
private fun isLinePartMarkedAround(text: String, start: Int, end: Int, kind: MarkKind): Boolean {
    return when (kind) {
        is MarkKind.Bold -> countStarsAround(text, start, end) in 2..3
        is MarkKind.Italic -> {
            val a = countStarsAround(text, start, end)
            a == 1 || a == 3
        }
        is MarkKind.Strikethrough -> {
            start >= 2 && text.substring(start - 2, start) == "~~" &&
                end + 2 <= text.length && text.substring(end, end + 2) == "~~" &&
                text.getOrNull(start - 3) != '~' && text.getOrNull(end + 2) != '~'
        }
        is MarkKind.Underline -> {
            start >= 3 && text.substring(start - 3, start) == ":u[" &&
                text.getOrNull(end) == ']' && isValidDirectiveOpener(text, start - 3)
        }
        is MarkKind.Highlight -> {
            start >= 4 && text.substring(start - 4, start) == ":hl[" &&
                text.getOrNull(end) == ']' && isValidDirectiveOpener(text, start - 4)
        }
        is MarkKind.Color -> {
            val cName = kind.color.name.lowercase()
            val opener = ":$cName["
            start >= opener.length && text.substring(start - opener.length, start) == opener &&
                text.getOrNull(end) == ']' && isValidDirectiveOpener(text, start - opener.length)
        }
    }
}

// Gets the span around start..end that includes the mark's opener and closer.
private fun getAroundSpan(text: String, start: Int, end: Int, kind: MarkKind): Pair<Int, Int> {
    return when (kind) {
        is MarkKind.Bold -> (start - 2) to (end + 2)
        is MarkKind.Italic -> (start - 1) to (end + 1)
        is MarkKind.Strikethrough -> (start - 2) to (end + 2)
        is MarkKind.Underline -> (start - 3) to (end + 1)
        is MarkKind.Highlight -> (start - 4) to (end + 1)
        is MarkKind.Color -> {
            val len = kind.color.name.lowercase().length + 2
            (start - len) to (end + 1)
        }
    }
}

// Unwraps the mark from inside slice.
private fun unwrapInside(slice: String, kind: MarkKind): String {
    return when (kind) {
        is MarkKind.Bold -> slice.substring(2, slice.length - 2)
        is MarkKind.Italic -> slice.substring(1, slice.length - 1)
        is MarkKind.Strikethrough -> slice.substring(2, slice.length - 2)
        is MarkKind.Underline -> slice.substring(3, slice.length - 1)
        is MarkKind.Highlight -> slice.substring(4, slice.length - 1)
        is MarkKind.Color -> {
            val len = kind.color.name.lowercase().length + 2
            slice.substring(len, slice.length - 1)
        }
    }
}

// Checks if a slice of a single line has the mark already (either around it or inside it).
private fun isLinePartMarked(text: String, start: Int, end: Int, kind: MarkKind): Boolean {
    val slice = text.substring(start, end)
    return when (kind) {
        is MarkKind.Bold -> {
            countStarsAround(text, start, end) in 2..3 || countStarsInside(slice) in 2..3
        }
        is MarkKind.Italic -> {
            val a = countStarsAround(text, start, end)
            val i = countStarsInside(slice)
            a == 1 || a == 3 || i == 1 || i == 3
        }
        is MarkKind.Strikethrough -> {
            isLinePartMarkedAround(text, start, end, kind) ||
                (slice.startsWith("~~") && slice.endsWith("~~") && slice.length >= 4 &&
                    !slice.startsWith("~~~") && !slice.endsWith("~~~"))
        }
        is MarkKind.Underline -> {
            isLinePartMarkedAround(text, start, end, kind) ||
                (slice.startsWith(":u[") && slice.endsWith("]") && slice.length >= 4)
        }
        is MarkKind.Highlight -> {
            isLinePartMarkedAround(text, start, end, kind) ||
                (slice.startsWith(":hl[") && slice.endsWith("]") && slice.length >= 5)
        }
        is MarkKind.Color -> {
            val cName = kind.color.name.lowercase()
            val opener = ":$cName["
            isLinePartMarkedAround(text, start, end, kind) ||
                (slice.startsWith(opener) && slice.endsWith("]") && slice.length >= opener.length + 1)
        }
    }
}

// Line segment representation in multiline processing.
private data class LineSegment(
    val lineStart: Int,
    val lineEnd: Int, // before line break
    val breakEnd: Int // after \r\n, \n, or \r
)

// Selected line representation in multiline processing.
private data class SelectedLine(
    val line: LineSegment,
    val partStart: Int,
    val partEnd: Int,
    val alreadyMarked: Boolean
)

// Line transformation info in multiline processing.
private data class LineTransform(
    val spanStart: Int,
    val spanEnd: Int,
    val newContent: String,
    val lengthDelta: Int
)

// Handles multiline selection: line by line, skipping empty/space-only lines.
private fun toggleMultiline(text: String, selStart: Int, selEnd: Int, kind: MarkKind): TextAndSelection {
    // Collect all lines in text
    val lines = mutableListOf<LineSegment>()
    var cursor = 0
    while (cursor <= text.length) {
        val lineStart = cursor
        while (cursor < text.length && text[cursor] != '\n' && text[cursor] != '\r') {
            cursor++
        }
        val lineEnd = cursor
        if (cursor < text.length && text[cursor] == '\r' && cursor + 1 < text.length && text[cursor + 1] == '\n') {
            cursor += 2
        } else if (cursor < text.length) {
            cursor++
        } else {
            cursor++
        }
        lines.add(LineSegment(lineStart, lineEnd, minOf(cursor, text.length)))
        if (cursor > text.length) break
    }

    // Determine non-empty selected parts with pre-marking trimming and word expansion
    val selectedLines = mutableListOf<SelectedLine>()
    for (line in lines) {
        val rawPartStart = maxOf(line.lineStart, selStart)
        val rawPartEnd = minOf(line.lineEnd, selEnd)
        if (rawPartStart < rawPartEnd) {
            val partText = text.substring(rawPartStart, rawPartEnd)
            if (!partText.all { it.isNoteeSpace() }) {
                // 1. Trim spaces at both ends of the selected part
                var trimStart = rawPartStart
                var trimEnd = rawPartEnd
                while (trimStart < trimEnd && text[trimStart].isNoteeSpace()) trimStart++
                while (trimEnd > trimStart && text[trimEnd - 1].isNoteeSpace()) trimEnd--

                // 2. Expand to word boundaries if adjacent to a letter or digit
                if (trimStart > line.lineStart && text[trimStart - 1].isLetterOrDigit()) {
                    while (trimStart > line.lineStart && text[trimStart - 1].isLetterOrDigit()) {
                        trimStart--
                    }
                }
                if (trimEnd < line.lineEnd && text[trimEnd].isLetterOrDigit()) {
                    while (trimEnd < line.lineEnd && text[trimEnd].isLetterOrDigit()) {
                        trimEnd++
                    }
                }

                // Ensure surrogate pairs are never split
                if (trimStart > line.lineStart && trimStart < line.lineEnd && text[trimStart - 1].isHighSurrogate() && text[trimStart].isLowSurrogate()) {
                    trimStart--
                }
                if (trimEnd > line.lineStart && trimEnd < line.lineEnd && text[trimEnd - 1].isHighSurrogate() && text[trimEnd].isLowSurrogate()) {
                    trimEnd++
                }

                val marked = isLinePartMarked(text, trimStart, trimEnd, kind)
                selectedLines.add(SelectedLine(line, trimStart, trimEnd, marked))
            }
        }
    }

    // If every non-empty selected line already has the mark, remove it from all of them;
    // otherwise add it where it is missing.
    val removeAll = selectedLines.isNotEmpty() && selectedLines.all { it.alreadyMarked }
    // A line whose part holds a span of the mark, runs over its edge or lies inside it would get the
    // mark around or inside the mark: nothing is written
    if (!removeAll && selectedLines.any { !it.alreadyMarked && touchesSpanOf(text, it.partStart, it.partEnd, kind) }) return Unwritten

    val (opener, closer) = when (kind) {
        is MarkKind.Bold -> "**" to "**"
        is MarkKind.Italic -> "*" to "*"
        is MarkKind.Strikethrough -> "~~" to "~~"
        is MarkKind.Underline -> ":u[" to "]"
        is MarkKind.Highlight -> ":hl[" to "]"
        is MarkKind.Color -> ":${kind.color.name.lowercase()}[" to "]"
    }

    val transforms = mutableMapOf<LineSegment, LineTransform>()
    var totalDelta = 0

    for (sl in selectedLines) {
        val partStart = sl.partStart
        val partEnd = sl.partEnd
        val slice = text.substring(partStart, partEnd)

        if (removeAll) {
            val around = isLinePartMarkedAround(text, partStart, partEnd, kind)
            if (around) {
                val (spanStart, spanEnd) = getAroundSpan(text, partStart, partEnd, kind)
                val delta = slice.length - (spanEnd - spanStart)
                transforms[sl.line] = LineTransform(
                    spanStart = spanStart,
                    spanEnd = spanEnd,
                    newContent = slice,
                    lengthDelta = delta
                )
                totalDelta += delta
            } else {
                val inner = unwrapInside(slice, kind)
                val delta = inner.length - slice.length
                transforms[sl.line] = LineTransform(
                    spanStart = partStart,
                    spanEnd = partEnd,
                    newContent = inner,
                    lengthDelta = delta
                )
                totalDelta += delta
            }
        } else if (!sl.alreadyMarked) {
            val newContent = opener + slice + closer
            val delta = opener.length + closer.length
            transforms[sl.line] = LineTransform(
                spanStart = partStart,
                spanEnd = partEnd,
                newContent = newContent,
                lengthDelta = delta
            )
            totalDelta += delta
        } else {
            // Already marked on this line when not removeAll: keep as-is
            transforms[sl.line] = LineTransform(
                spanStart = partStart,
                spanEnd = partEnd,
                newContent = slice,
                lengthDelta = 0
            )
        }
    }

    val sb = StringBuilder()
    var currentOffset = 0
    var newSelStart: Int? = null
    var newSelEnd: Int? = null

    for (line in lines) {
        val transform = transforms[line]
        if (transform != null) {
            sb.append(text.substring(currentOffset, transform.spanStart))
            val newContentStart = sb.length
            sb.append(transform.newContent)
            val newContentEnd = sb.length
            currentOffset = transform.spanEnd

            if (newSelStart == null) {
                newSelStart = newContentStart
            }
            newSelEnd = newContentEnd
        }
    }
    if (currentOffset < text.length) {
        sb.append(text.substring(currentOffset))
    }

    val finalSelStart = minOf(selStart, newSelStart ?: selStart)
    val finalSelEnd = maxOf(selEnd + totalDelta, newSelEnd ?: (selEnd + totalDelta))

    return TextAndSelection(
        sb.toString(),
        TextRange(finalSelStart.coerceIn(0, sb.length), finalSelEnd.coerceIn(finalSelStart, sb.length))
    )
}
