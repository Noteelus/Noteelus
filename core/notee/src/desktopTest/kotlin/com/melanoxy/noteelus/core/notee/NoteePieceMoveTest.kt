package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// One line of a paragraph, or one item of a list with the items under it, moved by its handle in
// the pane: the note's exact text once moved, and nothing written where it would land where it is
class NoteePieceMoveTest {

    // The ranges of the parts of the note, the blank lines left out, as the pane gets them
    private fun parts(text: String) = parseNoteeBlocks(text).filter { it !is NoteeBlock.Blank }.map { it.start until it.end }

    // The note once moved, written through the one edit, which must give the same text
    private fun moved(text: String, piece: NoteePiece, landing: NoteePieceLanding): String? {
        val result = noteePieceMoved(text, piece, landing) ?: return null
        val edits = checkNotNull(noteePieceMoveEdits(text, piece, landing))
        assertEquals(1, edits.size, "one edit, one step of Annuler")
        assertEquals(result, text.withNoteeEdits(edits))
        return result
    }

    private fun line(text: String, part: Int, line: Int) = NoteePiece.Line(parts(text)[part], line)
    private fun item(text: String, part: Int, item: Int) = NoteePiece.Item(parts(text)[part], item)
    private fun intoParagraph(text: String, part: Int, before: Int) = NoteePieceLanding.IntoParagraph(parts(text)[part], before)
    private fun intoList(text: String, part: Int, before: Int, level: Int) = NoteePieceLanding.IntoList(parts(text)[part], before, level)
    private fun nextTo(text: String, part: Int, after: Boolean) = NoteePieceLanding.NextTo(parts(text)[part], after)

    private val paragraph = "# T\n\nUn\nDeux\nTrois\n\nFin\n"

    @Test
    fun theFirstLineMovesInsideItsParagraph() {
        val note = paragraph
        assertEquals("# T\n\nDeux\nUn\nTrois\n\nFin\n", moved(note, line(note, 1, 0), intoParagraph(note, 1, 2)))
        assertEquals("# T\n\nDeux\nTrois\nUn\n\nFin\n", moved(note, line(note, 1, 0), intoParagraph(note, 1, 3)))
    }

    @Test
    fun theMiddleLineGoesToEitherEdge() {
        val note = paragraph
        assertEquals("# T\n\nDeux\nUn\nTrois\n\nFin\n", moved(note, line(note, 1, 1), intoParagraph(note, 1, 0)))
        assertEquals("# T\n\nUn\nTrois\nDeux\n\nFin\n", moved(note, line(note, 1, 1), intoParagraph(note, 1, 3)))
    }

    @Test
    fun theLastLineGoesUp() {
        val note = paragraph
        assertEquals("# T\n\nUn\nTrois\nDeux\n\nFin\n", moved(note, line(note, 1, 2), intoParagraph(note, 1, 1)))
        assertEquals("# T\n\nTrois\nUn\nDeux\n\nFin\n", moved(note, line(note, 1, 2), intoParagraph(note, 1, 0)))
    }

    @Test
    fun aLineDroppedJustAboveOrUnderItselfWritesNothing() {
        val note = paragraph
        for (line in 0..2) {
            assertNull(noteePieceMoveEdits(note, line(note, 1, line), intoParagraph(note, 1, line)))
            assertNull(noteePieceMoveEdits(note, line(note, 1, line), intoParagraph(note, 1, line + 1)))
        }
    }

    // A line out of a paragraph of three leaves a paragraph of two, and stands as a paragraph of its
    // own with one empty line around it, the gaps that were there kept
    @Test
    fun aLineBetweenTwoBlocksIsAParagraphOfItsOwn() {
        val note = paragraph
        assertEquals("# T\n\nUn\n\nDeux\nTrois\n\nFin\n", moved(note, line(note, 1, 0), nextTo(note, 1, after = false)))
        assertEquals("# T\n\nUn\nDeux\n\nTrois\n\nFin\n", moved(note, line(note, 1, 2), nextTo(note, 1, after = true)))
        assertEquals("# T\n\nUn\nTrois\n\nFin\n\nDeux\n", moved(note, line(note, 1, 1), nextTo(note, 2, after = true)))
        assertEquals("Deux\n\n# T\n\nUn\nTrois\n\nFin\n", moved(note, line(note, 1, 1), nextTo(note, 0, after = false)))
    }

    // A line out of a paragraph of two leaves a paragraph of one, never merged with what is around it
    @Test
    fun aLineOutOfAParagraphOfTwoLeavesAParagraphOfOne() {
        val note = "Avant\n\nUn\nDeux\n\nAprès"
        assertEquals("Avant\n\nDeux\n\nAprès\n\nUn", moved(note, line(note, 1, 0), nextTo(note, 2, after = true)))
        assertEquals("Avant\n\nUn\n\nDeux\n\nAprès", moved(note, line(note, 1, 1), nextTo(note, 1, after = true)))
    }

    @Test
    fun aLineJoinsAnotherParagraph() {
        val note = "Un\nDeux\n\nX\nY\n"
        assertEquals("Un\n\nX\nDeux\nY\n", moved(note, line(note, 0, 1), intoParagraph(note, 1, 1)))
        assertEquals("Deux\n\nUn\nX\nY\n", moved(note, line(note, 0, 0), intoParagraph(note, 1, 0)))
        assertEquals("Un\n\nX\nY\nDeux\n", moved(note, line(note, 0, 1), intoParagraph(note, 1, 2)))
    }

    // A paragraph of one line joins another, and leaves the larger gap that was around it
    @Test
    fun aParagraphOfOneLineJoinsAnother() {
        val note = "Seul\n\nX\nY\n\n\nZ"
        assertEquals("X\nY\nSeul\n\n\nZ", moved(note, line(note, 0, 0), intoParagraph(note, 1, 2)))
        // Between two blocks, it moves as its block does
        assertEquals("X\nY\n\n\nZ\n\nSeul", moved(note, line(note, 0, 0), nextTo(note, 2, after = true)))
    }

    @Test
    fun aNoteWithCrLfKeepsCrLf() {
        val note = "Un\r\nDeux\r\nTrois\r\n\r\nFin\r\n"
        assertEquals("Deux\r\nUn\r\nTrois\r\n\r\nFin\r\n", moved(note, line(note, 0, 0), intoParagraph(note, 0, 2)))
        assertEquals("Un\r\nTrois\r\nDeux\r\n\r\nFin\r\n", moved(note, line(note, 0, 1), intoParagraph(note, 0, 3)))
        assertEquals("Deux\r\nTrois\r\n\r\nFin\r\n\r\nUn\r\n", moved(note, line(note, 0, 0), nextTo(note, 1, after = true)))
        val list = "- a\r\n  - a1\r\n- b\r\n"
        assertEquals("- b\r\n- a\r\n  - a1\r\n", moved(list, item(list, 0, 0), intoList(list, 0, 3, level = 0)))
        assertEquals("- a\r\n- b\r\n\r\n- a1\r\n", moved(list, item(list, 0, 1), nextTo(list, 0, after = true)))
    }

    // A line that would make a table with the lines around it once moved writes nothing
    @Test
    fun aMoveThatChangesHowTheNoteReadsWritesNothing() {
        val note = "a | b\nentre\n-|-\n\nFin"
        assertNull(noteePieceMoveEdits(note, line(note, 0, 1), nextTo(note, 1, after = true)))
        // Out of its section, a line goes nowhere
        val section = ":::details[S]\n\nUn\nDeux\n\n:::\n\nDehors\nAussi"
        val inside = parseNoteeBlocks(section).filterIsInstance<NoteeBlock.Container>().single().blocks.first { it is NoteeBlock.Paragraph }
        assertNull(noteePieceMoveEdits(section, NoteePiece.Line(inside.start until inside.end, 0), intoParagraph(section, 1, 1)))
    }

    private val list = "- a\n  - a1\n  - a2\n- b\n- c\n"

    // An item takes the items under it, and keeps its level when it moves straight up or down
    @Test
    fun anItemMovesWithItsChildren() {
        val note = list
        assertEquals("- b\n- a\n  - a1\n  - a2\n- c\n", moved(note, item(note, 0, 0), intoList(note, 0, 4, level = 0)))
        assertEquals("- b\n- c\n- a\n  - a1\n  - a2\n", moved(note, item(note, 0, 0), intoList(note, 0, 5, level = 0)))
        assertEquals("- c\n- a\n  - a1\n  - a2\n- b\n", moved(note, item(note, 0, 4), intoList(note, 0, 0, level = 0)))
        // Moved out, its siblings stay as they were
        assertEquals("- a\n  - a2\n  - a1\n- b\n- c\n", moved(note, item(note, 0, 1), intoList(note, 0, 3, level = 1)))
    }

    // The level it lands at is between the item under the place and one deeper than the item above it
    @Test
    fun anItemTakesTheLevelItIsDroppedAt() {
        val note = list
        assertEquals("- a\n  - a1\n    - b\n  - a2\n- c\n", moved(note, item(note, 0, 3), intoList(note, 0, 2, level = 2)))
        assertEquals("- a2\n- a\n  - a1\n- b\n- c\n", moved(note, item(note, 0, 2), intoList(note, 0, 0, level = 0)))
        // At its own place at another level: Tab or Shift+Tab with its children
        assertEquals("- a\n  - a1\n  - a2\n  - b\n- c\n", moved(note, item(note, 0, 3), intoList(note, 0, 3, level = 1)))
        assertEquals("- a\n  - a1\n- a2\n- b\n- c\n", moved(note, item(note, 0, 2), intoList(note, 0, 2, level = 0)))
        // Deeper than one past the item above, or above the level of the item under: nothing
        assertNull(noteePieceMoveEdits(note, item(note, 0, 3), intoList(note, 0, 2, level = 3)))
        assertNull(noteePieceMoveEdits(note, item(note, 0, 4), intoList(note, 0, 2, level = 0)))
        // Where it is, at its level, or into its own children: nothing
        assertNull(noteePieceMoveEdits(note, item(note, 0, 0), intoList(note, 0, 0, level = 0)))
        assertNull(noteePieceMoveEdits(note, item(note, 0, 0), intoList(note, 0, 3, level = 0)))
        assertNull(noteePieceMoveEdits(note, item(note, 0, 0), intoList(note, 0, 2, level = 1)))
    }

    @Test
    fun anItemJoinsAnotherListWithItsMarkAsTyped() {
        val note = "- a\n- [x] b\n\nTexte\n\n1. un\n2. deux\n"
        assertEquals("- a\n\nTexte\n\n1. un\n- [x] b\n2. deux\n", moved(note, item(note, 0, 1), intoList(note, 2, 1, level = 0)))
        assertEquals("- a\n\nTexte\n\n1. un\n  - [x] b\n2. deux\n", moved(note, item(note, 0, 1), intoList(note, 2, 1, level = 1)))
    }

    // A numbered list keeps its numbers as typed: nothing renumbers it (4.2)
    @Test
    fun aNumberedListKeepsItsNumbers() {
        val note = "1. un\n2. deux\n3. trois\n"
        assertEquals("3. trois\n1. un\n2. deux\n", moved(note, item(note, 0, 2), intoList(note, 0, 0, level = 0)))
        assertEquals("2. deux\n3. trois\n1. un\n", moved(note, item(note, 0, 0), intoList(note, 0, 3, level = 0)))
    }

    @Test
    fun anItemBetweenTwoBlocksIsAListOfItsOwn() {
        val note = "- a\n  - a1\n- b\n\nTexte"
        assertEquals("- b\n\nTexte\n\n- a\n  - a1", moved(note, item(note, 0, 0), nextTo(note, 1, after = true)))
        // At the first level, its children under it
        assertEquals("- a\n- b\n\nTexte\n\n- a1", moved(note, item(note, 0, 1), nextTo(note, 1, after = true)))
        assertEquals("- a1\n\n- a\n- b\n\nTexte", moved(note, item(note, 0, 1), nextTo(note, 0, after = false)))
    }

    // A list whose first item holds all the others moves as its block does, and into another list
    // leaves the larger gap that was around it
    @Test
    fun aListTakenWholeMovesAsItsBlock() {
        val note = "- a\n  - a1\n\nZ\n\n- x\n"
        assertEquals("Z\n\n- x\n\n- a\n  - a1\n", moved(note, item(note, 0, 0), nextTo(note, 2, after = true)))
        assertEquals("Z\n\n- x\n- a\n  - a1\n", moved(note, item(note, 0, 0), intoList(note, 2, 1, level = 0)))
        assertEquals("Z\n\n- x\n  - a\n    - a1\n", moved(note, item(note, 0, 0), intoList(note, 2, 1, level = 1)))
    }

    // The lines that go on with an item's text go with it, and keep the two spaces that make them so
    @Test
    fun theLinesOfAnItemGoWithIt() {
        val note = "- a\n  suite de a\n- b\n  - b1\n    suite de b1\n"
        assertEquals("- b\n  - b1\n    suite de b1\n- a\n  suite de a\n", moved(note, item(note, 0, 0), intoList(note, 0, 3, level = 0)))
        assertEquals("- a\n  suite de a\n  - b1\n    suite de b1\n- b\n", moved(note, item(note, 0, 2), intoList(note, 0, 1, level = 1)))
        assertEquals("- a\n  suite de a\n- b\n\n- b1\n  suite de b1\n", moved(note, item(note, 0, 2), nextTo(note, 0, after = true)))
    }

    // An item never goes into a paragraph, nor a line into a list
    @Test
    fun eachKeepsItsKind() {
        val note = "Un\nDeux\n\n- a\n- b"
        assertNull(noteePieceMoveEdits(note, line(note, 0, 0), intoList(note, 1, 1, level = 0)))
        assertNull(noteePieceMoveEdits(note, item(note, 1, 0), intoParagraph(note, 0, 1)))
    }

    // ---- THE REVIEW'S EDGES ----

    // The first line of the note and its last one, with no line end after it
    @Test
    fun theFirstAndTheLastLinesOfTheNote() {
        val note = "Un\nDeux\n\nX\nY"
        assertEquals("Deux\n\nX\nY\n\nUn", moved(note, line(note, 0, 0), nextTo(note, 1, after = true)))
        assertEquals("Y\nUn\nDeux\n\nX", moved(note, line(note, 1, 1), intoParagraph(note, 0, 0)))
        assertEquals("Y\n\nUn\nDeux\n\nX", moved(note, line(note, 1, 1), nextTo(note, 0, after = false)))
        assertEquals("Un\nDeux\nY\n\nX", moved(note, line(note, 1, 1), intoParagraph(note, 0, 2)))
        val crlf = "- a\r\n- b\r\n\r\nFin"
        assertEquals("- b\r\n\r\nFin\r\n\r\n- a", moved(crlf, item(crlf, 0, 0), nextTo(crlf, 1, after = true)))
    }

    // Next to a code block, a section or a table with its caption, a line stands alone with an empty
    // line on each side: it joins none of them
    @Test
    fun aLineNextToAFenceASectionOrACaptionStandsAlone() {
        val note = "Un\nDeux\n\n```\ncode\n```\n\n:::details[S]\nDedans\n:::\n\nTable: Prix\n| a | b |\n|---|---|\n| 1 | 2 |\n"
        assertEquals("Un\n\nDeux\n\n```\ncode\n```\n\n:::details[S]\nDedans\n:::\n\nTable: Prix\n| a | b |\n|---|---|\n| 1 | 2 |\n", moved(note, line(note, 0, 1), nextTo(note, 1, after = false)))
        assertEquals("Un\n\n```\ncode\n```\n\nDeux\n\n:::details[S]\nDedans\n:::\n\nTable: Prix\n| a | b |\n|---|---|\n| 1 | 2 |\n", moved(note, line(note, 0, 1), nextTo(note, 2, after = false)))
        assertEquals("Un\n\n```\ncode\n```\n\n:::details[S]\nDedans\n:::\n\nDeux\n\nTable: Prix\n| a | b |\n|---|---|\n| 1 | 2 |\n", moved(note, line(note, 0, 1), nextTo(note, 3, after = false)))
        // Inside a section whose opener is just above its first line
        val section = ":::details[S]\nUn\nDeux\n:::\n"
        val inside = parseNoteeBlocks(section).filterIsInstance<NoteeBlock.Container>().single().blocks.first { it is NoteeBlock.Paragraph }
        val range = inside.start until inside.end
        assertEquals(":::details[S]\n\nDeux\n\nUn\n:::\n", moved(section, NoteePiece.Line(range, 1), NoteePieceLanding.NextTo(range, after = false)))
        assertEquals(":::details[S]\nUn\n\nDeux\n\n:::\n", moved(section, NoteePiece.Line(range, 1), NoteePieceLanding.NextTo(range, after = true)))
    }

    // A line of a paragraph starts no part of its own: the parser would have ended the paragraph
    // there. Only a line that reads otherwise next to other lines could change what it is, and then
    // nothing is written: a | line over a |---| line, a Table: line over a table, an indented line
    // under an item, or a line whose leaving brings two such lines together
    @Test
    fun aLineThatWouldReadOtherwiseWhereItLandsWritesNothing() {
        val header = "x | y\n\nA\n--|--\n"
        assertNull(noteePieceMoveEdits(header, line(header, 0, 0), intoParagraph(header, 1, 1)))
        val delimiter = "x | y\nB\n\n--|--\nC\n"
        assertNull(noteePieceMoveEdits(delimiter, line(delimiter, 1, 0), intoParagraph(delimiter, 0, 1)))
        val caption = "Table: c\n\nA\n| a | b |\n|---|---|\n| 1 | 2 |\n"
        assertNull(noteePieceMoveEdits(caption, line(caption, 0, 0), intoParagraph(caption, 1, 1)))
        val captionLeft = "Table: c\nmid\n| a | b |\n|---|---|\n\nFin\n"
        assertNull(noteePieceMoveEdits(captionLeft, line(captionLeft, 0, 1), nextTo(captionLeft, 2, after = true)))
        val underAnItem = "- a\nfoo\n\nq\n  bar\n\nr\n  - x\n"
        assertNull(noteePieceMoveEdits(underAnItem, line(underAnItem, 2, 1), intoParagraph(underAnItem, 1, 0)))
        assertNull(noteePieceMoveEdits(underAnItem, line(underAnItem, 3, 1), intoParagraph(underAnItem, 1, 0)))
        // Between two blocks the same lines stand alone, as they are
        assertEquals("- a\nfoo\n\nq\n  bar\n\n  - x\n\nr\n", moved(underAnItem, line(underAnItem, 3, 1), nextTo(underAnItem, 3, after = false)))
        // An item whose text would be a divider at the first level: - --
        val divider = "- a\n  - --\n\nFin\n"
        assertNull(noteePieceMoveEdits(divider, item(divider, 0, 1), nextTo(divider, 1, after = true)))
        assertNull(noteePieceMoveEdits(divider, item(divider, 0, 1), intoList(divider, 0, 2, level = 0)))
    }

    // The lines that go on with an item keep two spaces at least, so that one that looks like a title
    // stays its text wherever it goes
    @Test
    fun anItemsLineThatLooksLikeABlockStaysItsText() {
        val note = "- a\n  - b\n    # pas un titre\n    | pas | une table |\n- c\n"
        assertEquals("- a\n- c\n\n- b\n  # pas un titre\n  | pas | une table |\n", moved(note, item(note, 0, 1), nextTo(note, 0, after = true)))
        assertEquals("- a\n- b\n  # pas un titre\n  | pas | une table |\n- c\n", moved(note, item(note, 0, 1), intoList(note, 0, 1, level = 0)))
    }

    // A line that goes on with an item's text, indented less than the item, keeps two spaces when the
    // item goes up: it stays its text, never a paragraph under the list
    @Test
    fun aLineOfAnItemKeepsTwoSpacesWhenTheItemGoesUp() {
        val note = "- a\n  - b\n    - c\n  suite de c\n\nFin\n"
        assertEquals("- a\n  - b\n\nFin\n\n- c\n  suite de c\n", moved(note, item(note, 0, 2), nextTo(note, 1, after = true)))
        assertEquals("- a\n  - b\n- c\n  suite de c\n\nFin\n", moved(note, item(note, 0, 2), intoList(note, 0, 3, level = 0)))
    }

    // An item moved out leaves its children nowhere: they go with it. One outdented in its place
    // would adopt the items under it: it is not
    @Test
    fun noItemIsLeftDeeperThanItsNewParent() {
        val note = "- a\n  - b\n    - b1\n  - c\n- d\n"
        assertEquals("- a\n  - c\n- d\n  - b\n    - b1\n", moved(note, item(note, 0, 1), intoList(note, 0, 5, level = 1)))
        assertNull(noteePieceMoveEdits(note, item(note, 0, 1), intoList(note, 0, 1, level = 0)))
        assertEquals("- a\n  - b\n    - b1\n- c\n- d\n", moved(note, item(note, 0, 3), intoList(note, 0, 3, level = 0)))
    }

    // The deepest level a list reads is the eighth: an item's own items going deeper would show at
    // its level, no longer under it. Nothing is written then
    @Test
    fun anItemWhoseChildrenWouldGoPastTheDeepestLevelWritesNothing() {
        val deep = (0..7).joinToString("") { level -> "  ".repeat(level) + "- n$level\n" }
        val note = deep + "- x\n  - y\n"
        assertNull(noteePieceMoveEdits(note, item(note, 0, 8), intoList(note, 0, 8, level = 7)))
        // One level less, its child is at the deepest
        assertEquals(deep + "            - x\n              - y\n", moved(note, item(note, 0, 8), intoList(note, 0, 8, level = 6)))
        // Alone, it goes there
        val alone = deep + "- x\n"
        assertEquals(deep + "              - x\n", moved(alone, item(alone, 0, 8), intoList(alone, 0, 8, level = 7)))
    }

    // A piece never leaves its section, nor goes into one
    @Test
    fun aPieceNeverCrossesASectionsEdge() {
        val note = "- dehors\n- aussi\n\n:::details[S]\n\n- dedans\n- encore\n\nTexte\nlà\n\n:::\n"
        val container = parseNoteeBlocks(note).filterIsInstance<NoteeBlock.Container>().single()
        val inner = container.blocks.filter { it !is NoteeBlock.Blank }
        val list = inner[0].let { it.start until it.end }
        val text = inner[1].let { it.start until it.end }
        assertNull(noteePieceMoveEdits(note, item(note, 0, 1), NoteePieceLanding.IntoList(list, 1, 0)))
        assertNull(noteePieceMoveEdits(note, NoteePiece.Item(list, 1), intoList(note, 0, 1, level = 0)))
        assertNull(noteePieceMoveEdits(note, NoteePiece.Line(text, 0), nextTo(note, 1, after = false)))
        assertNull(noteePieceMoveEdits(note, item(note, 0, 1), NoteePieceLanding.NextTo(text, after = true)))
    }
}
