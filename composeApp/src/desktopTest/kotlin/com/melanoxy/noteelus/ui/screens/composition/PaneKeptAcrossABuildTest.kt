package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.feature.pane.typed
import com.melanoxy.noteelus.ui.components.items.menu.ProvideNoteeContextMenus
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_callout_warning
import com.melanoxy.noteelus.core.resources.composition_field_settings
import com.melanoxy.noteelus.core.resources.composition_field_settings_apply
import com.melanoxy.noteelus.core.resources.composition_menu_callout_type
import com.melanoxy.noteelus.core.resources.composition_menu_title_level
import com.melanoxy.noteelus.core.resources.composition_table_row
import com.melanoxy.noteelus.core.resources.composition_table_row_insert_below
import com.melanoxy.noteelus.core.resources.toolbar_heading_2
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

// What the pane holds open while the editor moves its block: a menu, a field's settings dialog. The
// pane keeps the block, which has moved, and what is chosen then is written where the block is now,
// or nothing is when the block itself changed. The note's exact text is checked at each step
class PaneKeptAcrossABuildTest {

    private val app = EditorTestApp()

    private val scene = TestScene {
        CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(800.dp, 600.dp)) {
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

    private fun label(resource: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(resource) }

    private fun isText(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
    }

    private fun TestScene.menuLabels(): List<String> = popupTexts.map { it.first }.filterNot { it.startsWith("⌘") || it.startsWith("Ctrl+") }

    private suspend fun paneIsBuilt() = app.waitUntil("the pane is built from '${app.editorText}'") {
        app.compositionViewModel.compositionUiState.builtTextStateFlow.value?.text == app.editorText
    }

    // The editor typed in, as a key there: text before the first match of after
    private suspend fun typeInTheEditorBefore(after: String, text: String): String {
        val now = app.editorText
        val at = now.indexOf(after)
        val typed = now.substring(0, at) + text + now.substring(at)
        app.type(typed)
        app.waitForEditorText(typed)
        paneIsBuilt()
        app.settle()
        scene.renderFrame()
        return typed
    }

    private suspend fun waitForTheMenuToGo() = app.waitUntil("the menu is gone") {
        scene.clockMillis += 100
        scene.popupCount == 0
    }

    private suspend fun rightClickOn(text: String) {
        app.waitUntil("'$text' is drawn") { scene.texts.any { it.first == text } }
        val bounds = scene.texts.first { it.first == text }.second
        scene.rightClickAt(bounds.center.x, bounds.center.y)
    }

    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        paneIsBuilt()
    }

    // Waits until a single matching item is emitted; when firstBlock is set, requires the item list of the new build
    private suspend inline fun <reified T : CompositionItem> singleItem(
        what: String,
        firstBlock: String? = null,
        crossinline matches: (T) -> Boolean = { true },
    ): T {
        var found: T? = null
        app.waitUntil(what) {
            val items = app.renderedItems
            val built = firstBlock == null || items.filterIsInstance<CompositionItem.Text>().any { it.text.text == firstBlock }
            val matching = items.filterIsInstance<T>().filter { matches(it) }
            if (built && matching.size == 1) {
                found = matching.single()
                true
            } else {
                false
            }
        }
        return found!!
    }

    private val note = listOf(
        "Avant",
        "",
        "# Titre",
        "",
        "> [!tip] Astuce",
        "> corps",
        "",
        "| a | b |",
        "|---|---|",
        "| 1 | 2 |",
        "| 3 | 4 |",
        "",
        "Après",
    ).joinToString("\n")

    // A menu opened on a title, a callout and a table's row, then the editor typed in above them all:
    // the entry chosen afterwards writes into that block where it is now, and nowhere else
    @Test
    fun aMenuLeftOpenWhileTheEditorMovesItsBlockWritesWhereTheBlockIsNow() = runBlocking {
        val reading = launch(Dispatchers.Default) { app.compositionViewModel.compositionUiState.builtTextStateFlow.collect {} }
        openNote(note)

        // The title's level
        val title = singleItem<CompositionItem.Title>("the pane renders the title")
        rightClickOn("Titre")
        app.waitUntil("the title's menu is open, it shows ${scene.menuLabels()}") { scene.menuLabels().contains(label(Res.string.composition_menu_title_level)) }
        scene.clickOn(isText(label(Res.string.composition_menu_title_level)))
        app.waitUntil("the levels are open, it shows ${scene.menuLabels()}") { scene.menuLabels().contains(label(Res.string.toolbar_heading_2)) }
        var expected = typeInTheEditorBefore("Avant", "Bien ")
        assertSame(title, singleItem<CompositionItem.Title>("the pane keeps the title after the edit", firstBlock = "Bien Avant"), "the pane keeps the title, which has moved")
        app.waitUntil("the levels are still open, it shows ${scene.menuLabels()}") { scene.menuLabels().contains(label(Res.string.toolbar_heading_2)) }
        scene.clickOn(isText(label(Res.string.toolbar_heading_2)))
        expected = expected.replace("# Titre", "## Titre")
        app.waitForEditorText(expected)
        waitForTheMenuToGo()

        // The callout's type
        rightClickOn("corps")
        app.waitUntil("the callout's menu is open, it shows ${scene.menuLabels()}") { scene.menuLabels().contains(label(Res.string.composition_menu_callout_type)) }
        scene.clickOn(isText(label(Res.string.composition_menu_callout_type)))
        app.waitUntil("the types are open, it shows ${scene.menuLabels()}") { scene.menuLabels().contains(label(Res.string.composition_callout_warning)) }
        expected = typeInTheEditorBefore("Bien", "Très ")
        app.waitUntil("the types are still open, it shows ${scene.menuLabels()}") { scene.menuLabels().contains(label(Res.string.composition_callout_warning)) }
        scene.clickOn(isText(label(Res.string.composition_callout_warning)))
        expected = expected.replace("> [!tip] Astuce", "> [!warning] Astuce")
        app.waitForEditorText(expected)
        waitForTheMenuToGo()

        // A row of the table: a row inserted under the one the menu was opened on
        val table = singleItem<CompositionItem.Table>("the pane renders the table", firstBlock = "Très Bien Avant")
        rightClickOn("3")
        app.waitUntil("the cell's menu is open, it shows ${scene.menuLabels()}") { scene.menuLabels().contains(label(Res.string.composition_table_row)) }
        scene.clickOn(isText(label(Res.string.composition_table_row)))
        app.waitUntil("the row's entries are open, it shows ${scene.menuLabels()}") { scene.menuLabels().contains(label(Res.string.composition_table_row_insert_below)) }
        expected = typeInTheEditorBefore("Très", "Vraiment ")
        assertSame(table, singleItem<CompositionItem.Table>("the pane keeps the table after the edit", firstBlock = "Vraiment Très Bien Avant"), "the pane keeps the table, which has moved")
        app.waitUntil("the row's entries are still open, it shows ${scene.menuLabels()}") { scene.menuLabels().contains(label(Res.string.composition_table_row_insert_below)) }
        scene.clickOn(isText(label(Res.string.composition_table_row_insert_below)))
        expected = expected.replace("| 3 | 4 |\n", "| 3 | 4 |\n|  |  |\n")
        app.waitForEditorText(expected)
        waitForTheMenuToGo()
        app.settle()
        assertEquals(expected, app.editorText)
        reading.cancel()
    }

    // A field's settings dialog left open while the editor moves the field: Valider writes the label
    // where the field is now. Opened again, then the field's own line changed in the editor: Valider
    // writes nothing over what the editor wrote
    @Test
    fun aFieldsSettingsDialogLeftOpenWritesWhereTheFieldIsNowAndNeverOverItsChangedLine() = runBlocking {
        val reading = launch(Dispatchers.Default) { app.compositionViewModel.compositionUiState.builtTextStateFlow.collect {} }
        openNote("Avant\n\n::var[Budget]{budget=Paul}\n\nAprès")
        val settings = label(Res.string.composition_field_settings)
        val apply = label(Res.string.composition_field_settings_apply)
        suspend fun openTheDialogAndType() {
            rightClickOn("BUDGET :")
            app.waitUntil("the field's menu offers its settings") { scene.popupTexts.any { it.first == settings } }
            scene.clickOn(isText(settings))
            app.waitUntil("the dialog is open") { scene.textFields.any { it.first == "budget" } }
            repeat(3) { scene.clockMillis += 1_000; scene.renderFrame(); Thread.sleep(30) }
            scene.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText)?.text == "Budget" }
            app.waitUntil("the label field has the focus") { scene.focusedFieldText == "Budget" }
            scene.typeText("!")
            app.waitUntil("the label is typed") { scene.focusedFieldText == "Budget!" || scene.focusedFieldText == "!Budget" }
        }

        openTheDialogAndType()
        val typed = scene.focusedFieldText!!
        val field = singleItem<CompositionItem.Variable>("the pane renders the variable")
        var expected = typeInTheEditorBefore("Avant", "Bien ")
        assertSame(field, singleItem<CompositionItem.Variable>("the pane keeps the variable after the edit", firstBlock = "Bien Avant"), "the pane keeps the field, which has moved")
        scene.clickOn(isText(apply))
        repeat(3) { scene.clockMillis += 1_000; scene.renderFrame(); Thread.sleep(30) }
        expected = expected.replace("[Budget]", "[$typed]")
        app.waitForEditorText(expected)
        app.waitUntil("the dialog is gone") {
            scene.clockMillis += 100
            scene.renderFrame()
            scene.textFields.none { it.first == "budget" }
        }

        // Its own line changed: the value typed in the editor
        app.waitUntil("the field shows its new label") {
            scene.clockMillis += 100
            scene.renderFrame()
            scene.texts.any { it.first == typed }
        }
        rightClickOn("BUDGET :")
        app.waitUntil("the field's menu offers its settings") { scene.popupTexts.any { it.first == settings } }
        scene.clickOn(isText(settings))
        app.waitUntil("the dialog is open") { scene.textFields.any { it.first == "budget" } }
        repeat(3) { scene.clockMillis += 1_000; scene.renderFrame(); Thread.sleep(30) }
        scene.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText)?.text == typed }
        app.waitUntil("the label field has the focus") { scene.focusedFieldText == typed }
        scene.typeText("?")
        app.waitUntil("the label is typed") { scene.focusedFieldText != typed }
        expected = typeInTheEditorBefore("Paul", "Jean ")
        scene.clickOn(isText(apply))
        repeat(3) { scene.clockMillis += 1_000; scene.renderFrame(); Thread.sleep(30) }
        app.settle()
        assertEquals(expected, app.editorText)
        reading.cancel()
    }

    // A text of the pane that keeps the focus while the editor moves it, as Drive or another window
    // would: the pane keeps it, and the next key typed in it, with no click before, goes where its
    // line is now, in a paragraph and in an item of a list
    @Test
    fun aTextThatKeepsTheFocusWhileTheEditorMovesItWritesItsNextKeyWhereItIsNow() = runBlocking {
        val reading = launch(Dispatchers.Default) { app.compositionViewModel.compositionUiState.builtTextStateFlow.collect {} }
        openNote("Avant\n\nUn paragraphe\n\n- pain\n- lait\n\nAprès")

        suspend fun focus(text: String) {
            app.waitUntil("'$text' is drawn") { scene.texts.any { it.first == text } }
            val bounds = scene.texts.first { it.first == text }.second
            scene.clickAt(bounds.right - 1f, bounds.center.y)
            app.waitUntil("'$text' has the focus") { scene.focusedFieldText == text }
        }

        focus("Un paragraphe")
        val paragraph = singleItem<CompositionItem.Text>("the pane renders the paragraph") { it.text.text == "Un paragraphe" }
        var expected = typeInTheEditorBefore("Avant", "Bien ")
        assertSame(paragraph, singleItem<CompositionItem.Text>("the pane keeps the paragraph after the edit", firstBlock = "Bien Avant") { it.text.text == "Un paragraphe" })
        scene.typeText("!")
        expected = expected.replace("Un paragraphe", "Un paragraphe!")
        app.waitForEditorText(expected)
        // And again once the editor has moved it a second time, the pane having kept it
        expected = typeInTheEditorBefore("Bien", "Très ")
        scene.typeText("?")
        expected = expected.replace("Un paragraphe!", "Un paragraphe!?")
        app.waitForEditorText(expected)

        focus("lait")
        val list = singleItem<CompositionItem.ItemList>("the pane renders the list", firstBlock = "Très Bien Avant")
        expected = typeInTheEditorBefore("Très", "Vraiment ")
        assertSame(list, singleItem<CompositionItem.ItemList>("the pane keeps the list after the edit", firstBlock = "Vraiment Très Bien Avant"))
        scene.typeText("s")
        expected = expected.replace("- lait", "- laits")
        app.waitForEditorText(expected)
        app.settle()
        assertEquals(expected, app.editorText)
        reading.cancel()
    }

    // A list changed in the editor is built again, and each of its items with it: the box of an item
    // whose own line did not change then ticks it where it is now, not where the old list had it
    @Test
    fun aBoxOfAListChangedInTheEditorTicksItsItemWhereItIsNow() = runBlocking {
        val reading = launch(Dispatchers.Default) { app.compositionViewModel.compositionUiState.builtTextStateFlow.collect {} }
        openNote("Avant\n\n- [ ] pain\n- [ ] lait\n\nAprès")
        app.waitUntil("the boxes are drawn") { scene.toggles.size == 2 }
        val changed = typeInTheEditorBefore("\n- [ ] lait", " frais")
        app.waitUntil("the boxes are drawn again") {
            scene.renderFrame()
            scene.toggles.size == 2 && scene.texts.any { it.first == "pain frais" }
        }
        val box = scene.toggles[1].second
        scene.clickAt(box.x, box.y)
        app.waitForEditorText(changed.replace("- [ ] lait", "- [x] lait"))
        reading.cancel()
    }
}
