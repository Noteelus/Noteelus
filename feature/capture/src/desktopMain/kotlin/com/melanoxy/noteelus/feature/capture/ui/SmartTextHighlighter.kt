package com.melanoxy.noteelus.feature.capture.ui

import com.melanoxy.noteelus.core.platform.ImageTextBox
import com.melanoxy.noteelus.core.platform.ImageTextLine
import com.melanoxy.noteelus.feature.capture.data.AnnotationStrokeSize
import com.melanoxy.noteelus.feature.capture.data.ScreenshotAnnotation
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private const val MIN_TEXT_BOX_DIM = 0.001f

internal data class HighlightBrushPreview(
    val centerX: Float,
    val top: Float,
    val bottom: Float,
    val snappedToText: Boolean,
) {
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
}

internal fun defaultHighlightHeightNorm(strokeSize: AnnotationStrokeSize): Float = when (strokeSize) {
    AnnotationStrokeSize.THIN -> 0.022f
    AnnotationStrokeSize.MEDIUM -> 0.036f
    AnnotationStrokeSize.THICK -> 0.056f
    AnnotationStrokeSize.EXTRA -> 0.082f
}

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
        val padY = (b.height * 0.18f).coerceIn(0.002f, 0.018f)
        val padX = (b.height * 0.35f).coerceIn(0.005f, 0.025f)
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

internal fun computeHighlightBrushPreview(
    nx: Float,
    ny: Float,
    lines: List<ImageTextLine>,
    strokeSize: AnnotationStrokeSize,
    freeBoxMode: Boolean = false,
): HighlightBrushPreview? {
    if (freeBoxMode) return null
    val lineIdx = findTextLineAt(nx, ny, lines)
    if (lineIdx != null) {
        val line = lines[lineIdx]
        val padY = (line.bounds.height * 0.12f).coerceIn(0.002f, 0.012f)
        return HighlightBrushPreview(
            centerX = nx,
            top = (line.bounds.top - padY).coerceIn(0f, 1f),
            bottom = (line.bounds.bottom + padY).coerceIn(0f, 1f),
            snappedToText = true,
        )
    }
    val halfH = defaultHighlightHeightNorm(strokeSize) * 0.5f
    return HighlightBrushPreview(
        centerX = nx,
        top = (ny - halfH).coerceIn(0f, 1f),
        bottom = (ny + halfH).coerceIn(0f, 1f),
        snappedToText = false,
    )
}

internal fun computeHighlighterBandStroke(
    startX: Float,
    startY: Float,
    endX: Float,
    endY: Float,
    anchorTop: Float,
    anchorBottom: Float,
    snappedToText: Boolean,
    baseW: Float,
    baseH: Float,
    colorArgb: Int,
    strokeRatio: Float,
    id: Long,
): ScreenshotAnnotation.Highlight {
    val bandH = (anchorBottom - anchorTop).coerceAtLeast(0.004f)
    if (!snappedToText && abs(endY - startY) > bandH * 0.85f) {
        return ScreenshotAnnotation.Highlight(
            left = min(startX, endX).coerceIn(0f, 1f),
            top = min(startY, endY).coerceIn(0f, 1f),
            right = max(startX, endX).coerceIn(0f, 1f),
            bottom = max(startY, endY).coerceIn(0f, 1f),
            colorArgb = colorArgb,
            strokeRatio = strokeRatio,
            id = id,
        )
    }
    val capHalfWNorm = ((bandH * baseH * 0.18f) / baseW.coerceAtLeast(1f)).coerceIn(0.002f, 0.03f)
    return ScreenshotAnnotation.Highlight(
        left = (min(startX, endX) - capHalfWNorm).coerceIn(0f, 1f),
        top = anchorTop.coerceIn(0f, 1f),
        right = (max(startX, endX) + capHalfWNorm).coerceIn(0f, 1f),
        bottom = anchorBottom.coerceIn(0f, 1f),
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
    val padY = (lineH * 0.12f).coerceIn(0.002f, 0.012f)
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
