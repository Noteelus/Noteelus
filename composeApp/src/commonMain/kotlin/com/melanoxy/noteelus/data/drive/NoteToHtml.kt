package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.notee.noteeMapEmbedsIn
import com.melanoxy.noteelus.core.notee.noteeTableCellCheckboxOf
import com.melanoxy.noteelus.core.notee.readNoteeEmbeds
import com.melanoxy.noteelus.core.notee.withoutNoteeSettings

/**
 * Converts a Noteelus note into clean UTF-8 HTML suitable for Google Drive's
 * HTML-to-Google-Doc import (`application/vnd.google-apps.document`).
 * Replaces opaque attachment UUIDs with human-readable names and strips `{...}` layout attributes.
 */
fun noteToGoogleDocHtml(
    title: String,
    content: String,
    attachmentDisplayNames: Map<String, String> = emptyMap(),
): String {
    val body = buildString {
        val lines = content.replace("\r\n", "\n").replace('\r', '\n').lines()
        val firstNonBlank = lines.firstOrNull { it.isNotBlank() }?.trim()
        val startsWithMatchingHeading = firstNonBlank != null &&
            firstNonBlank.startsWith("#") &&
            firstNonBlank.trimStart('#').trim().equals(title.trim(), ignoreCase = true)
        if (title.isNotBlank() && !startsWithMatchingHeading) {
            append("<h1>").append(escapeHtml(title.trim())).append("</h1>\n")
        }

        var i = 0
        while (i < lines.size) {
            val rawLine = lines[i]
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                i++
                continue
            }

            // Fenced code / map / graph block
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
                    append("<blockquote><p><strong>Map</strong></p>")
                    for (bl in blockLines) {
                        val t = bl.trim()
                        if (t.isNotEmpty() && !t.startsWith("{")) {
                            append("<p>").append(formatInlineHtml(t)).append("</p>")
                        }
                    }
                    for (embed in mapEmbeds) {
                        val name = attachmentDisplayNames[embed.dest] ?: embed.alt.ifBlank { embed.dest }
                        append("<p><strong>&#128206; ").append(escapeHtml(name)).append("</strong></p>")
                    }
                    append("</blockquote>\n")
                } else {
                    append("<pre><code>")
                    append(escapeHtml(blockLines.joinToString("\n")))
                    append("</code></pre>\n")
                }
                continue
            }

            // Standalone embed line
            val embeds = readNoteeEmbeds(trimmed)
            if (embeds != null) {
                for (embed in embeds) {
                    val label = attachmentDisplayNames[embed.dest]
                        ?: embed.alt.takeIf { it.isNotBlank() }
                        ?: embed.dest
                    append("<p><strong>&#128206; ").append(escapeHtml(label)).append("</strong></p>\n")
                }
                i++
                continue
            }

            // Horizontal rule
            if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
                append("<hr>\n")
                i++
                continue
            }

            // ATX heading
            val headingMatch = HEADING_REGEX.matchEntire(trimmed)
            if (headingMatch != null) {
                val level = headingMatch.groupValues[1].length.coerceIn(1, 6)
                val text = headingMatch.groupValues[2].trim()
                append("<h$level>").append(formatInlineHtml(text)).append("</h$level>\n")
                i++
                continue
            }

            // Markdown table
            if (trimmed.startsWith("|") && i + 1 < lines.size && isTableSeparator(lines[i + 1].trim())) {
                val headers = splitTableRow(trimmed)
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < lines.size && lines[i].trim().startsWith("|")) {
                    rows += splitTableRow(lines[i].trim())
                    i++
                }
                append("<table border=\"1\" cellpadding=\"6\" cellspacing=\"0\"><thead><tr>")
                for (h in headers) {
                    append("<th>").append(formatInlineHtml(h)).append("</th>")
                }
                append("</tr></thead><tbody>")
                for (row in rows) {
                    append("<tr>")
                    for (col in 0 until headers.size) {
                        val cell = row.getOrElse(col) { "" }.withoutNoteeSettings()
                        val renderedCell = when (noteeTableCellCheckboxOf(cell)) {
                            false -> "&#9744;"
                            true -> "&#9745;"
                            null -> {
                                val embed = if ("![" in cell) readNoteeEmbeds(cell)?.firstOrNull() else null
                                if (embed != null) {
                                    val label = attachmentDisplayNames[embed.dest]
                                        ?: embed.alt.takeIf { it.isNotBlank() }
                                        ?: embed.dest
                                    "<strong>&#128206; ${escapeHtml(label)}</strong>"
                                } else {
                                    formatInlineHtml(cell)
                                }
                            }
                        }
                        append("<td>").append(renderedCell).append("</td>")
                    }
                    append("</tr>")
                }
                append("</tbody></table>\n")
                continue
            }

            // Blockquote / callout
            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    val inner = lines[i].trim().removePrefix(">").trimStart()
                    quoteLines += inner
                    i++
                }
                append("<blockquote>")
                for (ql in quoteLines) {
                    if (ql.isNotBlank()) {
                        val callout = CALLOUT_REGEX.matchEntire(ql)
                        if (callout != null) {
                            val label = callout.groupValues[1].uppercase()
                            val rest = callout.groupValues[2].trim()
                            append("<p><strong>").append(escapeHtml(label)).append("</strong>")
                            if (rest.isNotEmpty()) append(" ").append(formatInlineHtml(rest))
                            append("</p>")
                        } else {
                            append("<p>").append(formatInlineHtml(ql)).append("</p>")
                        }
                    }
                }
                append("</blockquote>\n")
                continue
            }

            // Unordered list / tasks
            if (UNORDERED_LIST_REGEX.matches(trimmed)) {
                append("<ul>")
                while (i < lines.size && UNORDERED_LIST_REGEX.matches(lines[i].trim())) {
                    val itemText = UNORDERED_LIST_REGEX.find(lines[i].trim())!!.groupValues[1]
                    val rendered = when {
                        itemText.startsWith("[ ] ") -> "&#9744; " + formatInlineHtml(itemText.removePrefix("[ ] "))
                        itemText.startsWith("[x] ", ignoreCase = true) -> "&#9745; " + formatInlineHtml(itemText.substring(4))
                        else -> formatInlineHtml(itemText)
                    }
                    append("<li>").append(rendered).append("</li>")
                    i++
                }
                append("</ul>\n")
                continue
            }

            // Ordered list
            if (ORDERED_LIST_REGEX.matches(trimmed)) {
                append("<ol>")
                while (i < lines.size && ORDERED_LIST_REGEX.matches(lines[i].trim())) {
                    val itemText = ORDERED_LIST_REGEX.find(lines[i].trim())!!.groupValues[1]
                    append("<li>").append(formatInlineHtml(itemText)).append("</li>")
                    i++
                }
                append("</ol>\n")
                continue
            }

            // Paragraph
            val paraLines = mutableListOf<String>()
            while (i < lines.size) {
                val cur = lines[i].trim()
                if (cur.isEmpty() ||
                    cur.startsWith("```") ||
                    cur.startsWith("~~~") ||
                    cur.startsWith(">") ||
                    HEADING_REGEX.matches(cur) ||
                    UNORDERED_LIST_REGEX.matches(cur) ||
                    ORDERED_LIST_REGEX.matches(cur) ||
                    readNoteeEmbeds(cur) != null ||
                    cur == "---" || cur == "***" || cur == "___"
                ) {
                    break
                }
                paraLines += cur
                i++
            }
            if (paraLines.isNotEmpty()) {
                append("<p>").append(paraLines.joinToString("<br>") { formatInlineHtml(it) }).append("</p>\n")
            }
        }
    }

    return buildString {
        append("<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><title>")
        append(escapeHtml(title))
        append("</title></head><body>\n")
        append(body)
        append("</body></html>")
    }
}

private val HEADING_REGEX = Regex("^(#{1,6})\\s+(.+)$")
private val UNORDERED_LIST_REGEX = Regex("^[-*+]\\s+(.*)$")
private val ORDERED_LIST_REGEX = Regex("^\\d+[.)]\\s+(.*)$")
private val CALLOUT_REGEX = Regex("^\\[!([A-Za-z]+)\\]\\s*(.*)$")
private val TABLE_SEP_CELL_REGEX = Regex("^:?-{3,}:?$")

private fun isTableSeparator(line: String): Boolean {
    if (!line.startsWith("|")) return false
    val cells = splitTableRow(line)
    return cells.isNotEmpty() && cells.all { TABLE_SEP_CELL_REGEX.matches(it) }
}

private fun splitTableRow(line: String): List<String> =
    line.trim().removePrefix("|").removeSuffix("|").split('|').map { it.trim() }

private fun escapeHtml(text: String): String = buildString(text.length) {
    for (c in text) {
        when (c) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            else -> append(c)
        }
    }
}

private val INLINE_CODE_REGEX = Regex("`([^`]+)`")
private val LINK_REGEX = Regex("\\[([^\\]]+)\\]\\((https?://[^)\\s]+)\\)")
private val BOLD_ASTERISK_REGEX = Regex("\\*\\*(.+?)\\*\\*")
private val BOLD_UNDERSCORE_REGEX = Regex("__(.+?)__")
private val STRIKE_REGEX = Regex("~~(.+?)~~")
private val HIGHLIGHT_REGEX = Regex("==(.+?)==")
private val ITALIC_ASTERISK_REGEX = Regex("(?<!\\*)\\*([^*]+?)\\*(?!\\*)")

private fun formatInlineHtml(raw: String): String {
    val codeHolders = mutableListOf<String>()
    val withTokens = INLINE_CODE_REGEX.replace(raw) { m ->
        val idx = codeHolders.size
        codeHolders += "<code>${escapeHtml(m.groupValues[1])}</code>"
        "\u0000CODE$idx\u0000"
    }
    var out = escapeHtml(withTokens)
    out = LINK_REGEX.replace(out) { m ->
        "<a href=\"${m.groupValues[2]}\">${m.groupValues[1]}</a>"
    }
    out = BOLD_ASTERISK_REGEX.replace(out, "<strong>$1</strong>")
    out = BOLD_UNDERSCORE_REGEX.replace(out, "<strong>$1</strong>")
    out = STRIKE_REGEX.replace(out, "<s>$1</s>")
    out = HIGHLIGHT_REGEX.replace(out, "<mark>$1</mark>")
    out = ITALIC_ASTERISK_REGEX.replace(out, "<em>$1</em>")
    for (idx in codeHolders.indices) {
        out = out.replace("\u0000CODE$idx\u0000", codeHolders[idx])
    }
    return out
}
