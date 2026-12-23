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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.data.search.semantic.NotesMapEdgeKind
import com.melanoxy.noteelus.data.search.semantic.NotesMapGraph
import com.melanoxy.noteelus.data.search.semantic.NotesMapNode
import com.melanoxy.noteelus.data.search.semantic.NotesMapNodeKind
import com.melanoxy.noteelus.core.designsystem.theme.accentColorOf
import com.melanoxy.noteelus.core.designsystem.theme.containerSwatchOf
import kotlinx.coroutines.launch
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal class NotesMapTopoInteractionState(initialSelectedId: String?) {
    var lastSelectedForRipple: String? = initialSelectedId
}

internal class NotesMapTopoCache {
    class IslandBitmapEntry(
        var key: Any? = null,
        var bitmap: ImageBitmap? = null,
    )

    data class TextCacheKey(
        val text: String,
        val fontSize: Float,
        val weight: Int,
        val colorValue: ULong,
    )

    val entries: MutableMap<String, IslandBitmapEntry> = HashMap()
    val drawScope = CanvasDrawScope()
    val gridPoints = ArrayList<Offset>(256)
    val textLayouts = HashMap<TextCacheKey, TextLayoutResult>(128)
    val reusableEdgePath = Path()

    fun measureCached(
        textMeasurer: TextMeasurer,
        text: String,
        style: TextStyle,
    ): TextLayoutResult {
        if (textLayouts.size > 400) textLayouts.clear()
        val key = TextCacheKey(
            text = text,
            fontSize = style.fontSize.value,
            weight = style.fontWeight?.weight ?: 400,
            colorValue = style.color.value,
        )
        return textLayouts.getOrPut(key) { textMeasurer.measure(text = text, style = style) }
    }
}

private data class WorldTopographicIsland(
    val id: String,
    val color: Color,
    val lobes: List<TopographicLobe>,
    val worldBounds: Rect,
    val worldCenter: Offset,
    val worldRadiusX: Float,
    val worldRadiusY: Float,
    val memberCount: Int,
    val signature: Int,
)

private data class EdgePctCandidate(
    val p1: Offset,
    val ctrl: Offset,
    val p2: Offset,
    val weight: Float,
    val tint: Color,
)

private fun nodeColorOf(node: NotesMapNode, defaultAccent: AccentColor): Color =
    node.containerColor?.let(::containerSwatchOf) ?: accentColorOf(node.spaceAccentColor ?: defaultAccent)

private fun originalNodeRadiusPx(
    node: NotesMapNode,
    densityPx: Float,
    isLocalRadar: Boolean,
    localCenterId: String?,
): Float {
    if (isLocalRadar && node.id == localCenterId) return 11.5f * densityPx
    if (node.kind != NotesMapNodeKind.NOTE) return 4.6f * densityPx
    if (!node.isIndexed) return 4.6f * densityPx
    val degree = (node.explicitLinkCount + node.semanticNeighborCount).coerceAtMost(8)
    return (5.2f + degree * 0.45f) * densityPx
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
    topReservedDp: Float = 56f,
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
    gridDotColor: Color,
    defaultAccent: AccentColor,
    textMeasurer: TextMeasurer,
    shaderKit: NotesMapShaderKit,
    modifier: Modifier = Modifier,
) {
    val nodeById = remember(graph.nodes) { graph.nodes.associateBy { it.id } }
    val focusedId = hoveredNodeId ?: selectedNodeId ?: if (isLocalRadar) localCenterId else null
    val latestNodes by rememberUpdatedState(graph.nodes)
    val latestBounds by rememberUpdatedState(bounds)
    val latestTopReservedDp by rememberUpdatedState(topReservedDp)
    val latestRightReservedDp by rememberUpdatedState(rightReservedDp)
    val latestZoom by rememberUpdatedState(zoom)
    val latestPanOffset by rememberUpdatedState(panOffset)
    val latestHoveredNodeId by rememberUpdatedState(hoveredNodeId)
    val latestOnZoomPan by rememberUpdatedState(onZoomPan)
    val latestOnHoverNode by rememberUpdatedState(onHoverNode)
    val latestOnTapNode by rememberUpdatedState(onTapNode)
    val latestOnDoubleTapNode by rememberUpdatedState(onDoubleTapNode)

    val worldIslands = remember(graph, nodeById, isLocalRadar, localCenterId, defaultAccent, bounds.halfSpan) {
        buildWorldTopographicIslands(
            graph = graph,
            nodeById = nodeById,
            boundsHalfSpan = bounds.halfSpan,
            isLocalRadar = isLocalRadar,
            localCenterId = localCenterId,
            defaultAccent = defaultAccent,
        )
    }

    val rippleAnim = remember { Animatable(1f) }
    val interactionState = remember { NotesMapTopoInteractionState(selectedNodeId) }

    LaunchedEffect(selectedNodeId) {
        val isNewSelection = selectedNodeId != null && selectedNodeId != interactionState.lastSelectedForRipple
        if (isNewSelection) {
            launch {
                rippleAnim.snapTo(0f)
                rippleAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
                )
            }
        }
        interactionState.lastSelectedForRipple = selectedNodeId
    }

    val rippleProgress = rippleAnim.value
    val hasIndexedNodes = remember(graph.nodes) { graph.nodes.any { it.isIndexed } }

    val labelOrder = remember(
        graph.nodes,
        openNodeId,
        selectedNodeId,
        hoveredNodeId,
        focusedNeighborhood,
        searchMatchingIds,
    ) {
        graph.nodes.sortedWith(
            compareByDescending<NotesMapNode> { it.id == hoveredNodeId || it.id == selectedNodeId }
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
                            topReservedPx = latestTopReservedDp * density,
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
                                            topReservedPx = latestTopReservedDp * density,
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
                                        val vp = viewportOf(
                                            width = size.width.toFloat(),
                                            height = size.height.toFloat(),
                                            rightReservedPx = latestRightReservedDp * density,
                                            topReservedPx = latestTopReservedDp * density,
                                            bottomReservedPx = 42f * density,
                                            bounds = latestBounds,
                                            zoom = latestZoom,
                                            panOffset = latestPanOffset,
                                        )
                                        val hitId = findSwissHitNode(pos, latestNodes, vp, hitPadPx = 14f * density)?.id
                                        if (hitId != latestHoveredNodeId) {
                                            latestOnHoverNode(hitId)
                                        }
                                    }
                                }
                                PointerEventType.Exit -> {
                                    if (latestHoveredNodeId != null) {
                                        latestOnHoverNode(null)
                                    }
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
                                topReservedPx = latestTopReservedDp * density,
                                bottomReservedPx = 42f * density,
                                bounds = latestBounds,
                                zoom = latestZoom,
                                panOffset = latestPanOffset,
                            )
                            val hit = findSwissHitNode(pos, latestNodes, vp, hitPadPx = 14f * density)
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
                topReservedPx = topReservedDp * density,
                bottomReservedPx = 42f * density,
                bounds = bounds,
                zoom = zoom,
                panOffset = panOffset,
            )

            // 1. Minimalist single-call micro-dot field (zero graph-paper lines, zero frame overhead)
            drawQuietDotMatrix(
                topoCache = topoCache,
                vp = vp,
                zoom = zoom,
                gridDotColor = gridDotColor,
            )

            // 2. World-space cached crisp Retina SkSL Topographic Contour Field (0 shader cost on pan/zoom/hover/click)
            drawCachedTopographicField(
                topoCache = topoCache,
                shaderKit = shaderKit,
                worldIslands = worldIslands,
                vp = vp,
                zoom = zoom,
                boundsHalfSpan = bounds.halfSpan,
                isDark = isDark,
                isLocalRadar = isLocalRadar,
            )

            // 3. Concentric Dashed Similarity Rings (Local mode only)
            if (isLocalRadar) {
                drawSwissLocalRadarRings(
                    topoCache = topoCache,
                    radarCenter = vp.toScreen(0f, 0f),
                    vpScale = vp.scale,
                    textMuted = textMuted,
                    textHint = textHint,
                    isDark = isDark,
                    radarRingDash = radarRingDash,
                    textMeasurer = textMeasurer,
                )
            }

            // 4. Luminous Fine Curved Bezier Filaments (exact original style)
            val edgePctBadges = drawOriginalFilaments(
                topoCache = topoCache,
                graph = graph,
                nodeById = nodeById,
                vp = vp,
                isLocalRadar = isLocalRadar,
                localCenterId = localCenterId,
                focusedId = focusedId,
                searchMatchingIds = searchMatchingIds,
                hasActiveSearch = hasActiveSearch,
                similarityThreshold = similarityThreshold,
                accentColor = accentColor,
                linkColor = linkColor,
                textMuted = textMuted,
                defaultAccent = defaultAccent,
                attachmentDash = attachmentDash,
            )

            // 5. Original Jewel-Like Nodes with Specular Glint & Clean Focus Rings
            drawOriginalNodes(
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

            // 6. Original Borderless Editorial Labels + Quiet On-Line Similarity % Badges
            val maxLabelX = (w - rightInsetPx - 8.dp.toPx()).coerceAtLeast(100f)
            val minLabelTopPx = (topReservedDp - 2f).coerceAtLeast(16f).dp.toPx()
            val minLabelBottomInsetPx = (if (topReservedDp > 60f) 54f else 36f).dp.toPx()
            val placedLabelRects = ArrayList<Rect>(64)
            drawOriginalNodeLabels(
                topoCache = topoCache,
                labelOrder = labelOrder,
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
                hasIndexedNodes = hasIndexedNodes,
                zoom = zoom,
                maxLabelX = maxLabelX,
                minLabelTopPx = minLabelTopPx,
                minLabelBottomInsetPx = minLabelBottomInsetPx,
                windowBg = windowBg,
                cardBg = cardBg,
                textColor = textColor,
                textMuted = textMuted,
                defaultAccent = defaultAccent,
                textMeasurer = textMeasurer,
                placedLabelRects = placedLabelRects,
            )

            if (edgePctBadges.isNotEmpty()) {
                drawOriginalEdgeSimilarityBadges(
                    topoCache = topoCache,
                    edgePctBadges = edgePctBadges,
                    maxLabelX = maxLabelX,
                    minLabelTopPx = (topReservedDp - 4f).coerceAtLeast(16f).dp.toPx(),
                    minLabelBottomInsetPx = (if (topReservedDp > 60f) 50f else 32f).dp.toPx(),
                    windowBg = windowBg,
                    textMeasurer = textMeasurer,
                    placedLabelRects = placedLabelRects,
                )
            }
        }
    }
}

private fun DrawScope.drawQuietDotMatrix(
    topoCache: NotesMapTopoCache,
    vp: ViewportTransform,
    zoom: Float,
    gridDotColor: Color,
) {
    val w = size.width
    val h = size.height
    if (w < 4f || h < 4f) return

    val gridSpacing = (24f * density * zoom.coerceIn(0.75f, 1.35f)).coerceAtLeast(18f)
    val offsetX = ((vp.originScreen.x % gridSpacing) + gridSpacing) % gridSpacing
    val offsetY = ((vp.originScreen.y % gridSpacing) + gridSpacing) % gridSpacing

    val pts = topoCache.gridPoints
    pts.clear()
    var gx = offsetX
    while (gx < w) {
        var gy = offsetY
        while (gy < h) {
            pts.add(Offset(gx, gy))
            gy += gridSpacing
        }
        gx += gridSpacing
    }
    if (pts.isNotEmpty()) {
        drawPoints(
            points = pts,
            pointMode = PointMode.Points,
            color = gridDotColor,
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

private fun buildWorldTopographicIslands(
    graph: NotesMapGraph,
    nodeById: Map<String, NotesMapNode>,
    boundsHalfSpan: Float,
    isLocalRadar: Boolean,
    localCenterId: String?,
    defaultAccent: AccentColor,
): List<WorldTopographicIsland> {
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
        val bySpace = graph.nodes.filter { it.isIndexed }.groupBy { it.spaceId }
        for ((spaceId, members) in bySpace) {
            if (members.size < 2) continue
            val cColor = nodeColorOf(members.first(), defaultAccent)
            rawGroups += Triple("space-$spaceId", cColor, members)
        }
    }

    // Reference world-to-pixel ratio for normal desktop scale (keeps island relief consistent across window sizes)
    val refPpu = 310f / boundsHalfSpan.coerceAtLeast(0.45f)
    val islands = ArrayList<WorldTopographicIsland>(rawGroups.size)

    for ((groupId, cColor, members) in rawGroups) {
        var cx = 0f
        var cy = 0f
        for (m in members) {
            cx += m.x
            cy += m.y
        }
        cx /= members.size
        cy /= members.size

        var sumDistSq = 0f
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (m in members) {
            val dx = m.x - cx
            val dy = m.y - cy
            sumDistSq += dx * dx + dy * dy
            if (m.x < minX) minX = m.x
            if (m.x > maxX) maxX = m.x
            if (m.y < minY) minY = m.y
            if (m.y > maxY) maxY = m.y
        }
        val rmsSpread = sqrt(sumDistSq / members.size.coerceAtLeast(1))
        val minSpreadWorld = (if (members.size <= 2) 38f else 50f) / refPpu
        val effectiveSpread = max(rmsSpread, minSpreadWorld)

        val sigmaNode = (effectiveSpread * (if (members.size <= 2) 0.40f else 0.53f))
            .coerceIn(32f / refPpu, 128f / refPpu)
        val sigmaBasin = (effectiveSpread * (if (members.size <= 2) 0.64f else 0.84f))
            .coerceIn(50f / refPpu, 200f / refPpu)
        val invNodeSq = 1f / (sigmaNode * sigmaNode)
        val invBasinSq = 1f / (sigmaBasin * sigmaBasin)

        data class WeightedPt(var x: Float, var y: Float, var weight: Float)
        val reduced = members.map { node ->
            val deg = (node.explicitLinkCount + node.semanticNeighborCount).coerceAtMost(8)
            val w = when {
                isLocalRadar && node.id == localCenterId -> 1.46f
                deg >= 4 -> 1.15f
                else -> 1.0f
            }
            WeightedPt(node.x, node.y, w)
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
            rawLobes += TopographicLobe(Offset(rp.x, rp.y), invNodeSq, rp.weight)
        }
        val basinWeight = if (members.size <= 2) 0.50f else 0.82f * sqrt(reduced.size.toFloat())
        rawLobes += TopographicLobe(Offset(cx, cy), invBasinSq, basinWeight)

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

        // Proportionally scale peak height (and therefore ring count) to cluster member count:
        // 2 nodes -> 2 quiet rings, 3 nodes -> 3 rings, 4-5 nodes -> 4-5 rings, 6+/Local -> 5-6 rings
        val targetPeak = when {
            isLocalRadar || members.size >= 6 -> 2.55f
            members.size >= 4 -> 1.62f
            members.size == 3 -> 0.88f
            else -> 0.52f
        }
        val normScale = targetPeak / peakE
        val normalizedLobes = rawLobes.map { it.copy(weight = it.weight * normScale) }

        val padMult = if (members.size <= 2) 1.65f else 2.0f
        val pad = max(sigmaBasin * padMult, sigmaNode * (padMult + 0.25f))
        val worldBounds = Rect(minX - pad, minY - pad, maxX + pad, maxY + pad)

        var sig = members.size * 31 + cColor.value.hashCode()
        for (m in members) {
            sig = sig * 31 + (m.x * 1000f).roundToInt() * 17 + (m.y * 1000f).roundToInt()
        }

        islands += WorldTopographicIsland(
            id = groupId,
            color = cColor,
            lobes = normalizedLobes,
            worldBounds = worldBounds,
            worldCenter = Offset(cx, cy),
            worldRadiusX = (maxX - minX) * 0.5f + sigmaNode * 0.80f,
            worldRadiusY = (maxY - minY) * 0.5f + sigmaNode * 0.80f,
            memberCount = members.size,
            signature = sig,
        )
    }
    return islands
}

private fun DrawScope.drawFallbackTopographicIsland(
    island: WorldTopographicIsland,
    vp: ViewportTransform,
    isDark: Boolean,
    isLocalRadar: Boolean,
) {
    val ringCount = when {
        island.memberCount >= 6 || isLocalRadar -> 5
        island.memberCount >= 4 -> 4
        island.memberCount == 3 -> 3
        else -> 2
    }
    val center = vp.toScreen(island.worldCenter.x, island.worldCenter.y)
    val rxMax = island.worldRadiusX * vp.scale
    val ryMax = island.worldRadiusY * vp.scale
    val baseAlpha = if (isDark) 0.25f else 0.22f
    for (ring in 1..ringCount) {
        val frac = ring / ringCount.toFloat()
        val rx = rxMax * frac
        val ry = ryMax * frac
        drawOval(
            color = island.color.copy(alpha = baseAlpha * (0.65f + 0.35f * (1f - frac))),
            topLeft = Offset(center.x - rx, center.y - ry),
            size = Size(rx * 2f, ry * 2f),
            style = Stroke(width = 0.9.dp.toPx()),
        )
    }
}

private fun DrawScope.drawCachedTopographicField(
    topoCache: NotesMapTopoCache,
    shaderKit: NotesMapShaderKit,
    worldIslands: List<WorldTopographicIsland>,
    vp: ViewportTransform,
    zoom: Float,
    boundsHalfSpan: Float,
    isDark: Boolean,
    isLocalRadar: Boolean,
) {
    if (worldIslands.isEmpty() || size.width < 4f || size.height < 4f) return
    val viewportRect = Rect(0f, 0f, size.width, size.height)

    if (!shaderKit.isAvailable || !supportsRuntimeShaderOnCanvas()) {
        for (island in worldIslands) {
            val tl = vp.toScreen(island.worldBounds.left, island.worldBounds.top)
            val br = vp.toScreen(island.worldBounds.right, island.worldBounds.bottom)
            if (!Rect(tl.x, tl.y, br.x, br.y).overlaps(viewportRect)) continue
            drawFallbackTopographicIsland(island, vp, isDark, isLocalRadar)
        }
        return
    }

    if (!shaderKit.supportsOffscreenBitmap) {
        if (topoCache.entries.isNotEmpty()) topoCache.entries.clear()
        val invScaleSq = 1f / (vp.scale * vp.scale).coerceAtLeast(1e-6f)
        for (island in worldIslands) {
            val tl = vp.toScreen(island.worldBounds.left, island.worldBounds.top)
            val br = vp.toScreen(island.worldBounds.right, island.worldBounds.bottom)
            val screenW = (br.x - tl.x).roundToInt()
            val screenH = (br.y - tl.y).roundToInt()
            if (screenW <= 2 || screenH <= 2) continue
            if (!Rect(tl.x, tl.y, br.x, br.y).overlaps(viewportRect)) continue

            val drawLeft = max(tl.x, 0f)
            val drawTop = max(tl.y, 0f)
            val drawRight = min(br.x, size.width)
            val drawBottom = min(br.y, size.height)
            if (drawRight <= drawLeft || drawBottom <= drawTop) continue

            val screenLobes = island.lobes.map { lobe ->
                TopographicLobe(
                    center = vp.toScreen(lobe.center.x, lobe.center.y),
                    invSigmaSq = lobe.invSigmaSq * invScaleSq,
                    weight = lobe.weight,
                )
            }
            val brush = shaderKit.topographicClusterBrush(
                color = island.color,
                isDark = isDark,
                focusBoost = if (isLocalRadar) 0.55f else 0.15f,
                density = density.coerceAtLeast(0.75f),
                focusPos = null,
                lobes = screenLobes,
            )
            val drawn = brush != null && runCatching {
                drawRect(
                    brush = brush,
                    topLeft = Offset(drawLeft, drawTop),
                    size = Size(drawRight - drawLeft, drawBottom - drawTop),
                )
            }.isSuccess
            if (!drawn) {
                drawFallbackTopographicIsland(island, vp, isDark, isLocalRadar)
            }
        }
        return
    }

    val activeIds = worldIslands.mapTo(HashSet(worldIslands.size)) { it.id }
    val staleKeys = topoCache.entries.keys.filter { it !in activeIds }
    for (k in staleKeys) topoCache.entries.remove(k)

    // Coarse zoom tier (0 / 1 / 2) keeps continuous zooming 100% cache-hit with Retina-crisp contours
    val zoomTier = when {
        zoom < 0.65f -> 0
        zoom < 1.75f -> 1
        else -> 2
    }
    val tierMult = when (zoomTier) {
        0 -> 0.70f
        2 -> 1.75f
        else -> 1.0f
    }
    val texPpu = (360f * density / boundsHalfSpan.coerceAtLeast(0.45f)) * tierMult
    val maxTexSide = (512f * density).roundToInt().coerceIn(512, 1024)

    for (island in worldIslands) {
        val tl = vp.toScreen(island.worldBounds.left, island.worldBounds.top)
        val br = vp.toScreen(island.worldBounds.right, island.worldBounds.bottom)
        val screenW = (br.x - tl.x).roundToInt()
        val screenH = (br.y - tl.y).roundToInt()
        if (screenW <= 2 || screenH <= 2) continue
        if (!Rect(tl.x, tl.y, br.x, br.y).overlaps(viewportRect)) continue

        val rawTexW = island.worldBounds.width * texPpu
        val rawTexH = island.worldBounds.height * texPpu
        val capScale = min(1f, maxTexSide.toFloat() / max(rawTexW, rawTexH).coerceAtLeast(1f))
        val bmpW = (rawTexW * capScale).roundToInt().coerceIn(32, maxTexSide)
        val bmpH = (rawTexH * capScale).roundToInt().coerceIn(32, maxTexSide)
        val sx = bmpW.toFloat() / island.worldBounds.width
        val sy = bmpH.toFloat() / island.worldBounds.height
        val sAvg = (sx + sy) * 0.5f
        val effectiveDensity = density * capScale * tierMult

        val islandKey = listOf(
            island.id,
            island.signature,
            bmpW,
            bmpH,
            isDark,
            isLocalRadar,
            zoomTier,
        )
        val entry = topoCache.entries.getOrPut(island.id) { NotesMapTopoCache.IslandBitmapEntry() }
        if (entry.bitmap == null || entry.bitmap?.width != bmpW || entry.bitmap?.height != bmpH || entry.key != islandKey) {
            val bmp = entry.bitmap?.takeIf { it.width == bmpW && it.height == bmpH }
                ?: ImageBitmap(bmpW, bmpH).also { entry.bitmap = it }

            val ox = island.worldBounds.left
            val oy = island.worldBounds.top
            val localLobes = island.lobes.map { lobe ->
                TopographicLobe(
                    center = Offset((lobe.center.x - ox) * sx, (lobe.center.y - oy) * sy),
                    invSigmaSq = lobe.invSigmaSq / (sAvg * sAvg),
                    weight = lobe.weight,
                )
            }

            val brush = shaderKit.topographicClusterBrush(
                color = island.color,
                isDark = isDark,
                focusBoost = if (isLocalRadar) 0.55f else 0.15f,
                density = effectiveDensity.coerceAtLeast(0.75f),
                focusPos = null,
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
                dstOffset = IntOffset(tl.x.roundToInt(), tl.y.roundToInt()),
                dstSize = IntSize(screenW, screenH),
                filterQuality = FilterQuality.High,
            )
        }
    }
}

private fun DrawScope.drawSwissLocalRadarRings(
    topoCache: NotesMapTopoCache,
    radarCenter: Offset,
    vpScale: Float,
    textMuted: Color,
    textHint: Color,
    isDark: Boolean,
    radarRingDash: PathEffect,
    textMeasurer: TextMeasurer,
) {
    val rings = listOf(0.30f to "85%", 0.56f to "70%", 0.82f to "55%")
    val tickStyle = TextStyle(fontSize = 9.sp, fontWeight = FontWeight.Medium, color = textHint.copy(alpha = 0.75f))
    for ((rWorld, label) in rings) {
        val rPx = rWorld * vpScale
        drawCircle(
            color = textMuted.copy(alpha = if (isDark) 0.14f else 0.18f),
            radius = rPx,
            center = radarCenter,
            style = Stroke(width = 0.65.dp.toPx(), pathEffect = radarRingDash),
        )
        val measured = topoCache.measureCached(textMeasurer, label, tickStyle)
        val lx = radarCenter.x - measured.size.width * 0.5f
        val ly = radarCenter.y - rPx - measured.size.height - 2.dp.toPx()
        drawText(measured, topLeft = Offset(lx, ly))
    }
}

private fun DrawScope.drawOriginalFilaments(
    topoCache: NotesMapTopoCache,
    graph: NotesMapGraph,
    nodeById: Map<String, NotesMapNode>,
    vp: ViewportTransform,
    isLocalRadar: Boolean,
    localCenterId: String?,
    focusedId: String?,
    searchMatchingIds: Set<String>,
    hasActiveSearch: Boolean,
    similarityThreshold: Float,
    accentColor: Color,
    linkColor: Color,
    textMuted: Color,
    defaultAccent: AccentColor,
    attachmentDash: PathEffect,
): List<EdgePctCandidate> {
    val activePercentageAnchorId = when {
        isLocalRadar -> localCenterId
        focusedId != null -> focusedId
        else -> null
    }
    val edgePctBadges = mutableListOf<EdgePctCandidate>()
    val edgePath = topoCache.reusableEdgePath

    for (edge in graph.edges) {
        val src = nodeById[edge.sourceId] ?: continue
        val dst = nodeById[edge.targetId] ?: continue
        val p1 = vp.toScreen(src.x, src.y)
        val p2 = vp.toScreen(dst.x, dst.y)
        val dx = p2.x - p1.x
        val dy = p2.y - p1.y
        val len = hypot(dx, dy)
        val sign = if (((edge.sourceId.hashCode() * 31 + edge.targetId.hashCode()) and 1) == 0) 1f else -1f
        val curveOffset = if (len > 1f) (len * 0.12f).coerceAtMost(34.dp.toPx()) * sign else 0f
        val ctrl = if (len > 1f) {
            Offset((p1.x + p2.x) * 0.5f + (-dy / len) * curveOffset, (p1.y + p2.y) * 0.5f + (dx / len) * curveOffset)
        } else {
            Offset((p1.x + p2.x) * 0.5f, (p1.y + p2.y) * 0.5f)
        }

        edgePath.reset()
        edgePath.moveTo(p1.x, p1.y)
        edgePath.quadraticTo(ctrl.x, ctrl.y, p2.x, p2.y)

        val isFocusedEdge = focusedId != null && (edge.sourceId == focusedId || edge.targetId == focusedId)
        val isAnchorEdge = activePercentageAnchorId != null && (edge.sourceId == activePercentageAnchorId || edge.targetId == activePercentageAnchorId)
        val isSearchMatchedEdge = hasActiveSearch && (edge.sourceId in searchMatchingIds || edge.targetId in searchMatchingIds)
        val dimAlphaFactor = when {
            hasActiveSearch && !isSearchMatchedEdge -> 0.20f
            focusedId != null && !isFocusedEdge -> 0.34f
            else -> 1f
        }

        val c1 = nodeColorOf(src, defaultAccent)
        val c2 = nodeColorOf(dst, defaultAccent)

        when (edge.kind) {
            NotesMapEdgeKind.EXPLICIT_LINK -> {
                val alpha = (if (isFocusedEdge) 0.88f else 0.44f) * dimAlphaFactor
                val strokeW = (if (isFocusedEdge) 1.55f else 1.05f).dp.toPx()
                if (isFocusedEdge) {
                    drawPath(
                        path = edgePath,
                        color = linkColor.copy(alpha = 0.14f),
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
                drawPath(
                    path = edgePath,
                    color = linkColor.copy(alpha = alpha),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                )
            }

            NotesMapEdgeKind.SEMANTIC -> {
                val strength = ((edge.weight - similarityThreshold) / (1f - similarityThreshold).coerceAtLeast(0.05f))
                    .coerceIn(0f, 1f)
                val baseAlpha = 0.18f + 0.24f * strength
                val alpha = (if (isFocusedEdge) 0.78f else baseAlpha) * dimAlphaFactor
                val strokeW = (if (isFocusedEdge) 1.35f else (0.75f + 0.55f * strength)).dp.toPx()

                if (c1 == c2) {
                    if (isFocusedEdge) {
                        drawPath(
                            path = edgePath,
                            color = c1.copy(alpha = 0.15f),
                            style = Stroke(width = 3.8.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                    drawPath(
                        path = edgePath,
                        color = c1.copy(alpha = alpha),
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                    )
                } else {
                    if (isFocusedEdge) {
                        drawPath(
                            path = edgePath,
                            brush = Brush.linearGradient(
                                colors = listOf(c1.copy(alpha = 0.15f), c2.copy(alpha = 0.15f)),
                                start = p1,
                                end = p2,
                            ),
                            style = Stroke(width = 3.8.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                    drawPath(
                        path = edgePath,
                        brush = Brush.linearGradient(
                            colors = listOf(c1.copy(alpha = alpha), c2.copy(alpha = alpha)),
                            start = p1,
                            end = p2,
                        ),
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                    )
                }
                if (isAnchorEdge && edgePctBadges.size < 6) {
                    edgePctBadges += EdgePctCandidate(p1, ctrl, p2, edge.weight, if (isFocusedEdge) accentColor else textMuted)
                }
            }

            NotesMapEdgeKind.ATTACHMENT -> {
                val alpha = (if (isFocusedEdge) 0.65f else 0.30f) * dimAlphaFactor
                drawPath(
                    path = edgePath,
                    color = textMuted.copy(alpha = alpha),
                    style = Stroke(width = 0.85.dp.toPx(), pathEffect = attachmentDash, cap = StrokeCap.Round),
                )
            }
        }
    }
    return edgePctBadges
}

private fun DrawScope.drawOriginalNodes(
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
    for (node in graph.nodes) {
        val pos = vp.toScreen(node.x, node.y)
        val r = originalNodeRadiusPx(node, density, isLocalRadar, localCenterId)
        val baseColor = nodeColorOf(node, defaultAccent)

        val isHero = node.id == hoveredNodeId || node.id == selectedNodeId || (isLocalRadar && node.id == localCenterId)
        val isOpen = node.id == openNodeId
        val isSearchHit = node.id in searchMatchingIds
        val inFocusedNeighborhood = focusedId == null || node.id in focusedNeighborhood

        val alpha = when {
            hasActiveSearch && !isSearchHit && !isHero -> 0.25f
            focusedId != null && !inFocusedNeighborhood -> 0.45f
            else -> 1f
        }

        if (isHero) {
            // Soft radial spotlight directly behind the focused node (zero shader rebuild needed)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        baseColor.copy(alpha = if (isDark) 0.22f else 0.12f),
                        Color.Transparent,
                    ),
                    center = pos,
                    radius = r + 32.dp.toPx(),
                ),
                radius = r + 32.dp.toPx(),
                center = pos,
            )
        }

        if (node.kind == NotesMapNodeKind.NOTE) {
            if (node.isIndexed) {
                drawCircle(color = baseColor.copy(alpha = alpha), radius = r, center = pos)
                drawCircle(
                    color = Color.White.copy(alpha = 0.42f * alpha),
                    radius = (r * 0.28f).coerceAtLeast(1.1f),
                    center = Offset(pos.x - r * 0.28f, pos.y - r * 0.28f),
                )
            } else {
                drawCircle(
                    color = windowBg.copy(alpha = 0.85f * alpha),
                    radius = r,
                    center = pos,
                )
                drawCircle(
                    color = baseColor.copy(alpha = 0.62f * alpha),
                    radius = r,
                    center = pos,
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
        } else {
            val d = r * 1.2f
            val diamond = Path().apply {
                moveTo(pos.x, pos.y - d)
                lineTo(pos.x + d, pos.y)
                lineTo(pos.x, pos.y + d)
                lineTo(pos.x - d, pos.y)
                close()
            }
            drawPath(path = diamond, color = baseColor.copy(alpha = 0.88f * alpha))
        }

        if (isOpen && !isHero) {
            drawCircle(
                color = accentColor.copy(alpha = 0.72f),
                radius = r + 3.2.dp.toPx(),
                center = pos,
                style = Stroke(width = 1.dp.toPx()),
            )
        }
        if (isHero) {
            drawCircle(
                color = baseColor.copy(alpha = 0.85f),
                radius = r + 4.5.dp.toPx(),
                center = pos,
                style = Stroke(width = 1.1.dp.toPx()),
            )
            drawCircle(
                color = baseColor.copy(alpha = 0.24f),
                radius = r + 9.5.dp.toPx(),
                center = pos,
                style = Stroke(width = 0.75.dp.toPx()),
            )
            if (node.id == selectedNodeId && rippleProgress in 0.01f..0.99f) {
                val ripR = r + (6f + rippleProgress * 18f).dp.toPx()
                val ripA = (1f - rippleProgress) * (1f - rippleProgress) * 0.45f
                drawCircle(
                    color = baseColor.copy(alpha = ripA),
                    radius = ripR,
                    center = pos,
                    style = Stroke(width = 0.9.dp.toPx()),
                )
            }
        } else if (isSearchHit) {
            drawCircle(
                color = accentColor.copy(alpha = 0.88f),
                radius = r + 3.5.dp.toPx(),
                center = pos,
                style = Stroke(width = 0.9.dp.toPx()),
            )
        }
    }
}

private fun DrawScope.drawOriginalNodeLabels(
    topoCache: NotesMapTopoCache,
    labelOrder: List<NotesMapNode>,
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
    hasIndexedNodes: Boolean,
    zoom: Float,
    maxLabelX: Float,
    minLabelTopPx: Float,
    minLabelBottomInsetPx: Float,
    windowBg: Color,
    cardBg: Color,
    textColor: Color,
    textMuted: Color,
    defaultAccent: AccentColor,
    textMeasurer: TextMeasurer,
    placedLabelRects: MutableList<Rect>,
) {
    val h = size.height
    val labelStyle = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
    val maxLabels = when {
        isLocalRadar -> 28
        zoom >= 1.6f -> 60
        else -> 28
    }
    val nodeObstacles = labelOrder.map { n ->
        val p = vp.toScreen(n.x, n.y)
        val nr = originalNodeRadiusPx(n, density, isLocalRadar, localCenterId) + 3.dp.toPx()
        n.id to Rect(p.x - nr, p.y - nr, p.x + nr, p.y + nr)
    }

    for (node in labelOrder) {
        if (placedLabelRects.size >= maxLabels) break
        val isPrimaryFocus = node.id == hoveredNodeId ||
            node.id == selectedNodeId ||
            (isLocalRadar && node.id == localCenterId)
        val isSearchHit = node.id in searchMatchingIds
        val isHero = isPrimaryFocus || isSearchHit
        val isOpen = node.id == openNodeId
        val isNeighborOfFocus = focusedId != null && node.id in focusedNeighborhood
        val keepMutedAmbient = focusedId != null && !isHero && !isNeighborOfFocus && node.isIndexed

        if (hasActiveSearch && !isHero && !isNeighborOfFocus) continue
        if (!node.isIndexed && hasIndexedNodes && !isHero && !isNeighborOfFocus && zoom < 1.1f && node.explicitLinkCount == 0) continue

        val pos = vp.toScreen(node.x, node.y)
        if (pos.x < 0f || pos.x > maxLabelX || pos.y < (minLabelTopPx - 2.dp.toPx()) || pos.y > h - (minLabelBottomInsetPx - 4.dp.toPx())) continue

        val truncated = if (node.title.length > 26) node.title.take(25) + "…" else node.title
        val textAlpha = when {
            isHero || isOpen || isNeighborOfFocus || focusedId == null -> 0.96f
            keepMutedAmbient -> 0.70f
            else -> 0.58f
        }
        val measured = topoCache.measureCached(
            textMeasurer = textMeasurer,
            text = truncated,
            style = labelStyle.copy(
                fontWeight = if (isHero || isOpen) FontWeight.SemiBold else FontWeight.Medium,
                color = (if (node.isIndexed || isHero) textColor else textMuted).copy(alpha = textAlpha),
            ),
        )
        val padH = if (isHero) 7.dp.toPx() else 4.dp.toPx()
        val padV = if (isHero) 3.dp.toPx() else 1.5.dp.toPx()
        val r = originalNodeRadiusPx(node, density, isLocalRadar, localCenterId)
        val boxW = measured.size.width + padH * 2
        val boxH = measured.size.height + padV * 2
        val minLeft = 10.dp.toPx()
        val maxLeft = (maxLabelX - boxW).coerceAtLeast(minLeft)
        val boxLeft = (pos.x - boxW * 0.5f).coerceIn(minLeft, maxLeft)
        val gap = 6.dp.toPx()
        val hGap = 7.dp.toPx()
        val rightLeft = (pos.x + r + hGap).coerceIn(minLeft, maxLeft)
        val leftLeft = (pos.x - r - hGap - boxW).coerceIn(minLeft, maxLeft)
        val midTop = (pos.y - boxH * 0.5f).coerceIn(minLabelTopPx, (h - minLabelBottomInsetPx - boxH).coerceAtLeast(minLabelTopPx))
        val candidates = listOf(
            Rect(boxLeft, pos.y + r + gap, boxLeft + boxW, pos.y + r + gap + boxH),
            Rect(boxLeft, pos.y - r - gap - boxH, boxLeft + boxW, pos.y - r - gap),
            Rect(rightLeft, midTop, rightLeft + boxW, midTop + boxH),
            Rect(leftLeft, midTop, leftLeft + boxW, midTop + boxH),
        )
        val padCollision = 4.dp.toPx()
        val chosen = candidates.firstOrNull { cand ->
            cand.top >= minLabelTopPx &&
                cand.bottom <= h - minLabelBottomInsetPx &&
                placedLabelRects.none { it.overlaps(cand.inflate(padCollision)) } &&
                nodeObstacles.none { (nid, nRect) -> nid != node.id && nRect.overlaps(cand) }
        } ?: if (isPrimaryFocus) candidates.first() else continue

        placedLabelRects += chosen
        if (isHero) {
            drawRoundRect(
                color = cardBg.copy(alpha = 0.94f),
                topLeft = chosen.topLeft,
                size = Size(chosen.width, chosen.height),
                cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx()),
            )
            drawRoundRect(
                color = nodeColorOf(node, defaultAccent).copy(alpha = 0.45f),
                topLeft = chosen.topLeft,
                size = Size(chosen.width, chosen.height),
                cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx()),
                style = Stroke(width = 0.75.dp.toPx()),
            )
        } else {
            drawRoundRect(
                color = windowBg.copy(alpha = 0.76f),
                topLeft = chosen.topLeft,
                size = Size(chosen.width, chosen.height),
                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
            )
        }
        drawText(
            textLayoutResult = measured,
            topLeft = Offset(chosen.left + padH, chosen.top + padV),
        )
    }
}

private fun DrawScope.drawOriginalEdgeSimilarityBadges(
    topoCache: NotesMapTopoCache,
    edgePctBadges: List<EdgePctCandidate>,
    maxLabelX: Float,
    minLabelTopPx: Float,
    minLabelBottomInsetPx: Float,
    windowBg: Color,
    textMeasurer: TextMeasurer,
    placedLabelRects: MutableList<Rect>,
) {
    val h = size.height
    val pctStyle = TextStyle(fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
    val padH = 4.dp.toPx()
    val padV = 1.dp.toPx()
    val minEdgeLen = 40.dp.toPx()
    val endpointClearPx = 18.dp.toPx()

    for (cand in edgePctBadges) {
        val len = hypot(cand.p2.x - cand.p1.x, cand.p2.y - cand.p1.y)
        if (len < minEdgeLen) continue
        val pctText = "${(cand.weight * 100f).roundToInt()}%"
        val measured = topoCache.measureCached(
            textMeasurer = textMeasurer,
            text = pctText,
            style = pctStyle.copy(color = cand.tint.copy(alpha = 0.92f)),
        )
        val bw = measured.size.width + padH * 2
        val bh = measured.size.height + padV * 2

        val sampleTs = listOf(0.50f, 0.38f, 0.62f, 0.30f, 0.70f)
        val chosenRect = sampleTs.firstNotNullOfOrNull { t ->
            val pt = evalQuadPoint(cand.p1, cand.ctrl, cand.p2, t)
            val rect = Rect(pt.x - bw * 0.5f, pt.y - bh * 0.5f, pt.x + bw * 0.5f, pt.y + bh * 0.5f)
            val tooCloseToEnd = hypot(pt.x - cand.p1.x, pt.y - cand.p1.y) < endpointClearPx ||
                hypot(pt.x - cand.p2.x, pt.y - cand.p2.y) < endpointClearPx
            val overlapsText = placedLabelRects.any { it.overlaps(rect.inflate(3.dp.toPx())) }
            val insideViewport = rect.left >= 8.dp.toPx() &&
                rect.right <= maxLabelX &&
                rect.top >= minLabelTopPx &&
                rect.bottom <= h - minLabelBottomInsetPx
            if (insideViewport && !tooCloseToEnd && !overlapsText) rect else null
        } ?: continue

        placedLabelRects += chosenRect
        drawRoundRect(
            color = windowBg.copy(alpha = 0.90f),
            topLeft = chosenRect.topLeft,
            size = Size(bw, bh),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
        )
        drawText(measured, topLeft = Offset(chosenRect.left + padH, chosenRect.top + padV))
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
    for (i in nodes.indices.reversed()) {
        val node = nodes[i]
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
