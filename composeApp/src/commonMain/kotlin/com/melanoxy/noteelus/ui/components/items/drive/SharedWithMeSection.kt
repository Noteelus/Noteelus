package com.melanoxy.noteelus.ui.components.items.drive

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.drive.SharedWithMeTreeItem
import com.melanoxy.noteelus.data.drive.driveShareUrl
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.services.NoteSharer
import com.melanoxy.noteelus.ui.components.items.NoteeIconButton
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenu
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Box as BoxIcon
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Folder
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FolderOpen
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FolderPlus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Link
import com.melanoxy.noteelus.ui.icons.actionbariconpack.LinkPlus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Refresh
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Unlink
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Users
import com.melanoxy.noteelus.ui.icons.actionbariconpack.World
import com.melanoxy.noteelus.ui.icons.noteeiconpack.FilePlus2
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeFontFamily
import com.melanoxy.noteelus.ui.theme.containerSwatchOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_shared_with_me_toggle
import noteelus.composeapp.generated.resources.explorer_menu_new_note
import noteelus.composeapp.generated.resources.explorer_tool_new_folder
import noteelus.composeapp.generated.resources.file_name_untitled
import noteelus.composeapp.generated.resources.share_menu_copy_link
import noteelus.composeapp.generated.resources.shared_with_me_collaborative_badge
import noteelus.composeapp.generated.resources.shared_with_me_connect
import noteelus.composeapp.generated.resources.shared_with_me_disconnect
import noteelus.composeapp.generated.resources.shared_with_me_duplicate_local
import noteelus.composeapp.generated.resources.shared_with_me_empty
import noteelus.composeapp.generated.resources.shared_with_me_read_only_badge
import noteelus.composeapp.generated.resources.shared_with_me_sync
import noteelus.composeapp.generated.resources.shared_with_me_title
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.currentKoinScope

@Composable
fun SharedWithMeSection(
    items: List<SharedWithMeTreeItem>,
    openNoteId: Long?,
    isSyncing: Boolean,
    isDriveConnected: Boolean,
    isTouch: Boolean,
    onAction: (ActionBarAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!isDriveConnected && items.isEmpty()) return

    var expanded by remember(items.isNotEmpty()) { mutableStateOf(items.isNotEmpty()) }
    val expandedRoots = remember { mutableStateMapOf<Long, Boolean>() }
    val expandedFolders = remember { mutableStateMapOf<Long, Boolean>() }
    val colors = Notee.colors
    val fontFamily = NoteeFontFamily()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(0.5.dp, colors.border.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
            .clip(RoundedCornerShape(8.dp))
            .background(colors.insetBg.copy(alpha = 0.55f)),
    ) {
        val toggleLabel = stringResource(Res.string.a11y_shared_with_me_toggle)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(5.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = toggleLabel }
                    .combinedClickable(
                        role = Role.Button,
                        onClick = { expanded = !expanded },
                    )
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = ActionbarIconPack.Users,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = stringResource(Res.string.shared_with_me_title),
                    style = TextStyle(
                        fontFamily = fontFamily,
                        fontSize = if (isTouch) 13.sp else 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.text,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (items.isNotEmpty()) {
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = items.size.toString(),
                        style = TextStyle(
                            fontFamily = fontFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textMuted,
                        ),
                    )
                }
            }

            if (items.isNotEmpty()) {
                NoteeIconButton(
                    icon = ActionbarIconPack.Refresh,
                    onClick = { if (!isSyncing) onAction(ActionBarAction.SyncSharedWithMe(null)) },
                    tooltip = Res.string.shared_with_me_sync,
                    size = if (isTouch) 28.dp else 22.dp,
                    iconSize = if (isTouch) 15.dp else 12.5.dp,
                    tint = if (isSyncing) colors.accent else colors.textMuted,
                )
            }
            NoteeIconButton(
                icon = ActionbarIconPack.LinkPlus,
                onClick = { onAction(ActionBarAction.OpenConnectSharedLinkDialog) },
                tooltip = Res.string.shared_with_me_connect,
                size = if (isTouch) 28.dp else 22.dp,
                iconSize = if (isTouch) 15.dp else 12.5.dp,
                tint = colors.textMuted,
            )
        }

        AnimatedVisibility(visible = expanded) {
            if (items.isEmpty()) {
                Text(
                    text = stringResource(Res.string.shared_with_me_empty),
                    style = TextStyle(
                        fontFamily = fontFamily,
                        fontSize = 11.sp,
                        color = colors.textHint,
                    ),
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 7.dp),
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    items.forEach { item ->
                        SharedRootItemRow(
                            item = item,
                            openNoteId = openNoteId,
                            isTouch = isTouch,
                            isRootExpanded = expandedRoots[item.link.id] ?: (item !is SharedWithMeTreeItem.SingleNote),
                            onToggleRoot = {
                                val current = expandedRoots[item.link.id] ?: (item !is SharedWithMeTreeItem.SingleNote)
                                expandedRoots[item.link.id] = !current
                            },
                            isFolderExpanded = { folderId -> expandedFolders[folderId] ?: true },
                            onToggleFolder = { folderId ->
                                expandedFolders[folderId] = !(expandedFolders[folderId] ?: true)
                            },
                            onAction = onAction,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SharedRootItemRow(
    item: SharedWithMeTreeItem,
    openNoteId: Long?,
    isTouch: Boolean,
    isRootExpanded: Boolean,
    onToggleRoot: () -> Unit,
    isFolderExpanded: (Long) -> Boolean,
    onToggleFolder: (Long) -> Unit,
    onAction: (ActionBarAction) -> Unit,
) {
    val link = item.link
    var menuOpen by remember { mutableStateOf(false) }
    val koinScope = currentKoinScope()
    val coroutineScope = rememberCoroutineScope()

    val rootTitle = when (item) {
        is SharedWithMeTreeItem.SingleNote -> item.note?.title?.ifBlank { stringResource(Res.string.file_name_untitled) }
            ?: link.title
        is SharedWithMeTreeItem.SharedFolder -> item.folder?.name ?: link.title
        is SharedWithMeTreeItem.SharedContainer -> item.container?.name ?: link.title
    }
    val rootIcon: ImageVector = when (item) {
        is SharedWithMeTreeItem.SingleNote -> ActionbarIconPack.FileDescription
        is SharedWithMeTreeItem.SharedFolder -> if (isRootExpanded) ActionbarIconPack.FolderOpen else ActionbarIconPack.Folder
        is SharedWithMeTreeItem.SharedContainer -> ActionbarIconPack.BoxIcon
    }
    val rootTint = when (item) {
        is SharedWithMeTreeItem.SharedContainer -> item.container?.let { containerSwatchOf(it.color) } ?: Notee.colors.accent
        else -> Notee.colors.text
    }
    val isSingleNoteSelected = item is SharedWithMeTreeItem.SingleNote && item.note?.id == openNoteId

    Box {
        SharedTreeLine(
            title = rootTitle,
            icon = rootIcon,
            iconTint = rootTint,
            isSelected = isSingleNoteSelected,
            hasArrow = item !is SharedWithMeTreeItem.SingleNote,
            isExpanded = isRootExpanded,
            badgeIcon = if (link.canEdit) ActionbarIconPack.Users else ActionbarIconPack.World,
            badgeDescription = stringResource(
                if (link.canEdit) Res.string.shared_with_me_collaborative_badge else Res.string.shared_with_me_read_only_badge
            ),
            depth = 0,
            isTouch = isTouch,
            onClick = {
                when (item) {
                    is SharedWithMeTreeItem.SingleNote -> item.note?.id?.let { onAction(ActionBarAction.OpenSharedNote(it)) }
                    else -> onToggleRoot()
                }
            },
            onMenu = { menuOpen = true },
        )

        NoteeMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            entries = sharedLinkMenuEntries(item, koinScope.getOrNull(), coroutineScope, onAction),
        )
    }

    if (isRootExpanded) {
        when (item) {
            is SharedWithMeTreeItem.SingleNote -> Unit
            is SharedWithMeTreeItem.SharedFolder -> {
                item.notes.forEach { note ->
                    SharedNoteLine(note, depth = 1, openNoteId = openNoteId, isTouch = isTouch, onAction = onAction)
                }
            }
            is SharedWithMeTreeItem.SharedContainer -> {
                item.folders.forEach { (folder, notes) ->
                    val folderOpen = isFolderExpanded(folder.id)
                    SharedSubFolderLine(
                        folder = folder,
                        canEdit = link.canEdit,
                        isExpanded = folderOpen,
                        isTouch = isTouch,
                        onToggle = { onToggleFolder(folder.id) },
                        onAction = onAction,
                    )
                    if (folderOpen) {
                        notes.forEach { note ->
                            SharedNoteLine(note, depth = 2, openNoteId = openNoteId, isTouch = isTouch, onAction = onAction)
                        }
                    }
                }
                item.directNotes.forEach { note ->
                    SharedNoteLine(note, depth = 1, openNoteId = openNoteId, isTouch = isTouch, onAction = onAction)
                }
            }
        }
    }
}

@Composable
private fun SharedSubFolderLine(
    folder: FolderEntity,
    canEdit: Boolean,
    isExpanded: Boolean,
    isTouch: Boolean,
    onToggle: () -> Unit,
    onAction: (ActionBarAction) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        SharedTreeLine(
            title = folder.name,
            icon = if (isExpanded) ActionbarIconPack.FolderOpen else ActionbarIconPack.Folder,
            iconTint = Notee.colors.text.copy(alpha = 0.8f),
            isSelected = false,
            hasArrow = true,
            isExpanded = isExpanded,
            badgeIcon = null,
            badgeDescription = null,
            depth = 1,
            isTouch = isTouch,
            onClick = onToggle,
            onMenu = if (canEdit) { { menuOpen = true } } else null,
        )
        if (canEdit) {
            NoteeMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                entries = listOf(
                    NoteeMenuEntry.Action(
                        label = stringResource(Res.string.explorer_menu_new_note),
                        icon = NoteeIconPack.FilePlus2,
                        onClick = { onAction(ActionBarAction.CreateNoteInSharedFolder(folder.id)) },
                    )
                ),
            )
        }
    }
}

@Composable
private fun SharedNoteLine(
    note: NoteEntity,
    depth: Int,
    openNoteId: Long?,
    isTouch: Boolean,
    onAction: (ActionBarAction) -> Unit,
) {
    SharedTreeLine(
        title = note.title.ifBlank { stringResource(Res.string.file_name_untitled) },
        icon = ActionbarIconPack.FileDescription,
        iconTint = Notee.colors.textMuted,
        isSelected = note.id == openNoteId,
        hasArrow = false,
        isExpanded = false,
        badgeIcon = null,
        badgeDescription = null,
        depth = depth,
        isTouch = isTouch,
        onClick = { onAction(ActionBarAction.OpenSharedNote(note.id)) },
        onMenu = null,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SharedTreeLine(
    title: String,
    icon: ImageVector,
    iconTint: Color,
    isSelected: Boolean,
    hasArrow: Boolean,
    isExpanded: Boolean,
    badgeIcon: ImageVector?,
    badgeDescription: String?,
    depth: Int,
    isTouch: Boolean,
    onClick: () -> Unit,
    onMenu: (() -> Unit)?,
) {
    val colors = Notee.colors
    val fontFamily = NoteeFontFamily()
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val bg = when {
        isSelected -> colors.menuLit
        isHovered -> colors.menuLit.copy(alpha = colors.menuLit.alpha * 0.7f)
        else -> Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .then(
                if (onMenu != null) {
                    Modifier.pointerInput(onMenu) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                    onMenu()
                                }
                            }
                        }
                    }
                } else Modifier
            )
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onMenu,
            )
            .padding(start = (4 + depth * 12).dp, end = 4.dp, top = if (isTouch) 7.dp else 4.dp, bottom = if (isTouch) 7.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hasArrow) {
            Icon(
                imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(12.dp),
            )
            Spacer(Modifier.width(2.dp))
        } else {
            Spacer(Modifier.width(14.dp))
        }
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(13.5.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = title,
            style = TextStyle(
                fontFamily = fontFamily,
                fontSize = if (isTouch) 13.sp else 11.8.sp,
                fontWeight = if (isSelected || depth == 0) FontWeight.Medium else FontWeight.Normal,
                color = if (isSelected) colors.text else colors.text.copy(alpha = 0.88f),
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (badgeIcon != null) {
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = badgeIcon,
                contentDescription = badgeDescription,
                tint = colors.textMuted,
                modifier = Modifier.size(11.5.dp),
            )
        }
        if (onMenu != null && (isHovered || isTouch)) {
            NoteeIconButton(
                icon = ActionbarIconPack.Dots,
                onClick = onMenu,
                tooltip = null,
                size = 18.dp,
                iconSize = 11.dp,
                tint = colors.textMuted,
                canFocus = false,
            )
        }
    }
}

@Composable
private fun sharedLinkMenuEntries(
    item: SharedWithMeTreeItem,
    sharer: NoteSharer?,
    scope: CoroutineScope,
    onAction: (ActionBarAction) -> Unit,
): List<NoteeMenuEntry> = buildList {
    val link = item.link
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.shared_with_me_sync),
            icon = ActionbarIconPack.Refresh,
            onClick = { onAction(ActionBarAction.SyncSharedWithMe(link.id)) },
        )
    )
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.share_menu_copy_link),
            icon = ActionbarIconPack.Link,
            onClick = {
                val url = driveShareUrl(link.driveFileId, link.kind)
                scope.launch { runCatching { sharer?.shareText(subject = "", text = url) } }
            },
        )
    )
    if (link.canEdit) {
        when (item) {
            is SharedWithMeTreeItem.SharedFolder -> item.folder?.let { folder ->
                add(NoteeMenuEntry.Divider)
                add(
                    NoteeMenuEntry.Action(
                        label = stringResource(Res.string.explorer_menu_new_note),
                        icon = NoteeIconPack.FilePlus2,
                        onClick = { onAction(ActionBarAction.CreateNoteInSharedFolder(folder.id)) },
                    )
                )
            }
            is SharedWithMeTreeItem.SharedContainer -> item.container?.let { container ->
                add(NoteeMenuEntry.Divider)
                add(
                    NoteeMenuEntry.Action(
                        label = stringResource(Res.string.explorer_tool_new_folder),
                        icon = ActionbarIconPack.FolderPlus,
                        onClick = { onAction(ActionBarAction.CreateFolderInSharedContainer(container.id)) },
                    )
                )
                add(
                    NoteeMenuEntry.Action(
                        label = stringResource(Res.string.explorer_menu_new_note),
                        icon = NoteeIconPack.FilePlus2,
                        onClick = { onAction(ActionBarAction.CreateNoteInSharedContainer(container.id)) },
                    )
                )
            }
            is SharedWithMeTreeItem.SingleNote -> Unit
        }
    }
    add(NoteeMenuEntry.Divider)
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.shared_with_me_duplicate_local),
            icon = ActionbarIconPack.BoxIcon,
            onClick = { onAction(ActionBarAction.DuplicateSharedLinkLocally(link.id)) },
        )
    )
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.shared_with_me_disconnect),
            icon = ActionbarIconPack.Unlink,
            isDestructive = true,
            onClick = { onAction(ActionBarAction.DisconnectSharedLink(link.id)) },
        )
    )
}
