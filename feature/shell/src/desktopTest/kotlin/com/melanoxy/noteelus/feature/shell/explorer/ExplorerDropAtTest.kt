package com.melanoxy.noteelus.feature.shell.explorer

import androidx.compose.ui.geometry.Rect
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.feature.shell.explorer.ContainerElement
import com.melanoxy.noteelus.feature.shell.explorer.ExplorerDrop
import com.melanoxy.noteelus.feature.shell.explorer.ExplorerElement
import com.melanoxy.noteelus.feature.shell.explorer.FolderElement
import com.melanoxy.noteelus.feature.shell.explorer.NoteElement
import com.melanoxy.noteelus.feature.shell.explorer.explorerDropAt
import com.melanoxy.noteelus.core.designsystem.tree.node.BranchNode
import com.melanoxy.noteelus.core.designsystem.tree.node.LeafNode
import com.melanoxy.noteelus.core.designsystem.tree.node.Node
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// Where a dragged row lands for each place of the pointer, and what is refused: rows of 28 px, as
// the explorer shows them
class ExplorerDropAtTest {

    private val box = ContainerEntity(id = 1, name = "Box")
    private val other = ContainerEntity(id = 2, name = "Other")
    private val inside = FolderEntity(id = 10, name = "Inside", containerId = 1)
    private val loose = FolderEntity(id = 11, name = "Loose")
    private val looseTwo = FolderEntity(id = 12, name = "Loose two")
    private fun note(id: Long, folder: FolderEntity?, container: ContainerEntity?) =
        NoteEntity(id = id, folderId = folder?.id, containerId = container?.id ?: folder?.containerId, title = "n$id", content = "")

    private val boxRow = ContainerElement(1, "Box", emptyList(), box)
    private val otherRow = ContainerElement(2, "Other", emptyList(), other)
    private val insideRow = FolderElement(10, "Inside", emptyList(), inside, container = box)
    private val inInside = NoteElement(100, "n100", inside, note(100, inside, box), container = box)
    private val directInBox = NoteElement(101, "n101", null, note(101, null, box), container = box)
    private val looseRow = FolderElement(11, "Loose", emptyList(), loose)
    private val inLoose = NoteElement(110, "n110", loose, note(110, loose, null))
    private val inLooseTwo = NoteElement(111, "n111", loose, note(111, loose, null))
    private val looseTwoRow = FolderElement(12, "Loose two", emptyList(), looseTwo)

    // Box open with its folder open, Other closed, Loose open, Loose two closed
    private val nodes: List<Node<ExplorerElement>> = listOf(
        BranchNode(boxRow, 0, key = "box"),
        BranchNode(insideRow, 1, key = "inside"),
        LeafNode(inInside, 2, key = "n100"),
        LeafNode(directInBox, 1, key = "n101"),
        BranchNode(otherRow, 0, key = "other"),
        BranchNode(looseRow, 0, key = "loose"),
        LeafNode(inLoose, 1, key = "n110"),
        LeafNode(inLooseTwo, 1, key = "n111"),
        LeafNode(looseTwoRow, 0, key = "looseTwo"),
    )

    private fun bounds(node: Node<ExplorerElement>): Rect {
        val index = nodes.indexOf(node)
        return Rect(0f, index * 28f, 200f, index * 28f + 28f)
    }

    private fun dropAt(row: Int, part: Float, dragged: ExplorerElement): ExplorerDrop? =
        explorerDropAt(row * 28f + 28f * part, dragged, nodes, ::bounds, listHeight = 400f)

    private val middle = 0.5f
    private val top = 0.1f
    private val bottom = 0.9f

    @Test
    fun aNoteGoesIntoAFolderOrAContainerByTheirMiddle() {
        assertEquals(ExplorerDrop.Into(insideRow), dropAt(1, middle, inLoose))
        assertEquals(ExplorerDrop.Into(otherRow), dropAt(4, middle, inLoose))
        assertEquals(ExplorerDrop.Into(looseTwoRow), dropAt(8, middle, inLoose))
    }

    @Test
    fun aNoteGoesBesideTheNotesOfItsLevelAtTheirDepth() {
        // Above the note of Inside, under the row of Inside
        assertEquals(ExplorerDrop.Beside(inInside, isAfter = false, depth = 2, y = 56f), dropAt(1, bottom, inLoose))
        // Under the last note of Loose: after it, not after Loose
        assertEquals(ExplorerDrop.Beside(inLooseTwo, isAfter = true, depth = 1, y = 224f), dropAt(7, bottom, directInBox))
        // Between the note of Inside and the note directly in Box: before the one below
        assertEquals(ExplorerDrop.Beside(directInBox, isAfter = false, depth = 1, y = 84f), dropAt(3, top, inLoose))
    }

    @Test
    fun aFolderGoesIntoAContainerOrBesideAFolderOfAnyLevel() {
        assertEquals(ExplorerDrop.Into(otherRow), dropAt(4, middle, looseRow))
        assertEquals(ExplorerDrop.Beside(insideRow, isAfter = false, depth = 1, y = 28f), dropAt(1, top, looseRow))
        // Under Other, closed: before Loose, at the root
        assertEquals(ExplorerDrop.Beside(looseRow, isAfter = false, depth = 0, y = 140f), dropAt(4, bottom, looseTwoRow))
        // Under the last row, the root's empty space takes a folder out of its container
        assertEquals(ExplorerDrop.Into(null), explorerDropAt(300f, insideRow, nodes, ::bounds, 400f))
    }

    @Test
    fun aContainerOnlyChangesItsPlaceAmongTheContainers() {
        // Over the middle of another container: no light, the gap above it
        assertEquals(ExplorerDrop.Beside(boxRow, isAfter = false, depth = 0, y = 0f), dropAt(0, 0.4f, otherRow))
        // Box is already just above Other
        assertNull(dropAt(4, 0.4f, boxRow))
        // Under Other, the last container: after it
        assertEquals(ExplorerDrop.Beside(otherRow, isAfter = true, depth = 0, y = 140f), dropAt(5, top, boxRow))
        // Over a folder's middle or the root's empty space: nothing
        assertNull(dropAt(5, middle, otherRow))
        assertNull(explorerDropAt(300f, otherRow, nodes, ::bounds, 400f))
    }

    @Test
    fun whatCannotBeIsRefusedWithNoLight() {
        // A folder in a folder: the gap beside it instead, never into it
        assertEquals(ExplorerDrop.Beside(looseTwoRow, isAfter = false, depth = 0, y = 224f), dropAt(8, 0.4f, insideRow))
        // A note onto its own folder, onto itself, or where it already is
        assertNull(dropAt(5, middle, inLoose))
        assertNull(dropAt(6, middle, inLoose))
        assertNull(dropAt(6, bottom, inLoose))
        assertNull(dropAt(7, top, inLoose))
        // A note onto the root's empty space: a note is never at the root itself
        assertNull(explorerDropAt(300f, inLoose, nodes, ::bounds, 400f))
        // A folder already at the root onto the root's empty space, a folder onto its container
        assertNull(explorerDropAt(300f, looseRow, nodes, ::bounds, 400f))
        assertNull(dropAt(0, bottom, insideRow))
        assertNull(dropAt(0, middle, insideRow))
    }
}
