package com.melanoxy.noteelus.notee.format

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.ui.screens.composition.FileType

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
