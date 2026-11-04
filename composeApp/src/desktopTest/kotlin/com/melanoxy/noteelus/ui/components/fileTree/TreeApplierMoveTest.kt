package com.melanoxy.noteelus.ui.components.fileTree

import com.melanoxy.noteelus.ui.components.fileTree.node.BranchNode
import com.melanoxy.noteelus.ui.components.fileTree.node.LeafNode
import com.melanoxy.noteelus.ui.components.fileTree.node.Node
import com.melanoxy.noteelus.ui.components.fileTree.node.TreeApplier
import kotlin.test.Test
import kotlin.test.assertEquals

class TreeApplierMoveTest {

    private fun leaf(name: String, depth: Int = 0): LeafNode<String> =
        LeafNode(content = name, depth = depth, name = name)

    private fun branch(name: String, depth: Int = 0): BranchNode<String> =
        BranchNode(content = name, depth = depth, name = name)

    private fun applierWith(vararg nodes: Node<String>): TreeApplier<String> {
        val applier = TreeApplier<String>()
        nodes.forEachIndexed { index, node ->
            applier.insertTopDown(index, node)
        }
        return applier
    }

    private fun TreeApplier<String>.nodeNames(): List<String> =
        children.map { it.name }

    @Test
    fun moveDownAtStart() {
        val applier = applierWith(leaf("A"), leaf("B"), leaf("C"), leaf("D"))
        // Move item at 0 down one slot: in Compose, to is before removal so to = 0 + 2 = 2
        applier.move(from = 0, to = 2, count = 1)
        assertEquals(listOf("B", "A", "C", "D"), applier.nodeNames())
    }

    @Test
    fun moveDownAtMiddle() {
        val applier = applierWith(leaf("A"), leaf("B"), leaf("C"), leaf("D"))
        // Move item at 1 down one slot: to = 1 + 2 = 3
        applier.move(from = 1, to = 3, count = 1)
        assertEquals(listOf("A", "C", "B", "D"), applier.nodeNames())
    }

    @Test
    fun moveDownAtEndSecondToLastGoesLast() {
        val applier = applierWith(leaf("A"), leaf("B"), leaf("C"), leaf("D"))
        // Move second-to-last item (index 2) down one slot to end: to = 2 + 2 = 4
        applier.move(from = 2, to = 4, count = 1)
        assertEquals(listOf("A", "B", "D", "C"), applier.nodeNames())
    }

    @Test
    fun moveUpAtMiddle() {
        val applier = applierWith(leaf("A"), leaf("B"), leaf("C"), leaf("D"))
        // Move item at 2 up one slot: to = 2 - 1 = 1
        applier.move(from = 2, to = 1, count = 1)
        assertEquals(listOf("A", "C", "B", "D"), applier.nodeNames())
    }

    @Test
    fun moveUpAtEnd() {
        val applier = applierWith(leaf("A"), leaf("B"), leaf("C"), leaf("D"))
        // Move last item at 3 up one slot: to = 3 - 1 = 2
        applier.move(from = 3, to = 2, count = 1)
        assertEquals(listOf("A", "B", "D", "C"), applier.nodeNames())
    }

    @Test
    fun moveUpSecondGoesFirst() {
        val applier = applierWith(leaf("A"), leaf("B"), leaf("C"), leaf("D"))
        // Move second item at 1 up to first: to = 1 - 1 = 0
        applier.move(from = 1, to = 0, count = 1)
        assertEquals(listOf("B", "A", "C", "D"), applier.nodeNames())
    }

    @Test
    fun nestedNodesWithDifferentDepthsMoveDownAndUp() {
        val root = branch("root", depth = 0)
        val child1 = branch("child1", depth = 1)
        val leaf1 = leaf("leaf1", depth = 2)
        val child2 = leaf("child2", depth = 1)
        val root2 = branch("root2", depth = 0)

        val applier = applierWith(root, child1, leaf1, child2, root2)

        // Move child1 (index 1) down one slot: to = 1 + 2 = 3
        applier.move(from = 1, to = 3, count = 1)
        assertEquals(listOf("root", "leaf1", "child1", "child2", "root2"), applier.nodeNames())
        assertEquals(listOf(0, 2, 1, 1, 0), applier.children.map { it.depth })

        // Move child2 (now at index 3) up one slot: to = 3 - 1 = 2
        applier.move(from = 3, to = 2, count = 1)
        assertEquals(listOf("root", "leaf1", "child2", "child1", "root2"), applier.nodeNames())
        assertEquals(listOf(0, 2, 1, 1, 0), applier.children.map { it.depth })
    }

    @Test
    fun moveCountTwoDown() {
        val applier = applierWith(leaf("A"), leaf("B"), leaf("C"), leaf("D"), leaf("E"))
        // Move [A, B] (from = 0, count = 2) down past C: to = 3 (position of C + 1 before removal)
        applier.move(from = 0, to = 3, count = 2)
        assertEquals(listOf("C", "A", "B", "D", "E"), applier.nodeNames())
    }

    @Test
    fun moveCountTwoUp() {
        val applier = applierWith(leaf("A"), leaf("B"), leaf("C"), leaf("D"), leaf("E"))
        // Move [C, D] (from = 2, count = 2) up past B: to = 1
        applier.move(from = 2, to = 1, count = 2)
        assertEquals(listOf("A", "C", "D", "B", "E"), applier.nodeNames())
    }
}
