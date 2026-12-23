@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.lan.FakeLanTransport
import com.melanoxy.noteelus.data.lan.InMemoryLanNetwork
import com.melanoxy.noteelus.data.lan.LanSpaceService
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.LAN_SPACE_ACCOUNT_SENTINEL
import com.melanoxy.noteelus.data.local.domain.entities.space.isLanSpace
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.lock.InMemoryLockStore
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.data.services.InMemoryFileStorageManager
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.ExplorerContent
import com.melanoxy.noteelus.ui.theme.AppearanceState
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_space_new
import noteelus.composeapp.generated.resources.a11y_space_new_with_lan
import noteelus.composeapp.generated.resources.dialog_box_confirm_button
import noteelus.composeapp.generated.resources.lan_space_badge
import noteelus.composeapp.generated.resources.lan_space_create_title
import noteelus.composeapp.generated.resources.lan_space_create_with_peer
import noteelus.composeapp.generated.resources.lan_space_invite_accept
import noteelus.composeapp.generated.resources.lan_space_join_password_title
import noteelus.composeapp.generated.resources.lan_space_join_room
import noteelus.composeapp.generated.resources.space_create_title
import org.jetbrains.compose.resources.getString
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class LanSpaceUiTest {

    private val network = InMemoryLanNetwork()
    private val realLocale = Locale.getDefault()

    @BeforeTest
    fun setLocale() {
        Locale.setDefault(Locale.US)
    }

    @AfterTest
    fun tearDown() {
        Locale.setDefault(realLocale)
    }

    private fun described(name: String): (SemanticsNode) -> Boolean =
        { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(name) == true }

    @Test
    fun spaceBarPlusShowsLanOptionsWhenPeerDetectedAndCreatesCleanLanSpaceSlot(): Unit = runBlocking {
        val app1 = EditorTestApp(
            lanSpaceServiceFactory = { db, repo, scope ->
                val t1 = FakeLanTransport(network, "ui-peer-1", "iMac Pro", 6101)
                LanSpaceService(t1, db, repo, scope).also { it.start() }
            }
        )
        // Lightweight backend peer on the same LAN (avoids starting a second Koin singleton)
        val peerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val peerDb = inMemoryNoteeDatabase()
        val peerRepo = NoteRepositoryImp(
            folderDao = peerDb.folderDao(),
            noteDao = peerDb.noteDao(),
            explorerOrderDao = peerDb.explorerOrderDao(),
            trashDao = peerDb.trashDao(),
            containerDao = peerDb.containerDao(),
            applicationScope = peerScope,
            autosaveDebounceMillis = 60_000,
            appearanceState = AppearanceState(),
            spaceDao = peerDb.spaceDao(),
        )
        val peerTransport = FakeLanTransport(network, "ui-peer-2", "Pixel 9", 6102)
        val peerService = LanSpaceService(peerTransport, peerDb, peerRepo, peerScope, InMemoryFileStorageManager())
        peerService.start()
        try {
            app1.noteRepository.ensureDefaultSpace("Personal")
            app1.noteRepository.createFolder(FolderEntity(name = "Notes"))

            val addWithLanLabel = getString(Res.string.a11y_space_new_with_lan)
            val addPlainLabel = getString(Res.string.a11y_space_new)
            val createWithPeerText = getString(Res.string.lan_space_create_with_peer, "Pixel 9")
            val lanBadgeText = getString(Res.string.lan_space_badge)

            val scene = TestScene(width = 560, height = 720, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light) {
                    Column(Modifier.fillMaxSize()) {
                        ExplorerContent(actionBarUiState = app1.sharedComponentViewModel.actionBarUiState)
                    }
                }
            }
            try {
                // Initially peer2 is discovered -> '+' carries the LAN accessibility label
                app1.waitUntil("peer discovered and button rendered") {
                    scene.clockMillis += 16
                    scene.renderFrame()
                    app1.lanSpaceService!!.discoveredPeersFlow.value.any { it.deviceId == "ui-peer-2" } &&
                        scene.boundsOf(described(addWithLanLabel)) != null
                }

                // Clicking '+' opens LAN Space chooser menu in popup
                scene.clickOn(described(addWithLanLabel))
                app1.waitUntil("LAN chooser popup opens") {
                    scene.clockMillis += 30
                    scene.renderFrame()
                    scene.popupCount == 1 && scene.popupTexts.any { it.first == createWithPeerText }
                }

                // Clicking "LAN Space with Pixel 9" opens CreateLanSpaceDialog; confirm creation
                val entryBounds = scene.popupTexts.first { it.first == createWithPeerText }.second
                scene.clickAt(entryBounds.center.x, entryBounds.center.y)
                app1.waitUntil("create LAN Space dialog opens") {
                    app1.noteeManager.dialogs.lastOrNull()?.dialogTitleResourceId == Res.string.lan_space_create_title
                }
                val createDialog = app1.noteeManager.dialogs.last()
                val confirmLabel = getString(Res.string.dialog_box_confirm_button)
                TestScene(width = 560, height = 720, density = 1f) {
                    NoteeTheme(themeMode = ThemeMode.Light) {
                        createDialog.wholeContent!! { next -> if (next == null) app1.noteeManager.dialogs.clear() }
                    }
                }.use { dialogScene ->
                    app1.waitUntil("confirm button renders") {
                        dialogScene.clockMillis += 16
                        dialogScene.renderFrame()
                        dialogScene.texts.any { it.first == confirmLabel }
                    }
                    val confirmBounds = dialogScene.texts.first { it.first == confirmLabel }.second
                    dialogScene.clickAt(confirmBounds.center.x, confirmBounds.center.y)
                    app1.waitUntil("lan space created and active") {
                        dialogScene.clockMillis += 30
                        dialogScene.renderFrame()
                        app1.noteRepository.getSpacesTreeFlow().first().activeBranch()?.space?.isLanSpace == true
                    }
                }

                val renderedTexts = scene.texts.map { it.first }
                assertTrue(renderedTexts.any { lanBadgeText in it })
                assertFalse(renderedTexts.any { LAN_SPACE_ACCOUNT_SENTINEL in it })

                // Cleanly close second peer -> '+' falls back to normal plain New Space click
                peerService.stop()
                withTimeout(3_000L) {
                    while (app1.lanSpaceService!!.discoveredPeersFlow.value.isNotEmpty()) {
                        delay(20)
                    }
                }
                app1.waitUntil("plain add button restored") {
                    scene.clockMillis += 16
                    scene.renderFrame()
                    scene.boundsOf(described(addPlainLabel)) != null
                }
                scene.clickOn(described(addPlainLabel))
                val lastDialog = assertNotNull(app1.noteeManager.dialogs.lastOrNull())
                assertEquals(Res.string.space_create_title, lastDialog.dialogTitleResourceId)
            } finally {
                scene.close()
            }
        } finally {
            peerService.stop()
            peerScope.cancel()
            peerDb.close()
            app1.lanSpaceService?.stop()
            app1.close()
        }
    }

    @Test
    fun joiningPasswordProtectedLanRoomOpensPasswordPrompt(): Unit = runBlocking {
        val app1 = EditorTestApp(
            lanSpaceServiceFactory = { db, repo, scope ->
                val t1 = FakeLanTransport(network, "ui-pwd-1", "iMac Pro", 6201)
                LanSpaceService(
                    transport = t1,
                    database = db,
                    noteRepository = repo,
                    scope = scope,
                    roomKeyStore = InMemoryLockStore(),
                    passwordIterations = 100_000,
                ).also { it.start() }
            }
        )
        val peerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val peerDb = inMemoryNoteeDatabase()
        val peerRepo = NoteRepositoryImp(
            folderDao = peerDb.folderDao(),
            noteDao = peerDb.noteDao(),
            explorerOrderDao = peerDb.explorerOrderDao(),
            trashDao = peerDb.trashDao(),
            containerDao = peerDb.containerDao(),
            applicationScope = peerScope,
            autosaveDebounceMillis = 60_000,
            appearanceState = AppearanceState(),
            spaceDao = peerDb.spaceDao(),
        )
        val peerTransport = FakeLanTransport(network, "ui-pwd-2", "Pixel 9", 6202)
        val peerService = LanSpaceService(
            transport = peerTransport,
            database = peerDb,
            noteRepository = peerRepo,
            scope = peerScope,
            storage = InMemoryFileStorageManager(),
            roomKeyStore = InMemoryLockStore(),
            passwordIterations = 100_000,
        )
        peerService.start()
        try {
            app1.noteRepository.ensureDefaultSpace("Personal")
            app1.noteRepository.createFolder(FolderEntity(name = "Notes"))
            peerRepo.ensureDefaultSpace("Personal")
            peerService.createLanSpace("Locked Studio", password = "secret")

            val addWithLanLabel = getString(Res.string.a11y_space_new_with_lan)
            val joinRoomText = getString(Res.string.lan_space_join_room, "Locked Studio", "Pixel 9")

            val scene = TestScene(width = 560, height = 720, density = 1f) {
                NoteeTheme(themeMode = ThemeMode.Light) {
                    Column(Modifier.fillMaxSize()) {
                        ExplorerContent(actionBarUiState = app1.sharedComponentViewModel.actionBarUiState)
                    }
                }
            }
            try {
                app1.waitUntil("protected room discovered") {
                    scene.clockMillis += 16
                    scene.renderFrame()
                    app1.lanSpaceService!!.discoveredPeersFlow.value.any { p ->
                        p.activeRooms.any { it.roomName == "Locked Studio" && it.requiresPassword }
                    } && scene.boundsOf(described(addWithLanLabel)) != null
                }

                scene.clickOn(described(addWithLanLabel))
                app1.waitUntil("join menu entry appears") {
                    scene.clockMillis += 30
                    scene.renderFrame()
                    scene.popupCount == 1 && scene.popupTexts.any { it.first == joinRoomText }
                }

                val joinBounds = scene.popupTexts.first { it.first == joinRoomText }.second
                scene.clickAt(joinBounds.center.x, joinBounds.center.y)
                app1.waitUntil("password prompt dialog opens") {
                    app1.noteeManager.dialogs.lastOrNull()?.dialogTitleResourceId == Res.string.lan_space_join_password_title
                }
                val promptDialog = app1.noteeManager.dialogs.last()
                assertNotNull(promptDialog.wholeContent)
                assertEquals(Res.string.lan_space_join_password_title, promptDialog.dialogTitleResourceId)
            } finally {
                scene.close()
            }
        } finally {
            peerService.stop()
            peerScope.cancel()
            peerDb.close()
            app1.lanSpaceService?.stop()
            app1.close()
        }
    }
}
