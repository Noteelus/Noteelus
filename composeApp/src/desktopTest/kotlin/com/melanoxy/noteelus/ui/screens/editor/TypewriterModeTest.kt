package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

// Réglages' typewriter mode: once the text changes, the line being written sits in the middle of
// the editor. Off, the editor only scrolls to keep the caret in view, as before
class TypewriterModeTest {

    private val app = EditorTestApp()

    private val screen = TestScene {
        CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(800.dp, 600.dp)) {
            EditorScreen(
                editorUiState = app.editorViewModel.editorUiState,
                onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed,
            )
        }
    }

    @AfterTest
    fun closeApp() {
        screen.close()
        app.close()
    }

    private val note = (1..100).joinToString("\n") { "ligne $it" }
    private val line70 = note.indexOf("ligne 70")

    // The animated scroll starts at the first frame it meets, then the clock jumps to its end
    private suspend fun showTheScrollToTheEnd() {
        app.settle()
        screen.clockMillis += 5_000
        app.settle()
    }

    private fun viewport(): Rect = checkNotNull(screen.boundsOf { node ->
        node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null &&
            node.config.getOrNull(SemanticsActions.ScrollBy) != null
    }) { "The editor's scroller is not on the screen" }

    private fun lineNumber70(): Rect? = screen.boundsOf { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == " 70" } == true
    }

    // The caret goes to the start of line 70, which brings it into view at the bottom, then a letter is typed there
    private suspend fun typeOnLine70() {
        app.select(TextRange(line70))
        showTheScrollToTheEnd()
        app.ui {
            val text = app.editorText
            app.editorViewModel.onEditorTextFieldValueChange(
                app.editorViewModel.editorUiState.editorStateFlow.value.bufferId,
                TextFieldValue(text.substring(0, line70) + "x" + text.substring(line70), TextRange(line70 + 1)),
            )
        }
        showTheScrollToTheEnd()
    }

    private suspend fun openTheNote() {
        val (folder, notes) = app.folder("Dossier", "Longue" to note)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(note)
        showTheScrollToTheEnd()
    }

    @Test
    fun onTheLineBeingWrittenComesToTheMiddle() = runBlocking {
        app.userPreferencesRepository.setTypewriterMode(true)
        openTheNote()
        typeOnLine70()

        val line = checkNotNull(lineNumber70()) { "Line 70 is not shown" }
        val middle = viewport().center.y
        assertTrue(abs(line.center.y - middle) < line.height * 1.5f, "line 70 at ${line.center.y}, the middle at $middle")
    }

    @Test
    fun offTheLineStaysWhereTheScrollLeftIt() = runBlocking {
        app.userPreferencesRepository.setTypewriterMode(false)
        openTheNote()
        typeOnLine70()

        val line = checkNotNull(lineNumber70()) { "Line 70 is not shown" }
        val middle = viewport().center.y
        assertTrue(abs(line.center.y - middle) > line.height * 4, "line 70 at ${line.center.y}, the middle at $middle")
    }
}
