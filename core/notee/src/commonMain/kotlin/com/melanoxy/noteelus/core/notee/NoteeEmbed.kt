package com.melanoxy.noteelus.core.notee

// One ![légende](nom.ext) of a line: the alt text without its escapes, the destination as typed, and
// the {attributes} that follow it as typed, null when none do. A picture reads its size, alignment,
// crop and rotation in them (4.14); a sound and a file keep them and ignore them. start and end are
// where the embed is in its line, its {…} in
data class NoteeEmbed(
    val alt: String,
    val dest: String,
    val attributes: String?,
    val start: Int = 0,
    val end: Int = 0,
) {
    // What the {…} says of the picture, read once
    val look: NoteePictureLook = noteePictureLookOf(attributes)
}

// The embeds of a line made only of embeds and spaces, in order, or null when the line holds anything
// else. A {…} after an embed that does not read as attributes is text, so it makes the line text.
// Plain loops: a line of any length is read in a time that grows with its length
fun readNoteeEmbeds(line: String): List<NoteeEmbed>? = noteeEmbedSpansOf(line)?.map { it.embed }

// Where one embed of a line is: from start until end, its alt text as typed from altStart until altEnd
data class NoteeEmbedSpan(val embed: NoteeEmbed, val start: Int, val end: Int, val altStart: Int, val altEnd: Int)

// The embeds of a line made only of embeds and spaces with where each is, or null as readNoteeEmbeds
fun noteeEmbedSpansOf(line: String): List<NoteeEmbedSpan>? {
    val embeds = mutableListOf<NoteeEmbedSpan>()
    var at = 0
    while (true) {
        while (at < line.length && line[at].isNoteeSpace()) at++
        if (at == line.length) break
        val (embed, end) = readNoteeEmbed(line, at) ?: return null
        embeds += NoteeEmbedSpan(embed, at, end, at + 2, line.indexOfAltEnd(at + 2))
        at = end
    }
    return embeds.takeIf { it.isNotEmpty() }
}

// Where the alt text that starts at start ends: at the first ] that no \ escapes
private fun String.indexOfAltEnd(start: Int): Int {
    var at = start
    while (at < length && this[at] != ']') {
        if (this[at] == '\\' && at + 1 < length && this[at + 1] in ASCII_PUNCTUATION) at++
        at++
    }
    return at
}

// The alt text written so that it reads back as typed: a \ and the [ ] that would end or break it get a \
fun noteeEscapedAlt(alt: String): String = alt.replace("\\", "\\\\").replace("[", "\\[").replace("]", "\\]")

// The line of embeds with the alt text of the one at index written as alt, or null when the line
// would then read otherwise than with that one alt changed
fun noteeEmbedAltEdit(line: String, index: Int, alt: String): NoteeEdit? {
    val spans = noteeEmbedSpansOf(line) ?: return null
    val span = spans.getOrNull(index) ?: return null
    val edit = NoteeEdit(span.altStart, span.altEnd, noteeEscapedAlt(alt))
    val after = readNoteeEmbeds(line.replaceRange(edit.start, edit.end, edit.text)) ?: return null
    val expected = spans.mapIndexed { at, it -> if (at == index) it.embed.copy(alt = alt) else it.embed }
    // Where each embed is moves with the alt text written
    fun placeless(embeds: List<NoteeEmbed>) = embeds.map { it.copy(start = 0, end = 0) }
    return edit.takeIf { placeless(after) == placeless(expected) && span.embed.alt != alt }
}

// The embed at index of a line of embeds taken out, with the spaces after it, or those before it
// when it is the last. Null when it is the only one: the whole line goes then
fun noteeEmbedRemovedEdit(line: String, index: Int): NoteeEdit? {
    val spans = noteeEmbedSpansOf(line) ?: return null
    val span = spans.getOrNull(index) ?: return null
    if (spans.size == 1) return null
    return if (index < spans.lastIndex) NoteeEdit(span.start, spans[index + 1].start, "")
    else NoteeEdit(spans[index - 1].end, span.end, "")
}

// Replaces an embed's destination (and optionally alt text) in place while keeping layout attributes
// such as size and align intact, optionally stripping stale poster timestamps when the video changed
fun noteeEmbedReplacedEdit(
    line: String,
    index: Int,
    newDest: String,
    newAlt: String? = null,
    stripPoster: Boolean = true,
    stripGeometry: Boolean = false,
): NoteeEdit? {
    val spans = noteeEmbedSpansOf(line) ?: return null
    val span = spans.getOrNull(index) ?: return null
    val targetAlt = newAlt ?: span.embed.alt
    val rawEmbed = line.substring(span.start, span.end)
    var working = rawEmbed
    if (span.embed.attributes != null) {
        val keysToStrip = buildList {
            if (stripPoster) add(NOTEE_VIDEO_POSTER)
            if (stripGeometry) {
                add(NOTEE_PICTURE_ROTATION)
                add(NOTEE_PICTURE_CROP)
            }
        }
        for (key in keysToStrip) {
            val edit = noteePictureKeyRemoval(working, 0, key)
            if (edit != null) {
                working = working.replaceRange(edit.start, edit.end, edit.text)
            }
        }
    }
    val keptAttrs = readNoteeEmbeds(working)?.singleOrNull()?.attributes
    val replacement = "![${noteeEscapedAlt(targetAlt)}]($newDest)${keptAttrs.orEmpty()}"
    if (replacement == rawEmbed) return null
    val after = readNoteeEmbeds(line.replaceRange(span.start, span.end, replacement)) ?: return null
    if (after.size != spans.size || after[index].dest != newDest || after[index].alt != targetAlt) return null
    return NoteeEdit(span.start, span.end, replacement)
}

// The embed that starts at start and where it ends, or null when none starts there
private fun readNoteeEmbed(line: String, start: Int): Pair<NoteeEmbed, Int>? {
    if (!line.startsWith("![", start)) return null

    // The alt text, up to the first ] that no \ escapes
    val alt = StringBuilder()
    var at = start + 2
    while (at < line.length && line[at] != ']') {
        if (line[at] == '\\' && at + 1 < line.length && line[at + 1] in ASCII_PUNCTUATION) at++
        alt.append(line[at])
        at++
    }
    if (line.getOrNull(at + 1) != '(' || at >= line.length) return null

    // The destination: no space, and its parentheses balance
    val destStart = at + 2
    var depth = 0
    at = destStart
    while (at < line.length && !(line[at] == ')' && depth == 0)) {
        if (line[at].isNoteeSpace()) return null
        if (line[at] == '(') depth++
        if (line[at] == ')') depth--
        at++
    }
    if (at >= line.length || at == destStart) return null
    val dest = line.substring(destStart, at)
    at++

    if (line.getOrNull(at) != '{') return NoteeEmbed(alt.toString(), dest, null, start, at) to at
    val close = attributesCloser(line, at) ?: return null
    return NoteeEmbed(alt.toString(), dest, line.substring(at, close + 1), start, close + 1) to close + 1
}

// Where the } that closes the attributes opened at open is, a } inside a string closing nothing. null
// when they never close or do not read as attributes
private fun attributesCloser(line: String, open: Int): Int? {
    var at = open + 1
    while (at < line.length && line[at] != '}') {
        at = if (line[at] in NOTEE_OPENING_QUOTES) readNoteeString(line, at)?.second ?: return null else at + 1
    }
    return at.takeIf { it < line.length && isNoteeAttributes(line, open, it + 1) }
}
