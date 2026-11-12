@file:OptIn(InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui.components.items.compositionViewItems

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.notee.NoteeCalloutType
import com.melanoxy.noteelus.notee.NoteeTableAlignment
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeCallout.NoteeCallout
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeCode.NoteeCode
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeError.NoteeError
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraph
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphChipUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphItem
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeList.NoteeList
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeList.NoteeListItemUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeList.NoteeListUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachedFile
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteePictureCollage
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeQuote.NoteeQuote
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable.NoteeTableColumnUiState
import com.melanoxy.noteelus.data.services.NoteeKeyInfo
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeApi.NoteeApiStatus
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeKeys.NoteeKeysUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeApi.NoteeApiUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable.NoteeTableUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable.NoteeTableWarning
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle.NoteeTitle
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle.NoteeTitleSize
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle.NoteeTitleUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeUnknown.NoteeUnknown
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable.NoteeVariable
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable.NoteeVariableUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable.NoteeVariableWarning
import com.melanoxy.noteelus.ui.screens.composition.CompositionItem
import com.melanoxy.noteelus.ui.screens.composition.CompositionScreen
import com.melanoxy.noteelus.ui.screens.composition.CompositionUiState
import com.melanoxy.noteelus.ui.screens.composition.noteeStyledText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_api_answered
import noteelus.composeapp.generated.resources.time_minutes_ago
import noteelus.composeapp.generated.resources.composition_api_no_network
import noteelus.composeapp.generated.resources.composition_api_refresh
import noteelus.composeapp.generated.resources.composition_banner_newer_version
import noteelus.composeapp.generated.resources.composition_keys_delete
import noteelus.composeapp.generated.resources.composition_keys_only_to
import noteelus.composeapp.generated.resources.composition_keys_sent_to
import noteelus.composeapp.generated.resources.composition_keys_unavailable
import noteelus.composeapp.generated.resources.composition_callout_tip
import noteelus.composeapp.generated.resources.composition_details_title
import noteelus.composeapp.generated.resources.composition_error_cannot_show
import noteelus.composeapp.generated.resources.composition_error_directive_not_in_a_name
import noteelus.composeapp.generated.resources.composition_error_directive_text_after
import noteelus.composeapp.generated.resources.composition_hint_inline_directive
import noteelus.composeapp.generated.resources.composition_hint_line_directive
import noteelus.composeapp.generated.resources.composition_hint_unknown_component
import noteelus.composeapp.generated.resources.composition_hint_unknown_inline_directive
import noteelus.composeapp.generated.resources.composition_warning_table_without_name
import noteelus.composeapp.generated.resources.composition_warning_word_ignored
import noteelus.composeapp.generated.resources.dialog_box_text_delete_note
import org.jetbrains.compose.resources.getString
import kotlin.concurrent.thread
import kotlin.math.nextUp
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// What the view model hands to the rendered pane is drawn by these composables, where nothing can
// catch a crash: they must draw whatever the note holds, and in a bounded time
class CompositionItemsDrawTest {

    // Draws the content once, on a thread of its own: a draw that never ends fails the test instead
    // of hanging it, and a crash while composing or drawing reaches the test. Gives the texts drawn,
    // and hands the scene and its pixels to inspect
    private fun assertDraws(
        what: String,
        width: Int = 800,
        height: Int = 600,
        density: Float = 1f,
        inspect: (ImageComposeScene, PixelMap) -> Unit = { _, _ -> },
        content: @Composable () -> Unit,
    ): List<String> {
        var texts = emptyList<String>()
        var failure: Throwable? = null
        val worker = thread(isDaemon = true) {
            try {
                val scene = ImageComposeScene(width = width, height = height, density = Density(density), content = content)
                try {
                    inspect(scene, scene.render().toComposeImageBitmap().toPixelMap())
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

    private fun nodesOf(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap { nodesOf(it) }

    // The ink of the labels under a graph, in runs of columns, left to right: one run per label, or
    // one for two labels that run into each other. They are the lowest text of the graph's canvas,
    // 300 px high under its title
    // With topRows, only the highest rows of the labels count: where slanted labels end, at their ticks,
    // the tops of a few letters each, joined into one run when within joinedWithin px
    private fun xLabelRuns(scene: ImageComposeScene, pixels: PixelMap, title: String, topRows: Int? = null, joinedWithin: Int = 7): List<IntRange> {
        // The scene has no background: ink is a dark pixel that is not transparent
        fun isInk(x: Int, y: Int) = pixels[x, y].let { it.alpha > 0.5f && it.red < 0.4f && it.green < 0.4f && it.blue < 0.4f }
        fun hasInk(y: Int) = (0 until pixels.width).any { x -> isInk(x, y) }

        // From the bottom of the canvas up, the first rows with ink are the labels, up to a blank row
        val band = canvasRows(scene, title, height = 300).reversed().dropWhile { !hasInk(it) }.takeWhile { hasInk(it) }
        val rows = if (topRows == null) band else band.takeLast(topRows)
        val columns = (0 until pixels.width).filter { x -> rows.any { y -> isInk(x, y) } }

        // Ink at most 6 px apart is one label: the space between two of its letters, or between two
        // labels too close to tell apart
        val runs = mutableListOf<IntRange>()
        columns.forEach { x ->
            if (runs.isNotEmpty() && x - runs.last().last <= joinedWithin) runs[runs.lastIndex] = runs.last().first..x
            else runs += x..x
        }
        return runs
    }

    // Whatever the width, no two labels under the graph of these numbers run into each other: no run
    // of their ink is wider than the widest of them. None is cut at an edge of the graph either.
    // The labels are the ones of the x axis, or xLabels when they are given: no run of ink is under
    // half the narrowest of them
    private fun assertLabelsStandApart(
        what: String,
        xValues: List<Double>,
        yValues: List<Double>,
        labels: List<String>,
        xUnitLabel: String = "",
        xLabels: List<String>? = null,
        widths: List<Int> = listOf(800, 400),
    ) {
        val uiState = NoteeGraphUiState(
            title = what,
            graphType = "line",
            graphItems = listOf(NoteeGraphItem("", Color.Blue, xUnitLabel, "", xValues, yValues)),
            xLabels = xLabels
        )

        widths.forEach { width ->
            var widestLabel = 0
            var narrowestLabel = 0
            var runs = emptyList<IntRange>()
            assertDraws("a graph of $what, $width px wide", width, inspect = { scene, pixels -> runs = xLabelRuns(scene, pixels, what) }) {
                val textMeasurer = rememberTextMeasurer()
                val labelWidths = labels.map { textMeasurer.measure(it, TextStyle(fontSize = 12.sp)).size.width }
                widestLabel = labelWidths.max()
                narrowestLabel = labelWidths.min()
                NoteeGraph(noteeGraphUiState = uiState)
            }

            assertTrue(runs.size >= 2, "Labels under the graph of $what, $width px wide: $runs")
            assertTrue(runs.all { it.last - it.first + 1 >= narrowestLabel / 2 }, "Other labels than $labels under the graph of $what, $width px wide: $runs")
            assertTrue(
                runs.all { it.last - it.first < widestLabel },
                "Two labels run into each other under the graph of $what, $width px wide: $runs, a label is at most $widestLabel px"
            )
            assertTrue(runs.first().first > 0 && runs.last().last < width - 1, "A label cut at an edge of the graph of $what, $width px wide: $runs")
        }
    }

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
    fun theLabelsOfDayNumbersStandApart() {
        assertLabelsStandApart(
            "day numbers",
            xValues = listOf(20240101.0, 20240102.0, 20240103.0, 20240104.0, 20240105.0),
            yValues = listOf(1.0, 3.0, 2.0, 5.0, 4.0),
            labels = (2 * 20240101..2 * 20240105).map { "${it / 2}.${it % 2 * 5}" }
        )
    }

    @Test
    fun theLabelsOfAStepOfFiveHundredthsStandApart() {
        assertLabelsStandApart(
            "a 0.05 step",
            xValues = listOf(0.0, 0.1, 0.2, 0.3, 0.4),
            yValues = listOf(0.3, 0.1, 0.4, 0.2, 0.25),
            labels = (0..40 step 5).map { "0.${it.toString().padStart(2, '0')}" }
        )
    }

    @Test
    fun theLabelsOfBillionsStandApart() {
        assertLabelsStandApart(
            "billions",
            xValues = listOf(0.0, 1e9, 2e9, 3e9),
            yValues = listOf(1e9, -1e9, 3e9, 2e9),
            labels = (0..6).map { if (it == 0) "0" else "${it * 5}00000000" }
        )
    }

    @Test
    fun theLabelsOfNumbersWithAUnitStandApart() {
        assertLabelsStandApart(
            "billions of metres",
            xValues = listOf(0.0, 1e9, 2e9, 3e9),
            yValues = listOf(1e9, -1e9, 3e9, 2e9),
            labels = (0..6).map { (if (it == 0) "0" else "${it * 5}00000000") + " metres" },
            xUnitLabel = " metres"
        )
    }

    @Test
    fun theLabelsOfAGraphOfWordsAreWrittenUnderItsPoints() {
        val uiState = NoteeGraphUiState(
            title = "days",
            graphType = "line",
            graphItems = listOf(NoteeGraphItem("", Color.Blue, "", "", listOf(0.0, 1.0, 2.0), listOf(3.0, 5.0, 4.0))),
            xLabels = listOf("lun", "mar", "mer")
        )
        var runs = emptyList<IntRange>()

        val texts = assertDraws("a graph of days", inspect = { scene, pixels -> runs = xLabelRuns(scene, pixels, "days") }) {
            NoteeGraph(noteeGraphUiState = uiState)
        }

        // One run of ink per word: the numbers 0 to 2 of the axis would be 11, 0.2 apart
        assertEquals(3, runs.size, "The labels under the graph of days: $runs")
        // Its series has no name: the legend shows its colour alone
        assertEquals(listOf("days"), texts)
    }

    // More categories than a graph keeps a label for each of (8): their labels go on fewer ticks
    @Test
    fun theLabelsOfAGraphOfLongWordsStandApart() {
        val words = List(12) { "Pâtes complètes $it" }
        assertLabelsStandApart(
            "long words",
            xValues = List(12) { it.toDouble() },
            yValues = List(12) { (it % 3).toDouble() },
            labels = words,
            xLabels = words
        )
    }

    // Eight categories each keep their label (the Pixel pass, finding 14): on a wide graph they stand
    // apart on their ticks; on a phone's, where a word does not fit, slanted, each ending at its own
    // tick, none cut at an edge
    @Test
    fun theEightLabelsOfAGraphOfLongWordsAreAllWrittenApart() {
        val words = List(8) { "Pâtes complètes $it" }
        assertLabelsStandApart(
            "eight long words",
            xValues = List(8) { it.toDouble() },
            yValues = List(8) { (it % 3).toDouble() },
            labels = words,
            xLabels = words,
            widths = listOf(800),
        )

        val uiState = NoteeGraphUiState(
            title = "eight long words",
            graphType = "line",
            graphItems = listOf(NoteeGraphItem("", Color.Blue, "", "", List(8) { it.toDouble() }, List(8) { (it % 3).toDouble() })),
            xLabels = words
        )
        var ends = emptyList<IntRange>()
        var whole = emptyList<IntRange>()
        assertDraws("a graph of eight long words, 400 px wide", 400, inspect = { scene, pixels ->
            ends = xLabelRuns(scene, pixels, "eight long words", topRows = 3, joinedWithin = 15)
            whole = xLabelRuns(scene, pixels, "eight long words")
        }) {
            NoteeGraph(noteeGraphUiState = uiState)
        }
        // Ink within 15 px is one run: eight runs are eight labels apart, each at its tick
        assertEquals(8, ends.size, "The ends of the slanted labels at their ticks, 400 px wide: $ends")
        assertTrue(whole.first().first > 0 && whole.last().last < 400 - 1, "A slanted label cut at an edge, 400 px wide: $whole")
    }

    @Test
    fun aGraphOfOnePointLabelledIsDrawn() {
        val uiState = NoteeGraphUiState(
            title = "one day",
            graphType = "line",
            graphItems = listOf(NoteeGraphItem("", Color.Blue, "", "", listOf(0.0), listOf(3.0))),
            xLabels = listOf("lun")
        )
        var runs = emptyList<IntRange>()

        assertDraws("a graph of one day", inspect = { scene, pixels -> runs = xLabelRuns(scene, pixels, "one day") }) {
            NoteeGraph(noteeGraphUiState = uiState)
        }

        assertEquals(1, runs.size, "The labels under the graph of one day: $runs")
    }

    @Test
    fun theChipsOfAGraphAreDrawnUnderItsTitleWithoutSeries() {
        val uiState = NoteeGraphUiState(
            title = "Vide",
            graphType = "line",
            graphItems = emptyList(),
            chips = listOf(
                NoteeGraphChipUiState(Res.string.composition_error_cannot_show),
                NoteeGraphChipUiState(Res.string.dialog_box_text_delete_note, listOf("x: [1, 2]")),
            )
        )

        val texts = assertDraws("a graph of chips alone") { NoteeGraph(noteeGraphUiState = uiState) }

        val chips = runBlocking {
            listOf(getString(Res.string.composition_error_cannot_show), getString(Res.string.dialog_box_text_delete_note, "x: [1, 2]"))
        }
        assertEquals(listOf("Vide") + chips, texts)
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

    // The labels of numbers this large are wider than the graph of a phone, 1080 px at 2.75: the
    // line of the series, which goes up as its numbers do, must still go up from left to right,
    // over half the width at least, and the labels must keep their first digits. Its canvas is
    // 825 px high there
    @Test
    fun aGraphOfHugeNumbersKeepsItsPlotWideAndTheRightWayRound() {
        listOf(1e20, 1e29, 1e38).forEach { size ->
            val values = listOf(0.0, size, 2 * size, 3 * size)
            val uiState = NoteeGraphUiState(
                title = "huge numbers",
                graphType = "line",
                graphItems = listOf(NoteeGraphItem("", Color.Blue, "", "", xValues = values, yValues = values))
            )
            var line = emptyList<Pair<Int, Int>>()
            var labelsAtTheLeftEdge = emptyList<Pair<Int, Int>>()
            assertDraws("a graph of numbers of $size on a phone", width = 1080, height = 1200, density = 2.75f, inspect = { scene, pixels ->
                val canvas = canvasRows(scene, "huge numbers", height = 825)
                line = inkOf(pixels, canvas) { it.blue > 0.8f && it.red < 0.2f && it.green < 0.2f }
                labelsAtTheLeftEdge = inkOf(pixels, canvas) { it.red < 0.4f && it.green < 0.4f && it.blue < 0.4f }.filter { it.first < 2 }
            }) {
                NoteeGraph(noteeGraphUiState = uiState)
            }

            val (left, right) = line.first() to line.last()
            assertTrue(right.first - left.first >= 1080 / 2, "The line of numbers of $size spans $left to $right")
            assertTrue(left.second > right.second, "The line of numbers of $size goes down from $left to $right")
            // A label too long for its room ends with …: none loses its first digits at the edge
            assertEquals(emptyList(), labelsAtTheLeftEdge, "Labels of numbers of $size cut at the left edge")
        }
    }

    // The rows of the canvas of a graph, under its title: the legend under it is left out
    private fun canvasRows(scene: ImageComposeScene, title: String, height: Int): IntRange {
        val top = scene.semanticsOwners.flatMap { nodesOf(it.unmergedRootSemanticsNode) }
            .first { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == title } }
            .boundsInRoot.bottom.roundToInt()
        return top until top + height
    }

    // The ink of this colour in these rows, column by column from the left: the middle of the ink
    // of each column
    private fun inkOf(pixels: PixelMap, rows: IntRange, isOfTheColour: (Color) -> Boolean): List<Pair<Int, Int>> =
        (0 until pixels.width).mapNotNull { x ->
            val ink = rows.filter { y -> pixels[x, y].let { it.alpha > 0.5f && isOfTheColour(it) } }
            if (ink.isEmpty()) null else x to (ink.first() + ink.last()) / 2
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
        assertDraws("a collage of no photo") { NoteePictureCollage(pictures = emptyList(), onPhotoClicked = {}) }
    }

    @Test
    fun aCollageOfFivePhotosIsStillDrawnWithNoneHidden() {
        val photos = List(5) { NoteeAttachedFile("", "missing-photo-$it.jpg", "missing-photo-$it.jpg", hasIgnoredAttributes = false) }

        val texts = assertDraws("a collage of five photos") { NoteePictureCollage(pictures = photos, onPhotoClicked = {}) }

        // No « +2 more » tile: every photo has its own
        assertEquals(emptyList(), texts)
    }

    @Test
    fun anErrorLineIsDrawnAmongTheOtherItems() {
        val items = listOf(
            CompositionItem.Title(key = "title 0", uiState = NoteeTitleUiState(title = AnnotatedString("Before"), size = NoteeTitleSize.BIG_TITLE)),
            CompositionItem.Error(key = "directive 0", raw = "::var[Pas fermé{a=1}", reason = Res.string.composition_error_cannot_show),
            CompositionItem.Quote(key = "quote 0", quote = AnnotatedString("after")),
        )
        val uiState = CompositionUiState(
            windowControlButtonsStateFlow = MutableStateFlow(emptyList()),
            compositionItemListStateFlow = MutableStateFlow(items),
            isFullScreenStateFlow = MutableStateFlow(false),
            onLeaveFullScreen = {}
        )

        val texts = assertDraws("the pane with an error line") { CompositionScreen(compositionUiState = uiState) }

        val reason = runBlocking { getString(Res.string.composition_error_cannot_show) }
        assertEquals(listOf("Before", "::var[Pas fermé{a=1}", reason, "after"), texts)
    }

    @Test
    fun theBannerAndTheCardsOfDirectivesAreDrawnWithWhatTheySay() {
        val items = listOf(
            CompositionItem.Banner(key = "directive 0", text = Res.string.composition_banner_newer_version),
            CompositionItem.Unknown(key = "directive 1", raw = "::red[x]", hint = Res.string.composition_hint_inline_directive, hintArgs = listOf("red")),
            CompositionItem.Unknown(key = "directive 2", raw = "::foo"),
            CompositionItem.Error(
                key = "directive 3", raw = "::var[Nb]{nb-personnes=3}",
                reason = Res.string.composition_error_directive_not_in_a_name, reasonArgs = listOf("-")
            ),
            CompositionItem.Variable(
                key = "directive 4", uiState = NoteeVariableUiState(
                    editType = "edit", inputType = "str", onValueChange = {}, name = "nom", label = AnnotatedString("Nom"), value = "Jean",
                    warnings = listOf(NoteeVariableWarning(Res.string.composition_warning_word_ignored, listOf("Paul", "Jean Paul")))
                )
            ),
        )
        val uiState = CompositionUiState(
            windowControlButtonsStateFlow = MutableStateFlow(emptyList()),
            compositionItemListStateFlow = MutableStateFlow(items),
            isFullScreenStateFlow = MutableStateFlow(false),
            onLeaveFullScreen = {}
        )

        val texts = assertDraws("the pane with a banner and cards") { CompositionScreen(compositionUiState = uiState) }

        val said = runBlocking {
            listOf(
                getString(Res.string.composition_banner_newer_version),
                getString(Res.string.composition_hint_inline_directive, "red"),
                getString(Res.string.composition_error_directive_not_in_a_name, "-"),
                getString(Res.string.composition_warning_word_ignored, "Paul", "Jean Paul"),
            )
        }
        assertEquals(
            listOf(said[0], "::red[x]", said[1], "::foo", "::var[Nb]{nb-personnes=3}", said[2], "NOM :", "Nom", said[3]),
            texts
        )
    }

    // What the note holds is never cut with a …: a title, the label of a field and the line of a card
    // go on over as many lines as they need, as a paragraph does, and their lines are no closer than
    // the size of their text, or they run into each other
    @Test
    fun aLongTextOfTheNoteGoesOnOverSeveralLinesAndIsNeverCut() {
        val long = "Courses de la semaine au marché du samedi, avant midi, " + "et le reste ".repeat(12)
        val cut = mutableListOf<String>()
        val crammed = mutableListOf<String>()

        assertDraws("long texts in a narrow pane", width = 200, height = 4_000, inspect = { scene, _ ->
            scene.semanticsOwners.flatMap { nodesOf(it.unmergedRootSemanticsNode) }.forEach { node ->
                val layouts = mutableListOf<TextLayoutResult>()
                node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
                layouts.forEach { layout ->
                    val text = layout.layoutInput.text.text.take(30)
                    if (layout.multiParagraph.didExceedMaxLines) cut += text
                    val style = layout.layoutInput.style
                    if (layout.lineCount > 1 && style.lineHeight.value < style.fontSize.value) crammed += text
                }
            }
        }) {
            Column {
                NoteeTitle(uiState = NoteeTitleUiState(title = AnnotatedString(long), size = NoteeTitleSize.BIG_TITLE))
                NoteeVariable(
                    uiState = NoteeVariableUiState(
                        editType = "edit", inputType = "str", onValueChange = {}, name = "nom", label = AnnotatedString(long), value = "Jean"
                    )
                )
                NoteeUnknown(raw = "::foo[$long]")
                NoteeError(raw = "::var[$long]{a=1} // à revoir", reason = Res.string.composition_error_directive_text_after)
                NoteeGraph(noteeGraphUiState = NoteeGraphUiState(title = long, graphType = "line", graphItems = emptyList()))
            }
        }

        assertEquals(emptyList(), cut, "Cut")
        assertEquals(emptyList(), crammed, "Lines closer than the size of their text")
    }

    // The pane of a note of one paragraph
    private fun paneOf(vararg items: CompositionItem) = CompositionUiState(
        windowControlButtonsStateFlow = MutableStateFlow(emptyList()),
        compositionItemListStateFlow = MutableStateFlow(items.toList()),
        isFullScreenStateFlow = MutableStateFlow(true),
        onLeaveFullScreen = {}
    )

    // The pixels where a composable draws :foo[texte] otherwise than plain « texte »: their rows, and
    // the runs of them along the first row. A row where plain « texte » has dark ink is said too
    private fun dotsOf(what: String, content: @Composable (AnnotatedString) -> Unit): Triple<List<Int>, List<IntRange>, Boolean> {
        fun isDark(color: Color) = color.alpha > 0.5f && color.red < 0.4f && color.green < 0.4f && color.blue < 0.4f
        var plain: PixelMap? = null
        assertDraws("$what of plain text", inspect = { _, pixels -> plain = pixels }) { content(noteeStyledText("texte")) }
        var dots = Triple(emptyList<Int>(), emptyList<IntRange>(), false)
        assertDraws("$what of :foo[texte]", inspect = { _, pixels ->
            fun differs(x: Int, y: Int) = pixels[x, y] != plain!![x, y]
            val rows = (0 until pixels.height).filter { y -> (0 until pixels.width).any { x -> differs(x, y) } }
            val row = rows.firstOrNull() ?: return@assertDraws
            val runs = mutableListOf<IntRange>()
            (0 until pixels.width).filter { x -> differs(x, row) }.forEach { x ->
                if (runs.isNotEmpty() && x - runs.last().last <= 1) runs[runs.lastIndex] = runs.last().first..x else runs += x..x
            }
            val throughTheLetters = (runs.first().first..runs.last().last).any { x -> isDark(plain!![x, row]) }
            dots = Triple(rows, runs, throughTheLetters)
        }) { content(noteeStyledText(":foo[texte]")) }
        return dots
    }

    // Section 6: an unknown inline :foo[texte] shows « texte » plain with a dotted underline, wherever
    // the pane shows the text of the note
    @Test
    fun theTextOfADirectiveNoteeDoesNotKnowIsUnderlinedWithDots() {
        val composables = listOf<Pair<String, @Composable (AnnotatedString) -> Unit>>(
            "a paragraph" to { text -> CompositionScreen(compositionUiState = paneOf(CompositionItem.Text(key = "paragraph 0", text = text))) },
            "a title" to { text -> NoteeTitle(uiState = NoteeTitleUiState(title = text, size = NoteeTitleSize.DEFAULT_TITLE)) },
            "an item" to { text -> NoteeList(uiState = NoteeListUiState(listOf(NoteeListItemUiState(level = 0, number = null, isChecked = null, text = text)))) },
            "a quote" to { text -> NoteeQuote(quote = text) },
            "a callout" to { text -> NoteeCallout(type = NoteeCalloutType.Tip, title = null, text = text) },
            "a field's label" to { text ->
                NoteeVariable(uiState = NoteeVariableUiState(editType = "edit", inputType = "str", onValueChange = {}, name = "x", label = text, value = "1"))
            },
        )

        val wrong = composables.mapNotNull { (what, content) ->
            val (rows, runs, throughTheLetters) = dotsOf(what, content)
            when {
                rows.isEmpty() -> "$what draws no line under the text"
                rows.last() - rows.first() > 3 -> "$what draws more than a line, on rows $rows"
                runs.size < 5 -> "$what draws a line of ${runs.size} dashes: $runs"
                throughTheLetters -> "$what draws the line through the letters, on row ${rows.first()}"
                else -> null
            }
        }

        assertEquals(emptyList(), wrong)
    }

    // A tap on it says « :foo inconnu (version plus récente ?) » under the text, a second one hides it
    @Test
    fun aTapOnTheTextOfADirectiveNoteeDoesNotKnowSaysSo() {
        val pane = paneOf(CompositionItem.Text(key = "paragraph 0", text = noteeStyledText("Voir :foo[texte] ici")))
        val shown = mutableListOf<List<String>>()

        assertDraws("a tap on :foo[texte]", inspect = { scene, _ ->
            fun texts() = scene.semanticsOwners.flatMap { textsOf(it.unmergedRootSemanticsNode) }
            val paragraph = scene.semanticsOwners.flatMap { nodesOf(it.unmergedRootSemanticsNode) }
                .first { node -> node.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text == "Voir texte ici" }
            // « texte » is the middle word of the line
            val tap = paragraph.boundsInRoot.let { Offset(it.left + it.width * 0.45f, it.center.y) }
            repeat(2) {
                scene.sendPointerEvent(PointerEventType.Move, tap)
                scene.sendPointerEvent(PointerEventType.Press, tap, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, tap, button = PointerButton.Primary)
                scene.render()
                shown += texts()
            }
        }) { CompositionScreen(compositionUiState = pane) }

        val hint = runBlocking { getString(Res.string.composition_hint_unknown_inline_directive, "foo") }
        assertEquals(listOf(listOf("Voir texte ici", hint), listOf("Voir texte ici")), shown)
    }

    // With the name of its type when its first line gives no title
    @Test
    fun aCalloutIsDrawnWithItsTitleAndItsText() {
        val items = listOf(
            CompositionItem.Callout(key = "quote 0", type = NoteeCalloutType.Tip, title = null, text = AnnotatedString("Prendre les sacs.")),
            CompositionItem.Callout(key = "quote 1", type = NoteeCalloutType.Note, title = AnnotatedString("Plié"), text = AnnotatedString("")),
        )
        val uiState = CompositionUiState(
            windowControlButtonsStateFlow = MutableStateFlow(emptyList()),
            compositionItemListStateFlow = MutableStateFlow(items),
            isFullScreenStateFlow = MutableStateFlow(false),
            onLeaveFullScreen = {}
        )

        val texts = assertDraws("the pane with two callouts") { CompositionScreen(compositionUiState = uiState) }

        assertEquals(listOf(runBlocking { getString(Res.string.composition_callout_tip) }, "Prendre les sacs.", "Plié"), texts)
    }

    // The reading of a line puts no limit on how deep its marks go, since it no longer goes one step
    // deeper for each: the pane still draws them, each inside the one before it. Its time grows faster
    // than their number, as for as many styles side by side: 8,000 take about a second on a Mac
    @Test
    fun aLineOfMarksInsideMarksAsDeepAsTheyGoIsDrawn() {
        val text = noteeStyledText("*a ".repeat(8_000) + "b* ".repeat(8_000))

        val texts = assertDraws("8,000 italics inside each other") { Text(text) }

        assertEquals(listOf(text.text), texts)
    }

    @Test
    fun aCodeBlockIsDrawnAsTyped() {
        val code = "fun main() {\n    println(\"} # |\")\n}"

        val texts = assertDraws("a code block") { NoteeCode(code = AnnotatedString(code)) }

        assertEquals(listOf(code), texts)
    }

    @Test
    fun aCodeBlockIsDrawnWithItsHint() {
        val texts = assertDraws("a code block with a hint") {
            NoteeCode(code = AnnotatedString("a,b"), hint = Res.string.composition_hint_unknown_component)
        }

        assertEquals(listOf("a,b", runBlocking { getString(Res.string.composition_hint_unknown_component) }), texts)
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

    // ---- SECTIONS AND FRAMES ----

    // Closed, only its title is drawn; open, what it holds is drawn under it, as the pane draws it.
    // A section with no title is called Details
    @Test
    fun aSectionIsDrawnWithItsTitleAndWhatItHoldsOnlyWhileOpen() {
        val pane = paneOf(
            CompositionItem.Details(
                key = "section 0", title = AnnotatedString("Plus"), isOpen = false, onOpenChange = {},
                items = listOf(CompositionItem.Text(key = "paragraph 0", text = AnnotatedString("caché")))
            ),
            CompositionItem.Details(
                key = "section 1", title = null, isOpen = true, onOpenChange = {},
                items = listOf(
                    CompositionItem.Details(
                        key = "section 2", title = AnnotatedString("B"), isOpen = true, onOpenChange = {},
                        items = listOf(CompositionItem.Quote(key = "quote 0", quote = AnnotatedString("dedans")))
                    ),
                    CompositionItem.Text(key = "paragraph 1", text = AnnotatedString("aussi")),
                )
            ),
        )

        val texts = assertDraws("two sections") { CompositionScreen(compositionUiState = pane) }

        assertEquals(listOf("Plus", runBlocking { getString(Res.string.composition_details_title) }, "B", "dedans", "aussi"), texts)
    }

    @Test
    fun aTapOnTheTitleOfASectionOpensOrClosesIt() {
        val asked = mutableListOf<Boolean>()
        listOf(false, true).forEach { isOpen ->
            val pane = paneOf(
                CompositionItem.Details(
                    key = "section 0", title = AnnotatedString("Plus"), isOpen = isOpen, onOpenChange = { asked += it },
                    items = listOf(CompositionItem.Text(key = "paragraph 0", text = AnnotatedString("dedans")))
                )
            )

            assertDraws("a tap on a section", inspect = { scene, _ ->
                val title = scene.semanticsOwners.flatMap { nodesOf(it.unmergedRootSemanticsNode) }
                    .first { node -> node.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text == "Plus" }
                val tap = title.boundsInRoot.center
                scene.sendPointerEvent(PointerEventType.Move, tap)
                scene.sendPointerEvent(PointerEventType.Press, tap, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, tap, button = PointerButton.Primary)
                scene.render()
            }) { CompositionScreen(compositionUiState = pane) }
        }

        assertEquals(listOf(true, false), asked)
    }

    // The dialog of the keys lists each name and the one host it goes to, never a secret, and a tap
    // deletes one. A device without a store for keys says so, with nothing to fill in
    @Test
    fun theKeysOfTheDeviceAreDrawnWithTheirHostsOnly() {
        val deleted = mutableListOf<String>()
        fun keysOf(canKeepKeys: Boolean) = CompositionUiState(
            windowControlButtonsStateFlow = MutableStateFlow(emptyList()),
            compositionItemListStateFlow = MutableStateFlow(emptyList()),
            isFullScreenStateFlow = MutableStateFlow(false),
            onLeaveFullScreen = {},
            keysStateFlow = MutableStateFlow(
                NoteeKeysUiState(
                    canKeepKeys = canKeepKeys, keys = listOf(NoteeKeyInfo("github", "api.github.com")), name = "gitlab", host = "gitlab.com",
                    onSave = { _, _, _ -> }, onDelete = { deleted += it }, onDismiss = {}
                )
            )
        )
        val (sentTo, onlyTo, delete, unavailable) = runBlocking {
            listOf(
                getString(Res.string.composition_keys_sent_to, "github", "api.github.com"), getString(Res.string.composition_keys_only_to, "gitlab.com"),
                getString(Res.string.composition_keys_delete), getString(Res.string.composition_keys_unavailable),
            )
        }

        val texts = assertDraws("the keys", inspect = { scene, _ ->
            val button = scene.semanticsOwners.flatMap { nodesOf(it.unmergedRootSemanticsNode) }
                .first { node -> node.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text == delete }
            val tap = button.boundsInRoot.center
            scene.sendPointerEvent(PointerEventType.Move, tap)
            scene.sendPointerEvent(PointerEventType.Press, tap, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, tap, button = PointerButton.Primary)
            scene.render()
        }) { CompositionScreen(compositionUiState = keysOf(canKeepKeys = true)) }
        val withoutAStore = assertDraws("no store for keys") { CompositionScreen(compositionUiState = keysOf(canKeepKeys = false)) }

        // The form is filled in for gitlab, and says where its key will go
        assertTrue(sentTo in texts && onlyTo in texts, "$texts")
        assertEquals(listOf("github"), deleted)
        assertTrue(unavailable in withoutAStore && sentTo !in withoutAStore, "$withoutAStore")
    }

    // An api shows its name, its host and its status, and a tap on ↻ asks it again
    @Test
    fun anApiIsDrawnWithItsStatusAndATapOnItsButtonAsksIt() {
        var asked = 0
        var keysOpened = 0
        val statuses = listOf(NoteeApiStatus.Waiting, NoteeApiStatus.Answered, NoteeApiStatus.Failed(Res.string.composition_api_no_network))
        val texts = statuses.map { status ->
            val pane = paneOf(
                CompositionItem.Api(key = "code 0", uiState = NoteeApiUiState(name = "meteo", host = "api.open-meteo.com", status = status, onRefresh = { asked++ }, onKeys = { keysOpened++ }))
            )
            assertDraws("an api", inspect = { scene, _ ->
                val button = scene.semanticsOwners.flatMap { nodesOf(it.unmergedRootSemanticsNode) }
                    .first { node -> node.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() == runBlocking { getString(Res.string.composition_api_refresh) } }
                val tap = button.boundsInRoot.center
                scene.sendPointerEvent(PointerEventType.Move, tap)
                scene.sendPointerEvent(PointerEventType.Press, tap, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, tap, button = PointerButton.Primary)
                scene.render()
            }) { CompositionScreen(compositionUiState = pane) }
        }

        val (answered, noNetwork) = runBlocking { getString(Res.string.composition_api_answered) to getString(Res.string.composition_api_no_network) }
        assertEquals(
            listOf(
                listOf("meteo", "api.open-meteo.com", "…", "🔑", "↻"), listOf("meteo", "api.open-meteo.com", answered, "🔑", "↻"),
                listOf("meteo", "api.open-meteo.com", noNetwork, "🔑", "↻")
            ),
            texts
        )
        assertEquals(3, asked)
        assertEquals(0, keysOpened)
    }

    // An answer that arrived says when, quietly after it
    @Test
    fun anAnsweredApiSaysWhenItsAnswerArrived() {
        val at = kotlin.time.Clock.System.now().toEpochMilliseconds() - 3 * 60_000 - 5_000
        val pane = paneOf(
            CompositionItem.Api(key = "code 0", uiState = NoteeApiUiState(name = "meteo", host = "api.open-meteo.com", status = NoteeApiStatus.Answered, onRefresh = {}, receivedAt = at))
        )
        val texts = assertDraws("an api answered 3 minutes ago") { CompositionScreen(compositionUiState = pane) }
        val (answered, ago) = runBlocking { getString(Res.string.composition_api_answered) to getString(Res.string.time_minutes_ago, 3) }
        assertTrue("$answered · $ago" in texts, "$texts")
    }

    // A choice is a drop-down list: a tap on the field opens it, and a tap on an item writes it. A
    // read-only choice does not open, and writes nothing
    @Test
    fun aTapOnAnItemOfAChoiceWritesIt() {
        val written = mutableListOf<String>()
        val listed = mutableListOf<String>()
        listOf("edit", "ro").forEach { mode ->
            val pane = paneOf(
                CompositionItem.Variable(
                    key = "directive 0", uiState = NoteeVariableUiState(
                        editType = mode, inputType = "choice", onValueChange = { written += "$mode $it" }, name = "m",
                        label = AnnotatedString("Magasin"), value = "marché", options = listOf("marché", "supérette")
                    )
                )
            )

            assertDraws("a tap on an item of a choice", inspect = { scene, _ ->
                fun nodeOf(text: String) = scene.semanticsOwners.flatMap { nodesOf(it.unmergedRootSemanticsNode) }
                    .firstOrNull { node -> node.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text == text }
                fun tap(at: Offset) {
                    scene.sendPointerEvent(PointerEventType.Move, at)
                    scene.sendPointerEvent(PointerEventType.Press, at, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
                    scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
                    // The list opens over a few frames
                    repeat(30) { frame -> scene.render(nanoTime = (frame + 1) * 16_000_000L) }
                }
                // The label is inside the field
                tap(nodeOf("Magasin")!!.boundsInRoot.center)
                val item = nodeOf("supérette")
                if (item != null) {
                    listed += mode
                    tap(item.boundsInRoot.center)
                }
            }) { CompositionScreen(compositionUiState = pane) }
        }

        assertEquals(listOf("edit"), listed, "the modes whose list opened")
        assertEquals(listOf("edit supérette"), written)
    }

    // As deep as the parser lets them go
    @Test
    fun eightSectionsOneInsideTheOtherAreDrawn() {
        var item: CompositionItem = CompositionItem.Text(key = "paragraph 0", text = AnnotatedString("au fond"))
        (1..8).forEach { depth ->
            item = CompositionItem.Details(key = "section $depth", title = AnnotatedString("$depth"), isOpen = true, onOpenChange = {}, items = listOf(item))
        }

        val texts = assertDraws("8 sections inside each other") { CompositionScreen(compositionUiState = paneOf(item)) }

        assertEquals((8 downTo 1).map { "$it" } + "au fond", texts)
    }

    @Test
    fun aFrameIsDrawnWithItsNameItsHintAndWhatItHolds() {
        val pane = paneOf(
            CompositionItem.Frame(
                key = "section 0", name = "var", hint = Res.string.composition_hint_line_directive, hintArgs = listOf("var"),
                items = listOf(CompositionItem.Text(key = "paragraph 0", text = AnnotatedString("dedans")))
            ),
            CompositionItem.Frame(key = "section 1", name = "foo", items = emptyList()),
        )

        val texts = assertDraws("two frames") { CompositionScreen(compositionUiState = pane) }

        assertEquals(listOf("var", runBlocking { getString(Res.string.composition_hint_line_directive, "var") }, "dedans", "foo"), texts)
    }

    // ---- TABLES ----

    private fun tableOf(caption: String?, alignments: List<NoteeTableAlignment>, vararg lines: List<String>) = NoteeTableUiState(
        caption = caption?.let(::AnnotatedString),
        name = caption?.lowercase(),
        columns = lines.first().mapIndexed { index, header -> NoteeTableColumnUiState(AnnotatedString(header), alignments[index]) },
        rows = lines.drop(1).map { row -> row.map(::AnnotatedString) }
    )

    @Test
    fun aTableIsDrawnWithItsCaptionItsWarningItsHeaderAndItsCells() {
        val table = tableOf("€", listOf(NoteeTableAlignment.None, NoteeTableAlignment.Right), listOf("Article", "Prix"), listOf("Pain", "1,20"), listOf("", "=qté * prix"))
            .copy(warnings = listOf(NoteeTableWarning(Res.string.composition_warning_table_without_name, listOf("€"))))

        val texts = assertDraws("a table") { CompositionScreen(compositionUiState = paneOf(CompositionItem.Table(key = "table 0", uiState = table))) }

        val warning = runBlocking { getString(Res.string.composition_warning_table_without_name, "€") }
        assertEquals(listOf("€", warning, "Article", "Prix", "Pain", "1,20", "", "=qté * prix"), texts)
    }

    // Each column is as wide as its widest cell, which stays on one line, and its cells line up as
    // its |---| line says: the header too, as in GFM
    @Test
    fun theCellsOfAColumnLineUpAsItsDelimiterRowSays() {
        val table = tableOf(
            null, listOf(NoteeTableAlignment.Left, NoteeTableAlignment.Center, NoteeTableAlignment.Right),
            listOf("Article", "Qté", "Prix"), listOf("Pain", "2", "1"), listOf("Gâteau aux noix", "12 douzaines", "11,50 euros")
        )
        val bounds = mutableMapOf<String, androidx.compose.ui.geometry.Rect>()

        assertDraws("a table lined up", inspect = { scene, _ ->
            scene.semanticsOwners.flatMap { nodesOf(it.unmergedRootSemanticsNode) }.forEach { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text?.let { bounds[it] = node.boundsInRoot }
            }
        }) { CompositionScreen(compositionUiState = paneOf(CompositionItem.Table(key = "table 0", uiState = table))) }

        fun near(a: Float, b: Float) = kotlin.math.abs(a - b) <= 1f
        assertTrue(near(bounds.getValue("Article").left, bounds.getValue("Gâteau aux noix").left), "Left: $bounds")
        assertTrue(near(bounds.getValue("Qté").center.x, bounds.getValue("2").center.x), "Centre: $bounds")
        assertTrue(near(bounds.getValue("2").center.x, bounds.getValue("12 douzaines").center.x), "Centre: $bounds")
        assertTrue(near(bounds.getValue("Prix").right, bounds.getValue("1").right), "Right: $bounds")
        assertTrue(near(bounds.getValue("1").right, bounds.getValue("11,50 euros").right), "Right: $bounds")
        // The widest cell of the first column pushes the second one past it, on every row
        assertTrue(bounds.getValue("Gâteau aux noix").right < bounds.getValue("12 douzaines").left, "Widths: $bounds")
        assertTrue(near(bounds.getValue("Gâteau aux noix").height, bounds.getValue("Pain").height), "One line: $bounds")
        assertTrue(near(bounds.getValue("Pain").top, bounds.getValue("1").top) && bounds.getValue("Pain").top < bounds.getValue("Gâteau aux noix").top, "Rows: $bounds")
    }

    // On a phone, a wide table scrolls sideways: it is drawn whole, whatever its width, and a long
    // cell goes on over several lines
    @Test
    fun aWideTableAndALongCellAreDrawnInANarrowPane() {
        val table = tableOf(
            null, List(30) { NoteeTableAlignment.None },
            List(30) { "Colonne $it" }, List(30) { if (it == 0) "un texte long ".repeat(40) else "$it" }
        )
        var lines = 0
        var scrollsBy = 0f

        val texts = assertDraws("a wide table", width = 300, inspect = { scene, _ ->
            scrollsBy = scene.semanticsOwners.flatMap { nodesOf(it.unmergedRootSemanticsNode) }
                .maxOf { node -> node.config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange)?.maxValue() ?: 0f }
            val long = scene.semanticsOwners.flatMap { nodesOf(it.unmergedRootSemanticsNode) }
                .first { node -> node.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text?.startsWith("un texte") == true }
            val first = scene.semanticsOwners.flatMap { nodesOf(it.unmergedRootSemanticsNode) }
                .first { node -> node.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text == "Colonne 0" }
            lines = (long.boundsInRoot.height / first.boundsInRoot.height).toInt()
        }) { CompositionScreen(compositionUiState = paneOf(CompositionItem.Table(key = "table 0", uiState = table))) }

        assertEquals(60, texts.size)
        assertTrue(scrollsBy > 0f, "The table scrolls by $scrollsBy")
        assertTrue(lines > 2, "The long cell takes $lines lines")
    }
}
