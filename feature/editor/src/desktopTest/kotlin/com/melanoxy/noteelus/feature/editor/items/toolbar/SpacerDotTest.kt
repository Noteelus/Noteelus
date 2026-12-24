package com.melanoxy.noteelus.feature.editor.items.toolbar

import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowMoveDown
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Focus2
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.core.designsystem.theme.SmallPadding
import com.melanoxy.noteelus.core.designsystem.toolbar.ToolbarItem
import com.melanoxy.noteelus.core.designsystem.toolbar.sideBlank
import com.melanoxy.noteelus.core.designsystem.toolbar.spacerDotShift
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The dot between two groups of the toolbar sits halfway between the drawings, not between the boxes
class SpacerDotTest {

    @Test
    fun theBlankBesideADrawingCountsItsStroke() {
        // The arrow runs from 9 to 15 of 24, its stroke of 2 adds 1 on each side
        val arrow = ActionbarIconPack.ArrowMoveDown.sideBlank()
        assertEquals(8f / 24, arrow.left, 0.01f)
        assertEquals(8f / 24, arrow.right, 0.01f)
        // The target runs from 3 to 21
        val target = ActionbarIconPack.Focus2.sideBlank()
        assertEquals(2f / 24, target.left, 0.01f)
    }

    @Test
    fun theDotMovesTowardTheNarrowDrawing() {
        val items = listOf(
            ToolbarItem(icon = ActionbarIconPack.ArrowMoveDown),
            ToolbarItem(isSpacer = true),
            ToolbarItem(icon = ActionbarIconPack.Focus2),
        )
        val drawn = 22.dp - SmallPadding * 2
        // Half the difference of the blanks, 8/24 against 2/24, toward the arrow
        assertEquals((drawn * (-3f / 24)).value, spacerDotShift(items, 1, 22.dp).value, 0.01f)
    }

    @Test
    fun aDotBetweenTwoAlikeDrawingsStays() {
        val items = listOf(
            ToolbarItem(icon = ActionbarIconPack.Trash),
            ToolbarItem(isSpacer = true),
            ToolbarItem(icon = ActionbarIconPack.Trash),
        )
        assertTrue(abs(spacerDotShift(items, 1, 22.dp).value) < 0.01f)
        assertEquals(0.dp, spacerDotShift(items.take(2), 1, 22.dp))
    }
}
