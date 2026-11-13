package com.melanoxy.noteelus.data.repository.noteRepository

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteNavigationHistoryTest {

    @Test
    fun initialStateHasEmptyStacksAndFalseFlows() {
        val history = NoteNavigationHistory()
        assertNull(history.currentNoteId)
        assertTrue(history.backStack.isEmpty())
        assertTrue(history.forwardStack.isEmpty())
        assertFalse(history.canNavigateBack.value)
        assertFalse(history.canNavigateForward.value)
    }

    @Test
    fun initialNoteIdSetsCurrentNoteWithoutBackStack() {
        val history = NoteNavigationHistory(initialNoteId = 42L)
        assertEquals(42L, history.currentNoteId)
        assertTrue(history.backStack.isEmpty())
        assertTrue(history.forwardStack.isEmpty())
        assertFalse(history.canNavigateBack.value)
        assertFalse(history.canNavigateForward.value)
    }

    @Test
    fun openingFirstNoteSetsCurrentWithoutBackStack() {
        val history = NoteNavigationHistory()
        history.onNoteOpened(10L)

        assertEquals(10L, history.currentNoteId)
        assertTrue(history.backStack.isEmpty())
        assertTrue(history.forwardStack.isEmpty())
        assertFalse(history.canNavigateBack.value)
        assertFalse(history.canNavigateForward.value)
    }

    @Test
    fun openingSameNoteAgainIsNoOp() {
        val history = NoteNavigationHistory()
        history.onNoteOpened(10L)
        history.onNoteOpened(10L)

        assertEquals(10L, history.currentNoteId)
        assertTrue(history.backStack.isEmpty())
        assertTrue(history.forwardStack.isEmpty())
        assertFalse(history.canNavigateBack.value)
    }

    @Test
    fun openingSecondNotePushesFirstToBackStack() {
        val history = NoteNavigationHistory()
        history.onNoteOpened(10L)
        history.onNoteOpened(20L)

        assertEquals(20L, history.currentNoteId)
        assertEquals(listOf(10L), history.backStack)
        assertTrue(history.forwardStack.isEmpty())
        assertTrue(history.canNavigateBack.value)
        assertFalse(history.canNavigateForward.value)
    }

    @Test
    fun openingMultipleNotesMaintainsChronologicalBackStack() {
        val history = NoteNavigationHistory()
        history.onNoteOpened(10L)
        history.onNoteOpened(20L)
        history.onNoteOpened(30L)

        assertEquals(30L, history.currentNoteId)
        assertEquals(listOf(10L, 20L), history.backStack)
        assertTrue(history.canNavigateBack.value)
    }

    @Test
    fun navigateBackReturnsPoppedNoteAndPushesCurrentToForwardStack() {
        val history = NoteNavigationHistory()
        history.onNoteOpened(10L)
        history.onNoteOpened(20L)
        history.onNoteOpened(30L)

        val target = history.navigateBack()

        assertEquals(20L, target)
        assertEquals(20L, history.currentNoteId)
        assertEquals(listOf(10L), history.backStack)
        assertEquals(listOf(30L), history.forwardStack)
        assertTrue(history.canNavigateBack.value)
        assertTrue(history.canNavigateForward.value)
    }

    @Test
    fun navigateBackToBeginningOfHistoryEmptiesBackStack() {
        val history = NoteNavigationHistory()
        history.onNoteOpened(10L)
        history.onNoteOpened(20L)

        val target = history.navigateBack()

        assertEquals(10L, target)
        assertEquals(10L, history.currentNoteId)
        assertTrue(history.backStack.isEmpty())
        assertEquals(listOf(20L), history.forwardStack)
        assertFalse(history.canNavigateBack.value)
        assertTrue(history.canNavigateForward.value)
    }

    @Test
    fun navigateBackWhenEmptyReturnsNull() {
        val history = NoteNavigationHistory()
        history.onNoteOpened(10L)

        val target = history.navigateBack()

        assertNull(target)
        assertEquals(10L, history.currentNoteId)
        assertTrue(history.backStack.isEmpty())
        assertFalse(history.canNavigateBack.value)
    }

    @Test
    fun navigateForwardPopsFromForwardStackAndPushesToBackStack() {
        val history = NoteNavigationHistory()
        history.onNoteOpened(10L)
        history.onNoteOpened(20L)
        history.onNoteOpened(30L)
        history.navigateBack()
        history.navigateBack()

        val target1 = history.navigateForward()
        assertEquals(20L, target1)
        assertEquals(20L, history.currentNoteId)
        assertEquals(listOf(10L), history.backStack)
        assertEquals(listOf(30L), history.forwardStack)
        assertTrue(history.canNavigateBack.value)
        assertTrue(history.canNavigateForward.value)

        val target2 = history.navigateForward()
        assertEquals(30L, target2)
        assertEquals(30L, history.currentNoteId)
        assertEquals(listOf(10L, 20L), history.backStack)
        assertTrue(history.forwardStack.isEmpty())
        assertTrue(history.canNavigateBack.value)
        assertFalse(history.canNavigateForward.value)
    }

    @Test
    fun navigateForwardWhenEmptyReturnsNull() {
        val history = NoteNavigationHistory()
        history.onNoteOpened(10L)
        history.onNoteOpened(20L)

        val target = history.navigateForward()

        assertNull(target)
        assertEquals(20L, history.currentNoteId)
        assertFalse(history.canNavigateForward.value)
    }

    @Test
    fun openingNewNoteAfterNavigatingBackTruncatesForwardStack() {
        val history = NoteNavigationHistory()
        history.onNoteOpened(10L)
        history.onNoteOpened(20L)
        history.onNoteOpened(30L)
        history.navigateBack()

        history.onNoteOpened(40L)

        assertEquals(40L, history.currentNoteId)
        assertEquals(listOf(10L, 20L), history.backStack)
        assertTrue(history.forwardStack.isEmpty())
        assertTrue(history.canNavigateBack.value)
        assertFalse(history.canNavigateForward.value)
    }

    @Test
    fun historyCapsAtMaximumSizeDroppingOldestEntries() {
        val history = NoteNavigationHistory(maxHistorySize = 3)
        history.onNoteOpened(1L)
        history.onNoteOpened(2L)
        history.onNoteOpened(3L)
        history.onNoteOpened(4L)
        history.onNoteOpened(5L)

        assertEquals(5L, history.currentNoteId)
        assertEquals(listOf(2L, 3L, 4L), history.backStack)
        assertEquals(3, history.backStack.size)
    }

    @Test
    fun onNoteDeletedRemovesNoteFromBackAndForwardStacks() {
        val history = NoteNavigationHistory()
        history.onNoteOpened(10L)
        history.onNoteOpened(20L)
        history.onNoteOpened(30L)
        history.onNoteOpened(40L)
        history.navigateBack()
        history.navigateBack()

        history.onNoteDeleted(30L)
        assertEquals(listOf(40L), history.forwardStack)

        history.onNoteDeleted(10L)
        assertTrue(history.backStack.isEmpty())
        assertFalse(history.canNavigateBack.value)

        history.onNoteDeleted(20L)
        assertNull(history.currentNoteId)
    }

    @Test
    fun clearResetsAllStacksAndFlows() {
        val history = NoteNavigationHistory()
        history.onNoteOpened(10L)
        history.onNoteOpened(20L)
        history.navigateBack()

        history.clear()

        assertNull(history.currentNoteId)
        assertTrue(history.backStack.isEmpty())
        assertTrue(history.forwardStack.isEmpty())
        assertFalse(history.canNavigateBack.value)
        assertFalse(history.canNavigateForward.value)
    }
}
