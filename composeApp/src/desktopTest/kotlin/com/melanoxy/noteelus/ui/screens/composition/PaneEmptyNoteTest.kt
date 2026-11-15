package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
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
}
