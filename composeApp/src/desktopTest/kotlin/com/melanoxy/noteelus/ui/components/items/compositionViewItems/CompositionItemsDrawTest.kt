@file:OptIn(InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui.components.items.compositionViewItems

import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle.NoteeTitleSize
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle.NoteeTitleUiState
import com.melanoxy.noteelus.ui.screens.composition.CompositionItem
import com.melanoxy.noteelus.ui.screens.composition.CompositionScreen
import com.melanoxy.noteelus.ui.screens.composition.CompositionUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_error_unknown_file_type
import org.jetbrains.compose.resources.getString
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

// What the view model hands to the rendered pane is drawn by these composables, where nothing can
// catch a crash: they must draw whatever the note holds, and in a bounded time
class CompositionItemsDrawTest {

    // Draws the content once, on a thread of its own: a draw that never ends fails the test instead
    // of hanging it, and a crash while composing or drawing reaches the test. Gives the texts drawn
    private fun assertDraws(what: String, content: @Composable () -> Unit): List<String> {
        var texts = emptyList<String>()
        var failure: Throwable? = null
        val worker = thread(isDaemon = true) {
            try {
                val scene = ImageComposeScene(width = 800, height = 600, density = Density(1f), content = content)
                try {
                    scene.render()
                    texts = scene.semanticsOwners.flatMap { textsOf(it.unmergedRootSemanticsNode) }
                } finally {
                    scene.close()
                }
            } catch (e: Throwable) {
                failure = e
            }
        }
        worker.join(10_000)
        assertFalse(worker.isAlive, "Still drawing $what after 10 seconds")
        failure?.let { throw AssertionError("Could not draw $what", it) }
        return texts
    }

    private fun textsOf(node: SemanticsNode): List<String> =
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            node.children.flatMap { textsOf(it) }

    @Test
    fun anErrorLineIsDrawnAmongTheOtherItems() {
        val items = listOf(
            CompositionItem.Title(index = 0, uiState = NoteeTitleUiState(title = " Before", size = NoteeTitleSize.BIG_TITLE)),
            CompositionItem.Error(index = 2, raw = "@media-xyz{\"a\"}", reason = Res.string.composition_error_unknown_file_type),
            CompositionItem.Quote(index = 4, quote = " after"),
        )
        val uiState = CompositionUiState(
            windowControlButtonsStateFlow = MutableStateFlow(emptyList()),
            compositionItemListStateFlow = MutableStateFlow(items),
            isFullScreenStateFlow = MutableStateFlow(false)
        )

        val texts = assertDraws("the pane with an error line") { CompositionScreen(compositionUiState = uiState) }

        val reason = runBlocking { getString(Res.string.composition_error_unknown_file_type) }
        assertEquals(listOf(" Before", "@media-xyz{\"a\"}", reason, " after"), texts)
    }
}
