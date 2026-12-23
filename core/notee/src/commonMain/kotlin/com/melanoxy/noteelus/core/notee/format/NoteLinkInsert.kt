package com.melanoxy.noteelus.core.notee.format

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.core.notee.noteeNoteLinkLine
import com.melanoxy.noteelus.core.notee.noteeNoteLinkName

// « Lier une note »: the line ::note[<title>]{<name>=<uuid>} for the note picked, with a blank line
// around it (principle 8). It takes the place of the cursor's line when that line is empty, and goes
// under it otherwise. isDefined says whether the note already defines a name, which the link then
// does not take. The cursor ends after the blank line that follows, where the note goes on
fun TextAndSelection.insertNoteLink(title: String, uuid: String, isDefined: (String) -> Boolean): TextAndSelection {
    val line = noteeNoteLinkLine(title, noteeNoteLinkName(title, isDefined), uuid)
    val nl = detectNewline(text)
    val at = selection.max.coerceIn(0, text.length)
    var lineStart = at
    while (lineStart > 0 && text[lineStart - 1] != '\n' && text[lineStart - 1] != '\r') lineStart--
    var lineEnd = at
    while (lineEnd < text.length && text[lineEnd] != '\n' && text[lineEnd] != '\r') lineEnd++
    val place = if (lineStart == lineEnd) lineStart else afterBreak(text, lineEnd)
    val head = text.substring(0, place)
    val tail = text.substring(place)
    val before = if (head.isEmpty()) "" else nl.repeat((2 - trailingBreaks(head)).coerceAtLeast(0))
    val after = nl.repeat((2 - leadingBreaks(tail)).coerceAtLeast(0))
    val written = head + before + line + after
    return TextAndSelection(written + tail, TextRange(written.length))
}

// Where the line that ends at end is over, its line break included
private fun afterBreak(text: String, end: Int): Int = when {
    end >= text.length -> end
    text[end] == '\r' && end + 1 < text.length && text[end + 1] == '\n' -> end + 2
    else -> end + 1
}

// How many line breaks end the text, \r\n counting as one
private fun trailingBreaks(text: String): Int {
    var count = 0
    var index = text.length
    while (index > 0) {
        index -= when {
            index >= 2 && text[index - 2] == '\r' && text[index - 1] == '\n' -> 2
            text[index - 1] == '\n' || text[index - 1] == '\r' -> 1
            else -> return count
        }
        count++
    }
    return count
}

// How many line breaks start the text, \r\n counting as one
private fun leadingBreaks(text: String): Int {
    var count = 0
    var index = 0
    while (index < text.length) {
        index += when {
            text.startsWith("\r\n", index) -> 2
            text[index] == '\n' || text[index] == '\r' -> 1
            else -> return count
        }
        count++
    }
    return count
}
