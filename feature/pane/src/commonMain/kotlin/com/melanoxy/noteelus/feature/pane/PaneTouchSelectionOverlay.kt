package com.melanoxy.noteelus.feature.pane

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.utils.notSystemGestures
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.pane_selection_handle_end
import com.melanoxy.noteelus.core.resources.pane_selection_handle_start
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

private val HandleKnobRadius = 11.dp
private val HandleStemWidth = 2.5.dp
private val HandleEdgeMargin = 14.dp
private val HandleHitWidth = 52.dp
private val HandleHitHeight = 44.dp
private val HandleHitTopOffset = 2.dp
private val HandleFallbackHeight = 24.dp
private val HandleAutoScrollEdge = 56.dp
private val HandleAutoScrollMaxSpeed = 18.dp
internal val HandleGrabOffsetMaxY = 22.dp
internal val HandleGrabOffsetMaxX = 24.dp
internal val HandleAnchorInsetY = 10.dp

// Renders draggable accent-colored start/end selection teardrop handles over the rendered pane's
// LazyColumn. This overlay carries NO pointerInput so it is 100% pointer-transparent to LazyColumn
// underneath; LazyColumn's static Initial-pass modifier reads selection.touchHandleLayout to drag handles.
@Composable
internal fun PaneTouchSelectionOverlay(
    selection: PaneNoteSelection,
    scrollState: LazyListState,
    modifier: Modifier = Modifier,
) {
    if (!selection.hasAnySelection) return

    var overlayCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var overlaySize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val accent = Notee.colors.accent
    val haloColor = Notee.colors.cardBg

    val fallbackHeightPx = with(density) { HandleFallbackHeight.toPx() }
    val knobRadiusPx = with(density) { HandleKnobRadius.toPx() }
    val stemWidthPx = with(density) { HandleStemWidth.toPx() }
    val edgeMarginPx = with(density) { HandleEdgeMargin.toPx() }
    val hitWidthPx = with(density) { HandleHitWidth.toPx() }
    val hitHeightPx = with(density) { HandleHitHeight.toPx() }
    val hitTopOffsetPx = with(density) { HandleHitTopOffset.toPx() }

    // Reading scroll state & selection tick keeps handle positions synchronized during scroll/layout.
    val firstIdx = scrollState.firstVisibleItemIndex
    val firstOffset = scrollState.firstVisibleItemScrollOffset
    val tick = selection.touchLayoutTick
    val activeSel = selection.active

    val coords = overlayCoords
    val startGeom = if (coords != null && activeSel != null) {
        @Suppress("UNUSED_EXPRESSION") firstIdx
        @Suppress("UNUSED_EXPRESSION") firstOffset
        @Suppress("UNUSED_EXPRESSION") tick
        selection.endpointGeometryIn(isStart = true, containerCoords = coords, fallbackHeightPx = fallbackHeightPx)
    } else null

    val endGeom = if (coords != null && activeSel != null) {
        @Suppress("UNUSED_EXPRESSION") firstIdx
        @Suppress("UNUSED_EXPRESSION") firstOffset
        @Suppress("UNUSED_EXPRESSION") tick
        selection.endpointGeometryIn(isStart = false, containerCoords = coords, fallbackHeightPx = fallbackHeightPx)
    } else null

    val layout = computeHandleLayout(
        startGeom = startGeom,
        endGeom = endGeom,
        overlaySize = overlaySize,
        hitWidthPx = hitWidthPx,
        hitHeightPx = hitHeightPx,
        hitTopOffsetPx = hitTopOffsetPx,
        knobRadiusPx = knobRadiusPx,
        edgeMarginPx = edgeMarginPx,
    )
    SideEffect { selection.touchHandleLayout = layout }
    DisposableEffect(selection) {
        onDispose { selection.touchHandleLayout = null }
    }
    val latestOverlayCoords by rememberUpdatedState(overlayCoords)

    // Auto-scroll the note while dragging either teardrop handle or sliding from the initial long-press.
    LaunchedEffect(selection.isDraggingTouchHandle) {
        if (!selection.isDraggingTouchHandle) return@LaunchedEffect
        val edgePx = with(density) { HandleAutoScrollEdge.toPx() }
        val maxSpeedPx = with(density) { HandleAutoScrollMaxSpeed.toPx() }
        while (true) {
            withFrameNanos { }
            val listPos = selection.touchDragListPos ?: continue
            val viewportHeight = scrollState.layoutInfo.viewportSize.height.toFloat()
            if (viewportHeight <= 0f) continue
            val step = when {
                listPos.y < edgePx -> -maxSpeedPx * ((edgePx - listPos.y) / edgePx).coerceIn(0f, 1f)
                listPos.y > viewportHeight - edgePx -> maxSpeedPx * ((listPos.y - (viewportHeight - edgePx)) / edgePx).coerceIn(0f, 1f)
                else -> 0f
            }
            if (step != 0f) {
                val consumed = scrollState.scrollBy(step)
                if (consumed != 0f) {
                    val activeCoords = latestOverlayCoords?.takeIf { it.isAttached } ?: continue
                    val winPos = activeCoords.localToWindow(listPos)
                    val initialPtr = selection.touchDragPointerId
                    if (initialPtr != null) {
                        selection.updateInitialTouchDrag(initialPtr, winPos, listPos)
                    } else {
                        selection.updateTouchHandleDrag(winPos, listPos)
                    }
                }
            }
        }
    }

    val startLabel = stringResource(Res.string.pane_selection_handle_start)
    val endLabel = stringResource(Res.string.pane_selection_handle_end)

    Box(
        modifier = modifier.onGloballyPositioned {
            overlayCoords = it
            overlaySize = it.size
        },
    ) {
        // Non-interactive teardrop & stem visuals
        Canvas(modifier = Modifier.fillMaxSize()) {
            val maxKnobX = (size.width - edgeMarginPx).coerceAtLeast(edgeMarginPx)
            layout.startGeom?.let { geom ->
                drawSelectionHandle(geom, true, accent, haloColor, stemWidthPx, knobRadiusPx, edgeMarginPx, maxKnobX)
            }
            layout.endGeom?.let { geom ->
                drawSelectionHandle(geom, false, accent, haloColor, stemWidthPx, knobRadiusPx, edgeMarginPx, maxKnobX)
            }
        }

        // Lightweight non-pointer markers for Android system gesture exclusion & accessibility bounds.
        layout.startRect?.let { rect ->
            Box(
                modifier = Modifier
                    .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
                    .size(
                        width = with(density) { rect.width.toDp() },
                        height = with(density) { rect.height.toDp() },
                    )
                    .notSystemGestures()
                    .semantics { contentDescription = startLabel },
            )
        }
        layout.endRect?.let { rect ->
            Box(
                modifier = Modifier
                    .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
                    .size(
                        width = with(density) { rect.width.toDp() },
                        height = with(density) { rect.height.toDp() },
                    )
                    .notSystemGestures()
                    .semantics { contentDescription = endLabel },
            )
        }
    }
}

private fun computeHandleLayout(
    startGeom: PaneHandleGeometry?,
    endGeom: PaneHandleGeometry?,
    overlaySize: IntSize,
    hitWidthPx: Float,
    hitHeightPx: Float,
    hitTopOffsetPx: Float,
    knobRadiusPx: Float,
    edgeMarginPx: Float,
): PaneHandleLayout {
    if (overlaySize.width <= 0 || overlaySize.height <= 0) {
        return PaneHandleLayout(startGeom, endGeom, null, null, null, null)
    }
    val widthF = overlaySize.width.toFloat().coerceAtLeast(hitWidthPx)
    val heightF = overlaySize.height.toFloat().coerceAtLeast(hitHeightPx)
    val maxKnobX = (widthF - edgeMarginPx).coerceAtLeast(edgeMarginPx)

    val startKnobX = startGeom?.let { handleKnobX(it.x, true, knobRadiusPx, edgeMarginPx, maxKnobX) }
    val endKnobX = endGeom?.let { handleKnobX(it.x, false, knobRadiusPx, edgeMarginPx, maxKnobX) }
    val startKnobY = startGeom?.let { it.bottomY + knobRadiusPx * 0.9f }
    val endKnobY = endGeom?.let { it.bottomY + knobRadiusPx * 0.9f }

    var sLeft = 0f; var sRight = 0f; var sTop = 0f; var sBottom = 0f
    var eLeft = 0f; var eRight = 0f; var eTop = 0f; var eBottom = 0f
    if (startGeom != null && startKnobX != null) {
        sLeft = (startKnobX - hitWidthPx / 2f).coerceIn(0f, (widthF - hitWidthPx).coerceAtLeast(0f))
        sRight = sLeft + hitWidthPx
        sTop = (startGeom.bottomY - hitTopOffsetPx).coerceIn(0f, (heightF - hitHeightPx).coerceAtLeast(0f))
        sBottom = sTop + hitHeightPx
    }
    if (endGeom != null && endKnobX != null) {
        eLeft = (endKnobX - hitWidthPx / 2f).coerceIn(0f, (widthF - hitWidthPx).coerceAtLeast(0f))
        eRight = eLeft + hitWidthPx
        eTop = (endGeom.bottomY - hitTopOffsetPx).coerceIn(0f, (heightF - hitHeightPx).coerceAtLeast(0f))
        eBottom = eTop + hitHeightPx
    }
    if (startGeom != null && endGeom != null && startKnobX != null && endKnobX != null && startKnobY != null && endKnobY != null) {
        val sameLine = startGeom.topY < endGeom.bottomY && endGeom.topY < startGeom.bottomY
        if (sameLine) {
            val midX = (startKnobX + endKnobX) / 2f
            sRight = sRight.coerceAtMost(midX.coerceAtLeast(sLeft + 12f))
            eLeft = eLeft.coerceAtLeast(midX.coerceAtMost(eRight - 12f))
        } else if (sLeft < eRight && eLeft < sRight && sTop < eBottom && eTop < sBottom) {
            val midY = (startKnobY + endKnobY) / 2f
            if (startKnobY <= endKnobY) {
                sBottom = sBottom.coerceAtMost(midY.coerceAtLeast(sTop + 16f))
                eTop = eTop.coerceAtLeast(midY.coerceAtMost(eBottom - 16f))
            } else {
                eBottom = eBottom.coerceAtMost(midY.coerceAtLeast(eTop + 16f))
                sTop = sTop.coerceAtLeast(midY.coerceAtMost(sBottom - 16f))
            }
        }
    }

    val startRect = startGeom?.let { Rect(sLeft, sTop, maxOf(sLeft + 12f, sRight), maxOf(sTop + 16f, sBottom)) }
    val endRect = endGeom?.let { Rect(eLeft, eTop, maxOf(eLeft + 12f, eRight), maxOf(eTop + 16f, eBottom)) }
    return PaneHandleLayout(
        startGeom = startGeom,
        endGeom = endGeom,
        startRect = startRect,
        endRect = endRect,
        startKnob = if (startKnobX != null && startKnobY != null) Offset(startKnobX, startKnobY) else null,
        endKnob = if (endKnobX != null && endKnobY != null) Offset(endKnobX, endKnobY) else null,
    )
}

private fun handleKnobX(
    x: Float,
    isStart: Boolean,
    knobRadiusPx: Float,
    edgeMarginPx: Float,
    maxKnobX: Float,
): Float {
    val lean = if (isStart) -knobRadiusPx * 0.85f else knobRadiusPx * 0.85f
    return (x + lean).coerceIn(edgeMarginPx, maxKnobX)
}

private fun DrawScope.drawSelectionHandle(
    geom: PaneHandleGeometry,
    isStart: Boolean,
    accent: Color,
    haloColor: Color,
    stemWidthPx: Float,
    knobRadiusPx: Float,
    edgeMarginPx: Float,
    maxKnobX: Float,
) {
    val stemX = geom.x.coerceIn(stemWidthPx / 2f, (size.width - stemWidthPx / 2f).coerceAtLeast(stemWidthPx / 2f))
    val knobX = handleKnobX(geom.x, isStart, knobRadiusPx, edgeMarginPx, maxKnobX)
    val knobY = geom.bottomY + knobRadiusPx * 0.9f
    // Vertical stem along the exact endpoint
    drawLine(
        color = accent,
        start = Offset(stemX, geom.topY),
        end = Offset(stemX, geom.bottomY),
        strokeWidth = stemWidthPx,
    )
    // Short connector if the knob leans away from the stem or is clamped from screen edge
    if (abs(knobX - stemX) > 1f) {
        drawLine(
            color = accent,
            start = Offset(stemX, geom.bottomY),
            end = Offset(knobX, knobY - knobRadiusPx * 0.4f),
            strokeWidth = stemWidthPx,
        )
    }
    // Halo border + filled handle knob
    drawCircle(
        color = haloColor,
        radius = knobRadiusPx + 1.dp.toPx(),
        center = Offset(knobX, knobY),
    )
    drawCircle(
        color = accent,
        radius = knobRadiusPx,
        center = Offset(knobX, knobY),
    )
}
