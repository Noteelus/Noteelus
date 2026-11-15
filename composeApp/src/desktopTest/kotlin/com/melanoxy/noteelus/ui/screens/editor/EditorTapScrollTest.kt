@file:OptIn(ExperimentalComposeUiApi::class)

package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneIsTouch
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// A tap in the editor of a long note scrolled down, the field not focused yet: the view stays where
// it is and the caret goes to the line tapped. The field used to bring into view, as it took the
// focus, the caret it held before the tap (the note's start after opening it), so a phone showed
// the first lines while its keyboard rose (the emulator's night pass of 15 November, finding 1)
class EditorTapScrollTest {

    private val app = EditorTestApp()
    private var screen: TestScene? = null

    @AfterTest
    fun closeApp() {
        screen?.close()
        app.close()
    }

    private val isField = { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.EditableText) != null }

    private fun TestScene.layout(): TextLayoutResult {
        var found: TextLayoutResult? = null
        boundsOf { node ->
            val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)
            if (action == null || !isField(node)) return@boundsOf false
            val layouts = mutableListOf<TextLayoutResult>()
            action.action?.invoke(layouts)
            found = layouts.firstOrNull()
            found != null
        }
        return checkNotNull(found) { "no editor on the screen" }
    }

    private suspend fun openScrolledNote(isTouch: Boolean): Pair<TestScene, String> {
        val text = (1..200).joinToString("\n") { "Ligne numéro $it du texte" }
        val (folder, notes) = app.folder("Dossier", "Projet" to text)
        val scene = TestScene(width = 400) {
            CompositionLocalProvider(
                LocalAppConfiguration provides AppConfiguration(400.dp, 600.dp),
                LocalPaneIsTouch provides isTouch,
            ) {
                EditorScreen(
                    editorUiState = app.editorViewModel.editorUiState,
                    onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                    onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed,
                )
            }
        }.also { screen = it }
        app.ui { app.clickNote(folder, notes.first()) }
        app.waitForEditorText(text)
        // The caret at the note's start, as a note opens, the field not focused
        app.ui { app.editorViewModel.onEditorTextFieldValueChange(app.bufferId, TextFieldValue(text, TextRange(0))) }
        app.settle()
        app.waitUntil("the editor is laid out") { scene.renderFrame(); runCatching { scene.layout() }.isSuccess }
        // Scrolled far down, as a finger does; the clock takes the scroll to its end
        val top = scene.fullBoundsOf(isField)!!.top
        scene.scrollBy(isField, 3_000f)
        app.settle()
        scene.clockMillis += 5_000
        app.settle()
        app.waitUntil("the editor scrolled") { scene.renderFrame(); scene.fullBoundsOf(isField)!!.top < top - 2_500f }
        return scene to text
    }

    private suspend fun tapsALineAndStays(isTouch: Boolean) {
        val (scene, text) = openScrolledNote(isTouch)
        val fieldTop = scene.fullBoundsOf(isField)!!.top
        // A line in the middle of the view, far from the caret at the start
        val layout = scene.layout()
        val line = layout.getLineForVerticalPosition(300f - fieldTop)
        val at = Offset(scene.fullBoundsOf(isField)!!.left + 60f, fieldTop + (layout.getLineTop(line) + layout.getLineBottom(line)) / 2)
        if (isTouch) scene.touch(listOf(at)) else scene.clickAt(at.x, at.y)
        app.waitUntil("the caret is on the line tapped") { app.selection.start in layout.getLineStart(line)..layout.getLineEnd(line) }
        // Any scroll the tap starts runs as an animation: the clock takes it to its end
        repeat(10) {
            scene.clockMillis += 100
            app.settle()
            scene.renderFrame()
        }
        val after = scene.fullBoundsOf(isField)!!.top
        assertTrue(abs(after - fieldTop) < 2f, "the view moved from ${-fieldTop} to ${-after} after a tap on line ${line + 1}")
        assertEquals(text.lineSequence().elementAt(line), text.substring(app.selection.start).substringBefore('\n').let { rest ->
            text.substring(0, app.selection.start).substringAfterLast('\n') + rest
        })
    }

    @Test
    fun aFingerTapLeavesTheViewWhereItIs() = runBlocking { tapsALineAndStays(isTouch = true) }

    @Test
    fun aClickLeavesTheViewWhereItIs() = runBlocking { tapsALineAndStays(isTouch = false) }

    @Test
    fun aClickBelowTheLastLineFocusesTheEditorAtTheEnd() = runBlocking {
        val text = "Ligne 1\nLigne 2"
        val (folder, notes) = app.folder("Dossier", "Courte" to text)
        val scene = TestScene(width = 400) {
            CompositionLocalProvider(
                LocalAppConfiguration provides AppConfiguration(400.dp, 600.dp),
                LocalPaneIsTouch provides false,
            ) {
                EditorScreen(
                    editorUiState = app.editorViewModel.editorUiState,
                    onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                    onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed,
                )
            }
        }.also { screen = it }
        app.ui { app.clickNote(folder, notes.first()) }
        app.waitForEditorText(text)
        app.ui { app.editorViewModel.onEditorTextFieldValueChange(app.bufferId, TextFieldValue(text, TextRange(0))) }
        app.settle()
        app.waitUntil("the short editor fills the viewport height") {
            scene.renderFrame()
            (scene.fullBoundsOf(isField)?.height ?: 0f) >= 400f
        }
        val bounds = scene.fullBoundsOf(isField)!!
        val layout = scene.layout()
        val belowY = bounds.top + layout.getLineBottom(layout.lineCount - 1) + 120f
        assertTrue(belowY < bounds.bottom, "expected click point $belowY inside field $bounds")
        scene.clickAt(bounds.left + 80f, belowY)
        app.waitUntil("the editor takes focus with the caret at the end") {
            scene.focusedFieldText == text && app.selection == TextRange(text.length)
        }
    }
}
