package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.drive.DRIVE_KIND_CONTAINER_KEY
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_FILE
import com.melanoxy.noteelus.data.notes.vault.VaultAnswer
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.CONTAINER_PASSWORD
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.containerNamed
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.holding
import com.melanoxy.noteelus.testing.data.lock
import com.melanoxy.noteelus.testing.data.noteIdOf
import com.melanoxy.noteelus.testing.data.ofKind
import com.melanoxy.noteelus.testing.data.plainUnder
import com.melanoxy.noteelus.testing.data.sealedDuplicates
import com.melanoxy.noteelus.testing.data.texts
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
        // What A sent, as A sent it: B, the second, writes over none of it and deletes none of it
        val sentByA = drive.files.values.associate { it.id to (it.revision to it.version) }
        val before = drive.requests.size
        repeat(2) { b.synced() }
        assertEquals(emptyList(), drive.requests.drop(before).filter { !it.startsWith("GET") }, "the second device wrote to Drive")
        assertEquals(sentByA, drive.files.values.associate { it.id to (it.revision to it.version) })
        // and it is told there, and only there, by the container's name
        assertEquals(listOf("Coffre"), b.sync.keptOutOfDrive.value)
        assertEquals(emptyList(), a.sync.keptOutOfDrive.value)
        a.synced()
        assertEquals(emptyList(), a.sync.keptOutOfDrive.value)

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
        // Its files stay out of Drive too: one sealed on B since never goes into A's folder, and one
        // of A's, sealed under A's key, never comes to B
        val sound = ByteArray(20_000) { (it % 89).toByte() }
        val onlyOnB = checkNotNull(b.vaultHere().sealNewFile(b.noteIdOf(uuid), "son.m4a", sound))
        b.type(b.noteIdOf(uuid), "édité sur B $marker\n![son]($onlyOnB)\n")
        val sealedOnA = checkNotNull(a.vaultHere().sealNewFile(a.noteIdOf(uuid), "autre.m4a", sound))
        a.type(a.noteIdOf(uuid), "texte une $marker\n![autre]($sealedOnA)\n")
        a.syncedWithFiles()
        val sealedFilesOfA = drive.ofKind(DRIVE_KIND_SEALED_FILE).map { it.id }
        assertEquals(1, sealedFilesOfA.size)
        b.syncedWithFiles()
        assertEquals(sealedFilesOfA, drive.ofKind(DRIVE_KIND_SEALED_FILE).map { it.id }, "the second device sent a sealed file into the first's folder")
        assertFalse(sealedOnA.substringBefore('.') in checkNotNull(b.sealedFiles).sealedFileUuids(onB.uuid), "the second device took a file sealed under the first's key")
        assertTrue(onlyOnB.substringBefore('.') in checkNotNull(b.sealedFiles).sealedFileUuids(onB.uuid))
        // A third device takes A's container, whole
        SyncDevice(drive).use { c ->
            c.synced()
            val onC = c.containerNamed("Coffre")
            c.unlock(onC.id)
            assertEquals(a.texts(box), c.texts(onC.id))
        }
    }

    // Both encryptions sent at once: B's whole sync runs while A's first upload (its key file) waits
    // on Drive, so neither saw the other's key file and both sent everything. B's key file is the
    // one Drive got first: A takes back all it sent, its key file and every item, and nothing of
    // B's; it keeps its own container whole, with the edit made here, and is told. The stop itself
    @Test
    fun twoEncryptionsSentAtOnceLeaveTheFirstKeysFilesAndTheSecondTakesItsOwnBack() = runBlocking<Unit> {
        val box = a.container("Coffre")
        a.noteIn(box, "Une $marker", "texte une $marker")
        a.synced()
        b.synced()
        val onB = b.containerNamed("Coffre")
        val uuid = a.note("Une $marker").uuid
        a.encrypt(box)
        b.encrypt(onB.id)
        a.type(a.noteIdOf(uuid), "édité sur A $marker")
        var inside = false
        drive.beforeAnswer = { method, _ ->
            if (!inside && method == "POST") {
                inside = true
                b.synced()
            }
        }
        a.synced()
        drive.beforeAnswer = null
        assertEquals(2, drive.ofKind(DRIVE_KIND_CONTAINER_KEY).size, "both key files went up")
        val bKeyFile = checkNotNull(b.database.sealedDao().key(onB.uuid)).keyFile
        val sentByB = drive.files.values.filter { file -> b.database.sealedDao().sealedSyncRows(onB.uuid).any { it.fileId == file.id } }.associate { it.id to it.revision }
        assertTrue(sentByB.size >= 3, "$sentByB")
        repeat(2) { a.synced() }
        b.synced()
        // Drive: whole under B's key, each item once, B's files as B sent them
        assertEquals(listOf(bKeyFile), drive.ofKind(DRIVE_KIND_CONTAINER_KEY).map { it.content })
        assertEquals(emptyList(), drive.sealedDuplicates())
        assertEquals(sentByB, drive.files.values.filter { it.id in sentByB }.associate { it.id to it.revision })
        assertEquals(emptyList(), drive.holding(marker))
        // A: told, its container whole under its own key, its edit there, nothing of B's taken
        assertEquals(listOf("Coffre"), a.sync.keptOutOfDrive.value)
        assertEquals(emptyList(), b.sync.keptOutOfDrive.value)
        assertEquals("édité sur A $marker", a.texts(box).getValue(uuid).second)
        assertEquals(null, a.database.sealedDao().key(a.containerNamed("Coffre").uuid)?.driveKeyFile)
        b.unlock(onB.id)
        assertEquals("texte une $marker", b.texts(onB.id).getValue(uuid).second)
        SyncDevice(drive).use { c ->
            c.synced()
            val onC = c.containerNamed("Coffre")
            c.unlock(onC.id)
            assertEquals(b.texts(onB.id), c.texts(onC.id))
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

        // A has not seen B's edit yet: once it has, it refuses the removal (FilesNotLocal)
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
        // A wrote the note in clear without B's edit: B is asked, and keeps its own text
        b.sync.resolve(b.conflicts().single(), ConflictChoice.ThisDevice)
        b.syncedWithFiles()
        a.syncedWithFiles()
        assertTrue(stored in a.notes().single { it.title == "Note $marker" }.content)
        assertContentEquals(sound, a.fileOrNull(stored))
    }
}
