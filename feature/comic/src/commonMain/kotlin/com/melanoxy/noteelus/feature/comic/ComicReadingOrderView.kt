package com.melanoxy.noteelus.feature.comic

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronRight
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_library_back_to_library
import com.melanoxy.noteelus.core.resources.comic_reading_order_action_cancel
import com.melanoxy.noteelus.core.resources.comic_reading_order_add_spinoff
import com.melanoxy.noteelus.core.resources.comic_reading_order_create_cta
import com.melanoxy.noteelus.core.resources.comic_reading_order_edit
import com.melanoxy.noteelus.core.resources.comic_reading_order_empty_subtitle
import com.melanoxy.noteelus.core.resources.comic_reading_order_empty_title
import com.melanoxy.noteelus.core.resources.comic_reading_order_import_note_cta
import com.melanoxy.noteelus.core.resources.comic_reading_order_jump_frontier
import com.melanoxy.noteelus.core.resources.comic_reading_order_mark_read
import com.melanoxy.noteelus.core.resources.comic_reading_order_mark_unread
import com.melanoxy.noteelus.core.resources.comic_reading_order_missing_badge
import com.melanoxy.noteelus.core.resources.comic_reading_order_mode_covers
import com.melanoxy.noteelus.core.resources.comic_reading_order_mode_overview
import com.melanoxy.noteelus.core.resources.comic_reading_order_new_short
import com.melanoxy.noteelus.core.resources.comic_reading_order_overview_heading
import com.melanoxy.noteelus.core.resources.comic_reading_order_play
import com.melanoxy.noteelus.core.resources.comic_reading_order_stats
import com.melanoxy.noteelus.core.resources.comic_reading_order_title
import com.melanoxy.noteelus.core.resources.comic_reading_order_you_are_here
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private enum class OverviewDisplayMode {
    COVERS,
    CONDENSED,
}

@Composable
internal fun ComicReadingOrderView(
    savedOrders: List<ComicReadingOrderDto>,
    selectedOrderId: String?,
    adHocSeries: ComicSeriesGroup?,
    allSeriesGroups: List<ComicSeriesGroup>,
    allLibraryItems: List<ComicLibraryItem>,
    isCompact: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    loadNoteTableCandidates: (suspend () -> List<NoteTableCandidate>)?,
    onSelectOrder: (String) -> Unit,
    onSaveOrder: (ComicReadingOrderDto) -> Unit,
    onDeleteOrder: (String) -> Unit,
    onOpenComic: (ComicLibraryItem, List<ComicLibraryItem>) -> Unit,
    onToggleOwnedRead: ((ComicLibraryItem, Boolean) -> Unit)?,
    onToggleMissingRead: (String, String, Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val activeOrder = remember(savedOrders, selectedOrderId, adHocSeries) {
        when {
            selectedOrderId != null -> savedOrders.firstOrNull { it.id == selectedOrderId }
            adHocSeries != null -> buildAdHocSeriesReadingOrder(adHocSeries)
            else -> savedOrders.firstOrNull()
        }
    }
    val isSavedOrder = activeOrder != null && savedOrders.any { it.id == activeOrder.id }

    var studioState by remember { mutableStateOf<Pair<ComicReadingOrderDto?, ReadingOrderStudioTab>?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.windowBg),
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isCompact) 14.dp else 24.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val backDesc = stringResource(Res.string.comic_library_back_to_library)
            Row(
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.cardBg)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = backDesc }
                    .clickable(role = Role.Button, onClick = onBack)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(ActionbarIconPack.ChevronLeft, null, tint = colors.icon, modifier = Modifier.size(16.dp))
                if (!isCompact) {
                    Text(
                        text = backDesc,
                        color = colors.text,
                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    )
                }
            }

            Icon(
                imageVector = ComicReadingOrderIcon,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(18.dp),
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activeOrder?.title ?: stringResource(Res.string.comic_reading_order_title),
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(
                        fontSize = if (isCompact) 16.sp else 19.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }

            if (activeOrder != null) {
                val resolvedCount = remember(activeOrder, allLibraryItems) {
                    resolveReadingOrderEntries(activeOrder, allLibraryItems)
                }
                val seriesCnt = remember(resolvedCount) {
                    resolvedCount.map { it.seriesKey }.distinct().size
                }
                val readCnt = remember(resolvedCount) {
                    resolvedCount.count { it.isRead }
                }
                if (!isCompact && resolvedCount.isNotEmpty()) {
                    Text(
                        text = stringResource(
                            Res.string.comic_reading_order_stats,
                            seriesCnt,
                            readCnt,
                            resolvedCount.size,
                        ),
                        color = colors.textMuted,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }

                // Edit or + Spin-off button
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.cardBg)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button) {
                            studioState = activeOrder to ReadingOrderStudioTab.LIBRARY
                        }
                        .padding(horizontal = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = if (isSavedOrder && seriesCnt >= 2) ActionbarIconPack.Pencil else ActionbarIconPack.Plus,
                        contentDescription = null,
                        tint = colors.icon,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = stringResource(
                            if (isSavedOrder && seriesCnt >= 2) Res.string.comic_reading_order_edit
                            else Res.string.comic_reading_order_add_spinoff,
                        ),
                        color = colors.text,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
            }

            if (adHocSeries == null) {
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.accent)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button) {
                            studioState = null to ReadingOrderStudioTab.LIBRARY
                        }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(ActionbarIconPack.Plus, null, tint = colors.onAccent, modifier = Modifier.size(13.dp))
                    Text(
                        text = stringResource(Res.string.comic_reading_order_new_short),
                        color = colors.onAccent,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    )
                }
            }
        }

        // Saved order selector pills (when browsing the hub with 2+ saved orders)
        if (adHocSeries == null && savedOrders.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = if (isCompact) 14.dp else 24.dp)
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (ord in savedOrders) {
                    val selected = ord.id == activeOrder?.id
                    val pillShape = RoundedCornerShape(999.dp)
                    Box(
                        modifier = Modifier
                            .clip(pillShape)
                            .background(
                                if (selected) colors.text.copy(alpha = if (colors.isDark) 0.16f else 0.10f)
                                else colors.cardBg,
                            )
                            .border(
                                1.dp,
                                if (selected) colors.text.copy(alpha = 0.45f) else colors.cardBorder,
                                pillShape,
                            )
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(role = Role.Tab) { onSelectOrder(ord.id) }
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = ord.title,
                            color = if (selected) colors.text else colors.textMuted,
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.dividerSoft),
        )

        if (activeOrder == null) {
            // Empty hub state
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = ComicReadingOrderIcon,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(44.dp),
                    )
                    Text(
                        text = stringResource(Res.string.comic_reading_order_empty_title),
                        color = colors.text,
                        textAlign = TextAlign.Center,
                        style = NoteeStyle().copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        text = stringResource(Res.string.comic_reading_order_empty_subtitle),
                        color = colors.textMuted,
                        textAlign = TextAlign.Center,
                        style = NoteeStyle().copy(fontSize = 13.sp),
                        modifier = Modifier.widthIn(max = 420.dp),
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = { studioState = null to ReadingOrderStudioTab.LIBRARY },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = colors.onAccent,
                            ),
                            shape = RoundedCornerShape(9.dp),
                        ) {
                            Text(
                                text = stringResource(Res.string.comic_reading_order_create_cta),
                                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Bold),
                            )
                        }
                        if (loadNoteTableCandidates != null) {
                            Box(
                                modifier = Modifier
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(colors.cardBg)
                                    .border(1.dp, colors.cardBorder, RoundedCornerShape(9.dp))
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(role = Role.Button) {
                                        studioState = null to ReadingOrderStudioTab.IMPORT
                                    }
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(Res.string.comic_reading_order_import_note_cta),
                                    color = colors.text,
                                    style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }
                    }
                }
            }
        } else {
            val resolvedItems = remember(activeOrder, allLibraryItems) {
                resolveReadingOrderEntries(activeOrder, allLibraryItems)
            }
            val trackLayout = remember(resolvedItems) {
                computeReadingOrderTrackLayout(resolvedItems)
            }
            val tier = remember(trackLayout.seriesRows.size, resolvedItems.size) {
                resolveReadingOrderTier(trackLayout.seriesRows.size, resolvedItems.size)
            }
            val frontierIdx = remember(resolvedItems) { findFrontierIndex(resolvedItems) }
            val playlist = remember(resolvedItems) { resolvedItems.mapNotNull { it.libraryItem } }

            var focusedIdx by remember(activeOrder.id) { mutableIntStateOf(frontierIdx) }
            val clampedFocus = focusedIdx.coerceIn(0, (resolvedItems.lastIndex).coerceAtLeast(0))
            var hoveredIdx by remember(activeOrder.id) { mutableStateOf<Int?>(null) }
            var overviewMode by remember { mutableStateOf(OverviewDisplayMode.COVERS) }
            var detailModalIdx by remember { mutableStateOf<Int?>(null) }

            val stripListState = rememberLazyListState(initialFirstVisibleItemIndex = frontierIdx.coerceAtLeast(0))
            val trackScrollState = rememberScrollState()
            val scope = rememberCoroutineScope()
            val density = LocalDensity.current

            val jumpToIndex: (Int) -> Unit = { target ->
                val safe = target.coerceIn(0, (resolvedItems.lastIndex).coerceAtLeast(0))
                focusedIdx = safe
                scope.launch {
                    stripListState.animateScrollToItem((safe - 1).coerceAtLeast(0))
                }
            }

            val toggleReadForResolved: (ResolvedReadingOrderItem) -> Unit = { target ->
                val nextRead = !target.isRead
                val libItem = target.libraryItem
                if (libItem != null && onToggleOwnedRead != null) {
                    onToggleOwnedRead(libItem, nextRead)
                } else if (isSavedOrder) {
                    onToggleMissingRead(activeOrder.id, target.entry.uid, nextRead)
                }
            }

            // Center initial scroll on frontier for Tier 2 & Tier 3
            LaunchedEffect(activeOrder.id, trackLayout.totalWidthDp) {
                val p = trackLayout.placements.getOrNull(frontierIdx) ?: return@LaunchedEffect
                val targetPx = with(density) { (p.xDp - 240f).coerceAtLeast(0f).dp.roundToPx() }
                trackScrollState.scrollTo(targetPx)
                stripListState.scrollToItem((frontierIdx - 1).coerceAtLeast(0))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = if (isCompact) 14.dp else 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                if (resolvedItems.isNotEmpty()) {
                    // TIER 2 & 3: Plan d'ensemble card
                    if (tier != ComicReadingOrderTier.SHORT_SINGLE) {
                        val isMulti = tier == ComicReadingOrderTier.MULTI_SERIES
                        val readoutItem = hoveredIdx?.let { resolvedItems.getOrNull(it) }
                            ?: resolvedItems.getOrNull(clampedFocus)
                        val cardShape = RoundedCornerShape(14.dp)

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(cardShape)
                                .background(colors.cardBg)
                                .border(1.dp, colors.cardBorder, cardShape),
                        ) {
                            // Card header
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = stringResource(Res.string.comic_reading_order_overview_heading).uppercase(),
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.7.sp,
                                    ),
                                )
                                if (readoutItem != null && !isCompact) {
                                    val readoutParts = buildList {
                                        add("#${readoutItem.position}")
                                        val st = buildString {
                                            append(readoutItem.displaySeries)
                                            val issueLabel = formatReadingOrderIssueLabel(readoutItem.displayIssue)
                                            if (issueLabel.isNotBlank()) append(" $issueLabel")
                                        }
                                        add(st)
                                        add(readoutItem.displayTitle)
                                        if (readoutItem.entry.releaseDateIso.isNotBlank()) {
                                            add(formatReadingOrderDateShort(readoutItem.entry.releaseDateIso))
                                        }
                                    }
                                    Text(
                                        text = readoutParts.joinToString(" · "),
                                        color = colors.text,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = NoteeStyle().copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        modifier = Modifier.weight(1f),
                                    )
                                } else {
                                    Spacer(Modifier.weight(1f))
                                }

                                // Jaquettes | Vue 100 % switcher
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.insetBg)
                                        .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                                        .padding(2.dp),
                                ) {
                                    OverviewModePill(
                                        label = stringResource(Res.string.comic_reading_order_mode_covers),
                                        active = overviewMode == OverviewDisplayMode.COVERS,
                                        onClick = { overviewMode = OverviewDisplayMode.COVERS },
                                    )
                                    OverviewModePill(
                                        label = stringResource(Res.string.comic_reading_order_mode_overview),
                                        active = overviewMode == OverviewDisplayMode.CONDENSED,
                                        onClick = { overviewMode = OverviewDisplayMode.CONDENSED },
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(colors.dividerSoft),
                            )

                            val bannerWidth = if (isCompact) 128.dp else 196.dp
                            val rowH = (trackLayout.coverHeightDp + 16f).dp
                            val headerBandH = 26.dp

                            if (overviewMode == OverviewDisplayMode.COVERS) {
                                // Jaquettes mode: sticky left cover-bleed banners + scrollable greedy track
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    if (isMulti) {
                                        Column(
                                            modifier = Modifier
                                                .width(bannerWidth)
                                                .background(colors.cardBg),
                                        ) {
                                            Spacer(Modifier.height(headerBandH))
                                            for (seriesRow in trackLayout.seriesRows) {
                                                SeriesBannerCell(
                                                    row = seriesRow,
                                                    height = rowH,
                                                    loadCover = loadCover,
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(1.dp)
                                                        .background(colors.dividerSoft.copy(alpha = 0.7f)),
                                                )
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .height(headerBandH + rowH * trackLayout.seriesRows.size)
                                                .background(colors.cardBorder),
                                        )
                                    }

                                    // Scrollable cover track
                                    val extraBottomPad = if (trackLayout.seriesRows.size == 1) 24.dp else 0.dp
                                    val totalH = headerBandH + rowH * trackLayout.seriesRows.size + extraBottomPad
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .horizontalScroll(trackScrollState),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(trackLayout.totalWidthDp.dp)
                                                .height(totalH),
                                        ) {
                                            // Subtle horizontal series lanes
                                            Column(modifier = Modifier.fillMaxSize()) {
                                                Spacer(Modifier.height(headerBandH))
                                                repeat(trackLayout.seriesRows.size) { rIdx ->
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(rowH)
                                                            .background(
                                                                if (rIdx % 2 == 1) colors.text.copy(alpha = 0.02f)
                                                                else Color.Transparent,
                                                            ),
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(1.dp)
                                                            .background(colors.dividerSoft.copy(alpha = 0.6f)),
                                                    )
                                                }
                                            }

                                            // Continuous vertical coral frontier line
                                            val frontierPlacement = trackLayout.placements.getOrNull(frontierIdx)
                                            if (frontierPlacement != null) {
                                                val lineX = (frontierPlacement.xDp + trackLayout.coverWidthDp / 2f).dp
                                                Box(
                                                    modifier = Modifier
                                                        .offset(x = lineX - 1.dp, y = headerBandH - 4.dp)
                                                        .width(2.dp)
                                                        .height(totalH - headerBandH + 4.dp)
                                                        .background(colors.accent.copy(alpha = 0.85f)),
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .offset(x = (lineX - 56.dp).coerceAtLeast(4.dp), y = 4.dp)
                                                        .clip(RoundedCornerShape(999.dp))
                                                        .background(colors.accent)
                                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                                ) {
                                                    Text(
                                                        text = stringResource(
                                                            Res.string.comic_reading_order_you_are_here,
                                                            resolvedItems[frontierIdx].position,
                                                        ),
                                                        color = colors.onAccent,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        style = NoteeStyle().copy(
                                                            fontSize = 9.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            fontFeatureSettings = "tnum",
                                                        ),
                                                    )
                                                }
                                            }

                                            // Placed miniature covers
                                            for (p in trackLayout.placements) {
                                                val item = resolvedItems[p.itemIndex]
                                                val yOffset = headerBandH + rowH * p.seriesRowIndex + 8.dp
                                                val isFocused = p.itemIndex == clampedFocus
                                                val isFrontier = p.itemIndex == frontierIdx
                                                val pivotX = when {
                                                    p.xDp < 28f -> 0.12f
                                                    p.xDp + trackLayout.coverWidthDp > trackLayout.totalWidthDp - 28f -> 0.88f
                                                    else -> 0.5f
                                                }
                                                val pivotY = when {
                                                    trackLayout.seriesRows.size == 1 -> 0.42f
                                                    p.seriesRowIndex == 0 -> 0.22f
                                                    p.seriesRowIndex == trackLayout.seriesRows.lastIndex -> 0.88f
                                                    else -> 0.5f
                                                }
                                                OverviewCoverTile(
                                                    item = item,
                                                    width = trackLayout.coverWidthDp.dp,
                                                    height = trackLayout.coverHeightDp.dp,
                                                    isFocused = isFocused,
                                                    isFrontier = isFrontier,
                                                    transformOrigin = TransformOrigin(pivotX, pivotY),
                                                    loadCover = loadCover,
                                                    onHoverChange = { inside ->
                                                        hoveredIdx = if (inside) p.itemIndex else if (hoveredIdx == p.itemIndex) null else hoveredIdx
                                                    },
                                                    onClick = {
                                                        if (clampedFocus == p.itemIndex) {
                                                            detailModalIdx = p.itemIndex
                                                        } else {
                                                            jumpToIndex(p.itemIndex)
                                                        }
                                                    },
                                                    modifier = Modifier.offset(x = p.xDp.dp, y = yOffset),
                                                )
                                            }
                                        }
                                    }
                                }

                                // Sleek 10dp full-saga scrubber bar
                                ReadingOrderScrubberBar(
                                    trackLayout = trackLayout,
                                    resolvedItems = resolvedItems,
                                    frontierIdx = frontierIdx,
                                    scrollState = trackScrollState,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                )
                            } else {
                                // Vue 100 %: zero-scroll condensed monochrome overview
                                CondensedOverviewMatrix(
                                    trackLayout = trackLayout,
                                    resolvedItems = resolvedItems,
                                    frontierIdx = frontierIdx,
                                    focusedIdx = clampedFocus,
                                    showSeriesLabels = isMulti,
                                    labelWidth = if (isCompact) 110.dp else 172.dp,
                                    onHoverChange = { hoveredIdx = it },
                                    onSelectIndex = { jumpToIndex(it) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                )
                            }
                        }
                    }

                    // Visual Reading Strip (focused control bar + horizontal covers)
                    val focusedItem = resolvedItems[clampedFocus]
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(
                                                if (clampedFocus == frontierIdx) colors.accent
                                                else colors.text.copy(alpha = 0.10f),
                                            )
                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = "#${focusedItem.position} / ${resolvedItems.size}",
                                            color = if (clampedFocus == frontierIdx) colors.onAccent else colors.text,
                                            maxLines = 1,
                                            softWrap = false,
                                            style = NoteeStyle().copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFeatureSettings = "tnum",
                                            ),
                                        )
                                    }
                                    Text(
                                        text = focusedItem.displayTitle,
                                        color = colors.text,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = NoteeStyle().copy(fontSize = 14.5.sp, fontWeight = FontWeight.Bold),
                                    )
                                }
                                val metaLine = buildList {
                                    add(focusedItem.displaySeries)
                                    val issueLabel = formatReadingOrderIssueLabel(focusedItem.displayIssue)
                                    if (issueLabel.isNotBlank()) add(issueLabel)
                                    if (focusedItem.entry.subSeries.isNotBlank()) add(focusedItem.entry.subSeries)
                                    if (focusedItem.entry.releaseDateIso.isNotBlank()) {
                                        add(formatReadingOrderDateShort(focusedItem.entry.releaseDateIso))
                                    }
                                }.joinToString(" · ")
                                Text(
                                    text = metaLine,
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = NoteeStyle().copy(fontSize = 12.sp),
                                )
                            }

                            if (clampedFocus != frontierIdx) {
                                Box(
                                    modifier = Modifier
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.cardBg)
                                        .border(1.dp, colors.accent.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .clickable(role = Role.Button) { jumpToIndex(frontierIdx) }
                                        .padding(horizontal = 11.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(
                                            Res.string.comic_reading_order_jump_frontier,
                                            resolvedItems[frontierIdx].position,
                                        ),
                                        color = colors.accent,
                                        maxLines = 1,
                                        softWrap = false,
                                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                                    )
                                }
                            }

                            val canToggle = (focusedItem.libraryItem != null && onToggleOwnedRead != null) || isSavedOrder
                            if (canToggle) {
                                Box(
                                    modifier = Modifier
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.cardBg)
                                        .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .clickable(role = Role.Button) { toggleReadForResolved(focusedItem) }
                                        .padding(horizontal = 11.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (focusedItem.isRead) Res.string.comic_reading_order_mark_unread
                                            else Res.string.comic_reading_order_mark_read,
                                        ),
                                        color = colors.text,
                                        maxLines = 1,
                                        softWrap = false,
                                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                                    )
                                }
                            }

                            val focusedLib = focusedItem.libraryItem
                            if (focusedLib != null) {
                                Button(
                                    onClick = { onOpenComic(focusedLib, playlist) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.accent,
                                        contentColor = colors.onAccent,
                                    ),
                                    shape = RoundedCornerShape(9.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                    modifier = Modifier.height(34.dp),
                                ) {
                                    Icon(ComicPlayIcon, null, modifier = Modifier.size(12.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(Res.string.comic_reading_order_play),
                                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .border(1.dp, colors.textMuted.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
                                        .padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(Res.string.comic_reading_order_missing_badge),
                                        color = colors.textMuted,
                                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                                    )
                                }
                            }
                        }

                        // Horizontal visual cover strip (larger for Tier 1 short single)
                        val stripCoverW = when {
                            tier == ComicReadingOrderTier.SHORT_SINGLE && !isCompact -> 126.dp
                            tier == ComicReadingOrderTier.SHORT_SINGLE -> 108.dp
                            isCompact -> 104.dp
                            else -> 116.dp
                        }
                        val stripCoverH = (stripCoverW * 1.45f)

                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (tier == ComicReadingOrderTier.SHORT_SINGLE) {
                                // Subtle horizontal rail behind covers for unified single-series timeline
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = stripCoverH / 2f)
                                        .height(2.dp)
                                        .background(colors.dividerSoft),
                                )
                            }
                            LazyRow(
                                state = stripListState,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(vertical = 4.dp),
                            ) {
                                itemsIndexed(resolvedItems, key = { idx, item -> "${idx}_${item.entry.uid}" }) { idx, item ->
                                    ReadingStripCard(
                                        item = item,
                                        width = stripCoverW,
                                        coverHeight = stripCoverH,
                                        isFocused = idx == clampedFocus,
                                        isFrontier = idx == frontierIdx,
                                        loadCover = loadCover,
                                        onClick = {
                                            if (clampedFocus == idx) {
                                                detailModalIdx = idx
                                            } else {
                                                jumpToIndex(idx)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Quick-Detail Dialog
            val activeDetail = detailModalIdx?.let { resolvedItems.getOrNull(it) }
            if (activeDetail != null && detailModalIdx != null) {
                val curIdx = detailModalIdx!!
                ReadingOrderQuickDetailDialog(
                    item = activeDetail,
                    totalCount = resolvedItems.size,
                    hasPrev = curIdx > 0,
                    hasNext = curIdx < resolvedItems.lastIndex,
                    canToggleRead = (activeDetail.libraryItem != null && onToggleOwnedRead != null) || isSavedOrder,
                    loadCover = loadCover,
                    onPrev = {
                        val p = (curIdx - 1).coerceAtLeast(0)
                        detailModalIdx = p
                        jumpToIndex(p)
                    },
                    onNext = {
                        val n = (curIdx + 1).coerceAtMost(resolvedItems.lastIndex)
                        detailModalIdx = n
                        jumpToIndex(n)
                    },
                    onToggleRead = { toggleReadForResolved(activeDetail) },
                    onOpenComic = activeDetail.libraryItem?.let { lib ->
                        {
                            detailModalIdx = null
                            onOpenComic(lib, playlist)
                        }
                    },
                    onDismiss = { detailModalIdx = null },
                )
            }
        }
    }

    val openStudio = studioState
    if (openStudio != null) {
        val (orderToEdit, tab) = openStudio
        ComicReadingOrderStudioDialog(
            initialOrder = orderToEdit,
            initialTab = tab,
            isExistingSavedOrder = orderToEdit != null && savedOrders.any { it.id == orderToEdit.id },
            allSeriesGroups = allSeriesGroups,
            allLibraryItems = allLibraryItems,
            loadCover = loadCover,
            loadNoteTableCandidates = loadNoteTableCandidates,
            onSave = { saved ->
                onSaveOrder(saved)
                onSelectOrder(saved.id)
            },
            onDelete = onDeleteOrder,
            onDismiss = { studioState = null },
        )
    }
}

@Composable
private fun OverviewModePill(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) (if (colors.isDark) colors.cardBg else Color.White) else Color.Transparent)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            color = if (active) colors.text else colors.textMuted,
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            ),
        )
    }
}

@Composable
private fun SeriesBannerCell(
    row: ReadingOrderSeriesRow,
    height: Dp,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
) {
    val colors = Notee.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height),
    ) {
        val cover = row.coverItem
        if (cover != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(96.dp)
                    .fillMaxHeight()
                    .alpha(if (colors.isDark) 0.42f else 0.30f),
            ) {
                ComicCoverArtBox(
                    item = cover,
                    loadCover = loadCover,
                    widthPx = 120,
                    showFallbackTitle = false,
                    cornerRadius = 0.dp,
                    showPaperBevel = false,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                0f to colors.cardBg,
                                0.85f to Color.Transparent,
                            ),
                        ),
                )
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = row.displayName,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Bold),
            )
            Text(
                text = "${row.readCount}/${row.totalCount}",
                color = colors.textMuted,
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
            )
        }
    }
}

@Composable
private fun OverviewCoverTile(
    item: ResolvedReadingOrderItem,
    width: Dp,
    height: Dp,
    isFocused: Boolean,
    isFrontier: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onHoverChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    transformOrigin: TransformOrigin = TransformOrigin.Center,
) {
    val colors = Notee.colors
    val density = LocalDensity.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    LaunchedEffect(isHovered) { onHoverChange(isHovered) }

    val hasArtwork = item.libraryItem != null
    val maxHoverScale = if (hasArtwork) 2.25f else 1.15f
    val hoverScale by animateFloatAsState(
        targetValue = if (isHovered) maxHoverScale else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 480f),
        label = "overviewCoverHoverScale",
    )
    val hoverProgress = ((hoverScale - 1f) / (maxHoverScale - 1f).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)
    val readOverlayAlpha by animateFloatAsState(
        targetValue = if (item.isRead && !isHovered) 1f else 0f,
        animationSpec = tween(150),
        label = "tileReadOverlay",
    )

    val shape = RoundedCornerShape(4.dp)
    val borderColor = when {
        isFrontier || isFocused -> colors.accent
        isHovered -> colors.text.copy(alpha = 0.5f)
        else -> colors.cardBorder
    }
    val borderW = if (isFrontier || isFocused) 2.dp else 1.dp

    Box(
        modifier = modifier
            .zIndex(
                when {
                    isHovered -> 20f
                    hoverScale > 1.02f -> 10f
                    isFrontier || isFocused -> 2f
                    else -> 0f
                },
            )
            .size(width, height)
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = hoverScale
                    scaleY = hoverScale
                    this.transformOrigin = transformOrigin
                    shadowElevation = with(density) { ((if (hasArtwork) 14.dp else 6.dp) * hoverProgress).toPx() }
                    this.shape = shape
                    clip = true
                }
                .background(if (item.isOwned) colors.insetBg else colors.cardBg)
                .border(borderW, borderColor, shape),
        ) {
            val lib = item.libraryItem
            if (lib != null) {
                ComicCoverArtBox(
                    item = lib,
                    loadCover = loadCover,
                    widthPx = 200,
                    showFallbackTitle = false,
                    cornerRadius = 4.dp,
                    showPaperBevel = false,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize().padding(3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = item.displayIssue.ifBlank { "?" },
                        color = colors.textMuted,
                        style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
            }
            if (readOverlayAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.38f * readOverlayAlpha)),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(22.dp)
                        .graphicsLayer {
                            alpha = readOverlayAlpha
                            val s = 0.86f + 0.14f * readOverlayAlpha
                            scaleX = s
                            scaleY = s
                        }
                        .clip(CircleShape)
                        .background(readGreen.copy(alpha = 0.92f))
                        .border(1.dp, Color.White.copy(alpha = 0.88f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(ComicCheckIcon, null, tint = Color.White, modifier = Modifier.size(13.dp))
                }
            }
            // Compact #pos badge
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(2.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 3.dp, vertical = 0.5.dp),
            ) {
                Text(
                    text = "${item.position}",
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle().copy(fontSize = 7.5.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                )
            }
        }
    }
}

@Composable
private fun ReadingOrderScrubberBar(
    trackLayout: ReadingOrderTrackLayout,
    resolvedItems: List<ResolvedReadingOrderItem>,
    frontierIdx: Int,
    scrollState: androidx.compose.foundation.ScrollState,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var isDragging by remember { mutableStateOf(false) }
    var barWidthPx by remember { mutableIntStateOf(1) }

    val activeBoost by animateFloatAsState(
        targetValue = if (isHovered || isDragging) 1f else 0f,
        animationSpec = tween(140),
        label = "scrubberActive",
    )
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)

    val totalTrackPx = with(density) { trackLayout.totalWidthDp.dp.toPx() }.coerceAtLeast(1f)
    val maxScrollPx = scrollState.maxValue.toFloat()
    val viewportFraction = if (maxScrollPx <= 0f) 1f else (totalTrackPx - maxScrollPx).coerceAtLeast(1f) / totalTrackPx
    val thumbStartFraction = if (maxScrollPx <= 0f) 0f else (scrollState.value / totalTrackPx).coerceIn(0f, 1f - viewportFraction)

    val jumpToFraction: (Float) -> Unit = { frac ->
        val desiredCenter = frac.coerceIn(0f, 1f) * totalTrackPx
        val viewportPx = totalTrackPx - maxScrollPx
        val targetScroll = (desiredCenter - viewportPx / 2f).coerceIn(0f, maxScrollPx).toInt()
        scope.launch { scrollState.scrollTo(targetScroll) }
    }

    val barShape = RoundedCornerShape(8.dp)
    Canvas(
        modifier = modifier
            .height(24.dp)
            .clip(barShape)
            .background(colors.insetBg)
            .border(1.dp, colors.cardBorder.copy(alpha = 0.75f), barShape)
            .hoverable(interactionSource)
            .onSizeChanged { barWidthPx = it.width.coerceAtLeast(1) }
            .pointerHoverIcon(PointerIcon.Hand)
            .pointerInput(totalTrackPx, maxScrollPx) {
                detectTapGestures { offset ->
                    jumpToFraction(offset.x / barWidthPx.toFloat())
                }
            }
            .pointerInput(totalTrackPx, maxScrollPx) {
                detectHorizontalDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                ) { change, _ ->
                    change.consume()
                    jumpToFraction(change.position.x / barWidthPx.toFloat())
                }
            },
    ) {
        val w = size.width
        val h = size.height
        val safeTotal = trackLayout.totalWidthDp.coerceAtLeast(1f)
        val rowCount = trackLayout.seriesRows.size.coerceAtLeast(1)

        // Mini staggered item bars across the full saga
        val padV = 4.dp.toPx()
        val usableH = (h - padV * 2f).coerceAtLeast(4f)
        val laneH = (usableH / rowCount).coerceAtLeast(2.5f)
        for (p in trackLayout.placements) {
            if (p.itemIndex == frontierIdx) continue
            val isRead = resolvedItems[p.itemIndex].isRead
            val tx = (p.xDp / safeTotal) * w
            val itemW = ((trackLayout.coverWidthDp / safeTotal) * w).coerceIn(2f, 8f)
            val barY = if (rowCount == 1) padV + 1.dp.toPx() else padV + p.seriesRowIndex * laneH
            val barH = if (rowCount == 1) (usableH - 2.dp.toPx()).coerceAtLeast(4f) else (laneH - 1f).coerceAtLeast(2f)
            drawRoundRect(
                color = if (isRead) readGreen.copy(alpha = 0.70f) else colors.textMuted.copy(alpha = 0.30f),
                topLeft = Offset(tx, barY),
                size = Size(itemW, barH),
                cornerRadius = CornerRadius(1.5f, 1.5f),
            )
        }

        // Reading-window lens [thumbX, thumbX + thumbW]
        val thumbW = (viewportFraction * w).coerceIn(32f, w)
        val thumbX = (thumbStartFraction * w).coerceIn(0f, (w - thumbW).coerceAtLeast(0f))
        val outsideScrim = if (colors.isDark) Color.Black.copy(alpha = 0.42f) else colors.windowBg.copy(alpha = 0.56f)
        if (thumbX > 0f) {
            drawRect(
                color = outsideScrim,
                topLeft = Offset(0f, 0f),
                size = Size(thumbX, h),
            )
        }
        val rightStart = thumbX + thumbW
        if (rightStart < w) {
            drawRect(
                color = outsideScrim,
                topLeft = Offset(rightStart, 0f),
                size = Size(w - rightStart, h),
            )
        }

        // Crisp frontier marker drawn above the outside veil so it stays visible everywhere
        val frontierPlacement = trackLayout.placements.getOrNull(frontierIdx)
        if (frontierPlacement != null) {
            val fw = 2.5.dp.toPx()
            val fInset = 2.dp.toPx()
            val fx = ((frontierPlacement.xDp + trackLayout.coverWidthDp * 0.5f) / safeTotal) * w - fw / 2f
            drawRoundRect(
                color = colors.accent,
                topLeft = Offset(fx.coerceIn(0f, (w - fw).coerceAtLeast(0f)), fInset),
                size = Size(fw, (h - fInset * 2f).coerceAtLeast(2f)),
                cornerRadius = CornerRadius(fw / 2f, fw / 2f),
            )
        }

        // Lens interior tint, border frame, and subtle grip handles
        val lensInset = 1.dp.toPx()
        val lensH = (h - lensInset * 2f).coerceAtLeast(2f)
        val lensCorner = CornerRadius(6.dp.toPx(), 6.dp.toPx())
        drawRoundRect(
            color = colors.accent.copy(alpha = 0.07f + 0.05f * activeBoost),
            topLeft = Offset(thumbX, lensInset),
            size = Size(thumbW, lensH),
            cornerRadius = lensCorner,
        )
        drawRoundRect(
            color = colors.accent.copy(alpha = 0.68f + 0.27f * activeBoost),
            topLeft = Offset(thumbX + lensInset * 0.5f, lensInset),
            size = Size((thumbW - lensInset).coerceAtLeast(2f), lensH),
            cornerRadius = lensCorner,
            style = Stroke(width = (1.5f + 0.5f * activeBoost).dp.toPx()),
        )
        if (thumbW >= 40f) {
            val gripW = 2.dp.toPx()
            val gripH = 10.dp.toPx().coerceAtMost(lensH - 4f)
            val gripY = (h - gripH) / 2f
            val gripInset = 5.dp.toPx()
            val gripColor = colors.accent.copy(alpha = 0.72f + 0.25f * activeBoost)
            drawRoundRect(
                color = gripColor,
                topLeft = Offset(thumbX + gripInset, gripY),
                size = Size(gripW, gripH),
                cornerRadius = CornerRadius(gripW / 2f, gripW / 2f),
            )
            drawRoundRect(
                color = gripColor,
                topLeft = Offset(thumbX + thumbW - gripInset - gripW, gripY),
                size = Size(gripW, gripH),
                cornerRadius = CornerRadius(gripW / 2f, gripW / 2f),
            )
        }
    }
}

@Composable
private fun CondensedOverviewMatrix(
    trackLayout: ReadingOrderTrackLayout,
    resolvedItems: List<ResolvedReadingOrderItem>,
    frontierIdx: Int,
    focusedIdx: Int,
    showSeriesLabels: Boolean,
    labelWidth: Dp,
    onHoverChange: (Int?) -> Unit,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val safeTotal = trackLayout.totalWidthDp.coerceAtLeast(1f)
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for ((rowIdx, row) in trackLayout.seriesRows.withIndex()) {
            val rowPlacements = remember(trackLayout, rowIdx) {
                trackLayout.placements.filter { it.seriesRowIndex == rowIdx }
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (showSeriesLabels) {
                    Text(
                        text = row.displayName,
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.width(labelWidth),
                    )
                }
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.insetBg),
                ) {
                    val trackW = maxWidth
                    val frontierX = trackLayout.placements.getOrNull(frontierIdx)?.let {
                        trackW * ((it.xDp + trackLayout.coverWidthDp / 2f) / safeTotal)
                    }
                    if (frontierX != null) {
                        Box(
                            modifier = Modifier
                                .offset(x = frontierX - 1.dp)
                                .width(2.dp)
                                .fillMaxHeight()
                                .background(colors.accent),
                        )
                    }
                    for (p in rowPlacements) {
                        val item = resolvedItems[p.itemIndex]
                        val isFrontier = p.itemIndex == frontierIdx
                        val isFocused = p.itemIndex == focusedIdx
                        val bx = trackW * (p.xDp / safeTotal)
                        val bw = (trackW * (trackLayout.coverWidthDp / safeTotal)).coerceAtLeast(4.dp)
                        val interactionSource = remember { MutableInteractionSource() }
                        val hovered by interactionSource.collectIsHoveredAsState()
                        LaunchedEffect(hovered) {
                            onHoverChange(if (hovered) p.itemIndex else null)
                        }
                        Box(
                            modifier = Modifier
                                .offset(x = bx, y = if (isFrontier || isFocused) 2.dp else 4.dp)
                                .width(bw)
                                .height(if (isFrontier || isFocused) 16.dp else 12.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    when {
                                        isFrontier -> colors.accent
                                        item.isRead -> colors.text.copy(alpha = 0.42f)
                                        item.isOwned -> colors.text.copy(alpha = 0.14f)
                                        else -> Color.Transparent
                                    },
                                )
                                .border(
                                    1.dp,
                                    when {
                                        isFocused || isFrontier -> colors.accent
                                        item.isMissing -> colors.textMuted.copy(alpha = 0.5f)
                                        else -> Color.Transparent
                                    },
                                    RoundedCornerShape(2.dp),
                                )
                                .hoverable(interactionSource)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(interactionSource = interactionSource, indication = null, role = Role.Button) {
                                    onSelectIndex(p.itemIndex)
                                },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadingStripCard(
    item: ResolvedReadingOrderItem,
    width: Dp,
    coverHeight: Dp,
    isFocused: Boolean,
    isFrontier: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)
    val readOverlayAlpha by animateFloatAsState(
        targetValue = if (item.isRead && !isHovered) 1f else 0f,
        animationSpec = tween(160),
        label = "stripReadOverlay",
    )
    val shape = RoundedCornerShape(7.dp)
    val borderColor = when {
        isFrontier || isFocused -> colors.accent
        else -> colors.cardBorder
    }
    Column(
        modifier = Modifier
            .width(width)
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .width(width)
                .height(coverHeight)
                .clip(shape)
                .background(if (item.isOwned) colors.insetBg else colors.cardBg)
                .border(if (isFrontier || isFocused) 2.dp else 1.dp, borderColor, shape),
        ) {
            val lib = item.libraryItem
            if (lib != null) {
                ComicCoverArtBox(
                    item = lib,
                    loadCover = loadCover,
                    widthPx = 240,
                    cornerRadius = 7.dp,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
                    drawRoundRect(
                        color = colors.textMuted.copy(alpha = 0.45f),
                        style = Stroke(
                            width = 2f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                        ),
                        cornerRadius = CornerRadius(6f, 6f),
                    )
                }
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = item.displayIssue.ifBlank { "?" },
                        color = colors.textMuted,
                        style = NoteeStyle().copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = stringResource(Res.string.comic_reading_order_missing_badge),
                        color = colors.textMuted,
                        textAlign = TextAlign.Center,
                        style = NoteeStyle().copy(fontSize = 9.5.sp),
                    )
                }
            }
            if (readOverlayAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.38f * readOverlayAlpha)),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(44.dp)
                        .graphicsLayer {
                            alpha = readOverlayAlpha
                            val s = 0.86f + 0.14f * readOverlayAlpha
                            scaleX = s
                            scaleY = s
                        }
                        .clip(CircleShape)
                        .background(readGreen.copy(alpha = 0.92f))
                        .border(1.5.dp, Color.White.copy(alpha = 0.88f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(ComicCheckIcon, null, tint = Color.White, modifier = Modifier.size(24.dp))
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (isFrontier) colors.accent else Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 5.dp, vertical = 1.5.dp),
            ) {
                Text(
                    text = "#${item.position}",
                    color = if (isFrontier) colors.onAccent else Color.White,
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle().copy(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                )
            }
        }
        Text(
            text = item.displayTitle,
            color = colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
        )
        val sub = buildList {
            add(item.displaySeries)
            val issueLabel = formatReadingOrderIssueLabel(item.displayIssue)
            if (issueLabel.isNotBlank()) add(issueLabel)
        }.joinToString(" · ")
        Text(
            text = sub,
            color = colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = NoteeStyle().copy(fontSize = 10.sp),
        )
    }
}

@Composable
private fun ReadingOrderQuickDetailDialog(
    item: ResolvedReadingOrderItem,
    totalCount: Int,
    hasPrev: Boolean,
    hasNext: Boolean,
    canToggleRead: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleRead: () -> Unit,
    onOpenComic: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val colors = Notee.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val shape = RoundedCornerShape(16.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .widthIn(max = 480.dp)
                .clip(shape)
                .background(if (colors.isDark) colors.menuBg else colors.cardBg)
                .border(1.dp, colors.cardBorder, shape)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.insetBg)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp)),
                ) {
                    val lib = item.libraryItem
                    if (lib != null) {
                        ComicCoverArtBox(
                            item = lib,
                            loadCover = loadCover,
                            widthPx = 280,
                            cornerRadius = 8.dp,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Text(
                            text = item.displayIssue.ifBlank { "?" },
                            color = colors.textMuted,
                            style = NoteeStyle().copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "#${item.position} / $totalCount",
                            color = colors.accent,
                            style = NoteeStyle().copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                        val closeDesc = stringResource(Res.string.comic_reading_order_action_cancel)
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .semantics { contentDescription = closeDesc }
                                .clickable(role = Role.Button, onClick = onDismiss),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(NoteeIconPack.X, null, tint = colors.icon, modifier = Modifier.size(15.dp))
                        }
                    }
                    Text(
                        text = item.displayTitle,
                        color = colors.text,
                        style = NoteeStyle().copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = buildList {
                            add(item.displaySeries)
                            val issueLabel = formatReadingOrderIssueLabel(item.displayIssue)
                            if (issueLabel.isNotBlank()) add(issueLabel)
                            if (item.entry.releaseDateIso.isNotBlank()) {
                                add(formatReadingOrderDateShort(item.entry.releaseDateIso))
                            }
                        }.joinToString(" · "),
                        color = colors.textMuted,
                        style = NoteeStyle().copy(fontSize = 12.5.sp),
                    )
                    if (item.entry.subSeries.isNotBlank()) {
                        Text(
                            text = item.entry.subSeries,
                            color = colors.textMuted,
                            style = NoteeStyle().copy(fontSize = 12.sp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.insetBg)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                        .alpha(if (hasPrev) 1f else 0.35f)
                        .pointerHoverIcon(if (hasPrev) PointerIcon.Hand else PointerIcon.Default)
                        .clickable(enabled = hasPrev, role = Role.Button, onClick = onPrev),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(ActionbarIconPack.ChevronLeft, null, tint = colors.icon, modifier = Modifier.size(16.dp))
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.insetBg)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                        .alpha(if (hasNext) 1f else 0.35f)
                        .pointerHoverIcon(if (hasNext) PointerIcon.Hand else PointerIcon.Default)
                        .clickable(enabled = hasNext, role = Role.Button, onClick = onNext),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(ActionbarIconPack.ChevronRight, null, tint = colors.icon, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.weight(1f))
                if (canToggleRead) {
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.insetBg)
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(role = Role.Button, onClick = onToggleRead)
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(
                                if (item.isRead) Res.string.comic_reading_order_mark_unread
                                else Res.string.comic_reading_order_mark_read,
                            ),
                            color = colors.text,
                            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
                if (onOpenComic != null) {
                    Button(
                        onClick = onOpenComic,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent,
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        modifier = Modifier.height(34.dp),
                    ) {
                        Icon(ComicPlayIcon, null, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(Res.string.comic_reading_order_play),
                            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }
        }
    }
}

private fun formatReadingOrderIssueLabel(issue: String): String {
    val trimmed = issue.trim()
    if (trimmed.isEmpty()) return ""
    return if (trimmed.first().isDigit()) "T.$trimmed" else trimmed
}
