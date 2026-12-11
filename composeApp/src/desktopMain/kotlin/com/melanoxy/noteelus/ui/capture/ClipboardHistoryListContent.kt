package com.melanoxy.noteelus.ui.capture

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardEntry
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardItemKind
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ClipboardPaste
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileSymlink
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Files
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pin
import com.melanoxy.noteelus.ui.icons.actionbariconpack.PinFilled
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Search
import com.melanoxy.noteelus.ui.theme.EditorStyle
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage
import java.io.File

@Composable
internal fun ClipboardHistoryListContent(
    entries: List<ClipboardEntry>,
    query: String,
    onQueryChange: (String) -> Unit,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    isPaused: Boolean,
    linkedNoteTitle: String?,
    imageFileOf: (ClipboardEntry) -> File?,
    onPasteEntry: (ClipboardEntry, plainTextOnly: Boolean) -> Unit,
    onSendToNoteelus: (ClipboardEntry) -> Unit,
    onTogglePin: (ClipboardEntry) -> Unit,
    onDeleteEntry: (ClipboardEntry) -> Unit,
    onTogglePaused: () -> Unit,
    onClearUnpinned: () -> Unit,
    autoFocusSearch: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    LaunchedEffect(autoFocusSearch) {
        if (autoFocusSearch) runCatching { focusRequester.requestFocus() }
    }
    LaunchedEffect(selectedIndex, entries.size) {
        if (selectedIndex in entries.indices) {
            runCatching { listState.animateScrollToItem(selectedIndex) }
        }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Search & controls header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Notee.colors.insetBg)
                    .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = NoteeIconPack.Search,
                    contentDescription = null,
                    tint = Notee.colors.textFaded,
                    modifier = Modifier.size(14.dp),
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Rechercher dans le presse-papiers…",
                            style = EditorStyle().copy(fontSize = 12.sp, color = Notee.colors.textFaded),
                            maxLines = 1,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = EditorStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
                        cursorBrush = SolidColor(Notee.colors.accent),
                        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                    )
                }
            }

            SmallActionChip(
                label = if (isPaused) "Reprendre" else "Pause",
                isActive = isPaused,
                onClick = onTogglePaused,
            )
            SmallActionChip(
                label = "Vider",
                isActive = false,
                onClick = onClearUnpinned,
            )
        }

        if (!linkedNoteTitle.isNullOrBlank()) {
            Text(
                text = "Journal lié : $linkedNoteTitle",
                style = EditorStyle().copy(fontSize = SmallTextSize, color = Notee.colors.accent),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (entries.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().height(160.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (isPaused) "Historique en pause" else "Aucun élément dans l'historique",
                    style = NoteeStyle().copy(color = Notee.colors.textFaded, fontSize = 13.sp),
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(entries, key = { _, e -> e.id }) { index, entry ->
                    ClipboardEntryRow(
                        entry = entry,
                        index = index,
                        isSelected = index == selectedIndex,
                        imageFile = if (entry.kind == ClipboardItemKind.IMAGE) imageFileOf(entry) else null,
                        onClick = {
                            onSelectIndex(index)
                            onPasteEntry(entry, false)
                        },
                        onSendToNoteelus = { onSendToNoteelus(entry) },
                        onTogglePin = { onTogglePin(entry) },
                        onDelete = { onDeleteEntry(entry) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ClipboardEntryRow(
    entry: ClipboardEntry,
    index: Int,
    isSelected: Boolean,
    imageFile: File?,
    onClick: () -> Unit,
    onSendToNoteelus: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
) {
    val thumb by produceState<ImageBitmap?>(null, imageFile?.absolutePath) {
        value = if (imageFile == null) null else withContext(Dispatchers.IO) {
            runCatching { SkiaImage.makeFromEncoded(imageFile.readBytes()).toComposeImageBitmap() }.getOrNull()
        }
    }
    val shape = RoundedCornerShape(8.dp)
    val bg = if (isSelected) Notee.colors.accent.copy(alpha = 0.14f) else Notee.colors.insetBgSoft
    val border = if (isSelected) Notee.colors.accent.copy(alpha = 0.45f) else Notee.colors.borderSoft

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (thumb != null) {
            Image(
                bitmap = thumb!!,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(32.dp).clip(RoundedCornerShape(4.dp)),
            )
        } else {
            Icon(
                imageVector = when (entry.kind) {
                    ClipboardItemKind.TEXT -> ActionbarIconPack.ClipboardPaste
                    ClipboardItemKind.URL -> ActionbarIconPack.FileSymlink
                    ClipboardItemKind.IMAGE -> ActionbarIconPack.FileDescription
                    ClipboardItemKind.FILES -> ActionbarIconPack.Files
                },
                contentDescription = null,
                tint = if (entry.isPinned) Notee.colors.accent else Notee.colors.textFaded,
                modifier = Modifier.size(16.dp),
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.previewTitle,
                style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text, fontWeight = FontWeight.Medium),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                entry.sourceApp?.takeIf { it.isNotBlank() }?.let { app ->
                    Text(
                        text = app,
                        style = EditorStyle().copy(fontSize = 10.sp, color = Notee.colors.textFaded),
                        maxLines = 1,
                    )
                }
                Text(
                    text = formatRelativeAge(entry.createdAtMs),
                    style = EditorStyle().copy(fontSize = 10.sp, color = Notee.colors.textFaded),
                    maxLines = 1,
                )
            }
        }

        if (index in 0..8) {
            Text(
                text = "${index + 1}",
                style = EditorStyle().copy(fontSize = 10.sp, color = Notee.colors.textFaded),
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(Notee.colors.insetBg)
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            )
        }

        MiniRowIcon(
            icon = ActionbarIconPack.Plus,
            tint = Notee.colors.accent,
            onClick = onSendToNoteelus,
        )
        MiniRowIcon(
            icon = if (entry.isPinned) ActionbarIconPack.PinFilled else ActionbarIconPack.Pin,
            tint = if (entry.isPinned) Notee.colors.accent else Notee.colors.textFaded,
            onClick = onTogglePin,
        )
        MiniRowIcon(
            icon = ActionbarIconPack.Trash,
            tint = Notee.colors.textFaded,
            onClick = onDelete,
        )
    }
}

@Composable
private fun MiniRowIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
    }
}

@Composable
internal fun SmallActionChip(
    label: String,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (isActive) Notee.colors.accent.copy(alpha = 0.16f) else Notee.colors.insetBg)
            .border(1.dp, if (isActive) Notee.colors.accent else Notee.colors.borderSoft, shape)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            style = EditorStyle().copy(
                fontSize = 11.sp,
                color = if (isActive) Notee.colors.accent else Notee.colors.text,
            ),
        )
    }
}

private fun formatRelativeAge(createdAtMs: Long): String {
    val diffSec = ((System.currentTimeMillis() - createdAtMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60 -> "à l'instant"
        diffSec < 3600 -> "${diffSec / 60} min"
        diffSec < 86_400 -> "${diffSec / 3600} h"
        else -> "${diffSec / 86_400} j"
    }
}
