package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.database.model.KeyShortcut
import com.melanoxy.noteelus.core.database.model.keysName
import com.melanoxy.noteelus.core.common.getPlatform
import com.melanoxy.noteelus.core.notee.format.TextAndSelection
import com.melanoxy.noteelus.core.notee.format.TextColor
import com.melanoxy.noteelus.core.notee.format.clearFormatting
import com.melanoxy.noteelus.core.notee.format.insertField
import com.melanoxy.noteelus.core.notee.format.insertGraph
import com.melanoxy.noteelus.core.notee.format.linkEdit
import com.melanoxy.noteelus.core.notee.format.withLinkField
import com.melanoxy.noteelus.core.notee.format.insertTableOrRow
import com.melanoxy.noteelus.core.notee.format.setHeading
import com.melanoxy.noteelus.core.notee.format.toggleBold
import com.melanoxy.noteelus.core.notee.format.toggleItalic
import com.melanoxy.noteelus.core.notee.format.toggleStrikethrough
import com.melanoxy.noteelus.core.notee.format.toggleTextColor
import com.melanoxy.noteelus.core.notee.format.toggleUnderline
import com.melanoxy.noteelus.feature.editor.EditorScreen
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.snackbar_toolbar_newer_version
import com.melanoxy.noteelus.core.resources.toolbar_bold
import com.melanoxy.noteelus.core.resources.toolbar_color_red
import com.melanoxy.noteelus.core.resources.toolbar_field
import com.melanoxy.noteelus.core.resources.toolbar_graph
import com.melanoxy.noteelus.core.resources.toolbar_heading_1
import com.melanoxy.noteelus.core.resources.toolbar_link
import com.melanoxy.noteelus.core.resources.toolbar_remove_syntax
import com.melanoxy.noteelus.core.resources.toolbar_strikethrough
import com.melanoxy.noteelus.core.resources.toolbar_table
import com.melanoxy.noteelus.core.resources.toolbar_text_color
import com.melanoxy.noteelus.core.resources.toolbar_text_size
import com.melanoxy.noteelus.core.resources.toolbar_undo
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// The buttons and menus of the toolbar, clicked on the real editor screen, and their keys: each one
// changes the open note through the session as one step, and leaves the field with the selection
// the formatting function gives back
class ToolbarFormattingTest {

    private val app = EditorTestApp()
    private val realLocale = Locale.getDefault()

    // The editor pane of a narrow window puts the last buttons in a menu
    private var editorWidth by mutableStateOf(800.dp)

    // A Back that nothing on the screen took, as the system would get it: on a phone the app goes
    private val backsLeftToTheSystem = AtomicInteger()

    private val screen = TestScene {
        NavigationBackHandler(
            rememberNavigationEventState(NavigationEventInfo.None),
            onBackCompleted = { backsLeftToTheSystem.incrementAndGet() }
        )
        CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(800.dp, 600.dp)) {
            Box(Modifier.width(editorWidth)) {
                EditorScreen(
                    editorUiState = app.editorViewModel.editorUiState,
                    onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                    onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed
                )
            }
        }
    }

    @AfterTest
    fun closeApp() {
        screen.close()
        app.close()
        Locale.setDefault(realLocale)
    }

    // ---- INLINE ----

    // Two words selected are one mark: on desktop the click must not take the focus from the note
    // first, or the field would drop the selection to its end and only the last word would be bold
    @Test
    fun boldMarksTheSelectionAndOneUndoTakesItBack() = runBlocking {
        openNote("alpha beta gamma")
        selectInTheField(TextRange(0, 10))

        clickOnScreen(Res.string.toolbar_bold)

        assertTheNoteBecomes("**alpha beta** gamma", TextAndSelection::toggleBold)
        clickUndoAndWaitForTheNoteAsItWas()
    }

    // A menu takes the click, and the note keeps the focus and the selection the colour goes around
    @Test
    fun aColourOfTheMenuGoesAroundTheSelection() = runBlocking {
        openNote("alpha beta gamma")
        selectInTheField(TextRange(6, 16))

        clickOnScreen(Res.string.toolbar_text_color)
        clickMenuEntry(Res.string.toolbar_color_red)

        assertTheNoteBecomes("alpha :red[beta gamma]") { it.toggleTextColor(TextColor.Red) }
        clickUndoAndWaitForTheNoteAsItWas()
    }

    @Test
    fun strikethroughIsAButtonOfItsOwn() = runBlocking {
        openNote("alpha beta")
        selectInTheField(TextRange(0, 5))

        clickOnScreen(Res.string.toolbar_strikethrough)

        assertTheNoteBecomes("~~alpha~~ beta", TextAndSelection::toggleStrikethrough)
        clickUndoAndWaitForTheNoteAsItWas()
    }

    // The menu leaves the focus in the note, so Back does not reach it: the toolbar closes it,
    // or Back would take the app away with the menu still open
    @Test
    fun backClosesAMenuAndLeavesTheAppAlone() = runBlocking {
        openNote("alpha")
        selectInTheField(TextRange(5))
        clickOnScreen(Res.string.toolbar_text_color)
        val red = getString(Res.string.toolbar_color_red)
        val isRed: (SemanticsNode) -> Boolean = { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == red } == true
        }
        app.waitUntil("the menu shows '$red'") { screen.boundsOf(isRed) != null }

        screen.pressKey(Key.Escape)

        app.waitUntil("the menu is closed") { screen.boundsOf(isRed) == null }
        assertEquals(0, backsLeftToTheSystem.get())
        assertEquals("alpha", app.editorText)
        screen.pressKey(Key.Escape)
        app.waitUntil("a Back with no menu is the system's") { backsLeftToTheSystem.get() == 1 }
    }

    // ---- LINE ----

    // Each line the selection touches becomes a title, and the field still selects the same words
    @Test
    fun theSizeMenuMakesEachLineSelectedATitle() = runBlocking {
        openNote("alpha\nbeta\ngamma")
        selectInTheField(TextRange(2, 8))

        clickOnScreen(Res.string.toolbar_text_size)
        clickMenuEntry(Res.string.toolbar_heading_1)

        assertTheNoteBecomes("# alpha\n# beta\ngamma") { it.setHeading(1) }
        clickUndoAndWaitForTheNoteAsItWas()
    }

    // ---- INSERT ----

    // The words the button writes are in the language of the app, here French, the user's own
    @Test
    fun aGraphComesUnderTheLineWithItsTitleSelected() = runBlocking {
        Locale.setDefault(Locale.FRANCE)
        openNote("alpha")
        selectInTheField(TextRange(5))

        clickOnScreen(Res.string.toolbar_graph)

        assertTheNoteBecomes("alpha\n```graph-line Titre\nx: [1, 2, 3]\ny: [8, 12, 16]\n```") { it.insertGraph("Titre") }
        assertEquals("Titre", app.editorText.substring(app.selection.min, app.selection.max))
        clickUndoAndWaitForTheNoteAsItWas()
    }

    @Test
    fun aTableComesWithItsFirstColumnSelectedInEnglishToo() = runBlocking {
        Locale.setDefault(Locale.US)
        openNote("alpha")
        selectInTheField(TextRange(5))

        clickOnScreen(Res.string.toolbar_table)

        assertTheNoteBecomes("alpha\n| Column 1 | Column 2 |\n|---|---|\n|  |  |") { it.insertTableOrRow("Column 1", "Column 2") }
        clickUndoAndWaitForTheNoteAsItWas()
    }

    @Test
    fun aFieldGoesOnALineOfItsOwnWithTheCaretOnItsValue() = runBlocking {
        Locale.setDefault(Locale.FRANCE)
        openNote("alpha")
        selectInTheField(TextRange(5))

        clickOnScreen(Res.string.toolbar_field)

        assertTheNoteBecomes("alpha\n::var[Libellé]{champ=}") { it.insertField("Libellé", "champ") }
        clickUndoAndWaitForTheNoteAsItWas()
    }

    @Test
    fun aLinkGoesAroundTheSelection() = runBlocking {
        openNote("see the site")
        selectInTheField(TextRange(8, 12))

        clickOnScreen(Res.string.toolbar_link)
        typeTheAddress("example.com")

        assertTheNoteBecomes("see the [site](https://example.com)") { it.withLinkField(it.linkEdit()!!, "site", "example.com")!! }
        clickUndoAndWaitForTheNoteAsItWas()
    }

    // The link field, a popup, takes the keys: the address is typed in it, and Enter writes the link
    private suspend fun typeTheAddress(address: String) {
        app.waitUntil("the link field has the focus") { screen.topFocusedFieldText == "" }
        screen.typeText(address)
        app.waitUntil("the link field shows $address") { screen.topFocusedFieldText == address }
        screen.pressKey(Key.Enter)
    }

    // In a narrow window the button is in the menu at the end of the toolbar, which does not take
    // the focus from the note either
    @Test
    fun aButtonInTheMenuOfANarrowToolbarWorksTheSame() = runBlocking {
        editorWidth = 400.dp
        openNote("see the site")
        selectInTheField(TextRange(8, 12))

        screen.clickOn { it.isLabelled("Plus d'options") }
        clickMenuEntry(Res.string.toolbar_link)
        typeTheAddress("example.com")

        assertTheNoteBecomes("see the [site](https://example.com)") { it.withLinkField(it.linkEdit()!!, "site", "example.com")!! }
        clickUndoAndWaitForTheNoteAsItWas()
    }

    // Narrower still, the colour menu is itself in that menu
    @Test
    fun aMenuInTheMenuOfANarrowToolbarWorksTheSame() = runBlocking {
        // Narrow enough for the colour menu to be in the « ⋮ » now that a dot counts for its own width
        editorWidth = 240.dp
        openNote("alpha beta gamma")
        selectInTheField(TextRange(6, 16))

        screen.clickOn { it.isLabelled("Plus d'options") }
        clickMenuEntry(Res.string.toolbar_text_color)
        clickMenuEntry(Res.string.toolbar_color_red)

        assertTheNoteBecomes("alpha :red[beta gamma]") { it.toggleTextColor(TextColor.Red) }
        clickUndoAndWaitForTheNoteAsItWas()
    }

    // ---- CLEAR ----

    @Test
    fun clearFormattingTakesTheMarksOutOfTheLinesSelected() = runBlocking {
        openNote("**alpha** :red[beta]\n# gamma")
        selectInTheField(TextRange(2, 15))

        clickOnScreen(Res.string.toolbar_remove_syntax)

        assertTheNoteBecomes("alpha beta\n# gamma", TextAndSelection::clearFormatting)
        clickUndoAndWaitForTheNoteAsItWas()
    }

    // ---- A NOTE OF A NEWER NOTEE ----

    // What this app does not know would be lost: the buttons and their keys leave the note as it
    // is and say why. The user can still type in it
    @Test
    fun aNoteOfANewerNoteeIsLeftAsItIsAndCanStillBeTyped() = runBlocking {
        openNote("::notee{v=2}\nalpha")
        selectInTheField(TextRange(13, 18))

        clickOnScreen(Res.string.toolbar_bold)
        screen.pressKey(Key.I, withCommandKey = true)
        app.settle()

        assertEquals("::notee{v=2}\nalpha", app.editorText)
        val message = getString(Res.string.snackbar_toolbar_newer_version)
        assertEquals(listOf(message, message), app.noteeManager.snackbars.map { it.toTextString() })
        screen.typeText("beta")
        app.waitForEditorText("::notee{v=2}\nbeta")
    }

    // ---- KEYS ----

    // Cmd on the Mac, Ctrl elsewhere, in the field that has the focus. Each is a step Cmd+Z takes back
    @Test
    fun theKeysBoldItalicizeAndUnderline() = runBlocking {
        openNote("alpha beta gamma")
        selectInTheField(TextRange(6, 10))

        screen.pressKey(Key.B, withCommandKey = true)
        assertTheNoteBecomes("alpha **beta** gamma", TextAndSelection::toggleBold)
        screen.pressKey(Key.I, withCommandKey = true)
        assertTheNoteBecomes("alpha ***beta*** gamma", TextAndSelection::toggleItalic)
        screen.pressKey(Key.U, withCommandKey = true)
        assertTheNoteBecomes("alpha ***:u[beta]*** gamma", TextAndSelection::toggleUnderline)

        screen.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText("alpha ***beta*** gamma")
        screen.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText("alpha **beta** gamma")
        screen.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText("alpha beta gamma")
        assertEquals(TextRange(6, 10), app.selection)
    }

    // ---- TOOLTIPS ----

    // On desktop the tooltip of a button names its keys, with the Mac's symbols there
    @Test
    fun theTooltipOfAButtonNamesItsKeys() = runBlocking {
        openNote("alpha")
        listOf(Res.string.toolbar_bold to KeyShortcut.BOLD, Res.string.toolbar_undo to KeyShortcut.UNDO).forEach { (label, shortcut) ->
            val name = getString(label)
            val button = checkNotNull(screen.boundsOf { it.isLabelled(name) })
            screen.hoverAt(button.center.x, button.center.y)
            // The keys follow the name, muted (docs/design/menus.md)
            val tooltip = "$name  ${shortcut.keysName(getPlatform().platformOs)}"
            app.waitUntil("the tooltip says '$tooltip'") { screen.texts.any { it.first == tooltip } }
            screen.hoverAt(0f, 0f)
        }
    }

    // ---- HELPERS ----

    private lateinit var before: TextAndSelection

    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        app.settle()
    }

    // The user is in the note with part of it selected, as a drag leaves it
    private suspend fun selectInTheField(selection: TextRange) {
        screen.clickAt(minOf(EDITOR_FIRST_LINE_X, editorWidth.value / 2), EDITOR_FIRST_LINE_Y) // in a narrow pane too
        app.waitUntil("the field has the focus") { screen.focusedFieldSelection != null }
        app.select(selection)
        waitForTheFieldToSelect(selection)
        app.settle()
        before = TextAndSelection(app.editorText, app.selection)
    }

    // The note holds the text, with the selection the function gives back, and the field still has
    // the focus and shows it, for the user to go on typing. The next step starts from there
    private suspend fun assertTheNoteBecomes(text: String, function: (TextAndSelection) -> TextAndSelection) {
        val expected = function(before)
        assertEquals(text, expected.text, "The function itself gives another text")
        app.waitForEditorText(text)
        assertEquals(expected.selection, app.selection)
        waitForTheFieldToSelect(expected.selection)
        first = first ?: before
        before = expected
    }

    private var first: TextAndSelection? = null

    // One Undo gives the note back as it was before the first step, its selection with it
    private suspend fun clickUndoAndWaitForTheNoteAsItWas() {
        val asItWas = checkNotNull(first)
        clickOnScreen(Res.string.toolbar_undo)
        app.waitForEditorText(asItWas.text)
        assertEquals(asItWas.selection, app.selection)
    }

    private suspend fun waitForTheFieldToSelect(selection: TextRange) {
        app.waitUntil("the field shows $selection selected, it shows ${screen.focusedFieldSelection}") {
            screen.focusedFieldSelection == selection
        }
    }

    private fun SemanticsNode.isLabelled(label: String) =
        config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true

    private suspend fun clickOnScreen(label: StringResource) {
        val text = getString(label)
        screen.clickOn { it.isLabelled(text) }
    }

    private suspend fun clickMenuEntry(label: StringResource) {
        val text = getString(label)
        val isTheEntry: (SemanticsNode) -> Boolean = { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
        }
        app.waitUntil("the menu shows '$text'") { screen.boundsOf(isTheEntry) != null }
        screen.clickOn(isTheEntry)
    }
}
