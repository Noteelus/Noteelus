package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.ui.components.items.menu.ProvideNoteeContextMenus
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_menu_edit_in_editor
import noteelus.composeapp.generated.resources.composition_table_add_row
import noteelus.composeapp.generated.resources.composition_table_align_center
import noteelus.composeapp.generated.resources.composition_table_align_left
import noteelus.composeapp.generated.resources.composition_table_align_right
import noteelus.composeapp.generated.resources.composition_table_column_align
import noteelus.composeapp.generated.resources.composition_table_column
import noteelus.composeapp.generated.resources.composition_table_column_delete
import noteelus.composeapp.generated.resources.composition_table_colour
import noteelus.composeapp.generated.resources.composition_table_column_insert_left
import noteelus.composeapp.generated.resources.composition_table_column_insert_right
import noteelus.composeapp.generated.resources.composition_table_column_move_left
import noteelus.composeapp.generated.resources.composition_table_column_move_right
import noteelus.composeapp.generated.resources.composition_table_row
import noteelus.composeapp.generated.resources.composition_table_row_delete
import noteelus.composeapp.generated.resources.composition_table_row_duplicate
import noteelus.composeapp.generated.resources.composition_table_row_insert_above
import noteelus.composeapp.generated.resources.composition_table_row_insert_below
import noteelus.composeapp.generated.resources.composition_table_row_move_down
import noteelus.composeapp.generated.resources.composition_table_row_move_up
import noteelus.composeapp.generated.resources.composition_warning_formulas_read
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The table's row menu, header menu, « + ligne » control, and editable headers and caption in the rendered pane
class TableMenusTest {

    private val app = EditorTestApp()
    private var opened = 0

    private val platformUriHandler = object : UriHandler {
        override fun openUri(uri: String) {}
    }

    private val scene = TestScene {
        CompositionLocalProvider(LocalUriHandler provides platformUriHandler) {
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

    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("Folder ${opened++}", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        app.waitUntil("the table is rendered") { tables.singleOrNull()?.key?.startsWith("${app.bufferId}:") == true }
        app.waitUntil("the table is drawn") { scene.texts.isNotEmpty() }
    }

    private val tables get() = app.renderedItems.filterIsInstance<CompositionItem.Table>()

    private val field get() = scene.textFields.singleOrNull()?.first

    private suspend fun clickCell(shown: String) {
        app.waitUntil("the cell '$shown' is drawn") { scene.texts.any { it.first == shown } }
        val cell = scene.texts.first { it.first == shown }.second
        scene.clickAt(cell.center.x, cell.center.y)
    }

    // The menu fades out with the scene's clock, which only moves when a check moves it
    private suspend fun waitForTheMenuToGo() {
        app.waitUntil("the menu is gone") {
            scene.clockMillis += 100
            scene.popupCount == 0
        }
    }

    private suspend fun waitForField(text: String) {
        app.waitUntil("the cell with the focus shows '$text', it shows '$field'") { field == text }
    }

    private fun isText(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
    }

    // The labels of the one open menu, top to bottom, without shortcut hints
    private fun TestScene.menuLabels(): List<String> =
        popupTexts.map { it.first }.filterNot { it.startsWith("⌘") || it.startsWith("Ctrl+") }

    private suspend fun openMenuLabels(vararg expected: String): List<String> {
        try {
            app.waitUntil("one menu with ${expected.toList()} is open") {
                scene.popupCount == 1 && scene.menuLabels() == expected.toList()
            }
        } catch (failure: AssertionError) {
            throw AssertionError("${failure.message}; ${scene.popupCount} menu(s) show ${scene.menuLabels()}")
        }
        return expected.toList()
    }

    // Localized string resources
    private val rowInsertAbove = runBlocking { getString(Res.string.composition_table_row_insert_above) }
    private val rowInsertBelow = runBlocking { getString(Res.string.composition_table_row_insert_below) }
    private val rowDuplicate = runBlocking { getString(Res.string.composition_table_row_duplicate) }
    private val rowMoveUp = runBlocking { getString(Res.string.composition_table_row_move_up) }
    private val rowMoveDown = runBlocking { getString(Res.string.composition_table_row_move_down) }
    private val rowDelete = runBlocking { getString(Res.string.composition_table_row_delete) }

    private val colInsertLeft = runBlocking { getString(Res.string.composition_table_column_insert_left) }
    private val colInsertRight = runBlocking { getString(Res.string.composition_table_column_insert_right) }
    private val colMoveLeft = runBlocking { getString(Res.string.composition_table_column_move_left) }
    private val colMoveRight = runBlocking { getString(Res.string.composition_table_column_move_right) }
    private val colAlign = runBlocking { getString(Res.string.composition_table_column_align) }
    private val cellColumn = runBlocking { getString(Res.string.composition_table_column) }
    private val cellRow = runBlocking { getString(Res.string.composition_table_row) }

    // A cell's menu has its own « Couleur », then « Ligne » and « Colonne »: opens what the row can do
    private suspend fun openTheRowEntries() {
        app.waitUntil("the cell's menu is open, it shows ${scene.menuLabels()}") { scene.menuLabels().contains(cellRow) }
        scene.clickOn(isText(cellRow))
        app.waitUntil("the row's entries are open, the menu shows ${scene.menuLabels()}") { scene.menuLabels().contains(rowDelete) }
    }
    private val alignLeft = runBlocking { getString(Res.string.composition_table_align_left) }
    private val alignCenter = runBlocking { getString(Res.string.composition_table_align_center) }
    private val alignRight = runBlocking { getString(Res.string.composition_table_align_right) }
    private val colDelete = runBlocking { getString(Res.string.composition_table_column_delete) }
    private val colColour = runBlocking { getString(Res.string.composition_table_colour) }

    private val addRowText = runBlocking { getString(Res.string.composition_table_add_row) }
    private val editInEditor = runBlocking { getString(Res.string.composition_menu_edit_in_editor) }

    @Test
    fun aRightClickOnACellOpensItsRowMenuAndInsertRowBelowWorksWithUndo() = runBlocking {
        val note = "| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |"
        openNote(note)
        val cell = scene.texts.first { it.first == "Musée" }.second
        scene.rightClickAt(cell.center.x, cell.center.y)
        openMenuLabels(colColour, cellRow, cellColumn)
        openTheRowEntries()

        scene.clickOn(isText(rowInsertBelow))
        val expectedWithEmpty = "| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n|  |  |\n| Café | 3 |"
        app.waitForEditorText(expectedWithEmpty)
        waitForField("")
        waitForTheMenuToGo()

        scene.typeText("x")
        app.waitUntil("x is written in the cell") { app.editorText != expectedWithEmpty }
        val typedNote = app.editorText
        assertEquals("| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n|  x|  |\n| Café | 3 |", typedNote)

        scene.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(expectedWithEmpty)
        scene.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(note)
    }

    // The cell that has the focus is the one the menu acts on: the field must follow the row, not
    // stay where it was with the text of the row that moved away
    private suspend fun actOnTheFocusedCell(cellText: String, entry: String) {
        openNote(twoRows)
        clickCell(cellText)
        waitForField(cellText)
        val at = scene.textFields.first { it.first == cellText }.second
        scene.rightClickAt(at.x, at.y)
        openTheRowEntries()
        scene.clickOn(isText(entry))
    }

    // « Supprimer la ligne » from a cell's menu, with or without the focus in that cell
    private suspend fun deletesTheRow(note: String, cellText: String, expected: String, withFocus: Boolean) {
        openNote(note)
        val at = if (withFocus) {
            clickCell(cellText)
            waitForField(cellText)
            scene.textFields.first { it.first == cellText }.second
        } else {
            app.waitUntil("the cell is drawn") { scene.texts.any { it.first == cellText } }
            scene.texts.first { it.first == cellText }.second.center
        }
        scene.rightClickAt(at.x, at.y)
        openTheRowEntries()
        scene.clickOn(isText(rowDelete))
        app.waitForEditorText(expected)
    }

    // The owner's case: a key typed in a cell, then « Supprimer la ligne » did nothing. The menu's
    // action was written against the table as it was before the key
    @Test
    fun aRowIsDeletedAfterAKeyTypedInOneOfItsCells() = runBlocking {
        openNote(twoRows)
        clickCell("Musée")
        waitForField("Musée")
        scene.typeText("s")
        app.waitForEditorText("| Quoi | Prix |\n|---|---|\n| Musées | 12 |\n| Café | 3 |")
        waitForField("Musées")
        val at = scene.textFields.first { it.first == "Musées" }.second
        scene.rightClickAt(at.x, at.y)
        openTheRowEntries()
        scene.clickOn(isText(rowDelete))
        app.waitForEditorText("| Quoi | Prix |\n|---|---|\n| Café | 3 |")
    }

    @Test
    fun aColumnIsInsertedAndARowAddedAfterAKeyTypedInACell() = runBlocking {
        openNote(twoRows)
        clickCell("Café")
        waitForField("Café")
        scene.typeText("s")
        app.waitForEditorText("| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Cafés | 3 |")
        val header = scene.texts.first { it.first == "Prix" }.second
        scene.rightClickAt(header.center.x, header.center.y)
        app.waitUntil("the column menu is open") { scene.menuLabels().contains(colInsertRight) }
        scene.clickOn(isText(colInsertRight))
        app.waitForEditorText("| Quoi | Prix |  |\n|---|---|---|\n| Musée | 12 |  |\n| Cafés | 3 |  |")
    }

    @Test
    fun aRowIsDeletedFromACellWithoutTheFocus() = runBlocking {
        deletesTheRow(twoRows, "Café", "| Quoi | Prix |\n|---|---|\n| Musée | 12 |", withFocus = false)
    }

    @Test
    fun theLastRowIsDeletedFromItsFocusedCell() = runBlocking {
        deletesTheRow(twoRows, "Café", "| Quoi | Prix |\n|---|---|\n| Musée | 12 |", withFocus = true)
    }

    @Test
    fun theFirstRowIsDeletedFromACellWithoutTheFocus() = runBlocking {
        deletesTheRow(twoRows, "Musée", "| Quoi | Prix |\n|---|---|\n| Café | 3 |", withFocus = false)
    }

    @Test
    fun aRowIsDeletedInATableWithACaptionAFooterAndTextAround() = runBlocking {
        val before = "# Titre\n\nTable: Dépenses\n\n| Quoi | Prix |\n|---|---:|\n| Musée | 12 |\n| Café | 3 |\n| **Total** | =sum(prix) |\n\nSuite.\n"
        val after = "# Titre\n\nTable: Dépenses\n\n| Quoi | Prix |\n|---|---:|\n| Café | 3 |\n| **Total** | =sum(prix) |\n\nSuite.\n"
        deletesTheRow(before, "Musée", after, withFocus = false)
    }

    @Test
    fun theOnlyRowIsDeleted() = runBlocking {
        deletesTheRow("| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n", "Musée", "| Quoi | Prix |\n|---|---|\n", withFocus = false)
    }

    // A column is also reached from any of its cells: the cell's menu has « Colonne », with what the
    // header's menu has. The owner found a column hard to delete when only the header could do it
    @Test
    fun aCellsMenuDeletesItsColumnThroughTheColumnSubMenu() = runBlocking {
        openNote(twoRows)
        val cell = scene.texts.first { it.first == "12" }.second
        scene.rightClickAt(cell.center.x, cell.center.y)
        app.waitUntil("the cell's menu is open") { scene.menuLabels().contains(cellColumn) }
        scene.clickOn(isText(cellColumn))
        app.waitUntil("the column's entries are open") { scene.menuLabels().contains(colDelete) }
        scene.clickOn(isText(colDelete))
        app.waitForEditorText("| Quoi |\n|---|\n| Musée |\n| Café |")
        app.ui { app.noteRepository.noteEditorSession.undo(app.bufferId) }
        app.waitForEditorText(twoRows)
    }

    @Test
    fun insertAboveTheFocusedCellGivesTheFocusToTheNewRow() = runBlocking {
        actOnTheFocusedCell("Musée", rowInsertAbove)
        val inserted = "| Quoi | Prix |\n|---|---|\n|  |  |\n| Musée | 12 |\n| Café | 3 |"
        app.waitForEditorText(inserted)
        waitForTheMenuToGo()
        waitForField("")
        scene.typeText("x")
        app.waitUntil("x is written in the new row, the note is ${app.editorText}") { app.editorText != inserted }
        assertEquals("| Quoi | Prix |\n|---|---|\n|  x|  |\n| Musée | 12 |\n| Café | 3 |", app.editorText)
    }

    @Test
    fun deletingTheFocusedRowLeavesNoFieldOnAnotherRow() = runBlocking {
        actOnTheFocusedCell("Musée", rowDelete)
        app.waitForEditorText("| Quoi | Prix |\n|---|---|\n| Café | 3 |")
        waitForTheMenuToGo()
        app.settle()
        assertTrue(scene.textFields.none { it.first == "Musée" }, "no field still shows the deleted row: ${scene.textFields.map { it.first }}")
    }

    private val twoRows = "| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |"

    private suspend fun clickDisabledEntryOfRowMenu(cellText: String, entry: String) {
        openNote(twoRows)
        val cell = scene.texts.first { it.first == cellText }.second
        scene.rightClickAt(cell.center.x, cell.center.y)
        openMenuLabels(colColour, cellRow, cellColumn)
        openTheRowEntries()
        scene.clickOn(isText(entry))
        app.settle()
        assertEquals(twoRows, app.editorText)
    }

    @Test
    fun theFirstRowCannotMoveUp() = runBlocking { clickDisabledEntryOfRowMenu("Musée", rowMoveUp) }

    @Test
    fun theLastRowCannotMoveDown() = runBlocking { clickDisabledEntryOfRowMenu("Café", rowMoveDown) }

    @Test
    fun aRightClickOnAHeaderOpensItsColumnMenuWithAnAlignSubMenu() = runBlocking {
        val note = "| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |"
        openNote(note)
        val headerPrix = scene.texts.first { it.first == "Prix" }.second
        scene.rightClickAt(headerPrix.center.x, headerPrix.center.y)
        openMenuLabels(colInsertLeft, colInsertRight, colMoveLeft, colMoveRight, colAlign, colColour, colDelete)

        // Align opens its three entries
        scene.clickOn(isText(colAlign))
        app.waitUntil("align sub-menu is open") {
            scene.menuLabels().containsAll(listOf(alignLeft, alignCenter, alignRight))
        }
        scene.clickOn(isText(alignRight))
        app.waitForEditorText("| Quoi | Prix |\n|---|---:|\n| Musée | 12 |\n| Café | 3 |")
    }

    @Test
    fun deleteColumnIsDisabledOnATableOfOneColumn() = runBlocking {
        val note = "| Seul |\n|---|\n| 1 |"
        openNote(note)
        val header = scene.texts.first { it.first == "Seul" }.second
        scene.rightClickAt(header.center.x, header.center.y)
        openMenuLabels(colInsertLeft, colInsertRight, colMoveLeft, colMoveRight, colAlign, colColour, colDelete)
        scene.clickOn(isText(colDelete))
        app.settle()
        assertEquals(note, app.editorText)
    }

    @Test
    fun insertColumnRightGivesTheFocusToTheNewHeader() = runBlocking {
        val note = "| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |"
        openNote(note)
        val prixHeader = scene.texts.first { it.first == "Prix" }.second
        scene.rightClickAt(prixHeader.center.x, prixHeader.center.y)
        openMenuLabels(colInsertLeft, colInsertRight, colMoveLeft, colMoveRight, colAlign, colColour, colDelete)
        scene.clickOn(isText(colInsertRight))
        app.waitForEditorText("| Quoi | Prix |  |\n|---|---|---|\n| Musée | 12 |  |\n| Café | 3 |  |")
        waitForField("")
        waitForTheMenuToGo()
        scene.typeText("Coût")
        app.waitUntil("Coût is written into the new header, the note is ${app.editorText}") { app.editorText.startsWith("| Quoi | Prix |  Coût|") || app.editorText.startsWith("| Quoi | Prix | Coût |") }
    }

    @Test
    fun addRowAddsRowBeforeFooterAndIsNotDrawnInNewerVersion() = runBlocking {
        val note = "Table: t\n| qté | prix |\n|---|---|\n| 2 | 3 |\n| Total | =sum(t.prix) |"
        openNote(note)
        app.waitUntil("the add row control is drawn") { scene.texts.any { it.first == addRowText } }
        val addRow = scene.texts.first { it.first == addRowText }.second
        // The control shows, and answers, while the pointer is on its table
        scene.hoverAt(addRow.center.x, addRow.center.y)
        repeat(20) { scene.renderFrame() }
        scene.clickAt(addRow.center.x, addRow.center.y)

        app.waitForEditorText("Table: t\n| qté | prix |\n|---|---|\n| 2 | 3 |\n|  |  |\n| Total | =sum(t.prix) |")
        waitForField("")

        // In a note of a newer version, add row is not drawn and cell right-click opens item menu
        val newVersionNote = "::notee{v=99}\n| a |\n|---|\n| 1 |"
        openNote(newVersionNote)
        app.waitUntil("cell 1 is drawn") { scene.texts.any { it.first == "1" } }
        assertTrue(scene.texts.none { it.first == addRowText }, "add row is not drawn in newer version")

        val cell = scene.texts.first { it.first == "1" }.second
        scene.rightClickAt(cell.center.x, cell.center.y)
        openMenuLabels(editInEditor)
        Unit
    }

    @Test
    fun headersAndCaptionAreEditableCellsWithKeyboardNavigation() = runBlocking {
        val note = "| Quoi | Prix |\n|---|---|\n| Musée | 12 |"
        openNote(note)
        clickCell("Quoi")
        waitForField("Quoi")
        scene.typeText("s")
        app.waitForEditorText("| Quois | Prix |\n|---|---|\n| Musée | 12 |")
        waitForField("Quois")

        // Tab moves to next header
        scene.pressKey(Key.Tab)
        waitForField("Prix")

        // Tab on last header moves to first body cell
        scene.pressKey(Key.Tab)
        waitForField("Musée")

        // Shift+Tab moves back to last header
        scene.pressKey(Key.Tab, withShift = true)
        waitForField("Prix")

        // Enter in a header goes to the cell under it
        scene.pressKey(Key.Enter)
        waitForField("12")

        // Caption editing and Enter navigation to header
        val captionNote = "Table: courses\n| a |\n|---|\n| 1 |"
        openNote(captionNote)
        clickCell("courses")
        waitForField("courses")
        scene.pressKey(Key.Enter)
        waitForField("a")
    }

    @Test
    fun renamingHeaderShowsFormulasReadWarningAndRestoringRemovesIt() = runBlocking {
        val note = "Table: t\n| qté | prix | total |\n|---|---|---|\n| 2 | 3 | =qté * prix |\n| 1 | 4 | =qté * prix |"
        openNote(note)
        clickCell("prix")
        waitForField("prix")
        scene.typeText("x")
        waitForField("prixx")

        val warningPrix = runBlocking {
            getPluralString(Res.plurals.composition_warning_formulas_read, 2, 2, "prix")
        }
        app.waitUntil("warning shows for prix") { scene.texts.any { it.first == warningPrix } }

        // Backspace restores name and removes warning
        scene.pressKey(Key.Backspace)
        waitForField("prix")
        app.waitUntil("warning disappears") { scene.texts.none { it.first == warningPrix } }

        // Renaming qté also shows warning with count 2
        clickCell("qté")
        waitForField("qté")
        scene.typeText("x")
        waitForField("qtéx")
        val warningQte = runBlocking {
            getPluralString(Res.plurals.composition_warning_formulas_read, 2, 2, "qté")
        }
        app.waitUntil("warning shows for qté") { scene.texts.any { it.first == warningQte } }

        // The formulas of the note are never changed
        assertTrue(app.editorText.contains("=qté * prix"))
    }

    @Test
    fun aTableWithoutATableLineWarnsWhenItsOwnFormulasLoseAColumn() = runBlocking {
        openNote("| qté | prix | total |\n|---|---|---|\n| 2 | 3 | =qté * prix |")
        clickCell("prix")
        waitForField("prix")
        val before = scene.textFields.single().second
        scene.typeText("x")
        waitForField("prixx")
        val warning = getPluralString(Res.plurals.composition_warning_formulas_read, 1, 1, "prix")
        app.waitUntil("the warning shows for prix") { scene.texts.any { it.first == warning } }
        // The warning comes under the cells: the cell being typed in stays where it was
        assertEquals(before.y, scene.textFields.single().second.y)
    }

    @Test
    fun tableOutsidePaneMenusDrawsWithoutAddRowControlOrWrapper() = runBlocking {
        val note = "| Quoi | Prix |\n|---|---|\n| Musée | 12 |"
        openNote(note)
        val tableItem = tables.single()

        val bareScene = TestScene {
            NoteeTheme {
                NoteeCompositionItem(item = tableItem)
            }
        }
        try {
            bareScene.renderFrame()
            assertTrue(bareScene.texts.none { it.first == addRowText })
            assertEquals(listOf("Quoi", "Prix", "Musée", "12"), bareScene.texts.map { it.first })
        } finally {
            bareScene.close()
        }
    }
}
