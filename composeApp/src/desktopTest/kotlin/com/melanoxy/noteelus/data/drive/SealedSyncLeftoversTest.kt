package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.vault.VaultAnswer
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// Two leftovers of the review of K5 (docs/design/encrypted-containers.md, « What the review of K5
// changed », « Left as it is, known »), built with the crossing on Drive. Two devices on the fake
// Drive, never a real service
class SealedSyncLeftoversTest {

    private val drive = FakeDrive()
    private val a = SyncDevice(drive)
    private val b = SyncDevice(drive)
    private val marker = "QXZ-reste"

    @AfterTest
    fun close() {
        a.close()
        b.close()
    }

    // Two devices encrypt the same container, each with its own key, before either syncs the other's
    // encryption (a network cut between the sync K3 asks for and the encryption is enough). Before,
    // B sent its own key file over A's (or kept A's, pending, to take it at an unlock that would hide
    // every note sealed under its own key), its notes became conflicts that never open, and nobody
    // was told. Now the key file Drive got first wins: Drive is whole under it, a third device opens
    // it; B sends nothing over it, takes nothing of it, and keeps its own container whole, under its
    // own key, out of Drive, until the owner chooses what becomes of it (the design file)
    @Test
    fun twoDevicesEncryptingOneContainerLeaveDriveWholeUnderTheFirstKeyAndTheSecondKeepsItsOwn() = runBlocking<Unit> {
        val box = a.container("Coffre")
        a.noteIn(box, "Une $marker", "texte une $marker")
        a.note(a.folder("Dossier $marker", box), "Deux $marker", "texte deux $marker")
        a.synced()
        b.synced()
        val onB = b.containerNamed("Coffre")
        val uuid = a.note("Une $marker").uuid
        a.encrypt(box)
        b.encrypt(onB.id)
        b.type(b.noteIdOf(uuid), "édité sur B $marker")
        a.synced()
        val firstKey = drive.ofKind(DRIVE_KIND_CONTAINER_KEY).single()
        val aKeyFile = checkNotNull(a.database.sealedDao().key(a.containerNamed("Coffre").uuid)).keyFile
        repeat(2) { b.synced() }
        a.synced()

        // Drive: whole under A's key, nothing of B's over it, nothing in clear
        assertEquals(listOf(firstKey.id), drive.ofKind(DRIVE_KIND_CONTAINER_KEY).map { it.id })
        assertEquals(aKeyFile, drive.files.getValue(firstKey.id).content)
        val folder = drive.ofKind(DRIVE_KIND_SEALED_CONTAINER).single()
        assertEquals(emptyList(), drive.plainUnder(folder.id).map { it.name })
        assertEquals(emptyList(), drive.holding(marker))
        assertEquals(emptyList(), drive.sealedDuplicates())
        assertEquals(mapOf(uuid to ("Une $marker" to "texte une $marker")), a.texts(box).filterKeys { it == uuid })
        assertEquals(emptyList(), a.conflicts())
        // B: its own key, its own edit, opened with its own password; Drive's key file never taken
        assertEquals(null, b.database.sealedDao().key(onB.uuid)?.driveKeyFile)
        b.unlock(onB.id)
        assertEquals("édité sur B $marker", b.texts(onB.id).getValue(uuid).second)
        b.synced()
        assertEquals(listOf(firstKey.id), drive.ofKind(DRIVE_KIND_CONTAINER_KEY).map { it.id })
        assertEquals(emptyList(), drive.holding(marker))
        // A third device takes A's container, whole
        SyncDevice(drive).use { c ->
            c.synced()
            val onC = c.containerNamed("Coffre")
            c.unlock(onC.id)
            assertEquals(a.texts(box), c.texts(onC.id))
        }
    }

    // A file added on B to a sealed note, the note sent and the file's upload cut; A removes the
    // encryption before B's next sync. B, locked, used to forget the container's sealed files with
    // its rows: that file, on no other device and not on Drive, was gone. It waits for the unlock now
    @Test
    fun aFileWhoseUploadWasCutSurvivesARemovalOfTheEncryptionMadeElsewhere() = runBlocking<Unit> {
        val box = a.container("Coffre")
        a.noteIn(box, "Note $marker", "texte $marker")
        a.synced()
        b.synced()
        a.encrypt(box)
        a.synced()
        b.synced()
        val onB = b.containerNamed("Coffre")
        b.unlock(onB.id)
        val noteOnB = b.database.sealedDao().notesOfContainer(onB.id).single()
        val sound = ByteArray(50_000) { (it % 97).toByte() }
        val stored = checkNotNull(b.vaultHere().sealNewFile(noteOnB.id, "son.m4a", sound))
        b.type(noteOnB.id, "texte $marker\n![son]($stored)\n")
        // The note goes up; its file's upload is cut (no files' pass)
        b.synced()
        assertTrue(drive.ofKind(DRIVE_KIND_SEALED_FILE).isEmpty())
        b.lock(onB.id)
        // Nothing else changed here since: only the file is missing on Drive
        b.synced()
        val row = checkNotNull(b.database.sealedDao().sealedSyncRow("note", noteOnB.uuid))
        assertEquals(row.bytesSha256, checkNotNull(b.database.sealedDao().note(noteOnB.id)).sha())

        a.synced()
        assertEquals(VaultAnswer.Done, a.vaultHere().removeEncryption(box, CONTAINER_PASSWORD.toCharArray()))
        repeat(2) { a.synced() }
        assertFalse(a.containerNamed("Coffre").isEncrypted)

        // B, locked: the file is only here, sealed. Nothing is forgotten
        b.synced()
        assertTrue(stored.substringBefore('.') in checkNotNull(b.sealedFiles).sealedFileUuids(onB.uuid), "B forgot the file")
        assertTrue(b.containerNamed("Coffre").isEncrypted, "B dropped its sealed rows with a file only it has")
        // Open, the removal is made here with the key in hand: the file is opened into clear
        b.unlock(onB.id)
        b.synced()
        assertFalse(b.containerNamed("Coffre").isEncrypted)
        assertContentEquals(sound, File(checkNotNull(b.dataFolder), stored).readBytes())
        assertTrue(stored in b.notes().single { it.title == "Note $marker" }.content)
        // The files' pass of B sends it in clear, as the plain note names it. The harness keeps the
        // files' pass's folder apart from the vault's: given to it as the app's one folder holds it
        b.file(stored, sound)
        b.syncedWithFiles()
        a.syncedWithFiles()
        assertContentEquals(sound, a.fileOrNull(stored))
    }
}
