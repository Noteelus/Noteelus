package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_move_block
import noteelus.composeapp.generated.resources.composition_move_item
import noteelus.composeapp.generated.resources.composition_move_line
import org.jetbrains.compose.resources.getString
import javax.swing.SwingUtilities
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// A line of a paragraph and an item of a list have a handle each (the owner, 12 November): what a
// handle moves is lit, a drag moves that line or that item alone, in one step of Annuler, and the
// grip along the block's left still moves the whole block
class PaneLineHandlesTest {

    private val app = EditorTestApp()
    private var blocks: PaneBlocks? = null

    private val scene = TestScene {
        CompositionLocalProvider(LocalPaneBlocksTaker provides { blocks = it }) {
            NoteeTheme {
                CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
            }
        }
    }

    private val note = listOf(
        "# Courses",
        "",
        "Un",
        "Deux",
        "Trois",
        "",
        "- a",
        "  - a1",
        "- b",
        "",
        "1. un",
        "2. deux",
        "",
        "Fin",
        "",
    ).joinToString("\n")

    private val line = runBlocking { getString(Res.string.composition_move_line) }
    private val item = runBlocking { getString(Res.string.composition_move_item) }
    private val block = runBlocking { getString(Res.string.composition_move_block) }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
    }

    private fun isDescribed(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
    }

    private suspend fun open(text: String = note, shown: String = "Fin") {
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        app.waitUntil("the pane is drawn") { scene.texts.any { it.first == shown } }
    }

    private fun boundsOf(text: String): Rect = scene.texts.first { it.first == text || it.first.startsWith("$text\n") || it.first.startsWith("$text\r") }.second

    // The paragraph Un, Deux, Trois, and the middle of each of its lines
    private fun paragraph() = boundsOf("Un")
    private fun lineCenter(line: Int, of: Int = 3) = paragraph().let { Offset(it.center.x, it.top + it.height * (line + 0.5f) / of) }

    private fun handles(label: String) = scene.allBoundsOf(isDescribed(label)).sortedBy { it.top }

    // The pointer over a block, and its handles faded in
    // The pointer over a block, its handles faded in, and those of the block it left faded out
    private suspend fun pointAt(at: Offset, label: String, count: Int) {
        scene.hoverAt(at.x, at.y)
        app.waitUntil("$count handles '$label' show, ${handles(label).size} do") {
            repeat(5) {
                scene.clockMillis += 100
                scene.renderFrame()
            }
            handles(label).size == count
        }
    }

    private fun undo() = app.ui { app.noteRepository.noteEditorSession.undo(app.bufferId!!) }

    private fun dragFrom(from: Offset, to: Offset) = scene.drag(listOf(from, Offset(from.x, from.y + 8f), to), steps = 12)

    // Where something is lit, in the pane's list: what the test measures in the scene is in the window
    private fun litInWindow(): Rect? {
        var lit: Rect? = null
        SwingUtilities.invokeAndWait {
            val pane = blocks ?: return@invokeAndWait
            val list = pane.listCoordinates ?: return@invokeAndWait
            lit = pane.litExtent()?.translate(list.localToRoot(Offset.Zero))
        }
        return lit
    }

    private fun assertNear(expected: Float, actual: Float, what: String) =
        assertTrue(abs(expected - actual) <= 1.5f, "$what: $actual, not $expected")

    @Test
    fun aParagraphOfThreeLinesHasThreeHandlesAndTheGripOfItsBlock() = runBlocking {
        open()
        pointAt(boundsOf("Fin").center, block, count = 1)
        assertEquals(0, handles(line).size, "a paragraph of one line has its block's handle alone")
        pointAt(lineCenter(1), line, count = 3)
        app.waitUntil("the grip of the whole block, and no other block's handle") {
            scene.clockMillis += 100
            scene.renderFrame()
            handles(block).size == 1
        }
        // Each handle stands beside its own line, in the margin
        handles(line).forEachIndexed { index, handle ->
            assertTrue(handle.right <= paragraph().left + 1f, "the handle $handle is left of the text")
            assertTrue(lineCenter(index).y in handle.top..handle.bottom, "the handle of line $index, $handle, is beside it")
        }
        pointAt(boundsOf("a1").center, item, count = 3)
    }

    @Test
    fun theLitBandIsWhatTheHandleMoves() = runBlocking {
        open()
        pointAt(lineCenter(1), line, count = 3)
        val text = paragraph()
        for (index in 0..2) {
            val handle = handles(line)[index]
            scene.hoverAt(handle.center.x, handle.center.y)
            scene.renderFrame()
            val lit = checkNotNull(litInWindow()) { "line $index is lit" }
            assertNear(text.top + text.height * index / 3, lit.top, "the top of line $index")
            assertNear(text.top + text.height * (index + 1) / 3, lit.bottom, "the bottom of line $index")
            assertNear(text.left, lit.left, "the left of line $index")
        }
        // The grip lights the whole block, the paragraph's frame
        val grip = handles(block).single()
        scene.hoverAt(grip.center.x, grip.center.y)
        scene.renderFrame()
        val whole = checkNotNull(litInWindow())
        assertNear(text.top, whole.top, "the block's top")
        assertNear(text.bottom, whole.bottom, "the block's bottom")
        // An item lights its children with it
        pointAt(boundsOf("a1").center, item, count = 3)
        val first = handles(item)[0]
        scene.hoverAt(first.center.x, first.center.y)
        scene.renderFrame()
        val withChildren = checkNotNull(litInWindow())
        assertNear(boundsOf("a").top, withChildren.top, "the item's top")
        assertNear(boundsOf("a1").bottom, withChildren.bottom, "its child's bottom")
        // The pointer off the handles: nothing is lit
        scene.hoverAt(700f, 590f)
        scene.renderFrame()
        assertEquals(null, litInWindow())
    }

    @Test
    fun eachLineMovesAloneInsideItsParagraph() = runBlocking {
        open()
        val text = paragraph()
        suspend fun move(from: Int, to: Float, expected: String) {
            pointAt(lineCenter(1), line, count = 3)
            dragFrom(handles(line)[from].center, Offset(text.center.x, to))
            app.waitForEditorText(note.replace("Un\nDeux\nTrois", expected))
            undo()
            app.waitForEditorText(note)
            app.waitUntil("the pane shows the paragraph again") { scene.texts.any { it.first == "Un\nDeux\nTrois" } }
        }
        // The first line under the last, the middle one at the top, the last one between the others
        move(from = 0, to = text.bottom - 2f, expected = "Deux\nTrois\nUn")
        move(from = 1, to = text.top + 2f, expected = "Deux\nUn\nTrois")
        move(from = 2, to = text.top + text.height / 3f, expected = "Un\nTrois\nDeux")
    }

    // A line dropped in the gap between two blocks is a paragraph of its own; the paragraph it left
    // keeps its other lines
    @Test
    fun aLineInTheGapStandsAlone() = runBlocking {
        open()
        pointAt(lineCenter(1), line, count = 3)
        val text = paragraph()
        dragFrom(handles(line)[2].center, Offset(text.center.x, text.bottom + 4f))
        app.waitForEditorText(note.replace("Un\nDeux\nTrois\n", "Un\nDeux\n\nTrois\n"))
        undo()
        app.waitForEditorText(note)
    }

    @Test
    fun anItemMovesWithItsChildIntoAnotherList() = runBlocking {
        open()
        pointAt(boundsOf("a1").center, item, count = 3)
        val un = boundsOf("un")
        val deux = boundsOf("deux")
        dragFrom(handles(item)[0].center, Offset(handles(item)[0].center.x, (un.bottom + deux.top) / 2))
        app.waitForEditorText(note.replace("- a\n  - a1\n- b\n\n1. un\n2. deux", "- b\n\n1. un\n- a\n  - a1\n2. deux"))
        undo()
        app.waitForEditorText(note)
    }

    // A line dropped between two items of a list never goes into it, nor an item between two lines
    // of a paragraph: each stands alone in the gap nearest, and the block it was dropped on is whole
    @Test
    fun aLineNeverGoesIntoAListNorAnItemIntoAParagraph() = runBlocking {
        open()
        pointAt(lineCenter(1), line, count = 3)
        val a1 = boundsOf("a1")
        dragFrom(handles(line)[1].center, Offset(a1.center.x, a1.bottom + 1f))
        app.waitUntil("the line is written somewhere, '${app.editorText}'") { app.editorText != note }
        val written = app.editorText
        assertTrue("- a\n  - a1\n- b\n" in written, "the list is whole: $written")
        assertTrue("\n\nDeux\n\n" in written, "the line stands alone: $written")
        undo()
        app.waitForEditorText(note)
        app.waitUntil("the pane shows the paragraph again") { scene.texts.any { it.first == "Un\nDeux\nTrois" } }
        pointAt(boundsOf("a1").center, item, count = 3)
        dragFrom(handles(item)[2].center, Offset(paragraph().center.x, lineCenter(1).y + 2f))
        app.waitUntil("the item is written somewhere, '${app.editorText}'") { app.editorText != note }
        val itemWritten = app.editorText
        assertTrue("\n\nUn\nDeux\nTrois\n\n" in itemWritten, "the paragraph is whole: $itemWritten")
        assertTrue("\n\n- b\n\n" in itemWritten, "the item stands alone: $itemWritten")
    }

    // The grip takes the whole block, as the block's handle did
    @Test
    fun theGripMovesTheWholeBlock() = runBlocking {
        open()
        pointAt(boundsOf("a1").center, item, count = 3)
        val grip = handles(block).single()
        dragFrom(grip.center, Offset(grip.center.x, paragraph().top - 4f))
        app.waitForEditorText(note.replace("Un\nDeux\nTrois\n\n- a\n  - a1\n- b\n", "- a\n  - a1\n- b\n\nUn\nDeux\nTrois\n"))
        undo()
        app.waitForEditorText(note)
    }

    @Test
    fun aDropWhereItStartedWritesNothing() = runBlocking {
        open()
        pointAt(lineCenter(1), line, count = 3)
        val handle = handles(line)[1]
        dragFrom(handle.center, Offset(handle.center.x, lineCenter(1).y + 1f))
        app.settle()
        assertEquals(note, app.editorText)
    }

    // Esc during the drag moves nothing, the editor having the keys or a paragraph of the pane
    @Test
    fun escCancelsTheDrag() = runBlocking {
        open()
        suspend fun dragAndEsc() {
            pointAt(lineCenter(1), line, count = 3)
            val handle = handles(line)[0].center
            scene.press(handle)
            scene.moveHeld(handle, Offset(handle.x, paragraph().bottom - 2f), steps = 12)
            app.waitUntil("the drag is on") { blocks?.drag != null }
            scene.pressKey(Key.Escape)
            app.waitUntil("the drag is cancelled") { blocks?.drag == null }
            scene.release(Offset(handle.x, paragraph().bottom - 2f))
            app.settle()
            assertEquals(note, app.editorText)
        }
        dragAndEsc()
        // The caret in Fin, a paragraph of the pane
        val fin = boundsOf("Fin")
        scene.clickAt(fin.center.x, fin.center.y)
        app.waitUntil("Fin is typed in") { scene.focusedFieldText == "Fin" }
        dragAndEsc()
    }

    // What the owner does: a line out of the paragraph, an item into the other list, the whole list
    // above the paragraph, then Annuler three times, each taking one back
    @Test
    fun aRealSequenceAndThreeUndos() = runBlocking {
        open()
        val steps = mutableListOf(note)
        pointAt(lineCenter(1), line, count = 3)
        dragFrom(handles(line)[0].center, Offset(paragraph().center.x, paragraph().top - 4f))
        steps += note.replace("# Courses\n\nUn\nDeux\nTrois", "# Courses\n\nUn\n\nDeux\nTrois")
        app.waitForEditorText(steps.last())
        app.waitUntil("the pane shows the moved line") { scene.texts.any { it.first == "Deux\nTrois" } }

        pointAt(boundsOf("a1").center, item, count = 3)
        val b = handles(item)[2]
        val un = boundsOf("un")
        dragFrom(b.center, Offset(b.center.x, un.top + 1f))
        steps += steps.last().replace("- a\n  - a1\n- b\n\n1. un", "- a\n  - a1\n\n- b\n1. un")
        app.waitForEditorText(steps.last())
        app.waitUntil("the pane shows b in the other list") { boundsOf("b").top > boundsOf("a1").bottom + 6f }

        pointAt(boundsOf("a1").center, item, count = 2)
        val grip = handles(block).single()
        val deux = boundsOf("Deux")
        dragFrom(grip.center, Offset(grip.center.x, deux.top - 4f))
        steps += steps.last().replace("Un\n\nDeux\nTrois\n\n- a\n  - a1\n", "Un\n\n- a\n  - a1\n\nDeux\nTrois\n")
        app.waitForEditorText(steps.last())

        for (expected in steps.dropLast(1).asReversed()) {
            undo()
            app.waitForEditorText(expected)
        }
    }

    // The note changes under a drag, as when Drive brings a newer text or the editor's Annuler runs:
    // a paragraph of as many lines comes above the one dragged, and every paragraph's key moves on
    // by one. The drop writes the line the drag took, where it shows, or nothing; never a line of
    // the paragraph that took the key
    @Test
    fun aNoteChangedDuringTheDragMovesTheRightLineOrNothing() = runBlocking {
        val three = "# Courses\n\nA1\nA2\nA3\n\nB1\nB2\nB3\n\nFin\n"
        open(three)
        val b = boundsOf("B1")
        pointAt(Offset(b.center.x, b.top + b.height / 6), line, count = 3)
        val handle = handles(line)[0].center
        scene.press(handle)
        scene.moveHeld(handle, Offset(b.center.x, b.bottom - 2f), steps = 12)
        app.waitUntil("the drag is on") { blocks?.drag != null }
        val changed = three.replace("# Courses\n\n", "# Courses\n\nN1\nN2\nN3\n\n")
        app.ui { app.noteRepository.noteEditorSession.edit(app.bufferId!!) { it.copy(text = changed) } }
        app.waitUntil("the pane shows the new paragraph") { scene.texts.any { it.first == "N1\nN2\nN3" } }
        val now = boundsOf("B1")
        scene.moveHeld(Offset(b.center.x, b.bottom - 2f), Offset(now.center.x, now.bottom - 2f), steps = 6)
        scene.release(Offset(now.center.x, now.bottom - 2f))
        app.settle()
        val written = app.editorText
        assertTrue(written == changed || written == changed.replace("B1\nB2\nB3", "B2\nB3\nB1"), "the right line or nothing: $written")
    }

    // A line of the paragraph that has the caret moves, then the paragraph is typed in: each key
    // lands once, every line stays whole, and the paragraph shows the note's text
    @Test
    fun aLineOfTheParagraphTypedInMovesThenTheKeysLandOnce() = runBlocking {
        open()
        // A field typed in shows its text as an editable one: where it is is read before
        val text = paragraph()
        scene.clickAt(text.right - 1f, text.bottom - 4f)
        app.waitUntil("the paragraph is typed in") { scene.focusedFieldText == "Un\nDeux\nTrois" }
        scene.typeText("Y")
        app.waitForEditorText(note.replace("Trois", "TroisY"))
        pointAt(Offset(text.center.x, text.center.y), line, count = 3)
        dragFrom(handles(line)[0].center, Offset(text.center.x, text.bottom - 2f))
        val moved = note.replace("Un\nDeux\nTrois", "Deux\nTroisY\nUn")
        app.waitForEditorText(moved)
        app.waitUntil("the field shows the moved line, '${scene.focusedFieldText}'") { scene.focusedFieldText == "Deux\nTroisY\nUn" }
        scene.typeText("Z")
        app.settle()
        val written = app.editorText
        assertEquals(moved, written.replaceFirst("Z", ""), "one Z, and the lines as moved: $written")
        assertEquals(1, written.count { it == 'Z' })
        undo()
        app.settle()
        assertEquals(1, app.editorText.count { it == 'Y' }, "Annuler takes back one step at a time: ${app.editorText}")
    }

    // The same for the grip of the whole block: the block the drag took, or nothing
    @Test
    fun aNoteChangedDuringAGripDragMovesTheRightBlockOrNothing() = runBlocking {
        val three = "# Courses\n\nA1\nA2\nA3\n\nB1\nB2\nB3\n\nFin\n"
        open(three)
        val b = boundsOf("B1")
        pointAt(Offset(b.center.x, b.top + b.height / 6), line, count = 3)
        val grip = handles(block).single().center
        val fin = boundsOf("Fin")
        scene.press(grip)
        scene.moveHeld(grip, Offset(grip.x, fin.bottom + 6f), steps = 12)
        app.waitUntil("the drag is on") { blocks?.drag != null }
        val changed = three.replace("# Courses\n\n", "# Courses\n\nN1\nN2\nN3\n\n")
        app.ui { app.noteRepository.noteEditorSession.edit(app.bufferId!!) { it.copy(text = changed) } }
        app.waitUntil("the pane shows the new paragraph") { scene.texts.any { it.first == "N1\nN2\nN3" } }
        val now = boundsOf("Fin")
        scene.moveHeld(Offset(grip.x, fin.bottom + 6f), Offset(grip.x, now.bottom + 6f), steps = 6)
        scene.release(Offset(grip.x, now.bottom + 6f))
        app.settle()
        val written = app.editorText
        assertTrue(written == changed || written == changed.replace("B1\nB2\nB3\n\nFin\n", "Fin\n\nB1\nB2\nB3\n"), "the right block or nothing: $written")
    }

    @Test
    fun aNoteWithCrLfKeepsCrLf() = runBlocking {
        val crlf = note.replace("\n", "\r\n")
        open(crlf)
        pointAt(lineCenter(1), line, count = 3)
        dragFrom(handles(line)[0].center, Offset(paragraph().center.x, paragraph().bottom - 2f))
        app.waitForEditorText(crlf.replace("Un\r\nDeux\r\nTrois", "Deux\r\nTrois\r\nUn"))
        undo()
        app.waitForEditorText(crlf)
    }
}
