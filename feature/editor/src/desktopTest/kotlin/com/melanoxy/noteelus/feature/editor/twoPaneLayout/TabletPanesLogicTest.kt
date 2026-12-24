package com.melanoxy.noteelus.feature.editor.twoPaneLayout

import com.melanoxy.noteelus.core.common.window.TabletView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// The rules of a tablet's two panes, without a screen. Widths are dp at density 1
class TabletPanesLogicTest {

    private val third = 1f / 3f
    private val twoThirds = 2f / 3f

    private fun notches(width: Float) = tabletNotches(
        widthPx = width,
        minPanePx = TabletPaneMinWidth.value,
        gapPx = TabletPaneGap.value,
        marginPx = TabletPaneMargin.value,
    )

    @Test
    fun aWindowHasTheNotchesThatLeaveEachPaneItsLeastWidth() {
        assertEquals(listOf(third, 0.5f, twoThirds), notches(1194f))
        assertEquals(listOf(0.5f), notches(834f))
        assertEquals(listOf(0.5f), notches(600f))
        // Narrower than two panes: the middle is still there
        assertEquals(listOf(0.5f), notches(400f))
    }

    @Test
    fun aHandleLetGoRestsOnTheNearestEdgeOrNotch() {
        val notches = listOf(third, 0.5f, twoThirds)
        assertEquals(0f, tabletRestingPlace(0.1f, 0f, notches))
        assertEquals(third, tabletRestingPlace(0.3f, 0f, notches))
        assertEquals(0.5f, tabletRestingPlace(0.55f, 0f, notches))
        assertEquals(twoThirds, tabletRestingPlace(0.62f, 0f, notches))
        assertEquals(1f, tabletRestingPlace(0.9f, 0f, notches))
    }

    @Test
    fun aFastThrowGoesPastTheNearestNotch() {
        val notches = listOf(third, 0.5f, twoThirds)
        assertEquals(1f, tabletRestingPlace(0.55f, 3f, notches))
        assertEquals(0f, tabletRestingPlace(0.45f, -3f, notches))
        assertEquals(twoThirds, tabletRestingPlace(0.52f, 1f, notches))
    }

    @Test
    fun aViewNeverHidesThePaneInUse() {
        assertTrue(TabletView.Rendered.hides(0))
        assertFalse(TabletView.Rendered.hides(1))
        assertTrue(TabletView.Editor.hides(1))
        assertFalse(TabletView.Editor.hides(0))
        assertFalse(TabletView.Both.hides(0))
        assertFalse(TabletView.Both.hides(1))

        TabletView.entries.forEach { kept ->
            listOf(0, 1).forEach { paneIndex ->
                val opened = tabletViewToOpen(kept, paneIndex)
                assertFalse(opened.hides(paneIndex), "$kept with pane $paneIndex")
                assertEquals(if (kept.hides(paneIndex)) TabletView.Both else kept, opened)
            }
        }
    }
}
