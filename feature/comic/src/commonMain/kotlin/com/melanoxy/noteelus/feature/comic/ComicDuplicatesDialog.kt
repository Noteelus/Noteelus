package com.melanoxy.noteelus.feature.comic

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.melanoxy.noteelus.core.designsystem.components.NoteeHashLoader
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_duplicates_badge_exact
import com.melanoxy.noteelus.core.resources.comic_duplicates_badge_similar
import com.melanoxy.noteelus.core.resources.comic_duplicates_cancel
import com.melanoxy.noteelus.core.resources.comic_duplicates_confirm_action
import com.melanoxy.noteelus.core.resources.comic_duplicates_delete_action
import com.melanoxy.noteelus.core.resources.comic_duplicates_deleted_ok
import com.melanoxy.noteelus.core.resources.comic_duplicates_dialog_subtitle
import com.melanoxy.noteelus.core.resources.comic_duplicates_dialog_title
import com.melanoxy.noteelus.core.resources.comic_duplicates_filter_all
import com.melanoxy.noteelus.core.resources.comic_duplicates_filter_exact
import com.melanoxy.noteelus.core.resources.comic_duplicates_filter_similar
import com.melanoxy.noteelus.core.resources.comic_duplicates_keep
import com.melanoxy.noteelus.core.resources.comic_duplicates_none
import com.melanoxy.noteelus.core.resources.comic_duplicates_readonly_hint
import com.melanoxy.noteelus.core.resources.comic_library_done
import com.melanoxy.noteelus.core.resources.comic_page_count_short
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private enum class ComicDuplicateFilter {
    ALL,
    EXACT,
    SIMILAR,
}

@Composable
internal fun ComicDuplicatesDialog(
    summary: ComicDuplicateScanSummary,
    coverPaths: Map<String, String>,
    canDelete: Boolean,
    onDeleteEntries: suspend (List<ComicExternalIndexEntry>) -> Int,
    onDismiss: () -> Unit,
) {
    val colors = Notee.colors
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf(ComicDuplicateFilter.ALL) }
    val selectedKeepByGroup = remember(summary) {
        mutableStateMapOf<String, Int>().apply {
            summary.groups.forEach { put(it.id, it.recommendedKeepIndex) }
        }
    }
    val excludedGroupIds = remember(summary) {
        mutableStateMapOf<String, Boolean>().apply {
            summary.groups.forEach { group ->
                if (group.kind == ComicDuplicateKind.SIMILAR) {
                    put(group.id, true)
                }
            }
        }
    }
    var confirmingDelete by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var lastDeletedCount by remember { mutableStateOf<Int?>(null) }

    val visibleGroups = remember(summary, filter) {
        when (filter) {
            ComicDuplicateFilter.ALL -> summary.groups
            ComicDuplicateFilter.EXACT -> summary.groups.filter { it.kind == ComicDuplicateKind.EXACT }
            ComicDuplicateFilter.SIMILAR -> summary.groups.filter { it.kind == ComicDuplicateKind.SIMILAR }
        }
    }

    val pendingTargets = remember(visibleGroups, selectedKeepByGroup.toMap(), excludedGroupIds.toMap()) {
        buildList {
            for (group in visibleGroups) {
                if (excludedGroupIds[group.id] == true) continue
                val keepIdx = (selectedKeepByGroup[group.id] ?: group.recommendedKeepIndex)
                    .coerceIn(0, (group.entries.size - 1).coerceAtLeast(0))
                group.entries.forEachIndexed { idx, entry ->
                    if (idx != keepIdx) add(entry)
                }
            }
        }
    }
    val pendingBytes = pendingTargets.sumOf { (it.sizeBytes ?: 0L).coerceAtLeast(0L) }
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(colors.dialogBg)
                .border(1.dp, colors.cardBorder, RoundedCornerShape(16.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(Res.string.comic_duplicates_dialog_title),
                    color = colors.text,
                    style = NoteeStyle().copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                )
                Text(
                    text = stringResource(
                        if (canDelete) Res.string.comic_duplicates_dialog_subtitle
                        else Res.string.comic_duplicates_readonly_hint,
                    ),
                    color = colors.textMuted,
                    style = NoteeStyle().copy(fontSize = SmallTextSize),
                )
            }

            if (summary.groups.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DuplicateFilterChip(
                        label = stringResource(Res.string.comic_duplicates_filter_all, summary.groups.size),
                        selected = filter == ComicDuplicateFilter.ALL,
                        onClick = { filter = ComicDuplicateFilter.ALL; confirmingDelete = false },
                    )
                    DuplicateFilterChip(
                        label = stringResource(Res.string.comic_duplicates_filter_exact, summary.exactGroupCount),
                        selected = filter == ComicDuplicateFilter.EXACT,
                        onClick = { filter = ComicDuplicateFilter.EXACT; confirmingDelete = false },
                    )
                    DuplicateFilterChip(
                        label = stringResource(Res.string.comic_duplicates_filter_similar, summary.similarGroupCount),
                        selected = filter == ComicDuplicateFilter.SIMILAR,
                        onClick = { filter = ComicDuplicateFilter.SIMILAR; confirmingDelete = false },
                    )
                }
            }

            val deletedCount = lastDeletedCount
            if (deletedCount != null) {
                Text(
                    text = stringResource(Res.string.comic_duplicates_deleted_ok, deletedCount),
                    color = readGreen,
                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                )
            }

            if (visibleGroups.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.insetBg)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(Res.string.comic_duplicates_none),
                        color = colors.textMuted,
                        style = NoteeStyle().copy(fontSize = 13.sp),
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(visibleGroups, key = { it.id }) { group ->
                        val included = excludedGroupIds[group.id] != true
                        val keepIdx = (selectedKeepByGroup[group.id] ?: group.recommendedKeepIndex)
                            .coerceIn(0, (group.entries.size - 1).coerceAtLeast(0))
                        val groupReclaim = group.entries.withIndex().sumOf { (idx, entry) ->
                            if (idx == keepIdx) 0L else (entry.sizeBytes ?: 0L).coerceAtLeast(0L)
                        }
                        val cardShape = RoundedCornerShape(10.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(cardShape)
                                .background(colors.cardBg)
                                .border(1.dp, colors.cardBorder, cardShape)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (canDelete) {
                                    Checkbox(
                                        checked = included,
                                        onCheckedChange = { checked ->
                                            excludedGroupIds[group.id] = !checked
                                            confirmingDelete = false
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = colors.accent,
                                            checkmarkColor = colors.onAccent,
                                        ),
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                val leadEntry = group.entries[keepIdx]
                                val coverPath = coverPaths[leadEntry.key]
                                Box(
                                    modifier = Modifier
                                        .width(34.dp)
                                        .aspectRatio(2f / 3f)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(comicPlaceholderSurface(colors.isDark))
                                        .border(1.dp, colors.cardBorder, RoundedCornerShape(4.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (coverPath != null) {
                                        AsyncImage(
                                            model = coverPath,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = ComicOpenBookIcon,
                                            contentDescription = null,
                                            tint = colors.textMuted.copy(alpha = 0.6f),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = group.title,
                                        color = colors.text,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        val isExact = group.kind == ComicDuplicateKind.EXACT
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(
                                                    if (isExact) colors.accent.copy(alpha = 0.14f)
                                                    else colors.insetBg,
                                                )
                                                .padding(horizontal = 6.dp, vertical = 1.dp),
                                        ) {
                                            Text(
                                                text = stringResource(
                                                    if (isExact) Res.string.comic_duplicates_badge_exact
                                                    else Res.string.comic_duplicates_badge_similar,
                                                ),
                                                color = if (isExact) colors.accent else colors.textMuted,
                                                style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                            )
                                        }
                                        Text(
                                            text = formatComicBytes(groupReclaim),
                                            color = colors.textMuted,
                                            style = NoteeStyle().copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
                                        )
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                group.entries.forEachIndexed { idx, entry ->
                                    val isKeeper = idx == keepIdx
                                    val rowShape = RoundedCornerShape(7.dp)
                                    val rowBg = if (isKeeper) {
                                        readGreen.copy(alpha = if (colors.isDark) 0.12f else 0.08f)
                                    } else {
                                        colors.insetBg
                                    }
                                    val rowBorder = if (isKeeper) {
                                        readGreen.copy(alpha = 0.45f)
                                    } else {
                                        colors.cardBorder
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(rowShape)
                                            .background(rowBg)
                                            .border(1.dp, rowBorder, rowShape)
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .clickable(role = Role.RadioButton) {
                                                selectedKeepByGroup[group.id] = idx
                                                confirmingDelete = false
                                            }
                                            .padding(horizontal = 9.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .border(
                                                    width = if (isKeeper) 4.5.dp else 1.5.dp,
                                                    color = if (isKeeper) readGreen else colors.textMuted.copy(alpha = 0.55f),
                                                    shape = CircleShape,
                                                ),
                                        )
                                        val parentDir = entry.relativePath.replace('\\', '/').trimStart('/').substringBeforeLast('/', missingDelimiterValue = "")
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = entry.fileName,
                                                color = if (isKeeper) colors.text else colors.textMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textDecoration = if (!isKeeper && included && canDelete) TextDecoration.LineThrough else TextDecoration.None,
                                                style = NoteeStyle().copy(
                                                    fontSize = 12.sp,
                                                    fontWeight = if (isKeeper) FontWeight.SemiBold else FontWeight.Medium,
                                                ),
                                            )
                                            if (parentDir.isNotEmpty()) {
                                                Text(
                                                    text = parentDir,
                                                    color = colors.textMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    style = NoteeStyle().copy(fontSize = 10.sp),
                                                )
                                            }
                                        }
                                        Text(
                                            text = entry.formatName.uppercase(),
                                            color = colors.textMuted,
                                            style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                        )
                                        if (entry.pageCount > 0) {
                                            Text(
                                                text = stringResource(Res.string.comic_page_count_short, entry.pageCount),
                                                color = colors.textMuted,
                                                style = NoteeStyle().copy(fontSize = 10.5.sp, fontFeatureSettings = "tnum"),
                                            )
                                        }
                                        Text(
                                            text = formatComicBytes(entry.sizeBytes ?: 0L),
                                            color = colors.textMuted,
                                            style = NoteeStyle().copy(fontSize = 10.5.sp, fontFeatureSettings = "tnum"),
                                        )
                                        if (isKeeper) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(readGreen.copy(alpha = 0.16f))
                                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                                            ) {
                                                Text(
                                                    text = stringResource(Res.string.comic_duplicates_keep),
                                                    color = readGreen,
                                                    style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (canDelete && pendingTargets.isNotEmpty()) {
                    if (confirmingDelete) {
                        Button(
                            enabled = !deleting,
                            onClick = {
                                deleting = true
                                lastDeletedCount = null
                                scope.launch {
                                    val count = runCatching { onDeleteEntries(pendingTargets) }.getOrDefault(0)
                                    lastDeletedCount = count
                                    confirmingDelete = false
                                    deleting = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.error,
                                contentColor = Color.White,
                            ),
                            shape = RoundedCornerShape(CornerShapeInSize),
                        ) {
                            if (deleting) {
                                NoteeHashLoader(
                                    size = 16.dp,
                                    accent = Color.White,
                                    shadowColor = Color.Transparent,
                                    isDark = true,
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(
                                text = stringResource(Res.string.comic_duplicates_confirm_action),
                                maxLines = 1,
                                softWrap = false,
                                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            )
                        }
                        TextButton(
                            enabled = !deleting,
                            onClick = { confirmingDelete = false },
                        ) {
                            Text(
                                text = stringResource(Res.string.comic_duplicates_cancel),
                                color = colors.textMuted,
                                style = NoteeStyle().copy(fontSize = 12.sp),
                            )
                        }
                    } else {
                        Button(
                            enabled = !deleting,
                            onClick = { confirmingDelete = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = colors.onAccent,
                            ),
                            shape = RoundedCornerShape(CornerShapeInSize),
                        ) {
                            Text(
                                text = stringResource(
                                    Res.string.comic_duplicates_delete_action,
                                    pendingTargets.size,
                                    formatComicBytes(pendingBytes),
                                ),
                                maxLines = 1,
                                softWrap = false,
                                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(enabled = !deleting, onClick = onDismiss) {
                    Text(
                        text = stringResource(Res.string.comic_library_done),
                        color = colors.text,
                        style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }
    }
}

@Composable
private fun DuplicateFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.14f) else colors.insetBg)
            .border(1.dp, if (selected) colors.accent.copy(alpha = 0.55f) else colors.cardBorder, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            color = if (selected) colors.accent else colors.textMuted,
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
        )
    }
}
