@file:OptIn(ExperimentalComposeUiApi::class)

package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.notee.NoteeTableAligner
import kotlinx.coroutines.runBlocking
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The owner's table of 13 November, wider than his editor beside the pane: it showed as typed, since
// a table too wide once lined up was left so. It is now cut to the editor's width and scrolls
// sideways; and the results of its formulas show beside them, never part of the note
class EditorWideTablesTest {

    private val app = EditorTestApp()
    private var screen: TestScene? = null

    @AfterTest
    fun closeApp() {
        screen?.close()
        app.close()
    }

    private fun TestScene.field(): Pair<TextLayoutResult, Rect> {
        var found: Pair<TextLayoutResult, Rect>? = null
        boundsOf { node ->
            val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)
            if (action == null || node.config.getOrNull(SemanticsProperties.EditableText) == null) return@boundsOf false
            val layouts = mutableListOf<TextLayoutResult>()
            action.action?.invoke(layouts)
            layouts.firstOrNull()?.let { found = it to node.boundsInRoot }
            found != null
        }
        return checkNotNull(found) { "no editor on the screen" }
    }

    // The tests never touch the system's clipboard
    private val clipboard = object : Clipboard {
        @Volatile
        var entry: ClipEntry? = null

        override suspend fun getClipEntry(): ClipEntry? = entry
        override suspend fun setClipEntry(clipEntry: ClipEntry?) {
            entry = clipEntry
        }

        val text: String? get() = (entry?.nativeClipEntry as? Transferable)?.getTransferData(DataFlavor.stringFlavor) as? String
    }

    private suspend fun openTheNote(text: String, width: Int, withResults: Boolean = false): TestScene {
        val scene = TestScene(width = width) {
            CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(width.dp, 600.dp), LocalClipboard provides clipboard) {
                EditorScreen(
                    editorUiState = app.editorViewModel.editorUiState,
                    onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                    onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed,
                    editorResults = if (withResults) app.compositionViewModel.editorResultsStateFlow else null,
                )
            }
        }.also { screen = it }
        val (folder, notes) = app.folder("Dossier", "Projet" to text)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(text)
        app.waitUntil("the editor is laid out") { scene.renderFrame(); runCatching { scene.field() }.isSuccess }
        scene.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText) != null }
        app.settle()
        scene.renderFrame()
        return scene
    }

    private fun TestScene.shownText() = field().first.layoutInput.text.text

    private fun scrolledWidth(screen: TestScene) = screen.tableLines().first().length

    // The lines of the table as shown, from its header to its last row
    private fun TestScene.tableLines(): List<String> = shownText().lines().drop(3).take(7)

    // Where the caret is drawn in the text shown: the field tells a screen reader that place
    private fun TestScene.caretShown(): Int {
        var at = -1
        boundsOf { node ->
            val range = node.config.getOrNull(SemanticsProperties.TextSelectionRange)
            if (range == null || node.config.getOrNull(SemanticsProperties.EditableText) == null) return@boundsOf false
            at = range.end
            true
        }
        return at
    }

    // The caret put there, and the frame that gives it to the field before a key
    private fun TestScene.caretAt(selection: TextRange) {
        app.select(selection)
        renderFrame()
        renderFrame()
    }

    // A point over the line of the text shown that holds this place
    private fun TestScene.pointOnLineOf(place: Int, x: Float = 60f): Offset {
        val (layout, bounds) = field()
        val line = layout.getLineForOffset(place)
        return Offset(bounds.left + x, bounds.top + (layout.getLineTop(line) + layout.getLineBottom(line)) / 2)
    }

    @Test
    fun hisTableLinesUpWhenTheEditorIsWideEnough() = runBlocking {
        val scene = openTheNote(OWNERS_NOTE, width = 1_400)
        val shown = scene.shownText()
        assertTrue("| Maquettes          | Inès        |" in shown, shown)
        // Lined up, 116 columns: wider than the editor beside the pane, which showed it as typed
        assertEquals(116, scene.tableLines().first().length)
    }

    // Beside the pane his table is cut to the editor's width, one line of the screen for each of its
    // lines, the | above each other; it scrolls sideways under a trackpad and the wheel with ⇧, never
    // under the wheel alone, and the note and the line numbers stay as they are
    @Test
    fun hisTableIsCutToTheEditorBesideThePaneAndScrollsSideways() = runBlocking {
        val screen = openTheNote(OWNERS_NOTE, width = 640)
        app.waitUntil("the table is cut") { screen.renderFrame(); screen.tableLines().first().startsWith("| Lot") && screen.tableLines().map { it.length }.distinct().size == 1 }
        val (layout, bounds) = screen.field()
        assertEquals(OWNERS_NOTE.lines().size, (0 until layout.lineCount).count { line -> layout.getLineStart(line).let { it == 0 || layout.layoutInput.text[it - 1] == '\n' } })
        assertTrue(screen.tableLines().first().length * 7.5f < bounds.width, "${screen.tableLines().first().length} columns in ${bounds.width} pixels")
        val numbers = screen.texts.mapNotNull { it.first.trim().toIntOrNull() }
        val pipes = screen.tableLines().map { line -> line.indices.filter { line[it] == '|' } }
        assertEquals(1, pipes.distinct().size, screen.tableLines().joinToString("\n"))

        val row = screen.pointOnLineOf(screen.shownText().indexOf("| Paiement"))
        // Two fingers sideways on a trackpad: 5 steps, 15 columns
        screen.wheelSidewaysAt(row.x, row.y, deltaX = 5f)
        app.waitUntil("the table scrolls") { screen.renderFrame(); !screen.tableLines().first().startsWith("| Lot") }
        // Every line from its 15th column, as many as before
        val whole = NoteeTableAligner().shownOf(OWNERS_NOTE, 1_000)!!.text.lines().drop(3).take(7)
        val width = scrolledWidth(screen)
        assertEquals(whole.map { it.substring(15, 15 + width) }, screen.tableLines())
        // The wheel alone over it: the table stays
        val scrolled = screen.tableLines()
        screen.wheelAt(row.x, row.y, deltaY = 3f)
        screen.renderFrame()
        assertEquals(scrolled, screen.tableLines())
        // The wheel with ⇧, back to its start, and no further
        screen.wheelSidewaysAt(row.x, row.y, deltaX = -10f, shift = true)
        app.waitUntil("the table scrolls back") { screen.renderFrame(); screen.tableLines().first().startsWith("| Lot") }
        // Over the text under it: nothing moves
        val text = screen.pointOnLineOf(screen.shownText().indexOf("Il reste"))
        screen.wheelSidewaysAt(text.x, text.y, deltaX = 5f)
        screen.renderFrame()
        assertTrue(screen.tableLines().first().startsWith("| Lot"))
        assertEquals(OWNERS_NOTE, app.editorText)
        assertEquals(numbers, screen.texts.mapNotNull { it.first.trim().toIntOrNull() })
        assertEquals((1..OWNERS_NOTE.lines().size).toList(), numbers)
    }

    // On a phone a finger dragged sideways over the table scrolls it, the way it goes; up or down it
    // is the editor's
    @Test
    fun aFingerDraggedSidewaysScrollsTheTable() = runBlocking {
        val screen = openTheNote(OWNERS_NOTE, width = 360)
        app.waitUntil("the table is cut") { screen.renderFrame(); screen.tableLines().first().startsWith("| Lot") }
        val row = screen.pointOnLineOf(screen.shownText().indexOf("| Paiement"), x = 200f)
        // Dragged 100 pixels to the left: what was on the right comes into sight
        screen.touch(listOf(row, Offset(row.x - 50f, row.y), Offset(row.x - 100f, row.y)))
        app.waitUntil("the table follows the finger") { screen.renderFrame(); !screen.tableLines().first().startsWith("| Lot") }
        val scrolled = screen.tableLines()
        // Up or down over it, the table stays. The gestures a moment apart, as a person makes them:
        // two touches at once are a double tap, which selects a word
        Thread.sleep(600)
        screen.touch(listOf(row, Offset(row.x, row.y - 40f), Offset(row.x, row.y - 80f)))
        screen.renderFrame()
        assertEquals(scrolled, screen.tableLines())
        Thread.sleep(600)
        // Back to the right: its start
        screen.touch(listOf(row, Offset(row.x + 150f, row.y), Offset(row.x + 300f, row.y)))
        val back = runCatching { app.waitUntil("the table back at its start") { screen.renderFrame(); screen.tableLines().first().startsWith("| Lot") } }
        assertTrue(back.isSuccess, "scrolled:\n${scrolled.joinToString("\n")}\nafter:\n${screen.tableLines().joinToString("\n")}\ncaret ${app.selection}")
        assertEquals(OWNERS_NOTE, app.editorText)
    }

    // Typed at the end of a row cut off on the right, the letters show and the caret with them; the
    // table scrolls with them, the | above each other
    @Test
    fun typingInACutRowKeepsTheCaretInSight() = runBlocking {
        val screen = openTheNote(OWNERS_NOTE, width = 640)
        app.waitUntil("the table is cut") { screen.renderFrame(); screen.tableLines().first().startsWith("| Lot") }
        val at = OWNERS_NOTE.indexOf("En retard") + "En retard".length
        screen.caretAt(TextRange(at))
        app.waitUntil("the table scrolls to the caret") { screen.renderFrame(); "En retard" in screen.shownText() }
        var typed = OWNERS_NOTE
        for ((index, letter) in " depuis lundi, à revoir".withIndex()) {
            screen.typeText(letter.toString())
            typed = typed.substring(0, at + index) + letter + typed.substring(at + index)
            app.waitForEditorText(typed)
            screen.renderFrame()
            val (layout, bounds) = screen.field()
            val caret = screen.caretShown()
            val x = layout.getCursorRect(caret).left
            assertTrue(x >= 0f && x <= bounds.width, "after « $letter » the caret is drawn at $x, out of ${bounds.width}\n${screen.shownText()}")
            // The letter just typed shows just before it
            assertEquals(letter, screen.shownText()[caret - 1], screen.shownText())
            assertEquals(1, screen.tableLines().map { line -> line.indices.filter { line[it] == '|' } }.distinct().size, screen.tableLines().joinToString("\n"))
        }
        assertTrue("retard depuis lundi, à revoir {bg" in screen.shownText(), screen.shownText())
    }

    // A selection from a cell of a cut row to the text under the table, copied: the note's text, what
    // is cut off included
    @Test
    fun aSelectionAcrossACutTableCopiesTheNotesText() = runBlocking {
        val screen = openTheNote(OWNERS_NOTE, width = 640)
        app.waitUntil("the table is cut") { screen.renderFrame(); screen.tableLines().first().startsWith("| Lot") }
        val from = OWNERS_NOTE.indexOf("Léa")
        val to = OWNERS_NOTE.indexOf("jours**")
        screen.caretAt(TextRange(from, to))
        screen.pressKey(Key.C, withCommandKey = true)
        app.waitUntil("the clipboard has the selection") { clipboard.text != null }
        assertEquals(OWNERS_NOTE.substring(from, to), clipboard.text)
        assertTrue("En retard {bg=red}" in clipboard.text!! && "=sum(lots.reste)" in clipboard.text!!)
        // Couper takes it out of the note, and Annuler brings it back
        screen.pressKey(Key.X, withCommandKey = true)
        app.waitForEditorText(OWNERS_NOTE.removeRange(from, to))
        screen.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(OWNERS_NOTE)
    }

    // Home and End, ⌘← and ⌘→ on a Mac, go to the ends of the row and not of what shows of it; a
    // search finds a word cut off and shows it
    @Test
    fun theEndsOfACutRowAndASearchShowWhatIsCutOff() = runBlocking {
        val screen = openTheNote(OWNERS_NOTE, width = 640)
        app.waitUntil("the table is cut") { screen.renderFrame(); screen.tableLines().first().startsWith("| Lot") }
        val rowStart = OWNERS_NOTE.indexOf("| Paiement")
        val rowEnd = OWNERS_NOTE.indexOf('\n', rowStart)
        for ((end, start) in listOf(Key.MoveEnd to Key.MoveHome, Key.DirectionRight to Key.DirectionLeft)) {
            val isCommand = end == Key.DirectionRight
            screen.caretAt(TextRange(rowStart + 4))
            screen.pressKey(end, withCommandKey = isCommand)
            app.waitUntil("the caret at the row's end") { screen.renderFrame(); app.cursor == rowEnd }
            app.waitUntil("its end shows") { screen.renderFrame(); screen.tableLines()[4].trimEnd().endsWith("|") && "| Paiement" !in screen.shownText() }
            screen.pressKey(start, withCommandKey = isCommand)
            app.waitUntil("the caret at the row's start") { screen.renderFrame(); app.cursor == rowStart }
            app.waitUntil("its start shows") { screen.renderFrame(); "| Paiement" in screen.shownText() }
            // With ⇧, the row selected to its end
            screen.pressKey(end, withCommandKey = isCommand, withShift = true)
            app.waitUntil("the row selected") { screen.renderFrame(); app.selection == TextRange(rowStart, rowEnd) }
        }
        // A search for a word cut off: the table scrolls to it. The caret out of the table leaves it
        // where it is
        screen.caretAt(TextRange(rowStart))
        app.waitUntil("the table at its start") { screen.renderFrame(); screen.tableLines().first().startsWith("| Lot") }
        screen.caretAt(TextRange(0))
        assertTrue(screen.tableLines().first().startsWith("| Lot") && "En retard" !in screen.shownText())
        app.search("retard")
        app.waitUntil("the match shows") { screen.renderFrame(); "En retard" in screen.shownText() }
        assertEquals(OWNERS_NOTE, app.editorText)
    }

    // The results of his formulas show beside them and are never the note's: not saved, not copied,
    // never under the caret, unknown to Annuler
    @Test
    fun theResultsAreNeverPartOfTheNote() = runBlocking {
        val screen = openTheNote(OWNERS_NOTE, width = 1_400, withResults = true)
        app.waitUntil("the results show") { screen.renderFrame(); "=prévus - passés → 9" in screen.shownText() && "\${sum(lots.reste)} → 25 jours" in screen.shownText() }
        assertEquals(OWNERS_NOTE, app.editorText)
        app.settle()
        app.waitForDatabaseText(app.openNoteId!!, OWNERS_NOTE)
        assertTrue("→" !in app.editorText)

        // A click on a result puts the caret at the end of its formula
        val formulaEnd = OWNERS_NOTE.indexOf("=prévus - passés", OWNERS_NOTE.indexOf("| Paiement")) + "=prévus - passés".length
        val shown = screen.shownText()
        val result = shown.indexOf("→ 9")
        val (layout, bounds) = screen.field()
        for (place in result until result + 3) {
            val box = layout.getBoundingBox(place)
            screen.clickAt(bounds.left + box.center.x, bounds.top + box.center.y)
            app.waitUntil("the click puts the caret at the formula's end") { screen.renderFrame(); app.cursor == formulaEnd }
        }
        // → steps over it, onto the note's next character
        screen.caretAt(TextRange(formulaEnd))
        screen.pressKey(Key.DirectionRight)
        app.waitUntil("one step") { screen.renderFrame(); app.cursor == formulaEnd + 1 }

        // A selection across results, copied: the note's text alone
        val from = OWNERS_NOTE.indexOf("=prévus", OWNERS_NOTE.indexOf("| API"))
        val to = OWNERS_NOTE.indexOf("jours**")
        screen.caretAt(TextRange(from, to))
        screen.pressKey(Key.C, withCommandKey = true)
        app.waitUntil("the clipboard has the selection") { clipboard.text != null }
        assertEquals(OWNERS_NOTE.substring(from, to), clipboard.text)

        // Typed in a formula: its result waits for its new value, the others stay; Annuler takes the
        // letter back and nothing else
        screen.caretAt(TextRange(formulaEnd))
        screen.typeText("x")
        val typed = OWNERS_NOTE.substring(0, formulaEnd) + "x" + OWNERS_NOTE.substring(formulaEnd)
        app.waitForEditorText(typed)
        app.waitUntil("its new value") { screen.renderFrame(); "=prévus - passésx → #NOM?" in screen.shownText() }
        assertTrue("=prévus - passés → 10" in screen.shownText())
        screen.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(OWNERS_NOTE)
        app.waitUntil("its value again") { screen.renderFrame(); "=prévus - passés → 9" in screen.shownText() }
        app.settle()
        app.waitForDatabaseText(app.openNoteId!!, OWNERS_NOTE)
    }

    companion object {
        // The source in his screenshot, lines 12 to 21
        val OWNERS_TABLE = """
            Table: Lots
            | Lot | Responsable | Prévus (j) | Passés (j) | Reste (j) | État |
            |:----|:------------|-----------:|-----------:|----------:|:----:|
            | Maquettes | Inès | 12 | 12 | =prévus - passés | Fini {bg=green} |
            | API de réservation | Karim | 25 | 19 | =prévus - passés | En cours {bg=blue} |
            | Paiement | Léa | 15 | 6 | =prévus - passés | En retard {bg=red} |
            | Tests | Karim | 10 | 0 | =prévus - passés | À faire |
            | **Total** | | =sum(lots.prévus) | =sum(lots.passés) | =sum(lots.reste) | |
        """.trimIndent()

        val OWNERS_NOTE = "# Refonte du site\n\n$OWNERS_TABLE\n\nIl reste **\${sum(lots.reste)} jours** de travail : à trois, environ \${round(sum(lots.reste) / 3, 1)} jours chacun."
    }
}
