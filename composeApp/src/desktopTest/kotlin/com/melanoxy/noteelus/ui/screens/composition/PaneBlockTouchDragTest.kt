package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_move_block
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// A block dragged by its handle with a finger (the Pixel pass, finding 15): a long press on the block
// selects it and shows its handle, then a finger on the handle moves it, at once or after resting
// there. A finger that rests on the handle is a press on the selected block: the handle stays
class PaneBlockTouchDragTest {

    private val app = EditorTestApp()

    private val platformUriHandler = object : UriHandler {
        override fun openUri(uri: String) {}
    }

    // A phone's pane
    private val scene = TestScene(width = 400) {
        CompositionLocalProvider(
            LocalUriHandler provides platformUriHandler,
            LocalPaneIsTouch provides true,
        ) {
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

    private val handle: (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(MOVE) == true
    }

    private val note = "Un\n\nDeux\n\nTrois"

    private suspend fun settled() = repeat(3) { app.settle(); scene.renderFrame() }

    // « Un » selected by a long press, its menu closed by Back: its handle shows. Where « Trois » ends
    private suspend fun selectUn(): Pair<Rect, Rect> {
        val (folder, opened) = app.folder("Folder", "Note" to note)
        app.ui { app.clickNote(folder, opened[0]) }
        app.waitForEditorText(note)
        settled()
        val un = scene.texts.first { it.first == "Un" }.second
        val trois = scene.texts.first { it.first == "Trois" }.second
        scene.touch(listOf(un.center, un.center), isLongPress = true)
        settled()
        scene.back()
        repeat(3) { scene.clockMillis += 500; settled() }
        assertEquals(0, scene.popupCount, "the item's menu is closed")
        return checkNotNull(scene.boundsOf(handle)) { "the handle shows" } to trois
    }

    @Test
    fun aFingerDragsTheBlockByItsHandle() = runBlocking {
        val (handle, trois) = selectUn()
        scene.touch(listOf(handle.center, Offset(handle.center.x, trois.bottom + 10f)), steps = 20)
        app.waitForEditorText("Deux\n\nTrois\n\nUn")
    }

    // As the injected touches of the pass did: down on the handle, a rest past the long press while
    // the fades run, then the moves. The press unselected the block, whose handle faded out under
    // the finger and took the drag with it
    @Test
    fun aFingerThatRestsOnTheHandleStillDragsTheBlock() = runBlocking {
        val (handle, trois) = selectUn()
        scene.touch(listOf(handle.center, Offset(handle.center.x, trois.bottom + 10f)), isLongPress = true, steps = 20, clockWhileHeld = 2_000)
        app.waitForEditorText("Deux\n\nTrois\n\nUn")
    }

    private val MOVE = runBlocking { getString(Res.string.composition_move_block) }
}
