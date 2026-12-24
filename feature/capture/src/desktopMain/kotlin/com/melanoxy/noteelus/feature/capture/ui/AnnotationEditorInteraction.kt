package com.melanoxy.noteelus.feature.capture.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.melanoxy.noteelus.feature.capture.data.AnnotationStrokeSize
import com.melanoxy.noteelus.feature.capture.data.AnnotationTool
import com.melanoxy.noteelus.feature.capture.data.FreehandPoint
import com.melanoxy.noteelus.feature.capture.data.ScreenshotAnnotation
import com.melanoxy.noteelus.feature.capture.data.ScreenshotAnnotationRenderer
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal enum class AnnotationDragMode {
    MOVE,
    RESIZE_TL,
    RESIZE_TR,
    RESIZE_BL,
    RESIZE_BR,
    ARROW_START,
    ARROW_MID,
    ARROW_END,
}

internal data class ActiveAnnotationDrag(
    val annotationId: Long,
    val mode: AnnotationDragMode,
    val startNorm: Offset,
    val original: ScreenshotAnnotation,
)

internal fun isEditableColorAnnotation(ann: ScreenshotAnnotation): Boolean = when (ann) {
    is ScreenshotAnnotation.Arrow,
    is ScreenshotAnnotation.Rectangle,
    is ScreenshotAnnotation.Highlight,
    is ScreenshotAnnotation.Freehand,
    is ScreenshotAnnotation.TextLabel,
    is ScreenshotAnnotation.StepBadge -> true
    is ScreenshotAnnotation.Blur,
    is ScreenshotAnnotation.ImageOverlay -> false
}

internal fun resolveSelectionAfterCanvasTap(
    activeTool: AnnotationTool,
    selectedId: Long?,
    hit: ActiveAnnotationDrag?,
): Long? = when (activeTool) {
    AnnotationTool.SELECT -> hit?.annotationId
    AnnotationTool.ARROW,
    AnnotationTool.RECTANGLE,
    AnnotationTool.HIGHLIGHT,
    AnnotationTool.BLUR -> {
        if (selectedId != null && hit?.annotationId == selectedId) selectedId else null
    }
    AnnotationTool.FREEHAND,
    AnnotationTool.TEXT,
    AnnotationTool.STEP_BADGE -> null
}

internal fun recolorAnnotation(ann: ScreenshotAnnotation, colorArgb: Int): ScreenshotAnnotation = when (ann) {
    is ScreenshotAnnotation.Arrow -> ann.copy(colorArgb = colorArgb)
    is ScreenshotAnnotation.Rectangle -> ann.copy(colorArgb = colorArgb)
    is ScreenshotAnnotation.Highlight -> ann.copy(colorArgb = colorArgb)
    is ScreenshotAnnotation.Freehand -> ann.copy(colorArgb = colorArgb)
    is ScreenshotAnnotation.TextLabel -> ann.copy(colorArgb = colorArgb)
    is ScreenshotAnnotation.StepBadge -> ann.copy(colorArgb = colorArgb)
    is ScreenshotAnnotation.Blur,
    is ScreenshotAnnotation.ImageOverlay -> ann
}

internal fun resizeAnnotationStroke(ann: ScreenshotAnnotation, strokeSize: AnnotationStrokeSize): ScreenshotAnnotation =
    when (ann) {
        is ScreenshotAnnotation.Arrow -> ann.copy(strokeRatio = strokeSize.strokeRatioFor(AnnotationTool.ARROW))
        is ScreenshotAnnotation.Rectangle -> ann.copy(strokeRatio = strokeSize.strokeRatioFor(AnnotationTool.RECTANGLE))
        is ScreenshotAnnotation.Blur -> ann.copy(strokeRatio = strokeSize.strokeRatioFor(AnnotationTool.BLUR))
        is ScreenshotAnnotation.Freehand -> ann.copy(strokeRatio = strokeSize.strokeRatioFor(AnnotationTool.FREEHAND))
        is ScreenshotAnnotation.TextLabel -> ann.copy(strokeRatio = strokeSize.strokeRatioFor(AnnotationTool.TEXT))
        is ScreenshotAnnotation.StepBadge -> ann.copy(strokeRatio = strokeSize.strokeRatioFor(AnnotationTool.STEP_BADGE))
        is ScreenshotAnnotation.Highlight,
        is ScreenshotAnnotation.ImageOverlay -> ann
    }

internal fun hitTestSelectedAnnotationHandles(
    screenPt: Offset,
    annotations: List<ScreenshotAnnotation>,
    selectedId: Long?,
    baseW: Float,
    baseH: Float,
    scale: Float,
    originX: Float,
    originY: Float,
    handleHitPx: Float,
): ActiveAnnotationDrag? {
    if (selectedId == null) return null
    val sel = annotations.lastOrNull { it.id == selectedId } ?: return null
    fun toScreen(nx: Float, ny: Float) = Offset(originX + nx * baseW * scale, originY + ny * baseH * scale)

    return when (sel) {
        is ScreenshotAnnotation.Arrow -> {
            val (mx, my) = sel.curveMidpoint()
            val candidates = listOf(
                AnnotationDragMode.ARROW_END to toScreen(sel.endX, sel.endY),
                AnnotationDragMode.ARROW_START to toScreen(sel.startX, sel.startY),
                AnnotationDragMode.ARROW_MID to toScreen(mx, my),
            )
            candidates
                .map { (mode, pt) -> mode to (screenPt - pt).getDistance() }
                .filter { it.second <= handleHitPx }
                .minByOrNull { it.second }
                ?.let { (mode, _) -> ActiveAnnotationDrag(sel.id, mode, Offset.Zero, sel) }
        }
        is ScreenshotAnnotation.ImageOverlay ->
            hitTestBoxCorners(screenPt, sel.id, sel, sel.left, sel.top, sel.right, sel.bottom, ::toScreen, handleHitPx)
        is ScreenshotAnnotation.Rectangle ->
            hitTestBoxCorners(screenPt, sel.id, sel, sel.left, sel.top, sel.right, sel.bottom, ::toScreen, handleHitPx)
        is ScreenshotAnnotation.Highlight ->
            hitTestBoxCorners(screenPt, sel.id, sel, sel.left, sel.top, sel.right, sel.bottom, ::toScreen, handleHitPx)
        is ScreenshotAnnotation.Blur ->
            hitTestBoxCorners(screenPt, sel.id, sel, sel.left, sel.top, sel.right, sel.bottom, ::toScreen, handleHitPx)
        is ScreenshotAnnotation.Freehand,
        is ScreenshotAnnotation.TextLabel,
        is ScreenshotAnnotation.StepBadge -> null
    }
}

private fun hitTestBoxCorners(
    screenPt: Offset,
    id: Long,
    original: ScreenshotAnnotation,
    rawL: Float,
    rawT: Float,
    rawR: Float,
    rawB: Float,
    toScreen: (Float, Float) -> Offset,
    handleHitPx: Float,
): ActiveAnnotationDrag? {
    val l = min(rawL, rawR)
    val t = min(rawT, rawB)
    val r = max(rawL, rawR)
    val b = max(rawT, rawB)
    val candidates = listOf(
        AnnotationDragMode.RESIZE_TL to toScreen(l, t),
        AnnotationDragMode.RESIZE_TR to toScreen(r, t),
        AnnotationDragMode.RESIZE_BL to toScreen(l, b),
        AnnotationDragMode.RESIZE_BR to toScreen(r, b),
    )
    return candidates
        .map { (mode, pt) -> mode to (screenPt - pt).getDistance() }
        .filter { it.second <= handleHitPx }
        .minByOrNull { it.second }
        ?.let { (mode, _) -> ActiveAnnotationDrag(id, mode, Offset.Zero, original) }
}

internal fun hitTestAnyAnnotation(
    screenPt: Offset,
    annotations: List<ScreenshotAnnotation>,
    selectedId: Long?,
    baseW: Float,
    baseH: Float,
    baseMinDim: Float,
    scale: Float,
    originX: Float,
    originY: Float,
    handleHitPx: Float,
    strokeHitPadPx: Float,
    textLabelBounds: Map<Long, Rect> = emptyMap(),
): ActiveAnnotationDrag? {
    // 1. Handles of currently selected annotation always win
    hitTestSelectedAnnotationHandles(
        screenPt = screenPt,
        annotations = annotations,
        selectedId = selectedId,
        baseW = baseW,
        baseH = baseH,
        scale = scale,
        originX = originX,
        originY = originY,
        handleHitPx = handleHitPx,
    )?.let { return it }

    fun toScreen(nx: Float, ny: Float) = Offset(originX + nx * baseW * scale, originY + ny * baseH * scale)
    val scaledMinDim = baseMinDim * scale

    // 2. StepBadges (topmost first)
    for (i in annotations.lastIndex downTo 0) {
        val ann = annotations[i]
        if (ann is ScreenshotAnnotation.StepBadge) {
            val center = toScreen(ann.x, ann.y)
            val half = max(14f, ScreenshotAnnotationRenderer.stepBadgeSizePx(baseMinDim, ann.strokeRatio) * scale * 0.6f)
            if (abs(screenPt.x - center.x) <= half && abs(screenPt.y - center.y) <= half) {
                return ActiveAnnotationDrag(ann.id, AnnotationDragMode.MOVE, Offset.Zero, ann)
            }
        }
    }

    // 3. TextLabels (topmost first)
    for (i in annotations.lastIndex downTo 0) {
        val ann = annotations[i]
        if (ann is ScreenshotAnnotation.TextLabel && ann.text.isNotBlank()) {
            val rect = textLabelBounds[ann.id] ?: estimateTextLabelRect(ann, scaledMinDim, ::toScreen)
            if (rect.inflate(4f).contains(screenPt)) {
                return ActiveAnnotationDrag(ann.id, AnnotationDragMode.MOVE, Offset.Zero, ann)
            }
        }
    }

    // 4. Arrows & Freehand strokes (topmost first)
    for (i in annotations.lastIndex downTo 0) {
        val ann = annotations[i]
        when (ann) {
            is ScreenshotAnnotation.Arrow -> {
                val strokeW = (scaledMinDim * ann.strokeRatio).coerceIn(2f, 34f)
                val threshold = max(strokeHitPadPx, strokeW * 0.65f + strokeHitPadPx * 0.5f)
                if (distanceToArrowScreen(screenPt, ann, strokeW, ::toScreen) <= threshold) {
                    return ActiveAnnotationDrag(ann.id, AnnotationDragMode.MOVE, Offset.Zero, ann)
                }
            }
            is ScreenshotAnnotation.Freehand -> {
                val strokeW = (scaledMinDim * ann.strokeRatio).coerceIn(2f, 34f)
                val threshold = max(strokeHitPadPx, strokeW * 0.65f + strokeHitPadPx * 0.5f)
                if (distanceToFreehandScreen(screenPt, ann, ::toScreen) <= threshold) {
                    return ActiveAnnotationDrag(ann.id, AnnotationDragMode.MOVE, Offset.Zero, ann)
                }
            }
            else -> Unit
        }
    }

    // 5. Rectangle border edges (topmost first)
    for (i in annotations.lastIndex downTo 0) {
        val ann = annotations[i]
        if (ann is ScreenshotAnnotation.Rectangle) {
            val strokeW = (scaledMinDim * ann.strokeRatio).coerceIn(1.5f, 32f)
            val threshold = max(strokeHitPadPx, strokeW * 0.65f + strokeHitPadPx * 0.5f)
            val tl = toScreen(min(ann.left, ann.right), min(ann.top, ann.bottom))
            val br = toScreen(max(ann.left, ann.right), max(ann.top, ann.bottom))
            val tr = Offset(br.x, tl.y)
            val bl = Offset(tl.x, br.y)
            val d = min(
                min(distanceToSegment(screenPt, tl, tr), distanceToSegment(screenPt, tr, br)),
                min(distanceToSegment(screenPt, br, bl), distanceToSegment(screenPt, bl, tl)),
            )
            if (d <= threshold) {
                return ActiveAnnotationDrag(ann.id, AnnotationDragMode.MOVE, Offset.Zero, ann)
            }
        }
    }

    // 6. Rectangle interior, Highlight, Blur (topmost first)
    for (i in annotations.lastIndex downTo 0) {
        val ann = annotations[i]
        val box = when (ann) {
            is ScreenshotAnnotation.Rectangle -> Rect(
                toScreen(min(ann.left, ann.right), min(ann.top, ann.bottom)),
                toScreen(max(ann.left, ann.right), max(ann.top, ann.bottom)),
            )
            is ScreenshotAnnotation.Highlight -> Rect(
                toScreen(min(ann.left, ann.right), min(ann.top, ann.bottom)),
                toScreen(max(ann.left, ann.right), max(ann.top, ann.bottom)),
            )
            is ScreenshotAnnotation.Blur -> Rect(
                toScreen(min(ann.left, ann.right), min(ann.top, ann.bottom)),
                toScreen(max(ann.left, ann.right), max(ann.top, ann.bottom)),
            )
            else -> null
        }
        if (box != null && box.inflate(4f).contains(screenPt)) {
            return ActiveAnnotationDrag(ann.id, AnnotationDragMode.MOVE, Offset.Zero, ann)
        }
    }

    // 7. ImageOverlays (topmost first)
    for (i in annotations.lastIndex downTo 0) {
        val ann = annotations[i]
        if (ann is ScreenshotAnnotation.ImageOverlay) {
            val tl = toScreen(min(ann.left, ann.right), min(ann.top, ann.bottom))
            val br = toScreen(max(ann.left, ann.right), max(ann.top, ann.bottom))
            if (screenPt.x in tl.x..br.x && screenPt.y in tl.y..br.y) {
                return ActiveAnnotationDrag(ann.id, AnnotationDragMode.MOVE, Offset.Zero, ann)
            }
        }
    }
    return null
}

private fun estimateTextLabelRect(
    ann: ScreenshotAnnotation.TextLabel,
    scaledMinDim: Float,
    toScreen: (Float, Float) -> Offset,
): Rect {
    val pt = toScreen(ann.x, ann.y)
    val fontPx = (scaledMinDim * ann.strokeRatio).coerceIn(10f, 64f)
    val estW = max(fontPx * 1.4f, ann.text.length * fontPx * 0.6f) + fontPx * 0.8f
    val estH = fontPx * 1.6f
    return Rect(pt.x - fontPx * 0.4f, pt.y - fontPx * 1.125f, pt.x - fontPx * 0.4f + estW, pt.y - fontPx * 1.125f + estH)
}

private fun distanceToArrowScreen(
    pt: Offset,
    ann: ScreenshotAnnotation.Arrow,
    strokeW: Float,
    toScreen: (Float, Float) -> Offset,
): Float {
    val s = toScreen(ann.startX, ann.startY)
    val e = toScreen(ann.endX, ann.endY)
    val (ctrlNx, ctrlNy) = ann.effectiveControl()
    val c = toScreen(ctrlNx, ctrlNy)

    var best = Float.MAX_VALUE
    val segments = if (ann.isCurved) 24 else 1
    var prev = s
    for (step in 1..segments) {
        val t = step.toFloat() / segments.toFloat()
        val cur = if (ann.isCurved) {
            val inv = 1f - t
            Offset(
                inv * inv * s.x + 2f * inv * t * c.x + t * t * e.x,
                inv * inv * s.y + 2f * inv * t * c.y + t * t * e.y,
            )
        } else {
            e
        }
        best = min(best, distanceToSegment(pt, prev, cur))
        prev = cur
    }

    val tx = e.x - c.x
    val ty = e.y - c.y
    val angle = if (tx * tx + ty * ty < 1e-4f) {
        atan2((e.y - s.y).toDouble(), (e.x - s.x).toDouble())
    } else {
        atan2(ty.toDouble(), tx.toDouble())
    }
    val head = max(12f, strokeW * 3.5f)
    val spread = Math.toRadians(28.0)
    val p1 = Offset((e.x - head * cos(angle - spread)).toFloat(), (e.y - head * sin(angle - spread)).toFloat())
    val p2 = Offset((e.x - head * cos(angle + spread)).toFloat(), (e.y - head * sin(angle + spread)).toFloat())
    best = min(best, distanceToSegment(pt, e, p1))
    best = min(best, distanceToSegment(pt, e, p2))
    return best
}

private fun distanceToFreehandScreen(
    pt: Offset,
    ann: ScreenshotAnnotation.Freehand,
    toScreen: (Float, Float) -> Offset,
): Float {
    val pts = ann.points
    if (pts.isEmpty()) return Float.MAX_VALUE
    if (pts.size == 1) return (pt - toScreen(pts[0].x, pts[0].y)).getDistance()
    var best = Float.MAX_VALUE
    var prev = toScreen(pts[0].x, pts[0].y)
    for (i in 1..pts.lastIndex) {
        val cur = toScreen(pts[i].x, pts[i].y)
        best = min(best, distanceToSegment(pt, prev, cur))
        prev = cur
    }
    return best
}

internal fun distanceToSegment(p: Offset, a: Offset, b: Offset): Float {
    val abx = b.x - a.x
    val aby = b.y - a.y
    val lenSq = abx * abx + aby * aby
    if (lenSq < 1e-4f) return (p - a).getDistance()
    val t = (((p.x - a.x) * abx + (p.y - a.y) * aby) / lenSq).coerceIn(0f, 1f)
    val projX = a.x + t * abx
    val projY = a.y + t * aby
    return hypot(p.x - projX, p.y - projY)
}

internal fun applyAnnotationDrag(
    drag: ActiveAnnotationDrag,
    dx: Float,
    dy: Float,
    baseW: Float,
    baseH: Float,
    scale: Float,
    snapStraightPx: Float,
): ScreenshotAnnotation {
    val orig = drag.original
    return when (drag.mode) {
        AnnotationDragMode.MOVE -> when (orig) {
            is ScreenshotAnnotation.Arrow -> orig.copy(
                startX = orig.startX + dx,
                startY = orig.startY + dy,
                endX = orig.endX + dx,
                endY = orig.endY + dy,
                controlX = orig.controlX?.plus(dx),
                controlY = orig.controlY?.plus(dy),
            )
            is ScreenshotAnnotation.Rectangle -> orig.copy(
                left = orig.left + dx,
                top = orig.top + dy,
                right = orig.right + dx,
                bottom = orig.bottom + dy,
            )
            is ScreenshotAnnotation.Highlight -> orig.copy(
                left = orig.left + dx,
                top = orig.top + dy,
                right = orig.right + dx,
                bottom = orig.bottom + dy,
            )
            is ScreenshotAnnotation.Blur -> orig.copy(
                left = orig.left + dx,
                top = orig.top + dy,
                right = orig.right + dx,
                bottom = orig.bottom + dy,
            )
            is ScreenshotAnnotation.Freehand -> orig.copy(
                points = orig.points.map { FreehandPoint(it.x + dx, it.y + dy) },
            )
            is ScreenshotAnnotation.TextLabel -> orig.copy(x = orig.x + dx, y = orig.y + dy)
            is ScreenshotAnnotation.StepBadge -> orig.copy(x = orig.x + dx, y = orig.y + dy)
            is ScreenshotAnnotation.ImageOverlay -> orig.copy(
                left = orig.left + dx,
                top = orig.top + dy,
                right = orig.right + dx,
                bottom = orig.bottom + dy,
            )
        }

        AnnotationDragMode.RESIZE_TL,
        AnnotationDragMode.RESIZE_TR,
        AnnotationDragMode.RESIZE_BL,
        AnnotationDragMode.RESIZE_BR -> when (orig) {
            is ScreenshotAnnotation.ImageOverlay -> applyAspectLockedResize(orig, drag.mode, dx, dy, baseW, baseH)
            is ScreenshotAnnotation.Rectangle -> {
                val (l, t, r, b) = resizeFreeRect(orig.left, orig.top, orig.right, orig.bottom, drag.mode, dx, dy, baseW, baseH)
                orig.copy(left = l, top = t, right = r, bottom = b)
            }
            is ScreenshotAnnotation.Highlight -> {
                val (l, t, r, b) = resizeFreeRect(orig.left, orig.top, orig.right, orig.bottom, drag.mode, dx, dy, baseW, baseH)
                orig.copy(left = l, top = t, right = r, bottom = b)
            }
            is ScreenshotAnnotation.Blur -> {
                val (l, t, r, b) = resizeFreeRect(orig.left, orig.top, orig.right, orig.bottom, drag.mode, dx, dy, baseW, baseH)
                orig.copy(left = l, top = t, right = r, bottom = b)
            }
            else -> orig
        }

        AnnotationDragMode.ARROW_START -> {
            if (orig !is ScreenshotAnnotation.Arrow) return orig
            val newSx = orig.startX + dx
            val newSy = orig.startY + dy
            val (newCx, newCy) = if (orig.controlX != null && orig.controlY != null) {
                transformArrowControlPoint(
                    orig.startX, orig.startY,
                    orig.endX, orig.endY,
                    orig.controlX, orig.controlY,
                    newSx, newSy,
                    orig.endX, orig.endY,
                    baseW, baseH,
                )
            } else {
                null to null
            }
            orig.copy(startX = newSx, startY = newSy, controlX = newCx, controlY = newCy)
        }

        AnnotationDragMode.ARROW_END -> {
            if (orig !is ScreenshotAnnotation.Arrow) return orig
            val newEx = orig.endX + dx
            val newEy = orig.endY + dy
            val (newCx, newCy) = if (orig.controlX != null && orig.controlY != null) {
                transformArrowControlPoint(
                    orig.startX, orig.startY,
                    orig.endX, orig.endY,
                    orig.controlX, orig.controlY,
                    orig.startX, orig.startY,
                    newEx, newEy,
                    baseW, baseH,
                )
            } else {
                null to null
            }
            orig.copy(endX = newEx, endY = newEy, controlX = newCx, controlY = newCy)
        }

        AnnotationDragMode.ARROW_MID -> {
            if (orig !is ScreenshotAnnotation.Arrow) return orig
            val (origMx, origMy) = orig.curveMidpoint()
            val candMx = origMx + dx
            val candMy = origMy + dy
            val sxPx = orig.startX * baseW * scale
            val syPx = orig.startY * baseH * scale
            val exPx = orig.endX * baseW * scale
            val eyPx = orig.endY * baseH * scale
            val mxPx = candMx * baseW * scale
            val myPx = candMy * baseH * scale
            val abx = exPx - sxPx
            val aby = eyPx - syPx
            val lenSq = abx * abx + aby * aby
            if (lenSq >= 1f) {
                val len = hypot(abx, aby)
                val t = ((mxPx - sxPx) * abx + (myPx - syPx) * aby) / lenSq
                val perpDist = abs((mxPx - sxPx) * (-aby) + (myPx - syPx) * abx) / len
                if (perpDist <= snapStraightPx && t in 0.15f..0.85f) {
                    return orig.copy(controlX = null, controlY = null)
                }
            }
            orig.withCurveMidpoint(candMx, candMy)
        }
    }
}

private fun applyAspectLockedResize(
    orig: ScreenshotAnnotation.ImageOverlay,
    mode: AnnotationDragMode,
    dx: Float,
    dy: Float,
    baseW: Float,
    baseH: Float,
): ScreenshotAnnotation.ImageOverlay {
    val l = min(orig.left, orig.right)
    val t = min(orig.top, orig.bottom)
    val r = max(orig.left, orig.right)
    val b = max(orig.top, orig.bottom)
    val aspect = (orig.imageWidth.coerceAtLeast(1).toFloat()) / (orig.imageHeight.coerceAtLeast(1).toFloat())
    val minNormW = (40f / baseW).coerceAtMost(0.15f)
    return when (mode) {
        AnnotationDragMode.RESIZE_BR -> {
            val newW = (r - l + dx).coerceAtLeast(minNormW)
            val newH = (newW * baseW / aspect) / baseH
            orig.copy(left = l, top = t, right = l + newW, bottom = t + newH)
        }
        AnnotationDragMode.RESIZE_TR -> {
            val newW = (r - l + dx).coerceAtLeast(minNormW)
            val newH = (newW * baseW / aspect) / baseH
            orig.copy(left = l, top = b - newH, right = l + newW, bottom = b)
        }
        AnnotationDragMode.RESIZE_BL -> {
            val newW = (r - l - dx).coerceAtLeast(minNormW)
            val newH = (newW * baseW / aspect) / baseH
            orig.copy(left = r - newW, top = t, right = r, bottom = t + newH)
        }
        AnnotationDragMode.RESIZE_TL -> {
            val newW = (r - l - dx).coerceAtLeast(minNormW)
            val newH = (newW * baseW / aspect) / baseH
            orig.copy(left = r - newW, top = b - newH, right = r, bottom = b)
        }
        else -> orig
    }
}

private data class NormRect(val left: Float, val top: Float, val right: Float, val bottom: Float)

private fun resizeFreeRect(
    rawL: Float,
    rawT: Float,
    rawR: Float,
    rawB: Float,
    mode: AnnotationDragMode,
    dx: Float,
    dy: Float,
    baseW: Float,
    baseH: Float,
): NormRect {
    val l = min(rawL, rawR)
    val t = min(rawT, rawB)
    val r = max(rawL, rawR)
    val b = max(rawT, rawB)
    val minNormW = (14f / baseW).coerceAtMost(0.08f)
    val minNormH = (14f / baseH).coerceAtMost(0.08f)
    return when (mode) {
        AnnotationDragMode.RESIZE_TL -> NormRect(
            left = (l + dx).coerceAtMost(r - minNormW),
            top = (t + dy).coerceAtMost(b - minNormH),
            right = r,
            bottom = b,
        )
        AnnotationDragMode.RESIZE_TR -> NormRect(
            left = l,
            top = (t + dy).coerceAtMost(b - minNormH),
            right = (r + dx).coerceAtLeast(l + minNormW),
            bottom = b,
        )
        AnnotationDragMode.RESIZE_BL -> NormRect(
            left = (l + dx).coerceAtMost(r - minNormW),
            top = t,
            right = r,
            bottom = (b + dy).coerceAtLeast(t + minNormH),
        )
        AnnotationDragMode.RESIZE_BR -> NormRect(
            left = l,
            top = t,
            right = (r + dx).coerceAtLeast(l + minNormW),
            bottom = (b + dy).coerceAtLeast(t + minNormH),
        )
        else -> NormRect(l, t, r, b)
    }
}

private fun transformArrowControlPoint(
    oldSx: Float,
    oldSy: Float,
    oldEx: Float,
    oldEy: Float,
    oldCx: Float,
    oldCy: Float,
    newSx: Float,
    newSy: Float,
    newEx: Float,
    newEy: Float,
    baseW: Float,
    baseH: Float,
): Pair<Float?, Float?> {
    val ovx = (oldEx - oldSx) * baseW
    val ovy = (oldEy - oldSy) * baseH
    val oldLenSq = ovx * ovx + ovy * ovy
    if (oldLenSq < 1f) return null to null

    val nvx = (newEx - newSx) * baseW
    val nvy = (newEy - newSy) * baseH
    val ocx = (oldCx - oldSx) * baseW
    val ocy = (oldCy - oldSy) * baseH

    // Express control point in chord-aligned basis (u along chord, v perpendicular)
    val u = (ocx * ovx + ocy * ovy) / oldLenSq
    val v = (ocx * (-ovy) + ocy * ovx) / oldLenSq

    val ncx = newSx * baseW + u * nvx + v * (-nvy)
    val ncy = newSy * baseH + u * nvy + v * nvx
    return (ncx / baseW) to (ncy / baseH)
}
