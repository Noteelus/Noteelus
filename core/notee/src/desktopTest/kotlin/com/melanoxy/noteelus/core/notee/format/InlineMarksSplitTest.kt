package com.melanoxy.noteelus.core.notee.format

import androidx.compose.ui.text.TextRange
import kotlin.test.Test
import kotlin.test.assertEquals

// A toggle is a toggle: a mark asked on a part of a span of that mark takes the mark out of that
// part, the spaces between outside the marks, and no toggle writes a mark inside a mark of its kind.
// Where that cannot be written so that the line shows the same, nothing is written
class InlineMarksSplitTest {

    // A mark of the toolbar: what opens a span of it, what closes it, and its button
    private class Mark(val name: String, val open: String, val close: String, val press: (TextAndSelection) -> TextAndSelection)

    private val marks = listOf(
        Mark("bold", "**", "**", TextAndSelection::toggleBold),
        Mark("italic", "*", "*", TextAndSelection::toggleItalic),
        Mark("strike", "~~", "~~", TextAndSelection::toggleStrikethrough),
        Mark("underline", ":u[", "]", TextAndSelection::toggleUnderline),
        Mark("highlight", ":hl[", "]", TextAndSelection::toggleHighlight),
        Mark("red", ":red[", "]", { it.toggleTextColor(TextColor.Red) }),
    )

    // '‸' is a caret, '«' and '»' a selection
    private fun parse(marked: String): TextAndSelection {
        val caret = marked.indexOf('‸')
        if (caret >= 0) return TextAndSelection(marked.removeRange(caret, caret + 1), TextRange(caret))
        val open = marked.indexOf('«')
        val close = marked.indexOf('»')
        return TextAndSelection(marked.removeRange(close, close + 1).removeRange(open, open + 1), TextRange(open, close - 1))
    }

    private fun format(target: TextAndSelection): String {
        val text = target.text
        val selection = target.selection
        return if (selection.collapsed) text.substring(0, selection.start) + "‸" + text.substring(selection.start)
        else text.substring(0, selection.min) + "«" + text.substring(selection.min, selection.max) + "»" + text.substring(selection.max)
    }

    // Each mark gives what the template gives once {o} and {c} are its opening and closing marks
    private fun assertEachMark(before: String, after: String) {
        for (mark in marks) {
            val input = before.replace("{o}", mark.open).replace("{c}", mark.close)
            val expected = after.replace("{o}", mark.open).replace("{c}", mark.close)
            assertEquals(expected, format(mark.press(parse(input))), "${mark.name} on $input")
        }
    }

    @Test
    fun aWordInTheMiddleOfASpanLeavesIt() {
        assertEachMark("{o}Été «café» noël{c}", "{o}Été{c} «café» {o}noël{c}")
        assertEachMark("{o}a «b c» d{c}", "{o}a{c} «b c» {o}d{c}")
        // A word part selected is the whole word, accents and all
        assertEachMark("{o}Été ca«f»é noël{c}", "{o}Été{c} «café» {o}noël{c}")
    }

    @Test
    fun aCaretInAWordOfASpanTakesTheWordOut() {
        assertEachMark("{o}Été ca‸fé noël{c}", "{o}Été{c} ca‸fé {o}noël{c}")
        assertEachMark("{o}Été café‸ noël{c}", "{o}Été{c} café‸ {o}noël{c}")
        assertEachMark("{o}Été ‸café noël{c}", "{o}Été{c} ‸café {o}noël{c}")
    }

    @Test
    fun aWordAtTheStartOrTheEndOfASpanLeavesIt() {
        assertEachMark("{o}«Été» café{c}", "«Été» {o}café{c}")
        assertEachMark("x {o}Été «café»{c} y", "x {o}Été{c} «café» y")
        assertEachMark("{o}é‸té café{c}", "é‸té {o}café{c}")
    }

    @Test
    fun emojiStayWhereTheyAre() {
        assertEachMark("{o}😀 a «b» c 😀{c}", "{o}😀 a{c} «b» {o}c 😀{c}")
        assertEachMark("{o}a «😀» b{c}", "{o}a{c} «😀» {o}b{c}")
        assertEachMark("{o}a «😀b» c{c}", "{o}a{c} «😀b» {o}c{c}")
    }

    @Test
    fun aSelectionTouchingSpacesLeavesThemOutsideTheMarks() {
        assertEachMark("{o}Été« café »noël{c}", "{o}Été{c} «café» {o}noël{c}")
        assertEachMark("{o}Été «café »noël{c}", "{o}Été{c} «café» {o}noël{c}")
        assertEachMark("{o}a  «b»  c{c}", "{o}a{c}  «b»  {o}c{c}")
    }

    // A directive may hold spaces at its ends, which Notee reads: a side with nothing but spaces keeps no mark
    @Test
    fun aSideWithNothingButSpacesKeepsNoMark() {
        assertEquals(" «Été» :u[café]", format(parse(":u[ «Été» café]").toggleUnderline()))
        assertEquals(":red[Été] «café» ", format(parse(":red[Été «café» ]").toggleTextColor(TextColor.Red)))
        assertEquals("  «b»  ", format(parse(":hl[  «b»  ]").toggleHighlight()))
    }

    @Test
    fun theWholeSpanSelectedLosesItsMarksAsBefore() {
        assertEachMark("x {o}«Été café»{c} y", "x «Été café» y")
        assertEachMark("x «{o}Été café{c}» y", "x «Été café» y")
        assertEachMark("x {o}ca‸fé{c} y", "x ca‸fé y")
        // From the space before the word, as the pane takes a selection of « rouge» (the editor wrote
        // :red[:red[rouge]] there)
        assertEachMark("x« {o}rouge»{c}", "x «rouge»")
    }

    @Test
    fun aMarkOfAnotherKindAroundThePartGoesWithIt() {
        assertEquals("**a** *«b»* **c**", format(parse("**a *«b»* c**").toggleBold()))
        assertEquals("*a* **b‸** *c*", format(parse("*a **b‸** c*").toggleItalic()))
        assertEquals(":u[a] :red[«b»] :u[c]", format(parse(":u[a :red[«b»] c]").toggleUnderline()))
        assertEquals("~~a~~ [«b»](https://x.y) ~~c~~", format(parse("~~a [«b»](https://x.y) c~~").toggleStrikethrough()))
        // A directive's attributes stay with its last part
        assertEquals(":red[a]{k=v} «b»", format(parse(":red[a «b»]{k=v}").toggleTextColor(TextColor.Red)))
    }

    @Test
    fun anotherColourInsideAColourStays() {
        val blue = { t: TextAndSelection -> t.toggleTextColor(TextColor.Blue) }
        val red = { t: TextAndSelection -> t.toggleTextColor(TextColor.Red) }
        assertEquals(":red[a :blue[«b»] c]", format(blue(parse(":red[a «b» c]"))))
        // The colour of the span asked on a word of another colour inside it: the other colour goes
        assertEquals(":red[a «b» c]", format(red(parse(":red[a :blue[«b»] c]"))))
        assertEquals(":red[a «b» c]", format(red(parse(":red[a «:blue[b]» c]"))))
        assertEquals(":red[a b‸ c]", format(red(parse(":red[a :blue[b‸] c]"))))
        // Then once more: the colour leaves the word
        assertEquals(":red[a] «b» :red[c]", format(red(parse(":red[a «b» c]"))))
    }

    // Where the split would cut another mark, a link or a value, or a mark could not open or close as
    // Notee reads it, or several lines: nothing is written, never a mark inside the same mark
    @Test
    fun whatCannotBeSplitIsNotWritten() {
        val unchanged = listOf(
            "***a «b» c***" to TextAndSelection::toggleBold,
            "**a *b «c»* d**" to TextAndSelection::toggleBold,
            "**a [b «c»](https://x.y) d**" to TextAndSelection::toggleBold,
            "**ab-«cd»**" to TextAndSelection::toggleBold,
            "~~«ab»-cd~~" to TextAndSelection::toggleStrikethrough,
            "**a **b «c»** d**" to TextAndSelection::toggleBold,
            "**a «b**\n**c» d**" to TextAndSelection::toggleBold,
            ":u[a «b]\n:u[c» d]" to TextAndSelection::toggleUnderline,
        )
        for ((marked, press) in unchanged) {
            val input = parse(marked)
            assertEquals(input, press(input), "on $marked")
        }
    }

    // A selection that holds spans of the mark: their marks go, and the mark goes once around it all
    @Test
    fun spansOfTheMarkInsideTheSelectionJoinIt() {
        assertEachMark("«Été {o}café{c} noël»", "{o}«Été café noël»{c}")
        assertEachMark("x «a {o}b{c} c {o}😀{c} d» y", "x {o}«a b c 😀 d»{c} y")
        assertEachMark("«a {o}b{c}»", "{o}«a b»{c}")
        // As the pane takes the selection « a b », inside the marks of b
        assertEachMark("«a {o}b»{c}", "{o}«a b»{c}")
        // Another colour is no span of red, and stays inside it
        assertEquals(":red[«a :blue[b] c»]", format(parse("«a :blue[b] c»").toggleTextColor(TextColor.Red)))
    }

    // A selection that runs over the edge of a span of the mark would get a mark around a part of
    // the mark: nothing is written
    @Test
    fun aSelectionOverTheEdgeOfASpanOfTheMarkIsNotWritten() {
        for (marked in listOf("**a «b** c»", "«a **b» c**", "**a «b** c **d» e**")) {
            val input = parse(marked)
            assertEquals(input, input.toggleBold(), "on $marked")
        }
        val red = parse(":red[a «b] c»")
        assertEquals(red, red.toggleTextColor(TextColor.Red))
    }

    // Over several lines, the mark goes line by line: a selected line that holds a span of the mark,
    // runs over its edge or lies inside it would get the mark inside the same mark, and then nothing
    // is written on any line (main wrote **a **b** c**)
    @Test
    fun severalLinesWithASpanOfTheMarkAreNotWritten() {
        for (marked in listOf("«a **b** c\nd»", "«- un\n- deux **mots**»", "«x\r\n**a b» c**")) {
            val input = parse(marked)
            assertEquals(input, input.toggleBold(), "on $marked")
        }
        // Other marks are no matter
        assertEquals("«**a *b* c**\n**d**»", format(parse("«a *b* c\nd»").toggleBold()))
    }

    @Test
    fun marksThatChangeNothingShownAreNotWritten() {
        // A word of the attributes of a directive, which are not shown
        val hidden = parse(":red[a]{k=v‸}")
        assertEquals(hidden, hidden.toggleBold())
        assertEquals(hidden, hidden.toggleUnderline())
    }

    @Test
    fun aToggleThatOnlyTakesMarksOutIsWritten() {
        // The inner bold of a bold inside a bold goes, though the text looks the same
        assertEquals("**a b‸ c**", format(parse("**a **b‸** c**").toggleBold()))
        assertEquals(":red[a «b» c]", format(parse(":red[a :red[«b»] c]").toggleTextColor(TextColor.Red)))
    }

    @Test
    fun theEmptyPairAtACaretByNoWordIsWritten() {
        assertEquals("a **‸** b", format(parse("a ‸ b").toggleBold()))
        // Even where it shows nothing, inside the attributes of a directive
        assertEquals(":red[a]{k=**‸**}", format(parse(":red[a]{k=‸}").toggleBold()))
        assertEquals(":red[a]{k=:u[‸]}", format(parse(":red[a]{k=‸}").toggleUnderline()))
    }

    @Test
    fun aSecondPressMarksThePartAgain() {
        assertEachMark("{o}Été{c} «café» {o}noël{c}", "{o}Été{c} {o}«café»{c} {o}noël{c}")
    }

    @Test
    fun theOtherLinesStayAsTheyWere() {
        assertEquals("x **a**\r\n**b** «c» **d**\ny", format(parse("x **a**\r\n**b «c» d**\ny").toggleBold()))
    }
}
