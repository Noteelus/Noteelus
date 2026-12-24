package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.drive.ConflictChoice
import com.melanoxy.noteelus.data.drive.ConflictSide
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.data.drive.DriveConflict
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.feature.settings.SettingsScreen
import com.melanoxy.noteelus.feature.settings.SettingsSection
import com.melanoxy.noteelus.feature.shell.drive.DriveConflictHost
import com.melanoxy.noteelus.feature.shell.drive.DriveConflictQueue
import com.melanoxy.noteelus.feature.shell.drive.ProvideDriveConflictQueue
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_drive_account_menu
import com.melanoxy.noteelus.core.resources.drive_conflict_apply_to_all
import com.melanoxy.noteelus.core.resources.drive_conflict_choose
import com.melanoxy.noteelus.core.resources.drive_conflict_choose_for_all
import com.melanoxy.noteelus.core.resources.drive_conflict_dialog_title
import com.melanoxy.noteelus.core.resources.drive_conflict_keep_this_device
import com.melanoxy.noteelus.core.resources.drive_conflict_later
import com.melanoxy.noteelus.core.resources.drive_open_folder
import com.melanoxy.noteelus.core.resources.drive_sign_in
import com.melanoxy.noteelus.core.resources.drive_sign_out
import com.melanoxy.noteelus.core.resources.drive_sign_out_confirm_title
import com.melanoxy.noteelus.core.resources.drive_sync_now
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.core.filekit.AppConfiguration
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
        val folder = MutableStateFlow<String?>(null)
        override val folderId: Flow<String?> = folder
        override fun start() {}
        override suspend fun syncNow() { syncs.incrementAndGet() }
        override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {
            synchronized(resolved) { resolved += conflict.noteUuid to choice }
            list.value = list.value.filter { it.noteUuid != conflict.noteUuid }
        }
        override suspend fun resolveAll(conflicts: List<DriveConflict>, choice: ConflictChoice) {
            synchronized(resolved) { conflicts.forEach { resolved += it.noteUuid to choice } }
            val ids = conflicts.map { it.noteUuid }.toSet()
            list.value = list.value.filter { it.noteUuid !in ids }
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
                        initialExpandedSections = setOf(SettingsSection.GOOGLE),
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

    private fun TestScene.clickDescription(desc: String) {
        val all = allBoundsOf { node -> node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(desc) == true }
        check(all.isNotEmpty()) { "No icon « $desc » on the screen" }
        val target = all.first().center
        clickAt(target.x, target.y)
    }

    private fun TestScene.showsDescription(desc: String) =
        allBoundsOf { node -> node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(desc) == true }.isNotEmpty()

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
            app.waitUntil("the signed-in rows") { scene.showsDescription(syncNow) }
            scene.clickDescription(syncNow)
            app.waitUntil("syncNow called") { sync.syncs.get() == 1 }

            val menuLabel = getString(Res.string.a11y_drive_account_menu)
            val signOut = getString(Res.string.drive_sign_out)
            val confirmTitle = getString(Res.string.drive_sign_out_confirm_title)
            scene.clickDescription(menuLabel)
            app.waitUntil("the ••• menu") { scene.shows(signOut) }
            scene.clickText(signOut)
            app.waitUntil("the confirmation") { scene.shows(confirmTitle) }
            assertEquals(0, auth.signOuts.get(), "nothing before the owner confirms")
            val confirmBounds = scene.allBoundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == signOut } == true
            }.last()
            assertTrue(confirmBounds.height > 0f, "Confirm button must be visibly sized inside SettingsScreen")
            scene.clickAt(confirmBounds.center.x, confirmBounds.center.y)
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

    @Test
    fun chooseForAllFromSettingsResolvesEveryPutOffConflictInOneChoice() = runBlocking {
        val conflict2 = conflict.copy(
            noteUuid = "u2",
            noteId = 2,
            thisDevice = conflict.thisDevice.copy(title = "Lecture"),
            drive = conflict.drive.copy(title = "Lecture", text = "roman"),
        )
        val sync = FakeSync(MutableStateFlow(listOf(conflict, conflict2)))
        val queue = DriveConflictQueue()
        queue.putOffAll(listOf("u1", "u2"))
        scene(FakeAuth(DriveAccount.SignedIn("a@b.c")), sync, queue).use { scene ->
            val chooseForAll = getString(Res.string.drive_conflict_choose_for_all)
            val title = getString(Res.string.drive_conflict_dialog_title)
            val applyAll = getString(Res.string.drive_conflict_apply_to_all, 2)
            app.waitUntil("Choose for all in settings") { scene.shows(chooseForAll) }
            scene.clickText(chooseForAll)

            app.waitUntil("dialog open with apply-to-all") { scene.shows(title) && scene.shows(applyAll) }
            scene.clickText(getString(Res.string.drive_conflict_keep_this_device))
            app.waitUntil("both resolved") { synchronized(sync.resolved) { sync.resolved.size == 2 } }
            app.waitUntil("dialog closed") { !scene.shows(title) }
            assertEquals(
                listOf("u1" to ConflictChoice.ThisDevice, "u2" to ConflictChoice.ThisDevice),
                synchronized(sync.resolved) { sync.resolved.toList() },
            )
        }
    }

    private class RecordingUriHandler : UriHandler {
        val opened = java.util.concurrent.CopyOnWriteArrayList<String>()
        override fun openUri(uri: String) { opened += uri }
    }

    // « Ouvrir le dossier Drive »: only signed in and once the folder's id is known, and it opens
    // the folder through the app's way of opening a link
    @Test
    fun theDriveFolderOpensOnlyWhenSignedInAndKnown() = runBlocking {
        val label = getString(Res.string.drive_open_folder)
        val auth = FakeAuth(DriveAccount.SignedOut)
        val sync = FakeSync(MutableStateFlow(emptyList()))
        val links = RecordingUriHandler()
        TestScene {
            CompositionLocalProvider(LocalUriHandler provides links) {
                NoteeTheme {
                    SettingsScreen(
                        onClose = {},
                        userPreferencesRepository = app.userPreferencesRepository,
                        noteRepository = app.noteRepository,
                        sharedComponentViewModel = app.sharedComponentViewModel,
                        fileStorageManager = app.fileStorageManager,
                        driveAuth = auth,
                        driveSync = sync,
                        initialExpandedSections = setOf(SettingsSection.GOOGLE),
                    )
                }
            }
        }.use { scene ->
            val menuLabel = getString(Res.string.a11y_drive_account_menu)
            app.waitUntil("the sign-in button") { scene.shows(getString(Res.string.drive_sign_in)) }
            sync.folder.value = "folder-42"
            app.settle()
            assertTrue(!scene.showsDescription(menuLabel), "not signed in: no account menu")

            auth.account.value = DriveAccount.SignedIn("a@b.c")
            sync.folder.value = null
            app.waitUntil("the signed-in rows") { scene.showsDescription(menuLabel) }
            scene.clickDescription(menuLabel)
            app.waitUntil("menu open without folder") { scene.shows(getString(Res.string.drive_sign_out)) }
            assertTrue(!scene.shows(label), "no folder yet: no Open folder entry")
            // Close menu by pressing Escape or clicking outside
            scene.clickAt(2f, 2f)
            app.waitUntil("menu closed") { !scene.shows(getString(Res.string.drive_sign_out)) }

            sync.folder.value = "folder-42"
            app.settle()
            scene.clickDescription(menuLabel)
            app.waitUntil("the entry in menu") { scene.shows(label) }
            scene.clickText(label)
            app.waitUntil("the link opened") { links.opened.isNotEmpty() }
            assertEquals(listOf("https://drive.google.com/drive/folders/folder-42"), links.opened.toList())
        }
    }

    // The Drive warning of the window asks Réglages for the Drive section: the screen opens and
    // scrolls there, in a panel short enough that the Drive rows start out of sight
    @Test
    fun reglagesScrollToTheDriveSectionWhenTheWarningAsks() = runBlocking {
        val auth = FakeAuth(DriveAccount.SignedIn("a@b.c"))
        val sync = FakeSync(MutableStateFlow(emptyList()))
        loadKoinModules(module { single<DriveSync> { sync } })
        val panel = 200f
        // As the warning does when Réglages are closed: the request comes before the screen
        app.noteeManager.requestSettingsAtDrive()
        TestScene {
            NoteeTheme {
                Box(Modifier.size(800.dp, panel.dp)) {
                    SettingsScreen(
                        onClose = {},
                        userPreferencesRepository = app.userPreferencesRepository,
                        noteRepository = app.noteRepository,
                        sharedComponentViewModel = app.sharedComponentViewModel,
                        fileStorageManager = app.fileStorageManager,
                        driveAuth = auth,
                        driveSync = sync,
                        initialExpandedSections = setOf(SettingsSection.GOOGLE),
                    )
                }
            }
        }.use { scene ->
            app.waitUntil("the request answered") {
                scene.clockMillis += 100 // the scroll is an animation
                !app.noteeManager.driveSectionRequestedStateFlow.value
            }
            // Bounds in the root are clipped: a row out of sight has no height
            app.waitUntil("the Drive rows in the panel") {
                scene.clockMillis += 100
                scene.texts.firstOrNull { it.first == "a@b.c" }?.second?.let { it.height > 0f && it.bottom <= panel } == true
            }
        }
    }
}
