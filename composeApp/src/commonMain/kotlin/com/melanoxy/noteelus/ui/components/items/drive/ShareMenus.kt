package com.melanoxy.noteelus.ui.components.items.drive

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.lan.LanPeer
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_MODE_READ_ONLY
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_MODE_READ_WRITE
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_MODE_UNIVERSAL
import com.melanoxy.noteelus.core.database.entities.drive.SharedOutEntity
import com.melanoxy.noteelus.ui.components.fileTree.ContainerElement
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerElement
import com.melanoxy.noteelus.ui.components.fileTree.sharedOutKey
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenu
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.components.space.lanSendToPeerSubMenu
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.LanWifi
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Link
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.LinkPlus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Mail
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Share
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Unlink
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.World
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.action_item_share_note
import com.melanoxy.noteelus.core.resources.lan_send_no_peers
import com.melanoxy.noteelus.core.resources.share_attachment_by_email
import com.melanoxy.noteelus.core.resources.share_attachment_menu
import com.melanoxy.noteelus.core.resources.share_by_email
import com.melanoxy.noteelus.core.resources.share_connect_link
import com.melanoxy.noteelus.core.resources.share_drive_add_collaborator
import com.melanoxy.noteelus.core.resources.share_drive_copy_link
import com.melanoxy.noteelus.core.resources.share_drive_enable_write
import com.melanoxy.noteelus.core.resources.share_drive_public_link
import com.melanoxy.noteelus.core.resources.share_drive_stop
import com.melanoxy.noteelus.core.resources.share_drive_submenu
import com.melanoxy.noteelus.core.resources.share_drive_switch_noteelus_ro
import com.melanoxy.noteelus.core.resources.share_drive_switch_noteelus_rw
import com.melanoxy.noteelus.core.resources.share_drive_switch_read_only
import com.melanoxy.noteelus.core.resources.share_drive_switch_universal
import com.melanoxy.noteelus.core.resources.share_drive_universal_link
import com.melanoxy.noteelus.core.resources.share_drive_write_link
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
 * Entries for the Share button menu in DesktopActionBar and on mobile:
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
    add(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.share_by_email),
            icon = ActionbarIconPack.Mail,
            onClick = { onAction(ActionBarAction.EmailCurrentNote) },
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
 * Explorer row share menu entries for notes, folders, and containers:
 * - Always offers native email sharing (`ActionBarAction.EmailExplorerElement`) for non-keychain, unlocked items.
 * - When Drive is connected on plain elements, wraps both Email and Drive actions in the single `Partager` submenu.
 * - When Drive is disconnected or on an unlocked encrypted container, shows the direct `Envoyer par e-mail…` action.
 */
@Composable
fun explorerShareSubMenu(
    element: ExplorerElement,
    isDriveConnected: Boolean,
    sharedOutMap: Map<Pair<String, String>, SharedOutEntity>,
    onAction: (ActionBarAction) -> Unit,
): List<NoteeMenuEntry> {
    if ((element is ContainerElement && (element.isKeychain || element.isLocked)) || element.container?.isKeychain == true) {
        return emptyList()
    }
    val emailEntry = NoteeMenuEntry.Action(
        label = stringResource(Res.string.share_by_email),
        icon = ActionbarIconPack.Mail,
        onClick = { onAction(ActionBarAction.EmailExplorerElement(element)) },
    )
    val canDriveShare = isDriveConnected && !(element is ContainerElement && element.isEncrypted)
    if (!canDriveShare) {
        return listOf(NoteeMenuEntry.Divider, emailEntry)
    }
    val key = element.sharedOutKey()
    val existing = sharedOutMap[key]
    return listOf(
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.SubMenu(
            label = stringResource(Res.string.action_item_share_note),
            icon = ActionbarIconPack.Share,
            entries = listOf(emailEntry, NoteeMenuEntry.Divider) + driveShareEntries(
                existing = existing,
                onCreateShare = { mode -> onAction(ActionBarAction.ShareExplorerElementPublicly(element, mode)) },
                onAction = onAction,
            ),
        ),
    )
}

/**
 * Consolidated "Share" menu entry for attachments and media items.
 * Combines native Email sharing and direct LAN peer sending behind a single entry point.
 */
@Composable
internal fun attachmentShareMenuEntry(
    lanPeers: List<LanPeer>,
    onEmail: (() -> Unit)?,
    onSendLanPeer: ((LanPeer) -> Unit)?,
): NoteeMenuEntry? {
    val activeLanSend = onSendLanPeer?.takeIf { lanPeers.isNotEmpty() }
    val lanSub = if (activeLanSend != null) lanSendToPeerSubMenu(lanPeers, onSelectPeer = activeLanSend) else null
    return when {
        onEmail != null && lanSub != null -> NoteeMenuEntry.SubMenu(
            label = stringResource(Res.string.share_attachment_menu),
            icon = ActionbarIconPack.Share,
            entries = listOf(
                NoteeMenuEntry.Action(
                    label = stringResource(Res.string.share_attachment_by_email),
                    icon = ActionbarIconPack.Mail,
                    onClick = onEmail,
                ),
                NoteeMenuEntry.Divider,
                lanSub,
            ),
        )
        onEmail != null -> NoteeMenuEntry.Action(
            label = stringResource(Res.string.share_attachment_by_email),
            icon = ActionbarIconPack.Mail,
            onClick = onEmail,
        )
        lanSub != null -> lanSub
        else -> null
    }
}

/**
 * Entries displayed when opening the Share choices menu on an attachment or media item.
 * Shows Email and LAN sharing (with a disabled hint row when no nearby LAN device is detected).
 */
@Composable
internal fun attachmentShareMenuEntries(
    lanPeers: List<LanPeer>,
    onEmail: (() -> Unit)?,
    onSendLanPeer: ((LanPeer) -> Unit)?,
): List<NoteeMenuEntry> = buildList {
    if (onEmail != null) {
        add(
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.share_attachment_by_email),
                icon = ActionbarIconPack.Mail,
                onClick = onEmail,
            )
        )
    }
    if (onSendLanPeer != null) {
        if (onEmail != null) add(NoteeMenuEntry.Divider)
        if (lanPeers.isNotEmpty()) {
            lanSendToPeerSubMenu(lanPeers, onSelectPeer = onSendLanPeer)?.let { add(it) }
        } else {
            add(
                NoteeMenuEntry.Action(
                    label = stringResource(Res.string.lan_send_no_peers),
                    icon = ActionbarIconPack.LanWifi,
                    isEnabled = false,
                    onClick = {},
                )
            )
        }
    }
}

/**
 * Compact icon button for attachment/media cards that always opens a Share choices menu
 * (Email + LAN peer sending).
 */
@Composable
internal fun AttachmentShareIconButton(
    lanPeers: List<LanPeer>,
    onEmail: (() -> Unit)?,
    onSendLanPeer: ((LanPeer) -> Unit)?,
    tint: Color,
    size: Dp = 26.dp,
    iconSize: Dp = 15.dp,
) {
    if (onEmail == null && onSendLanPeer == null) return
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        NoteeIconButton(
            icon = ActionbarIconPack.Share,
            onClick = { menuOpen = true },
            tooltip = Res.string.share_attachment_menu,
            size = size,
            iconSize = iconSize,
            tint = tint,
        )
        if (menuOpen) {
            NoteeMenu(
                expanded = true,
                onDismissRequest = { menuOpen = false },
                entries = attachmentShareMenuEntries(
                    lanPeers = lanPeers,
                    onEmail = onEmail,
                    onSendLanPeer = onSendLanPeer,
                ),
            )
        }
    }
}
