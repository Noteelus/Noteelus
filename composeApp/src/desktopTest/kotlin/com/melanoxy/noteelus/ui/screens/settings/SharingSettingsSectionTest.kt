package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.lan.LanPeer
import com.melanoxy.noteelus.data.lan.LanRoomAnnouncement
import com.melanoxy.noteelus.data.lan.LanRoomStatus
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_FOLDER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_MODE_READ_ONLY
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_MODE_READ_WRITE
import com.melanoxy.noteelus.data.local.domain.entities.drive.SharedLinkEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.SharedOutEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.LAN_SPACE_ACCOUNT_SENTINEL
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.FolderBranch
import com.melanoxy.noteelus.data.local.domain.model.NotesTree
import com.melanoxy.noteelus.data.local.domain.model.SpaceBranch
import com.melanoxy.noteelus.data.local.domain.model.SpacesTree
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SharingSettingsSectionTest {

    private fun TestScene.settle() {
        repeat(4) {
            clockMillis += 500
            renderFrame()
        }
    }

    @Test
    fun rendersAllFourGroupsAndFiltersByTabAndActions() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val outFolder = FolderEntity(id = 10L, name = "Projet Atlas", uuid = "folder-atlas")
            val personalSpace = SpaceEntity(id = 1L, name = "Personnel")
            val lanSpace = SpaceEntity(
                id = 2L,
                name = "Atelier Design",
                uuid = "room-atelier",
                accentColor = AccentColor.Coral,
                driveAccountEmail = LAN_SPACE_ACCOUNT_SENTINEL,
            )
            val spacesTree = SpacesTree(
                spaces = listOf(
                    SpaceBranch(
                        space = personalSpace,
                        tree = NotesTree(folders = listOf(FolderBranch(folder = outFolder, notes = emptyList()))),
                    ),
                ),
            )
            val sharedOut = listOf(
                SharedOutEntity(
                    accountKey = "main",
                    itemKind = SHARED_KIND_FOLDER,
                    itemUuid = "folder-atlas",
                    driveFileId = "drv-1",
                    manifestFileId = "man-1",
                    shareUrl = "https://noteelus.example/atlas",
                    sharedAtMillis = 1_766_232_000_000L,
                    accessMode = SHARED_MODE_READ_WRITE,
                    collaboratorManifestIdsCsv = "collab-1,collab-2",
                ),
            )
            val sharedIn = listOf(
                SharedLinkEntity(
                    id = 5L,
                    manifestFileId = "man-in-1",
                    kind = SHARED_KIND_NOTE,
                    title = "Checklist camping",
                    ownerEmail = "bob@gmail.com",
                    accessMode = SHARED_MODE_READ_ONLY,
                ),
            )
            val sprintRoom = LanRoomAnnouncement(
                roomUuid = "room-sprint-q1",
                roomName = "Sprint Q1",
                accentColor = "Blue",
                hostDeviceId = "dev-marc",
                requiresPassword = true,
            )
            val peers = listOf(
                LanPeer(
                    deviceId = "dev-marc",
                    deviceName = "MacBook Pro de Marc",
                    host = "192.168.1.18",
                    port = 4242,
                    activeRooms = listOf(sprintRoom),
                ),
                LanPeer(
                    deviceId = "dev-pixel",
                    deviceName = "Pixel 9",
                    host = "192.168.1.42",
                    port = 4242,
                    activeRooms = emptyList(),
                ),
            )
            val copiedUrls = mutableListOf<String>()
            val joinedRooms = mutableListOf<Pair<String, String>>()

            TestScene(width = 480, height = 1000, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light) {
                    Box(Modifier.fillMaxSize().background(Notee.colors.cardBg).padding(8.dp)) {
                        SharingSettingsPanel(
                            sharedOutItems = sharedOut,
                            sharedLinks = sharedIn,
                            lanSpaces = listOf(lanSpace),
                            lanRoomStatuses = mapOf("room-atelier" to LanRoomStatus("room-atelier", listOf("Marc", "Claire"))),
                            lanProtectedRoomUuids = setOf("room-atelier"),
                            discoveredLanPeers = peers,
                            spacesTree = spacesTree,
                            callbacks = SharingSettingsCallbacks(
                                onCopyShareUrl = { copiedUrls += it },
                                onJoinLanRoom = { room, peer -> joinedRooms += room.roomUuid to peer.deviceId },
                            ),
                        )
                    }
                }
            }.use { scene ->
                scene.settle()
                val allTexts = scene.texts.map { it.first }
                assertTrue(allTexts.contains("Partagés par moi"), "Missing outgoing header: $allTexts")
                assertTrue(allTexts.contains("Partagés avec moi"), "Missing incoming header: $allTexts")
                assertTrue(allTexts.contains("Espaces LAN"), "Missing LAN spaces header: $allTexts")
                assertTrue(allTexts.contains("Instances LAN détectées"), "Missing detected LAN peers header: $allTexts")
                assertTrue(allTexts.contains("Projet Atlas"))
                assertTrue(allTexts.contains("Checklist camping"))
                assertTrue(allTexts.contains("Atelier Design"))
                assertTrue(allTexts.contains("MacBook Pro de Marc"))
                assertTrue(allTexts.contains("Sprint Q1"))
                assertTrue(allTexts.any { it.contains("192.168.1.42") && it.contains("Disponible sur le réseau local") })

                val copyBtn = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "sharing_copy_out_folder-atlas" },
                )
                scene.clickAt(copyBtn.center.x, copyBtn.center.y)
                scene.settle()
                assertEquals(listOf("https://noteelus.example/atlas"), copiedUrls)

                // Switch to Reçus tab
                val inTab = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "sharing_tab_incoming" },
                )
                scene.clickAt(inTab.center.x, inTab.center.y)
                scene.settle()
                val inTexts = scene.texts.map { it.first }
                assertTrue(inTexts.contains("Checklist camping"))
                assertFalse(inTexts.contains("Projet Atlas"))
                assertFalse(inTexts.contains("Atelier Design"))

                // Switch to LAN tab and join Sprint Q1
                val lanTab = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "sharing_tab_lan" },
                )
                scene.clickAt(lanTab.center.x, lanTab.center.y)
                scene.settle()
                val joinBtn = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "sharing_join_lan_room-sprint-q1" },
                )
                scene.clickAt(joinBtn.center.x, joinBtn.center.y)
                scene.settle()
                assertEquals(listOf("room-sprint-q1" to "dev-marc"), joinedRooms)
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun emptyStateShowsHintAndConnectAction() {
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            var connectClicked = 0
            TestScene(width = 480, height = 400, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Dark) {
                    Box(Modifier.fillMaxSize().background(Notee.colors.cardBg).padding(8.dp)) {
                        SharingSettingsPanel(
                            sharedOutItems = emptyList(),
                            sharedLinks = emptyList(),
                            lanSpaces = emptyList(),
                            lanRoomStatuses = emptyMap(),
                            lanProtectedRoomUuids = emptySet(),
                            discoveredLanPeers = emptyList(),
                            spacesTree = SpacesTree(),
                            callbacks = SharingSettingsCallbacks(onOpenConnectSharedLink = { connectClicked += 1 }),
                        )
                    }
                }
            }.use { scene ->
                scene.settle()
                assertTrue(scene.texts.any { it.first == "Aucun élément partagé" })
                val btn = assertNotNull(
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "sharing_connect_link_empty" },
                )
                scene.clickAt(btn.center.x, btn.center.y)
                scene.settle()
                assertEquals(1, connectClicked)
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }
}
