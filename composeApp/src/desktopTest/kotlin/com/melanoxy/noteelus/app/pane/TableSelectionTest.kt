package com.melanoxy.noteelus.app.pane

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.feature.pane.typed
import com.melanoxy.noteelus.feature.editor.menu.ProvideNoteeContextMenus
import com.melanoxy.noteelus.app.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_table_clear
import com.melanoxy.noteelus.core.resources.composition_table_fill_down
import com.melanoxy.noteelus.core.resources.composition_table_row
import com.melanoxy.noteelus.core.resources.composition_table_row_delete
import com.melanoxy.noteelus.core.resources.menu_text_copy
import com.melanoxy.noteelus.core.resources.menu_text_cut
import com.melanoxy.noteelus.core.resources.menu_text_paste
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

// A rectangle of a table's cells selected in the pane, copied, pasted, filled down and cleared
class TableSelectionTest {

    private val app = EditorTestApp()
    private var opened = 0

    // The tests never touch the system's clipboard, which the person and the other apps share
    private val clipboard = object : ClipboardManager {
        @Volatile
        var text: String? = null

        override fun getText(): AnnotatedString? = text?.let { AnnotatedString(it) }
        override fun setText(annotatedString: AnnotatedString) {
            text = annotatedString.text
        }
    }

    private val scene = TestScene {
        CompositionLocalProvider(LocalClipboardManager provides clipboard) {
            ProvideNoteeContextMenus {
                NoteeTheme {
                    CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
                }
            }
        }
    }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
    }

    private val note = "| Quoi | Prix | Double |\n|---|---|---|\n| Musée | 12 | =prix * 2 |\n| Café | 3 |  |\n| Thé | 1 | 0 |"

    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("Folder ${opened++}", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        app.waitUntil("the table is drawn") { scene.texts.any { it.first == "Musée" } }
    }

    private fun cell(shown: String) = scene.texts.first { it.first == shown }.second

    private val field get() = scene.textFields.singleOrNull()?.first

    private suspend fun waitForField(text: String) {
        app.waitUntil("the cell with the focus shows '$text', it shows '$field'") { field == text }
    }

    // After a write of the selection, the anchor's field goes, then comes back with the note's text
    private suspend fun waitForTheFieldToComeBack(text: String) {
        app.settle()
        app.waitUntil("the anchor's field is back with '$text', the focus shows '${scene.focusedFieldText}'") { scene.focusedFieldText == text }
    }

    // The menu fades out with the scene's clock, which only moves when a check moves it
    private suspend fun waitForTheMenuToGo() {
        app.waitUntil("the menu is gone") {
            scene.clockMillis += 100
            scene.popupCount == 0
        }
    }

    private fun isText(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
    }

    private suspend fun selectByDrag(from: String, to: Offset) {
        val start = cell(from).center
        scene.drag(start, to)
        waitForField(from)
        app.settle()
    }

    @Test
    fun aDragSelectsARectangleThatCopiesItsShownValues() = runBlocking {
        openNote(note)
        // The third column of the second row is empty: aim at its line under « 24 »
        val empty = Offset(cell("24").center.x, cell("Café").center.y)
        selectByDrag("Musée", empty)
        scene.pressKey(Key.C, withCommandKey = true)
        app.waitUntil("the cells are copied, the clipboard holds '${clipboard.text}'") { clipboard.text != null }
        assertEquals("Musée\t12\t24\nCafé\t3\t", clipboard.text)
        val tableHtml = app.clipboard.copiedHtml
        assertTrue(tableHtml != null && tableHtml.contains("<table"), "Expected HTML table, got: $tableHtml")
        assertTrue(tableHtml.contains("Musée") && tableHtml.contains("Café") && tableHtml.contains("24"), "Expected cell values in HTML: $tableHtml")
        assertEquals(note, app.editorText, "a copy writes nothing")
    }

    @Test
    fun shiftAndAClickSelectFromTheCellWithTheFocus() = runBlocking {
        openNote(note)
        scene.clickAt(cell("Musée").center.x, cell("Musée").center.y)
        waitForField("Musée")
        scene.shiftClickAt(cell("3").center.x, cell("3").center.y)
        app.settle()
        scene.pressKey(Key.C, withCommandKey = true)
        app.waitUntil("the cells are copied, the clipboard holds '${clipboard.text}'") { clipboard.text != null }
        assertEquals("Musée\t12\nCafé\t3", clipboard.text)
    }

    @Test
    fun theSelectionIsDrawnAsOneTintedRectangleAndEscEndsIt() = runBlocking {
        openNote(note)
        val inside = cell("3").let { Offset(it.left - 4, it.top - 2) }
        val before = scene.colorAt(inside.x.toInt(), inside.y.toInt())
        selectByDrag("Musée", cell("3").center)
        val selected = scene.colorAt(inside.x.toInt(), inside.y.toInt())
        assertNotEquals(before, selected, "the cell inside the selection is tinted")
        scene.pressKey(Key.Escape)
        app.waitUntil("Esc ends the selection") { scene.colorAt(inside.x.toInt(), inside.y.toInt()) == before }
        assertEquals("Musée", field, "the anchor keeps the focus")
    }

    @Test
    fun aPasteOfCellsWritesThemFromTheCellAndAddsRowsInOneUndoStep() = runBlocking {
        val table = "Table: t\n| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| **Total** | =sum(t.prix) |"
        val (folder, notes) = app.folder("Folder ${opened++}", "Note" to table)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(table)
        app.waitUntil("the table is drawn") { scene.texts.any { it.first == "Musée" } }
        scene.clickAt(cell("Musée").center.x, cell("Musée").center.y)
        waitForField("Musée")
        clipboard.text = "Gare\t4\r\n\"Bus | 2\"\t2\r\nTram\t1\t9\r\n"
        scene.pressKey(Key.V, withCommandKey = true)
        val pasted = "Table: t\n| Quoi | Prix |\n|---|---|\n| Gare | 4 |\n| Bus \\| 2 | 2 |\n| Tram | 1 |\n| **Total** | =sum(t.prix) |"
        app.waitForEditorText(pasted)
        // The anchor's field comes back with the note's text, not with what it held before
        waitForTheFieldToComeBack("Gare")
        scene.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(table)
    }

    @Test
    fun shiftAndArrowsGrowTheSelectionThatFillsDownAndClearsInOneStepEach() = runBlocking {
        openNote(note)
        scene.clickAt(cell("24").center.x, cell("24").center.y)
        waitForField("=prix * 2")
        scene.pressKey(Key.DirectionDown, withShift = true)
        scene.pressKey(Key.DirectionDown, withShift = true)
        scene.pressKey(Key.D, withCommandKey = true)
        val filled = "| Quoi | Prix | Double |\n|---|---|---|\n| Musée | 12 | =prix * 2 |\n| Café | 3 | =prix * 2 |\n| Thé | 1 | =prix * 2 |"
        app.waitForEditorText(filled)
        waitForTheFieldToComeBack("=prix * 2")
        // The selection is still there: Shift+Left grows it, then Backspace empties it all
        scene.pressKey(Key.DirectionLeft, withShift = true)
        scene.pressKey(Key.Backspace)
        val cleared = "| Quoi | Prix | Double |\n|---|---|---|\n| Musée |  |  |\n| Café |  |  |\n| Thé |  |  |"
        app.waitForEditorText(cleared)
        waitForTheFieldToComeBack("")
        scene.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(filled)
        waitForField("=prix * 2")
        // The field that comes back after an undo never writes its old text again
        app.settle()
        assertEquals(filled, app.editorText)
        scene.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(note)
        app.settle()
        assertEquals(note, app.editorText)
    }

    // The menu of a finger's long press inside the selection is the whole selection's
    @Test
    fun aLongPressInsideTheSelectionKeepsItForItsMenu() = runBlocking {
        openNote(note)
        selectByDrag("Musée", cell("3").center)
        scene.touch(listOf(cell("12").center), isLongPress = true)
        val fillDown = getString(Res.string.composition_table_fill_down)
        app.waitUntil("the selection's menu is open") { scene.popupTexts.any { it.first == fillDown } }
        scene.clickOn(isText(fillDown))
        app.waitForEditorText("| Quoi | Prix | Double |\n|---|---|---|\n| Musée | 12 | =prix * 2 |\n| Musée | 12 |  |\n| Thé | 1 | 0 |")
    }

    // A finger's selection has no field to lose the focus: a paragraph that takes it still ends it
    @Test
    fun aParagraphThatTakesTheFocusEndsAFingersSelection() = runBlocking {
        openNote("Un paragraphe.\n\n$note")
        val inside = cell("3").let { Offset(it.left - 4, it.top - 2) }
        val before = scene.colorAt(inside.x.toInt(), inside.y.toInt())
        scene.touch(listOf(cell("3").center), isLongPress = true)
        val copy = getString(Res.string.menu_text_copy)
        app.waitUntil("the selection's menu is open") { scene.popupTexts.any { it.first == copy } }
        scene.clickOn(isText(copy))
        assertEquals("3", clipboard.text)
        // The menu fades out from its next frame with the clock, which stands still unless moved.
        // Then the grid takes the focus back from it
        app.settle()
        scene.clockMillis += 5_000
        app.waitUntil("the menu is gone") { scene.popupTexts.isEmpty() }
        app.settle()
        assertNotEquals(before, scene.colorAt(inside.x.toInt(), inside.y.toInt()), "the cell is still selected")
        val paragraph = scene.texts.first { it.first.startsWith("Un paragraphe") }.second
        scene.clickAt(paragraph.center.x, paragraph.center.y)
        app.waitUntil("a tap on the paragraph ends the selection") { scene.colorAt(inside.x.toInt(), inside.y.toInt()) == before }
    }

    @Test
    fun shiftAndLeftInsideTheTextSelectsText() = runBlocking {
        openNote(note)
        scene.clickAt(cell("Musée").center.x, cell("Musée").center.y)
        waitForField("Musée")
        scene.pressKey(Key.DirectionLeft, withShift = true)
        app.settle()
        assertEquals(1, scene.focusedFieldSelection?.length, "Shift+Left selects the last letter")
        scene.pressKey(Key.Backspace)
        waitForField("Musé")
    }

    @Test
    fun cutCopiesThenEmpties() = runBlocking {
        openNote(note)
        selectByDrag("Musée", cell("3").center)
        scene.pressKey(Key.X, withCommandKey = true)
        app.waitForEditorText("| Quoi | Prix | Double |\n|---|---|---|\n|  |  | =prix * 2 |\n|  |  |  |\n| Thé | 1 | 0 |")
        assertEquals("Musée\t12\nCafé\t3", clipboard.text)
    }

    @Test
    fun theMenuOfASelectionOffersItsActionsAboveTheRowsOnce() = runBlocking {
        openNote(note)
        selectByDrag("Musée", cell("3").center)
        val copy = getString(Res.string.menu_text_copy)
        val cut = getString(Res.string.menu_text_cut)
        val paste = getString(Res.string.menu_text_paste)
        val fillDown = getString(Res.string.composition_table_fill_down)
        val clear = getString(Res.string.composition_table_clear)
        // The row's entries are in its « Ligne » sub-menu, after the selection's
        val row = getString(Res.string.composition_table_row)
        clipboard.text = "z"
        // On the anchor, whose field would offer its own Coller too
        val anchor = scene.textFields.first { it.first == "Musée" }.second
        scene.rightClickAt(anchor.x, anchor.y)
        app.waitUntil("the selection's menu is open") { scene.popupTexts.any { it.first == fillDown } }
        val labels = scene.popupTexts.map { it.first }
        assertEquals(listOf(copy, cut, paste, fillDown, clear, row), labels.filter { it in setOf(copy, cut, paste, fillDown, clear, row) })
        assertEquals(1, labels.count { it == paste }, "one Coller: $labels")
        assertTrue(labels.indexOf(clear) < labels.indexOf(row))
        scene.clickOn(isText(fillDown))
        app.waitForEditorText("| Quoi | Prix | Double |\n|---|---|---|\n| Musée | 12 | =prix * 2 |\n| Musée | 12 |  |\n| Thé | 1 | 0 |")
    }

    @Test
    fun typingAndTabStillMoveBetweenCells() = runBlocking {
        openNote(note)
        scene.clickAt(cell("12").center.x, cell("12").center.y)
        waitForField("12")
        scene.typeText("5")
        app.waitUntil("5 is written") { app.editorText.contains("| 125 |") }
        scene.pressKey(Key.Tab)
        waitForField("=prix * 2")
        scene.pressKey(Key.Enter)
        waitForField("")
    }

    // Shift and a click on the cell with the focus is a selection of one cell: Backspace there is its
    // text's, and takes one letter, never the whole cell
    @Test
    fun backspaceInAOneCellSelectionTakesOneLetter() = runBlocking {
        openNote(note)
        val musee = cell("Musée").center
        scene.clickAt(musee.x, musee.y)
        waitForField("Musée")
        scene.shiftClickAt(musee.x, musee.y)
        app.settle()
        scene.pressKey(Key.Backspace)
        waitForField("Musé")
        app.waitUntil("one letter is gone from the note") { app.editorText.contains("| Musé |") }
    }

    // Plain text, with no tab or line end, pastes into the cell's text and never replaces it
    @Test
    fun aPlainPasteGoesIntoTheCellsText() = runBlocking {
        openNote(note)
        scene.clickAt(cell("Musée").center.x, cell("Musée").center.y)
        waitForField("Musée")
        clipboard.text = "x"
        scene.pressKey(Key.V, withCommandKey = true)
        app.settle()
        assertTrue(app.editorText.contains("Musée"), "the cell keeps its text: ${app.editorText}")
    }

    // What was typed in the cell and the paste of cells over it are two steps of Annuler, even when
    // the paste changes one character only, as a key would
    @Test
    fun anUndoAfterAPasteGivesBackWhatWasTyped() = runBlocking {
        openNote(note)
        scene.clickAt(cell("12").center.x, cell("12").center.y)
        waitForField("12")
        scene.typeText("5")
        val typed = note.replace("| 12 |", "| 125 |")
        app.waitForEditorText(typed)
        // The pane reads the note again before a paste can find its table as it is
        app.waitUntil("the pane shows the typed text") { scene.texts.any { it.first == "250" } }
        clipboard.text = "126\n"
        scene.pressKey(Key.V, withCommandKey = true)
        app.waitForEditorText(note.replace("| 12 |", "| 126 |"))
        waitForTheFieldToComeBack("126")
        scene.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(typed)
    }

    // After the menu's action, the selection still ends on a click elsewhere
    @Test
    fun aClickOnAParagraphEndsTheSelectionAfterItsMenu() = runBlocking {
        openNote("Un paragraphe.\n\n$note")
        val inside = cell("3").let { Offset(it.left - 4, it.top - 2) }
        val before = scene.colorAt(inside.x.toInt(), inside.y.toInt())
        selectByDrag("Musée", cell("3").center)
        val anchor = scene.textFields.first { it.first == "Musée" }.second
        scene.rightClickAt(anchor.x, anchor.y)
        val fillDown = getString(Res.string.composition_table_fill_down)
        app.waitUntil("the selection's menu is open") { scene.popupTexts.any { it.first == fillDown } }
        scene.clickOn(isText(fillDown))
        app.waitUntil("the cells are filled") { app.editorText.contains("| Musée | 12 |  |") }
        app.settle()
        scene.clockMillis += 5_000
        app.waitUntil("the menu is gone") { scene.popupTexts.isEmpty() }
        app.settle()
        val paragraph = scene.texts.first { it.first.startsWith("Un paragraphe") }.second
        scene.clickAt(paragraph.center.x, paragraph.center.y)
        app.waitUntil("a click on the paragraph ends the selection") { scene.colorAt(inside.x.toInt(), inside.y.toInt()) == before }
    }

    // A real sequence, where each step must read the table the one before left: a key typed in a
    // cell, « Ligne » > « Supprimer la ligne » on another row, two cells cleared from the selection's
    // menu, then two undos. The functions the menus hold on to once read the table of their first
    // drawing, and the writer refused what they wrote
    @Test
    fun aKeyThenARowDeletedThenTwoCellsClearedThenTwoUndos() = runBlocking {
        openNote(note)
        scene.clickAt(cell("Musée").center.x, cell("Musée").center.y)
        waitForField("Musée")
        scene.typeText("s")
        val typed = note.replace("| Musée |", "| Musées |")
        app.waitForEditorText(typed)
        waitForField("Musées")

        val row = getString(Res.string.composition_table_row)
        val rowDelete = getString(Res.string.composition_table_row_delete)
        scene.rightClickAt(cell("Café").center.x, cell("Café").center.y)
        app.waitUntil("the cell's menu is open") { scene.popupTexts.any { it.first == row } }
        scene.clickOn(isText(row))
        app.waitUntil("the row's entries are open") { scene.popupTexts.any { it.first == rowDelete } }
        scene.clickOn(isText(rowDelete))
        val deleted = "| Quoi | Prix | Double |\n|---|---|---|\n| Musées | 12 | =prix * 2 |\n| Thé | 1 | 0 |"
        app.waitForEditorText(deleted)
        waitForTheMenuToGo()

        selectByDrag("Thé", cell("1").center)
        val clear = getString(Res.string.composition_table_clear)
        val anchor = scene.textFields.first { it.first == "Thé" }.second
        scene.rightClickAt(anchor.x, anchor.y)
        app.waitUntil("the selection's menu is open") { scene.popupTexts.any { it.first == clear } }
        scene.clickOn(isText(clear))
        val cleared = "| Quoi | Prix | Double |\n|---|---|---|\n| Musées | 12 | =prix * 2 |\n|  |  | 0 |"
        app.waitForEditorText(cleared)
        waitForTheMenuToGo()

        // Annuler from a cell with the focus
        scene.clickAt(cell("Musées").center.x, cell("Musées").center.y)
        app.waitUntil("the cell has the focus, the focus shows '${scene.focusedFieldText}'") { scene.focusedFieldText == "Musées" }
        scene.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(deleted)
        scene.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(typed)
        app.settle()
        assertEquals(typed, app.editorText)
    }
}
