package com.melanoxy.noteelus.ui.components.items.drive

import androidx.compose.runtime.Composable
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_CONTAINER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_FOLDER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_ROLE_READER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_ROLE_WRITER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SharedOutEntity
import com.melanoxy.noteelus.ui.components.fileTree.ContainerElement
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerElement
import com.melanoxy.noteelus.ui.components.fileTree.FolderElement
import com.melanoxy.noteelus.ui.components.fileTree.NoteElement
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Link
import com.melanoxy.noteelus.ui.icons.actionbariconpack.LinkPlus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Share
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Unlink
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Users
import com.melanoxy.noteelus.ui.icons.actionbariconpack.World
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.explorer_menu_share
import noteelus.composeapp.generated.resources.share_menu_connect_link
import noteelus.composeapp.generated.resources.share_menu_copy_link
import noteelus.composeapp.generated.resources.share_menu_encrypted_unavailable
import noteelus.composeapp.generated.resources.share_menu_public_edit
import noteelus.composeapp.generated.resources.share_menu_public_read
import noteelus.composeapp.generated.resources.share_menu_stop_public
import noteelus.composeapp.generated.resources.share_menu_switch_to_edit
import noteelus.composeapp.generated.resources.share_menu_switch_to_read
import noteelus.composeapp.generated.resources.share_menu_text
import org.jetbrains.compose.resources.stringResource

@Composable
fun shareButtonMenuEntries(
    openNoteId: Long?,
    isOpenNoteEncrypted: Boolean,
    openNoteSharedOut: SharedOutEntity?,
    onAction: (ActionBarAction) -> Unit,
): List<NoteeMenuEntry> = buildList {
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.share_menu_text),
            icon = ActionbarIconPack.FileDescription,
            onClick = { onAction(ActionBarAction.ShareCurrentNote) },
        )
    )
    if (openNoteId != null) {
        add(NoteeMenuEntry.Divider)
        addAll(
            publicDriveEntries(
                kind = SHARED_KIND_NOTE,
                localId = openNoteId,
                isEncrypted = isOpenNoteEncrypted,
                sharedOut = openNoteSharedOut,
                onAction = onAction,
            )
        )
    }
    add(NoteeMenuEntry.Divider)
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.share_menu_connect_link),
            icon = ActionbarIconPack.LinkPlus,
            onClick = { onAction(ActionBarAction.OpenConnectSharedLinkDialog) },
        )
    )
}

@Composable
fun explorerShareSubMenu(
    element: ExplorerElement,
    sharedOut: List<SharedOutEntity>,
    isDriveConnected: Boolean,
    onAction: (ActionBarAction) -> Unit,
): List<NoteeMenuEntry> {
    if (!isDriveConnected) return emptyList()
    val isEncrypted = element.container?.isEncrypted == true || (element as? ContainerElement)?.isEncrypted == true
    val (kind, uuid, localId) = when (element) {
        is NoteElement -> Triple(SHARED_KIND_NOTE, element.noteEntity.uuid, element.id)
        is FolderElement -> Triple(SHARED_KIND_FOLDER, element.folderEntity.uuid, element.id)
        is ContainerElement -> Triple(SHARED_KIND_CONTAINER, element.containerEntity.uuid, element.id)
    }
    val existing = sharedOut.firstOrNull { it.itemKind == kind && it.itemUuid == uuid }
    val entries = buildList {
        if (element is NoteElement) {
            add(
                NoteeMenuEntry.Action(
                    label = stringResource(Res.string.share_menu_text),
                    icon = ActionbarIconPack.FileDescription,
                    onClick = { onAction(ActionBarAction.ShareNoteText(element.id)) },
                )
            )
        }
        if (isDriveConnected) {
            if (isNotEmpty()) add(NoteeMenuEntry.Divider)
            addAll(publicDriveEntries(kind, localId, isEncrypted, existing, onAction))
        }
    }
    if (entries.isEmpty()) return emptyList()
    return listOf(
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.SubMenu(
            label = stringResource(Res.string.explorer_menu_share),
            icon = ActionbarIconPack.Share,
            entries = entries,
        ),
    )
}

@Composable
private fun publicDriveEntries(
    kind: String,
    localId: Long,
    isEncrypted: Boolean,
    sharedOut: SharedOutEntity?,
    onAction: (ActionBarAction) -> Unit,
): List<NoteeMenuEntry> {
    if (isEncrypted) {
        return listOf(
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.share_menu_encrypted_unavailable),
                icon = ActionbarIconPack.Lock,
                isEnabled = false,
                onClick = {},
            )
        )
    }
    if (sharedOut != null) {
        return listOf(
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.share_menu_copy_link),
                icon = ActionbarIconPack.Link,
                onClick = { onAction(ActionBarAction.CopyPublicShareLink(kind, localId)) },
            ),
            if (sharedOut.role == SHARED_ROLE_READER) {
                NoteeMenuEntry.Action(
                    label = stringResource(Res.string.share_menu_switch_to_edit),
                    icon = ActionbarIconPack.Users,
                    onClick = { onAction(ActionBarAction.ShareItemPublicly(kind, localId, SHARED_ROLE_WRITER)) },
                )
            } else {
                NoteeMenuEntry.Action(
                    label = stringResource(Res.string.share_menu_switch_to_read),
                    icon = ActionbarIconPack.World,
                    onClick = { onAction(ActionBarAction.ShareItemPublicly(kind, localId, SHARED_ROLE_READER)) },
                )
            },
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.share_menu_stop_public),
                icon = ActionbarIconPack.Unlink,
                isDestructive = true,
                onClick = { onAction(ActionBarAction.StopPublicSharing(kind, localId)) },
            ),
        )
    }
    return listOf(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.share_menu_public_read),
            icon = ActionbarIconPack.World,
            onClick = { onAction(ActionBarAction.ShareItemPublicly(kind, localId, SHARED_ROLE_READER)) },
        ),
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.share_menu_public_edit),
            icon = ActionbarIconPack.Users,
            onClick = { onAction(ActionBarAction.ShareItemPublicly(kind, localId, SHARED_ROLE_WRITER)) },
        ),
    )
}
