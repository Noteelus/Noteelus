package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import javax.swing.SwingUtilities
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// A line or an item moved with a finger (the owner, 12 November): a long press on it lights what it
// takes and a move after it moves that line or that item; a lift without moving opens the block's
// menu, lit with the whole block, whose Monter and Descendre move it. A touch still scrolls and a tap
// still puts the caret. The pointer events are a touch screen's
class PaneLineTouchTest {

    private val app = EditorTestApp()
    private var blocks: PaneBlocks? = null

    private val handler = object : UriHandler {
        override fun openUri(uri: String) {}
    }

    // A phone's pane
    private val scene = TestScene(width = 400) {
        CompositionLocalProvider(
            LocalUriHandler provides handler,
            LocalPaneIsTouch provides true,
            LocalPaneBlocksTaker provides { blocks = it },
        ) {
            NoteeTheme {
                CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
            }
        }
    }

    // Long enough to scroll
    private val note = "Un\nDeux\nTrois\n\n- a\n- b\n\nFin\n" + (1..30).joinToString("") { "\nLigne $it\n" }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
    }

    private suspend fun settled() = repeat(3) { app.settle(); scene.renderFrame() }

    private suspend fun open() {
        val (folder, notes) = app.folder("Folder", "Note" to note)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(note)
        app.waitUntil("the pane is drawn") { scene.texts.any { it.first == "Fin" } }
        settled()
    }

    private fun boundsOf(text: String): Rect = scene.texts.first { it.first == text || it.first.startsWith("$text\n") }.second
    private fun lineCenter(line: Int) = boundsOf("Un").let { Offset(it.center.x, it.top + it.height * (line + 0.5f) / 3) }

    private fun undo() = app.ui { app.noteRepository.noteEditorSession.undo(app.bufferId!!) }

    private fun litInWindow(): Rect? {
        var lit: Rect? = null
        SwingUtilities.invokeAndWait {
            val pane = blocks ?: return@invokeAndWait
            val list = pane.listCoordinates ?: return@invokeAndWait
            lit = pane.litExtent()?.translate(list.localToRoot(Offset.Zero))
        }
        return lit
    }

    @Test
    fun aLongPressOnALineThenAMoveMovesThatLine() = runBlocking {
        open()
        val paragraph = boundsOf("Un")
        val from = lineCenter(0)
        scene.touchDown(from)
        // What the finger holds is lit: that line alone
        val lit = checkNotNull(litInWindow()) { "the held line is lit" }
        assertTrue(abs(lit.top - paragraph.top) <= 1.5f && abs(lit.bottom - (paragraph.top + paragraph.height / 3)) <= 1.5f, "the first line is lit: $lit in $paragraph")
        val to = Offset(from.x, paragraph.bottom - 2f)
        scene.touchMove(from, to, steps = 20)
        app.waitUntil("the drag is on") { blocks?.drag?.piece == PanePiece(isItem = false, index = 0, count = 3) }
        scene.touchUp(to)
        app.waitForEditorText(note.replace("Un\nDeux\nTrois", "Deux\nTrois\nUn"))
        undo()
        app.waitForEditorText(note)
    }

    @Test
    fun aLongPressOnAnItemThenAMoveMovesThatItem() = runBlocking {
        open()
        val b = boundsOf("b")
        val a = boundsOf("a")
        scene.touch(listOf(b.center, Offset(b.center.x, a.top + 1f)), isLongPress = true, steps = 20)
        app.waitForEditorText(note.replace("- a\n- b", "- b\n- a"))
    }

    // A long press that lifts without moving opens the block's menu, and the whole block is lit,
    // which its Monter and Descendre move
    @Test
    fun aLiftWithoutAMoveOpensTheMenuOfTheWholeBlock() = runBlocking {
        open()
        val at = lineCenter(1)
        scene.touch(listOf(at, at), isLongPress = true)
        app.waitUntil("the menu is open") { scene.clockMillis += 100; scene.popupCount == 1 }
        val whole = checkNotNull(litInWindow()) { "the block is lit" }
        val paragraph = boundsOf("Un")
        assertTrue(abs(whole.top - paragraph.top) <= 1.5f && abs(whole.bottom - paragraph.bottom) <= 1.5f, "the whole paragraph is lit: $whole, $paragraph")
        assertEquals(note, app.editorText)
    }

    @Test
    fun aTouchStillScrollsAndATapStillPutsTheCaret() = runBlocking {
        open()
        // A tap puts the caret in the paragraph
        val at = lineCenter(1)
        scene.touch(listOf(at, at))
        var focused: String? = null
        app.waitUntil("the paragraph has the caret, the focus shows '$focused', the fields ${scene.textFields.map { it.first }}") {
            scene.renderFrame()
            focused = scene.focusedFieldText
            focused?.replace("\r", "") == "Un\nDeux\nTrois"
        }
        // A swipe at once is a scroll: the pane scrolls, and nothing moves in the note
        val top = boundsOf("Fin").top
        val swipe = boundsOf("Fin").center
        scene.touch(listOf(swipe, Offset(swipe.x, swipe.y - 60f)), steps = 10)
        settled()
        assertTrue(boundsOf("Fin").top < top - 10f, "the pane scrolled: ${boundsOf("Fin").top}, from $top")
        assertEquals(note, app.editorText)
        assertEquals(null, blocks?.drag)
    }
}
