package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val WAIT = 10_000L

// A new empty note is no blank page: in the rendered pane that is alone on the screen (a phone's, or a
// desktop's rendered view) a faint line says where to type (the Pixel pass, 14 November). A tap turns it
// into the first paragraph; nothing is saved in the note by it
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

    private fun TestScene.hintBounds() = boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == PANE_EMPTY_HINT_TAG }
    private fun TestScene.showsTheHint() = hintBounds() != null

    private fun pane(isTouch: Boolean, isAlone: Boolean) = TestScene {
        NoteeTheme {
            CompositionScreen(
                compositionUiState = app.compositionViewModel.compositionUiState.copy(isFullScreenStateFlow = MutableStateFlow(isAlone)),
                isTouch = isTouch,
            )
        }
    }

    @Test
    fun anEmptyNoteOnAPhoneShowsTheHintAndATapTurnsItIntoTheFirstParagraph() = runBlocking<Unit> {
        val (_, notes) = app.folder("Dossier", "Vide" to "")
        val session = app.noteRepository.noteEditorSession
        session.openNote(notes.single().id)
        pane(isTouch = true, isAlone = false).use { scene ->
            app.waitUntil("the hint is shown", WAIT) { scene.showsTheHint() }
            assertTrue(scene.textFields.isEmpty(), "a field is open before the tap")

            val at = scene.hintBounds()!!.center
            scene.clickAt(at.x, at.y)
            app.waitUntil("the first paragraph is open", WAIT) { scene.textFields.isNotEmpty() }
            assertFalse(scene.showsTheHint(), "the hint stays over the paragraph that took its place")
            // Nothing is written by the tap
            app.settle()
            assertEquals("", session.editorStateFlow.value.textFieldValue.text, "the tap wrote into the note")
            assertEquals("", app.databaseText(notes.single().id), "the tap saved something")

            // Typed in it, the note has its first block
            scene.typeText("Bonjour")
            app.waitForEditorText("Bonjour")
            assertFalse(scene.showsTheHint(), "the hint stays on a note with a block")
        }
    }

    @Test
    fun theHintIsGoneAsSoonAsTheNoteHasABlock() = runBlocking<Unit> {
        val (_, notes) = app.folder("Dossier", "Vide" to "", "Écrite" to "un paragraphe")
        val session = app.noteRepository.noteEditorSession
        session.openNote(notes[0].id)
        pane(isTouch = true, isAlone = false).use { scene ->
            app.waitUntil("the hint is shown", WAIT) { scene.showsTheHint() }

            // The note gets a block by anything but the pane's own field: here the editor
            session.edit(session.editorStateFlow.value.bufferId) { TextFieldValue("Un début") }
            app.waitUntil("the hint is gone", WAIT) { !scene.showsTheHint() }

            // Another note, with text: no hint at its start, nor after it is built
            session.openNote(notes[1].id)
            app.waitUntil("the note is drawn", WAIT) { scene.texts.any { it.first == "un paragraphe" } }
            assertFalse(scene.showsTheHint())
        }
    }

    // Beside the editor, a desktop's pane is not where to type: the editor is. Alone, it is
    @Test
    fun aDesktopPaneBesideTheEditorShowsNoHintAndAlonePaneShowsIt() = runBlocking<Unit> {
        val (_, notes) = app.folder("Dossier", "Vide" to "")
        app.noteRepository.noteEditorSession.openNote(notes.single().id)
        pane(isTouch = false, isAlone = false).use { scene ->
            app.settle()
            app.settle()
            assertFalse(scene.showsTheHint(), "the pane beside the editor asks to be written in")
        }
        pane(isTouch = false, isAlone = true).use { scene ->
            app.waitUntil("the hint is shown in the pane alone", WAIT) { scene.showsTheHint() }
        }
    }
}
