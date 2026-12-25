package com.melanoxy.noteelus.core.notee

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

// Structured clipboard payload carrying plain text, optional inline and block Notee source, and HTML.
// Keeping inlineRaw and blockRaw separate ensures pasting a copied heading into the middle of a
// sentence never injects a literal "# ", while pasting onto an empty line or raw editor preserves "# ".
data class NoteeClipboardPayload(
    val plain: String,
    val inlineRaw: String? = null,
    val blockRaw: String? = null,
    val html: String? = null,
) {
    val rawForBlock: String? get() = blockRaw ?: inlineRaw
    val rawForInline: String? get() = inlineRaw
    val hasFormatting: Boolean
        get() = (rawForBlock != null && rawForBlock != plain) || (rawForInline != null && rawForInline != plain)
}

private const val NOTEELUS_META_PREFIX = "<!--noteelus-v1:"
private const val NOTEELUS_META_SUFFIX = "-->"
private val NOTEELUS_META_REGEX = Regex("""<!--noteelus-v1:([^>]+)-->""")

@OptIn(ExperimentalEncodingApi::class)
fun embedNoteeClipboardPayload(html: String, payload: NoteeClipboardPayload): String {
    if (payload.inlineRaw == null && payload.blockRaw == null) return html
    val parts = ArrayList<String>(2)
    payload.inlineRaw?.let { parts += "i=" + Base64.UrlSafe.encode(it.encodeToByteArray()) }
    payload.blockRaw?.let { parts += "b=" + Base64.UrlSafe.encode(it.encodeToByteArray()) }
    if (parts.isEmpty()) return html
    val cleanHtml = NOTEELUS_META_REGEX.replace(html, "")
    val marker = NOTEELUS_META_PREFIX + parts.joinToString(";") + NOTEELUS_META_SUFFIX
    val endFragIdx = cleanHtml.indexOf("<!--EndFragment-->")
    if (endFragIdx >= 0) {
        return cleanHtml.substring(0, endFragIdx) + marker + cleanHtml.substring(endFragIdx)
    }
    val bodyCloseIdx = cleanHtml.lastIndexOf("</body>", ignoreCase = true)
    if (bodyCloseIdx >= 0) {
        return cleanHtml.substring(0, bodyCloseIdx) + marker + cleanHtml.substring(bodyCloseIdx)
    }
    return cleanHtml + marker
}

@OptIn(ExperimentalEncodingApi::class)
fun extractNoteeClipboardPayload(html: String?, plain: String): NoteeClipboardPayload? {
    if (html.isNullOrEmpty()) return null
    val match = NOTEELUS_META_REGEX.find(html) ?: return null
    var inlineRaw: String? = null
    var blockRaw: String? = null
    for (entry in match.groupValues[1].split(';')) {
        val sep = entry.indexOf('=')
        if (sep <= 0) continue
        val key = entry.substring(0, sep)
        val encoded = entry.substring(sep + 1)
        val decoded = runCatching { Base64.UrlSafe.decode(encoded).decodeToString() }.getOrNull() ?: continue
        when (key) {
            "i" -> inlineRaw = decoded
            "b" -> blockRaw = decoded
        }
    }
    if (inlineRaw == null && blockRaw == null) return null
    return NoteeClipboardPayload(plain = plain, inlineRaw = inlineRaw, blockRaw = blockRaw, html = html)
}

fun ensureNoteeHtmlForClipboard(plain: String, html: String?, payload: NoteeClipboardPayload): String? {
    if (html.isNullOrEmpty() && !payload.hasFormatting) return null
    val baseHtml = html?.takeIf { it.isNotEmpty() } ?: wrapNoteeHtmlFragment(escapeHtmlForClipboard(plain))
    return embedNoteeClipboardPayload(baseHtml, payload)
}

private fun escapeHtmlForClipboard(text: String): String = buildString(text.length) {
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

// Small bounded LRU memory fallback for recent Noteelus copies (supports Gboard clipboard history
// chips, tests, and platforms whose clipboard strips HTML). Cleared on vault lock.
object NoteeClipboardMemory {
    private const val MAX_ENTRIES = 10
    private val entries = ArrayList<NoteeClipboardPayload>(MAX_ENTRIES)

    fun record(payload: NoteeClipboardPayload) {
        if (payload.plain.isEmpty() || (payload.inlineRaw == null && payload.blockRaw == null)) return
        entries.removeAll { it.plain == payload.plain }
        entries.add(0, payload)
        while (entries.size > MAX_ENTRIES) entries.removeAt(entries.lastIndex)
    }

    fun latest(): NoteeClipboardPayload? = entries.firstOrNull()

    fun findByPlain(plain: String): NoteeClipboardPayload? {
        if (plain.isEmpty()) return null
        entries.firstOrNull { it.plain == plain }?.let { return it }
        val normalized = normalizeLineEnds(plain)
        return entries.firstOrNull { normalizeLineEnds(it.plain) == normalized }
    }

    fun clear() {
        entries.clear()
    }

    private fun normalizeLineEnds(text: String): String =
        text.replace("\r\n", "\n").replace('\r', '\n')
}

// Resolves a pasted clipboard entry into a NoteeClipboardPayload with strict priority:
// 1. Embedded lossless Noteelus metadata inside HTML (zero false matches).
// 2. External HTML converted to Notee syntax (Chrome, Gmail, Google Docs, Slack, etc.).
// 3. In-memory LRU fallback for recent Noteelus copies (Gboard chips / HTML-stripped clipboards).
// 4. Plain text.
fun resolveNoteeClipboardPayload(plain: String, html: String?): NoteeClipboardPayload {
    if (!html.isNullOrEmpty()) {
        extractNoteeClipboardPayload(html, plain)?.let { return it }
        htmlToNoteeClipboardPayload(html, plain)?.let { return it }
        // External HTML that carried no formatting should not accidentally match a stale LRU entry
        // from an unrelated Noteelus copy that happened to share the same plain text.
        return NoteeClipboardPayload(plain = plain, html = html)
    }
    NoteeClipboardMemory.findByPlain(plain)?.let { return it }
    return NoteeClipboardPayload(plain = plain)
}
