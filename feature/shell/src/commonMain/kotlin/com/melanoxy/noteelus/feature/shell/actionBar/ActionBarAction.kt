package com.melanoxy.noteelus.feature.shell.actionBar

import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.drive.SharedOutEntity
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.NoteMediaStorage
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.platform.LinkBrowserChoice
import com.melanoxy.noteelus.core.platform.LinkBrowserScope
import com.melanoxy.noteelus.feature.shell.explorer.ExplorerDrop
import com.melanoxy.noteelus.feature.shell.explorer.ExplorerElement
import com.melanoxy.noteelus.feature.shell.explorer.NoteElement

sealed class ActionBarAction {
    // Spaces (docs/design/spaces.md)
    data class SelectSpace(val spaceId: Long) : ActionBarAction()
    data class SelectSpaceAndOpenNote(val spaceId: Long, val noteId: Long, val withItsCaret: Boolean = false) : ActionBarAction()
    object CreateNewSpace : ActionBarAction()
    data class RenameSpace(val spaceId: Long) : ActionBarAction()
    data class SetSpaceAccentColor(val spaceId: Long, val color: AccentColor?) : ActionBarAction()
    data class SetSpaceDriveAccount(val spaceId: Long, val email: String?) : ActionBarAction()
    data class AddSecondaryDriveAccountForSpace(val spaceId: Long) : ActionBarAction()
    data class ReorderSpaces(val orderedIds: List<Long>) : ActionBarAction()
    data class DownloadSpaceZip(val spaceId: Long) : ActionBarAction()
    data class DeleteSpace(val spaceId: Long) : ActionBarAction()
    data class MoveElementToSpace(val element: ExplorerElement, val targetSpaceId: Long) : ActionBarAction()
    data class CopyElementToSpace(val element: ExplorerElement, val targetSpaceId: Long) : ActionBarAction()
    data class DropExplorerItemsOnSpace(val rows: List<ExplorerElement>, val targetSpaceId: Long) : ActionBarAction()

    object OnToggleDrawerButtonClicked : ActionBarAction()
    // A note was chosen in the drawer: it closes over the note instead of staying on top of it
    object CloseDrawer : ActionBarAction()
    object OnToggleSwitchViewButtonClicked : ActionBarAction()
    object OpenNoteeSettings : ActionBarAction()
    // « Fichiers »: the files of the notes as a library (docs/design/files-gallery.md)
    object OpenFilesLibrary : ActionBarAction()
    // « Agenda »: weekly planner & Google Calendar (docs/design/agenda.md)
    object OpenAgenda : ActionBarAction()
    // « Carte des notes »: 2D semantic & link constellation of accessible notes
    object OpenNotesMap : ActionBarAction()
    // « Bibliothèque »: dedicated comic library workspace
    object OpenComicLibrary : ActionBarAction()
    // Local offline translator (Mini DeepL local powered by Qwen3-1.7B)
    object OpenLocalTranslator : ActionBarAction()
    object CreateNewNote : ActionBarAction()
    object CreateNewWhiteboard : ActionBarAction()
    object BookmarkCurrentNote : ActionBarAction()
    object DownloadCurrentFolder : ActionBarAction()
    object DownloadCurrentNote : ActionBarAction()
    object ImportNote : ActionBarAction()
    object ExportCurrentNoteAsImage : ActionBarAction()
    object ExportCurrentNoteAsPdf : ActionBarAction()
    object ShareCurrentNote : ActionBarAction()
    object EmailCurrentNote : ActionBarAction()
    data class EmailExplorerElement(val element: ExplorerElement) : ActionBarAction()
    // By a link / QR code on the local network, for someone who does not have the app
    object ShareCurrentNoteByLink : ActionBarAction()
    data class ShareNoteByLink(val element: NoteElement) : ActionBarAction()
    object EditExplorerSelectedItem : ActionBarAction()
    object DeleteExplorerSelectedItem : ActionBarAction()
    object CreateNewFolder : ActionBarAction()
    object CreateNewContainer : ActionBarAction()
    // A row's menu: a new note in that folder or container
    data class CreateNewNoteIn(val place: NotePlace) : ActionBarAction()
    data class CreateNewWhiteboardIn(val place: NotePlace) : ActionBarAction()
    // What a tab's menu does to its note, which need not be the open one: the explorer's own
    // rename and delete, the favourite, and showing it in the explorer
    data class RenameNote(val noteId: Long) : ActionBarAction()
    data class RenameNoteDirectly(val noteId: Long, val newTitle: String) : ActionBarAction()
    data class DeleteNote(val noteId: Long) : ActionBarAction()
    data class ToggleFavouriteNote(val noteId: Long) : ActionBarAction()
    data class RevealNote(val noteId: Long) : ActionBarAction()
    data class DuplicateNote(val noteId: Long) : ActionBarAction()
    data class OpenNoteDetails(val noteId: Long) : ActionBarAction()
    data class OpenNoteIconPicker(val noteIds: List<Long>) : ActionBarAction()
    data class RestorePreviousNoteVersion(val noteId: Long) : ActionBarAction()
    data class SetNoteMediaStorage(val noteId: Long, val mode: NoteMediaStorage) : ActionBarAction()
    data class SetLinkBrowser(val scope: LinkBrowserScope, val uuid: String, val choice: LinkBrowserChoice) : ActionBarAction()
    data class SetContainerColor(val containerId: Long, val color: ContainerColor) : ActionBarAction()
    // An encrypted container's menu (docs/design/encrypted-containers.md, §7): each opens its dialog,
    // Verrouiller locks at once
    data class ContainerEncryption(val container: ContainerEntity, val action: EncryptionAction) : ActionBarAction()
    // Keychain ("Trousseau") container actions
    data class OpenKeychainContainer(val spaceId: Long?, val container: ContainerEntity, val isLocked: Boolean) : ActionBarAction()
    data class CreateKeychainEntryIn(val containerId: Long, val folderId: Long? = null) : ActionBarAction()
    data class OpenKeychainAudit(val containerId: Long) : ActionBarAction()
    data class ImportKeychainCsv(val containerId: Long) : ActionBarAction()
    object CopyExplorerSelectedItem : ActionBarAction()
    object CutExplorerSelectedItem : ActionBarAction()
    object PasteExplorerSelectedItem : ActionBarAction()
    // Rows of the explorer dragged and dropped onto a row or between two: one, or the selection
    data class DropExplorerItems(val rows: List<ExplorerElement>, val drop: ExplorerDrop) : ActionBarAction()
    // The rows selected together, by their keys; empty: back to the highlighted row alone
    data class SetExplorerSelection(val keys: Set<String>) : ActionBarAction()
    // A phone's selection mode, entered from a row's menu: a tap then takes a row or leaves it
    data class SetExplorerPicking(val isOn: Boolean) : ActionBarAction()
    data class SetFavouriteExplorerSelection(val isFavorite: Boolean) : ActionBarAction()
    // Déplacer of the phone's selection bar: into a folder or a container, or the root (null)
    data class MoveExplorerSelectionInto(val target: ExplorerElement?) : ActionBarAction()
    object MoveExplorerSelectedItemUp : ActionBarAction()
    object MoveExplorerSelectedItemDown : ActionBarAction()
    object FocusSelectedExplorerElementOnExplorer : ActionBarAction()
    object ExpandAllExplorerItems : ActionBarAction()
    object CollapseAllExplorerItems : ActionBarAction()
    // withItsCaret: a note opens with the cursor where the user left it, see NoteEditorSession.openNote
    data class SelectExplorerItem(val explorerElement: ExplorerElement, val withItsCaret: Boolean = false) : ActionBarAction()
    data class ExplorerHighlightChanged(val explorerElement: ExplorerElement?) : ActionBarAction()

    // Public Google Drive sharing (read-only and collaborative read/write async mirror over drive.file)
    data class ShareNotePublicly(
        val accessMode: String = com.melanoxy.noteelus.core.database.entities.drive.SHARED_MODE_READ_ONLY,
    ) : ActionBarAction()
    data class ShareExplorerElementPublicly(
        val element: ExplorerElement,
        val accessMode: String = com.melanoxy.noteelus.core.database.entities.drive.SHARED_MODE_READ_ONLY,
    ) : ActionBarAction()
    data class SetPublicShareMode(val out: SharedOutEntity, val accessMode: String) : ActionBarAction()
    data class OpenAddCollaboratorDialog(val out: SharedOutEntity) : ActionBarAction()
    data class CopyPublicShareUrl(val url: String) : ActionBarAction()
    data class CopyCollaboratorReturnLink(val linkId: Long) : ActionBarAction()
    data class StopPublicSharing(val out: SharedOutEntity) : ActionBarAction()
    object OpenConnectSharedLinkDialog : ActionBarAction()
    data class ConnectSharedLink(val rawUrlOrId: String) : ActionBarAction()
    object SyncAllSharedLinks : ActionBarAction()
    object SyncDriveNow : ActionBarAction()
    data class SyncSharedLink(val linkId: Long) : ActionBarAction()
    data class DuplicateSharedItemToSpace(val linkId: Long) : ActionBarAction()
    data class DuplicateSharedNoteToSpace(val noteId: Long) : ActionBarAction()
    data class DisconnectSharedLink(val linkId: Long) : ActionBarAction()
    data class OpenSharedNote(val noteId: Long) : ActionBarAction()

    // LAN Synchronous Working Spaces
    data class CreateLanSpace(val peer: com.melanoxy.noteelus.data.lan.LanPeer? = null) : ActionBarAction()
    data class JoinLanRoom(
        val room: com.melanoxy.noteelus.data.lan.LanRoomAnnouncement,
        val peer: com.melanoxy.noteelus.data.lan.LanPeer,
    ) : ActionBarAction()
    data class LeaveLanSpace(val spaceId: Long) : ActionBarAction()
    data class ManageLanSpacePassword(val spaceId: Long) : ActionBarAction()
    data class UnlockLanSpace(val spaceId: Long) : ActionBarAction()

    // Direct one-shot LAN file & note sending
    data class SendNoteToLanPeer(
        val noteId: Long,
        val peer: com.melanoxy.noteelus.data.lan.LanPeer,
    ) : ActionBarAction()
    data class SendDiskFilesToLanPeer(
        val peer: com.melanoxy.noteelus.data.lan.LanPeer,
    ) : ActionBarAction()
}

enum class EncryptionAction { Encrypt, Lock, Unlock, ChangePassword, RemoveEncryption, ResumeEncryption, EnableSystemUnlock, DisableSystemUnlock }