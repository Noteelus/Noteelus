package com.melanoxy.noteelus.feature.comic

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.melanoxy.noteelus.core.designsystem.components.NoteeHashLoader
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSegmented
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSwitch
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Cloud
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.Search
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.platform.CONTENT_FINGERPRINT_KEY_PREFIX
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_crop_cancel
import com.melanoxy.noteelus.core.resources.comic_drive_available_label
import com.melanoxy.noteelus.core.resources.comic_drive_cancel_request
import com.melanoxy.noteelus.core.resources.comic_drive_field_label
import com.melanoxy.noteelus.core.resources.comic_drive_request_action
import com.melanoxy.noteelus.core.resources.comic_drive_stage_action
import com.melanoxy.noteelus.core.resources.comic_drive_uploading_label
import com.melanoxy.noteelus.core.resources.comic_drive_waiting_disk
import com.melanoxy.noteelus.core.resources.comic_hidden_hide_comic
import com.melanoxy.noteelus.core.resources.comic_hidden_inherited_hint
import com.melanoxy.noteelus.core.resources.comic_library_edit_metadata
import com.melanoxy.noteelus.core.resources.comic_library_edit_metadata_hint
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
import com.melanoxy.noteelus.core.resources.comic_library_filter_read
import com.melanoxy.noteelus.core.resources.comic_library_filter_reading
import com.melanoxy.noteelus.core.resources.comic_library_filter_unread
import com.melanoxy.noteelus.core.resources.comic_library_open_note
import com.melanoxy.noteelus.core.resources.comic_library_sort_progress
import com.melanoxy.noteelus.core.resources.comic_lookup_apply_hint
import com.melanoxy.noteelus.core.resources.comic_lookup_no_results
import com.melanoxy.noteelus.core.resources.comic_lookup_query_hint
import com.melanoxy.noteelus.core.resources.comic_lookup_search_button
import com.melanoxy.noteelus.core.resources.comic_lookup_searching
import com.melanoxy.noteelus.core.resources.comic_lookup_section_title
import com.melanoxy.noteelus.core.resources.comic_remove_from_library
import com.melanoxy.noteelus.core.resources.color_custom_confirm
import kotlinx.coroutines.launch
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
    val readStatusChange: Boolean? = null,
)

@Composable
internal fun ComicMetadataEditDialog(
    item: ComicLibraryItem,
    onLookupMetadata: (suspend (query: String, seriesHint: String?, issueHint: String?) -> List<ComicMetadataCandidate>)?,
    onDismiss: () -> Unit,
    onSave: (ComicMetadataEditPayload) -> Unit,
    onToggleRead: (Boolean) -> Unit,
    onRemovePdf: (() -> Unit)?,
    onOpenNote: (() -> Unit)?,
    isDriveSignedIn: Boolean = false,
    onRequestDriveBacking: ((Boolean) -> Unit)? = null,
    isDirectlyHidden: Boolean = false,
    isHiddenInherited: Boolean = false,
    onToggleHidden: ((Boolean) -> Unit)? = null,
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
    val initialReadStatus = item.readStatus
    var selectedReadStatus by remember(item) { mutableStateOf(initialReadStatus) }
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)

    var lookupQuery by remember(item) { mutableStateOf(buildComicLookupQuery(item)) }
    var lookupLoading by remember { mutableStateOf(false) }
    var lookupDone by remember { mutableStateOf(false) }
    var lookupResults by remember { mutableStateOf<List<ComicMetadataCandidate>>(emptyList()) }
    var lookupFocused by remember { mutableStateOf(false) }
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

    val closeDesc = stringResource(Res.string.comic_crop_cancel)
    val favGold = Color(0xFFF59E0B)

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.dialogBg)
                .border(1.dp, colors.cardBorder, RoundedCornerShape(16.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Pinned Header with cover thumbnail and close button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(60.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.insetBg)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!item.coverPosterPath.isNullOrBlank()) {
                        AsyncImage(
                            model = item.coverPosterPath,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(width = 42.dp, height = 60.dp),
                        )
                    } else {
                        Icon(
                            imageVector = ComicOpenBookIcon,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.comic_library_edit_metadata),
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = NoteeStyle().copy(fontSize = 15.5.sp, fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = stringResource(Res.string.comic_library_edit_metadata_hint),
                        color = colors.textMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = NoteeStyle().copy(fontSize = 11.5.sp, lineHeight = 15.sp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics { contentDescription = closeDesc }
                        .clickable(role = Role.Button, onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = NoteeIconPack.X,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }

            // Scrollable Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (onLookupMetadata != null) {
                    val boxShape = RoundedCornerShape(12.dp)
                    val searchShape = RoundedCornerShape(9.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(boxShape)
                            .background(colors.insetBg)
                            .border(1.dp, colors.cardBorder, boxShape)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.comic_lookup_section_title),
                            color = colors.textMuted,
                            style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(searchShape)
                                    .background(colors.cardBg)
                                    .border(
                                        width = 1.dp,
                                        color = if (lookupFocused) colors.accent else colors.cardBorder,
                                        shape = searchShape,
                                    )
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Icon(
                                    imageVector = NoteeIconPack.Search,
                                    contentDescription = null,
                                    tint = if (lookupFocused) colors.accent else colors.textMuted,
                                    modifier = Modifier.size(14.dp),
                                )
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (lookupQuery.isEmpty()) {
                                        Text(
                                            text = stringResource(Res.string.comic_lookup_query_hint),
                                            color = colors.textHint,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = NoteeStyle().copy(fontSize = 12.5.sp),
                                        )
                                    }
                                    BasicTextField(
                                        value = lookupQuery,
                                        onValueChange = { lookupQuery = it },
                                        singleLine = true,
                                        textStyle = NoteeStyle().copy(color = colors.text, fontSize = 12.5.sp),
                                        cursorBrush = SolidColor(colors.accent),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onFocusChanged { lookupFocused = it.isFocused }
                                            .onPreviewKeyEvent { event ->
                                                if (event.type == KeyEventType.KeyDown &&
                                                    (event.key == Key.Enter || event.key == Key.NumPadEnter)
                                                ) {
                                                    runLookup()
                                                    true
                                                } else {
                                                    false
                                                }
                                            },
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .height(36.dp)
                                    .clip(searchShape)
                                    .background(
                                        if (!lookupLoading && lookupQuery.isNotBlank()) colors.accent
                                        else colors.accent.copy(alpha = 0.45f),
                                    )
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(
                                        enabled = !lookupLoading && lookupQuery.isNotBlank(),
                                        role = Role.Button,
                                        onClick = runLookup,
                                    )
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(Res.string.comic_lookup_search_button),
                                    color = colors.onAccent,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }

                        if (lookupLoading) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                NoteeHashLoader(size = 18.dp)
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

                // Row 1: Title
                ComicMetaField(
                    label = stringResource(Res.string.comic_library_field_title),
                    value = titleText,
                    onValueChange = { titleText = it },
                    modifier = Modifier.fillMaxWidth(),
                )

                // Row 2: Series + Issue
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ComicMetaField(
                        label = stringResource(Res.string.comic_library_field_series),
                        value = seriesText,
                        onValueChange = { seriesText = it },
                        modifier = Modifier.weight(2.4f),
                    )
                    ComicMetaField(
                        label = stringResource(Res.string.comic_library_field_issue),
                        value = issueText,
                        onValueChange = { issueText = it },
                        modifier = Modifier.weight(0.9f),
                    )
                }

                // Row 3: Writer + Penciller
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ComicMetaField(
                        label = stringResource(Res.string.comic_library_field_writer),
                        value = writerText,
                        onValueChange = { writerText = it },
                        modifier = Modifier.weight(1f),
                    )
                    ComicMetaField(
                        label = stringResource(Res.string.comic_library_field_penciller),
                        value = pencillerText,
                        onValueChange = { pencillerText = it },
                        modifier = Modifier.weight(1f),
                    )
                }

                // Row 4: Publisher + Year + Genre
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ComicMetaField(
                        label = stringResource(Res.string.comic_library_field_publisher),
                        value = publisherText,
                        onValueChange = { publisherText = it },
                        modifier = Modifier.weight(1.5f),
                    )
                    ComicMetaField(
                        label = stringResource(Res.string.comic_library_field_year),
                        value = yearText,
                        onValueChange = { input -> yearText = input.filter { it.isDigit() }.take(4) },
                        modifier = Modifier.weight(0.75f),
                    )
                    ComicMetaField(
                        label = stringResource(Res.string.comic_library_field_genre),
                        value = genreText,
                        onValueChange = { genreText = it },
                        modifier = Modifier.weight(1.25f),
                    )
                }

                // Row 5: Summary (multiline)
                ComicMetaField(
                    label = stringResource(Res.string.comic_library_field_summary),
                    value = summaryText,
                    onValueChange = { summaryText = it },
                    singleLine = false,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Row 6: Grouped native controls (Reading status segmented + Favorite & Manga switches)
                val groupShape = RoundedCornerShape(12.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp)
                        .clip(groupShape)
                        .background(colors.insetBg)
                        .border(1.dp, colors.cardBorder, groupShape)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    val unreadLabel = stringResource(Res.string.comic_library_filter_unread)
                    val readingLabel = stringResource(Res.string.comic_library_filter_reading)
                    val readLabel = stringResource(Res.string.comic_library_filter_read)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(Res.string.comic_library_sort_progress),
                            color = colors.text,
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                        )
                        if (initialReadStatus == ComicReadStatus.READING) {
                            val opts = listOf(unreadLabel, readingLabel, readLabel)
                            val dots = listOf(colors.textMuted, colors.accent, readGreen)
                            val selIdx = when (selectedReadStatus) {
                                ComicReadStatus.UNREAD -> 0
                                ComicReadStatus.READING -> 1
                                ComicReadStatus.READ -> 2
                            }
                            SettingsSegmented(
                                options = opts,
                                selectedIndex = selIdx,
                                dots = dots,
                                fillsWidth = false,
                                onSelect = { idx ->
                                    selectedReadStatus = when (idx) {
                                        0 -> ComicReadStatus.UNREAD
                                        1 -> ComicReadStatus.READING
                                        else -> ComicReadStatus.READ
                                    }
                                },
                            )
                        } else {
                            val opts = listOf(unreadLabel, readLabel)
                            val dots = listOf(colors.textMuted, readGreen)
                            val selIdx = if (selectedReadStatus == ComicReadStatus.READ) 1 else 0
                            SettingsSegmented(
                                options = opts,
                                selectedIndex = selIdx,
                                dots = dots,
                                fillsWidth = false,
                                onSelect = { idx ->
                                    selectedReadStatus = if (idx == 1) ComicReadStatus.READ else ComicReadStatus.UNREAD
                                },
                            )
                        }
                    }

                    HorizontalDivider(color = colors.dividerSoft)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .toggleable(
                                value = favoriteChecked,
                                role = Role.Switch,
                                onValueChange = { favoriteChecked = it },
                            )
                            .pointerHoverIcon(PointerIcon.Hand)
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = ComicStarFilledIcon,
                            contentDescription = null,
                            tint = if (favoriteChecked) favGold else colors.textMuted,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(Res.string.comic_library_field_favorite),
                            color = colors.text,
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                            modifier = Modifier.weight(1f),
                        )
                        SettingsSwitch(checked = favoriteChecked)
                    }

                    HorizontalDivider(color = colors.dividerSoft)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .toggleable(
                                value = mangaChecked,
                                role = Role.Switch,
                                onValueChange = { mangaChecked = it },
                            )
                            .pointerHoverIcon(PointerIcon.Hand)
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.comic_library_field_manga),
                            color = colors.text,
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                            modifier = Modifier.weight(1f),
                        )
                        SettingsSwitch(checked = mangaChecked)
                    }

                    if (onToggleHidden != null) {
                        HorizontalDivider(color = colors.dividerSoft)
                        val effectivelyHidden = isDirectlyHidden || isHiddenInherited
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .let { base ->
                                    if (isHiddenInherited) base
                                    else base.toggleable(
                                        value = isDirectlyHidden,
                                        role = Role.Switch,
                                        onValueChange = { onToggleHidden(it) },
                                    ).pointerHoverIcon(PointerIcon.Hand)
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = ComicEyeOffIcon,
                                contentDescription = null,
                                tint = if (effectivelyHidden) colors.accent else colors.textMuted,
                                modifier = Modifier.size(14.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(Res.string.comic_hidden_hide_comic),
                                    color = colors.text,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                                )
                                if (isHiddenInherited) {
                                    Text(
                                        text = stringResource(Res.string.comic_hidden_inherited_hint),
                                        color = colors.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = NoteeStyle().copy(fontSize = 11.sp),
                                    )
                                }
                            }
                            SettingsSwitch(checked = effectivelyHidden)
                        }
                    }

                    if (isDriveSignedIn && onRequestDriveBacking != null && item.isExternal && item.storedName.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX)) {
                        HorizontalDivider(color = colors.dividerSoft)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = ActionbarIconPack.Cloud,
                                contentDescription = null,
                                tint = when (item.driveBackingState) {
                                    ComicDriveBackingState.AVAILABLE -> readGreen
                                    ComicDriveBackingState.REQUESTED, ComicDriveBackingState.UPLOADING -> colors.accent
                                    ComicDriveBackingState.NONE -> colors.textMuted
                                },
                                modifier = Modifier.size(15.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(Res.string.comic_drive_field_label),
                                    color = colors.text,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                                )
                                val subLabel = when (item.driveBackingState) {
                                    ComicDriveBackingState.AVAILABLE -> stringResource(Res.string.comic_drive_available_label)
                                    ComicDriveBackingState.REQUESTED -> stringResource(Res.string.comic_drive_waiting_disk)
                                    ComicDriveBackingState.UPLOADING -> stringResource(Res.string.comic_drive_uploading_label)
                                    ComicDriveBackingState.NONE -> null
                                }
                                if (subLabel != null) {
                                    Text(
                                        text = subLabel,
                                        color = if (item.driveBackingState == ComicDriveBackingState.AVAILABLE) readGreen else colors.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = NoteeStyle().copy(fontSize = 11.sp),
                                    )
                                }
                            }
                            when (item.driveBackingState) {
                                ComicDriveBackingState.NONE -> {
                                    TextButton(onClick = { onRequestDriveBacking(true) }) {
                                        Text(
                                            text = stringResource(
                                                if (item.isOfflineUnavailable) Res.string.comic_drive_request_action
                                                else Res.string.comic_drive_stage_action,
                                            ),
                                            color = colors.accent,
                                            maxLines = 1,
                                            softWrap = false,
                                            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                        )
                                    }
                                }
                                ComicDriveBackingState.REQUESTED, ComicDriveBackingState.UPLOADING -> {
                                    TextButton(onClick = { onRequestDriveBacking(false) }) {
                                        Text(
                                            text = stringResource(Res.string.comic_drive_cancel_request),
                                            color = colors.error,
                                            maxLines = 1,
                                            softWrap = false,
                                            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                        )
                                    }
                                }
                                ComicDriveBackingState.AVAILABLE -> Unit
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.dividerSoft)

            // Pinned Footer: subtle utility actions left, Cancel + OK right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onOpenNote != null) {
                        TextButton(onClick = onOpenNote) {
                            Text(
                                text = stringResource(Res.string.comic_library_open_note),
                                color = colors.textMuted,
                                maxLines = 1,
                                softWrap = false,
                                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                            )
                        }
                    }
                    if (onRemovePdf != null) {
                        TextButton(onClick = onRemovePdf) {
                            Text(
                                text = stringResource(Res.string.comic_remove_from_library),
                                color = colors.error,
                                maxLines = 1,
                                softWrap = false,
                                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = stringResource(Res.string.comic_crop_cancel),
                            color = colors.textMuted,
                            style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Button(
                        onClick = {
                            val readChange = when {
                                selectedReadStatus == initialReadStatus -> null
                                selectedReadStatus == ComicReadStatus.READ -> true
                                selectedReadStatus == ComicReadStatus.UNREAD -> false
                                else -> null
                            }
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
                                    readStatusChange = readChange,
                                ),
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                        shape = RoundedCornerShape(CornerShapeInSize),
                        modifier = Modifier.height(34.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.color_custom_confirm),
                            style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ComicMetaField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
) {
    val colors = Notee.colors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(9.dp)
    val bg = if (focused) colors.cardBg else colors.insetBg
    val borderColor = if (focused) colors.accent else colors.cardBorder

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            color = colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (singleLine) Modifier.height(36.dp)
                    else Modifier.heightIn(min = 72.dp, max = 128.dp),
                )
                .clip(shape)
                .background(bg)
                .border(1.dp, borderColor, shape)
                .padding(horizontal = 10.dp, vertical = if (singleLine) 0.dp else 8.dp),
            contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
        ) {
            if (value.isEmpty()) {
                Text(
                    text = label,
                    color = colors.textHint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 12.5.sp),
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                maxLines = if (singleLine) 1 else 6,
                textStyle = NoteeStyle().copy(
                    color = colors.text,
                    fontSize = 12.5.sp,
                    lineHeight = if (singleLine) 16.sp else 17.sp,
                ),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused },
            )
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
        ComicLookupProvider.APPLE_BOOKS -> Color(0xFFBE185D)
        ComicLookupProvider.MANGADEX -> Color(0xFFC2410C)
        ComicLookupProvider.WIKIPEDIA -> Color(0xFF374151)
        ComicLookupProvider.WIKIPEDIA_FR -> Color(0xFF374151)
        ComicLookupProvider.WIKIPEDIA_EN -> Color(0xFF4B5563)
        ComicLookupProvider.GOOGLE_BOOKS -> Color(0xFF0F766E)
        ComicLookupProvider.JIKAN -> Color(0xFF7C3AED)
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
