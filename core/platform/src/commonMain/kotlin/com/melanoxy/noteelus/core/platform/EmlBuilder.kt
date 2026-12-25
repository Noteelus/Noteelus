package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.notee.noteToGoogleDocHtml
import com.melanoxy.noteelus.core.notee.noteeMapEmbedsIn
import com.melanoxy.noteelus.core.notee.readNoteeEmbeds
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.random.Random

private const val CRLF = "\r\n"
private const val BASE64_LINE_LENGTH = 76

/**
 * Pure-Kotlin RFC-5322 / MIME `.eml` draft builder with `X-Unsent: 1` so macOS Mail,
 * Thunderbird, Outlook, and other desktop clients open it directly as an editable draft.
 */
fun buildEmlDraft(draft: EmailDraft): ByteArray {
    val sb = StringBuilder()
    val cleanSubject = stripHeaderLineBreaks(draft.subject)
    sb.append("X-Unsent: 1").append(CRLF)
    sb.append("MIME-Version: 1.0").append(CRLF)
    sb.append("Subject: ").append(encodeRfc2047Utf8IfNeeded(cleanSubject)).append(CRLF)

    val plain = draft.plainBody
    val html = draft.htmlBody
    val hasPlain = !plain.isNullOrEmpty()
    val hasHtml = !html.isNullOrEmpty()
    val hasAttachments = draft.attachments.isNotEmpty()

    when {
        !hasAttachments && !hasHtml -> {
            val content = plain.orEmpty()
            appendBase64TextPart(sb, "text/plain", content)
        }
        !hasAttachments && hasHtml -> {
            val altBoundary = randomBoundary("alt")
            sb.append("Content-Type: multipart/alternative; boundary=\"").append(altBoundary).append('"').append(CRLF)
            sb.append(CRLF)
            appendAlternativeParts(sb, altBoundary, plain, html)
        }
        hasAttachments && !hasPlain && !hasHtml -> {
            val mixedBoundary = randomBoundary("mixed")
            sb.append("Content-Type: multipart/mixed; boundary=\"").append(mixedBoundary).append('"').append(CRLF)
            sb.append(CRLF)
            for (attachment in draft.attachments) {
                appendAttachmentPart(sb, mixedBoundary, attachment)
            }
            sb.append("--").append(mixedBoundary).append("--").append(CRLF)
        }
        else -> {
            val mixedBoundary = randomBoundary("mixed")
            sb.append("Content-Type: multipart/mixed; boundary=\"").append(mixedBoundary).append('"').append(CRLF)
            sb.append(CRLF)
            sb.append("--").append(mixedBoundary).append(CRLF)
            if (hasHtml) {
                val altBoundary = randomBoundary("alt")
                sb.append("Content-Type: multipart/alternative; boundary=\"").append(altBoundary).append('"').append(CRLF)
                sb.append(CRLF)
                appendAlternativeParts(sb, altBoundary, plain, html)
            } else {
                appendBase64TextPart(sb, "text/plain", plain.orEmpty())
            }
            for (attachment in draft.attachments) {
                appendAttachmentPart(sb, mixedBoundary, attachment)
            }
            sb.append("--").append(mixedBoundary).append("--").append(CRLF)
        }
    }

    return sb.toString().encodeToByteArray()
}

private fun appendAlternativeParts(
    sb: StringBuilder,
    boundary: String,
    plain: String?,
    html: String?,
) {
    if (!plain.isNullOrEmpty()) {
        sb.append("--").append(boundary).append(CRLF)
        appendBase64TextPart(sb, "text/plain", plain)
    }
    if (!html.isNullOrEmpty()) {
        sb.append("--").append(boundary).append(CRLF)
        appendBase64TextPart(sb, "text/html", html)
    }
    sb.append("--").append(boundary).append("--").append(CRLF)
}

private fun appendBase64TextPart(
    sb: StringBuilder,
    mimeType: String,
    text: String,
) {
    sb.append("Content-Type: ").append(mimeType).append("; charset=\"UTF-8\"").append(CRLF)
    sb.append("Content-Transfer-Encoding: base64").append(CRLF)
    sb.append(CRLF)
    appendWrappedBase64(sb, text.encodeToByteArray())
    sb.append(CRLF)
}

private fun appendAttachmentPart(
    sb: StringBuilder,
    boundary: String,
    attachment: EmailAttachment,
) {
    val safeName = sanitizeEmailFileName(attachment.fileName)
    val encodedName = encodeRfc2047Utf8IfNeeded(safeName)
    val safeMime = stripHeaderLineBreaks(attachment.mimeType).ifBlank { "application/octet-stream" }
    sb.append("--").append(boundary).append(CRLF)
    sb.append("Content-Type: ").append(safeMime).append("; name=\"").append(encodedName).append('"').append(CRLF)
    sb.append("Content-Disposition: attachment; filename=\"").append(encodedName).append('"').append(CRLF)
    sb.append("Content-Transfer-Encoding: base64").append(CRLF)
    sb.append(CRLF)
    appendWrappedBase64(sb, attachment.bytes)
    sb.append(CRLF)
}

@OptIn(ExperimentalEncodingApi::class)
private fun appendWrappedBase64(sb: StringBuilder, bytes: ByteArray) {
    if (bytes.isEmpty()) return
    val encoded = Base64.encode(bytes)
    var index = 0
    while (index < encoded.length) {
        val end = minOf(index + BASE64_LINE_LENGTH, encoded.length)
        sb.append(encoded, index, end).append(CRLF)
        index = end
    }
}

@OptIn(ExperimentalEncodingApi::class)
internal fun encodeRfc2047Utf8IfNeeded(value: String): String {
    val cleaned = stripHeaderLineBreaks(value)
    if (cleaned.all { it.code in 0x20..0x7E && it != '"' }) return cleaned
    val encoded = Base64.encode(cleaned.encodeToByteArray())
    return "=?UTF-8?B?$encoded?="
}

fun sanitizeEmailFileName(raw: String): String {
    val stripped = raw
        .replace('\r', ' ')
        .replace('\n', ' ')
        .replace('/', '_')
        .replace('\\', '_')
        .replace('"', '_')
        .replace(':', '_')
        .trim()
    return stripped.ifEmpty { "attachment" }
}

private fun stripHeaderLineBreaks(value: String): String =
    value.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ').trim()

private fun randomBoundary(prefix: String): String {
    val suffix = Random.nextBytes(8).joinToString("") { byte ->
        (byte.toInt() and 0xFF).toString(16).padStart(2, '0')
    }
    return "----=_Noteelus_${prefix}_$suffix"
}

/**
 * RFC-6068 percent-encoded `mailto:` URI for simple plain-text drafts with no attachments.
 */
fun buildMailtoUri(subject: String, plainBody: String?): String {
    val params = buildList {
        val cleanSubject = stripHeaderLineBreaks(subject)
        if (cleanSubject.isNotEmpty()) {
            add("subject=${percentEncodeQueryValue(cleanSubject)}")
        }
        if (!plainBody.isNullOrEmpty()) {
            add("body=${percentEncodeQueryValue(plainBody.replace("\r\n", "\n").replace('\r', '\n'))}")
        }
    }
    return if (params.isEmpty()) "mailto:" else "mailto:?${params.joinToString("&")}"
}

private fun percentEncodeQueryValue(value: String): String {
    val bytes = value.encodeToByteArray()
    val sb = StringBuilder(bytes.size)
    for (b in bytes) {
        val c = b.toInt() and 0xFF
        val isUnreserved = c in 'A'.code..'Z'.code ||
            c in 'a'.code..'z'.code ||
            c in '0'.code..'9'.code ||
            c == '-'.code || c == '_'.code || c == '.'.code || c == '~'.code
        if (isUnreserved) {
            sb.append(c.toChar())
        } else {
            sb.append('%')
            sb.append(HEX_DIGITS[c ushr 4])
            sb.append(HEX_DIGITS[c and 0x0F])
        }
    }
    return sb.toString()
}

private val HEX_DIGITS = "0123456789ABCDEF".toCharArray()

/**
 * Converts a Noteelus note into readable plain text for the email body, replacing opaque
 * attachment UUIDs with display names and stripping `{...}` layout attributes.
 */
fun noteToEmailPlainText(
    title: String,
    content: String,
    attachmentDisplayNames: Map<String, String> = emptyMap(),
): String {
    val lines = content.replace("\r\n", "\n").replace('\r', '\n').lines()
    val out = mutableListOf<String>()

    var i = 0
    while (i < lines.size) {
        val rawLine = lines[i]
        val trimmed = rawLine.trim()

        if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
            val fence = if (trimmed.startsWith("```")) "```" else "~~~"
            val lang = trimmed.removePrefix(fence).trim().lowercase()
            val blockLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith(fence)) {
                blockLines += lines[i]
                i++
            }
            if (i < lines.size) i++
            if (lang == "map") {
                val mapEmbeds = noteeMapEmbedsIn("$fence$lang\n${blockLines.joinToString("\n")}\n$fence")
                for (bl in blockLines) {
                    val t = bl.trim()
                    if (t.isNotEmpty() && !t.startsWith("{")) {
                        out += t
                    }
                }
                for (embed in mapEmbeds) {
                    val name = attachmentDisplayNames[embed.dest] ?: embed.alt.ifBlank { embed.dest }
                    out += "[$name]"
                }
            } else {
                out.addAll(blockLines)
            }
            continue
        }

        val embeds = readNoteeEmbeds(trimmed)
        if (embeds != null) {
            for (embed in embeds) {
                val name = attachmentDisplayNames[embed.dest]
                    ?: embed.alt.takeIf { it.isNotBlank() }
                    ?: embed.dest
                out += "[$name]"
            }
            i++
            continue
        }

        out += rawLine
        i++
    }

    return out.joinToString("\n").trim()
}

/**
 * Converts a Noteelus note into an email-friendly HTML document by reusing [noteToGoogleDocHtml]
 * and applying clean, widely compatible inline styling.
 */
fun noteToEmailHtml(
    title: String,
    content: String,
    attachmentDisplayNames: Map<String, String> = emptyMap(),
): String {
    val rawHtml = noteToGoogleDocHtml(title, content, attachmentDisplayNames)
    val bodyOpen = Regex("<body\\b[^>]*>", RegexOption.IGNORE_CASE).find(rawHtml)
    val bodyEnd = rawHtml.lastIndexOf("</body>", ignoreCase = true)
    val innerBody = if (bodyOpen != null && bodyEnd > bodyOpen.range.last) {
        rawHtml.substring(bodyOpen.range.last + 1, bodyEnd)
    } else {
        rawHtml
    }
    return buildString {
        append("<!DOCTYPE html><html><head><meta charset=\"utf-8\">")
        append("<style>")
        append("body{font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;")
        append("font-size:15px;line-height:1.55;color:#1f2328;margin:0;padding:12px 16px;}")
        append("h1,h2,h3,h4,h5,h6{line-height:1.3;margin:1em 0 0.4em;}")
        append("p{margin:0 0 0.8em;}")
        append("ul,ol{margin:0 0 0.8em;padding-left:1.4em;}")
        append("blockquote{border-left:3px solid #d0d7de;margin:0.8em 0;padding:0.2em 0 0.2em 12px;color:#57606a;}")
        append("pre{background:#f6f8fa;border:1px solid #d0d7de;border-radius:6px;padding:10px 12px;overflow-x:auto;font-size:13px;}")
        append("code{font-family:ui-monospace,SFMono-Regular,Menlo,Monaco,Consolas,monospace;background:#f6f8fa;padding:1px 4px;border-radius:4px;font-size:0.92em;}")
        append("pre code{background:transparent;padding:0;}")
        append("table{border-collapse:collapse;margin:0.8em 0;width:auto;}")
        append("th,td{border:1px solid #d0d7de;padding:6px 10px;text-align:left;}")
        append("th{background:#f6f8fa;font-weight:600;}")
        append("hr{border:none;border-top:1px solid #d0d7de;margin:1.2em 0;}")
        append("a{color:#0969da;text-decoration:none;}")
        append("</style></head><body>")
        append(innerBody)
        append("</body></html>")
    }
}
