package com.melanoxy.noteelus.feature.comic

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.components.NoteeHashLoader
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_loupe_hint
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * Decides whether a completed single-pointer horizontal drag should turn the page.
 * Returns -1 for swipe left (visual right: next in LTR, prev in RTL),
 * +1 for swipe right (visual left: prev in LTR, next in RTL), or 0 for no turn.
 */
internal fun decideComicSwipeDirection(
    totalX: Float,
    totalY: Float,
    lastDx: Float,
    thresholdPx: Float,
    flickDeltaPx: Float,
    minFlickDistPx: Float,
): Int {
    val absX = abs(totalX)
    val absY = abs(totalY)
    if (absX <= absY * 1.25f) return 0
    val passedDistance = absX >= thresholdPx
    val passedFlick = absX >= minFlickDistPx && abs(lastDx) >= flickDeltaPx &&
        ((totalX < 0f && lastDx < 0f) || (totalX > 0f && lastDx > 0f))
    if (!passedDistance && !passedFlick) return 0
    return if (totalX < 0f) -1 else 1
}

/**
 * Applies smooth asymptotic iOS-style rubber-band resistance when dragging past the first or last
 * spread of a comic.
 */
internal fun applyComicEdgeRubberBand(
    rawOffsetPx: Float,
    maxOverdragPx: Float,
): Float {
    if (rawOffsetPx == 0f || maxOverdragPx <= 0f) return 0f
    val s = sign(rawOffsetPx)
    val d = abs(rawOffsetPx)
    return s * (maxOverdragPx * (1f - 1f / (1f + d / (maxOverdragPx * 1.8f))))
}

/**
 * Decides whether a released interactive pager drag commits to turning the page.
 * Returns -1 (turn visual right), +1 (turn visual left), or 0 (snap back).
 */
internal fun decideComicPageTurn(
    dragOffsetPx: Float,
    velocityPxPerSec: Float,
    stageWidthPx: Float,
    hasLeftTarget: Boolean,
    hasRightTarget: Boolean,
    minFlickVelocityPxPerSec: Float,
    minFlickDragPx: Float,
): Int {
    if (stageWidthPx <= 0f || dragOffsetPx == 0f) return 0
    val distanceThreshold = stageWidthPx * 0.22f
    val cancelVelocityThreshold = minFlickVelocityPxPerSec * 0.4f

    return if (dragOffsetPx < 0f) {
        if (!hasRightTarget) return 0
        val passedDistance = abs(dragOffsetPx) >= distanceThreshold && velocityPxPerSec <= cancelVelocityThreshold
        val passedFlick = abs(dragOffsetPx) >= minFlickDragPx && velocityPxPerSec <= -minFlickVelocityPxPerSec
        if (passedDistance || passedFlick) -1 else 0
    } else {
        if (!hasLeftTarget) return 0
        val passedDistance = dragOffsetPx >= distanceThreshold && velocityPxPerSec >= -cancelVelocityThreshold
        val passedFlick = dragOffsetPx >= minFlickDragPx && velocityPxPerSec >= minFlickVelocityPxPerSec
        if (passedDistance || passedFlick) 1 else 0
    }
}

/**
 * Clamps a zoom pan offset so the scaled spread never reveals unnecessary empty space beyond the
 * viewport edges (and centers any axis where the scaled spread fits inside the viewport).
 */
internal fun clampComicPanOffset(
    pan: Offset,
    stageWidth: Float,
    stageHeight: Float,
    contentWidth: Float,
    contentHeight: Float,
    contentCenterInStage: Offset,
    zoomScale: Float,
    rotationDegrees: Int = 0,
): Offset {
    if (zoomScale <= 1.01f || stageWidth <= 0f || stageHeight <= 0f) return Offset.Zero
    val rawW = if (contentWidth > 0f) contentWidth else stageWidth
    val rawH = if (contentHeight > 0f) contentHeight else stageHeight
    val quarterTurn = ((rotationDegrees % 180) + 180) % 180 == 90
    val effW = if (quarterTurn) rawH else rawW
    val effH = if (quarterTurn) rawW else rawH
    val halfScaledW = effW * zoomScale / 2f
    val halfScaledH = effH * zoomScale / 2f

    val clampedX = if (effW * zoomScale <= stageWidth) {
        (stageWidth / 2f) - contentCenterInStage.x
    } else {
        val minX = stageWidth - contentCenterInStage.x - halfScaledW
        val maxX = halfScaledW - contentCenterInStage.x
        pan.x.coerceIn(minX, maxX)
    }
    val clampedY = if (effH * zoomScale <= stageHeight) {
        (stageHeight / 2f) - contentCenterInStage.y
    } else {
        val minY = stageHeight - contentCenterInStage.y - halfScaledH
        val maxY = halfScaledH - contentCenterInStage.y
        pan.y.coerceIn(minY, maxY)
    }
    return Offset(clampedX, clampedY)
}

/**
 * Computes the clamped pan offset that places [tapInStage] at the center of the viewport after
 * scaling the spread around [contentCenterInStage] to [targetScale].
 */
internal fun computeDoubleTapZoomPan(
    tapInStage: Offset,
    stageWidth: Float,
    stageHeight: Float,
    contentWidth: Float,
    contentHeight: Float,
    contentCenterInStage: Offset,
    targetScale: Float,
    rotationDegrees: Int = 0,
): Offset {
    val viewportCenter = Offset(stageWidth / 2f, stageHeight / 2f)
    val desiredPan = viewportCenter - contentCenterInStage - (tapInStage - contentCenterInStage) * targetScale
    return clampComicPanOffset(
        pan = desiredPan,
        stageWidth = stageWidth,
        stageHeight = stageHeight,
        contentWidth = contentWidth,
        contentHeight = contentHeight,
        contentCenterInStage = contentCenterInStage,
        zoomScale = targetScale,
        rotationDegrees = rotationDegrees,
    )
}

/**
 * Clamps a manual framing pan offset at any scale (`0.5..5.0`) so the page can be placed freely
 * while keeping at least a small portion visible inside the stage.
 */
internal fun clampManualPanOffset(
    pan: Offset,
    stageWidth: Float,
    stageHeight: Float,
    contentWidth: Float,
    contentHeight: Float,
    contentCenterInStage: Offset,
    scale: Float,
    rotationDegrees: Int = 0,
): Offset {
    if (stageWidth <= 0f || stageHeight <= 0f) return pan
    val safeScale = if (scale.isFinite()) scale.coerceIn(COMIC_MANUAL_MIN_ZOOM, COMIC_MANUAL_MAX_ZOOM) else 1f
    val rawW = if (contentWidth > 0f) contentWidth else stageWidth
    val rawH = if (contentHeight > 0f) contentHeight else stageHeight
    val quarterTurn = ((rotationDegrees % 180) + 180) % 180 == 90
    val effW = if (quarterTurn) rawH else rawW
    val effH = if (quarterTurn) rawW else rawH
    val halfScaledW = effW * safeScale / 2f
    val halfScaledH = effH * safeScale / 2f

    val minVisX = minOf(effW * safeScale * 0.25f, stageWidth * 0.25f)
    val minVisY = minOf(effH * safeScale * 0.25f, stageHeight * 0.25f)

    val minX = minVisX - contentCenterInStage.x - halfScaledW
    val maxX = stageWidth - minVisX - contentCenterInStage.x + halfScaledW
    val minY = minVisY - contentCenterInStage.y - halfScaledH
    val maxY = stageHeight - minVisY - contentCenterInStage.y + halfScaledH

    val clampedX = if (minX <= maxX) pan.x.coerceIn(minX, maxX) else (minX + maxX) / 2f
    val clampedY = if (minY <= maxY) pan.y.coerceIn(minY, maxY) else (minY + maxY) / 2f
    return Offset(clampedX, clampedY)
}

/**
 * Applies a zoom/pan gesture delta to a normalized [ComicManualViewTransform], zooming around
 * [centroidInStage] and clamping with [clampManualPanOffset].
 */
internal fun applyManualGestureDelta(
    current: ComicManualViewTransform,
    zoomChange: Float,
    panDeltaPx: Offset,
    centroidInStage: Offset,
    stageWidth: Float,
    stageHeight: Float,
    contentWidth: Float,
    contentHeight: Float,
    contentCenterInStage: Offset,
    rotationDegrees: Int = 0,
): ComicManualViewTransform {
    if (stageWidth <= 0f || stageHeight <= 0f) return current
    val safeOldScale = if (current.scale.isFinite()) current.scale.coerceIn(COMIC_MANUAL_MIN_ZOOM, COMIC_MANUAL_MAX_ZOOM) else 1f
    val safeZoomChange = if (zoomChange.isFinite() && zoomChange > 0f) zoomChange else 1f
    val newScale = (safeOldScale * safeZoomChange).coerceIn(COMIC_MANUAL_MIN_ZOOM, COMIC_MANUAL_MAX_ZOOM)
    val ratio = newScale / safeOldScale
    val oldPan = Offset(current.offsetXNorm * stageWidth, current.offsetYNorm * stageHeight)
    val rawPan = oldPan * ratio + (centroidInStage - contentCenterInStage) * (1f - ratio) + panDeltaPx
    val clampedPan = clampManualPanOffset(
        pan = rawPan,
        stageWidth = stageWidth,
        stageHeight = stageHeight,
        contentWidth = contentWidth,
        contentHeight = contentHeight,
        contentCenterInStage = contentCenterInStage,
        scale = newScale,
        rotationDegrees = rotationDegrees,
    )
    return ComicManualViewTransform(
        scale = newScale,
        offsetXNorm = (clampedPan.x / stageWidth).coerceIn(-4f, 4f),
        offsetYNorm = (clampedPan.y / stageHeight).coerceIn(-4f, 4f),
    )
}

/**
 * Computes the extra pan delta (on top of [basePan]) that places [tapInStage] at the viewport
 * center when zooming from ([baseScale], [basePan]) to [targetTotalScale].
 */
internal fun computeManualDoubleTapZoomPan(
    tapInStage: Offset,
    stageWidth: Float,
    stageHeight: Float,
    contentWidth: Float,
    contentHeight: Float,
    contentCenterInStage: Offset,
    baseScale: Float,
    basePan: Offset,
    targetTotalScale: Float,
    rotationDegrees: Int = 0,
): Offset {
    if (baseScale <= 0f || stageWidth <= 0f || stageHeight <= 0f) return Offset.Zero
    val localPoint = contentCenterInStage + (tapInStage - contentCenterInStage - basePan) / baseScale
    val viewportCenter = Offset(stageWidth / 2f, stageHeight / 2f)
    val desiredTotalPan = viewportCenter - contentCenterInStage - (localPoint - contentCenterInStage) * targetTotalScale
    val clampedTotalPan = if (targetTotalScale <= 1.01f) {
        clampManualPanOffset(
            pan = desiredTotalPan,
            stageWidth = stageWidth,
            stageHeight = stageHeight,
            contentWidth = contentWidth,
            contentHeight = contentHeight,
            contentCenterInStage = contentCenterInStage,
            scale = targetTotalScale,
            rotationDegrees = rotationDegrees,
        )
    } else {
        clampComicPanOffset(
            pan = desiredTotalPan,
            stageWidth = stageWidth,
            stageHeight = stageHeight,
            contentWidth = contentWidth,
            contentHeight = contentHeight,
            contentCenterInStage = contentCenterInStage,
            zoomScale = targetTotalScale,
            rotationDegrees = rotationDegrees,
        )
    }
    return clampedTotalPan - basePan
}

/**
 * Returns the maximum ephemeral relative pinch-zoom factor allowed on top of a locked manual
 * framing scale [baseScale], so users can always zoom in temporarily even from a high manual zoom.
 */
internal fun manualMaxEphemeralZoomScale(baseScale: Float): Float {
    val safeBase = if (baseScale.isFinite()) baseScale.coerceIn(COMIC_MANUAL_MIN_ZOOM, COMIC_MANUAL_MAX_ZOOM) else 1f
    return (maxOf(6f, safeBase * 2f).coerceAtMost(8f) / safeBase).coerceIn(1f, 5f)
}

/**
 * Applies a multi-touch pinch/pan gesture delta to the ephemeral per-page zoom state
 * ([currentZoomScale], [currentPanOffset]) relative to ([baseScale], [basePan]), anchoring the
 * point under [centroidInStage] and clamping edges cleanly.
 */
internal fun applyEphemeralPinchDelta(
    currentZoomScale: Float,
    currentPanOffset: Offset,
    zoomChange: Float,
    panDeltaPx: Offset,
    centroidInStage: Offset,
    stageWidth: Float,
    stageHeight: Float,
    contentWidth: Float,
    contentHeight: Float,
    contentCenterInStage: Offset,
    baseScale: Float = 1f,
    basePan: Offset = Offset.Zero,
    isManualBase: Boolean = false,
    rotationDegrees: Int = 0,
): Pair<Float, Offset> {
    val safeBaseScale = if (isManualBase) {
        if (baseScale.isFinite()) baseScale.coerceIn(COMIC_MANUAL_MIN_ZOOM, COMIC_MANUAL_MAX_ZOOM) else 1f
    } else {
        1f
    }
    val maxRelScale = if (isManualBase) manualMaxEphemeralZoomScale(safeBaseScale) else 5f
    val safeOldScale = if (currentZoomScale.isFinite()) currentZoomScale.coerceIn(1f, maxRelScale) else 1f
    val safeZoomChange = if (zoomChange.isFinite() && zoomChange > 0f) zoomChange else 1f
    val nextZoomScale = (safeOldScale * safeZoomChange).coerceIn(1f, maxRelScale)
    if (nextZoomScale <= 1.02f || stageWidth <= 0f || stageHeight <= 0f) {
        return nextZoomScale to Offset.Zero
    }
    val oldTotalScale = safeBaseScale * safeOldScale
    val newTotalScale = safeBaseScale * nextZoomScale
    val ratio = newTotalScale / oldTotalScale
    val oldTotalPan = basePan + currentPanOffset
    val rawTotalPan = oldTotalPan * ratio + (centroidInStage - contentCenterInStage) * (1f - ratio) + panDeltaPx
    val clampedTotalPan = if (isManualBase && newTotalScale <= 1.01f) {
        clampManualPanOffset(
            pan = rawTotalPan,
            stageWidth = stageWidth,
            stageHeight = stageHeight,
            contentWidth = contentWidth,
            contentHeight = contentHeight,
            contentCenterInStage = contentCenterInStage,
            scale = newTotalScale,
            rotationDegrees = rotationDegrees,
        )
    } else {
        clampComicPanOffset(
            pan = rawTotalPan,
            stageWidth = stageWidth,
            stageHeight = stageHeight,
            contentWidth = contentWidth,
            contentHeight = contentHeight,
            contentCenterInStage = contentCenterInStage,
            zoomScale = newTotalScale,
            rotationDegrees = rotationDegrees,
        )
    }
    return nextZoomScale to (clampedTotalPan - basePan)
}

/**
 * Core page viewport supporting:
 * - Single page, Smart double-page (facing spreads), and Vertical continuous Webtoon mode
 * - Fit Page, Fit Width (smart vertical scroll), Fit Height, and Original 100% sizing
 * - Smooth free zoom/pan, pinch-to-zoom, double-tap zoom, horizontal swipe page turn, tap to toggle HUD
 * - Interactive YACReader Magnifying Glass Loupe tracking pointer or touch drag
 */
@Composable
internal fun ComicReaderStage(
    controller: ComicReaderController,
    isTouch: Boolean,
    onToggleHud: () -> Unit,
    onPointerActivity: () -> Unit,
    onRequestFocus: () -> Unit = {},
    onManualDragActiveChange: (Boolean) -> Unit = {},
    pageOverlay: (@Composable (Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colorFilter = remember(controller.adjustments) { buildComicColorFilter(controller.adjustments) }
    val rotation = controller.adjustments.rotationDegrees.toFloat()

    if (controller.layoutMode == ComicLayoutMode.WEBTOON) {
        ComicWebtoonStage(
            controller = controller,
            colorFilter = colorFilter,
            rotation = rotation,
            onToggleHud = onToggleHud,
            onPointerActivity = onPointerActivity,
            onRequestFocus = onRequestFocus,
            onManualDragActiveChange = onManualDragActiveChange,
            pageOverlay = pageOverlay,
            modifier = modifier,
        )
        return
    }

    val allSpreads = controller.spreads
    val curSpreadIdx = controller.currentSpreadIndex
    val spread = allSpreads.getOrNull(curSpreadIdx)
    val orderedIndices = remember(spread, controller.readingDirection) {
        spread?.displayOrder(controller.readingDirection).orEmpty()
    }
    val isRtl = controller.readingDirection == ComicReadingDirection.RTL
    val leftSpread = allSpreads.getOrNull(if (isRtl) curSpreadIdx + 1 else curSpreadIdx - 1)
    val rightSpread = allSpreads.getOrNull(if (isRtl) curSpreadIdx - 1 else curSpreadIdx + 1)
    val leftOrderedIndices = remember(leftSpread, controller.readingDirection) {
        leftSpread?.displayOrder(controller.readingDirection).orEmpty()
    }
    val rightOrderedIndices = remember(rightSpread, controller.readingDirection) {
        rightSpread?.displayOrder(controller.readingDirection).orEmpty()
    }

    val verticalScrollState = rememberScrollState()
    val horizontalScrollState = rememberScrollState()
    val density = LocalDensity.current
    val stageScope = rememberCoroutineScope()

    // Sync controller smart-scroll changes -> Compose ScrollState
    LaunchedEffect(controller.pageScrollY, verticalScrollState.maxValue) {
        val target = if (controller.pageScrollY >= Float.MAX_VALUE / 2f) {
            verticalScrollState.maxValue
        } else {
            controller.pageScrollY.roundToInt().coerceIn(0, verticalScrollState.maxValue)
        }
        if (abs(verticalScrollState.value - target) > 2) {
            verticalScrollState.animateScrollTo(target)
        }
    }
    LaunchedEffect(verticalScrollState) {
        snapshotFlow { verticalScrollState.value to verticalScrollState.maxValue }
            .distinctUntilChanged()
            .collect { (cur, max) ->
                controller.pageScrollY = cur.toFloat()
                controller.pageMaxScrollY = max.toFloat()
            }
    }

    // Track pointer position & displayed page bounds in stage coordinates for the YACReader Loupe
    var stageRootOrigin by remember { mutableStateOf(Offset.Zero) }
    var stageWidthPx by remember { mutableFloatStateOf(0f) }
    var stageHeightPx by remember { mutableFloatStateOf(0f) }
    var activeContentSize by remember { mutableStateOf(IntSize.Zero) }
    var activeContentCenterInStage by remember { mutableStateOf(Offset.Zero) }
    var loupePointerInStage by remember { mutableStateOf<Offset?>(null) }
    val swipeOffsetAnim = remember { Animatable(0f) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var isDraggingSwipe by remember { mutableStateOf(false) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    var zoomAnimJob by remember { mutableStateOf<Job?>(null) }
    var pendingTurnDirection by remember { mutableIntStateOf(0) }
    val pageBoundsInStage = remember { mutableStateMapOf<Int, Pair<Rect, ImageBitmap>>() }
    val pageGapPx = with(density) { 16.dp.toPx() }
    val isManual = controller.fitMode == ComicFitMode.MANUAL
    val activeManual = if (controller.isManualAdjusting) controller.manualAdjustDraft else controller.manualTransform
    val baseManualScale = if (isManual) activeManual.scale.coerceIn(COMIC_MANUAL_MIN_ZOOM, COMIC_MANUAL_MAX_ZOOM) else 1f
    val baseManualPan = if (isManual && stageWidthPx > 0f && stageHeightPx > 0f) {
        val center = if (activeContentSize.width > 0 && activeContentSize.height > 0) {
            activeContentCenterInStage
        } else {
            Offset(stageWidthPx / 2f, stageHeightPx / 2f)
        }
        clampManualPanOffset(
            pan = Offset(activeManual.offsetXNorm * stageWidthPx, activeManual.offsetYNorm * stageHeightPx),
            stageWidth = stageWidthPx,
            stageHeight = stageHeightPx,
            contentWidth = activeContentSize.width.toFloat(),
            contentHeight = activeContentSize.height.toFloat(),
            contentCenterInStage = center,
            scale = baseManualScale,
            rotationDegrees = controller.adjustments.rotationDegrees,
        )
    } else {
        Offset.Zero
    }

    // Clear stale bounds and ensure resting offset when spread changes externally
    LaunchedEffect(orderedIndices) {
        if (pageBoundsInStage.isNotEmpty()) {
            pageBoundsInStage.clear()
        }
        zoomAnimJob?.cancel()
        zoomAnimJob = null
        if (!isDraggingSwipe && pendingTurnDirection == 0 && settleJob?.isActive != true) {
            dragOffsetX = 0f
            if (swipeOffsetAnim.value != 0f) swipeOffsetAnim.snapTo(0f)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .onGloballyPositioned { coords ->
                stageRootOrigin = coords.positionInRoot()
                stageWidthPx = coords.size.width.toFloat()
                stageHeightPx = coords.size.height.toFloat()
                controller.viewportWidthPx = coords.size.width.toFloat()
                controller.viewportHeightPx = coords.size.height.toFloat()
            }
            // Pointer movement & mouse wheel handler
            .pointerInput(controller.isLoupeActive, controller.isManualAdjusting, isTouch) {
                awaitPointerEventScope {
                    var wheelAccum = 0f
                    while (true) {
                        val event = awaitPointerEvent()
                        val pos = event.changes.firstOrNull()?.position
                        when (event.type) {
                            PointerEventType.Press -> {
                                onRequestFocus()
                            }
                            PointerEventType.Move -> {
                                if (!isTouch && !controller.isManualAdjusting && event.changes.none { it.pressed }) {
                                    onPointerActivity()
                                }
                                if (controller.isLoupeActive && pos != null) {
                                    loupePointerInStage = pos
                                }
                            }
                            PointerEventType.Exit -> {
                                if (controller.isLoupeActive) {
                                    loupePointerInStage = null
                                }
                            }
                            PointerEventType.Scroll -> {
                                val deltaY = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                if (deltaY != 0f) {
                                    if (controller.isManualAdjusting) {
                                        val effStageW = if (stageWidthPx > 0f) stageWidthPx else size.width.toFloat()
                                        val effStageH = if (stageHeightPx > 0f) stageHeightPx else size.height.toFloat()
                                        val center = if (activeContentSize.width > 0 && activeContentSize.height > 0) {
                                            activeContentCenterInStage
                                        } else {
                                            Offset(effStageW / 2f, effStageH / 2f)
                                        }
                                        val zoomFactor = if (deltaY < 0f) 1.08f else 1f / 1.08f
                                        controller.updateManualAdjustDraft(
                                            applyManualGestureDelta(
                                                current = controller.manualAdjustDraft,
                                                zoomChange = zoomFactor,
                                                panDeltaPx = Offset.Zero,
                                                centroidInStage = pos ?: Offset(effStageW / 2f, effStageH / 2f),
                                                stageWidth = effStageW,
                                                stageHeight = effStageH,
                                                contentWidth = activeContentSize.width.toFloat(),
                                                contentHeight = activeContentSize.height.toFloat(),
                                                contentCenterInStage = center,
                                                rotationDegrees = controller.adjustments.rotationDegrees,
                                            ),
                                        )
                                        event.changes.forEach { it.consume() }
                                    } else {
                                        onPointerActivity()
                                        if (controller.isLoupeActive) {
                                            // Scroll wheel adjusts loupe magnification live while active!
                                            val step = if (deltaY < 0f) 0.2f else -0.2f
                                            controller.updateLoupeConfig { cfg ->
                                                cfg.copy(zoom = (cfg.zoom + step).coerceIn(1.5f, 4.0f))
                                            }
                                            event.changes.forEach { it.consume() }
                                        } else if (
                                            (controller.fitMode == ComicFitMode.FIT_PAGE || controller.fitMode == ComicFitMode.MANUAL) &&
                                            controller.zoomScale <= 1.02f
                                        ) {
                                            wheelAccum += deltaY
                                            if (wheelAccum >= 1.2f) {
                                                wheelAccum = 0f
                                                controller.stepForward(useSmartScroll = false)
                                            } else if (wheelAccum <= -1.2f) {
                                                wheelAccum = 0f
                                                controller.stepBackward(useSmartScroll = false)
                                            }
                                            event.changes.forEach { it.consume() }
                                        } else if (controller.zoomScale <= 1.02f) {
                                            // In Fit Width / Height / Original, scroll the page; at ends, turn page cleanly
                                            if (deltaY > 0f && verticalScrollState.value >= verticalScrollState.maxValue && verticalScrollState.maxValue >= 0) {
                                                wheelAccum += deltaY
                                                if (wheelAccum >= 2.2f) {
                                                    wheelAccum = 0f
                                                    controller.stepForward(useSmartScroll = false)
                                                }
                                            } else if (deltaY < 0f && verticalScrollState.value <= 0) {
                                                wheelAccum += deltaY
                                                if (wheelAccum <= -2.2f) {
                                                    wheelAccum = 0f
                                                    controller.stepBackward(useSmartScroll = false)
                                                }
                                            } else {
                                                wheelAccum = 0f
                                            }
                                        }
                                    }
                                }
                            }
                            else -> Unit
                        }
                    }
                }
            }
            // Simple tap anywhere toggles HUD; double tap toggles zoom; loupe touch drag
            .pointerInput(controller.isLoupeActive, controller.isManualAdjusting) {
                if (controller.isManualAdjusting) return@pointerInput
                if (controller.isLoupeActive) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        loupePointerInStage = down.position
                        while (true) {
                            val ev = awaitPointerEvent()
                            val active = ev.changes.firstOrNull { it.pressed }
                            if (active != null) {
                                loupePointerInStage = active.position
                                active.consume()
                            } else {
                                break
                            }
                        }
                    }
                } else {
                    detectTapGestures(
                        onTap = {
                            if (controller.activePopover != ComicReaderPopover.NONE) {
                                controller.dismissOverlays()
                            } else {
                                onToggleHud()
                            }
                        },
                        onDoubleTap = { tapOffset ->
                            zoomAnimJob?.cancel()
                            zoomAnimJob = null
                            val activeSettle = settleJob
                            if (activeSettle?.isActive == true && pendingTurnDirection == 0) {
                                activeSettle.cancel()
                                settleJob = null
                                isDraggingSwipe = false
                                dragOffsetX = 0f
                                stageScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                    swipeOffsetAnim.snapTo(0f)
                                }
                            }
                            val startScale = controller.zoomScale
                            val startPan = controller.panOffset
                            val targetScale: Float
                            val targetPan: Offset
                            if (startScale > 1.05f) {
                                targetScale = 1f
                                targetPan = Offset.Zero
                            } else {
                                val effStageW = if (stageWidthPx > 0f) stageWidthPx else size.width.toFloat()
                                val effStageH = if (stageHeightPx > 0f) stageHeightPx else size.height.toFloat()
                                val center = if (activeContentSize.width > 0 && activeContentSize.height > 0) {
                                    activeContentCenterInStage
                                } else {
                                    Offset(effStageW / 2f, effStageH / 2f)
                                }
                                if (controller.fitMode == ComicFitMode.MANUAL) {
                                    val lockedScale = controller.manualTransform.scale.coerceIn(COMIC_MANUAL_MIN_ZOOM, COMIC_MANUAL_MAX_ZOOM)
                                    val lockedPan = clampManualPanOffset(
                                        pan = Offset(
                                            controller.manualTransform.offsetXNorm * effStageW,
                                            controller.manualTransform.offsetYNorm * effStageH,
                                        ),
                                        stageWidth = effStageW,
                                        stageHeight = effStageH,
                                        contentWidth = activeContentSize.width.toFloat(),
                                        contentHeight = activeContentSize.height.toFloat(),
                                        contentCenterInStage = center,
                                        scale = lockedScale,
                                        rotationDegrees = controller.adjustments.rotationDegrees,
                                    )
                                    val targetTotalScale = (lockedScale * 2f).coerceAtMost(6f)
                                    targetScale = (targetTotalScale / lockedScale).coerceAtLeast(1f)
                                    targetPan = computeManualDoubleTapZoomPan(
                                        tapInStage = tapOffset,
                                        stageWidth = effStageW,
                                        stageHeight = effStageH,
                                        contentWidth = activeContentSize.width.toFloat(),
                                        contentHeight = activeContentSize.height.toFloat(),
                                        contentCenterInStage = center,
                                        baseScale = lockedScale,
                                        basePan = lockedPan,
                                        targetTotalScale = targetTotalScale,
                                        rotationDegrees = controller.adjustments.rotationDegrees,
                                    )
                                } else {
                                    targetScale = 2.0f
                                    targetPan = computeDoubleTapZoomPan(
                                        tapInStage = tapOffset,
                                        stageWidth = effStageW,
                                        stageHeight = effStageH,
                                        contentWidth = activeContentSize.width.toFloat(),
                                        contentHeight = activeContentSize.height.toFloat(),
                                        contentCenterInStage = center,
                                        targetScale = targetScale,
                                        rotationDegrees = controller.adjustments.rotationDegrees,
                                    )
                                }
                            }
                            zoomAnimJob = stageScope.launch {
                                val progress = Animatable(0f)
                                progress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = 520f,
                                    ),
                                ) {
                                    val t = value
                                    controller.zoomScale = startScale + (targetScale - startScale) * t
                                    controller.panOffset = Offset(
                                        startPan.x + (targetPan.x - startPan.x) * t,
                                        startPan.y + (targetPan.y - startPan.y) * t,
                                    )
                                }
                                controller.zoomScale = targetScale
                                controller.panOffset = targetPan
                                zoomAnimJob = null
                            }
                        },
                    )
                }
            }
            // Pinch-to-zoom, 1-finger pan when zoomed, manual framing drag/pinch, and 1:1 interactive horizontal pager swipe
            .pointerInput(controller.isLoupeActive, controller.isManualAdjusting) {
                if (controller.isLoupeActive) return@pointerInput
                if (controller.isManualAdjusting) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var trackedId = down.id
                        var wasMultiTouch = false
                        onManualDragActiveChange(true)
                        try {
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val pressedChanges = event.changes.filter { it.pressed }
                                val pressedCount = pressedChanges.size
                                val effStageW = if (stageWidthPx > 0f) stageWidthPx else size.width.toFloat()
                                val effStageH = if (stageHeightPx > 0f) stageHeightPx else size.height.toFloat()
                                val center = if (activeContentSize.width > 0 && activeContentSize.height > 0) {
                                    activeContentCenterInStage
                                } else {
                                    Offset(effStageW / 2f, effStageH / 2f)
                                }
                                if (pressedCount >= 2) {
                                    wasMultiTouch = true
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    val centroid = event.calculateCentroid(useCurrent = true)
                                    val effCentroid = if (centroid != Offset.Unspecified) {
                                        centroid
                                    } else {
                                        Offset(effStageW / 2f, effStageH / 2f)
                                    }
                                    if (zoomChange != 1f || panChange != Offset.Zero) {
                                        controller.updateManualAdjustDraft(
                                            applyManualGestureDelta(
                                                current = controller.manualAdjustDraft,
                                                zoomChange = zoomChange,
                                                panDeltaPx = panChange,
                                                centroidInStage = effCentroid,
                                                stageWidth = effStageW,
                                                stageHeight = effStageH,
                                                contentWidth = activeContentSize.width.toFloat(),
                                                contentHeight = activeContentSize.height.toFloat(),
                                                contentCenterInStage = center,
                                                rotationDegrees = controller.adjustments.rotationDegrees,
                                            ),
                                        )
                                    }
                                    event.changes.forEach { it.consume() }
                                } else if (pressedCount == 1) {
                                    val active = pressedChanges[0]
                                    if (wasMultiTouch || active.id != trackedId) {
                                        wasMultiTouch = false
                                        trackedId = active.id
                                        active.consume()
                                    } else {
                                        val delta = active.position - active.previousPosition
                                        if (delta != Offset.Zero) {
                                            controller.updateManualAdjustDraft(
                                                applyManualGestureDelta(
                                                    current = controller.manualAdjustDraft,
                                                    zoomChange = 1f,
                                                    panDeltaPx = delta,
                                                    centroidInStage = active.position,
                                                    stageWidth = effStageW,
                                                    stageHeight = effStageH,
                                                    contentWidth = activeContentSize.width.toFloat(),
                                                    contentHeight = activeContentSize.height.toFloat(),
                                                    contentCenterInStage = center,
                                                    rotationDegrees = controller.adjustments.rotationDegrees,
                                                ),
                                            )
                                        }
                                        active.consume()
                                    }
                                }
                            } while (pressedChanges.isNotEmpty())
                        } finally {
                            onManualDragActiveChange(false)
                        }
                    }
                    return@pointerInput
                }
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    // Interrupt any in-flight turn/snap-back animation so rapid swiping feels instant
                    var initialDragOffset = if (isDraggingSwipe) dragOffsetX else swipeOffsetAnim.value
                    val activeSettle = settleJob
                    if (activeSettle?.isActive == true) {
                        val interruptedDir = pendingTurnDirection
                        pendingTurnDirection = 0
                        activeSettle.cancel()
                        settleJob = null
                        if (interruptedDir != 0) {
                            if (interruptedDir < 0) controller.navigateVisualRight()
                            else controller.navigateVisualLeft()
                            initialDragOffset = 0f
                            dragOffsetX = 0f
                            isDraggingSwipe = false
                            stageScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                swipeOffsetAnim.snapTo(0f)
                            }
                        } else {
                            dragOffsetX = initialDragOffset
                        }
                    } else if (abs(initialDragOffset) > 0.5f) {
                        dragOffsetX = initialDragOffset
                    } else {
                        initialDragOffset = 0f
                        dragOffsetX = 0f
                    }

                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)

                    var prevPos = down.position
                    var totalX = 0f
                    var totalY = 0f
                    var dragAccumX = 0f
                    var multiTouch = false
                    var horizontalSwipeLocked = abs(initialDragOffset) > 1f
                    var verticalScrollLocked = false
                    var zoomPanLocked = false

                    val isScrollableV = controller.fitMode == ComicFitMode.FIT_WIDTH || controller.fitMode == ComicFitMode.ORIGINAL
                    val isScrollableH = controller.fitMode == ComicFitMode.FIT_HEIGHT || controller.fitMode == ComicFitMode.ORIGINAL
                    val gestureSpreads = controller.spreads
                    val gestureSpreadIdx = controller.currentSpreadIndex
                    val gestureRtl = controller.readingDirection == ComicReadingDirection.RTL
                    val hasRightTarget = if (gestureRtl) gestureSpreadIdx > 0 else gestureSpreadIdx < gestureSpreads.lastIndex
                    val hasLeftTarget = if (gestureRtl) gestureSpreadIdx < gestureSpreads.lastIndex else gestureSpreadIdx > 0

                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressedChanges = event.changes.filter { it.pressed }
                        val pressedCount = pressedChanges.size
                        if (pressedCount >= 2) {
                            if (!multiTouch) {
                                multiTouch = true
                                horizontalSwipeLocked = false
                                verticalScrollLocked = false
                                zoomAnimJob?.cancel()
                                zoomAnimJob = null
                                val running = settleJob
                                if (running?.isActive == true) {
                                    pendingTurnDirection = 0
                                    running.cancel()
                                    settleJob = null
                                }
                                dragOffsetX = 0f
                                isDraggingSwipe = false
                                if (swipeOffsetAnim.value != 0f) {
                                    stageScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                        swipeOffsetAnim.snapTo(0f)
                                    }
                                }
                            }
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            if (zoomChange != 1f || panChange != Offset.Zero) {
                                val effStageW = if (stageWidthPx > 0f) stageWidthPx else size.width.toFloat()
                                val effStageH = if (stageHeightPx > 0f) stageHeightPx else size.height.toFloat()
                                val center = if (activeContentSize.width > 0 && activeContentSize.height > 0) {
                                    activeContentCenterInStage
                                } else {
                                    Offset(effStageW / 2f, effStageH / 2f)
                                }
                                val centroid = event.calculateCentroid(useCurrent = true)
                                val effCentroid = if (centroid != Offset.Unspecified) {
                                    centroid
                                } else {
                                    Offset(effStageW / 2f, effStageH / 2f)
                                }
                                val isManualBase = controller.fitMode == ComicFitMode.MANUAL
                                val lockedScale = if (isManualBase) {
                                    controller.manualTransform.scale.coerceIn(COMIC_MANUAL_MIN_ZOOM, COMIC_MANUAL_MAX_ZOOM)
                                } else {
                                    1f
                                }
                                val lockedPan = if (isManualBase) {
                                    clampManualPanOffset(
                                        pan = Offset(
                                            controller.manualTransform.offsetXNorm * effStageW,
                                            controller.manualTransform.offsetYNorm * effStageH,
                                        ),
                                        stageWidth = effStageW,
                                        stageHeight = effStageH,
                                        contentWidth = activeContentSize.width.toFloat(),
                                        contentHeight = activeContentSize.height.toFloat(),
                                        contentCenterInStage = center,
                                        scale = lockedScale,
                                        rotationDegrees = controller.adjustments.rotationDegrees,
                                    )
                                } else {
                                    Offset.Zero
                                }
                                val (nextScale, nextPan) = applyEphemeralPinchDelta(
                                    currentZoomScale = controller.zoomScale,
                                    currentPanOffset = controller.panOffset,
                                    zoomChange = zoomChange,
                                    panDeltaPx = panChange,
                                    centroidInStage = effCentroid,
                                    stageWidth = effStageW,
                                    stageHeight = effStageH,
                                    contentWidth = activeContentSize.width.toFloat(),
                                    contentHeight = activeContentSize.height.toFloat(),
                                    contentCenterInStage = center,
                                    baseScale = lockedScale,
                                    basePan = lockedPan,
                                    isManualBase = isManualBase,
                                    rotationDegrees = controller.adjustments.rotationDegrees,
                                )
                                controller.zoomScale = nextScale
                                controller.panOffset = nextPan
                            }
                            event.changes.forEach { it.consume() }
                        } else if (pressedCount == 1 && !multiTouch) {
                            val active = pressedChanges[0]
                            val dx = active.position.x - prevPos.x
                            val dy = active.position.y - prevPos.y
                            prevPos = active.position
                            totalX += dx
                            totalY += dy
                            velocityTracker.addPosition(active.uptimeMillis, active.position)

                            if (controller.zoomScale > 1.05f) {
                                if (!zoomPanLocked && (abs(totalX) > touchSlop || abs(totalY) > touchSlop)) {
                                    zoomPanLocked = true
                                    zoomAnimJob?.cancel()
                                    zoomAnimJob = null
                                }
                                if (zoomPanLocked) {
                                    val effStageW = if (stageWidthPx > 0f) stageWidthPx else size.width.toFloat()
                                    val effStageH = if (stageHeightPx > 0f) stageHeightPx else size.height.toFloat()
                                    val center = if (activeContentSize.width > 0 && activeContentSize.height > 0) {
                                        activeContentCenterInStage
                                    } else {
                                        Offset(effStageW / 2f, effStageH / 2f)
                                    }
                                    if (controller.fitMode == ComicFitMode.MANUAL) {
                                        val lockedScale = controller.manualTransform.scale.coerceIn(COMIC_MANUAL_MIN_ZOOM, COMIC_MANUAL_MAX_ZOOM)
                                        val lockedPan = clampManualPanOffset(
                                            pan = Offset(
                                                controller.manualTransform.offsetXNorm * effStageW,
                                                controller.manualTransform.offsetYNorm * effStageH,
                                            ),
                                            stageWidth = effStageW,
                                            stageHeight = effStageH,
                                            contentWidth = activeContentSize.width.toFloat(),
                                            contentHeight = activeContentSize.height.toFloat(),
                                            contentCenterInStage = center,
                                            scale = lockedScale,
                                            rotationDegrees = controller.adjustments.rotationDegrees,
                                        )
                                        val totalScale = lockedScale * controller.zoomScale
                                        val desiredTotalPan = lockedPan + controller.panOffset + Offset(dx, dy)
                                        val clamped = if (totalScale <= 1.01f) {
                                            clampManualPanOffset(
                                                pan = desiredTotalPan,
                                                stageWidth = effStageW,
                                                stageHeight = effStageH,
                                                contentWidth = activeContentSize.width.toFloat(),
                                                contentHeight = activeContentSize.height.toFloat(),
                                                contentCenterInStage = center,
                                                scale = totalScale,
                                                rotationDegrees = controller.adjustments.rotationDegrees,
                                            )
                                        } else {
                                            clampComicPanOffset(
                                                pan = desiredTotalPan,
                                                stageWidth = effStageW,
                                                stageHeight = effStageH,
                                                contentWidth = activeContentSize.width.toFloat(),
                                                contentHeight = activeContentSize.height.toFloat(),
                                                contentCenterInStage = center,
                                                zoomScale = totalScale,
                                                rotationDegrees = controller.adjustments.rotationDegrees,
                                            )
                                        }
                                        controller.panOffset = clamped - lockedPan
                                    } else {
                                        controller.panOffset = clampComicPanOffset(
                                            pan = controller.panOffset + Offset(dx, dy),
                                            stageWidth = effStageW,
                                            stageHeight = effStageH,
                                            contentWidth = activeContentSize.width.toFloat(),
                                            contentHeight = activeContentSize.height.toFloat(),
                                            contentCenterInStage = center,
                                            zoomScale = controller.zoomScale,
                                            rotationDegrees = controller.adjustments.rotationDegrees,
                                        )
                                    }
                                    active.consume()
                                }
                            } else if (!verticalScrollLocked) {
                                val canSwipeLeft = !isScrollableH || horizontalScrollState.value >= horizontalScrollState.maxValue
                                val canSwipeRight = !isScrollableH || horizontalScrollState.value <= 0
                                val edgeEligible = (totalX < 0f && canSwipeLeft) || (totalX > 0f && canSwipeRight)
                                if (!horizontalSwipeLocked) {
                                    if (isScrollableV && abs(totalY) > touchSlop && abs(totalY) >= abs(totalX) * 1.15f) {
                                        verticalScrollLocked = true
                                    } else if (abs(totalX) > touchSlop && abs(totalX) > abs(totalY) * 1.25f && edgeEligible) {
                                        horizontalSwipeLocked = true
                                    }
                                }
                                if (horizontalSwipeLocked) {
                                    active.consume()
                                    dragAccumX += dx
                                    val curWidth = size.width.toFloat().coerceAtLeast(1f)
                                    val stridePx = curWidth + pageGapPx
                                    val rawOffset = initialDragOffset + dragAccumX
                                    val hasTarget = if (rawOffset < 0f) hasRightTarget else hasLeftTarget
                                    val effectiveOffset = if (hasTarget) {
                                        rawOffset.coerceIn(-stridePx, stridePx)
                                    } else {
                                        applyComicEdgeRubberBand(rawOffset, curWidth * 0.22f)
                                    }
                                    isDraggingSwipe = true
                                    dragOffsetX = effectiveOffset
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (multiTouch && controller.zoomScale <= 1.05f) {
                        controller.zoomScale = 1f
                        controller.panOffset = Offset.Zero
                    }

                    val currentOffset = if (isDraggingSwipe) dragOffsetX else swipeOffsetAnim.value
                    if ((horizontalSwipeLocked || abs(currentOffset) > 0.5f) && !multiTouch) {
                        val curWidth = size.width.toFloat().coerceAtLeast(1f)
                        val stridePx = curWidth + pageGapPx
                        val velocityX = velocityTracker.calculateVelocity().x
                        val minFlickVelocity = with(density) { 450.dp.toPx() }
                        val minFlickDrag = with(density) { 18.dp.toPx() }
                        val dir = decideComicPageTurn(
                            dragOffsetPx = currentOffset,
                            velocityPxPerSec = velocityX,
                            stageWidthPx = curWidth,
                            hasLeftTarget = hasLeftTarget,
                            hasRightTarget = hasRightTarget,
                            minFlickVelocityPxPerSec = minFlickVelocity,
                            minFlickDragPx = minFlickDrag,
                        )
                        if (dir != 0) {
                            pendingTurnDirection = dir
                            val targetX = if (dir < 0) -stridePx else stridePx
                            val clampedVel = velocityX.coerceIn(-4500f, 4500f)
                            settleJob = stageScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                swipeOffsetAnim.snapTo(currentOffset)
                                isDraggingSwipe = false
                                dragOffsetX = 0f
                                swipeOffsetAnim.animateTo(
                                    targetValue = targetX,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = 460f,
                                    ),
                                    initialVelocity = clampedVel,
                                )
                                if (pendingTurnDirection == dir) {
                                    pendingTurnDirection = 0
                                    if (dir < 0) controller.navigateVisualRight()
                                    else controller.navigateVisualLeft()
                                    swipeOffsetAnim.snapTo(0f)
                                }
                                settleJob = null
                            }
                        } else {
                            pendingTurnDirection = 0
                            val clampedVel = velocityX.coerceIn(-3000f, 3000f)
                            settleJob = stageScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                swipeOffsetAnim.snapTo(currentOffset)
                                isDraggingSwipe = false
                                dragOffsetX = 0f
                                swipeOffsetAnim.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = 0.88f,
                                        stiffness = 520f,
                                    ),
                                    initialVelocity = clampedVel,
                                )
                                settleJob = null
                            }
                        }
                    } else {
                        isDraggingSwipe = false
                        dragOffsetX = 0f
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val stageW = maxWidth
        val stageH = maxHeight
        val isScrollableV = controller.fitMode == ComicFitMode.FIT_WIDTH || controller.fitMode == ComicFitMode.ORIGINAL
        val isScrollableH = controller.fitMode == ComicFitMode.FIT_HEIGHT || controller.fitMode == ComicFitMode.ORIGINAL
        val pageStridePx = stageWidthPx + pageGapPx

        val scrollContainerMod = Modifier
            .fillMaxSize()
            .then(if (isScrollableV) Modifier.verticalScroll(verticalScrollState) else Modifier)
            .then(if (isScrollableH) Modifier.horizontalScroll(horizontalScrollState) else Modifier)

        val currentSwipeOffsetPx: () -> Float = { if (isDraggingSwipe) dragOffsetX else swipeOffsetAnim.value }
        val showNeighborSpreads = controller.zoomScale <= 1.05f && stageWidthPx > 0f && !controller.isManualAdjusting
        val activePages = orderedIndices.map { controller.renderedPages[it] }
        val leftPages = leftOrderedIndices.map { controller.renderedPages[it] }
        val rightPages = rightOrderedIndices.map { controller.renderedPages[it] }
        val prewarmBitmaps = remember(leftPages, rightPages) {
            buildList {
                leftPages.forEach { if (it != null) add(it.picture) }
                rightPages.forEach { if (it != null) add(it.picture) }
            }
        }
        val onPageBoundsCallback: ((Int, Rect, ImageBitmap) -> Unit)? = if (controller.isLoupeActive) {
            { pageIdx, rect, bitmap ->
                pageBoundsInStage[pageIdx] = rect to bitmap
            }
        } else {
            null
        }

        if (showNeighborSpreads && prewarmBitmaps.isNotEmpty()) {
            Canvas(modifier = Modifier.align(Alignment.TopStart).size(1.dp)) {
                for (bmp in prewarmBitmaps) {
                    drawImage(
                        image = bmp,
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(1, 1),
                        alpha = 0.01f,
                        filterQuality = FilterQuality.Medium,
                    )
                }
            }
        }

        if (showNeighborSpreads && leftOrderedIndices.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val swipeX = currentSwipeOffsetPx()
                        translationX = swipeX - pageStridePx
                        alpha = if (swipeX > 0.5f) 1f else 0f
                        clip = isManual
                    },
                contentAlignment = if (isScrollableV) Alignment.TopCenter else Alignment.Center,
            ) {
                ComicSpreadPages(
                    orderedIndices = leftOrderedIndices,
                    renderedPages = leftPages,
                    fitMode = controller.fitMode,
                    stageW = stageW,
                    stageH = stageH,
                    colorFilter = colorFilter,
                    isLightSurface = controller.backdrop.isLightSurface,
                    showPlaceholderLoader = false,
                    modifier = Modifier.graphicsLayer {
                        scaleX = baseManualScale
                        scaleY = baseManualScale
                        translationX = baseManualPan.x
                        translationY = baseManualPan.y
                        rotationZ = rotation
                    },
                )
            }
        }

        if (showNeighborSpreads && rightOrderedIndices.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val swipeX = currentSwipeOffsetPx()
                        translationX = swipeX + pageStridePx
                        alpha = if (swipeX < -0.5f) 1f else 0f
                        clip = isManual
                    },
                contentAlignment = if (isScrollableV) Alignment.TopCenter else Alignment.Center,
            ) {
                ComicSpreadPages(
                    orderedIndices = rightOrderedIndices,
                    renderedPages = rightPages,
                    fitMode = controller.fitMode,
                    stageW = stageW,
                    stageH = stageH,
                    colorFilter = colorFilter,
                    isLightSurface = controller.backdrop.isLightSurface,
                    showPlaceholderLoader = false,
                    modifier = Modifier.graphicsLayer {
                        scaleX = baseManualScale
                        scaleY = baseManualScale
                        translationX = baseManualPan.x
                        translationY = baseManualPan.y
                        rotationZ = rotation
                    },
                )
            }
        }

        Box(
            modifier = scrollContainerMod.then(
                if (isManual) {
                    Modifier.graphicsLayer {
                        translationX = currentSwipeOffsetPx()
                        clip = true
                    }
                } else {
                    Modifier
                },
            ),
            contentAlignment = if (isScrollableV) Alignment.TopCenter else Alignment.Center,
        ) {
            Box(
                modifier = Modifier.onGloballyPositioned { coords ->
                    val nextCenter = if (!isScrollableV && !isScrollableH) {
                        coords.boundsInParent().center
                    } else {
                        val topLeft = coords.positionInRoot() - stageRootOrigin
                        Offset(
                            x = topLeft.x + coords.size.width / 2f,
                            y = topLeft.y + coords.size.height / 2f,
                        )
                    }
                    if (activeContentSize != coords.size) {
                        activeContentSize = coords.size
                    }
                    if (abs(activeContentCenterInStage.x - nextCenter.x) > 0.5f ||
                        abs(activeContentCenterInStage.y - nextCenter.y) > 0.5f
                    ) {
                        activeContentCenterInStage = nextCenter
                    }
                },
            ) {
                ComicSpreadPages(
                    orderedIndices = orderedIndices,
                    renderedPages = activePages,
                    fitMode = controller.fitMode,
                    stageW = stageW,
                    stageH = stageH,
                    colorFilter = colorFilter,
                    isLightSurface = controller.backdrop.isLightSurface,
                    pageOverlay = pageOverlay,
                    modifier = Modifier.graphicsLayer {
                        if (isManual) {
                            scaleX = baseManualScale * controller.zoomScale
                            scaleY = baseManualScale * controller.zoomScale
                            translationX = baseManualPan.x + controller.panOffset.x
                            translationY = baseManualPan.y + controller.panOffset.y
                        } else {
                            scaleX = controller.zoomScale
                            scaleY = controller.zoomScale
                            translationX = controller.panOffset.x + currentSwipeOffsetPx()
                            translationY = controller.panOffset.y
                        }
                        rotationZ = rotation
                    },
                    onPageBounds = onPageBoundsCallback,
                    stageRootOrigin = stageRootOrigin,
                )
            }
        }

        // YACReader Magnifying Glass Loupe Overlay
        if (controller.isLoupeActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 60.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .border(1.dp, Notee.colors.accent.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text(
                    text = stringResource(Res.string.comic_loupe_hint),
                    color = Color.White.copy(alpha = 0.92f),
                    style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                )
            }

            val ptr = loupePointerInStage
            if (ptr != null) {
                val hit = pageBoundsInStage.values.firstOrNull { (rect, _) -> rect.contains(ptr) }
                if (hit != null) {
                    val (pageRect, bitmap) = hit
                    val stageWpx = with(density) { stageW.toPx() }
                    val stageHpx = with(density) { stageH.toPx() }
                    ComicLoupeLens(
                        pointerInStage = ptr,
                        pageRectInStage = pageRect,
                        bitmap = bitmap,
                        config = controller.loupeConfig,
                        colorFilter = colorFilter,
                        stageWidthPx = stageWpx,
                        stageHeightPx = stageHpx,
                    )
                }
            }
        }
    }
}

private fun Modifier.comicLayerColorFilter(colorFilter: ColorFilter?): Modifier =
    if (colorFilter == null) this
    else drawWithContent {
        val paint = Paint().apply { this.colorFilter = colorFilter }
        drawIntoCanvas { canvas ->
            canvas.saveLayer(Rect(0f, 0f, size.width, size.height), paint)
            drawContent()
            canvas.restore()
        }
    }

@Composable
private fun ComicSpreadPages(
    orderedIndices: List<Int>,
    renderedPages: List<ComicPageImage?>,
    fitMode: ComicFitMode,
    stageW: Dp,
    stageH: Dp,
    colorFilter: ColorFilter?,
    isLightSurface: Boolean,
    modifier: Modifier = Modifier,
    showPlaceholderLoader: Boolean = true,
    stageRootOrigin: Offset = Offset.Zero,
    pageOverlay: (@Composable (Int) -> Unit)? = null,
    onPageBounds: ((Int, Rect, ImageBitmap) -> Unit)? = null,
) {
    val density = LocalDensity.current
    Row(
        modifier = modifier
            .padding(horizontal = if (fitMode == ComicFitMode.FIT_WIDTH) 0.dp else 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(if (orderedIndices.size > 1) 4.dp else 0.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        orderedIndices.forEachIndexed { i, pageIdx ->
            val img = renderedPages.getOrNull(i)
            if (img != null) {
                val ratio = (img.width.toFloat() / img.height.coerceAtLeast(1).toFloat()).coerceIn(0.25f, 4f)
                val pageMod = when (fitMode) {
                    ComicFitMode.FIT_PAGE, ComicFitMode.MANUAL -> {
                        val availW = if (orderedIndices.size == 2) (stageW - 32.dp) / 2f else (stageW - 24.dp)
                        val availH = (stageH - 16.dp).coerceAtLeast(120.dp)
                        val byH = availH * ratio
                        if (byH <= availW) Modifier.height(availH).width(byH)
                        else Modifier.width(availW).height(availW / ratio)
                    }
                    ComicFitMode.FIT_WIDTH -> {
                        val targetW = if (orderedIndices.size == 2) (stageW - 8.dp) / 2f else stageW
                        Modifier.width(targetW).height(targetW / ratio)
                    }
                    ComicFitMode.FIT_HEIGHT -> {
                        val targetH = (stageH - 16.dp).coerceAtLeast(120.dp)
                        Modifier.height(targetH).width(targetH * ratio)
                    }
                    ComicFitMode.ORIGINAL -> {
                        val dpW = with(density) { img.width.toDp() }
                        val dpH = with(density) { img.height.toDp() }
                        Modifier.width(dpW).height(dpH)
                    }
                }

                Box(
                    modifier = pageMod
                        .then(
                            if (fitMode == ComicFitMode.MANUAL) {
                                Modifier
                            } else {
                                Modifier.shadow(if (isLightSurface) 4.dp else 8.dp, RoundedCornerShape(2.dp))
                            },
                        )
                        .then(
                            if (onPageBounds != null) {
                                Modifier.onGloballyPositioned { coords ->
                                    val rect = coords.boundsInRoot().translate(-stageRootOrigin)
                                    onPageBounds(pageIdx, rect, img.picture)
                                }
                            } else {
                                Modifier
                            },
                        )
                        .comicLayerColorFilter(if (pageOverlay != null) colorFilter else null),
                ) {
                    Image(
                        bitmap = img.picture,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        colorFilter = if (pageOverlay != null) null else colorFilter,
                        filterQuality = FilterQuality.Medium,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (pageOverlay != null) {
                        pageOverlay(pageIdx)
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(width = 240.dp, height = 340.dp)
                        .background(Color.White.copy(alpha = 0.04f), RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (showPlaceholderLoader) {
                        NoteeHashLoader(size = 34.dp, isDark = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun ComicLoupeLens(
    pointerInStage: Offset,
    pageRectInStage: Rect,
    bitmap: ImageBitmap,
    config: ComicLoupeConfig,
    colorFilter: ColorFilter?,
    stageWidthPx: Float,
    stageHeightPx: Float,
) {
    val density = LocalDensity.current
    val lensW = with(density) { config.widthDp.dp.toPx() }
    val lensH = with(density) { config.heightDp.dp.toPx() }
    val zoom = config.zoom.coerceIn(1.5f, 4.0f)

    val normX = ((pointerInStage.x - pageRectInStage.left) / pageRectInStage.width.coerceAtLeast(1f)).coerceIn(0f, 1f)
    val normY = ((pointerInStage.y - pageRectInStage.top) / pageRectInStage.height.coerceAtLeast(1f)).coerceIn(0f, 1f)

    // Source region in bitmap pixels corresponding to (lensW / zoom, lensH / zoom) in stage pixels
    val scaleXToSrc = bitmap.width.toFloat() / pageRectInStage.width.coerceAtLeast(1f)
    val scaleYToSrc = bitmap.height.toFloat() / pageRectInStage.height.coerceAtLeast(1f)
    val srcW = (lensW / zoom * scaleXToSrc).roundToInt().coerceIn(8, bitmap.width)
    val srcH = (lensH / zoom * scaleYToSrc).roundToInt().coerceIn(8, bitmap.height)
    val centerSrcX = (normX * bitmap.width).roundToInt()
    val centerSrcY = (normY * bitmap.height).roundToInt()
    val srcLeft = (centerSrcX - srcW / 2).coerceIn(0, (bitmap.width - srcW).coerceAtLeast(0))
    val srcTop = (centerSrcY - srcH / 2).coerceIn(0, (bitmap.height - srcH).coerceAtLeast(0))

    val boxLeft = (pointerInStage.x - lensW / 2f).coerceIn(8f, (stageWidthPx - lensW - 8f).coerceAtLeast(8f))
    val boxTop = (pointerInStage.y - lensH / 2f).coerceIn(8f, (stageHeightPx - lensH - 8f).coerceAtLeast(8f))
    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = Modifier
            .offset { IntOffset(boxLeft.roundToInt(), boxTop.roundToInt()) }
            .size(width = config.widthDp.dp, height = config.heightDp.dp)
            .shadow(16.dp, shape)
            .clip(shape)
            .background(Color(0xFF101116))
            .border(2.dp, Color.White.copy(alpha = 0.85f), shape),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawImage(
                image = bitmap,
                srcOffset = IntOffset(srcLeft, srcTop),
                srcSize = IntSize(srcW, srcH),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                colorFilter = colorFilter,
                filterQuality = FilterQuality.High,
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Black.copy(alpha = 0.72f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            val formattedZoom = "${(zoom * 10f).roundToInt() / 10f}×"
            Text(
                text = formattedZoom,
                color = Notee.colors.accent,
                style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
            )
        }
    }
}

@Composable
private fun ComicWebtoonStage(
    controller: ComicReaderController,
    colorFilter: ColorFilter?,
    rotation: Float,
    onToggleHud: () -> Unit,
    onPointerActivity: () -> Unit,
    onRequestFocus: () -> Unit = {},
    onManualDragActiveChange: (Boolean) -> Unit = {},
    pageOverlay: (@Composable (Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val session = controller.session ?: return
    val cache = controller.pageCache ?: return
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = controller.currentPageIndex)
    var stageWidthPx by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(listState, session.pageCount) {
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index
            val reachedEnd = !listState.canScrollForward && lastVisible != null && lastVisible >= session.pageCount - 1
            if (reachedEnd) session.pageCount - 1 else listState.firstVisibleItemIndex
        }
            .distinctUntilChanged()
            .collect { idx ->
                controller.onWebtoonPageVisible(idx)
                cache.prefetchAround(idx)
            }
    }

    LaunchedEffect(controller.pageJumpSeq) {
        if (controller.pageJumpSeq > 0 && controller.currentPageIndex in 0 until session.pageCount) {
            listState.animateScrollToItem(controller.currentPageIndex)
        }
    }

    LaunchedEffect(controller.webtoonScrollSeq) {
        if (controller.webtoonScrollSeq > 0) {
            listState.animateScrollBy(controller.webtoonScrollDeltaPx)
        }
    }

    val isManual = controller.fitMode == ComicFitMode.MANUAL
    val activeManual = if (controller.isManualAdjusting) controller.manualAdjustDraft else controller.manualTransform

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .onGloballyPositioned { coords ->
                stageWidthPx = coords.size.width.toFloat()
                controller.viewportWidthPx = coords.size.width.toFloat()
                controller.viewportHeightPx = coords.size.height.toFloat()
            }
            .pointerInput(controller.isManualAdjusting) {
                if (!controller.isManualAdjusting) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        when (event.type) {
                            PointerEventType.Press -> onRequestFocus()
                            PointerEventType.Scroll -> {
                                val deltaY = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                if (deltaY != 0f) {
                                    controller.adjustManualDraftZoom(if (deltaY < 0f) 1.08f else 1f / 1.08f)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                            else -> Unit
                        }
                    }
                }
            }
            .pointerInput(controller.isManualAdjusting) {
                if (controller.isManualAdjusting) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var trackedId = down.id
                        var wasMultiTouch = false
                        onManualDragActiveChange(true)
                        try {
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val pressedChanges = event.changes.filter { it.pressed }
                                val pressedCount = pressedChanges.size
                                val effStageW = if (stageWidthPx > 0f) stageWidthPx else size.width.toFloat()
                                if (pressedCount >= 2) {
                                    wasMultiTouch = true
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    if (zoomChange != 1f) {
                                        controller.adjustManualDraftZoom(zoomChange)
                                    }
                                    if (panChange.x != 0f && effStageW > 0f) {
                                        controller.nudgeManualDraft(dxNorm = panChange.x / effStageW, dyNorm = 0f)
                                    }
                                    event.changes.forEach { it.consume() }
                                } else if (pressedCount == 1) {
                                    val active = pressedChanges[0]
                                    if (wasMultiTouch || active.id != trackedId) {
                                        wasMultiTouch = false
                                        trackedId = active.id
                                        active.consume()
                                    } else {
                                        val delta = active.position - active.previousPosition
                                        if (delta.x != 0f && effStageW > 0f) {
                                            controller.nudgeManualDraft(dxNorm = delta.x / effStageW, dyNorm = 0f)
                                        }
                                        active.consume()
                                    }
                                }
                            } while (pressedChanges.isNotEmpty())
                        } finally {
                            onManualDragActiveChange(false)
                        }
                    }
                } else {
                    detectTapGestures(onTap = {
                        onRequestFocus()
                        if (controller.activePopover != ComicReaderPopover.NONE) {
                            controller.dismissOverlays()
                        } else {
                            onToggleHud()
                        }
                    })
                }
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        val stripWidth = when (controller.fitMode) {
            ComicFitMode.FIT_WIDTH -> maxWidth
            ComicFitMode.ORIGINAL -> maxWidth
            ComicFitMode.MANUAL -> (minOf(maxWidth, 860.dp) * activeManual.scale.coerceIn(COMIC_MANUAL_MIN_ZOOM, COMIC_MANUAL_MAX_ZOOM))
                .coerceIn(180.dp, maxWidth * 3f)
            else -> minOf(maxWidth, 860.dp)
        }
        LazyColumn(
            state = listState,
            userScrollEnabled = !controller.isManualAdjusting,
            modifier = Modifier
                .width(stripWidth)
                .fillMaxHeight()
                .then(
                    if (isManual) {
                        Modifier.graphicsLayer {
                            translationX = activeManual.offsetXNorm * stageWidthPx
                        }
                    } else {
                        Modifier
                    },
                ),
            contentPadding = PaddingValues(vertical = 56.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(count = session.pageCount, key = { it }) { pageIdx ->
                var pageImg by remember(session, pageIdx) { mutableStateOf<ComicPageImage?>(null) }
                LaunchedEffect(session, pageIdx) {
                    pageImg = cache.getFullPage(pageIdx)
                }
                val loaded = pageImg
                if (loaded != null) {
                    // Use true aspect ratio down to 0.02 so tall Manhwa/Webtoon strips align [0..1] overlays pixel-accurately.
                    val ratio = (loaded.width.toFloat() / loaded.height.coerceAtLeast(1).toFloat()).coerceIn(0.02f, 4f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(ratio)
                            .graphicsLayer { rotationZ = rotation }
                            .comicLayerColorFilter(if (pageOverlay != null) colorFilter else null),
                    ) {
                        Image(
                            bitmap = loaded.picture,
                            contentDescription = null,
                            contentScale = ContentScale.FillWidth,
                            colorFilter = if (pageOverlay != null) null else colorFilter,
                            filterQuality = FilterQuality.Medium,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (pageOverlay != null) {
                            pageOverlay(pageIdx)
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(420.dp)
                            .background(Color.White.copy(alpha = 0.03f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        NoteeHashLoader(size = 32.dp, isDark = true)
                    }
                }
            }
        }
    }
}
