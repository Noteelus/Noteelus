package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.SEALED_FILE_EXTENSION
import com.melanoxy.noteelus.core.database.entities.sealed.SEALED_KEY
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_CONTAINER_KEY
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_FILE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_POSTER
import com.melanoxy.noteelus.core.drive.DRIVE_SEALED_KEY_FP
import com.melanoxy.noteelus.core.drive.DRIVE_STORED_NAME
import com.melanoxy.noteelus.core.drive.DRIVE_UUID
import com.melanoxy.noteelus.data.notes.vault.MergeAnswer
import com.melanoxy.noteelus.data.notes.vault.VaultAnswer
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.containerNamed
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.holding
import com.melanoxy.noteelus.testing.data.lock
import com.melanoxy.noteelus.testing.data.newSealedNote
import com.melanoxy.noteelus.testing.data.noteIdOf
import com.melanoxy.noteelus.testing.data.ofKind
import com.melanoxy.noteelus.testing.data.rowsBreakingTheRule
import com.melanoxy.noteelus.testing.data.sealedDuplicates
import com.melanoxy.noteelus.testing.data.sealedNotes
import com.melanoxy.noteelus.testing.data.texts
import com.melanoxy.noteelus.testing.data.type
import com.melanoxy.noteelus.testing.data.unlock
import com.melanoxy.noteelus.testing.data.vaultHere
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

// Two devices encrypted the same container with different passwords; Drive kept the first's key file
// and the second kept its own container out of Drive. The owner's answer of 14 November,
// « fusionner »: the second merges with the first device's password. Against the fake Drive only
class MergeEncryptionsTest {

    private val drive = FakeDrive()
    private val a = SyncDevice(drive)
    private val b = SyncDevice(drive)
    private val marker = "QXZ-fusion"
    private val passwordOfA = "mot de passe de A"
    private val passwordOfB = "mot de passe de B"
    private var shared = ""
    private var onlyOnB = ""
    private var onlyOnA = ""
    // Four chunks of the stream (64 KiB each, the last short): the merge seals it again as it is read
    private val sound = ByteArray(200_000) { (it * 7 % 251).toByte() }
    private var fileOfB = ""
    private var recoveryOfB: com.melanoxy.noteelus.core.crypto.RecoveryKey? = null

    @AfterTest
    fun close() {
        try {
            for (device in listOf(a, b)) assertEquals(emptyList(), runBlocking { device.rowsBreakingTheRule() })
        } finally {
            a.close()
            b.close()
        }
    }

    // « Coffre » with « Partagée » on both devices, encrypted on A then on B before either saw the
    // other's; then each adds a note of its own, B a note with a sealed file; B is kept out of Drive
    private suspend fun encryptedTwice(bChangesTheShared: Boolean = false) {
        val box = a.container("Coffre")
        a.noteIn(box, "Partagée $marker", "texte partagé $marker")
        // A folder both devices hold before either encrypts: the same uuid on both
        a.note(a.folder("Commun $marker", box), "Dans le commun $marker", "commun $marker")
        a.synced()
        b.synced()
        shared = a.note("Partagée $marker").uuid
        a.encrypt(box, passwordOfA)
        recoveryOfB = b.encrypt(b.containerNamed("Coffre").id, passwordOfB)
        onlyOnA = a.database.sealedDao().note(a.newSealedNote(box, "De A $marker", "écrite sur A $marker"))!!.uuid
        val onB = b.containerNamed("Coffre").id
        val noteOfB = b.newSealedNote(onB, "De B $marker", "écrite sur B $marker")
        onlyOnB = b.database.sealedDao().note(noteOfB)!!.uuid
        fileOfB = checkNotNull(b.vaultHere().sealNewFile(noteOfB, "son.m4a", sound))
        // A folder of B's, with a note in it: its name sealed again too
        val folderOfB = b.folder("Dossier de B $marker", onB)
        b.repository.createNote(com.melanoxy.noteelus.core.database.model.NotePlace.Folder(folderOfB), "Rangée $marker", "rangée sur B $marker", kotlin.uuid.Uuid.random().toString())
        b.type(noteOfB, "écrite sur B $marker\n![son]($fileOfB)\n")
        if (bChangesTheShared) b.type(b.noteIdOf(shared), "changée sur B $marker")
        a.synced()
        b.synced()
        b.synced()
        assertEquals(listOf("Coffre"), b.sync.keptOutOfDrive.value)
    }

    private suspend fun merge(thisPassword: String?, other: String?) =
        b.sync.merge(b.containerNamed("Coffre").uuid, thisPassword?.toCharArray(), other?.toCharArray(), null)

    // B merges with A's password, B's container locked: both end with every note of both, under A's
    // key; B's old password opens nothing; Drive holds one key file and nothing in clear
    @Test
    fun theSecondDeviceMergesWithTheFirstsPasswordAndBothEndWithEveryNote() = runBlocking<Unit> {
        encryptedTwice()
        val box = b.containerNamed("Coffre")
        b.lock(box.id)
        val oldKeyFile = checkNotNull(b.database.sealedDao().key(box.uuid)).keyFile
        // Locked here: this device's password first, then the other's
        assertIs<MergeAnswer.WrongHere>(merge(null, passwordOfA))
        assertEquals(MergeAnswer.Done, merge(passwordOfB, passwordOfA))
        b.syncedWithFiles()
        a.syncedWithFiles()
        b.syncedWithFiles()
        assertEquals(emptyList(), b.sync.keptOutOfDrive.value)
        val firstKey = drive.ofKind(DRIVE_KIND_CONTAINER_KEY).single()
        assertEquals(firstKey.content, b.database.sealedDao().key(box.uuid)?.keyFile, "B adopted A's key file")
        assertTrue(oldKeyFile != b.database.sealedDao().key(box.uuid)?.keyFile)
        assertEquals(firstKey.id, b.database.sealedDao().sealedSyncRow(SEALED_KEY, box.uuid)?.fileId)
        if (!a.vaultHere().isOpen(a.containerNamed("Coffre").uuid)) a.unlock(a.containerNamed("Coffre").id, passwordOfA)
        val onA = a.texts(a.containerNamed("Coffre").id)
        val onB = b.texts(box.id)
        for (uuid in listOf(shared, onlyOnA, onlyOnB)) {
            assertNotNull(onA[uuid], "A has $uuid")
            assertEquals(onA[uuid], onB[uuid], "$uuid is the same on both")
        }
        assertTrue(onA.getValue(onlyOnB).second.startsWith("écrite sur B $marker"))
        assertTrue(onA.values.any { it.second == "rangée sur B $marker" }, "B's note of its folder is on A")
        val foldersOnA = a.vaultHere().foldersOf(a.database.sealedDao().foldersOfContainer(a.containerNamed("Coffre").id)).map { it.name }
        assertTrue("Dossier de B $marker" in foldersOnA, "B's folder, its name opened on A: $foldersOnA")
        assertEquals(1, foldersOnA.count { it == "Commun $marker" }, "the folder both held, once: $foldersOnA")
        val foldersOnB = b.vaultHere().foldersOf(b.database.sealedDao().foldersOfContainer(box.id)).map { it.name }
        assertEquals(foldersOnA.sorted(), foldersOnB.sorted())
        assertEquals(emptyList(), a.conflicts() + b.conflicts(), "equal texts settled alone")
        // B's file, sealed again under A's key, went up and opens on A
        assertTrue(drive.ofKind(DRIVE_KIND_SEALED_FILE).isNotEmpty())
        // B's old password and recovery key open nothing: the key file they wrapped is gone
        b.lock(box.id)
        assertIs<VaultAnswer.Wrong>(b.vaultHere().unlock(box.id, passwordOfB.toCharArray()))
        Thread.sleep(1_100)
        assertIs<VaultAnswer.Wrong>(b.vaultHere().unlockWithRecoveryKey(box.id, checkNotNull(recoveryOfB), "nouveau mot".toCharArray()), "B's recovery key opens nothing")
        Thread.sleep(2_100)
        assertEquals(VaultAnswer.Done, b.vaultHere().unlock(box.id, passwordOfA.toCharArray()))
        assertTrue(b.sealedFiles!!.sealedFileUuids(box.uuid).contains(fileOfB.substringBefore('.')))
        assertTrue(sound.contentEquals(b.vaultHere().openPicture(b.sealedFiles!!.shownPath(box.uuid, fileOfB))))
        // Drive: one key file, no clear text, no duplicate
        assertEquals(1, drive.ofKind(DRIVE_KIND_CONTAINER_KEY).size)
        assertEquals(emptyList(), drive.holding(marker))
        assertEquals(emptyList(), drive.sealedDuplicates())
    }

    // A note changed on B before the merge, the same note as A's: a conflict, sealed, both texts kept
    @Test
    fun aNoteBothDevicesHoldDifferentlyIsAConflict() = runBlocking<Unit> {
        encryptedTwice(bChangesTheShared = true)
        val searchedBefore = b.vaultHere().openNonKeychainBodiesForSearch()
        assertTrue(searchedBefore.isNotEmpty())
        // Open here: one entry, the other device's password
        assertEquals(MergeAnswer.Done, merge(null, passwordOfA))
        assertEquals(searchedBefore, b.vaultHere().openNonKeychainBodiesForSearch().filterKeys { it in searchedBefore }, "the search reads the rows under the new key")
        b.synced()
        val conflict = b.conflicts().single { it.noteUuid == shared }
        assertEquals("changée sur B $marker", conflict.thisDevice.text)
        assertEquals("texte partagé $marker", conflict.drive.text)
        assertEquals(emptyList(), drive.holding(marker))
    }

    // The same password on both devices: one entry opens both
    @Test
    fun theSamePasswordOnBothDevicesIsOneEntry() = runBlocking<Unit> {
        val box = a.container("Coffre")
        a.noteIn(box, "Partagée $marker", "texte partagé $marker")
        a.synced()
        b.synced()
        a.encrypt(box, passwordOfA)
        b.encrypt(b.containerNamed("Coffre").id, passwordOfA)
        a.synced()
        b.synced()
        b.lock(b.containerNamed("Coffre").id)
        assertEquals(MergeAnswer.Done, merge(passwordOfA, null))
    }

    // A wrong password, here or the other's: nothing changes, and the wait is the unlock's
    @Test
    fun aWrongPasswordChangesNothing() = runBlocking<Unit> {
        encryptedTwice()
        val box = b.containerNamed("Coffre")
        val keyFile = b.database.sealedDao().key(box.uuid)?.keyFile
        val rows = b.sealedNotes(box.id)
        val fileBytes = b.sealedFiles!!.readBytes(b.sealedFiles!!.sealedFileOf(box.uuid, fileOfB.substringBefore('.')))
        assertIs<MergeAnswer.WrongOther>(merge(null, "pas le bon"))
        assertIs<MergeAnswer.Waiting>(merge(null, passwordOfA))
        assertNotNull(b.vaultHere().waitsUntil(box.uuid))
        assertEquals(keyFile, b.database.sealedDao().key(box.uuid)?.keyFile)
        assertEquals(rows, b.sealedNotes(box.id))
        assertTrue(fileBytes.contentEquals(b.sealedFiles!!.readBytes(b.sealedFiles!!.sealedFileOf(box.uuid, fileOfB.substringBefore('.')))))
        assertEquals(emptyList(), b.sealedFiles!!.mergedFiles(box.uuid))
        b.synced()
        assertEquals(listOf("Coffre"), b.sync.keptOutOfDrive.value)
    }

    // Killed at each step of the re-seal: the next launch ends it whole, one key or the other, every
    // note and file opening with it
    @Test
    fun aKillAtEachStepEndsWholeAtTheNextLaunch() = runBlocking<Unit> {
        for (step in listOf("marked", "file", "committed", "in place")) {
            val drive = FakeDrive()
            SyncDevice(drive).use { a ->
                SyncDevice(drive).use { b ->
                    val box = a.container("Coffre")
                    a.noteIn(box, "Partagée", "texte partagé")
                    a.synced()
                    b.synced()
                    a.encrypt(box, passwordOfA)
                    val onB = b.containerNamed("Coffre")
                    b.encrypt(onB.id, passwordOfB)
                    val note = b.newSealedNote(onB.id, "De B", "écrite sur B")
                    val file = checkNotNull(b.vaultHere().sealNewFile(note, "son.m4a", sound))
                    val second = checkNotNull(b.vaultHere().sealNewFile(note, "autre.m4a", sound.reversedArray()))
                    b.type(note, "écrite sur B\n![son]($file)\n![autre]($second)\n")
                    // A plain note open in the editor: a kill leaves nothing typed in the container
                    val travail = b.container("Travail")
                    b.session.openNote(b.noteIn(travail, "Claire", "claire"))
                    a.synced()
                    b.synced()
                    var killed = false
                    b.vaultHere().mergeStep = { at -> if (at == step && !killed) { killed = true; throw KilledHere() } }
                    runCatching { b.sync.merge(onB.uuid, null, passwordOfA.toCharArray(), null) }.also { assertTrue(it.exceptionOrNull() is KilledHere, "$step: ${it.exceptionOrNull()}") }
                    b.vaultHere().mergeStep = {}
                    // The next launch: nothing of the key in memory, the launch's clean-up
                    b.vaultHere().lock(onB.id)
                    b.vaultHere().cleanUpFiles()
                    val committed = step == "committed" || step == "in place"
                    val password = if (committed) passwordOfA else passwordOfB
                    assertEquals(VaultAnswer.Done, b.vaultHere().unlock(onB.id, password.toCharArray()), step)
                    assertEquals("écrite sur B\n![son]($file)\n![autre]($second)\n", b.texts(onB.id).values.single { it.first == "De B" }.second, step)
                    assertTrue(sound.contentEquals(b.vaultHere().openPicture(b.sealedFiles!!.shownPath(onB.uuid, file))), "$step: the file opens")
                    assertTrue(sound.reversedArray().contentEquals(b.vaultHere().openPicture(b.sealedFiles!!.shownPath(onB.uuid, second))), "$step: the second file opens")
                    assertEquals(emptyList(), b.sealedFiles!!.mergedFiles(onB.uuid), step)
                    assertEquals(null, b.sealedFiles!!.mergeMarkOf(onB.uuid), step)
                    if (!committed) {
                        // Not merged: it can be merged again, whole
                        assertEquals(MergeAnswer.Done, b.sync.merge(onB.uuid, null, passwordOfA.toCharArray(), null), step)
                        assertTrue(sound.contentEquals(b.vaultHere().openPicture(b.sealedFiles!!.shownPath(onB.uuid, file))), "$step: the file opens after")
                    }
                }
            }
        }
    }

    // A disk that refuses to put a file in place after the commit, the container open with one of its
    // notes open in the editor: the merge is made, the key in memory is the first's at once, what is
    // typed then is sealed under it, and the next launch puts the files in place
    @Test
    fun aDiskThatRefusesAfterTheCommitLosesNothingTypedNorAnyFile() = runBlocking<Unit> {
        encryptedTwice()
        val box = b.containerNamed("Coffre")
        val noteOfB = b.noteIdOf(onlyOnB)
        b.session.openNote(noteOfB)
        b.vaultHere().mergeStep = { at -> if (at == "in place") throw okio.IOException("le disque est plein") }
        assertEquals(MergeAnswer.Done, merge(null, passwordOfA))
        b.vaultHere().mergeStep = {}
        b.type(noteOfB, "écrite sur B après la fusion $marker\n![son]($fileOfB)\n")
        b.lock(box.id)
        b.vaultHere().cleanUpFiles()
        assertEquals(VaultAnswer.Done, b.vaultHere().unlock(box.id, passwordOfA.toCharArray()))
        assertEquals("écrite sur B après la fusion $marker\n![son]($fileOfB)\n", b.texts(box.id).getValue(onlyOnB).second)
        assertTrue(sound.contentEquals(b.vaultHere().openPicture(b.sealedFiles!!.shownPath(box.uuid, fileOfB))), "the file opens under the first's key")
        assertEquals(null, b.sealedFiles!!.mergeMarkOf(box.uuid))
    }

    // The same refusal, then the password changed here before any launch (the key file rewrapped in
    // another text): the files sealed again are the only ones that open, never thrown away; the next
    // sync of the files ends the merge with no launch, and Drive gets the files
    @Test
    fun aPasswordChangedAfterADiskRefusalKeepsTheFilesAndTheNextSyncEndsTheMerge() = runBlocking<Unit> {
        encryptedTwice()
        val box = b.containerNamed("Coffre")
        // Two files: the disk refuses once the first is in place, the second's copy is left staged
        val noteOfB = b.noteIdOf(onlyOnB)
        val second = checkNotNull(b.vaultHere().sealNewFile(noteOfB, "autre.m4a", sound.reversedArray()))
        b.type(noteOfB, "écrite sur B $marker\n![son]($fileOfB)\n![autre]($second)\n")
        b.vaultHere().mergeStep = { at -> if (at == "in place") throw okio.IOException("le disque est plein") }
        assertEquals(MergeAnswer.Done, merge(null, passwordOfA))
        b.vaultHere().mergeStep = {}
        assertEquals(1, b.sealedFiles!!.mergedFiles(box.uuid).size, "one copy left staged")
        assertEquals(VaultAnswer.Done, b.vaultHere().changePassword(box.id, passwordOfA.toCharArray(), "nouveau de B".toCharArray()))
        assertTrue(b.sealedFiles!!.mergeMarkOf(box.uuid) != b.database.sealedDao().key(box.uuid)?.keyFile, "the key file is another text now")
        b.syncedWithFiles()
        assertEquals(null, b.sealedFiles!!.mergeMarkOf(box.uuid), "the sync ended the merge")
        assertTrue(sound.contentEquals(b.vaultHere().openPicture(b.sealedFiles!!.shownPath(box.uuid, fileOfB))), "the file opens at once")
        assertTrue(sound.reversedArray().contentEquals(b.vaultHere().openPicture(b.sealedFiles!!.shownPath(box.uuid, second))), "the second file opens at once")
        b.lock(box.id)
        b.vaultHere().cleanUpFiles()
        assertEquals(VaultAnswer.Done, b.vaultHere().unlock(box.id, "nouveau de B".toCharArray()))
        assertTrue(sound.contentEquals(b.vaultHere().openPicture(b.sealedFiles!!.shownPath(box.uuid, fileOfB))), "the file opens after a launch")
        assertEquals(emptyList(), drive.holding(marker))
    }

    @Test
    fun mergingIdenticalNotesNeverEmitsTransientConflicts() = runBlocking<Unit> {
        encryptedTwice(bChangesTheShared = false)
        val box = b.containerNamed("Coffre")
        b.lock(box.id)
        val collected = CopyOnWriteArrayList<List<DriveConflict>>()
        val subscribed = CompletableDeferred<Unit>()
        val collector = launch(Dispatchers.Default) {
            b.sync.conflicts.collect { list ->
                collected.add(list)
                subscribed.complete(Unit)
            }
        }
        subscribed.await()
        try {
            assertEquals(MergeAnswer.Done, merge(passwordOfB, passwordOfA))
            delay(50)
        } finally {
            collector.cancel()
        }
        assertEquals(emptyList(), b.conflicts())
        assertEquals(emptyList(), b.database.sealedDao().sealedConflicts())
        assertTrue(collected.all { it.isEmpty() }, "Unexpected transient conflicts emitted during merge: $collected")
    }

    @Test
    fun mergingWithRealConflictKeepsOnlyTheDifferingNoteAcrossFollowUpSyncs() = runBlocking<Unit> {
        encryptedTwice(bChangesTheShared = true)
        val swapsBefore = b.vaultHere().state.value.keySwaps
        assertEquals(MergeAnswer.Done, merge(null, passwordOfA))
        assertEquals(swapsBefore + 1, b.vaultHere().state.value.keySwaps)
        assertEquals(listOf(shared), b.conflicts().map { it.noteUuid })
        val boxUuid = b.containerNamed("Coffre").uuid
        b.sync.settleNow(boxUuid)
        b.synced()
        assertEquals(listOf(shared), b.conflicts().map { it.noteUuid })
    }

    @Test
    fun mergeUpdatesKeyFingerprintResealsPostersAndReplacesStaleDriveCopies() = runBlocking<Unit> {
        encryptedTwice()
        val box = b.containerNamed("Coffre")
        val fpA = checkNotNull(a.vaultHere().keyFingerprintOf(box.uuid))
        val fpB = checkNotNull(b.vaultHere().keyFingerprintOf(box.uuid))
        assertTrue(fpA != fpB, "Two independent encryptions must have distinct key fingerprints")
        val fileUuid = fileOfB.substringBefore('.')
        val posterBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x11, 0x22, 0xFF.toByte(), 0xD9.toByte())
        assertNotNull(b.vaultHere().saveSealedPoster(box.uuid, fileOfB, posterBytes))

        // Simulate a stale old-key copy already present on Drive under B's old keyFp
        val containerFolderId = drive.ofKind(DRIVE_KIND_SEALED_CONTAINER).single { it.appProperties[DRIVE_UUID] == box.uuid }.id
        val staleFile = FakeDrive.File(
            id = "stale-old-key-file",
            name = "$fileUuid$SEALED_FILE_EXTENSION",
            isFolder = false,
            parents = mutableListOf(containerFolderId),
            bytes = b.sealedFiles!!.readBytes(b.sealedFiles!!.sealedFileOf(box.uuid, fileUuid)),
            modifiedTime = kotlin.time.Instant.fromEpochMilliseconds(1_000L),
            createdTime = kotlin.time.Instant.fromEpochMilliseconds(1_000L),
            appProperties = mutableMapOf(
                DRIVE_KIND to DRIVE_KIND_SEALED_FILE,
                DRIVE_STORED_NAME to fileUuid,
                DRIVE_SEALED_KEY_FP to fpB,
            ),
        )
        drive.files[staleFile.id] = staleFile

        assertEquals(MergeAnswer.Done, merge(passwordOfB, passwordOfA))
        assertEquals(fpA, b.vaultHere().keyFingerprintOf(box.uuid))
        assertTrue(posterBytes.contentEquals(b.vaultHere().openPicture(b.sealedFiles!!.shownPosterPath(box.uuid, fileOfB))))

        b.syncedWithFiles()
        assertTrue(drive.isTrashed(staleFile), "Stale old-key Drive copy must be trashed automatically")
        val liveFile = drive.ofKind(DRIVE_KIND_SEALED_FILE).single { !drive.isTrashed(it) && it.appProperties[DRIVE_STORED_NAME] == fileUuid }
        assertEquals(fpA, liveFile.appProperties[DRIVE_SEALED_KEY_FP])
        val livePoster = drive.ofKind(DRIVE_KIND_SEALED_POSTER).single { !drive.isTrashed(it) && it.appProperties[DRIVE_STORED_NAME] == fileUuid }
        assertEquals(fpA, livePoster.appProperties[DRIVE_SEALED_KEY_FP])
    }

    private class KilledHere : RuntimeException()
}
