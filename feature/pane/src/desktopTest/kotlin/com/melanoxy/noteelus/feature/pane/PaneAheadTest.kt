package com.melanoxy.noteelus.feature.pane

import kotlin.test.Test
import kotlin.test.assertEquals

// The width one of a tablet's two panes lays its text out for: the one it shows at rest, whatever
// came before, and on the way the one it is going to, laid out once
class PaneAheadTest {

    private fun width(laid: Int, available: Int, ahead: Int = 0, isLeaving: Boolean = false, isHeld: Boolean = false) =
        paneAheadWidth(laid, available, ahead, isLeaving, isHeld, step = 40)

    @Test
    fun atRestTheTextIsAsWideAsWhatShows() {
        assertEquals(500, width(laid = 0, available = 500))
        assertEquals(500, width(laid = 320, available = 500))
        assertEquals(500, width(laid = 800, available = 500))
        // Also after a finger left it narrower than its card, or a pane on its way out came back
        assertEquals(500, width(laid = 480, available = 500))
    }

    @Test
    fun onTheWayItIsLaidOutOnceForTheArrival() {
        // The card grows from 300 to 700: the same width on every frame of the way
        for (available in listOf(300, 420, 610, 715, 700)) {
            assertEquals(700, width(laid = 700, available = available, ahead = 700 - available))
        }
        // A pane that comes back in is laid out for there at once
        assertEquals(700, width(laid = 0, available = 280, ahead = 420))
    }

    @Test
    fun aPaneOnItsWayOutKeepsItsText() {
        assertEquals(500, width(laid = 500, available = 280, ahead = -220, isLeaving = true))
        // One that was never laid out has nothing to keep
        assertEquals(280, width(laid = 0, available = 280, isLeaving = true))
    }

    @Test
    fun underAFingerTheTextFlowsAgainEveryStepAndAlwaysFits() {
        // It stays while it fits and leaves less than a step of room
        assertEquals(500, width(laid = 500, available = 500, isHeld = true))
        assertEquals(500, width(laid = 500, available = 539, isHeld = true))
        // A step of room more: the next step
        assertEquals(520, width(laid = 500, available = 540, isHeld = true))
        // No longer fitting: the step below
        assertEquals(480, width(laid = 500, available = 499, isHeld = true))
        // Where it is going is not known: what is ahead counts for nothing
        assertEquals(480, width(laid = 480, available = 510, ahead = 200, isHeld = true))
        // A pane the finger brings in, and one narrower than a step
        assertEquals(280, width(laid = 0, available = 280, isHeld = true))
        assertEquals(30, width(laid = 500, available = 30, isHeld = true))
    }
}
