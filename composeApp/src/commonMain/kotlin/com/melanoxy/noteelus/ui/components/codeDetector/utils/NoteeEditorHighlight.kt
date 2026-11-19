package com.melanoxy.noteelus.ui.components.codeDetector.utils

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.melanoxy.noteelus.ui.components.codeDetector.theme.CodeTheme
import com.melanoxy.noteelus.ui.theme.NoteeColors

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
    val muted = SpanStyle(color = c.textMuted)
    val mark = SpanStyle(color = t.colors.tag) // pipes, list and quote marks
    val directive = SpanStyle(color = t.colors.type)
    val keyword = SpanStyle(color = t.colors.keyword)
    val method = SpanStyle(color = t.colors.keyword, fontWeight = FontWeight.Bold)
}

private class Run(val text: String, val s: Styles) {
    val spans = ArrayList<AnnotatedString.Range<SpanStyle>>(text.length / 6 + 16)
    val bands = ArrayList<IntRange>()
    fun span(style: SpanStyle, from: Int, to: Int) {
        if (to > from) spans.add(AnnotatedString.Range(style, from, to))
    }
}

/**
 * The editor's colouring of a note, one pass over its lines. The body of a code fence stays plain:
 * prettify knows no language but the editor's own. Text with no colour of its own gets the theme's plain one.
 */
fun highlightNotee(text: String, colors: NoteeColors, theme: CodeTheme): AnnotatedString {
    val run = Run(text, Styles(colors, theme))
    run.span(run.s.plain, 0, text.length) // the base colour, so that no text is left to a default
    val starts = ArrayList<Int>()
    starts.add(0)
    for (i in text.indices) if (text[i] == '\n') starts.add(i + 1)
    val n = starts.size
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
            fence(run, starts, ends, i, close, ticks)
            i = close + 1
        } else {
            prose(run, starts[i], ends[i])
            i++
        }
    }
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

private fun fence(run: Run, starts: List<Int>, ends: IntArray, open: Int, close: Int, ticks: Int) {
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
    run.span(s.title, q, to)
    val kind = t.substring(p, e).lowercase()
    if (close < starts.size) run.span(s.fence, starts[close], starts[close] + ticks)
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
                if (t.substring(a, b).isBlank()) continue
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
    var p = from
    while (p < to && (t[p] == ' ' || t[p] == '\t')) p++
    if (p >= to) return
    if ((t[p] == '-' || t[p] == '*') && p + 1 < to && t[p + 1] == ' ') {
        run.span(run.s.fence, p, p + 1)
        p += 2
    }
    var firstPipe = p
    while (firstPipe < to && !(t[firstPipe] == '|' && (firstPipe == from || t[firstPipe - 1] != '\\'))) firstPipe++
    if (firstPipe > p) run.span(run.s.title, p, firstPipe)
    var i = firstPipe
    while (i < to) {
        if (t[i] == '|' && (i == from || t[i - 1] != '\\')) {
            run.span(run.s.fence, i, i + 1)
        }
        i++
    }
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
                val word = t.substring(p, e)
                val numeric = word.all { it.isDigit() || it == '.' } && word.count { it == '.' } <= 1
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
        if (t.startsWith("{{", p)) {
            val e = t.indexOf("}}", p + 2).let { if (it < 0 || it >= to) -1 else it + 2 }
            if (e > 0) { run.span(run.s.directive, p, e); p = e; continue }
        } else if (t.startsWith("\${", p)) {
            val e = t.indexOf('}', p + 2).let { if (it < 0 || it >= to) -1 else it + 1 }
            if (e > 0) { run.span(run.s.name, p, e); p = e; continue }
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
            if (t.startsWith("[!", q)) {
                val e = t.indexOf(']', q)
                if (e in q until to) {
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
    if (t.indexOf('|', p).let { it in p until to }) tableLine(run, p, to) else inline(run, q, to)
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
    if (!t.regionMatches(p, "table", 0, 5, ignoreCase = true)) return false
    var q = p + 5
    while (q < to && t[q] == ' ') q++
    if (q >= to || t[q] != ':') return false
    run.span(run.s.directive, p, q + 1)
    var e = to
    val brace = t.lastIndexOf('{', to)
    if (brace in q until to && t.lastIndexOf('}', to) == to - 1) { e = brace; attrs(run, brace, to, false) }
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
            inline(run, cell, i)
            run.span(s.mark, i, i + 1)
            cell = i + 1
        }
        i++
    }
    inline(run, cell, to)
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
    val named = t.substring(nameFrom, e)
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
        val close = t.lastIndexOf('}', to - 1).let { if (it < q) to else it + 1 }
        attrs(run, q, close, named == "var" || named.startsWith("var-") || named == "note")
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
    if (t.startsWith("\${", p)) {
        val e = t.indexOf('}', p).let { if (it < 0 || it >= to) to else it + 1 }
        formula(run, p, e)
        return e
    }
    var e = p
    while (e < to && t[e] != ' ' && t[e] != '}') e++
    val word = t.substring(p, e)
    when {
        isUuid(word) -> run.span(s.muted, p, e)
        word.any { it.isDigit() } && word.all { it.isDigit() || it == '.' || it == ',' || it == '%' || it == '-' } ->
            run.span(s.number, p, e)
        word == "true" || word == "false" -> run.span(s.keyword, p, e)
    }
    return e
}

private fun isUuid(w: String): Boolean {
    if (w.length != 36) return false
    for (i in 0 until 36) {
        val ch = w[i]
        if (i == 8 || i == 13 || i == 18 || i == 23) { if (ch != '-') return false }
        else if (!(ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F')) return false
    }
    return true
}

// Values, addresses, attachments, inline directives; the rest stays as typed
private fun inline(run: Run, from: Int, to: Int) {
    val t = run.text
    val s = run.s
    var p = from
    while (p < to) {
        val c = t[p]
        when {
            c == '\\' -> p += 2
            c == '`' -> {
                val e = t.indexOf('`', p + 1)
                p = if (e in p + 1 until to) e + 1 else p + 1
            }
            c == '$' -> {
                if (p + 1 < to && t[p + 1] == '{') {
                    val e = t.indexOf('}', p + 2).let { if (it < 0 || it >= to) -1 else it + 1 }
                    if (e > 0) { formula(run, p, e); p = e } else p++
                } else {
                    var e = p + 1
                    while (e < to && (t[e].isLetterOrDigit() || t[e] == '_' || t[e] == '.' && e + 1 < to && t[e + 1].isLetterOrDigit())) e++
                    if (e > p + 1 && !t[p + 1].isDigit()) { run.span(s.name, p, e); p = e } else p++
                }
            }
            (c == 'h' || c == 'H') && isUrlStart(t, p) -> {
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
                    val close = t.indexOf(']', e)
                    if (close in e until to) run.span(s.directive, close, close + 1)
                    p = e + 1
                } else p = e
            }
            else -> p++
        }
    }
}

private fun isUrlStart(t: String, p: Int): Boolean {
    if (p > 0 && t[p - 1].isLetterOrDigit()) return false
    return t.regionMatches(p, "https://", 0, 8, ignoreCase = true) || t.regionMatches(p, "http://", 0, 7, ignoreCase = true)
}

// ![caption](name.ext){w=60%}: the file name is one muted piece
private fun attachment(run: Run, p: Int, to: Int): Int {
    val t = run.text
    val s = run.s
    val close = t.indexOf("](", p + 2).let { if (it < 0 || it >= to) -1 else it }
    if (close < 0) return p + 2
    val end = t.indexOf(')', close + 2).let { if (it < 0 || it >= to) -1 else it }
    if (end < 0) return p + 2
    run.span(s.muted, p, p + 2)
    inline(run, p + 2, close)
    run.span(s.muted, close, end + 1)
    var e = end + 1
    if (e < to && t[e] == '{') {
        val b = t.indexOf('}', e)
        if (b in e until to) { attrs(run, e, b + 1, false); e = b + 1 }
    }
    return e
}
