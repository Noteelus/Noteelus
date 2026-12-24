@file:OptIn(ExperimentalComposeUiApi::class)

package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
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
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.notee.NoteeTableAligner
import com.melanoxy.noteelus.feature.editor.EditorScreen
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.feature.editor.items.EditorDropLine
import com.melanoxy.noteelus.feature.pane.EditorLayout
import com.melanoxy.noteelus.feature.editor.items.editorDropLineAt
import androidx.compose.ui.graphics.isSpecified
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The raw editor's tables shown with their columns lined up, the note's text untouched: the caret,
// the clicks, the keys, the clipboard and typing in a cell behave as on the note's own text
class EditorTablesTest {

    private val app = EditorTestApp()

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

    private var screen: TestScene? = null

    private fun open(width: Int = 800): TestScene = TestScene(width = width) {
        CompositionLocalProvider(
            LocalAppConfiguration provides AppConfiguration(width.dp, 600.dp),
            LocalClipboard provides clipboard,
        ) {
            EditorScreen(
                editorUiState = app.editorViewModel.editorUiState,
                onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed,
            )
        }
    }.also { screen = it }

    @AfterTest
    fun closeApp() {
        screen?.close()
        app.close()
    }

    private val budget = "| Poste | Prévu | Dépensé |\n|---|---:|---:|\n| Loyer | 950 | 950 |\n| Alimentation | 400 | 372,40 |"
    private val budgetShown = "| Poste        | Prévu | Dépensé |\n|--------------|------:|--------:|\n" +
        "| Loyer        |   950 |     950 |\n| Alimentation |   400 |  372,40 |"
    private val note = "# Budget\n\n$budget\n\nCourses de la semaine, au marché."

    // The field's layout, of the text it shows, and where it is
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

    private fun TestScene.shownText() = field().first.layoutInput.text.text

    // What the editor shows of a note, wide enough for its tables
    private fun shownOf(text: String) = NoteeTableAligner().shownOf(text, 1_000)?.text ?: text

    // The middle of the character shown at this place, on the screen
    private fun TestScene.pointOf(shownOffset: Int): Offset {
        val (layout, bounds) = field()
        val box = layout.getBoundingBox(shownOffset)
        return Offset(bounds.left + box.center.x, bounds.top + box.center.y)
    }

    private suspend fun openTheNote(text: String = note, width: Int = 800): TestScene {
        val screen = open(width)
        val (folder, notes) = app.folder("Dossier", "Budget" to text)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(text)
        app.waitUntil("the editor is laid out") { screen.renderFrame(); runCatching { screen.field() }.isSuccess }
        screen.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText) != null }
        app.settle()
        return screen
    }

    private suspend fun TestScene.waitForShown(text: String) {
        app.waitUntil("the editor shows\n$text\nit shows\n${runCatching { shownText() }.getOrNull()}") { renderFrame(); shownText() == text }
    }

    // The caret put there, and the frame that gives it to the field before a key
    private fun TestScene.caretAt(selection: TextRange) {
        app.select(selection)
        renderFrame()
        renderFrame()
    }

    private suspend fun alignOn(on: Boolean) {
        app.userPreferencesRepository.setAlignEditorTables(on)
        app.waitUntil("the setting is $on") { app.userPreferencesRepository.userPreferencesFlow.first().alignEditorTables == on }
    }

    @Test
    fun theTableShowsLinedUpAndTheNoteIsUntouched() = runBlocking {
        val screen = openTheNote()
        screen.waitForShown(note.replace(budget, budgetShown))
        // The note, the session and the database hold the note as it was typed
        assertEquals(note, app.editorText)
        app.settle()
        app.waitForDatabaseText(app.openNoteId!!, note)
        // Each | of a column at the same x on every line of the table
        val (layout, _) = screen.field()
        val shown = layout.layoutInput.text.text
        val tableStart = shown.indexOf("| Poste")
        val lines = budgetShown.lines()
        var lineStart = tableStart
        val xs = lines.map { line ->
            val pipes = line.indices.filter { line[it] == '|' }.map { layout.getBoundingBox(lineStart + it).left }
            lineStart += line.length + 1
            pipes
        }
        for (pipe in xs.first().indices) {
            val at = xs.map { it[pipe] }
            assertTrue(at.all { abs(it - at.first()) < 0.5f }, "pipe $pipe at $at")
        }
        // Off, the same note shows as it is
        alignOn(false)
        screen.waitForShown(note)
        alignOn(true)
        screen.waitForShown(note.replace(budget, budgetShown))
    }

    @Test
    fun theArrowsStopOnEachCharacterOfTheNoteAndCrossAPadInOneStep() = runBlocking {
        val screen = openTheNote()
        screen.waitForShown(note.replace(budget, budgetShown))
        val start = note.indexOf(budget)
        screen.caretAt(TextRange(start))
        for (offset in start + 1..start + budget.length) {
            screen.pressKey(Key.DirectionRight)
            screen.renderFrame()
            assertEquals(offset, app.cursor, "→ from ${offset - 1}")
        }
        for (offset in start + budget.length - 1 downTo start) {
            screen.pressKey(Key.DirectionLeft)
            screen.renderFrame()
            assertEquals(offset, app.cursor, "← from ${offset + 1}")
        }
        // Shift+→ selects the note's characters one by one too
        screen.caretAt(TextRange(note.indexOf("Loyer")))
        repeat(6) {
            screen.pressKey(Key.DirectionRight, withShift = true)
            screen.renderFrame()
        }
        assertEquals("Loyer ", note.substring(app.selection.min, app.selection.max))
    }

    @Test
    fun aClickOnAPadPutsTheCaretAtTheNearestPlaceOfItsCell() = runBlocking {
        val screen = openTheNote()
        screen.waitForShown(note.replace(budget, budgetShown))
        val shown = screen.shownText()
        // In the spaces after « Loyer »: at its end
        val pad = shown.indexOf("Loyer") + 5
        for (inPad in listOf(pad + 1, pad + 4, pad + 7)) {
            val at = screen.pointOf(inPad)
            screen.clickAt(at.x, at.y)
            app.waitUntil("the click lands") { screen.renderFrame(); app.cursor == note.indexOf("Loyer") + 5 }
        }
        // In the spaces before « 950 », right-aligned: at its start
        val price = shown.indexOf("  950") + 1
        val at = screen.pointOf(price - 1)
        screen.clickAt(at.x, at.y)
        app.waitUntil("the click lands at « 950 », it is at ${app.cursor}") { screen.renderFrame(); app.cursor == note.indexOf("950") }
        // In the stretched dashes: after the real ones
        val dashes = shown.indexOf("|---") + 8
        val onDashes = screen.pointOf(dashes)
        screen.clickAt(onDashes.x, onDashes.y)
        app.waitUntil("the click lands after the dashes, it is at ${app.cursor}") { screen.renderFrame(); app.cursor == note.indexOf("|---|") + 4 }
    }

    @Test
    fun typingInACellLinesTheTableUpAgainAndTheCaretStaysAfterTheLetter() = runBlocking {
        val screen = openTheNote()
        screen.waitForShown(note.replace(budget, budgetShown))
        val at = note.indexOf("Alimentation") + "Alimentation".length
        screen.caretAt(TextRange(at))
        screen.typeText("s")
        val typed = note.substring(0, at) + "s" + note.substring(at)
        app.waitForEditorText(typed)
        assertEquals(at + 1, app.cursor)
        val budgetTyped = budget.replace("Alimentation", "Alimentations")
        val shownTyped = "| Poste         | Prévu | Dépensé |\n|---------------|------:|--------:|\n" +
            "| Loyer         |   950 |     950 |\n| Alimentations |   400 |  372,40 |"
        screen.waitForShown(typed.replace(budgetTyped, shownTyped))
        // The caret is drawn just after the letter typed
        val (layout, _) = screen.field()
        val shown = layout.layoutInput.text.text
        val letter = shown.indexOf("Alimentations") + "Alimentation".length
        val caretX = layout.getCursorRect(letter + 1).left
        assertTrue(abs(caretX - layout.getBoundingBox(letter).right) < 0.5f, "the caret at $caretX, the s ends at ${layout.getBoundingBox(letter).right}")
        // A letter in a cell that is not the widest: the column keeps its width
        val loyer = typed.indexOf("Loyer") + 5
        screen.caretAt(TextRange(loyer))
        screen.typeText("x")
        app.waitForEditorText(typed.substring(0, loyer) + "x" + typed.substring(loyer))
        assertEquals(loyer + 1, app.cursor)
        screen.waitForShown(app.editorText.replace(budgetTyped.replace("Loyer", "Loyerx"), shownTyped.replace("| Loyer         |", "| Loyerx        |")))
        // ⌫ takes the x out, the caret back where it was, the table lined up again
        screen.pressKey(Key.Backspace)
        app.waitForEditorText(typed)
        assertEquals(loyer, app.cursor)
        screen.waitForShown(typed.replace(budgetTyped, shownTyped))
        // Annuler takes the letters back, the table lined up as before, and Rétablir brings them again
        screen.pressKey(Key.Z, withCommandKey = true)
        screen.renderFrame()
        screen.pressKey(Key.Z, withCommandKey = true)
        screen.renderFrame()
        screen.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(note)
        screen.waitForShown(note.replace(budget, budgetShown))
        screen.pressKey(Key.Z, withCommandKey = true, withShift = true)
        app.waitUntil("Rétablir brings the letters back") { app.editorText != note }
        screen.waitForShown(shownOf(app.editorText))
    }

    @Test
    fun copyAndCutAcrossPadsGiveTheNotesText() = runBlocking {
        val screen = openTheNote()
        screen.waitForShown(note.replace(budget, budgetShown))
        // A selection dragged with the mouse across pads, copied. First, and after a key without
        // modifiers: the scenes keep those of the last key for the mouse, and ⇧ held extends
        screen.pressKey(Key.DirectionRight)
        screen.renderFrame()
        val shown = screen.shownText()
        val start = screen.pointOf(shown.indexOf("Alimentation") + 3)
        val end = screen.pointOf(shown.indexOf("372,40") + 2)
        // The press composed before the moves, as a window draws between them
        screen.press(start)
        app.waitUntil("the press puts the caret there") { screen.renderFrame(); app.cursor == note.indexOf("Alimentation") + 3 }
        screen.moveHeld(start, end)
        screen.release(end)
        app.waitUntil("the drag selects") { screen.renderFrame(); !app.selection.collapsed }
        screen.pressKey(Key.C, withCommandKey = true)
        app.waitUntil("the clipboard has the drag") { clipboard.text != null }
        assertEquals(note.substring(note.indexOf("Alimentation") + 3, note.indexOf("372,40") + 2), clipboard.text)
        assertEquals(note.substring(app.selection.min, app.selection.max), clipboard.text)
        // A selection made with the keys, across the pads of two rows
        val from = note.indexOf("Loyer") + 2
        val to = note.indexOf("400") + 2
        screen.caretAt(TextRange(from, to))
        clipboard.entry = null
        screen.pressKey(Key.C, withCommandKey = true)
        app.waitUntil("the clipboard has the selection") { clipboard.text != null }
        assertEquals(note.substring(from, to), clipboard.text)
        // Couper takes the note's text out, and the table is lined up again
        screen.pressKey(Key.X, withCommandKey = true)
        val cut = note.removeRange(from, to)
        app.waitForEditorText(cut)
        assertEquals(from, app.cursor)
        screen.waitForShown(shownOf(cut))
        // Coller puts it back where the caret is
        screen.pressKey(Key.V, withCommandKey = true)
        app.waitForEditorText(note)
        assertEquals(to, app.cursor)
        screen.waitForShown(note.replace(budget, budgetShown))
    }

    // The keys that move by words, by lines and to the ends of a line give the caret and the
    // selection they give on the note shown as it is
    @Test
    fun wordAndLineKeysGoWhereTheyGoOnTheNotesOwnText() = runBlocking {
        // The table at the end of the note too, where the field's own way jumped to the end
        val text = "$note\n\n| a | b |\n|---|---|\n| long text here | x |"
        val screen = openTheNote(text)
        val offsets = (text.indexOf(budget) until text.length + 1).toList()
        data class Press(val name: String, val key: Key, val alt: Boolean = false, val shift: Boolean = false, val command: Boolean = false)
        val presses = listOf(
            Press("⌥←", Key.DirectionLeft, alt = true),
            Press("⌥→", Key.DirectionRight, alt = true),
            Press("⇧⌥←", Key.DirectionLeft, alt = true, shift = true),
            Press("⇧⌥→", Key.DirectionRight, alt = true, shift = true),
            Press("⌘←", Key.DirectionLeft, command = true),
            Press("⌘→", Key.DirectionRight, command = true),
            Press("⇧⌘→", Key.DirectionRight, shift = true, command = true),
        )
        fun pressAll(): List<String> = buildList {
            for (offset in offsets) for (press in presses) {
                screen.caretAt(TextRange(offset))
                screen.pressKey(press.key, withShift = press.shift, withAlt = press.alt, withCommandKey = press.command)
                screen.renderFrame()
                add("${press.name} from $offset: ${app.selection}")
            }
        }
        screen.waitForShown(shownOf(text))
        val lined = pressAll()
        alignOn(false)
        screen.waitForShown(text)
        val plain = pressAll()
        assertEquals(plain, lined)
    }

    @Test
    fun theKeysThatDeleteAWordDeleteWhatTheyDeleteOnTheNotesOwnText() = runBlocking {
        val text = "$note\n\n| a | b |\n|---|---|\n| long text here | x |"
        val screen = openTheNote(text)
        val offsets = listOf(text.indexOf("Loyer") + 5, text.indexOf("950"), text.indexOf("|---:|") + 2, text.indexOf("here"), text.length - 2, text.length)
        fun deleteAll(): List<String> = buildList {
            for (offset in offsets) for (forward in listOf(false, true)) {
                screen.caretAt(TextRange(offset))
                screen.pressKey(if (forward) Key.Delete else Key.Backspace, withAlt = true)
                screen.renderFrame()
                add("${if (forward) "⌥⌦" else "⌥⌫"} from $offset: ${app.cursor} ${app.editorText}")
                app.ui { app.editorViewModel.onEditorTextFieldValueChange(app.bufferId, TextFieldValue(text, TextRange(offset))) }
                screen.renderFrame()
            }
        }
        screen.waitForShown(shownOf(text))
        val lined = deleteAll()
        alignOn(false)
        screen.waitForShown(text)
        val plain = deleteAll()
        assertEquals(plain, lined)
    }

    @Test
    fun aDoubleClickSelectsTheWordOfItsCell() = runBlocking {
        val screen = openTheNote()
        screen.waitForShown(note.replace(budget, budgetShown))
        for (word in listOf("Alimentation", "Dépensé", "Loyer")) {
            val at = screen.pointOf(screen.shownText().indexOf(word) + 2)
            screen.doubleClickAt(at.x, at.y)
            app.waitUntil("« $word » is selected, the selection is ${app.selection}") {
                screen.renderFrame()
                note.substring(app.selection.min, app.selection.max) == word
            }
            screen.caretAt(TextRange(0))
        }
    }

    // Where the note's place is drawn, in the text shown, on the screen
    private fun TestScene.caretX(noteOffset: Int): Float {
        val (layout, bounds) = field()
        val shown = NoteeTableAligner().shownOf(app.editorText, 1_000)?.takeIf { it.text == layout.layoutInput.text.text }
        return bounds.left + layout.getCursorRect(shown?.toShown(noteOffset) ?: noteOffset).left
    }

    // The caret or the selection the field tells, in the text it shows
    private fun TestScene.inShown(selection: TextRange): TextRange {
        val shown = NoteeTableAligner().shownOf(app.editorText, 1_000)?.takeIf { it.text == shownText() } ?: return selection
        return TextRange(shown.toShown(selection.start), shown.toShown(selection.end))
    }

    // What f reads once the frames have stopped moving it: a menu grows into its place over its
    // first frames, from the clock's time at the first of them, which the test moves on
    private suspend fun TestScene.whenStill(f: () -> Float): Float {
        var last = Float.NaN
        app.waitUntil("it stops moving, at $last") {
            clockMillis += 1_000
            renderFrame()
            renderFrame()
            val now = f()
            (now == last).also { last = now }
        }
        return last
    }

    // The list of choices and the link field open at the caret, where the cell's text is drawn: as
    // far from it as they open from their text in a note shown as it is. A cell of the last column,
    // which the pads move far from where the note's offset would put it
    @Test
    fun theChoicesAndTheLinkFieldOpenWhereTheCellIsDrawn() = runBlocking {
        val text = "$note\n\n::var[Budget]{budget=80}"
        val screen = openTheNote(text)
        val cell = text.indexOf("950 |\n") // the second « 950 » of the row

        // Where the list and the link field open, from where their text is drawn
        suspend fun openings(): Pair<Float, Float> {
            app.ui { app.editorViewModel.onEditorTextFieldValueChange(app.bufferId, TextFieldValue(text, TextRange(cell + 3))) }
            // The field holds the caret before the keys, which it types where it shows it
            app.waitUntil("the field has the caret") { screen.renderFrame(); screen.focusedFieldSelection == screen.inShown(TextRange(cell + 3)) }
            screen.typeText("\${bu")
            app.waitForEditorText(text.substring(0, cell + 3) + "\${bu" + text.substring(cell + 3))
            app.waitUntil("the list shows « budget », it shows ${screen.popupTexts}") { screen.renderFrame(); screen.popupTexts.any { it.first == "budget" } }
            val list = screen.whenStill { screen.popupTexts.first { it.first == "budget" }.second.left } - screen.caretX(cell + 3)
            screen.pressKey(Key.Escape)
            app.waitUntil("the list closes") { screen.renderFrame(); screen.popupCount == 0 }

            app.ui { app.editorViewModel.onEditorTextFieldValueChange(app.bufferId, TextFieldValue(text, TextRange(cell, cell + 3))) }
            app.waitUntil("the field has the selection") { screen.renderFrame(); screen.focusedFieldSelection == screen.inShown(TextRange(cell, cell + 3)) }
            screen.pressKey(Key.K, withCommandKey = true)
            app.waitUntil("the link field opens") { screen.renderFrame(); screen.popupCount > 0 }
            // The field itself, not the layer it is drawn in, which takes the whole screen
            val link = screen.whenStill { screen.popupNodeBounds.filter { it.width < 600f }.minOf { it.left } } - screen.caretX(cell)
            screen.pressKey(Key.Escape)
            app.waitUntil("the link field closes") { screen.renderFrame(); screen.popupCount == 0 }
            return list to link
        }

        screen.waitForShown(shownOf(text))
        val linedX = screen.caretX(cell)
        val lined = openings()
        alignOn(false)
        screen.waitForShown(text)
        // The pads move the cell far
        assertTrue(linedX - screen.caretX(cell) > 60f, "the pads move the cell by ${linedX - screen.caretX(cell)}")
        val plain = openings()
        // To the pixel the menu is placed at: without the way through the pads it would open 13
        // columns off. A column off, once in a few runs, was the menu read while it still grew from
        // its first frame, with the pads or without
        assertTrue(abs(lined.first - plain.first) < 1f, "the list opens ${lined.first} from its text, ${plain.first} without the pads")
        assertTrue(abs(lined.second - plain.second) < 1f, "the link field opens ${lined.second} from its text, ${plain.second} without the pads")
    }

    // A search lights the word in its cell and not the pads around it; the line files dropped would
    // land at, the scroll sync's lines and the line numbers are the note's own
    @Test
    fun theSearchTheDropLineTheLinesAndTheirNumbersReadTheNotesOffsets() = runBlocking {
        val screen = openTheNote()
        screen.waitForShown(note.replace(budget, budgetShown))
        app.search("Loyer")
        app.waitUntil("the search lights its match") {
            screen.renderFrame()
            screen.field().first.layoutInput.text.spanStyles.any { it.item.background.isSpecified }
        }
        val (layout, _) = screen.field()
        val shown = layout.layoutInput.text
        val lit = shown.spanStyles.filter { it.item.background.isSpecified }.map { shown.text.substring(it.start, it.end) }
        assertEquals(listOf("Loyer"), lit)
        // A match from the space after a cell's text: the pad between them stays out of it
        app.search(" | 95")
        app.waitUntil("the search lights its matches") {
            screen.renderFrame()
            screen.field().first.layoutInput.text.let { text -> text.spanStyles.count { it.item.background.isSpecified } == 2 }
        }
        val shownNow = screen.field().first.layoutInput.text
        val alignedNote = NoteeTableAligner().shownOf(note, 1_000)!!
        val matches = Regex(Regex.escape(" | 95")).findAll(note).map { it.range.first to it.range.last + 1 }.toList()
        val expected = matches.map { (start, end) -> alignedNote.text.substring(alignedNote.startToShown(start), alignedNote.endToShown(end)) }
        assertTrue(expected.first().startsWith(" |"), expected.first())
        assertEquals(expected, shownNow.spanStyles.filter { it.item.background.isSpecified }.sortedBy { it.start }.map { shownNow.text.substring(it.start, it.end) })
        app.search("")

        val aligned = NoteeTableAligner().shownOf(note, 1_000)!!
        val editor = EditorLayout(layout, aligned)
        val lineStarts = listOf(0) + note.indices.filter { note[it] == '\n' }.map { it + 1 }
        lineStarts.forEachIndexed { index, start ->
            // One screen line for each line of the note, as before
            assertEquals(index, editor.lineForOffset(start))
            assertEquals(start, editor.lineStart(index))
            // Files dropped over the upper half of a line land just before it
            assertEquals(EditorDropLine(start, layout.getLineTop(index)), editorDropLineAt(layout, note, layout.getLineTop(index) + 2f, aligned))
        }
        val numbers = screen.texts.filter { it.first.trim().toIntOrNull() != null }.map { it.first.trim().toInt() }
        assertEquals((1..lineStarts.size).toList(), numbers)
    }

    // The editor's font has no glyph for a CJK character or an emoji: the system draws it with another
    // font, over a part of a column that no spaces can line up. Such a row shows as typed, and every
    // other row of the table lines up to the pixel, accents, € and — with them
    @Test
    fun aRowDrawnByAnotherFontShowsAsTypedAndTheOthersLineUpToThePixel() = runBlocking {
        val table = "| Mot | Sens |\n|---|---|\n| 漢字 | kanji |\n| café 👍 | ok |\n| é € — | x |\n| un long mot | y |"
        val text = "Avant\n\n$table\n\nAprès"
        val screen = openTheNote(text)
        app.waitUntil("the table is lined up") { screen.renderFrame(); screen.shownText() != text }
        val (layout, _) = screen.field()
        val shown = layout.layoutInput.text.text
        val lines = shown.lines()
        assertTrue("| 漢字 | kanji |" in lines && "| café 👍 | ok |" in lines, shown)
        var start = 0
        val pipes = lines.mapNotNull { line ->
            val xs = line.indices.filter { line[it] == '|' }.map { layout.getBoundingBox(start + it).left }
            start += line.length + 1
            xs.takeIf { line.startsWith("|") && line !in listOf("| 漢字 | kanji |", "| café 👍 | ok |") }
        }
        assertEquals(4, pipes.size)
        for (pipe in pipes.first().indices) {
            val at = pipes.map { it[pipe] }
            assertTrue(at.all { abs(it - at.first()) < 0.5f }, "pipe $pipe at $at in\n$shown")
        }
    }

    // A table wider than the editor is cut to its width, each line on one line; a narrow one is
    // lined up whole
    @Test
    fun aTableWiderThanTheEditorIsCutToItsWidthAndANarrowOneLinedUp() = runBlocking {
        val wide = "| Dépense | Montant |\n|---|---:|\n| Alimentation et produits d'entretien | 372,40 € par mois |"
        val narrow = "| a | b |\n|---|---|\n| long | x |"
        val text = "$wide\n\n$narrow"
        val screen = openTheNote(text, width = 380)
        app.waitUntil("the wide table is cut") { screen.renderFrame(); screen.shownText().startsWith("| Dépense") && screen.shownText().endsWith("\n\n| a    | b |\n|------|---|\n| long | x |") }
        val lines = screen.shownText().lines()
        val (layout, _) = screen.field()
        // One screen line for each line of the note, the three of the wide table as long
        assertEquals(text.lines().size, layout.lineCount)
        assertEquals(1, lines.take(3).map { it.length }.distinct().size)
        assertTrue(lines[0].length < "| Dépense                              | Montant           |".length)
    }
}
