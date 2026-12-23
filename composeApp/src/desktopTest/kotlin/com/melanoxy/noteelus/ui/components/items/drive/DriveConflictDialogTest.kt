package com.melanoxy.noteelus.ui.components.items.drive

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.drive.ConflictChoice
import com.melanoxy.noteelus.data.drive.ConflictSide
import com.melanoxy.noteelus.data.drive.DriveConflict
import com.melanoxy.noteelus.feature.shell.drive.DriveConflictDialog
import com.melanoxy.noteelus.feature.shell.drive.firstDifferingLines
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.drive_conflict_apply_to_all
import com.melanoxy.noteelus.core.resources.drive_conflict_deleted_on_drive
import com.melanoxy.noteelus.core.resources.drive_conflict_dialog_title
import com.melanoxy.noteelus.core.resources.drive_conflict_drive
import com.melanoxy.noteelus.core.resources.drive_conflict_drive_external
import com.melanoxy.noteelus.core.resources.drive_conflict_external_title
import com.melanoxy.noteelus.core.resources.drive_conflict_keep_drive
import com.melanoxy.noteelus.core.resources.drive_conflict_keep_most_recent
import com.melanoxy.noteelus.core.resources.drive_conflict_keep_this_device
import com.melanoxy.noteelus.core.resources.drive_conflict_later
import com.melanoxy.noteelus.core.resources.drive_conflict_merge_by_hand
import com.melanoxy.noteelus.core.resources.drive_conflict_this_device
import org.jetbrains.compose.resources.getString
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class DriveConflictDialogTest {

    private fun waitUntil(description: String, timeoutMillis: Long = 5_000, condition: () -> Boolean) {
        val start = System.currentTimeMillis()
        while (!condition()) {
            if (System.currentTimeMillis() - start > timeoutMillis) {
                error("Timed out waiting for $description")
            }
            Thread.sleep(16)
        }
    }

    @Test
    fun firstDifferingLinesUnitTests() {
        // Equal texts
        assertEquals(emptyList<String>() to emptyList<String>(), firstDifferingLines("foo\nbar", "foo\nbar"))
        assertEquals(emptyList<String>() to emptyList<String>(), firstDifferingLines("", ""))

        // Different at the start
        assertEquals(listOf("start1") to listOf("start2"), firstDifferingLines("start1\nend", "start2\nend"))

        // Different at the end
        assertEquals(listOf("end1") to listOf("end2"), firstDifferingLines("start\nend1", "start\nend2"))

        // Longer one side
        assertEquals(listOf("middle") to emptyList<String>(), firstDifferingLines("start\nmiddle\nend", "start\nend"))
        assertEquals(emptyList<String>() to listOf("middle"), firstDifferingLines("start\nend", "start\nmiddle\nend"))

        // More than max lines
        val (thisLines, driveLines) = firstDifferingLines("1\n2\n3\n4\n5", "diff", max = 4)
        assertEquals(listOf("1", "2", "3", "4"), thisLines)
        assertEquals(listOf("diff"), driveLines)

        // One empty text
        val (thisEmpty, driveNonEmpty) = firstDifferingLines("", "line1\nline2")
        assertEquals(listOf(""), thisEmpty)
        assertEquals(listOf("line1", "line2"), driveNonEmpty)

        val (thisNonEmpty, driveEmpty) = firstDifferingLines("line1\nline2", "")
        assertEquals(listOf("line1", "line2"), thisNonEmpty)
        assertEquals(listOf(""), driveEmpty)
    }

    @Test
    fun showsTitleBothBlocksAndDifferingLines() = runBlocking {
        val conflict = DriveConflict(
            noteUuid = "uuid",
            noteId = 42L,
            thisDevice = ConflictSide(title = "My Note", text = "a\nb\nc\nd", inCorbeille = false, changedAt = Instant.parse("2026-03-05T10:20:00Z")),
            drive = ConflictSide(title = "My Note", text = "a\nX\nc\nd", inCorbeille = false, changedAt = Instant.parse("2026-03-05T10:25:00Z")),
            driveDeletedForGood = false,
            mergingByHand = false,
        )
        TestScene {
            NoteeTheme {
                DriveConflictDialog(
                    conflict = conflict,
                    onChoose = {},
                    onDismiss = {},
                )
            }
        }.use { scene ->
            val titleText = getString(Res.string.drive_conflict_dialog_title)
            val thisDeviceText = getString(Res.string.drive_conflict_this_device)
            val driveText = getString(Res.string.drive_conflict_drive)

            assertTrue(scene.texts.any { it.first == titleText })
            assertTrue(scene.texts.any { it.first == "My Note" })
            assertTrue(scene.texts.any { it.first == thisDeviceText })
            assertTrue(scene.texts.any { it.first == driveText })

            // Texts "a\nb\nc\nd" vs "a\nX\nc\nd" show b and X, not a
            assertTrue(scene.texts.any { it.first == "b" })
            assertTrue(scene.texts.any { it.first == "X" })
            assertFalse(scene.texts.any { it.first == "a" })
        }
    }

    @Test
    fun eachOfTheThreeButtonsCallsOnChooseWithRightChoiceExactlyOnce() = runBlocking {
        val conflict = DriveConflict(
            noteUuid = "uuid",
            noteId = 42L,
            thisDevice = ConflictSide(title = "My Note", text = "hello", inCorbeille = false, changedAt = Instant.parse("2026-03-05T10:20:00Z")),
            drive = ConflictSide(title = "My Note", text = "world", inCorbeille = false, changedAt = Instant.parse("2026-03-05T10:25:00Z")),
            driveDeletedForGood = false,
            mergingByHand = false,
        )

        // 1. Keep the most recent
        val choice1 = AtomicReference<ConflictChoice?>()
        TestScene {
            NoteeTheme {
                DriveConflictDialog(
                    conflict = conflict,
                    onChoose = { choice1.set(it) },
                    onDismiss = {},
                )
            }
        }.use { scene ->
            val mostRecentText = getString(Res.string.drive_conflict_keep_most_recent)
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == mostRecentText } == true
            }
            waitUntil("onChoose called") { choice1.get() != null }
            assertEquals(ConflictChoice.MostRecent, choice1.get())
        }

        // 2. Keep this device's
        val choice2 = AtomicReference<ConflictChoice?>()
        TestScene {
            NoteeTheme {
                DriveConflictDialog(
                    conflict = conflict,
                    onChoose = { choice2.set(it) },
                    onDismiss = {},
                )
            }
        }.use { scene ->
            val thisDeviceText = getString(Res.string.drive_conflict_keep_this_device)
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == thisDeviceText } == true
            }
            waitUntil("onChoose called") { choice2.get() != null }
            assertEquals(ConflictChoice.ThisDevice, choice2.get())
        }

        // 3. Merge by hand
        val choice3 = AtomicReference<ConflictChoice?>()
        TestScene {
            NoteeTheme {
                DriveConflictDialog(
                    conflict = conflict,
                    onChoose = { choice3.set(it) },
                    onDismiss = {},
                )
            }
        }.use { scene ->
            val mergeByHandText = getString(Res.string.drive_conflict_merge_by_hand)
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == mergeByHandText } == true
            }
            waitUntil("onChoose called") { choice3.get() != null }
            assertEquals(ConflictChoice.MergeByHand, choice3.get())
        }
    }

    @Test
    fun laterCallsOnDismiss() = runBlocking {
        val dismissed = AtomicBoolean(false)
        val conflict = DriveConflict(
            noteUuid = "uuid",
            noteId = 42L,
            thisDevice = ConflictSide(title = "My Note", text = "hello", inCorbeille = false, changedAt = Instant.parse("2026-03-05T10:20:00Z")),
            drive = ConflictSide(title = "My Note", text = "world", inCorbeille = false, changedAt = Instant.parse("2026-03-05T10:25:00Z")),
            driveDeletedForGood = false,
            mergingByHand = false,
        )
        TestScene {
            NoteeTheme {
                DriveConflictDialog(
                    conflict = conflict,
                    onChoose = {},
                    onDismiss = { dismissed.set(true) },
                )
            }
        }.use { scene ->
            val laterText = getString(Res.string.drive_conflict_later)
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == laterText } == true
            }
            waitUntil("onDismiss called") { dismissed.get() }
            assertTrue(dismissed.get())
        }
    }

    @Test
    fun driveDeletedForGoodShowsDeletedOnDrive() = runBlocking {
        val conflict = DriveConflict(
            noteUuid = "uuid",
            noteId = 42L,
            thisDevice = ConflictSide(title = "My Note", text = "hello", inCorbeille = false, changedAt = Instant.parse("2026-03-05T10:20:00Z")),
            drive = ConflictSide(title = "My Note", text = "", inCorbeille = false, changedAt = null),
            driveDeletedForGood = true,
            mergingByHand = false,
        )
        TestScene {
            NoteeTheme {
                DriveConflictDialog(
                    conflict = conflict,
                    onChoose = {},
                    onDismiss = {},
                )
            }
        }.use { scene ->
            val deletedOnDriveText = getString(Res.string.drive_conflict_deleted_on_drive)
            assertTrue(scene.texts.any { it.first == deletedOnDriveText })
        }
    }

    @Test
    fun aRenameOnBothSidesShowsBothTitles() = runBlocking {
        val conflict = DriveConflict(
            noteUuid = "uuid",
            noteId = 42L,
            thisDevice = ConflictSide(title = "Courses", text = "lait", inCorbeille = false, changedAt = Instant.parse("2026-03-05T10:20:00Z")),
            drive = ConflictSide(title = "Liste de courses", text = "lait", inCorbeille = false, changedAt = Instant.parse("2026-03-05T11:20:00Z")),
            driveDeletedForGood = false,
            mergingByHand = false,
        )
        TestScene { NoteeTheme { DriveConflictDialog(conflict = conflict, onChoose = {}, onDismiss = {}) } }.use { scene ->
            waitUntil("the dialog") { scene.texts.any { it.first == "Courses" } }
            assertTrue(scene.texts.any { it.first == "Liste de courses" }, "Drive's title shows when it differs")
        }
    }

    @Test
    fun applyToAllCheckboxAppearsOnlyWithMultipleConflictsAndRoutesChoices() = runBlocking {
        val conflict = DriveConflict(
            noteUuid = "uuid",
            noteId = 42L,
            thisDevice = ConflictSide(title = "My Note", text = "hello", inCorbeille = false, changedAt = Instant.parse("2026-03-05T10:20:00Z")),
            drive = ConflictSide(title = "My Note", text = "world", inCorbeille = false, changedAt = Instant.parse("2026-03-05T10:25:00Z")),
            driveDeletedForGood = false,
            mergingByHand = false,
        )
        val applyLabel3 = getString(Res.string.drive_conflict_apply_to_all, 3)

        // Single conflict: no apply-to-all checkbox
        TestScene {
            NoteeTheme {
                DriveConflictDialog(
                    conflict = conflict,
                    onChoose = {},
                    onDismiss = {},
                    conflictsCount = 1,
                    onChooseAll = {},
                )
            }
        }.use { scene ->
            waitUntil("dialog") { scene.texts.any { it.first == "My Note" } }
            assertFalse(scene.texts.any { it.first == applyLabel3 })
        }

        // Multiple conflicts, unchecked by default: calls onChoose; when checked, calls onChooseAll
        val singleChoice = AtomicReference<ConflictChoice?>()
        val allChoice = AtomicReference<ConflictChoice?>()
        TestScene {
            NoteeTheme {
                DriveConflictDialog(
                    conflict = conflict,
                    onChoose = { singleChoice.set(it) },
                    onDismiss = {},
                    conflictsCount = 3,
                    onChooseAll = { allChoice.set(it) },
                )
            }
        }.use { scene ->
            waitUntil("checkbox") { scene.texts.any { it.first == applyLabel3 } }
            val mostRecentText = getString(Res.string.drive_conflict_keep_most_recent)
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == mostRecentText } == true
            }
            waitUntil("single choice called") { singleChoice.get() != null }
            assertEquals(ConflictChoice.MostRecent, singleChoice.get())
            assertEquals(null, allChoice.get())

            // Check the box and choose ThisDevice
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == applyLabel3 } == true
            }
            val thisDeviceText = getString(Res.string.drive_conflict_keep_this_device)
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == thisDeviceText } == true
            }
            waitUntil("all choice called") { allChoice.get() != null }
            assertEquals(ConflictChoice.ThisDevice, allChoice.get())
        }

        // Initial applyToAll = true + Later calls onDismissAll
        val dismissedOne = AtomicBoolean(false)
        val dismissedAll = AtomicBoolean(false)
        TestScene {
            NoteeTheme {
                DriveConflictDialog(
                    conflict = conflict,
                    onChoose = {},
                    onDismiss = { dismissedOne.set(true) },
                    conflictsCount = 3,
                    initialApplyToAll = true,
                    onChooseAll = {},
                    onDismissAll = { dismissedAll.set(true) },
                )
            }
        }.use { scene ->
            waitUntil("checkbox") { scene.texts.any { it.first == applyLabel3 } }
            val laterText = getString(Res.string.drive_conflict_later)
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == laterText } == true
            }
            waitUntil("onDismissAll called") { dismissedAll.get() }
            assertFalse(dismissedOne.get())
        }
    }

    @Test
    fun togglingInitialApplyToAllForSameConflictUpdatesCheckboxState() = runBlocking {
        val conflict = DriveConflict(
            noteUuid = "same-uuid",
            noteId = 42L,
            thisDevice = ConflictSide(title = "My Note", text = "hello", inCorbeille = false, changedAt = Instant.parse("2026-03-05T10:20:00Z")),
            drive = ConflictSide(title = "My Note", text = "world", inCorbeille = false, changedAt = Instant.parse("2026-03-05T10:25:00Z")),
            driveDeletedForGood = false,
            mergingByHand = false,
        )
        val applyLabel2 = getString(Res.string.drive_conflict_apply_to_all, 2)
        val initialAll = androidx.compose.runtime.mutableStateOf(false)
        val allChoice = AtomicReference<ConflictChoice?>()
        TestScene {
            NoteeTheme {
                DriveConflictDialog(
                    conflict = conflict,
                    onChoose = {},
                    onDismiss = {},
                    conflictsCount = 2,
                    initialApplyToAll = initialAll.value,
                    onChooseAll = { allChoice.set(it) },
                )
            }
        }.use { scene ->
            waitUntil("checkbox") { scene.texts.any { it.first == applyLabel2 } }
            initialAll.value = true
            val mostRecentText = getString(Res.string.drive_conflict_keep_most_recent)
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == mostRecentText } == true
            }
            waitUntil("all choice called after initialApplyToAll switched to true") {
                allChoice.get() == ConflictChoice.MostRecent
            }
        }
    }

    @Test
    fun externalEditConflictShowsExternalHeaderAndKeepDriveAction() = runBlocking {
        val conflict = DriveConflict(
            noteUuid = "ext-uuid",
            noteId = 99L,
            thisDevice = ConflictSide(title = "BD", text = "user links", inCorbeille = false, changedAt = Instant.parse("2026-12-06T14:46:54Z")),
            drive = ConflictSide(title = "BD", text = "stale copy", inCorbeille = false, changedAt = Instant.parse("2026-12-06T14:47:31Z")),
            driveDeletedForGood = false,
            mergingByHand = false,
            isExternalEdit = true,
        )
        val chosen = AtomicReference<ConflictChoice?>()
        TestScene {
            NoteeTheme {
                DriveConflictDialog(
                    conflict = conflict,
                    onChoose = { chosen.set(it) },
                    onDismiss = {},
                )
            }
        }.use { scene ->
            val externalTitle = getString(Res.string.drive_conflict_external_title)
            val externalDriveHeader = getString(Res.string.drive_conflict_drive_external)
            val keepThisDevice = getString(Res.string.drive_conflict_keep_this_device)
            val keepDrive = getString(Res.string.drive_conflict_keep_drive)
            val mergeByHand = getString(Res.string.drive_conflict_merge_by_hand)
            val mostRecent = getString(Res.string.drive_conflict_keep_most_recent)

            waitUntil("external dialog title shown") { scene.texts.any { it.first == externalTitle } }
            assertTrue(scene.texts.any { it.first == externalDriveHeader })
            assertTrue(scene.texts.any { it.first == keepThisDevice })
            assertTrue(scene.texts.any { it.first == keepDrive })
            assertTrue(scene.texts.any { it.first == mergeByHand })
            assertFalse(scene.texts.any { it.first == mostRecent })

            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == keepDrive } == true
            }
            waitUntil("ConflictChoice.Drive chosen") { chosen.get() == ConflictChoice.Drive }
        }
    }
}
