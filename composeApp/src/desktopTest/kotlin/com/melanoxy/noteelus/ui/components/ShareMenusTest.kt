package com.melanoxy.noteelus.ui.components

import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_MODE_READ_ONLY
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_MODE_READ_WRITE
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_MODE_UNIVERSAL
import com.melanoxy.noteelus.data.local.domain.entities.drive.SharedOutEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.ui.components.fileTree.ContainerElement
import com.melanoxy.noteelus.ui.components.fileTree.NoteElement
import com.melanoxy.noteelus.ui.components.fileTree.explorerMenuEntries
import com.melanoxy.noteelus.ui.components.fileTree.sharedOutKey
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.data.lan.LanPeer
import com.melanoxy.noteelus.ui.components.items.drive.attachmentShareMenuEntries
import com.melanoxy.noteelus.ui.components.items.drive.explorerShareSubMenu
import com.melanoxy.noteelus.ui.components.items.drive.shareButtonMenuEntries
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.action_item_share_note
import noteelus.composeapp.generated.resources.lan_send_menu
import noteelus.composeapp.generated.resources.lan_send_no_peers
import noteelus.composeapp.generated.resources.share_attachment_by_email
import noteelus.composeapp.generated.resources.share_by_email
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
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShareMenusTest {

    private fun sampleNoteElement(): NoteElement {
        val folder = FolderEntity(id = 1L, name = "Dossier")
        return NoteElement(
            id = 42L,
            name = "Ma note",
            folderEntity = folder,
            noteEntity = NoteEntity(id = 42L, folderId = 1L, title = "Ma note", content = "bonjour", uuid = "note-uuid-42"),
        )
    }

    private fun sampleSharedOut(mode: String): SharedOutEntity = SharedOutEntity(
        accountKey = "acc",
        itemKind = SHARED_KIND_NOTE,
        itemUuid = "note-uuid-42",
        driveFileId = "drive-file-1",
        manifestFileId = "manifest-1",
        shareUrl = "https://drive.google.com/file/d/manifest-1/view",
        sharedAtMillis = 1_700_000_000_000L,
        accessMode = mode,
    )

    @Test
    fun explorerShareSubMenuOffersEmailWhenDisconnectedOrUnlockedEncryptedAndHidesForLockedOrKeychain() = runBlocking {
        val note = sampleNoteElement()
        val emailLabel = getString(Res.string.share_by_email)
        val encryptedUnlocked = ContainerElement(
            id = 7L,
            name = "Coffre",
            children = emptyList(),
            containerEntity = ContainerEntity(id = 7L, name = "Coffre", isEncrypted = true),
            isLocked = false,
        )
        val encryptedLocked = encryptedUnlocked.copy(id = 8L, isLocked = true)
        val keychain = ContainerElement(
            id = 9L,
            name = "Trousseau",
            children = emptyList(),
            containerEntity = ContainerEntity(id = 9L, name = "Trousseau", isEncrypted = true, isKeychain = true),
            isLocked = false,
        )
        var disconnectedEntries: List<NoteeMenuEntry> = emptyList()
        var encryptedUnlockedEntries: List<NoteeMenuEntry> = emptyList()
        var encryptedLockedEntries: List<NoteeMenuEntry> = listOf(NoteeMenuEntry.Divider)
        var keychainEntries: List<NoteeMenuEntry> = listOf(NoteeMenuEntry.Divider)
        val actions = mutableListOf<ActionBarAction>()

        val scene = TestScene(400, 200) {
            disconnectedEntries = explorerShareSubMenu(
                element = note,
                isDriveConnected = false,
                sharedOutMap = emptyMap(),
                onAction = { actions += it },
            )
            encryptedUnlockedEntries = explorerShareSubMenu(
                element = encryptedUnlocked,
                isDriveConnected = true,
                sharedOutMap = emptyMap(),
                onAction = { actions += it },
            )
            encryptedLockedEntries = explorerShareSubMenu(
                element = encryptedLocked,
                isDriveConnected = true,
                sharedOutMap = emptyMap(),
                onAction = { actions += it },
            )
            keychainEntries = explorerShareSubMenu(
                element = keychain,
                isDriveConnected = true,
                sharedOutMap = emptyMap(),
                onAction = { actions += it },
            )
        }
        try {
            scene.renderFrame()
            assertEquals(2, disconnectedEntries.size)
            assertEquals(NoteeMenuEntry.Divider, disconnectedEntries[0])
            val noteEmail = disconnectedEntries[1] as NoteeMenuEntry.Action
            assertEquals(emailLabel, noteEmail.label)
            noteEmail.onClick()

            assertEquals(2, encryptedUnlockedEntries.size)
            assertEquals(NoteeMenuEntry.Divider, encryptedUnlockedEntries[0])
            val encEmail = encryptedUnlockedEntries[1] as NoteeMenuEntry.Action
            assertEquals(emailLabel, encEmail.label)
            encEmail.onClick()

            assertEquals(emptyList(), encryptedLockedEntries)
            assertEquals(emptyList(), keychainEntries)
            assertEquals(
                listOf<ActionBarAction>(
                    ActionBarAction.EmailExplorerElement(note),
                    ActionBarAction.EmailExplorerElement(encryptedUnlocked),
                ),
                actions,
            )
        } finally {
            scene.close()
        }
    }

    @Test
    fun explorerShareSubMenuWrapsThreeShareModesWhenUnshared() = runBlocking {
        val note = sampleNoteElement()
        val shareLabel = getString(Res.string.action_item_share_note)
        val emailLabel = getString(Res.string.share_by_email)
        val universalLabel = getString(Res.string.share_drive_universal_link)
        val roLabel = getString(Res.string.share_drive_public_link)
        val rwLabel = getString(Res.string.share_drive_write_link)

        var entries: List<NoteeMenuEntry> = emptyList()
        val actions = mutableListOf<ActionBarAction>()

        val scene = TestScene(400, 200) {
            entries = explorerShareSubMenu(
                element = note,
                isDriveConnected = true,
                sharedOutMap = emptyMap(),
                onAction = { actions += it },
            )
        }
        try {
            scene.renderFrame()
            assertEquals(2, entries.size)
            assertEquals(NoteeMenuEntry.Divider, entries[0])
            val subMenu = entries[1] as NoteeMenuEntry.SubMenu
            assertEquals(shareLabel, subMenu.label)
            val subActions = subMenu.entries.filterIsInstance<NoteeMenuEntry.Action>()
            assertEquals(listOf(emailLabel, universalLabel, roLabel, rwLabel), subActions.map { it.label })

            subActions.forEach { it.onClick() }
            assertEquals(
                listOf<ActionBarAction>(
                    ActionBarAction.EmailExplorerElement(note),
                    ActionBarAction.ShareExplorerElementPublicly(note, SHARED_MODE_UNIVERSAL),
                    ActionBarAction.ShareExplorerElementPublicly(note, SHARED_MODE_READ_ONLY),
                    ActionBarAction.ShareExplorerElementPublicly(note, SHARED_MODE_READ_WRITE),
                ),
                actions,
            )
        } finally {
            scene.close()
        }
    }

    @Test
    fun explorerShareSubMenuWrapsActiveShareManagementForAllModes() = runBlocking {
        val note = sampleNoteElement()
        val key = note.sharedOutKey()
        val shareLabel = getString(Res.string.action_item_share_note)
        val copyLabel = getString(Res.string.share_drive_copy_link)
        val switchRoLabel = getString(Res.string.share_drive_switch_noteelus_ro)
        val switchRwLabel = getString(Res.string.share_drive_switch_noteelus_rw)
        val addCollaboratorLabel = getString(Res.string.share_drive_add_collaborator)
        val readOnlyLabel = getString(Res.string.share_drive_switch_read_only)
        val switchUniversalLabel = getString(Res.string.share_drive_switch_universal)
        val enableWriteLabel = getString(Res.string.share_drive_enable_write)
        val stopLabel = getString(Res.string.share_drive_stop)

        val universalShare = sampleSharedOut(SHARED_MODE_UNIVERSAL)
        val rwShare = sampleSharedOut(SHARED_MODE_READ_WRITE)
        val roShare = sampleSharedOut(SHARED_MODE_READ_ONLY)

        var universalEntries: List<NoteeMenuEntry> = emptyList()
        var rwEntries: List<NoteeMenuEntry> = emptyList()
        var roEntries: List<NoteeMenuEntry> = emptyList()

        val scene = TestScene(400, 200) {
            universalEntries = explorerShareSubMenu(note, isDriveConnected = true, sharedOutMap = mapOf(key to universalShare), onAction = {})
            rwEntries = explorerShareSubMenu(note, isDriveConnected = true, sharedOutMap = mapOf(key to rwShare), onAction = {})
            roEntries = explorerShareSubMenu(note, isDriveConnected = true, sharedOutMap = mapOf(key to roShare), onAction = {})
        }
        try {
            scene.renderFrame()

            fun checkSubMenu(entries: List<NoteeMenuEntry>, expectedLabels: List<String>) {
                val subMenu = entries[1] as NoteeMenuEntry.SubMenu
                assertEquals(shareLabel, subMenu.label)
                assertEquals(NoteeMenuEntry.Divider, subMenu.entries[subMenu.entries.size - 2])
                val stopAction = subMenu.entries.last() as NoteeMenuEntry.Action
                assertEquals(stopLabel, stopAction.label)
                assertTrue(stopAction.isDestructive)
                assertEquals(expectedLabels, subMenu.entries.filterIsInstance<NoteeMenuEntry.Action>().map { it.label })
            }

            checkSubMenu(universalEntries, listOf(getString(Res.string.share_by_email), copyLabel, switchRoLabel, switchRwLabel, stopLabel))
            checkSubMenu(rwEntries, listOf(getString(Res.string.share_by_email), copyLabel, addCollaboratorLabel, readOnlyLabel, switchUniversalLabel, stopLabel))
            checkSubMenu(roEntries, listOf(getString(Res.string.share_by_email), copyLabel, enableWriteLabel, switchUniversalLabel, stopLabel))
        } finally {
            scene.close()
        }
    }

    @Test
    fun shareButtonMenuEntriesGroupsDriveActionsInSubmenuAndKeepsConnectLink() = runBlocking {
        val localShareLabel = getString(Res.string.action_item_share_note)
        val emailShareLabel = getString(Res.string.share_by_email)
        val driveSubMenuLabel = getString(Res.string.share_drive_submenu)
        val connectLinkLabel = getString(Res.string.share_connect_link)
        val universalLabel = getString(Res.string.share_drive_universal_link)
        val roLabel = getString(Res.string.share_drive_public_link)
        val rwLabel = getString(Res.string.share_drive_write_link)
        val activeShare = sampleSharedOut(SHARED_MODE_READ_ONLY)

        var unsharedEntries: List<NoteeMenuEntry> = emptyList()
        var sharedEntries: List<NoteeMenuEntry> = emptyList()
        var disconnectedEntries: List<NoteeMenuEntry> = emptyList()
        val actions = mutableListOf<ActionBarAction>()

        val scene = TestScene(400, 200) {
            unsharedEntries = shareButtonMenuEntries(
                isDriveConnected = true,
                canShareCurrentNote = true,
                currentNoteOutShare = null,
                onAction = { actions += it },
            )
            sharedEntries = shareButtonMenuEntries(
                isDriveConnected = true,
                canShareCurrentNote = true,
                currentNoteOutShare = activeShare,
                onAction = {},
            )
            disconnectedEntries = shareButtonMenuEntries(
                isDriveConnected = false,
                canShareCurrentNote = true,
                currentNoteOutShare = null,
                onAction = {},
            )
        }
        try {
            scene.renderFrame()

            assertEquals(5, unsharedEntries.size)
            assertEquals(localShareLabel, (unsharedEntries[0] as NoteeMenuEntry.Action).label)
            val emailAction = unsharedEntries[1] as NoteeMenuEntry.Action
            assertEquals(emailShareLabel, emailAction.label)
            emailAction.onClick()
            assertEquals(NoteeMenuEntry.Divider, unsharedEntries[2])
            val driveSubMenu = unsharedEntries[3] as NoteeMenuEntry.SubMenu
            assertEquals(driveSubMenuLabel, driveSubMenu.label)
            assertEquals(connectLinkLabel, (unsharedEntries[4] as NoteeMenuEntry.Action).label)

            val driveActions = driveSubMenu.entries.filterIsInstance<NoteeMenuEntry.Action>()
            assertEquals(listOf(universalLabel, roLabel, rwLabel), driveActions.map { it.label })
            driveActions.forEach { it.onClick() }
            assertEquals(
                listOf<ActionBarAction>(
                    ActionBarAction.EmailCurrentNote,
                    ActionBarAction.ShareNotePublicly(SHARED_MODE_UNIVERSAL),
                    ActionBarAction.ShareNotePublicly(SHARED_MODE_READ_ONLY),
                    ActionBarAction.ShareNotePublicly(SHARED_MODE_READ_WRITE),
                ),
                actions,
            )

            val sharedSubMenu = sharedEntries.filterIsInstance<NoteeMenuEntry.SubMenu>().singleOrNull { it.label == driveSubMenuLabel }
            assertNotNull(sharedSubMenu)
            assertTrue(sharedSubMenu.entries.filterIsInstance<NoteeMenuEntry.Action>().any { it.label == getString(Res.string.share_drive_stop) })

            assertEquals(4, disconnectedEntries.size)
            assertNull(disconnectedEntries.filterIsInstance<NoteeMenuEntry.SubMenu>().firstOrNull())
            assertEquals(emailShareLabel, (disconnectedEntries[1] as NoteeMenuEntry.Action).label)
            assertEquals(NoteeMenuEntry.Divider, disconnectedEntries[2])
            assertEquals(connectLinkLabel, (disconnectedEntries[3] as NoteeMenuEntry.Action).label)
        } finally {
            scene.close()
        }
    }

    @Test
    fun explorerMenuEntriesContainsSingleShareSubmenuAndNoFlatDriveShareActions() = runBlocking {
        val note = sampleNoteElement()
        val shareLabel = getString(Res.string.action_item_share_note)
        val emailLabel = getString(Res.string.share_by_email)
        val universalLabel = getString(Res.string.share_drive_universal_link)
        val roLabel = getString(Res.string.share_drive_public_link)
        val rwLabel = getString(Res.string.share_drive_write_link)

        var connectedEntries: List<NoteeMenuEntry> = emptyList()
        val scene = TestScene(400, 200) {
            connectedEntries = explorerMenuEntries(
                element = note,
                hasSomethingToPaste = false,
                onAction = {},
                isDriveConnected = true,
            )
        }
        try {
            scene.renderFrame()
            val topActions = connectedEntries.filterIsInstance<NoteeMenuEntry.Action>().map { it.label }
            assertTrue(emailLabel !in topActions)
            assertTrue(universalLabel !in topActions)
            assertTrue(roLabel !in topActions)
            assertTrue(rwLabel !in topActions)

            val shareSubMenu = connectedEntries.filterIsInstance<NoteeMenuEntry.SubMenu>().singleOrNull { it.label == shareLabel }
            assertNotNull(shareSubMenu)
            assertEquals(listOf(emailLabel, universalLabel, roLabel, rwLabel), shareSubMenu.entries.filterIsInstance<NoteeMenuEntry.Action>().map { it.label })
        } finally {
            scene.close()
        }
    }

    @Test
    fun attachmentShareMenuEntriesShowsEmailAndLanState() = runBlocking {
        val emailLabel = getString(Res.string.share_attachment_by_email)
        val noPeersLabel = getString(Res.string.lan_send_no_peers)
        val lanMenuLabel = getString(Res.string.lan_send_menu)
        val peer = LanPeer(deviceId = "p1", deviceName = "MacBook", host = "192.168.1.5", port = 45678)

        var emptyEntries: List<NoteeMenuEntry> = emptyList()
        var onlineEntries: List<NoteeMenuEntry> = emptyList()
        val scene = TestScene(400, 200) {
            emptyEntries = attachmentShareMenuEntries(
                lanPeers = emptyList(),
                onEmail = {},
                onSendLanPeer = {},
            )
            onlineEntries = attachmentShareMenuEntries(
                lanPeers = listOf(peer),
                onEmail = {},
                onSendLanPeer = {},
            )
        }
        try {
            scene.renderFrame()
            assertEquals(3, emptyEntries.size)
            val emptyEmail = emptyEntries[0] as NoteeMenuEntry.Action
            assertEquals(emailLabel, emptyEmail.label)
            assertTrue(emptyEmail.isEnabled)
            assertEquals(NoteeMenuEntry.Divider, emptyEntries[1])
            val noPeers = emptyEntries[2] as NoteeMenuEntry.Action
            assertEquals(noPeersLabel, noPeers.label)
            assertTrue(!noPeers.isEnabled)

            assertEquals(3, onlineEntries.size)
            assertEquals(emailLabel, (onlineEntries[0] as NoteeMenuEntry.Action).label)
            assertEquals(NoteeMenuEntry.Divider, onlineEntries[1])
            val lanSub = onlineEntries[2] as NoteeMenuEntry.SubMenu
            assertEquals(lanMenuLabel, lanSub.label)
            assertEquals("MacBook", (lanSub.entries.single() as NoteeMenuEntry.Action).label)
        } finally {
            scene.close()
        }
    }
}
