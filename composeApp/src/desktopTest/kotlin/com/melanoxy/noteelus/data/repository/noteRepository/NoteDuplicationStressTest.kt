package com.melanoxy.noteelus.data.repository.noteRepository

import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.container.CONTAINER_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.folder.FOLDER_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NOTE_TABLE_NAME
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class NoteDuplicationStressTest {

    private val database = inMemoryNoteeDatabase()
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val repository = NoteRepositoryImp(
        database.folderDao(),
        database.noteDao(),
        database.explorerOrderDao(),
        database.trashDao(),
        database.containerDao(),
        applicationScope
    )
    private val session = repository.noteEditorSession
    private val noteDao = database.noteDao()

    @AfterTest
    fun tearDown() {
        applicationScope.cancel()
        database.close()
    }

    private val testInstant = Instant.fromEpochMilliseconds(5_000)

    private suspend fun folder(name: String): Long = repository.createFolder(FolderEntity(name = name))

    private suspend fun note(
        folderId: Long,
        title: String,
        content: String = "content of $title",
        isFavorite: Boolean = false
    ): NoteEntity {
        val id = noteDao.insertLast(
            NoteEntity(
                folderId = folderId,
                title = title,
                content = content,
                isFavorite = isFavorite,
                creationInstant = testInstant,
                updatedInstant = testInstant
            )
        )
        return noteDao.getNoteById(id).first()!!
    }

    private suspend fun noteInContainer(
        containerId: Long,
        title: String,
        content: String = "content of $title",
        isFavorite: Boolean = false
    ): NoteEntity {
        val id = noteDao.insertLast(
            NoteEntity(
                folderId = null,
                containerId = containerId,
                title = title,
                content = content,
                isFavorite = isFavorite,
                creationInstant = testInstant,
                updatedInstant = testInstant
            )
        )
        return noteDao.getNoteById(id).first()!!
    }

    private suspend fun noteRowCount(): Long = database.useReaderConnection { connection ->
        connection.usePrepared("SELECT COUNT(*) FROM $NOTE_TABLE_NAME") { it.step(); it.getLong(0) }
    }

    private suspend fun executeRawSql(sql: String) {
        database.useWriterConnection { connection ->
            connection.usePrepared(sql) { it.step() }
        }
    }

    // =========================================================================
    // 1. TITLE EDGE CASES
    // =========================================================================

    @Test
    fun duplicateNoteWithEmptyTitleHasCleanSuffixWithoutLeadingSpace() = runTest {
        val folderId = folder("TestFolder")
        val note = note(folderId, "")

        val copyId = repository.duplicateNote(note.id, "(copie)")
        assertNotNull(copyId)

        val duplicate = noteDao.getNoteById(copyId).first()!!
        assertEquals("(copie)", duplicate.title)
        assertFalse(duplicate.title.startsWith(" "), "Duplicate title must not start with a space")
    }

    @Test
    fun duplicateNoteWithSingleSpaceTitleHasCleanSuffixWithoutLeadingSpace() = runTest {
        val folderId = folder("TestFolder")
        val note = note(folderId, " ")

        val copyId = repository.duplicateNote(note.id, "(copie)")
        assertNotNull(copyId)

        val duplicate = noteDao.getNoteById(copyId).first()!!
        assertEquals("(copie)", duplicate.title)
        assertFalse(duplicate.title.startsWith(" "), "Duplicate title must not start with a space")
    }

    @Test
    fun duplicateNoteWithMultiSpaceTitleHasCleanSuffixWithoutLeadingSpace() = runTest {
        val folderId = folder("TestFolder")
        val note = note(folderId, "     ")

        val copyId = repository.duplicateNote(note.id, "(copie)")
        assertNotNull(copyId)

        val duplicate = noteDao.getNoteById(copyId).first()!!
        assertEquals("(copie)", duplicate.title)
    }

    @Test
    fun duplicateNoteWithTabAndNewlineWhitespaceOnlyTitleHasCleanSuffix() = runTest {
        val folderId = folder("TestFolder")
        val note = note(folderId, "\t\n \r \t")

        val copyId = repository.duplicateNote(note.id, "(copie)")
        assertNotNull(copyId)

        val duplicate = noteDao.getNoteById(copyId).first()!!
        assertEquals("(copie)", duplicate.title)
    }

    @Test
    fun duplicateNoteWithUnicodeEmojisAndQuotesInTitle() = runTest {
        val folderId = folder("SpecialChars")
        val complexTitle = "Café au Lait ☕ 🚀 & \"Double\" 'Single' `Backtick` \\Slash"
        val note = note(folderId, complexTitle)

        val copyId = repository.duplicateNote(note.id, "(copie)")
        assertNotNull(copyId)

        val duplicate = noteDao.getNoteById(copyId).first()!!
        assertEquals("$complexTitle (copie)", duplicate.title)
    }

    @Test
    fun duplicateNoteWithSqlInjectionStyleTitleAndContent() = runTest {
        val folderId = folder("SqlTest")
        val maliciousTitle = "'); DROP TABLE $NOTE_TABLE_NAME; --"
        val maliciousContent = "Robert'); DROP TABLE $FOLDER_TABLE_NAME; SELECT * FROM $CONTAINER_TABLE_NAME; --"
        val note = note(folderId, maliciousTitle, content = maliciousContent)

        val copyId = repository.duplicateNote(note.id, "(copie)")
        assertNotNull(copyId)

        val duplicate = noteDao.getNoteById(copyId).first()!!
        assertEquals("$maliciousTitle (copie)", duplicate.title)
        assertEquals(maliciousContent, duplicate.content)

        // Ensure tables were not affected
        assertTrue(noteRowCount() >= 2)
    }

    @Test
    fun duplicateNoteWithExtremeTitleLength() = runTest {
        val folderId = folder("ExtremeTitle")
        val longTitle = "A".repeat(4000)
        val note = note(folderId, longTitle)

        val copyId = repository.duplicateNote(note.id, "(copie)")
        assertNotNull(copyId)

        val duplicate = noteDao.getNoteById(copyId).first()!!
        assertEquals("$longTitle (copie)", duplicate.title)
    }

    // =========================================================================
    // 2. CONTENT & LARGE PAYLOAD EDGE CASES
    // =========================================================================

    @Test
    fun duplicateNoteWithEmptyContent() = runTest {
        val folderId = folder("EmptyContent")
        val note = note(folderId, "EmptyNote", content = "")

        val copyId = repository.duplicateNote(note.id, "(copie)")
        assertNotNull(copyId)

        val duplicate = noteDao.getNoteById(copyId).first()!!
        assertEquals("", duplicate.content)
    }

    @Test
    fun duplicateNoteWithMassiveContent100kCharacters() = runTest {
        val folderId = folder("MassiveContent")
        val chunk = "# Section 1\n| Col A | Col B |\n|---|---|\n| Val 1 | Val 2 |\n```kotlin\nval x = 42\n```\nEmojis: 🚀🎉🔥\n\n"
        val builder = StringBuilder()
        while (builder.length < 100_000) {
            builder.append(chunk)
        }
        val massiveText = builder.toString()

        val note = note(folderId, "Massive Note", content = massiveText)
        val copyId = repository.duplicateNote(note.id, "(copie)")
        assertNotNull(copyId)

        val duplicate = noteDao.getNoteById(copyId).first()!!
        assertEquals(massiveText.length, duplicate.content.length)
        assertEquals(massiveText, duplicate.content)
    }

    // =========================================================================
    // 3. SESSION BUFFER SYNCHRONIZATION
    // =========================================================================

    @Test
    fun duplicateActiveOpenNoteFlushesKeystrokesToBothSourceAndDuplicate() = runTest {
        val folderId = folder("SessionFolder")
        val note = note(folderId, "ActiveNote", content = "initial text")

        session.openNote(note.id)
        val bufferId = session.editorStateFlow.value.bufferId
        session.edit(bufferId) { it.copy(text = it.text + " + typed in editor session") }

        // Duplication must trigger afterSavingTheOpenNote
        val copyId = repository.duplicateNote(note.id, "(copie)")
        assertNotNull(copyId)

        val duplicate = noteDao.getNoteById(copyId).first()!!
        assertEquals("initial text + typed in editor session", duplicate.content)

        // The source note in SQLite must also reflect the flushed keystrokes
        val sourceInDb = noteDao.getNoteById(note.id).first()!!
        assertEquals("initial text + typed in editor session", sourceInDb.content)
    }

    @Test
    fun duplicateInactiveNoteWhileAnotherNoteIsOpenPreservesBothNotes() = runTest {
        val folderId = folder("SessionFolder2")
        val noteA = note(folderId, "NoteA", content = "text A")
        val noteB = note(folderId, "NoteB", content = "text B")

        // Open Note A and make unsaved edits in session buffer
        session.openNote(noteA.id)
        val bufferId = session.editorStateFlow.value.bufferId
        session.edit(bufferId) { it.copy(text = "unsaved edits in Note A") }

        // Duplicate Note B (which is NOT open)
        val copyBId = repository.duplicateNote(noteB.id, "(copie)")
        assertNotNull(copyBId)

        val duplicateB = noteDao.getNoteById(copyBId).first()!!
        assertEquals("text B", duplicateB.content)
        assertEquals("NoteB (copie)", duplicateB.title)

        // Note A should have been saved to DB during afterSavingTheOpenNote
        val noteAInDb = noteDao.getNoteById(noteA.id).first()!!
        assertEquals("unsaved edits in Note A", noteAInDb.content)

        // Note B in DB should be untouched
        val noteBInDb = noteDao.getNoteById(noteB.id).first()!!
        assertEquals("text B", noteBInDb.content)
    }

    // =========================================================================
    // 4. CONTAINER & FOLDER HIERARCHY / ORPHAN / ERROR PATHS
    // =========================================================================

    @Test
    fun duplicateNoteDirectlyInContainerPlacesDuplicateInSameContainer() = runTest {
        val containerId = repository.createContainer("MyBox")
        val note = noteInContainer(containerId, "BoxNote", content = "Inside container")

        val copyId = repository.duplicateNote(note.id, "(copie)")
        assertNotNull(copyId)

        val duplicate = noteDao.getNoteById(copyId).first()!!
        assertNull(duplicate.folderId)
        assertEquals(containerId, duplicate.containerId)
        assertEquals("BoxNote (copie)", duplicate.title)
        assertEquals("Inside container", duplicate.content)
    }

    @Test
    fun duplicateNoteWhoseParentContainerIsSoftDeletedReturnsNull() = runTest {
        val containerId = repository.createContainer("DeletedBox")
        val note = noteInContainer(containerId, "DoomedNote")

        val countBefore = noteRowCount()
        repository.deleteContainer(containerId)

        val copyId = repository.duplicateNote(note.id, "(copie)")
        assertNull(copyId, "Duplicating a note whose parent container is soft-deleted must return null")

        // Verify DB row count of notes didn't increase
        assertEquals(countBefore, noteRowCount())
    }

    @Test
    fun duplicateNoteWhoseParentFolderIsSoftDeletedReturnsNull() = runTest {
        val folderId = folder("DeletedFolder")
        val note = note(folderId, "DoomedNote")

        val countBefore = noteRowCount()
        repository.deleteFolder(folderId)

        val copyId = repository.duplicateNote(note.id, "(copie)")
        assertNull(copyId, "Duplicating a note whose parent folder is soft-deleted must return null")

        assertEquals(countBefore, noteRowCount())
    }

    @Test
    fun duplicateNoteWhoseParentContainerWasHardDeletedReturnsNull() = runTest {
        val containerId = repository.createContainer("HardDeletedBox")
        val note = noteInContainer(containerId, "DirectNote")

        // Hard delete the container row directly from SQLite table
        executeRawSql("DELETE FROM $CONTAINER_TABLE_NAME WHERE id = $containerId")

        val countBefore = noteRowCount()
        val copyId = repository.duplicateNote(note.id, "(copie)")
        assertNull(copyId, "Duplicating a note whose container was hard-deleted must return null")

        assertEquals(countBefore, noteRowCount())
    }

    @Test
    fun duplicateNoteWhoseParentFolderWasHardDeletedReturnsNull() = runTest {
        val folderId = folder("HardDeletedFolder")
        val note = note(folderId, "DirectNote")

        // Hard delete the folder row directly from SQLite table
        executeRawSql("DELETE FROM $FOLDER_TABLE_NAME WHERE id = $folderId")

        val countBefore = noteRowCount()
        val copyId = repository.duplicateNote(note.id, "(copie)")
        assertNull(copyId, "Duplicating a note whose folder was hard-deleted must return null")

        assertEquals(countBefore, noteRowCount())
    }

    @Test
    fun duplicateTrashedNoteReturnsNull() = runTest {
        val folderId = folder("TrashFolder")
        val note = note(folderId, "ToTrash")
        repository.deleteNote(note.id)

        val countBefore = noteRowCount()
        val copyId = repository.duplicateNote(note.id, "(copie)")
        assertNull(copyId, "Duplicating a note in trash must return null")

        assertEquals(countBefore, noteRowCount())
    }

    @Test
    fun duplicateNonExistentNotesReturnNullSafely() = runTest {
        val countBefore = noteRowCount()
        assertNull(repository.duplicateNote(999_999L, "(copie)"))
        assertNull(repository.duplicateNote(-1L, "(copie)"))
        assertNull(repository.duplicateNote(0L, "(copie)"))
        assertEquals(countBefore, noteRowCount())
    }

    // =========================================================================
    // 5. STRESS & CHAIN DUPLICATION
    // =========================================================================

    @Test
    fun rapidConsecutiveDuplicationsUnderStressLoop() = runTest {
        val folderId = folder("StressFolder")
        val source = note(folderId, "StressBase", content = "Fixed payload")

        val copiesCount = 50
        val createdIds = mutableListOf<Long>()
        val createdUuids = mutableSetOf<String>()
        var lastPosition = source.position

        for (i in 1..copiesCount) {
            val copyId = repository.duplicateNote(source.id, "(copie)")
            assertNotNull(copyId, "Duplication #$i failed")
            createdIds.add(copyId)

            val duplicate = noteDao.getNoteById(copyId).first()!!
            assertEquals("StressBase (copie)", duplicate.title)
            assertEquals("Fixed payload", duplicate.content)
            assertEquals(folderId, duplicate.folderId)
            assertFalse(duplicate.isFavorite, "Duplicate #$i must not be favorite")
            assertNull(duplicate.deletedAt, "Duplicate #$i must not be deleted")
            assertTrue(duplicate.position > lastPosition, "Position must strictly increase: ${duplicate.position} > $lastPosition")
            lastPosition = duplicate.position

            assertTrue(createdUuids.add(duplicate.uuid), "UUID ${duplicate.uuid} collision on copy #$i")
        }

        assertEquals(copiesCount, createdIds.distinct().size, "All created note IDs must be distinct")
        assertEquals(copiesCount, createdUuids.size, "All created UUIDs must be distinct")
    }

    @Test
    fun chainingDuplicatesOfDuplicates() = runTest {
        val folderId = folder("ChainFolder")
        var currentId = note(folderId, "Root").id

        for (step in 1..5) {
            val nextId = repository.duplicateNote(currentId, "(copie)")
            assertNotNull(nextId)
            val note = noteDao.getNoteById(nextId).first()!!
            val expectedSuffixes = List(step) { "(copie)" }.joinToString(" ")
            assertEquals("Root $expectedSuffixes", note.title)
            currentId = nextId
        }
    }

    // =========================================================================
    // 6. UI COMPONENT / ACTIONBAR ACTION INTEGRATION
    // =========================================================================

    @Test
    fun uiActionDuplicateOpensNewNoteAndHighlightsInTree() = runBlocking {
        val app = EditorTestApp()
        val realLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            val (folder, notes) = app.folder("WorkFolder", "Task" to "Do something")
            val sourceNote = notes.single()

            // Trigger DuplicateNote action
            app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.DuplicateNote(sourceNote.id)) }
            app.settle()

            val openNoteId = app.noteRepository.noteEditorSession.editorStateFlow.value.noteId
            assertNotNull(openNoteId)
            assertNotEquals(sourceNote.id, openNoteId, "New duplicate note should be opened, not the original")

            val openNote = app.noteDao.getNoteById(openNoteId).first()!!
            assertEquals("Task (copy)", openNote.title)
            assertEquals("Do something", openNote.content)

            // Triggering DuplicateNote with invalid ID does not crash or change open note
            app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.DuplicateNote(999_999L)) }
            app.settle()
            assertEquals(openNoteId, app.noteRepository.noteEditorSession.editorStateFlow.value.noteId)
        } finally {
            Locale.setDefault(realLocale)
            app.close()
        }
    }
}
