package com.melanoxy.noteelus.ui.screens.notesMap

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.semantic.NotesMapEdgeKind
import com.melanoxy.noteelus.data.semantic.NotesMapGraph
import com.melanoxy.noteelus.data.semantic.NotesMapNode
import com.melanoxy.noteelus.data.semantic.NotesMapNodeKind
import com.melanoxy.noteelus.ui.theme.accentColorOf
import com.melanoxy.noteelus.ui.theme.containerSwatchOf
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal class NotesMapTopoInteractionState(initialSelectedId: String?) {
    var lastSelectedForRipple: String? = initialSelectedId
}

internal class NotesMapTopoCache {
    class IslandBitmapEntry(
        var key: Any? = null,
        var bitmap: ImageBitmap? = null,
    )
    val entries: MutableMap<String, IslandBitmapEntry> = HashMap()
    val drawScope = CanvasDrawScope()
}

private data class TopographicIsland(
    val id: String,
    val color: Color,
    val lobes: List<TopographicLobe>,
    val bounds: Rect,
    val focusBoost: Float,
    val focusedMemberId: String?,
    val focusPos: Offset?,
    val memberCount: Int,
    val fallbackCenter: Offset,
    val fallbackRadiusX: Float,
    val fallbackRadiusY: Float,
)

private data class NeighborSimilarityBadge(
    val weight: Float,
    val tint: Color,
)

private fun nodeColorOf(node: NotesMapNode, defaultAccent: AccentColor): Color =
    node.containerColor?.let(::containerSwatchOf) ?: accentColorOf(node.spaceAccentColor ?: defaultAccent)

private fun swissNodeRadiusPx(
    node: NotesMapNode,
    densityPx: Float,
): Float {
    if (node.kind != NotesMapNodeKind.NOTE) return 5.2f * densityPx
    if (!node.isIndexed) return 4.6f * densityPx
    val degree = (node.explicitLinkCount + node.semanticNeighborCount).coerceAtMost(6)
    return (5.1f + degree * 0.18f) * densityPx
}

private fun evalQuadPoint(a: Offset, c: Offset, b: Offset, t: Float): Offset {
    val u = 1f - t
    return Offset(
        x = u * u * a.x + 2f * u * t * c.x + t * t * b.x,
        y = u * u * a.y + 2f * u * t * c.y + t * t * b.y,
    )
}

@Composable
internal fun SwissTopographicCanvas(
    graph: NotesMapGraph,
    bounds: GraphBounds,
    isLocalRadar: Boolean,
    localCenterId: String?,
    openNodeId: String?,
    selectedNodeId: String?,
    hoveredNodeId: String?,
    focusedNeighborhood: Set<String>,
    searchMatchingIds: Set<String>,
    hasActiveSearch: Boolean,
    similarityThreshold: Float,
    rightReservedDp: Float,
    zoom: Float,
    panOffset: Offset,
    onZoomPan: (Float, Offset) -> Unit,
    onHoverNode: (String?) -> Unit,
    onTapNode: (String?) -> Unit,
    onDoubleTapNode: (NotesMapNode) -> Unit,
    isDark: Boolean,
    windowBg: Color,
    cardBg: Color,
    accentColor: Color,
    linkColor: Color,
    textColor: Color,
    textMuted: Color,
    textHint: Color,
    defaultAccent: AccentColor,
    textMeasurer: TextMeasurer,
    shaderKit: NotesMapShaderKit,
    modifier: Modifier = Modifier,
) {
    val nodeById = remember(graph.nodes) { graph.nodes.associateBy { it.id } }
    val focusedId = hoveredNodeId ?: selectedNodeId ?: if (isLocalRadar) localCenterId else null
    val latestNodes by rememberUpdatedState(graph.nodes)
    val latestBounds by rememberUpdatedState(bounds)
    val latestRightReservedDp by rememberUpdatedState(rightReservedDp)
    val latestZoom by rememberUpdatedState(zoom)
    val latestPanOffset by rememberUpdatedState(panOffset)
    val latestOnZoomPan by rememberUpdatedState(onZoomPan)
    val latestOnHoverNode by rememberUpdatedState(onHoverNode)
    val latestOnTapNode by rememberUpdatedState(onTapNode)
    val latestOnDoubleTapNode by rememberUpdatedState(onDoubleTapNode)

    var pointerPos by remember { mutableStateOf<Offset?>(null) }
    val rippleAnim = remember { Animatable(1f) }
    val interactionState = remember { NotesMapTopoInteractionState(selectedNodeId) }

    LaunchedEffect(selectedNodeId) {
        val isNewSelection = selectedNodeId != null && selectedNodeId != interactionState.lastSelectedForRipple
        if (isNewSelection) {
            launch {
                rippleAnim.snapTo(0f)
                rippleAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing),
                )
            }
        }
        interactionState.lastSelectedForRipple = selectedNodeId
    }

    val rippleProgress = rippleAnim.value

    val labelOrder = remember(
        graph.nodes,
        openNodeId,
        selectedNodeId,
        hoveredNodeId,
        focusedNeighborhood,
        searchMatchingIds,
    ) {
        graph.nodes.sortedWith(
            compareByDescending<NotesMapNode> { it.id == selectedNodeId || it.id == hoveredNodeId }
                .thenByDescending { it.id == openNodeId }
                .thenByDescending { it.id in searchMatchingIds }
                .thenByDescending { it.id in focusedNeighborhood }
                .thenByDescending { it.isIndexed }
                .thenByDescending { it.explicitLinkCount + it.semanticNeighborCount }
                .thenByDescending { it.chunkCount }
                .thenBy { it.id }
        )
    }

    val attachmentDash = remember { PathEffect.dashPathEffect(floatArrayOf(2.5f, 3.5f), 0f) }
    val radarRingDash = remember { PathEffect.dashPathEffect(floatArrayOf(3f, 5f), 0f) }
    val topoCache = remember { NotesMapTopoCache() }

    Box(modifier = modifier.clipToBounds()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, gestureZoom, _ ->
                        val currentZoom = latestZoom
                        val currentPan = latestPanOffset
                        val vp = viewportOf(
                            width = size.width.toFloat(),
                            height = size.height.toFloat(),
                            rightReservedPx = latestRightReservedDp * density,
                            topReservedPx = 56f * density,
                            bottomReservedPx = 42f * density,
                            bounds = latestBounds,
                            zoom = currentZoom,
                            panOffset = currentPan,
                        )
                        val newZoom = (currentZoom * gestureZoom).coerceIn(0.35f, 4.0f)
                        val ratio = if (currentZoom > 0f) newZoom / currentZoom else 1f
                        val nextPan = currentPan + pan + (centroid - vp.originScreen) * (1f - ratio)
                        latestOnZoomPan(newZoom, nextPan)
                    }
                }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            when (event.type) {
                                PointerEventType.Scroll -> {
                                    val change = event.changes.firstOrNull() ?: continue
                                    val dy = change.scrollDelta.y
                                    if (dy != 0f) {
                                        val currentZoom = latestZoom
                                        val currentPan = latestPanOffset
                                        val factor = exp(-dy * 0.12f).coerceIn(0.75f, 1.35f)
                                        val newZoom = (currentZoom * factor).coerceIn(0.35f, 4.0f)
                                        val ratio = newZoom / currentZoom
                                        val vp = viewportOf(
                                            width = size.width.toFloat(),
                                            height = size.height.toFloat(),
                                            rightReservedPx = latestRightReservedDp * density,
                                            topReservedPx = 56f * density,
                                            bottomReservedPx = 42f * density,
                                            bounds = latestBounds,
                                            zoom = currentZoom,
                                            panOffset = currentPan,
                                        )
                                        val cursor = change.position
                                        val nextPan = currentPan + (cursor - vp.originScreen) * (1f - ratio)
                                        latestOnZoomPan(newZoom, nextPan)
                                    }
                                }
                                PointerEventType.Move -> {
                                    val pos = event.changes.firstOrNull()?.position
                                    if (pos != null) {
                                        pointerPos = pos
                                        val vp = viewportOf(
                                            width = size.width.toFloat(),
                                            height = size.height.toFloat(),
                                            rightReservedPx = latestRightReservedDp * density,
                                            topReservedPx = 56f * density,
                                            bottomReservedPx = 42f * density,
                                            bounds = latestBounds,
                                            zoom = latestZoom,
                                            panOffset = latestPanOffset,
                                        )
                                        val hit = findSwissHitNode(pos, latestNodes, vp, hitPadPx = 15f * density)
                                        latestOnHoverNode(hit?.id)
                                    }
                                }
                                PointerEventType.Exit -> {
                                    pointerPos = null
                                    latestOnHoverNode(null)
                                }
                            }
                        }
                    }
                }
                .pointerInput(Unit) {
                    var lastTapNode: NotesMapNode? = null
                    var lastTapPos = Offset.Zero
                    var lastTapMark: kotlin.time.TimeMark? = null
                    detectTapGestures(
                        onTap = { pos ->
                            val vp = viewportOf(
                                width = size.width.toFloat(),
                                height = size.height.toFloat(),
                                rightReservedPx = latestRightReservedDp * density,
                                topReservedPx = 56f * density,
                                bottomReservedPx = 42f * density,
                                bounds = latestBounds,
                                zoom = latestZoom,
                                panOffset = latestPanOffset,
                            )
                            val hit = findSwissHitNode(pos, latestNodes, vp, hitPadPx = 15f * density)
                            val prevNode = lastTapNode
                            val prevMark = lastTapMark
                            val isRapidSecondTap = prevNode != null &&
                                prevMark != null &&
                                prevMark.elapsedNow().inWholeMilliseconds <= 380L &&
                                (hit?.id == prevNode.id || hypot(pos.x - lastTapPos.x, pos.y - lastTapPos.y) <= 18f * density)
                            if (isRapidSecondTap) {
                                lastTapNode = null
                                lastTapMark = null
                                latestOnDoubleTapNode(prevNode)
                            } else {
                                lastTapNode = hit
                                lastTapPos = pos
                                lastTapMark = if (hit != null) kotlin.time.TimeSource.Monotonic.markNow() else null
                                latestOnTapNode(hit?.id)
                            }
                        },
                    )
                }
                .then(if (hoveredNodeId != null) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier),
        ) {
            val w = size.width
            val h = size.height
            val rightInsetPx = rightReservedDp * density
            val vp = viewportOf(
                width = w,
                height = h,
                rightReservedPx = rightInsetPx,
                topReservedPx = 56f * density,
                bottomReservedPx = 42f * density,
                bounds = bounds,
                zoom = zoom,
                panOffset = panOffset,
            )

            // 1. Swiss Architectural Survey Grid (matte field + hairline grid + micro-dots + '+' crosshairs)
            drawSwissSurveyGrid(
                vp = vp,
                zoom = zoom,
                pointerPos = pointerPos,
                isDark = isDark,
                accentColor = accentColor,
            )

            // 2. Real-Time SkSL Organic Topographic Contour Field (per-island cached bitmaps: 0% shader cost on pan/inspector slide)
            drawCachedTopographicField(
                topoCache = topoCache,
                shaderKit = shaderKit,
                graph = graph,
                nodeById = nodeById,
                vp = vp,
                isDark = isDark,
                isLocalRadar = isLocalRadar,
                localCenterId = localCenterId,
                focusedId = selectedNodeId ?: if (isLocalRadar) localCenterId else null,
                defaultAccent = defaultAccent,
            )

            // 3. Concentric Dashed Similarity Rings (Local mode only)
            if (isLocalRadar) {
                val centerNode = localCenterId?.let { nodeById[it] }
                val heroTint = centerNode?.let { nodeColorOf(it, defaultAccent) } ?: accentColor
                drawSwissLocalRadarRings(
                    radarCenter = vp.toScreen(0f, 0f),
                    vpScale = vp.scale,
                    heroTint = heroTint,
                    textMuted = textMuted,
                    textHint = textHint,
                    isDark = isDark,
                    radarRingDash = radarRingDash,
                    textMeasurer = textMeasurer,
                )
            }

            // 4. Curved Directional Similarity Arcs with Swiss Chevron Arrowheads
            val neighborBadges = drawSwissConnections(
                graph = graph,
                nodeById = nodeById,
                vp = vp,
                isLocalRadar = isLocalRadar,
                localCenterId = localCenterId,
                focusedId = focusedId,
                searchMatchingIds = searchMatchingIds,
                hasActiveSearch = hasActiveSearch,
                similarityThreshold = similarityThreshold,
                isDark = isDark,
                linkColor = linkColor,
                textMuted = textMuted,
                defaultAccent = defaultAccent,
                attachmentDash = attachmentDash,
            )

            // 5. Architectural Flat Nodes & Precision Swiss Target Reticle
            drawSwissNodes(
                graph = graph,
                vp = vp,
                isLocalRadar = isLocalRadar,
                localCenterId = localCenterId,
                openNodeId = openNodeId,
                selectedNodeId = selectedNodeId,
                hoveredNodeId = hoveredNodeId,
                focusedId = focusedId,
                focusedNeighborhood = focusedNeighborhood,
                searchMatchingIds = searchMatchingIds,
                hasActiveSearch = hasActiveSearch,
                rippleProgress = rippleProgress,
                isDark = isDark,
                windowBg = windowBg,
                accentColor = accentColor,
                defaultAccent = defaultAccent,
            )

            // 6. Clean Swiss Editorial Typography + Tucked Hairline '%' Badges
            val maxLabelX = (w - rightInsetPx - 12.dp.toPx()).coerceAtLeast(120f)
            drawSwissNodeLabels(
                labelOrder = labelOrder,
                allNodes = graph.nodes,
                vp = vp,
                isLocalRadar = isLocalRadar,
                localCenterId = localCenterId,
                openNodeId = openNodeId,
                selectedNodeId = selectedNodeId,
                hoveredNodeId = hoveredNodeId,
                focusedId = focusedId,
                focusedNeighborhood = focusedNeighborhood,
                neighborBadges = neighborBadges,
                searchMatchingIds = searchMatchingIds,
                hasActiveSearch = hasActiveSearch,
                zoom = zoom,
                maxLabelX = maxLabelX,
                isDark = isDark,
                windowBg = windowBg,
                cardBg = cardBg,
                textColor = textColor,
                textMuted = textMuted,
                textMeasurer = textMeasurer,
            )
        }
    }
}

private fun DrawScope.drawSwissSurveyGrid(
    vp: ViewportTransform,
    zoom: Float,
    pointerPos: Offset?,
    isDark: Boolean,
    accentColor: Color,
) {
    val w = size.width
    val h = size.height
    if (w < 4f || h < 4f) return

    // Whisper-subtle architectural vignette / studio ambient depth
    if (isDark) {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.022f),
                    Color.Transparent,
                    Color.Black.copy(alpha = 0.16f),
                ),
                center = Offset(w * 0.44f, h * 0.46f),
                radius = max(w, h) * 0.72f,
            ),
        )
    } else {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.30f),
                    Color.Transparent,
                ),
                center = Offset(w * 0.44f, h * 0.46f),
                radius = max(w, h) * 0.65f,
            ),
        )
    }

    // Adaptive power-of-2 Swiss drafting sheet major cell spacing (~116dp at 1x)
    var majorStep = 116f * density * zoom
    while (majorStep < 78f * density) majorStep *= 2f
    while (majorStep > 176f * density) majorStep *= 0.5f
    val subStep = majorStep * 0.25f

    val originX = ((vp.originScreen.x % majorStep) + majorStep) % majorStep
    val originY = ((vp.originScreen.y % majorStep) + majorStep) % majorStep

    val lineColor = if (isDark) Color.White.copy(alpha = 0.046f) else Color.Black.copy(alpha = 0.052f)
    val lineStroke = 0.65.dp.toPx()

    // 1. Hairline major survey grid lines
    var gx = originX
    while (gx < w) {
        drawLine(color = lineColor, start = Offset(gx, 0f), end = Offset(gx, h), strokeWidth = lineStroke)
        gx += majorStep
    }
    var gy = originY
    while (gy < h) {
        drawLine(color = lineColor, start = Offset(0f, gy), end = Offset(w, gy), strokeWidth = lineStroke)
        gy += majorStep
    }

    // 2. Subtle 4x4 micro-dot lattice inside each major cell (skipping exact grid intersections)
    val subOriginX = ((vp.originScreen.x % subStep) + subStep) % subStep
    val subOriginY = ((vp.originScreen.y % subStep) + subStep) % subStep
    val dotColor = if (isDark) Color.White.copy(alpha = 0.092f) else Color.Black.copy(alpha = 0.088f)
    val dotR = 0.72.dp.toPx()
    var dx = subOriginX
    while (dx < w) {
        val onMajorX = abs(((dx - originX) % majorStep + majorStep) % majorStep) < 1.5f
        var dy = subOriginY
        while (dy < h) {
            val onMajorY = abs(((dy - originY) % majorStep + majorStep) % majorStep) < 1.5f
            if (!(onMajorX && onMajorY)) {
                drawCircle(color = dotColor, radius = dotR, center = Offset(dx, dy))
            }
            dy += subStep
        }
        dx += subStep
    }

    // 3. Crisp '+' architectural survey crosshairs at every major grid intersection
    val crossArm = 4.6.dp.toPx()
    val crossStroke = 0.85.dp.toPx()
    val crossBase = if (isDark) Color.White.copy(alpha = 0.21f) else Color.Black.copy(alpha = 0.19f)
    val ptrWakeR = 135f * density
    gx = originX
    while (gx < w) {
        gy = originY
        while (gy < h) {
            var crossColor = crossBase
            if (pointerPos != null) {
                val pd = hypot(gx - pointerPos.x, gy - pointerPos.y)
                if (pd < ptrWakeR) {
                    val lift = (1f - pd / ptrWakeR).let { it * it }
                    crossColor = lerp(crossBase, accentColor.copy(alpha = if (isDark) 0.56f else 0.48f), lift * 0.65f)
                }
            }
            drawLine(
                color = crossColor,
                start = Offset(gx - crossArm, gy),
                end = Offset(gx + crossArm, gy),
                strokeWidth = crossStroke,
            )
            drawLine(
                color = crossColor,
                start = Offset(gx, gy - crossArm),
                end = Offset(gx, gy + crossArm),
                strokeWidth = crossStroke,
            )
            gy += majorStep
        }
        gx += majorStep
    }
}

private fun buildTopographicIslands(
    graph: NotesMapGraph,
    nodeById: Map<String, NotesMapNode>,
    vp: ViewportTransform,
    densityPx: Float,
    isLocalRadar: Boolean,
    localCenterId: String?,
    focusedId: String?,
    defaultAccent: AccentColor,
): List<TopographicIsland> {
    val rawGroups = ArrayList<Triple<String, Color, List<NotesMapNode>>>()

    if (isLocalRadar) {
        val indexed = graph.nodes.filter { it.isIndexed }
        if (indexed.size >= 2) {
            val centerNode = localCenterId?.let { nodeById[it] } ?: indexed.first()
            rawGroups += Triple("local", nodeColorOf(centerNode, defaultAccent), indexed)
        }
    } else if (graph.clusters.isNotEmpty()) {
        for (cluster in graph.clusters) {
            val members = cluster.nodeIds.mapNotNull { nodeById[it] }.filter { it.isIndexed }
            if (members.size < 2) continue
            val cColor = cluster.containerColor?.let(::containerSwatchOf)
                ?: accentColorOf(cluster.accentColor ?: defaultAccent)
            rawGroups += Triple(cluster.id, cColor, members)
        }
    } else {
        // Fallback: group indexed notes by Space when no formal semantic clusters exist yet
        val bySpace = graph.nodes.filter { it.isIndexed }.groupBy { it.spaceId }
        for ((spaceId, members) in bySpace) {
            if (members.size < 2) continue
            val cColor = nodeColorOf(members.first(), defaultAccent)
            rawGroups += Triple("space-$spaceId", cColor, members)
        }
    }

    val islands = ArrayList<TopographicIsland>(rawGroups.size)
    for ((groupId, cColor, members) in rawGroups) {
        val memberPts = members.map { node ->
            val p = vp.toScreen(node.x, node.y)
            Triple(node, p, (node.explicitLinkCount + node.semanticNeighborCount).coerceAtMost(8))
        }

        var cx = 0f
        var cy = 0f
        for ((_, pt, _) in memberPts) {
            cx += pt.x
            cy += pt.y
        }
        cx /= memberPts.size
        cy /= memberPts.size
        val centroid = Offset(cx, cy)

        var sumDistSq = 0f
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for ((_, pt, _) in memberPts) {
            val dx = pt.x - cx
            val dy = pt.y - cy
            sumDistSq += dx * dx + dy * dy
            if (pt.x < minX) minX = pt.x
            if (pt.x > maxX) maxX = pt.x
            if (pt.y < minY) minY = pt.y
            if (pt.y > maxY) maxY = pt.y
        }
        val rmsSpread = sqrt(sumDistSq / memberPts.size.coerceAtLeast(1))
        val effectiveSpread = max(rmsSpread, 54f * densityPx)

        val sigmaNode = (effectiveSpread * 0.54f).coerceIn(44f * densityPx, 148f * densityPx)
        val sigmaBasin = (effectiveSpread * 0.88f).coerceIn(78f * densityPx, 236f * densityPx)
        val invNodeSq = 1f / (sigmaNode * sigmaNode)
        val invBasinSq = 1f / (sigmaBasin * sigmaBasin)

        val focusedMember = memberPts.firstOrNull { it.first.id == focusedId }
        val isFocusedIsland = focusedMember != null

        // Reduce to at most 11 node lobes by greedily merging nearest pairs when cluster is large
        data class WeightedPt(var x: Float, var y: Float, var weight: Float)
        val reduced = memberPts.map { (node, pt, deg) ->
            val w = when {
                node.id == focusedId -> 1.48f
                isLocalRadar && node.id == localCenterId -> 1.52f
                deg >= 4 -> 1.15f
                else -> 1.0f
            }
            WeightedPt(pt.x, pt.y, w)
        }.toMutableList()

        while (reduced.size > 11) {
            var bestI = 0
            var bestJ = 1
            var bestD2 = Float.POSITIVE_INFINITY
            for (i in reduced.indices) {
                for (j in i + 1 until reduced.size) {
                    val dx = reduced[i].x - reduced[j].x
                    val dy = reduced[i].y - reduced[j].y
                    val d2 = dx * dx + dy * dy
                    if (d2 < bestD2) {
                        bestD2 = d2
                        bestI = i
                        bestJ = j
                    }
                }
            }
            val a = reduced[bestI]
            val b = reduced[bestJ]
            val wSum = a.weight + b.weight
            a.x = (a.x * a.weight + b.x * b.weight) / wSum
            a.y = (a.y * a.weight + b.y * b.weight) / wSum
            a.weight = min(wSum, 1.85f)
            reduced.removeAt(bestJ)
        }

        val rawLobes = ArrayList<TopographicLobe>(reduced.size + 1)
        for (rp in reduced) {
            rawLobes += TopographicLobe(
                center = Offset(rp.x, rp.y),
                invSigmaSq = invNodeSq,
                weight = rp.weight,
            )
        }
        rawLobes += TopographicLobe(
            center = centroid,
            invSigmaSq = invBasinSq,
            weight = 0.85f * sqrt(reduced.size.toFloat()),
        )

        var peakE = 0.001f
        for (probe in rawLobes) {
            var e = 0f
            for (src in rawLobes) {
                val dx = probe.center.x - src.center.x
                val dy = probe.center.y - src.center.y
                val r2 = (dx * dx + dy * dy) * src.invSigmaSq
                if (r2 < 14f) {
                    val t = 1f / (1f + 0.52f * r2)
                    e += src.weight * t * t * t
                }
            }
            if (e > peakE) peakE = e
        }
        val targetPeak = if (isFocusedIsland) 4.10f else 3.50f
        val normScale = targetPeak / peakE
        val normalizedLobes = rawLobes.map { it.copy(weight = it.weight * normScale) }

        // Unclipped local island bounds so panning off-screen & back never clips or invalidates cache
        val pad = max(sigmaBasin * 2.05f, sigmaNode * 2.25f)
        val bounds = Rect(minX - pad, minY - pad, maxX + pad, maxY + pad)

        islands += TopographicIsland(
            id = groupId,
            color = cColor,
            lobes = normalizedLobes,
            bounds = bounds,
            focusBoost = if (isFocusedIsland) 1f else 0f,
            focusedMemberId = focusedMember?.first?.id,
            focusPos = focusedMember?.second,
            memberCount = members.size,
            fallbackCenter = centroid,
            fallbackRadiusX = (maxX - minX) * 0.5f + sigmaNode * 0.85f,
            fallbackRadiusY = (maxY - minY) * 0.5f + sigmaNode * 0.85f,
        )
    }
    return islands
}

private fun DrawScope.drawCachedTopographicField(
    topoCache: NotesMapTopoCache,
    shaderKit: NotesMapShaderKit,
    graph: NotesMapGraph,
    nodeById: Map<String, NotesMapNode>,
    vp: ViewportTransform,
    isDark: Boolean,
    isLocalRadar: Boolean,
    localCenterId: String?,
    focusedId: String?,
    defaultAccent: AccentColor,
) {
    val w = size.width
    val h = size.height
    if (w < 4f || h < 4f) return

    val islands = buildTopographicIslands(
        graph = graph,
        nodeById = nodeById,
        vp = vp,
        densityPx = density,
        isLocalRadar = isLocalRadar,
        localCenterId = localCenterId,
        focusedId = focusedId,
        defaultAccent = defaultAccent,
    )
    if (islands.isEmpty()) return

    val viewportRect = Rect(0f, 0f, w, h)

    if (!shaderKit.isAvailable) {
        for (island in islands) {
            if (!island.bounds.overlaps(viewportRect)) continue
            val baseAlpha = if (isDark) (0.24f + 0.14f * island.focusBoost) else (0.22f + 0.12f * island.focusBoost)
            for (ring in 1..6) {
                val frac = ring / 6f
                val rx = island.fallbackRadiusX * frac
                val ry = island.fallbackRadiusY * frac
                drawOval(
                    color = island.color.copy(alpha = baseAlpha * (0.65f + 0.35f * (1f - frac))),
                    topLeft = Offset(island.fallbackCenter.x - rx, island.fallbackCenter.y - ry),
                    size = Size(rx * 2f, ry * 2f),
                    style = Stroke(width = 0.9.dp.toPx()),
                )
            }
        }
        return
    }

    // Evict stale island entries when clusters change
    val activeIds = islands.mapTo(HashSet(islands.size)) { it.id }
    val staleKeys = topoCache.entries.keys.filter { it !in activeIds }
    for (k in staleKeys) topoCache.entries.remove(k)

    val scaleQuantized = (vp.scale * 20f).roundToInt()

    for (island in islands) {
        if (!island.bounds.overlaps(viewportRect)) continue
        val rawW = island.bounds.width.coerceAtLeast(8f)
        val rawH = island.bounds.height.coerceAtLeast(8f)
        // Cap per-island texture at 640px on longest side -> crisp 1px hairlines + instant blit
        val texScale = min(1f, 640f / max(rawW, rawH))
        val bmpW = (rawW * texScale).roundToInt().coerceIn(32, 640)
        val bmpH = (rawH * texScale).roundToInt().coerceIn(32, 640)
        val sx = bmpW.toFloat() / rawW
        val sy = bmpH.toFloat() / rawH
        val sAvg = (sx + sy) * 0.5f

        // Key is completely independent of panOffset and rightInsetPx: zero re-render on pan or inspector slide!
        val islandKey = listOf(
            island.id,
            bmpW,
            bmpH,
            isDark,
            isLocalRadar,
            island.color.value,
            scaleQuantized,
            island.focusBoost > 0.5f,
            island.focusedMemberId,
            island.memberCount,
        )
        val entry = topoCache.entries.getOrPut(island.id) { NotesMapTopoCache.IslandBitmapEntry() }
        if (entry.bitmap == null || entry.bitmap?.width != bmpW || entry.bitmap?.height != bmpH || entry.key != islandKey) {
            val bmp = entry.bitmap?.takeIf { it.width == bmpW && it.height == bmpH }
                ?: ImageBitmap(bmpW, bmpH).also { entry.bitmap = it }

            val ox = island.bounds.left
            val oy = island.bounds.top
            val localLobes = island.lobes.map { lobe ->
                TopographicLobe(
                    center = Offset((lobe.center.x - ox) * sx, (lobe.center.y - oy) * sy),
                    invSigmaSq = lobe.invSigmaSq / (sAvg * sAvg),
                    weight = lobe.weight,
                )
            }
            val localFocus = island.focusPos?.let { Offset((it.x - ox) * sx, (it.y - oy) * sy) }

            val brush = shaderKit.topographicClusterBrush(
                color = island.color,
                isDark = isDark,
                focusBoost = island.focusBoost,
                density = density * sAvg,
                focusPos = localFocus,
                lobes = localLobes,
            )
            if (brush != null) {
                topoCache.drawScope.draw(
                    density = this,
                    layoutDirection = LayoutDirection.Ltr,
                    canvas = ComposeCanvas(bmp),
                    size = Size(bmpW.toFloat(), bmpH.toFloat()),
                ) {
                    drawRect(color = Color.Transparent, blendMode = BlendMode.Clear)
                    drawRect(brush = brush, size = Size(bmpW.toFloat(), bmpH.toFloat()))
                }
                entry.key = islandKey
            }
        }

        entry.bitmap?.let { bmp ->
            drawImage(
                image = bmp,
                dstOffset = IntOffset(island.bounds.left.roundToInt(), island.bounds.top.roundToInt()),
                dstSize = IntSize(rawW.roundToInt(), rawH.roundToInt()),
                filterQuality = FilterQuality.High,
            )
        }
    }
}

private fun DrawScope.drawSwissLocalRadarRings(
    radarCenter: Offset,
    vpScale: Float,
    heroTint: Color,
    textMuted: Color,
    textHint: Color,
    isDark: Boolean,
    radarRingDash: PathEffect,
    textMeasurer: TextMeasurer,
) {
    val rings = listOf(0.30f to "85%", 0.56f to "70%", 0.82f to "55%")
    val tickStyle = TextStyle(
        fontSize = 9.sp,
        fontWeight = FontWeight.Medium,
        fontFamily = FontFamily.Monospace,
        color = textHint.copy(alpha = 0.82f),
    )
    for ((idx, pair) in rings.withIndex()) {
        val (rWorld, label) = pair
        val rPx = rWorld * vpScale
        val ringAlpha = (if (isDark) 0.24f else 0.22f) - idx * 0.04f
        drawCircle(
            color = lerp(textMuted, heroTint, 0.30f).copy(alpha = ringAlpha),
            radius = rPx,
            center = radarCenter,
            style = Stroke(width = 0.85.dp.toPx(), pathEffect = radarRingDash),
        )
        val measured = textMeasurer.measure(label, style = tickStyle)
        val lx = radarCenter.x - measured.size.width * 0.5f
        val ly = radarCenter.y - rPx - measured.size.height - 2.dp.toPx()
        drawText(measured, topLeft = Offset(lx, ly))
    }
}

private fun DrawScope.drawSwissConnections(
    graph: NotesMapGraph,
    nodeById: Map<String, NotesMapNode>,
    vp: ViewportTransform,
    isLocalRadar: Boolean,
    localCenterId: String?,
    focusedId: String?,
    searchMatchingIds: Set<String>,
    hasActiveSearch: Boolean,
    similarityThreshold: Float,
    isDark: Boolean,
    linkColor: Color,
    textMuted: Color,
    defaultAccent: AccentColor,
    attachmentDash: PathEffect,
): Map<String, NeighborSimilarityBadge> {
    val activeAnchorId = when {
        isLocalRadar -> localCenterId
        focusedId != null -> focusedId
        else -> null
    }
    val neighborBadges = LinkedHashMap<String, NeighborSimilarityBadge>()

    // Track strongest semantic links from the active anchor node so only clean top links draw
    val topAnchorSemanticTargets: Set<String> = if (activeAnchorId != null) {
        graph.edges
            .asSequence()
            .filter { it.kind == NotesMapEdgeKind.SEMANTIC && (it.sourceId == activeAnchorId || it.targetId == activeAnchorId) }
            .sortedByDescending { it.weight }
            .take(6)
            .map { if (it.sourceId == activeAnchorId) it.targetId else it.sourceId }
            .toSet()
    } else {
        emptySet()
    }

    // Track drawn focused directional pairs so explicit+semantic on the same pair don't double-draw arrows
    val drawnFocusedPairs = HashSet<String>()

    for (edge in graph.edges) {
        val src = nodeById[edge.sourceId] ?: continue
        val dst = nodeById[edge.targetId] ?: continue
        val isFocusedEdge = focusedId != null && (edge.sourceId == focusedId || edge.targetId == focusedId)
        val isAnchorEdge = activeAnchorId != null && (edge.sourceId == activeAnchorId || edge.targetId == activeAnchorId)
        val isSearchMatchedEdge = hasActiveSearch && (edge.sourceId in searchMatchingIds || edge.targetId in searchMatchingIds)

        // When a node is focused, keep non-focused clusters completely serene (no cobweb clutter)
        if (focusedId != null && !isFocusedEdge && !isSearchMatchedEdge) {
            if (edge.kind == NotesMapEdgeKind.EXPLICIT_LINK) {
                val p1 = vp.toScreen(src.x, src.y)
                val p2 = vp.toScreen(dst.x, dst.y)
                drawLine(
                    color = linkColor.copy(alpha = if (isDark) 0.09f else 0.10f),
                    start = p1,
                    end = p2,
                    strokeWidth = 0.75.dp.toPx(),
                )
            }
            continue
        }

        // Orient focused edges outward from the focused reticle toward the neighbor
        val fromNode = if (isFocusedEdge && edge.targetId == focusedId) dst else src
        val toNode = if (isFocusedEdge && edge.targetId == focusedId) src else dst
        val p1 = vp.toScreen(fromNode.x, fromNode.y)
        val p2 = vp.toScreen(toNode.x, toNode.y)
        val dx = p2.x - p1.x
        val dy = p2.y - p1.y
        val len = hypot(dx, dy)
        if (len < 6f) continue

        val sign = if (((edge.sourceId.hashCode() * 31 + edge.targetId.hashCode()) and 1) == 0) 1f else -1f
        val curveOffset = (len * 0.14f).coerceAtMost(36.dp.toPx()) * sign
        val ctrl = Offset(
            x = (p1.x + p2.x) * 0.5f + (-dy / len) * curveOffset,
            y = (p1.y + p2.y) * 0.5f + (dx / len) * curveOffset,
        )

        val cFrom = nodeColorOf(fromNode, defaultAccent)
        val cTo = nodeColorOf(toNode, defaultAccent)

        when (edge.kind) {
            NotesMapEdgeKind.SEMANTIC -> {
                if (isAnchorEdge && toNode.id in topAnchorSemanticTargets) {
                    val badgeTint = lerp(cFrom, cTo, 0.45f)
                    val existing = neighborBadges[toNode.id]
                    if (existing == null || edge.weight > existing.weight) {
                        neighborBadges[toNode.id] = NeighborSimilarityBadge(edge.weight, badgeTint)
                    }
                }
                if (focusedId != null && isFocusedEdge) {
                    if (toNode.id !in topAnchorSemanticTargets) continue
                    val pairKey = "${fromNode.id}->${toNode.id}"
                    drawnFocusedPairs += pairKey
                    val arcColor = if (isDark) {
                        lerp(cFrom, Color.White, 0.34f).copy(alpha = 0.68f)
                    } else {
                        lerp(cFrom, Color.Black, 0.18f).copy(alpha = 0.62f)
                    }
                    drawDirectionalSwissArc(
                        p1 = p1,
                        ctrl = ctrl,
                        p2 = p2,
                        startPadPx = 12.5.dp.toPx(),
                        endPadPx = 10.5.dp.toPx(),
                        color = arcColor,
                        strokeWidthPx = 1.15.dp.toPx(),
                        drawArrowHead = true,
                    )
                } else {
                    // Calm overview semantic threads when nothing is selected
                    val strength = ((edge.weight - similarityThreshold) / (1f - similarityThreshold).coerceAtLeast(0.05f)).coerceIn(0f, 1f)
                    val alpha = ((if (isDark) 0.14f else 0.15f) + 0.16f * strength) * (if (hasActiveSearch && !isSearchMatchedEdge) 0.20f else 1f)
                    val path = Path().apply {
                        moveTo(p1.x, p1.y)
                        quadraticTo(ctrl.x, ctrl.y, p2.x, p2.y)
                    }
                    drawPath(
                        path = path,
                        color = lerp(cFrom, cTo, 0.5f).copy(alpha = alpha),
                        style = Stroke(width = 0.9.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }

            NotesMapEdgeKind.EXPLICIT_LINK -> {
                if (focusedId != null && isFocusedEdge) {
                    val pairKey = "${fromNode.id}->${toNode.id}"
                    if (pairKey in drawnFocusedPairs) continue
                    drawnFocusedPairs += pairKey
                    drawDirectionalSwissArc(
                        p1 = p1,
                        ctrl = ctrl,
                        p2 = p2,
                        startPadPx = 12.5.dp.toPx(),
                        endPadPx = 10.5.dp.toPx(),
                        color = linkColor.copy(alpha = if (isDark) 0.78f else 0.72f),
                        strokeWidthPx = 1.25.dp.toPx(),
                        drawArrowHead = true,
                    )
                } else {
                    val alpha = (if (isDark) 0.36f else 0.34f) * (if (hasActiveSearch && !isSearchMatchedEdge) 0.20f else 1f)
                    val path = Path().apply {
                        moveTo(p1.x, p1.y)
                        quadraticTo(ctrl.x, ctrl.y, p2.x, p2.y)
                    }
                    drawPath(
                        path = path,
                        color = linkColor.copy(alpha = alpha),
                        style = Stroke(width = 1.0.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }

            NotesMapEdgeKind.ATTACHMENT -> {
                val alpha = if (isFocusedEdge) 0.62f else 0.24f
                val path = Path().apply {
                    moveTo(p1.x, p1.y)
                    quadraticTo(ctrl.x, ctrl.y, p2.x, p2.y)
                }
                drawPath(
                    path = path,
                    color = textMuted.copy(alpha = alpha),
                    style = Stroke(width = 0.9.dp.toPx(), pathEffect = attachmentDash, cap = StrokeCap.Round),
                )
            }
        }
    }
    return neighborBadges
}

private fun DrawScope.drawDirectionalSwissArc(
    p1: Offset,
    ctrl: Offset,
    p2: Offset,
    startPadPx: Float,
    endPadPx: Float,
    color: Color,
    strokeWidthPx: Float,
    drawArrowHead: Boolean,
) {
    val len = hypot(p2.x - p1.x, p2.y - p1.y)
    if (len <= startPadPx + endPadPx + 4f) return

    // Exact de Casteljau sub-curve trimming cleanly outside reticle and target dot
    val t0 = (startPadPx / len).coerceIn(0f, 0.38f)
    val t1 = (1f - endPadPx / len).coerceIn(0.62f, 1f)
    if (t1 <= t0 + 0.05f) return

    val q0 = evalQuadPoint(p1, ctrl, p2, t0)
    val q2 = evalQuadPoint(p1, ctrl, p2, t1)
    val tan0X = (ctrl.x - p1.x) * (1f - t0) + (p2.x - ctrl.x) * t0
    val tan0Y = (ctrl.y - p1.y) * (1f - t0) + (p2.y - ctrl.y) * t0
    val q1 = Offset(q0.x + tan0X * (t1 - t0), q0.y + tan0Y * (t1 - t0))

    val arcPath = Path().apply {
        moveTo(q0.x, q0.y)
        quadraticTo(q1.x, q1.y, q2.x, q2.y)
    }
    drawPath(
        path = arcPath,
        color = color,
        style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round),
    )

    if (drawArrowHead) {
        val dirX = q2.x - q1.x
        val dirY = q2.y - q1.y
        val dirLen = hypot(dirX, dirY)
        if (dirLen > 0.5f) {
            val angle = atan2(dirY, dirX)
            val wingLen = 5.4.dp.toPx()
            val halfSpread = 0.44f // ~25° crisp Swiss chevron
            val a1 = angle + Math.PI.toFloat() - halfSpread
            val a2 = angle + Math.PI.toFloat() + halfSpread
            val chevron = Path().apply {
                moveTo(q2.x + cos(a1) * wingLen, q2.y + sin(a1) * wingLen)
                lineTo(q2.x, q2.y)
                lineTo(q2.x + cos(a2) * wingLen, q2.y + sin(a2) * wingLen)
            }
            drawPath(
                path = chevron,
                color = color,
                style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

private fun DrawScope.drawSwissNodes(
    graph: NotesMapGraph,
    vp: ViewportTransform,
    isLocalRadar: Boolean,
    localCenterId: String?,
    openNodeId: String?,
    selectedNodeId: String?,
    hoveredNodeId: String?,
    focusedId: String?,
    focusedNeighborhood: Set<String>,
    searchMatchingIds: Set<String>,
    hasActiveSearch: Boolean,
    rippleProgress: Float,
    isDark: Boolean,
    windowBg: Color,
    accentColor: Color,
    defaultAccent: AccentColor,
) {
    var reticleNode: NotesMapNode? = null

    for (node in graph.nodes) {
        val isReticleTarget = node.id == selectedNodeId || (isLocalRadar && node.id == localCenterId && selectedNodeId == null)
        if (isReticleTarget) {
            reticleNode = node
            continue
        }

        val pos = vp.toScreen(node.x, node.y)
        val baseColor = nodeColorOf(node, defaultAccent)
        val isHovered = node.id == hoveredNodeId
        val isOpen = node.id == openNodeId
        val isSearchHit = node.id in searchMatchingIds
        val inFocusedNeighborhood = focusedId == null || node.id in focusedNeighborhood

        val alpha = when {
            hasActiveSearch && !isSearchHit -> 0.26f
            focusedId != null && !inFocusedNeighborhood -> 0.72f
            else -> 1f
        }
        val r = swissNodeRadiusPx(node, density) * (if (isHovered) 1.15f else 1f)

        if (node.kind == NotesMapNodeKind.NOTE) {
            if (node.isIndexed) {
                // Soft subtle ambient halo directly behind the flat architectural dot
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            baseColor.copy(alpha = (if (isDark) 0.28f else 0.14f) * alpha),
                            Color.Transparent,
                        ),
                        center = pos,
                        radius = r * 2.55f,
                    ),
                    radius = r * 2.55f,
                    center = pos,
                )
                // Pure flat Swiss solid dot (zero glossy 3D highlight)
                drawCircle(
                    color = baseColor.copy(alpha = alpha),
                    radius = r,
                    center = pos,
                )
            } else {
                // Architectural hollow dot for unindexed outer notes
                drawCircle(
                    color = windowBg.copy(alpha = 0.88f * alpha),
                    radius = r,
                    center = pos,
                )
                drawCircle(
                    color = baseColor.copy(alpha = 0.72f * alpha),
                    radius = r,
                    center = pos,
                    style = Stroke(width = 1.25.dp.toPx()),
                )
            }
        } else {
            // Architectural 45° diamond for indexed media attachments
            val d = r * 1.12f
            val diamond = Path().apply {
                moveTo(pos.x, pos.y - d)
                lineTo(pos.x + d, pos.y)
                lineTo(pos.x, pos.y + d)
                lineTo(pos.x - d, pos.y)
                close()
            }
            drawPath(path = diamond, color = baseColor.copy(alpha = 0.92f * alpha))
            val dOut = d + 2.8.dp.toPx()
            val outerDiamond = Path().apply {
                moveTo(pos.x, pos.y - dOut)
                lineTo(pos.x + dOut, pos.y)
                lineTo(pos.x, pos.y + dOut)
                lineTo(pos.x - dOut, pos.y)
                close()
            }
            drawPath(
                path = outerDiamond,
                color = baseColor.copy(alpha = 0.42f * alpha),
                style = Stroke(width = 0.85.dp.toPx()),
            )
        }

        // Precision single hairline ring on hover / open / search match
        when {
            isHovered -> drawCircle(
                color = baseColor.copy(alpha = if (isDark) 0.78f else 0.72f),
                radius = r + 4.5.dp.toPx(),
                center = pos,
                style = Stroke(width = 1.05.dp.toPx()),
            )
            isSearchHit -> drawCircle(
                color = accentColor.copy(alpha = 0.88f),
                radius = r + 4.2.dp.toPx(),
                center = pos,
                style = Stroke(width = 1.15.dp.toPx()),
            )
            isOpen -> drawCircle(
                color = accentColor.copy(alpha = 0.72f),
                radius = r + 3.6.dp.toPx(),
                center = pos,
                style = Stroke(width = 1.0.dp.toPx()),
            )
        }
    }

    // Second pass: Understated minimalist focus ring on the selected / local-hub note
    reticleNode?.let { node ->
        val pos = vp.toScreen(node.x, node.y)
        val baseColor = nodeColorOf(node, defaultAccent)
        val ringTint = if (isDark) lerp(baseColor, Color.White, 0.16f) else baseColor

        // 1. Soft subtle ambient glow behind the selected dot
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    baseColor.copy(alpha = if (isDark) 0.28f else 0.15f),
                    baseColor.copy(alpha = if (isDark) 0.07f else 0.03f),
                    Color.Transparent,
                ),
                center = pos,
                radius = 22.dp.toPx(),
            ),
            radius = 22.dp.toPx(),
            center = pos,
        )

        // 2. Event-driven expanding selection ripple ring (settles to 0% GPU at rest)
        if (rippleProgress in 0.01f..0.99f) {
            val ripR = (10.5f + rippleProgress * 20f).dp.toPx()
            val ripAlpha = (1f - rippleProgress) * (1f - rippleProgress) * (if (isDark) 0.60f else 0.45f)
            drawCircle(
                color = ringTint.copy(alpha = ripAlpha),
                radius = ripR,
                center = pos,
                style = Stroke(width = 1.0.dp.toPx()),
            )
        }

        // 3. Single crisp concentric focus ring (clean & minimal, no crosshair ticks)
        drawCircle(
            color = ringTint.copy(alpha = if (isDark) 0.80f else 0.74f),
            radius = 10.2.dp.toPx(),
            center = pos,
            style = Stroke(width = 1.2.dp.toPx()),
        )

        // 4. Clean flat vibrant center dot
        drawCircle(
            color = baseColor,
            radius = 6.0.dp.toPx(),
            center = pos,
        )
    }
}

private fun DrawScope.drawSwissNodeLabels(
    labelOrder: List<NotesMapNode>,
    allNodes: List<NotesMapNode>,
    vp: ViewportTransform,
    isLocalRadar: Boolean,
    localCenterId: String?,
    openNodeId: String?,
    selectedNodeId: String?,
    hoveredNodeId: String?,
    focusedId: String?,
    focusedNeighborhood: Set<String>,
    neighborBadges: Map<String, NeighborSimilarityBadge>,
    searchMatchingIds: Set<String>,
    hasActiveSearch: Boolean,
    zoom: Float,
    maxLabelX: Float,
    isDark: Boolean,
    windowBg: Color,
    cardBg: Color,
    textColor: Color,
    textMuted: Color,
    textMeasurer: TextMeasurer,
) {
    val h = size.height
    val placedRects = ArrayList<Rect>(64)

    // Reserve node dot & reticle footprints first so no label ever sits on top of a dot
    for (node in allNodes) {
        val pos = vp.toScreen(node.x, node.y)
        val isReticle = node.id == selectedNodeId || (isLocalRadar && node.id == localCenterId && selectedNodeId == null)
        val padR = if (isReticle) 13.5.dp.toPx() else (swissNodeRadiusPx(node, density) + 3.dp.toPx())
        placedRects += Rect(pos.x - padR, pos.y - padR, pos.x + padR, pos.y + padR)
    }

    val maxLabels = when {
        isLocalRadar -> 28
        zoom >= 1.6f -> 60
        else -> 32
    }
    var drawnCount = 0

    val pctStyle = TextStyle(
        fontSize = 9.5.sp,
        fontWeight = FontWeight.Medium,
        fontFamily = FontFamily.Monospace,
    )
    val badgePadH = 5.5.dp.toPx()
    val badgePadV = 1.8.dp.toPx()
    val badgeGapY = 3.5.dp.toPx()

    for (node in labelOrder) {
        if (drawnCount >= maxLabels) break
        val isSelected = node.id == selectedNodeId || (isLocalRadar && node.id == localCenterId && selectedNodeId == null)
        val isHovered = node.id == hoveredNodeId
        val isSearchHit = node.id in searchMatchingIds
        val isOpen = node.id == openNodeId
        val isPrimary = isSelected || isHovered || isSearchHit
        val isNeighbor = focusedId != null && node.id in focusedNeighborhood

        if (hasActiveSearch && !isPrimary && !isNeighbor) continue
        if (!node.isIndexed && !isPrimary && !isNeighbor && zoom < 1.1f && node.explicitLinkCount == 0) continue

        val pos = vp.toScreen(node.x, node.y)
        if (pos.x < 4f || pos.x > maxLabelX || pos.y < 52.dp.toPx() || pos.y > h - 32.dp.toPx()) continue

        val truncated = if (node.title.length > 26) node.title.take(25) + "…" else node.title
        val textAlpha = when {
            isSelected || isHovered || isSearchHit || isOpen -> 1.0f
            isNeighbor || focusedId == null -> if (isDark) 0.92f else 0.90f
            else -> if (isDark) 0.78f else 0.76f
        }
        val titleStyle = TextStyle(
            fontSize = if (isSelected) 12.sp else 11.2.sp,
            fontWeight = when {
                isSelected || isHovered -> FontWeight.SemiBold
                isNeighbor || isOpen -> FontWeight.Medium
                else -> FontWeight.Normal
            },
            color = (if (node.isIndexed || isPrimary) textColor else textMuted).copy(alpha = textAlpha),
            shadow = Shadow(
                color = windowBg.copy(alpha = if (isDark) 0.92f else 0.88f),
                offset = Offset.Zero,
                blurRadius = 7f * density,
            ),
        )
        val measuredTitle: TextLayoutResult = textMeasurer.measure(text = truncated, style = titleStyle)

        // Optional tucked hairline '%' similarity badge directly beneath direct neighbor's title
        val simBadge = if (!isSelected) neighborBadges[node.id] else null
        val measuredPct = simBadge?.let { b ->
            val pctText = "${(b.weight * 100f).roundToInt()}%"
            val pctColor = if (isDark) lerp(b.tint, Color.White, 0.35f) else lerp(b.tint, Color.Black, 0.20f)
            textMeasurer.measure(pctText, style = pctStyle.copy(color = pctColor.copy(alpha = 0.94f)))
        }
        val badgeW = measuredPct?.let { it.size.width + badgePadH * 2 } ?: 0f
        val badgeH = measuredPct?.let { it.size.height + badgePadV * 2 } ?: 0f

        val blockW = max(measuredTitle.size.width.toFloat(), badgeW)
        val blockH = measuredTitle.size.height.toFloat() + (if (measuredPct != null) badgeGapY + badgeH else 0f)

        val dotClearR = if (isSelected) 14.5.dp.toPx() else (swissNodeRadiusPx(node, density) + 8.dp.toPx())
        val minLeft = 10.dp.toPx()
        val maxLeft = (maxLabelX - blockW).coerceAtLeast(minLeft)
        val minTop = 54.dp.toPx()
        val maxTop = (h - 36.dp.toPx() - blockH).coerceAtLeast(minTop)

        val rightLeft = (pos.x + dotClearR).coerceIn(minLeft, maxLeft)
        val leftLeft = (pos.x - dotClearR - blockW).coerceIn(minLeft, maxLeft)
        val centerLeft = (pos.x - blockW * 0.5f).coerceIn(minLeft, maxLeft)
        val titleAlignedTop = (pos.y - measuredTitle.size.height * 0.5f).coerceIn(minTop, maxTop)

        // Swiss primary placement: clean to the right of the dot, with graceful fallbacks
        val candidates = listOf(
            Rect(rightLeft, titleAlignedTop, rightLeft + blockW, titleAlignedTop + blockH),
            Rect(leftLeft, titleAlignedTop, leftLeft + blockW, titleAlignedTop + blockH),
            Rect(centerLeft, pos.y + dotClearR, centerLeft + blockW, pos.y + dotClearR + blockH),
            Rect(centerLeft, pos.y - dotClearR - blockH, centerLeft + blockW, pos.y - dotClearR),
        )

        val padCollision = 3.5.dp.toPx()
        val chosen = candidates.firstOrNull { cand ->
            cand.left >= minLeft - 1f &&
                cand.right <= maxLabelX + 1f &&
                cand.top >= minTop &&
                cand.bottom <= h - 34.dp.toPx() &&
                placedRects.none { it.overlaps(cand.inflate(padCollision)) }
        } ?: if (isSelected) candidates.first() else continue

        placedRects += chosen
        drawnCount++

        drawText(
            textLayoutResult = measuredTitle,
            topLeft = chosen.topLeft,
        )

        if (simBadge != null && measuredPct != null) {
            val badgeTopLeft = Offset(chosen.left, chosen.top + measuredTitle.size.height + badgeGapY)
            val badgeSize = Size(badgeW, badgeH)
            val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            drawRoundRect(
                color = cardBg.copy(alpha = if (isDark) 0.72f else 0.88f),
                topLeft = badgeTopLeft,
                size = badgeSize,
                cornerRadius = corner,
            )
            drawRoundRect(
                color = simBadge.tint.copy(alpha = if (isDark) 0.42f else 0.34f),
                topLeft = badgeTopLeft,
                size = badgeSize,
                cornerRadius = corner,
                style = Stroke(width = 0.75.dp.toPx()),
            )
            drawText(
                textLayoutResult = measuredPct,
                topLeft = Offset(badgeTopLeft.x + badgePadH, badgeTopLeft.y + badgePadV),
            )
        }
    }
}

private fun findSwissHitNode(
    pos: Offset,
    nodes: List<NotesMapNode>,
    vp: ViewportTransform,
    hitPadPx: Float,
): NotesMapNode? {
    var bestNode: NotesMapNode? = null
    var bestDist = Float.MAX_VALUE
    for (node in nodes) {
        val screenPos = vp.toScreen(node.x, node.y)
        val dist = hypot(pos.x - screenPos.x, pos.y - screenPos.y)
        val radius = hitPadPx + (if (node.isIndexed) 4f else 0f)
        if (dist <= radius && dist < bestDist) {
            bestDist = dist
            bestNode = node
        }
    }
    return bestNode
}
