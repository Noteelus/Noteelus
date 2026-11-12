package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToInt

// One axis of a graph: where its grid starts and ends, the values that get a line and a label, and
// the space between two of them
internal data class GraphAxis(
    val start: Double,
    val end: Double,
    val ticks: List<Double>,
    val step: Double,
)

// A short graph asks for fewer ticks, so that the labels of the y axis do not crowd.
// The axis is worked out in Double: the range of two numbers can be too big for a Float, and a step
// too small to move one
internal fun graphAxis(values: List<Double>, maxTicks: Int = MAX_TICKS): GraphAxis {
    val axisValues = values.filter { it.fitsAnAxis() }
    var min = axisValues.minOrNull() ?: 0.0
    var max = axisValues.maxOrNull() ?: 0.0

    // A flat series, a single point or no number at all has no range: it gets one around its value.
    // So do numbers too close to step between them, a millionth of a millionth of their size apart
    // or less than the smallest Float
    if (max - min <= maxOf(abs(min), abs(max)) * 1e-12 || max - min < Float.MIN_VALUE) {
        val margin = maxOf(abs(min) / 10, 1.0)
        min -= margin
        max += margin
    }

    val range = niceNumber(max - min, false)
    val step = niceNumber(range / (maxTicks.coerceAtLeast(3) - 1), true)
    val gridStart = floor(min / step) * step
    val gridEnd = ceil(max / step) * step
    val ticks = graphTicks(gridStart, gridEnd, step)

    // The step is the one of the ticks: graphTicks makes it wider when there would be too many
    return GraphAxis(start = gridStart, end = gridEnd, ticks = ticks, step = (gridEnd - gridStart) / (ticks.size - 1))
}

// The x axis of points that each have a label: a tick at each of them, at 0, 1, 2… A single point
// gets the margin graphAxis gives one
internal fun graphLabelAxis(count: Int): GraphAxis = GraphAxis(
    start = if (count < 2) -1.0 else 0.0,
    end = if (count < 2) 1.0 else count - 1.0,
    ticks = List(count) { it.toDouble() },
    step = 1.0,
)

// The x axis of bars: half a step more on each side. A group of bars is drawn around its tick, so
// without that room the first group stands over the y axis and its labels, and the last one goes
// out of the graph; it showed most in a narrow pane
internal fun GraphAxis.withRoomForBars(): GraphAxis = copy(start = start - step / 2, end = end + step / 2)

// The ticks are counted in whole steps rather than added up until the end: a step added to a large
// value can leave it as it is, and the loop would never end. Never more than MAX_TICK_COUNT of them
internal fun graphTicks(start: Double, end: Double, step: Double): List<Double> {
    val steps = (end - start) / step
    if (!steps.isFinite() || steps < 1) return listOf(start, end)

    val count = steps.roundToInt().coerceAtMost(MAX_TICK_COUNT - 1)
    val tickStep = (end - start) / count
    // Each tick is a multiple of the step, so that its label does not carry the error of a long sum
    val first = start / tickStep
    return List(count + 1) { (first + it) * tickStep }
}

// The points of a series that can be placed on the axes. One that is not a number, like NaN, would
// stop its whole line from being drawn
internal fun graphPoints(xValues: List<Double>, yValues: List<Double>): List<Pair<Double, Double>> =
    xValues.zip(yValues).filter { (x, y) -> x.fitsAnAxis() && y.fitsAnAxis() }

// NaN and infinity have no place on an axis, nor a number beyond the largest Float, as when the
// numbers were read as Floats: the range around it could be too big for a Double
private fun Double.fitsAnAxis() = abs(this) <= Float.MAX_VALUE

// A tick written out in full, never as 2.02401015E7, with the decimals of its step: 0.5 apart the
// ticks read 20240101.5, 0.05 apart 0.15 and 0.20, 1 apart 37
internal fun graphTickLabel(tick: Double, step: Double): String {
    // The ticks of -3 to -2.45 are 0.09999999999999994 apart: the margin keeps them to one decimal.
    // A step that is no step, as 0, or too small to count the tick in, gives no decimals
    val decimals = ceil(-log10(step) - 1e-6).toInt().coerceAtLeast(0)
        .takeIf { (tick * 10.0.pow(it)).isFinite() } ?: 0
    // The tick counted in its last decimal: 20240101.5 is 202401015 tenths
    val units = round(tick * 10.0.pow(decimals))
    if (!units.isFinite()) return ""

    // Past 15 digits a Double holds none worth showing, and a Long cannot hold them all: they are zeros
    val zeros = if (abs(units) < 1e15) 0 else floor(log10(abs(units))).toInt() - 14
    val digits = (round(abs(units) / 10.0.pow(zeros)).toLong().toString() + "0".repeat(zeros))
        .padStart(decimals + 1, '0')
    // The sign is the one of the rounded tick: -0.04 with one decimal is 0.0
    val sign = if (units < 0) "-" else ""
    return sign + digits.dropLast(decimals) + if (decimals > 0) "." + digits.takeLast(decimals) else ""
}

// Every how many ticks the x axis writes a label: each tick while the labels fit side by side, every
// other one or fewer when they would run into each other
internal fun graphLabelEvery(tickGap: Float, labelWidth: Float): Int =
    ceil(labelWidth / tickGap).toInt().coerceAtLeast(1)

// The room left and right of the plot, for the labels: the room they need, but never more than half
// the width of the graph in all. The labels of huge numbers would leave the plot no width, or one
// below zero that draws it backwards
internal fun graphLabelRoom(width: Float, left: Float, right: Float): Pair<Float, Float> {
    val share = minOf(1f, width / 2 / (left + right))
    return left * share to right * share
}

private fun niceNumber(range: Double, round: Boolean): Double {
    val exponent = floor(log10(range)).toInt()
    val fraction = range / (10.0.pow(exponent))
    val niceFraction = if (round) {
        when {
            fraction < 1.5 -> 1.0
            fraction < 3.0 -> 2.0
            fraction < 7.0 -> 5.0
            else -> 10.0
        }
    } else {
        when {
            fraction <= 1.0 -> 1.0
            fraction <= 2.0 -> 2.0
            fraction <= 5.0 -> 5.0
            else -> 10.0
        }
    }
    return niceFraction * 10.0.pow(exponent)
}

private const val MAX_TICKS = 10

// The ticks a graph of this height (in dp) has room for: a label and its air take about 30 dp, so the default 300 keeps its ten
internal fun graphTicksFor(heightDp: Float): Int = (heightDp / 30f).toInt().coerceIn(3, MAX_TICKS)
private const val MAX_TICK_COUNT = 2 * MAX_TICKS
