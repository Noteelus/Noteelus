package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_FILE
import com.melanoxy.noteelus.core.drive.DRIVE_STORED_NAME
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.CONTAINER_PASSWORD
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.containerNamed
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.lock
import com.melanoxy.noteelus.testing.data.newSealedNote
import com.melanoxy.noteelus.testing.data.noteIdOf
import com.melanoxy.noteelus.testing.data.ofKind
import com.melanoxy.noteelus.testing.data.passesOut
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.data.notes.services.goneFileNames
import com.melanoxy.noteelus.core.common.uuidPartOf
import com.melanoxy.noteelus.testing.data.type
import com.melanoxy.noteelus.testing.data.unlock
import com.melanoxy.noteelus.testing.data.vaultHere
import kotlinx.coroutines.runBlocking
import okio.IOException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The hostile review of the files of the notes, with Google Drive (docs/design/note-files.md,
// « What the review changed »): a file deleted here goes to Drive's own Corbeille, never for good,
// and a device that still wants it takes it back from there; nothing goes while a doubt is left
class NoteFilesReviewDriveTest {

    private val drive = FakeDrive()
    private val devices = mutableListOf<SyncDevice>()
    private fun device() = SyncDevice(drive).also { devices += it }
    private val a = device()
    private val b = device()

    @AfterTest
    fun close() = devices.forEach { it.close() }

    private val picture = "5d3a1c22-8e4b-4f0a-9c6d-7b2e1f3a4c5d.png"
    private val pictureBytes = ByteArray(3000) { (it * 11).toByte() }

    private fun liveCopies(name: String) = drive.attachmentFiles().count { it.appProperties[DRIVE_STORED_NAME] == name && !drive.isTrashed(it) }
    private fun trashedCopies(name: String) = drive.attachmentFiles().count { it.appProperties[DRIVE_STORED_NAME] == name && drive.isTrashed(it) }
    private fun liveSealedFiles() = drive.ofKind(DRIVE_KIND_SEALED_FILE).count { !drive.isTrashed(it) }

    // The next launch of a device, as the app makes it
    private suspend fun SyncDevice.launch(): Set<String> = NoteFiles(storage, database, null, vault, session = { session }).cleanUpAtLaunch()

    // A pass of the files cut at one request: before Drive looks at it, or once Drive did it and
    // before its answer
    private suspend fun SyncDevice.filesPassCutAt(answerLost: Boolean, isIt: (method: String, path: String) -> Boolean) {
        var cut = false
        drive.beforeAnswer = { method, path ->
            if (!cut && isIt(method, path)) {
                cut = true
                if (!answerLost) throw IOException("cut")
                drive.loseAnswers = true
                drive.requestsBeforeCut = 0
            }
        }
        sync.syncFilesNow()
        drive.beforeAnswer = null
        drive.offline = false
        drive.requestsBeforeCut = null
        drive.loseAnswers = false
        assertTrue(cut, "the pass never made that request")
    }

    // A sealed note come from Drive into a container locked here may name a plain file this device
    // holds, and that the other device never held (a line pasted there before its file came down):
    // nothing but the key can tell. The launch keeps the plain files until the container is unlocked,
    // whose files' job seals what its notes name
    @Test
    fun aSealedNoteComeFromDriveKeepsThePlainFilesWhileItsContainerIsLocked() = runBlocking {
        b.file(picture, pictureBytes)
        val plain = b.note(b.folder("Photos"), "Voyage", "![Le tram]($picture)")
        val box = b.container("Coffre")
        b.noteIn(box, "Secret", "texte")
        b.encrypt(box)
        b.syncedWithFiles()
        a.synced() // the notes only: the picture never came down on A

        val boxOnA = a.containerNamed("Coffre")
        a.unlock(boxOnA.id)
        a.type(a.database.sealedDao().notesOfContainer(boxOnA.id).single().id, "texte\n![Le tram]($picture)")
        a.synced()

        b.edit(plain, "sans photo")
        b.lock(box)
        b.syncedWithFiles()
        assertEquals(emptySet(), b.launch())
        assertContentEquals(pictureBytes, b.fileOrNull(picture))
        b.syncedWithFiles()
        assertEquals(1, liveCopies(picture))
        assertEquals(0, trashedCopies(picture))
    }

    // What the builder left as the one way to lose a file: a device that names it in a note not
    // synced yet and never downloaded it, while the last device that held it deletes it. The file
    // goes to Drive's Corbeille, where the device that wants it finds it and takes it back
    @Test
    fun aDeviceThatNamesItWithoutHoldingItTakesItBackFromDrivesCorbeille() = runBlocking {
        a.file(picture, pictureBytes)
        val note = a.note(a.folder("Photos"), "Voyage", "Lisbonne\n\n![Le tram]($picture)")
        a.syncedWithFiles()
        b.synced() // the notes only: its pass of the files has not run
        b.note(b.folders().single().id, "Souvenir", "![Encore]($picture)")

        a.edit(note, "Lisbonne, sans photo")
        a.synced()
        assertEquals(setOf(picture), a.launch())
        a.syncedWithFiles()
        assertEquals(0, liveCopies(picture))
        assertEquals(1, trashedCopies(picture))
        assertTrue(drive.requests.none { it.startsWith("DELETE") }, "nothing is deleted for good")

        b.syncedWithFiles()
        assertEquals(1, liveCopies(picture))
        assertEquals(0, trashedCopies(picture))
        assertContentEquals(pictureBytes, b.fileOrNull(picture))
        // And A, whose note names it again once B's has come
        a.syncedWithFiles()
        assertContentEquals(pictureBytes, a.fileOrNull(picture))
    }

    // A cut before Drive took the file to its Corbeille, or once it did and before its answer: the
    // list written before the deletion is still there, and the next pass finishes
    @Test
    fun aCutBeforeOrAfterDriveTookItIsFinishedByTheNextPass() = runBlocking {
        for (answerLost in listOf(false, true)) {
            val name = if (answerLost) picture else "6e4b2d33-9f5c-4a1b-8d7e-8c3f2a4b5d6e.png"
            a.file(name, pictureBytes)
            val note = a.note(a.folder("Photos $answerLost"), "Voyage $answerLost", "![Le tram]($name)")
            a.syncedWithFiles()
            a.edit(note, "sans photo")
            a.synced()
            assertEquals(setOf(name), a.launch())

            a.filesPassCutAt(answerLost) { method, _ -> method == "PATCH" }
            assertEquals(setOf(name), a.storage.goneFileNames(), "the list is kept until the pass is whole")
            assertEquals(if (answerLost) 0 else 1, liveCopies(name))
            a.syncedWithFiles()
            assertEquals(0, liveCopies(name))
            assertEquals(1, trashedCopies(name))
            assertEquals(emptySet(), a.storage.goneFileNames())
        }
    }

    // While a crossing of the border made elsewhere waits on a device, that device takes no plain
    // copy out of « Pièces jointes » (the crossing on Drive): the names it deleted wait with it
    @Test
    fun whileACrossingWaitsHereNothingGoesFromPiecesJointes() = runBlocking {
        val box = a.container("Coffre")
        val work = a.container("Travail")
        val secret = a.noteIn(box, "Secret", "texte")
        a.file(picture, pictureBytes)
        val withPicture = a.noteIn(work, "Voyage", "![Le tram]($picture)")
        a.encrypt(box)
        a.syncedWithFiles()
        b.syncedWithFiles()
        val secretUuid = a.database.sealedDao().notesOfContainer(box).single().uuid

        // B changes the sealed note and locks; A moves it out: on B the crossing waits for the key
        val boxOnB = b.containerNamed("Coffre")
        b.unlock(boxOnB.id)
        b.type(b.noteIdOf(secretUuid), "changé sur B")
        b.lock(boxOnB.id)
        assertEquals(PasteOutcome.Pasted, a.repository.pasteNote(secret, NotePlace.Container(work), isCut = true, copySuffix = "(copie)", exits = a.vaultHere().passesOut(CONTAINER_PASSWORD)))
        a.edit(withPicture, "sans photo")
        a.synced()

        b.synced()
        assertEquals(setOf(picture), b.launch())
        b.syncedWithFiles()
        assertEquals(1, liveCopies(picture))
        assertEquals(setOf(picture), b.storage.goneFileNames())

        // The key given, the crossing is taken, and the file goes
        b.unlock(boxOnB.id)
        b.syncedWithFiles()
        b.syncedWithFiles()
        assertEquals(0, liveCopies(picture))
        assertEquals(emptySet(), b.storage.goneFileNames())
    }

    // A sealed file the unlock's clean-up deleted here leaves Drive only while its container is open
    // here, once no note of it names it still: locked, a note come since could name it, and only
    // the key can tell. It goes to Drive's Corbeille, never for good
    @Test
    fun aSealedFileLeavesDriveOnlyWhileItsContainerIsOpenAndStillNamesItNowhere() = runBlocking<Unit> {
        val box = a.container("Coffre")
        val noteId = a.noteIn(box, "Secret", "texte")
        a.encrypt(box)
        val uuid = checkNotNull(a.database.sealedDao().container(box)).uuid
        a.vaultHere().filesDone(uuid)
        val stored = checkNotNull(a.vaultHere().sealNewFile(noteId, "photo.png", pictureBytes))
        val fileUuid = checkNotNull(uuidPartOf(stored))
        a.type(noteId, "texte\n![photo]($stored)")
        a.syncedWithFiles()
        assertEquals(1, liveSealedFiles())

        a.type(noteId, "texte")
        a.lock(box)
        a.unlock(box)
        assertEquals(emptySet(), checkNotNull(a.sealedFiles).sealedFileUuids(uuid))
        a.lock(box)
        a.syncedWithFiles()
        assertEquals(1, liveSealedFiles(), "locked, nothing of it leaves Drive")
        assertEquals(setOf(fileUuid), checkNotNull(a.sealedFiles).goneUuidsOf(uuid))
        assertEquals(emptySet(), checkNotNull(a.sealedFiles).sealedFileUuids(uuid), "and it does not come down again")

        // Open, and a note names it again (Drive's side of a conflict kept, a line pasted back): it
        // stays on Drive and comes down again
        a.unlock(box)
        a.type(noteId, "texte\n![photo]($stored)")
        a.syncedWithFiles()
        assertEquals(1, liveSealedFiles())
        assertEquals(emptySet(), checkNotNull(a.sealedFiles).goneUuidsOf(uuid))
        a.syncedWithFiles()
        assertEquals(setOf(fileUuid), checkNotNull(a.sealedFiles).sealedFileUuids(uuid))

        // Named by nothing, open: to Drive's Corbeille
        a.type(noteId, "texte")
        a.lock(box)
        a.unlock(box)
        a.syncedWithFiles()
        assertEquals(0, liveSealedFiles())
        assertEquals(1, drive.ofKind(DRIVE_KIND_SEALED_FILE).size)
        assertTrue(drive.requests.none { it.startsWith("DELETE") && "files" in it && drive.ofKind(DRIVE_KIND_SEALED_FILE).isEmpty() })
        assertEquals(emptySet(), checkNotNull(a.sealedFiles).goneNotToldOf(uuid))
        assertNull(a.fileOrNull(stored))
    }

    // A device whose copy of the container is locked cannot judge: it sends its own copy up again.
    // The first neither takes it down again nor takes it out of Drive a second time (no file goes
    // back and forth at each unlock): that device's own unlock does it
    @Test
    fun aLockedDeviceSendsItUpAgainOnceAndTheFirstNeverTakesItDownAgain() = runBlocking<Unit> {
        val box = a.container("Coffre")
        val noteId = a.noteIn(box, "Secret", "texte")
        a.encrypt(box)
        val uuid = checkNotNull(a.database.sealedDao().container(box)).uuid
        a.vaultHere().filesDone(uuid)
        val stored = checkNotNull(a.vaultHere().sealNewFile(noteId, "photo.png", pictureBytes))
        val fileUuid = checkNotNull(uuidPartOf(stored))
        a.type(noteId, "texte\n![photo]($stored)")
        a.syncedWithFiles()
        b.syncedWithFiles()
        assertEquals(setOf(fileUuid), checkNotNull(b.sealedFiles).sealedFileUuids(uuid))

        a.type(noteId, "texte")
        a.lock(box)
        a.unlock(box)
        a.syncedWithFiles()
        assertEquals(0, liveSealedFiles())
        b.syncedWithFiles()
        assertEquals(1, liveSealedFiles(), "the locked device sent its copy up again")
        val uploads = drive.ofKind(DRIVE_KIND_SEALED_FILE).size

        repeat(2) { a.syncedWithFiles() }
        a.lock(box)
        a.unlock(box)
        a.syncedWithFiles()
        b.syncedWithFiles()
        assertEquals(1, liveSealedFiles())
        assertEquals(uploads, drive.ofKind(DRIVE_KIND_SEALED_FILE).size, "nothing went up a second time")
        assertEquals(emptySet(), checkNotNull(a.sealedFiles).sealedFileUuids(uuid))

        b.unlock(b.containerNamed("Coffre").id)
        assertEquals(emptySet(), checkNotNull(b.sealedFiles).sealedFileUuids(uuid))
        b.syncedWithFiles()
        assertEquals(0, liveSealedFiles())
        a.syncedWithFiles()
        assertEquals(0, liveSealedFiles())
    }

    // A container encrypted on a device that never had one of its files (its notes were there, the
    // file had not come down): the device that holds the plain file takes the sealed notes, locked,
    // and no plain note names the file any more. It is the only copy: it stays, here and on Drive
    @Test
    fun anEncryptionMadeElsewhereKeepsThePlainFilesItsNotesNameHere() = runBlocking {
        val box = b.container("Coffre")
        b.file(picture, pictureBytes)
        b.noteIn(box, "Voyage", "![Le tram]($picture)")
        b.syncedWithFiles()
        a.synced() // the notes only
        a.encrypt(a.containerNamed("Coffre").id)
        a.synced()

        b.syncedWithFiles()
        assertTrue(b.containerNamed("Coffre").isEncrypted, "the encryption was taken here")
        assertEquals(emptySet(), b.launch())
        assertContentEquals(pictureBytes, b.fileOrNull(picture))
        b.syncedWithFiles()
        assertEquals(1, liveCopies(picture))
        assertEquals(0, trashedCopies(picture))
    }

    // Only the pass of the files that follows a sync of the notes takes a file out of Drive: one the
    // pane asks for, with the notes as they were, takes nothing
    @Test
    fun aPassThatDoesNotFollowASyncOfTheNotesTakesNothingOutOfDrive() = runBlocking {
        a.file(picture, pictureBytes)
        val note = a.note(a.folder("Photos"), "Voyage", "![Le tram]($picture)")
        a.syncedWithFiles()
        a.edit(note, "sans photo")
        a.syncedWithFiles()
        assertEquals(setOf(picture), a.launch())

        a.sync.syncFilesNow()
        assertEquals(1, liveCopies(picture))
        assertEquals(setOf(picture), a.storage.goneFileNames())
        a.syncedWithFiles()
        assertEquals(0, liveCopies(picture))
        assertEquals(1, trashedCopies(picture))
    }

    // The same for a NEW sealed note made on the other device, which names a plain file of this one
    @Test
    fun aNewSealedNoteComeFromDriveKeepsThePlainFilesToo() = runBlocking {
        b.file(picture, pictureBytes)
        val plain = b.note(b.folder("Photos"), "Voyage", "![Le tram]($picture)")
        val box = b.container("Coffre")
        b.noteIn(box, "Secret", "texte")
        b.encrypt(box)
        b.syncedWithFiles()
        a.synced() // the notes only
        val boxOnA = a.containerNamed("Coffre")
        a.unlock(boxOnA.id)
        a.newSealedNote(boxOnA.id, "Nouveau", "![Le tram]($picture)")
        a.synced()

        b.edit(plain, "sans photo")
        b.lock(box)
        b.syncedWithFiles()
        assertEquals(2, b.database.sealedDao().notesOfContainer(box).size, "the new sealed note came")
        assertEquals(emptySet(), b.launch())
        assertContentEquals(pictureBytes, b.fileOrNull(picture))
    }

    // And for a plain note moved into an encrypted container on a device that never had its file:
    // the crossing is taken here, the note is sealed, and its plain file is the only copy
    @Test
    fun aCrossingIntoAnEncryptedContainerMadeElsewhereKeepsThePlainFilesToo() = runBlocking {
        val work = b.container("Travail")
        b.file(picture, pictureBytes)
        b.noteIn(work, "Voyage", "![Le tram]($picture)")
        val box = b.container("Coffre")
        b.noteIn(box, "Secret", "texte")
        b.encrypt(box)
        b.lock(box)
        b.syncedWithFiles()
        a.synced() // the notes only
        val boxOnA = a.containerNamed("Coffre")
        a.unlock(boxOnA.id)
        val voyageOnA = a.database.sealedDao().notesOfContainer(a.containerNamed("Travail").id).single()
        assertEquals(PasteOutcome.Pasted, a.repository.pasteNote(voyageOnA.id, NotePlace.Container(boxOnA.id), isCut = true, copySuffix = "(copie)", exits = a.vaultHere().passesOut(CONTAINER_PASSWORD)))
        a.synced()
        a.synced()

        b.syncedWithFiles()
        b.syncedWithFiles()
        assertEquals(2, b.database.sealedDao().notesOfContainer(box).count { it.sealedHead != null }, "the crossing was taken here")
        assertEquals(emptySet(), b.launch())
        assertContentEquals(pictureBytes, b.fileOrNull(picture))
        b.syncedWithFiles()
        assertEquals(1, liveCopies(picture))
    }
}
