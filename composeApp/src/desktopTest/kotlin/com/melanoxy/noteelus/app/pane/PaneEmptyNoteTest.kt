package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val WAIT = 10_000L

// A new empty note in a pane without a visible editor opens and focuses its first paragraph right
// away so typing starts immediately, while nothing is written or saved until the first key.
class PaneEmptyNoteTest {

    private val app = EditorTestApp()
    private val deviceLocale = Locale.getDefault()

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun close() {
        app.close()
        Locale.setDefault(deviceLocale)
    }

    private fun pane(isTouch: Boolean, isAlone: Boolean, isEditorFolded: Boolean = false) = TestScene {
        NoteeTheme {
            CompositionScreen(
                compositionUiState = app.compositionViewModel.compositionUiState.copy(
                    isFullScreenStateFlow = MutableStateFlow(isAlone),
                    isEditorFoldedStateFlow = MutableStateFlow(isEditorFolded),
                ),
                isTouch = isTouch,
            )
        }
    }

    @Test
    fun anEmptyNoteOnAPhoneOpensWithItsFirstParagraphFocusedReadyToType() = runBlocking<Unit> {
        val (_, notes) = app.folder("Dossier", "Vide" to "")
        val session = app.noteRepository.noteEditorSession
        session.openNote(notes.single().id)
        pane(isTouch = true, isAlone = false).use { scene ->
            app.waitUntil("the first paragraph is open", WAIT) { scene.textFields.isNotEmpty() }
            app.settle()
            assertEquals("", session.editorStateFlow.value.textFieldValue.text, "opening wrote into the note")
            assertEquals("", app.databaseText(notes.single().id), "opening saved something")

            // Typed directly without tapping first, the note gets its first block
            scene.typeText("Bonjour")
            app.waitForEditorText("Bonjour")
        }
    }

    @Test
    fun theEmptyFieldReactsWhenTheEditorWritesOrAnotherNoteOpens() = runBlocking<Unit> {
        val (_, notes) = app.folder("Dossier", "Vide" to "", "Écrite" to "un paragraphe")
        val session = app.noteRepository.noteEditorSession
        session.openNote(notes[0].id)
        pane(isTouch = true, isAlone = false).use { scene ->
            app.waitUntil("the first paragraph is open", WAIT) { scene.textFields.isNotEmpty() }

            // The editor writes a block directly: the note now shows it cleanly
            session.edit(session.editorStateFlow.value.bufferId) { TextFieldValue("Un début") }
            app.waitUntil("the editor block is shown", WAIT) {
                scene.textFields.any { it.first == "Un début" } || scene.texts.any { it.first == "Un début" }
            }

            // Another note with text: opens at rest without stealing focus
            session.openNote(notes[1].id)
            app.waitUntil("the note is drawn", WAIT) { scene.texts.any { it.first == "un paragraphe" } }
            assertTrue(scene.textFields.isEmpty())
        }
    }

    // Beside the editor, a desktop's pane never steals focus from the editor; maximized or with the
    // editor folded, it focuses the blank note right away.
    @Test
    fun aDesktopPaneBesideTheEditorStaysIdleAndStandaloneOrFoldedEditorPanesFocusImmediately() = runBlocking<Unit> {
        val (_, notes) = app.folder("Dossier", "Vide" to "", "Vide 2" to "")
        val session = app.noteRepository.noteEditorSession
        session.openNote(notes[0].id)
        val isMaximized = MutableStateFlow(false)
        TestScene {
            NoteeTheme {
                CompositionScreen(
                    compositionUiState = app.compositionViewModel.compositionUiState.copy(
                        isFullScreenStateFlow = isMaximized,
                    ),
                    isTouch = false,
                )
            }
        }.use { scene ->
            app.settle()
            app.settle()
            assertTrue(scene.textFields.isEmpty(), "the pane beside the editor stole focus")
            isMaximized.value = true
            app.waitUntil("maximizing a blank note focuses its first paragraph", WAIT) { scene.textFields.isNotEmpty() }
            scene.typeText("Maximisé")
            app.waitForEditorText("Maximisé")
        }
        session.openNote(notes[1].id)
        pane(isTouch = false, isAlone = false, isEditorFolded = true).use { scene ->
            app.waitUntil("the first paragraph is open when editor is folded", WAIT) { scene.textFields.isNotEmpty() }
            scene.typeText("Replié")
            app.waitForEditorText("Replié")
        }
    }

    @Test
    fun enterThenTypingOnEmptyNoteNeverDuplicatesLineInStandaloneOrSplitView() = runBlocking<Unit> {
        val (_, notes) = app.folder("Dossier", "Vide 1" to "", "Vide 2" to "")
        val session = app.noteRepository.noteEditorSession

        // Standalone Pretty view
        session.openNote(notes[0].id)
        pane(isTouch = false, isAlone = true).use { scene ->
            app.waitUntil("standalone empty note focuses", WAIT) { scene.textFields.isNotEmpty() }
            scene.pressKey(Key.Enter)
            app.waitForEditorText("\n")
            scene.typeText("Bonjour")
            app.waitForEditorText("\nBonjour")
            app.settle()
            scene.renderFrame()
            assertEquals(1, app.renderedItems.size, "Expected single pinned item, got ${app.renderedItems}")
            assertEquals(1, scene.textFields.size, "Expected single text field, got ${scene.textFields}")
            assertEquals("\nBonjour", scene.focusedFieldText)
            assertEquals(TextRange("\nBonjour".length), scene.focusedFieldSelection)
            assertEquals(0, scene.texts.count { it.first == "Bonjour" }, "Duplicate static text drawn: ${scene.texts}")
        }

        // Split view: click below to open endParagraph
        session.openNote(notes[1].id)
        pane(isTouch = false, isAlone = false).use { scene ->
            app.settle()
            scene.clickAt(200f, 200f)
            app.waitUntil("split empty note focuses after click", WAIT) { scene.textFields.isNotEmpty() }
            scene.pressKey(Key.Enter)
            app.waitForEditorText("\n")
            scene.typeText("Bonjour")
            app.waitForEditorText("\nBonjour")
            app.settle()
            scene.renderFrame()
            assertEquals(1, app.renderedItems.size, "Expected single pinned item in split view, got ${app.renderedItems}")
            assertEquals(1, scene.textFields.size, "Expected single text field in split view, got ${scene.textFields}")
            assertEquals("\nBonjour", scene.focusedFieldText)
            assertEquals(0, scene.texts.count { it.first == "Bonjour" }, "Duplicate static text drawn in split view: ${scene.texts}")
        }
    }

    @Test
    fun typingThenEnterAtOffsetZeroOnEmptyNoteNeverDuplicatesLine() = runBlocking<Unit> {
        val (_, notes) = app.folder("Dossier", "Vide" to "")
        app.noteRepository.noteEditorSession.openNote(notes.single().id)
        pane(isTouch = false, isAlone = true).use { scene ->
            app.waitUntil("empty note focuses", WAIT) { scene.textFields.isNotEmpty() }
            scene.typeText("Bonjour")
            app.waitForEditorText("Bonjour")
            app.settle()
            scene.selectInFocusedField(0, 0)
            scene.renderFrame()
            scene.pressKey(Key.Enter)
            app.waitForEditorText("\nBonjour")
            app.settle()
            scene.renderFrame()
            assertEquals(1, app.renderedItems.size)
            assertEquals(1, scene.textFields.size)
            assertEquals("\nBonjour", scene.focusedFieldText)
            assertEquals(TextRange(1), scene.focusedFieldSelection)

            scene.typeText("X")
            app.waitForEditorText("\nXBonjour")
            app.settle()
            scene.renderFrame()
            assertEquals(1, app.renderedItems.size)
            assertEquals(1, scene.textFields.size)
            assertEquals("\nXBonjour", scene.focusedFieldText)
            assertEquals(0, scene.texts.count { it.first.contains("Bonjour") })
        }
    }

    @Test
    fun spaceThenEnterThenTypingOnEmptyNoteKeepsFocusAndNeverDuplicates() = runBlocking<Unit> {
        val (_, notes) = app.folder("Dossier", "Vide 1" to "", "Vide 2" to "")
        val session = app.noteRepository.noteEditorSession

        session.openNote(notes[0].id)
        pane(isTouch = false, isAlone = true).use { scene ->
            app.waitUntil("standalone empty note focuses", WAIT) { scene.textFields.isNotEmpty() }
            scene.typeText(" ")
            app.waitForEditorText(" ")
            app.settle()
            scene.renderFrame()
            assertEquals(1, scene.textFields.size)
            assertEquals(" ", scene.focusedFieldText)
            scene.pressKey(Key.Enter)
            app.waitForEditorText(" \n")
            app.settle()
            scene.typeText("Bonjour")
            app.waitForEditorText(" \nBonjour")
            app.settle()
            scene.renderFrame()
            assertEquals(1, app.renderedItems.size)
            assertEquals(1, scene.textFields.size)
            assertEquals(" \nBonjour", scene.focusedFieldText)
            assertEquals(0, scene.texts.count { it.first == "Bonjour" })
        }

        session.openNote(notes[1].id)
        pane(isTouch = false, isAlone = false).use { scene ->
            app.settle()
            scene.clickAt(200f, 200f)
            app.waitUntil("split empty note focuses", WAIT) { scene.textFields.isNotEmpty() }
            scene.typeText(" ")
            app.waitForEditorText(" ")
            app.settle()
            scene.pressKey(Key.Enter)
            app.waitForEditorText(" \n")
            app.settle()
            scene.typeText("Bonjour")
            app.waitForEditorText(" \nBonjour")
            app.settle()
            scene.renderFrame()
            assertEquals(1, app.renderedItems.size)
            assertEquals(1, scene.textFields.size)
            assertEquals(" \nBonjour", scene.focusedFieldText)
            assertEquals(0, scene.texts.count { it.first == "Bonjour" })
        }
    }

    @Test
    fun backspaceToEmptyThenEnterThenTypingAndBackspaceBackOnEmptyNote() = runBlocking<Unit> {
        val (_, notes) = app.folder("Dossier", "Vide" to "")
        app.noteRepository.noteEditorSession.openNote(notes.single().id)
        pane(isTouch = false, isAlone = true).use { scene ->
            app.waitUntil("empty note focuses", WAIT) { scene.textFields.isNotEmpty() }
            scene.typeText("abc")
            app.waitForEditorText("abc")
            app.settle()
            repeat(3) {
                scene.pressKey(Key.Backspace)
                scene.renderFrame()
            }
            app.waitForEditorText("")
            app.waitUntil("emptied line 0 keeps focus", WAIT) {
                scene.renderFrame()
                scene.focusedFieldText == ""
            }
            scene.pressKey(Key.Enter)
            app.waitForEditorText("\n")
            app.waitUntil("line 1 has focus", WAIT) {
                scene.renderFrame()
                app.renderedItems.size == 2 && scene.focusedFieldText == ""
            }
            scene.typeText("z")
            app.waitForEditorText("\nz")
            app.waitUntil("line 1 shows 'z'", WAIT) {
                scene.renderFrame()
                scene.focusedFieldText == "z"
            }

            // Backspace back to empty line 1, then Backspace to empty note ""
            scene.pressKey(Key.Backspace)
            app.waitForEditorText("\n")
            app.waitUntil("line 1 is empty again", WAIT) { scene.renderFrame(); scene.focusedFieldText == "" }
            scene.pressKey(Key.Backspace)
            app.waitForEditorText("")
            app.waitUntil("line 0 keeps focus after backspacing from \\n", WAIT) {
                scene.renderFrame()
                scene.textFields.size == 1 && scene.focusedFieldText == ""
            }
            scene.typeText("ok")
            app.waitForEditorText("ok")
        }
    }

    @Test
    fun undoAndRedoInEmptyNoteKeepFocusAndCaret() = runBlocking<Unit> {
        val (_, notes) = app.folder("Dossier", "Vide" to "")
        app.noteRepository.noteEditorSession.openNote(notes.single().id)
        pane(isTouch = false, isAlone = true).use { scene ->
            app.waitUntil("empty note focuses", WAIT) { scene.textFields.isNotEmpty() }
            scene.typeText("abc")
            app.waitForEditorText("abc")
            app.settle()
            // Move caret to end the burst so Backspace is its own undo step
            scene.pressKey(Key.DirectionLeft)
            scene.renderFrame()
            scene.pressKey(Key.DirectionRight)
            scene.renderFrame()
            scene.pressKey(Key.Backspace)
            app.waitForEditorText("ab")
            app.settle()

            scene.pressKey(Key.Z, withCommandKey = true)
            app.waitForEditorText("abc")
            app.waitUntil("undo restores 'abc' with focus", WAIT) {
                scene.renderFrame()
                scene.focusedFieldText == "abc"
            }

            scene.pressKey(Key.Z, withCommandKey = true, withShift = true)
            app.waitForEditorText("ab")
            app.waitUntil("redo restores 'ab' with focus", WAIT) {
                scene.renderFrame()
                scene.focusedFieldText == "ab"
            }
        }
    }

    @Test
    fun switchingDirectlyBetweenTwoEmptyNotesFocusesSecondImmediately() = runBlocking<Unit> {
        val (_, notes) = app.folder("Dossier", "Vide 1" to "", "Vide 2" to "")
        val session = app.noteRepository.noteEditorSession
        session.openNote(notes[0].id)
        pane(isTouch = false, isAlone = true).use { scene ->
            app.waitUntil("first empty note focuses", WAIT) { scene.textFields.isNotEmpty() }
            session.openNote(notes[1].id)
            app.waitUntil("second empty note focuses", WAIT) {
                scene.renderFrame()
                app.compositionViewModel.compositionUiState.builtTextStateFlow.value?.noteId == notes[1].id &&
                    scene.textFields.isNotEmpty()
            }
            scene.typeText("Note deux")
            app.waitForEditorText("Note deux")
            assertEquals("", app.databaseText(notes[0].id))
        }
    }
}
