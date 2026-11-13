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
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.notee.format.LinkEdit
import com.melanoxy.noteelus.notee.format.TextAndSelection
import com.melanoxy.noteelus.notee.format.linkEdit
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.ui.screens.editor.EDITOR_FIRST_LINE_X
import com.melanoxy.noteelus.ui.screens.editor.EDITOR_FIRST_LINE_Y
import com.melanoxy.noteelus.ui.screens.editor.EditorScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_menu_edit_link
import noteelus.composeapp.generated.resources.composition_menu_remove_link
import noteelus.composeapp.generated.resources.toolbar_link
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import androidx.compose.ui.text.input.TextFieldValue
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// The link button and Cmd+K make a link of the selection, in the editor and in the rendered pane:
// the link field opens, Enter writes the link as one step of Annuler and Esc writes nothing. In the
// pane a link's menu edits it or takes it away, and a plain click still opens it
class LinkFieldTest {

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession

    // The links a click opened
    private val opened = mutableListOf<String>()

    private val uriHandler = object : UriHandler {
        override fun openUri(uri: String) {
            opened += uri
        }
    }

    private val scene = TestScene {
        CompositionLocalProvider(
            LocalUriHandler provides uriHandler,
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
        // The editor has drawn the note before anything clicks in it: a click sent before that frame,
        // as happens on a busy machine, falls on nothing and gives no focus
        app.waitUntil("the editor draws the note, the fields show ${scene.textFields.map { it.first }}") { scene.textFields.any { it.first == text } }
    }

    private val field get() = scene.focusedFieldText

    private fun pressWithCommand(key: Key) {
        scene.pressKey(key, withCommandKey = true)
        scene.renderFrame()
    }

    // ---- THE EDITOR ----

    private suspend fun selectInTheEditor(selection: TextRange) {
        scene.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        app.waitUntil("the editor has the focus, the focus shows '$field', the pane's is ${session.paneFocus}") { field == app.editorText && session.paneFocus == null }
        app.select(selection)
        app.waitUntil("the editor selects $selection") { scene.focusedFieldSelection == selection }
        app.settle()
    }

    // The link field is a popup: it takes the keys, and the text under it keeps its own focus
    private val linkField get() = scene.topFocusedFieldText.takeIf { scene.layerCount > 1 }

    // The link field is open, its input that shows this has the focus
    private suspend fun waitForTheLinkField(shows: String) {
        app.waitUntil("the link field has the focus and shows '$shows', it shows '$linkField'") { linkField == shows }
    }

    // The link field is gone, and the editor draws the note as written: a click on a field drawn
    // with an older text would write that text back
    private suspend fun waitForTheLinkFieldToClose() {
        app.waitUntil("the link field is closed and the editor shows the note") {
            scene.layerCount == 1 && scene.textFields.firstOrNull()?.first == app.editorText
        }
    }

    // Types over what the input of the link field that has the focus holds
    private suspend fun typeOver(text: String) {
        scene.pressKey(Key.A, withCommandKey = true)
        scene.renderFrame()
        scene.typeText(text)
        app.waitUntil("the link field shows '$text', it shows '$linkField'") { linkField == text }
    }

    private suspend fun undo(note: String) {
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText(note)
        app.settle()
    }

    @Test
    fun inTheEditorTheSelectionBecomesTheLinkInOneStep() = runBlocking {
        openNote("see the site")
        selectInTheEditor(TextRange(8, 12))
        pressWithCommand(Key.K)
        waitForTheLinkField("")
        typeOver("example.com")
        scene.pressKey(Key.Enter)
        app.waitForEditorText("see the [site](https://example.com)")
        // The note has the focus back, the cursor after the link
        app.waitUntil("the editor has the focus back") { field == app.editorText }
        assertEquals(TextRange(35), app.selection)
        undo("see the site")
    }

    @Test
    fun inTheEditorWithNoSelectionTheFieldAsksForTheTextAndEscWritesNothing() = runBlocking {
        openNote("a b")
        selectInTheEditor(TextRange(2))
        pressWithCommand(Key.K)
        waitForTheLinkField("")
        typeOver("site")
        scene.pressKey(Key.Tab)
        waitForTheLinkField("")
        typeOver("ex.com")
        scene.pressKey(Key.Enter)
        app.waitForEditorText("a [site](https://ex.com)b")
        undo("a b")

        // Esc: nothing, and the selection is as it was
        selectInTheEditor(TextRange(0, 1))
        pressWithCommand(Key.K)
        waitForTheLinkField("")
        scene.typeText("ex.com")
        scene.pressKey(Key.Escape)
        waitForTheLinkFieldToClose()
        app.waitUntil("the editor has the focus back") { field == "a b" }
        app.settle()
        assertEquals("a b", app.editorText)
        assertEquals(TextRange(0, 1), app.selection)
    }

    @Test
    fun inTheEditorTheCaretInALinkEditsIt() = runBlocking {
        openNote("x [doc](https://a.com) y")
        selectInTheEditor(TextRange(4))
        clickToolbar(Res.string.toolbar_link)
        // Its text and address: the address has the focus
        waitForTheLinkField("https://a.com")
        assertTrue(scene.textFields.any { it.first == "doc" }, "The text of the link is in the field: ${scene.textFields}")
        typeOver("b.com")
        scene.pressKey(Key.Enter)
        app.waitForEditorText("x [doc](https://b.com) y")
        undo("x [doc](https://a.com) y")
    }

    // A change that comes while the field is open, as a sync's: Enter writes nothing over it
    @Test
    fun inTheEditorANoteChangedMeanwhileIsNotWrittenOver() = runBlocking {
        openNote("see the site")
        selectInTheEditor(TextRange(8, 12))
        pressWithCommand(Key.K)
        waitForTheLinkField("")
        app.ui { session.edit(app.bufferId) { value -> TextFieldValue("new " + value.text, TextRange.Zero) } }
        app.waitForEditorText("new see the site")
        typeOver("example.com")
        scene.pressKey(Key.Enter)
        app.settle()
        assertEquals("new see the site", app.editorText)
    }

    // ---- THE PANE ----

    // A bare address is a link by itself: its menu edits it and has nothing to take away
    @Test
    fun inThePaneABareAddressCanOnlyBeEdited() = runBlocking {
        openNote("voir https://a.com")
        app.waitUntil("'voir https://a.com' is drawn in the pane") { paneTexts().any { it.first == "voir https://a.com" } }
        val bounds = paneTexts().first { it.first == "voir https://a.com" }.second
        scene.rightClickAt(bounds.right - 6, bounds.center.y)
        scene.renderFrame()
        val edit = getString(Res.string.composition_menu_edit_link)
        val remove = getString(Res.string.composition_menu_remove_link)
        fun shows(label: String) = scene.allBoundsOf { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true }.isNotEmpty()
        app.waitUntil("the menu shows '$edit'") { shows(edit) }
        assertFalse(shows(remove), "A bare address has no '$remove'")
    }

    // The texts of the pane, under the editor
    private fun paneTexts() = scene.texts.filter { it.second.top >= EDITOR_HEIGHT }

    private suspend fun focusThePaneText(shown: String) {
        // It has the focus already, after a link was written
        if (field == shown && session.paneFocus != null) return
        app.waitUntil("'$shown' is drawn in the pane") { paneTexts().any { it.first == shown } }
        val bounds = paneTexts().first { it.first == shown }.second
        scene.clickAt(bounds.right - 2, bounds.bottom - 4)
        app.waitUntil("the pane text '$shown' has the focus, the focus shows '$field'") { field == shown && session.paneFocus != null }
    }

    private suspend fun selectInThePane(start: Int, end: Int) {
        scene.selectInFocusedField(start, end)
        scene.renderFrame()
        app.waitUntil("the pane selects $start until $end") { scene.focusedFieldSelection == TextRange(start, end) }
        app.settle()
    }

    private suspend fun clickToolbar(label: StringResource) {
        val item = app.editorViewModel.editorUiState.toolbarItemList.value.first { it.labelResourceId == label }
        app.ui { item.action!!() }
    }

    // The editor takes the focus, and the pane's text is at rest again
    private suspend fun leaveThePane() {
        waitForTheLinkFieldToClose()
        scene.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        app.waitUntil("the editor has the focus, the pane's is ${session.paneFocus}, the focus shows '$field'") { session.paneFocus == null && field == app.editorText }
    }

    // ---- EACH CASE, IN THE EDITOR AND IN THE PANE ----

    // A note, the selection the link field is opened on (in the note in the editor, in the text shown
    // in the pane), what is typed in its text and address (null leaves it as it opened), and the note
    // once Enter is pressed. A case with no expected note opens no field
    private class Case(val note: String, val selection: TextRange, val label: String?, val address: String?, val expected: String?)

    private fun cases(inThePane: Boolean): List<Case> {
        fun at(editor: Int, pane: Int) = if (inThePane) pane else editor
        return listOf(
            // The selection is the text
            Case("see the site", TextRange(8, 12), null, "example.com", "see the [site](https://example.com)"),
            // A selection that is an address is the address too
            Case("voir www.ex.com ici", TextRange(5, 15), null, null, "voir [www.ex.com](https://www.ex.com) ici"),
            Case("voir https://ex.com ici", TextRange(5, 19), null, null, "voir [https://ex.com](https://ex.com) ici"),
            // No selection: the text is asked for, and escaped where it would read otherwise
            Case("a b", TextRange(2), "a *b*", "x.com", "a [a \\*b\\*](https://x.com)b"),
            // The caret in a link edits it; an emptied address takes it away, its text kept. Each
            // note is its own, so that the pane of the one before is never the one clicked
            Case("x [doc](https://a.com) y", TextRange(at(4, 3)), null, "b.com", "x [doc](https://b.com) y"),
            Case("x [doc](https://a.com) z", TextRange(at(4, 3)), "le doc", null, "x [le doc](https://a.com) z"),
            Case("x [doc](https://a.com) w", TextRange(at(4, 3)), null, "", "x doc w"),
            // A selection that cuts a link opens nothing
            Case("x [doc](https://a.com) v", TextRange(0, at(4, 3)), null, null, null),
        )
    }

    // Fills the open link field as the case says, the text first, Tab between the two, and Enter
    private suspend fun fill(case: Case, edit: LinkEdit) {
        val textFirst = edit.asksText && edit.label.isEmpty()
        waitForTheLinkField(if (textFirst) "" else edit.address)
        var onTheText = textFirst
        suspend fun tab() {
            scene.pressKey(Key.Tab)
            scene.renderFrame()
            onTheText = !onTheText
            waitForTheLinkField(if (onTheText) edit.label else edit.address)
        }
        if (case.label != null) {
            if (!onTheText) tab()
            typeOver(case.label)
        }
        if (case.address != null) {
            if (onTheText) tab()
            if (case.address.isEmpty()) {
                scene.pressKey(Key.A, withCommandKey = true)
                scene.renderFrame()
                scene.pressKey(Key.Backspace)
                scene.renderFrame()
                app.waitUntil("the address is emptied") { linkField == "" }
            } else {
                typeOver(case.address)
            }
        }
        scene.pressKey(Key.Enter)
    }

    @Test
    fun eachCaseInTheEditor() = runBlocking {
        cases(inThePane = false).forEach { case ->
            openNote(case.note)
            selectInTheEditor(case.selection)
            pressWithCommand(Key.K)
            if (case.expected == null) {
                app.settle()
                assertEquals(1, scene.layerCount, "No field opens on ${case.selection} of '${case.note}'")
                assertEquals(case.note, app.editorText)
                return@forEach
            }
            fill(case, TextAndSelection(case.note, case.selection).let { it.linkEdit()!! })
            app.waitForEditorText(case.expected)
            waitForTheLinkFieldToClose()
            undo(case.note)
        }
    }

    @Test
    fun eachCaseInThePane() = runBlocking {
        cases(inThePane = true).forEach { case ->
            openNote(case.note)
            val shown = com.melanoxy.noteelus.notee.parseNoteeInline(case.note).text
            focusThePaneText(shown)
            selectInThePane(case.selection.start, case.selection.end)
            pressWithCommand(Key.K)
            if (case.expected == null) {
                app.settle()
                assertEquals(1, scene.layerCount, "No field opens on ${case.selection} of '$shown'")
                assertEquals(case.note, app.editorText)
                leaveThePane()
                return@forEach
            }
            // What the field edits, read as the pane reads it
            val edit = TextAndSelection(case.note, case.selection).let { selected ->
                val source = when {
                    case.note == shown -> case.selection
                    else -> TextRange(case.selection.start + 1)
                }
                selected.copy(selection = source).linkEdit()!!
            }
            fill(case, edit)
            app.waitForEditorText(case.expected)
            waitForTheLinkFieldToClose()
            // A link taken away leaves the caret just after its text
            if (case.address == "") app.waitUntil("the caret is after 'doc', it is ${scene.focusedFieldSelection}") { scene.focusedFieldSelection == TextRange(5) }
            undo(case.note)
            leaveThePane()
        }
    }

    // A right click on the last letters of the pane's text that shows this, and an entry of its menu
    private suspend fun rightClickTheEndOf(shown: String, entry: StringResource) {
        app.waitUntil("'$shown' is drawn in the pane") { paneTexts().any { it.first == shown } }
        val bounds = paneTexts().first { it.first == shown }.second
        scene.rightClickAt(bounds.right - 6, bounds.center.y)
        scene.renderFrame()
        val label = getString(entry)
        val isEntry: (SemanticsNode) -> Boolean = { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true }
        app.waitUntil("the menu shows '$label'") { scene.allBoundsOf(isEntry).isNotEmpty() }
        scene.clickOn(isEntry)
        // The menu fades out once its frame is drawn: the clock of the scene stands still until it
        // is moved on
        scene.renderFrame()
        app.settle()
        scene.clockMillis += 1_000
        scene.renderFrame()
        app.waitUntil("the menu is gone") { scene.allBoundsOf(isEntry).isEmpty() }
    }

    @Test
    fun inThePaneTheButtonMakesALinkOfTheSelectionAndEscWritesNothing() = runBlocking {
        openNote("see the site")
        focusThePaneText("see the site")
        selectInThePane(8, 12)
        clickToolbar(Res.string.toolbar_link)
        waitForTheLinkField("")
        typeOver("example.com")
        scene.pressKey(Key.Enter)
        app.waitForEditorText("see the [site](https://example.com)")
        // The pane's text has the focus back, the caret after the link
        app.waitUntil("the pane has the focus back, the caret after the link") {
            field == "see the site" && scene.focusedFieldSelection == TextRange(12) && session.paneFocus != null
        }
        undo("see the site")

        focusThePaneText("see the site")
        selectInThePane(0, 3)
        pressWithCommand(Key.K)
        waitForTheLinkField("")
        scene.typeText("ex.com")
        scene.pressKey(Key.Escape)
        waitForTheLinkFieldToClose()
        app.waitUntil("the pane has the focus back, the selection as it was") {
            field == "see the site" && scene.focusedFieldSelection == TextRange(0, 3)
        }
        app.settle()
        assertEquals("see the site", app.editorText)
    }

    // The link field left open on a text of the pane while the editor moves that text: the pane
    // keeps the text, and the link is written where the text is now
    @Test
    fun inThePaneALinkFieldLeftOpenWhileTheEditorMovesItsTextWritesWhereTheTextIsNow() = runBlocking {
        openNote("Avant\n\nsee the site")
        focusThePaneText("see the site")
        selectInThePane(8, 12)
        pressWithCommand(Key.K)
        waitForTheLinkField("")
        val paragraph = app.renderedItems.filterIsInstance<CompositionItem.Text>().single { it.text.text == "see the site" }
        app.type("Bien avant\n\nsee the site")
        app.waitForEditorText("Bien avant\n\nsee the site")
        app.waitUntil("the pane reads the note again") { app.renderedItems.any { it is CompositionItem.Text && it.text.text == "Bien avant" } }
        scene.renderFrame()
        assertSame(paragraph, app.renderedItems.filterIsInstance<CompositionItem.Text>().single { it.text.text == "see the site" })
        typeOver("example.com")
        scene.pressKey(Key.Enter)
        app.waitForEditorText("Bien avant\n\nsee the [site](https://example.com)")
        undo("Bien avant\n\nsee the site")
    }

    @Test
    fun inThePaneWithNoSelectionTheFieldAsksForTheText() = runBlocking {
        openNote("voir le site")
        focusThePaneText("voir le site")
        selectInThePane(5, 5)
        pressWithCommand(Key.K)
        waitForTheLinkField("")
        typeOver("doc")
        scene.pressKey(Key.Tab)
        waitForTheLinkField("")
        typeOver("d.com")
        scene.pressKey(Key.Enter)
        app.waitForEditorText("voir [doc](https://d.com)le site")
        app.waitUntil("the caret is after the link") { field == "voir docle site" && scene.focusedFieldSelection == TextRange(8) }
        undo("voir le site")
    }

    // A real sequence: select, link, edit the link, open it, take it away, and Annuler three times
    @Test
    fun aLinkIsMadeEditedOpenedAndTakenAwayThenUndone() = runBlocking {
        openNote("voir le site")
        focusThePaneText("voir le site")
        selectInThePane(8, 12)
        pressWithCommand(Key.K)
        waitForTheLinkField("")
        typeOver("a.com")
        scene.pressKey(Key.Enter)
        app.waitForEditorText("voir le [site](https://a.com)")
        waitForTheLinkFieldToClose()

        // Its menu: Modifier le lien, its address
        leaveThePane()
        rightClickTheEndOf("voir le site", Res.string.composition_menu_edit_link)
        waitForTheLinkField("https://a.com")
        typeOver("b.com")
        scene.pressKey(Key.Enter)
        app.waitForEditorText("voir le [site](https://b.com)")
        waitForTheLinkFieldToClose()

        // A plain click opens it, and writes nothing
        leaveThePane()
        app.waitUntil("'voir le site' is drawn in the pane") { paneTexts().any { it.first == "voir le site" } }
        val bounds = paneTexts().first { it.first == "voir le site" }.second
        scene.clickAt(bounds.right - 6, bounds.center.y)
        app.waitUntil("the link opens, it opened $opened") { opened == listOf("https://b.com") }
        assertEquals("voir le [site](https://b.com)", app.editorText)

        // Retirer le lien: its text stays
        leaveThePane()
        rightClickTheEndOf("voir le site", Res.string.composition_menu_remove_link)
        app.waitForEditorText("voir le site")

        undo("voir le [site](https://b.com)")
        undo("voir le [site](https://a.com)")
        undo("voir le site")
    }
}

// How tall the editor and its toolbar are, above the pane
private const val EDITOR_HEIGHT = 240f
