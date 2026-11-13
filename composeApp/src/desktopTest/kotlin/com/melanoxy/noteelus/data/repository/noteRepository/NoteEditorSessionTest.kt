@file:OptIn(ExperimentalCoroutinesApi::class)

package com.melanoxy.noteelus.data.repository.noteRepository

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val DEBOUNCE_MILLIS = 500L

class NoteEditorSessionTest {

    private val noteDao = FakeNoteDao()
    private val folderDao = FakeFolderDao(noteDao)

    private fun TestScope.newSession(
        scope: CoroutineScope = backgroundScope
    ): NoteEditorSession {
        val session = NoteEditorSession(noteDao, folderDao, scope, DEBOUNCE_MILLIS, testTimeSource) { AnnotatedString(it) }
        runCurrent() // the autosave starts listening
        return session
    }

    // advanceUntilIdle would stop short: the session runs in the background scope on purpose
    private fun TestScope.letEverythingFinish() {
        advanceTimeBy(60_000)
        runCurrent()
    }

    private val NoteEditorSession.state get() = editorStateFlow.value
    private val NoteEditorSession.text get() = state.textFieldValue.text

    private fun NoteEditorSession.type(text: String) {
        edit(state.bufferId) { TextFieldValue(text, TextRange(text.length)) }
    }

    private suspend fun createFolder(name: String = "Folder"): Long {
        return folderDao.upsert(FolderEntity(name = name))
    }

    private suspend fun createNote(folderId: Long, content: String): Long {
        return noteDao.upsert(NoteEntity(folderId = folderId, title = "Note", content = content))
    }

    // ---- OPEN ----

    @Test
    fun aKeystrokeDuringASlowLoadIsSavedInTheNoteItWasTypedIn() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val first = createNote(folderId, "first")
        val second = createNote(folderId, "second")
        session.openNote(first)
        noteDao.loadMillis[second] = 1_000

        launch { session.openNote(second) }
        advanceTimeBy(500)
        session.type("first, typed during the load")
        letEverythingFinish()

        assertEquals(second, session.state.noteId)
        assertEquals("second", session.text)
        assertEquals("second", session.state.savedText)
        assertEquals("second", noteDao.note(second).content)
        // Nothing for the second note: it was not edited, its updatedInstant must not move
        assertEquals(listOf(first to "first, typed during the load"), noteDao.writes)
    }

    @Test
    fun anEditFromAFieldStillShowingAnotherNoteIsDropped() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val first = createNote(folderId, "first")
        val second = createNote(folderId, "second")
        session.openNote(first)
        val fieldOfFirst = session.state.bufferId
        session.openNote(second)

        session.edit(fieldOfFirst) { TextFieldValue("written by the old field") }
        session.flush()

        assertEquals("second", session.text)
        assertEquals("first", noteDao.note(first).content)
        assertEquals("second", noteDao.note(second).content)
        assertEquals(emptyList(), noteDao.writes)
    }

    @Test
    fun rapidOpensRunInOrderAndTheLastOneWins() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val first = createNote(folderId, "first")
        val second = createNote(folderId, "second")
        noteDao.loadMillis[first] = 10
        noteDao.loadMillis[second] = 1_000 // would land last if the loads overlapped

        launch { session.openNote(first) }
        launch { session.openNote(second) }
        launch { session.openNote(first) }
        letEverythingFinish()

        assertEquals(listOf(first, second, first), noteDao.loads)
        assertEquals(first, session.state.noteId)
        assertEquals("first", session.text)
    }

    @Test
    fun rapidOpensKeepWhatWasTypedInTheNoteOpenBefore() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val first = createNote(folderId, "first")
        val second = createNote(folderId, "second")
        session.openNote(first)
        session.type("first, edited")

        launch { session.openNote(second) }
        launch { session.openNote(first) }
        letEverythingFinish()

        assertEquals(first, session.state.noteId)
        assertEquals("first, edited", session.text)
        assertEquals("first, edited", noteDao.note(first).content)
        assertEquals("second", noteDao.note(second).content)
    }

    @Test
    fun aKeystrokeBetweenRapidOpensStaysInTheNoteOpenAtThatMoment() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val first = createNote(folderId, "first")
        val second = createNote(folderId, "second")
        noteDao.loadMillis[first] = 100
        noteDao.loadMillis[second] = 100
        session.openNote(first)

        launch { session.openNote(second) }
        launch { session.openNote(first) }
        advanceTimeBy(150) // second is open, first is loading again
        session.type("second, typed between the two opens")
        letEverythingFinish()

        assertEquals(first, session.state.noteId)
        assertEquals("second, typed between the two opens", noteDao.note(second).content)
        assertEquals("first", noteDao.note(first).content)
        assertEquals("first", session.text)
    }

    @Test
    fun openingTheOpenNoteAgainChangesNothing() = runTest {
        val session = newSession()
        val note = createNote(createFolder(), "text")
        session.openNote(note)
        session.type("text, not saved yet")
        val before = session.state

        session.openNote(note)

        assertEquals(before, session.state)
        assertEquals(listOf(note), noteDao.loads)
    }

    @Test
    fun aNoteThatNoLongerExistsDoesNotOpen() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val open = createNote(folderId, "open")
        val deleted = createNote(folderId, "deleted")
        session.deleteNote(deleted)
        session.openNote(open)

        session.openNote(deleted)

        assertEquals(open, session.state.noteId)
        assertEquals("open", session.text)
    }

    @Test
    fun openingANoteSelectsItsFolderInTheSameStep() = runTest {
        val session = newSession()
        val otherFolderId = createFolder()
        createNote(otherFolderId, "other")
        val folderId = createFolder()
        val note = createNote(folderId, "text")
        session.selectFolder(otherFolderId)
        val seen = mutableListOf<NoteEditorState>()
        val collecting = launch { session.editorStateFlow.collect { seen += it } }
        runCurrent()

        session.openNote(note)
        runCurrent()
        collecting.cancel()

        assertTrue(seen.all { (it.noteId == note) == (it.folderId == folderId) })
        assertEquals(folderId, session.state.folderId)
    }

    // A ViewModel cleared during a swap cancels its caller
    @Test
    fun cancellingTheCallerDoesNotStopAnOpenHalfway() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val first = createNote(folderId, "first")
        val second = createNote(folderId, "second")
        session.openNote(first)
        session.type("first, edited")
        noteDao.loadMillis[second] = 1_000
        noteDao.writeMillis += 1_000

        val opening = launch { session.openNote(second) }
        advanceTimeBy(500)
        opening.cancel()
        advanceTimeBy(1_000) // the swap is done, the save of the first note is running
        letEverythingFinish()

        assertEquals(second, session.state.noteId)
        assertEquals("first, edited", noteDao.note(first).content)
    }

    // ---- CARET OF A NOTE ----

    // The Mac's explorer opens a note with its caret where the user left it in this run
    @Test
    fun aNoteOpenedWithItsCaretHasItWhereItWasLeft() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val first = createNote(folderId, "first note")
        val second = createNote(folderId, "second")
        session.openNote(first)
        session.edit(session.state.bufferId, EditKind.EditorKeys) { it.copy(selection = TextRange(2, 5)) }
        session.openNote(second)

        session.openNote(first, withItsCaret = true)

        assertEquals(TextRange(2, 5), session.state.textFieldValue.selection)
        assertFalse(session.state.undoHistory.canUndo) // a note opened, not an edit
    }

    @Test
    fun aNoteNotOpenedYetHasItsCaretAtItsEnd() = runTest {
        val session = newSession()
        val note = createNote(createFolder(), "first note")

        session.openNote(note, withItsCaret = true)

        assertEquals(TextRange("first note".length), session.state.textFieldValue.selection)
    }

    // Tabs, the phone and the rest open a note at its start, where it shows from its top
    @Test
    fun aNoteOpenedPlainlyHasItsCaretAtItsStart() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val first = createNote(folderId, "first note")
        val second = createNote(folderId, "second")
        session.openNote(first)
        session.edit(session.state.bufferId, EditKind.EditorKeys) { it.copy(selection = TextRange(4)) }
        session.openNote(second)

        session.openNote(first)

        assertEquals(TextRange(0), session.state.textFieldValue.selection)
    }

    // ---- REOPEN AT LAUNCH ----

    @Test
    fun aLaunchReopensTheNote() = runTest {
        val session = newSession()
        val folderId = createFolder()
        createNote(folderId, "first")
        val last = createNote(folderId, "last")

        session.reopenAtLaunch(last)

        assertEquals(last, session.state.noteId)
        assertEquals(folderId, session.state.folderId)
        assertEquals("last", session.text)
    }

    @Test
    fun aDeletedNoteIsNotReopened() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val last = createNote(folderId, "last")
        noteDao.softDelete(last, 1)

        session.reopenAtLaunch(last)

        assertNull(session.state.noteId)
        assertNull(session.state.folderId)
        assertEquals("", session.text)
    }

    // The user was quicker than the database: what he opened stays
    @Test
    fun aNoteOpenedBeforeTheReopenStays() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val clicked = createNote(folderId, "clicked")
        val last = createNote(folderId, "last")

        session.openNote(clicked)
        session.reopenAtLaunch(last)

        assertEquals(clicked, session.state.noteId)
        assertEquals("clicked", session.text)
    }

    // An empty folder opens on a draft, which stays too
    @Test
    fun aFolderSelectedBeforeTheReopenStays() = runTest {
        val session = newSession()
        val emptyFolderId = createFolder("Empty")
        val last = createNote(createFolder(), "last")

        session.selectFolder(emptyFolderId)
        session.reopenAtLaunch(last)

        assertNull(session.state.noteId)
        assertEquals(emptyFolderId, session.state.folderId)
    }

    @Test
    fun aDraftTypedBeforeTheReopenStays() = runTest {
        val session = newSession()
        val last = createNote(createFolder(), "last")

        session.type("typed at once")
        session.reopenAtLaunch(last)

        assertNull(session.state.noteId)
        assertEquals("typed at once", session.text)
    }

    // ---- FOLDER ----

    @Test
    fun selectingTheSelectedFolderAgainDoesNothing() = runTest {
        val session = newSession()
        val folderId = createFolder()
        createNote(folderId, "first")
        val second = createNote(folderId, "second")
        session.selectFolder(folderId)
        session.openNote(second)
        session.type("second, not saved yet")
        val before = session.state

        session.selectFolder(folderId)

        assertEquals(before, session.state)
    }

    @Test
    fun selectingAnotherFolderSavesAndOpensItsFirstNote() = runTest {
        val session = newSession()
        val note = createNote(createFolder(), "text")
        val otherFolderId = createFolder()
        val firstOfOther = createNote(otherFolderId, "first of the other folder")
        createNote(otherFolderId, "second of the other folder")
        session.openNote(note)
        session.type("text, edited")

        session.selectFolder(otherFolderId)

        assertEquals("text, edited", noteDao.note(note).content)
        assertEquals(otherFolderId, session.state.folderId)
        assertEquals(firstOfOther, session.state.noteId)
        assertEquals("first of the other folder", session.text)
    }

    @Test
    fun selectingAnEmptyFolderOpensNothing() = runTest {
        val session = newSession()
        val note = createNote(createFolder(), "text")
        val emptyFolderId = createFolder()
        session.openNote(note)

        session.selectFolder(emptyFolderId)

        assertEquals(emptyFolderId, session.state.folderId)
        assertNull(session.state.noteId)
        assertEquals("", session.text)
    }

    @Test
    fun aDraftLeftBehindByAFolderChangeBecomesANoteOfTheFolderItWasTypedIn() = runTest {
        val session = newSession()
        val emptyFolderId = createFolder()
        val otherEmptyFolderId = createFolder()
        session.selectFolder(emptyFolderId)
        session.type("draft")

        session.selectFolder(otherEmptyFolderId)

        assertEquals("draft", noteDao.notes.single().content)
        assertEquals(emptyFolderId, noteDao.notes.single().folderId)
        assertEquals(otherEmptyFolderId, session.state.folderId)
        assertNull(session.state.noteId) // the buffer has moved on, it must not take the new id
        assertEquals("", session.text)
    }

    // ---- SAVE ----

    @Test
    fun theAutosaveWaitsForThePauseInTyping() = runTest {
        val session = newSession()
        val note = createNote(createFolder(), "text")
        session.openNote(note)

        session.type("text a")
        advanceTimeBy(DEBOUNCE_MILLIS - 1)
        session.type("text ab")
        advanceTimeBy(DEBOUNCE_MILLIS - 1)
        runCurrent()
        assertEquals(emptyList(), noteDao.writes)

        advanceTimeBy(2)
        runCurrent()
        assertEquals(listOf(note to "text ab"), noteDao.writes)
    }

    @Test
    fun aFlushWritesAtOnceAndReturnsOnceWritten() = runTest {
        val session = newSession()
        val note = createNote(createFolder(), "text")
        session.openNote(note)
        session.type("text, edited")
        noteDao.writeMillis += 300
        val start = currentTime

        session.flush()

        assertEquals(300, currentTime - start)
        assertEquals("text, edited", noteDao.note(note).content)
        assertEquals("text, edited", session.state.savedText)
    }

    @Test
    fun theDebouncedSaveAfterAFlushWritesNothingMore() = runTest {
        val session = newSession()
        val note = createNote(createFolder(), "text")
        session.openNote(note)
        session.type("text, edited")

        session.flush()
        advanceTimeBy(DEBOUNCE_MILLIS * 2)
        runCurrent()

        assertEquals(listOf(note to "text, edited"), noteDao.writes)
    }

    @Test
    fun savesOfOneNoteStayInOrder() = runTest {
        val session = newSession()
        val note = createNote(createFolder(), "text")
        session.openNote(note)
        noteDao.writeMillis += listOf(1_000L, 10L) // the older save is the slow one

        session.type("older")
        advanceTimeBy(DEBOUNCE_MILLIS + 1) // its write is running
        session.type("newer")
        advanceTimeBy(DEBOUNCE_MILLIS + 1) // the debounce fires during that write
        launch { session.flush() }
        letEverythingFinish()

        assertEquals(listOf(note to "older", note to "newer"), noteDao.writes)
        assertEquals("newer", noteDao.note(note).content)
        assertEquals("newer", session.state.savedText)
    }

    @Test
    fun textTypedDuringASaveIsSavedNext() = runTest {
        val session = newSession()
        val note = createNote(createFolder(), "text")
        session.openNote(note)
        noteDao.writeMillis += 100

        session.type("first part")
        launch { session.flush() }
        advanceTimeBy(50)
        session.type("first part, second part")
        advanceTimeBy(DEBOUNCE_MILLIS * 2)
        runCurrent()

        assertEquals("first part, second part", noteDao.note(note).content)
        assertEquals("first part, second part", session.state.savedText)
    }

    @Test
    fun aCursorMoveSavesNothing() = runTest {
        val session = newSession()
        val note = createNote(createFolder(), "text")
        session.openNote(note)
        val updatedInstant = noteDao.note(note).updatedInstant

        session.edit(session.state.bufferId) { it.copy(selection = TextRange(2)) }
        advanceTimeBy(DEBOUNCE_MILLIS * 2)
        runCurrent()
        session.flush()

        assertEquals(TextRange(2), session.state.textFieldValue.selection)
        assertEquals(emptyList(), noteDao.writes)
        assertEquals(updatedInstant, noteDao.note(note).updatedInstant)
    }

    @Test
    fun aCursorMoveDoesNotHoldThePendingSaveBack() = runTest {
        val session = newSession()
        val note = createNote(createFolder(), "text")
        session.openNote(note)

        session.type("text, edited")
        advanceTimeBy(DEBOUNCE_MILLIS - 100)
        session.edit(session.state.bufferId) { it.copy(selection = TextRange(0)) }
        advanceTimeBy(101)
        runCurrent()

        assertEquals(listOf(note to "text, edited"), noteDao.writes)
    }

    @Test
    fun undoingBackToTheSavedTextWritesNothing() = runTest {
        val session = newSession()
        val note = createNote(createFolder(), "text")
        session.openNote(note)

        session.type("text, edited")
        session.type("text")
        advanceTimeBy(DEBOUNCE_MILLIS * 2)
        runCurrent()

        assertEquals(emptyList(), noteDao.writes)
    }

    @Test
    fun aFailedSaveLeavesTheTextUnsavedAndTheAutosaveRunning() = runTest {
        val failures = mutableListOf<Throwable>()
        val scope = CoroutineScope(
            SupervisorJob(backgroundScope.coroutineContext.job)
                + StandardTestDispatcher(testScheduler)
                + CoroutineExceptionHandler { _, failure -> failures += failure }
        )
        val session = newSession(scope)
        val note = createNote(createFolder(), "text")
        session.openNote(note)
        noteDao.writesToFail = 1

        session.type("text, edited")
        advanceTimeBy(DEBOUNCE_MILLIS + 1)
        runCurrent()
        assertEquals("text", noteDao.note(note).content)
        assertEquals("text", session.state.savedText)
        assertEquals("disk full", failures.single().message)

        session.type("text, edited again")
        advanceTimeBy(DEBOUNCE_MILLIS + 1)
        runCurrent()
        assertEquals("text, edited again", noteDao.note(note).content)
    }

    // ---- DELETE ----

    @Test
    fun deletingTheOpenNoteDropsItsPendingSave() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val note = createNote(folderId, "text")
        session.openNote(note)
        session.type("text, not saved yet")

        session.deleteNote(note)
        advanceTimeBy(DEBOUNCE_MILLIS * 2)
        runCurrent()
        session.flush()

        assertEquals(emptyList(), noteDao.writes)
        assertNotNull(noteDao.note(note).deletedAt)
        assertEquals("text", noteDao.note(note).content)
        assertNull(session.state.noteId)
        assertEquals("", session.text)
    }

    @Test
    fun aKeystrokeDuringTheDeleteOfTheOpenNoteDoesNotBringItBack() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val note = createNote(folderId, "text")
        session.openNote(note)
        val fieldOfNote = session.state.bufferId
        noteDao.writeMillis += 1_000

        session.type("text, saving")
        launch { session.flush() }
        launch { session.deleteNote(note) }
        advanceTimeBy(500) // the delete waits behind the slow save
        session.edit(fieldOfNote) { TextFieldValue("text, typed during the delete") }
        letEverythingFinish()

        assertEquals(listOf(note to "text, saving"), noteDao.writes)
        assertNotNull(noteDao.note(note).deletedAt)
        assertNull(session.state.noteId)
        assertEquals("", session.text)
        assertEquals(emptyList(), noteDao.notes.filter { it.deletedAt == null })
    }

    @Test
    fun deletingTheOpenNoteOpensTheOneTakingItsPlace() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val first = createNote(folderId, "first")
        val second = createNote(folderId, "second")
        val third = createNote(folderId, "third")
        session.openNote(second)

        session.deleteNote(second)

        assertEquals(third, session.state.noteId)
        assertEquals("third", session.text)
        assertEquals(folderId, session.state.folderId)

        session.deleteNote(third)

        assertEquals(first, session.state.noteId)
        assertEquals("first", session.text)
    }

    @Test
    fun cancellingTheCallerDoesNotStopADeleteHalfway() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val deleted = createNote(folderId, "deleted")
        val next = createNote(folderId, "next")
        session.openNote(next)
        session.openNote(deleted)
        noteDao.writeMillis += 1_000
        session.type("edited")
        launch { session.flush() }
        advanceTimeBy(100)

        val deleting = launch { session.deleteNote(deleted) }
        runCurrent()
        deleting.cancel()
        letEverythingFinish()

        assertNotNull(noteDao.note(deleted).deletedAt)
        assertEquals(next, session.state.noteId)
    }

    @Test
    fun deletingTheLastNoteOfAFolderOpensNothingAndKeepsTheFolder() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val note = createNote(folderId, "text")
        session.openNote(note)

        session.deleteNote(note)

        assertNull(session.state.noteId)
        assertEquals("", session.text)
        assertEquals(folderId, session.state.folderId)
    }

    @Test
    fun deletingAnotherNoteSavesAndLeavesTheOpenNoteAlone() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val open = createNote(folderId, "open")
        val other = createNote(folderId, "other")
        session.openNote(open)
        session.type("open, edited")
        val bufferId = session.state.bufferId

        session.deleteNote(other)

        assertEquals(open, session.state.noteId)
        assertEquals(bufferId, session.state.bufferId)
        assertEquals("open, edited", session.text)
        assertEquals("open, edited", noteDao.note(open).content)
    }

    @Test
    fun deletingTheFolderOfTheOpenNoteClosesItAndDropsItsPendingSave() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val note = createNote(folderId, "text")
        session.openNote(note)
        session.type("text, not saved yet")

        session.deleteFolder(folderId)
        advanceTimeBy(DEBOUNCE_MILLIS * 2)
        runCurrent()

        assertNull(session.state.noteId)
        assertNull(session.state.folderId)
        assertEquals("", session.text)
        assertEquals(emptyList(), noteDao.writes)
        assertEquals("text", noteDao.note(note).content)
    }

    @Test
    fun anEditFromAFieldOfADeletedFolderIsDropped() = runTest {
        val session = newSession()
        val keptNote = createNote(createFolder(), "kept")
        val folderId = createFolder()
        val note = createNote(folderId, "text")
        session.openNote(note)
        val fieldOfNote = session.state.bufferId

        session.deleteFolder(folderId)
        session.edit(fieldOfNote) { TextFieldValue("written by the old field") }
        session.flush()

        assertEquals("", session.text)
        assertEquals("text", noteDao.note(note).content)
        assertEquals("kept", noteDao.note(keptNote).content)
    }

    @Test
    fun deletingAnotherFolderLeavesTheOpenNoteAlone() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val note = createNote(folderId, "text")
        val otherFolderId = createFolder()
        createNote(otherFolderId, "other")
        session.openNote(note)
        session.type("text, edited")
        val bufferId = session.state.bufferId

        session.deleteFolder(otherFolderId)

        assertEquals(note, session.state.noteId)
        assertEquals(folderId, session.state.folderId)
        assertEquals(bufferId, session.state.bufferId)
        assertEquals("text, edited", noteDao.note(note).content)
    }

    @Test
    fun aDraftOutlivesItsDeletedFolder() = runTest {
        val session = newSession()
        val keptFolderId = createFolder("Kept")
        val deletedFolderId = createFolder("Deleted")
        session.selectFolder(deletedFolderId)
        session.type("draft")

        session.deleteFolder(deletedFolderId)

        val note = noteDao.notes.single()
        assertEquals("draft", note.content)
        assertEquals(keptFolderId, note.folderId)
        assertNull(note.deletedAt)
        assertEquals(note.id, session.state.noteId)
        assertEquals(keptFolderId, session.state.folderId)
    }

    // ---- DRAFT ----

    @Test
    fun aDraftBecomesANoteOfTheSelectedFolder() = runTest {
        val session = newSession()
        createFolder("First")
        val selectedFolderId = createFolder("Selected")
        session.selectFolder(selectedFolderId)
        val bufferId = session.state.bufferId

        session.type("draft")
        advanceTimeBy(DEBOUNCE_MILLIS + 1)
        runCurrent()

        val note = noteDao.notes.single()
        assertEquals(selectedFolderId, note.folderId)
        assertEquals("Note 1", note.title)
        assertEquals("draft", note.content)
        assertEquals(note.id, session.state.noteId)
        assertEquals("draft", session.state.savedText)
        assertEquals(bufferId, session.state.bufferId)
    }

    @Test
    fun aDraftWithNoFolderSelectedBecomesANoteOfTheFirstFolder() = runTest {
        val session = newSession()
        val firstFolderId = createFolder("First")
        createFolder("Second")

        session.type("draft")
        session.flush()

        val note = noteDao.notes.single()
        assertEquals(firstFolderId, note.folderId)
        assertEquals(firstFolderId, session.state.folderId)
        assertEquals(note.id, session.state.noteId)
        assertEquals(2, folderDao.folders.size)
    }

    @Test
    fun aDraftWithNoFolderAtAllBecomesANoteOfANewFolder() = runTest {
        val session = newSession()

        session.type("draft")
        session.flush()

        val folder = folderDao.folders.single()
        val note = noteDao.notes.single()
        assertEquals("Notes", folder.name)
        assertEquals(folder.id, note.folderId)
        assertEquals(folder.id, session.state.folderId)
        assertEquals(note.id, session.state.noteId)
    }

    @Test
    fun theDraftTitleCountsTheNotesOfTheFolder() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val note = createNote(folderId, "text")
        createNote(folderId, "other")
        session.selectFolder(folderId)
        session.openNote(note)
        session.deleteNote(note)
        session.deleteNote(session.state.noteId!!)

        session.type("draft")
        session.flush()

        assertEquals("Note 1", noteDao.notes.last().title)
    }

    @Test
    fun aBlankDraftCreatesNothing() = runTest {
        val session = newSession()

        session.type("  \n ")
        advanceTimeBy(DEBOUNCE_MILLIS * 2)
        runCurrent()
        session.flush()

        assertEquals(emptyList(), noteDao.notes)
        assertEquals(emptyList(), folderDao.folders)
        assertNull(session.state.noteId)
        assertEquals("  \n ", session.text)
    }

    @Test
    fun textTypedWhileADraftBecomesANoteIsSavedNext() = runTest {
        val session = newSession()
        createFolder()
        noteDao.insertMillis = 100
        session.type("draft")
        val fieldOfDraft = session.state.bufferId

        launch { session.flush() }
        advanceTimeBy(50)
        session.type("draft, more")
        advanceTimeBy(DEBOUNCE_MILLIS * 2)
        runCurrent()

        val note = noteDao.notes.single()
        assertEquals("draft, more", note.content)
        assertEquals(note.id, session.state.noteId)
        assertEquals(fieldOfDraft, session.state.bufferId)
    }

    @Test
    fun anEditFromTheFieldComposedForTheDraftStillCountsOnceItIsANote() = runTest {
        val session = newSession()
        createFolder()
        session.type("draft")
        val fieldOfDraft = session.state.bufferId

        session.flush()
        val note = assertNotNull(session.state.noteId)
        session.edit(fieldOfDraft) { TextFieldValue("draft, typed before the field recomposed") }
        session.flush()

        assertEquals("draft, typed before the field recomposed", noteDao.note(note).content)
    }

    @Test
    fun aBufferThatMovedOnDoesNotTakeTheIdOfTheDraft() = runTest {
        val session = newSession()
        val note = createNote(createFolder(), "text")
        noteDao.insertMillis = 100
        session.type("draft")

        launch { session.flush() }
        launch { session.openNote(note) }
        letEverythingFinish()

        assertEquals(note, session.state.noteId)
        assertEquals("text", session.text)
        assertEquals("draft", noteDao.notes.single { it.id != note }.content)
    }

    @Test
    fun openingANoteTurnsTheDraftInTheEditorIntoANote() = runTest {
        val session = newSession()
        val note = createNote(createFolder(), "text")
        session.type("draft")

        session.openNote(note)

        assertEquals(note, session.state.noteId)
        assertEquals("text", session.text)
        assertEquals("draft", noteDao.notes.single { it.id != note }.content)
    }

    // ---- NEW NOTE ----

    @Test
    fun aNewNoteOpensAtOnceAndSavesThePreviousOne() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val previous = createNote(folderId, "text")
        session.openNote(previous)
        session.type("text, edited")
        val previousBufferId = session.state.bufferId

        val noteId = session.createNewNote(folderId)

        assertEquals(noteId, session.state.noteId)
        assertEquals("", session.text)
        assertNotEquals(previousBufferId, session.state.bufferId)
        assertEquals("Note 2", noteDao.note(noteId).title)
        assertEquals("", noteDao.note(noteId).content)
        assertEquals("text, edited", noteDao.note(previous).content)
    }

    @Test
    fun aNewNoteTakesTheDraftInTheEditor() = runTest {
        val session = newSession()
        val folderId = createFolder()
        session.selectFolder(folderId)
        session.type("draft")

        val noteId = session.createNewNote(folderId)

        assertEquals(noteId, session.state.noteId)
        assertEquals("draft", session.text)
        assertEquals("draft", noteDao.note(noteId).content)
        assertEquals("draft", session.state.savedText)
    }

    // ---- SEARCH ----

    @Test
    fun aSearchHighlightChangesColorsAndSelectionOnly() = runTest {
        val session = newSession()
        val note = createNote(createFolder(), "text")
        session.openNote(note)
        val highlighted = AnnotatedString("text")

        session.setSearchHighlight(session.state.bufferId, highlighted, TextRange(1, 3))
        advanceTimeBy(DEBOUNCE_MILLIS * 2)
        runCurrent()

        assertEquals(TextRange(1, 3), session.state.textFieldValue.selection)
        assertEquals("text", session.text)
        assertEquals(emptyList(), noteDao.writes)
    }

    @Test
    fun aSearchHighlightOnAnOlderTextIsDropped() = runTest {
        val session = newSession()
        val note = createNote(createFolder(), "text")
        session.openNote(note)
        val before = session.state

        session.setSearchHighlight(session.state.bufferId, AnnotatedString("older text"), TextRange(1))

        assertEquals(before, session.state)
    }

    @Test
    fun aSearchHighlightForAnotherNoteIsDropped() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val first = createNote(folderId, "same text")
        val second = createNote(folderId, "same text")
        session.openNote(first)
        val fieldOfFirst = session.state.bufferId
        session.openNote(second)
        val before = session.state

        session.setSearchHighlight(fieldOfFirst, AnnotatedString("same text"), TextRange(1))

        assertEquals(before, session.state)
    }

    // ---- INSERT ----

    @Test
    fun contentInsertedAtTheCursorIsSaved() = runTest {
        val session = newSession()
        val note = createNote(createFolder(), "ab")
        session.openNote(note)
        session.edit(session.state.bufferId) { it.copy(selection = TextRange(1)) }

        session.insertContentAtCursorPosition(session.state.bufferId, "--")
        advanceTimeBy(DEBOUNCE_MILLIS + 1)
        runCurrent()

        assertEquals("a--b", noteDao.note(note).content)
    }

    // ---- UNDO ----

    private val NoteEditorSession.canUndo get() = state.undoHistory.canUndo
    private val NoteEditorSession.canRedo get() = state.undoHistory.canRedo

    // Keys typed one after the other at the cursor, as the field of the editor sends them
    private fun TestScope.typeKeys(session: NoteEditorSession, keys: String, millisApart: Long = 100) {
        keys.forEach { key ->
            session.edit(session.state.bufferId, EditKind.EditorKeys) { it.inserting(key.toString()) }
            advanceTimeBy(millisApart)
        }
    }

    // The same in a field of the rendered pane
    private fun TestScope.typeFieldKeys(session: NoteEditorSession, keys: String, millisApart: Long = 100) {
        keys.forEach { key ->
            session.edit(session.state.bufferId, EditKind.FieldKeys) { it.inserting(key.toString()) }
            advanceTimeBy(millisApart)
        }
    }

    // What a paste sends: the whole text at once
    private fun NoteEditorSession.paste(text: String) {
        edit(state.bufferId, EditKind.EditorKeys) { it.inserting(text) }
    }

    private fun TextFieldValue.inserting(inserted: String): TextFieldValue {
        val at = selection.start
        return TextFieldValue(text.substring(0, at) + inserted + text.substring(at), TextRange(at + inserted.length))
    }

    private fun NoteEditorSession.moveCursorTo(position: Int) {
        edit(state.bufferId, EditKind.EditorKeys) { it.copy(selection = TextRange(position)) }
    }

    private fun NoteEditorSession.clickUndo() = undo(state.bufferId)
    private fun NoteEditorSession.clickRedo() = redo(state.bufferId)

    @Test
    fun typedKeysAreUndoneAndRedoneWithTheCursor() = runTest {
        val session = newSession()
        val note = createNote(createFolder(), "text")
        session.openNote(note)
        session.moveCursorTo(4)

        typeKeys(session, " ab")
        session.clickUndo()

        assertEquals("text", session.text)
        assertEquals(TextRange(4), session.state.textFieldValue.selection)
        assertFalse(session.canUndo)
        assertTrue(session.canRedo)

        session.clickRedo()

        assertEquals("text ab", session.text)
        assertEquals(TextRange(7), session.state.textFieldValue.selection)
        assertTrue(session.canUndo)
        assertFalse(session.canRedo)
    }

    // The text comes back as typed, its colours made again
    @Test
    fun anUndoneTextTakesItsColoursAgain() = runTest {
        val session = NoteEditorSession(noteDao, folderDao, backgroundScope, DEBOUNCE_MILLIS, testTimeSource) { text ->
            AnnotatedString(text, listOf(AnnotatedString.Range(SpanStyle(), 0, text.length)))
        }
        runCurrent()
        session.type("text")

        session.clickUndo()

        assertEquals("", session.text)
        session.clickRedo()
        assertEquals(1, session.state.textFieldValue.annotatedString.spanStyles.size)
    }

    @Test
    fun keysCloseTogetherAreOneStep() = runTest {
        val session = newSession()

        typeKeys(session, "abc", millisApart = 900)
        session.clickUndo()

        assertEquals("", session.text)
        assertFalse(session.canUndo)
    }

    @Test
    fun aPauseInTypingStartsAStep() = runTest {
        val session = newSession()

        typeKeys(session, "ab")
        advanceTimeBy(1_000)
        typeKeys(session, "cd")
        session.clickUndo()

        assertEquals("ab", session.text)
        session.clickUndo()
        assertEquals("", session.text)
        assertFalse(session.canUndo)
    }

    @Test
    fun aCursorMoveStartsAStep() = runTest {
        val session = newSession()

        typeKeys(session, "ab")
        session.moveCursorTo(0)
        typeKeys(session, "c")
        session.clickUndo()

        assertEquals("ab", session.text)
        assertEquals(TextRange(0), session.state.textFieldValue.selection)
        session.clickUndo()
        assertEquals("", session.text)
    }

    @Test
    fun aPasteIsAStepOfItsOwn() = runTest {
        val session = newSession()

        typeKeys(session, "ab")
        session.paste(" pasted")
        typeKeys(session, "!")

        session.clickUndo()
        assertEquals("ab pasted", session.text)
        session.clickUndo()
        assertEquals("ab", session.text)
        session.clickUndo()
        assertEquals("", session.text)
        assertFalse(session.canUndo)
    }

    // A cut, or a selection deleted or typed over: more than one character goes at once
    @Test
    fun aCutIsAStepOfItsOwn() = runTest {
        val session = newSession()
        typeKeys(session, "abcd")

        session.edit(session.state.bufferId, EditKind.EditorKeys) { TextFieldValue("a", TextRange(1)) }
        typeKeys(session, "e")

        session.clickUndo()
        assertEquals("a", session.text)
        session.clickUndo()
        assertEquals("abcd", session.text)
    }

    // A toolbar action, a box ticked in the pane, a replace: even one character is a step
    @Test
    fun anActionIsAStepOfItsOwnEvenForOneCharacter() = runTest {
        val session = newSession()

        typeKeys(session, "ab")
        session.edit(session.state.bufferId) { it.inserting("c") }
        typeKeys(session, "d")

        session.clickUndo()
        assertEquals("abc", session.text)
        session.clickUndo()
        assertEquals("ab", session.text)
        session.clickUndo()
        assertEquals("", session.text)
    }

    @Test
    fun keysOfAFieldOfThePaneAreAStepApartFromTheKeysOfTheEditor() = runTest {
        val session = newSession()

        typeKeys(session, "ab")
        typeFieldKeys(session, "12")
        typeKeys(session, "c")

        session.clickUndo()
        assertEquals("ab12", session.text)
        session.clickUndo()
        assertEquals("ab", session.text)
        session.clickUndo()
        assertEquals("", session.text)
    }

    @Test
    fun anUndoIsSavedAsAnyEdit() = runTest {
        val session = newSession()
        val note = createNote(createFolder(), "text")
        session.openNote(note)
        session.moveCursorTo(4)
        typeKeys(session, " ab")
        advanceTimeBy(DEBOUNCE_MILLIS + 1)
        runCurrent()
        assertEquals("text ab", noteDao.note(note).content)

        session.clickUndo()
        advanceTimeBy(DEBOUNCE_MILLIS + 1)
        runCurrent()
        assertEquals("text", noteDao.note(note).content)
        assertEquals("text", session.state.savedText)

        session.clickRedo()
        session.flush()
        assertEquals("text ab", noteDao.note(note).content)
        assertEquals(listOf(note to "text ab", note to "text", note to "text ab"), noteDao.writes)
    }

    @Test
    fun anotherNoteOpenedStartsWithNothingToUndo() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val first = createNote(folderId, "first")
        val second = createNote(folderId, "second")
        session.openNote(first)
        session.moveCursorTo(5)
        typeKeys(session, " edited")

        session.openNote(second)
        assertFalse(session.canUndo)
        session.clickUndo()
        session.flush()

        assertEquals("second", session.text)
        assertEquals("second", noteDao.note(second).content)
        assertEquals("first edited", noteDao.note(first).content)

        // Its history went with it: back in the first note there is nothing to undo either
        session.openNote(first)
        assertFalse(session.canUndo)
        session.clickUndo()
        assertEquals("first edited", session.text)
    }

    @Test
    fun aNewNoteStartsWithNothingToUndo() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val note = createNote(folderId, "text")
        session.openNote(note)
        typeKeys(session, "ab")

        session.createNewNote(folderId)

        assertFalse(session.canUndo)
    }

    @Test
    fun anUndoMeantForTheNoteOpenBeforeIsDropped() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val first = createNote(folderId, "first")
        val second = createNote(folderId, "second")
        session.openNote(first)
        val fieldOfFirst = session.state.bufferId
        session.openNote(second)
        session.moveCursorTo(6)
        typeKeys(session, " edited")

        session.undo(fieldOfFirst)
        assertEquals("second edited", session.text)

        session.clickUndo()
        session.redo(fieldOfFirst)
        assertEquals("second", session.text)
        assertTrue(session.canRedo)
    }

    // The steps typed while it was a draft stay with it
    @Test
    fun aDraftThatBecomesANoteKeepsWhatCanBeUndone() = runTest {
        val session = newSession()
        createFolder()
        typeKeys(session, "draft")

        session.flush()
        val note = assertNotNull(session.state.noteId)
        session.clickUndo()
        session.flush()

        assertEquals("", session.text)
        assertEquals("", noteDao.note(note).content)
    }

    @Test
    fun theHistoryKeepsTheLatest200Steps() = runTest {
        val session = newSession()
        repeat(250) { session.edit(session.state.bufferId) { it.inserting("x") } }

        repeat(200) {
            assertTrue(session.canUndo)
            session.clickUndo()
        }

        assertEquals("x".repeat(50), session.text)
        assertFalse(session.canUndo)
        session.clickUndo()
        assertEquals("x".repeat(50), session.text)

        repeat(200) { session.clickRedo() }
        assertEquals("x".repeat(250), session.text)
        assertFalse(session.canRedo)
    }

    @Test
    fun aNewEditDropsWhatCouldBeRedone() = runTest {
        val session = newSession()
        typeKeys(session, "ab")
        session.clickUndo()

        typeKeys(session, "c")

        assertFalse(session.canRedo)
        session.clickRedo()
        assertEquals("c", session.text)
    }

    // On desktop a click on a button takes the focus, and the field drops its selection first
    @Test
    fun aCursorMoveKeepsWhatCanBeRedone() = runTest {
        val session = newSession()
        val note = createNote(createFolder(), "text")
        session.openNote(note)
        session.moveCursorTo(4)
        typeKeys(session, " ab")
        session.clickUndo()

        session.moveCursorTo(0)
        session.clickRedo()

        assertEquals("text ab", session.text)
    }

    @Test
    fun nothingToUndoOrRedoChangesNothing() = runTest {
        val session = newSession()
        val note = createNote(createFolder(), "text")
        session.openNote(note)
        val before = session.state

        session.clickUndo()
        session.clickRedo()
        session.flush()

        assertEquals(before, session.state)
        assertEquals(emptyList(), noteDao.writes)
    }

    // For a text replaced from outside, as Drive will bring what another device wrote
    @Test
    fun clearingTheHistoryLeavesNothingToUndoOrRedo() = runTest {
        val session = newSession()
        typeKeys(session, "ab")
        advanceTimeBy(1_000)
        typeKeys(session, "cd")
        session.clickUndo()

        session.clearUndoHistory(session.state.bufferId)
        session.clickUndo()
        session.clickRedo()

        assertEquals("ab", session.text)
        assertFalse(session.canUndo)
        assertFalse(session.canRedo)
    }

    @Test
    fun clearingTheHistoryOfTheNoteOpenBeforeIsDropped() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val first = createNote(folderId, "first")
        val second = createNote(folderId, "second")
        session.openNote(first)
        val fieldOfFirst = session.state.bufferId
        session.openNote(second)
        typeKeys(session, "ab")

        session.clearUndoHistory(fieldOfFirst)

        assertTrue(session.canUndo)
    }

    // ---- NAVIGATION HISTORY ----

    @Test
    fun openingNotesPopulatesNavigationHistoryAndNavigateBackRestoresPreviousNote() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val first = createNote(folderId, "first")
        val second = createNote(folderId, "second")

        session.openNote(first)
        session.openNote(second)

        assertTrue(session.navigationHistory.canNavigateBack.value)
        assertFalse(session.navigationHistory.canNavigateForward.value)

        val navigated = session.navigateBack()
        assertTrue(navigated)
        assertEquals(first, session.state.noteId)
        assertEquals("first", session.text)
        assertFalse(session.navigationHistory.canNavigateBack.value)
        assertTrue(session.navigationHistory.canNavigateForward.value)

        val forwardNavigated = session.navigateForward()
        assertTrue(forwardNavigated)
        assertEquals(second, session.state.noteId)
        assertEquals("second", session.text)
    }

    @Test
    fun navigatingBackSavesUnsavedEditsBeforeSwitching() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val first = createNote(folderId, "first")
        val second = createNote(folderId, "second")

        session.openNote(first)
        session.openNote(second)
        session.type("second edited before going back")

        session.navigateBack()

        assertEquals("second edited before going back", noteDao.note(second).content)
        assertEquals(first, session.state.noteId)
    }

    @Test
    fun navigatingBackPreservesCaretPosition() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val first = createNote(folderId, "first long text content")
        val second = createNote(folderId, "second")

        session.openNote(first)
        session.edit(session.state.bufferId) { it.copy(selection = TextRange(5)) }
        session.openNote(second)

        session.navigateBack()

        assertEquals(first, session.state.noteId)
        assertEquals(TextRange(5), session.state.textFieldValue.selection)
    }

    @Test
    fun navigateBackWhenNoHistoryReturnsFalseAndDoesNotChangeNote() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val note = createNote(folderId, "only note")

        session.openNote(note)
        val navigated = session.navigateBack()

        assertFalse(navigated)
        assertEquals(note, session.state.noteId)
    }

    @Test
    fun reopenAtLaunchInitializesNavigationHistory() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val first = createNote(folderId, "first")
        val second = createNote(folderId, "second")

        session.reopenAtLaunch(first)
        assertEquals(first, session.navigationHistory.currentNoteId)
        assertFalse(session.navigationHistory.canNavigateBack.value)

        session.openNote(second)
        assertTrue(session.navigationHistory.canNavigateBack.value)

        session.navigateBack()
        assertEquals(first, session.state.noteId)
    }
}
