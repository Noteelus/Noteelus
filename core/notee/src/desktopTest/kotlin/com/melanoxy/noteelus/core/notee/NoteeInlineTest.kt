package com.melanoxy.noteelus.core.notee

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
            is NoteeSpan.Highlight -> "hl"
            is NoteeSpan.Underline -> "u"
            is NoteeSpan.UnknownDirective -> "dotted"
            is NoteeSpan.Link -> "link"
            is NoteeSpan.Value -> if (isChip) "chip" else "value"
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
            "**bold** *italic* ~~gone~~ `code`",
            "<b>bold</b> <i>italic</i> <s>gone</s> <code>code</code>"
        )
    }

    @Test
    fun aMarkOpensOnlyBeforeACharacterThatIsNotASpace() {
        assertPlain("** a**", "* a*", "~~ a~~", "a * b * c", "2 * 3 * 4")
    }

    @Test
    fun aMarkClosesOnlyAfterACharacterThatIsNotASpace() {
        assertPlain("**a **", "*a *", "~~a ~~")
    }

    // A space is a space, a tab, a no-break space or a narrow one, as everywhere in Notee. Any other
    // space of Unicode is a character of the text
    @Test
    fun onlyTheSpacesOfNoteeStopAMark() {
        assertShows("*\u2003a*", "<i>\u2003a</i>")
        assertShows("*a\u3000*", "<i>a\u3000</i>")
        assertPlain("*\u00A0a*", "*a\u202F*", "*\ta*")
    }

    @Test
    fun aMarkInsideAWordOrANumberStaysText() {
        assertPlain("2*3*4", "a**b**c", "x**2 + y**2", "name_of_variable", "snake_case_", "un~~do~~ne")
    }

    @Test
    fun aMarkJustBeforeALetterOrADigitClosesNothing() {
        assertPlain("*a*b", "**a**2", "~~a~~b")
        assertShows("*a*.", "<i>a</i>.")
    }

    // Even where a mark further on could close it
    @Test
    fun aMarkJustAfterALetterOrADigitOpensNothing() {
        assertPlain("a*b c*", "x**y z**", "a~~b c~~", "2*b c*")
    }

    // A mark just inside a bracket is no mark, so that (*) stays as typed. A glob still pairs, as it
    // does on GitHub
    @Test
    fun aMarkJustInsideABracketIsNoMark() {
        assertPlain("Fraises (*) et cerises (*) : bio", "[*] et [*]", "{*} et {*}", "(**) a (**)", "(~~) a (~~)")
        assertShows("(*a*) [*b*] {*c*}", "(<i>a</i>) [<i>b</i>] {<i>c</i>}")
        assertShows("src/*.kt et test/*.kt", "src/<i>.kt et test/</i>.kt")
    }

    // Each half of that rule on its own, with a mark on the other side that could pair
    @Test
    fun aMarkJustBeforeAClosingBracketOpensNothing() {
        assertPlain("*) a*", "**] a**", "~~} a~~")
    }

    @Test
    fun aMarkJustAfterAnOpeningBracketClosesNothing() {
        assertPlain("*a (*", "**a [**", "~~a {~~")
    }

    @Test
    fun punctuationAroundAMarkDoesNotStopIt() {
        assertShows("(*a*)", "(<i>a</i>)")
        assertShows("**a**, then", "<b>a</b>, then")
        assertShows("\"*a*\"", "\"<i>a</i>\"")
    }

    @Test
    fun aMarkAtTheVeryStartAndEndOfTheText() {
        assertShows("*a*", "<i>a</i>")
        assertShows("**a b**", "<b>a b</b>")
    }

    @Test
    fun anUnclosedMarkStaysText() {
        assertPlain("**a b", "*a b", "~~a b", "`a b", "**a\nb", "a **")
    }

    @Test
    fun anUnclosedMarkDoesNotSwallowWhatFollows() {
        assertShows("**a and *b*", "**a and <i>b</i>")
        assertShows("`a and **b**", "`a and <b>b</b>")
        assertShows("~~a, then `c`", "~~a, then <code>c</code>")
    }

    // Every mark opens and closes on its own line, or it is text, whichever line break ends it
    @Test
    fun aMarkNeverRunsOverALineEnd() {
        assertPlain("*a\nb*", "**a\r\nb**", "`a\rb`", "~~a\nb~~")
        assertShows("*a*\r\n**b**\r`c`\n~~d~~", "<i>a</i>\r\n<b>b</b>\r<code>c</code>\n<s>d</s>")
        assertShows("[a\nb](https://x.org)", "[a\nb](<link https://x.org>https://x.org</link>)")
    }

    @Test
    fun aMarkNeverRunsOverABlankLine() {
        assertPlain("*a\n\nb*", "**a\n  \nb**", "`a\n\nb`", "~~a\n\t\nb~~")
        assertShows("*a\n\nb* and *c*", "*a\n\nb* and <i>c</i>")
        // The * left open above takes nothing below, so the ** keeps its pair
        assertShows("*a\n\n**b x* y**", "*a\n\n<b>b x* y</b>")
    }

    @Test
    fun marksInsideMarks() {
        assertShows("**a *b* c**", "<b>a <i>b</i> c</b>")
        assertShows("*a **b** c*", "<i>a <b>b</b> c</i>")
        assertShows("***a***", "<b><i>a</i></b>")
        assertShows("~~**a**~~", "<s><b>a</b></s>")
    }

    // As in markdown: a mark that closes takes the nearest mark of its kind still open before it
    @Test
    fun aMarkClosesTheNearestOneOfItsKindStillOpen() {
        assertShows("**a **b** c", "**a <b>b</b> c")
        assertShows("*a *b* c", "*a <i>b</i> c")
        assertShows("~~a ~~b~~ c", "~~a <s>b</s> c")
    }

    @Test
    fun aMarkTypedBeforeABoldDoesNotTakeItsClosingMark() {
        assertShows("Une **note avec **important** dedans", "Une **note avec <b>important</b> dedans")
        assertShows(
            "**unclosed and `unclosed code\n`code with **no bold** inside`",
            "**unclosed and `unclosed code\n<code>code with **no bold** inside</code>"
        )
    }

    @Test
    fun aMarkInsideAMarkOfItsKindIsInsideIt() {
        assertShows("**a **b** c**", "<b>a <b>b</b> c</b>")
        assertShows("*a *b* c*", "<i>a <i>b</i> c</i>")
    }

    // The marks left open between two that close each other stay as typed, as in markdown
    @Test
    fun aMarkLeftOpenInsideAPairStaysText() {
        assertShows("**a *b** c*", "<b>a *b</b> c*")
        assertShows("*x **a *b** c*", "<i>x <b>a *b</b> c</i>")
    }

    @Test
    fun aMarkThatNeverClosesLeavesTheBoldAndItalicAfterIt() {
        assertShows("*note and ***important***", "*note and <b><i>important</i></b>")
        assertShows("(*) voir ***important***", "(*) voir <b><i>important</i></b>")
    }

    @Test
    fun threeStarsCloseTheNearestMarkFirst() {
        assertShows("*a **b***", "<i>a <b>b</b></i>")
        assertShows("**a *b***", "<b>a <i>b</i></b>")
    }

    // An opening *** gives its inner marks to the mark that closes first, as in markdown
    @Test
    fun threeStarsThatOpenGiveTheirInnerMarksToTheOneThatClosesFirst() {
        assertShows("***a* b", "**<i>a</i> b")
        assertShows("***Attention* : lire", "**<i>Attention</i> : lire")
        assertShows("***a** b*", "<i><b>a</b> b</i>")
        assertShows("***Attention** : lire*", "<i><b>Attention</b> : lire</i>")
        assertShows("***a*** b", "<b><i>a</i></b> b")
    }

    // _ is no mark in Notee 1, so that prix_unitaire, temperature_2m and __init__ stay as typed
    @Test
    fun anUnderscoreIsNeverAMark() {
        assertPlain("_italic_", "__bold__", "nom_de_variable", "__init__", "_x_", "*a_", "_a*")
        assertShows("_a *b* c_", "_a <i>b</i> c_")
    }

    @Test
    fun nothingInsideCodeIsRead() {
        assertShows("`**a** :red[b] https://x.org`", "<code>**a** :red[b] https://x.org</code>")
    }

    // As in markdown, code opens before a space too, and one space at each of its ends is left out
    // when both have one, so that `` ` `` shows a backtick
    @Test
    fun codeOpensBeforeASpaceAndLeavesOutOneSpaceAtEachEnd() {
        assertShows("` a`", "<code> a</code>")
        assertShows("`` ` ``", "<code>`</code>")
        assertShows("``  a  ``", "<code> a </code>")
        assertShows("` ` et `  `", "<code> </code> et <code>  </code>")
    }

    @Test
    fun codeBetweenTwoBackticksCanHoldOne() {
        assertShows("``a`b``", "<code>a`b</code>")
    }

    @Test
    fun aMarkThatClosesInsideCodeIsNotClosed() {
        assertShows("**a `b**` c", "**a <code>b**</code> c")
    }

    // Code that opens inside a label closes inside it, or it is text: what follows the label is shown
    // once
    @Test
    fun codeThatOpensInsideALabelAndClosesAfterItIsText() {
        assertShows(":blue[:red[x]{a, \"`\"} y] z` w", "<blue><red>x</red>{a, \"`\"} y</blue> z` w")
    }

    @Test
    fun aRunOfMarksThatOpensNothingStaysText() {
        assertPlain("****", "a ~ b", "~a~", "__init__")
    }

    // ---- ESCAPES ----

    // As in markdown, a \ before a punctuation mark of ASCII shows the mark as typed. Before any
    // other character, and inside code, it is a \
    @Test
    fun aBackslashShowsThePunctuationAfterItAsTyped() {
        assertShows("\\*x\\* et \\\$budget et \\:red[x] et \\`a`", "*x* et \$budget et :red[x] et `a`")
        assertShows("\\\\*a*", "\\<i>a</i>")
        assertShows("`a\\*b`", "<code>a\\*b</code>")
        assertPlain("a\\b", "C:\\dir", "a\\", "\\é")
    }

    // ---- DIRECTIVES INSIDE A LINE ----

    @Test
    fun aColourColoursItsText() {
        assertShows(":red[hot] :green[ok] :blue[cold]", "<red>hot</red> <green>ok</green> <blue>cold</blue>")
    }

    @Test
    fun aHighlightAndAnUnderline() {
        assertShows(":hl[à lire] et :u[important]", "<hl>à lire</hl> et <u>important</u>")
    }

    // As every name of Notee 1, the name of a directive ignores case
    @Test
    fun theNameOfADirectiveMayHaveCapitals() {
        assertShows(":Red[hot] :HL[x]", "<red>hot</red> <hl>x</hl>")
    }

    @Test
    fun theLabelOfADirectiveHoldsMarksLinksAndOtherDirectives() {
        assertShows(":red[**gras** :blue[bleu]]", "<red><b>gras</b> <blue>bleu</blue></red>")
        assertShows(
            ":red[voir [le site](https://x.org) et https://y.org]",
            "<red>voir <link https://x.org>le site</link> et <link https://y.org>https://y.org</link></red>"
        )
        assertShows(":red[a [b] c]", "<red>a [b] c</red>")
        assertShows("[:red[a]](https://x.org)", "<link https://x.org><red>a</red></link>")
    }

    // A directive is read on its own: a mark inside its label closes nothing outside it, and the marks
    // around it still pair
    @Test
    fun aMarkInsideADirectiveLeavesTheMarksAroundItAlone() {
        assertShows("*a :red[*b] c*", "<i>a <red>*b</red> c</i>")
        assertShows("~~a :blue[~~b] c~~", "<s>a <blue>~~b</blue> c</s>")
        assertShows("**a :green[**b**] c**", "<b>a <green><b>b</b></green> c</b>")
        assertShows(":red[*a] b*", "<red>*a</red> b*")
    }

    // As one a newer version of Notee writes
    @Test
    fun aDirectiveOfANameNoteeDoesNotKnowShowsItsLabel() {
        assertShows(":foo[texte]", "<dotted>texte</dotted>")
        assertShows(":var[x] :notee[*y*]", "<dotted>x</dotted> <dotted><i>y</i></dotted>")
    }

    // A : opens a directive at the start of the line or after a character that is no letter, digit, :
    // or \, a name follows it at once, a [ the name, and the line closes that [
    @Test
    fun aColonThatOpensNoDirectiveStaysAsTyped() {
        assertPlain("Note:red[x]", "10:30", ":smile:", "a::b[1]", ":-)", "::red[x]", "é:red[x]", "1:red[x]")
        assertPlain(":red [x]", ":red-[x]", ":red_[x]", ":1a[x]", ":été[x]", ":red[x", ":red[]")
        assertShows("(:red[x]) :red[y]", "(<red>x</red>) <red>y</red>")
        assertShows("\\:red[x]", ":red[x]")
    }

    // <red::…> was the colour of before Notee 1. It means nothing now, and neither does a <
    @Test
    fun anAngleBracketMeansNothing() {
        assertPlain("<red::urgent>", "à finir <red::avant midi> vite", "<Red::hot>", "Map<K::V>", "a < b > c")
    }

    // Notee 1 defines none, so they are kept in the note and not shown. Braces that do not read as
    // attributes stay as typed after the directive
    @Test
    fun theAttributesOfADirectiveAreNotShown() {
        assertShows(":red[x]{.big} y", "<red>x</red> y")
        assertShows(":red[x]{a=1 b=\"} ]\"}", "<red>x</red>")
        assertShows(":red[:blue[x]{t=\"]\"} y]", "<red><blue>x</blue> y</red>")
        assertShows(":red[x]{a, b} c", "<red>x</red>{a, b} c")
        assertShows(":red[x] {a=1}", "<red>x</red> {a=1}")
        assertShows(":red[x]{a=1", "<red>x</red>{a=1")
    }

    @Test
    fun labelsInsideLabelsAsDeepAsTheTextGoesAreReadWithoutOverflowing() {
        val text = ":red[".repeat(3_000) + "x" + "]".repeat(3_000)

        val inline = readWithinASecond(text)

        assertEquals(8, inline.spans.size, "Labels are read 8 deep, and the ones inside them are text")
        assertEquals(":red[".repeat(2_992) + "x" + "]".repeat(2_992), inline.text)
    }

    @Test
    fun manyAttributesWhoseStringNeverClosesAreReadQuickly() {
        val text = ":a[b]{c=«".repeat(50_000)

        assertEquals(50_000, readWithinASecond(text).spans.size)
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
    fun anAddressWithASpaceMakesNoLinkOfTheLabel() {
        // What looks like an address in it is still one on its own
        assertShows("[a]( https://x.org)", "[a]( <link https://x.org>https://x.org</link>)")
        assertShows("[a](https://x.org/a b)", "[a](<link https://x.org/a>https://x.org/a</link> b)")
    }

    // As after a directive: {attributes} just after a link are kept in the note and not shown, and
    // braces that are no attributes stay as typed after it
    @Test
    fun theAttributesAfterALinkAreNotShown() {
        assertShows("[site](https://x.org){width=50%} suite", "<link https://x.org>site</link> suite")
        assertShows("[site](https://x.org){a, b} c", "<link https://x.org>site</link>{a, b} c")
        assertShows("[site](https://x.org) {a=1}", "<link https://x.org>site</link> {a=1}")
    }

    // A \ before a punctuation mark shows the mark as typed, in the address of a link too: the link
    // opens the mark without the \. A \ before anything else is a \
    @Test
    fun aBackslashInTheAddressOfALinkEscapesAsAnywhereElse() {
        assertShows("[a](https://x.org/a\\_b)", "<link https://x.org/a_b>a</link>")
        assertShows("[a](https://x.org/a\\)b)", "<link https://x.org/a)b>a</link>")
        assertShows("[a](https://x.org/C:\\Users)", "<link https://x.org/C:%5CUsers>a</link>")
    }

    // A space of Unicode that is no space to Notee is part of the address. The link writes it %xx, so
    // that desktop opens it
    @Test
    fun onlyTheSpacesOfNoteeEndAnAddress() {
        assertShows("[a](https://x.org/a\u2003b)", "<link https://x.org/a%E2%80%83b>a</link>")
        assertShows("https://x.org/a\u3000b", "<link https://x.org/a%E3%80%80b>https://x.org/a\u3000b</link>")
        assertShows("https://x.org/a\u00A0b", "<link https://x.org/a>https://x.org/a</link>\u00A0b")
        assertShows("[a](https://x.org/a\u202Fb)", "[a](<link https://x.org/a>https://x.org/a</link>\u202Fb)")
    }

    // A link opens what java.net.URI takes in no path written %xx, as a browser does, so that desktop
    // opens it too
    @Test
    fun anAddressCanHoldAnyCharacterButASpace() {
        assertShows("[a](https://x.org/{b})", "<link https://x.org/%7Bb%7D>a</link>")
        assertShows("[a](https://x.org/a|b)", "<link https://x.org/a%7Cb>a</link>")
        assertShows("https://x.org/a|b", "<link https://x.org/a%7Cb>https://x.org/a|b</link>")
        assertShows("https://x.org/a[1]^`\\\"", "<link https://x.org/a%5B1%5D%5E%60%5C>https://x.org/a[1]^`\\</link>\"")
        assertShows("http://[::1]:8080/a", "<link http://[::1]:8080/a>http://[::1]:8080/a</link>")
    }

    @Test
    fun aLabelWithoutItsAddressStaysText() {
        assertPlain("[a]", "[a] b", "[a](")
        assertShows("[a] (https://x.org)", "[a] (<link https://x.org>https://x.org</link>)")
        assertShows("[](https://x.org)", "[](<link https://x.org>https://x.org</link>)")
        assertShows("[a](https://x.org", "[a](<link https://x.org>https://x.org</link>")
    }

    @Test
    fun aMarkInsideTheLabelOfALinkClosesNothingOutsideIt() {
        assertShows("[*a](https://x.org) b*", "<link https://x.org>*a</link> b*")
    }

    // A link and a bare address are each read on their own: a mark inside one closes nothing outside
    // it, and the marks around it still pair
    @Test
    fun aMarkInsideALinkOrAnAddressLeavesTheMarksAroundItAlone() {
        assertShows("*x [*a](https://x.org) b*", "<i>x <link https://x.org>*a</link> b</i>")
        assertShows("**voir [le **site](https://x.org) ici**", "<b>voir <link https://x.org>le **site</link> ici</b>")
        assertShows("*voir https://x.org/*p ici*", "<i>voir <link https://x.org/*p>https://x.org/*p</link> ici</i>")
        assertShows("*a [l](https://x.org/a*) b*", "<i>a <link https://x.org/a*>l</link> b</i>")
    }

    // The Wayback Machine writes a * in its addresses
    @Test
    fun aMarkInsideAnAddressOpensTheWholeAddress() {
        val address = "https://web.archive.org/web/*/example.com"
        assertShows("(*) $address", "(*) <link $address>$address</link>")
        assertShows("*Note : $address", "*Note : <link $address>$address</link>")
        assertShows("(*) [archive]($address)", "(*) <link $address>archive</link>")
    }

    @Test
    fun theLabelOfALinkCanHoldBracketsThatCloseEachOther() {
        assertShows("[a [b] c](https://x.org)", "<link https://x.org>a [b] c</link>")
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

    // A < ends it and a > does not: neither means anything in Notee, so <https://x.org/a> holds the >
    @Test
    fun aBareAddressEndsAtASpaceOrALessThan() {
        assertShows("https://x.org/a<b", "<link https://x.org/a>https://x.org/a</link><b")
        assertShows("https://x.org/a\tb", "<link https://x.org/a>https://x.org/a</link>\tb")
        assertShows("https://x.org/a>b", "<link https://x.org/a%3Eb>https://x.org/a>b</link>")
        assertShows("<https://x.org/a>", "<<link https://x.org/a%3E>https://x.org/a></link>")
    }

    // As GFM does, and so do the quotes that close around it
    @Test
    fun aBareAddressDropsThePunctuationAtItsEnd() {
        listOf("?", "!", ".", ",", ":", "*", "_", "~", ";", "?!.", "...").forEach {
            assertShows("https://x.org/a$it", "<link https://x.org/a>https://x.org/a</link>$it")
        }
        listOf("«" to "»", "“" to "”", "‘" to "’", "'" to "'", "\"" to "\"").forEach { (open, close) ->
            assertShows("${open}https://example.com$close", "$open<link https://example.com>https://example.com</link>$close")
        }
        assertShows("https://x.org/a?b=1.", "<link https://x.org/a?b=1>https://x.org/a?b=1</link>.")
    }

    @Test
    fun aBareAddressDropsABracketThatClosesNoneOfIt() {
        assertShows("(https://x.org/a)", "(<link https://x.org/a>https://x.org/a</link>)")
        assertShows("(https://x.org/(a)))", "(<link https://x.org/(a)>https://x.org/(a)</link>))")
        assertShows("https://x.org/a)b", "<link https://x.org/a)b>https://x.org/a)b</link>")
    }

    @Test
    fun anAddressGluedToAWordOrWithNothingAfterItIsText() {
        assertPlain("xhttps://x.org", "https://", "see http:// there")
    }

    // A phone keyboard types Https:// at the start of a line, and Android opens a link only by its
    // scheme in small letters
    @Test
    fun aSchemeWithCapitalsOpensInSmallLettersAndIsShownAsTyped() {
        assertShows("Https://x.org/A", "<link https://x.org/A>Https://x.org/A</link>")
        assertShows("see HTTP://X.org/B now", "see <link http://X.org/B>HTTP://X.org/B</link> now")
        assertShows("[a](HTTPS://x.org/A)", "<link https://x.org/A>a</link>")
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

    // Wherever it is, between spaces or the edges of its line (C10)
    @Test
    fun anArrowBetweenSpacesIsShownAsOne() {
        assertShows("-> this", "→ this")
        assertShows("a\n-> b", "a\n→ b")
        assertShows("a -> b -> c", "a → b → c")
        assertShows(" -> b", " → b")
        assertShows("a ->", "a →")
        assertShows("->", "→")
        assertShows("a\u00A0->\tb", "a\u00A0→\tb")
    }

    @Test
    fun anArrowNextToAnotherCharacterStaysAsTyped() {
        assertPlain("a->b", "->b", "a->", "-->", "<-", "=>", "- > b", "a --> b", "a ->> b")
    }

    // ---- THE REST ----

    @Test
    fun aFieldInsideAParagraphStaysAsTyped() {
        assertPlain("::var-edit-str[a_b]{x=\"*\"} more")
    }

    @Test
    fun anyTextGivesStylesInsideWhatIsShownAndNoneOverABlankLine() {
        val pieces = listOf(
            "*", "**", "***", "_", "~~", "`", "``", " ", "a", "1", "(", ")", "\n", "\n \n", ":red[", ":foo[", "{", "}", "\"", "«", "[", "]", "\\",
            "(https://x.org)", "https://y.org", "-> "
        )
        val blankLine = """\n[ \t\r]*\n""".toRegex()
        val random = Random(1)

        repeat(5_000) {
            val text = List(random.nextInt(16)) { pieces.random(random) }.joinToString("")
            val inline = parseNoteeInline(text)

            assertTrue(inline.text.length <= text.length, "'${inline.text}' shows more than '$text'")
            inline.spans.forEach { span ->
                assertTrue(span.start in 0..span.end && span.end <= inline.text.length, "$span in '$text'")
                assertFalse(blankLine.containsMatchIn(inline.text.substring(span.start, span.end)), "$span over a blank line in '$text'")
            }
        }
    }

    @Test
    fun aLongLineOfMarksThatNeverCloseStaysText() {
        // Each mark has a space before the next one, so none of them can close another
        val text = "*a _b **c ~~d [e :red[f {g «h ".repeat(4_000)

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

    // Each address runs to the far end of the line, around the ones after it: an address is looked at
    // without being copied, so that the line is read in a time that grows with its length
    @Test
    fun manyLabelsWhoseAddressesHoldEachOtherAreReadQuickly() {
        listOf("[a](x", "[a](https://x y").forEach { label ->
            val text = label.repeat(40_000) + ")".repeat(40_000)

            assertEquals(text, readWithinASecond(text).text)
        }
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

    // Reads the text on a thread of its own with a small stack, as a phone's, so that a reading too
    // slow or too deep fails the test instead of hanging it or ending it
    private fun readWithinASecond(text: String): NoteeInline {
        var result: Result<NoteeInline>? = null
        val worker = Thread(null, { result = runCatching { parseNoteeInline(text) } }, "inline", 256L * 1024)
        worker.isDaemon = true
        worker.start()
        worker.join(1_000)
        assertFalse(worker.isAlive, "Still reading ${text.length} characters after a second")
        return result!!.getOrThrow()
    }

    @Test
    fun aLongRunOfBracketsBeforeOneThatClosesIsReadQuickly() {
        val text = "[".repeat(100_000) + "]"

        assertEquals(text, readWithinASecond(text).text)
    }

    @Test
    fun aLongRunOfBracketsBeforeAnAddressThatNeverClosesIsReadQuickly() {
        val text = "[".repeat(50_000) + "](https://" + "x".repeat(50_000)

        assertEquals(1, readWithinASecond(text).spans.size, "Only the address on its own is a link")
    }

    @Test
    fun marksInsideMarksAsDeepAsTheTextGoesAreReadWithoutOverflowing() {
        val text = "*a ".repeat(16_000) + "b* ".repeat(16_000)

        val inline = readWithinASecond(text)

        assertEquals(16_000, inline.spans.size)
        assertFalse(inline.text.contains('*'), "Every mark is paired")
    }


    // $name, with its keys, and ${formula} show what valueOf gives for their source. A . goes on
    // only before a name, a [ only before digits, and a $ before anything else is text
    @Test
    fun aValueShowsWhatItsSourceGives() {
        val asked = mutableListOf<String>()
        fun read(text: String) = parseNoteeInline(text) { source ->
            asked += source
            NoteeShownValue("<$source>", isChip = source.endsWith("]"))
        }

        assertEquals(
            "Sur <budget> €, il reste <reste>. <meteo.current.temperature_2m> <a[0]> <a>[x] <reste / 3>",
            read("Sur \$budget €, il reste \$reste. \$meteo.current.temperature_2m \$a[0] \$a[x] \${reste / 3}").text
        )
        assertEquals(listOf("budget", "reste", "meteo.current.temperature_2m", "a[0]", "a", "reste / 3"), asked)

        asked.clear()
        assertEquals("5\$, \$5, 5 \$, US\$ 10 \$budget \$budget \${", read("5\$, \$5, 5 \$, US\$ 10 \\\$budget `\$budget` \${").text)
        assertEquals(emptyList(), asked)

        // The ] inside the formula closes nothing: the label goes on after it
        val label = read(":red[a \${b]} c]")
        assertEquals("a <b]> c", label.text)
        assertEquals(listOf(NoteeSpan.Colored(0, 8, NoteeColor.Red), NoteeSpan.Value(2, 6, isChip = true)), label.spans)

        // Without values, as typed
        assertEquals("\$budget \${x}", parseNoteeInline("\$budget \${x}").text)
    }
}
