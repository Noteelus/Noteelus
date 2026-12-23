package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.core.designsystem.settings.SettingsCard
import com.melanoxy.noteelus.core.designsystem.utils.formatDriveDateTime
import com.melanoxy.noteelus.data.drive.ConflictSide
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.data.drive.DriveConflict
import com.melanoxy.noteelus.data.drive.DriveQuota
import com.melanoxy.noteelus.data.drive.DriveSyncError
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.data.drive.SecondaryDriveStatus
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_drive_account_menu
import com.melanoxy.noteelus.core.resources.dialog_box_dismiss_button
import com.melanoxy.noteelus.core.resources.drive_account_primary_badge
import com.melanoxy.noteelus.core.resources.drive_conflict_choose
import com.melanoxy.noteelus.core.resources.drive_conflict_choose_for_all
import com.melanoxy.noteelus.core.resources.drive_not_set_up
import com.melanoxy.noteelus.core.resources.drive_open_folder
import com.melanoxy.noteelus.core.resources.drive_reconnect
import com.melanoxy.noteelus.core.resources.drive_secondary_add
import com.melanoxy.noteelus.core.resources.drive_sign_in
import com.melanoxy.noteelus.core.resources.drive_sign_out
import com.melanoxy.noteelus.core.resources.drive_sign_out_confirm_title
import com.melanoxy.noteelus.core.resources.drive_sign_out_delete_local_title
import com.melanoxy.noteelus.core.resources.drive_spaces_count
import com.melanoxy.noteelus.core.resources.drive_state_syncing
import com.melanoxy.noteelus.core.resources.drive_sync_now
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class DriveSectionTest {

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
    fun notSetUpShowsNotSetUpLineAndNoButtonText() = runBlocking {
        TestScene {
            NoteeTheme {
                SettingsCard(
                    *driveSettingsRows(
                        account = DriveAccount.NotSetUp,
                        state = DriveSyncState.Off,
                        conflicts = emptyList(),
                        onSignIn = {},
                        onSyncNow = {},
                        onSignOut = {},
                        onOpenConflict = {},
                    )
                )
            }
        }.use { scene ->
            val notSetUpText = getString(Res.string.drive_not_set_up)
            val signInText = getString(Res.string.drive_sign_in)
            val syncNowText = getString(Res.string.drive_sync_now)
            assertTrue(scene.texts.any { it.first == notSetUpText })
            assertFalse(scene.texts.any { it.first == signInText })
            assertFalse(scene.texts.any { it.first == syncNowText })
        }
    }

    @Test
    fun signedOutShowsSignInActionAndClickCallsOnSignIn() = runBlocking {
        val signInCalls = AtomicInteger(0)
        TestScene {
            NoteeTheme {
                SettingsCard(
                    *driveSettingsRows(
                        account = DriveAccount.SignedOut,
                        state = DriveSyncState.Off,
                        conflicts = emptyList(),
                        onSignIn = { signInCalls.incrementAndGet() },
                        onSyncNow = {},
                        onSignOut = {},
                        onOpenConflict = {},
                    )
                )
            }
        }.use { scene ->
            val signInText = getString(Res.string.drive_sign_in)
            assertTrue(scene.texts.any { it.first == signInText })
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == signInText } == true
            }
            waitUntil("onSignIn called") { signInCalls.get() == 1 }
            assertEquals(1, signInCalls.get())
        }
    }

    @Test
    fun signedInShowsEmailAndFormattedDateAndSyncNowCallsOnSyncNow() = runBlocking {
        val syncNowCalls = AtomicInteger(0)
        val instant = Instant.parse("2026-03-05T10:20:00Z")
        TestScene {
            NoteeTheme {
                SettingsCard(
                    *driveSettingsRows(
                        account = DriveAccount.SignedIn("a@b.c"),
                        state = DriveSyncState.Synced(instant),
                        conflicts = emptyList(),
                        onSignIn = {},
                        onSyncNow = { syncNowCalls.incrementAndGet() },
                        onSignOut = {},
                        onOpenConflict = {},
                    )
                )
            }
        }.use { scene ->
            assertTrue(scene.texts.any { it.first == "a@b.c" })
            assertTrue(scene.texts.any { it.first.contains(formatDriveDateTime(instant)) && !it.first.contains("2026-03-0") }, "the date is in the language's own format")
            val syncNowText = getString(Res.string.drive_sync_now)
            val syncButton = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(syncNowText) == true
            }
            assertTrue(syncButton != null, "1-click Sync icon button is present")
            scene.clickAt(syncButton.center.x, syncButton.center.y)
            waitUntil("onSyncNow called") { syncNowCalls.get() == 1 }
            assertEquals(1, syncNowCalls.get())
        }

        // With Syncing the Sync now button is absent and "Syncing…" is shown
        TestScene {
            NoteeTheme {
                SettingsCard(
                    *driveSettingsRows(
                        account = DriveAccount.SignedIn("a@b.c"),
                        state = DriveSyncState.Syncing,
                        conflicts = emptyList(),
                        onSignIn = {},
                        onSyncNow = {},
                        onSignOut = {},
                        onOpenConflict = {},
                    )
                )
            }
        }.use { scene ->
            val syncingText = getString(Res.string.drive_state_syncing)
            val syncNowText = getString(Res.string.drive_sync_now)
            assertTrue(scene.texts.any { it.first == syncingText })
            val syncButton = scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(syncNowText) == true
            }
            assertTrue(syncButton == null, "Sync button is absent while syncing")
        }
    }

    @Test
    fun eachErrorVariantAndOfflineShowsDistinctText() = runBlocking {
        val states = listOf(
            DriveSyncState.Offline,
            DriveSyncState.Error(DriveSyncError.MustReconnect),
            DriveSyncState.Error(DriveSyncError.RateLimited),
            DriveSyncState.Error(DriveSyncError.Drive),
            DriveSyncState.Error(DriveSyncError.Unexpected),
        )
        val textsFound = mutableSetOf<String>()
        val reconnectText = getString(Res.string.drive_reconnect)

        for (state in states) {
            TestScene {
                NoteeTheme {
                    SettingsCard(
                        *driveSettingsRows(
                            account = DriveAccount.SignedIn("test@example.com"),
                            state = state,
                            conflicts = emptyList(),
                            onSignIn = {},
                            onSyncNow = {},
                            onSignOut = {},
                            onOpenConflict = {},
                        )
                    )
                }
            }.use { scene ->
                val descTexts = scene.texts.map { it.first }.filter {
                    it != "test@example.com" && it != reconnectText
                }
                assertTrue(descTexts.isNotEmpty(), "State description text missing for $state")
                textsFound.add(descTexts.first())
            }
        }
        assertEquals(5, textsFound.size)
    }

    @Test
    fun signOutClickDoesNotCallOnSignOutShowsDialogDismissLeavesUncalledConfirmCallsIt() = runBlocking {
        val signOutCalls = AtomicInteger(0)
        TestScene {
            NoteeTheme {
                SettingsCard(
                    *driveSettingsRows(
                        account = DriveAccount.SignedIn("a@b.c"),
                        state = DriveSyncState.Off,
                        conflicts = emptyList(),
                        onSignIn = {},
                        onSyncNow = {},
                        onSignOut = { signOutCalls.incrementAndGet() },
                        onOpenConflict = {},
                    )
                )
            }
        }.use { scene ->
            val menuLabel = getString(Res.string.a11y_drive_account_menu)
            val signOutText = getString(Res.string.drive_sign_out)
            val dismissText = getString(Res.string.dialog_box_dismiss_button)
            val dialogTitle = getString(Res.string.drive_sign_out_confirm_title)

            // Open the account ••• menu and click Sign out
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(menuLabel) == true
            }
            waitUntil("Sign out menu entry shown") { scene.texts.any { it.first == signOutText } }
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == signOutText } == true
            }
            Thread.sleep(100)
            scene.renderFrame()

            assertEquals(0, signOutCalls.get(), "Sign out should not be called immediately on clicking the menu item")
            assertTrue(scene.texts.any { it.first == dialogTitle }, "Dialog should be visible")

            // Click dismiss button
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == dismissText } == true
            }
            Thread.sleep(100)
            scene.renderFrame()

            assertEquals(0, signOutCalls.get(), "Sign out should remain uncalled after dismiss")
            assertFalse(scene.texts.any { it.first == dialogTitle }, "Dialog should be dismissed")

            // Reopen ••• menu and click Sign out again
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(menuLabel) == true
            }
            waitUntil("Sign out menu entry shown again") { scene.texts.any { it.first == signOutText } }
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == signOutText } == true
            }
            Thread.sleep(100)
            scene.renderFrame()
            assertTrue(scene.texts.any { it.first == dialogTitle }, "Dialog should be visible again")

            // Click the dialog's confirm button
            val nodes = scene.allBoundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == signOutText } == true
            }
            assertTrue(nodes.isNotEmpty(), "Confirm button not found")
            val lastTarget = nodes.last().center
            scene.clickAt(lastTarget.x, lastTarget.y)

            waitUntil("onSignOut called") { signOutCalls.get() == 1 }
            assertEquals(1, signOutCalls.get())
        }
    }

    @Test
    fun mustReconnectShowsEmailAndReconnectCallsSignIn() = runBlocking {
        val signInCalls = AtomicInteger(0)
        TestScene {
            NoteeTheme {
                SettingsCard(
                    *driveSettingsRows(
                        account = DriveAccount.MustReconnect("reconnect@b.c"),
                        state = DriveSyncState.Off,
                        conflicts = emptyList(),
                        onSignIn = { signInCalls.incrementAndGet() },
                        onSyncNow = {},
                        onSignOut = {},
                        onOpenConflict = {},
                    )
                )
            }
        }.use { scene ->
            val reconnectText = getString(Res.string.drive_reconnect)
            assertTrue(scene.texts.any { it.first == "reconnect@b.c" })
            assertTrue(scene.texts.any { it.first == reconnectText })
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == reconnectText } == true
            }
            waitUntil("onSignIn called") { signInCalls.get() == 1 }
            assertEquals(1, signInCalls.get())
        }
    }

    @Test
    fun twoConflictsListBothTitlesAndChooseCallsOnOpenConflictAndMergingByHandHasNoChoose() = runBlocking {
        val conflict1 = DriveConflict(
            noteUuid = "uuid1",
            noteId = 1L,
            thisDevice = ConflictSide(title = "Note Alpha", text = "hello", inCorbeille = false, changedAt = Instant.fromEpochMilliseconds(1000)),
            drive = ConflictSide(title = "Note Alpha", text = "world", inCorbeille = false, changedAt = Instant.fromEpochMilliseconds(2000)),
            driveDeletedForGood = false,
            mergingByHand = false,
        )
        val conflict2 = DriveConflict(
            noteUuid = "uuid2",
            noteId = 2L,
            thisDevice = ConflictSide(title = "Note Beta", text = "foo", inCorbeille = false, changedAt = Instant.fromEpochMilliseconds(3000)),
            drive = ConflictSide(title = "Note Beta", text = "bar", inCorbeille = false, changedAt = Instant.fromEpochMilliseconds(4000)),
            driveDeletedForGood = false,
            mergingByHand = true,
        )
        val openedConflict = AtomicReference<DriveConflict?>()
        TestScene {
            NoteeTheme {
                SettingsCard(
                    *driveSettingsRows(
                        account = DriveAccount.SignedIn("a@b.c"),
                        state = DriveSyncState.Off,
                        conflicts = listOf(conflict1, conflict2),
                        onSignIn = {},
                        onSyncNow = {},
                        onSignOut = {},
                        onOpenConflict = { openedConflict.set(it) },
                    )
                )
            }
        }.use { scene ->
            assertTrue(scene.texts.any { it.first == "Note Alpha" })
            assertTrue(scene.texts.any { it.first == "Note Beta" })
            val chooseText = getString(Res.string.drive_conflict_choose)
            val chooseNodes = scene.allBoundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == chooseText } == true
            }
            assertEquals(1, chooseNodes.size, "Only non-merging conflict should have Choose action")
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == chooseText } == true
            }
            waitUntil("onOpenConflict called") { openedConflict.get() != null }
            assertEquals(conflict1, openedConflict.get())
        }
    }

    // Drive refusing the sign-in while the account still reads signed in also offers Reconnecter
    @Test
    fun signedInButRefusedOffersReconnect() = runBlocking {
        val signInCalls = AtomicInteger(0)
        TestScene {
            NoteeTheme {
                SettingsCard(
                    *driveSettingsRows(
                        account = DriveAccount.SignedIn("a@b.c"),
                        state = DriveSyncState.Error(com.melanoxy.noteelus.data.drive.DriveSyncError.MustReconnect),
                        conflicts = emptyList(),
                        onSignIn = { signInCalls.incrementAndGet() },
                        onSyncNow = {},
                        onSignOut = {},
                        onOpenConflict = {},
                    )
                )
            }
        }.use { scene ->
            val reconnectText = getString(Res.string.drive_reconnect)
            waitUntil("Reconnecter") { scene.texts.any { it.first == reconnectText } }
            scene.clickOn { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == reconnectText } == true }
            waitUntil("onSignIn called") { signInCalls.get() == 1 }
        }
    }

    @Test
    fun multipleNonMergingConflictsOfferChooseForAll() = runBlocking {
        val conflict1 = DriveConflict(
            noteUuid = "uuid1",
            noteId = 1L,
            thisDevice = ConflictSide(title = "Note Alpha", text = "hello", inCorbeille = false, changedAt = Instant.fromEpochMilliseconds(1000)),
            drive = ConflictSide(title = "Note Alpha", text = "world", inCorbeille = false, changedAt = Instant.fromEpochMilliseconds(2000)),
            driveDeletedForGood = false,
            mergingByHand = false,
        )
        val conflict2 = DriveConflict(
            noteUuid = "uuid2",
            noteId = 2L,
            thisDevice = ConflictSide(title = "Note Beta", text = "foo", inCorbeille = false, changedAt = Instant.fromEpochMilliseconds(3000)),
            drive = ConflictSide(title = "Note Beta", text = "bar", inCorbeille = false, changedAt = Instant.fromEpochMilliseconds(4000)),
            driveDeletedForGood = false,
            mergingByHand = false,
        )
        val conflict3 = DriveConflict(
            noteUuid = "uuid3",
            noteId = 3L,
            thisDevice = ConflictSide(title = "Note Gamma", text = "x", inCorbeille = false, changedAt = Instant.fromEpochMilliseconds(5000)),
            drive = ConflictSide(title = "Note Gamma", text = "y", inCorbeille = false, changedAt = Instant.fromEpochMilliseconds(6000)),
            driveDeletedForGood = false,
            mergingByHand = true,
        )
        val openedAll = AtomicReference<List<DriveConflict>?>(null)
        TestScene {
            NoteeTheme {
                SettingsCard(
                    *driveSettingsRows(
                        account = DriveAccount.SignedIn("a@b.c"),
                        state = DriveSyncState.Off,
                        conflicts = listOf(conflict1, conflict2, conflict3),
                        onSignIn = {},
                        onSyncNow = {},
                        onSignOut = {},
                        onOpenConflict = {},
                        onOpenAllConflicts = { openedAll.set(it) },
                    )
                )
            }
        }.use { scene ->
            val chooseForAllText = getString(Res.string.drive_conflict_choose_for_all)
            waitUntil("Choose for all") { scene.texts.any { it.first == chooseForAllText } }
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == chooseForAllText } == true
            }
            waitUntil("onOpenAllConflicts called") { openedAll.get() != null }
            assertEquals(listOf(conflict1, conflict2), openedAll.get())
        }
    }

    @Test
    fun syncedShowsQuotaBoxWithBinaryUnitsAndOtherStatesDoNot() = runBlocking {
        val instant = Instant.parse("2026-03-05T10:20:00Z")
        // 20 TiB limit (21,990,232,555,520 bytes) -> "20 TB" / "20 To", never "21990 GB"
        val twentyTib = 20L * 1024L * 1024L * 1024L * 1024L
        val quota = DriveQuota(
            usageBytes = 12L * 1024L * 1024L * 1024L,
            limitBytes = twentyTib,
            noteelusBytes = 2L * 1024L * 1024L * 1024L,
        )
        TestScene {
            NoteeTheme {
                SettingsCard(
                    *driveSettingsRows(
                        account = DriveAccount.SignedIn("a@b.c"),
                        state = DriveSyncState.Synced(instant),
                        conflicts = emptyList(),
                        onSignIn = {},
                        onSyncNow = {},
                        onSignOut = {},
                        onOpenConflict = {},
                        quota = quota,
                    )
                )
            }
        }.use { scene ->
            val allTexts = scene.texts.map { it.first }
            assertTrue(allTexts.any { it.contains("Noteelus") && it.contains("2 ") }, "Shows Noteelus share: $allTexts")
            assertTrue(allTexts.any { it.contains("20 ") && !it.contains("21990") }, "Shows 20 TB/To binary limit: $allTexts")
            assertTrue(allTexts.any { it.contains("10 ") }, "Shows remaining 10 GB/Go for Other: $allTexts")
        }

        // Without a limit (unlimited account)
        val unlimitedQuota = DriveQuota(
            usageBytes = 4L * 1024L * 1024L * 1024L,
            limitBytes = null,
            noteelusBytes = 512L * 1024L * 1024L,
        )
        TestScene {
            NoteeTheme {
                SettingsCard(
                    *driveSettingsRows(
                        account = DriveAccount.SignedIn("a@b.c"),
                        state = DriveSyncState.Synced(instant),
                        conflicts = emptyList(),
                        onSignIn = {},
                        onSyncNow = {},
                        onSignOut = {},
                        onOpenConflict = {},
                        quota = unlimitedQuota,
                    )
                )
            }
        }.use { scene ->
            val allTexts = scene.texts.map { it.first }
            assertTrue(allTexts.any { it.contains("Noteelus") && it.contains("512 ") }, "Unlimited quota shows Noteelus share: $allTexts")
            assertFalse(allTexts.any { it.contains("20 ") }, "Unlimited quota has no limit: $allTexts")
        }

        // Offline and Syncing do not show the quota box
        TestScene {
            NoteeTheme {
                SettingsCard(
                    *driveSettingsRows(
                        account = DriveAccount.SignedIn("a@b.c"),
                        state = DriveSyncState.Offline,
                        conflicts = emptyList(),
                        onSignIn = {},
                        onSyncNow = {},
                        onSignOut = {},
                        onOpenConflict = {},
                        quota = quota,
                    )
                )
            }
        }.use { scene ->
            assertFalse(scene.texts.any { it.first.contains("Noteelus") })
        }

        // Fractional values between 10 and 100 keep one decimal so total vs Other stays consistent,
        // while exact integers (12, 20) stay decimal-free.
        val fractionalQuota = DriveQuota(
            usageBytes = (30.66 * 1024.0 * 1024.0 * 1024.0).toLong(),
            limitBytes = twentyTib,
            noteelusBytes = 362L * 1024L * 1024L,
        )
        TestScene {
            NoteeTheme {
                SettingsCard(
                    *driveSettingsRows(
                        account = DriveAccount.SignedIn("a@b.c"),
                        state = DriveSyncState.Synced(instant),
                        conflicts = emptyList(),
                        onSignIn = {},
                        onSyncNow = {},
                        onSignOut = {},
                        onOpenConflict = {},
                        quota = fractionalQuota,
                    )
                )
            }
        }.use { scene ->
            val allTexts = scene.texts.map { it.first }
            assertTrue(allTexts.any { it.contains("30.7") || it.contains("30,7") }, "Shows 30.7 total: $allTexts")
            assertTrue(allTexts.any { it.contains("30.3") || it.contains("30,3") }, "Shows 30.3 Other: $allTexts")
            assertTrue(allTexts.any { it.contains("362 ") }, "Shows 362 MB/Mo Noteelus: $allTexts")
        }
    }

    @Test
    fun unifiedCardRendersPrimaryAndSecondaryAccountsWithSymmetricActionsAndAddAccount() = runBlocking {
        val instant = Instant.parse("2026-03-05T10:20:00Z")
        val primarySyncs = AtomicInteger(0)
        val secondarySyncs = AtomicReference<String?>(null)
        val openedFolders = mutableListOf<String>()
        val disconnectedSecondary = AtomicReference<SecondaryDriveStatus?>(null)
        val addCalls = AtomicInteger(0)

        val secondary = SecondaryDriveStatus(
            email = "sec@example.com",
            account = DriveAccount.SignedIn("sec@example.com"),
            state = DriveSyncState.Synced(instant),
            quota = DriveQuota(usageBytes = 2L * 1024L * 1024L, limitBytes = 15L * 1024L * 1024L * 1024L, noteelusBytes = 0L),
            folderId = "sec-folder",
            spaceCount = 2,
        )

        TestScene {
            NoteeTheme {
                SettingsCard(
                    *driveSettingsRows(
                        account = DriveAccount.SignedIn("pri@example.com"),
                        state = DriveSyncState.Synced(instant),
                        conflicts = emptyList(),
                        onSignIn = {},
                        onSyncNow = { primarySyncs.incrementAndGet() },
                        onSignOut = {},
                        onOpenConflict = {},
                        folderId = "pri-folder",
                        onOpenFolder = { openedFolders += it },
                        quota = DriveQuota(usageBytes = 12L * 1024L * 1024L * 1024L, limitBytes = 20L * 1024L * 1024L * 1024L * 1024L, noteelusBytes = 1024L * 1024L * 1024L),
                        primarySpaceCount = 1,
                        secondaryAccounts = listOf(secondary),
                        onSyncSecondaryNow = { secondarySyncs.set(it) },
                        onRequestDisconnectSecondary = { disconnectedSecondary.set(it) },
                        onAddSecondaryAccount = { addCalls.incrementAndGet() },
                    )
                )
            }
        }.use { scene ->
            val primaryBadge = getString(Res.string.drive_account_primary_badge)
            val oneSpace = getPluralString(Res.plurals.drive_spaces_count, 1, 1)
            val twoSpaces = getPluralString(Res.plurals.drive_spaces_count, 2, 2)
            val syncNow = getString(Res.string.drive_sync_now)
            val menuLabel = getString(Res.string.a11y_drive_account_menu)
            val openFolder = getString(Res.string.drive_open_folder)
            val signOut = getString(Res.string.drive_sign_out)
            val addAccount = getString(Res.string.drive_secondary_add)

            val allTexts = scene.texts.map { it.first }
            assertTrue("pri@example.com" in allTexts)
            assertTrue("sec@example.com" in allTexts)
            assertEquals(1, allTexts.count { it == primaryBadge }, "Primary badge shown once on primary account")
            assertTrue(allTexts.any { it.startsWith("$oneSpace · ") }, "Primary shows 1 space plural: $allTexts")
            assertTrue(allTexts.any { it.startsWith("$twoSpaces · ") }, "Secondary shows 2 spaces plural: $allTexts")
            assertEquals(1, allTexts.count { it == addAccount }, "Single Add account action at foot of card")

            val syncButtons = scene.allBoundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(syncNow) == true }
            val menuButtons = scene.allBoundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(menuLabel) == true }
            assertEquals(2, syncButtons.size, "Both accounts show 1-click Sync button")
            assertEquals(2, menuButtons.size, "Both accounts show ••• menu button")

            // Click secondary 1-click Sync icon button (second occurrence)
            scene.clickAt(syncButtons[1].center.x, syncButtons[1].center.y)
            waitUntil("secondary sync called") { secondarySyncs.get() == "sec@example.com" }

            // Open secondary ••• menu and click Open folder
            scene.clickAt(menuButtons[1].center.x, menuButtons[1].center.y)
            waitUntil("secondary menu open") { scene.texts.any { it.first == openFolder } }
            scene.clickOn { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == openFolder } == true }
            waitUntil("secondary folder opened") { openedFolders == listOf("sec-folder") }

            // Open secondary ••• menu and click Sign out
            Thread.sleep(100)
            scene.renderFrame()
            scene.clickAt(menuButtons[1].center.x, menuButtons[1].center.y)
            waitUntil("secondary menu open again") { scene.texts.any { it.first == signOut } }
            scene.clickOn { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == signOut } == true }
            waitUntil("secondary disconnect requested") { disconnectedSecondary.get() == secondary }

            // Click + Add account
            Thread.sleep(100)
            scene.renderFrame()
            scene.clickOn { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == addAccount } == true }
            waitUntil("add account called") { addCalls.get() == 1 }
        }
    }

    @Test
    fun primarySignOutDialogPassesDeleteLocalToggleState() = runBlocking {
        val signOutAnswers = mutableListOf<Boolean>()
        TestScene {
            NoteeTheme {
                SettingsCard(
                    *driveSettingsRows(
                        account = DriveAccount.SignedIn("a@b.c"),
                        state = DriveSyncState.Off,
                        conflicts = emptyList(),
                        onSignIn = {},
                        onSyncNow = {},
                        onSignOut = { deleteLocal -> signOutAnswers += deleteLocal },
                        onOpenConflict = {},
                    )
                )
            }
        }.use { scene ->
            val menuLabel = getString(Res.string.a11y_drive_account_menu)
            val signOutText = getString(Res.string.drive_sign_out)
            val dialogTitle = getString(Res.string.drive_sign_out_confirm_title)
            val toggleTitle = getString(Res.string.drive_sign_out_delete_local_title)

            // 1. Default (toggle off) passes false
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(menuLabel) == true
            }
            waitUntil("Sign out menu entry shown") { scene.texts.any { it.first == signOutText } }
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == signOutText } == true
            }
            waitUntil("Dialog shown") { scene.texts.any { it.first == dialogTitle } }
            val confirm1 = scene.allBoundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == signOutText } == true
            }.last()
            scene.clickAt(confirm1.center.x, confirm1.center.y)
            waitUntil("First signOut recorded") { signOutAnswers.size == 1 }
            assertEquals(listOf(false), signOutAnswers)

            // 2. Toggle on then confirm passes true
            Thread.sleep(100)
            scene.renderFrame()
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(menuLabel) == true
            }
            waitUntil("Sign out menu entry shown again") { scene.texts.any { it.first == signOutText } }
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == signOutText } == true
            }
            waitUntil("Dialog shown again") { scene.texts.any { it.first == dialogTitle } }
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == toggleTitle } == true
            }
            Thread.sleep(80)
            scene.renderFrame()
            val confirm2 = scene.allBoundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == signOutText } == true
            }.last()
            scene.clickAt(confirm2.center.x, confirm2.center.y)
            waitUntil("Second signOut recorded") { signOutAnswers.size == 2 }
            assertEquals(listOf(false, true), signOutAnswers)
        }
    }
}
