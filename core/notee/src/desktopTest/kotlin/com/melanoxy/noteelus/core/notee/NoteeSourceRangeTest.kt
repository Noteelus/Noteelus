package com.melanoxy.noteelus.core.notee

import androidx.compose.ui.text.TextRange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class NoteeSourceRangeTest {

    @Test
    fun mapsPlainParagraphSelectionAndCollapsedCaret() {
        val note = "First paragraph\n\nSecond paragraph here"
        val blockStart = note.indexOf("Second")
        val block = "Second paragraph here"

        val sel = noteeSourceRangeOf(blockStart, block, kind = null, shown = TextRange(7, 16))
        assertNotNull(sel)
        assertEquals("paragraph", note.substring(sel.min, sel.max))

        val caret = noteeSourceRangeOf(blockStart, block, kind = null, shown = TextRange(7))
        assertEquals(TextRange(blockStart + 7), caret)

        val caretEnd = noteeSourceRangeOf(blockStart, block, kind = null, shown = TextRange(block.length))
        assertEquals(TextRange(blockStart + block.length), caretEnd)
    }

    @Test
    fun preservesInlineMarksWhenSelectionIsStrictlyInsideStyle() {
        val block = "Hello **bold** world"
        // Shown text: "Hello bold world" -> "bold" is 6..10
        val sel = noteeSourceRangeOf(start = 10, block = block, kind = null, shown = TextRange(6, 10))
        assertNotNull(sel)
        assertEquals(TextRange(18, 22), sel)
        assertEquals("bold", block.substring(sel.min - 10, sel.max - 10))
    }

    @Test
    fun expandsBoundaryMarksWhenSelectionCrossesStyleEdge() {
        val block = "Hello **bold** world"
        // Shown: "Hello bold" -> 0..10
        val leftCross = noteeSourceRangeOf(start = 0, block = block, kind = null, shown = TextRange(0, 10))
        assertNotNull(leftCross)
        assertEquals("Hello **bold**", block.substring(leftCross.min, leftCross.max))

        // Shown: "bold world" -> 6..16
        val rightCross = noteeSourceRangeOf(start = 0, block = block, kind = null, shown = TextRange(6, 16))
        assertNotNull(rightCross)
        assertEquals("**bold** world", block.substring(rightCross.min, rightCross.max))
    }

    @Test
    fun balancesNestedStylesAcrossBoundary() {
        val block = "Hi **~~bold~~** end"
        // Shown: "Hi bold end" -> "Hi bold" is 0..7
        val sel = noteeSourceRangeOf(start = 0, block = block, kind = null, shown = TextRange(0, 7))
        assertNotNull(sel)
        assertEquals("Hi **~~bold~~**", block.substring(sel.min, sel.max))

        val colored = "Hi :red[**bold**] end"
        val coloredSel = noteeSourceRangeOf(start = 0, block = colored, kind = null, shown = TextRange(0, 7))
        assertNotNull(coloredSel)
        assertEquals("Hi :red[**bold**]", colored.substring(coloredSel.min, coloredSel.max))
    }

    @Test
    fun mapsHeadingQuoteListItemAndCodeBlockSelections() {
        val heading = "## Chapter Two"
        val headingSel = noteeSourceRangeOf(start = 5, block = heading, kind = NoteePaneText.Title, shown = TextRange(8, 11))
        assertNotNull(headingSel)
        assertEquals("Two", heading.substring(headingSel.min - 5, headingSel.max - 5))

        val quote = "> Line one\n> Line two"
        val quoteSel = noteeSourceRangeOf(start = 0, block = quote, kind = NoteePaneText.Quote, shown = TextRange(5, 13))
        assertNotNull(quoteSel)
        assertEquals("one\n> Line", quote.substring(quoteSel.min, quoteSel.max))

        val list = "- First item\n- Second item"
        val listSel = noteeSourceRangeOf(start = 0, block = list, kind = NoteePaneText.ListItem(1), shown = TextRange(0, 6))
        assertNotNull(listSel)
        assertEquals("Second", list.substring(listSel.min, listSel.max))

        val code = "```\nval x = 1\n```"
        val codeSel = noteeSourceRangeOf(start = 0, block = code, kind = NoteePaneText.Code, shown = TextRange(4, 9))
        assertNotNull(codeSel)
        assertEquals("x = 1", code.substring(codeSel.min, codeSel.max))
    }

    @Test
    fun handlesEmptyBlockGracefully() {
        val range = noteeSourceRangeOf(start = 12, block = "", kind = null, shown = TextRange(0))
        assertEquals(TextRange(12), range)
    }
}
