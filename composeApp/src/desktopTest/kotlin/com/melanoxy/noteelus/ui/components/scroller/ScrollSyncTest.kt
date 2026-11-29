package com.melanoxy.noteelus.ui.components.scroller

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.ui.screens.composition.CompositionScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

// « Défilement synchronisé »: the editor and the pane side by side, as on the Mac. The view the
// hand is in leads, the other follows it to the same block, and never leads back
class ScrollSyncTest {

    private val app = EditorTestApp()

    // One view at a time, as on a phone: true the editor alone, false the pane alone, null both.
    // Each keeps its half of the scene
    private var shownAlone by mutableStateOf<Boolean?>(null)

    // The editor on the left half of the scene, the pane on the right, as the split puts them
    private val screen = TestScene {
        CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(800.dp, 600.dp)) {
            val preferences by app.userPreferencesRepository.userPreferencesFlow.collectAsState(null)
            val sync = rememberScrollSync(isOn = preferences?.scrollSync ?: true)
            ScrollSyncEffect(sync)
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    if (shownAlone != false) EditorScreen(
                        editorUiState = app.editorViewModel.editorUiState,
                        onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                        onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed,
                        scrollSync = sync,
                    )
                }
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    if (shownAlone != true) CompositionScreen(app.compositionViewModel.compositionUiState, scrollSync = sync)
                }
            }
        }
    }

    @AfterTest
    fun closeApp() {
        screen.close()
        app.close()
    }

    // Twelve blocks under twelve titles, each a tall one: a table, a graph or a picture. The last,
    // a table of 40 rows, is taller than the pane
    private var note = (1..12).joinToString("\n\n") { block ->
        val tall = when (block % 3) {
            0 -> "| a | b |\n|---|---|\n" + (1..if (block == 12) 40 else 12).joinToString("\n") { "| r$block-$it | $it |" }
            1 -> "```graph-line Courbe $block\nx: [1, 2, 3, 4]\ny: [3, 1, 4, 2]\n```"
            else -> "![photo $block](absente-$block.png)"
        }
        "# Bloc $block\n\nTexte $block\n\n$tall"
    }

    private val half = 400f

    private suspend fun openTheNote(text: String = note) {
        note = text
        val (folder, notes) = app.folder("Dossier", "Longue" to note)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(note)
        app.waitUntil("the pane shows the note") { app.renderedItems.size > 30 }
        letItMove()
    }

    // The scroll and the follow are animations: the clock of the frames has to move for them to end
    private suspend fun letItMove() {
        repeat(3) {
            delay(120)
            screen.clockMillis += 5_000
            delay(120)
        }
    }

    private fun scrollerOf(isEditor: Boolean): Rect = checkNotNull(
        screen.allBoundsOf { node ->
            node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null &&
                node.config.getOrNull(SemanticsActions.ScrollBy) != null
        }.firstOrNull { (it.center.x < half) == isEditor }
    ) { "No scroller on that side" }

    private fun isIn(node: SemanticsNode, isEditor: Boolean) = (node.boundsInRoot.center.x < half) == isEditor

    // The editor's line numbers: the line at the top of the editor, the first one not above it
    private fun editorTopLine(): Int {
        val top = scrollerOf(isEditor = true).top
        val lines = (1..note.count { it == '\n' } + 2).mapNotNull { line -> lineBounds(line)?.let { line to it } }
        return lines.first { (_, bounds) -> bounds.center.y >= top }.first
    }

    private fun lineBounds(line: Int): Rect? = screen.fullBoundsOf { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == " $line" } == true && isIn(node, isEditor = true)
    }

    private fun lineOf(text: String): Int = note.substring(0, note.indexOf(text)).count { it == '\n' } + 1

    // Where a text of the pane is, on the screen or off it
    private fun paneText(text: String): Rect? = screen.fullBoundsOf { node ->
        (node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true ||
            node.config.getOrNull(SemanticsProperties.EditableText)?.text == text) && isIn(node, isEditor = false)
    }

    private fun scroll(isEditor: Boolean, by: Float) {
        val scroller = scrollerOf(isEditor)
        // The wheel puts the hand in the view; the scroll itself goes as a screen reader asks it
        screen.wheelAt(scroller.center.x, scroller.center.y)
        screen.scrollBy({ node ->
            node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null &&
                node.config.getOrNull(SemanticsActions.ScrollBy) != null && (node.boundsInRoot.center.x < half) == isEditor
        }, by)
    }

    // The editor scrolled until this line is its first one
    private suspend fun scrollTheEditorTo(line: Int) {
        repeat(3) {
            val bounds = checkNotNull(lineBounds(line))
            val delta = bounds.top - scrollerOf(isEditor = true).top
            if (abs(delta) < 1f) return
            scroll(isEditor = true, by = delta)
            letItMove()
        }
    }

    private fun assertNearThePaneTop(text: String, within: Float = 60f) {
        val bounds = assertNotNull(paneText(text), "'$text' is not in the pane")
        val top = scrollerOf(isEditor = false).top
        assertTrue(bounds.top >= top - within && bounds.top <= top + within, "'$text' at ${bounds.top}, the pane's top at $top")
    }

    // Long runs of empty lines show as lines in the pane (4.2), each one a part the other view
    // follows: a line in the middle of a run at the editor's top is that empty line at the pane's
    // top, so that the block under the run is as many lines under both tops
    @Test
    fun aNoteWithLongRunsOfEmptyLinesStaysInStep() = runBlocking {
        openTheNote((1..6).joinToString("\n".repeat(31)) { "Bloc vide $it" })

        scrollTheEditorTo(lineOf("Bloc vide 4"))
        assertNearThePaneTop("Bloc vide 4", within = 30f)

        scrollTheEditorTo(lineOf("Bloc vide 4") + 15)
        letItMove()
        val editorLine = lineBounds(lineOf("Bloc vide 4") + 16)!!.top - lineBounds(lineOf("Bloc vide 4") + 15)!!.top
        val editorLines = (lineBounds(lineOf("Bloc vide 5"))!!.top - scrollerOf(isEditor = true).top) / editorLine
        val paneLine = paneText("Bloc vide 5")!!.height
        val paneLines = (paneText("Bloc vide 5")!!.top - scrollerOf(isEditor = false).top) / paneLine
        assertTrue(abs(editorLines - paneLines) <= 2f, "the next block is $editorLines lines under the editor's top, $paneLines under the pane's")
    }

    @Test
    fun theEditorBringsItsTopBlockToThePaneTop() = runBlocking {
        openTheNote()

        scrollTheEditorTo(lineOf("# Bloc 7"))

        assertEquals(lineOf("# Bloc 7"), editorTopLine())
        assertNearThePaneTop("Bloc 7")
    }

    @Test
    fun halfWayThroughATableInTheEditorIsHalfWayThroughItInThePane() = runBlocking {
        openTheNote()

        // Row 6 of the 12 of the table of block 9, the eighth of its fourteen lines
        scrollTheEditorTo(lineOf("| r9-6 |"))

        // The pane's rows are taller than the editor's lines: its top is at row 6 too
        assertNearThePaneTop("r9-6", within = 40f)
    }

    @Test
    fun thePaneBringsItsTopBlockToTheEditorTop() = runBlocking {
        openTheNote()

        // Down the pane until its list holds the title, then the title to its top
        repeat(20) {
            val title = paneText("Bloc 8")
            val delta = if (title == null) 500f else title.top - scrollerOf(isEditor = false).top
            if (abs(delta) >= 1f) {
                scroll(isEditor = false, by = delta)
                letItMove()
            }
        }

        assertNearThePaneTop("Bloc 8", within = 30f)
        assertTrue(abs(editorTopLine() - lineOf("# Bloc 8")) <= 1, "the editor's top line is ${editorTopLine()}, the title is on ${lineOf("# Bloc 8")}")
    }

    @Test
    fun aCaretMovedFarInTheEditorBringsItsBlockIntoThePane() = runBlocking {
        openTheNote()
        screen.requestFocus { node -> node.config.getOrNull(SemanticsProperties.EditableText) != null && isIn(node, isEditor = true) }
        app.select(TextRange(note.indexOf("Texte 11")))
        letItMove()
        screen.pressKey(Key.DirectionRight)
        app.waitUntil("the caret moved") { app.cursor == note.indexOf("Texte 11") + 1 }
        letItMove()

        val pane = scrollerOf(isEditor = false)
        val text = assertNotNull(paneText("Texte 11"), "the caret's block is not in the pane")
        assertTrue(text.top >= pane.top && text.bottom <= pane.bottom, "the caret's block at $text, the pane at $pane")
    }

    @Test
    fun aClickInThePaneLeavesTheEditorWhereItIs() = runBlocking {
        openTheNote()
        scrollTheEditorTo(lineOf("# Bloc 2"))
        val line = lineBounds(lineOf("# Bloc 2"))
        val cursor = app.cursor

        val text = assertNotNull(paneText("Texte 2"))
        screen.clickAt(text.center.x, text.center.y)
        letItMove()

        assertEquals(line, lineBounds(lineOf("# Bloc 2")))
        assertEquals(cursor, app.cursor)
    }

    @Test
    fun aPaneThatMovesByItselfAfterAClickLeavesTheEditorWhereItIs() = runBlocking {
        openTheNote()
        scrollTheEditorTo(lineOf("# Bloc 2"))
        val line = lineBounds(lineOf("# Bloc 2"))
        val text = assertNotNull(paneText("Texte 2"))
        screen.clickAt(text.center.x, text.center.y)
        letItMove()

        // The pane scrolls with no hand on it, as it does to keep a paragraph being written in view
        screen.scrollBy({ node ->
            node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null &&
                node.config.getOrNull(SemanticsActions.ScrollBy) != null && !isIn(node, isEditor = true)
        }, 300f)
        letItMove()

        assertEquals(line, lineBounds(lineOf("# Bloc 2")))
    }

    @Test
    fun aCaretMovedInABlockThePaneShowsLeavesThePaneStill() = runBlocking {
        openTheNote()
        screen.requestFocus { node -> node.config.getOrNull(SemanticsProperties.EditableText) != null && isIn(node, isEditor = true) }
        app.select(TextRange(note.indexOf("Texte 4")))
        letItMove()
        scrollTheEditorTo(lineOf("# Bloc 4"))
        val title = assertNotNull(paneText("Bloc 4"))

        screen.pressKey(Key.DirectionRight)
        app.waitUntil("the caret moved") { app.cursor == note.indexOf("Texte 4") + 1 }
        letItMove()

        assertEquals(title, paneText("Bloc 4"))
    }

    // The owner's case of 14 November: a text short enough to show whole in the editor, beside a pane
    // made long by its graphs. The pane is at its end; a click in the editor, in the source of the last
    // graph, which the pane shows, leaves the pane where it is, and so does a wheel that scrolls nothing
    @Test
    fun aClickInAnEditorThatShowsItsWholeTextLeavesThePaneWhereItIs() = runBlocking {
        val short = (1..4).joinToString("\n\n") { "```graph-line Courbe $it\nx: [1, 2, 3, 4]\ny: [3, 1, 4, 2]\n```" } + "\n\nFin"
        note = short
        val (folder, notes) = app.folder("Dossier", "Courte" to short)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(short)
        app.waitUntil("the pane shows the note") { paneText("Fin") != null || app.renderedItems.size >= 5 }
        letItMove()
        scroll(isEditor = false, by = 5_000f)
        letItMove()
        val end = assertNotNull(paneText("Fin"), "the pane is not at its end")
        val editor = scrollerOf(isEditor = true)
        assertTrue(assertNotNull(lineBounds(lineOf("Fin"))).bottom <= editor.bottom, "the editor does not show its whole text")

        // A click in the source of the last graph
        val line = assertNotNull(lineBounds(lineOf("```graph-line Courbe 4") + 1))
        screen.clickAt(line.right + 60f, line.center.y)
        app.waitUntil("the caret is in the last graph") { app.cursor > short.indexOf("Courbe 4") }
        letItMove()
        assertEquals(end, paneText("Fin"), "the click in the editor moved the pane")

        // The hand back in the pane, then a click in the editor where the caret already is: a press that
        // moves no caret is read as the scrollbar's, and the editor, which the hand has just come into,
        // was read as scrolled
        scroll(isEditor = false, by = 5_000f)
        letItMove()
        assertEquals(end, paneText("Fin"))
        val caret = app.cursor
        screen.clickAt(line.right + 60f, line.center.y)
        letItMove()
        assertEquals(caret, app.cursor)
        assertEquals(end, paneText("Fin"), "a click in the editor where the caret was moved the pane")

        // A wheel in the editor, which has nothing to scroll
        scroll(isEditor = true, by = 300f)
        letItMove()
        assertEquals(end, paneText("Fin"), "a wheel in an editor that shows everything moved the pane")
    }

    @Test
    fun theFollowerNeverLeadsBack() = runBlocking {
        openTheNote()
        scrollTheEditorTo(lineOf("# Bloc 5"))
        val editorLine = lineBounds(lineOf("# Bloc 5"))
        val paneTitle = paneText("Bloc 5")

        // Frames go on: the pane that followed does not move the editor, nor itself
        repeat(3) { letItMove() }

        assertEquals(editorLine, lineBounds(lineOf("# Bloc 5")))
        assertEquals(paneTitle, paneText("Bloc 5"))

        // The same the other way: the pane leads and the editor that follows does not lead back
        scroll(isEditor = false, by = 300f)
        letItMove()
        val paneAfter = paneText("Bloc 6")
        val editorAfter = editorTopLine()
        repeat(3) { letItMove() }
        assertEquals(paneAfter, paneText("Bloc 6"))
        assertEquals(editorAfter, editorTopLine())
    }

    @Test
    fun typingAtTheEndOfALongNoteShowsTheEndInThePane() = runBlocking {
        openTheNote()
        screen.requestFocus { node -> node.config.getOrNull(SemanticsProperties.EditableText) != null && isIn(node, isEditor = true) }
        app.select(TextRange(note.length))
        letItMove()

        screen.pressKey(Key.Enter)
        screen.pressKey(Key.Enter)
        screen.typeText("Fin du texte")
        app.waitForEditorText(note + "\n\nFin du texte")
        app.waitUntil("the pane shows the new paragraph") { app.renderedItems.size > 36 }
        letItMove()

        val pane = scrollerOf(isEditor = false)
        val end = assertNotNull(paneText("Fin du texte"), "the paragraph typed is not in the pane")
        assertTrue(end.bottom <= pane.bottom + 1f && end.top >= pane.top, "the paragraph typed at $end, the pane at $pane")
        // The editor stays on its caret: the last line is on the screen
        val editor = scrollerOf(isEditor = true)
        val finLine = note.count { it == '\n' } + 3
        val lastLine = assertNotNull(lineBounds(finLine))
        assertTrue(lastLine.bottom <= editor.bottom + 1f, "the last line at $lastLine, the editor at $editor")

        // Nothing goes on moving
        val still = paneText("Fin du texte")
        repeat(3) { letItMove() }
        assertEquals(still, paneText("Fin du texte"))
        assertEquals(lastLine, lineBounds(finLine))
    }

    @Test
    fun typingAtTheEndOfATallLastBlockShowsItsEndInThePane() = runBlocking {
        openTheNote()
        // The pane shows the top of the last block, a table taller than the pane, and not its last row
        repeat(20) {
            val title = paneText("Bloc 12")
            val delta = if (title == null) 500f else title.top - scrollerOf(isEditor = false).top
            if (abs(delta) >= 1f) {
                scroll(isEditor = false, by = delta)
                letItMove()
            }
        }
        val pane = scrollerOf(isEditor = false)
        val lastRow = paneText("r12-40")
        assertTrue(lastRow == null || lastRow.bottom > pane.bottom, "the last row is already shown at $lastRow")
        screen.requestFocus { node -> node.config.getOrNull(SemanticsProperties.EditableText) != null && isIn(node, isEditor = true) }
        app.select(TextRange(note.indexOf("r12-40") + "r12-40".length))
        letItMove()

        screen.typeText("z")
        app.waitUntil("the letter is in the note") { app.cursor == note.indexOf("r12-40") + "r12-40".length + 1 }
        letItMove()

        val row = assertNotNull(paneText("r12-40z"), "the row typed in is not in the pane")
        assertTrue(row.top >= pane.top && row.bottom <= pane.bottom + 1f, "the row typed in at $row, the pane at $pane")
    }

    @Test
    fun aViewSwitchedToOpensAtTheBlockTheOtherShowed() = runBlocking {
        shownAlone = false
        openTheNote()
        repeat(20) {
            val title = paneText("Bloc 10")
            val delta = if (title == null) 500f else title.top - scrollerOf(isEditor = false).top
            if (abs(delta) >= 1f) {
                scroll(isEditor = false, by = delta)
                letItMove()
            }
        }

        // The caret stays in the first block: the editor opens where the pane was all the same
        shownAlone = true
        app.waitUntil("the editor is shown") { lineBounds(1) != null }
        letItMove()
        assertTrue(abs(editorTopLine() - lineOf("# Bloc 10")) <= 1, "the editor opens on line ${editorTopLine()}")

        scrollTheEditorTo(lineOf("# Bloc 7"))
        shownAlone = false
        app.waitUntil("the pane is shown") { paneText("Bloc 7") != null }
        letItMove()
        assertNearThePaneTop("Bloc 7")
    }

    @Test
    fun offThePaneStaysWhereItIs() = runBlocking {
        app.userPreferencesRepository.setScrollSync(false)
        openTheNote()

        scrollTheEditorTo(lineOf("# Bloc 7"))

        assertEquals(lineOf("# Bloc 7"), editorTopLine())
        assertNearThePaneTop("Bloc 1")
    }

    @Test
    fun bothEditorAndPaneScrollbarsScrollAndLeadTheOtherView() = runBlocking {
        openTheNote()
        assertEquals(1, editorTopLine())

        // Clicking the editor's scrollbar track below the thumb scrolls the editor down and the pane follows
        val editorScroller = scrollerOf(isEditor = true)
        screen.clickAt(half - 7f, editorScroller.bottom - 40f)
        letItMove()
        val editorLineAfterEditorScrollbar = editorTopLine()
        assertTrue(editorLineAfterEditorScrollbar > 1, "Editor scrollbar click should scroll the editor down (top line = $editorLineAfterEditorScrollbar)")

        // Clicking the pane's scrollbar track near the top scrolls the pane back up and the editor follows
        val paneScroller = scrollerOf(isEditor = false)
        screen.clickAt(800f - 11f, paneScroller.top + 10f)
        letItMove()
        assertTrue(editorTopLine() < editorLineAfterEditorScrollbar, "Pane scrollbar click should scroll the pane up and lead the editor")
    }

    @Test
    fun editingALineInEditorThenSwitchingToPaneShowsThatLine() = runBlocking {
        shownAlone = true
        val (folder, notes) = app.folder("Dossier", "Longue" to note)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(note)
        app.waitUntil("the editor is shown") { lineBounds(1) != null }
        letItMove()

        scrollTheEditorTo(lineOf("Texte 10"))
        val line = assertNotNull(lineBounds(lineOf("Texte 10")))
        screen.clickAt(line.right + 300f, line.center.y)
        app.waitUntil("caret is at end of Texte 10") {
            app.cursor == note.indexOf("Texte 10") + "Texte 10".length
        }
        screen.typeText(" edite")
        app.waitUntil("edit is in note") { "Texte 10 edite" in app.editorText }
        letItMove()

        shownAlone = false
        app.waitUntil("the pane shows the edited line") { paneText("Texte 10 edite") != null }
        letItMove()

        val pane = scrollerOf(isEditor = false)
        val shown = assertNotNull(paneText("Texte 10 edite"), "the edited text is not shown in the pane")
        assertTrue(shown.top >= pane.top - 10f && shown.bottom <= pane.bottom + 10f, "edited line at $shown, pane at $pane")
    }

    @Test
    fun editingALineInShortEditorWithTallPaneThenSwitchingShowsThatLine() = runBlocking {
        val short = (1..6).joinToString("\n\n") { "```graph-line Courbe $it\nx: [1, 2, 3, 4]\ny: [3, 1, 4, 2]\n```" } + "\n\nFin"
        note = short
        shownAlone = true
        val (folder, notes) = app.folder("Dossier", "Courte" to short)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(short)
        app.waitUntil("the editor is shown") { lineBounds(1) != null }
        letItMove()

        val editor = scrollerOf(isEditor = true)
        val finLine = assertNotNull(lineBounds(lineOf("Fin")))
        assertTrue(finLine.bottom <= editor.bottom, "expected short editor to fit without scrolling")
        screen.clickAt(finLine.right + 200f, finLine.center.y)
        app.waitUntil("caret is at end of Fin") { app.cursor == short.length }
        screen.typeText(" ok")
        app.waitUntil("edit is in note") { "Fin ok" in app.editorText }
        letItMove()

        shownAlone = false
        app.waitUntil("the pane shows the edited last line") { paneText("Fin ok") != null }
        letItMove()

        val pane = scrollerOf(isEditor = false)
        val shown = assertNotNull(paneText("Fin ok"))
        assertTrue(shown.top >= pane.top - 10f && shown.bottom <= pane.bottom + 10f, "edited Fin ok at $shown, pane at $pane")
    }

    @Test
    fun editingALineInPaneThenSwitchingToEditorMovesCursorAndShowsThatLine() = runBlocking {
        shownAlone = false
        openTheNote()
        repeat(20) {
            val text = paneText("Texte 10")
            val delta = if (text == null) 500f else text.top - scrollerOf(isEditor = false).top
            if (abs(delta) >= 1f) {
                scroll(isEditor = false, by = delta)
                letItMove()
            }
        }
        val target = assertNotNull(paneText("Texte 10"))
        screen.clickAt(target.right - 2f, target.center.y)
        app.waitUntil("pane text field has focus") { screen.focusedFieldText == "Texte 10" }
        screen.typeText(" suite")
        app.waitUntil("pane edit written to note") { "Texte 10 suite" in app.editorText }
        letItMove()

        shownAlone = true
        val targetLine = lineOf("Texte 10")
        app.waitUntil("the editor opens on the edited line") { lineBounds(targetLine) != null }
        letItMove()

        val editedStart = app.editorText.indexOf("Texte 10 suite")
        val editedEnd = editedStart + "Texte 10 suite".length
        assertTrue(app.cursor in editedStart..editedEnd, "expected cursor in $editedStart..$editedEnd, was ${app.cursor}")
        val editor = scrollerOf(isEditor = true)
        val bounds = assertNotNull(lineBounds(targetLine))
        assertTrue(bounds.top >= editor.top - 5f && bounds.bottom <= editor.bottom + 5f, "edited line at $bounds, editor at $editor")
    }

    @Test
    fun editingATableCellInPaneThenSwitchingToEditorMovesCursorToThatRow() = runBlocking {
        shownAlone = false
        openTheNote()
        repeat(25) {
            val cell = paneText("r12-38")
            val delta = if (cell == null) 500f else cell.top - scrollerOf(isEditor = false).top
            if (abs(delta) >= 1f) {
                scroll(isEditor = false, by = delta)
                letItMove()
            }
        }
        val cell = assertNotNull(paneText("r12-38"))
        screen.clickAt(cell.center.x, cell.center.y)
        app.waitUntil("table cell has focus") { screen.focusedFieldText == "r12-38" }
        screen.typeText("z")
        app.waitUntil("cell edit written to note") { "r12-38z" in app.editorText }
        letItMove()

        shownAlone = true
        val targetLine = lineOf("| r12-38 |")
        app.waitUntil("the editor opens on the edited table row") { lineBounds(targetLine) != null }
        letItMove()

        val rowStart = app.editorText.indexOf("| r12-38z |")
        val rowEnd = app.editorText.indexOf('\n', rowStart).let { if (it < 0) app.editorText.length else it }
        assertTrue(app.cursor in rowStart..rowEnd, "expected cursor in row $rowStart..$rowEnd, was ${app.cursor}")
        val editor = scrollerOf(isEditor = true)
        val bounds = assertNotNull(lineBounds(targetLine))
        assertTrue(bounds.top >= editor.top - 5f && bounds.bottom <= editor.bottom + 5f, "edited row at $bounds, editor at $editor")
    }

    @Test
    fun roundTripViewSwitchWithoutTouchingOtherViewKeepsPlace() = runBlocking {
        // Pane -> Editor (untouched) -> Pane
        shownAlone = false
        openTheNote()
        repeat(20) {
            val title = paneText("Bloc 10")
            val delta = if (title == null) 500f else title.top - scrollerOf(isEditor = false).top
            if (abs(delta) >= 1f) {
                scroll(isEditor = false, by = delta)
                letItMove()
            }
        }
        assertNearThePaneTop("Bloc 10", within = 30f)

        shownAlone = true
        app.waitUntil("the editor is shown") { lineBounds(lineOf("# Bloc 10")) != null }
        letItMove()

        // Switch back without touching editor
        shownAlone = false
        app.waitUntil("the pane is shown again") { paneText("Bloc 10") != null }
        letItMove()
        assertNearThePaneTop("Bloc 10", within = 30f)

        // Editor (edit line) -> Pane (untouched) -> Editor
        shownAlone = true
        app.waitUntil("the editor is shown") { lineBounds(lineOf("Texte 5")) != null }
        scrollTheEditorTo(lineOf("Texte 5"))
        val line5 = assertNotNull(lineBounds(lineOf("Texte 5")))
        screen.clickAt(line5.right + 300f, line5.center.y)
        app.waitUntil("caret at end of Texte 5") { app.cursor == note.indexOf("Texte 5") + "Texte 5".length }
        screen.typeText(" aller")
        app.waitUntil("aller in note") { "Texte 5 aller" in app.editorText }
        letItMove()

        shownAlone = false
        app.waitUntil("pane shows Texte 5 aller") { paneText("Texte 5 aller") != null }
        letItMove()

        shownAlone = true
        app.waitUntil("editor comes back to Texte 5") { lineBounds(lineOf("Texte 5")) != null }
        letItMove()
        val editor = scrollerOf(isEditor = true)
        val bounds5 = assertNotNull(lineBounds(lineOf("Texte 5")))
        assertTrue(bounds5.top >= editor.top - 5f && bounds5.bottom <= editor.bottom + 5f, "Texte 5 at $bounds5, editor at $editor")
    }
}
