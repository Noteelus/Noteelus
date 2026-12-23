package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// What the pane's keys write on an empty line of the note (4.2): the note's own line ends, the
// spaces of a line of spaces, and never a paragraph joined to the block above it
class NoteeEmptyLinesTest {

    private fun String.with(edit: NoteeEdit?): String? = edit?.let { replaceRange(it.start, it.end, it.text) }

    @Test
    fun backspaceTakesTheSpacesOfTheLineOutWithIt() {
        val note = "A\n\n  \n\nB"
        assertEquals("A\n\n\nB", note.with(noteeEmptyLineRemoved(note, 3)))
    }

    @Test
    fun backspaceOnTheFirstLineTakesItsOwnLineEnd() {
        assertEquals("\nA", "\n\nA".with(noteeEmptyLineRemoved("\n\nA", 0)))
        assertEquals("\r\nA", "\r\n\r\nA".with(noteeEmptyLineRemoved("\r\n\r\nA", 0)))
        assertNull(noteeEmptyLineRemoved("", 0))
    }

    @Test
    fun theKeysWriteTheNotesOwnLineEnds() {
        val note = "A\r\n\r\n\r\nB"
        assertEquals("A\r\n\r\n\r\n\r\nB", note.with(noteeEmptyLineAdded(note, 5)))
        assertEquals("A\r\n\r\nB", note.with(noteeEmptyLineRemoved(note, 5)))
    }

    // Right under a paragraph, the typed text is a paragraph of its own: an empty line comes between
    @Test
    fun typingRightUnderABlockWritesAnEmptyLineBetweenThem() {
        val (edit, start) = noteeParagraphOnAnEmptyLine("A\n\nB", 2, "x")
        assertEquals("A\n\nx\n\nB", "A\n\nB".with(edit))
        assertEquals(3, start)
        // The spaces of the line go
        assertEquals("A\n\nx\n\nB", "A\n  \n\nB".with(noteeParagraphOnAnEmptyLine("A\n  \n\nB", 2, "x").first))
    }

    @Test
    fun aLineThatHoldsSomethingIsNoEmptyLine() {
        assertTrue(isNoteeEmptyLineAt("A\n  \nB", 2))
        assertFalse(isNoteeEmptyLineAt("A\n x\nB", 2))
        assertFalse(isNoteeEmptyLineAt("A\n\nB", 1))
    }
}
