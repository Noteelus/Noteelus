package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.ContainerCipher
import com.melanoxy.noteelus.core.crypto.platformCipherSuite
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_FILE
import com.melanoxy.noteelus.core.drive.DRIVE_STORED_NAME
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.driveHttpClient
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.core.FakeDriveAuth
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.core.database.model.NoteMediaStorage
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.notes.vault.Encryption
import com.melanoxy.noteelus.data.notes.vault.SealedFiles
import com.melanoxy.noteelus.data.notes.vault.VaultAnswer
import com.melanoxy.noteelus.testing.data.CONTAINER_PASSWORD
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.containerNamed
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.lock
import com.melanoxy.noteelus.testing.data.ofKind
import com.melanoxy.noteelus.testing.data.texts
import com.melanoxy.noteelus.testing.data.type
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
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class UnlockExitSyncTest {

    private class AppLikeDevice(
        val drive: FakeDrive,
        val database: NoteeDatabase = inMemoryNoteeDatabase(),
        val auth: FakeDriveAuth = FakeDriveAuth(),
        val storage: InMemoryFileStorageManager = InMemoryFileStorageManager(),
        val readsQuota: Boolean = true,
        val dataFolder: File = createTempDirectory("unlock-exit-device").toFile(),
        var activelyPlaying: (String) -> Boolean = { false },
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
        val session get() = repository.noteEditorSession
        val sync = DriveSyncService(
            auth = auth,
            drive = DriveClient(driveHttpClient(drive.engine()), auth),
            dao = database.driveDao(),
            session = session,
            scope = scope,
            afterAnEdit = 60.seconds,
            every = 5.minutes,
            storage = storage,
            filesAfterNotes = true,
            vault = vault,
            database = database,
            settlesAtUnlock = true,
            readsQuota = readsQuota,
            isFileActivelyPlaying = { name -> activelyPlaying(name) },
        )

        suspend fun syncedWithFiles() {
            sync.syncNow()
            assertIs<DriveSyncState.Synced>(sync.state.value)
            sync.syncFilesNow()
        }

        fun restarted(): AppLikeDevice {
            scope.cancel()
            return AppLikeDevice(
                drive = drive,
                database = database,
                auth = auth,
                storage = storage,
                readsQuota = readsQuota,
                dataFolder = dataFolder,
            )
        }

        override fun close() {
            scope.cancel()
            database.close()
            dataFolder.deleteRecursively()
        }
    }

    private val drive = FakeDrive()
    private val devices = mutableListOf<AppLikeDevice>()
    private val syncDevices = mutableListOf<SyncDevice>()

    @AfterTest
    fun tearDown() {
        devices.forEach { it.close() }
        syncDevices.forEach { it.close() }
    }

    private suspend fun waitFor(what: String, condition: suspend () -> Boolean) {
        val until = System.currentTimeMillis() + 10_000
        while (!condition()) {
            check(System.currentTimeMillis() < until) { "never: $what" }
            delay(20)
        }
    }

    @Test
    fun readOnlyUnlockMakesZeroDriveRequestsAndFlushExitsImmediately() = runBlocking<Unit> {
        val setup = AppLikeDevice(drive).also { devices += it }
        val containerId = setup.repository.createContainer("Coffre")
        val folderId = setup.repository.createFolder(
            com.melanoxy.noteelus.core.database.entities.folder.FolderEntity(
                name = "Docs",
                containerId = containerId,
            ),
        )
        setup.repository.createNote(NotePlace.Folder(folderId), "Secrète", "texte secret", kotlin.uuid.Uuid.random().toString())
        setup.syncedWithFiles()
        assertIs<Encryption.Encrypted>(setup.vault.encrypt(containerId, CONTAINER_PASSWORD.toCharArray()))
        setup.vault.filesDone(setup.database.sealedDao().container(containerId)!!.uuid)
        setup.syncedWithFiles()

        val restarted = setup.restarted().also { devices += it }
        val cId = restarted.database.driveDao().allContainers().single { it.name == "Coffre" }.id
        drive.requests.clear()

        assertEquals(VaultAnswer.Done, restarted.vault.unlock(cId, CONTAINER_PASSWORD.toCharArray()))
        delay(250)

        assertTrue(drive.requests.isEmpty(), "read-only unlock must not hit Drive, got ${drive.requests}")
        assertFalse(restarted.sync.hasPendingWork(), "read-only unlock must not mark pending Drive work")

        withTimeout(1_000) {
            restarted.sync.flush()
        }
        assertTrue(drive.requests.isEmpty(), "flush after read-only unlock must make 0 Drive requests, got ${drive.requests}")
    }

    @Test
    fun readOnlyUnlockFollowedBySealedEditAndAttachmentPushesOnFlush() = runBlocking<Unit> {
        val setup = AppLikeDevice(drive).also { devices += it }
        val containerId = setup.repository.createContainer("Coffre")
        val noteId = setup.repository.createNote(NotePlace.Container(containerId), "Note", "initial", kotlin.uuid.Uuid.random().toString())
        setup.syncedWithFiles()
        assertIs<Encryption.Encrypted>(setup.vault.encrypt(containerId, CONTAINER_PASSWORD.toCharArray()))
        setup.vault.filesDone(setup.database.sealedDao().container(containerId)!!.uuid)
        setup.syncedWithFiles()

        val restarted = setup.restarted().also { devices += it }
        val cId = restarted.database.driveDao().allContainers().single { it.name == "Coffre" }.id
        assertEquals(VaultAnswer.Done, restarted.vault.unlock(cId, CONTAINER_PASSWORD.toCharArray()))
        delay(100)
        assertFalse(restarted.sync.hasPendingWork())

        val storedPicture = checkNotNull(
            restarted.vault.sealNewFile(noteId, "photo.png", ByteArray(64) { (it + 1).toByte() }),
        )
        restarted.session.openNote(noteId)
        restarted.session.edit(restarted.session.editorStateFlow.value.bufferId) {
            it.copy(text = "modifiée\n![photo]($storedPicture)")
        }
        restarted.session.flush()

        assertTrue(restarted.sync.hasPendingWork())
        restarted.sync.flush()
        assertFalse(restarted.sync.hasPendingWork())

        assertTrue(drive.ofKind(DRIVE_KIND_SEALED_FILE).isNotEmpty(), "sealed attachment must be uploaded on flush")
        val checkDevice = SyncDevice(drive).also { syncDevices += it }
        checkDevice.syncedWithFiles()
        val cOnCheck = checkDevice.containerNamed("Coffre")
        checkDevice.unlock(cOnCheck.id)
        val noteTexts = checkDevice.texts(cOnCheck.id).values.single()
        assertEquals("modifiée\n![photo]($storedPicture)", noteTexts.second)
    }

    @Test
    fun unlockSettlesWaitingConflictAndAutoSyncs() = runBlocking<Unit> {
        val a = SyncDevice(drive, filesAfterNotes = true).also { syncDevices += it }
        val b = AppLikeDevice(drive).also { devices += it }

        val cOnA = a.container("Coffre")
        val nOnA = a.noteIn(cOnA, "Partagée", "base")
        a.encrypt(cOnA)
        a.syncedWithFiles()
        b.syncedWithFiles()

        val cOnB = b.database.driveDao().allContainers().single { it.name == "Coffre" }
        val nOnB = b.database.sealedDao().notesOfContainer(cOnB.id).single()

        // Edit on A and push
        a.unlock(cOnA)
        a.type(nOnA, "version identique")
        a.syncedWithFiles()

        // Same text edited independently on B while B also syncs to record a sealed conflict
        assertEquals(VaultAnswer.Done, b.vault.unlock(cOnB.id, CONTAINER_PASSWORD.toCharArray()))
        b.session.openNote(nOnB.id)
        b.session.edit(b.session.editorStateFlow.value.bufferId) { it.copy(text = "version identique") }
        b.session.flush()
        b.vault.lock(cOnB.id)

        // Sync while locked on B creates a sealedConflict waiting for unlock
        b.sync.syncNow()
        assertTrue(b.database.sealedDao().sealedConflicts().isNotEmpty(), "expected sealed conflict while locked")

        val requestsBeforeUnlock = drive.requests.size
        assertEquals(VaultAnswer.Done, b.vault.unlock(cOnB.id, CONTAINER_PASSWORD.toCharArray()))

        waitFor("conflict settled and synced after unlock") {
            b.database.sealedDao().sealedConflicts().isEmpty() &&
                drive.requests.size > requestsBeforeUnlock
        }
    }

    @Test
    fun unlockWithOnlineOnlyNotesTriggersBackgroundFilesWithoutBlockingFlush() = runBlocking<Unit> {
        val setup = AppLikeDevice(drive).also { devices += it }
        val containerId = setup.repository.createContainer("Coffre")
        val noteId = setup.repository.createNote(NotePlace.Container(containerId), "Online", "texte", kotlin.uuid.Uuid.random().toString())
        setup.repository.setNoteMediaStorage(noteId, NoteMediaStorage.ONLINE_ONLY)
        setup.syncedWithFiles()
        assertIs<Encryption.Encrypted>(setup.vault.encrypt(containerId, CONTAINER_PASSWORD.toCharArray()))
        setup.vault.filesDone(setup.database.sealedDao().container(containerId)!!.uuid)
        setup.syncedWithFiles()

        val restarted = setup.restarted().also { devices += it }
        val cId = restarted.database.driveDao().allContainers().single { it.name == "Coffre" }.id

        val filePassEntered = CompletableDeferred<Unit>()
        val releaseFilePass = CompletableDeferred<Unit>()
        drive.beforeAnswer = { method, path ->
            if (method == "GET" && (path == "/drive/v3/files" || path == "/drive/v3/changes")) {
                filePassEntered.complete(Unit)
                releaseFilePass.await()
            }
        }

        assertEquals(VaultAnswer.Done, restarted.vault.unlock(cId, CONTAINER_PASSWORD.toCharArray()))
        withTimeout(2_000) { filePassEntered.await() }

        assertFalse(
            restarted.sync.hasPendingWork(),
            "non-urgent background files pass after unlock must not mark pending exit work",
        )
        withTimeout(1_000) {
            restarted.sync.flush()
        }
        assertFalse(releaseFilePass.isCompleted, "flush must return without waiting for non-urgent files pass")
        releaseFilePass.complete(Unit)
    }

    @Test
    fun pullOnlySyncDoesNotBlockFlushOnBackgroundFilesPass() = runBlocking<Unit> {
        val a = SyncDevice(drive, filesAfterNotes = true).also { syncDevices += it }
        val b = AppLikeDevice(drive, readsQuota = true).also { devices += it }

        val folderOnA = a.folder("Notes")
        a.note(folderOnA, "Première", "un")
        a.syncedWithFiles()
        b.syncedWithFiles()

        // A pushes a second note with an attachment; B pulls it via syncNow() with no local edits
        val picture = "49920eb6-6357-4d78-baa9-cfd32945879a.png"
        a.file(picture, ByteArray(16) { 1 })
        a.note(folderOnA, "Deuxième", "deux\n![p]($picture)")
        a.syncedWithFiles()

        val pictureFileId = drive.attachmentFiles().single().id
        val filePassEntered = CompletableDeferred<Unit>()
        val releaseFilePass = CompletableDeferred<Unit>()
        drive.beforeAnswer = { method, path ->
            if (method == "GET" && path == "/drive/v3/files/$pictureFileId") {
                filePassEntered.complete(Unit)
                releaseFilePass.await()
            }
        }

        b.sync.syncNow()
        assertIs<DriveSyncState.Synced>(b.sync.state.value)
        withTimeout(2_000) { filePassEntered.await() }

        assertFalse(
            b.sync.hasPendingWork(),
            "pull-only sync must not block exit on its background files pass",
        )
        withTimeout(1_000) {
            b.sync.flush()
        }
        assertFalse(releaseFilePass.isCompleted, "flush must not wait for pull-only background files pass")
        releaseFilePass.complete(Unit)
    }

    @Test
    fun lockingEncryptedContainerAfterSealedEditSyncsImmediatelyInBackground() = runBlocking<Unit> {
        val device = AppLikeDevice(drive).also { devices += it }
        val containerId = device.repository.createContainer("Coffre")
        val noteId = device.repository.createNote(
            NotePlace.Container(containerId),
            "Secrète",
            "initial",
            kotlin.uuid.Uuid.random().toString(),
        )
        device.syncedWithFiles()
        assertIs<Encryption.Encrypted>(device.vault.encrypt(containerId, CONTAINER_PASSWORD.toCharArray()))
        device.vault.filesDone(device.database.sealedDao().container(containerId)!!.uuid)
        device.syncedWithFiles()

        val restarted = device.restarted().also { devices += it }
        restarted.sync.start()
        waitFor("initial sync after start") { restarted.sync.state.value is DriveSyncState.Synced }

        val cId = restarted.database.driveDao().allContainers().single { it.name == "Coffre" }.id
        assertEquals(VaultAnswer.Done, restarted.vault.unlock(cId, CONTAINER_PASSWORD.toCharArray()))

        restarted.session.openNote(noteId)
        restarted.session.edit(restarted.session.editorStateFlow.value.bufferId) {
            it.copy(text = "modifiée avant verrouillage")
        }
        delay(50)
        drive.requests.clear()
        // Locking saves & seals the open note and triggers immediate sync without waiting 60s debounce
        assertTrue(restarted.vault.lock(cId))

        waitFor("sealed edit pushed to Drive on container lock") {
            drive.requests.any { !it.startsWith("GET ") } && !restarted.sync.hasPendingWork()
        }
        val reader = SyncDevice(drive).also { syncDevices += it }
        reader.synced()
        val cOnReader = reader.containerNamed("Coffre")
        reader.unlock(cOnReader.id)
        assertEquals("modifiée avant verrouillage", reader.texts(cOnReader.id).values.single().second)
    }

    @Test
    fun lockingEncryptedContainerAfterReadOnlyOpenMakesZeroDriveRequests() = runBlocking<Unit> {
        val setup = AppLikeDevice(drive).also { devices += it }
        val containerId = setup.repository.createContainer("Coffre")
        setup.repository.createNote(
            NotePlace.Container(containerId),
            "Secrète",
            "inchangée",
            kotlin.uuid.Uuid.random().toString(),
        )
        setup.syncedWithFiles()
        assertIs<Encryption.Encrypted>(setup.vault.encrypt(containerId, CONTAINER_PASSWORD.toCharArray()))
        setup.vault.filesDone(setup.database.sealedDao().container(containerId)!!.uuid)
        setup.syncedWithFiles()

        val restarted = setup.restarted().also { devices += it }
        restarted.sync.start()
        waitFor("initial sync after start") { restarted.sync.state.value is DriveSyncState.Synced }
        delay(100)

        val cId = restarted.database.driveDao().allContainers().single { it.name == "Coffre" }.id
        drive.requests.clear()

        assertEquals(VaultAnswer.Done, restarted.vault.unlock(cId, CONTAINER_PASSWORD.toCharArray()))
        assertTrue(restarted.vault.lock(cId))
        delay(250)

        assertTrue(drive.requests.isEmpty(), "read-only unlock+lock must make 0 Drive requests, got ${drive.requests}")
    }

    @Test
    fun leavingEditedNoteTriggersImmediateBackgroundSync() = runBlocking<Unit> {
        val device = AppLikeDevice(drive).also { devices += it }
        val folderId = device.repository.createFolder(
            com.melanoxy.noteelus.core.database.entities.folder.FolderEntity(name = "Notes"),
        )
        val n1 = device.repository.createNote(
            NotePlace.Folder(folderId),
            "Note 1",
            "avant",
            kotlin.uuid.Uuid.random().toString(),
        )
        val n2 = device.repository.createNote(
            NotePlace.Folder(folderId),
            "Note 2",
            "autre",
            kotlin.uuid.Uuid.random().toString(),
        )
        device.sync.start()
        waitFor("initial sync after start") { drive.noteFiles().size == 2 }

        device.session.openNote(n1)
        device.session.edit(device.session.editorStateFlow.value.bufferId) { it.copy(text = "après") }
        // Switching to another note saves n1 and immediately syncs in background without waiting 60s
        device.session.openNote(n2)

        waitFor("edited note pushed immediately when switching notes") {
            drive.noteFiles().any { it.content == "après" }
        }
        assertFalse(device.sync.hasPendingWork())
    }

    @Test
    fun leavingUneditedNoteMakesZeroDriveRequests() = runBlocking<Unit> {
        val device = AppLikeDevice(drive).also { devices += it }
        val folderId = device.repository.createFolder(
            com.melanoxy.noteelus.core.database.entities.folder.FolderEntity(name = "Notes"),
        )
        val n1 = device.repository.createNote(
            NotePlace.Folder(folderId),
            "Note 1",
            "texte 1",
            kotlin.uuid.Uuid.random().toString(),
        )
        val n2 = device.repository.createNote(
            NotePlace.Folder(folderId),
            "Note 2",
            "texte 2",
            kotlin.uuid.Uuid.random().toString(),
        )
        device.sync.start()
        waitFor("initial sync after start") {
            device.sync.state.value is DriveSyncState.Synced && drive.noteFiles().size == 2
        }
        delay(100)
        drive.requests.clear()

        device.session.openNote(n1)
        device.session.openNote(n2)
        delay(250)

        assertTrue(drive.requests.isEmpty(), "switching between unedited notes must make 0 Drive requests, got ${drive.requests}")
    }

    @Test
    fun fetchAttachmentsOnReadOnlyContainerDoesNotBlockFlush() = runBlocking<Unit> {
        val setup = AppLikeDevice(drive).also { devices += it }
        val containerId = setup.repository.createContainer("Coffre")
        val noteId = setup.repository.createNote(
            NotePlace.Container(containerId),
            "Vidéo",
            "initial",
            kotlin.uuid.Uuid.random().toString(),
        )
        setup.syncedWithFiles()
        assertIs<Encryption.Encrypted>(setup.vault.encrypt(containerId, CONTAINER_PASSWORD.toCharArray()))
        val storedVideo = checkNotNull(
            setup.vault.sealNewFile(noteId, "clip.mp4", ByteArray(64) { (it + 1).toByte() }),
        )
        setup.session.openNote(noteId)
        setup.session.edit(setup.session.editorStateFlow.value.bufferId) {
            it.copy(text = "![clip]($storedVideo)")
        }
        setup.session.flush()
        setup.syncedWithFiles()

        val restarted = setup.restarted().also { devices += it }
        val cId = restarted.database.driveDao().allContainers().single { it.name == "Coffre" }.id
        assertEquals(VaultAnswer.Done, restarted.vault.unlock(cId, CONTAINER_PASSWORD.toCharArray()))
        delay(100)

        val filePassEntered = CompletableDeferred<Unit>()
        val releaseFilePass = CompletableDeferred<Unit>()
        drive.beforeAnswer = { method, path ->
            if (method == "GET" && (path == "/drive/v3/files" || path == "/drive/v3/changes")) {
                filePassEntered.complete(Unit)
                releaseFilePass.await()
            }
        }

        restarted.sync.fetchAttachments(setOf(storedVideo))
        withTimeout(2_000) { filePassEntered.await() }

        withTimeout(1_000) {
            restarted.sync.flush()
        }
        assertFalse(releaseFilePass.isCompleted, "flush must return without waiting for fetchAttachments")
        // Until Drive's list of files is known here, a file of this device counts as still to send
        assertTrue(restarted.sync.hasPendingWork(), "a file not known to be on Drive was called sent")
        releaseFilePass.complete(Unit)
        withTimeout(10_000) { while (restarted.sync.hasPendingWork()) delay(20) }
    }

    @Test
    fun lockedContainerDoesNotRedownloadEvictedOnlineOnlyVideo() = runBlocking<Unit> {
        val device = AppLikeDevice(drive).also { devices += it }
        val containerId = device.repository.createContainer("Coffre")
        val noteId = device.repository.createNote(
            NotePlace.Container(containerId),
            "Vidéo",
            "initial",
            kotlin.uuid.Uuid.random().toString(),
        )
        device.syncedWithFiles()
        assertIs<Encryption.Encrypted>(device.vault.encrypt(containerId, CONTAINER_PASSWORD.toCharArray()))
        val containerUuid = checkNotNull(device.database.sealedDao().container(containerId)).uuid
        val storedVideo = checkNotNull(
            device.vault.sealNewFile(noteId, "clip.mp4", ByteArray(128) { (it + 3).toByte() }),
        )
        val fileUuid = storedVideo.substringBefore('.')
        device.session.openNote(noteId)
        device.session.edit(device.session.editorStateFlow.value.bufferId) {
            it.copy(text = "![clip]($storedVideo)")
        }
        device.session.flush()
        device.sync.applyNoteMediaStorage(noteId, NoteMediaStorage.ONLINE_ONLY_LARGE)
        device.syncedWithFiles()

        assertFalse(
            device.sealedFiles.exists(device.sealedFiles.sealedFileOf(containerUuid, fileUuid)),
            "evicted online-only video should be deleted locally after upload",
        )
        assertTrue(
            fileUuid in device.sealedFiles.onlineOnlyUuidsOf(containerUuid),
            "evicted online-only video UUID should be persisted in files.online",
        )

        val restarted = device.restarted().also { devices += it }
        drive.requests.clear()
        restarted.syncedWithFiles()

        assertFalse(
            restarted.sealedFiles.exists(restarted.sealedFiles.sealedFileOf(containerUuid, fileUuid)),
            "locked sync pass must not re-download evicted online-only video",
        )
    }

    @Test
    fun textOnlyEditFlushForExitSkipsBackgroundDownloadsWithoutWaiting() = runBlocking<Unit> {
        val a = AppLikeDevice(drive).also { devices += it }
        val folderA = a.repository.createFolder(
            com.melanoxy.noteelus.core.database.entities.folder.FolderEntity(name = "Notes"),
        )
        val noteA = a.repository.createNote(
            NotePlace.Folder(folderA),
            "Texte",
            "version 1",
            kotlin.uuid.Uuid.random().toString(),
        )
        a.syncedWithFiles()

        val b = AppLikeDevice(drive).also { devices += it }
        b.syncedWithFiles()

        // A adds a remote attachment while B is running
        val remotePic = "11111111-2222-3333-4444-555555555555.png"
        val bNoteId = b.database.driveDao().allNotes().single().id
        val aExtraNote = a.repository.createNote(
            NotePlace.Folder(folderA),
            "Autre",
            "![pic]($remotePic)",
            kotlin.uuid.Uuid.random().toString(),
        )
        a.storage.files["${a.storage.getStoragePath()}/$remotePic"] = ByteArray(128) { 9 }
        a.syncedWithFiles()
        assertTrue(aExtraNote > 0)

        val remoteFileId = drive.attachmentFiles().single().id
        val downloadStarted = CompletableDeferred<Unit>()
        val releaseDownload = CompletableDeferred<Unit>()
        drive.beforeAnswer = { method, path ->
            if (method == "GET" && path == "/drive/v3/files/$remoteFileId") {
                downloadStarted.complete(Unit)
                releaseDownload.await()
            }
        }

        // Pull on B starts a slow background download of remotePic
        b.sync.syncNow()
        withTimeout(2_000) { downloadStarted.await() }

        // User edits 1 line of text (no new attachment) on B and hits Cmd+Q -> flushForExit()
        b.session.openNote(bNoteId)
        b.session.edit(b.session.editorStateFlow.value.bufferId) { it.copy(text = "version 2") }
        withTimeout(2_000) {
            b.sync.flushForExit()
        }

        assertTrue(drive.noteFiles().any { it.content == "version 2" }, "text edit must reach Drive on exit")
        assertFalse(releaseDownload.isCompleted, "text-only flushForExit must not wait for background downloads")
        releaseDownload.complete(Unit)
    }

    @Test
    fun newFileUploadFlushForExitPreemptsStalledBackgroundDownloads() = runBlocking<Unit> {
        val a = AppLikeDevice(drive).also { devices += it }
        val box = a.repository.createContainer("Coffre")
        val noteA = a.repository.createNote(
            NotePlace.Container(box),
            "Secret",
            "base",
            kotlin.uuid.Uuid.random().toString(),
        )
        a.syncedWithFiles()
        assertIs<Encryption.Encrypted>(a.vault.encrypt(box, CONTAINER_PASSWORD.toCharArray()))
        val containerUuid = checkNotNull(a.database.sealedDao().container(box)).uuid
        a.syncedWithFiles()

        val b = AppLikeDevice(drive).also { devices += it }
        b.syncedWithFiles()
        val boxB = b.database.driveDao().allContainers().single { it.name == "Coffre" }.id
        assertEquals(VaultAnswer.Done, b.vault.unlock(boxB, CONTAINER_PASSWORD.toCharArray()))
        b.syncedWithFiles()

        // A uploads a remote sealed file referenced by noteA that B will try to download in background
        val remoteStored = checkNotNull(a.vault.sealNewFile(noteA, "remote.jpg", ByteArray(256) { 5 }))
        val remoteUuid = remoteStored.substringBefore('.')
        a.session.openNote(noteA)
        a.session.edit(a.session.editorStateFlow.value.bufferId) { it.copy(text = "![remote]($remoteStored)") }
        a.syncedWithFiles()
        val remoteDriveId = drive.ofKind(DRIVE_KIND_SEALED_FILE)
            .single { it.appProperties[DRIVE_STORED_NAME] == remoteUuid }.id

        val downloadStarted = CompletableDeferred<Unit>()
        val neverFinishes = CompletableDeferred<Unit>()
        drive.beforeAnswer = { method, path ->
            if (method == "GET" && path == "/drive/v3/files/$remoteDriveId") {
                downloadStarted.complete(Unit)
                neverFinishes.await()
            }
        }

        // Background sync on B stalls while downloading A's remote file
        b.sync.syncNow()
        withTimeout(2_000) { downloadStarted.await() }

        // User adds a new local sealed file on B and quits -> flushForExit() must preempt the stalled
        // background download and upload ONLY the new local file
        val noteB = b.database.sealedDao().notesOfContainer(boxB).single().id
        val localStored = checkNotNull(b.vault.sealNewFile(noteB, "mine.jpg", ByteArray(128) { 7 }))
        val localUuid = localStored.substringBefore('.')
        b.session.openNote(noteB)
        b.session.edit(b.session.editorStateFlow.value.bufferId) { it.copy(text = "${it.text}\n![mine]($localStored)") }

        withTimeout(2_000) {
            b.sync.flushForExit()
        }

        assertTrue(
            drive.ofKind(DRIVE_KIND_SEALED_FILE).any { it.appProperties[DRIVE_STORED_NAME] == localUuid },
            "new local sealed file must be uploaded on flushForExit",
        )
        assertFalse(
            b.sealedFiles.exists(b.sealedFiles.sealedFileOf(containerUuid, remoteUuid)),
            "flushForExit must not download remote files",
        )
        neverFinishes.complete(Unit)
    }

    @Test
    fun lockedContainerDefersLargeFilesUntilUnlockWithoutWastingDownloads() = runBlocking<Unit> {
        val a = AppLikeDevice(drive).also { devices += it }
        val box = a.repository.createContainer("Coffre")
        val noteOnline = a.repository.createNote(
            NotePlace.Container(box),
            "Vidéo en ligne",
            "base",
            kotlin.uuid.Uuid.random().toString(),
        )
        val noteLocal = a.repository.createNote(
            NotePlace.Container(box),
            "Vidéo locale",
            "base",
            kotlin.uuid.Uuid.random().toString(),
        )
        a.syncedWithFiles()
        assertIs<Encryption.Encrypted>(a.vault.encrypt(box, CONTAINER_PASSWORD.toCharArray()))
        val containerUuid = checkNotNull(a.database.sealedDao().container(box)).uuid

        val largeBytes = ByteArray(3_200_000) { (it % 251).toByte() }
        val onlineVideo = checkNotNull(a.vault.sealNewFile(noteOnline, "online.mp4", largeBytes))
        val onlineUuid = onlineVideo.substringBefore('.')
        a.session.openNote(noteOnline)
        a.session.edit(a.session.editorStateFlow.value.bufferId) { it.copy(text = "![o]($onlineVideo)") }
        a.session.flush()
        a.sync.applyNoteMediaStorage(noteOnline, NoteMediaStorage.ONLINE_ONLY_LARGE)

        val localVideo = checkNotNull(a.vault.sealNewFile(noteLocal, "local.mp4", largeBytes))
        val localUuid = localVideo.substringBefore('.')
        a.session.openNote(noteLocal)
        a.session.edit(a.session.editorStateFlow.value.bufferId) { it.copy(text = "![l]($localVideo)") }
        a.session.flush()
        a.syncedWithFiles()

        // Fresh device B syncs while LOCKED: neither >= 3 MiB file should be downloaded while locked
        val b = AppLikeDevice(drive).also { devices += it }
        b.syncedWithFiles()
        assertFalse(b.sealedFiles.exists(b.sealedFiles.sealedFileOf(containerUuid, onlineUuid)), "locked B must defer large online-only video")
        assertFalse(b.sealedFiles.exists(b.sealedFiles.sealedFileOf(containerUuid, localUuid)), "locked B must defer large local video until unlocked")

        // Unlock B: background sync downloads ONLY the LOCAL video and never downloads the ONLINE_ONLY_LARGE video
        val boxB = b.database.driveDao().allContainers().single { it.name == "Coffre" }.id
        assertEquals(VaultAnswer.Done, b.vault.unlock(boxB, CONTAINER_PASSWORD.toCharArray()))
        waitFor("local large video downloaded after unlock") {
            b.sealedFiles.exists(b.sealedFiles.sealedFileOf(containerUuid, localUuid))
        }
        assertFalse(
            b.sealedFiles.exists(b.sealedFiles.sealedFileOf(containerUuid, onlineUuid)),
            "online-only large video must never be downloaded on B even after unlock",
        )
    }

    @Test
    fun syncOnResumeSkipsRedundantSyncImmediatelyAfterCleanSync() = runBlocking<Unit> {
        val device = AppLikeDevice(drive).also { devices += it }
        val folder = device.repository.createFolder(
            com.melanoxy.noteelus.core.database.entities.folder.FolderEntity(name = "Notes"),
        )
        device.repository.createNote(NotePlace.Folder(folder), "N", "hello", kotlin.uuid.Uuid.random().toString())
        device.syncedWithFiles()

        drive.requests.clear()
        device.sync.syncOnResume()
        assertTrue(drive.requests.isEmpty(), "immediate syncOnResume after clean sync must make 0 requests, got ${drive.requests}")
    }

    @Test
    fun evictionSkipsActivelyPlayingSealedVideoUntilPlaybackStops() = runBlocking<Unit> {
        val device = AppLikeDevice(drive).also { devices += it }
        val box = device.repository.createContainer("Coffre")
        val noteId = device.repository.createNote(
            NotePlace.Container(box),
            "Clip",
            "base",
            kotlin.uuid.Uuid.random().toString(),
        )
        device.syncedWithFiles()
        assertIs<Encryption.Encrypted>(device.vault.encrypt(box, CONTAINER_PASSWORD.toCharArray()))
        val containerUuid = checkNotNull(device.database.sealedDao().container(box)).uuid
        val storedVideo = checkNotNull(device.vault.sealNewFile(noteId, "playing.mp4", ByteArray(256) { 3 }))
        val fileUuid = storedVideo.substringBefore('.')
        device.session.openNote(noteId)
        device.session.edit(device.session.editorStateFlow.value.bufferId) { it.copy(text = "![v]($storedVideo)") }
        device.session.flush()

        device.activelyPlaying = { name -> name == storedVideo || name == fileUuid }
        device.sync.applyNoteMediaStorage(noteId, NoteMediaStorage.ONLINE_ONLY_LARGE)
        device.syncedWithFiles()

        assertTrue(
            device.sealedFiles.exists(device.sealedFiles.sealedFileOf(containerUuid, fileUuid)),
            "actively playing video must NOT be evicted during sync",
        )

        device.activelyPlaying = { false }
        device.syncedWithFiles()
        assertFalse(
            device.sealedFiles.exists(device.sealedFiles.sealedFileOf(containerUuid, fileUuid)),
            "video should be evicted once playback has stopped",
        )
    }

    @Test
    fun flushForExitWaitsForInFlightNotePullEvenWithoutLocalEdits(): Unit = runBlocking {
        val a = AppLikeDevice(drive).also { devices += it }
        val folderA = a.repository.createFolder(
            com.melanoxy.noteelus.core.database.entities.folder.FolderEntity(name = "Notes"),
        )
        val noteUuid = kotlin.uuid.Uuid.random().toString()
        a.repository.createNote(NotePlace.Folder(folderA), "Titre", "version distante", noteUuid)
        a.syncedWithFiles()

        val b = AppLikeDevice(drive).also { devices += it }
        b.syncedWithFiles()

        // Device A updates the note on Drive while B has NO local edits
        val aNote = a.database.driveDao().allNotes().single()
        a.database.noteDao().updateContentNote(aNote.id, "version distante v2", System.currentTimeMillis() + 5_000)
        a.syncedWithFiles()

        val remoteNoteFileId = drive.noteFiles().single().id
        val pullStarted = CompletableDeferred<Unit>()
        val releasePull = CompletableDeferred<Unit>()
        drive.beforeAnswer = { method, path ->
            if (method == "GET" && path == "/drive/v3/files/$remoteNoteFileId") {
                pullStarted.complete(Unit)
                releasePull.await()
            }
        }

        // Start a pull on B and block it mid-flight
        val pullJob = b.scope.launch { b.sync.syncNow() }
        withTimeout(2_000) { pullStarted.await() }

        // With zero local edits on B, flushForExit() must wait for the in-flight note pull
        val exitFlushFinished = CompletableDeferred<Unit>()
        val exitJob = b.scope.launch {
            b.sync.flushForExit()
            exitFlushFinished.complete(Unit)
        }
        delay(100)
        assertFalse(exitFlushFinished.isCompleted, "flushForExit must wait while note pull is in flight")

        releasePull.complete(Unit)
        withTimeout(3_000) {
            exitFlushFinished.await()
            pullJob.join()
            exitJob.join()
        }
        assertEquals("version distante v2", b.database.driveDao().allNotes().single().content)
    }
}
