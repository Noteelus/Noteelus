package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.notee.NoteeColor

private const val MAX_HTML_DEPTH = 64

private val HTML_VOID_TAGS = setOf(
    "area", "base", "br", "col", "embed", "hr", "img", "input",
    "link", "meta", "param", "source", "track", "wbr",
)

private val HTML_RAW_TEXT_TAGS = setOf("script", "style", "noscript", "template", "textarea")

private val HTML_BLOCK_AUTOCLOSE_ON_P = setOf(
    "address", "article", "aside", "blockquote", "div", "dl", "dt", "dd",
    "fieldset", "figcaption", "figure", "footer", "form", "h1", "h2", "h3",
    "h4", "h5", "h6", "header", "hr", "li", "main", "nav", "ol", "p", "pre",
    "section", "table", "ul",
)

private val HTML_HEADING_TAGS = setOf("h1", "h2", "h3", "h4", "h5", "h6")

private val MONOSPACE_FONT_KEYWORDS = listOf(
    "courier", "menlo", "monaco", "consolas", "monospace",
    "dejavu sans mono", "liberation mono", "fira code", "jetbrains mono",
    "sf mono", "andale mono", "lucida console", "ubuntu mono",
    "source code pro", "roboto mono", "inconsolata",
)

// Decodes HTML bytes honoring BOM or declared <meta charset=...>, with UTF-8 -> Windows-1252 fallback.
internal fun decodeHtmlBytes(bytes: ByteArray): String? {
    if (bytes.isEmpty()) return ""
    if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
        return decodeImportedText(bytes)
    }
    if (bytes.size >= 2 &&
        ((bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) || (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()))
    ) {
        return decodeImportedText(bytes)
    }

    val charset = sniffHtmlCharset(bytes)?.lowercase()
    val raw = when {
        charset == "windows-1252" || charset == "cp1252" || charset == "iso-8859-1" ||
            charset == "latin1" || charset == "latin-1" || charset == "iso_8859-1" ->
            decodeWindows1252OrNull(bytes)

        else -> decodeStrictUtf8OrNull(bytes) ?: decodeWindows1252OrNull(bytes)
    } ?: return null

    return normalizeLineEndings(raw.removePrefix("\uFEFF"))
}

private fun sniffHtmlCharset(bytes: ByteArray): String? {
    val limit = minOf(bytes.size, 2048)
    val ascii = buildString(limit) {
        for (i in 0 until limit) {
            val b = bytes[i].toInt() and 0xFF
            if (b in 0x20..0x7E || b == 0x09 || b == 0x0A || b == 0x0D) append(b.toChar()) else append(' ')
        }
    }
    val metaMatch = HTML_META_CHARSET_REGEX.find(ascii)
    if (metaMatch != null) return metaMatch.groupValues[1].trim()
    val contentMatch = HTML_CONTENT_CHARSET_REGEX.find(ascii)
    return contentMatch?.groupValues?.getOrNull(1)?.trim()
}

private val HTML_META_CHARSET_REGEX =
    Regex("""<meta\b[^>]*\bcharset\s*=\s*["']?\s*([a-zA-Z0-9._-]+)""", RegexOption.IGNORE_CASE)
private val HTML_CONTENT_CHARSET_REGEX =
    Regex("""charset\s*=\s*([a-zA-Z0-9._-]+)""", RegexOption.IGNORE_CASE)

internal fun isHtmlContent(text: String): Boolean {
    var i = 0
    while (i < text.length) {
        while (i < text.length && text[i].isWhitespace()) i++
        if (i >= text.length) return false
        when {
            text.startsWith("<!--", i) -> {
                val end = text.indexOf("-->", i + 4)
                if (end < 0) return false
                i = end + 3
            }

            text.startsWith("<?", i) -> {
                val end = text.indexOf("?>", i + 2)
                if (end < 0) return false
                i = end + 2
            }

            text.startsWith("<!doctype", i, ignoreCase = true) -> {
                return text.regionMatches(i + 9, " html", 0, 5, ignoreCase = true) ||
                    text.startsWith("<!doctype html", i, ignoreCase = true)
            }

            text[i] == '<' -> {
                var j = i + 1
                if (j < text.length && text[j] == '/') j++
                val tagStart = j
                while (j < text.length && (text[j].isLetterOrDigit() || text[j] == '-')) j++
                if (j == tagStart) return false
                if (j < text.length && text[j] != '>' && text[j] != '/' && !text[j].isWhitespace()) return false
                val tag = text.substring(tagStart, j).lowercase()
                return tag in HTML_SNIFF_TAGS
            }

            else -> return false
        }
    }
    return false
}

private val HTML_SNIFF_TAGS = setOf(
    "html", "head", "body", "title", "meta", "link", "style", "script",
    "h1", "h2", "h3", "h4", "h5", "h6", "p", "div", "section", "article",
    "main", "header", "footer", "nav", "aside", "blockquote", "pre",
    "ul", "ol", "li", "dl", "dt", "dd", "table", "thead", "tbody", "tr",
    "td", "th", "hr", "br", "img", "a", "b", "strong", "i", "em", "u",
    "s", "del", "strike", "mark", "span", "code", "font", "figure", "svg",
)

private val WHITESPACE_REGEX = Regex("\\s+")
private val CSS_FONT_BOLD_REGEX = Regex("\\bbold\\b")
private val CSS_FONT_ITALIC_REGEX = Regex("\\b(italic|oblique)\\b")

private sealed interface HtmlNode
private class HtmlText(val text: String) : HtmlNode
private class HtmlElement(
    val tag: String,
    val attributes: Map<String, String>,
    val children: MutableList<HtmlNode> = mutableListOf(),
) : HtmlNode {
    private var cachedClasses: List<String>? = null
    fun attr(name: String): String? = attributes[name]
    fun classes(): List<String> {
        cachedClasses?.let { return it }
        val raw = attributes["class"]
        val parsed = if (raw.isNullOrBlank()) emptyList() else splitWhitespaceTokens(raw)
        cachedClasses = parsed
        return parsed
    }
}

private fun splitWhitespaceTokens(raw: String): List<String> {
    val out = ArrayList<String>(4)
    var i = 0
    val len = raw.length
    while (i < len) {
        while (i < len && raw[i].isWhitespace()) i++
        val start = i
        while (i < len && !raw[i].isWhitespace()) i++
        if (i > start) out += raw.substring(start, i)
    }
    return out
}

// Parses HTML text into an ImportedOutcome using tolerant iterative scanning and CSS extraction.
internal fun readHtmlDocument(html: String): ImportOutcome {
    if (html.isBlank()) return ImportRefused(ImportRefusal.Empty)

    val losses = LossCounter()
    val pictures = PictureCollector()
    val root = parseHtmlTolerantly(html)
    val styleSheets = collectStyleSheets(root)
    val converter = HtmlConverter(styleSheets, pictures, losses)
    converter.processDocument(root)

    val blocks = converter.buildBlocks()
    val resolvedLosses = losses.snapshot()
    if (blocks.isEmpty() && pictures.pictures.isEmpty() && resolvedLosses.isEmpty()) {
        return ImportRefused(ImportRefusal.Empty)
    }
    val docTitle = converter.documentTitle?.takeIf { it.isNotBlank() } ?: firstHeadingText(blocks)
    return ImportedNote(
        ImportedDocument(
            title = docTitle,
            pictures = pictures.pictures,
            readerLosses = resolvedLosses,
            blocks = blocks,
        )
    )
}

// Iterative tolerant HTML parser capped at MAX_HTML_DEPTH; elements deeper than MAX_HTML_DEPTH collapse into depth 64.
private fun parseHtmlTolerantly(html: String): HtmlElement {
    val root = HtmlElement("document", emptyMap())
    val stack = ArrayList<HtmlElement>(MAX_HTML_DEPTH + 1)
    stack += root
    var extraDepth = 0
    var pos = 0
    val len = html.length

    fun appendText(rawText: String) {
        if (rawText.isEmpty()) return
        val children = stack.last().children
        val prev = children.lastOrNull()
        if (prev is HtmlText) {
            children[children.lastIndex] = HtmlText(prev.text + rawText)
        } else {
            children += HtmlText(rawText)
        }
    }

    fun autoCloseBefore(tag: String) {
        if (extraDepth > 0 || stack.size <= 1) return
        val top = stack.last().tag
        when {
            tag in HTML_BLOCK_AUTOCLOSE_ON_P && top == "p" -> stack.removeAt(stack.lastIndex)
            tag == "li" && top == "li" -> stack.removeAt(stack.lastIndex)
            (tag == "td" || tag == "th") && (top == "td" || top == "th") -> stack.removeAt(stack.lastIndex)
            tag == "tr" && (top == "td" || top == "th" || top == "tr") -> {
                while (stack.size > 1 && stack.last().tag in setOf("td", "th", "tr")) {
                    stack.removeAt(stack.lastIndex)
                }
            }

            tag in HTML_HEADING_TAGS && top in HTML_HEADING_TAGS -> stack.removeAt(stack.lastIndex)
        }
    }

    while (pos < len) {
        val lt = html.indexOf('<', pos)
        if (lt < 0) {
            appendText(decodeHtmlEntities(html.substring(pos)))
            break
        }
        if (lt > pos) {
            appendText(decodeHtmlEntities(html.substring(pos, lt)))
            pos = lt
        }
        if (pos + 1 >= len) break

        when {
            html.startsWith("<!--", pos) -> {
                val end = html.indexOf("-->", pos + 4)
                pos = if (end < 0) len else end + 3
            }

            html.startsWith("<!", pos) || html.startsWith("<?", pos) -> {
                val gt = html.indexOf('>', pos + 2)
                pos = if (gt < 0) len else gt + 1
            }

            html[pos + 1] == '/' -> {
                var i = pos + 2
                while (i < len && html[i].isAsciiTagChar()) i++
                val closeTag = html.substring(pos + 2, i).lowercase()
                val gt = html.indexOf('>', i)
                pos = if (gt < 0) len else gt + 1

                if (closeTag == "body" || closeTag == "html") {
                    extraDepth = 0
                    val idx = stack.indexOfLast { it.tag == closeTag }
                    if (idx >= 1) {
                        while (stack.lastIndex >= idx) stack.removeAt(stack.lastIndex)
                    }
                    continue
                }
                if (extraDepth > 0) {
                    extraDepth--
                    continue
                }
                val matchIdx = stack.indexOfLast { it.tag == closeTag }
                if (matchIdx >= 1) {
                    while (stack.lastIndex >= matchIdx) stack.removeAt(stack.lastIndex)
                }
            }

            html[pos + 1].isLetter() -> {
                val tagStart = pos + 1
                var i = tagStart
                while (i < len && html[i].isAsciiTagChar()) i++
                val tag = html.substring(tagStart, i).lowercase()
                val attrs = LinkedHashMap<String, String>()
                var selfClosing = false

                while (i < len) {
                    while (i < len && html[i].isWhitespace()) i++
                    if (i >= len) break
                    if (html[i] == '>') {
                        i++
                        break
                    }
                    if (html[i] == '/' && i + 1 < len && html[i + 1] == '>') {
                        selfClosing = true
                        i += 2
                        break
                    }
                    if (html[i] == '<') {
                        // Recover cleanly from malformed unclosed '<tag <next'.
                        break
                    }
                    val attrStart = i
                    while (i < len && !html[i].isWhitespace() && html[i] != '=' && html[i] != '>' && html[i] != '/' && html[i] != '<') {
                        i++
                    }
                    // A stray « / » or « = » starts no name: skip it, or the scan never moves on
                    if (i == attrStart) {
                        i++
                        continue
                    }
                    val attrName = html.substring(attrStart, i).lowercase()
                    while (i < len && html[i].isWhitespace()) i++
                    var attrVal = ""
                    if (i < len && html[i] == '=') {
                        i++
                        while (i < len && html[i].isWhitespace()) i++
                        if (i < len && (html[i] == '"' || html[i] == '\'')) {
                            val q = html[i++]
                            val vStart = i
                            while (i < len && html[i] != q) i++
                            attrVal = decodeHtmlEntities(html.substring(vStart, i))
                            if (i < len && html[i] == q) i++
                        } else {
                            val vStart = i
                            while (i < len && !html[i].isWhitespace() && html[i] != '>' && html[i] != '<') i++
                            attrVal = decodeHtmlEntities(html.substring(vStart, i))
                        }
                    }
                    if (attrName.isNotEmpty() && attrName !in attrs) {
                        attrs[attrName] = attrVal
                    }
                }
                pos = i

                if (tag in HTML_RAW_TEXT_TAGS) {
                    val closeToken = "</$tag"
                    var search = pos
                    var closeStart = -1
                    var afterClose = len
                    while (search < len) {
                        val found = html.indexOf(closeToken, search, ignoreCase = true)
                        if (found < 0) break
                        val endTagChar = found + closeToken.length
                        if (endTagChar < len && (html[endTagChar] == '>' || html[endTagChar].isWhitespace())) {
                            val gt = html.indexOf('>', endTagChar)
                            closeStart = found
                            afterClose = if (gt < 0) len else gt + 1
                            break
                        }
                        search = found + closeToken.length
                    }
                    val rawContent = if (closeStart >= 0) html.substring(pos, closeStart) else html.substring(pos)
                    pos = afterClose
                    if (extraDepth == 0) {
                        val el = HtmlElement(tag, attrs)
                        if (rawContent.isNotEmpty()) el.children += HtmlText(rawContent)
                        stack.last().children += el
                    }
                    continue
                }

                if (tag == "svg") {
                    val el = HtmlElement("svg", attrs)
                    stack.last().children += el
                    if (!selfClosing) {
                        var depth = 1
                        while (pos < len && depth > 0) {
                            val nextLt = html.indexOf('<', pos)
                            if (nextLt < 0) {
                                pos = len
                                break
                            }
                            if (html.startsWith("<!--", nextLt)) {
                                val cEnd = html.indexOf("-->", nextLt + 4)
                                pos = if (cEnd < 0) len else cEnd + 3
                                continue
                            }
                            if (html.startsWith("</svg", nextLt, ignoreCase = true) &&
                                (nextLt + 5 >= len || html[nextLt + 5] == '>' || html[nextLt + 5].isWhitespace())
                            ) {
                                depth--
                                val gt = html.indexOf('>', nextLt + 5)
                                pos = if (gt < 0) len else gt + 1
                            } else if (html.startsWith("<svg", nextLt, ignoreCase = true) &&
                                (nextLt + 4 < len && (html[nextLt + 4].isWhitespace() || html[nextLt + 4] == '>'))
                            ) {
                                val gt = html.indexOf('>', nextLt + 4)
                                if (gt > nextLt && html[gt - 1] != '/') depth++
                                pos = if (gt < 0) len else gt + 1
                            } else {
                                pos = nextLt + 1
                            }
                        }
                    }
                    continue
                }

                if (tag in HTML_VOID_TAGS || selfClosing) {
                    val el = HtmlElement(tag, attrs)
                    stack.last().children += el
                    continue
                }

                autoCloseBefore(tag)
                if (stack.size - 1 < MAX_HTML_DEPTH) {
                    val el = HtmlElement(tag, attrs)
                    stack.last().children += el
                    stack += el
                } else {
                    extraDepth++
                }
            }

            else -> {
                appendText("<")
                pos++
            }
        }
    }

    return root
}

private fun Char.isAsciiTagChar(): Boolean =
    this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9' || this == '-' || this == '_' || this == ':'

// ---- CSS MINI-PARSER ----

private data class CssDecls(
    var bold: Boolean? = null,
    var italic: Boolean? = null,
    var underline: Boolean? = null,
    var strike: Boolean? = null,
    var mono: Boolean? = null,
    var hasColour: Boolean = false,
    var colour: NoteeColor? = null,
    var hasUnmappedColour: Boolean = false,
    var hasBgColour: Boolean = false,
    var bgIsHighlight: Boolean = false,
    var alignment: TableAlignment? = null,
)

private data class CssSelectorPart(val tag: String?, val className: String?)

private data class CssRule(
    val chain: List<CssSelectorPart>, // Ancestor-to-subject chain for descendant matching.
    val specificity: Int,
    val order: Int,
    val decls: CssDecls,
)

private fun collectStyleSheets(root: HtmlElement): List<CssRule> {
    val rawStyles = StringBuilder()
    val stack = ArrayDeque<HtmlElement>()
    stack.addLast(root)
    while (stack.isNotEmpty()) {
        val el = stack.removeLast()
        if (el.tag == "style") {
            el.children.filterIsInstance<HtmlText>().forEach { rawStyles.append(it.text).append('\n') }
        } else {
            for (i in el.children.indices.reversed()) {
                val c = el.children[i]
                if (c is HtmlElement) stack.addLast(c)
            }
        }
    }
    return if (rawStyles.isEmpty()) emptyList() else parseCssRules(rawStyles.toString())
}

private fun parseCssRules(cssText: String): List<CssRule> {
    val clean = stripCssComments(cssText)
    val rules = mutableListOf<CssRule>()
    var order = 0
    var i = 0
    while (i < clean.length) {
        while (i < clean.length && clean[i].isWhitespace()) i++
        if (i >= clean.length) break
        if (clean[i] == '@') {
            i = skipCssAtRule(clean, i)
            continue
        }
        val braceOpen = clean.indexOf('{', i)
        if (braceOpen < 0) break
        val braceClose = clean.indexOf('}', braceOpen + 1)
        if (braceClose < 0) break
        val selectorsStr = clean.substring(i, braceOpen).trim()
        val declsStr = clean.substring(braceOpen + 1, braceClose).trim()
        i = braceClose + 1

        val decls = parseCssDeclarations(declsStr)
        if (decls.isEmpty()) continue

        for (rawSelector in selectorsStr.split(',')) {
            val parsed = parseCssSelector(rawSelector.trim()) ?: continue
            rules += CssRule(parsed.first, parsed.second, order++, decls)
        }
    }
    return rules
}

private fun stripCssComments(css: String): String {
    if ("/*" !in css) return css
    val sb = StringBuilder(css.length)
    var i = 0
    while (i < css.length) {
        if (css.startsWith("/*", i)) {
            val end = css.indexOf("*/", i + 2)
            i = if (end < 0) css.length else end + 2
        } else {
            sb.append(css[i++])
        }
    }
    return sb.toString()
}

private fun skipCssAtRule(css: String, start: Int): Int {
    var i = start
    while (i < css.length && css[i] != '{' && css[i] != ';') i++
    if (i >= css.length) return css.length
    if (css[i] == ';') return i + 1
    var depth = 1
    i++
    while (i < css.length && depth > 0) {
        if (css[i] == '{') depth++
        else if (css[i] == '}') depth--
        i++
    }
    return i
}

private fun parseCssSelector(selector: String): Pair<List<CssSelectorPart>, Int>? {
    if (selector.isEmpty()) return null
    val tokens = selector.replace(">", " ").trim().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return null
    val chain = mutableListOf<CssSelectorPart>()
    var specificity = 0
    for (token in tokens) {
        if (token.startsWith('#') || ':' in token || '[' in token || '*' in token) return null
        val dot = token.indexOf('.')
        if (dot < 0) {
            val tag = token.lowercase()
            chain += CssSelectorPart(tag, null)
            specificity += 1
        } else {
            val tag = token.substring(0, dot).lowercase().ifEmpty { null }
            val cls = token.substring(dot + 1)
            if (cls.isEmpty() || '.' in cls) return null
            chain += CssSelectorPart(tag, cls)
            specificity += (if (tag != null) 1 else 0) + 10
        }
    }
    return chain to specificity
}

private fun CssDecls.isEmpty(): Boolean =
    bold == null && italic == null && underline == null && strike == null && mono == null &&
        !hasColour && !hasBgColour && alignment == null

private fun parseCssDeclarations(body: String): CssDecls {
    val decls = CssDecls()
    for (part in body.split(';')) {
        val colon = part.indexOf(':')
        if (colon <= 0) continue
        val prop = part.substring(0, colon).trim().lowercase()
        val value = part.substring(colon + 1).trim().removeSuffix("!important").trim()
        if (value.isEmpty()) continue

        when (prop) {
            "font-weight" -> when (value.lowercase()) {
                "bold", "bolder" -> decls.bold = true
                "normal", "lighter" -> decls.bold = false
                else -> value.toIntOrNull()?.let { w -> decls.bold = w >= 600 }
            }

            "font-style" -> when (value.lowercase()) {
                "italic", "oblique" -> decls.italic = true
                "normal" -> decls.italic = false
            }

            "text-decoration", "text-decoration-line" -> {
                val lower = value.lowercase()
                if (lower == "none") {
                    decls.underline = false
                    decls.strike = false
                } else {
                    if ("underline" in lower) decls.underline = true
                    if ("line-through" in lower) decls.strike = true
                }
            }

            "font-family" -> {
                val lower = value.lowercase()
                decls.mono = MONOSPACE_FONT_KEYWORDS.any { it in lower }
            }

            "font" -> {
                val lower = value.lowercase()
                if (CSS_FONT_BOLD_REGEX.containsMatchIn(lower)) decls.bold = true
                if (CSS_FONT_ITALIC_REGEX.containsMatchIn(lower)) decls.italic = true
                decls.mono = MONOSPACE_FONT_KEYWORDS.any { it in lower }
            }

            "color" -> {
                val rgb = parseCssRgb(value)
                if (rgb != null) {
                    decls.hasColour = true
                    when (val mapped = mapColour(rgb)) {
                        ColourChoice.Neutral -> decls.colour = null
                        is ColourChoice.Mapped -> decls.colour = mapped.colour
                        ColourChoice.Unmapped -> {
                            decls.colour = null
                            decls.hasUnmappedColour = true
                        }
                    }
                }
            }

            "background-color", "background" -> {
                val lower = value.lowercase()
                if (lower == "none" || lower == "transparent" || lower == "initial" || lower == "inherit") {
                    decls.hasBgColour = true
                    decls.bgIsHighlight = false
                } else {
                    val alphaZero = isZeroAlphaCssColor(lower)
                    val rgb = parseCssRgbFromBackground(lower)
                    if (alphaZero) {
                        decls.hasBgColour = true
                        decls.bgIsHighlight = false
                    } else if (rgb != null) {
                        decls.hasBgColour = true
                        decls.bgIsHighlight = (rgb != 0xFFFFFF)
                    }
                }
            }

            "text-align" -> when (value.lowercase()) {
                "left", "start" -> decls.alignment = TableAlignment.Left
                "center" -> decls.alignment = TableAlignment.Center
                "right", "end" -> decls.alignment = TableAlignment.Right
                "justify" -> decls.alignment = TableAlignment.None
            }
        }
    }
    return decls
}

private fun isZeroAlphaCssColor(lower: String): Boolean {
    if (lower.startsWith("#") && (lower.length == 9 || lower.length == 5)) {
        val alphaHex = if (lower.length == 9) lower.substring(7, 9) else "${lower[4]}${lower[4]}"
        return alphaHex.toIntOrNull(16) == 0
    }
    if (lower.startsWith("rgba(") && lower.endsWith(")")) {
        val parts = lower.substring(5, lower.length - 1).split(',', '/').map { it.trim() }
        val alpha = parts.lastOrNull()?.toDoubleOrNull()
        return alpha != null && alpha <= 0.0
    }
    return false
}

private fun parseCssRgbFromBackground(lower: String): Int? {
    parseCssRgb(lower)?.let { return it }
    for (token in lower.split(WHITESPACE_REGEX)) {
        parseCssRgb(token)?.let { return it }
    }
    return null
}

private fun parseCssRgb(raw: String): Int? {
    val s = raw.trim().lowercase()
    if (s.startsWith("#")) {
        val hex = s.substring(1)
        return when (hex.length) {
            3, 4 -> {
                val r = hex[0].digitToIntOrNull(16) ?: return null
                val g = hex[1].digitToIntOrNull(16) ?: return null
                val b = hex[2].digitToIntOrNull(16) ?: return null
                ((r * 17) shl 16) or ((g * 17) shl 8) or (b * 17)
            }

            6, 8 -> hex.substring(0, 6).toIntOrNull(16)
            else -> null
        }
    }
    if ((s.startsWith("rgb(") || s.startsWith("rgba(")) && s.endsWith(")")) {
        val inner = s.substring(s.indexOf('(') + 1, s.length - 1).replace('/', ',')
        val parts = inner.split(',', ' ').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size < 3) return null
        val r = parseRgbComponent(parts[0]) ?: return null
        val g = parseRgbComponent(parts[1]) ?: return null
        val b = parseRgbComponent(parts[2]) ?: return null
        return (r shl 16) or (g shl 8) or b
    }
    return CSS_NAMED_COLORS[s]
}

private fun parseRgbComponent(token: String): Int? {
    if (token.endsWith("%")) {
        val pct = token.dropLast(1).toDoubleOrNull() ?: return null
        return ((pct / 100.0) * 255.0).toInt().coerceIn(0, 255)
    }
    return token.toDoubleOrNull()?.toInt()?.coerceIn(0, 255)
}

private val CSS_NAMED_COLORS = mapOf(
    "black" to 0x000000,
    "white" to 0xFFFFFF,
    "silver" to 0xC0C0C0,
    "gray" to 0x808080,
    "grey" to 0x808080,
    "red" to 0xFF0000,
    "maroon" to 0x800000,
    "green" to 0x008000,
    "lime" to 0x00FF00,
    "olive" to 0x808000,
    "yellow" to 0xFFFF00,
    "blue" to 0x0000FF,
    "navy" to 0x000080,
    "teal" to 0x008080,
    "aqua" to 0x00FFFF,
    "cyan" to 0x00FFFF,
    "purple" to 0x800080,
    "fuchsia" to 0xFF00FF,
    "magenta" to 0xFF00FF,
    "orange" to 0xFFA500,
)

// ---- HTML TREE -> IMPORT BLOCKS CONVERTER ----

private val INLINE_BG_HIGHLIGHT_TAGS = setOf(
    "span", "mark", "font", "b", "strong", "i", "em", "u", "s", "strike", "del", "code", "tt", "a",
)

private class HtmlConverter(
    private val rules: List<CssRule>,
    private val pictures: PictureCollector,
    private val losses: LossCounter,
) {
    private val rulesByTag: Map<String, List<CssRule>> =
        rules.filter { it.chain.last().tag != null }.groupBy { it.chain.last().tag!! }
    private val universalRules: List<CssRule> =
        rules.filter { it.chain.last().tag == null }

    var documentTitle: String? = null
        private set

    private val blocks = mutableListOf<ImportBlock>()
    private val pendingPara = mutableListOf<InlinePiece>()

    private data class ResolvedStyle(
        val textStyle: TextStyle,
        val mono: Boolean,
        val alignment: TableAlignment?,
        val unmappedColourHere: Boolean,
    )

    private fun resolveStyle(
        el: HtmlElement,
        ancestors: List<HtmlElement>,
        inherited: TextStyle,
        inheritedMono: Boolean,
    ): ResolvedStyle {
        checkActiveAttributes(el)

        val matched = mutableListOf<CssRule>()
        rulesByTag[el.tag]?.forEach { rule ->
            if (matchesRule(el, ancestors, rule.chain)) matched += rule
        }
        universalRules.forEach { rule ->
            if (matchesRule(el, ancestors, rule.chain)) matched += rule
        }
        if (matched.size > 1) {
            matched.sortWith(compareBy<CssRule> { it.specificity }.thenBy { it.order })
        }

        val inlineDecls = el.attr("style")?.let(::parseCssDeclarations)
        val combined = CssDecls()
        for (r in matched) mergeDecls(combined, r.decls)
        if (inlineDecls != null) mergeDecls(combined, inlineDecls)

        var bold = inherited.bold
        var italic = inherited.italic
        var underline = inherited.underline
        var strike = inherited.strike
        var highlight = inherited.highlight
        var colour = inherited.colour
        var code = inherited.code
        var link = inherited.link
        var mono = inheritedMono

        when (el.tag) {
            "b", "strong" -> bold = true
            "i", "em", "cite", "var" -> italic = true
            "u", "ins" -> underline = true
            "s", "strike", "del" -> strike = true
            "mark" -> highlight = true
            "code", "tt", "kbd", "samp" -> code = true
            "font" -> el.attr("color")?.let(::parseCssRgb)?.let { rgb ->
                when (val c = mapColour(rgb)) {
                    ColourChoice.Neutral -> colour = null
                    is ColourChoice.Mapped -> colour = c.colour
                    ColourChoice.Unmapped -> {
                        colour = null
                        losses.add(ImportLoss.Colours)
                    }
                }
            }

            "a" -> el.attr("href")?.let { href ->
                val resolvedLink = classifyHref(href)
                if (resolvedLink != null) link = resolvedLink
            }
        }

        combined.bold?.let { bold = it }
        combined.italic?.let { italic = it }
        combined.underline?.let { underline = it }
        combined.strike?.let { strike = it }
        if (combined.mono != null) {
            mono = combined.mono!!
            if (mono && el.tag !in HTML_PARAGRAPH_LIKE_TAGS) code = true
        }
        if (combined.hasColour) colour = combined.colour
        if (combined.hasBgColour && el.tag in INLINE_BG_HIGHLIGHT_TAGS) {
            highlight = combined.bgIsHighlight
        }

        val attrAlign = when (el.attr("align")?.lowercase()) {
            "left" -> TableAlignment.Left
            "center" -> TableAlignment.Center
            "right" -> TableAlignment.Right
            else -> null
        }

        return ResolvedStyle(
            textStyle = TextStyle(
                bold = bold,
                italic = italic,
                underline = underline,
                strike = strike,
                highlight = highlight,
                colour = colour,
                code = code,
                link = link,
            ),
            mono = mono,
            alignment = combined.alignment ?: attrAlign,
            unmappedColourHere = combined.hasUnmappedColour,
        )
    }

    private fun checkActiveAttributes(el: HtmlElement) {
        for (name in el.attributes.keys) {
            if (name.startsWith("on") && name.length > 2) {
                losses.add(ImportLoss.ActiveContent)
            }
        }
    }

    private fun classifyHref(rawHref: String): String? {
        val href = rawHref.trim()
        if (href.isEmpty() || href.startsWith("#")) return null
        val lower = href.lowercase()
        return when {
            lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("mailto:") -> href
            lower.startsWith("javascript:") || lower.startsWith("vbscript:") -> {
                losses.add(ImportLoss.ActiveContent)
                null
            }

            else -> {
                losses.add(ImportLoss.LinksNotKept)
                null
            }
        }
    }

    private fun mergeDecls(target: CssDecls, src: CssDecls) {
        src.bold?.let { target.bold = it }
        src.italic?.let { target.italic = it }
        src.underline?.let { target.underline = it }
        src.strike?.let { target.strike = it }
        src.mono?.let { target.mono = it }
        if (src.hasColour) {
            target.hasColour = true
            target.colour = src.colour
            target.hasUnmappedColour = src.hasUnmappedColour
        }
        if (src.hasBgColour) {
            target.hasBgColour = true
            target.bgIsHighlight = src.bgIsHighlight
        }
        src.alignment?.let { target.alignment = it }
    }

    private fun matchesRule(el: HtmlElement, ancestors: List<HtmlElement>, chain: List<CssSelectorPart>): Boolean {
        if (!matchesSimple(el, chain.last())) return false
        if (chain.size == 1) return true
        var chainIdx = chain.lastIndex - 1
        var ancIdx = ancestors.lastIndex
        while (chainIdx >= 0 && ancIdx >= 0) {
            if (matchesSimple(ancestors[ancIdx], chain[chainIdx])) chainIdx--
            ancIdx--
        }
        return chainIdx < 0
    }

    private fun matchesSimple(el: HtmlElement, part: CssSelectorPart): Boolean {
        if (part.tag != null && el.tag != part.tag) return false
        if (part.className != null && part.className !in el.classes()) return false
        return true
    }

    fun processDocument(root: HtmlElement) {
        processContainerChildren(root.children, emptyList(), TextStyle(), inheritedMono = false)
        flushPendingParagraph()
    }

    fun buildBlocks(): List<ImportBlock> = blocks

    private fun flushPendingParagraph() {
        val trimmed = trimBlockInlines(pendingPara)
        pendingPara.clear()
        if (trimmed.isNotEmpty()) blocks += ImportBlock.Paragraph(trimmed)
    }

    private fun addBlock(block: ImportBlock) {
        flushPendingParagraph()
        when {
            block is ImportBlock.Quote && blocks.lastOrNull() is ImportBlock.Quote -> {
                val prev = blocks.removeAt(blocks.lastIndex) as ImportBlock.Quote
                blocks += ImportBlock.Quote(prev.paragraphs + block.paragraphs)
            }

            block is ImportBlock.Code && blocks.lastOrNull() is ImportBlock.Code -> {
                val prev = blocks.removeAt(blocks.lastIndex) as ImportBlock.Code
                blocks += ImportBlock.Code(prev.text + "\n" + block.text)
            }

            else -> blocks += block
        }
    }

    private fun processContainerChildren(
        children: List<HtmlNode>,
        ancestors: List<HtmlElement>,
        style: TextStyle,
        inheritedMono: Boolean,
    ) {
        for (node in children) {
            when (node) {
                is HtmlText -> appendNormalizedText(pendingPara, node.text, style, preservePre = false)
                is HtmlElement -> processBlockOrInlineElement(node, ancestors, style, inheritedMono)
            }
        }
    }

    private fun processBlockOrInlineElement(
        el: HtmlElement,
        ancestors: List<HtmlElement>,
        inheritedStyle: TextStyle,
        inheritedMono: Boolean,
    ) {
        val resolved = resolveStyle(el, ancestors, inheritedStyle, inheritedMono)
        val nextAncestors = ancestors + el

        when (el.tag) {
            "head" -> processHead(el)
            "style", "meta", "link", "base" -> Unit
            "title" -> if (documentTitle == null) {
                documentTitle = collapseWhitespace(el.plainHtmlText()).trim().ifEmpty { null }
            }

            "script" -> losses.add(ImportLoss.ActiveContent)
            "noscript", "template" -> Unit
            "svg" -> losses.add(ImportLoss.Drawings)
            "iframe", "object", "embed", "applet", "canvas" -> losses.add(ImportLoss.ActiveContent)

            "h1", "h2", "h3", "h4", "h5", "h6" -> {
                flushPendingParagraph()
                val level = el.tag[1].digitToInt()
                val inlines = collectInlinePieces(el.children, nextAncestors, resolved.textStyle, resolved.mono)
                val trimmed = trimBlockInlines(inlines)
                if (trimmed.isNotEmpty()) blocks += ImportBlock.Heading(level, trimmed)
            }

            "p" -> {
                flushPendingParagraph()
                if (resolved.mono && isPureMonospaceParagraph(el, nextAncestors, resolved)) {
                    val codeLines = collectPreText(el).trimEnd('\n')
                    if (codeLines.isNotBlank()) addBlock(ImportBlock.Code(codeLines))
                } else {
                    val inlines = collectInlinePieces(el.children, nextAncestors, resolved.textStyle, resolved.mono)
                    val trimmed = trimBlockInlines(inlines)
                    if (trimmed.isNotEmpty()) blocks += ImportBlock.Paragraph(trimmed)
                }
            }

            "pre" -> {
                flushPendingParagraph()
                val raw = collectPreText(el).removePrefix("\n").trimEnd('\n')
                blocks += ImportBlock.Code(raw)
            }

            "blockquote" -> {
                flushPendingParagraph()
                val innerParagraphs = collectQuoteParagraphs(el, nextAncestors, resolved.textStyle, resolved.mono)
                if (innerParagraphs.isNotEmpty()) addBlock(ImportBlock.Quote(innerParagraphs))
            }

            "ul", "ol" -> {
                flushPendingParagraph()
                val items = collectListItems(el, nextAncestors, resolved.textStyle, resolved.mono)
                if (items.isNotEmpty()) blocks += ImportBlock.ItemList(items)
            }

            "table" -> {
                flushPendingParagraph()
                collectTable(el, nextAncestors, resolved.textStyle, resolved.mono)?.let { blocks += it }
            }

            "hr" -> addBlock(ImportBlock.Rule)

            "br" -> appendBreak(pendingPara)

            "img" -> handleImage(el)?.let { pendingPara += it }

            "html", "body", "div", "section", "article", "main", "header", "footer", "nav", "aside", "figure", "figcaption", "center" -> {
                processContainerChildren(el.children, nextAncestors, resolved.textStyle, resolved.mono)
            }

            else -> {
                if (resolved.unmappedColourHere && el.hasTextChild()) losses.add(ImportLoss.Colours)
                collectInto(pendingPara, el.children, nextAncestors, resolved.textStyle, resolved.mono)
            }
        }
    }

    private fun processHead(head: HtmlElement) {
        val stack = ArrayDeque<HtmlElement>()
        stack.addLast(head)
        while (stack.isNotEmpty()) {
            val el = stack.removeLast()
            if (el.tag == "title" && documentTitle == null) {
                documentTitle = collapseWhitespace(el.plainHtmlText()).trim().ifEmpty { null }
            } else if (el.tag == "script") {
                losses.add(ImportLoss.ActiveContent)
            } else {
                for (i in el.children.indices.reversed()) {
                    val c = el.children[i]
                    if (c is HtmlElement) stack.addLast(c)
                }
            }
        }
    }

    private fun isPureMonospaceParagraph(
        p: HtmlElement,
        ancestors: List<HtmlElement>,
        pStyle: ResolvedStyle,
    ): Boolean {
        for (child in p.children) {
            if (child is HtmlElement) {
                val cStyle = resolveStyle(child, ancestors, pStyle.textStyle, pStyle.mono)
                if (!cStyle.mono) return false
            }
        }
        return true
    }

    private fun collectInlinePieces(
        nodes: List<HtmlNode>,
        ancestors: List<HtmlElement>,
        style: TextStyle,
        mono: Boolean,
    ): List<InlinePiece> {
        val out = mutableListOf<InlinePiece>()
        collectInto(out, nodes, ancestors, style, mono)
        return out
    }

    private fun collectInto(
        out: MutableList<InlinePiece>,
        nodes: List<HtmlNode>,
        ancestors: List<HtmlElement>,
        style: TextStyle,
        mono: Boolean,
    ) {
        for (node in nodes) {
            when (node) {
                is HtmlText -> appendNormalizedText(out, node.text, style, preservePre = false)
                is HtmlElement -> {
                    if (node.tag == "br") {
                        appendBreak(out)
                        continue
                    }
                    if (node.tag == "img") {
                        handleImage(node)?.let { out += it }
                        continue
                    }
                    if (node.tag == "script") {
                        losses.add(ImportLoss.ActiveContent)
                        continue
                    }
                    if (node.tag == "svg") {
                        losses.add(ImportLoss.Drawings)
                        continue
                    }
                    if (node.tag == "style" || node.tag == "noscript" || node.tag == "template") continue
                    if (node.tag == "table") {
                        losses.add(ImportLoss.NestedTables)
                        appendNormalizedText(out, node.plainHtmlText(), style, preservePre = false)
                        continue
                    }
                    val resolved = resolveStyle(node, ancestors, style, mono)
                    if (resolved.unmappedColourHere && node.hasTextChild()) {
                        losses.add(ImportLoss.Colours)
                    }
                    val nextAncestors = ancestors + node
                    if (node.tag in HTML_INLINE_BREAK_BLOCKS && out.isNotEmpty() && out.last() != InlinePiece.Break) {
                        appendBreak(out)
                    }
                    collectInto(out, node.children, nextAncestors, resolved.textStyle, resolved.mono)
                }
            }
        }
    }

    private fun handleImage(img: HtmlElement): InlinePiece.Picture? {
        val alt = img.attr("alt").orEmpty().trim()
        val src = img.attr("src")?.trim().orEmpty()
        if (src.isEmpty()) {
            losses.add(ImportLoss.PicturesNotKept)
            return null
        }
        val lower = src.lowercase()
        return when {
            lower.startsWith("data:") -> {
                val decoded = decodeDataUriBytes(src)
                if (decoded == null) {
                    losses.add(ImportLoss.PicturesNotKept)
                    null
                } else {
                    val idx = pictures.add(decoded, alt.ifEmpty { null }, losses)
                    idx?.let { InlinePiece.Picture(it, alt) }
                }
            }

            lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("//") -> {
                losses.add(ImportLoss.RemotePictures)
                null
            }

            else -> {
                losses.add(ImportLoss.PicturesNotKept)
                null
            }
        }
    }

    private fun collectQuoteParagraphs(
        quoteEl: HtmlElement,
        ancestors: List<HtmlElement>,
        style: TextStyle,
        mono: Boolean,
    ): List<List<InlinePiece>> {
        val paragraphs = mutableListOf<List<InlinePiece>>()
        val loose = mutableListOf<InlinePiece>()

        fun flushLoose() {
            val trimmed = trimBlockInlines(loose)
            loose.clear()
            if (trimmed.isNotEmpty()) paragraphs += trimmed
        }

        for (child in quoteEl.children) {
            when (child) {
                is HtmlText -> appendNormalizedText(loose, child.text, style, preservePre = false)
                is HtmlElement -> when (child.tag) {
                    "p", "div", "blockquote" -> {
                        flushLoose()
                        val resolved = resolveStyle(child, ancestors, style, mono)
                        val pInlines = trimBlockInlines(
                            collectInlinePieces(child.children, ancestors + child, resolved.textStyle, resolved.mono)
                        )
                        if (pInlines.isNotEmpty()) paragraphs += pInlines
                    }

                    else -> collectInto(loose, listOf(child), ancestors, style, mono)
                }
            }
        }
        flushLoose()
        return paragraphs
    }

    private fun collectListItems(
        rootList: HtmlElement,
        ancestors: List<HtmlElement>,
        style: TextStyle,
        mono: Boolean,
    ): List<ListItem> {
        val items = mutableListOf<ListItem>()
        collectListRecursive(rootList, ancestors, level = 0, style, mono, items)
        return items
    }

    private fun collectListRecursive(
        listEl: HtmlElement,
        ancestors: List<HtmlElement>,
        level: Int,
        inheritedStyle: TextStyle,
        inheritedMono: Boolean,
        out: MutableList<ListItem>,
    ) {
        val resolvedList = resolveStyle(listEl, ancestors, inheritedStyle, inheritedMono)
        val listAncestors = ancestors + listEl
        val isOrdered = listEl.tag == "ol"
        var olCounter = listEl.attr("start")?.toIntOrNull() ?: 1
        var isFirstInRun = true

        for (child in listEl.children) {
            if (child !is HtmlElement) continue
            when (child.tag) {
                "ul", "ol" -> {
                    // Cocoa HTML Writer nests sublists as direct children of ul/ol.
                    collectListRecursive(child, listAncestors, (level + 1).coerceAtMost(7), resolvedList.textStyle, resolvedList.mono, out)
                }

                "li" -> {
                    val liStyle = resolveStyle(child, listAncestors, resolvedList.textStyle, resolvedList.mono)
                    val liAncestors = listAncestors + child
                    val nestedSublists = mutableListOf<HtmlElement>()
                    val liContent = mutableListOf<InlinePiece>()
                    var isCheckbox = false
                    var isChecked = false
                    var checkScanned = false

                    for (liChild in child.children) {
                        when {
                            liChild is HtmlElement && (liChild.tag == "ul" || liChild.tag == "ol") -> {
                                nestedSublists += liChild
                            }

                            !checkScanned && liChild is HtmlText && liChild.text.isBlank() -> Unit

                            !checkScanned && liChild is HtmlElement && liChild.tag == "input" &&
                                liChild.attr("type")?.equals("checkbox", ignoreCase = true) == true -> {
                                isCheckbox = true
                                isChecked = "checked" in liChild.attributes
                                checkScanned = true
                            }

                            liChild is HtmlElement && liChild.tag == "p" -> {
                                checkScanned = true
                                if (liContent.isNotEmpty()) appendBreak(liContent)
                                val pStyle = resolveStyle(liChild, liAncestors, liStyle.textStyle, liStyle.mono)
                                collectInto(liContent, liChild.children, liAncestors + liChild, pStyle.textStyle, pStyle.mono)
                            }

                            else -> {
                                checkScanned = true
                                collectInto(liContent, listOf(liChild), liAncestors, liStyle.textStyle, liStyle.mono)
                            }
                        }
                    }

                    val trimmed = trimBlockInlines(liContent)
                    if (trimmed.isNotEmpty() || isCheckbox) {
                        val explicitVal = child.attr("value")?.toIntOrNull()
                        val itemNumber = when {
                            isCheckbox || !isOrdered -> null
                            explicitVal != null -> {
                                olCounter = explicitVal + 1
                                isFirstInRun = false
                                explicitVal
                            }

                            isFirstInRun -> {
                                isFirstInRun = false
                                val startNum = olCounter
                                olCounter++
                                startNum
                            }

                            else -> {
                                olCounter++
                                null
                            }
                        }
                        val kind = when {
                            isCheckbox -> ItemKind.Check
                            isOrdered -> ItemKind.Numbered
                            else -> ItemKind.Bullet
                        }
                        out += ListItem(
                            level = level,
                            kind = kind,
                            number = itemNumber,
                            checked = isChecked,
                            content = trimmed,
                        )
                    }

                    for (sub in nestedSublists) {
                        collectListRecursive(sub, liAncestors, (level + 1).coerceAtMost(7), liStyle.textStyle, liStyle.mono, out)
                    }
                }
            }
        }
    }

    private fun collectTable(
        tableEl: HtmlElement,
        ancestors: List<HtmlElement>,
        style: TextStyle,
        mono: Boolean,
    ): ImportBlock.Table? {
        val trEntries = mutableListOf<Pair<HtmlElement, List<HtmlElement>>>()
        fun gatherRows(el: HtmlElement, elAnc: List<HtmlElement>) {
            val nextAnc = elAnc + el
            for (c in el.children) {
                if (c !is HtmlElement) continue
                when (c.tag) {
                    "tr" -> trEntries += c to nextAnc
                    "thead", "tbody", "tfoot" -> gatherRows(c, nextAnc)
                }
            }
        }
        gatherRows(tableEl, ancestors)
        if (trEntries.isEmpty()) return null

        val gridRows = mutableListOf<MutableList<List<InlinePiece>>>()
        val cellAlignRows = mutableListOf<MutableList<TableAlignment>>()
        val activeRowSpans = HashMap<Int, Int>()

        for ((tr, trAncestors) in trEntries) {
            val trStyle = resolveStyle(tr, trAncestors, style, mono)
            val cellAncestors = trAncestors + tr
            val rowCells = mutableListOf<List<InlinePiece>>()
            val rowAligns = mutableListOf<TableAlignment>()
            var col = 0

            fun advanceRowSpans() {
                while ((activeRowSpans[col] ?: 0) > 0) {
                    activeRowSpans[col] = activeRowSpans[col]!! - 1
                    rowCells.add(emptyList())
                    rowAligns += TableAlignment.None
                    col++
                }
            }

            for (cellNode in tr.children) {
                if (cellNode !is HtmlElement || (cellNode.tag != "td" && cellNode.tag != "th")) continue
                advanceRowSpans()

                val colspan = (cellNode.attr("colspan")?.toIntOrNull() ?: 1).coerceIn(1, 128)
                val rowspan = (cellNode.attr("rowspan")?.toIntOrNull() ?: 1).coerceIn(1, 128)
                if (colspan > 1 || rowspan > 1) losses.add(ImportLoss.MergedCells)

                val cResolved = resolveStyle(cellNode, cellAncestors, trStyle.textStyle, trStyle.mono)
                val nextCellAnc = cellAncestors + cellNode
                val cellInlines = trimBlockInlines(
                    collectIntoTableCell(cellNode.children, nextCellAnc, cResolved.textStyle, cResolved.mono)
                )
                val align = cResolved.alignment ?: firstChildAlignment(cellNode, nextCellAnc, cResolved.textStyle, cResolved.mono)

                rowCells.add(cellInlines)
                rowAligns += align
                for (spanOffset in 0 until colspan) {
                    if (rowspan > 1) activeRowSpans[col + spanOffset] = rowspan - 1
                    if (spanOffset > 0) {
                        rowCells.add(emptyList())
                        rowAligns += TableAlignment.None
                    }
                }
                col += colspan
            }
            advanceRowSpans()
            if (rowCells.isNotEmpty()) {
                gridRows += rowCells
                cellAlignRows += rowAligns
            }
        }

        if (gridRows.isEmpty()) return null
        val colCount = gridRows.maxOf { it.size }
        val normalizedRows = gridRows.map { row ->
            if (row.size == colCount) row else row + List(colCount - row.size) { emptyList() }
        }
        val alignments = (0 until colCount).map { colIdx ->
            computeColumnAlignment(cellAlignRows, colIdx)
        }
        return ImportBlock.Table(normalizedRows, alignments)
    }

    private fun collectIntoTableCell(
        nodes: List<HtmlNode>,
        ancestors: List<HtmlElement>,
        style: TextStyle,
        mono: Boolean,
    ): List<InlinePiece> {
        val out = mutableListOf<InlinePiece>()
        for (node in nodes) {
            when (node) {
                is HtmlText -> appendNormalizedText(out, node.text, style, preservePre = false)
                is HtmlElement -> when (node.tag) {
                    "p", "div" -> {
                        if (out.isNotEmpty() && out.last() != InlinePiece.Break) appendBreak(out)
                        val r = resolveStyle(node, ancestors, style, mono)
                        collectInto(out, node.children, ancestors + node, r.textStyle, r.mono)
                    }

                    "table" -> {
                        losses.add(ImportLoss.NestedTables)
                        appendNormalizedText(out, node.plainHtmlText(), style, preservePre = false)
                    }

                    else -> collectInto(out, listOf(node), ancestors, style, mono)
                }
            }
        }
        return out
    }

    private fun firstChildAlignment(
        cell: HtmlElement,
        ancestors: List<HtmlElement>,
        style: TextStyle,
        mono: Boolean,
    ): TableAlignment {
        for (child in cell.children) {
            if (child is HtmlElement && (child.tag == "p" || child.tag == "div")) {
                val align = resolveStyle(child, ancestors, style, mono).alignment
                if (align != null) return align
            }
        }
        return TableAlignment.None
    }

    private fun computeColumnAlignment(rows: List<List<TableAlignment>>, col: Int): TableAlignment {
        if (rows.size > 1) {
            val counts = HashMap<TableAlignment, Int>()
            for (r in 1 until rows.size) {
                val a = rows[r].getOrElse(col) { TableAlignment.None }
                if (a != TableAlignment.None) counts[a] = (counts[a] ?: 0) + 1
            }
            if (counts.isNotEmpty()) {
                return counts.maxBy { it.value }.key
            }
            return TableAlignment.None
        }
        return rows[0].getOrElse(col) { TableAlignment.None }
    }

    private fun collectPreText(el: HtmlElement): String {
        val sb = StringBuilder()
        val stack = ArrayDeque<HtmlNode>()
        for (i in el.children.indices.reversed()) stack.addLast(el.children[i])
        while (stack.isNotEmpty()) {
            when (val n = stack.removeLast()) {
                is HtmlText -> sb.append(n.text)
                is HtmlElement -> when (n.tag) {
                    "br" -> sb.append('\n')
                    "p", "div" -> {
                        if (sb.isNotEmpty() && !sb.endsWith('\n')) sb.append('\n')
                        for (i in n.children.indices.reversed()) stack.addLast(n.children[i])
                        if (!sb.endsWith('\n')) sb.append('\n')
                    }

                    else -> for (i in n.children.indices.reversed()) stack.addLast(n.children[i])
                }
            }
        }
        return sb.toString()
    }
}

private val HTML_PARAGRAPH_LIKE_TAGS = setOf(
    "p", "div", "blockquote", "pre", "li", "td", "th", "h1", "h2", "h3", "h4", "h5", "h6", "body",
)

private val HTML_INLINE_BREAK_BLOCKS = setOf("p", "div", "blockquote", "li")

private fun HtmlElement.hasTextChild(): Boolean =
    children.any { (it is HtmlText && it.text.isNotEmpty()) || (it is HtmlElement && it.tag != "br") }

private fun HtmlElement.plainHtmlText(): String {
    val sb = StringBuilder()
    val stack = ArrayDeque<HtmlNode>()
    for (i in children.indices.reversed()) stack.addLast(children[i])
    while (stack.isNotEmpty()) {
        when (val node = stack.removeLast()) {
            is HtmlText -> sb.append(node.text)
            is HtmlElement -> {
                if (node.tag == "br") sb.append(' ')
                else if (node.tag !in HTML_RAW_TEXT_TAGS && node.tag != "svg") {
                    for (i in node.children.indices.reversed()) stack.addLast(node.children[i])
                }
            }
        }
    }
    return sb.toString()
}

private fun appendNormalizedText(
    out: MutableList<InlinePiece>,
    raw: String,
    style: TextStyle,
    preservePre: Boolean,
) {
    if (raw.isEmpty()) return
    val text = if (preservePre) raw else collapseHtmlAsciiWhitespace(raw)
    if (text.isEmpty()) return

    val prev = out.lastOrNull()
    val startsWithAsciiSpace = text[0] == ' '
    val cleaned = when {
        startsWithAsciiSpace && (prev == null || prev == InlinePiece.Break) -> text.substring(1)
        startsWithAsciiSpace && prev is InlinePiece.Text && prev.text.endsWith(' ') -> text.substring(1)
        else -> text
    }
    if (cleaned.isEmpty()) return

    if (prev is InlinePiece.Text && prev.style == style) {
        out[out.lastIndex] = prev.copy(text = prev.text + cleaned)
    } else {
        out += InlinePiece.Text(cleaned, style)
    }
}

private fun appendBreak(out: MutableList<InlinePiece>) {
    // Drop trailing ASCII space immediately preceding <br>.
    val last = out.lastOrNull()
    if (last is InlinePiece.Text) {
        val trimmed = last.text.trimEnd(' ')
        if (trimmed.isEmpty()) out.removeAt(out.lastIndex)
        else if (trimmed.length != last.text.length) out[out.lastIndex] = last.copy(text = trimmed)
    }
    if (out.isNotEmpty() && out.last() != InlinePiece.Break) {
        out += InlinePiece.Break
    }
}

private fun trimBlockInlines(pieces: List<InlinePiece>): List<InlinePiece> {
    if (pieces.isEmpty()) return emptyList()
    val copy = pieces.toMutableList()
    while (copy.isNotEmpty()) {
        when (val first = copy[0]) {
            InlinePiece.Break -> copy.removeAt(0)
            is InlinePiece.Picture -> break
            is InlinePiece.Text -> {
                val trimmed = first.text.trimStart(' ', '\t', '\n', '\r')
                if (trimmed.isEmpty()) copy.removeAt(0)
                else {
                    if (trimmed.length != first.text.length) copy[0] = first.copy(text = trimmed)
                    break
                }
            }
        }
    }
    while (copy.isNotEmpty()) {
        when (val last = copy.last()) {
            InlinePiece.Break -> copy.removeAt(copy.lastIndex)
            is InlinePiece.Picture -> break
            is InlinePiece.Text -> {
                val trimmed = last.text.trimEnd(' ', '\t', '\n', '\r')
                if (trimmed.isEmpty()) copy.removeAt(copy.lastIndex)
                else {
                    if (trimmed.length != last.text.length) copy[copy.lastIndex] = last.copy(text = trimmed)
                    break
                }
            }
        }
    }
    return copy
}

private fun collapseHtmlAsciiWhitespace(s: String): String {
    val sb = StringBuilder(s.length)
    var prevSpace = false
    for (ch in s) {
        if (ch == ' ' || ch == '\t' || ch == '\n' || ch == '\r') {
            if (!prevSpace) {
                sb.append(' ')
                prevSpace = true
            }
        } else {
            sb.append(ch)
            prevSpace = false
        }
    }
    return sb.toString()
}

private fun collapseWhitespace(s: String): String =
    collapseHtmlAsciiWhitespace(s).trim()

// Decodes base64 from data:image/...;base64,<payload> URIs without JVM Base64.
private fun decodeDataUriBytes(dataUri: String): ByteArray? {
    val comma = dataUri.indexOf(',')
    if (comma <= 5) return null
    val meta = dataUri.substring(5, comma).lowercase()
    if (!meta.endsWith(";base64") && ";base64;" !in meta && meta != "base64") return null
    val b64 = dataUri.substring(comma + 1)
    return decodeBase64OrNull(b64)
}

private fun decodeBase64OrNull(input: String): ByteArray? {
    var count = 0
    for (ch in input) {
        if (!ch.isWhitespace()) count++
    }
    if (count == 0 || count % 4 != 0) return null
    val out = ByteArray((count / 4) * 3)
    var outPos = 0
    var group = 0
    var groupCount = 0
    var padding = 0

    for (ch in input) {
        if (ch.isWhitespace()) continue
        val v = when (ch) {
            in 'A'..'Z' -> ch - 'A'
            in 'a'..'z' -> ch - 'a' + 26
            in '0'..'9' -> ch - '0' + 52
            '+', '-' -> 62
            '/', '_' -> 63
            '=' -> {
                padding++
                0
            }

            else -> return null
        }
        if (padding > 0 && ch != '=') return null
        group = (group shl 6) or v
        groupCount++
        if (groupCount == 4) {
            out[outPos++] = ((group ushr 16) and 0xFF).toByte()
            if (padding < 2) out[outPos++] = ((group ushr 8) and 0xFF).toByte()
            if (padding < 1) out[outPos++] = (group and 0xFF).toByte()
            group = 0
            groupCount = 0
            padding = 0
        }
    }
    return out.copyOf(outPos)
}

internal fun decodeHtmlEntities(input: String): String {
    if ('&' !in input) return input
    val sb = StringBuilder(input.length)
    var i = 0
    while (i < input.length) {
        if (input[i] == '&') {
            val semi = input.indexOf(';', i + 1)
            if (semi > i + 1 && semi - i <= 16) {
                val ref = input.substring(i + 1, semi)
                val decoded = resolvePredefinedOrNumericEntity(ref, htmlMode = true) ?: HTML_NAMED_ENTITIES[ref]
                if (decoded != null) {
                    sb.append(decoded)
                    i = semi + 1
                    continue
                }
            }
        }
        sb.append(input[i])
        i++
    }
    return sb.toString()
}

private val HTML_NAMED_ENTITIES = mapOf(
    "nbsp" to "\u00A0",
    "iexcl" to "¡",
    "cent" to "¢",
    "pound" to "£",
    "curren" to "¤",
    "yen" to "¥",
    "brvbar" to "¦",
    "sect" to "§",
    "uml" to "¨",
    "copy" to "©",
    "ordf" to "ª",
    "laquo" to "«",
    "not" to "¬",
    "shy" to "\u00AD",
    "reg" to "®",
    "macr" to "¯",
    "deg" to "°",
    "plusmn" to "±",
    "sup2" to "²",
    "sup3" to "³",
    "acute" to "´",
    "micro" to "µ",
    "para" to "¶",
    "middot" to "·",
    "cedil" to "¸",
    "sup1" to "¹",
    "ordm" to "º",
    "raquo" to "»",
    "frac14" to "¼",
    "frac12" to "½",
    "frac34" to "¾",
    "iquest" to "¿",
    "Agrave" to "À", "Aacute" to "Á", "Acirc" to "Â", "Atilde" to "Ã", "Auml" to "Ä", "Aring" to "Å",
    "AElig" to "Æ", "Ccedil" to "Ç", "Egrave" to "È", "Eacute" to "É", "Ecirc" to "Ê", "Euml" to "Ë",
    "Igrave" to "Ì", "Iacute" to "Í", "Icirc" to "Î", "Iuml" to "Ï", "ETH" to "Ð", "Ntilde" to "Ñ",
    "Ograve" to "Ò", "Oacute" to "Ó", "Ocirc" to "Ô", "Otilde" to "Õ", "Ouml" to "Ö", "times" to "×",
    "Oslash" to "Ø", "Ugrave" to "Ù", "Uacute" to "Ú", "Ucirc" to "Û", "Uuml" to "Ü", "Yacute" to "Ý",
    "THORN" to "Þ", "szlig" to "ß",
    "agrave" to "à", "aacute" to "á", "acirc" to "â", "atilde" to "ã", "auml" to "ä", "aring" to "å",
    "aelig" to "æ", "ccedil" to "ç", "egrave" to "è", "eacute" to "é", "ecirc" to "ê", "euml" to "ë",
    "igrave" to "ì", "iacute" to "í", "icirc" to "î", "iuml" to "ï", "eth" to "ð", "ntilde" to "ñ",
    "ograve" to "ò", "oacute" to "ó", "ocirc" to "ô", "otilde" to "õ", "ouml" to "ö", "divide" to "÷",
    "oslash" to "ø", "ugrave" to "ù", "uacute" to "ú", "ucirc" to "û", "uuml" to "ü", "yacute" to "ý",
    "thorn" to "þ", "yuml" to "ÿ",
    "OElig" to "Œ", "oelig" to "œ", "Scaron" to "Š", "scaron" to "š", "Yuml" to "Ÿ",
    "circ" to "ˆ", "tilde" to "˜",
    "ensp" to "\u2002", "emsp" to "\u2003", "thinsp" to "\u2009",
    "ndash" to "–", "mdash" to "—",
    "lsquo" to "‘", "rsquo" to "’", "sbquo" to "‚",
    "ldquo" to "“", "rdquo" to "”", "bdquo" to "„",
    "dagger" to "†", "Dagger" to "‡", "bull" to "•", "hellip" to "…",
    "permil" to "‰", "lsaquo" to "‹", "rsaquo" to "›",
    "euro" to "€", "trade" to "™",
    "larr" to "←", "uarr" to "↑", "rarr" to "→", "darr" to "↓",
    "minus" to "−", "asymp" to "≈", "ne" to "≠", "le" to "≤", "ge" to "≥",
)
