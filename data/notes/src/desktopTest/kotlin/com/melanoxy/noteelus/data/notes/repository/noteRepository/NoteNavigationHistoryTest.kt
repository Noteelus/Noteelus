package com.melanoxy.noteelus.data.notes.repository.noteRepository

import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteNavigationHistory.Entry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The notes opened in a run, as Précédent and Suivant go through them
class NoteNavigationHistoryTest {

    private val history = NoteNavigationHistory()
    private val state get() = history.state.value
    private val back get() = state.back.map { it.noteId }
    private val forward get() = state.forward.map { it.noteId }
    private val current get() = state.current?.noteId

    @Test
    fun aRunStartsWithNoWhereToGo() {
        assertFalse(state.canGoBack)
        assertFalse(state.canGoForward)
        assertNull(history.previous)
        assertNull(history.next)
        history.wentBack()
        history.wentForward()
        assertEquals(NoteNavigationHistory.State(), state)
    }

    @Test
    fun theFirstNoteOpenedHasNothingBeforeIt() {
        history.opened(1)
        assertEquals(1, current)
        assertFalse(state.canGoBack)
    }

    @Test
    fun eachNoteOpenedGoesAfterTheOneLeft() {
        listOf(1L, 2L, 3L).forEach { history.opened(it) }
        assertEquals(listOf(1L, 2L), back)
        assertEquals(3, current)
        assertEquals(2, history.previous)
    }

    @Test
    fun theOpenNoteOpenedAgainChangesNothing() {
        history.opened(1)
        history.opened(2, byLink = true)
        val before = state
        history.opened(2)
        assertEquals(before, state)
    }

    @Test
    fun backThenForwardComeToTheSameNotes() {
        listOf(1L, 2L, 3L).forEach { history.opened(it) }
        history.wentBack()
        assertEquals(listOf(1L) to 2L, back to current)
        assertEquals(listOf(3L), forward)
        history.wentBack()
        assertEquals(1, current)
        assertEquals(listOf(3L, 2L), forward)
        assertEquals(2, history.next)
        history.wentForward()
        assertEquals(Triple(listOf(1L), 2L, listOf(3L)), Triple(back, current, forward))
    }

    @Test
    fun aNoteOpenedAfterGoingBackForgetsWhatWasForward() {
        listOf(1L, 2L, 3L).forEach { history.opened(it) }
        history.wentBack()
        history.opened(4)
        assertEquals(listOf(1L, 2L), back)
        assertFalse(state.canGoForward)
    }

    @Test
    fun aDraftIsNoPlaceToComeBackTo() {
        history.opened(1)
        history.opened(null)
        assertNull(current)
        assertEquals(listOf(1L), back)
        history.opened(2)
        assertEquals(listOf(1L), back, "the draft left no entry")
        // Back from a draft leaves nothing forward
        history.opened(null)
        history.wentBack()
        assertEquals(2, current)
        assertFalse(state.canGoForward)
    }

    @Test
    fun onlyTheNoteALinkLedToNamesWhereItCameFrom() {
        history.opened(1)
        assertNull(state.linkOrigin)
        history.opened(2, byLink = true)
        assertEquals(1, state.linkOrigin)
        history.opened(3)
        assertNull(state.linkOrigin, "opened another way")
        history.wentBack()
        assertEquals(1, state.linkOrigin, "back on the note the link led to")
        history.wentBack()
        assertNull(state.linkOrigin)
        history.wentForward()
        assertEquals(1, state.linkOrigin)
    }

    @Test
    fun aLinkFollowedFromADraftLeadsBackToNothing() {
        history.opened(1, byLink = true)
        assertEquals(Entry(1, byLink = false), state.current)
    }

    @Test
    fun theOldestNotesAreForgottenPastTheSize() {
        val small = NoteNavigationHistory(size = 3)
        (1L..6L).forEach { small.opened(it) }
        assertEquals(listOf(3L, 4L, 5L), small.state.value.back.map { it.noteId })
        repeat(3) { small.wentBack() }
        assertEquals(3, small.state.value.current?.noteId)
        assertFalse(small.state.value.canGoBack)
        assertEquals(listOf(6L, 5L, 4L), small.state.value.forward.map { it.noteId })
    }

    @Test
    fun aNoteDeletedIsNowhereInTheHistory() {
        listOf(1L, 2L, 3L, 2L, 4L).forEach { history.opened(it) }
        history.wentBack()
        history.wentBack()
        // back 1 2, current 3, forward 4 2
        history.forget(2)
        assertEquals(Triple(listOf(1L), 3L, listOf(4L)), Triple(back, current, forward))
        assertEquals(setOf(1L, 3L, 4L), history.noteIds)
    }

    @Test
    fun aNoteNotInTheHistoryChangesNothing() {
        history.opened(1)
        history.opened(2, byLink = true)
        val before = state
        history.forget(9)
        assertEquals(before, state)
    }

    @Test
    fun twoEntriesOfOneNoteAroundTheDeletedOneAreOne() {
        // 1, 2, 1: once 2 is deleted, Précédent has nowhere to go from 1
        listOf(1L, 2L, 1L).forEach { history.opened(it) }
        history.forget(2)
        assertEquals(1, current)
        assertFalse(state.canGoBack)

        // And inside what is back: 1, 2, 1, 3
        val other = NoteNavigationHistory()
        listOf(1L, 2L, 1L, 3L).forEach { other.opened(it) }
        other.forget(2)
        assertEquals(listOf(1L), other.state.value.back.map { it.noteId })

        // And forward of the open one: on 1, with 2 then 1 forward
        val third = NoteNavigationHistory()
        listOf(1L, 2L, 1L).forEach { third.opened(it) }
        third.wentBack()
        third.wentBack()
        third.forget(2)
        assertFalse(third.state.value.canGoForward)
    }

    @Test
    fun theNoteReachedFromTheDeletedOneNoLongerLeadsBack() {
        // 1, then 2, then 3 by a link of 2: with 2 gone, the arrow of 3 would lead to 1
        history.opened(1)
        history.opened(2)
        history.opened(3, byLink = true)
        history.forget(2)
        assertEquals(listOf(1L), back)
        assertNull(state.linkOrigin)
        assertTrue(state.canGoBack, "Précédent still goes to 1")
    }

    @Test
    fun aLinkKeepsItsOriginWhenAnotherNoteIsDeleted() {
        history.opened(1)
        history.opened(2)
        history.opened(3, byLink = true)
        history.forget(1)
        assertEquals(2, state.linkOrigin)
    }

    @Test
    fun theOpenNoteDeletedLeavesADraftsPlace() {
        history.opened(1)
        history.opened(2)
        history.forget(2)
        assertNull(current)
        assertEquals(listOf(1L), back)
    }
}
