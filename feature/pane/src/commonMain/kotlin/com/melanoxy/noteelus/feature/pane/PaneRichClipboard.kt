package com.melanoxy.noteelus.feature.pane

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.melanoxy.noteelus.core.notee.NoteeCellRect
import com.melanoxy.noteelus.core.notee.NoteeColor
import com.melanoxy.noteelus.core.notee.NoteeHtmlPalette
import com.melanoxy.noteelus.core.notee.NoteeTableAlignment
import com.melanoxy.noteelus.core.notee.wrapNoteeHtmlFragment
import com.melanoxy.noteelus.core.platform.SystemClipboard
import com.melanoxy.noteelus.core.platform.writeNativeRichClipboard
import com.melanoxy.noteelus.feature.pane.items.noteeTable.NoteeTableUiState
import kotlin.math.roundToInt

private const val TABLE_MONO_STACK = "ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace"

// Writes plain text alongside HTML to the clipboard without overwriting the native HTML representation.
// 1. If a SystemClipboard is available (Desktop/Android/Web/FakeClipboard in tests), delegates to copyRich.
//    Returns immediately when it reports true (the real OS clipboard now holds both formats).
// 2. If no SystemClipboard is bound (iOS), calls writeNativeRichClipboard (UIPasteboard).
// 3. Otherwise (FakeClipboard in tests or unsupported fallback), updates ClipboardManager with plain text.
internal fun writeRichToClipboard(
    plain: String,
    html: String?,
    systemClipboard: SystemClipboard?,
    clipboardManager: ClipboardManager?,
) {
    if (!html.isNullOrEmpty()) {
        val wroteNative = if (systemClipboard != null) {
            runCatching { systemClipboard.copyRich(plain, html) }.getOrDefault(false)
        } else {
            runCatching { writeNativeRichClipboard(plain, html) }.getOrDefault(false)
        }
        if (wroteNative) return
    }
    runCatching { clipboardManager?.setText(AnnotatedString(plain)) }
}

// Converts a selected rectangle of a rendered table (already holding evaluated formula results,
// inline SpanStyles, LinkAnnotations, checkboxes, backgrounds, and alignments) into styled HTML.
internal fun noteeTableSelectionHtml(
    rect: NoteeCellRect,
    uiState: NoteeTableUiState,
    palette: NoteeHtmlPalette = NoteeHtmlPalette.Light,
): String? {
    if (rect.top > rect.bottom || rect.left > rect.right) return null
    val sb = StringBuilder()
    sb.append("<table style=\"border-collapse: collapse; margin: 0.5em 0;\"><tbody>")
    for (row in rect.top..rect.bottom) {
        sb.append("<tr>")
        for (col in rect.left..rect.right) {
            val align = when (uiState.columns.getOrNull(col)?.alignment) {
                NoteeTableAlignment.Left -> "left"
                NoteeTableAlignment.Center -> "center"
                NoteeTableAlignment.Right -> "right"
                NoteeTableAlignment.None, null -> null
            }
            val bg = uiState.backgrounds.getOrNull(row)?.getOrNull(col)?.let { palette.cellBackgroundHex(it) }
            val checkbox = uiState.cellCheckboxes.getOrNull(row)?.getOrNull(col)
            val cell = uiState.rows.getOrNull(row)?.getOrNull(col) ?: AnnotatedString("")
            sb.append("<td style=\"border: 1px solid ${palette.border}; padding: 6px 10px;")
            if (bg != null) sb.append(" background-color: $bg;")
            if (align != null) sb.append(" text-align: $align;")
            sb.append("\">")
            when (checkbox) {
                false -> sb.append("&#9744;")
                true -> sb.append("&#9745;")
                null -> sb.append(annotatedStringToHtml(cell, palette))
            }
            sb.append("</td>")
        }
        sb.append("</tr>")
    }
    sb.append("</tbody></table>")
    return wrapNoteeHtmlFragment(sb.toString())
}

// Converts a Compose AnnotatedString (with SpanStyles and LinkAnnotations) to nested inline HTML.
internal fun annotatedStringToHtml(
    annotated: AnnotatedString,
    palette: NoteeHtmlPalette = NoteeHtmlPalette.Light,
): String {
    val text = annotated.text
    if (text.isEmpty()) return ""
    val links = annotated.getLinkAnnotations(0, text.length).mapNotNull { range ->
        val url = (range.item as? LinkAnnotation.Url)?.url?.takeIf {
            it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
        } ?: return@mapNotNull null
        HtmlRange(range.start, range.end, HtmlStyleKind.Link(url))
    }
    val styles = ArrayList<HtmlRange>(annotated.spanStyles.size + links.size)
    styles += links
    for (range in annotated.spanStyles) {
        if (range.start >= range.end) continue
        val s = range.item
        if (s.fontWeight != null && s.fontWeight!! >= FontWeight.SemiBold) {
            styles += HtmlRange(range.start, range.end, HtmlStyleKind.Bold)
        }
        if (s.fontStyle == FontStyle.Italic) {
            styles += HtmlRange(range.start, range.end, HtmlStyleKind.Italic)
        }
        if (s.textDecoration != null) {
            if (s.textDecoration!!.contains(TextDecoration.Underline)) {
                styles += HtmlRange(range.start, range.end, HtmlStyleKind.Underline)
            }
            if (s.textDecoration!!.contains(TextDecoration.LineThrough)) {
                styles += HtmlRange(range.start, range.end, HtmlStyleKind.Strike)
            }
        }
        if (s.fontFamily == FontFamily.Monospace) {
            styles += HtmlRange(range.start, range.end, HtmlStyleKind.Code)
        }
        if (s.color.isSpecified && s.color.alpha > 0f) {
            styles += HtmlRange(range.start, range.end, HtmlStyleKind.TextColor(s.color.toHexRgb()))
        }
        if (s.background.isSpecified && s.background.alpha > 0f && s.fontFamily != FontFamily.Monospace) {
            val blended = s.background.blendOverWhiteHex()
            styles += HtmlRange(range.start, range.end, HtmlStyleKind.Background(blended))
        }
    }
    if (styles.isEmpty()) return escapeAnnotatedHtml(text)

    val points = ArrayList<Int>(styles.size * 2 + 2)
    points += 0
    points += text.length
    for (r in styles) {
        if (r.start in 1 until text.length) points += r.start
        if (r.end in 1 until text.length) points += r.end
    }
    points.sort()
    val unique = ArrayList<Int>(points.size)
    for (p in points) {
        if (unique.isEmpty() || unique.last() != p) unique += p
    }

    val sb = StringBuilder(text.length + styles.size * 20)
    val openTags = ArrayList<AnnotatedHtmlTag>()
    for (i in 0 until unique.lastIndex) {
        val segStart = unique[i]
        val segEnd = unique[i + 1]
        if (segStart >= segEnd) continue
        val desired = buildAnnotatedTagsAt(styles, segStart, palette)
        var common = 0
        while (common < openTags.size && common < desired.size && openTags[common] == desired[common]) common++
        for (j in openTags.lastIndex downTo common) sb.append(openTags.removeAt(j).close)
        for (j in common until desired.size) {
            val tag = desired[j]
            sb.append(tag.open)
            openTags += tag
        }
        sb.append(escapeAnnotatedHtml(text.substring(segStart, segEnd)))
    }
    for (j in openTags.lastIndex downTo 0) sb.append(openTags[j].close)
    return sb.toString()
}

private data class HtmlRange(val start: Int, val end: Int, val kind: HtmlStyleKind)

private sealed interface HtmlStyleKind {
    data class Link(val url: String) : HtmlStyleKind
    data class Background(val hex: String) : HtmlStyleKind
    data object Code : HtmlStyleKind
    data class TextColor(val hex: String) : HtmlStyleKind
    data object Bold : HtmlStyleKind
    data object Italic : HtmlStyleKind
    data object Underline : HtmlStyleKind
    data object Strike : HtmlStyleKind
}

private data class AnnotatedHtmlTag(val order: Int, val open: String, val close: String)

private fun buildAnnotatedTagsAt(ranges: List<HtmlRange>, pos: Int, palette: NoteeHtmlPalette): List<AnnotatedHtmlTag> {
    val tags = ArrayList<AnnotatedHtmlTag>(4)
    val seen = HashSet<Int>(4)
    var hasLink = false
    for (r in ranges) {
        if (pos < r.start || pos >= r.end) continue
        if (r.kind is HtmlStyleKind.Link) hasLink = true
    }
    for (r in ranges) {
        if (pos < r.start || pos >= r.end) continue
        val tag = when (val k = r.kind) {
            is HtmlStyleKind.Link -> AnnotatedHtmlTag(0, "<a href=\"${escapeAttr(k.url)}\" style=\"color: ${palette.link}; text-decoration: underline;\">", "</a>")
            is HtmlStyleKind.Background -> AnnotatedHtmlTag(1, "<mark style=\"background-color: ${k.hex}; color: inherit;\">", "</mark>")
            HtmlStyleKind.Code -> AnnotatedHtmlTag(2, "<code style=\"font-family: $TABLE_MONO_STACK; font-size: 0.92em; background-color: ${palette.codeBg}; padding: 1px 4px; border-radius: 3px;\">", "</code>")
            is HtmlStyleKind.TextColor -> if (hasLink && k.hex.equals(palette.link, ignoreCase = true)) continue else AnnotatedHtmlTag(3, "<span style=\"color: ${k.hex};\">", "</span>")
            HtmlStyleKind.Bold -> AnnotatedHtmlTag(4, "<strong>", "</strong>")
            HtmlStyleKind.Italic -> AnnotatedHtmlTag(5, "<em>", "</em>")
            HtmlStyleKind.Underline -> if (hasLink) continue else AnnotatedHtmlTag(6, "<u>", "</u>")
            HtmlStyleKind.Strike -> AnnotatedHtmlTag(7, "<s>", "</s>")
        }
        if (seen.add(tag.order)) tags += tag
    }
    tags.sortBy { it.order }
    return tags
}

private fun Color.toHexRgb(): String {
    val r = (red * 255f).roundToInt().coerceIn(0, 255)
    val g = (green * 255f).roundToInt().coerceIn(0, 255)
    val b = (blue * 255f).roundToInt().coerceIn(0, 255)
    return "#" + r.hex2() + g.hex2() + b.hex2()
}

private fun Color.blendOverWhiteHex(): String {
    val a = alpha.coerceIn(0f, 1f)
    val r = ((red * a + (1f - a)) * 255f).roundToInt().coerceIn(0, 255)
    val g = ((green * a + (1f - a)) * 255f).roundToInt().coerceIn(0, 255)
    val b = ((blue * a + (1f - a)) * 255f).roundToInt().coerceIn(0, 255)
    return "#" + r.hex2() + g.hex2() + b.hex2()
}

private fun Int.hex2(): String = toString(16).uppercase().padStart(2, '0')

private fun escapeAttr(text: String): String = buildString(text.length) {
    for (c in text) when (c) {
        '&' -> append("&amp;")
        '<' -> append("&lt;")
        '>' -> append("&gt;")
        '"' -> append("&quot;")
        '\'' -> append("&#39;")
        else -> append(c)
    }
}

private fun escapeAnnotatedHtml(text: String): String = buildString(text.length) {
    var i = 0
    while (i < text.length) {
        when (val c = text[i]) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&#39;")
            '\r' -> {
                append("<br>")
                if (i + 1 < text.length && text[i + 1] == '\n') i++
            }
            '\n' -> append("<br>")
            else -> append(c)
        }
        i++
    }
}
