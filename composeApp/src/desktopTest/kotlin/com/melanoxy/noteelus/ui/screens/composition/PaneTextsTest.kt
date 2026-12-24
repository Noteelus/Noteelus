package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.core.notee.NoteePaneText
import com.melanoxy.noteelus.core.notee.NoteeShownValue
import com.melanoxy.noteelus.core.notee.noteePaneTextEditOf
import com.melanoxy.noteelus.core.notee.NoteeCalloutType
import com.melanoxy.noteelus.feature.editor.composition.NoteePaneTextWriter
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.feature.pane.NoteeFocusRequest
import com.melanoxy.noteelus.feature.pane.NoteePaneBlock
import com.melanoxy.noteelus.feature.pane.NoteeShownEditing
import com.melanoxy.noteelus.feature.pane.NoteeShownKey
import com.melanoxy.noteelus.feature.pane.NoteeShownTextEditor
import com.melanoxy.noteelus.feature.pane.NoteeShownWritten
import com.melanoxy.noteelus.feature.pane.PANE_DETAILS_EMPTY_BODY_TAG
import com.melanoxy.noteelus.feature.pane.typed
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_attachment_caption_title
import com.melanoxy.noteelus.core.resources.composition_callout_tip
import com.melanoxy.noteelus.core.resources.composition_details_title
import com.melanoxy.noteelus.core.resources.composition_menu_indent
import com.melanoxy.noteelus.core.resources.composition_menu_title_level
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Titles, list items, quotes, callouts, section titles and code typed in in the rendered pane, and
// the menus of titles, callouts, items, attachments and dividers (docs/design/pane-editable.md, 6f)
class PaneTextsTest {

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession

    private val platformUriHandler = object : UriHandler {
        override fun openUri(uri: String) {}
    }

    private val scene = TestScene {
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

    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
    }

    private val field get() = scene.focusedFieldText

    private suspend fun waitForField(text: String) {
        app.waitUntil("the text with the focus shows '$text', it shows '$field'") { field == text }
    }

    // A click just after the end of the last line of the text that shows this
    private suspend fun clickAtTheEndOf(shown: String) {
        app.waitUntil("'$shown' is drawn") { scene.texts.any { it.first == shown } }
        val bounds = scene.texts.first { it.first == shown }.second
        scene.clickAt(bounds.right - 2, bounds.bottom - 4)
        waitForField(shown)
        app.waitUntil("the caret is at the end of '$shown'") { scene.focusedFieldSelection == TextRange(shown.length) }
    }

    // A double click just after the end of the last line of the text that shows this
    private suspend fun doubleClickAtTheEndOf(shown: String) {
        app.waitUntil("'$shown' is drawn") { scene.texts.any { it.first == shown } }
        val bounds = scene.texts.first { it.first == shown }.second
        scene.doubleClickAt(bounds.right - 2, bounds.bottom - 4)
        waitForField(shown)
        app.waitUntil("the caret is at the end of '$shown'") { scene.focusedFieldSelection == TextRange(shown.length) }
    }

    // The empty paragraph a key opened has the focus, and no other text is typed in
    private suspend fun waitForTheNewParagraph() {
        app.waitUntil("the new paragraph has the focus") {
            app.renderedItems.any { it.key.contains("paragraph-new") } && scene.textFields.size == 1 && field == ""
        }
    }

    private fun press(key: Key, withShift: Boolean = false) {
        scene.pressKey(key, withShift = withShift)
        scene.renderFrame()
    }

    private suspend fun undo(note: String) {
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText(note)
    }

    private inline fun <reified T : CompositionItem> item(): T = app.renderedItems.filterIsInstance<T>().single()

    // ---- TITLE ----

    @Test
    fun aTitleIsTypedInAfterItsMarksAndUndoneInOneStep() = runBlocking {
        openNote("# Courses **vite**")
        clickAtTheEndOf("Courses vite")
        scene.typeText(" !")
        app.waitForEditorText("# Courses **vite !**")
        waitForField("Courses vite !")
        undo("# Courses **vite**")
    }

    @Test
    fun enterEndsATitleWithANewParagraphThatTakesTheFocus() = runBlocking {
        openNote("# Courses\n\nFin")
        clickAtTheEndOf("Courses")
        press(Key.Enter)
        app.waitForEditorText("# Courses\n\n\n\nFin")
        waitForTheNewParagraph()
        scene.typeText("x")
        app.waitForEditorText("# Courses\n\nx\n\nFin")
        waitForField("x")
        undo("# Courses\n\n\n\nFin")
        undo("# Courses\n\nFin")
    }

    @Test
    fun aTitlesLevelRewritesOnlyItsMarks() = runBlocking {
        openNote("# Courses")
        app.waitUntil("the title is read") { app.renderedItems.any { it is CompositionItem.Title } }
        val title = item<CompositionItem.Title>()
        assertEquals(1, title.uiState.level)
        app.ui { title.uiState.onLevel!!(2) }
        app.waitForEditorText("## Courses")
        undo("# Courses")
        // Its menu offers the levels
        app.waitUntil("the title is drawn at its level") {
            item<CompositionItem.Title>().uiState.level == 1 && scene.texts.any { it.first == "Courses" }
        }
        val bounds = scene.texts.first { it.first == "Courses" }.second
        scene.rightClickAt(bounds.center.x, bounds.center.y)
        scene.renderFrame()
        val level = getString(Res.string.composition_menu_title_level)
        app.waitUntil("the menu shows Level") { scene.texts.any { it.first == level } }
    }

    // ---- LIST AND BOX ----

    @Test
    fun enterAtTheEndOfAnItemWritesAnEmptyBoxThatTakesTheFocus() = runBlocking {
        openNote("- [x] pain")
        clickAtTheEndOf("pain")
        press(Key.Enter)
        app.waitForEditorText("- [x] pain\n- [ ] ")
        waitForField("")
        scene.typeText("lait")
        app.waitForEditorText("- [x] pain\n- [ ] lait")
        undo("- [x] pain\n- [ ] ")
        undo("- [x] pain")
    }

    @Test
    fun enterAfterANumberedItemWritesTheNextNumber() = runBlocking {
        openNote("1. a\n3. b")
        clickAtTheEndOf("a")
        press(Key.Enter)
        app.waitForEditorText("1. a\n2. \n3. b")
        waitForField("")
        undo("1. a\n3. b")
    }

    @Test
    fun enterOnAnEmptyItemEndsTheListWithAParagraph() = runBlocking {
        openNote("- a")
        clickAtTheEndOf("a")
        press(Key.Enter)
        app.waitForEditorText("- a\n- ")
        waitForField("")
        press(Key.Enter)
        app.waitForEditorText("- a\n\n")
        // The empty item's own field is gone from the screen
        app.waitUntil("the list has one item on the screen") { scene.texts.count { it.first == "•" } == 1 }
        waitForTheNewParagraph()
        scene.typeText("x")
        app.waitForEditorText("- a\n\nx")
        undo("- a\n\n")
        undo("- a\n- ")
    }

    @Test
    fun backspaceAtTheStartOfAnEmptyItemGoesToTheEndOfTheOneAbove() = runBlocking {
        openNote("- a\n- b")
        clickAtTheEndOf("a")
        press(Key.Enter)
        app.waitForEditorText("- a\n- \n- b")
        waitForField("")
        press(Key.Backspace)
        app.waitForEditorText("- a\n- b")
        waitForField("a")
        assertEquals(TextRange(1), scene.focusedFieldSelection)
        scene.typeText("z")
        app.waitForEditorText("- az\n- b")
        undo("- a\n- b")
        undo("- a\n- \n- b")
        undo("- a\n- b")
    }

    @Test
    fun aKeyTypedBeforeTheNewItemIsDrawnLandsInIt() = runBlocking {
        openNote("- a\n- b")
        clickAtTheEndOf("a")
        press(Key.Enter)
        // The next key comes before the pane has read the note and drawn the new item
        scene.isFrozen = true
        scene.typeText("x")
        scene.isFrozen = false
        app.waitForEditorText("- a\n- x\n- b")
        waitForField("x")
        scene.typeText("y")
        app.waitForEditorText("- a\n- xy\n- b")
        undo("- a\n- \n- b")
        undo("- a\n- b")
    }

    @Test
    fun aKeyTypedBeforeTheNewParagraphIsDrawnLandsInIt() = runBlocking {
        openNote("# T\n\nFin")
        clickAtTheEndOf("T")
        press(Key.Enter)
        scene.isFrozen = true
        scene.typeText("x")
        scene.isFrozen = false
        app.waitForEditorText("# T\n\nx\n\nFin")
        waitForField("x")
    }

    @Test
    fun whatWasHeldForATextThatNeverTookTheFocusIsTypedWhereItWas() {
        var note = "# caf"
        val elsewhere = NoteeFocusRequest(0)
        val editing = NoteeShownEditing(
            block = NoteePaneBlock(0, note),
            write = { _, base, _, from, to, typed, _ ->
                noteePaneTextEditOf(note, 0, base, NoteePaneText.Title, from, to, typed)?.let { (block, text) ->
                    note = block
                    NoteeShownWritten.Written(NoteePaneBlock(0, block), AnnotatedString(text))
                } ?: NoteeShownWritten.Refused
            },
            isInNote = { it.text == note }, onUndo = {}, onRedo = {}, onFocusChange = { _, _ -> },
            focusSentElsewhere = { elsewhere.takeIf { !it.isTaken } },
        )
        val editor = NoteeShownTextEditor(AnnotatedString("caf"), NoteePaneBlock(0, note), editing)
        editor.startAt(3)
        editor.onValueChange(TextFieldValue("café", TextRange(4)))
        assertEquals("# caf", note)
        assertEquals("caf", editor.value.text)
        assertEquals(elsewhere, editor.holdsFor)
        editor.typeHeld(elsewhere)
        assertEquals("# café", note)
        // Held text is typed once only
        editor.typeHeld(elsewhere)
        assertEquals("# café", note)
    }

    @Test
    fun heldLettersAndEnterAreTypedAsTheKeysTheyWere() {
        var note = "# caf"
        val enters = mutableListOf<Int>()
        val request = NoteeFocusRequest(3)
        val editing = NoteeShownEditing(
            block = NoteePaneBlock(0, note),
            write = { _, base, _, from, to, typed, _ ->
                noteePaneTextEditOf(note, 0, base, NoteePaneText.Title, from, to, typed)?.let { (block, text) ->
                    note = block
                    NoteeShownWritten.Written(NoteePaneBlock(0, block), AnnotatedString(text))
                } ?: NoteeShownWritten.Refused
            },
            isInNote = { it.text == note }, onUndo = {}, onRedo = {}, onFocusChange = { _, _ -> },
            onKey = { key, _, caret, _, _ -> if (key == NoteeShownKey.Enter) enters += caret; key == NoteeShownKey.Enter },
        )
        val editor = NoteeShownTextEditor(AnnotatedString("caf"), NoteePaneBlock(0, note), editing)
        editor.startAt(3)
        request.held.append("é\n")
        editor.typeHeld(request)
        assertEquals("# café", note)
        assertEquals(listOf(4), enters)
    }

    @Test
    fun backspaceAtTheStartOfAFilledItemJoinsItToTheOneAbove() = runBlocking {
        openNote("- a\n- bc")
        clickAtTheEndOf("bc")
        press(Key.DirectionLeft)
        press(Key.DirectionLeft)
        app.waitUntil("the caret is at the start of the item") { scene.focusedFieldSelection == TextRange(0) }
        press(Key.Backspace)
        app.waitForEditorText("- abc")
        waitForField("abc")
        app.waitUntil("the caret is where the two items met") { scene.focusedFieldSelection == TextRange(1) }
    }

    @Test
    fun enterOnAnEmptyItemInsideAListSplitsItWithAParagraph() = runBlocking {
        openNote("- a\n- b")
        clickAtTheEndOf("a")
        press(Key.Enter)
        app.waitForEditorText("- a\n- \n- b")
        waitForField("")
        press(Key.Enter)
        app.waitForEditorText("- a\n\n\n\n- b")
        app.waitUntil("the lists have one item each on the screen") { scene.texts.count { it.first == "•" } == 2 }
        waitForTheNewParagraph()
        scene.typeText("x")
        app.waitForEditorText("- a\n\nx\n\n- b")
        undo("- a\n\n\n\n- b")
        undo("- a\n- \n- b")
    }

    @Test
    fun backspaceOnAnEmptyFirstItemMakesItAParagraph() = runBlocking {
        openNote("- \n- b")
        app.waitUntil("the list is drawn") { scene.texts.count { it.first == "•" } == 2 }
        val bullet = scene.texts.first { it.first == "•" }.second
        scene.clickAt(bullet.right + 30, bullet.center.y)
        waitForField("")
        press(Key.Backspace)
        app.waitForEditorText("\n\n- b")
        waitForTheNewParagraph()
        // The paragraph above the list has the focus, and the item b none
        app.waitUntil("the paragraph above the list has the focus") {
            val list = scene.texts.firstOrNull { it.first == "•" }?.second
            val focused = scene.focusedBounds
            list != null && focused != null && focused.bottom <= list.top
        }
        scene.typeText("x")
        app.waitForEditorText("x\n\n- b")
        undo("\n\n- b")
        undo("- \n- b")
    }

    @Test
    fun tabAndShiftTabIndentAnItemByTwoSpaces() = runBlocking {
        openNote("- a\n- b")
        clickAtTheEndOf("b")
        press(Key.Tab)
        app.waitForEditorText("- a\n  - b")
        waitForField("b")
        // At once, before the pane has read the indented item
        press(Key.Tab, withShift = true)
        app.waitForEditorText("- a\n- b")
        waitForField("b")
        scene.typeText("c")
        app.waitForEditorText("- a\n- bc")
        undo("- a\n- b")
        undo("- a\n  - b")
        undo("- a\n- b")
    }

    @Test
    fun anItemsMenuIndentsIt() = runBlocking {
        openNote("- a\n- b")
        app.waitUntil("the list is drawn") { scene.texts.any { it.first == "b" } }
        val bounds = scene.texts.first { it.first == "b" }.second
        scene.rightClickAt(bounds.center.x, bounds.center.y)
        scene.renderFrame()
        val indent = getString(Res.string.composition_menu_indent)
        app.waitUntil("the menu shows Indent") { scene.texts.any { it.first == indent } }
        val entry = scene.texts.first { it.first == indent }.second
        scene.clickAt(entry.center.x, entry.center.y)
        app.waitForEditorText("- a\n  - b")
        undo("- a\n- b")
    }

    @Test
    fun aBoxStillTogglesAndItsTextIsTypedIn() = runBlocking {
        openNote("- [ ] pain")
        clickAtTheEndOf("pain")
        scene.typeText("s")
        app.waitForEditorText("- [ ] pains")
        app.ui { item<CompositionItem.ItemList>().uiState.items.single().onCheckedChange(true) }
        app.waitForEditorText("- [x] pains")
        undo("- [ ] pains")
        undo("- [ ] pain")
    }

    // ---- QUOTE AND CALLOUT ----

    @Test
    fun enterInAQuoteWritesANewLineAndOnAnEmptyLastLineEndsIt() = runBlocking {
        openNote("> a")
        clickAtTheEndOf("a")
        press(Key.Enter)
        app.waitForEditorText("> a\n> ")
        scene.typeText("b")
        app.waitForEditorText("> a\n> b")
        press(Key.Enter)
        app.waitForEditorText("> a\n> b\n> ")
        press(Key.Enter)
        app.waitForEditorText("> a\n> b\n\n")
        waitForTheNewParagraph()
        scene.typeText("c")
        app.waitForEditorText("> a\n> b\n\nc")
        undo("> a\n> b\n\n")
        undo("> a\n> b\n> ")
    }

    @Test
    fun enterOnAQuotesLineAboveAnEmptyOneWritesANewLine() = runBlocking {
        openNote("> a\n> ")
        app.waitUntil("the quote is drawn") { scene.texts.any { it.first == "a\n" } }
        val bounds = scene.texts.first { it.first == "a\n" }.second
        scene.clickAt(bounds.right - 2, bounds.top + 6)
        app.waitUntil("the caret is after a") { scene.focusedFieldSelection == TextRange(1) }
        press(Key.Enter)
        app.waitForEditorText("> a\n> \n> ")
    }

    @Test
    fun aTitleTypedInACalloutWithoutOneGoesAfterItsMarker() = runBlocking {
        openNote("> [!tip]")
        // The name of its type shows where its title goes
        clickAtTheEndOfPlaceholder(getString(Res.string.composition_callout_tip))
        scene.typeText("Sacs")
        app.waitForEditorText("> [!tip] Sacs")
        waitForField("Sacs")
        undo("> [!tip]")
    }

    private suspend fun clickAtTheEndOfPlaceholder(shown: String) {
        app.waitUntil("'$shown' is drawn") { scene.texts.any { it.first == shown } }
        val bounds = scene.texts.first { it.first == shown }.second
        scene.clickAt(bounds.right - 2, bounds.center.y)
        waitForField("")
    }

    private suspend fun doubleClickAtTheEndOfPlaceholder(shown: String) {
        app.waitUntil("'$shown' is drawn") { scene.texts.any { it.first == shown } }
        val bounds = scene.texts.first { it.first == shown }.second
        scene.doubleClickAt(bounds.right - 2, bounds.center.y)
        waitForField("")
    }

    @Test
    fun enterInACalloutsTitleOpensItsFirstLine() = runBlocking {
        openNote("> [!tip] Sacs")
        clickAtTheEndOf("Sacs")
        press(Key.Enter)
        app.waitForEditorText("> [!tip] Sacs\n> ")
        waitForField("")
        scene.typeText("Prendre")
        app.waitForEditorText("> [!tip] Sacs\n> Prendre")
        undo("> [!tip] Sacs\n> ")
        undo("> [!tip] Sacs")
    }

    @Test
    fun aCalloutsLinesAreTypedInAsAQuote() = runBlocking {
        openNote("> [!note] T\n> a")
        clickAtTheEndOf("a")
        scene.typeText("b")
        app.waitForEditorText("> [!note] T\n> ab")
        press(Key.Enter)
        app.waitForEditorText("> [!note] T\n> ab\n> ")
        // Enter on its empty last line ends the callout, as a quote
        press(Key.Enter)
        app.waitForEditorText("> [!note] T\n> ab\n\n")
        waitForTheNewParagraph()
        undo("> [!note] T\n> ab\n> ")
        // The line typed with Enter is part of the burst it ends
        undo("> [!note] T\n> a")
    }

    @Test
    fun aCalloutsTypeRewritesOnlyItsWord() = runBlocking {
        openNote("> [!tip] Sacs\n> a")
        app.waitUntil("the callout is read") { app.renderedItems.any { it is CompositionItem.Callout } }
        app.ui { item<CompositionItem.Callout>().onType!!(NoteeCalloutType.Warning) }
        app.waitForEditorText("> [!warning] Sacs\n> a")
        undo("> [!tip] Sacs\n> a")
    }

    // ---- DETAILS ----

    @Test
    fun aSectionsTitleIsTypedInWithItsBracketEscaped() = runBlocking {
        openNote(":::details[Titre]\nx\n:::")
        app.waitUntil("'Titre' is drawn") { scene.texts.any { it.first == "Titre" } }
        val titleBounds = scene.texts.first { it.first == "Titre" }.second
        // A single click on the title opens/closes the section without opening title editing
        scene.clickAt(titleBounds.center.x, titleBounds.center.y)
        app.waitUntil("section opens on single click") { scene.renderFrame(); scene.texts.any { it.first == "x" } }
        assertNull(field)
        Thread.sleep(350)
        scene.clickAt(titleBounds.center.x, titleBounds.center.y)
        app.waitUntil("section closes on single click") { scene.renderFrame(); scene.texts.none { it.first == "x" } }
        assertNull(field)

        Thread.sleep(350)
        doubleClickAtTheEndOf("Titre")
        // A double click on its title types in it and leaves it closed
        assertTrue(scene.texts.none { it.first == "x" })
        scene.typeText("]")
        app.waitForEditorText(":::details[Titre\\]]\nx\n:::")
        waitForField("Titre]")
        undo(":::details[Titre]\nx\n:::")
        waitForField("Titre")
        // Enter writes nothing in it
        press(Key.Enter)
        app.settle()
        assertEquals(":::details[Titre]\nx\n:::", app.editorText)
    }

    @Test
    fun aSectionWithoutATitleGetsOneInBrackets() = runBlocking {
        openNote(":::details\nx\n:::")
        val placeholder = getString(Res.string.composition_details_title)
        app.waitUntil("'$placeholder' is drawn") { scene.texts.any { it.first == placeholder } }
        val placeholderBounds = scene.texts.first { it.first == placeholder }.second
        scene.clickAt(placeholderBounds.center.x, placeholderBounds.center.y)
        app.waitUntil("section opens on placeholder single click") { scene.renderFrame(); scene.texts.any { it.first == "x" } }
        assertNull(field)
        Thread.sleep(350)
        scene.clickAt(placeholderBounds.center.x, placeholderBounds.center.y)
        app.waitUntil("section closes on placeholder single click") { scene.renderFrame(); scene.texts.none { it.first == "x" } }

        Thread.sleep(350)
        doubleClickAtTheEndOfPlaceholder(placeholder)
        scene.typeText("Plus")
        app.waitForEditorText(":::details[Plus]\nx\n:::")
        undo(":::details\nx\n:::")
    }

    @Test
    fun clickingTitleBarTogglesAndDoubleClickEditsOpenOrEmptyBarWithoutToggling() = runBlocking {
        openNote(":::details[Titre]\nx\n:::")
        app.waitUntil("'Titre' is drawn") { scene.texts.any { it.first == "Titre" } }
        val titleBounds = scene.texts.first { it.first == "Titre" }.second
        // Single click on empty space of the title bar to the right of the title opens the section
        scene.clickAt(titleBounds.right + 40f, titleBounds.center.y)
        app.waitUntil("section opens on empty title bar click") { scene.renderFrame(); scene.texts.any { it.first == "x" } }
        assertNull(field)

        // Double click on the title while open enters editing and keeps the section open
        Thread.sleep(350)
        doubleClickAtTheEndOf("Titre")
        assertTrue(scene.texts.any { it.first == "x" })

        // Single click on the caret icon to the left of the title closes and re-opens without editing
        val caretX = (titleBounds.left - 14f).coerceAtLeast(4f)
        scene.clickAt(caretX, titleBounds.center.y)
        app.waitUntil("section closes on caret click") { scene.renderFrame(); scene.texts.none { it.first == "x" } }
        assertNull(field)
        scene.clickAt(caretX, titleBounds.center.y)
        app.waitUntil("section re-opens on caret click") { scene.renderFrame(); scene.texts.any { it.first == "x" } }
        assertNull(field)
    }

    @Test
    fun aDetailsTitleBarOpensWithoutWaitingForDoubleClickTimeout() = runBlocking {
        openNote(":::details[Titre]\nx\n:::")
        val fastScene = TestScene {
            val platform = LocalViewConfiguration.current
            CompositionLocalProvider(
                LocalUriHandler provides platformUriHandler,
                LocalViewConfiguration provides object : ViewConfiguration by platform {
                    override val doubleTapTimeoutMillis: Long get() = 60_000L
                },
            ) {
                NoteeTheme {
                    CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
                }
            }
        }
        fastScene.use {
            app.waitUntil("'Titre' is drawn") { fastScene.renderFrame(); fastScene.texts.any { it.first == "Titre" } }
            val titleBounds = fastScene.texts.first { it.first == "Titre" }.second
            fastScene.clickAt(titleBounds.center.x, titleBounds.center.y)
            app.waitUntil("section opens immediately without waiting for doubleTapTimeoutMillis") {
                fastScene.renderFrame()
                fastScene.texts.any { it.first == "x" }
            }
            assertNull(fastScene.focusedFieldText)
        }
    }

    @Test
    fun anEmptyOpenSectionCanBeClickedToTypeInside() = runBlocking {
        openNote(":::details[Divers]{open}\n:::")
        val bodyBounds = {
            scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == PANE_DETAILS_EMPTY_BODY_TAG }
        }
        app.waitUntil("empty section shows clickable body") { scene.renderFrame(); bodyBounds() != null }
        val at = bodyBounds()!!.center
        scene.clickAt(at.x, at.y)
        app.waitUntil("focused empty paragraph opens inside section") {
            scene.renderFrame()
            scene.textFields.isNotEmpty()
        }
        // Clicking without typing yet does not modify the note
        assertEquals(":::details[Divers]{open}\n:::", app.editorText)

        scene.typeText("Dedans")
        app.waitForEditorText(":::details[Divers]{open}\nDedans\n:::")
        waitForField("Dedans")
        undo(":::details[Divers]{open}\n:::")
    }

    @Test
    fun aReadOnlyEmptySectionShowsNoEditableHint() = runBlocking {
        openNote("::notee{v=99}\n\n:::details[Divers]{open}\n:::")
        app.waitUntil("details drawn") { scene.renderFrame(); app.renderedItems.any { it is CompositionItem.Details } }
        assertNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == PANE_DETAILS_EMPTY_BODY_TAG })
    }

    // ---- CODE ----

    @Test
    fun aCodeBodyIsPlainTextAndTabWritesFourSpaces() = runBlocking {
        openNote("```kotlin\nval a = 1\n```")
        clickAtTheEndOf("val a = 1")
        press(Key.Tab)
        app.waitForEditorText("```kotlin\nval a = 1    \n```")
        undo("```kotlin\nval a = 1\n```")
        waitForField("val a = 1")
        press(Key.Tab)
        app.waitForEditorText("```kotlin\nval a = 1    \n```")
        // Marks are text in a code block
        scene.typeText("**x**")
        app.waitForEditorText("```kotlin\nval a = 1    **x**\n```")
        waitForField("val a = 1    **x**")
    }

    @Test
    fun aTypedLineThatWouldCloseTheFenceIsRefused() = runBlocking {
        openNote("```\nabc\n```")
        clickAtTheEndOf("abc")
        press(Key.Enter)
        app.waitForEditorText("```\nabc\n\n```")
        scene.typeText("```")
        app.settle()
        assertEquals("```\nabc\n``\n```", app.editorText)
        waitForField("abc\n``")
    }

    @Test
    fun aComponentOfANewerVersionStaysReadOnly() = runBlocking {
        openNote("```data-x\nabc\n```")
        app.waitUntil("the block is read") { app.renderedItems.any { it is CompositionItem.Code } }
        assertNull(item<CompositionItem.Code>().editing)
    }

    // ---- DIVIDER AND ATTACHMENT ----

    @Test
    fun aDividersSupprimerTakesItsLineOut() = runBlocking {
        openNote("a\n\n---\n\nb")
        app.waitUntil("the divider is read") { app.renderedItems.any { it is CompositionItem.Divider } }
        app.ui { item<CompositionItem.Divider>().onDelete!!() }
        app.waitForEditorText("a\n\nb")
        undo("a\n\n---\n\nb")
    }

    @Test
    fun anAttachmentsSupprimerTakesItsEmbedOutAndItsCaptionIsRewritten() = runBlocking {
        openNote("a\n\n![Ticket](t.pdf)\n\nb")
        app.waitUntil("the attachment is read") { app.renderedItems.any { it is CompositionItem.Attachment } }
        val attachment = item<CompositionItem.Attachment>()
        val file = attachment.uiState.files.single()

        // Modifier la légende opens the app's dialog
        app.ui { attachment.uiState.onEditCaption!!(file) }
        assertEquals(Res.string.composition_attachment_caption_title, app.noteeManager.dialogs.last().dialogTitleResourceId)
        app.ui { app.compositionViewModel.writeEmbedCaption(app.bufferId, NoteePaneBlock(3, "![Ticket](t.pdf)"), file, "Reçu [1]") }
        app.waitForEditorText("a\n\n![Reçu \\[1\\]](t.pdf)\n\nb")
        undo("a\n\n![Ticket](t.pdf)\n\nb")

        app.waitUntil("the pane reads the undone note") { item<CompositionItem.Attachment>().uiState.files.single().alt == "Ticket" }
        val again = item<CompositionItem.Attachment>()
        app.ui { again.uiState.onDelete!!(again.uiState.files.single()) }
        app.waitForEditorText("a\n\nb")
        undo("a\n\n![Ticket](t.pdf)\n\nb")
    }

    @Test
    fun theCaptionTypedInTheDialogIsWritten() = runBlocking {
        openNote("![Ticket](t.pdf)")
        app.waitUntil("the attachment is read") { app.renderedItems.any { it is CompositionItem.Attachment } }
        val attachment = item<CompositionItem.Attachment>()
        app.ui { attachment.uiState.onEditCaption!!(attachment.uiState.files.single()) }
        val dialog = app.noteeManager.dialogs.last()
        TestScene { NoteeTheme { dialog.additionalContent!!() } }.use { content ->
            app.waitUntil("the caption is drawn") { content.textFields.any { it.first == "Ticket" } }
            content.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText)?.text == "Ticket" }
            content.renderFrame()
            // The caret is at the start of the caption
            content.typeText("Le ")
            app.waitUntil("the caption is typed") { content.textFields.any { it.first == "Le Ticket" } }
        }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { dialog.onConfirmation() }
        app.waitForEditorText("![Le Ticket](t.pdf)")
        undo("![Ticket](t.pdf)")
    }

    @Test
    fun aBurstBegunOnAnotherReadingOfTheValuesWritesNothing() = runBlocking {
        openNote("# a")
        app.waitUntil("the title is read") { app.renderedItems.any { it is CompositionItem.Title } }
        var result: NoteeShownWritten? = null
        app.ui {
            result = NoteePaneTextWriter(session).write(
                app.bufferId, NoteePaneText.Title, NoteePaneBlock(0, "# a"), "# a", baseShown = "80", from = 2, to = 2,
                typed = "x", burst = Any(), valueOf = { NoteeShownValue("80", isChip = false) }, styled = { AnnotatedString(it) },
            )
        }
        assertEquals(NoteeShownWritten.Stale, result)
        assertEquals("# a", app.editorText)
    }

    @Test
    fun anEmbedLineInsideAParagraphGoesWithItsLineEnd() = runBlocking {
        openNote("a\n![T](t.pdf)\nb")
        app.waitUntil("the attachment is read") { app.renderedItems.any { it is CompositionItem.Attachment } }
        val attachment = item<CompositionItem.Attachment>()
        app.ui { attachment.uiState.onDelete!!(attachment.uiState.files.single()) }
        app.waitForEditorText("a\nb")
        undo("a\n![T](t.pdf)\nb")
    }

    @Test
    fun anEmbedAmongOthersGoesWithItsSpaces() = runBlocking {
        openNote("![a](a.pdf) ![b](b.pdf)")
        app.waitUntil("the attachments are read") { app.renderedItems.count { it is CompositionItem.Attachment } == 2 }
        val first = app.renderedItems.filterIsInstance<CompositionItem.Attachment>().first()
        app.ui { first.uiState.onDelete!!(first.uiState.files.single()) }
        app.waitForEditorText("![b](b.pdf)")
        undo("![a](a.pdf) ![b](b.pdf)")
    }

    // ---- COMPOSING ----

    @Test
    fun aTitleWritesWhatAnInputMethodComposesOnlyOnceCommitted() {
        var note = "# caf"
        val editing = NoteeShownEditing(
            block = NoteePaneBlock(0, note),
            write = { _, base, _, from, to, typed, _ ->
                noteePaneTextEditOf(note, 0, base, NoteePaneText.Title, from, to, typed)?.let { (block, text) ->
                    note = block
                    NoteeShownWritten.Written(NoteePaneBlock(0, block), AnnotatedString(text))
                } ?: NoteeShownWritten.Refused
            },
            isInNote = { it.text == note }, onUndo = {}, onRedo = {}, onFocusChange = { _, _ -> },
        )
        val editor = NoteeShownTextEditor(AnnotatedString("caf"), NoteePaneBlock(0, note), editing)
        editor.startAt(3)
        // A dead key on the Mac: the accent is composed first, and nothing is written
        editor.onValueChange(TextFieldValue("caf´", TextRange(4), composition = TextRange(3, 4)))
        assertEquals("# caf", note)
        editor.onValueChange(TextFieldValue("café", TextRange(4)))
        assertEquals("# café", note)
        assertEquals("café", editor.value.text)
    }

    // ---- READ-ONLY ----

    @Test
    fun aNoteOfANewerVersionIsReadOnlyInThePane() = runBlocking {
        openNote("::notee{v=99}\n# T\n\n- a\n\n> q\n\n> [!tip] c\n\n```\nx\n```\n\n---\n\n![a](a.pdf)\n\n:::details[D]\nd\n:::")
        app.waitUntil("the note is drawn") { app.renderedItems.any { it is CompositionItem.Code } && app.renderedItems.any { it is CompositionItem.Attachment } && app.renderedItems.any { it is CompositionItem.Details } && scene.texts.any { it.first == "T" } }
        assertNull(item<CompositionItem.Title>().uiState.editing)
        assertNull(item<CompositionItem.Title>().uiState.onLevel)
        assertNull(item<CompositionItem.ItemList>().uiState.items.single().editing)
        assertNull(item<CompositionItem.Quote>().editing)
        assertNull(item<CompositionItem.Callout>().titleEditing)
        assertNull(item<CompositionItem.Callout>().onType)
        assertNull(item<CompositionItem.Code>().editing)
        assertNull(item<CompositionItem.Divider>().onDelete)
        assertNull(item<CompositionItem.Attachment>().uiState.onEditCaption)
        assertNull(item<CompositionItem.Attachment>().uiState.onDelete)
        assertNull(item<CompositionItem.Details>().titleEditing)
        val bounds = scene.texts.first { it.first == "T" }.second
        scene.clickAt(bounds.right - 2, bounds.center.y)
        app.settle()
        assertNull(field)
    }
}
