package com.melanoxy.noteelus.data.repository.noteRepository

import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.services.InMemoryFileStorageManager
import com.melanoxy.noteelus.ui.screens.composition.apiAnswersFileName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

// A note gone for good takes its api answers file with it, by each of the Corbeille's three ways;
// a note still in the Corbeille, or alive, keeps its own
class TrashOwnFilesTest {

    private val database = inMemoryNoteeDatabase()
    private val noteDao = database.noteDao()
    private val folderDao = database.folderDao()
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val storage = InMemoryFileStorageManager()
    private val repository = NoteRepositoryImp(
        folderDao, noteDao, database.explorerOrderDao(), database.trashDao(), database.containerDao(), applicationScope,
        fileStorageManager = storage,
    )

    @AfterTest
    fun close() {
        applicationScope.cancel()
        database.close()
    }

    private suspend fun noteWithAnswers(folderId: Long, title: String, deletedAt: Long?): Long {
        val id = noteDao.insertLast(NoteEntity(folderId = folderId, title = title, content = "", updatedInstant = Instant.fromEpochMilliseconds(1000)))
        if (deletedAt != null) noteDao.softDelete(id, deletedInstant = deletedAt)
        storage.files["${storage.getStoragePath()}/${apiAnswersFileName(id)}"] = "{}".encodeToByteArray()
        return id
    }

    private fun answersLeft(): Set<String> = storage.files.keys.map { it.substringAfterLast('/') }.toSet()

    @Test
    fun eachWayDeletesTheAnswersOfTheNotesItTakesOnly() = runTest {
        val folder = folderDao.insertLast(FolderEntity(name = "Dossier"))
        val alive = noteWithAnswers(folder, "vivante", deletedAt = null)
        val forever = noteWithAnswers(folder, "supprimée", deletedAt = 2000)
        val old = noteWithAnswers(folder, "ancienne", deletedAt = 3000)
        val recent = noteWithAnswers(folder, "récente", deletedAt = 9000)

        // A live note is never deleted for good, nor its file
        repository.deleteNoteForever(alive)
        repository.deleteNoteForever(forever)
        assertEquals(setOf(alive, old, recent).map(::apiAnswersFileName).toSet(), answersLeft())

        repository.emptyTrashDeletedBefore(Instant.fromEpochMilliseconds(5000))
        assertEquals(setOf(alive, recent).map(::apiAnswersFileName).toSet(), answersLeft())

        repository.emptyTrash()
        assertEquals(setOf(apiAnswersFileName(alive)), answersLeft())
    }
}
