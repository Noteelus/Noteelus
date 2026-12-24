package com.melanoxy.noteelus.feature.capture.ui

import com.melanoxy.noteelus.core.platform.ImageTextBox
import com.melanoxy.noteelus.core.platform.ImageTextLine
import com.melanoxy.noteelus.feature.capture.data.ScreenshotAnnotation
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private const val MIN_TEXT_BOX_DIM = 0.001f

internal fun normalizeTextLinesForHighlighting(rawLines: List<ImageTextLine>): List<ImageTextLine> {
    val valid = rawLines.mapNotNull { line ->
        val segs = line.segments.filter { it.width > MIN_TEXT_BOX_DIM && it.height > MIN_TEXT_BOX_DIM }
        val bounds = line.bounds
        if (bounds.width <= MIN_TEXT_BOX_DIM || bounds.height <= MIN_TEXT_BOX_DIM) return@mapNotNull null
        ImageTextLine(
            bounds = bounds,
            segments = if (segs.isNotEmpty()) segs.sortedBy { it.left } else listOf(bounds),
        )
    }.sortedWith(compareBy<ImageTextLine> { it.bounds.centerY }.thenBy { it.bounds.left })

    if (valid.isEmpty()) return emptyList()

    val merged = mutableListOf<ImageTextLine>()
    for (candidate in valid) {
        val mergeIndex = merged.indexOfLast { existing -> canMergeIntoRow(existing, candidate) }
        if (mergeIndex >= 0) {
            merged[mergeIndex] = mergeLinePair(merged[mergeIndex], candidate)
        } else {
            merged += candidate
        }
    }

    return merged.map { line ->
        val sortedSegs = line.segments.sortedBy { it.left }
        line.copy(segments = sortedSegs)
    }.sortedWith(compareBy<ImageTextLine> { it.bounds.centerY }.thenBy { it.bounds.left })
}

private fun canMergeIntoRow(a: ImageTextLine, b: ImageTextLine): Boolean {
    val ba = a.bounds
    val bb = b.bounds
    val minH = min(ba.height, bb.height)
    val maxH = max(ba.height, bb.height)
    if (minH <= MIN_TEXT_BOX_DIM) return false
    if (maxH > minH * 1.75f) return false
    val overlapY = min(ba.bottom, bb.bottom) - max(ba.top, bb.top)
    if (overlapY < minH * 0.50f) return false

    val gap = max(bb.left - ba.right, ba.left - bb.right)
    return gap in (-minH * 0.5f)..(maxH * 3.5f)
}

private fun mergeLinePair(a: ImageTextLine, b: ImageTextLine): ImageTextLine {
    val orderedFirst = if (a.bounds.left <= b.bounds.left) a else b
    val orderedSecond = if (a.bounds.left <= b.bounds.left) b else a
    val wordOffset = (orderedFirst.segments.maxOfOrNull { it.wordIndex } ?: -1) + 1
    val shiftedSecond = orderedSecond.segments.map { it.copy(wordIndex = it.wordIndex + wordOffset) }
    val allSegs = (orderedFirst.segments + shiftedSecond).sortedBy { it.left }
    val combinedBounds = ImageTextBox(
        left = min(a.bounds.left, b.bounds.left),
        top = min(a.bounds.top, b.bounds.top),
        right = max(a.bounds.right, b.bounds.right),
        bottom = max(a.bounds.bottom, b.bounds.bottom),
    )
    return ImageTextLine(bounds = combinedBounds, segments = allSegs)
}

internal fun findTextLineAt(
    nx: Float,
    ny: Float,
    lines: List<ImageTextLine>,
): Int? {
    var bestIdx: Int? = null
    var bestDistY = Float.MAX_VALUE
    var bestDistX = Float.MAX_VALUE

    for (i in lines.indices) {
        val b = lines[i].bounds
        val padY = (b.height * 0.22f).coerceIn(0.003f, 0.025f)
        val padX = (b.height * 0.45f).coerceIn(0.006f, 0.035f)
        if (ny < b.top - padY || ny > b.bottom + padY) continue
        if (nx < b.left - padX || nx > b.right + padX) continue
        val distY = abs(ny - b.centerY)
        val distX = when {
            nx < b.left -> b.left - nx
            nx > b.right -> nx - b.right
            else -> 0f
        }
        if (distY < bestDistY || (abs(distY - bestDistY) < 1e-4f && distX < bestDistX)) {
            bestIdx = i
            bestDistY = distY
            bestDistX = distX
        }
    }
    return bestIdx
}

internal fun computeSmartTextHighlights(
    startX: Float,
    startY: Float,
    endX: Float,
    endY: Float,
    anchorLineIndex: Int,
    lines: List<ImageTextLine>,
    colorArgb: Int,
    strokeRatio: Float,
    baseId: Long,
): List<ScreenshotAnnotation.Highlight> {
    if (anchorLineIndex !in lines.indices) return emptyList()
    val anchorLine = lines[anchorLineIndex]
    val endLineIndex = resolveEndLineIndex(endX, endY, anchorLineIndex, anchorLine, lines)

    if (endLineIndex == anchorLineIndex) {
        val hl = snapHorizontalSpanOnLine(
            line = anchorLine,
            x0 = startX,
            x1 = endX,
            colorArgb = colorArgb,
            strokeRatio = strokeRatio,
            id = baseId,
        )
        return listOfNotNull(hl)
    }

    val forward = endLineIndex > anchorLineIndex
    val firstIdx = if (forward) anchorLineIndex else endLineIndex
    val lastIdx = if (forward) endLineIndex else anchorLineIndex
    val firstX = if (forward) startX else endX
    val lastX = if (forward) endX else startX
    val firstLine = lines[firstIdx]
    val lastLine = lines[lastIdx]
    val maxH = max(firstLine.bounds.height, lastLine.bounds.height)
    val envLeft = min(firstLine.bounds.left, lastLine.bounds.left) - maxH * 2.5f
    val envRight = max(firstLine.bounds.right, lastLine.bounds.right) + maxH * 2.5f

    val result = mutableListOf<ScreenshotAnnotation.Highlight>()
    for (idx in firstIdx..lastIdx) {
        val line = lines[idx]
        if (idx != firstIdx && idx != lastIdx) {
            val overlapsEnvelope = line.bounds.right >= envLeft && line.bounds.left <= envRight
            if (!overlapsEnvelope) continue
        }
        val (x0, x1) = when (idx) {
            firstIdx -> firstX to line.bounds.right
            lastIdx -> line.bounds.left to lastX
            else -> line.bounds.left to line.bounds.right
        }
        snapHorizontalSpanOnLine(
            line = line,
            x0 = x0,
            x1 = x1,
            colorArgb = colorArgb,
            strokeRatio = strokeRatio,
            id = baseId + result.size,
        )?.let { result += it }
    }
    return result
}

private fun resolveEndLineIndex(
    endX: Float,
    endY: Float,
    anchorLineIndex: Int,
    anchorLine: ImageTextLine,
    lines: List<ImageTextLine>,
): Int {
    findTextLineAt(endX, endY, lines)?.let { return it }

    val anchorPadY = (anchorLine.bounds.height * 0.22f).coerceIn(0.003f, 0.025f)
    if (endY in (anchorLine.bounds.top - anchorPadY)..(anchorLine.bounds.bottom + anchorPadY)) {
        return anchorLineIndex
    }

    val maxDistY = max(anchorLine.bounds.height * 2.5f, 0.08f)
    val colLeft = min(anchorLine.bounds.left, endX)
    val colRight = max(anchorLine.bounds.right, endX)
    var bestIdx: Int? = null
    var bestDistY = Float.MAX_VALUE

    for (i in lines.indices) {
        val b = lines[i].bounds
        val overlapsCol = b.right >= colLeft - b.height && b.left <= colRight + b.height
        if (!overlapsCol) continue
        val distY = abs(endY - b.centerY)
        if (distY <= maxDistY && distY < bestDistY) {
            bestIdx = i
            bestDistY = distY
        }
    }
    return bestIdx ?: anchorLineIndex
}

private fun snapHorizontalSpanOnLine(
    line: ImageTextLine,
    x0: Float,
    x1: Float,
    colorArgb: Int,
    strokeRatio: Float,
    id: Long,
): ScreenshotAnnotation.Highlight? {
    val lineH = line.bounds.height
    val padX = (lineH * 0.14f).coerceIn(0.0015f, 0.012f)
    val padY = (lineH * 0.08f).coerceIn(0.001f, 0.008f)
    val top = (line.bounds.top - padY).coerceIn(0f, 1f)
    val bottom = (line.bounds.bottom + padY).coerceIn(0f, 1f)
    if (bottom <= top) return null

    val dragMinX = min(x0, x1)
    val dragMaxX = max(x0, x1)
    val segs = line.segments.ifEmpty { listOf(line.bounds) }
    val centeredHits = segs.filter { it.centerX in dragMinX..dragMaxX }
    val hits = centeredHits.ifEmpty {
        segs.filter { it.right >= dragMinX && it.left <= dragMaxX }
    }

    val left: Float
    val right: Float
    if (hits.isNotEmpty()) {
        left = (hits.minOf { it.left } - padX).coerceIn(0f, 1f)
        right = (hits.maxOf { it.right } + padX).coerceIn(0f, 1f)
    } else {
        val caretW = (lineH * 0.14f).coerceIn(0.002f, 0.012f)
        val anchorX = x0.coerceIn(line.bounds.left, line.bounds.right)
        left = (anchorX - caretW * 0.5f).coerceIn(0f, 1f)
        right = (anchorX + caretW * 0.5f).coerceIn(0f, 1f)
    }
    if (right <= left) return null

    return ScreenshotAnnotation.Highlight(
        left = left,
        top = top,
        right = right,
        bottom = bottom,
        colorArgb = colorArgb,
        strokeRatio = strokeRatio,
        id = id,
    )
}

internal fun computeWordHighlightAt(
    nx: Float,
    ny: Float,
    lines: List<ImageTextLine>,
    colorArgb: Int,
    strokeRatio: Float,
    id: Long,
): ScreenshotAnnotation.Highlight? {
    val lineIdx = findTextLineAt(nx, ny, lines) ?: return null
    val line = lines[lineIdx]
    val lineH = line.bounds.height
    val segs = line.segments.ifEmpty { listOf(line.bounds) }

    val hitSeg = segs.firstOrNull { nx in it.left..it.right }
        ?: segs.minByOrNull { abs(nx - it.centerX) }
            ?.takeIf { abs(nx - it.centerX) <= lineH * 0.6f }
        ?: return null

    val wordSegs = segs.filter { it.wordIndex == hitSeg.wordIndex }.ifEmpty { listOf(hitSeg) }
    val padX = (lineH * 0.14f).coerceIn(0.0015f, 0.012f)
    val padY = (lineH * 0.08f).coerceIn(0.001f, 0.008f)
    val left = (wordSegs.minOf { it.left } - padX).coerceIn(0f, 1f)
    val right = (wordSegs.maxOf { it.right } + padX).coerceIn(0f, 1f)
    val top = (line.bounds.top - padY).coerceIn(0f, 1f)
    val bottom = (line.bounds.bottom + padY).coerceIn(0f, 1f)
    if (right <= left || bottom <= top) return null

    return ScreenshotAnnotation.Highlight(
        left = left,
        top = top,
        right = right,
        bottom = bottom,
        colorArgb = colorArgb,
        strokeRatio = strokeRatio,
        id = id,
    )
}
