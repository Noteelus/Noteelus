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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_crop_cancel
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
import com.melanoxy.noteelus.core.resources.comic_library_mark_read
import com.melanoxy.noteelus.core.resources.comic_library_mark_unread
import com.melanoxy.noteelus.core.resources.comic_library_open_note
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
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (item.progress.isRead || item.progress.currentPage > 0) {
                            TextButton(onClick = { onToggleRead(false) }) {
                                Text(
                                    text = stringResource(Res.string.comic_library_mark_unread),
                                    color = if (item.progress.isRead) colors.accent else colors.textMuted,
                                )
                            }
                        }
                        if (!item.progress.isRead) {
                            TextButton(onClick = { onToggleRead(true) }) {
                                Text(
                                    text = stringResource(Res.string.comic_library_mark_read),
                                    color = colors.accent,
                                )
                            }
                        }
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
