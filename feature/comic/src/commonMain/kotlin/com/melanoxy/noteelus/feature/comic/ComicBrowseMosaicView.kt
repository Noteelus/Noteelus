package com.melanoxy.noteelus.feature.comic

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.melanoxy.noteelus.core.common.IoDispatcher
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.designsystem.components.NoteeHashLoader
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronRight
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Maximize
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.platform.ComicBookSession
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_browse_close
import com.melanoxy.noteelus.core.resources.comic_browse_heading
import com.melanoxy.noteelus.core.resources.comic_browse_next_page
import com.melanoxy.noteelus.core.resources.comic_browse_pages_counter
import com.melanoxy.noteelus.core.resources.comic_browse_prev_page
import com.melanoxy.noteelus.core.resources.comic_browse_read_from_page
import com.melanoxy.noteelus.core.resources.comic_browse_spoiler_reveal
import com.melanoxy.noteelus.core.resources.comic_browse_spoiler_safe
import com.melanoxy.noteelus.core.resources.comic_browse_unavailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * Exact 4x6 editorial asymmetric rest weights for Mode Parcourir.
 */
val BROWSE_MOSAIC_ROW_WEIGHTS: List<FloatArray> = listOf(
    floatArrayOf(1.45f, 0.85f, 1.15f, 0.90f, 1.35f, 0.80f),
    floatArrayOf(0.90f, 1.40f, 0.85f, 1.30f, 0.85f, 1.20f),
    floatArrayOf(1.25f, 0.90f, 1.45f, 0.80f, 1.15f, 0.95f),
    floatArrayOf(0.85f, 1.20f, 0.95f, 1.40f, 0.90f, 1.20f),
)

private val COMPACT_MOSAIC_ROW_WEIGHTS: List<FloatArray> = listOf(
    floatArrayOf(1.30f, 0.85f, 1.10f),
    floatArrayOf(0.90f, 1.35f, 0.95f),
)

/**
 * Selects up to [targetCount] evenly spaced distinct page indices spanning `0` to `pageCount - 1`.
 */
fun selectBrowseSamplePages(pageCount: Int, targetCount: Int = 24): List<Int> {
    if (pageCount <= 0 || targetCount <= 0) return emptyList()
    if (pageCount <= targetCount) return (0 until pageCount).toList()
    if (targetCount == 1) return listOf(0)
    val result = ArrayList<Int>(targetCount)
    for (i in 0 until targetCount) {
        val idx = (i.toDouble() * (pageCount - 1).toDouble() / (targetCount - 1).toDouble()).roundToInt()
            .coerceIn(0, pageCount - 1)
        result += idx
    }
    return result.distinct()
}

/**
 * Computes exact pixel widths for a single mosaic row so that the widths plus inter-tile gaps
 * sum to [totalRowWidthPx] with zero overlap. When [hoveredCol] is set, the hovered tile unfolds
 * to its exact uncropped width at [rowTargetHeightPx] (`rowTargetHeightPx * hoveredNaturalAspect`),
 * clamped so every sibling retains at least [minSiblingWidthPx].
 */
fun computeAccordionRowWidths(
    restWeights: FloatArray,
    hoveredCol: Int?,
    hoveredNaturalAspect: Float,
    rowTargetHeightPx: Float,
    totalRowWidthPx: Float,
    gapPx: Float,
    minSiblingWidthPx: Float = 28f,
): FloatArray {
    val n = restWeights.size
    if (n == 0) return FloatArray(0)
    val usableW = (totalRowWidthPx - (n - 1) * gapPx).coerceAtLeast(n.toFloat())
    if (n == 1) return floatArrayOf(usableW)

    val out = FloatArray(n)
    if (hoveredCol == null || hoveredCol !in 0 until n) {
        val totalWeight = restWeights.sum().coerceAtLeast(0.001f)
        for (i in 0 until n) {
            out[i] = usableW * (restWeights[i] / totalWeight)
        }
        return out
    }

    val safeMinSibling = minSiblingWidthPx.coerceAtMost(usableW / (n * 2f))
    val maxHoveredW = (usableW - (n - 1) * safeMinSibling).coerceAtLeast(usableW * 0.22f)
    val minHoveredW = (usableW * 0.22f).coerceAtMost(maxHoveredW)
    val desiredHoveredW = rowTargetHeightPx * hoveredNaturalAspect.coerceIn(0.45f, 1.9f)
    val hoveredW = desiredHoveredW.coerceIn(minHoveredW, maxHoveredW)

    out[hoveredCol] = hoveredW
    val remainingW = (usableW - hoveredW).coerceAtLeast(0f)
    var siblingWeightSum = 0f
    for (i in 0 until n) {
        if (i != hoveredCol) siblingWeightSum += restWeights[i]
    }
    val safeSum = siblingWeightSum.coerceAtLeast(0.001f)
    for (i in 0 until n) {
        if (i != hoveredCol) {
            out[i] = remainingW * (restWeights[i] / safeSum)
        }
    }
    return out
}

private val MAXIMIZE_ICON_COLOR_FILTER = ColorFilter.tint(Color.White.copy(alpha = 0.90f))
private const val LIGHTBOX_LRU_CAPACITY = 4

@Immutable
private data class BrowseMosaicPage(
    val pageIndex: Int,
    val bitmap: ImageBitmap,
    val naturalAspect: Float,
)

private fun lerpFloat(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private class AccordionRowAnimState(
    var fromH: Float,
    var toH: Float,
    var fromWidths: FloatArray,
    var toWidths: FloatArray,
)

@Composable
internal fun ComicBrowseMosaicView(
    item: ComicLibraryItem,
    isCompact: Boolean,
    openComicSession: suspend (ComicLibraryItem, (Float) -> Unit) -> ComicBookSession?,
    onOpenComicAtPage: (ComicLibraryItem, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val isTouch = !platformIsDesktop()

    var activeSession by remember(item.uniqueKey) { mutableStateOf<ComicBookSession?>(null) }
    var sessionError by remember(item.uniqueKey) { mutableStateOf(false) }
    var isOpening by remember(item.uniqueKey) { mutableStateOf(true) }
    var totalPageCount by remember(item.uniqueKey) { mutableIntStateOf(item.progress.pageCount.coerceAtLeast(0)) }
    var sampleIndices by remember(item.uniqueKey) { mutableStateOf<List<Int>>(emptyList()) }
    val decodedPages = remember(item.uniqueKey) { mutableStateMapOf<Int, BrowseMosaicPage>() }

    var spoilerSafe by remember(item.uniqueKey) { mutableStateOf(false) }
    var peekedPages by remember(item.uniqueKey) { mutableStateOf<Set<Int>>(emptySet()) }
    var lightboxSamplePos by remember(item.uniqueKey) { mutableStateOf<Int?>(null) }

    // Unified active tile state for both hover (desktop / iPad trackpad) and touch tap
    var activeTile by remember(item.uniqueKey) { mutableStateOf<Pair<Int, Int>?>(null) }
    var pendingHover by remember(item.uniqueKey) { mutableStateOf<Pair<Int, Int>?>(null) }

    LaunchedEffect(pendingHover) {
        val target = pendingHover
        if (target == null) {
            if (!isTouch) activeTile = null
            return@LaunchedEffect
        }
        val current = activeTile
        val delayMs = when {
            current == null -> 20L
            current.first == target.first -> 0L
            else -> 35L
        }
        if (delayMs > 0L) delay(delayMs)
        activeTile = target
    }

    LaunchedEffect(item.uniqueKey) {
        isOpening = true
        sessionError = false
        decodedPages.clear()
        sampleIndices = emptyList()
        val opened = withContext(IoDispatcher) {
            runCatching { openComicSession(item) {} }.getOrNull()
        }
        if (opened == null || opened.pageCount <= 0) {
            opened?.let { runCatching { it.close() } }
            sessionError = true
            isOpening = false
            return@LaunchedEffect
        }
        activeSession = opened
        totalPageCount = opened.pageCount
        val indices = selectBrowseSamplePages(opened.pageCount, targetCount = 24)
        sampleIndices = indices
        isOpening = false

        val pageChannel = Channel<BrowseMosaicPage>(Channel.UNLIMITED)
        val publisherJob = launch(Dispatchers.Main) {
            val batch = HashMap<Int, BrowseMosaicPage>(8)
            for (first in pageChannel) {
                batch.clear()
                batch[first.pageIndex] = first
                delay(16L)
                while (true) {
                    val next = pageChannel.tryReceive().getOrNull() ?: break
                    batch[next.pageIndex] = next
                }
                decodedPages.putAll(batch)
            }
        }
        val sem = Semaphore(2)
        try {
            coroutineScope {
                for (pageIdx in indices) {
                    launch(IoDispatcher) {
                        sem.withPermit {
                            val img = runCatching { opened.renderPage(pageIdx, maxWidthPx = 420) }.getOrNull()
                            if (img != null) {
                                val aspect = if (img.height > 0) img.width.toFloat() / img.height.toFloat() else 0.72f
                                pageChannel.trySend(
                                    BrowseMosaicPage(
                                        pageIndex = pageIdx,
                                        bitmap = img.picture,
                                        naturalAspect = aspect.coerceIn(0.45f, 1.9f),
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        } finally {
            pageChannel.close()
        }
        publisherJob.join()
    }

    DisposableEffect(item.uniqueKey) {
        onDispose {
            activeSession?.let { sess ->
                runCatching { sess.close() }
            }
            activeSession = null
        }
    }

    val spoilerCutoffPage = (totalPageCount * 0.35f).toInt()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(Res.string.comic_browse_heading).uppercase(),
                    color = colors.textMuted,
                    style = NoteeStyle().copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp,
                    ),
                )
                if (sampleIndices.isNotEmpty() && totalPageCount > 0) {
                    Text(
                        text = stringResource(
                            Res.string.comic_browse_pages_counter,
                            sampleIndices.size,
                            totalPageCount,
                        ),
                        color = colors.textMuted,
                        style = NoteeStyle().copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
            }

            // Spoiler-safe toggle pill
            val pillShape = RoundedCornerShape(999.dp)
            Row(
                modifier = Modifier
                    .clip(pillShape)
                    .background(
                        if (spoilerSafe) colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.14f)
                        else colors.insetBg,
                    )
                    .border(
                        1.dp,
                        if (spoilerSafe) colors.accent.copy(alpha = 0.65f) else colors.cardBorder,
                        pillShape,
                    )
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Switch) {
                        spoilerSafe = !spoilerSafe
                        if (!spoilerSafe) peekedPages = emptySet()
                    }
                    .padding(horizontal = 11.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = ComicEyeOffIcon,
                    contentDescription = null,
                    tint = if (spoilerSafe) colors.accent else colors.textMuted,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = stringResource(Res.string.comic_browse_spoiler_safe),
                    color = if (spoilerSafe) colors.accent else colors.text,
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                )
            }
        }

        when {
            isOpening -> {
                Box(
                    modifier = Modifier.fillMaxWidth().height(240.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    NoteeHashLoader(size = 56.dp)
                }
            }
            sessionError || sampleIndices.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.insetBg)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(Res.string.comic_browse_unavailable),
                        color = colors.textMuted,
                        style = NoteeStyle().copy(fontSize = 13.sp),
                    )
                }
            }
            else -> {
                val density = LocalDensity.current
                val gapDp = 6.dp
                val columnsPerRow = if (isCompact) 3 else 6
                val rows = remember(sampleIndices, columnsPerRow) { sampleIndices.chunked(columnsPerRow) }
                val weightsTable = if (isCompact) COMPACT_MOSAIC_ROW_WEIGHTS else BROWSE_MOSAIC_ROW_WEIGHTS
                val restRowH = if (isCompact) 136.dp else 152.dp

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(isTouch) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.type == PointerEventType.Exit &&
                                        event.changes.any { it.type == PointerType.Mouse }
                                    ) {
                                        pendingHover = null
                                        if (!isTouch) activeTile = null
                                    }
                                }
                            }
                        },
                ) {
                    val containerWidth = maxWidth
                    val expandedRowH = if (isCompact) {
                        (containerWidth * 0.92f).coerceIn(280.dp, 380.dp)
                    } else {
                        (containerWidth * 0.44f).coerceIn(320.dp, 440.dp)
                    }
                    val totalRowWidthPx = with(density) { containerWidth.toPx() }
                    val restRowHPx = with(density) { restRowH.toPx() }
                    val expandedRowHPx = with(density) { expandedRowH.toPx() }
                    val gapPx = with(density) { gapDp.toPx() }
                    val minSiblingPx = with(density) { (if (isCompact) 24.dp else 28.dp).toPx() }

                    val currentSpoilerSafe by rememberUpdatedState(spoilerSafe)
                    val currentPeekedPages by rememberUpdatedState(peekedPages)
                    val currentActiveTile by rememberUpdatedState(activeTile)

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(gapDp),
                    ) {
                        rows.forEachIndexed { rowIdx, rowPages ->
                            val isRowActive = activeTile?.first == rowIdx
                            val activeCol = if (isRowActive) activeTile?.second else null
                            val baseWeights = weightsTable[rowIdx % weightsTable.size]
                            val rowWeights = remember(rowPages.size, rowIdx, columnsPerRow) {
                                FloatArray(rowPages.size) { c -> baseWeights[c % baseWeights.size] }
                            }
                            val onHoverTile = remember(rowIdx, item.uniqueKey) {
                                { colIdx: Int -> pendingHover = rowIdx to colIdx }
                            }
                            val onClickTile = remember(rowIdx, item.uniqueKey, spoilerCutoffPage, isTouch, sampleIndices) {
                                { colIdx: Int, pageIdx: Int ->
                                    val isMasked = currentSpoilerSafe &&
                                        pageIdx >= spoilerCutoffPage &&
                                        pageIdx !in currentPeekedPages
                                    if (isMasked) {
                                        peekedPages = currentPeekedPages + pageIdx
                                    } else if (isTouch && currentActiveTile != (rowIdx to colIdx)) {
                                        activeTile = rowIdx to colIdx
                                    } else {
                                        lightboxSamplePos = sampleIndices.indexOf(pageIdx).coerceAtLeast(0)
                                    }
                                }
                            }

                            BrowseAccordionRow(
                                rowIdx = rowIdx,
                                rowPages = rowPages,
                                restWeights = rowWeights,
                                activeCol = activeCol,
                                restRowHPx = restRowHPx,
                                expandedRowHPx = expandedRowHPx,
                                totalRowWidthPx = totalRowWidthPx,
                                gapPx = gapPx,
                                minSiblingWidthPx = minSiblingPx,
                                decodedPages = decodedPages,
                                spoilerSafe = spoilerSafe,
                                spoilerCutoffPage = spoilerCutoffPage,
                                peekedPages = peekedPages,
                                onHoverTile = onHoverTile,
                                onClickTile = onClickTile,
                            )
                        }
                    }
                }
            }
        }
    }

    val openPos = lightboxSamplePos
    if (openPos != null && sampleIndices.isNotEmpty()) {
        ComicBrowseLightboxDialog(
            albumTitle = cleanComicDisplayTitle(item.effectiveTitle),
            sampleIndices = sampleIndices,
            initialSamplePos = openPos.coerceIn(0, sampleIndices.lastIndex),
            totalPageCount = totalPageCount,
            session = activeSession,
            thumbByPage = decodedPages,
            onReadFromPage = { pageIdx ->
                lightboxSamplePos = null
                onOpenComicAtPage(item, pageIdx)
            },
            onDismiss = { lightboxSamplePos = null },
        )
    }
}

@Composable
private fun BrowseAccordionRow(
    rowIdx: Int,
    rowPages: List<Int>,
    restWeights: FloatArray,
    activeCol: Int?,
    restRowHPx: Float,
    expandedRowHPx: Float,
    totalRowWidthPx: Float,
    gapPx: Float,
    minSiblingWidthPx: Float,
    decodedPages: Map<Int, BrowseMosaicPage>,
    spoilerSafe: Boolean,
    spoilerCutoffPage: Int,
    peekedPages: Set<Int>,
    onHoverTile: (Int) -> Unit,
    onClickTile: (colIdx: Int, pageIdx: Int) -> Unit,
) {
    val n = rowPages.size
    if (n == 0) return
    val activeAspect by remember(rowIdx, activeCol, rowPages, decodedPages) {
        derivedStateOf {
            activeCol?.let { rowPages.getOrNull(it) }?.let { decodedPages[it]?.naturalAspect } ?: 0.72f
        }
    }
    val progressAnim = remember(rowIdx) { Animatable(1f) }
    val animState = remember(n, rowIdx) {
        val initialWidths = computeAccordionRowWidths(
            restWeights = restWeights,
            hoveredCol = null,
            hoveredNaturalAspect = 0.72f,
            rowTargetHeightPx = restRowHPx,
            totalRowWidthPx = totalRowWidthPx,
            gapPx = gapPx,
            minSiblingWidthPx = minSiblingWidthPx,
        )
        AccordionRowAnimState(
            fromH = restRowHPx,
            toH = restRowHPx,
            fromWidths = initialWidths.copyOf(),
            toWidths = initialWidths.copyOf(),
        )
    }
    val rowSpring = remember {
        spring<Float>(dampingRatio = 0.94f, stiffness = 560f)
    }

    LaunchedEffect(activeCol, activeAspect, restRowHPx, expandedRowHPx, totalRowWidthPx) {
        val curT = progressAnim.value.coerceIn(0f, 1f)
        val curH = lerpFloat(animState.fromH, animState.toH, curT)
        for (i in 0 until n) {
            animState.fromWidths[i] = lerpFloat(animState.fromWidths[i], animState.toWidths[i], curT)
        }
        animState.fromH = curH

        val targetH = if (activeCol != null) expandedRowHPx else restRowHPx
        val targetWidths = computeAccordionRowWidths(
            restWeights = restWeights,
            hoveredCol = activeCol,
            hoveredNaturalAspect = activeAspect,
            rowTargetHeightPx = targetH,
            totalRowWidthPx = totalRowWidthPx,
            gapPx = gapPx,
            minSiblingWidthPx = minSiblingWidthPx,
        )
        animState.toH = targetH
        var changed = abs(animState.fromH - targetH) >= 0.5f
        for (i in 0 until n) {
            animState.toWidths[i] = targetWidths[i]
            if (abs(animState.fromWidths[i] - targetWidths[i]) >= 0.5f) changed = true
        }
        if (!changed) {
            progressAnim.snapTo(1f)
        } else {
            progressAnim.snapTo(0f)
            progressAnim.animateTo(1f, rowSpring)
        }
    }

    Layout(
        content = {
            rowPages.forEachIndexed { colIdx, pageIdx ->
                val isExpanded = activeCol == colIdx
                val isMasked = spoilerSafe && pageIdx >= spoilerCutoffPage && pageIdx !in peekedPages
                val onTileClick = remember(colIdx, pageIdx, onClickTile) {
                    { onClickTile(colIdx, pageIdx) }
                }
                BrowseMosaicTile(
                    pageIndex = pageIdx,
                    decodedPages = decodedPages,
                    isExpanded = isExpanded,
                    isMasked = isMasked,
                    onClick = onTileClick,
                    modifier = Modifier.pointerInput(rowIdx, colIdx, onHoverTile) {
                        awaitPointerEventScope {
                            while (true) {
                                val ev = awaitPointerEvent()
                                if (ev.type == PointerEventType.Enter &&
                                    ev.changes.any { it.type == PointerType.Mouse }
                                ) {
                                    onHoverTile(colIdx)
                                }
                            }
                        }
                    },
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val t = progressAnim.value
        val rowH = lerpFloat(animState.fromH, animState.toH, t).roundToInt().coerceAtLeast(1)
        val maxW = constraints.maxWidth
        val gapInt = gapPx.roundToInt().coerceAtLeast(0)
        val usableW = (maxW - (n - 1) * gapInt).coerceAtLeast(n)

        var usedW = 0
        val placeables = measurables.mapIndexed { idx, measurable ->
            val tileW = if (idx == n - 1) {
                (usableW - usedW).coerceAtLeast(1)
            } else {
                val w = lerpFloat(animState.fromWidths[idx], animState.toWidths[idx], t)
                    .roundToInt()
                    .coerceAtLeast(1)
                usedW += w
                w
            }
            measurable.measure(Constraints.fixed(tileW, rowH))
        }

        layout(maxW, rowH) {
            var x = 0
            for (p in placeables) {
                p.placeRelative(x, 0)
                x += p.width + gapInt
            }
        }
    }
}

@Composable
private fun BrowseMosaicTile(
    pageIndex: Int,
    decodedPages: Map<Int, BrowseMosaicPage>,
    isExpanded: Boolean,
    isMasked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val shape = RoundedCornerShape(6.dp)
    val borderColor = if (isExpanded) {
        colors.text.copy(alpha = if (colors.isDark) 0.26f else 0.18f)
    } else {
        colors.cardBorder.copy(alpha = 0.45f)
    }
    val borderW = if (isExpanded) 1.dp else 0.75.dp
    val tileBg = if (colors.isDark) Color(0xFF161618) else colors.insetBg

    val textMeasurer = rememberTextMeasurer()
    val pageLabel = remember(pageIndex) { "p. ${pageIndex + 1}" }
    val badgeStyle = NoteeStyle().copy(
        fontSize = 9.5.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
        color = Color.White,
    )
    val placeholderStyle = NoteeStyle().copy(
        fontSize = 10.sp,
        fontFeatureSettings = "tnum",
        color = colors.textMuted.copy(alpha = 0.6f),
    )
    val badgeLayout = remember(pageLabel, badgeStyle, textMeasurer) {
        textMeasurer.measure(pageLabel, style = badgeStyle, maxLines = 1, softWrap = false)
    }
    val placeholderLayout = remember(pageLabel, placeholderStyle, textMeasurer) {
        textMeasurer.measure(pageLabel, style = placeholderStyle, maxLines = 1, softWrap = false)
    }
    val maximizePainter = rememberVectorPainter(ActionbarIconPack.Maximize)

    Box(
        modifier = modifier
            .graphicsLayer {
                clip = true
                this.shape = shape
            }
            .background(tileBg)
            .drawBehind {
                val bmp = decodedPages[pageIndex]?.bitmap
                if (bmp == null) {
                    val pw = placeholderLayout.size.width.toFloat()
                    val ph = placeholderLayout.size.height.toFloat()
                    drawText(
                        textLayoutResult = placeholderLayout,
                        topLeft = Offset((size.width - pw) * 0.5f, (size.height - ph) * 0.5f),
                    )
                    return@drawBehind
                }
                val dstW = size.width.roundToInt()
                val dstH = size.height.roundToInt()
                if (dstW <= 0 || dstH <= 0 || bmp.width <= 0 || bmp.height <= 0) return@drawBehind
                val bmpAspect = bmp.width.toFloat() / bmp.height.toFloat()
                val dstAspect = dstW.toFloat() / dstH.toFloat()
                val srcW: Int
                val srcH: Int
                val srcX: Int
                val srcY: Int
                if (bmpAspect > dstAspect) {
                    srcH = bmp.height
                    srcW = (bmp.height * dstAspect).roundToInt().coerceIn(1, bmp.width)
                    srcX = ((bmp.width - srcW) / 2).coerceAtLeast(0)
                    srcY = 0
                } else {
                    srcW = bmp.width
                    srcH = (bmp.width / dstAspect).roundToInt().coerceIn(1, bmp.height)
                    srcX = 0
                    srcY = ((bmp.height - srcH) / 2).coerceAtLeast(0)
                }
                drawImage(
                    image = bmp,
                    srcOffset = IntOffset(srcX, srcY),
                    srcSize = IntSize(srcW, srcH),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(dstW, dstH),
                    alpha = if (isMasked) 0.14f else 1f,
                    filterQuality = FilterQuality.Low,
                )
            }
            .drawWithContent {
                drawContent()
                val marginPx = 5.dp.toPx()
                val padHPx = 5.dp.toPx()
                val padVPx = 1.5.dp.toPx()
                val showIcon = isExpanded && !isMasked
                val iconSizePx = if (showIcon) 10.dp.toPx() else 0f
                val iconGapPx = if (showIcon) 3.dp.toPx() else 0f
                val textW = badgeLayout.size.width.toFloat()
                val textH = badgeLayout.size.height.toFloat()
                val contentH = maxOf(textH, iconSizePx)
                val pillW = padHPx * 2f + textW + iconGapPx + iconSizePx
                val pillH = padVPx * 2f + contentH
                val pillX = (size.width - marginPx - pillW).coerceAtLeast(0f)
                val pillY = (size.height - marginPx - pillH).coerceAtLeast(0f)
                val pillCorner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                drawRoundRect(
                    color = Color.Black.copy(alpha = if (isExpanded) 0.78f else 0.56f),
                    topLeft = Offset(pillX, pillY),
                    size = Size(pillW, pillH),
                    cornerRadius = pillCorner,
                )
                drawText(
                    textLayoutResult = badgeLayout,
                    topLeft = Offset(pillX + padHPx, pillY + padVPx + (contentH - textH) * 0.5f),
                )
                if (showIcon) {
                    val iconX = pillX + padHPx + textW + iconGapPx
                    val iconY = pillY + padVPx + (contentH - iconSizePx) * 0.5f
                    translate(left = iconX, top = iconY) {
                        with(maximizePainter) {
                            draw(
                                size = Size(iconSizePx, iconSizePx),
                                alpha = 1f,
                                colorFilter = MAXIMIZE_ICON_COLOR_FILTER,
                            )
                        }
                    }
                }
            }
            .border(borderW, borderColor, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        if (isMasked) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (colors.isDark) 0.42f else 0.30f)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.Black.copy(alpha = 0.62f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.comic_browse_spoiler_reveal),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        style = NoteeStyle().copy(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }
    }
}

@Composable
private fun ComicBrowseLightboxDialog(
    albumTitle: String,
    sampleIndices: List<Int>,
    initialSamplePos: Int,
    totalPageCount: Int,
    session: ComicBookSession?,
    thumbByPage: Map<Int, BrowseMosaicPage>,
    onReadFromPage: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Notee.colors
    var currentPos by remember { mutableIntStateOf(initialSamplePos) }
    val pageIdx = sampleIndices[currentPos]
    val fullResCache = remember(session, sampleIndices) { LinkedHashMap<Int, ImageBitmap>(6, 0.75f) }
    var fullResBitmap by remember(pageIdx) { mutableStateOf<ImageBitmap?>(fullResCache[pageIdx]) }
    val focusRequester = remember { FocusRequester() }
    val stripState = rememberLazyListState(initialFirstVisibleItemIndex = currentPos.coerceAtLeast(0))

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    LaunchedEffect(currentPos) {
        stripState.animateScrollToItem((currentPos - 2).coerceAtLeast(0))
        val cached = fullResCache.remove(pageIdx)
        if (cached != null) {
            fullResCache[pageIdx] = cached
            fullResBitmap = cached
            return@LaunchedEffect
        }
        val sess = session ?: return@LaunchedEffect
        val rendered = withContext(IoDispatcher) {
            runCatching { sess.renderPage(pageIdx, maxWidthPx = 1800) }.getOrNull()
        }
        if (rendered != null) {
            fullResCache[pageIdx] = rendered.picture
            while (fullResCache.size > LIGHTBOX_LRU_CAPACITY) {
                val eldest = fullResCache.keys.firstOrNull() ?: break
                fullResCache.remove(eldest)
            }
            fullResBitmap = rendered.picture
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xF20B0B0D))
                .focusRequester(focusRequester)
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionLeft -> {
                            if (currentPos > 0) currentPos--
                            true
                        }
                        Key.DirectionRight -> {
                            if (currentPos < sampleIndices.lastIndex) currentPos++
                            true
                        }
                        Key.Escape -> {
                            onDismiss()
                            true
                        }
                        else -> false
                    }
                },
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = albumTitle,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = NoteeStyle().copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "p. ${pageIdx + 1} / $totalPageCount",
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                    val closeDesc = stringResource(Res.string.comic_browse_close)
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .semantics { contentDescription = closeDesc }
                            .clickable(role = Role.Button, onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(NoteeIconPack.X, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }

                // Center full uncropped page with prev/next arrows
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    val displayBitmap = fullResBitmap ?: thumbByPage[pageIdx]?.bitmap
                    if (displayBitmap != null) {
                        Image(
                            bitmap = displayBitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().align(Alignment.Center),
                        )
                    } else {
                        Box(modifier = Modifier.align(Alignment.Center)) {
                            NoteeHashLoader(size = 64.dp)
                        }
                    }

                    if (currentPos > 0) {
                        val prevDesc = stringResource(Res.string.comic_browse_prev_page)
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.62f))
                                .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .semantics { contentDescription = prevDesc }
                                .clickable(role = Role.Button) { currentPos-- },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(ActionbarIconPack.ChevronLeft, null, tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                    }
                    if (currentPos < sampleIndices.lastIndex) {
                        val nextDesc = stringResource(Res.string.comic_browse_next_page)
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.62f))
                                .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .semantics { contentDescription = nextDesc }
                                .clickable(role = Role.Button) { currentPos++ },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(ActionbarIconPack.ChevronRight, null, tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                    }
                }

                // Bottom thumbnail filmstrip + primary CTA
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    LazyRow(
                        state = stripState,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        itemsIndexed(sampleIndices, key = { idx, p -> "${idx}_$p" }) { idx, pIdx ->
                            val selected = idx == currentPos
                            val thumb = thumbByPage[pIdx]?.bitmap
                            Box(
                                modifier = Modifier
                                    .width(42.dp)
                                    .aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .border(
                                        if (selected) 2.dp else 1.dp,
                                        if (selected) colors.accent else Color.White.copy(alpha = 0.18f),
                                        RoundedCornerShape(4.dp),
                                    )
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(role = Role.Tab) { currentPos = idx },
                            ) {
                                if (thumb != null) {
                                    Image(
                                        bitmap = thumb,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = { onReadFromPage(pageIdx) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 0.dp),
                        modifier = Modifier.height(38.dp),
                    ) {
                        Icon(ComicPlayIcon, null, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(Res.string.comic_browse_read_from_page, pageIdx + 1),
                            style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }
        }
    }
}
