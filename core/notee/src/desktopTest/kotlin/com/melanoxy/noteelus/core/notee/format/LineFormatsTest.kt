package com.melanoxy.noteelus.core.notee.format

import androidx.compose.ui.text.TextRange
import kotlin.test.Test
import kotlin.test.assertEquals

class LineFormatsTest {

    // Parses a test string with « » for selection or ‸ for cursor into a TextAndSelection
    private fun parseState(marked: String): TextAndSelection {
        val caret = marked.indexOf('‸')
        if (caret >= 0) {
            val text = marked.removeRange(caret, caret + 1)
            return TextAndSelection(text, TextRange(caret, caret))
        }
        val start = marked.indexOf('«')
        val end = marked.indexOf('»')
        if (start >= 0 && end >= 0) {
            return if (start < end) {
                val text = marked.substring(0, start) + marked.substring(start + 1, end) + marked.substring(end + 1)
                TextAndSelection(text, TextRange(start, end - 1))
            } else {
                // Reversed selection: » is before « in marked
                val text = marked.substring(0, end) + marked.substring(end + 1, start) + marked.substring(start + 1)
                TextAndSelection(text, TextRange(start - 1, end))
            }
        }
        return TextAndSelection(marked, TextRange(0, 0))
    }

    // Formats a TextAndSelection with « » or ‸ for easy visual comparison in test failures
    private fun TextAndSelection.toMarkedString(): String {
        return if (selection.collapsed) {
            val pos = selection.start.coerceIn(0, text.length)
            text.substring(0, pos) + "‸" + text.substring(pos)
        } else {
            val s = minOf(selection.start, selection.end).coerceIn(0, text.length)
            val e = maxOf(selection.start, selection.end).coerceIn(0, text.length)
            text.substring(0, s) + "«" + text.substring(s, e) + "»" + text.substring(e)
        }
    }

    private fun assertFormat(
        before: String,
        expected: String,
        transform: (TextAndSelection) -> TextAndSelection,
    ) {
        val initial = parseState(before)
        val result = transform(initial)
        val expectedState = parseState(expected)
        assertEquals(
            expectedState.toMarkedString(),
            result.toMarkedString(),
            "Transform failed on input:\n$before",
        )
        assertEquals(expectedState.text, result.text, "Text mismatch")
        assertEquals(expectedState.selection, result.selection, "Selection mismatch")
    }

    private fun assertToggleBack(
        before: String,
        transform: (TextAndSelection) -> TextAndSelection,
    ) {
        val initial = parseState(before)
        val intermediate = transform(initial)
        val back = transform(intermediate)
        assertEquals(
            initial.toMarkedString(),
            back.toMarkedString(),
            "Double-toggle did not restore original state on:\n$before",
        )
        assertEquals(initial.text, back.text, "Text mismatch on double-toggle")
        assertEquals(
            TextRange(minOf(initial.selection.start, initial.selection.end), maxOf(initial.selection.start, initial.selection.end)),
            back.selection,
            "Selection mismatch on double-toggle",
        )
    }

    // =========================================================================
    // Heading tests
    // =========================================================================

    @Test
    fun headingCursorAtStartOfLine() {
        assertFormat("‸hello", "# ‸hello") { it.setHeading(1) }
        assertToggleBack("‸hello") { it.setHeading(1) }
    }

    @Test
    fun headingCursorInWord() {
        assertFormat("he‸llo", "# he‸llo") { it.setHeading(1) }
        assertToggleBack("he‸llo") { it.setHeading(1) }
    }

    @Test
    fun headingCursorOutsideWord() {
        assertFormat("hello ‸world", "# hello ‸world") { it.setHeading(1) }
        assertToggleBack("hello ‸world") { it.setHeading(1) }
    }

    @Test
    fun headingEmptyNote() {
        assertFormat("‸", "# ‸") { it.setHeading(1) }
        assertToggleBack("‸") { it.setHeading(1) }
    }

    @Test
    fun headingCursorAtVeryEnd() {
        assertFormat("hello‸", "# hello‸") { it.setHeading(1) }
        assertToggleBack("hello‸") { it.setHeading(1) }
    }

    @Test
    fun headingWithSelection() {
        assertFormat("«hello»", "# «hello»") { it.setHeading(1) }
        assertToggleBack("«hello»") { it.setHeading(1) }
    }

    @Test
    fun headingWithReversedSelection() {
        // »hello« represents backwards selection (start 5, end 0)
        assertFormat("»hello«", "# «hello»") { it.setHeading(1) }
    }

    @Test
    fun headingEmojiNextToWord() {
        assertFormat("🚀‸word", "# 🚀‸word") { it.setHeading(1) }
        assertToggleBack("🚀‸word") { it.setHeading(1) }
        assertFormat("«🚀word»", "# «🚀word»") { it.setHeading(1) }
        assertToggleBack("«🚀word»") { it.setHeading(1) }
    }

    @Test
    fun headingPreservesCrLf() {
        assertFormat("line 1\r\nline 2‸", "line 1\r\n# line 2‸") { it.setHeading(1) }
        assertToggleBack("line 1\r\nline 2‸") { it.setHeading(1) }
    }

    @Test
    fun headingLevels123AndNormal() {
        assertFormat("‸title", "# ‸title") { it.setHeading(1) }
        assertFormat("‸title", "## ‸title") { it.setHeading(2) }
        assertFormat("‸title", "### ‸title") { it.setHeading(3) }

        // Level 0 removes heading
        assertFormat("# ‸title", "‸title") { it.setHeading(0) }
        assertFormat("## ‸title", "‸title") { it.setHeading(0) }
        assertFormat("### ‸title", "‸title") { it.setHeading(0) }
    }

    @Test
    fun headingReplacesDifferentLevel() {
        assertFormat("# ‸title", "## ‸title") { it.setHeading(2) }
        assertFormat("## ‸title", "### ‸title") { it.setHeading(3) }
        assertFormat("### ‸title", "# ‸title") { it.setHeading(1) }
    }

    @Test
    fun headingDoesNotTouchListOrTaskLines() {
        assertFormat("- ‸item", "- ‸item") { it.setHeading(1) }
        assertFormat("* ‸item", "* ‸item") { it.setHeading(1) }
        assertFormat("1. ‸item", "1. ‸item") { it.setHeading(1) }
        assertFormat("1) ‸item", "1) ‸item") { it.setHeading(1) }
        assertFormat("- [ ] ‸item", "- [ ] ‸item") { it.setHeading(1) }
        assertFormat("- [x] ‸item", "- [x] ‸item") { it.setHeading(1) }
        assertFormat("  - ‸item", "  - ‸item") { it.setHeading(1) }
        assertFormat("  - [ ] ‸item", "  - [ ] ‸item") { it.setHeading(1) }
    }

    @Test
    fun headingSeveralLinesAllGetLevelUnlessAllAlreadyHaveIt() {
        // Multi-line: neither has heading -> all get level 1
        assertFormat("«line 1\nline 2»", "# «line 1\n# line 2»") { it.setHeading(1) }

        // Multi-line: all non-list lines already have level 1 -> all go to normal
        assertFormat("«# line 1\n# line 2»", "«line 1\nline 2»") { it.setHeading(1) }

        // Multi-line: mixed levels (one has level 1, one has level 2) -> all get level 1
        assertFormat("«# line 1\n## line 2»", "«# line 1\n# line 2»") { it.setHeading(1) }

        // Multi-line: with list line in between -> list line untouched
        assertFormat("«line 1\n- item\nline 2»", "# «line 1\n- item\n# line 2»") { it.setHeading(1) }

        // Multi-line: all non-list have level 1, list in between -> non-list go to normal
        assertFormat("«# line 1\n- item\n# line 2»", "«line 1\n- item\nline 2»") { it.setHeading(1) }
    }

    @Test
    fun headingPreservesBOM() {
        assertFormat("\uFEFF‸hello", "\uFEFF# ‸hello") { it.setHeading(1) }
        assertToggleBack("\uFEFF‸hello") { it.setHeading(1) }
    }

    // =========================================================================
    // Quote tests
    // =========================================================================

    @Test
    fun quoteCursorAtStartOfLine() {
        assertFormat("‸hello", "> ‸hello") { it.toggleQuote() }
        assertToggleBack("‸hello") { it.toggleQuote() }
    }

    @Test
    fun quoteCursorInWord() {
        assertFormat("he‸llo", "> he‸llo") { it.toggleQuote() }
        assertToggleBack("he‸llo") { it.toggleQuote() }
    }

    @Test
    fun quoteCursorOutsideWord() {
        assertFormat("hello ‸world", "> hello ‸world") { it.toggleQuote() }
        assertToggleBack("hello ‸world") { it.toggleQuote() }
    }

    @Test
    fun quoteEmptyNote() {
        // Empty line gets > alone with no space
        assertFormat("‸", ">‸") { it.toggleQuote() }
        assertToggleBack("‸") { it.toggleQuote() }
    }

    @Test
    fun quoteCursorAtVeryEnd() {
        assertFormat("hello‸", "> hello‸") { it.toggleQuote() }
        assertToggleBack("hello‸") { it.toggleQuote() }
    }

    @Test
    fun quoteWithSelection() {
        assertFormat("«hello»", "> «hello»") { it.toggleQuote() }
        assertToggleBack("«hello»") { it.toggleQuote() }
    }

    @Test
    fun quoteWithReversedSelection() {
        assertFormat("»hello«", "> «hello»") { it.toggleQuote() }
    }

    @Test
    fun quoteEmojiNextToWord() {
        assertFormat("🚀‸word", "> 🚀‸word") { it.toggleQuote() }
        assertToggleBack("🚀‸word") { it.toggleQuote() }
        assertFormat("«🚀word»", "> «🚀word»") { it.toggleQuote() }
        assertToggleBack("«🚀word»") { it.toggleQuote() }
    }

    @Test
    fun quotePreservesCrLf() {
        assertFormat("line 1\r\nline 2‸", "line 1\r\n> line 2‸") { it.toggleQuote() }
        assertToggleBack("line 1\r\nline 2‸") { it.toggleQuote() }
    }

    @Test
    fun quoteSeveralLines() {
        assertFormat("«line 1\nline 2»", "> «line 1\n> line 2»") { it.toggleQuote() }
        assertToggleBack("«line 1\nline 2»") { it.toggleQuote() }
    }

    @Test
    fun quoteSeveralLinesWithEmptyLine() {
        // Empty lines get > alone so block stays intact
        val input = "«line 1\n\nline 2»"
        val expected = "> «line 1\n>\n> line 2»"
        assertFormat(input, expected) { it.toggleQuote() }
        assertToggleBack(input) { it.toggleQuote() }
    }

    @Test
    fun quotePartialQuoteMultiLine() {
        // If not all touched lines start with >, add > to the ones that lack it
        val input = "«> line 1\nline 2»"
        val expected = "«> line 1\n> line 2»"
        assertFormat(input, expected) { it.toggleQuote() }

        // Second press removes > from all
        assertFormat(expected, "«line 1\nline 2»") { it.toggleQuote() }
    }

    @Test
    fun quoteRemovesQuoteWithoutSpace() {
        assertFormat(">‸hello", "‸hello") { it.toggleQuote() }
        assertFormat(">> ‸hello", "> ‸hello") { it.toggleQuote() }
    }

    @Test
    fun quotePreservesBOM() {
        assertFormat("\uFEFF‸hello", "\uFEFF> ‸hello") { it.toggleQuote() }
        assertToggleBack("\uFEFF‸hello") { it.toggleQuote() }
    }

    // =========================================================================
    // Checkbox tests
    // =========================================================================

    @Test
    fun checkboxCursorAtStartOfLine() {
        assertFormat("‸hello", "- [ ] ‸hello") { it.toggleCheckbox() }
        assertToggleBack("‸hello") { it.toggleCheckbox() }
    }

    @Test
    fun checkboxCursorInWord() {
        assertFormat("he‸llo", "- [ ] he‸llo") { it.toggleCheckbox() }
        assertToggleBack("he‸llo") { it.toggleCheckbox() }
    }

    @Test
    fun checkboxCursorOutsideWord() {
        assertFormat("hello ‸world", "- [ ] hello ‸world") { it.toggleCheckbox() }
        assertToggleBack("hello ‸world") { it.toggleCheckbox() }
    }

    @Test
    fun checkboxEmptyNote() {
        assertFormat("‸", "- [ ] ‸") { it.toggleCheckbox() }
        assertToggleBack("‸") { it.toggleCheckbox() }
    }

    @Test
    fun checkboxCursorAtVeryEnd() {
        assertFormat("hello‸", "- [ ] hello‸") { it.toggleCheckbox() }
        assertToggleBack("hello‸") { it.toggleCheckbox() }
    }

    @Test
    fun checkboxWithSelection() {
        assertFormat("«hello»", "- [ ] «hello»") { it.toggleCheckbox() }
        assertToggleBack("«hello»") { it.toggleCheckbox() }
    }

    @Test
    fun checkboxWithReversedSelection() {
        assertFormat("»hello«", "- [ ] «hello»") { it.toggleCheckbox() }
    }

    @Test
    fun checkboxEmojiNextToWord() {
        assertFormat("🚀‸word", "- [ ] 🚀‸word") { it.toggleCheckbox() }
        assertToggleBack("🚀‸word") { it.toggleCheckbox() }
        assertFormat("«🚀word»", "- [ ] «🚀word»") { it.toggleCheckbox() }
        assertToggleBack("«🚀word»") { it.toggleCheckbox() }
    }

    @Test
    fun checkboxPreservesCrLf() {
        assertFormat("line 1\r\nline 2‸", "line 1\r\n- [ ] line 2‸") { it.toggleCheckbox() }
        assertToggleBack("line 1\r\nline 2‸") { it.toggleCheckbox() }
    }

    @Test
    fun checkboxRemovesExistingBox() {
        assertFormat("- [ ] ‸hello", "‸hello") { it.toggleCheckbox() }
        assertFormat("- [x] ‸hello", "‸hello") { it.toggleCheckbox() }
        assertFormat("- [X] ‸hello", "‸hello") { it.toggleCheckbox() }
    }

    @Test
    fun checkboxTransformsBulletListLine() {
        // - text becomes - [ ] text (does not get a second dash)
        assertFormat("- ‸hello", "- [ ] ‸hello") { it.toggleCheckbox() }
    }

    @Test
    fun checkboxKeepsIndentation() {
        assertFormat("  ‸hello", "  - [ ] ‸hello") { it.toggleCheckbox() }
        assertToggleBack("  ‸hello") { it.toggleCheckbox() }

        assertFormat("  - ‸hello", "  - [ ] ‸hello") { it.toggleCheckbox() }
        assertFormat("  - [ ] ‸hello", "  ‸hello") { it.toggleCheckbox() }
        assertFormat("  - [x] ‸hello", "  ‸hello") { it.toggleCheckbox() }
    }

    @Test
    fun checkboxSeveralLinesEmptyLinesStayEmpty() {
        val input = "«line 1\n\nline 2»"
        val expected = "- [ ] «line 1\n\n- [ ] line 2»"
        assertFormat(input, expected) { it.toggleCheckbox() }
        assertToggleBack(input) { it.toggleCheckbox() }
    }

    @Test
    fun checkboxSeveralLinesPartialBoxes() {
        // If not all non-empty lines have a box, add to ones that lack it
        val input = "«- [ ] line 1\nline 2»"
        val expected = "«- [ ] line 1\n- [ ] line 2»"
        assertFormat(input, expected) { it.toggleCheckbox() }

        // Second press removes boxes from all non-empty lines
        assertFormat(expected, "«line 1\nline 2»") { it.toggleCheckbox() }
    }

    @Test
    fun checkboxSeveralLinesIndented() {
        val input = "«  line 1\n    - line 2»"
        val expected = "«  - [ ] line 1\n    - [ ] line 2»"
        assertFormat(input, expected) { it.toggleCheckbox() }
        assertFormat(expected, "«  line 1\n    line 2»") { it.toggleCheckbox() }
    }

    @Test
    fun checkboxPreservesBOM() {
        assertFormat("\uFEFF‸hello", "\uFEFF- [ ] ‸hello") { it.toggleCheckbox() }
        assertToggleBack("\uFEFF‸hello") { it.toggleCheckbox() }
    }

    // =========================================================================
    // Multi-edit selection mapping & Quoted line format tests
    // =========================================================================

    @Test
    fun mapOffsetInsideRemovedRangeAcrossMultipleEdits() {
        // text "> a\n> b", selection 0..5 (ends inside second "> "), toggleQuote
        val initial = TextAndSelection("> a\n> b", TextRange(0, 5))
        val result = initial.toggleQuote()
        assertEquals("a\nb", result.text)
        assertEquals(TextRange(0, 2), result.selection)
    }

    @Test
    fun headingOnQuotedLine() {
        assertFormat("> ‸x", "> # ‸x") { it.setHeading(1) }
        assertToggleBack("> ‸x") { it.setHeading(1) }
    }

    @Test
    fun checkboxOnQuotedLine() {
        assertFormat("> ‸x", "> - [ ] ‸x") { it.toggleCheckbox() }
        assertToggleBack("> ‸x") { it.toggleCheckbox() }
    }

    @Test
    fun headingDoesNotTouchQuotedTaskLine() {
        assertFormat("> - [ ] ‸task", "> - [ ] ‸task") { it.setHeading(2) }
    }

    @Test
    fun quoteRemovesQuoteFromQuotedHeading() {
        assertFormat("> ‸# Title", "‸# Title") { it.toggleQuote() }
    }
}
