package com.melanoxy.noteelus.ui.components.fileTree

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.database.entities.note.mediaStorageMode
import com.melanoxy.noteelus.core.database.model.NoteMediaStorage
import com.melanoxy.noteelus.core.designsystem.icons.KeychainIcons
import com.melanoxy.noteelus.core.designsystem.icons.WhiteboardIcons
import com.melanoxy.noteelus.core.resources.whiteboard_insert_inline
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Box
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Cloud
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.CloudDownload
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.CloudOff
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.History
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Icons as ActionbarIcons
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.InfoCircle
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.keychain_container_type_keychain
import com.melanoxy.noteelus.core.resources.keychain_container_type_keychain_hint
import com.melanoxy.noteelus.core.resources.keychain_container_type_notes
import com.melanoxy.noteelus.core.resources.keychain_import_csv
import com.melanoxy.noteelus.core.resources.keychain_new_entry
import com.melanoxy.noteelus.core.resources.keychain_security_audit
import com.melanoxy.noteelus.data.lan.LanPeer
import com.melanoxy.noteelus.core.database.entities.drive.SharedOutEntity
import com.melanoxy.noteelus.ui.components.space.lanSendToPeerSubMenu
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.platform.InstalledBrowser
import com.melanoxy.noteelus.core.platform.LinkBrowserScope
import com.melanoxy.noteelus.core.designsystem.components.NoteeOutlinedTextField
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.drive.explorerShareSubMenu
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.components.items.menu.linkBrowserSubMenu
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlertTriangle
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ClipboardPaste
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Cut
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileSymlink
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Files
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FolderDown
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FolderPlus
import com.melanoxy.noteelus.data.notes.lock.SystemUnlockKind
import com.melanoxy.noteelus.ui.components.items.lock.methodName
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Fingerprint
import com.melanoxy.noteelus.core.resources.container_system_disable
import com.melanoxy.noteelus.core.resources.container_system_enable
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Palette
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FilesPlus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.SelectAll
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Bookmark
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.BookmarkFilled
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Key
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.LockOff
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.LockOpen
import com.melanoxy.noteelus.ui.components.items.actionBar.EncryptionAction
import com.melanoxy.noteelus.core.resources.container_change_password
import com.melanoxy.noteelus.core.resources.container_encrypt
import com.melanoxy.noteelus.core.resources.container_lock
import com.melanoxy.noteelus.core.resources.container_remove_encryption
import com.melanoxy.noteelus.core.resources.container_resume_encryption
import com.melanoxy.noteelus.core.resources.container_unlock
import com.melanoxy.noteelus.core.resources.explorer_menu_duplicate
import com.melanoxy.noteelus.core.resources.explorer_menu_select
import com.melanoxy.noteelus.core.resources.explorer_menu_delete_rows
import com.melanoxy.noteelus.core.resources.tab_menu_add_favourite
import com.melanoxy.noteelus.core.resources.tab_menu_remove_favourite
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.FilePlus2
import com.melanoxy.noteelus.core.designsystem.settings.SettingsAccentDots
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.accentColorOf
import com.melanoxy.noteelus.core.designsystem.theme.containerSwatchOf
import kotlinx.coroutines.flow.MutableStateFlow
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.container_color_grey
import com.melanoxy.noteelus.core.resources.explorer_menu_color
import com.melanoxy.noteelus.core.resources.explorer_menu_details
import com.melanoxy.noteelus.core.resources.explorer_menu_drive_storage
import com.melanoxy.noteelus.core.resources.explorer_menu_icon
import com.melanoxy.noteelus.core.resources.explorer_menu_new_note
import com.melanoxy.noteelus.core.resources.explorer_menu_restore_previous_version
import com.melanoxy.noteelus.core.resources.note_storage_download_all_local
import com.melanoxy.noteelus.core.resources.note_storage_free_local
import com.melanoxy.noteelus.core.resources.note_storage_local
import com.melanoxy.noteelus.core.resources.note_storage_online_only
import com.melanoxy.noteelus.core.resources.note_storage_online_only_large
import com.melanoxy.noteelus.core.resources.explorer_tool_copy
import com.melanoxy.noteelus.core.resources.explorer_tool_cut
import com.melanoxy.noteelus.core.resources.explorer_tool_delete
import com.melanoxy.noteelus.core.resources.explorer_tool_new_folder
import com.melanoxy.noteelus.core.resources.explorer_tool_paste
import com.melanoxy.noteelus.core.resources.explorer_tool_rename
import com.melanoxy.noteelus.core.resources.dialog_box_hint_container_name
import com.melanoxy.noteelus.core.resources.settings_accent_blue
import com.melanoxy.noteelus.core.resources.settings_accent_coral
import com.melanoxy.noteelus.core.resources.settings_accent_gold
import com.melanoxy.noteelus.core.resources.settings_accent_green
import com.melanoxy.noteelus.core.resources.settings_accent_violet
import com.melanoxy.noteelus.core.resources.space_copy_to
import com.melanoxy.noteelus.core.resources.space_move_to
import org.jetbrains.compose.resources.stringResource

@Composable
private fun crossSpaceMenuEntries(
    element: ExplorerElement,
    spaces: List<SpaceEntity>,
    activeSpaceId: Long?,
    defaultAccent: AccentColor = AccentColor.Coral,
    allowCopy: Boolean,
    onAction: (ActionBarAction) -> Unit,
): List<NoteeMenuEntry> {
    val others = spaces.withIndex().filter { (_, s) -> s.id != activeSpaceId }
    if (others.isEmpty()) return emptyList()
    return buildList {
        add(NoteeMenuEntry.Divider)
        add(
            NoteeMenuEntry.SubMenu(
                label = stringResource(Res.string.space_move_to),
                icon = ActionbarIconPack.FolderDown,
                entries = others.map { (idx, space) ->
                    NoteeMenuEntry.Action(
                        label = "${idx + 1}  ${space.name}",
                        dotColor = accentColorOf(space.accentColor ?: defaultAccent),
                    ) {
                        onAction(ActionBarAction.MoveElementToSpace(element, space.id))
                    }
                },
            )
        )
        if (allowCopy) {
            add(
                NoteeMenuEntry.SubMenu(
                    label = stringResource(Res.string.space_copy_to),
                    icon = ActionbarIconPack.Files,
                    entries = others.map { (idx, space) ->
                        NoteeMenuEntry.Action(
                            label = "${idx + 1}  ${space.name}",
                            dotColor = accentColorOf(space.accentColor ?: defaultAccent),
                        ) {
                            onAction(ActionBarAction.CopyElementToSpace(element, space.id))
                        }
                    },
                )
            )
        }
    }
}

// The colours a container can take, in ContainerColor's order, each with its name
@Composable
fun containerSwatches(): List<Pair<Color, String>> = ContainerColor.entries.map { color ->
    containerSwatchOf(color) to stringResource(
        when (color) {
            ContainerColor.Coral -> Res.string.settings_accent_coral
            ContainerColor.Blue -> Res.string.settings_accent_blue
            ContainerColor.Green -> Res.string.settings_accent_green
            ContainerColor.Violet -> Res.string.settings_accent_violet
            ContainerColor.Gold -> Res.string.settings_accent_gold
            ContainerColor.Grey -> Res.string.container_color_grey
            is ContainerColor.Custom -> Res.string.container_color_grey
        }
    )
}

// Nouveau conteneur's dialog: optional Notes | Trousseau toggle, the name, then the colour dots under it
@Composable
fun ContainerNameAndColorFields(
    name: MutableStateFlow<String>,
    color: MutableStateFlow<ContainerColor>,
    isKeychain: MutableStateFlow<Boolean>? = null,
) {
    val chosen by color.collectAsState()
    val keychainSelected = isKeychain?.collectAsState()?.value ?: false
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (isKeychain != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(CornerShapeInSize))
                    .background(Notee.colors.insetBg)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ContainerTypePill(
                    label = stringResource(Res.string.keychain_container_type_notes),
                    icon = ActionbarIconPack.Box,
                    selected = !keychainSelected,
                    onClick = { isKeychain.value = false },
                    modifier = Modifier.weight(1f),
                )
                ContainerTypePill(
                    label = stringResource(Res.string.keychain_container_type_keychain),
                    icon = KeychainIcons.ShieldKey,
                    selected = keychainSelected,
                    onClick = { isKeychain.value = true },
                    modifier = Modifier.weight(1f),
                )
            }
            if (keychainSelected) {
                Text(
                    text = stringResource(Res.string.keychain_container_type_keychain_hint),
                    style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                )
            }
        }
        NoteeOutlinedTextField(
            textFieldValueMutableStateFlow = name,
            labelResourceId = Res.string.dialog_box_hint_container_name,
        )
        Column(Modifier.padding(top = MediumPadding)) {
            SettingsAccentDots(
                swatches = containerSwatches(),
                selectedIndex = ContainerColor.entries.indexOf(chosen),
                onSelect = { color.value = ContainerColor.entries[it] },
                selectedCustomHex = (chosen as? ContainerColor.Custom)?.hex,
                onSelectCustomHex = { color.value = ContainerColor.Custom(it) },
            )
        }
    }
}

@Composable
private fun ContainerTypePill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected) Notee.colors.dialogBg else Color.Transparent
    val borderColor = if (selected) Notee.colors.accent.copy(alpha = 0.55f) else Color.Transparent
    val contentColor = if (selected) Notee.colors.text else Notee.colors.textMuted
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) Notee.colors.accent else Notee.colors.textMuted,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = contentColor,
            ),
            maxLines = 1,
        )
    }
}

// What a container's menu offers of the encryption: whether this system can encrypt (not iOS),
// the files « Arrêter » left, by container uuid, for « Reprendre le chiffrement (12 fichiers) »,
// and whether OS biometric/system unlock can be toggled on open containers
data class ExplorerEncryption(
    val canEncrypt: Boolean,
    val filesPaused: Map<String, Int> = emptyMap(),
    val systemKind: SystemUnlockKind? = null,
    val biometricContainers: Set<String> = emptySet(),
)

// The menu of a row, on a right click or a long press: what the row can do. Each entry acts on
// that row, whatever the highlight was before
@Composable
fun explorerMenuEntries(
    element: ExplorerElement,
    hasSomethingToPaste: Boolean,
    onAction: (ActionBarAction) -> Unit,
    onSelect: (() -> Unit)? = null,
    // null where the app has no vault: no entry of the encryption
    encryption: ExplorerEncryption? = null,
    spaces: List<SpaceEntity> = emptyList(),
    activeSpaceId: Long? = null,
    defaultAccent: AccentColor = AccentColor.Coral,
    isDriveConnected: Boolean = false,
    sharedOutMap: Map<Pair<String, String>, SharedOutEntity> = emptyMap(),
    installedBrowsers: List<InstalledBrowser> = emptyList(),
    linkBrowserOverrides: Map<String, String> = emptyMap(),
    spaceUuid: String? = null,
    hasPreviousVersion: Boolean = false,
    lanPeers: List<LanPeer> = emptyList(),
): List<NoteeMenuEntry> {
    fun on(action: ActionBarAction): () -> Unit = {
        onAction(ActionBarAction.ExplorerHighlightChanged(element))
        onAction(action)
    }
    if (element is ContainerElement && element.isEncrypted) {
        return encryptedContainerMenuEntries(
            element = element,
            hasSomethingToPaste = hasSomethingToPaste,
            onAction = onAction,
            onSelect = onSelect,
            encryption = encryption,
            spaces = spaces,
            activeSpaceId = activeSpaceId,
            defaultAccent = defaultAccent,
            isDriveConnected = isDriveConnected,
            sharedOutMap = sharedOutMap,
            installedBrowsers = installedBrowsers,
            linkBrowserOverrides = linkBrowserOverrides,
            spaceUuid = spaceUuid,
        )
    }
    val rename = NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_rename), ActionbarIconPack.Pencil, onClick = on(ActionBarAction.EditExplorerSelectedItem))
    val newNoteLabel = if (element.container?.isKeychain == true) {
        stringResource(Res.string.keychain_new_entry)
    } else {
        stringResource(Res.string.explorer_menu_new_note)
    }
    val newNote = NoteeMenuEntry.Action(
        newNoteLabel,
        if (element.container?.isKeychain == true) KeychainIcons.ShieldKey else NoteeIconPack.FilePlus2,
        onClick = on(ActionBarAction.CreateNewNoteIn(element.notePlace)),
    )
    val newWhiteboard: NoteeMenuEntry? = if (element.container?.isKeychain == true) null else NoteeMenuEntry.Action(
        stringResource(Res.string.whiteboard_insert_inline),
        WhiteboardIcons.Whiteboard,
        onClick = on(ActionBarAction.CreateNewWhiteboardIn(element.notePlace)),
    )
    val clipboard = listOf(
        NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_copy), ActionbarIconPack.Files, onClick = on(ActionBarAction.CopyExplorerSelectedItem)),
        NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_cut), ActionbarIconPack.Cut, onClick = on(ActionBarAction.CutExplorerSelectedItem)),
        NoteeMenuEntry.Action(
            stringResource(Res.string.explorer_tool_paste), ActionbarIconPack.ClipboardPaste,
            isEnabled = hasSomethingToPaste, onClick = on(ActionBarAction.PasteExplorerSelectedItem),
        ),
    )
    val delete = NoteeMenuEntry.Action(
        stringResource(Res.string.explorer_tool_delete), ActionbarIconPack.Trash,
        isDestructive = true, onClick = on(ActionBarAction.DeleteExplorerSelectedItem),
    )
    val linkBrowserEntry: NoteeMenuEntry.SubMenu? = when (element) {
        is ContainerElement -> linkBrowserSubMenu(
            scope = LinkBrowserScope.CONTAINER,
            nodeUuid = element.containerEntity.uuid,
            installedBrowsers = installedBrowsers,
            overrides = linkBrowserOverrides,
            spaceUuid = spaceUuid,
            onSelect = { choice ->
                onAction(ActionBarAction.SetLinkBrowser(LinkBrowserScope.CONTAINER, element.containerEntity.uuid, choice))
            },
        )
        is FolderElement -> linkBrowserSubMenu(
            scope = LinkBrowserScope.FOLDER,
            nodeUuid = element.folderEntity.uuid,
            installedBrowsers = installedBrowsers,
            overrides = linkBrowserOverrides,
            containerUuid = element.container?.uuid,
            spaceUuid = spaceUuid,
            onSelect = { choice ->
                onAction(ActionBarAction.SetLinkBrowser(LinkBrowserScope.FOLDER, element.folderEntity.uuid, choice))
            },
        )
        is NoteElement -> linkBrowserSubMenu(
            scope = LinkBrowserScope.NOTE,
            nodeUuid = element.noteEntity.uuid,
            installedBrowsers = installedBrowsers,
            overrides = linkBrowserOverrides,
            folderUuid = element.folderEntity?.uuid,
            containerUuid = element.container?.uuid,
            spaceUuid = spaceUuid,
            onSelect = { choice ->
                onAction(ActionBarAction.SetLinkBrowser(LinkBrowserScope.NOTE, element.noteEntity.uuid, choice))
            },
        )
    }
    val own: List<NoteeMenuEntry> = when (element) {
        is ContainerElement -> listOfNotNull(
            rename,
            NoteeMenuEntry.Swatches(
                label = stringResource(Res.string.explorer_menu_color),
                icon = ActionbarIconPack.Palette,
                swatches = containerSwatches(),
                selectedIndex = ContainerColor.entries.indexOf(element.containerEntity.color),
                onSelect = { onAction(ActionBarAction.SetContainerColor(element.id, ContainerColor.entries[it])) },
                selectedCustomHex = (element.containerEntity.color as? ContainerColor.Custom)?.hex,
                onSelectCustomHex = { onAction(ActionBarAction.SetContainerColor(element.id, ContainerColor.Custom(it))) },
            ),
            linkBrowserEntry,
            NoteeMenuEntry.Divider,
            NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_new_folder), ActionbarIconPack.FolderPlus, onClick = on(ActionBarAction.CreateNewFolder)),
            newNote,
            newWhiteboard,
        )
        is FolderElement -> listOfNotNull(rename, linkBrowserEntry, NoteeMenuEntry.Divider, newNote, newWhiteboard)
        // Dupliquer: a copy of the note beside it, in one go
        is NoteElement -> buildList {
            add(rename)
            add(NoteeMenuEntry.Action(stringResource(Res.string.explorer_menu_icon), ActionbarIconPack.ActionbarIcons, onClick = on(ActionBarAction.OpenNoteIconPicker(listOf(element.id)))))
            add(NoteeMenuEntry.Action(stringResource(Res.string.explorer_menu_duplicate), ActionbarIconPack.FilesPlus, onClick = on(ActionBarAction.DuplicateNote(element.id))))
            add(NoteeMenuEntry.Action(stringResource(Res.string.explorer_menu_details), ActionbarIconPack.InfoCircle, onClick = on(ActionBarAction.OpenNoteDetails(element.id))))
            if (hasPreviousVersion) {
                add(
                    NoteeMenuEntry.Action(
                        stringResource(Res.string.explorer_menu_restore_previous_version),
                        ActionbarIconPack.History,
                        onClick = on(ActionBarAction.RestorePreviousNoteVersion(element.id)),
                    )
                )
            }
            if (linkBrowserEntry != null) add(linkBrowserEntry)
            if (isDriveConnected) {
                val mode = element.noteEntity.mediaStorageMode
                add(
                    NoteeMenuEntry.SubMenu(
                        label = stringResource(Res.string.explorer_menu_drive_storage),
                        icon = ActionbarIconPack.Cloud,
                        entries = listOf(
                            NoteeMenuEntry.Action(
                                label = stringResource(Res.string.note_storage_local),
                                icon = if (mode == NoteMediaStorage.LOCAL) Icons.Filled.Check else null,
                                iconTint = if (mode == NoteMediaStorage.LOCAL) Notee.colors.accent else null,
                                onClick = { onAction(ActionBarAction.SetNoteMediaStorage(element.id, NoteMediaStorage.LOCAL)) },
                            ),
                            NoteeMenuEntry.Action(
                                label = stringResource(Res.string.note_storage_online_only_large),
                                icon = if (mode == NoteMediaStorage.ONLINE_ONLY_LARGE) Icons.Filled.Check else null,
                                iconTint = if (mode == NoteMediaStorage.ONLINE_ONLY_LARGE) Notee.colors.accent else null,
                                onClick = { onAction(ActionBarAction.SetNoteMediaStorage(element.id, NoteMediaStorage.ONLINE_ONLY_LARGE)) },
                            ),
                            NoteeMenuEntry.Action(
                                label = stringResource(Res.string.note_storage_online_only),
                                icon = if (mode == NoteMediaStorage.ONLINE_ONLY) Icons.Filled.Check else null,
                                iconTint = if (mode == NoteMediaStorage.ONLINE_ONLY) Notee.colors.accent else null,
                                onClick = { onAction(ActionBarAction.SetNoteMediaStorage(element.id, NoteMediaStorage.ONLINE_ONLY)) },
                            ),
                            NoteeMenuEntry.Divider,
                            NoteeMenuEntry.Action(
                                label = stringResource(Res.string.note_storage_free_local),
                                icon = ActionbarIconPack.CloudOff,
                                onClick = { onAction(ActionBarAction.SetNoteMediaStorage(element.id, NoteMediaStorage.ONLINE_ONLY)) },
                            ),
                            NoteeMenuEntry.Action(
                                label = stringResource(Res.string.note_storage_download_all_local),
                                icon = ActionbarIconPack.CloudDownload,
                                onClick = { onAction(ActionBarAction.SetNoteMediaStorage(element.id, NoteMediaStorage.LOCAL)) },
                            ),
                        ),
                    )
                )
            }
        }
    }
    // A finger has no Cmd key: Sélectionner starts the selection of several rows with this one
    val select = if (onSelect == null) emptyList() else listOf(
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.Action(stringResource(Res.string.explorer_menu_select), ActionbarIconPack.SelectAll, onClick = onSelect),
    )
    // A plain container can be encrypted, where the system has the cipher: the group just before Supprimer
    val encrypt = if (element is ContainerElement && encryption?.canEncrypt == true) listOf(
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.Action(
            stringResource(Res.string.container_encrypt), ActionbarIconPack.Lock,
            onClick = on(ActionBarAction.ContainerEncryption(element.containerEntity, EncryptionAction.Encrypt)),
        ),
    ) else emptyList()
    val crossSpace = crossSpaceMenuEntries(element, spaces, activeSpaceId, defaultAccent = defaultAccent, allowCopy = true, onAction = onAction)
    val shareDrive = explorerShareSubMenu(element, isDriveConnected = isDriveConnected, sharedOutMap = sharedOutMap, onAction = onAction)
    val lanSend = if (
        element is NoteElement &&
        element.container?.isKeychain != true &&
        lanPeers.isNotEmpty()
    ) {
        val sub = lanSendToPeerSubMenu(lanPeers) { peer ->
            onAction(ActionBarAction.SendNoteToLanPeer(element.id, peer))
        }
        if (sub != null) {
            (if (shareDrive.isEmpty()) listOf(NoteeMenuEntry.Divider) else emptyList()) + sub
        } else emptyList()
    } else emptyList()
    return own + NoteeMenuEntry.Divider + clipboard + crossSpace + shareDrive + lanSend + select + encrypt + NoteeMenuEntry.Divider + delete
}

// An encrypted container's menu (§7). Open: as a container's, without Copier (a copy would need a
// key of its own), and the encryption's group before Supprimer. Locked: Déverrouiller first, then
// what its name, its colour and its key file allow, nothing of what it holds
@Composable
private fun encryptedContainerMenuEntries(
    element: ContainerElement,
    hasSomethingToPaste: Boolean,
    onAction: (ActionBarAction) -> Unit,
    onSelect: (() -> Unit)?,
    encryption: ExplorerEncryption?,
    spaces: List<SpaceEntity> = emptyList(),
    activeSpaceId: Long? = null,
    defaultAccent: AccentColor = AccentColor.Coral,
    isDriveConnected: Boolean = false,
    sharedOutMap: Map<Pair<String, String>, SharedOutEntity> = emptyMap(),
    installedBrowsers: List<InstalledBrowser> = emptyList(),
    linkBrowserOverrides: Map<String, String> = emptyMap(),
    spaceUuid: String? = null,
    hasPreviousVersion: Boolean = false,
): List<NoteeMenuEntry> {
    fun on(action: ActionBarAction): () -> Unit = {
        onAction(ActionBarAction.ExplorerHighlightChanged(element))
        onAction(action)
    }
    fun encryption(action: EncryptionAction) = on(ActionBarAction.ContainerEncryption(element.containerEntity, action))
    val rename = NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_rename), ActionbarIconPack.Pencil, onClick = on(ActionBarAction.EditExplorerSelectedItem))
    val color = NoteeMenuEntry.Swatches(
        label = stringResource(Res.string.explorer_menu_color),
        icon = ActionbarIconPack.Palette,
        swatches = containerSwatches(),
        selectedIndex = ContainerColor.entries.indexOf(element.containerEntity.color),
        onSelect = { onAction(ActionBarAction.SetContainerColor(element.id, ContainerColor.entries[it])) },
        selectedCustomHex = (element.containerEntity.color as? ContainerColor.Custom)?.hex,
        onSelectCustomHex = { onAction(ActionBarAction.SetContainerColor(element.id, ContainerColor.Custom(it))) },
    )
    val changePassword = NoteeMenuEntry.Action(stringResource(Res.string.container_change_password), ActionbarIconPack.Key, onClick = encryption(EncryptionAction.ChangePassword))
    val removeEncryption = NoteeMenuEntry.Action(stringResource(Res.string.container_remove_encryption), ActionbarIconPack.LockOff, onClick = encryption(EncryptionAction.RemoveEncryption))
    val delete = NoteeMenuEntry.Action(
        stringResource(Res.string.explorer_tool_delete), ActionbarIconPack.Trash,
        isDestructive = true, onClick = on(ActionBarAction.DeleteExplorerSelectedItem),
    )
    val moveContainer = crossSpaceMenuEntries(element, spaces, activeSpaceId, defaultAccent = defaultAccent, allowCopy = false, onAction = onAction)
    if (element.isLocked) return listOfNotNull(
        NoteeMenuEntry.Action(stringResource(Res.string.container_unlock), ActionbarIconPack.LockOpen, onClick = encryption(EncryptionAction.Unlock)),
        NoteeMenuEntry.Divider,
        rename, color,
        NoteeMenuEntry.Divider,
        changePassword,
        if (element.isKeychain) null else removeEncryption,
    ) + moveContainer + listOf(
        NoteeMenuEntry.Divider,
        delete,
    )
    val paused = encryption?.filesPaused?.get(element.containerEntity.uuid)
    val systemKind = encryption?.systemKind
    val hasSystemUnlock = systemKind != null && encryption.biometricContainers.any { it.equals(element.containerEntity.uuid, ignoreCase = true) }
    val systemEntry = systemKind?.let { kind ->
        val method = stringResource(kind.methodName)
        if (hasSystemUnlock) {
            NoteeMenuEntry.Action(stringResource(Res.string.container_system_disable, method), ActionbarIconPack.Fingerprint, onClick = encryption(EncryptionAction.DisableSystemUnlock))
        } else {
            NoteeMenuEntry.Action(stringResource(Res.string.container_system_enable, method), ActionbarIconPack.Fingerprint, onClick = encryption(EncryptionAction.EnableSystemUnlock))
        }
    }
    val select = if (onSelect == null) emptyList() else listOf(
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.Action(stringResource(Res.string.explorer_menu_select), ActionbarIconPack.SelectAll, onClick = onSelect),
    )
    val newEntryItem = if (element.isKeychain) {
        NoteeMenuEntry.Action(
            stringResource(Res.string.keychain_new_entry),
            KeychainIcons.ShieldKey,
            onClick = { onAction(ActionBarAction.CreateKeychainEntryIn(element.id)) },
        )
    } else {
        NoteeMenuEntry.Action(
            stringResource(Res.string.explorer_menu_new_note),
            NoteeIconPack.FilePlus2,
            onClick = on(ActionBarAction.CreateNewNoteIn(element.notePlace)),
        )
    }
    val newWhiteboardItem: NoteeMenuEntry? = if (element.isKeychain) null else NoteeMenuEntry.Action(
        stringResource(Res.string.whiteboard_insert_inline),
        WhiteboardIcons.Whiteboard,
        onClick = on(ActionBarAction.CreateNewWhiteboardIn(element.notePlace)),
    )
    val keychainTools = if (element.isKeychain) listOf(
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.Action(
            stringResource(Res.string.keychain_security_audit),
            KeychainIcons.SecurityAudit,
            onClick = { onAction(ActionBarAction.OpenKeychainAudit(element.id)) },
        ),
        NoteeMenuEntry.Action(
            stringResource(Res.string.keychain_import_csv),
            ActionbarIconPack.FileSymlink,
            onClick = { onAction(ActionBarAction.ImportKeychainCsv(element.id)) },
        ),
    ) else emptyList()
    val linkBrowserEntry = linkBrowserSubMenu(
        scope = LinkBrowserScope.CONTAINER,
        nodeUuid = element.containerEntity.uuid,
        installedBrowsers = installedBrowsers,
        overrides = linkBrowserOverrides,
        spaceUuid = spaceUuid,
        onSelect = { choice ->
            onAction(ActionBarAction.SetLinkBrowser(LinkBrowserScope.CONTAINER, element.containerEntity.uuid, choice))
        },
    )
    val shareEmail = explorerShareSubMenu(element, isDriveConnected = false, sharedOutMap = emptyMap(), onAction = onAction)
    return listOfNotNull(
        rename, color, linkBrowserEntry,
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_new_folder), ActionbarIconPack.FolderPlus, onClick = on(ActionBarAction.CreateNewFolder)),
        newEntryItem,
        newWhiteboardItem,
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_cut), ActionbarIconPack.Cut, onClick = on(ActionBarAction.CutExplorerSelectedItem)),
        NoteeMenuEntry.Action(
            stringResource(Res.string.explorer_tool_paste), ActionbarIconPack.ClipboardPaste,
            isEnabled = hasSomethingToPaste, onClick = on(ActionBarAction.PasteExplorerSelectedItem),
        ),
    ) + keychainTools + moveContainer + shareEmail + select + listOfNotNull(
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.Action(stringResource(Res.string.container_lock), ActionbarIconPack.Lock, onClick = encryption(EncryptionAction.Lock)),
        systemEntry,
        changePassword,
        if (element.isKeychain) null else removeEncryption,
        paused?.let {
            NoteeMenuEntry.Action(stringResource(Res.string.container_resume_encryption, it), ActionbarIconPack.Lock, onClick = encryption(EncryptionAction.ResumeEncryption))
        },
        NoteeMenuEntry.Divider,
        delete,
    )
}

// The menu of several rows selected together: what applies to all of them, and how many. Favourites
// only when they are all notes; Ajouter while one of them is not a favourite yet. Renommer, Coller and
// what makes something new act on one row and are left out
@Composable
fun explorerSelectionMenuEntries(
    rows: List<ExplorerElement>,
    onAction: (ActionBarAction) -> Unit,
): List<NoteeMenuEntry> {
    val notes = rows.filterIsInstance<NoteElement>()
    val favourites = if (notes.size != rows.size || notes.isEmpty()) emptyList() else {
        val addsThem = notes.any { !it.isFavorite }
        listOf(
            NoteeMenuEntry.Action(
                stringResource(Res.string.explorer_menu_icon),
                ActionbarIconPack.ActionbarIcons,
                onClick = { onAction(ActionBarAction.OpenNoteIconPicker(notes.map { it.id })) },
            ),
            NoteeMenuEntry.Action(
                stringResource(if (addsThem) Res.string.tab_menu_add_favourite else Res.string.tab_menu_remove_favourite),
                if (addsThem) ActionbarIconPack.Bookmark else ActionbarIconPack.BookmarkFilled,
                onClick = { onAction(ActionBarAction.SetFavouriteExplorerSelection(addsThem)) },
            ),
            NoteeMenuEntry.Divider,
        )
    }
    return favourites + listOf(
        NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_copy), ActionbarIconPack.Files, onClick = { onAction(ActionBarAction.CopyExplorerSelectedItem) }),
        NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_cut), ActionbarIconPack.Cut, onClick = { onAction(ActionBarAction.CutExplorerSelectedItem) }),
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.Action(
            stringResource(Res.string.explorer_menu_delete_rows, explorerRowsCount(rows)), ActionbarIconPack.Trash,
            isDestructive = true, onClick = { onAction(ActionBarAction.DeleteExplorerSelectedItem) },
        ),
    )
}
