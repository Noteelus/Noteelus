package com.melanoxy.noteelus.data.drive

import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The files of an encrypted container on Google Drive (§6, lot K5): sealed files go by listing,
// both ways, locked or not; the plain copy in « Pièces jointes » of a file now sealed there, that no
// plain note names, is deleted for good once the container's folder turned sealed
class SealedFilesSyncTest {

    private val drive = FakeDrive()
    private val a = SyncDevice(drive)
    private val b = SyncDevice(drive)
    private val picture = ByteArray(300_000) { (it * 31 % 251).toByte() }
    private val marker = "QXZ-fichier"

    @AfterTest
    fun close() {
        a.close()
        b.close()
    }

    @Test
    fun aSealedFileGoesByListingAndItsPlainCopyIsDeletedForGood() = runBlocking<Unit> {
        // A plain file of a note of « Coffre », on both devices and on Drive, before the encryption
        val box = a.container("Coffre")
        val stored = "0f8c3a52-7b1e-4c55-9d3e-2a6b7c8d9e01.jpg"
        val noteId = a.noteIn(box, "Avec image $marker", "![légende]($stored)\n")
        a.file(stored, picture)
        File(checkNotNull(a.dataFolder), stored).writeBytes(picture)
        a.syncedWithFiles()
        b.syncedWithFiles()
        assertEquals(1, drive.attachmentFiles().size)
        val plainCopy = drive.attachmentFiles().single().id

        a.encrypt(box)
        val uuid = checkNotNull(a.database.sealedDao().container(box)).uuid
        a.vaultHere().filesDone(uuid)
        assertTrue(stored.substringBefore('.') in checkNotNull(a.sealedFiles).sealedFileUuids(uuid))
        a.syncedWithFiles()

        // Up sealed into the container's folder, never with its extension; the plain copy gone for good
        val sealed = drive.ofKind(DRIVE_KIND_SEALED_FILE).single()
        assertEquals("${stored.substringBefore('.')}$SEALED_FILE_EXTENSION", sealed.name)
        assertEquals(drive.ofKind(DRIVE_KIND_SEALED_CONTAINER).single().id, sealed.parents.single())
        assertFalse(sealed.name.contains("jpg") || sealed.appProperties.values.any { "jpg" in it })
        assertNull(drive.files[plainCopy])
        assertTrue(plainCopy in drive.deletedIds())
        assertEquals(emptyList(), drive.holding(marker))

        // B, locked: the sealed file comes down as bytes; open, it shows
        b.syncedWithFiles()
        val onB = b.containerNamed("Coffre")
        assertTrue(stored.substringBefore('.') in checkNotNull(b.sealedFiles).sealedFileUuids(onB.uuid))
        b.unlock(onB.id)
        val shown = checkNotNull(b.vaultHere().shownPathOf(onB.uuid, stored))
        assertContentEquals(picture, assertNotNull(b.vaultHere().openPicture(shown)))
        assertTrue(noteId > 0)

        // A file added on B goes up, and comes down on A, both locked
        val added = checkNotNull(b.vaultHere().sealNewFile(b.noteIdOf(a.notes().single { it.id == noteId }.uuid), "son.m4a", ByteArray(70_000) { 7 }))
        b.lock(onB.id)
        b.syncedWithFiles()
        a.lock(box)
        a.syncedWithFiles()
        assertEquals(2, drive.ofKind(DRIVE_KIND_SEALED_FILE).size)
        assertTrue(added.substringBefore('.') in checkNotNull(a.sealedFiles).sealedFileUuids(uuid))
        // A pass with nothing to do moves nothing
        val before = drive.requests.size
        a.syncedWithFiles()
        assertTrue(drive.requests.drop(before).none { it.startsWith("POST") || it.startsWith("PUT") || it.startsWith("DELETE") })
    }
}
