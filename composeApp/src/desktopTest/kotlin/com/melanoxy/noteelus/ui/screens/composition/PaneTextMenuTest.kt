@file:OptIn(ExperimentalComposeUiApi::class)

package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.notee.format.TextAndSelection
import com.melanoxy.noteelus.notee.format.TextColor
import com.melanoxy.noteelus.notee.format.toggleTextColor
import com.melanoxy.noteelus.notee.parseNoteeInlineWithMap
import com.melanoxy.noteelus.ui.components.items.menu.ProvideNoteeContextMenus
import com.melanoxy.noteelus.ui.components.items.toolbar.ToolbarItemAction
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_menu_edit_in_editor
import noteelus.composeapp.generated.resources.composition_menu_insert
import noteelus.composeapp.generated.resources.composition_text_formula
import noteelus.composeapp.generated.resources.composition_text_value
import noteelus.composeapp.generated.resources.menu_text_copy
import noteelus.composeapp.generated.resources.menu_text_cut
import noteelus.composeapp.generated.resources.menu_text_paste
import noteelus.composeapp.generated.resources.toolbar_color_red
import noteelus.composeapp.generated.resources.toolbar_link
import noteelus.composeapp.generated.resources.toolbar_text_color
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// The menu of a right click on a text of the pane being typed in (the backlog's row R): with text
// selected, it starts with the toolbar's marks, written by its own functions, then Couper, Copier,
// Coller, then the block's own entries; with a caret, what the toolbar writes there. One step of
// Annuler each. The scene has the desktop's own setup, as the app's window, where Couper, Copier and
// Coller are the field's
class PaneTextMenuTest {

    // The clipboard of this test alone: the Mac's is shared with whatever else runs
    private class TestClipboard : Clipboard {
        private val awtClipboard = java.awt.datatransfer.Clipboard("PaneTextMenuTest").apply { setContents(StringSelection("collé"), null) }
        override val nativeClipboard get() = awtClipboard
        val text get() = awtClipboard.getData(java.awt.datatransfer.DataFlavor.stringFlavor) as String
        override suspend fun getClipEntry(): ClipEntry? = awtClipboard.getContents(null)?.let { ClipEntry(it) }
        override suspend fun setClipEntry(clipEntry: ClipEntry?) {
            (clipEntry?.nativeClipEntry as? Transferable)?.let { awtClipboard.setContents(it, null) }
        }
    }

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession
    private val clipboard = TestClipboard()

    private val scene = TestScene {
        ProvideNoteeContextMenus {
            CompositionLocalProvider(LocalClipboard provides clipboard) {
                NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
            }
        }
    }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
    }

    private val editInEditor = runBlocking { getString(Res.string.composition_menu_edit_in_editor) }
    private val insert = runBlocking { getString(Res.string.composition_menu_insert) }
    private val cut = runBlocking { getString(Res.string.menu_text_cut) }
    private val copy = runBlocking { getString(Res.string.menu_text_copy) }
    private val paste = runBlocking { getString(Res.string.menu_text_paste) }

    private suspend fun open(text: String, shows: String) {
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        app.waitUntil("the pane shows '$shows', it shows ${scene.texts.map { it.first }}") { scene.renderFrame(); scene.texts.any { it.first == shows } }
    }

    private fun isText(label: String) = { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true }
    private fun isDescribed(label: String) = { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true }
    // The labels of the open menus, top to bottom, without the keys at their right
    private fun menuLabels(): List<String> = scene.popupTexts.map { it.first }.filterNot { it.startsWith("⌘") || it.startsWith("Ctrl+") }

    // The caret at the end of the text that shows this, which is then typed in
    private suspend fun typeIn(shown: String) {
        if (scene.focusedFieldText == shown) return
        app.waitUntil("the pane shows '$shown'") { scene.renderFrame(); scene.texts.any { it.first == shown } || scene.textFields.any { it.first == shown } }
        val atRest = scene.texts.firstOrNull { it.first == shown }?.second
        if (atRest != null) scene.clickAt(atRest.right - 1f, atRest.center.y)
        else scene.textFields.first { it.first == shown }.second.let { scene.clickAt(it.x, it.y) }
        app.waitUntil("'$shown' is typed in, the field shows '${scene.focusedFieldText}'") { scene.renderFrame(); scene.focusedFieldText == shown }
    }

    // A right click on the text typed in: its menu opens, with this entry or button
    private suspend fun rightClickOn(shown: String, until: () -> Boolean) {
        app.waitUntil("the text typed in shows '$shown', the fields show ${scene.textFields.map { it.first }}") { scene.renderFrame(); scene.textFields.any { it.first == shown } }
        val field = scene.textFields.first { it.first == shown }.second
        scene.rightClickAt(field.x, field.y)
        app.waitUntil("the menu is open, it shows ${menuLabels()}") { scene.clockMillis += 100; scene.renderFrame(); until() }
    }

    private suspend fun waitForTheMenuToClose() =
        app.waitUntil("the menu is closed") { scene.renderFrame(); scene.clockMillis += 1_000; scene.popupCount == 0 }

    private fun undo() = app.ui { session.undo(app.bufferId) }

    // ---- A SELECTION ----

    @Test
    fun aSelectionsMenuStartsWithTheMarksThenTheClipboardThenTheBlocksOwn() = runBlocking {
        val note = "Un paragraphe simple"
        open(note, shows = note)
        typeIn(note)
        scene.selectInFocusedField(3, 13)
        scene.renderFrame()
        val bold = getString(PaneMark.Bold.label)
        rightClickOn(note) { scene.allBoundsOf(isDescribed(bold)).isNotEmpty() }
        val colour = getString(Res.string.toolbar_text_color)
        // The row of the marks has no words of its own: Couleur comes first, then the clipboard, then
        // the block's entries
        assertEquals(colour, menuLabels().first(), "the menu shows ${menuLabels()}")
        assertEquals(listOf(colour, cut, copy, paste), menuLabels().take(4))
        assertTrue(menuLabels().containsAll(listOf(insert, editInEditor)), "the menu shows ${menuLabels()}")
        for (mark in PaneMark.entries) assertTrue(scene.allBoundsOf(isDescribed(getString(mark.label))).isNotEmpty(), "no button for $mark")
        assertTrue(scene.allBoundsOf(isDescribed(getString(Res.string.toolbar_link))).isNotEmpty(), "no button for the link")
        // One menu, which leaves the text its caret and its selection
        assertEquals(1, scene.popupCount)
        assertEquals(note, scene.focusedFieldText)
        assertEquals(TextRange(3, 13), scene.focusedFieldSelection)
        // Esc closes it, and the text keeps the keys
        scene.pressKey(Key.Escape)
        waitForTheMenuToClose()
        assertEquals(note, scene.focusedFieldText)
    }

    // A click elsewhere closes the menu and goes where it falls: in the same text, the caret there;
    // in another block, the caret there
    @Test
    fun aClickElsewhereClosesASelectionsMenu() = runBlocking {
        val note = "Un paragraphe simple\n\nUn autre"
        open(note, shows = "Un autre")
        typeIn("Un paragraphe simple")
        scene.selectInFocusedField(3, 13)
        scene.renderFrame()
        val bold = getString(PaneMark.Bold.label)
        rightClickOn("Un paragraphe simple") { scene.allBoundsOf(isDescribed(bold)).isNotEmpty() }
        // In the same text, at its start
        val field = scene.textFields.first { it.first == "Un paragraphe simple" }.second
        val start = scene.texts.firstOrNull { it.first == "Un autre" }!!.second.let { androidx.compose.ui.geometry.Offset(it.left + 1f, field.y) }
        scene.clickAt(start.x, start.y)
        waitForTheMenuToClose()
        app.waitUntil("the caret is at the start, the selection is ${scene.focusedFieldSelection}") { scene.renderFrame(); scene.focusedFieldSelection == TextRange(0) }
        assertEquals("Un paragraphe simple", scene.focusedFieldText)

        // In another block
        scene.selectInFocusedField(3, 13)
        scene.renderFrame()
        rightClickOn("Un paragraphe simple") { scene.allBoundsOf(isDescribed(bold)).isNotEmpty() }
        val other = scene.texts.first { it.first == "Un autre" }.second
        scene.clickAt(other.right - 1f, other.center.y)
        waitForTheMenuToClose()
        app.waitUntil("« Un autre » has the caret") { scene.renderFrame(); scene.focusedFieldText == "Un autre" }
        assertEquals(note, app.editorText)
    }

    // Coller from the menu, right after letters typed, is a step of Annuler of its own: the letters
    // stay when it is taken back
    @Test
    fun pasteFromTheMenuIsAStepOfItsOwn() = runBlocking {
        val note = "abc"
        open(note, shows = note)
        typeIn(note)
        scene.typeText("d")
        app.waitForEditorText("abcd")
        rightClickOn("abcd") { paste in menuLabels() }
        scene.clickOn(isText(paste))
        waitForTheMenuToClose()
        app.waitForEditorText("abcdcollé")
        undo()
        app.waitForEditorText("abcd")
        undo()
        app.waitForEditorText(note)
    }

    // Couper from the menu is a step of its own too: Annuler gives the words back where they were,
    // the letters typed before it stay, and Rétablir cuts the same words again
    @Test
    fun cutFromTheMenuIsAStepOfItsOwn() = runBlocking {
        val note = "Un paragraphe simpl"
        val whole = "Un paragraphe simple"
        open(note, shows = note)
        typeIn(note)
        scene.typeText("e")
        app.waitForEditorText(whole)
        scene.selectInFocusedField(3, 13)
        scene.renderFrame()
        rightClickOn(whole) { cut in menuLabels() }
        scene.clickOn(isText(cut))
        waitForTheMenuToClose()
        app.waitForEditorText("Un  simple")
        assertEquals("paragraphe", clipboard.text)
        undo()
        app.waitForEditorText(whole)
        app.waitUntil("the text shows the words again") { scene.renderFrame(); scene.focusedFieldText == whole }
        // The caret before the words given back. They are not selected again: the pane keeps no
        // selection for Annuler to give back (docs/BACKLOG.md, row R, what is left)
        assertEquals(TextRange(3), scene.focusedFieldSelection)
        app.ui { session.redo(app.bufferId) }
        app.waitForEditorText("Un  simple")
        undo()
        app.waitForEditorText(whole)
        undo()
        app.waitForEditorText(note)
    }

    // What a mark of the toolbar writes in the editor, on the text a paragraph shows as its whole
    // note, with the selection of what the pane shows from from until to; the note as it is when the
    // pane's text would then show other words, which the pane refuses
    private fun toolbarWrites(note: String, from: Int, to: Int, function: (TextAndSelection) -> TextAndSelection): String {
        val (inline, map) = parseNoteeInlineWithMap(note, null)
        val written = function(TextAndSelection(note, TextRange(map.sourceStart(from), map.sourceEnd(to - 1)))).text
        return if (parseNoteeInlineWithMap(written, null).first.text == inline.text) written else note
    }

    // Every mark of the toolbar and a colour, on selections that cross the marks already there: the
    // pane writes what the toolbar's function writes in the editor, in one step of Annuler
    @Test
    fun eachMarkOnSelectionsThatCrossMarksWritesWhatTheToolbarWrites() = runBlocking {
        val note = "Un **gras** et *penché* ici"
        val shown = "Un gras et penché ici"
        open(note, shows = shown)
        val red = getString(Res.string.toolbar_color_red)
        val actions: List<Pair<String, (TextAndSelection) -> TextAndSelection>> =
            PaneMark.entries.map { getString(it.label) to it.function } + (red to { text: TextAndSelection -> text.toggleTextColor(TextColor.Red) })
        // Across the start of the bold, across its end and the start of the italic, inside the italic
        val selections = listOf(1 to 5, 5 to 13, 12 to 16)
        for ((from, to) in selections) for ((label, function) in actions) {
            val what = "$label on '${shown.substring(from, to)}'"
            typeIn(shown)
            scene.selectInFocusedField(from, to)
            scene.renderFrame()
            rightClickOn(shown) { scene.allBoundsOf(isDescribed(label)).isNotEmpty() }
            scene.clickOn(isDescribed(label))
            waitForTheMenuToClose()
            val expected = toolbarWrites(note, from, to, function)
            app.waitUntil("$what writes '$expected', the note is '${app.editorText}'") { app.editorText == expected }
            if (expected != note) {
                undo()
                app.waitUntil("Annuler after $what gives the note back, it is '${app.editorText}'") { app.editorText == note }
            }
            app.waitUntil("the pane shows the note again") { scene.renderFrame(); scene.texts.any { it.first == shown } || scene.focusedFieldText == shown }
        }
    }

    // ---- A CARET ----

    @Test
    fun aCaretsMenuOffersWhatTheToolbarWritesThere() = runBlocking {
        val field = "\n\n::var[Loyer]{loyer=820}"
        val shown = "Loyer : euros"
        val note = shown + field
        open(note, shows = shown)
        typeIn(shown)
        // The caret after « : »
        scene.selectInFocusedField(7, 7)
        scene.renderFrame()
        val formula = getString(Res.string.composition_text_formula)
        val value = getString(Res.string.composition_text_value)
        rightClickOn(shown) { formula in menuLabels() }
        val labels = menuLabels()
        assertEquals(listOf(getString(Res.string.toolbar_link), formula, value, getString(PaneMark.Code.label)), labels.take(4))
        assertTrue(labels.containsAll(listOf(insert, editInEditor)), "the menu shows $labels")
        assertFalse(cut in labels, "nothing is selected to cut: $labels")

        // A field's value at the caret, which the pane shows as its value
        scene.clickOn(isText(value))
        app.waitUntil("the names of the fields show") { scene.clockMillis += 100; scene.renderFrame(); "loyer" in menuLabels() }
        scene.clickOn(isText("loyer"))
        waitForTheMenuToClose()
        app.waitForEditorText("Loyer :\$loyer euros$field")
        app.waitUntil("the pane shows the value, it shows '${scene.focusedFieldText}'") { scene.renderFrame(); scene.focusedFieldText == "Loyer :820 euros" }
        undo()
        app.waitForEditorText(note)

        // A formula, asked for in a card, before a letter: written whole
        typeIn(shown)
        scene.selectInFocusedField(8, 8)
        scene.renderFrame()
        rightClickOn(shown) { formula in menuLabels() }
        scene.clickOn(isText(formula))
        // The menu goes, and the card of the formula opens with the keys
        app.waitUntil("the card of the formula has the keys") {
            scene.renderFrame(); scene.clockMillis += 200
            formula !in menuLabels() && scene.layerCount > 1 && scene.topFocusedFieldText == ""
        }
        scene.typeText("loyer * 2")
        scene.pressKey(Key.Enter)
        app.waitForEditorText("Loyer : \${loyer * 2}euros$field")
        app.waitUntil("the text has the caret back, it shows '${scene.focusedFieldText}'") { scene.renderFrame(); scene.focusedFieldText == "Loyer : 1640euros" }
        undo()
        app.waitForEditorText(note)

        // A field's value before a letter is written ${name}, which $name would run into
        typeIn(shown)
        scene.selectInFocusedField(8, 8)
        scene.renderFrame()
        rightClickOn(shown) { value in menuLabels() }
        scene.clickOn(isText(value))
        app.waitUntil("the names of the fields show") { scene.clockMillis += 100; scene.renderFrame(); "loyer" in menuLabels() }
        scene.clickOn(isText("loyer"))
        waitForTheMenuToClose()
        app.waitForEditorText("Loyer : \${loyer}euros$field")
    }

    // Every inline kind at every caret of a paragraph, a title and an item, through what the menu's
    // entries call: a value and a formula written whole where the caret is, the pane showing their
    // value there and the rest as it was; code wrapping the word at the caret, which shows the same.
    // One step of Annuler gives the note back each time
    @Test
    fun eachInlineKindAtEveryCaretWritesOneValueOrOneMarkThere() = runBlocking {
        val field = "::var[Prix]{prix=3}"
        val note = "# Un **titre** ici\n\nUn *mot* et \$prix fin\n\n- un item\n- deux \$prix\n\n$field"
        open(note, shows = "deux 3")
        val texts = app.renderedItems.flatMap { item ->
            when (item) {
                is CompositionItem.Title -> listOf(item.uiState.title.text to item.uiState.editing!!)
                is CompositionItem.Text -> listOfNotNull(item.editing?.let { item.text.text to it })
                is CompositionItem.ItemList -> item.uiState.items.map { it.text.text to it.editing!! }
                else -> emptyList()
            }
        }
        assertEquals(listOf("Un titre ici", "Un mot et 3 fin", "un item", "deux 3"), texts.map { it.first })
        // The kinds, as the menu writes them: what may replace the caret, and the value then shown
        val kinds: List<Triple<String, (Char?) -> List<String>, String>> = listOf(
            Triple("value", { next: Char? -> paneValueSources("prix", next) }, "3"),
            Triple("formula", { _: Char? -> listOf("\${prix * 2}") }, "6"),
        )
        val refused = mutableListOf<String>()
        var tried = 0
        // Where each text is in the note as it is now, which each Annuler gives back: a later reading
        // of the note, as written in between, would have them elsewhere
        val blocks = texts.map { (_, editing) -> editing.blockNow()!! }
        for ((index, text) in texts.withIndex()) for (caret in 0..text.first.length) {
            val (shown, editing) = text
            val block = blocks[index]
            val toolbar = editing.toolbar!!
            for ((name, sources, value) in kinds) {
                val what = "$name at $caret of '$shown'"
                tried++
                var result: NoteeShownWritten = NoteeShownWritten.Stale
                app.ui {
                    result = toolbar.format(block, shown, TextRange(caret), true) { text ->
                        noteeValueWrittenAt(text, sources(text.text.getOrNull(text.selection.max))) ?: text
                    }
                }
                val written = result as? NoteeShownWritten.Written
                if (written == null) {
                    // Only where no way of writing it keeps the marks around it: nothing is written
                    assertEquals(NoteeShownWritten.Refused, result, what)
                    assertEquals(note, app.editorText, "$what wrote something")
                    refused += what
                    continue
                }
                // The value where the caret was, the rest as it was, the caret after the value
                assertEquals(shown.substring(0, caret) + value + shown.substring(caret), written.shown.text, "$what shows otherwise, the note is '${app.editorText}'")
                assertEquals(caret + value.length, written.caret, "$what left the caret elsewhere")
                app.ui { session.undo(app.bufferId) }
                assertEquals(note, app.editorText, "Annuler after $what")
            }
            // Code wraps the word at the caret: one code span more, the same words shown
            val isInAWord = shown.getOrNull(caret)?.isLetterOrDigit() == true || shown.getOrNull(caret - 1)?.isLetterOrDigit() == true
            var result: NoteeShownWritten = NoteeShownWritten.Stale
            app.ui { result = toolbar.format(block, shown, TextRange(caret), false, PaneMark.Code.function) }
            if (isInAWord && result is NoteeShownWritten.Written) {
                assertEquals(shown, (result as NoteeShownWritten.Written).shown.text, "code at $caret of '$shown'")
                assertEquals(note.count { it == '`' } + 2, app.editorText.count { it == '`' }, "code at $caret of '$shown': '${app.editorText}'")
                app.ui { session.undo(app.bufferId) }
                assertEquals(note, app.editorText, "Annuler after code at $caret of '$shown'")
            } else {
                assertEquals(note, app.editorText, "code at $caret of '$shown' wrote outside a word")
            }
        }
        // Refused only right against a mark, as before the ** of « titre »
        assertTrue(refused.size * 10 <= tried, "refused ${refused.size} of $tried: $refused")
    }

    // Code at a caret wraps the word it is in, as the toolbar's button does; outside a word it
    // would write two backticks that show as they are, and it is offered greyed
    @Test
    fun codeAtACaretWrapsItsWord() = runBlocking {
        val note = "un mot ici"
        open(note, shows = note)
        typeIn(note)
        scene.selectInFocusedField(4, 4)
        scene.renderFrame()
        val code = getString(PaneMark.Code.label)
        rightClickOn(note) { code in menuLabels() }
        scene.clickOn(isText(code))
        waitForTheMenuToClose()
        app.waitForEditorText("un `mot` ici")
        undo()
        app.waitForEditorText(note)
    }

    // In code the marks would be text: its menu has the clipboard and the block's own only
    @Test
    fun aCodeBlocksMenuOffersNoMarks() = runBlocking {
        val note = "```\nval a = 1\n```"
        open(note, shows = "val a = 1")
        typeIn("val a = 1")
        scene.selectInFocusedField(0, 3)
        scene.renderFrame()
        rightClickOn("val a = 1") { editInEditor in menuLabels() }
        assertTrue(scene.allBoundsOf(isDescribed(getString(PaneMark.Bold.label))).isEmpty(), "the menu shows marks: ${menuLabels()}")
        assertEquals(listOf(cut, copy, paste), menuLabels().take(3))
    }

    // ---- THE TOOLBAR AND THE MENU NEVER FALL BEHIND EACH OTHER ----

    // What a selection's menu offers for a mark of the toolbar. The when has no else: a new mark of
    // the toolbar does not compile until it is given its entry here, or the reason it has none
    private fun entryOf(action: ToolbarItemAction): String? = when (action) {
        ToolbarItemAction.OnBoldButtonClicked -> PaneMark.Bold.name
        ToolbarItemAction.OnItalicButtonClicked -> PaneMark.Italic.name
        ToolbarItemAction.OnUnderlineButtonClicked -> PaneMark.Underline.name
        ToolbarItemAction.OnStrikethroughButtonClicked -> PaneMark.Strikethrough.name
        ToolbarItemAction.OnHighlightTextButtonClicked -> PaneMark.Highlight.name
        ToolbarItemAction.OnRemoveSyntaxClicked -> PaneMark.Clear.name
        // The code button wraps a selection on one line: the same mark
        ToolbarItemAction.OnCodeButtonClicked -> PaneMark.Code.name
        is ToolbarItemAction.OnColorTextButtonClicked -> "colour ${action.color}"
        ToolbarItemAction.OnLinkButtonClicked -> "link"
        // Blocks, which « Insérer » offers (PaneInsertTest), and the history
        is ToolbarItemAction.OnHeadingButtonClicked, ToolbarItemAction.OnCheckBoxButtonClicked, ToolbarItemAction.OnBlockquoteButtonClicked,
        ToolbarItemAction.OnTableButtonClicked, ToolbarItemAction.OnGraphButtonClicked, ToolbarItemAction.OnMapButtonClicked,
        ToolbarItemAction.OnInsertNewWhiteboardClicked, ToolbarItemAction.OnEmbedExistingWhiteboardClicked, ToolbarItemAction.OnFieldButtonClicked,
        ToolbarItemAction.OnMediaButtonClicked, ToolbarItemAction.OnJoinFileButtonClicked, ToolbarItemAction.OnNoteLinkButtonClicked,
        ToolbarItemAction.OnCollapsedSectionButtonClicked, ToolbarItemAction.OnUndoButtonClicked, ToolbarItemAction.OnRedoButtonClicked -> null
    }

    @Test
    fun aSelectionsMenuOffersEveryMarkOfTheToolbar() {
        val actions = listOf(
            ToolbarItemAction.OnBoldButtonClicked, ToolbarItemAction.OnItalicButtonClicked, ToolbarItemAction.OnUnderlineButtonClicked,
            ToolbarItemAction.OnStrikethroughButtonClicked, ToolbarItemAction.OnHighlightTextButtonClicked, ToolbarItemAction.OnRemoveSyntaxClicked,
            ToolbarItemAction.OnCodeButtonClicked, ToolbarItemAction.OnLinkButtonClicked,
        ) + TextColor.entries.map { ToolbarItemAction.OnColorTextButtonClicked(it) }
        val offered = actions.mapNotNull(::entryOf)
        assertEquals(PaneMark.entries.map { it.name }.toSet(), offered.filter { !it.startsWith("colour") && it != "link" }.toSet())
        // The entries as the menu makes them
        val labels = PaneTextLabels(PaneMark.entries.map { it.name }, "link", "colour", TextColor.entries.map { it.name }, "formula", "value", "note")
        val written = mutableListOf<String>()
        val entries = paneTextMenuEntries(labels, hasASelection = true, isInAWord = true, takesMarks = true, fieldNames = emptyList(), actions = object : PaneTextActions {
            override fun format(function: (TextAndSelection) -> TextAndSelection) { written += "format" }
            override fun link() { written += "link" }
            override fun formula() {}
            override fun value(name: String) {}
            override val noteLink: (() -> Unit)? = null
        })
        val buttons = entries.filterIsInstance<com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry.Buttons>().single().buttons
        assertEquals(PaneMark.entries.size + 1, buttons.size)
        val swatches = entries.filterIsInstance<com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry.Swatches>().single()
        assertEquals(TextColor.entries.size, swatches.swatches.size)
        buttons.forEach { it.onClick() }
        assertEquals(PaneMark.entries.size, written.count { it == "format" })
        assertEquals(1, written.count { it == "link" })
    }
}
