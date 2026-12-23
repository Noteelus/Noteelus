package com.melanoxy.noteelus.data.repository.noteRepository

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.room3.useReaderConnection
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.TrashedNote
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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

// The Corbeille, on the rows the soft delete keeps
class TrashTest {

    private val database = inMemoryNoteeDatabase()
    private val folderDao = database.folderDao()
    private val noteDao = database.noteDao()
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val repository =
        NoteRepositoryImp(folderDao, noteDao, database.explorerOrderDao(), database.trashDao(), database.containerDao(), applicationScope)
    private val session = repository.noteEditorSession

    @AfterTest
    fun closeDatabase() {
        applicationScope.cancel()
        database.close()
    }

    // Far in the past, so that a write made now shows in updatedInstant
    private val oldInstant = Instant.fromEpochMilliseconds(1000)

    private suspend fun folder(name: String): Long {
        return folderDao.insertLast(FolderEntity(name = name, updatedInstant = oldInstant))
    }

    private suspend fun note(folderId: Long, title: String, content: String = ""): Long {
        return noteDao.insertLast(NoteEntity(folderId = folderId, title = title, content = content, updatedInstant = oldInstant))
    }

    private suspend fun trash(): List<TrashedNote> = repository.getTrashFlow().first()

    private suspend fun trashTitles(): List<String> = trash().map { it.title }

    private suspend fun titlesOf(folderId: Long): List<String> {
        return repository.getNotesAssociatedWithAFolderFlow(folderId).first().map { it.title }
    }

    private suspend fun folderNames(): List<String> = repository.getAllFoldersFlow().first().map { it.name }

    private data class Row(val deletedAt: Long?, val updatedInstant: Long)

    // The DAOs hide deleted rows, so the tests look at the table itself. null for a row gone
    private suspend fun readRow(table: String, id: Long): Row? {
        return database.useReaderConnection { connection ->
            connection.usePrepared("SELECT deletedAt, updatedInstant FROM $table WHERE id = $id") {
                if (it.step()) Row(if (it.isNull(0)) null else it.getLong(0), it.getLong(1)) else null
            }
        }
    }

    private suspend fun rowCount(table: String): Long {
        return database.useReaderConnection { connection ->
            connection.usePrepared("SELECT COUNT(*) FROM $table") {
                it.step()
                it.getLong(0)
            }
        }
    }

    // ---- LIST ----

    @Test
    fun theTrashListsTheDeletedNotesNewestDeletionFirst() = runTest {
        val work = folder("Work")
        val home = folder("Home")
        val first = note(work, "First")
        note(work, "Kept")
        val third = note(work, "Third")
        note(home, "Groceries")
        note(home, "Garden")

        noteDao.softDelete(first, deletedInstant = 2000)
        folderDao.softDelete(home, deletedInstant = 3000) // its two notes at one instant
        noteDao.softDelete(third, deletedInstant = 4000)

        assertEquals(
            listOf(
                TrashedNote(third, "Third", "Work", null, Instant.fromEpochMilliseconds(4000)),
                TrashedNote(third + 2, "Garden", "Home", null, Instant.fromEpochMilliseconds(3000)),
                TrashedNote(third + 1, "Groceries", "Home", null, Instant.fromEpochMilliseconds(3000)),
                TrashedNote(first, "First", "Work", null, Instant.fromEpochMilliseconds(2000)),
            ),
            trash(),
        )
    }

    @Test
    fun anOpenTrashShowsANoteAsSoonAsItIsDeleted() = runTest {
        val folderId = folder("Folder")
        val noteId = note(folderId, "Note")
        val trashIsOpen = CompletableDeferred<Unit>()
        val trashWithTheNote = async {
            repository.getTrashFlow()
                .onEach { trashIsOpen.complete(Unit) }
                .first { it.isNotEmpty() }
        }
        trashIsOpen.await()

        repository.deleteNote(noteId)

        assertEquals(listOf("Note"), trashWithTheNote.await().map { it.title })
    }

    // The queries that leave the locked containers out take every row when there is none to leave:
    // NOT IN () is true, for a note or a folder of the root too, whose container is NULL
    @Test
    fun noContainerToLeaveLeavesNothing() = runTest {
        val dao = database.trashDao()
        val containerId = repository.createContainer("Container")
        val rootFolder = folder("Root")
        val folderInside = folderDao.insertLast(FolderEntity(name = "Inside", containerId = containerId, updatedInstant = oldInstant))
        val ids = listOf(
            note(rootFolder, "In the root folder"),
            note(folderInside, "In a folder of the container"),
            noteDao.insertLast(NoteEntity(folderId = null, containerId = containerId, title = "In the container", content = "", updatedInstant = oldInstant)),
        )
        folderDao.softDelete(rootFolder, deletedInstant = 2000)
        folderDao.softDeleteContainer(containerId, deletedInstant = 2000)

        assertEquals(ids, dao.trashedNoteIdsLeaving(emptyList()).sorted())
        assertEquals(ids, dao.trashedNoteIdsBeforeLeaving(3000, emptyList()).sorted())
        assertEquals(3, dao.trashedNotesCleanupLeaving(emptyList()).size)
        assertEquals(3, dao.trashedNotesCleanupBeforeLeaving(3000, emptyList()).size)
        assertTrue(dao.hasDeletedParentsLeavingFlow(emptyList()).first())
        assertEquals(ids.take(1), dao.trashedNoteIdsLeaving(listOf(containerId)))

        dao.emptyDeletedBefore(2000)
        assertEquals(3L, rowCount("note"))
        dao.emptyDeletedBefore(3000)
        assertEquals(listOf(0L, 0L, 0L), listOf(rowCount("note"), rowCount("folder"), rowCount("container")))
        assertFalse(dao.hasDeletedParentsLeavingFlow(emptyList()).first())
    }

    // ---- RESTORE ----

    @Test
    fun aRestoredNoteIsBackInItsFolderAsAChange() = runTest {
        val folderId = folder("Folder")
        note(folderId, "Kept")
        val noteId = note(folderId, "Restored", content = "Its text")
        noteDao.softDelete(noteId, deletedInstant = 2000)

        assertTrue(repository.restoreNote(noteId))

        assertEquals(listOf("Kept", "Restored"), titlesOf(folderId))
        assertEquals("Its text", repository.getNoteById(noteId).first()?.content)
        assertEquals(emptyList(), trash())
        // Sync reads updatedInstant: the note coming back is a change it must pass on
        val row = readRow("note", noteId)!!
        assertNull(row.deletedAt)
        assertTrue(row.updatedInstant > 2000)
        assertEquals(oldInstant.toEpochMilliseconds(), readRow("folder", folderId)!!.updatedInstant)
    }

    @Test
    fun aNoteOfADeletedFolderBringsTheFolderBackWithThatNoteAlone() = runTest {
        folder("Other")
        val folderId = folder("Gone")
        val restored = note(folderId, "Restored")
        note(folderId, "Deleted with the folder")
        val deletedEarlier = note(folderId, "Deleted earlier")
        noteDao.softDelete(deletedEarlier, deletedInstant = 2000)
        folderDao.softDelete(folderId, deletedInstant = 3000)

        assertTrue(repository.restoreNote(restored))

        assertEquals(listOf("Other", "Gone"), folderNames())
        assertEquals(listOf("Restored"), titlesOf(folderId))
        assertEquals(listOf("Deleted with the folder", "Deleted earlier"), trashTitles())
        assertEquals(2000, readRow("note", deletedEarlier)!!.deletedAt)
        val folderRow = readRow("folder", folderId)!!
        assertNull(folderRow.deletedAt)
        assertTrue(folderRow.updatedInstant > 3000)
    }

    @Test
    fun restoringANoteNotInTheTrashChangesNothing() = runTest {
        val folderId = folder("Folder")
        val liveNoteId = note(folderId, "Live")
        val goneNoteId = note(folderId, "Gone")
        noteDao.softDelete(goneNoteId, deletedInstant = 2000)
        repository.deleteNoteForever(goneNoteId)

        assertFalse(repository.restoreNote(liveNoteId))
        assertFalse(repository.restoreNote(goneNoteId))

        assertEquals(Row(null, oldInstant.toEpochMilliseconds()), readRow("note", liveNoteId))
        assertNull(readRow("note", goneNoteId))
        assertEquals(listOf("Live"), titlesOf(folderId))
    }

    @Test
    fun anOpenExplorerShowsARestoredNoteAndItsFolderAtOnce() = runTest {
        val liveFolderId = folder("Live")
        val liveNoteId = note(liveFolderId, "In live")
        val deletedFolderId = folder("Deleted")
        val noteOfDeletedId = note(deletedFolderId, "In deleted")
        repository.deleteNote(liveNoteId)
        repository.deleteFolder(deletedFolderId)
        val listsAreOpen = CompletableDeferred<Unit>()
        val notesWithTheRestored = async {
            repository.getNotesAssociatedWithAFolderFlow(liveFolderId)
                .onEach { listsAreOpen.complete(Unit) }
                .first { notes -> notes.any { it.id == liveNoteId } }
        }
        listsAreOpen.await()
        val foldersAreOpen = CompletableDeferred<Unit>()
        val foldersWithTheRestored = async {
            repository.getAllFoldersFlow()
                .onEach { foldersAreOpen.complete(Unit) }
                .first { folders -> folders.any { it.id == deletedFolderId } }
        }
        foldersAreOpen.await()

        repository.restoreNote(liveNoteId)
        repository.restoreNote(noteOfDeletedId)

        assertEquals(listOf("In live"), notesWithTheRestored.await().map { it.title })
        assertEquals(listOf("Live", "Deleted"), foldersWithTheRestored.await().map { it.name })
    }

    // ---- DELETE FOR GOOD ----

    @Test
    fun aNoteDeletedForGoodLosesItsRow() = runTest {
        val folderId = folder("Folder")
        note(folderId, "Kept")
        val noteId = note(folderId, "Gone")
        repository.deleteNote(noteId)

        repository.deleteNoteForever(noteId)

        assertNull(readRow("note", noteId))
        assertEquals(emptyList(), trash())
        assertEquals(listOf("Kept"), titlesOf(folderId))
    }

    // A click on a list shown before the note was restored
    @Test
    fun aLiveNoteIsNeverDeletedForGood() = runTest {
        val folderId = folder("Folder")
        val noteId = note(folderId, "Live")

        repository.deleteNoteForever(noteId)

        assertEquals(Row(null, oldInstant.toEpochMilliseconds()), readRow("note", noteId))
        assertEquals(listOf("Live"), titlesOf(folderId))
    }

    @Test
    fun emptyingTheTrashRemovesEveryDeletedNoteThenEveryDeletedFolderLeftEmpty() = runTest {
        val liveFolderId = folder("Live")
        note(liveFolderId, "Kept")
        repository.deleteNote(note(liveFolderId, "Deleted"))
        val deletedFolderId = folder("Deleted")
        note(deletedFolderId, "In deleted")
        repository.deleteFolder(deletedFolderId)
        val emptyDeletedFolderId = folder("Empty")
        repository.deleteFolder(emptyDeletedFolderId)

        repository.emptyTrash()

        assertEquals(emptyList(), trash())
        assertEquals(1, rowCount("note"))
        assertEquals(listOf("Kept"), titlesOf(liveFolderId))
        assertEquals(1, rowCount("folder"))
        assertEquals(listOf("Live"), folderNames())
    }

    // ---- THE OPEN NOTE ----

    // The Corbeille never opens a note and never touches the one open, nor its keys not saved yet
    @Test
    fun theTrashLeavesTheOpenNoteAlone() = runTest {
        val folderId = folder("Folder")
        val openNoteId = note(folderId, "Open", content = "Saved")
        val deletedOfTheFolder = note(folderId, "Deleted of the folder")
        val deletedFolderId = folder("Deleted")
        val noteOfDeletedFolder = note(deletedFolderId, "In deleted")
        val deletedForGood = note(folderId, "For good")
        repository.deleteNote(deletedOfTheFolder)
        repository.deleteNote(deletedForGood)
        repository.deleteFolder(deletedFolderId)
        session.openNote(openNoteId)
        val opened = session.editorStateFlow.value
        session.edit(opened.bufferId) { TextFieldValue("Saved, then typed", TextRange(17)) }

        repository.restoreNote(deletedOfTheFolder)
        repository.restoreNote(noteOfDeletedFolder)
        repository.deleteNoteForever(deletedForGood)
        repository.emptyTrash()

        val open = session.editorStateFlow.value
        assertEquals(folderId, open.folderId)
        assertEquals(openNoteId, open.noteId)
        assertEquals(opened.bufferId, open.bufferId)
        assertEquals("Saved, then typed", open.textFieldValue.text)
        session.flush()
        assertEquals("Saved, then typed", repository.getNoteById(openNoteId).first()?.content)
    }

    // A note created while its folder was being deleted is left live in a deleted folder. The
    // foreign key would delete it with the folder: the folder stays, and the open note with it
    @Test
    fun emptyingTheTrashKeepsADeletedFolderThatHoldsALiveNote() = runTest {
        val folderId = folder("Deleted")
        folderDao.softDelete(folderId, deletedInstant = 2000)
        val liveNoteId = note(folderId, "Live", content = "Saved")
        session.openNote(liveNoteId)
        val opened = session.editorStateFlow.value
        session.edit(opened.bufferId) { TextFieldValue("Saved, then typed") }

        repository.emptyTrash()
        session.flush()

        assertEquals(2000, readRow("folder", folderId)!!.deletedAt)
        assertEquals("Saved, then typed", repository.getNoteById(liveNoteId).first()?.content)
    }

    // ---- AUTOMATIC EMPTYING ----

    @Test
    fun theAutomaticEmptyingTakesOnlyWhatWasDeletedBeforeTheCutoff() = runTest {
        val cutoff = Instant.fromEpochMilliseconds(1_000_000)
        val before = Instant.fromEpochMilliseconds(999_999)
        val after = Instant.fromEpochMilliseconds(1_000_001)
        val live = folder("Live")
        val liveNote = note(live, "Kept alive")
        val oldNote = noteDao.insertLast(NoteEntity(folderId = live, title = "Old", content = "", deletedAt = before))
        val recentNote = noteDao.insertLast(NoteEntity(folderId = live, title = "Recent", content = "", deletedAt = after))
        val oldFolder = folderDao.insertLast(FolderEntity(name = "Old folder", deletedAt = before))
        noteDao.insertLast(NoteEntity(folderId = oldFolder, title = "In old folder", content = "", deletedAt = before))
        val oldFolderKeptByItsNote = folderDao.insertLast(FolderEntity(name = "Old folder, recent note", deletedAt = before))
        val keepingNote = noteDao.insertLast(NoteEntity(folderId = oldFolderKeptByItsNote, title = "Keeps it", content = "", deletedAt = after))
        val recentEmptyFolder = folderDao.insertLast(FolderEntity(name = "Recent empty", deletedAt = after))

        repository.emptyTrashDeletedBefore(cutoff)

        assertNull(readRow("note", oldNote))
        assertTrue(readRow("note", recentNote) != null)
        assertTrue(readRow("note", liveNote) != null)
        assertTrue(readRow("note", keepingNote) != null)
        assertNull(readRow("folder", oldFolder), "a folder deleted before, left empty, goes")
        assertTrue(readRow("folder", oldFolderKeptByItsNote) != null, "a note still in the Corbeille keeps its folder")
        assertTrue(readRow("folder", recentEmptyFolder) != null, "a folder deleted after the cutoff stays")
        assertTrue(readRow("folder", live) != null)
        assertEquals(listOf("Keeps it", "Recent"), trashTitles().sorted())
    }

    @Test
    fun deleteForeverCleansEmptyDeletedFolderContainerAndSpace() = runTest {
        val repoWithSpaces = NoteRepositoryImp(
            folderDao = folderDao,
            noteDao = noteDao,
            explorerOrderDao = database.explorerOrderDao(),
            trashDao = database.trashDao(),
            containerDao = database.containerDao(),
            applicationScope = applicationScope,
            spaceDao = database.spaceDao(),
        )
        val s1 = repoWithSpaces.ensureDefaultSpace("Perso").id
        val s2 = repoWithSpaces.createSpace("Temp")
        repoWithSpaces.selectSpace(s2)
        val c2 = repoWithSpaces.createContainer("C2")
        val f2 = repoWithSpaces.createFolder(FolderEntity(name = "F2", containerId = c2))
        val n2 = repoWithSpaces.createNote(NotePlace.Folder(f2), "N2", "body", "u-n2")

        assertTrue(repoWithSpaces.deleteSpace(s2))
        repoWithSpaces.deleteNoteForever(n2)

        assertNull(readRow("note", n2))
        assertNull(readRow("folder", f2), "empty deleted folder should be cleaned up on deleteNoteForever")
        assertNull(readRow("container", c2), "empty deleted container should be cleaned up on deleteNoteForever")
        assertNull(readRow("space", s2), "empty deleted space should be cleaned up on deleteNoteForever")
        assertEquals(listOf(s1), repoWithSpaces.spacesFlow.first().map { it.id })
    }
}
