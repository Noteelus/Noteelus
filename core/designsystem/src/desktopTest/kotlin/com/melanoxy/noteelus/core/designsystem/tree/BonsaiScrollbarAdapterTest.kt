package com.melanoxy.noteelus.core.designsystem.tree

import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.tree.BonsaiStyle
import com.melanoxy.noteelus.core.designsystem.tree.bonsaiExpectedRowHeightDp
import com.melanoxy.noteelus.core.designsystem.tree.computeBonsaiContentSize
import com.melanoxy.noteelus.core.designsystem.tree.computeBonsaiScrollOffset
import com.melanoxy.noteelus.core.designsystem.tree.findBonsaiTargetItem
import com.melanoxy.noteelus.core.designsystem.tree.node.BranchNode
import com.melanoxy.noteelus.core.designsystem.tree.node.LeafNode
import com.melanoxy.noteelus.core.designsystem.tree.node.Node
import kotlin.test.Test
import kotlin.test.assertEquals

class BonsaiScrollbarAdapterTest {

    private fun prefixSumOf(heights: IntArray, spacing: Int = 0): IntArray {
        val prefix = IntArray(heights.size + 1)
        var acc = 0
        for (i in heights.indices) {
            prefix[i] = acc
            acc += heights[i] + if (i < heights.lastIndex) spacing else 0
        }
        prefix[heights.size] = acc
        return prefix
    }

    @Test
    fun heterogeneousRowsProduceExactContentHeightIndependentOfVisibleSubset() {
        // Simulates containers (46px), folders (31px), and notes (29px) mixed in the tree
        val heights = intArrayOf(36, 31, 29, 29, 29, 46, 31, 29, 29, 46, 29, 29)
        val viewport = 220.0
        val expectedTotal = heights.sum().toDouble()

        val contentSize = computeBonsaiContentSize(
            heights = heights,
            spacing = 0,
            beforePadding = 0,
            afterPadding = 0,
            viewport = viewport,
            scrollable = true,
        )
        assertEquals(expectedTotal, contentSize)
    }

    @Test
    fun scrollOffsetSnapsAtTopAndBottomAndMatchesPrefixSumInMiddle() {
        val heights = intArrayOf(36, 46, 29, 29, 31, 29, 46, 29)
        val spacing = 2
        val viewport = 120.0
        val contentSize = computeBonsaiContentSize(
            heights = heights,
            spacing = spacing,
            beforePadding = 0,
            afterPadding = 0,
            viewport = viewport,
            scrollable = true,
        )
        val maxOffset = contentSize - viewport

        assertEquals(
            0.0,
            computeBonsaiScrollOffset(
                heights = heights,
                spacing = spacing,
                firstVisibleIndex = 0,
                firstVisibleOffset = 0,
                viewport = viewport,
                contentSize = contentSize,
                canScrollBackward = false,
                canScrollForward = true,
            ),
        )
        assertEquals(
            maxOffset,
            computeBonsaiScrollOffset(
                heights = heights,
                spacing = spacing,
                firstVisibleIndex = 3,
                firstVisibleOffset = -12,
                viewport = viewport,
                contentSize = contentSize,
                canScrollBackward = true,
                canScrollForward = false,
            ),
        )
        // Before item index 3: (36+2) + (46+2) + (29+2) = 117; minus first.offset (-14) = 131
        assertEquals(
            131.0,
            computeBonsaiScrollOffset(
                heights = heights,
                spacing = spacing,
                firstVisibleIndex = 3,
                firstVisibleOffset = -14,
                viewport = viewport,
                contentSize = contentSize,
                canScrollBackward = true,
                canScrollForward = true,
            ),
        )
    }

    @Test
    fun nonScrollableListReportsViewportAsContentSize() {
        val heights = intArrayOf(36, 29, 29)
        val viewport = 300.0
        assertEquals(
            viewport,
            computeBonsaiContentSize(
                heights = heights,
                spacing = 0,
                beforePadding = 0,
                afterPadding = 0,
                viewport = viewport,
                scrollable = false,
            ),
        )
    }

    @Test
    fun findBonsaiTargetItemMapsPixelsAcrossVariableHeightRows() {
        val heights = intArrayOf(36, 46, 29, 29, 31)
        val prefix = prefixSumOf(heights, spacing = 0)
        // [0..35] -> item 0, [36..81] -> item 1, [82..110] -> item 2, [111..139] -> item 3, [140..170] -> item 4
        assertEquals(0 to 0, findBonsaiTargetItem(prefix, heights.size, 0))
        assertEquals(1 to 0, findBonsaiTargetItem(prefix, heights.size, 36))
        assertEquals(1 to 14, findBonsaiTargetItem(prefix, heights.size, 50))
        assertEquals(2 to 8, findBonsaiTargetItem(prefix, heights.size, 90))
        assertEquals(4 to 10, findBonsaiTargetItem(prefix, heights.size, 150))
    }

    @Test
    fun expectedRowHeightIncludesRowHeightTopSpacingAndVerticalPadding() {
        val container0: Node<String> = BranchNode(content = "container-0", depth = 0, key = "c0", name = "C0")
        val container1: Node<String> = BranchNode(content = "container-1", depth = 0, key = "c1", name = "C1")
        val noteNode: Node<String> = LeafNode(content = "note-1", depth = 1, key = "n1", name = "N1")

        val style = BonsaiStyle<String>(
            nodeRowHeightFor = { node -> if (node.content.startsWith("container")) 34.dp else 27.dp },
            nodeTopSpacing = { index, node ->
                if (index > 0 && node.content.startsWith("container")) 10.dp else 0.dp
            },
        )

        assertEquals(36.dp, bonsaiExpectedRowHeightDp(style, index = 0, node = container0))
        assertEquals(46.dp, bonsaiExpectedRowHeightDp(style, index = 1, node = container1))
        assertEquals(29.dp, bonsaiExpectedRowHeightDp(style, index = 2, node = noteNode))
    }
}
