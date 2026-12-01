package com.melanoxy.noteelus.ui.components.fileTree

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.melanoxy.noteelus.data.local.domain.entities.drive.SharedOutEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.ui.components.items.NoteeOutlinedTextField
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.drive.explorerShareSubMenu
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ClipboardPaste
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Cut
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Files
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FolderDown
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FolderPlus
import com.melanoxy.noteelus.data.lock.SystemUnlockKind
import com.melanoxy.noteelus.ui.components.items.lock.methodName
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Fingerprint
import noteelus.composeapp.generated.resources.container_system_disable
import noteelus.composeapp.generated.resources.container_system_enable
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Palette
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FilesPlus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.SelectAll
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Bookmark
import com.melanoxy.noteelus.ui.icons.actionbariconpack.BookmarkFilled
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Key
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.ui.icons.actionbariconpack.LockOff
import com.melanoxy.noteelus.ui.icons.actionbariconpack.LockOpen
import com.melanoxy.noteelus.ui.components.items.actionBar.EncryptionAction
import noteelus.composeapp.generated.resources.container_change_password
import noteelus.composeapp.generated.resources.container_encrypt
import noteelus.composeapp.generated.resources.container_lock
import noteelus.composeapp.generated.resources.container_remove_encryption
import noteelus.composeapp.generated.resources.container_resume_encryption
import noteelus.composeapp.generated.resources.container_unlock
import noteelus.composeapp.generated.resources.explorer_menu_duplicate
import noteelus.composeapp.generated.resources.explorer_menu_select
import noteelus.composeapp.generated.resources.explorer_menu_delete_rows
import noteelus.composeapp.generated.resources.tab_menu_add_favourite
import noteelus.composeapp.generated.resources.tab_menu_remove_favourite
import com.melanoxy.noteelus.ui.icons.noteeiconpack.FilePlus2
import com.melanoxy.noteelus.ui.screens.settings.SettingsAccentDots
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.accentColorOf
import com.melanoxy.noteelus.ui.theme.containerSwatchOf
import kotlinx.coroutines.flow.MutableStateFlow
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.container_color_grey
import noteelus.composeapp.generated.resources.explorer_menu_color
import noteelus.composeapp.generated.resources.explorer_menu_new_note
import noteelus.composeapp.generated.resources.explorer_tool_copy
import noteelus.composeapp.generated.resources.explorer_tool_cut
import noteelus.composeapp.generated.resources.explorer_tool_delete
import noteelus.composeapp.generated.resources.explorer_tool_new_folder
import noteelus.composeapp.generated.resources.explorer_tool_paste
import noteelus.composeapp.generated.resources.explorer_tool_rename
import noteelus.composeapp.generated.resources.dialog_box_hint_container_name
import noteelus.composeapp.generated.resources.settings_accent_blue
import noteelus.composeapp.generated.resources.settings_accent_coral
import noteelus.composeapp.generated.resources.settings_accent_gold
import noteelus.composeapp.generated.resources.settings_accent_green
import noteelus.composeapp.generated.resources.settings_accent_violet
import noteelus.composeapp.generated.resources.space_copy_to
import noteelus.composeapp.generated.resources.space_move_to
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
        }
    )
}

// Nouveau conteneur's dialog: the name, then the colour dots under it
@Composable
fun ContainerNameAndColorFields(name: MutableStateFlow<String>, color: MutableStateFlow<ContainerColor>) {
    val chosen by color.collectAsState()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        NoteeOutlinedTextField(
            textFieldValueMutableStateFlow = name,
            labelResourceId = Res.string.dialog_box_hint_container_name,
        )
        Column(Modifier.padding(top = MediumPadding)) {
            SettingsAccentDots(containerSwatches(), ContainerColor.entries.indexOf(chosen)) { color.value = ContainerColor.entries[it] }
        }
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
): List<NoteeMenuEntry> {
    fun on(action: ActionBarAction): () -> Unit = {
        onAction(ActionBarAction.ExplorerHighlightChanged(element))
        onAction(action)
    }
    if (element is ContainerElement && element.isEncrypted) return encryptedContainerMenuEntries(element, hasSomethingToPaste, onAction, onSelect, encryption, spaces, activeSpaceId, defaultAccent)
    val rename = NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_rename), ActionbarIconPack.Pencil, onClick = on(ActionBarAction.EditExplorerSelectedItem))
    val newNote = NoteeMenuEntry.Action(
        stringResource(Res.string.explorer_menu_new_note), NoteeIconPack.FilePlus2,
        onClick = on(ActionBarAction.CreateNewNoteIn(element.notePlace)),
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
    val own: List<NoteeMenuEntry> = when (element) {
        is ContainerElement -> listOf(
            rename,
            NoteeMenuEntry.Swatches(
                label = stringResource(Res.string.explorer_menu_color),
                icon = ActionbarIconPack.Palette,
                swatches = containerSwatches(),
                selectedIndex = ContainerColor.entries.indexOf(element.containerEntity.color),
                onSelect = { onAction(ActionBarAction.SetContainerColor(element.id, ContainerColor.entries[it])) },
            ),
            NoteeMenuEntry.Divider,
            NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_new_folder), ActionbarIconPack.FolderPlus, onClick = on(ActionBarAction.CreateNewFolder)),
            newNote,
        )
        is FolderElement -> listOf(rename, NoteeMenuEntry.Divider, newNote)
        // Dupliquer: a copy of the note beside it, in one go
        is NoteElement -> listOf(
            rename,
            NoteeMenuEntry.Action(stringResource(Res.string.explorer_menu_duplicate), ActionbarIconPack.FilesPlus, onClick = on(ActionBarAction.DuplicateNote(element.id))),
        )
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
    return own + NoteeMenuEntry.Divider + clipboard + crossSpace + shareDrive + select + encrypt + NoteeMenuEntry.Divider + delete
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
    )
    val changePassword = NoteeMenuEntry.Action(stringResource(Res.string.container_change_password), ActionbarIconPack.Key, onClick = encryption(EncryptionAction.ChangePassword))
    val removeEncryption = NoteeMenuEntry.Action(stringResource(Res.string.container_remove_encryption), ActionbarIconPack.LockOff, onClick = encryption(EncryptionAction.RemoveEncryption))
    val delete = NoteeMenuEntry.Action(
        stringResource(Res.string.explorer_tool_delete), ActionbarIconPack.Trash,
        isDestructive = true, onClick = on(ActionBarAction.DeleteExplorerSelectedItem),
    )
    val moveContainer = crossSpaceMenuEntries(element, spaces, activeSpaceId, defaultAccent = defaultAccent, allowCopy = false, onAction = onAction)
    if (element.isLocked) return listOf(
        NoteeMenuEntry.Action(stringResource(Res.string.container_unlock), ActionbarIconPack.LockOpen, onClick = encryption(EncryptionAction.Unlock)),
        NoteeMenuEntry.Divider,
        rename, color,
        NoteeMenuEntry.Divider,
        changePassword,
        removeEncryption,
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
    return listOf(
        rename, color,
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_new_folder), ActionbarIconPack.FolderPlus, onClick = on(ActionBarAction.CreateNewFolder)),
        NoteeMenuEntry.Action(stringResource(Res.string.explorer_menu_new_note), NoteeIconPack.FilePlus2, onClick = on(ActionBarAction.CreateNewNoteIn(element.notePlace))),
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_cut), ActionbarIconPack.Cut, onClick = on(ActionBarAction.CutExplorerSelectedItem)),
        NoteeMenuEntry.Action(
            stringResource(Res.string.explorer_tool_paste), ActionbarIconPack.ClipboardPaste,
            isEnabled = hasSomethingToPaste, onClick = on(ActionBarAction.PasteExplorerSelectedItem),
        ),
    ) + moveContainer + select + listOfNotNull(
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.Action(stringResource(Res.string.container_lock), ActionbarIconPack.Lock, onClick = encryption(EncryptionAction.Lock)),
        systemEntry,
        changePassword,
        removeEncryption,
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
    val favourites = if (notes.size != rows.size) emptyList() else {
        val addsThem = notes.any { !it.isFavorite }
        listOf(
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
