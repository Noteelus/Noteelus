package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import com.melanoxy.noteelus.data.local.dao.FolderDao
import com.melanoxy.noteelus.data.local.dao.NoteDao
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerElement
import com.melanoxy.noteelus.ui.components.fileTree.FolderElement
import com.melanoxy.noteelus.ui.components.fileTree.NoteElement
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// The rename of the explorer, from the pencil to the database. It must write the name alone: a
// row read first and written back whole undoes what was saved or deleted in between
class ExplorerRenameTest {

    // What a read of the row gets once set: the row as it was before the last write, as if the
    // read had come just before that write
    @Volatile
    private var noteReadEarlier: NoteEntity? = null

    @Volatile
    private var folderReadEarlier: FolderEntity? = null

    // A rename that changes nothing is done too, once it has written
    private val folderWrites = AtomicInteger()

    private val app = EditorTestApp(
        autosaveDebounceMillis = 60_000, // only the save the test asks for writes the text
        repositoryNoteDao = { noteDao ->
            object : NoteDao by noteDao {
                override fun getNoteById(id: Long): Flow<NoteEntity?> {
                    return noteReadEarlier?.let { flowOf(it) } ?: noteDao.getNoteById(id)
                }
            }
        },
        repositoryFolderDao = { folderDao ->
            object : FolderDao by folderDao {
                override fun getFolderById(id: Long): Flow<FolderEntity?> {
                    return folderReadEarlier?.let { flowOf(it) } ?: folderDao.getFolderById(id)
                }

                override suspend fun upsert(folderEntity: FolderEntity): Long {
                    return folderDao.upsert(folderEntity).also { folderWrites.incrementAndGet() }
                }

                override suspend fun rename(folderId: Long, name: String, updatedInstant: Long) {
                    folderDao.rename(folderId, name, updatedInstant)
                    folderWrites.incrementAndGet()
                }
            }
        },
    )

    @AfterTest
    fun closeApp() {
        app.close()
    }

    // The dialog's field starts with the name of the highlighted element, so a highlight that
    // carries the new name stands for typing it
    private fun rename(element: ExplorerElement) {
        app.ui {
            app.sharedComponentViewModel.onActionClick(ActionBarAction.ExplorerHighlightChanged(element))
            app.sharedComponentViewModel.onActionClick(ActionBarAction.EditExplorerSelectedItem)
            app.confirmDialog()
        }
    }

    @Test
    fun aRenameKeepsTheTextSavedAfterTheNoteWasRead() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Old name" to "saved text")
        val note = notes.single()
        app.ui { app.clickNote(folder, note) }
        app.waitForEditorText("saved text")
        app.type("typed text")
        app.noteRepository.noteEditorSession.flush()
        app.waitForDatabaseText(note.id, "typed text")
        noteReadEarlier = note

        rename(NoteElement(note.id, "New name", emptyList(), folder, note))

        app.waitUntil("the note is renamed") { app.liveNotes().single().title == "New name" }
        app.noteRepository.noteEditorSession.flush() // the editor holds nothing it has not saved
        assertEquals("typed text", app.databaseText(note.id))
    }

    @Test
    fun aRenameDoesNotBringBackAFolderDeletedAfterItWasRead() = runBlocking {
        val (folder, _) = app.folder("Folder", "Note" to "text")
        app.noteRepository.deleteFolder(folder.id)
        folderReadEarlier = folder

        rename(FolderElement(folder.id, "New name", emptyList(), folder))

        app.waitUntil("the rename has written") { folderWrites.get() > 0 }
        assertEquals(emptyList(), app.liveFolders())
    }
}
