package com.melanoxy.noteelus.core.notee

// Where each character of a shown text comes from in the text read, as parseNoteeInlineWithMap gives
// it. A copied character comes from one character of the text, or from a \ and the mark after it. An
// atomic group is what the app writes in place of a whole range: a value, a chip, the → of ->, or the
// label of a directive Notee 1 does not know. Each of its characters has the range of the whole group
class NoteeShownMap internal constructor() {

    // Where the line being read starts in the text: the reader gives offsets in its line
    internal var lineStart = 0

    private var starts = IntArray(16)
    private var ends = IntArray(16)
    private var atomics = BooleanArray(16)

    // How many characters are shown
    var size = 0
        private set

    // The marks of each style that a delete can leave empty, as offsets in the text read: where its
    // opening mark starts and ends, then its closing one
    internal val styles = ArrayList<IntArray>()

    // Source end offset (past `](url){...}`) for each bracketed link indexed by its end in shown text
    private val linkEnds = HashMap<Int, Int>()

    fun sourceStart(index: Int): Int = starts[index]

    fun sourceEnd(index: Int): Int = ends[index]

    fun isAtomic(index: Int): Boolean = atomics[index]

    fun linkEndAt(shownOffset: Int): Int? = linkEnds[shownOffset]

    // Whether a caret at this offset of the shown text would sit inside an atomic group, which the
    // caret steps over as one character
    fun isInsideAtomic(offset: Int): Boolean =
        offset in 1 until size && atomics[offset] && atomics[offset - 1] && starts[offset] == starts[offset - 1]

    internal fun copied(from: Int, to: Int) = set(size, from, to, isAtomic = false)

    // The shown characters from shownFrom until shownTo are one group, written in place of from until to
    internal fun atomic(from: Int, to: Int, shownFrom: Int, shownTo: Int) {
        for (index in shownFrom until shownTo) set(index, from, to, isAtomic = true)
    }

    internal fun style(openFrom: Int, openTo: Int, closeFrom: Int, closeTo: Int) {
        styles += intArrayOf(lineStart + openFrom, lineStart + openTo, lineStart + closeFrom, lineStart + closeTo)
    }

    internal fun linkEnd(shownEnd: Int, closeTo: Int) {
        linkEnds[shownEnd] = lineStart + closeTo
    }

    private fun set(index: Int, from: Int, to: Int, isAtomic: Boolean) {
        if (index >= starts.size) {
            val capacity = maxOf(index + 1, starts.size * 2)
            starts = starts.copyOf(capacity)
            ends = ends.copyOf(capacity)
            atomics = atomics.copyOf(capacity)
        }
        starts[index] = lineStart + from
        ends[index] = lineStart + to
        atomics[index] = isAtomic
        if (index >= size) size = index + 1
    }
}

// What a change of the shown text writes into the text read: from start until end is replaced by text
data class NoteeSourceEdit(val start: Int, val end: Int, val text: String)

// Whether a text reads as paragraphs only, with blank lines between them: what a paragraph must stay
// once the pane writes into it
fun readsAsNoteeParagraphs(source: String): Boolean =
    parseNoteeBlocks(source).all { it is NoteeBlock.Paragraph || it is NoteeBlock.Blank }

// What to write into the source of a block when its shown text has from until to replaced by typed,
// or null when nothing may be written. valueOf is the one the block is shown with, and keepsKind
// says whether the source once changed is still a block of the same kind (docs/design/pane-editable.md):
// 1. the source of the deleted characters goes, and so do the marks of a style left empty;
// 2. typed goes just after the source of the character before the caret, so it takes its style;
// 3. the source once changed must keep its kind and show what the person sees, else the typed
//    punctuation gets a \ and is checked again;
// 4. a caret inside a value, or a change that splits one, writes nothing
fun noteeSourceEditOf(
    source: String,
    from: Int,
    to: Int,
    typed: String,
    valueOf: ((String) -> NoteeShownValue)? = null,
    keepsKind: (String) -> Boolean = ::readsAsNoteeParagraphs,
): NoteeSourceEdit? = noteeSourceEditFor(
    source = source,
    from = from,
    to = to,
    typed = typed,
    valueOf = valueOf,
    keepsKind = keepsKind,
    tried = HashSet(),
    allowArrowRewrite = true,
    allowValueRewrite = true,
)

private fun noteeSourceEditFor(
    source: String,
    from: Int,
    to: Int,
    typed: String,
    valueOf: ((String) -> NoteeShownValue)?,
    keepsKind: (String) -> Boolean,
    tried: MutableSet<String>,
    allowArrowRewrite: Boolean,
    allowValueRewrite: Boolean,
    forcedBracedSite: NoteeValueSite? = null,
    allowTrailingPunctEscape: Boolean = true,
): NoteeSourceEdit? {
    val (inline, map) = parseNoteeInlineWithMap(source, valueOf)
    val shown = inline.text
    require(from in 0..to && to <= shown.length) { "$from until $to is not in a shown text of ${shown.length}" }
    if (map.isInsideAtomic(from) || map.isInsideAtomic(to) || shown.splitsACharacter(from) || shown.splitsACharacter(to)) return null

    val deleted = BooleanArray(source.length)
    for (index in from until to) for (at in map.sourceStart(index) until map.sourceEnd(index)) deleted[at] = true
    // The innermost first, so that a style around one left empty is left empty too
    map.styles.sortedBy { it[2] - it[1] }.forEach { (openFrom, openTo, closeFrom, closeTo) ->
        if (closeFrom > openTo && (openTo until closeFrom).all { deleted[it] }) {
            for (at in openFrom until openTo) deleted[at] = true
            for (at in closeFrom until closeTo) deleted[at] = true
        }
    }

    val insertAt = when {
        from == to && typed.isNotEmpty() && map.linkEndAt(from) != null ->
            maxOf(if (from > 0) map.sourceEnd(from - 1) else 0, map.linkEndAt(from)!!)
        from > 0 -> map.sourceEnd(from - 1)
        to < shown.length -> map.sourceStart(to)
        else -> 0
    }
    val firstDeleted = deleted.indexOfFirst { it }
    val start = if (firstDeleted < 0) insertAt else minOf(insertAt, firstDeleted)
    val end = if (firstDeleted < 0) insertAt else maxOf(insertAt, deleted.indexOfLast { it } + 1)
    val expected = shown.substring(0, from) + typed + shown.substring(to)
    val stylesBefore = inline.styleKinds()

    // The same text can come with other styles: a typed [ can pair with the ] that closed a style.
    // spacesMayChange: the spaces right before and after what was typed may lose a style, where a
    // line end takes them out of its marks and a space shows the same
    fun isWhatIsSeen(changed: String, spacesMayChange: Boolean): Boolean {
        val after = parseNoteeInline(changed, valueOf)
        if (after.text != expected) return false
        val stylesAfter = after.styleKinds()
        val shift = typed.length - (to - from)
        var keptUntil = from
        var keptFrom = to
        if (spacesMayChange) {
            while (keptUntil > 0 && shown[keptUntil - 1].isNoteeSpace()) keptUntil--
            while (keptFrom < shown.length && shown[keptFrom].isNoteeSpace()) keptFrom++
        }
        val stylesKept = (0 until keptUntil).all { stylesBefore[it] == stylesAfter[it] } &&
            (keptFrom until shown.length).all { stylesBefore[it] == stylesAfter[it + shift] }
        // Call keepsKind last because callers like noteePaneTextEditOf cache the block when it returns true
        return stylesKept && keepsKind(changed)
    }

    val escaped = if (typed.none { it in ASCII_PUNCTUATION }) null else buildString { typed.forEach { if (it in ASCII_PUNCTUATION) append('\\'); append(it) } }

    fun runPasses(bracedSite: NoteeValueSite?): NoteeSourceEdit? {
        fun accept(
            changed: String,
            spacesMayChange: Boolean,
            directEdit: (() -> NoteeSourceEdit)? = null,
        ): NoteeSourceEdit? {
            val candidate = if (bracedSite == null) {
                changed
            } else {
                changed.withBracedValue(source, bracedSite) ?: return null
            }
            if (!tried.add(candidate) || !isWhatIsSeen(candidate, spacesMayChange)) return null
            return if (bracedSite == null && directEdit != null) directEdit() else noteeChangeOf(source, candidate)
        }

        fun rawEdit(text: String, place: Int = insertAt): Triple<Int, Int, String> {
            val editStart = minOf(start, place)
            val editEnd = maxOf(end, place)
            val replacement = buildString {
                for (at in editStart until editEnd) {
                    if (at == place) append(text)
                    if (!deleted[at]) append(source[at])
                }
                if (place == editEnd) append(text)
            }
            return Triple(editStart, editEnd, replacement)
        }

        fun editWith(text: String, place: Int = insertAt): NoteeSourceEdit? {
            val (editStart, editEnd, replacement) = rawEdit(text, place)
            val changed = source.substring(0, editStart) + replacement + source.substring(editEnd)
            return accept(changed, spacesMayChange = false) { NoteeSourceEdit(editStart, editEnd, replacement) }
        }

        val prefersOuterOnSpace = from == to && from > 0 &&
            typed.isNotEmpty() && typed.all { it.isNoteeSpace() } &&
            map.styles.any { (openFrom, _, closeFrom, closeTo) ->
                closeFrom == insertAt && !deleted[openFrom] && !deleted[closeFrom] &&
                    (from >= shown.length || map.sourceStart(from) >= closeTo)
            }
        if (prefersOuterOnSpace) {
            b1StylePlaceEdit(source, map.styles, deleted, insertAt, typed, escaped) { text, place -> editWith(text, place) }
                ?.let { return it }
        }
        editWith(typed)?.let { return it }
        escaped?.let { editWith(it) }?.let { return it }
        if (typed.none { it == '\n' || it == '\r' }) {
            b1StylePlaceEdit(source, map.styles, deleted, insertAt, typed, escaped) { text, place -> editWith(text, place) }
                ?.let { return it }
            b2StyleMoveOrDropEdit(
                source = source,
                shown = shown,
                map = map,
                deleted = deleted,
                insertAt = insertAt,
                start = start,
                end = end,
                from = from,
                to = to,
                typed = typed,
                expected = expected,
                stylesBefore = stylesBefore,
                valueOf = valueOf,
                keepsKind = keepsKind,
                tried = tried,
                bracedSite = bracedSite,
            )?.let { return it }
            inlineCodeBacktickRewriteEdit(
                source = source,
                shown = shown,
                map = map,
                from = from,
                to = to,
                typed = typed,
                acceptCandidate = { changed, openFrom, closeTo, replacement ->
                    accept(changed, spacesMayChange = false) { NoteeSourceEdit(openFrom, closeTo, replacement) }
                },
            )?.let { return it }
        } else {
            // A line reads its marks alone: a line end typed inside a style, at its end, or before a line
            // that would read as a block, is written where a line can end, Enter being a line wherever it is
            val linePlaces = b1StylePlaces(source, map.styles, deleted, insertAt).ifEmpty { listOf(insertAt) }
            val hasFirstPart = typed[0] != '\n' && typed[0] != '\r'
            for (linePlace in linePlaces) {
                // Keep any prefix before the first line end at insertAt first so its style matches the
                // character before the caret before moving inside an opening mark
                val firstPlaces = if (hasFirstPart && insertAt < linePlace) listOf(insertAt, linePlace) else listOf(linePlace)
                for (firstPlace in firstPlaces) for (text in listOfNotNull(typed, escaped)) for (spacesOut in listOf(false, true)) for (escapesLines in listOf(false, true)) {
                    val changed = withLineEndsOutOfTheMarks(source, deleted, firstPlace, linePlace, text, map.styles, spacesOut, escapesLines)
                    if (changed != null) accept(changed, spacesMayChange = spacesOut)?.let { return it }
                }
            }
        }

        if (allowArrowRewrite) {
            for (literalSource in arrowLiteralCandidateSources(source, shown.length, map, from, to)) {
                val check = parseNoteeInline(literalSource, valueOf)
                if (check.text == shown && check.styleKinds() == stylesBefore) {
                    noteeSourceEditFor(
                        source = literalSource,
                        from = from,
                        to = to,
                        typed = typed,
                        valueOf = valueOf,
                        keepsKind = keepsKind,
                        tried = tried,
                        allowArrowRewrite = false,
                        allowValueRewrite = false,
                        forcedBracedSite = bracedSite,
                        allowTrailingPunctEscape = false,
                    )?.let { edit ->
                        return noteeChangeOf(source, literalSource.replaceRange(edit.start, edit.end, edit.text))
                    }
                }
            }
        }
        if (allowTrailingPunctEscape) {
            // Escape up to three punctuation characters right after the edit so they stay literal.
            // The typed text as it is, then, for a typed \, escaped itself: a \ before an escaped mark needs its own \
            for (text in listOfNotNull(typed, escaped.takeIf { typed.endsWith('\\') })) {
                val (editStart, editEnd, replacement) = rawEdit(text)
                val prefix = source.substring(0, editStart) + replacement
                val escapedTail = StringBuilder()
                var tailAt = editEnd
                var steps = 0
                while (steps < 3 && tailAt < source.length && source[tailAt] in ASCII_PUNCTUATION) {
                    escapedTail.append('\\').append(source[tailAt])
                    tailAt++
                    steps++
                    accept(prefix + escapedTail + source.substring(tailAt), spacesMayChange = false)?.let { return it }
                }
            }
        }
        return null
    }

    if (forcedBracedSite != null) return runPasses(forcedBracedSite)
    runPasses(null)?.let { return it }
    if (allowValueRewrite) {
        // Brace the adjacent value after building each candidate, so later marks are judged on the edited text
        valueBracedSite(source, deleted, start)?.let { site ->
            runPasses(site)?.let { return it }
        }
    }

    return null
}

// The source once text that holds line ends is written at insertAt, the deleted characters gone. A
// line reads its marks alone, so each line end goes where a line can end: a style it falls in is
// closed before it and opened again after it, the innermost closed first; a style the caret is at the
// end of closes before the first line end, and what is typed after it is out of it; one the caret is
// at the start of opens after the last line end. spacesOut: the spaces next to a line end go out of
// the marks, as * and ~~ need, which a space never closes or opens. escapesLines: a mark of a block
// that would start a line after a line end gets a \, so that the line stays text. Null when a style
// the caret is in would hold nothing
private fun withLineEndsOutOfTheMarks(
    source: String,
    deleted: BooleanArray,
    firstPlace: Int,
    linePlace: Int,
    typed: String,
    styles: List<IntArray>,
    spacesOut: Boolean,
    escapesLines: Boolean,
): String? {
    // The typed text cut at its line ends, a \r\n being one
    val parts = ArrayList<String>()
    val lineEnds = ArrayList<String>()
    var partStart = 0
    var index = 0
    while (index < typed.length) {
        val char = typed[index]
        if (char != '\n' && char != '\r') {
            index++
            continue
        }
        parts += typed.substring(partStart, index)
        val length = if (char == '\r' && typed.getOrNull(index + 1) == '\n') 2 else 1
        lineEnds += typed.substring(index, index + length)
        index += length
        partStart = index
    }
    parts += typed.substring(partStart)
    if (lineEnds.isEmpty()) return null

    // The styles the caret is in, the outermost first: their marks are where they were, around it
    val around = styles.filter { (openFrom, openTo, closeFrom, _) -> openTo <= linePlace && linePlace <= closeFrom && !deleted[openFrom] && !deleted[closeFrom] }
        .sortedWith(compareBy({ it[0] }, { -it[3] }))
    fun isMarkAround(at: Int) = around.any { at in it[0] until it[1] || at in it[2] until it[3] }
    fun holdsText(from: Int, until: Int) = (from until until).any { !deleted[it] && !isMarkAround(it) }
    val hasBefore = BooleanArray(around.size) { holdsText(around[it][1], linePlace) || parts.first().isNotEmpty() && around[it][1] <= firstPlace }
    val hasAfter = BooleanArray(around.size) { holdsText(linePlace, around[it][2]) }
    if (around.indices.any { !hasBefore[it] && !hasAfter[it] }) return null
    val isOpen = hasBefore.copyOf()

    // The source once written, a piece at a time: a mark, a line end or a character. The marks that
    // open after a line end wait for the first character that is no space, with spacesOut
    val pieces = ArrayList<String>()
    val lineStarts = ArrayList<Int>()
    var waiting: List<String> = emptyList()
    fun isSpace(piece: String) = piece.length == 1 && piece[0].isNoteeSpace()
    fun add(piece: String, isText: Boolean) {
        if (waiting.isNotEmpty() && (!isText || !isSpace(piece))) {
            pieces += waiting
            waiting = emptyList()
        }
        pieces += piece
    }
    fun addFirstPart() {
        parts.first().forEach { add(it.toString(), isText = true) }
    }
    fun addLineEnds() {
        lineEnds.forEachIndexed { line, lineEnd ->
            // The spaces before it stay after the marks that close
            var spaces = 0
            if (spacesOut) while (spaces < pieces.size && isSpace(pieces[pieces.size - 1 - spaces])) spaces++
            val spacesBefore = pieces.subList(pieces.size - spaces, pieces.size).toList()
            repeat(spaces) { pieces.removeAt(pieces.lastIndex) }
            for (style in around.indices.reversed()) if (isOpen[style]) {
                pieces += source.substring(around[style][2], around[style][3])
                isOpen[style] = false
            }
            pieces += spacesBefore
            pieces += lineEnd
            lineStarts += pieces.size
            // A style opens again for what follows in it: text typed on this line, or its own
            val next = parts[line + 1]
            val opens = around.indices.filter { hasAfter[it] && (line == lineEnds.lastIndex || next.any { char -> !char.isNoteeSpace() }) }
            opens.forEach { isOpen[it] = true }
            val marks = opens.map { source.substring(around[it][0], around[it][1]) }
            if (spacesOut) waiting = marks else pieces += marks
            next.forEach { add(it.toString(), isText = true) }
        }
    }

    var at = 0
    while (true) {
        if (at == firstPlace) addFirstPart()
        if (at == linePlace) addLineEnds()
        if (at >= source.length) break
        val opening = around.indexOfFirst { it[0] == at }
        val closing = around.indexOfFirst { it[2] == at }
        when {
            opening >= 0 -> {
                if (hasBefore[opening]) add(source.substring(at, around[opening][1]), isText = false)
                at = around[opening][1]
            }
            closing >= 0 -> {
                if (hasAfter[closing]) add(source.substring(at, around[closing][3]), isText = false)
                at = around[closing][3]
            }
            deleted[at] -> at++
            else -> {
                add(source[at].toString(), isText = true)
                at++
            }
        }
    }
    pieces += waiting

    if (!escapesLines) return pieces.joinToString("")
    // A \ before the mark of a block at the start of each line typed: # - > | ` and the like, or the
    // . or ) after the number of an item
    val escapes = HashSet<Int>()
    for (start in lineStarts) {
        var piece = start
        var spaces = 0
        while (piece < pieces.size && isSpace(pieces[piece]) && spaces < 3) { piece++; spaces++ }
        val first = pieces.getOrNull(piece)?.singleOrNull() ?: continue
        if (first in ASCII_PUNCTUATION) escapes += piece
        else if (first in '0'..'9') {
            while (pieces.getOrNull(piece)?.singleOrNull()?.let { it in '0'..'9' } == true) piece++
            if (pieces.getOrNull(piece)?.singleOrNull()?.let { it == '.' || it == ')' } == true) escapes += piece
        }
    }
    if (escapes.isEmpty()) return null
    return buildString { pieces.forEachIndexed { piece, text -> if (piece in escapes) append('\\'); append(text) } }
}

// Whether an offset falls inside one character: between the two halves of one outside the BMP, or
// between the \r and the \n of a line end, where typing would add a line
private fun String.splitsACharacter(offset: Int) = offset in 1 until length &&
    (this[offset - 1].isHighSurrogate() && this[offset].isLowSurrogate() || this[offset - 1] == '\r' && this[offset] == '\n')

// The styles over each shown character. A link's is left out, since typing into a bare address
// changes where it ends
internal fun NoteeInline.styleKinds(): List<Set<Any>> {
    val kinds = List(text.length) { mutableSetOf<Any>() }
    spans.forEach { span ->
        val kind: Any = when (span) {
            is NoteeSpan.Link -> return@forEach
            is NoteeSpan.Colored -> span.color
            is NoteeSpan.UnknownDirective -> "directive ${span.name}"
            is NoteeSpan.Value -> if (span.isChip) "chip" else "value"
            else -> span::class
        }
        for (index in span.start until span.end) kinds[index] += kind
    }
    return kinds
}
