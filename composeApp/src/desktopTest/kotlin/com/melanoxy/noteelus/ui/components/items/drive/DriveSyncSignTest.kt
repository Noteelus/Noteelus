package com.melanoxy.noteelus.ui.components.items.drive

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.drive.DriveSyncError
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.drive_sync_sign_conflicts
import noteelus.composeapp.generated.resources.drive_sync_sign_failed
import noteelus.composeapp.generated.resources.drive_sync_sign_offline
import noteelus.composeapp.generated.resources.drive_sync_sign_synced
import noteelus.composeapp.generated.resources.drive_sync_sign_syncing
import org.jetbrains.compose.resources.getString
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class DriveSyncSignTest {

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
    fun nothingDrawnWhenDriveIsOffWithZeroConflicts() = runBlocking {
        val inactiveStates = listOf(DriveSyncState.Off)
        for (state in inactiveStates) {
            TestScene {
                NoteeTheme {
                    DriveSyncSign(
                        state = state,
                        conflictCount = 0,
                        onClick = {},
                    )
                }
            }.use { scene ->
                val syncTexts = listOf(
                    getString(Res.string.drive_sync_sign_syncing),
                    getString(Res.string.drive_sync_sign_failed),
                )
                for (text in syncTexts) {
                    assertFalse(scene.texts.any { it.first == text }, "Expected no text '$text' for $state")
                }
                assertFalse(scene.texts.any { it.first.contains("conflict") || it.first.contains("conflit") })
                val hasClickable = scene.allBoundsOf { node ->
                    node.config.getOrNull(SemanticsProperties.Role) == Role.Button ||
                        SemanticsActions.OnClick in node.config
                }.isNotEmpty()
                assertFalse(hasClickable, "Expected no clickable node for $state")
            }
        }
    }

    @Test
    fun showsRightTextForSyncingErrorAndConflictCountTwo() = runBlocking {
        val syncingText = getString(Res.string.drive_sync_sign_syncing)
        TestScene {
            NoteeTheme {
                DriveSyncSign(state = DriveSyncState.Syncing, conflictCount = 0, onClick = {})
            }
        }.use { scene ->
            assertTrue(scene.texts.any { it.first == syncingText })
        }

        val failedText = getString(Res.string.drive_sync_sign_failed)
        TestScene {
            NoteeTheme {
                DriveSyncSign(state = DriveSyncState.Error(DriveSyncError.Unexpected), conflictCount = 0, onClick = {})
            }
        }.use { scene ->
            assertTrue(scene.texts.any { it.first == failedText })
        }

        val conflictText = getString(Res.string.drive_sync_sign_conflicts, 2)
        TestScene {
            NoteeTheme {
                DriveSyncSign(state = DriveSyncState.Off, conflictCount = 2, onClick = {})
            }
        }.use { scene ->
            assertTrue(scene.texts.any { it.first == conflictText })
        }
    }

    @Test
    fun conflictBeatsError() = runBlocking {
        val conflictText = getString(Res.string.drive_sync_sign_conflicts, 1)
        val failedText = getString(Res.string.drive_sync_sign_failed)
        TestScene {
            NoteeTheme {
                DriveSyncSign(
                    state = DriveSyncState.Error(DriveSyncError.Drive),
                    conflictCount = 1,
                    onClick = {},
                )
            }
        }.use { scene ->
            assertTrue(scene.texts.any { it.first == conflictText }, "Conflict text should beat error")
            assertFalse(scene.texts.any { it.first == failedText }, "Failed text should not be shown")
        }
    }

    @Test
    fun clickCallsOnClick() = runBlocking {
        val clicks = AtomicInteger(0)
        val text = getString(Res.string.drive_sync_sign_conflicts, 1)
        TestScene {
            NoteeTheme {
                DriveSyncSign(
                    state = DriveSyncState.Off,
                    conflictCount = 1,
                    onClick = { clicks.incrementAndGet() },
                )
            }
        }.use { scene ->
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
            }
            waitUntil("onClick called") { clicks.get() == 1 }
            assertEquals(1, clicks.get())
        }
    }

    // While Drive is on the sign stays, quiet, so the explorer under it does not jump at each sync
    @Test
    fun syncedAndOfflineKeepAQuietSign() = runBlocking {
        for ((state, res) in listOf(
            DriveSyncState.Synced(Instant.fromEpochMilliseconds(1000)) to Res.string.drive_sync_sign_synced,
            DriveSyncState.Offline to Res.string.drive_sync_sign_offline,
        )) {
            val text = getString(res)
            TestScene { NoteeTheme { DriveSyncSign(state = state, conflictCount = 0, onClick = {}) } }.use { scene ->
                waitUntil("the quiet sign for $state") { scene.texts.any { it.first == text } }
            }
        }
    }
}
