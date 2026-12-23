package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// What the pane checks before it writes into a paragraph, and where it writes a new one
class NoteeParagraphEditsTest {

    // Whether the note still reads the same once the paragraph that starts at start reads changed
    private fun keeps(note: String, paragraph: String, changed: String): Boolean {
        val start = note.indexOf(paragraph)
        val after = note.substring(0, start) + changed + note.substring(start + paragraph.length)
        return noteeKeepsItsBlocks(parseNoteeBlocks(note), parseNoteeBlocks(after), start, start + paragraph.length, start + changed.length)
    }

    private fun atTheEnd(note: String, source: String): String {
        val (at, text, start) = noteeParagraphAtTheEndOf(note, source)
        val written = note.substring(0, at) + text + note.substring(at)
        assertEquals(source, written.substring(start, start + source.length))
        return written
    }

    // ---- THE KIND CHECK ----

    @Test
    fun aParagraphTypedInKeepsTheBlocksAroundIt() {
        val note = "# T\n\nabc\n\n| a |\n|---|\n| 1 |"
        assertTrue(keeps(note, "abc", "abcd"))
        // Typed in two, it is two paragraphs
        assertTrue(keeps(note, "abc", "ab\n\nc"))
    }

    @Test
    fun aLineUnderATableNeverBecomesARow() {
        val note = "| a |\n|---|\n| 1 |\nlast"
        assertTrue(parseNoteeBlocks(note).last() is NoteeBlock.Paragraph)
        assertFalse(keeps(note, "last", "| last |"))
        assertTrue(keeps(note, "last", "\\| last \\|"))
    }

    @Test
    fun aTypedFenceNeverSwallowsWhatFollows() {
        val note = "abc\n\n# Titre\n\nfin"
        assertFalse(keeps(note, "abc", "```\nabc"))
        assertFalse(keeps(note, "abc", "# abc"))
    }

    @Test
    fun aParagraphInASectionKeepsItsSection() {
        val note = ":::details[Plus]\nabc\n:::\n\nfin"
        assertTrue(keeps(note, "abc", "abc def"))
        assertFalse(keeps(note, "abc", ":::"))
    }

    // ---- A NEW PARAGRAPH AT THE END ----

    @Test
    fun aNewParagraphAtTheEndGetsABlankLineAboveIt() {
        assertEquals("x", atTheEnd("", "x"))
        assertEquals("a\n\nx", atTheEnd("a", "x"))
        assertEquals("a\n\nx", atTheEnd("a\n", "x"))
        assertEquals("a\n\nx", atTheEnd("a\n\n", "x"))
        assertEquals("a\n\nx\n", atTheEnd("a\n\n\n", "x"))
        assertEquals("a\r\n\r\nx", atTheEnd("a\r\n", "x"))
        assertEquals("| a |\n|---|\n\nx", atTheEnd("| a |\n|---|", "x"))
    }
}
