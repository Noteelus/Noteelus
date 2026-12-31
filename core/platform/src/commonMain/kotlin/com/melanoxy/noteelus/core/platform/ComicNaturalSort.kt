package com.melanoxy.noteelus.core.platform

private val COMIC_IMAGE_EXTENSIONS = setOf(
    "jpg", "jpeg", "png", "webp", "gif", "bmp", "avif",
)

private val IGNORED_BASENAMES = setOf(
    ".ds_store", "thumbs.db", "desktop.ini",
)

/**
 * Returns true if [entryPath] represents a readable comic page image and is not an OS artifact
 * (`__MACOSX`, AppleDouble `._*`, `Thumbs.db`, `.DS_Store`, hidden files).
 */
fun isComicImageEntry(entryPath: String): Boolean {
    if (entryPath.isBlank()) return false
    val normalized = entryPath.replace('\\', '/')
    if (normalized.endsWith('/')) return false
    val segments = normalized.split('/').filter { it.isNotEmpty() }
    if (segments.isEmpty()) return false
    if (segments.any { it.equals("__MACOSX", ignoreCase = true) || it == ".." }) return false
    val fileName = segments.last()
    if (fileName.startsWith("._") || fileName.startsWith('.')) return false
    if (fileName.lowercase() in IGNORED_BASENAMES) return false
    val dot = fileName.lastIndexOf('.')
    if (dot < 0 || dot == fileName.lastIndex) return false
    val ext = fileName.substring(dot + 1).lowercase()
    return ext in COMIC_IMAGE_EXTENSIONS
}

fun isComicInfoXmlEntry(entryPath: String): Boolean {
    val normalized = entryPath.replace('\\', '/')
    val segments = normalized.split('/').filter { it.isNotEmpty() }
    if (segments.isEmpty()) return false
    if (segments.any { it.equals("__MACOSX", ignoreCase = true) }) return false
    return segments.last().equals("ComicInfo.xml", ignoreCase = true)
}

/**
 * Natural numeric comparator for comic archive entry paths so `page2.jpg` sorts before `page10.jpg`
 * and directory hierarchy is preserved (`ch01/p1.jpg` before `ch02/p1.jpg`).
 *
 * Scans slash-delimited segments in place (`/` and `\`) with zero temporary string/list allocations.
 */
val ComicEntryNaturalComparator: Comparator<String> = Comparator { rawA, rawB ->
    if (rawA == rawB) return@Comparator 0
    val lenA = rawA.length
    val lenB = rawB.length
    var posA = 0
    var posB = 0
    while (true) {
        var endA = posA
        while (endA < lenA) {
            val ch = rawA[endA]
            if (ch == '/' || ch == '\\') break
            endA++
        }
        var endB = posB
        while (endB < lenB) {
            val ch = rawB[endB]
            if (ch == '/' || ch == '\\') break
            endB++
        }
        val cmp = compareNaturalSegmentRange(rawA, posA, endA, rawB, posB, endB)
        if (cmp != 0) return@Comparator cmp
        val hasMoreA = endA < lenA
        val hasMoreB = endB < lenB
        if (!hasMoreA || !hasMoreB) {
            return@Comparator when {
                !hasMoreA && !hasMoreB -> 0
                hasMoreA -> 1
                else -> -1
            }
        }
        posA = endA + 1
        posB = endB + 1
    }
    0
}

fun compareNaturalSegment(a: String, b: String): Int =
    compareNaturalSegmentRange(a, 0, a.length, b, 0, b.length)

private fun compareNaturalSegmentRange(
    a: String,
    startA: Int,
    endA: Int,
    b: String,
    startB: Int,
    endB: Int,
): Int {
    var ia = startA
    var ib = startB
    while (ia < endA && ib < endB) {
        val ca = a[ia]
        val cb = b[ib]
        if (ca.isDigit() && cb.isDigit()) {
            val numStartA = ia
            while (ia < endA && a[ia].isDigit()) ia++
            val numStartB = ib
            while (ib < endB && b[ib].isDigit()) ib++

            var nzA = numStartA
            while (nzA < ia && a[nzA] == '0') nzA++
            var nzB = numStartB
            while (nzB < ib && b[nzB] == '0') nzB++

            val trimLenA = ia - nzA
            val trimLenB = ib - nzB
            if (trimLenA != trimLenB) {
                return trimLenA.compareTo(trimLenB)
            }
            for (k in 0 until trimLenA) {
                val da = a[nzA + k]
                val db = b[nzB + k]
                if (da != db) return da.compareTo(db)
            }
            // Tie-break equal numeric values by shorter raw run (e.g. "2" before "02")
            val rawLenA = ia - numStartA
            val rawLenB = ib - numStartB
            if (rawLenA != rawLenB) {
                return rawLenA.compareTo(rawLenB)
            }
        } else {
            val la = ca.lowercaseChar()
            val lb = cb.lowercaseChar()
            if (la != lb) return la.compareTo(lb)
            ia++
            ib++
        }
    }
    return (endA - ia).compareTo(endB - ib)
}
