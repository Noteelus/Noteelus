package com.melanoxy.noteelus.core.database

import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class NoteeDatabaseTest {

    private val database = inMemoryNoteeDatabase()
    private val folderDao = database.folderDao()
    private val noteDao = database.noteDao()

    @AfterTest
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun aFolderIsWrittenAndReadBack() = runTest {
        val folderId = folderDao.upsert(FolderEntity(name = "Work"))

        val folder = assertNotNull(folderDao.getFolderById(folderId).first())
        assertEquals("Work", folder.name)
        assertNull(folder.deletedAt)
    }

    @Test
    fun foldersGetDistinctUuids() = runTest {
        val first = folderDao.upsert(FolderEntity(name = "First"))
        val second = folderDao.upsert(FolderEntity(name = "Second"))

        assertNotEquals(
            assertNotNull(folderDao.getFolderById(first).first()).uuid,
            assertNotNull(folderDao.getFolderById(second).first()).uuid,
        )
    }

    @Test
    fun notesGetDistinctUuids() = runTest {
        val folderId = folderDao.upsert(FolderEntity(name = "Folder"))
        val first = noteDao.upsert(NoteEntity(folderId = folderId, title = "First", content = ""))
        val second = noteDao.upsert(NoteEntity(folderId = folderId, title = "Second", content = ""))

        assertNotEquals(
            assertNotNull(noteDao.getNoteById(first).first()).uuid,
            assertNotNull(noteDao.getNoteById(second).first()).uuid,
        )
    }

    @Test
    fun renamingThroughUpsertKeepsTheUuid() = runTest {
        val folderId = folderDao.upsert(FolderEntity(name = "Before"))
        val folder = assertNotNull(folderDao.getFolderById(folderId).first())

        folderDao.upsert(folder.copy(name = "After"))

        val renamed = assertNotNull(folderDao.getFolderById(folderId).first())
        assertEquals("After", renamed.name)
        assertEquals(folder.uuid, renamed.uuid)
    }
}
