package com.melanoxy.noteelus.feature.editor.items

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TableScrollAxisLockTest {

    @Test
    fun horizontalLockConsumesVerticalWobbleUntilStrongReversalOrTimeout() {
        val lock = TableScrollAxisLock()
        // Initial horizontal swipe locks Horizontal
        val d1 = lock.decide(deltaX = 2.0f, deltaY = 0.4f, isShift = false, nowMs = 100L, overWideTable = true)
        assertTrue(d1.consume)
        assertEquals(2.0f, d1.sideways)

        // Small vertical wobble stays locked Horizontal and is consumed (no vertical jitter)
        val d2 = lock.decide(deltaX = 0.8f, deltaY = 0.9f, isShift = false, nowMs = 130L, overWideTable = true)
        assertTrue(d2.consume)
        assertEquals(0.8f, d2.sideways)

        // Strong deliberate vertical reversal breaks lock
        val d3 = lock.decide(deltaX = 0.1f, deltaY = 2.0f, isShift = false, nowMs = 160L, overWideTable = true)
        assertFalse(d3.consume)
        assertEquals(0f, d3.sideways)

        // After timeout, axis resets cleanly
        val d4 = lock.decide(deltaX = 1.5f, deltaY = 0.2f, isShift = false, nowMs = 500L, overWideTable = true)
        assertTrue(d4.consume)
        assertEquals(1.5f, d4.sideways)
    }

    @Test
    fun verticalLockIgnoresMinorHorizontalDrift() {
        val lock = TableScrollAxisLock()
        // Initial vertical swipe locks Vertical
        val d1 = lock.decide(deltaX = 0.2f, deltaY = 1.5f, isShift = false, nowMs = 100L, overWideTable = true)
        assertFalse(d1.consume)
        assertEquals(0f, d1.sideways)

        // Minor horizontal drift while scrolling vertically is ignored (no horizontal jump)
        val d2 = lock.decide(deltaX = 0.9f, deltaY = 0.6f, isShift = false, nowMs = 120L, overWideTable = true)
        assertFalse(d2.consume)
        assertEquals(0f, d2.sideways)

        // Shift always forces horizontal over a wide table
        val d3 = lock.decide(deltaX = 0f, deltaY = 1.0f, isShift = true, nowMs = 140L, overWideTable = true)
        assertTrue(d3.consume)
        assertEquals(1.0f, d3.sideways)
    }
}
