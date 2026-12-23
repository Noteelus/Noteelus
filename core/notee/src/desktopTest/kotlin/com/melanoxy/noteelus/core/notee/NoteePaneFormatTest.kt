package com.melanoxy.noteelus.core.notee

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.core.notee.format.TextAndSelection
import com.melanoxy.noteelus.core.notee.format.TextColor
import com.melanoxy.noteelus.core.notee.format.clearFormatting
import com.melanoxy.noteelus.core.notee.format.toggleBold
import com.melanoxy.noteelus.core.notee.format.toggleHighlight
import com.melanoxy.noteelus.core.notee.format.toggleItalic
import com.melanoxy.noteelus.core.notee.format.toggleStrikethrough
import com.melanoxy.noteelus.core.notee.format.toggleTextColor
import com.melanoxy.noteelus.core.notee.format.toggleUnderline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// What the toolbar's functions write into a text of the pane for a selection of what it shows
// (docs/design/pane-editable.md, lot 6k)
class NoteePaneFormatTest {

    private fun valueOf(source: String) = NoteeShownValue(if (source == "budget") "80" else "#NOM?", isChip = source != "budget")

    // The note once the function ran on the selection of what the block of that kind shows
    private fun formatted(
        note: String, block: String, kind: NoteePaneText?, shown: TextRange, function: (TextAndSelection) -> TextAndSelection,
    ): String? {
        val start = note.indexOf(block)
        val (written, _) = noteePaneFormatEditOf(note, start, block, kind, shown, function, ::valueOf) ?: return null
        return note.replaceRange(start, start + block.length, written)
    }

    private fun paragraph(text: String, shown: TextRange, function: (TextAndSelection) -> TextAndSelection) =
        formatted(text, text, kind = null, shown, function)

    @Test
    fun eachMarkGoesAroundTheSelectionAsTheEditorWritesIt() {
        val bold = TextAndSelection::toggleBold
        assertEquals("a **beta** c", paragraph("a beta c", TextRange(2, 6), bold))
        assertEquals("a *beta* c", paragraph("a beta c", TextRange(2, 6), TextAndSelection::toggleItalic))
        assertEquals("a :u[beta] c", paragraph("a beta c", TextRange(2, 6), TextAndSelection::toggleUnderline))
        assertEquals("a ~~beta~~ c", paragraph("a beta c", TextRange(2, 6), TextAndSelection::toggleStrikethrough))
        assertEquals("a :hl[beta] c", paragraph("a beta c", TextRange(2, 6), TextAndSelection::toggleHighlight))
        assertEquals("a :red[beta] c", paragraph("a beta c", TextRange(2, 6)) { it.toggleTextColor(TextColor.Red) })
        // A selection backwards is the same selection
        assertEquals("a **beta** c", paragraph("a beta c", TextRange(6, 2), bold))
        // The same mark again takes it out: the selection of the shown text is inside the marks
        assertEquals("a beta c", paragraph("a **beta** c", TextRange(2, 6), bold))
        assertEquals("a beta c", paragraph("a **beta** c", TextRange(2, 6), TextAndSelection::clearFormatting))
    }

    @Test
    fun aCaretActsOnTheWordItTouches() {
        val bold = TextAndSelection::toggleBold
        assertEquals("**alpha** beta", paragraph("alpha beta", TextRange(3), bold))
        // At the end of a bold word, inside its marks or after them as the pane shows it
        assertEquals("a b", paragraph("a **b**", TextRange(3), bold))
        assertEquals("a b", paragraph("a **b**", TextRange(2), bold))
        // A caret by no word writes nothing: the editor's empty pair would never show in the pane
        assertNull(paragraph("a  b", TextRange(2), bold))
    }

    @Test
    fun aValueOrAChipCutByTheSelectionIsTakenWhole() {
        val bold = TextAndSelection::toggleBold
        // « Sur 80 € »: the 0 alone, a caret after the value, the value and the €
        assertEquals("Sur **\$budget** €", paragraph("Sur \$budget €", TextRange(5, 6), bold))
        assertEquals("Sur **\$budget** €", paragraph("Sur \$budget €", TextRange(6), bold))
        assertEquals("Sur **\$budget €**", paragraph("Sur \$budget €", TextRange(4, 8), bold))
        assertEquals("**\${budget * 2}**", paragraph("\${budget * 2}", TextRange(1), bold))
    }

    // The editor's result for that range of the note, or nothing when the pane would show other text
    private fun editorOrNothing(note: String, range: TextRange, shown: String, function: (TextAndSelection) -> TextAndSelection): String? =
        function(TextAndSelection(note, range)).text.takeIf { parseNoteeInline(it).text == shown && it != note }

    @Test
    fun aSelectionOverTwoStylesGivesWhatTheEditorGivesForItsRange() {
        // « a b c d »: c and d, from inside the bold until after it
        val note = "a **b c** d"
        val italic = TextAndSelection::toggleItalic
        assertEquals(editorOrNothing(note, TextRange(6, 11), "a b c d", italic), paragraph(note, TextRange(4, 7), italic))
        // Nested: italic inside bold, then bold on the italic word inside the bold
        assertEquals("**a *b* c**", paragraph("**a b c**", TextRange(2, 3), italic))
        // Bold on that word, already bold by the bold around it: the bold leaves the word, closed
        // before its italic and opened again after it, in the editor as in the pane
        val nested = "**a *b* c**"
        val bold = TextAndSelection::toggleBold
        assertEquals("**a** *b* **c**", editorOrNothing(nested, TextRange(5, 6), "a b c", bold))
        assertEquals("**a** *b* **c**", paragraph(nested, TextRange(2, 3), bold))
        // A colour asked inside that colour: the colour leaves the word
        val red = { text: TextAndSelection -> text.toggleTextColor(TextColor.Red) }
        assertEquals(":red[a] b :red[c]", paragraph(":red[a b c]", TextRange(2, 3), red))
    }

    // Each mark asked on a word inside a span of it: the mark leaves the word, the same in the pane as
    // in the editor
    @Test
    fun eachMarkInsideItsSpanLeavesTheWordAsInTheEditor() {
        val marks = listOf<Triple<String, String, (TextAndSelection) -> TextAndSelection>>(
            Triple("**", "**", TextAndSelection::toggleBold),
            Triple("*", "*", TextAndSelection::toggleItalic),
            Triple("~~", "~~", TextAndSelection::toggleStrikethrough),
            Triple(":u[", "]", TextAndSelection::toggleUnderline),
            Triple(":hl[", "]", TextAndSelection::toggleHighlight),
            Triple(":red[", "]") { it.toggleTextColor(TextColor.Red) },
        )
        for ((open, close, function) in marks) {
            val note = "${open}Été café 😀 noël$close"
            val split = "${open}Été$close café ${open}😀 noël$close"
            assertEquals(split, paragraph(note, TextRange(4, 8), function), "the pane on $note")
            assertEquals(split, editorOrNothing(note, TextRange(open.length + 4, open.length + 8), "Été café 😀 noël", function), "the editor on $note")
        }
    }

    @Test
    fun theMarksOfABlockStayAndTheFunctionSeesOnlyItsText() {
        assertEquals("# **Courses**", formatted("# Courses", "# Courses", NoteePaneText.Title, TextRange(0, 7), TextAndSelection::toggleBold))
        // Clear takes out the bold, never the # of the title nor the > of the quote
        assertEquals("# Courses", formatted("# **Courses**", "# **Courses**", NoteePaneText.Title, TextRange(0, 7), TextAndSelection::clearFormatting))
        assertEquals("> a", formatted("> *a*", "> *a*", NoteePaneText.Quote, TextRange(0, 1), TextAndSelection::clearFormatting))
        // Every line of a quote the selection runs over, each after its >
        assertEquals("> *a*\n> *b*", formatted("> a\n> b", "> a\n> b", NoteePaneText.Quote, TextRange(0, 3), TextAndSelection::toggleItalic))
        val list = "- a\n- [ ] b"
        assertEquals("- a\n- [ ] **b**", formatted(list, list, NoteePaneText.ListItem(1), TextRange(0, 1), TextAndSelection::toggleBold))
        val callout = "> [!tip] Sacs\n> pain"
        assertEquals("> [!tip] **Sacs**\n> pain", formatted(callout, callout, NoteePaneText.CalloutTitle, TextRange(0, 4), TextAndSelection::toggleBold))
        assertEquals("> [!tip] Sacs\n> *pain*", formatted(callout, callout, NoteePaneText.CalloutBody, TextRange(0, 4), TextAndSelection::toggleItalic))
        val section = ":::details[Plus]\nx\n:::"
        assertEquals(":::details[**Plus**]\nx\n:::", formatted(section, ":::details[Plus]", NoteePaneText.DetailsLabel, TextRange(0, 4), TextAndSelection::toggleBold))
    }

    // Marks around what starts a block: once they go, the line would open that block, a quote, a
    // callout or a fence that runs to the end of the note. The text shown is the same, so only the
    // blocks read again refuse it
    @Test
    fun nothingIsWrittenThatTheNoteWouldReadAsAnotherBlock() {
        val clear = TextAndSelection::clearFormatting
        assertNull(paragraph("**>** a", TextRange(0, 3), clear))
        assertNull(paragraph("*```*{", TextRange(0, 4), clear))
        // A quote would become a callout
        assertNull(formatted("> **[!tip]**", "> **[!tip]**", NoteePaneText.Quote, TextRange(0, 6), clear))
    }

    @Test
    fun codeIsNeverFormatted() {
        val code = "```\nabc\n```"
        assertNull(formatted(code, code, NoteePaneText.Code, TextRange(0, 3), TextAndSelection::toggleBold))
    }

    @Test
    fun aCellIsFormattedInItsOwnText() {
        val bold = TextAndSelection::toggleBold
        assertEquals(TextAndSelection("**Total**", TextRange(2, 7)), noteeFormattedCellOf("Total", TextRange(0, 5), bold))
        assertEquals("**Total**", noteeFormattedCellOf("Total", TextRange(2), bold)?.text)
        assertEquals("**\$prix** x", noteeFormattedCellOf("\$prix x", TextRange(2), bold)?.text)
        assertEquals("**\$prix x**", noteeFormattedCellOf("\$prix x", TextRange(2, 7), bold)?.text)
        // A formula, a number the formulas add up, a caret by no word
        assertNull(noteeFormattedCellOf("=qté * prix", TextRange(1, 4), bold))
        assertNull(noteeFormattedCellOf("12", TextRange(0, 2), bold))
        assertNull(noteeFormattedCellOf("a  b", TextRange(2), bold))
    }

    @Test
    fun aHeaderOrATableLineKeepsTheNameFormulasReadItBy() {
        assertTrue(noteeFormatKeepsTheName(NOTEE_HEADER_ROW, "Prix", "**Prix**"))
        assertFalse(noteeFormatKeepsTheName(NOTEE_HEADER_ROW, "Prix", ":red[Prix]"))
        assertFalse(noteeFormatKeepsTheName(NOTEE_CAPTION_ROW, "t", ":u[t]"))
        assertTrue(noteeFormatKeepsTheName(0, "a", ":red[a]"))
    }
}
