@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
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
import noteelus.composeapp.generated.resources.settings_lan_default_dest
import noteelus.composeapp.generated.resources.settings_lan_default_dest_desc
import noteelus.composeapp.generated.resources.settings_lan_dest_ask
import noteelus.composeapp.generated.resources.settings_lan_dest_disk
import noteelus.composeapp.generated.resources.settings_language
import noteelus.composeapp.generated.resources.settings_language_system
import org.jetbrains.compose.resources.getString
import java.io.File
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

    @Test
    fun settingsLanDropdownStacksFullWidthInNarrowSidePanelAndStaysInlineWhenWide(): Unit = runBlocking {
        val previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        val app = EditorTestApp()
        try {
            val destLabel = getString(Res.string.settings_lan_default_dest)
            val destDesc = getString(Res.string.settings_lan_default_dest_desc)
            val askEveryTime = getString(Res.string.settings_lan_dest_ask)
            val saveToDisk = getString(Res.string.settings_lan_dest_disk)
            val langLabel = getString(Res.string.settings_language)
            val langSystem = getString(Res.string.settings_language_system)

            // 1. Narrow 300dp Mac side panel in French: LAN dropdown with description stacks full-width below description.
            val narrowLanScene = TestScene(width = 300, height = 760, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light) {
                    Box(Modifier.width(300.dp).fillMaxHeight()) {
                        SettingsScreen(
                            onClose = {},
                            userPreferencesRepository = app.userPreferencesRepository,
                            noteRepository = app.noteRepository,
                            fileStorageManager = app.fileStorageManager,
                            filePicker = app.filePicker,
                            lanDiskWriter = InMemoryLanDirectDiskWriter(),
                            inSidePanel = true,
                            initialExpandedSections = setOf(SettingsSection.LAN),
                        )
                    }
                }
            }
            try {
                narrowLanScene.renderFrame()
                val labelBounds = narrowLanScene.allBoundsOf(hasText(destLabel)).firstOrNull()
                val descBounds = narrowLanScene.allBoundsOf(hasText(destDesc)).firstOrNull()
                val triggerBounds = narrowLanScene.allBoundsOf(hasText(askEveryTime)).firstOrNull()
                assertTrue(labelBounds != null, "Expected LAN destination label on frame 1")
                assertTrue(descBounds != null, "Expected LAN destination description on frame 1")
                assertTrue(triggerBounds != null, "Expected LAN destination trigger on frame 1")
                assertTrue(
                    triggerBounds.top >= descBounds.bottom,
                    "Expected stacked dropdown trigger (${triggerBounds.top}) below description (${descBounds.bottom}) in 300dp panel",
                )
                assertTrue(
                    descBounds.width >= 200f,
                    "Expected description width >= 200px in 300dp panel, got ${descBounds.width}",
                )

                if (System.getenv("NOTEELUS_CAPTURE_LAN_SETTINGS_PREVIEW") == "1") {
                    val outDir = File("/Users/maguillaud/.gemini/antigravity/brain/8454f3a0-5558-4afa-acac-aef6ed31700a/scratch").apply { mkdirs() }
                    File(outDir, "lan-settings-narrow-light.png").writeBytes(narrowLanScene.png())
                }

                narrowLanScene.clickOn(hasText(askEveryTime))
                narrowLanScene.renderFrame()
                app.waitUntil("LAN destination menu opens") { narrowLanScene.boundsOf(hasText(saveToDisk)) != null }
                narrowLanScene.clickOn(hasText(saveToDisk))
                app.waitUntil("LAN destination saves DISK") {
                    app.userPreferencesRepository.lanReceiveDestinationFlow.value == LanReceiveDestination.DISK
                }
            } finally {
                narrowLanScene.close()
            }

            // 1b. Optional dark-mode narrow preview capture
            if (System.getenv("NOTEELUS_CAPTURE_LAN_SETTINGS_PREVIEW") == "1") {
                val darkScene = TestScene(width = 300, height = 760, density = 1f) {
                    NoteeTheme(themeMode = ThemeMode.Dark) {
                        Box(Modifier.width(300.dp).fillMaxHeight()) {
                            SettingsScreen(
                                onClose = {},
                                userPreferencesRepository = app.userPreferencesRepository,
                                noteRepository = app.noteRepository,
                                fileStorageManager = app.fileStorageManager,
                                filePicker = app.filePicker,
                                lanDiskWriter = InMemoryLanDirectDiskWriter(),
                                inSidePanel = true,
                                initialExpandedSections = setOf(SettingsSection.LAN),
                            )
                        }
                    }
                }
                try {
                    darkScene.renderFrame()
                    val outDir = File("/Users/maguillaud/.gemini/antigravity/brain/8454f3a0-5558-4afa-acac-aef6ed31700a/scratch").apply { mkdirs() }
                    File(outDir, "lan-settings-narrow-dark.png").writeBytes(darkScene.png())
                } finally {
                    darkScene.close()
                }
            }

            // 2. Narrow 300dp side panel: short descriptionless Langue dropdown stays inline.
            val narrowGeneralScene = TestScene(width = 300, height = 760, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light) {
                    Box(Modifier.width(300.dp).fillMaxHeight()) {
                        SettingsScreen(
                            onClose = {},
                            userPreferencesRepository = app.userPreferencesRepository,
                            noteRepository = app.noteRepository,
                            fileStorageManager = app.fileStorageManager,
                            filePicker = app.filePicker,
                            inSidePanel = true,
                            initialExpandedSections = setOf(SettingsSection.GENERAL),
                        )
                    }
                }
            }
            try {
                narrowGeneralScene.renderFrame()
                val labelBounds = narrowGeneralScene.allBoundsOf(hasText(langLabel)).firstOrNull()
                val triggerBounds = narrowGeneralScene.allBoundsOf(hasText(langSystem)).firstOrNull()
                assertTrue(labelBounds != null, "Expected Langue label on frame 1")
                assertTrue(triggerBounds != null, "Expected Système trigger on frame 1")
                assertTrue(
                    triggerBounds.top < labelBounds.bottom && triggerBounds.left > labelBounds.right,
                    "Expected Langue dropdown inline beside label: label=$labelBounds trigger=$triggerBounds",
                )
            } finally {
                narrowGeneralScene.close()
            }

            // Reset destination back to ASK for the wide check
            app.userPreferencesRepository.setLanReceiveDestination(LanReceiveDestination.ASK)

            // 3. Wide 900dp layout: LAN dropdown stays inline.
            val wideLanScene = TestScene(width = 900, height = 760, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light) {
                    SettingsScreen(
                        onClose = {},
                        userPreferencesRepository = app.userPreferencesRepository,
                        noteRepository = app.noteRepository,
                        fileStorageManager = app.fileStorageManager,
                        filePicker = app.filePicker,
                        lanDiskWriter = InMemoryLanDirectDiskWriter(),
                        inSidePanel = false,
                        initialExpandedSections = setOf(SettingsSection.LAN),
                    )
                }
            }
            try {
                wideLanScene.renderFrame()
                val labelBounds = wideLanScene.allBoundsOf(hasText(destLabel)).firstOrNull()
                val descBounds = wideLanScene.allBoundsOf(hasText(destDesc)).firstOrNull()
                val triggerBounds = wideLanScene.allBoundsOf(hasText(askEveryTime)).firstOrNull()
                assertTrue(labelBounds != null, "Expected LAN label in wide view")
                assertTrue(descBounds != null, "Expected LAN description in wide view")
                assertTrue(triggerBounds != null, "Expected LAN trigger in wide view")
                assertTrue(
                    triggerBounds.left > labelBounds.right || triggerBounds.top < descBounds.bottom,
                    "Expected inline LAN dropdown in 900dp view: label=$labelBounds desc=$descBounds trigger=$triggerBounds",
                )
            } finally {
                wideLanScene.close()
            }
        } finally {
            app.close()
            Locale.setDefault(previousLocale)
        }
    }
}
