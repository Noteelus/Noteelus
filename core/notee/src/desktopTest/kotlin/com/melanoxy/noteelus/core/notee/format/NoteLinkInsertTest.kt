package com.melanoxy.noteelus.core.notee.format

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.core.notee.NoteeLinkCard
import com.melanoxy.noteelus.core.notee.NoteeLinkProblem
import com.melanoxy.noteelus.core.notee.NoteeNoteLink
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.readNoteeNoteLink
import kotlin.test.Test
import kotlin.test.assertEquals

// « Lier une note » writes one ::note line with a blank line around it (4.18, principle 8), and the
// line reads back as the link to the note picked
class NoteLinkInsertTest {

    private val uuid = "7c9e6679-7425-40de-944b-e07fc1f90ae7"

    private fun linked(text: String, cursor: Int = text.length, title: String = "Budget annuel", defined: Set<String> = emptySet()) =
        TextAndSelection(text, TextRange(cursor)).insertNoteLink(title, uuid) { it in defined }

    @Test
    fun anEmptyNoteGetsTheLineThenABlankLine() {
        val written = "::note[Budget annuel]{budget_annuel=$uuid}\n\n"
        assertEquals(TextAndSelection(written, TextRange(written.length)), linked(""))
    }

    @Test
    fun theLineGoesUnderTheCursorsLineWithABlankLineAround() {
        assertEquals("a\n\n::note[Budget annuel]{budget_annuel=$uuid}\n\nb", linked("a\nb", cursor = 1).text)
    }

    @Test
    fun anEmptyLineBetweenTwoParagraphsTakesTheLine() {
        assertEquals("a\n\n::note[Budget annuel]{budget_annuel=$uuid}\n\nb", linked("a\n\nb", cursor = 2).text)
        assertEquals("a\n\n::note[Budget annuel]{budget_annuel=$uuid}\n\nb", linked("a\n\n\nb", cursor = 3).text)
    }

    @Test
    fun theNotesOwnLineEndIsWritten() {
        assertEquals("a\r\n\r\n::note[Budget annuel]{budget_annuel=$uuid}\r\n\r\nb", linked("a\r\nb", cursor = 0).text)
    }

    @Test
    fun aNameTheNoteDefinesGetsARank() {
        assertEquals("::note[Budget annuel]{budget_annuel_3=$uuid}\n\n", linked("", defined = setOf("budget_annuel", "budget_annuel_2")).text)
        assertEquals("::note[!!]{note=$uuid}\n\n", linked("", title = "!!").text)
        // A word formulas keep for themselves would name a link no formula reads
        assertEquals("::note[Or]{or_2=$uuid}\n\n", linked("", title = "Or").text)
    }

    @Test
    fun aBracketOrALineBreakOfTheTitleIsWrittenSoTheLineReadsBack() {
        val written = linked("", title = "Budget [2027]\nfin").text
        assertEquals("::note[Budget \\[2027\\] fin]{budget_2027_fin=$uuid}\n\n", written)
        val directive = parseNoteeBlocks(written).filterIsInstance<NoteeBlock.Directive>().single()
        assertEquals(NoteeNoteLink("budget_2027_fin", uuid, "Budget [2027] fin", hasIgnoredSettings = false), readNoteeNoteLink(directive))
    }

    @Test
    fun aLineThatNamesNoNoteIsACard() {
        fun read(line: String) = readNoteeNoteLink(parseNoteeBlocks(line).filterIsInstance<NoteeBlock.Directive>().single())
        assertEquals(NoteeLinkCard(NoteeLinkProblem.NoLink), read("::note[B]{open}"))
        assertEquals(NoteeLinkCard(NoteeLinkProblem.UnreadableUuid, listOf("7c9e6679")), read("::note[B]{b=7c9e6679}"))
        assertEquals(true, (read("::note[B]{b=$uuid x=1}") as NoteeNoteLink).hasIgnoredSettings)
    }
}
