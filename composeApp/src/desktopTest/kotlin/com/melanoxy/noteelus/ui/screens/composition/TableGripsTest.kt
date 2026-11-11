package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable.tableGripIsShown
import com.melanoxy.noteelus.ui.components.items.menu.ProvideNoteeContextMenus
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_table_column_delete
import noteelus.composeapp.generated.resources.composition_table_column_grip
import noteelus.composeapp.generated.resources.composition_table_row_delete
import noteelus.composeapp.generated.resources.composition_table_row_grip
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// The grips on a table's left and top borders, which open a row's or a column's menu with a click
class TableGripsTest {

    private val app = EditorTestApp()
    private var opened = 0

    private val scene = TestScene {
        CompositionLocalProvider(LocalUriHandler provides object : UriHandler {
            override fun openUri(uri: String) {}
        }) {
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

    private val rowGrip = runBlocking { getString(Res.string.composition_table_row_grip) }
    private val columnGrip = runBlocking { getString(Res.string.composition_table_column_grip) }
    private val rowDelete = runBlocking { getString(Res.string.composition_table_row_delete) }
    private val columnDelete = runBlocking { getString(Res.string.composition_table_column_delete) }
    private val twoRows = "| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |"

    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("Folder ${opened++}", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        app.waitUntil("the table is drawn") { scene.texts.any { it.first == "Café" } }
    }

    private fun described(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
    }

    private fun grips(label: String): List<Rect> = scene.allBoundsOf(described(label))

    private fun hoverOn(text: String) {
        val cell = scene.texts.first { it.first == text }.second
        scene.hoverAt(cell.center.x, cell.center.y)
    }

    // The grips fade with the scene's clock, which only moves when a check moves it
    private suspend fun waitForGrips(rows: Int, columns: Int) {
        app.waitUntil("$rows row grip(s) and $columns column grip(s) show, they are ${grips(rowGrip).size} and ${grips(columnGrip).size}") {
            scene.clockMillis += 100
            grips(rowGrip).size == rows && grips(columnGrip).size == columns &&
                (grips(rowGrip) + grips(columnGrip)).none { it.isEmpty }
        }
    }

    private fun menuLabels() = scene.popupTexts.map { it.first }

    private suspend fun clickGripAndChoose(grip: Rect, entry: String) {
        // The pointer comes onto the grip and stays a moment, as a hand does, before it clicks
        scene.hoverAt(grip.center.x, grip.center.y)
        repeat(5) { scene.clockMillis += 100; app.settle() }
        scene.clickAt(grip.center.x, grip.center.y)
        app.waitUntil("the grip's menu is open") {
            scene.clockMillis += 100
            scene.popupCount == 1
        }
        assertTrue(menuLabels().contains(entry), "the menu shows ${menuLabels()}")
        scene.clickOn { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == entry } == true }
    }

    @Test
    fun nothingShowsAtRest() = runBlocking {
        openNote(twoRows)
        app.settle()
        scene.clockMillis += 500
        assertEquals(0, grips(rowGrip).size)
        assertEquals(0, grips(columnGrip).size)
    }

    @Test
    fun theGripOfARowOpensItsMenuAndDeletesTheRow() = runBlocking {
        openNote(twoRows)
        hoverOn("Café")
        waitForGrips(rows = 1, columns = 1)
        val row = grips(rowGrip).single()
        val text = scene.texts.first { it.first == "Café" }.second
        // On the left border, level with its row, and not over the text
        assertTrue(row.right <= text.left, "the grip $row does not cover the text at $text")
        assertTrue(row.center.y in text.top..text.bottom, "the grip $row is level with the row at $text")
        clickGripAndChoose(row, rowDelete)
        app.waitForEditorText("| Quoi | Prix |\n|---|---|\n| Musée | 12 |")
    }

    @Test
    fun theGripOfAColumnOpensItsMenuAndDeletesTheColumn() = runBlocking {
        openNote(twoRows)
        hoverOn("12")
        waitForGrips(rows = 1, columns = 1)
        val column = grips(columnGrip).single()
        val header = scene.texts.first { it.first == "Prix" }.second
        assertTrue(column.bottom <= header.top, "the grip $column does not cover the header text $header")
        clickGripAndChoose(column, columnDelete)
        app.waitForEditorText("| Quoi |\n|---|\n| Musée |\n| Café |")
    }

    // The pointer comes onto the table right where a row's grip shows: the grip appears under it and
    // stays, and a click there opens the row's menu, not the cell under the grip
    @Test
    fun aGripThatAppearsUnderThePointerStaysAndOpensItsMenu() = runBlocking {
        openNote(twoRows)
        hoverOn("Café")
        waitForGrips(rows = 1, columns = 1)
        val row = grips(rowGrip).single()
        scene.hoverAt(790f, 590f)
        app.waitUntil("the grips are gone") {
            scene.clockMillis += 100
            grips(rowGrip).isEmpty() && grips(columnGrip).isEmpty()
        }
        // No time passes: the grip has not faded in yet when the pointer is on it
        scene.hoverAt(row.center.x, row.center.y)
        repeat(5) { app.settle() }
        assertEquals(listOf(row), grips(rowGrip), "the grip stays under the pointer")
        scene.clickAt(row.center.x, row.center.y)
        app.waitUntil("the grip's menu is open") {
            scene.clockMillis += 100
            scene.popupCount == 1 && menuLabels().contains(rowDelete)
        }
    }

    @Test
    fun theGripsDeleteARowAfterAKeyTypedInACell() = runBlocking {
        openNote(twoRows)
        val cell = scene.texts.first { it.first == "Musée" }.second
        scene.clickAt(cell.center.x, cell.center.y)
        app.waitUntil("the cell has the focus") { scene.textFields.singleOrNull()?.first == "Musée" }
        scene.typeText("s")
        app.waitForEditorText("| Quoi | Prix |\n|---|---|\n| Musées | 12 |\n| Café | 3 |")
        hoverOn("Café")
        // The focused row's grip and the pointed row's: the second row's is the one to click
        waitForGrips(rows = 2, columns = 1)
        clickGripAndChoose(grips(rowGrip).maxBy { it.top }, rowDelete)
        app.waitForEditorText("| Quoi | Prix |\n|---|---|\n| Musées | 12 |")
    }

    @Test
    fun theFocusedCellShowsItsGripsWithNoPointerOnTheTable() = runBlocking {
        openNote(twoRows)
        val cell = scene.texts.first { it.first == "Café" }.second
        scene.clickAt(cell.center.x, cell.center.y)
        app.waitUntil("the cell has the focus") { scene.textFields.singleOrNull()?.first == "Café" }
        scene.hoverAt(790f, 590f)
        waitForGrips(rows = 1, columns = 1)
    }

    @Test
    fun aPhoneShowsTheGripsOfTheFocusedCellAloneAndADesktopOfThePointerToo() {
        assertTrue(tableGripIsShown(1, focused = 1, pointed = null, isTouch = true))
        assertFalse(tableGripIsShown(0, focused = 1, pointed = 0, isTouch = true))
        assertTrue(tableGripIsShown(0, focused = 1, pointed = 0, isTouch = false))
        assertFalse(tableGripIsShown(0, focused = null, pointed = null, isTouch = false))
    }
}
