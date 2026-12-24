package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.database.model.KeyShortcut
import com.melanoxy.noteelus.feature.editor.EditorScreen
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.testing.fixtures.RepoPaths
import com.melanoxy.noteelus.core.notee.code.parser.ParseResult
import com.melanoxy.noteelus.core.notee.code.prettify.parser.Prettify
import com.melanoxy.noteelus.core.designsystem.utils.LocalIsSoftKeyboardOpen
import com.melanoxy.noteelus.core.designsystem.utils.LocalSoftKeyboardInUse
import com.melanoxy.noteelus.ui.screens.composition.jsonCodeWithALongString
import com.melanoxy.noteelus.ui.screens.composition.kotlinCodeWithAnUnclosedString
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.searchbar_replace_hint
import org.jetbrains.compose.resources.getString
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

internal const val EDITOR_FIRST_LINE_X = 300f
internal const val EDITOR_FIRST_LINE_Y = 38f

private const val GBOARD = "com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME"
private const val VOICE_TYPING = "com.google.android.tts/com.google.android.apps.speech.tts.googletts.settings.asr.voiceime.VoiceInputMethodService"

// What only exists inside the text field, like its focus and its keys, takes the real editor screen
// with real key events.
class NoteTextFieldTest {

    private val app = EditorTestApp()

    // The texts the field sent, to know that a key did reach it
    private val sentByTheField = CopyOnWriteArrayList<String>()

    // What a phone says of its soft keyboard. Null like on desktop, which has none
    private var isSoftKeyboardOpen by mutableStateOf<Boolean?>(null)

    // The keyboard the phone has in use, which the user can switch to another one
    private var keyboardInUse: String? = GBOARD

    // The window loses the focus when the user goes to another app
    private var isWindowFocused by mutableStateOf(true)
    private val windowInfo = object : WindowInfo {
        override val isWindowFocused get() = this@NoteTextFieldTest.isWindowFocused
    }

    // The editor pane of a phone goes when the user swipes to the rendered note, and comes back
    private var isEditorShown by mutableStateOf(true)

    private val editorUiState = app.editorViewModel.editorUiState.let { state ->
        val change = checkNotNull(state.onFieldValueChange)
        state.copy(onFieldValueChange = { bufferId, baseText, value ->
            sentByTheField += value.text
            change(bufferId, baseText, value)
        })
    }

    private val screen = TestScene {
        CompositionLocalProvider(
            LocalAppConfiguration provides AppConfiguration(800.dp, 600.dp),
            LocalIsSoftKeyboardOpen provides isSoftKeyboardOpen,
            LocalSoftKeyboardInUse provides { keyboardInUse },
            LocalWindowInfo provides windowInfo
        ) {
            if (isEditorShown) EditorScreen(
                editorUiState = editorUiState,
                onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed
            )
        }
    }

    @AfterTest
    fun closeApp() {
        screen.close()
        app.close()
    }

    @Test
    fun loss2_undoAfterSwitchingTabsLeavesTheNoteAlone() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "alpha text", "Two" to "beta text")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("alpha text")
        app.waitForTabs(2)
        app.type("alpha text, edited")

        app.ui { app.clickTab(1) }
        app.waitForEditorText("beta text")
        app.settle()

        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        waitForTheFieldToHaveTheFocus("beta text")

        screen.pressKey(Key.Z, withCommandKey = true)
        app.settle()
        screen.pressKey(Key.Z, withCommandKey = true)
        app.settle()

        assertEquals("beta text", app.editorText)
        assertEquals("beta text", app.databaseText(notes[1].id))
        assertEquals("alpha text, edited", app.databaseText(notes[0].id))
    }

    @Test
    fun undoStillWorksWithinANote() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "alpha text")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("alpha text")
        app.settle()
        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        waitForTheFieldToHaveTheFocus("alpha text")

        app.type("alpha text, edited")
        app.settle()
        screen.pressKey(Key.Z, withCommandKey = true)

        app.waitForEditorText("alpha text")
        app.waitForDatabaseText(notes[0].id, "alpha text")
    }

    @Test
    fun aKeyMeetingTheFieldOfThePreviousNoteIsDropped() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "alpha text", "Two" to "beta")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("alpha text")
        app.waitForTabs(2)
        app.settle()
        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        // Frozen sooner, the key could meet a field still showing the cursor before the click
        waitForTheFieldToHaveTheFocus("alpha text")

        app.ui { screen.isFrozen = true }
        app.ui { app.clickTab(1) }
        app.waitForEditorText("beta")
        app.settle()
        sentByTheField.clear()
        screen.pressKey(Key.DirectionLeft) // sends the text of the first note back, with a new cursor
        assertEquals(listOf("alpha text"), sentByTheField, "The key never reached the old field")
        app.settle()
        app.ui { screen.isFrozen = false }
        app.settle()

        assertEquals("beta", app.editorText)
        app.noteRepository.noteEditorSession.flush()
        assertEquals("beta", app.databaseText(notes[1].id))
        assertEquals("alpha text", app.databaseText(notes[0].id))
    }

    // Rebuilding the field here would drop the focus and close the keyboard while the user types
    @Test
    fun aDraftKeepsItsFieldWhenItBecomesANote() = runBlocking {
        app.settle()
        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        app.settle()

        app.type("draft")
        app.settle()
        screen.pressKey(Key.DirectionLeft)
        app.waitUntil("the field has the focus") { app.cursor == "draft".length - 1 }

        app.waitUntil("the draft is a note") { app.openNoteId != null }
        app.settle()
        screen.pressKey(Key.DirectionLeft)
        app.waitUntil("the field still has the focus") { app.cursor == "draft".length - 2 }
    }

    // Opening another note rebuilds the field: without the focus, the keyboard would close
    @Test
    fun keysTypedAfterSwitchingTabsGoToTheNewNote() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "alpha text", "Two" to "beta")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("alpha text")
        app.waitForTabs(2)
        app.settle()
        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        waitForTheFieldToHaveTheFocus("alpha text")

        // Like a tap on a phone, which leaves the focus in the field. A desktop click gives it to the tab
        app.ui { app.clickTab(1) }
        app.waitForEditorText("beta")
        waitForTheNewFieldToHaveTheFocus()
        screen.typeText("new ")

        app.waitForEditorText("new beta")
        app.waitForDatabaseText(notes[1].id, "new beta")
        assertEquals("alpha text", app.databaseText(notes[0].id))
    }

    @Test
    fun keysTypedAfterCreatingANoteGoToTheNewNote() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "alpha text")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("alpha text")
        app.settle()
        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        waitForTheFieldToHaveTheFocus("alpha text")

        app.ui { app.clickNewNote() }
        app.waitUntil("a new note is open") { app.openNoteId.let { it != null && it != notes[0].id } }
        val newNoteId = app.openNoteId!!
        waitForTheNewFieldToHaveTheFocus()
        screen.typeText("new")

        app.waitForEditorText("new")
        app.waitForDatabaseText(newNoteId, "new")
        assertEquals("alpha text", app.databaseText(notes[0].id))
    }

    // On a phone, that would open the keyboard over a note that is only being read
    @Test
    fun aFieldWithoutTheFocusDoesNotTakeItOnASwitch() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "alpha text", "Two" to "beta")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("alpha text")
        app.waitForTabs(2)
        app.settle()

        app.ui { app.clickTab(1) }
        app.waitForEditorText("beta")
        app.settle()
        assertEquals(null, screen.focusedFieldSelection)
        screen.typeText("new ")
        app.settle()

        assertEquals(emptyList(), sentByTheField)
        assertEquals("beta", app.editorText)
    }

    // The editor colours a note with rules of its own, which read a string of any length: the long
    // strings in a code block that once froze the rendered pane are typed and shown here
    @Test
    fun aLongStringInACodeBlockIsTypedAndShown() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "start")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("start")

        listOf(
            "```kotlin\n${kotlinCodeWithAnUnclosedString(4_513)}\n```",
            "```kotlin\n${kotlinCodeWithAnUnclosedString(60_000)}\n```",
            "```json\n${jsonCodeWithALongString(6_008)}\n```",
            "```json\n${jsonCodeWithALongString(60_000)}\n```",
        ).forEach { text ->
            // The editor colours it on the main thread: what that throws comes out of type
            app.type(text)
            app.waitUntil("the field shows the note of ${text.length} characters", timeoutMillis = 10_000) {
                screen.textFields.any { it.first == text }
            }
            assertEquals(text, app.editorText)
        }
    }

    // The editor shows the reference note of the spec as typed, in the colours of its own rules: its
    // titles, the head of each directive, its $ values and its string
    @Test
    fun theReferenceNoteIsTypedAndShownInItsColours() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "start")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("start")
        val note = RepoPaths.file("docs/notee1/final-reference-note.md").readText()

        app.type(note)
        // The field shows it with its identifiers folded: a file by its kind (« image.jpg », the word
        // in the app's language), a link by its name alone
        val uuid = "[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}"
        val folded = buildString {
            var at = 0
            for (match in Regex("""\(($uuid)(\.\w+)?\)|=($uuid)\}""").findAll(note)) {
                append(Regex.escape(note.substring(at, match.range.first)))
                append(if (match.value.startsWith("(")) """\([^()\n]+""" + Regex.escape(match.groupValues[2]) + """\)""" else """\}""")
                at = match.range.last + 1
            }
            append(Regex.escape(note.substring(at)))
        }.toRegex()
        app.waitUntil("the field shows the reference note") { screen.textFields.any { folded.matches(it.first) && Regex(uuid).find(it.first) == null } }
        assertEquals(note, app.editorText)

        val shown = app.editorAnnotatedText
        assertEquals(
            listOf("# Courses de la semaine", "## Marché du samedi", "## En plus"),
            shown.textsColouredAs(Prettify.PR_KEYWORD).filter { it.startsWith("#") }
        )
        // The head of each directive and its values: the detail of each construct is in NoteeEditorHighlightTest
        val heads = shown.textsColouredAs(Prettify.PR_TYPE)
        for (head in listOf(":red[", "::var", "::var-hide", "::note", ":::details")) assertTrue(head in heads, "head $head in $heads")
        val values = shown.textsColouredAs(Prettify.PR_DECLARATION)
        for (value in listOf("\$budget", "\$reste", "\$magasin", "\$meteo.current.temperature_2m", "\$gh.public_repos", "\$annuel.epargne")) assertTrue(value in values, "value $value in $values")
        assertEquals(listOf("\"Pas de sac, merci\""), shown.textsColouredAs(Prettify.PR_STRING))
        // The uuid of a ::note line is greyed, so that its label reads (4.18)
        val muted = app.appearanceState.colorsStateFlow.value.textMuted
        val greyed = shown.spanStyles.filter { it.item.color == muted }.map { shown.text.substring(it.start, it.end) }
        assertTrue("7c9e6679-7425-40de-944b-e07fc1f90ae7" in greyed, "greyed: $greyed")
    }

    // Each text the editor colours as this style of prettify, in the order of the note
    private fun AnnotatedString.textsColouredAs(style: String): List<String> {
        val color = (app.noteRepository.provideEditorThemeForNote() toSpanStyle ParseResult(0, 0, listOf(style))).color
        return spanStyles.filter { it.item.color == color }.map { text.substring(it.start, it.end) }
    }

    // On a phone, an open keyboard stays open over a switch
    @Test
    fun keysTypedAfterSwitchingTabsWithTheKeyboardOpenGoToTheNewNote() = runBlocking {
        app.ui { isSoftKeyboardOpen = false }
        val (folder, notes) = app.folder("Folder", "One" to "alpha text", "Two" to "beta")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("alpha text")
        app.waitForTabs(2)
        app.settle()
        tapTheFieldAndOpenTheKeyboard("alpha text")

        app.ui { app.clickTab(1) }
        app.waitForEditorText("beta")
        waitForTheNewFieldToHaveTheFocus()
        screen.typeText("new ")

        app.waitForEditorText("new beta")
        app.waitForDatabaseText(notes[1].id, "new beta")
        assertEquals("alpha text", app.databaseText(notes[0].id))
    }

    // A focused field with the keyboard closed, like with a hardware keyboard or before it rises
    @Test
    fun aFocusedFieldDoesNotGiveTheFocusOnASwitchWhileTheKeyboardIsClosed() = runBlocking {
        app.ui { isSoftKeyboardOpen = false }
        val (folder, notes) = app.folder("Folder", "One" to "alpha text", "Two" to "beta")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("alpha text")
        app.waitForTabs(2)
        app.settle()
        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        waitForTheFieldToHaveTheFocus("alpha text")

        app.ui { app.clickTab(1) }
        app.waitForEditorText("beta")
        app.settle()
        assertEquals(null, screen.focusedFieldSelection)
        sentByTheField.clear()
        screen.typeText("new ")
        app.settle()

        assertEquals(emptyList(), sentByTheField)
        assertEquals("beta", app.editorText)
    }

    // Back hides the keyboard of a phone and leaves the field focused: a later switch or new
    // note would open the keyboard again over a note that is only being read
    @Test
    fun closingTheKeyboardTakesTheFocusFromTheField() = runBlocking {
        app.ui { isSoftKeyboardOpen = false }
        val (folder, notes) = app.folder("Folder", "One" to "alpha text", "Two" to "beta")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("alpha text")
        app.waitForTabs(2)
        app.settle()
        tapTheFieldAndOpenTheKeyboard("alpha text")

        app.ui { isSoftKeyboardOpen = false }
        app.waitUntil("the field has lost the focus") { screen.focusedFieldSelection == null }

        app.ui { app.clickTab(1) }
        app.waitForEditorText("beta")
        app.settle()
        assertEquals(null, screen.focusedFieldSelection)

        app.ui { app.clickNewNote() }
        app.waitUntil("a new note is open") {
            app.openNoteId.let { it != null && it !in notes.map { note -> note.id } }
        }
        val newNoteId = app.openNoteId!!
        app.settle()
        assertEquals(null, screen.focusedFieldSelection)
        sentByTheField.clear()
        screen.typeText("new ")
        app.settle()

        assertEquals(emptyList(), sentByTheField)
        assertEquals("", app.editorText)
        app.noteRepository.noteEditorSession.flush()
        assertEquals("", app.databaseText(newNoteId))
        assertEquals("beta", app.databaseText(notes[1].id))
        assertEquals("alpha text", app.databaseText(notes[0].id))
    }

    // Google Voice Typing is a keyboard of its own: switching to it closes the keyboard open, then
    // opens its panel. The note keeps the focus and the caret for the words it writes, and again
    // on the way back to Gboard. Back still closes the keyboard and takes the focus
    @Test
    fun switchingToVoiceTypingLeavesTheCaretInTheNote() = runBlocking {
        app.ui { isSoftKeyboardOpen = false }
        val (folder, notes) = app.folder("Folder", "One" to "alpha text")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("alpha text")
        app.settle()
        tapTheFieldAndOpenTheKeyboard("alpha text")

        app.ui {
            keyboardInUse = VOICE_TYPING
            isSoftKeyboardOpen = false
        }
        app.settle()
        assertEquals(TextRange("alpha text".length), screen.focusedFieldSelection)
        app.ui { isSoftKeyboardOpen = true }
        app.settle()
        screen.typeText(" said") // what the voice writes, at the caret
        app.waitForEditorText("alpha text said")

        app.ui {
            keyboardInUse = GBOARD
            isSoftKeyboardOpen = false
        }
        app.settle()
        assertEquals(TextRange("alpha text said".length), screen.focusedFieldSelection)
        app.ui { isSoftKeyboardOpen = true }
        app.settle()

        app.ui { isSoftKeyboardOpen = false }
        app.waitUntil("the field has lost the focus") { screen.focusedFieldSelection == null }
    }

    // Leaving the app closes the keyboard too, once the window has lost the focus. The field
    // keeps the focus, so that the keyboard opens again on the way back, where the user left it
    @Test
    fun leavingTheAppLeavesTheFocusInTheField() = runBlocking {
        app.ui { isSoftKeyboardOpen = false }
        val (folder, notes) = app.folder("Folder", "One" to "alpha text")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("alpha text")
        app.settle()
        tapTheFieldAndOpenTheKeyboard("alpha text")

        app.ui { isWindowFocused = false }
        app.settle()
        app.ui { isSoftKeyboardOpen = false }
        app.settle()
        app.ui { isWindowFocused = true }
        app.settle()

        assertEquals(TextRange("alpha text".length), screen.focusedFieldSelection)
    }

    // The editor only gives up its own focus: the search bar keeps its own when its keyboard closes
    @Test
    fun closingTheKeyboardOfTheSearchBarLeavesItTheFocus() = runBlocking {
        app.ui { isSoftKeyboardOpen = false }
        val (folder, notes) = app.folder("Folder", "One" to "alpha text")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("alpha text")
        app.settle()

        // The search bar takes the focus as it shows
        app.ui { app.editorViewModel.onKeyShortcutPressed(KeyShortcut.FIND) }
        app.waitUntil("the search bar has the focus") { screen.focusedFieldSelection != null }
        app.ui { isSoftKeyboardOpen = true }
        app.settle()
        app.ui { isSoftKeyboardOpen = false }
        app.settle()

        assertTrue(screen.focusedFieldSelection != null, "The search bar lost the focus with its keyboard")
    }

    // A phone opens its keyboard on the search bar the user opens
    @Test
    fun theSearchBarTakesTheFocusWhenTheUserOpensIt() = runBlocking {
        app.settle()
        app.ui { app.editorViewModel.onKeyShortcutPressed(KeyShortcut.FIND) }
        app.waitUntil("the search bar has the focus") { screen.focusedFieldSelection != null }
        screen.typeText("foo")

        app.waitUntil("the query is 'foo', it is '${app.searchQuery}'") { app.searchQuery == "foo" }
    }

    // The search bar comes back with the editor pane, still open: taking the focus again would
    // open the keyboard of a phone on its own
    @Test
    fun anOpenSearchBarLeavesTheFocusAloneWhenTheEditorComesBack() = runBlocking {
        app.settle()
        app.ui { app.editorViewModel.onKeyShortcutPressed(KeyShortcut.FIND) }
        app.waitUntil("the search bar has the focus") { screen.focusedFieldSelection != null }
        screen.typeText("foo")
        app.waitUntil("the query is 'foo', it is '${app.searchQuery}'") { app.searchQuery == "foo" }

        app.ui { isEditorShown = false }
        app.settle()
        app.ui { isEditorShown = true }
        app.settle()

        assertEquals(null, screen.focusedFieldSelection)
        screen.typeText("bar")
        app.settle()
        assertEquals("foo", app.searchQuery)
    }

    // Opened again while it slides out, the search bar is the one still on the screen
    @Test
    fun theSearchBarOpenedAgainBeforeItIsGoneTakesTheFocus() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "alpha text")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("alpha text")
        app.settle()
        app.ui { app.editorViewModel.onKeyShortcutPressed(KeyShortcut.FIND) }
        showTheAnimationsToTheEnd()
        screen.clickOn { it.config.getOrNull(SemanticsProperties.EditableText)?.text == "alpha text" }
        waitForTheFieldToHaveTheFocus("alpha text")

        val isSearchBarVisible = app.editorViewModel.editorUiState.searchBarEditorUiState.isSearchBarEditorVisible
        screen.pressKey(Key.F, withCommandKey = true)
        app.settle() // the clock stands still: it does not get to the end of its way out
        assertEquals(false, isSearchBarVisible.value)
        screen.pressKey(Key.F, withCommandKey = true)
        app.settle()
        assertEquals(true, isSearchBarVisible.value)
        screen.typeText("bar")

        app.waitUntil("the query is 'bar', it is '${app.searchQuery}'") { app.searchQuery == "bar" }
        assertEquals("alpha text", app.editorText)
    }

    // The bar came back with its pane, then the user closes it and opens it again at once
    @Test
    fun theSearchBarShownWithItsPaneTakesTheFocusWhenOpenedAgain() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "alpha text")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("alpha text")
        app.settle()
        app.ui { app.editorViewModel.onKeyShortcutPressed(KeyShortcut.FIND) }
        showTheAnimationsToTheEnd()
        app.ui { isEditorShown = false }
        app.settle()
        app.ui { isEditorShown = true }
        app.settle()
        screen.clickOn { it.config.getOrNull(SemanticsProperties.EditableText)?.text == "alpha text" }
        waitForTheFieldToHaveTheFocus("alpha text")

        screen.pressKey(Key.F, withCommandKey = true)
        app.settle()
        screen.pressKey(Key.F, withCommandKey = true)
        app.settle()
        screen.typeText("bar")

        app.waitUntil("the query is 'bar', it is '${app.searchQuery}'") { app.searchQuery == "bar" }
        assertEquals("alpha text", app.editorText)
    }

    // Ticking Replace shows the replace bar for the user to type in
    @Test
    fun theReplaceBarTakesTheFocusWhenTheUserTicksReplace() = runBlocking {
        app.settle()
        app.ui { app.editorViewModel.onKeyShortcutPressed(KeyShortcut.FIND) }
        showTheAnimationsToTheEnd()
        screen.clickOn { it.config.getOrNull(SemanticsProperties.Role) == Role.Checkbox }
        app.settle()
        screen.typeText("QQ")

        app.waitUntil("the replacement is 'QQ', it is '${app.replacement}'") { app.replacement == "QQ" }
    }

    // Unticked and ticked again while it slides out, the replace bar is the one still on the screen
    @Test
    fun theReplaceBarTickedAgainBeforeItIsGoneTakesTheFocus() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "alpha text")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("alpha text")
        app.settle()
        app.ui { app.editorViewModel.onKeyShortcutPressed(KeyShortcut.FIND) }
        showTheAnimationsToTheEnd()
        val replace: (SemanticsNode) -> Boolean = { it.config.getOrNull(SemanticsProperties.Role) == Role.Checkbox }
        screen.clickOn(replace)
        showTheAnimationsToTheEnd()
        screen.clickOn { it.config.getOrNull(SemanticsProperties.EditableText)?.text == "alpha text" }
        waitForTheFieldToHaveTheFocus("alpha text")

        screen.clickOn(replace)
        app.settle() // the clock stands still: it does not get to the end of its way out
        screen.clickOn(replace)
        app.settle()
        screen.typeText("QQ")

        app.waitUntil("the replacement is 'QQ', it is '${app.replacement}'") { app.replacement == "QQ" }
        assertEquals("alpha text", app.editorText)
    }

    // The field must keep the selection the search gives it, for the user to see what Replace
    // takes. A click in the field moves the cursor but not the text: Replace still takes the match
    @Test
    fun theFieldKeepsTheMatchTheSearchSelects() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "foo foo foo")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("foo foo foo")
        app.settle()
        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        waitForTheFieldToHaveTheFocus("foo foo foo")

        app.ui {
            app.search("foo")
            app.replaceBy("QQ")
        }
        waitForTheFieldToSelect(TextRange(0, 3))
        app.ui { app.clickReplace() }
        app.waitForEditorText("QQ foo foo")
        waitForTheFieldToSelect(TextRange(3, 6))
        app.ui { app.clickReplace() }
        app.waitForEditorText("QQ QQ foo")
        assertEquals(0, app.noteeManager.snackbars.size)

        waitForTheFieldToSelect(TextRange(6, 9))
        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        waitForTheFieldToHaveTheFocus("QQ QQ foo")
        app.ui { app.clickReplace() }

        app.waitForEditorText("QQ QQ QQ")
        assertEquals(0, app.noteeManager.snackbars.size)
    }

    // On desktop a click on a button takes the focus, and a field that loses it drops its
    // selection. The arrow takes it from the editor before it selects the match, so the click on
    // Replace still finds the match selected
    @Test
    fun theSearchButtonsLeaveTheMatchSelectedForReplace() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "foo foo foo")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("foo foo foo")
        app.settle()
        app.ui { app.editorViewModel.onKeyShortcutPressed(KeyShortcut.FIND) }
        app.ui { app.search("foo") }
        showTheAnimationsToTheEnd()
        screen.clickOn { it.config.getOrNull(SemanticsProperties.Role) == Role.Checkbox }
        app.ui { app.replaceBy("QQ") }
        showTheAnimationsToTheEnd()

        // The user is in the note, then goes to the next match and replaces it twice
        screen.clickOn { it.config.getOrNull(SemanticsProperties.EditableText)?.text == "foo foo foo" }
        app.waitUntil("the click reached the editor") { app.selection.collapsed }
        app.settle()
        screen.clickOn { it.isButton("nextItemFound") }
        app.waitUntil("the second match is selected") { app.selection == TextRange(4, 7) }
        app.settle()
        val replace = getString(Res.string.searchbar_replace_hint)
        screen.clickOn { it.isButton(replace) }
        app.waitForEditorText("foo QQ foo")
        app.settle()
        screen.clickOn { it.isButton(replace) }

        app.waitForEditorText("foo QQ QQ")
        assertEquals(0, app.noteeManager.snackbars.size)
    }

    // A double-click selects the match the user means. The click on Replace then takes the focus,
    // and the field drops that selection before the click comes
    @Test
    fun replaceTakesTheMatchTheUserDoubleClicks() = runBlocking {
        val (folder, notes) = app.folder("Folder", "One" to "foo bar foo baz foo")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("foo bar foo baz foo")
        app.settle()
        app.ui { app.editorViewModel.onKeyShortcutPressed(KeyShortcut.FIND) }
        app.ui { app.search("foo") }
        showTheAnimationsToTheEnd()
        screen.clickOn { it.config.getOrNull(SemanticsProperties.Role) == Role.Checkbox }
        app.ui { app.replaceBy("X") }
        showTheAnimationsToTheEnd()
        assertEquals(TextRange(0, 3), app.selection)

        // Past the end of the line: its last word
        val note = checkNotNull(screen.boundsOf {
            it.config.getOrNull(SemanticsProperties.EditableText)?.text == "foo bar foo baz foo"
        })
        screen.doubleClickAt(note.center.x, note.center.y)
        app.waitUntil("the last match is selected, ${app.selection} is") { app.selection == TextRange(16, 19) }
        app.settle()
        val replace = getString(Res.string.searchbar_replace_hint)
        screen.clickOn { it.isButton(replace) }

        app.waitForEditorText("foo bar foo baz X")
        assertEquals(0, app.noteeManager.snackbars.size)
    }

    // On a phone a tap on the arrow leaves the focus in the note, so the match is selected there.
    // Back then takes the focus, and the field drops the selection as it loses it. The text is
    // the same, so Replace still takes the match the user went to
    @Test
    fun aReplaceAfterTheEditorLostTheFocusTakesTheMatchTheUserWentTo() = runBlocking {
        app.ui { isSoftKeyboardOpen = false }
        val (folder, notes) = app.folder("Folder", "One" to "foo bar foo baz foo")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("foo bar foo baz foo")
        app.settle()
        tapTheFieldAndOpenTheKeyboard("foo bar foo baz foo")

        app.ui {
            app.search("foo")
            app.replaceBy("X")
            app.clickNextMatch()
        }
        waitForTheFieldToSelect(TextRange(8, 11))
        app.ui { isSoftKeyboardOpen = false } // what Back does
        app.waitUntil("the field has lost the focus and its selection") {
            screen.focusedFieldSelection == null && app.selection.collapsed
        }
        app.ui { app.clickReplace() }

        app.waitForEditorText("foo bar X baz foo")
        assertEquals(0, app.noteeManager.snackbars.size)
        app.waitUntil("the counter shows '2/2', it shows '${app.searchCounter}'") { app.searchCounter == "2/2" }
        assertEquals(TextRange(14, 17), app.selection)
    }

    // The scene's clock stands still: it is moved on once the animations have started
    private suspend fun showTheAnimationsToTheEnd() {
        app.settle()
        screen.clockMillis += 5_000
        app.settle()
    }

    private fun SemanticsNode.isButton(label: String): Boolean {
        return config.getOrNull(SemanticsProperties.Role) == Role.Button &&
            (config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true ||
                config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true)
    }

    // A tap gives the focus to the field at once, and the keyboard rises a few frames later:
    // the field must keep the focus while the keyboard is still closed
    private suspend fun tapTheFieldAndOpenTheKeyboard(text: String) {
        screen.clickAt(EDITOR_FIRST_LINE_X, EDITOR_FIRST_LINE_Y)
        waitForTheFieldToHaveTheFocus(text)
        app.settle()
        assertNotNull(screen.focusedFieldSelection, "The field lost the focus before its keyboard opened")
        app.ui { isSoftKeyboardOpen = true }
        app.settle()
    }

    // The click put the cursor after the text: the state has it at once, the field once composed
    private suspend fun waitForTheFieldToHaveTheFocus(text: String) {
        app.waitUntil("the field has the focus, with the cursor after '$text'") {
            screen.focusedFieldSelection == TextRange(text.length)
        }
    }

    private suspend fun waitForTheFieldToSelect(selection: TextRange) {
        app.waitUntil("the field shows $selection selected") { screen.focusedFieldSelection == selection }
        app.settle() // time for the field to change it, if it would
    }

    // A note opens with the cursor at its start, where the field it replaces did not have it
    private suspend fun waitForTheNewFieldToHaveTheFocus() {
        app.waitUntil("the field of the new note has the focus") {
            screen.focusedFieldSelection == TextRange(0)
        }
    }
}
