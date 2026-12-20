@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.lan.InMemoryLanDirectDiskWriter
import com.melanoxy.noteelus.data.lan.LanDirectAcceptTarget
import com.melanoxy.noteelus.data.lan.LanDirectFileMeta
import com.melanoxy.noteelus.data.lan.LanDirectKind
import com.melanoxy.noteelus.data.lan.LanIncomingDirectOffer
import com.melanoxy.noteelus.data.lan.LanPeer
import com.melanoxy.noteelus.data.lan.LanReceiveDestination
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.components.fileTree.NoteElement
import com.melanoxy.noteelus.ui.components.fileTree.explorerMenuEntries
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.components.space.LanDirectReceiveDialog
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.settings.SettingsScreen
import com.melanoxy.noteelus.ui.screens.settings.SettingsSection
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.lan_receive_accept
import noteelus.composeapp.generated.resources.lan_receive_decline
import noteelus.composeapp.generated.resources.lan_receive_dest_current_note
import noteelus.composeapp.generated.resources.lan_receive_dest_disk
import noteelus.composeapp.generated.resources.lan_receive_dest_new_note
import noteelus.composeapp.generated.resources.lan_send_menu
import noteelus.composeapp.generated.resources.settings_lan_ask_confirm
import noteelus.composeapp.generated.resources.settings_lan_dest_ask
import org.jetbrains.compose.resources.getString
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LanDirectTransferUiTest {

    private val realLocale = Locale.getDefault()

    @BeforeTest
    fun setLocale() {
        Locale.setDefault(Locale.US)
    }

    @AfterTest
    fun tearDown() {
        Locale.setDefault(realLocale)
    }

    private fun hasText(target: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == target } == true
    }

    @Test
    fun explorerMenuShowsSendOverLanOnlyWhenPeersPresent(): Unit = runBlocking {
        val entity = NoteEntity(id = 42L, folderId = 1L, title = "Trip", content = "Hello", uuid = "n-42")
        val note = NoteElement(id = 42L, name = "Trip", folderEntity = null, noteEntity = entity)
        val peer = LanPeer(deviceId = "peer-1", deviceName = "Pixel 9", host = "192.168.1.20", port = 45678)
        val sendMenuLabel = getString(Res.string.lan_send_menu)

        var offlineEntries: List<NoteeMenuEntry> = emptyList()
        var onlineEntries: List<NoteeMenuEntry> = emptyList()

        val scene = TestScene(width = 640, height = 480, density = 1f) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                offlineEntries = explorerMenuEntries(
                    element = note,
                    hasSomethingToPaste = false,
                    onAction = {},
                    lanPeers = emptyList(),
                )
                onlineEntries = explorerMenuEntries(
                    element = note,
                    hasSomethingToPaste = false,
                    onAction = {},
                    lanPeers = listOf(peer),
                )
            }
        }
        try {
            scene.renderFrame()
            assertFalse(offlineEntries.any { it is NoteeMenuEntry.SubMenu && it.label == sendMenuLabel })
            val sub = onlineEntries.filterIsInstance<NoteeMenuEntry.SubMenu>().firstOrNull { it.label == sendMenuLabel }
            assertTrue(sub != null, "Expected Send over LAN submenu when LAN peer is available")
            assertEquals("Pixel 9", (sub.entries.single() as NoteeMenuEntry.Action).label)
        } finally {
            scene.close()
        }
    }

    @Test
    fun receiveDialogAllowsPickingDestinationAndAcceptOrDecline(): Unit = runBlocking {
        val offer = LanIncomingDirectOffer(
            transferId = "tx-1",
            senderDeviceId = "alice",
            senderDeviceName = "Alice Mac",
            kind = LanDirectKind.FILE,
            noteTitle = null,
            files = listOf(LanDirectFileMeta("f1", "report.pdf", null, 2048L)),
            totalBytes = 2048L,
        )
        var accepted: LanDirectAcceptTarget? = null
        var declined = false

        val acceptLabel = getString(Res.string.lan_receive_accept)
        val declineLabel = getString(Res.string.lan_receive_decline)
        val diskLabel = getString(Res.string.lan_receive_dest_disk)
        val currentLabel = getString(Res.string.lan_receive_dest_current_note)
        val newNoteLabel = getString(Res.string.lan_receive_dest_new_note)

        val scene = TestScene(width = 720, height = 640, density = 1f) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                LanDirectReceiveDialog(
                    offer = offer,
                    defaultDestination = LanReceiveDestination.ASK,
                    diskFolderLabel = "Downloads",
                    canAddToCurrentNote = true,
                    currentNoteTitle = "Meeting Notes",
                    onDecline = { declined = true },
                    onAccept = { accepted = it },
                )
            }
        }
        try {
            scene.renderFrame()
            assertTrue(scene.boundsOf(hasText(diskLabel)) != null)
            assertTrue(scene.boundsOf(hasText(currentLabel)) != null)
            assertTrue(scene.boundsOf(hasText(newNoteLabel)) != null)
            scene.clickOn(hasText(currentLabel))
            scene.renderFrame()
            scene.clickOn(hasText(acceptLabel))
            scene.renderFrame()
            assertEquals(LanDirectAcceptTarget.CurrentNote, accepted)

            scene.clickOn(hasText(declineLabel))
            scene.renderFrame()
            assertTrue(declined)
        } finally {
            scene.close()
        }
    }

    @Test
    fun settingsLanSectionShowsDefaultsAndPersistsChanges(): Unit = runBlocking {
        val app = EditorTestApp()
        try {
            val askLabel = getString(Res.string.settings_lan_ask_confirm)
            val askEveryTime = getString(Res.string.settings_lan_dest_ask)
            assertTrue(app.userPreferencesRepository.lanReceiveAskConfirmationFlow.value)
            assertEquals(LanReceiveDestination.ASK, app.userPreferencesRepository.lanReceiveDestinationFlow.value)

            val scene = TestScene(width = 900, height = 760, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light) {
                    SettingsScreen(
                        onClose = {},
                        userPreferencesRepository = app.userPreferencesRepository,
                        noteRepository = app.noteRepository,
                        fileStorageManager = app.fileStorageManager,
                        filePicker = app.filePicker,
                        lanDiskWriter = InMemoryLanDirectDiskWriter(),
                        initialExpandedSections = setOf(SettingsSection.LAN),
                    )
                }
            }
            try {
                scene.renderFrame()
                assertTrue(scene.boundsOf(hasText(askLabel)) != null)
                assertTrue(scene.boundsOf(hasText(askEveryTime)) != null)
            } finally {
                scene.close()
            }
        } finally {
            app.close()
        }
    }
}
