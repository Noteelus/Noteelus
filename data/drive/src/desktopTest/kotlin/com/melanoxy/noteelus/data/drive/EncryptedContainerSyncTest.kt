package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.data.notes.vault.Encryption
import com.melanoxy.noteelus.data.notes.vault.VaultAnswer
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.holds
import com.melanoxy.noteelus.testing.data.lock
import com.melanoxy.noteelus.testing.data.rowsBreakingTheRuleIn
import com.melanoxy.noteelus.testing.data.unlock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

// The plain pass leaves an encrypted container to the sealed pass on both sides (docs/design/
// encrypted-containers.md, §6): nothing of what is typed in it after the encryption goes to Drive
// in clear, Drive's old plain copy never comes back into it, and the plain containers sync as
// before. Until lot K5 the container was left out of Drive altogether; it now goes sealed, and an
// app from before K5 (the device B here) never brings its plain copy back. Against the fake Drive only
class EncryptedContainerSyncTest {

    private val drive = FakeDrive()
    private val a = SyncDevice(drive)
    private val b = SyncDevice(drive, encrypts = false)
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

    private fun driveHolds(text: String) = drive.holds(text)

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
        a.synced()

        // Nothing typed after the encryption reached Drive in clear; the plain container went on syncing
        assertTrue(!driveHolds(marker))
        assertTrue(!driveHolds("Secrète"), "the old plain copy is deleted for good")
        assertTrue(driveHolds("claire et changée"))
        // No conflict between a sealed row and Drive's old text, which would keep that text in
        // clear, and no plain sync row of it
        assertEquals(emptyList(), a.conflicts())
        assertEquals(listOf("Claire"), a.database.driveDao().noteSyncRows().map { it.title })

        // An app from before K5 sees the container gone; nothing comes back into it here
        b.synced()
        b.synced()
        a.synced()
        a.synced()
        assertEquals(emptyList(), a.conflicts())
        assertEquals(listOf("Claire"), a.database.driveDao().noteSyncRows().map { it.title })
        assertEquals("avant $marker", a.repository.getNoteById(sealedNote).first()?.content)
        assertEquals(setOf("Secrète", "Nouvelle $marker"), a.repository.getNotesAssociatedWithAFolderFlow(folder).first().map { it.title }.toSet())
        assertEquals(1, a.containers().count { it.name == "Coffre" })
        assertEquals("claire et changée", b.note("Claire").content)

        // Locked, it syncs the same
        vault.lock(box)
        a.synced()
        assertEquals(VaultAnswer.Done, vault.unlock(box, "mot de passe".toCharArray()))
        assertEquals("avant $marker", a.repository.getNoteById(sealedNote).first()?.content)
    }

    // Encrypted here, then deleted and the Corbeille emptied: its rows are gone for good, and so is
    // what Drive held of it, sealed or in clear. Nothing of it comes back down in clear
    @Test
    fun anEncryptedContainerDeletedForGoodDoesNotComeBackFromDrivesOldPlainCopy() = runBlocking<Unit> {
        val box = a.container("Coffre")
        val folder = a.folder("Dossier", box)
        a.note(folder, "Secrète", "avant")
        a.noteIn(box, "Directe", "avant aussi")
        a.synced()
        assertIs<Encryption.Encrypted>(checkNotNull(a.vault).encrypt(box, "mot de passe".toCharArray()))

        a.repository.deleteContainer(box)
        a.repository.emptyTrash()
        assertEquals(emptyList(), a.containers().map { it.name })
        a.synced()
        a.synced()

        assertEquals(emptyList(), a.containers().map { it.name })
        assertEquals(emptyList(), a.folders().map { it.name })
        assertEquals(emptyList(), a.notes().map { it.title })
        assertTrue(!driveHolds("Secrète"), "Drive's old plain copy is deleted for good")
        assertEquals(emptyList(), drive.files.values.filter { it.name == "Coffre" }.map { it.id })
    }
}
