package com.melanoxy.noteelus.feature.comic

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.melanoxy.noteelus.core.designsystem.components.NoteeHashLoader
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowMoveDown
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowMoveUp
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.Search
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_reading_order_action_add
import com.melanoxy.noteelus.core.resources.comic_reading_order_action_cancel
import com.melanoxy.noteelus.core.resources.comic_reading_order_action_delete
import com.melanoxy.noteelus.core.resources.comic_reading_order_action_delete_confirm
import com.melanoxy.noteelus.core.resources.comic_reading_order_action_move_down
import com.melanoxy.noteelus.core.resources.comic_reading_order_action_move_up
import com.melanoxy.noteelus.core.resources.comic_reading_order_action_remove
import com.melanoxy.noteelus.core.resources.comic_reading_order_action_save
import com.melanoxy.noteelus.core.resources.comic_reading_order_add_missing_heading
import com.melanoxy.noteelus.core.resources.comic_reading_order_field_series
import com.melanoxy.noteelus.core.resources.comic_reading_order_field_title
import com.melanoxy.noteelus.core.resources.comic_reading_order_field_tome
import com.melanoxy.noteelus.core.resources.comic_reading_order_field_year
import com.melanoxy.noteelus.core.resources.comic_reading_order_import_action
import com.melanoxy.noteelus.core.resources.comic_reading_order_import_empty
import com.melanoxy.noteelus.core.resources.comic_reading_order_import_preview
import com.melanoxy.noteelus.core.resources.comic_reading_order_import_sync_read
import com.melanoxy.noteelus.core.resources.comic_reading_order_include_missing
import com.melanoxy.noteelus.core.resources.comic_reading_order_missing_badge
import com.melanoxy.noteelus.core.resources.comic_reading_order_name_label
import com.melanoxy.noteelus.core.resources.comic_reading_order_name_placeholder
import com.melanoxy.noteelus.core.resources.comic_reading_order_owned_badge
import com.melanoxy.noteelus.core.resources.comic_reading_order_series_count_tomes
import com.melanoxy.noteelus.core.resources.comic_reading_order_series_filter_hint
import com.melanoxy.noteelus.core.resources.comic_reading_order_sort_date
import com.melanoxy.noteelus.core.resources.comic_reading_order_sort_label
import com.melanoxy.noteelus.core.resources.comic_reading_order_sort_manual
import com.melanoxy.noteelus.core.resources.comic_reading_order_sort_series
import com.melanoxy.noteelus.core.resources.comic_reading_order_studio_create_title
import com.melanoxy.noteelus.core.resources.comic_reading_order_studio_edit_title
import com.melanoxy.noteelus.core.resources.comic_reading_order_studio_tab_import
import com.melanoxy.noteelus.core.resources.comic_reading_order_studio_tab_library
import com.melanoxy.noteelus.core.resources.comic_reading_order_studio_tab_organize
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderDto
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderEntryDto
import org.jetbrains.compose.resources.stringResource
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

internal enum class ReadingOrderStudioTab {
    LIBRARY,
    ORGANIZE,
    IMPORT,
}

@OptIn(ExperimentalUuidApi::class)
@Composable
internal fun ComicReadingOrderStudioDialog(
    initialOrder: ComicReadingOrderDto?,
    initialTab: ReadingOrderStudioTab = ReadingOrderStudioTab.LIBRARY,
    isExistingSavedOrder: Boolean,
    allSeriesGroups: List<ComicSeriesGroup>,
    allLibraryItems: List<ComicLibraryItem>,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    loadNoteTableCandidates: (suspend () -> List<NoteTableCandidate>)?,
    onSave: (ComicReadingOrderDto) -> Unit,
    onDelete: ((String) -> Unit)?,
    onDismiss: () -> Unit,
) {
    val colors = Notee.colors
    var activeTab by remember { mutableStateOf(initialTab) }
    var orderTitle by remember { mutableStateOf(initialOrder?.title.orEmpty()) }
    var sortRule by remember { mutableStateOf(initialOrder?.sortRule ?: ComicReadingOrderDto.SORT_RULE_DATE) }
    var includeMissing by remember { mutableStateOf(initialOrder?.includeMissing ?: true) }
    var sourceNoteUuid by remember { mutableStateOf(initialOrder?.sourceNoteUuid) }
    var syncNoteRead by remember { mutableStateOf(initialOrder?.syncNoteRead ?: false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val workingEntries = remember {
        mutableStateListOf<ComicReadingOrderEntryDto>().apply {
            if (initialOrder != null) addAll(initialOrder.entries.sortedBy { it.manualOrder })
        }
    }

    val initialSelectedKeys = remember(initialOrder, allSeriesGroups) {
        if (initialOrder == null) return@remember emptySet<String>()
        val matchedKeys = initialOrder.entries.mapNotNull { it.comicKey }.toSet()
        allSeriesGroups
            .filter { sg -> sg.items.any { it.storedName in matchedKeys } }
            .map { it.uniqueKey }
            .toSet()
    }
    var selectedSeriesKeys by remember { mutableStateOf(initialSelectedKeys) }
    var seriesFilter by remember { mutableStateOf("") }

    // Manual missing tome form state
    var missingSeries by remember { mutableStateOf("") }
    var missingTome by remember { mutableStateOf("") }
    var missingTitle by remember { mutableStateOf("") }
    var missingYear by remember { mutableStateOf("") }

    // Note import tab state
    var noteTablesLoading by remember { mutableStateOf(false) }
    var noteTablesLoaded by remember { mutableStateOf(false) }
    var noteTables by remember { mutableStateOf<List<NoteTableCandidate>>(emptyList()) }
    var selectedTable by remember { mutableStateOf<NoteTableCandidate?>(null) }

    LaunchedEffect(activeTab) {
        if (activeTab == ReadingOrderStudioTab.IMPORT && !noteTablesLoaded && loadNoteTableCandidates != null) {
            noteTablesLoading = true
            noteTables = runCatching { loadNoteTableCandidates() }.getOrDefault(emptyList())
            noteTablesLoaded = true
            noteTablesLoading = false
        }
    }

    val rebuildEntriesFromSelectedSeries: (Set<String>) -> Unit = { keys ->
        val groups = allSeriesGroups.filter { it.uniqueKey in keys }
        val preservedMissing = workingEntries.filter { entry ->
            entry.comicKey == null ||
                allLibraryItems.none { it.storedName == entry.comicKey }
        }
        val rebuilt = buildReadingOrderFromSeriesGroups(
            id = initialOrder?.id ?: "ro_${Uuid.random()}",
            title = orderTitle,
            groups = groups,
            sortRule = sortRule,
            includeMissing = includeMissing,
            preservedMissing = preservedMissing,
            sourceNoteUuid = sourceNoteUuid,
            syncNoteRead = syncNoteRead,
        )
        workingEntries.clear()
        workingEntries.addAll(rebuilt.entries)
        if (orderTitle.isBlank() && groups.size == 1) {
            orderTitle = cleanComicDisplayTitle(groups.first().seriesName)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val dialogShape = RoundedCornerShape(16.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 780.dp)
                .heightIn(min = 420.dp, max = 680.dp)
                .clip(dialogShape)
                .background(if (colors.isDark) colors.menuBg else colors.cardBg)
                .border(1.dp, colors.cardBorder, dialogShape),
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = ComicReadingOrderIcon,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(
                            if (isExistingSavedOrder) Res.string.comic_reading_order_studio_edit_title
                            else Res.string.comic_reading_order_studio_create_title,
                        ),
                        color = colors.text,
                        style = NoteeStyle().copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                    )
                }
                val closeDesc = stringResource(Res.string.comic_reading_order_action_cancel)
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics { contentDescription = closeDesc }
                        .clickable(role = Role.Button, onClick = onDismiss),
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

            // Segmented Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.insetBg)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                val tabs = buildList {
                    add(ReadingOrderStudioTab.LIBRARY to Res.string.comic_reading_order_studio_tab_library)
                    add(ReadingOrderStudioTab.ORGANIZE to Res.string.comic_reading_order_studio_tab_organize)
                    if (loadNoteTableCandidates != null) {
                        add(ReadingOrderStudioTab.IMPORT to Res.string.comic_reading_order_studio_tab_import)
                    }
                }
                for ((tab, labelRes) in tabs) {
                    val active = activeTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (active) (if (colors.isDark) colors.cardBg else Color.White) else Color.Transparent)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(role = Role.Tab) { activeTab = tab }
                            .padding(vertical = 7.dp, horizontal = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(labelRes),
                            color = if (active) colors.text else colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = NoteeStyle().copy(
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.dividerSoft),
            )

            // Tab Body
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when (activeTab) {
                    ReadingOrderStudioTab.LIBRARY -> {
                        val filteredSeries = remember(allSeriesGroups, seriesFilter) {
                            val q = normalizeComicSearchText(seriesFilter)
                            if (q.isEmpty()) allSeriesGroups
                            else allSeriesGroups.filter {
                                normalizeComicSearchText(cleanComicDisplayTitle(it.seriesName)).contains(q)
                            }
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            // Title field
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(
                                    text = stringResource(Res.string.comic_reading_order_name_label),
                                    color = colors.textMuted,
                                    style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                )
                                StudioTextField(
                                    value = orderTitle,
                                    onValueChange = { orderTitle = it },
                                    placeholder = stringResource(Res.string.comic_reading_order_name_placeholder),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            // Sort rule + Missing toggle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Text(
                                        text = stringResource(Res.string.comic_reading_order_sort_label),
                                        color = colors.textMuted,
                                        style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                    )
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(colors.insetBg)
                                            .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                                            .padding(2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        val sortOptions = listOf(
                                            ComicReadingOrderDto.SORT_RULE_DATE to Res.string.comic_reading_order_sort_date,
                                            ComicReadingOrderDto.SORT_RULE_SERIES to Res.string.comic_reading_order_sort_series,
                                            ComicReadingOrderDto.SORT_RULE_MANUAL to Res.string.comic_reading_order_sort_manual,
                                        )
                                        for ((code, labelRes) in sortOptions) {
                                            val active = sortRule == code
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(
                                                        if (active) (if (colors.isDark) colors.cardBg else Color.White)
                                                        else Color.Transparent,
                                                    )
                                                    .pointerHoverIcon(PointerIcon.Hand)
                                                    .clickable(role = Role.Button) { sortRule = code }
                                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                            ) {
                                                Text(
                                                    text = stringResource(labelRes),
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
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = stringResource(Res.string.comic_reading_order_include_missing),
                                        color = colors.text,
                                        maxLines = 1,
                                        softWrap = false,
                                        style = NoteeStyle().copy(fontSize = 11.5.sp),
                                    )
                                    Switch(
                                        checked = includeMissing,
                                        onCheckedChange = { includeMissing = it },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = colors.onAccent,
                                            checkedTrackColor = colors.accent,
                                        ),
                                    )
                                }
                            }

                            // Series search input
                            StudioTextField(
                                value = seriesFilter,
                                onValueChange = { seriesFilter = it },
                                placeholder = stringResource(Res.string.comic_reading_order_series_filter_hint),
                                leadingSearch = true,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            // Cover-bleed series selection list
                            LazyColumn(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(vertical = 2.dp),
                            ) {
                                items(filteredSeries, key = { it.uniqueKey }) { sg ->
                                    val selected = sg.uniqueKey in selectedSeriesKeys
                                    val rowShape = RoundedCornerShape(10.dp)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .clip(rowShape)
                                            .background(
                                                if (selected) colors.accent.copy(alpha = if (colors.isDark) 0.14f else 0.08f)
                                                else colors.insetBg,
                                            )
                                            .border(
                                                1.dp,
                                                if (selected) colors.accent.copy(alpha = 0.70f) else colors.cardBorder,
                                                rowShape,
                                            )
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .clickable(role = Role.Checkbox) {
                                                val next = if (selected) selectedSeriesKeys - sg.uniqueKey
                                                else selectedSeriesKeys + sg.uniqueKey
                                                selectedSeriesKeys = next
                                                rebuildEntriesFromSelectedSeries(next)
                                            },
                                    ) {
                                        // Subtle right cover bleed faded into row bg
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.CenterEnd)
                                                .width(120.dp)
                                                .fillMaxHeight()
                                                .alpha(if (selected) 0.42f else 0.24f),
                                        ) {
                                            ComicCoverArtBox(
                                                item = sg.leadItem,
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
                                                            0f to (if (colors.isDark) colors.menuBg else colors.cardBg),
                                                            0.85f to Color.Transparent,
                                                        ),
                                                    ),
                                            )
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(if (selected) colors.accent else Color.Transparent)
                                                    .border(
                                                        1.5.dp,
                                                        if (selected) colors.accent else colors.textMuted,
                                                        RoundedCornerShape(5.dp),
                                                    ),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (selected) {
                                                    Icon(
                                                        imageVector = ComicCheckIcon,
                                                        contentDescription = null,
                                                        tint = colors.onAccent,
                                                        modifier = Modifier.size(12.dp),
                                                    )
                                                }
                                            }
                                            Text(
                                                text = cleanComicDisplayTitle(sg.seriesName),
                                                color = colors.text,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                text = stringResource(
                                                    Res.string.comic_reading_order_series_count_tomes,
                                                    sg.items.size,
                                                ),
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

                    ReadingOrderStudioTab.ORGANIZE -> {
                        val upDesc = stringResource(Res.string.comic_reading_order_action_move_up)
                        val downDesc = stringResource(Res.string.comic_reading_order_action_move_down)
                        val removeDesc = stringResource(Res.string.comic_reading_order_action_remove)
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            LazyColumn(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                itemsIndexed(workingEntries, key = { _, e -> e.uid }) { idx, entry ->
                                    val isOwned = entry.comicKey != null &&
                                        allLibraryItems.any { it.storedName == entry.comicKey }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(colors.insetBg)
                                            .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = "#${idx + 1}",
                                            color = colors.textMuted,
                                            style = NoteeStyle().copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFeatureSettings = "tnum",
                                            ),
                                            modifier = Modifier.width(34.dp),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = entry.title,
                                                color = colors.text,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                                            )
                                            val metaParts = buildList {
                                                add(entry.seriesName)
                                                if (entry.tomeNumber.isNotBlank()) add("T.${entry.tomeNumber}")
                                                if (entry.releaseDateIso.isNotBlank()) {
                                                    add(formatReadingOrderDateShort(entry.releaseDateIso))
                                                }
                                            }
                                            Text(
                                                text = metaParts.joinToString(" · "),
                                                color = colors.textMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = NoteeStyle().copy(fontSize = 11.sp),
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(
                                                    if (isOwned) colors.text.copy(alpha = 0.08f)
                                                    else Color.Transparent,
                                                )
                                                .border(
                                                    1.dp,
                                                    if (isOwned) Color.Transparent else colors.textMuted.copy(alpha = 0.45f),
                                                    RoundedCornerShape(5.dp),
                                                )
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                text = stringResource(
                                                    if (isOwned) Res.string.comic_reading_order_owned_badge
                                                    else Res.string.comic_reading_order_missing_badge,
                                                ),
                                                color = colors.textMuted,
                                                maxLines = 1,
                                                softWrap = false,
                                                style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .alpha(if (idx > 0) 1f else 0.3f)
                                                .pointerHoverIcon(if (idx > 0) PointerIcon.Hand else PointerIcon.Default)
                                                .semantics { contentDescription = upDesc }
                                                .clickable(enabled = idx > 0, role = Role.Button) {
                                                    val moved = workingEntries.removeAt(idx)
                                                    workingEntries.add(idx - 1, moved)
                                                    sortRule = ComicReadingOrderDto.SORT_RULE_MANUAL
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(ActionbarIconPack.ArrowMoveUp, null, tint = colors.icon, modifier = Modifier.size(13.dp))
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .alpha(if (idx < workingEntries.lastIndex) 1f else 0.3f)
                                                .pointerHoverIcon(if (idx < workingEntries.lastIndex) PointerIcon.Hand else PointerIcon.Default)
                                                .semantics { contentDescription = downDesc }
                                                .clickable(enabled = idx < workingEntries.lastIndex, role = Role.Button) {
                                                    val moved = workingEntries.removeAt(idx)
                                                    workingEntries.add(idx + 1, moved)
                                                    sortRule = ComicReadingOrderDto.SORT_RULE_MANUAL
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(ActionbarIconPack.ArrowMoveDown, null, tint = colors.icon, modifier = Modifier.size(13.dp))
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .pointerHoverIcon(PointerIcon.Hand)
                                                .semantics { contentDescription = removeDesc }
                                                .clickable(role = Role.Button) {
                                                    workingEntries.removeAt(idx)
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(NoteeIconPack.X, null, tint = colors.textMuted, modifier = Modifier.size(13.dp))
                                        }
                                    }
                                }
                            }

                            // Add missing/upcoming tome form
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.insetBg)
                                    .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(Res.string.comic_reading_order_add_missing_heading),
                                    color = colors.textMuted,
                                    style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    StudioTextField(
                                        value = missingSeries,
                                        onValueChange = { missingSeries = it },
                                        placeholder = stringResource(Res.string.comic_reading_order_field_series),
                                        modifier = Modifier.weight(1.2f),
                                    )
                                    StudioTextField(
                                        value = missingTome,
                                        onValueChange = { missingTome = it },
                                        placeholder = stringResource(Res.string.comic_reading_order_field_tome),
                                        modifier = Modifier.width(64.dp),
                                    )
                                    StudioTextField(
                                        value = missingTitle,
                                        onValueChange = { missingTitle = it },
                                        placeholder = stringResource(Res.string.comic_reading_order_field_title),
                                        modifier = Modifier.weight(1.5f),
                                    )
                                    StudioTextField(
                                        value = missingYear,
                                        onValueChange = { missingYear = it },
                                        placeholder = stringResource(Res.string.comic_reading_order_field_year),
                                        modifier = Modifier.width(72.dp),
                                    )
                                    val canAdd = missingSeries.isNotBlank() || missingTitle.isNotBlank()
                                    Box(
                                        modifier = Modifier
                                            .height(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (canAdd) colors.accent else colors.textMuted.copy(alpha = 0.25f))
                                            .pointerHoverIcon(if (canAdd) PointerIcon.Hand else PointerIcon.Default)
                                            .clickable(enabled = canAdd, role = Role.Button) {
                                                val seriesVal = missingSeries.trim().ifBlank { orderTitle.ifBlank { "?" } }
                                                val tomeVal = missingTome.trim()
                                                val titleVal = missingTitle.trim().ifBlank {
                                                    if (tomeVal.isNotEmpty()) "$seriesVal T.$tomeVal" else seriesVal
                                                }
                                                val matched = findLibraryItemForReadingOrderEntry(
                                                    seriesName = seriesVal,
                                                    tomeNumber = tomeVal,
                                                    title = titleVal,
                                                    libraryItems = allLibraryItems,
                                                )
                                                workingEntries += ComicReadingOrderEntryDto(
                                                    uid = "m_${Uuid.random()}",
                                                    comicKey = matched?.storedName,
                                                    seriesName = seriesVal,
                                                    tomeNumber = tomeVal,
                                                    title = titleVal,
                                                    releaseDateIso = missingYear.trim(),
                                                    manualOrder = workingEntries.size,
                                                )
                                                missingTome = ""
                                                missingTitle = ""
                                                missingYear = ""
                                            }
                                            .padding(horizontal = 10.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(ActionbarIconPack.Plus, null, tint = colors.onAccent, modifier = Modifier.size(13.dp))
                                            Text(
                                                text = stringResource(Res.string.comic_reading_order_action_add),
                                                color = colors.onAccent,
                                                maxLines = 1,
                                                softWrap = false,
                                                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    ReadingOrderStudioTab.IMPORT -> {
                        val preview = remember(selectedTable, allLibraryItems, syncNoteRead) {
                            selectedTable?.let { tbl ->
                                parseReadingOrderTable(tbl, allLibraryItems, includeReadStatus = syncNoteRead)
                            }
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            when {
                                noteTablesLoading -> {
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        NoteeHashLoader(size = 56.dp)
                                    }
                                }
                                noteTables.isEmpty() -> {
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        Text(
                                            text = stringResource(Res.string.comic_reading_order_import_empty),
                                            color = colors.textMuted,
                                            style = NoteeStyle().copy(fontSize = 13.sp),
                                        )
                                    }
                                }
                                else -> {
                                    LazyColumn(
                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        items(noteTables, key = { "${it.noteUuid}|${it.tableTitle.orEmpty()}|${it.rowCount}" }) { candidate ->
                                            val isSelected = selectedTable == candidate
                                            val rowShape = RoundedCornerShape(10.dp)
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(rowShape)
                                                    .background(
                                                        if (isSelected) colors.accent.copy(alpha = if (colors.isDark) 0.14f else 0.08f)
                                                        else colors.insetBg,
                                                    )
                                                    .border(
                                                        1.dp,
                                                        if (isSelected) colors.accent else colors.cardBorder,
                                                        rowShape,
                                                    )
                                                    .pointerHoverIcon(PointerIcon.Hand)
                                                    .clickable(role = Role.RadioButton) { selectedTable = candidate }
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = candidate.noteTitle.ifBlank { candidate.tableTitle.orEmpty() },
                                                    color = colors.text,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                                )
                                                val sub = listOfNotNull(
                                                    candidate.tableTitle?.takeIf { it.isNotBlank() },
                                                    stringResource(Res.string.comic_reading_order_series_count_tomes, candidate.rowCount),
                                                ).joinToString(" · ")
                                                Text(
                                                    text = sub,
                                                    color = colors.textMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    style = NoteeStyle().copy(fontSize = 11.5.sp),
                                                )
                                            }
                                        }
                                    }

                                    if (preview != null && selectedTable != null) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(colors.insetBg)
                                                .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                                                .padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = stringResource(
                                                    Res.string.comic_reading_order_import_preview,
                                                    preview.entries.size,
                                                    preview.matchedOwnedCount,
                                                    preview.missingCount,
                                                ),
                                                color = colors.text,
                                                style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Switch(
                                                        checked = syncNoteRead,
                                                        onCheckedChange = { syncNoteRead = it },
                                                        colors = SwitchDefaults.colors(
                                                            checkedThumbColor = colors.onAccent,
                                                            checkedTrackColor = colors.accent,
                                                        ),
                                                    )
                                                    Text(
                                                        text = stringResource(Res.string.comic_reading_order_import_sync_read),
                                                        color = colors.text,
                                                        style = NoteeStyle().copy(fontSize = 12.sp),
                                                    )
                                                }
                                                Button(
                                                    onClick = {
                                                        val tbl = selectedTable ?: return@Button
                                                        val fresh = parseReadingOrderTable(tbl, allLibraryItems, includeReadStatus = syncNoteRead)
                                                        if (orderTitle.isBlank()) orderTitle = fresh.suggestedTitle
                                                        sourceNoteUuid = tbl.noteUuid
                                                        sortRule = ComicReadingOrderDto.SORT_RULE_MANUAL
                                                        workingEntries.clear()
                                                        workingEntries.addAll(fresh.entries)
                                                        val matchedKeys = fresh.entries.mapNotNull { it.comicKey }.toSet()
                                                        selectedSeriesKeys = allSeriesGroups
                                                            .filter { sg -> sg.items.any { it.storedName in matchedKeys } }
                                                            .map { it.uniqueKey }
                                                            .toSet()
                                                        activeTab = ReadingOrderStudioTab.ORGANIZE
                                                    },
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = colors.accent,
                                                        contentColor = colors.onAccent,
                                                    ),
                                                    shape = RoundedCornerShape(8.dp),
                                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                                ) {
                                                    Text(
                                                        text = stringResource(Res.string.comic_reading_order_import_action),
                                                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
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

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.dividerSoft),
            )

            // Footer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (isExistingSavedOrder && initialOrder != null && onDelete != null) {
                    Text(
                        text = stringResource(
                            if (confirmDelete) Res.string.comic_reading_order_action_delete_confirm
                            else Res.string.comic_reading_order_action_delete,
                        ),
                        color = if (confirmDelete) Color(0xFFDC2626) else colors.textMuted,
                        style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(role = Role.Button) {
                                if (confirmDelete) {
                                    onDelete(initialOrder.id)
                                    onDismiss()
                                } else {
                                    confirmDelete = true
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = stringResource(Res.string.comic_reading_order_action_cancel),
                    color = colors.textMuted,
                    style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button, onClick = onDismiss)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
                val canSave = workingEntries.isNotEmpty()
                Button(
                    enabled = canSave,
                    onClick = {
                        val id = if (isExistingSavedOrder && initialOrder != null && !initialOrder.id.startsWith("adhoc|")) {
                            initialOrder.id
                        } else {
                            "ro_${Uuid.random()}"
                        }
                        val renumbered = workingEntries.mapIndexed { i, e -> e.copy(manualOrder = i) }
                        val saved = ComicReadingOrderDto(
                            id = id,
                            title = orderTitle.trim().ifBlank {
                                renumbered.firstOrNull()?.seriesName ?: "Reading Order"
                            },
                            sortRule = sortRule,
                            includeMissing = includeMissing,
                            sourceNoteUuid = sourceNoteUuid,
                            syncNoteRead = syncNoteRead,
                            entries = renumbered,
                        )
                        onSave(saved)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                    ),
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.comic_reading_order_action_save),
                        style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Bold),
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    leadingSearch: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = modifier
            .height(34.dp)
            .clip(shape)
            .background(colors.insetBg)
            .border(1.dp, colors.cardBorder, shape)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (leadingSearch) {
            Icon(
                imageVector = NoteeIconPack.Search,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(13.dp),
            )
        }
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 12.sp),
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = NoteeStyle().copy(color = colors.text, fontSize = 12.sp),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
