package com.melanoxy.noteelus.feature.comic

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_loupe_hint
import kotlinx.coroutines.flow.distinctUntilChanged
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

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
            modifier = modifier,
        )
        return
    }

    val spread = controller.currentSpread
    val orderedIndices = remember(spread, controller.readingDirection) {
        spread?.displayOrder(controller.readingDirection).orEmpty()
    }

    val verticalScrollState = rememberScrollState()
    val horizontalScrollState = rememberScrollState()
    val density = LocalDensity.current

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
    var loupePointerInStage by remember { mutableStateOf<Offset?>(null) }
    var swipeOffsetX by remember { mutableFloatStateOf(0f) }
    val pageBoundsInStage = remember { mutableStateMapOf<Int, Pair<Rect, ImageBitmap>>() }

    // Clear stale bounds and drag offset when spread changes
    LaunchedEffect(orderedIndices) {
        pageBoundsInStage.clear()
        swipeOffsetX = 0f
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                stageRootOrigin = coords.positionInRoot()
                controller.viewportHeightPx = coords.size.height.toFloat()
            }
            // Pointer movement & mouse wheel handler
            .pointerInput(controller.isLoupeActive, isTouch) {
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
                                if (!isTouch && event.changes.none { it.pressed }) {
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
                                    onPointerActivity()
                                    if (controller.isLoupeActive) {
                                        // Scroll wheel adjusts loupe magnification live while active!
                                        val step = if (deltaY < 0f) 0.2f else -0.2f
                                        controller.updateLoupeConfig { cfg ->
                                            cfg.copy(zoom = (cfg.zoom + step).coerceIn(1.5f, 4.0f))
                                        }
                                        event.changes.forEach { it.consume() }
                                    } else if (controller.fitMode == ComicFitMode.FIT_PAGE && controller.zoomScale <= 1.02f) {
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
                            else -> Unit
                        }
                    }
                }
            }
            // Simple tap anywhere toggles HUD; double tap toggles zoom; loupe touch drag
            .pointerInput(controller.isLoupeActive) {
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
                        onDoubleTap = {
                            if (controller.zoomScale > 1.05f) {
                                controller.resetViewTransform()
                            } else {
                                controller.zoomScale = 2.0f
                                controller.panOffset = Offset.Zero
                            }
                        },
                    )
                }
            }
            // Pinch-to-zoom, 1-finger pan when zoomed, and horizontal page swipe across all fit modes
            .pointerInput(controller.isLoupeActive) {
                if (controller.isLoupeActive) return@pointerInput
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var prevPos = down.position
                    var totalX = 0f
                    var totalY = 0f
                    var lastDx = 0f
                    var multiTouch = false
                    var horizontalSwipeLocked = false
                    var zoomPanLocked = false
                    try {
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val pressedChanges = event.changes.filter { it.pressed }
                            val pressedCount = pressedChanges.size
                            if (pressedCount >= 2) {
                                multiTouch = true
                                horizontalSwipeLocked = false
                                swipeOffsetX = 0f
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                if (zoomChange != 1f || panChange != Offset.Zero) {
                                    val nextScale = (controller.zoomScale * zoomChange).coerceIn(1f, 5f)
                                    controller.zoomScale = nextScale
                                    if (nextScale <= 1.02f) {
                                        controller.panOffset = Offset.Zero
                                    } else {
                                        val maxX = (size.width * (nextScale - 1f)) * 0.6f
                                        val maxY = (size.height * (nextScale - 1f)) * 0.6f
                                        controller.panOffset = Offset(
                                            (controller.panOffset.x + panChange.x).coerceIn(-maxX, maxX),
                                            (controller.panOffset.y + panChange.y).coerceIn(-maxY, maxY),
                                        )
                                    }
                                    event.changes.forEach { it.consume() }
                                }
                            } else if (pressedCount == 1 && !multiTouch) {
                                val active = pressedChanges[0]
                                val dx = active.position.x - prevPos.x
                                val dy = active.position.y - prevPos.y
                                prevPos = active.position
                                totalX += dx
                                totalY += dy
                                if (abs(dx) > 0.5f) lastDx = dx

                                if (controller.zoomScale > 1.05f) {
                                    if (!zoomPanLocked && (abs(totalX) > touchSlop || abs(totalY) > touchSlop)) {
                                        zoomPanLocked = true
                                    }
                                    if (zoomPanLocked) {
                                        val maxX = (size.width * (controller.zoomScale - 1f)) * 0.6f
                                        val maxY = (size.height * (controller.zoomScale - 1f)) * 0.6f
                                        controller.panOffset = Offset(
                                            (controller.panOffset.x + dx).coerceIn(-maxX, maxX),
                                            (controller.panOffset.y + dy).coerceIn(-maxY, maxY),
                                        )
                                        active.consume()
                                    }
                                } else {
                                    val isScrollableH = controller.fitMode == ComicFitMode.FIT_HEIGHT || controller.fitMode == ComicFitMode.ORIGINAL
                                    val canSwipeLeft = !isScrollableH || horizontalScrollState.value >= horizontalScrollState.maxValue
                                    val canSwipeRight = !isScrollableH || horizontalScrollState.value <= 0
                                    val edgeEligible = (totalX < 0f && canSwipeLeft) || (totalX > 0f && canSwipeRight)
                                    if (!horizontalSwipeLocked && abs(totalX) > touchSlop && abs(totalX) > abs(totalY) * 1.25f && edgeEligible) {
                                        horizontalSwipeLocked = true
                                    }
                                    if (horizontalSwipeLocked) {
                                        active.consume()
                                        val spreads = controller.spreads
                                        val spreadIdx = controller.currentSpreadIndex
                                        val isRtl = controller.readingDirection == ComicReadingDirection.RTL
                                        val targetExists = if (totalX < 0f) {
                                            if (isRtl) spreadIdx > 0 else spreadIdx < spreads.lastIndex
                                        } else {
                                            if (isRtl) spreadIdx < spreads.lastIndex else spreadIdx > 0
                                        }
                                        val damping = if (targetExists) 0.65f else 0.25f
                                        val maxDrag = size.width * 0.35f
                                        swipeOffsetX = (totalX * damping).coerceIn(-maxDrag, maxDrag)
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        if (horizontalSwipeLocked && !multiTouch) {
                            val thresholdPx = with(density) { 48.dp.toPx() }
                            val flickDeltaPx = with(density) { 12.dp.toPx() }
                            val minFlickDistPx = with(density) { 20.dp.toPx() }
                            val dir = decideComicSwipeDirection(
                                totalX = totalX,
                                totalY = totalY,
                                lastDx = lastDx,
                                thresholdPx = thresholdPx,
                                flickDeltaPx = flickDeltaPx,
                                minFlickDistPx = minFlickDistPx,
                            )
                            if (dir < 0) controller.navigateVisualRight()
                            else if (dir > 0) controller.navigateVisualLeft()
                        }
                    } finally {
                        swipeOffsetX = 0f
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val stageW = maxWidth
        val stageH = maxHeight
        val isScrollableV = controller.fitMode == ComicFitMode.FIT_WIDTH || controller.fitMode == ComicFitMode.ORIGINAL
        val isScrollableH = controller.fitMode == ComicFitMode.FIT_HEIGHT || controller.fitMode == ComicFitMode.ORIGINAL

        val scrollContainerMod = Modifier
            .fillMaxSize()
            .then(if (isScrollableV) Modifier.verticalScroll(verticalScrollState) else Modifier)
            .then(if (isScrollableH) Modifier.horizontalScroll(horizontalScrollState) else Modifier)

        Box(
            modifier = scrollContainerMod,
            contentAlignment = if (isScrollableV) Alignment.TopCenter else Alignment.Center,
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = if (controller.fitMode == ComicFitMode.FIT_WIDTH) 0.dp else 12.dp, vertical = 8.dp)
                    .graphicsLayer {
                        scaleX = controller.zoomScale
                        scaleY = controller.zoomScale
                        translationX = controller.panOffset.x + swipeOffsetX
                        translationY = controller.panOffset.y
                        rotationZ = rotation
                    },
                horizontalArrangement = Arrangement.spacedBy(if (orderedIndices.size > 1) 4.dp else 0.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (pageIdx in orderedIndices) {
                    val img = controller.renderedPages[pageIdx]
                    if (img != null) {
                        val ratio = (img.width.toFloat() / img.height.coerceAtLeast(1).toFloat()).coerceIn(0.25f, 4f)
                        val pageMod = when (controller.fitMode) {
                            ComicFitMode.FIT_PAGE -> {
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

                        Image(
                            bitmap = img.picture,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            colorFilter = colorFilter,
                            filterQuality = FilterQuality.High,
                            modifier = pageMod
                                .shadow(if (controller.backdrop.isLightSurface) 4.dp else 8.dp, RoundedCornerShape(2.dp))
                                .onGloballyPositioned { coords ->
                                    val topLeft = coords.positionInRoot() - stageRootOrigin
                                    val rect = Rect(
                                        left = topLeft.x,
                                        top = topLeft.y,
                                        right = topLeft.x + coords.size.width,
                                        bottom = topLeft.y + coords.size.height,
                                    )
                                    pageBoundsInStage[pageIdx] = rect to img.picture
                                },
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(width = 240.dp, height = 340.dp)
                                .background(Color.White.copy(alpha = 0.04f), RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                color = Notee.colors.accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                }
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
    modifier: Modifier = Modifier,
) {
    val session = controller.session ?: return
    val cache = controller.pageCache ?: return
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = controller.currentPageIndex)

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

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                controller.viewportHeightPx = coords.size.height.toFloat()
            }
            .pointerInput(Unit) {
                detectTapGestures(onTap = {
                    onRequestFocus()
                    if (controller.activePopover != ComicReaderPopover.NONE) {
                        controller.dismissOverlays()
                    } else {
                        onToggleHud()
                    }
                })
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        val stripWidth = when (controller.fitMode) {
            ComicFitMode.FIT_WIDTH -> maxWidth
            ComicFitMode.ORIGINAL -> maxWidth
            else -> minOf(maxWidth, 860.dp)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.width(stripWidth).fillMaxHeight(),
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
                    val ratio = (loaded.width.toFloat() / loaded.height.coerceAtLeast(1).toFloat()).coerceIn(0.25f, 4f)
                    Image(
                        bitmap = loaded.picture,
                        contentDescription = null,
                        contentScale = ContentScale.FillWidth,
                        colorFilter = colorFilter,
                        filterQuality = FilterQuality.High,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(ratio)
                            .graphicsLayer { rotationZ = rotation },
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(420.dp)
                            .background(Color.White.copy(alpha = 0.03f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = Notee.colors.accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }
        }
    }
}
