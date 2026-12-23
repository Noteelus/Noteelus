package com.melanoxy.noteelus.core.notee

import kotlin.math.abs
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals

// How the rendered pane reads the lines of a graph-pie fence, and the labels of a graph-bar fence (M5)
class NoteeGraphPieFenceTest {

    // What the fence reads, in a few words: each y: line as y1(v,v…), or y1 - when it is not drawn,
    // then the labels as x«a|b», then each chip as its kind and what it names
    private fun graphOf(kind: String, body: String): String {
        val graph = readNoteeGraph(body, kind)
        val series = graph.series.mapIndexed { index, numbers -> "y${index + 1}" + (numbers?.joinToString(",", "(", ")") { it.shown() } ?: " -") }
        val labels = listOfNotNull(graph.xLabels?.joinToString("|", "x«", "»"))
        val chips = graph.chips.map { chip -> chip.kind.name + if (chip.args.isEmpty()) "" else chip.args.toString() }
        return (series + labels + chips).joinToString(" ")
    }

    private fun Double.shown() = if (this == floor(this) && abs(this) < 1e15) toLong().toString() else toString()

    private fun assertPie(body: String, expected: String) = assertEquals(expected, graphOf("pie", body), "In '$body'")

    private fun assertBar(body: String, expected: String) = assertEquals(expected, graphOf("bar", body), "In '$body'")

    @Test
    fun aPieIsAGraphKind() {
        assertEquals("pie", noteeGraphKindOf("graph-pie"))
    }

    @Test
    fun aPieNeedsNoXLine() {
        assertPie("y: [1, 2]", "y1(1,2)")
    }

    @Test
    fun theXItemsLabelTheSlices() {
        assertPie("x: [\"a\", \"b\"]\ny: [1, 2]", "y1(1,2) x«a|b»")
    }

    @Test
    fun numbersLabelSlicesAsTheyShowWithADecimalComma() {
        assertPie("x: [2.5, 3]\ny: [1, 2]", "y1(1,2) x«2,50|3»")
    }

    @Test
    fun aPieWithNoYLineSaysSoButNotForX() {
        assertPie("", "NoYLine")
        assertPie("x: [\"a\"]", "x«a» NoYLine")
    }

    @Test
    fun theLengthsOfXAndYMustMatchWhenThereIsAnXLine() {
        assertPie("x: [\"a\", \"b\", \"c\"]\ny: [1, 2]", "y1(1,2) x«a|b|c» DifferentLengths[3, 2]")
    }

    @Test
    fun aNegativeSliceIsNamedAndTheOthersStillCount() {
        assertPie("y: [3, -1.5, 1]", "y1(3,-1.5,1) NegativeSlice[-1.5]")
    }

    @Test
    fun aTotalOfZeroHasNoSliceToDraw() {
        assertPie("y: [0, 0]", "y1(0,0) NoSlice")
        assertPie("y: []", "y1() NoSlice")
        assertPie("y: [-2, 0]", "y1(-2,0) NegativeSlice[-2] NoSlice")
    }

    @Test
    fun aTotalTooBigToAddHasNoSliceToDraw() {
        assertPie("y: [${"9".repeat(309)}]", "y1(Infinity) NoSlice")
    }

    @Test
    fun onlyTheFirstYLineIsCheckedForSlices() {
        assertPie("y: [1, 2]\ny: [-1, -2]", "y1(1,2) y2(-1,-2)")
    }

    @Test
    fun aBarGraphLabelsEveryBarEvenWithNumbers() {
        assertBar("x: [2.4, 3]\ny: [1, 2]", "y1(1,2) x«2,40|3»")
    }
}
