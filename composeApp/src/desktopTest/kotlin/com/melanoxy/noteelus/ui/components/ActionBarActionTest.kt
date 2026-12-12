package com.melanoxy.noteelus.ui.components

import com.melanoxy.noteelus.ui.components.fileTree.ExplorerDrop
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerElement
import com.melanoxy.noteelus.ui.components.fileTree.FolderElement
import com.melanoxy.noteelus.ui.components.fileTree.NoteElement
import com.melanoxy.noteelus.ui.components.fileTree.ContainerElement
import com.melanoxy.noteelus.ui.components.fileTree.notePlace
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import kotlinx.coroutines.flow.first
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

// What a button, a menu or a click in the explorer sends. No action may stop the app or show the
// name of its class: one that is not built yet says it is coming soon
class ActionBarActionTest {

    private val app = EditorTestApp()
    private val realLocale = Locale.getDefault()
    private val realDefaultHandler = Thread.getDefaultUncaughtExceptionHandler()

    // What a coroutine of the ViewModel threw, where no caller sees it
    private val uncaught = CopyOnWriteArrayList<Throwable>()

    @BeforeTest
    fun recordWhatIsThrownInEnglish() {
        Locale.setDefault(Locale.US)
        Thread.setDefaultUncaughtExceptionHandler { _, throwable -> uncaught += throwable }
    }

    @AfterTest
    fun restore() {
        app.close()
        Thread.setDefaultUncaughtExceptionHandler(realDefaultHandler)
        Locale.setDefault(realLocale)
    }

    // Every action, with this element in the ones that carry one. Each action is nested in
    // ActionBarAction and each object has its INSTANCE: sealedSubclasses needs kotlin-reflect,
    // which the tests do not have
    private fun everyAction(element: ExplorerElement?): List<ActionBarAction> =
        ActionBarAction::class.java.declaredClasses
            .filter { ActionBarAction::class.java.isAssignableFrom(it) }
            .mapNotNull { actionClass ->
                when (actionClass) {
                    ActionBarAction.SelectExplorerItem::class.java -> element?.let { ActionBarAction.SelectExplorerItem(it) }
                    ActionBarAction.ExplorerHighlightChanged::class.java -> ActionBarAction.ExplorerHighlightChanged(element)
                    // A row's menu: the row's own place, and a container that is not there for the others
                    ActionBarAction.CreateNewNoteIn::class.java -> element?.let { ActionBarAction.CreateNewNoteIn(it.notePlace) }
                    ActionBarAction.SetContainerColor::class.java -> ActionBarAction.SetContainerColor((element as? ContainerElement)?.id ?: 4242, ContainerColor.Blue)
                    // A tab's menu: the element's note, and a note that is not there for the others
                    ActionBarAction.RenameNote::class.java -> ActionBarAction.RenameNote((element as? NoteElement)?.id ?: 4242)
                    ActionBarAction.RenameNoteDirectly::class.java -> ActionBarAction.RenameNoteDirectly((element as? NoteElement)?.id ?: 4242, "Renamed")
                    ActionBarAction.DeleteNote::class.java -> ActionBarAction.DeleteNote((element as? NoteElement)?.id ?: 4242)
                    ActionBarAction.ToggleFavouriteNote::class.java -> ActionBarAction.ToggleFavouriteNote((element as? NoteElement)?.id ?: 4242)
                    ActionBarAction.RevealNote::class.java -> ActionBarAction.RevealNote((element as? NoteElement)?.id ?: 4242)
                    ActionBarAction.DuplicateNote::class.java -> ActionBarAction.DuplicateNote((element as? NoteElement)?.id ?: 4242)
                    ActionBarAction.OpenNoteDetails::class.java -> ActionBarAction.OpenNoteDetails((element as? NoteElement)?.id ?: 4242)
                    ActionBarAction.OpenNoteIconPicker::class.java -> ActionBarAction.OpenNoteIconPicker(listOf((element as? NoteElement)?.id ?: 4242))
                    ActionBarAction.RestorePreviousNoteVersion::class.java -> ActionBarAction.RestorePreviousNoteVersion((element as? NoteElement)?.id ?: 4242)
                    ActionBarAction.SetNoteMediaStorage::class.java -> ActionBarAction.SetNoteMediaStorage((element as? NoteElement)?.id ?: 4242, com.melanoxy.noteelus.data.local.domain.model.NoteMediaStorage.LOCAL)
                    ActionBarAction.SetLinkBrowser::class.java -> ActionBarAction.SetLinkBrowser(com.melanoxy.noteelus.data.services.LinkBrowserScope.NOTE, "u-1", com.melanoxy.noteelus.data.services.LinkBrowserChoice.SystemDefault)
                    // An encrypted container's menu: each of its actions on the element's container
                    ActionBarAction.ContainerEncryption::class.java -> (element as? ContainerElement)?.let {
                        ActionBarAction.ContainerEncryption(it.containerEntity, com.melanoxy.noteelus.ui.components.items.actionBar.EncryptionAction.Lock)
                    }
                    // Keychain container actions
                    ActionBarAction.OpenKeychainContainer::class.java -> (element as? ContainerElement)?.let {
                        ActionBarAction.OpenKeychainContainer(it.containerEntity.spaceId, it.containerEntity, false)
                    }
                    ActionBarAction.CreateKeychainEntryIn::class.java -> ActionBarAction.CreateKeychainEntryIn((element as? ContainerElement)?.id ?: 4242)
                    ActionBarAction.OpenKeychainAudit::class.java -> ActionBarAction.OpenKeychainAudit((element as? ContainerElement)?.id ?: 4242)
                    ActionBarAction.ImportKeychainCsv::class.java -> ActionBarAction.ImportKeychainCsv((element as? ContainerElement)?.id ?: 4242)
                    // A row dropped on the root's empty space: a note is refused there, a folder goes
                    ActionBarAction.DropExplorerItems::class.java -> element?.let { ActionBarAction.DropExplorerItems(listOf(it), ExplorerDrop.Into(null)) }
                    // The selection: the element alone, then the phone's mode and what its bar does
                    ActionBarAction.SetExplorerSelection::class.java -> ActionBarAction.SetExplorerSelection(setOfNotNull(element?.key))
                    ActionBarAction.SetExplorerPicking::class.java -> ActionBarAction.SetExplorerPicking(element != null)
                    ActionBarAction.SetFavouriteExplorerSelection::class.java -> ActionBarAction.SetFavouriteExplorerSelection(true)
                    ActionBarAction.MoveExplorerSelectionInto::class.java -> ActionBarAction.MoveExplorerSelectionInto(element)
                    // Spaces
                    ActionBarAction.SelectSpace::class.java -> ActionBarAction.SelectSpace(1)
                    ActionBarAction.SelectSpaceAndOpenNote::class.java -> ActionBarAction.SelectSpaceAndOpenNote(1, (element as? NoteElement)?.id ?: 4242)
                    ActionBarAction.RenameSpace::class.java -> ActionBarAction.RenameSpace(1)
                    ActionBarAction.SetSpaceAccentColor::class.java -> ActionBarAction.SetSpaceAccentColor(1, AccentColor.Blue)
                    ActionBarAction.SetSpaceDriveAccount::class.java -> ActionBarAction.SetSpaceDriveAccount(1, null)
                    ActionBarAction.AddSecondaryDriveAccountForSpace::class.java -> ActionBarAction.AddSecondaryDriveAccountForSpace(1)
                    ActionBarAction.ReorderSpaces::class.java -> ActionBarAction.ReorderSpaces(listOf(1L))
                    ActionBarAction.DownloadSpaceZip::class.java -> ActionBarAction.DownloadSpaceZip(1)
                    ActionBarAction.DeleteSpace::class.java -> ActionBarAction.DeleteSpace(1)
                    ActionBarAction.MoveElementToSpace::class.java -> element?.let { ActionBarAction.MoveElementToSpace(it, 1) }
                    ActionBarAction.CopyElementToSpace::class.java -> element?.let { ActionBarAction.CopyElementToSpace(it, 1) }
                    ActionBarAction.DropExplorerItemsOnSpace::class.java -> element?.let { ActionBarAction.DropExplorerItemsOnSpace(listOf(it), 1) }
                    // Public Drive sharing
                    ActionBarAction.ShareNotePublicly::class.java -> ActionBarAction.ShareNotePublicly()
                    ActionBarAction.ShareExplorerElementPublicly::class.java -> element?.let { ActionBarAction.ShareExplorerElementPublicly(it) }
                    ActionBarAction.SetPublicShareMode::class.java -> {
                        val out = com.melanoxy.noteelus.data.local.domain.entities.drive.SharedOutEntity(
                            itemKind = "note", itemUuid = "u-1", driveFileId = "d-1", manifestFileId = "m-1", shareUrl = "https://example.invalid", sharedAtMillis = 1L,
                        )
                        ActionBarAction.SetPublicShareMode(out, "read_only")
                    }
                    ActionBarAction.OpenAddCollaboratorDialog::class.java -> {
                        val out = com.melanoxy.noteelus.data.local.domain.entities.drive.SharedOutEntity(
                            itemKind = "note", itemUuid = "u-1", driveFileId = "d-1", manifestFileId = "m-1", shareUrl = "https://example.invalid", sharedAtMillis = 1L,
                        )
                        ActionBarAction.OpenAddCollaboratorDialog(out)
                    }
                    ActionBarAction.CopyPublicShareUrl::class.java -> ActionBarAction.CopyPublicShareUrl("https://example.invalid")
                    ActionBarAction.CopyCollaboratorReturnLink::class.java -> ActionBarAction.CopyCollaboratorReturnLink(4242)
                    ActionBarAction.StopPublicSharing::class.java -> {
                        val out = com.melanoxy.noteelus.data.local.domain.entities.drive.SharedOutEntity(
                            itemKind = "note", itemUuid = "u-1", driveFileId = "d-1", manifestFileId = "m-1", shareUrl = "https://example.invalid", sharedAtMillis = 1L,
                        )
                        ActionBarAction.StopPublicSharing(out)
                    }
                    ActionBarAction.ConnectSharedLink::class.java -> ActionBarAction.ConnectSharedLink("not-a-valid-id")
                    ActionBarAction.SyncSharedLink::class.java -> ActionBarAction.SyncSharedLink(4242)
                    ActionBarAction.DuplicateSharedItemToSpace::class.java -> ActionBarAction.DuplicateSharedItemToSpace(4242)
                    ActionBarAction.DuplicateSharedNoteToSpace::class.java -> ActionBarAction.DuplicateSharedNoteToSpace(4242)
                    ActionBarAction.DisconnectSharedLink::class.java -> ActionBarAction.DisconnectSharedLink(4242)
                    ActionBarAction.OpenSharedNote::class.java -> ActionBarAction.OpenSharedNote(4242)
                    // LAN Spaces
                    ActionBarAction.CreateLanSpace::class.java -> ActionBarAction.CreateLanSpace(null)
                    ActionBarAction.JoinLanRoom::class.java -> ActionBarAction.JoinLanRoom(
                        room = com.melanoxy.noteelus.data.lan.LanRoomAnnouncement("r-1", "Room", null, "p-1"),
                        peer = com.melanoxy.noteelus.data.lan.LanPeer("p-1", "Peer", "127.0.0.1", 0),
                    )
                    ActionBarAction.LeaveLanSpace::class.java -> ActionBarAction.LeaveLanSpace(4242)
                    else -> actionClass.fields.firstOrNull { it.name == "INSTANCE" }?.get(null) as? ActionBarAction
                        ?: fail("Give a sample of ${actionClass.simpleName}")
                }
            }

    @Test
    fun noActionStopsTheAppOrShowsAClassName() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "text")
        val note = notes.single()
        val noteElement = NoteElement(note.id, note.title, folder, note)
        val failures = mutableListOf<String>()

        val containerId = app.noteRepository.createContainer("Box", ContainerColor.Green)
        val container = app.noteRepository.getContainerById(containerId).first()!!
        app.noteRepository.createNewNote(NotePlace.Container(containerId))
        val containerElement = ContainerElement(container.id, container.name, emptyList(), container)

        // ActionBarAction has 82 actions (80 apply on a NoteElement since ContainerEncryption and OpenKeychainContainer require a ContainerElement)
        assertEquals(80, everyAction(noteElement).size, "the actions found")

        // Each action once with nothing highlighted, then once with each kind of element. The note
        // and the folder come last: their round deletes them
        listOf(null, containerElement, noteElement,
            FolderElement(folder.id, folder.name, emptyList(), folder)).forEach { element ->

            everyAction(element).forEach { action ->
                runCatching {
                    app.ui {
                        app.sharedComponentViewModel.onActionClick(ActionBarAction.ExplorerHighlightChanged(element))
                        app.sharedComponentViewModel.onActionClick(action)
                    }
                }.onFailure { failures += "${action.javaClass.simpleName} on ${element?.name} throws ${it.cause ?: it}" }
            }

            // A click on the confirm button of each dialog the round opened, as App does
            app.noteeManager.dialogs.forEach { dialog ->
                runCatching { withContext(Dispatchers.Main) { dialog.onConfirmation() } }
                    .onFailure { failures += "a dialog on ${element?.name} throws $it" }
            }
            app.noteeManager.dialogs.clear()
            app.settle()
        }

        uncaught.forEach { failures += "a coroutine throws $it" }
        app.noteeManager.snackbars.map { it.toTextString() }
            .filter { "ActionBarAction" in it || "@" in it }
            .forEach { failures += "a snackbar shows '$it'" }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }
}
