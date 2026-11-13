package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.toolbar_word_title
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// The + of a phone (the Pixel pass, finding 10): Texte, Titre and Liste write their block and its
// text takes the caret in the pane, where the keyboard comes up, never in the editor out of sight
class PaneInsertTouchTest {

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession
    private val viewModel = app.compositionViewModel

    private val platformUriHandler = object : UriHandler {
        override fun openUri(uri: String) {}
    }

    // The + of the pane does what NoteeMainScreen has a phone's do
    private val scene = TestScene(width = 400) {
        CompositionLocalProvider(LocalUriHandler provides platformUriHandler, LocalPaneIsTouch provides true) {
            NoteeTheme {
                CompositionScreen(compositionUiState = viewModel.compositionUiState.copy(onInsertBlock = viewModel::insertInPane))
            }
        }
    }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
    }

    private val note = "Avant\n\nAprès"

    private suspend fun insertUnderAvant(kind: PaneInsertKind) {
        val (folder, opened) = app.folder("Folder", "Note" to note)
        app.ui { app.clickNote(folder, opened[0]) }
        app.waitForEditorText(note)
        repeat(3) { app.settle(); scene.renderFrame() }
        val avant = app.renderedItems.first { it is CompositionItem.Text && it.text.text == "Avant" }.key
        app.ui { viewModel.insertInPane(avant, kind) }
    }

    // What is typed goes into the new block; Annuler takes it back, then the block, one step each
    private suspend fun typed(text: String, then: String, steps: Int) {
        repeat(3) { app.settle(); scene.renderFrame() }
        scene.typeText(text)
        app.waitForEditorText(then)
        repeat(steps) { app.ui { session.undo(app.bufferId) } }
        app.waitForEditorText(note)
    }

    @Test
    fun texteOpensALineInThePaneWithTheCaret() = runBlocking {
        insertUnderAvant(PaneInsertKind.Text)
        app.waitUntil("the new line has the caret, the focus shows '${scene.focusedFieldText}'") { scene.renderFrame(); scene.focusedFieldText == "" }
        assertEquals(note, app.editorText, "nothing is written before the first key")
        typed("Milieu", "Avant\n\nMilieu\n\nAprès", steps = 1)
    }

    @Test
    fun titreSelectsTheWordOfTheNewTitle() = runBlocking {
        val word = getString(Res.string.toolbar_word_title)
        insertUnderAvant(PaneInsertKind.Heading1)
        app.waitUntil("the title has the caret, the focus shows '${scene.focusedFieldText}'") { scene.renderFrame(); scene.focusedFieldText == word }
        // The word is selected, as in the editor: what is typed replaces it
        typed("X", "Avant\n\n# X\n\nAprès", steps = 2)
    }

    @Test
    fun listeGivesTheCaretToItsFirstItem() = runBlocking {
        insertUnderAvant(PaneInsertKind.Checklist)
        app.waitUntil("the item has the caret, the focus shows '${scene.focusedFieldText}'") { scene.renderFrame(); scene.focusedFieldText == "" }
        typed("X", "Avant\n\n- [ ] X\n\nAprès", steps = 2)
    }
}
