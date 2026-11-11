package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.drive.ConflictChoice
import com.melanoxy.noteelus.data.drive.ConflictSide
import com.melanoxy.noteelus.data.drive.DriveAccount
import com.melanoxy.noteelus.data.drive.DriveAuth
import com.melanoxy.noteelus.data.drive.DriveConflict
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.ui.components.items.drive.DriveConflictHost
import com.melanoxy.noteelus.ui.components.items.drive.DriveConflictQueue
import com.melanoxy.noteelus.ui.components.items.drive.ProvideDriveConflictQueue
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.drive_conflict_choose
import noteelus.composeapp.generated.resources.drive_conflict_dialog_title
import noteelus.composeapp.generated.resources.drive_conflict_keep_this_device
import noteelus.composeapp.generated.resources.drive_conflict_later
import noteelus.composeapp.generated.resources.drive_sign_in
import noteelus.composeapp.generated.resources.drive_sign_out
import noteelus.composeapp.generated.resources.drive_sync_now
import noteelus.composeapp.generated.resources.drive_sync_sign_conflicts
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import org.jetbrains.compose.resources.getString
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

// Réglages and the conflict dialog as App puts them together: each button reaches DriveAuth or
// DriveSync, and a conflict put off comes back from Réglages
class DriveWiringTest {

    private val app = EditorTestApp()

    @AfterTest
    fun closeApp() = app.close()

    private class FakeAuth(start: DriveAccount) : DriveAuth {
        val signIns = AtomicInteger(0)
        val signOuts = AtomicInteger(0)
        override val account = MutableStateFlow(start)
        override suspend fun accessToken(forceRefresh: Boolean): String? = null
        override suspend fun signIn() { signIns.incrementAndGet() }
        override suspend fun signOut() { signOuts.incrementAndGet() }
    }

    private class FakeSync(val list: MutableStateFlow<List<DriveConflict>>) : DriveSync {
        val syncs = AtomicInteger(0)
        val resolved = mutableListOf<Pair<String, ConflictChoice>>()
        override val state: StateFlow<DriveSyncState> = MutableStateFlow(DriveSyncState.Synced(Instant.parse("2026-03-05T10:20:00Z")))
        override val conflicts: Flow<List<DriveConflict>> = list
        override fun start() {}
        override suspend fun syncNow() { syncs.incrementAndGet() }
        override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {
            synchronized(resolved) { resolved += conflict.noteUuid to choice }
            list.value = list.value.filter { it.noteUuid != conflict.noteUuid }
        }
    }

    private val conflict = DriveConflict(
        noteUuid = "u1", noteId = 1,
        thisDevice = ConflictSide("Courses", "lait", false, Instant.parse("2026-03-05T10:20:00Z")),
        drive = ConflictSide("Courses", "pain", false, Instant.parse("2026-03-05T11:20:00Z")),
        driveDeletedForGood = false, mergingByHand = false,
    )

    private fun scene(auth: FakeAuth, sync: FakeSync, queue: DriveConflictQueue = DriveConflictQueue()) = TestScene {
        NoteeTheme {
            ProvideDriveConflictQueue(queue) {
                Box {
                    SettingsScreen(
                        onClose = {},
                        userPreferencesRepository = app.userPreferencesRepository,
                        noteRepository = app.noteRepository,
                        sharedComponentViewModel = app.sharedComponentViewModel,
                        fileStorageManager = app.fileStorageManager,
                        driveAuth = auth,
                        driveSync = sync,
                    )
                    DriveConflictHost(sync, queue)
                }
            }
        }
    }

    private fun TestScene.clickText(text: String, last: Boolean = false) {
        val all = allBoundsOf { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true }
        check(all.isNotEmpty()) { "No « $text » on the screen" }
        val target = (if (last) all.last() else all.first()).center
        clickAt(target.x, target.y)
    }

    private fun TestScene.shows(text: String) = texts.any { it.first == text }

    @Test
    fun signInSyncNowAndSignOutReachTheFacade() = runBlocking {
        val auth = FakeAuth(DriveAccount.SignedOut)
        val sync = FakeSync(MutableStateFlow(emptyList()))
        scene(auth, sync).use { scene ->
            val signIn = getString(Res.string.drive_sign_in)
            app.waitUntil("the sign-in button") { scene.shows(signIn) }
            scene.clickText(signIn)
            app.waitUntil("signIn called") { auth.signIns.get() == 1 }

            auth.account.value = DriveAccount.SignedIn("a@b.c")
            val syncNow = getString(Res.string.drive_sync_now)
            app.waitUntil("the signed-in rows") { scene.shows(syncNow) }
            scene.clickText(syncNow)
            app.waitUntil("syncNow called") { sync.syncs.get() == 1 }

            val signOut = getString(Res.string.drive_sign_out)
            scene.clickText(signOut)
            app.waitUntil("the confirmation") { scene.texts.count { it.first == signOut } >= 2 }
            assertEquals(0, auth.signOuts.get(), "nothing before the owner confirms")
            scene.clickText(signOut, last = true)
            app.waitUntil("signOut called") { auth.signOuts.get() == 1 }
        }
    }

    @Test
    fun aConflictPutOffComesBackFromReglagesAndASettledOneIsAskedAgainWhenItReturns() = runBlocking {
        val list = MutableStateFlow(listOf(conflict))
        val sync = FakeSync(list)
        scene(FakeAuth(DriveAccount.SignedIn("a@b.c")), sync).use { scene ->
            val title = getString(Res.string.drive_conflict_dialog_title)
            app.waitUntil("the dialog") { scene.shows(title) }

            scene.clickText(getString(Res.string.drive_conflict_later))
            app.waitUntil("the dialog put off") { !scene.shows(title) }

            scene.clickText(getString(Res.string.drive_conflict_choose))
            app.waitUntil("the dialog back from Réglages") { scene.shows(title) }

            scene.clickText(getString(Res.string.drive_conflict_keep_this_device))
            app.waitUntil("resolved") { synchronized(sync.resolved) { sync.resolved.size == 1 } }
            app.waitUntil("the dialog gone") { !scene.shows(title) }
            assertEquals("u1" to ConflictChoice.ThisDevice, synchronized(sync.resolved) { sync.resolved.single() })

            // The same note in conflict again after a later sync is a new question
            app.settle()
            list.value = listOf(conflict.copy(drive = conflict.drive.copy(text = "beurre")))
            app.waitUntil("asked again") { scene.shows(title) }
            assertTrue(scene.shows(title))
        }
    }

    // The explorer's sign counts only what waits on the owner: a note merged by hand is in his hands
    @Test
    fun theExplorersSignCountsTheConflictsToAnswer() = runBlocking {
        val list = MutableStateFlow<List<DriveConflict>>(emptyList())
        loadKoinModules(module { single<DriveSync> { FakeSync(list) } })
        app.folder("Projets", "Idées" to "x")
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { scene ->
            app.settle()
            scene.clickAt(21f, 24f) // the menu at the top of the left bar opens the explorer
            app.waitUntil("the explorer") { scene.shows("Projets") }
            // Only now: the conflict's dialog would take the click
            list.value = listOf(conflict, conflict.copy(noteUuid = "u2", mergingByHand = true))
            val one = getString(Res.string.drive_sync_sign_conflicts, 1)
            app.waitUntil("the sign with one conflict", timeoutMillis = 5_000) { scene.shows(one) }
            assertTrue(scene.texts.none { it.first == getString(Res.string.drive_sync_sign_conflicts, 2) })
        }
    }
}
