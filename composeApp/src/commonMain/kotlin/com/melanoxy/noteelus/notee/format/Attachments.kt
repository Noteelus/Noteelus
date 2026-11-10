package com.melanoxy.noteelus.notee.format

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.ui.screens.composition.FileType

// A file saved in app storage and ready to be written into a note as an attachment embed.
data class StoredAttachment(
    val storedName: String,
    val originalName: String,
)

// Writes attachment embeds on lines of their own at the end of the current selection.
fun TextAndSelection.insertAttachments(files: List<StoredAttachment>): TextAndSelection {
    if (files.isEmpty()) return this

    val nl = detectNewline(text)
    val insertOffset = selection.max.coerceIn(0, text.length)
    val hasTextBefore = insertOffset > 0 && text[insertOffset - 1] != '\n' && text[insertOffset - 1] != '\r'
    val hasTextAfter = insertOffset < text.length && text[insertOffset] != '\n' && text[insertOffset] != '\r'

    val leading = if (hasTextBefore) nl else ""
    val trailing = if (hasTextAfter) nl else ""
    val embeds = formatAttachmentLines(files, nl)

    val newText = text.substring(0, insertOffset) + leading + embeds + trailing + text.substring(insertOffset)
    val cursor = insertOffset + leading.length + embeds.length
    return TextAndSelection(newText, TextRange(cursor, cursor))
}

// Consecutive pictures share one line so they form a gallery row; other files take a line each.
private fun formatAttachmentLines(files: List<StoredAttachment>, nl: String): String {
    val lines = mutableListOf<String>()
    val pictureRun = mutableListOf<String>()

    for (file in files) {
        val embed = "![${escapeAttachmentLabel(file.originalName.substringBeforeLast('.'))}](${file.storedName})"
        val ext = file.storedName.substringAfterLast('.', "")
        if (FileType.fromExtension(ext) == FileType.PICTURE) {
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

// Brackets and backslashes inside an embed label would otherwise close or escape the label early.
private fun escapeAttachmentLabel(raw: String): String = buildString(raw.length) {
    for (c in raw) {
        if (c == '\\' || c == '[' || c == ']') append('\\')
        append(c)
    }
}
