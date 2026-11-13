package com.melanoxy.noteelus.data.vault

import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.repository.noteRepository.EditKind
import androidx.room3.useWriterConnection
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// When the containers lock by themselves (docs/design/encrypted-containers.md, §4): after the time
// away, set to 5 minutes at first, and never while only the app's end is asked; what the lock
// empties besides, the clipboard and what listens to it; and what it calls, in its order
class ContainerLockTest {

    private val app = VaultFixture()

    @AfterTest
    fun theRuleHoldsAndTheFolderGoes() = runBlocking {
        try {
            assertEquals(emptyList(), app.rowsBreakingTheRule())
        } finally {
            app.close()
        }
    }

    private suspend fun openContainer(): Pair<Long, String> {
        val containerId = app.container()
        app.note(NotePlace.Container(containerId), "Titre", "le texte du coffre")
        app.encrypt(containerId)
        return containerId to checkNotNull(app.database.sealedDao().container(containerId)).uuid
    }

    @Test
    fun theContainersLockAfterTheTimeAwayFiveMinutesAtFirst() = runBlocking<Unit> {
        val (_, uuid) = openContainer()
        assertEquals(5, app.vault.lockAfterMinutes)
        app.nowMillis = 1_000_000
        app.vault.wentAway()
        app.nowMillis = 1_000_000 + 4 * 60_000
        app.vault.cameBack()
        delay(200)
        assertTrue(app.vault.isOpen(uuid), "4 minutes away leave it open")

        app.vault.wentAway()
        app.nowMillis = checkNotNull(app.nowMillis) + 5 * 60_000
        app.vault.cameBack()
        waitUntil { !app.vault.isOpen(uuid) }

        // « À la fermeture »: only the app's end
        app.unlock(checkNotNull(app.database.sealedDao().containerByUuid(uuid)).id)
        app.vault.lockAfterMinutes = 0
        assertEquals(0, app.settings.int("containers.lockAfterMinutes"))
        app.vault.wentAway()
        app.nowMillis = checkNotNull(app.nowMillis) + 60 * 60_000
        app.vault.cameBack()
        delay(200)
        assertTrue(app.vault.isOpen(uuid))
        app.vault.lockAfterMinutes = 7
        assertEquals(0, app.vault.lockAfterMinutes, "a count Réglages does not offer is not kept")
    }

    @Test
    fun theClipboardIsEmptiedAtTheLockWhenItHoldsATextOfTheContainer() = runBlocking<Unit> {
        val (containerId, _) = openContainer()
        app.clipboard.copied = "texte du co"
        app.vault.lock(containerId)
        assertNull(app.clipboard.copied)

        app.unlock(containerId)
        app.clipboard.copied = "rien du coffre"
        app.vault.lock(containerId)
        assertEquals("rien du coffre", app.clipboard.copied)
    }

    @Test
    fun theListenersHearTheLockBeforeAndAfterTheKeyGoesWithTheRowsOfTheContainer() = runBlocking<Unit> {
        val (containerId, uuid) = openContainer()
        val folderId = app.folder("Dossier", containerId)
        val heard = mutableListOf<String>()
        val stopBefore = app.vault.onLock(beforeTheKeyGoes = true) { heard += "before ${app.vault.isOpen(it.uuid)} ${it.folderIds}" }
        val stopAfter = app.vault.onLock { heard += "after ${app.vault.isOpen(it.uuid)} ${it.noteIds.size}" }
        app.vault.lock(containerId)
        assertEquals(listOf("before true [$folderId]", "after false 1"), heard)

        stopBefore()
        stopAfter()
        app.unlock(containerId)
        app.vault.lock(containerId)
        assertEquals(2, heard.size)
        assertFalse(app.vault.isOpen(uuid))
    }

    @Test
    fun lockAllLocksEveryOpenContainerAsTheAppLockDoes() = runBlocking<Unit> {
        val (first, firstUuid) = openContainer()
        val (second, secondUuid) = openContainer()
        app.session.openNote(app.repository.getNotesDirectlyInContainerFlow(second).first().single().id)
        val bufferId = app.session.editorStateFlow.value.bufferId
        app.session.edit(bufferId, EditKind.EditorKeys) { it.copy(text = it.text + " tapé") }
        app.vault.lockAll()
        assertFalse(app.vault.isOpen(firstUuid))
        assertFalse(app.vault.isOpen(secondUuid))
        assertNull(app.session.editorStateFlow.value.noteId)
        app.unlock(second)
        assertEquals("le texte du coffre tapé", app.editorText())
        assertFalse(app.vault.isOpen(firstUuid))
        assertTrue(first != second)
    }

    // A full disk at the lock: the note's text cannot be sealed, so the container stays open with
    // the note and its text in the editor; the next lock, the disk back, seals it
    @Test
    fun aLockWhoseSaveFailsLeavesTheContainerOpenAndTheTextInTheEditor() = runBlocking<Unit> {
        val (containerId, uuid) = openContainer()
        val noteId = app.repository.getNotesDirectlyInContainerFlow(containerId).first().single().id
        app.session.openNote(noteId)
        app.session.edit(app.session.editorStateFlow.value.bufferId, EditKind.EditorKeys) { it.copy(text = it.text + " tapé") }
        app.database.useWriterConnection { connection ->
            connection.usePrepared("CREATE TRIGGER fullDisk BEFORE UPDATE ON note WHEN NEW.id = $noteId BEGIN SELECT RAISE(ABORT, 'disk full'); END") { it.step() }
        }

        assertFalse(app.vault.lock(containerId))
        assertTrue(app.vault.isOpen(uuid))
        assertEquals(noteId, app.session.editorStateFlow.value.noteId)
        assertEquals("le texte du coffre tapé", app.editorText())

        app.database.useWriterConnection { connection -> connection.usePrepared("DROP TRIGGER fullDisk") { it.step() } }
        assertTrue(app.vault.lock(containerId))
        app.unlock(containerId)
        assertEquals("le texte du coffre tapé", app.repository.getNoteById(noteId).first()?.content)
    }

    // A crash in the middle of the files' job, both ways: a plain copy left beside its sealed one,
    // a file whose sealed copy was never written. The next unlock finishes the job
    @Test
    fun theFilesJobOfTheNextUnlockFinishesWhatACrashLeft() = runBlocking<Unit> {
        val containerId = app.container()
        val names = (1..3).map { com.melanoxy.noteelus.data.services.storageFileName("f$it.txt") }
        names.forEachIndexed { i, name -> java.io.File(app.folder, name).writeText("fichier $i") }
        app.note(NotePlace.Container(containerId), "Titre", names.joinToString("\n") { "![f]($it)" })
        app.encrypt(containerId)
        val uuid = checkNotNull(app.database.sealedDao().container(containerId)).uuid
        app.vault.filesDone(uuid)
        // The crash, as the disk would show it
        java.io.File(app.folder, names[0]).writeText("fichier 0")
        app.files.delete(checkNotNull(app.files.sealedFile(uuid, names[1])))
        java.io.File(app.folder, names[1]).writeText("fichier 1")

        app.vault.lock(containerId)
        app.unlock(containerId)
        app.vault.filesDone(uuid)
        for ((i, name) in names.withIndex()) {
            assertFalse(java.io.File(app.folder, name).exists(), "the plain copy of $name is left")
            assertEquals("fichier $i", app.vault.openPicture(app.files.shownPath(uuid, name))?.decodeToString())
        }
    }

    private suspend fun waitUntil(condition: () -> Boolean) {
        repeat(100) {
            if (condition()) return
            delay(20)
        }
        assertTrue(condition())
    }
}
