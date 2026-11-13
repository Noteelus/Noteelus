package com.melanoxy.noteelus.data.repository.noteRepository

import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.PasteOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

// Coller of the explorer, in the database: what a copy and a move write, and what they refuse
class ExplorerPasteTest {

    private val database = inMemoryNoteeDatabase()
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val repository = NoteRepositoryImp(database.folderDao(), database.noteDao(), database.explorerOrderDao(), database.trashDao(), database.containerDao(), applicationScope)
    private val session = repository.noteEditorSession
    private val noteDao = database.noteDao()

    @AfterTest
    fun closeDatabase() {
        applicationScope.cancel()
        database.close()
    }

    private val old = Instant.fromEpochMilliseconds(1_000)

    private suspend fun folder(name: String): Long = repository.createFolder(FolderEntity(name = name))

    private suspend fun note(folderId: Long, title: String, content: String = "text of $title", isFavorite: Boolean = false): NoteEntity {
        val id = noteDao.insertLast(
            NoteEntity(folderId = folderId, title = title, content = content, isFavorite = isFavorite,
                creationInstant = old, updatedInstant = old)
        )
        return noteDao.getNoteById(id).first()!!
    }

    private suspend fun notesOf(folderId: Long) = repository.getNotesAssociatedWithAFolderFlow(folderId).first()

    // Every row, the Corbeille's too: the DAOs hide those
    private suspend fun rowCount(table: String): Long = database.useReaderConnection { connection ->
        connection.usePrepared("SELECT COUNT(*) FROM $table") { it.step(); it.getLong(0) }
    }

    private suspend fun setPosition(table: String, id: Long, position: Int) {
        database.useWriterConnection { connection ->
            connection.usePrepared("UPDATE $table SET position = $position WHERE id = $id") { it.step() }
        }
    }

    // ---- COPY OF A NOTE ----

    @Test
    fun aCopiedNoteIsANewRowLastInTheTargetAndItsSourceStaysAsItWas() = runTest {
        val from = folder("From")
        val to = folder("To")
        val source = note(from, "Recipe", content = "eggs, flour", isFavorite = true)
        val already = note(to, "Already there")
        setPosition("note", already.id, 7)

        assertEquals(PasteOutcome.Pasted, repository.pasteNote(source.id, to, isCut = false, copySuffix = "(copy)"))

        assertEquals(source, noteDao.getNoteById(source.id).first())
        val copy = notesOf(to).last()
        assertEquals(listOf("Already there", "Recipe (copy)"), notesOf(to).map { it.title })
        assertNotEquals(source.id, copy.id)
        assertNotEquals(source.uuid, copy.uuid)
        assertEquals("eggs, flour", copy.content)
        assertEquals(8, copy.position)
        assertEquals(false, copy.isFavorite) // a copy is not a favourite
        assertEquals(3, rowCount("note"))
    }

    @Test
    fun aNoteCanBeCopiedIntoItsOwnFolderAndTwice() = runTest {
        val folderId = folder("Folder")
        val source = note(folderId, "Note")

        repository.pasteNote(source.id, folderId, isCut = false, copySuffix = "(copie)")
        repository.pasteNote(source.id, folderId, isCut = false, copySuffix = "(copie)")

        assertEquals(listOf("Note", "Note (copie)", "Note (copie)"), notesOf(folderId).map { it.title })
        assertEquals(3, notesOf(folderId).map { it.uuid }.toSet().size)
    }

    // The keys typed just before Coller are in the copy
    @Test
    fun aCopyOfTheOpenNoteHasItsLastKeys() = runTest {
        val folderId = folder("Folder")
        val source = note(folderId, "Open", content = "typed")
        session.openNote(source.id)
        val bufferId = session.editorStateFlow.value.bufferId
        session.edit(bufferId) { it.copy(text = it.text + " just now") }

        repository.pasteNote(source.id, folderId, isCut = false, copySuffix = "(copy)")

        assertEquals("typed just now", notesOf(folderId).last().content)
    }

    // ---- MOVE OF A NOTE ----

    @Test
    fun aCutNoteMovesLastWithItsIdUuidAndFavourite() = runTest {
        val from = folder("From")
        val to = folder("To")
        val source = note(from, "Moved", isFavorite = true)
        val already = note(to, "Already there")
        setPosition("note", already.id, 4)

        assertEquals(PasteOutcome.Pasted, repository.pasteNote(source.id, to, isCut = true, copySuffix = "(copy)"))

        val moved = noteDao.getNoteById(source.id).first()!!
        assertEquals(to, moved.folderId)
        assertEquals(source.uuid, moved.uuid)
        assertEquals(source.title, moved.title)
        assertEquals(true, moved.isFavorite)
        assertEquals(5, moved.position)
        assertTrue(moved.updatedInstant > source.updatedInstant) // the folder goes to Drive, unlike the position
        assertEquals(emptyList(), notesOf(from))
        assertEquals(2, rowCount("note"))
    }

    @Test
    fun aCutNotePastedInTheFolderItIsInChangesNothing() = runTest {
        val folderId = folder("Folder")
        val first = note(folderId, "First")
        val second = note(folderId, "Second")

        assertEquals(PasteOutcome.AlreadyThere, repository.pasteNote(first.id, folderId, isCut = true, copySuffix = "(copy)"))

        assertEquals(listOf(first, second), notesOf(folderId))
    }

    @Test
    fun theOpenNoteMovedStaysOpenInItsNewFolder() = runTest {
        val from = folder("From")
        val to = folder("To")
        val source = note(from, "Open")
        session.openNote(source.id)

        repository.pasteNote(source.id, to, isCut = true, copySuffix = "(copy)")

        assertEquals(source.id, session.editorStateFlow.value.noteId)
        assertEquals(to, session.editorStateFlow.value.folderId)
    }

    // ---- WHAT IS REFUSED ----

    @Test
    fun aNoteOfTheCorbeilleIsNeitherCopiedNorMoved() = runTest {
        val from = folder("From")
        val to = folder("To")
        val trashed = note(from, "Trashed")
        repository.deleteNote(trashed.id)

        assertEquals(PasteOutcome.SourceGone, repository.pasteNote(trashed.id, to, isCut = false, copySuffix = "(copy)"))
        assertEquals(PasteOutcome.SourceGone, repository.pasteNote(trashed.id, to, isCut = true, copySuffix = "(copy)"))

        assertEquals(emptyList(), notesOf(to))
        assertEquals(1, rowCount("note"))
    }

    @Test
    fun aDeletedFolderGetsNothing() = runTest {
        val from = folder("From")
        val to = folder("To")
        val source = note(from, "Note")
        repository.deleteFolder(to)

        assertEquals(PasteOutcome.TargetGone, repository.pasteNote(source.id, to, isCut = false, copySuffix = "(copy)"))
        assertEquals(PasteOutcome.TargetGone, repository.pasteNote(source.id, to, isCut = true, copySuffix = "(copy)"))

        assertEquals(from, noteDao.getNoteById(source.id).first()!!.folderId)
        assertEquals(1, rowCount("note"))
    }

    // ---- FOLDERS ----

    @Test
    fun aCopiedFolderComesLastWithACopyOfEachOfItsNotesOutOfTheCorbeille() = runTest {
        val source = folder("Work")
        folder("Other")
        val first = note(source, "First", isFavorite = true)
        val second = note(source, "Second")
        val trashed = note(source, "Trashed")
        setPosition("note", second.id, 0)
        setPosition("note", first.id, 1)
        repository.deleteNote(trashed.id)

        assertEquals(PasteOutcome.Pasted, repository.pasteFolder(source, isCut = false, copySuffix = "(copy)"))

        val folders = repository.getAllFoldersFlow().first()
        assertEquals(listOf("Work", "Other", "Work (copy)"), folders.map { it.name })
        val copy = folders.last()
        assertNotEquals(folders.first().uuid, copy.uuid)
        val copies = notesOf(copy.id)
        assertEquals(listOf("Second", "First"), copies.map { it.title }) // their manual order, their titles
        assertEquals(listOf(second.content, first.content), copies.map { it.content })
        assertTrue(copies.none { it.isFavorite })
        assertTrue(copies.none { it.uuid == first.uuid || it.uuid == second.uuid })
        assertEquals(listOf("Second", "First"), notesOf(source).map { it.title }) // the source is untouched
        assertEquals(5, rowCount("note"))
    }

    // Folders do not go into folders: a cut folder is already where Coller would put it
    @Test
    fun aCutFolderStaysWhereItIs() = runTest {
        val source = folder("Work")
        note(source, "Note")

        assertEquals(PasteOutcome.AlreadyThere, repository.pasteFolder(source, isCut = true, copySuffix = "(copy)"))

        assertEquals(listOf("Work"), repository.getAllFoldersFlow().first().map { it.name })
        assertEquals(1, rowCount("note"))
    }

    @Test
    fun aDeletedFolderIsNeitherCopiedNorMoved() = runTest {
        val source = folder("Work")
        repository.deleteFolder(source)

        assertEquals(PasteOutcome.SourceGone, repository.pasteFolder(source, isCut = false, copySuffix = "(copy)"))
        assertEquals(PasteOutcome.SourceGone, repository.pasteFolder(source, isCut = true, copySuffix = "(copy)"))

        assertEquals(1, rowCount("folder"))
    }

    // ---- COPY OF A NOTE WITH EMPTY / BLANK TITLE ----

    @Test
    fun aCopyOfANoteWithAnEmptyTitleHasNoLeadingSpace() = runTest {
        val folderId = folder("Folder")
        val source = note(folderId, "")

        repository.pasteNote(source.id, folderId, isCut = false, copySuffix = "(copie)")

        assertEquals(listOf("", "(copie)"), notesOf(folderId).map { it.title })
    }

    @Test
    fun aCopyOfANoteWithABlankTitleHasNoLeadingSpace() = runTest {
        val folderId = folder("Folder")
        val source = note(folderId, "   ")

        repository.pasteNote(source.id, folderId, isCut = false, copySuffix = "(copie)")

        assertEquals(listOf("   ", "(copie)"), notesOf(folderId).map { it.title })
    }

    // ---- DUPLICATION OF A NOTE ----

    @Test
    fun aDuplicatedNoteIsANewRowLastInItsFolderAndSourceStaysAsItWas() = runTest {
        val folderId = folder("Work")
        val source = note(folderId, "Meeting", content = "Discuss M1", isFavorite = true)
        val other = note(folderId, "Other")
        setPosition("note", other.id, 5)

        val copyId = repository.duplicateNote(source.id, "(copie)")
        assertNotNull(copyId)

        val duplicate = noteDao.getNoteById(copyId).first()!!
        assertEquals(folderId, duplicate.folderId)
        assertNull(duplicate.containerId)
        assertEquals("Meeting (copie)", duplicate.title)
        assertEquals("Discuss M1", duplicate.content)
        assertNotEquals(source.id, duplicate.id)
        assertNotEquals(source.uuid, duplicate.uuid)
        assertEquals(false, duplicate.isFavorite) // a duplicate is not a favourite
        assertEquals(6, duplicate.position)
        assertNull(duplicate.deletedAt)

        // Source unchanged
        val sourceAfter = noteDao.getNoteById(source.id).first()!!
        assertEquals(source, sourceAfter)
    }

    @Test
    fun duplicatingANoteWithAnEmptyOrBlankTitleHasNoLeadingSpace() = runTest {
        val folderId = folder("Folder")
        val emptyNote = note(folderId, "")
        val blankNote = note(folderId, "   ")

        val copyEmptyId = repository.duplicateNote(emptyNote.id, "(copie)")
        val copyBlankId = repository.duplicateNote(blankNote.id, "(copie)")

        assertNotNull(copyEmptyId)
        assertNotNull(copyBlankId)
        val copyEmpty = noteDao.getNoteById(copyEmptyId).first()!!
        val copyBlank = noteDao.getNoteById(copyBlankId).first()!!

        assertEquals("(copie)", copyEmpty.title)
        assertEquals("(copie)", copyBlank.title)
    }

    @Test
    fun aNoteDirectlyInAContainerIsDuplicatedThere() = runTest {
        val containerId = repository.createContainer("Container")
        val sourceId = noteDao.insertLast(
            NoteEntity(folderId = null, containerId = containerId, title = "Standalone", content = "Direct text")
        )

        val copyId = repository.duplicateNote(sourceId, "(copy)")
        assertNotNull(copyId)

        val duplicate = noteDao.getNoteById(copyId).first()!!
        assertNull(duplicate.folderId)
        assertEquals(containerId, duplicate.containerId)
        assertEquals("Standalone (copy)", duplicate.title)
        assertEquals("Direct text", duplicate.content)
    }

    @Test
    fun duplicatingTheOpenNoteIncludesItsUnsavedKeys() = runTest {
        val folderId = folder("Folder")
        val source = note(folderId, "Open", content = "typed")
        session.openNote(source.id)
        val bufferId = session.editorStateFlow.value.bufferId
        session.edit(bufferId) { it.copy(text = it.text + " just now") }

        val copyId = repository.duplicateNote(source.id, "(copy)")
        assertNotNull(copyId)

        val duplicate = noteDao.getNoteById(copyId).first()!!
        assertEquals("typed just now", duplicate.content)
    }

    @Test
    fun duplicatingANonExistentOrTrashedNoteReturnsNull() = runTest {
        val folderId = folder("Folder")
        val trashed = note(folderId, "Trashed")
        repository.deleteNote(trashed.id)

        assertNull(repository.duplicateNote(trashed.id, "(copy)"))
        assertNull(repository.duplicateNote(999_999L, "(copy)"))
    }

    @Test
    fun duplicatingANoteWhoseParentFolderWasDeletedReturnsNull() = runTest {
        val folderId = folder("Folder")
        val source = note(folderId, "Orphan")
        repository.deleteFolder(folderId)

        assertNull(repository.duplicateNote(source.id, "(copy)"))
    }

    // A note whose folder is in the Corbeille while it is not, as Drive may leave them for a
    // moment: no copy is made in a folder nobody sees
    @Test
    fun aNoteWhoseFolderAloneIsDeletedIsNotDuplicated() = runTest {
        val folderId = folder("Folder")
        val source = note(folderId, "Orphan")
        database.useWriterConnection { connection ->
            connection.usePrepared("UPDATE folder SET deletedAt = 1 WHERE id = $folderId") { it.step() }
        }

        assertNull(repository.duplicateNote(source.id, "(copy)"))
        assertEquals(1L, rowCount("note"))
    }

    @Test
    fun duplicatingMultipleTimesAssignsAscendingPositions() = runTest {
        val folderId = folder("Folder")
        val source = note(folderId, "Base")

        val firstCopy = repository.duplicateNote(source.id, "(copie)")
        val secondCopy = repository.duplicateNote(source.id, "(copie)")
        assertNotNull(firstCopy)
        assertNotNull(secondCopy)

        val first = noteDao.getNoteById(firstCopy).first()!!
        val second = noteDao.getNoteById(secondCopy).first()!!
        assertTrue(second.position > first.position)
    }
}
