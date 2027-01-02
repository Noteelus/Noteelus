package com.melanoxy.noteelus.feature.comic

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.core.common.PlatformOs
import com.melanoxy.noteelus.core.common.getPlatform
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.designsystem.components.NoteeHashLoader
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronRight
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Folder
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FolderPlus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Settings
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
import com.melanoxy.noteelus.core.resources.comic_hidden_hide_collection
import com.melanoxy.noteelus.core.resources.comic_hidden_unhide
import com.melanoxy.noteelus.core.resources.comic_library_close_a11y
import com.melanoxy.noteelus.core.resources.comic_library_empty_subtitle
import com.melanoxy.noteelus.core.resources.comic_library_empty_title
import com.melanoxy.noteelus.core.resources.comic_library_filter_all
import com.melanoxy.noteelus.core.resources.comic_library_filter_favorites
import com.melanoxy.noteelus.core.resources.comic_library_filter_hidden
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
import com.melanoxy.noteelus.core.resources.comic_library_view_folders
import com.melanoxy.noteelus.core.resources.comic_library_view_grid
import com.melanoxy.noteelus.core.resources.comic_library_view_list
import com.melanoxy.noteelus.core.resources.comic_library_view_stats
import com.melanoxy.noteelus.core.resources.comic_reading_order_title
import com.melanoxy.noteelus.core.resources.comic_semantic_badge_story
import com.melanoxy.noteelus.core.resources.comic_semantic_badge_visual
import com.melanoxy.noteelus.core.resources.comic_semantic_like_banner
import com.melanoxy.noteelus.core.resources.comic_semantic_mode_all
import com.melanoxy.noteelus.core.resources.comic_semantic_mode_story
import com.melanoxy.noteelus.core.resources.comic_semantic_mode_visual
import com.melanoxy.noteelus.core.resources.comic_sources_add_folder
import com.melanoxy.noteelus.data.search.semantic.ComicSemanticEngine
import com.melanoxy.noteelus.data.search.semantic.ComicSemanticHit
import com.melanoxy.noteelus.data.search.semantic.ComicSemanticMode
import com.melanoxy.noteelus.data.search.semantic.SemanticModality
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchBridge
import com.melanoxy.noteelus.core.resources.comic_sources_button
import com.melanoxy.noteelus.core.resources.comic_sources_indexing
import com.melanoxy.noteelus.core.resources.comic_sources_scanning
import com.melanoxy.noteelus.core.resources.comic_sources_item_count
import com.melanoxy.noteelus.feature.shell.actionBar.ComicLibraryEntrySign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.jetbrains.compose.resources.stringResource
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

private const val ASYNC_DERIVE_THRESHOLD = 300
private const val SEARCH_DEBOUNCE_MS = 150L

private enum class LibraryBodyPhase {
    LOADING,
    EMPTY,
    NO_RESULTS,
    CONTENT,
}

internal fun isFolderPathAncestorOrSame(target: List<String>, current: List<String>): Boolean =
    target.size <= current.size && current.subList(0, target.size) == target

internal class ComicFolderGridStateStore(
    private val createState: () -> LazyGridState = { LazyGridState() },
) {
    private val states = LinkedHashMap<List<String>, LazyGridState>()

    fun stateFor(path: List<String>): LazyGridState = states.getOrPut(path) { createState() }

    fun onNavigate(
        fromPath: List<String>,
        toPath: List<String>,
        currentlyDisplayedPath: List<String>,
    ) {
        if (!isFolderPathAncestorOrSame(toPath, fromPath)) {
            val iter = states.entries.iterator()
            while (iter.hasNext()) {
                val key = iter.next().key
                if (isFolderPathAncestorOrSame(toPath, key) && key != currentlyDisplayedPath) {
                    iter.remove()
                }
            }
        }
    }

    fun onDisplayedPathSettled(settledPath: List<String>) {
        val iter = states.entries.iterator()
        while (iter.hasNext()) {
            val key = iter.next().key
            if (!isFolderPathAncestorOrSame(key, settledPath)) {
                iter.remove()
            }
        }
    }

    internal fun trackedPaths(): Set<List<String>> = states.keys.toSet()
}

internal data class DerivedLibraryState(
    val query: String = "",
    val viewMode: ComicLibraryViewMode = ComicLibraryViewMode.SERIES,
    val folderPath: List<String> = emptyList(),
    val filter: ComicLibraryFilter = ComicLibraryFilter.ALL,
    val sortOrder: ComicLibrarySort = ComicLibrarySort.RECENT,
    val semanticResultSignature: Int = 0,
    val counts: ComicLibraryCounts = ComicLibraryCounts(),
    val continueEntries: List<ComicContinueEntry> = emptyList(),
    val allSeriesGroups: List<ComicSeriesGroup> = emptyList(),
    val filtered: List<ComicLibraryItem> = emptyList(),
    val sortedItems: List<ComicLibraryItem> = emptyList(),
    val seriesGroups: List<ComicSeriesGroup> = emptyList(),
    val browseEntries: List<ComicBrowseEntry> = emptyList(),
    val folderItems: List<ComicLibraryItem> = emptyList(),
    val folderReadingOrders: List<FolderReadingOrderItem> = emptyList(),
    val folderSeriesGroups: List<ComicSeriesGroup> = emptyList(),
    val semanticBadgeModalityBySeriesKey: Map<String, SemanticModality> = emptyMap(),
)

private fun computeSemanticResultSignature(
    semanticHitsBySeriesKey: Map<String, ComicSemanticHit>,
    forceShowSemanticAsMatch: Boolean,
): Int {
    if (semanticHitsBySeriesKey.isEmpty() && !forceShowSemanticAsMatch) return 0
    var h = if (forceShowSemanticAsMatch) 31 else 17
    for ((key, hit) in semanticHitsBySeriesKey) {
        h = 31 * h + key.hashCode()
        h = 31 * h + (hit.score * 1000f).toInt()
        h = 31 * h + hit.primaryModality.ordinal
    }
    return h
}

private fun filterMatchesItem(
    item: ComicLibraryItem,
    filter: ComicLibraryFilter,
    inProgressKeys: Set<String>? = null,
): Boolean = when (filter) {
    ComicLibraryFilter.ALL -> true
    ComicLibraryFilter.FAVORITES -> item.isFavorite
    ComicLibraryFilter.READING ->
        if (inProgressKeys != null) item.uniqueKey in inProgressKeys
        else item.readStatus == ComicReadStatus.READING
    ComicLibraryFilter.UNREAD -> item.readStatus == ComicReadStatus.UNREAD
    ComicLibraryFilter.READ -> item.readStatus == ComicReadStatus.READ
    ComicLibraryFilter.HIDDEN -> item.isHidden
}

private fun computeDerivedLibraryState(
    items: List<ComicLibraryItem>,
    filter: ComicLibraryFilter,
    query: String,
    sortOrder: ComicLibrarySort,
    viewMode: ComicLibraryViewMode,
    currentFolderPath: List<String>,
    standaloneLabel: String,
    readingOrders: List<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto> = emptyList(),
    cachedCounts: ComicLibraryCounts? = null,
    cachedContinueEntries: List<ComicContinueEntry>? = null,
    cachedAllSeriesGroups: List<ComicSeriesGroup>? = null,
    requireAllSeriesGroups: Boolean = true,
    dismissedContinue: Map<String, Long> = emptyMap(),
    ignoredContinue: Set<String> = emptySet(),
    semanticHitsBySeriesKey: Map<String, ComicSemanticHit> = emptyMap(),
    forceShowSemanticAsMatch: Boolean = false,
): DerivedLibraryState {
    val counts = cachedCounts ?: computeComicLibraryCounts(items)
    val continueEntries = cachedContinueEntries ?: buildContinueReadingCarousel(items, dismissedContinue, ignoredContinue)
    val needAllGroups = requireAllSeriesGroups || (query.isNotBlank() && semanticHitsBySeriesKey.isNotEmpty())
    val allSeriesGroups = when {
        cachedAllSeriesGroups != null -> cachedAllSeriesGroups
        needAllGroups -> groupComicsIntoSeries(items, standaloneLabel)
        else -> emptyList()
    }
    val searchResult = searchComicLibrary(items, filter, query)

    var mergedFiltered = searchResult.items
    val mergedScores = if (searchResult.scoresByUniqueKey.isEmpty()) {
        HashMap()
    } else {
        HashMap(searchResult.scoresByUniqueKey)
    }
    val badgeModalityBySeriesKey = HashMap<String, SemanticModality>()
    val readingSeriesItems = if (filter == ComicLibraryFilter.READING) inProgressSeriesItems(items) else null
    val readingSeriesKeys = if (query.isNotBlank() && readingSeriesItems != null) {
        readingSeriesItems.mapTo(HashSet(readingSeriesItems.size)) { it.uniqueKey }
    } else null

    if (query.isNotBlank() && semanticHitsBySeriesKey.isNotEmpty()) {
        val allGroupByKey = buildMap<String, ComicSeriesGroup>(allSeriesGroups.size * 2) {
            for (sg in allSeriesGroups) {
                put(sg.uniqueKey, sg)
                if (sg.isStandaloneBucket) {
                    for (it in sg.items) {
                        put(
                            "album|${it.uniqueKey}",
                            ComicSeriesGroup(
                                seriesName = cleanComicDisplayTitle(it.effectiveTitle),
                                isStandaloneBucket = false,
                                items = listOf(it),
                            ),
                        )
                    }
                } else if (sg.items.size == 1) {
                    put("album|${sg.leadItem.uniqueKey}", sg)
                }
            }
        }
        val lexicalUniqueKeys = searchResult.items.mapTo(HashSet(searchResult.items.size)) { it.uniqueKey }
        val semanticAdded = ArrayList<ComicLibraryItem>()
        val sortedHits = semanticHitsBySeriesKey.values.sortedByDescending { it.score }

        if (forceShowSemanticAsMatch) {
            for (hit in sortedHits) {
                val sg = allGroupByKey[hit.seriesKey] ?: continue
                badgeModalityBySeriesKey[sg.uniqueKey] = hit.primaryModality
                val syntheticScore = (hit.score * 500f).toInt().coerceAtLeast(1)
                for (it in sg.items) {
                    if (!filterMatchesItem(it, filter, readingSeriesKeys)) continue
                    semanticAdded += it
                    mergedScores[it.uniqueKey] = syntheticScore
                }
            }
            if (semanticAdded.isNotEmpty()) {
                mergedFiltered = semanticAdded
            }
        } else {
            for (hit in sortedHits) {
                val sg = allGroupByKey[hit.seriesKey] ?: continue
                val syntheticScore = (hit.score * 320f).toInt().coerceAtLeast(1)
                var addedAny = false
                for (it in sg.items) {
                    if (!filterMatchesItem(it, filter, readingSeriesKeys)) continue
                    if (it.uniqueKey in lexicalUniqueKeys) continue
                    semanticAdded += it
                    mergedScores[it.uniqueKey] = syntheticScore
                    addedAny = true
                }
                if (addedAny) {
                    badgeModalityBySeriesKey[sg.uniqueKey] = hit.primaryModality
                }
            }
            if (semanticAdded.isNotEmpty()) {
                mergedFiltered = searchResult.items + semanticAdded
            }
        }
    }

    val isFolderBrowse = viewMode == ComicLibraryViewMode.SERIES && query.isBlank()
    val sortedItems = if (viewMode == ComicLibraryViewMode.GRID) {
        sortComicItemsByRelevance(mergedFiltered, sortOrder, mergedScores)
    } else {
        emptyList()
    }
    val seriesSourceItems = if (query.isBlank() && readingSeriesItems != null) readingSeriesItems else mergedFiltered
    val seriesGroups = if (!isFolderBrowse && viewMode == ComicLibraryViewMode.SERIES) {
        sortComicSeriesGroupsByRelevance(
            groupComicsIntoSeries(seriesSourceItems, standaloneLabel),
            sortOrder,
            mergedScores,
        )
    } else {
        emptyList()
    }
    val browseEntries = if (isFolderBrowse) {
        buildComicFolderView(seriesSourceItems, currentFolderPath, sortOrder)
    } else {
        emptyList()
    }
    val folderItems = if (isFolderBrowse && currentFolderPath.isNotEmpty()) {
        itemsInsideComicFolder(items, currentFolderPath)
    } else {
        emptyList()
    }
    val folderReadingOrders = if (
        isFolderBrowse &&
        currentFolderPath.isNotEmpty() &&
        readingOrders.isNotEmpty() &&
        folderItems.isNotEmpty()
    ) {
        findFolderReadingOrders(
            orders = readingOrders,
            folderItems = folderItems,
            allItems = items,
        )
    } else {
        emptyList()
    }
    val folderSeriesGroups = if (
        isFolderBrowse &&
        currentFolderPath.isNotEmpty() &&
        folderReadingOrders.isEmpty() &&
        folderItems.size >= 2 &&
        allSeriesGroups.isNotEmpty()
    ) {
        val keys = folderItems.mapTo(HashSet(folderItems.size)) { it.uniqueKey }
        allSeriesGroups.filter { sg ->
            !sg.isStandaloneBucket && sg.items.any { it.uniqueKey in keys }
        }
    } else {
        emptyList()
    }
    return DerivedLibraryState(
        query = query,
        viewMode = viewMode,
        folderPath = currentFolderPath,
        filter = filter,
        sortOrder = sortOrder,
        semanticResultSignature = computeSemanticResultSignature(semanticHitsBySeriesKey, forceShowSemanticAsMatch),
        counts = counts,
        continueEntries = continueEntries,
        allSeriesGroups = allSeriesGroups,
        filtered = mergedFiltered,
        sortedItems = sortedItems,
        seriesGroups = seriesGroups,
        browseEntries = browseEntries,
        folderItems = folderItems,
        folderReadingOrders = folderReadingOrders,
        folderSeriesGroups = folderSeriesGroups,
        semanticBadgeModalityBySeriesKey = badgeModalityBySeriesKey,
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
    onOpenComicAtPage: ((item: ComicLibraryItem, playlist: List<ComicLibraryItem>, pageIndex: Int) -> Unit)? = null,
    openComicSession: (suspend (ComicLibraryItem, (Float) -> Unit) -> com.melanoxy.noteelus.core.platform.ComicBookSession?)? = null,
    readingOrders: List<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto> = emptyList(),
    onSaveReadingOrder: ((com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto) -> Unit)? = null,
    onDeleteReadingOrder: ((String) -> Unit)? = null,
    onToggleOrderEntryRead: ((String, String, Boolean) -> Unit)? = null,
    loadNoteTableCandidates: (suspend () -> List<NoteTableCandidate>)? = null,
    onEditMetadata: (item: ComicLibraryItem, update: ComicMetadataEditPayload) -> Unit,
    onToggleFavorite: (ComicLibraryItem, isFavorite: Boolean) -> Unit = { _, _ -> },
    onToggleRead: (ComicLibraryItem, isRead: Boolean) -> Unit,
    onRemovePdfFromLibrary: (ComicLibraryItem) -> Unit,
    onLookupMetadata: (suspend (query: String, seriesHint: String?, issueHint: String?) -> List<ComicMetadataCandidate>)? = null,
    onOpenOfflineItem: ((ComicLibraryItem) -> Unit)? = null,
    isDriveSignedIn: Boolean = false,
    onRequestDriveBacking: ((ComicLibraryItem, Boolean) -> Unit)? = null,
    onOpenNote: ((Long) -> Unit)? = null,
    onImportComics: (() -> Unit)? = null,
    onManageSources: (() -> Unit)? = null,
    duplicateCount: Int = 0,
    indexingProgress: Pair<Int, Int>? = null,
    preferences: ComicReaderPreferences? = null,
    searchFocusSignal: Int = 0,
    onOpenDrawer: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    isTouch: Boolean = remember { !platformIsDesktop() },
    modifier: Modifier = Modifier,
) = ComicLibraryScreenImpl(
    items = items,
    isLoading = isLoading,
    sessionCache = null,
    ignoredContinue = null,
    onIgnoreContinueChange = null,
    searchQuery = searchQuery,
    onSearchQueryChange = onSearchQueryChange,
    loadCover = loadCover,
    onOpenComic = onOpenComic,
    onOpenComicAtPage = onOpenComicAtPage,
    openComicSession = openComicSession,
    readingOrders = readingOrders,
    onSaveReadingOrder = onSaveReadingOrder,
    onDeleteReadingOrder = onDeleteReadingOrder,
    onToggleOrderEntryRead = onToggleOrderEntryRead,
    loadNoteTableCandidates = loadNoteTableCandidates,
    onEditMetadata = onEditMetadata,
    onToggleFavorite = onToggleFavorite,
    onToggleRead = onToggleRead,
    onRemovePdfFromLibrary = onRemovePdfFromLibrary,
    onLookupMetadata = onLookupMetadata,
    onOpenOfflineItem = onOpenOfflineItem,
    isDriveSignedIn = isDriveSignedIn,
    onRequestDriveBacking = onRequestDriveBacking,
    onOpenNote = onOpenNote,
    onImportComics = onImportComics,
    onManageSources = onManageSources,
    duplicateCount = duplicateCount,
    indexingProgress = indexingProgress,
    preferences = preferences,
    searchFocusSignal = searchFocusSignal,
    onOpenDrawer = onOpenDrawer,
    onClose = onClose,
    isTouch = isTouch,
    modifier = modifier,
)

@Composable
internal fun ComicLibraryScreen(
    items: List<ComicLibraryItem>,
    isLoading: Boolean = false,
    sessionCache: ComicLibrarySessionCache?,
    ignoredContinue: Set<String>? = null,
    onIgnoreContinueChange: ((Set<String>) -> Unit)? = null,
    selectedContinue: ContinueCarouselSelection? = null,
    onSelectedContinueChange: ((ContinueCarouselSelection?) -> Unit)? = null,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    loadCover: suspend (ComicLibraryItem, maxWidthPx: Int) -> ComicPageImage?,
    onOpenComic: (item: ComicLibraryItem, playlist: List<ComicLibraryItem>) -> Unit,
    onOpenComicAtPage: ((item: ComicLibraryItem, playlist: List<ComicLibraryItem>, pageIndex: Int) -> Unit)? = null,
    openComicSession: (suspend (ComicLibraryItem, (Float) -> Unit) -> com.melanoxy.noteelus.core.platform.ComicBookSession?)? = null,
    readingOrders: List<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto> = emptyList(),
    onSaveReadingOrder: ((com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto) -> Unit)? = null,
    onDeleteReadingOrder: ((String) -> Unit)? = null,
    onToggleOrderEntryRead: ((String, String, Boolean) -> Unit)? = null,
    loadNoteTableCandidates: (suspend () -> List<NoteTableCandidate>)? = null,
    onEditMetadata: (item: ComicLibraryItem, update: ComicMetadataEditPayload) -> Unit,
    onToggleFavorite: (ComicLibraryItem, isFavorite: Boolean) -> Unit = { _, _ -> },
    onToggleRead: (ComicLibraryItem, isRead: Boolean) -> Unit,
    onRemovePdfFromLibrary: (ComicLibraryItem) -> Unit,
    onLookupMetadata: (suspend (query: String, seriesHint: String?, issueHint: String?) -> List<ComicMetadataCandidate>)? = null,
    onOpenOfflineItem: ((ComicLibraryItem) -> Unit)? = null,
    isDriveSignedIn: Boolean = false,
    onRequestDriveBacking: ((ComicLibraryItem, Boolean) -> Unit)? = null,
    onOpenNote: ((Long) -> Unit)? = null,
    onImportComics: (() -> Unit)? = null,
    onManageSources: (() -> Unit)? = null,
    duplicateCount: Int = 0,
    indexingProgress: Pair<Int, Int>? = null,
    preferences: ComicReaderPreferences? = null,
    searchFocusSignal: Int = 0,
    onOpenDrawer: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    isTouch: Boolean = remember { !platformIsDesktop() },
    isHiddenUnlocked: Boolean = false,
    onToggleHideFolderPath: ((List<String>, List<ComicLibraryItem>) -> Unit)? = null,
    isFolderPathDirectlyHidden: (List<String>, List<ComicLibraryItem>) -> Boolean = { _, _ -> false },
    onToggleHideSeries: ((ComicSeriesGroup, List<String>?) -> Unit)? = null,
    onToggleHideComic: ((ComicLibraryItem, Boolean) -> Unit)? = null,
    isComicDirectlyHidden: (ComicLibraryItem) -> Boolean = { it.isHidden },
    isComicHiddenInherited: (ComicLibraryItem) -> Boolean = { false },
    readingActivity: List<com.melanoxy.noteelus.core.database.entities.comic.ComicReadingActivityEntity> = emptyList(),
    onStartSemanticIndex: (() -> Unit)? = null,
    isSemanticDesktopSupported: Boolean = false,
    isSemanticTextReady: Boolean = false,
    isSemanticVisionReady: Boolean = false,
    modifier: Modifier = Modifier,
) = ComicLibraryScreenImpl(
    items = items,
    isLoading = isLoading,
    sessionCache = sessionCache,
    ignoredContinue = ignoredContinue,
    onIgnoreContinueChange = onIgnoreContinueChange,
    selectedContinue = selectedContinue,
    onSelectedContinueChange = onSelectedContinueChange,
    searchQuery = searchQuery,
    onSearchQueryChange = onSearchQueryChange,
    loadCover = loadCover,
    onOpenComic = onOpenComic,
    onOpenComicAtPage = onOpenComicAtPage,
    openComicSession = openComicSession,
    readingOrders = readingOrders,
    onSaveReadingOrder = onSaveReadingOrder,
    onDeleteReadingOrder = onDeleteReadingOrder,
    onToggleOrderEntryRead = onToggleOrderEntryRead,
    loadNoteTableCandidates = loadNoteTableCandidates,
    onEditMetadata = onEditMetadata,
    onToggleFavorite = onToggleFavorite,
    onToggleRead = onToggleRead,
    onRemovePdfFromLibrary = onRemovePdfFromLibrary,
    onLookupMetadata = onLookupMetadata,
    onOpenOfflineItem = onOpenOfflineItem,
    isDriveSignedIn = isDriveSignedIn,
    onRequestDriveBacking = onRequestDriveBacking,
    onOpenNote = onOpenNote,
    onImportComics = onImportComics,
    onManageSources = onManageSources,
    duplicateCount = duplicateCount,
    indexingProgress = indexingProgress,
    preferences = preferences,
    searchFocusSignal = searchFocusSignal,
    onOpenDrawer = onOpenDrawer,
    onClose = onClose,
    isTouch = isTouch,
    isHiddenUnlocked = isHiddenUnlocked,
    onToggleHideFolderPath = onToggleHideFolderPath,
    isFolderPathDirectlyHidden = isFolderPathDirectlyHidden,
    onToggleHideSeries = onToggleHideSeries,
    onToggleHideComic = onToggleHideComic,
    isComicDirectlyHidden = isComicDirectlyHidden,
    isComicHiddenInherited = isComicHiddenInherited,
    readingActivity = readingActivity,
    onStartSemanticIndex = onStartSemanticIndex,
    isSemanticDesktopSupported = isSemanticDesktopSupported,
    isSemanticTextReady = isSemanticTextReady,
    isSemanticVisionReady = isSemanticVisionReady,
    modifier = modifier,
)

@Composable
private fun ComicLibraryScreenImpl(
    items: List<ComicLibraryItem>,
    isLoading: Boolean = false,
    sessionCache: ComicLibrarySessionCache? = null,
    ignoredContinue: Set<String>? = null,
    onIgnoreContinueChange: ((Set<String>) -> Unit)? = null,
    selectedContinue: ContinueCarouselSelection? = null,
    onSelectedContinueChange: ((ContinueCarouselSelection?) -> Unit)? = null,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    loadCover: suspend (ComicLibraryItem, maxWidthPx: Int) -> ComicPageImage?,
    onOpenComic: (item: ComicLibraryItem, playlist: List<ComicLibraryItem>) -> Unit,
    onOpenComicAtPage: ((item: ComicLibraryItem, playlist: List<ComicLibraryItem>, pageIndex: Int) -> Unit)? = null,
    openComicSession: (suspend (ComicLibraryItem, (Float) -> Unit) -> com.melanoxy.noteelus.core.platform.ComicBookSession?)? = null,
    readingOrders: List<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto> = emptyList(),
    onSaveReadingOrder: ((com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto) -> Unit)? = null,
    onDeleteReadingOrder: ((String) -> Unit)? = null,
    onToggleOrderEntryRead: ((String, String, Boolean) -> Unit)? = null,
    loadNoteTableCandidates: (suspend () -> List<NoteTableCandidate>)? = null,
    onEditMetadata: (item: ComicLibraryItem, update: ComicMetadataEditPayload) -> Unit,
    onToggleFavorite: (ComicLibraryItem, isFavorite: Boolean) -> Unit = { _, _ -> },
    onToggleRead: (ComicLibraryItem, isRead: Boolean) -> Unit,
    onRemovePdfFromLibrary: (ComicLibraryItem) -> Unit,
    onLookupMetadata: (suspend (query: String, seriesHint: String?, issueHint: String?) -> List<ComicMetadataCandidate>)? = null,
    onOpenOfflineItem: ((ComicLibraryItem) -> Unit)? = null,
    isDriveSignedIn: Boolean = false,
    onRequestDriveBacking: ((ComicLibraryItem, Boolean) -> Unit)? = null,
    onOpenNote: ((Long) -> Unit)? = null,
    onImportComics: (() -> Unit)? = null,
    onManageSources: (() -> Unit)? = null,
    duplicateCount: Int = 0,
    indexingProgress: Pair<Int, Int>? = null,
    preferences: ComicReaderPreferences? = null,
    searchFocusSignal: Int = 0,
    onOpenDrawer: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    isTouch: Boolean = remember { !platformIsDesktop() },
    isHiddenUnlocked: Boolean = false,
    onToggleHideFolderPath: ((List<String>, List<ComicLibraryItem>) -> Unit)? = null,
    isFolderPathDirectlyHidden: (List<String>, List<ComicLibraryItem>) -> Boolean = { _, _ -> false },
    onToggleHideSeries: ((ComicSeriesGroup, List<String>?) -> Unit)? = null,
    onToggleHideComic: ((ComicLibraryItem, Boolean) -> Unit)? = null,
    isComicDirectlyHidden: (ComicLibraryItem) -> Boolean = { it.isHidden },
    isComicHiddenInherited: (ComicLibraryItem) -> Boolean = { false },
    readingActivity: List<com.melanoxy.noteelus.core.database.entities.comic.ComicReadingActivityEntity> = emptyList(),
    onStartSemanticIndex: (() -> Unit)? = null,
    isSemanticDesktopSupported: Boolean = false,
    isSemanticTextReady: Boolean = false,
    isSemanticVisionReady: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    var filter by remember { mutableStateOf(ComicLibraryFilter.ALL) }
    var viewMode by remember(preferences) {
        mutableStateOf(preferences?.loadLibraryViewMode() ?: ComicLibraryViewMode.SERIES)
    }
    var activeStatsDrillDown by remember { mutableStateOf<ComicStatsDrillDown?>(null) }
    val statsOverviewListState = rememberLazyListState()
    var displayLayout by remember(preferences) {
        mutableStateOf(preferences?.loadLibraryDisplayLayout() ?: ComicLibraryDisplayLayout.GRID)
    }
    var sortOrder by remember(preferences) {
        mutableStateOf(preferences?.loadLibrarySortOrder() ?: ComicLibrarySort.RECENT)
    }
    var expandedSeriesKey by remember { mutableStateOf<String?>(null) }
    var expandedFolderSeriesKey by remember { mutableStateOf<String?>(null) }
    var expandedAlbumKey by remember { mutableStateOf<String?>(null) }
    var expandedAlbumPlaylist by remember { mutableStateOf<List<ComicLibraryItem>>(emptyList()) }
    var expandedContinueSeries by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
    var readingOrderScreenOpen by remember { mutableStateOf(false) }
    var selectedReadingOrderId by remember { mutableStateOf<String?>(null) }
    var adHocReadingOrderSeries by remember { mutableStateOf<ComicSeriesGroup?>(null) }
    var currentFolderPath by remember { mutableStateOf<List<String>>(emptyList()) }
    var editingItem by remember { mutableStateOf<ComicLibraryItem?>(null) }
    val activeFilter = if (!isHiddenUnlocked && filter == ComicLibraryFilter.HIDDEN) {
        ComicLibraryFilter.ALL
    } else {
        filter
    }
    val islandState = remember { ComicLibraryFloatingIslandState() }
    val searchFocusRequester = remember { FocusRequester() }
    val latestSearchQuery by rememberUpdatedState(searchQuery)
    val shortcutHint = remember {
        if (!platformIsDesktop()) null
        else if (getPlatform().platformOs == PlatformOs.MAC) "⌘F" else "Ctrl+F"
    }

    LaunchedEffect(expandedSeriesKey, expandedAlbumKey, expandedContinueSeries) {
        if (expandedSeriesKey != null || expandedAlbumKey != null || expandedContinueSeries != null) {
            islandState.collapse()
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
        val next = if (viewMode == ComicLibraryViewMode.STATS) {
            ComicLibraryViewMode.SERIES
        } else {
            ComicLibraryViewMode.STATS
        }
        viewMode = next
    }

    val standaloneLabel = stringResource(Res.string.comic_library_standalone_series)
    var dismissedContinue by remember(preferences) {
        mutableStateOf(preferences?.loadContinueDismissed().orEmpty())
    }
    var localIgnoredContinue by remember(preferences) {
        mutableStateOf(preferences?.loadContinueIgnored().orEmpty())
    }
    val effectiveIgnoredContinue = ignoredContinue ?: localIgnoredContinue
    val updateIgnoredContinue: (Set<String>) -> Unit = { next ->
        if (onIgnoreContinueChange != null) {
            onIgnoreContinueChange(next)
        } else {
            localIgnoredContinue = next
            preferences?.saveContinueIgnored(next)
        }
    }
    var localSelectedContinue by remember(sessionCache) {
        mutableStateOf(sessionCache?.selectedContinueEntry)
    }
    val effectiveSelectedContinue = selectedContinue ?: localSelectedContinue
    val updateSelectedContinue: (ContinueCarouselSelection?) -> Unit = { next ->
        if (onSelectedContinueChange != null) {
            onSelectedContinueChange(next)
        } else {
            localSelectedContinue = next
            sessionCache?.selectedContinueEntry = next
        }
    }
    var lastUndoBanner by remember { mutableStateOf<ContinueUndoBanner?>(null) }
    LaunchedEffect(lastUndoBanner) {
        if (lastUndoBanner != null) {
            delay(4_500L)
            lastUndoBanner = null
        }
    }

    val comicSemanticStats by SemanticSearchBridge.comicStatsFlow.collectAsState()
    var semanticMode by remember { mutableStateOf(ComicSemanticMode.ALL) }
    var semanticHitsBySeriesKey by remember { mutableStateOf<Map<String, ComicSemanticHit>>(emptyMap()) }
    var likeMatchLabel by remember { mutableStateOf<String?>(null) }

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

    val needAllSeriesGroups = items.size <= ASYNC_DERIVE_THRESHOLD ||
        debouncedQuery.isNotBlank() ||
        viewMode == ComicLibraryViewMode.STATS ||
        readingOrderScreenOpen ||
        expandedSeriesKey != null ||
        expandedFolderSeriesKey != null ||
        expandedAlbumKey != null ||
        expandedContinueSeries != null ||
        (viewMode == ComicLibraryViewMode.SERIES && currentFolderPath.isNotEmpty())

    var cachedGroupsForItems by remember(items, standaloneLabel) {
        mutableStateOf<List<ComicSeriesGroup>?>(
            sessionCache?.findAllSeriesGroups(items, standaloneLabel),
        )
    }
    var cachedCountsForItems by remember(items) {
        mutableStateOf(
            sessionCache?.findCounts(items),
        )
    }
    var cachedContinueForItems by remember(items, dismissedContinue, effectiveIgnoredContinue) {
        mutableStateOf(
            sessionCache?.findContinueEntries(items, dismissedContinue, effectiveIgnoredContinue),
        )
    }

    val syncDerived = remember(
        items,
        activeFilter,
        searchQuery,
        sortOrder,
        viewMode,
        currentFolderPath,
        standaloneLabel,
        readingOrders,
        dismissedContinue,
        effectiveIgnoredContinue,
        semanticHitsBySeriesKey,
        likeMatchLabel,
    ) {
        if (items.size <= ASYNC_DERIVE_THRESHOLD) {
            computeDerivedLibraryState(
                items = items,
                filter = activeFilter,
                query = searchQuery,
                sortOrder = sortOrder,
                viewMode = viewMode,
                currentFolderPath = currentFolderPath,
                standaloneLabel = standaloneLabel,
                readingOrders = readingOrders,
                cachedCounts = cachedCountsForItems,
                cachedContinueEntries = cachedContinueForItems,
                cachedAllSeriesGroups = cachedGroupsForItems,
                requireAllSeriesGroups = true,
                dismissedContinue = dismissedContinue,
                ignoredContinue = effectiveIgnoredContinue,
                semanticHitsBySeriesKey = semanticHitsBySeriesKey,
                forceShowSemanticAsMatch = likeMatchLabel != null,
            )
        } else {
            null
        }
    }
    val lruDerived = remember(
        items,
        activeFilter,
        debouncedQuery,
        sortOrder,
        viewMode,
        currentFolderPath,
        standaloneLabel,
        dismissedContinue,
        effectiveIgnoredContinue,
        semanticHitsBySeriesKey,
        likeMatchLabel,
        readingOrders,
        needAllSeriesGroups,
        sessionCache,
    ) {
        val cache = sessionCache ?: return@remember null
        if (items.size <= ASYNC_DERIVE_THRESHOLD) return@remember null
        cache.peekDerivedLru(
            items = items,
            filter = activeFilter,
            query = debouncedQuery,
            sortOrder = sortOrder,
            viewMode = viewMode,
            folderPath = currentFolderPath,
            standaloneLabel = standaloneLabel,
            dismissedContinue = dismissedContinue,
            ignoredContinue = effectiveIgnoredContinue,
            semanticHits = semanticHitsBySeriesKey,
            forceShowSemanticAsMatch = likeMatchLabel != null,
            readingOrders = readingOrders,
            needAllSeriesGroups = needAllSeriesGroups,
        ) ?: cache.derivedState?.takeIf { state ->
            cache.derivedItems === items &&
                cache.derivedFilter == activeFilter &&
                cache.derivedQuery == debouncedQuery &&
                cache.derivedSortOrder == sortOrder &&
                cache.derivedViewMode == viewMode &&
                cache.derivedFolderPath == currentFolderPath &&
                cache.derivedStandaloneLabel == standaloneLabel &&
                cache.derivedDismissedContinue == dismissedContinue &&
                cache.derivedIgnoredContinue == effectiveIgnoredContinue &&
                cache.derivedSemanticHits == semanticHitsBySeriesKey &&
                cache.derivedReadingOrders === readingOrders &&
                (!needAllSeriesGroups || state.allSeriesGroups.isNotEmpty())
        }
    }
    var asyncDerived by remember {
        mutableStateOf(
            lruDerived ?: DerivedLibraryState(
                query = debouncedQuery,
                filter = activeFilter,
                sortOrder = sortOrder,
                viewMode = viewMode,
                folderPath = currentFolderPath,
            ),
        )
    }
    var asyncDerivedReady by remember { mutableStateOf(lruDerived != null) }
    var asyncDerivedItemsRef by remember { mutableStateOf(if (lruDerived != null) items else null) }
    var asyncDerivedHiddenUnlocked by remember { mutableStateOf(isHiddenUnlocked) }
    LaunchedEffect(
        items,
        activeFilter,
        debouncedQuery,
        sortOrder,
        viewMode,
        currentFolderPath,
        standaloneLabel,
        readingOrders,
        needAllSeriesGroups,
        dismissedContinue,
        effectiveIgnoredContinue,
        semanticHitsBySeriesKey,
        likeMatchLabel,
        isHiddenUnlocked,
    ) {
        if (items.size > ASYNC_DERIVE_THRESHOLD) {
            val cache = sessionCache
            val forceSemantic = likeMatchLabel != null
            val lruHit = cache?.findDerivedLru(
                items = items,
                filter = activeFilter,
                query = debouncedQuery,
                sortOrder = sortOrder,
                viewMode = viewMode,
                folderPath = currentFolderPath,
                standaloneLabel = standaloneLabel,
                dismissedContinue = dismissedContinue,
                ignoredContinue = effectiveIgnoredContinue,
                semanticHits = semanticHitsBySeriesKey,
                forceShowSemanticAsMatch = forceSemantic,
                readingOrders = readingOrders,
                needAllSeriesGroups = needAllSeriesGroups,
            )
            if (lruHit != null) {
                if (lruHit.allSeriesGroups.isNotEmpty() && cachedGroupsForItems == null) {
                    cachedGroupsForItems = lruHit.allSeriesGroups
                }
                if (cachedCountsForItems == null) {
                    cachedCountsForItems = lruHit.counts
                }
                if (cachedContinueForItems == null) {
                    cachedContinueForItems = lruHit.continueEntries
                }
                asyncDerived = lruHit
                asyncDerivedItemsRef = items
                asyncDerivedHiddenUnlocked = isHiddenUnlocked
                cache.recordActiveDerived(
                    items = items,
                    filter = activeFilter,
                    query = debouncedQuery,
                    sortOrder = sortOrder,
                    viewMode = viewMode,
                    folderPath = currentFolderPath,
                    standaloneLabel = standaloneLabel,
                    dismissedContinue = dismissedContinue,
                    ignoredContinue = effectiveIgnoredContinue,
                    semanticHits = semanticHitsBySeriesKey,
                    readingOrders = readingOrders,
                    state = lruHit,
                )
                asyncDerivedReady = true
                return@LaunchedEffect
            }
            val reusableGroups = cachedGroupsForItems ?: cache?.findAllSeriesGroups(items, standaloneLabel)
            val reusableCounts = cachedCountsForItems ?: cache?.findCounts(items)
            val reusableContinue = cachedContinueForItems
                ?: cache?.findContinueEntries(items, dismissedContinue, effectiveIgnoredContinue)
            val nextDerived = withContext(Dispatchers.Default) {
                computeDerivedLibraryState(
                    items = items,
                    filter = activeFilter,
                    query = debouncedQuery,
                    sortOrder = sortOrder,
                    viewMode = viewMode,
                    currentFolderPath = currentFolderPath,
                    standaloneLabel = standaloneLabel,
                    readingOrders = readingOrders,
                    cachedCounts = reusableCounts,
                    cachedContinueEntries = reusableContinue,
                    cachedAllSeriesGroups = reusableGroups,
                    requireAllSeriesGroups = needAllSeriesGroups,
                    dismissedContinue = dismissedContinue,
                    ignoredContinue = effectiveIgnoredContinue,
                    semanticHitsBySeriesKey = semanticHitsBySeriesKey,
                    forceShowSemanticAsMatch = forceSemantic,
                )
            }
            if (nextDerived.allSeriesGroups.isNotEmpty()) {
                cachedGroupsForItems = nextDerived.allSeriesGroups
            }
            cachedCountsForItems = nextDerived.counts
            cachedContinueForItems = nextDerived.continueEntries
            asyncDerived = nextDerived
            asyncDerivedItemsRef = items
            asyncDerivedHiddenUnlocked = isHiddenUnlocked
            if (cache != null) {
                cache.recordActiveDerived(
                    items = items,
                    filter = activeFilter,
                    query = debouncedQuery,
                    sortOrder = sortOrder,
                    viewMode = viewMode,
                    folderPath = currentFolderPath,
                    standaloneLabel = standaloneLabel,
                    dismissedContinue = dismissedContinue,
                    ignoredContinue = effectiveIgnoredContinue,
                    semanticHits = semanticHitsBySeriesKey,
                    readingOrders = readingOrders,
                    state = nextDerived,
                )
                cache.putDerivedLru(
                    DerivedCacheEntry(
                        items = items,
                        filter = activeFilter,
                        query = debouncedQuery,
                        sortOrder = sortOrder,
                        viewMode = viewMode,
                        folderPath = currentFolderPath,
                        standaloneLabel = standaloneLabel,
                        dismissedContinue = dismissedContinue,
                        ignoredContinue = effectiveIgnoredContinue,
                        semanticHits = semanticHitsBySeriesKey,
                        forceShowSemanticAsMatch = forceSemantic,
                        readingOrders = readingOrders,
                        state = nextDerived,
                    ),
                )
            }
            asyncDerivedReady = true
        } else if (items.isEmpty()) {
            asyncDerivedReady = false
            asyncDerivedItemsRef = null
        }
    }

    val isDerivingInitial = items.size > ASYNC_DERIVE_THRESHOLD && lruDerived == null && !asyncDerivedReady
    val isBootstrapping = isLoading || isDerivingInitial
    val derived = syncDerived ?: lruDerived ?: asyncDerived

    // Natural-language "comme <série>" (works 100% offline on Desktop + iPad) and hybrid semantic search
    LaunchedEffect(debouncedQuery, semanticMode, derived.allSeriesGroups, comicSemanticStats) {
        val q = debouncedQuery.trim()
        if (q.length < 2 || !comicSemanticStats.hasAnyVectors) {
            if (semanticHitsBySeriesKey.isNotEmpty()) semanticHitsBySeriesKey = emptyMap()
            if (likeMatchLabel != null) likeMatchLabel = null
            return@LaunchedEffect
        }
        val hasLikePrefix = ComicSemanticEngine.hasLikeQueryPrefix(q)
        if (hasLikePrefix && derived.allSeriesGroups.isEmpty() && items.isNotEmpty()) {
            return@LaunchedEffect
        }
        val likeMatch = if (hasLikePrefix) {
            val namesByKey = withContext(Dispatchers.Default) {
                derived.allSeriesGroups.associate { it.uniqueKey to cleanComicDisplayTitle(it.seriesName) }
            }
            ComicSemanticEngine.parseComicLikeQuery(q, namesByKey)
        } else {
            null
        }
        if (likeMatch != null) {
            val effectiveMode = if (likeMatch.mode != ComicSemanticMode.ALL) likeMatch.mode else semanticMode
            val sims = SemanticSearchBridge.findSimilarComicSeries(
                targetSeriesKey = likeMatch.targetSeriesKey,
                mode = effectiveMode,
                limit = 40,
            )
            likeMatchLabel = likeMatch.targetSeriesName
            semanticHitsBySeriesKey = sims.associate { res ->
                res.seriesKey to ComicSemanticHit(
                    seriesKey = res.seriesKey,
                    score = res.score,
                    matchedText = res.matchedModality == SemanticModality.TEXT,
                    matchedVisual = res.matchedModality == SemanticModality.IMAGE,
                    primaryModality = res.matchedModality,
                )
            }
        } else {
            likeMatchLabel = null
            semanticHitsBySeriesKey = SemanticSearchBridge.searchComicSeries(
                query = q,
                mode = semanticMode,
                limit = 50,
            )
        }
    }

    val counts = derived.counts
    val continueEntries = derived.continueEntries
    val filtered = derived.filtered
    val sortedItems = derived.sortedItems
    val seriesGroups = derived.seriesGroups
    val browseEntries = derived.browseEntries
    val semanticBadgeModalityBySeriesKey = derived.semanticBadgeModalityBySeriesKey
    val semanticBadgeStory = stringResource(Res.string.comic_semantic_badge_story)
    val semanticBadgeVisual = stringResource(Res.string.comic_semantic_badge_visual)
    val itemSeriesKeyByUniqueKey = remember(derived.allSeriesGroups, semanticBadgeModalityBySeriesKey) {
        if (semanticBadgeModalityBySeriesKey.isEmpty()) emptyMap()
        else buildMap {
            for (sg in derived.allSeriesGroups) {
                if (sg.uniqueKey in semanticBadgeModalityBySeriesKey) {
                    for (it in sg.items) put(it.uniqueKey, sg.uniqueKey)
                }
            }
        }
    }
    val badgeForSeriesKey: (String) -> String? = { seriesKey ->
        when (semanticBadgeModalityBySeriesKey[seriesKey]) {
            SemanticModality.IMAGE -> semanticBadgeVisual
            SemanticModality.TEXT -> semanticBadgeStory
            else -> null
        }
    }
    val effectiveViewMode = if (items.size > ASYNC_DERIVE_THRESHOLD) derived.viewMode else viewMode
    val effectiveQuery = if (items.size > ASYNC_DERIVE_THRESHOLD) derived.query else searchQuery
    val effectiveFolderPath = if (items.size > ASYNC_DERIVE_THRESHOLD) derived.folderPath else currentFolderPath
    val effectiveFilter = if (items.size > ASYNC_DERIVE_THRESHOLD) derived.filter else activeFilter
    val effectiveSortOrder = if (items.size > ASYNC_DERIVE_THRESHOLD) derived.sortOrder else sortOrder
    val effectiveHiddenUnlocked = if (items.size > ASYNC_DERIVE_THRESHOLD && lruDerived == null) {
        asyncDerivedHiddenUnlocked
    } else {
        isHiddenUnlocked
    }
    val effectiveSemanticSig = derived.semanticResultSignature
    val folderGridStateStore = remember(effectiveFilter, effectiveSortOrder, displayLayout) {
        ComicFolderGridStateStore()
    }
    val flatGridState = remember(effectiveFilter, effectiveSortOrder, displayLayout) {
        LazyGridState()
    }
    val searchGridState = remember(
        effectiveQuery,
        effectiveFilter,
        effectiveSortOrder,
        effectiveViewMode,
        effectiveSemanticSig,
        displayLayout,
    ) {
        LazyGridState()
    }
    val isFolderBrowseMode = effectiveViewMode == ComicLibraryViewMode.SERIES && effectiveQuery.isBlank()
    val activeGridState = when {
        effectiveQuery.isNotBlank() -> searchGridState
        isFolderBrowseMode -> folderGridStateStore.stateFor(effectiveFolderPath)
        else -> flatGridState
    }
    val latestActiveGridState by rememberUpdatedState(activeGridState)
    LaunchedEffect(effectiveFolderPath, currentFolderPath, isFolderBrowseMode) {
        if (isFolderBrowseMode && effectiveFolderPath == currentFolderPath) {
            folderGridStateStore.onDisplayedPathSettled(effectiveFolderPath)
        }
    }
    val nestedScrollConnection = remember(islandState) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                val currentGridState = latestActiveGridState
                val isAtTop = currentGridState.firstVisibleItemIndex == 0 && currentGridState.firstVisibleItemScrollOffset == 0
                val isAtBottom = !currentGridState.canScrollForward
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
    val folderItems = derived.folderItems
    val folderReadingOrders = derived.folderReadingOrders
    val folderSeriesGroups = derived.folderSeriesGroups
    var folderStudioDraft by remember {
        mutableStateOf<Pair<com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto, Boolean>?>(null)
    }
    val expandedAlbumItem = remember(expandedAlbumKey, items) {
        expandedAlbumKey?.let { key -> items.firstOrNull { it.uniqueKey == key } }
    }
    val activeSeriesGroup = remember(
        expandedAlbumItem,
        expandedContinueSeries,
        items,
        derived.allSeriesGroups,
        seriesGroups,
        browseEntries,
        expandedSeriesKey,
        expandedFolderSeriesKey,
    ) {
        expandedAlbumItem?.let { album ->
            ComicSeriesGroup(
                seriesName = cleanComicDisplayTitle(album.effectiveTitle),
                isStandaloneBucket = false,
                items = listOf(album),
            )
        } ?: expandedFolderSeriesKey?.let { key ->
            browseEntries.firstOrNull { it.uniqueKey == key }?.let { entry ->
                (entry as? ComicBrowseEntry.Series)?.group
            }
        } ?: expandedSeriesKey?.let { key ->
            seriesGroups.firstOrNull { it.uniqueKey == key }
                ?: derived.allSeriesGroups.firstOrNull { it.uniqueKey == key }
        } ?: expandedContinueSeries?.let { (seriesName, itemKeys) ->
            val byKey = items.associateBy { it.uniqueKey }
            val liveItems = itemKeys.mapNotNull { byKey[it] }
            if (liveItems.isNotEmpty()) {
                ComicSeriesGroup(
                    seriesName = seriesName,
                    isStandaloneBucket = false,
                    items = liveItems,
                )
            } else {
                null
            }
        }
    }
    val activeSemanticKey = remember(activeSeriesGroup, derived.allSeriesGroups, expandedAlbumItem) {
        activeSeriesGroup?.let { group ->
            resolveCanonicalSemanticSeriesKey(
                group = group,
                allSeriesGroups = derived.allSeriesGroups,
                expandedAlbumItem = expandedAlbumItem,
            )
        }
    }
    val openAlbumDetail: (ComicLibraryItem, List<ComicLibraryItem>) -> Unit = { album, playlist ->
        expandedSeriesKey = null
        expandedFolderSeriesKey = null
        expandedContinueSeries = null
        expandedAlbumKey = album.uniqueKey
        expandedAlbumPlaylist = playlist.ifEmpty { listOf(album) }
    }

    val openContinueDetails: (ComicContinueEntry) -> Unit = { entry ->
        updateSelectedContinue(entry.toSelection())
        if (entry.playlist.size <= 1) {
            openAlbumDetail(entry.item, entry.playlist)
        } else {
            expandedSeriesKey = null
            expandedFolderSeriesKey = null
            expandedAlbumKey = null
            expandedAlbumPlaylist = emptyList()
            val title = entry.seriesTitle
                ?: entry.item.effectiveSeries?.trim()?.takeIf { it.isNotEmpty() }
                ?: cleanComicDisplayTitle(entry.item.effectiveTitle)
            expandedContinueSeries = title to entry.playlist.map { it.uniqueKey }
        }
    }

    val navigateToFolder: (List<String>) -> Unit = { nextPath ->
        folderGridStateStore.onNavigate(
            fromPath = currentFolderPath,
            toPath = nextPath,
            currentlyDisplayedPath = effectiveFolderPath,
        )
        currentFolderPath = nextPath
        expandedFolderSeriesKey = null
        expandedSeriesKey = null
        expandedContinueSeries = null
        expandedAlbumKey = null
        expandedAlbumPlaylist = emptyList()
    }

    LaunchedEffect(isHiddenUnlocked, items, readingOrders) {
        if (!isHiddenUnlocked) {
            if (filter == ComicLibraryFilter.HIDDEN) {
                filter = ComicLibraryFilter.ALL
            }
            val roId = selectedReadingOrderId
            if (readingOrderScreenOpen && roId != null && readingOrders.none { it.id == roId }) {
                readingOrderScreenOpen = false
                selectedReadingOrderId = null
            }
            val edit = editingItem
            val albumKey = expandedAlbumKey
            val cont = expandedContinueSeries
            val seriesKey = expandedSeriesKey
            val folderSeriesKey = expandedFolderSeriesKey
            val path = currentFolderPath
            if (edit != null || albumKey != null || cont != null || seriesKey != null || folderSeriesKey != null || path.isNotEmpty()) {
                data class LockCleanupResult(
                    val clearEdit: Boolean,
                    val clearAlbum: Boolean,
                    val clearContinue: Boolean,
                    val clearSeries: Boolean,
                    val clearFolderSeries: Boolean,
                    val resolvedPath: List<String>,
                )
                val computeCleanup: () -> LockCleanupResult = {
                    val clearEdit = edit != null && items.none { it.uniqueKey == edit.uniqueKey }
                    val clearAlbum = albumKey != null && items.none { it.uniqueKey == albumKey }
                    val clearContinue = if (cont != null) {
                        val contKeys = cont.second.toHashSet()
                        items.none { it.uniqueKey in contKeys }
                    } else {
                        false
                    }
                    val clearSeries = if (seriesKey != null && seriesKey.startsWith("series|")) {
                        val name = seriesKey.removePrefix("series|")
                        items.none { it.effectiveSeries?.trim()?.equals(name, ignoreCase = true) == true }
                    } else {
                        false
                    }
                    val clearFolderSeries = if (folderSeriesKey != null && folderSeriesKey.startsWith("series_folder|")) {
                        val segs = folderSeriesKey.removePrefix("series_folder|").split('/').filter { it.isNotEmpty() }
                        segs.isNotEmpty() && !hasItemInsideComicFolder(items, segs)
                    } else {
                        false
                    }
                    var candidate = path
                    while (candidate.isNotEmpty() && !hasItemInsideComicFolder(items, candidate)) {
                        candidate = candidate.dropLast(1)
                    }
                    LockCleanupResult(
                        clearEdit = clearEdit,
                        clearAlbum = clearAlbum,
                        clearContinue = clearContinue,
                        clearSeries = clearSeries,
                        clearFolderSeries = clearFolderSeries,
                        resolvedPath = candidate,
                    )
                }
                val cleanup = if (items.size <= ASYNC_DERIVE_THRESHOLD) {
                    computeCleanup()
                } else {
                    withContext(Dispatchers.Default) { computeCleanup() }
                }
                if (cleanup.clearEdit) editingItem = null
                if (cleanup.clearAlbum) {
                    expandedAlbumKey = null
                    expandedAlbumPlaylist = emptyList()
                }
                if (cleanup.clearContinue) expandedContinueSeries = null
                if (cleanup.clearSeries) expandedSeriesKey = null
                if (cleanup.clearFolderSeries) expandedFolderSeriesKey = null
                if (cleanup.resolvedPath != path) {
                    navigateToFolder(cleanup.resolvedPath)
                }
            }
        }
    }

    if (readingOrderScreenOpen) {
        NavigationBackHandler(
            rememberNavigationEventState(NavigationEventInfo.None),
            onBackCompleted = {
                readingOrderScreenOpen = false
                adHocReadingOrderSeries = null
            },
        )
    } else if (currentFolderPath.isNotEmpty() && activeSeriesGroup == null && isFolderBrowseMode) {
        NavigationBackHandler(
            rememberNavigationEventState(NavigationEventInfo.None),
            onBackCompleted = {
                navigateToFolder(currentFolderPath.dropLast(1))
            },
        )
    }

    val setViewModeAndPersist: (ComicLibraryViewMode) -> Unit = { next ->
        val normalized = if (next == ComicLibraryViewMode.GRID) ComicLibraryViewMode.SERIES else next
        if (normalized == ComicLibraryViewMode.SERIES) {
            preferences?.saveLibraryViewMode(ComicLibraryViewMode.SERIES)
        }
        viewMode = normalized
        if (normalized == ComicLibraryViewMode.STATS) {
            expandedFolderSeriesKey = null
            expandedContinueSeries = null
            expandedAlbumKey = null
            expandedAlbumPlaylist = emptyList()
        }
    }

    LaunchedEffect(searchQuery) {
        if (searchQuery.isNotBlank() && viewMode == ComicLibraryViewMode.STATS) {
            viewMode = ComicLibraryViewMode.SERIES
        }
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
    val fallbackCoverCache = remember { ComicCoverMemoryCache() }
    val effectiveCoverCache = sessionCache?.coverMemoryCache ?: fallbackCoverCache

    CompositionLocalProvider(LocalComicCoverMemoryCache provides effectiveCoverCache) {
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
                expandedContinueSeries = null
                expandedAlbumKey = null
                expandedAlbumPlaylist = emptyList()
                if (useMobileIsland) {
                    islandState.openSearch()
                } else {
                    yield()
                    runCatching { searchFocusRequester.requestFocus() }
                }
            }
        }

        if (readingOrderScreenOpen) {
            ComicReadingOrderView(
                savedOrders = readingOrders,
                selectedOrderId = selectedReadingOrderId,
                adHocSeries = adHocReadingOrderSeries,
                allSeriesGroups = derived.allSeriesGroups,
                allLibraryItems = items,
                isCompact = isCompact,
                loadCover = loadCover,
                loadNoteTableCandidates = loadNoteTableCandidates,
                onSelectOrder = { id ->
                    adHocReadingOrderSeries = null
                    selectedReadingOrderId = id
                },
                onSaveOrder = { order -> onSaveReadingOrder?.invoke(order) },
                onDeleteOrder = { id ->
                    onDeleteReadingOrder?.invoke(id)
                    if (selectedReadingOrderId == id) selectedReadingOrderId = null
                },
                onOpenComic = { comic, pl -> handleOpenComic(comic, pl) },
                onToggleOwnedRead = onToggleRead,
                onToggleMissingRead = { orderId, entryUid, read ->
                    onToggleOrderEntryRead?.invoke(orderId, entryUid, read)
                },
                onBack = {
                    readingOrderScreenOpen = false
                    adHocReadingOrderSeries = null
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else if (activeSeriesGroup != null) {
            val detailPlaylist = if (expandedAlbumItem != null && expandedAlbumPlaylist.isNotEmpty()) {
                expandedAlbumPlaylist
            } else {
                activeSeriesGroup.items
            }
            val detailParentFolderPath = remember(activeSeriesGroup, items) {
                resolveSeriesParentFolderPath(activeSeriesGroup, items)
            }
            val detailMatchingReadingOrder = remember(activeSeriesGroup, readingOrders) {
                findMatchingSavedReadingOrder(readingOrders, activeSeriesGroup.items)
            }
            val detailHasSavedReadingOrder = detailMatchingReadingOrder != null
            ComicSeriesDetailView(
                group = activeSeriesGroup,
                isCompact = isCompact,
                loadCover = loadCover,
                onBack = {
                    expandedSeriesKey = null
                    expandedFolderSeriesKey = null
                    expandedContinueSeries = null
                    expandedAlbumKey = null
                    expandedAlbumPlaylist = emptyList()
                },
                onOpenComic = { comic -> handleOpenComic(comic, detailPlaylist) },
                onToggleFavorite = onToggleFavorite,
                onToggleRead = onToggleRead,
                onRequestDriveBacking = onRequestDriveBacking,
                isDriveSignedIn = isDriveSignedIn,
                semanticTargetKey = activeSemanticKey,
                onEditComic = { editingItem = it },
                allSeriesGroups = derived.allSeriesGroups,
                onSearchTag = { tag ->
                    expandedSeriesKey = null
                    expandedFolderSeriesKey = null
                    expandedContinueSeries = null
                    expandedAlbumKey = null
                    expandedAlbumPlaylist = emptyList()
                    onSearchQueryChange(tag)
                },
                onOpenSeries = { target ->
                    expandedFolderSeriesKey = null
                    expandedContinueSeries = null
                    if (target.items.size == 1) {
                        openAlbumDetail(target.leadItem, listOf(target.leadItem))
                    } else {
                        expandedAlbumKey = null
                        expandedAlbumPlaylist = emptyList()
                        expandedSeriesKey = target.uniqueKey
                    }
                },
                onOpenReadingOrder = if (onSaveReadingOrder != null) {
                    { targetGroup ->
                        val matching = findMatchingSavedReadingOrder(readingOrders, targetGroup.items)
                        if (matching != null) {
                            selectedReadingOrderId = matching.id
                            adHocReadingOrderSeries = null
                        } else {
                            selectedReadingOrderId = null
                            adHocReadingOrderSeries = targetGroup
                        }
                        readingOrderScreenOpen = true
                    }
                } else null,
                openComicSession = openComicSession,
                onOpenComicAtPage = onOpenComicAtPage?.let { fn ->
                    { comic, pageIdx -> fn(comic, detailPlaylist, pageIdx) }
                },
                parentFolderPath = detailParentFolderPath,
                hasSavedReadingOrder = detailHasSavedReadingOrder,
                matchingReadingOrder = detailMatchingReadingOrder,
                onNavigateToFolder = { targetPath ->
                    if (searchQuery.isNotBlank()) onSearchQueryChange("")
                    if (viewMode != ComicLibraryViewMode.SERIES) setViewModeAndPersist(ComicLibraryViewMode.SERIES)
                    navigateToFolder(targetPath)
                },
                isSeriesHidden = activeSeriesGroup.isHidden,
                onToggleHideSeries = run {
                    val activeFolderPathForDetail = expandedFolderSeriesKey?.let { key ->
                        (browseEntries.firstOrNull { it.uniqueKey == key } as? ComicBrowseEntry.Series)?.folderPath
                    }
                    when {
                        expandedAlbumItem != null && onToggleHideComic != null -> {
                            { onToggleHideComic(expandedAlbumItem, !isComicDirectlyHidden(expandedAlbumItem)) }
                        }
                        onToggleHideSeries != null -> {
                            { onToggleHideSeries(activeSeriesGroup, activeFolderPathForDetail) }
                        }
                        else -> null
                    }
                },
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
                            if (!isBootstrapping && counts.all > 0) {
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
                            val statsSelected = viewMode == ComicLibraryViewMode.STATS
                            val statsDesc = stringResource(Res.string.comic_library_view_stats)
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (statsSelected) colors.accent.copy(alpha = if (colors.isDark) 0.24f else 0.14f) else subtlePillBg)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .semantics { contentDescription = statsDesc }
                                    .clickable(role = Role.Button) {
                                        setViewModeAndPersist(if (statsSelected) ComicLibraryViewMode.SERIES else ComicLibraryViewMode.STATS)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = ComicStatsIcon,
                                    contentDescription = null,
                                    tint = if (statsSelected) colors.accent else colors.icon,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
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
                                    if (duplicateCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(6.dp)
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(colors.accent),
                                        )
                                    }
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

                        ComicLibrarySearchField(
                            query = searchQuery,
                            onQueryChange = onSearchQueryChange,
                            focusRequester = searchFocusRequester,
                            matchCount = if (searchQuery.isNotBlank()) filtered.size else null,
                            shortcutHint = shortcutHint,
                            modifier = Modifier.weight(1f).widthIn(min = 200.dp, max = 560.dp),
                        )

                        // Clean segmented view toggle: Dossiers | Stats
                        val segBg = colors.insetBg
                        val segActiveBg = if (colors.isDark) colors.menuBg else colors.cardBg
                        val segShape = RoundedCornerShape(8.dp)
                        Row(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(segShape)
                                .background(segBg)
                                .border(1.dp, colors.cardBorder, segShape)
                                .padding(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val hiddenTabSelected = isHiddenUnlocked && viewMode != ComicLibraryViewMode.STATS && filter == ComicLibraryFilter.HIDDEN
                            val foldersSelected = viewMode != ComicLibraryViewMode.STATS && !hiddenTabSelected
                            val statsSelected = viewMode == ComicLibraryViewMode.STATS
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (foldersSelected) segActiveBg else Color.Transparent)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(role = Role.Button) {
                                        if (filter == ComicLibraryFilter.HIDDEN) filter = ComicLibraryFilter.ALL
                                        setViewModeAndPersist(ComicLibraryViewMode.SERIES)
                                    }
                                    .padding(horizontal = 11.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(Res.string.comic_library_view_folders),
                                    color = if (foldersSelected) colors.text else colors.textMuted,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = if (foldersSelected) FontWeight.SemiBold else FontWeight.Medium),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (statsSelected) segActiveBg else Color.Transparent)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(role = Role.Button) { setViewModeAndPersist(ComicLibraryViewMode.STATS) }
                                    .padding(horizontal = 11.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(Res.string.comic_library_view_stats),
                                    color = if (statsSelected) colors.text else colors.textMuted,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = if (statsSelected) FontWeight.SemiBold else FontWeight.Medium),
                                )
                            }
                            AnimatedVisibility(
                                visible = isHiddenUnlocked && (counts.hidden > 0 || filter == ComicLibraryFilter.HIDDEN),
                                enter = fadeIn(tween(180)) + expandHorizontally(tween(200)),
                                exit = fadeOut(tween(140)) + shrinkHorizontally(tween(180)),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (hiddenTabSelected) segActiveBg else Color.Transparent)
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .clickable(role = Role.Button) {
                                            if (currentFolderPath.isNotEmpty() &&
                                                (viewMode == ComicLibraryViewMode.STATS ||
                                                    (effectiveFolderPath == currentFolderPath && folderItems.none { it.isHidden }))
                                            ) {
                                                navigateToFolder(emptyList())
                                            }
                                            setViewModeAndPersist(ComicLibraryViewMode.SERIES)
                                            filter = ComicLibraryFilter.HIDDEN
                                        }
                                        .padding(horizontal = 11.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = ComicEyeOffIcon,
                                        contentDescription = null,
                                        tint = if (hiddenTabSelected) colors.accent else colors.textMuted,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text(
                                        text = stringResource(Res.string.comic_library_filter_hidden),
                                        color = if (hiddenTabSelected) colors.accent else colors.textMuted,
                                        maxLines = 1,
                                        softWrap = false,
                                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = if (hiddenTabSelected) FontWeight.SemiBold else FontWeight.Medium),
                                    )
                                }
                            }
                        }

                        val sortTextStyle = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                        val sortRecent = stringResource(Res.string.comic_library_sort_recent)
                        val sortUpdated = stringResource(Res.string.comic_library_sort_updated)
                        val sortTitle = stringResource(Res.string.comic_library_sort_title)
                        val sortProgress = stringResource(Res.string.comic_library_sort_progress)
                        val sortLabel = when (sortOrder) {
                            ComicLibrarySort.RECENT -> sortRecent
                            ComicLibrarySort.UPDATED -> sortUpdated
                            ComicLibrarySort.TITLE_AZ -> sortTitle
                            ComicLibrarySort.PROGRESS -> sortProgress
                        }
                        val ctrlShape = RoundedCornerShape(8.dp)
                        Row(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(ctrlShape)
                                .background(colors.cardBg)
                                .border(1.dp, colors.cardBorder, ctrlShape)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .semantics { contentDescription = sortLabel }
                                .clickable(role = Role.Button, onClick = cycleSort)
                                .padding(horizontal = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = ComicSortIcon,
                                contentDescription = null,
                                tint = colors.icon,
                                modifier = Modifier.size(14.dp),
                            )
                            Box(contentAlignment = Alignment.CenterStart) {
                                // Invisible sizers keep the pill width constant across all 4 sort labels in any locale.
                                Text(text = sortRecent, maxLines = 1, softWrap = false, style = sortTextStyle, modifier = Modifier.alpha(0f).clearAndSetSemantics {})
                                Text(text = sortUpdated, maxLines = 1, softWrap = false, style = sortTextStyle, modifier = Modifier.alpha(0f).clearAndSetSemantics {})
                                Text(text = sortTitle, maxLines = 1, softWrap = false, style = sortTextStyle, modifier = Modifier.alpha(0f).clearAndSetSemantics {})
                                Text(text = sortProgress, maxLines = 1, softWrap = false, style = sortTextStyle, modifier = Modifier.alpha(0f).clearAndSetSemantics {})
                                Text(
                                    text = sortLabel,
                                    color = colors.text,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = sortTextStyle,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(ctrlShape)
                                .background(colors.insetBg)
                                .border(1.dp, colors.cardBorder, ctrlShape)
                                .padding(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val gridLabel = stringResource(Res.string.comic_library_view_grid)
                            val listLabel = stringResource(Res.string.comic_library_view_list)
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (displayLayout == ComicLibraryDisplayLayout.GRID) segActiveBg else Color.Transparent)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .semantics { contentDescription = gridLabel }
                                    .clickable(role = Role.Button) { setDisplayLayoutAndPersist(ComicLibraryDisplayLayout.GRID) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = ComicPageGridIcon,
                                    contentDescription = null,
                                    tint = if (displayLayout == ComicLibraryDisplayLayout.GRID) colors.text else colors.textMuted,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (displayLayout == ComicLibraryDisplayLayout.LIST) segActiveBg else Color.Transparent)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .semantics { contentDescription = listLabel }
                                    .clickable(role = Role.Button) { setDisplayLayoutAndPersist(ComicLibraryDisplayLayout.LIST) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = ComicListViewIcon,
                                    contentDescription = null,
                                    tint = if (displayLayout == ComicLibraryDisplayLayout.LIST) colors.text else colors.textMuted,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }

                        if (onManageSources != null) {
                            val sourcesLabel = stringResource(Res.string.comic_sources_button)
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(ctrlShape)
                                    .background(colors.cardBg)
                                    .border(1.dp, colors.cardBorder, ctrlShape)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .semantics { contentDescription = sourcesLabel }
                                    .clickable(role = Role.Button, onClick = onManageSources),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = ActionbarIconPack.Settings,
                                    contentDescription = null,
                                    tint = colors.icon,
                                    modifier = Modifier.size(15.dp),
                                )
                                if (duplicateCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(5.dp)
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(colors.accent),
                                    )
                                }
                            }
                        }

                        if (onImportComics != null) {
                            Row(
                                modifier = Modifier
                                    .height(34.dp)
                                    .clip(ctrlShape)
                                    .background(colors.accent)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(role = Role.Button, onClick = onImportComics)
                                    .padding(horizontal = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = ActionbarIconPack.Plus,
                                    contentDescription = null,
                                    tint = colors.onAccent,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = stringResource(Res.string.comic_library_import),
                                    color = colors.onAccent,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }

                        if (onClose != null) {
                            NoteeIconButton(
                                icon = NoteeIconPack.X,
                                onClick = onClose,
                                tooltip = Res.string.comic_library_close_a11y,
                                size = 32.dp,
                                iconSize = 17.dp,
                                tint = colors.icon,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = sidePadding)
                            .height(2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(colors.dividerSoft),
                        )
                        if (indexingProgress != null) {
                            val (done, total) = indexingProgress
                            if (total <= 0) {
                                LinearProgressIndicator(
                                    color = colors.accent,
                                    trackColor = Color.Transparent,
                                    modifier = Modifier.fillMaxWidth().height(2.dp),
                                )
                            } else {
                                val frac = (done.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                LinearProgressIndicator(
                                    progress = { frac },
                                    color = colors.accent,
                                    trackColor = Color.Transparent,
                                    modifier = Modifier.fillMaxWidth().height(2.dp),
                                )
                            }
                        }
                    }
                }

                // On mobile header, overlay a thin 2dp bar without shifting layout.
                if (useMobileIsland && indexingProgress != null) {
                    val (done, total) = indexingProgress
                    Box(modifier = Modifier.fillMaxWidth().height(0.dp)) {
                        if (total <= 0) {
                            LinearProgressIndicator(
                                color = colors.accent,
                                trackColor = Color.Transparent,
                                modifier = Modifier.fillMaxWidth().height(2.dp),
                            )
                        } else {
                            val frac = (done.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { frac },
                                color = colors.accent,
                                trackColor = Color.Transparent,
                                modifier = Modifier.fillMaxWidth().height(2.dp),
                            )
                        }
                    }
                }

                val filterSubBar: @Composable () -> Unit = {
                    if (items.isNotEmpty() || filter != ComicLibraryFilter.ALL) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = sidePadding, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (isFolderBrowseMode && currentFolderPath.isNotEmpty()) {
                                ComicFolderBreadcrumb(
                                    path = currentFolderPath,
                                    onNavigate = navigateToFolder,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                val showFolderReadingOrder = folderReadingOrders.isEmpty() && folderSeriesGroups.isNotEmpty() && onSaveReadingOrder != null
                                val hasExternalInCurrentFolder = remember(folderItems) {
                                    folderItems.any { it.isExternal }
                                }
                                val showFolderHide = onToggleHideFolderPath != null &&
                                    effectiveFolderPath == currentFolderPath &&
                                    hasExternalInCurrentFolder
                                if (showFolderReadingOrder || showFolderHide) {
                                    val actionShape = RoundedCornerShape(7.dp)
                                    val actionBg = if (colors.isDark) colors.menuBg else colors.cardBg
                                    Box(
                                        modifier = Modifier
                                            .width(1.dp)
                                            .height(16.dp)
                                            .background(colors.dividerSoft),
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (showFolderReadingOrder) {
                                            @OptIn(ExperimentalUuidApi::class)
                                            Row(
                                                modifier = Modifier
                                                    .height(28.dp)
                                                    .clip(actionShape)
                                                    .background(actionBg)
                                                    .border(1.dp, colors.cardBorder, actionShape)
                                                    .pointerHoverIcon(PointerIcon.Hand)
                                                    .clickable(role = Role.Button) {
                                                        val draft = buildReadingOrderFromSeriesGroups(
                                                            id = "ro_${Uuid.random()}",
                                                            title = currentFolderPath.last(),
                                                            groups = folderSeriesGroups,
                                                            sortRule = com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto.SORT_RULE_DATE,
                                                            includeMissing = true,
                                                        )
                                                        folderStudioDraft = draft to false
                                                    }
                                                    .padding(horizontal = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            ) {
                                                Icon(
                                                    imageVector = ComicReadingOrderIcon,
                                                    contentDescription = null,
                                                    tint = colors.icon,
                                                    modifier = Modifier.size(13.dp),
                                                )
                                                Text(
                                                    text = stringResource(Res.string.comic_reading_order_title),
                                                    color = colors.text,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                                                )
                                            }
                                        }
                                        if (showFolderHide) {
                                            val folderDirectlyHidden = isFolderPathDirectlyHidden(currentFolderPath, folderItems)
                                            val hideFolderDesc = stringResource(
                                                if (folderDirectlyHidden) Res.string.comic_hidden_unhide
                                                else Res.string.comic_hidden_hide_collection,
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .clip(actionShape)
                                                    .background(
                                                        if (folderDirectlyHidden) colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.14f)
                                                        else actionBg,
                                                    )
                                                    .border(
                                                        1.dp,
                                                        if (folderDirectlyHidden) colors.accent.copy(alpha = 0.50f) else colors.cardBorder,
                                                        actionShape,
                                                    )
                                                    .pointerHoverIcon(PointerIcon.Hand)
                                                    .semantics { contentDescription = hideFolderDesc }
                                                    .clickable(role = Role.Button) {
                                                        onToggleHideFolderPath(currentFolderPath, folderItems)
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = ComicEyeOffIcon,
                                                    contentDescription = null,
                                                    tint = if (folderDirectlyHidden) colors.accent else colors.icon,
                                                    modifier = Modifier.size(13.5.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.weight(1f))
                            }

                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                LibraryFilterChip(
                                    label = stringResource(Res.string.comic_library_filter_all),
                                    active = filter == ComicLibraryFilter.ALL,
                                    accent = colors.accent,
                                    onClick = { filter = ComicLibraryFilter.ALL },
                                )
                                if (counts.reading > 0 || filter == ComicLibraryFilter.READING) {
                                    LibraryFilterChip(
                                        label = "${stringResource(Res.string.comic_library_filter_reading)} · ${counts.reading}",
                                        active = filter == ComicLibraryFilter.READING,
                                        accent = colors.accent,
                                        onClick = { filter = ComicLibraryFilter.READING },
                                    )
                                }
                                if (counts.favorites > 0 || filter == ComicLibraryFilter.FAVORITES) {
                                    LibraryFilterChip(
                                        label = stringResource(Res.string.comic_library_filter_favorites, counts.favorites),
                                        active = filter == ComicLibraryFilter.FAVORITES,
                                        accent = favGold,
                                        onClick = { filter = ComicLibraryFilter.FAVORITES },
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
                                AnimatedVisibility(
                                    visible = useMobileIsland && isHiddenUnlocked && (counts.hidden > 0 || filter == ComicLibraryFilter.HIDDEN),
                                    enter = fadeIn(tween(180)) + expandHorizontally(tween(200)),
                                    exit = fadeOut(tween(140)) + shrinkHorizontally(tween(180)),
                                ) {
                                    LibraryFilterChip(
                                        label = "${stringResource(Res.string.comic_library_filter_hidden)} · ${counts.hidden}",
                                        active = filter == ComicLibraryFilter.HIDDEN,
                                        accent = colors.accent,
                                        onClick = {
                                            if (currentFolderPath.isNotEmpty() &&
                                                effectiveFolderPath == currentFolderPath &&
                                                folderItems.none { it.isHidden }
                                            ) {
                                                navigateToFolder(emptyList())
                                            }
                                            filter = ComicLibraryFilter.HIDDEN
                                        },
                                    )
                                }
                                if (searchQuery.trim().length >= 2 && comicSemanticStats.hasAnyVectors) {
                                    Box(
                                        modifier = Modifier
                                            .padding(horizontal = 4.dp)
                                            .width(1.dp)
                                            .height(16.dp)
                                            .background(colors.dividerSoft),
                                    )
                                    val modes = listOf(
                                        ComicSemanticMode.ALL to Res.string.comic_semantic_mode_all,
                                        ComicSemanticMode.STORY to Res.string.comic_semantic_mode_story,
                                        ComicSemanticMode.VISUAL to Res.string.comic_semantic_mode_visual,
                                    )
                                    for ((mode, labelRes) in modes) {
                                        LibraryFilterChip(
                                            label = stringResource(labelRes),
                                            active = semanticMode == mode,
                                            accent = colors.accent,
                                            onClick = { semanticMode = mode },
                                        )
                                    }
                                    val likeLabel = likeMatchLabel
                                    if (likeLabel != null) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.14f))
                                                .border(1.dp, colors.accent.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                                .padding(horizontal = 9.dp, vertical = 3.dp),
                                        ) {
                                            Text(
                                                text = stringResource(Res.string.comic_semantic_like_banner, likeLabel),
                                                color = colors.accent,
                                                maxLines = 1,
                                                softWrap = false,
                                                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                            )
                                        }
                                    }
                                }
                            }

                            if (!useMobileIsland && (counts.all > 0 || indexingProgress != null)) {
                                if (!(isFolderBrowseMode && currentFolderPath.isNotEmpty())) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    if (indexingProgress != null) {
                                        val (done, total) = indexingProgress
                                        Text(
                                            text = if (total <= 0) {
                                                stringResource(Res.string.comic_sources_scanning)
                                            } else {
                                                stringResource(Res.string.comic_sources_indexing, done, total)
                                            },
                                            color = colors.accent,
                                            maxLines = 1,
                                            softWrap = false,
                                            style = NoteeStyle().copy(
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                fontFeatureSettings = "tnum",
                                            ),
                                        )
                                    }
                                    if (counts.all > 0) {
                                        Text(
                                            text = stringResource(Res.string.comic_sources_item_count, counts.all),
                                            color = colors.textMuted,
                                            maxLines = 1,
                                            softWrap = false,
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
                }

                val effectiveViewEmpty = filtered.isEmpty() ||
                    (isFolderBrowseMode &&
                        effectiveFolderPath.isNotEmpty() &&
                        browseEntries.isEmpty() &&
                        folderReadingOrders.isEmpty())
                val bodyPhase = when {
                    isBootstrapping -> LibraryBodyPhase.LOADING
                    items.isEmpty() -> LibraryBodyPhase.EMPTY
                    viewMode != ComicLibraryViewMode.STATS && effectiveViewEmpty -> LibraryBodyPhase.NO_RESULTS
                    else -> LibraryBodyPhase.CONTENT
                }

                // Keep filter chips and breadcrumbs rock-solid above the content transition
                if (viewMode != ComicLibraryViewMode.STATS &&
                    (bodyPhase == LibraryBodyPhase.CONTENT || bodyPhase == LibraryBodyPhase.NO_RESULTS)
                ) {
                    filterSubBar()
                }

                val pendingDimAlpha = remember { Animatable(1f) }
                val renderedOnceRef = remember { booleanArrayOf(false) }
                val gridContentKey = remember(
                    effectiveFilter,
                    effectiveViewMode,
                    effectiveFolderPath,
                    effectiveSortOrder,
                    displayLayout,
                    effectiveHiddenUnlocked,
                ) {
                    listOf(
                        effectiveFilter,
                        effectiveViewMode,
                        effectiveFolderPath,
                        effectiveSortOrder,
                        displayLayout,
                        effectiveHiddenUnlocked,
                    )
                }
                val gridEnterProgress = remember(gridContentKey) {
                    Animatable(if (renderedOnceRef[0]) 0f else 1f)
                }
                val isDerivingPending = items.size > ASYNC_DERIVE_THRESHOLD &&
                    lruDerived == null &&
                    asyncDerivedReady &&
                    (derived.filter != activeFilter ||
                        derived.folderPath != currentFolderPath ||
                        derived.viewMode != viewMode ||
                        derived.sortOrder != sortOrder ||
                        derived.query != debouncedQuery ||
                        asyncDerivedItemsRef !== items)
                LaunchedEffect(isDerivingPending) {
                    if (isDerivingPending) {
                        delay(85L)
                        pendingDimAlpha.animateTo(0.68f, tween(120, easing = FastOutSlowInEasing))
                    } else if (pendingDimAlpha.value != 1f) {
                        pendingDimAlpha.animateTo(1f, tween(130, easing = FastOutSlowInEasing))
                    }
                }
                LaunchedEffect(gridContentKey) {
                    renderedOnceRef[0] = true
                    if (gridEnterProgress.value < 1f) {
                        gridEnterProgress.animateTo(1f, tween(180, easing = FastOutSlowInEasing))
                    }
                }

                Crossfade(
                    targetState = bodyPhase,
                    animationSpec = tween(180),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) { phase ->
                    when (phase) {
                    LibraryBodyPhase.LOADING -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            NoteeHashLoader(size = 84.dp)
                        }
                    }
                    LibraryBodyPhase.EMPTY -> {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(32.dp),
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
                    LibraryBodyPhase.NO_RESULTS -> {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(32.dp),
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
                    LibraryBodyPhase.CONTENT -> {
                        if (viewMode == ComicLibraryViewMode.STATS) {
                            ComicLibraryStatsView(
                                items = items,
                                allSeriesGroups = derived.allSeriesGroups,
                                readingActivity = readingActivity,
                                loadCover = loadCover,
                                onOpenSeries = { group ->
                                    expandedContinueSeries = null
                                    expandedFolderSeriesKey = null
                                    expandedAlbumKey = null
                                    expandedAlbumPlaylist = emptyList()
                                    expandedSeriesKey = group.uniqueKey
                                },
                                onOpenAlbum = { album ->
                                    openAlbumDetail(album, listOf(album))
                                },
                                onToggleFavorite = onToggleFavorite,
                                onEditComic = { editingItem = it },
                                onManageSources = onManageSources,
                                onStartSemanticIndex = onStartSemanticIndex,
                                isSemanticDesktopSupported = isSemanticDesktopSupported,
                                isSemanticTextReady = isSemanticTextReady,
                                isSemanticVisionReady = isSemanticVisionReady,
                                isCompact = isCompact,
                                bottomContentPadding = if (useMobileIsland) 96.dp else 32.dp,
                                overviewListState = statsOverviewListState,
                                nestedScrollConnection = if (useMobileIsland) nestedScrollConnection else null,
                                activeDrillDown = activeStatsDrillDown,
                                onActiveDrillDownChange = { activeStatsDrillDown = it },
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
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

                        key(activeGridState) {
                        LazyVerticalGrid(
                            columns = gridCols,
                            state = activeGridState,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val enter = gridEnterProgress.value
                                    alpha = (0.25f + 0.75f * enter) * pendingDimAlpha.value
                                    translationY = (1f - enter) * 6.dp.toPx()
                                }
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
                            if ((continueEntries.isNotEmpty() || lastUndoBanner != null) && effectiveFilter == ComicLibraryFilter.ALL && effectiveQuery.isBlank() && effectiveFolderPath.isEmpty()) {
                                item(
                                    span = { GridItemSpan(maxLineSpan) },
                                    key = "continue_reading_shelf",
                                    contentType = "continue_shelf",
                                ) {
                                    ContinueReadingCarousel(
                                        entries = continueEntries,
                                        undoBanner = lastUndoBanner,
                                        isCompact = isCompact,
                                        loadCover = loadCover,
                                        selectedEntry = effectiveSelectedContinue,
                                        onSelectionChange = updateSelectedContinue,
                                        onOpen = { entry ->
                                            updateSelectedContinue(entry.toSelection())
                                            handleOpenComic(entry.item, entry.playlist)
                                        },
                                        onOpenDetails = openContinueDetails,
                                        onMarkRead = { entry ->
                                            updateSelectedContinue(entry.toSelection())
                                            onToggleRead(entry.item, true)
                                        },
                                        onDismiss = { entry ->
                                            val prevDismissed = dismissedContinue[entry.id]
                                            val now = kotlin.time.Clock.System.now().toEpochMilliseconds()
                                            val next = dismissedContinue + (entry.id to now)
                                            dismissedContinue = next
                                            preferences?.saveContinueDismissed(next)
                                            lastUndoBanner = ContinueUndoBanner(
                                                entry = entry,
                                                wasIgnored = false,
                                                previousDismissedAt = prevDismissed,
                                            )
                                        },
                                        onIgnore = { entry ->
                                            val nextIgnored = effectiveIgnoredContinue + entry.ignoreKey
                                            updateIgnoredContinue(nextIgnored)
                                            lastUndoBanner = ContinueUndoBanner(
                                                entry = entry,
                                                wasIgnored = true,
                                                previousDismissedAt = null,
                                            )
                                        },
                                        onUndo = {
                                            val banner = lastUndoBanner ?: return@ContinueReadingCarousel
                                            if (banner.wasIgnored) {
                                                updateIgnoredContinue(effectiveIgnoredContinue - banner.entry.ignoreKey)
                                            } else {
                                                val nextDismissed = if (banner.previousDismissedAt != null) {
                                                    dismissedContinue + (banner.entry.id to banner.previousDismissedAt)
                                                } else {
                                                    dismissedContinue - banner.entry.id
                                                }
                                                dismissedContinue = nextDismissed
                                                preferences?.saveContinueDismissed(nextDismissed)
                                            }
                                            updateSelectedContinue(banner.entry.toSelection())
                                            lastUndoBanner = null
                                        },
                                    )
                                }
                            }

                            if (displayLayout == ComicLibraryDisplayLayout.LIST) {
                                if (isFolderBrowseMode) {
                                    items(
                                        items = folderReadingOrders,
                                        key = { "folder_ro_list_${it.order.id}" },
                                        contentType = { "reading_order_banner" },
                                    ) { folderOrder ->
                                        ComicFolderReadingOrderBanner(
                                            item = folderOrder,
                                            compact = isPhoneGrid,
                                            loadCover = loadCover,
                                            onClick = {
                                                selectedReadingOrderId = folderOrder.order.id
                                                adHocReadingOrderSeries = null
                                                readingOrderScreenOpen = true
                                            },
                                            onContinue = { target ->
                                                val playlist = folderOrder.resolvedItems.mapNotNull { it.libraryItem }.ifEmpty { listOf(target) }
                                                handleOpenComic(target, playlist)
                                            },
                                            onEdit = if (onSaveReadingOrder != null) {
                                                { folderStudioDraft = folderOrder.order to true }
                                            } else null,
                                        )
                                    }
                                    items(
                                        items = browseEntries,
                                        key = { "blist_${it.uniqueKey}" },
                                        contentType = { "list_card" },
                                    ) { entry ->
                                        when (entry) {
                                            is ComicBrowseEntry.Subfolder -> ComicEditorialListCard(
                                                item = entry.node.leadItems.first(),
                                                seriesGroup = null,
                                                folderNode = entry.node,
                                                loadCover = loadCover,
                                                onClick = { navigateToFolder(entry.node.path) },
                                                onToggleFavorite = null,
                                                onEdit = null,
                                                isHidden = isHiddenUnlocked && entry.node.isHidden,
                                            )
                                            is ComicBrowseEntry.Series -> ComicEditorialListCard(
                                                item = entry.group.leadItem,
                                                seriesGroup = entry.group,
                                                loadCover = loadCover,
                                                onClick = {
                                                    expandedContinueSeries = null
                                                    expandedFolderSeriesKey = entry.uniqueKey
                                                },
                                                onToggleFavorite = null,
                                                onEdit = null,
                                                isHidden = isHiddenUnlocked && entry.group.isHidden,
                                            )
                                            is ComicBrowseEntry.Album -> ComicEditorialListCard(
                                                item = entry.item,
                                                seriesGroup = null,
                                                loadCover = loadCover,
                                                onClick = {
                                                    val siblings = browseEntries.filterIsInstance<ComicBrowseEntry.Album>().map { it.item }
                                                    openAlbumDetail(entry.item, siblings)
                                                },
                                                onToggleFavorite = { onToggleFavorite(entry.item, !entry.item.isFavorite) },
                                                onEdit = { editingItem = entry.item },
                                                isHidden = isHiddenUnlocked && entry.item.isHidden,
                                            )
                                        }
                                    }
                                } else if (effectiveViewMode == ComicLibraryViewMode.SERIES) {
                                    items(
                                        items = seriesGroups,
                                        key = { "list_${it.uniqueKey}" },
                                        contentType = { "list_card" },
                                    ) { group ->
                                        if (group.items.size == 1 && !group.isStandaloneBucket) {
                                            val single = group.items.first()
                                            ComicEditorialListCard(
                                                item = single,
                                                seriesGroup = null,
                                                loadCover = loadCover,
                                                onClick = { openAlbumDetail(single, listOf(single)) },
                                                onToggleFavorite = { onToggleFavorite(single, !single.isFavorite) },
                                                onEdit = { editingItem = single },
                                                isHidden = isHiddenUnlocked && single.isHidden,
                                            )
                                        } else {
                                            ComicEditorialListCard(
                                                item = group.leadItem,
                                                seriesGroup = group,
                                                loadCover = loadCover,
                                                onClick = {
                                                    expandedContinueSeries = null
                                                    expandedSeriesKey = group.uniqueKey
                                                },
                                                onToggleFavorite = null,
                                                onEdit = null,
                                                isHidden = isHiddenUnlocked && group.isHidden,
                                            )
                                        }
                                    }
                                } else {
                                    items(
                                        items = sortedItems,
                                        key = { "list_item_${it.uniqueKey}" },
                                        contentType = { "list_card" },
                                    ) { comic ->
                                        ComicEditorialListCard(
                                            item = comic,
                                            seriesGroup = null,
                                            loadCover = loadCover,
                                            onClick = {
                                                val playlist = orderedPlaylistForComic(comic, items)
                                                if (playlist.size <= 1) openAlbumDetail(comic, playlist)
                                                else handleOpenComic(comic, playlist)
                                            },
                                            onToggleFavorite = { onToggleFavorite(comic, !comic.isFavorite) },
                                            onEdit = { editingItem = comic },
                                            isHidden = isHiddenUnlocked && comic.isHidden,
                                        )
                                    }
                                }
                            } else {
                                if (isFolderBrowseMode) {
                                    items(
                                        items = folderReadingOrders,
                                        key = { "folder_ro_grid_${it.order.id}" },
                                        span = { GridItemSpan(maxLineSpan) },
                                        contentType = { "reading_order_banner" },
                                    ) { folderOrder ->
                                        ComicFolderReadingOrderBanner(
                                            item = folderOrder,
                                            compact = isPhoneGrid,
                                            loadCover = loadCover,
                                            onClick = {
                                                selectedReadingOrderId = folderOrder.order.id
                                                adHocReadingOrderSeries = null
                                                readingOrderScreenOpen = true
                                            },
                                            onContinue = { target ->
                                                val playlist = folderOrder.resolvedItems.mapNotNull { it.libraryItem }.ifEmpty { listOf(target) }
                                                handleOpenComic(target, playlist)
                                            },
                                            onEdit = if (onSaveReadingOrder != null) {
                                                { folderStudioDraft = folderOrder.order to true }
                                            } else null,
                                            modifier = Modifier.padding(bottom = 6.dp),
                                        )
                                    }
                                    items(
                                        items = browseEntries,
                                        key = { "bgrid_${it.uniqueKey}" },
                                        contentType = { entry ->
                                            when (entry) {
                                                is ComicBrowseEntry.Subfolder -> "grid_subfolder"
                                                is ComicBrowseEntry.Series -> "grid_series"
                                                is ComicBrowseEntry.Album -> "grid_album"
                                            }
                                        },
                                    ) { entry ->
                                        when (entry) {
                                            is ComicBrowseEntry.Subfolder -> ComicSubfolderCollectorTile(
                                                node = entry.node,
                                                compact = isPhoneGrid,
                                                loadCover = loadCover,
                                                onClick = { navigateToFolder(entry.node.path) },
                                                isHidden = isHiddenUnlocked && entry.node.isHidden,
                                            )
                                            is ComicBrowseEntry.Series -> ComicSeriesStackTile(
                                                group = entry.group,
                                                compact = isPhoneGrid,
                                                loadCover = loadCover,
                                                onClick = {
                                                    expandedContinueSeries = null
                                                    expandedFolderSeriesKey = entry.uniqueKey
                                                },
                                                isHidden = isHiddenUnlocked && entry.group.isHidden,
                                            )
                                            is ComicBrowseEntry.Album -> ComicCoverTile(
                                                item = entry.item,
                                                compact = isPhoneGrid,
                                                loadCover = loadCover,
                                                onOpen = {
                                                    val siblings = browseEntries.filterIsInstance<ComicBrowseEntry.Album>().map { it.item }
                                                    openAlbumDetail(entry.item, siblings)
                                                },
                                                onToggleFavorite = { onToggleFavorite(entry.item, !entry.item.isFavorite) },
                                                onEdit = { editingItem = entry.item },
                                                isHidden = isHiddenUnlocked && entry.item.isHidden,
                                            )
                                        }
                                    }
                                } else if (effectiveViewMode == ComicLibraryViewMode.SERIES) {
                                    items(
                                        items = seriesGroups,
                                        key = { "grid_${it.uniqueKey}" },
                                        contentType = { group ->
                                            if (group.items.size == 1 && !group.isStandaloneBucket) "grid_album" else "grid_series"
                                        },
                                    ) { group ->
                                        val semBadge = badgeForSeriesKey(group.uniqueKey)
                                        if (group.items.size == 1 && !group.isStandaloneBucket) {
                                            val single = group.items.first()
                                            ComicCoverTile(
                                                item = single,
                                                compact = isPhoneGrid,
                                                loadCover = loadCover,
                                                onOpen = { openAlbumDetail(single, listOf(single)) },
                                                onToggleFavorite = { onToggleFavorite(single, !single.isFavorite) },
                                                onEdit = { editingItem = single },
                                                showSubfolderContext = searchQuery.isNotBlank(),
                                                semanticBadgeLabel = semBadge,
                                                isHidden = isHiddenUnlocked && single.isHidden,
                                            )
                                        } else {
                                            ComicSeriesStackTile(
                                                group = group,
                                                compact = isPhoneGrid,
                                                loadCover = loadCover,
                                                onClick = {
                                                    expandedContinueSeries = null
                                                    expandedSeriesKey = group.uniqueKey
                                                },
                                                semanticBadgeLabel = semBadge,
                                                isHidden = isHiddenUnlocked && group.isHidden,
                                            )
                                        }
                                    }
                                } else {
                                    items(
                                        items = sortedItems,
                                        key = { "grid_item_${it.uniqueKey}" },
                                        contentType = { "grid_album" },
                                    ) { comic ->
                                        val semBadge = itemSeriesKeyByUniqueKey[comic.uniqueKey]?.let(badgeForSeriesKey)
                                        ComicCoverTile(
                                            item = comic,
                                            compact = isPhoneGrid,
                                            loadCover = loadCover,
                                            onOpen = {
                                                val playlist = orderedPlaylistForComic(comic, items)
                                                if (playlist.size <= 1) openAlbumDetail(comic, playlist)
                                                else handleOpenComic(comic, playlist)
                                            },
                                            onToggleFavorite = { onToggleFavorite(comic, !comic.isFavorite) },
                                            onEdit = { editingItem = comic },
                                            showSubfolderContext = searchQuery.isNotBlank(),
                                            semanticBadgeLabel = semBadge,
                                            isHidden = isHiddenUnlocked && comic.isHidden,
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
                    onOpenStats = {
                        setViewModeAndPersist(if (viewMode == ComicLibraryViewMode.STATS) ComicLibraryViewMode.SERIES else ComicLibraryViewMode.STATS)
                    },
                    statsActive = viewMode == ComicLibraryViewMode.STATS,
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
            isDriveSignedIn = isDriveSignedIn,
            onRequestDriveBacking = onRequestDriveBacking?.let { fn ->
                { requested ->
                    fn(editing, requested)
                    editingItem = null
                }
            },
            isDirectlyHidden = isComicDirectlyHidden(editing),
            isHiddenInherited = isComicHiddenInherited(editing),
            onToggleHidden = onToggleHideComic?.let { fn ->
                { nextHidden ->
                    fn(editing, nextHidden)
                    if (nextHidden && !isHiddenUnlocked) editingItem = null
                }
            },
        )
    }

    val studioDraft = folderStudioDraft
    if (studioDraft != null) {
        ComicReadingOrderStudioDialog(
            initialOrder = studioDraft.first,
            initialTab = ReadingOrderStudioTab.LIBRARY,
            isExistingSavedOrder = studioDraft.second,
            allSeriesGroups = derived.allSeriesGroups,
            allLibraryItems = items,
            loadCover = loadCover,
            loadNoteTableCandidates = loadNoteTableCandidates,
            onSave = { saved ->
                onSaveReadingOrder?.invoke(saved)
                folderStudioDraft = null
            },
            onDelete = if (studioDraft.second && onDeleteReadingOrder != null) {
                { id ->
                    onDeleteReadingOrder(id)
                    folderStudioDraft = null
                }
            } else null,
            onDismiss = { folderStudioDraft = null },
        )
    }
    }
}

@Composable
private fun ComicFolderBreadcrumb(
    path: List<String>,
    onNavigate: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val rootLabel = stringResource(Res.string.action_item_comic_library)
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(role = Role.Button) { onNavigate(emptyList()) }
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = ActionbarIconPack.ChevronLeft,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = rootLabel,
                color = colors.textMuted,
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
            )
        }
        for (i in path.indices) {
            val isLast = i == path.lastIndex
            Icon(
                imageVector = ActionbarIconPack.ChevronRight,
                contentDescription = null,
                tint = colors.textHint,
                modifier = Modifier.size(13.dp),
            )
            val target = path.take(i + 1)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .then(
                        if (!isLast) {
                            Modifier
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(role = Role.Button) { onNavigate(target) }
                        } else Modifier,
                    )
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            ) {
                Text(
                    text = path[i],
                    color = if (isLast) colors.text else colors.textMuted,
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

@Composable
private fun ComicLibrarySearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester = remember { FocusRequester() },
    matchCount: Int? = null,
    shortcutHint: String? = null,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val focusManager = LocalFocusManager.current
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    val hint = stringResource(Res.string.comic_library_search_hint)
    val clearDesc = stringResource(Res.string.a11y_gallery_clear_search)
    val borderColor = if (isFocused) colors.accent.copy(alpha = 0.65f) else colors.cardBorder
    Row(
        modifier = modifier
            .height(34.dp)
            .clip(shape)
            .background(colors.cardBg)
            .border(1.dp, borderColor, shape)
            .padding(start = 10.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = NoteeIconPack.Search,
            contentDescription = null,
            tint = if (isFocused) colors.accent else colors.textHint,
            modifier = Modifier.size(14.dp),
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
                    style = NoteeStyle().copy(fontSize = 12.5.sp),
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = NoteeStyle().copy(fontSize = 12.5.sp, color = colors.text),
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
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                modifier = Modifier.padding(end = 4.dp),
            )
        } else if (query.isEmpty() && shortcutHint != null && !isFocused) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.insetBg)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = shortcutHint,
                    color = colors.textMuted,
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                )
            }
        }
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = clearDesc }
                    .clickable(role = Role.Button) { onQueryChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = NoteeIconPack.X,
                    contentDescription = null,
                    tint = colors.icon,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

@Composable
internal fun LibraryFilterChip(
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    val shape = RoundedCornerShape(6.dp)
    val bg by animateColorAsState(
        targetValue = if (active) accent.copy(alpha = if (colors.isDark) 0.20f else 0.13f) else Color.Transparent,
        animationSpec = tween(150),
    )
    val textColor by animateColorAsState(
        targetValue = if (active) accent else colors.textMuted,
        animationSpec = tween(150),
    )
    Box(
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            color = textColor,
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium),
        )
    }
}
