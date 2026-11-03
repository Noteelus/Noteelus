package com.melanoxy.noteelus.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// How the rendered pane reads the marks inside a paragraph, a title, a quote or an item of a list.
// Each case is something a note holds, and what the pane must make of it
class NoteeInlineTest {

    // The text shown, with each style put back in it as a tag, <b>like this</b>
    private fun marked(text: String): String {
        val inline = parseNoteeInline(text)
        fun NoteeSpan.name() = when (this) {
            is NoteeSpan.Bold -> "b"
            is NoteeSpan.Italic -> "i"
            is NoteeSpan.Strike -> "s"
            is NoteeSpan.Code -> "code"
            is NoteeSpan.Colored -> color.code
            is NoteeSpan.Link -> "link"
        }
        fun NoteeSpan.opening() = if (this is NoteeSpan.Link) "<link $url>" else "<${name()}>"
        return buildString {
            for (index in 0..inline.text.length) {
                // The one that opened last closes first, the one that closes last opens first
                inline.spans.reversed().filter { it.end == index }.sortedByDescending { it.start }
                    .forEach { append("</${it.name()}>") }
                inline.spans.filter { it.start == index }.sortedByDescending { it.end }
                    .forEach { append(it.opening()) }
                if (index < inline.text.length) append(inline.text[index])
            }
        }
    }

    private fun assertShows(text: String, expected: String) {
        assertEquals(expected, marked(text), "In '$text'")
    }

    private fun assertPlain(vararg texts: String) {
        texts.forEach { assertShows(it, it) }
    }

    // ---- BOLD, ITALIC, STRIKE, CODE ----

    @Test
    fun eachMarkGivesItsStyle() {
        assertShows(
            "**bold** *italic* _italic_ ~~gone~~ `code`",
            "<b>bold</b> <i>italic</i> <i>italic</i> <s>gone</s> <code>code</code>"
        )
    }

    @Test
    fun aMarkOpensOnlyBeforeACharacterThatIsNotASpace() {
        assertPlain("** a**", "* a*", "_ a_", "~~ a~~", "` a`", "a * b * c", "2 * 3 * 4")
    }

    @Test
    fun aMarkClosesOnlyAfterACharacterThatIsNotASpace() {
        assertPlain("**a **", "*a *", "_a _", "~~a ~~")
    }

    @Test
    fun aMarkInsideAWordOrANumberStaysText() {
        assertPlain("2*3*4", "a**b**c", "x**2 + y**2", "name_of_variable", "snake_case_", "un~~do~~ne")
    }

    @Test
    fun aMarkJustBeforeALetterOrADigitClosesNothing() {
        assertPlain("*a*b", "_a_b", "**a**2", "~~a~~b")
        assertShows("*a*.", "<i>a</i>.")
    }

    @Test
    fun punctuationAroundAMarkDoesNotStopIt() {
        assertShows("(*a*)", "(<i>a</i>)")
        assertShows("**a**, then", "<b>a</b>, then")
        assertShows("\"_a_\"", "\"<i>a</i>\"")
    }

    @Test
    fun aMarkAtTheVeryStartAndEndOfTheText() {
        assertShows("*a*", "<i>a</i>")
        assertShows("**a b**", "<b>a b</b>")
    }

    @Test
    fun anUnclosedMarkStaysText() {
        assertPlain("**a b", "*a b", "_a b", "~~a b", "`a b", "**a\nb", "a **")
    }

    @Test
    fun anUnclosedMarkDoesNotSwallowWhatFollows() {
        assertShows("**a and *b*", "**a and <i>b</i>")
        assertShows("`a and **b**", "`a and <b>b</b>")
        assertShows("~~a, then `c`", "~~a, then <code>c</code>")
    }

    @Test
    fun aMarkRunsOverALineBreak() {
        assertShows("*a\nb*", "<i>a\nb</i>")
    }

    @Test
    fun aMarkNeverRunsOverABlankLine() {
        assertPlain("*a\n\nb*", "**a\n  \nb**", "`a\n\nb`", "~~a\n\t\nb~~")
        assertShows("*a\n\nb* and *c*", "*a\n\nb* and <i>c</i>")
    }

    @Test
    fun marksInsideMarks() {
        assertShows("**a *b* c**", "<b>a <i>b</i> c</b>")
        assertShows("*a **b** c*", "<i>a <b>b</b> c</i>")
        assertShows("***a***", "<b><i>a</i></b>")
        assertShows("~~**a**~~", "<s><b>a</b></s>")
    }

    @Test
    fun aStarDoesNotCloseAnUnderscore() {
        assertPlain("*a_", "_a*")
    }

    @Test
    fun nothingInsideCodeIsRead() {
        assertShows("`**a** <red::b> https://x.org`", "<code>**a** <red::b> https://x.org</code>")
    }

    @Test
    fun codeBetweenTwoBackticksCanHoldOne() {
        assertShows("``a`b``", "<code>a`b</code>")
    }

    @Test
    fun aMarkThatClosesInsideCodeIsNotClosed() {
        assertShows("**a `b**` c", "**a <code>b**</code> c")
    }

    @Test
    fun aRunOfMarksThatOpensNothingStaysText() {
        assertPlain("****", "a ~ b", "~a~", "__init__")
    }

    // ---- COLOURS ----

    @Test
    fun aColourTagColoursItsText() {
        assertShows("<red::hot> <green::ok> <blue::cold>", "<red>hot</red> <green>ok</green> <blue>cold</blue>")
    }

    @Test
    fun aColourNameMayHaveCapitals() {
        assertShows("<Red::hot>", "<red>hot</red>")
    }

    @Test
    fun anUnknownOrEmptyOrUnclosedColourStaysText() {
        assertPlain("<pink::x>", "<red::>", "<red::a", "<red:a>", "a < b > c", "<red::a\n\nb>")
    }

    @Test
    fun marksInsideAColour() {
        assertShows("<red::**a** b>", "<red><b>a</b> b</red>")
    }

    // ---- LINKS ----

    @Test
    fun aLabelAndAnAddressMakeALink() {
        assertShows("see [the doc](https://example.com/doc) now", "see <link https://example.com/doc>the doc</link> now")
    }

    @Test
    fun marksInsideTheLabelOfALink() {
        assertShows("[**a** b](http://x.org)", "<link http://x.org><b>a</b> b</link>")
    }

    @Test
    fun onlyAWebAddressMakesALink() {
        assertPlain("[a](ftp://x.org)", "[a](javascript:alert(1))", "[a](file:///etc/hosts)", "[a](/a/path)", "[a](x.org)")
    }

    @Test
    fun anAddressWithASpaceOrACharacterItCannotHoldMakesNoLinkOfTheLabel() {
        // What looks like an address in it is still one on its own
        assertShows("[a]( https://x.org)", "[a]( <link https://x.org>https://x.org</link>)")
        assertShows("[a](https://x.org/a b)", "[a](<link https://x.org/a>https://x.org/a</link> b)")
        assertShows("[a](https://x.org/{b})", "[a](<link https://x.org/>https://x.org/</link>{b})")
        assertShows("[a](https://x.org/a|b)", "[a](<link https://x.org/a>https://x.org/a</link>|b)")
    }

    @Test
    fun aLabelWithoutItsAddressStaysText() {
        assertPlain("[a]", "[a] b", "[a](")
        assertShows("[a] (https://x.org)", "[a] (<link https://x.org>https://x.org</link>)")
        assertShows("[](https://x.org)", "[](<link https://x.org>https://x.org</link>)")
        assertShows("[a](https://x.org", "[a](<link https://x.org>https://x.org</link>")
    }

    @Test
    fun anAddressInsideTheLabelOfALinkIsNoSecondLink() {
        assertShows("[https://a.org](https://b.org)", "<link https://b.org>https://a.org</link>")
    }

    @Test
    fun aBareAddressIsALink() {
        assertShows("see https://example.com/horaires now", "see <link https://example.com/horaires>https://example.com/horaires</link> now")
        assertShows("http://x.org", "<link http://x.org>http://x.org</link>")
    }

    @Test
    fun theDotOrCommaAfterABareAddressIsNotPartOfIt() {
        assertShows("see https://x.org/a.", "see <link https://x.org/a>https://x.org/a</link>.")
        assertShows("https://x.org/a, then", "<link https://x.org/a>https://x.org/a</link>, then")
        assertShows("(https://x.org/a)", "(<link https://x.org/a>https://x.org/a</link>)")
    }

    @Test
    fun aBracketThatBelongsToTheAddressStaysInIt() {
        assertShows(
            "https://en.wikipedia.org/wiki/Notee_(app) here",
            "<link https://en.wikipedia.org/wiki/Notee_(app)>https://en.wikipedia.org/wiki/Notee_(app)</link> here"
        )
    }

    @Test
    fun aBareAddressStopsAtACharacterItCannotHold() {
        assertShows("https://x.org/a|b", "<link https://x.org/a>https://x.org/a</link>|b")
        assertShows("\"https://x.org/a\"", "\"<link https://x.org/a>https://x.org/a</link>\"")
        assertShows("<https://x.org/a>", "<<link https://x.org/a>https://x.org/a</link>>")
        assertShows("https://x.org/a[1]", "<link https://x.org/a>https://x.org/a</link>[1]")
    }

    @Test
    fun anAddressGluedToAWordOrWithNothingAfterItIsText() {
        assertPlain("xhttps://x.org", "https://", "see http:// there")
    }

    @Test
    fun anAddressInsideBoldIsALinkInBold() {
        assertShows("**https://x.org**", "<b><link https://x.org>https://x.org</link></b>")
    }

    @Test
    fun pathsSlashesAndDatesStayText() {
        assertPlain("a/b et/ou le 03/11/2026, /a/path and C:\\dir\\file")
    }

    // ---- ARROW ----

    @Test
    fun anArrowAtTheStartOfALineIsShownAsOne() {
        assertShows("-> this", "→ this")
        assertShows("a\n-> b", "a\n→ b")
    }

    @Test
    fun anArrowElsewhereStaysAsTyped() {
        assertPlain("a -> b", "->b", "- > b", " -> b")
    }

    // ---- THE REST ----

    @Test
    fun aTagInsideAParagraphStaysAsTyped() {
        assertPlain("@var-edit-str{\"a_b\";x=\"*\"} more")
    }

    @Test
    fun aLongLineOfMarksThatNeverCloseStaysText() {
        // Each mark has a space before the next one, so none of them can close another
        val text = "*a _b **c ~~d [e <red::f ".repeat(4_000)

        val start = System.nanoTime()
        val inline = parseNoteeInline(text)
        val millis = (System.nanoTime() - start) / 1_000_000

        assertEquals(text, inline.text)
        assertEquals(emptyList(), inline.spans)
        assertTrue(millis < 1_000, "${text.length} characters took $millis ms")
    }

    @Test
    fun manyLabelsWithoutTheirAddressAreReadQuickly() {
        val text = "[a](".repeat(25_000)

        val start = System.nanoTime()
        val inline = parseNoteeInline(text)
        val millis = (System.nanoTime() - start) / 1_000_000

        assertEquals(text, inline.text)
        assertTrue(millis < 1_000, "${text.length} characters took $millis ms")
    }

    @Test
    fun aMarkThatNeverClosesBeforeALongWordIsReadQuickly() {
        val text = "*" + "x".repeat(100_000)

        val start = System.nanoTime()
        val inline = parseNoteeInline(text)
        val millis = (System.nanoTime() - start) / 1_000_000

        assertEquals(text, inline.text)
        assertTrue(millis < 1_000, "${text.length} characters took $millis ms")
    }

}
