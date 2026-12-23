package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// A block moved up or down by the pane's handle, and a block written after another by its +
class NoteeBlockMoveTest {

    // The ranges of the parts of a list, the blank lines left out, as the pane gets them
    private fun partsOf(blocks: List<NoteeBlock>) = blocks.filter { it !is NoteeBlock.Blank }.map { it.start until it.end }

    private fun parts(text: String) = partsOf(parseNoteeBlocks(text))

    private fun sectionParts(text: String) =
        partsOf(parseNoteeBlocks(text).filterIsInstance<NoteeBlock.Container>().single().blocks)

    // The text once the edits are written, after checking that the moved lines are there as they were
    private fun moved(text: String, moved: IntRange, target: IntRange, after: Boolean): String? {
        val edits = noteeBlockMoveEdits(text, moved, target, after) ?: return null
        val result = text.withNoteeEdits(edits)
        val lines = text.substring(moved.first, moved.last + 1)
        assertEquals(1, result.split(lines).size - 1, "the moved lines are in the result once, as they were")
        return result
    }

    @Test
    fun theFirstBlockGoesToTheEnd() {
        val note = "A\n\nB\n\nC"
        val (a, _, c) = parts(note)
        assertEquals("B\n\nC\n\nA", moved(note, a, c, after = true))
    }

    @Test
    fun theLastBlockGoesToTheStart() {
        val note = "A\n\nB\n\nC\n"
        val (a, _, c) = parts(note)
        assertEquals("C\n\nA\n\nB\n", moved(note, c, a, after = false))
    }

    // The empty lines around a moved block (4.2): the larger gap stays where it leaves, whichever side
    // it is on, and it lands with one empty line, the gap that was there staying on its other side
    @Test
    fun theLargerGapStaysWhereTheBlockLeaves() {
        val below = "A\n\nB\n\n\n\nC"
        val (_, b, c) = parts(below)
        assertEquals("A\n\n\n\nC\n\nB", moved(below, b, c, after = true))
        val above = "A\n\n\n\nB\n\nC"
        val (_, b2, c2) = parts(above)
        assertEquals("A\n\n\n\nC\n\nB", moved(above, b2, c2, after = true))
        // As large: the gap under it stays, as before the rule
        val even = "A\n\n\nB\n\n\nC"
        val (a3, b3, _) = parts(even)
        assertEquals("B\n\nA\n\n\nC", moved(even, b3, a3, after = false))
    }

    @Test
    fun aBlockLandsWithOneEmptyLineAndTheGapThatWasThereStaysOnItsOtherSide() {
        val note = "A\n\nB\n\n\n\nC"
        val (a, b, c) = parts(note)
        assertEquals("B\n\nA\n\n\n\nC", moved(note, a, b, after = true))
        assertEquals("A\n\n\n\nC\n\nB", moved(note, b, c, after = true))
        // Before C: the three empty lines stay above it, between A and the moved block
        val other = "B\n\nA\n\n\n\nC"
        val (b2, _, c2) = parts(other)
        assertEquals("A\n\n\n\nB\n\nC", moved(other, b2, c2, after = false))
    }

    @Test
    fun aDropWhereTheBlockIsWritesNothing() {
        val note = "A\n\nB\n\nC"
        val (a, b, c) = parts(note)
        assertNull(noteeBlockMoveEdits(note, b, a, after = true))
        assertNull(noteeBlockMoveEdits(note, b, c, after = false))
        assertNull(noteeBlockMoveEdits(note, b, b, after = true))
    }

    @Test
    fun theOnlyBlockCannotMove() {
        val note = "A\n"
        val (a) = parts(note)
        assertNull(noteeBlockMoveEdits(note, a, a, after = false))
    }

    @Test
    fun aParagraphRightUnderATableGoesAboveItsCaption() {
        val note = "Table: Prix\n| a | b |\n|---|---|\n| 1 | 2 |\nSous le tableau\n"
        val (table, paragraph) = parts(note)
        assertEquals("Sous le tableau\n\nTable: Prix\n| a | b |\n|---|---|\n| 1 | 2 |\n", moved(note, paragraph, table, after = false))
    }

    @Test
    fun aTableGoesUnderTheBlockAfterIt() {
        val note = "# Courses\n\n| a |\n|---|\n| 1 |\n\nFin"
        val (title, table, end) = parts(note)
        assertEquals("# Courses\n\nFin\n\n| a |\n|---|\n| 1 |", moved(note, table, end, after = true))
        assertEquals("| a |\n|---|\n| 1 |\n\n# Courses\n\nFin", moved(note, table, title, after = false))
    }

    @Test
    fun aFenceMovesWithTheBlankLinesAndDividersInsideIt() {
        val note = "# T\n\n```\na\n\n---\n```\n\nfin\n"
        val (_, fence, end) = parts(note)
        assertEquals("# T\n\nfin\n\n```\na\n\n---\n```\n", moved(note, fence, end, after = true))
    }

    @Test
    fun aBlockMovesInsideItsSectionOnly() {
        val note = ":::details[S]\n\nA\n\nB\n\n:::\n\nC"
        val (a, b) = sectionParts(note)
        val (section, c) = parts(note)
        assertEquals(":::details[S]\n\nB\n\nA\n\n:::\n\nC", moved(note, a, b, after = true))
        assertEquals(":::details[S]\n\nB\n\nA\n\n:::\n\nC", moved(note, b, a, after = false))
        // Out of its section, or a section into itself: nothing
        assertNull(noteeBlockMoveEdits(note, a, c, after = true))
        assertNull(noteeBlockMoveEdits(note, section, a, after = true))
        // The section moves whole, its inside as it was
        assertEquals("C\n\n:::details[S]\n\nA\n\nB\n\n:::", moved(note, section, c, after = true))
    }

    @Test
    fun aSectionWithoutBlankLinesGetsThemAroundTheMovedBlock() {
        val note = ":::details[S]\nA\n\nB\n:::"
        val (a, b) = sectionParts(note)
        assertEquals(":::details[S]\n\nB\n\nA\n:::", moved(note, b, a, after = false))
    }

    @Test
    fun aNoteWithCrLfKeepsItsLineEnds() {
        val note = "A\r\n\r\nB\r\n\r\nC\r\n"
        val (a, _, c) = parts(note)
        assertEquals("B\r\n\r\nC\r\n\r\nA\r\n", moved(note, a, c, after = true))
        assertEquals("C\r\n\r\nA\r\n\r\nB\r\n", moved(note, c, a, after = false))
    }

    @Test
    fun aNoteWithoutAFinalLineEndStaysWithout() {
        val note = "A\n\nB"
        val (a, b) = parts(note)
        assertEquals("B\n\nA", moved(note, b, a, after = false))
        assertEquals("B\n\nA", moved(note, a, b, after = true))
    }

    @Test
    fun blocksWithoutABlankLineBetweenThemNeverJoin() {
        val note = "# Titre\nTexte"
        val (title, text) = parts(note)
        assertEquals("Texte\n\n# Titre", moved(note, title, text, after = true))

        // The gap with a blank line stays between the two paragraphs
        val paragraphs = "Un\n\n# T\nDeux"
        val (one, heading, two) = parts(paragraphs)
        assertEquals("Un\n\nDeux\n\n# T", moved(paragraphs, heading, two, after = true))
        assertEquals("# T\n\nUn\n\nDeux", moved(paragraphs, heading, one, after = false))
    }

    @Test
    fun aFenceOrASectionMarkThatOpensNothingNeverMoves() {
        // Moved above A, the stray ``` would turn A and what follows into code
        val fence = "A\n\n```\n\nB"
        val (_, unclosed, _) = parts(fence)
        assertNull(noteeBlockMoveEdits(fence, unclosed, parts(fence).first(), after = false))
        val closer = "A\n\n:::\n\nB"
        val (_, card, b) = parts(closer)
        assertNull(noteeBlockMoveEdits(closer, card, b, after = true))
        // The blocks around them still move
        assertEquals("B\n\nA\n\n:::", moved(closer, b, parts(closer).first(), after = false))
        // And nothing new is written under them: a new fence would pair with the stray one
        assertNull(noteeBlockInsertEdit(fence, unclosed, "```graph-line T\n```"))
        assertNull(noteeBlockInsertEdit(closer, card, "---"))
    }

    @Test
    fun rangesThatTheTextNoLongerHoldsWriteNothing() {
        val note = "A\n\nB"
        assertNull(noteeBlockMoveEdits(note, 0..1, 3..3, after = true))
    }

    @Test
    fun aNewBlockIsWrittenAfterABlockWithABlankLineOnEachSide() {
        val note = "# T\nTexte"
        val (title, text) = parts(note)
        val (edit, start) = noteeBlockInsertEdit(note, title, "---")!!
        val written = note.withNoteeEdits(listOf(edit))
        assertEquals("# T\n\n---\n\nTexte", written)
        assertTrue(written.startsWith("---", start))

        val (last, _) = noteeBlockInsertEdit(note, text, "---")!!
        assertEquals("# T\nTexte\n\n---", note.withNoteeEdits(listOf(last)))

        val crlf = "A\r\n"
        val (afterA, _) = noteeBlockInsertEdit(crlf, parts(crlf).single(), "B")!!
        assertEquals("A\r\n\r\nB\r\n", crlf.withNoteeEdits(listOf(afterA)))
    }

    @Test
    fun neighboursWithoutABlankLineGetOneWhenTheBlockBetweenThemLeaves() {
        val note = "Un\n# T\nDeux"
        val (one, heading, two) = parts(note)
        assertEquals("Un\n\nDeux\n\n# T", moved(note, heading, two, after = true))
        assertEquals("# T\n\nUn\n\nDeux", moved(note, heading, one, after = false))
    }

    @Test
    fun aFieldMovesWithTheSpacesAfterIt() {
        val note = "::var[L]{x=1}   \n\nA"
        val (field, a) = parts(note)
        assertEquals("A\n\n::var[L]{x=1}   ", moved(note, field, a, after = true))
    }

    @Test
    fun aMoveThatWouldChangeHowTheNoteReadsWritesNothing() {
        // Under the stray ```, the fence's opener would pair with it and the rest would turn to code
        val note = "```\ncode\n```\n\nA\n\n```\n\nB"
        val (fence, _, stray) = parts(note)
        assertNull(noteeBlockMoveEdits(note, fence, stray, after = true))
    }

    // Every move of every part of many small notes keeps their lines and the kinds of their parts
    @Test
    fun aMoveKeepsEveryLineAndEveryKindOfPart() {
        val pool = listOf(
            "# T", "Para", "Two\nlines", "- a\n- b", "> q", "| a |\n|---|\n| 1 |", "Table: P\n| a |\n|---|\n| 1 |",
            "```\ncode\n\n```", "---", "::var[L]{x=1}", "::var[M]{y=2}   ", ":::details[S]\nIn\n:::", "  indented",
            "![p](a.png)", "```", ":::", "1. one", "  - sub",
        )
        val gaps = listOf("\n", "\n\n", "\n  \n", "\r\n\r\n")
        val random = kotlin.random.Random(7)
        repeat(600) {
            val text = (0 until 2 + random.nextInt(4)).joinToString("") { i ->
                (if (i > 0) gaps.random(random) else "") + pool.random(random)
            } + if (random.nextBoolean()) "\n" else ""
            val blocks = parseNoteeBlocks(text).filter { it !is NoteeBlock.Blank }
            for (m in blocks.indices) for (t in blocks.indices) for (after in listOf(true, false)) {
                val edits = noteeBlockMoveEdits(text, blocks[m].start until blocks[m].end, blocks[t].start until blocks[t].end, after) ?: continue
                val result = text.withNoteeEdits(edits)
                val movedLines = text.substring(blocks[m].start, blocks[m].end)
                assertTrue(movedLines in result, "the moved lines of $text are in $result")
                assertEquals(text.lines().filter { it.isNotBlank() }.sorted(), result.lines().filter { it.isNotBlank() }.sorted(), "$text -> $result")
                val kinds = { blocks: List<NoteeBlock> -> blocks.map { it::class.simpleName }.sortedBy { it } }
                assertEquals(kinds(blocks), kinds(parseNoteeBlocks(result).filter { it !is NoteeBlock.Blank }), "$text -> $result")
            }
        }
    }

    @Test
    fun insertingIntoAnEmptyContainerPlacesTheBlockAfterItsOpener() {
        val empty = ":::details[Divers]{open}\n:::"
        val range = parts(empty).single()
        val (at, inserted, start) = noteeBlockInsertInContainerEdit(empty, range, "Bonjour")!!
        assertEquals(":::details[Divers]{open}\nBonjour\n:::", empty.withNoteeEdits(listOf(NoteeEdit(at, at, inserted))))
        assertEquals(":::details[Divers]{open}\n".length, start)

        val crlfBlank = ":::details[Divers]\r\n\r\n:::"
        val crlfRange = parts(crlfBlank).single()
        val (at2, ins2, start2) = noteeBlockInsertInContainerEdit(crlfBlank, crlfRange, "Salut")!!
        assertEquals(":::details[Divers]\r\nSalut\r\n\r\n:::", crlfBlank.withNoteeEdits(listOf(NoteeEdit(at2, at2, ins2))))
        assertEquals(":::details[Divers]\r\n".length, start2)

        val nonEmpty = ":::details[Divers]\nDéjà\n:::"
        assertNull(noteeBlockInsertInContainerEdit(nonEmpty, parts(nonEmpty).single(), "Autre"))
    }
}
