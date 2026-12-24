package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.core.notee.NoteeShownValue
import com.melanoxy.noteelus.core.notee.format.TextAndSelection
import com.melanoxy.noteelus.core.notee.format.toggleBold
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.feature.editor.composition.NoteePaneTextWriter
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.feature.pane.NoteePaneBlock
import com.melanoxy.noteelus.feature.pane.NoteeShownWritten
import com.melanoxy.noteelus.ui.screens.editor.EDITOR_FIRST_LINE_X
import com.melanoxy.noteelus.ui.screens.editor.EDITOR_FIRST_LINE_Y
import com.melanoxy.noteelus.feature.editor.EditorScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.toolbar_blockquote
import com.melanoxy.noteelus.core.resources.toolbar_checkbox
import com.melanoxy.noteelus.core.resources.toolbar_code
import com.melanoxy.noteelus.core.resources.toolbar_collapsed_section
import com.melanoxy.noteelus.core.resources.toolbar_field
import com.melanoxy.noteelus.core.resources.toolbar_graph
import com.melanoxy.noteelus.core.resources.toolbar_heading_2
import com.melanoxy.noteelus.core.resources.toolbar_heading_normal
import com.melanoxy.noteelus.core.resources.toolbar_text_size
import com.melanoxy.noteelus.core.resources.toolbar_bold
import com.melanoxy.noteelus.core.resources.toolbar_color_red
import com.melanoxy.noteelus.core.resources.toolbar_highlight
import com.melanoxy.noteelus.core.resources.toolbar_italic
import com.melanoxy.noteelus.core.resources.toolbar_remove_syntax
import com.melanoxy.noteelus.core.resources.toolbar_strikethrough
import com.melanoxy.noteelus.core.resources.toolbar_table
import com.melanoxy.noteelus.core.resources.toolbar_text_color
import com.melanoxy.noteelus.core.resources.toolbar_underline
import com.melanoxy.noteelus.core.resources.toolbar_word_column_1
import com.melanoxy.noteelus.core.resources.toolbar_word_column_2
import com.melanoxy.noteelus.core.resources.toolbar_word_field_name
import com.melanoxy.noteelus.core.resources.toolbar_word_label
import com.melanoxy.noteelus.core.resources.toolbar_word_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The toolbar's marks and their keys on the text selected in the rendered pane, and its block buttons
// with the focus in the pane (docs/design/pane-editable.md, lot 6k). The editor and its toolbar are
// above the pane, as on a desktop
class PaneFormattingTest {

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession

    private val platformUriHandler = object : UriHandler {
        override fun openUri(uri: String) {}
    }

    private val scene = TestScene {
        CompositionLocalProvider(
            LocalUriHandler provides platformUriHandler,
            LocalAppConfiguration provides AppConfiguration(800.dp, 600.dp),
        ) {
            NoteeTheme {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxWidth().height(EDITOR_HEIGHT.dp)) {
                        EditorScreen(
                            editorUiState = app.editorViewModel.editorUiState,
                            onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                            onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed,
                        )
                    }
                    Box(Modifier.fillMaxSize()) {
                        CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
                    }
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
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
    }

    private val field get() = scene.focusedFieldText

    private suspend fun waitForField(text: String) {
        app.waitUntil("the text with the focus shows '$text', it shows '$field'") { field == text }
    }

    // The texts of the pane, under the editor
    private fun paneTexts() = scene.texts.filter { it.second.top >= EDITOR_HEIGHT }

    // A click at the end of the pane's text that shows this, which then has the focus
    private suspend fun focusThePaneText(shown: String) {
        // It has the focus already, after a block button
        if (field == shown && session.paneFocus != null) return
        app.waitUntil("'$shown' is drawn in the pane") { paneTexts().any { it.first == shown } }
        val bounds = paneTexts().first { it.first == shown }.second
        scene.clickAt(bounds.right - 2, bounds.bottom - 4)
        waitForField(shown)
        app.waitUntil("the pane has the focus") { session.paneFocus != null }
    }

    // A selection that cuts a value is taken out of it, as a drag of the mouse would be
    private suspend fun select(start: Int, end: Int, selected: TextRange = TextRange(start, end)) {
        scene.selectInFocusedField(start, end)
        scene.renderFrame()
        app.waitUntil("the field selects $selected, it selects ${scene.focusedFieldSelection}") {
            scene.focusedFieldSelection == selected
        }
    }

    // A button of the toolbar, or an entry of one of its menus, as its click does
    private suspend fun clickToolbar(label: StringResource, entry: StringResource? = null) {
        val items = app.editorViewModel.editorUiState.toolbarItemList.value
        val item = items.first { it.labelResourceId == label }
        app.ui {
            if (entry == null) item.action!!() else item.dropdownItems!!.first { it.labelResourceId == entry }.action()
        }
    }

    private fun pressWithCommand(key: Key) {
        scene.pressKey(key, withCommandKey = true)
        scene.renderFrame()
    }

    // Annuler, and the pane reads the note it gives back before the next key, as it does well
    // before a person's next key
    private suspend fun undo(note: String) {
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText(note)
        app.waitUntil("the pane reads the note again") {
            app.renderedItems.firstOrNull()?.let { app.compositionViewModel.placeAfter(it.key)?.text } == note
        }
        app.settle()
    }

    // Whether the field that has the focus draws its text from start until end in bold
    private fun isDrawnBold(start: Int, end: Int) = scene.focusedFieldStyledText?.spanStyles.orEmpty().any {
        it.item.fontWeight == FontWeight.Bold && it.start <= start && it.end >= end
    }

    // ---- THE BUTTONS ON THE SCREEN ----

    // The real button: the click leaves the focus and the selection in the pane, the look changes at
    // once, and the next key types over the same words, in bold
    @Test
    fun theBoldButtonMarksThePanesSelectionAndKeepsIt() = runBlocking {
        openNote("alpha beta gamma")
        focusThePaneText("alpha beta gamma")
        select(6, 10)
        val bold = getString(Res.string.toolbar_bold)
        scene.clickOn { node -> node.isLabelled(bold) }
        app.waitForEditorText("alpha **beta** gamma")
        waitForField("alpha beta gamma")
        assertEquals(TextRange(6, 10), scene.focusedFieldSelection)
        app.waitUntil("the field draws beta in bold") { isDrawnBold(6, 10) }
        undo("alpha beta gamma")

        // A key, Cmd+B on the word at the caret, a key: each one is written on what is before it, so
        // the bold stays, and each is a step of its own
        select(8, 8)
        scene.typeText("y")
        app.waitForEditorText("alpha beyta gamma")
        pressWithCommand(Key.B)
        scene.typeText("x")
        app.waitForEditorText("alpha **beyxta** gamma")
        waitForField("alpha beyxta gamma")
        undo("alpha **beyta** gamma")
        undo("alpha beyta gamma")
        undo("alpha beta gamma")
    }

    // A menu of the toolbar is a popup that takes no focus: the pane keeps it
    @Test
    fun aColourOfTheMenuGoesAroundThePanesSelection() = runBlocking {
        openNote("alpha beta gamma")
        focusThePaneText("alpha beta gamma")
        select(6, 16)
        val colour = getString(Res.string.toolbar_text_color)
        scene.clickOn { node -> node.isLabelled(colour) }
        scene.renderFrame()
        val red = getString(Res.string.toolbar_color_red)
        val isRed: (SemanticsNode) -> Boolean = { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == red } == true }
        app.waitUntil("the menu shows '$red'") { scene.boundsOf(isRed) != null }
        scene.clickOn(isRed)
        app.waitForEditorText("alpha :red[beta gamma]")
        waitForField("alpha beta gamma")
        assertEquals(TextRange(6, 16), scene.focusedFieldSelection)
        undo("alpha beta gamma")
    }

    // ---- EACH MARK, EACH KEY ----

    @Test
    fun eachMarkAndEachKeyActsOnThePanesSelectionInOneStep() = runBlocking {
        openNote("alpha beta gamma")
        focusThePaneText("alpha beta gamma")
        val marks = listOf<Pair<suspend () -> Unit, String>>(
            suspend { clickToolbar(Res.string.toolbar_italic) } to "alpha *beta* gamma",
            suspend { clickToolbar(Res.string.toolbar_underline) } to "alpha :u[beta] gamma",
            suspend { clickToolbar(Res.string.toolbar_strikethrough) } to "alpha ~~beta~~ gamma",
            suspend { clickToolbar(Res.string.toolbar_highlight) } to "alpha :hl[beta] gamma",
            suspend { clickToolbar(Res.string.toolbar_text_color, Res.string.toolbar_color_red) } to "alpha :red[beta] gamma",
            suspend { pressWithCommand(Key.B) } to "alpha **beta** gamma",
            suspend { pressWithCommand(Key.I) } to "alpha *beta* gamma",
            suspend { pressWithCommand(Key.U) } to "alpha :u[beta] gamma",
        )
        marks.forEach { (act, written) ->
            select(6, 10)
            act()
            app.waitForEditorText(written)
            waitForField("alpha beta gamma")
            assertEquals(TextRange(6, 10), scene.focusedFieldSelection, "after $written")
            undo("alpha beta gamma")
        }
        // Clear takes out every mark of the selection, and Annuler puts them back
        select(6, 10)
        pressWithCommand(Key.B)
        app.waitForEditorText("alpha **beta** gamma")
        clickToolbar(Res.string.toolbar_remove_syntax)
        app.waitForEditorText("alpha beta gamma")
        undo("alpha **beta** gamma")
    }

    @Test
    fun aCaretActsOnTheWordItIsInAndAValueIsTakenWhole() = runBlocking {
        val budget = "::var[Budget]{budget=80}"
        openNote("$budget\n\nSur \$budget €, il reste")
        focusThePaneText("Sur 80 €, il reste")
        // The caret in « reste »
        select(14, 14)
        pressWithCommand(Key.B)
        app.waitForEditorText("$budget\n\nSur \$budget €, il **reste**")
        undo("$budget\n\nSur \$budget €, il reste")
        // Only the 0 of 80 selected: the value goes in the marks whole
        select(5, 6, selected = TextRange(4, 6))
        pressWithCommand(Key.I)
        app.waitForEditorText("$budget\n\nSur *\$budget* €, il reste")
        waitForField("Sur 80 €, il reste")
        undo("$budget\n\nSur \$budget €, il reste")
    }

    // ---- EACH KIND OF TEXT ----

    @Test
    fun aTitleAnItemAQuoteAndACalloutAreFormattedInTheirText() = runBlocking {
        val note = "# Courses\n\n- pain\n\n> lait\n\n> [!tip] Sacs\n> oeufs"
        openNote(note)
        val steps = listOf(
            "Courses" to "# **Courses**\n\n- pain\n\n> lait\n\n> [!tip] Sacs\n> oeufs",
            "pain" to "# Courses\n\n- **pain**\n\n> lait\n\n> [!tip] Sacs\n> oeufs",
            "lait" to "# Courses\n\n- pain\n\n> **lait**\n\n> [!tip] Sacs\n> oeufs",
            "Sacs" to "# Courses\n\n- pain\n\n> lait\n\n> [!tip] **Sacs**\n> oeufs",
            "oeufs" to "# Courses\n\n- pain\n\n> lait\n\n> [!tip] Sacs\n> **oeufs**",
        )
        steps.forEach { (shown, written) ->
            focusThePaneText(shown)
            select(0, shown.length)
            pressWithCommand(Key.B)
            app.waitForEditorText(written)
            waitForField(shown)
            undo(note)
        }
        // Clear in a title takes out its marks, never its #
        focusThePaneText("Courses")
        select(0, 7)
        pressWithCommand(Key.I)
        app.waitForEditorText("# *Courses*\n\n- pain\n\n> lait\n\n> [!tip] Sacs\n> oeufs")
        clickToolbar(Res.string.toolbar_remove_syntax)
        app.waitForEditorText(note)
    }

    @Test
    fun codeIsNeverFormatted() = runBlocking {
        openNote("```\nabc\n```")
        focusThePaneText("abc")
        select(0, 3)
        pressWithCommand(Key.B)
        clickToolbar(Res.string.toolbar_bold)
        app.settle()
        assertEquals("```\nabc\n```", app.editorText)
        assertEquals("abc", field)
    }

    @Test
    fun aCellIsFormattedInItsOwnTextAndShowsItsMarks() = runBlocking {
        val note = "| a | b |\n|---|---|\n| Total | 2 |"
        openNote(note)
        app.waitUntil("the cell is drawn") { paneTexts().any { it.first == "Total" } }
        val cell = paneTexts().first { it.first == "Total" }.second
        scene.clickAt(cell.center.x, cell.center.y)
        waitForField("Total")
        select(0, 5)
        clickToolbar(Res.string.toolbar_bold)
        app.waitForEditorText("| a | b |\n|---|---|\n| **Total** | 2 |")
        waitForField("**Total**")
        assertEquals(TextRange(2, 7), scene.focusedFieldSelection)
        // A key types on what was formatted, in a step of its own
        scene.typeText("!")
        app.waitForEditorText("| a | b |\n|---|---|\n| **!** | 2 |")
        undo("| a | b |\n|---|---|\n| **Total** | 2 |")
        undo(note)
    }

    // ---- THE BLOCK BUTTONS ----

    @Test
    fun aBlockButtonInsertsAfterTheBlockThatHasTheFocus() = runBlocking {
        openNote("- a\n- b\n\nfin")
        focusThePaneText("a")
        clickToolbar(Res.string.toolbar_blockquote)
        // After the whole list, a blank line on each side
        app.waitUntil("a quote is written after the list, the note is '${app.editorText}'") {
            app.editorText.startsWith("- a\n- b\n\n>") && app.editorText.endsWith("\n\nfin")
        }
        val withQuote = app.editorText
        undo("- a\n- b\n\nfin")
        // A button with words to type over, read in the app's language first
        focusThePaneText("fin")
        clickToolbar(Res.string.toolbar_table)
        app.waitUntil("a table is written after the last paragraph, the note is '${app.editorText}'") {
            app.editorText.startsWith("- a\n- b\n\nfin\n\n|")
        }
        undo("- a\n- b\n\nfin")
        assertTrue(withQuote.length > "- a\n- b\n\nfin".length)

        // With the focus in the editor, the toolbar acts there again
        scene.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        app.waitUntil("the editor has the focus, the pane's is ${session.paneFocus}, the field shows '$field'") {
            session.paneFocus == null && field == "- a\n- b\n\nfin"
        }
        app.select(TextRange(14, 17))
        app.settle()
        clickToolbar(Res.string.toolbar_bold)
        app.waitForEditorText("- a\n- b\n\n**fin**")
    }

    // Each block button, its words in the app's language: what the toolbar writes on an empty line,
    // after the whole list whose item has the focus, a blank line on each side
    @Test
    fun eachBlockButtonWritesItsBlockAfterTheList() = runBlocking {
        val note = "- a\n- b\n\nfin"
        openNote(note)
        eachBlockButton().forEach { (button, entry, block) ->
            focusThePaneText("b")
            clickToolbar(button, entry)
            app.waitForEditorText("- a\n- b\n\n$block\n\nfin")
            undo(note)
        }
        // Normal text has no block to write
        focusThePaneText("b")
        clickToolbar(Res.string.toolbar_text_size, Res.string.toolbar_heading_normal)
        app.settle()
        assertEquals(note, app.editorText)
    }

    // A new paragraph is an empty line: each block button writes its block there, as on an empty
    // line of the editor, and nothing else
    @Test
    fun eachBlockButtonWritesInANewEmptyParagraph() = runBlocking {
        val note = "# Courses\n\nFin"
        val opened = "# Courses\n\n\n\nFin"
        openNote(note)
        eachBlockButton().forEach { (button, entry, block) ->
            focusThePaneText("Courses")
            scene.pressKey(Key.Enter)
            scene.renderFrame()
            app.waitForEditorText(opened)
            app.waitUntil("the new paragraph has the focus") { field == "" && session.paneFocus != null }
            clickToolbar(button, entry)
            app.waitForEditorText("# Courses\n\n$block\n\nFin")
            undo(opened)
            undo(note)
        }
    }

    // The paragraph below the last block is not in the note yet: the block goes after the last part
    @Test
    fun aBlockButtonInTheParagraphBelowTheLastBlockWritesAfterIt() = runBlocking {
        openNote("# Courses\n\nFin")
        app.waitUntil("the note is drawn") { paneTexts().any { it.first == "Fin" } }
        scene.clickAt(400f, 560f)
        app.waitUntil("the paragraph below the last block has the focus") { field == "" && session.paneFocus != null }
        clickToolbar(Res.string.toolbar_blockquote)
        app.waitUntil("a quote is written after the last paragraph, the note is '${app.editorText}'") {
            app.editorText.startsWith("# Courses\n\nFin\n\n>")
        }
        undo("# Courses\n\nFin")
    }

    // A colour or an underline would rename a column, and the formulas that read it by its name
    // would read it no more: only the marks that keep the name are written in a header
    @Test
    fun aHeaderTakesOnlyTheMarksThatKeepItsName() = runBlocking {
        val note = "| prix | b |\n|---|---|\n| 1 | 2 |"
        openNote(note)
        app.waitUntil("the header is drawn") { paneTexts().any { it.first == "prix" } }
        val header = paneTexts().first { it.first == "prix" }.second
        scene.clickAt(header.center.x, header.center.y)
        waitForField("prix")
        select(0, 4)
        clickToolbar(Res.string.toolbar_text_color, Res.string.toolbar_color_red)
        pressWithCommand(Key.U)
        app.settle()
        assertEquals(note, app.editorText)
        pressWithCommand(Key.B)
        app.waitForEditorText("| **prix** | b |\n|---|---|\n| 1 | 2 |")
    }

    // What was typed in a cell and the mark put on it after are two steps of Annuler
    @Test
    fun aMarkInACellIsAStepOfItsOwnAfterItsKeys() = runBlocking {
        val note = "| a | b |\n|---|---|\n| Total | 2 |"
        openNote(note)
        app.waitUntil("the cell is drawn") { paneTexts().any { it.first == "Total" } }
        val cell = paneTexts().first { it.first == "Total" }.second
        scene.clickAt(cell.center.x, cell.center.y)
        waitForField("Total")
        select(5, 5)
        scene.typeText("s")
        app.waitForEditorText("| a | b |\n|---|---|\n| Totals | 2 |")
        pressWithCommand(Key.B)
        app.waitForEditorText("| a | b |\n|---|---|\n| **Totals** | 2 |")
        undo("| a | b |\n|---|---|\n| Totals | 2 |")
        undo(note)
    }

    // A format seen on a text the note no longer shows, as a value changed meanwhile, writes nothing
    @Test
    fun aFormatOnATextTheNoteNoLongerShowsWritesNothing() = runBlocking {
        openNote("alpha beta")
        val writer = NoteePaneTextWriter(session)
        var result: NoteeShownWritten? = null
        app.ui {
            result = writer.format(
                app.bufferId, kind = null, NoteePaneBlock(0, "alpha beta"), "alpha beto", TextRange(6, 10),
                TextAndSelection::toggleBold, valueOf = { NoteeShownValue(it, isChip = false) }, styled = { AnnotatedString(it) },
            )
        }
        assertEquals(NoteeShownWritten.Stale, result)
        app.settle()
        assertEquals("alpha beta", app.editorText)
    }

    // A text that leaves the screen with the focus gives the toolbar back to the editor
    @Test
    fun aTextThatLeavesTheScreenGivesTheToolbarBack() = runBlocking {
        openNote("alpha\n\nbeta")
        focusThePaneText("beta")
        app.ui { session.edit(app.bufferId) { TextFieldValue("alpha") } }
        app.waitForEditorText("alpha")
        app.waitUntil("beta is no longer drawn") { paneTexts().none { it.first == "beta" } }
        app.settle()
        assertEquals(null, session.paneFocus)
    }

    // Each block button, its menu entry, and what it writes on an empty line, its words in the
    // app's language
    private suspend fun eachBlockButton(): List<Triple<StringResource, StringResource?, String>> {
        val title = getString(Res.string.toolbar_word_title)
        val column1 = getString(Res.string.toolbar_word_column_1)
        val column2 = getString(Res.string.toolbar_word_column_2)
        val label = getString(Res.string.toolbar_word_label)
        val name = getString(Res.string.toolbar_word_field_name)
        return listOf(
            Triple(Res.string.toolbar_text_size, Res.string.toolbar_heading_2, "## $title"),
            Triple(Res.string.toolbar_blockquote, null, ">"),
            Triple(Res.string.toolbar_checkbox, null, "- [ ] "),
            Triple(Res.string.toolbar_code, null, "```\n```"),
            Triple(Res.string.toolbar_table, null, "| $column1 | $column2 |\n|---|---|\n|  |  |"),
            Triple(Res.string.toolbar_graph, null, "```graph-line $title\nx: [1, 2, 3]\ny: [8, 12, 16]\n```"),
            Triple(Res.string.toolbar_collapsed_section, null, ":::details[$title]\n\n:::"),
            Triple(Res.string.toolbar_field, null, "::var[$label]{$name=}"),
        )
    }

    private fun SemanticsNode.isLabelled(text: String): Boolean =
        config.getOrNull(SemanticsProperties.ContentDescription)?.contains(text) == true ||
            config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
}

// How tall the editor and its toolbar are, above the pane
private const val EDITOR_HEIGHT = 240f
