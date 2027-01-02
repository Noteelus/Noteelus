package com.melanoxy.noteelus.app.pane

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import com.melanoxy.noteelus.app.editor.EditorTestApp
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.notee.NOTEE_HEADER_ROW
import com.melanoxy.noteelus.core.notee.NoteeTableAlignment
import com.melanoxy.noteelus.core.notee.tableOf
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.feature.pane.ItemMenuState
import com.melanoxy.noteelus.feature.pane.LocalPaneMenuScope
import com.melanoxy.noteelus.feature.pane.LocalPaneViewport
import com.melanoxy.noteelus.feature.pane.PaneMenuScope
import com.melanoxy.noteelus.feature.pane.PaneViewport
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachedFile
import com.melanoxy.noteelus.feature.pane.items.noteeTable.NoteeTable
import com.melanoxy.noteelus.feature.pane.items.noteeTable.NoteeTableAction
import com.melanoxy.noteelus.feature.pane.items.noteeTable.NoteeTableCellImage
import com.melanoxy.noteelus.feature.pane.items.noteeTable.NoteeTableColumnUiState
import com.melanoxy.noteelus.feature.pane.items.noteeTable.NoteeTableUiState
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.runBlocking
import java.awt.Color as AwtColor
import java.awt.image.BufferedImage
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TableResizeTest {

    private val app = EditorTestApp()

    private val platformUriHandler = object : UriHandler {
        override fun openUri(uri: String) {}
    }

    private val scene = TestScene(width = 900, height = 600) {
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

    private var opened = 0

    private val tables get() = app.renderedItems.filterIsInstance<CompositionItem.Table>()

    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("ResizeFolder ${opened++}", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        app.waitUntil("table is rendered") { tables.singleOrNull()?.key?.startsWith("${app.bufferId}:") == true }
        scene.renderFrame()
    }

    private fun textBounds(text: String) = scene.boundsOf { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
    }

    @Test
    fun dragColumnBorderWidensBeyondMaxCellWidthAndUndoReverts() = runBlocking {
        val note = "| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |"
        openNote(note)
        app.waitUntil("cells drawn") { textBounds("Quoi") != null && textBounds("Prix") != null }

        val quoi = assertNotNull(textBounds("Quoi"))
        val prix = assertNotNull(textBounds("Prix"))
        // Column 0's right border sits halfway between the end of "Quoi" and the start of "Prix" —
        // more reliably, find the exact x via cell midpoints: each cell has 8dp horizontal padding.
        val borderX = prix.left - 8f
        val borderY = quoi.center.y
        val initialPrixLeft = prix.left

        // Drag column 0 right border 260 px right (beyond MaxCellWidth = 240dp)
        scene.drag(borderX, borderY, borderX + 260f, borderY, steps = 12)
        app.waitUntil("width persisted in note") { "{w=" in app.editorText }
        scene.renderFrame()

        val parsed = assertNotNull(tableOf(app.editorText))
        val widthDp = assertNotNull(parsed.columns[0].widthDp)
        assertTrue(widthDp > 260, "Expected widened column > 260dp, got $widthDp in:\n${app.editorText}")
        assertNull(scene.textFields.singleOrNull(), "Border drag must not open cell editing")

        val movedPrix = assertNotNull(textBounds("Prix"))
        assertTrue(movedPrix.left > initialPrixLeft + 200f, "Prix column should shift right: $initialPrixLeft -> ${movedPrix.left}")

        // Double-click the resized column border to reset to auto
        val newBorderX = movedPrix.left - 8f
        scene.doubleClickAt(newBorderX, movedPrix.center.y)
        app.waitForEditorText(note)

        // Wait until auto width re-applies, then resize again via drag and verify single Undo step
        scene.renderFrame()
        val resetPrix = assertNotNull(textBounds("Prix"))
        val resetBorderX = resetPrix.left - 8f
        scene.drag(resetBorderX, resetPrix.center.y, resetBorderX + 120f, resetPrix.center.y, steps = 8)
        app.waitUntil("second width persisted") { "{w=" in app.editorText }

        val state = tables.single().uiState
        app.ui { state.onUndo() }
        app.waitForEditorText(note)
    }

    @Test
    fun dragHeaderAndBodyRowBordersResizeHeightAndDragBackResetsToAuto() = runBlocking {
        val note = "| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |"
        openNote(note)
        app.waitUntil("cells drawn") { textBounds("Musée") != null && textBounds("Café") != null }

        val musee = assertNotNull(textBounds("Musée"))
        val cafe = assertNotNull(textBounds("Café"))
        // Border between body row 0 ("Musée") and row 1 ("Café") sits at the bottom padding of row 0
        val row0BorderY = (musee.bottom + cafe.top) / 2f
        val row0BorderX = musee.center.x + 20f
        val initialCafeTop = cafe.top

        scene.drag(row0BorderX, row0BorderY, row0BorderX, row0BorderY + 60f, steps = 10)
        app.waitUntil("body row height persisted") { "{h=" in app.editorText }
        scene.renderFrame()

        val parsedBody = assertNotNull(tableOf(app.editorText))
        val h0 = assertNotNull(parsedBody.rows[0].heightDp)
        assertTrue(h0 >= 60, "Expected taller row 0 >= 60dp, got $h0 in:\n${app.editorText}")
        val movedCafe = assertNotNull(textBounds("Café"))
        assertTrue(movedCafe.top > initialCafeTop + 40f, "Row 1 should move down: $initialCafeTop -> ${movedCafe.top}")
        assertNull(scene.textFields.singleOrNull(), "Row border drag must not open cell editing")

        // Drag row 0 border back up past natural content height -> resets to auto (removes {h=...})
        // Body cells are top-aligned with 4dp top padding, so row 0's bottom border sits at movedCafe.top - 4f
        val tallerRow0BorderY = movedCafe.top - 4f
        scene.drag(row0BorderX, tallerRow0BorderY, row0BorderX, tallerRow0BorderY - 120f, steps = 10)
        app.waitForEditorText(note)

        // Resize header row height via menu/action and verify Undo
        val state = tables.single().uiState
        app.ui { state.onAction!!(NoteeTableAction.ResizeRow(NOTEE_HEADER_ROW, 64)) }
        app.waitForEditorText("| Quoi {h=64} | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |")
        app.ui { state.onUndo() }
        app.waitForEditorText(note)
    }

    @Test
    fun menuShowsAutoWidthAndAutoHeightAndResets() = runBlocking {
        val note = "| Quoi {w=220} | Prix |\n|---|---|\n| Musée {h=80} | 12 |"
        openNote(note)
        app.waitUntil("cells drawn") { textBounds("Musée") != null }

        val musee = assertNotNull(textBounds("Musée"))
        scene.rightClickAt(musee.center.x, musee.center.y)
        app.waitUntil("row/column menu open") {
            scene.boundsOf { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Row" || it.text == "Ligne" } == true } != null
        }

        val rowMenu = assertNotNull(
            scene.boundsOf { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Row" || it.text == "Ligne" } == true }
        )
        scene.clickAt(rowMenu.center.x, rowMenu.center.y)
        app.waitUntil("auto height item visible") {
            scene.boundsOf { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Auto height" || it.text == "Hauteur automatique" } == true } != null
        }
        val autoHeight = assertNotNull(
            scene.boundsOf { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Auto height" || it.text == "Hauteur automatique" } == true }
        )
        scene.clickAt(autoHeight.center.x, autoHeight.center.y)
        app.waitForEditorText("| Quoi {w=220} | Prix |\n|---|---|\n| Musée | 12 |")
    }

    @Test
    fun virtualizedTableKeepsOffscreenRowsUnmountedWhileDraggingColumnBorder() {
        val rowCount = 60
        var lastCommitted: NoteeTableAction? = null
        var uiState by mutableStateOf(
            NoteeTableUiState(
                caption = null,
                name = "big",
                columns = listOf(
                    NoteeTableColumnUiState(AnnotatedString("ColA"), NoteeTableAlignment.Left),
                    NoteeTableColumnUiState(AnnotatedString("ColB"), NoteeTableAlignment.Left),
                ),
                rows = List(rowCount) { r ->
                    listOf(AnnotatedString("Item_$r"), AnnotatedString("Value_$r"))
                },
                sources = List(rowCount) { r -> listOf("Item_$r", "Value_$r") },
                headerSources = listOf("ColA", "ColB"),
                onCellChange = { _, _, _, _ -> error("should not edit") },
                onAction = { action -> lastCommitted = action; null },
            )
        )

        TestScene(width = 800, height = 400, isDrawnByTheTestOnlyAtFirst = true) {
            val lazyState = rememberLazyListState()
            val viewport = PaneViewport(lazyState)
            NoteeTheme {
                CompositionLocalProvider(LocalPaneViewport provides viewport) {
                    LazyColumn(state = lazyState) {
                        item(key = "big_tbl") {
                            CompositionLocalProvider(
                                LocalPaneMenuScope provides PaneMenuScope(remember { ItemMenuState() }, depth = 0),
                            ) {
                                NoteeTable(uiState = uiState)
                            }
                        }
                    }
                }
            }
        }.use { virtScene ->
            repeat(4) { virtScene.clockMillis += 16; virtScene.renderFrame() }

            // Off-screen row 55 must NOT be mounted
            val offscreenBefore = virtScene.boundsOf { n ->
                n.config.getOrNull(SemanticsProperties.Text)?.any { "Item_55" in it.text } == true
            }
            assertNull(offscreenBefore, "Row 55 must stay unmounted before resize")

            val colA = assertNotNull(virtScene.boundsOf { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "ColA" } == true })
            val colB = assertNotNull(virtScene.boundsOf { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "ColB" } == true })
            val borderX = colB.left - 8f
            val borderY = colA.center.y

            virtScene.drag(borderX, borderY, borderX + 180f, borderY, steps = 10)
            repeat(4) { virtScene.clockMillis += 16; virtScene.renderFrame() }

            val committed = assertNotNull(lastCommitted) as NoteeTableAction.ResizeColumn
            assertEquals(0, committed.column)
            assertTrue((committed.widthDp ?: 0) > 180, "Expected widened column > 180dp, got ${committed.widthDp}")

            val offscreenAfter = virtScene.boundsOf { n ->
                n.config.getOrNull(SemanticsProperties.Text)?.any { "Item_55" in it.text } == true
            }
            assertNull(offscreenAfter, "Row 55 must stay unmounted after live column resize")
        }
    }

    @Test
    fun cellImageAdaptsToAvailableCellSizeWhenResizedLargerAndNarrower() = runBlocking {
        val tempFile = Files.createTempFile("noteelus-table-img-", ".png").toFile()
        try {
            val buffered = BufferedImage(400, 200, BufferedImage.TYPE_INT_ARGB)
            val graphics = buffered.createGraphics()
            graphics.color = AwtColor(40, 120, 210)
            graphics.fillRect(0, 0, 400, 200)
            graphics.dispose()
            ImageIO.write(buffered, "png", tempFile)

            val attached = NoteeAttachedFile(
                alt = "Cover",
                name = tempFile.name,
                path = tempFile.absolutePath,
                hasIgnoredAttributes = false,
            )
            var uiState by mutableStateOf(
                NoteeTableUiState(
                    caption = null,
                    name = null,
                    columns = listOf(
                        NoteeTableColumnUiState(AnnotatedString("Cover"), NoteeTableAlignment.Left),
                        NoteeTableColumnUiState(AnnotatedString("Title"), NoteeTableAlignment.Left),
                    ),
                    rows = listOf(listOf(AnnotatedString(""), AnnotatedString("Sample"))),
                    cellImages = listOf(listOf(NoteeTableCellImage(attached, viewerIndex = 0), null)),
                    allViewerFiles = listOf(attached),
                )
            )

            TestScene(width = 600, height = 400, isDrawnByTheTestOnlyAtFirst = true) {
                NoteeTheme {
                    NoteeTable(uiState = uiState)
                }
            }.use { imgScene ->
                fun imageBounds() = imgScene.boundsOf { n ->
                    n.config.getOrNull(SemanticsProperties.TestTag) == "table_cell_image"
                }

                // Wait until Coil decodes the 400x200 image and the thumbnail adopts its ~2:1 aspect ratio
                val deadline = System.currentTimeMillis() + 5_000L
                var initial = imageBounds()
                while (System.currentTimeMillis() < deadline) {
                    imgScene.clockMillis += 16
                    imgScene.renderFrame()
                    initial = imageBounds()
                    if (initial != null && initial.height < initial.width) break
                    kotlinx.coroutines.delay(25)
                }
                val defaultRect = assertNotNull(initial)
                assertTrue(defaultRect.width in 60f..74f, "Expected default width ~68px, got $defaultRect")
                assertTrue(defaultRect.height in 28f..40f, "Expected default 2:1 height ~34px, got $defaultRect")

                // Enlarge column and row -> thumbnail grows to fill available space while keeping 2:1 aspect ratio
                uiState = uiState.copy(
                    columnWidthsDp = listOf(260, null),
                    rowHeightsDp = listOf(200),
                )
                repeat(4) { imgScene.clockMillis += 16; imgScene.renderFrame() }
                val enlarged = assertNotNull(imageBounds())
                assertTrue(enlarged.width > 200f, "Expected enlarged width > 200px, got $enlarged")
                assertTrue(enlarged.height > 100f, "Expected enlarged height > 100px, got $enlarged")
                val ratio = enlarged.width / enlarged.height
                assertTrue(abs(ratio - 2f) < 0.15f, "Expected ~2:1 aspect ratio, got $ratio ($enlarged)")

                // Narrow column -> thumbnail shrinks cleanly to fit inside the narrow cell
                uiState = uiState.copy(
                    columnWidthsDp = listOf(50, null),
                    rowHeightsDp = listOf(null),
                )
                repeat(4) { imgScene.clockMillis += 16; imgScene.renderFrame() }
                val narrowed = assertNotNull(imageBounds())
                assertTrue(narrowed.width <= 36f, "Expected narrowed width <= 36px, got $narrowed")
                assertTrue(narrowed.height < 30f, "Expected narrowed height < 30px, got $narrowed")
            }
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun menuPropagatesRowHeightAndColumnWidthToAllAndResetsAll() = runBlocking {
        val note = "| Quoi {w=220 h=50} | Prix |\n|---|---|\n| Musée {h=80} | 12 |\n| Café | 3 |"
        openNote(note)
        app.waitUntil("cells drawn") { textBounds("Musée") != null }

        suspend fun waitForMenuDismissed() {
            app.waitUntil("menu fully dismissed") {
                scene.clockMillis += 50
                scene.renderFrame()
                scene.boundsOf { n ->
                    n.config.getOrNull(SemanticsProperties.Text)?.any {
                        it.text == "Row" || it.text == "Ligne" || it.text == "Column" || it.text == "Colonne"
                    } == true
                } == null
            }
        }

        // Open Row submenu on Musée and click "Apply height to all rows"
        val musee = assertNotNull(textBounds("Musée"))
        scene.rightClickAt(musee.center.x, musee.center.y)
        app.waitUntil("row menu open") {
            scene.boundsOf { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Row" || it.text == "Ligne" } == true } != null
        }
        val rowMenu = assertNotNull(
            scene.boundsOf { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Row" || it.text == "Ligne" } == true }
        )
        scene.clickAt(rowMenu.center.x, rowMenu.center.y)
        app.waitUntil("apply height all visible") {
            scene.boundsOf { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Apply height to all rows" || it.text == "Appliquer la hauteur à toutes les lignes" } == true } != null
        }
        val applyAllRows = assertNotNull(
            scene.boundsOf { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Apply height to all rows" || it.text == "Appliquer la hauteur à toutes les lignes" } == true }
        )
        scene.clickAt(applyAllRows.center.x, applyAllRows.center.y)
        val afterAllRows = "| Quoi {w=220 h=50} | Prix |\n|---|---|\n| Musée {h=80} | 12 |\n| Café {h=80} | 3 |"
        app.waitForEditorText(afterAllRows)

        // Single Undo reverts all rows
        app.ui { tables.single().uiState.onUndo() }
        app.waitForEditorText(note)

        // Redo then reset all body rows to auto (header height untouched)
        app.ui { tables.single().uiState.onRedo() }
        app.waitForEditorText(afterAllRows)
        app.waitUntil("row heights synced after redo") { tables.single().uiState.rowHeightsDp == listOf(80, 80) }
        waitForMenuDismissed()
        val museeAfter = assertNotNull(textBounds("Musée"))
        scene.rightClickAt(museeAfter.center.x, museeAfter.center.y)
        app.waitUntil("row menu reopen") {
            scene.boundsOf { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Row" || it.text == "Ligne" } == true } != null
        }
        val rowMenu2 = assertNotNull(
            scene.boundsOf { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Row" || it.text == "Ligne" } == true }
        )
        scene.clickAt(rowMenu2.center.x, rowMenu2.center.y)
        app.waitUntil("auto height all visible") {
            scene.boundsOf { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Auto height (all rows)" || it.text == "Hauteur automatique (toutes les lignes)" } == true } != null
        }
        val autoAllRows = assertNotNull(
            scene.boundsOf { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Auto height (all rows)" || it.text == "Hauteur automatique (toutes les lignes)" } == true }
        )
        scene.clickAt(autoAllRows.center.x, autoAllRows.center.y)
        app.waitForEditorText("| Quoi {w=220 h=50} | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |")

        // Apply column width to all columns and reset all columns
        app.waitUntil("row heights cleared in uiState") { tables.single().uiState.rowHeightsDp.all { it == null } }
        waitForMenuDismissed()
        val museeForCol = assertNotNull(textBounds("Musée"))
        scene.rightClickAt(museeForCol.center.x, museeForCol.center.y)
        app.waitUntil("column menu open") {
            scene.boundsOf { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Column" || it.text == "Colonne" } == true } != null
        }
        val colMenu = assertNotNull(
            scene.boundsOf { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Column" || it.text == "Colonne" } == true }
        )
        scene.clickAt(colMenu.center.x, colMenu.center.y)
        app.waitUntil("apply width all visible") {
            scene.boundsOf { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Apply width to all columns" || it.text == "Appliquer la largeur à toutes les colonnes" } == true } != null
        }
        val applyAllCols = assertNotNull(
            scene.boundsOf { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Apply width to all columns" || it.text == "Appliquer la largeur à toutes les colonnes" } == true }
        )
        scene.clickAt(applyAllCols.center.x, applyAllCols.center.y)
        app.waitForEditorText("| Quoi {w=220 h=50} | Prix {w=220} |\n|---|---|\n| Musée | 12 |\n| Café | 3 |")

        app.waitUntil("column widths synced in uiState") { tables.single().uiState.columnWidthsDp == listOf(220, 220) }
        waitForMenuDismissed()
        val museeForColReset = assertNotNull(textBounds("Musée"))
        scene.rightClickAt(museeForColReset.center.x, museeForColReset.center.y)
        app.waitUntil("column menu reopen") {
            scene.boundsOf { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Column" || it.text == "Colonne" } == true } != null
        }
        val colMenu2 = assertNotNull(
            scene.boundsOf { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Column" || it.text == "Colonne" } == true }
        )
        scene.clickAt(colMenu2.center.x, colMenu2.center.y)
        app.waitUntil("auto width all visible") {
            scene.boundsOf { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Auto width (all columns)" || it.text == "Largeur automatique (toutes les colonnes)" } == true } != null
        }
        val autoAllCols = assertNotNull(
            scene.boundsOf { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Auto width (all columns)" || it.text == "Largeur automatique (toutes les colonnes)" } == true }
        )
        scene.clickAt(autoAllCols.center.x, autoAllCols.center.y)
        app.waitForEditorText("| Quoi {h=50} | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |")
    }
}
