package com.melanoxy.noteelus.core.notee

import com.melanoxy.noteelus.core.notee.format.toggleBold
import com.melanoxy.noteelus.core.notee.format.toggleHighlight
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// What typing in a title, an item, a quote, a callout, a section title or a code body of the pane
// writes, and what their keys and menus write (docs/design/pane-editable.md, lot 6f)
class NoteePaneTextsTest {

    private fun valueOf(source: String) = NoteeShownValue(if (source == "budget") "80" else "#NOM?", isChip = source != "budget")

    // The note once the text of that kind in the block at start has from until to replaced by typed
    private fun typed(note: String, block: String, kind: NoteePaneText, from: Int, to: Int, typed: String): String? {
        val start = note.indexOf(block)
        val (written, _) = noteePaneTextEditOf(note, start, block, kind, from, to, typed, ::valueOf) ?: return null
        return note.replaceRange(start, start + block.length, written)
    }

    private fun String.with(edit: NoteeEdit?) = edit?.let { replaceRange(it.start, it.end, it.text) }

    // ---- TYPED TEXT ----

    @Test
    fun aTitleIsTypedAfterItsMarksAndKeepsItsLevel() {
        assertEquals("# Courses du jour", typed("# Courses", "# Courses", NoteePaneText.Title, 7, 7, " du jour"))
        // A # typed at the start of its text is text: the level stays
        assertEquals("# #Courses", typed("# Courses", "# Courses", NoteePaneText.Title, 0, 0, "#"))
        assertEquals("## a **b!**", typed("## a **b**", "## a **b**", NoteePaneText.Title, 3, 3, "!"))
    }

    @Test
    fun anItemIsTypedAfterItsMarkAndItsBox() {
        val list = "- [x] pain\n- lait"
        assertEquals("- [x] pains\n- lait", typed(list, list, NoteePaneText.ListItem(0), 4, 4, "s"))
        assertEquals("- [x] pain\n- laitue", typed(list, list, NoteePaneText.ListItem(1), 4, 4, "ue"))
        // A line end cannot be typed in an item: Enter has its own rule
        assertNull(typed(list, list, NoteePaneText.ListItem(1), 4, 4, "\n"))
        // A box typed at the start of an item's text stays text
        assertEquals("- \\[ \\] lait", typed("- lait", "- lait", NoteePaneText.ListItem(0), 0, 0, "[ ] "))
    }

    @Test
    fun aQuotesLineEndGetsTheMarkOfANewLine() {
        assertEquals("> a\n> b", typed("> a", "> a", NoteePaneText.Quote, 1, 1, "\nb"))
        assertEquals("x\r\n\r\n> a\r\n> b", typed("x\r\n\r\n> a", "> a", NoteePaneText.Quote, 1, 1, "\nb"))
        // A quote typed into a callout would change its kind: the burst's marks are escaped
        assertEquals("> \\[\\!tip\\]", typed("> a", "> a", NoteePaneText.Quote, 0, 1, "[!tip]"))
    }

    @Test
    fun textTypedAtTheStartOfALineGoesAfterItsMarks() {
        assertEquals("> a\n> xb", typed("> a\n> b", "> a\n> b", NoteePaneText.Quote, 2, 2, "x"))
        assertEquals("- a\n  xb", typed("- a\n  b", "- a\n  b", NoteePaneText.ListItem(0), 2, 2, "x"))
        assertEquals("```\na\nxb\n```", typed("```\na\nb\n```", "```\na\nb\n```", NoteePaneText.Code, 2, 2, "x"))
    }

    @Test
    fun twoListsOfTheSameLengthAreReadEachForItself() {
        assertEquals("ab", NoteePaneText.ListItem(0).linesOf("- ab")!!.textOf("- ab"))
        assertEquals("a", NoteePaneText.ListItem(0).linesOf("1. a")!!.textOf("1. a"))
    }

    @Test
    fun aCalloutsTitleGoesAfterItsMarkerAndItsLinesAreAQuote() {
        assertEquals("> [!tip] Sacs", typed("> [!tip]", "> [!tip]", NoteePaneText.CalloutTitle, 0, 0, "Sacs"))
        assertEquals("> [!tip]- Sacs!", typed("> [!tip]- Sacs", "> [!tip]- Sacs", NoteePaneText.CalloutTitle, 4, 4, "!"))
        assertEquals("> [!tip] T\n> ab", typed("> [!tip] T\n> a", "> [!tip] T\n> a", NoteePaneText.CalloutBody, 1, 1, "b"))
        assertEquals("> [!tip] T\n> a\n> b", typed("> [!tip] T\n> a", "> [!tip] T\n> a", NoteePaneText.CalloutBody, 1, 1, "\nb"))
    }

    @Test
    fun aSectionsTitleGetsItsBracketsAndAnEscapedClosingOne() {
        val note = ":::details[Titre]\nx\n:::"
        assertEquals(":::details[Titre\\]]\nx\n:::", typed(note, ":::details[Titre]", NoteePaneText.DetailsLabel, 5, 5, "]"))
        assertEquals(":::details[Plus]\nx\n:::", typed(":::details\nx\n:::", ":::details", NoteePaneText.DetailsLabel, 0, 0, "Plus"))
        assertEquals(":::details[Plus]{open}\nx\n:::", typed(":::details{open}\nx\n:::", ":::details{open}", NoteePaneText.DetailsLabel, 0, 0, "Plus"))
    }

    @Test
    fun aCodeBodyIsWrittenAsTypedAndAClosingFenceIsRefused() {
        val code = "```kotlin\nval a = 1\n```"
        assertEquals("```kotlin\nval a = 1    **x**\n```", typed(code, code, NoteePaneText.Code, 9, 9, "    **x**"))
        assertEquals("```kotlin\nval a = 1\n``\n```", typed(code, code, NoteePaneText.Code, 9, 9, "\n``"))
        assertNull(typed(code, code, NoteePaneText.Code, 9, 9, "\n```"))
        // A shorter run closes nothing under a longer opener
        val long = "````\na\n````"
        assertEquals("````\na\n```\n````", typed(long, long, NoteePaneText.Code, 1, 1, "\n```"))
    }

    @Test
    fun aValueIsNeverCutInto() {
        val note = "::var[B]{budget=80}\n\n# Sur \$budget"
        assertNull(typed(note, "# Sur \$budget", NoteePaneText.Title, 5, 6, ""))
        assertEquals("::var[B]{budget=80}\n\n# Sur ", typed(note, "# Sur \$budget", NoteePaneText.Title, 4, 6, ""))
    }

    // ---- KEYS ----

    @Test
    fun enterUnderAnItemWritesTheSameMarkAndAnEmptyBox() {
        assertEquals("- [x] pain\n- [ ] ", "- [x] pain".with(noteeItemAddedAfter("- [x] pain", 0, "\n")?.first))
        assertEquals("1. a\n2. \n3. b", "1. a\n3. b".with(noteeItemAddedAfter("1. a\n3. b", 0, "\n")?.first))
        assertEquals("* a\r\n  * b\r\n  * ", "* a\r\n  * b".with(noteeItemAddedAfter("* a\r\n  * b", 1, "\r\n")?.first))
        assertEquals("1) a\n2) ", "1) a".with(noteeItemAddedAfter("1) a", 0, "\n")?.first))
    }

    @Test
    fun enterAtTheStartOfAnItemWritesAnEmptyItemAboveItAndMovesItDown() {
        assertEquals("- [ ] \n- [x] pain", "- [x] pain".with(noteeItemAddedBefore("- [x] pain", 0, "\n")))
        assertEquals("1. \n2. a\n3. b", "1. a\n3. b".with(noteeItemAddedBefore("1. a\n3. b", 0, "\n")))
        assertEquals("1. a\n2. \n3. b", "1. a\n2. b".with(noteeItemAddedBefore("1. a\n2. b", 1, "\n")))
        assertEquals("* a\r\n  * \r\n  * b", "* a\r\n  * b".with(noteeItemAddedBefore("* a\r\n  * b", 1, "\r\n")))
        assertEquals("1) \n2) a", "1) a".with(noteeItemAddedBefore("1) a", 0, "\n")))
    }

    @Test
    fun enterAtTheStartOfATitleAddsAnEmptyLineAboveItAndBackspaceTakesItOut() {
        assertEquals("\n# T", "# T".with(noteeEmptyLineBefore("# T", 0)))
        assertEquals("Avant\n\n\n# T", "Avant\n\n# T".with(noteeEmptyLineBefore("Avant\n\n# T", 7)))
        assertEquals("Avant\n\n\n# T", "Avant\n# T".with(noteeEmptyLineBefore("Avant\n# T", 6)))
        assertEquals("# T", "\n# T".with(noteeEmptyLineBeforeRemoved("\n# T", 1)))
        assertEquals("Avant\n\n# T", "Avant\n\n\n# T".with(noteeEmptyLineBeforeRemoved("Avant\n\n\n# T", 8)))
        assertNull(noteeEmptyLineBeforeRemoved("Avant\n\n# T", 7))
        assertNull(noteeEmptyLineBeforeRemoved("# T", 0))
    }

    @Test
    fun anEmptyItemGoesWithItsLineEnd() {
        assertEquals("- a\n- b", "- a\n- \n- b".with(noteeItemRemoved("- a\n- \n- b", 1)))
        assertNull(noteeItemRemoved("- \n- b", 0))
    }

    @Test
    fun tabAndShiftTabMoveAnItemByTwoSpaces() {
        assertEquals("- a\n  - b", "- a\n- b".with(noteeItemIndented("- a\n- b", 1, isDeeper = true)))
        assertEquals("- a\n- b", "- a\n  - b".with(noteeItemIndented("- a\n  - b", 1, isDeeper = false)))
        // The first item has no item above to go under
        assertNull(noteeItemIndented("- a", 0, isDeeper = true))
    }

    @Test
    fun anEmptyLineBecomesAParagraphWithBlankLinesAroundIt() {
        assertEquals("- a\n\n" to 5, noteeParagraphInPlaceOf("- a\n- ", 4, 6).let { (edit, at) -> "- a\n- ".with(edit) to at })
        assertEquals("\n\n- b" to 0, noteeParagraphInPlaceOf("- \n- b", 0, 2).let { (edit, at) -> "- \n- b".with(edit) to at })
        assertEquals("# T\n\n" to 5, noteeParagraphAfter("# T", 3).let { (edit, at) -> "# T".with(edit) to at })
        assertEquals("# T\r\n\r\n\r\n\r\nFin" to 7, noteeParagraphAfter("# T\r\nFin", 3).let { (edit, at) -> "# T\r\nFin".with(edit) to at })
    }

    // ---- MENUS ----

    @Test
    fun aTitlesLevelAndACalloutsTypeRewriteOnlyTheirMarks() {
        assertEquals("### Courses", "# Courses".with(noteeTitleLevelEdit("# Courses", 3)))
        assertNull(noteeTitleLevelEdit("# Courses", 1))
        assertEquals("> [!warning] Sacs", "> [!tip] Sacs".with(noteeCalloutTypeEdit("> [!tip] Sacs", NoteeCalloutType.Warning)))
        assertEquals("> [!WARNING]", "> [!TIP]".with(noteeCalloutTypeEdit("> [!TIP]", NoteeCalloutType.Warning)))
    }

    @Test
    fun aCaptionRewritesTheAltTextOnly() {
        val line = "![Ticket](a7e2.pdf)"
        assertEquals("![Reçu](a7e2.pdf)", line.with(noteeEmbedAltEdit(line, 0, "Reçu")))
        assertEquals("![a\\]b](a7e2.pdf)", line.with(noteeEmbedAltEdit(line, 0, "a]b")))
        // A \ typed reads back as typed, even before a mark
        assertEquals("![a\\\\*b](a7e2.pdf)", line.with(noteeEmbedAltEdit(line, 0, "a\\*b")))
        assertEquals("![a](a.png) ![](b.png)", "![a](a.png) ![b](b.png)".with(noteeEmbedAltEdit("![a](a.png) ![b](b.png)", 1, "")))
    }

    @Test
    fun anEmbedGoesWithItsSpacesAndALineAloneGoesWhole() {
        assertEquals("![b](b.png)", "![a](a.png) ![b](b.png)".with(noteeEmbedRemovedEdit("![a](a.png) ![b](b.png)", 0)))
        assertEquals("![a](a.png)", "![a](a.png) ![b](b.png)".with(noteeEmbedRemovedEdit("![a](a.png) ![b](b.png)", 1)))
        assertNull(noteeEmbedRemovedEdit("![a](a.png)", 0))
        // A line alone between blocks goes with one of the blank lines around it
        val note = "a\n\n---\n\nb"
        assertEquals("a\n\nb", note.with(noteeLineRemoved(note, 3, 6)))
        assertEquals("a", "a\n\n---".with(noteeLineRemoved("a\n\n---", 3, 6)))
        assertEquals("b", "---\n\nb".with(noteeLineRemoved("---\n\nb", 0, 3)))
    }

    @Test
    fun paragraphSegmentEditsTextAboveAndBelowEmbedWithoutTouchingEmbed() {
        val block = "Lyon Part Dieu **17:22** - :hl[29/12/2026]\n![doc.pdf](doc.pdf)\nAprès le billet"
        val note = "# Billet retour\n\n$block"
        val blockStart = note.indexOf(block)
        val seg0 = NoteePaneText.ParagraphSegment(0)
        val seg1 = NoteePaneText.ParagraphSegment(1)

        // Segment indexing matches contiguous non-embed line groups
        assertEquals("Lyon Part Dieu **17:22** - :hl[29/12/2026]", seg0.linesOf(block)?.textOf(block))
        assertEquals("Après le billet", seg1.linesOf(block)?.textOf(block))
        assertNull(NoteePaneText.ParagraphSegment(2).linesOf(block))

        // Typing at the end of segment 0 extends the highlight style before the caret and preserves the embed and segment 1
        assertEquals(
            "# Billet retour\n\nLyon Part Dieu **17:22** - :hl[29/12/2026 OK]\n![doc.pdf](doc.pdf)\nAprès le billet",
            typed(note, block, seg0, 33, 33, " OK"),
        )
        // Typing at the end of segment 1 preserves segment 0 and the embed
        assertEquals(
            "# Billet retour\n\nLyon Part Dieu **17:22** - :hl[29/12/2026]\n![doc.pdf](doc.pdf)\nAprès le billet!",
            typed(note, block, seg1, 15, 15, "!"),
        )
        // Mid-segment newline stays inside the segment
        assertEquals(
            "# Billet retour\n\nLyon\nPart Dieu **17:22** - :hl[29/12/2026]\n![doc.pdf](doc.pdf)\nAprès le billet",
            typed(note, block, seg0, 4, 5, "\n"),
        )
        // Caret scoping keeps segment 0 and segment 1 separate
        assertEquals(0, noteeShownCaretIfInBlock(blockStart, block, seg0, blockStart, ::valueOf))
        assertNull(noteeShownCaretIfInBlock(blockStart, block, seg1, blockStart, ::valueOf))
        val seg1Start = blockStart + block.indexOf("Après")
        assertNull(noteeShownCaretIfInBlock(blockStart, block, seg0, seg1Start, ::valueOf))
        assertEquals(0, noteeShownCaretIfInBlock(blockStart, block, seg1, seg1Start, ::valueOf))

        // Formatting works on segment 0 without touching the embed
        val bolded = noteePaneFormatEditOf(
            note = note,
            start = blockStart,
            block = block,
            kind = seg0,
            shown = androidx.compose.ui.text.TextRange(0, 4),
            format = { it.toggleBold() },
            valueOf = ::valueOf,
        )
        assertEquals(
            "**Lyon** Part Dieu **17:22** - :hl[29/12/2026]\n![doc.pdf](doc.pdf)\nAprès le billet",
            bolded?.block,
        )

        // Raw slices stay inline for single-line segment 0 and populate blockRaw for multi-line
        val singleSlice = noteePaneTextRawSlices(block, seg0, 0, 33, ::valueOf)
        assertEquals("Lyon Part Dieu **17:22** - :hl[29/12/2026]", singleSlice?.inlineRaw)
        assertNull(singleSlice?.blockRaw)
        val multiBlock = "Ligne 1\nLigne 2\n![doc.pdf](doc.pdf)"
        val multiSlice = noteePaneTextRawSlices(multiBlock, seg0, 0, 15, ::valueOf)
        assertEquals("Ligne 1\nLigne 2", multiSlice?.inlineRaw)
        assertEquals("Ligne 1\nLigne 2", multiSlice?.blockRaw)
    }

    @Test
    fun rawInlinePasteAndCalloutOrSegmentDeletesStayIntact() {
        // A1: Pasting formatted inline text over a single word keeps everything on one line
        val para = "Arrive at 16:00 today"
        val pStart = para.indexOf("16:00")
        assertEquals(
            "Arrive at **17:22** today",
            noteePaneSelectionReplace(para, pStart, pStart + 5, "**17:22**", isRawNotee = true, valueOf = ::valueOf)?.first,
        )
        val heading = "# Billet aller Lyon"
        val hStart = heading.indexOf("aller")
        assertEquals(
            "# Billet **retour** Lyon",
            noteePaneSelectionReplace(heading, hStart, hStart + 5, "**retour**", isRawNotee = true, valueOf = ::valueOf)?.first,
        )
        val list = "- Buy milk today"
        val lStart = list.indexOf("milk")
        assertEquals(
            "- Buy **oatmilk** today",
            noteePaneSelectionReplace(list, lStart, lStart + 4, "**oatmilk**", isRawNotee = true, valueOf = ::valueOf)?.first,
        )
        val quote = "> Stay calm now"
        val qStart = quote.indexOf("calm")
        assertEquals(
            "> Stay **strong** now",
            noteePaneSelectionReplace(quote, qStart, qStart + 4, "**strong**", isRawNotee = true, valueOf = ::valueOf)?.first,
        )

        // A5: Deleting Callout title leaves '> [!tip]\n> Body' intact (never '> [!tip] > Body')
        val callout = "> [!tip] Title\n> Body"
        val tStart = callout.indexOf("Title")
        assertEquals(
            "> [!tip]\n> Body",
            noteePaneSelectionReplace(callout, tStart, tStart + 5, "", isRawNotee = false, valueOf = ::valueOf)?.first,
        )
        // A5: Copying & deleting bold word inside Callout and ParagraphSegment keeps balanced '**'
        val boldCallout = "> [!tip] Watch **out**\n> Body"
        val bcFrom = boldCallout.indexOf("out")
        assertEquals(
            "**out**",
            noteePaneSelectionRawSlices(boldCallout, bcFrom, bcFrom + 5, ::valueOf)?.inlineRaw,
        )
        assertEquals(
            "> [!tip] Watch \n> Body",
            noteePaneSelectionReplace(boldCallout, bcFrom, bcFrom + 5, "", isRawNotee = false, valueOf = ::valueOf)?.first,
        )
        val segNote = "Billet **retour** aujourd'hui\n![billet.pdf](billet.pdf)"
        val sFrom = segNote.indexOf("retour")
        assertEquals(
            "**retour**",
            noteePaneSelectionRawSlices(segNote, sFrom, sFrom + 8, ::valueOf)?.inlineRaw,
        )
        assertEquals(
            "Billet  aujourd'hui\n![billet.pdf](billet.pdf)",
            noteePaneSelectionReplace(segNote, sFrom, sFrom + 8, "", isRawNotee = false, valueOf = ::valueOf)?.first,
        )
    }

    @Test
    fun selectionFormatEditFormatsMultipleBlocksAndParagraphSegments() {
        val note = "# Billet retour\n\nLyon **17:22** ok\n![doc.pdf](doc.pdf)"
        val from = note.indexOf("retour")
        val to = note.indexOf("ok") + 2
        val (formatted, range) = assertNotNull(
            noteePaneSelectionFormatEdit(
                note = note,
                minSource = from,
                maxSource = to,
                format = com.melanoxy.noteelus.core.notee.format.TextAndSelection::toggleHighlight,
                valueOf = ::valueOf,
            ),
        )
        assertTrue(formatted.contains("# Billet :hl[retour]"), formatted)
        assertTrue(formatted.contains(":hl[Lyon **17:22** ok]"), formatted)
        assertTrue(formatted.endsWith("\n![doc.pdf](doc.pdf)"), formatted)
        assertTrue(range.first == from && range.second > to, "Unexpected range $range")
    }

    @Test
    fun emptyCodeFenceAcceptsTypedLine() {
        val empty = "```\n```"
        assertEquals(
            "```\nval x = 1\n```",
            typed(empty, empty, NoteePaneText.Code, 0, 0, "val x = 1"),
        )
    }
}
