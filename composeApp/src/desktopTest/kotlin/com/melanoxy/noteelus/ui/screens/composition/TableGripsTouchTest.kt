package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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
import noteelus.composeapp.generated.resources.composition_table_column_grip
import noteelus.composeapp.generated.resources.composition_table_row_grip
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

// A table's grips on a phone: each is 44 dp long along its border, the length a finger needs, and
// still lies beside the cells' text, never over it. A row at the table's edge is cut by the table
class TableGripsTouchTest {

    private val app = EditorTestApp()

    private val scene = TestScene(width = 400) {
        CompositionLocalProvider(LocalUriHandler provides object : UriHandler {
            override fun openUri(uri: String) {}
        }, LocalPaneIsTouch provides true) {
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
    private val table = "| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |"

    private fun described(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
    }

    private fun grips(label: String): List<Rect> = scene.allBoundsOf(described(label))

    @Test
    fun theGripsOfTheFocusedCellAreAsLongAsAFinger() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to table)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(table)
        app.waitUntil("the table is drawn") { scene.texts.any { it.first == "Café" } }
        val cell = scene.texts.first { it.first == "Musée" }.second
        scene.touch(listOf(Offset(cell.center.x, cell.center.y), Offset(cell.center.x, cell.center.y)))
        app.waitUntil("the grips show, they are ${grips(rowGrip).size} and ${grips(columnGrip).size}") {
            scene.clockMillis += 100
            grips(rowGrip).size == 1 && grips(columnGrip).size == 1 && (grips(rowGrip) + grips(columnGrip)).none { it.isEmpty }
        }
        val row = grips(rowGrip).single()
        val column = grips(columnGrip).single()
        assertTrue(row.height >= 43.5f, "the row's grip is 44 high: $row")
        assertTrue(column.width >= 43.5f, "the column's grip is 44 wide: $column")
        assertTrue(row.right <= cell.left, "the row's grip $row does not cover the text at $cell")
    }
}
