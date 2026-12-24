package com.melanoxy.noteelus.core.notee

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

// One thing a line shows, at a column: stored in primitive arrays inside PieceBuffer to avoid
// per-character object allocations across large tables.
private class PieceBuffer(initialCap: Int = 512) {
    var size = 0
    var isPad = BooleanArray(initialCap)
    var at = IntArray(initialCap)
    var index = IntArray(initialCap)
    var length = IntArray(initialCap)
    var column = IntArray(initialCap)
    var width = IntArray(initialCap)

    fun clear() {
        size = 0
    }

    fun add(pad: Boolean, atPos: Int, idx: Int, len: Int, col: Int, w: Int) {
        if (size == at.size) {
            val newCap = at.size * 2
            isPad = isPad.copyOf(newCap)
            at = at.copyOf(newCap)
            index = index.copyOf(newCap)
            length = length.copyOf(newCap)
            column = column.copyOf(newCap)
            width = width.copyOf(newCap)
        }
        val i = size++
        isPad[i] = pad
        at[i] = atPos
        index[i] = idx
        length[i] = len
        column[i] = col
        width[i] = w
    }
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
fun noteeClusterLength(text: String, index: Int, end: Int = text.length): Int {
    val ch = text[index].code
    if (ch in 0x20..0x7E) {
        val next = index + 1
        if (next >= end || text[next].code in 0x20..0x7E) return 1
    }
    var length = codeLengthAt(text, index)
    val width = noteeDisplayWidth(text, index, index + length) ?: return length
    while (index + length < end) {
        val next = codeLengthAt(text, index + length)
        if (noteeDisplayWidth(text, index, index + length + next) != width) break
        length += next
    }
    return length
}

private fun isSimpleNonCombining(code: Int): Boolean =
    code in 0x20..0x7E || (code in 0xA0..0x2FF && code != 0xAD)

// What the line from start to end shows, its pads in and its identifiers folded out.
// padCursor/hiddenCursor start at the first pad/hidden at or after `start` when sorted lists are
// provided, avoiding HashMap allocations.
private fun appendPiecesOf(
    table: String,
    start: Int,
    end: Int,
    pads: List<NoteeShownPad>,
    initialPadIndex: Int,
    hidden: List<NoteeHiddenText>,
    initialHiddenIndex: Int,
    widthOf: NoteeCharacterWidth?,
    out: PieceBuffer,
) {
    out.clear()
    var column = 0
    var at = start
    var pIdx = initialPadIndex
    var hIdx = initialHiddenIndex
    while (true) {
        if (pIdx < pads.size && pads[pIdx].at == at) {
            val pad = pads[pIdx++]
            val before = pad.before
            val beforeLen = before.length
            var index = 0
            while (index < beforeLen) {
                val ch = before[index].code
                if (ch in 0x20..0x7E && (index + 1 >= beforeLen || isSimpleNonCombining(before[index + 1].code))) {
                    out.add(true, at, index, 1, column, 1)
                    column++
                    index++
                } else if (ch in 0xA0..0x2FF && ch != 0xAD && (index + 1 >= beforeLen || isSimpleNonCombining(before[index + 1].code))) {
                    val width = widthOf?.columnsOf(ch) ?: 1
                    out.add(true, at, index, 1, column, width)
                    column += width
                    index++
                } else {
                    val length = noteeClusterLength(before, index, beforeLen)
                    val width = widthOfCharacter(before, index, length, widthOf)
                    out.add(true, at, index, length, column, width)
                    column += width
                    index += length
                }
            }
            val after = pad.after
            val afterLen = after.length
            var afterIndex = 0
            while (afterIndex < afterLen) {
                val ch = after[afterIndex].code
                if (ch in 0x20..0x7E && (afterIndex + 1 >= afterLen || isSimpleNonCombining(after[afterIndex + 1].code))) {
                    out.add(true, at, beforeLen + afterIndex, 1, column, 1)
                    column++
                    afterIndex++
                } else if (ch in 0xA0..0x2FF && ch != 0xAD && (afterIndex + 1 >= afterLen || isSimpleNonCombining(after[afterIndex + 1].code))) {
                    val width = widthOf?.columnsOf(ch) ?: 1
                    out.add(true, at, beforeLen + afterIndex, 1, column, width)
                    column += width
                    afterIndex++
                } else {
                    val length = noteeClusterLength(after, afterIndex, afterLen)
                    val width = widthOfCharacter(after, afterIndex, length, widthOf)
                    out.add(true, at, beforeLen + afterIndex, length, column, width)
                    column += width
                    afterIndex += length
                }
            }
        }
        if (at >= end) break
        while (hIdx < hidden.size && hidden[hIdx].from < at) hIdx++
        if (hIdx < hidden.size && hidden[hIdx].from == at && hidden[hIdx].to > at) {
            at = hidden[hIdx].to
            continue
        }
        val ch = table[at].code
        if (ch in 0x20..0x7E && (at + 1 >= end || isSimpleNonCombining(table[at + 1].code))) {
            out.add(false, at, at, 1, column, 1)
            column++
            at++
        } else if (ch in 0xA0..0x2FF && ch != 0xAD && (at + 1 >= end || isSimpleNonCombining(table[at + 1].code))) {
            val width = widthOf?.columnsOf(ch) ?: 1
            out.add(false, at, at, 1, column, width)
            column += width
            at++
        } else {
            val length = noteeClusterLength(table, at, end)
            val width = widthOfCharacter(table, at, length, widthOf)
            out.add(false, at, at, length, column, width)
            column += width
            at += length
        }
    }
}

private fun padAt(pads: List<NoteeShownPad>, at: Int): NoteeShownPad? {
    var low = 0
    var high = pads.size - 1
    while (low <= high) {
        val mid = (low + high) ushr 1
        val midAt = pads[mid].at
        when {
            midAt < at -> low = mid + 1
            midAt > at -> high = mid - 1
            else -> return pads[mid]
        }
    }
    return null
}

private fun firstPadFrom(pads: List<NoteeShownPad>, start: Int): Int {
    var low = 0
    var high = pads.size
    while (low < high) {
        val mid = (low + high) ushr 1
        if (pads[mid].at < start) low = mid + 1 else high = mid
    }
    return low
}

private fun firstHiddenFrom(hidden: List<NoteeHiddenText>, start: Int): Int {
    var low = 0
    var high = hidden.size
    while (low < high) {
        val mid = (low + high) ushr 1
        if (hidden[mid].from < start) low = mid + 1 else high = mid
    }
    return low
}

// The widest line of the table as shown, in columns
internal fun noteeWidestLine(table: String, aligned: NoteeAlignedTable, widthOf: NoteeCharacterWidth?): Int {
    val lines = EditorLines(table)
    val pads = aligned.pads
    val hidden = aligned.hidden
    val pieces = PieceBuffer()
    var widest = 0
    var padIdx = 0
    var hiddenIdx = 0
    for (line in 0 until lines.count) {
        val start = lines.start(line)
        val end = lines.end(line)
        while (padIdx < pads.size && pads[padIdx].at < start) padIdx++
        while (hiddenIdx < hidden.size && hidden[hiddenIdx].from < start) hiddenIdx++
        appendPiecesOf(table, start, end, pads, padIdx, hidden, hiddenIdx, widthOf, pieces)
        if (pieces.size == 0) continue
        val lastIdx = pieces.size - 1
        widest = maxOf(widest, pieces.column[lastIdx] + pieces.width[lastIdx])
    }
    return widest
}

// The column the caret at this offset of the table is drawn at, in its line as shown: after the
// characters before it and the part of a pad before it
internal fun noteeColumnAt(table: String, aligned: NoteeAlignedTable, widthOf: NoteeCharacterWidth?, offset: Int): Int {
    val lines = EditorLines(table)
    var line = 0
    while (line + 1 < lines.count && lines.start(line + 1) <= offset) line++
    val start = lines.start(line)
    val end = lines.end(line)
    val pads = aligned.pads
    val hidden = aligned.hidden
    val pieces = PieceBuffer()
    appendPiecesOf(table, start, end, pads, firstPadFrom(pads, start), hidden, firstHiddenFrom(hidden, start), widthOf, pieces)
    var column = 0
    for (i in 0 until pieces.size) {
        val pAt = pieces.at[i]
        val isBefore = if (pieces.isPad[i]) {
            val pad = padAt(pads, pAt)
            pAt < offset || pAt == offset && pad != null && pieces.index[i] < pad.before.length
        } else {
            pAt < offset
        }
        if (!isBefore) break
        column = pieces.column[i] + pieces.width[i]
    }
    return column
}

// Cached relative window result for a single line (offsets relative to line start)
internal class NoteeRowWindowCacheEntry(
    val relPads: List<NoteeShownPad>,
    val relHidden: List<NoteeHiddenText>,
    val lineWidth: Int,
    val relResults: List<NoteeTableResult> = emptyList(),
)

private class WindowPart(val text: String, val isBefore: Boolean, val mark: NoteePadMark?)

private fun windowLineInto(
    table: String,
    start: Int,
    end: Int,
    pads: List<NoteeShownPad>,
    padIdx: Int,
    hidden: List<NoteeHiddenText>,
    hiddenIdx: Int,
    widthOf: NoteeCharacterWidth?,
    scroll: Int,
    columns: Int,
    buf: PieceBuffer,
    outPads: MutableList<NoteeShownPad>,
    outHidden: MutableList<NoteeHiddenText>,
    shiftOffset: Int = 0, // subtracted when storing relative entries, 0 for absolute
): Int {
    val last = scroll + columns
    appendPiecesOf(table, start, end, pads, padIdx, hidden, hiddenIdx, widthOf, buf)
    val size = buf.size
    val lineWidth = if (size == 0) 0 else buf.column[size - 1] + buf.width[size - 1]
    fun isShown(i: Int): Boolean {
        val w = buf.width[i]
        val col = buf.column[i]
        return if (w == 0) col > scroll && col <= last else col >= scroll && col + w <= last
    }
    var first = -1
    for (idx in 0 until size) {
        if (isShown(idx)) { first = idx; break }
    }
    var lastShown = -1
    if (first >= 0) {
        for (idx in size - 1 downTo first) {
            if (isShown(idx)) { lastShown = idx; break }
        }
    }
    // The text of the note out of the window, on each side
    var leftEnd = if (first < 0) end else start
    if (first > 0) {
        for (idx in first - 1 downTo 0) {
            if (!buf.isPad[idx]) { leftEnd = buf.at[idx] + buf.length[idx]; break }
        }
    }
    var rightStart = end
    if (first >= 0) {
        for (idx in lastShown + 1 until size) {
            if (!buf.isPad[idx]) { rightStart = buf.at[idx]; break }
        }
    }
    // The pads that show something here: two hidden texts on each side of one stay apart
    var padsShown: HashSet<Int>? = null
    if (first >= 0) {
        for (index in first..lastShown) {
            if (buf.isPad[index]) {
                (padsShown ?: HashSet<Int>().also { padsShown = it }) += buf.at[index]
            }
        }
    }
    // What the line hides: the two sides, and the identifiers folded between them, joined
    // where they touch. A place at a side's cut is the edge of what is shown
    val cuts = ArrayList<NoteeHiddenText>(4)
    if (leftEnd > start) cuts += NoteeHiddenText(start, leftEnd, leftEnd)
    var h = hiddenIdx
    while (h < hidden.size && hidden[h].from <= end) {
        val inPlace = hidden[h++]
        if (inPlace.from >= start && inPlace.to <= end) cuts += inPlace
    }
    if (rightStart < end && rightStart >= leftEnd) cuts += NoteeHiddenText(rightStart, end, rightStart)
    if (cuts.size > 1) cuts.sortBy { it.from }
    val joined = ArrayList<NoteeHiddenText>(cuts.size)
    for (cut in cuts) {
        val previous = joined.lastOrNull()
        if (previous != null && (cut.from < previous.to || cut.from == previous.to && (padsShown == null || cut.from !in padsShown))) {
            joined[joined.lastIndex] = NoteeHiddenText(previous.from, maxOf(previous.to, cut.to), previous.landsAt)
        } else joined += cut
    }
    for (cut in joined) {
        val landsAt = when {
            cut.from == start -> cut.to
            cut.to == end -> cut.from
            else -> cut.landsAt
        }
        outHidden += NoteeHiddenText(cut.from - shiftOffset, cut.to - shiftOffset, landsAt - shiftOffset)
    }
    if (first < 0) return lineWidth

    fun isInsideJoined(at: Int): Boolean {
        for (j in joined) if (at > j.from && at < j.to) return true
        return false
    }

    // Determine optional leftCut & rightCut spaces
    var leftCutAt = -1
    var leftCutSpaces = ""
    var leftCutIsBefore = true
    if (first > 0 && buf.width[first - 1] > 0 && buf.column[first - 1] < scroll && buf.column[first - 1] + buf.width[first - 1] > scroll) {
        leftCutAt = buf.at[first]
        leftCutSpaces = spacesOf(buf.column[first - 1] + buf.width[first - 1] - scroll)
        leftCutIsBefore = if (buf.isPad[first]) {
            val pad = padAt(pads, leftCutAt)!!
            buf.index[first] < pad.before.length
        } else true
    }

    var rightCutAt = -1
    var rightCutSpaces = ""
    var rightCutIsBefore = false
    if (lastShown + 1 < size && buf.width[lastShown + 1] > 0 && buf.column[lastShown + 1] < last && buf.column[lastShown + 1] + buf.width[lastShown + 1] > last) {
        rightCutSpaces = spacesOf(last - buf.column[lastShown + 1])
        if (buf.isPad[lastShown]) {
            rightCutAt = buf.at[lastShown]
            val pad = padAt(pads, rightCutAt)!!
            rightCutIsBefore = buf.index[lastShown] < pad.before.length
        } else {
            rightCutAt = buf.at[lastShown] + buf.length[lastShown]
            rightCutIsBefore = false
        }
    }

    // Emit pads in monotonic `at` order. When no cut spaces hit a pad and all characters of that
    // pad are shown, reuse the pad directly with zero substring/StringBuilder allocations.
    var pCursor = padIdx
    fun findPadForAt(targetAt: Int): NoteeShownPad {
        while (pCursor < pads.size && pads[pCursor].at < targetAt) pCursor++
        if (pCursor < pads.size && pads[pCursor].at == targetAt) return pads[pCursor]
        return padAt(pads, targetAt)!!
    }

    val beforeSb = StringBuilder()
    val afterSb = StringBuilder()
    val padParts = ArrayList<WindowPart>(8)

    fun flushBoundaryAt(at: Int) {
        if (isInsideJoined(at)) {
            padParts.clear()
            return
        }
        beforeSb.clear()
        afterSb.clear()
        var hasMarks = false
        for (part in padParts) {
            if (part.mark != null) hasMarks = true
            if (part.isBefore) beforeSb.append(part.text) else afterSb.append(part.text)
        }
        val marks = if (!hasMarks) emptyList() else {
            val m = ArrayList<NoteePadMark>()
            var place = 0
            var markOf: NoteePadMark? = null
            var markFrom = 0
            fun close() {
                markOf?.let { m += NoteePadMark(markFrom, place, it.isError) }
                markOf = null
            }
            for (part in padParts) if (part.isBefore) {
                if (part.mark !== markOf) {
                    close()
                    if (part.mark != null) { markOf = part.mark; markFrom = place }
                }
                place += part.text.length
            }
            for (part in padParts) if (!part.isBefore) {
                if (part.mark !== markOf) {
                    close()
                    if (part.mark != null) { markOf = part.mark; markFrom = place }
                }
                place += part.text.length
            }
            close()
            m
        }
        if (beforeSb.isNotEmpty() || afterSb.isNotEmpty()) {
            outPads += NoteeShownPad(at - shiftOffset, beforeSb.toString(), afterSb.toString(), marks)
        }
        padParts.clear()
    }

    var idx = first
    if (leftCutAt >= 0 && (buf.at[first] != leftCutAt || !buf.isPad[first])) {
        // leftCut at a non-pad position before any pad pieces
        if (!isInsideJoined(leftCutAt)) {
            outPads += NoteeShownPad(
                leftCutAt - shiftOffset,
                if (leftCutIsBefore) leftCutSpaces else "",
                if (leftCutIsBefore) "" else leftCutSpaces,
                emptyList(),
            )
        }
        leftCutAt = -1
    }

    while (idx <= lastShown) {
        if (!buf.isPad[idx] || !isShown(idx)) {
            idx++
            continue
        }
        val curAt = buf.at[idx]
        var groupEnd = idx
        var shownChars = 0
        while (groupEnd <= lastShown && buf.isPad[groupEnd] && buf.at[groupEnd] == curAt) {
            if (isShown(groupEnd)) shownChars += buf.length[groupEnd]
            groupEnd++
        }
        val pad = findPadForAt(curAt)
        val isWholePad = leftCutAt != curAt && rightCutAt != curAt &&
            shownChars == pad.before.length + pad.after.length
        if (isWholePad) {
            if (!isInsideJoined(curAt)) {
                outPads += if (shiftOffset == 0) pad else NoteeShownPad(curAt - shiftOffset, pad.before, pad.after, pad.marks)
            }
        } else {
            var handledFast = false
            if (pad.marks.isEmpty() && leftCutAt != curAt && rightCutAt != curAt) {
                if (isInsideJoined(curAt)) {
                    handledFast = true
                } else {
                    val beforeLen = pad.before.length
                    var bStart = -1
                    var bEnd = -1
                    var bCount = 0
                    var aStart = -1
                    var aEnd = -1
                    var aCount = 0
                    for (k in idx until groupEnd) {
                        if (!isShown(k)) continue
                        val pIdxInPad = buf.index[k]
                        val pLen = buf.length[k]
                        if (pIdxInPad < beforeLen) {
                            if (bStart < 0) bStart = pIdxInPad
                            else if (pIdxInPad != bEnd) { bCount = -1; break }
                            bEnd = pIdxInPad + pLen
                            bCount += pLen
                        } else {
                            val aIdx = pIdxInPad - beforeLen
                            if (aStart < 0) aStart = aIdx
                            else if (aIdx != aEnd) { aCount = -1; break }
                            aEnd = aIdx + pLen
                            aCount += pLen
                        }
                    }
                    if (bCount >= 0 && aCount >= 0 && bCount == (if (bStart < 0) 0 else bEnd - bStart) && aCount == (if (aStart < 0) 0 else aEnd - aStart)) {
                        val bStr = if (bStart < 0) "" else if (bStart == 0 && bEnd == beforeLen) pad.before else pad.before.substring(bStart, bEnd)
                        val aStr = if (aStart < 0) "" else if (aStart == 0 && aEnd == pad.after.length) pad.after else pad.after.substring(aStart, aEnd)
                        if (bStr.isNotEmpty() || aStr.isNotEmpty()) {
                            outPads += NoteeShownPad(curAt - shiftOffset, bStr, aStr, emptyList())
                        }
                        handledFast = true
                    }
                }
            }
            if (!handledFast) {
                padParts.clear()
                if (leftCutAt == curAt) {
                    padParts += WindowPart(leftCutSpaces, leftCutIsBefore, null)
                    leftCutAt = -1
                }
                val beforeLen = pad.before.length
                val padMarks = pad.marks
                for (k in idx until groupEnd) {
                    if (!isShown(k)) continue
                    val pIdxInPad = buf.index[k]
                    val pLen = buf.length[k]
                    val slice = if (pIdxInPad < beforeLen) {
                        pad.before.substring(pIdxInPad, pIdxInPad + pLen)
                    } else {
                        pad.after.substring(pIdxInPad - beforeLen, pIdxInPad - beforeLen + pLen)
                    }
                    val mark = if (padMarks.isEmpty()) null else padMarks.firstOrNull { pIdxInPad >= it.from && pIdxInPad < it.to }
                    padParts += WindowPart(slice, pIdxInPad < beforeLen, mark)
                }
                if (rightCutAt == curAt) {
                    padParts += WindowPart(rightCutSpaces, rightCutIsBefore, null)
                    rightCutAt = -1
                }
                flushBoundaryAt(curAt)
            }
        }
        idx = groupEnd
    }

    if (leftCutAt >= 0 && !isInsideJoined(leftCutAt)) {
        outPads += NoteeShownPad(
            leftCutAt - shiftOffset,
            if (leftCutIsBefore) leftCutSpaces else "",
            if (leftCutIsBefore) "" else leftCutSpaces,
            emptyList(),
        )
    }
    if (rightCutAt >= 0 && !isInsideJoined(rightCutAt)) {
        outPads += NoteeShownPad(
            rightCutAt - shiftOffset,
            if (rightCutIsBefore) rightCutSpaces else "",
            if (rightCutIsBefore) "" else rightCutSpaces,
            emptyList(),
        )
    }
    return lineWidth
}

// The table cut to the columns from scroll to scroll + columns: its pads trimmed to the window, the
// text of the note out of it hidden, and its identifiers folded still hidden
internal fun noteeWindowOf(
    table: String,
    aligned: NoteeAlignedTable,
    widthOf: NoteeCharacterWidth?,
    scroll: Int,
    columns: Int,
    lines: EditorLines = EditorLines(table),
): NoteeAlignedTable {
    val pads = aligned.pads
    val hidden = aligned.hidden
    val windowPads = ArrayList<NoteeShownPad>(pads.size)
    val windowHidden = ArrayList<NoteeHiddenText>(lines.count * 2)
    val pieces = PieceBuffer()
    var padIdx = 0
    var hiddenIdx = 0
    for (line in 0 until lines.count) {
        val start = lines.start(line)
        val end = lines.end(line)
        while (padIdx < pads.size && pads[padIdx].at < start) padIdx++
        while (hiddenIdx < hidden.size && hidden[hiddenIdx].from < start) hiddenIdx++
        windowLineInto(table, start, end, pads, padIdx, hidden, hiddenIdx, widthOf, scroll, columns, pieces, windowPads, windowHidden)
    }
    windowPads.sortBy { it.at }
    return NoteeAlignedTable(windowPads, aligned.width, windowHidden, aligned.leftOut)
}

// Incremental version of noteeWindowOf used by NoteeTableAligner when column widths & alignments
// are unchanged: reuses cached relative pads/hidden for unchanged rows without re-scanning pieces.
internal fun noteeWindowOfCached(
    table: String,
    aligned: NoteeAlignedTable,
    widthOf: NoteeCharacterWidth?,
    scroll: Int,
    columns: Int,
    tableResults: List<NoteeTableResult>,
    prevRowCache: Map<String, NoteeRowWindowCacheEntry>,
    prevDelimRow: Pair<String, NoteeRowWindowCacheEntry>?,
    nextRowCache: MutableMap<String, NoteeRowWindowCacheEntry>,
    onDelimRow: (String, NoteeRowWindowCacheEntry) -> Unit,
    lines: EditorLines = EditorLines(table),
): NoteeAlignedTable {
    val pads = aligned.pads
    val hidden = aligned.hidden
    val windowPads = ArrayList<NoteeShownPad>(pads.size)
    val windowHidden = ArrayList<NoteeHiddenText>(lines.count * 2)
    val pieces = PieceBuffer()
    var padIdx = 0
    var hiddenIdx = 0
    var resIdx = 0
    for (line in 0 until lines.count) {
        val start = lines.start(line)
        val end = lines.end(line)
        while (padIdx < pads.size && pads[padIdx].at < start) padIdx++
        while (hiddenIdx < hidden.size && hidden[hiddenIdx].from < start) hiddenIdx++
        while (resIdx < tableResults.size && tableResults[resIdx].start < start) resIdx++

        var resEnd = resIdx
        while (resEnd < tableResults.size && tableResults[resEnd].end <= end) resEnd++
        val relResults = if (resEnd == resIdx) {
            emptyList()
        } else {
            ArrayList<NoteeTableResult>(resEnd - resIdx).apply {
                for (r in resIdx until resEnd) {
                    val res = tableResults[r]
                    add(NoteeTableResult(res.start - start, res.end - start, res.text, res.isError, res.isBefore, res.way))
                }
            }
        }
        resIdx = resEnd

        val rowText = table.substring(start, end)
        val cached = if (line == 1) {
            prevDelimRow?.takeIf { it.first == rowText && it.second.relResults == relResults }?.second
        } else {
            (nextRowCache[rowText] ?: prevRowCache[rowText])?.takeIf { it.relResults == relResults }
        }
        if (cached != null) {
            if (line == 1) onDelimRow(rowText, cached) else nextRowCache[rowText] = cached
            for (p in cached.relPads) windowPads += NoteeShownPad(start + p.at, p.before, p.after, p.marks)
            for (h in cached.relHidden) windowHidden += NoteeHiddenText(start + h.from, start + h.to, start + h.landsAt)
        } else {
            val relPads = ArrayList<NoteeShownPad>(8)
            val relHidden = ArrayList<NoteeHiddenText>(2)
            val lineWidth = windowLineInto(
                table, start, end, pads, padIdx, hidden, hiddenIdx, widthOf, scroll, columns,
                pieces, relPads, relHidden, shiftOffset = start,
            )
            val entry = NoteeRowWindowCacheEntry(relPads, relHidden, lineWidth, relResults)
            if (line == 1) onDelimRow(rowText, entry) else nextRowCache[rowText] = entry
            for (p in relPads) windowPads += NoteeShownPad(start + p.at, p.before, p.after, p.marks)
            for (h in relHidden) windowHidden += NoteeHiddenText(start + h.from, start + h.to, start + h.landsAt)
        }
    }
    windowPads.sortBy { it.at }
    return NoteeAlignedTable(windowPads, aligned.width, windowHidden, aligned.leftOut)
}
