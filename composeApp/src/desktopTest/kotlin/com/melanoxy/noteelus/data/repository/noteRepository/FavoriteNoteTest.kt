package com.melanoxy.noteelus.data.repository.noteRepository

import androidx.room3.useReaderConnection
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.MoveDirection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

// Favori (decision 1A): a flag on the note, kept on this device like the whole database
class FavoriteNoteTest {

    private val database = inMemoryNoteeDatabase()
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val repository = NoteRepositoryImp(database.folderDao(), database.noteDao(), database.explorerOrderDao(), database.trashDao(), database.containerDao(), applicationScope)

    @AfterTest
    fun closeDatabase() {
        applicationScope.cancel()
        database.close()
    }

    // Far in the past, so that a write made now would show
    private val oldInstant = Instant.fromEpochMilliseconds(1000)

    private suspend fun folder(name: String): Long {
        return repository.createFolder(FolderEntity(name = name))
    }

    private suspend fun note(folderId: Long, title: String): Long {
        return database.noteDao().insertLast(NoteEntity(folderId = folderId, title = title, content = "", updatedInstant = oldInstant))
    }

    private suspend fun favoriteTitles(): List<String> {
        return repository.getFavoriteNotesFlow().first().map { it.title }
    }

    @Test
    fun aNoteIsMadeFavoriteAndBackAgain() = runTest {
        val noteId = note(folder("Folder"), "Note")

        repository.setFavorite(noteId, isFavorite = true)
        assertEquals(listOf("Note"), favoriteTitles())
        assertEquals(true, repository.getNoteById(noteId).first()?.isFavorite)

        repository.setFavorite(noteId, isFavorite = false)
        assertEquals(emptyList(), favoriteTitles())
        assertEquals(false, repository.getNoteById(noteId).first()?.isFavorite)
    }

    @Test
    fun theFavoritesOfEveryFolderComeInTheExplorerOrder() = runTest {
        val first = folder("First")
        val second = folder("Second")
        val a = note(first, "a")
        note(first, "not a favorite")
        val b = note(first, "b")
        val c = note(second, "c")
        listOf(c, b, a).forEach { repository.setFavorite(it, isFavorite = true) }
        assertEquals(listOf("a", "b", "c"), favoriteTitles())

        repository.moveFolder(second, MoveDirection.Up)

        assertEquals(listOf("c", "a", "b"), favoriteTitles())
    }

    @Test
    fun aDeletedNoteIsNoFavorite() = runTest {
        val kept = folder("Kept")
        val deletedFolder = folder("Deleted")
        val deletedNote = note(kept, "Deleted note")
        val inDeletedFolder = note(deletedFolder, "In the deleted folder")
        note(kept, "Kept note").also { repository.setFavorite(it, isFavorite = true) }
        repository.setFavorite(deletedNote, isFavorite = true)
        repository.setFavorite(inDeletedFolder, isFavorite = true)

        repository.deleteNote(deletedNote)
        repository.deleteFolder(deletedFolder)
        val laterNote = note(kept, "Later").also { repository.deleteNote(it) }
        repository.setFavorite(laterNote, isFavorite = true)

        assertEquals(listOf("Kept note"), favoriteTitles())
        val laterIsFavorite = database.useReaderConnection { connection ->
            connection.usePrepared("SELECT isFavorite FROM note WHERE id = $laterNote") {
                assertTrue(it.step())
                it.getLong(0)
            }
        }
        assertEquals(0, laterIsFavorite, "a deleted note cannot become a favorite")
    }

    // Favourites stay on this device: sync reads a new updatedInstant as an edit
    @Test
    fun aFavoriteIsNoEdit() = runTest {
        val noteId = note(folder("Folder"), "Note")

        repository.setFavorite(noteId, isFavorite = true)

        assertEquals(oldInstant, repository.getNoteById(noteId).first()?.updatedInstant)
    }
}
