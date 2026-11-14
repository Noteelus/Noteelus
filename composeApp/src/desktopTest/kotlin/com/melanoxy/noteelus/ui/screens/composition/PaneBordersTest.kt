package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.DesktopLayout
import com.melanoxy.noteelus.data.local.domain.model.LayoutMode
import com.melanoxy.noteelus.notee.noteeItemJoinedToTheOneAbove
import com.melanoxy.noteelus.notee.noteeParagraphJoinedToTheOneAbove
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// The keys at the edges of a text of the rendered pane, where the bench of 14 November found that
// nothing happened: ← at the start and → at the end go on in the text above or under, Backspace at
// the start joins an item to the item above and a paragraph to the paragraph above, the caret where
// the two meet, Delete at the end does the same from above; where no join can be written the caret
// goes to the neighbour, so that no key is lost
class PaneBordersTest {
    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession
    private var scene: TestScene? = null

    @AfterTest
    fun close() {
        scene?.close()
        app.close()
    }

    private val note = listOf(
        "Premier *mot* ici",
        "",
        "Second texte",
        "",
        "- un",
        "- deux **gras** là",
        "- trois",
        "",
        "Fin",
        "",
    ).joinToString("\n")

    private suspend fun launch(text: String = note, last: String = "Fin"): TestScene {
        app.userPreferencesRepository.setLayout(LayoutMode.Rendered, DesktopLayout())
        val (folder, notes) = app.folder("Démo", "La note" to text)
        val launched = TestScene(800, 600) { App(AppConfiguration(800.dp, 600.dp)) }.also { scene = it }
        app.waitUntil("the layout is read") { app.noteeManager.isLayoutRestored }
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        app.waitUntil("the pane is drawn") { launched.renderFrame(); launched.texts.any { it.first == last } }
        return launched
    }

    private val field get() = scene!!.focusedFieldText
    private val caret get() = scene!!.focusedFieldSelection

    private fun until(what: () -> String, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 3_000
        while (true) {
            scene!!.renderFrame()
            if (condition()) return
            if (System.currentTimeMillis() > end) throw AssertionError("Timed out waiting until ${what()}")
            Thread.sleep(1)
        }
    }

    private fun clickIn(shown: String, atTheEnd: Boolean) {
        until({ "'$shown' is drawn" }) { scene!!.texts.any { it.first == shown } }
        val bounds = scene!!.texts.first { it.first == shown }.second
        if (atTheEnd) scene!!.clickAt(bounds.right - 2, bounds.bottom - 4) else scene!!.clickAt(bounds.left + 1, bounds.top + 6)
        val at = if (atTheEnd) shown.length else 0
        until({ "the caret is at $at of '$shown', the field shows '$field' at $caret" }) { field == shown && caret == TextRange(at) }
    }

    private fun caretIs(shown: String, at: Int) =
        until({ "the caret is at $at of '$shown', the field shows '$field' at $caret" }) { field == shown && caret == TextRange(at) }

    // ---- THE ARROWS ----

    @Test
    fun leftAtTheStartGoesToTheEndOfTheTextAboveAndRightAtTheEndToTheStartOfTheOneUnder() = runBlocking {
        launch()
        clickIn("Second texte", atTheEnd = false)
        scene!!.pressKey(Key.DirectionLeft)
        caretIs("Premier mot ici", "Premier mot ici".length)
        scene!!.pressKey(Key.DirectionRight)
        caretIs("Second texte", 0)
        // From an item to the one under it, and from the last item to the paragraph under the list
        clickIn("un", atTheEnd = true)
        scene!!.pressKey(Key.DirectionRight)
        caretIs("deux gras là", 0)
        clickIn("trois", atTheEnd = true)
        scene!!.pressKey(Key.DirectionRight)
        caretIs("Fin", 0)
        assertEquals(note, app.editorText, "an arrow wrote in the note")
    }

    // ---- BACKSPACE AND DELETE ----

    @Test
    fun backspaceAtTheStartOfAParagraphJoinsItToTheParagraphAbove() = runBlocking {
        launch()
        clickIn("Second texte", atTheEnd = false)
        scene!!.pressKey(Key.Backspace)
        val joined = note.replace("Premier *mot* ici\n\nSecond texte", "Premier *mot* iciSecond texte")
        app.waitForEditorText(joined)
        caretIs("Premier mot iciSecond texte", "Premier mot ici".length)
        // What is typed next lands where the two met
        scene!!.typeText(" ")
        app.waitForEditorText(joined.replace("iciSecond", "ici Second"))
        // One step of Annuler per key
        app.ui { session.undo(app.bufferId) }
        app.ui { session.undo(app.bufferId) }
        assertEquals(note, app.editorText)
    }

    @Test
    fun deleteAtTheEndOfAParagraphJoinsTheParagraphUnderIt() = runBlocking {
        launch()
        clickIn("Premier mot ici", atTheEnd = true)
        scene!!.pressKey(Key.Delete)
        app.waitForEditorText(note.replace("Premier *mot* ici\n\nSecond texte", "Premier *mot* iciSecond texte"))
        caretIs("Premier mot iciSecond texte", "Premier mot ici".length)
    }

    @Test
    fun backspaceAtTheStartOfAnItemJoinsItToTheItemAbove() = runBlocking {
        launch()
        clickIn("deux gras là", atTheEnd = false)
        scene!!.pressKey(Key.Backspace)
        app.waitForEditorText(note.replace("- un\n- deux **gras** là", "- undeux **gras** là"))
        caretIs("undeux gras là", 2)
        app.ui { session.undo(app.bufferId) }
        assertEquals(note, app.editorText)
    }

    @Test
    fun deleteAtTheEndOfAnItemJoinsTheItemUnderIt() = runBlocking {
        launch()
        clickIn("deux gras là", atTheEnd = true)
        scene!!.pressKey(Key.Delete)
        app.waitForEditorText(note.replace("- deux **gras** là\n- trois", "- deux **gras** làtrois"))
        caretIs("deux gras làtrois", "deux gras là".length)
    }

    // Where no join can be written the key is not lost: the caret goes to the neighbour, and the note
    // is as it was
    @Test
    fun whereNothingCanBeJoinedTheCaretGoesToTheNeighbour() = runBlocking {
        launch()
        // The first item of a list under a paragraph
        clickIn("un", atTheEnd = false)
        scene!!.pressKey(Key.Backspace)
        caretIs("Second texte", "Second texte".length)
        // A paragraph under a list
        clickIn("Fin", atTheEnd = false)
        scene!!.pressKey(Key.Backspace)
        caretIs("trois", "trois".length)
        // The last item of a list over a paragraph
        scene!!.pressKey(Key.Delete)
        caretIs("Fin", 0)
        assertEquals(note, app.editorText, "a key that joins nothing wrote in the note")
    }

    // ---- THE TWO JOINS, PURE ----

    @Test
    fun anItemJoinsTheOneAboveWhateverTheirMarksAndTheirDepth() {
        fun joined(block: String, index: Int) = noteeItemJoinedToTheOneAbove(block, index)?.let { block.replaceRange(it.start, it.end, it.text) }
        assertEquals("- ab", joined("- a\n- b", 1))
        assertEquals("- ab\r\n- c", joined("- a\r\n- b\r\n- c", 1))
        assertEquals("1. ab\n3. c", joined("1. a\n2. b\n3. c", 1))
        assertEquals("- [ ] ab", joined("- [ ] a\n- [x] b", 1))
        assertEquals("- ab\n  - c", joined("- a\n  - b\n  - c", 1))
        assertEquals("- a\n  - bc", joined("- a\n  - b\n- c", 2))
        // The first item has none above; two marks that would meet and read otherwise are not joined
        assertNull(joined("- a\n- b", 0))
        assertNull(joined("- *a*\n- *b*", 1))
        // A letter right after a closing mark is not written yet (the bench's holes « next to a styled word »)
        assertNull(joined("- **a**\n- b", 1))
        assertNull(joined("Un paragraphe", 0))
    }

    @Test
    fun aParagraphJoinsTheParagraphAboveAndNothingElse() {
        fun joined(note: String, start: Int) = noteeParagraphJoinedToTheOneAbove(note, start)?.let { (edit, at) -> note.replaceRange(edit.start, edit.end, edit.text) to at }
        assertEquals("ab\n" to 0, joined("a\n\nb\n", 3))
        assertEquals("ab" to 0, joined("a\r\n\r\nb", 5))
        assertEquals("ab" to 0, joined("a  \n\n\nb", 6))
        assertEquals("# T\n\nun\ndeuxtrois\n\nfin" to 5, joined("# T\n\nun\ndeux\n\ntrois\n\nfin", 14))
        // Above a title, a list, a divider, a table or nothing: no join
        assertNull(joined("# T\n\nb", 5))
        assertNull(joined("- a\n\nb", 5))
        assertNull(joined("---\n\nb", 5))
        assertNull(joined("b", 0))
        // Two marks that would meet and read otherwise
        assertNull(joined("*a*\n\n*b*", 5))
    }
}
