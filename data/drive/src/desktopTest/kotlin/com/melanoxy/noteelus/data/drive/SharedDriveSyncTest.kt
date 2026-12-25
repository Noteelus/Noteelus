package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_PUBLIC_EXPORT_ATTACHMENT
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_PUBLIC_EXPORT_DOC
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.GOOGLE_DOC_MIME_TYPE
import com.melanoxy.noteelus.core.drive.UnavailableDriveAuth
import com.melanoxy.noteelus.core.drive.driveHttpClient
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.core.FakeDriveAuth
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_KIND_CONTAINER
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_KIND_FOLDER
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_KIND_NOTE
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_MODE_READ_ONLY
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_MODE_READ_WRITE
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_MODE_UNIVERSAL
import com.melanoxy.noteelus.core.database.entities.documentFile.DocumentFileEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.space.SHARED_WITH_ME_SPACE_UUID
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager
import com.melanoxy.noteelus.core.designsystem.theme.AppearanceState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.withTimeoutOrNull

class SharedDriveSyncTest {

    private class Device(
        val db: NoteeDatabase,
        val storage: InMemoryFileStorageManager,
        val repo: NoteRepository,
        val auth: DriveAuth,
        val client: DriveClient,
        val sync: DriveSyncService?,
        val shared: SharedDriveService,
        val scope: CoroutineScope,
    ) : AutoCloseable {
        override fun close() {
            // A query still running when the database closes crashes the test JVM in SQLite
            runBlocking { withTimeoutOrNull(5_000) { scope.coroutineContext[Job]?.cancelAndJoin() } }
            scope.cancel()
            db.close()
        }
    }

    private val toClose = mutableListOf<AutoCloseable>()

    @AfterTest
    fun tearDown() {
        toClose.forEach { it.close() }
        toClose.clear()
    }

    private fun newRepo(db: NoteeDatabase, scope: CoroutineScope): NoteRepositoryImp = NoteRepositoryImp(
        folderDao = db.folderDao(),
        noteDao = db.noteDao(),
        explorerOrderDao = db.explorerOrderDao(),
        trashDao = db.trashDao(),
        containerDao = db.containerDao(),
        applicationScope = scope,
        autosaveDebounceMillis = 60_000,
        appearanceState = AppearanceState(),
        spaceDao = db.spaceDao(),
    )

    private fun authorDevice(drive: FakeDrive): Device {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val db = inMemoryNoteeDatabase()
        val storage = InMemoryFileStorageManager()
        val repo = newRepo(db, scope)
        val auth = FakeDriveAuth()
        val client = DriveClient(driveHttpClient(drive.engine()), auth)
        val sync = DriveSyncService(
            auth = auth,
            drive = client,
            dao = db.driveDao(),
            session = repo.noteEditorSession,
            scope = scope,
            storage = storage,
        )
        val shared = SharedDriveService(
            auth = auth,
            drive = client,
            database = db,
            noteRepository = repo,
            scope = scope,
            storage = storage,
            driveSync = { sync },
        )
        return Device(db, storage, repo, auth, client, sync, shared, scope).also { toClose += it }
    }

    // Receiver has NO Google Drive sign-in (UnavailableDriveAuth), proving public-ready unauthenticated access
    private fun receiverDevice(drive: FakeDrive): Device {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val db = inMemoryNoteeDatabase()
        val storage = InMemoryFileStorageManager()
        val repo = newRepo(db, scope)
        val auth = UnavailableDriveAuth()
        val client = DriveClient(driveHttpClient(drive.engine()), auth)
        val shared = SharedDriveService(
            auth = auth,
            drive = client,
            database = db,
            noteRepository = repo,
            scope = scope,
            storage = storage,
        )
        return Device(db, storage, repo, auth, client, null, shared, scope).also { toClose += it }
    }

    private suspend fun waitUntil(check: suspend () -> Boolean) {
        repeat(100) {
            if (check()) return
            delay(20)
        }
        error("Timed out waiting for condition")
    }

    @Test
    fun noteWithAttachmentSharesUpdatesAndRevokesWithSignedOutReceiver(): Unit = runBlocking {
        val drive = FakeDrive()
        val author = authorDevice(drive)
        val receiver = receiverDevice(drive)

        val space = author.repo.ensureDefaultSpace("Personnel")
        val folderId = author.repo.createFolder(FolderEntity(name = "Pub", spaceId = space.id))
        val storedPic = "11111111-2222-3333-4444-555555555555.png"
        val picBytes = byteArrayOf(1, 2, 3, 4, 5, 6, 7)
        author.storage.saveFileNamed(storedPic, picBytes)
        val noteId = author.db.noteDao().upsert(
            NoteEntity(
                folderId = folderId,
                title = "Note Partagée",
                content = "Texte initial\n![image]($storedPic)",
            )
        )
        author.sync!!.syncNow()

        val shareOutcome = author.shared.shareItemPublicly(SHARED_KIND_NOTE, noteId)
        val okShare = assertIs<SharePublicOutcome.Ok>(shareOutcome)
        assertTrue(drive.isPubliclyReadable(okShare.manifestFileId))

        // Receiver is NOT signed into Drive and connects the shared link
        val connect = receiver.shared.connectSharedLink(okShare.shareUrl)
        val connected = assertIs<ConnectSharedOutcome.Connected>(connect)
        assertEquals("Note Partagée", connected.title)

        val tree = receiver.shared.sharedWithMeFlow.first()
        val entry = tree.entries.single()
        val syncedNote = entry.directNotes.single()
        assertEquals("Texte initial\n![image]($storedPic)", syncedNote.content)
        // Attachment downloaded cleanly without auth
        val receiverPic = receiver.storage.readFile("${receiver.storage.getStoragePath()}/$storedPic")
        assertContentEquals(picBytes, receiverPic)
        // Sentinel Space is excluded from receiver's own Drive sync & Space switcher
        assertTrue(receiver.db.driveDao().allNotesForAccount("").none { it.id == syncedNote.id })
        assertTrue(receiver.repo.spacesFlow.first().none { it.uuid == SHARED_WITH_ME_SPACE_UUID })

        // Wait for readOnlyNoteIdsFlow snapshot & verify NoteEditorSession refuses edits to read-only note
        waitUntil { syncedNote.id in receiver.shared.readOnlyNoteIdsFlow.first() && receiver.repo.noteEditorSession.readOnlyNoteIds().contains(syncedNote.id) }
        receiver.repo.openNoteAcrossSpaces(syncedNote.id)
        val openBuf = receiver.repo.noteEditorSession.editorStateFlow.value.bufferId
        receiver.repo.noteEditorSession.edit(openBuf) { it.copy(text = "Tentative locale interdite") }
        assertEquals("Texte initial\n![image]($storedPic)", receiver.repo.noteEditorSession.editorStateFlow.value.textFieldValue.text)

        // Author updates note, syncs & refreshes manifest
        author.db.noteDao().updateContentNote(noteId, "Texte mis à jour !", System.currentTimeMillis())
        author.sync.syncNow()
        author.shared.refreshAllSharedOutManifests()

        // Receiver refreshes and gets updated text seamlessly (including open editor!)
        assertTrue(receiver.shared.syncSharedLink(connected.linkId))
        val updatedTree = receiver.shared.sharedWithMeFlow.first()
        assertEquals("Texte mis à jour !", updatedTree.entries.single().directNotes.single().content)
        assertEquals("Texte mis à jour !", receiver.repo.noteEditorSession.editorStateFlow.value.textFieldValue.text)

        // Duplicate to own Space creates an independent editable copy, then disconnect removes cached rows
        val recSpace = receiver.repo.ensureDefaultSpace("Personnel")
        assertEquals(PasteOutcome.Pasted, receiver.shared.duplicateSharedItemLocally(connected.linkId, recSpace.id))
        receiver.shared.disconnectSharedLink(connected.linkId)
        assertTrue(receiver.shared.sharedWithMeFlow.first().entries.isEmpty())
        val copiedNotes = receiver.repo.getNotesTreeFlow().first().folders.flatMap { it.notes }
        assertEquals(1, copiedNotes.size)
        assertEquals("Texte mis à jour !", copiedNotes.single().content)

        // Author revokes sharing -> connecting again returns NotFoundOrPrivate
        author.shared.stopPublicSharing(SHARED_KIND_NOTE, noteId)
        assertFalse(drive.isPubliclyReadable(okShare.manifestFileId))
        assertEquals(ConnectSharedOutcome.NotFoundOrPrivate, receiver.shared.connectSharedLink(okShare.shareUrl))
    }

    @Test
    fun folderSharingPropagatesAddedAndDeletedNotes(): Unit = runBlocking {
        val drive = FakeDrive()
        val author = authorDevice(drive)
        val receiver = receiverDevice(drive)

        val space = author.repo.ensureDefaultSpace("Personnel")
        val folderId = author.repo.createFolder(FolderEntity(name = "Dossier Partagé", spaceId = space.id))
        val n1 = author.db.noteDao().upsert(NoteEntity(folderId = folderId, title = "N1", content = "Un"))
        val n2 = author.db.noteDao().upsert(NoteEntity(folderId = folderId, title = "N2", content = "Deux"))
        author.sync!!.syncNow()

        val share = assertIs<SharePublicOutcome.Ok>(author.shared.shareItemPublicly(SHARED_KIND_FOLDER, folderId))
        val conn = assertIs<ConnectSharedOutcome.Connected>(receiver.shared.connectSharedLink(share.shareUrl))

        val firstNotes = receiver.shared.sharedWithMeFlow.first().entries.single().folders.single().notes
        assertEquals(listOf("N1", "N2"), firstNotes.map { it.title })

        // Author adds N3 and deletes N1, syncs, and refreshes manifest
        author.db.noteDao().softDelete(n1, System.currentTimeMillis())
        author.db.noteDao().upsert(NoteEntity(folderId = folderId, title = "N3", content = "Trois"))
        author.sync.syncNow()
        author.shared.refreshAllSharedOutManifests()

        assertTrue(receiver.shared.syncSharedLink(conn.linkId))
        val afterNotes = receiver.shared.sharedWithMeFlow.first().entries.single().folders.single().notes
        assertEquals(listOf("N2", "N3"), afterNotes.map { it.title })
        assertNull(receiver.db.noteDao().getNoteById(firstNotes.first { it.title == "N1" }.id).first())
        assertEquals(2, afterNotes.size)
        assertTrue(n2 > 0L)
    }

    @Test
    fun containerSharingSyncsFoldersDirectNotesAndColor(): Unit = runBlocking {
        val drive = FakeDrive()
        val author = authorDevice(drive)
        val receiver = receiverDevice(drive)

        val space = author.repo.ensureDefaultSpace("Personnel")
        val containerId = author.db.containerDao().insertLast(
            ContainerEntity(name = "Conteneur Bleu", color = ContainerColor.Blue, spaceId = space.id)
        )
        val subFolderId = author.db.folderDao().insertLast(
            FolderEntity(name = "Sous-dossier", containerId = containerId, spaceId = space.id)
        )
        author.db.noteDao().upsert(NoteEntity(folderId = subFolderId, title = "Note Dossier", content = "Dans dossier"))
        author.db.noteDao().upsert(NoteEntity(folderId = null, containerId = containerId, title = "Note Directe", content = "Directe"))
        author.sync!!.syncNow()

        val share = assertIs<SharePublicOutcome.Ok>(author.shared.shareItemPublicly(SHARED_KIND_CONTAINER, containerId))
        assertIs<ConnectSharedOutcome.Connected>(receiver.shared.connectSharedLink(share.shareUrl))

        val entry = receiver.shared.sharedWithMeFlow.first().entries.single()
        assertEquals("Conteneur Bleu", entry.container?.name)
        assertEquals(ContainerColor.Blue, entry.container?.color)
        assertEquals("Sous-dossier", entry.folders.single().folder.name)
        assertEquals("Note Dossier", entry.folders.single().notes.single().title)
        assertEquals("Note Directe", entry.directNotes.single().title)
    }

    @Test
    fun connectsStandalonePublicDriveFileWithoutManifest(): Unit = runBlocking {
        val drive = FakeDrive()
        val receiver = receiverDevice(drive)

        val plainFile = drive.addRawFile("shared.txt", "# Recette Secrète\nFarine et eau".encodeToByteArray())
        drive.grantAnyoneReader(plainFile.id)

        val connected = assertIs<ConnectSharedOutcome.Connected>(
            receiver.shared.connectSharedLink(drivePublicShareUrl(plainFile.id))
        )
        assertEquals("Recette Secrète", connected.title)
        val entry = receiver.shared.sharedWithMeFlow.first().entries.single()
        assertEquals("# Recette Secrète\nFarine et eau", entry.directNotes.single().content)
    }

    @Test
    fun encryptedContainersAndTheirContentsAreRefusedForPublicSharing(): Unit = runBlocking {
        val drive = FakeDrive()
        val author = authorDevice(drive)

        val space = author.repo.ensureDefaultSpace("Personnel")
        val encId = author.db.containerDao().insertLast(
            ContainerEntity(name = "Coffre", isEncrypted = true, spaceId = space.id)
        )
        val zero = kotlin.time.Instant.fromEpochMilliseconds(0)
        val folderId = author.db.folderDao().insertLast(
            FolderEntity(
                name = "",
                containerId = encId,
                spaceId = space.id,
                creationInstant = zero,
                updatedInstant = zero,
                sealedHead = byteArrayOf(1),
            )
        )
        val noteId = author.db.noteDao().upsert(
            NoteEntity(
                folderId = folderId,
                title = "",
                content = "",
                creationInstant = zero,
                updatedInstant = zero,
                sealedHead = byteArrayOf(1),
                sealedBody = byteArrayOf(2),
            )
        )

        assertEquals(SharePublicOutcome.EncryptedNotSupported, author.shared.shareItemPublicly(SHARED_KIND_CONTAINER, encId))
        assertEquals(SharePublicOutcome.EncryptedNotSupported, author.shared.shareItemPublicly(SHARED_KIND_FOLDER, folderId))
        assertEquals(SharePublicOutcome.EncryptedNotSupported, author.shared.shareItemPublicly(SHARED_KIND_NOTE, noteId))
    }

    private fun signedInCollaboratorDevice(drive: FakeDrive, email: String = "bob@example.com"): Device {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val db = inMemoryNoteeDatabase()
        val storage = InMemoryFileStorageManager()
        val repo = newRepo(db, scope)
        val auth = FakeDriveAuth(startAccount = DriveAccount.SignedIn(email))
        val client = DriveClient(driveHttpClient(drive.engine()), auth)
        val shared = SharedDriveService(
            auth = auth,
            drive = client,
            database = db,
            noteRepository = repo,
            scope = scope,
            storage = storage,
        )
        return Device(db, storage, repo, auth, client, null, shared, scope).also { toClose += it }
    }

    @Test
    fun collaborativeReadWriteAsyncMirrorSyncsAndAutoMergesTransparently(): Unit = runBlocking {
        val drive = FakeDrive()
        val author = authorDevice(drive)
        val bob = signedInCollaboratorDevice(drive)

        val space = author.repo.ensureDefaultSpace("Personnel")
        val folderId = author.repo.createFolder(FolderEntity(name = "Collab", spaceId = space.id))
        val noteId = author.db.noteDao().upsert(
            NoteEntity(
                folderId = folderId,
                title = "Plan",
                content = "Ligne 1\nLigne 2\nLigne 3\nLigne 4",
            )
        )
        author.sync!!.syncNow()

        // 1. Author shares in read_write mode
        val share = assertIs<SharePublicOutcome.Ok>(
            author.shared.shareItemPublicly(SHARED_KIND_NOTE, noteId, accessMode = SHARED_MODE_READ_WRITE)
        )
        assertEquals(SHARED_MODE_READ_WRITE, share.accessMode)

        // 2. Bob connects and receives editable note + contributor return link
        val conn = assertIs<ConnectSharedOutcome.Connected>(bob.shared.connectSharedLink(share.shareUrl))
        assertEquals(SHARED_MODE_READ_WRITE, conn.accessMode)
        val contribUrl = assertNotNull(conn.contributorShareUrl)
        val bobNote = bob.shared.sharedWithMeFlow.first().entries.single().directNotes.single()

        waitUntil {
            bobNote.id !in bob.shared.readOnlyNoteIdsFlow.first() &&
                !bob.repo.noteEditorSession.readOnlyNoteIds().contains(bobNote.id)
        }

        // Bob opens and edits the shared note (allowed because read_write + signed in) + attaches a file
        bob.repo.openNoteAcrossSpaces(bobNote.id)
        val bobPic = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee.png"
        val bobPicBytes = byteArrayOf(9, 8, 7, 6)
        bob.storage.saveFileNamed(bobPic, bobPicBytes)
        val buf = bob.repo.noteEditorSession.editorStateFlow.value.bufferId
        bob.repo.noteEditorSession.edit(buf) {
            it.copy(text = "Ligne 1\nLigne 2\nLigne 3\nLigne 4 (Bob)\n![p]($bobPic)")
        }
        bob.repo.noteEditorSession.flush()

        // Bob syncs -> updates Bob's contribution manifest on Bob's Drive
        assertTrue(bob.shared.syncSharedLink(conn.linkId))

        // Concurrently on Author (before pulling Bob), Author edits a non-overlapping line (Ligne 1)
        val nowA = System.currentTimeMillis()
        author.db.noteDao().updateContentNote(noteId, "Ligne 1 (Alice)\nLigne 2\nLigne 3\nLigne 4", nowA)
        author.sync.syncNow()

        // 3. Author registers Bob's collaborator return link -> pulls Bob's edit + attachment and auto-merges cleanly!
        val out = author.shared.sharedOutFlow.first().single()
        val addRes = assertIs<AddCollaboratorOutcome.Ok>(author.shared.addCollaboratorLink(out, contribUrl))
        assertEquals("bob@example.com", addRes.email)

        val mergedOnAuthor = author.db.noteDao().getNoteById(noteId).first()!!.content
        assertEquals("Ligne 1 (Alice)\nLigne 2\nLigne 3\nLigne 4 (Bob)\n![p]($bobPic)", mergedOnAuthor)
        assertContentEquals(bobPicBytes, author.storage.readFile("${author.storage.getStoragePath()}/$bobPic"))

        // 4. Bob syncs again and converges to the exact same auto-merged text (with zero conflict markers!)
        assertTrue(bob.shared.syncSharedLink(conn.linkId))
        val bobAfter = bob.db.noteDao().getNoteById(bobNote.id).first()!!.content
        assertEquals(mergedOnAuthor, bobAfter)
        assertEquals(mergedOnAuthor, bob.repo.noteEditorSession.editorStateFlow.value.textFieldValue.text)

        // 5. Switching share back to read_only turns Bob's copy read-only again
        val downgraded = assertIs<SharePublicOutcome.Ok>(
            author.shared.setPublicShareMode(author.shared.sharedOutFlow.first().single(), SHARED_MODE_READ_ONLY)
        )
        assertEquals(SHARED_MODE_READ_ONLY, downgraded.accessMode)
        assertTrue(bob.shared.syncSharedLink(conn.linkId))
        waitUntil {
            bobNote.id in bob.shared.readOnlyNoteIdsFlow.first() &&
                bob.repo.noteEditorSession.readOnlyNoteIds().contains(bobNote.id)
        }
    }

    @Test
    fun unauthorizedOrWrongTargetContributionIsRejected(): Unit = runBlocking {
        val drive = FakeDrive()
        val author = authorDevice(drive)
        val bob = signedInCollaboratorDevice(drive)

        val space = author.repo.ensureDefaultSpace("Personnel")
        val fId = author.repo.createFolder(FolderEntity(name = "Pub", spaceId = space.id))
        val sharedNoteId = author.db.noteDao().upsert(NoteEntity(folderId = fId, title = "Pub", content = "A"))
        val secretNoteId = author.db.noteDao().upsert(NoteEntity(folderId = fId, title = "Secret", content = "B"))
        author.sync!!.syncNow()

        val share1 = assertIs<SharePublicOutcome.Ok>(
            author.shared.shareItemPublicly(SHARED_KIND_NOTE, sharedNoteId, SHARED_MODE_READ_WRITE)
        )
        val share2 = assertIs<SharePublicOutcome.Ok>(
            author.shared.shareItemPublicly(SHARED_KIND_NOTE, secretNoteId, SHARED_MODE_READ_WRITE)
        )
        val conn2 = assertIs<ConnectSharedOutcome.Connected>(bob.shared.connectSharedLink(share2.shareUrl))
        val contrib2Url = assertNotNull(conn2.contributorShareUrl)

        // Linking share2's contribution manifest into share1 is refused with WrongTarget
        val out1 = author.shared.sharedOutFlow.first().first { it.manifestFileId == share1.manifestFileId }
        assertEquals(AddCollaboratorOutcome.WrongTarget, author.shared.addCollaboratorLink(out1, contrib2Url))

        // Revoking a collaborator stops subsequent updates from being pulled
        val conn1 = assertIs<ConnectSharedOutcome.Connected>(bob.shared.connectSharedLink(share1.shareUrl))
        val contrib1Url = assertNotNull(conn1.contributorShareUrl)
        assertIs<AddCollaboratorOutcome.Ok>(author.shared.addCollaboratorLink(out1, contrib1Url))

        val bobNote1 = bob.shared.sharedWithMeFlow.first().entries.first { it.link.id == conn1.linkId }.directNotes.single()
        bob.db.noteDao().updateContentNote(bobNote1.id, "Edited by Bob", System.currentTimeMillis() + 10_000)
        val collabId = parseDriveFileId(contrib1Url)!!
        author.shared.removeCollaboratorLink(author.shared.sharedOutFlow.first().first { it.manifestFileId == share1.manifestFileId }, collabId)
        assertTrue(bob.shared.syncSharedLink(conn1.linkId))
        author.shared.refreshAllSharedOutManifests()
        assertEquals("A", author.db.noteDao().getNoteById(sharedNoteId).first()!!.content)
    }

    @Test
    fun flushForExitWaitsForInFlightSharedSync(): Unit = runBlocking {
        val drive = FakeDrive()
        val author = authorDevice(drive)
        val receiver = receiverDevice(drive)

        val space = author.repo.ensureDefaultSpace("Personnel")
        val fId = author.repo.createFolder(FolderEntity(name = "Pub", spaceId = space.id))
        val noteId = author.db.noteDao().upsert(NoteEntity(folderId = fId, title = "Pub", content = "V1"))
        author.sync!!.syncNow()

        val share = assertIs<SharePublicOutcome.Ok>(author.shared.shareItemPublicly(SHARED_KIND_NOTE, noteId))
        val conn = assertIs<ConnectSharedOutcome.Connected>(receiver.shared.connectSharedLink(share.shareUrl))

        author.db.noteDao().updateContentNote(noteId, "V2", System.currentTimeMillis() + 5_000)
        author.sync.syncNow()
        author.shared.refreshAllSharedOutManifests()

        val syncStarted = CompletableDeferred<Unit>()
        val releaseSync = CompletableDeferred<Unit>()
        drive.beforeAnswer = { method, path ->
            if (method == "GET" && path == "/uc") {
                syncStarted.complete(Unit)
                releaseSync.await()
            }
        }

        val syncJob = receiver.scope.launch { receiver.shared.syncSharedLink(conn.linkId) }
        withTimeout(2_000) { syncStarted.await() }

        val exitDone = CompletableDeferred<Unit>()
        val flushJob = receiver.scope.launch {
            receiver.shared.flushForExit()
            exitDone.complete(Unit)
        }
        delay(100)
        assertFalse(exitDone.isCompleted, "flushForExit must wait for in-flight shared link sync")

        releaseSync.complete(Unit)
        withTimeout(3_000) {
            exitDone.await()
            syncJob.join()
            flushJob.join()
        }
        assertEquals("V2", receiver.shared.sharedWithMeFlow.first().entries.single().directNotes.single().content)
    }

    @Test
    fun flushForExitPublishesDirtyReadWriteContributionAndSkipsWhenAlreadyPublished(): Unit = runBlocking {
        val drive = FakeDrive()
        val author = authorDevice(drive)
        val bob = signedInCollaboratorDevice(drive)

        val space = author.repo.ensureDefaultSpace("Personnel")
        val fId = author.repo.createFolder(FolderEntity(name = "Collab", spaceId = space.id))
        val noteId = author.db.noteDao().upsert(NoteEntity(folderId = fId, title = "Plan", content = "Base"))
        author.sync!!.syncNow()

        val share = assertIs<SharePublicOutcome.Ok>(
            author.shared.shareItemPublicly(SHARED_KIND_NOTE, noteId, accessMode = SHARED_MODE_READ_WRITE)
        )
        val conn = assertIs<ConnectSharedOutcome.Connected>(bob.shared.connectSharedLink(share.shareUrl))
        val contribUrl = assertNotNull(conn.contributorShareUrl)
        val out = author.shared.sharedOutFlow.first().single()
        assertIs<AddCollaboratorOutcome.Ok>(author.shared.addCollaboratorLink(out, contribUrl))

        val bobNote = bob.shared.sharedWithMeFlow.first().entries.single().directNotes.single()
        bob.repo.openNoteAcrossSpaces(bobNote.id)
        val buf = bob.repo.noteEditorSession.editorStateFlow.value.bufferId
        bob.repo.noteEditorSession.edit(buf) { it.copy(text = "Base\nEdited just before Cmd+Q") }

        // Do NOT wait for the 4s debounce or call syncSharedLink: flushForExit() must publish immediately
        bob.shared.flushForExit()

        author.shared.refreshAllSharedOutManifests()
        assertEquals("Base\nEdited just before Cmd+Q", author.db.noteDao().getNoteById(noteId).first()!!.content)

        // Calling flushForExit() a second time with no further edits must perform zero Drive requests
        drive.requests.clear()
        bob.shared.flushForExit()
        assertTrue(drive.requests.isEmpty(), "expected no extra Drive requests when already published, got ${drive.requests}")
    }

    @Test
    fun failedInitialConnectRollsBackMaterializedFolderAndLeavesZeroOrphans(): Unit = runBlocking {
        val drive = FakeDrive()
        val author = authorDevice(drive)
        val receiver = receiverDevice(drive)

        val space = author.repo.ensureDefaultSpace("Personnel")
        val fId = author.repo.createFolder(FolderEntity(name = "PubDir", spaceId = space.id))
        author.db.noteDao().upsert(NoteEntity(folderId = fId, title = "ChildNote", content = "secret body"))
        author.sync!!.syncNow()

        val share = assertIs<SharePublicOutcome.Ok>(author.shared.shareItemPublicly(SHARED_KIND_FOLDER, fId))

        // First GET /uc fetches the manifest JSON; fail the second GET /uc (child note download) via offline.
        var ucCalls = 0
        drive.beforeAnswer = { method, path ->
            if (method == "GET" && path == "/uc") {
                ucCalls++
                if (ucCalls >= 2) {
                    throw java.io.IOException("network dropped mid-connect")
                }
            }
        }

        val outcome = receiver.shared.connectSharedLink(share.shareUrl)
        assertEquals(ConnectSharedOutcome.Offline, outcome)
        assertTrue(receiver.db.sharedDriveDao().allSharedLinks().isEmpty(), "Failed connect must roll back SharedLink row")
        assertTrue(receiver.db.driveDao().allNotes().isEmpty(), "Failed connect must roll back materialized notes")
        assertTrue(receiver.db.folderDao().getAllFoldersFlow().first().isEmpty(), "Failed connect must roll back materialized folder")
    }

    @Test
    fun universalShareCreatesPublicFolderWithGoogleDocsAndReadableAttachmentsAndUpdatesCleanly(): Unit = runBlocking {
        val drive = FakeDrive()
        val author = authorDevice(drive)

        val space = author.repo.ensureDefaultSpace("Personnel")
        val fId = author.repo.createFolder(FolderEntity(name = "Administratif", spaceId = space.id))
        val storedPic = "11111111-2222-3333-4444-555555555555.png"
        val picBytes = byteArrayOf(1, 2, 3, 4, 5)
        val picPath = "${author.storage.getStoragePath()}/$storedPic"
        author.storage.saveFileNamed(storedPic, picBytes)
        author.db.documentFileDao().upsert(
            DocumentFileEntity(
                filePath = picPath,
                fileName = "facture_plombier.png",
                fileExtension = "png",
                fileSize = picBytes.size.toLong(),
            )
        )
        val noteId = author.db.noteDao().upsert(
            NoteEntity(
                folderId = fId,
                title = "Dégât des eaux",
                content = "Constat à envoyer\n![Facture]($storedPic)\n",
            )
        )
        author.sync!!.syncNow()

        val share = assertIs<SharePublicOutcome.Ok>(
            author.shared.shareItemPublicly(SHARED_KIND_NOTE, noteId, accessMode = SHARED_MODE_UNIVERSAL)
        )
        assertEquals(drivePublicFolderUrl(share.manifestFileId), share.shareUrl)
        assertTrue(drive.isPubliclyReadable(share.manifestFileId))

        val exportFolder = drive.files[share.manifestFileId]!!
        assertTrue(exportFolder.isFolder)
        val children = drive.childrenOf(exportFolder)
        val doc = children.single { it.appProperties[DRIVE_KIND] == DRIVE_KIND_PUBLIC_EXPORT_DOC }
        assertEquals(GOOGLE_DOC_MIME_TYPE, doc.mimeType)
        assertEquals("Dégât des eaux", doc.name)
        assertTrue("Constat à envoyer" in doc.content)
        assertTrue("facture_plombier.png" in doc.content)
        assertFalse(storedPic in doc.content)

        val att = children.single { it.appProperties[DRIVE_KIND] == DRIVE_KIND_PUBLIC_EXPORT_ATTACHMENT }
        assertEquals("facture_plombier.png", att.name)
        assertContentEquals(picBytes, att.bytes)

        // Updating note content refreshes the existing Google Doc inside the same folder URL
        author.db.noteDao().updateContentNote(noteId, "Constat mis à jour\n![Facture]($storedPic)\n", System.currentTimeMillis())
        author.shared.refreshAllSharedOutManifests()
        val updatedDoc = drive.childrenOf(exportFolder).single { it.appProperties[DRIVE_KIND] == DRIVE_KIND_PUBLIC_EXPORT_DOC }
        assertEquals(doc.id, updatedDoc.id)
        assertTrue("Constat mis à jour" in updatedDoc.content)

        // Switching from universal folder to Noteelus read-only removes old folder and creates .ntls manifest
        val out = author.shared.sharedOutFlow.first().single()
        val switched = assertIs<SharePublicOutcome.Ok>(
            author.shared.setPublicShareMode(out, SHARED_MODE_READ_ONLY)
        )
        assertEquals(noteelusShareUrl(switched.manifestFileId), switched.shareUrl)
        assertFalse(drive.isPubliclyReadable(exportFolder.id))
        val ntlsFile = drive.files[switched.manifestFileId]!!
        assertTrue(ntlsFile.name.endsWith(".ntls"))
        assertTrue(ntlsFile.content.startsWith("NTLS1:"))
        assertEquals("Dégât des eaux", tryParseShareManifest(ntlsFile.content)?.title)

        // Stopping sharing revokes the Noteelus manifest
        author.shared.stopPublicSharing(SHARED_KIND_NOTE, noteId)
        assertFalse(drive.isPubliclyReadable(ntlsFile.id))
    }

    @Test
    fun secondDeviceDiscoversUniversalAndManifestSharesFromDriveAndPropagatesStopAndModeSwitch(): Unit = runBlocking {
        val drive = FakeDrive()
        val mac = authorDevice(drive)
        val android = authorDevice(drive)

        val space = mac.repo.ensureDefaultSpace("Personnel")
        val cId = mac.repo.createContainer("Administratif")
        val note1Id = mac.db.noteDao().upsert(
            NoteEntity(folderId = null, containerId = cId, title = "Dégats des eaux", content = "Constat")
        )
        val note2Id = mac.db.noteDao().upsert(
            NoteEntity(folderId = null, containerId = cId, title = "Carte d'identité", content = "Pièces")
        )
        val note1Uuid = mac.db.noteDao().getNoteById(note1Id).first()!!.uuid
        val note2Uuid = mac.db.noteDao().getNoteById(note2Id).first()!!.uuid
        mac.sync!!.syncNow()

        val share1 = assertIs<SharePublicOutcome.Ok>(
            mac.shared.shareItemPublicly(SHARED_KIND_NOTE, note1Id, accessMode = SHARED_MODE_UNIVERSAL)
        )
        val share2 = assertIs<SharePublicOutcome.Ok>(
            mac.shared.shareItemPublicly(SHARED_KIND_NOTE, note2Id, accessMode = SHARED_MODE_READ_ONLY)
        )
        // Simulate legacy universal folders created before "itemKind" was written to appProperties
        drive.files[share1.manifestFileId]!!.appProperties.remove("itemKind")

        // Android syncs notes from Drive (its local sharedOut table starts empty)
        android.sync!!.syncNow()
        assertTrue(android.shared.sharedOutFlow.first().isEmpty())

        // Reconciling via refreshAllSharedOutManifests discovers both outgoing shares without re-uploading docs
        val docBefore = drive.childrenOf(drive.files[share1.manifestFileId]!!)
            .single { it.appProperties[DRIVE_KIND] == DRIVE_KIND_PUBLIC_EXPORT_DOC }
        val versionBefore = docBefore.version
        android.shared.refreshAllSharedOutManifests()

        val discovered = android.shared.sharedOutFlow.first().associateBy { it.itemKind to it.itemUuid }
        assertEquals(2, discovered.size)

        val out1 = assertNotNull(discovered[SHARED_KIND_NOTE to note1Uuid])
        assertEquals(SHARED_MODE_UNIVERSAL, out1.accessMode)
        assertEquals(share1.manifestFileId, out1.manifestFileId)
        assertEquals(share1.shareUrl, out1.shareUrl)
        assertEquals(versionBefore, docBefore.version, "Discovery should not redundantly rewrite existing Google Doc")

        val out2 = assertNotNull(discovered[SHARED_KIND_NOTE to note2Uuid])
        assertEquals(SHARED_MODE_READ_ONLY, out2.accessMode)
        assertEquals(share2.manifestFileId, out2.manifestFileId)
        assertEquals(share2.shareUrl, out2.shareUrl)

        // Mode switch on Mac (READ_ONLY -> READ_WRITE) propagates to Android
        val macOut2 = mac.shared.sharedOutFlow.first().single { it.itemUuid == note2Uuid }
        assertIs<SharePublicOutcome.Ok>(mac.shared.setPublicShareMode(macOut2, SHARED_MODE_READ_WRITE))
        android.shared.refreshAllSharedOutManifests()
        assertEquals(
            SHARED_MODE_READ_WRITE,
            android.shared.sharedOutFlow.first().single { it.itemUuid == note2Uuid }.accessMode,
        )

        // Stopping share on Mac removes it on Android without resurrecting the deleted Drive folder
        mac.shared.stopPublicSharing(SHARED_KIND_NOTE, note1Id)
        android.shared.refreshAllSharedOutManifests()
        val afterStop = android.shared.sharedOutFlow.first()
        assertEquals(listOf(note2Uuid), afterStop.map { it.itemUuid })
        val exportsRoot = drive.files.values.first {
            it.appProperties[DRIVE_KIND] == com.melanoxy.noteelus.core.drive.DRIVE_KIND_PUBLIC_EXPORT_ROOT && !drive.isTrashed(it)
        }
        assertTrue(
            drive.childrenOf(exportsRoot).none { !drive.isTrashed(it) && it.appProperties[com.melanoxy.noteelus.core.drive.DRIVE_UUID] == note1Uuid },
            "Android must not resurrect a universal share stopped on Mac",
        )
    }

    @Test
    fun reconcileKeepsLocalSharedOutIntactWhenOfflineAndReusesExistingUniversalFolder(): Unit = runBlocking {
        val drive = FakeDrive()
        val mac = authorDevice(drive)
        val android = authorDevice(drive)

        val space = mac.repo.ensureDefaultSpace("Personnel")
        val fId = mac.repo.createFolder(FolderEntity(name = "Admin", spaceId = space.id))
        val noteId = mac.db.noteDao().upsert(NoteEntity(folderId = fId, title = "Identité", content = "Scan"))
        val noteUuid = mac.db.noteDao().getNoteById(noteId).first()!!.uuid
        mac.sync!!.syncNow()

        val share = assertIs<SharePublicOutcome.Ok>(
            mac.shared.shareItemPublicly(SHARED_KIND_NOTE, noteId, accessMode = SHARED_MODE_UNIVERSAL)
        )
        android.sync!!.syncNow()

        // Even if Android clicks Share before reconcile ran, it reuses the existing Drive folder (no duplicate)
        val androidNoteId = android.db.driveDao().allNotes().single { it.uuid == noteUuid }.id
        val reused = assertIs<SharePublicOutcome.Ok>(
            android.shared.shareItemPublicly(SHARED_KIND_NOTE, androidNoteId, accessMode = SHARED_MODE_UNIVERSAL)
        )
        assertEquals(share.manifestFileId, reused.manifestFileId)

        // When offline, reconciling must NOT drop existing local sharedOut entries
        drive.beforeAnswer = { _, _ -> throw java.io.IOException("offline") }
        android.shared.refreshAllSharedOutManifests()
        val stillPresent = android.shared.sharedOutFlow.first()
        assertEquals(1, stillPresent.size)
        assertEquals(noteUuid, stillPresent.single().itemUuid)
    }
}
