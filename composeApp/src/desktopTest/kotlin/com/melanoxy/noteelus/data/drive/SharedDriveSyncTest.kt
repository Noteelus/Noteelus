package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_CONTAINER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_FOLDER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.SHARED_WITH_ME_SPACE_UUID
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.PasteOutcome
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.data.services.InMemoryFileStorageManager
import com.melanoxy.noteelus.ui.theme.AppearanceState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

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
}
