package com.melanoxy.noteelus.core.notee.code.utils

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.melanoxy.noteelus.core.notee.NOTEE_MAP_YAML_KEYS
import com.melanoxy.noteelus.core.notee.noteeCellSettingsOf
import com.melanoxy.noteelus.core.notee.code.theme.CodeTheme
import com.melanoxy.noteelus.core.designsystem.theme.NoteeColors

// The colours of the raw editor, by what they tell. Calm on purpose: a few hues, each with one job.
// A fenced block's lines, as an annotation: the editor draws the band behind them, the whole width
const val EditorBandTag = "band"

private class Styles(c: NoteeColors, t: CodeTheme) {
    val plain = SpanStyle(color = t.colors.plain)
    val fence = SpanStyle(color = c.textMuted)
    val kind = SpanStyle(color = c.accent, fontWeight = FontWeight.Bold)
    val title = SpanStyle(color = c.text, fontWeight = FontWeight.Bold)
    val key = SpanStyle(color = t.colors.attrName) // x:, y:, header names, settings
    val name = SpanStyle(color = t.colors.declaration) // what the note defines: $name, courses.total
    val number = SpanStyle(color = t.colors.attrValue)
    val string = SpanStyle(color = t.colors.string)
    val url = SpanStyle(color = t.colors.source)
    val linkLabel = SpanStyle(color = t.colors.source, textDecoration = TextDecoration.Underline)
    val muted = SpanStyle(color = c.textMuted)
    val mark = SpanStyle(color = t.colors.tag) // pipes, list and quote marks
    val directive = SpanStyle(color = t.colors.type)
    val keyword = SpanStyle(color = t.colors.keyword)
    val method = SpanStyle(color = t.colors.keyword, fontWeight = FontWeight.Bold)
    val bold = SpanStyle(fontWeight = FontWeight.Bold)
    val italic = SpanStyle(fontStyle = FontStyle.Italic)
    val strike = SpanStyle(color = c.textMuted, textDecoration = TextDecoration.LineThrough)
    val inlineCode = SpanStyle(background = c.textMuted.copy(alpha = if (c.isDark) 0.16f else 0.10f))
}

private class Run(val text: String, val s: Styles) {
    val spans = ArrayList<AnnotatedString.Range<SpanStyle>>(text.length / 6 + 16)
    val bands = ArrayList<IntRange>()
    fun span(style: SpanStyle, from: Int, to: Int) {
        if (to > from) spans.add(AnnotatedString.Range(style, from, to))
    }
}

private inline fun indexOfUpTo(t: String, ch: Char, from: Int, to: Int): Int {
    var i = from
    while (i < to) {
        if (t[i] == ch) return i
        i++
    }
    return -1
}

private fun indexOfBracketParenUpTo(t: String, from: Int, to: Int): Int {
    var i = from
    val limit = to - 1
    while (i < limit) {
        if (t[i] == ']' && t[i + 1] == '(') return i
        i++
    }
    return -1
}

private fun indexOfDoubleBraceCloseUpTo(t: String, from: Int, to: Int): Int {
    var i = from
    val limit = to - 1
    while (i < limit) {
        if (t[i] == '}' && t[i + 1] == '}') return i
        i++
    }
    return -1
}

private fun lastIndexOfUpTo(t: String, ch: Char, minIndex: Int, fromEnd: Int): Int {
    var i = minOf(fromEnd, t.length - 1)
    while (i >= minIndex) {
        if (t[i] == ch) return i
        i--
    }
    return -1
}

/**
 * The editor's colouring of a note, one pass over its lines. The body of a code fence stays plain:
 * prettify knows no language but the editor's own. Text with no colour of its own gets the theme's plain one.
 */
fun highlightNotee(text: String, colors: NoteeColors, theme: CodeTheme): AnnotatedString {
    val run = Run(text, Styles(colors, theme))
    run.span(run.s.plain, 0, text.length) // the base colour, so that no text is left to a default
    var cap = maxOf(16, text.length / 32 + 2)
    var starts = IntArray(cap)
    var n = 0
    starts[n++] = 0
    for (i in 0 until text.length) {
        if (text[i] == '\n') {
            if (n == cap) {
                cap *= 2
                starts = starts.copyOf(cap)
            }
            starts[n++] = i + 1
        }
    }
    val ends = IntArray(n) { if (it + 1 < n) starts[it + 1] - 1 else text.length }

    // The longest closing fence at or below each line: an opener with none below it opens nothing
    val longestCloser = IntArray(n + 1)
    for (i in n - 1 downTo 0) {
        longestCloser[i] = maxOf(longestCloser[i + 1], closerLength(text, starts[i], ends[i]))
    }

    var i = 0
    while (i < n) {
        val ticks = openerTicks(text, starts[i], ends[i])
        if (ticks >= 3 && longestCloser[i + 1] >= ticks) {
            var close = i + 1
            while (close < n && closerLength(text, starts[close], ends[close]) < ticks) close++
            fence(run, starts, n, ends, i, close, ticks)
            i = close + 1
        } else {
            prose(run, starts[i], ends[i])
            i++
        }
    }
    if (run.bands.isEmpty()) return AnnotatedString(text = text, spanStyles = run.spans)
    return buildAnnotatedString {
        append(text)
        for (r in run.spans) addStyle(r.item, r.start, r.end)
        for (b in run.bands) addStringAnnotation(EditorBandTag, "", b.first, b.last)
    }
}

private fun openerTicks(t: String, from: Int, to: Int): Int {
    var p = from
    while (p < to && t[p] == '`') p++
    if (p - from < 3) return 0
    for (q in p until to) if (t[q] == '`') return 0 // a backtick in the info makes it no fence
    return p - from
}

private fun closerLength(t: String, from: Int, to: Int): Int {
    var p = from
    while (p < to && t[p] == '`') p++
    if (p - from < 3) return 0
    for (q in p until to) if (t[q] != ' ' && t[q] != '\t' && t[q] != '\r') return 0
    return p - from
}

private fun fence(run: Run, starts: IntArray, lineCount: Int, ends: IntArray, open: Int, close: Int, ticks: Int) {
    val t = run.text
    val s = run.s
    val from = starts[open]
    val to = ends[open]
    run.bands.add(from..ends[minOf(close, ends.size - 1)])
    run.span(s.fence, from, from + ticks)
    var p = from + ticks
    while (p < to && t[p] == ' ') p++
    var e = p
    while (e < to && t[e] != ' ' && t[e] != '\t') e++
    run.span(s.kind, p, e)
    var q = e
    while (q < to && t[q] == ' ') q++
    val kind = t.substring(p, e).lowercase()
    val hasAttrsHeader = kind == "map" || kind == "map-3d" || kind == "map-2d" || kind == "graph" || kind.startsWith("graph-")
    if (hasAttrsHeader && q < to) {
        var headerEnd = to
        while (headerEnd > q && (t[headerEnd - 1] == ' ' || t[headerEnd - 1] == '\r')) headerEnd--
        val brace = if (headerEnd > q && t[headerEnd - 1] == '}') lastIndexOfUpTo(t, '{', q, headerEnd - 1) else -1
        if (brace in q until headerEnd) {
            var titleEnd = brace
            while (titleEnd > q && t[titleEnd - 1] == ' ') titleEnd--
            run.span(s.title, q, titleEnd)
            attrs(run, brace, headerEnd, false)
        } else {
            run.span(s.title, q, to)
        }
    } else {
        run.span(s.title, q, to)
    }
    if (close < lineCount) run.span(s.fence, starts[close], starts[close] + ticks)
    when {
        kind == "graph" || kind.startsWith("graph-") ->
            for (l in open + 1 until close) graphLine(run, starts[l], ends[l])
        kind == "map" || kind == "map-3d" || kind == "map-2d" ->
            for (l in open + 1 until close) mapLine(run, starts[l], ends[l])
        kind == "api" -> {
            var requestSeen = false
            for (l in open + 1 until close) {
                val a = starts[l]
                val b = ends[l]
                var blank = true
                for (k in a until b) if (!t[k].isWhitespace()) { blank = false; break }
                if (blank) continue
                if (!requestSeen) { requestSeen = true; apiRequest(run, a, b) } else apiHeader(run, a, b)
            }
        }
    }
}

private fun graphLine(run: Run, from: Int, to: Int) {
    val t = run.text
    var p = from
    while (p < to && (t[p] == ' ' || t[p] == '\t')) p++
    if (p >= to || t[p].lowercaseChar().let { it != 'x' && it != 'y' }) return
    var q = p + 1
    while (q < to && t[q] == ' ') q++
    if (q >= to || t[q] != ':') return
    run.span(run.s.key, p, q + 1)
    formula(run, q + 1, to)
}

private fun mapLine(run: Run, from: Int, to: Int) {
    val t = run.text
    val s = run.s
    var p = from
    while (p < to && (t[p] == ' ' || t[p] == '\t')) p++
    if (p >= to) return

    val indented = p > from
    if (indented) {
        // Light YAML indented line: key: value, ![alt](file), or note prose
        val colon = t.indexOf(':', p)
        if (colon in (p + 1) until to) {
            val key = t.substring(p, colon).trim().lowercase()
            if (key in NOTEE_MAP_YAML_KEYS) {
                run.span(s.key, p, colon + 1)
                var v = colon + 1
                while (v < to && (t[v] == ' ' || t[v] == '\t')) v++
                var ve = to
                while (ve > v && (t[ve - 1] == ' ' || t[ve - 1] == '\r')) ve--
                if (ve > v) {
                    when (key) {
                        "date" -> run.span(s.number, v, ve)
                        "mode", "transport" -> run.span(s.keyword, v, ve)
                        "coords", "coord", "gps", "latlon" -> run.span(s.muted, v, ve)
                        "pays", "country", "iso" -> run.span(s.string, v, ve)
                        else -> inline(run, v, ve)
                    }
                }
                return
            }
        }
        inline(run, p, to)
        return
    }

    // Top-level step header: "- Tokyo"
    if ((t[p] == '-' || t[p] == '*' || t[p] == '•') && p + 1 < to && t[p + 1] == ' ') {
        run.span(s.mark, p, p + 1)
        p += 2
    }
    var nameEnd = to
    while (nameEnd > p && (t[nameEnd - 1] == ' ' || t[nameEnd - 1] == '\r')) nameEnd--
    if (nameEnd > p) run.span(s.title, p, nameEnd)
}

// A formula: a literal list, a column, an API path. Only a whole number token is a number
private fun formula(run: Run, from: Int, to: Int) {
    val t = run.text
    var p = from
    while (p < to) {
        val c = t[p]
        when {
            c == '"' -> {
                var e = p + 1
                while (e < to && t[e] != '"') e++
                val end = minOf(e + 1, to)
                run.span(run.s.string, p, end)
                p = end
            }
            c == '$' && p + 1 < to && t[p + 1] == '{' -> {
                var e = p + 2
                while (e < to && t[e] != '}') e++
                val end = minOf(e + 1, to)
                run.span(run.s.name, p, end)
                p = end
            }
            c.isLetterOrDigit() || c == '_' || c == '$' -> {
                var e = p + 1
                while (e < to && (t[e].isLetterOrDigit() || t[e] == '_' || t[e] == '.')) e++
                var numeric = true
                var dots = 0
                for (k in p until e) {
                    val ch = t[k]
                    if (ch == '.') {
                        if (++dots > 1) { numeric = false; break }
                    } else if (!ch.isDigit()) {
                        numeric = false
                        break
                    }
                }
                if (numeric) {
                    run.span(run.s.number, if (p > from && t[p - 1] == '-') p - 1 else p, e)
                } else if (!c.isDigit()) run.span(run.s.name, p, e)
                p = e
            }
            else -> p++
        }
    }
}

private fun apiRequest(run: Run, from: Int, to: Int) {
    val t = run.text
    var p = from
    while (p < to && (t[p] == ' ' || t[p] == '\t')) p++
    var e = p
    while (e < to && t[e].isLetter()) e++
    run.span(run.s.method, p, e)
    while (e < to && t[e] == ' ') e++
    var a = e
    while (a < to && t[a] != ' ' && t[a] != '\t' && t[a] != '\r') a++
    run.span(run.s.url, e, a)
    filled(run, e, a)
}

private fun apiHeader(run: Run, from: Int, to: Int) {
    val t = run.text
    var p = from
    while (p < to && (t[p] == ' ' || t[p] == '\t')) p++
    var e = p
    while (e < to && (t[e].isLetterOrDigit() || t[e] == '-')) e++
    if (e == p || e >= to || t[e] != ':') return
    run.span(run.s.key, p, e + 1)
    filled(run, e + 1, to)
}

// {{key}} and ${…} inside a request
private fun filled(run: Run, from: Int, to: Int) {
    val t = run.text
    var p = from
    while (p < to) {
        if (p + 1 < to && t[p] == '{' && t[p + 1] == '{') {
            val idx = indexOfDoubleBraceCloseUpTo(t, p + 2, to)
            if (idx >= 0) { run.span(run.s.directive, p, idx + 2); p = idx + 2; continue }
        } else if (p + 1 < to && t[p] == '$' && t[p + 1] == '{') {
            val idx = indexOfUpTo(t, '}', p + 2, to)
            if (idx >= 0) { run.span(run.s.name, p, idx + 1); p = idx + 1; continue }
        }
        p++
    }
}

private fun prose(run: Run, from: Int, to: Int) {
    val t = run.text
    val s = run.s
    var p = from
    while (p < to && (t[p] == ' ' || t[p] == '\t')) p++
    if (p >= to) return
    when (t[p]) {
        '#' -> {
            var e = p
            while (e < to && t[e] == '#') e++
            if (e - p <= 6 && (e == to || t[e] == ' ')) {
                run.span(s.keyword, p, to)
                inline(run, e, to)
                return
            }
        }
        ':' -> if (directiveLine(run, p, to)) return
        '>' -> {
            run.span(s.mark, p, p + 1)
            var q = p + 1
            while (q < to && t[q] == ' ') q++
            if (q + 1 < to && t[q] == '[' && t[q + 1] == '!') {
                val e = indexOfUpTo(t, ']', q, to)
                if (e >= q) {
                    var m = e + 1
                    if (m < to && (t[m] == '+' || t[m] == '-')) m++
                    run.span(s.keyword, q, m)
                    q = m
                }
            }
            inline(run, q, to)
            return
        }
        '-', '*', '_' -> if (isDivider(t, p, to)) { run.span(s.mark, p, to); return }
        'T', 't' -> if (tableCaption(run, p, to)) return
    }
    var q = p
    // A list item: its mark, then its task box
    val markEnd = listMarkEnd(t, p, to)
    if (markEnd > 0) {
        run.span(s.mark, p, markEnd)
        q = markEnd
        while (q < to && t[q] == ' ') q++
        if (q + 2 < to && t[q] == '[' && t[q + 2] == ']' && (t[q + 1] == ' ' || t[q + 1] == 'x' || t[q + 1] == 'X')) {
            run.span(s.mark, q, q + 3)
            q += 3
        }
    }
    if (indexOfUpTo(t, '|', p, to) >= 0) tableLine(run, p, to) else inline(run, q, to)
}

private fun isDivider(t: String, p: Int, to: Int): Boolean {
    val k = t[p]
    var count = 0
    for (i in p until to) {
        when (t[i]) {
            k -> count++
            ' ', '\t', '\r' -> {}
            else -> return false
        }
    }
    return count >= 3
}

private fun listMarkEnd(t: String, p: Int, to: Int): Int {
    if (t[p] == '-' || t[p] == '*') return if (p + 1 < to && t[p + 1] == ' ') p + 1 else 0
    var e = p
    while (e < to && t[e].isDigit()) e++
    if (e == p || e - p > 3 || e >= to - 1) return 0
    return if ((t[e] == '.' || t[e] == ')') && t[e + 1] == ' ') e + 1 else 0
}

// Table: caption {attrs}
private fun tableCaption(run: Run, p: Int, to: Int): Boolean {
    val t = run.text
    if (p + 5 > to || !t.regionMatches(p, "table", 0, 5, ignoreCase = true)) return false
    var q = p + 5
    while (q < to && t[q] == ' ') q++
    if (q >= to || t[q] != ':') return false
    run.span(run.s.directive, p, q + 1)
    var e = to
    if (to > q && t[to - 1] == '}') {
        val brace = lastIndexOfUpTo(t, '{', q, to - 1)
        if (brace in q until to) { e = brace; attrs(run, brace, to, false) }
    }
    run.span(run.s.title, q + 1, e)
    return true
}

private fun tableLine(run: Run, from: Int, to: Int) {
    val t = run.text
    val s = run.s
    var delimiter = true
    var dash = false
    for (i in from until to) {
        val ch = t[i]
        if (ch == '-' || ch == '—' || ch == '–') dash = true
        else if (ch != '|' && ch != ':' && ch != ' ' && ch != '\t' && ch != '\r') { delimiter = false; break }
    }
    if (delimiter && dash) { run.span(s.muted, from, to); return }
    var cell = from
    var i = from
    while (i < to) {
        if (t[i] == '\\') { i += 2; continue }
        if (t[i] == '|') {
            tableCellInline(run, cell, i)
            run.span(s.mark, i, i + 1)
            cell = i + 1
        }
        i++
    }
    tableCellInline(run, cell, to)
}

private fun tableCellInline(run: Run, from: Int, to: Int) {
    val t = run.text
    val s = run.s
    var cs = from
    while (cs < to && (t[cs] == ' ' || t[cs] == '\t' || t[cs] == '\u00A0')) cs++
    var ce = to
    while (ce > cs && (t[ce - 1] == ' ' || t[ce - 1] == '\t' || t[ce - 1] == '\u00A0')) ce--
    if (cs >= ce) return
    var contentEnd = ce
    if (t[ce - 1] == '}') {
        val brace = lastIndexOfUpTo(t, '{', cs, ce - 1)
        if (brace >= cs && (brace == cs || t[brace - 1] == ' ' || t[brace - 1] == '\t' || t[brace - 1] == '\u00A0') &&
            noteeCellSettingsOf(t, cs, ce) != null
        ) {
            attrs(run, brace, ce, false)
            contentEnd = brace
            while (contentEnd > cs && (t[contentEnd - 1] == ' ' || t[contentEnd - 1] == '\t' || t[contentEnd - 1] == '\u00A0')) contentEnd--
        }
    }
    if (cs >= contentEnd) return
    if (contentEnd - cs == 3 && t[cs] == '[' && t[cs + 2] == ']' && (t[cs + 1] == ' ' || t[cs + 1] == 'x' || t[cs + 1] == 'X')) {
        run.span(s.muted, cs, cs + 1)
        if (t[cs + 1] != ' ') run.span(s.kind, cs + 1, cs + 2)
        run.span(s.muted, cs + 2, cs + 3)
        return
    }
    inline(run, cs, contentEnd)
}

// ::var…, ::note…, :::details…, :::
private fun directiveLine(run: Run, p: Int, to: Int): Boolean {
    val t = run.text
    val s = run.s
    var e = p
    while (e < to && t[e] == ':') e++
    if (e - p !in 2..3) return false
    val nameFrom = e
    if (e < to && t[e].isLetter()) {
        while (e < to && (t[e].isLetterOrDigit() || t[e] == '_' || t[e] == '-')) e++
    } else if (e < to && t[e] != '\r' && t[e] != ' ') return false
    val nameLen = e - nameFrom
    val firstIsName = (nameLen == 3 && t.regionMatches(nameFrom, "var", 0, 3)) ||
        (nameLen >= 4 && t.regionMatches(nameFrom, "var-", 0, 4)) ||
        (nameLen == 4 && t.regionMatches(nameFrom, "note", 0, 4))
    run.span(s.directive, p, e)
    var q = e
    if (q < to && t[q] == '[') {
        var depth = 0
        var close = -1
        for (i in q until to) {
            if (t[i] == '[') depth++ else if (t[i] == ']') { depth--; if (depth == 0) { close = i; break } }
        }
        if (close > 0) {
            run.span(s.muted, q, q + 1)
            inline(run, q + 1, close)
            run.span(s.muted, close, close + 1)
            q = close + 1
        }
    }
    while (q < to && t[q] == ' ') q++
    if (q < to && t[q] == '{') {
        val close = lastIndexOfUpTo(t, '}', q, to - 1).let { if (it < q) to else it + 1 }
        attrs(run, q, close, firstIsName)
    }
    return true
}

// {k=v k2="v2" flag}: the first key is the name the note defines when [firstIsName]
private fun attrs(run: Run, from: Int, to: Int, firstIsName: Boolean) {
    val t = run.text
    val s = run.s
    run.span(s.muted, from, from + 1)
    var p = from + 1
    var first = true
    while (p < to) {
        val c = t[p]
        when {
            c == '}' -> { run.span(s.muted, p, p + 1); p++ }
            c.isLetter() -> {
                var e = p
                while (e < to && (t[e].isLetterOrDigit() || t[e] == '_' || t[e] == '-')) e++
                var eq = e
                while (eq < to && t[eq] == ' ') eq++
                run.span(if (first && firstIsName) s.name else s.key, p, e)
                if (eq < to && t[eq] == '=') {
                    run.span(s.muted, eq, eq + 1)
                    p = attrValue(run, eq + 1, to)
                } else p = e
                first = false
            }
            else -> p++
        }
    }
}

// Returns where the value ends
private fun attrValue(run: Run, from: Int, to: Int): Int {
    val t = run.text
    val s = run.s
    var p = from
    while (p < to && t[p] == ' ') p++
    if (p >= to) return p
    val close = when (t[p]) { '"' -> '"'; '“' -> '”'; '«' -> '»'; else -> null }
    if (close != null) {
        var e = p + 1
        while (e < to && t[e] != close) { if (t[e] == '\\') e++; e++ }
        val end = minOf(e + 1, to)
        run.span(s.string, p, end)
        return end
    }
    if (p + 1 < to && t[p] == '$' && t[p + 1] == '{') {
        val e = indexOfUpTo(t, '}', p + 2, to).let { if (it < 0) to else it + 1 }
        formula(run, p, e)
        return e
    }
    var e = p
    while (e < to && t[e] != ' ' && t[e] != '}') e++
    val len = e - p
    when {
        isUuid(t, p, e) -> run.span(s.muted, p, e)
        isAttrNumber(t, p, e) -> run.span(s.number, p, e)
        (len == 4 && t.regionMatches(p, "true", 0, 4)) || (len == 5 && t.regionMatches(p, "false", 0, 5)) -> run.span(s.keyword, p, e)
    }
    return e
}

private fun isAttrNumber(t: String, from: Int, to: Int): Boolean {
    var hasDigit = false
    for (i in from until to) {
        val ch = t[i]
        if (ch in '0'..'9') hasDigit = true
        else if (ch != '.' && ch != ',' && ch != '%' && ch != '-') return false
    }
    return hasDigit
}

private fun isUuid(w: String, from: Int = 0, to: Int = w.length): Boolean {
    if (to - from != 36) return false
    for (i in 0 until 36) {
        val ch = w[from + i]
        if (i == 8 || i == 13 || i == 18 || i == 23) { if (ch != '-') return false }
        else if (!(ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F')) return false
    }
    return true
}

// Values, addresses, attachments, inline directives, and calm Markdown emphasis/links/code
private fun inline(run: Run, from: Int, to: Int) {
    val t = run.text
    val s = run.s
    var p = from
    while (p < to) {
        val c = t[p]
        when {
            c == '\\' -> p += 2
            c == '`' -> {
                val e = indexOfUpTo(t, '`', p + 1, to)
                if (e >= p + 2) {
                    run.span(s.muted, p, p + 1)
                    run.span(s.inlineCode, p + 1, e)
                    run.span(s.muted, e, e + 1)
                    p = e + 1
                } else {
                    p = if (e >= p + 1) e + 1 else p + 1
                }
            }
            c == '*' && p + 1 < to && t[p + 1] == '*' -> {
                val close = findClosingMarker(t, p + 2, to, "**")
                if (close > p + 2) {
                    run.span(s.muted, p, p + 2)
                    run.span(s.bold, p + 2, close)
                    inline(run, p + 2, close)
                    run.span(s.muted, close, close + 2)
                    p = close + 2
                } else p += 2
            }
            c == '*' -> {
                val close = findClosingSingleStar(t, p + 1, to)
                if (close > p + 1) {
                    run.span(s.muted, p, p + 1)
                    run.span(s.italic, p + 1, close)
                    inline(run, p + 1, close)
                    run.span(s.muted, close, close + 1)
                    p = close + 1
                } else p++
            }
            c == '~' && p + 1 < to && t[p + 1] == '~' -> {
                val close = findClosingMarker(t, p + 2, to, "~~")
                if (close > p + 2) {
                    run.span(s.muted, p, p + 2)
                    run.span(s.strike, p + 2, close)
                    run.span(s.muted, close, close + 2)
                    p = close + 2
                } else p += 2
            }
            c == '[' -> {
                val next = markdownLink(run, p, to)
                if (next > p) p = next else p++
            }
            c == '$' -> {
                if (p + 1 < to && t[p + 1] == '{') {
                    val e = indexOfUpTo(t, '}', p + 2, to)
                    if (e >= 0) { formula(run, p, e + 1); p = e + 1 } else p++
                } else {
                    var e = p + 1
                    while (e < to && (t[e].isLetterOrDigit() || t[e] == '_' || t[e] == '.' && e + 1 < to && t[e + 1].isLetterOrDigit())) e++
                    if (e > p + 1 && !t[p + 1].isDigit()) { run.span(s.name, p, e); p = e } else p++
                }
            }
            (c == 'h' || c == 'H') && p + 7 < to && (t[p + 1] == 't' || t[p + 1] == 'T') && isUrlStart(t, p, to) -> {
                var e = p
                while (e < to && !t[e].isWhitespace() && t[e] != ')' && t[e] != '>' && t[e] != ']' && t[e] != '"' && t[e] != '|') e++
                while (e > p && t[e - 1] in ".,;:!?") e--
                run.span(s.url, p, e)
                p = e
            }
            c == '!' && p + 1 < to && t[p + 1] == '[' -> p = attachment(run, p, to)
            c == ':' && p + 1 < to && t[p + 1].isLetter() && (p == from || !t[p - 1].isLetterOrDigit()) -> {
                var e = p + 1
                while (e < to && (t[e].isLetterOrDigit() || t[e] == '-')) e++
                if (e < to && t[e] == '[') {
                    run.span(s.directive, p, e + 1)
                    val close = indexOfUpTo(t, ']', e, to)
                    if (close >= e) run.span(s.directive, close, close + 1)
                    p = e + 1
                } else p = e
            }
            else -> p++
        }
    }
}

private fun findClosingMarker(t: String, start: Int, to: Int, marker: String): Int {
    if (start >= to || t[start].isWhitespace()) return -1
    val m0 = marker[0]
    val m1 = marker[1]
    var i = start
    while (i + 2 <= to) {
        val ch = t[i]
        if (ch == '\\') { i += 2; continue }
        if (ch == '`') {
            val end = indexOfUpTo(t, '`', i + 1, to)
            i = if (end >= 0) end + 1 else i + 1
            continue
        }
        if (ch == m0 && t[i + 1] == m1 && !t[i - 1].isWhitespace()) return i
        i++
    }
    return -1
}

private fun findClosingSingleStar(t: String, start: Int, to: Int): Int {
    if (start >= to || t[start].isWhitespace() || t[start] == '*') return -1
    var i = start
    while (i < to) {
        val ch = t[i]
        if (ch == '\\') { i += 2; continue }
        if (ch == '`') {
            val end = indexOfUpTo(t, '`', i + 1, to)
            i = if (end >= 0) end + 1 else i + 1
            continue
        }
        if (ch == '*') {
            if (i + 1 < to && t[i + 1] == '*') { i += 2; continue }
            if (!t[i - 1].isWhitespace()) return i
        }
        i++
    }
    return -1
}

// [label](url): brackets muted, label underlined in url tint, target in url tint (or muted if UUID)
private fun markdownLink(run: Run, p: Int, to: Int): Int {
    val t = run.text
    val s = run.s
    val close = indexOfBracketParenUpTo(t, p + 1, to)
    if (close <= p + 1) return p
    val end = indexOfUpTo(t, ')', close + 2, to)
    if (end < 0) return p
    run.span(s.muted, p, p + 1)
    run.span(s.linkLabel, p + 1, close)
    run.span(s.muted, close, close + 2)
    run.span(if (isUuid(t, close + 2, end)) s.muted else s.url, close + 2, end)
    run.span(s.muted, end, end + 1)
    return end + 1
}

private fun isUrlStart(t: String, p: Int, to: Int): Boolean {
    if (p > 0 && t[p - 1].isLetterOrDigit()) return false
    return (p + 8 <= to && t.regionMatches(p, "https://", 0, 8, ignoreCase = true)) ||
        (p + 7 <= to && t.regionMatches(p, "http://", 0, 7, ignoreCase = true))
}

// ![caption](name.ext){w=60%}: the file name is one muted piece
private fun attachment(run: Run, p: Int, to: Int): Int {
    val t = run.text
    val s = run.s
    val close = indexOfBracketParenUpTo(t, p + 2, to)
    if (close < 0) return p + 2
    val end = indexOfUpTo(t, ')', close + 2, to)
    if (end < 0) return p + 2
    run.span(s.muted, p, p + 2)
    inline(run, p + 2, close)
    run.span(s.muted, close, end + 1)
    var e = end + 1
    if (e < to && t[e] == '{') {
        val b = indexOfUpTo(t, '}', e, to)
        if (b >= e) { attrs(run, e, b + 1, false); e = b + 1 }
    }
    return e
}

/**
 * Fast offset-shifting patch for [AnnotatedString] spans & annotations during typing on large notes,
 * strictly guaranteeing `result.text == newText` until asynchronous full highlighting finishes.
 */
fun patchHighlightedSpans(prev: AnnotatedString, newText: String): AnnotatedString {
    val oldText = prev.text
    if (prev.spanStyles.isEmpty() && prev.paragraphStyles.isEmpty() &&
        prev.getStringAnnotations(0, oldText.length).isEmpty()
    ) {
        return AnnotatedString(newText)
    }
    var prefix = 0
    val minLen = minOf(oldText.length, newText.length)
    while (prefix < minLen && oldText[prefix] == newText[prefix]) prefix++
    if (prefix == oldText.length && oldText.length == newText.length) return prev
    var suffix = 0
    val maxSuffix = minLen - prefix
    while (suffix < maxSuffix && oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]) suffix++
    return patchHighlightedSpans(prev, newText, prefix, oldText.length - prefix - suffix, newText.length - prefix - suffix)
}

fun patchHighlightedSpans(
    prev: AnnotatedString,
    newText: String,
    editStart: Int,
    oldLen: Int,
    newLen: Int,
): AnnotatedString {
    val oldText = prev.text
    if (oldLen == 0 && newLen == 0 && oldText.length == newText.length) return prev
    val oldEditEnd = editStart + oldLen
    val delta = newLen - oldLen
    val newTotal = newText.length
    val isPureInsert = oldLen == 0

    fun mapStart(s: Int): Int = when {
        s <= editStart -> s
        s >= oldEditEnd -> s + delta
        else -> editStart + newLen
    }.coerceIn(0, newTotal)

    fun mapEnd(e: Int): Int = when {
        e <= editStart -> e
        e >= oldEditEnd -> e + delta
        else -> editStart
    }.coerceIn(0, newTotal)

    val annotations = prev.getStringAnnotations(0, oldText.length)
    if (prev.paragraphStyles.isEmpty() && annotations.isEmpty()) {
        val patchedSpans = ArrayList<AnnotatedString.Range<SpanStyle>>(prev.spanStyles.size)
        for (span in prev.spanStyles) {
            if (isPureInsert) {
                if (span.end <= editStart && !(span.start == 0 && span.end == oldText.length)) {
                    patchedSpans.add(span)
                    continue
                }
                val ns: Int
                val ne: Int
                if (span.start == 0 && span.end == oldText.length) {
                    ns = 0
                    ne = newTotal
                } else if (span.start >= editStart) {
                    ns = span.start + delta
                    ne = span.end + delta
                } else {
                    ns = span.start
                    ne = span.end + delta
                }
                val cs = ns.coerceIn(0, newTotal)
                val ce = ne.coerceIn(0, newTotal)
                if (ce > cs) patchedSpans.add(AnnotatedString.Range(span.item, cs, ce))
            } else {
                if (span.end <= editStart) {
                    patchedSpans.add(span)
                    continue
                }
                val cs = mapStart(span.start)
                val ce = mapEnd(span.end)
                if (ce > cs) patchedSpans.add(AnnotatedString.Range(span.item, cs, ce))
            }
        }
        return AnnotatedString(text = newText, spanStyles = patchedSpans)
    }

    val builder = AnnotatedString.Builder(newTotal)
    builder.append(newText)
    for (span in prev.spanStyles) {
        val ns: Int
        val ne: Int
        if (isPureInsert) {
            if (span.start == 0 && span.end == oldText.length) {
                ns = 0
                ne = newTotal
            } else if (span.end <= editStart) {
                ns = span.start
                ne = span.end
            } else if (span.start >= editStart) {
                ns = span.start + delta
                ne = span.end + delta
            } else {
                ns = span.start
                ne = span.end + delta
            }
        } else {
            ns = mapStart(span.start)
            ne = mapEnd(span.end)
        }
        val cs = ns.coerceIn(0, newTotal)
        val ce = ne.coerceIn(0, newTotal)
        if (ce > cs) builder.addStyle(span.item, cs, ce)
    }
    for (para in prev.paragraphStyles) {
        val ns: Int
        val ne: Int
        if (isPureInsert) {
            if (para.end <= editStart) {
                ns = para.start
                ne = para.end
            } else if (para.start >= editStart) {
                ns = para.start + delta
                ne = para.end + delta
            } else {
                ns = para.start
                ne = para.end + delta
            }
        } else {
            ns = mapStart(para.start)
            ne = mapEnd(para.end)
        }
        val cs = ns.coerceIn(0, newTotal)
        val ce = ne.coerceIn(0, newTotal)
        if (ce > cs) builder.addStyle(para.item, cs, ce)
    }
    for (ann in annotations) {
        val ns: Int
        val ne: Int
        if (isPureInsert) {
            if (ann.end <= editStart) {
                ns = ann.start
                ne = ann.end
            } else if (ann.start >= editStart) {
                ns = ann.start + delta
                ne = ann.end + delta
            } else {
                ns = ann.start
                ne = ann.end + delta
            }
        } else {
            ns = mapStart(ann.start)
            ne = mapEnd(ann.end)
        }
        val cs = ns.coerceIn(0, newTotal)
        val ce = ne.coerceIn(0, newTotal)
        if (ce > cs || (ce == cs && ann.start == ann.end)) {
            builder.addStringAnnotation(ann.tag, ann.item, cs, ce)
        }
    }
    return builder.toAnnotatedString()
}
