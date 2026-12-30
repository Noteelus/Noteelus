package com.melanoxy.noteelus.feature.comic

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Folder
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FolderPlus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.Search
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.accentColorOf
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_gallery_clear_search
import com.melanoxy.noteelus.core.resources.action_item_comic_library
import com.melanoxy.noteelus.core.resources.comic_library_close_a11y
import com.melanoxy.noteelus.core.resources.comic_library_continue_reading
import com.melanoxy.noteelus.core.resources.comic_library_empty_subtitle
import com.melanoxy.noteelus.core.resources.comic_library_empty_title
import com.melanoxy.noteelus.core.resources.comic_library_filter_all
import com.melanoxy.noteelus.core.resources.comic_library_filter_favorites
import com.melanoxy.noteelus.core.resources.comic_library_filter_read
import com.melanoxy.noteelus.core.resources.comic_library_filter_reading
import com.melanoxy.noteelus.core.resources.comic_library_filter_unread
import com.melanoxy.noteelus.core.resources.comic_library_import
import com.melanoxy.noteelus.core.resources.comic_library_no_results
import com.melanoxy.noteelus.core.resources.comic_library_reset_filters
import com.melanoxy.noteelus.core.resources.comic_library_search_hint
import com.melanoxy.noteelus.core.resources.comic_library_sort_progress
import com.melanoxy.noteelus.core.resources.comic_library_sort_recent
import com.melanoxy.noteelus.core.resources.comic_library_sort_title
import com.melanoxy.noteelus.core.resources.comic_library_sort_updated
import com.melanoxy.noteelus.core.resources.comic_library_standalone_series
import com.melanoxy.noteelus.core.resources.comic_library_view_grid
import com.melanoxy.noteelus.core.resources.comic_library_view_list
import com.melanoxy.noteelus.core.resources.comic_library_view_series
import com.melanoxy.noteelus.core.resources.comic_sources_add_folder
import com.melanoxy.noteelus.core.resources.comic_sources_button
import com.melanoxy.noteelus.core.resources.comic_sources_indexing
import com.melanoxy.noteelus.core.resources.comic_sources_item_count
import com.melanoxy.noteelus.feature.shell.actionBar.ComicLibraryEntrySign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.jetbrains.compose.resources.stringResource

private const val ASYNC_DERIVE_THRESHOLD = 300
private const val SEARCH_DEBOUNCE_MS = 150L

private data class DerivedLibraryState(
    val counts: ComicLibraryCounts = ComicLibraryCounts(),
    val continueReading: List<ComicLibraryItem> = emptyList(),
    val filtered: List<ComicLibraryItem> = emptyList(),
    val sortedItems: List<ComicLibraryItem> = emptyList(),
    val seriesGroups: List<ComicSeriesGroup> = emptyList(),
)

private fun computeDerivedLibraryState(
    items: List<ComicLibraryItem>,
    filter: ComicLibraryFilter,
    query: String,
    sortOrder: ComicLibrarySort,
    standaloneLabel: String,
): DerivedLibraryState {
    val counts = computeComicLibraryCounts(items)
    val continueReading = continueReadingComics(items)
    val searchResult = searchComicLibrary(items, filter, query)
    val sortedItems = sortComicItemsByRelevance(searchResult.items, sortOrder, searchResult.scoresByUniqueKey)
    val seriesGroups = sortComicSeriesGroupsByRelevance(
        groupComicsIntoSeries(searchResult.items, standaloneLabel),
        sortOrder,
        searchResult.scoresByUniqueKey,
    )
    return DerivedLibraryState(
        counts = counts,
        continueReading = continueReading,
        filtered = searchResult.items,
        sortedItems = sortedItems,
        seriesGroups = seriesGroups,
    )
}

/**
 * Editorial Catalog ("Concept C") of Noteelus's standalone "Bibliothèque" Place:
 * - Clean header with unified search, sort cycle, and Grid/List switcher (floating island on phones)
 * - Breathable filter strip (`Tous`, `Favoris`, `En cours`, `Non lus`, `Lus`, `Séries`)
 * - Smart anti-crop cover framing + typographic editorial fallback covers
 * - Virtualized Series Detail view with blurred hero cover, metadata, synopsis, and volumes
 * - Persists `viewMode`, `displayLayout`, and `sortOrder` per device via [ComicReaderPreferences]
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
    preferences: ComicReaderPreferences? = null,
    searchFocusSignal: Int = 0,
    onOpenDrawer: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    isTouch: Boolean = remember { !platformIsDesktop() },
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    var filter by remember { mutableStateOf(ComicLibraryFilter.ALL) }
    var viewMode by remember(preferences) {
        mutableStateOf(preferences?.loadLibraryViewMode() ?: ComicLibraryViewMode.SERIES)
    }
    var displayLayout by remember(preferences) {
        mutableStateOf(preferences?.loadLibraryDisplayLayout() ?: ComicLibraryDisplayLayout.GRID)
    }
    var sortOrder by remember(preferences) {
        mutableStateOf(preferences?.loadLibrarySortOrder() ?: ComicLibrarySort.RECENT)
    }
    var expandedSeriesKey by remember { mutableStateOf<String?>(null) }
    var editingItem by remember { mutableStateOf<ComicLibraryItem?>(null) }
    val islandState = remember { ComicLibraryFloatingIslandState() }
    val gridState = rememberLazyGridState()
    val searchFocusRequester = remember { FocusRequester() }
    val latestSearchQuery by rememberUpdatedState(searchQuery)

    LaunchedEffect(expandedSeriesKey) {
        if (expandedSeriesKey != null) islandState.collapse()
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

    val setDisplayLayoutAndPersist: (ComicLibraryDisplayLayout) -> Unit = { next ->
        displayLayout = next
        preferences?.saveLibraryDisplayLayout(next)
    }
    val cycleSort: () -> Unit = {
        val next = when (sortOrder) {
            ComicLibrarySort.RECENT -> ComicLibrarySort.UPDATED
            ComicLibrarySort.UPDATED -> ComicLibrarySort.TITLE_AZ
            ComicLibrarySort.TITLE_AZ -> ComicLibrarySort.PROGRESS
            ComicLibrarySort.PROGRESS -> ComicLibrarySort.RECENT
        }
        sortOrder = next
        preferences?.saveLibrarySortOrder(next)
    }
    val toggleDisplayLayout: () -> Unit = {
        setDisplayLayoutAndPersist(
            if (displayLayout == ComicLibraryDisplayLayout.GRID) {
                ComicLibraryDisplayLayout.LIST
            } else {
                ComicLibraryDisplayLayout.GRID
            },
        )
    }
    val toggleViewMode: () -> Unit = {
        val next = if (viewMode == ComicLibraryViewMode.SERIES) {
            ComicLibraryViewMode.GRID
        } else {
            ComicLibraryViewMode.SERIES
        }
        viewMode = next
        preferences?.saveLibraryViewMode(next)
    }

    val standaloneLabel = stringResource(Res.string.comic_library_standalone_series)

    // Synchronous derivation for small libraries (instant UI/tests); debounced off-main for large collections.
    var debouncedQuery by remember { mutableStateOf(searchQuery) }
    LaunchedEffect(searchQuery, items.size > ASYNC_DERIVE_THRESHOLD) {
        if (items.size <= ASYNC_DERIVE_THRESHOLD || searchQuery.isEmpty()) {
            debouncedQuery = searchQuery
        } else {
            delay(SEARCH_DEBOUNCE_MS)
            debouncedQuery = searchQuery
        }
    }

    val syncDerived = remember(items, filter, searchQuery, sortOrder, standaloneLabel) {
        if (items.size <= ASYNC_DERIVE_THRESHOLD) {
            computeDerivedLibraryState(items, filter, searchQuery, sortOrder, standaloneLabel)
        } else {
            null
        }
    }
    var asyncDerived by remember { mutableStateOf(DerivedLibraryState()) }
    LaunchedEffect(items, filter, debouncedQuery, sortOrder, standaloneLabel) {
        if (items.size > ASYNC_DERIVE_THRESHOLD) {
            asyncDerived = withContext(Dispatchers.Default) {
                computeDerivedLibraryState(items, filter, debouncedQuery, sortOrder, standaloneLabel)
            }
        }
    }

    val derived = syncDerived ?: asyncDerived
    val counts = derived.counts
    val continueReading = derived.continueReading
    val filtered = derived.filtered
    val sortedItems = derived.sortedItems
    val seriesGroups = derived.seriesGroups
    val activeSeriesGroup = remember(seriesGroups, expandedSeriesKey) {
        expandedSeriesKey?.let { key -> seriesGroups.firstOrNull { it.uniqueKey == key } }
    }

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
            .background(colors.windowBg),
    ) {
        val isCompact = maxWidth < 640.dp
        val useMobileIsland = isTouch && isCompact
        val isPhoneGrid = maxWidth < 540.dp
        val isWideList = maxWidth >= 860.dp
        val sidePadding = if (isCompact) 16.dp else 24.dp

        LaunchedEffect(searchFocusSignal) {
            if (searchFocusSignal > 0) {
                expandedSeriesKey = null
                if (useMobileIsland) {
                    islandState.openSearch()
                } else {
                    yield()
                    runCatching { searchFocusRequester.requestFocus() }
                }
            }
        }

        if (activeSeriesGroup != null) {
            ComicSeriesDetailView(
                group = activeSeriesGroup,
                isCompact = isCompact,
                loadCover = loadCover,
                onBack = { expandedSeriesKey = null },
                onOpenComic = { comic -> handleOpenComic(comic, activeSeriesGroup.items) },
                onToggleFavorite = onToggleFavorite,
                onEditComic = { editingItem = it },
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                if (useMobileIsland) {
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
                            if (counts.all > 0) {
                                Text(
                                    text = stringResource(Res.string.comic_sources_item_count, counts.all),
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
                            if (counts.all > 0) {
                                Text(
                                    text = "${counts.all}",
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
                            focusRequester = searchFocusRequester,
                            matchCount = if (searchQuery.isNotBlank()) filtered.size else null,
                            modifier = Modifier.weight(1f).widthIn(min = 200.dp, max = 560.dp),
                        )

                        val sortLabel = stringResource(
                            when (sortOrder) {
                                ComicLibrarySort.RECENT -> Res.string.comic_library_sort_recent
                                ComicLibrarySort.UPDATED -> Res.string.comic_library_sort_updated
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
                                    .clickable(role = Role.Button) { setDisplayLayoutAndPersist(ComicLibraryDisplayLayout.GRID) },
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
                                    .clickable(role = Role.Button) { setDisplayLayoutAndPersist(ComicLibraryDisplayLayout.LIST) },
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
                    if (counts.favorites > 0 || filter == ComicLibraryFilter.FAVORITES) {
                        LibraryFilterChip(
                            label = stringResource(Res.string.comic_library_filter_favorites, counts.favorites),
                            active = filter == ComicLibraryFilter.FAVORITES,
                            accent = favGold,
                            onClick = { filter = ComicLibraryFilter.FAVORITES },
                        )
                    }
                    if (counts.reading > 0 || filter == ComicLibraryFilter.READING) {
                        LibraryFilterChip(
                            label = "${stringResource(Res.string.comic_library_filter_reading)} · ${counts.reading}",
                            active = filter == ComicLibraryFilter.READING,
                            accent = colors.accent,
                            onClick = { filter = ComicLibraryFilter.READING },
                        )
                    }
                    if (counts.unread > 0 || filter == ComicLibraryFilter.UNREAD) {
                        LibraryFilterChip(
                            label = "${stringResource(Res.string.comic_library_filter_unread)} · ${counts.unread}",
                            active = filter == ComicLibraryFilter.UNREAD,
                            accent = colors.accent,
                            onClick = { filter = ComicLibraryFilter.UNREAD },
                        )
                    }
                    if (counts.read > 0 || filter == ComicLibraryFilter.READ) {
                        LibraryFilterChip(
                            label = "${stringResource(Res.string.comic_library_filter_read)} · ${counts.read}",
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
                                if (isWideList) GridCells.Adaptive(minSize = 380.dp) else GridCells.Fixed(1)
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
                                            items(continueReading, key = { "cont_${it.uniqueKey}" }) { comic ->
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
                                    items(seriesGroups, key = { "list_${it.uniqueKey}" }) { group ->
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
                                                onClick = { expandedSeriesKey = group.uniqueKey },
                                                onToggleFavorite = null,
                                                onEdit = null,
                                            )
                                        }
                                    }
                                } else {
                                    items(sortedItems, key = { "list_item_${it.uniqueKey}" }) { comic ->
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
                                if (viewMode == ComicLibraryViewMode.SERIES) {
                                    items(seriesGroups, key = { "grid_${it.uniqueKey}" }) { group ->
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
                                                onClick = { expandedSeriesKey = group.uniqueKey },
                                            )
                                        }
                                    }
                                } else {
                                    items(sortedItems, key = { "grid_item_${it.uniqueKey}" }) { comic ->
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
private fun ComicLibrarySearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester = remember { FocusRequester() },
    matchCount: Int? = null,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val focusManager = LocalFocusManager.current
    var isFocused by remember { mutableStateOf(false) }
    val subtlePillBg = if (colors.isDark) Color.White.copy(alpha = 0.09f) else colors.insetBg
    val shape = RoundedCornerShape(999.dp)
    val hint = stringResource(Res.string.comic_library_search_hint)
    val clearDesc = stringResource(Res.string.a11y_gallery_clear_search)
    val borderColor = if (isFocused) colors.accent.copy(alpha = 0.55f) else Color.Transparent
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(shape)
            .background(subtlePillBg)
            .border(1.dp, borderColor, shape)
            .padding(start = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = NoteeIconPack.Search,
            contentDescription = null,
            tint = if (isFocused) colors.accent else colors.textMuted,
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
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { isFocused = it.isFocused }
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                            if (query.isNotEmpty()) {
                                onQueryChange("")
                            } else {
                                focusManager.clearFocus()
                            }
                            true
                        } else {
                            false
                        }
                    }
                    .semantics { contentDescription = hint },
            )
        }
        if (matchCount != null) {
            Text(
                text = "$matchCount",
                color = colors.textMuted,
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                modifier = Modifier.padding(end = 4.dp),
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
