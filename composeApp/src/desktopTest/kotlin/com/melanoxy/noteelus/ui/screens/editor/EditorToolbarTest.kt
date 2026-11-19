package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.notee.format.TextAndSelection
import com.melanoxy.noteelus.notee.format.TextColor
import com.melanoxy.noteelus.notee.format.clearFormatting
import com.melanoxy.noteelus.notee.format.insertField
import com.melanoxy.noteelus.notee.format.insertGraph
import com.melanoxy.noteelus.notee.format.insertMap
import com.melanoxy.noteelus.notee.format.insertTableOrRow
import com.melanoxy.noteelus.notee.format.setHeading
import com.melanoxy.noteelus.notee.format.toggleBold
import com.melanoxy.noteelus.notee.format.toggleCheckbox
import com.melanoxy.noteelus.notee.format.toggleCode
import com.melanoxy.noteelus.notee.format.toggleDetailsSection
import com.melanoxy.noteelus.notee.format.toggleHighlight
import com.melanoxy.noteelus.notee.format.toggleItalic
import com.melanoxy.noteelus.notee.format.toggleQuote
import com.melanoxy.noteelus.notee.format.toggleStrikethrough
import com.melanoxy.noteelus.notee.format.toggleTextColor
import com.melanoxy.noteelus.notee.format.toggleUnderline
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.toolbar_blockquote
import noteelus.composeapp.generated.resources.toolbar_bold
import noteelus.composeapp.generated.resources.toolbar_checkbox
import noteelus.composeapp.generated.resources.toolbar_code
import noteelus.composeapp.generated.resources.toolbar_collapsed_section
import noteelus.composeapp.generated.resources.toolbar_color_blue
import noteelus.composeapp.generated.resources.toolbar_color_green
import noteelus.composeapp.generated.resources.toolbar_color_red
import noteelus.composeapp.generated.resources.toolbar_field
import noteelus.composeapp.generated.resources.toolbar_graph
import noteelus.composeapp.generated.resources.toolbar_map
import noteelus.composeapp.generated.resources.toolbar_heading_1
import noteelus.composeapp.generated.resources.toolbar_heading_2
import noteelus.composeapp.generated.resources.toolbar_heading_3
import noteelus.composeapp.generated.resources.toolbar_heading_normal
import noteelus.composeapp.generated.resources.toolbar_highlight
import noteelus.composeapp.generated.resources.toolbar_italic
import noteelus.composeapp.generated.resources.toolbar_join_file
import noteelus.composeapp.generated.resources.toolbar_link
import noteelus.composeapp.generated.resources.toolbar_note_link
import noteelus.composeapp.generated.resources.toolbar_media
import noteelus.composeapp.generated.resources.toolbar_redo
import noteelus.composeapp.generated.resources.toolbar_remove_syntax
import noteelus.composeapp.generated.resources.toolbar_strikethrough
import noteelus.composeapp.generated.resources.toolbar_table
import noteelus.composeapp.generated.resources.toolbar_underline
import noteelus.composeapp.generated.resources.toolbar_undo
import org.jetbrains.compose.resources.StringResource
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

// The buttons of the editor's toolbar and the entries of its menus
class EditorToolbarTest {

    private val app = EditorTestApp()
    private val realLocale = Locale.getDefault()

    @BeforeTest
    fun inEnglish() {
        Locale.setDefault(Locale.US)
    }

    @AfterTest
    fun restore() {
        app.close()
        Locale.setDefault(realLocale)
    }

    // No button says it is coming soon: Fichier joint opens the picker. Media and Lier une note open
    // a dialog, Undo and Redo with nothing to undo or redo do nothing, and the others write in the note
    @Test
    fun noButtonSaysItIsComingSoon() = runBlocking {
        val toolbarItems = app.editorViewModel.editorUiState.toolbarItemList.value
        val actions = toolbarItems.mapNotNull { it.action } +
                toolbarItems.flatMap { it.dropdownItems.orEmpty() }.map { it.action }

        actions.forEach { app.ui(it) }
        app.settle()

        app.waitUntil("Media and Lier une note open their dialogs") { app.noteeManager.dialogs.size == 2 }
        assertEquals(emptyList(), app.noteeManager.snackbars.map { it.toTextString() })
    }

    // Titre moyen on a Grand titre adds a single #, as a key would. Right after keys, it is still a
    // step of its own: one Undo takes back the choice and keeps what was typed
    @Test
    fun aChoiceThatAddsOneLetterIsAStepOfItsOwn() = runBlocking {
        val toolbarItems = app.editorViewModel.editorUiState.toolbarItemList.value
        val mediumTitle = toolbarItems.flatMap { it.dropdownItems.orEmpty() }
            .single { it.labelResourceId == Res.string.toolbar_heading_2 }.action
        val undo = toolbarItems.single { it.labelResourceId == Res.string.toolbar_undo }.action!!
        app.type("# alpha")

        app.ui {
            app.composedEditorField()("# alphax")
            mediumTitle()
        }
        app.waitForEditorText("## alphax")
        app.ui(undo)

        app.waitForEditorText("# alphax")
    }

    // A note, the selection in it, and the function the button must run on them
    private class Case(val text: String, val selection: TextRange, val function: (TextAndSelection) -> TextAndSelection)

    // Each button and each entry of a menu runs its own function, with the words it writes in the
    // language of the app. Each note here is one the function changes, so that another function
    // would give another text or selection
    @Test
    fun eachButtonRunsItsOwnFunction() = runBlocking {
        val word = TextRange(6, 10) // "beta" in "alpha beta"
        val cases = mapOf<StringResource, Case>(
            Res.string.toolbar_bold to Case("alpha beta", word, TextAndSelection::toggleBold),
            Res.string.toolbar_italic to Case("alpha beta", word, TextAndSelection::toggleItalic),
            Res.string.toolbar_underline to Case("alpha beta", word, TextAndSelection::toggleUnderline),
            Res.string.toolbar_strikethrough to Case("alpha beta", word, TextAndSelection::toggleStrikethrough),
            Res.string.toolbar_remove_syntax to Case("**alpha** beta", TextRange(10, 14), TextAndSelection::clearFormatting),
            Res.string.toolbar_color_red to Case("alpha beta", word) { it.toggleTextColor(TextColor.Red) },
            Res.string.toolbar_color_green to Case("alpha beta", word) { it.toggleTextColor(TextColor.Green) },
            Res.string.toolbar_color_blue to Case("alpha beta", word) { it.toggleTextColor(TextColor.Blue) },
            Res.string.toolbar_highlight to Case("alpha beta", word, TextAndSelection::toggleHighlight),
            Res.string.toolbar_heading_1 to Case("alpha beta", word) { it.setHeading(1) },
            Res.string.toolbar_heading_2 to Case("alpha beta", word) { it.setHeading(2) },
            Res.string.toolbar_heading_3 to Case("alpha beta", word) { it.setHeading(3) },
            Res.string.toolbar_heading_normal to Case("## alpha beta", TextRange(9, 13)) { it.setHeading(0) },
            Res.string.toolbar_blockquote to Case("alpha beta", word, TextAndSelection::toggleQuote),
            Res.string.toolbar_checkbox to Case("alpha beta", word, TextAndSelection::toggleCheckbox),
            Res.string.toolbar_collapsed_section to Case("alpha beta", word) { it.toggleDetailsSection("Title") },
            Res.string.toolbar_code to Case("alpha beta", word, TextAndSelection::toggleCode),
            Res.string.toolbar_graph to Case("alpha beta", word) { it.insertGraph("Title") },
            Res.string.toolbar_map to Case("alpha beta", word) { it.insertMap("Title") },
            Res.string.toolbar_table to Case("alpha beta", word) { it.insertTableOrRow("Column 1", "Column 2") },
            Res.string.toolbar_field to Case("alpha beta", word) { it.insertField("Label", "field") },
        )
        val toolbarItems = app.editorViewModel.editorUiState.toolbarItemList.value
        val actions = toolbarItems.filter { it.action != null }.associate { it.labelResourceId!! to it.action!! } +
                toolbarItems.flatMap { it.dropdownItems.orEmpty() }.associate { it.labelResourceId to it.action }
        val notFormatting = setOf(
            Res.string.toolbar_undo, Res.string.toolbar_redo, Res.string.toolbar_media, Res.string.toolbar_join_file,
            // Its picker and the line it writes are NoteLinkTest's
            Res.string.toolbar_note_link,
            // It opens the link field, which LinkFieldTest types in
            Res.string.toolbar_link,
        )
        assertEquals(actions.keys - notFormatting, cases.keys, "A button has no case, or a case no button")

        cases.forEach { (label, case) ->
            val before = TextAndSelection(case.text, case.selection)
            val expected = case.function(before)
            assertNotEquals(before, expected, "The note of $label is one its function leaves as it is")
            app.type(case.text)
            app.select(case.selection)
            app.waitUntil("the note is '${case.text}' with ${case.selection} selected") {
                app.editorText == case.text && app.selection == case.selection
            }

            app.ui(actions.getValue(label))

            app.waitUntil("$label gives '${expected.text}', the note is '${app.editorText}'") {
                app.editorText == expected.text
            }
            assertEquals(expected.selection, app.selection, "$label")
        }
    }
}
