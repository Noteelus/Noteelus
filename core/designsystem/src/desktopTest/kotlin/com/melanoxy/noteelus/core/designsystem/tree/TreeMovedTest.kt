package com.melanoxy.noteelus.core.designsystem.tree

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.melanoxy.noteelus.core.designsystem.tree.node.Leaf
import com.melanoxy.noteelus.core.designsystem.tree.tree.Tree
import com.melanoxy.noteelus.testing.core.TestScene
import javax.swing.SwingUtilities
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// A tablet's panel is one piece of content that moves between two compositions: over the panes,
// then beside one. The explorer's tree keeps as its parent the composition it was born in, so
// after the move it can be recomposed before the composition that now holds it. Handing the tree
// its content again in that frame ended the app ("pending composition has not been applied")
class TreeMovedTest {

    private var isBeside by mutableStateOf(false)
    private var names by mutableStateOf(listOf("a"))
    private var tree: Tree<String>? = null

    private var scene: TestScene? = null

    @AfterTest
    fun close() {
        scene?.close()
    }

    private fun mount(): TestScene = TestScene(isDrawnByTheTestOnlyAtFirst = true) {
        // Read by the window's composition, which hands it down as the main screen hands its
        // state to the panel: the composition that holds the panel hears of it during the frame,
        // after the tree was recomposed
        val shown = names
        val panel = remember {
            movableContentOf<List<String>> { list -> tree = Tree { list.forEach { Leaf(it) } } }
        }
        // Born in the window's composition, as the panel over the panes
        if (!isBeside) panel(shown)
        // Then inside another composition, as the panel beside a pane
        BoxWithConstraints { if (isBeside) panel(shown) }
    }.also { scene = it; repeat(3) { _ -> it.renderFrame() } }

    private fun TestScene.frames() = repeat(3) { renderFrame() }

    // A state changed where the window changes it, between two frames
    private fun onUi(change: () -> Unit) = SwingUtilities.invokeAndWait(change)

    private fun rows(): List<String> = tree!!.nodes.map { it.name }

    // A row selected and a new list given in the same frame, as a tap on a note does
    private fun TestScene.selectARowAndChangeTheList() {
        onUi {
            tree!!.selectNode(tree!!.nodes.first())
            names = listOf("a", "b")
        }
        frames()
    }

    @Test
    fun aTreeMovedToAnotherCompositionTakesARowAndItsListChangingInOneFrame() {
        val scene = mount()
        onUi { isBeside = true }
        scene.frames()
        assertEquals(listOf("a"), rows())

        scene.selectARowAndChangeTheList()

        assertEquals(listOf("a", "b"), rows())
        assertEquals(listOf("a"), tree!!.selectedNodes.map { it.name })
    }

    @Test
    fun aTreeThatStayedWhereItWasBornTakesThemToo() {
        val scene = mount()

        scene.selectARowAndChangeTheList()

        assertEquals(listOf("a", "b"), rows())
        assertEquals(listOf("a"), tree!!.selectedNodes.map { it.name })
    }

    @Test
    fun aTreeKeepsItsRowsAndItsSelectionThroughTheMove() {
        val scene = mount()
        onUi { tree!!.selectNode(tree!!.nodes.first()) }
        scene.frames()
        val before = tree

        onUi { isBeside = true }
        scene.frames()

        assertEquals(before, tree)
        assertEquals(listOf("a"), rows())
        assertEquals(listOf("a"), tree!!.selectedNodes.map { it.name })
    }
}
