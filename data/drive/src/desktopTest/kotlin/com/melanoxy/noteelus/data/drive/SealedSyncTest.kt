package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.RecoveryKey
import com.melanoxy.noteelus.core.crypto.RecoveryKeyReading
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_CONTAINER_KEY
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_FOLDER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_NOTE
import com.melanoxy.noteelus.core.drive.DRIVE_UUID
import com.melanoxy.noteelus.data.notes.vault.VaultAnswer
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.CONTAINER_PASSWORD
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.containerNamed
import com.melanoxy.noteelus.testing.data.deletedIds
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.holding
import com.melanoxy.noteelus.testing.data.holds
import com.melanoxy.noteelus.testing.data.lock
import com.melanoxy.noteelus.testing.data.newSealedNote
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
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Google Drive for encrypted containers (docs/design/encrypted-containers.md, §6, lot K5), the
// acceptance list of §9 against the fake Drive only: two devices, A encrypts, B sees it locked and
// opens it with the password, then with the recovery key; A's own syncs keep every note; bytes move
// both ways while locked; a conflict made while locked waits for the unlock; nothing readable on
// Drive; every old plain file deleted for good; a note edited in clear meanwhile; an old app's
// plain re-creation cleaned up; the removal of the encryption, the mirror
class SealedSyncTest {

    private val drive = FakeDrive()
    private val a = SyncDevice(drive)
    private val b = SyncDevice(drive)
    private val devices = mutableListOf(a, b)
    // Typed only inside the encrypted container: never on Drive in any form, but after a removal
    private val marker = "QXZ-scellé"
    private var markerMayShow = false

    @AfterTest
    fun close() {
        try {
            if (!markerMayShow) assertEquals(emptyList(), drive.holding(marker), "the marker is readable on Drive")
            for (device in devices) assertEquals(emptyList(), runBlocking { device.rowsBreakingTheRule() })
        } finally {
            devices.forEach { it.close() }
        }
    }

    private class Box(val id: Long, val uuid: String, val folderUuid: String, val notes: List<Long>)

    // On A: « Coffre » with a folder, two notes in it (one in the Corbeille) and one directly in it,
    // beside a plain « Travail »; both devices synced
    private suspend fun aBoxOnBoth(): Box {
        val id = a.container("Coffre")
        val folder = a.folder("Dossier $marker", id)
        val first = a.note(folder, "Première $marker", "texte un $marker")
        val trashed = a.note(folder, "Jetée $marker", "texte jeté $marker")
        val direct = a.noteIn(id, "Directe $marker", "texte direct $marker")
        a.repository.deleteNote(trashed)
        val plain = a.container("Travail")
        a.noteIn(plain, "Claire", "texte clair")
        a.synced()
        b.synced()
        val sealedDao = a.database.sealedDao()
        return Box(id, checkNotNull(sealedDao.container(id)).uuid, checkNotNull(sealedDao.folder(folder)).uuid, listOf(first, trashed, direct))
    }

    private suspend fun SyncDevice.boxId(): Long = containerNamed("Coffre").id

    private suspend fun SyncDevice.noteUuid(noteId: Long) = checkNotNull(database.sealedDao().note(noteId)).uuid

    @Test
    fun aEncryptsAndBSeesItLockedThenOpensItWithThePasswordThenWithTheRecoveryKey() = runBlocking<Unit> {
        val box = aBoxOnBoth()
        val recovery = a.encrypt(box.id).formatted()
        val expected = a.texts(box.id)
        a.synced()

        // On Drive: the container's folder turned sealed, its key file, its items, nothing in clear
        val folder = drive.ofKind(DRIVE_KIND_SEALED_CONTAINER).single()
        assertEquals("Coffre", folder.name)
        assertEquals(1, drive.ofKind(DRIVE_KIND_CONTAINER_KEY).size)
        assertEquals(1, drive.ofKind(DRIVE_KIND_SEALED_FOLDER).size)
        assertEquals(a.sealedNotes(box.id), drive.sealedNotes())
        assertEquals(emptyList(), drive.plainUnder(folder.id).map { it.name })
        val trashedUuid = a.noteUuid(box.notes[1])
        assertTrue(drive.isTrashed(drive.ofKind(DRIVE_KIND_SEALED_NOTE).single { it.appProperties[DRIVE_UUID] == trashedUuid }))
        // The plain container goes on as before
        assertEquals(1, drive.ofKind(DRIVE_KIND_CONTAINER).count { it.name == "Travail" })

        // B learns it at its next sync, locked, before any password
        b.synced()
        val onB = b.containerNamed("Coffre")
        assertTrue(onB.isEncrypted)
        assertFalse(b.vaultHere().isOpen(onB.uuid))
        assertNull(b.vaultHere().openedRowsOf(onB.id))
        assertEquals(a.sealedNotes(box.id), b.sealedNotes(onB.id))
        assertEquals(emptyList(), b.dao.noteSyncRows().filter { it.title.contains(marker) })
        b.unlock(onB.id)
        assertEquals(expected, b.texts(onB.id))
        assertEquals(listOf("Travail"), b.containers().filter { !it.isEncrypted }.map { it.name })

        // The recovery key opens it too, and its new password goes to Drive and to A
        b.lock(onB.id)
        val read = assertIs<RecoveryKeyReading.Read>(RecoveryKey.read(recovery))
        assertEquals(VaultAnswer.Done, b.vaultHere().unlockWithRecoveryKey(onB.id, read.key, "nouveau mot".toCharArray()))
        assertEquals(expected, b.texts(onB.id))
        b.synced()
        a.synced()
        a.lock(box.id)
        a.unlock(box.id, "nouveau mot")
        assertEquals(expected, a.texts(box.id))
        a.synced()
        // Both hold the same key file now, and Drive too
        val keyFile = a.database.sealedDao().keyFile(box.uuid)
        assertEquals(keyFile, b.database.sealedDao().keyFile(onB.uuid))
        assertEquals(keyFile, drive.ofKind(DRIVE_KIND_CONTAINER_KEY).single().content)

        // A device that never had it: locked, then open with the password
        val c = SyncDevice(drive).also { devices += it }
        c.synced()
        val onC = c.containerNamed("Coffre")
        assertTrue(onC.isEncrypted)
        assertNull(c.vaultHere().openedRowsOf(onC.id))
        c.unlock(onC.id, "nouveau mot")
        assertEquals(expected, c.texts(onC.id))
    }

    @Test
    fun asOwnNextSyncsAfterTheEncryptionKeepEveryNoteOnAAndOnDrive() = runBlocking<Unit> {
        val box = aBoxOnBoth()
        a.encrypt(box.id)
        val before = a.texts(box.id)
        repeat(3) { a.synced() }
        assertEquals(before, a.texts(box.id))
        assertEquals(a.sealedNotes(box.id), drive.sealedNotes())
        // An edit, a new note, then more syncs: every note on A and on Drive, no conflict
        a.type(box.notes[0], "changé $marker")
        a.newSealedNote(box.id, "Nouvelle $marker", "neuve $marker")
        repeat(2) { a.synced() }
        assertEquals(4, a.texts(box.id).size)
        assertEquals("changé $marker", a.texts(box.id).getValue(a.noteUuid(box.notes[0])).second)
        assertEquals(a.sealedNotes(box.id), drive.sealedNotes())
        assertEquals(emptyList(), a.conflicts())
        // Locked, nothing changes either
        a.lock(box.id)
        repeat(2) { a.synced() }
        a.unlock(box.id)
        assertEquals(4, a.texts(box.id).size)
        assertEquals(a.sealedNotes(box.id), drive.sealedNotes())
    }

    @Test
    fun syncWhileLockedMovesTheBytesBothWays() = runBlocking<Unit> {
        val box = aBoxOnBoth()
        a.encrypt(box.id)
        a.synced()
        b.synced()
        val onB = b.boxId()
        b.unlock(onB)
        // B edits, locks, syncs; A, locked, takes the bytes
        b.type(b.noteIdOf(a.noteUuid(box.notes[0])), "de B $marker")
        b.lock(onB)
        b.synced()
        a.lock(box.id)
        a.synced()
        assertEquals(b.sealedNotes(onB), a.sealedNotes(box.id))
        assertEquals(drive.sealedNotes(), a.sealedNotes(box.id))
        // The other way: A edits a note and adds one, both locked meanwhile
        a.unlock(box.id)
        assertEquals("de B $marker", a.texts(box.id).getValue(a.noteUuid(box.notes[0])).second)
        a.type(box.notes[2], "de A $marker")
        a.newSealedNote(box.id, "Ajoutée $marker", "ajoutée $marker")
        a.lock(box.id)
        a.synced()
        b.synced()
        assertEquals(a.sealedNotes(box.id), b.sealedNotes(onB))
        a.unlock(box.id)
        b.unlock(onB)
        assertEquals(a.texts(box.id), b.texts(onB))
    }

    @Test
    fun aNoteOpenOnBothTakesTheOthersTextWithoutGoingBackAndForth() = runBlocking<Unit> {
        val box = aBoxOnBoth()
        a.encrypt(box.id)
        a.synced()
        b.synced()
        val onB = b.boxId()
        b.unlock(onB)
        val uuid = a.noteUuid(box.notes[0])
        // Open on both: B's text comes into A's editor as Drive's bytes, never sealed again
        b.type(b.noteIdOf(uuid), "ouverte des deux côtés $marker")
        a.session.openNote(box.notes[0])
        b.synced()
        a.synced()
        assertEquals("ouverte des deux côtés $marker", a.session.editorStateFlow.value.textFieldValue.text)
        val requestsBefore = drive.requests.size
        a.synced()
        b.synced()
        a.synced()
        assertEquals(b.sealedNotes(onB), a.sealedNotes(box.id))
        assertTrue(drive.requests.drop(requestsBefore).none { it.startsWith("PATCH ") || it.startsWith("POST ") }, "a pass sent something again")
    }

    @Test
    fun aConflictMadeWhileLockedWaitsForTheUnlockAndEqualTextsSettleAlone() = runBlocking<Unit> {
        val box = aBoxOnBoth()
        a.encrypt(box.id)
        a.synced()
        b.synced()
        val onB = b.boxId()
        b.unlock(onB)
        val uuid = a.noteUuid(box.notes[0])
        val onBNote = b.noteIdOf(uuid)
        // Both edit the same note, differently
        a.type(box.notes[0], "version A $marker")
        b.type(onBNote, "version B $marker")
        a.synced()
        b.lock(onB)
        b.synced()
        // Set aside, nothing written on either side, nothing shown while locked
        assertEquals(emptyList(), b.conflicts())
        assertNotNull(b.database.sealedDao().sealedConflict(uuid))
        assertEquals(a.sealedNotes(box.id).getValue(uuid), drive.sealedNotes().getValue(uuid))
        b.unlock(onB)
        val conflict = b.conflicts().single()
        assertEquals("version B $marker", conflict.thisDevice.text)
        assertEquals("version A $marker", conflict.drive.text)
        b.sync.resolve(conflict, ConflictChoice.ThisDevice)
        a.synced()
        assertEquals("version B $marker", a.texts(box.id).getValue(uuid).second)
        assertEquals(a.sealedNotes(box.id), b.sealedNotes(onB))

        // Merged by hand: the markers in the note, sent once they are gone
        a.type(box.notes[0], "encore A $marker")
        b.type(onBNote, "encore B $marker")
        a.synced()
        b.synced()
        b.sync.resolve(b.conflicts().single(), ConflictChoice.MergeByHand)
        assertTrue(hasConflictMarkers(b.texts(onB).getValue(uuid).second))
        b.synced()
        assertEquals(a.sealedNotes(box.id).getValue(uuid), drive.sealedNotes().getValue(uuid))
        b.type(onBNote, "fusionnée $marker")
        b.sync.settleNow(onB.let { b.containerNamed("Coffre").uuid })
        b.synced()
        a.synced()
        assertEquals("fusionnée $marker", a.texts(box.id).getValue(uuid).second)

        // The same text typed on both sides: settled at the unlock without asking
        a.type(box.notes[0], "la même $marker")
        b.type(onBNote, "la même $marker")
        a.synced()
        b.lock(onB)
        b.synced()
        assertNotNull(b.database.sealedDao().sealedConflict(uuid))
        b.unlock(onB)
        assertEquals(emptyList(), b.conflicts())
        assertNull(b.database.sealedDao().sealedConflict(uuid))
        b.synced()
        a.synced()
        assertEquals(a.sealedNotes(box.id), b.sealedNotes(onB))
        assertEquals(drive.sealedNotes(), b.sealedNotes(onB))
    }

    @Test
    fun everyOldPlainFileIsDeletedForGoodAndNeverTrashed() = runBlocking<Unit> {
        val box = aBoxOnBoth()
        val plainIds = (a.dao.noteSyncRows().filter { it.title.contains(marker) }.map { it.fileId } +
            a.dao.folderSyncRows().filter { it.name.contains(marker) }.map { it.fileId }).toSet()
        assertEquals(4, plainIds.size)
        val parentsOf = plainIds.associateWith { checkNotNull(drive.files[it]).parents.toList() }
        val requestsBefore = drive.requests.size
        a.encrypt(box.id)
        a.synced()
        // Gone, not in Drive's trash: deleted for good, by itself or with the plain folder that held it
        assertTrue(plainIds.none { it in drive.files }, "an old plain file is still on Drive")
        val deleted = drive.deletedIds()
        assertTrue(plainIds.all { it in deleted || parentsOf.getValue(it).any { parent -> parent in deleted } })
        val patched = drive.requests.drop(requestsBefore).filter { it.startsWith("PATCH ") }.map { it.substringAfterLast('/') }
        assertTrue(plainIds.none { it in patched }, "an old plain file was changed, as a trashing would be")
        // Nothing of the encryption is left to delete
        assertEquals(emptyList(), a.database.sealedDao().deleteForGoodRows())
        assertEquals(emptyList(), a.database.sealedDao().sealedSyncRows(box.uuid).filter { it.isOldPlainFile })
    }

    // The closest the border allows today (lot K4 opens it): B edits a note in clear while A
    // encrypts its container; the edit reaches the sealed note, never lost
    @Test
    fun aNoteBEditsInClearWhileAEncryptsBecomesAnEditOfTheSealedNote() = runBlocking<Unit> {
        val box = aBoxOnBoth()
        val uuid = a.noteUuid(box.notes[0])
        a.encrypt(box.id)
        // B, which does not know yet, edits it in clear and sends it before A's next sync
        b.edit(b.note("Première $marker").id, "édité sur B $marker")
        b.synced()
        a.synced()
        assertEquals("édité sur B $marker", a.texts(box.id).getValue(uuid).second)
        assertEquals(emptyList(), a.conflicts())
        // B learns the encryption: its note is the sealed one, with its own edit
        b.synced()
        val onB = b.boxId()
        b.unlock(onB)
        assertEquals("édité sur B $marker", b.texts(onB).getValue(uuid).second)
        assertEquals(a.sealedNotes(box.id), b.sealedNotes(onB))
    }

    // B makes a note in clear in the container's folder before it learns of the encryption, and A
    // is locked: the turn comes, the note and its folder wait in clear on Drive for A's key (never
    // deleted unread), B keeps it live; once A is open it is sealed and the plain files go
    @Test
    fun aNoteMadeInClearMeanwhileWaitsWithItsFolderForTheKey() = runBlocking<Unit> {
        val box = aBoxOnBoth()
        a.encrypt(box.id)
        val bFolder = b.folders().single { it.name == "Dossier $marker" }.id
        b.note(bFolder, "Neuve sur B $marker", "faite en clair $marker")
        b.synced()
        a.lock(box.id)
        a.synced()
        assertEquals(1, drive.ofKind(DRIVE_KIND_SEALED_CONTAINER).size)
        assertTrue(drive.holds("faite en clair"), "deleted before its text was taken in")
        // B learns the encryption meanwhile: its note is kept aside, live, not sent to the Corbeille
        b.synced()
        val onB = b.boxId()
        val uuid = b.dao.allNotes().single { it.title == "Neuve sur B $marker" }.uuid
        val kept = checkNotNull(b.database.sealedDao().noteByUuid(uuid))
        assertTrue(kept.waitsForSeal)
        assertNull(kept.deletedAt)
        // A open: taken in, sealed, the plain files gone
        a.unlock(box.id)
        a.synced()
        assertFalse(drive.holds("faite en clair"))
        assertEquals("faite en clair $marker", a.texts(box.id).getValue(uuid).second)
        // B open: the same text, both sides the same bytes in the end
        b.unlock(onB)
        repeat(2) {
            b.synced()
            a.synced()
        }
        assertEquals("faite en clair $marker", b.texts(onB).getValue(uuid).second)
        assertEquals(emptyList(), b.conflicts())
        assertEquals(a.sealedNotes(box.id), b.sealedNotes(onB))
        assertEquals(emptyList(), drive.sealedDuplicates())
    }

    @Test
    fun aNoteEditedInClearAfterTheTurnIsKeptAsideAndSentAtTheUnlock() = runBlocking<Unit> {
        val box = aBoxOnBoth()
        val uuid = a.noteUuid(box.notes[2])
        a.encrypt(box.id)
        a.synced()
        // B edits in clear without having synced since: at its next sync the container is sealed
        b.edit(b.note("Directe $marker").id, "en clair sur B $marker")
        b.synced()
        val onB = b.boxId()
        assertTrue(b.containerNamed("Coffre").isEncrypted)
        // Kept aside, hidden, in clear until the unlock
        assertTrue(checkNotNull(b.database.sealedDao().noteByUuid(uuid)).waitsForSeal)
        b.unlock(onB)
        assertFalse(checkNotNull(b.database.sealedDao().noteByUuid(uuid)).waitsForSeal)
        assertEquals("en clair sur B $marker", b.texts(onB).getValue(uuid).second)
        assertEquals(emptyList(), b.conflicts())
        // Its plain base is gone from the disk, and the edit goes to A
        assertNull(b.dao.noteSyncRow(uuid))
        b.synced()
        a.synced()
        assertEquals("en clair sur B $marker", a.texts(box.id).getValue(uuid).second)
        assertEquals(a.sealedNotes(box.id), b.sealedNotes(onB))
    }

    // An app from before lot K5 sees the container gone from Drive; it sends a note it changed back
    // in clear, in a plain container of the same uuid. The new app takes its text in and deletes
    // those plain files for good
    @Test
    fun anOldAppsPlainReCreationIsTakenInAndCleanedUp() = runBlocking<Unit> {
        val old = SyncDevice(drive, encrypts = false).also { devices += it }
        val box = aBoxOnBoth()
        old.synced()
        val uuid = a.noteUuid(box.notes[0])
        a.encrypt(box.id)
        a.synced()
        val sealedFolder = drive.ofKind(DRIVE_KIND_SEALED_CONTAINER).single()

        old.edit(old.note("Première $marker").id, "sur la vieille app")
        old.synced()
        val conflict = old.conflicts().single()
        assertTrue(conflict.driveDeletedForGood)
        old.sync.resolve(conflict, ConflictChoice.ThisDevice)
        old.synced()
        val recreated = drive.ofKind(DRIVE_KIND_CONTAINER).filter { it.appProperties[DRIVE_UUID] == box.uuid }
        assertEquals(1, recreated.size, "the old app made the container again in clear")
        assertTrue(drive.holds("sur la vieille app"))

        // A, open: the text comes in, as a conflict with the sealed note, and the plain files go
        a.synced()
        assertFalse(drive.holds("sur la vieille app"))
        assertEquals(emptyList(), drive.ofKind(DRIVE_KIND_CONTAINER).filter { it.appProperties[DRIVE_UUID] == box.uuid })
        assertEquals(emptyList(), drive.plainUnder(sealedFolder.id))
        val taken = a.conflicts().single()
        assertEquals("sur la vieille app", taken.drive.text)
        a.sync.resolve(taken, ConflictChoice.MostRecent)
        a.synced()
        assertEquals("sur la vieille app", a.texts(box.id).getValue(uuid).second)
        assertEquals(a.sealedNotes(box.id), drive.sealedNotes())
    }

    @Test
    fun aContainerEncryptedThenDeletedForGoodLeavesNothingOnDriveNorOnTheOtherDevice() = runBlocking<Unit> {
        val box = aBoxOnBoth()
        a.encrypt(box.id)
        a.synced()
        b.synced()
        a.repository.deleteContainer(box.id)
        a.repository.emptyTrash()
        a.synced()
        b.synced()
        assertEquals(emptyList(), drive.ofKind(DRIVE_KIND_SEALED_CONTAINER).map { it.name })
        assertEquals(emptyList(), drive.sealedNotes().keys.toList())
        assertEquals(listOf("Travail"), a.containers().map { it.name })
        assertEquals(listOf("Travail"), b.containers().map { it.name })
    }

    @Test
    fun removingTheEncryptionTurnsTheSameFolderPlainAndTheOtherDeviceFollows() = runBlocking<Unit> {
        markerMayShow = true
        val box = aBoxOnBoth()
        a.encrypt(box.id)
        a.synced()
        b.synced()
        val folderId = drive.ofKind(DRIVE_KIND_SEALED_CONTAINER).single().id
        val sealedIds = (drive.ofKind(DRIVE_KIND_SEALED_NOTE) + drive.ofKind(DRIVE_KIND_SEALED_FOLDER) + drive.ofKind(DRIVE_KIND_CONTAINER_KEY)).map { it.id }
        val expected = a.texts(box.id).values.map { it.first }.toSet()
        assertEquals(VaultAnswer.Done, a.vaultHere().removeEncryption(box.id, CONTAINER_PASSWORD.toCharArray()))
        a.synced()
        // The very folder, plain again, its notes in clear in it, the sealed items gone for good
        val folder = checkNotNull(drive.files[folderId])
        assertEquals(DRIVE_KIND_CONTAINER, folder.appProperties[DRIVE_KIND])
        assertNull(folder.appProperties[UNSEALING])
        assertTrue(sealedIds.none { it in drive.files })
        assertTrue(drive.deletedIds().containsAll(sealedIds))
        assertEquals(1, drive.ofKind(DRIVE_KIND_CONTAINER).count { it.appProperties[DRIVE_UUID] == box.uuid })
        // B, locked and unchanged: its rows go, the notes come back in clear
        b.synced()
        assertFalse(b.containerNamed("Coffre").isEncrypted)
        assertEquals(expected, b.notes().filter { it.folderUuid == box.uuid || it.folderUuid == box.folderUuid }.map { it.title }.toSet())
        assertEquals(emptyList(), b.conflicts())
    }

    @Test
    fun theOtherDeviceOpenWhenTheEncryptionIsRemovedOpensItsRowsInPlace() = runBlocking<Unit> {
        markerMayShow = true
        val box = aBoxOnBoth()
        a.encrypt(box.id)
        a.synced()
        b.synced()
        val onB = b.boxId()
        b.unlock(onB)
        assertEquals(VaultAnswer.Done, a.vaultHere().removeEncryption(box.id, CONTAINER_PASSWORD.toCharArray()))
        a.synced()
        b.synced()
        assertFalse(b.containerNamed("Coffre").isEncrypted)
        assertEquals("texte un $marker", b.note("Première $marker").content)
        assertEquals(emptyList(), b.conflicts())
        b.synced()
        assertEquals(emptyList(), drive.ofKind(DRIVE_KIND_SEALED_NOTE).map { it.name })
        assertEquals(b.notes().map { it.title to it.content }.toSet(), a.notes().map { it.title to it.content }.toSet())
    }

    @Test
    fun deletedOldPlainEncryptedContainerWaitsWhenAnotherDeviceEditedDrivePlainCopy() = runBlocking<Unit> {
        markerMayShow = true
        val box = aBoxOnBoth()
        a.encrypt(box.id)

        // Before A pushes encryption, B edits the plain note on Drive.
        val plainOnB = b.note("Première $marker")
        b.edit(plainOnB.id, "éditée sur B en clair $marker")
        b.synced()

        // A deletes and empties trash for its unpushed encrypted container: Drive's edited plain copy must NOT be wiped.
        a.repository.deleteContainer(box.id)
        a.repository.emptyTrash()
        a.synced()
        b.synced()

        assertTrue(drive.holds("éditée sur B en clair $marker"), "Remote plain edits must not be deleted by a stale local delete")
        assertTrue(b.notes().any { it.content == "éditée sur B en clair $marker" })
    }

    @Test
    fun goneFromDriveRefusesWipeWhenLocalSealedChangesOrConflictsExist() = runBlocking<Unit> {
        val box = aBoxOnBoth()
        a.encrypt(box.id)
        a.synced()
        b.synced()

        // A has an unsynced sealed conflict / pending change, while the sealed container folder vanishes from Drive.
        val vaultA = a.vaultHere()
        a.unlock(box.id)
        val noteId = box.notes.first()
        val noteUuid = a.noteUuid(noteId)
        a.database.sealedDao().upsertSealedConflict(
            com.melanoxy.noteelus.core.database.entities.sealed.SealedConflictEntity(
                noteUuid = noteUuid,
                containerUuid = box.uuid,
                driveFileId = "remote-deleted-file",
                driveRevision = "99",
                driveSha256 = "sha-conflict",
                driveParentUuid = box.folderUuid,
                driveDeleted = false,
                theirHead = byteArrayOf(1, 2, 3),
                theirBody = byteArrayOf(4, 5, 6),
                theirParentUuid = box.folderUuid,
                theirDeleted = false,
            )
        )
        val sealedFolder = drive.ofKind(DRIVE_KIND_SEALED_CONTAINER).single()
        drive.deleteForGoodByHand(sealedFolder)

        a.synced()
        // Container must stay on A (conflict protection), and be locked so no plaintext copy remains open.
        assertNotNull(a.containers().firstOrNull { it.uuid == box.uuid })
        assertFalse(vaultA.isOpen(box.uuid))
    }
}
