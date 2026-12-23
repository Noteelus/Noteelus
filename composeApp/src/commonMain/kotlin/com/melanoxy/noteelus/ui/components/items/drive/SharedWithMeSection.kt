package com.melanoxy.noteelus.ui.components.items.drive

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.drive.SharedFolderNode
import com.melanoxy.noteelus.data.drive.SharedLinkEntry
import com.melanoxy.noteelus.data.drive.SharedWithMeTree
import com.melanoxy.noteelus.data.drive.drivePublicShareUrl
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_KIND_CONTAINER
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_KIND_FOLDER
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_MODE_READ_WRITE
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenu
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlertTriangle
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Box
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronDown
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronRight
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Files
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Folder
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FolderOpen
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Link
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.LinkPlus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Refresh
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Unlink
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.World
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallPadding
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.designsystem.theme.containerSwatchOf
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_shared_item_menu
import com.melanoxy.noteelus.core.resources.a11y_shared_with_me_add
import com.melanoxy.noteelus.core.resources.a11y_shared_with_me_badge
import com.melanoxy.noteelus.core.resources.a11y_shared_with_me_refresh
import com.melanoxy.noteelus.core.resources.share_contrib_return_link_menu
import com.melanoxy.noteelus.core.resources.share_drive_copy_link
import com.melanoxy.noteelus.core.resources.shared_note_read_only_banner
import com.melanoxy.noteelus.core.resources.shared_with_me_copy_to_space
import com.melanoxy.noteelus.core.resources.shared_with_me_disconnect
import com.melanoxy.noteelus.core.resources.shared_with_me_empty
import com.melanoxy.noteelus.core.resources.shared_with_me_refresh
import com.melanoxy.noteelus.core.resources.shared_with_me_sync_error
import com.melanoxy.noteelus.core.resources.shared_with_me_title
import org.jetbrains.compose.resources.stringResource

/**
 * Explorer footer section « Partagés avec moi » holding read-only synchronized public Drive links.
 * Shown whenever at least one shared link is connected OR Drive is signed in (receivers with no
 * Google account connected still see and manage any public links they added).
 */
@Composable
fun SharedWithMeSection(
    tree: SharedWithMeTree,
    isDriveConnected: Boolean,
    isSyncing: Boolean,
    openNoteId: Long?,
    onOpenNote: (Long) -> Unit,
    onSyncAll: () -> Unit,
    onSyncLink: (Long) -> Unit,
    onOpenConnectDialog: () -> Unit,
    onCopyShareUrl: (String) -> Unit,
    onCopyCollaboratorReturnLink: (Long) -> Unit = {},
    onDuplicateLinkToSpace: (Long) -> Unit,
    onDuplicateNoteToSpace: (Long) -> Unit,
    onDisconnectLink: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tree.entries.isEmpty() && !isDriveConnected) return

    var isSectionExpanded by remember(tree.entries.isNotEmpty()) { mutableStateOf(tree.entries.isNotEmpty()) }
    val expandedLinks = remember { mutableStateMapOf<Long, Boolean>() }
    val expandedFolders = remember { mutableStateMapOf<Long, Boolean>() }

    Column(modifier = modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { isSectionExpanded = !isSectionExpanded }
                .padding(horizontal = SmallPadding, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (isSectionExpanded) ActionbarIconPack.ChevronDown else ActionbarIconPack.ChevronRight,
                contentDescription = null,
                tint = Notee.colors.textMuted,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = ActionbarIconPack.World,
                contentDescription = stringResource(Res.string.a11y_shared_with_me_badge),
                tint = Notee.colors.textSecondary,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(Res.string.shared_with_me_title),
                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                color = Notee.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            NoteeIconButton(
                icon = ActionbarIconPack.Refresh,
                onClick = onSyncAll,
                tooltip = Res.string.a11y_shared_with_me_refresh,
                size = 22.dp,
                iconSize = 13.dp,
                tint = if (isSyncing) MaterialTheme.colorScheme.primary else Notee.colors.textMuted,
            )
            NoteeIconButton(
                icon = ActionbarIconPack.LinkPlus,
                onClick = onOpenConnectDialog,
                tooltip = Res.string.a11y_shared_with_me_add,
                size = 22.dp,
                iconSize = 13.dp,
                tint = Notee.colors.textMuted,
            )
        }

        if (isSectionExpanded) {
            if (tree.entries.isEmpty()) {
                Text(
                    text = stringResource(Res.string.shared_with_me_empty),
                    style = NoteeStyle().copy(fontSize = 11.sp),
                    color = Notee.colors.textMuted,
                    modifier = Modifier.padding(horizontal = MediumPadding, vertical = 4.dp),
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 4.dp),
                ) {
                    tree.entries.forEach { entry ->
                        SharedEntryItem(
                            entry = entry,
                            openNoteId = openNoteId,
                            isExpanded = expandedLinks[entry.link.id] ?: true,
                            onToggleExpand = {
                                val current = expandedLinks[entry.link.id] ?: true
                                expandedLinks[entry.link.id] = !current
                            },
                            expandedFolders = expandedFolders,
                            onToggleFolder = { folderId ->
                                val current = expandedFolders[folderId] ?: true
                                expandedFolders[folderId] = !current
                            },
                            onOpenNote = onOpenNote,
                            onSyncLink = { onSyncLink(entry.link.id) },
                            onCopyShareUrl = { onCopyShareUrl(drivePublicShareUrl(entry.link.manifestFileId)) },
                            onCopyCollaboratorReturnLink = { onCopyCollaboratorReturnLink(entry.link.id) },
                            onDuplicateLinkToSpace = { onDuplicateLinkToSpace(entry.link.id) },
                            onDuplicateNoteToSpace = onDuplicateNoteToSpace,
                            onDisconnectLink = { onDisconnectLink(entry.link.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SharedEntryItem(
    entry: SharedLinkEntry,
    openNoteId: Long?,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    expandedFolders: MutableMap<Long, Boolean>,
    onToggleFolder: (Long) -> Unit,
    onOpenNote: (Long) -> Unit,
    onSyncLink: () -> Unit,
    onCopyShareUrl: () -> Unit,
    onCopyCollaboratorReturnLink: () -> Unit,
    onDuplicateLinkToSpace: () -> Unit,
    onDuplicateNoteToSpace: (Long) -> Unit,
    onDisconnectLink: () -> Unit,
) {
    val hasError = entry.link.lastError != null
    val isReadWrite = entry.link.accessMode == SHARED_MODE_READ_WRITE
    val linkMenuEntries: @Composable () -> List<NoteeMenuEntry> = {
        buildList {
            add(NoteeMenuEntry.Action(stringResource(Res.string.shared_with_me_refresh), ActionbarIconPack.Refresh, onClick = onSyncLink))
            if (isReadWrite) {
                add(NoteeMenuEntry.Action(stringResource(Res.string.share_contrib_return_link_menu), ActionbarIconPack.LinkPlus, onClick = onCopyCollaboratorReturnLink))
            }
            add(NoteeMenuEntry.Action(stringResource(Res.string.share_drive_copy_link), ActionbarIconPack.Link, onClick = onCopyShareUrl))
            add(NoteeMenuEntry.Action(stringResource(Res.string.shared_with_me_copy_to_space), ActionbarIconPack.Files, onClick = onDuplicateLinkToSpace))
            add(NoteeMenuEntry.Divider)
            add(NoteeMenuEntry.Action(stringResource(Res.string.shared_with_me_disconnect), ActionbarIconPack.Unlink, isDestructive = true, onClick = onDisconnectLink))
        }
    }

    when (entry.link.kind) {
        SHARED_KIND_CONTAINER -> {
            val container = entry.container
            val tint = container?.color?.let(::containerSwatchOf) ?: Notee.colors.textSecondary
            SharedBranchRow(
                label = container?.name ?: entry.link.title,
                icon = ActionbarIconPack.Box,
                iconTint = tint,
                isExpanded = isExpanded,
                hasError = hasError,
                indent = 0,
                onClick = onToggleExpand,
                menuEntries = linkMenuEntries,
            )
            if (isExpanded) {
                entry.folders.forEach { folderNode ->
                    SharedFolderBranch(
                        folderNode = folderNode,
                        indent = 1,
                        openNoteId = openNoteId,
                        isExpanded = expandedFolders[folderNode.folder.id] ?: true,
                        onToggleExpand = { onToggleFolder(folderNode.folder.id) },
                        onOpenNote = onOpenNote,
                        onDuplicateNoteToSpace = onDuplicateNoteToSpace,
                    )
                }
                entry.directNotes.forEach { note ->
                    SharedNoteRow(
                        note = note,
                        isSelected = note.id == openNoteId,
                        hasError = false,
                        indent = 1,
                        onClick = { onOpenNote(note.id) },
                        menuEntries = {
                            listOf(
                                NoteeMenuEntry.Action(stringResource(Res.string.shared_with_me_copy_to_space), ActionbarIconPack.Files) {
                                    onDuplicateNoteToSpace(note.id)
                                },
                            )
                        },
                    )
                }
            }
        }
        SHARED_KIND_FOLDER -> {
            val folderNode = entry.folders.firstOrNull()
            SharedBranchRow(
                label = folderNode?.folder?.name ?: entry.link.title,
                icon = if (isExpanded) ActionbarIconPack.FolderOpen else ActionbarIconPack.Folder,
                iconTint = Notee.colors.textSecondary,
                isExpanded = isExpanded,
                hasError = hasError,
                indent = 0,
                onClick = onToggleExpand,
                menuEntries = linkMenuEntries,
            )
            if (isExpanded && folderNode != null) {
                folderNode.notes.forEach { note ->
                    SharedNoteRow(
                        note = note,
                        isSelected = note.id == openNoteId,
                        hasError = false,
                        indent = 1,
                        onClick = { onOpenNote(note.id) },
                        menuEntries = {
                            listOf(
                                NoteeMenuEntry.Action(stringResource(Res.string.shared_with_me_copy_to_space), ActionbarIconPack.Files) {
                                    onDuplicateNoteToSpace(note.id)
                                },
                            )
                        },
                    )
                }
            }
        }
        else -> {
            val note = entry.directNotes.firstOrNull()
            if (note != null) {
                SharedNoteRow(
                    note = note,
                    isSelected = note.id == openNoteId,
                    hasError = hasError,
                    indent = 0,
                    onClick = { onOpenNote(note.id) },
                    menuEntries = linkMenuEntries,
                )
            } else {
                SharedBranchRow(
                    label = entry.link.title,
                    icon = ActionbarIconPack.FileDescription,
                    iconTint = Notee.colors.textMuted,
                    isExpanded = false,
                    hasError = true,
                    indent = 0,
                    showChevron = false,
                    onClick = onSyncLink,
                    menuEntries = linkMenuEntries,
                )
            }
        }
    }
}

@Composable
private fun SharedFolderBranch(
    folderNode: SharedFolderNode,
    indent: Int,
    openNoteId: Long?,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onOpenNote: (Long) -> Unit,
    onDuplicateNoteToSpace: (Long) -> Unit,
) {
    SharedBranchRow(
        label = folderNode.folder.name,
        icon = if (isExpanded) ActionbarIconPack.FolderOpen else ActionbarIconPack.Folder,
        iconTint = Notee.colors.textSecondary,
        isExpanded = isExpanded,
        hasError = false,
        indent = indent,
        onClick = onToggleExpand,
        menuEntries = null,
    )
    if (isExpanded) {
        folderNode.notes.forEach { note ->
            SharedNoteRow(
                note = note,
                isSelected = note.id == openNoteId,
                hasError = false,
                indent = indent + 1,
                onClick = { onOpenNote(note.id) },
                menuEntries = {
                    listOf(
                        NoteeMenuEntry.Action(stringResource(Res.string.shared_with_me_copy_to_space), ActionbarIconPack.Files) {
                            onDuplicateNoteToSpace(note.id)
                        },
                    )
                },
            )
        }
    }
}

@Composable
private fun SharedBranchRow(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    isExpanded: Boolean,
    hasError: Boolean,
    indent: Int,
    showChevron: Boolean = true,
    onClick: () -> Unit,
    menuEntries: (@Composable () -> List<NoteeMenuEntry>)?,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = (8 + indent * 14).dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showChevron) {
            Icon(
                imageVector = if (isExpanded) ActionbarIconPack.ChevronDown else ActionbarIconPack.ChevronRight,
                contentDescription = null,
                tint = Notee.colors.textMuted,
                modifier = Modifier.size(12.dp),
            )
            Spacer(Modifier.width(3.dp))
        } else {
            Spacer(Modifier.width(15.dp))
        }
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label.ifBlank { stringResource(Res.string.shared_with_me_title) },
            style = NoteeStyle().copy(fontSize = 12.sp),
            color = if (hasError) MaterialTheme.colorScheme.error else Notee.colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (hasError) {
            Icon(
                imageVector = ActionbarIconPack.AlertTriangle,
                contentDescription = stringResource(Res.string.shared_with_me_sync_error),
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(13.dp).padding(end = 2.dp),
            )
        }
        if (menuEntries != null) {
            Box {
                NoteeIconButton(
                    icon = ActionbarIconPack.Dots,
                    onClick = { menuOpen = true },
                    tooltip = Res.string.a11y_shared_item_menu,
                    size = 20.dp,
                    iconSize = 12.dp,
                    tint = Notee.colors.textMuted,
                )
                if (menuOpen) {
                    NoteeMenu(
                        expanded = true,
                        onDismissRequest = { menuOpen = false },
                        entries = menuEntries(),
                    )
                }
            }
        }
    }
}

@Composable
private fun SharedNoteRow(
    note: NoteEntity,
    isSelected: Boolean,
    hasError: Boolean,
    indent: Int,
    onClick: () -> Unit,
    menuEntries: @Composable () -> List<NoteeMenuEntry>,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val bg = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .clip(RoundedCornerShape(CornerShapeInSize))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(start = (18 + indent * 14).dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = ActionbarIconPack.FileDescription,
            contentDescription = null,
            tint = if (isSelected) MaterialTheme.colorScheme.primary else Notee.colors.textMuted,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = note.title.ifBlank { stringResource(Res.string.shared_with_me_title) },
            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal),
            color = if (hasError) MaterialTheme.colorScheme.error else Notee.colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (hasError) {
            Icon(
                imageVector = ActionbarIconPack.AlertTriangle,
                contentDescription = stringResource(Res.string.shared_with_me_sync_error),
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(13.dp),
            )
        }
        Box {
            NoteeIconButton(
                icon = ActionbarIconPack.Dots,
                onClick = { menuOpen = true },
                tooltip = Res.string.a11y_shared_item_menu,
                size = 20.dp,
                iconSize = 12.dp,
                tint = Notee.colors.textMuted,
            )
            if (menuOpen) {
                NoteeMenu(
                    expanded = true,
                    onDismissRequest = { menuOpen = false },
                    entries = menuEntries(),
                )
            }
        }
    }
}

/**
 * Compact banner shown above a read-only shared note in EditorScreen and CompositionScreen.
 */
@Composable
fun SharedNoteReadOnlyBanner(
    onCopyToSpace: () -> Unit,
    onSync: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = DefaultPadding, vertical = SmallPadding)
            .clip(RoundedCornerShape(CornerShapeInSize))
            .background(Notee.colors.cardBg)
            .padding(horizontal = MediumPadding, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = ActionbarIconPack.World,
            contentDescription = stringResource(Res.string.a11y_shared_with_me_badge),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = stringResource(Res.string.shared_note_read_only_banner),
            style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Medium),
            color = Notee.colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(CornerShapeInSize))
                .clickable(onClick = onSync)
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = ActionbarIconPack.Refresh,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = stringResource(Res.string.shared_with_me_refresh),
                style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(CornerShapeInSize))
                .clickable(onClick = onCopyToSpace)
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = ActionbarIconPack.Files,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = stringResource(Res.string.shared_with_me_copy_to_space),
                style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
