package com.melanoxy.noteelus.data.notes.vault

import androidx.room3.useWriterConnection
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.core.database.model.MoveDirection
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.SortMode
import com.melanoxy.noteelus.testing.data.VaultFixture
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// What the repository does with the rows of encrypted containers beside plain ones: the Corbeille's
// lines, the order frozen by a move, and a new note's turn
class SealedRowsInTheRepositoryTest {

    private val app = VaultFixture()

    @AfterTest
    fun close() = app.close()

    private suspend fun sql(statement: String) = app.database.useWriterConnection { connection -> connection.usePrepared(statement) { it.step() } }

    @Test
    fun theTrashOpensTheSealedNotesOfOpenContainersAndLeavesOutTheLocked() = runBlocking<Unit> {
        val open = app.container("Ouvert")
        val locked = app.container("Verrouillé")
        val openFolder = app.folder("Dossier ouvert", open)
        val plainFolder = app.folder("Clair", null)
        val notes = listOf(
            app.note(NotePlace.Folder(openFolder), "Dans le dossier", "a"),
            app.note(NotePlace.Container(open), "Dans le conteneur", "b"),
            app.note(NotePlace.Container(locked), "Cachée", "c"),
            app.note(NotePlace.Folder(plainFolder), "", "d"),
            app.note(NotePlace.Folder(plainFolder), "Claire", "e"),
        )
        app.encrypt(open)
        app.encrypt(locked)
        notes.forEach { app.repository.deleteNote(it) }
        assertTrue(app.vault.lock(locked))

        val lines = app.repository.getTrashFlow().first().associate { it.noteId to (it.title to it.folderName) }

        assertEquals(
            mapOf(
                notes[0] to ("Dans le dossier" to "Dossier ouvert"),
                notes[1] to ("Dans le conteneur" to null),
                notes[3] to ("" to "Clair"),
                notes[4] to ("Claire" to "Clair"),
            ),
            lines,
        )
    }

    @Test
    fun aMoveUnderASortFreezesTheOrderShownWholeOrNotAtAll() = runBlocking<Unit> {
        val containerId = app.container()
        val ids = listOf("C", "A", "B").associateWith { app.note(NotePlace.Container(containerId), it, "texte") }
        app.encrypt(containerId)
        app.database.userPreferencesDao().upsert(UserPreferencesEntity(sortMode = SortMode.Name))
        suspend fun positions() = ids.mapValues { (_, id) -> app.row(id)?.position }
        val before = positions()

        // Its last write refused, as by a kill on the way: no position stays
        sql("CREATE TRIGGER refused BEFORE UPDATE OF sortMode ON userPreferences BEGIN SELECT RAISE(ABORT, 'refused'); END")
        assertTrue(runCatching { app.repository.moveNote(ids.getValue("A"), MoveDirection.Down) }.isFailure)
        assertEquals(before, positions())
        sql("DROP TRIGGER refused")

        assertTrue(app.repository.moveNote(ids.getValue("A"), MoveDirection.Down))
        assertEquals(mapOf<String, Int?>("C" to 2, "A" to 1, "B" to 0), positions())
    }

    // Drive merges two encryptions of a container in the session's order and its key changes there
    @Test
    fun aNewSealedNoteWaitsItsTurnInTheSessionsOrder() = runBlocking<Unit> {
        val containerId = app.container()
        app.encrypt(containerId)
        val isHeld = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val holding = launch {
            app.session.holdForDrive {
                isHeld.complete(Unit)
                release.await()
            }
        }
        isHeld.await()
        val created = async { app.note(NotePlace.Container(containerId), "Nouvelle", "texte") }
        delay(200)
        assertFalse(created.isCompleted)
        release.complete(Unit)
        holding.join()
        assertEquals("texte", app.repository.getNoteById(withTimeout(5_000) { created.await() }).first()?.content)
    }
}
