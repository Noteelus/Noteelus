package com.melanoxy.noteelus.data.lan

import com.melanoxy.noteelus.core.common.diffEditSpan
import com.melanoxy.noteelus.data.drive.autoMergeSharedNoteText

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
