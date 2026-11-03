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
import kotlin.math.nextUp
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

    private fun assertGraphDraws(what: String, vararg series: Pair<List<Double>, List<Double>>) {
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
        assertGraphDraws("day numbers", listOf(20240101.0, 20240102.0, 20240103.0) to listOf(1.0, 3.0, 2.0))
    }

    @Test
    fun aGraphOfAFlatSeriesIsDrawn() {
        assertGraphDraws("a flat series", listOf(1.0, 2.0, 3.0) to listOf(5.0, 5.0, 5.0))
    }

    @Test
    fun aGraphOfASinglePointIsDrawn() {
        assertGraphDraws("a single point", listOf(20240101.0) to listOf(7.0))
    }

    @Test
    fun aGraphWithNumbersThatAreNotNumbersIsDrawn() {
        assertGraphDraws(
            "NaN and infinity",
            listOf(1.0, Double.NaN, 3.0, 4.0) to listOf(2.0, 4.0, Double.POSITIVE_INFINITY, 1.0),
            listOf(Double.NaN) to listOf(Double.NaN)
        )
    }

    @Test
    fun aGraphOfSeriesWithoutNumbersIsDrawn() {
        assertGraphDraws("empty series", emptyList<Double>() to emptyList(), listOf(1.0) to emptyList())
    }

    @Test
    fun aGraphOfHugeNumbersIsDrawn() {
        assertGraphDraws("huge numbers", listOf(-Float.MAX_VALUE.toDouble(), 0.0, Float.MAX_VALUE.toDouble()) to listOf(1e9, -1e9, 3e9))
    }

    @Test
    fun aGraphOfNumbersBeyondTheLargestFloatIsDrawn() {
        assertGraphDraws(
            "numbers beyond the largest Float",
            listOf(-Double.MAX_VALUE, 1.0, Double.MAX_VALUE) to listOf(1e39, 2.0, -1e300),
            listOf(0.0, Double.MIN_VALUE) to listOf(1.0, 1.0.nextUp())
        )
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
