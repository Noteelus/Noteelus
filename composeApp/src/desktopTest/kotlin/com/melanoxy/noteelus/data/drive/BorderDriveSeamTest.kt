package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.PasteOutcome
import com.melanoxy.noteelus.data.vault.Encryption
import com.melanoxy.noteelus.data.vault.rowsBreakingTheRuleIn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

// The seam between the border (lot K4) and Drive's sealed pass (lot K5), as far as this and no
// further: after a note moved into an encrypted container, between two of them and out again, a
// Drive pass against the fake Drive does not fail, loses no note here, and sends no clear text of a
// sealed note. What Drive does with the old plain file and the new sealed one is a lot of its own:
// this test only prints what happens today (the lines « K4-SEAM »), it does not judge it
class BorderDriveSeamTest {

    private val drive = FakeDrive()
    private val a = SyncDevice(drive)
    private val marker = "QXZ-couture-K4"
    private val password = "mot de passe"

    @AfterTest
    fun close() {
        try {
            assertEquals(emptyList(), runBlocking { rowsBreakingTheRuleIn(a.database) })
        } finally {
            a.close()
        }
    }

    private suspend fun seen(step: String, uuid: String) {
        val files = drive.files.values.map { file ->
            "${file.id} ${file.name} [${file.appProperties[DRIVE_KIND]}] in ${file.parents.map { drive.files[it]?.name }}" +
                (if (drive.isTrashed(file)) " TRASHED" else "") + (if (uuid in file.name || file.appProperties.values.any { it == uuid }) " <- the note" else "") +
                if ("avant" in file.content) " holds its text in clear" else ""
        }
        val sealed = a.database.sealedDao().sealedSyncRowsOfKind("note").filter { it.uuid == uuid }
            .map { "container=${it.containerUuid.take(8)} file=${it.fileId} oldPlain=${it.isOldPlainFile}" }
        println(
            "K4-SEAM $step\n  drive (${files.size}): ${files.joinToString("\n    ", prefix = "\n    ")}\n" +
                "  noteSync of it: ${a.database.driveDao().noteSyncRows().filter { it.uuid == uuid }.map { it.fileId }}\n" +
                "  sealedSync of it: $sealed\n  driveDeleteForGood: ${a.database.sealedDao().deleteForGoodRows().map { it.fileId }}\n" +
                "  containers: ${a.containers().map { "${it.name}=${it.uuid.take(8)}" }}"
        )
    }

    private suspend fun type(noteId: Long, text: String) {
        a.session.openNote(noteId)
        a.session.edit(a.session.editorStateFlow.value.bufferId) { it.copy(text = text) }
        a.session.flush()
    }

    @Test
    fun aNoteMovedInBetweenAndOutSyncsWithoutAFailureALossOrItsTextInClear() = runBlocking<Unit> {
        val vault = checkNotNull(a.vault)
        val travail = a.container("Travail")
        val coffre = a.container("Coffre")
        val second = a.container("Second")
        val noteId = a.noteIn(travail, "Claire", "avant")
        a.noteIn(coffre, "Dedans", "dedans")
        a.noteIn(second, "Autre", "autre")
        a.synced()
        assertIs<Encryption.Encrypted>(vault.encrypt(coffre, password.toCharArray()))
        assertIs<Encryption.Encrypted>(vault.encrypt(second, password.toCharArray()))
        a.synced()
        a.synced()
        val uuid = checkNotNull(a.database.sealedDao().note(noteId)).uuid
        seen("before: the note plain in Travail, synced", uuid)

        // In
        assertEquals(PasteOutcome.Pasted, a.repository.pasteNote(noteId, NotePlace.Container(coffre), isCut = true, copySuffix = "(copie)"))
        type(noteId, "avant $marker")
        a.synced()
        a.synced()
        seen("after the move in (Travail -> Coffre) and two passes", uuid)
        assertEquals("avant $marker", a.repository.getNoteById(noteId).first()?.content)
        assertTrue(!drive.holds(marker), "what is typed once sealed never reaches Drive in clear")

        // Between two encrypted containers
        assertEquals(PasteOutcome.Pasted, a.repository.pasteNote(noteId, NotePlace.Container(second), isCut = true, copySuffix = "(copie)"))
        type(noteId, "avant $marker entre")
        a.synced()
        a.synced()
        seen("after the move between (Coffre -> Second) and two passes", uuid)
        assertEquals("avant $marker entre", a.repository.getNoteById(noteId).first()?.content)
        assertTrue(!drive.holds(marker), "sealed under the second key, still never in clear on Drive")

        // Out
        assertEquals(PasteOutcome.Pasted, a.repository.pasteNote(noteId, NotePlace.Container(travail), isCut = true, copySuffix = "(copie)"))
        a.synced()
        a.synced()
        seen("after the move out (Second -> Travail) and two passes", uuid)
        assertEquals("avant $marker entre", checkNotNull(a.database.sealedDao().note(noteId)).content)

        repeat(3) { a.synced() }
        seen("three more passes after the move out; Drive holds its last text in clear: ${drive.holds(marker)}", uuid)
        assertEquals("avant $marker entre", checkNotNull(a.database.sealedDao().note(noteId)).content)

        // Locked, the passes still end well, and every note is here once
        vault.lock(coffre)
        vault.lock(second)
        a.synced()
        assertEquals(VaultAnswerDone, vault.unlock(coffre, password.toCharArray()))
        assertEquals(VaultAnswerDone, vault.unlock(second, password.toCharArray()))
        assertEquals(listOf(uuid), a.database.noteDao().getNotesByUuidsFlow(listOf(uuid)).first().map { it.uuid })
        assertEquals(3, a.liveNotes().size)
        assertEquals("dedans", a.repository.getNoteById(a.notes().single { it.containerId == coffre }.id).first()?.content)
    }

    private val VaultAnswerDone = com.melanoxy.noteelus.data.vault.VaultAnswer.Done
}
