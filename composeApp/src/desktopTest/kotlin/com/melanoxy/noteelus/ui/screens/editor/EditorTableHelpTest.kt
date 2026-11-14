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
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.notee.NoteeShownText
import com.melanoxy.noteelus.notee.NoteeTableAlignment
import com.melanoxy.noteelus.notee.NoteeTableAligner
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable.NoteeTableAction
import com.melanoxy.noteelus.ui.components.items.menu.LocalNoteeMenuSizes
import com.melanoxy.noteelus.ui.components.items.menu.PointerMenuSizes
import com.melanoxy.noteelus.ui.components.items.menu.ProvideNoteeContextMenus
import com.melanoxy.noteelus.ui.components.items.menu.TouchMenuSizes
import com.melanoxy.noteelus.ui.screens.composition.CompositionItem
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneIsTouch
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_table_align_center
import noteelus.composeapp.generated.resources.composition_table_align_left
import noteelus.composeapp.generated.resources.composition_table_align_right
import noteelus.composeapp.generated.resources.composition_table_column
import noteelus.composeapp.generated.resources.composition_table_column_align
import noteelus.composeapp.generated.resources.composition_table_column_delete
import noteelus.composeapp.generated.resources.composition_table_column_insert_left
import noteelus.composeapp.generated.resources.composition_table_column_insert_right
import noteelus.composeapp.generated.resources.composition_table_column_move_left
import noteelus.composeapp.generated.resources.composition_table_column_move_right
import noteelus.composeapp.generated.resources.composition_table_row
import noteelus.composeapp.generated.resources.composition_table_row_delete
import noteelus.composeapp.generated.resources.composition_table_row_insert_above
import noteelus.composeapp.generated.resources.composition_table_row_insert_below
import noteelus.composeapp.generated.resources.composition_table_row_move_down
import noteelus.composeapp.generated.resources.composition_table_row_move_up
import noteelus.composeapp.generated.resources.editor_table_add_column
import noteelus.composeapp.generated.resources.editor_table_add_row
import noteelus.composeapp.generated.resources.editor_table_delete
import noteelus.composeapp.generated.resources.menu_text_copy
import noteelus.composeapp.generated.resources.menu_text_select_all
import noteelus.composeapp.generated.resources.toolbar_undo
import org.jetbrains.compose.resources.getString
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EditorTableHelpTest {

    private val app = EditorTestApp()
    private var screen: TestScene? = null

    private val textCopy = runBlocking { getString(Res.string.menu_text_copy) }
    private val textSelectAll = runBlocking { getString(Res.string.menu_text_select_all) }
    private val labelRow = runBlocking { getString(Res.string.composition_table_row) }
    private val labelRowAbove = runBlocking { getString(Res.string.composition_table_row_insert_above) }
    private val labelRowBelow = runBlocking { getString(Res.string.composition_table_row_insert_below) }
    private val labelRowUp = runBlocking { getString(Res.string.composition_table_row_move_up) }
    private val labelRowDown = runBlocking { getString(Res.string.composition_table_row_move_down) }
    private val labelRowDelete = runBlocking { getString(Res.string.composition_table_row_delete) }
    private val labelCol = runBlocking { getString(Res.string.composition_table_column) }
    private val labelColLeft = runBlocking { getString(Res.string.composition_table_column_insert_left) }
    private val labelColRight = runBlocking { getString(Res.string.composition_table_column_insert_right) }
    private val labelColMoveLeft = runBlocking { getString(Res.string.composition_table_column_move_left) }
    private val labelColMoveRight = runBlocking { getString(Res.string.composition_table_column_move_right) }
    private val labelColAlign = runBlocking { getString(Res.string.composition_table_column_align) }
    private val labelAlignLeft = runBlocking { getString(Res.string.composition_table_align_left) }
    private val labelAlignCenter = runBlocking { getString(Res.string.composition_table_align_center) }
    private val labelAlignRight = runBlocking { getString(Res.string.composition_table_align_right) }
    private val labelColDelete = runBlocking { getString(Res.string.composition_table_column_delete) }
    private val labelTableDelete = runBlocking { getString(Res.string.editor_table_delete) }
    private val labelAddColumn = runBlocking { getString(Res.string.editor_table_add_column) }
    private val labelAddRow = runBlocking { getString(Res.string.editor_table_add_row) }

    private val clipboard = object : Clipboard {
        private val awtClipboard = java.awt.datatransfer.Clipboard("EditorTableHelpTest").apply {
            setContents(StringSelection("collé"), null)
        }
        @Suppress("OVERRIDE_DEPRECATION")
        override val nativeClipboard get() = awtClipboard
        override suspend fun getClipEntry(): ClipEntry? = awtClipboard.getContents(null)?.let { ClipEntry(it) }
        override suspend fun setClipEntry(clipEntry: ClipEntry?) {
            val text = (clipEntry?.nativeClipEntry as? Transferable)?.getTransferData(DataFlavor.stringFlavor) as? String
            if (text != null) awtClipboard.setContents(StringSelection(text), null)
        }
    }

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

    private fun shownOf(note: String): NoteeShownText =
        NoteeTableAligner().shownOf(note, 1_000) ?: NoteeShownText(note, emptyList())

    private suspend fun openNote(
        text: String,
        width: Int = 800,
        isTouch: Boolean = false,
        alignTables: Boolean = true,
        focusField: Boolean = true,
        extraNote: Pair<String, String>? = null,
    ): TestScene {
        app.userPreferencesRepository.setAlignEditorTables(alignTables)
        val notesToCreate = listOfNotNull("Projet" to text, extraNote)
        val (folder, notes) = app.folder("Dossier", *notesToCreate.toTypedArray())
        val scene = TestScene(width = width) {
            CompositionLocalProvider(
                LocalAppConfiguration provides AppConfiguration(width.dp, 600.dp),
                LocalClipboard provides clipboard,
                LocalPaneIsTouch provides isTouch,
                LocalNoteeMenuSizes provides if (isTouch) TouchMenuSizes else PointerMenuSizes,
            ) {
                ProvideNoteeContextMenus {
                    EditorScreen(
                        editorUiState = app.editorViewModel.editorUiState,
                        onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                        onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed,
                    )
                }
            }
        }.also { screen = it }
        app.ui { app.clickNote(folder, notes.first()) }
        app.waitForEditorText(text)
        app.waitUntil("the editor is laid out") { scene.renderFrame(); runCatching { scene.field() }.isSuccess }
        if (focusField) {
            scene.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText) != null }
        }
        app.settle()
        scene.renderFrame()
        return scene
    }

    private suspend fun setValue(text: String, caret: Int) {
        app.ui {
            app.editorViewModel.onEditorTextFieldValueChange(
                app.bufferId,
                TextFieldValue(text, TextRange(caret)),
            )
        }
        app.waitForEditorText(text)
        app.settle()
        screen?.renderFrame()
    }

    private fun pointAtNoteOffset(scene: TestScene, offset: Int, alignTables: Boolean = true): Offset {
        val (layout, bounds) = scene.field()
        val shown = if (alignTables) shownOf(app.editorText).toShown(offset) else offset
        val rect = layout.getBoundingBox(shown.coerceIn(0, (layout.layoutInput.text.length - 1).coerceAtLeast(0)))
        return Offset(bounds.left + rect.center.x, bounds.top + rect.center.y)
    }

    private fun hasDesc(desc: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(desc) == true
    }

    private fun isText(label: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
    }

    private fun menuLabels(scene: TestScene): List<String> =
        scene.popupTexts.map { it.first }.filterNot { it.startsWith("⌘") || it.startsWith("Ctrl+") }

    private suspend fun waitForMenuToClose(scene: TestScene) {
        scene.renderFrame()
        app.waitUntil("menu closed") {
            scene.clockMillis += 100
            scene.renderFrame()
            scene.popupCount == 0
        }
    }

    private suspend fun closeAllMenusWithEscape(scene: TestScene) {
        repeat(4) {
            if (scene.popupCount > 0) {
                scene.pressKey(Key.Escape)
                app.settle()
                scene.renderFrame()
            }
        }
        waitForMenuToClose(scene)
    }

    // ---- 1. KEYS ----

    @Test
    fun tabMovesCellToCellSkipsDelimiterAddsRowAndShiftTabStopsAtFirstHeaderCell() = runBlocking {
        val note = "| Quoi | Prix |\n|---|---|\n| Musée | 12 |"
        val scene = openNote(note)
        setValue(note, note.indexOf("Quoi") + 1)

        // Header col 0 -> col 1 (pure caret move)
        scene.pressKey(Key.Tab)
        app.waitUntil("caret in Prix") { app.cursor == note.indexOf("Prix") + "Prix".length }
        assertEquals(note, app.editorText)

        // Header col 1 -> Row 0 col 0 (delimiter skipped!)
        scene.pressKey(Key.Tab)
        app.waitUntil("caret in Musée") { app.cursor == note.indexOf("Musée") + "Musée".length }

        // Row 0 col 0 -> col 1 ("12")
        scene.pressKey(Key.Tab)
        app.waitUntil("caret in 12") { app.cursor == note.indexOf("12") + "12".length }

        // Last cell of last row -> appends a row in one Undo step
        scene.pressKey(Key.Tab)
        val afterAdd = "$note\n|  |  |"
        app.waitForEditorText(afterAdd)
        assertEquals(afterAdd.lastIndexOf("|  |  |") + 2, app.cursor)

        // One Undo step reverts the appended row
        app.ui { app.editorViewModel.editorUiState.toolbarItemList.value.first { it.labelResourceId == Res.string.toolbar_undo }.action!!() }
        app.waitForEditorText(note)

        // Shift+Tab walks backward back to (Header, 0) and stays there without inserting '\t'
        setValue(note, note.indexOf("Musée"))
        scene.pressKey(Key.Tab, withShift = true)
        app.waitUntil("shift-tab skipped delimiter to Prix") { app.cursor == note.indexOf("Prix") + "Prix".length }
        scene.pressKey(Key.Tab, withShift = true)
        app.waitUntil("shift-tab moved to Quoi") { app.cursor == note.indexOf("Quoi") + "Quoi".length }
        scene.pressKey(Key.Tab, withShift = true)
        app.settle()
        assertEquals(note, app.editorText)
        assertEquals(note.indexOf("Quoi") + "Quoi".length, app.cursor)
    }

    @Test
    fun enterInsertsRowAndEmptyLastRowLeavesTableEvenWithoutAlignment() = runBlocking {
        val note = "Avant\n| Quoi | Prix |\n|---|---|\n| Musée | 12 |\nAprès"
        val scene = openNote(note, alignTables = false)
        setValue(note, note.indexOf("12"))

        // Enter inserts a new empty row below
        scene.pressKey(Key.Enter)
        val withEmptyRow = "Avant\n| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n|  |  |\nAprès"
        app.waitForEditorText(withEmptyRow)
        assertEquals(withEmptyRow.indexOf("|  |  |") + 2, app.cursor)

        // Enter on that empty last row leaves the table
        scene.pressKey(Key.Enter)
        val leftTable = "Avant\n| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n\n\nAprès"
        app.waitForEditorText(leftTable)
        assertEquals(leftTable.indexOf("\n\n\nAprès") + 2, app.cursor)

        // Undo brings back the empty row cleanly in one step
        app.ui { app.editorViewModel.editorUiState.toolbarItemList.value.first { it.labelResourceId == Res.string.toolbar_undo }.action!!() }
        app.waitForEditorText(withEmptyRow)
    }

    @Test
    fun keysOutsideTableAndWhenSuggestionMenuOpenKeepDefaultBehavior() = runBlocking {
        val note = "Bonjour\n| Quoi | Prix |\n|---|---|\n| reste  | 1 |\n::var[Budget]{budget=80}"
        val scene = openNote(note)

        // Outside table: Enter inserts plain newline
        setValue(note, "Bonjour".length)
        scene.pressKey(Key.Enter)
        app.waitForEditorText("Bonjour\n\n| Quoi | Prix |\n|---|---|\n| reste  | 1 |\n::var[Budget]{budget=80}")

        // Inside a cell, typing ${bu opens suggestion popup; Enter picks suggestion, not new row
        val caretPos = note.indexOf("reste ") + "reste ".length
        setValue(note, caretPos)
        scene.typeText("\${bu")
        app.waitUntil("suggestion menu opens") { scene.popupCount > 0 }
        scene.pressKey(Key.Enter)
        app.waitUntil("suggestion inserted rather than a new table row") { "\${budget" in app.editorText }
        assertFalse("|  |  |" in app.editorText)
    }

    // ---- 2. DESKTOP RIGHT-CLICK MENU ----

    @Test
    fun rightClickOnTableKeepsTextEntriesAddsTableActionsRespectsDisabledStatesAndUndoesInOneStep() = runBlocking {
        val note = "Intro\n\nTable: Dépenses\n| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |\nFin"
        val scene = openNote(note)

        // Non-table line: text menu only, no table entries
        scene.rightClickAt(
            pointAtNoteOffset(scene, note.indexOf("Intro") + 2).x,
            pointAtNoteOffset(scene, note.indexOf("Intro") + 2).y,
        )
        app.waitUntil("plain text menu opens") { scene.popupCount == 1 }
        val plainLabels = menuLabels(scene)
        assertTrue(plainLabels.contains(textSelectAll))
        assertFalse(plainLabels.contains(labelRow))
        assertFalse(plainLabels.contains(labelCol))
        assertFalse(plainLabels.contains(labelTableDelete))
        scene.pressKey(Key.Escape)
        closeAllMenusWithEscape(scene)

        // Body cell right-click (with word selected so Copier shows alongside Tout sélectionner)
        val museePoint = pointAtNoteOffset(scene, note.indexOf("Musée") + 2)
        scene.doubleClickAt(museePoint.x, museePoint.y)
        app.waitUntil("word selected") { !app.selection.collapsed }
        scene.rightClickAt(museePoint.x, museePoint.y)
        app.waitUntil("table menu opens") { scene.popupCount == 1 }
        val tableMenu = menuLabels(scene)
        assertTrue(tableMenu.contains(textCopy))
        assertTrue(tableMenu.contains(textSelectAll))
        assertTrue(tableMenu.contains(labelRow))
        assertTrue(tableMenu.contains(labelCol))
        assertTrue(tableMenu.contains(labelTableDelete))

        // Open Ligne submenu: MoveUp on first row is disabled (click does nothing); InsertBelow works
        scene.clickOn(isText(labelRow))
        app.waitUntil("row submenu opens") { menuLabels(scene).contains(labelRowUp) }
        scene.clickOn(isText(labelRowUp))
        app.settle()
        assertEquals(note, app.editorText)

        // Re-click if disabled entry didn't close or re-open submenu and click InsertBelow
        if (!menuLabels(scene).contains(labelRowBelow)) {
            waitForMenuToClose(scene)
            scene.rightClickAt(museePoint.x, museePoint.y)
            app.waitUntil("menu re-opened") { menuLabels(scene).contains(labelRow) }
            scene.clickOn(isText(labelRow))
            app.waitUntil("row submenu open") { menuLabels(scene).contains(labelRowBelow) }
        }
        scene.clickOn(isText(labelRowBelow))
        val withInsertedRow = "Intro\n\nTable: Dépenses\n| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n|  |  |\n| Café | 3 |\nFin"
        app.waitForEditorText(withInsertedRow)
        assertEquals(withInsertedRow.indexOf("|  |  |") + 2, app.cursor)
        waitForMenuToClose(scene)

        // Undo in one step
        app.ui { app.editorViewModel.editorUiState.toolbarItemList.value.first { it.labelResourceId == Res.string.toolbar_undo }.action!!() }
        app.waitForEditorText(note)
        app.settle()
        scene.renderFrame()

        // Delimiter line right-click: row delete disabled (click does nothing); column insert left works (lands in header!)
        val delimPt = pointAtNoteOffset(scene, note.indexOf("|---|---") + 6) // col 1
        scene.rightClickAt(delimPt.x, delimPt.y)
        app.waitUntil("delimiter menu opens") { menuLabels(scene).contains(labelCol) }
        scene.clickOn(isText(labelRow))
        app.waitUntil("row submenu opens on delimiter") { menuLabels(scene).contains(labelRowDelete) }
        scene.clickOn(isText(labelRowDelete))
        app.settle()
        assertEquals(note, app.editorText)
        if (scene.popupCount > 0) closeAllMenusWithEscape(scene)
        scene.rightClickAt(delimPt.x, delimPt.y)
        app.waitUntil("delimiter menu reopens") { menuLabels(scene).contains(labelCol) }
        scene.clickOn(isText(labelCol))
        app.waitUntil("column submenu opens") { menuLabels(scene).contains(labelColLeft) }
        scene.clickOn(isText(labelColLeft))
        val afterColInsert = "Intro\n\nTable: Dépenses\n| Quoi |  | Prix |\n|---|---|---|\n| Musée |  | 12 |\n| Café |  | 3 |\nFin"
        app.waitForEditorText(afterColInsert)
        assertEquals(afterColInsert.indexOf("| Quoi |  |") + "| Quoi | ".length, app.cursor)
        waitForMenuToClose(scene)

        // Stale menu check: open menu, mutate editor underneath, table entries drop / do not touch new table
        app.ui { app.editorViewModel.editorUiState.toolbarItemList.value.first { it.labelResourceId == Res.string.toolbar_undo }.action!!() }
        app.waitForEditorText(note)
        app.settle()
        scene.renderFrame()
        val pt2 = pointAtNoteOffset(scene, note.indexOf("12") + 1)
        scene.rightClickAt(pt2.x, pt2.y)
        app.waitUntil("stale check menu opens") { menuLabels(scene).contains(labelTableDelete) }
        setValue("Intro\n\nTable: Dépenses\n| Quoi | Prix |\n|---|---|\n| Autre | 99 |\nFin", 0)
        if (scene.boundsOf(isText(labelTableDelete)) != null) scene.clickOn(isText(labelTableDelete))
        if (scene.popupCount > 0) closeAllMenusWithEscape(scene)
        app.settle()
        assertTrue("| Autre | 99 |" in app.editorText)

        // Delete table removes caption + table lines cleanly and keeps line above/below well separated; Undo restores all
        setValue(note, 0)
        app.settle()
        scene.renderFrame()
        val pt3 = pointAtNoteOffset(scene, note.indexOf("Café") + 1)
        scene.rightClickAt(pt3.x, pt3.y)
        app.waitUntil("delete menu opens") { menuLabels(scene).contains(labelTableDelete) }
        scene.clickOn(isText(labelTableDelete))
        app.waitForEditorText("Intro\n\nFin")
        assertEquals("Intro\n\n".length, app.cursor)
        waitForMenuToClose(scene)
        app.ui { app.editorViewModel.editorUiState.toolbarItemList.value.first { it.labelResourceId == Res.string.toolbar_undo }.action!!() }
        app.waitForEditorText(note)
    }

    // ---- 3. TOUCH LONG-PRESS ----

    @Test
    fun touchLongPressOpensMenuWithoutWordSelectionWhileTapStillMovesCaret() = runBlocking {
        val note = "| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |"
        val scene = openNote(note, width = 400, isTouch = true)

        // Regular touch tap moves caret into Café and keeps no popup
        val cafePt = pointAtNoteOffset(scene, note.indexOf("Café") + 2)
        scene.touch(listOf(cafePt), isLongPress = false)
        app.settle()
        assertEquals(0, scene.popupCount)
        assertTrue(app.selection.collapsed)

        // Long-press on Musée opens NoteeMenu and does NOT start a word selection
        val museePt = pointAtNoteOffset(scene, note.indexOf("Musée") + 2)
        scene.touch(listOf(museePt), isLongPress = true)
        app.waitUntil("touch menu opens") { scene.popupCount >= 1 }
        assertTrue(menuLabels(scene).contains(labelCol))
        assertTrue(menuLabels(scene).contains(labelTableDelete))
        assertTrue(app.selection.collapsed, "Touch long press must not select a word (${app.selection})")

        // Align right via nested touch submenu
        scene.clickOn(isText(labelCol))
        app.waitUntil("col submenu opens") { menuLabels(scene).contains(labelColAlign) }
        scene.clickOn(isText(labelColAlign))
        app.waitUntil("align submenu opens") { menuLabels(scene).contains(labelAlignRight) }
        scene.clickOn(isText(labelAlignRight))
        app.waitForEditorText(note.replace("|---|---|", "|---:|---|"))
    }

    // ---- 4. QUIET + MARKS ----

    @Test
    fun plusMarksAppearOnlyOnHoveredOrFocusedTouchTableStayAlignedAndDoNotShiftText() = runBlocking {
        val note = "Avant\n| a | b |\n|---|---|\n| 1 | 2 |\n\nTable: Deux\n| x | y |\n|---|---|\n| 3 | 4 |\n\n# pied"
        val scene = openNote(note, width = 800, isTouch = false)

        val (layoutBefore, _) = scene.field()
        val lineTopsBefore = (0 until layoutBefore.lineCount).map { layoutBefore.getLineTop(it) }

        // No table hovered initially on desktop pointer -> no + marks
        assertNull(scene.boundsOf(hasDesc(labelAddColumn)))
        assertNull(scene.boundsOf(hasDesc(labelAddRow)))

        // The pointer over the header's last column: the mark for a column, and not the one for a row
        val headerLastColumn = pointAtNoteOffset(scene, note.indexOf("| x | y |") + 6)
        scene.hoverAt(headerLastColumn.x, headerLastColumn.y)
        app.waitUntil("the mark for a column appears over the last column") {
            scene.renderFrame()
            scene.boundsOf(hasDesc(labelAddColumn)) != null
        }
        assertNull(scene.boundsOf(hasDesc(labelAddRow)), "the two marks show at once")

        // Line tops must not shift by even a subpixel
        val (layoutAfter, fieldBounds) = scene.field()
        val lineTopsAfter = (0 until layoutAfter.lineCount).map { layoutAfter.getLineTop(it) }
        for (i in lineTopsBefore.indices) {
            assertTrue(abs(lineTopsBefore[i] - lineTopsAfter[i]) < 0.1f, "Line $i shifted vertically")
        }

        // The mark for a column sits to the right of the header, over no glyph
        scene.renderFrame()
        scene.clockMillis += 400
        scene.renderFrame()
        val colPlusBounds = scene.boundsOf(hasDesc(labelAddColumn))!!
        val headerLineIdx = layoutAfter.getLineForOffset(shownOf(note).toShown(note.indexOf("| x | y |")))
        val lastRowLineIdx = layoutAfter.getLineForOffset(shownOf(note).toShown(note.indexOf("| 3 | 4 |")))
        assertTrue(colPlusBounds.left >= fieldBounds.left + layoutAfter.getLineRight(headerLineIdx))
        val colCircleX = (colPlusBounds.left + 4f).toInt()
        val colCircleY = (colPlusBounds.top + 4f).toInt()
        val clearBg = scene.colorAt((colPlusBounds.right + 8f).toInt(), colPlusBounds.center.y.toInt())
        val unhoveredColPx = scene.colorAt(colCircleX, colCircleY)
        assertTrue(unhoveredColPx != clearBg, "Column + pixels must render cleanly against editor background")

        // Hover directly on Column + keeps it alive, lights its fill, and clicking adds column in header
        scene.hoverAt(colPlusBounds.center.x, colPlusBounds.center.y)
        scene.renderFrame()
        app.waitUntil("Hovered Column + lights up to accent color") {
            scene.clockMillis += 100
            scene.renderFrame()
            scene.colorAt(colCircleX, colCircleY) != unhoveredColPx
        }
        assertNotNull(scene.boundsOf(hasDesc(labelAddColumn)))
        scene.clickOn(hasDesc(labelAddColumn))
        app.waitUntil("column added via + mark") { "| x | y |  |" in app.editorText }
        assertTrue("| 3 | 4 |  |" in app.editorText)
        app.settle()
        scene.renderFrame()
        scene.renderFrame()

        // The pointer over the last line, in its first column: the mark for a row, under the table and
        // within its width, and no longer the one for a column
        val lastRowFirstColumn = pointAtNoteOffset(scene, app.editorText.indexOf("| 3 | 4 |") + 2)
        scene.hoverAt(lastRowFirstColumn.x, lastRowFirstColumn.y)
        app.waitUntil("the mark for a row appears alone over the last line") {
            scene.clockMillis += 100
            scene.renderFrame()
            scene.boundsOf(hasDesc(labelAddRow)) != null && scene.boundsOf(hasDesc(labelAddColumn)) == null
        }
        val (layoutRow, fieldRow) = scene.field()
        val rowPlus2 = scene.boundsOf(hasDesc(labelAddRow))!!
        assertTrue(rowPlus2.top >= fieldRow.top + layoutRow.getLineBottom(lastRowLineIdx) - 0.5f)
        assertTrue(rowPlus2.right <= fieldRow.left + layoutRow.getLineRight(lastRowLineIdx))

        // Click Row + adds row before # pied footer
        scene.hoverAt(rowPlus2.center.x, rowPlus2.center.y)
        scene.clickOn(hasDesc(labelAddRow))
        app.waitUntil("row added before footer via + mark") { "|  |  |  |\n\n# pied" in app.editorText }

        // Hover off table -> + fades out
        val avantPt = pointAtNoteOffset(scene, note.indexOf("Avant") + 1)
        scene.hoverAt(avantPt.x, avantPt.y)
        app.waitUntil("plus marks hide off table") {
            scene.clockMillis += 500
            scene.renderFrame()
            scene.boundsOf(hasDesc(labelAddColumn)) == null
        }

        // Wide cut table on narrow viewport hides + marks
        val wideNote = "| Colonne Un Très Longue | Colonne Deux Très Longue | Colonne Trois Très Longue |\n|---|---|---|\n| 1111111111 | 2222222222 | 3333333333 |"
        screen = null
        scene.close()
        app.close()
        val app2 = EditorTestApp()
        try {
            var wideScene: TestScene? = null
            try {
                app2.folder("Dossier", "Projet" to wideNote).let { (folder, notes) ->
                    val ws = TestScene(width = 360) {
                        CompositionLocalProvider(
                            LocalAppConfiguration provides AppConfiguration(360.dp, 600.dp),
                            LocalPaneIsTouch provides false,
                        ) {
                            EditorScreen(
                                editorUiState = app2.editorViewModel.editorUiState,
                                onEditorTextFieldValueChange = app2.editorViewModel::onEditorTextFieldValueChange,
                                onKeyShortcutPressed = app2.editorViewModel::onKeyShortcutPressed,
                            )
                        }
                    }.also { wideScene = it }
                    app2.ui { app2.clickNote(folder, notes.single()) }
                    app2.waitForEditorText(wideNote)
                    app2.settle()
                    ws.renderFrame()
                    ws.hoverAt(40f, 80f)
                    app2.settle()
                    ws.renderFrame()
                    assertNull(ws.boundsOf(hasDesc(labelAddColumn)), "Wide cut table hides column +")
                    assertNull(ws.boundsOf(hasDesc(labelAddRow)), "Wide cut table hides row +")
                }
            } finally {
                wideScene?.close()
            }
        } finally {
            app2.close()
        }
    }

    @Test
    fun touchModeShowsPlusMarksForCaretTableOnlyWhenFieldHasFocus() = runBlocking {
        val note = "Texte\n| Quoi | Prix |\n|---|---|\n| Café | 3 |"
        val scene = openNote(note, width = 400, isTouch = true, focusField = false)

        // Caret outside table -> no +
        setValue(note, 2)
        assertNull(scene.boundsOf(hasDesc(labelAddColumn)))

        // Tap into table -> focus + caret in table -> + shown
        val pt = pointAtNoteOffset(scene, note.indexOf("Café") + 1)
        scene.touch(listOf(pt), isLongPress = false)
        app.waitUntil("touch + shown for caret table") {
            scene.renderFrame()
            scene.boundsOf(hasDesc(labelAddColumn)) != null && scene.boundsOf(hasDesc(labelAddRow)) != null
        }

        // Move caret back outside table -> + hides
        setValue(note, 0)
        app.waitUntil("touch + hides when caret leaves table") {
            scene.clockMillis += 500
            scene.renderFrame()
            scene.boundsOf(hasDesc(labelAddColumn)) == null
        }
    }

    // ---- 5. SAME-AS-PANE BYTE-FOR-BYTE EQUIVALENCE ----

    @Test
    fun editorAndPaneProduceIdenticalNoteBytes() = runBlocking {
        val note = "Table: Budget\n| Poste | Qté | PU | Total |\n|---|---|---|---|\n| Billet | 2 | 45 | =Qté * PU |\n| Musée | 1 | 12 | =Qté * PU |\n\n# fin du tableau"
        val scene = openNote(note)

        suspend fun resetAndPaneAct(paneAction: NoteeTableAction): String {
            setValue(note, note.indexOf("Billet"))
            app.waitUntil("pane table rendered") {
                app.renderedItems.filterIsInstance<CompositionItem.Table>().size == 1
            }
            val table = app.renderedItems.filterIsInstance<CompositionItem.Table>().single()
            app.ui { table.uiState.onAction!!(paneAction) }
            app.waitUntil("pane action updated note") { app.editorText != note }
            return app.editorText
        }

        // 1. Insert row below from row 0 via editor Enter vs pane InsertRow(0, below = true)
        val paneInsertRow = resetAndPaneAct(NoteeTableAction.InsertRow(0, below = true))
        setValue(note, note.indexOf("Billet"))
        scene.pressKey(Key.Enter)
        app.waitForEditorText(paneInsertRow)
        assertEquals(paneInsertRow, app.editorText)

        // 2. Delete row 0 via editor right-click menu vs pane DeleteRow(0)
        val paneDeleteRow = resetAndPaneAct(NoteeTableAction.DeleteRow(0))
        setValue(note, note.indexOf("Billet"))
        val ptBillet = pointAtNoteOffset(scene, note.indexOf("Billet") + 1)
        scene.rightClickAt(ptBillet.x, ptBillet.y)
        app.waitUntil("menu open") { menuLabels(scene).contains(labelRow) }
        scene.clickOn(isText(labelRow))
        app.waitUntil("row submenu open") { menuLabels(scene).contains(labelRowDelete) }
        scene.clickOn(isText(labelRowDelete))
        app.waitForEditorText(paneDeleteRow)
        assertEquals(paneDeleteRow, app.editorText)

        // 3. Insert column right from col 1 via editor menu vs pane InsertColumn(1, right = true)
        val paneInsertCol = resetAndPaneAct(NoteeTableAction.InsertColumn(1, right = true))
        setValue(note, note.indexOf("2"))
        val ptQty = pointAtNoteOffset(scene, note.indexOf("| 2 |") + 2)
        scene.rightClickAt(ptQty.x, ptQty.y)
        app.waitUntil("menu open") { menuLabels(scene).contains(labelCol) }
        scene.clickOn(isText(labelCol))
        app.waitUntil("col submenu open") { menuLabels(scene).contains(labelColRight) }
        scene.clickOn(isText(labelColRight))
        app.waitForEditorText(paneInsertCol)
        assertEquals(paneInsertCol, app.editorText)

        // 4. Delete column 2 via editor menu vs pane DeleteColumn(2)
        val paneDeleteCol = resetAndPaneAct(NoteeTableAction.DeleteColumn(2))
        setValue(note, note.indexOf("45"))
        val ptPu = pointAtNoteOffset(scene, note.indexOf("45") + 1)
        scene.rightClickAt(ptPu.x, ptPu.y)
        app.waitUntil("menu open") { menuLabels(scene).contains(labelCol) }
        scene.clickOn(isText(labelCol))
        app.waitUntil("col submenu open") { menuLabels(scene).contains(labelColDelete) }
        scene.clickOn(isText(labelColDelete))
        app.waitForEditorText(paneDeleteCol)
        assertEquals(paneDeleteCol, app.editorText)

        // 5. Align column 2 center via editor menu vs pane AlignColumn(2, Center)
        val paneAlign = resetAndPaneAct(NoteeTableAction.AlignColumn(2, NoteeTableAlignment.Center))
        setValue(note, note.indexOf("45"))
        scene.rightClickAt(ptPu.x, ptPu.y)
        app.waitUntil("menu open") { menuLabels(scene).contains(labelCol) }
        scene.clickOn(isText(labelCol))
        app.waitUntil("col submenu open") { menuLabels(scene).contains(labelColAlign) }
        scene.clickOn(isText(labelColAlign))
        app.waitUntil("align submenu open") { menuLabels(scene).contains(labelAlignCenter) }
        scene.clickOn(isText(labelAlignCenter))
        app.waitForEditorText(paneAlign)
        assertEquals(paneAlign, app.editorText)

        // 6. Add row via Row + vs pane AddRow
        val paneAddRow = resetAndPaneAct(NoteeTableAction.AddRow)
        setValue(note, note.indexOf("Billet"))
        // Over the table's last line, where the pointer asks for the mark for a row
        val ptLastRow = pointAtNoteOffset(scene, note.indexOf("Musée") + 1)
        scene.hoverAt(ptLastRow.x, ptLastRow.y)
        app.waitUntil("Row + visible") {
            scene.renderFrame()
            scene.boundsOf(hasDesc(labelAddRow)) != null
        }
        scene.clickOn(hasDesc(labelAddRow))
        app.waitForEditorText(paneAddRow)
        assertEquals(paneAddRow, app.editorText)
    }
}
