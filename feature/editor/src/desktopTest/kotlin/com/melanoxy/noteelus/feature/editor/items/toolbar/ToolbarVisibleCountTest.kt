package com.melanoxy.noteelus.feature.editor.items.toolbar

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

// How many of a toolbar's items show before its « ⋮ »: by their real widths, a spacer's dot being
// 0.4 of a button
class ToolbarVisibleCountTest {

    private val button = false
    private val dot = true
    private fun count(items: List<Boolean>, room: Int) = toolbarVisibleCount(items, room.dp, iconSize = 20.dp, overflowSize = 28.dp)

    @Test
    fun everythingShowsWhenItFitsAndNoRoomIsKeptForTheMenu() {
        // 3 buttons, a dot, 2 buttons: 100 + 8 = 108
        val items = listOf(button, button, button, dot, button, button)
        assertEquals(6, count(items, 108))
        assertEquals(6, count(items, 400))
    }

    @Test
    fun aDotCountsForItsOwnWidthNotForAButton() {
        // Six buttons and two dots: 120 + 16 = 136. Counted as eight buttons they would need 160
        val items = listOf(button, button, button, dot, button, dot, button, button)
        assertEquals(8, count(items, 136))
        assertEquals(8, count(items, 159))
    }

    @Test
    fun whatDoesNotFitLeavesRoomForTheMenuButton() {
        val items = List(10) { button } // 200
        // 150 - 28 for the menu = 122: six buttons
        assertEquals(6, count(items, 150))
        // One point short of everything: the menu takes its room
        assertEquals(8, count(items, 199))
    }

    @Test
    fun theShownItemsNeverEndOnADot() {
        // 2 buttons, a dot, then more: with room for the two and the dot only, the dot goes to the menu
        val items = listOf(button, button, dot, button, button, button)
        assertEquals(2, count(items, 40 + 8 + 28))
    }

    @Test
    fun atLeastOneItemShows() {
        assertEquals(1, count(List(5) { button }, 10))
        assertEquals(0, count(emptyList(), 10))
    }
}
