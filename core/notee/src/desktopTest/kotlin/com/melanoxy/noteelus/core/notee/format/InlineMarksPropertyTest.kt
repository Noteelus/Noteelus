package com.melanoxy.noteelus.core.notee.format

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.core.notee.NoteeColor
import com.melanoxy.noteelus.core.notee.NoteeInline
import com.melanoxy.noteelus.core.notee.NoteeSpan
import com.melanoxy.noteelus.core.notee.format.before.toggleBoldBefore
import com.melanoxy.noteelus.core.notee.format.before.toggleHighlightBefore
import com.melanoxy.noteelus.core.notee.format.before.toggleItalicBefore
import com.melanoxy.noteelus.core.notee.format.before.toggleStrikethroughBefore
import com.melanoxy.noteelus.core.notee.format.before.toggleTextColorBefore
import com.melanoxy.noteelus.core.notee.format.before.toggleUnderlineBefore
import com.melanoxy.noteelus.core.notee.noteeFormatRangeOf
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

// Over generated lines holding marks of every kind, nested or side by side, with accents, emoji, a
// link, a value and code, and every selection and caret of what the line shows, taken into the line
// as the pane takes it: each mark of the toolbar shows the same text (or writes what main wrote, as
// a selection that ends inside a mark's own text), puts no mark inside a mark of its kind, leaves the
// other lines byte for byte, and pressed twice on a part with none of its style gives back the bytes
// wherever main's marks did, on lines with no mark inside the same mark
class InlineMarksPropertyTest {

    // A button: its function now, the one main had, and the style it gives
    private class Button(
        val name: String,
        val now: (TextAndSelection) -> TextAndSelection,
        val before: (TextAndSelection) -> TextAndSelection,
        val style: Any,
    )

    private val buttons = listOf(
        Button("bold", TextAndSelection::toggleBold, TextAndSelection::toggleBoldBefore, NoteeSpan.Bold::class),
        Button("italic", TextAndSelection::toggleItalic, TextAndSelection::toggleItalicBefore, NoteeSpan.Italic::class),
        Button("strike", TextAndSelection::toggleStrikethrough, TextAndSelection::toggleStrikethroughBefore, NoteeSpan.Strike::class),
        Button("underline", TextAndSelection::toggleUnderline, TextAndSelection::toggleUnderlineBefore, NoteeSpan.Underline::class),
        Button("highlight", TextAndSelection::toggleHighlight, TextAndSelection::toggleHighlightBefore, NoteeSpan.Highlight::class),
        Button("red", { it.toggleTextColor(TextColor.Red) }, { it.toggleTextColorBefore(TextColor.Red) }, NoteeColor.Red),
        Button("blue", { it.toggleTextColor(TextColor.Blue) }, { it.toggleTextColorBefore(TextColor.Blue) }, NoteeColor.Blue),
    )

    private val words = listOf("a", "Été", "café", "noël", "😀", "b2", "x", "çà")
    private val marks = listOf("**" to "**", "*" to "*", "~~" to "~~", ":u[" to "]", ":hl[" to "]", ":red[" to "]", ":blue[" to "]")

    // Words and marks around words, a space or two between them
    private fun phrase(random: Random, depth: Int): String = buildString {
        repeat(random.nextInt(1, if (depth == 0) 6 else 4)) { index ->
            if (index > 0) append(if (random.nextInt(6) == 0) "  " else " ")
            append(piece(random, depth))
        }
    }

    private fun piece(random: Random, depth: Int): String {
        val choice = random.nextInt(if (depth < 3) 20 else 10)
        return when {
            choice < 9 -> words[random.nextInt(words.size)]
            choice == 9 -> listOf("[lien](https://a.b)", "\$prix", "`c d`").random(random)
            else -> marks[random.nextInt(marks.size)].let { (open, close) -> open + phrase(random, depth + 1) + close }
        }
    }

    // How many spans of a mark lie inside a span of the same style
    private fun nested(inline: NoteeInline): Int {
        fun styleOf(span: NoteeSpan): Any? = when (span) {
            is NoteeSpan.Colored -> span.color
            is NoteeSpan.Bold, is NoteeSpan.Italic, is NoteeSpan.Strike, is NoteeSpan.Underline, is NoteeSpan.Highlight -> span::class
            else -> null
        }
        val spans = inline.spans.withIndex().filter { styleOf(it.value) != null && it.value.end > it.value.start }
        return spans.count { (index, inner) ->
            spans.any { (other, outer) ->
                other != index && styleOf(outer) == styleOf(inner) && outer.start <= inner.start && inner.end <= outer.end &&
                    (outer.start < inner.start || inner.end < outer.end || other < index)
            }
        }
    }

    // Whether a character of the shown text from..to, taken out to whole words, has the style
    private fun hasStyle(inline: NoteeInline, from: Int, to: Int, style: Any): Boolean {
        val text = inline.text
        var start = from
        while (start > 0 && text[start - 1].isLetterOrDigit()) start--
        var end = to
        while (end < text.length && text[end].isLetterOrDigit()) end++
        return inline.spans.any { span ->
            val spanStyle = if (span is NoteeSpan.Colored) span.color else span::class
            spanStyle == style && span.start < maxOf(end, start + 1) && span.end > start
        }
    }

    @Test
    fun everyMarkOnEverySelectionOfGeneratedLines() {
        val random = Random(20261113)
        val problems = mutableListOf<String>()
        var tried = 0
        var written = 0
        var asMain = 0
        var twice = 0
        repeat(70) {
            val line = phrase(random, 0)
            val head = "Avant **x**\n"
            val note = head + line + "\r\nAprès :red[y]"
            val shown = parseNoteeInline(line)
            val shownNote = parseNoteeInline(note)
            val nestedBefore = nested(shownNote)
            val hasNesting = nested(shown) > 0
            val size = shown.text.length
            fun inPair(at: Int) = at in 1 until size && shown.text[at - 1].isHighSurrogate()
            val selections = (0..size).flatMap { a -> (a..size).map { b -> a to b } }.filter { (a, b) -> !inPair(a) && !inPair(b) }
            for ((a, b) in selections) {
                val range = noteeFormatRangeOf(line, TextRange(a, b), valueOf = null) ?: continue
                val input = TextAndSelection(note, TextRange(head.length + range.start, head.length + range.end))
                for (button in buttons) {
                    tried++
                    val what = "${button.name} on ${show(input)}"
                    val result = try { button.now(input) } catch (e: Throwable) {
                        problems += "$what crashed: $e"; continue
                    }
                    if (result.selection.min < 0 || result.selection.max > result.text.length) { problems += "$what: selection out of the text ${show(result)}"; continue }
                    if (result.text == note) continue
                    written++
                    // The other lines stay byte for byte
                    if (!result.text.startsWith(head) || !result.text.endsWith(note.substring(head.length + line.length))) problems += "$what wrote outside its line: ${show(result)}"
                    val after = parseNoteeInline(result.text)
                    // No mark inside a mark of its kind that was not there before
                    if (nested(after) > nestedBefore) problems += "$what put a mark inside the same mark: ${show(result)}"
                    // The same text shown, or what main wrote
                    if (after.text != shownNote.text) {
                        if (result == button.before(input)) asMain++ else problems += "$what shows other text: ${show(result)}"
                    }
                    // Twice on a part with none of the style gives back the bytes, where main's did. Not
                    // on a line that holds a mark inside the same mark already, nor after a first press
                    // that showed other text, as stars shown as typed made marks: there main's second
                    // press gave the line back only by reading marks as text
                    if (!hasNesting && after.text == shownNote.text && !hasStyle(shown, a, b, button.style)) {
                        val beforeTwice = button.before(button.before(input))
                        if (beforeTwice.text == note) {
                            twice++
                            val nowTwice = button.now(result)
                            if (nowTwice.text != note) problems += "$what then again gave ${show(nowTwice)}, main's gave the note back"
                        }
                    }
                }
            }
        }
        println("InlineMarksPropertyTest: $tried toggles, $written written, $asMain as main wrote them with other text shown, $twice pressed twice")
        assertTrue(problems.isEmpty(), "${problems.size} problems:\n" + problems.sortedBy { it.length }.take(15).joinToString("\n"))
        assertTrue(written * 2 > tried, "only $written of $tried toggles wrote")
    }
}
