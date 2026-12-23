package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.SEALED_FILE_EXTENSION
import com.melanoxy.noteelus.core.crypto.SEALED_POSTER_EXTENSION
import com.melanoxy.noteelus.core.database.model.NoteMediaStorage
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_FILE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_POSTER
import com.melanoxy.noteelus.core.drive.DRIVE_STORED_NAME
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.CONTAINER_PASSWORD
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.containerNamed
import com.melanoxy.noteelus.testing.data.deletedIds
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.holding
import com.melanoxy.noteelus.testing.data.lock
import com.melanoxy.noteelus.testing.data.noteIdOf
import com.melanoxy.noteelus.testing.data.ofKind
import com.melanoxy.noteelus.testing.data.passesOut
import com.melanoxy.noteelus.core.common.uuidPartOf
import com.melanoxy.noteelus.testing.data.type
import com.melanoxy.noteelus.testing.data.unlock
import com.melanoxy.noteelus.testing.data.vaultHere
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

    @Test
    fun movingOnlineOnlyClearNoteToEncryptedContainerMigratesRemotePlainFileAndDeletesPlainCopy() = runBlocking<Unit> {
        val plain = a.container("Travail")
        val box = a.container("Coffre")
        val stored = "13f4593d-ad7e-4c87-bd00-144d710caecf.mp4"
        val fileUuid = checkNotNull(uuidPartOf(stored))
        val videoBytes = ByteArray(150_000) { ((it * 29 + 7) and 0xFF).toByte() }
        val noteId = a.noteIn(plain, "Video en ligne", "![Clip]($stored)\n")
        a.file(stored, videoBytes)
        a.sync.applyNoteMediaStorage(noteId, NoteMediaStorage.ONLINE_ONLY_LARGE)
        a.syncedWithFiles()

        // Plain video is on Drive and evicted locally
        assertEquals(1, drive.attachmentFiles().size)
        val plainCopyId = drive.attachmentFiles().single().id
        assertNull(a.fileOrNull(stored))

        // Encrypt target container and move the online-only clear note into it
        a.encrypt(box)
        val boxUuid = checkNotNull(a.database.sealedDao().container(box)).uuid
        a.vaultHere().filesDone(boxUuid)
        val outcome = a.repository.pasteNote(
            noteId,
            NotePlace.Container(box),
            isCut = true,
            copySuffix = "(copie)",
            exits = a.vaultHere().passesOut(CONTAINER_PASSWORD),
        )
        assertEquals(PasteOutcome.Pasted, outcome)
        assertTrue(fileUuid in checkNotNull(a.sealedFiles).pendingMigrationUuidsOf(boxUuid))

        // Sync migrates the remote plain video to a sealed .nfile and permanently deletes the plain copy
        a.syncedWithFiles()
        val sealed = drive.ofKind(DRIVE_KIND_SEALED_FILE).single()
        assertEquals("$fileUuid$SEALED_FILE_EXTENSION", sealed.name)
        assertNull(drive.files[plainCopyId])
        assertTrue(plainCopyId in drive.deletedIds())
        assertTrue(fileUuid in checkNotNull(a.sealedFiles).onlineOnlyUuidsOf(boxUuid))
        assertFalse(checkNotNull(a.sealedFiles).exists(checkNotNull(a.sealedFiles).sealedFileOf(boxUuid, fileUuid)))
        assertFalse(fileUuid in checkNotNull(a.sealedFiles).pendingMigrationUuidsOf(boxUuid))

        // Streaming from the encrypted container decrypts the migrated .nfile to exact bytes
        val stream = assertNotNull(a.sync.openVideoStream(stored, boxUuid))
        try {
            assertEquals(videoBytes.size.toLong(), stream.size)
            val readBack = ByteArray(videoBytes.size)
            var offset = 0
            while (offset < readBack.size) {
                val n = stream.readAt(offset.toLong(), readBack, offset, readBack.size - offset)
                assertTrue(n > 0)
                offset += n
            }
            assertContentEquals(videoBytes, readBack)
        } finally {
            stream.close()
        }
    }

    @Test
    fun movingOnlineOnlyClearNoteKeepsPlainCopyWhenAnotherPlainNoteStillNamesIt() = runBlocking<Unit> {
        val plain = a.container("Travail")
        val box = a.container("Coffre")
        val stored = "19243c78-e9c8-47e0-b3c0-c13c3674991e.mp4"
        val fileUuid = checkNotNull(uuidPartOf(stored))
        val videoBytes = ByteArray(100_000) { ((it * 13 + 3) and 0xFF).toByte() }
        val movedNote = a.noteIn(plain, "Deplacee", "![Clip]($stored)\n")
        val stayedNote = a.noteIn(plain, "Restee", "![Clip]($stored)\n")
        a.file(stored, videoBytes)
        a.sync.applyNoteMediaStorage(movedNote, NoteMediaStorage.ONLINE_ONLY_LARGE)
        a.sync.applyNoteMediaStorage(stayedNote, NoteMediaStorage.ONLINE_ONLY_LARGE)
        a.syncedWithFiles()

        val plainCopyId = drive.attachmentFiles().single().id
        a.encrypt(box)
        val boxUuid = checkNotNull(a.database.sealedDao().container(box)).uuid
        a.vaultHere().filesDone(boxUuid)
        assertEquals(
            PasteOutcome.Pasted,
            a.repository.pasteNote(movedNote, NotePlace.Container(box), isCut = true, copySuffix = "(copie)", exits = a.vaultHere().passesOut(CONTAINER_PASSWORD)),
        )

        a.syncedWithFiles()
        assertEquals(1, drive.ofKind(DRIVE_KIND_SEALED_FILE).size)
        assertEquals(fileUuid, drive.ofKind(DRIVE_KIND_SEALED_FILE).single().appProperties[DRIVE_STORED_NAME])
        assertNotNull(drive.files[plainCopyId])
        assertFalse(plainCopyId in drive.deletedIds())
    }

    @Test
    fun duplicateSealedPostersOnDriveAreDeduplicatedDuringSync() = runBlocking<Unit> {
        val box = a.container("Coffre")
        val noteId = a.noteIn(box, "Secret", "texte")
        a.encrypt(box)
        val boxUuid = checkNotNull(a.database.sealedDao().container(box)).uuid
        a.vaultHere().filesDone(boxUuid)
        val stored = checkNotNull(a.vaultHere().sealNewFile(noteId, "clip.mp4", picture))
        val fileUuid = checkNotNull(uuidPartOf(stored))
        a.type(noteId, "![Clip]($stored)\n")
        a.vaultHere().saveSealedPoster(boxUuid, stored, byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3))
        a.syncedWithFiles()

        val folderId = drive.ofKind(DRIVE_KIND_SEALED_CONTAINER).single().id
        val firstPoster = drive.ofKind(DRIVE_KIND_SEALED_POSTER).single()
        val olderDupId = "dup-poster-$fileUuid"
        val olderDup = FakeDrive.File(
            id = olderDupId,
            name = "$fileUuid$SEALED_POSTER_EXTENSION",
            isFolder = false,
            parents = mutableListOf(folderId),
            bytes = firstPoster.bytes,
            modifiedTime = firstPoster.modifiedTime - kotlin.time.Duration.parse("10s"),
            createdTime = firstPoster.createdTime - kotlin.time.Duration.parse("10s"),
            appProperties = mutableMapOf(DRIVE_KIND to DRIVE_KIND_SEALED_POSTER, DRIVE_STORED_NAME to fileUuid),
        )
        drive.files[olderDupId] = olderDup
        assertEquals(2, drive.ofKind(DRIVE_KIND_SEALED_POSTER).count { !drive.isTrashed(it) })

        a.syncedWithFiles()
        val livePosters = drive.ofKind(DRIVE_KIND_SEALED_POSTER).filter { !drive.isTrashed(it) }
        assertEquals(1, livePosters.size)
        assertEquals(firstPoster.id, livePosters.single().id)
        assertTrue(drive.isTrashed(checkNotNull(drive.files[olderDup.id])))
    }

    @Test
    fun downloadLocallyForEncryptedNoteSealsInsteadOfDownloadingPlainCopyToClearStorage() = runBlocking<Unit> {
        val plain = a.container("Travail")
        val box = a.container("Coffre")
        val stored = "24a1b2c3-d4e5-4f6a-8b9c-0d1e2f3a4b5c.mp4"
        val fileUuid = checkNotNull(uuidPartOf(stored))
        val videoBytes = ByteArray(90_000) { ((it * 19 + 5) and 0xFF).toByte() }
        val plainNote = a.noteIn(plain, "Video", "![Clip]($stored)\n")
        a.file(stored, videoBytes)
        a.sync.applyNoteMediaStorage(plainNote, NoteMediaStorage.ONLINE_ONLY_LARGE)
        a.syncedWithFiles()
        assertNull(a.fileOrNull(stored))

        a.encrypt(box)
        val boxUuid = checkNotNull(a.database.sealedDao().container(box)).uuid
        a.vaultHere().filesDone(boxUuid)
        assertEquals(
            PasteOutcome.Pasted,
            a.repository.pasteNote(plainNote, NotePlace.Container(box), isCut = true, copySuffix = "(copie)", exits = a.vaultHere().passesOut(CONTAINER_PASSWORD)),
        )

        assertTrue(a.sync.downloadAttachmentLocally(stored, plainNote))
        assertTrue(checkNotNull(a.sealedFiles).exists(checkNotNull(a.sealedFiles).sealedFileOf(boxUuid, fileUuid)))
        assertNull(a.fileOrNull(stored))
        assertFalse(a.storage.tempFileExists(stored))
    }

    @Test
    fun downloadLocallyAndFetchTempForEncryptedNotePreferSealedOverPlain() = runBlocking<Unit> {
        val plain = a.container("Travail")
        val box = a.container("Coffre")
        val stored = "35b2c3d4-e5f6-4a7b-9c0d-1e2f3a4b5c6d.mp4"
        val fileUuid = checkNotNull(uuidPartOf(stored))
        val videoBytes = ByteArray(80_000) { ((it * 23 + 11) and 0xFF).toByte() }
        val plainNote = a.noteIn(plain, "Claire", "![Clip]($stored)\n")
        val stayedPlain = a.noteIn(plain, "Autre", "![Clip]($stored)\n")
        a.file(stored, videoBytes)
        a.sync.applyNoteMediaStorage(plainNote, NoteMediaStorage.ONLINE_ONLY_LARGE)
        a.sync.applyNoteMediaStorage(stayedPlain, NoteMediaStorage.ONLINE_ONLY_LARGE)
        a.syncedWithFiles()

        a.encrypt(box)
        val boxUuid = checkNotNull(a.database.sealedDao().container(box)).uuid
        a.vaultHere().filesDone(boxUuid)
        assertEquals(
            PasteOutcome.Pasted,
            a.repository.pasteNote(plainNote, NotePlace.Container(box), isCut = true, copySuffix = "(copie)", exits = a.vaultHere().passesOut(CONTAINER_PASSWORD)),
        )
        // Migrate into encrypted container while stayedPlain keeps the plain copy alive on Drive
        a.syncedWithFiles()
        assertEquals(1, drive.ofKind(DRIVE_KIND_SEALED_FILE).size)
        assertEquals(1, drive.attachmentFiles().size)
        assertFalse(checkNotNull(a.sealedFiles).exists(checkNotNull(a.sealedFiles).sealedFileOf(boxUuid, fileUuid)))

        // downloadAttachmentLocally must fetch the sealed .nfile and never write a clear copy
        assertTrue(a.sync.downloadAttachmentLocally(stored, plainNote))
        assertTrue(checkNotNull(a.sealedFiles).exists(checkNotNull(a.sealedFiles).sealedFileOf(boxUuid, fileUuid)))
        assertNull(a.fileOrNull(stored))
        assertFalse(a.storage.tempFileExists(stored))
    }
}
