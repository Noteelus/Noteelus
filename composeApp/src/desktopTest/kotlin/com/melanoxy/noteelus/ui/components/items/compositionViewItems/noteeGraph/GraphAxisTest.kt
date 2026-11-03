package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph

import kotlin.concurrent.thread
import kotlin.math.nextUp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// The axes are found while the graph is drawn, on the main thread. Whatever the numbers of a note,
// an axis must come back at once, with a few finite ticks going up
class GraphAxisTest {

    // A loop that never ends must fail the test, not hang it: the work runs on a thread of its own
    private fun <T> withinASecond(what: String, block: () -> T): T {
        var result: Result<T>? = null
        val worker = thread(isDaemon = true) { result = runCatching(block) }
        worker.join(1_000)
        assertFalse(worker.isAlive, "Still computing $what after a second")
        return result!!.getOrThrow()
    }

    private fun assertSensibleAxis(vararg values: Float): GraphAxis {
        val axis = withinASecond("the axis of ${values.toList()}") { graphAxis(values.toList()) }
        val ticks = axis.ticks
        val margin = (axis.end - axis.start) * 1e-9

        assertTrue(axis.start.isFinite() && axis.end.isFinite() && axis.start < axis.end, "$axis")
        assertTrue(ticks.size in 2..20, "A few ticks: $axis")
        assertTrue(ticks.all { it.isFinite() && it >= axis.start - margin && it <= axis.end + margin }, "$axis")
        assertTrue(ticks.zipWithNext().all { (lower, upper) -> lower < upper }, "Ticks go up: $axis")
        values.filter { it.isFinite() }.forEach { value ->
            assertTrue(value >= axis.start - margin && value <= axis.end + margin, "$value is on $axis")
        }
        return axis
    }

    @Test
    fun aPlainRangeKeepsItsTicks() {
        val axis = assertSensibleAxis(0f, 4f, 10f)

        assertEquals((0..10).map { it.toDouble() }, axis.ticks)
    }

    @Test
    fun dayNumbersGetAnAxis() {
        assertSensibleAxis(20240101f, 20240102f, 20240103f)
    }

    @Test
    fun negativeNumbersGetAnAxis() {
        assertSensibleAxis(-50f, -10f, -30f)
    }

    @Test
    fun aFlatSeriesGetsARangeAroundItsValue() {
        assertSensibleAxis(5f, 5f, 5f)
        assertSensibleAxis(0f, 0f)
        assertSensibleAxis(-3f, -3f)
    }

    @Test
    fun aSinglePointGetsARangeAroundItsValue() {
        assertSensibleAxis(42f)
        assertSensibleAxis(20240101f)
        assertSensibleAxis(Float.MAX_VALUE)
    }

    @Test
    fun noNumberAtAllStillGivesAnAxis() {
        assertSensibleAxis()
        assertSensibleAxis(Float.NaN)
        assertSensibleAxis(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)
    }

    @Test
    fun whatIsNotANumberIsLeftOut() {
        val axis = assertSensibleAxis(Float.NaN, 1f, 2f)
        assertSensibleAxis(1f, Float.POSITIVE_INFINITY, 3f)
        assertSensibleAxis(Float.NEGATIVE_INFINITY, -2f, Float.POSITIVE_INFINITY)

        assertTrue(axis.end - axis.start <= 2.0, "The axis is the one of 1 to 2: $axis")
    }

    @Test
    fun theWidestRangeOfFloatsGetsAnAxis() {
        assertSensibleAxis(-Float.MAX_VALUE, Float.MAX_VALUE)
        assertSensibleAxis(0f, Float.MAX_VALUE)
        assertSensibleAxis(-1e30f, 1e-30f)
    }

    @Test
    fun theSmallestRangeOfFloatsGetsAnAxis() {
        assertSensibleAxis(1f, 1f.nextUp())
        assertSensibleAxis(0f, Float.MIN_VALUE)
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
            listOf(1f to 2f, 4f to 1f),
            graphPoints(listOf(1f, Float.NaN, 3f, 4f), listOf(2f, 4f, Float.POSITIVE_INFINITY, 1f))
        )
    }

    @Test
    fun aLabelShowsOneDecimal() {
        assertEquals("2.0", graphTickLabel(2.0))
        assertEquals("0.3", graphTickLabel(0.1 + 0.2))
        assertEquals("0.0", graphTickLabel(-0.04))
        assertEquals("-12.5", graphTickLabel(-12.5))
        assertEquals("2.0240102E7", graphTickLabel(20240102.0))
        assertEquals("1.0E9", graphTickLabel(1e9))
    }
}
