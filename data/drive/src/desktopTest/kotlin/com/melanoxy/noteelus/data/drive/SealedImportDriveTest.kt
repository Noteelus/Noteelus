package com.melanoxy.noteelus.data.drive

import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection
import com.melanoxy.noteelus.core.crypto.RecoveryKey
import com.melanoxy.noteelus.core.crypto.RecoveryKeyReading
import com.melanoxy.noteelus.core.database.entities.sealed.DELETE_CONTAINER
import com.melanoxy.noteelus.core.database.entities.sealed.DriveDeleteForGoodEntity
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_CONTAINER_KEY
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_FILE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_FOLDER
import com.melanoxy.noteelus.core.drive.kind
import com.melanoxy.noteelus.core.platform.ZipArchive
import com.melanoxy.noteelus.core.platform.zipOf
import com.melanoxy.noteelus.data.notes.vault.SealedImportOutcome
import com.melanoxy.noteelus.data.notes.vault.VaultAnswer
import com.melanoxy.noteelus.data.notes.vault.contents
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.containerNamed
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.holding
import com.melanoxy.noteelus.testing.data.holds
import com.melanoxy.noteelus.testing.data.lock
import com.melanoxy.noteelus.testing.data.noteIdOf
import com.melanoxy.noteelus.testing.data.ofKind
import com.melanoxy.noteelus.testing.data.plainUnder
import com.melanoxy.noteelus.testing.data.rowsBreakingTheRule
import com.melanoxy.noteelus.testing.data.sealedDuplicates
import com.melanoxy.noteelus.testing.data.sealedNotes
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
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

// An encrypted container brought back from a zip, and Google Drive (docs/design/encrypted-
// containers.md, lot K6) against the fake Drive only: the rows an import writes are the ones a local
// encryption would have left, so Drive's sealed pass sends the container as it sends a new one,
// adopts the folder it already has when it has it, and loses nothing
class SealedImportDriveTest {

    private val drive = FakeDrive()
    private val a = SyncDevice(drive)
    private val c = SyncDevice(drive)
    private val devices = mutableListOf(a, c)
    private val picture = ByteArray(200_000) { (it * 31 % 251).toByte() }
    private val marker = "QXZ-import-drive"

    @AfterTest
    fun close() {
        try {
            assertEquals(emptyList(), drive.holding(marker), "the marker is readable on Drive")
            for (device in devices) assertEquals(emptyList(), runBlocking { device.rowsBreakingTheRule() })
        } finally {
            devices.forEach { it.close() }
        }
    }

    private class Box(val id: Long, val uuid: String, val zip: ByteArray, val recoveryKey: String, val texts: Map<String, Pair<String, String>>, val stored: String)

    // On A: « Coffre » with a folder, a note in it that names a picture, one directly in it, encrypted,
    // synced with its files, and exported as « Tout exporter » writes it
    private suspend fun aCoffreOnAAndItsZip(): Box {
        val id = a.container("Coffre")
        val folder = a.folder("Dossier $marker", id)
        val stored = "5a1c9d02-3b7e-4f68-8a41-9c0e2d7b6f13.jpg"
        a.note(folder, "Première $marker", "texte un $marker\n![légende]($stored)\n")
        a.noteIn(id, "Directe $marker", "texte direct $marker")
        a.file(stored, picture)
        File(checkNotNull(a.dataFolder), stored).writeBytes(picture)
        a.syncedWithFiles()
        val recovery = String(a.encrypt(id).formatted())
        val uuid = checkNotNull(a.database.sealedDao().container(id)).uuid
        a.vaultHere().filesDone(uuid)
        a.syncedWithFiles()
        val zip = zipOf(a.repository.exportAllEntries("Sans titre"))
        return Box(id, uuid, zip, recovery, a.texts(id), stored)
    }

    private suspend fun SyncDevice.importZip(zip: ByteArray) = repository.importSealedFolders(ZipArchive.of(zip).contents().folders)

    private suspend fun SyncDevice.theOnlyRowsALocalEncryptionLeaves(uuid: String) {
        // Its row, its key file, its sealed rows: and no sync row of any kind, which Drive's pass makes
        assertEquals(emptyList(), database.sealedDao().sealedSyncRows(uuid))
        assertEquals(emptyList(), database.sealedDao().sealedConflicts())
        assertEquals(emptyList(), database.sealedDao().deleteForGoodRows())
        // None of the plain sync rows, which hold a text
        for (table in listOf("noteSync", "folderSync", "containerSync")) {
            assertEquals(0, database.useReaderConnection { it.usePrepared("SELECT COUNT(*) FROM $table") { statement -> statement.step(); statement.getLong(0).toInt() } }, table)
        }
    }

    @Test
    fun anImportedContainerDriveStillHoldsIsAdoptedNotDuplicatedAndNothingChangesOnDrive() = runBlocking<Unit> {
        val box = aCoffreOnAAndItsZip()
        val onDrive = drive.sealedNotes()
        assertEquals(2, onDrive.size)

        // The second device's database is empty, as after « empty the database »
        assertEquals(listOf<SealedImportOutcome>(SealedImportOutcome.Imported("Coffre")), c.importZip(box.zip))
        c.theOnlyRowsALocalEncryptionLeaves(box.uuid)
        val before = drive.requests.size
        c.syncedWithFiles()

        assertEquals(1, drive.ofKind(DRIVE_KIND_SEALED_CONTAINER).size)
        assertEquals(emptyList(), drive.sealedDuplicates())
        assertEquals(onDrive, drive.sealedNotes(), "Drive's bytes are the very bytes imported")
        assertEquals(c.sealedNotes(c.containerNamed("Coffre").id), drive.sealedNotes())
        assertEquals(emptyList(), c.database.sealedDao().sealedConflicts())
        assertTrue(drive.requests.drop(before).none { it.startsWith("DELETE") || it.startsWith("PATCH") }, "nothing was deleted or changed on Drive: ${drive.requests.drop(before)}")
        assertEquals(1, drive.ofKind(DRIVE_KIND_SEALED_FILE).size)

        // It opens on C with the password, every text as it was, its picture too
        c.unlock(c.containerNamed("Coffre").id)
        assertEquals(box.texts, c.texts(c.containerNamed("Coffre").id))
        val shown = checkNotNull(c.vaultHere().shownPathOf(box.uuid, box.stored))
        assertContentEquals(picture, assertNotNull(c.vaultHere().openPicture(shown)))
        // And A, whose own sync goes on, keeps every note
        a.syncedWithFiles()
        assertEquals(box.texts, a.texts(box.id))
        assertEquals(onDrive, drive.sealedNotes())
    }

    @Test
    fun anImportedContainerDriveNeverSawIsSentSealedAndAnotherDeviceOpensItWithThePasswordAndTheRecoveryKey() = runBlocking<Unit> {
        val box = aCoffreOnAAndItsZip()
        val fresh = FakeDrive()
        val d = SyncDevice(fresh).also { devices += it }
        val e = SyncDevice(fresh).also { devices += it }

        assertEquals(listOf<SealedImportOutcome>(SealedImportOutcome.Imported("Coffre")), d.importZip(box.zip))
        d.syncedWithFiles()

        // On the new Drive: its folder sealed from the first, its key file, its sealed items, its file;
        // nothing in clear (the marker scan runs on both Drives after each test)
        assertEquals("Coffre", fresh.ofKind(DRIVE_KIND_SEALED_CONTAINER).single().name)
        assertEquals(1, fresh.ofKind(DRIVE_KIND_CONTAINER_KEY).size)
        assertEquals(1, fresh.ofKind(DRIVE_KIND_SEALED_FOLDER).size)
        assertEquals(d.sealedNotes(d.containerNamed("Coffre").id), fresh.sealedNotes())
        assertEquals(1, fresh.ofKind(DRIVE_KIND_SEALED_FILE).size)
        assertEquals(emptyList(), fresh.plainUnder(fresh.ofKind(DRIVE_KIND_SEALED_CONTAINER).single().id).map { it.name })
        assertEquals(emptyList(), fresh.holding(marker))
        assertEquals(emptyList(), fresh.sealedDuplicates())
        // A pass with nothing to do moves nothing
        val requests = fresh.requests.size
        d.syncedWithFiles()
        assertTrue(fresh.requests.drop(requests).none { it.startsWith("POST") || it.startsWith("PUT") || it.startsWith("PATCH") || it.startsWith("DELETE") })

        // A second device sees it locked and opens it with the password, then with the recovery key
        e.syncedWithFiles()
        val onE = e.containerNamed("Coffre")
        assertEquals(box.texts, run { e.unlock(onE.id); e.texts(onE.id) })
        e.lock(onE.id)
        val read = assertIs<RecoveryKeyReading.Read>(RecoveryKey.read(box.recoveryKey.toCharArray()))
        assertEquals(VaultAnswer.Done, e.vaultHere().unlockWithRecoveryKey(onE.id, read.key, "un autre mot de passe".toCharArray()))
        assertEquals(box.texts, e.texts(onE.id))
    }

    @Test
    fun anOlderZipThanWhatDriveHoldsMakesAConflictAndNothingOfDrivesIsOverwritten() = runBlocking<Unit> {
        val box = aCoffreOnAAndItsZip()
        // A edits a note after the export, and Drive holds the newer text
        val directUuid = box.texts.entries.single { it.value.first.startsWith("Directe") }.key
        a.type(a.noteIdOf(directUuid), "plus récent $marker")
        a.syncedWithFiles()
        val newerOnDrive = drive.sealedNotes()

        assertEquals(listOf<SealedImportOutcome>(SealedImportOutcome.Imported("Coffre")), c.importZip(box.zip))
        c.syncedWithFiles()

        // Drive's newer bytes are still there; the older text is a conflict to settle, not an edit pushed over it
        assertEquals(newerOnDrive, drive.sealedNotes())
        assertEquals(listOf(directUuid), c.database.sealedDao().sealedConflicts().map { it.noteUuid })
        // Opened, both texts are kept and the owner chooses, as for any conflict of two devices
        val onC = c.containerNamed("Coffre")
        c.unlock(onC.id)
        a.syncedWithFiles()
        assertEquals("plus récent $marker", a.texts(box.id).getValue(directUuid).second)
    }

    // The plain files an encryption left on Drive wait for the pass to delete them for good, and only the
    // rows the encryption wrote know their ids: an import that forgot them would leave a text readable
    // on Drive, for good
    @Test
    fun aContainerEncryptedWhileDriveHeldItsPlainFilesThenDeletedForGoodThenImportedStillHasThoseFilesDeletedForGood() = runBlocking<Unit> {
        val id = a.container("Coffre")
        val folder = a.folder("Dossier $marker", id)
        a.note(folder, "Première $marker", "texte un $marker")
        a.noteIn(id, "Directe $marker", "texte direct $marker")
        a.synced()
        assertTrue(drive.holds(marker), "the plain files are on Drive before the encryption")
        a.encrypt(id)
        val uuid = checkNotNull(a.database.sealedDao().container(id)).uuid
        val texts = a.texts(id)
        val zip = zipOf(a.repository.exportAllEntries("Sans titre"))
        // Locked, then deleted for good before any pass: the rows the encryption wrote are all that
        // knows those files, and the imported container is locked, so that no clear note can be taken in
        a.lock(id)
        a.database.useWriterConnection { it.usePrepared("DELETE FROM container WHERE id = $id") { statement -> statement.step() } }
        assertTrue(drive.holds(marker), "no pass ran: the plain files are still on Drive")
        assertTrue(a.database.sealedDao().sealedSyncRows(uuid).any { it.isOldPlainFile })

        assertEquals(listOf<SealedImportOutcome>(SealedImportOutcome.Imported("Coffre")), a.importZip(zip))
        a.syncedWithFiles()

        val sealed = drive.ofKind(DRIVE_KIND_SEALED_CONTAINER).single()
        assertEquals(emptyList(), drive.plainUnder(sealed.id).map { it.name })
        assertEquals(emptyList(), drive.ofKind(DRIVE_KIND_CONTAINER), "no plain container of that uuid is left")
        assertEquals(emptyList(), drive.holding(marker))
        assertEquals(emptyList(), drive.sealedDuplicates())
        a.unlock(a.containerNamed("Coffre").id)
        assertEquals(texts, a.texts(a.containerNamed("Coffre").id))
    }

    @Test
    fun aContainerDeletedForGoodHereWhosePassNeverRanComesBackWithoutWhatDriveStillRememberedOfIt() = runBlocking<Unit> {
        val box = aCoffreOnAAndItsZip()
        // C has it from Drive, then deletes it for good before its next pass: its sync rows and a
        // folder to delete for good are all that is left of it
        c.syncedWithFiles()
        val onC = c.containerNamed("Coffre")
        assertTrue(c.database.sealedDao().sealedSyncRows(box.uuid).isNotEmpty())
        c.database.useWriterConnection { it.usePrepared("DELETE FROM container WHERE id = ${onC.id}") { statement -> statement.step() } }
        val folderId = checkNotNull(drive.ofKind(DRIVE_KIND_SEALED_CONTAINER).single().id)
        c.database.sealedDao().upsertDeleteForGood(DriveDeleteForGoodEntity(folderId, containerUuid = box.uuid, uuid = box.uuid, kind = DELETE_CONTAINER))
        assertTrue(c.database.sealedDao().sealedSyncRows(box.uuid).isNotEmpty())

        assertEquals(listOf<SealedImportOutcome>(SealedImportOutcome.Imported("Coffre")), c.importZip(box.zip))
        c.theOnlyRowsALocalEncryptionLeaves(box.uuid)
        c.syncedWithFiles()

        // Not deleted on Drive, not duplicated, every note where it was
        assertEquals(1, drive.ofKind(DRIVE_KIND_SEALED_CONTAINER).size)
        assertEquals(emptyList(), drive.sealedDuplicates())
        assertEquals(c.sealedNotes(c.containerNamed("Coffre").id), drive.sealedNotes())
        c.unlock(c.containerNamed("Coffre").id)
        assertEquals(box.texts, c.texts(c.containerNamed("Coffre").id))
    }
}
