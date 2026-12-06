package com.melanoxy.noteelus.data.drive

import kotlin.time.Instant

internal const val INBOX_WRITE_BELOW_MARKER = "<!-- noteelus:write-below -->"
internal const val INBOX_RECEIPT_START = "<!-- noteelus:last-imports -->"
internal const val INBOX_RECEIPT_END = "<!-- /noteelus:last-imports -->"
internal const val INBOX_MAX_RECEIPTS = 10

private const val BLOCK_NEW_NOTE = "=== NEW NOTE ==="
private const val BLOCK_CONTENT = "=== CONTENT ==="
private const val BLOCK_END_NOTE = "=== END NOTE ==="

internal data class InboxNoteRequest(
    val title: String?,
    val space: String?,
    val container: String?,
    val containerColor: String?,
    val folder: String?,
    val uuid: String?,
    val content: String,
    val baseHash: String? = null,
    val baseModified: String? = null,
)

internal data class InboxImportReceipt(
    val timestamp: String,
    val status: String, // CREATED, UPDATED, CONFLICT, SKIPPED, ERROR
    val title: String,
    val location: String,
    val uuid: String?,
    val driveFileId: String?,
    val detail: String? = null,
) {
    fun toLine(): String = buildString {
        append("- ")
        append(timestamp)
        append(" | ")
        append(status)
        append(" | ")
        append(sanitizeSingleLine(title))
        append(" | ")
        append(sanitizeSingleLine(location))
        if (!uuid.isNullOrBlank()) append(" | uuid: ").append(uuid)
        if (!driveFileId.isNullOrBlank()) append(" | drive_id: ").append(driveFileId)
        if (!detail.isNullOrBlank()) append(" | note: ").append(sanitizeSingleLine(detail))
    }
}

private fun sanitizeSingleLine(text: String): String =
    text.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ').replace('|', '/').trim()

internal fun buildInboxTemplate(receiptLines: List<String>): String = buildString {
    appendLine("# Noteelus AI Inbox")
    appendLine()
    appendLine("Write new notes below the marker (or replace this entire file) using the format documented in `AGENTS.md`.")
    appendLine("Noteelus imports entries on the next sync and resets this file.")
    appendLine()
    appendLine(INBOX_RECEIPT_START)
    appendLine("## Last imports")
    if (receiptLines.isEmpty()) {
        appendLine("*(none yet)*")
    } else {
        receiptLines.take(INBOX_MAX_RECEIPTS).forEach { appendLine(it) }
    }
    appendLine(INBOX_RECEIPT_END)
    appendLine()
    appendLine(INBOX_WRITE_BELOW_MARKER)
    appendLine()
}

// Preserves existing receipt bullet lines (newest first) from a previous INBOX.md before resetting it.
internal fun extractInboxReceiptLines(raw: String): List<String> {
    val normalized = normalizeLineEndings(raw)
    val startIdx = normalized.indexOf(INBOX_RECEIPT_START)
    if (startIdx < 0) return emptyList()
    val afterStart = startIdx + INBOX_RECEIPT_START.length
    val endIdx = normalized.indexOf(INBOX_RECEIPT_END, afterStart)
    if (endIdx < 0) return emptyList()
    return normalized.substring(afterStart, endIdx)
        .lineSequence()
        .map { it.trim() }
        .filter { it.startsWith("- ") }
        .take(INBOX_MAX_RECEIPTS)
        .toList()
}

// Parses INBOX.md into zero or more note requests:
// 1. Canonical multi-note `=== NEW NOTE ===` / `=== CONTENT ===` / `=== END NOTE ===` blocks;
// 2. Fallback single note with leading YAML frontmatter (`--- ... ---`);
// 3. Fallback single raw Markdown note (title inferred from first `# Heading` or defaulted).
internal fun parseInboxContent(raw: String): List<InboxNoteRequest> {
    val normalized = normalizeLineEndings(raw).removePrefix("\uFEFF")
    val payload = extractPayloadRegion(normalized)
    if (payload.isBlank()) return emptyList()

    val lines = payload.split('\n')
    val blockStarts = lines.indices.filter { lines[it].trim().equals(BLOCK_NEW_NOTE, ignoreCase = true) }
    if (blockStarts.isNotEmpty()) {
        return parseCanonicalBlocks(lines, blockStarts)
    }

    parseYamlFrontmatterNote(lines)?.let { return listOf(it) }

    val trimmedContent = payload.trim('\n')
    if (trimmedContent.isBlank()) return emptyList()
    return listOf(
        InboxNoteRequest(
            title = inferTitleFromMarkdown(trimmedContent),
            space = null,
            container = null,
            containerColor = null,
            folder = null,
            uuid = null,
            content = trimmedContent,
        )
    )
}

private fun normalizeLineEndings(text: String): String =
    text.replace("\r\n", "\n").replace('\r', '\n')

private fun extractPayloadRegion(normalized: String): String {
    val markerIdx = normalized.indexOf(INBOX_WRITE_BELOW_MARKER)
    if (markerIdx >= 0) {
        val after = normalized.substring(markerIdx + INBOX_WRITE_BELOW_MARKER.length)
        if (after.isNotBlank()) return after
        // Edge case: AI inserted a canonical === NEW NOTE === block above the marker while keeping the template.
        val before = stripReceiptsBlock(normalized.substring(0, markerIdx))
        val hasCanonicalAbove = before.lineSequence().any { it.trim().equals(BLOCK_NEW_NOTE, ignoreCase = true) }
        return if (hasCanonicalAbove) before else ""
    }
    val stripped = stripReceiptsBlock(normalized)
    // If someone cleared everything after the template header except the static intro text, ignore the intro alone.
    if (stripped.trim() == STATIC_INTRO_ONLY) return ""
    return stripped
}

private val STATIC_INTRO_ONLY = """
# Noteelus AI Inbox

Write new notes below the marker (or replace this entire file) using the format documented in `AGENTS.md`.
Noteelus imports entries on the next sync and resets this file.
""".trimIndent()

private fun stripReceiptsBlock(text: String): String {
    val startIdx = text.indexOf(INBOX_RECEIPT_START)
    if (startIdx < 0) return text
    val endIdx = text.indexOf(INBOX_RECEIPT_END, startIdx + INBOX_RECEIPT_START.length)
    if (endIdx < 0) return text.substring(0, startIdx)
    return text.substring(0, startIdx) + text.substring(endIdx + INBOX_RECEIPT_END.length)
}

private fun parseCanonicalBlocks(lines: List<String>, starts: List<Int>): List<InboxNoteRequest> {
    val result = mutableListOf<InboxNoteRequest>()
    for (idx in starts.indices) {
        val from = starts[idx] + 1
        val nextStart = if (idx + 1 < starts.size) starts[idx + 1] else lines.size
        var end = nextStart
        for (i in from until nextStart) {
            if (lines[i].trim().equals(BLOCK_END_NOTE, ignoreCase = true)) {
                end = i
                break
            }
        }
        val slice = lines.subList(from, end)
        val contentSep = slice.indexOfFirst { it.trim().equals(BLOCK_CONTENT, ignoreCase = true) }
        val metaLines: List<String>
        val bodyLines: List<String>
        if (contentSep >= 0) {
            metaLines = slice.subList(0, contentSep)
            bodyLines = slice.subList(contentSep + 1, slice.size)
        } else {
            // Tolerant: accept headers at the top until the first blank or non-metadata line.
            var split = 0
            while (split < slice.size && parseMetadataLine(slice[split]) != null) split++
            metaLines = slice.subList(0, split)
            val bodyStart = if (split < slice.size && slice[split].isBlank()) split + 1 else split
            bodyLines = slice.subList(bodyStart, slice.size)
        }
        val meta = parseMetadata(metaLines)
        val content = bodyLines.joinToString("\n").trimEnd('\n')
        if (meta.isEmpty() && content.isBlank()) continue
        result += buildRequestFromMeta(meta, content)
    }
    return result
}

private fun parseYamlFrontmatterNote(lines: List<String>): InboxNoteRequest? {
    val firstNonBlank = lines.indexOfFirst { it.isNotBlank() }
    if (firstNonBlank < 0 || lines[firstNonBlank].trim() != "---") return null
    val closing = (firstNonBlank + 1 until lines.size).firstOrNull { lines[it].trim() == "---" } ?: return null
    val metaSlice = lines.subList(firstNonBlank + 1, closing)
    val meta = parseMetadata(metaSlice)
    // Require at least one recognized metadata key so a note merely starting with a --- divider stays raw Markdown.
    if (meta.isEmpty()) return null
    val body = lines.subList(closing + 1, lines.size).joinToString("\n").trimStart('\n').trimEnd('\n')
    return buildRequestFromMeta(meta, body)
}

private val KNOWN_META_KEYS = setOf(
    "title",
    "space",
    "container",
    "container_color",
    "color",
    "folder",
    "uuid",
    "base_hash",
    "base_md5",
    "base_modified",
)

private fun parseMetadataLine(line: String): Pair<String, String>? {
    val trimmed = line.trim()
    if (trimmed.isEmpty()) return null
    val colon = trimmed.indexOf(':')
    if (colon <= 0) return null
    val key = trimmed.substring(0, colon).trim().lowercase()
    if (key !in KNOWN_META_KEYS) return null
    val rawVal = trimmed.substring(colon + 1).trim()
    val unquoted = unquoteValue(rawVal)
    return key to unquoted
}

private fun parseMetadata(lines: List<String>): Map<String, String> {
    val map = linkedMapOf<String, String>()
    for (line in lines) {
        val pair = parseMetadataLine(line) ?: continue
        if (pair.second.isNotEmpty()) map[pair.first] = pair.second
    }
    return map
}

private fun unquoteValue(value: String): String {
    if (value.length >= 2) {
        val first = value.first()
        val last = value.last()
        if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
            return value.substring(1, value.length - 1).trim()
        }
    }
    return value
}

private fun buildRequestFromMeta(meta: Map<String, String>, content: String): InboxNoteRequest {
    val title = meta["title"]?.takeIf { it.isNotBlank() }
    return InboxNoteRequest(
        title = title,
        space = meta["space"]?.takeIf { it.isNotBlank() },
        container = meta["container"]?.takeIf { it.isNotBlank() },
        containerColor = (meta["container_color"] ?: meta["color"])?.takeIf { it.isNotBlank() },
        folder = meta["folder"]?.takeIf { it.isNotBlank() },
        uuid = meta["uuid"]?.trim()?.lowercase()?.takeIf { it.isNotBlank() },
        content = content,
        baseHash = (meta["base_hash"] ?: meta["base_md5"])?.trim()?.lowercase()?.takeIf { it.isNotBlank() },
        baseModified = meta["base_modified"]?.trim()?.takeIf { it.isNotBlank() },
    )
}

internal fun parseBaseModifiedMillis(raw: String): Long? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    if (trimmed.all { it.isDigit() }) {
        val numeric = trimmed.toLongOrNull() ?: return null
        return if (numeric < 10_000_000_000L) numeric * 1000L else numeric
    }
    return runCatching { Instant.parse(trimmed).toEpochMilliseconds() }.getOrNull()
}

internal fun inferTitleFromMarkdown(content: String): String? {
    for (line in content.lineSequence()) {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) continue
        if (trimmed.startsWith('#')) {
            val hashes = trimmed.takeWhile { it == '#' }.length
            if (hashes in 1..6 && trimmed.length > hashes && trimmed[hashes].isWhitespace()) {
                val heading = trimmed.substring(hashes + 1).trim()
                if (heading.isNotEmpty()) return heading
            }
        }
        break
    }
    return null
}
