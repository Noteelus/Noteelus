@file:OptIn(ExperimentalComposeUiApi::class)

package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.components.items.menu.ProvideNoteeContextMenus
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.lightNoteeColors
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_menu_delete
import noteelus.composeapp.generated.resources.composition_menu_edit_in_editor
import noteelus.composeapp.generated.resources.composition_menu_insert
import noteelus.composeapp.generated.resources.composition_table_colour
import noteelus.composeapp.generated.resources.composition_table_column
import noteelus.composeapp.generated.resources.composition_table_row
import noteelus.composeapp.generated.resources.composition_table_row_delete
import noteelus.composeapp.generated.resources.composition_table_row_duplicate
import noteelus.composeapp.generated.resources.composition_table_row_insert_above
import noteelus.composeapp.generated.resources.composition_table_row_insert_below
import noteelus.composeapp.generated.resources.composition_table_row_move_down
import noteelus.composeapp.generated.resources.composition_table_row_move_up
import noteelus.composeapp.generated.resources.composition_menu_move_down
import noteelus.composeapp.generated.resources.composition_field_settings
import noteelus.composeapp.generated.resources.composition_menu_move_up
import noteelus.composeapp.generated.resources.menu_text_copy
import noteelus.composeapp.generated.resources.menu_text_cut
import noteelus.composeapp.generated.resources.menu_text_paste
import org.jetbrains.compose.resources.getString
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// A right click in the rendered pane opens one menu, the app's, whatever is under the pointer: a
// code block, a paragraph, a table cell with the focus or a field
class PaneMenusTest {

    // The clipboard of this test alone: the Mac's is shared with whatever else runs
    private class TestClipboard : Clipboard {
        private val awtClipboard = java.awt.datatransfer.Clipboard("PaneMenusTest")

        var text: String?
            get() = awtClipboard.getContents(null)?.getTransferData(DataFlavor.stringFlavor) as? String
            set(value) = awtClipboard.setContents(StringSelection(value), null)

        override val nativeClipboard get() = awtClipboard

        override suspend fun getClipEntry(): ClipEntry? = awtClipboard.getContents(null)?.let { ClipEntry(it) }

        override suspend fun setClipEntry(clipEntry: ClipEntry?) {
            (clipEntry?.nativeClipEntry as? Transferable)?.let { awtClipboard.setContents(it, null) }
        }
    }

    private val app = EditorTestApp()
    private val clipboard = TestClipboard()

    private val platformUriHandler = object : UriHandler {
        override fun openUri(uri: String) {}
    }

    private val scene = TestScene {
        CompositionLocalProvider(LocalClipboard provides clipboard, LocalUriHandler provides platformUriHandler) {
            ProvideNoteeContextMenus {
                NoteeTheme {
                    CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
                }
            }
        }
    }

    // A component of a newer version: a code block read-only in the pane, whose text is selected
    // as it is, since a code block that can be typed in takes a tap as a caret
    private val note = listOf(
        "```data-kotlin",
        "val answer = 42",
        "```",
        "",
        "Un paragraphe simple",
        "",
        "| a | b |",
        "|---|---|",
        "| 1 | 2 |",
        "",
        "::var[Age]{age=4}",
    ).joinToString("\n")

    @AfterTest
    fun close() {
        scene.close()
        app.close()
    }

    private suspend fun openNote() {
        val (folder, notes) = app.folder("Folder", "Note" to note)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(note)
        app.waitUntil("the pane is drawn") { scene.texts.any { it.first == "Un paragraphe simple" } }
    }

    private fun isText(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
    }

    private fun boundsOfText(text: String) = scene.texts.first { it.first == text }.second

    // The labels of the one open menu, top to bottom, without the shortcut hints beside them
    private fun TestScene.menuLabels(): List<String> =
        popupTexts.map { it.first }.filterNot { it.startsWith("⌘") || it.startsWith("Ctrl+") }

    // Checks that one menu is open and that it holds exactly these entries, in this order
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

    // The labels in the language the app runs in
    private val editInEditor = runBlocking { getString(Res.string.composition_menu_edit_in_editor) }
    private val delete = runBlocking { getString(Res.string.composition_menu_delete) }
    private val insert = runBlocking { getString(Res.string.composition_menu_insert) }
    private val copy = runBlocking { getString(Res.string.menu_text_copy) }
    private val paste = runBlocking { getString(Res.string.menu_text_paste) }
    private val cut = runBlocking { getString(Res.string.menu_text_cut) }
    // Every block of the pane moves up or down from its menu
    private val fieldSettings = runBlocking { getString(Res.string.composition_field_settings) }
    private val up = runBlocking { getString(Res.string.composition_menu_move_up) }
    private val down = runBlocking { getString(Res.string.composition_menu_move_down) }

    // A cell has its own « Couleur » and the menus of its row and its column, which the item's own
    // menu gives way to, then the table's « Insérer », written under the table
    private val rowLabels = runBlocking {
        listOf(Res.string.composition_table_colour, Res.string.composition_table_row, Res.string.composition_table_column, Res.string.composition_menu_insert)
            .map { getString(it) }.toTypedArray()
    }

    @Test
    fun aRightClickOnACodeBlockOpensOneMenuAndItsEntryGoesToTheEditor() = runBlocking {
        openNote()
        app.select(TextRange(note.length))
        val code = boundsOfText("val answer = 42")
        scene.rightClickAt(code.center.x, code.center.y)
        openMenuLabels(up, down, insert, editInEditor)
        // Nothing is selected: nothing to copy
        assertEquals(0, scene.allBoundsOf(isText(copy)).size)

        scene.clickOn(isText(editInEditor))
        app.waitUntil("the cursor is in the code block") { app.cursor == 0 }
    }

    @Test
    fun aSelectionInACodeBlockIsCopiedFromTheSameMenu() = runBlocking {
        openNote()
        val code = boundsOfText("val answer = 42")
        scene.drag(code.left + 1f, code.center.y, code.right - 1f, code.center.y)
        scene.renderFrame()
        scene.rightClickAt(code.center.x, code.center.y)
        openMenuLabels(copy, up, down, insert, editInEditor)

        scene.clickOn(isText(copy))
        app.waitUntil("the selection is in the clipboard, it holds '${clipboard.text}'") {
            clipboard.text?.startsWith("val answer") == true
        }
    }

    @Test
    fun aRightClickOnAParagraphOpensOneMenu() = runBlocking {
        openNote()
        val paragraph = boundsOfText("Un paragraphe simple")
        scene.rightClickAt(paragraph.center.x, paragraph.center.y)
        openMenuLabels(up, down, insert, editInEditor)
        // The entry carries its pencil left of the label, muted at rest and in the accent (coral)
        // under the pointer (docs/design/menus.md): its thin strokes are smoothed, so the warm hue
        // is looked for rather than the exact colour. The menu fades in, so the clock moves while
        // it waits
        // The fade starts at the first frame that meets the popup: let it, then move past its end
        repeat(3) { scene.renderFrame(); scene.clockMillis += 2_000 }
        app.waitUntil("Modifier dans l'éditeur has its pencil in the accent") {
            scene.clockMillis += 500
            scene.renderFrame()
            val label = scene.popupTexts.first { it.first == editInEditor }.second
            scene.hoverAt(label.center.x, label.center.y)
            scene.renderFrame()
            (label.left.toInt() - 40 until label.left.toInt()).any { x ->
                (label.top.toInt() - 4 until label.bottom.toInt() + 4).any { y ->
                    scene.colorAt(x, y).let { it.red - it.blue > 0.25f }
                }
            }
        }

        scene.clickOn(isText(editInEditor))
        app.waitUntil("the cursor is at the paragraph") { app.cursor == note.indexOf("Un paragraphe") }
    }

    // Without the desktop's own setup, as a window that forgot it, the item still holds the right
    // press: Compose's text menu does not open beside the item's
    @Test
    fun aRightClickOnASelectionOpensOneMenuEvenWithoutTheDesktopSetup() = runBlocking {
        openNote()
        val bare = TestScene {
            CompositionLocalProvider(LocalClipboard provides clipboard, LocalUriHandler provides platformUriHandler) {
                NoteeTheme {
                    CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
                }
            }
        }
        try {
            app.waitUntil("the pane is drawn") { bare.texts.any { it.first == "val answer = 42" } }
            val code = bare.texts.first { it.first == "val answer = 42" }.second
            bare.drag(code.left + 1f, code.center.y, code.right - 1f, code.center.y)
            bare.renderFrame()
            bare.rightClickAt(code.center.x, code.center.y)
            app.waitUntil("the item's menu is open") { bare.boundsOf(isText(editInEditor)) != null }
            // Give a second menu the time to show, were there one
            repeat(5) { bare.clockMillis += 200; bare.renderFrame(); Thread.sleep(50) }
            assertEquals(1, bare.popupCount, "one menu, it shows ${bare.popupTexts.map { it.first }}")
        } finally {
            bare.close()
        }
    }

    @Test
    fun aRightClickInACellWithTheFocusOpensOneMenuThatPastesIntoTheCell() = runBlocking {
        openNote()
        clipboard.text = "7"
        val cell = boundsOfText("1")
        scene.clickAt(cell.center.x, cell.center.y)
        app.waitUntil("the cell has the focus") { scene.textFields.any { it.first == "1" } }
        val field = scene.textFields.first { it.first == "1" }.second
        scene.rightClickAt(field.x, field.y)
        openMenuLabels(paste, *rowLabels)

        scene.clickOn(isText(paste))
        app.waitForEditorText(note.replace("| 1 | 2 |", "| 17 | 2 |"))
    }

    @Test
    fun aRightClickInAFieldOpensOneMenuThatCopiesItsSelection() = runBlocking {
        openNote()
        val field = scene.textFields.first { it.first == "4" }.second
        scene.doubleClickAt(field.x, field.y)
        scene.renderFrame()
        scene.rightClickAt(field.x, field.y)
        openMenuLabels(cut, copy, fieldSettings, up, down, insert, editInEditor, delete)

        scene.clickOn(isText(copy))
        app.waitUntil("the value is in the clipboard, it holds '${clipboard.text}'") { clipboard.text == "4" }
    }

    @Test
    fun cutInACellWritesThroughTheNotesHistory() = runBlocking {
        openNote()
        val cell = boundsOfText("1")
        scene.clickAt(cell.center.x, cell.center.y)
        app.waitUntil("the cell has the focus") { scene.textFields.any { it.first == "1" } }
        val field = scene.textFields.first { it.first == "1" }.second
        scene.doubleClickAt(field.x, field.y)
        scene.renderFrame()
        scene.rightClickAt(field.x, field.y)
        openMenuLabels(cut, copy, *rowLabels)

        scene.clickOn(isText(cut))
        app.waitForEditorText(note.replace("| 1 | 2 |", "|  | 2 |"))
        assertEquals("1", clipboard.text)
        // Annuler gives the cell back: the cut went through the note's session
        app.ui { app.noteRepository.noteEditorSession.undo(app.bufferId) }
        app.waitForEditorText(note)
    }

    // A part of an item with a menu of its own, as a next lot's row: its menu opens alone there,
    // and the item's menu everywhere else in the item
    @Test
    fun aPartWithItsOwnMenuOpensItInsteadOfTheItemsMenu() {
        val inserted = mutableListOf<String>()
        val edited = mutableListOf<String>()
        val item = CompositionItem.Text(key = "text 0", text = androidx.compose.ui.text.AnnotatedString("dehors"))
        val partScene = TestScene {
            NoteeTheme {
                val menus = androidx.compose.runtime.remember { ItemMenuState() }
                NoteeItemMenu(item = item, onEditInEditor = { edited += it }, menus = menus, depth = 0) {
                    androidx.compose.foundation.layout.Column {
                        androidx.compose.material3.Text("dehors")
                        PaneMenuArea(
                            key = "text 0 part",
                            entries = listOf(NoteeMenuEntry.Action("Insérer") { inserted += "Insérer" }),
                        ) {
                            androidx.compose.material3.Text("dedans")
                        }
                    }
                }
            }
        }
        try {
            partScene.renderFrame()
            val inside = partScene.texts.first { it.first == "dedans" }.second
            partScene.rightClickAt(inside.center.x, inside.center.y)
            // The menus come and go with an animation: the clock moves while each check waits
            runBlocking {
                app.waitUntil("the part's menu alone is open, it shows ${partScene.menuLabels()}") {
                    partScene.clockMillis += 100
                    partScene.popupCount == 1 && partScene.menuLabels() == listOf("Insérer")
                }
            }
            partScene.clickOn(isText("Insérer"))
            assertEquals(listOf("Insérer"), inserted)
            runBlocking {
                app.waitUntil("the part's menu is gone") {
                    partScene.clockMillis += 100
                    partScene.popupCount == 0 && partScene.allBoundsOf(isText("Insérer")).isEmpty()
                }
            }

            val outside = partScene.texts.first { it.first == "dehors" }.second
            partScene.rightClickAt(outside.center.x, outside.center.y)
            runBlocking {
                app.waitUntil("the item's menu alone is open, it shows ${partScene.menuLabels()}") {
                    partScene.clockMillis += 100
                    partScene.popupCount == 1 && partScene.menuLabels() == listOf(editInEditor)
                }
            }
            partScene.clickOn(isText(editInEditor))
            assertEquals(listOf("text 0"), edited)
        } finally {
            partScene.close()
        }
    }

    // A menu closed before it has finished fading in, as when an entry is chosen at once, stays
    // closed. Material's menu dropped its popup at once then, and its animation, cut short, left the
    // menu set to open: the next drawing of the area brought the popup back by itself, with its
    // entries, fading out for as long as the clock stood still, and it took the keys. The scene's
    // clock stands still all along here, so the menu never finishes fading in
    @Test
    fun aMenuClosedWhileItFadesInStaysClosed() {
        val label = mutableStateOf("Effacer")
        val chosen = mutableListOf<String>()
        val item = CompositionItem.Text(key = "text 0", text = AnnotatedString("dehors"))
        val menuScene = TestScene {
            NoteeTheme {
                val menus = remember { ItemMenuState() }
                NoteeItemMenu(item = item, onEditInEditor = {}, menus = menus, depth = 0) {
                    PaneMenuArea(key = "text 0 part", entries = listOf(NoteeMenuEntry.Action(label.value) { chosen += label.value })) {
                        Text("dedans")
                    }
                }
            }
        }
        // A few frames at the same time, with the real time a recomposition needs between them
        fun frames() = repeat(5) { menuScene.renderFrame(); Thread.sleep(20) }
        try {
            menuScene.renderFrame()
            val inside = menuScene.texts.first { it.first == "dedans" }.second
            menuScene.rightClickAt(inside.center.x, inside.center.y)
            runBlocking { app.waitUntil("the menu is open") { menuScene.popupTexts.any { it.first == "Effacer" } } }
            menuScene.clickOn(isText("Effacer"))
            assertEquals(listOf("Effacer"), chosen)
            frames()
            // The area is drawn again with other entries, as a table's cell when its selection ends
            app.ui { label.value = "Remplir" }
            frames()
            assertEquals(0, menuScene.popupCount, "the menu came back by itself, it shows ${menuScene.popupTexts.map { it.first }}")
        } finally {
            menuScene.close()
        }
    }
}
