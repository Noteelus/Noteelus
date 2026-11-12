package com.melanoxy.noteelus.notee

// What is typed is what is seen (4.2, « ligne pour ligne »): the empty lines a run of blank lines
// shows, and what the pane's keys write on one. Reading the note never writes anything

// Where each line of a run of blank lines starts, in the note's offsets
fun noteeLineStartsIn(text: String, blank: NoteeBlock.Blank): List<Int> {
    val starts = mutableListOf(blank.start)
    var at = blank.start
    while (at < blank.end) {
        when {
            text[at] == '\r' && text.getOrNull(at + 1) == '\n' -> { at += 2; starts += at }
            text[at] == '\n' || text[at] == '\r' -> { at++; starts += at }
            else -> at++
        }
    }
    return starts
}

// The lines of a run that show as empty lines, by where they start. Between two blocks the first
// line is the usual gap and each further one shows. At the very start of the note each one shows,
// since no block is above them; at its very end none does. A container's opener and closer count
// as blocks, so that the blank lines the toolbar writes inside a section show as the usual gap
fun noteeShownEmptyLines(lineStarts: List<Int>, isFirst: Boolean, isLast: Boolean, isInTheNote: Boolean): List<Int> = when {
    isInTheNote && isLast -> emptyList()
    isInTheNote && isFirst -> lineStarts
    else -> lineStarts.drop(1)
}

// What typing source on the empty line at at writes: the text on that very line, in place of the
// spaces it may hold, with a line end above it or under it where a line that holds something is
// right there, so that it is a paragraph of its own. Gives the change of the note and where the
// paragraph starts once written
fun noteeParagraphOnAnEmptyLine(note: String, at: Int, source: String): Pair<NoteeEdit, Int> {
    var end = at
    while (!isNoteeLineEnd(note, end)) end++
    val (edit, start) = noteeParagraphInPlaceOf(note, at, end)
    val above = edit.text.substring(0, start - at)
    return NoteeEdit(at, end, above + source + edit.text.substring(above.length)) to start
}

// Enter on the empty line at at: one more empty line, under it
fun noteeEmptyLineAdded(note: String, at: Int): NoteeEdit = NoteeEdit(at, at, noteeLineEndOf(note))

// Backspace on the empty line at at: the line goes, with the line end before it, or after it for
// the first line of the note. The spaces it may hold go with it
fun noteeEmptyLineRemoved(note: String, at: Int): NoteeEdit? {
    var end = at
    while (!isNoteeLineEnd(note, end)) end++
    if (at > noteeFirstLineStart(note)) {
        val start = at - if (at >= 2 && note.startsWith("\r\n", at - 2)) 2 else 1
        return NoteeEdit(start, end, "")
    }
    if (end >= note.length) return null
    return NoteeEdit(at, end + if (note.startsWith("\r\n", end)) 2 else 1, "")
}

// Whether the line at at is still empty: it starts a line and holds nothing, or only spaces
fun isNoteeEmptyLineAt(note: String, at: Int): Boolean {
    if (at > note.length || !isNoteeLineStart(note, at)) return false
    var end = at
    while (!isNoteeLineEnd(note, end)) if (!note[end++].isNoteeSpace()) return false
    return true
}
