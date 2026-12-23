package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.database.model.ExplorerNeighbour
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.core.database.model.PastedRow
import com.melanoxy.noteelus.core.database.model.RowsPaste
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_FOLDER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_NOTE
import com.melanoxy.noteelus.core.drive.DRIVE_SEALED_NOTE_FOLDER
import com.melanoxy.noteelus.core.drive.DRIVE_UUID
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.CONTAINER_PASSWORD
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.containerNamed
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.noteIdOf
import com.melanoxy.noteelus.testing.data.ofKind
import com.melanoxy.noteelus.testing.data.passesOut
import com.melanoxy.noteelus.testing.data.rowsBreakingTheRule
import com.melanoxy.noteelus.testing.data.texts
import com.melanoxy.noteelus.testing.data.unlock
import com.melanoxy.noteelus.testing.data.vaultHere
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class SealedNoteMoveSyncTest {

    private val drive = FakeDrive()
    private val devices = mutableListOf<SyncDevice>()

    @AfterTest
    fun close() {
        try {
            for (device in devices) assertEquals(emptyList(), runBlocking { device.rowsBreakingTheRule() })
        } finally {
            devices.forEach { it.close() }
        }
    }

    private fun device(afterAnEditMs: Long = 5_000L): SyncDevice =
        SyncDevice(drive, afterAnEdit = afterAnEditMs.milliseconds).also { devices += it }

    private suspend fun waitFor(what: String, condition: suspend () -> Boolean) {
        val until = System.currentTimeMillis() + 10_000
        while (!condition()) {
            check(System.currentTimeMillis() < until) { "never: $what" }
            delay(20)
        }
    }

    private suspend fun SyncDevice.noteUuid(noteId: Long): String =
        checkNotNull(database.sealedDao().note(noteId)).uuid

    private suspend fun SyncDevice.folderUuid(folderId: Long): String =
        checkNotNull(database.sealedDao().folder(folderId)).uuid

    @Test
    fun movingASealedNoteIntoANewFolderInEncryptedContainerAutoSyncsToOtherDevice() = runBlocking {
        val a = device(afterAnEditMs = 150)
        val b = device()

        val cId = a.container("Coffre")
        val nId = a.noteIn(cId, "Secrète", "contenu secret")
        a.encrypt(cId)
        a.synced()
        b.synced()

        val nUuid = a.noteUuid(nId)
        val cOnB = b.containerNamed("Coffre")
        assertTrue(cOnB.isEncrypted)

        a.sync.start()
        waitFor("initial sync on A") { a.sync.state.value is DriveSyncState.Synced }

        // Create a folder inside the encrypted container and wait for auto-sync
        val fId = a.folder("Dossier", cId)
        val fUuid = a.folderUuid(fId)
        waitFor("folder uploaded to Drive") {
            drive.ofKind(DRIVE_KIND_SEALED_FOLDER).any { it.appProperties[DRIVE_UUID] == fUuid }
        }

        // B sees the empty folder and the note at container root
        b.synced()
        val fOnB = b.folders().single { it.uuid == fUuid }
        val nOnB = b.noteIdOf(nUuid).let { checkNotNull(b.database.sealedDao().note(it)) }
        assertEquals(cOnB.id, nOnB.containerId)
        assertNull(nOnB.folderId)

        // Move the note into the newly created folder
        val outcome = a.repository.pasteNote(nId, NotePlace.Folder(fId), isCut = true, copySuffix = "(copie)")
        assertEquals(PasteOutcome.Pasted, outcome)
        assertTrue(a.sync.hasPendingWork(), "moving a sealed note into a folder must mark pending work")

        // Auto-sync pushes DRIVE_SEALED_NOTE_FOLDER = fUuid without calling a.synced()
        waitFor("auto-sync pushes sealed note folder move") {
            drive.ofKind(DRIVE_KIND_SEALED_NOTE)
                .singleOrNull { it.appProperties[DRIVE_UUID] == nUuid }
                ?.appProperties
                ?.get(DRIVE_SEALED_NOTE_FOLDER) == fUuid
        }

        // B syncs while locked, then unlocks and verifies the note is inside F with intact content
        b.synced()
        val movedOnB = checkNotNull(b.database.sealedDao().noteByUuid(nUuid))
        assertEquals(fOnB.id, movedOnB.folderId)
        assertNull(movedOnB.containerId)

        b.unlock(cOnB.id)
        assertEquals("Secrète" to "contenu secret", b.texts(cOnB.id)[nUuid])

        // Move the note back to the container root and verify auto-sync propagates it back
        val backOutcome = a.repository.pasteNote(nId, NotePlace.Container(cId), isCut = true, copySuffix = "(copie)")
        assertEquals(PasteOutcome.Pasted, backOutcome)
        assertTrue(a.sync.hasPendingWork())

        waitFor("auto-sync pushes sealed note move back to root") {
            drive.ofKind(DRIVE_KIND_SEALED_NOTE)
                .singleOrNull { it.appProperties[DRIVE_UUID] == nUuid }
                ?.appProperties
                ?.get(DRIVE_SEALED_NOTE_FOLDER) == ""
        }

        b.synced()
        val backOnB = checkNotNull(b.database.sealedDao().noteByUuid(nUuid))
        assertEquals(cOnB.id, backOnB.containerId)
        assertNull(backOnB.folderId)
        assertEquals("Secrète" to "contenu secret", b.texts(cOnB.id)[nUuid])
    }

    @Test
    fun flushAndBackgroundFlushPushSealedNoteFolderMoveEvenWithLongDebounce() = runBlocking {
        val a = device(afterAnEditMs = 60_000)
        val b = device()

        val cId = a.container("Coffre")
        val nId = a.noteIn(cId, "Note", "texte")
        a.encrypt(cId)
        val fId = a.folder("Dossier", cId)
        val f2Id = a.folder("Autre", cId)
        a.synced()
        b.synced()

        val nUuid = a.noteUuid(nId)
        val fUuid = a.folderUuid(fId)
        val f2Uuid = a.folderUuid(f2Id)

        // Open container & note on B so we also verify live editor tracking on pull
        val cOnB = b.containerNamed("Coffre")
        b.unlock(cOnB.id)
        val nOnBId = b.noteIdOf(nUuid)
        b.session.openNote(nOnBId)
        assertEquals(nOnBId, b.session.editorStateFlow.value.noteId)

        // Move note into F on A
        assertEquals(PasteOutcome.Pasted, a.repository.pasteNote(nId, NotePlace.Folder(fId), isCut = true, copySuffix = "(copie)"))
        assertTrue(a.sync.hasPendingWork())

        a.sync.flush()
        assertFalse(a.sync.hasPendingWork())
        assertEquals(
            fUuid,
            drive.ofKind(DRIVE_KIND_SEALED_NOTE).single { it.appProperties[DRIVE_UUID] == nUuid }.appProperties[DRIVE_SEALED_NOTE_FOLDER],
        )

        // Idempotent second flush makes 0 Drive requests
        val requestsBefore = drive.requests.size
        a.sync.flush()
        assertEquals(requestsBefore, drive.requests.size)

        // B pulls while the note is open in the editor
        b.synced()
        val fOnB = b.folders().single { it.uuid == fUuid }
        val movedOnB = checkNotNull(b.database.sealedDao().noteByUuid(nUuid))
        assertEquals(fOnB.id, movedOnB.folderId)
        assertNull(movedOnB.containerId)
        assertEquals(nOnBId, b.session.editorStateFlow.value.noteId)
        assertEquals(fOnB.id, b.session.editorStateFlow.value.folderId)

        // Move note into F2 on A and push via flushForBackground()
        assertEquals(PasteOutcome.Pasted, a.repository.pasteNote(nId, NotePlace.Folder(f2Id), isCut = true, copySuffix = "(copie)"))
        assertTrue(a.sync.hasPendingWork())
        assertEquals(BackgroundSyncOutcome.Done, a.sync.flushForBackground(includeFiles = true))
        assertFalse(a.sync.hasPendingWork())
        assertEquals(
            f2Uuid,
            drive.ofKind(DRIVE_KIND_SEALED_NOTE).single { it.appProperties[DRIVE_UUID] == nUuid }.appProperties[DRIVE_SEALED_NOTE_FOLDER],
        )

        b.synced()
        val f2OnB = b.folders().single { it.uuid == f2Uuid }
        assertEquals(f2OnB.id, b.session.editorStateFlow.value.folderId)
    }

    @Test
    fun samePlaceReorderInEncryptedContainerDoesNotTriggerPendingWorkOrFlush() = runBlocking {
        val a = device(afterAnEditMs = 60_000)

        val cId = a.container("Coffre")
        val fId = a.folder("Dossier", cId)
        val n1 = a.note(fId, "Première", "1")
        val n2 = a.note(fId, "Deuxième", "2")
        a.encrypt(cId)
        a.synced()

        val requestsBefore = drive.requests.size
        val outcome = a.repository.pasteNote(n1, NotePlace.Folder(fId), isCut = true, copySuffix = "(copie)", beside = ExplorerNeighbour(n2, isAfter = true))
        assertEquals(PasteOutcome.Pasted, outcome)
        assertFalse(a.sync.hasPendingWork(), "same-place reorder must not mark pending Drive work")

        a.sync.flush()
        assertEquals(requestsBefore, drive.requests.size)
    }

    @Test
    fun pasteAcrossBetweenTwoEncryptedContainersMarksPendingWorkAndFlushesEmptyFolderAndNote() = runBlocking {
        val a = device(afterAnEditMs = 60_000)
        val b = device()

        val c1 = a.container("Source")
        val c2 = a.container("Cible")
        val nId = a.noteIn(c1, "Voyage", "billet")
        val emptyFolderId = a.folder("Vide", c1)
        a.encrypt(c1)
        a.encrypt(c2)
        a.synced()
        b.synced()

        val nUuid = a.noteUuid(nId)
        val emptyFolderUuid = a.folderUuid(emptyFolderId)

        val paste = RowsPaste(
            rows = listOf(PastedRow.Note(nId), PastedRow.Folder(emptyFolderId)),
            isCut = true,
            notePlace = NotePlace.Container(c2),
            folderLevel = c2,
        )
        val outcome = a.repository.pasteAcross(paste, "(copie)", a.vaultHere().passesOut(CONTAINER_PASSWORD))
        assertEquals(PasteOutcome.Pasted, outcome)
        assertTrue(a.sync.hasPendingWork(), "moving sealed note and empty folder between containers must mark pending work")

        a.sync.flush()
        assertFalse(a.sync.hasPendingWork())

        b.synced()
        val c2OnB = b.containerNamed("Cible")
        val movedFolderOnB = b.folders().single { it.uuid == emptyFolderUuid }
        val movedNoteOnB = checkNotNull(b.database.sealedDao().noteByUuid(nUuid))
        assertEquals(c2OnB.id, movedFolderOnB.containerId)
        assertEquals(c2OnB.id, movedNoteOnB.containerId)
        assertNull(movedNoteOnB.folderId)

        b.unlock(c2OnB.id)
        assertEquals("Voyage" to "billet", b.texts(c2OnB.id)[nUuid])
    }
}
