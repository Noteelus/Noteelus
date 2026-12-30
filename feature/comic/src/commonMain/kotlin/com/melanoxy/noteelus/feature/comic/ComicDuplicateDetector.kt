package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.platform.CONTENT_FINGERPRINT_KEY_PREFIX
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

enum class ComicDuplicateKind {
    EXACT,
    SIMILAR,
}

data class ComicDuplicateGroup(
    val id: String,
    val kind: ComicDuplicateKind,
    val title: String,
    val entries: List<ComicExternalIndexEntry>,
    val recommendedKeepIndex: Int,
) {
    val reclaimableBytes: Long
        get() = entries.withIndex().sumOf { (idx, entry) ->
            if (idx == recommendedKeepIndex) 0L else (entry.sizeBytes ?: 0L).coerceAtLeast(0L)
        }

    val removableCount: Int
        get() = (entries.size - 1).coerceAtLeast(0)
}

data class ComicDuplicateScanSummary(
    val groups: List<ComicDuplicateGroup> = emptyList(),
) {
    val exactGroupCount: Int
        get() = groups.count { it.kind == ComicDuplicateKind.EXACT }

    val similarGroupCount: Int
        get() = groups.count { it.kind == ComicDuplicateKind.SIMILAR }

    val removableFileCount: Int
        get() = groups.sumOf { it.removableCount }

    val totalReclaimableBytes: Long
        get() = groups.sumOf { it.reclaimableBytes }
}

private val BRACKETED_TAG_REGEX = Regex("""\[[^\]]*]|\([^)]*\)""")
private val NON_ALNUM_REGEX = Regex("""[^a-z0-9]+""")
private val COPY_FILE_REGEX = Regex("""(\s*\(\d+\)|_1)\.[^./]+$""")
private val COPY_FOLDER_REGEX = Regex("""(-1$|PDF-1$|wawacity)""", RegexOption.IGNORE_CASE)
private val VOLUME_TOKEN_REGEX = Regex(
    """(?:^|[\s._#-])(?:t(?:ome)?|vol(?:ume)?|v)?\s*#?(\d+(?:\.\d+)?)(?=$|[\s._-])|(?:^|[\s._-])(hs\d*)(?=$|[\s._-])""",
    RegexOption.IGNORE_CASE,
)
private val DISTINCT_EDITION_MARKERS = listOf(
    "n&b",
    "noir et blanc",
    "edition speciale",
    "édition spéciale",
    "nouvelles couleurs",
    "edition luxe",
    "édition luxe",
    "bruxellois",
    "collector",
    "en cbz",
    "en cbr",
    "english",
)

private val ARCHIVE_FORMATS = setOf("CBZ", "CBR", "CB7", "CBT")

private fun isComicArchiveFormat(formatName: String): Boolean =
    formatName.uppercase() in ARCHIVE_FORMATS

private fun stripAccentsSimple(input: String): String {
    val out = StringBuilder(input.length)
    for (ch in input) {
        val mapped = when (ch.lowercaseChar()) {
            'à', 'á', 'â', 'ã', 'ä', 'å' -> 'a'
            'ç' -> 'c'
            'è', 'é', 'ê', 'ë' -> 'e'
            'ì', 'í', 'î', 'ï' -> 'i'
            'ñ' -> 'n'
            'ò', 'ó', 'ô', 'õ', 'ö' -> 'o'
            'ù', 'ú', 'û', 'ü' -> 'u'
            'ý', 'ÿ' -> 'y'
            'œ' -> { out.append("oe"); continue }
            'æ' -> { out.append("ae"); continue }
            else -> ch.lowercaseChar()
        }
        out.append(mapped)
    }
    return out.toString()
}

private fun parentOf(relativePath: String): String {
    val norm = relativePath.replace('\\', '/').trimStart('/')
    val slash = norm.lastIndexOf('/')
    return if (slash <= 0) "" else norm.substring(0, slash)
}

private fun stemOf(fileName: String): String {
    val dot = fileName.lastIndexOf('.')
    return if (dot > 0) fileName.substring(0, dot) else fileName
}

private fun hasDistinctEditionMarker(entry: ComicExternalIndexEntry): Boolean {
    val hay = "${entry.relativePath} ${entry.fileName}".lowercase()
    return DISTINCT_EDITION_MARKERS.any { marker -> hay.contains(marker) } ||
        Regex("""\b(nb|vo|eng)\b""", RegexOption.IGNORE_CASE).containsMatchIn(entry.fileName)
}

private fun exactKeeperScore(entry: ComicExternalIndexEntry, readingStateKeys: Set<String>): Pair<Int, Int> {
    val rel = entry.relativePath.replace('\\', '/').trimStart('/')
    val parent = parentOf(rel)
    var score = 0
    if (entry.key in readingStateKeys) score += 500
    if (isComicArchiveFormat(entry.formatName)) score += 120
    if (!rel.startsWith("ech/", ignoreCase = true)) score += 200
    if (!COPY_FILE_REGEX.containsMatchIn(entry.fileName)) score += 150
    if (!COPY_FOLDER_REGEX.containsMatchIn(parent)) score += 150
    return score to -rel.length
}

private fun similarKeeperScore(
    entry: ComicExternalIndexEntry,
    maxBytesInGroup: Long,
    maxPagesInGroup: Int,
    readingStateKeys: Set<String>,
): Pair<Int, Int> {
    val rel = entry.relativePath.replace('\\', '/').trimStart('/')
    val parent = parentOf(rel)
    var score = 0
    if (entry.key in readingStateKeys) score += 500
    if (isComicArchiveFormat(entry.formatName)) score += 300
    val sizeVal = entry.sizeBytes ?: 0L
    if (maxBytesInGroup > 0L && sizeVal > 0L) {
        score += ((sizeVal.toDouble() / maxBytesInGroup.toDouble()) * 200.0).toInt()
    }
    if (maxPagesInGroup > 0 && entry.pageCount == maxPagesInGroup) score += 50
    if (!rel.startsWith("ech/", ignoreCase = true)) score += 100
    if (!COPY_FILE_REGEX.containsMatchIn(entry.fileName)) score += 60
    if (!COPY_FOLDER_REGEX.containsMatchIn(parent)) score += 60
    return score to -rel.length
}

private fun normalizedSimilarKey(entry: ComicExternalIndexEntry): String? {
    if (hasDistinctEditionMarker(entry)) return null
    val rawStem = stripAccentsSimple(stemOf(entry.fileName))
    val stripped = BRACKETED_TAG_REGEX.replace(rawStem, " ")
        .replace(Regex("""\b(integrale|complet|complete|reedition|digital|hybrid|comic|cbz|cbr|pdf|fr|french|hd)\b"""), " ")
    val cleaned = NON_ALNUM_REGEX.replace(stripped, " ").trim()
    if (cleaned.length < 3) return null

    // Extract explicit volume/issue token so T01 and T02 never collide.
    val matches = VOLUME_TOKEN_REGEX.findAll(cleaned).toList()
    val volToken = matches.firstOrNull { m ->
        val num = m.groupValues[1]
        val hs = m.groupValues[2]
        hs.isNotEmpty() || (num.isNotEmpty() && !(num.length == 4 && (num.startsWith("19") || num.startsWith("20"))))
    }?.let { m ->
        val hs = m.groupValues[2]
        if (hs.isNotEmpty()) hs.lowercase() else "n${m.groupValues[1].trimStart('0').ifEmpty { "0" }}"
    } ?: "one"

    // Remove the volume token and trailing digits to get the clean series/title stem
    val titleStem = cleaned
        .replace(Regex("""\b(?:t|tome|vol|volume|v)?\s*\d+(?:\.\d+)?\b"""), " ")
        .replace(Regex("""\bhs\d*\b"""), " ")
        .replace(NON_ALNUM_REGEX, " ")
        .trim()

    val effectiveTitle = if (titleStem.length >= 3) {
        titleStem
    } else {
        // Fallback for generic filenames like "T01 - Sueurs Froides.pdf" using parent folder name
        val parentName = parentOf(entry.relativePath).substringAfterLast('/')
        val parentClean = NON_ALNUM_REGEX.replace(
            BRACKETED_TAG_REGEX.replace(stripAccentsSimple(parentName), " "),
            " ",
        ).trim()
        if (parentClean.length >= 3) parentClean else return null
    }
    return "$effectiveTitle::$volToken"
}

private fun hasCompatiblePageCount(a: ComicExternalIndexEntry, b: ComicExternalIndexEntry): Boolean {
    if (a.pageCount <= 0 || b.pageCount <= 0) return false
    val hi = max(a.pageCount, b.pageCount)
    val tolerance = max(4, (hi * 0.15).toInt())
    return abs(a.pageCount - b.pageCount) <= tolerance
}

private fun qualifiesAsSimilarPair(a: ComicExternalIndexEntry, b: ComicExternalIndexEntry): Boolean {
    if (!hasCompatiblePageCount(a, b)) return false
    val diffFormat = !a.formatName.equals(b.formatName, ignoreCase = true)
    val aSize = (a.sizeBytes ?: 0L).coerceAtLeast(0L)
    val bSize = (b.sizeBytes ?: 0L).coerceAtLeast(0L)
    val minSize = minOf(aSize, bSize).coerceAtLeast(1L)
    val maxSize = maxOf(aSize, bSize)
    val sizeDiffRatio = (maxSize - minSize).toDouble() / minSize.toDouble()
    val diffParent = parentOf(a.relativePath) != parentOf(b.relativePath)
    return diffFormat || sizeDiffRatio >= 0.20 || diffParent
}

/**
 * Pure, off-main-safe duplicate scanner for locally indexed external comics:
 * - Detects **EXACT** duplicates sharing the same content fingerprint (`fp_...`).
 * - Detects **SIMILAR** format/HD near-duplicates (e.g. PDF vs CBZ/CBR, SD vs HD) while skipping
 *   distinct editions (`N&B`, `Luxe`, `Nouvelles couleurs`, `VO`/`English`) and mismatched volumes
 *   or page counts.
 */
fun detectComicDuplicates(
    entries: List<ComicExternalIndexEntry>,
    readingStateKeys: Set<String> = emptySet(),
): ComicDuplicateScanSummary {
    val local = entries.filter { it.uriOrPath.isNotBlank() }
    if (local.size < 2) return ComicDuplicateScanSummary()

    val exactGroups = mutableListOf<ComicDuplicateGroup>()
    val representatives = mutableListOf<ComicExternalIndexEntry>()

    val byFp = LinkedHashMap<String, MutableList<ComicExternalIndexEntry>>()
    val nonFp = mutableListOf<ComicExternalIndexEntry>()
    for (entry in local) {
        if (entry.key.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX)) {
            byFp.getOrPut(entry.key) { mutableListOf() }.add(entry)
        } else {
            nonFp.add(entry)
        }
    }

    for ((fpKey, group) in byFp) {
        val sorted = group.sortedBy { it.relativePath }
        if (sorted.size >= 2) {
            val keeper = sorted.maxBy { exactKeeperScore(it, readingStateKeys).first * 10_000 + exactKeeperScore(it, readingStateKeys).second }
            val keepIdx = sorted.indexOf(keeper).coerceAtLeast(0)
            exactGroups += ComicDuplicateGroup(
                id = "exact:$fpKey",
                kind = ComicDuplicateKind.EXACT,
                title = cleanComicDisplayTitle(stemOf(keeper.fileName)),
                entries = sorted,
                recommendedKeepIndex = keepIdx,
            )
            representatives += keeper
        } else {
            representatives += sorted.first()
        }
    }
    representatives.addAll(nonFp)

    // Near-duplicates (Format / HD) among unique representatives
    val similarBuckets = LinkedHashMap<String, MutableList<ComicExternalIndexEntry>>()
    for (entry in representatives) {
        val bucketKey = normalizedSimilarKey(entry) ?: continue
        similarBuckets.getOrPut(bucketKey) { mutableListOf() }.add(entry)
    }

    val similarGroups = mutableListOf<ComicDuplicateGroup>()
    for ((bucketKey, bucket) in similarBuckets) {
        if (bucket.size < 2) continue
        // Build connected cluster only from compatible pairs so false collisions stay out
        val matched = LinkedHashSet<ComicExternalIndexEntry>()
        for (i in bucket.indices) {
            for (j in i + 1 until bucket.size) {
                if (qualifiesAsSimilarPair(bucket[i], bucket[j])) {
                    matched += bucket[i]
                    matched += bucket[j]
                }
            }
        }
        if (matched.size < 2) continue
        val sorted = matched.sortedBy { it.relativePath }
        val maxBytes = sorted.maxOf { (it.sizeBytes ?: 0L).coerceAtLeast(0L) }
        val maxPages = sorted.maxOf { it.pageCount }
        val keeper = sorted.maxBy {
            val (s, tie) = similarKeeperScore(it, maxBytes, maxPages, readingStateKeys)
            s * 10_000 + tie
        }
        val keepIdx = sorted.indexOf(keeper).coerceAtLeast(0)
        similarGroups += ComicDuplicateGroup(
            id = "similar:$bucketKey",
            kind = ComicDuplicateKind.SIMILAR,
            title = cleanComicDisplayTitle(stemOf(keeper.fileName)),
            entries = sorted,
            recommendedKeepIndex = keepIdx,
        )
    }

    val ordered = exactGroups.sortedByDescending { it.reclaimableBytes } +
        similarGroups.sortedByDescending { it.reclaimableBytes }
    return ComicDuplicateScanSummary(groups = ordered)
}

fun formatComicBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> {
            val v = (bytes / gb * 10.0).roundToLong() / 10.0
            "$v GB"
        }
        bytes >= mb -> {
            val v = (bytes / mb * 10.0).roundToLong() / 10.0
            val text = if (v >= 100.0) "${v.roundToLong()}" else "$v"
            "$text MB"
        }
        bytes >= kb -> "${(bytes / kb).roundToLong()} KB"
        else -> "$bytes B"
    }
}
