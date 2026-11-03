@file:OptIn(InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui.components.items.compositionViewItems

import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeCode.NoteeCode
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraph
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphItem
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeList.NoteeList
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeList.NoteeListItemUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeList.NoteeListUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteePictureCollage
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

    private fun assertGraphDraws(what: String, vararg series: Pair<List<Float>, List<Float>>) {
        val uiState = NoteeGraphUiState(
            title = what,
            graphType = "xy",
            graphItems = series.mapIndexed { index, (xValues, yValues) ->
                NoteeGraphItem(
                    label = "Series $index",
                    color = Color.Blue,
                    xUnitLabel = "",
                    yUnitLabel = "",
                    xValues = xValues,
                    yValues = yValues
                )
            }
        )
        assertDraws("a graph of $what") { NoteeGraph(noteeGraphUiState = uiState) }
    }

    @Test
    fun aGraphOfDayNumbersIsDrawn() {
        assertGraphDraws("day numbers", listOf(20240101f, 20240102f, 20240103f) to listOf(1f, 3f, 2f))
    }

    @Test
    fun aGraphOfAFlatSeriesIsDrawn() {
        assertGraphDraws("a flat series", listOf(1f, 2f, 3f) to listOf(5f, 5f, 5f))
    }

    @Test
    fun aGraphOfASinglePointIsDrawn() {
        assertGraphDraws("a single point", listOf(20240101f) to listOf(7f))
    }

    @Test
    fun aGraphWithNumbersThatAreNotNumbersIsDrawn() {
        assertGraphDraws(
            "NaN and infinity",
            listOf(1f, Float.NaN, 3f, 4f) to listOf(2f, 4f, Float.POSITIVE_INFINITY, 1f),
            listOf(Float.NaN) to listOf(Float.NaN)
        )
    }

    @Test
    fun aGraphOfSeriesWithoutNumbersIsDrawn() {
        assertGraphDraws("empty series", emptyList<Float>() to emptyList(), listOf(1f) to emptyList())
    }

    @Test
    fun aGraphOfHugeNumbersIsDrawn() {
        assertGraphDraws("huge numbers", listOf(-Float.MAX_VALUE, 0f, Float.MAX_VALUE) to listOf(1e9f, -1e9f, 3e9f))
    }

    @Test
    fun aCollageOfNoPhotoIsDrawn() {
        assertDraws("a collage of no photo") { NoteePictureCollage(photos = emptyList(), onPhotoClicked = {}) }
    }

    @Test
    fun aCollageOfFivePhotosIsStillDrawn() {
        val photos = List(5) { "missing-photo-$it.jpg" }

        val texts = assertDraws("a collage of five photos") { NoteePictureCollage(photos = photos, onPhotoClicked = {}) }

        assertEquals(listOf("+2 more"), texts)
    }

    @Test
    fun anErrorLineIsDrawnAmongTheOtherItems() {
        val items = listOf(
            CompositionItem.Title(key = "title 0", uiState = NoteeTitleUiState(title = AnnotatedString("Before"), size = NoteeTitleSize.BIG_TITLE)),
            CompositionItem.Error(key = "tag 0", raw = "@media-xyz{\"a\"}", reason = Res.string.composition_error_unknown_file_type),
            CompositionItem.Quote(key = "quote 0", quote = AnnotatedString("after")),
        )
        val uiState = CompositionUiState(
            windowControlButtonsStateFlow = MutableStateFlow(emptyList()),
            compositionItemListStateFlow = MutableStateFlow(items),
            isFullScreenStateFlow = MutableStateFlow(false)
        )

        val texts = assertDraws("the pane with an error line") { CompositionScreen(compositionUiState = uiState) }

        val reason = runBlocking { getString(Res.string.composition_error_unknown_file_type) }
        assertEquals(listOf("Before", "@media-xyz{\"a\"}", reason, "after"), texts)
    }

    @Test
    fun aCodeBlockIsDrawnAsTyped() {
        val code = "fun main() {\n    println(\"} # |\")\n}"

        val texts = assertDraws("a code block") { NoteeCode(code = AnnotatedString(code)) }

        assertEquals(listOf(code), texts)
    }

    @Test
    fun aListIsDrawnWithItsBulletsNumbersAndBoxes() {
        val uiState = NoteeListUiState(
            items = listOf(
                NoteeListItemUiState(level = 0, number = null, isChecked = null, text = AnnotatedString("a")),
                NoteeListItemUiState(level = 1, number = null, isChecked = null, text = AnnotatedString("b")),
                NoteeListItemUiState(level = 0, number = "2.", isChecked = null, text = AnnotatedString("c")),
                NoteeListItemUiState(level = 0, number = null, isChecked = true, text = AnnotatedString("d")),
            )
        )

        val texts = assertDraws("a list") { NoteeList(uiState = uiState) }

        assertEquals(listOf("•", "a", "◦", "b", "2.", "c", "d"), texts)
    }
}
