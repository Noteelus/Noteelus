package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

// One axis of a graph: where its grid starts and ends, and the values that get a line and a label
internal data class GraphAxis(
    val start: Double,
    val end: Double,
    val ticks: List<Double>,
)

internal fun graphAxis(min: Float, max: Float): GraphAxis {
    val (gridStart, gridEnd, gridStep) = calculateNiceScale(min, max)

    val ticks = mutableListOf<Double>()
    var tick = gridStart
    while (tick <= gridEnd) {
        ticks += tick.toDouble()
        tick += gridStep
    }

    return GraphAxis(start = gridStart.toDouble(), end = gridEnd.toDouble(), ticks = ticks)
}

internal fun graphTickLabel(tick: Double): String = "${(tick.toFloat() * 10).roundToInt() / 10f}"

private fun calculateNiceScale(min: Float, max: Float): Triple<Float, Float, Float> {
    val range = niceNumber(max - min, false)
    val step = niceNumber(range / (MAX_TICKS - 1), true)
    val gridStart = floor(min / step) * step
    val gridEnd = ceil(max / step) * step
    return Triple(gridStart, gridEnd, step)
}

private fun niceNumber(range: Float, round: Boolean): Float {
    val exponent = floor(log10(range)).toInt()
    val fraction = range / (10.0f.pow(exponent))
    val niceFraction = if (round) {
        when {
            fraction < 1.5f -> 1f
            fraction < 3f -> 2f
            fraction < 7f -> 5f
            else -> 10f
        }
    } else {
        when {
            fraction <= 1f -> 1f
            fraction <= 2f -> 2f
            fraction <= 5f -> 5f
            else -> 10f
        }
    }
    return niceFraction * 10.0f.pow(exponent)
}

private const val MAX_TICKS = 10
