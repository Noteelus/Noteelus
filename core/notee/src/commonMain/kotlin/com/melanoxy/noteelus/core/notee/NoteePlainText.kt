package com.melanoxy.noteelus.core.notee

// What to write in a note for it to show this text as it is, in paragraphs: « # 12 », « * » or
// « 1. » of a text read in a picture are what the picture says, not a title or a list. Each line is
// written on its own, then all of them are read together, since a mark can pair with one of another
// line. valueOf is the one the note is shown with. Null when no writing shows exactly this text
fun noteePlainTextSource(text: String, valueOf: ((String) -> NoteeShownValue)? = null): String? {
    val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n').map { it.trim() }
    val byLine = lines.map { line -> if (line.isEmpty()) "" else noteeSourceEditOf("", 0, 0, line, valueOf)?.text }
    if (byLine.all { it != null }) {
        val source = byLine.joinToString("\n")
        if (showsAsPlainLines(source, lines, valueOf)) return source
    }
    return noteeSourceEditOf("", 0, 0, lines.joinToString("\n"), valueOf)?.text?.takeIf { showsAsPlainLines(it, lines, valueOf) }
}

private fun showsAsPlainLines(source: String, lines: List<String>, valueOf: ((String) -> NoteeShownValue)?): Boolean {
    if (!readsAsNoteeParagraphs(source)) return false
    val inline = parseNoteeInline(source, valueOf)
    return inline.text == lines.joinToString("\n") && inline.styleKinds().all { it.isEmpty() }
}

// The edit that writes these paragraphs under a line of a paragraph, the one of a picture, with one
// blank line on each side. What the paragraph holds under that line stays under them, as a paragraph
// of its own; where it would no longer be one, they go under the whole paragraph. lineEnd is the
// offset in the note of the line's end. Null when paragraph is no part of this text
fun noteeParagraphsUnderLineEdit(text: String, paragraph: IntRange, lineEnd: Int, source: String): NoteeEdit? {
    val (atTheEnd, _) = noteeBlockInsertEdit(text, paragraph, source) ?: return null
    if (lineEnd !in paragraph || !isNoteeLineEnd(text, lineEnd)) return atTheEnd
    val nl = lineBreakAt(text, lineEnd)
    val rest = text.substring(lineEnd + nl.length, paragraph.last + 1)
    if (rest.isBlank() || !readsAsNoteeParagraphs(rest)) return atTheEnd
    return NoteeEdit(lineEnd, lineEnd, nl + nl + source + nl)
}
