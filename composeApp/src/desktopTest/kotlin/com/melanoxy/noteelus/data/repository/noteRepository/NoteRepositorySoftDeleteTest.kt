package com.melanoxy.noteelus.data.repository.noteRepository

import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection
import androidx.sqlite.SQLiteException
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class NoteRepositorySoftDeleteTest {

    private val database = inMemoryNoteeDatabase()
    private val folderDao = database.folderDao()
    private val noteDao = database.noteDao()
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val repository =
        NoteRepositoryImp(folderDao, noteDao, database.explorerOrderDao(), database.trashDao(), database.containerDao(), applicationScope)

    @AfterTest
    fun closeDatabase() {
        applicationScope.cancel()
        database.close()
    }

    // Far in the past: instants are stored in milliseconds, so a row created now could keep
    // the same updatedInstant after a delete
    private val oldInstant = Instant.fromEpochMilliseconds(1000)

    private suspend fun createFolder(): Long {
        return repository.createFolder(FolderEntity(name = "Folder", updatedInstant = oldInstant))
    }

    private suspend fun createNote(folderId: Long): Long {
        return noteDao.upsert(
            NoteEntity(folderId = folderId, title = "Note", content = "Text", updatedInstant = oldInstant)
        )
    }

    private data class Row(val deletedAt: Long?, val updatedInstant: Long, val content: String?, val name: String)

    // The DAOs hide deleted rows, so the tests look at the table itself
    private suspend fun readRow(table: String, id: Long): Row {
        val content = if (table == "note") "content" else "NULL"
        val name = if (table == "note") "title" else "name"
        return database.useReaderConnection { connection ->
            connection.usePrepared("SELECT deletedAt, updatedInstant, $content, $name FROM $table WHERE id = $id") {
                assertTrue(it.step(), "$table $id has no row")
                Row(
                    deletedAt = if (it.isNull(0)) null else it.getLong(0),
                    updatedInstant = it.getLong(1),
                    content = if (it.isNull(2)) null else it.getText(2),
                    name = it.getText(3),
                )
            }
        }
    }

    private suspend fun noteIdsOf(folderId: Long): List<Long> {
        return repository.getNotesAssociatedWithAFolderFlow(folderId).first().map { it.id }
    }

    @Test
    fun aDeletedNoteVanishesFromEveryRead() = runTest {
        val folderId = createFolder()
        val keptNoteId = createNote(folderId)
        val deletedNoteId = createNote(folderId)

        repository.deleteNote(deletedNoteId)

        assertNull(repository.getNoteById(deletedNoteId).first())
        assertEquals(listOf(keptNoteId), noteIdsOf(folderId))
    }

    @Test
    fun aDeletedFolderVanishesFromEveryRead() = runTest {
        val keptFolderId = createFolder()
        val deletedFolderId = createFolder()

        repository.deleteFolder(deletedFolderId)

        assertNull(repository.getFolderById(deletedFolderId).first())
        assertEquals(listOf(keptFolderId), repository.getAllFoldersFlow().first().map { it.id })
    }

    @Test
    fun deletingAFolderHidesItsNotesAndKeepsTheirRows() = runTest {
        val folderId = createFolder()
        val noteIds = listOf(createNote(folderId), createNote(folderId))

        repository.deleteFolder(folderId)

        assertEquals(emptyList(), noteIdsOf(folderId))
        noteIds.forEach { assertNull(repository.getNoteById(it).first()) }

        val deletedAt = assertNotNull(readRow("folder", folderId).deletedAt)
        noteIds.forEach {
            val note = readRow("note", it)
            assertEquals(deletedAt, note.deletedAt)
            assertEquals("Text", note.content)
        }
    }

    @Test
    fun deletingAFolderLeavesOtherFoldersAlone() = runTest {
        val deletedFolderId = createFolder()
        val keptFolderId = createFolder()
        createNote(deletedFolderId)
        val keptNoteId = createNote(keptFolderId)

        repository.deleteFolder(deletedFolderId)

        assertEquals(listOf(keptNoteId), noteIdsOf(keptFolderId))
        assertNull(readRow("note", keptNoteId).deletedAt)
        assertEquals(oldInstant.toEpochMilliseconds(), readRow("note", keptNoteId).updatedInstant)
    }

    @Test
    fun updatedInstantMovesOnDelete() = runTest {
        val folderId = createFolder()
        val noteOfFolderId = createNote(folderId)
        val otherFolderId = createFolder()
        val noteId = createNote(otherFolderId)

        repository.deleteNote(noteId)
        repository.deleteFolder(folderId)

        listOf(
            readRow("note", noteId),
            readRow("note", noteOfFolderId),
            readRow("folder", folderId),
        ).forEach {
            assertTrue(it.updatedInstant > oldInstant.toEpochMilliseconds())
            assertEquals(it.deletedAt, it.updatedInstant)
        }
    }

    @Test
    fun aNoteDeletedEarlierKeepsItsDateWhenItsFolderIsDeleted() = runTest {
        val folderId = createFolder()
        val deletedEarlierNoteId = createNote(folderId)
        val noteId = createNote(folderId)

        noteDao.softDelete(deletedEarlierNoteId, deletedInstant = 2000)
        folderDao.softDelete(folderId, deletedInstant = 3000)

        assertEquals(2000, readRow("note", deletedEarlierNoteId).deletedAt)
        assertEquals(3000, readRow("note", noteId).deletedAt)
    }

    @Test
    fun aFailedFolderDeleteLeavesItsNotesUntouched() = runTest {
        val folderId = createFolder()
        val noteId = createNote(folderId)
        database.useWriterConnection { connection ->
            connection.usePrepared("CREATE TRIGGER refuse_folder_update BEFORE UPDATE ON folder BEGIN SELECT RAISE(ABORT, 'refused'); END") {
                it.step()
            }
        }

        assertFailsWith<SQLiteException> { folderDao.softDelete(folderId, deletedInstant = 2000) }

        assertNull(readRow("note", noteId).deletedAt)
        assertEquals(listOf(noteId), noteIdsOf(folderId))
    }

    @Test
    fun theNewNoteTitleOnlyCountsLiveNotes() = runTest {
        val folderId = createFolder()
        repository.createNewNote(folderId)
        val deletedNoteId = repository.createNewNote(folderId)

        repository.deleteNote(deletedNoteId)
        val newNoteId = repository.createNewNote(folderId)

        assertEquals("Note 2", repository.getNoteById(newNoteId).first()?.title)
    }

    @Test
    fun aLateAutosaveLeavesADeletedNoteAlone() = runTest {
        val folderId = createFolder()
        val noteId = createNote(folderId)
        repository.deleteNote(noteId)
        val deleted = readRow("note", noteId)

        noteDao.updateContentNote(noteId, "Typed too late", updatedInstant = 9_000_000_000_000)

        assertEquals(deleted, readRow("note", noteId))
    }

    // Deleted long ago, so that a rename landing on the row would show in its updatedInstant
    @Test
    fun renamingADeletedNoteChangesNothing() = runTest {
        val folderId = createFolder()
        val noteId = createNote(folderId)
        noteDao.softDelete(noteId, deletedInstant = 2000)
        val deleted = readRow("note", noteId)

        repository.renameNote(noteId, "New title")

        assertEquals(deleted, readRow("note", noteId))
    }

    @Test
    fun renamingADeletedFolderChangesNothing() = runTest {
        val folderId = createFolder()
        folderDao.softDelete(folderId, deletedInstant = 2000)
        val deleted = readRow("folder", folderId)

        repository.renameFolder(folderId, "New name")

        assertEquals(deleted, readRow("folder", folderId))
    }

    @Test
    fun anOpenListDropsANoteAsSoonAsItIsDeleted() = runTest {
        val folderId = createFolder()
        val noteId = createNote(folderId)
        createNote(folderId)
        val listIsOpen = CompletableDeferred<Unit>()
        val listWithoutTheNote = async {
            repository.getNotesAssociatedWithAFolderFlow(folderId)
                .onEach { listIsOpen.complete(Unit) }
                .first { notes -> notes.none { it.id == noteId } }
        }
        listIsOpen.await()

        repository.deleteNote(noteId)

        assertEquals(1, listWithoutTheNote.await().size)
    }
}
