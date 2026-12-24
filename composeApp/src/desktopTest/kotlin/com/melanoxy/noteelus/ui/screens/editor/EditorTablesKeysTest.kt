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
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.notee.NoteeShownText
import com.melanoxy.noteelus.core.notee.NoteeTableAligner
import com.melanoxy.noteelus.feature.editor.EditorScreen
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The keys, the mouse and a screen reader in the raw editor while its tables are lined up: the caret
// and the selection land where they land on the note's own text, never somewhere else in the note,
// also when keys come faster than the frames
class EditorTablesKeysTest {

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

    private fun open(width: Int = 800, isDrawnByTheTestOnly: Boolean = false): TestScene = TestScene(width = width, isDrawnByTheTestOnlyAtFirst = isDrawnByTheTestOnly) {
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
    private val note = "# Budget\n\n$budget\n\nCourses de la semaine, au marché du samedi matin.\nab\n" +
        "| a | b |\n|---|---|\n| une ligne plus longue | x |\nfin"

    // Whether Réglages line the tables up
    private var isAligned = true

    // What the editor shows of a note, wide enough for its tables
    private fun shownOf(text: String): NoteeShownText =
        NoteeTableAligner().shownOf(text, 1_000)?.takeIf { isAligned } ?: NoteeShownText(text, emptyList())

    // Runs on the field's semantics node, in the frames' thread
    private fun <T> TestScene.onField(read: (SemanticsNode) -> T): T {
        var result: Result<T>? = null
        boundsOf { node ->
            val isField = node.config.getOrNull(SemanticsActions.GetTextLayoutResult) != null && node.config.getOrNull(SemanticsProperties.EditableText) != null
            if (isField) result = runCatching { read(node) }
            isField
        }
        return checkNotNull(result) { "no editor on the screen" }.getOrThrow()
    }

    // The field's layout, of the text it shows, and where it is
    private fun TestScene.field(): Pair<TextLayoutResult, Rect> = onField { node ->
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        layouts.first() to node.boundsInRoot
    }

    private fun TestScene.shownText() = field().first.layoutInput.text.text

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
        screen.waitForShown(shownOf(text).text)
        return screen
    }

    private suspend fun TestScene.waitForShown(text: String) {
        app.waitUntil("the editor shows\n$text\nit shows\n${runCatching { shownText() }.getOrNull()}") { renderFrame(); shownText() == text }
    }

    // The note and the caret put there, and the frames that give them to the field before a key
    private suspend fun TestScene.valueIs(text: String, selection: TextRange) {
        app.ui { app.editorViewModel.onEditorTextFieldValueChange(app.bufferId, TextFieldValue(text, selection)) }
        val shown = shownOf(text)
        val inShown = TextRange(shown.toShown(selection.start), shown.toShown(selection.end))
        app.waitUntil("the field holds $selection") { renderFrame(); shownText() == shown.text && focusedFieldSelection == inShown }
        renderFrame()
    }

    private suspend fun alignOn(on: Boolean) {
        app.userPreferencesRepository.setAlignEditorTables(on)
        app.waitUntil("the setting is $on") { app.userPreferencesRepository.userPreferencesFlow.first().alignEditorTables == on }
        isAligned = on
    }

    private class Step(val name: String, val act: TestScene.() -> Unit)

    private fun letter(char: Char) = Step("$char") { typeText("$char") }
    private fun key(name: String, key: Key, alt: Boolean = false, shift: Boolean = false) = Step(name) { pressKey(key, withAlt = alt, withShift = shift) }

    // ---- KEYS FASTER THAN THE FRAMES ----

    // Each sequence gives the same note and the same caret when its keys all come before the next
    // frame as when a frame comes between them: no key is dropped, none reads an older text
    @Test
    fun keysBeforeTheNextFrameGiveWhatTheyGiveOneFrameApart() = runBlocking {
        val screen = openTheNote()
        val from = TextRange(note.indexOf("Loyer") + 5)
        val wordLeft = key("⌥←", Key.DirectionLeft, alt = true)
        val wordRight = key("⌥→", Key.DirectionRight, alt = true)
        val selectWordRight = key("⇧⌥→", Key.DirectionRight, alt = true, shift = true)
        val deleteWord = key("⌥⌫", Key.Backspace, alt = true)
        val deleteNextWord = key("⌥⌦", Key.Delete, alt = true)
        val down = key("↓", Key.DirectionDown)
        val up = key("↑", Key.DirectionUp)
        val enter = key("⏎", Key.Enter)
        // In the middle of a word: the text the field laid out last would put the words and the lines
        // elsewhere than the newest text does
        val midWord = TextRange(note.indexOf("Loyer") + 3)
        val inMiddle = listOf(
            listOf(letter(' '), wordRight),
            listOf(letter(' '), deleteWord),
            listOf(enter, down),
            listOf(enter, up),
        )
        val sequences = listOf(
            listOf(letter('x'), deleteWord),
            listOf(letter('x'), wordLeft),
            listOf(letter('x'), letter('y'), deleteWord, letter('z')),
            listOf(wordRight, wordRight, wordRight),
            listOf(wordLeft, wordLeft, deleteNextWord),
            listOf(selectWordRight, selectWordRight),
            listOf(deleteWord, letter('L'), letter('o')),
            listOf(wordLeft, letter('y')),
            listOf(down, down, up),
            listOf(letter('x'), down),
            listOf(down, letter('y')),
            listOf(wordRight, down),
        )
        for (steps in sequences + inMiddle) {
            val name = steps.joinToString(" ") { it.name }
            val from = if (steps in inMiddle) midWord else from
            screen.valueIs(note, from)
            for (step in steps) {
                step.act(screen)
                screen.renderFrame()
                screen.renderFrame()
            }
            app.settle()
            val oneFrameApart = app.editorText to app.selection

            screen.valueIs(note, from)
            screen.isDrawnByTheTestOnly = true
            try {
                for (step in steps) step.act(screen)
            } finally {
                screen.isDrawnByTheTestOnly = false
            }
            app.settle()
            repeat(3) { screen.renderFrame() }
            assertEquals(oneFrameApart, app.editorText to app.selection, "$name before the next frame")
        }
    }

    // Empty cells without spaces, where a word's end in the text shown goes back to the caret's own
    // offset: ⌥→ and ⌥← move on as they do on the note shown as it is
    @Test
    fun wordKeysCrossEmptyCellsAsOnTheNotesOwnText() = runBlocking {
        val text = "| a | b | c |\n|---|---|---|\n| long text || x |\n||| y |\nfin"
        val screen = openTheNote(text)
        val offsets = (0..text.length).toList()
        fun pressAll(): List<String> = buildList {
            for (offset in offsets) for ((name, key) in listOf("⌥→" to Key.DirectionRight, "⌥←" to Key.DirectionLeft)) {
                runBlocking { screen.valueIs(text, TextRange(offset)) }
                screen.pressKey(key, withAlt = true)
                screen.renderFrame()
                add("$name from $offset: ${app.selection}")
            }
        }
        val lined = pressAll()
        alignOn(false)
        screen.waitForShown(text)
        assertEquals(pressAll(), lined)
    }

    // Words deleted one after the other, each on the text the one before left: as on the note
    // shown as it is
    @Test
    fun wordsDeletedOneAfterTheOtherAsOnTheNotesOwnText() = runBlocking {
        val screen = openTheNote()
        val offsets = listOf(note.indexOf("Alimentation") + 12, note.indexOf("372,40") + 6, note.indexOf("| une ligne") + 2, note.indexOf("matin."))
        fun deleteAll(): List<String> = buildList {
            for (offset in offsets) for (key in listOf(Key.Backspace, Key.Delete)) {
                runBlocking { screen.valueIs(note, TextRange(offset)) }
                repeat(3) {
                    screen.pressKey(key, withAlt = true)
                    screen.renderFrame()
                    screen.renderFrame()
                }
                add("⌥$key×3 from $offset: ${app.selection} ${app.editorText}")
            }
        }
        val lined = deleteAll()
        screen.valueIs(note, TextRange(0))
        alignOn(false)
        screen.waitForShown(note)
        assertEquals(deleteAll(), lined)
    }

    // ---- ↑ AND ↓ ----

    // Where ↑ or ↓ must land, read on the screen: the line above or below, at the place of the note
    // drawn nearest the caret's x, or the end of that line's text when it is shorter
    private fun expectedJump(layout: TextLayoutResult, shown: NoteeShownText, from: Int, lines: Int, x: Float): Set<Int> {
        val line = layout.getLineForOffset(shown.toShown(from)) + lines
        if (line < 0) return setOf(0)
        if (line >= layout.lineCount) return setOf(shown.noteLength)
        if (x >= layout.getLineRight(line)) return setOf(shown.toNote(layout.getLineEnd(line, visibleEnd = true)))
        val places = (layout.getLineStart(line)..layout.getLineEnd(line, visibleEnd = true))
        val distances = places.associateWith { abs(layout.getCursorRect(it).left - x) }
        val nearest = distances.values.min()
        return distances.filterValues { it - nearest < 0.01f }.keys.map { shown.toNote(it) }.toSet()
    }

    @Test
    fun upAndDownLandOnTheLineAboveOrBelowAtTheCaretsColumnFromEveryPlace() = runBlocking {
        val screen = openTheNote()
        val shown = shownOf(note)
        val (layout, _) = screen.field()
        val failures = mutableListOf<String>()
        for (from in 0..note.length) for ((name, key, lines) in listOf(Triple("↓", Key.DirectionDown, 1), Triple("↑", Key.DirectionUp, -1))) {
            screen.valueIs(note, TextRange(from))
            val x = layout.getCursorRect(shown.toShown(from)).left
            screen.pressKey(key)
            screen.renderFrame()
            val expected = expectedJump(layout, shown, from, lines, x)
            if (app.selection.collapsed.not() || app.cursor !in expected) failures += "$name from $from: ${app.selection}, expected $expected"
        }
        assertEquals(emptyList(), failures)
        // ⇧ keeps the start of the selection
        val from = note.indexOf("marché") + 4
        screen.valueIs(note, TextRange(from))
        screen.pressKey(Key.DirectionDown, withShift = true)
        screen.renderFrame()
        assertEquals(TextRange(from, note.indexOf("ab\n") + 2), app.selection)
        screen.pressKey(Key.DirectionUp, withShift = true)
        screen.pressKey(Key.DirectionUp, withShift = true)
        screen.renderFrame()
        val x = layout.getCursorRect(shown.toShown(from)).left
        assertTrue(app.selection.start == from && app.selection.end in expectedJump(layout, shown, from, -1, x), "⇧↑ from $from: ${app.selection}")
    }

    // The field's own way put the caret 40 characters further, in the last line, after ↓ from the
    // end of a long line onto a shorter one; and the caret keeps its column over a short line
    @Test
    fun downFromTheEndOfALongLineLandsAtTheEndOfTheShorterOneAndKeepsItsColumn() = runBlocking {
        val screen = openTheNote()
        val end = note.indexOf("matin.") + 6
        screen.valueIs(note, TextRange(end))
        screen.pressKey(Key.DirectionDown)
        screen.renderFrame()
        assertEquals(note.indexOf("ab\n") + 2, app.cursor)
        screen.typeText("c")
        app.waitForEditorText(note.replace("\nab\n", "\nabc\n"))
        // Over the short line and back up: the column is the one before
        screen.valueIs(note, TextRange(note.indexOf("semaine")))
        screen.pressKey(Key.DirectionDown)
        screen.renderFrame()
        screen.pressKey(Key.DirectionUp)
        screen.renderFrame()
        assertEquals(note.indexOf("semaine"), app.cursor)
        // A word moved by ⌥→ then ↓: the column is the one after the word
        screen.valueIs(note, TextRange(note.indexOf("Courses")))
        screen.pressKey(Key.DirectionRight, withAlt = true)
        screen.renderFrame()
        screen.pressKey(Key.DirectionDown)
        screen.renderFrame()
        assertEquals(note.indexOf("ab\n") + 2, app.cursor)
        screen.valueIs(note, TextRange(note.indexOf("| une ligne") + 2))
        screen.pressKey(Key.DirectionRight, withAlt = true)
        screen.renderFrame()
        screen.pressKey(Key.DirectionUp)
        screen.renderFrame()
        screen.pressKey(Key.DirectionDown)
        screen.renderFrame()
        assertEquals(note.indexOf("| une ligne") + 5, app.cursor)
    }

    // ---- SELECTIONS ----

    // ⇧← and ⇧→ select the note's characters one by one, across the pads and across a row's end, as
    // on the note shown as it is
    @Test
    fun shiftArrowsSelectTheNotesCharactersAcrossPadsAndRowEnds() = runBlocking {
        val screen = openTheNote()
        val offsets = (note.indexOf(budget)..note.indexOf(budget) + budget.length).toList()
        fun selectAll(): List<String> = buildList {
            for (offset in offsets) for (key in listOf(Key.DirectionLeft, Key.DirectionRight)) {
                runBlocking { screen.valueIs(note, TextRange(offset)) }
                repeat(3) {
                    screen.pressKey(key, withShift = true)
                    screen.renderFrame()
                }
                add("⇧$key×3 from $offset: ${app.selection}")
            }
        }
        val lined = selectAll()
        alignOn(false)
        screen.waitForShown(note)
        val plain = selectAll()
        assertEquals(plain, lined)
    }

    // A drag from a pad to a pad, and from a cell to the paragraph under the table, selects the
    // note's text between the places of the note the two points stand for; a triple click selects
    // the row as it does on the note shown as it is
    @Test
    fun dragsAndATripleClickSelectTheNotesText() = runBlocking {
        val screen = openTheNote()
        val shown = shownOf(note)
        // A key without modifiers first: the scene keeps those of the last key for the mouse
        screen.pressKey(Key.DirectionRight)
        screen.renderFrame()
        fun drag(fromShown: Int, toShown: Int): TextRange {
            val start = screen.pointOf(fromShown)
            val end = screen.pointOf(toShown)
            screen.press(start)
            runBlocking { app.waitUntil("the press lands") { screen.renderFrame(); app.selection.collapsed } }
            screen.moveHeld(start, end)
            screen.release(end)
            runBlocking { app.waitUntil("the drag selects") { screen.renderFrame(); !app.selection.collapsed } }
            return app.selection
        }
        // From the pad after « Loyer » to the pad before « 400 », right-aligned
        val loyerPad = shown.text.indexOf("Loyer") + 8
        val pricePad = shown.text.indexOf("   400") + 1
        val padToPad = drag(loyerPad, pricePad)
        assertEquals(TextRange(note.indexOf("Loyer") + 5, note.indexOf("400")), padToPad)
        // From inside a cell to inside the paragraph under the table
        val inCell = shown.text.indexOf("Alimentation") + 6
        val inParagraph = shown.text.indexOf("semaine") + 3
        val out = drag(inCell, inParagraph)
        assertEquals(TextRange(note.indexOf("Alimentation") + 6, note.indexOf("semaine") + 3), out)
        screen.pressKey(Key.C, withCommandKey = true)
        app.waitUntil("the clipboard has the drag") { clipboard.text != null }
        assertEquals(note.substring(out.min, out.max), clipboard.text)

        // A triple click on the row of « Loyer »: what it selects on the note shown as it is
        fun tripleClick(at: Offset): TextRange {
            runBlocking { screen.valueIs(note, TextRange(0)) }
            screen.clickAt(at.x, at.y)
            screen.clickAt(at.x, at.y)
            screen.clickAt(at.x, at.y)
            runBlocking { app.waitUntil("the clicks select") { screen.renderFrame(); !app.selection.collapsed } }
            return app.selection
        }
        val lined = tripleClick(screen.pointOf(shown.text.indexOf("Loyer") + 2))
        alignOn(false)
        screen.waitForShown(note)
        val plain = tripleClick(screen.pointOf(note.indexOf("Loyer") + 2))
        assertEquals(plain, lined)
        assertEquals("| Loyer | 950 | 950 |", note.substring(lined.min, lined.max).trimEnd('\n'))
    }

    // Cmd+A, Cmd+X and Cmd+V in the middle of a cell, a paste with a line break and a pipe, Tab, and
    // Annuler and Rétablir of each: the note gets what it gets as it is, the caret after what came in
    @Test
    fun selectAllCutPasteTabAndUndoInACell() = runBlocking {
        val screen = openTheNote()
        val inCell = note.indexOf("Alimentation") + 6
        // Cmd+A selects the whole note, Cmd+X takes it out, Cmd+V puts it back
        screen.valueIs(note, TextRange(inCell))
        screen.pressKey(Key.A, withCommandKey = true)
        app.waitUntil("everything is selected, ${app.selection}") { screen.renderFrame(); app.selection == TextRange(0, note.length) }
        screen.pressKey(Key.X, withCommandKey = true)
        app.waitForEditorText("")
        assertEquals(note, clipboard.text)
        screen.pressKey(Key.V, withCommandKey = true)
        app.waitForEditorText(note)
        assertEquals(note.length, app.cursor)
        screen.waitForShown(shownOf(note).text)

        // A paste in the middle of a cell, of a word, then of a pipe and a line break
        for (pasted in listOf("XY", "a|b\n| c")) {
            screen.valueIs(note, TextRange(inCell))
            clipboard.entry = ClipEntry(StringSelection(pasted))
            screen.pressKey(Key.V, withCommandKey = true)
            val after = note.substring(0, inCell) + pasted + note.substring(inCell)
            app.waitForEditorText(after)
            assertEquals(inCell + pasted.length, app.cursor)
            screen.waitForShown(shownOf(after).text)
            // Annuler takes it out, Rétablir brings it back, and the next letter goes after it
            screen.pressKey(Key.Z, withCommandKey = true)
            app.waitForEditorText(note)
            screen.waitForShown(shownOf(note).text)
            screen.pressKey(Key.Z, withCommandKey = true, withShift = true)
            app.waitForEditorText(after)
            screen.waitForShown(shownOf(after).text)
            app.waitUntil("the field holds the caret after the paste") {
                screen.renderFrame(); screen.focusedFieldSelection == TextRange(shownOf(after).toShown(inCell + pasted.length))
            }
            screen.typeText("!")
            app.waitForEditorText(note.substring(0, inCell) + pasted + "!" + note.substring(inCell))
            screen.pressKey(Key.Z, withCommandKey = true)
            app.waitForEditorText(after)
            screen.pressKey(Key.Z, withCommandKey = true)
            app.waitForEditorText(note)
        }

        // A tab in a cell (the Tab key itself goes to the next cell now, row E, so the text comes as a
        // paste or a keyboard's would): the row cannot be lined up and shows as it is, the caret after the tab
        screen.valueIs(note, TextRange(inCell))
        val tabbed = note.substring(0, inCell) + "\t" + note.substring(inCell)
        app.type(tabbed)
        app.select(TextRange(inCell + 1))
        app.waitForEditorText(tabbed)
        assertEquals(inCell + 1, app.cursor)
        screen.waitForShown(shownOf(tabbed).text)
        assertTrue(shownOf(tabbed).text.contains("| Alimen\ttation | 400 | 372,40 |"), shownOf(tabbed).text)
        screen.typeText("z")
        app.waitForEditorText(note.substring(0, inCell) + "\tz" + note.substring(inCell))
    }

    // Letters typed one by one at the end of the widest cell: the table lines up again at each, the
    // caret stays just after the letter typed, on the screen too; and typed before the frames come
    @Test
    fun typingFastInACellKeepsTheCaretAfterEachLetter() = runBlocking {
        val screen = openTheNote()
        val at = note.indexOf("Alimentation") + "Alimentation".length
        screen.valueIs(note, TextRange(at))
        val word = "s et frais"
        var text = note
        word.forEachIndexed { index, char ->
            screen.typeText("$char")
            text = text.substring(0, at + index) + char + text.substring(at + index)
            app.waitForEditorText(text)
            assertEquals(at + index + 1, app.cursor)
            val shown = shownOf(text)
            screen.waitForShown(shown.text)
            val (layout, _) = screen.field()
            val caret = layout.getCursorRect(shown.toShown(at + index + 1)).left
            val letter = layout.getBoundingBox(shown.toShown(at + index))
            assertEquals(char, layout.layoutInput.text.text[shown.toShown(at + index)])
            assertTrue(abs(caret - letter.right) < 0.5f, "after « $char » the caret is at $caret, the letter ends at ${letter.right}")
        }
        // The same letters before the next frame
        screen.valueIs(note, TextRange(at))
        screen.isDrawnByTheTestOnly = true
        word.forEach { screen.typeText("$it") }
        screen.isDrawnByTheTestOnly = false
        app.waitForEditorText(text)
        assertEquals(at + word.length, app.cursor)
        screen.waitForShown(shownOf(text).text)
    }

    // ---- A SCREEN READER ----

    // A screen reader reads the text shown: the caret it is told is the place in that text, and a
    // letter it types in it, or a pad it deletes, writes into the note the letter alone and no pad
    @Test
    fun aScreenReaderIsToldTheCaretInTheTextShownAndWritesNoPad() = runBlocking {
        val screen = openTheNote()
        val shown = shownOf(note)
        val at = note.indexOf("Alimentation") + 3
        screen.valueIs(note, TextRange(at, at + 4))
        val (told, text) = screen.onField { node -> node.config[SemanticsProperties.TextSelectionRange] to node.config[SemanticsProperties.EditableText] }
        assertEquals(shown.text, text.text)
        assertEquals(TextRange(shown.toShown(at), shown.toShown(at + 4)), told)
        assertEquals(note.substring(at, at + 4), text.text.substring(told.start, told.end))

        // What a reader writes: the whole text shown, with its change
        fun readerWrites(newShown: String) = screen.onField { node -> node.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(newShown)) }
        val inShown = shown.toShown(at)
        readerWrites(shown.text.substring(0, inShown) + "é" + shown.text.substring(inShown))
        val withLetter = note.substring(0, at) + "é" + note.substring(at)
        app.waitForEditorText(withLetter)
        assertEquals(at + 1, app.cursor)
        // Spaces of a pad taken out: the note does not change
        val shownWithLetter = shownOf(withLetter)
        screen.waitForShown(shownWithLetter.text)
        val pad = shownWithLetter.text.indexOf("Loyer") + 7
        readerWrites(shownWithLetter.text.removeRange(pad, pad + 3))
        app.settle()
        assertEquals(withLetter, app.editorText)
    }

    // ---- THE FIRST FRAME ----

    // The editor appears on a note with tables and shows it as it is for its first frame: a click and
    // a drag that start in that frame land where they were aimed, in the text then shown
    @Test
    fun aClickAndADragInTheFirstFrameLandWhereTheyAimed() = runBlocking {
        val (folder, notes) = app.folder("Dossier", "Budget" to note)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(note)
        app.settle()
        for (isDrag in listOf(false, true)) {
            screen?.close()
            val screen = open(isDrawnByTheTestOnly = true)
            screen.renderFrame()
            val (layout, bounds) = screen.field()
            val first = layout.layoutInput.text.text
            fun point(offset: Int) = layout.getBoundingBox(offset).let { Offset(bounds.left + it.center.x, bounds.top + it.center.y) }
            val shownFirst = if (first == note) NoteeShownText(note, emptyList()) else shownOf(note)
            assertEquals(shownFirst.text, first)
            val from = first.indexOf("Alimentation") + 4
            val to = first.indexOf("semaine") + 2
            screen.press(point(from))
            screen.renderFrame()
            if (isDrag) {
                screen.moveHeld(point(from), point(to), steps = 3)
                screen.release(point(to))
            } else {
                screen.release(point(from))
            }
            repeat(3) { screen.renderFrame() }
            val expected = if (isDrag) TextRange(shownFirst.toNote(from), shownFirst.toNote(to)) else TextRange(shownFirst.toNote(from))
            assertEquals(expected, app.selection, if (isDrag) "the drag" else "the click")
            screen.isDrawnByTheTestOnly = false
            screen.waitForShown(shownOf(note).text)
        }
    }
}
