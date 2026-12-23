package com.melanoxy.noteelus.data.notes.vault

import com.melanoxy.noteelus.core.common.isAStoredName
import com.melanoxy.noteelus.core.common.uuidPartOf
import com.melanoxy.noteelus.core.database.entities.drive.DriveConflictEntity
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.core.database.model.RowsPaste
import com.melanoxy.noteelus.core.database.model.PastedRow
import com.melanoxy.noteelus.testing.core.FolderFileStorageManager
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.core.platform.NoteSnapshotReason
import com.melanoxy.noteelus.core.platform.NoteVersionHistoryStore
import com.melanoxy.noteelus.core.platform.storageFileName
import com.melanoxy.noteelus.data.notes.repository.documentFileRepository.DocumentFileRepositoryImp
import com.melanoxy.noteelus.testing.data.VaultFixture
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

// A file added again is never found across the border (docs/design/note-files.md): a plain note
// and a note of an encrypted container never share a file, and a file added to a plain note says
// nothing of what the sealed side holds. Inside one open container, its own sealed files are looked
// at with its key. Then the clean-ups: the launch's for the plain files, the unlock's for a
// container's, each only over what it can read. The rule of §3 after each
class NoteFilesBorderTest {

    private val app = VaultFixture()
    private val storage = FolderFileStorageManager(app.folder)
    private val documentFiles = DocumentFileRepositoryImp(app.database.documentFileDao())
    private val noteFiles = NoteFiles(storage, app.database, documentFiles, app.vault, session = { app.session })

    @AfterTest
    fun close() = app.close()

    private fun marked(marker: String, size: Int = 4_000): ByteArray =
        (marker + "-" + "x".repeat(size)).encodeToByteArray().copyOf(size)

    // Through the session, as the editor writes a line: the file, then its line, then the save
    private suspend fun add(noteId: Long, name: String, bytes: ByteArray): String {
        app.session.openNote(noteId)
        val open = app.session.editorStateFlow.value
        val stored = noteFiles.batch(noteId, null, open.textFieldValue.text).store(name, name.substringAfterLast('.', ""), bytes).storedName
        app.session.edit(open.bufferId) { it.copy(text = it.text + "\n![${name.substringBeforeLast('.')}]($stored)\n") }
        app.session.flush()
        return stored
    }

    private fun plainFiles(): Set<String> = app.folder.listFiles().orEmpty().filter { it.isFile && isAStoredName(it.name) }.map { it.name }.toSet()

    private suspend fun uuidOf(containerId: Long) = checkNotNull(app.database.sealedDao().container(containerId)).uuid

    private suspend fun sealedFiles(containerId: Long): Set<String> = app.files.sealedFileUuids(uuidOf(containerId))

    private suspend fun openContainer(name: String): Pair<Long, Long> {
        val container = app.container(name)
        app.encrypt(container)
        val note = app.note(NotePlace.Container(container), "Secret", "texte")
        app.vault.filesDone(uuidOf(container))
        return container to note
    }

    private suspend fun aNewRun() = NoteFiles(storage, app.database, documentFiles, app.vault, session = { app.session })

    @Test
    fun aFileOfAPlainNoteAddedToASealedNoteIsSealedApartAndItsBytesStayOnThePlainSideAlone() = runBlocking {
        val plain = app.container("Travail")
        val a = app.note(NotePlace.Container(plain), "A", "texte")
        val (container, s) = openContainer("Coffre")
        val bytes = marked("MARQUEUR-UN")

        val x = add(a, "photo.png", bytes)
        val u = add(s, "photo.png", bytes)

        assertNotEquals(uuidPartOf(x), uuidPartOf(u))
        assertEquals(setOf(checkNotNull(uuidPartOf(u))), sealedFiles(container))
        assertEquals(listOf(x), app.filesHolding("MARQUEUR-UN"))
        assertEquals(emptyList(), app.rowsBreakingTheRule())

        app.vault.lock(container)
        assertEquals(emptySet(), aNewRun().cleanUpAtLaunch())
        assertEquals(setOf(x), plainFiles())
        assertEquals(setOf(checkNotNull(uuidPartOf(u))), sealedFiles(container))
    }

    // Whether the sealed side holds the bytes or not, a plain note's file comes the same way: a new
    // copy and its row, as for a file never seen. Open or locked
    @Test
    fun aFileOfASealedNoteAddedToAPlainNoteIsANewPlainCopyAndSaysNothing() = runBlocking {
        val plain = app.container("Travail")
        val a = app.note(NotePlace.Container(plain), "A", "texte")
        val b = app.note(NotePlace.Container(plain), "B", "texte")
        val (container, s) = openContainer("Coffre")
        val bytes = marked("MARQUEUR-DEUX")
        val u = add(s, "photo.png", bytes)

        val x = add(a, "photo.png", bytes)
        assertNotEquals(uuidPartOf(u), uuidPartOf(x))
        assertEquals(1, documentFiles.getAllDocumentFilesFlow().first().size)

        app.vault.lock(container)
        val other = marked("MARQUEUR-TROIS")
        val y = add(b, "autre.png", other)
        assertEquals(2, documentFiles.getAllDocumentFilesFlow().first().size)
        assertEquals(setOf(x, y), plainFiles())
        assertEquals(emptyList(), app.rowsBreakingTheRule())
    }

    @Test
    fun twoEncryptedContainersNeverShareAFile() = runBlocking {
        val (first, s1) = openContainer("Coffre")
        val (second, s2) = openContainer("Second")
        val bytes = marked("MARQUEUR-QUATRE")

        val u1 = add(s1, "photo.png", bytes)
        val u2 = add(s2, "photo.png", bytes)

        assertNotEquals(uuidPartOf(u1), uuidPartOf(u2))
        assertEquals(setOf(checkNotNull(uuidPartOf(u1))), sealedFiles(first))
        assertEquals(setOf(checkNotNull(uuidPartOf(u2))), sealedFiles(second))
        assertEquals(emptyList(), app.filesHolding("MARQUEUR-QUATRE"))
        assertEquals(emptySet(), plainFiles())
        assertEquals(emptyList(), app.rowsBreakingTheRule())
    }

    // Inside one open container: its own sealed files, opened with its key in memory and compared
    @Test
    fun insideOneContainerTheSameBytesAreOneSealedFile() = runBlocking {
        val (container, s) = openContainer("Coffre")
        val t = app.note(NotePlace.Container(container), "Autre", "texte")
        val bytes = marked("MARQUEUR-CINQ", size = 150_000)
        val sameSize = bytes.copyOf().also { it[it.lastIndex] = 'y'.code.toByte() }

        val u = add(s, "photo.png", bytes)
        assertEquals(u, add(t, "photo.png", bytes))
        // Another name: the same file, the line keeping the extension it came with
        assertEquals("${uuidPartOf(u)}.jpg", add(t, "image.jpg", bytes))
        val v = add(t, "photo.png", sameSize)
        assertNotEquals(uuidPartOf(u), uuidPartOf(v))

        assertEquals(setOf(uuidPartOf(u), uuidPartOf(v)), sealedFiles(container))
        assertContentEquals(bytes, app.vault.openPicture(app.files.shownPath(uuidOf(container), u)))
        assertContentEquals(sameSize, app.vault.openPicture(app.files.shownPath(uuidOf(container), v)))
        assertEquals(emptyList(), app.filesHolding("MARQUEUR-CINQ"))
        assertEquals(emptyList(), app.rowsBreakingTheRule())
    }

    // The size a sealed file has, which the search reads before it opens anything
    @Test
    fun theSizeOfASealedFileIsKnownFromItsBytesAlone() = runBlocking {
        val (container, s) = openContainer("Coffre")
        for (size in listOf(0, 1, 65_535, 65_536, 65_537, 200_000)) {
            val name = checkNotNull(app.vault.sealNewFile(s, "f.bin", ByteArray(size) { 7 }))
            val path = app.files.sealedFileOf(uuidOf(container), checkNotNull(uuidPartOf(name)))
            assertEquals(sealedSizeOf(size.toLong()), app.files.size(path), "$size bytes")
        }
    }

    // A plain copy that only an encrypted container's sealed note names, its files' job not done:
    // never taken by a plain note, and kept by the launch until the container has its own copy
    @Test
    fun aPlainCopyAContainerWaitsForIsNeitherTakenNorDeleted() = runBlocking {
        val plain = app.container("Travail")
        val a = app.note(NotePlace.Container(plain), "A", "texte")
        val container = app.container("Coffre")
        app.encrypt(container)
        val uuid = uuidOf(container)
        app.vault.filesDone(uuid)
        val bytes = marked("MARQUEUR-SIX")
        val x = storageFileName("photo.png")
        File(app.folder, x).writeBytes(bytes)
        app.vault.stopFiles(uuid)
        // A line pasted into a sealed note: its container now waits for that file
        app.note(NotePlace.Container(container), "Secret", "![photo]($x)")
        app.vault.stopFiles(uuid)
        assertTrue(app.files.filesAreLeft(uuid))

        val y = add(a, "photo.png", bytes)
        assertNotEquals(x, y)
        assertEquals(emptySet(), aNewRun().cleanUpAtLaunch())
        assertEquals(setOf(x, y), plainFiles())
        assertEquals(emptyList(), app.rowsBreakingTheRule())
    }

    // The unlock's clean-up: a sealed file no note of the container names goes, the Corbeille's
    // keep theirs; locked, nothing of it is touched, by the launch either
    @Test
    fun aContainersFilesAreCleanedAtItsUnlockOnlyAndTheCorbeillesStay() = runBlocking {
        val (container, s1) = openContainer("Coffre")
        val s2 = app.note(NotePlace.Container(container), "Deux", "texte")
        val s3 = app.note(NotePlace.Container(container), "Trois", "texte")
        val u1 = add(s1, "un.png", marked("UN"))
        val u2 = add(s2, "deux.png", marked("DEUX"))
        val u3 = add(s3, "trois.png", marked("TROIS"))
        // The line of u2 taken out, s3 to the Corbeille
        app.session.openNote(s2)
        app.session.edit(app.session.editorStateFlow.value.bufferId) { it.copy(text = "texte") }
        app.session.flush()
        app.repository.deleteNote(s3)
        app.session.openNote(s1)

        app.vault.lock(container)
        val all = setOf(u1, u2, u3).map { checkNotNull(uuidPartOf(it)) }.toSet()
        assertEquals(all, sealedFiles(container))
        assertEquals(emptySet(), aNewRun().cleanUpAtLaunch())
        assertEquals(all, sealedFiles(container))

        app.unlock(container)
        assertEquals(all - checkNotNull(uuidPartOf(u2)), sealedFiles(container))
        assertEquals(setOf(uuidPartOf(u2)), app.files.goneUuidsOf(uuidOf(container)))
        assertEquals(emptyList(), app.rowsBreakingTheRule())
    }

    // Both sides of a Drive conflict keep their files until it is settled
    @Test
    fun aFileOnlyAConflictNamesStays() = runBlocking {
        val plain = app.container("Travail")
        val a = app.note(NotePlace.Container(plain), "A", "texte")
        val x = add(a, "photo.png", marked("SEPT"))
        app.session.edit(app.session.editorStateFlow.value.bufferId) { it.copy(text = "texte") }
        app.session.flush()
        app.database.driveDao().upsertConflict(
            DriveConflictEntity(
                noteUuid = checkNotNull(app.row(a)).uuid, localTitle = "A", localText = "texte", localDeleted = false, localMillis = 1,
                driveFileId = "f", driveRevision = "r", driveTitle = "A", driveText = "texte\n![photo]($x)", driveFolderUuid = "d",
                driveDeleted = false, driveMillis = 1,
            )
        )
        app.session.openNote(app.note(NotePlace.Container(plain), "B", "rien"))

        assertEquals(emptySet(), aNewRun().cleanUpAtLaunch())
        app.database.driveDao().deleteConflict(checkNotNull(app.row(a)).uuid)
        assertEquals(setOf(x), aNewRun().cleanUpAtLaunch())
        assertEquals(emptySet(), plainFiles())
    }

    @Test
    fun movingClearNoteToEncryptedContainerMigratesPosterAndDeletesLocalLeftovers() = runBlocking {
        val plain = app.container("Travail")
        val a = app.note(NotePlace.Container(plain), "Video", "texte")
        val (container, _) = openContainer("Coffre")
        val containerUuid = uuidOf(container)
        val noteUuid = checkNotNull(app.row(a)).uuid

        val videoName = add(a, "clip.mp4", marked("VIDEO-BYTES", size = 10_000))
        val videoUuid = checkNotNull(uuidPartOf(videoName))
        val posterBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 4)
        storage.savePosterFile(videoName, posterBytes, posterMillis = 1234L)
        storage.saveTempFile(videoName, byteArrayOf(9, 8, 7))
        val history = NoteVersionHistoryStore(storage)
        history.recordSnapshot(noteUuid, "Video", "ancien", 100L, 200L, NoteSnapshotReason.DRIVE_PULL)
        app.session.openNote(app.note(NotePlace.Container(plain), "Autre", "rien"))

        assertTrue(File(storage.posterPathOf(videoName)).exists())
        assertTrue(storage.tempFileExists(videoName))
        assertTrue(app.files.exists(app.files.noteSnapshotsFile(noteUuid)))

        val outcome = ContainerBorder(app.vault).paste(
            RowsPaste(listOf(PastedRow.Note(a)), isCut = true, notePlace = NotePlace.Container(container), folderLevel = null),
            copySuffix = "(copie)",
            now = kotlin.time.Instant.fromEpochMilliseconds(300L),
        )
        assertEquals(PasteOutcome.Pasted, outcome)

        assertFalse(File(app.folder, videoName).exists())
        assertTrue(app.files.exists(app.files.sealedFileOf(containerUuid, videoUuid)))
        assertTrue(app.files.exists(app.files.sealedPosterOf(containerUuid, videoUuid)))
        assertFalse(File(storage.posterPathOf(videoName)).exists())
        assertFalse(storage.tempFileExists(videoName))
        assertFalse(app.files.exists(app.files.noteSnapshotsFile(noteUuid)))
    }
}
