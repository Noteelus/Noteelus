package com.melanoxy.noteelus.core.notee

private val HEAD_STYLE_SCRIPT_REGEX = Regex(
    """<(head|style|script)\b[^>]*>[\s\S]*?</\1\s*>""",
    setOf(RegexOption.IGNORE_CASE),
)
private val HTML_COMMENT_REGEX = Regex("""<!--[\s\S]*?-->""")
private val META_TAG_REGEX = Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE)
private val TAG_OR_TEXT_REGEX = Regex("""<(/?)([a-zA-Z][a-zA-Z0-9]*)\b([^>]*)>|([^<]+)""")
private val ATTR_REGEX = Regex("""([a-zA-Z_:][-a-zA-Z0-9_:.]*)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))""")
private val FONT_WEIGHT_NORMAL_REGEX = Regex("""font-weight\s*:\s*(normal|400)\b""", RegexOption.IGNORE_CASE)
private val FONT_WEIGHT_BOLD_REGEX = Regex("""font-weight\s*:\s*(bold|bolder|[6-9]00)\b""", RegexOption.IGNORE_CASE)
private val FONT_STYLE_NORMAL_REGEX = Regex("""font-style\s*:\s*normal\b""", RegexOption.IGNORE_CASE)
private val FONT_STYLE_ITALIC_REGEX = Regex("""font-style\s*:\s*(italic|oblique)\b""", RegexOption.IGNORE_CASE)
private val TEXT_DECORATION_UNDERLINE_REGEX = Regex("""text-decoration(?:-line)?\s*:[^;]*\bunderline\b""", RegexOption.IGNORE_CASE)
private val TEXT_DECORATION_STRIKE_REGEX = Regex("""text-decoration(?:-line)?\s*:[^;]*\bline-through\b""", RegexOption.IGNORE_CASE)
private val MULTI_BLANK_LINES_REGEX = Regex("""\n{3,}""")
private val HEADING_PREFIX_REGEX = Regex("""^(#{1,6})\s+(.+)$""")
private val QUOTE_PREFIX_REGEX = Regex("""^>\s+(.+)$""")
private val LIST_ITEM_PREFIX_REGEX = Regex("""^(?:[-*+]\s+(?:\[[ xX]\]\s+)?|\d+\.\s+)(.+)$""")
private val HTML_ENTITY_REGEX = Regex("""&(#x[0-9a-fA-F]+|#\d+|[a-zA-Z]+);""")

private val VOID_TAGS = setOf("br", "hr", "img", "input", "meta", "link", "col", "area", "base", "embed", "param", "source", "track", "wbr")
private val BLOCK_TAGS = setOf("p", "div", "section", "article", "header", "footer", "main", "aside", "nav", "table", "tr")

private enum class InlineFormat { Bold, Italic, Underline, Strike, Code }

private class OpenElement(
    val tag: String,
    val formats: List<InlineFormat> = emptyList(),
    val linkUrl: String? = null,
    val headingLevel: Int = 0,
    val isQuote: Boolean = false,
    val isPre: Boolean = false,
    val listKind: ListKind? = null,
    val isListItem: Boolean = false,
    val preStartIndex: Int = 0,
    val linkStartIndex: Int = 0,
    val linkLabelStartIndex: Int = 0,
    val formatStartIndex: Int = 0,
    val formatOpenLen: Int = 0,
)

private enum class ListKind { Unordered, Ordered }

// Converts external clipboard HTML (Chrome, Gmail, Google Docs, Slack, etc.) into Notee syntax.
// Returns null if the HTML belongs to Noteelus itself (handled by extractNoteeClipboardPayload) or
// carries no meaningful formatting beyond the plain text.
fun htmlToNoteeClipboardPayload(html: String, plain: String): NoteeClipboardPayload? {
    if (html.isEmpty() || html.contains("<!--noteelus-v1:")) return null
    val fragment = sliceHtmlFragment(html)
    val cleaned = fragment
        .replace(HEAD_STYLE_SCRIPT_REGEX, "")
        .replace(HTML_COMMENT_REGEX, "")
        .replace(META_TAG_REGEX, "")

    val out = StringBuilder(cleaned.length)
    val stack = ArrayList<OpenElement>()
    var inPre = false
    var inCode = false
    var quoteDepth = 0
    val listStack = ArrayList<ListKind>()
    var atLineStart = true
    var hasRichConstruct = false

    fun activeFormatCount(fmt: InlineFormat): Int {
        var count = 0
        for (el in stack) if (fmt in el.formats) count++
        return count
    }

    fun isInsideLink(): Boolean = stack.any { it.linkUrl != null }

    fun ensureBlankLine() {
        if (out.isEmpty()) return
        val len = out.length
        when {
            len >= 2 && out[len - 1] == '\n' && out[len - 2] == '\n' -> Unit
            out[len - 1] == '\n' -> out.append('\n')
            else -> out.append("\n\n")
        }
        atLineStart = true
    }

    fun ensureSingleNewline() {
        if (out.isEmpty()) return
        if (out[out.length - 1] != '\n') out.append('\n')
        atLineStart = true
    }

    fun writeLinePrefixIfNeeded() {
        if (!atLineStart) return
        if (quoteDepth > 0 && !inPre) {
            repeat(quoteDepth) { out.append("> ") }
        }
        atLineStart = false
    }

    fun appendFormatMarker(fmt: InlineFormat, opening: Boolean) {
        when (fmt) {
            InlineFormat.Bold -> out.append("**")
            InlineFormat.Italic -> out.append("*")
            InlineFormat.Underline -> out.append(if (opening) ":u[" else "]")
            InlineFormat.Strike -> out.append("~~")
            InlineFormat.Code -> out.append("`")
        }
    }

    fun closeElement(el: OpenElement) {
        if (el.isPre) {
            inPre = false
            val codeContent = out.substring(el.preStartIndex).trimEnd('\n')
            out.setLength(el.preStartIndex)
            ensureBlankLine()
            out.append("```\n").append(codeContent).append("\n```")
            hasRichConstruct = true
            ensureBlankLine()
            return
        }
        if (el.linkUrl != null) {
            val label = out.substring(el.linkLabelStartIndex).trim()
            val url = el.linkUrl
            out.setLength(el.linkStartIndex)
            if (label.isEmpty() || label == url) {
                out.append(url)
            } else {
                out.append('[').append(label).append("](").append(url).append(')')
            }
            hasRichConstruct = true
            return
        }
        var trailingSpaces = ""
        val hasEmphasis = el.formats.any { it == InlineFormat.Bold || it == InlineFormat.Italic || it == InlineFormat.Strike }
        if (hasEmphasis && !inPre && !inCode && el.formatOpenLen > 0) {
            val contentStart = (el.formatStartIndex + el.formatOpenLen).coerceAtMost(out.length)
            // Move leading spaces right after opening markers outside the emphasis markers (Google Docs / Chrome)
            var leadEnd = contentStart
            while (leadEnd < out.length && out[leadEnd] == ' ') leadEnd++
            if (leadEnd > contentStart && leadEnd < out.length) {
                val markers = out.substring(el.formatStartIndex, contentStart)
                val spaces = out.substring(contentStart, leadEnd)
                out.deleteRange(el.formatStartIndex, leadEnd).insert(el.formatStartIndex, spaces + markers)
            }
            // Move trailing spaces right before closing markers outside the emphasis markers
            var trailStart = out.length
            while (trailStart > contentStart && out[trailStart - 1] == ' ') trailStart--
            if (trailStart < out.length && trailStart > el.formatStartIndex + el.formatOpenLen) {
                trailingSpaces = out.substring(trailStart)
                out.setLength(trailStart)
            }
        }
        for (fmt in el.formats.asReversed()) {
            if (fmt == InlineFormat.Code) {
                inCode = false
                appendFormatMarker(fmt, opening = false)
            } else if (!inPre && !inCode && activeFormatCount(fmt) == 0) {
                appendFormatMarker(fmt, opening = false)
            }
        }
        if (trailingSpaces.isNotEmpty()) out.append(trailingSpaces)
        if (el.headingLevel > 0) {
            ensureBlankLine()
        } else if (el.isQuote) {
            quoteDepth = (quoteDepth - 1).coerceAtLeast(0)
            ensureBlankLine()
        } else if (el.listKind != null) {
            if (listStack.isNotEmpty()) listStack.removeAt(listStack.lastIndex)
            if (listStack.isEmpty()) ensureBlankLine() else ensureSingleNewline()
        } else if (el.isListItem) {
            ensureSingleNewline()
        } else if (el.tag in BLOCK_TAGS) {
            if (el.tag == "tr") ensureSingleNewline() else ensureBlankLine()
        }
    }

    for (match in TAG_OR_TEXT_REGEX.findAll(cleaned)) {
        val textChunk = match.groupValues[4]
        if (textChunk.isNotEmpty()) {
            val decoded = decodeHtmlEntities(textChunk)
            if (inPre || inCode) {
                out.append(decoded.replace("\r\n", "\n").replace('\r', '\n'))
                if (decoded.isNotEmpty()) atLineStart = decoded.endsWith('\n')
            } else {
                val collapsed = decoded.replace(Regex("""[\r\n\t]+"""), " ")
                val normalized = if (atLineStart) collapsed.trimStart(' ') else collapsed
                if (normalized.isNotEmpty()) {
                    // Collapse consecutive spaces outside <pre>/<code>
                    val trimmed = buildString(normalized.length) {
                        var prevSpace = out.isNotEmpty() && (out.last() == ' ' || out.last() == '\n')
                        for (c in normalized) {
                            if (c == ' ') {
                                if (!prevSpace) append(c)
                                prevSpace = true
                            } else {
                                append(c)
                                prevSpace = false
                            }
                        }
                    }
                    if (trimmed.isNotEmpty()) {
                        writeLinePrefixIfNeeded()
                        out.append(trimmed)
                    }
                }
            }
            continue
        }

        val isClosing = match.groupValues[1] == "/"
        val tag = match.groupValues[2].lowercase()
        val rawAttrs = match.groupValues[3]

        if (isClosing) {
            val idx = stack.indexOfLast { it.tag == tag }
            if (idx >= 0) {
                // Close any nested unclosed elements down to idx cleanly
                for (i in stack.lastIndex downTo idx) {
                    closeElement(stack.removeAt(i))
                }
            }
            continue
        }

        if (tag == "br") {
            if (inPre) out.append('\n') else out.append('\n')
            atLineStart = true
            continue
        }
        if (tag == "hr") {
            ensureBlankLine()
            out.append("---")
            hasRichConstruct = true
            ensureBlankLine()
            continue
        }
        if (tag in VOID_TAGS) continue

        val attrs = parseHtmlAttrs(rawAttrs)
        val style = attrs["style"].orEmpty()

        // Headings h1..h6
        if (tag.length == 2 && tag[0] == 'h' && tag[1] in '1'..'6') {
            val level = tag[1] - '0'
            ensureBlankLine()
            writeLinePrefixIfNeeded()
            repeat(level) { out.append('#') }
            out.append(' ')
            hasRichConstruct = true
            stack += OpenElement(tag = tag, headingLevel = level)
            continue
        }

        when (tag) {
            "pre" -> {
                ensureBlankLine()
                inPre = true
                stack += OpenElement(tag = tag, isPre = true, preStartIndex = out.length)
                continue
            }
            "blockquote" -> {
                ensureBlankLine()
                quoteDepth++
                hasRichConstruct = true
                stack += OpenElement(tag = tag, isQuote = true)
                continue
            }
            "ul", "ol" -> {
                if (listStack.isEmpty()) ensureBlankLine() else ensureSingleNewline()
                val kind = if (tag == "ol") ListKind.Ordered else ListKind.Unordered
                listStack += kind
                hasRichConstruct = true
                stack += OpenElement(tag = tag, listKind = kind)
                continue
            }
            "li" -> {
                ensureSingleNewline()
                writeLinePrefixIfNeeded()
                val indent = (listStack.size - 1).coerceAtLeast(0)
                repeat(indent) { out.append("  ") }
                val marker = if (listStack.lastOrNull() == ListKind.Ordered) "1. " else "- "
                out.append(marker)
                hasRichConstruct = true
                stack += OpenElement(tag = tag, isListItem = true)
                continue
            }
            "a" -> {
                val href = attrs["href"]?.trim()?.takeIf {
                    it.startsWith("https://", ignoreCase = true) ||
                        it.startsWith("http://", ignoreCase = true) ||
                        it.startsWith("mailto:", ignoreCase = true)
                }
                if (href != null) {
                    writeLinePrefixIfNeeded()
                    val start = out.length
                    stack += OpenElement(tag = tag, linkUrl = href, linkStartIndex = start, linkLabelStartIndex = start)
                    continue
                }
            }
            "code" -> {
                if (!inPre) {
                    writeLinePrefixIfNeeded()
                    appendFormatMarker(InlineFormat.Code, opening = true)
                    inCode = true
                    hasRichConstruct = true
                    stack += OpenElement(tag = tag, formats = listOf(InlineFormat.Code))
                    continue
                }
                stack += OpenElement(tag = tag)
                continue
            }
            "td", "th" -> {
                if (!atLineStart && out.isNotEmpty() && out.last() != '\t') out.append('\t')
                stack += OpenElement(tag = tag)
                continue
            }
        }

        if (tag in BLOCK_TAGS) {
            ensureBlankLine()
        }

        val formats = ArrayList<InlineFormat>(2)
        if (!inPre && !inCode) {
            // Bold: skip Google Docs' <b style="font-weight:normal"> wrapper!
            val wantsBold = (tag == "strong" || tag == "b") && !FONT_WEIGHT_NORMAL_REGEX.containsMatchIn(style) ||
                FONT_WEIGHT_BOLD_REGEX.containsMatchIn(style)
            val wantsItalic = (tag == "em" || tag == "i") && !FONT_STYLE_NORMAL_REGEX.containsMatchIn(style) ||
                FONT_STYLE_ITALIC_REGEX.containsMatchIn(style)
            val wantsUnderline = !isInsideLink() && (tag == "u" || TEXT_DECORATION_UNDERLINE_REGEX.containsMatchIn(style))
            val wantsStrike = tag == "s" || tag == "del" || tag == "strike" || TEXT_DECORATION_STRIKE_REGEX.containsMatchIn(style)

            if (wantsBold && activeFormatCount(InlineFormat.Bold) == 0) formats += InlineFormat.Bold
            if (wantsItalic && activeFormatCount(InlineFormat.Italic) == 0) formats += InlineFormat.Italic
            if (wantsUnderline && activeFormatCount(InlineFormat.Underline) == 0) formats += InlineFormat.Underline
            if (wantsStrike && activeFormatCount(InlineFormat.Strike) == 0) formats += InlineFormat.Strike
        }

        var formatStart = out.length
        var formatOpenLen = 0
        if (formats.isNotEmpty()) {
            writeLinePrefixIfNeeded()
            formatStart = out.length
            for (fmt in formats) {
                appendFormatMarker(fmt, opening = true)
                hasRichConstruct = true
            }
            formatOpenLen = out.length - formatStart
        }
        stack += OpenElement(tag = tag, formats = formats, formatStartIndex = formatStart, formatOpenLen = formatOpenLen)
    }

    while (stack.isNotEmpty()) {
        closeElement(stack.removeAt(stack.lastIndex))
    }

    val converted = out.toString()
        .replace(MULTI_BLANK_LINES_REGEX, "\n\n")
        .lines()
        .joinToString("\n") { it.trimEnd(' ') }
        .trim('\n', ' ')

    if (converted.isEmpty() || !hasRichConstruct) return null
    if (converted == plain.trim()) return null

    // Strip empty formatting pairs produced by whitespace-only tags (e.g. "****" or ":u[]")
    val sanitized = converted
        .replace("****", "")
        .replace("~~~~", "")
        .replace(":u[]", "")
        .trim('\n', ' ')
    if (sanitized.isEmpty() || sanitized == plain.trim()) return null

    // Separate single-line block prefix (e.g. Chrome <h1>) into blockRaw + inlineRaw so pasting into
    // the middle of an existing sentence doesn't inject literal "# ".
    if ('\n' !in sanitized) {
        HEADING_PREFIX_REGEX.matchEntire(sanitized)?.let { m ->
            return NoteeClipboardPayload(plain = plain, inlineRaw = m.groupValues[2], blockRaw = sanitized, html = html)
        }
        QUOTE_PREFIX_REGEX.matchEntire(sanitized)?.let { m ->
            return NoteeClipboardPayload(plain = plain, inlineRaw = m.groupValues[1], blockRaw = sanitized, html = html)
        }
        LIST_ITEM_PREFIX_REGEX.matchEntire(sanitized)?.let { m ->
            return NoteeClipboardPayload(plain = plain, inlineRaw = m.groupValues[1], blockRaw = sanitized, html = html)
        }
        return NoteeClipboardPayload(plain = plain, inlineRaw = sanitized, blockRaw = null, html = html)
    }
    return NoteeClipboardPayload(plain = plain, inlineRaw = null, blockRaw = sanitized, html = html)
}

private fun sliceHtmlFragment(html: String): String {
    val startMarker = "<!--StartFragment-->"
    val endMarker = "<!--EndFragment-->"
    val start = html.indexOf(startMarker)
    val end = if (start >= 0) html.indexOf(endMarker, start + startMarker.length) else -1
    if (start >= 0 && end > start) {
        return html.substring(start + startMarker.length, end)
    }
    return html
}

private fun parseHtmlAttrs(rawAttrs: String): Map<String, String> {
    if (rawAttrs.isBlank()) return emptyMap()
    val map = HashMap<String, String>(4)
    for (m in ATTR_REGEX.findAll(rawAttrs)) {
        val key = m.groupValues[1].lowercase()
        val value = m.groupValues[2].ifEmpty { m.groupValues[3].ifEmpty { m.groupValues[4] } }
        map[key] = decodeHtmlEntities(value)
    }
    return map
}

private fun decodeHtmlEntities(text: String): String {
    if ('&' !in text) return text
    return HTML_ENTITY_REGEX.replace(text) { m ->
        val entity = m.groupValues[1]
        when {
            entity.startsWith("#x", ignoreCase = true) ->
                entity.substring(2).toIntOrNull(16)?.let { codePointToString(it) } ?: m.value
            entity.startsWith("#") ->
                entity.substring(1).toIntOrNull()?.let { codePointToString(it) } ?: m.value
            else -> when (entity.lowercase()) {
                "amp" -> "&"
                "lt" -> "<"
                "gt" -> ">"
                "quot" -> "\""
                "apos" -> "'"
                "nbsp" -> " "
                "ndash" -> "–"
                "mdash" -> "—"
                "hellip" -> "…"
                "lsquo" -> "‘"
                "rsquo" -> "’"
                "ldquo" -> "“"
                "rdquo" -> "”"
                "laquo" -> "«"
                "raquo" -> "»"
                else -> m.value
            }
        }
    }
}

private fun codePointToString(cp: Int): String = when {
    cp in 0..0xFFFF -> cp.toChar().toString()
    cp in 0x10000..0x10FFFF -> {
        val adjusted = cp - 0x10000
        val high = (0xD800 + (adjusted shr 10)).toChar()
        val low = (0xDC00 + (adjusted and 0x3FF)).toChar()
        "$high$low"
    }
    else -> ""
}
