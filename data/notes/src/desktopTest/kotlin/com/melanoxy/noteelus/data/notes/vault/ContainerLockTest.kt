package com.melanoxy.noteelus.data.notes.vault

import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.data.notes.repository.noteRepository.EditKind
import androidx.room3.useWriterConnection
import com.melanoxy.noteelus.testing.data.PASSWORD
import com.melanoxy.noteelus.testing.data.VaultFixture
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
    fun theClipboardIsEmptiedOfATextReadInAPictureOfTheContainerToo() = runBlocking<Unit> {
        val (containerId, uuid) = openContainer()
        val noteId = app.repository.getNotesDirectlyInContainerFlow(containerId).first().single().id
        val stored = checkNotNull(app.vault.sealNewFile(noteId, "badge.png", ByteArray(10)))
        // Read and copied, and in no note
        app.vault.rememberTextOfPicture(checkNotNull(app.vault.shownPathOf(uuid, stored)), "Portail : 4711\nCave : 0815")
        app.clipboard.copied = "Cave : 0815"
        app.vault.lock(containerId)
        assertNull(app.clipboard.copied)

        // A picture of another place is not the container's
        app.unlock(containerId)
        app.vault.rememberTextOfPicture("/ailleurs/ticket.png", "Pain 1,20")
        app.clipboard.copied = "Pain 1,20"
        app.vault.lock(containerId)
        assertEquals("Pain 1,20", app.clipboard.copied)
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

    // Behind the app lock nothing asks for a lock again: one that could not save its note is tried
    // again by itself until it is made, so that the key does not stay for as long as the app is locked
    @Test
    fun behindTheAppLockALockThatCouldNotSaveIsTriedAgainUntilItIsMade() = runBlocking<Unit> {
        val (containerId, uuid) = openContainer()
        val noteId = app.repository.getNotesDirectlyInContainerFlow(containerId).first().single().id
        app.session.openNote(noteId)
        app.session.edit(app.session.editorStateFlow.value.bufferId, EditKind.EditorKeys) { it.copy(text = it.text + " tapé") }
        app.database.useWriterConnection { connection ->
            connection.usePrepared("CREATE TRIGGER fullDisk BEFORE UPDATE ON note WHEN NEW.id = $noteId BEGIN SELECT RAISE(ABORT, 'disk full'); END") { it.step() }
        }

        val locking = app.scope.launch { app.vault.lockAllUntilLocked(retryMillis = 50) }
        delay(400)
        assertTrue(app.vault.isOpen(uuid), "the text could not be sealed: the key stays")
        assertEquals("le texte du coffre tapé", app.editorText())
        app.database.useWriterConnection { connection -> connection.usePrepared("DROP TRIGGER fullDisk") { it.step() } }
        locking.join()
        assertFalse(app.vault.isOpen(uuid))
        app.unlock(containerId)
        assertEquals("le texte du coffre tapé", app.repository.getNoteById(noteId).first()?.content)
    }

    // A crash in the middle of the files' job, both ways: a plain copy left beside its sealed one,
    // a file whose sealed copy was never written. The next unlock finishes the job
    @Test
    fun theFilesJobOfTheNextUnlockFinishesWhatACrashLeft() = runBlocking<Unit> {
        val containerId = app.container()
        val names = (1..3).map { com.melanoxy.noteelus.core.platform.storageFileName("f$it.txt") }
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

    // The away timer's lock is cancelled when the owner comes back as it fires (cameBack), and a
    // screen that asked for a lock may go: the session zeroes the key in its own scope whatever
    // happens to the caller, so the lock finishes too, or the opened files, Coil's pictures, the
    // dialog and the selection would outlive the key
    @Test
    fun aLockWhoseCallerIsCancelledHalfWayStillFinishes() = runBlocking<Unit> {
        val (containerId, uuid) = openContainer()
        val noteId = app.repository.getNotesDirectlyInContainerFlow(containerId).first().single().id
        val stored = checkNotNull(app.vault.sealNewFile(noteId, "son.mp3", ByteArray(10)))
        val opened = java.io.File(checkNotNull(app.vault.openedCopyOf(checkNotNull(app.vault.shownPathOf(uuid, stored)))))
        assertTrue(opened.exists())
        // The note open with a key typed, as when the timer fires: the session then has a save to wait for
        app.session.openNote(noteId)
        app.session.edit(app.session.editorStateFlow.value.bufferId, EditKind.EditorKeys) { it.copy(text = it.text + " tapé") }
        val reached = kotlinx.coroutines.CompletableDeferred<Unit>()
        val goOn = kotlinx.coroutines.CompletableDeferred<Unit>()
        val heard = java.util.concurrent.CopyOnWriteArrayList<String>()
        app.vault.onLock(beforeTheKeyGoes = true) {
            reached.complete(Unit)
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { goOn.await() }
        }
        app.vault.onLock { heard += "after" }

        val caller = app.scope.launch { app.vault.lock(containerId) }
        reached.await()
        caller.cancel()
        goOn.complete(Unit)
        caller.join()

        waitUntil { !app.vault.isOpen(uuid) }
        assertEquals(listOf("after"), heard.toList(), "what closes after the key was not told")
        assertFalse(opened.exists(), "the opened copy outlived the key")
        assertNull(app.session.editorStateFlow.value.noteId)
        // And the container is not left half locked: it opens again, its note with it and the key typed
        app.unlock(containerId)
        assertEquals("le texte du coffre tapé", app.repository.getNoteById(noteId).first()?.content)
        assertEquals("le texte du coffre tapé", app.editorText(), "the note the lock left is not opened again")
    }

    // What the vault keeps in memory, read behind its back: the key's bytes are zeroed, not only
    // dropped, and the titles and names it had opened for the explorer go with it (§4)
    @Suppress("UNCHECKED_CAST")
    private fun <T> kept(name: String): T =
        ContainerVault::class.java.getDeclaredField(name).apply { isAccessible = true }.get(app.vault) as T

    @Test
    fun atTheLockTheKeyIsZeroedAndTheOpenedHeadsLeaveTheMemory() = runBlocking<Unit> {
        val (containerId, uuid) = openContainer()
        app.folder("Dossier", containerId)
        assertEquals("Titre", app.liveTree().containers.single().notes.single().title)
        val keys: Map<String, com.melanoxy.noteelus.core.crypto.ContainerKey> = kept("keys")
        val heads: Map<String, Any> = kept("heads")
        val key = checkNotNull(keys[uuid])
        assertFalse(key.isWiped)
        assertEquals(2, heads.size, "the note's head and the folder's are kept while it is open")

        app.vault.lock(containerId)
        assertTrue(key.isWiped, "the key was dropped with its bytes whole")
        assertTrue(keys.isEmpty())
        assertTrue(heads.isEmpty(), "a title or a name stayed in memory after the lock")

        // The same when the encryption is removed
        app.unlock(containerId)
        app.liveTree()
        val again = checkNotNull(keys[uuid])
        assertEquals(VaultAnswer.Done, app.vault.removeEncryption(containerId, PASSWORD.toCharArray()))
        assertTrue(again.isWiped)
        assertTrue(heads.isEmpty())
    }

    // The pane copies the text as shown: no mark, a bullet for a dash, other line ends. The lock
    // still knows it for a text of the container
    @Test
    fun theClipboardIsEmptiedOfWhatThePaneCopiedWithItsMarksGone() = runBlocking<Unit> {
        val containerId = app.container()
        app.note(NotePlace.Container(containerId), "Titre", "Le **mot de passe** du wifi\n\n- est `cactus-42`\n")
        app.encrypt(containerId)
        app.clipboard.copied = "mot de passe du wifi\n• est cactus-42"
        app.vault.lock(containerId)
        assertNull(app.clipboard.copied)
    }

    private suspend fun waitUntil(condition: () -> Boolean) {
        repeat(100) {
            if (condition()) return
            delay(20)
        }
        assertTrue(condition())
    }
}
