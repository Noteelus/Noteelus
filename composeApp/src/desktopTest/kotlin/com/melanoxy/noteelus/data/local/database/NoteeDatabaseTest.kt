package com.melanoxy.noteelus.data.local.database

import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class NoteeDatabaseTest {

    @Test
    fun aFolderIsWrittenAndReadBack() = runTest {
        val database = inMemoryNoteeDatabase()

        val folderId = database.folderDao().upsert(FolderEntity(name = "Work"))

        assertEquals("Work", database.folderDao().getFolderById(folderId).first()?.name)
        database.close()
    }
}
