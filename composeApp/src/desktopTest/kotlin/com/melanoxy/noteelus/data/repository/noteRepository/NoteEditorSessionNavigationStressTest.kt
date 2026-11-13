@file:OptIn(ExperimentalCoroutinesApi::class)

package com.melanoxy.noteelus.data.repository.noteRepository

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val DEBOUNCE_MILLIS = 500L

class NoteEditorSessionNavigationStressTest {

    private val noteDao = FakeNoteDao()
    private val folderDao = FakeFolderDao(noteDao)

    private fun TestScope.newSession(
        scope: CoroutineScope = backgroundScope
    ): NoteEditorSession {
        val session = NoteEditorSession(noteDao, folderDao, scope, DEBOUNCE_MILLIS, testTimeSource) { AnnotatedString(it) }
        runCurrent()
        return session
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

    // =========================================================================
    // 1. SOFT-DELETED NOTES IN NAVIGATION HISTORY
    // =========================================================================

    @Test
    fun navigatingBackSkipsSoftDeletedNotesInHistoryUntilActiveNoteFound() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val n1 = createNote(folderId, "Content 1")
        val n2 = createNote(folderId, "Content 2")
        val n3 = createNote(folderId, "Content 3")
        val n4 = createNote(folderId, "Content 4")

        session.openNote(n1)
        session.openNote(n2)
        session.openNote(n3)
        session.openNote(n4)

        assertEquals(n4, session.state.noteId)

        // Simulate n2 and n3 soft-deleted behind the scenes (e.g. sync or remote delete)
        noteDao.softDelete(n3, 1000L)
        noteDao.softDelete(n2, 1000L)

        // Navigating back should skip n3 and n2, landing directly on n1
        val navigated = session.navigateBack()
        assertTrue(navigated)
        assertEquals(n1, session.state.noteId)
        assertEquals("Content 1", session.text)

        // Back stack should now be exhausted
        assertFalse(session.navigationHistory.canNavigateBack.value)

        // Navigating forward should skip n2 and n3, landing back on n4
        val navigatedForward = session.navigateForward()
        assertTrue(navigatedForward)
        assertEquals(n4, session.state.noteId)
        assertEquals("Content 4", session.text)
    }

    @Test
    fun navigatingBackWhenAllPriorNotesDeletedReturnsFalseAndPreservesCurrent() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val n1 = createNote(folderId, "Content 1")
        val n2 = createNote(folderId, "Content 2")
        val n3 = createNote(folderId, "Content 3")

        session.openNote(n1)
        session.openNote(n2)
        session.openNote(n3)

        // Delete all prior notes in database
        noteDao.softDelete(n1, 1000L)
        noteDao.softDelete(n2, 1000L)

        val navigated = session.navigateBack()
        assertFalse(navigated, "Must return false when all history items are deleted")
        assertEquals(n3, session.state.noteId, "Current note must remain open")
        assertEquals("Content 3", session.text)
        assertFalse(session.navigationHistory.canNavigateBack.value)
    }

    // =========================================================================
    // 2. SESSION NOTE DELETION & HISTORY SYNCHRONIZATION
    // =========================================================================

    @Test
    fun deletingOpenNoteViaSessionCleansNavigationHistoryProperly() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val n1 = createNote(folderId, "First")
        val n2 = createNote(folderId, "Second")

        session.openNote(n1)
        session.openNote(n2)
        assertEquals(n2, session.state.noteId)
        assertTrue(session.navigationHistory.canNavigateBack.value)

        // Delete currently open note via session.deleteNote
        session.deleteNote(n2)

        // Session selects remaining note in folder (n1)
        assertEquals(n1, session.state.noteId)
        // Since n2 is deleted and n1 was adopted, history should reflect n1
        assertFalse(n2 in session.navigationHistory.backStack)
        assertFalse(n2 in session.navigationHistory.forwardStack)
    }

    @Test
    fun deletingHistoricNoteWhileAnotherIsOpenRemovesItFromBackStack() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val n1 = createNote(folderId, "First")
        val n2 = createNote(folderId, "Second")
        val n3 = createNote(folderId, "Third")

        session.openNote(n1)
        session.openNote(n2)
        session.openNote(n3)

        assertEquals(n3, session.state.noteId)
        assertEquals(listOf(n1, n2), session.navigationHistory.backStack)

        // Delete n2 while n3 is open
        session.deleteNote(n2)

        // n2 must be purged from backStack
        assertEquals(listOf(n1), session.navigationHistory.backStack)
        assertEquals(n3, session.state.noteId)

        // Back navigates directly to n1
        val back = session.navigateBack()
        assertTrue(back)
        assertEquals(n1, session.state.noteId)
        assertFalse(session.navigationHistory.canNavigateBack.value)
    }

    // =========================================================================
    // 3. CARET POSITION RESTORATION ACROSS HISTORY
    // =========================================================================

    @Test
    fun caretPositionsAreFaithfullyPreservedAcrossMultiStepHistoryTraversal() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val n1 = createNote(folderId, "1234567890abcdefghij") // 20 chars
        val n2 = createNote(folderId, "ABCDEFGHIJ1234567890") // 20 chars
        val n3 = createNote(folderId, "xyz9876543210zyxwvut") // 20 chars

        session.openNote(n1)
        session.edit(session.state.bufferId) { it.copy(selection = TextRange(7, 12)) }

        session.openNote(n2)
        session.edit(session.state.bufferId) { it.copy(selection = TextRange(3, 5)) }

        session.openNote(n3)
        session.edit(session.state.bufferId) { it.copy(selection = TextRange(15, 18)) }

        // Back to n2
        session.navigateBack()
        assertEquals(n2, session.state.noteId)
        assertEquals(TextRange(3, 5), session.state.textFieldValue.selection)

        // Back to n1
        session.navigateBack()
        assertEquals(n1, session.state.noteId)
        assertEquals(TextRange(7, 12), session.state.textFieldValue.selection)

        // Forward to n2
        session.navigateForward()
        assertEquals(n2, session.state.noteId)
        assertEquals(TextRange(3, 5), session.state.textFieldValue.selection)

        // Forward to n3
        session.navigateForward()
        assertEquals(n3, session.state.noteId)
        assertEquals(TextRange(15, 18), session.state.textFieldValue.selection)
    }

    // =========================================================================
    // 4. RAPID ALTERNATING BACK / FORWARD UNDER EDITS
    // =========================================================================

    @Test
    fun rapidAlternatingBackForwardFlushesEditsReliably() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val n1 = createNote(folderId, "Initial 1")
        val n2 = createNote(folderId, "Initial 2")

        session.openNote(n1)
        session.openNote(n2)

        repeat(10) { iter ->
            // In note 2, type edit
            val text2 = "Note 2 iter $iter"
            session.type(text2)
            session.navigateBack()

            // In note 1, verify database has note 2's edits
            assertEquals(text2, noteDao.note(n2).content)
            assertEquals(n1, session.state.noteId)

            // In note 1, type edit
            val text1 = "Note 1 iter $iter"
            session.type(text1)
            session.navigateForward()

            // In note 2, verify database has note 1's edits
            assertEquals(text1, noteDao.note(n1).content)
            assertEquals(n2, session.state.noteId)
        }
    }

    // =========================================================================
    // 5. BRANCHING DISCARDS FORWARD STACK IN SESSION
    // =========================================================================

    @Test
    fun branchingNavigationInSessionDiscardsForwardStack() = runTest {
        val session = newSession()
        val folderId = createFolder()
        val n1 = createNote(folderId, "Note 1")
        val n2 = createNote(folderId, "Note 2")
        val n3 = createNote(folderId, "Note 3")

        session.openNote(n1)
        session.openNote(n2)
        session.openNote(n3)

        // Back to n2
        session.navigateBack()
        assertEquals(n2, session.state.noteId)
        assertTrue(session.navigationHistory.canNavigateForward.value)

        // Create new note (branching)
        val n4 = session.createNewNote(folderId)
        assertEquals(n4, session.state.noteId)

        // Forward stack must be completely gone
        assertFalse(session.navigationHistory.canNavigateForward.value)
        assertFalse(session.navigateForward())

        // Back navigates to n2, then n1
        assertTrue(session.navigateBack())
        assertEquals(n2, session.state.noteId)
        assertTrue(session.navigateBack())
        assertEquals(n1, session.state.noteId)
        assertFalse(session.navigateBack())
    }
}
