package com.melanoxy.noteelus.feature.capture.ui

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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardEntry
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardItemKind
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.LocalTranslateIcon
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ClipboardPaste
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileSymlink
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Files
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pin
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.PinFilled
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.semantic_badge_text
import org.jetbrains.compose.resources.stringResource
import java.io.File
import kotlin.math.roundToInt

@Composable
fun ClipboardHistoryListContent(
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
    onTranslateEntry: ((ClipboardEntry) -> Unit)? = null,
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
            val searchBg = if (Notee.colors.isDark) {
                Notee.colors.windowBg.copy(alpha = 0.7f)
            } else {
                Notee.colors.windowBg.copy(alpha = 0.9f)
            }
            CaptureSearchBar(
                query = query,
                onQueryChange = onQueryChange,
                placeholder = "Rechercher…",
                backgroundColor = searchBg,
                cornerRadius = 7.dp,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                iconSize = 13.dp,
                iconTint = Notee.colors.textHint,
                placeholderColor = Notee.colors.textHint,
                focusRequester = focusRequester,
                modifier = Modifier.fillMaxWidth(),
                trailing = if (!shortcutHint.isNullOrBlank()) {
                    {
                        Text(
                            text = shortcutHint,
                            style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textHint),
                            maxLines = 1,
                        )
                    }
                } else null,
            )
        } else {
            // Search & controls header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CaptureSearchBar(
                    query = query,
                    onQueryChange = onQueryChange,
                    placeholder = "Rechercher dans le presse-papiers…",
                    backgroundColor = Notee.colors.insetBg,
                    borderColor = Notee.colors.borderSoft,
                    iconSize = 14.dp,
                    iconTint = Notee.colors.textFaded,
                    placeholderColor = Notee.colors.textFaded,
                    focusRequester = focusRequester,
                    modifier = Modifier.weight(1f),
                )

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
                    ClipboardEntryRow(
                        entry = entry,
                        index = index,
                        isSelected = index == selectedIndex,
                        isSemanticOnly = entry.id in semanticEntryIds,
                        compact = compact,
                        imageFile = if (entry.kind == ClipboardItemKind.IMAGE) imageFileOf(entry) else null,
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
                        onTranslate = onTranslateEntry?.takeIf {
                            entry.kind == ClipboardItemKind.TEXT ||
                                entry.kind == ClipboardItemKind.URL ||
                                entry.kind == ClipboardItemKind.IMAGE
                        }?.let { cb -> { cb(entry) } },
                    )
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
            CaptureHoverTextButton(
                label = if (isPaused) "Reprendre" else "Pause",
                textColor = if (isPaused) Notee.colors.accent else Notee.colors.textMuted,
                hoverTextColor = if (isPaused) Notee.colors.accent else Notee.colors.text,
                hoverBg = Color.Transparent,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                cornerRadius = 4.dp,
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                onClick = onTogglePaused,
            )
            CaptureHoverTextButton(
                label = "Vider",
                textColor = Notee.colors.textMuted,
                hoverTextColor = Notee.colors.text,
                hoverBg = Color.Transparent,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                cornerRadius = 4.dp,
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                onClick = onClearUnpinned,
            )
        }
    }
}

@Composable
private fun ClipboardEntryRow(
    entry: ClipboardEntry,
    index: Int,
    isSelected: Boolean,
    isSemanticOnly: Boolean,
    compact: Boolean,
    imageFile: File?,
    onHoverEnter: () -> Unit,
    onHoverExit: () -> Unit,
    onHoverRowCenterY: (Int) -> Unit,
    onClick: () -> Unit,
    onInsertAtCursor: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
    onTranslate: (() -> Unit)? = null,
) {
    val density = LocalDensity.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var rowCenterYDp by remember(entry.id) { mutableIntStateOf(0) }
    LaunchedEffect(hovered, entry.id, rowCenterYDp) {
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
    val thumb = rememberSkiaImageBitmap(imageFile)
    val shape = RoundedCornerShape(if (compact) 6.dp else 8.dp)
    val bg = when {
        compact -> if (isSelected || hovered) Notee.colors.menuLit else Color.Transparent
        isSelected -> Notee.colors.accent.copy(alpha = 0.14f)
        hovered -> Notee.colors.menuLit
        else -> Notee.colors.insetBgSoft
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                rowCenterYDp = ((coords.positionInWindow().y + coords.size.height / 2f) / density.density).roundToInt()
            }
            .clip(shape)
            .background(bg)
            .then(
                if (!compact) {
                    val border = if (isSelected) Notee.colors.accent.copy(alpha = 0.45f) else Notee.colors.borderSoft
                    Modifier.border(1.dp, border, shape)
                } else Modifier
            )
            .hoverable(interaction)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 8.dp, vertical = if (compact) 5.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 8.dp),
    ) {
        if (compact) {
            Box(modifier = Modifier.width(16.dp), contentAlignment = Alignment.Center) {
                if (index in 0..8) {
                    Text(
                        text = "${index + 1}",
                        textAlign = TextAlign.Center,
                        style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textHint),
                    )
                }
            }
        }

        if (thumb != null) {
            Image(
                bitmap = thumb,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(if (compact) 24.dp else 32.dp).clip(RoundedCornerShape(4.dp)),
            )
        } else if (!compact) {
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
            if (compact) {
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
                    if (isSemanticOnly) SemanticClipboardBadge()
                }
                val metaLine = remember(entry.sourceApp, entry.createdAtMs) {
                    listOfNotNull(entry.sourceApp?.takeIf { it.isNotBlank() }, formatRelativeAge(entry.createdAtMs)).joinToString(" · ")
                }
                Text(metaLine, style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textHint), maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                Text(
                    text = entry.previewTitle,
                    style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text, fontWeight = FontWeight.Medium),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    entry.sourceApp?.takeIf { it.isNotBlank() }?.let { app ->
                        Text(app, style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textFaded), maxLines = 1)
                    }
                    Text(formatRelativeAge(entry.createdAtMs), style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textFaded), maxLines = 1)
                    if (isSemanticOnly) SemanticClipboardBadge()
                }
            }
        }

        if (!compact && index in 0..8) {
            Text(
                text = "${index + 1}",
                style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textFaded),
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(Notee.colors.insetBg)
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            )
        }

        @Composable
        fun rowIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, tooltip: String, tag: String? = null, onAction: () -> Unit) {
            CaptureIconButton(
                icon = icon,
                onClick = onAction,
                size = if (compact) 22.dp else 24.dp,
                iconSize = 13.dp,
                cornerRadius = if (compact) 5.dp else 6.dp,
                tint = tint,
                hoverTint = tint,
                hoverBg = if (compact) Notee.colors.menuLit else Color.Transparent,
                tooltip = tooltip,
                testTag = tag,
            )
        }

        if (!compact || hovered || isSelected) {
            val iconTint = if (compact) Notee.colors.textMuted else Notee.colors.textFaded
            val rowIcons: @Composable () -> Unit = {
                if (onTranslate != null) {
                    rowIcon(LocalTranslateIcon, iconTint, "Traduire localement", "clipboard_row_translate_${entry.id}", onTranslate)
                }
                rowIcon(ActionbarIconPack.Plus, Notee.colors.accent, "Écrire au curseur", "clipboard_row_insert_${entry.id}", onInsertAtCursor)
                rowIcon(
                    if (entry.isPinned) ActionbarIconPack.PinFilled else ActionbarIconPack.Pin,
                    if (entry.isPinned) Notee.colors.accent else iconTint,
                    if (entry.isPinned) "Désépingler" else "Épingler",
                    onAction = onTogglePin,
                )
                rowIcon(ActionbarIconPack.Trash, iconTint, "Supprimer", onAction = onDelete)
            }
            if (compact) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(1.dp)) { rowIcons() }
            } else {
                rowIcons()
            }
        } else if (entry.isPinned) {
            rowIcon(ActionbarIconPack.PinFilled, Notee.colors.accent, "Désépingler", onAction = onTogglePin)
        }
    }
}

@Composable
fun SmallActionChip(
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
