package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.ContainerCipher
import com.melanoxy.noteelus.core.crypto.platformCipherSuite
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.drive.DRIVE_STORED_NAME
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.applyDriveChanges
import com.melanoxy.noteelus.core.drive.driveHttpClient
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.core.FakeDriveAuth
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.sealed.SEALED_NOTE
import com.melanoxy.noteelus.core.database.model.NoteMediaStorage
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.notes.vault.Encryption
import com.melanoxy.noteelus.data.notes.vault.SealedFiles
import com.melanoxy.noteelus.data.notes.vault.VaultAnswer
import com.melanoxy.noteelus.testing.data.CONTAINER_PASSWORD
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.holds
import com.melanoxy.noteelus.testing.data.unlock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class DriveApiOptimizationTest {

    private class MutableClock(var current: Instant = Instant.fromEpochMilliseconds(1_700_000_000_000L)) : Clock {
        override fun now(): Instant = current
    }

    private class Device(
        drive: FakeDrive,
        val clock: MutableClock = MutableClock(),
        val filesAfterNotes: Boolean = true,
        val readsQuota: Boolean = true,
        val auth: FakeDriveAuth = FakeDriveAuth(),
        val database: NoteeDatabase = inMemoryNoteeDatabase(),
        val storage: InMemoryFileStorageManager = InMemoryFileStorageManager(),
        val dataFolder: File = createTempDirectory("drive-opt").toFile(),
    ) : AutoCloseable {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val sealedFiles = SealedFiles(dataFolder.path)
        val vault = ContainerVault(
            ContainerCipher(checkNotNull(platformCipherSuite()), 1_000),
            database,
            scope,
            sealedFiles,
        )
        val repository = NoteRepositoryImp(
            database.folderDao(),
            database.noteDao(),
            database.explorerOrderDao(),
            database.trashDao(),
            database.containerDao(),
            scope,
            autosaveDebounceMillis = 60_000,
            vault = vault,
            spaceDao = database.spaceDao(),
        )
        val sync = DriveSyncService(
            auth = auth,
            drive = DriveClient(driveHttpClient(drive.engine()), auth),
            dao = database.driveDao(),
            session = repository.noteEditorSession,
            scope = scope,
            clock = clock,
            afterAnEdit = 60.seconds,
            every = 5.minutes,
            storage = storage,
            filesAfterNotes = filesAfterNotes,
            vault = vault,
            database = database,
            settlesAtUnlock = false,
            readsQuota = readsQuota,
        )

        suspend fun syncNotesAndFiles() {
            sync.syncNow()
            assertIs<DriveSyncState.Synced>(sync.state.value)
            sync.syncFilesNow()
        }

        override fun close() {
            scope.cancel()
            database.close()
            dataFolder.deleteRecursively()
        }
    }

    private val drive = FakeDrive()
    private val devices = mutableListOf<Device>()

    @AfterTest
    fun tearDown() {
        devices.forEach { it.close() }
    }

    private fun newDevice(
        clock: MutableClock = MutableClock(),
        filesAfterNotes: Boolean = true,
        readsQuota: Boolean = true,
    ): Device = Device(drive = drive, clock = clock, filesAfterNotes = filesAfterNotes, readsQuota = readsQuota).also {
        devices += it
    }

    @Test
    fun idleSyncWithAttachmentsSealedContainerAndQuotaUsesOnlyOneChangesCall() = runBlocking<Unit> {
        val dev = newDevice(filesAfterNotes = false, readsQuota = true)
        val plainFolder = dev.repository.createFolder(FolderEntity(name = "Work"))
        val pic = "49920eb6-6357-4d78-baa9-cfd32945879a.png"
        dev.storage.saveFileNamed(pic, byteArrayOf(1, 2, 3, 4))
        dev.database.noteDao().insertLast(NoteEntity(folderId = plainFolder, title = "Plain", content = "![p]($pic)"))

        val sealedBox = dev.repository.createContainer("Vault")
        val sealedFolder = dev.repository.createFolder(FolderEntity(name = "Secret", containerId = sealedBox))
        val sealedPic = "89920eb6-6357-4d78-baa9-cfd32945879b.png"
        dev.storage.saveFileNamed(sealedPic, byteArrayOf(5, 6, 7, 8))
        dev.database.noteDao().insertLast(NoteEntity(folderId = sealedFolder, title = "Hidden", content = "![s]($sealedPic)"))
        assertIs<Encryption.Encrypted>(dev.vault.encrypt(sealedBox, CONTAINER_PASSWORD.toCharArray()))
        dev.vault.filesDone(dev.database.sealedDao().container(sealedBox)!!.uuid)

        dev.syncNotesAndFiles()
        // Sync once more to settle any self-written changes from the initial push
        dev.syncNotesAndFiles()

        drive.requests.clear()
        dev.sync.syncNow()
        delay(50) // allow any erroneously launched background files pass to run if it were triggered

        assertEquals(listOf("GET /drive/v3/changes"), drive.requests)
    }

    @Test
    fun textOnlyNoteEditSkipsFilesPassAndQuotaRead() = runBlocking<Unit> {
        val dev = newDevice(filesAfterNotes = false, readsQuota = true)
        val folder = dev.repository.createFolder(FolderEntity(name = "Notes"))
        val pic = "49920eb6-6357-4d78-baa9-cfd32945879a.png"
        dev.storage.saveFileNamed(pic, byteArrayOf(1, 2, 3))
        val noteId = dev.database.noteDao().insertLast(NoteEntity(folderId = folder, title = "Diary", content = "init\n![p]($pic)"))
        dev.syncNotesAndFiles()
        dev.syncNotesAndFiles()

        // Enable automatic filesAfterNotes-like check via a second device with filesAfterNotes = true on the same DB/Drive?
        // Test directly with filesAfterNotes = true:
        val active = Device(
            drive = drive,
            clock = dev.clock,
            filesAfterNotes = true,
            readsQuota = true,
            database = dev.database,
            storage = dev.storage,
        )
        try {
            // Wait for any initial background files pass to settle
            active.sync.syncNow()
            withTimeout(5_000) { while (active.sync.hasPendingWork()) delay(10) }
            delay(50)

            drive.requests.clear()
            active.database.noteDao().updateContentNote(noteId, "updated text only\n![p]($pic)", active.clock.now().toEpochMilliseconds())
            active.sync.syncNow()
            delay(100)

            // No GET /drive/v3/about, no attachment list/upload calls
            assertTrue(drive.requests.none { it == "GET /drive/v3/about" }, "unexpected quota read: ${drive.requests}")
            assertTrue(drive.requests.count { it == "GET /drive/v3/changes" } == 1, "expected single changes check: ${drive.requests}")
            assertTrue(drive.requests.none { it.startsWith("POST ") }, "unexpected create/upload: ${drive.requests}")
        } finally {
            active.scope.cancel()
        }
    }

    @Test
    fun quotaIsThrottledWithin30MinutesAndRefreshedAfterFileUploadOrInterval() = runBlocking<Unit> {
        val clock = MutableClock()
        val dev = newDevice(clock = clock, filesAfterNotes = false, readsQuota = true)
        val folder = dev.repository.createFolder(FolderEntity(name = "Notes"))
        dev.database.noteDao().insertLast(NoteEntity(folderId = folder, title = "N1", content = "body"))

        dev.sync.syncNow()
        assertEquals(1, drive.requests.count { it == "GET /drive/v3/about" })
        assertNotNull(dev.sync.quota.value)

        // 10 minutes later: quota is NOT re-fetched on regular note sync
        clock.current = clock.current + 10.minutes
        dev.sync.syncNow()
        assertEquals(1, drive.requests.count { it == "GET /drive/v3/about" })

        // 31 minutes later: quota IS refreshed
        clock.current = clock.current + 21.minutes
        dev.sync.syncNow()
        assertEquals(2, drive.requests.count { it == "GET /drive/v3/about" })

        // Immediately after, a file upload triggers a fresh quota read
        val pic = "49920eb6-6357-4d78-baa9-cfd32945879a.png"
        dev.storage.saveFileNamed(pic, byteArrayOf(9, 8, 7))
        dev.database.noteDao().insertLast(NoteEntity(folderId = folder, title = "N2", content = "![p]($pic)"))
        dev.syncNotesAndFiles()
        assertEquals(3, drive.requests.count { it == "GET /drive/v3/about" })
    }

    @Test
    fun syncOnResumeDeduplicatesWhenLaunchSyncIsInFlight() = runBlocking<Unit> {
        val dev = newDevice(filesAfterNotes = false, readsQuota = false)
        val folder = dev.repository.createFolder(FolderEntity(name = "Work"))
        dev.database.noteDao().insertLast(NoteEntity(folderId = folder, title = "Note", content = "hello"))

        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        drive.beforeAnswer = { method, _ ->
            if (method == "GET" && !entered.isCompleted) {
                entered.complete(Unit)
                release.await()
            }
        }

        val firstSync = launch { dev.sync.syncNow() }
        withTimeout(3_000) { entered.await() }

        // ON_RESUME fires while launch sync is in flight with unchanged local DB
        val resumeJob = launch { dev.sync.syncOnResume() }
        delay(50)
        release.complete(Unit)
        firstSync.join()
        resumeJob.join()
        drive.beforeAnswer = null

        val getChangesOrFiles = drive.requests.count { it == "GET /drive/v3/files" || it == "GET /drive/v3/changes" }
        assertEquals(1, getChangesOrFiles, "syncOnResume must not trigger a duplicate sync: ${drive.requests}")
    }

    @Test
    fun expiredChangeTokenAndExternalFolderTrashRecoverCleanlyViaFullSync() = runBlocking<Unit> {
        val a = newDevice(filesAfterNotes = false, readsQuota = false)
        val b = newDevice(filesAfterNotes = false, readsQuota = false)
        val folder = a.repository.createFolder(FolderEntity(name = "Work"))
        a.database.noteDao().insertLast(NoteEntity(folderId = folder, title = "Kept", content = "content"))
        a.sync.syncNow()
        b.sync.syncNow()

        // 1. Simulate expired changePageToken -> seamless recovery
        drive.expireChangeTokens()
        b.sync.syncNow()
        assertIs<DriveSyncState.Synced>(b.sync.state.value)
        assertEquals(listOf("Kept"), b.database.driveDao().allNotes().filter { it.deletedAt == null }.map { it.title })

        // 2. Simulate external folder trash on Drive -> triggers full sync fallback & trashes descendant note locally
        val remoteFolder = drive.folderNamed("Work")
        remoteFolder.explicitlyTrashed = true
        remoteFolder.version++
        b.sync.syncNow()
        assertIs<DriveSyncState.Synced>(b.sync.state.value)
        assertTrue(b.database.driveDao().allNotes().single().deletedAt != null)
    }

    @Test
    fun onDemandFetchAndPosterUseCacheWithoutFullListAndRecoverExpiredThumbnail() = runBlocking<Unit> {
        val a = newDevice(filesAfterNotes = false, readsQuota = false)
        val b = newDevice(filesAfterNotes = false, readsQuota = false)
        val folder = a.repository.createFolder(FolderEntity(name = "Media"))
        val pic = "49920eb6-6357-4d78-baa9-cfd32945879a.png"
        val video = "59920eb6-6357-4d78-baa9-cfd32945879b.mp4"
        a.storage.saveFileNamed(pic, byteArrayOf(1, 2, 3, 4))
        a.storage.saveFileNamed(video, byteArrayOf(5, 6, 7, 8))
        a.database.noteDao().insertLast(NoteEntity(folderId = folder, title = "Online", content = "![p]($pic)\n![v]($video)", mediaStorage = NoteMediaStorage.ONLINE_ONLY.wireValue))
        a.syncNotesAndFiles()
        drive.files.values.first { it.appProperties[DRIVE_STORED_NAME] == video }.thumbnailBytes = byteArrayOf(9, 10, 11)

        // Device B syncs notes + runs files pass (seeds cache & metadata; stays online-only)
        b.syncNotesAndFiles()

        drive.requests.clear()
        // On-demand downloadLocally uses cached Drive fileId (only 1 alt=media GET, 0 listAttachments!)
        assertTrue(b.sync.downloadAttachmentLocally(pic))
        assertContentEquals(byteArrayOf(1, 2, 3, 4), b.storage.readFile("${b.storage.getStoragePath()}/$pic"))
        assertEquals(1, drive.requests.size, "expected single download request, got ${drive.requests}")

        // fetchPoster uses cached thumbnailLink (1 thumbnail request, 0 Drive API calls)
        drive.requests.clear()
        val posterPath = b.sync.fetchVideoPoster(video)
        assertNotNull(posterPath)
        assertEquals(1, drive.requests.size, "expected single thumbnail download, got ${drive.requests}")

        // If cached thumbnailLink fails (expired), fetchVideoPoster falls back to targeted findAttachment and recovers
        val thumbFile = drive.files.values.first { it.appProperties[DRIVE_STORED_NAME] == video }
        val newThumbBytes = byteArrayOf(42, 43, 44)
        thumbFile.thumbnailBytes = newThumbBytes
        val video2 = "69920eb6-6357-4d78-baa9-cfd32945879c.mp4"
        a.storage.saveFileNamed(video2, byteArrayOf(1, 2))
        a.database.noteDao().insertLast(NoteEntity(folderId = folder, title = "Video2", content = "![v2]($video2)", mediaStorage = NoteMediaStorage.ONLINE_ONLY.wireValue))
        a.syncNotesAndFiles()
        b.syncNotesAndFiles()
        // At sync time thumbnailBytes wasn't set on video2, so cached thumbnailLink is null; now Drive generates it:
        drive.files.values.first { it.appProperties[DRIVE_STORED_NAME] == video2 }.thumbnailBytes = newThumbBytes
        drive.requests.clear()
        assertNotNull(b.sync.fetchVideoPoster(video2))
        assertEquals(2, drive.requests.size, "expected targeted findAttachment + thumbnail download: ${drive.requests}")
    }

    @Test
    fun movingPlainNoteIntoEncryptedContainerDoesNotTrashWhenChangesLag() = runBlocking<Unit> {
        val dev = newDevice(filesAfterNotes = false, readsQuota = false)
        val plainContainer = dev.repository.createContainer("Plain")
        val cipherContainer = dev.repository.createContainer("Cypher")
        dev.sync.syncNow()
        assertIs<DriveSyncState.Synced>(dev.sync.state.value)

        assertIs<Encryption.Encrypted>(dev.vault.encrypt(cipherContainer, CONTAINER_PASSWORD.toCharArray()))
        dev.vault.filesDone(dev.database.sealedDao().container(cipherContainer)!!.uuid)
        dev.sync.syncNow()
        assertIs<DriveSyncState.Synced>(dev.sync.state.value)

        assertEquals(
            VaultAnswer.Done,
            dev.vault.unlock(cipherContainer, CONTAINER_PASSWORD.toCharArray()),
        )
        val noteId = dev.database.noteDao().insertLast(
            NoteEntity(folderId = null, containerId = plainContainer, title = "Moved", content = "secret body")
        )
        val noteUuid = checkNotNull(dev.database.sealedDao().note(noteId)).uuid
        dev.sync.syncNow()
        assertIs<DriveSyncState.Synced>(dev.sync.state.value)

        val outcome = dev.repository.pasteNote(
            noteId = noteId,
            target = NotePlace.Container(cipherContainer),
            isCut = true,
            copySuffix = "(copie)",
        )
        assertEquals(PasteOutcome.Pasted, outcome)

        // Pass #1 uploads the newly sealed note: write-through cache must record it immediately.
        dev.sync.syncNow()
        assertIs<DriveSyncState.Synced>(dev.sync.state.value)
        val sealedRowAfterPass1 = assertNotNull(dev.database.sealedDao().sealedSyncRow(SEALED_NOTE, noteUuid))
        val sealedFileId = assertNotNull(sealedRowAfterPass1.fileId)
        assertNotNull(
            dev.database.driveDao().remoteFile(sealedFileId),
            "write-through cache must contain newly uploaded sealed note right after Pass #1",
        )

        // Pass #2 settles the FakeDrive changes token past the creation, then simulate lagging
        // changes.list by dropping the cache row while keeping the file live on Drive.
        dev.sync.syncNow()
        assertIs<DriveSyncState.Synced>(dev.sync.state.value)
        dev.database.driveDao().deleteRemoteFiles(listOf(sealedFileId))

        // Pass #3 sees remote == null from the cache, verifies via fileMetadata, and must NOT trash the note.
        dev.sync.syncNow()
        assertIs<DriveSyncState.Synced>(dev.sync.state.value)
        val localNote = assertNotNull(dev.database.sealedDao().noteByUuid(noteUuid))
        assertNull(localNote.deletedAt, "sealed note must stay live when Drive still holds it")
        assertEquals(sealedFileId, dev.database.sealedDao().sealedSyncRow(SEALED_NOTE, noteUuid)?.fileId)
        assertNotNull(dev.database.driveDao().remoteFile(sealedFileId))
    }

    @Test
    fun plainNoteCreatedOnDeltaSyncIsCachedAndSurvivesMissingDelta() = runBlocking<Unit> {
        val dev = newDevice(filesAfterNotes = false, readsQuota = false)
        val folder = dev.repository.createFolder(FolderEntity(name = "Notes"))
        dev.sync.syncNow()
        assertIs<DriveSyncState.Synced>(dev.sync.state.value)

        val noteId = dev.database.noteDao().insertLast(
            NoteEntity(folderId = folder, title = "Fresh", content = "hello delta")
        )
        val noteUuid = checkNotNull(dev.database.sealedDao().note(noteId)).uuid

        dev.sync.syncNow()
        assertIs<DriveSyncState.Synced>(dev.sync.state.value)
        val fileId = dev.database.driveDao().noteSyncRow(noteUuid)?.fileId?.takeIf { it.isNotEmpty() }
        assertNotNull(fileId)
        assertNotNull(
            dev.database.driveDao().remoteFile(fileId),
            "write-through cache must contain newly created plain note",
        )

        dev.sync.syncNow()
        assertIs<DriveSyncState.Synced>(dev.sync.state.value)
        dev.database.driveDao().deleteRemoteFiles(listOf(fileId))

        dev.sync.syncNow()
        assertIs<DriveSyncState.Synced>(dev.sync.state.value)
        val localNote = assertNotNull(dev.database.driveDao().allNotes().firstOrNull { it.uuid == noteUuid })
        assertNull(localNote.deletedAt, "plain note must stay live when Drive still holds it")
        assertNotNull(dev.database.driveDao().remoteFile(fileId))
    }

    @Test
    fun staleVersionInChangesDoesNotRegressWriteThroughCache() = runBlocking<Unit> {
        val dev = newDevice(filesAfterNotes = false, readsQuota = false)
        val folder = dev.repository.createFolder(FolderEntity(name = "Notes"))
        val noteId = dev.database.noteDao().insertLast(
            NoteEntity(folderId = folder, title = "Alpha", content = "initial")
        )
        val noteUuid = checkNotNull(dev.database.sealedDao().note(noteId)).uuid
        dev.sync.syncNow()
        assertIs<DriveSyncState.Synced>(dev.sync.state.value)

        val fileId = assertNotNull(dev.database.driveDao().noteSyncRow(noteUuid)?.fileId)
        val cached = assertNotNull(dev.database.driveDao().remoteFile(fileId))
        dev.database.driveDao().upsertRemoteFiles(listOf(cached.copy(version = "999", name = "Newer.md")))

        // Drive delivers a stale older version in changes.list after a higher write-through version.
        val remoteFile = checkNotNull(drive.files[fileId])
        remoteFile.name = "Stale.md"
        remoteFile.version = 5

        val accountRoot = assertNotNull(dev.database.driveDao().accountRoot())
        val delta = applyDriveChanges(
            drive = DriveClient(driveHttpClient(drive.engine()), dev.auth),
            dao = dev.database.driveDao(),
            accountRoot = accountRoot,
            accountKey = "",
        )
        assertTrue(!delta.requiresFullSync)
        val after = assertNotNull(dev.database.driveDao().remoteFile(fileId))
        assertEquals("999", after.version)
        assertEquals("Newer.md", after.name)
    }
}
