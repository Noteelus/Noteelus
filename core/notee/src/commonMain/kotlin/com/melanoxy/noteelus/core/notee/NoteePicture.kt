package com.melanoxy.noteelus.core.notee

import kotlin.math.roundToInt

// What the {…} after a picture says of it (4.14): ![Reçu](a7e2….jpg){w=60% align=center crop=10,5,80,90 rot=90}.
// A key left out, or one that does not read, leaves the picture as it shows without it
data class NoteePictureLook(
    val width: Float? = null, // a share of the pane's width, 0.05 to 1
    val align: NoteePictureAlign? = null,
    val crop: NoteePictureCrop? = null, // the part that shows, of the picture once turned
    val rotation: Int = 0, // 0, 90, 180 or 270 degrees, clockwise, before the crop
    // A key not known, a value that does not read, a key written twice, or a #word or .word: kept in
    // the note, ignored, and said by the warning dot
    val hasIgnoredKeys: Boolean = false,
    // ratio=original: the file's own proportions, nothing cut. A gallery reads it on its first picture
    // and lays its pictures in rows of one height, each as wide as its proportions want
    val isOriginalRatio: Boolean = false,
    // poster=...: the timestamp (in milliseconds) of a video's preview frame; null uses the first frame
    val posterMillis: Long? = null,
) {
    // Whether a key changes how the picture shows: without one it shows as before Notee read them
    val isPlain get() = width == null && align == null && crop == null && rotation == 0 && !isOriginalRatio && posterMillis == null
}

enum class NoteePictureAlign { Left, Center, Right }

// The part of the picture that shows: its left, top, width and height, as shares of the whole
// picture, 0 to 1
data class NoteePictureCrop(val left: Float, val top: Float, val width: Float, val height: Float)

const val NOTEE_PICTURE_WIDTH = "w"
const val NOTEE_PICTURE_ALIGN = "align"
const val NOTEE_PICTURE_CROP = "crop"
const val NOTEE_PICTURE_ROTATION = "rot"
const val NOTEE_PICTURE_RATIO = "ratio"
// The one value ratio reads in this version: the file's own proportions
const val NOTEE_PICTURE_RATIO_ORIGINAL = "original"
const val NOTEE_VIDEO_POSTER = "poster"

private const val MAX_POSTER_MILLIS = 86_400_000L

// A percent, as 60 or 62.5: no sign, a point before the decimals
private val PERCENT = Regex("""\d{1,3}(\.\d+)?""")
private val POSTER_MS = Regex("""(\d+)ms""", RegexOption.IGNORE_CASE)
private val POSTER_SEC = Regex("""(\d+)(?:\.(\d{1,3}))?s?""", RegexOption.IGNORE_CASE)
private val POSTER_CLOCK = Regex("""(\d{1,2}):(\d{2})(?::(\d{2}))?(?:\.(\d{1,3}))?""")

// The look the {…} of an embed gives a picture: none when there is no {…}
fun noteePictureLookOf(group: String?): NoteePictureLook {
    if (group == null) return NoteePictureLook()
    val read = readNoteeAttributeGroup(group) ?: return NoteePictureLook(hasIgnoredKeys = true)
    var look = NoteePictureLook(hasIgnoredKeys = read.hasReservedWords)
    val seen = mutableSetOf<String>()
    read.attributes.forEach { attribute ->
        val key = attribute.name.lowercase()
        // The first of a key written twice is the one read
        val isFirst = seen.add(key)
        val text = attribute.value?.takeIf { it.kind == NoteeValueKind.Bare || it.kind == NoteeValueKind.Quoted }?.text
        val next = if (!isFirst || text == null) null else when (key) {
            NOTEE_PICTURE_WIDTH -> widthOf(text)?.let { look.copy(width = it) }
            NOTEE_PICTURE_ALIGN -> NoteePictureAlign.entries.firstOrNull { it.name.equals(text, ignoreCase = true) }?.let { look.copy(align = it) }
            NOTEE_PICTURE_CROP -> cropOf(text)?.let { look.copy(crop = it) }
            NOTEE_PICTURE_ROTATION -> text.takeIf { it in setOf("0", "90", "180", "270") }?.let { look.copy(rotation = it.toInt()) }
            NOTEE_PICTURE_RATIO -> text.takeIf { it.equals(NOTEE_PICTURE_RATIO_ORIGINAL, ignoreCase = true) }?.let { look.copy(isOriginalRatio = true) }
            else -> null
        }
        look = next ?: look.copy(hasIgnoredKeys = true)
    }
    return look
}

// The look the {…} of an embed gives a video: its width, side, and preview frame timestamp (poster=).
// A crop, a turn or a ratio, even one that reads, is kept and ignored, with the warning dot: a video always shows whole
fun noteeVideoLookOf(group: String?): NoteePictureLook {
    if (group == null) return NoteePictureLook()
    val read = readNoteeAttributeGroup(group) ?: return NoteePictureLook(hasIgnoredKeys = true)
    var look = NoteePictureLook(hasIgnoredKeys = read.hasReservedWords)
    val seen = mutableSetOf<String>()
    read.attributes.forEach { attribute ->
        val key = attribute.name.lowercase()
        val isFirst = seen.add(key)
        val text = attribute.value?.takeIf { it.kind == NoteeValueKind.Bare || it.kind == NoteeValueKind.Quoted }?.text
        val next = if (!isFirst || text == null) null else when (key) {
            NOTEE_PICTURE_WIDTH -> widthOf(text)?.let { look.copy(width = it) }
            NOTEE_PICTURE_ALIGN -> NoteePictureAlign.entries.firstOrNull { it.name.equals(text, ignoreCase = true) }?.let { look.copy(align = it) }
            NOTEE_VIDEO_POSTER -> videoPosterMillisOf(text)?.let { look.copy(posterMillis = it) }
            else -> null
        }
        look = next ?: look.copy(hasIgnoredKeys = true)
    }
    return look
}

// Parses a video poster timestamp: 12500ms, 12.5s, 12.5, 1:23, 1:23.450, 01:02:03.5
internal fun videoPosterMillisOf(text: String): Long? {
    val trimmed = text.trim()
    POSTER_MS.matchEntire(trimmed)?.let { match ->
        val ms = match.groupValues[1].toLongOrNull() ?: return null
        return ms.takeIf { it in 0L..MAX_POSTER_MILLIS }
    }
    POSTER_SEC.matchEntire(trimmed)?.let { match ->
        val secs = match.groupValues[1].toLongOrNull() ?: return null
        if (secs > MAX_POSTER_MILLIS / 1_000L) return null
        val frac = match.groupValues[2].padEnd(3, '0').toLongOrNull() ?: 0L
        val ms = secs * 1_000L + frac
        return ms.takeIf { it in 0L..MAX_POSTER_MILLIS }
    }
    POSTER_CLOCK.matchEntire(trimmed)?.let { match ->
        val g1 = match.groupValues[1].toLongOrNull() ?: return null
        val g2 = match.groupValues[2].toLongOrNull() ?: return null
        val g3Str = match.groupValues[3]
        val frac = match.groupValues[4].padEnd(3, '0').toLongOrNull() ?: 0L
        val totalSecs = if (g3Str.isEmpty()) {
            if (g2 >= 60L) return null
            g1 * 60L + g2
        } else {
            val g3 = g3Str.toLongOrNull() ?: return null
            if (g2 >= 60L || g3 >= 60L) return null
            g1 * 3_600L + g2 * 60L + g3
        }
        if (totalSecs > MAX_POSTER_MILLIS / 1_000L) return null
        val ms = totalSecs * 1_000L + frac
        return ms.takeIf { it in 0L..MAX_POSTER_MILLIS }
    }
    return null
}

// Formats a video poster timestamp in seconds (e.g. 12s, 12.5s). Returns null for <= 0ms (default frame)
fun noteeVideoPosterValue(millis: Long): String? {
    if (millis <= 0L) return null
    val whole = millis / 1_000L
    val frac = millis % 1_000L
    if (frac == 0L) return "${whole}s"
    val fracStr = frac.toString().padStart(3, '0').trimEnd('0')
    return "$whole.${fracStr}s"
}

// 60% or 60, from 5 to 100
private fun widthOf(text: String): Float? {
    val number = text.removeSuffix("%").takeIf { PERCENT.matches(it) }?.toFloatOrNull() ?: return null
    return (number / 100).takeIf { number in 5f..100f }
}

// left,top,width,height in percent, a part that is not empty and stays inside the picture
private fun cropOf(text: String): NoteePictureCrop? {
    val parts = text.split(',')
    if (parts.size != 4 || parts.any { !PERCENT.matches(it) }) return null
    val (left, top, width, height) = parts.map { it.toFloat() }
    val fits = width > 0 && height > 0 && left + width <= 100.0001f && top + height <= 100.0001f
    return if (fits) NoteePictureCrop(left / 100, top / 100, width / 100, height / 100) else null
}

// ---- WRITING ONE KEY ----
// The next lot's handles write through the pane writer what these give: the smallest edit of the
// text of a block, in its offsets, that changes only that key and keeps the others as typed

// The edit that writes key=value into the {…} of the picture whose ![ is at embedStart in text: over
// the value of the key when the group holds it, the first one when it is written twice; at the end
// of the group when it does not; a new group when the picture has none. null when no embed starts
// there
fun noteePictureKeyEdit(text: String, embedStart: Int, key: String, value: String): NoteeEdit? {
    val (embed, lineStart) = embedAt(text, embedStart) ?: return null
    val group = embed.attributes ?: return NoteeEdit(lineStart + embed.end, lineStart + embed.end, "{$key=$value}")
    val groupStart = lineStart + embed.end - group.length
    val read = readNoteeAttributeGroup(group) ?: return null
    val held = read.attributes.firstOrNull { it.name.equals(key, ignoreCase = true) }
    return when {
        held?.value != null -> NoteeEdit(groupStart + held.value.start, groupStart + held.value.end, value)
        // A flag, {w}: its name becomes the key and its value
        held != null -> NoteeEdit(groupStart + held.start, groupStart + held.start + held.name.length, "$key=$value")
        else -> {
            val last = read.attributes.lastOrNull()
            val after = last?.let { it.value?.end ?: (it.start + it.name.length) }
            val close = group.length - 1
            when {
                after != null -> NoteeEdit(groupStart + after, groupStart + after, " $key=$value")
                // Only a #word or a .word: after them, since one right after the { would be glued
                // to the new value and read as part of it
                read.hasReservedWords -> NoteeEdit(groupStart + close, groupStart + close, (if (group[close - 1].isNoteeSpace()) "" else " ") + "$key=$value")
                else -> NoteeEdit(groupStart + 1, groupStart + 1, "$key=$value")
            }
        }
    }
}

// The edit that takes the key out of the {…} of the picture, with the spaces before it, or the
// whole {…} when the key is all it holds. null when the picture does not hold the key
fun noteePictureKeyRemoval(text: String, embedStart: Int, key: String): NoteeEdit? {
    val (embed, lineStart) = embedAt(text, embedStart) ?: return null
    val group = embed.attributes ?: return null
    val groupStart = lineStart + embed.end - group.length
    val read = readNoteeAttributeGroup(group) ?: return null
    val held = read.attributes.firstOrNull { it.name.equals(key, ignoreCase = true) } ?: return null
    if (read.attributes.size == 1 && !read.hasReservedWords) return noteePictureReset(text, embedStart)
    var start = held.start
    var end = held.value?.end ?: (held.start + held.name.length)
    while (start > 1 && group[start - 1].isNoteeSpace()) start--
    // The first of the group takes the spaces after it instead, so that { stays where it was
    if (start == 1) while (end < group.length - 1 && group[end].isNoteeSpace()) end++
    return NoteeEdit(groupStart + start, groupStart + end, "")
}

// Réinitialiser: the edit that takes the whole {…} after the picture away, the picture as it was
// added. null when it has none
fun noteePictureReset(text: String, embedStart: Int): NoteeEdit? {
    val (embed, lineStart) = embedAt(text, embedStart) ?: return null
    val group = embed.attributes ?: return null
    return NoteeEdit(lineStart + embed.end - group.length, lineStart + embed.end, "")
}

// A gallery put in a new order: the edits that move the picture at from to the rank to, its embed
// whole with its {…}, its crop and turn with it. w, align and ratio are the gallery's, read on its
// first picture (4.14): they stay on whichever picture comes first. spans are where each picture's embed
// starts and ends in text, in the gallery's order. null when nothing moves or a span does not read
fun noteeGalleryOrderEdits(text: String, spans: List<Pair<Int, Int>>, from: Int, to: Int): List<NoteeEdit>? {
    if (from == to || from !in spans.indices || to !in spans.indices) return null
    val embeds = spans.map { (start, end) -> text.substring(start, end) }
    if (embeds.any { readNoteeEmbeds(it)?.size != 1 }) return null
    val order = spans.indices.toMutableList().apply { add(to, removeAt(from)) }
    val moved = order.map { embeds[it] }.toMutableList()
    if (order[0] != 0) {
        val oldFirst = order.indexOf(0)
        for (key in listOf(NOTEE_PICTURE_WIDTH, NOTEE_PICTURE_ALIGN, NOTEE_PICTURE_RATIO)) {
            val group = readNoteeEmbeds(embeds[0])?.single()?.attributes?.let(::readNoteeAttributeGroup) ?: break
            val value = group.attributes.firstOrNull { it.name.equals(key, ignoreCase = true) }?.value?.typed ?: continue
            val removal = noteePictureKeyRemoval(moved[oldFirst], 0, key) ?: continue
            val edit = noteePictureKeyEdit(moved[0], 0, key, value) ?: continue
            moved[oldFirst] = moved[oldFirst].withNoteeEdits(listOf(removal))
            moved[0] = moved[0].withNoteeEdits(listOf(edit))
        }
    }
    return spans.indices.filter { moved[it] != embeds[it] }.map { NoteeEdit(spans[it].first, spans[it].second, moved[it]) }
}

// The value w takes for a share of the pane's width, as 60%
fun noteePictureWidthValue(share: Float): String = "${percentOf(share)}%"

// The value crop takes for a part of the picture, as 10,5,80,90
fun noteePictureCropValue(crop: NoteePictureCrop): String =
    listOf(crop.left, crop.top, crop.width, crop.height).joinToString(",") { percentOf(it) }

// The value the crop mode writes for a frame, in whole percents, as 10,5,80,90: its edges are
// rounded, not its sides, so that a frame against the right or the bottom edge never reads past
// 100 and stays a crop that reads. null for the whole picture, which needs no crop
fun noteePictureCropFrameValue(crop: NoteePictureCrop): String? {
    fun percent(share: Float) = (share * 100).roundToInt().coerceIn(0, 100)
    val left = percent(crop.left).coerceAtMost(99)
    val top = percent(crop.top).coerceAtMost(99)
    val right = percent(crop.left + crop.width).coerceAtLeast(left + 1)
    val bottom = percent(crop.top + crop.height).coerceAtLeast(top + 1)
    if (left == 0 && top == 0 && right == 100 && bottom == 100) return null
    return "$left,$top,${right - left},${bottom - top}"
}

// A share as a percent with one decimal at most: 0.625 is 62.5, 0.6 is 60
private fun percentOf(share: Float): String {
    val tenths = (share * 1000).roundToInt().coerceIn(0, 1000)
    return if (tenths % 10 == 0) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
}

// The embed whose ![ is at embedStart in text, and where its line starts. null when none starts
// there, or when its line is not made only of embeds
private fun embedAt(text: String, embedStart: Int): Pair<NoteeEmbed, Int>? {
    if (embedStart < 0 || embedStart > text.length) return null
    var lineStart = embedStart
    while (lineStart > 0 && text[lineStart - 1] != '\n' && text[lineStart - 1] != '\r') lineStart--
    var lineEnd = embedStart
    while (!isNoteeLineEnd(text, lineEnd)) lineEnd++
    val embed = readNoteeEmbeds(text.substring(lineStart, lineEnd))?.firstOrNull { it.start == embedStart - lineStart } ?: return null
    return embed to lineStart
}
