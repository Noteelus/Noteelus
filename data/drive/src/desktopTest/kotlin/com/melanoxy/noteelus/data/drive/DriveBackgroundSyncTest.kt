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
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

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

    private fun createSync(
        drive: FakeDrive,
        auth: FakeDriveAuth = FakeDriveAuth(token = "token-1", startAccount = DriveAccount.SignedIn("owner@example.com")),
        db: com.melanoxy.noteelus.core.database.NoteeDatabase = inMemoryNoteeDatabase().also { dbs += it },
        storage: InMemoryFileStorageManager = InMemoryFileStorageManager(),
        backgroundSync: DriveBackgroundSync = SpyBackgroundSync(),
        filesAfterNotes: Boolean = true,
        onAfterSync: (suspend () -> Unit)? = null,
    ): Triple<MultiAccountDriveSync, NoteRepositoryImp, com.melanoxy.noteelus.core.database.NoteeDatabase> {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        val repo = NoteRepositoryImp(
            db.folderDao(), db.noteDao(), db.explorerOrderDao(), db.trashDao(), db.containerDao(),
            applicationScope = scope, autosaveDebounceMillis = 60_000, spaceDao = db.spaceDao(),
        )
        val sync = MultiAccountDriveSync(
            auth = auth,
            drive = DriveClient(driveHttpClient(drive.engine()), auth),
            database = db,
            noteRepository = repo,
            scope = scope,
            storage = storage,
            filesAfterNotes = filesAfterNotes,
            afterAnEdit = 5.seconds,
            every = 5.minutes,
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
}
