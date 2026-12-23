package com.melanoxy.noteelus.notee

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.core.notee.noteeEndBlankLines
import com.melanoxy.noteelus.core.notee.noteeEndTrimmed
import com.melanoxy.noteelus.core.notee.noteeLineEndCount
import com.melanoxy.noteelus.core.notee.noteeShownEmptyLines
import com.melanoxy.noteelus.core.notee.noteeShowsTheSame
import com.melanoxy.noteelus.data.repository.noteRepository.UndoHistory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// What the pane does with the empty lines its keys type under the last block of a note, where empty
// lines push nothing (4.2, docs/design/pane-enter.md): they show while the caret is on them, and once
// it has left them the note ends as it did before them, the steps of Annuler that only wrote them gone
class NoteeEndTypingTest {

    @Test
    fun theBlankLinesANoteEndsWith() {
        assertEquals("\n", noteeEndBlankLines("> a\n"))
        assertEquals("\n\n\n", noteeEndBlankLines("> a\n\n\n"))
        // A > alone is a line of the card, no blank line
        assertEquals("\n", noteeEndBlankLines("> a\n> \n"))
        // The spaces at the end of the last line are its own
        assertEquals("\n \n", noteeEndBlankLines("a  \n \n"))
        assertEquals("", noteeEndBlankLines("a"))
        assertEquals("\n\n", noteeEndBlankLines("\n\n"))
        assertEquals("\r\n\r\n", noteeEndBlankLines("a\r\n\r\n"))
        assertEquals(2, noteeLineEndCount("\r\n\r\n"))
        assertEquals(3, noteeLineEndCount("\n\r\n\n"))
    }

    @Test
    fun theNoteEndsAgainAsItEndedBefore() {
        assertEquals("> a\n", noteeEndTrimmed("> a\n\n\n\n", endedWith = "\n"))
        // What was typed stays, and so do the lines above it
        assertEquals("> a\n\n\nZ\n", noteeEndTrimmed("> a\n\n\nZ\n", endedWith = "\n"))
        assertEquals("> a\n\n\nZ", noteeEndTrimmed("> a\n\n\nZ", endedWith = "\n"))
        // The thirteen lines the editor left stay
        assertEquals("> a" + "\n".repeat(13), noteeEndTrimmed("> a" + "\n".repeat(16), endedWith = "\n".repeat(13)))
        assertEquals("> a\n", noteeEndTrimmed("> a\n", endedWith = "\n\n\n"))
        assertEquals("a\r\n", noteeEndTrimmed("a\r\n\r\n\r\n", endedWith = "\r\n"))
    }

    @Test
    fun twoNotesShowTheSameWhenOnlyTheirLastBlankLinesDiffer() {
        assertTrue(noteeShowsTheSame("> a\n", "> a\n\n\n"))
        assertTrue(noteeShowsTheSame("> a", "> a\n"))
        assertFalse(noteeShowsTheSame("> a\n> \n", "> a\n"))
        assertFalse(noteeShowsTheSame("> a\n\nZ\n", "> a\n\n\nZ\n"))
    }

    // Under the last block each line after the first shows, as between two blocks
    @Test
    fun theLinesTypedUnderTheLastBlockShowDownToTheCaret() {
        assertEquals(listOf(11, 12, 13), noteeShownEmptyLines(listOf(10, 11, 12, 13), isFirst = false, isLast = true, isInTheNote = true))
        assertEquals(listOf(11, 12, 13), noteeShownEmptyLines(listOf(10, 11, 12, 13), isFirst = false, isLast = true, isInTheNote = true, typedUntil = 12))
        assertEquals(listOf(11), noteeShownEmptyLines(listOf(10, 11), isFirst = false, isLast = true, isInTheNote = true, typedUntil = -1))
        assertEquals(emptyList(), noteeShownEmptyLines(listOf(0), isFirst = true, isLast = true, isInTheNote = true))
        assertEquals(listOf(0, 1), noteeShownEmptyLines(listOf(0, 1, 2), isFirst = true, isLast = true, isInTheNote = true))
        // Between two blocks, and in a section, as before
        assertEquals(listOf(11, 12), noteeShownEmptyLines(listOf(10, 11, 12), isFirst = false, isLast = false, isInTheNote = true, typedUntil = 11))
    }

    // Annuler after the lines went: the box's empty line, then the note as it was; no step on the way
    // that shows the same as the one after it
    @Test
    fun theStepsThatOnlyWroteTheLinesGo() {
        fun value(text: String) = TextFieldValue(text, TextRange(text.length))
        val steps = listOf("> a\n", "> a\n> \n", "> a\n\n\n", "> a\n\n\n\n").map(::value)
        val tidied = UndoHistory(undoSteps = steps).tidied(from = 1, now = "> a\n", tidy = { noteeEndTrimmed(it, "\n") }, showsTheSame = ::noteeShowsTheSame)
        assertEquals(listOf("> a\n", "> a\n> \n"), tidied.undoSteps.map { it.text })
        assertFalse(tidied.canRedo)
        // A letter typed under them stays a step, the lines under it tidied
        val typed = listOf("> a\n", "> a\n> \n", "> a\n\n\n", "> a\n\n\n\n", "> a\n\n\nZ\n", "> a\n\n\nZ\n\n").map(::value)
        val kept = UndoHistory(undoSteps = typed).tidied(from = 1, now = "> a\n\n\nZ\n", tidy = { noteeEndTrimmed(it, "\n") }, showsTheSame = ::noteeShowsTheSame)
        assertEquals(listOf("> a\n", "> a\n> \n", "> a\n"), kept.undoSteps.map { it.text })
    }
}
