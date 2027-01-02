package com.melanoxy.noteelus.feature.comic

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items as lazyRowItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlertTriangle
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronRight
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Cloud
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Folder
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SteelBlueColor
import com.melanoxy.noteelus.core.platform.ComicBookSession
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_badge_manga_rtl
import com.melanoxy.noteelus.core.resources.comic_browse_heading
import com.melanoxy.noteelus.core.resources.comic_drive_badge_available
import com.melanoxy.noteelus.core.resources.comic_drive_badge_requested
import com.melanoxy.noteelus.core.resources.comic_drive_badge_uploading
import com.melanoxy.noteelus.core.resources.comic_hidden_hide_series
import com.melanoxy.noteelus.core.resources.comic_hidden_unhide
import com.melanoxy.noteelus.core.resources.comic_info_title
import com.melanoxy.noteelus.core.resources.comic_reading_order_title
import com.melanoxy.noteelus.core.resources.comic_library_back_to_library
import com.melanoxy.noteelus.core.resources.comic_library_edit_metadata
import com.melanoxy.noteelus.core.resources.comic_library_favorite_add
import com.melanoxy.noteelus.core.resources.comic_library_favorite_remove
import com.melanoxy.noteelus.core.resources.comic_library_mark_read
import com.melanoxy.noteelus.core.resources.comic_library_mark_unread
import com.melanoxy.noteelus.core.resources.comic_library_offline_badge
import com.melanoxy.noteelus.core.resources.comic_library_series_continue
import com.melanoxy.noteelus.core.resources.comic_library_series_issues
import com.melanoxy.noteelus.core.resources.comic_library_series_missing_many
import com.melanoxy.noteelus.core.resources.comic_library_series_missing_one
import com.melanoxy.noteelus.core.resources.comic_library_series_progress
import com.melanoxy.noteelus.core.resources.comic_library_series_start
import com.melanoxy.noteelus.core.resources.comic_library_series_total_pages
import com.melanoxy.noteelus.core.resources.comic_library_series_volumes_heading
import com.melanoxy.noteelus.core.resources.comic_library_summary_heading
import com.melanoxy.noteelus.core.resources.comic_library_view_grid
import com.melanoxy.noteelus.core.resources.comic_library_view_list
import com.melanoxy.noteelus.core.resources.comic_library_volume_number
import com.melanoxy.noteelus.core.resources.comic_page_count_short
import com.melanoxy.noteelus.core.resources.comic_progress_page
import com.melanoxy.noteelus.core.resources.comic_read_badge
import com.melanoxy.noteelus.core.resources.comic_reading_order_missing_badge
import com.melanoxy.noteelus.core.resources.comic_similar_empty_story
import com.melanoxy.noteelus.core.resources.comic_similar_empty_visual
import com.melanoxy.noteelus.core.resources.comic_similar_section_heading
import com.melanoxy.noteelus.core.resources.comic_similar_tab_authors
import com.melanoxy.noteelus.core.resources.comic_similar_tab_story
import com.melanoxy.noteelus.core.resources.comic_similar_tab_visual
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto
import com.melanoxy.noteelus.data.search.semantic.ComicSemanticMode
import com.melanoxy.noteelus.data.search.semantic.ComicSimilarSeriesResult
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchBridge
import org.jetbrains.compose.resources.stringResource

private enum class SimilarShelfTab {
    STORY,
    VISUAL,
    SAME_AUTHORS,
}

private enum class SeriesDetailContentMode {
    GRID,
    LIST,
    BROWSE,
}

/**
 * Visual-first Series Detail view backed by [LazyVerticalGrid] so huge series stay smooth while
 * showcasing covers in an atmospheric hero banner and an adaptive cover grid (with a compact
 * List toggle).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ComicSeriesDetailView(
    group: ComicSeriesGroup,
    isCompact: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onBack: () -> Unit,
    onOpenComic: (ComicLibraryItem) -> Unit,
    onToggleFavorite: (ComicLibraryItem, Boolean) -> Unit,
    onEditComic: (ComicLibraryItem) -> Unit,
    onToggleRead: ((ComicLibraryItem, Boolean) -> Unit)? = null,
    onRequestDriveBacking: ((ComicLibraryItem, Boolean) -> Unit)? = null,
    isDriveSignedIn: Boolean = false,
    semanticTargetKey: String? = null,
    allSeriesGroups: List<ComicSeriesGroup> = emptyList(),
    onSearchTag: ((String) -> Unit)? = null,
    onOpenSeries: ((ComicSeriesGroup) -> Unit)? = null,
    onOpenReadingOrder: ((ComicSeriesGroup) -> Unit)? = null,
    hasSavedReadingOrder: Boolean = false,
    matchingReadingOrder: ComicReadingOrderDto? = null,
    openComicSession: (suspend (ComicLibraryItem, (Float) -> Unit) -> ComicBookSession?)? = null,
    onOpenComicAtPage: ((ComicLibraryItem, Int) -> Unit)? = null,
    parentFolderPath: List<String> = emptyList(),
    onNavigateToFolder: ((List<String>) -> Unit)? = null,
    isSeriesHidden: Boolean = false,
    onToggleHideSeries: (() -> Unit)? = null,
) {
    val colors = Notee.colors
    val density = LocalDensity.current
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)
    val favGold = Color(0xFFF59E0B)
    val innerCardBg = if (colors.isDark) colors.menuBg else colors.cardBg
    val readingOrderBlue = SteelBlueColor
    val readingOrderBg = if (hasSavedReadingOrder) {
        readingOrderBlue
    } else {
        innerCardBg.copy(alpha = if (colors.isDark) 0.86f else 0.90f)
    }
    val readingOrderCompactBg = if (hasSavedReadingOrder) {
        readingOrderBlue
    } else {
        innerCardBg.copy(alpha = 0.92f)
    }
    val readingOrderBorder = if (hasSavedReadingOrder) {
        Color.Transparent
    } else {
        colors.cardBorder
    }
    val readingOrderIconTint = if (hasSavedReadingOrder) Color.White else colors.icon
    val readingOrderTextColor = if (hasSavedReadingOrder) Color.White else colors.text
    val segActiveBg = if (colors.isDark) Color.White.copy(alpha = 0.14f) else colors.cardBg
    val progressTrackBg = if (colors.isDark) Color.White.copy(alpha = 0.14f) else colors.insetBg
    val lead = group.leadItem
    val meta = group.mergedMetadata
    val nextItem = group.nextToReadItem
    val isSingleAlbum = group.items.size == 1
    val activeSemanticKey = semanticTargetKey ?: group.uniqueKey
    val isSeriesComplete = group.items.isNotEmpty() && group.readCount == group.items.size
    val padX = if (isCompact) 14.dp else 28.dp
    val padPx = with(density) { padX.roundToPx() }
    val volumeNumberTemplate = stringResource(Res.string.comic_library_volume_number, "%VOL%")
    val volumeFallback: (String) -> String = remember(volumeNumberTemplate) {
        { issueNum -> volumeNumberTemplate.replace("%VOL%", issueNum) }
    }
    val volumeEntries = remember(group, matchingReadingOrder) {
        val roMissing = if (matchingReadingOrder?.includeMissing == true) {
            matchingReadingOrder.entries.filter { it.comicKey == null }
        } else {
            emptyList()
        }
        buildSeriesVolumeEntries(group, roMissing)
    }
    val missingVolumeCount = remember(volumeEntries) {
        volumeEntries.count { it is ComicSeriesVolumeEntry.Missing }
    }

    var seriesContentMode by remember(activeSemanticKey) { mutableStateOf(SeriesDetailContentMode.GRID) }
    var browsedVolumeKey by remember(group.uniqueKey) { mutableStateOf(nextItem.uniqueKey) }

    val comicStats by SemanticSearchBridge.comicStatsFlow.collectAsState()
    val searchableGroups = remember(allSeriesGroups, activeSemanticKey, isSingleAlbum, lead.uniqueKey, group) {
        val currentItemKeys = group.items.mapTo(HashSet(group.items.size)) { it.uniqueKey }
        buildList {
            for (sg in allSeriesGroups) {
                if (sg.isStandaloneBucket) {
                    for (item in sg.items) {
                        val key = "album|${item.uniqueKey}"
                        if (key == activeSemanticKey || item.uniqueKey in currentItemKeys || (isSingleAlbum && item.uniqueKey == lead.uniqueKey)) continue
                        add(
                            ComicSeriesGroup(
                                seriesName = cleanComicDisplayTitle(item.effectiveTitle),
                                isStandaloneBucket = false,
                                items = listOf(item),
                            ),
                        )
                    }
                } else {
                    if (sg.uniqueKey == activeSemanticKey) continue
                    if (sg.items.isNotEmpty() && sg.items.all { it.uniqueKey in currentItemKeys }) continue
                    if (isSingleAlbum && sg.items.size == 1 && sg.leadItem.uniqueKey == lead.uniqueKey) continue
                    add(sg)
                }
            }
        }
    }
    val seriesByKey = remember(searchableGroups) {
        buildMap(searchableGroups.size * 2) {
            for (sg in searchableGroups) {
                put(sg.uniqueKey, sg)
                if (sg.items.size == 1) {
                    put("album|${sg.leadItem.uniqueKey}", sg)
                }
            }
        }
    }
    val sameAuthors = remember(activeSemanticKey, group, searchableGroups) {
        findSameAuthorsSeries(group, searchableGroups, limit = 12)
    }
    var similarStory by remember(activeSemanticKey) { mutableStateOf<List<Pair<ComicSeriesGroup, Float>>>(emptyList()) }
    var similarVisual by remember(activeSemanticKey) { mutableStateOf<List<Pair<ComicSeriesGroup, Float>>>(emptyList()) }
    LaunchedEffect(activeSemanticKey, comicStats.textSeriesCount, seriesByKey) {
        similarStory = if (comicStats.textSeriesCount > 0 && seriesByKey.isNotEmpty()) {
            SemanticSearchBridge.findSimilarComicSeries(
                targetSeriesKey = activeSemanticKey,
                mode = ComicSemanticMode.STORY,
                limit = 12,
            ).mapNotNull { res: ComicSimilarSeriesResult ->
                seriesByKey[res.seriesKey]?.let { it to res.score }
            }
        } else {
            emptyList()
        }
    }
    LaunchedEffect(activeSemanticKey, comicStats.visualSeriesCount, seriesByKey) {
        similarVisual = if (comicStats.visualSeriesCount > 0 && seriesByKey.isNotEmpty()) {
            SemanticSearchBridge.findSimilarComicSeries(
                targetSeriesKey = activeSemanticKey,
                mode = ComicSemanticMode.VISUAL,
                limit = 12,
            ).mapNotNull { res: ComicSimilarSeriesResult ->
                seriesByKey[res.seriesKey]?.let { it to res.score }
            }
        } else {
            emptyList()
        }
    }
    var selectedSimilarTab by remember(activeSemanticKey) { mutableStateOf<SimilarShelfTab?>(null) }
    val activeSimilarTab = selectedSimilarTab ?: when {
        similarStory.isNotEmpty() -> SimilarShelfTab.STORY
        similarVisual.isNotEmpty() -> SimilarShelfTab.VISUAL
        else -> SimilarShelfTab.SAME_AUTHORS
    }

    val ctaLabel = when {
        isSingleAlbum -> {
            if (lead.progress.currentPage > 0 && lead.progress.pageCount > 0 && !lead.progress.isRead) {
                stringResource(
                    Res.string.comic_library_series_continue,
                    "${(lead.progress.currentPage + 1).coerceAtMost(lead.progress.pageCount)}/${lead.progress.pageCount}",
                )
            } else {
                stringResource(Res.string.comic_library_series_start)
            }
        }
        nextItem.readStatus == ComicReadStatus.READING -> {
            val issueLabel = nextItem.effectiveIssueNumber?.let { "#$it" }
                ?: if (nextItem.progress.pageCount > 0) {
                    "${nextItem.progress.currentPage + 1}/${nextItem.progress.pageCount}"
                } else {
                    cleanComicDisplayTitle(nextItem.effectiveTitle)
                }
            stringResource(Res.string.comic_library_series_continue, issueLabel)
        }
        nextItem.effectiveIssueNumber != null ->
            stringResource(Res.string.comic_library_series_continue, "#${nextItem.effectiveIssueNumber}")
        else -> stringResource(Res.string.comic_library_series_start)
    }

    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        onBackCompleted = onBack,
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wideList = maxWidth >= 860.dp
        val gridColumns = if (seriesContentMode != SeriesDetailContentMode.LIST) {
            GridCells.Adaptive(minSize = if (isCompact) 140.dp else 164.dp)
        } else {
            GridCells.Fixed(if (wideList) 2 else 1)
        }

        LazyVerticalGrid(
            columns = gridColumns,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = padX, end = padX, bottom = 36.dp),
            horizontalArrangement = Arrangement.spacedBy(
                if (seriesContentMode != SeriesDetailContentMode.LIST) {
                    if (isCompact) 14.dp else 20.dp
                } else {
                    12.dp
                },
            ),
            verticalArrangement = Arrangement.spacedBy(
                if (seriesContentMode != SeriesDetailContentMode.LIST) {
                    if (isCompact) 18.dp else 24.dp
                } else {
                    10.dp
                },
            ),
        ) {
            // Atmospheric full-bleed Hero Cover Banner
            item(
                key = "series_hero",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .layout { measurable, constraints ->
                            val fullWidth = constraints.maxWidth + padPx * 2
                            val placeable = measurable.measure(
                                constraints.copy(minWidth = fullWidth, maxWidth = fullWidth),
                            )
                            layout(constraints.maxWidth, placeable.height) {
                                placeable.place(-padPx, 0)
                            }
                        },
                ) {
                    ComicBlurredCoverBackdrop(
                        item = lead,
                        loadCover = loadCover,
                        blurRadius = 28.dp,
                        targetAspect = if (isCompact) 1.3f else 3.8f,
                        alpha = if (colors.isDark) 0.34f else 0.26f,
                        widthPx = 180,
                        modifier = Modifier.matchParentSize(),
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to colors.windowBg.copy(alpha = if (colors.isDark) 0.18f else 0.24f),
                                    0.58f to colors.windowBg.copy(alpha = if (colors.isDark) 0.56f else 0.62f),
                                    1.0f to colors.windowBg,
                                ),
                            ),
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = padX, end = padX, top = 16.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        // Back button pill + optional parent collection breadcrumb pills
                        val backShape = RoundedCornerShape(8.dp)
                        val pillBg = innerCardBg.copy(alpha = if (colors.isDark) 0.84f else 0.88f)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .softCardShadow(cornerRadius = 8.dp, isDark = colors.isDark, hoverFraction = 0f, alphaScale = 0.65f)
                                    .clip(backShape)
                                    .background(pillBg)
                                    .border(1.dp, colors.cardBorder, backShape)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(role = Role.Button, onClick = onBack)
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = ActionbarIconPack.ArrowLeft,
                                    contentDescription = null,
                                    tint = colors.text,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = stringResource(Res.string.comic_library_back_to_library),
                                    color = colors.text,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                                )
                            }
                            if (parentFolderPath.isNotEmpty() && onNavigateToFolder != null) {
                                for (index in parentFolderPath.indices) {
                                    val isLast = index == parentFolderPath.lastIndex
                                    val targetPath = parentFolderPath.take(index + 1)
                                    Icon(
                                        imageVector = ActionbarIconPack.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.textMuted,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Row(
                                        modifier = Modifier
                                            .softCardShadow(cornerRadius = 8.dp, isDark = colors.isDark, hoverFraction = 0f, alphaScale = 0.65f)
                                            .clip(backShape)
                                            .background(pillBg)
                                            .border(1.dp, colors.cardBorder, backShape)
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .clickable(role = Role.Button) { onNavigateToFolder(targetPath) }
                                            .padding(horizontal = 11.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = ActionbarIconPack.Folder,
                                            contentDescription = null,
                                            tint = if (isLast) colors.accent else colors.textMuted,
                                            modifier = Modifier.size(13.5.dp),
                                        )
                                        Text(
                                            text = parentFolderPath[index],
                                            color = colors.text,
                                            maxLines = 1,
                                            softWrap = false,
                                            style = NoteeStyle().copy(
                                                fontSize = 12.5.sp,
                                                fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Medium,
                                            ),
                                        )
                                    }
                                }
                            }
                        }

                        // Cover + metadata + desktop CTA row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = if (isCompact) Alignment.Bottom else Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 16.dp else 26.dp),
                        ) {
                            val heroCoverShape = RoundedCornerShape(8.dp)
                            val heroCoverBorder = if (colors.isDark) {
                                Color.White.copy(alpha = 0.16f)
                            } else {
                                Color.Black.copy(alpha = 0.09f)
                            }
                            Box(
                                modifier = Modifier
                                    .width(if (isCompact) 100.dp else 144.dp)
                                    .aspectRatio(2f / 3f)
                                    .softCardShadow(cornerRadius = 8.dp, isDark = colors.isDark, hoverFraction = if (isCompact) 0.1f else 0.45f)
                                    .clip(heroCoverShape)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        role = Role.Button,
                                    ) { onOpenComic(nextItem) },
                            ) {
                                ComicCoverArtBox(
                                    item = lead,
                                    loadCover = loadCover,
                                    widthPx = 360,
                                    cornerRadius = 8.dp,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .border(1.dp, heroCoverBorder, heroCoverShape),
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(if (isCompact) 6.dp else 10.dp),
                            ) {
                                // Badges strip (scrollable fallback on very narrow screens)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    SeriesHeroBadge(
                                        text = lead.format.badgeLabel,
                                        textColor = colors.textMuted,
                                        bold = true,
                                    )
                                    if (group.effectiveManga) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color(0xD9DC2626))
                                                .padding(horizontal = 8.dp, vertical = 3.dp),
                                        ) {
                                            Text(
                                                text = stringResource(Res.string.comic_badge_manga_rtl),
                                                color = Color.White,
                                                maxLines = 1,
                                                softWrap = false,
                                                style = NoteeStyle().copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                                            )
                                        }
                                    }
                                    if (!isSingleAlbum) {
                                        SeriesHeroBadge(
                                            text = stringResource(Res.string.comic_library_series_issues, group.items.size),
                                            textColor = colors.text,
                                        )
                                    }
                                    if (group.totalPageCount > 0) {
                                        SeriesHeroBadge(
                                            text = stringResource(
                                                Res.string.comic_library_series_total_pages,
                                                formatGroupedInt(group.totalPageCount),
                                            ),
                                            textColor = colors.textMuted,
                                        )
                                    }
                                    if (group.isOfflineUnavailable) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color(0xE678350F))
                                                .padding(horizontal = 8.dp, vertical = 3.dp),
                                        ) {
                                            Text(
                                                text = stringResource(Res.string.comic_library_offline_badge),
                                                color = Color(0xFFFEF3C7),
                                                maxLines = 1,
                                                softWrap = false,
                                                style = NoteeStyle().copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = if (isSingleAlbum) cleanComicDisplayTitle(lead.effectiveTitle) else cleanComicDisplayTitle(group.seriesName),
                                    color = colors.text,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    style = NoteeStyle().copy(
                                        fontSize = if (isCompact) 20.sp else 28.sp,
                                        fontWeight = FontWeight.Bold,
                                        lineHeight = if (isCompact) 24.sp else 33.sp,
                                    ),
                                )

                                val authorTags = remember(meta?.writer, meta?.penciller) {
                                    (splitComicMetaTags(meta?.writer) + splitComicMetaTags(meta?.penciller))
                                        .distinctBy { normalizeComicSearchText(it) }
                                }
                                val publisherTag = meta?.publisher?.takeIf(String::isNotBlank)
                                val genreTags = remember(meta?.genre) { splitComicMetaTags(meta?.genre) }
                                val yearLabel = group.yearSpanLabel
                                if (authorTags.isNotEmpty() || publisherTag != null || genreTags.isNotEmpty() || yearLabel != null) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        for (tag in authorTags) {
                                            ClickableSeriesMetaChip(
                                                text = tag,
                                                onClick = onSearchTag?.let { fn -> { fn(tag) } },
                                            )
                                        }
                                        if (publisherTag != null) {
                                            ClickableSeriesMetaChip(
                                                text = publisherTag,
                                                onClick = onSearchTag?.let { fn -> { fn(publisherTag) } },
                                            )
                                        }
                                        if (yearLabel != null) {
                                            Text(
                                                text = yearLabel,
                                                color = colors.textMuted,
                                                maxLines = 1,
                                                softWrap = false,
                                                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                                                modifier = Modifier.align(Alignment.CenterVertically).padding(horizontal = 2.dp),
                                            )
                                        }
                                        for (gTag in genreTags) {
                                            ClickableSeriesMetaChip(
                                                text = gTag,
                                                accentStyle = true,
                                                onClick = onSearchTag?.let { fn -> { fn(gTag) } },
                                            )
                                        }
                                    }
                                }

                                val summary = meta?.summary?.takeIf(String::isNotBlank)
                                if (summary != null && !isCompact) {
                                    Text(
                                        text = summary,
                                        color = colors.text.copy(alpha = 0.80f),
                                        maxLines = if (isSingleAlbum) 8 else 3,
                                        overflow = TextOverflow.Ellipsis,
                                        style = NoteeStyle().copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                                        modifier = Modifier.widthIn(max = 620.dp),
                                    )
                                }

                                if (!isCompact) {
                                    Spacer(Modifier.height(2.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Button(
                                            onClick = { onOpenComic(nextItem) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = colors.accent,
                                                contentColor = colors.onAccent,
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                                            modifier = Modifier.height(40.dp),
                                        ) {
                                            Icon(
                                                imageVector = ComicPlayIcon,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = ctaLabel,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                            )
                                        }
                                        if (isSingleAlbum) {
                                            SingleAlbumProgressPill(
                                                item = lead,
                                                backgroundColor = innerCardBg.copy(alpha = if (colors.isDark) 0.86f else 0.90f),
                                                progressTrackColor = progressTrackBg,
                                                readGreen = readGreen,
                                                onToggleRead = onToggleRead?.let { fn -> { fn(lead, !lead.progress.isRead) } },
                                            )
                                            val favDesc = stringResource(
                                                if (lead.isFavorite) Res.string.comic_library_favorite_remove
                                                else Res.string.comic_library_favorite_add,
                                            )
                                            val favShape = RoundedCornerShape(10.dp)
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(favShape)
                                                    .background(innerCardBg.copy(alpha = if (colors.isDark) 0.86f else 0.90f))
                                                    .border(1.dp, colors.cardBorder, favShape)
                                                    .pointerHoverIcon(PointerIcon.Hand)
                                                    .semantics { contentDescription = favDesc }
                                                    .clickable(role = Role.Button) { onToggleFavorite(lead, !lead.isFavorite) },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = if (lead.isFavorite) ComicStarFilledIcon else ComicStarIcon,
                                                    contentDescription = null,
                                                    tint = if (lead.isFavorite) favGold else colors.icon,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        } else {
                                            SeriesProgressPill(
                                                readCount = group.readCount,
                                                totalCount = group.items.size,
                                                progressFraction = group.progressFraction,
                                                isComplete = isSeriesComplete,
                                                backgroundColor = innerCardBg.copy(alpha = if (colors.isDark) 0.86f else 0.90f),
                                                progressTrackColor = progressTrackBg,
                                                readGreen = readGreen,
                                            )
                                        }
                                        val infoShape = RoundedCornerShape(10.dp)
                                        Row(
                                            modifier = Modifier
                                                .height(40.dp)
                                                .clip(infoShape)
                                                .background(innerCardBg.copy(alpha = if (colors.isDark) 0.86f else 0.90f))
                                                .border(1.dp, colors.cardBorder, infoShape)
                                                .pointerHoverIcon(PointerIcon.Hand)
                                                .clickable(role = Role.Button) { onEditComic(lead) }
                                                .padding(horizontal = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                                        ) {
                                            Icon(
                                                imageVector = ActionbarIconPack.Pencil,
                                                contentDescription = null,
                                                tint = colors.icon,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Text(
                                                text = stringResource(Res.string.comic_info_title),
                                                color = colors.text,
                                                maxLines = 1,
                                                softWrap = false,
                                                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                                            )
                                        }
                                        if (onToggleHideSeries != null) {
                                            val hideDesc = stringResource(
                                                if (isSeriesHidden) Res.string.comic_hidden_unhide
                                                else Res.string.comic_hidden_hide_series,
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(infoShape)
                                                    .background(
                                                        if (isSeriesHidden) colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.14f)
                                                        else innerCardBg.copy(alpha = if (colors.isDark) 0.86f else 0.90f),
                                                    )
                                                    .border(
                                                        1.dp,
                                                        if (isSeriesHidden) colors.accent.copy(alpha = 0.55f) else colors.cardBorder,
                                                        infoShape,
                                                    )
                                                    .pointerHoverIcon(PointerIcon.Hand)
                                                    .semantics { contentDescription = hideDesc }
                                                    .clickable(role = Role.Button, onClick = onToggleHideSeries),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = ComicEyeOffIcon,
                                                    contentDescription = null,
                                                    tint = if (isSeriesHidden) colors.accent else colors.icon,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                        if (onOpenReadingOrder != null && (!isSingleAlbum || hasSavedReadingOrder)) {
                                            Row(
                                                modifier = Modifier
                                                    .height(40.dp)
                                                    .clip(infoShape)
                                                    .background(readingOrderBg)
                                                    .border(1.dp, readingOrderBorder, infoShape)
                                                    .pointerHoverIcon(PointerIcon.Hand)
                                                    .clickable(role = Role.Button) { onOpenReadingOrder(group) }
                                                    .padding(horizontal = 14.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                            ) {
                                                Icon(
                                                    imageVector = ComicReadingOrderIcon,
                                                    contentDescription = null,
                                                    tint = readingOrderIconTint,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                                Text(
                                                    text = stringResource(Res.string.comic_reading_order_title),
                                                    color = readingOrderTextColor,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    style = NoteeStyle().copy(
                                                        fontSize = 12.5.sp,
                                                        fontWeight = if (hasSavedReadingOrder) FontWeight.Bold else FontWeight.SemiBold,
                                                    ),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Compact phone action & progress row below cover+title
                        if (isCompact) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = { onOpenComic(nextItem) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.accent,
                                        contentColor = colors.onAccent,
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                    modifier = Modifier.weight(1f).height(40.dp),
                                ) {
                                    Icon(
                                        imageVector = ComicPlayIcon,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(Modifier.width(7.dp))
                                    Text(
                                        text = ctaLabel,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                    )
                                }
                                if (isSingleAlbum) {
                                    SingleAlbumProgressPill(
                                        item = lead,
                                        backgroundColor = innerCardBg.copy(alpha = 0.92f),
                                        progressTrackColor = progressTrackBg,
                                        readGreen = readGreen,
                                        showBar = false,
                                        onToggleRead = onToggleRead?.let { fn -> { fn(lead, !lead.progress.isRead) } },
                                    )
                                    val favDesc = stringResource(
                                        if (lead.isFavorite) Res.string.comic_library_favorite_remove
                                        else Res.string.comic_library_favorite_add,
                                    )
                                    val favShape = RoundedCornerShape(10.dp)
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(favShape)
                                            .background(innerCardBg.copy(alpha = 0.92f))
                                            .border(1.dp, colors.cardBorder, favShape)
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .semantics { contentDescription = favDesc }
                                            .clickable(role = Role.Button) { onToggleFavorite(lead, !lead.isFavorite) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (lead.isFavorite) ComicStarFilledIcon else ComicStarIcon,
                                            contentDescription = null,
                                            tint = if (lead.isFavorite) favGold else colors.icon,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                } else {
                                    SeriesProgressPill(
                                        readCount = group.readCount,
                                        totalCount = group.items.size,
                                        progressFraction = group.progressFraction,
                                        isComplete = isSeriesComplete,
                                        backgroundColor = innerCardBg.copy(alpha = 0.92f),
                                        progressTrackColor = progressTrackBg,
                                        readGreen = readGreen,
                                        showBar = false,
                                    )
                                }
                                val infoShape = RoundedCornerShape(10.dp)
                                if (onOpenReadingOrder != null && (!isSingleAlbum || hasSavedReadingOrder)) {
                                    val roDesc = stringResource(Res.string.comic_reading_order_title)
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(infoShape)
                                            .background(readingOrderCompactBg)
                                            .border(1.dp, readingOrderBorder, infoShape)
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .semantics { contentDescription = roDesc }
                                            .clickable(role = Role.Button) { onOpenReadingOrder(group) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = ComicReadingOrderIcon,
                                            contentDescription = null,
                                            tint = readingOrderIconTint,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                val compactInfoDesc = stringResource(Res.string.comic_library_edit_metadata)
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(infoShape)
                                        .background(innerCardBg.copy(alpha = 0.92f))
                                        .border(1.dp, colors.cardBorder, infoShape)
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .semantics { contentDescription = compactInfoDesc }
                                        .clickable(role = Role.Button) { onEditComic(lead) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = ActionbarIconPack.Pencil,
                                        contentDescription = null,
                                        tint = colors.icon,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                if (onToggleHideSeries != null) {
                                    val compactHideDesc = stringResource(
                                        if (isSeriesHidden) Res.string.comic_hidden_unhide
                                        else Res.string.comic_hidden_hide_series,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(infoShape)
                                            .background(
                                                if (isSeriesHidden) colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.14f)
                                                else innerCardBg.copy(alpha = 0.92f),
                                            )
                                            .border(
                                                1.dp,
                                                if (isSeriesHidden) colors.accent.copy(alpha = 0.55f) else colors.cardBorder,
                                                infoShape,
                                            )
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .semantics { contentDescription = compactHideDesc }
                                            .clickable(role = Role.Button, onClick = onToggleHideSeries),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = ComicEyeOffIcon,
                                            contentDescription = null,
                                            tint = if (isSeriesHidden) colors.accent else colors.icon,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Compact summary card below hero
            val compactSummary = meta?.summary?.takeIf(String::isNotBlank)
            if (isCompact && compactSummary != null) {
                item(
                    key = "series_summary",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(innerCardBg)
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.comic_library_summary_heading).uppercase(),
                            color = colors.textMuted,
                            style = NoteeStyle().copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                            ),
                        )
                        Text(
                            text = compactSummary,
                            color = colors.text,
                            maxLines = if (isSingleAlbum) 10 else 6,
                            overflow = TextOverflow.Ellipsis,
                            style = NoteeStyle().copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                        )
                    }
                }
            }

            if (isSingleAlbum && openComicSession != null && !lead.isOfflineUnavailable) {
                item(
                    key = "single_album_browse_mosaic",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    ComicBrowseMosaicView(
                        item = lead,
                        isCompact = isCompact,
                        openComicSession = openComicSession,
                        onOpenComicAtPage = { target, pageIdx ->
                            if (onOpenComicAtPage != null) onOpenComicAtPage(target, pageIdx)
                            else onOpenComic(target)
                        },
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }

            if (!isSingleAlbum) {
                // Volumes header with Grille | Liste | Parcourir segmented switcher
                item(
                    key = "series_volumes_header",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(Res.string.comic_library_series_volumes_heading, group.items.size).uppercase(),
                                color = colors.textMuted,
                                style = NoteeStyle().copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.7.sp,
                                ),
                            )
                            if (missingVolumeCount > 0) {
                                val missingLabel = if (missingVolumeCount == 1) {
                                    stringResource(Res.string.comic_library_series_missing_one)
                                } else {
                                    stringResource(Res.string.comic_library_series_missing_many, missingVolumeCount)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(colors.textMuted.copy(alpha = if (colors.isDark) 0.16f else 0.11f))
                                        .border(
                                            0.75.dp,
                                            colors.textMuted.copy(alpha = if (colors.isDark) 0.28f else 0.22f),
                                            RoundedCornerShape(999.dp),
                                        )
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = missingLabel,
                                        color = colors.textMuted,
                                        maxLines = 1,
                                        softWrap = false,
                                        style = NoteeStyle().copy(
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                    )
                                }
                            }
                        }
                        val switchShape = RoundedCornerShape(8.dp)
                        val gridLabel = stringResource(Res.string.comic_library_view_grid)
                        val listLabel = stringResource(Res.string.comic_library_view_list)
                        val browseLabel = stringResource(Res.string.comic_browse_heading)
                        Row(
                            modifier = Modifier
                                .clip(switchShape)
                                .background(colors.insetBg)
                                .border(1.dp, colors.cardBorder, switchShape)
                                .padding(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            SeriesLayoutSegment(
                                active = seriesContentMode == SeriesDetailContentMode.GRID,
                                label = gridLabel,
                                showLabel = !isCompact,
                                icon = ComicPageGridIcon,
                                activeBg = segActiveBg,
                                onClick = { seriesContentMode = SeriesDetailContentMode.GRID },
                            )
                            SeriesLayoutSegment(
                                active = seriesContentMode == SeriesDetailContentMode.LIST,
                                label = listLabel,
                                showLabel = !isCompact,
                                icon = ComicListViewIcon,
                                activeBg = segActiveBg,
                                onClick = { seriesContentMode = SeriesDetailContentMode.LIST },
                            )
                            if (openComicSession != null) {
                                SeriesLayoutSegment(
                                    active = seriesContentMode == SeriesDetailContentMode.BROWSE,
                                    label = browseLabel,
                                    showLabel = !isCompact,
                                    icon = ComicBrowseMosaicIcon,
                                    activeBg = segActiveBg,
                                    onClick = { seriesContentMode = SeriesDetailContentMode.BROWSE },
                                )
                            }
                        }
                    }
                }

                if (seriesContentMode == SeriesDetailContentMode.BROWSE && openComicSession != null) {
                    val selectedBrowseItem = group.items.firstOrNull { it.uniqueKey == browsedVolumeKey } ?: nextItem
                    item(
                        key = "series_browse_mosaic",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            // Compact tome selector strip
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                for ((idx, vol) in group.items.withIndex()) {
                                    val selected = vol.uniqueKey == selectedBrowseItem.uniqueKey
                                    val pillShape = RoundedCornerShape(999.dp)
                                    val chipLabel = vol.effectiveIssueNumber?.let { "#$it" } ?: "#${idx + 1}"
                                    Box(
                                        modifier = Modifier
                                            .clip(pillShape)
                                            .background(
                                                if (selected) colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.14f)
                                                else colors.insetBg,
                                            )
                                            .border(
                                                1.dp,
                                                if (selected) colors.accent else colors.cardBorder,
                                                pillShape,
                                            )
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .clickable(role = Role.Tab) { browsedVolumeKey = vol.uniqueKey }
                                            .padding(horizontal = 11.dp, vertical = 4.dp),
                                    ) {
                                        Text(
                                            text = chipLabel,
                                            color = if (selected) colors.accent else colors.textMuted,
                                            maxLines = 1,
                                            softWrap = false,
                                            style = NoteeStyle().copy(
                                                fontSize = 11.5.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                fontFeatureSettings = "tnum",
                                            ),
                                        )
                                    }
                                }
                            }
                            ComicBrowseMosaicView(
                                item = selectedBrowseItem,
                                isCompact = isCompact,
                                openComicSession = openComicSession,
                                onOpenComicAtPage = { target, pageIdx ->
                                    if (onOpenComicAtPage != null) onOpenComicAtPage(target, pageIdx)
                                    else onOpenComic(target)
                                },
                            )
                        }
                    }
                } else {
                    // Virtualized ordered volume items (Grid covers by default, or compact List cards)
                    items(
                        items = volumeEntries,
                        key = { entry -> entry.uniqueKey },
                        contentType = { entry ->
                            val modeTag = if (seriesContentMode == SeriesDetailContentMode.GRID) "grid" else "list"
                            when (entry) {
                                is ComicSeriesVolumeEntry.Owned -> "owned_$modeTag"
                                is ComicSeriesVolumeEntry.Missing -> "missing_$modeTag"
                            }
                        },
                    ) { entry ->
                        when (entry) {
                            is ComicSeriesVolumeEntry.Owned -> {
                                val issue = entry.item
                                if (seriesContentMode == SeriesDetailContentMode.GRID) {
                                    val caption = remember(
                                        issue.uniqueKey,
                                        issue.effectiveTitle,
                                        issue.effectiveIssueNumber,
                                        issue.effectiveMetadata?.year,
                                        group.seriesName,
                                        volumeFallback,
                                    ) {
                                        buildSeriesVolumeCaption(issue, group.seriesName, volumeFallback)
                                    }
                                    ComicSeriesVolumeTile(
                                        issue = issue,
                                        caption = caption,
                                        isActiveReading = issue.uniqueKey == nextItem.uniqueKey &&
                                            issue.readStatus == ComicReadStatus.READING,
                                        isCompact = isCompact,
                                        readGreen = readGreen,
                                        favGold = favGold,
                                        loadCover = loadCover,
                                        onOpen = { onOpenComic(issue) },
                                        onToggleFavorite = { onToggleFavorite(issue, !issue.isFavorite) },
                                        onEdit = { onEditComic(issue) },
                                        onBrowse = if (openComicSession != null && !issue.isOfflineUnavailable) {
                                            {
                                                browsedVolumeKey = issue.uniqueKey
                                                seriesContentMode = SeriesDetailContentMode.BROWSE
                                            }
                                        } else null,
                                    )
                                } else {
                                    ComicSeriesVolumeListCard(
                                        issue = issue,
                                        innerCardBg = innerCardBg,
                                        progressTrackBg = progressTrackBg,
                                        readGreen = readGreen,
                                        favGold = favGold,
                                        loadCover = loadCover,
                                        onOpen = { onOpenComic(issue) },
                                        onToggleFavorite = { onToggleFavorite(issue, !issue.isFavorite) },
                                        onEdit = { onEditComic(issue) },
                                        onBrowse = if (openComicSession != null && !issue.isOfflineUnavailable) {
                                            {
                                                browsedVolumeKey = issue.uniqueKey
                                                seriesContentMode = SeriesDetailContentMode.BROWSE
                                            }
                                        } else null,
                                    )
                                }
                            }
                            is ComicSeriesVolumeEntry.Missing -> {
                                if (seriesContentMode == SeriesDetailContentMode.GRID) {
                                    ComicSeriesMissingVolumeTile(
                                        entry = entry,
                                        volumeFallback = volumeFallback,
                                    )
                                } else {
                                    ComicSeriesMissingVolumeListCard(
                                        entry = entry,
                                        volumeFallback = volumeFallback,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // "Dans le même esprit" recommendation shelf (Story / Art Style / Same Authors)
            val showSimilarShelf = onOpenSeries != null &&
                (sameAuthors.isNotEmpty() || comicStats.hasAnyVectors || similarStory.isNotEmpty() || similarVisual.isNotEmpty())
            if (showSimilarShelf) {
                item(
                    key = "series_similar_shelf",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(Res.string.comic_similar_section_heading).uppercase(),
                                color = colors.textMuted,
                                style = NoteeStyle().copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.7.sp,
                                ),
                            )
                            val tabs = buildList {
                                if (similarStory.isNotEmpty() || comicStats.textSeriesCount > 0) {
                                    add(SimilarShelfTab.STORY to Res.string.comic_similar_tab_story)
                                }
                                if (similarVisual.isNotEmpty() || comicStats.visualSeriesCount > 0) {
                                    add(SimilarShelfTab.VISUAL to Res.string.comic_similar_tab_visual)
                                }
                                if (sameAuthors.isNotEmpty()) {
                                    add(SimilarShelfTab.SAME_AUTHORS to Res.string.comic_similar_tab_authors)
                                }
                            }
                            if (tabs.size > 1) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    for ((tab, labelRes) in tabs) {
                                        val selected = activeSimilarTab == tab
                                        val tabShape = RoundedCornerShape(999.dp)
                                        Box(
                                            modifier = Modifier
                                                .clip(tabShape)
                                                .background(
                                                    if (selected) colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.14f)
                                                    else colors.insetBg,
                                                )
                                                .border(
                                                    1.dp,
                                                    if (selected) colors.accent.copy(alpha = 0.50f) else colors.cardBorder,
                                                    tabShape,
                                                )
                                                .pointerHoverIcon(PointerIcon.Hand)
                                                .clickable(role = Role.Tab) { selectedSimilarTab = tab }
                                                .padding(horizontal = 11.dp, vertical = 5.dp),
                                        ) {
                                            Text(
                                                text = stringResource(labelRes),
                                                color = if (selected) colors.accent else colors.textMuted,
                                                maxLines = 1,
                                                softWrap = false,
                                                style = NoteeStyle().copy(
                                                    fontSize = 11.5.sp,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        val shownCards: List<Pair<ComicSeriesGroup, Float?>> = when (activeSimilarTab) {
                            SimilarShelfTab.STORY -> similarStory.map { it.first to it.second }
                            SimilarShelfTab.VISUAL -> similarVisual.map { it.first to it.second }
                            SimilarShelfTab.SAME_AUTHORS -> sameAuthors.map { it to null }
                        }

                        if (shownCards.isEmpty()) {
                            val emptyMsgRes = if (activeSimilarTab == SimilarShelfTab.VISUAL) {
                                Res.string.comic_similar_empty_visual
                            } else {
                                Res.string.comic_similar_empty_story
                            }
                            Text(
                                text = stringResource(emptyMsgRes),
                                color = colors.textMuted,
                                style = NoteeStyle().copy(fontSize = 12.sp),
                            )
                        } else {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                contentPadding = PaddingValues(vertical = 4.dp),
                            ) {
                                lazyRowItems(shownCards, key = { (sg, _) -> "sim_${activeSimilarTab.name}_${sg.uniqueKey}" }) { (sg, score) ->
                                    SimilarSeriesMiniCard(
                                        group = sg,
                                        similarityScore = score,
                                        loadCover = loadCover,
                                        onClick = { onOpenSeries(sg) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClickableSeriesMetaChip(
    text: String,
    accentStyle: Boolean = false,
    onClick: (() -> Unit)?,
) {
    val colors = Notee.colors
    val shape = RoundedCornerShape(999.dp)
    val bg = when {
        accentStyle -> colors.accent.copy(alpha = if (colors.isDark) 0.18f else 0.11f)
        colors.isDark -> Color.White.copy(alpha = 0.09f)
        else -> Color.Black.copy(alpha = 0.05f)
    }
    val border = when {
        accentStyle -> colors.accent.copy(alpha = 0.35f)
        colors.isDark -> Color.White.copy(alpha = 0.10f)
        else -> Color.Black.copy(alpha = 0.06f)
    }
    Box(
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .then(
                if (onClick != null) {
                    Modifier.pointerHoverIcon(PointerIcon.Hand).clickable(role = Role.Button, onClick = onClick)
                } else Modifier,
            )
            .padding(horizontal = 9.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            color = if (accentStyle) colors.accent else colors.text,
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
        )
    }
}

@Composable
private fun SimilarSeriesMiniCard(
    group: ComicSeriesGroup,
    similarityScore: Float?,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    val shape = RoundedCornerShape(6.dp)
    Column(
        modifier = Modifier
            .width(116.dp)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .softCardShadow(cornerRadius = 6.dp, isDark = colors.isDark, hoverFraction = 0.1f, alphaScale = 0.75f)
                .clip(shape),
        ) {
            ComicCoverArtBox(
                item = group.leadItem,
                loadCover = loadCover,
                widthPx = 220,
                cornerRadius = 6.dp,
                modifier = Modifier.fillMaxSize(),
            )
            if (similarityScore != null) {
                val pct = (similarityScore * 100f).toInt().coerceIn(1, 99)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = "$pct%",
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(1.dp, colors.cardBorder.copy(alpha = 0.65f), shape),
            )
        }
        Text(
            text = cleanComicDisplayTitle(group.seriesName),
            color = colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
        )
    }
}

@Composable
private fun SeriesHeroBadge(
    text: String,
    textColor: Color,
    bold: Boolean = false,
) {
    val colors = Notee.colors
    val badgeBg = if (colors.isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.055f)
    val badgeBorder = if (colors.isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(badgeBg)
            .border(1.dp, badgeBorder, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            color = textColor,
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(
                fontSize = 10.5.sp,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
        )
    }
}

@Composable
private fun SeriesProgressPill(
    readCount: Int,
    totalCount: Int,
    progressFraction: Float,
    isComplete: Boolean,
    backgroundColor: Color,
    progressTrackColor: Color,
    readGreen: Color,
    showBar: Boolean = true,
) {
    val colors = Notee.colors
    val pillShape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .height(40.dp)
            .clip(pillShape)
            .background(backgroundColor)
            .border(1.dp, colors.cardBorder, pillShape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (showBar) {
            Box(
                modifier = Modifier
                    .width(100.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(progressTrackColor),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (isComplete) readGreen else colors.accent),
                )
            }
        }
        Text(
            text = stringResource(Res.string.comic_library_series_progress, readCount, totalCount),
            color = if (isComplete) readGreen else colors.text,
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
        )
    }
}

@Composable
private fun SingleAlbumProgressPill(
    item: ComicLibraryItem,
    backgroundColor: Color,
    progressTrackColor: Color,
    readGreen: Color,
    showBar: Boolean = true,
    onToggleRead: (() -> Unit)? = null,
) {
    val colors = Notee.colors
    val pillShape = RoundedCornerShape(10.dp)
    val isRead = item.progress.isRead
    val isReading = !isRead && item.progress.currentPage > 0 && item.progress.pageCount > 0
    val labelText = when {
        isRead -> stringResource(Res.string.comic_read_badge)
        isReading -> stringResource(
            Res.string.comic_progress_page,
            (item.progress.currentPage + 1).coerceAtMost(item.progress.pageCount),
            item.progress.pageCount,
        )
        else -> stringResource(Res.string.comic_library_mark_read)
    }
    val actionDesc = stringResource(
        if (isRead) Res.string.comic_library_mark_unread else Res.string.comic_library_mark_read,
    )
    Row(
        modifier = Modifier
            .height(40.dp)
            .clip(pillShape)
            .background(backgroundColor)
            .border(1.dp, if (isRead) readGreen.copy(alpha = 0.45f) else colors.cardBorder, pillShape)
            .then(
                if (onToggleRead != null) {
                    Modifier
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics { contentDescription = actionDesc }
                        .clickable(role = Role.Button, onClick = onToggleRead)
                } else Modifier,
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (isRead) {
            Icon(
                imageVector = ComicCheckIcon,
                contentDescription = null,
                tint = readGreen,
                modifier = Modifier.size(14.dp),
            )
        } else if (isReading && showBar) {
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(progressTrackColor),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(item.progress.progressFraction.coerceIn(0f, 1f))
                        .clip(RoundedCornerShape(3.dp))
                        .background(colors.accent),
                )
            }
        }
        Text(
            text = labelText,
            color = if (isRead) readGreen else colors.text,
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
        )
    }
}

@Composable
private fun SeriesLayoutSegment(
    active: Boolean,
    label: String,
    showLabel: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    activeBg: Color,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    val segShape = RoundedCornerShape(6.dp)
    Row(
        modifier = Modifier
            .height(26.dp)
            .then(
                if (active && !colors.isDark) {
                    Modifier.softCardShadow(cornerRadius = 6.dp, isDark = false, hoverFraction = 0f, alphaScale = 0.45f)
                } else {
                    Modifier
                },
            )
            .clip(segShape)
            .background(if (active) activeBg else Color.Transparent)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = if (showLabel) 10.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) colors.text else colors.textMuted,
            modifier = Modifier.size(13.dp),
        )
        if (showLabel) {
            Text(
                text = label,
                color = if (active) colors.text else colors.textMuted,
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(
                    fontSize = 11.5.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                ),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ComicSeriesVolumeTile(
    issue: ComicLibraryItem,
    caption: ComicVolumeCaption,
    isActiveReading: Boolean,
    isCompact: Boolean,
    readGreen: Color,
    favGold: Color,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onEdit: () -> Unit,
    onBrowse: (() -> Unit)? = null,
) {
    val colors = Notee.colors
    val interactionSource = remember { MutableInteractionSource() }
    val hoverState = rememberComicHoverState(interactionSource, enterDurationMs = 160, exitDurationMs = 140)
    val isOffline = issue.isOfflineUnavailable

    val coverShape = RoundedCornerShape(6.dp)
    val idleBorderColor = if (isActiveReading) colors.accent.copy(alpha = 0.78f) else colors.cardBorder.copy(alpha = 0.72f)
    val hoverBorderColor = when {
        isActiveReading -> colors.accent.copy(alpha = 0.78f)
        isOffline -> colors.textMuted.copy(alpha = 0.45f)
        else -> colors.accent.copy(alpha = 0.78f)
    }
    val editDesc = stringResource(Res.string.comic_library_edit_metadata)
    val favDesc = stringResource(
        if (issue.isFavorite) Res.string.comic_library_favorite_remove else Res.string.comic_library_favorite_add,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .pointerHoverIcon(if (isOffline) PointerIcon.Default else PointerIcon.Hand)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onOpen,
                    onLongClick = onEdit,
                ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val liftDp = if (isOffline) -1f else -4f
                        translationY = (liftDp * hoverState.progress.value).dp.toPx()
                    }
                    .softCardShadow(
                        cornerRadius = 6.dp,
                        isDark = colors.isDark,
                        hoverFractionProvider = {
                            val hf = hoverState.progress.value
                            if (isOffline) hf * 0.35f else hf
                        },
                    )
                    .clip(coverShape),
            ) {
            ComicCoverArtBox(
                item = issue,
                loadCover = loadCover,
                widthPx = 300,
                cornerRadius = 6.dp,
                isOffline = isOffline,
                modifier = Modifier.fillMaxSize(),
            )

            if (issue.progress.isRead) {
                ComicReadFiligreeOverlay(
                    alphaProvider = { 1f - hoverState.progress.value },
                    ringSize = 44.dp,
                    strokeWidth = 1.6.dp,
                )
            }

            // Top-left frosted dark #N badge
            issue.effectiveIssueNumber?.let { num ->
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(5.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "#$num",
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
            }

            // Top-right state / hover action badges (isolated scope so hover never recomposes cover art)
            SeriesVolumeTopRightBadges(
                isHoveredState = hoverState.isHovered,
                isCompact = isCompact,
                isFavorite = issue.isFavorite,
                favGold = favGold,
                favDesc = favDesc,
                editDesc = editDesc,
                onBrowse = onBrowse,
                onToggleFavorite = onToggleFavorite,
                onEdit = onEdit,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
            )

            // Offline / Drive backing badge
            if (issue.driveBackingState == ComicDriveBackingState.UPLOADING) {
                val pct = ((issue.driveUploadProgress ?: 0f) * 100f).toInt().coerceIn(0, 99)
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 6.dp, end = 6.dp, bottom = 8.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.Black.copy(alpha = 0.76f))
                        .border(0.75.dp, colors.accent.copy(alpha = 0.55f), RoundedCornerShape(5.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = ActionbarIconPack.Cloud,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(10.dp),
                    )
                    Text(
                        text = stringResource(Res.string.comic_drive_badge_uploading, pct),
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                    )
                }
            } else if (issue.driveBackingState == ComicDriveBackingState.AVAILABLE) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 6.dp, end = 6.dp, bottom = 8.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = ActionbarIconPack.Cloud,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(10.dp),
                    )
                    Text(
                        text = stringResource(Res.string.comic_drive_badge_available),
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
            } else if (issue.isOfflineUnavailable && issue.driveBackingState == ComicDriveBackingState.REQUESTED) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 6.dp, end = 6.dp, bottom = 8.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xE61E3A5F))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = ActionbarIconPack.Cloud,
                        contentDescription = null,
                        tint = Color(0xFFBAE6FD),
                        modifier = Modifier.size(10.dp),
                    )
                    Text(
                        text = stringResource(Res.string.comic_drive_badge_requested),
                        color = Color(0xFFE0F2FE),
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
            } else if (issue.isOfflineUnavailable) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 6.dp, end = 6.dp, bottom = 8.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xE678350F))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = ActionbarIconPack.AlertTriangle,
                        contentDescription = null,
                        tint = Color(0xFFFDE68A),
                        modifier = Modifier.size(10.dp),
                    )
                    Text(
                        text = stringResource(Res.string.comic_library_offline_badge),
                        color = Color(0xFFFEF3C7),
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
            }

            // Flush razor-thin progress strip along bottom edge
            val frac = issue.progress.progressFraction
            if (frac > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.Black.copy(alpha = 0.46f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(frac)
                            .background(if (issue.progress.isRead) readGreen else colors.accent),
                    )
                }
            }

            Spacer(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        val hovered = hoverState.isHovered.value
                        val strokePx = (if (hovered || isActiveReading) 1.5.dp else 1.dp).toPx()
                        val half = strokePx / 2f
                        val corner = (6.dp.toPx() - half).coerceAtLeast(1f)
                        drawRoundRect(
                            color = if (hovered) hoverBorderColor else idleBorderColor,
                            topLeft = Offset(half, half),
                            size = Size(size.width - strokePx, size.height - strokePx),
                            cornerRadius = CornerRadius(corner, corner),
                            style = Stroke(width = strokePx),
                        )
                    },
            )
        }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = caption.primaryTitle,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            when {
                issue.progress.isRead -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(Res.string.comic_read_badge),
                            color = readGreen,
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                        if (issue.progress.pageCount > 0) {
                            Text(
                                text = " · ${stringResource(Res.string.comic_page_count_short, issue.progress.pageCount)}",
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = NoteeStyle().copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        }
                    }
                }
                issue.progress.currentPage > 0 && issue.progress.pageCount > 0 -> {
                    Text(
                        text = stringResource(
                            Res.string.comic_progress_page,
                            (issue.progress.currentPage + 1).coerceAtMost(issue.progress.pageCount),
                            issue.progress.pageCount,
                        ),
                        color = colors.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = NoteeStyle().copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
                else -> {
                    val parts = buildList {
                        if (issue.progress.pageCount > 0) {
                            add(stringResource(Res.string.comic_page_count_short, issue.progress.pageCount))
                        } else {
                            add(issue.format.badgeLabel)
                        }
                        if (caption.year != null) add(caption.year.toString())
                    }
                    Text(
                        text = parts.joinToString(" · "),
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = NoteeStyle().copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun ComicSeriesVolumeListCard(
    issue: ComicLibraryItem,
    innerCardBg: Color,
    progressTrackBg: Color,
    readGreen: Color,
    favGold: Color,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onEdit: () -> Unit,
    onBrowse: (() -> Unit)? = null,
) {
    val colors = Notee.colors
    val interactionSource = remember { MutableInteractionSource() }
    val hoverState = rememberComicHoverState(interactionSource, enterDurationMs = 120, exitDurationMs = 100)
    val isOffline = issue.isOfflineUnavailable
    val cardShape = RoundedCornerShape(10.dp)
    val idleBorderColor = colors.cardBorder
    val hoveredBorderColor = if (isOffline) colors.textMuted.copy(alpha = 0.45f) else colors.accent.copy(alpha = 0.55f)
    val editDesc = stringResource(Res.string.comic_library_edit_metadata)
    val favDesc = stringResource(
        if (issue.isFavorite) Res.string.comic_library_favorite_remove else Res.string.comic_library_favorite_add,
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(innerCardBg)
            .drawWithContent {
                drawContent()
                val strokePx = 1.dp.toPx()
                val half = strokePx / 2f
                val corner = (10.dp.toPx() - half).coerceAtLeast(1f)
                drawRoundRect(
                    color = if (hoverState.isHovered.value) hoveredBorderColor else idleBorderColor,
                    topLeft = Offset(half, half),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    cornerRadius = CornerRadius(corner, corner),
                    style = Stroke(width = strokePx),
                )
            }
            .pointerHoverIcon(if (isOffline) PointerIcon.Default else PointerIcon.Hand)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onOpen,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ComicCoverArtBox(
            item = issue,
            loadCover = loadCover,
            widthPx = 140,
            showFallbackTitle = false,
            cornerRadius = 5.dp,
            isOffline = isOffline,
            modifier = Modifier.width(48.dp).aspectRatio(2f / 3f),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            val titleDisplay = cleanComicDisplayTitle(issue.effectiveTitle)
            val prefix = issue.effectiveIssueNumber?.let { "#$it  " }.orEmpty()
            Text(
                text = "$prefix$titleDisplay",
                color = colors.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, lineHeight = 17.sp),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 160.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(progressTrackBg),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(issue.progress.progressFraction)
                            .background(if (issue.progress.isRead) readGreen else colors.accent),
                    )
                }
                val statusText = when {
                    issue.progress.isRead -> stringResource(Res.string.comic_read_badge)
                    issue.progress.currentPage > 0 && issue.progress.pageCount > 0 ->
                        stringResource(
                            Res.string.comic_progress_page,
                            (issue.progress.currentPage + 1).coerceAtMost(issue.progress.pageCount),
                            issue.progress.pageCount,
                        )
                    issue.progress.pageCount > 0 ->
                        stringResource(Res.string.comic_page_count_short, issue.progress.pageCount)
                    else -> issue.format.badgeLabel
                }
                Text(
                    text = statusText,
                    color = if (issue.progress.isRead) readGreen else colors.textMuted,
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                )
            }
        }
        if (onBrowse != null) {
            val browseDesc = stringResource(Res.string.comic_browse_heading)
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = browseDesc }
                    .clickable(role = Role.Button, onClick = onBrowse),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = ComicBrowseMosaicIcon,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .pointerHoverIcon(PointerIcon.Hand)
                .semantics { contentDescription = favDesc }
                .clickable(role = Role.Button, onClick = onToggleFavorite),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (issue.isFavorite) ComicStarFilledIcon else ComicStarIcon,
                contentDescription = null,
                tint = if (issue.isFavorite) favGold else colors.textMuted,
                modifier = Modifier.size(17.dp),
            )
        }
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .pointerHoverIcon(PointerIcon.Hand)
                .semantics { contentDescription = editDesc }
                .clickable(role = Role.Button, onClick = onEdit),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = ActionbarIconPack.Pencil,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
private fun ComicSeriesMissingVolumeTile(
    entry: ComicSeriesVolumeEntry.Missing,
    volumeFallback: (String) -> String,
) {
    val colors = Notee.colors
    val coverShape = RoundedCornerShape(6.dp)
    val fillBg = colors.insetBg.copy(alpha = if (colors.isDark) 0.55f else 0.72f)
    val dashColor = colors.textMuted.copy(alpha = if (colors.isDark) 0.36f else 0.42f)
    val badgeBg = colors.textMuted.copy(alpha = if (colors.isDark) 0.22f else 0.14f)
    val missingLabel = stringResource(Res.string.comic_reading_order_missing_badge)
    val primaryTitle = entry.titleHint?.takeIf { it.isNotBlank() } ?: volumeFallback(entry.issueNumber.toString())

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(coverShape)
                .background(fillBg),
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(1.dp)) {
                val strokePx = 1.5.dp.toPx()
                val dashPx = 6.dp.toPx()
                val gapPx = 4.dp.toPx()
                val rPx = 5.dp.toPx()
                drawRoundRect(
                    color = dashColor,
                    style = Stroke(
                        width = strokePx,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashPx, gapPx), 0f),
                    ),
                    cornerRadius = CornerRadius(rPx, rPx),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(badgeBg)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "#${entry.issueNumber}",
                    color = colors.textMuted,
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle().copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                )
            }
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "#${entry.issueNumber}",
                    color = colors.textMuted.copy(alpha = 0.62f),
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle().copy(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                )
                Text(
                    text = missingLabel,
                    color = colors.textMuted.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = primaryTitle,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            Text(
                text = missingLabel,
                color = colors.textMuted.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
        }
    }
}

@Composable
private fun ComicSeriesMissingVolumeListCard(
    entry: ComicSeriesVolumeEntry.Missing,
    volumeFallback: (String) -> String,
) {
    val colors = Notee.colors
    val cardShape = RoundedCornerShape(10.dp)
    val fillBg = colors.insetBg.copy(alpha = if (colors.isDark) 0.55f else 0.72f)
    val dashColor = colors.textMuted.copy(alpha = if (colors.isDark) 0.36f else 0.42f)
    val missingLabel = stringResource(Res.string.comic_reading_order_missing_badge)
    val primaryTitle = entry.titleHint?.takeIf { it.isNotBlank() } ?: volumeFallback(entry.issueNumber.toString())

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(fillBg)
            .border(1.dp, colors.cardBorder.copy(alpha = 0.7f), cardShape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .width(48.dp)
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(5.dp))
                .background(colors.insetBg),
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(1.dp)) {
                val strokePx = 1.dp.toPx()
                val dashPx = 4.dp.toPx()
                val gapPx = 3.dp.toPx()
                val rPx = 4.dp.toPx()
                drawRoundRect(
                    color = dashColor,
                    style = Stroke(
                        width = strokePx,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashPx, gapPx), 0f),
                    ),
                    cornerRadius = CornerRadius(rPx, rPx),
                )
            }
            Text(
                text = "#${entry.issueNumber}",
                color = colors.textMuted.copy(alpha = 0.70f),
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                modifier = Modifier.align(Alignment.Center),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "#${entry.issueNumber}  $primaryTitle",
                color = colors.textMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, lineHeight = 17.sp),
            )
            Text(
                text = missingLabel,
                color = colors.textMuted.copy(alpha = 0.78f),
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
            )
        }
    }
}

@Composable
private fun SeriesVolumeTopRightBadges(
    isHoveredState: State<Boolean>,
    isCompact: Boolean,
    isFavorite: Boolean,
    favGold: Color,
    favDesc: String,
    editDesc: String,
    onBrowse: (() -> Unit)?,
    onToggleFavorite: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isHovered = isHoveredState.value
    when {
        !isCompact && isHovered -> {
            val browseDesc = stringResource(Res.string.comic_browse_heading)
            Row(
                modifier = modifier,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBrowse != null) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.70f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .semantics { contentDescription = browseDesc }
                            .clickable(role = Role.Button, onClick = onBrowse),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = ComicBrowseMosaicIcon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.70f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics { contentDescription = favDesc }
                        .clickable(role = Role.Button, onClick = onToggleFavorite),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isFavorite) ComicStarFilledIcon else ComicStarIcon,
                        contentDescription = null,
                        tint = if (isFavorite) favGold else Color.White,
                        modifier = Modifier.size(12.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.70f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics { contentDescription = editDesc }
                        .clickable(role = Role.Button, onClick = onEdit),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = ActionbarIconPack.Dots,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
        isFavorite -> {
            Box(
                modifier = modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.72f))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = favDesc }
                    .clickable(role = Role.Button, onClick = onToggleFavorite),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = ComicStarFilledIcon,
                    contentDescription = null,
                    tint = favGold,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}
