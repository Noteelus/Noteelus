package com.melanoxy.noteelus.notee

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

    fun sourceStart(index: Int): Int = starts[index]

    fun sourceEnd(index: Int): Int = ends[index]

    fun isAtomic(index: Int): Boolean = atomics[index]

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
): NoteeSourceEdit? {
    val (inline, map) = parseNoteeInlineWithMap(source, valueOf)
    val shown = inline.text
    require(from in 0..to && to <= shown.length) { "$from until $to is not in a shown text of ${shown.length}" }
    if (map.isInsideAtomic(from) || map.isInsideAtomic(to) || shown.splitsAPair(from) || shown.splitsAPair(to)) return null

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
        from > 0 -> map.sourceEnd(from - 1)
        to < shown.length -> map.sourceStart(to)
        else -> 0
    }
    val firstDeleted = deleted.indexOfFirst { it }
    val start = if (firstDeleted < 0) insertAt else minOf(insertAt, firstDeleted)
    val end = if (firstDeleted < 0) insertAt else maxOf(insertAt, deleted.indexOfLast { it } + 1)
    val expected = shown.substring(0, from) + typed + shown.substring(to)

    fun editWith(text: String): NoteeSourceEdit? {
        val replacement = buildString {
            for (at in start until end) {
                if (at == insertAt) append(text)
                if (!deleted[at]) append(source[at])
            }
            if (insertAt == end) append(text)
        }
        val changed = source.substring(0, start) + replacement + source.substring(end)
        val isWhatIsSeen = keepsKind(changed) && parseNoteeInline(changed, valueOf).text == expected
        return if (isWhatIsSeen) NoteeSourceEdit(start, end, replacement) else null
    }

    return editWith(typed) ?: if (typed.none { it in ASCII_PUNCTUATION }) null else editWith(
        buildString { typed.forEach { if (it in ASCII_PUNCTUATION) append('\\'); append(it) } }
    )
}

// Whether an offset falls between the two halves of a character outside the BMP
private fun String.splitsAPair(offset: Int) = offset in 1 until length && this[offset - 1].isHighSurrogate() && this[offset].isLowSurrogate()
