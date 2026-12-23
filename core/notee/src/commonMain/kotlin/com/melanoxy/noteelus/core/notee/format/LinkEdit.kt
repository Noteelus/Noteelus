package com.melanoxy.noteelus.core.notee.format

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.core.notee.ASCII_PUNCTUATION
import com.melanoxy.noteelus.core.notee.NoteeSpan
import com.melanoxy.noteelus.core.notee.parseNoteeInlineWithMap

// The link button and Cmd+K: the selection becomes the text of a link whose address the link field
// asks for, the same in the editor and in the pane. What is a link is what the pane's reader says,
// so that the field never edits something the pane does not show as one

// A link of a text as typed, offsets in that text: [label](address){attributes}, or a bare address
data class NoteeLinkAt(
    val start: Int, // its [, or the first letter of a bare address
    val end: Int, // just after its ), before its attributes; the end of a bare address
    val attributesEnd: Int, // just after its {attributes}, its end when it has none
    val labelStart: Int,
    val labelEnd: Int,
    val label: String, // as the pane shows it
    val url: String, // as it opens
    val isBare: Boolean,
)

// The links of a text, in its order
fun noteeLinksOf(text: String): List<NoteeLinkAt> {
    val (inline, map) = parseNoteeInlineWithMap(text)
    val links = inline.spans.filterIsInstance<NoteeSpan.Link>()
    // The pane's map keeps the marks of each style, a link's [ and ](…) among them: only a link's
    // opening mark is a [
    val bracketed = map.styles.filter { text[it[0]] == '[' }.mapNotNull { (openFrom, openTo, closeFrom, closeTo) ->
        val span = links.firstOrNull { map.sourceStart(it.start) in openTo until closeFrom } ?: return@mapNotNull null
        NoteeLinkAt(
            start = openFrom, end = closingParenthesisOf(text, closeFrom + 2, closeTo) + 1, attributesEnd = closeTo,
            labelStart = openTo, labelEnd = closeFrom, label = inline.text.substring(span.start, span.end), url = span.url,
            isBare = false,
        )
    }
    val bare = links.filter { span -> bracketed.none { map.sourceStart(span.start) in it.labelStart until it.labelEnd } }.map { span ->
        val start = map.sourceStart(span.start)
        val end = map.sourceEnd(span.end - 1)
        NoteeLinkAt(start, end, end, start, end, inline.text.substring(span.start, span.end), span.url, isBare = true)
    }
    return (bracketed + bare).sortedBy { it.start }
}

// The ) that closes a link's address from from, as the reader pairs it: escapes skipped
private fun closingParenthesisOf(text: String, from: Int, to: Int): Int {
    var depth = 0
    var at = from
    while (at < to) {
        when {
            text[at] == '\\' && at + 1 < to && text[at + 1] in ASCII_PUNCTUATION -> at++
            text[at] == '(' -> depth++
            text[at] == ')' -> if (depth == 0) return at else depth--
        }
        at++
    }
    return to - 1
}

// What the link field edits: from start until end of the text is replaced by the link. label is
// what the field shows of its text and labelSource that text as typed, kept when the field's text
// is left as it was. asksText says whether the field asks for the text too: with no selection, or
// on a link, whose text and address it edits. link is the link it edits, null for a new one
data class LinkEdit(
    val start: Int,
    val end: Int,
    val label: String,
    val labelSource: String,
    val address: String,
    val asksText: Boolean,
    val link: NoteeLinkAt?,
)

// What the link field edits at this selection, or null when it cannot make a link of it: a
// selection that cuts a link, runs over two lines, or cuts a value or a mark so that the link would
// show something else. The spaces at the ends of the selection stay out of the link
fun TextAndSelection.linkEdit(): LinkEdit? {
    val min = selection.min.coerceIn(0, text.length)
    val max = selection.max.coerceIn(0, text.length)
    val links = noteeLinksOf(text)
    val around = links.firstOrNull { if (min == max) min > it.start && min < it.end else min >= it.start && max <= it.end }
    if (around != null) {
        return LinkEdit(
            around.start, around.end, around.label, text.substring(around.labelStart, around.labelEnd), around.url,
            asksText = true, link = around,
        )
    }
    if (min == max) return LinkEdit(min, min, "", "", "", asksText = true, link = null)
    var from = min
    var to = max
    while (from < to && text[from].isLinkSpace()) from++
    while (to > from && text[to - 1].isLinkSpace()) to--
    if (from == to) return LinkEdit(min, min, "", "", "", asksText = true, link = null)
    if (links.any { it.start < to && from < it.end }) return null
    val selected = text.substring(from, to)
    if (selected.any { it == '\n' || it == '\r' }) return null
    val (inline, _) = parseNoteeInlineWithMap(selected)
    // A selection that is itself an address is the address too
    val address = selected.takeIf { WEB_ADDRESS.matches(it) }.orEmpty()
    val edit = LinkEdit(from, to, inline.text, selected, address, asksText = false, link = null)
    // Refused at once, rather than once the address is typed
    return edit.takeIf { withLink(edit, edit.label, "https://example.com") != null }
}

// The text with the link written, the caret just after it, or null when it would not read as that
// link with the rest of the text shown as before. label is what the field holds of its text: plain
// text, written with a \ before its punctuation when it would read otherwise. An empty one is the
// address. An address with no scheme is a web one: only those open from a note
fun TextAndSelection.withLink(edit: LinkEdit, label: String, address: String): TextAndSelection? {
    val destination = linkDestinationOf(address) ?: return null
    val shownLabel = label.ifEmpty { address.trim() }
    val labels = when {
        label == edit.label && edit.labelSource.isNotEmpty() -> listOf(edit.labelSource, edit.labelSource.withEscaped("[]"))
        else -> listOf(shownLabel, shownLabel.withEscaped(ASCII_PUNCTUATION))
    }.distinct()
    val expectedLabel = if (label == edit.label && edit.labelSource.isNotEmpty()) edit.label else shownLabel
    val rest = shownOutside(edit.start, edit.end)
    for (written in labels.map { "[$it]($destination)" }) {
        val changed = text.substring(0, edit.start) + written + text.substring(edit.end)
        val end = edit.start + written.length
        val link = noteeLinksOf(changed).firstOrNull { it.start == edit.start && it.end == end && !it.isBare } ?: continue
        val after = TextAndSelection(changed, TextRange(end))
        if (link.label == expectedLabel && after.shownOutside(link.start, link.end) == rest) {
            return if (changed == text) null else after
        }
    }
    return null
}

// What Enter in the link field writes: the link, or, its address emptied, the link's text alone
fun TextAndSelection.withLinkField(edit: LinkEdit, label: String, address: String): TextAndSelection? =
    if (address.isBlank() && edit.link?.isBare == false) withoutLink(edit) else withLink(edit, label, address)

// The text with the link of this edit taken away, its text kept and selected, or null when there is
// no link to take away. A bare address is a link by itself, and its {attributes} go with it
fun TextAndSelection.withoutLink(edit: LinkEdit): TextAndSelection? {
    val link = edit.link?.takeIf { !it.isBare } ?: return null
    val labelSource = text.substring(link.labelStart, link.labelEnd)
    val changed = text.substring(0, link.start) + labelSource + text.substring(link.attributesEnd)
    return TextAndSelection(changed, TextRange(link.start, link.start + labelSource.length))
}

// The address as a link holds it: https:// before one with no scheme, %20 for a space, which ends
// an address, and a \ before each parenthesis when they do not pair, since the first ) would close
// it. A \ is %5C, so that it never escapes what follows it. Null for an empty one, and for one of
// another scheme, as mailto: or ftp://: only a web address opens from a note
fun linkDestinationOf(address: String): String? {
    val trimmed = address.trim()
    if (trimmed.isEmpty() || OTHER_SCHEME.containsMatchIn(trimmed) && !HAS_A_WEB_SCHEME.containsMatchIn(trimmed)) return null
    val withScheme = if (HAS_A_WEB_SCHEME.containsMatchIn(trimmed)) trimmed else "https://$trimmed"
    val encoded = buildString {
        withScheme.forEach { char ->
            when {
                char == '\\' -> append("%5C")
                char.isWhitespace() -> char.toString().encodeToByteArray().forEach { byte ->
                    append('%').append((byte.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0'))
                }
                else -> append(char)
            }
        }
    }
    return if (encoded.parenthesesPair()) encoded else encoded.withEscaped("()")
}

// Whether each ( of the text is closed by a ) after it, and no ) is left over
private fun String.parenthesesPair(): Boolean {
    var depth = 0
    forEach { char ->
        if (char == '(') depth++
        if (char == ')' && --depth < 0) return false
    }
    return depth == 0
}

// The text with a \ before each of these characters
private fun String.withEscaped(characters: String): String =
    buildString { this@withEscaped.forEach { if (it in characters) append('\\'); append(it) } }

// What the text shows outside from until to, which a link written there must leave as it was
private fun TextAndSelection.shownOutside(from: Int, to: Int): String {
    val (inline, map) = parseNoteeInlineWithMap(text)
    return buildString {
        for (index in 0 until minOf(inline.text.length, map.size)) {
            if (map.sourceStart(index) >= from && map.sourceEnd(index) <= to && from < to) continue
            append(inline.text[index])
        }
    }
}

private fun Char.isLinkSpace() = this == ' ' || this == '\t'

private val WEB_ADDRESS = Regex("(?i)(https?://|www\\.)\\S+")

private val HAS_A_WEB_SCHEME = Regex("(?i)^https?://")

// A scheme, as mailto: or ftp://, and not a host and its port, as localhost:8080
private val OTHER_SCHEME = Regex("(?i)^[a-z][a-z0-9+.-]*:(?![0-9])")
