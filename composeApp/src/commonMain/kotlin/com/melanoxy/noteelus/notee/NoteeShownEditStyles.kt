package com.melanoxy.noteelus.notee

import kotlin.math.abs

private const val MAX_MARK_MOVE = 64

private data class ActiveStyleMark(
    val from: Int,
    val to: Int,
)

private class SourceSpan(
    val from: Int,
    val to: Int,
    val piece: B2Piece,
)

private class TouchingStyle(
    val style: IntArray,
    val kind: Any,
    val openPieceIdx: Int,
    val closePieceIdx: Int,
)

private sealed class B2Piece {
    abstract val sourceText: String
    open val isMark: Boolean get() = false
    open val isLineEnd: Boolean get() = false

    class Mark(
        val styleIndex: Int,
        val isOpen: Boolean,
        override val sourceText: String,
    ) : B2Piece() {
        override val isMark: Boolean get() = true
    }

    class Shown(
        override val sourceText: String,
        val shownStart: Int,
        val shownEnd: Int,
        override val isLineEnd: Boolean,
    ) : B2Piece()

    class Typed(
        override val sourceText: String,
    ) : B2Piece()
}

// Phase B1: tries placing typed text at every mark boundary around insertAt, outside most styles
// first and nearest to insertAt second, because a mark at an edge refuses letters or punctuation
internal fun b1StylePlaceEdit(
    source: String,
    styles: List<IntArray>,
    deleted: BooleanArray,
    insertAt: Int,
    typed: String,
    escaped: String?,
    editWith: (text: String, place: Int) -> NoteeSourceEdit?,
): NoteeSourceEdit? {
    if (typed.isEmpty()) return null
    val ordered = b1StylePlaces(source, styles, deleted, insertAt)
    if (ordered.isEmpty()) return null

    val texts = listOfNotNull(typed, escaped)
    for (place in ordered) {
        for (text in texts) {
            editWith(text, place)?.let { return it }
        }
    }
    return null
}

// Ordered B1 insertion points around insertAt across adjacent marks: fewest open styles first,
// then closest to insertAt. Also reused when placing line ends at style edges.
internal fun b1StylePlaces(
    source: String,
    styles: List<IntArray>,
    deleted: BooleanArray,
    insertAt: Int,
): List<Int> {
    val activeStyles = styles.activeIn(deleted)
    if (activeStyles.isEmpty()) return emptyList()
    val marks = activeMarksOf(activeStyles)

    // Deleted characters sit between marks as though absent, so the contiguous mark run walks across them
    val containing = marks.firstOrNull { insertAt in it.from until it.to }
    val runStart = walkMarksLeft(containing?.from ?: insertAt, deleted, marks)
    val runEnd = walkMarksRight(source.length, containing?.to ?: insertAt, deleted, marks)
    if (runStart == runEnd) return emptyList()

    val places = LinkedHashSet<Int>()
    places += insertAt
    marks.forEach { mark ->
        if (mark.from >= runStart && mark.to <= runEnd) {
            places += mark.from
            places += mark.to
        }
    }

    return places.sortedWith(
        compareBy<Int>(
            { place -> activeStyles.count { it[1] <= place && place <= it[2] } },
            { place -> abs(place - insertAt) },
            { it },
        ),
    )
}

// Phase B2: moves a touching style's opening mark left or closing mark right over shown pieces
// from the original parse, moves contiguous mark runs together, or drops styles when no move reads back
internal fun b2StyleMoveOrDropEdit(
    source: String,
    shown: String,
    map: NoteeShownMap,
    deleted: BooleanArray,
    insertAt: Int,
    start: Int,
    end: Int,
    from: Int,
    to: Int,
    typed: String,
    expected: String,
    stylesBefore: List<Set<Any>>,
    valueOf: ((String) -> NoteeShownValue)?,
    keepsKind: (String) -> Boolean,
    tried: MutableSet<String>,
    bracedSite: NoteeValueSite? = null,
): NoteeSourceEdit? {
    val styles = map.styles
    if (styles.isEmpty()) return null
    val pieces = buildB2Pieces(source, shown, map, deleted, insertAt, typed)
    val openIndices = IntArray(styles.size) { -1 }
    val closeIndices = IntArray(styles.size) { -1 }
    pieces.forEachIndexed { idx, piece ->
        if (piece is B2Piece.Mark) {
            if (piece.isOpen) openIndices[piece.styleIndex] = idx else closeIndices[piece.styleIndex] = idx
        }
    }
    val touching = findTouchingStyles(source, styles, deleted, start, end, openIndices, closeIndices)
    if (touching.isEmpty()) return null

    val moved = BooleanArray(stylesBefore.size)
    fun tryMove(groupStart: Int, groupEnd: Int, step: Int, kinds: Set<Any>): NoteeSourceEdit? =
        b2TryMovedMarks(pieces, groupStart, groupEnd, step, moved) { changed ->
            b2CheckCandidate(source, changed, expected, from, to, typed, stylesBefore, valueOf, keepsKind, tried, bracedSite) { beforeIdx, beforeStyles, afterStyles ->
                val want = if (moved[beforeIdx]) beforeStyles + kinds else beforeStyles
                afterStyles == want
            }
        }

    for (target in touching) {
        val kinds = setOf(target.kind)
        tryMove(target.openPieceIdx, target.openPieceIdx, -1, kinds)?.let { return it }
        tryMove(target.closePieceIdx, target.closePieceIdx, 1, kinds)?.let { return it }
    }

    // When adjacent styles share an edge (like *** or :red[**), move the whole contiguous mark run together
    val triedGroups = HashSet<Pair<Int, Int>>()
    val markGroups = ArrayList<IntRange>()
    for (target in touching) {
        for (markIdx in intArrayOf(target.openPieceIdx, target.closePieceIdx)) {
            val range = pieces.markGroupRange(source, styles, markIdx)
            if (range.first == range.last || !triedGroups.add(range.first to range.last)) continue
            markGroups += range
            val step = if ((pieces[markIdx] as B2Piece.Mark).isOpen) -1 else 1
            val kinds = (range.first..range.last).mapNotNullTo(LinkedHashSet<Any>()) { idx ->
                b2StyleKind(source, styles[(pieces[idx] as B2Piece.Mark).styleIndex])
            }
            tryMove(range.first, range.last, step, kinds)?.let { return it }
        }
    }

    fun tryDrop(dropped: List<TouchingStyle>): NoteeSourceEdit? {
        val droppedMarks = HashSet<Int>(dropped.size * 2)
        for (style in dropped) {
            droppedMarks += style.openPieceIdx
            droppedMarks += style.closePieceIdx
        }
        val candidate = buildString {
            for (i in pieces.indices) if (i !in droppedMarks) append(pieces[i].sourceText)
        }
        return b2CheckCandidate(source, candidate, expected, from, to, typed, stylesBefore, valueOf, keepsKind, tried, bracedSite) { beforeIdx, beforeStyles, afterStyles ->
            val srcStart = map.sourceStart(beforeIdx)
            val srcEnd = map.sourceEnd(beforeIdx)
            afterStyles.all { it in beforeStyles } &&
                beforeStyles.all { kind ->
                    kind in afterStyles ||
                        dropped.any { s -> s.kind == kind && srcStart >= s.style[1] && srcEnd <= s.style[2] }
                }
        }
    }

    // Only drop styles after every mark move has failed, a single style before a whole contiguous run
    for (target in touching) {
        tryDrop(listOf(target))?.let { return it }
    }
    for (range in markGroups) {
        val groupStyles = (range.first..range.last).mapNotNull { idx ->
            val styleIdx = (pieces[idx] as B2Piece.Mark).styleIndex
            val kind = b2StyleKind(source, styles[styleIdx]) ?: return@mapNotNull null
            TouchingStyle(styles[styleIdx], kind, openIndices[styleIdx], closeIndices[styleIdx])
        }
        tryDrop(groupStyles)?.let { return it }
    }
    return null
}

private fun List<IntArray>.activeIn(deleted: BooleanArray): List<IntArray> =
    filter { (openFrom, openTo, closeFrom, closeTo) ->
        (openFrom until openTo).none { deleted[it] } && (closeFrom until closeTo).none { deleted[it] }
    }

private fun activeMarksOf(activeStyles: List<IntArray>): List<ActiveStyleMark> =
    ArrayList<ActiveStyleMark>(activeStyles.size * 2).apply {
        activeStyles.forEach { (openFrom, openTo, closeFrom, closeTo) ->
            add(ActiveStyleMark(openFrom, openTo))
            add(ActiveStyleMark(closeFrom, closeTo))
        }
    }

private fun walkMarksLeft(start: Int, deleted: BooleanArray, marks: List<ActiveStyleMark>): Int {
    var cursor = start
    while (true) {
        while (cursor > 0 && deleted[cursor - 1]) cursor--
        val before = marks.firstOrNull { it.to == cursor } ?: return cursor
        cursor = before.from
    }
}

private fun walkMarksRight(limit: Int, start: Int, deleted: BooleanArray, marks: List<ActiveStyleMark>): Int {
    var cursor = start
    while (true) {
        while (cursor < limit && deleted[cursor]) cursor++
        val after = marks.firstOrNull { it.from == cursor } ?: return cursor
        cursor = after.to
    }
}

// Splits the source into original marks, atomic/unit shown chunks, line ends and typed characters so
// a moving mark can step across them without entering an atomic value or splitting a character
private fun buildB2Pieces(
    source: String,
    shown: String,
    map: NoteeShownMap,
    deleted: BooleanArray,
    insertAt: Int,
    typed: String,
): List<B2Piece> {
    val spans = ArrayList<SourceSpan>(map.styles.size * 2 + map.size)
    map.styles.forEachIndexed { styleIndex, (openFrom, openTo, closeFrom, closeTo) ->
        if ((openFrom until openTo).none { deleted[it] } && (closeFrom until closeTo).none { deleted[it] }) {
            spans += SourceSpan(openFrom, openTo, B2Piece.Mark(styleIndex, isOpen = true, source.substring(openFrom, openTo)))
            spans += SourceSpan(closeFrom, closeTo, B2Piece.Mark(styleIndex, isOpen = false, source.substring(closeFrom, closeTo)))
        }
    }

    var i = 0
    while (i < map.size) {
        if (map.isAtomic(i)) {
            val srcFrom = map.sourceStart(i)
            val srcTo = map.sourceEnd(i)
            var j = i + 1
            while (j < map.size && map.isAtomic(j) && map.sourceStart(j) == srcFrom) j++
            if ((srcFrom until srcTo).none { deleted[it] }) {
                spans += SourceSpan(srcFrom, srcTo, B2Piece.Shown(source.substring(srcFrom, srcTo), i, j, isLineEnd = false))
            }
            i = j
        } else {
            val srcFrom = map.sourceStart(i)
            val srcTo = map.sourceEnd(i)
            val adjacentNext = i + 1 < map.size && !map.isAtomic(i + 1) && map.sourceStart(i + 1) == srcTo
            val isCrLf = adjacentNext && shown[i] == '\r' && shown[i + 1] == '\n'
            val isSurrogate = adjacentNext && shown[i].isHighSurrogate() && shown[i + 1].isLowSurrogate()
            val nextI = if (isCrLf || isSurrogate) i + 2 else i + 1
            val unitTo = map.sourceEnd(nextI - 1)
            val isLineEnd = isCrLf || shown[i] == '\n' || shown[i] == '\r'
            if ((srcFrom until unitTo).none { deleted[it] }) {
                spans += SourceSpan(srcFrom, unitTo, B2Piece.Shown(source.substring(srcFrom, unitTo), i, nextI, isLineEnd))
            }
            i = nextI
        }
    }

    spans.sortBy { it.from }
    val pieces = ArrayList<B2Piece>(spans.size + typed.length)
    var cursor = 0
    var typedAdded = false

    fun appendTyped() {
        typedAdded = true
        var ti = 0
        while (ti < typed.length) {
            val next = if (ti + 1 < typed.length && typed[ti].isHighSurrogate() && typed[ti + 1].isLowSurrogate()) ti + 2 else ti + 1
            pieces += B2Piece.Typed(typed.substring(ti, next))
            ti = next
        }
    }

    fun appendGap(gapFrom: Int, gapTo: Int) {
        if (gapFrom >= gapTo) return
        val text = buildString {
            for (at in gapFrom until gapTo) if (!deleted[at]) append(source[at])
        }
        if (text.isNotEmpty()) {
            pieces += B2Piece.Shown(text, 0, 0, isLineEnd = false)
        }
    }

    for (span in spans) {
        if (cursor < span.from) {
            if (!typedAdded && insertAt in cursor..span.from) {
                val split = minOf(insertAt, span.from)
                appendGap(cursor, split)
                appendTyped()
                appendGap(split, span.from)
            } else {
                appendGap(cursor, span.from)
            }
        }
        if (!typedAdded && span.from >= insertAt) appendTyped()
        pieces += span.piece
        cursor = maxOf(cursor, span.to)
    }
    if (cursor < source.length) {
        if (!typedAdded && insertAt >= cursor) {
            val split = minOf(insertAt, source.length)
            appendGap(cursor, split)
            appendTyped()
            appendGap(split, source.length)
        } else {
            appendGap(cursor, source.length)
        }
    }
    if (!typedAdded) appendTyped()
    return pieces
}

private fun findTouchingStyles(
    source: String,
    styles: List<IntArray>,
    deleted: BooleanArray,
    start: Int,
    end: Int,
    openIndices: IntArray,
    closeIndices: IntArray,
): List<TouchingStyle> {
    val activeMarks = activeMarksOf(styles.activeIn(deleted))
    val touchFrom = walkMarksLeft(start, deleted, activeMarks)
    val touchTo = walkMarksRight(source.length, end, deleted, activeMarks)

    val touching = ArrayList<TouchingStyle>()
    styles.forEachIndexed { styleIndex, style ->
        val kind = b2StyleKind(source, style) ?: return@forEachIndexed
        val openIdx = openIndices[styleIndex]
        val closeIdx = closeIndices[styleIndex]
        if (openIdx >= 0 && closeIdx >= 0 && (style[0] in touchFrom until touchTo || style[2] in touchFrom until touchTo)) {
            touching += TouchingStyle(style, kind, openIdx, closeIdx)
        }
    }
    touching.sortWith(compareBy<TouchingStyle>({ it.style[2] - it.style[1] }, { it.style[0] }))
    return touching
}

private fun List<B2Piece>.markGroupRange(source: String, styles: List<IntArray>, markIdx: Int): IntRange {
    val anchor = this[markIdx] as B2Piece.Mark
    fun isSameSideStyleMark(idx: Int): Boolean {
        val piece = this[idx] as? B2Piece.Mark ?: return false
        return piece.isOpen == anchor.isOpen && b2StyleKind(source, styles[piece.styleIndex]) != null
    }
    var groupStart = markIdx
    while (groupStart > 0 && isSameSideStyleMark(groupStart - 1)) groupStart--
    var groupEnd = markIdx
    while (groupEnd + 1 < size && isSameSideStyleMark(groupEnd + 1)) groupEnd++
    return groupStart..groupEnd
}

private fun b2TryMovedMarks(
    pieces: List<B2Piece>,
    groupStart: Int,
    groupEnd: Int,
    step: Int,
    moved: BooleanArray,
    check: (changed: String) -> NoteeSourceEdit?,
): NoteeSourceEdit? {
    val marked = ArrayList<Int>(MAX_MARK_MOVE)
    var steps = 0
    var pos = if (step < 0) groupStart - 1 else groupEnd + 1
    try {
        while (pos in pieces.indices && steps < MAX_MARK_MOVE) {
            val piece = pieces[pos]
            if (piece.isLineEnd) break
            if (!piece.isMark) {
                steps++
                if (piece is B2Piece.Shown) {
                    for (idx in piece.shownStart until piece.shownEnd) {
                        moved[idx] = true
                        marked += idx
                    }
                }
                val candidate = if (step < 0) {
                    buildString {
                        for (i in 0 until pos) append(pieces[i].sourceText)
                        for (i in groupStart..groupEnd) append(pieces[i].sourceText)
                        for (i in pos until groupStart) append(pieces[i].sourceText)
                        for (i in groupEnd + 1 until pieces.size) append(pieces[i].sourceText)
                    }
                } else {
                    buildString {
                        for (i in 0 until groupStart) append(pieces[i].sourceText)
                        for (i in groupEnd + 1..pos) append(pieces[i].sourceText)
                        for (i in groupStart..groupEnd) append(pieces[i].sourceText)
                        for (i in pos + 1 until pieces.size) append(pieces[i].sourceText)
                    }
                }
                check(candidate)?.let { return it }
            }
            pos += step
        }
    } finally {
        marked.forEach { moved[it] = false }
    }
    return null
}

private fun b2CheckCandidate(
    source: String,
    changed: String,
    expected: String,
    from: Int,
    to: Int,
    typed: String,
    stylesBefore: List<Set<Any>>,
    valueOf: ((String) -> NoteeShownValue)?,
    keepsKind: (String) -> Boolean,
    tried: MutableSet<String>,
    bracedSite: NoteeValueSite?,
    stylesMatch: (beforeIdx: Int, beforeStyles: Set<Any>, afterStyles: Set<Any>) -> Boolean,
): NoteeSourceEdit? {
    val candidate = if (bracedSite == null) changed else changed.withBracedValue(source, bracedSite) ?: return null
    if (!tried.add(candidate)) return null
    val after = parseNoteeInline(candidate, valueOf)
    if (after.text != expected) return null
    val stylesAfter = after.styleKinds()
    val shift = typed.length - (to - from)
    for (i in 0 until from) if (!stylesMatch(i, stylesBefore[i], stylesAfter[i])) return null
    for (i in to until stylesBefore.size) if (!stylesMatch(i, stylesBefore[i], stylesAfter[i + shift])) return null
    // keepsKind can update block-write state when true, so only call it once text and styles match
    if (!keepsKind(candidate)) return null
    return noteeChangeOf(source, candidate)
}

// Inline code and links are left out of B2: a dropped or shifted backtick/link mark is outside this round
private fun b2StyleKind(source: String, style: IntArray): Any? {
    val openFrom = style[0]
    val openTo = style[1]
    return when (source[openFrom]) {
        '*' -> if (openTo - openFrom == 2) NoteeSpan.Bold::class else NoteeSpan.Italic::class
        '~' -> NoteeSpan.Strike::class
        ':' -> when (source.substring(openFrom + 1, openTo - 1)) {
            "red" -> NoteeColor.Red
            "green" -> NoteeColor.Green
            "blue" -> NoteeColor.Blue
            "hl" -> NoteeSpan.Highlight::class
            "u" -> NoteeSpan.Underline::class
            else -> null
        }
        else -> null
    }
}
