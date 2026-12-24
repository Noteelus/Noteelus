package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.ui.components.items.menu.ProvideNoteeContextMenus
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_menu_move_up
import com.melanoxy.noteelus.core.resources.composition_table_row
import com.melanoxy.noteelus.core.resources.composition_table_row_insert_below
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import androidx.compose.ui.input.key.Key
import kotlin.test.assertEquals
import kotlin.test.assertSame

// The owner's day in one go: the editor typed in above a table while a cell of that table has the
// focus in the pane, then the cell typed in, a row's menu, a block moved above, a paragraph below
// typed in, and Annuler for each. Every write must land where it is meant, at each step: the
// note's exact text is checked after each one
class PaneTypingSequenceTest {

    private val app = EditorTestApp()

    private val scene = TestScene {
        ProvideNoteeContextMenus {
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

    private val note = listOf(
        "# Titre",
        "",
        "Un paragraphe au-dessus.",
        "",
        "| Quoi | Prix |",
        "|---|---|",
        "| Musée | 12 |",
        "| Café | 3 |",
        "",
        "- [ ] pain",
        "- [ ] lait",
        "",
        "Un paragraphe en dessous.",
    ).joinToString("\n")

    private val cellRow = runBlocking { getString(Res.string.composition_table_row) }
    private val rowInsertBelow = runBlocking { getString(Res.string.composition_table_row_insert_below) }
    private val up = runBlocking { getString(Res.string.composition_menu_move_up) }

    private fun isText(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
    }

    private fun TestScene.menuLabels(): List<String> = popupTexts.map { it.first }.filterNot { it.startsWith("⌘") || it.startsWith("Ctrl+") }

    // The pane shows the note as the editor holds it
    private suspend fun paneIsBuilt() = app.waitUntil("the pane is built from '${app.editorText}'") {
        app.compositionViewModel.compositionUiState.builtTextStateFlow.value?.text == app.editorText
    }

    // The editor typed in: what it holds before the first match of after, then text, as a key there
    private suspend fun typeInTheEditorBefore(after: String, text: String) {
        val now = app.editorText
        val at = now.indexOf(after)
        app.type(now.substring(0, at) + text + now.substring(at))
        paneIsBuilt()
        app.settle()
    }

    private suspend fun waitForTheMenuToGo() = app.waitUntil("the menu is gone") {
        scene.clockMillis += 100
        scene.popupCount == 0
    }

    private fun undo() = app.ui { app.noteRepository.noteEditorSession.undo(app.bufferId!!) }

    private fun theTable() = app.renderedItems.filterIsInstance<CompositionItem.Table>().single()

    private fun theList() = app.renderedItems.filterIsInstance<CompositionItem.ItemList>().single()

    private fun paragraph(text: String) = app.renderedItems.filterIsInstance<CompositionItem.Text>().single { it.text.text == text }

    @Test
    fun everyWriteLandsWhereItIsMeantThroughTheEditorTheCellsTheMenusAndAnnuler() = runBlocking {
        // The text the pane was built from is told only while someone reads it, as the editor does
        val reading = launch(Dispatchers.Default) { app.compositionViewModel.compositionUiState.builtTextStateFlow.collect {} }
        val (folder, notes) = app.folder("Folder", "Note" to note)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(note)
        app.waitUntil("the pane is drawn") { scene.texts.any { it.first == "Un paragraphe en dessous." } }
        val steps = mutableListOf(note)
        suspend fun step(expected: String) {
            app.waitForEditorText(expected)
            steps += expected
            paneIsBuilt()
            app.settle()
        }

        // A cell takes the focus, then the editor is typed in above its table
        val musee = scene.texts.first { it.first == "Musée" }.second
        scene.clickAt(musee.center.x, musee.center.y)
        app.waitUntil("the cell has the focus") { scene.textFields.any { it.first == "Musée" } }
        val tableBefore = theTable()
        typeInTheEditorBefore("au-dessus.", "bien ")
        step(note.replace("au-dessus.", "bien au-dessus."))
        assertSame(tableBefore, theTable(), "the pane keeps the table, which has moved")

        // The cell is typed in: its key goes in its cell, where the table now is
        scene.typeText("s")
        step(steps.last().replace("| Musée |", "| Musées |"))

        // The editor again above the table, then a row's menu of that table, below the edit
        typeInTheEditorBefore("bien", "très ")
        step(steps.last().replace("bien au-dessus.", "très bien au-dessus."))
        val field = scene.textFields.first { it.first == "Musées" }.second
        scene.rightClickAt(field.x, field.y)
        app.waitUntil("the cell's menu is open, it shows ${scene.menuLabels()}") { scene.menuLabels().contains(cellRow) }
        scene.clickOn(isText(cellRow))
        app.waitUntil("the row's entries are open, it shows ${scene.menuLabels()}") { scene.menuLabels().contains(rowInsertBelow) }
        scene.clickOn(isText(rowInsertBelow))
        step(steps.last().replace("| Musées | 12 |\n", "| Musées | 12 |\n|  |  |\n"))
        waitForTheMenuToGo()

        // The editor typed in above the list, then the list moved up from its menu, above the table
        typeInTheEditorBefore("Un paragraphe en dessous.", "Encore ")
        step(steps.last().replace("Un paragraphe en dessous.", "Encore Un paragraphe en dessous."))
        val pain = scene.texts.first { it.first == "pain" }.second
        scene.rightClickAt(pain.center.x, pain.center.y)
        app.waitUntil("the list's menu shows Monter, it shows ${scene.menuLabels()}") {
            scene.clockMillis += 100
            scene.popupCount == 1 && scene.menuLabels().contains(up)
        }
        scene.clickOn(isText(up))
        val table = "| Quoi | Prix |\n|---|---|\n| Musées | 12 |\n|  |  |\n| Café | 3 |"
        val list = "- [ ] pain\n- [ ] lait"
        step(steps.last().replace("$table\n\n$list", "$list\n\n$table"))
        waitForTheMenuToGo()

        // The editor typed in above the paragraph under the table, then that paragraph typed in the
        // pane, at its end: the pane has kept it, and it has moved
        val paragraphBefore = paragraph("Encore Un paragraphe en dessous.")
        typeInTheEditorBefore("Titre", "Grand ")
        step(steps.last().replace("# Titre", "# Grand Titre"))
        assertSame(paragraphBefore, paragraph("Encore Un paragraphe en dessous."), "the pane keeps the paragraph, which has moved")
        val below = scene.texts.first { it.first == "Encore Un paragraphe en dessous." }.second
        scene.clickAt(below.right - 1f, below.center.y)
        app.waitUntil("the paragraph has the focus") { scene.textFields.any { it.first == "Encore Un paragraphe en dessous." } }
        scene.typeText("!")
        step(steps.last().replace("Encore Un paragraphe en dessous.", "Encore Un paragraphe en dessous.!"))

        // A paragraph typed above them all in the editor, then Enter at the end of the list's last
        // item, which writes by its own rule, and a box ticked in it: the list has moved three times
        val listBefore = theList()
        typeInTheEditorBefore("# Grand Titre", "Avant\n\n")
        step("Avant\n\n" + steps.last())
        assertSame(listBefore, theList(), "the pane keeps the list, which has moved")
        val lait = scene.texts.first { it.first == "lait" }.second
        scene.clickAt(lait.right - 1f, lait.center.y)
        app.waitUntil("the item has the focus") { scene.textFields.any { it.first == "lait" } }
        scene.pressKey(Key.Enter)
        step(steps.last().replace("- [ ] lait", "- [ ] lait\n- [ ] "))
        // The new item has the focus while the editor is typed in above the list, twice: the second
        // time the pane keeps the list as it was built after the focus came, and Tab indents the item
        // where it is now, by its own rule, with no key typed in it before
        app.waitUntil("the new item has the focus") { scene.focusedFieldText == "" }
        typeInTheEditorBefore("Avant", "Tout ")
        step("Tout " + steps.last())
        val listWithTheFocus = theList()
        typeInTheEditorBefore("Avant", "et ")
        step(steps.last().replace("Tout Avant", "Tout et Avant"))
        assertSame(listWithTheFocus, theList(), "the pane keeps the list, which has moved")
        scene.pressKey(Key.Tab)
        step(steps.last().replace("- [ ] lait\n- [ ] ", "- [ ] lait\n  - [ ] "))
        val box = scene.toggles.first().second
        scene.clickAt(box.x, box.y)
        step(steps.last().replace("- [ ] pain", "- [x] pain"))

        // Annuler takes each step back, in turn, to the note as it was
        steps.dropLast(1).asReversed().forEach { before ->
            undo()
            app.waitForEditorText(before)
        }
        assertEquals(note, app.editorText)
        reading.cancel()
    }
}
