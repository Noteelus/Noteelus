package com.melanoxy.noteelus.ui.components.items.drive

import androidx.compose.runtime.Composable
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_MODE_READ_ONLY
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_MODE_READ_WRITE
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_MODE_UNIVERSAL
import com.melanoxy.noteelus.data.local.domain.entities.drive.SharedOutEntity
import com.melanoxy.noteelus.ui.components.fileTree.ContainerElement
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerElement
import com.melanoxy.noteelus.ui.components.fileTree.sharedOutKey
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Link
import com.melanoxy.noteelus.ui.icons.actionbariconpack.LinkPlus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Share
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Unlink
import com.melanoxy.noteelus.ui.icons.actionbariconpack.World
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.action_item_share_note
import noteelus.composeapp.generated.resources.share_connect_link
import noteelus.composeapp.generated.resources.share_drive_add_collaborator
import noteelus.composeapp.generated.resources.share_drive_copy_link
import noteelus.composeapp.generated.resources.share_drive_enable_write
import noteelus.composeapp.generated.resources.share_drive_public_link
import noteelus.composeapp.generated.resources.share_drive_stop
import noteelus.composeapp.generated.resources.share_drive_submenu
import noteelus.composeapp.generated.resources.share_drive_switch_noteelus_ro
import noteelus.composeapp.generated.resources.share_drive_switch_noteelus_rw
import noteelus.composeapp.generated.resources.share_drive_switch_read_only
import noteelus.composeapp.generated.resources.share_drive_switch_universal
import noteelus.composeapp.generated.resources.share_drive_universal_link
import noteelus.composeapp.generated.resources.share_drive_write_link
import org.jetbrains.compose.resources.stringResource

@Composable
private fun driveShareEntries(
    existing: SharedOutEntity?,
    onCreateShare: (String) -> Unit,
    onAction: (ActionBarAction) -> Unit,
): List<NoteeMenuEntry> = buildList {
    if (existing == null) {
        add(
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.share_drive_universal_link),
                icon = ActionbarIconPack.World,
                onClick = { onCreateShare(SHARED_MODE_UNIVERSAL) },
            )
        )
        add(
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.share_drive_public_link),
                icon = ActionbarIconPack.Link,
                onClick = { onCreateShare(SHARED_MODE_READ_ONLY) },
            )
        )
        add(
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.share_drive_write_link),
                icon = ActionbarIconPack.Pencil,
                onClick = { onCreateShare(SHARED_MODE_READ_WRITE) },
            )
        )
    } else {
        add(
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.share_drive_copy_link),
                icon = ActionbarIconPack.Link,
                onClick = { onAction(ActionBarAction.CopyPublicShareUrl(existing.shareUrl)) },
            )
        )
        when (existing.accessMode) {
            SHARED_MODE_UNIVERSAL -> {
                add(
                    NoteeMenuEntry.Action(
                        label = stringResource(Res.string.share_drive_switch_noteelus_ro),
                        icon = ActionbarIconPack.Link,
                        onClick = { onAction(ActionBarAction.SetPublicShareMode(existing, SHARED_MODE_READ_ONLY)) },
                    )
                )
                add(
                    NoteeMenuEntry.Action(
                        label = stringResource(Res.string.share_drive_switch_noteelus_rw),
                        icon = ActionbarIconPack.Pencil,
                        onClick = { onAction(ActionBarAction.SetPublicShareMode(existing, SHARED_MODE_READ_WRITE)) },
                    )
                )
            }
            SHARED_MODE_READ_WRITE -> {
                add(
                    NoteeMenuEntry.Action(
                        label = stringResource(Res.string.share_drive_add_collaborator),
                        icon = ActionbarIconPack.LinkPlus,
                        onClick = { onAction(ActionBarAction.OpenAddCollaboratorDialog(existing)) },
                    )
                )
                add(
                    NoteeMenuEntry.Action(
                        label = stringResource(Res.string.share_drive_switch_read_only),
                        icon = ActionbarIconPack.Link,
                        onClick = { onAction(ActionBarAction.SetPublicShareMode(existing, SHARED_MODE_READ_ONLY)) },
                    )
                )
                add(
                    NoteeMenuEntry.Action(
                        label = stringResource(Res.string.share_drive_switch_universal),
                        icon = ActionbarIconPack.World,
                        onClick = { onAction(ActionBarAction.SetPublicShareMode(existing, SHARED_MODE_UNIVERSAL)) },
                    )
                )
            }
            else -> {
                add(
                    NoteeMenuEntry.Action(
                        label = stringResource(Res.string.share_drive_enable_write),
                        icon = ActionbarIconPack.Pencil,
                        onClick = { onAction(ActionBarAction.SetPublicShareMode(existing, SHARED_MODE_READ_WRITE)) },
                    )
                )
                add(
                    NoteeMenuEntry.Action(
                        label = stringResource(Res.string.share_drive_switch_universal),
                        icon = ActionbarIconPack.World,
                        onClick = { onAction(ActionBarAction.SetPublicShareMode(existing, SHARED_MODE_UNIVERSAL)) },
                    )
                )
            }
        }
        add(NoteeMenuEntry.Divider)
        add(
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.share_drive_stop),
                icon = ActionbarIconPack.Unlink,
                isDestructive = true,
                onClick = { onAction(ActionBarAction.StopPublicSharing(existing)) },
            )
        )
    }
}

/**
 * Entries for the Share button menu in DesktopActionBar and Mobile ActionPanel:
 * - Always offers local share / copy text (`ActionBarAction.ShareCurrentNote`)
 * - When signed in to Google Drive & note is shareable (plain, not read-only), groups Drive share actions in a dedicated submenu
 * - Always offers connecting an incoming public Drive link (works even without Google sign-in for read-only)
 */
@Composable
fun shareButtonMenuEntries(
    isDriveConnected: Boolean,
    canShareCurrentNote: Boolean,
    currentNoteOutShare: SharedOutEntity?,
    onAction: (ActionBarAction) -> Unit,
): List<NoteeMenuEntry> = buildList {
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.action_item_share_note),
            icon = ActionbarIconPack.Share,
            onClick = { onAction(ActionBarAction.ShareCurrentNote) },
        )
    )
    add(NoteeMenuEntry.Divider)
    if (isDriveConnected && canShareCurrentNote) {
        add(
            NoteeMenuEntry.SubMenu(
                label = stringResource(Res.string.share_drive_submenu),
                icon = ActionbarIconPack.World,
                entries = driveShareEntries(
                    existing = currentNoteOutShare,
                    onCreateShare = { mode -> onAction(ActionBarAction.ShareNotePublicly(mode)) },
                    onAction = onAction,
                ),
            )
        )
    }
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.share_connect_link),
            icon = ActionbarIconPack.LinkPlus,
            onClick = { onAction(ActionBarAction.OpenConnectSharedLinkDialog) },
        )
    )
}

/**
 * Explorer row public Drive share submenu. Returns emptyList() when Drive is not connected
 * (so offline/unauthenticated Explorer context menus remain clean and preserve existing test expectations).
 */
@Composable
fun explorerShareSubMenu(
    element: ExplorerElement,
    isDriveConnected: Boolean,
    sharedOutMap: Map<Pair<String, String>, SharedOutEntity>,
    onAction: (ActionBarAction) -> Unit,
): List<NoteeMenuEntry> {
    if (!isDriveConnected) return emptyList()
    if (element is ContainerElement && element.isEncrypted) return emptyList()
    val key = element.sharedOutKey()
    val existing = sharedOutMap[key]
    return listOf(
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.SubMenu(
            label = stringResource(Res.string.action_item_share_note),
            icon = ActionbarIconPack.Share,
            entries = driveShareEntries(
                existing = existing,
                onCreateShare = { mode -> onAction(ActionBarAction.ShareExplorerElementPublicly(element, mode)) },
                onAction = onAction,
            ),
        ),
    )
}
