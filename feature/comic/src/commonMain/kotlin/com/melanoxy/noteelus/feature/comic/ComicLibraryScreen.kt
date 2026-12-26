package com.melanoxy.noteelus.feature.comic

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import coil3.compose.AsyncImage
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlertTriangle
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Cloud
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Folder
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FolderPlus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.Search
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.designsystem.theme.accentColorOf
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_gallery_clear_search
import com.melanoxy.noteelus.core.resources.action_item_comic_library
import com.melanoxy.noteelus.core.resources.comic_crop_cancel
import com.melanoxy.noteelus.core.resources.comic_library_back_to_library
import com.melanoxy.noteelus.core.resources.comic_library_close_a11y
import com.melanoxy.noteelus.core.resources.comic_library_continue_reading
import com.melanoxy.noteelus.core.resources.comic_library_edit_metadata
import com.melanoxy.noteelus.core.resources.comic_library_edit_metadata_hint
import com.melanoxy.noteelus.core.resources.comic_library_empty_subtitle
import com.melanoxy.noteelus.core.resources.comic_library_empty_title
import com.melanoxy.noteelus.core.resources.comic_library_favorite_add
import com.melanoxy.noteelus.core.resources.comic_library_favorite_remove
import com.melanoxy.noteelus.core.resources.comic_library_field_favorite
import com.melanoxy.noteelus.core.resources.comic_library_field_genre
import com.melanoxy.noteelus.core.resources.comic_library_field_issue
import com.melanoxy.noteelus.core.resources.comic_library_field_manga
import com.melanoxy.noteelus.core.resources.comic_library_field_penciller
import com.melanoxy.noteelus.core.resources.comic_library_field_publisher
import com.melanoxy.noteelus.core.resources.comic_library_field_series
import com.melanoxy.noteelus.core.resources.comic_library_field_summary
import com.melanoxy.noteelus.core.resources.comic_library_field_title
import com.melanoxy.noteelus.core.resources.comic_library_field_writer
import com.melanoxy.noteelus.core.resources.comic_library_field_year
import com.melanoxy.noteelus.core.resources.comic_library_filter_all
import com.melanoxy.noteelus.core.resources.comic_library_filter_favorites
import com.melanoxy.noteelus.core.resources.comic_library_filter_read
import com.melanoxy.noteelus.core.resources.comic_library_filter_reading
import com.melanoxy.noteelus.core.resources.comic_library_filter_unread
import com.melanoxy.noteelus.core.resources.comic_library_import
import com.melanoxy.noteelus.core.resources.comic_library_mark_read
import com.melanoxy.noteelus.core.resources.comic_library_mark_unread
import com.melanoxy.noteelus.core.resources.comic_library_no_results
import com.melanoxy.noteelus.core.resources.comic_library_offline_badge
import com.melanoxy.noteelus.core.resources.comic_library_open_note
import com.melanoxy.noteelus.core.resources.comic_library_reset_filters
import com.melanoxy.noteelus.core.resources.comic_library_search_hint
import com.melanoxy.noteelus.core.resources.comic_library_series_continue
import com.melanoxy.noteelus.core.resources.comic_library_series_issues
import com.melanoxy.noteelus.core.resources.comic_library_series_progress
import com.melanoxy.noteelus.core.resources.comic_library_series_start
import com.melanoxy.noteelus.core.resources.comic_library_series_volumes_heading
import com.melanoxy.noteelus.core.resources.comic_library_sort_progress
import com.melanoxy.noteelus.core.resources.comic_library_sort_recent
import com.melanoxy.noteelus.core.resources.comic_library_sort_title
import com.melanoxy.noteelus.core.resources.comic_library_standalone_series
import com.melanoxy.noteelus.core.resources.comic_library_summary_heading
import com.melanoxy.noteelus.core.resources.comic_library_view_grid
import com.melanoxy.noteelus.core.resources.comic_library_view_list
import com.melanoxy.noteelus.core.resources.comic_library_view_series
import com.melanoxy.noteelus.core.resources.comic_library_volumes_short
import com.melanoxy.noteelus.core.resources.comic_lookup_apply_hint
import com.melanoxy.noteelus.core.resources.comic_lookup_no_results
import com.melanoxy.noteelus.core.resources.comic_lookup_query_hint
import com.melanoxy.noteelus.core.resources.comic_lookup_search_button
import com.melanoxy.noteelus.core.resources.comic_lookup_searching
import com.melanoxy.noteelus.core.resources.comic_lookup_section_title
import com.melanoxy.noteelus.core.resources.comic_progress_page
import com.melanoxy.noteelus.core.resources.comic_read_badge
import com.melanoxy.noteelus.core.resources.comic_remove_from_library
import com.melanoxy.noteelus.core.resources.comic_sources_add_folder
import com.melanoxy.noteelus.core.resources.comic_sources_button
import com.melanoxy.noteelus.core.resources.comic_sources_indexing
import com.melanoxy.noteelus.core.resources.comic_sources_item_count
import com.melanoxy.noteelus.core.resources.color_custom_confirm
import com.melanoxy.noteelus.feature.shell.actionBar.ComicLibraryEntrySign
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

data class ComicMetadataEditPayload(
    val title: String?,
    val series: String?,
    val issueNumber: String?,
    val isManga: Boolean,
    val isFavorite: Boolean,
    val writer: String? = null,
    val penciller: String? = null,
    val publisher: String? = null,
    val year: Int? = null,
    val genre: String? = null,
    val summary: String? = null,
)

private val EDITORIAL_PALETTES = listOf(
    Pair(Color(0xFF28224A), Color(0xFF4B3782)), // Indigo / Plum
    Pair(Color(0xFF1A3A32), Color(0xFF2D6050)), // Forest
    Pair(Color(0xFF4A2226), Color(0xFF7D3A34)), // Terracotta
    Pair(Color(0xFF1D3140), Color(0xFF2F5368)), // Slate / Teal
    Pair(Color(0xFF3E2D1E), Color(0xFF6B4C2C)), // Ochre / Espresso
    Pair(Color(0xFF1C2747), Color(0xFF2E4374)), // Navy
)

/**
 * Editorial Catalog redesign ("Concept C") of Noteelus's standalone "Bibliothèque" Place:
 * - Clean 2-row header with always-visible unified search, sort cycle, and Grid/List switcher
 * - Full-width breathable filter strip (`Tous`, `Favoris`, `En cours`, `Non lus`, `Lus`, `Séries`)
 * - Smart anti-crop cover framing (blurred ambient fill behind landscape images) + rich
 *   typographic editorial fallback covers when no image is cached yet
 * - Compact 3-column mobile / adaptive desktop Grid mode + rich metadata List mode
 * - Dedicated Series Detail view with blurred hero cover, French metadata, synopsis, and volumes
 */
@Composable
fun ComicLibraryScreen(
    items: List<ComicLibraryItem>,
    isLoading: Boolean = false,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    loadCover: suspend (ComicLibraryItem, maxWidthPx: Int) -> ComicPageImage?,
    onOpenComic: (item: ComicLibraryItem, playlist: List<ComicLibraryItem>) -> Unit,
    onEditMetadata: (item: ComicLibraryItem, update: ComicMetadataEditPayload) -> Unit,
    onToggleFavorite: (ComicLibraryItem, isFavorite: Boolean) -> Unit = { _, _ -> },
    onToggleRead: (ComicLibraryItem, isRead: Boolean) -> Unit,
    onRemovePdfFromLibrary: (ComicLibraryItem) -> Unit,
    onLookupMetadata: (suspend (query: String, seriesHint: String?, issueHint: String?) -> List<ComicMetadataCandidate>)? = null,
    onOpenOfflineItem: ((ComicLibraryItem) -> Unit)? = null,
    onOpenNote: ((Long) -> Unit)? = null,
    onImportComics: (() -> Unit)? = null,
    onManageSources: (() -> Unit)? = null,
    indexingProgress: Pair<Int, Int>? = null,
    onOpenDrawer: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    isTouch: Boolean = remember { !platformIsDesktop() },
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    var filter by remember { mutableStateOf(ComicLibraryFilter.ALL) }
    var viewMode by remember { mutableStateOf(ComicLibraryViewMode.SERIES) }
    var displayLayout by remember { mutableStateOf(ComicLibraryDisplayLayout.GRID) }
    var sortOrder by remember { mutableStateOf(ComicLibrarySort.RECENT) }
    var expandedSeriesName by remember { mutableStateOf<String?>(null) }
    var editingItem by remember { mutableStateOf<ComicLibraryItem?>(null) }
    val islandState = remember { ComicLibraryFloatingIslandState() }
    val gridState = rememberLazyGridState()
    val latestSearchQuery by rememberUpdatedState(searchQuery)

    LaunchedEffect(expandedSeriesName) {
        if (expandedSeriesName != null) islandState.collapse()
    }

    val nestedScrollConnection = remember(gridState, islandState) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                val isAtTop = gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0
                val isAtBottom = !gridState.canScrollForward
                islandState.onScrollDelta(
                    deltaY = consumed.y,
                    isAtTop = isAtTop,
                    isAtBottom = isAtBottom,
                    keepVisible = latestSearchQuery.isNotBlank(),
                )
                return Offset.Zero
            }
        }
    }

    val cycleSort: () -> Unit = {
        sortOrder = when (sortOrder) {
            ComicLibrarySort.RECENT -> ComicLibrarySort.TITLE_AZ
            ComicLibrarySort.TITLE_AZ -> ComicLibrarySort.PROGRESS
            ComicLibrarySort.PROGRESS -> ComicLibrarySort.RECENT
        }
    }
    val toggleDisplayLayout: () -> Unit = {
        displayLayout = if (displayLayout == ComicLibraryDisplayLayout.GRID) {
            ComicLibraryDisplayLayout.LIST
        } else {
            ComicLibraryDisplayLayout.GRID
        }
    }
    val toggleViewMode: () -> Unit = {
        viewMode = if (viewMode == ComicLibraryViewMode.SERIES) {
            ComicLibraryViewMode.GRID
        } else {
            ComicLibraryViewMode.SERIES
        }
    }

    val standaloneLabel = stringResource(Res.string.comic_library_standalone_series)
    val filtered = remember(items, filter, searchQuery) { filterComicLibrary(items, filter, searchQuery) }
    val continueReading = remember(items) { continueReadingComics(items) }
    val sortedItems = remember(filtered, sortOrder) { sortComicItems(filtered, sortOrder) }
    val seriesGroups = remember(filtered, standaloneLabel, sortOrder) {
        sortComicSeriesGroups(groupComicsIntoSeries(filtered, standaloneLabel), sortOrder)
    }
    val activeSeriesGroup = remember(seriesGroups, expandedSeriesName) {
        expandedSeriesName?.let { name -> seriesGroups.firstOrNull { it.seriesName == name } }
    }

    val allCount = items.size
    val favoritesCount = remember(items) { items.count { it.isFavorite } }
    val readingCount = remember(items) { items.count { it.readStatus == ComicReadStatus.READING } }
    val unreadCount = remember(items) { items.count { it.readStatus == ComicReadStatus.UNREAD } }
    val readCount = remember(items) { items.count { it.readStatus == ComicReadStatus.READ } }

    val handleOpenComic: (ComicLibraryItem, List<ComicLibraryItem>) -> Unit = { comic, playlist ->
        if (comic.isOfflineUnavailable) {
            (onOpenOfflineItem ?: onManageSources?.let { open -> { _: ComicLibraryItem -> open() } })?.invoke(comic)
        } else {
            onOpenComic(comic, playlist.filterNot { it.isOfflineUnavailable }.ifEmpty { listOf(comic) })
        }
    }

    val libraryAccent = accentColorOf(AccentColor.Gold)
    val favGold = Color(0xFFF59E0B)
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)
    val subtlePillBg = if (colors.isDark) Color.White.copy(alpha = 0.09f) else colors.insetBg

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.dialogBg),
    ) {
        val isCompact = maxWidth < 640.dp
        val useMobileIsland = isTouch && isCompact
        val isPhoneGrid = maxWidth < 540.dp
        val isWideList = maxWidth >= 860.dp
        val sidePadding = if (isCompact) 16.dp else 24.dp

        if (activeSeriesGroup != null) {
            ComicSeriesDetailView(
                group = activeSeriesGroup,
                isCompact = isCompact,
                loadCover = loadCover,
                onBack = { expandedSeriesName = null },
                onOpenComic = { comic -> handleOpenComic(comic, activeSeriesGroup.items) },
                onToggleFavorite = onToggleFavorite,
                onEditComic = { editingItem = it },
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                if (useMobileIsland) {
                    // Clean mobile editorial header — drawer, search, import, sort & grouping live in the floating island below
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 16.dp, top = 16.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = stringResource(Res.string.action_item_comic_library),
                                color = colors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = NoteeStyle().copy(
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.4).sp,
                                ),
                            )
                            if (allCount > 0) {
                                Text(
                                    text = stringResource(Res.string.comic_sources_item_count, allCount),
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    style = NoteeStyle().copy(fontSize = 12.5.sp),
                                )
                            }
                            if (searchQuery.isNotBlank()) {
                                val clearDesc = stringResource(Res.string.a11y_gallery_clear_search)
                                Row(
                                    modifier = Modifier
                                        .padding(top = 4.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(colors.accent.copy(alpha = if (colors.isDark) 0.20f else 0.12f))
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .semantics { contentDescription = clearDesc }
                                        .clickable(role = Role.Button) { onSearchQueryChange("") }
                                        .padding(start = 10.dp, end = 7.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Text(
                                        text = searchQuery,
                                        color = colors.accent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                        modifier = Modifier.widthIn(max = 180.dp),
                                    )
                                    Icon(
                                        imageVector = NoteeIconPack.X,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.padding(top = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val layoutIsGrid = displayLayout == ComicLibraryDisplayLayout.GRID
                            val layoutDesc = stringResource(
                                if (layoutIsGrid) Res.string.comic_library_view_list else Res.string.comic_library_view_grid,
                            )
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(subtlePillBg)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .semantics { contentDescription = layoutDesc }
                                    .clickable(role = Role.Button, onClick = toggleDisplayLayout),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (layoutIsGrid) ComicListViewIcon else ComicPageGridIcon,
                                    contentDescription = null,
                                    tint = colors.icon,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            if (onManageSources != null) {
                                val sourcesDesc = stringResource(Res.string.comic_sources_button)
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(subtlePillBg)
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .semantics { contentDescription = sourcesDesc }
                                        .clickable(role = Role.Button, onClick = onManageSources),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = ActionbarIconPack.Folder,
                                        contentDescription = null,
                                        tint = colors.icon,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            if (onClose != null) {
                                val closeDesc = stringResource(Res.string.comic_library_close_a11y)
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(subtlePillBg)
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .semantics { contentDescription = closeDesc }
                                        .clickable(role = Role.Button, onClick = onClose),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = NoteeIconPack.X,
                                        contentDescription = null,
                                        tint = colors.icon,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Modern unified desktop / wide-tablet header directly on windowBg
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = sidePadding, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(Res.string.action_item_comic_library),
                                color = colors.text,
                                maxLines = 1,
                                softWrap = false,
                                style = NoteeStyle().copy(
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.3).sp,
                                ),
                            )
                            if (allCount > 0) {
                                Text(
                                    text = "$allCount",
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    modifier = Modifier.padding(bottom = 2.dp),
                                )
                            }
                        }

                        ComicLibrarySearchField(
                            query = searchQuery,
                            onQueryChange = onSearchQueryChange,
                            modifier = Modifier.weight(1f).widthIn(max = 360.dp),
                        )

                        val sortLabel = stringResource(
                            when (sortOrder) {
                                ComicLibrarySort.RECENT -> Res.string.comic_library_sort_recent
                                ComicLibrarySort.TITLE_AZ -> Res.string.comic_library_sort_title
                                ComicLibrarySort.PROGRESS -> Res.string.comic_library_sort_progress
                            },
                        )
                        Row(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(subtlePillBg)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .semantics { contentDescription = sortLabel }
                                .clickable(role = Role.Button, onClick = cycleSort)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = ComicSortIcon,
                                contentDescription = null,
                                tint = colors.icon,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = sortLabel,
                                color = colors.text,
                                maxLines = 1,
                                softWrap = false,
                                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                            )
                        }

                        Row(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(subtlePillBg)
                                .padding(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val gridLabel = stringResource(Res.string.comic_library_view_grid)
                            val listLabel = stringResource(Res.string.comic_library_view_list)
                            val activeToggleBg = if (colors.isDark) colors.menuBg else colors.cardBg
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(if (displayLayout == ComicLibraryDisplayLayout.GRID) activeToggleBg else Color.Transparent)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .semantics { contentDescription = gridLabel }
                                    .clickable(role = Role.Button) { displayLayout = ComicLibraryDisplayLayout.GRID },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = ComicPageGridIcon,
                                    contentDescription = null,
                                    tint = if (displayLayout == ComicLibraryDisplayLayout.GRID) colors.text else colors.textMuted,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(if (displayLayout == ComicLibraryDisplayLayout.LIST) activeToggleBg else Color.Transparent)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .semantics { contentDescription = listLabel }
                                    .clickable(role = Role.Button) { displayLayout = ComicLibraryDisplayLayout.LIST },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = ComicListViewIcon,
                                    contentDescription = null,
                                    tint = if (displayLayout == ComicLibraryDisplayLayout.LIST) colors.text else colors.textMuted,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }

                        if (onManageSources != null) {
                            Row(
                                modifier = Modifier
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(subtlePillBg)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(role = Role.Button, onClick = onManageSources)
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = ActionbarIconPack.Folder,
                                    contentDescription = null,
                                    tint = colors.icon,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = stringResource(Res.string.comic_sources_button),
                                    color = colors.text,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                                )
                            }
                        }

                        if (onImportComics != null) {
                            Row(
                                modifier = Modifier
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(colors.accent)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(role = Role.Button, onClick = onImportComics)
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = ActionbarIconPack.Plus,
                                    contentDescription = null,
                                    tint = colors.onAccent,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = stringResource(Res.string.comic_library_import),
                                    color = colors.onAccent,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }

                        if (onClose != null) {
                            NoteeIconButton(
                                icon = NoteeIconPack.X,
                                onClick = onClose,
                                tooltip = Res.string.comic_library_close_a11y,
                                size = 34.dp,
                                iconSize = 18.dp,
                                tint = colors.icon,
                            )
                        }
                    }
                }

                if (indexingProgress != null) {
                    val (done, total) = indexingProgress
                    val frac = if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = sidePadding, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.comic_sources_indexing, done, total),
                            color = colors.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                        )
                        LinearProgressIndicator(
                            progress = { frac },
                            color = colors.accent,
                            trackColor = colors.cardBorder,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                // Breathable borderless pill filter strip (empty filters stay hidden)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = sidePadding, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LibraryFilterChip(
                        label = stringResource(Res.string.comic_library_filter_all),
                        active = filter == ComicLibraryFilter.ALL,
                        accent = colors.accent,
                        onClick = { filter = ComicLibraryFilter.ALL },
                    )
                    if (favoritesCount > 0 || filter == ComicLibraryFilter.FAVORITES) {
                        LibraryFilterChip(
                            label = stringResource(Res.string.comic_library_filter_favorites, favoritesCount),
                            active = filter == ComicLibraryFilter.FAVORITES,
                            accent = favGold,
                            onClick = { filter = ComicLibraryFilter.FAVORITES },
                        )
                    }
                    if (readingCount > 0 || filter == ComicLibraryFilter.READING) {
                        LibraryFilterChip(
                            label = "${stringResource(Res.string.comic_library_filter_reading)} · $readingCount",
                            active = filter == ComicLibraryFilter.READING,
                            accent = colors.accent,
                            onClick = { filter = ComicLibraryFilter.READING },
                        )
                    }
                    if (unreadCount > 0 || filter == ComicLibraryFilter.UNREAD) {
                        LibraryFilterChip(
                            label = "${stringResource(Res.string.comic_library_filter_unread)} · $unreadCount",
                            active = filter == ComicLibraryFilter.UNREAD,
                            accent = colors.accent,
                            onClick = { filter = ComicLibraryFilter.UNREAD },
                        )
                    }
                    if (readCount > 0 || filter == ComicLibraryFilter.READ) {
                        LibraryFilterChip(
                            label = "${stringResource(Res.string.comic_library_filter_read)} · $readCount",
                            active = filter == ComicLibraryFilter.READ,
                            accent = readGreen,
                            onClick = { filter = ComicLibraryFilter.READ },
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(16.dp)
                            .background(colors.dividerSoft),
                    )
                    LibraryFilterChip(
                        label = stringResource(Res.string.comic_library_view_series),
                        active = viewMode == ComicLibraryViewMode.SERIES,
                        accent = colors.accent,
                        onClick = toggleViewMode,
                    )
                }

                when {
                    isLoading && items.isEmpty() -> {
                        Box(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = colors.accent, strokeWidth = 2.5.dp)
                        }
                    }
                    items.isEmpty() -> {
                        Box(
                            modifier = Modifier.weight(1f).fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = ComicLibraryEntrySign,
                                    contentDescription = null,
                                    tint = libraryAccent,
                                    modifier = Modifier.size(48.dp),
                                )
                                Text(
                                    text = stringResource(Res.string.comic_library_empty_title),
                                    color = colors.text,
                                    textAlign = TextAlign.Center,
                                    style = NoteeStyle().copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                                )
                                Text(
                                    text = stringResource(Res.string.comic_library_empty_subtitle),
                                    color = colors.textMuted,
                                    textAlign = TextAlign.Center,
                                    style = NoteeStyle().copy(fontSize = 13.sp),
                                    modifier = Modifier.widthIn(max = 380.dp).fillMaxWidth(),
                                )
                                if (onImportComics != null || onManageSources != null) {
                                    Spacer(Modifier.height(4.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (onManageSources != null) {
                                            Button(
                                                onClick = onManageSources,
                                                colors = ButtonDefaults.buttonColors(containerColor = colors.insetBg, contentColor = colors.text),
                                                shape = RoundedCornerShape(CornerShapeInSize),
                                            ) {
                                                Icon(imageVector = ActionbarIconPack.FolderPlus, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(text = stringResource(Res.string.comic_sources_add_folder), maxLines = 1, softWrap = false)
                                            }
                                        }
                                        if (onImportComics != null) {
                                            Button(
                                                onClick = onImportComics,
                                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                                                shape = RoundedCornerShape(CornerShapeInSize),
                                            ) {
                                                Icon(imageVector = ActionbarIconPack.Plus, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(text = stringResource(Res.string.comic_library_import), maxLines = 1, softWrap = false)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    filtered.isEmpty() -> {
                        Box(
                            modifier = Modifier.weight(1f).fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = stringResource(Res.string.comic_library_no_results),
                                    color = colors.textMuted,
                                    textAlign = TextAlign.Center,
                                    style = NoteeStyle().copy(fontSize = 14.sp),
                                )
                                TextButton(
                                    onClick = {
                                        filter = ComicLibraryFilter.ALL
                                        onSearchQueryChange("")
                                    },
                                ) {
                                    Text(
                                        text = stringResource(Res.string.comic_library_reset_filters),
                                        color = colors.accent,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        val gridCols = when {
                            displayLayout == ComicLibraryDisplayLayout.LIST ->
                                if (isWideList) GridCells.Fixed(2) else GridCells.Fixed(1)
                            isPhoneGrid -> GridCells.Fixed(2)
                            else -> GridCells.Adaptive(minSize = 156.dp)
                        }
                        val hGap = when {
                            displayLayout == ComicLibraryDisplayLayout.LIST -> 12.dp
                            isPhoneGrid -> 14.dp
                            else -> 18.dp
                        }
                        val vGap = when {
                            displayLayout == ComicLibraryDisplayLayout.LIST -> 10.dp
                            isPhoneGrid -> 18.dp
                            else -> 20.dp
                        }

                        LazyVerticalGrid(
                            columns = gridCols,
                            state = gridState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .then(if (useMobileIsland) Modifier.nestedScroll(nestedScrollConnection) else Modifier),
                            contentPadding = PaddingValues(
                                start = sidePadding,
                                end = sidePadding,
                                top = 6.dp,
                                bottom = if (useMobileIsland) 96.dp else 32.dp,
                            ),
                            horizontalArrangement = Arrangement.spacedBy(hGap),
                            verticalArrangement = Arrangement.spacedBy(vGap),
                        ) {
                            // Hero "Continuer la lecture" shelf
                            if (continueReading.isNotEmpty() && filter == ComicLibraryFilter.ALL && searchQuery.isBlank()) {
                                item(span = { GridItemSpan(maxLineSpan) }, key = "continue_reading_shelf") {
                                    Column(
                                        modifier = Modifier.padding(bottom = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            text = stringResource(Res.string.comic_library_continue_reading).uppercase(),
                                            color = colors.textMuted,
                                            style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                                        )
                                        LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            contentPadding = PaddingValues(bottom = 4.dp),
                                        ) {
                                            items(continueReading, key = { "cont_${it.storedName}" }) { comic ->
                                                ContinueReadingCard(
                                                    item = comic,
                                                    isCompact = isCompact,
                                                    loadCover = loadCover,
                                                    onClick = { handleOpenComic(comic, orderedPlaylistForComic(comic, items)) },
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (displayLayout == ComicLibraryDisplayLayout.LIST) {
                                if (viewMode == ComicLibraryViewMode.SERIES) {
                                    items(seriesGroups, key = { "list_series_${it.seriesName}" }) { group ->
                                        if (group.items.size == 1 && !group.isStandaloneBucket) {
                                            val single = group.items.first()
                                            ComicEditorialListCard(
                                                item = single,
                                                seriesGroup = null,
                                                loadCover = loadCover,
                                                onClick = { handleOpenComic(single, listOf(single)) },
                                                onToggleFavorite = { onToggleFavorite(single, !single.isFavorite) },
                                                onEdit = { editingItem = single },
                                            )
                                        } else {
                                            ComicEditorialListCard(
                                                item = group.leadItem,
                                                seriesGroup = group,
                                                loadCover = loadCover,
                                                onClick = { expandedSeriesName = group.seriesName },
                                                onToggleFavorite = null,
                                                onEdit = null,
                                            )
                                        }
                                    }
                                } else {
                                    items(sortedItems, key = { "list_item_${it.storedName}" }) { comic ->
                                        ComicEditorialListCard(
                                            item = comic,
                                            seriesGroup = null,
                                            loadCover = loadCover,
                                            onClick = { handleOpenComic(comic, orderedPlaylistForComic(comic, items)) },
                                            onToggleFavorite = { onToggleFavorite(comic, !comic.isFavorite) },
                                            onEdit = { editingItem = comic },
                                        )
                                    }
                                }
                            } else {
                                // Compact GRID layout
                                if (viewMode == ComicLibraryViewMode.SERIES) {
                                    items(seriesGroups, key = { "series_${it.seriesName}" }) { group ->
                                        if (group.items.size == 1 && !group.isStandaloneBucket) {
                                            val single = group.items.first()
                                            ComicCoverTile(
                                                item = single,
                                                compact = isPhoneGrid,
                                                loadCover = loadCover,
                                                onOpen = { handleOpenComic(single, listOf(single)) },
                                                onToggleFavorite = { onToggleFavorite(single, !single.isFavorite) },
                                                onEdit = { editingItem = single },
                                            )
                                        } else {
                                            ComicSeriesStackTile(
                                                group = group,
                                                compact = isPhoneGrid,
                                                loadCover = loadCover,
                                                onClick = { expandedSeriesName = group.seriesName },
                                            )
                                        }
                                    }
                                } else {
                                    items(sortedItems, key = { "grid_${it.storedName}" }) { comic ->
                                        ComicCoverTile(
                                            item = comic,
                                            compact = isPhoneGrid,
                                            loadCover = loadCover,
                                            onOpen = { handleOpenComic(comic, orderedPlaylistForComic(comic, items)) },
                                            onToggleFavorite = { onToggleFavorite(comic, !comic.isFavorite) },
                                            onEdit = { editingItem = comic },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (useMobileIsland) {
                ComicLibraryFloatingIsland(
                    state = islandState,
                    searchQuery = searchQuery,
                    onSearchQueryChange = onSearchQueryChange,
                    sortOrder = sortOrder,
                    onCycleSort = cycleSort,
                    displayLayout = displayLayout,
                    onToggleDisplayLayout = toggleDisplayLayout,
                    viewMode = viewMode,
                    onToggleViewMode = toggleViewMode,
                    onOpenDrawer = onOpenDrawer,
                    onImportComics = onImportComics,
                    onManageSources = onManageSources,
                )
            }
        }
    }

    val editing = editingItem
    if (editing != null) {
        ComicMetadataEditDialog(
            item = editing,
            onLookupMetadata = onLookupMetadata,
            onDismiss = { editingItem = null },
            onSave = { payload ->
                onEditMetadata(editing, payload)
                editingItem = null
            },
            onToggleRead = { read ->
                onToggleRead(editing, read)
                editingItem = null
            },
            onRemovePdf = if (!editing.isExternal && editing.format == ComicFormat.PDF) {
                {
                    onRemovePdfFromLibrary(editing)
                    editingItem = null
                }
            } else null,
            onOpenNote = editing.noteId?.let { noteId ->
                onOpenNote?.let { open ->
                    {
                        editingItem = null
                        open(noteId)
                    }
                }
            },
        )
    }
}

@Composable
private fun ComicSeriesDetailView(
    group: ComicSeriesGroup,
    isCompact: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onBack: () -> Unit,
    onOpenComic: (ComicLibraryItem) -> Unit,
    onToggleFavorite: (ComicLibraryItem, Boolean) -> Unit,
    onEditComic: (ComicLibraryItem) -> Unit,
) {
    val colors = Notee.colors
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)
    val favGold = Color(0xFFF59E0B)
    val innerCardBg = if (colors.isDark) colors.menuBg else colors.cardBg
    val progressTrackBg = if (colors.isDark) Color.White.copy(alpha = 0.14f) else colors.insetBg
    val lead = group.leadItem
    val meta = group.mergedMetadata
    val nextItem = group.nextToReadItem
    val padX = if (isCompact) 14.dp else 28.dp

    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        onBackCompleted = onBack,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Blurred Hero Cover Banner
        Box(modifier = Modifier.fillMaxWidth()) {
            if (lead.coverPosterPath != null) {
                AsyncImage(
                    model = lead.coverPosterPath,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .blur(26.dp)
                        .alpha(if (colors.isDark) 0.34f else 0.24f),
                )
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                colors.dialogBg.copy(alpha = 0.25f),
                                colors.dialogBg.copy(alpha = 0.85f),
                                colors.dialogBg,
                            ),
                        ),
                    ),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = padX, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Back button pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(innerCardBg.copy(alpha = 0.92f))
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(999.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button, onClick = onBack)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = ActionbarIconPack.ArrowLeft,
                        contentDescription = null,
                        tint = colors.text,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = stringResource(Res.string.comic_library_back_to_library),
                        color = colors.text,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                    )
                }

                // Cover + French metadata header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(if (isCompact) 14.dp else 20.dp),
                ) {
                    ComicCoverArtBox(
                        item = lead,
                        loadCover = loadCover,
                        widthPx = 360,
                        modifier = Modifier
                            .width(if (isCompact) 96.dp else 128.dp)
                            .aspectRatio(2f / 3f),
                    )
                    Column(
                        modifier = Modifier.weight(1f).padding(bottom = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(colors.insetBg)
                                    .border(1.dp, colors.cardBorder, RoundedCornerShape(5.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = lead.format.badgeLabel,
                                    color = colors.textMuted,
                                    style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                )
                            }
                            if (group.effectiveManga) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(Color(0xD9DC2626))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text("Manga D→G", color = Color.White, style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.Bold))
                                }
                            }
                            if (group.isOfflineUnavailable) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(Color(0xE678350F))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = stringResource(Res.string.comic_library_offline_badge),
                                        color = Color(0xFFFEF3C7),
                                        style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                    )
                                }
                            }
                        }

                        Text(
                            text = cleanComicDisplayTitle(group.seriesName),
                            color = colors.text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = NoteeStyle().copy(fontSize = if (isCompact) 18.sp else 22.sp, fontWeight = FontWeight.Bold, lineHeight = if (isCompact) 22.sp else 27.sp),
                        )

                        val authors = meta?.authorsLine
                        if (!authors.isNullOrBlank()) {
                            Text(
                                text = authors,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                            )
                        }

                        val pubLine = listOfNotNull(
                            meta?.publisher?.takeIf(String::isNotBlank),
                            meta?.year?.toString(),
                            meta?.genre?.takeIf(String::isNotBlank),
                        ).joinToString(" · ")
                        if (pubLine.isNotEmpty()) {
                            Text(
                                text = pubLine,
                                color = colors.textMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = NoteeStyle().copy(fontSize = 11.5.sp),
                            )
                        }
                    }
                }
            }
        }

        // Primary CTA Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = padX),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val ctaLabel = when {
                nextItem.readStatus == ComicReadStatus.READING -> {
                    val issueLabel = nextItem.effectiveIssueNumber?.let { "#$it" }
                        ?: if (nextItem.progress.pageCount > 0) "${nextItem.progress.currentPage + 1}/${nextItem.progress.pageCount}" else cleanComicDisplayTitle(nextItem.effectiveTitle)
                    stringResource(Res.string.comic_library_series_continue, issueLabel)
                }
                nextItem.effectiveIssueNumber != null ->
                    stringResource(Res.string.comic_library_series_continue, "#${nextItem.effectiveIssueNumber}")
                else -> stringResource(Res.string.comic_library_series_start)
            }
            Button(
                onClick = { onOpenComic(nextItem) },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(44.dp),
            ) {
                Icon(imageVector = ComicPlayIcon, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = ctaLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                )
            }
            Box(
                modifier = Modifier
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(innerCardBg)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(Res.string.comic_library_series_progress, group.readCount, group.items.size),
                    color = colors.text,
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                )
            }
        }

        // Summary Card (when French synopsis or ComicInfo summary is present)
        val summary = meta?.summary?.takeIf(String::isNotBlank)
        if (summary != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = padX)
                    .clip(RoundedCornerShape(12.dp))
                    .background(innerCardBg)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(Res.string.comic_library_summary_heading).uppercase(),
                    color = colors.textMuted,
                    style = NoteeStyle().copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                )
                Text(
                    text = summary,
                    color = colors.text,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                )
            }
        }

        // Ordered Volumes List
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = padX),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(Res.string.comic_library_series_volumes_heading, group.items.size).uppercase(),
                color = colors.textMuted,
                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(innerCardBg)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp)),
            ) {
                group.items.forEachIndexed { idx, issue ->
                    val editDesc = stringResource(Res.string.comic_library_edit_metadata)
                    val favDesc = stringResource(
                        if (issue.isFavorite) Res.string.comic_library_favorite_remove else Res.string.comic_library_favorite_add,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(role = Role.Button) { onOpenComic(issue) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ComicCoverArtBox(
                            item = issue,
                            loadCover = loadCover,
                            widthPx = 140,
                            showFallbackTitle = false,
                            modifier = Modifier.width(44.dp).aspectRatio(2f / 3f),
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
                                    issue.progress.pageCount > 0 -> "${issue.progress.pageCount} p."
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
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .pointerHoverIcon(PointerIcon.Hand)
                                .semantics { contentDescription = favDesc }
                                .clickable(role = Role.Button) { onToggleFavorite(issue, !issue.isFavorite) },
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
                                .clickable(role = Role.Button) { onEditComic(issue) },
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
                    if (idx < group.items.lastIndex) {
                        HorizontalDivider(color = colors.dividerSoft)
                    }
                }
            }
        }
    }
}

@Composable
private fun ComicEditorialListCard(
    item: ComicLibraryItem,
    seriesGroup: ComicSeriesGroup?,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onClick: () -> Unit,
    onToggleFavorite: (() -> Unit)?,
    onEdit: (() -> Unit)?,
) {
    val colors = Notee.colors
    val innerCardBg = if (colors.isDark) colors.menuBg else colors.cardBg
    val progressTrackBg = if (colors.isDark) Color.White.copy(alpha = 0.14f) else colors.insetBg
    val favGold = Color(0xFFF59E0B)
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)
    val isSeries = seriesGroup != null && seriesGroup.items.size > 1
    val meta = seriesGroup?.mergedMetadata ?: item.effectiveMetadata
    val displayTitle = cleanComicDisplayTitle(seriesGroup?.seriesName ?: item.effectiveTitle)
    val isFav = seriesGroup?.isFavorite ?: item.isFavorite
    val isOffline = seriesGroup?.isOfflineUnavailable ?: item.isOfflineUnavailable
    val isManga = seriesGroup?.effectiveManga ?: item.effectiveManga
    val progFraction = seriesGroup?.progressFraction ?: item.progress.progressFraction
    val isComplete = if (seriesGroup != null) seriesGroup.readCount == seriesGroup.items.size else item.progress.isRead
    val shape = RoundedCornerShape(12.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(innerCardBg)
            .border(1.dp, colors.cardBorder, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(modifier = Modifier.width(62.dp).aspectRatio(2f / 3f)) {
            ComicCoverArtBox(
                item = item,
                loadCover = loadCover,
                widthPx = 180,
                showFallbackTitle = false,
                cornerRadius = 8.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (isOffline) 0.55f else 1f),
            )
            if (isSeries) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(3.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.78f))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = "${seriesGroup.items.size}",
                        color = Color.White,
                        style = NoteeStyle().copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                    )
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = displayTitle,
                    color = colors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 13.5.sp, fontWeight = FontWeight.Bold, lineHeight = 17.sp),
                    modifier = Modifier.weight(1f),
                )
                if (onToggleFavorite != null) {
                    val favDesc = stringResource(
                        if (isFav) Res.string.comic_library_favorite_remove else Res.string.comic_library_favorite_add,
                    )
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .semantics { contentDescription = favDesc }
                            .clickable(role = Role.Button, onClick = onToggleFavorite),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isFav) ComicStarFilledIcon else ComicStarIcon,
                            contentDescription = null,
                            tint = if (isFav) favGold else colors.textMuted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                } else if (isFav) {
                    Icon(
                        imageVector = ComicStarFilledIcon,
                        contentDescription = null,
                        tint = favGold,
                        modifier = Modifier.padding(top = 2.dp, end = 4.dp).size(14.dp),
                    )
                }
                if (onEdit != null) {
                    val editDesc = stringResource(Res.string.comic_library_edit_metadata)
                    Box(
                        modifier = Modifier
                            .size(30.dp)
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
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            val subtitle = buildList {
                meta?.authorsLine?.takeIf(String::isNotBlank)?.let(::add)
                val pub = meta?.publisher?.takeIf(String::isNotBlank)
                val yr = meta?.year?.toString()
                if (pub != null && yr != null) add("$pub ($yr)")
                else if (pub != null) add(pub)
                else if (yr != null) add(yr)
            }.joinToString(" · ").ifEmpty { item.originLabel }

            Text(
                text = subtitle,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 11.5.sp),
            )

            // Compact editorial badge row
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                SmallMetaPill(
                    text = if (item.format == ComicFormat.PDF) "PDF" else item.format.badgeLabel,
                    bg = colors.insetBg,
                    fg = colors.textMuted,
                )
                val firstGenre = meta?.genre?.substringBefore(',')?.trim()?.takeIf(String::isNotEmpty)
                if (firstGenre != null) {
                    SmallMetaPill(
                        text = firstGenre,
                        bg = colors.accent.copy(alpha = if (colors.isDark) 0.16f else 0.11f),
                        fg = colors.accent,
                    )
                }
                if (isManga) {
                    SmallMetaPill(text = "D→G", bg = Color(0xD9DC2626), fg = Color.White)
                }
                if (isSeries) {
                    SmallMetaPill(
                        text = stringResource(Res.string.comic_library_series_issues, seriesGroup.items.size),
                        bg = colors.insetBg,
                        fg = colors.textMuted,
                    )
                }
                if (isOffline) {
                    SmallMetaPill(
                        text = stringResource(Res.string.comic_library_offline_badge),
                        bg = Color(0xE678350F),
                        fg = Color(0xFFFEF3C7),
                    )
                }
            }

            // Progress bar row
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(progressTrackBg),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progFraction)
                            .background(if (isComplete) readGreen else colors.accent),
                    )
                }
                val readout = when {
                    seriesGroup != null && seriesGroup.items.size > 1 ->
                        "${seriesGroup.readCount}/${seriesGroup.items.size}"
                    item.progress.isRead -> stringResource(Res.string.comic_read_badge)
                    item.progress.currentPage > 0 && item.progress.pageCount > 0 ->
                        "${(item.progress.currentPage + 1).coerceAtMost(item.progress.pageCount)}/${item.progress.pageCount}"
                    else -> if (item.isOnlineOnly) "Cloud" else ""
                }
                if (readout.isNotEmpty()) {
                    Text(
                        text = readout,
                        color = if (isComplete) readGreen else colors.textMuted,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                    )
                }
            }
        }
    }
}

@Composable
private fun SmallMetaPill(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            color = fg,
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
        )
    }
}

@Composable
private fun ComicLibrarySearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val subtlePillBg = if (colors.isDark) Color.White.copy(alpha = 0.09f) else colors.insetBg
    val shape = RoundedCornerShape(999.dp)
    val hint = stringResource(Res.string.comic_library_search_hint)
    val clearDesc = stringResource(Res.string.a11y_gallery_clear_search)
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(shape)
            .background(subtlePillBg)
            .padding(start = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = NoteeIconPack.Search,
            contentDescription = null,
            tint = colors.textMuted,
            modifier = Modifier.size(15.dp),
        )
        Box(
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (query.isEmpty()) {
                Text(
                    text = hint,
                    color = colors.textHint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 13.sp),
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = NoteeStyle().copy(fontSize = 13.sp, color = colors.text),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = hint },
            )
        }
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = clearDesc }
                    .clickable(role = Role.Button) { onQueryChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = NoteeIconPack.X,
                    contentDescription = null,
                    tint = colors.icon,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun ContinueReadingCard(
    item: ComicLibraryItem,
    isCompact: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    val innerCardBg = if (colors.isDark) colors.menuBg else colors.cardBg
    val progressTrackBg = if (colors.isDark) Color.White.copy(alpha = 0.14f) else colors.insetBg
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .width(if (isCompact) 292.dp else 320.dp)
            .clip(shape)
            .background(innerCardBg)
            .border(1.dp, colors.cardBorder.copy(alpha = 0.6f), shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        if (item.coverPosterPath != null) {
            AsyncImage(
                model = item.coverPosterPath,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .blur(22.dp)
                    .alpha(if (colors.isDark) 0.14f else 0.10f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ComicCoverArtBox(
                item = item,
                loadCover = loadCover,
                widthPx = 180,
                showFallbackTitle = false,
                cornerRadius = 8.dp,
                modifier = Modifier.width(56.dp).aspectRatio(2f / 3f),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = cleanComicDisplayTitle(item.effectiveTitle),
                    color = colors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 17.sp),
                )
                if (item.progress.pageCount > 0) {
                    Text(
                        text = stringResource(
                            Res.string.comic_progress_page,
                            (item.progress.currentPage + 1).coerceAtMost(item.progress.pageCount),
                            item.progress.pageCount,
                        ),
                        color = colors.textMuted,
                        maxLines = 1,
                        style = NoteeStyle().copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(progressTrackBg),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(item.progress.progressFraction)
                            .clip(RoundedCornerShape(2.dp))
                            .background(colors.accent),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(colors.accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = ComicPlayIcon,
                    contentDescription = null,
                    tint = colors.onAccent,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

@Composable
private fun ComicSeriesStackTile(
    group: ComicSeriesGroup,
    compact: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    val lead = group.leadItem
    val favGold = Color(0xFFF59E0B)
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)
    val isComplete = group.readCount == group.items.size
    val metaYear = group.mergedMetadata?.year

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        // Aligned clean depth stack (no crooked rotation)
        Box(modifier = Modifier.fillMaxWidth().padding(top = 7.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .padding(horizontal = 10.dp)
                    .align(Alignment.TopCenter)
                    .alpha(0.55f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (colors.isDark) Color(0xFF282D3B) else Color(0xFFD9DEE8))
                    .border(1.dp, colors.cardBorder.copy(alpha = 0.65f), RoundedCornerShape(10.dp)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 3.5.dp, start = 5.dp, end = 5.dp)
                    .aspectRatio(2f / 3f)
                    .alpha(0.80f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (colors.isDark) Color(0xFF323746) else Color(0xFFE5E9F1))
                    .border(1.dp, colors.cardBorder.copy(alpha = 0.65f), RoundedCornerShape(10.dp)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 7.dp)
                    .aspectRatio(2f / 3f),
            ) {
                ComicCoverArtBox(
                    item = lead,
                    loadCover = loadCover,
                    widthPx = 300,
                    cornerRadius = 12.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(if (group.isOfflineUnavailable) 0.55f else 1f),
                )
                if (group.isFavorite) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.72f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = ComicStarFilledIcon,
                            contentDescription = null,
                            tint = favGold,
                            modifier = Modifier.size(11.dp),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isComplete) readGreen else Color.Black.copy(alpha = 0.78f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "${group.items.size}",
                        color = Color.White,
                        style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                    )
                }
                if (group.progressFraction > 0f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.Black.copy(alpha = 0.50f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(group.progressFraction)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (isComplete) readGreen else colors.accent),
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = cleanComicDisplayTitle(group.seriesName),
                color = colors.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(
                    fontSize = if (compact) 12.sp else 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = if (compact) 15.5.sp else 16.sp,
                ),
            )
            val volLabel = stringResource(Res.string.comic_library_volumes_short, group.items.size)
            val sub = if (metaYear != null) "$metaYear · $volLabel" else "${group.readCount}/${group.items.size} · $volLabel"
            Text(
                text = sub,
                color = if (isComplete) readGreen else colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ComicCoverTile(
    item: ComicLibraryItem,
    compact: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onEdit: () -> Unit,
) {
    val colors = Notee.colors
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)
    val favGold = Color(0xFFF59E0B)
    val editDesc = stringResource(Res.string.comic_library_edit_metadata)
    val favDesc = stringResource(
        if (item.isFavorite) Res.string.comic_library_favorite_remove else Res.string.comic_library_favorite_add,
    )

    Column(
        modifier = Modifier.fillMaxWidth().padding(top = if (compact) 0.dp else 7.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .pointerHoverIcon(PointerIcon.Hand)
                .combinedClickable(
                    role = Role.Button,
                    onClick = onOpen,
                    onLongClick = onEdit,
                ),
        ) {
            ComicCoverArtBox(
                item = item,
                loadCover = loadCover,
                widthPx = 300,
                cornerRadius = 12.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (item.isOfflineUnavailable) 0.55f else 1f),
            )

            // Top-left favorite star toggle chip
            if (item.isFavorite) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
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

            // Top-right single minimal status pill
            val topRightModifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
            when {
                item.progress.isRead -> {
                    Box(
                        modifier = topRightModifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(readGreen),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = ComicCheckIcon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
                item.progress.currentPage > 0 && item.progress.pageCount > 0 -> {
                    Box(
                        modifier = topRightModifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.Black.copy(alpha = 0.76f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "${(item.progress.currentPage + 1).coerceAtMost(item.progress.pageCount)}/${item.progress.pageCount}",
                            color = Color.White,
                            style = NoteeStyle().copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                        )
                    }
                }
                item.isOnlineOnly -> {
                    Box(
                        modifier = topRightModifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 5.dp, vertical = 3.dp),
                    ) {
                        Icon(
                            imageVector = ActionbarIconPack.Cloud,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(11.dp),
                        )
                    }
                }
            }

            // Offline badge when external volume is unreachable
            if (item.isOfflineUnavailable) {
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

            // Bottom progress strip
            val frac = item.progress.progressFraction
            if (frac > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.Black.copy(alpha = 0.50f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(frac)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (item.progress.isRead) readGreen else colors.accent),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val issuePrefix = item.effectiveIssueNumber?.let { "#$it · " }.orEmpty()
                Text(
                    text = "$issuePrefix${cleanComicDisplayTitle(item.effectiveTitle)}",
                    color = colors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(
                        fontSize = if (compact) 12.sp else 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = if (compact) 15.5.sp else 16.sp,
                    ),
                )
                val metaYear = item.effectiveMetadata?.year
                val statusSub = when {
                    metaYear != null -> "$metaYear · ${item.format.badgeLabel}"
                    item.progress.isRead -> stringResource(Res.string.comic_read_badge)
                    item.progress.currentPage > 0 && item.progress.pageCount > 0 ->
                        stringResource(
                            Res.string.comic_progress_page,
                            (item.progress.currentPage + 1).coerceAtMost(item.progress.pageCount),
                            item.progress.pageCount,
                        )
                    else -> item.originLabel
                }
                Text(
                    text = statusSub,
                    color = if (item.progress.isRead && metaYear == null) readGreen else colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 11.sp),
                )
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = editDesc }
                    .clickable(role = Role.Button, onClick = onEdit),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = ActionbarIconPack.Dots,
                    contentDescription = null,
                    tint = colors.textMuted.copy(alpha = 0.75f),
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

/**
 * Smart comic cover box:
 * - Portrait images fill the `2:3` frame cleanly (`ContentScale.Crop`).
 * - Landscape images use ambient blurred backdrop + uncropped `ContentScale.Fit` foreground so
 *   banners like Pepper & Carrot are never zoomed into a few letters.
 * - Missing/cloud covers render a refined typographic editorial cloth cover with a deterministic
 *   gradient palette, hairline frame, serif monogram, clean title, and format pill.
 */
@Composable
private fun ComicCoverArtBox(
    item: ComicLibraryItem,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    widthPx: Int,
    modifier: Modifier = Modifier,
    showFallbackTitle: Boolean = true,
    cornerRadius: Dp = 12.dp,
) {
    val colors = Notee.colors
    val shape = RoundedCornerShape(cornerRadius)
    var renderedCover by remember(item.storedName, item.path, item.coverPosterPath) { mutableStateOf<ComicPageImage?>(null) }
    var isLandscapePoster by remember(item.coverPosterPath) { mutableStateOf(false) }

    LaunchedEffect(item.storedName, item.path, item.coverPosterPath) {
        if (item.coverPosterPath == null && item.path.isNotEmpty()) {
            renderedCover = loadCover(item, widthPx)
        }
    }

    Box(
        modifier = modifier
            .shadow(if (colors.isDark) 4.dp else 2.dp, shape)
            .clip(shape)
            .background(if (colors.isDark) Color(0xFF1F222C) else Color(0xFF282D3A))
            .border(1.dp, colors.cardBorder.copy(alpha = 0.65f), shape),
        contentAlignment = Alignment.Center,
    ) {
        when {
            item.coverPosterPath != null -> {
                if (isLandscapePoster) {
                    AsyncImage(
                        model = item.coverPosterPath,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().blur(20.dp),
                    )
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.20f)))
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val framedShape = RoundedCornerShape(6.dp)
                        AsyncImage(
                            model = item.coverPosterPath,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(4.dp, framedShape)
                                .clip(framedShape),
                        )
                    }
                } else {
                    AsyncImage(
                        model = item.coverPosterPath,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        onSuccess = { state ->
                            val size = state.painter.intrinsicSize
                            if (size.width > 0f && size.height > 0f && size.width > size.height * 1.08f) {
                                isLandscapePoster = true
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            renderedCover != null -> {
                val img = renderedCover!!
                val isLandscape = img.width > img.height * 1.08f
                if (isLandscape) {
                    Image(
                        bitmap = img.picture,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().blur(20.dp),
                    )
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.20f)))
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val framedShape = RoundedCornerShape(6.dp)
                        Image(
                            bitmap = img.picture,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(4.dp, framedShape)
                                .clip(framedShape),
                        )
                    }
                } else {
                    Image(
                        bitmap = img.picture,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            else -> {
                EditorialFallbackCover(
                    title = cleanComicDisplayTitle(item.effectiveTitle),
                    formatLabel = if (item.effectiveManga) "MANGA · ${item.format.badgeLabel}" else item.format.badgeLabel,
                    showTitle = showFallbackTitle,
                )
            }
        }

        // Subtle left comic book spine sheen
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .width(5.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.36f),
                            Color.White.copy(alpha = 0.16f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )
    }
}

@Composable
private fun EditorialFallbackCover(
    title: String,
    formatLabel: String,
    showTitle: Boolean,
) {
    val palette = EDITORIAL_PALETTES[abs(title.lowercase().hashCode()) % EDITORIAL_PALETTES.size]
    val monogram = title.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "B"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(palette.first, palette.second))),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (showTitle) 7.dp else 4.dp)
                .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(4.dp))
                .padding(horizontal = if (showTitle) 8.dp else 2.dp, vertical = if (showTitle) 10.dp else 4.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (showTitle) Arrangement.SpaceBetween else Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(if (showTitle) 40.dp else 26.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = monogram,
                        color = Color.White.copy(alpha = 0.92f),
                        style = NoteeStyle().copy(
                            fontSize = if (showTitle) 22.sp else 14.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Serif,
                        ),
                    )
                }

                if (showTitle) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(28.dp)
                                .height(1.dp)
                                .background(Color.White.copy(alpha = 0.38f)),
                        )
                        Text(
                            text = title,
                            color = Color.White.copy(alpha = 0.94f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            style = NoteeStyle().copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Serif,
                                lineHeight = 14.sp,
                            ),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = formatLabel,
                            color = Color.White.copy(alpha = 0.88f),
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryFilterChip(
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    val subtlePillBg = if (colors.isDark) Color.White.copy(alpha = 0.09f) else colors.insetBg
    val shape = RoundedCornerShape(999.dp)
    val bg = if (active) accent.copy(alpha = if (colors.isDark) 0.24f else 0.14f) else subtlePillBg
    val borderColor = if (active) {
        accent.copy(alpha = if (colors.isDark) 0.45f else 0.30f)
    } else if (colors.isDark) {
        Color.White.copy(alpha = 0.08f)
    } else {
        colors.cardBorder.copy(alpha = 0.7f)
    }
    Box(
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            color = if (active) accent else colors.text.copy(alpha = 0.80f),
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium),
        )
    }
}

@Composable
private fun ComicMetadataEditDialog(
    item: ComicLibraryItem,
    onLookupMetadata: (suspend (query: String, seriesHint: String?, issueHint: String?) -> List<ComicMetadataCandidate>)?,
    onDismiss: () -> Unit,
    onSave: (ComicMetadataEditPayload) -> Unit,
    onToggleRead: (Boolean) -> Unit,
    onRemovePdf: (() -> Unit)?,
    onOpenNote: (() -> Unit)?,
) {
    val colors = Notee.colors
    val meta = item.effectiveMetadata
    var titleText by remember(item) { mutableStateOf(item.progress.titleOverride ?: item.effectiveTitle) }
    var seriesText by remember(item) { mutableStateOf(item.progress.seriesOverride ?: item.effectiveSeries.orEmpty()) }
    var issueText by remember(item) { mutableStateOf(item.progress.issueNumberOverride ?: item.effectiveIssueNumber.orEmpty()) }
    var writerText by remember(item) { mutableStateOf(item.progress.writerOverride ?: meta?.writer.orEmpty()) }
    var pencillerText by remember(item) { mutableStateOf(item.progress.pencillerOverride ?: meta?.penciller.orEmpty()) }
    var publisherText by remember(item) { mutableStateOf(item.progress.publisherOverride ?: meta?.publisher.orEmpty()) }
    var yearText by remember(item) { mutableStateOf((item.progress.yearOverride ?: meta?.year)?.toString().orEmpty()) }
    var genreText by remember(item) { mutableStateOf(item.progress.genreOverride ?: meta?.genre.orEmpty()) }
    var summaryText by remember(item) { mutableStateOf(item.progress.summaryOverride ?: meta?.summary.orEmpty()) }
    var mangaChecked by remember(item) { mutableStateOf(item.effectiveManga) }
    var favoriteChecked by remember(item) { mutableStateOf(item.isFavorite) }

    var lookupQuery by remember(item) { mutableStateOf(buildComicLookupQuery(item)) }
    var lookupLoading by remember { mutableStateOf(false) }
    var lookupDone by remember { mutableStateOf(false) }
    var lookupResults by remember { mutableStateOf<List<ComicMetadataCandidate>>(emptyList()) }
    val coroutineScope = rememberCoroutineScope()

    val runLookup: () -> Unit = {
        val fn = onLookupMetadata
        if (fn != null && lookupQuery.isNotBlank() && !lookupLoading) {
            lookupLoading = true
            lookupDone = false
            coroutineScope.launch {
                val res = runCatching {
                    fn(
                        lookupQuery.trim(),
                        seriesText.trim().takeIf { it.isNotEmpty() },
                        issueText.trim().takeIf { it.isNotEmpty() },
                    )
                }.getOrDefault(emptyList())
                lookupResults = res
                lookupDone = true
                lookupLoading = false
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(max = 500.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.dialogBg)
                .border(1.dp, colors.cardBorder, RoundedCornerShape(16.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Pinned Header
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(Res.string.comic_library_edit_metadata),
                    color = colors.text,
                    style = NoteeStyle().copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                )
                Text(
                    text = stringResource(Res.string.comic_library_edit_metadata_hint),
                    color = colors.textMuted,
                    style = NoteeStyle().copy(fontSize = SmallTextSize),
                )
            }

            // Scrollable Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (onLookupMetadata != null) {
                    val boxShape = RoundedCornerShape(10.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(boxShape)
                            .background(colors.insetBg)
                            .border(1.dp, colors.cardBorder, boxShape)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.comic_lookup_section_title),
                            color = colors.text,
                            style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = lookupQuery,
                                onValueChange = { lookupQuery = it },
                                placeholder = { Text(stringResource(Res.string.comic_lookup_query_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = runLookup,
                                enabled = !lookupLoading && lookupQuery.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                                shape = RoundedCornerShape(CornerShapeInSize),
                            ) {
                                Text(
                                    text = stringResource(Res.string.comic_lookup_search_button),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }

                        if (lookupLoading) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(
                                    color = colors.accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(Res.string.comic_lookup_searching),
                                    color = colors.textMuted,
                                    style = NoteeStyle().copy(fontSize = 11.5.sp),
                                )
                            }
                        } else if (lookupDone && lookupResults.isEmpty()) {
                            Text(
                                text = stringResource(Res.string.comic_lookup_no_results),
                                color = colors.textMuted,
                                style = NoteeStyle().copy(fontSize = 11.5.sp),
                            )
                        } else if (lookupResults.isNotEmpty()) {
                            Text(
                                text = stringResource(Res.string.comic_lookup_apply_hint),
                                color = colors.textMuted,
                                style = NoteeStyle().copy(fontSize = 11.sp),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (cand in lookupResults.take(6)) {
                                    ComicLookupCandidateCard(
                                        candidate = cand,
                                        onApply = {
                                            titleText = cand.title
                                            if (!cand.series.isNullOrBlank()) seriesText = cand.series
                                            if (!cand.issueNumber.isNullOrBlank()) issueText = cand.issueNumber
                                            if (!cand.writer.isNullOrBlank()) writerText = cand.writer
                                            if (!cand.penciller.isNullOrBlank()) pencillerText = cand.penciller
                                            if (!cand.publisher.isNullOrBlank()) publisherText = cand.publisher
                                            if (cand.year != null) yearText = cand.year.toString()
                                            if (!cand.genre.isNullOrBlank()) genreText = cand.genre
                                            if (!cand.summary.isNullOrBlank()) summaryText = cand.summary
                                            if (cand.isManga) mangaChecked = true
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = titleText,
                    onValueChange = { titleText = it },
                    label = { Text(stringResource(Res.string.comic_library_field_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = seriesText,
                        onValueChange = { seriesText = it },
                        label = { Text(stringResource(Res.string.comic_library_field_series)) },
                        singleLine = true,
                        modifier = Modifier.weight(2f),
                    )
                    OutlinedTextField(
                        value = issueText,
                        onValueChange = { issueText = it },
                        label = { Text(stringResource(Res.string.comic_library_field_issue)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = writerText,
                        onValueChange = { writerText = it },
                        label = { Text(stringResource(Res.string.comic_library_field_writer)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = pencillerText,
                        onValueChange = { pencillerText = it },
                        label = { Text(stringResource(Res.string.comic_library_field_penciller)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = publisherText,
                        onValueChange = { publisherText = it },
                        label = { Text(stringResource(Res.string.comic_library_field_publisher)) },
                        singleLine = true,
                        modifier = Modifier.weight(2f),
                    )
                    OutlinedTextField(
                        value = yearText,
                        onValueChange = { input -> yearText = input.filter { it.isDigit() }.take(4) },
                        label = { Text(stringResource(Res.string.comic_library_field_year)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = genreText,
                    onValueChange = { genreText = it },
                    label = { Text(stringResource(Res.string.comic_library_field_genre)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = summaryText,
                    onValueChange = { summaryText = it },
                    label = { Text(stringResource(Res.string.comic_library_field_summary)) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(role = Role.Checkbox) { favoriteChecked = !favoriteChecked }
                            .padding(end = 4.dp),
                    ) {
                        Checkbox(
                            checked = favoriteChecked,
                            onCheckedChange = { favoriteChecked = it },
                            colors = CheckboxDefaults.colors(checkedColor = Color(0xFFF59E0B)),
                        )
                        Text(
                            text = stringResource(Res.string.comic_library_field_favorite),
                            color = colors.text,
                            style = NoteeStyle().copy(fontSize = 13.sp),
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(role = Role.Checkbox) { mangaChecked = !mangaChecked }
                            .padding(end = 4.dp),
                    ) {
                        Checkbox(
                            checked = mangaChecked,
                            onCheckedChange = { mangaChecked = it },
                            colors = CheckboxDefaults.colors(checkedColor = colors.accent),
                        )
                        Text(
                            text = stringResource(Res.string.comic_library_field_manga),
                            color = colors.text,
                            style = NoteeStyle().copy(fontSize = 13.sp),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { onToggleRead(!item.progress.isRead) }) {
                        Text(
                            text = stringResource(
                                if (item.progress.isRead) Res.string.comic_library_mark_unread else Res.string.comic_library_mark_read,
                            ),
                            color = colors.accent,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onOpenNote != null) {
                            TextButton(onClick = onOpenNote) {
                                Text(text = stringResource(Res.string.comic_library_open_note), color = colors.text)
                            }
                        }
                        if (onRemovePdf != null) {
                            TextButton(onClick = onRemovePdf) {
                                Text(text = stringResource(Res.string.comic_remove_from_library), color = colors.error)
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.dividerSoft)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(Res.string.comic_crop_cancel), color = colors.textMuted)
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        onSave(
                            ComicMetadataEditPayload(
                                title = titleText.trim().takeIf { it.isNotEmpty() },
                                series = seriesText.trim().takeIf { it.isNotEmpty() },
                                issueNumber = issueText.trim().takeIf { it.isNotEmpty() },
                                isManga = mangaChecked,
                                isFavorite = favoriteChecked,
                                writer = writerText.trim().takeIf { it.isNotEmpty() },
                                penciller = pencillerText.trim().takeIf { it.isNotEmpty() },
                                publisher = publisherText.trim().takeIf { it.isNotEmpty() },
                                year = yearText.trim().toIntOrNull()?.takeIf { it in 1800..2200 },
                                genre = genreText.trim().takeIf { it.isNotEmpty() },
                                summary = summaryText.trim().takeIf { it.isNotEmpty() },
                            ),
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                    shape = RoundedCornerShape(CornerShapeInSize),
                ) {
                    Text(stringResource(Res.string.color_custom_confirm))
                }
            }
        }
    }
}

@Composable
private fun ComicLookupCandidateCard(
    candidate: ComicMetadataCandidate,
    onApply: () -> Unit,
) {
    val colors = Notee.colors
    val shape = RoundedCornerShape(8.dp)
    val badgeBg = when (candidate.provider) {
        ComicLookupProvider.BNF -> Color(0xFF1E40AF)
        ComicLookupProvider.MANGADEX -> Color(0xFFC2410C)
        ComicLookupProvider.WIKIPEDIA_FR -> Color(0xFF374151)
        ComicLookupProvider.OPEN_LIBRARY -> Color(0xFF065F46)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardBg)
            .border(1.dp, colors.cardBorder, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onApply)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(badgeBg)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            ) {
                Text(
                    text = candidate.provider.badgeLabel,
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle().copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                )
            }
            val header = buildString {
                if (!candidate.series.isNullOrBlank() && candidate.series != candidate.title) {
                    append(candidate.series)
                    if (!candidate.issueNumber.isNullOrBlank()) append(" #${candidate.issueNumber}")
                    append(" · ")
                } else if (!candidate.issueNumber.isNullOrBlank()) {
                    append("#${candidate.issueNumber} · ")
                }
                append(candidate.title)
            }
            Text(
                text = header,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                modifier = Modifier.weight(1f),
            )
        }
        val subtitle = listOfNotNull(
            candidate.authorsLine,
            candidate.publisher,
            candidate.year?.toString(),
        ).joinToString(" · ")
        if (subtitle.isNotEmpty()) {
            Text(
                text = subtitle,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 11.sp),
            )
        }
        if (!candidate.summary.isNullOrBlank()) {
            Text(
                text = candidate.summary,
                color = colors.textMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 11.sp, lineHeight = 14.sp),
            )
        }
    }
}
