package com.melanoxy.noteelus.feature.comic

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.core.common.IoDispatcher
import com.melanoxy.noteelus.core.common.formatLocalDate
import com.melanoxy.noteelus.core.database.entities.comic.ComicReadingActivityEntity
import com.melanoxy.noteelus.core.designsystem.components.NoteeHashLoader
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronRight
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.platform.ComicBookSession
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_continue_next_a11y
import com.melanoxy.noteelus.core.resources.comic_continue_prev_a11y
import com.melanoxy.noteelus.core.resources.comic_library_series_issues
import com.melanoxy.noteelus.core.resources.comic_library_series_start
import com.melanoxy.noteelus.core.resources.comic_stats_ai_action_index
import com.melanoxy.noteelus.core.resources.comic_stats_ai_action_settings
import com.melanoxy.noteelus.core.resources.comic_stats_ai_missing_clusters
import com.melanoxy.noteelus.core.resources.comic_stats_ai_missing_text
import com.melanoxy.noteelus.core.resources.comic_stats_ai_missing_title
import com.melanoxy.noteelus.core.resources.comic_stats_ai_missing_vision
import com.melanoxy.noteelus.core.resources.comic_stats_authors_title
import com.melanoxy.noteelus.core.resources.comic_stats_decades_title
import com.melanoxy.noteelus.core.resources.comic_stats_drill_back
import com.melanoxy.noteelus.core.resources.comic_stats_drill_empty
import com.melanoxy.noteelus.core.resources.comic_stats_drill_filter_all
import com.melanoxy.noteelus.core.resources.comic_stats_drill_filter_favorites
import com.melanoxy.noteelus.core.resources.comic_stats_drill_filter_read
import com.melanoxy.noteelus.core.resources.comic_stats_drill_filter_reading
import com.melanoxy.noteelus.core.resources.comic_stats_drill_filter_unread
import com.melanoxy.noteelus.core.resources.comic_stats_drill_sort_progress
import com.melanoxy.noteelus.core.resources.comic_stats_drill_sort_recent
import com.melanoxy.noteelus.core.resources.comic_stats_drill_sort_relevance
import com.melanoxy.noteelus.core.resources.comic_stats_drill_sort_title
import com.melanoxy.noteelus.core.resources.comic_stats_formats_title
import com.melanoxy.noteelus.core.resources.comic_stats_genres_ai_note
import com.melanoxy.noteelus.core.resources.comic_stats_genres_empty
import com.melanoxy.noteelus.core.resources.comic_stats_genres_title
import com.melanoxy.noteelus.core.resources.comic_stats_kpi_favorites
import com.melanoxy.noteelus.core.resources.comic_stats_kpi_pages
import com.melanoxy.noteelus.core.resources.comic_stats_kpi_series
import com.melanoxy.noteelus.core.resources.comic_stats_kpi_size
import com.melanoxy.noteelus.core.resources.comic_stats_kpi_volumes
import com.melanoxy.noteelus.core.resources.comic_stats_primary_share
import com.melanoxy.noteelus.core.resources.comic_stats_publishers_title
import com.melanoxy.noteelus.core.resources.comic_stats_random_title
import com.melanoxy.noteelus.core.resources.comic_stats_series_count
import com.melanoxy.noteelus.core.resources.comic_stats_styles_title
import com.melanoxy.noteelus.core.resources.comic_stats_taste_change_pace
import com.melanoxy.noteelus.core.resources.comic_stats_taste_in_style
import com.melanoxy.noteelus.core.resources.comic_stats_taste_surprise
import com.melanoxy.noteelus.core.resources.comic_stats_universes_title
import com.melanoxy.noteelus.core.resources.comic_stats_unread_count
import com.melanoxy.noteelus.core.resources.comic_taxonomy_genre_adventure
import com.melanoxy.noteelus.core.resources.comic_taxonomy_genre_animals_fable
import com.melanoxy.noteelus.core.resources.comic_taxonomy_genre_fantasy
import com.melanoxy.noteelus.core.resources.comic_taxonomy_genre_history_war
import com.melanoxy.noteelus.core.resources.comic_taxonomy_genre_horror_mystery
import com.melanoxy.noteelus.core.resources.comic_taxonomy_genre_humor
import com.melanoxy.noteelus.core.resources.comic_taxonomy_genre_mythology_epic
import com.melanoxy.noteelus.core.resources.comic_taxonomy_genre_poetic_dream
import com.melanoxy.noteelus.core.resources.comic_taxonomy_genre_scifi
import com.melanoxy.noteelus.core.resources.comic_taxonomy_genre_slice_of_life
import com.melanoxy.noteelus.core.resources.comic_taxonomy_genre_sports
import com.melanoxy.noteelus.core.resources.comic_taxonomy_genre_superhero
import com.melanoxy.noteelus.core.resources.comic_taxonomy_genre_thriller_noir
import com.melanoxy.noteelus.core.resources.comic_taxonomy_genre_western
import com.melanoxy.noteelus.core.resources.comic_taxonomy_genre_youth_family
import com.melanoxy.noteelus.core.resources.comic_taxonomy_style_black_and_white
import com.melanoxy.noteelus.core.resources.comic_taxonomy_style_cartoon_expressive
import com.melanoxy.noteelus.core.resources.comic_taxonomy_style_dark_gothic
import com.melanoxy.noteelus.core.resources.comic_taxonomy_style_dynamic_manga
import com.melanoxy.noteelus.core.resources.comic_taxonomy_style_ligne_claire
import com.melanoxy.noteelus.core.resources.comic_taxonomy_style_painted_watercolor
import com.melanoxy.noteelus.core.resources.comic_taxonomy_style_realistic_detailed
import com.melanoxy.noteelus.core.resources.comic_taxonomy_style_vibrant_comics
import com.melanoxy.noteelus.data.search.semantic.ComicSemanticCorpusSnapshot
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.time.Clock

sealed interface ComicStatsDrillDown {
    val seriesKeys: List<String>
    val accentHex: Long?

    data class Genre(val genreId: String, override val seriesKeys: List<String>, override val accentHex: Long) : ComicStatsDrillDown
    data class VisualStyle(val styleId: String, override val seriesKeys: List<String>, override val accentHex: Long) : ComicStatsDrillDown
    data class Universe(val title: String, override val seriesKeys: List<String>, override val accentHex: Long? = null) : ComicStatsDrillDown
    data class Facet(val title: String, override val seriesKeys: List<String>, override val accentHex: Long? = null) : ComicStatsDrillDown
    data class Taste(val changeOfPace: Boolean, override val seriesKeys: List<String>, override val accentHex: Long? = null) : ComicStatsDrillDown
}

private enum class DrillFilter { ALL, UNREAD, READING, FAVORITES, READ }
private enum class DrillSort { RELEVANCE, RECENT, TITLE_AZ, PROGRESS }

private fun genreLabelRes(id: String): StringResource? = when (id) {
    "adventure" -> Res.string.comic_taxonomy_genre_adventure
    "scifi" -> Res.string.comic_taxonomy_genre_scifi
    "fantasy" -> Res.string.comic_taxonomy_genre_fantasy
    "thriller_noir" -> Res.string.comic_taxonomy_genre_thriller_noir
    "history_war" -> Res.string.comic_taxonomy_genre_history_war
    "humor" -> Res.string.comic_taxonomy_genre_humor
    "slice_of_life" -> Res.string.comic_taxonomy_genre_slice_of_life
    "horror_mystery" -> Res.string.comic_taxonomy_genre_horror_mystery
    "western" -> Res.string.comic_taxonomy_genre_western
    "superhero" -> Res.string.comic_taxonomy_genre_superhero
    "mythology_epic" -> Res.string.comic_taxonomy_genre_mythology_epic
    "animals_fable" -> Res.string.comic_taxonomy_genre_animals_fable
    "youth_family" -> Res.string.comic_taxonomy_genre_youth_family
    "sports" -> Res.string.comic_taxonomy_genre_sports
    "poetic_dream" -> Res.string.comic_taxonomy_genre_poetic_dream
    else -> null
}

private fun styleLabelRes(id: String): StringResource? = when (id) {
    "ligne_claire" -> Res.string.comic_taxonomy_style_ligne_claire
    "painted_watercolor" -> Res.string.comic_taxonomy_style_painted_watercolor
    "black_and_white" -> Res.string.comic_taxonomy_style_black_and_white
    "dark_gothic" -> Res.string.comic_taxonomy_style_dark_gothic
    "dynamic_manga" -> Res.string.comic_taxonomy_style_dynamic_manga
    "vibrant_comics" -> Res.string.comic_taxonomy_style_vibrant_comics
    "realistic_detailed" -> Res.string.comic_taxonomy_style_realistic_detailed
    "cartoon_expressive" -> Res.string.comic_taxonomy_style_cartoon_expressive
    else -> null
}

@Composable
internal fun ComicLibraryStatsView(
    items: List<ComicLibraryItem>,
    allSeriesGroups: List<ComicSeriesGroup>,
    readingActivity: List<ComicReadingActivityEntity>,
    loadCover: suspend (ComicLibraryItem, maxWidthPx: Int) -> ComicPageImage?,
    openComicSession: (suspend (ComicLibraryItem, (Float) -> Unit) -> ComicBookSession?)? = null,
    onOpenComicAtPage: ((ComicLibraryItem, List<ComicLibraryItem>, Int) -> Unit)? = null,
    onOpenSeries: (ComicSeriesGroup) -> Unit,
    onOpenAlbum: (ComicLibraryItem) -> Unit,
    onToggleFavorite: (ComicLibraryItem, Boolean) -> Unit,
    onEditComic: (ComicLibraryItem) -> Unit,
    onManageSources: (() -> Unit)?,
    onStartSemanticIndex: (() -> Unit)?,
    isSemanticDesktopSupported: Boolean,
    isSemanticTextReady: Boolean,
    isSemanticVisionReady: Boolean,
    isCompact: Boolean,
    displayLayout: ComicLibraryDisplayLayout = ComicLibraryDisplayLayout.GRID,
    bottomContentPadding: Dp,
    overviewListState: LazyListState = rememberLazyListState(),
    nestedScrollConnection: NestedScrollConnection? = null,
    activeDrillDown: ComicStatsDrillDown?,
    onActiveDrillDownChange: (ComicStatsDrillDown?) -> Unit,
    modifier: Modifier = Modifier,
    corpusSnapshotOverride: ComicSemanticCorpusSnapshot? = null,
    todayIsoOverride: String? = null,
) {
    val colors = Notee.colors
    var corpusSnapshot by remember(corpusSnapshotOverride) {
        mutableStateOf(corpusSnapshotOverride ?: ComicSemanticCorpusSnapshot.EMPTY)
    }

    LaunchedEffect(corpusSnapshotOverride, isSemanticDesktopSupported, isSemanticTextReady, isSemanticVisionReady) {
        if (corpusSnapshotOverride != null) {
            corpusSnapshot = corpusSnapshotOverride
            return@LaunchedEffect
        }
        val initial = withContext(Dispatchers.Default) {
            runCatching { SemanticSearchBridge.getComicCorpusSnapshot() }.getOrDefault(ComicSemanticCorpusSnapshot.EMPTY)
        }
        corpusSnapshot = initial
        if (isSemanticDesktopSupported && isSemanticTextReady && (!initial.hasGenreAnchors || (isSemanticVisionReady && !initial.hasVisualAnchors))) {
            runCatching { SemanticSearchBridge.ensureComicTaxonomyAnchors() }
            val refreshed = withContext(Dispatchers.Default) {
                runCatching { SemanticSearchBridge.getComicCorpusSnapshot() }.getOrDefault(initial)
            }
            corpusSnapshot = refreshed
        }
    }

    val todayIso = remember(todayIsoOverride) {
        todayIsoOverride ?: run {
            val nowMs = Clock.System.now().toEpochMilliseconds()
            val formatted = runCatching { formatLocalDate(nowMs, "yyyy-MM-dd") }.getOrNull()
            if (formatted != null && formatted.length == 10 && formatted[4] == '-' && formatted[7] == '-') {
                formatted
            } else {
                val day = if (nowMs >= 0L) nowMs / 86_400_000L else (nowMs - 86_399_999L) / 86_400_000L
                ComicLibraryStatsEngine.epochDayToIsoDate(day)
            }
        }
    }

    var report by remember { mutableStateOf<ComicLibraryStatsReport?>(null) }
    LaunchedEffect(items, allSeriesGroups, readingActivity, corpusSnapshot, todayIso) {
        val computed = withContext(Dispatchers.Default) {
            ComicLibraryStatsEngine.compute(
                items = items,
                allSeriesGroups = allSeriesGroups,
                readingActivity = readingActivity,
                snapshot = corpusSnapshot,
                todayIso = todayIso,
            )
        }
        report = computed
    }

    if (activeDrillDown != null) {
        NavigationBackHandler(
            rememberNavigationEventState(NavigationEventInfo.None),
            onBackCompleted = { onActiveDrillDownChange(null) },
        )
    }

    val currentReport = report
    if (currentReport == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            NoteeHashLoader(size = 64.dp)
        }
        return
    }

    val pickSurpriseSeries: (List<ComicSeriesGroup>) -> Unit = { candidates ->
        val pool = candidates.filter { it.readCount == 0 && it.readingCount == 0 }.ifEmpty { candidates }
        if (pool.isNotEmpty()) {
            val picked = pool[Random.nextInt(pool.size)]
            if (picked.items.size == 1) onOpenAlbum(picked.leadItem) else onOpenSeries(picked)
        }
    }

    Crossfade(
        targetState = activeDrillDown,
        animationSpec = tween(160),
        modifier = modifier.fillMaxSize(),
    ) { drill ->
        if (drill != null) {
            val drillTitle = when (drill) {
                is ComicStatsDrillDown.Genre -> genreLabelRes(drill.genreId)?.let { stringResource(it) } ?: drill.genreId
                is ComicStatsDrillDown.VisualStyle -> styleLabelRes(drill.styleId)?.let { stringResource(it) } ?: drill.styleId
                is ComicStatsDrillDown.Universe -> drill.title
                is ComicStatsDrillDown.Facet -> drill.title
                is ComicStatsDrillDown.Taste -> stringResource(
                    if (drill.changeOfPace) Res.string.comic_stats_taste_change_pace
                    else Res.string.comic_stats_taste_in_style,
                )
            }
            val orderedGroups = remember(drill.seriesKeys, currentReport.seriesBySemanticKey) {
                drill.seriesKeys.mapNotNull { currentReport.seriesBySemanticKey[it] }
            }
            ComicStatsDrillDownView(
                title = drillTitle,
                accentColor = drill.accentHex?.let { Color(it) } ?: colors.accent,
                groups = orderedGroups,
                isCompact = isCompact,
                displayLayout = displayLayout,
                bottomContentPadding = bottomContentPadding,
                loadCover = loadCover,
                onBack = { onActiveDrillDownChange(null) },
                onSurpriseMe = { pickSurpriseSeries(it) },
                onOpenSeries = { g ->
                    if (g.items.size == 1) onOpenAlbum(g.leadItem) else onOpenSeries(g)
                },
                onToggleFavorite = onToggleFavorite,
                onEditComic = onEditComic,
                nestedScrollConnection = nestedScrollConnection,
            )
        } else {
            ComicStatsOverviewContent(
                report = currentReport,
                isCompact = isCompact,
                displayLayout = displayLayout,
                bottomContentPadding = bottomContentPadding,
                listState = overviewListState,
                nestedScrollConnection = nestedScrollConnection,
                loadCover = loadCover,
                openComicSession = openComicSession,
                onOpenComicAtPage = onOpenComicAtPage,
                onOpenDrillDown = { onActiveDrillDownChange(it) },
                onOpenSeries = { g ->
                    if (g.items.size == 1) onOpenAlbum(g.leadItem) else onOpenSeries(g)
                },
                onAiAction = when {
                    isSemanticDesktopSupported && isSemanticTextReady && onStartSemanticIndex != null -> onStartSemanticIndex
                    onManageSources != null -> onManageSources
                    else -> null
                },
                aiActionLabel = stringResource(
                    if (isSemanticDesktopSupported && isSemanticTextReady && onStartSemanticIndex != null) {
                        Res.string.comic_stats_ai_action_index
                    } else {
                        Res.string.comic_stats_ai_action_settings
                    },
                ),
            )
        }
    }
}

private fun pickRandomDiscoveryPicks(
    report: ComicLibraryStatsReport,
    previousKeys: Set<String>,
    count: Int = 3,
    random: Random = Random.Default,
): List<Pair<String, ComicSeriesGroup>> {
    val allEntries = report.seriesBySemanticKey.entries.map { it.key to it.value }
    if (allEntries.isEmpty() || count <= 0) return emptyList()
    val unread = allEntries.filter { (_, g) -> g.readCount == 0 && g.readingCount == 0 }
    val preferred = unread.ifEmpty { allEntries }
    val freshPreferred = if (previousKeys.isNotEmpty() && preferred.size > count) {
        preferred.filterNot { (k, _) -> k in previousKeys }.ifEmpty { preferred }
    } else {
        preferred
    }
    val picked = ArrayList<Pair<String, ComicSeriesGroup>>(minOf(count, allEntries.size))
    val seen = HashSet<String>(count * 2)
    for (entry in freshPreferred.shuffled(random)) {
        if (picked.size >= count) break
        if (seen.add(entry.first)) picked += entry
    }
    if (picked.size < count) {
        for (entry in allEntries.shuffled(random)) {
            if (picked.size >= count) break
            if (seen.add(entry.first)) picked += entry
        }
    }
    return picked
}

@Composable
private fun ComicStatsOverviewContent(
    report: ComicLibraryStatsReport,
    isCompact: Boolean,
    displayLayout: ComicLibraryDisplayLayout = ComicLibraryDisplayLayout.GRID,
    bottomContentPadding: Dp,
    listState: LazyListState,
    nestedScrollConnection: NestedScrollConnection?,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    openComicSession: (suspend (ComicLibraryItem, (Float) -> Unit) -> ComicBookSession?)? = null,
    onOpenComicAtPage: ((ComicLibraryItem, List<ComicLibraryItem>, Int) -> Unit)? = null,
    onOpenDrillDown: (ComicStatsDrillDown) -> Unit,
    onOpenSeries: (ComicSeriesGroup) -> Unit,
    onAiAction: (() -> Unit)?,
    aiActionLabel: String,
) {
    val colors = Notee.colors
    val sidePadding = if (isCompact) 16.dp else 24.dp
    val isReduced = displayLayout == ComicLibraryDisplayLayout.LIST
    var randomPicks by remember(report.seriesBySemanticKey) {
        mutableStateOf(pickRandomDiscoveryPicks(report, previousKeys = emptySet(), count = 3))
    }
    var activePickIndex by remember(randomPicks) { mutableIntStateOf(0) }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .then(if (nestedScrollConnection != null) Modifier.nestedScroll(nestedScrollConnection) else Modifier),
        contentPadding = PaddingValues(
            start = sidePadding,
            end = sidePadding,
            top = 12.dp,
            bottom = bottomContentPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(if (isReduced) 14.dp else 24.dp),
    ) {
        // 1. Overview KPIs
        item(key = "stats_overview_activity") {
            ComicStatsKpiGrid(overview = report.overview, isCompact = isCompact, compactDensity = isReduced)
        }

        // 2. Random 3-BD Discovery Carousel
        if (randomPicks.isNotEmpty()) {
            item(key = "stats_random_carousel") {
                val safeIndex = activePickIndex.coerceIn(0, randomPicks.lastIndex)
                val navShape = RoundedCornerShape(7.dp)
                val navBg = if (colors.isDark) colors.menuBg else colors.cardBg
                ComicStatsSection(
                    title = stringResource(Res.string.comic_stats_random_title),
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .height(28.dp)
                                    .clip(navShape)
                                    .background(navBg)
                                    .border(1.dp, colors.cardBorder, navShape)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(role = Role.Button) {
                                        val prev = randomPicks.mapTo(HashSet()) { it.first }
                                        randomPicks = pickRandomDiscoveryPicks(report, previousKeys = prev, count = 3)
                                        activePickIndex = 0
                                    }
                                    .padding(horizontal = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = ComicShuffleIcon,
                                    contentDescription = null,
                                    tint = colors.icon,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = stringResource(Res.string.comic_stats_taste_surprise),
                                    color = colors.text,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                                )
                            }
                            if (randomPicks.size > 1) {
                                val prevDesc = stringResource(Res.string.comic_continue_prev_a11y)
                                val nextDesc = stringResource(Res.string.comic_continue_next_a11y)
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(navShape)
                                        .background(navBg)
                                        .border(1.dp, colors.cardBorder, navShape)
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .semantics { contentDescription = prevDesc }
                                        .clickable(role = Role.Button) {
                                            activePickIndex = (safeIndex - 1 + randomPicks.size) % randomPicks.size
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = ActionbarIconPack.ChevronLeft,
                                        contentDescription = null,
                                        tint = colors.icon,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(navShape)
                                        .background(navBg)
                                        .border(1.dp, colors.cardBorder, navShape)
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .semantics { contentDescription = nextDesc }
                                        .clickable(role = Role.Button) {
                                            activePickIndex = (safeIndex + 1) % randomPicks.size
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = ActionbarIconPack.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.icon,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    },
                ) {
                    ComicStatsRandomCarousel(
                        picks = randomPicks,
                        activeIndex = safeIndex,
                        primaryGenreBySeriesKey = report.primaryGenreBySeriesKey,
                        isCompact = isCompact,
                        isReduced = isReduced,
                        loadCover = loadCover,
                        openComicSession = openComicSession,
                        onOpenComicAtPage = onOpenComicAtPage,
                        onSelectIndex = { activePickIndex = it },
                        onOpenSeries = onOpenSeries,
                    )
                }
            }
        }

        // 3. Genres & moods (hybrid metadata + embeddings)
        item(key = "stats_genres") {
            ComicStatsSection(
                title = stringResource(Res.string.comic_stats_genres_title),
                trailing = if (report.aiClassifiedGenreSeriesCount > 0) {
                    {
                        Text(
                            text = stringResource(Res.string.comic_stats_genres_ai_note, report.aiClassifiedGenreSeriesCount),
                            color = colors.textMuted,
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                        )
                    }
                } else null,
            ) {
                if (report.genres.isEmpty()) {
                    ComicStatsAiPlaceholderCard(
                        message = stringResource(Res.string.comic_stats_genres_empty),
                        actionLabel = aiActionLabel,
                        onAction = onAiAction,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val dnaGenres = remember(report.genres) {
                            report.genres.filter { it.primaryShareFraction > 0.005f }
                        }
                        if (dnaGenres.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (isReduced) 6.dp else 8.dp)
                                    .clip(CircleShape),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                for (g in dnaGenres) {
                                    Box(
                                        modifier = Modifier
                                            .weight(g.primaryShareFraction)
                                            .fillMaxHeight()
                                            .background(Color(g.accentColorHex)),
                                    )
                                }
                            }
                        }

                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val cols = if (isReduced) {
                                when {
                                    maxWidth < 520.dp -> 1
                                    maxWidth < 900.dp -> 2
                                    else -> 3
                                }
                            } else {
                                when {
                                    maxWidth < 520.dp -> 2
                                    maxWidth < 820.dp -> 3
                                    maxWidth < 1120.dp -> 4
                                    else -> 5
                                }
                            }
                            val gap = if (isReduced) 8.dp else 12.dp
                            val rows = report.genres.chunked(cols)
                            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                                for (row in rows) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(gap),
                                    ) {
                                        for (genre in row) {
                                            val label = genreLabelRes(genre.genreId)?.let { stringResource(it) } ?: genre.genreId
                                            if (isReduced) {
                                                ComicStatsGenreCompactRow(
                                                    genre = genre,
                                                    label = label,
                                                    onClick = {
                                                        onOpenDrillDown(
                                                            ComicStatsDrillDown.Genre(
                                                                genreId = genre.genreId,
                                                                seriesKeys = genre.allSeriesKeys,
                                                                accentHex = genre.accentColorHex,
                                                            ),
                                                        )
                                                    },
                                                    modifier = Modifier.weight(1f),
                                                )
                                            } else {
                                                ComicStatsGenreCard(
                                                    genre = genre,
                                                    label = label,
                                                    isCompact = isCompact,
                                                    loadCover = loadCover,
                                                    onClick = {
                                                        onOpenDrillDown(
                                                            ComicStatsDrillDown.Genre(
                                                                genreId = genre.genreId,
                                                                seriesKeys = genre.allSeriesKeys,
                                                                accentHex = genre.accentColorHex,
                                                            ),
                                                        )
                                                    },
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                        }
                                        repeat(cols - row.size) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (!report.hasStoryVectors && onAiAction != null) {
                        Spacer(Modifier.height(6.dp))
                        ComicStatsAiPlaceholderCard(
                            message = stringResource(Res.string.comic_stats_ai_missing_text),
                            actionLabel = aiActionLabel,
                            onAction = onAiAction,
                        )
                    }
                }
            }
        }

        // 4. Visual / art styles (IMAGE embeddings)
        item(key = "stats_visual_styles") {
            ComicStatsSection(title = stringResource(Res.string.comic_stats_styles_title)) {
                if (!report.hasVisualVectors || report.visualStyles.isEmpty()) {
                    ComicStatsAiPlaceholderCard(
                        message = stringResource(Res.string.comic_stats_ai_missing_vision),
                        actionLabel = aiActionLabel,
                        onAction = onAiAction,
                    )
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val cols = if (isReduced) {
                            if (maxWidth < 560.dp) 1 else if (maxWidth < 920.dp) 2 else 3
                        } else {
                            if (maxWidth < 600.dp) 2 else if (maxWidth < 900.dp) 3 else 4
                        }
                        val gap = if (isReduced) 8.dp else 12.dp
                        val rows = report.visualStyles.chunked(cols)
                        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                            for (row in rows) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(gap),
                                ) {
                                    for (style in row) {
                                        val label = styleLabelRes(style.styleId)?.let { stringResource(it) } ?: style.styleId
                                        if (isReduced) {
                                            ComicStatsVisualStyleCompactRow(
                                                style = style,
                                                label = label,
                                                loadCover = loadCover,
                                                onClick = {
                                                    onOpenDrillDown(
                                                        ComicStatsDrillDown.VisualStyle(
                                                            styleId = style.styleId,
                                                            seriesKeys = style.seriesKeys,
                                                            accentHex = style.accentColorHex,
                                                        ),
                                                    )
                                                },
                                                modifier = Modifier.weight(1f),
                                            )
                                        } else {
                                            ComicStatsVisualStyleCard(
                                                style = style,
                                                label = label,
                                                loadCover = loadCover,
                                                onClick = {
                                                    onOpenDrillDown(
                                                        ComicStatsDrillDown.VisualStyle(
                                                            styleId = style.styleId,
                                                            seriesKeys = style.seriesKeys,
                                                            accentHex = style.accentColorHex,
                                                        ),
                                                    )
                                                },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                    repeat(cols - row.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Auto-discovered universes (clusters)
        item(key = "stats_universes") {
            ComicStatsSection(title = stringResource(Res.string.comic_stats_universes_title)) {
                if (report.universes.isEmpty()) {
                    ComicStatsAiPlaceholderCard(
                        message = stringResource(Res.string.comic_stats_ai_missing_clusters),
                        actionLabel = aiActionLabel,
                        onAction = onAiAction,
                    )
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val cols = if (isReduced) {
                            if (maxWidth < 600.dp) 1 else if (maxWidth < 960.dp) 2 else 3
                        } else {
                            if (maxWidth < 620.dp) 1 else if (maxWidth < 960.dp) 2 else 3
                        }
                        val gap = if (isReduced) 8.dp else 12.dp
                        val rows = report.universes.chunked(cols)
                        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                            for (row in rows) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(gap),
                                ) {
                                    for (cluster in row) {
                                        val subtitleGenre = cluster.dominantGenreId?.let { genreLabelRes(it) }?.let { stringResource(it) }
                                        ComicStatsUniverseCard(
                                            cluster = cluster,
                                            dominantGenreLabel = subtitleGenre,
                                            loadCover = loadCover,
                                            isReduced = isReduced,
                                            onClick = {
                                                onOpenDrillDown(
                                                    ComicStatsDrillDown.Universe(
                                                        title = cluster.title,
                                                        seriesKeys = cluster.seriesKeys,
                                                    ),
                                                )
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    repeat(cols - row.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. Top Authors, Publishers, Decades & Formats (all clickable)
        if (report.topAuthors.isNotEmpty() || report.topPublishers.isNotEmpty() || report.decades.isNotEmpty() || report.formats.isNotEmpty()) {
            item(key = "stats_facets") {
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    if (report.topAuthors.isNotEmpty()) {
                        ComicStatsSection(title = stringResource(Res.string.comic_stats_authors_title)) {
                            ComicStatsFacetPillWrap(
                                facets = report.topAuthors,
                                onClickFacet = { facet ->
                                    onOpenDrillDown(ComicStatsDrillDown.Facet(facet.label, facet.seriesKeys))
                                },
                            )
                        }
                    }
                    if (report.topPublishers.isNotEmpty()) {
                        ComicStatsSection(title = stringResource(Res.string.comic_stats_publishers_title)) {
                            ComicStatsFacetPillWrap(
                                facets = report.topPublishers,
                                onClickFacet = { facet ->
                                    onOpenDrillDown(ComicStatsDrillDown.Facet(facet.label, facet.seriesKeys))
                                },
                            )
                        }
                    }
                    if (report.decades.isNotEmpty()) {
                        ComicStatsSection(title = stringResource(Res.string.comic_stats_decades_title)) {
                            ComicStatsDecadesHistogram(
                                decades = report.decades,
                                onClickDecade = { facet ->
                                    onOpenDrillDown(ComicStatsDrillDown.Facet(facet.label, facet.seriesKeys))
                                },
                            )
                        }
                    }
                    if (report.formats.isNotEmpty()) {
                        ComicStatsSection(title = stringResource(Res.string.comic_stats_formats_title)) {
                            ComicStatsFacetPillWrap(
                                facets = report.formats,
                                onClickFacet = { facet ->
                                    onOpenDrillDown(ComicStatsDrillDown.Facet(facet.label, facet.seriesKeys))
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComicStatsSection(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val colors = Notee.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 15.5.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
                modifier = Modifier.weight(1f),
            )
            trailing?.invoke()
        }
        content()
    }
}

@Composable
private fun ComicStatsKpiGrid(
    overview: ComicLibraryOverviewStats,
    isCompact: Boolean,
    compactDensity: Boolean = false,
) {
    val pct = (overview.completionFraction * 100f).roundToInt()
    val sizeText = formatStatsByteSize(overview.totalSizeBytes)
    val volumesLabel = stringResource(Res.string.comic_stats_kpi_volumes)

    val cards = listOf(
        Triple(volumesLabel, "${formatGroupedInt(overview.readVolumes)} / ${formatGroupedInt(overview.totalVolumes)}", "$pct%"),
        Triple(stringResource(Res.string.comic_stats_kpi_series), formatGroupedInt(overview.totalSeries), if (overview.mangaSeriesCount > 0) "${overview.bdSeriesCount} BD · ${overview.mangaSeriesCount} Manga" else null),
        Triple(stringResource(Res.string.comic_stats_kpi_pages), formatGroupedInt(overview.estimatedPagesRead), if (overview.totalKnownPages > 0) "/ ${formatGroupedInt(overview.totalKnownPages)}" else null),
        Triple(stringResource(Res.string.comic_stats_kpi_favorites), formatGroupedInt(overview.favoriteVolumes), null),
        Triple(stringResource(Res.string.comic_stats_kpi_size), sizeText, null),
    )

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val cols = when {
            !isCompact && maxWidth >= 760.dp -> 5
            !isCompact && maxWidth >= 520.dp -> 3
            else -> 2
        }
        val gap = if (compactDensity) 8.dp else 10.dp
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            for (row in cards.chunked(cols)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    for ((label, value, sub) in row) {
                        ComicStatsKpiCard(
                            label = label,
                            value = value,
                            sublabel = sub,
                            progressFraction = if (label == volumesLabel) overview.completionFraction else null,
                            compactDensity = compactDensity,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(cols - row.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ComicStatsKpiCard(
    label: String,
    value: String,
    sublabel: String?,
    progressFraction: Float?,
    compactDensity: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val shape = RoundedCornerShape(if (compactDensity) 10.dp else 12.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(colors.cardBg)
            .border(1.dp, colors.cardBorder, shape)
            .padding(
                horizontal = if (compactDensity) 10.dp else 14.dp,
                vertical = if (compactDensity) 8.dp else 12.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(if (compactDensity) 2.dp else 4.dp),
    ) {
        Text(
            text = label,
            color = colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = NoteeStyle().copy(fontSize = if (compactDensity) 10.5.sp else 11.5.sp, fontWeight = FontWeight.Medium),
        )
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = value,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(
                    fontSize = if (compactDensity) 15.5.sp else 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
            )
            if (sublabel != null) {
                Text(
                    text = sublabel,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = if (compactDensity) 10.5.sp else 11.5.sp, fontFeatureSettings = "tnum"),
                    modifier = Modifier.padding(bottom = 1.dp),
                )
            }
        }
        if (progressFraction != null) {
            Box(
                modifier = Modifier
                    .padding(top = if (compactDensity) 2.dp else 4.dp)
                    .fillMaxWidth()
                    .height(if (compactDensity) 3.dp else 4.dp)
                    .clip(CircleShape)
                    .background(colors.insetBg),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                        .clip(CircleShape)
                        .background(colors.accent),
                )
            }
        }
    }
}

private data class RandomPreviewPage(
    val pageIndex: Int,
    val bitmap: ImageBitmap,
)

private fun selectRandomPreviewPages(pageCount: Int, targetCount: Int): List<Int> {
    if (pageCount <= 1 || targetCount <= 0) return emptyList()
    if (pageCount in 2..4) return (1 until pageCount).take(targetCount)
    val start = (pageCount * 0.16).roundToInt().coerceAtLeast(2)
    val end = (pageCount * 0.72).roundToInt().coerceAtMost(pageCount - 2).coerceAtLeast(start)
    if (targetCount == 1 || start == end) return listOf(start)
    val result = ArrayList<Int>(targetCount)
    for (i in 0 until targetCount) {
        val idx = (start + (i.toDouble() * (end - start).toDouble() / (targetCount - 1).toDouble()).roundToInt())
            .coerceIn(2, pageCount - 2)
        if (idx !in result) result += idx
    }
    return result
}

@Composable
private fun RandomPreviewPageThumb(
    page: RandomPreviewPage,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val scale by animateFloatAsState(
        targetValue = if (hovered) 1.04f else 1f,
        animationSpec = tween(150),
    )
    val thumbShape = RoundedCornerShape(7.dp)
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(thumbShape)
            .background(colors.insetBg)
            .border(
                1.dp,
                if (hovered) colors.accent.copy(alpha = 0.55f) else colors.cardBorder,
                thumbShape,
            )
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        Image(
            bitmap = page.bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(4.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color.Black.copy(alpha = 0.62f))
                .padding(horizontal = 4.dp, vertical = 1.dp),
        ) {
            Text(
                text = "p. ${page.pageIndex + 1}",
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComicStatsRandomCarousel(
    picks: List<Pair<String, ComicSeriesGroup>>,
    activeIndex: Int,
    primaryGenreBySeriesKey: Map<String, String>,
    isCompact: Boolean,
    isReduced: Boolean = false,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    openComicSession: (suspend (ComicLibraryItem, (Float) -> Unit) -> ComicBookSession?)? = null,
    onOpenComicAtPage: ((ComicLibraryItem, List<ComicLibraryItem>, Int) -> Unit)? = null,
    onSelectIndex: (Int) -> Unit,
    onOpenSeries: (ComicSeriesGroup) -> Unit,
) {
    val colors = Notee.colors
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 48.dp.toPx() }
    val shape = RoundedCornerShape(14.dp)
    val safeIndex = activeIndex.coerceIn(0, picks.lastIndex)
    val (_, activeSeries) = picks[safeIndex]
    val activeLead = activeSeries.leadItem
    var dragAccumulator by remember(picks.size) { mutableFloatStateOf(0f) }
    val previewCache = remember { LinkedHashMap<String, List<RandomPreviewPage>>() }
    var activePreviews by remember { mutableStateOf<List<RandomPreviewPage>>(emptyList()) }
    var isLoadingPreviews by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.cardBg)
                .border(1.dp, colors.cardBorder, shape)
                .pointerInput(picks.size, safeIndex) {
                    if (picks.size <= 1) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { dragAccumulator = 0f },
                        onHorizontalDrag = { _, dragAmount -> dragAccumulator += dragAmount },
                        onDragEnd = {
                            if (dragAccumulator <= -swipeThresholdPx) {
                                onSelectIndex((safeIndex + 1) % picks.size)
                            } else if (dragAccumulator >= swipeThresholdPx) {
                                onSelectIndex((safeIndex - 1 + picks.size) % picks.size)
                            }
                            dragAccumulator = 0f
                        },
                        onDragCancel = { dragAccumulator = 0f },
                    )
                },
        ) {
            val previewCount = when {
                isReduced -> 0
                isCompact -> 3
                maxWidth >= 1100.dp -> 4
                maxWidth >= 860.dp -> 3
                maxWidth >= 680.dp -> 2
                else -> 0
            }
            val previewThumbW = when {
                maxWidth >= 1100.dp -> 86.dp
                maxWidth >= 860.dp -> 82.dp
                else -> 78.dp
            }
            val previewThumbH = when {
                maxWidth >= 1100.dp -> 128.dp
                maxWidth >= 860.dp -> 122.dp
                else -> 116.dp
            }

            LaunchedEffect(activeLead.uniqueKey, openComicSession, previewCount) {
                if (openComicSession == null || activeLead.isOfflineUnavailable || activeLead.isOnlineOnly || previewCount <= 0) {
                    activePreviews = emptyList()
                    isLoadingPreviews = false
                    return@LaunchedEffect
                }
                val cached = previewCache[activeLead.uniqueKey]
                if (cached != null && (cached.size >= previewCount || cached.isEmpty())) {
                    activePreviews = cached.take(previewCount)
                    isLoadingPreviews = false
                    return@LaunchedEffect
                }
                activePreviews = cached?.take(previewCount) ?: emptyList()
                isLoadingPreviews = true
                val loaded = withContext(IoDispatcher) {
                    var session: ComicBookSession? = null
                    try {
                        session = runCatching { openComicSession(activeLead) {} }.getOrNull()
                        if (session == null || session.pageCount <= 1) return@withContext emptyList()
                        val indices = selectRandomPreviewPages(session.pageCount, targetCount = 4)
                        val out = ArrayList<RandomPreviewPage>(indices.size)
                        for (pageIdx in indices) {
                            val img = runCatching { session.renderPage(pageIdx, maxWidthPx = 280) }.getOrNull()
                            if (img != null) {
                                out += RandomPreviewPage(pageIndex = pageIdx, bitmap = img.picture)
                            }
                        }
                        out
                    } finally {
                        session?.let { s -> runCatching { s.close() } }
                    }
                }
                if (previewCache.size >= 6) {
                    val firstKey = previewCache.entries.firstOrNull()?.key
                    if (firstKey != null) previewCache.remove(firstKey)
                }
                previewCache[activeLead.uniqueKey] = loaded
                activePreviews = loaded.take(previewCount)
                isLoadingPreviews = false
            }

            ComicBlurredCoverBackdrop(
                item = activeLead,
                loadCover = loadCover,
                blurRadius = 24.dp,
                targetAspect = if (isCompact) 1.8f else 3.8f,
                alpha = if (colors.isDark) 0.22f else 0.16f,
                widthPx = 160,
                modifier = Modifier.matchParentSize(),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            0.0f to colors.cardBg.copy(alpha = 0.86f),
                            0.55f to colors.cardBg.copy(alpha = 0.92f),
                            1.0f to colors.cardBg.copy(alpha = 0.96f),
                        ),
                    ),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(if (isReduced) 10.dp else if (isCompact) 14.dp else 18.dp),
                verticalArrangement = Arrangement.spacedBy(if (isReduced) 6.dp else 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isReduced) 12.dp else if (isCompact) 14.dp else 20.dp),
                ) {
                    Crossfade(
                        targetState = safeIndex,
                        animationSpec = tween(200),
                        modifier = Modifier.weight(1f),
                    ) { idx ->
                        val (semKey, series) = picks[idx.coerceIn(0, picks.lastIndex)]
                        val meta = series.mergedMetadata
                        val genreId = primaryGenreBySeriesKey[semKey]
                        val genreLabel = genreId?.let(::genreLabelRes)?.let { stringResource(it) }
                        val genreAccentHex = genreId?.let { gid ->
                            com.melanoxy.noteelus.data.search.semantic.ComicTaxonomy.GENRES_BY_ID[gid]?.accentColorHex
                        }
                        val authorsPublisher = remember(meta?.writer, meta?.penciller, meta?.publisher) {
                            listOfNotNull(
                                meta?.authorsLine?.takeIf(String::isNotBlank),
                                meta?.publisher?.takeIf(String::isNotBlank),
                            ).joinToString(" · ")
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (isReduced) 12.dp else if (isCompact) 14.dp else 18.dp),
                        ) {
                            ComicCoverArtBox(
                                item = series.leadItem,
                                loadCover = loadCover,
                                widthPx = if (isReduced) 140 else if (isCompact) 220 else 280,
                                cornerRadius = if (isReduced) 6.dp else 8.dp,
                                modifier = Modifier
                                    .width(if (isReduced) 56.dp else if (isCompact) 84.dp else 112.dp)
                                    .aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(if (isReduced) 6.dp else 8.dp))
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(role = Role.Button) { onOpenSeries(series) },
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(if (isReduced) 3.dp else if (isCompact) 5.dp else 7.dp),
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(colors.insetBg)
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = series.leadItem.format.badgeLabel,
                                            color = colors.textMuted,
                                            maxLines = 1,
                                            softWrap = false,
                                            style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                        )
                                    }
                                    if (series.items.size > 1) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(colors.insetBg)
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                text = stringResource(Res.string.comic_library_series_issues, series.items.size),
                                                color = colors.textMuted,
                                                maxLines = 1,
                                                softWrap = false,
                                                style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                                            )
                                        }
                                    }
                                    if (genreLabel != null) {
                                        val dotColor = genreAccentHex?.let { Color(it) } ?: colors.accent
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(dotColor.copy(alpha = if (colors.isDark) 0.18f else 0.12f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(dotColor),
                                            )
                                            Text(
                                                text = genreLabel,
                                                color = colors.text,
                                                maxLines = 1,
                                                softWrap = false,
                                                style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                                            )
                                        }
                                    }
                                    val yearSpan = series.yearSpanLabel
                                    if (yearSpan != null) {
                                        Text(
                                            text = yearSpan,
                                            color = colors.textMuted,
                                            maxLines = 1,
                                            softWrap = false,
                                            style = NoteeStyle().copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                                            modifier = Modifier.align(Alignment.CenterVertically),
                                        )
                                    }
                                }

                                Text(
                                    text = cleanComicDisplayTitle(series.seriesName),
                                    color = colors.text,
                                    maxLines = if (isReduced) 1 else 2,
                                    overflow = TextOverflow.Ellipsis,
                                    style = NoteeStyle().copy(
                                        fontSize = if (isReduced) 14.sp else if (isCompact) 15.sp else 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        lineHeight = if (isReduced) 18.sp else if (isCompact) 19.sp else 23.sp,
                                    ),
                                )

                                if (authorsPublisher.isNotBlank()) {
                                    Text(
                                        text = authorsPublisher,
                                        color = colors.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = NoteeStyle().copy(fontSize = if (isReduced) 11.sp else 12.sp, fontWeight = FontWeight.Medium),
                                    )
                                }

                                if (!isReduced) {
                                    val summary = meta?.summary?.takeIf(String::isNotBlank)
                                    if (summary != null) {
                                        Text(
                                            text = summary,
                                            color = colors.textMuted,
                                            maxLines = if (isCompact) 2 else 3,
                                            overflow = TextOverflow.Ellipsis,
                                            style = NoteeStyle().copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                                        )
                                    }
                                    Spacer(Modifier.height(2.dp))
                                }

                                if (!isReduced) {
                                    Row(
                                        modifier = Modifier
                                            .height(32.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(colors.accent)
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .clickable(role = Role.Button) { onOpenSeries(series) }
                                            .padding(horizontal = 13.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = ComicPlayIcon,
                                            contentDescription = null,
                                            tint = colors.onAccent,
                                            modifier = Modifier.size(12.dp),
                                        )
                                        Text(
                                            text = stringResource(Res.string.comic_library_series_start),
                                            color = colors.onAccent,
                                            maxLines = 1,
                                            softWrap = false,
                                            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                        )
                                    }
                                }
                            }
                            if (isReduced) {
                                Row(
                                    modifier = Modifier
                                        .height(28.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(colors.accent)
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .clickable(role = Role.Button) { onOpenSeries(series) }
                                        .padding(horizontal = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = ComicPlayIcon,
                                        contentDescription = null,
                                        tint = colors.onAccent,
                                        modifier = Modifier.size(11.dp),
                                    )
                                    Text(
                                        text = stringResource(Res.string.comic_library_series_start),
                                        color = colors.onAccent,
                                        maxLines = 1,
                                        softWrap = false,
                                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                                    )
                                }
                            }
                        }
                    }

                    if (!isCompact && previewCount > 0 && (isLoadingPreviews || activePreviews.isNotEmpty())) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (activePreviews.isNotEmpty()) {
                                for (page in activePreviews) {
                                    RandomPreviewPageThumb(
                                        page = page,
                                        modifier = Modifier.size(width = previewThumbW, height = previewThumbH),
                                        onClick = {
                                            if (onOpenComicAtPage != null) {
                                                onOpenComicAtPage(activeLead, activeSeries.items, page.pageIndex)
                                            } else {
                                                onOpenSeries(activeSeries)
                                            }
                                        },
                                    )
                                }
                            } else {
                                repeat(previewCount) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = previewThumbW, height = previewThumbH)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(colors.insetBg.copy(alpha = 0.45f))
                                            .border(1.dp, colors.cardBorder.copy(alpha = 0.6f), RoundedCornerShape(7.dp)),
                                    )
                                }
                            }
                        }
                    }

                    if (!isReduced && !isCompact && picks.size > 1) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(128.dp)
                                .background(colors.dividerSoft),
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            for (i in picks.indices) {
                                if (i == safeIndex) continue
                                val (_, sideSeries) = picks[i]
                                Column(
                                    modifier = Modifier
                                        .width(76.dp)
                                        .alpha(0.85f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .clickable(role = Role.Button) { onSelectIndex(i) },
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    ComicCoverArtBox(
                                        item = sideSeries.leadItem,
                                        loadCover = loadCover,
                                        widthPx = 180,
                                        cornerRadius = 6.dp,
                                        showFallbackTitle = false,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(2f / 3f),
                                    )
                                    Text(
                                        text = cleanComicDisplayTitle(sideSeries.seriesName),
                                        color = colors.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                                    )
                                }
                            }
                        }
                    }
                }

                if (isCompact && previewCount > 0 && (isLoadingPreviews || activePreviews.isNotEmpty())) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (activePreviews.isNotEmpty()) {
                            for (page in activePreviews) {
                                RandomPreviewPageThumb(
                                    page = page,
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(2f / 3f),
                                    onClick = {
                                        if (onOpenComicAtPage != null) {
                                            onOpenComicAtPage(activeLead, activeSeries.items, page.pageIndex)
                                        } else {
                                            onOpenSeries(activeSeries)
                                        }
                                    },
                                )
                            }
                            repeat((previewCount - activePreviews.size).coerceAtLeast(0)) {
                                Spacer(Modifier.weight(1f))
                            }
                        } else {
                            repeat(previewCount) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(2f / 3f)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(colors.insetBg.copy(alpha = 0.45f))
                                        .border(1.dp, colors.cardBorder.copy(alpha = 0.6f), RoundedCornerShape(7.dp)),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (picks.size > 1) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (i in picks.indices) {
                    val isActive = i == safeIndex
                    val dotWidth by animateDpAsState(
                        targetValue = if (isActive) 20.dp else 6.dp,
                        animationSpec = tween(180),
                    )
                    Box(
                        modifier = Modifier
                            .size(width = dotWidth, height = 6.dp)
                            .clip(CircleShape)
                            .background(
                                if (isActive) colors.accent
                                else colors.textMuted.copy(alpha = 0.30f),
                            )
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(role = Role.Button) { onSelectIndex(i) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ComicStatsGenreCard(
    genre: ComicGenreStat,
    label: String,
    isCompact: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val density = LocalDensity.current.density
    val shape = RoundedCornerShape(14.dp)
    val accent = Color(genre.accentColorHex)
    val total = genre.totalMatchingSeriesCount.coerceAtLeast(1)
    val readFrac = (genre.readSeriesCount.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val sharePct = (genre.primaryShareFraction * 100f).roundToInt()

    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val hoverProgress by animateFloatAsState(
        targetValue = if (isHovered) 1f else 0f,
        animationSpec = tween(180),
    )

    val previews = genre.previewSeries.take(3)
    val coverWidth = if (isCompact) 50.dp else 58.dp
    val coverBorderColor = Color.White.copy(alpha = if (colors.isDark) 0.14f else 0.55f)

    Box(
        modifier = modifier
            .height(if (isCompact) 132.dp else 146.dp)
            .clip(shape)
            .background(colors.cardBg)
            .border(
                1.dp,
                if (isHovered) accent.copy(alpha = 0.55f) else colors.cardBorder,
                shape,
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        // Layer 1: ambient genre gradient wash
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            colors.cardBg,
                            accent.copy(alpha = if (colors.isDark) 0.22f else 0.13f),
                        ),
                    ),
                ),
        )

        // Layer 2: fanned 3-cover artwork collage anchored bottom-right
        if (previews.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 6.dp, bottom = 0.dp),
            ) {
                for (idx in previews.indices.reversed()) {
                    val sg = previews[idx]
                    val (tx, ty, rot, alphaVal) = when (idx) {
                        2 -> Quad(-34f - 5f * hoverProgress, 14f, -10f - 2f * hoverProgress, 0.85f)
                        1 -> Quad(-16f - 2f * hoverProgress, 8f, -3f - 1f * hoverProgress, 0.94f)
                        else -> Quad(2f + 2f * hoverProgress, 4f - 3f * hoverProgress, 4f + 1.5f * hoverProgress, 1f)
                    }
                    ComicCoverArtBox(
                        item = sg.leadItem,
                        loadCover = loadCover,
                        widthPx = 180,
                        cornerRadius = 6.dp,
                        showFallbackTitle = false,
                        modifier = Modifier
                            .graphicsLayer {
                                translationX = tx * density
                                translationY = ty * density
                                rotationZ = rot
                                alpha = alphaVal
                            }
                            .width(coverWidth)
                            .aspectRatio(2f / 3f)
                            .border(1.dp, coverBorderColor, RoundedCornerShape(6.dp)),
                    )
                }
            }
        }

        // Layer 3: left-side legibility scrim
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to colors.cardBg.copy(alpha = 0.92f),
                        0.42f to colors.cardBg.copy(alpha = 0.92f),
                        0.78f to Color.Transparent,
                        1.0f to Color.Transparent,
                    ),
                ),
        )

        // Layer 4: editorial content
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
        ) {
            if (genre.primarySeriesCount > 0) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accent.copy(alpha = if (colors.isDark) 0.24f else 0.14f))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(accent),
                    )
                    Text(
                        text = stringResource(Res.string.comic_stats_primary_share, sharePct),
                        color = accent,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
            }

            Spacer(Modifier.weight(1f))

            Column(
                modifier = Modifier.fillMaxWidth(0.68f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = label,
                    color = colors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(
                        fontSize = if (isCompact) 13.sp else 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = if (isCompact) 16.sp else 18.sp,
                    ),
                )
                Text(
                    text = stringResource(Res.string.comic_stats_series_count, genre.totalMatchingSeriesCount),
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(
                        fontSize = 11.5.sp,
                        fontFeatureSettings = "tnum",
                    ),
                )
            }
        }

        // Layer 5: subtle bottom accent strip (highlighting read fraction)
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .height(3.dp)
                .background(accent.copy(alpha = if (isHovered) 0.85f else 0.45f)),
        ) {
            if (genre.readSeriesCount > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(readFrac)
                        .background(accent),
                )
            }
        }
    }
}

private data class Quad(
    val x: Float,
    val y: Float,
    val rot: Float,
    val alpha: Float,
)

@Composable
private fun ComicStatsVisualStyleCard(
    style: ComicVisualStyleStat,
    label: String,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val shape = RoundedCornerShape(12.dp)
    val accent = Color(style.accentColorHex)

    Column(
        modifier = modifier
            .clip(shape)
            .background(colors.cardBg)
            .border(1.dp, colors.cardBorder, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(72.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            style.previewSeries.take(3).forEach { sg ->
                ComicCoverArtBox(
                    item = sg.leadItem,
                    loadCover = loadCover,
                    widthPx = 160,
                    cornerRadius = 6.dp,
                    showFallbackTitle = false,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
            repeat((3 - style.previewSeries.size).coerceAtLeast(0)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.insetBg),
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier.size(8.dp).clip(CircleShape).background(accent),
            )
            Text(
                text = label,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
            )
        }
        Text(
            text = "${stringResource(Res.string.comic_stats_series_count, style.seriesKeys.size)} · ${stringResource(Res.string.comic_stats_unread_count, style.unreadCount)}",
            color = colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = NoteeStyle().copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
        )
    }
}

@Composable
private fun ComicStatsGenreCompactRow(
    genre: ComicGenreStat,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val shape = RoundedCornerShape(10.dp)
    val accent = Color(genre.accentColorHex)
    val total = genre.totalMatchingSeriesCount.coerceAtLeast(1)
    val readFrac = (genre.readSeriesCount.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val sharePct = (genre.primaryShareFraction * 100f).roundToInt()

    Row(
        modifier = modifier
            .clip(shape)
            .background(colors.cardBg)
            .border(1.dp, colors.cardBorder, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(accent),
        )
        Text(
            text = label,
            color = colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(colors.insetBg),
        ) {
            if (genre.readSeriesCount > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(readFrac)
                        .clip(CircleShape)
                        .background(accent),
                )
            }
        }
        Text(
            text = "${genre.totalMatchingSeriesCount}",
            color = colors.textMuted,
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(fontSize = 11.5.sp, fontFeatureSettings = "tnum"),
        )
        if (genre.primarySeriesCount > 0) {
            Text(
                text = "$sharePct%",
                color = accent,
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            )
        }
    }
}

@Composable
private fun ComicStatsVisualStyleCompactRow(
    style: ComicVisualStyleStat,
    label: String,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val shape = RoundedCornerShape(10.dp)
    val accent = Color(style.accentColorHex)
    val lead = style.previewSeries.firstOrNull()

    Row(
        modifier = modifier
            .clip(shape)
            .background(colors.cardBg)
            .border(1.dp, colors.cardBorder, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (lead != null) {
            ComicCoverArtBox(
                item = lead.leadItem,
                loadCover = loadCover,
                widthPx = 96,
                cornerRadius = 4.dp,
                showFallbackTitle = false,
                showPaperBevel = false,
                modifier = Modifier.size(28.dp, 40.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(28.dp, 40.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.insetBg),
            )
        }
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(accent),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = label,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
            )
            Text(
                text = stringResource(Res.string.comic_stats_series_count, style.seriesKeys.size),
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
            )
        }
    }
}

@Composable
private fun ComicStatsUniverseCard(
    cluster: ComicUniverseCluster,
    dominantGenreLabel: String?,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    isReduced: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val shape = RoundedCornerShape(if (isReduced) 10.dp else 12.dp)

    Row(
        modifier = modifier
            .clip(shape)
            .background(colors.cardBg)
            .border(1.dp, colors.cardBorder, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = if (isReduced) 10.dp else 12.dp, vertical = if (isReduced) 8.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (isReduced) 10.dp else 12.dp),
    ) {
        if (isReduced) {
            val lead = cluster.previewSeries.firstOrNull()
            if (lead != null) {
                ComicCoverArtBox(
                    item = lead.leadItem,
                    loadCover = loadCover,
                    widthPx = 96,
                    cornerRadius = 4.dp,
                    showFallbackTitle = false,
                    showPaperBevel = false,
                    modifier = Modifier.size(28.dp, 40.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(28.dp, 40.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.insetBg),
                )
            }
        } else {
            MiniCoverStack(seriesList = cluster.previewSeries, loadCover = loadCover, width = 32.dp, height = 46.dp)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (isReduced) 1.dp else 3.dp)) {
            Text(
                text = cluster.title,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = if (isReduced) 12.5.sp else 13.sp, fontWeight = FontWeight.SemiBold),
            )
            val countLine = "${stringResource(Res.string.comic_stats_series_count, cluster.seriesKeys.size)} · ${stringResource(Res.string.comic_stats_unread_count, cluster.unreadCount)}"
            Text(
                text = if (dominantGenreLabel != null) "$dominantGenreLabel · $countLine" else countLine,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 11.sp),
            )
        }
    }
}

@Composable
private fun MiniCoverStack(
    seriesList: List<ComicSeriesGroup>,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    width: Dp = 24.dp,
    height: Dp = 36.dp,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        seriesList.take(3).forEach { sg ->
            ComicCoverArtBox(
                item = sg.leadItem,
                loadCover = loadCover,
                widthPx = 96,
                cornerRadius = 4.dp,
                showFallbackTitle = false,
                showPaperBevel = false,
                modifier = Modifier.size(width, height),
            )
        }
    }
}

@Composable
private fun ComicStatsFacetPillWrap(
    facets: List<ComicFacetStat>,
    onClickFacet: (ComicFacetStat) -> Unit,
) {
    val colors = Notee.colors
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (facet in facets) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.cardBg)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(999.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button) { onClickFacet(facet) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = facet.label,
                    color = colors.text,
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                )
                Text(
                    text = "${facet.seriesKeys.size}",
                    color = colors.textMuted,
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                )
            }
        }
    }
}

@Composable
private fun ComicStatsDecadesHistogram(
    decades: List<ComicFacetStat>,
    onClickDecade: (ComicFacetStat) -> Unit,
) {
    val colors = Notee.colors
    val maxCount = decades.maxOfOrNull { it.seriesKeys.size }?.coerceAtLeast(1) ?: 1
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.cardBg)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        for (dec in decades) {
            val frac = (dec.seriesKeys.size.toFloat() / maxCount.toFloat()).coerceIn(0.08f, 1f)
            Column(
                modifier = Modifier
                    .width(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button) { onClickDecade(dec) }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = "${dec.seriesKeys.size}",
                    color = colors.textMuted,
                    style = NoteeStyle().copy(fontSize = 10.5.sp, fontFeatureSettings = "tnum"),
                )
                Box(
                    modifier = Modifier.height(64.dp).width(24.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(frac)
                            .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                            .background(colors.accent.copy(alpha = 0.85f)),
                    )
                }
                Text(
                    text = dec.label,
                    color = colors.text,
                    style = NoteeStyle().copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                )
            }
        }
    }
}

@Composable
private fun ComicStatsAiPlaceholderCard(
    message: String,
    actionLabel: String,
    onAction: (() -> Unit)?,
) {
    val colors = Notee.colors
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardBg)
            .border(1.dp, colors.cardBorder, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = ComicSparklesIcon,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(Res.string.comic_stats_ai_missing_title),
                color = colors.text,
                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
            )
            Text(
                text = message,
                color = colors.textMuted,
                style = NoteeStyle().copy(fontSize = 12.sp),
            )
        }
        if (onAction != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.accent)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button, onClick = onAction)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text(
                    text = actionLabel,
                    color = colors.onAccent,
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                )
            }
        }
    }
}

@Composable
private fun ComicStatsDrillDownView(
    title: String,
    accentColor: Color,
    groups: List<ComicSeriesGroup>,
    isCompact: Boolean,
    displayLayout: ComicLibraryDisplayLayout = ComicLibraryDisplayLayout.GRID,
    bottomContentPadding: Dp,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onBack: () -> Unit,
    onSurpriseMe: (List<ComicSeriesGroup>) -> Unit,
    onOpenSeries: (ComicSeriesGroup) -> Unit,
    onToggleFavorite: (ComicLibraryItem, Boolean) -> Unit,
    onEditComic: (ComicLibraryItem) -> Unit,
    nestedScrollConnection: NestedScrollConnection?,
) {
    val colors = Notee.colors
    val sidePadding = if (isCompact) 16.dp else 24.dp
    var drillFilter by remember(title) { mutableStateOf(DrillFilter.ALL) }
    var drillSort by remember(title) { mutableStateOf(DrillSort.RELEVANCE) }

    val visibleGroups = remember(groups, drillFilter, drillSort) {
        val filtered = groups.filter { g ->
            val total = g.items.size
            val isRead = total > 0 && g.readCount == total
            val isReading = !isRead && (g.readingCount > 0 || g.readCount in 1 until total)
            val isUnread = !isRead && !isReading
            when (drillFilter) {
                DrillFilter.ALL -> true
                DrillFilter.UNREAD -> isUnread
                DrillFilter.READING -> isReading
                DrillFilter.FAVORITES -> g.isFavorite
                DrillFilter.READ -> isRead
            }
        }
        when (drillSort) {
            DrillSort.RELEVANCE -> filtered
            DrillSort.RECENT -> filtered.sortedByDescending { it.lastReadAt }
            DrillSort.TITLE_AZ -> filtered.sortedBy { it.seriesName.lowercase() }
            DrillSort.PROGRESS -> filtered.sortedByDescending { it.progressFraction }
        }
    }

    val unreadCount = remember(groups) { groups.count { it.readCount == 0 && it.readingCount == 0 } }
    val favGold = Color(0xFFF59E0B)
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)

    Column(modifier = Modifier.fillMaxSize()) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = sidePadding, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.insetBg)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button, onClick = onBack)
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(
                    imageVector = ActionbarIconPack.ChevronLeft,
                    contentDescription = null,
                    tint = colors.text,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = stringResource(Res.string.comic_stats_drill_back),
                    color = colors.text,
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                )
            }
            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(accentColor))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
                )
                Text(
                    text = "${stringResource(Res.string.comic_stats_series_count, groups.size)} · ${stringResource(Res.string.comic_stats_unread_count, unreadCount)}",
                    color = colors.textMuted,
                    maxLines = 1,
                    style = NoteeStyle().copy(fontSize = 11.5.sp),
                )
            }
            if (visibleGroups.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(accentColor.copy(alpha = if (colors.isDark) 0.20f else 0.13f))
                        .border(1.dp, accentColor.copy(alpha = 0.40f), RoundedCornerShape(999.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button) { onSurpriseMe(visibleGroups) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(imageVector = ComicShuffleIcon, contentDescription = null, tint = accentColor, modifier = Modifier.size(13.dp))
                    Text(
                        text = stringResource(Res.string.comic_stats_taste_surprise),
                        color = accentColor,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }

        // Quick filters + sort cycle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = sidePadding, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                LibraryFilterChip(stringResource(Res.string.comic_stats_drill_filter_all), drillFilter == DrillFilter.ALL, colors.accent) { drillFilter = DrillFilter.ALL }
                LibraryFilterChip(stringResource(Res.string.comic_stats_drill_filter_unread), drillFilter == DrillFilter.UNREAD, accentColor) { drillFilter = DrillFilter.UNREAD }
                LibraryFilterChip(stringResource(Res.string.comic_stats_drill_filter_reading), drillFilter == DrillFilter.READING, colors.accent) { drillFilter = DrillFilter.READING }
                LibraryFilterChip(stringResource(Res.string.comic_stats_drill_filter_favorites), drillFilter == DrillFilter.FAVORITES, favGold) { drillFilter = DrillFilter.FAVORITES }
                LibraryFilterChip(stringResource(Res.string.comic_stats_drill_filter_read), drillFilter == DrillFilter.READ, readGreen) { drillFilter = DrillFilter.READ }
            }
            val sortLabel = stringResource(
                when (drillSort) {
                    DrillSort.RELEVANCE -> Res.string.comic_stats_drill_sort_relevance
                    DrillSort.RECENT -> Res.string.comic_stats_drill_sort_recent
                    DrillSort.TITLE_AZ -> Res.string.comic_stats_drill_sort_title
                    DrillSort.PROGRESS -> Res.string.comic_stats_drill_sort_progress
                },
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.cardBg)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button) {
                        drillSort = when (drillSort) {
                            DrillSort.RELEVANCE -> DrillSort.RECENT
                            DrillSort.RECENT -> DrillSort.TITLE_AZ
                            DrillSort.TITLE_AZ -> DrillSort.PROGRESS
                            DrillSort.PROGRESS -> DrillSort.RELEVANCE
                        }
                    }
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(imageVector = ComicSortIcon, contentDescription = null, tint = colors.icon, modifier = Modifier.size(13.dp))
                Text(text = sortLabel, color = colors.text, maxLines = 1, softWrap = false, style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium))
            }
        }

        if (visibleGroups.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(Res.string.comic_stats_drill_empty),
                    color = colors.textMuted,
                    textAlign = TextAlign.Center,
                    style = NoteeStyle().copy(fontSize = 14.sp),
                )
            }
        } else {
            val isList = displayLayout == ComicLibraryDisplayLayout.LIST
            val cols = when {
                isList -> if (isCompact) GridCells.Fixed(1) else GridCells.Adaptive(minSize = 380.dp)
                isCompact -> GridCells.Fixed(2)
                else -> GridCells.Adaptive(minSize = 156.dp)
            }
            LazyVerticalGrid(
                columns = cols,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(if (nestedScrollConnection != null) Modifier.nestedScroll(nestedScrollConnection) else Modifier),
                contentPadding = PaddingValues(
                    start = sidePadding,
                    end = sidePadding,
                    top = 10.dp,
                    bottom = bottomContentPadding,
                ),
                horizontalArrangement = Arrangement.spacedBy(if (isList) 12.dp else if (isCompact) 14.dp else 18.dp),
                verticalArrangement = Arrangement.spacedBy(if (isList) 10.dp else if (isCompact) 18.dp else 20.dp),
            ) {
                items(visibleGroups, key = { "drill_${it.uniqueKey}" }) { group ->
                    if (isList) {
                        if (group.items.size == 1 && !group.isStandaloneBucket) {
                            val single = group.items.first()
                            ComicEditorialListCard(
                                item = single,
                                seriesGroup = null,
                                loadCover = loadCover,
                                onClick = { onOpenSeries(group) },
                                onToggleFavorite = { onToggleFavorite(single, !single.isFavorite) },
                                onEdit = { onEditComic(single) },
                            )
                        } else {
                            ComicEditorialListCard(
                                item = group.leadItem,
                                seriesGroup = group,
                                loadCover = loadCover,
                                onClick = { onOpenSeries(group) },
                                onToggleFavorite = null,
                                onEdit = null,
                            )
                        }
                    } else if (group.items.size == 1 && !group.isStandaloneBucket) {
                        val single = group.items.first()
                        ComicCoverTile(
                            item = single,
                            compact = isCompact,
                            loadCover = loadCover,
                            onOpen = { onOpenSeries(group) },
                            onToggleFavorite = { onToggleFavorite(single, !single.isFavorite) },
                        )
                    } else {
                        ComicSeriesStackTile(
                            group = group,
                            compact = isCompact,
                            loadCover = loadCover,
                            onClick = { onOpenSeries(group) },
                        )
                    }
                }
            }
        }
    }
}

private fun formatStatsByteSize(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        val gb = ((mb / 1024.0) * 10.0).roundToInt() / 10.0
        "$gb GB"
    } else {
        "${mb.roundToInt()} MB"
    }
}
