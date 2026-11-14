package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.services.NoteFiles
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// A file no note names any more goes from Drive too, once the launch (plain) or the unlock (sealed)
// has deleted it here (docs/design/note-files.md). Another device that names it and holds it sends
// it up again, as any file a note uses and Drive lacks
class NoteFilesDriveTest {

    private val drive = FakeDrive()
    private val devices = mutableListOf<SyncDevice>()
    private fun device() = SyncDevice(drive).also { devices += it }
    private val a = device()
    private val b = device()

    @AfterTest
    fun close() = devices.forEach { it.close() }

    private val picture = "5d3a1c22-8e4b-4f0a-9c6d-7b2e1f3a4c5d.png"
    private val pictureBytes = ByteArray(3000) { (it * 11).toByte() }

    // Out of Drive's own Corbeille, where a file deleted here goes (the review)
    private fun copiesOnDrive(name: String) = drive.attachmentFiles().count { it.appProperties[DRIVE_STORED_NAME] == name && !drive.isTrashed(it) }
    private fun sealedFilesOnDrive() = drive.ofKind(DRIVE_KIND_SEALED_FILE).count { !drive.isTrashed(it) }

    // The next launch of a device, as the app makes it
    private suspend fun SyncDevice.launch(): Set<String> = NoteFiles(storage, database, null, vault, session = { session }).cleanUpAtLaunch()

    @Test
    fun aFileNoNoteNamesGoesAtTheLaunchHereThenFromDriveAndFromTheOtherDeviceAtItsLaunch() = runBlocking {
        a.file(picture, pictureBytes)
        val note = a.note(a.folder("Photos"), "Voyage", "Lisbonne\n\n![Le tram]($picture)")
        a.syncedWithFiles()
        b.syncedWithFiles()
        assertContentEquals(pictureBytes, b.fileOrNull(picture))

        a.edit(note, "Lisbonne, sans photo")
        a.syncedWithFiles()
        // Synced only: the file stays, here and there (Annuler may still bring its line back)
        assertEquals(1, copiesOnDrive(picture))
        assertEquals(setOf(picture), a.launch())
        assertNull(a.fileOrNull(picture))
        a.syncedWithFiles()
        assertEquals(0, copiesOnDrive(picture))
        assertTrue(drive.requests.none { it.startsWith("DELETE") }, "to Drive's Corbeille, never for good")
        assertEquals(1, drive.attachmentFiles().count { drive.isTrashed(it) })

        // B holds it still, named by nothing: it never sends it up again, and its launch deletes it
        b.syncedWithFiles()
        assertEquals(0, copiesOnDrive(picture))
        assertEquals(setOf(picture), b.launch())
        b.syncedWithFiles()
        assertNull(b.fileOrNull(picture))
        assertEquals(0, copiesOnDrive(picture))
    }

    // B names it in a note not synced yet when A deletes it: B sends it up again, A takes it back
    @Test
    fun aDeviceThatStillNamesAndHoldsItSendsItAgainAndNothingIsLost() = runBlocking {
        a.file(picture, pictureBytes)
        val note = a.note(a.folder("Photos"), "Voyage", "Lisbonne\n\n![Le tram]($picture)")
        a.syncedWithFiles()
        b.syncedWithFiles()
        b.note(b.folders().single().id, "Souvenir", "![Encore]($picture)")

        a.edit(note, "Lisbonne, sans photo")
        a.syncedWithFiles()
        assertEquals(setOf(picture), a.launch())
        a.syncedWithFiles()
        assertEquals(0, copiesOnDrive(picture))

        b.syncedWithFiles()
        assertEquals(1, copiesOnDrive(picture))
        a.syncedWithFiles()
        assertEquals("![Encore]($picture)", a.note("Souvenir").content)
        assertContentEquals(pictureBytes, a.fileOrNull(picture))
        // Named again on A: its next launch keeps it
        assertEquals(emptySet(), a.launch())
    }

    // The one way the builder left to lose a file (a device that names it and never downloaded it)
    // is closed: NoteFilesReviewDriveTest.aDeviceThatNamesItWithoutHoldingItTakesItBackFromDrivesCorbeille

    // A sealed file the unlock's clean-up deleted goes from the container's folder on Drive, and does
    // not come down again
    @Test
    fun aSealedFileNoNoteNamesGoesFromDriveAfterTheUnlockAndStaysGone() = runBlocking<Unit> {
        val box = a.container("Coffre")
        val noteId = a.noteIn(box, "Secret", "texte")
        a.encrypt(box)
        val uuid = checkNotNull(a.database.sealedDao().container(box)).uuid
        a.vaultHere().filesDone(uuid)
        val stored = checkNotNull(a.vaultHere().sealNewFile(noteId, "photo.png", pictureBytes))
        a.session.openNote(noteId)
        a.session.edit(a.session.editorStateFlow.value.bufferId) { it.copy(text = "texte\n![photo]($stored)") }
        a.session.flush()
        a.syncedWithFiles()
        assertEquals(1, sealedFilesOnDrive())

        a.session.edit(a.session.editorStateFlow.value.bufferId) { it.copy(text = "texte") }
        a.session.flush()
        a.lock(box)
        a.unlock(box)
        assertEquals(emptySet(), checkNotNull(a.sealedFiles).sealedFileUuids(uuid))
        a.syncedWithFiles()
        assertEquals(0, sealedFilesOnDrive())
        a.syncedWithFiles()
        assertEquals(emptySet(), checkNotNull(a.sealedFiles).sealedFileUuids(uuid))
        // Listed still, as told to Drive: it never comes down again while no note names it (the review)
        assertEquals(emptySet(), checkNotNull(a.sealedFiles).goneNotToldOf(uuid))
    }
}
