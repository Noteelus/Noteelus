package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.state.ToggleableState
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test

// A tap on the drawn rendered pane: a box writes itself into the note
class RenderedPaneTapTest {

    private val app = EditorTestApp()

    private val scene = TestScene {
        NoteeTheme(darkTheme = false) {
            CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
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

    @Test
    fun tappingABoxOfThePaneTicksItInTheNote() = runBlocking {
        openNote("- [ ] a\n- [ ] b")
        app.waitUntil("two boxes are drawn") { scene.toggles.size == 2 }

        scene.clickAt(scene.toggles[1].second.x, scene.toggles[1].second.y)

        app.waitForEditorText("- [ ] a\n- [x] b")
        app.waitUntil("the box is drawn ticked") {
            scene.toggles.map { it.first } == listOf(ToggleableState.Off, ToggleableState.On)
        }
    }
}
