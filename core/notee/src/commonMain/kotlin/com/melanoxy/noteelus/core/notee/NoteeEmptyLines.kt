package com.melanoxy.noteelus.core.notee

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

// The lines of a run that show as empty lines, by where they start. Between two blocks, and after
// the last block, the first line is the usual gap and each further one shows. At the very start of
// the note each one shows, since no block is above them (or all but the trailing EOF position when
// the note holds only blank lines). A container's opener and closer count as blocks, so that the
// blank lines the toolbar writes inside a section show as the usual gap
fun noteeShownEmptyLines(lineStarts: List<Int>, isFirst: Boolean, isLast: Boolean, isInTheNote: Boolean, typedUntil: Int? = null): List<Int> = when {
    isInTheNote && isFirst && isLast -> if (typedUntil != null) lineStarts.filterIndexed { index, at -> index < lineStarts.lastIndex || at <= typedUntil } else lineStarts.dropLast(1)
    isInTheNote && isFirst -> lineStarts
    else -> lineStarts.drop(1)
}

// Where the blank lines a note ends with start: at the line end of its last line that holds
// anything, or at its start when none does. The note's length when it ends on such a line
fun noteeEndBlankStart(note: String): Int {
    var last = note.length
    while (last > 0 && (note[last - 1].isNoteeSpace() || note[last - 1] == '\n' || note[last - 1] == '\r')) last--
    if (last == 0) return 0
    while (last < note.length && note[last] != '\n' && note[last] != '\r') last++
    return last
}

// The blank lines a note ends with, from the line end of its last line that holds anything
fun noteeEndBlankLines(note: String): String = note.substring(noteeEndBlankStart(note))

// How many line ends a text holds, a \r\n being one
fun noteeLineEndCount(text: String): Int {
    var count = 0
    var at = 0
    while (at < text.length) {
        if (text[at] == '\n' || text[at] == '\r') {
            count++
            if (text[at] == '\r' && text.getOrNull(at + 1) == '\n') at++
        }
        at++
    }
    return count
}

// The note ending again with the blank lines it ended with before, when it now ends with more of
// them: those the pane's keys wrote under its last block, which show nothing there (4.2). What they
// typed is kept, and the note is left as it is when it ends with as many blank lines or fewer
fun noteeEndTrimmed(note: String, endedWith: String): String {
    val start = noteeEndBlankStart(note)
    return if (noteeLineEndCount(note.substring(start)) > noteeLineEndCount(endedWith)) note.substring(0, start) + endedWith else note
}

// Whether two notes show the same: they differ at most in the blank lines they end with
fun noteeShowsTheSame(a: String, b: String): Boolean {
    val endA = noteeEndBlankStart(a)
    return endA == noteeEndBlankStart(b) && a.regionMatches(0, b, 0, endA)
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
// the first line of the note. Under the last block, when the sole empty line opened there goes back
// into the block above, the blank line gap opened with it goes too. The spaces it may hold go with it
fun noteeEmptyLineRemoved(note: String, at: Int): NoteeEdit? {
    var end = at
    while (!isNoteeLineEnd(note, end)) end++
    if (at > noteeFirstLineStart(note)) {
        val start = at - if (at >= 2 && note.startsWith("\r\n", at - 2)) 2 else 1
        val afterEnd = if (end < note.length) end + if (note.startsWith("\r\n", end)) 2 else 1 else end
        val blankStart = noteeEndBlankStart(note)
        val firstBlankLine = blankStart + if (note.startsWith("\r\n", blankStart)) 2 else 1
        val to = if (blankStart > noteeFirstLineStart(note) && start == firstBlankLine && afterEnd == note.length) afterEnd else end
        return NoteeEdit(start, to, "")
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
