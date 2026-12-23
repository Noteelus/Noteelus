package com.melanoxy.noteelus.data.notes.vault

import com.melanoxy.noteelus.core.common.uuidPartOf
import com.melanoxy.noteelus.core.database.entities.documentFile.DocumentFileEntity
import com.melanoxy.noteelus.core.database.entities.drive.DriveConflictEntity
import com.melanoxy.noteelus.core.database.entities.drive.FolderSyncEntity
import com.melanoxy.noteelus.core.database.entities.drive.NoteSyncEntity
import com.melanoxy.noteelus.core.database.entities.sealed.SealedConflictEntity
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.data.notes.services.apiAnswersFileName
import com.melanoxy.noteelus.testing.data.PASSWORD
import com.melanoxy.noteelus.testing.data.VaultFixture
import kotlinx.coroutines.flow.first
import com.melanoxy.noteelus.data.notes.repository.noteRepository.ContainerLockedException
import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection
import androidx.room3.withReadTransaction
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// « Chiffrer ce conteneur… » and « Retirer le chiffrement… » over a real data folder: nothing of
// what the container held is left readable anywhere in it, the database's journal and free pages
// included, and removing the encryption gives the very rows back (encrypted-containers.md, §3, §5)
class EncryptionTest {

    private val app = VaultFixture()
    private val marker = "ZQX-marqueur-7781"

    @AfterTest
    fun theRuleHoldsAndTheFolderGoes() = runBlocking<Unit> {
        try {
            assertEquals(emptyList(), app.rowsBreakingTheRule())
        } finally {
            app.close()
        }
    }

    // A file of the data folder, as the editor stores one, its original name, extension and legend
    // registered beside it
    private suspend fun attachment(originalName: String, bytes: ByteArray): String {
        val storedName = com.melanoxy.noteelus.core.platform.storageFileName(originalName)
        File(app.folder, storedName).writeBytes(bytes)
        app.database.documentFileDao().upsert(
            DocumentFileEntity(filePath = File(app.folder, storedName).path, fileName = originalName, fileExtension = "txt", fileSize = bytes.size.toLong(), fileDescription = "légende $marker")
        )
        return storedName
    }

    @Test
    fun aMarkerInTitlesNamesTextsAndFilesIsFoundNowhereInTheDataFolderAfterTheEncryption() = runBlocking<Unit> {
        val containerId = app.container("Coffre")
        val folderId = app.folder("Dossier $marker", containerId)
        val trashedFolder = app.folder("Jeté $marker", containerId)
        val stored = attachment("$marker.txt", "contenu $marker ".repeat(10_000).encodeToByteArray())
        val noteId = app.note(NotePlace.Folder(folderId), "Titre $marker", "Le texte $marker\n![pièce]($stored)\n", isFavorite = true)
        val direct = app.note(NotePlace.Container(containerId), "Directe $marker", "texte $marker")
        app.note(NotePlace.Folder(trashedFolder), "Dans la corbeille $marker", "texte $marker")
        app.repository.deleteFolder(trashedFolder)
        // Text edited many times, so that old pages of the file once held it
        app.session.openNote(noteId)
        repeat(30) { i ->
            val bufferId = app.session.editorStateFlow.value.bufferId
            app.session.edit(bufferId) { it.copy(text = it.text + " $marker$i") }
            app.session.flush()
        }
        // What Drive and the api answers kept of it in clear
        app.database.driveDao().upsertNoteSyncRow(NoteSyncEntity(checkNotNull(app.row(direct)).uuid, "file-1", "r1", "Directe $marker", "texte $marker", "c", false))
        app.database.driveDao().upsertFolderSyncRow(FolderSyncEntity(checkNotNull(app.database.sealedDao().folder(folderId)).uuid, "file-2", "Dossier $marker", false))
        File(app.folder, apiAnswersFileName(noteId)).writeText("{\"x\":{\"at\":1,\"json\":\"$marker\"}}")
        app.checkpoint()
        assertTrue(app.filesHolding(marker).isNotEmpty(), "the test would find the marker")

        app.encrypt(containerId)
        app.vault.filesDone(checkNotNull(app.database.sealedDao().container(containerId)).uuid)
        // Typed after the encryption too
        val bufferId = app.session.editorStateFlow.value.bufferId
        app.session.edit(bufferId) { it.copy(text = it.text + " encore $marker") }
        app.session.flush()
        app.checkpoint()

        assertEquals(emptyList(), app.filesHolding(marker))
        // The old Drive files are remembered by their ids alone, for lot K5 to delete them for good
        val sealedSync = app.database.sealedDao().sealedSyncRows(checkNotNull(app.database.sealedDao().container(containerId)).uuid)
        assertEquals(setOf("file-1", "file-2"), sealedSync.mapNotNull { it.fileId }.toSet())
        assertTrue(sealedSync.all { it.isOldPlainFile })
        assertEquals(emptyList(), app.database.driveDao().noteSyncRows())
        // And it all still opens
        assertTrue(app.repository.getNoteById(noteId).first()!!.content.contains("encore $marker"))
        assertEquals("Titre $marker", app.repository.getNoteById(noteId).first()?.title)
        assertNotNull(app.vault.openPicture(app.files.shownPath(checkNotNull(app.database.sealedDao().container(containerId)).uuid, stored)))
    }

    @Test
    fun encryptingThenRemovingTheEncryptionGivesTheSameRowsByteForByte() = runBlocking<Unit> {
        val containerId = app.container()
        val folderId = app.folder("Dossier é", containerId)
        val stored = attachment("photo.txt", ByteArray(200_000) { (it * 31).toByte() })
        app.note(NotePlace.Folder(folderId), "Une", "texte un\n![p]($stored)\n", isFavorite = true)
        app.note(NotePlace.Container(containerId), "Deux", "texte deux 🙂")
        val trashed = app.note(NotePlace.Folder(folderId), "Trois", "texte trois")
        app.repository.deleteNote(trashed)
        val before = rowsOf(containerId)
        val fileBefore = File(app.folder, stored).readBytes()

        app.encrypt(containerId)
        val uuid = checkNotNull(app.database.sealedDao().container(containerId)).uuid
        app.vault.filesDone(uuid)
        assertFalse(File(app.folder, stored).exists(), "the plain copy goes once the sealed one is whole")
        assertNotEquals(before, rowsOf(containerId))
        app.vault.lock(containerId)

        assertEquals(VaultAnswer.Done, app.vault.removeEncryption(containerId, PASSWORD.toCharArray()))
        assertEquals(before, rowsOf(containerId))
        assertContentEquals(fileBefore, File(app.folder, stored).readBytes())
        assertFalse(File(app.folder, "sealed/$uuid").exists())
        assertNull(app.database.sealedDao().keyFile(uuid))
        assertFalse(checkNotNull(app.database.sealedDao().container(containerId)).isEncrypted)
    }

    @Test
    fun aWrongPasswordRemovesNothingAndADamagedRowStopsTheWholeRemoval() = runBlocking<Unit> {
        val containerId = app.container()
        val noteId = app.note(NotePlace.Container(containerId), "Une", "texte")
        val other = app.note(NotePlace.Container(containerId), "Deux", "texte")
        app.encrypt(containerId)
        assertIs<VaultAnswer.Wrong>(app.vault.removeEncryption(containerId, "faux".toCharArray()))
        assertTrue(checkNotNull(app.database.sealedDao().container(containerId)).isEncrypted)

        app.database.sealedDao().writeSealedText(other, checkNotNull(app.row(other)?.sealedHead), byteArrayOf(1, 2, 3))
        app.nowMillis = System.currentTimeMillis() + 60_000
        assertEquals(VaultAnswer.RowsDamaged, app.vault.removeEncryption(containerId, PASSWORD.toCharArray()))
        assertTrue(checkNotNull(app.database.sealedDao().container(containerId)).isEncrypted)
        assertEquals("texte", app.repository.getNoteById(noteId).first()?.content)
    }

    @Test
    fun aContainerWithADriveConflictIsNotEncrypted() = runBlocking<Unit> {
        val containerId = app.container()
        val noteId = app.note(NotePlace.Container(containerId), "Une", "texte")
        val uuid = checkNotNull(app.row(noteId)).uuid
        app.database.driveDao().upsertConflict(
            DriveConflictEntity(uuid, "Une", "texte", false, 0, "f", "r", "Une", "autre", "c", false, 0)
        )
        val refused = assertIs<Encryption.Refused>(app.vault.encrypt(containerId, PASSWORD.toCharArray()))
        assertEquals(VaultAnswer.ConflictsFirst, refused.answer)
        assertFalse(checkNotNull(app.database.sealedDao().container(containerId)).isEncrypted)
        assertEquals("texte", app.row(noteId)?.content)
    }

    @Test
    fun aFileANoteOfAPlainContainerStillNamesKeepsItsPlainCopy() = runBlocking<Unit> {
        val containerId = app.container()
        val plainFolder = app.folder("Clair", null)
        val stored = attachment("partagé.txt", "partagé".encodeToByteArray())
        app.note(NotePlace.Container(containerId), "Chiffrée", "![p]($stored)")
        app.note(NotePlace.Folder(plainFolder), "Copie claire", "![p]($stored)")
        app.encrypt(containerId)
        val uuid = checkNotNull(app.database.sealedDao().container(containerId)).uuid
        app.vault.filesDone(uuid)
        assertTrue(File(app.folder, stored).exists(), "a plain note still shows it")
        assertTrue(app.files.exists(checkNotNull(app.files.sealedFile(uuid, stored))))
    }

    @Test
    fun theOpenNoteHoldsThePlainCopyBackUnlessItReadsItsSealedOne() = runBlocking<Unit> {
        val containerId = app.container()
        val plainFolder = app.folder("Clair", null)
        val stored = attachment("photo.txt", "photo".encodeToByteArray())
        val sealedNote = app.note(NotePlace.Container(containerId), "Chiffrée", "![p]($stored)")
        val plainNote = app.note(NotePlace.Folder(plainFolder), "Claire", "rien")
        app.session.openNote(sealedNote)
        app.encrypt(containerId)
        val uuid = checkNotNull(app.database.sealedDao().container(containerId)).uuid
        app.vault.filesDone(uuid)
        assertTrue(app.files.exists(checkNotNull(app.files.sealedFile(uuid, stored))))
        assertFalse(File(app.folder, stored).exists(), "the open note reads the sealed copy")

        // A file with no sealed copy, typed in the open sealed note and not saved yet
        val unsealed = attachment("autre.txt", "autre".encodeToByteArray())
        app.session.edit(app.session.editorStateFlow.value.bufferId) { it.copy(text = it.text + "\n![p]($unsealed)") }
        assertFalse(app.vault.plainCopyMayGo(unsealed), "its only copy")

        // The sealed file named by a plain note, not saved yet
        app.session.openNote(plainNote)
        app.session.edit(app.session.editorStateFlow.value.bufferId) { it.copy(text = "![p]($stored)") }
        assertFalse(app.vault.plainCopyMayGo(stored), "a plain note cannot read the sealed copy")
    }

    @Test
    fun aFileAddedToASealedNoteIsSealedAtOnceAndOpensIntoTheOpenFolderUntilTheLock() = runBlocking<Unit> {
        val containerId = app.container()
        val noteId = app.note(NotePlace.Container(containerId), "Une", "texte")
        app.encrypt(containerId)
        val uuid = checkNotNull(app.database.sealedDao().container(containerId)).uuid
        val content = "le son $marker".encodeToByteArray()
        val stored = checkNotNull(app.vault.sealNewFile(noteId, "chanson $marker.mp3", content))
        assertTrue(stored.endsWith(".mp3"))
        assertEquals(emptyList(), app.filesHolding(marker))

        val shown = checkNotNull(app.vault.shownPathOf(uuid, stored))
        assertContentEquals(content, app.vault.openPicture(shown))
        val opened = checkNotNull(app.vault.openedCopyOf(shown))
        assertContentEquals(content, File(opened).readBytes())
        app.vault.lock(containerId)
        assertFalse(File(opened).exists(), "the opened copy goes at the lock")
        assertNull(app.vault.openPicture(shown), "nothing opens while locked")
        assertNull(app.vault.openedCopyOf(shown))
    }

    // While the encryption is being removed no file is sealed into the container: one would be
    // missed by the removal, whose key goes with it. The removal waits here for the session's
    // order, which a write holds
    @Test
    fun noFileIsSealedIntoAContainerWhoseEncryptionIsBeingRemoved() = runBlocking<Unit> {
        val containerId = app.container()
        val noteId = app.note(NotePlace.Container(containerId), "Une", "texte")
        app.encrypt(containerId)
        val held = kotlinx.coroutines.CompletableDeferred<Unit>()
        val holding = app.scope.launch { app.session.afterSavingTheOpenNote { held.await() } }
        val removal = app.scope.async { app.vault.removeEncryption(containerId, PASSWORD.toCharArray()) }
        var refused = false
        repeat(100) {
            if (!refused) {
                refused = runCatching { app.vault.sealNewFile(noteId, "a.txt", ByteArray(3)) }.exceptionOrNull() is ContainerLockedException
                if (!refused) kotlinx.coroutines.delay(20)
            }
        }
        assertTrue(refused, "a file was sealed during the removal")
        held.complete(Unit)
        holding.join()
        assertEquals(VaultAnswer.Done, removal.await())
        assertEquals("texte", app.row(noteId)?.content)
    }

    @Test
    fun aDraftSaysNothingOfANoteOfAPlainContainer() = runBlocking<Unit> {
        val plain = app.folder("Clair", null)
        val noteId = app.note(NotePlace.Folder(plain), "Claire", "texte")
        assertNull(app.vault.sealNewFile(noteId, "a.txt", ByteArray(3)))
    }

    private suspend fun rowsOf(containerId: Long): List<String> {
        val folders = app.database.sealedDao().foldersOfContainer(containerId)
        val notes = app.database.sealedDao().notesOfContainer(containerId)
        return folders.map { "folder ${it.id} ${it.uuid} ${it.name} ${it.creationInstant} ${it.updatedInstant} ${it.deletedAt} ${it.position} ${it.containerId} ${it.sealedHead?.size}" } +
            notes.map {
                "note ${it.id} ${it.uuid} ${it.title} ${it.content} ${it.creationInstant} ${it.updatedInstant} ${it.deletedAt} ${it.position} " +
                    "${it.isFavorite} ${it.folderId} ${it.containerId} ${it.sealedHead?.size} ${it.sealedBody?.size}"
            }
    }

    private fun assertNotEquals(a: Any, b: Any) = kotlin.test.assertNotEquals(a, b)

    // The encryption removed while one of its notes is open, a key typed just before and another
    // just after: the editor keeps the note, and both keys are in its row, in clear now
    @Test
    fun theNoteOpenWhileTheEncryptionIsRemovedKeepsWhatIsTypedBeforeAndAfter() = runBlocking<Unit> {
        val containerId = app.container()
        val noteId = app.note(NotePlace.Container(containerId), "Une", "texte")
        app.encrypt(containerId)
        app.session.openNote(noteId)
        app.session.edit(app.session.editorStateFlow.value.bufferId) { it.copy(text = it.text + " avant") }

        assertEquals(VaultAnswer.Done, app.vault.removeEncryption(containerId, PASSWORD.toCharArray()))
        assertEquals(noteId, app.session.editorStateFlow.value.noteId)
        assertEquals("texte avant", app.row(noteId)?.content)
        app.session.edit(app.session.editorStateFlow.value.bufferId) { it.copy(text = it.text + " après") }
        app.session.flush()
        assertEquals("texte avant après", app.row(noteId)?.content)
        assertNull(app.row(noteId)?.sealedHead)
        assertEquals("Une", app.row(noteId)?.title)
    }

    // secure_delete is on by itself in this SQLite, and set again on every connection: what the
    // encryption relies on is its own check, on the very connection that seals. A connection that
    // does not zero what it frees seals nothing
    @Test
    fun theEncryptionRefusesAConnectionThatDoesNotZeroWhatItFrees() = runBlocking<Unit> {
        val containerId = app.container()
        val noteId = app.note(NotePlace.Container(containerId), "Titre", "texte")
        app.database.useWriterConnection { connection -> connection.usePrepared("PRAGMA secure_delete = OFF") { it.step() } }

        val failure = runCatching { app.vault.encrypt(containerId, PASSWORD.toCharArray()) }.exceptionOrNull()
        assertTrue(failure is IllegalStateException && "secure_delete" in failure.message.orEmpty(), "encrypted all the same: $failure")
        assertFalse(checkNotNull(app.database.sealedDao().container(containerId)).isEncrypted)
        assertEquals("texte", app.row(noteId)?.content)
        assertNull(app.database.sealedDao().keyFile(checkNotNull(app.database.sealedDao().container(containerId)).uuid))
    }

    // VACUUM really runs: it writes the whole file again, and is the one statement of an encryption
    // that moves the file's schema version (SQLite adds one to it at each VACUUM). The file's free
    // pages cannot tell: this SQLite gives them back at each commit
    @Test
    fun theEncryptionWritesTheDatabasesFileAgainWithVacuum() = runBlocking<Unit> {
        val containerId = app.container()
        app.note(NotePlace.Container(containerId), "Petite", "texte")
        val before = schemaVersion()

        app.encrypt(containerId)
        assertEquals(before + 1, schemaVersion(), "VACUUM did not run")
    }

    private suspend fun schemaVersion(): Long = app.database.useReaderConnection { connection ->
        connection.usePrepared("PRAGMA schema_version") { statement -> if (statement.step()) statement.getLong(0) else -1 }
    }

    // A draft has no row yet: the empty folder of an encrypted container, where the first save
    // will seal the note. A picture pasted into it is sealed at once, never stored in clear first
    @Test
    fun aFileAddedToADraftOfAPlaceOfTheContainerIsSealedAtOnceToo() = runBlocking<Unit> {
        val containerId = app.container()
        val folderId = app.folder("Vide", containerId)
        app.encrypt(containerId)
        val uuid = checkNotNull(app.database.sealedDao().container(containerId)).uuid
        app.session.selectFolder(folderId)
        assertNull(app.session.editorStateFlow.value.noteId)
        val place = checkNotNull(app.session.editorStateFlow.value.place)

        val stored = checkNotNull(app.vault.sealNewFile(null, "photo $marker.png", "image $marker".encodeToByteArray(), draftPlace = place))
        assertEquals(emptyList(), app.filesHolding(marker))
        assertTrue(app.files.exists(checkNotNull(app.files.sealedFile(uuid, stored))))
        // A draft of a plain place, or of none, is not the vault's: the editor stores its file as before
        assertNull(app.vault.sealNewFile(null, "a.png", ByteArray(1), draftPlace = NotePlace.Container(app.container("Clair"))))
        assertNull(app.vault.sealNewFile(null, "a.png", ByteArray(1)))
    }

    // A reader that keeps the journal's checkpoint busy, as a screen's query may: what runs
    // meanwhile cannot clean the database's file
    private suspend fun <T> whileAReaderKeepsTheJournalBusy(block: suspend () -> T): T {
        val reading = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val reader = app.scope.launch {
            app.database.withReadTransaction {
                usePrepared("SELECT COUNT(*) FROM note") { it.step() }
                reading.complete(Unit)
                release.await()
            }
        }
        reading.await()
        try {
            return block()
        } finally {
            release.complete(Unit)
            reader.join()
        }
    }

    // An encryption cut between its transaction and its clean-up (the app killed, or the
    // checkpoint kept busy until it gave up, as here) leaves the old pages, in clear, in the
    // database's file. The next launch cleans them before anything else
    @Test
    fun whatAnEncryptionCouldNotCleanInTheDatabaseGoesAtTheNextLaunch() = runBlocking<Unit> {
        val containerId = app.container()
        val noteId = app.note(NotePlace.Container(containerId), "Titre $marker", "Le texte $marker ".repeat(2_000))
        app.checkpoint()
        whileAReaderKeepsTheJournalBusy { app.encrypt(containerId) }
        assertTrue(app.filesHolding(marker).isNotEmpty(), "the test would find the marker")

        app.vault.cleanUpFiles()
        assertEquals(emptyList(), app.filesHolding(marker))
        assertEquals("Titre $marker", app.repository.getNoteById(noteId).first()?.title)
    }

    // The dialog that asked for the encryption closes while it cleans up: the rows are sealed
    // already, so the rest is done all the same, the api answers kept in clear deleted and the
    // files sealed, and the recovery key is still given
    @Test
    fun anEncryptionWhoseCallerIsCancelledOnceTheRowsAreSealedStillFinishes() = runBlocking<Unit> {
        val containerId = app.container()
        val uuid = checkNotNull(app.database.sealedDao().container(containerId)).uuid
        val stored = attachment("f.txt", "contenu $marker".encodeToByteArray())
        val noteId = app.note(NotePlace.Container(containerId), "Titre", "texte\n![p]($stored)\n")
        File(app.folder, apiAnswersFileName(noteId)).writeText("{\"x\":{\"at\":1,\"json\":\"$marker\"}}")
        val answer = CompletableDeferred<Encryption>()

        whileAReaderKeepsTheJournalBusy {
            val caller = app.scope.launch { answer.complete(app.vault.encrypt(containerId, PASSWORD.toCharArray())) }
            repeat(500) { if (!app.vault.isOpen(uuid)) kotlinx.coroutines.delay(10) }
            assertTrue(app.vault.isOpen(uuid), "the rows were not sealed")
            caller.cancel()
            caller.join()
        }
        app.vault.filesDone(uuid)
        assertFalse(File(app.folder, apiAnswersFileName(noteId)).exists(), "the api answers stayed in clear")
        assertFalse(File(app.folder, stored).exists(), "the file stayed in clear")
        assertTrue(app.files.exists(checkNotNull(app.files.sealedFile(uuid, stored))))
        assertIs<Encryption.Encrypted>(answer.await())
    }

    // The same while the encryption still waits for the session's order: cancelled there, it wiped
    // the key the session was about to seal the rows with. Asked for, it is done whole
    @Test
    fun anEncryptionWhoseCallerIsCancelledWhileItWaitsForTheSessionIsStillDoneWhole() = runBlocking<Unit> {
        val containerId = app.container()
        val noteId = app.note(NotePlace.Container(containerId), "Titre", "texte")
        val holding = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val holder = app.scope.launch {
            app.session.afterSavingTheOpenNote {
                holding.complete(Unit)
                release.await()
            }
        }
        holding.await()
        val answer = CompletableDeferred<Encryption>()
        val caller = app.scope.launch { answer.complete(app.vault.encrypt(containerId, PASSWORD.toCharArray())) }
        kotlinx.coroutines.delay(500)
        caller.cancel()
        release.complete(Unit)
        holder.join()
        caller.join()

        assertTrue(checkNotNull(app.database.sealedDao().container(containerId)).isEncrypted, "the encryption was abandoned")
        assertIs<Encryption.Encrypted>(kotlinx.coroutines.withTimeoutOrNull(5_000) { answer.await() })
        assertEquals("texte", app.repository.getNoteById(noteId).first()?.content)
        app.vault.lock(containerId)
        app.unlock(containerId)
        assertEquals("Titre", app.repository.getNoteById(noteId).first()?.title)
    }

    // The app killed while a removal was opening a file: the start of that file is in the data
    // folder in clear, under a name no note has. The next launch deletes it, and leaves the part
    // of a plain file a download was cut on
    @Test
    fun theStartOfAFileARemovalWasOpeningWhenTheAppWasKilledGoesAtTheNextLaunch() = runBlocking<Unit> {
        val containerId = app.container()
        val stored = attachment("a.txt", "entier $marker".encodeToByteArray())
        app.note(NotePlace.Container(containerId), "Une", "![a]($stored)\n")
        app.encrypt(containerId)
        app.vault.filesDone(checkNotNull(app.database.sealedDao().container(containerId)).uuid)
        val left = File(app.folder, "$stored.part").apply { writeText("ent $marker") }
        // And the api answers of a note, which an encryption killed right after its transaction left
        val noteId = checkNotNull(app.database.sealedDao().notesOfContainer(containerId).single()).id
        val answers = File(app.folder, apiAnswersFileName(noteId)).apply { writeText("{\"x\":{\"at\":1,\"json\":\"$marker\"}}") }
        val download = File(app.folder, "${com.melanoxy.noteelus.core.platform.storageFileName("b.txt")}.part").apply { writeText("un autre fichier") }
        app.vault.lock(containerId)

        app.vault.cleanUpFiles()
        assertFalse(left.exists())
        assertFalse(answers.exists(), "the api answers of a sealed note stayed in clear")
        assertEquals(emptyList(), app.filesHolding(marker))
        assertTrue(download.exists())
    }

    // A removal refused, here by a file that does not open, takes back the plain copies it made:
    // the container is still encrypted, locked maybe, and nothing of it stays in clear beside it
    @Test
    fun aRemovalRefusedLeavesNoFileOfTheContainerInClear() = runBlocking<Unit> {
        val containerId = app.container()
        val whole = attachment("a.txt", "entier $marker".encodeToByteArray())
        val damaged = attachment("b.txt", "abîmé $marker".encodeToByteArray())
        app.note(NotePlace.Container(containerId), "Une", "![a]($whole)\n![b]($damaged)\n")
        app.encrypt(containerId)
        val uuid = checkNotNull(app.database.sealedDao().container(containerId)).uuid
        app.vault.filesDone(uuid)
        val sealedFile = File(checkNotNull(app.files.sealedFile(uuid, damaged)).toString())
        sealedFile.writeBytes(sealedFile.readBytes().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() })
        app.vault.lock(containerId)
        assertEquals(emptyList(), app.filesHolding(marker))

        assertEquals(VaultAnswer.RowsDamaged, app.vault.removeEncryption(containerId, PASSWORD.toCharArray()))
        assertEquals(emptyList(), app.filesHolding(marker))
        assertTrue(checkNotNull(app.database.sealedDao().container(containerId)).isEncrypted)
        assertTrue(app.files.exists(checkNotNull(app.files.sealedFile(uuid, whole))))
    }

    @Test
    fun removeEncryptionRefusesWhenOnlineOnlyAttachmentsMissingOrConflictsExist() = runBlocking<Unit> {
        val containerId = app.container()
        val stored = attachment("online.png", "remote-only-data $marker".encodeToByteArray())
        val noteId = app.note(NotePlace.Container(containerId), "Remote", "![img]($stored)\n")
        app.encrypt(containerId)
        val uuid = checkNotNull(app.database.sealedDao().container(containerId)).uuid
        app.vault.filesDone(uuid)

        // Simulate online-only eviction: delete local sealed .nfile and mark fileUuid as online-only.
        val fileUuid = checkNotNull(uuidPartOf(stored))
        app.files.delete(checkNotNull(app.files.sealedFile(uuid, stored)))
        app.files.markOnlineOnly(uuid, listOf(fileUuid))

        assertEquals(VaultAnswer.FilesNotLocal, app.vault.removeEncryption(containerId, PASSWORD.toCharArray()))
        assertTrue(checkNotNull(app.database.sealedDao().container(containerId)).isEncrypted, "container must remain encrypted")
        assertNotNull(app.database.sealedDao().keyFile(uuid), "container key must NOT be deleted when files are online-only")

        // Also test M2: pending sealed conflict blocks removeEncryption with ConflictsFirst.
        app.files.forgetOnlineOnly(uuid, listOf(fileUuid))
        val noteRow = checkNotNull(app.row(noteId))
        app.database.sealedDao().upsertSealedConflict(
            SealedConflictEntity(
                noteUuid = noteRow.uuid,
                containerUuid = uuid,
                driveFileId = "f1",
                driveRevision = "r1",
                driveSha256 = "sha",
                driveParentUuid = null,
                driveDeleted = false,
                theirHead = checkNotNull(noteRow.sealedHead),
                theirBody = checkNotNull(noteRow.sealedBody),
                theirParentUuid = null,
                theirDeleted = false,
            )
        )
        assertEquals(VaultAnswer.ConflictsFirst, app.vault.removeEncryption(containerId, PASSWORD.toCharArray()))
        assertTrue(checkNotNull(app.database.sealedDao().container(containerId)).isEncrypted)
    }
}
