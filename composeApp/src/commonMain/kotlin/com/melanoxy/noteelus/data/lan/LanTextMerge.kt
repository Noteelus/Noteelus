package com.melanoxy.noteelus.data.lan

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.data.drive.autoMergeSharedNoteText

data class TextEditSpan(
    val start: Int,
    val oldEnd: Int,
    val newEnd: Int,
)

/**
 * Computes the minimal single-span difference between [oldText] and [newText] via longest common
 * prefix and suffix. Returns null when both strings are identical.
 */
fun diffEditSpan(oldText: String, newText: String): TextEditSpan? {
    if (oldText == newText) return null
    val minLen = minOf(oldText.length, newText.length)
    var prefix = 0
    while (prefix < minLen && oldText[prefix] == newText[prefix]) prefix++
    var suffix = 0
    val maxSuffix = minLen - prefix
    while (
        suffix < maxSuffix &&
        oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]
    ) {
        suffix++
    }
    return TextEditSpan(
        start = prefix,
        oldEnd = oldText.length - suffix,
        newEnd = newText.length - suffix,
    )
}

fun mapOffsetThroughSpan(span: TextEditSpan, offset: Int, newLength: Int): Int {
    val delta = span.newEnd - span.oldEnd
    return when {
        offset <= span.start -> offset.coerceIn(0, newLength)
        offset >= span.oldEnd -> (offset + delta).coerceIn(0, newLength)
        else -> span.newEnd.coerceIn(0, newLength)
    }
}

fun mapOffsetAcrossDiff(oldText: String, newText: String, offset: Int): Int {
    val span = diffEditSpan(oldText, newText) ?: return offset.coerceIn(0, newText.length)
    return mapOffsetThroughSpan(span, offset, newText.length)
}

/**
 * Maps a non-empty selection range `[minOffset, maxOffset)` across a remote edit so that pure
 * insertions directly at `minOffset` stay before the selection (bias right) and pure insertions
 * directly at `maxOffset` stay after the selection (bias left).
 */
fun mapSelectionRangeAcrossDiff(oldText: String, newText: String, minOffset: Int, maxOffset: Int): Pair<Int, Int> {
    val lo = minOf(minOffset, maxOffset)
    val hi = maxOf(minOffset, maxOffset)
    val span = diffEditSpan(oldText, newText) ?: return lo.coerceIn(0, newText.length) to hi.coerceIn(0, newText.length)
    val delta = span.newEnd - span.oldEnd
    val isPureInsertion = span.start == span.oldEnd && delta > 0
    val mappedMin = when {
        if (isPureInsertion) lo < span.start else lo <= span.start -> lo.coerceIn(0, newText.length)
        lo >= span.oldEnd -> (lo + delta).coerceIn(0, newText.length)
        else -> span.newEnd.coerceIn(0, newText.length)
    }
    val mappedMax = mapOffsetThroughSpan(span, hi, newText.length)
    return minOf(mappedMin, mappedMax) to maxOf(mappedMin, mappedMax)
}

fun mapRangeAcrossDiff(oldText: String, newText: String, range: TextRange): TextRange {
    val span = diffEditSpan(oldText, newText) ?: return TextRange(
        range.start.coerceIn(0, newText.length),
        range.end.coerceIn(0, newText.length),
    )
    return TextRange(
        mapOffsetThroughSpan(span, range.start, newText.length),
        mapOffsetThroughSpan(span, range.end, newText.length),
    )
}

/**
 * Preserves an active IME composition span whenever a remote edit does not intersect its character range.
 */
fun mapCompositionAcrossDiff(oldText: String, newText: String, composition: TextRange?): TextRange? {
    if (composition == null) return null
    val span = diffEditSpan(oldText, newText) ?: return TextRange(
        composition.start.coerceIn(0, newText.length),
        composition.end.coerceIn(0, newText.length),
    )
    val delta = span.newEnd - span.oldEnd
    return when {
        composition.max <= span.start -> TextRange(
            composition.start.coerceIn(0, newText.length),
            composition.end.coerceIn(0, newText.length),
        )
        composition.min >= span.oldEnd -> TextRange(
            (composition.start + delta).coerceIn(0, newText.length),
            (composition.end + delta).coerceIn(0, newText.length),
        )
        else -> null
    }
}

/**
 * Character-level 3-way merge for real-time LAN collaboration, with line-level fallback and
 * deterministic LWW tie-breaking so peers always converge without conflict markers.
 */
fun mergeLanNoteText(
    base: String?,
    mine: String,
    theirs: String,
    mineUpdatedAt: Long,
    theirsUpdatedAt: Long,
    myDeviceId: String,
    theirDeviceId: String,
): String {
    if (mine == theirs) return mine
    if (base != null) {
        if (mine == base) return theirs
        if (theirs == base) return mine
        mergeDisjointCharEdits(base, mine, theirs, myDeviceId, theirDeviceId)?.let { return it }
        return autoMergeSharedNoteText(
            base = base,
            mine = mine,
            theirs = theirs,
            mineUpdatedAt = mineUpdatedAt,
            theirsUpdatedAt = theirsUpdatedAt,
        )
    }
    return when {
        theirsUpdatedAt > mineUpdatedAt -> theirs
        mineUpdatedAt > theirsUpdatedAt -> mine
        theirDeviceId > myDeviceId -> theirs
        myDeviceId > theirDeviceId -> mine
        else -> maxOf(mine, theirs)
    }
}

private fun mergeDisjointCharEdits(
    base: String,
    mine: String,
    theirs: String,
    myDeviceId: String,
    theirDeviceId: String,
): String? {
    val m = diffEditSpan(base, mine) ?: return theirs
    val t = diffEditSpan(base, theirs) ?: return mine
    val mInserted = mine.substring(m.start, m.newEnd)
    val tInserted = theirs.substring(t.start, t.newEnd)

    // Both peers inserted at the exact same character index: order deterministically by deviceId.
    if (m.start == m.oldEnd && t.start == t.oldEnd && m.start == t.start) {
        val (first, second) = if (myDeviceId <= theirDeviceId) mInserted to tInserted else tInserted to mInserted
        return base.substring(0, m.start) + first + second + base.substring(m.start)
    }

    return when {
        m.oldEnd <= t.start -> {
            base.substring(0, m.start) +
                mInserted +
                base.substring(m.oldEnd, t.start) +
                tInserted +
                base.substring(t.oldEnd)
        }
        t.oldEnd <= m.start -> {
            base.substring(0, t.start) +
                tInserted +
                base.substring(t.oldEnd, m.start) +
                mInserted +
                base.substring(m.oldEnd)
        }
        else -> null
    }
}

/**
 * Detects a stale selection/focus callback from an input widget (`BasicTextField`) whose text still
 * equals [preRemoteText] after a remote edit changed it to `current.text`, distinguishing it from
 * an intentional user edit that deletes or replaces the newly inserted remote text.
 */
internal fun isStaleRemoteSelectionEvent(
    current: TextFieldValue,
    incoming: TextFieldValue,
    preRemoteText: String,
): Boolean {
    if (incoming.text != preRemoteText || incoming.text == current.text || incoming.composition != null) {
        return false
    }
    val span = diffEditSpan(current.text, incoming.text) ?: return false
    return !incoming.selection.collapsed ||
        incoming.selection.start != span.newEnd ||
        (span.oldEnd > span.start &&
            span.newEnd == span.start &&
            current.selection.collapsed &&
            current.selection.start != span.oldEnd &&
            current.selection.start != span.start)
}
