package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.feature.pane.NoteeShownKey
import com.melanoxy.noteelus.feature.pane.isAnEmptyLine
import com.melanoxy.noteelus.feature.pane.replaceKeepingSelection
import com.melanoxy.noteelus.feature.pane.typed
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.DefaultTextSize
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_menu_move_down
import org.jetbrains.compose.resources.getString
import kotlin.math.roundToInt
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// What is typed is what is seen (4.2, « ligne pour ligne »): the empty lines of a note show in the
// pane, the caret goes on them, and the pane's keys write them, each one step of Annuler
class PaneEmptyLinesTest {

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession

    private val platformUriHandler = object : UriHandler {
        override fun openUri(uri: String) {}
    }

    private val scene = TestScene {
        CompositionLocalProvider(LocalUriHandler provides platformUriHandler) {
            NoteeTheme {
                CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
            }
        }
    }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
    }

    // One line of the body text, in the scene's pixels: what each further empty line adds
    private val line = with(Density(1f)) { (DefaultTextSize * 1.2).toPx().roundToInt() }
    private val gap = with(Density(1f)) { MediumPadding.toPx() }

    private var notes = 0

    private suspend fun openNote(text: String) {
        val (folder, opened) = app.folder("Folder ${notes++}", "Note" to text)
        app.ui { app.clickNote(folder, opened[0]) }
        app.waitForEditorText(text)
        app.settle()
        scene.renderFrame()
    }

    private val field get() = scene.focusedFieldText

    private fun boundsOf(text: String): Rect {
        scene.renderFrame()
        return scene.texts.first { it.first == text }.second
    }

    private suspend fun drawn(text: String) = app.waitUntil("'$text' is drawn") { scene.renderFrame(); scene.texts.any { it.first == text } }

    private fun undo() = scene.pressKey(Key.Z, withCommandKey = true)

    // A few frames, so that what took the focus is laid out where a key finds it, as for a hand
    private suspend fun settled() = repeat(3) { scene.renderFrame(); app.settle() }

    // ---- WHAT SHOWS ----

    // The space between a title and a paragraph for 0, 1, 2 and 12 empty lines: none and one are the
    // gap the pane puts between any two blocks, and each further one adds one line of the body text
    @Test
    fun eachFurtherEmptyLineAddsOneLineOfText() = runBlocking {
        val spaces = listOf(0, 1, 2, 12).associateWith { empty ->
            openNote("# Haut\n" + "\n".repeat(empty) + "Bas")
            drawn("Bas")
            boundsOf("Bas").top - boundsOf("Haut").bottom
        }
        assertEquals(spaces[1], spaces[0], "no empty line and one: the same gap")
        assertEquals(line.toFloat(), spaces[2]!! - spaces[1]!!, "two empty lines: one line more")
        assertEquals(11f * line, spaces[12]!! - spaces[1]!!, "twelve empty lines: eleven lines more")
    }

    // The owner's note: a list, twelve empty lines, then a table
    @Test
    fun twelveEmptyLinesBetweenAListAndATableShowAsElevenLines() = runBlocking {
        openNote("- un\n- deux\n\n| a | b |\n|---|---|\n| 1 | 2 |")
        drawn("deux")
        val usual = boundsOf("a").top - boundsOf("deux").bottom
        openNote("- un\n- deux\n" + "\n".repeat(12) + "| a | b |\n|---|---|\n| 1 | 2 |")
        drawn("deux")
        assertEquals(11f * line, boundsOf("a").top - boundsOf("deux").bottom - usual)
        assertEquals(11, app.renderedItems.count { it.isAnEmptyLine })
    }

    @Test
    fun emptyLinesAtTheStartShowAndAtTheEndPushNothing() = runBlocking {
        openNote("Bas")
        drawn("Bas")
        val top = boundsOf("Bas").top
        openNote("\n\n\nBas\n\n\n\n")
        drawn("Bas")
        assertEquals(3f * line, boundsOf("Bas").top - top)
        assertEquals(6, app.renderedItems.count { it.isAnEmptyLine })
    }

    // A list typed on the line right under a section's opener is a list, and the blank lines the
    // toolbar writes inside a section show as the usual gap
    @Test
    fun aSectionsBodyReadsAsTheNoteDoes() = runBlocking {
        openNote(":::details[S]{open}\n- a\n- b\n:::\nfin")
        drawn("b")
        val details = app.renderedItems.filterIsInstance<CompositionItem.Details>().single()
        assertEquals(listOf("a", "b"), details.items.filterIsInstance<CompositionItem.ItemList>().single().uiState.items.map { it.text.text })
        openNote(":::details[S]{open}\n\nx\n\n:::")
        drawn("x")
        assertEquals(0, app.renderedItems.filterIsInstance<CompositionItem.Details>().single().items.count { it.isAnEmptyLine })
    }

    // ---- THE CARET AND THE KEYS ----

    private val note = "Haut\n\n\n\nBas"

    // The middle of the n-th empty line under « Haut », from 0, in the scene
    private fun emptyLineY(index: Int): Float = boundsOf("Haut").bottom + gap + index * line + (line - gap) / 2f

    // The pane shows the note as it is, « Haut », its empty lines and « Bas », laid out
    private suspend fun shownAsIs() {
        drawn("Haut")
        app.waitUntil("the pane shows the note's empty lines") { app.renderedItems.none { it is CompositionItem.Text && it.text.isNotEmpty() && it.text.text != "Haut" && it.text.text != "Bas" } }
        settled()
    }

    private suspend fun clickOnEmptyLine(index: Int, dy: Float = 0f) {
        shownAsIs()
        scene.clickAt(200f, emptyLineY(index) + dy)
        app.waitUntil("an empty line has the caret, the focus shows '$field'") { scene.renderFrame(); field == "" }
        settled()
    }

    @Test
    fun aClickAtTheTopOrTheBottomOfAnEmptyLinePutsTheCaretOnIt() = runBlocking {
        openNote(note)
        // The line is as high as a line of text, over the gaps around it
        clickOnEmptyLine(0, dy = -line / 2f + 1f)
        scene.typeText("x")
        app.waitForEditorText("Haut\n\nx\n\nBas")
        undo()
        app.waitForEditorText(note)

        shownAsIs()
        scene.clickAt(200f, boundsOf("Bas").top - gap / 2f - 1f)
        app.waitUntil("the second empty line has the caret") { scene.renderFrame(); field == "" }
        // Right above « Bas »: an empty line comes between them, so that they stay two paragraphs
        scene.typeText("y")
        app.waitForEditorText("Haut\n\n\ny\n\nBas")
        undo()
        app.waitForEditorText(note)
    }

    @Test
    fun enterOnAnEmptyLineAddsOneAndTheCaretGoesDownOntoIt() = runBlocking {
        openNote(note)
        clickOnEmptyLine(0)
        scene.pressKey(Key.Enter)
        app.waitForEditorText("Haut\n\n\n\n\nBas")
        app.waitUntil("three empty lines show") { app.renderedItems.count { it.isAnEmptyLine } == 3 }
        settled()
        // The caret is on the second line now: what is typed goes there, one line lower than before
        scene.typeText("z")
        app.waitForEditorText("Haut\n\n\nz\n\nBas")
        undo()
        app.waitForEditorText("Haut\n\n\n\n\nBas")
        undo()
        app.waitForEditorText(note)
    }

    @Test
    fun backspaceOnAnEmptyLineTakesItOutAndTheCaretGoesToTheLineAbove() = runBlocking {
        openNote(note)
        clickOnEmptyLine(0)
        scene.pressKey(Key.Backspace)
        app.waitForEditorText("Haut\n\n\nBas")
        app.waitUntil("the paragraph above has the caret, the focus shows '$field'") { scene.renderFrame(); field == "Haut" }
        assertEquals(4, scene.focusedFieldSelection?.start)
        undo()
        app.waitForEditorText(note)
    }

    // Annuler right after typing on an empty line: the line is empty again, and the caret is on it
    @Test
    fun undoRightAfterTypingOnAnEmptyLineLeavesTheCaretOnIt() = runBlocking {
        openNote(note)
        clickOnEmptyLine(0)
        scene.typeText("x")
        app.waitForEditorText("Haut\n\nx\n\nBas")
        settled()
        undo()
        app.waitForEditorText(note)
        app.waitUntil("the empty line has the caret again, the focus shows '$field'") { scene.renderFrame(); field == "" }
        settled()
        scene.typeText("y")
        app.waitForEditorText("Haut\n\ny\n\nBas")
    }

    // Under a table or a picture, which hold no caret, Backspace on an empty line takes it out and
    // gives the caret to the end of the nearest text above
    @Test
    fun backspaceOnAnEmptyLineUnderATableOrAPictureGoesToTheTextAboveIt() = runBlocking {
        for (block in listOf("| a | b |\n|---|---|\n| 1 | 2 |", "![a](absent.png)")) {
            val withBlock = "Avant\n\n$block\n\n\nBas"
            openNote(withBlock)
            drawn("Bas")
            app.waitUntil("one empty line shows under the block") { app.renderedItems.count { it.isAnEmptyLine } == 1 }
            settled()
            scene.clickAt(200f, boundsOf("Bas").top - gap - (line - gap) / 2f)
            app.waitUntil("the empty line has the caret, the focus shows '$field'") { scene.renderFrame(); field == "" }
            settled()
            scene.pressKey(Key.Backspace)
            app.waitForEditorText("Avant\n\n$block\n\nBas")
            app.waitUntil("« Avant » has the caret, the focus shows '$field'") { scene.renderFrame(); field == "Avant" }
            assertEquals(5, scene.focusedFieldSelection?.start)
        }
    }

    // Under an open section the caret goes to its last text; under a closed one, whose texts are
    // not shown, to the text above the section
    @Test
    fun backspaceOnAnEmptyLineUnderASectionGoesToTheTextShownAboveIt() = runBlocking {
        for ((opener, expected) in listOf(":::details[S]{open}" to "dedans", ":::details[S]" to "Avant")) {
            val withSection = "Avant\n\n$opener\ndedans\n:::\n\n\nBas"
            openNote(withSection)
            drawn("Bas")
            app.waitUntil("one empty line shows under the section") { app.renderedItems.count { it.isAnEmptyLine } == 1 }
            settled()
            scene.clickAt(200f, boundsOf("Bas").top - gap - (line - gap) / 2f)
            app.waitUntil("the empty line has the caret, the focus shows '$field'") { scene.renderFrame(); field == "" }
            settled()
            scene.pressKey(Key.Backspace)
            app.waitForEditorText("Avant\n\n$opener\ndedans\n:::\n\nBas")
            app.waitUntil("« $expected » has the caret, the focus shows '$field'") { scene.renderFrame(); field == expected }
        }
    }

    @Test
    fun enterAtTheEndOfAParagraphWritesOneLineEnd() = runBlocking {
        openNote(note)
        drawn("Haut")
        val bounds = boundsOf("Haut")
        scene.clickAt(bounds.right - 2, bounds.center.y)
        app.waitUntil("« Haut » has the caret at its end") { scene.renderFrame(); field == "Haut" && scene.focusedFieldSelection?.start == 4 }
        settled()
        scene.pressKey(Key.Enter)
        app.waitForEditorText("Haut\n\n\n\n\nBas")
        undo()
        app.waitForEditorText(note)
    }

    @Test
    fun theArrowsTakeTheCaretAcrossTheEmptyLines() = runBlocking {
        openNote(note)
        drawn("Haut")
        val bounds = boundsOf("Haut")
        scene.clickAt(bounds.right - 2, bounds.center.y)
        app.waitUntil("« Haut » has the caret at its end") { scene.renderFrame(); field == "Haut" && scene.focusedFieldSelection?.start == 4 }
        settled()
        scene.pressKey(Key.DirectionDown)
        app.waitUntil("the first empty line has the caret") { scene.renderFrame(); field == "" }
        settled()
        scene.pressKey(Key.DirectionDown)
        settled()
        scene.typeText("y")
        app.waitForEditorText("Haut\n\n\ny\n\nBas")
        undo()
        app.waitForEditorText(note)
        // Up twice from the second empty line: back at the end of « Haut »
        clickOnEmptyLine(1)
        scene.pressKey(Key.DirectionUp)
        settled()
        scene.pressKey(Key.DirectionUp)
        app.waitUntil("« Haut » has the caret") { scene.renderFrame(); field == "Haut" }
        settled()
        scene.pressKey(Key.DirectionDown)
        app.waitUntil("the first empty line has the caret") { scene.renderFrame(); field == "" }
    }

    // A title, an item: ↑ from the empty line goes to the text right above it, whatever its kind
    @Test
    fun upFromAnEmptyLineGoesToTheTitleAboveIt() = runBlocking {
        openNote("Avant\n\n# Titre\n\n\n- un\n- deux")
        drawn("Titre")
        settled()
        scene.clickAt(200f, boundsOf("Titre").bottom + gap + (line - gap) / 2f)
        app.waitUntil("the empty line has the caret") { scene.renderFrame(); field == "" }
        settled()
        scene.pressKey(Key.DirectionUp)
        app.waitUntil("the title has the caret, the focus shows '$field'") { scene.renderFrame(); field == "Titre" }
        settled()
        scene.pressKey(Key.DirectionDown)
        app.waitUntil("the empty line has the caret again") { scene.renderFrame(); field == "" }
        settled()
        scene.pressKey(Key.DirectionDown)
        app.waitUntil("the first item has the caret") { scene.renderFrame(); field == "un" }
    }

    // ↓ in the middle of a text moves inside it: only its end sends the caret to the line under it
    @Test
    fun downInTheMiddleOfATextKeepsTheCaretThere() = runBlocking {
        openNote(note)
        drawn("Haut")
        val bounds = boundsOf("Haut")
        scene.clickAt(bounds.right - 2, bounds.center.y)
        app.waitUntil("« Haut » has the caret") { scene.renderFrame(); field == "Haut" }
        settled()
        scene.selectInFocusedField(2, 2)
        settled()
        scene.pressKey(Key.DirectionDown)
        settled()
        assertEquals("Haut", field)
    }

    // A key that reaches an empty line that holds text by now, written there by the editor or a
    // sync, writes nothing: Backspace would take that text out with the line
    @Test
    fun aKeyOnAnEmptyLineThatHoldsTextByNowWritesNothing() = runBlocking {
        openNote(note)
        shownAsIs()
        val line = app.renderedItems.first { it.isAnEmptyLine } as CompositionItem.Text
        val editing = line.editing!!
        val block = editing.block!!
        app.ui { session.edit(app.bufferId!!) { it.replaceKeepingSelection(block.start, block.start, "texte") } }
        val changed = note.replaceRange(block.start, block.start, "texte")
        app.waitForEditorText(changed)
        app.ui { editing.onKey!!(NoteeShownKey.BackspaceAtStart, block, 0, "") {} }
        app.ui { editing.onKey!!(NoteeShownKey.Enter, block, 0, "") {} }
        app.ui { editing.write(block, "", "", 0, 0, "x", Any()) }
        app.settle()
        assertEquals(changed, app.editorText)
    }

    // A paragraph right between two blocks, emptied: its empty line stays where it was, among
    // the blocks of its own list, with the focus
    @Test
    fun anEmptiedParagraphBetweenTwoBlocksStaysInItsPlace() = runBlocking {
        for ((text, emptied) in listOf(
            "# T\nb\n- c" to "# T\n\n- c",
            ":::details[S]{open}\n# T\nb\n- c\n:::\nfin" to ":::details[S]{open}\n# T\n\n- c\n:::\nfin",
        )) {
            openNote(text)
            drawn("b")
            val bounds = boundsOf("b")
            scene.clickAt(bounds.right - 2, bounds.center.y)
            app.waitUntil("« b » has the caret") { scene.renderFrame(); field == "b" }
            scene.pressKey(Key.DirectionLeft, withShift = true)
            scene.renderFrame()
            scene.pressKey(Key.Backspace)
            app.waitForEditorText(emptied)
            settled()
            val items = app.renderedItems.let { top -> top.filterIsInstance<CompositionItem.Details>().singleOrNull()?.items ?: top }
            val kinds = items.map { if (it.isAnEmptyLine) "E" else it::class.simpleName }
            assertEquals(listOf("Title", "E", "ItemList"), kinds, "in '$text'")
            assertEquals("", field)
        }
    }

    // ---- A REAL SEQUENCE ----

    private fun isText(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
    }

    // Three paragraphs typed in the pane with different gaps, the middle one moved down, then two
    // undos: each step is the note's exact text
    @Test
    fun threeParagraphsTypedWithGapsThenTheMiddleOneMovedThenTwoUndos() = runBlocking {
        openNote("# Notes")
        drawn("Notes")
        scene.clickAt(400f, 500f)
        app.waitUntil("an empty paragraph has the focus") { scene.renderFrame(); field == "" }
        scene.typeText("Un")
        repeat(3) { scene.pressKey(Key.Enter) }
        scene.typeText("Deux")
        repeat(4) { scene.pressKey(Key.Enter) }
        scene.typeText("Trois")
        val typed = "# Notes\n\nUn\n\n\nDeux\n\n\n\nTrois"
        app.waitForEditorText(typed)
        settled()
        // Elsewhere, so that the pane reads three paragraphs and their empty lines
        scene.clickAt(400f, 580f)
        app.waitUntil("the pane shows three paragraphs and three empty lines") {
            scene.renderFrame()
            app.renderedItems.count { it.isAnEmptyLine } == 3 && scene.texts.any { it.first == "Deux" }
        }

        val down = getString(Res.string.composition_menu_move_down)
        val deux = boundsOf("Deux")
        scene.rightClickAt(deux.center.x, deux.center.y)
        app.waitUntil("the menu shows Descendre") { scene.clockMillis += 100; scene.renderFrame(); scene.popupTexts.any { it.first == down } }
        scene.clickOn(isText(down))
        // The larger gap, under « Deux », stays between « Un » and « Trois »; « Deux » lands with one
        val moved = "# Notes\n\nUn\n\n\n\nTrois\n\nDeux"
        app.waitForEditorText(moved)

        app.ui { session.undo(app.bufferId!!) }
        app.waitForEditorText(typed)
        app.ui { session.undo(app.bufferId!!) }
        app.waitForEditorText("# Notes")
    }
}
