package com.melanoxy.noteelus.feature.comic

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlertTriangle
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Cloud
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Folder
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FolderPlus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Menu2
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
import com.melanoxy.noteelus.core.resources.action_bar_drawer
import com.melanoxy.noteelus.core.resources.action_item_comic_library
import com.melanoxy.noteelus.core.resources.comic_crop_cancel
import com.melanoxy.noteelus.core.resources.comic_library_all_series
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
import com.melanoxy.noteelus.core.resources.comic_library_series_issues
import com.melanoxy.noteelus.core.resources.comic_library_series_progress
import com.melanoxy.noteelus.core.resources.comic_library_standalone_series
import com.melanoxy.noteelus.core.resources.comic_library_view_grid
import com.melanoxy.noteelus.core.resources.comic_library_view_series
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
import com.melanoxy.noteelus.core.resources.color_custom_confirm
import com.melanoxy.noteelus.feature.shell.actionBar.ComicLibraryEntrySign
import org.jetbrains.compose.resources.stringResource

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

/**
 * Standalone top-level "Bibliothèque" place for comics (.cbz, .cbr, .cb7, .cbt, and opted-in PDFs):
 * - Header bar with drawer button (mobile/tablet), bookshelf emblem, inline search, import & close
 * - Scrollable status filters (Tous / Favoris / En cours / Non lus / Lus) + View switch (Séries / Grille)
 * - "Continuer la lecture" top shelf
 * - Stacked series cards drilling into ordered volumes
 * - Cover grid with book spine, format badges, offline badges, favorites, reading progress bars,
 *   and inline metadata editing with French lookup (BnF, MangaDex, Wikipédia FR, Open Library)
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
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    var filter by remember { mutableStateOf(ComicLibraryFilter.ALL) }
    var viewMode by remember { mutableStateOf(ComicLibraryViewMode.SERIES) }
    var expandedSeriesName by remember { mutableStateOf<String?>(null) }
    var editingItem by remember { mutableStateOf<ComicLibraryItem?>(null) }
    var mobileSearchOpen by remember { mutableStateOf(false) }

    val standaloneLabel = stringResource(Res.string.comic_library_standalone_series)
    val filtered = remember(items, filter, searchQuery) { filterComicLibrary(items, filter, searchQuery) }
    val continueReading = remember(items) { continueReadingComics(items) }
    val seriesGroups = remember(filtered, standaloneLabel) { groupComicsIntoSeries(filtered, standaloneLabel) }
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
    val comicAccent = if (colors.isDark) Color(0xFF818CF8) else Color(0xFF4338CA)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.windowBg),
    ) {
        val isCompact = maxWidth < 680.dp
        val sidePadding = if (isCompact) 14.dp else 24.dp

        Column(modifier = Modifier.fillMaxSize()) {
            // Standalone Top Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.headerBg)
                    .padding(horizontal = if (isCompact) 10.dp else sidePadding, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isCompact) 6.dp else 10.dp),
            ) {
                if (onOpenDrawer != null && !platformIsDesktop()) {
                    NoteeIconButton(
                        icon = ActionbarIconPack.Menu2,
                        onClick = onOpenDrawer,
                        tooltip = Res.string.action_bar_drawer,
                        size = 36.dp,
                        iconSize = 20.dp,
                        tint = colors.icon,
                    )
                }

                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(libraryAccent.copy(alpha = if (colors.isDark) 0.18f else 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = ComicLibraryEntrySign,
                        contentDescription = null,
                        tint = libraryAccent,
                        modifier = Modifier.size(18.dp),
                    )
                }

                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.action_item_comic_library),
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = NoteeStyle().copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (allCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(colors.insetBg)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(999.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "$allCount",
                                color = colors.textMuted,
                                maxLines = 1,
                                softWrap = false,
                                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                            )
                        }
                    }
                }

                if (isCompact) {
                    val searchHint = stringResource(Res.string.comic_library_search_hint)
                    val searchActive = mobileSearchOpen || searchQuery.isNotEmpty()
                    Box(
                        modifier = if (searchActive) {
                            Modifier.background(colors.accent.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                        } else Modifier,
                    ) {
                        NoteeIconButton(
                            icon = NoteeIconPack.Search,
                            onClick = {
                                if (searchActive) {
                                    mobileSearchOpen = false
                                    onSearchQueryChange("")
                                } else {
                                    mobileSearchOpen = true
                                }
                            },
                            size = 36.dp,
                            iconSize = 18.dp,
                            tint = if (searchActive) colors.accent else colors.icon,
                            modifier = Modifier.semantics { contentDescription = searchHint },
                        )
                    }
                    if (onManageSources != null) {
                        NoteeIconButton(
                            icon = ActionbarIconPack.Folder,
                            onClick = onManageSources,
                            tooltip = Res.string.comic_sources_button,
                            size = 36.dp,
                            iconSize = 18.dp,
                            tint = colors.icon,
                        )
                    }
                    if (onImportComics != null) {
                        NoteeIconButton(
                            icon = ActionbarIconPack.Plus,
                            onClick = onImportComics,
                            tooltip = Res.string.comic_library_import,
                            size = 36.dp,
                            iconSize = 19.dp,
                            tint = colors.icon,
                        )
                    }
                } else {
                    ComicLibrarySearchField(
                        query = searchQuery,
                        onQueryChange = onSearchQueryChange,
                        modifier = Modifier.widthIn(max = 260.dp).fillMaxWidth(),
                    )
                    if (onManageSources != null) {
                        val sourcesShape = RoundedCornerShape(CornerShapeInSize)
                        Row(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(sourcesShape)
                                .background(colors.insetBg)
                                .border(1.dp, colors.cardBorder, sourcesShape)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(role = Role.Button, onClick = onManageSources)
                                .padding(horizontal = 11.dp),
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
                        val importShape = RoundedCornerShape(CornerShapeInSize)
                        Row(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(importShape)
                                .background(colors.accent)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(role = Role.Button, onClick = onImportComics)
                                .padding(horizontal = 12.dp),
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
                }

                if (onClose != null) {
                    NoteeIconButton(
                        icon = NoteeIconPack.X,
                        onClick = onClose,
                        tooltip = Res.string.comic_library_close_a11y,
                        size = 36.dp,
                        iconSize = 18.dp,
                        tint = colors.icon,
                    )
                }
            }

            // Mobile expandable search field row
            if (isCompact && (mobileSearchOpen || searchQuery.isNotEmpty())) {
                ComicLibrarySearchField(
                    query = searchQuery,
                    onQueryChange = onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.headerBg)
                        .padding(start = sidePadding, end = sidePadding, bottom = 10.dp),
                )
            }

            HorizontalDivider(color = colors.dividerSoft)

            if (indexingProgress != null) {
                val (done, total) = indexingProgress
                val frac = if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.headerBg)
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

            // Responsive filter chips + Séries/Grille toggle bar
            val segShape = RoundedCornerShape(8.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = sidePadding, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LibraryFilterChip(
                        label = "${stringResource(Res.string.comic_library_filter_all)} ($allCount)",
                        active = filter == ComicLibraryFilter.ALL,
                        accent = comicAccent,
                        onClick = { filter = ComicLibraryFilter.ALL; expandedSeriesName = null },
                    )
                    LibraryFilterChip(
                        label = stringResource(Res.string.comic_library_filter_favorites, favoritesCount),
                        active = filter == ComicLibraryFilter.FAVORITES,
                        accent = Color(0xFFF59E0B),
                        onClick = { filter = ComicLibraryFilter.FAVORITES; expandedSeriesName = null },
                    )
                    LibraryFilterChip(
                        label = "${stringResource(Res.string.comic_library_filter_reading)} ($readingCount)",
                        active = filter == ComicLibraryFilter.READING,
                        accent = comicAccent,
                        onClick = { filter = ComicLibraryFilter.READING; expandedSeriesName = null },
                    )
                    LibraryFilterChip(
                        label = "${stringResource(Res.string.comic_library_filter_unread)} ($unreadCount)",
                        active = filter == ComicLibraryFilter.UNREAD,
                        accent = comicAccent,
                        onClick = { filter = ComicLibraryFilter.UNREAD; expandedSeriesName = null },
                    )
                    LibraryFilterChip(
                        label = "${stringResource(Res.string.comic_library_filter_read)} ($readCount)",
                        active = filter == ComicLibraryFilter.READ,
                        accent = comicAccent,
                        onClick = { filter = ComicLibraryFilter.READ; expandedSeriesName = null },
                    )
                }

                Spacer(Modifier.width(8.dp))

                // Séries / Grille segmented switch
                Row(
                    modifier = Modifier
                        .clip(segShape)
                        .background(colors.insetBg)
                        .border(1.dp, colors.cardBorder, segShape)
                        .padding(2.dp),
                ) {
                    ViewTogglePill(
                        label = stringResource(Res.string.comic_library_view_series),
                        active = viewMode == ComicLibraryViewMode.SERIES,
                        onClick = { viewMode = ComicLibraryViewMode.SERIES; expandedSeriesName = null },
                    )
                    ViewTogglePill(
                        label = stringResource(Res.string.comic_library_view_grid),
                        active = viewMode == ComicLibraryViewMode.GRID,
                        onClick = { viewMode = ComicLibraryViewMode.GRID; expandedSeriesName = null },
                    )
                }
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
                                    expandedSeriesName = null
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
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = if (isCompact) 138.dp else 164.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(start = sidePadding, end = sidePadding, top = 8.dp, bottom = 28.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                // "Continuer la lecture" top shelf
                if (continueReading.isNotEmpty() && filter == ComicLibraryFilter.ALL && searchQuery.isBlank() && activeSeriesGroup == null) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "continue_reading_shelf") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                        loadCover = loadCover,
                                        onClick = { handleOpenComic(comic, orderedPlaylistForComic(comic, items)) },
                                    )
                                }
                            }
                            HorizontalDivider(color = colors.dividerSoft, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }

                // Back header when inside an expanded Series
                if (activeSeriesGroup != null) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "series_back_header") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.insetBg)
                                    .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(role = Role.Button) { expandedSeriesName = null }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = ActionbarIconPack.ArrowLeft,
                                    contentDescription = null,
                                    tint = colors.icon,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = stringResource(Res.string.comic_library_all_series),
                                    color = colors.text,
                                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                )
                            }
                            Text(
                                text = "${activeSeriesGroup.seriesName} (${activeSeriesGroup.items.size})",
                                color = colors.text,
                                style = NoteeStyle().copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                            )
                        }
                    }

                    items(activeSeriesGroup.items, key = { "issue_${it.storedName}" }) { comic ->
                        ComicCoverTile(
                            item = comic,
                            loadCover = loadCover,
                            onOpen = { handleOpenComic(comic, activeSeriesGroup.items) },
                            onToggleFavorite = { onToggleFavorite(comic, !comic.isFavorite) },
                            onEdit = { editingItem = comic },
                        )
                    }
                } else if (viewMode == ComicLibraryViewMode.SERIES) {
                    items(seriesGroups, key = { "series_${it.seriesName}" }) { group ->
                        if (group.items.size == 1 && !group.isStandaloneBucket) {
                            val single = group.items.first()
                            ComicCoverTile(
                                item = single,
                                loadCover = loadCover,
                                onOpen = { handleOpenComic(single, listOf(single)) },
                                onToggleFavorite = { onToggleFavorite(single, !single.isFavorite) },
                                onEdit = { editingItem = single },
                            )
                        } else {
                            ComicSeriesStackTile(
                                group = group,
                                loadCover = loadCover,
                                onClick = { expandedSeriesName = group.seriesName },
                            )
                        }
                    }
                } else {
                    items(filtered, key = { "grid_${it.storedName}" }) { comic ->
                        ComicCoverTile(
                            item = comic,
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
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val shape = RoundedCornerShape(CornerShapeInSize)
    val hint = stringResource(Res.string.comic_library_search_hint)
    val clearDesc = stringResource(Res.string.a11y_gallery_clear_search)
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(shape)
            .background(colors.insetBg)
            .border(1.dp, colors.dividerSoft, shape)
            .padding(start = 10.dp, end = 6.dp),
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
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .width(248.dp)
            .clip(shape)
            .background(colors.insetBg)
            .border(1.dp, colors.cardBorder, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ComicCoverArtBox(
            item = item,
            loadCover = loadCover,
            widthPx = 140,
            modifier = Modifier.width(48.dp).aspectRatio(0.72f),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = item.effectiveTitle,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            )
            if (item.progress.pageCount > 0) {
                Text(
                    text = stringResource(
                        Res.string.comic_progress_page,
                        (item.progress.currentPage + 1).coerceAtMost(item.progress.pageCount),
                        item.progress.pageCount,
                    ),
                    color = colors.textMuted,
                    style = NoteeStyle().copy(fontSize = 11.sp),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.cardBorder),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(item.progress.progressFraction)
                        .background(colors.accent),
                )
            }
        }
    }
}

@Composable
private fun ComicSeriesStackTile(
    group: ComicSeriesGroup,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    val lead = group.leadItem
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(modifier = Modifier.fillMaxWidth().aspectRatio(0.72f).padding(top = 6.dp, end = 6.dp)) {
            // Subtle rotated back-cards to evoke a physical stack of comic issues
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset(x = 6.dp, y = (-5).dp)
                    .rotate(2.2f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (colors.isDark) Color(0xFF313542) else Color(0xFFD5DAE5))
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp)),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset(x = 3.dp, y = (-2.5).dp)
                    .rotate(1.1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (colors.isDark) Color(0xFF3A3F4E) else Color(0xFFE3E7F0))
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp)),
            )
            Box(modifier = Modifier.fillMaxSize()) {
                ComicCoverArtBox(
                    item = lead,
                    loadCover = loadCover,
                    widthPx = 300,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.accent)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.comic_library_series_issues, group.items.size),
                        color = colors.onAccent,
                        style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = group.seriesName,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
            )
            Text(
                text = stringResource(Res.string.comic_library_series_progress, group.readCount, group.items.size),
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 11.sp),
            )
        }
    }
}

@Composable
private fun ComicCoverTile(
    item: ComicLibraryItem,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onEdit: () -> Unit,
) {
    val colors = Notee.colors
    val readGreen = if (colors.isDark) Color(0xFF55C484) else Color(0xFF1E7E4B)
    val favGold = Color(0xFFF59E0B)
    val editDesc = stringResource(Res.string.comic_library_edit_metadata)
    val favDesc = stringResource(
        if (item.isFavorite) Res.string.comic_library_favorite_remove else Res.string.comic_library_favorite_add,
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(role = Role.Button, onClick = onOpen),
        ) {
            ComicCoverArtBox(
                item = item,
                loadCover = loadCover,
                widthPx = 300,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (item.isOfflineUnavailable) 0.55f else 1f),
            )
            // Top-left format badge
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                Text(
                    text = if (item.format == ComicFormat.PDF) "PDF · BD" else item.format.badgeLabel,
                    color = Color.White,
                    style = NoteeStyle().copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                )
            }
            // Top-right badges (Manga RTL / External Folder / Cloud Online-Only)
            Row(
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (item.effectiveManga) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xD9DC2626))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    ) {
                        Text("D→G", color = Color.White, style = NoteeStyle().copy(fontSize = 9.sp, fontWeight = FontWeight.Bold))
                    }
                }
                if (item.isExternal) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    ) {
                        Icon(
                            imageVector = ActionbarIconPack.Folder,
                            contentDescription = null,
                            tint = Color(0xFFFBBF24),
                            modifier = Modifier.size(11.dp),
                        )
                    }
                }
                if (item.isOnlineOnly) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 4.dp, vertical = 2.dp),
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
            // Offline badge when external volume is temporarily unplugged/inaccessible
            if (item.isOfflineUnavailable) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 6.dp, end = 6.dp, bottom = 8.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xE678350F))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = ActionbarIconPack.AlertTriangle,
                        contentDescription = null,
                        tint = Color(0xFFFDE68A),
                        modifier = Modifier.size(11.dp),
                    )
                    Text(
                        text = stringResource(Res.string.comic_library_offline_badge),
                        color = Color(0xFFFEF3C7),
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
            }
            // Bottom progress strip
            val frac = item.progress.progressFraction
            if (frac > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(Color.Black.copy(alpha = 0.55f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(frac)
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
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                val issuePrefix = item.effectiveIssueNumber?.let { "#$it · " }.orEmpty()
                Text(
                    text = "$issuePrefix${item.effectiveTitle}",
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                )
                val statusSub = when {
                    item.progress.isRead -> stringResource(Res.string.comic_read_badge)
                    item.progress.currentPage > 0 && item.progress.pageCount > 0 -> stringResource(
                        Res.string.comic_progress_page,
                        (item.progress.currentPage + 1).coerceAtMost(item.progress.pageCount),
                        item.progress.pageCount,
                    )
                    else -> item.originLabel
                }
                Text(
                    text = statusSub,
                    color = if (item.progress.isRead) readGreen else colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 11.sp),
                )
            }
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = favDesc }
                    .clickable(role = Role.Button, onClick = onToggleFavorite),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (item.isFavorite) ComicStarFilledIcon else ComicStarIcon,
                    contentDescription = null,
                    tint = if (item.isFavorite) favGold else colors.textMuted,
                    modifier = Modifier.size(14.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = editDesc }
                    .clickable(role = Role.Button, onClick = onEdit),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = ActionbarIconPack.Pencil,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

@Composable
private fun ComicCoverArtBox(
    item: ComicLibraryItem,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    widthPx: Int,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val shape = RoundedCornerShape(8.dp)
    var renderedCover by remember(item.storedName, item.path, item.coverPosterPath) { mutableStateOf<ComicPageImage?>(null) }
    LaunchedEffect(item.storedName, item.path, item.coverPosterPath) {
        if (item.coverPosterPath == null && item.path.isNotEmpty()) {
            renderedCover = loadCover(item, widthPx)
        }
    }

    Box(
        modifier = modifier
            .shadow(if (colors.isDark) 5.dp else 3.dp, shape)
            .clip(shape)
            .background(if (colors.isDark) Color(0xFF1F222C) else Color(0xFF282D3A))
            .border(1.dp, colors.cardBorder, shape),
        contentAlignment = Alignment.Center,
    ) {
        when {
            item.coverPosterPath != null -> {
                AsyncImage(
                    model = item.coverPosterPath,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            renderedCover != null -> {
                Image(
                    bitmap = renderedCover!!.picture,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            else -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(10.dp),
                ) {
                    Icon(
                        imageVector = ComicBookIcon,
                        contentDescription = null,
                        tint = Color(0xFF818CF8),
                        modifier = Modifier.size(28.dp),
                    )
                    Text(
                        text = item.effectiveTitle,
                        color = Color.White.copy(alpha = 0.8f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                    )
                }
            }
        }
        // Subtle left comic book spine sheen
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .width(6.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.36f),
                            Color.White.copy(alpha = 0.16f),
                            Color.Transparent,
                        )
                    )
                )
        )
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
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (active) accent.copy(alpha = if (colors.isDark) 0.22f else 0.12f) else colors.insetBg)
            .border(1.dp, if (active) accent.copy(alpha = 0.48f) else colors.cardBorder, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            color = if (active) accent else colors.textMuted,
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium),
        )
    }
}

@Composable
private fun ViewTogglePill(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) colors.cardBg else Color.Transparent)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            color = if (active) colors.text else colors.textMuted,
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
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
