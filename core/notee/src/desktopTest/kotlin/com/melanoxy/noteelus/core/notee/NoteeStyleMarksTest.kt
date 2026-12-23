package com.melanoxy.noteelus.core.notee

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// Where the reader says the marks of bold, italic, strike, underline, colours and highlight are in
// the text as typed: what the Clear formatting button removes. A mark is found only where the
// rendered pane shows a style
class NoteeStyleMarksTest {

    // Each mark as its offset and what it covers, as 0:**
    private fun marksOf(text: String) = findNoteeStyleMarks(text).map { "${it.start}:${text.substring(it.start, it.end)}" }

    private fun assertNoMarks(vararg texts: String) {
        texts.forEach { assertEquals(emptyList(), marksOf(it), "In '$it'") }
    }

    @Test
    fun eachStyleHasAMarkThatOpensItAndOneThatClosesIt() {
        assertEquals(listOf("0:**", "3:**", "6:*", "8:*", "10:~~", "13:~~"), marksOf("**b** *i* ~~s~~"))
        assertEquals(
            listOf("0::green[", "8:]", "10::blue[", "17:]", "19::hl[", "24:]", "26::u[", "30:]"),
            marksOf(":green[x] :blue[y] :hl[z] :u[w]")
        )
        assertEquals(listOf("0::RED[", "6:]"), marksOf(":RED[x]"))
    }

    @Test
    fun marksInsideMarksAreEachFound() {
        assertEquals(listOf("0:**", "2:*", "4:*", "5:**"), marksOf("***x***"))
        assertEquals(listOf("0:*", "3:**", "6:**", "8:*"), marksOf("*a **b*** c"))
        assertEquals(listOf("0::red[", "5:**", "8:**", "10:]"), marksOf(":red[**x**]"))
        assertEquals(listOf("0:**", "2::red[", "8:]", "9:**"), marksOf("**:red[x]**"))
    }

    // The attributes after the ] are hidden with the directive: they go with its last mark
    @Test
    fun theLastMarkOfADirectiveHoldsItsAttributes() {
        assertEquals(listOf("0::red[", "6:]{.big}"), marksOf(":red[x]{.big} y"))
        assertEquals(listOf("0::red[", "6:]"), marksOf(":red[x]{a, b} c"))
    }

    @Test
    fun aLinkAndADirectiveNotee1DoesNotKnowHaveNoMarksButWhatTheyHoldHas() {
        assertEquals(listOf("1:**", "4:**"), marksOf("[**x**](https://a.b)"))
        assertEquals(listOf("5:**", "8:**"), marksOf(":foo[**x**]"))
    }

    @Test
    fun whatShowsAsTypedHasNoMarks() {
        assertNoMarks(
            "2*3*4", "Fraises (*) et cerises (*)", "a * b * c", "name_of_variable", "****x****", "~x~", "~~~x~~~",
            "`**x**`", "\\*x\\*", "\\**x**", "\\:red[x]", "**x", ":red[x", "Note:red[x]",
            "[x](https://a.b)", "https://a.b/*c*", "a -> b", ":foo[x]"
        )
    }

    @Test
    fun aDirectiveDeeperThanEightLabelsIsText() {
        val text = ":red[".repeat(9) + "x" + "]".repeat(9)

        val marks = findNoteeStyleMarks(text)

        assertEquals(16, marks.size)
        assertEquals((0 until 8).map { it * 5 }, marks.take(8).map { it.start })
        assertEquals(":red[x]", text.substring(marks[7].end, marks[8].start))
    }

    @Test
    fun theOffsetsCountEveryLineAndItsBreak() {
        assertEquals(listOf("0:**", "3:**", "6:*", "8:*", "11:~~", "14:~~"), marksOf("**a**\n*b*\r\n~~c~~"))
    }

    // Two marks for each style the pane shows, in the order of the text, each on one line
    @Test
    fun anyTextHasTwoMarksForEachStyleInTheOrderOfTheText() {
        val pieces = listOf(
            "*", "**", "***", "~~", "`", " ", "a", "1", "(", ")", "\n", "\r\n", ":red[", ":hl[", ":foo[", "{", "}", "\"", "[", "]",
            "\\", "(https://x.org)", "https://y.org", "{.b}"
        )
        val random = Random(2)

        repeat(5_000) {
            val text = List(random.nextInt(16)) { pieces.random(random) }.joinToString("")
            val marks = findNoteeStyleMarks(text)
            val styles = parseNoteeInline(text).spans.count {
                it !is NoteeSpan.Code && it !is NoteeSpan.Link && it !is NoteeSpan.UnknownDirective
            }

            assertEquals(2 * styles, marks.size, "Marks of '$text': $marks")
            marks.zipWithNext().forEach { (mark, next) -> assertTrue(mark.end <= next.start, "$mark then $next in '$text'") }
            marks.forEach { mark ->
                assertTrue(mark.start in 0 until mark.end && mark.end <= text.length, "$mark in '$text'")
                assertFalse(text.substring(mark.start, mark.end).any { it == '\n' || it == '\r' }, "$mark over a line break in '$text'")
            }
        }
    }

}
