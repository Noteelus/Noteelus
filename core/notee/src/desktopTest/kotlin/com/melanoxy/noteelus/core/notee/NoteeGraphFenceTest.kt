package com.melanoxy.noteelus.core.notee

import kotlin.math.abs
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// How the rendered pane reads the lines of a ```graph fence in M1: an x: line and y: lines of
// literal lists
class NoteeGraphFenceTest {

    // What the graph draws, in a few words: each y: line as y1(x,y)(x,y)…, or y1 - when it is not
    // drawn, then the labels under the points as x«a|b», then each chip as its kind and what it names.
    // A y with no x is (?,y)
    private fun graphOf(body: String): String {
        val graph = readNoteeGraph(body)
        val series = graph.series.mapIndexed { index, numbers ->
            "y${index + 1}" + (numbers?.mapIndexed { rank, y -> "(${graph.xValues.getOrNull(rank)?.shown() ?: "?"},${y.shown()})" }?.joinToString("") ?: " -")
        }
        val labels = listOfNotNull(graph.xLabels?.joinToString("|", "x«", "»"))
        val chips = graph.chips.map { chip -> chip.kind.name + if (chip.args.isEmpty()) "" else chip.args.toString() }
        return (series + labels + chips).joinToString(" ")
    }

    private fun Double.shown() = if (this == floor(this) && abs(this) < 1e15) toLong().toString() else toString()

    private fun assertGraph(body: String, expected: String) {
        assertEquals(expected, graphOf(body), "In '$body'")
    }

    // ---- THE KIND AND THE TITLE ----

    @Test
    fun graphAloneAndGraphLineDrawLinesAndGraphBarDrawsBars() {
        assertEquals("line", noteeGraphKindOf("graph"))
        assertEquals("line", noteeGraphKindOf("graph-line"))
        assertEquals("bar", noteeGraphKindOf("graph-bar"))
    }

    @Test
    fun anotherFenceDrawsNoGraph() {
        listOf("graph-xy", "graphs", "graph-", "kotlin", "").forEach { assertNull(noteeGraphKindOf(it), it) }
    }

    @Test
    fun theSettingsThatEndTheFenceLineAreNoPartOfTheTitle() {
        assertEquals("Dépenses", noteeGraphTitleOf("Dépenses {height=200}"))
        assertEquals("Dépenses", noteeGraphTitleOf("Dépenses{height = 200 hidden}"))
        assertEquals("Dépenses", noteeGraphTitleOf("Dépenses {t=\"a } b\" u=“c” _2=«d»}"))
        assertEquals("Dépenses", noteeGraphTitleOf("Dépenses {#id .c é=}"))
        assertEquals("Dépenses", noteeGraphTitleOf("Dépenses {}"))
        assertEquals("", noteeGraphTitleOf("{height=200}"))
    }

    @Test
    fun bracesThatHoldNoSettingsArePartOfTheTitle() {
        listOf(
            "Dépenses {2026}", "Dépenses {nb-personnes=3}", "Dépenses {=3}", "Dépenses {a==3}", "Prix {€}",
            "Dépenses {t=\"a}", "Dépenses {a=b}c}", "Dépenses {a=`b`}", "Dépenses {h=200} fin", "Dépenses {a b}}", "Dépenses",
        ).forEach { assertEquals(it, noteeGraphTitleOf(it)) }
    }

    // ---- LISTS OF NUMBERS ----

    @Test
    fun eachYLineIsASeriesOverTheNumbersOfTheXLine() {
        assertGraph("x: [8, 12, 16]\ny: [10, 14, 12]", "y1(8,10)(12,14)(16,12)")
        assertGraph("x: [1, 2, 3]\ny: [10, 12, 11]\ny: [8, 9, -1.5]", "y1(1,10)(2,12)(3,11) y2(1,8)(2,9)(3,-1.5)")
        assertGraph("y: [10, 12]\nx: [1, 2]", "y1(1,10)(2,12)")
    }

    // As in day numbers: no digit is lost
    @Test
    fun aNumberKeepsEveryDigit() {
        assertGraph("x: [20240101, 20240105]\ny: [0.05, 3000000001]", "y1(20240101,0.05)(20240105,3000000001)")
        assertGraph("x: [007, -0]\ny: [1.250, 2]", "y1(7,1.25)(0,2)")
    }

    @Test
    fun xAndYAreReadInAnyCaseWithSpacesBeforeTheColon() {
        assertGraph("X: [1]\nY : [2]", "y1(1,2)")
        assertGraph("x\u00A0:[1]\ny\t:\u202F[ 2 ]\u00A0", "y1(1,2)")
        assertGraph("  x: [1]\n\ty: [2]", "y1(1,2)")
    }

    @Test
    fun blankLinesAndAnyLineEndAreRead() {
        assertGraph("\nx: [1, 2]\r\n\r\n \ny: [3, 4]\r\n", "y1(1,3)(2,4)")
        assertGraph("x: [1]\ry: [2]\r", "y1(1,2)")
    }

    @Test
    fun anEmptyListHasNoPoint() {
        assertGraph("x: []\ny: [ ]", "y1")
    }

    // ---- LISTS OF STRINGS ----

    @Test
    fun anXLineOfStringsPutsThePointsAtEqualStepsWithTheirLabels() {
        assertGraph("x: [\"lun\", “mar”, «mer»]\ny: [3, 5, 4]", "y1(0,3)(1,5)(2,4) x«lun|mar|mer»")
        assertGraph("x: [\"Pâtes\", \"Café\"]\ny: [2.4, 6.5]", "y1(0,2.4)(1,6.5) x«Pâtes|Café»")
    }

    // A number among the strings is written as typed, with a decimal comma
    @Test
    fun aNumberAmongStringsIsLabelledAsTyped() {
        assertGraph("x: [\"a\", 2.50, -1,\"b\"]\ny: [1, 2, 3, 4]", "y1(0,1)(1,2)(2,3)(3,4) x«a|2,50|-1|b»")
    }

    // ", “ and ” open and close the same strings, in any order. « » trims the spaces inside it
    @Test
    fun aStringIsWrittenAsBetweenItsQuotes() {
        assertGraph("x: [”a”, “b\", \"c“, « d », «e,f]»]\ny: [1, 2, 3, 4, 5]", "y1(0,1)(1,2)(2,3)(3,4)(4,5) x«a|b|c|d|e,f]»")
        assertGraph("x: [\"\"]\ny: [1]", "y1(0,1) x«»")
    }

    // A \ before a closing quote or a \ is an escape, any other \ is a \
    @Test
    fun aBackslashEscapesOnlyAClosingQuoteOrABackslash() {
        assertGraph(
            "x: [\"a\\\"b\", “c\\”d”, «e\\»f», \"C:\\Users\", \"g\\\\h\", «i\\\"j»]\ny: [1, 2, 3, 4, 5, 6]",
            "y1(0,1)(1,2)(2,3)(3,4)(4,5)(5,6) x«a\"b|c”d|e»f|C:\\Users|g\\h|i\\\"j»"
        )
    }

    // ---- CHIPS ----

    @Test
    fun aCommaBetweenTwoDigitsIsADecimalComma() {
        assertGraph("x: [8,12,16]\ny: [10, 14, 12]", "y1 - DecimalComma[8, 12]")
        assertGraph("x: [1, 2]\ny: [1,5, 2]", "y1 - DecimalComma[1, 5]")
        assertGraph("x: [1, 2]\ny: [3, -1,5]", "y1 - DecimalComma[1, 5]")
        assertGraph("x: [\"a\",5]\ny: [1, 2]", "y1(0,1)(1,2) x«a|5»")
        assertGraph("x: [1 ,2]\ny: [1, 2]", "y1(1,1)(2,2)")
    }

    @Test
    fun aListThatItsLineNeverClosesIsSaidSo() {
        listOf("[10, 14", "[", "[10,", "[10 ").forEach {
            assertGraph("x: [1, 2]\ny: $it", "y1 - UnclosedList")
        }
        // A string never closed is the chip of its formula: its quote is never closed
        assertGraph("x: [1, 2]\ny: [10, \"a]", "y1 - Formula")
    }

    @Test
    fun aStringInAYLineIsNoNumber() {
        assertGraph("x: [1, 2]\ny: [10, \"a\"]", "y1 - NotANumber[a]")
        assertGraph("x: [1, 2]\ny: [«b», “c”]\ny: [1, 2]", "y1 - y2(1,1)(2,2) NotANumber[b]")
    }

    // Formulas come with M4: until then a y: line holds a literal list or nothing
    @Test
    fun aFormulaThatGivesNoListIsSaidSo() {
        // Without the names of a note, courses names nothing; any formula that cannot be computed
        // shows its own chip
        listOf("courses.total", "\$courses.total", "", "[a, b]", "[1, 2] + 1", "[1 2]", "[1, 2,]", "[, 1]", "[3e9]", "[1.]", "[.5]", "[+1]", "[−1]", "1, 2").forEach {
            assertGraph("x: [1, 2]\ny: $it", "y1 - Formula")
        }
        listOf("3", "\"a\"", "true").forEach { assertGraph("x: [1, 2]\ny: $it", "y1 - ListExpected") }
        assertGraph("x: [1]\ny: [[1]]", "y1 - NotANumber[[…]]")
    }

    @Test
    fun listsOfDifferentLengthsArePairedByRankAndSaidSo() {
        assertGraph("x: [1, 2, 3]\ny: [10, 20]", "y1(1,10)(2,20) DifferentLengths[3, 2]")
        assertGraph("x: [1]\ny: [10, 20]\ny: [5]", "y1(1,10) y2(1,5) DifferentLengths[1, 2]")
    }

    @Test
    fun theFirstXLineIsTheOneDrawn() {
        assertGraph("x: [1, 2]\nx: [3, 4]\ny: [5, 6]", "y1(1,5)(2,6) SecondXLine")
        assertGraph("x: [1, 2]\nx: oops\ny: [5, 6]", "y1(1,5)(2,6) SecondXLine")
    }

    @Test
    fun anotherLineIsSaidToBeNoXOrYLine() {
        assertGraph("x: [1]\nz: 3\ny: [2]\n  # une note ", "y1(1,2) OtherLine[z: 3] OtherLine[# une note]")
        assertGraph("xy: [1]\nx [1]\ny: [2]", "y1 - OtherLine[xy: [1]] OtherLine[x [1]] NoXLine")
    }

    @Test
    fun aGraphWithoutAnXOrAYLineIsSaidSo() {
        assertGraph("", "NoXLine NoYLine")
        assertGraph("x: [1]", "NoYLine")
        assertGraph("y: [1]\ny: [2]", "y1 - y2 - NoXLine")
    }

    // Each line that cannot be drawn says why, in the order of the lines, then the lengths, then the
    // lines that are missing
    @Test
    fun eachLineGetsItsChip() {
        assertGraph("x: [8,12]\ny: [1, 2]\ny: [\"a\"]", "y1 - y2 - DecimalComma[8, 12] NotANumber[a]")
        assertGraph("y: [1, 2]\nz\nx: [1]", "y1(1,1) OtherLine[z] DifferentLengths[1, 2]")
        assertGraph("y: [\"a\"]\nz", "y1 - NotANumber[a] OtherLine[z] NoXLine")
    }
}
