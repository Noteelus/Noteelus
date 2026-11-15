package com.melanoxy.noteelus.data.importing

internal data class PdfRunningHeadRemoval(
    val pagesLines: List<List<PdfLine>>,
    val headersAndFootersCount: Int,
)

private enum class EdgeBand { TOP, BOTTOM }

private data class RunningHeadKey(
    val band: EdgeBand,
    val normalized: String,
)

private data class EdgeCandidate(
    val pageIndex: Int,
    val lineIndex: Int,
    val baseline: Double,
)

internal fun stripRunningHeads(pages: List<Pair<Double, List<PdfLine>>>): PdfRunningHeadRemoval {
    if (pages.size < 2) {
        return PdfRunningHeadRemoval(
            pagesLines = pages.map { it.second },
            headersAndFootersCount = 0,
        )
    }

    val minPages = maxOf(2, (pages.size + 1) / 2)
    val groups = LinkedHashMap<RunningHeadKey, MutableList<EdgeCandidate>>()

    for (pageIndex in pages.indices) {
        val (height, lines) = pages[pageIndex]
        if (height <= 0.0 || lines.isEmpty()) continue
        val topThreshold = 0.88 * height
        val bottomThreshold = 0.12 * height
        for (lineIndex in lines.indices) {
            val line = lines[lineIndex]
            val band = when {
                line.baseline >= topThreshold -> EdgeBand.TOP
                line.baseline <= bottomThreshold -> EdgeBand.BOTTOM
                else -> null
            } ?: continue
            val normalized = normalizeRunningHeadText(line.text)
            if (normalized.isEmpty()) continue
            val key = RunningHeadKey(band, normalized)
            groups.getOrPut(key) { ArrayList() }.add(
                EdgeCandidate(pageIndex, lineIndex, line.baseline)
            )
        }
    }

    val droppedByPage = Array(pages.size) { HashSet<Int>() }
    var removedKeysCount = 0

    for ((_, candidates) in groups) {
        val toDrop = selectRunningHeadCluster(candidates, minPages)
        if (toDrop.isNotEmpty()) {
            removedKeysCount++
            for (cand in toDrop) {
                droppedByPage[cand.pageIndex].add(cand.lineIndex)
            }
        }
    }

    val filteredPages = List(pages.size) { pageIndex ->
        val dropped = droppedByPage[pageIndex]
        val orig = pages[pageIndex].second
        if (dropped.isEmpty()) orig else orig.filterIndexed { idx, _ -> idx !in dropped }
    }

    return PdfRunningHeadRemoval(
        pagesLines = filteredPages,
        headersAndFootersCount = removedKeysCount,
    )
}

private fun normalizeRunningHeadText(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    val sb = StringBuilder(trimmed.length)
    var inDigits = false
    var lastWasSpace = false
    for (ch in trimmed) {
        when {
            ch in '0'..'9' -> {
                if (!inDigits) {
                    sb.append('#')
                    inDigits = true
                }
                lastWasSpace = false
            }
            ch.isWhitespace() -> {
                inDigits = false
                if (!lastWasSpace && sb.isNotEmpty()) {
                    sb.append(' ')
                    lastWasSpace = true
                }
            }
            else -> {
                inDigits = false
                sb.append(ch)
                lastWasSpace = false
            }
        }
    }
    if (sb.isNotEmpty() && sb[sb.length - 1] == ' ') {
        sb.deleteAt(sb.length - 1)
    }
    return sb.toString()
}

private fun selectRunningHeadCluster(
    candidates: List<EdgeCandidate>,
    minPages: Int,
): List<EdgeCandidate> {
    if (candidates.distinctBy { it.pageIndex }.size < minPages) return emptyList()
    val sorted = candidates.sortedBy { it.baseline }
    val dropped = HashSet<Int>()
    var left = 0
    while (left < sorted.size) {
        var right = left
        while (right + 1 < sorted.size && sorted[right + 1].baseline - sorted[left].baseline <= 3.0) {
            right++
        }
        val window = sorted.subList(left, right + 1)
        val distinctPages = window.map { it.pageIndex }.toSet()
        if (distinctPages.size >= minPages) {
            for (k in left..right) dropped.add(k)
        }
        left++
    }
    if (dropped.isEmpty()) return emptyList()
    return sorted.filterIndexed { index, _ -> index in dropped }
}
