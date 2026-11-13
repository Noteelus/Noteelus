package com.melanoxy.noteelus.data.repository.noteRepository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteNavigationHistoryStressTest {

    // =========================================================================
    // 1. BOUNDARY CONDITIONS: Empty history & Fresh launch
    // =========================================================================

    @Test
    fun freshLaunchWithoutInitialNoteBehavesSafelyOnAllOperations() {
        val history = NoteNavigationHistory()

        assertNull(history.currentNoteId)
        assertTrue(history.backStack.isEmpty())
        assertTrue(history.forwardStack.isEmpty())
        assertFalse(history.canNavigateBack.value)
        assertFalse(history.canNavigateForward.value)

        // Calling back on empty history
        assertNull(history.navigateBack())
        assertNull(history.currentNoteId)
        assertFalse(history.canNavigateBack.value)
        assertFalse(history.canNavigateForward.value)

        // Calling forward on empty history
        assertNull(history.navigateForward())
        assertNull(history.currentNoteId)
        assertFalse(history.canNavigateBack.value)
        assertFalse(history.canNavigateForward.value)

        // Calling onNoteDeleted on empty history
        history.onNoteDeleted(999L)
        assertNull(history.currentNoteId)
        assertFalse(history.canNavigateBack.value)
        assertFalse(history.canNavigateForward.value)

        // Calling clear on empty history
        history.clear()
        assertNull(history.currentNoteId)
        assertFalse(history.canNavigateBack.value)
        assertFalse(history.canNavigateForward.value)
    }

    @Test
    fun freshLaunchWithInitialNoteDoesNotPopulateBackOrForwardStacks() {
        val history = NoteNavigationHistory(initialNoteId = 42L)

        assertEquals(42L, history.currentNoteId)
        assertTrue(history.backStack.isEmpty())
        assertTrue(history.forwardStack.isEmpty())
        assertFalse(history.canNavigateBack.value)
        assertFalse(history.canNavigateForward.value)

        // Back returns null and does not clear currentNoteId
        assertNull(history.navigateBack())
        assertEquals(42L, history.currentNoteId)
        assertFalse(history.canNavigateBack.value)
        assertFalse(history.canNavigateForward.value)

        // Forward returns null and does not clear currentNoteId
        assertNull(history.navigateForward())
        assertEquals(42L, history.currentNoteId)
        assertFalse(history.canNavigateBack.value)
        assertFalse(history.canNavigateForward.value)
    }

    @Test
    fun repetitiveEmptyNavigationCallsNeverProduceInvalidState() {
        val history = NoteNavigationHistory()
        repeat(50) {
            assertNull(history.navigateBack())
            assertNull(history.navigateForward())
        }
        assertNull(history.currentNoteId)
        assertTrue(history.backStack.isEmpty())
        assertTrue(history.forwardStack.isEmpty())
        assertFalse(history.canNavigateBack.value)
        assertFalse(history.canNavigateForward.value)
    }

    // =========================================================================
    // 2. CAPACITY & EVICTION LIMITS: Stress-testing maxHistorySize = 50 & Custom sizes
    // =========================================================================

    @Test
    fun defaultCapacityOf50StrictlyCapsBackStackEvictingOldest() {
        val history = NoteNavigationHistory() // default maxHistorySize = 50

        // Open 120 distinct notes
        for (id in 1L..120L) {
            history.onNoteOpened(id)
        }

        assertEquals(120L, history.currentNoteId)
        assertEquals(50, history.backStack.size, "BackStack must never exceed maxHistorySize = 50")
        assertTrue(history.canNavigateBack.value)
        assertFalse(history.canNavigateForward.value)

        // Oldest 70 notes (1..70) should have been evicted FIFO
        val expectedBack = (70L..119L).toList()
        assertEquals(expectedBack, history.backStack)

        // Navigate back through all 50 entries
        for (expected in 119L downTo 70L) {
            assertTrue(history.canNavigateBack.value)
            val popped = history.navigateBack()
            assertEquals(expected, popped)
            assertEquals(expected, history.currentNoteId)
        }

        // At this point backStack should be empty, forwardStack capped at 50
        assertFalse(history.canNavigateBack.value)
        assertTrue(history.backStack.isEmpty())
        assertNull(history.navigateBack(), "51st back must return null")

        // Forward stack should contain 71..120 in pop order
        assertEquals(50, history.forwardStack.size)
        assertTrue(history.canNavigateForward.value)

        // Navigate forward through all 50 entries
        for (expected in 71L..120L) {
            assertTrue(history.canNavigateForward.value)
            val popped = history.navigateForward()
            assertEquals(expected, popped)
            assertEquals(expected, history.currentNoteId)
        }

        assertFalse(history.canNavigateForward.value)
        assertTrue(history.forwardStack.isEmpty())
        assertNull(history.navigateForward(), "51st forward must return null")
    }

    @Test
    fun smallCapacityLimitsLike3BehavePredictablyWithoutOffByOne() {
        val history = NoteNavigationHistory(maxHistorySize = 3)

        history.onNoteOpened(1L)
        history.onNoteOpened(2L)
        history.onNoteOpened(3L)
        history.onNoteOpened(4L)
        history.onNoteOpened(5L)

        // Back stack: [2, 3, 4], current: 5
        assertEquals(5L, history.currentNoteId)
        assertEquals(listOf(2L, 3L, 4L), history.backStack)

        assertEquals(4L, history.navigateBack())
        assertEquals(3L, history.navigateBack())
        assertEquals(2L, history.navigateBack())
        assertNull(history.navigateBack())

        assertEquals(2L, history.currentNoteId)
        assertTrue(history.backStack.isEmpty())
        assertFalse(history.canNavigateBack.value)

        // Forward stack: [5, 4, 3] (max 3)
        assertEquals(listOf(5L, 4L, 3L), history.forwardStack)
        assertEquals(3L, history.navigateForward())
        assertEquals(4L, history.navigateForward())
        assertEquals(5L, history.navigateForward())
        assertNull(history.navigateForward())
    }

    @Test
    fun extremeCapacityLimitOf1WorksAccurately() {
        val history = NoteNavigationHistory(maxHistorySize = 1)

        history.onNoteOpened(10L)
        history.onNoteOpened(20L)
        assertEquals(listOf(10L), history.backStack)

        history.onNoteOpened(30L)
        assertEquals(listOf(20L), history.backStack)

        val back = history.navigateBack()
        assertEquals(20L, back)
        assertEquals(listOf(30L), history.forwardStack)
        assertTrue(history.backStack.isEmpty())

        val forward = history.navigateForward()
        assertEquals(30L, forward)
        assertEquals(listOf(20L), history.backStack)
        assertTrue(history.forwardStack.isEmpty())
    }

    // =========================================================================
    // 3. ALTERNATING SEQUENCES & CONSECUTIVE DUPLICATES
    // =========================================================================

    @Test
    fun consecutiveDuplicateNoteOpensAreIgnoredWithoutStackPollution() {
        val history = NoteNavigationHistory()

        history.onNoteOpened(1L)
        history.onNoteOpened(1L)
        history.onNoteOpened(1L)

        assertEquals(1L, history.currentNoteId)
        assertTrue(history.backStack.isEmpty())
        assertFalse(history.canNavigateBack.value)

        history.onNoteOpened(2L)
        history.onNoteOpened(2L)

        assertEquals(2L, history.currentNoteId)
        assertEquals(listOf(1L), history.backStack)
        assertTrue(history.canNavigateBack.value)

        // Navigate back to 1
        history.navigateBack()
        assertEquals(1L, history.currentNoteId)
        assertEquals(listOf(2L), history.forwardStack)

        // Opening 1 again while current is 1 must NOT purge forwardStack
        history.onNoteOpened(1L)
        assertEquals(listOf(2L), history.forwardStack, "Re-opening current note must not discard forward stack")
    }

    @Test
    fun alternatingSequencesPingPongCorrectlyAcrossBackAndForward() {
        val history = NoteNavigationHistory(maxHistorySize = 10)

        // A -> B -> A -> B -> A
        val seq = listOf(100L, 200L, 100L, 200L, 100L)
        seq.forEach { history.onNoteOpened(it) }

        assertEquals(100L, history.currentNoteId)
        assertEquals(listOf(100L, 200L, 100L, 200L), history.backStack)

        assertEquals(200L, history.navigateBack())
        assertEquals(100L, history.navigateBack())
        assertEquals(200L, history.navigateBack())
        assertEquals(100L, history.navigateBack())
        assertNull(history.navigateBack())

        assertEquals(100L, history.currentNoteId)
        assertTrue(history.backStack.isEmpty())

        assertEquals(200L, history.navigateForward())
        assertEquals(100L, history.navigateForward())
        assertEquals(200L, history.navigateForward())
        assertEquals(100L, history.navigateForward())
        assertNull(history.navigateForward())
    }

    // =========================================================================
    // 4. BRANCHING HISTORY: Forward stack truncation
    // =========================================================================

    @Test
    fun branchingHistoryDiscardsForwardStackAtAnyDepth() {
        val history = NoteNavigationHistory()

        // Path 1: 1 -> 2 -> 3 -> 4
        history.onNoteOpened(1L)
        history.onNoteOpened(2L)
        history.onNoteOpened(3L)
        history.onNoteOpened(4L)

        // Step back twice: 4 -> 3 -> 2
        history.navigateBack() // to 3
        history.navigateBack() // to 2
        assertEquals(2L, history.currentNoteId)
        assertEquals(listOf(4L, 3L), history.forwardStack)
        assertTrue(history.canNavigateForward.value)

        // Branching: Open 99 instead of going forward
        history.onNoteOpened(99L)

        // Forward stack MUST be completely emptied
        assertEquals(99L, history.currentNoteId)
        assertTrue(history.forwardStack.isEmpty())
        assertFalse(history.canNavigateForward.value)
        assertEquals(listOf(1L, 2L), history.backStack)
        assertTrue(history.canNavigateBack.value)

        // Moving back follows the branched history
        assertEquals(2L, history.navigateBack())
        assertEquals(1L, history.navigateBack())
        assertNull(history.navigateBack())
    }

    // =========================================================================
    // 5. DELETING NOTES: onNoteDeleted in complex topologies
    // =========================================================================

    @Test
    fun deletingNotePresentInBothBackAndForwardStacksRemovesAllInstances() {
        val history = NoteNavigationHistory()

        // 1 -> 2 -> 1 -> 3 -> 1 -> 4
        history.onNoteOpened(1L)
        history.onNoteOpened(2L)
        history.onNoteOpened(1L)
        history.onNoteOpened(3L)
        history.onNoteOpened(1L)
        history.onNoteOpened(4L)

        // Back twice: cur is 1, forward has [4, 1]
        history.navigateBack() // cur 1, fwd [4]
        history.navigateBack() // cur 3, fwd [4, 1]

        // At this point:
        // backStack: [1, 2, 1]
        // current: 3
        // forwardStack: [4, 1]
        assertTrue(1L in history.backStack)
        assertTrue(1L in history.forwardStack)

        // Delete note 1
        history.onNoteDeleted(1L)

        // Note 1 must be gone from everywhere!
        assertEquals(listOf(2L), history.backStack)
        assertEquals(listOf(4L), history.forwardStack)
        assertEquals(3L, history.currentNoteId)
        assertTrue(history.canNavigateBack.value)
        assertTrue(history.canNavigateForward.value)

        // Navigation should only visit 2 (back) and 4 (forward)
        assertEquals(2L, history.navigateBack())
        assertNull(history.navigateBack())

        assertEquals(3L, history.navigateForward())
        assertEquals(4L, history.navigateForward())
        assertNull(history.navigateForward())
    }

    @Test
    fun deletingCurrentNoteSetsCurrentToNullAndLeavesStacksClean() {
        val history = NoteNavigationHistory()

        history.onNoteOpened(10L)
        history.onNoteOpened(20L)
        history.onNoteOpened(30L)
        history.navigateBack() // cur = 20, back = [10], fwd = [30]

        history.onNoteDeleted(20L)

        assertNull(history.currentNoteId)
        assertEquals(listOf(10L), history.backStack)
        assertEquals(listOf(30L), history.forwardStack)
        assertTrue(history.canNavigateBack.value)
        assertTrue(history.canNavigateForward.value)

        // When current is null, navigating back does not push null to forwardStack
        val backTarget = history.navigateBack()
        assertEquals(10L, backTarget)
        assertEquals(10L, history.currentNoteId)
        assertEquals(listOf(30L), history.forwardStack, "Null currentNoteId must not be added to forwardStack")

        // Now delete note 10 as current
        history.onNoteDeleted(10L)
        assertNull(history.currentNoteId)

        // When current is null, navigating forward does not push null to backStack
        val fwdTarget = history.navigateForward()
        assertEquals(30L, fwdTarget)
        assertEquals(30L, history.currentNoteId)
        assertTrue(history.backStack.isEmpty(), "Null currentNoteId must not be added to backStack")
    }

    @Test
    fun deletingNonExistentNoteIsSafeNoOp() {
        val history = NoteNavigationHistory()
        history.onNoteOpened(1L)
        history.onNoteOpened(2L)

        history.onNoteDeleted(9999L)
        assertEquals(2L, history.currentNoteId)
        assertEquals(listOf(1L), history.backStack)
        assertTrue(history.forwardStack.isEmpty())
    }

    // =========================================================================
    // 6. RAPID STRESS & CONCURRENT INTERLEAVING
    // =========================================================================

    @Test
    fun rapidAlternatingBackAndForwardMaintainsStateFlowIntegrity() {
        val history = NoteNavigationHistory()
        history.onNoteOpened(1L)
        history.onNoteOpened(2L)

        // Hammer back/forward 500 times
        repeat(500) {
            val back = history.navigateBack()
            assertEquals(1L, back)
            assertFalse(history.canNavigateBack.value)
            assertTrue(history.canNavigateForward.value)

            val fwd = history.navigateForward()
            assertEquals(2L, fwd)
            assertTrue(history.canNavigateBack.value)
            assertFalse(history.canNavigateForward.value)
        }
    }

    @Test
    fun concurrentMultiCoroutinesDoNotCorruptStateOrThrow() = runBlocking {
        val history = NoteNavigationHistory(maxHistorySize = 20)

        // 8 concurrent coroutines hammering random history operations
        val jobs = (1..8).map { threadId ->
            async(Dispatchers.Default) {
                val random = Random(threadId * 1000)
                repeat(200) {
                    when (random.nextInt(5)) {
                        0 -> history.onNoteOpened(random.nextLong(1, 10))
                        1 -> history.navigateBack()
                        2 -> history.navigateForward()
                        3 -> history.onNoteDeleted(random.nextLong(1, 10))
                        4 -> if (random.nextInt(20) == 0) history.clear()
                    }
                }
            }
        }

        jobs.awaitAll()

        // Post-concurrency sanity check
        val state = history.state.first()
        assertTrue(state.backStack.size <= 20, "backStack must respect maxHistorySize under concurrency")
        assertTrue(state.forwardStack.size <= 20, "forwardStack must respect maxHistorySize under concurrency")

        // Flow sync verification
        assertEquals(state.backStack.isNotEmpty(), history.canNavigateBack.value)
        assertEquals(state.forwardStack.isNotEmpty(), history.canNavigateForward.value)
    }
}
