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
 */
val ComicEntryNaturalComparator: Comparator<String> = Comparator { rawA, rawB ->
    val a = rawA.replace('\\', '/')
    val b = rawB.replace('\\', '/')
    val segA = a.split('/')
    val segB = b.split('/')
    val common = minOf(segA.size, segB.size)
    for (s in 0 until common) {
        val cmp = compareNaturalSegment(segA[s], segB[s])
        if (cmp != 0) return@Comparator cmp
    }
    segA.size.compareTo(segB.size)
}

fun compareNaturalSegment(a: String, b: String): Int {
    var ia = 0
    var ib = 0
    val lenA = a.length
    val lenB = b.length
    while (ia < lenA && ib < lenB) {
        val ca = a[ia]
        val cb = b[ib]
        if (ca.isDigit() && cb.isDigit()) {
            val startA = ia
            while (ia < lenA && a[ia].isDigit()) ia++
            val startB = ib
            while (ib < lenB && b[ib].isDigit()) ib++

            val numA = a.substring(startA, ia)
            val numB = b.substring(startB, ib)
            val trimA = numA.trimStart('0')
            val trimB = numB.trimStart('0')

            if (trimA.length != trimB.length) {
                return trimA.length.compareTo(trimB.length)
            }
            val valCmp = trimA.compareTo(trimB)
            if (valCmp != 0) return valCmp
            // Tie-break equal numeric values by shorter raw run (e.g. "2" before "02")
            if (numA.length != numB.length) {
                return numA.length.compareTo(numB.length)
            }
        } else {
            val la = ca.lowercaseChar()
            val lb = cb.lowercaseChar()
            if (la != lb) return la.compareTo(lb)
            ia++
            ib++
        }
    }
    return (lenA - ia).compareTo(lenB - ib)
}
