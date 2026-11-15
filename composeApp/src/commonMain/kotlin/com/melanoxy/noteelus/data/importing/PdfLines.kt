package com.melanoxy.noteelus.data.importing

import kotlin.math.abs
import kotlin.math.roundToInt

internal data class PdfLineSpan(
    val text: String,
    val x: Double,
    val endX: Double,
    val fontSize: Double,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val monospace: Boolean = false,
    val invisible: Boolean = false,
    val link: String? = null,
    val isGapSpace: Boolean = false,
    val linkId: Int = -1,
)

internal data class PdfLine(
    val spans: List<PdfLineSpan>,
    val baseline: Double,
    val x: Double,
    val endX: Double,
    val fontSize: Double,
    val wideGapCount: Int = 0,
    val interiorCellStarts: List<Double> = emptyList(),
    val hadLeadingSpace: Boolean = false,
    val hadTrailingSpace: Boolean = false,
) {
    val text: String get() = spans.joinToString("") { it.text }
}

internal data class PdfColumnSlice(
    val lines: List<PdfLine>,
    val minX: Double,
    val maxX: Double,
    val bandId: Int,
    val columnIndex: Int,
)

internal data class PdfPageLinkSummary(
    val unsupportedOrUnmatchedCount: Int,
    val supportedIds: Set<Int>,
)

private data class TrimmedPiece(
    val text: String,
    val x: Double,
    val endX: Double,
    val baseline: Double,
    val fontSize: Double,
    val bold: Boolean,
    val italic: Boolean,
    val monospace: Boolean,
    val link: String?,
    val linkId: Int,
)

internal fun isSupportedPdfLinkUri(uri: String): Boolean {
    val lower = uri.trim().lowercase()
    return lower.startsWith("http://") || lower.startsWith("https://")
}

internal fun extractPageLines(page: PdfPageContent): List<PdfLine> {
    val keepInvisibleOcr = page.pieces.isNotEmpty() &&
        page.pieces.all { it.invisible } &&
        page.images.isNotEmpty()
    val visible = page.pieces.filter { (keepInvisibleOcr || !it.invisible) && it.text.isNotEmpty() }
    if (visible.isEmpty()) return emptyList()

    val sortedByBaseline = visible.sortedByDescending { it.baseline }
    val clusters = ArrayList<MutableList<PdfTextPiece>>()
    var anchorBaseline = sortedByBaseline[0].baseline
    var anchorSize = sortedByBaseline[0].fontSize.coerceAtLeast(1.0)
    var currentCluster = ArrayList<PdfTextPiece>()
    clusters.add(currentCluster)

    for (piece in sortedByBaseline) {
        val pSize = piece.fontSize.coerceAtLeast(1.0)
        val tol = 0.35 * minOf(anchorSize, pSize)
        if (currentCluster.isNotEmpty() && abs(anchorBaseline - piece.baseline) > tol) {
            currentCluster = ArrayList()
            clusters.add(currentCluster)
            anchorBaseline = piece.baseline
            anchorSize = pSize
        }
        currentCluster.add(piece)
    }

    val result = ArrayList<PdfLine>(clusters.size)
    for (cluster in clusters) {
        val line = buildPdfLineFromCluster(cluster, page.links)
        if (line != null) result.add(line)
    }
    return result.sortedByDescending { it.baseline }
}

internal fun summarizePageLinks(page: PdfPageContent, lines: List<PdfLine>): PdfPageLinkSummary {
    if (page.links.isEmpty()) return PdfPageLinkSummary(0, emptySet())
    val matchedSupportedIds = HashSet<Int>()
    for (line in lines) {
        for (span in line.spans) {
            if (span.linkId >= 0) matchedSupportedIds.add(span.linkId)
        }
    }
    var unsupportedOrUnmatched = 0
    val supportedIds = HashSet<Int>()
    for (idx in page.links.indices) {
        val area = page.links[idx]
        if (!isSupportedPdfLinkUri(area.uri) || idx !in matchedSupportedIds) {
            unsupportedOrUnmatched++
        } else {
            supportedIds.add(idx)
        }
    }
    return PdfPageLinkSummary(unsupportedOrUnmatched, supportedIds)
}

internal fun dominantBodySize(linesByPage: List<List<PdfLine>>): Double {
    val weightsByBucket = HashMap<Double, Int>()
    for (pageLines in linesByPage) {
        for (line in pageLines) {
            val charCount = line.text.count { !it.isWhitespace() }.coerceAtLeast(1)
            val bucket = roundToHalfPoint(line.fontSize.coerceAtLeast(1.0))
            weightsByBucket[bucket] = (weightsByBucket[bucket] ?: 0) + charCount
        }
    }
    if (weightsByBucket.isEmpty()) return 12.0
    var bestBucket = 12.0
    var bestWeight = -1
    for ((bucket, weight) in weightsByBucket) {
        if (weight > bestWeight || (weight == bestWeight && bucket < bestBucket)) {
            bestWeight = weight
            bestBucket = bucket
        }
    }
    return bestBucket
}

internal fun orderPageColumns(lines: List<PdfLine>, bodySize: Double): List<PdfColumnSlice> {
    if (lines.isEmpty()) return emptyList()
    val effectiveBody = bodySize.coerceAtLeast(1.0)
    val gutterMinWidth = 1.5 * effectiveBody
    val segmentsByLine = lines.map { lineHorizontalSegments(it, gutterMinWidth) }

    val slices = ArrayList<PdfColumnSlice>()
    var bandId = 0
    var i = 0
    val singleColBuffer = ArrayList<PdfLine>()

    fun flushSingleColBuffer() {
        if (singleColBuffer.isEmpty()) return
        slices.add(
            PdfColumnSlice(
                lines = singleColBuffer.toList(),
                minX = singleColBuffer.minOf { it.x },
                maxX = singleColBuffer.maxOf { it.endX },
                bandId = bandId++,
                columnIndex = 0,
            )
        )
        singleColBuffer.clear()
    }

    while (i < lines.size) {
        val multiMatch = findLongestColumnBand(lines, segmentsByLine, i, gutterMinWidth)
        if (multiMatch != null) {
            flushSingleColBuffer()
            val (endIdx, splitCols) = multiMatch
            for (c in splitCols.indices) {
                val colLines = splitCols[c]
                if (colLines.isEmpty()) continue
                slices.add(
                    PdfColumnSlice(
                        lines = colLines,
                        minX = colLines.minOf { it.x },
                        maxX = colLines.maxOf { it.endX },
                        bandId = bandId,
                        columnIndex = c,
                    )
                )
            }
            bandId++
            i = endIdx + 1
        } else {
            singleColBuffer.add(lines[i])
            i++
        }
    }
    flushSingleColBuffer()
    return slices
}

private fun buildPdfLineFromCluster(
    cluster: List<PdfTextPiece>,
    links: List<PdfLinkArea>,
): PdfLine? {
    val byX = cluster.sortedWith(compareBy<PdfTextPiece> { it.x }.thenBy { it.endX })
    val deduped = ArrayList<PdfTextPiece>(byX.size)
    for (p in byX) {
        val isDup = deduped.any { k ->
            abs(p.x - k.x) <= 0.5 && abs(p.baseline - k.baseline) <= 0.5 && p.text == k.text
        }
        if (!isDup) deduped.add(p)
    }

    var startIdx = 0
    var hadLeadingSpace = false
    while (startIdx < deduped.size && deduped[startIdx].text.isBlank()) {
        hadLeadingSpace = true
        startIdx++
    }
    if (startIdx >= deduped.size) return null

    var endIdx = deduped.size - 1
    var hadTrailingSpace = false
    while (endIdx > startIdx && deduped[endIdx].text.isBlank()) {
        hadTrailingSpace = true
        endIdx--
    }

    val core = deduped.subList(startIdx, endIdx + 1)
    val prelimPieces = ArrayList<TrimmedPiece?>(core.size)
    for (idx in core.indices) {
        val p = core[idx]
        val isFirst = idx == 0
        val isLast = idx == core.lastIndex
        val leadWs = if (isFirst) p.text.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) p.text.length else it } else 0
        val trailWs = if (isLast) {
            val lastNon = p.text.indexOfLast { !it.isWhitespace() }
            if (lastNon < 0) p.text.length else p.text.length - 1 - lastNon
        } else {
            0
        }
        if (isFirst && leadWs > 0) hadLeadingSpace = true
        if (isLast && trailWs > 0) hadTrailingSpace = true

        val trimmedEndIdx = (p.text.length - trailWs).coerceAtLeast(leadWs)
        val trimmedText = p.text.substring(leadWs, trimmedEndIdx)
        if (trimmedText.isEmpty()) {
            prelimPieces.add(null)
            continue
        }
        val (newX, newEndX) = computeTrimmedBounds(p, leadWs, trailWs)
        val matchedIdx = matchPieceToLinkIndex(p, links)
        val linkUri = if (matchedIdx >= 0 && isSupportedPdfLinkUri(links[matchedIdx].uri)) {
            links[matchedIdx].uri.trim()
        } else {
            null
        }
        val linkId = if (linkUri != null) matchedIdx else -1
        prelimPieces.add(
            TrimmedPiece(
                text = trimmedText,
                x = newX,
                endX = newEndX,
                baseline = p.baseline,
                fontSize = p.fontSize.coerceAtLeast(1.0),
                bold = p.bold,
                italic = p.italic,
                monospace = p.monospace,
                link = linkUri,
                linkId = linkId,
            )
        )
    }

    val nonNull = prelimPieces.filterNotNull()
    if (nonNull.isEmpty()) return null

    val lineFontSize = computeDominantLineSize(nonNull)

    // Drop wide interior blank padding pieces so wide-gap detection sees the full gap width.
    val filtered = ArrayList<TrimmedPiece>(nonNull.size)
    for (k in nonNull.indices) {
        val item = nonNull[k]
        if (item.text.isBlank() && k > 0 && k < nonNull.lastIndex) {
            val prevEnd = filtered.lastOrNull()?.endX ?: item.x
            val nextStart = nonNull[k + 1].x
            if ((item.endX - item.x) >= 2.0 * lineFontSize || (nextStart - prevEnd) >= 2.0 * lineFontSize) {
                continue
            }
        }
        filtered.add(item)
    }
    if (filtered.isEmpty()) return null

    return buildLineFromTrimmedPieces(filtered, lineFontSize, hadLeadingSpace, hadTrailingSpace)
}

private fun buildLineFromTrimmedPieces(
    pieces: List<TrimmedPiece>,
    lineFontSize: Double,
    hadLeadingSpace: Boolean,
    hadTrailingSpace: Boolean,
): PdfLine {
    val spans = ArrayList<PdfLineSpan>(pieces.size * 2)
    var wideGapCount = 0
    val interiorCellStarts = ArrayList<Double>()

    var weightSum = 0.0
    var baselineWeightedSum = 0.0
    for (item in pieces) {
        val w = item.text.count { !it.isWhitespace() }.coerceAtLeast(1).toDouble()
        weightSum += w
        baselineWeightedSum += w * item.baseline
    }
    val lineBaseline = if (weightSum > 0.0) baselineWeightedSum / weightSum else pieces[0].baseline

    for (idx in pieces.indices) {
        val cur = pieces[idx]
        if (idx > 0) {
            val prev = pieces[idx - 1]
            val gap = cur.x - prev.endX
            val minSize = minOf(prev.fontSize, cur.fontSize).coerceAtLeast(1.0)
            if (gap >= 2.5 * minSize) {
                wideGapCount++
            }
            if (gap >= 0.5 * minSize) {
                interiorCellStarts.add(cur.x)
            }
            val prevEndsWs = prev.text.lastOrNull()?.isWhitespace() == true
            val curStartsWs = cur.text.firstOrNull()?.isWhitespace() == true
            if (!prevEndsWs && !curStartsWs && gap >= 0.20 * minSize) {
                val sharedLink = if (prev.link != null && prev.link == cur.link) prev.link else null
                val sharedId = if (prev.linkId >= 0 && prev.linkId == cur.linkId) prev.linkId else -1
                spans.add(
                    PdfLineSpan(
                        text = " ",
                        x = prev.endX,
                        endX = cur.x.coerceAtLeast(prev.endX),
                        fontSize = minSize,
                        bold = prev.bold && cur.bold,
                        italic = prev.italic && cur.italic,
                        monospace = prev.monospace && cur.monospace,
                        link = sharedLink,
                        isGapSpace = true,
                        linkId = sharedId,
                    )
                )
            }
        }
        spans.add(
            PdfLineSpan(
                text = cur.text,
                x = cur.x,
                endX = cur.endX,
                fontSize = cur.fontSize,
                bold = cur.bold,
                italic = cur.italic,
                monospace = cur.monospace,
                invisible = false,
                link = cur.link,
                isGapSpace = false,
                linkId = cur.linkId,
            )
        )
    }

    return PdfLine(
        spans = spans,
        baseline = lineBaseline,
        x = spans.first().x,
        endX = spans.last().endX,
        fontSize = lineFontSize,
        wideGapCount = wideGapCount,
        interiorCellStarts = interiorCellStarts,
        hadLeadingSpace = hadLeadingSpace,
        hadTrailingSpace = hadTrailingSpace,
    )
}

private fun computeTrimmedBounds(
    p: PdfTextPiece,
    leadWs: Int,
    trailWs: Int,
): Pair<Double, Double> {
    val width = (p.endX - p.x).coerceAtLeast(0.0)
    val n = p.text.length
    if (width <= 0.0 || n == 0 || (leadWs == 0 && trailWs == 0)) return p.x to maxOf(p.x, p.endX)
    if (p.monospace) {
        val charW = width / n
        val newX = (p.x + leadWs * charW).coerceIn(p.x, p.endX)
        val newEndX = (p.endX - trailWs * charW).coerceIn(newX, p.endX)
        return newX to newEndX
    }
    val spaceW = 0.28 * p.fontSize.coerceAtLeast(1.0)
    val rawLeadShift = leadWs * spaceW
    val rawTrailShift = trailWs * spaceW
    val totalShift = rawLeadShift + rawTrailShift
    val scale = if (totalShift > width && totalShift > 0.0) width / totalShift else 1.0
    val newX = (p.x + rawLeadShift * scale).coerceIn(p.x, p.endX)
    val newEndX = (p.endX - rawTrailShift * scale).coerceIn(newX, p.endX)
    return newX to newEndX
}

private fun computeDominantLineSize(pieces: List<TrimmedPiece>): Double {
    val weights = HashMap<Double, Int>()
    for (item in pieces) {
        if (item.text.isBlank()) continue
        val w = item.text.count { !it.isWhitespace() }.coerceAtLeast(1)
        weights[item.fontSize] = (weights[item.fontSize] ?: 0) + w
    }
    if (weights.isEmpty()) return pieces.first().fontSize
    var bestSize = pieces.first().fontSize
    var bestWeight = -1
    for ((sz, w) in weights) {
        if (w > bestWeight || (w == bestWeight && sz > bestSize)) {
            bestWeight = w
            bestSize = sz
        }
    }
    return bestSize
}

private fun matchPieceToLinkIndex(p: PdfTextPiece, links: List<PdfLinkArea>): Int {
    if (links.isEmpty()) return -1
    val midX = (p.x + p.endX) / 2.0
    val midY = p.baseline + 0.35 * p.fontSize
    for (idx in links.indices) {
        val area = links[idx]
        if (pointInGrownRect(p.x, p.baseline, area) ||
            pointInGrownRect(midX, p.baseline, area) ||
            pointInGrownRect(midX, midY, area)
        ) {
            return idx
        }
    }
    return -1
}

private fun pointInGrownRect(px: Double, py: Double, area: PdfLinkArea): Boolean {
    val minX = minOf(area.left, area.right) - 1.0
    val maxX = maxOf(area.left, area.right) + 1.0
    val minY = minOf(area.bottom, area.top) - 1.0
    val maxY = maxOf(area.bottom, area.top) + 1.0
    return px in minX..maxX && py in minY..maxY
}

private fun roundToHalfPoint(value: Double): Double = (value * 10.0).roundToInt() / 10.0

private data class Interval(val start: Double, val end: Double)

private fun lineHorizontalSegments(line: PdfLine, splitGap: Double): List<Interval> {
    val contentSpans = line.spans.filter { !it.isGapSpace && it.text.isNotBlank() }
    if (contentSpans.isEmpty()) return listOf(Interval(line.x, line.endX))
    val segs = ArrayList<Interval>()
    var curStart = contentSpans[0].x
    var curEnd = maxOf(curStart, contentSpans[0].endX)
    for (k in 1 until contentSpans.size) {
        val s = contentSpans[k]
        val sEnd = maxOf(s.x, s.endX)
        if (s.x - curEnd >= splitGap) {
            segs.add(Interval(curStart, curEnd))
            curStart = s.x
            curEnd = sEnd
        } else {
            curEnd = maxOf(curEnd, sEnd)
        }
    }
    segs.add(Interval(curStart, curEnd))
    return segs
}

private fun findLongestColumnBand(
    lines: List<PdfLine>,
    segmentsByLine: List<List<Interval>>,
    startIdx: Int,
    gutterMinWidth: Double,
): Pair<Int, List<List<PdfLine>>>? {
    if (startIdx + 2 >= lines.size) return null
    for (endIdx in lines.lastIndex downTo startIdx + 2) {
        val guts = findCandidateGutters(segmentsByLine, startIdx, endIdx, gutterMinWidth)
        if (guts.isEmpty()) continue
        // Try 3 columns (2 gutters) before 2 columns (1 gutter).
        if (guts.size >= 2) {
            val best3 = findBestGutterCombination(lines, startIdx, endIdx, guts, count = 2)
            if (best3 != null) return endIdx to best3
        }
        val best2 = findBestGutterCombination(lines, startIdx, endIdx, guts, count = 1)
        if (best2 != null) return endIdx to best2
    }
    return null
}

private fun findCandidateGutters(
    segmentsByLine: List<List<Interval>>,
    startIdx: Int,
    endIdx: Int,
    gutterMinWidth: Double,
): List<Interval> {
    val all = ArrayList<Interval>()
    for (idx in startIdx..endIdx) {
        all.addAll(segmentsByLine[idx])
    }
    if (all.size < 2) return emptyList()
    all.sortBy { it.start }
    val merged = ArrayList<Interval>()
    var curS = all[0].start
    var curE = all[0].end
    for (k in 1 until all.size) {
        val iv = all[k]
        if (iv.start <= curE) {
            curE = maxOf(curE, iv.end)
        } else {
            merged.add(Interval(curS, curE))
            curS = iv.start
            curE = iv.end
        }
    }
    merged.add(Interval(curS, curE))
    if (merged.size < 2) return emptyList()

    val gutters = ArrayList<Interval>()
    for (k in 0 until merged.lastIndex) {
        val gapStart = merged[k].end
        val gapEnd = merged[k + 1].start
        if (gapEnd - gapStart >= gutterMinWidth) {
            gutters.add(Interval(gapStart, gapEnd))
        }
    }
    return gutters
}

private fun findBestGutterCombination(
    lines: List<PdfLine>,
    startIdx: Int,
    endIdx: Int,
    gutters: List<Interval>,
    count: Int,
): List<List<PdfLine>>? {
    var bestCols: List<List<PdfLine>>? = null
    var bestScore = -1.0

    fun evaluate(chosen: List<Interval>) {
        val splitMids = chosen.map { (it.start + it.end) / 2.0 }
        val cols = splitBandAtGutters(lines, startIdx, endIdx, splitMids) ?: return
        val score = chosen.sumOf { it.end - it.start }
        if (score > bestScore) {
            bestScore = score
            bestCols = cols
        }
    }

    if (count == 1) {
        for (i in gutters.indices) evaluate(listOf(gutters[i]))
    } else if (count == 2) {
        for (i in gutters.indices) {
            for (j in i + 1 until gutters.size) {
                evaluate(listOf(gutters[i], gutters[j]))
            }
        }
    }
    return bestCols
}

private fun splitBandAtGutters(
    lines: List<PdfLine>,
    startIdx: Int,
    endIdx: Int,
    mids: List<Double>,
): List<List<PdfLine>>? {
    val numCols = mids.size + 1
    val cols = List(numCols) { ArrayList<PdfLine>() }
    val pairedCounts = IntArray(mids.size)

    for (idx in startIdx..endIdx) {
        val line = lines[idx]
        val contentSpans = line.spans.filter { !it.isGapSpace && it.text.isNotBlank() }
        val bucketSpans = Array(numCols) { ArrayList<PdfLineSpan>() }
        for (span in contentSpans) {
            val center = (span.x + span.endX) / 2.0
            var col = 0
            while (col < mids.size && center >= mids[col]) col++
            bucketSpans[col].add(span)
        }
        for (g in mids.indices) {
            if (bucketSpans[g].isNotEmpty() && bucketSpans[g + 1].isNotEmpty()) {
                pairedCounts[g]++
            }
        }
        for (c in 0 until numCols) {
            val sub = buildSubLineForColumn(bucketSpans[c], line)
            if (sub != null) cols[c].add(sub)
        }
    }

    if (pairedCounts.any { it < 3 }) return null
    for (col in cols) {
        if (col.size < 3) return null
        val lengths = col.map { it.text.trim().length }.sorted()
        val median = lengths[lengths.size / 2]
        if (median < 25) return null
    }
    return cols
}

private fun buildSubLineForColumn(spans: List<PdfLineSpan>, original: PdfLine): PdfLine? {
    if (spans.isEmpty()) return null
    val pieces = spans.map {
        TrimmedPiece(
            text = it.text,
            x = it.x,
            endX = it.endX,
            baseline = original.baseline,
            fontSize = it.fontSize.coerceAtLeast(1.0),
            bold = it.bold,
            italic = it.italic,
            monospace = it.monospace,
            link = it.link,
            linkId = it.linkId,
        )
    }
    val lineFontSize = computeDominantLineSize(pieces)
    return buildLineFromTrimmedPieces(
        pieces = pieces,
        lineFontSize = lineFontSize,
        hadLeadingSpace = original.hadLeadingSpace && spans.first().x == original.x,
        hadTrailingSpace = original.hadTrailingSpace && spans.last().endX == original.endX,
    )
}
