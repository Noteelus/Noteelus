@file:OptIn(InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui.components.items.compositionViewItems

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraph
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphChipUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphItem
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphUiState
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_graph_chip_no_slice
import org.jetbrains.compose.resources.getString
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The bars of a graph-bar and the slices of a graph-pie are drawn: seen in the pixels of their colours
class GraphBarPieDrawTest {

    private val green = Color(0xFF00AA00)
    private val blue = Color(0xFF0000EE)
    private val red = Color(0xFFEE0000)

    private class Drawn(val pixels: PixelMap, val texts: List<String>) {
        // The pixels near a colour in the graph, as (x, y). The legend under it, its last 30 px, is left out
        fun inkOf(color: Color): List<Pair<Int, Int>> = (0 until legendTop).flatMap { y ->
            (0 until pixels.width).filter { x -> pixels[x, y].isNear(color) }.map { x -> x to y }
        }

        private val legendTop = (0 until pixels.height).last { y -> (0 until pixels.width).any { x -> pixels[x, y].alpha > 0f } } - 30

        private fun Color.isNear(other: Color) = alpha > 0.5f && abs(red - other.red) < 0.1f && abs(green - other.green) < 0.1f && abs(blue - other.blue) < 0.1f
    }

    private fun draw(uiState: NoteeGraphUiState): Drawn {
        val scene = ImageComposeScene(width = 800, height = 700) { NoteeGraph(noteeGraphUiState = uiState) }
        try {
            val pixels = scene.render().toComposeImageBitmap().toPixelMap()
            return Drawn(pixels, scene.semanticsOwners.flatMap { textsOf(it.unmergedRootSemanticsNode) })
        } finally {
            scene.close()
        }
    }

    private fun textsOf(node: SemanticsNode): List<String> =
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + node.children.flatMap { textsOf(it) }

    private fun series(color: Color, vararg y: Double) =
        NoteeGraphItem("", color, "", "", xValues = y.indices.map { it.toDouble() }, yValues = y.toList())

    private fun bars(vararg items: NoteeGraphItem, xLabels: List<String>? = null) =
        draw(NoteeGraphUiState("Bars", "bar", items.toList(), xLabels))

    private fun pie(vararg y: Double, colors: List<Color>, labels: List<String>? = null, chips: List<NoteeGraphChipUiState> = emptyList()) =
        draw(NoteeGraphUiState("Pie", "pie", listOf(series(Color.Unspecified, *y)), labels, colors, chips))

    // The rows of ink of a colour, by columns: the tallest column of it, in pixels
    private fun Drawn.tallestColumn(color: Color) = inkOf(color).groupBy { it.first }.maxOfOrNull { it.value.size } ?: 0

    // A bar is a block of its colour, where a line is a few pixels thick
    @Test
    fun aBarGraphDrawsABlockForEachNumber() {
        val drawn = bars(series(green, 2.0, 6.0), xLabels = listOf("Pâtes", "Café"))

        val columns = drawn.inkOf(green).map { it.first }.distinct().sorted()
        assertTrue(drawn.tallestColumn(green) >= 60, "The tallest column of the bars is ${drawn.tallestColumn(green)} px")
        // Two bars with a gap between them
        val gap = columns.zipWithNext().maxOf { (a, b) -> b - a }
        // The x axis of bars keeps half a step of room on each side, so two bars share the width with
        // that room: they stand closer than when the first and the last one hung over the edges
        assertTrue(gap > 40, "Bars are $gap px apart")
    }

    // The bars stand on the 0 line: a bar of a higher number is a taller block
    @Test
    fun aHigherNumberDrawsATallerBar() {
        val drawn = bars(series(green, 2.0), series(blue, 6.0), xLabels = listOf("a"))

        assertTrue(drawn.tallestColumn(blue) > 2 * drawn.tallestColumn(green), "Heights ${drawn.tallestColumn(blue)} and ${drawn.tallestColumn(green)}")
    }

    // The axis of bars holds 0, so that 5 and 6 are bars of nearly the same height
    @Test
    fun theAxisOfBarsStartsAtZero() {
        val drawn = bars(series(green, 5.0), series(blue, 6.0), xLabels = listOf("a"))

        assertTrue(drawn.tallestColumn(green) > 0.7 * drawn.tallestColumn(blue), "Heights ${drawn.tallestColumn(green)} and ${drawn.tallestColumn(blue)}")
    }

    // Several series stand side by side in one group, each in its colour, the first on the left
    @Test
    fun severalSeriesStandSideBySideInAGroup() {
        val drawn = bars(series(green, 3.0, 4.0), series(blue, 5.0, 1.0), xLabels = listOf("a", "b"))

        val greenColumns = drawn.inkOf(green).map { it.first }
        val blueColumns = drawn.inkOf(blue).map { it.first }
        val firstGroupGreen = greenColumns.filter { it < 400 }
        val firstGroupBlue = blueColumns.filter { it < 400 }
        assertTrue(firstGroupGreen.isNotEmpty() && firstGroupBlue.isNotEmpty(), "Both colours in the first group")
        assertTrue(firstGroupGreen.max() <= firstGroupBlue.min(), "Green ends at ${firstGroupGreen.max()}, blue starts at ${firstGroupBlue.min()}")
    }

    // A negative number hangs below the line of 0, where a positive one rises above it
    @Test
    fun aNegativeBarHangsBelowTheZeroLine() {
        val drawn = bars(series(green, 4.0), series(red, -4.0), xLabels = listOf("a"))

        val greenBottom = drawn.inkOf(green).maxOf { it.second }
        val redTop = drawn.inkOf(red).minOf { it.second }
        assertTrue(abs(greenBottom - redTop) <= 2, "Green ends at $greenBottom, red starts at $redTop")
    }

    // Slices share the disc as their numbers share the total
    @Test
    fun aPieDrawsEachSliceInProportionToItsNumber() {
        // Named, so that the legend under the disc is there for inkOf to leave out
        val drawn = pie(1.0, 3.0, colors = listOf(green, blue), labels = listOf("a", "b"))

        val small = drawn.inkOf(green).size.toDouble()
        val big = drawn.inkOf(blue).size.toDouble()
        assertTrue(abs(small / big - 1.0 / 3) < 0.05, "Slices of $small and $big px")
        // A disc: as wide as it is high, give or take the edge the legend cut
        val ink = drawn.inkOf(green) + drawn.inkOf(blue)
        val width = ink.maxOf { it.first } - ink.minOf { it.first }
        val height = ink.maxOf { it.second } - ink.minOf { it.second }
        assertTrue(abs(width - height) <= 10 && width > 200, "The pie is $width by $height px")
    }

    // A negative number or a zero draws no slice, and the others share the whole disc
    @Test
    fun aNumberBelowOneDrawsNoSliceAndLeavesTheOthersTheDisc() {
        val drawn = pie(2.0, -1.0, 0.0, 2.0, colors = listOf(green, red, blue, Color(0xFFEE00EE)))

        assertEquals(0, drawn.inkOf(red).size, "A negative number has a slice")
        assertEquals(0, drawn.inkOf(blue).size, "A zero has a slice")
        val first = drawn.inkOf(green).size.toDouble()
        val last = drawn.inkOf(Color(0xFFEE00EE)).size.toDouble()
        assertTrue(abs(first / last - 1) < 0.05, "Slices of $first and $last px")
    }

    // The legend of a pie names its slices with their colours
    @Test
    fun theLegendOfAPieNamesTheSlicesThatAreDrawn() {
        val drawn = pie(1.0, -1.0, 2.0, colors = listOf(green, red, blue), labels = listOf("Pâtes", "Riz", "Café"))

        assertTrue("Pâtes" in drawn.texts && "Café" in drawn.texts, "Texts ${drawn.texts}")
        assertTrue("Riz" !in drawn.texts, "A slice not drawn is in the legend: ${drawn.texts}")
    }

    // In a phone's width, entries that do not fit go to the next line whole: the last one used to be
    // squeezed into a column of one letter per line
    @Test
    fun aLegendTooWideForThePaneGoesOnAnotherLine() {
        val labels = listOf("Loyer", "Courses", "Transports", "Loisirs", "Abonnements")
        val scene = ImageComposeScene(width = 360, height = 700) {
            NoteeGraph(noteeGraphUiState = NoteeGraphUiState("Pie", "pie", listOf(series(Color.Unspecified, 5.0, 4.0, 3.0, 2.0, 1.0)), labels, List(5) { green }))
        }
        try {
            scene.render()
            fun nodes(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::nodes)
            val bounds = labels.associateWith { label ->
                scene.semanticsOwners.flatMap { nodes(it.unmergedRootSemanticsNode) }
                    .first { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true }.boundsInRoot
            }
            bounds.forEach { (label, box) ->
                assertTrue(box.height < 30f && box.width > box.height, "« $label » is drawn in $box")
                assertTrue(box.left >= 0f && box.right <= 360f, "« $label » goes out of the pane: $box")
            }
            assertTrue(bounds.values.map { it.top }.distinct().size > 1, "the legend stays on one line: $bounds")
        } finally {
            scene.close()
        }
    }

    // A pie of nothing to draw is its title and its chip, never a crash
    @Test
    fun aPieWithNoSliceShowsItsChipAndNoDisc() = runBlocking {
        val drawn = pie(0.0, 0.0, colors = listOf(green, blue), chips = listOf(NoteeGraphChipUiState(Res.string.composition_graph_chip_no_slice)))

        assertEquals(0, drawn.inkOf(green).size + drawn.inkOf(blue).size)
        assertTrue(getString(Res.string.composition_graph_chip_no_slice) in drawn.texts, "Texts ${drawn.texts}")
    }

    // A series of no name has no legend: its colour alone, a pill swatch under the graph, named nothing
    @Test
    fun aGraphWhoseSeriesHaveNoNameHasNoLegend() {
        fun line(name: String) = draw(NoteeGraphUiState("Line", "line", listOf(NoteeGraphItem(name, green, "", "", listOf(0.0, 1.0), listOf(1.0, 1.0))), null))
        // A legend's circular swatch is a solid dot of the colour below the plot; the line, a few
        // pixels thick, and its ringed points are none
        fun Drawn.hasLegendDotOf(color: Color): Boolean {
            val side = 6
            val near = Array(pixels.height) { y -> BooleanArray(pixels.width) { x -> pixels[x, y].let { it.alpha > 0.5f && abs(it.red - color.red) < 0.1f && abs(it.green - color.green) < 0.1f && abs(it.blue - color.blue) < 0.1f } } }
            return (0..pixels.height - side).any { y -> (0..pixels.width - side).any { x -> (y until y + side).all { yy -> (x until x + side).all { xx -> near[yy][xx] } } } }
        }

        assertTrue(line("Ventes").hasLegendDotOf(green), "a named series lost its legend")
        assertTrue(!line("").hasLegendDotOf(green), "a series of no name shows a lone swatch")
    }
}
