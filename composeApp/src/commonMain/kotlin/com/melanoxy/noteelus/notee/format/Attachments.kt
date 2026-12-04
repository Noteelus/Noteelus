package com.melanoxy.noteelus.notee.format

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.notee.noteeEmbedSpansOf
import com.melanoxy.noteelus.ui.screens.composition.FileType

const val PENDING_IMPORT_PREFIX = "~pending-import-"

fun isPendingImportDest(dest: String): Boolean = dest.startsWith(PENDING_IMPORT_PREFIX)

fun hasPendingImports(text: String): Boolean = PENDING_IMPORT_PREFIX in text

fun pendingImportDest(id: Long, fileName: String): String {
    val ext = fileName.substringAfterLast('.', "")
    val plainExt = if (ext.length in 1..16 && ext.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }) ext else ""
    return if (plainExt.isNotEmpty()) "$PENDING_IMPORT_PREFIX$id.$plainExt" else "$PENDING_IMPORT_PREFIX$id"
}

// Replaces every `](oldDest)` embed destination in `text` with `](newDest)` and shifts `selection`
// cleanly across each replaced span so the caret does not jump.
fun replacePendingImportDest(
    text: String,
    selection: TextRange,
    oldDest: String,
    newDest: String,
): TextAndSelection {
    val needle = "]($oldDest)"
    var at = text.indexOf(needle)
    if (at < 0) return TextAndSelection(text, selection)

    val replacedStarts = mutableListOf<Int>()
    val out = StringBuilder(text.length + (newDest.length - oldDest.length).coerceAtLeast(0))
    var copiedUpTo = 0
    while (at >= 0) {
        val destStart = at + 2
        val destEnd = destStart + oldDest.length
        replacedStarts += destStart
        out.appendRange(text, copiedUpTo, destStart)
        out.append(newDest)
        copiedUpTo = destEnd
        at = text.indexOf(needle, destEnd)
    }
    out.appendRange(text, copiedUpTo, text.length)

    val delta = newDest.length - oldDest.length
    fun mapOffset(orig: Int): Int {
        var mapped = orig
        for (start in replacedStarts) {
            val end = start + oldDest.length
            if (orig >= end) {
                mapped += delta
            } else if (orig > start) {
                mapped = (mapped - (orig - start)) + newDest.length
            }
        }
        return mapped
    }

    val newText = out.toString()
    val newStart = mapOffset(selection.start).coerceIn(0, newText.length)
    val newEnd = mapOffset(selection.end).coerceIn(0, newText.length)
    return TextAndSelection(newText, TextRange(newStart, newEnd))
}

fun removePendingImportDests(text: String, dests: Set<String>): String =
    if (dests.isEmpty() || !hasPendingImports(text)) text
    else removeEmbedDests(text) { it in dests }

fun stripPendingImportEmbeds(text: String): String =
    if (!hasPendingImports(text)) text
    else removeEmbedDests(text, ::isPendingImportDest)

private fun removeEmbedDests(text: String, shouldRemove: (String) -> Boolean): String {
    val nl = detectNewline(text)
    val rawLines = text.split('\n').map { it.removeSuffix("\r") }

    data class ProcessedLine(val text: String, val removed: Boolean)

    val processed = rawLines.map { line ->
        if (PENDING_IMPORT_PREFIX !in line) {
            ProcessedLine(line, removed = false)
        } else {
            val spans = noteeEmbedSpansOf(line)
            if (spans != null) {
                val remaining = spans.filterNot { shouldRemove(it.embed.dest) }
                when {
                    remaining.size == spans.size -> ProcessedLine(line, removed = false)
                    remaining.isEmpty() -> ProcessedLine("", removed = true)
                    else -> {
                        val carriedAttrs = spans[0].embed.attributes
                            ?.takeIf { shouldRemove(spans[0].embed.dest) && remaining[0].embed.attributes == null }
                        val joined = remaining.mapIndexed { index, span ->
                            val rawEmbed = line.substring(span.start, span.end)
                            if (index == 0 && carriedAttrs != null) rawEmbed + carriedAttrs else rawEmbed
                        }.joinToString(" ")
                        ProcessedLine(joined, removed = false)
                    }
                }
            } else {
                val stripped = stripInlinePendingEmbeds(line, shouldRemove)
                if (stripped == line) ProcessedLine(line, removed = false)
                else if (stripped.isBlank() && line.isNotBlank()) ProcessedLine("", removed = true)
                else ProcessedLine(stripped, removed = false)
            }
        }
    }

    if (processed.indices.none { processed[it].removed || processed[it].text != rawLines[it] }) return text

    val kept = mutableListOf<String>()
    var i = 0
    while (i < processed.size) {
        val entry = processed[i]
        if (!entry.removed) {
            kept += entry.text
            i++
            continue
        }
        var runEnd = i
        while (runEnd + 1 < processed.size && processed[runEnd + 1].removed) runEnd++
        val prevBlank = kept.lastOrNull()?.isEmpty() == true
        val next = processed.getOrNull(runEnd + 1)
        val nextBlank = next != null && !next.removed && next.text.isEmpty()
        when {
            prevBlank && nextBlank -> {
                // Drop the separator blank line after the removed block run
                i = runEnd + 2
            }
            kept.isEmpty() && nextBlank && runEnd + 2 < processed.size -> {
                // Removed block was at the very start before a separator blank line
                i = runEnd + 2
            }
            next == null && prevBlank && kept.any { it.isNotEmpty() } -> {
                // Removed block was at the very end after a separator blank line
                kept.removeAt(kept.lastIndex)
                i = runEnd + 1
            }
            else -> {
                i = runEnd + 1
            }
        }
    }
    return kept.joinToString(nl)
}

private fun stripInlinePendingEmbeds(line: String, shouldRemove: (String) -> Boolean): String {
    val out = StringBuilder(line.length)
    var at = 0
    while (at < line.length) {
        val bang = line.indexOf("![", at)
        if (bang < 0) {
            out.appendRange(line, at, line.length)
            break
        }
        var scan = bang + 2
        while (scan < line.length && line[scan] != ']') {
            if (line[scan] == '\\' && scan + 1 < line.length) scan++
            scan++
        }
        if (scan + 1 >= line.length || line[scan] != ']' || line[scan + 1] != '(') {
            out.appendRange(line, at, bang + 2)
            at = bang + 2
            continue
        }
        val destStart = scan + 2
        var depth = 0
        var destScan = destStart
        while (destScan < line.length && !(line[destScan] == ')' && depth == 0)) {
            if (line[destScan] == ' ' || line[destScan] == '\t') break
            if (line[destScan] == '(') depth++
            if (line[destScan] == ')') depth--
            destScan++
        }
        if (destScan >= line.length || line[destScan] != ')' || destScan == destStart) {
            out.appendRange(line, at, bang + 2)
            at = bang + 2
            continue
        }
        val dest = line.substring(destStart, destScan)
        if (!shouldRemove(dest)) {
            out.appendRange(line, at, destScan + 1)
            at = destScan + 1
            continue
        }
        out.appendRange(line, at, bang)
        var end = destScan + 1
        if (end < line.length && line[end] == '{') {
            val close = line.indexOf('}', end + 1)
            if (close > end) end = close + 1
        }
        if (end < line.length && line[end] == ' ' && (out.isEmpty() || out.last() == ' ')) {
            end++
        }
        at = end
    }
    return out.toString()
}

// A file saved in app storage and ready to be written into a note as an attachment embed.
data class StoredAttachment(
    val storedName: String,
    val originalName: String,
    // The line's legend as it is, when it is not the original name without its extension: the
    // gallery of « Utiliser d'anciens fichiers » writes the description typed, or the legend a file
    // already has (docs/design/files-gallery.md)
    val label: String? = null,
)

// Writes attachment embeds on lines of their own at the end of the current selection.
fun TextAndSelection.insertAttachments(files: List<StoredAttachment>): TextAndSelection {
    if (files.isEmpty()) return this

    val nl = detectNewline(text)
    val insertOffset = selection.max.coerceIn(0, text.length)
    val hasTextBefore = insertOffset > 0 && text[insertOffset - 1] != '\n' && text[insertOffset - 1] != '\r'
    val hasTextAfter = insertOffset < text.length && text[insertOffset] != '\n' && text[insertOffset] != '\r'

    // On an empty line the files are a block of their own, with the gap a dropped file gets: right
    // above a paragraph they would otherwise join it
    if (!hasTextBefore && !hasTextAfter) return insertAttachmentsAsBlock(files, insertOffset)

    val leading = if (hasTextBefore) nl else ""
    val trailing = if (hasTextAfter) nl else ""
    val embeds = formatAttachmentLines(files, nl)

    val newText = text.substring(0, insertOffset) + leading + embeds + trailing + text.substring(insertOffset)
    val cursor = insertOffset + leading.length + embeds.length
    return TextAndSelection(newText, TextRange(cursor, cursor))
}

// Writes attachment embeds as a block of their own at the line boundary at, with a blank line on
// each side, so that they never join the paragraph above or below them. An offset inside a line
// means the end of that line. The cursor goes after the embeds
fun TextAndSelection.insertAttachmentsAsBlock(files: List<StoredAttachment>, at: Int): TextAndSelection {
    if (files.isEmpty()) return this

    val nl = detectNewline(text)
    var offset = at.coerceIn(0, text.length)
    if (offset > 0 && text[offset - 1] != '\n') {
        while (offset < text.length && text[offset] != '\n') offset++
        if (offset < text.length) offset++
    }
    val before = text.substring(0, offset)
    val after = text.substring(offset)
    val head = when {
        before.isEmpty() || before.endsWith(nl + nl) -> ""
        before.endsWith("\n") -> nl
        else -> nl + nl
    }
    val tail = when {
        after.isEmpty() -> ""
        after.startsWith(nl) -> nl
        else -> nl + nl
    }
    val embeds = formatAttachmentLines(files, nl)
    val cursor = before.length + head.length + embeds.length
    return TextAndSelection(before + head + embeds + tail + after, TextRange(cursor, cursor))
}

// Consecutive pictures share one line so they form a gallery row; other files take a line each.
private fun formatAttachmentLines(files: List<StoredAttachment>, nl: String): String {
    val lines = mutableListOf<String>()
    val pictureRun = mutableListOf<String>()

    for (file in files) {
        val embed = file.embed
        if (file.isAPicture) {
            pictureRun.add(embed)
        } else {
            if (pictureRun.isNotEmpty()) {
                lines.add(pictureRun.joinToString(" "))
                pictureRun.clear()
            }
            lines.add(embed)
        }
    }
    if (pictureRun.isNotEmpty()) {
        lines.add(pictureRun.joinToString(" "))
    }

    return lines.joinToString(nl)
}

// The embed a file is written with, its name without its extension as its label
val StoredAttachment.embed: String get() = "![${escapeAttachmentLabel(label ?: originalName.substringBeforeLast('.'))}]($storedName)"

// Whether a file is a picture, which joins the pictures beside it in a gallery
val StoredAttachment.isAPicture: Boolean get() = FileType.fromExtension(storedName.substringAfterLast('.', "")) == FileType.PICTURE

// Brackets and backslashes inside an embed label would otherwise close or escape the label early.
private fun escapeAttachmentLabel(raw: String): String = buildString(raw.length) {
    for (c in raw) {
        if (c == '\\' || c == '[' || c == ']') append('\\')
        append(c)
    }
}
