package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.vault.Encryption
import com.melanoxy.noteelus.data.vault.VaultAnswer
import com.melanoxy.noteelus.data.vault.rowsBreakingTheRuleIn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

// Until lot K5 seals them on Drive, the plain sync leaves an encrypted container out on both sides
// (docs/design/encrypted-containers.md, §6): nothing of what is typed in it after the encryption
// goes to Drive in clear, Drive's old plain copy never comes back into it, and the plain
// containers sync as before. Against the fake Drive only
class EncryptedContainerSyncTest {

    private val drive = FakeDrive()
    private val a = SyncDevice(drive, encrypts = true)
    private val b = SyncDevice(drive)
    private val marker = "QXZ-après-le-chiffrement"

    @AfterTest
    fun close() {
        try {
            // No plain row of B ever landed in A's encrypted container
            assertEquals(emptyList(), runBlocking { rowsBreakingTheRuleIn(a.database) })
        } finally {
            a.close()
            b.close()
        }
    }

    private fun driveHolds(text: String) = drive.files.values.any { file ->
        text in file.name || text in file.content || file.appProperties.values.any { text in it } ||
            file.bytes?.decodeToString()?.contains(text) == true
    }

    @Test
    fun anEncryptedContainerIsLeftOutOfThePlainSyncOnBothSides() = runBlocking<Unit> {
        val box = a.container("Coffre")
        val folder = a.folder("Dossier", box)
        val sealedNote = a.note(folder, "Secrète", "avant")
        val plainBox = a.container("Travail")
        val plainNote = a.noteIn(plainBox, "Claire", "claire")
        a.synced()
        b.synced()

        val vault = checkNotNull(a.vault)
        assertIs<Encryption.Encrypted>(vault.encrypt(box, "mot de passe".toCharArray()))
        a.session.openNote(sealedNote)
        a.session.edit(a.session.editorStateFlow.value.bufferId) { it.copy(text = "avant $marker") }
        a.session.flush()
        a.repository.createNote(NotePlace.Folder(folder), "Nouvelle $marker", "texte $marker", kotlin.uuid.Uuid.random().toString())
        a.edit(plainNote, "claire et changée")
        val driveFiles = drive.files.size
        a.synced()

        // Nothing typed after the encryption reached Drive; the plain container went on syncing
        assertTrue(!driveHolds(marker))
        assertTrue(driveHolds("claire et changée"))
        // Nor anything else of it: no emptied row sent as an empty note, no conflict between a
        // sealed row and Drive's old text, which would keep that text in clear, no sync row
        assertEquals(driveFiles, drive.files.size, "a file of the encrypted container was sent")
        assertEquals(emptyList(), a.conflicts())
        assertEquals(listOf("Claire"), a.database.driveDao().noteSyncRows().map { it.title })

        // Another device, plain, edits the old copy and adds a note in it: nothing comes back in
        b.synced()
        b.edit(b.note("Secrète").id, "changée sur B")
        b.note(b.folders().single { it.name == "Dossier" }.id, "De B", "texte de B")
        b.synced()
        a.synced()
        a.synced()
        assertEquals(emptyList(), a.conflicts())
        assertEquals(listOf("Claire"), a.database.driveDao().noteSyncRows().map { it.title })
        assertEquals("avant $marker", a.repository.getNoteById(sealedNote).first()?.content)
        assertEquals(setOf("Secrète", "Nouvelle $marker"), a.repository.getNotesAssociatedWithAFolderFlow(folder).first().map { it.title }.toSet())
        assertEquals(1, a.containers().count { it.name == "Coffre" })

        // Locked, it syncs the same
        vault.lock(box)
        a.synced()
        assertEquals(VaultAnswer.Done, vault.unlock(box, "mot de passe".toCharArray()))
        assertEquals("avant $marker", a.repository.getNoteById(sealedNote).first()?.content)
    }

    // Encrypted here, then deleted and the Corbeille emptied: its rows are gone for good, while
    // Drive still holds its plain files of before the encryption (lot K5 deletes them). They are
    // not new notes: nothing of them comes back down in clear
    @Test
    fun anEncryptedContainerDeletedForGoodDoesNotComeBackFromDrivesOldPlainCopy() = runBlocking<Unit> {
        val box = a.container("Coffre")
        val folder = a.folder("Dossier", box)
        a.note(folder, "Secrète", "avant")
        a.noteIn(box, "Directe", "avant aussi")
        a.synced()
        assertIs<Encryption.Encrypted>(checkNotNull(a.vault).encrypt(box, "mot de passe".toCharArray()))
        a.synced()

        a.repository.deleteContainer(box)
        a.repository.emptyTrash()
        assertEquals(emptyList(), a.containers().map { it.name })
        a.synced()
        a.synced()

        assertEquals(emptyList(), a.containers().map { it.name })
        assertEquals(emptyList(), a.folders().map { it.name })
        assertEquals(emptyList(), a.notes().map { it.title })
        assertTrue(driveHolds("Secrète"), "Drive's old copy is lot K5's to delete, not the plain pass's")
    }
}
