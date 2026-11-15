package com.melanoxy.noteelus.data.importing

internal const val MAX_XML_DEPTH = 512

internal class XmlParseException(message: String) : Exception(message)

internal sealed interface XmlNode

internal data class XmlText(val text: String) : XmlNode

internal class XmlElement(
    val name: String,
    val attributes: Map<String, String>,
    val children: List<XmlNode>,
) : XmlNode {
    val localName: String
        get() = name.substringAfter(':')

    fun attr(name: String): String? = attributes[name]

    fun elements(): List<XmlElement> = children.filterIsInstance<XmlElement>()

    fun firstElement(localName: String): XmlElement? {
        for (child in children) {
            if (child is XmlElement && child.localName == localName) return child
        }
        return null
    }

    // Returns direct child elements matching localName, or all descendants when recursive is true (iteratively).
    fun elementsNamed(localName: String, recursive: Boolean = false): List<XmlElement> {
        if (!recursive) return children.filterIsInstance<XmlElement>().filter { it.localName == localName }
        val result = mutableListOf<XmlElement>()
        val stack = ArrayDeque<XmlElement>()
        for (i in children.indices.reversed()) {
            val child = children[i]
            if (child is XmlElement) stack.addLast(child)
        }
        while (stack.isNotEmpty()) {
            val el = stack.removeLast()
            if (el.localName == localName) result += el
            for (i in el.children.indices.reversed()) {
                val child = el.children[i]
                if (child is XmlElement) stack.addLast(child)
            }
        }
        return result
    }

    // Iterative depth-first concatenation of text nodes so depth 512 never consumes call stack frames.
    fun textContent(): String {
        val sb = StringBuilder()
        val stack = ArrayDeque<XmlNode>()
        for (i in children.indices.reversed()) stack.addLast(children[i])
        while (stack.isNotEmpty()) {
            when (val node = stack.removeLast()) {
                is XmlText -> sb.append(node.text)
                is XmlElement -> {
                    for (i in node.children.indices.reversed()) stack.addLast(node.children[i])
                }
            }
        }
        return sb.toString()
    }
}

internal data class XmlDocument(val root: XmlElement)

internal fun decodeXmlBytes(bytes: ByteArray): String {
    if (bytes.isEmpty()) throw XmlParseException("Empty XML input")
    if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
        return decodeStrictUtf8OrNull(bytes, 3) ?: throw XmlParseException("Invalid UTF-8 XML")
    }
    if (bytes.size >= 2 &&
        ((bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) || (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()))
    ) {
        return decodeImportedText(bytes) ?: throw XmlParseException("Invalid UTF-16 XML")
    }

    val encoding = sniffXmlEncoding(bytes)?.lowercase()
    return when (encoding) {
        "iso-8859-1", "latin1", "latin-1" -> decodeLatin1OrNull(bytes)
        "windows-1252", "cp1252" -> decodeWindows1252OrNull(bytes)
        else -> decodeStrictUtf8OrNull(bytes) ?: decodeWindows1252OrNull(bytes)
    }?.let(::normalizeLineEndings) ?: throw XmlParseException("Invalid XML character encoding")
}

private fun sniffXmlEncoding(bytes: ByteArray): String? {
    val limit = minOf(bytes.size, 512)
    val ascii = buildString(limit) {
        for (i in 0 until limit) {
            val b = bytes[i].toInt() and 0xFF
            if (b in 0x20..0x7E || b == 0x09 || b == 0x0A || b == 0x0D) append(b.toChar()) else append(' ')
        }
    }
    val declStart = ascii.indexOf("<?xml")
    if (declStart < 0) return null
    val declEnd = ascii.indexOf("?>", declStart + 5)
    if (declEnd < 0) return null
    val decl = ascii.substring(declStart, declEnd)
    val match = XML_ENCODING_REGEX.find(decl) ?: return null
    return match.groupValues[1].ifEmpty { match.groupValues[2] }.trim()
}

private val XML_ENCODING_REGEX = Regex("""encoding\s*=\s*(?:"([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE)

// Parses XML iteratively without entity expansion, enforcing depth and total node caps.
internal fun parseXml(text: String, maxNodes: Int = 500_000): XmlDocument {
    val parser = IterativeXmlParser(text, maxNodes)
    return parser.parse()
}

private class IterativeXmlParser(
    private val text: String,
    private val maxNodes: Int,
) {
    private class OpenFrame(
        val name: String,
        val attributes: Map<String, String>,
        val children: MutableList<XmlNode>,
    )

    private var pos = 0
    private var nodes = 0
    private val stack = ArrayList<OpenFrame>()
    private var root: XmlElement? = null

    fun parse(): XmlDocument {
        if (text.startsWith('\uFEFF')) pos = 1
        while (pos < text.length) {
            val lt = text.indexOf('<', pos)
            if (lt < 0) {
                handleText(pos, text.length)
                pos = text.length
                break
            }
            if (lt > pos) {
                handleText(pos, lt)
                pos = lt
            }
            parseMarkup()
        }
        if (stack.isNotEmpty()) throw XmlParseException("Unclosed element <${stack.last().name}>")
        val docRoot = root ?: throw XmlParseException("No root element")
        return XmlDocument(docRoot)
    }

    private fun countNode() {
        nodes++
        if (nodes > maxNodes) throw ImportTooBigException("XML exceeds $maxNodes nodes")
    }

    private fun handleText(from: Int, to: Int) {
        if (stack.isEmpty()) {
            for (i in from until to) {
                if (!text[i].isXmlWhitespace()) throw XmlParseException("Unexpected text outside root element")
            }
            return
        }
        val decoded = decodeXmlEntities(text.substring(from, to))
        if (decoded.isEmpty()) return
        countNode()
        val children = stack.last().children
        val prev = children.lastOrNull()
        if (prev is XmlText) {
            children[children.lastIndex] = XmlText(prev.text + decoded)
        } else {
            children += XmlText(decoded)
        }
    }

    private fun parseMarkup() {
        pos++ // skip '<'
        if (pos >= text.length) throw XmlParseException("Unexpected end after '<'")
        when (text[pos]) {
            '?' -> skipProcessingInstruction()
            '!' -> parseBang()
            '/' -> parseEndTag()
            else -> parseStartTag()
        }
    }

    private fun skipProcessingInstruction() {
        val end = text.indexOf("?>", pos + 1)
        if (end < 0) throw XmlParseException("Unclosed processing instruction")
        pos = end + 2
    }

    private fun parseBang() {
        when {
            text.startsWith("!--", pos) -> {
                val end = text.indexOf("-->", pos + 3)
                if (end < 0) throw XmlParseException("Unclosed comment")
                pos = end + 3
            }

            text.startsWith("![CDATA[", pos) -> {
                if (stack.isEmpty()) throw XmlParseException("CDATA outside root element")
                val start = pos + 8
                val end = text.indexOf("]]>", start)
                if (end < 0) throw XmlParseException("Unclosed CDATA section")
                val cdata = text.substring(start, end)
                if (cdata.isNotEmpty()) {
                    countNode()
                    val children = stack.last().children
                    val prev = children.lastOrNull()
                    if (prev is XmlText) {
                        children[children.lastIndex] = XmlText(prev.text + cdata)
                    } else {
                        children += XmlText(cdata)
                    }
                }
                pos = end + 3
            }

            text.startsWith("!DOCTYPE", pos) -> skipDoctype()

            else -> throw XmlParseException("Unsupported <! construct")
        }
    }

    // Skips DOCTYPE declarations and internal entity subsets without evaluating or expanding entity values.
    private fun skipDoctype() {
        if (root != null || stack.isNotEmpty()) throw XmlParseException("DOCTYPE must precede root element")
        pos += 8
        var bracketDepth = 0
        var quote: Char? = null
        while (pos < text.length) {
            val ch = text[pos]
            if (quote != null) {
                if (ch == quote) quote = null
                pos++
                continue
            }
            if (bracketDepth > 0 && text.startsWith("<!--", pos)) {
                val commentEnd = text.indexOf("-->", pos + 4)
                if (commentEnd < 0) throw XmlParseException("Unclosed comment in DOCTYPE")
                pos = commentEnd + 3
                continue
            }
            when (ch) {
                '"', '\'' -> quote = ch
                '[' -> bracketDepth++
                ']' -> if (bracketDepth > 0) bracketDepth-- else throw XmlParseException("Unmatched ] in DOCTYPE")
                '>' -> if (bracketDepth == 0) {
                    pos++
                    return
                }
            }
            pos++
        }
        throw XmlParseException("Unclosed DOCTYPE")
    }

    private fun parseStartTag() {
        val nameStart = pos
        while (pos < text.length && isXmlNameChar(text[pos])) pos++
        if (pos == nameStart) throw XmlParseException("Missing element name")
        val name = text.substring(nameStart, pos)
        val attributes = LinkedHashMap<String, String>()

        while (pos < text.length) {
            skipWhitespace()
            if (pos >= text.length) throw XmlParseException("Unclosed start tag <$name>")
            if (text[pos] == '>') {
                pos++
                pushOpenElement(name, attributes, selfClosing = false)
                return
            }
            if (text.startsWith("/>", pos)) {
                pos += 2
                pushOpenElement(name, attributes, selfClosing = true)
                return
            }
            val attrNameStart = pos
            while (pos < text.length && isXmlNameChar(text[pos])) pos++
            if (pos == attrNameStart) throw XmlParseException("Invalid attribute in <$name>")
            val attrName = text.substring(attrNameStart, pos)
            skipWhitespace()
            if (pos >= text.length || text[pos] != '=') throw XmlParseException("Missing '=' after attribute $attrName")
            pos++
            skipWhitespace()
            if (pos >= text.length || (text[pos] != '"' && text[pos] != '\'')) {
                throw XmlParseException("Missing attribute quote for $attrName")
            }
            val quote = text[pos++]
            val valStart = pos
            val valEnd = text.indexOf(quote, valStart)
            if (valEnd < 0) throw XmlParseException("Unclosed attribute value for $attrName")
            attributes[attrName] = decodeXmlEntities(text.substring(valStart, valEnd))
            pos = valEnd + 1
        }
        throw XmlParseException("Unclosed start tag <$name>")
    }

    private fun pushOpenElement(name: String, attributes: Map<String, String>, selfClosing: Boolean) {
        if (stack.isEmpty() && root != null) throw XmlParseException("Multiple root elements")
        if (stack.size >= MAX_XML_DEPTH) throw XmlParseException("XML nesting exceeds $MAX_XML_DEPTH")
        countNode()
        if (selfClosing) {
            val el = XmlElement(name, attributes, emptyList())
            attachElement(el)
        } else {
            stack += OpenFrame(name, attributes, mutableListOf())
        }
    }

    private fun parseEndTag() {
        pos++ // skip '/'
        val nameStart = pos
        while (pos < text.length && isXmlNameChar(text[pos])) pos++
        if (pos == nameStart) throw XmlParseException("Missing closing tag name")
        val name = text.substring(nameStart, pos)
        skipWhitespace()
        if (pos >= text.length || text[pos] != '>') throw XmlParseException("Expected '>' after </$name")
        pos++
        val frame = stack.removeLastOrNull() ?: throw XmlParseException("Unexpected closing tag </$name>")
        if (frame.name != name) throw XmlParseException("Mismatched closing tag </$name> for <${frame.name}>")
        val element = XmlElement(frame.name, frame.attributes, frame.children)
        attachElement(element)
    }

    private fun attachElement(element: XmlElement) {
        if (stack.isEmpty()) {
            root = element
        } else {
            stack.last().children += element
        }
    }

    private fun skipWhitespace() {
        while (pos < text.length && text[pos].isXmlWhitespace()) pos++
    }
}

private fun Char.isXmlWhitespace(): Boolean =
    this == ' ' || this == '\t' || this == '\n' || this == '\r'

private fun isXmlNameChar(ch: Char): Boolean =
    ch != ' ' && ch != '\t' && ch != '\n' && ch != '\r' && ch != '>' && ch != '/' && ch != '=' && ch != '<' && ch != '"' && ch != '\''

internal fun decodeXmlEntities(input: String): String {
    if ('&' !in input) return input
    val out = StringBuilder(input.length)
    var i = 0
    while (i < input.length) {
        val ch = input[i]
        if (ch == '&') {
            val semi = input.indexOf(';', i + 1)
            if (semi > i + 1 && semi - i <= 16) {
                val ref = input.substring(i + 1, semi)
                val replacement = resolvePredefinedOrNumericEntity(ref, htmlMode = false)
                if (replacement != null) {
                    out.append(replacement)
                    i = semi + 1
                    continue
                }
            }
        }
        out.append(ch)
        i++
    }
    return out.toString()
}

internal fun resolvePredefinedOrNumericEntity(ref: String, htmlMode: Boolean): String? {
    when (ref) {
        "amp" -> return "&"
        "lt" -> return "<"
        "gt" -> return ">"
        "quot" -> return "\""
        "apos" -> return "'"
    }
    if (ref.startsWith("#")) {
        val cp = if (ref.length > 1 && (ref[1] == 'x' || ref[1] == 'X')) {
            ref.substring(2).toIntOrNull(16)
        } else {
            ref.substring(1).toIntOrNull(10)
        } ?: return null

        if (htmlMode && cp in 0x80..0x9F) {
            val winChar = WINDOWS_1252_HIGH[cp - 0x80]
            if (winChar != '\u0000') return winChar.toString()
        }
        return codePointToString(cp)
    }
    return null
}

private val WINDOWS_1252_HIGH = charArrayOf(
    '\u20AC', '\uFFFD', '\u201A', '\u0192', '\u201E', '\u2026', '\u2020', '\u2021',
    '\u02C6', '\u2030', '\u0160', '\u2039', '\u0152', '\uFFFD', '\u017D', '\uFFFD',
    '\uFFFD', '\u2018', '\u2019', '\u201C', '\u201D', '\u2022', '\u2013', '\u2014',
    '\u02DC', '\u2122', '\u0161', '\u203A', '\u0153', '\uFFFD', '\u017E', '\u0178',
)

internal fun codePointToString(cp: Int): String = when {
    cp <= 0 || cp > 0x10FFFF || cp in 0xD800..0xDFFF -> "\uFFFD"
    cp < 0x10000 -> cp.toChar().toString()
    else -> {
        val u = cp - 0x10000
        val high = (0xD800 + (u ushr 10)).toChar()
        val low = (0xDC00 + (u and 0x3FF)).toChar()
        "$high$low"
    }
}
