package com.melanoxy.noteelus.ui.components.items.drive

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.drive.ConflictChoice
import com.melanoxy.noteelus.data.drive.ConflictSide
import com.melanoxy.noteelus.data.drive.DriveConflict
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncError
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.feature.shell.drive.DriveConflictQueue
import com.melanoxy.noteelus.feature.shell.drive.DriveProblem
import com.melanoxy.noteelus.feature.shell.drive.DriveWarning
import com.melanoxy.noteelus.feature.shell.drive.DriveWarningIcon
import com.melanoxy.noteelus.feature.shell.drive.ProvideDriveConflictQueue
import com.melanoxy.noteelus.feature.shell.drive.driveProblemOf
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.feature.shell.noteeTab.NoteTabStateItem
import com.melanoxy.noteelus.feature.shell.noteeTab.NoteeTabContent
import com.melanoxy.noteelus.feature.shell.noteeTab.NoteeTabUiState
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.drive_warning_conflict
import com.melanoxy.noteelus.core.resources.drive_warning_encrypted_twice
import com.melanoxy.noteelus.core.resources.drive_warning_taken_out
import com.melanoxy.noteelus.core.resources.drive_warning_failed
import com.melanoxy.noteelus.core.resources.drive_warning_offline
import com.melanoxy.noteelus.core.resources.drive_warning_reconnect
import org.jetbrains.compose.resources.getString
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

// The warning icon of the window's top right: it shows for the three problems of Drive only, says
// which in its tooltip, and a click opens what settles it
class DriveWarningTest {

    private val app = EditorTestApp()

    @AfterTest
    fun closeApp() = app.close()

    private val at = Instant.parse("2026-03-05T10:20:00Z")

    private fun conflict(uuid: String = "u1", mergingByHand: Boolean = false) = DriveConflict(
        noteUuid = uuid, noteId = 1,
        thisDevice = ConflictSide("Courses", "lait", false, at),
        drive = ConflictSide("Courses", "pain", false, at),
        driveDeletedForGood = false, mergingByHand = mergingByHand,
    )

    private class FakeSync(
        state: DriveSyncState,
        conflicts: List<DriveConflict>,
    ) : DriveSync {
        override val state = MutableStateFlow(state)
        val list = MutableStateFlow(conflicts)
        override val conflicts: Flow<List<DriveConflict>> = list
        override fun start() {}
        override suspend fun syncNow() {}
        override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {}
    }

    private fun TestScene.warning() = boundsOf { node ->
        node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.isNotBlank() } == true
    }

    @Test
    fun theProblemIsChosenFromTheStateAndTheConflicts() {
        val synced = DriveSyncState.Synced(at)
        // Nothing to tell
        for (state in listOf(DriveSyncState.Off, DriveSyncState.Syncing, synced)) {
            assertNull(driveProblemOf(state, emptyList()), "nothing for $state")
        }
        assertEquals(DriveProblem.Offline, driveProblemOf(DriveSyncState.Offline, emptyList()))
        // A note merged by hand is in the owner's hands already
        assertNull(driveProblemOf(synced, listOf(conflict(mergingByHand = true))))
        assertEquals(DriveProblem.Offline, driveProblemOf(DriveSyncState.Offline, listOf(conflict(mergingByHand = true))))
        assertEquals(DriveProblem.Conflict, driveProblemOf(synced, listOf(conflict())))
        assertEquals(DriveProblem.Conflict, driveProblemOf(DriveSyncState.Offline, listOf(conflict())))
        // A conflict comes before a failure: its dialog is the first thing to settle
        assertEquals(DriveProblem.Conflict, driveProblemOf(DriveSyncState.Error(DriveSyncError.Drive), listOf(conflict())))
        assertEquals(DriveProblem.SignIn, driveProblemOf(DriveSyncState.Error(DriveSyncError.MustReconnect), emptyList()))
        for (error in listOf(DriveSyncError.RateLimited, DriveSyncError.Drive, DriveSyncError.Unexpected)) {
            assertEquals(DriveProblem.SyncFailed, driveProblemOf(DriveSyncState.Error(error), emptyList()))
        }
        // A container encrypted on two devices, kept out of Drive here: said while nothing else is wrong,
        // after a conflict and a failure, which have something to click
        assertEquals(DriveProblem.EncryptedTwice, driveProblemOf(synced, emptyList(), listOf("Coffre")))
        assertEquals(DriveProblem.EncryptedTwice, driveProblemOf(DriveSyncState.Offline, listOf(conflict(mergingByHand = true)), listOf("Coffre")))
        assertEquals(DriveProblem.Conflict, driveProblemOf(synced, listOf(conflict()), listOf("Coffre")))
        assertEquals(DriveProblem.SyncFailed, driveProblemOf(DriveSyncState.Error(DriveSyncError.Drive), emptyList(), listOf("Coffre")))
        // Notes taken out on another device, waiting for the password here: after all the others
        assertEquals(DriveProblem.TakenOutElsewhere, driveProblemOf(synced, emptyList(), emptyList(), takenOut = 1))
        assertEquals(DriveProblem.TakenOutElsewhere, driveProblemOf(DriveSyncState.Offline, emptyList(), emptyList(), takenOut = 1))
        assertEquals(DriveProblem.EncryptedTwice, driveProblemOf(synced, emptyList(), listOf("Coffre"), takenOut = 1))
    }

    @Test
    fun nothingIsDrawnWithoutAProblemAndEachProblemSaysWhichInItsDescription() = runBlocking {
        TestScene { NoteeTheme { DriveWarningIcon(problem = null, onClick = {}) } }.use { scene ->
            assertNull(scene.warning())
        }
        val said = mapOf(
            DriveProblem.Conflict to getString(Res.string.drive_warning_conflict),
            DriveProblem.SignIn to getString(Res.string.drive_warning_reconnect),
            DriveProblem.SyncFailed to getString(Res.string.drive_warning_failed),
            DriveProblem.Offline to getString(Res.string.drive_warning_offline),
            DriveProblem.EncryptedTwice to getString(Res.string.drive_warning_encrypted_twice),
            DriveProblem.TakenOutElsewhere to getString(Res.string.drive_warning_taken_out),
        )
        assertEquals(DriveProblem.entries.toSet(), said.keys)
        assertEquals(6, said.values.toSet().size, "six problems, six different sentences")
        for ((problem, sentence) in said) {
            TestScene { NoteeTheme { DriveWarningIcon(problem = problem, onClick = {}) } }.use { scene ->
                assertNotNull(scene.warning(), "the icon for $problem")
                val described = scene.boundsOf { node ->
                    node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(sentence) == true
                }
                assertNotNull(described, "the sentence for $problem")
            }
        }
    }

    @Test
    fun aClickOnTheIconIsPassedOn() = runBlocking {
        val clicks = AtomicInteger(0)
        TestScene { NoteeTheme { DriveWarningIcon(problem = DriveProblem.SyncFailed, onClick = { clicks.incrementAndGet() }) } }.use { scene ->
            // Its label may be known before it is laid out: the click waits for its size
            app.waitUntil("the icon is laid out") { scene.warning()?.isEmpty == false }
            val bounds = checkNotNull(scene.warning())
            scene.clickAt(bounds.center.x, bounds.center.y)
            app.waitUntil("the click") { clicks.get() == 1 }
        }
    }

    private fun scene(queue: DriveConflictQueue) = TestScene {
        NoteeTheme { ProvideDriveConflictQueue(queue) { DriveWarning() } }
    }

    @Test
    fun theWiredIconStaysAwayWhileSyncingOrSyncedAndShowsWhenOfflineOrFailed() = runBlocking {
        val sync = FakeSync(DriveSyncState.Syncing, emptyList())
        loadKoinModules(module { single<DriveSync> { sync } })
        scene(DriveConflictQueue()).use { scene ->
            app.settle()
            for (state in listOf(DriveSyncState.Syncing, DriveSyncState.Synced(at), DriveSyncState.Off)) {
                sync.state.value = state
                app.settle()
                assertNull(scene.warning(), "nothing for $state")
            }
            // Offline and failed syncs both light the warning, and it goes once synced
            for (problemState in listOf(DriveSyncState.Offline, DriveSyncState.Error(DriveSyncError.Drive))) {
                sync.state.value = problemState
                app.waitUntil("the icon for $problemState") { scene.warning() != null }
                sync.state.value = DriveSyncState.Synced(at)
                app.waitUntil("the icon gone once synced") { scene.warning() == null }
            }
        }
    }

    @Test
    fun aFailedSyncOfflineOrASignInToMakeAgainOpensReglagesAtTheDriveSection() = runBlocking {
        for (state in listOf(DriveSyncState.Offline, DriveSyncState.Error(DriveSyncError.Drive), DriveSyncState.Error(DriveSyncError.MustReconnect))) {
            val sync = FakeSync(state, emptyList())
            loadKoinModules(module { single<DriveSync> { sync } })
            scene(DriveConflictQueue()).use { scene ->
                app.waitUntil("the icon for $state") { scene.warning() != null }
                assertFalse(app.noteeManager.driveSectionRequestedStateFlow.value)
                val bounds = checkNotNull(scene.warning())
                scene.clickAt(bounds.center.x, bounds.center.y)
                app.waitUntil("Réglages asked at Drive for $state") { app.noteeManager.driveSectionRequestedStateFlow.value }
                app.noteeManager.driveSectionShown()
            }
        }
    }

    @Test
    fun aConflictWaitingOpensItsDialogAgainAndNotReglages() = runBlocking {
        val sync = FakeSync(DriveSyncState.Error(DriveSyncError.Drive), listOf(conflict("u1"), conflict("u2", mergingByHand = true)))
        loadKoinModules(module { single<DriveSync> { sync } })
        val queue = DriveConflictQueue()
        queue.putOff("u1")
        queue.putOff("u2")
        scene(queue).use { scene ->
            app.waitUntil("the icon") { scene.warning() != null }
            val bounds = checkNotNull(scene.warning())
            scene.clickAt(bounds.center.x, bounds.center.y)
            app.waitUntil("the conflict to answer is back in the queue") { "u1" !in queue.putOff }
            assertTrue("u2" in queue.putOff, "the one merged by hand has no dialog to bring back")
            assertFalse(app.noteeManager.driveSectionRequestedStateFlow.value, "a conflict does not open Réglages")
        }
    }

    // Windows has no title band: the warning sits in the tab bar's top right, when the bar is asked
    // to hold it
    @Test
    fun theTabBarHoldsTheWarningWhenAsked() = runBlocking {
        val sync = FakeSync(DriveSyncState.Error(DriveSyncError.Drive), emptyList())
        loadKoinModules(module { single<DriveSync> { sync } })
        val tabs = NoteeTabUiState(
            tabListStateFlow = MutableStateFlow(listOf(NoteTabStateItem(0, 1, "Courses", true))),
            onTabClick = {},
            onAdditionalTabAction = {},
        )
        val failed = getString(Res.string.drive_warning_failed)
        for (shown in listOf(true, false)) {
            TestScene { NoteeTheme { ProvideDriveConflictQueue(DriveConflictQueue()) { NoteeTabContent(noteeTabUiState = tabs, withDriveWarning = shown) } } }.use { scene ->
                app.waitUntil("the tab") { scene.texts.any { it.first == "Courses" } }
                app.settle()
                val warning = scene.boundsOf { node ->
                    node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(failed) == true
                }
                assertEquals(shown, warning != null, "the warning in the tab bar: $shown")
            }
        }
    }
}
