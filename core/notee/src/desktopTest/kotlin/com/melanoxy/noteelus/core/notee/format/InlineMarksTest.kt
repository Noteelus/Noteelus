package com.melanoxy.noteelus.core.notee.format

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.core.notee.NoteeColor
import com.melanoxy.noteelus.core.notee.NoteeSpan
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Tests for the toolbar's inline mark buttons: bold, italic, strikethrough, underline,
// text color, and highlight.
class InlineMarksTest {

    // Parses a test string where '‸' is a collapsed cursor, '«' and '»' is a forward selection,
    // and '»' before '«' is a reversed selection.
    private fun parse(marked: String): TextAndSelection {
        if ("‸" in marked) {
            val index = marked.indexOf('‸')
            val clean = marked.removeRange(index, index + 1)
            return TextAndSelection(clean, TextRange(index))
        }
        val open = marked.indexOf('«')
        val close = marked.indexOf('»')
        if (open != -1 && close != -1) {
            return if (open < close) {
                val clean = marked.removeRange(close, close + 1).removeRange(open, open + 1)
                TextAndSelection(clean, TextRange(open, close - 1))
            } else {
                val clean = marked.removeRange(open, open + 1).removeRange(close, close + 1)
                TextAndSelection(clean, TextRange(open - 1, close))
            }
        }
        return TextAndSelection(marked, TextRange(marked.length))
    }

    // Formats a TextAndSelection back into a marked string for readable assertions.
    private fun format(target: TextAndSelection): String {
        val text = target.text
        val sel = target.selection
        return if (sel.collapsed) {
            text.substring(0, sel.start) + "‸" + text.substring(sel.start)
        } else if (sel.start <= sel.end) {
            text.substring(0, sel.start) + "«" + text.substring(sel.start, sel.end) + "»" + text.substring(sel.end)
        } else {
            text.substring(0, sel.end) + "»" + text.substring(sel.end, sel.start) + "«" + text.substring(sel.start)
        }
    }

    // Asserts that applying the button to 'before' produces 'after', and a second press
    // returns to 'expectedSecondPress' (or 'before' normalized).
    private fun assertToggles(
        button: (TextAndSelection) -> TextAndSelection,
        before: String,
        after: String,
        expectedSecondPress: String = before.replace("»", "«").let { s ->
            // Normalize reversed selection in expected result
            if (s.indexOf('«') != -1 && s.indexOf('«') != s.lastIndexOf('«')) {
                val first = s.indexOf('«')
                val second = s.lastIndexOf('«')
                s.substring(0, first) + "«" + s.substring(first + 1, second) + "»" + s.substring(second + 1)
            } else s
        }
    ) {
        val initial = parse(before)
        val firstPress = button(initial)
        assertEquals(after, format(firstPress), "First press failed for: $before")
        val secondPress = button(firstPress)
        assertEquals(expectedSecondPress, format(secondPress), "Second press failed for: $after")
    }

    // =========================================================================
    // 1. BOLD
    // =========================================================================

    @Test
    fun boldWithSelection() {
        assertToggles(TextAndSelection::toggleBold, "a «word» here", "a **«word»** here")
    }

    @Test
    fun boldWithCursorInWord() {
        assertToggles(TextAndSelection::toggleBold, "a wo‸rd here", "a **wo‸rd** here")
    }

    @Test
    fun boldWithCursorOutsideWord() {
        assertToggles(TextAndSelection::toggleBold, "hello ‸ world", "hello **‸** world")
    }

    @Test
    fun boldOnSeveralLines() {
        assertToggles(
            TextAndSelection::toggleBold,
            "«first line\nsecond line»",
            "«**first line**\n**second line**»"
        )
    }

    @Test
    fun boldPreservesCrLfLineEndings() {
        assertToggles(
            TextAndSelection::toggleBold,
            "«first line\r\nsecond line»",
            "«**first line**\r\n**second line**»"
        )
    }

    @Test
    fun boldWithReversedSelection() {
        assertToggles(
            TextAndSelection::toggleBold,
            "a »word« here",
            "a **«word»** here",
            expectedSecondPress = "a «word» here"
        )
    }

    @Test
    fun boldWithEmojiNextToWord() {
        // Cursor inside word touching emoji
        assertToggles(TextAndSelection::toggleBold, "👋wo‸rd", "👋**wo‸rd**")
        assertToggles(TextAndSelection::toggleBold, "wo‸rd👋", "**wo‸rd**👋")
        // Cursor outside word
        assertToggles(TextAndSelection::toggleBold, "‸👋word", "**‸**👋word")
    }

    @Test
    fun boldInEmptyNote() {
        assertToggles(TextAndSelection::toggleBold, "‸", "**‸**")
    }

    @Test
    fun boldWithCursorAtVeryStartAndVeryEnd() {
        assertToggles(TextAndSelection::toggleBold, "‸word", "**‸word**")
        assertToggles(TextAndSelection::toggleBold, "word‸", "**word‸**")
    }

    @Test
    fun boldSelectionCoveringMarks() {
        assertToggles(TextAndSelection::toggleBold, "«**word**»", "«word»", expectedSecondPress = "**«word»**")
    }

    // =========================================================================
    // 2. ITALIC
    // =========================================================================

    @Test
    fun italicWithSelection() {
        assertToggles(TextAndSelection::toggleItalic, "a «word» here", "a *«word»* here")
    }

    @Test
    fun italicWithCursorInWord() {
        assertToggles(TextAndSelection::toggleItalic, "a wo‸rd here", "a *wo‸rd* here")
    }

    @Test
    fun italicWithCursorOutsideWord() {
        assertToggles(TextAndSelection::toggleItalic, "hello ‸ world", "hello *‸* world")
    }

    @Test
    fun italicOnSeveralLines() {
        assertToggles(
            TextAndSelection::toggleItalic,
            "«first line\nsecond line»",
            "«*first line*\n*second line*»"
        )
    }

    @Test
    fun italicPreservesCrLfLineEndings() {
        assertToggles(
            TextAndSelection::toggleItalic,
            "«first line\r\nsecond line»",
            "«*first line*\r\n*second line*»"
        )
    }

    @Test
    fun italicWithReversedSelection() {
        assertToggles(
            TextAndSelection::toggleItalic,
            "a »word« here",
            "a *«word»* here",
            expectedSecondPress = "a «word» here"
        )
    }

    @Test
    fun italicWithEmojiNextToWord() {
        assertToggles(TextAndSelection::toggleItalic, "👋wo‸rd", "👋*wo‸rd*")
        assertToggles(TextAndSelection::toggleItalic, "wo‸rd👋", "*wo‸rd*👋")
        assertToggles(TextAndSelection::toggleItalic, "‸👋word", "*‸*👋word")
    }

    @Test
    fun italicInEmptyNote() {
        assertToggles(TextAndSelection::toggleItalic, "‸", "*‸*")
    }

    @Test
    fun italicWithCursorAtVeryStartAndVeryEnd() {
        assertToggles(TextAndSelection::toggleItalic, "‸word", "*‸word*")
        assertToggles(TextAndSelection::toggleItalic, "word‸", "*word‸*")
    }

    @Test
    fun italicSelectionCoveringMarks() {
        assertToggles(TextAndSelection::toggleItalic, "«*word*»", "«word»", expectedSecondPress = "*«word»*")
    }

    // =========================================================================
    // BOLD & ITALIC COMBINATION RULES
    // =========================================================================

    @Test
    fun boldAndItalicCombineOnSameWord() {
        // bold then italic gives ***word***
        val step1 = parse("a wo‸rd here").toggleBold()
        assertEquals("a **wo‸rd** here", format(step1))
        val step2 = step1.toggleItalic()
        assertEquals("a ***wo‸rd*** here", format(step2))

        // removing bold gives *word*
        val step3 = step2.toggleBold()
        assertEquals("a *wo‸rd* here", format(step3))

        // removing italic gives word
        val step4 = step3.toggleItalic()
        assertEquals("a wo‸rd here", format(step4))
    }

    @Test
    fun italicThenBoldOnSameWord() {
        val step1 = parse("a wo‸rd here").toggleItalic()
        assertEquals("a *wo‸rd* here", format(step1))
        val step2 = step1.toggleBold()
        assertEquals("a ***wo‸rd*** here", format(step2))

        // removing italic gives **word**
        val step3 = step2.toggleItalic()
        assertEquals("a **wo‸rd** here", format(step3))

        // removing bold gives word
        val step4 = step3.toggleBold()
        assertEquals("a wo‸rd here", format(step4))
    }

    @Test
    fun arithmeticStarsAreNotTreatedAsMarks() {
        // 2*3*4 style text: stars do not hug the word on both sides without digits
        val initial = parse("2*3‸*4")
        val step1 = initial.toggleItalic()
        assertEquals("2**3‸**4", format(step1))
    }

    // =========================================================================
    // 3. STRIKETHROUGH
    // =========================================================================

    @Test
    fun strikethroughWithSelection() {
        assertToggles(TextAndSelection::toggleStrikethrough, "a «word» here", "a ~~«word»~~ here")
    }

    @Test
    fun strikethroughWithCursorInWord() {
        assertToggles(TextAndSelection::toggleStrikethrough, "a wo‸rd here", "a ~~wo‸rd~~ here")
    }

    @Test
    fun strikethroughWithCursorOutsideWord() {
        assertToggles(TextAndSelection::toggleStrikethrough, "hello ‸ world", "hello ~~‸~~ world")
    }

    @Test
    fun strikethroughOnSeveralLines() {
        assertToggles(
            TextAndSelection::toggleStrikethrough,
            "«first line\nsecond line»",
            "«~~first line~~\n~~second line~~»"
        )
    }

    @Test
    fun strikethroughPreservesCrLfLineEndings() {
        assertToggles(
            TextAndSelection::toggleStrikethrough,
            "«first line\r\nsecond line»",
            "«~~first line~~\r\n~~second line~~»"
        )
    }

    @Test
    fun strikethroughWithReversedSelection() {
        assertToggles(
            TextAndSelection::toggleStrikethrough,
            "a »word« here",
            "a ~~«word»~~ here",
            expectedSecondPress = "a «word» here"
        )
    }

    @Test
    fun strikethroughWithEmojiNextToWord() {
        assertToggles(TextAndSelection::toggleStrikethrough, "👋wo‸rd", "👋~~wo‸rd~~")
        assertToggles(TextAndSelection::toggleStrikethrough, "wo‸rd👋", "~~wo‸rd~~👋")
        assertToggles(TextAndSelection::toggleStrikethrough, "‸👋word", "~~‸~~👋word")
    }

    @Test
    fun strikethroughInEmptyNote() {
        assertToggles(TextAndSelection::toggleStrikethrough, "‸", "~~‸~~")
    }

    @Test
    fun strikethroughWithCursorAtVeryStartAndVeryEnd() {
        assertToggles(TextAndSelection::toggleStrikethrough, "‸word", "~~‸word~~")
        assertToggles(TextAndSelection::toggleStrikethrough, "word‸", "~~word‸~~")
    }

    @Test
    fun strikethroughSelectionCoveringMarks() {
        assertToggles(TextAndSelection::toggleStrikethrough, "«~~word~~»", "«word»", expectedSecondPress = "~~«word»~~")
    }

    // =========================================================================
    // 4. UNDERLINE
    // =========================================================================

    @Test
    fun underlineWithSelection() {
        assertToggles(TextAndSelection::toggleUnderline, "a «word» here", "a :u[«word»] here")
    }

    @Test
    fun underlineWithCursorInWord() {
        assertToggles(TextAndSelection::toggleUnderline, "a wo‸rd here", "a :u[wo‸rd] here")
    }

    @Test
    fun underlineWithCursorOutsideWord() {
        assertToggles(TextAndSelection::toggleUnderline, "hello ‸ world", "hello :u[‸] world")
    }

    @Test
    fun underlineOnSeveralLines() {
        assertToggles(
            TextAndSelection::toggleUnderline,
            "«first line\nsecond line»",
            "«:u[first line]\n:u[second line]»"
        )
    }

    @Test
    fun underlinePreservesCrLfLineEndings() {
        assertToggles(
            TextAndSelection::toggleUnderline,
            "«first line\r\nsecond line»",
            "«:u[first line]\r\n:u[second line]»"
        )
    }

    @Test
    fun underlineWithReversedSelection() {
        assertToggles(
            TextAndSelection::toggleUnderline,
            "a »word« here",
            "a :u[«word»] here",
            expectedSecondPress = "a «word» here"
        )
    }

    @Test
    fun underlineWithEmojiNextToWord() {
        assertToggles(TextAndSelection::toggleUnderline, "👋wo‸rd", "👋:u[wo‸rd]")
        assertToggles(TextAndSelection::toggleUnderline, "wo‸rd👋", ":u[wo‸rd]👋")
        assertToggles(TextAndSelection::toggleUnderline, "‸👋word", ":u[‸]👋word")
    }

    @Test
    fun underlineInEmptyNote() {
        assertToggles(TextAndSelection::toggleUnderline, "‸", ":u[‸]")
    }

    @Test
    fun underlineWithCursorAtVeryStartAndVeryEnd() {
        assertToggles(TextAndSelection::toggleUnderline, "‸word", ":u[‸word]")
        assertToggles(TextAndSelection::toggleUnderline, "word‸", ":u[word‸]")
    }

    @Test
    fun underlineSelectionCoveringMarks() {
        assertToggles(TextAndSelection::toggleUnderline, "«:u[word]»", "«word»", expectedSecondPress = ":u[«word»]")
    }

    // =========================================================================
    // 5. TEXT COLOR
    // =========================================================================

    @Test
    fun textColorWithSelection() {
        assertToggles({ it.toggleTextColor(TextColor.Red) }, "a «word» here", "a :red[«word»] here")
        assertToggles({ it.toggleTextColor(TextColor.Green) }, "a «word» here", "a :green[«word»] here")
        assertToggles({ it.toggleTextColor(TextColor.Blue) }, "a «word» here", "a :blue[«word»] here")
    }

    @Test
    fun textColorWithCursorInWord() {
        assertToggles({ it.toggleTextColor(TextColor.Red) }, "a wo‸rd here", "a :red[wo‸rd] here")
    }

    @Test
    fun textColorWithCursorOutsideWord() {
        assertToggles({ it.toggleTextColor(TextColor.Red) }, "hello ‸ world", "hello :red[‸] world")
    }

    @Test
    fun textColorOnSeveralLines() {
        assertToggles(
            { it.toggleTextColor(TextColor.Red) },
            "«first line\nsecond line»",
            "«:red[first line]\n:red[second line]»"
        )
    }

    @Test
    fun textColorPreservesCrLfLineEndings() {
        assertToggles(
            { it.toggleTextColor(TextColor.Red) },
            "«first line\r\nsecond line»",
            "«:red[first line]\r\n:red[second line]»"
        )
    }

    @Test
    fun textColorWithReversedSelection() {
        assertToggles(
            { it.toggleTextColor(TextColor.Red) },
            "a »word« here",
            "a :red[«word»] here",
            expectedSecondPress = "a «word» here"
        )
    }

    @Test
    fun textColorWithEmojiNextToWord() {
        assertToggles({ it.toggleTextColor(TextColor.Red) }, "👋wo‸rd", "👋:red[wo‸rd]")
        assertToggles({ it.toggleTextColor(TextColor.Red) }, "wo‸rd👋", ":red[wo‸rd]👋")
        assertToggles({ it.toggleTextColor(TextColor.Red) }, "‸👋word", ":red[‸]👋word")
    }

    @Test
    fun textColorInEmptyNote() {
        assertToggles({ it.toggleTextColor(TextColor.Red) }, "‸", ":red[‸]")
    }

    @Test
    fun textColorWithCursorAtVeryStartAndVeryEnd() {
        assertToggles({ it.toggleTextColor(TextColor.Red) }, "‸word", ":red[‸word]")
        assertToggles({ it.toggleTextColor(TextColor.Red) }, "word‸", ":red[word‸]")
    }

    @Test
    fun textColorReplacesDifferentColorWithoutNesting() {
        // Red on word gives :red[word]
        val red = parse("a wo‸rd here").toggleTextColor(TextColor.Red)
        assertEquals("a :red[wo‸rd] here", format(red))

        // Blue on :red[word] replaces red with blue
        val blue = red.toggleTextColor(TextColor.Blue)
        assertEquals("a :blue[wo‸rd] here", format(blue))

        // Green on :blue[word] replaces blue with green
        val green = blue.toggleTextColor(TextColor.Green)
        assertEquals("a :green[wo‸rd] here", format(green))

        // Green again on :green[word] removes it
        val removed = green.toggleTextColor(TextColor.Green)
        assertEquals("a wo‸rd here", format(removed))
    }

    @Test
    fun textColorReplacesDifferentColorWithSelection() {
        val red = parse("a «word» here").toggleTextColor(TextColor.Red)
        assertEquals("a :red[«word»] here", format(red))

        val blue = red.toggleTextColor(TextColor.Blue)
        assertEquals("a :blue[«word»] here", format(blue))

        val removed = blue.toggleTextColor(TextColor.Blue)
        assertEquals("a «word» here", format(removed))
    }

    // =========================================================================
    // 6. HIGHLIGHT
    // =========================================================================

    @Test
    fun highlightWithSelection() {
        assertToggles(TextAndSelection::toggleHighlight, "a «word» here", "a :hl[«word»] here")
    }

    @Test
    fun highlightWithCursorInWord() {
        assertToggles(TextAndSelection::toggleHighlight, "a wo‸rd here", "a :hl[wo‸rd] here")
    }

    @Test
    fun highlightWithCursorOutsideWord() {
        assertToggles(TextAndSelection::toggleHighlight, "hello ‸ world", "hello :hl[‸] world")
    }

    @Test
    fun highlightOnSeveralLines() {
        assertToggles(
            TextAndSelection::toggleHighlight,
            "«first line\nsecond line»",
            "«:hl[first line]\n:hl[second line]»"
        )
    }

    @Test
    fun highlightPreservesCrLfLineEndings() {
        assertToggles(
            TextAndSelection::toggleHighlight,
            "«first line\r\nsecond line»",
            "«:hl[first line]\r\n:hl[second line]»"
        )
    }

    @Test
    fun highlightWithReversedSelection() {
        assertToggles(
            TextAndSelection::toggleHighlight,
            "a »word« here",
            "a :hl[«word»] here",
            expectedSecondPress = "a «word» here"
        )
    }

    @Test
    fun highlightWithEmojiNextToWord() {
        assertToggles(TextAndSelection::toggleHighlight, "👋wo‸rd", "👋:hl[wo‸rd]")
        assertToggles(TextAndSelection::toggleHighlight, "wo‸rd👋", ":hl[wo‸rd]👋")
        assertToggles(TextAndSelection::toggleHighlight, "‸👋word", ":hl[‸]👋word")
    }

    @Test
    fun highlightInEmptyNote() {
        assertToggles(TextAndSelection::toggleHighlight, "‸", ":hl[‸]")
    }

    @Test
    fun highlightWithCursorAtVeryStartAndVeryEnd() {
        assertToggles(TextAndSelection::toggleHighlight, "‸word", ":hl[‸word]")
        assertToggles(TextAndSelection::toggleHighlight, "word‸", ":hl[word‸]")
    }

    @Test
    fun highlightSelectionCoveringMarks() {
        assertToggles(TextAndSelection::toggleHighlight, "«:hl[word]»", "«word»", expectedSecondPress = ":hl[«word»]")
    }

    // =========================================================================
    // MULTILINE AND PARTIAL SELECTION RULES
    // =========================================================================

    @Test
    fun multilineSkipsLinesWhoseSelectedPartIsEmptyOrOnlySpaces() {
        val input = "«hello\n   \nworld»"
        val first = parse(input).toggleBold()
        assertEquals("«**hello**\n   \n**world**»", format(first))

        val second = first.toggleBold()
        assertEquals("«hello\n   \nworld»", format(second))
    }

    @Test
    fun multilineRemovesOnlyWhenEveryNonEmptyLineHasMark() {
        // Line 1 already has bold, line 2 does not
        val input = "«**hello**\nworld»"
        val step1 = parse(input).toggleBold()
        // Not all have bold, so add where missing
        assertEquals("«**hello**\n**world**»", format(step1))

        // Now all have bold, so remove from all
        val step2 = step1.toggleBold()
        assertEquals("«hello\nworld»", format(step2))
    }

    @Test
    fun selectionInsideMarkedTextTakesTheMarkOutOfIt() {
        // A selection inside **hello world**: the bold leaves world, never a bold inside the bold
        val input = "**hello «world»**"
        val result = parse(input).toggleBold()
        assertEquals("**hello** «world»", format(result))
    }

    @Test
    fun directiveBracketAllowsBoldInside() {
        val input = ":u[wo‸rd]"
        val step1 = parse(input).toggleBold()
        assertEquals(":u[**wo‸rd**]", format(step1))

        val step2 = step1.toggleBold()
        assertEquals(":u[wo‸rd]", format(step2))
    }

    // =========================================================================
    // POINT 1: WORD EXPANSION & SPACE TRIMMING
    // =========================================================================

    @Test
    fun eteWithTSelectedPlusItalicGivesEteWithEteSelected() {
        // "Été" with "t" selected + italic gives "*Été*" with "Été" selected, and second press gives "Été"
        assertToggles(TextAndSelection::toggleItalic, "É«t»é", "*«Été»*", expectedSecondPress = "«Été»")
    }

    @Test
    fun abWithASelectedPlusBoldGivesAb() {
        // "ab{" with "a" selected + bold gives "**ab**{"
        assertToggles(TextAndSelection::toggleBold, "«a»b{", "**«ab»**{", expectedSecondPress = "«ab»{")
    }

    @Test
    fun emojiAWithEmojiSelectedPlusItalicGivesEmojiA() {
        // "😀a" with the emoji selected + italic gives "*😀a*"
        assertToggles(TextAndSelection::toggleItalic, "«😀»a", "*«😀a»*", expectedSecondPress = "«😀a»")
    }

    @Test
    fun bSpaceWithSpaceSelectedPlusItalicActsOnB() {
        // "b " with the space selected + italic acts on "b": "*b* "
        assertToggles(TextAndSelection::toggleItalic, "b« »", "*b‸* ", expectedSecondPress = "b‸ ")
    }

    @Test
    fun eteWithTSelectedPlusUnderlineGivesUnderlineEte() {
        // "Été" with "t" selected + underline gives ":u[Été]"
        assertToggles(TextAndSelection::toggleUnderline, "É«t»é", ":u[«Été»]", expectedSecondPress = "«Été»")
    }

    // =========================================================================
    // POINT 2: REAL PARSER AGREEMENT TESTS
    // =========================================================================

    @Test
    fun parserAgreesOnWholeWordForEveryStyle() {
        val input = parse("«hello»")

        // Bold
        val boldRes = input.toggleBold()
        val boldParsed = parseNoteeInline(boldRes.text)
        assertEquals("hello", boldParsed.text)
        assertTrue(boldParsed.spans.any { it is NoteeSpan.Bold && it.start == 0 && it.end == 5 })

        // Italic
        val italicRes = input.toggleItalic()
        val italicParsed = parseNoteeInline(italicRes.text)
        assertEquals("hello", italicParsed.text)
        assertTrue(italicParsed.spans.any { it is NoteeSpan.Italic && it.start == 0 && it.end == 5 })

        // Strike
        val strikeRes = input.toggleStrikethrough()
        val strikeParsed = parseNoteeInline(strikeRes.text)
        assertEquals("hello", strikeParsed.text)
        assertTrue(strikeParsed.spans.any { it is NoteeSpan.Strike && it.start == 0 && it.end == 5 })

        // Underline
        val underlineRes = input.toggleUnderline()
        val underlineParsed = parseNoteeInline(underlineRes.text)
        assertEquals("hello", underlineParsed.text)
        assertTrue(underlineParsed.spans.any { it is NoteeSpan.Underline && it.start == 0 && it.end == 5 })

        // Highlight
        val hlRes = input.toggleHighlight()
        val hlParsed = parseNoteeInline(hlRes.text)
        assertEquals("hello", hlParsed.text)
        assertTrue(hlParsed.spans.any { it is NoteeSpan.Highlight && it.start == 0 && it.end == 5 })

        // Color
        val colorRes = input.toggleTextColor(TextColor.Red)
        val colorParsed = parseNoteeInline(colorRes.text)
        assertEquals("hello", colorParsed.text)
        assertTrue(colorParsed.spans.any { it is NoteeSpan.Colored && it.color == NoteeColor.Red && it.start == 0 && it.end == 5 })
    }

    @Test
    fun parserAgreesOnTwoWords() {
        val input = parse("«hello world»")
        val result = input.toggleBold()
        val parsed = parseNoteeInline(result.text)
        assertEquals("hello world", parsed.text)
        assertTrue(parsed.spans.any { it is NoteeSpan.Bold && it.start == 0 && it.end == 11 })
    }

    @Test
    fun parserAgreesOnPartialWordAfterExpansion() {
        val input = parse("É«t»é")
        val result = input.toggleItalic()
        val parsed = parseNoteeInline(result.text)
        assertEquals("Été", parsed.text)
        assertTrue(parsed.spans.any { it is NoteeSpan.Italic && it.start == 0 && it.end == 3 })
    }

    @Test
    fun parserAgreesOnWordNextToPunctuation() {
        val input = parse("hello, «world»!")
        val result = input.toggleStrikethrough()
        val parsed = parseNoteeInline(result.text)
        assertEquals("hello, world!", parsed.text)
        assertTrue(parsed.spans.any { it is NoteeSpan.Strike && it.start == 7 && it.end == 12 })
    }

    @Test
    fun parserAgreesOnWordInsideUnderline() {
        val input = parse(":u[wo‸rd]")
        val result = input.toggleBold()
        val parsed = parseNoteeInline(result.text)
        assertEquals("word", parsed.text)
        assertTrue(parsed.spans.any { it is NoteeSpan.Underline && it.start == 0 && it.end == 4 })
        assertTrue(parsed.spans.any { it is NoteeSpan.Bold && it.start == 0 && it.end == 4 })
    }
}
