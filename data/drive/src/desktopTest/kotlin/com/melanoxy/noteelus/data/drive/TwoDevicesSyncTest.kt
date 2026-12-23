package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.texts
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Two devices used at the same time, each with its own database, against one Drive: what each did
// reaches the other, and what both did to one note is the owner's choice, never lost silently.
// Already proven elsewhere: a rename against an edit, the Corbeille against an edit and a deletion
// for good against an edit (DriveSyncTest), a note added to a container deleted elsewhere
// (ContainerSyncTest)
class TwoDevicesSyncTest {

    private val drive = FakeDrive()
    private val a = SyncDevice(drive)
    private val b = SyncDevice(drive)

    @AfterTest
    fun close() {
        a.close()
        b.close()
    }

    // Both devices hold the folder Work with the notes One and Two
    private suspend fun bothHold(): Long {
        val folder = a.folder("Work")
        a.note(folder, "One", "1")
        a.note(folder, "Two", "2")
        a.synced()
        b.synced()
        return folder
    }

    // Three rounds: a folder that comes back goes to Drive at its device's second sync
    private suspend fun everyoneSynced() {
        repeat(3) {
            a.synced()
            b.synced()
        }
    }

    private suspend fun SyncDevice.texts() = liveNotes().associate { it.title to it.content }

    @Test
    fun editsOfDifferentNotesOnBothGoEverywhere() = runBlocking {
        bothHold()
        a.edit(a.note("One").id, "1 from A")
        b.edit(b.note("Two").id, "2 from B")
        everyoneSynced()

        val expected = mapOf("One" to "1 from A", "Two" to "2 from B")
        assertEquals(expected, a.texts())
        assertEquals(expected, b.texts())
        assertTrue(a.conflicts().isEmpty() && b.conflicts().isEmpty())
    }

    // Both texts are kept until the owner chooses: here, in his note; on Drive and on A, A's. Merge
    // by hand then puts both in one note, on both devices
    @Test
    fun theSameNoteEditedOnBothIsTheOwnersChoiceAndBothTextsSurvive() = runBlocking {
        bothHold()
        a.edit(a.note("One").id, "1 from A")
        b.edit(b.note("One").id, "1 from B")
        everyoneSynced()
        assertEquals("1 from A", a.note("One").content)
        assertEquals("1 from B", b.note("One").content)
        val conflict = b.conflicts().single()
        assertEquals("1 from A", conflict.drive.text)

        b.sync.resolve(conflict, ConflictChoice.MergeByHand)
        val merged = b.note("One").content
        assertTrue("1 from A" in merged && "1 from B" in merged, merged)
        b.edit(b.note("One").id, "1 from A and B")
        everyoneSynced()
        assertEquals("1 from A and B", a.note("One").content)
        assertTrue(b.conflicts().isEmpty())
    }

    // The owner's rule: changed on both sides is a conflict, whatever changed. The edit is never lost
    // to the move, nor the move to the edit, until he chooses
    @Test
    fun aNoteMovedOnOneAndEditedOnTheOtherIsAConflictThatLosesNeither() = runBlocking {
        bothHold()
        val home = a.folder("Home")
        a.synced()
        b.synced()
        a.repository.pasteNote(a.note("One").id, home, isCut = true, copySuffix = "copy")
        b.edit(b.note("One").id, "1 from B")
        everyoneSynced()

        val conflict = b.conflicts().single()
        assertEquals("1 from B", b.note("One").content)
        assertEquals("1", conflict.drive.text)
        assertEquals("Home", a.folders().single { it.id == a.note("One").folderId }.name)

        b.sync.resolve(conflict, ConflictChoice.ThisDevice)
        everyoneSynced()
        assertEquals("1 from B", a.note("One").content)
        assertEquals(b.note("One").folderUuid, a.note("One").folderUuid)
    }

    // A folder put in the Corbeille on A while B adds a note to it: the folder comes back on both,
    // holding the new note and keeping the others in the Corbeille
    @Test
    fun aNoteAddedToAFolderTrashedOnTheOtherDeviceBringsTheFolderBack() = runBlocking {
        val folder = bothHold()
        a.repository.deleteFolder(folder)
        b.note(b.folders().single().id, "Three", "3 from B")
        a.synced()
        everyoneSynced()

        for (device in listOf(a, b)) {
            assertNull(device.folders().single().deletedAt, "the folder on ${if (device === a) "A" else "B"}")
            assertEquals("3 from B", device.note("Three").content)
            assertNull(device.note("Three").deletedAt)
        }
    }

    @Test
    fun aNoteAddedToAFolderDeletedForGoodOnTheOtherDeviceKeepsTheFolder() = runBlocking {
        val folder = bothHold()
        a.repository.deleteFolder(folder)
        a.repository.emptyTrash()
        b.note(b.folders().single().id, "Three", "3 from B")
        a.synced()
        everyoneSynced()

        for (device in listOf(a, b)) {
            assertEquals("Work", device.folders().single().name)
            assertEquals("3 from B", device.note("Three").content)
        }
    }

    // A picture added to a note on A while B puts the note in its Corbeille: a conflict on B, the
    // file on Drive all along; once the owner keeps A's side, the note and its picture come to B
    @Test
    fun aPictureAddedOnOneDeviceToANoteTrashedOnTheOtherIsKept() = runBlocking {
        bothHold()
        val picture = "60cfbe19-fdd4-4c48-b5c9-fec14eec0a93.png"
        val bytes = ByteArray(500) { it.toByte() }
        b.repository.deleteNote(b.note("One").id)
        kotlinx.coroutines.delay(5)
        a.file(picture, bytes)
        a.edit(a.note("One").id, "1\n\n![Photo]($picture)")
        a.syncedWithFiles()
        b.syncedWithFiles()
        assertEquals(1, drive.attachmentFiles().size)
        // In B's Corbeille, its picture is not fetched
        assertNull(b.fileOrNull(picture))

        val conflict = b.conflicts().single()
        assertTrue(conflict.thisDevice.inCorbeille)
        b.sync.resolve(conflict, ConflictChoice.MostRecent) // A's edit came last
        b.syncedWithFiles()
        assertNull(b.note("One").deletedAt)
        assertContentEquals(bytes, b.fileOrNull(picture))
        assertEquals(1, drive.attachmentFiles().size)
    }

    @Test
    fun aPictureAddedOnOneDeviceToANoteDeletedForGoodOnTheOtherBringsBoth() = runBlocking {
        bothHold()
        val picture = "60cfbe19-fdd4-4c48-b5c9-fec14eec0a93.png"
        val bytes = ByteArray(500) { it.toByte() }
        b.repository.deleteNote(b.note("One").id)
        b.repository.deleteNoteForever(b.note("One").id)
        b.synced()
        a.file(picture, bytes)
        a.edit(a.note("One").id, "1\n\n![Photo]($picture)")
        a.syncedWithFiles()
        // Edited here, gone for good there: A's choice; its picture went to Drive meanwhile
        assertEquals(1, drive.attachmentFiles().size)
        a.sync.resolve(a.conflicts().single(), ConflictChoice.ThisDevice)
        b.syncedWithFiles()

        assertTrue("![Photo]($picture)" in b.note("One").content)
        assertContentEquals(bytes, b.fileOrNull(picture))
    }

    // Both offline, each editing: Offline is no error, and once back everything meets as if they had
    // synced in turn
    @Test
    fun bothOfflineThenBackLoseNothing() = runBlocking {
        bothHold()
        drive.offline = true
        a.edit(a.note("One").id, "1 from A")
        b.edit(b.note("Two").id, "2 from B")
        a.edit(a.note("Two").id, "2 from A")
        assertIs<DriveSyncState.Offline>(a.syncNow())
        assertIs<DriveSyncState.Offline>(b.syncNow())

        drive.offline = false
        everyoneSynced()
        assertEquals("1 from A", b.note("One").content)
        assertEquals("1 from A", a.note("One").content)
        // Two changed on both: each keeps its own text, B's conflict holds A's
        assertEquals("2 from A", a.note("Two").content)
        assertEquals("2 from B", b.note("Two").content)
        assertEquals("2 from A", b.conflicts().single().drive.text)
    }
}
