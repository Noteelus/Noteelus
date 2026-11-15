package com.melanoxy.noteelus.data.importing

import kotlin.math.abs
import kotlin.math.floor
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
    // Eagerly cached so repeated text checks across layout passes stay O(1).
    val text: String = buildLineText(spans)
}

private fun buildLineText(spans: List<PdfLineSpan>): String {
    if (spans.isEmpty()) return ""
    if (spans.size == 1) return spans[0].text
    var totalLen = 0
    for (s in spans) totalLen += s.text.length
    val sb = StringBuilder(totalLen)
    for (s in spans) sb.append(s.text)
    return sb.toString()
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

    val linkIndex = if (page.links.size > 16) LinkSpatialIndex(page.links) else null
    val result = ArrayList<PdfLine>(clusters.size)
    for (cluster in clusters) {
        val line = buildPdfLineFromCluster(cluster, page.links, linkIndex)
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
    val searcher = ColumnBandSearcher(lines, gutterMinWidth)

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
        val multiMatch = searcher.findLongestBand(i)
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
    linkIndex: LinkSpatialIndex? = null,
): PdfLine? {
    val byX = cluster.sortedWith(compareBy<PdfTextPiece> { it.x }.thenBy { it.endX })
    val deduped = deduplicateClusterPieces(byX)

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
    val nonNull = ArrayList<TrimmedPiece>(core.size)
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
        if (trimmedEndIdx <= leadWs) continue
        val trimmedText = if (leadWs == 0 && trimmedEndIdx == p.text.length) {
            p.text
        } else {
            p.text.substring(leadWs, trimmedEndIdx)
        }
        val (newX, newEndX) = computeTrimmedBounds(p, leadWs, trailWs)
        val matchedIdx = linkIndex?.matchPiece(p) ?: matchPieceToLinkIndex(p, links)
        val linkUri = if (matchedIdx >= 0 && isSupportedPdfLinkUri(links[matchedIdx].uri)) {
            links[matchedIdx].uri.trim()
        } else {
            null
        }
        val linkId = if (linkUri != null) matchedIdx else -1
        nonNull.add(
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

private fun deduplicateClusterPieces(byX: List<PdfTextPiece>): List<PdfTextPiece> {
    if (byX.size <= 1) return byX
    val deduped = ArrayList<PdfTextPiece>(byX.size)
    var winStart = 0
    // Bucket index activates only when stacked pieces leave >8 entries in the 0.5pt x-window.
    var activeByText: HashMap<String, HashMap<Long, ArrayList<PdfTextPiece>>>? = null

    fun canBucketBaseline(baseline: Double): Boolean = baseline.isFinite() && abs(baseline) < 1e15
    fun bucketKey(baseline: Double): Long = floor(baseline * 2.0).toLong()

    fun indexPiece(map: HashMap<String, HashMap<Long, ArrayList<PdfTextPiece>>>, p: PdfTextPiece) {
        if (!canBucketBaseline(p.baseline)) return
        val byBase = map.getOrPut(p.text) { HashMap(4) }
        byBase.getOrPut(bucketKey(p.baseline)) { ArrayList(2) }.add(p)
    }

    fun unindexPiece(map: HashMap<String, HashMap<Long, ArrayList<PdfTextPiece>>>, p: PdfTextPiece) {
        if (!canBucketBaseline(p.baseline)) return
        val byBase = map[p.text] ?: return
        val bKey = bucketKey(p.baseline)
        val bucket = byBase[bKey] ?: return
        for (i in bucket.indices) {
            if (bucket[i] === p) {
                bucket.removeAt(i)
                break
            }
        }
        if (bucket.isEmpty()) {
            byBase.remove(bKey)
            if (byBase.isEmpty()) map.remove(p.text)
        }
    }

    for (p in byX) {
        val px = p.x
        val pBase = p.baseline
        if (px.isFinite()) {
            while (winStart < deduped.size) {
                val head = deduped[winStart]
                if (!head.x.isFinite() || px - head.x <= 0.5) break
                activeByText?.let { unindexPiece(it, head) }
                winStart++
            }
        }

        val map = activeByText
        val isDup = if (!px.isFinite() || !canBucketBaseline(pBase)) {
            deduped.any { k ->
                abs(px - k.x) <= 0.5 && abs(pBase - k.baseline) <= 0.5 && p.text == k.text
            }
        } else if (map == null) {
            var found = false
            for (kIdx in winStart until deduped.size) {
                val k = deduped[kIdx]
                if (abs(px - k.x) <= 0.5 && abs(pBase - k.baseline) <= 0.5 && p.text == k.text) {
                    found = true
                    break
                }
            }
            found
        } else {
            val byBase = map[p.text]
            if (byBase == null) {
                false
            } else {
                val centerBucket = bucketKey(pBase)
                var found = false
                var b = centerBucket - 2L
                while (b <= centerBucket + 2L && !found) {
                    val bucket = byBase[b]
                    if (bucket != null) {
                        for (k in bucket) {
                            if (abs(px - k.x) <= 0.5 && abs(pBase - k.baseline) <= 0.5) {
                                found = true
                                break
                            }
                        }
                    }
                    b++
                }
                found
            }
        }

        if (!isDup) {
            deduped.add(p)
            if (map != null && px.isFinite()) {
                indexPiece(map, p)
            } else if (map == null && deduped.size - winStart > 8 && px.isFinite() && canBucketBaseline(pBase)) {
                val newMap = HashMap<String, HashMap<Long, ArrayList<PdfTextPiece>>>()
                for (kIdx in winStart until deduped.size) {
                    val k = deduped[kIdx]
                    if (k.x.isFinite()) indexPiece(newMap, k)
                }
                activeByText = newMap
            }
        }
    }
    return deduped
}

private class LinkSpatialIndex(links: List<PdfLinkArea>) {
    private val minXs = DoubleArray(links.size)
    private val maxXs = DoubleArray(links.size)
    private val minYs = DoubleArray(links.size)
    private val maxYs = DoubleArray(links.size)
    private val grid = HashMap<Long, ArrayList<Int>>(links.size * 2)
    private val largeLinks = ArrayList<Int>()

    init {
        for (idx in links.indices) {
            val area = links[idx]
            val minX = minOf(area.left, area.right) - 1.0
            val maxX = maxOf(area.left, area.right) + 1.0
            val minY = minOf(area.bottom, area.top) - 1.0
            val maxY = maxOf(area.bottom, area.top) + 1.0
            minXs[idx] = minX
            maxXs[idx] = maxX
            minYs[idx] = minY
            maxYs[idx] = maxY
            if (!minX.isFinite() || !maxX.isFinite() || !minY.isFinite() || !maxY.isFinite()) {
                largeLinks.add(idx)
                continue
            }
            val x0 = floor(minX / CELL_W)
            val x1 = floor(maxX / CELL_W)
            val y0 = floor(minY / CELL_H)
            val y1 = floor(maxY / CELL_H)
            if (abs(x0) > 1e8 || abs(x1) > 1e8 || abs(y0) > 1e8 || abs(y1) > 1e8 ||
                (x1 - x0 + 1.0) * (y1 - y0 + 1.0) > 64.0
            ) {
                largeLinks.add(idx)
            } else {
                for (yc in y0.toInt()..y1.toInt()) {
                    for (xc in x0.toInt()..x1.toInt()) {
                        grid.getOrPut(cellKey(xc, yc)) { ArrayList(4) }.add(idx)
                    }
                }
            }
        }
    }

    fun matchPiece(p: PdfTextPiece): Int {
        val px = p.x
        val py = p.baseline
        val midX = (px + p.endX) / 2.0
        val midY = py + 0.35 * p.fontSize
        var best = Int.MAX_VALUE
        for (idx in largeLinks) {
            if (idx >= best) break
            if (contains(idx, px, py) || contains(idx, midX, py) || contains(idx, midX, midY)) {
                best = idx
                break
            }
        }
        best = checkPoint(px, py, best)
        best = checkPoint(midX, py, best)
        best = checkPoint(midX, midY, best)
        return if (best == Int.MAX_VALUE) -1 else best
    }

    private fun checkPoint(px: Double, py: Double, currentBest: Int): Int {
        if (!px.isFinite() || !py.isFinite()) return currentBest
        val cx = floor(px / CELL_W)
        val cy = floor(py / CELL_H)
        if (abs(cx) > 1e8 || abs(cy) > 1e8) return currentBest
        val bucket = grid[cellKey(cx.toInt(), cy.toInt())] ?: return currentBest
        for (idx in bucket) {
            if (idx >= currentBest) break
            if (contains(idx, px, py)) return idx
        }
        return currentBest
    }

    private fun contains(idx: Int, px: Double, py: Double): Boolean =
        px in minXs[idx]..maxXs[idx] && py in minYs[idx]..maxYs[idx]

    companion object {
        private const val CELL_W = 32.0
        private const val CELL_H = 16.0

        private fun cellKey(xc: Int, yc: Int): Long =
            (yc.toLong() shl 32) or (xc.toLong() and 0xFFFFFFFFL)
    }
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

private fun lineHorizontalSegmentArray(line: PdfLine, splitGap: Double): DoubleArray {
    var count = 0
    var curStart = 0.0
    var curEnd = 0.0
    for (s in line.spans) {
        if (s.isGapSpace || s.text.isBlank()) continue
        val sEnd = maxOf(s.x, s.endX)
        if (count == 0) {
            curStart = s.x
            curEnd = sEnd
            count = 1
        } else if (s.x - curEnd >= splitGap) {
            count++
            curStart = s.x
            curEnd = sEnd
        } else {
            curEnd = maxOf(curEnd, sEnd)
        }
    }
    if (count == 0) return doubleArrayOf(line.x, maxOf(line.x, line.endX))
    if (count == 1) return doubleArrayOf(curStart, curEnd)
    val arr = DoubleArray(count * 2)
    var outIdx = 0
    var active = false
    for (s in line.spans) {
        if (s.isGapSpace || s.text.isBlank()) continue
        val sEnd = maxOf(s.x, s.endX)
        if (!active) {
            curStart = s.x
            curEnd = sEnd
            active = true
        } else if (s.x - curEnd >= splitGap) {
            arr[outIdx++] = curStart
            arr[outIdx++] = curEnd
            curStart = s.x
            curEnd = sEnd
        } else {
            curEnd = maxOf(curEnd, sEnd)
        }
    }
    arr[outIdx++] = curStart
    arr[outIdx] = curEnd
    return arr
}

private fun mergeIntervalArrays(a: DoubleArray, b: DoubleArray): DoubleArray {
    if (a.isEmpty()) return b
    if (b.isEmpty()) return a
    val out = DoubleArray(a.size + b.size)
    var outLen = 0
    var ia = 0
    var ib = 0
    while (ia < a.size || ib < b.size) {
        val takeA = ib >= b.size || (ia < a.size && a[ia] <= b[ib])
        val ns: Double
        val ne: Double
        if (takeA) {
            ns = a[ia++]
            ne = a[ia++]
        } else {
            ns = b[ib++]
            ne = b[ib++]
        }
        if (outLen == 0) {
            out[0] = ns
            out[1] = ne
            outLen = 2
        } else if (ns <= out[outLen - 1]) {
            if (ne > out[outLen - 1]) out[outLen - 1] = ne
        } else {
            out[outLen++] = ns
            out[outLen++] = ne
        }
    }
    return if (outLen == out.size) out else out.copyOf(outLen)
}

private class HorizontalSegmentTree(segmentsByLine: Array<DoubleArray>) {
    private val size: Int
    private val nodes: Array<DoubleArray>

    init {
        var p = 1
        while (p < segmentsByLine.size) p = p shl 1
        size = p
        nodes = Array(2 * size) { DoubleArray(0) }
        for (i in segmentsByLine.indices) {
            nodes[size + i] = segmentsByLine[i]
        }
        for (i in size - 1 downTo 1) {
            nodes[i] = mergeIntervalArrays(nodes[i shl 1], nodes[(i shl 1) or 1])
        }
    }

    fun queryUnion(l: Int, r: Int): DoubleArray {
        var left = l + size
        var right = r + size
        var acc = DoubleArray(0)
        while (left <= right) {
            if ((left and 1) == 1) {
                acc = mergeIntervalArrays(acc, nodes[left])
                left++
            }
            if ((right and 1) == 0) {
                acc = mergeIntervalArrays(acc, nodes[right])
                right--
            }
            left = left ushr 1
            right = right ushr 1
        }
        return acc
    }
}

private fun extractGuttersFromUnion(union: DoubleArray, gutterMinWidth: Double): List<Interval> {
    if (union.size < 4) return emptyList()
    val gutters = ArrayList<Interval>(4)
    var k = 0
    while (k + 2 < union.size) {
        val gapStart = union[k + 1]
        val gapEnd = union[k + 2]
        if (gapEnd - gapStart >= gutterMinWidth) {
            gutters.add(Interval(gapStart, gapEnd))
        }
        k += 2
    }
    return gutters
}

private fun sameGutterStructure(
    gutsL: List<Interval>,
    gutsR: List<Interval>,
    gutterMinWidth: Double,
): Boolean {
    if (gutsL.size != gutsR.size) return false
    for (i in gutsL.indices) {
        val l = gutsL[i]
        val r = gutsR[i]
        if (r.start < l.start || r.end > l.end) return false
        // Ensuring wings shrink by < gutterMinWidth guarantees no intermediate line split l into two gutters.
        if (r.start - l.start >= gutterMinWidth || l.end - r.end >= gutterMinWidth) return false
    }
    return true
}

private class Dominance2DTree(
    private val d0: IntArray,
    private val d1: IntArray,
) {
    private val n = d0.size
    private val max0 = IntArray(4 * maxOf(1, n))
    private val max1 = IntArray(4 * maxOf(1, n))

    init {
        if (n > 0) build(1, 0, n - 1)
    }

    private fun build(node: Int, l: Int, r: Int) {
        if (l == r) {
            max0[node] = d0[l]
            max1[node] = d1[l]
            return
        }
        val mid = (l + r) ushr 1
        val lc = node shl 1
        val rc = lc or 1
        build(lc, l, mid)
        build(rc, mid + 1, r)
        max0[node] = maxOf(max0[lc], max0[rc])
        max1[node] = maxOf(max1[lc], max1[rc])
    }

    fun findRightmost(ql: Int, qr: Int, req0: Int, req1: Int): Int {
        if (ql > qr || n == 0) return -1
        return query(1, 0, n - 1, ql, qr, req0, req1)
    }

    private fun query(node: Int, l: Int, r: Int, ql: Int, qr: Int, req0: Int, req1: Int): Int {
        if (r < ql || l > qr) return -1
        if (max0[node] < req0 || max1[node] < req1) return -1
        if (l == r) return l
        val mid = (l + r) ushr 1
        val rightRes = query((node shl 1) or 1, mid + 1, r, ql, qr, req0, req1)
        if (rightRes >= 0) return rightRes
        return query(node shl 1, l, mid, ql, qr, req0, req1)
    }
}

private class Dominance3DTree(
    private val d0: IntArray,
    private val d1: IntArray,
    private val d2: IntArray,
) {
    private val n = d0.size
    private val max0 = IntArray(4 * maxOf(1, n))
    private val max1 = IntArray(4 * maxOf(1, n))
    private val max2 = IntArray(4 * maxOf(1, n))

    init {
        if (n > 0) build(1, 0, n - 1)
    }

    private fun build(node: Int, l: Int, r: Int) {
        if (l == r) {
            max0[node] = d0[l]
            max1[node] = d1[l]
            max2[node] = d2[l]
            return
        }
        val mid = (l + r) ushr 1
        val lc = node shl 1
        val rc = lc or 1
        build(lc, l, mid)
        build(rc, mid + 1, r)
        max0[node] = maxOf(max0[lc], max0[rc])
        max1[node] = maxOf(max1[lc], max1[rc])
        max2[node] = maxOf(max2[lc], max2[rc])
    }

    fun findRightmost(ql: Int, qr: Int, req0: Int, req1: Int, req2: Int): Int {
        if (ql > qr || n == 0) return -1
        return query(1, 0, n - 1, ql, qr, req0, req1, req2)
    }

    private fun query(
        node: Int,
        l: Int,
        r: Int,
        ql: Int,
        qr: Int,
        req0: Int,
        req1: Int,
        req2: Int,
    ): Int {
        if (r < ql || l > qr) return -1
        if (max0[node] < req0 || max1[node] < req1 || max2[node] < req2) return -1
        if (l == r) return l
        val mid = (l + r) ushr 1
        val rightRes = query((node shl 1) or 1, mid + 1, r, ql, qr, req0, req1, req2)
        if (rightRes >= 0) return rightRes
        return query(node shl 1, l, mid, ql, qr, req0, req1, req2)
    }
}

private class SingleGutterCache(
    lines: List<PdfLine>,
    val baseIdx: Int,
    val endIdx: Int,
    val mid: Double,
) {
    private val len = endIdx - baseIdx + 1
    private val pairedPref = IntArray(len + 1)
    private val size0Pref = IntArray(len + 1)
    private val size1Pref = IntArray(len + 1)
    private val d0Pref = IntArray(len + 1)
    private val d1Pref = IntArray(len + 1)
    private val tree: Dominance2DTree

    init {
        val bucket0 = ArrayList<PdfLineSpan>(8)
        val bucket1 = ArrayList<PdfLineSpan>(8)
        var paired = 0
        var s0 = 0
        var s1 = 0
        var l0 = 0
        var l1 = 0
        for (p in 0 until len) {
            bucket0.clear()
            bucket1.clear()
            for (span in lines[baseIdx + p].spans) {
                if (span.isGapSpace || span.text.isBlank()) continue
                val center = (span.x + span.endX) / 2.0
                if (center < mid) bucket0.add(span) else bucket1.add(span)
            }
            if (bucket0.isNotEmpty() && bucket1.isNotEmpty()) paired++
            if (bucket0.isNotEmpty()) {
                s0++
                if (trimmedSubLineLength(bucket0) >= 25) l0++
            }
            if (bucket1.isNotEmpty()) {
                s1++
                if (trimmedSubLineLength(bucket1) >= 25) l1++
            }
            val next = p + 1
            pairedPref[next] = paired
            size0Pref[next] = s0
            size1Pref[next] = s1
            d0Pref[next] = 2 * l0 - s0
            d1Pref[next] = 2 * l1 - s1
        }
        tree = Dominance2DTree(d0Pref, d1Pref)
    }

    fun findRightmostValid(startIdx: Int, minEnd: Int, maxEnd: Int): Int {
        val pi = startIdx - baseIdx
        val reqPaired = pairedPref[pi] + 3
        val reqS0 = size0Pref[pi] + 3
        val reqS1 = size1Pref[pi] + 3
        val pMax = maxEnd - baseIdx + 1
        if (pairedPref[pMax] < reqPaired || size0Pref[pMax] < reqS0 || size1Pref[pMax] < reqS1) {
            return -1
        }
        var lo = minEnd - baseIdx + 1
        var hi = pMax
        var firstFeasible = -1
        while (lo <= hi) {
            val midIdx = (lo + hi) ushr 1
            if (pairedPref[midIdx] >= reqPaired && size0Pref[midIdx] >= reqS0 && size1Pref[midIdx] >= reqS1) {
                firstFeasible = midIdx
                hi = midIdx - 1
            } else {
                lo = midIdx + 1
            }
        }
        if (firstFeasible < 0) return -1
        val bestPk = tree.findRightmost(firstFeasible, pMax, d0Pref[pi], d1Pref[pi])
        return if (bestPk < 0) -1 else bestPk + baseIdx - 1
    }
}

private class PairGutterCache(
    lines: List<PdfLine>,
    val baseIdx: Int,
    val endIdx: Int,
    val mid1: Double,
    val mid2: Double,
) {
    private val len = endIdx - baseIdx + 1
    private val p0Pref = IntArray(len + 1)
    private val p1Pref = IntArray(len + 1)
    private val s0Pref = IntArray(len + 1)
    private val s1Pref = IntArray(len + 1)
    private val s2Pref = IntArray(len + 1)
    private val d0Pref = IntArray(len + 1)
    private val d1Pref = IntArray(len + 1)
    private val d2Pref = IntArray(len + 1)
    private val tree: Dominance3DTree

    init {
        val b0 = ArrayList<PdfLineSpan>(8)
        val b1 = ArrayList<PdfLineSpan>(8)
        val b2 = ArrayList<PdfLineSpan>(8)
        var p0 = 0
        var p1 = 0
        var s0 = 0
        var s1 = 0
        var s2 = 0
        var l0 = 0
        var l1 = 0
        var l2 = 0
        for (p in 0 until len) {
            b0.clear()
            b1.clear()
            b2.clear()
            for (span in lines[baseIdx + p].spans) {
                if (span.isGapSpace || span.text.isBlank()) continue
                val center = (span.x + span.endX) / 2.0
                when {
                    center < mid1 -> b0.add(span)
                    center < mid2 -> b1.add(span)
                    else -> b2.add(span)
                }
            }
            if (b0.isNotEmpty() && b1.isNotEmpty()) p0++
            if (b1.isNotEmpty() && b2.isNotEmpty()) p1++
            if (b0.isNotEmpty()) {
                s0++
                if (trimmedSubLineLength(b0) >= 25) l0++
            }
            if (b1.isNotEmpty()) {
                s1++
                if (trimmedSubLineLength(b1) >= 25) l1++
            }
            if (b2.isNotEmpty()) {
                s2++
                if (trimmedSubLineLength(b2) >= 25) l2++
            }
            val next = p + 1
            p0Pref[next] = p0
            p1Pref[next] = p1
            s0Pref[next] = s0
            s1Pref[next] = s1
            s2Pref[next] = s2
            d0Pref[next] = 2 * l0 - s0
            d1Pref[next] = 2 * l1 - s1
            d2Pref[next] = 2 * l2 - s2
        }
        tree = Dominance3DTree(d0Pref, d1Pref, d2Pref)
    }

    fun findRightmostValid(startIdx: Int, minEnd: Int, maxEnd: Int): Int {
        val pi = startIdx - baseIdx
        val rp0 = p0Pref[pi] + 3
        val rp1 = p1Pref[pi] + 3
        val rs0 = s0Pref[pi] + 3
        val rs1 = s1Pref[pi] + 3
        val rs2 = s2Pref[pi] + 3
        val pMax = maxEnd - baseIdx + 1
        if (p0Pref[pMax] < rp0 || p1Pref[pMax] < rp1 || s0Pref[pMax] < rs0 || s1Pref[pMax] < rs1 || s2Pref[pMax] < rs2) {
            return -1
        }
        var lo = minEnd - baseIdx + 1
        var hi = pMax
        var firstFeasible = -1
        while (lo <= hi) {
            val midIdx = (lo + hi) ushr 1
            if (p0Pref[midIdx] >= rp0 &&
                p1Pref[midIdx] >= rp1 &&
                s0Pref[midIdx] >= rs0 &&
                s1Pref[midIdx] >= rs1 &&
                s2Pref[midIdx] >= rs2
            ) {
                firstFeasible = midIdx
                hi = midIdx - 1
            } else {
                lo = midIdx + 1
            }
        }
        if (firstFeasible < 0) return -1
        val bestPk = tree.findRightmost(firstFeasible, pMax, d0Pref[pi], d1Pref[pi], d2Pref[pi])
        return if (bestPk < 0) -1 else bestPk + baseIdx - 1
    }
}

private class ColumnBandSearcher(
    private val lines: List<PdfLine>,
    private val gutterMinWidth: Double,
) {
    private val segmentsByLine = Array(lines.size) { i ->
        lineHorizontalSegmentArray(lines[i], gutterMinWidth)
    }
    private val segTree = HorizontalSegmentTree(segmentsByLine)
    private val lineIsLong = BooleanArray(lines.size)
    private val multiSegIndices: IntArray
    private val longLineIndices: IntArray
    private var multiPtr = 0
    private var longPtr = 0

    private val singleCaches = ArrayList<SingleGutterCache>(8)
    private val pairCaches = ArrayList<PairGutterCache>(8)

    init {
        val multis = ArrayList<Int>()
        val longs = ArrayList<Int>()
        for (i in lines.indices) {
            if (segmentsByLine[i].size >= 4) multis.add(i)
            if (trimmedLineLength(lines[i]) >= 25) {
                lineIsLong[i] = true
                longs.add(i)
            }
        }
        multiSegIndices = multis.toIntArray()
        longLineIndices = longs.toIntArray()
    }

    fun findLongestBand(startIdx: Int): Pair<Int, List<List<PdfLine>>>? {
        if (startIdx + 2 >= lines.size) return null
        while (multiPtr < multiSegIndices.size && multiSegIndices[multiPtr] < startIdx) multiPtr++
        while (longPtr < longLineIndices.size && longLineIndices[longPtr] < startIdx) longPtr++
        if (multiPtr + 2 >= multiSegIndices.size || longPtr + 1 >= longLineIndices.size) return null

        val minEnd = maxOf(startIdx + 2, multiSegIndices[multiPtr + 2], longLineIndices[longPtr + 1])
        if (minEnd >= lines.size) return null

        val gutsMin = extractGuttersFromUnion(segTree.queryUnion(startIdx, minEnd), gutterMinWidth)
        if (gutsMin.isEmpty()) return null

        val gutsLast = extractGuttersFromUnion(segTree.queryUnion(startIdx, lines.lastIndex), gutterMinWidth)
        val maxEnd: Int
        val gutsMax: List<Interval>
        if (gutsLast.isNotEmpty()) {
            maxEnd = lines.lastIndex
            gutsMax = gutsLast
        } else {
            var bestMax = minEnd
            var bestGuts = gutsMin
            var lo = minEnd + 1
            var hi = lines.lastIndex - 1
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                val curGuts = extractGuttersFromUnion(segTree.queryUnion(startIdx, mid), gutterMinWidth)
                if (curGuts.isNotEmpty()) {
                    bestMax = mid
                    bestGuts = curGuts
                    lo = mid + 1
                } else {
                    hi = mid - 1
                }
            }
            maxEnd = bestMax
            gutsMax = bestGuts
        }

        val bestEnd = searchBestEndInRange(startIdx, minEnd, maxEnd, gutsMin, gutsMax)
        if (bestEnd < 0) return null

        val finalGuts = if (bestEnd == maxEnd) {
            gutsMax
        } else {
            extractGuttersFromUnion(segTree.queryUnion(startIdx, bestEnd), gutterMinWidth)
        }
        val cols = selectAndBuildBestColumns(lines, lineIsLong, startIdx, bestEnd, finalGuts) ?: return null
        return bestEnd to cols
    }

    private fun searchBestEndInRange(
        startIdx: Int,
        l: Int,
        r: Int,
        gutsL: List<Interval>,
        gutsR: List<Interval>,
    ): Int {
        if (gutsL.isEmpty() || l > r) return -1
        if (l == r || sameGutterStructure(gutsL, gutsR, gutterMinWidth)) {
            return findBestValidEndSameStructure(startIdx, l, r, gutsR)
        }
        val mid = (l + r) ushr 1
        val gutsMidRight = extractGuttersFromUnion(segTree.queryUnion(startIdx, mid + 1), gutterMinWidth)
        val rightBest = searchBestEndInRange(startIdx, mid + 1, r, gutsMidRight, gutsR)
        if (rightBest >= 0) return rightBest
        val gutsMid = if (mid == l) {
            gutsL
        } else {
            extractGuttersFromUnion(segTree.queryUnion(startIdx, mid), gutterMinWidth)
        }
        return searchBestEndInRange(startIdx, l, mid, gutsL, gutsMid)
    }

    private fun findBestValidEndSameStructure(
        startIdx: Int,
        l: Int,
        r: Int,
        guts: List<Interval>,
    ): Int {
        if (r - startIdx <= 64) {
            var bestEnd = -1
            if (guts.size >= 2) {
                for (i in guts.indices) {
                    val m1 = (guts[i].start + guts[i].end) / 2.0
                    for (j in i + 1 until guts.size) {
                        val m2 = (guts[j].start + guts[j].end) / 2.0
                        bestEnd = maxOf(bestEnd, evalPairDirect(lines, startIdx, l, r, m1, m2))
                    }
                }
            }
            for (g in guts) {
                val mid = (g.start + g.end) / 2.0
                bestEnd = maxOf(bestEnd, evalSingleDirect(lines, startIdx, l, r, mid))
            }
            return bestEnd
        }

        val zoneStats = if (guts.size > 4) computeZoneStats(lines, lineIsLong, startIdx, r, guts) else null
        var bestEnd = -1

        if (guts.size >= 2) {
            val validLeft = ArrayList<Int>(guts.size)
            val validRight = ArrayList<Int>(guts.size)
            for (i in guts.indices) {
                if (zoneStats == null || zoneStats.canBeLeftOfPair(i)) validLeft.add(i)
                if (zoneStats == null || zoneStats.canBeRightOfPair(i)) validRight.add(i)
            }
            val usePairCache = validLeft.size * validRight.size <= 6
            for (i in validLeft) {
                val g1 = guts[i]
                for (j in validRight) {
                    if (j <= i) continue
                    val g2 = guts[j]
                    val found = if (usePairCache) {
                        queryOrBuildPairCache(startIdx, r, g1, g2).findRightmostValid(startIdx, l, r)
                    } else {
                        evalPairDirect(
                            lines,
                            startIdx,
                            l,
                            r,
                            (g1.start + g1.end) / 2.0,
                            (g2.start + g2.end) / 2.0,
                        )
                    }
                    if (found > bestEnd) bestEnd = found
                }
            }
        }

        val singleCandidates = ArrayList<Int>(guts.size)
        for (i in guts.indices) {
            if (zoneStats == null || zoneStats.canBeSingleGutter(i)) singleCandidates.add(i)
        }
        val useSingleCache = singleCandidates.size <= 6
        for (i in singleCandidates) {
            val g = guts[i]
            val found = if (useSingleCache) {
                queryOrBuildSingleCache(startIdx, r, g).findRightmostValid(startIdx, l, r)
            } else {
                evalSingleDirect(lines, startIdx, l, r, (g.start + g.end) / 2.0)
            }
            if (found > bestEnd) bestEnd = found
        }
        return bestEnd
    }

    private fun queryOrBuildSingleCache(startIdx: Int, r: Int, g: Interval): SingleGutterCache {
        var supersedeIdx = -1
        for (idx in singleCaches.indices) {
            val c = singleCaches[idx]
            if (c.mid > g.start && c.mid < g.end) {
                if (c.baseIdx <= startIdx && c.endIdx >= r) return c
                supersedeIdx = idx
            }
        }
        val built = SingleGutterCache(lines, startIdx, r, (g.start + g.end) / 2.0)
        if (supersedeIdx >= 0) {
            singleCaches[supersedeIdx] = built
        } else {
            if (singleCaches.size >= 8) singleCaches.removeAt(0)
            singleCaches.add(built)
        }
        return built
    }

    private fun queryOrBuildPairCache(
        startIdx: Int,
        r: Int,
        g1: Interval,
        g2: Interval,
    ): PairGutterCache {
        var supersedeIdx = -1
        for (idx in pairCaches.indices) {
            val c = pairCaches[idx]
            if (c.mid1 > g1.start && c.mid1 < g1.end && c.mid2 > g2.start && c.mid2 < g2.end) {
                if (c.baseIdx <= startIdx && c.endIdx >= r) return c
                supersedeIdx = idx
            }
        }
        val built = PairGutterCache(
            lines,
            startIdx,
            r,
            (g1.start + g1.end) / 2.0,
            (g2.start + g2.end) / 2.0,
        )
        if (supersedeIdx >= 0) {
            pairCaches[supersedeIdx] = built
        } else {
            if (pairCaches.size >= 8) pairCaches.removeAt(0)
            pairCaches.add(built)
        }
        return built
    }
}

private class ZoneFilterStats(
    private val pairedAcross: IntArray,
    private val leftCount: IntArray,
    private val rightCount: IntArray,
    private val leftLongUpper: IntArray,
    private val rightLongUpper: IntArray,
) {
    fun canBeLeftOfPair(g: Int): Boolean =
        pairedAcross[g] >= 3 && leftCount[g] >= 3 && leftLongUpper[g] >= 2

    fun canBeRightOfPair(g: Int): Boolean =
        pairedAcross[g] >= 3 && rightCount[g] >= 3 && rightLongUpper[g] >= 2

    fun canBeSingleGutter(g: Int): Boolean =
        canBeLeftOfPair(g) && rightCount[g] >= 3 && rightLongUpper[g] >= 2
}

private fun computeZoneStats(
    lines: List<PdfLine>,
    lineIsLong: BooleanArray,
    startIdx: Int,
    endIdx: Int,
    gutters: List<Interval>,
): ZoneFilterStats {
    val gCount = gutsSize(gutters)
    val mids = DoubleArray(gCount) { (gutters[it].start + gutters[it].end) / 2.0 }
    val numZones = gCount + 1
    val pairedDiff = IntArray(numZones)
    val minHist = IntArray(numZones)
    val maxHist = IntArray(numZones)
    val minLongHist = IntArray(numZones)
    val maxLongHist = IntArray(numZones)

    for (t in startIdx..endIdx) {
        var minZ = numZones
        var maxZ = -1
        for (span in lines[t].spans) {
            if (span.isGapSpace || span.text.isBlank()) continue
            val center = (span.x + span.endX) / 2.0
            var lo = 0
            var hi = gCount
            while (lo < hi) {
                val mid = (lo + hi) ushr 1
                if (center >= mids[mid]) lo = mid + 1 else hi = mid
            }
            if (lo < minZ) minZ = lo
            if (lo > maxZ) maxZ = lo
        }
        if (minZ <= maxZ) {
            minHist[minZ]++
            maxHist[maxZ]++
            if (lineIsLong[t]) {
                minLongHist[minZ]++
                maxLongHist[maxZ]++
            }
            pairedDiff[minZ]++
            pairedDiff[maxZ]--
        }
    }

    val pairedAcross = IntArray(gCount)
    val leftCount = IntArray(gCount)
    val leftLongUpper = IntArray(gCount)
    var runPaired = 0
    var runLeft = 0
    var runLeftLong = 0
    for (g in 0 until gCount) {
        runPaired += pairedDiff[g]
        runLeft += minHist[g]
        runLeftLong += minLongHist[g]
        pairedAcross[g] = runPaired
        leftCount[g] = runLeft
        leftLongUpper[g] = runLeftLong
    }

    val rightCount = IntArray(gCount)
    val rightLongUpper = IntArray(gCount)
    var runRight = 0
    var runRightLong = 0
    for (g in gCount - 1 downTo 0) {
        runRight += maxHist[g + 1]
        runRightLong += maxLongHist[g + 1]
        rightCount[g] = runRight
        rightLongUpper[g] = runRightLong
    }
    return ZoneFilterStats(pairedAcross, leftCount, rightCount, leftLongUpper, rightLongUpper)
}

private fun gutsSize(gutters: List<Interval>): Int = gutters.size

private fun evalSingleDirect(
    lines: List<PdfLine>,
    startIdx: Int,
    l: Int,
    r: Int,
    mid: Double,
): Int {
    val b0 = ArrayList<PdfLineSpan>(8)
    val b1 = ArrayList<PdfLineSpan>(8)
    var paired = 0
    var s0 = 0
    var s1 = 0
    var l0 = 0
    var l1 = 0
    var bestEnd = -1
    for (t in startIdx..r) {
        b0.clear()
        b1.clear()
        for (span in lines[t].spans) {
            if (span.isGapSpace || span.text.isBlank()) continue
            val center = (span.x + span.endX) / 2.0
            if (center < mid) b0.add(span) else b1.add(span)
        }
        if (b0.isNotEmpty() && b1.isNotEmpty()) paired++
        if (b0.isNotEmpty()) {
            s0++
            if (trimmedSubLineLength(b0) >= 25) l0++
        }
        if (b1.isNotEmpty()) {
            s1++
            if (trimmedSubLineLength(b1) >= 25) l1++
        }
        if (t >= l && paired >= 3 && s0 >= 3 && s1 >= 3 && 2 * l0 >= s0 && 2 * l1 >= s1) {
            bestEnd = t
        }
    }
    return bestEnd
}

private fun evalPairDirect(
    lines: List<PdfLine>,
    startIdx: Int,
    l: Int,
    r: Int,
    mid1: Double,
    mid2: Double,
): Int {
    val b0 = ArrayList<PdfLineSpan>(8)
    val b1 = ArrayList<PdfLineSpan>(8)
    val b2 = ArrayList<PdfLineSpan>(8)
    var p0 = 0
    var p1 = 0
    var s0 = 0
    var s1 = 0
    var s2 = 0
    var l0 = 0
    var l1 = 0
    var l2 = 0
    var bestEnd = -1
    for (t in startIdx..r) {
        b0.clear()
        b1.clear()
        b2.clear()
        for (span in lines[t].spans) {
            if (span.isGapSpace || span.text.isBlank()) continue
            val center = (span.x + span.endX) / 2.0
            when {
                center < mid1 -> b0.add(span)
                center < mid2 -> b1.add(span)
                else -> b2.add(span)
            }
        }
        if (b0.isNotEmpty() && b1.isNotEmpty()) p0++
        if (b1.isNotEmpty() && b2.isNotEmpty()) p1++
        if (b0.isNotEmpty()) {
            s0++
            if (trimmedSubLineLength(b0) >= 25) l0++
        }
        if (b1.isNotEmpty()) {
            s1++
            if (trimmedSubLineLength(b1) >= 25) l1++
        }
        if (b2.isNotEmpty()) {
            s2++
            if (trimmedSubLineLength(b2) >= 25) l2++
        }
        if (t >= l && p0 >= 3 && p1 >= 3 && s0 >= 3 && s1 >= 3 && s2 >= 3 &&
            2 * l0 >= s0 && 2 * l1 >= s1 && 2 * l2 >= s2
        ) {
            bestEnd = t
        }
    }
    return bestEnd
}

private class ScoredGutterChoice(
    val i: Int,
    val j: Int,
    val score: Double,
)

private fun selectAndBuildBestColumns(
    lines: List<PdfLine>,
    lineIsLong: BooleanArray,
    startIdx: Int,
    endIdx: Int,
    gutters: List<Interval>,
): List<List<PdfLine>>? {
    val zoneStats = if (gutters.size > 4) computeZoneStats(lines, lineIsLong, startIdx, endIdx, gutters) else null

    // Try 3 columns (2 gutters) before 2 columns (1 gutter).
    if (gutters.size >= 2) {
        val pairs = ArrayList<ScoredGutterChoice>()
        for (i in gutsIndices(gutters)) {
            if (zoneStats != null && !zoneStats.canBeLeftOfPair(i)) continue
            val wi = gutters[i].end - gutters[i].start
            for (j in i + 1 until gutters.size) {
                if (zoneStats != null && !zoneStats.canBeRightOfPair(j)) continue
                pairs.add(ScoredGutterChoice(i, j, wi + (gutters[j].end - gutters[j].start)))
            }
        }
        pairs.sortWith(
            compareByDescending<ScoredGutterChoice> { it.score }
                .thenBy { it.i }
                .thenBy { it.j }
        )
        for (cand in pairs) {
            val g1 = gutters[cand.i]
            val g2 = gutters[cand.j]
            val mids = doubleArrayOf((g1.start + g1.end) / 2.0, (g2.start + g2.end) / 2.0)
            if (isBandSplitValid(lines, startIdx, endIdx, mids)) {
                return buildSplitBandColumns(lines, startIdx, endIdx, mids)
            }
        }
    }

    val singles = ArrayList<ScoredGutterChoice>(gutters.size)
    for (i in gutsIndices(gutters)) {
        if (zoneStats != null && !zoneStats.canBeSingleGutter(i)) continue
        singles.add(ScoredGutterChoice(i, -1, gutters[i].end - gutters[i].start))
    }
    singles.sortWith(compareByDescending<ScoredGutterChoice> { it.score }.thenBy { it.i })
    for (cand in singles) {
        val g = gutters[cand.i]
        val mids = doubleArrayOf((g.start + g.end) / 2.0)
        if (isBandSplitValid(lines, startIdx, endIdx, mids)) {
            return buildSplitBandColumns(lines, startIdx, endIdx, mids)
        }
    }
    return null
}

private fun gutsIndices(gutters: List<Interval>): IntRange = gutters.indices

private fun isBandSplitValid(
    lines: List<PdfLine>,
    startIdx: Int,
    endIdx: Int,
    mids: DoubleArray,
): Boolean {
    val numCols = mids.size + 1
    val buckets = Array(numCols) { ArrayList<PdfLineSpan>(8) }
    val pairedCounts = IntArray(mids.size)
    val colSizes = IntArray(numCols)
    val colLongs = IntArray(numCols)

    for (idx in startIdx..endIdx) {
        for (c in 0 until numCols) buckets[c].clear()
        for (span in lines[idx].spans) {
            if (span.isGapSpace || span.text.isBlank()) continue
            val center = (span.x + span.endX) / 2.0
            var col = 0
            while (col < mids.size && center >= mids[col]) col++
            buckets[col].add(span)
        }
        for (g in mids.indices) {
            if (buckets[g].isNotEmpty() && buckets[g + 1].isNotEmpty()) pairedCounts[g]++
        }
        for (c in 0 until numCols) {
            if (buckets[c].isNotEmpty()) {
                colSizes[c]++
                if (trimmedSubLineLength(buckets[c]) >= 25) colLongs[c]++
            }
        }
    }
    for (g in pairedCounts.indices) {
        if (pairedCounts[g] < 3) return false
    }
    for (c in 0 until numCols) {
        if (colSizes[c] < 3 || 2 * colLongs[c] < colSizes[c]) return false
    }
    return true
}

private fun buildSplitBandColumns(
    lines: List<PdfLine>,
    startIdx: Int,
    endIdx: Int,
    mids: DoubleArray,
): List<List<PdfLine>> {
    val numCols = mids.size + 1
    val cols = List(numCols) { ArrayList<PdfLine>(endIdx - startIdx + 1) }
    val buckets = Array(numCols) { ArrayList<PdfLineSpan>(8) }
    for (idx in startIdx..endIdx) {
        val line = lines[idx]
        for (c in 0 until numCols) buckets[c].clear()
        for (span in line.spans) {
            if (span.isGapSpace || span.text.isBlank()) continue
            val center = (span.x + span.endX) / 2.0
            var col = 0
            while (col < mids.size && center >= mids[col]) col++
            buckets[col].add(span)
        }
        for (c in 0 until numCols) {
            val sub = buildSubLineForColumn(buckets[c], line)
            if (sub != null) cols[c].add(sub)
        }
    }
    return cols
}

private fun trimmedLineLength(line: PdfLine): Int {
    val t = line.text
    var start = 0
    while (start < t.length && t[start].isWhitespace()) start++
    if (start == t.length) return 0
    var end = t.length - 1
    while (end > start && t[end].isWhitespace()) end--
    return end - start + 1
}

private fun trimmedSubLineLength(spans: List<PdfLineSpan>): Int {
    val firstText = spans[0].text
    var leadWs = 0
    while (leadWs < firstText.length && firstText[leadWs].isWhitespace()) leadWs++
    val lastText = spans[spans.lastIndex].text
    var trailWs = 0
    var lastIdx = lastText.length - 1
    while (lastIdx >= 0 && lastText[lastIdx].isWhitespace()) {
        trailWs++
        lastIdx--
    }
    var totalLen = 0
    for (i in spans.indices) {
        val cur = spans[i]
        totalLen += cur.text.length
        if (i > 0) {
            val prev = spans[i - 1]
            val gap = cur.x - prev.endX
            val minSize = minOf(prev.fontSize, cur.fontSize).coerceAtLeast(1.0)
            val prevEndsWs = prev.text.lastOrNull()?.isWhitespace() == true
            val curStartsWs = cur.text.firstOrNull()?.isWhitespace() == true
            if (!prevEndsWs && !curStartsWs && gap >= 0.20 * minSize) {
                totalLen++
            }
        }
    }
    return totalLen - leadWs - trailWs
}

private fun buildSubLineForColumn(spans: List<PdfLineSpan>, original: PdfLine): PdfLine? {
    if (spans.isEmpty()) return null
    val pieces = ArrayList<TrimmedPiece>(spans.size)
    for (it in spans) {
        pieces.add(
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
