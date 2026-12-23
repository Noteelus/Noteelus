package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph

import com.melanoxy.noteelus.core.notee.readNoteeGraph
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.nextUp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// The axes are found while the graph is drawn, on the main thread. Whatever the numbers of a note,
// an axis must come back at once, with a few finite ticks going up, each with a label of its own
class GraphAxisTest {

    // A loop that never ends must fail the test, not hang it: the work runs on a thread of its own
    private fun <T> withinASecond(what: String, block: () -> T): T {
        var result: Result<T>? = null
        val worker = thread(isDaemon = true) { result = runCatching(block) }
        worker.join(1_000)
        assertFalse(worker.isAlive, "Still computing $what after a second")
        return result!!.getOrThrow()
    }

    private fun labelsOf(axis: GraphAxis): List<String> = axis.ticks.map { graphTickLabel(it, axis.step) }

    private fun assertSensibleAxis(vararg values: Double): GraphAxis {
        val axis = withinASecond("the axis of ${values.toList()}") { graphAxis(values.toList()) }
        val ticks = axis.ticks
        val margin = (axis.end - axis.start) * 1e-9

        assertTrue(axis.start.isFinite() && axis.end.isFinite() && axis.start < axis.end, "$axis")
        assertTrue(ticks.size in 2..20, "A few ticks: $axis")
        assertTrue(ticks.all { it.isFinite() && it >= axis.start - margin && it <= axis.end + margin }, "$axis")
        assertTrue(ticks.zipWithNext().all { (lower, upper) -> lower < upper }, "Ticks go up: $axis")
        // A number beyond the largest Float is left out, as when the numbers were read as Floats
        values.filter { abs(it) <= Float.MAX_VALUE }.forEach { value ->
            assertTrue(value >= axis.start - margin && value <= axis.end + margin, "$value is on $axis")
        }

        val labels = labelsOf(axis)
        assertTrue(labels.none { 'E' in it }, "Labels written out in full: $labels")
        assertEquals(labels, labels.distinct(), "A label of its own for each tick")
        return axis
    }

    @Test
    fun aPlainRangeKeepsItsTicks() {
        val axis = assertSensibleAxis(0.0, 4.0, 10.0)

        assertEquals((0..10).map { it.toDouble() }, axis.ticks)
        assertEquals((0..10).map { "$it" }, labelsOf(axis))
    }

    @Test
    fun dayNumbersGetAnAxis() {
        assertSensibleAxis(20240101.0, 20240102.0, 20240103.0)
    }

    @Test
    fun theTicksOfDayNumbersReadAsTheDaysAndTheirHalves() {
        val axis = assertSensibleAxis(20240101.0, 20240102.0, 20240103.0, 20240104.0, 20240105.0)

        assertEquals((2 * 20240101..2 * 20240105).map { "${it / 2}.${it % 2 * 5}" }, labelsOf(axis))
    }

    @Test
    fun theTicksOfAStepOfFiveHundredthsHaveTwoDecimals() {
        val axis = assertSensibleAxis(0.0, 0.1, 0.2, 0.3, 0.4)

        assertEquals((0..40 step 5).map { "0.${it.toString().padStart(2, '0')}" }, labelsOf(axis))
    }

    @Test
    fun theTicksOfAStepOfATenthHaveOneDecimal() {
        // Worked out from the ends of the grid, their step is 0.09999999999999994
        val axis = assertSensibleAxis(-3.0, -2.45)

        assertEquals((30 downTo 24).map { "-${it / 10}.${it % 10}" }, labelsOf(axis))
    }

    @Test
    fun theTicksOfBillionsAreWrittenInFull() {
        val axis = assertSensibleAxis(0.0, 1e9, 2e9, 3e9)

        assertEquals(listOf("0", "500000000", "1000000000", "1500000000", "2000000000", "2500000000", "3000000000"), labelsOf(axis))
    }

    @Test
    fun aGraphFenceKeepsEveryDigitOfItsNumbers() {
        val graph = readNoteeGraph("x: [20240101, 20240102, 20240103, 20240104, 20240105]\ny: [0.05, 3000000000, 3000000001, 5, 4]")

        // As Floats, 20240101 was 20240100 and 20240105 was 20240104
        assertEquals(listOf(20240101.0, 20240102.0, 20240103.0, 20240104.0, 20240105.0), graph.xValues)
        assertEquals(listOf(0.05, 3e9, 3000000001.0, 5.0, 4.0), graph.series.single())
    }

    @Test
    fun negativeNumbersGetAnAxis() {
        assertSensibleAxis(-50.0, -10.0, -30.0)
    }

    @Test
    fun aFlatSeriesGetsARangeAroundItsValue() {
        assertSensibleAxis(5.0, 5.0, 5.0)
        assertSensibleAxis(0.0, 0.0)
        assertSensibleAxis(-3.0, -3.0)
    }

    @Test
    fun aSinglePointGetsARangeAroundItsValue() {
        assertSensibleAxis(42.0)
        assertSensibleAxis(20240101.0)
        assertSensibleAxis(Float.MAX_VALUE.toDouble())
    }

    @Test
    fun noNumberAtAllStillGivesAnAxis() {
        assertSensibleAxis()
        assertSensibleAxis(Double.NaN)
        assertSensibleAxis(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)
    }

    @Test
    fun whatIsNotANumberIsLeftOut() {
        val axis = assertSensibleAxis(Double.NaN, 1.0, 2.0)
        assertSensibleAxis(1.0, Double.POSITIVE_INFINITY, 3.0)
        assertSensibleAxis(Double.NEGATIVE_INFINITY, -2.0, Double.POSITIVE_INFINITY)

        assertTrue(axis.end - axis.start <= 2.0, "The axis is the one of 1 to 2: $axis")
    }

    @Test
    fun theWidestRangeOfFloatsGetsAnAxis() {
        assertSensibleAxis(-Float.MAX_VALUE.toDouble(), Float.MAX_VALUE.toDouble())
        assertSensibleAxis(0.0, Float.MAX_VALUE.toDouble())
        assertSensibleAxis(-1e30, 1e-30)
    }

    @Test
    fun aNumberBeyondTheLargestFloatIsLeftOut() {
        val axis = assertSensibleAxis(1.0, 2.0, 1e39)
        assertSensibleAxis(-Double.MAX_VALUE, Double.MAX_VALUE)
        assertSensibleAxis(-1e300, 3.0, 1e308)

        assertTrue(axis.end - axis.start <= 2.0, "The axis is the one of 1 to 2: $axis")
    }

    @Test
    fun theSmallestRangeOfFloatsGetsAnAxis() {
        assertSensibleAxis(1.0, 1f.nextUp().toDouble())
        assertSensibleAxis(0.0, Float.MIN_VALUE.toDouble())
    }

    @Test
    fun numbersTooCloseToStepBetweenGetARangeAroundThem() {
        assertSensibleAxis(0.0, Double.MIN_VALUE)
        assertSensibleAxis(1e-300, 2e-300)
        assertSensibleAxis(1.0, 1.0.nextUp())
        assertSensibleAxis(20240101.0, 20240101.0.nextUp())
    }

    @Test
    fun aStepTooSmallForTheAxisGivesAFewTicks() {
        val ticks = withinASecond("ticks one billionth apart") { graphTicks(0.0, 1.0, 1e-9) }

        assertTrue(ticks.size in 2..20, "A few ticks: $ticks")
        assertEquals(0.0, ticks.first())
        assertEquals(1.0, ticks.last(), 1e-12)
    }

    @Test
    fun aStepThatCannotMoveGivesTheEndsOfTheAxis() {
        listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY, 2.0).forEach { step ->
            assertEquals(listOf(0.0, 1.0), withinASecond("ticks $step apart") { graphTicks(0.0, 1.0, step) })
        }
    }

    @Test
    fun aPointThatIsNotANumberIsLeftOutOfTheLine() {
        assertEquals(
            listOf(1.0 to 2.0, 4.0 to 1.0),
            graphPoints(listOf(1.0, Double.NaN, 3.0, 4.0, 1e39), listOf(2.0, 4.0, Double.POSITIVE_INFINITY, 1.0, 5.0))
        )
    }

    @Test
    fun aLabelShowsTheDecimalsOfItsStep() {
        assertEquals("2.0", graphTickLabel(2.0, 0.1))
        assertEquals("0.3", graphTickLabel(0.1 + 0.2, 0.1))
        assertEquals("0.0", graphTickLabel(-0.04, 0.1))
        assertEquals("-12.5", graphTickLabel(-12.5, 0.5))
        assertEquals("20240102.0", graphTickLabel(20240102.0, 0.1))
        assertEquals("1000000000.0", graphTickLabel(1e9, 0.1))
        assertEquals("37", graphTickLabel(37.0, 1.0))
        assertEquals("30", graphTickLabel(30.0, 10.0))
        assertEquals("1.2", graphTickLabel(1.2, 0.2))
        assertEquals("0.15", graphTickLabel(0.15, 0.05))
        assertEquals("0.20", graphTickLabel(0.2, 0.05))
        assertEquals("0.00001", graphTickLabel(0.00001, 0.00001))
        // The ticks of -3 to -2.45 are 0.09999999999999994 apart: a step of a tenth all the same
        assertEquals("-2.5", graphTickLabel(-2.5, 0.09999999999999994))
    }

    @Test
    fun aLabelKeepsItsSign() {
        assertEquals("-0.5", graphTickLabel(-0.5, 0.5))
        assertEquals("-0.05", graphTickLabel(-0.05, 0.05))
        assertEquals("-3000000000", graphTickLabel(-3e9, 5e8))
    }

    @Test
    fun aLabelIsWrittenInFullHoweverLargeItsNumber() {
        assertEquals("20240101.5", graphTickLabel(20240101.5, 0.5))
        assertEquals("3000000000", graphTickLabel(3e9, 5e8))
        assertEquals("3" + "0".repeat(38), graphTickLabel(3e38, 1e38))
        assertEquals("-4" + "0".repeat(38), graphTickLabel(-4e38, 1e38))
    }

    @Test
    fun aTickOfNoNumberHasNoLabel() {
        assertEquals("", graphTickLabel(Double.NaN, 1.0))
        assertEquals("", graphTickLabel(Double.POSITIVE_INFINITY, 1.0))
        assertEquals("", graphTickLabel(Double.NEGATIVE_INFINITY, 0.5))
    }

    @Test
    fun aLabelOfNoStepIsStillWritten() {
        assertEquals("1", graphTickLabel(1.0, Double.NaN))
        assertEquals("1", graphTickLabel(1.0, 0.0))
        assertEquals("1", graphTickLabel(1.0, -1.0))
        assertEquals("0", graphTickLabel(0.0, 0.0))
    }

    @Test
    fun aLabelOfAStepTooSmallForItsTickIsStillWritten() {
        // Counted in its 300th decimal, 1e300 would be more than a Double holds
        assertEquals("1" + "0".repeat(300), graphTickLabel(1e300, 1e-300))
        assertEquals("179769313486232" + "0".repeat(294), graphTickLabel(Double.MAX_VALUE, 1.0))
    }

    @Test
    fun anAxisOfLabelsHasATickAtEachPoint() {
        assertEquals(GraphAxis(start = 0.0, end = 2.0, ticks = listOf(0.0, 1.0, 2.0), step = 1.0), graphLabelAxis(3))
        assertEquals(GraphAxis(start = 0.0, end = 1.0, ticks = listOf(0.0, 1.0), step = 1.0), graphLabelAxis(2))
    }

    @Test
    fun anAxisOfOneLabelHasTheMarginOfOnePoint() {
        val axis = graphLabelAxis(1)

        assertEquals(listOf(0.0), axis.ticks)
        assertEquals(graphAxis(listOf(0.0)).start, axis.start)
        assertEquals(graphAxis(listOf(0.0)).end, axis.end)
        assertTrue(graphLabelAxis(0).let { it.ticks.isEmpty() && it.start < it.end })
    }

    @Test
    fun theLabelsGetTheRoomTheyNeedBesideThePlot() {
        assertEquals(300f to 100f, graphLabelRoom(width = 1000f, left = 300f, right = 100f))
        assertEquals(400f to 100f, graphLabelRoom(width = 1000f, left = 400f, right = 100f))
    }

    @Test
    fun theLabelsOfHugeNumbersLeaveThePlotHalfTheWidth() {
        assertEquals(150f to 50f, graphLabelRoom(width = 400f, left = 600f, right = 200f))
        // Wider than the whole graph, they would leave the plot a width below zero
        val (left, right) = graphLabelRoom(width = 1080f, left = 2000f, right = 1000f)
        assertEquals(540f, left + right, 0.01f)
        assertEquals(2f, left / right, 0.01f)
    }

    @Test
    fun labelsTooWideForTheirTicksAreWrittenEveryOtherTickOrLess() {
        assertEquals(1, graphLabelEvery(tickGap = 90f, labelWidth = 80f))
        assertEquals(1, graphLabelEvery(tickGap = 80f, labelWidth = 80f))
        assertEquals(2, graphLabelEvery(tickGap = 79f, labelWidth = 80f))
        assertEquals(3, graphLabelEvery(tickGap = 30f, labelWidth = 80f))
        // Ticks with no space between them: the first one alone has a label
        assertEquals(Int.MAX_VALUE, graphLabelEvery(tickGap = 0f, labelWidth = 80f))
    }

    // The owner saw the first bar over the y axis and its labels in a narrow pane, and the last one
    // cut at the right edge
    @Test
    fun theXAxisOfBarsHasHalfAStepOfRoomOnEachSide() {
        val axis = graphLabelAxis(3).withRoomForBars()
        assertEquals(-0.5, axis.start)
        assertEquals(2.5, axis.end)
        assertEquals(listOf(0.0, 1.0, 2.0), axis.ticks)
        // A group of bars takes less than a step: the first starts after the axis, the last ends before it
        assertTrue(axis.ticks.first() - BAR_GROUP_WIDTH / 2 > axis.start)
        assertTrue(axis.ticks.last() + BAR_GROUP_WIDTH / 2 < axis.end)
    }

    // height=200 has room for about six labels, the default 300 keeps its ten
    @Test
    fun aShortGraphHasFewerTicks() {
        val values = listOf(0.0, 97.0)
        val tall = graphAxis(values, graphTicksFor(300f)).ticks.size
        val short = graphAxis(values, graphTicksFor(200f)).ticks.size
        assertEquals(graphAxis(values).ticks.size, tall)
        assertTrue(short < tall && short <= 7, "$short ticks against $tall")
    }
}
