package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToInt

// One axis of a graph: where its grid starts and ends, and the values that get a line and a label
internal data class GraphAxis(
    val start: Double,
    val end: Double,
    val ticks: List<Double>,
)

// The axis is worked out in Double: the range of two numbers can be too big for a Float, and a step
// too small to move one
internal fun graphAxis(values: List<Double>): GraphAxis {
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
    val step = niceNumber(range / (MAX_TICKS - 1), true)
    val gridStart = floor(min / step) * step
    val gridEnd = ceil(max / step) * step

    return GraphAxis(start = gridStart, end = gridEnd, ticks = graphTicks(gridStart, gridEnd, step))
}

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

// One decimal, as 12.5. Adding 0.0 turns -0.0 into 0.0
internal fun graphTickLabel(tick: Double): String = "${round(tick * 10) / 10 + 0.0}"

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
private const val MAX_TICK_COUNT = 2 * MAX_TICKS
