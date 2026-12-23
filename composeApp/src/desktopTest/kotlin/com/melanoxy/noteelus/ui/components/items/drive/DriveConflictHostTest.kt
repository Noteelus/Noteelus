package com.melanoxy.noteelus.ui.components.items.drive

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.drive.ConflictChoice
import com.melanoxy.noteelus.data.drive.ConflictSide
import com.melanoxy.noteelus.data.drive.DriveConflict
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.feature.shell.drive.DriveConflictHost
import com.melanoxy.noteelus.feature.shell.drive.DriveConflictQueue
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.drive_conflict_apply_to_all
import com.melanoxy.noteelus.core.resources.drive_conflict_keep_most_recent
import com.melanoxy.noteelus.core.resources.drive_conflict_later
import com.melanoxy.noteelus.core.resources.drive_conflict_merge_by_hand
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

class DriveConflictHostTest {

    private fun conflict(uuid: String, title: String, mergingByHand: Boolean = false) = DriveConflict(
        noteUuid = uuid, noteId = 1,
        thisDevice = ConflictSide(title, "a", false, Instant.parse("2026-03-05T10:20:00Z")),
        drive = ConflictSide(title, "b", false, Instant.parse("2026-03-05T11:20:00Z")),
        driveDeletedForGood = false, mergingByHand = mergingByHand,
    )

    private class FakeSync(val list: MutableStateFlow<List<DriveConflict>>) : DriveSync {
        val resolved = CopyOnWriteArrayList<Pair<String, ConflictChoice>>()
        val resolvedBatches = CopyOnWriteArrayList<Pair<List<String>, ConflictChoice>>()
        override val state: StateFlow<DriveSyncState> = MutableStateFlow(DriveSyncState.Off)
        override val conflicts: Flow<List<DriveConflict>> = list
        override fun start() {}
        override suspend fun syncNow() {}
        override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {
            resolved += conflict.noteUuid to choice
            list.value = list.value.filter { it.noteUuid != conflict.noteUuid }
        }
        override suspend fun resolveAll(conflicts: List<DriveConflict>, choice: ConflictChoice) {
            resolvedBatches += conflicts.map { it.noteUuid } to choice
            val ids = conflicts.map { it.noteUuid }.toSet()
            list.value = list.value.filter { it.noteUuid !in ids }
        }
    }

    private fun waitUntil(what: String, condition: () -> Boolean) {
        val start = System.currentTimeMillis()
        while (!condition()) {
            check(System.currentTimeMillis() - start < 5_000) { "Timed out waiting for $what" }
            Thread.sleep(16)
        }
    }

    @Test
    fun conflictsAreAskedOneAfterTheOtherAndLaterPutsOneOff() {
        val sync = FakeSync(
            MutableStateFlow(
                listOf(conflict("u1", "Premiere"), conflict("u2", "Seconde"), conflict("u3", "Fusion", mergingByHand = true))
            )
        )
        val queue = DriveConflictQueue()
        TestScene { NoteeTheme { DriveConflictHost(sync, queue) } }.use { scene ->
            waitUntil("the first note asked") { scene.texts.any { it.first == "Premiere" } }
            assertTrue(scene.texts.none { it.first == "Seconde" }, "never two at once")
            assertTrue(scene.texts.none { it.first == "Fusion" }, "a note merged by hand is not asked")

            queue.putOff("u1")
            waitUntil("the second note asked") { scene.texts.any { it.first == "Seconde" } }
            assertTrue(scene.texts.none { it.first == "Premiere" })

            queue.reopen("u1")
            waitUntil("the first note asked again") { scene.texts.any { it.first == "Premiere" } }
        }
    }

    @Test
    fun choosingResolvesThroughTheFacade() {
        val sync = FakeSync(MutableStateFlow(listOf(conflict("u1", "Premiere"))))
        TestScene { NoteeTheme { DriveConflictHost(sync, DriveConflictQueue()) } }.use { scene ->
            val mergeByHand = runBlocking { getString(Res.string.drive_conflict_merge_by_hand) }
            waitUntil("the dialog") { scene.texts.any { it.first == "Premiere" } }
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == mergeByHand } == true
            }
            waitUntil("resolve called") { sync.resolved.isNotEmpty() }
            assertEquals(listOf("u1" to ConflictChoice.MergeByHand), sync.resolved.toList())
            waitUntil("the dialog gone") { scene.texts.none { it.first == "Premiere" } }
        }
    }

    @Test
    fun applyToAllResolvesAllPendingNonMergingConflictsInOneBatch() {
        val sync = FakeSync(
            MutableStateFlow(
                listOf(
                    conflict("u1", "Premiere"),
                    conflict("u2", "Seconde"),
                    conflict("u3", "Troisieme"),
                    conflict("u4", "Fusion", mergingByHand = true),
                )
            )
        )
        TestScene { NoteeTheme { DriveConflictHost(sync, DriveConflictQueue()) } }.use { scene ->
            val applyAll = runBlocking { getString(Res.string.drive_conflict_apply_to_all, 3) }
            val mostRecent = runBlocking { getString(Res.string.drive_conflict_keep_most_recent) }
            waitUntil("the dialog") { scene.texts.any { it.first == applyAll } }
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == applyAll } == true
            }
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == mostRecent } == true
            }
            waitUntil("resolveAll called") { sync.resolvedBatches.isNotEmpty() }
            assertEquals(listOf(listOf("u1", "u2", "u3") to ConflictChoice.MostRecent), sync.resolvedBatches.toList())
            waitUntil("the dialog gone") { scene.texts.none { it.first == "Premiere" } }
            assertEquals(listOf("u4"), sync.list.value.map { it.noteUuid })
        }
    }

    @Test
    fun applyToAllWithLaterPutsOffAllPendingConflictsAtOnce() {
        val sync = FakeSync(
            MutableStateFlow(listOf(conflict("u1", "Premiere"), conflict("u2", "Seconde")))
        )
        val queue = DriveConflictQueue()
        TestScene { NoteeTheme { DriveConflictHost(sync, queue) } }.use { scene ->
            val applyAll = runBlocking { getString(Res.string.drive_conflict_apply_to_all, 2) }
            val later = runBlocking { getString(Res.string.drive_conflict_later) }
            waitUntil("the dialog") { scene.texts.any { it.first == applyAll } }
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == applyAll } == true
            }
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == later } == true
            }
            waitUntil("all put off") { queue.putOff == setOf("u1", "u2") }
            waitUntil("no dialog left") { scene.texts.none { it.first == "Premiere" || it.first == "Seconde" } }
        }
    }

    @Test
    fun suppressedHidesDialogUntilClearedAndPreservesPutOffQueue() {
        val sync = FakeSync(
            MutableStateFlow(listOf(conflict("u1", "Premiere"), conflict("u2", "Seconde")))
        )
        val queue = DriveConflictQueue().apply { putOff("u2") }
        var suppressed by mutableStateOf(true)
        TestScene { NoteeTheme { DriveConflictHost(sync, queue, suppressed = suppressed) } }.use { scene ->
            scene.renderFrame()
            assertTrue(scene.texts.none { it.first == "Premiere" || it.first == "Seconde" })

            sync.list.value = emptyList()
            scene.renderFrame()
            sync.list.value = listOf(conflict("u1", "Premiere"), conflict("u2", "Seconde"))
            scene.renderFrame()

            suppressed = false
            waitUntil("conflict dialog appears once unsuppressed") { scene.texts.any { it.first == "Premiere" } }
            assertEquals(setOf("u2"), queue.putOff)
        }
    }
}
