package com.melanoxy.noteelus.ui.capture

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardEntry
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardItemKind
import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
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
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.semantic_badge_text
import org.jetbrains.compose.resources.stringResource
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
    onCopyEntry: (ClipboardEntry, plainTextOnly: Boolean) -> Unit,
    onInsertAtCursor: (ClipboardEntry, plainTextOnly: Boolean) -> Unit,
    onTogglePin: (ClipboardEntry) -> Unit,
    onDeleteEntry: (ClipboardEntry) -> Unit,
    onTogglePaused: () -> Unit,
    onClearUnpinned: () -> Unit,
    autoFocusSearch: Boolean = true,
    compact: Boolean = false,
    semanticEntryIds: Set<String> = emptySet(),
    shortcutHint: String? = null,
    onHoverEnter: (ClipboardEntry) -> Unit = {},
    onHoverExit: (String) -> Unit = {},
    onHoverRowCenterY: (Int) -> Unit = {},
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

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
    ) {
        if (compact) {
            CompactClipboardSearchBar(
                query = query,
                onQueryChange = onQueryChange,
                shortcutHint = shortcutHint,
                focusRequester = focusRequester,
            )
        } else {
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
                                style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textFaded),
                                maxLines = 1,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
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
                    style = NoteeStyle().copy(fontSize = SmallTextSize, color = Notee.colors.accent),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (entries.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().then(if (compact) Modifier.weight(1f) else Modifier.height(160.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (isPaused) "Historique en pause" else "Aucun élément dans l'historique",
                    style = NoteeStyle().copy(
                        color = if (compact) Notee.colors.textMuted else Notee.colors.textFaded,
                        fontSize = if (compact) 12.sp else 13.sp,
                    ),
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f, fill = compact),
                verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp),
            ) {
                itemsIndexed(entries, key = { _, e -> e.id }) { index, entry ->
                    val imgFile = if (entry.kind == ClipboardItemKind.IMAGE) imageFileOf(entry) else null
                    val isSemantic = entry.id in semanticEntryIds
                    if (compact) {
                        CompactClipboardEntryRow(
                            entry = entry,
                            index = index,
                            isSelected = index == selectedIndex,
                            isSemanticOnly = isSemantic,
                            imageFile = imgFile,
                            onHoverEnter = { onHoverEnter(entry) },
                            onHoverExit = { onHoverExit(entry.id) },
                            onHoverRowCenterY = onHoverRowCenterY,
                            onClick = {
                                onSelectIndex(index)
                                onCopyEntry(entry, false)
                            },
                            onInsertAtCursor = { onInsertAtCursor(entry, false) },
                            onTogglePin = { onTogglePin(entry) },
                            onDelete = { onDeleteEntry(entry) },
                        )
                    } else {
                        ClipboardEntryRow(
                            entry = entry,
                            index = index,
                            isSelected = index == selectedIndex,
                            isSemanticOnly = isSemantic,
                            imageFile = imgFile,
                            onHoverEnter = { onHoverEnter(entry) },
                            onHoverExit = { onHoverExit(entry.id) },
                            onHoverRowCenterY = onHoverRowCenterY,
                            onClick = {
                                onSelectIndex(index)
                                onCopyEntry(entry, false)
                            },
                            onInsertAtCursor = { onInsertAtCursor(entry, false) },
                            onTogglePin = { onTogglePin(entry) },
                            onDelete = { onDeleteEntry(entry) },
                        )
                    }
                }
            }
        }

        if (compact) {
            CompactClipboardFooter(
                entryCount = entries.size,
                isPaused = isPaused,
                linkedNoteTitle = linkedNoteTitle,
                onTogglePaused = onTogglePaused,
                onClearUnpinned = onClearUnpinned,
            )
        }
    }
}

@Composable
private fun CompactClipboardSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    shortcutHint: String?,
    focusRequester: FocusRequester,
) {
    val bg = if (Notee.colors.isDark) {
        Notee.colors.windowBg.copy(alpha = 0.7f)
    } else {
        Notee.colors.windowBg.copy(alpha = 0.9f)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = NoteeIconPack.Search,
            contentDescription = null,
            tint = Notee.colors.textHint,
            modifier = Modifier.size(13.dp),
        )
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = "Rechercher…",
                    style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textHint),
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
                cursorBrush = SolidColor(Notee.colors.accent),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            )
        }
        if (!shortcutHint.isNullOrBlank()) {
            Text(
                text = shortcutHint,
                style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textHint),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CompactClipboardEntryRow(
    entry: ClipboardEntry,
    index: Int,
    isSelected: Boolean,
    isSemanticOnly: Boolean,
    imageFile: File?,
    onHoverEnter: () -> Unit,
    onHoverExit: () -> Unit,
    onHoverRowCenterY: (Int) -> Unit,
    onClick: () -> Unit,
    onInsertAtCursor: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
) {
    val density = LocalDensity.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var rowCenterYDp by remember(entry.id) { mutableIntStateOf(0) }
    LaunchedEffect(hovered, entry.id) {
        if (hovered) {
            if (rowCenterYDp > 0) onHoverRowCenterY(rowCenterYDp)
            onHoverEnter()
        } else {
            onHoverExit()
        }
    }
    DisposableEffect(entry.id) {
        onDispose { onHoverExit() }
    }
    val thumb by produceState<ImageBitmap?>(null, imageFile?.absolutePath) {
        value = if (imageFile == null) null else withContext(Dispatchers.IO) {
            runCatching { SkiaImage.makeFromEncoded(imageFile.readBytes()).toComposeImageBitmap() }.getOrNull()
        }
    }
    val metaLine = remember(entry.sourceApp, entry.createdAtMs) {
        listOfNotNull(
            entry.sourceApp?.takeIf { it.isNotBlank() },
            formatRelativeAge(entry.createdAtMs),
        ).joinToString(" · ")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                rowCenterYDp = ((coords.positionInWindow().y + coords.size.height / 2f) / density.density).roundToInt()
            }
            .clip(RoundedCornerShape(6.dp))
            .background(if (isSelected || hovered) Notee.colors.menuLit else Color.Transparent)
            .hoverable(interaction)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(modifier = Modifier.width(16.dp), contentAlignment = Alignment.Center) {
            if (index in 0..8) {
                Text(
                    text = "${index + 1}",
                    textAlign = TextAlign.Center,
                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textHint),
                )
            }
        }

        if (thumb != null) {
            Image(
                bitmap = thumb!!,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(24.dp).clip(RoundedCornerShape(4.dp)),
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = entry.previewTitle,
                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = Notee.colors.text),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isSemanticOnly) {
                    SemanticClipboardBadge()
                }
            }
            Text(
                text = metaLine,
                style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textHint),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (hovered || isSelected) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                CompactRowIcon(
                    icon = ActionbarIconPack.Plus,
                    tint = Notee.colors.accent,
                    tooltip = "Écrire au curseur",
                    testTag = "clipboard_row_insert_${entry.id}",
                    onClick = onInsertAtCursor,
                )
                CompactRowIcon(
                    icon = if (entry.isPinned) ActionbarIconPack.PinFilled else ActionbarIconPack.Pin,
                    tint = if (entry.isPinned) Notee.colors.accent else Notee.colors.textMuted,
                    tooltip = if (entry.isPinned) "Désépingler" else "Épingler",
                    onClick = onTogglePin,
                )
                CompactRowIcon(
                    icon = ActionbarIconPack.Trash,
                    tint = Notee.colors.textMuted,
                    tooltip = "Supprimer",
                    onClick = onDelete,
                )
            }
        } else if (entry.isPinned) {
            CompactRowIcon(
                icon = ActionbarIconPack.PinFilled,
                tint = Notee.colors.accent,
                tooltip = "Désépingler",
                onClick = onTogglePin,
            )
        }
    }
}

@Composable
private fun CompactRowIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    tooltip: String? = null,
    testTag: String? = null,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    NoteeTooltip(labelResourceId = null, label = tooltip) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(if (hovered) Notee.colors.menuLit else Color.Transparent)
                .hoverable(interaction)
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .clickable(onClick = onClick)
                .pointerHoverIcon(PointerIcon.Hand),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
        }
    }
}

@Composable
private fun CompactClipboardFooter(
    entryCount: Int,
    isPaused: Boolean,
    linkedNoteTitle: String?,
    onTogglePaused: () -> Unit,
    onClearUnpinned: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = linkedNoteTitle?.takeIf { it.isNotBlank() }?.let { "Journal lié : $it" }
                ?: "$entryCount éléments",
            style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textHint),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompactTextButton(
                label = if (isPaused) "Reprendre" else "Pause",
                isHighlighted = isPaused,
                onClick = onTogglePaused,
            )
            CompactTextButton(
                label = "Vider",
                isHighlighted = false,
                onClick = onClearUnpinned,
            )
        }
    }
}

@Composable
private fun CompactTextButton(
    label: String,
    isHighlighted: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val color = when {
        isHighlighted -> Notee.colors.accent
        hovered -> Notee.colors.text
        else -> Notee.colors.textMuted
    }
    Text(
        text = label,
        style = NoteeStyle().copy(fontSize = 11.sp, color = color),
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .hoverable(interaction)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 4.dp, vertical = 2.dp),
    )
}

@Composable
private fun ClipboardEntryRow(
    entry: ClipboardEntry,
    index: Int,
    isSelected: Boolean,
    isSemanticOnly: Boolean,
    imageFile: File?,
    onHoverEnter: () -> Unit,
    onHoverExit: () -> Unit,
    onHoverRowCenterY: (Int) -> Unit,
    onClick: () -> Unit,
    onInsertAtCursor: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
) {
    val density = LocalDensity.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var rowCenterYDp by remember(entry.id) { mutableIntStateOf(0) }
    LaunchedEffect(hovered, entry.id) {
        if (hovered) {
            if (rowCenterYDp > 0) onHoverRowCenterY(rowCenterYDp)
            onHoverEnter()
        } else {
            onHoverExit()
        }
    }
    DisposableEffect(entry.id) {
        onDispose { onHoverExit() }
    }
    val thumb by produceState<ImageBitmap?>(null, imageFile?.absolutePath) {
        value = if (imageFile == null) null else withContext(Dispatchers.IO) {
            runCatching { SkiaImage.makeFromEncoded(imageFile.readBytes()).toComposeImageBitmap() }.getOrNull()
        }
    }
    val shape = RoundedCornerShape(8.dp)
    val bg = when {
        isSelected -> Notee.colors.accent.copy(alpha = 0.14f)
        hovered -> Notee.colors.menuLit
        else -> Notee.colors.insetBgSoft
    }
    val border = if (isSelected) Notee.colors.accent.copy(alpha = 0.45f) else Notee.colors.borderSoft

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                rowCenterYDp = ((coords.positionInWindow().y + coords.size.height / 2f) / density.density).roundToInt()
            }
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .hoverable(interaction)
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
                        style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textFaded),
                        maxLines = 1,
                    )
                }
                Text(
                    text = formatRelativeAge(entry.createdAtMs),
                    style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textFaded),
                    maxLines = 1,
                )
                if (isSemanticOnly) {
                    SemanticClipboardBadge()
                }
            }
        }

        if (index in 0..8) {
            Text(
                text = "${index + 1}",
                style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textFaded),
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(Notee.colors.insetBg)
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            )
        }

        MiniRowIcon(
            icon = ActionbarIconPack.Plus,
            tint = Notee.colors.accent,
            tooltip = "Écrire au curseur",
            testTag = "clipboard_row_insert_${entry.id}",
            onClick = onInsertAtCursor,
        )
        MiniRowIcon(
            icon = if (entry.isPinned) ActionbarIconPack.PinFilled else ActionbarIconPack.Pin,
            tint = if (entry.isPinned) Notee.colors.accent else Notee.colors.textFaded,
            tooltip = if (entry.isPinned) "Désépingler" else "Épingler",
            onClick = onTogglePin,
        )
        MiniRowIcon(
            icon = ActionbarIconPack.Trash,
            tint = Notee.colors.textFaded,
            tooltip = "Supprimer",
            onClick = onDelete,
        )
    }
}

@Composable
private fun MiniRowIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    tooltip: String? = null,
    testTag: String? = null,
    onClick: () -> Unit,
) {
    NoteeTooltip(labelResourceId = null, label = tooltip) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(6.dp))
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .clickable(onClick = onClick)
                .pointerHoverIcon(PointerIcon.Hand),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
        }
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
            .background(if (isActive) Notee.colors.accent.copy(alpha = 0.14f) else Notee.colors.insetBg)
            .border(0.5.dp, if (isActive) Notee.colors.accent.copy(alpha = 0.55f) else Notee.colors.border, shape)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = if (isActive) Notee.colors.accent else Notee.colors.text,
            ),
        )
    }
}

@Composable
private fun SemanticClipboardBadge() {
    Text(
        text = stringResource(Res.string.semantic_badge_text),
        style = NoteeStyle().copy(
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            color = Notee.colors.accent,
        ),
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Notee.colors.accent.copy(alpha = 0.12f))
            .padding(horizontal = 4.dp, vertical = 1.dp),
    )
}

internal fun formatRelativeAge(createdAtMs: Long): String {
    val diffSec = ((System.currentTimeMillis() - createdAtMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60 -> "à l'instant"
        diffSec < 3600 -> "${diffSec / 60} min"
        diffSec < 86_400 -> "${diffSec / 3600} h"
        else -> "${diffSec / 86_400} j"
    }
}
