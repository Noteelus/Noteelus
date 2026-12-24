package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.geometry.Rect
import com.melanoxy.noteelus.core.filekit.drop.ClipboardPaste
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.feature.pane.typed
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test

// A picture pasted with the caret in the pane goes at the caret's line, as a block of its own with
// the gaps of a dropped file, never into the paragraph beside it
class PanePasteTest {

    private val app = EditorTestApp()
    private val scene = TestScene {
        NoteeTheme { CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState) }
    }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
    }

    private var notes = 0

    private suspend fun openNote(text: String, shown: String) {
        val (folder, opened) = app.folder("Folder ${notes++}", "Note" to text)
        app.ui { app.clickNote(folder, opened[0]) }
        app.waitForEditorText(text)
        app.waitUntil("the pane shows '$shown'") { scene.renderFrame(); scene.texts.any { it.first == shown } }
        repeat(3) { scene.renderFrame(); app.settle() }
    }

    private fun boundsOf(text: String): Rect = scene.texts.first { it.first == text }.second

    private suspend fun pasted(): String {
        app.ui { app.editorViewModel.paste(ClipboardPaste.Picture("2026-11-12 14.03.05.png", byteArrayOf(1))) }
        app.waitUntil("the picture is stored") { app.joinedFiles().isNotEmpty() }
        val name = app.joinedFiles().last().filePath.substringAfterLast('/')
        return "![2026-11-12 14.03.05]($name)"
    }

    @Test
    fun onTheFirstLineOfAParagraphThePictureGoesUnderThatLine() = runBlocking {
        val paragraph = "Un\nDeux\nTrois"
        openNote("Avant\n\n$paragraph\n\nFin", shown = paragraph)
        val bounds = boundsOf(paragraph)
        // The end of the first of its three lines
        scene.clickAt(bounds.left + 4f, bounds.top + bounds.height / 6f)
        app.waitUntil("the paragraph is typed in") { scene.focusedFieldText == paragraph }
        repeat(3) { scene.renderFrame(); app.settle() }
        val picture = pasted()
        app.waitForEditorText("Avant\n\nUn\n\n$picture\n\nDeux\nTrois\n\nFin")
    }

    @Test
    fun onTheLastLineOfAParagraphThePictureGoesUnderIt() = runBlocking {
        val paragraph = "Un\nDeux"
        openNote("$paragraph\n\nFin", shown = paragraph)
        val bounds = boundsOf(paragraph)
        scene.clickAt(bounds.right - 1f, bounds.bottom - 4f)
        app.waitUntil("the paragraph is typed in") { scene.focusedFieldText == paragraph }
        repeat(3) { scene.renderFrame(); app.settle() }
        val picture = pasted()
        app.waitForEditorText("$paragraph\n\n$picture\n\nFin")
    }

    @Test
    fun onTheEmptyLineRightAboveAParagraphThePictureKeepsAGapUnderIt() = runBlocking {
        openNote("Avant\n\n\n\nFin", shown = "Fin")
        val fin = boundsOf("Fin")
        // The second of the two empty lines, right above « Fin »
        scene.clickAt(200f, fin.top - 14f)
        app.waitUntil("an empty line is typed in, the focus shows '${scene.focusedFieldText}'") { scene.renderFrame(); scene.focusedFieldText == "" }
        repeat(3) { scene.renderFrame(); app.settle() }
        val picture = pasted()
        app.waitUntil("the picture is written, the note is '${app.editorText}'") { picture in app.editorText }
        kotlin.test.assertTrue(app.editorText.endsWith("$picture\n\nFin"), "a gap under the picture: ${app.editorText}")
        kotlin.test.assertTrue(app.editorText.startsWith("Avant\n\n"), "a gap above it: ${app.editorText}")
    }
}
