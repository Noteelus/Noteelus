package com.melanoxy.noteelus.notee

// A table wider than the editor, cut to its width: every line of it shows the same columns of the
// table lined up, as a terminal scrolls a line too long, so that its | stay above each other and the
// lines around it wrap as before. What is cut off is hidden text of the note, a pad keeps the part of
// it in the window, and a wide character cut in two by an edge shows as spaces. All in the table's own
// offsets

// How many columns the caret keeps from the edge of a table cut to the editor's width, when it moves
// there and more of the table is on that side: the fade at the edge covers fewer
const val NOTEE_SCROLL_MARGIN = 4

// The first column a table cut to the editor's width shows for the caret at column to show, a few
// columns from the edge: the column it showed when the caret is not near an edge
fun noteeScrollToShow(scroll: Int, column: Int, columns: Int, width: Int): Int {
    val maxScroll = (width - columns).coerceAtLeast(0)
    val margin = minOf(NOTEE_SCROLL_MARGIN, columns / 4)
    val next = when {
        column < scroll + margin -> column - margin
        column > scroll + columns - margin -> column - columns + margin
        else -> scroll
    }
    return next.coerceIn(0, maxScroll)
}

// One thing a line shows, at a column: a character of the note at `at`, or a character of the pad at
// `at`, index then being its place in the pad's text, before then after
private class Piece(val isPad: Boolean, val at: Int, val index: Int, val length: Int, val column: Int, val width: Int) {
    val end: Int get() = column + width
}

// How many columns a character takes: as the editor's font draws it, else as a monospaced font
// should, else one
private fun widthOfCharacter(text: String, index: Int, length: Int, widthOf: NoteeCharacterWidth?): Int =
    noteeDisplayWidth(text, index, index + length, widthOf) ?: noteeDisplayWidth(text, index, index + length) ?: 1

private fun codeLengthAt(text: String, index: Int): Int =
    if (text[index].isHighSurrogate() && index + 1 < text.length && text[index + 1].isLowSurrogate()) 2 else 1

// How many characters of the text from index are drawn as one: a character, and after it what adds
// no column to it (a combining mark, a joiner and what it joins, a skin tone, the second half of a
// flag), never past end
internal fun noteeClusterLength(text: String, index: Int, end: Int = text.length): Int {
    var length = codeLengthAt(text, index)
    val width = noteeDisplayWidth(text, index, index + length) ?: return length
    while (index + length < end) {
        val next = codeLengthAt(text, index + length)
        if (noteeDisplayWidth(text, index, index + length + next) != width) break
        length += next
    }
    return length
}

private fun lengthAt(text: String, index: Int): Int = noteeClusterLength(text, index)

// What the line from start to end shows, its pads in and its formulas shown in place out
private fun piecesOf(table: String, start: Int, end: Int, pads: Map<Int, NoteeShownPad>, hiddenEnds: Map<Int, Int>, widthOf: NoteeCharacterWidth?): List<Piece> {
    val pieces = ArrayList<Piece>()
    var column = 0
    var at = start
    while (true) {
        pads[at]?.let { pad ->
            val text = pad.before + pad.after
            var index = 0
            while (index < text.length) {
                val length = lengthAt(text, index)
                val width = widthOfCharacter(text, index, length, widthOf)
                pieces += Piece(isPad = true, at = at, index = index, length = length, column = column, width = width)
                column += width
                index += length
            }
        }
        if (at >= end) break
        val skipTo = hiddenEnds[at]
        if (skipTo != null && skipTo > at) {
            at = skipTo
            continue
        }
        val length = lengthAt(table, at)
        val width = widthOfCharacter(table, at, length, widthOf)
        pieces += Piece(isPad = false, at = at, index = at, length = length, column = column, width = width)
        column += width
        at += length
    }
    return pieces
}

// The widest line of the table as shown, in columns
internal fun noteeWidestLine(table: String, aligned: NoteeAlignedTable, widthOf: NoteeCharacterWidth?): Int {
    val lines = EditorLines(table)
    val pads = aligned.pads.associateBy { it.at }
    val hiddenEnds = aligned.hidden.associate { it.from to it.to }
    var widest = 0
    for (line in 0 until lines.count) {
        val last = piecesOf(table, lines.start(line), lines.end(line), pads, hiddenEnds, widthOf).lastOrNull() ?: continue
        widest = maxOf(widest, last.end)
    }
    return widest
}

// The column the caret at this offset of the table is drawn at, in its line as shown: after the
// characters before it and the part of a pad before it
internal fun noteeColumnAt(table: String, aligned: NoteeAlignedTable, widthOf: NoteeCharacterWidth?, offset: Int): Int {
    val lines = EditorLines(table)
    var line = 0
    while (line + 1 < lines.count && lines.start(line + 1) <= offset) line++
    val pads = aligned.pads.associateBy { it.at }
    val hiddenEnds = aligned.hidden.associate { it.from to it.to }
    var column = 0
    for (piece in piecesOf(table, lines.start(line), lines.end(line), pads, hiddenEnds, widthOf)) {
        val isBefore = if (piece.isPad) piece.at < offset || piece.at == offset && piece.index < pads.getValue(piece.at).before.length else piece.at < offset
        if (!isBefore) break
        column = piece.end
    }
    return column
}

// The table cut to the columns from scroll to scroll + columns: its pads trimmed to the window, the
// text of the note out of it hidden, and its formulas shown in place still hidden
internal fun noteeWindowOf(table: String, aligned: NoteeAlignedTable, widthOf: NoteeCharacterWidth?, scroll: Int, columns: Int): NoteeAlignedTable {
    val lines = EditorLines(table)
    val pads = aligned.pads.associateBy { it.at }
    val hiddenEnds = aligned.hidden.associate { it.from to it.to }
    val windowPads = ArrayList<NoteeShownPad>()
    val windowHidden = ArrayList<NoteeHiddenText>()
    val last = scroll + columns
    for (line in 0 until lines.count) {
        val start = lines.start(line)
        val end = lines.end(line)
        val pieces = piecesOf(table, start, end, pads, hiddenEnds, widthOf)
        fun isShown(piece: Piece) = if (piece.width == 0) piece.column > scroll && piece.column <= last else piece.column >= scroll && piece.end <= last
        val first = pieces.indexOfFirst(::isShown)
        val lastShown = pieces.indexOfLast(::isShown)
        // The text of the note out of the window, on each side
        val leftEnd = if (first < 0) end else pieces.subList(0, first).lastOrNull { !it.isPad }?.let { it.at + it.length } ?: start
        val rightStart = if (first < 0) end else pieces.subList(lastShown + 1, pieces.size).firstOrNull { !it.isPad }?.at ?: end
        // The pads that show something here: two hidden texts on each side of one stay apart
        val padsShown = HashSet<Int>()
        if (first >= 0) for (index in first..lastShown) if (pieces[index].isPad) padsShown += pieces[index].at
        // What the line hides: the two sides, and the formulas shown in place between them, joined
        // where they touch. A place at a side's cut is the edge of what is shown
        val cuts = ArrayList<NoteeHiddenText>()
        if (leftEnd > start) cuts += NoteeHiddenText(start, leftEnd, leftEnd)
        for (inPlace in aligned.hidden) if (inPlace.from >= start && inPlace.to <= end) cuts += inPlace
        if (rightStart < end && rightStart >= leftEnd) cuts += NoteeHiddenText(rightStart, end, rightStart)
        cuts.sortBy { it.from }
        val joined = ArrayList<NoteeHiddenText>()
        for (cut in cuts) {
            val previous = joined.lastOrNull()
            if (previous != null && (cut.from < previous.to || cut.from == previous.to && cut.from !in padsShown)) {
                joined[joined.lastIndex] = NoteeHiddenText(previous.from, maxOf(previous.to, cut.to), previous.landsAt)
            } else joined += cut
        }
        for (cut in joined) {
            val landsAt = when {
                cut.from == start -> cut.to
                cut.to == end -> cut.from
                else -> cut.landsAt
            }
            windowHidden += NoteeHiddenText(cut.from, cut.to, landsAt)
        }
        if (first < 0) continue

        // The pads' parts in the window, a wide character cut by an edge as spaces
        class Part(val text: String, val isBefore: Boolean, val mark: NoteePadMark?)
        val parts = LinkedHashMap<Int, ArrayList<Part>>()
        fun partsAt(at: Int) = parts.getOrPut(at) { ArrayList() }
        fun partOf(piece: Piece): Part {
            val pad = pads.getValue(piece.at)
            val text = pad.before + pad.after
            return Part(text.substring(piece.index, piece.index + piece.length), piece.index < pad.before.length, pad.marks.firstOrNull { piece.index >= it.from && piece.index < it.to })
        }
        val leftCut = pieces.getOrNull(first - 1)?.takeIf { it.width > 0 && it.column < scroll && it.end > scroll }
        if (leftCut != null) {
            val firstPiece = pieces[first]
            val spaces = " ".repeat(leftCut.end - scroll)
            if (firstPiece.isPad) partsAt(firstPiece.at) += Part(spaces, partOf(firstPiece).isBefore, null)
            else partsAt(firstPiece.at) += Part(spaces, isBefore = true, mark = null)
        }
        for (index in first..lastShown) {
            val piece = pieces[index]
            if (piece.isPad && isShown(piece)) partsAt(piece.at) += partOf(piece)
        }
        val rightCut = pieces.getOrNull(lastShown + 1)?.takeIf { it.width > 0 && it.column < last && it.end > last }
        if (rightCut != null) {
            val lastPiece = pieces[lastShown]
            val spaces = " ".repeat(last - rightCut.column)
            if (lastPiece.isPad) partsAt(lastPiece.at) += Part(spaces, partOf(lastPiece).isBefore, null)
            else partsAt(lastPiece.at + lastPiece.length) += Part(spaces, isBefore = false, mark = null)
        }
        for ((at, padParts) in parts) {
            // A pad inside what is hidden shows nothing
            if (joined.any { at > it.from && at < it.to }) continue
            val before = StringBuilder()
            val after = StringBuilder()
            for (part in padParts) if (part.isBefore) before.append(part.text)
            for (part in padParts) if (!part.isBefore) after.append(part.text)
            // The results' marks, over the characters of each that are in the window
            val marks = ArrayList<NoteePadMark>()
            var place = 0
            var markOf: NoteePadMark? = null
            var markFrom = 0
            fun close() {
                markOf?.let { marks += NoteePadMark(markFrom, place, it.isError) }
                markOf = null
            }
            for (part in padParts.filter { it.isBefore } + padParts.filter { !it.isBefore }) {
                if (part.mark !== markOf) {
                    close()
                    if (part.mark != null) {
                        markOf = part.mark
                        markFrom = place
                    }
                }
                place += part.text.length
            }
            close()
            if (before.isNotEmpty() || after.isNotEmpty()) windowPads += NoteeShownPad(at, before.toString(), after.toString(), marks)
        }
    }
    windowPads.sortBy { it.at }
    return NoteeAlignedTable(windowPads, aligned.width, windowHidden, aligned.leftOut)
}
