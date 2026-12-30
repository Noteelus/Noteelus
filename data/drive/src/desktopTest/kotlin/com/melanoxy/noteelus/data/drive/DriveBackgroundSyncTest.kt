package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.driveHttpClient
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.core.FakeDriveAuth
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class DriveBackgroundSyncTest {

    private class SpyBackgroundSync : DriveBackgroundSync {
        val events = mutableListOf<String>()
        var scheduledCount = 0
        var cancelCount = 0
        var isScheduled = false

        override fun schedulePendingSync(includeFiles: Boolean) {
            events += "schedule:$includeFiles"
            scheduledCount++
            isScheduled = true
        }

        override fun cancelPendingSync() {
            events += "cancel"
            cancelCount++
            isScheduled = false
        }
    }

    private val scopes = mutableListOf<CoroutineScope>()
    private val dbs = mutableListOf<com.melanoxy.noteelus.core.database.NoteeDatabase>()

    @AfterTest
    fun tearDown() {
        scopes.forEach { it.cancel() }
        dbs.forEach { it.close() }
    }

    private class MutableClock(var current: Instant = Instant.fromEpochMilliseconds(1_700_000_000_000L)) : Clock {
        override fun now(): Instant = current
    }

    private suspend fun waitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            delay(25)
        }
        error("Timed out waiting for condition")
    }

    private fun createSync(
        drive: FakeDrive,
        auth: FakeDriveAuth = FakeDriveAuth(token = "token-1", startAccount = DriveAccount.SignedIn("owner@example.com")),
        db: com.melanoxy.noteelus.core.database.NoteeDatabase = inMemoryNoteeDatabase().also { dbs += it },
        storage: InMemoryFileStorageManager = InMemoryFileStorageManager(),
        backgroundSync: DriveBackgroundSync = SpyBackgroundSync(),
        filesAfterNotes: Boolean = true,
        onAfterSync: (suspend () -> Unit)? = null,
        clock: Clock = Clock.System,
        every: Duration = 5.minutes,
        isHeld: () -> Boolean = { false },
        drivePause: suspend (Long) -> Unit = { delay(it) },
    ): Triple<MultiAccountDriveSync, NoteRepositoryImp, com.melanoxy.noteelus.core.database.NoteeDatabase> {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        val repo = NoteRepositoryImp(
            db.folderDao(), db.noteDao(), db.explorerOrderDao(), db.trashDao(), db.containerDao(),
            applicationScope = scope, autosaveDebounceMillis = 60_000, spaceDao = db.spaceDao(),
        )
        val sync = MultiAccountDriveSync(
            auth = auth,
            drive = DriveClient(driveHttpClient(drive.engine()), auth, pause = drivePause),
            database = db,
            noteRepository = repo,
            scope = scope,
            clock = clock,
            storage = storage,
            filesAfterNotes = filesAfterNotes,
            afterAnEdit = 5.seconds,
            every = every,
            isHeld = isHeld,
            settlesAtUnlock = false,
            readsQuota = false,
            onAfterSync = onAfterSync,
            backgroundSync = backgroundSync,
        )
        return Triple(sync, repo, db)
    }

    @Test
    fun flushSchedulesBeforeNetworkAndCancelsWhenDone() = runBlocking {
        val drive = FakeDrive()
        val spy = SpyBackgroundSync()
        val (sync, repo, db) = createSync(drive, backgroundSync = spy)
        val folderId = repo.createFolder(FolderEntity(name = "Folder"))
        db.noteDao().insertLast(NoteEntity(folderId = folderId, title = "Note", content = "hello"))

        var wasScheduledDuringNetwork = false
        drive.beforeAnswer = { _, _ ->
            if (spy.isScheduled) wasScheduledDuringNetwork = true
        }

        sync.flush()

        assertTrue(wasScheduledDuringNetwork, "background sync must be scheduled before network call finishes")
        assertEquals(listOf("schedule:true", "cancel"), spy.events)
        assertFalse(spy.isScheduled)
        assertEquals(listOf("hello"), drive.noteFiles().map { it.content })
    }

    @Test
    fun flushWithNoPendingChangesDoesNotSchedule() = runBlocking {
        val drive = FakeDrive()
        val spy = SpyBackgroundSync()
        val (sync, repo, db) = createSync(drive, backgroundSync = spy)
        val folderId = repo.createFolder(FolderEntity(name = "Folder"))
        db.noteDao().insertLast(NoteEntity(folderId = folderId, title = "Note", content = "hello"))
        sync.syncNow()
        sync.syncFilesNow()
        spy.events.clear()
        spy.scheduledCount = 0
        spy.cancelCount = 0

        sync.flush()

        assertEquals(0, spy.scheduledCount)
        assertFalse(spy.isScheduled)
    }

    @Test
    fun offlineFlushKeepsScheduledAndBackgroundWorkerRetriesThenSucceeds() = runBlocking {
        val drive = FakeDrive()
        val spy = SpyBackgroundSync()
        val (sync, repo, db) = createSync(drive, backgroundSync = spy)
        val folderId = repo.createFolder(FolderEntity(name = "Folder"))
        db.noteDao().insertLast(NoteEntity(folderId = folderId, title = "Note", content = "offline edit"))

        drive.offline = true
        sync.flush()

        assertTrue(spy.isScheduled, "offline flush must leave background sync scheduled")
        assertEquals(0, spy.cancelCount)
        assertEquals(BackgroundSyncOutcome.Retry, sync.flushForBackground(includeFiles = true))

        drive.offline = false
        assertEquals(BackgroundSyncOutcome.Done, sync.flushForBackground(includeFiles = true))
        assertEquals(listOf("offline edit"), drive.noteFiles().map { it.content })
    }

    @Test
    fun coldStartBackgroundFlushUploadsInterruptedAttachmentWhenNoteWasAlreadySynced() = runBlocking {
        val drive = FakeDrive()
        val db = inMemoryNoteeDatabase().also { dbs += it }
        val storage = InMemoryFileStorageManager()
        val spy = SpyBackgroundSync()
        val picture = "49920eb6-6357-4d78-baa9-cfd32945879a.png"
        val pictureBytes = ByteArray(1024) { (it * 3).toByte() }
        storage.saveFileNamed(picture, pictureBytes)

        // First process: notes sync finishes before app swipe interrupts attachment upload.
        val (notesOnlySync, repo, _) = createSync(
            drive = drive,
            db = db,
            storage = storage,
            backgroundSync = spy,
            filesAfterNotes = false,
        )
        val folderId = repo.createFolder(FolderEntity(name = "Photos"))
        db.noteDao().insertLast(NoteEntity(folderId = folderId, title = "Pic", content = "![pic]($picture)"))
        notesOnlySync.syncNow()
        assertEquals(1, drive.noteFiles().size)
        assertTrue(drive.attachmentFiles().isEmpty(), "attachment has not been uploaded yet")

        // Second (cold-start) process using the same persisted DB + storage (like WorkManager after process death)
        val (coldStartSync, _, _) = createSync(
            drive = drive,
            db = db,
            storage = storage,
            backgroundSync = SpyBackgroundSync(),
            filesAfterNotes = true,
        )
        assertTrue(coldStartSync.hasPendingWork(), "the picture is still to send")

        val outcome = coldStartSync.flushForBackground(includeFiles = true)

        assertEquals(BackgroundSyncOutcome.Done, outcome)
        val uploaded = drive.attachmentFiles().single()
        assertEquals(picture, uploaded.name)
        assertContentEquals(pictureBytes, uploaded.bytes)
    }

    @Test
    fun warmProcessSkipsRedundantAttachmentListingAfterCleanFilesPass() = runBlocking {
        val drive = FakeDrive()
        val (sync, repo, db) = createSync(drive, filesAfterNotes = true)
        val folderId = repo.createFolder(FolderEntity(name = "Folder"))
        db.noteDao().insertLast(NoteEntity(folderId = folderId, title = "Note", content = "clean"))

        assertEquals(BackgroundSyncOutcome.Done, sync.flushForBackground(includeFiles = true))
        drive.requests.clear()

        assertEquals(BackgroundSyncOutcome.Done, sync.flushForBackground(includeFiles = true))
        assertTrue(drive.requests.isEmpty(), "expected no redundant Drive requests, got ${drive.requests}")
    }

    @Test
    fun mustReconnectReturnsDoneWithoutEndlessRetries() = runBlocking {
        val drive = FakeDrive()
        val auth = FakeDriveAuth(token = "token-1", startAccount = DriveAccount.MustReconnect("owner@example.com"))
        val spy = SpyBackgroundSync()
        val (sync, _, _) = createSync(drive, auth = auth, backgroundSync = spy)

        val outcome = sync.flushForBackground(includeFiles = true)

        assertEquals(BackgroundSyncOutcome.Done, outcome)
        assertFalse(sync.hasPendingWork())
    }

    @Test
    fun flushInvokesOnAfterSyncOnlyWhenChangesSynced() = runBlocking {
        val drive = FakeDrive()
        var afterSyncCalls = 0
        val (sync, repo, db) = createSync(drive, onAfterSync = { afterSyncCalls++ })
        val folderId = repo.createFolder(FolderEntity(name = "Folder"))
        db.noteDao().insertLast(NoteEntity(folderId = folderId, title = "Note", content = "v1"))

        sync.flush()
        assertEquals(1, afterSyncCalls)

        sync.flush()
        assertEquals(1, afterSyncCalls, "no-op flush must not trigger onAfterSync")
    }

    @Test
    fun syncOnResumeInvokesOnAfterSyncWhenSynced() = runBlocking {
        val drive = FakeDrive()
        var afterSyncCalls = 0
        val (sync, _, _) = createSync(drive, onAfterSync = { afterSyncCalls++ })

        sync.syncOnResume()
        assertEquals(1, afterSyncCalls)
    }

    @Test
    fun concurrentBackgroundFlushesDoNotLivelockInFinishFilesPasses() = runBlocking {
        val drive = FakeDrive()
        val storage = InMemoryFileStorageManager()
        val picture = "49920eb6-6357-4d78-baa9-cfd32945879a.png"
        storage.saveFileNamed(picture, ByteArray(256) { it.toByte() })
        val (sync, repo, db) = createSync(drive = drive, storage = storage, filesAfterNotes = true)
        val folderId = repo.createFolder(FolderEntity(name = "Folder"))
        db.noteDao().insertLast(NoteEntity(folderId = folderId, title = "Note", content = "![pic]($picture)"))

        assertEquals(BackgroundSyncOutcome.Done, sync.flushForBackground(includeFiles = true))

        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        drive.beforeAnswer = { _, _ ->
            if (entered.complete(Unit)) release.await()
        }

        val holder = async(Dispatchers.Default) { sync.syncFilesNow() }
        withTimeout(5.seconds) { entered.await() }

        val callers = List(3) {
            async(Dispatchers.Default) { sync.flushForBackground(includeFiles = true) }
        }
        delay(100)
        release.complete(Unit)

        val outcomes = withTimeout(5.seconds) {
            holder.await()
            callers.awaitAll()
        }
        assertEquals(List(3) { BackgroundSyncOutcome.Done }, outcomes)
    }

    @Test
    fun periodicSyncDoesNotStormEverySecondWhileOfflineAndRecoversWhenBackOnline() = runBlocking {
        val drive = FakeDrive()
        val t0 = Instant.fromEpochMilliseconds(1_700_000_000_000L)
        val clock = MutableClock(t0)
        val (sync, _, _) = createSync(
            drive = drive,
            clock = clock,
            every = 1500.milliseconds,
            filesAfterNotes = false,
        )
        val syncingCount = AtomicInteger(0)
        val stateCollector = launch(Dispatchers.Default) {
            sync.primary.state.collect { st ->
                if (st is DriveSyncState.Syncing) syncingCount.incrementAndGet()
            }
        }
        try {
            sync.start()
            waitUntil { sync.state.value == DriveSyncState.Synced(t0) }

            drive.offline = true
            syncingCount.set(0)
            clock.current = t0 + 5.minutes

            // Wait across the 1500ms period + >2.5s afterwards; without lastPeriodicAttemptAt,
            // elapsed >= every would clamp waitFor to 1s and fire syncNow() ~3-4 times.
            delay(4_300)
            assertEquals(1, syncingCount.get(), "periodic loop must not storm every 1s while offline")
            assertEquals(DriveSyncState.Offline, sync.state.value)

            drive.offline = false
            val tRecover = t0 + 10.minutes
            clock.current = tRecover
            waitUntil { sync.state.value == DriveSyncState.Synced(tRecover) }
            assertEquals(2, syncingCount.get())
        } finally {
            stateCollector.cancel()
        }
    }

    @Test
    fun periodicSyncDoesNotStormWhileHeldOrRateLimitedAndRecovers() = runBlocking {
        // 1. isHeld() == true
        val driveHeld = FakeDrive()
        val t0 = Instant.fromEpochMilliseconds(1_700_000_000_000L)
        val clockHeld = MutableClock(t0)
        val held = AtomicBoolean(false)
        val heldChecks = AtomicInteger(0)
        val (syncHeld, _, _) = createSync(
            drive = driveHeld,
            clock = clockHeld,
            every = 1500.milliseconds,
            filesAfterNotes = false,
            isHeld = {
                val isNowHeld = held.get()
                if (isNowHeld) heldChecks.incrementAndGet()
                isNowHeld
            },
        )
        syncHeld.start()
        waitUntil { syncHeld.state.value == DriveSyncState.Synced(t0) }

        held.set(true)
        heldChecks.set(0)
        clockHeld.current = t0 + 5.minutes
        delay(4_300)
        assertEquals(1, heldChecks.get(), "periodic loop must not storm every 1s while held")

        held.set(false)
        val tRecoverHeld = t0 + 10.minutes
        clockHeld.current = tRecoverHeld
        waitUntil { syncHeld.state.value == DriveSyncState.Synced(tRecoverHeld) }

        // 2. HTTP 429 RateLimited
        val drive429 = FakeDrive()
        val clock429 = MutableClock(t0)
        val (sync429, _, _) = createSync(
            drive = drive429,
            clock = clock429,
            every = 1500.milliseconds,
            filesAfterNotes = false,
            drivePause = {},
        )
        val syncing429Count = AtomicInteger(0)
        val collector429 = launch(Dispatchers.Default) {
            sync429.primary.state.collect { st ->
                if (st is DriveSyncState.Syncing) syncing429Count.incrementAndGet()
            }
        }
        try {
            sync429.start()
            waitUntil { sync429.state.value == DriveSyncState.Synced(t0) }

            repeat(6) {
                drive429.scripted.addLast(429 to """{"error":{"errors":[{"reason":"rateLimitExceeded"}]}}""")
            }
            drive429.requests.clear()
            syncing429Count.set(0)
            clock429.current = t0 + 5.minutes

            delay(4_300)
            assertEquals(1, syncing429Count.get(), "periodic loop must not storm every 1s on HTTP 429")
            assertEquals(DriveSyncState.Error(DriveSyncError.RateLimited), sync429.state.value)
            assertEquals(6, drive429.requests.size, "only the single failed attempt (with 5 DriveClient retries) should run")

            val tRecover429 = t0 + 10.minutes
            clock429.current = tRecover429
            waitUntil { sync429.state.value == DriveSyncState.Synced(tRecover429) }
        } finally {
            collector429.cancel()
        }
    }
}
