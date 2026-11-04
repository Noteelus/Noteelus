package com.melanoxy.noteelus.data.repository.noteRepository

import androidx.compose.ui.text.input.TextFieldValue
import androidx.room3.useWriterConnection
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// The manual order of the explorer: where new rows go
class ExplorerOrderTest {

    private val database = inMemoryNoteeDatabase()
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val repository = NoteRepositoryImp(database.folderDao(), database.noteDao(), applicationScope)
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

        assertEquals(listOf("Notee 2", "Notee 1", "Notee 3"), noteTitles(folderId))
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

        assertEquals(listOf("Notee 2", "Notee 1", "Notee 3", "Imported"), noteTitles(folderId))
    }
}
