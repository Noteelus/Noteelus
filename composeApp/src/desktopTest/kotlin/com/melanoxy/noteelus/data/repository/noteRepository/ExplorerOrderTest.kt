package com.melanoxy.noteelus.data.repository.noteRepository

import androidx.compose.ui.text.input.TextFieldValue
import androidx.room3.useWriterConnection
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.local.domain.model.MoveDirection
import com.melanoxy.noteelus.data.local.domain.model.SortMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

// The manual order of the explorer: where new rows go, and how Monter and Descendre change it
class ExplorerOrderTest {

    private val database = inMemoryNoteeDatabase()
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val repository = NoteRepositoryImp(database.folderDao(), database.noteDao(), database.explorerOrderDao(), database.trashDao(), database.containerDao(), applicationScope)
    private val session = repository.noteEditorSession

    @AfterTest
    fun closeDatabase() {
        applicationScope.cancel()
        database.close()
    }

    // The positions a move leaves, written by hand
    private suspend fun setOrder(table: String, vararg ids: Long) {
        database.useWriterConnection { connection ->
            ids.forEachIndexed { position, id ->
                connection.usePrepared("UPDATE $table SET position = $position WHERE id = $id") { it.step() }
            }
        }
    }

    private suspend fun folderNames(): List<String> {
        return repository.getAllFoldersFlow().first().map { it.name }
    }

    private suspend fun noteTitles(folderId: Long): List<String> {
        return repository.getNotesAssociatedWithAFolderFlow(folderId).first().map { it.title }
    }

    @Test
    fun aNewFolderComesLast() = runTest {
        val first = repository.createFolder(FolderEntity(name = "First"))
        val second = repository.createFolder(FolderEntity(name = "Second"))
        setOrder("folder", second, first)

        repository.createFolder(FolderEntity(name = "Third"))

        assertEquals(listOf("Second", "First", "Third"), folderNames())
    }

    @Test
    fun aNewNoteComesLast() = runTest {
        val folderId = repository.createFolder(FolderEntity(name = "Folder"))
        val first = repository.createNewNote(folderId)
        val second = repository.createNewNote(folderId)
        setOrder("note", second, first)

        repository.createNewNote(folderId)

        assertEquals(listOf("Note 2", "Note 1", "Note 3"), noteTitles(folderId))
    }

    @Test
    fun aDraftAndAnImportComeLast() = runTest {
        val folderId = repository.createFolder(FolderEntity(name = "Folder"))
        val first = repository.createNewNote(folderId)
        val second = repository.createNewNote(folderId)
        setOrder("note", second, first)
        session.selectFolder(repository.createFolder(FolderEntity(name = "Empty")))
        session.edit(session.editorStateFlow.value.bufferId) { TextFieldValue("Draft") }

        repository.createNewNote(folderId) // the draft becomes the new note
        repository.importNotes(folderId, listOf("Imported" to "Text"))

        assertEquals(listOf("Note 2", "Note 1", "Note 3", "Imported"), noteTitles(folderId))
    }

    // ---- MOVE ----

    // Far in the past, so that a write made now would show
    private val oldInstant = Instant.fromEpochMilliseconds(1000)

    private suspend fun folder(name: String, created: Long = 0): Long {
        return repository.createFolder(
            FolderEntity(name = name, creationInstant = Instant.fromEpochMilliseconds(created), updatedInstant = oldInstant)
        )
    }

    private suspend fun note(folderId: Long, title: String, created: Long = 0): Long {
        return database.noteDao().insertLast(
            NoteEntity(folderId = folderId, title = title, content = "", creationInstant = Instant.fromEpochMilliseconds(created), updatedInstant = oldInstant)
        )
    }

    private suspend fun sortBy(sortMode: SortMode) {
        database.userPreferencesDao().upsert(UserPreferencesEntity(sortMode = sortMode))
    }

    private suspend fun sortMode(): SortMode? {
        return database.userPreferencesDao().getUserPreferences().first()?.sortMode
    }

    @Test
    fun aNoteSwapsWithItsNeighbour() = runTest {
        val folderId = folder("Folder")
        val a = note(folderId, "a")
        val b = note(folderId, "b")
        val c = note(folderId, "c")

        assertTrue(repository.moveNote(b, MoveDirection.Up))
        assertEquals(listOf("b", "a", "c"), noteTitles(folderId))
        assertTrue(repository.moveNote(a, MoveDirection.Down))
        assertEquals(listOf("b", "c", "a"), noteTitles(folderId))
        assertTrue(repository.moveNote(c, MoveDirection.Down))
        assertEquals(listOf("b", "a", "c"), noteTitles(folderId))
    }

    @Test
    fun aFolderSwapsWithItsNeighbour() = runTest {
        val first = folder("First")
        folder("Second")

        assertTrue(repository.moveFolder(first, MoveDirection.Down))

        assertEquals(listOf("Second", "First"), folderNames())
    }

    @Test
    fun nothingMovesPastTheTopOrTheBottom() = runTest {
        val first = folder("First")
        val last = folder("Last")
        val a = note(first, "a")
        val b = note(first, "b")

        assertFalse(repository.moveFolder(first, MoveDirection.Up))
        assertFalse(repository.moveFolder(last, MoveDirection.Down))
        assertFalse(repository.moveNote(a, MoveDirection.Up))
        assertFalse(repository.moveNote(b, MoveDirection.Down))

        assertEquals(listOf("First", "Last"), folderNames())
        assertEquals(listOf("a", "b"), noteTitles(first))
    }

    @Test
    fun aDeletedRowIsNoNeighbour() = runTest {
        val folderId = folder("Folder")
        note(folderId, "a")
        val b = note(folderId, "b")
        val c = note(folderId, "c")
        val deletedFolder = folder("Deleted")
        val last = folder("Last")
        repository.deleteNote(b)
        repository.deleteFolder(deletedFolder)

        assertTrue(repository.moveNote(c, MoveDirection.Up))
        assertTrue(repository.moveFolder(last, MoveDirection.Up))

        assertEquals(listOf("c", "a"), noteTitles(folderId))
        assertEquals(listOf("Last", "Folder"), folderNames())
        assertFalse(repository.moveNote(b, MoveDirection.Up), "a deleted note does not move")
        assertFalse(repository.moveFolder(deletedFolder, MoveDirection.Up), "a deleted folder does not move")
    }

    // Order and favourites are this device's own: sync reads a new updatedInstant as an edit
    @Test
    fun aMoveIsNoEdit() = runTest {
        val folderId = folder("Folder")
        folder("Other")
        note(folderId, "a")
        val b = note(folderId, "b")

        repository.moveNote(b, MoveDirection.Up)
        repository.moveFolder(folderId, MoveDirection.Down)

        assertEquals(listOf(oldInstant, oldInstant), repository.getAllFoldersFlow().first().map { it.updatedInstant })
        assertEquals(listOf(oldInstant, oldInstant), repository.getNotesAssociatedWithAFolderFlow(folderId).first().map { it.updatedInstant })
    }

    // Decision 5A: Monter or Descendre fixes the order shown, of every row and not only the
    // moved one's, and leaves Nom and Date
    @Test
    fun aMoveInNameOrderFreezesWhatIsShown() = runTest {
        val zeta = folder("Zeta")
        val alpha = folder("alpha")
        val b = note(zeta, "b")
        note(zeta, "A")
        note(alpha, "d")
        note(alpha, "C")
        sortBy(SortMode.Name)

        assertTrue(repository.moveNote(b, MoveDirection.Up))

        assertEquals(SortMode.Manual, sortMode())
        assertEquals(listOf("alpha", "Zeta"), folderNames())
        assertEquals(listOf("C", "d"), noteTitles(alpha))
        assertEquals(listOf("b", "A"), noteTitles(zeta))
    }

    @Test
    fun aMoveInDateOrderFreezesWhatIsShown() = runTest {
        val old = folder("Old", created = 1000)
        val new = folder("New", created = 3000)
        folder("Mid", created = 2000)
        note(new, "first", created = 1000)
        note(new, "second", created = 2000)
        sortBy(SortMode.Date)

        assertTrue(repository.moveFolder(old, MoveDirection.Up))

        assertEquals(SortMode.Manual, sortMode())
        assertEquals(listOf("New", "Old", "Mid"), folderNames())
        assertEquals(listOf("second", "first"), noteTitles(new))
    }

    @Test
    fun aMoveAtTheEndKeepsTheSort() = runTest {
        val alpha = folder("alpha")
        folder("Zeta")
        sortBy(SortMode.Name)

        assertFalse(repository.moveFolder(alpha, MoveDirection.Up))

        assertEquals(SortMode.Name, sortMode())
    }
}
