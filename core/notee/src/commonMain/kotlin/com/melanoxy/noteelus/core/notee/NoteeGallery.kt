package com.melanoxy.noteelus.core.notee

import kotlin.math.roundToInt

// The writes of a gallery's pictures (docs/design/pane-pictures.md): one added beside another, one
// taken out of it or deleted, one alone joining it. Each gives the whole note once changed, which
// the pane writes as its one smallest edit, so one step of Annuler. Each picture's embed moves whole,
// its {…} with it. The gallery's w and align stay the gallery's: on whichever picture comes first,
// and never on a picture that leaves it. spans are where each picture's embed starts and ends in
// the note, in the gallery's order. null when a span does not read as one embed

// Pictures added after the one at index, on its own line: " ![a](a.png) ![b](b.png)"
fun noteeGalleryWithAdded(note: String, spans: List<IntRange>, index: Int, embeds: List<String>): String? {
    if (embeds.isEmpty() || !readsAsEmbeds(note, spans) || index !in spans.indices) return null
    val at = spans[index].last + 1
    return note.substring(0, at) + embeds.joinToString("") { " $it" } + note.substring(at)
}

// The gallery without the picture at index: its embed goes, and its line when it is alone on it.
// A first picture that goes leaves the gallery's w and align to the next one
fun noteeGalleryWithout(note: String, spans: List<IntRange>, index: Int): String? =
    removal(note, spans, index)?.text

// The picture at index taken out of the gallery, alone right under it, or right above it when
// above: a blank line between them, so that it never joins the gallery again
fun noteeGalleryWithTakenOut(note: String, spans: List<IntRange>, index: Int, above: Boolean): String? {
    if (spans.size < 2) return null
    val embed = withoutGalleryKeys(note.substring(spans[index])) ?: return null
    val rewrite = removal(note, spans, index) ?: return null
    val nl = noteeLineEndOf(note)
    if (above) {
        val at = rewrite.map(lineStartOf(note, spans.first().first))
        val head = if (at > 0 && !isBlankLineEndingAt(rewrite.text, at)) nl else ""
        rewrite.insert(at, head + embed + nl + nl)
    } else {
        val at = rewrite.map(lineEndOf(note, spans.last().last + 1))
        val tail = if (at < rewrite.text.length && !isBlankLineStartingAfter(rewrite.text, at)) nl else ""
        rewrite.insert(at, nl + nl + embed + tail)
    }
    return rewrite.text
}

// The picture alone at picture, its line out of the note, joining the gallery at rank at: before
// the picture at that rank, on its line, or after the last one. It takes the gallery's w and
// align when it comes first; its own leave with it
fun noteeGalleryWithJoined(note: String, picture: IntRange, spans: List<IntRange>, at: Int): String? {
    if (!readsAsEmbeds(note, spans + listOf(picture)) || at !in 0..spans.size) return null
    if (spans.any { it.first <= picture.last && picture.first <= it.last }) return null
    val joining = withoutGalleryKeys(note.substring(picture)) ?: return null
    val rewrite = Rewrite(note)
    when (at) {
        0 -> {
            val first = note.substring(spans[0])
            val firstWithout = withoutGalleryKeys(first) ?: return null
            val lead = withGalleryKeysOf(first, joining) ?: return null
            rewrite.replace(spans[0].first, spans[0].last + 1, "$lead $firstWithout")
        }
        spans.size -> rewrite.replace(spans.last().last + 1, spans.last().last + 1, " $joining")
        else -> rewrite.replace(spans[at].first, spans[at].first, "$joining ")
    }
    // A picture that is a block of its own leaves as a moved block does (4.2): the larger of the
    // gaps around it stays between its neighbours
    val out = noteeBlockTakenOutEdit(note, lineStartOf(note, picture.first) until lineEndOf(note, picture.first))
        ?: embedRemovalOf(note, picture, alone = true) ?: return null
    rewrite.replace(out.start, out.end, out.text)
    return rewrite.text
}

// Pictures not in the note yet, as files dropped on the gallery, joining it at rank at as a picture
// alone does: before the picture at that rank, on its line, or after the last one. The first of them
// takes the gallery's w and align when they come first
fun noteeGalleryWithInserted(note: String, spans: List<IntRange>, at: Int, embeds: List<String>): String? {
    if (embeds.isEmpty() || !readsAsEmbeds(note, spans) || at !in 0..spans.size) return null
    return when (at) {
        0 -> {
            val first = note.substring(spans[0])
            val firstWithout = withoutGalleryKeys(first) ?: return null
            val lead = withGalleryKeysOf(first, embeds.first()) ?: return null
            val joined = (listOf(lead) + embeds.drop(1) + firstWithout).joinToString(" ")
            note.replaceRange(spans[0].first, spans[0].last + 1, joined)
        }
        spans.size -> note.replaceRange(spans.last().last + 1, spans.last().last + 1, embeds.joinToString("") { " $it" })
        else -> note.replaceRange(spans[at].first, spans[at].first, embeds.joinToString("") { "$it " })
    }
}

// Where the block that holds the gallery ends, its last line end left out: what joins no gallery
// goes under it. The end of the gallery's last line when no block of the note holds it
fun noteeGalleryBlockEnd(note: String, spans: List<IntRange>): Int {
    val last = spans.lastOrNull() ?: return note.length
    fun holding(blocks: List<NoteeBlock>): NoteeBlock? = blocks.firstNotNullOfOrNull { block ->
        when {
            block is NoteeBlock.Blank || last.first < block.start || last.first >= block.end -> null
            block is NoteeBlock.Container -> holding(block.blocks)
            else -> block
        }
    }
    return holding(parseNoteeBlocks(note))?.end ?: lineEndOf(note, last.last + 1)
}

// The value a framing writes for the part of a picture that shows in its tile, in tenths of a
// percent, as 12.5,0,62.5,100: its edges are rounded, not its sides, so that it never reads past 100
fun noteeTileCropValue(crop: NoteePictureCrop): String {
    fun tenths(share: Float) = (share * 1000).roundToInt().coerceIn(0, 1000)
    val left = tenths(crop.left).coerceAtMost(999)
    val top = tenths(crop.top).coerceAtMost(999)
    val right = tenths(crop.left + crop.width).coerceAtLeast(left + 1)
    val bottom = tenths(crop.top + crop.height).coerceAtLeast(top + 1)
    fun text(value: Int) = if (value % 10 == 0) "${value / 10}" else "${value / 10}.${value % 10}"
    return listOf(left, top, right - left, bottom - top).joinToString(",", transform = ::text)
}

// The smallest edit that makes before into after: what lies between what they start and end with
fun noteeEditBetween(before: String, after: String): NoteeEdit? {
    if (before == after) return null
    var start = 0
    while (start < before.length && start < after.length && before[start] == after[start]) start++
    var end = 0
    while (end < before.length - start && end < after.length - start && before[before.length - 1 - end] == after[after.length - 1 - end]) end++
    return NoteeEdit(start, before.length - end, after.substring(start, after.length - end))
}

// ---- WHAT THEY SHARE ----

// The note with edits given in its first offsets, each placed where the earlier ones moved it
private class Rewrite(val original: String) {
    var text = original
        private set
    private val done = mutableListOf<NoteeEdit>() // in the offsets of the text each was made on

    // An offset of the first note in the text now: after an edit that ends before it or at it, moved
    // by what the edit added; inside one, at its start
    fun map(offset: Int): Int = done.fold(offset) { at, edit ->
        when {
            at >= edit.end -> at + edit.text.length - (edit.end - edit.start)
            at > edit.start -> edit.start
            else -> at
        }
    }

    fun replace(start: Int, end: Int, with: String) {
        val from = map(start)
        val to = map(end).coerceAtLeast(from)
        text = text.substring(0, from) + with + text.substring(to)
        done += NoteeEdit(from, to, with)
    }

    // At an offset of the text now
    fun insert(at: Int, with: String) {
        text = text.substring(0, at) + with + text.substring(at)
        done += NoteeEdit(at, at, with)
    }
}

// The gallery without the picture at index, as a rewrite, the next picture taking w and align when
// it was the first
private fun removal(note: String, spans: List<IntRange>, index: Int): Rewrite? {
    if (!readsAsEmbeds(note, spans) || index !in spans.indices) return null
    val rewrite = Rewrite(note)
    if (index == 0 && spans.size > 1) {
        val next = note.substring(spans[1])
        val lead = withGalleryKeysOf(note.substring(spans[0]), withoutGalleryKeys(next) ?: return null) ?: return null
        if (lead != next) rewrite.replace(spans[1].first, spans[1].last + 1, lead)
    }
    val out = embedRemovalOf(note, spans[index], alone = spans.size == 1) ?: return null
    rewrite.replace(out.start, out.end, out.text)
    return rewrite
}

// The edit that takes the embed at span out of the note: with the spaces up to the next embed when
// its line holds others, else its whole line. A line between two others of a paragraph goes with its
// line end, so that they stay one paragraph; a line alone goes as Supprimer takes a line out
private fun embedRemovalOf(note: String, span: IntRange, alone: Boolean): NoteeEdit? {
    val lineStart = lineStartOf(note, span.first)
    val lineEnd = lineEndOf(note, span.first)
    val line = note.substring(lineStart, lineEnd)
    val embeds = noteeEmbedSpansOf(line) ?: return null
    val index = embeds.indexOfFirst { it.start == span.first - lineStart }
    if (index < 0) return null
    noteeEmbedRemovedEdit(line, index)?.let { return NoteeEdit(lineStart + it.start, lineStart + it.end, it.text) }
    val hasAbove = lineStart > noteeFirstLineStart(note) && !isBlankLineEndingAt(note, lineStart)
    val hasBelow = lineEnd < note.length && !isBlankLineStartingAfter(note, lineEnd)
    return when {
        hasAbove && hasBelow -> NoteeEdit(lineStart, nextLineStart(note, lineEnd), "")
        // The other pictures of the gallery are on the lines above: the line end before it goes
        !alone && hasAbove -> NoteeEdit(lineStart - lineEndLengthBefore(note, lineStart), lineEnd, "")
        !alone && hasBelow -> NoteeEdit(lineStart, nextLineStart(note, lineEnd), "")
        else -> noteeLineRemoved(note, lineStart, lineEnd)
    }
}

// Whether each span is one embed and nothing else
private fun readsAsEmbeds(note: String, spans: List<IntRange>): Boolean = spans.isNotEmpty() && spans.all { span ->
    span.first >= 0 && span.last < note.length && span.first <= span.last &&
        readNoteeEmbeds(note.substring(span))?.size == 1 && noteeEmbedSpansOf(note.substring(span))?.single()?.end == span.last - span.first + 1
}

// The embed with w and align taken out of its {…}, the rest as typed
private fun withoutGalleryKeys(embed: String): String? {
    var text = embed
    for (key in GALLERY_KEYS) {
        val removal = noteePictureKeyRemoval(text, 0, key) ?: continue
        text = text.withNoteeEdits(listOf(removal))
    }
    return text.takeIf { readNoteeEmbeds(it)?.size == 1 }
}

// The embed with the w and align of first written into its {…}
private fun withGalleryKeysOf(first: String, embed: String): String? {
    val group = readNoteeEmbeds(first)?.singleOrNull()?.attributes?.let(::readNoteeAttributeGroup)
    var text = embed
    for (key in GALLERY_KEYS) {
        val value = group?.attributes?.firstOrNull { it.name.equals(key, ignoreCase = true) }?.value?.typed ?: continue
        val edit = noteePictureKeyEdit(text, 0, key, value) ?: return null
        text = text.withNoteeEdits(listOf(edit))
    }
    return text
}

private val GALLERY_KEYS = listOf(NOTEE_PICTURE_WIDTH, NOTEE_PICTURE_ALIGN, NOTEE_PICTURE_RATIO)

private fun lineStartOf(note: String, at: Int): Int {
    var start = at
    while (start > 0 && note[start - 1] != '\n' && note[start - 1] != '\r') start--
    return start
}

private fun lineEndOf(note: String, at: Int): Int {
    var end = at
    while (!isNoteeLineEnd(note, end)) end++
    return end
}

private fun nextLineStart(note: String, lineEnd: Int) = lineEnd + if (note.startsWith("\r\n", lineEnd)) 2 else 1

private fun lineEndLengthBefore(note: String, lineStart: Int) = if (lineStart >= 2 && note.startsWith("\r\n", lineStart - 2)) 2 else 1

// Whether the line that ends just before lineStart, its line end left out, is blank
private fun isBlankLineEndingAt(note: String, lineStart: Int): Boolean {
    val end = lineStart - lineEndLengthBefore(note, lineStart)
    if (end < 0) return true
    val start = lineStartOf(note, end)
    return (start until end).all { note[it].isNoteeSpace() }
}

// Whether the line after the one that ends at lineEnd is blank
private fun isBlankLineStartingAfter(note: String, lineEnd: Int): Boolean {
    var at = nextLineStart(note, lineEnd)
    while (at < note.length && !isNoteeLineEnd(note, at)) {
        if (!note[at].isNoteeSpace()) return false
        at++
    }
    return true
}
