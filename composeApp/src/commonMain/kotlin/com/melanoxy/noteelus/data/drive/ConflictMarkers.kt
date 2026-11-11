package com.melanoxy.noteelus.data.drive

// The marker lines of a merge by hand, as git writes them, named in the owner's words
const val MARKER_THIS_DEVICE = "<<<<<<< cet appareil"
const val MARKER_BETWEEN = "======="
const val MARKER_DRIVE = ">>>>>>> Drive"

// Past this many line pairs to compare, the part that differs is one block: a bigger table would
// take too much memory on a phone
private const val MAX_DIFF_CELLS = 4_000_000L

// One text from two: the lines both have stay as they are, and each part that differs sits between
// marker lines, this device's lines first. Two equal texts give that text back
fun mergeWithMarkers(thisDevice: String, drive: String): String {
    if (thisDevice == drive) return thisDevice
    val mine = thisDevice.split('\n')
    val theirs = drive.split('\n')

    var start = 0
    while (start < mine.size && start < theirs.size && mine[start] == theirs[start]) start++
    var end = 0
    while (end < mine.size - start && end < theirs.size - start && mine[mine.size - 1 - end] == theirs[theirs.size - 1 - end]) end++

    val merged = mutableListOf<String>()
    merged += mine.subList(0, start)
    merged += mergeMiddle(mine.subList(start, mine.size - end), theirs.subList(start, theirs.size - end))
    merged += mine.subList(mine.size - end, mine.size)
    return merged.joinToString("\n")
}

// The note still holds a part to settle. Only the labelled lines count: a line of = alone is also
// a heading's underline in Markdown
fun hasConflictMarkers(text: String): Boolean {
    return text.split('\n').any { val line = it.trimEnd(); line == MARKER_THIS_DEVICE || line == MARKER_DRIVE }
}

// The lines between the common start and end, compared by their longest common subsequence
private fun mergeMiddle(mine: List<String>, theirs: List<String>): List<String> {
    val merged = mutableListOf<String>()
    val pendingMine = mutableListOf<String>()
    val pendingTheirs = mutableListOf<String>()
    fun flush() {
        if (pendingMine.isNotEmpty() || pendingTheirs.isNotEmpty()) {
            merged += MARKER_THIS_DEVICE
            merged += pendingMine
            merged += MARKER_BETWEEN
            merged += pendingTheirs
            merged += MARKER_DRIVE
            pendingMine.clear()
            pendingTheirs.clear()
        }
    }

    if (mine.size.toLong() * theirs.size > MAX_DIFF_CELLS) {
        pendingMine += mine
        pendingTheirs += theirs
        flush()
        return merged
    }

    // common[i][j]: the longest common subsequence of mine from i and theirs from j
    val width = theirs.size + 1
    val common = IntArray((mine.size + 1) * width)
    for (i in mine.size - 1 downTo 0) {
        for (j in theirs.size - 1 downTo 0) {
            common[i * width + j] = if (mine[i] == theirs[j]) {
                common[(i + 1) * width + j + 1] + 1
            } else {
                maxOf(common[(i + 1) * width + j], common[i * width + j + 1])
            }
        }
    }

    var i = 0
    var j = 0
    while (i < mine.size || j < theirs.size) {
        when {
            i < mine.size && j < theirs.size && mine[i] == theirs[j] -> {
                flush()
                merged += mine[i]
                i++
                j++
            }
            j >= theirs.size || (i < mine.size && common[(i + 1) * width + j] >= common[i * width + j + 1]) -> pendingMine += mine[i++]
            else -> pendingTheirs += theirs[j++]
        }
    }
    flush()
    return merged
}
