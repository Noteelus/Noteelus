package com.melanoxy.noteelus.data.whiteboard

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

data class BoardBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
    val center: BoardPoint get() = BoardPoint(centerX, centerY)

    fun expanded(margin: Float): BoardBounds =
        BoardBounds(left - margin, top - margin, right + margin, bottom + margin)

    fun contains(p: BoardPoint): Boolean = p.x in left..right && p.y in top..bottom

    fun intersects(other: BoardBounds): Boolean =
        left <= other.right && right >= other.left && top <= other.bottom && bottom >= other.top

    fun containsAll(other: BoardBounds): Boolean =
        other.left >= left && other.right <= right && other.top >= top && other.bottom <= bottom
}

enum class ResizeHandle {
    TOP_LEFT,
    TOP,
    TOP_RIGHT,
    RIGHT,
    BOTTOM_RIGHT,
    BOTTOM,
    BOTTOM_LEFT,
    LEFT,
}

data class AlignmentGuide(
    val isVertical: Boolean,
    val coordinate: Float,
    val spanStart: Float,
    val spanEnd: Float,
)

data class AnchorCandidate(
    val binding: BoardConnectorBinding,
    val point: BoardPoint,
)

data class ResolvedConnectorPath(
    val points: List<BoardPoint>,
    val curvedControlPoint: BoardPoint? = null,
    val labelPoint: BoardPoint,
    val startTangentAngleRad: Float,
    val endTangentAngleRad: Float,
)

object WhiteboardGeometry {

    fun boundsOf(element: BoardElement, elementsById: Map<String, BoardElement> = emptyMap()): BoardBounds =
        when (element) {
            is BoardElement.Shape -> rotatedBounds(element.x, element.y, element.width, element.height, element.rotationDeg)
            is BoardElement.TextBlock -> rotatedBounds(element.x, element.y, element.width, element.height, element.rotationDeg)
            is BoardElement.StickyNote -> rotatedBounds(element.x, element.y, element.width, element.height, element.rotationDeg)
            is BoardElement.Frame -> BoardBounds(element.x, element.y, element.x + element.width, element.y + element.height)
            is BoardElement.ImageElement -> rotatedBounds(element.x, element.y, element.width, element.height, element.rotationDeg)
            is BoardElement.NoteCard -> BoardBounds(element.x, element.y, element.x + element.width, element.y + element.height)
            is BoardElement.Freehand -> {
                if (element.points.isEmpty()) BoardBounds(0f, 0f, 0f, 0f)
                else {
                    var minX = Float.POSITIVE_INFINITY
                    var minY = Float.POSITIVE_INFINITY
                    var maxX = Float.NEGATIVE_INFINITY
                    var maxY = Float.NEGATIVE_INFINITY
                    for (p in element.points) {
                        if (p.x < minX) minX = p.x
                        if (p.y < minY) minY = p.y
                        if (p.x > maxX) maxX = p.x
                        if (p.y > maxY) maxY = p.y
                    }
                    val pad = element.strokeWidth.px * (if (element.isHighlighter) 2.5f else 1f)
                    BoardBounds(minX - pad, minY - pad, maxX + pad, maxY + pad)
                }
            }
            is BoardElement.Connector -> {
                val resolved = resolveConnectorPath(element, elementsById)
                var minX = Float.POSITIVE_INFINITY
                var minY = Float.POSITIVE_INFINITY
                var maxX = Float.NEGATIVE_INFINITY
                var maxY = Float.NEGATIVE_INFINITY
                for (p in resolved.points) {
                    if (p.x < minX) minX = p.x
                    if (p.y < minY) minY = p.y
                    if (p.x > maxX) maxX = p.x
                    if (p.y > maxY) maxY = p.y
                }
                resolved.curvedControlPoint?.let { cp ->
                    minX = min(minX, cp.x)
                    minY = min(minY, cp.y)
                    maxX = max(maxX, cp.x)
                    maxY = max(maxY, cp.y)
                }
                BoardBounds(minX, minY, maxX, maxY).expanded(max(6f, element.strokeWidth.px * 2f))
            }
        }

    fun rawBoxOf(element: BoardElement): BoardBounds? = when (element) {
        is BoardElement.Shape -> BoardBounds(element.x, element.y, element.x + element.width, element.y + element.height)
        is BoardElement.TextBlock -> BoardBounds(element.x, element.y, element.x + element.width, element.y + element.height)
        is BoardElement.StickyNote -> BoardBounds(element.x, element.y, element.x + element.width, element.y + element.height)
        is BoardElement.Frame -> BoardBounds(element.x, element.y, element.x + element.width, element.y + element.height)
        is BoardElement.ImageElement -> BoardBounds(element.x, element.y, element.x + element.width, element.y + element.height)
        is BoardElement.NoteCard -> BoardBounds(element.x, element.y, element.x + element.width, element.y + element.height)
        else -> null
    }

    fun rotationOf(element: BoardElement): Float = when (element) {
        is BoardElement.Shape -> element.rotationDeg
        is BoardElement.TextBlock -> element.rotationDeg
        is BoardElement.StickyNote -> element.rotationDeg
        is BoardElement.ImageElement -> element.rotationDeg
        else -> 0f
    }

    fun contentBoundsOf(elements: List<BoardElement>): BoardBounds? {
        if (elements.isEmpty()) return null
        val byId = elements.associateBy { it.id }
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (el in elements) {
            val b = boundsOf(el, byId)
            if (b.left < minX) minX = b.left
            if (b.top < minY) minY = b.top
            if (b.right > maxX) maxX = b.right
            if (b.bottom > maxY) maxY = b.bottom
        }
        return if (minX.isFinite()) BoardBounds(minX, minY, maxX, maxY) else null
    }

    fun rotatedBounds(x: Float, y: Float, w: Float, h: Float, rotationDeg: Float): BoardBounds {
        if (abs(rotationDeg) < 0.01f) return BoardBounds(x, y, x + w, y + h)
        val cx = x + w * 0.5f
        val cy = y + h * 0.5f
        val corners = listOf(
            rotatePoint(BoardPoint(x, y), cx, cy, rotationDeg),
            rotatePoint(BoardPoint(x + w, y), cx, cy, rotationDeg),
            rotatePoint(BoardPoint(x + w, y + h), cx, cy, rotationDeg),
            rotatePoint(BoardPoint(x, y + h), cx, cy, rotationDeg),
        )
        return BoardBounds(
            left = corners.minOf { it.x },
            top = corners.minOf { it.y },
            right = corners.maxOf { it.x },
            bottom = corners.maxOf { it.y },
        )
    }

    fun rotatePoint(p: BoardPoint, cx: Float, cy: Float, angleDeg: Float): BoardPoint {
        if (abs(angleDeg) < 0.01f) return p
        val rad = angleDeg * (PI / 180.0)
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()
        val dx = p.x - cx
        val dy = p.y - cy
        return BoardPoint(cx + dx * cosA - dy * sinA, cy + dx * sinA + dy * cosA)
    }

    fun unrotatePoint(p: BoardPoint, cx: Float, cy: Float, angleDeg: Float): BoardPoint =
        rotatePoint(p, cx, cy, -angleDeg)

    fun hitTest(
        worldPoint: BoardPoint,
        elements: List<BoardElement>,
        toleranceWorld: Float = 8f,
    ): BoardElement? {
        val byId = elements.associateBy { it.id }
        // Non-frames on top of frames; highest zIndex first
        val sorted = elements.sortedWith(
            compareByDescending<BoardElement> { it !is BoardElement.Frame }
                .thenByDescending { it.zIndex }
        )
        for (el in sorted) {
            if (hitTestElement(worldPoint, el, byId, toleranceWorld)) {
                return el
            }
        }
        return null
    }

    fun hitTestElement(
        worldPoint: BoardPoint,
        element: BoardElement,
        elementsById: Map<String, BoardElement>,
        toleranceWorld: Float = 8f,
    ): Boolean = when (element) {
        is BoardElement.Shape -> {
            val local = unrotatePoint(
                worldPoint,
                element.x + element.width * 0.5f,
                element.y + element.height * 0.5f,
                element.rotationDeg,
            )
            val rx = local.x - element.x
            val ry = local.y - element.y
            val w = max(1f, element.width)
            val h = max(1f, element.height)
            when (element.kind) {
                BoardShapeKind.RECTANGLE, BoardShapeKind.ROUNDED_RECT, BoardShapeKind.PILL -> {
                    rx in -toleranceWorld..(w + toleranceWorld) && ry in -toleranceWorld..(h + toleranceWorld)
                }
                BoardShapeKind.ELLIPSE -> {
                    val nx = (rx - w * 0.5f) / (w * 0.5f + toleranceWorld)
                    val ny = (ry - h * 0.5f) / (h * 0.5f + toleranceWorld)
                    nx * nx + ny * ny <= 1f
                }
                BoardShapeKind.DIAMOND -> {
                    val nx = abs(rx - w * 0.5f) / (w * 0.5f + toleranceWorld)
                    val ny = abs(ry - h * 0.5f) / (h * 0.5f + toleranceWorld)
                    nx + ny <= 1f
                }
            }
        }
        is BoardElement.TextBlock -> {
            val local = unrotatePoint(
                worldPoint,
                element.x + element.width * 0.5f,
                element.y + element.height * 0.5f,
                element.rotationDeg,
            )
            BoardBounds(element.x, element.y, element.x + element.width, element.y + element.height)
                .expanded(toleranceWorld)
                .contains(local)
        }
        is BoardElement.StickyNote -> {
            val local = unrotatePoint(
                worldPoint,
                element.x + element.width * 0.5f,
                element.y + element.height * 0.5f,
                element.rotationDeg,
            )
            BoardBounds(element.x, element.y, element.x + element.width, element.y + element.height)
                .expanded(toleranceWorld)
                .contains(local)
        }
        is BoardElement.ImageElement -> {
            val local = unrotatePoint(
                worldPoint,
                element.x + element.width * 0.5f,
                element.y + element.height * 0.5f,
                element.rotationDeg,
            )
            BoardBounds(element.x, element.y, element.x + element.width, element.y + element.height)
                .expanded(toleranceWorld)
                .contains(local)
        }
        is BoardElement.NoteCard -> {
            BoardBounds(element.x, element.y, element.x + element.width, element.y + element.height)
                .expanded(toleranceWorld)
                .contains(worldPoint)
        }
        is BoardElement.Frame -> {
            // Frame hits on its header tab (above top edge) or its border band, or interior if clicked cleanly
            val headerRect = BoardBounds(element.x, element.y - 30f, element.x + min(element.width, 240f), element.y + 4f)
            val bodyRect = BoardBounds(element.x, element.y, element.x + element.width, element.y + element.height)
            headerRect.expanded(toleranceWorld).contains(worldPoint) ||
                bodyRect.expanded(toleranceWorld).contains(worldPoint)
        }
        is BoardElement.Freehand -> {
            val thresh = toleranceWorld + element.strokeWidth.px * (if (element.isHighlighter) 2.2f else 0.7f)
            distanceToPolyline(worldPoint, element.points) <= thresh
        }
        is BoardElement.Connector -> {
            val resolved = resolveConnectorPath(element, elementsById)
            val thresh = toleranceWorld + element.strokeWidth.px
            if (element.routing == BoardConnectorRouting.CURVED && resolved.curvedControlPoint != null && resolved.points.size >= 2) {
                distanceToQuadraticBezier(
                    worldPoint,
                    resolved.points.first(),
                    resolved.curvedControlPoint,
                    resolved.points.last(),
                ) <= thresh
            } else {
                distanceToPolyline(worldPoint, resolved.points) <= thresh
            }
        }
    }

    fun distanceToPolyline(p: BoardPoint, pts: List<BoardPoint>): Float {
        if (pts.isEmpty()) return Float.POSITIVE_INFINITY
        if (pts.size == 1) return hypot(p.x - pts[0].x, p.y - pts[0].y)
        var best = Float.POSITIVE_INFINITY
        for (i in 0 until pts.lastIndex) {
            val d = distanceToSegment(p, pts[i], pts[i + 1])
            if (d < best) best = d
        }
        return best
    }

    fun distanceToSegment(p: BoardPoint, a: BoardPoint, b: BoardPoint): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-5f) return hypot(p.x - a.x, p.y - a.y)
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
        val projX = a.x + t * dx
        val projY = a.y + t * dy
        return hypot(p.x - projX, p.y - projY)
    }

    private fun distanceToQuadraticBezier(p: BoardPoint, p0: BoardPoint, p1: BoardPoint, p2: BoardPoint): Float {
        var best = Float.POSITIVE_INFINITY
        var prev = p0
        val steps = 16
        for (i in 1..steps) {
            val t = i / steps.toFloat()
            val inv = 1f - t
            val cur = BoardPoint(
                x = inv * inv * p0.x + 2f * inv * t * p1.x + t * t * p2.x,
                y = inv * inv * p0.y + 2f * inv * t * p1.y + t * t * p2.y,
            )
            best = min(best, distanceToSegment(p, prev, cur))
            prev = cur
        }
        return best
    }

    fun isBindableTarget(element: BoardElement): Boolean = when (element) {
        is BoardElement.Shape,
        is BoardElement.StickyNote,
        is BoardElement.TextBlock,
        is BoardElement.ImageElement,
        is BoardElement.NoteCard,
        -> true
        else -> false
    }

    fun anchorPointsFor(element: BoardElement): List<AnchorCandidate> {
        val box = rawBoxOf(element) ?: return emptyList()
        val rot = rotationOf(element)
        val cx = box.centerX
        val cy = box.centerY
        val sides = listOf(
            BoardAnchorSide.TOP to BoardPoint(cx, box.top),
            BoardAnchorSide.RIGHT to BoardPoint(box.right, cy),
            BoardAnchorSide.BOTTOM to BoardPoint(cx, box.bottom),
            BoardAnchorSide.LEFT to BoardPoint(box.left, cy),
        )
        return sides.map { (side, rawPt) ->
            AnchorCandidate(
                binding = BoardConnectorBinding(element.id, side, 0.5f),
                point = rotatePoint(rawPt, cx, cy, rot),
            )
        }
    }

    fun resolveBindingPoint(binding: BoardConnectorBinding, target: BoardElement): BoardPoint? {
        val box = rawBoxOf(target) ?: return null
        val rot = rotationOf(target)
        val ratio = binding.ratio.coerceIn(0.05f, 0.95f)
        val raw = when (binding.side) {
            BoardAnchorSide.TOP -> BoardPoint(box.left + box.width * ratio, box.top)
            BoardAnchorSide.RIGHT -> BoardPoint(box.right, box.top + box.height * ratio)
            BoardAnchorSide.BOTTOM -> BoardPoint(box.left + box.width * ratio, box.bottom)
            BoardAnchorSide.LEFT -> BoardPoint(box.left, box.top + box.height * ratio)
            BoardAnchorSide.CENTER -> BoardPoint(box.centerX, box.centerY)
        }
        return rotatePoint(raw, box.centerX, box.centerY, rot)
    }

    fun findNearestAnchor(
        worldPoint: BoardPoint,
        elements: List<BoardElement>,
        excludeIds: Set<String> = emptySet(),
        snapRadiusWorld: Float = 22f,
    ): AnchorCandidate? {
        var best: AnchorCandidate? = null
        var bestDist = snapRadiusWorld
        for (el in elements) {
            if (el.id in excludeIds || !isBindableTarget(el)) continue
            for (cand in anchorPointsFor(el)) {
                val d = hypot(worldPoint.x - cand.point.x, worldPoint.y - cand.point.y)
                if (d <= bestDist) {
                    bestDist = d
                    best = cand
                }
            }
        }
        return best
    }

    fun resolveConnectorPath(
        connector: BoardElement.Connector,
        elementsById: Map<String, BoardElement>,
    ): ResolvedConnectorPath {
        val start = connector.startBinding?.let { b ->
            elementsById[b.elementId]?.let { resolveBindingPoint(b, it) }
        } ?: connector.start
        val end = connector.endBinding?.let { b ->
            elementsById[b.elementId]?.let { resolveBindingPoint(b, it) }
        } ?: connector.end

        return when (connector.routing) {
            BoardConnectorRouting.STRAIGHT -> {
                val pts = if (connector.waypoints.isEmpty()) listOf(start, end)
                else listOf(start) + connector.waypoints + listOf(end)
                val midIdx = pts.size / 2
                val labelPt = if (pts.size == 2) {
                    BoardPoint((start.x + end.x) * 0.5f, (start.y + end.y) * 0.5f)
                } else {
                    pts[midIdx]
                }
                val startAngle = atan2(pts[1].y - pts[0].y, pts[1].x - pts[0].x)
                val endAngle = atan2(pts.last().y - pts[pts.lastIndex - 1].y, pts.last().x - pts[pts.lastIndex - 1].x)
                ResolvedConnectorPath(pts, null, labelPt, startAngle, endAngle)
            }
            BoardConnectorRouting.CURVED -> {
                val dx = end.x - start.x
                val dy = end.y - start.y
                val dist = hypot(dx, dy).coerceAtLeast(1f)
                val startDir = sideNormal(connector.startBinding?.side)
                val endDir = sideNormal(connector.endBinding?.side)
                val ctrl = if (startDir != null || endDir != null) {
                    val sPush = startDir ?: BoardPoint(dx / dist, dy / dist)
                    val ePush = endDir ?: BoardPoint(-dx / dist, -dy / dist)
                    val offset = (dist * 0.35f).coerceIn(28f, 160f)
                    BoardPoint(
                        x = (start.x + end.x) * 0.5f + (sPush.x + ePush.x) * offset * 0.45f,
                        y = (start.y + end.y) * 0.5f + (sPush.y + ePush.y) * offset * 0.45f,
                    )
                } else {
                    val perpX = -dy / dist
                    val perpY = dx / dist
                    val curve = min(56f, dist * 0.22f)
                    BoardPoint((start.x + end.x) * 0.5f + perpX * curve, (start.y + end.y) * 0.5f + perpY * curve)
                }
                // t = 0.5 on quadratic bezier
                val labelPt = BoardPoint(
                    x = 0.25f * start.x + 0.5f * ctrl.x + 0.25f * end.x,
                    y = 0.25f * start.y + 0.5f * ctrl.y + 0.25f * end.y,
                )
                val startAngle = atan2(ctrl.y - start.y, ctrl.x - start.x)
                val endAngle = atan2(end.y - ctrl.y, end.x - ctrl.x)
                ResolvedConnectorPath(listOf(start, end), ctrl, labelPt, startAngle, endAngle)
            }
            BoardConnectorRouting.ELBOW -> {
                val pts = computeElbowPoints(start, end, connector.startBinding?.side, connector.endBinding?.side)
                val labelPt = midpointAlongPolyline(pts)
                val startAngle = atan2(pts[1].y - pts[0].y, pts[1].x - pts[0].x)
                val endAngle = atan2(pts.last().y - pts[pts.lastIndex - 1].y, pts.last().x - pts[pts.lastIndex - 1].x)
                ResolvedConnectorPath(pts, null, labelPt, startAngle, endAngle)
            }
        }
    }

    private fun sideNormal(side: BoardAnchorSide?): BoardPoint? = when (side) {
        BoardAnchorSide.TOP -> BoardPoint(0f, -1f)
        BoardAnchorSide.RIGHT -> BoardPoint(1f, 0f)
        BoardAnchorSide.BOTTOM -> BoardPoint(0f, 1f)
        BoardAnchorSide.LEFT -> BoardPoint(-1f, 0f)
        else -> null
    }

    private fun computeElbowPoints(
        start: BoardPoint,
        end: BoardPoint,
        startSide: BoardAnchorSide?,
        endSide: BoardAnchorSide?,
    ): List<BoardPoint> {
        val horizontalFirst = when (startSide) {
            BoardAnchorSide.LEFT, BoardAnchorSide.RIGHT -> true
            BoardAnchorSide.TOP, BoardAnchorSide.BOTTOM -> false
            else -> abs(end.x - start.x) >= abs(end.y - start.y)
        }
        val horizontalLast = when (endSide) {
            BoardAnchorSide.LEFT, BoardAnchorSide.RIGHT -> true
            BoardAnchorSide.TOP, BoardAnchorSide.BOTTOM -> false
            else -> horizontalFirst
        }
        val pts = mutableListOf(start)
        if (horizontalFirst && horizontalLast) {
            val midX = (start.x + end.x) * 0.5f
            pts += BoardPoint(midX, start.y)
            pts += BoardPoint(midX, end.y)
        } else if (!horizontalFirst && !horizontalLast) {
            val midY = (start.y + end.y) * 0.5f
            pts += BoardPoint(start.x, midY)
            pts += BoardPoint(end.x, midY)
        } else if (horizontalFirst) {
            pts += BoardPoint(end.x, start.y)
        } else {
            pts += BoardPoint(start.x, end.y)
        }
        pts += end
        return deduplicateSequentialPoints(pts)
    }

    private fun deduplicateSequentialPoints(pts: List<BoardPoint>): List<BoardPoint> {
        val out = mutableListOf<BoardPoint>()
        for (p in pts) {
            val last = out.lastOrNull()
            if (last == null || hypot(p.x - last.x, p.y - last.y) > 0.5f) {
                out += p
            }
        }
        if (out.size == 1) out += pts.last()
        return out
    }

    private fun midpointAlongPolyline(pts: List<BoardPoint>): BoardPoint {
        if (pts.isEmpty()) return BoardPoint(0f, 0f)
        if (pts.size == 1) return pts[0]
        var total = 0f
        for (i in 0 until pts.lastIndex) {
            total += hypot(pts[i + 1].x - pts[i].x, pts[i + 1].y - pts[i].y)
        }
        if (total < 1e-3f) return pts[0]
        val half = total * 0.5f
        var acc = 0f
        for (i in 0 until pts.lastIndex) {
            val seg = hypot(pts[i + 1].x - pts[i].x, pts[i + 1].y - pts[i].y)
            if (acc + seg >= half && seg > 1e-3f) {
                val t = (half - acc) / seg
                return BoardPoint(pts[i].x + (pts[i + 1].x - pts[i].x) * t, pts[i].y + (pts[i + 1].y - pts[i].y) * t)
            }
            acc += seg
        }
        return pts.last()
    }

    /**
     * Ramer-Douglas-Peucker polyline simplification for clean smooth freehand strokes.
     */
    fun simplifyStroke(points: List<BoardPoint>, epsilon: Float = 1.6f): List<BoardPoint> {
        if (points.size <= 2) return points
        var maxDist = 0f
        var splitIdx = 0
        val first = points.first()
        val last = points.last()
        for (i in 1 until points.lastIndex) {
            val d = distanceToSegment(points[i], first, last)
            if (d > maxDist) {
                maxDist = d
                splitIdx = i
            }
        }
        return if (maxDist > epsilon) {
            val left = simplifyStroke(points.subList(0, splitIdx + 1), epsilon)
            val right = simplifyStroke(points.subList(splitIdx, points.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(first, last)
        }
    }

    fun snapValue(value: Float, gridSize: Float): Float =
        if (gridSize <= 1f) value else round(value / gridSize) * gridSize

    fun computeSmartGuides(
        movingBounds: BoardBounds,
        staticElements: List<BoardElement>,
        elementsById: Map<String, BoardElement>,
        threshold: Float = 6f,
    ): Triple<Float, Float, List<AlignmentGuide>> {
        if (staticElements.isEmpty()) return Triple(0f, 0f, emptyList())
        val staticBounds = staticElements.map { boundsOf(it, elementsById) }

        val movingX = listOf(movingBounds.left, movingBounds.centerX, movingBounds.right)
        val movingY = listOf(movingBounds.top, movingBounds.centerY, movingBounds.bottom)

        var bestDx = 0f
        var bestDistX = threshold
        var matchedXTarget: Float? = null

        var bestDy = 0f
        var bestDistY = threshold
        var matchedYTarget: Float? = null

        for (sb in staticBounds) {
            val sx = listOf(sb.left, sb.centerX, sb.right)
            for (mx in movingX) {
                for (tx in sx) {
                    val d = abs(tx - mx)
                    if (d < bestDistX) {
                        bestDistX = d
                        bestDx = tx - mx
                        matchedXTarget = tx
                    }
                }
            }
            val sy = listOf(sb.top, sb.centerY, sb.bottom)
            for (my in movingY) {
                for (ty in sy) {
                    val d = abs(ty - my)
                    if (d < bestDistY) {
                        bestDistY = d
                        bestDy = ty - my
                        matchedYTarget = ty
                    }
                }
            }
        }

        val guides = mutableListOf<AlignmentGuide>()
        matchedXTarget?.let { x ->
            val shiftedTop = movingBounds.top
            val shiftedBottom = movingBounds.bottom
            var spanMin = shiftedTop
            var spanMax = shiftedBottom
            for (sb in staticBounds) {
                if (abs(sb.left - x) < 0.5f || abs(sb.centerX - x) < 0.5f || abs(sb.right - x) < 0.5f) {
                    spanMin = min(spanMin, sb.top)
                    spanMax = max(spanMax, sb.bottom)
                }
            }
            guides += AlignmentGuide(isVertical = true, coordinate = x, spanStart = spanMin - 12f, spanEnd = spanMax + 12f)
        }
        matchedYTarget?.let { y ->
            val shiftedLeft = movingBounds.left
            val shiftedRight = movingBounds.right
            var spanMin = shiftedLeft
            var spanMax = shiftedRight
            for (sb in staticBounds) {
                if (abs(sb.top - y) < 0.5f || abs(sb.centerY - y) < 0.5f || abs(sb.bottom - y) < 0.5f) {
                    spanMin = min(spanMin, sb.left)
                    spanMax = max(spanMax, sb.right)
                }
            }
            guides += AlignmentGuide(isVertical = false, coordinate = y, spanStart = spanMin - 12f, spanEnd = spanMax + 12f)
        }

        return Triple(bestDx, bestDy, guides)
    }

    fun handlePositions(box: BoardBounds, rotationDeg: Float): Map<ResizeHandle, BoardPoint> {
        val cx = box.centerX
        val cy = box.centerY
        val raw = mapOf(
            ResizeHandle.TOP_LEFT to BoardPoint(box.left, box.top),
            ResizeHandle.TOP to BoardPoint(cx, box.top),
            ResizeHandle.TOP_RIGHT to BoardPoint(box.right, box.top),
            ResizeHandle.RIGHT to BoardPoint(box.right, cy),
            ResizeHandle.BOTTOM_RIGHT to BoardPoint(box.right, box.bottom),
            ResizeHandle.BOTTOM to BoardPoint(cx, box.bottom),
            ResizeHandle.BOTTOM_LEFT to BoardPoint(box.left, box.bottom),
            ResizeHandle.LEFT to BoardPoint(box.left, cy),
        )
        return raw.mapValues { (_, p) -> rotatePoint(p, cx, cy, rotationDeg) }
    }

    fun rotationHandlePosition(box: BoardBounds, rotationDeg: Float, offsetWorld: Float = 26f): BoardPoint {
        val cx = box.centerX
        val cy = box.centerY
        return rotatePoint(BoardPoint(cx, box.top - offsetWorld), cx, cy, rotationDeg)
    }

    fun hitTestHandle(
        worldPoint: BoardPoint,
        box: BoardBounds,
        rotationDeg: Float,
        toleranceWorld: Float = 10f,
    ): ResizeHandle? {
        for ((handle, pt) in handlePositions(box, rotationDeg)) {
            if (hypot(worldPoint.x - pt.x, worldPoint.y - pt.y) <= toleranceWorld) return handle
        }
        return null
    }

    fun resizeBox(
        original: BoardBounds,
        handle: ResizeHandle,
        dx: Float,
        dy: Float,
        minSize: Float = 24f,
        preserveAspectRatio: Boolean = false,
    ): BoardBounds {
        var left = original.left
        var top = original.top
        var right = original.right
        var bottom = original.bottom

        when (handle) {
            ResizeHandle.TOP_LEFT -> {
                left = min(right - minSize, left + dx)
                top = min(bottom - minSize, top + dy)
            }
            ResizeHandle.TOP -> top = min(bottom - minSize, top + dy)
            ResizeHandle.TOP_RIGHT -> {
                right = max(left + minSize, right + dx)
                top = min(bottom - minSize, top + dy)
            }
            ResizeHandle.RIGHT -> right = max(left + minSize, right + dx)
            ResizeHandle.BOTTOM_RIGHT -> {
                right = max(left + minSize, right + dx)
                bottom = max(top + minSize, bottom + dy)
            }
            ResizeHandle.BOTTOM -> bottom = max(top + minSize, bottom + dy)
            ResizeHandle.BOTTOM_LEFT -> {
                left = min(right - minSize, left + dx)
                bottom = max(top + minSize, bottom + dy)
            }
            ResizeHandle.LEFT -> left = min(right - minSize, left + dx)
        }

        if (preserveAspectRatio && original.height > 1f && original.width > 1f) {
            val ratio = original.width / original.height
            val newW = right - left
            val newH = bottom - top
            when (handle) {
                ResizeHandle.TOP_LEFT, ResizeHandle.TOP_RIGHT, ResizeHandle.BOTTOM_LEFT, ResizeHandle.BOTTOM_RIGHT -> {
                    val adjH = max(minSize, newW / ratio)
                    if (handle == ResizeHandle.TOP_LEFT || handle == ResizeHandle.TOP_RIGHT) {
                        top = bottom - adjH
                    } else {
                        bottom = top + adjH
                    }
                }
                ResizeHandle.LEFT, ResizeHandle.RIGHT -> {
                    val adjH = max(minSize, newW / ratio)
                    val cy = (top + bottom) * 0.5f
                    top = cy - adjH * 0.5f
                    bottom = cy + adjH * 0.5f
                }
                ResizeHandle.TOP, ResizeHandle.BOTTOM -> {
                    val adjW = max(minSize, newH * ratio)
                    val cx = (left + right) * 0.5f
                    left = cx - adjW * 0.5f
                    right = cx + adjW * 0.5f
                }
            }
        }

        return BoardBounds(left, top, right, bottom)
    }

    fun normalizeAngleDeg(deg: Float): Float {
        var a = deg % 360f
        if (a < -180f) a += 360f
        if (a > 180f) a -= 360f
        return a
    }
}
