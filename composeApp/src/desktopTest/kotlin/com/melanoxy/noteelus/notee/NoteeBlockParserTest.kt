package com.melanoxy.noteelus.notee

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val TAG = "@var-edit-str{\"Age\";age=\"42\"}"

// How the rendered pane cuts a note into parts. Each case is something a note holds, and what the
// pane must make of it
class NoteeBlockParserTest {

    // The parts of the text, in a few words each, with the text they cover when it says more
    private fun partsOf(text: String): List<String> = parseNoteeBlocks(text).map { block ->
        val raw = text.substring(block.start, block.end)
        when (block) {
            is NoteeBlock.Title -> "title ${block.level} '${block.text}'"
            is NoteeBlock.Divider -> "divider"
            is NoteeBlock.Quote -> "quote '${block.text}'"
            is NoteeBlock.Table -> "table '$raw'"
            is NoteeBlock.Tag -> "tag '$raw'"
            is NoteeBlock.UnclosedTag -> "unclosed tag '$raw'"
            is NoteeBlock.Code -> "code ${block.language} " + (if (block.title.isEmpty()) "" else "«${block.title}» ") + "'${block.code}'"
            is NoteeBlock.UnclosedFence -> "unclosed fence '$raw'"
            is NoteeBlock.ItemList -> "list " + block.items.joinToString(" | ") { item ->
                val box = if (item.box == null) "" else if (item.isChecked) " [x]" else " [ ]"
                "  ".repeat(item.level) + (item.number ?: "-") + box + " '${item.text}'"
            }
            is NoteeBlock.Paragraph -> "paragraph '$raw'"
            is NoteeBlock.Blank -> "blank"
        }
    }

    private fun assertParts(text: String, vararg expected: String) {
        assertEquals(expected.toList(), partsOf(text), "In '$text'")
    }

    // ---- TITLES ----

    @Test
    fun aTitleIsHashesAtTheStartOfALineThenASpace() {
        assertParts("# Big\n## Medium\n### Small", "title 1 'Big'", "title 2 'Medium'", "title 3 'Small'")
    }

    @Test
    fun fourToSixHashesAreDeeperTitles() {
        assertParts("#### Four\n##### Five\n###### Six", "title 4 'Four'", "title 5 'Five'", "title 6 'Six'")
    }

    // As in markdown
    @Test
    fun sevenHashesOrMoreAreText() {
        assertParts("####### sept", "paragraph '####### sept'")
        assertParts("##########", "paragraph '##########'")
    }

    // What the pane shows while a title is being typed
    @Test
    fun aHashAloneIsAnEmptyTitle() {
        assertParts("#", "title 1 ''")
        assertParts("##\t", "title 2 ''")
        assertParts("#\nafter", "title 1 ''", "paragraph 'after'")
    }

    @Test
    fun aHashInsideALineIsText() {
        assertParts("C# is fun", "paragraph 'C# is fun'")
    }

    @Test
    fun aHashWithoutASpaceIsText() {
        assertParts("#hashtag", "paragraph '#hashtag'")
        assertParts(" # indented", "paragraph ' # indented'")
    }

    @Test
    fun aTitleLeavesOutItsHashesAndTheSpacesAroundItsText() {
        assertParts("#   Spaced out  ", "title 1 'Spaced out'")
        assertParts("# ", "title 1 ''")
    }

    @Test
    fun aTagInATitleIsPartOfItsText() {
        assertParts("# Hi $TAG", "title 1 'Hi $TAG'")
    }

    @Test
    fun aTitleCoversItsWholeLine() {
        val text = "before\n## Title\nafter"
        val title = parseNoteeBlocks(text).filterIsInstance<NoteeBlock.Title>().single()

        assertEquals("## Title", text.substring(title.start, title.end))
    }

    // ---- DIVIDERS ----

    @Test
    fun threeDashesOrMoreAloneOnTheirLineAreADivider() {
        assertParts("---", "divider")
        assertParts("-----", "divider")
        assertParts("---  ", "divider")
        assertParts("---\r\nafter", "divider", "paragraph 'after'")
    }

    // As every block mark but the one of an item
    @Test
    fun aDividerStartsItsLine() {
        assertParts(" ---", "paragraph ' ---'")
        assertParts("  ***  ", "paragraph '  ***  '")
        assertParts("a\n ---", "paragraph 'a\n ---'")
    }

    // A phone turns -- into an em dash: —- is the --- it was typed as
    @Test
    fun anEmDashOrAnEnDashWeighsTwoDashes() {
        listOf("—-", "-—", "–-", "——", "— -", "-–-").forEach { assertParts(it, "divider") }
        assertParts("—", "paragraph '—'")
        assertParts("–", "paragraph '–'")
        assertParts("—*", "paragraph '—*'")
        assertParts("— fin", "paragraph '— fin'")
    }

    // As in markdown
    @Test
    fun threeStarsOrUnderscoresOrMarksWithSpacesBetweenThemAreADivider() {
        assertParts("***", "divider")
        assertParts("___", "divider")
        assertParts("- - -", "divider")
        assertParts("* * *", "divider")
        assertParts("_ _ _ ", "divider")
        assertParts("text\n***", "paragraph 'text'", "divider")
    }

    @Test
    fun dashesWithTextAreText() {
        assertParts("--- end", "paragraph '--- end'")
        assertParts("--", "paragraph '--'")
        assertParts("**", "paragraph '**'")
        assertParts("-*-", "paragraph '-*-'")
    }

    // A divider wins over an item, as in markdown
    @Test
    fun aDividerIsNoItemOfAList() {
        assertParts("- - -\n- a", "divider", "list - 'a'")
        assertParts("- a\n- - -\n- b", "list - 'a'", "divider", "list - 'b'")
        assertParts("- a\n* * *", "list - 'a'", "divider")
        assertParts("- -", "list - '-'")
    }

    @Test
    fun dashesUnderAParagraphAreADividerNotATitle() {
        assertParts("text\n---", "paragraph 'text'", "divider")
    }

    // ---- QUOTES ----

    @Test
    fun linesThatStartWithAnArrowAreOneQuote() {
        assertParts("> a\n> b\n>c", "quote 'a\nb\nc'")
    }

    // > is the only mark of a quote, as in markdown: a | line is text unless it makes a table
    @Test
    fun aPipeLineIsNoQuote() {
        assertParts("| a", "paragraph '| a'")
        assertParts("| Ne jamais faire les courses le ventre vide.", "paragraph '| Ne jamais faire les courses le ventre vide.'")
    }

    @Test
    fun aPipeInsideALineIsText() {
        assertParts("x | y", "paragraph 'x | y'")
    }

    @Test
    fun aQuoteEndsAtALineWithoutItsMark() {
        assertParts("> a\nb\n\n> c", "quote 'a'", "paragraph 'b'", "blank", "quote 'c'")
        assertParts("> a\n| b", "quote 'a'", "paragraph '| b'")
    }

    @Test
    fun aQuoteInterruptsAParagraphAndAPipeLineDoesNot() {
        assertParts("a\n> b", "paragraph 'a'", "quote 'b'")
        assertParts("a\n| b", "paragraph 'a\n| b'")
    }

    // Dashes without a | are no |---| line: they are a divider
    @Test
    fun dashesUnderAQuoteAreADividerNotATable() {
        assertParts("> Ne jamais faire les courses le ventre vide.\n---", "quote 'Ne jamais faire les courses le ventre vide.'", "divider")
        assertParts("| Ne jamais faire les courses le ventre vide.\n---", "paragraph '| Ne jamais faire les courses le ventre vide.'", "divider")
        assertParts("> a\n| b\n:---:", "quote 'a'", "paragraph '| b\n:---:'")
    }

    // ---- TABLES ----

    @Test
    fun aPipeLineWithADelimiterRowUnderItIsATable() {
        assertParts(
            "| a | b |\n|---|:-:|\n| 1 | 2 |\nafter",
            "table '| a | b |\n|---|:-:|\n| 1 | 2 |'",
            "paragraph 'after'"
        )
    }

    @Test
    fun aQuoteStopsWhereATableStarts() {
        assertParts("> a\n| b\n|---|", "quote 'a'", "table '| b\n|---|'")
    }

    @Test
    fun aTableInterruptsAParagraph() {
        assertParts("a\n| b |\n|---|", "paragraph 'a'", "table '| b |\n|---|'")
    }

    @Test
    fun aDelimiterRowWithoutAHeaderIsText() {
        assertParts("|---|", "paragraph '|---|'")
    }

    // As in GFM
    @Test
    fun theRowsOfATableNeedNoPipeAtTheirStartOrTheirEnd() {
        assertParts("A | B\n--- | ---\n1 | 2", "table 'A | B\n--- | ---\n1 | 2'")
        assertParts("| A | B\n---|---|\n1 | 2 |", "table '| A | B\n---|---|\n1 | 2 |'")
        assertParts("A |\n---|", "table 'A |\n---|'")
    }

    @Test
    fun aDelimiterRowOfAnotherNumberOfCellsMakesNoTable() {
        assertParts("| A | B |\n|---|---|---|", "paragraph '| A | B |\n|---|---|---|'")
        assertParts("| A |\n|---|---|", "paragraph '| A |\n|---|---|'")
        assertParts("A | B\n---", "paragraph 'A | B'", "divider")
    }

    // As every block mark but the one of an item: an indented line under an item goes on with its text
    @Test
    fun theFirstLineOfATableStartsItsLine() {
        assertParts(" a | b\n--|--", "paragraph ' a | b\n--|--'")
        assertParts("\ta | b\n--|--", "paragraph '\ta | b\n--|--'")
        assertParts("- Prix :\n  a | b\n  --|--", "list - 'Prix :\na | b\n--|--'")
    }

    // A line of dashes alone is a divider, never the delimiter row of a table
    @Test
    fun aDelimiterRowHoldsAPipe() {
        assertParts("a |\n---", "paragraph 'a |'", "divider")
        assertParts("| a |\n:---:", "paragraph '| a |\n:---:'")
    }

    // In each cell, dashes with a colon or not on each side, and spaces around them. An em dash or
    // an en dash is a dash, as a phone types it
    @Test
    fun aDelimiterRowHoldsDashesAndColonsOnly() {
        assertParts("| a | b | c |\n| :--- | :-: | --: |", "table '| a | b | c |\n| :--- | :-: | --: |'")
        assertParts("| A |\n|—-|\n| 1 |", "table '| A |\n|—-|\n| 1 |'")
        assertParts("| a | b |\n| –– | - |", "table '| a | b |\n| –– | - |'")
        listOf("| -x- |", "|:|", "| : |", "| ::-- |", "|-- -|").forEach { row ->
            assertParts("| a |\n$row", "paragraph '| a |\n$row'")
        }
        // An empty cell is no delimiter
        listOf("|---||", "| --- | |").forEach { row ->
            assertParts("| a | b |\n$row", "paragraph '| a | b |\n$row'")
        }
    }

    @Test
    fun aLineWithAPipeAfterATableIsOneMoreRowWithOrWithoutAPipeAtItsStart() {
        val table = "| Article | Prix |\n|---|---|\n| Pain | 1.20 |"
        assertParts("$table\nCafé | 6.50 |", "table '$table\nCafé | 6.50 |'")
        assertParts("$table\n| Ne pas oublier les sacs", "table '$table\n| Ne pas oublier les sacs'")
        // A delimiter row is a row as any other, as in GFM: it starts no table of its own
        assertParts("$table\n| A | B |\n|---|---|", "table '$table\n| A | B |\n|---|---|'")
    }

    @Test
    fun aTableEndsAtABlankLineALineWithoutAPipeOrALineThatStartsAnotherPart() {
        val table = "| a | b |\n|---|---|"
        assertParts("$table\n\n| c | d |", "table '$table'", "blank", "paragraph '| c | d |'")
        assertParts("$table\nafter", "table '$table'", "paragraph 'after'")
        assertParts("$table\n> c | d", "table '$table'", "quote 'c | d'")
        assertParts("$table\n# c | d", "table '$table'", "title 1 'c | d'")
        assertParts("$table\n- c | d", "table '$table'", "list - 'c | d'")
        assertParts("$table\n---", "table '$table'", "divider")
        assertParts("$table\n```c | d", "table '$table'", "unclosed fence '```c | d'")
    }

    // A \ before it, or `code` around it, makes a | a character of its cell
    @Test
    fun aPipeEscapedOrInCodeCutsNoCell() {
        assertParts("| a \\| b |\n|---|", "table '| a \\| b |\n|---|'")
        assertParts("| `a|b` | c |\n|---|---|", "table '| `a|b` | c |\n|---|---|'")
        assertParts("| ``a|`|b`` | c |\n|---|---|", "table '| ``a|`|b`` | c |\n|---|---|'")
        assertParts("| `a|b` | c |\n|---|---|---|", "paragraph '| `a|b` | c |\n|---|---|---|'")
        assertParts("a \\| b\n---|---", "paragraph 'a \\| b\n---|---'")
        assertParts("`a|b`\n---|---", "paragraph '`a|b`\n---|---'")
        // A ` that never closes, or a \ before a \, leaves the | after it out of code
        assertParts("| `a | b |\n|---|---|", "table '| `a | b |\n|---|---|'")
        assertParts("| a \\\\| b |\n|---|---|", "table '| a \\\\| b |\n|---|---|'")
        assertParts("| a | b |\n|---|---|\n`c|d`", "table '| a | b |\n|---|---|'", "paragraph '`c|d`'")
    }

    // A thread of iOS has 512 KB, and there a stack overflow cannot be caught: a table of any width
    // is read without going deeper on the stack for each of its cells. These are the rows that made
    // the delimiter pattern overflow
    @Test
    fun aVeryWideTableIsReadOnASmallStack() {
        val narrowHeader = listOf("| a\n" + "|-".repeat(5_000), "| a\n" + "| --- ".repeat(5_000) + "|")
        val wide = "|" + " a |".repeat(5_000) + "\n" + "|---".repeat(5_000) + "|"
        val failures = (narrowHeader + wide).mapNotNull { text ->
            var parts: List<String>? = null
            failureOnASmallStack { parts = partsOf(text).map { it.substringBefore(' ') } }
                ?.let { "'${text.take(12)}': $it" }
                ?: parts.takeIf { it != listOf(if (text == wide) "table" else "paragraph") }?.let { "'${text.take(12)}': $it" }
        }

        assertEquals(emptyList(), failures)
    }

    private fun failureOnASmallStack(block: () -> Unit): Throwable? {
        var failure: Throwable? = null
        val thread = Thread(null, {
            try {
                block()
            } catch (t: Throwable) {
                failure = t
            }
        }, "small stack", 256L * 1024)
        thread.start()
        thread.join()
        return failure
    }

    // Each run of ` is paired with the next one of its length once: a line of runs of many lengths
    // takes a time that grows with its length, not with its length times the number of runs
    @Test
    fun aLongLineOfCodeAndPipesIsCutInABoundedTime() {
        val header = "| " + (1..1_500).joinToString(" | ") { "`".repeat(it) } + " |"
        val text = "$header\n|---|"
        val (median, first, slowest) = millisToParse(text)

        println("A line of 1,500 runs of ` (${header.length} characters): median $median ms, first run $first ms, slowest $slowest ms")
        assertTrue(median < 100, "${header.length} characters took $median ms")
    }

    // ---- TAGS ----

    @Test
    fun aTagAloneOnItsLineIsATag() {
        assertParts(TAG, "tag '$TAG'")
        assertParts("before\n$TAG\nafter", "paragraph 'before'", "tag '$TAG'", "paragraph 'after'")
    }

    @Test
    fun aTagLeavesOutTheSpacesAroundIt() {
        val text = "  $TAG \t"
        val tag = parseNoteeBlocks(text).single() as NoteeBlock.Tag

        assertEquals(TAG, text.substring(tag.start, tag.end))
    }

    @Test
    fun aClosingBraceInAStringDoesNotEndTheTag() {
        assertParts("@var-edit-str{\"a}b\";age=\"1\"}", "tag '@var-edit-str{\"a}b\";age=\"1\"}'")
    }

    @Test
    fun bracesInsideATagAreCounted() {
        assertParts("@x{a{b}c}\nafter", "tag '@x{a{b}c}'", "paragraph 'after'")
    }

    @Test
    fun aTagCanRunOverSeveralLines() {
        val graph = "@graph-xy{\"Temps\";\n\"Paris\" = \"h\"=[1, 2] & \"°C\"=[10, 12]}"

        assertParts("$graph\nafter", "tag '$graph'", "paragraph 'after'")
    }

    @Test
    fun aLineBreakInAStringStaysInTheTag() {
        val tag = "@var-edit-str{\"line\n\nbreak\";a=\"1\"}"

        assertParts("$tag\n# After", "tag '$tag'", "title 1 'After'")
    }

    @Test
    fun twoTagsOnOneLineAreText() {
        assertParts("@a-x{1}@b-y{2}", "paragraph '@a-x{1}@b-y{2}'")
    }

    @Test
    fun aTagWithTextAfterItIsText() {
        assertParts("$TAG and more", "paragraph '$TAG and more'")
    }

    @Test
    fun anAtWithoutBracesIsText() {
        assertParts("@ home", "paragraph '@ home'")
        assertParts("@name", "paragraph '@name'")
        assertParts("mail@x{y}", "paragraph 'mail@x{y}'")
        assertParts("name{1}", "paragraph 'name{1}'")
        assertParts("@{1}", "paragraph '@{1}'")
    }

    @Test
    fun anUnclosedTagIsItsFirstLineAndTheNextLinesAreReadAsUsual() {
        assertParts(
            "@var-edit-str{\"Age\";age=\"42\"\n# After\nend",
            "unclosed tag '@var-edit-str{\"Age\";age=\"42\"'",
            "title 1 'After'",
            "paragraph 'end'"
        )
    }

    @Test
    fun aTagWithAnUnclosedStringIsUnclosed() {
        assertParts("@var{\"Age\n# After", "unclosed tag '@var{\"Age'", "title 1 'After'")
    }

    @Test
    fun aTagInterruptsAParagraph() {
        assertParts("a\n@var{\"A\"\nb", "paragraph 'a'", "unclosed tag '@var{\"A\"'", "paragraph 'b'")
    }

    @Test
    fun theEndOfATagIsFoundFromWhereItStarts() {
        val text = "before\n$TAG\nafter"
        val start = text.indexOf('@')

        assertEquals(start + TAG.length, noteeTagEnd(text, start))
        assertNull(noteeTagEnd(text, 0), "No tag starts there")
        assertNull(noteeTagEnd(text, text.length + 3), "Past the end of the text")
        assertNull(noteeTagEnd("@var{\"A\";a=\"1\"", 0), "Its braces never close")
    }

    // ---- CODE ----

    @Test
    fun aFencedBlockIsCodeWithItsLanguage() {
        assertParts(
            "```kotlin\nval x = { 1 }\n# not a title\n@x{\n```\nafter",
            "code kotlin 'val x = { 1 }\n# not a title\n@x{'",
            "paragraph 'after'"
        )
    }

    // A typo, two ` instead of three, must not turn the rest of the note into code
    @Test
    fun aFenceNeverClosedIsItsLineAloneAndTheNextLinesAreReadAsUsual() {
        assertParts(
            "# Before\n```kotlin\na\n\n# b",
            "title 1 'Before'", "unclosed fence '```kotlin'", "paragraph 'a'", "blank", "title 1 'b'"
        )
        assertParts("```", "unclosed fence '```'")
    }

    // A ``` line closes a fence opened above it, never itself
    @Test
    fun theLastLineOfANoteClosesNoFence() {
        assertParts("a\n```", "paragraph 'a'", "unclosed fence '```'")
        assertParts("``graph-bar Dépenses\nx: a\n```\n# Dimanche", "paragraph '``graph-bar Dépenses\nx: a'", "unclosed fence '```'", "title 1 'Dimanche'")
    }

    @Test
    fun aShorterLineClosesNoFence() {
        assertParts("````kotlin\nx\n```", "unclosed fence '````kotlin'", "paragraph 'x'", "unclosed fence '```'")
    }

    // The fence that opens below a closed one is closed by a line below it, never by one above
    @Test
    fun aFenceAfterAClosedOneIsClosedOnlyBelowIt() {
        assertParts("```\na\n```\n```\nb", "code  'a'", "unclosed fence '```'", "paragraph 'b'")
    }

    @Test
    fun theLanguageOfAFenceIsInSmallLetters() {
        assertParts("```Kotlin\nx\n```", "code kotlin 'x'")
    }

    // What follows the language on the fence line is kept as typed: the title of a graph
    @Test
    fun theRestOfAFenceLineIsKeptAfterItsLanguage() {
        assertParts("```Graph-Bar Dépenses du Mois {2026}\nx: [1]\n```", "code graph-bar «Dépenses du Mois {2026}» 'x: [1]'")
        assertParts("```kotlin \u00A0 a  b \t\nx\n```", "code kotlin «a  b» 'x'")
        assertParts("```graph T\r\nx\r\n```\r\n", "code graph «T» 'x'", "blank")
    }

    // graph-, api-, data- and form- are kept for the components of Notee, so that a code block never
    // becomes one later
    @Test
    fun aFenceWordUnderARootOfNoteeIsAnUnknownComponent() {
        listOf("data-csv", "data", "form", "form-x", "api", "api-x", "graph-xy", "graph-").forEach {
            assertTrue(isUnknownNoteeComponent(it), it)
        }
    }

    // The graphs of Notee 1 are known, drawn or not yet. An api comes with M7: until then it is unknown
    @Test
    fun aFenceWordOfAGraphOrOfCodeIsNoUnknownComponent() {
        listOf("graph", "graph-line", "graph-bar", "graph-pie", "graphql", "database", "forms", "kotlin", "").forEach {
            assertFalse(isUnknownNoteeComponent(it), it)
        }
    }

    @Test
    fun aFenceInterruptsAParagraph() {
        assertParts("a\n```\nb\n```", "paragraph 'a'", "code  'b'")
    }

    @Test
    fun aLongerFenceClosesAShorterOne() {
        assertParts("```\nb\n`````\nafter", "code  'b'", "paragraph 'after'")
    }

    // ```code``` on one line is text, as in markdown: it must not turn the rest of the note into code
    @Test
    fun backticksWithABacktickAfterThemOpenNoCode() {
        assertParts("```code```\nafter\n\n# Title", "paragraph '```code```\nafter'", "blank", "title 1 'Title'")
        assertParts("a\n```x`", "paragraph 'a\n```x`'")
    }

    @Test
    fun aShorterFenceDoesNotCloseALongerOne() {
        assertParts("`````md\n```\nb\n`````\nafter", "code md '```\nb'", "paragraph 'after'")
    }

    @Test
    fun anEmptyFencedBlockIsEmptyCode() {
        assertParts("```js\n```", "code js ''")
    }

    // ---- LISTS ----

    @Test
    fun linesThatStartWithADashAStarOrANumberAreOneList() {
        assertParts("- a\n* b\n1. c\n12. d\n1) e\n123) f", "list - 'a' | - 'b' | 1. 'c' | 12. 'd' | 1) 'e' | 123) 'f'")
    }

    // As in markdown, where a + is a mark too: « + de 50 personnes » is a sentence
    @Test
    fun aPlusIsNoMark() {
        assertParts("+ de 50 personnes", "paragraph '+ de 50 personnes'")
        assertParts("- a\n+ b", "list - 'a'", "paragraph '+ b'")
    }

    @Test
    fun anItemLeavesOutItsMarkAndOneSpace() {
        assertParts("-   a  ", "list - '  a  '")
        assertParts("- ", "list - ''")
    }

    @Test
    fun aMarkWithoutASpaceAfterItIsText() {
        assertParts("-a", "paragraph '-a'")
        assertParts("-", "paragraph '-'")
        assertParts("*a*", "paragraph '*a*'")
        assertParts("**bold** text", "paragraph '**bold** text'")
        assertParts("1.a", "paragraph '1.a'")
        assertParts("1 . a", "paragraph '1 . a'")
        assertParts("-- a", "paragraph '-- a'")
        assertParts("-> a", "paragraph '-> a'")
        assertParts("a. b", "paragraph 'a. b'")
    }

    // A year starts a sentence, not a list
    @Test
    fun aNumberOfFourDigitsIsText() {
        assertParts("2026. Une année", "paragraph '2026. Une année'")
        assertParts("1234) a", "paragraph '1234) a'")
        assertParts("123. a", "list 123. 'a'")
    }

    @Test
    fun aNumberOfOtherDigitsThanZeroToNineIsText() {
        assertParts("\u0661. a", "paragraph '\u0661. a'")
        assertParts("\uFF11. a", "paragraph '\uFF11. a'")
        assertParts("1 ) a\na) b", "paragraph '1 ) a\na) b'")
    }

    // Two spaces or more past the item above it, a tab counting as four
    @Test
    fun anItemIndentedPastTheOneAboveItIsItsChild() {
        assertParts(
            "- a\n  - b\n\t* c\n        1. d\n- e",
            "list - 'a' |   - 'b' |     - 'c' |       1. 'd' | - 'e'"
        )
    }

    @Test
    fun anItemIndentedByLessThanTwoSpacesMoreIsOfTheSameLevel() {
        assertParts("- a\n - b", "list - 'a' | - 'b'")
        assertParts("- a\n  - b\n   - c", "list - 'a' |   - 'b' |   - 'c'")
    }

    // Its level is the one of the item above it that is indented as much or less
    @Test
    fun anItemIndentedLessGoesBackUp() {
        assertParts("- a\n  - b\n    - c\n  - d\n- e", "list - 'a' |   - 'b' |     - 'c' |   - 'd' | - 'e'")
        assertParts("- a\n    - b\n  - c", "list - 'a' |   - 'b' |   - 'c'")
        assertParts("- a\n    - b\n   - c", "list - 'a' |   - 'b' |   - 'c'")
    }

    // A deeper item shows at the 8th level
    @Test
    fun aListIsEightLevelsDeepAtMost() {
        val text = (0..9).joinToString("\n") { "  ".repeat(it) + "- ${it + 1}" } + "\n" + "  ".repeat(7) + "- back"
        val levels = (parseNoteeBlocks(text).single() as NoteeBlock.ItemList).items.map { it.level }

        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6, 7, 7, 7, 7), levels)
    }

    @Test
    fun aTableEndsAList() {
        assertParts("- a\n- b | c\n--|--", "list - 'a'", "table '- b | c\n--|--'")
    }

    @Test
    fun anIndentedLineStartsNoList() {
        assertParts(" - a", "paragraph ' - a'")
    }

    @Test
    fun aListEndsAtALineThatIsNoItem() {
        assertParts("- a\nb", "list - 'a'", "paragraph 'b'")
        assertParts("- a\n b", "list - 'a'", "paragraph ' b'")
        assertParts("- a\n\n  b", "list - 'a'", "blank", "paragraph '  b'")
        assertParts("- a\n    \n  b", "list - 'a'", "blank", "paragraph '  b'")
        assertParts("- a\n\n- b", "list - 'a'", "blank", "list - 'b'")
        assertParts("- a\n# T", "list - 'a'", "title 1 'T'")
    }

    // An item holds text only: a line indented two spaces or more under it goes on with its text, on
    // a line of its own, whatever the line holds
    @Test
    fun anIndentedLineUnderAnItemGoesOnWithItsText() {
        assertParts("- a\n  b\n\tc", "list - 'a\nb\nc'")
        assertParts(
            "- Installer :\n  ```bash\n  npm install\n  ```\n- Lancer",
            "list - 'Installer :\n```bash\nnpm install\n```' | - 'Lancer'"
        )
        assertParts("- a\n  - b\n    c\n  d\n- e", "list - 'a' |   - 'b\nc\nd' | - 'e'")
        assertParts("1. a\n   # b\n2. c", "list 1. 'a\n# b' | 2. 'c'")
    }

    // The box stays on the line of the mark
    @Test
    fun anItemGoesOnWithoutItsLineMoving() {
        val text = "- [ ] a\n  b\nc"
        val list = parseNoteeBlocks(text).first() as NoteeBlock.ItemList
        val item = list.items.single()

        assertEquals("- [ ] a\n  b", text.substring(list.start, list.end))
        assertEquals("- [ ] a", text.substring(item.start, item.end))
        assertEquals(' ', text[item.box!!])
        assertEquals("a\nb", item.text)
    }

    @Test
    fun anItemInterruptsAParagraph() {
        assertParts("a\n- b\n1. c", "paragraph 'a'", "list - 'b' | 1. 'c'")
    }

    @Test
    fun aBoxAfterTheMarkMakesATask() {
        assertParts(
            "- [ ] a\n- [x] b\n- [X] c\n* [ ] d\n1. [x] e\n- [ ]",
            "list - [ ] 'a' | - [x] 'b' | - [x] 'c' | - [ ] 'd' | 1. [x] 'e' | - [ ] ''"
        )
    }

    @Test
    fun aBoxWithoutASpaceAfterItOrWithAnotherLetterIsText() {
        assertParts("- [x]done\n- [y] a\n- [] a\n- [ x] a", "list - '[x]done' | - '[y] a' | - '[] a' | - '[ x] a'")
    }

    @Test
    fun theBoxOfATaskIsWhereItsSpaceOrItsXIs() {
        val text = "a\n\n- [ ] b\n  - [x] c"
        val items = parseNoteeBlocks(text).filterIsInstance<NoteeBlock.ItemList>().single().items

        assertEquals(listOf(' ', 'x'), items.map { text[it.box!!] })
        assertEquals(listOf("- [ ] b", "  - [x] c"), items.map { text.substring(it.start, it.end) })
    }

    @Test
    fun aListCoversItsLines() {
        val text = "a\n- b\n  - c\nd"
        val list = parseNoteeBlocks(text).filterIsInstance<NoteeBlock.ItemList>().single()

        assertEquals("- b\n  - c", text.substring(list.start, list.end))
    }

    // ---- PARAGRAPHS AND BLANK LINES ----

    @Test
    fun slashesAndDatesStayInTheirParagraph() {
        assertParts("a/b et/ou le 03/11/2026", "paragraph 'a/b et/ou le 03/11/2026'")
        assertParts("see /a/path and https://x.org/y", "paragraph 'see /a/path and https://x.org/y'")
    }

    @Test
    fun linesThatFollowEachOtherAreOneParagraph() {
        assertParts("one\ntwo C#\nthree x | y", "paragraph 'one\ntwo C#\nthree x | y'")
    }

    @Test
    fun blankLinesSeparateParagraphs() {
        assertParts("a\n\n \n\nb", "paragraph 'a'", "blank", "paragraph 'b'")
    }

    @Test
    fun anEmptyNoteIsOneBlankLine() {
        assertParts("", "blank")
        assertParts("a\n", "paragraph 'a'", "blank")
    }

    // ---- SPACES ----

    // A space, a tab and the no-break spaces that ⌥ types on a Mac are one idea of a space
    @Test
    fun aNoBreakSpaceIsASpace() {
        assertParts("#\u00A0Titre\u202F", "title 1 'Titre'")
        assertParts("-\u00A0pain", "list - 'pain'")
        assertParts("- [\u00A0] pain\n-\u202F[x]\u00A0fait", "list - [ ] 'pain' | - [x] 'fait'")
        assertParts("-\u00A0-\u202F-", "divider")
        assertParts("a\n\u00A0\t\u202F\nb", "paragraph 'a'", "blank", "paragraph 'b'")
        assertParts("```kotlin\u00A0x\na\n```\u00A0", "code kotlin «x» 'a'")
    }

    // Any other space of Unicode is text, as it is in a sentence
    @Test
    fun anotherSpaceIsText() {
        assertParts("#\u2003Titre", "paragraph '#\u2003Titre'")
        assertParts("-\u2003pain", "paragraph '-\u2003pain'")
        assertParts("a\n\u2003\nb", "paragraph 'a\n\u2003\nb'")
    }

    // ---- THE BOM ----

    // A note saved by some editors starts with an invisible U+FEFF: the first line is read without
    // it, and the offsets still count it, as the text is never rewritten
    @Test
    fun theBomAtTheStartOfANoteIsLeftOutOfItsFirstLine() {
        val text = "\uFEFF# Courses\n- [ ] pain"
        val blocks = parseNoteeBlocks(text)

        assertParts(text, "title 1 'Courses'", "list - [ ] 'pain'")
        assertEquals("# Courses", text.substring(blocks[0].start, blocks[0].end))
        assertParts("\uFEFF- [x] a", "list - [x] 'a'")
        assertParts("\uFEFF", "blank")
    }

    // Anywhere else it is a character of the text
    @Test
    fun aBomAfterTheStartIsText() {
        assertParts("a\n\uFEFF# b", "paragraph 'a\n\uFEFF# b'")
        assertParts("\uFEFF\uFEFF# b", "paragraph '\uFEFF# b'")
    }

    // ---- LINE ENDS ----

    // As in markdown: a note written on Windows or on an old Mac reads as one written here
    @Test
    fun aCarriageReturnWithOrWithoutALineFeedEndsALine() {
        assertParts("# a\r# b\r\n# c\n# d", "title 1 'a'", "title 1 'b'", "title 1 'c'", "title 1 'd'")
        assertParts("a\r\rb", "paragraph 'a'", "blank", "paragraph 'b'")
        assertParts("- a\r\n> b\r\n---\r\n", "list - 'a'", "quote 'b'", "divider", "blank")
    }

    // The offsets stay the ones of the stored text, which is never rewritten
    @Test
    fun aPartLeavesItsLineBreakOut() {
        val text = "- [ ] a\r\n- [x] b\rc"
        val blocks = parseNoteeBlocks(text)
        val items = (blocks[0] as NoteeBlock.ItemList).items

        assertEquals(listOf("- [ ] a", "- [x] b"), items.map { text.substring(it.start, it.end) })
        assertEquals(listOf(' ', 'x'), items.map { text[it.box!!] })
        assertEquals("c", text.substring(blocks[1].start, blocks[1].end))
    }

    // ---- WHAT THE BLOCKS COVER ----

    @Test
    fun anyNoteIsCutInPartsInOrderAndNothingButSpacesOrItsBomIsLeftOut() {
        val pieces = listOf(
            "# t", "#### t", "---", "--- x", "| q", "> q", "|---|", "| a | b |", "```k", "```", TAG,
            "@x{", "}", "\"", "{", "text", "C# x", "@a{1}@b{2}", "", "  ", "😀", "\r", "\uD83D",
            "- a", "  - b", "1. c", "- [ ] d", "* [x]", "- ", "- - -", "* * *", "___", "\uFEFF",
            "a | b", "--- | ---", "|—-|", "`a|b`", "—-", "1) c", "123. x", "  x", "\t- y", "\u00A0", "\r\n", "#"
        )
        val random = Random(1)

        repeat(3_000) {
            val text = List(random.nextInt(12)) { pieces.random(random) }.joinToString(if (random.nextBoolean()) "\n" else "")
            val blocks = parseNoteeBlocks(text)

            var covered = if (text.startsWith('\uFEFF')) 1 else 0
            blocks.forEach { block ->
                assertTrue(block.start in covered..block.end && block.end <= text.length, "$block in '$text'")
                assertTrue(text.substring(covered, block.start).isBlank(), "Left out before $block in '$text'")
                covered = block.end
            }
            assertTrue(text.substring(covered).isBlank(), "Left out at the end of '$text'")
        }
    }

    // ---- SPEED ----

    // What a long note of every day holds, with a tag being typed near its top
    private fun longNote(lines: Int): String {
        val pattern = listOf(
            "# Courses de la semaine",
            "Voir le magasin ; et/ou le 03/11/2026, la phrase reste entière.",
            "Une deuxième ligne du paragraphe, avec C# et x | y.",
            "",
            "@var-edit-str{\"Budget (€)\";budget=\"80\"}",
            "@graph-xy{\"Temps\";\"Paris\" = \"h\"=[1, 2, 3] & \"°C\"=[10, 12, 11]}",
            "> Ne jamais faire les courses le ventre vide.",
            "> Une autre ligne de la citation",
            "---",
            "| Article | Qte |",
            "|---------|----:|",
            "| Pâtes   | 2   |",
            "",
            "```kotlin",
            "fun main() = println(\"}\")",
            "```",
            "## Sous-titre",
            "- un point de liste 😀",
            "  - [ ] une tâche dans la liste",
            "####### profond",
            "",
        )
        val note = List(lines) { pattern[it % pattern.size] }.toMutableList()
        note[3] = "@var{\"En cours\";a=\"1\""
        return note.joinToString("\n")
    }

    // The fastest of the runs after a warm up, the first run, and the slowest, in milliseconds
    private fun millisToParse(text: String): Triple<Double, Double, Double> {
        val first = measure { parseNoteeBlocks(text) }
        repeat(5) { parseNoteeBlocks(text) }
        val runs = List(15) { measure { parseNoteeBlocks(text) } }.sorted()
        return Triple(runs[runs.size / 2], first, runs.last())
    }

    private fun measure(block: () -> Unit): Double {
        val start = System.nanoTime()
        block()
        return (System.nanoTime() - start) / 1_000_000.0
    }

    @Test
    fun aNoteOfFiveThousandLinesIsParsedInLessThanFiftyMilliseconds() {
        val text = longNote(5_000)
        val (median, first, slowest) = millisToParse(text)

        println("5,000 lines (${text.length} characters): median $median ms, first run $first ms, slowest $slowest ms")
        assertTrue(median < 50, "5,000 lines took $median ms")
    }

    @Test
    fun fiveThousandUnclosedTagsAreStillParsedInABoundedTime() {
        val text = List(5_000) { "@x{" }.joinToString("\n")
        val (median, first, slowest) = millisToParse(text)

        println("5,000 unclosed tags: median $median ms, first run $first ms, slowest $slowest ms")
        assertTrue(median < 2_000, "5,000 unclosed tags took $median ms")
    }

    // ---- OFFSETS AFTER LONG CHARACTERS ----
    // A character that is not in the first Unicode plane takes two UTF-16 units, and every offset of
    // the app counts in units. These were PrettifyParserTest's checks of the old render language

    private fun assertTagIsFound(text: String, tag: String = TAG) {
        val found = parseNoteeBlocks(text).filterIsInstance<NoteeBlock.Tag>().map { text.substring(it.start, it.end) }
        assertEquals(listOf(tag), found, "In '$text'")
    }

    @Test
    fun aTagIsFoundAfterAnEmoji() {
        assertTagIsFound("$GRIN\n$TAG")
        assertTagIsFound("hello $GRIN\n\n$TAG\nend")
        assertTagIsFound("$GRIN$GRIN$GRIN\n$TAG")
    }

    @Test
    fun aTagIsFoundAfterEveryKindOfLongCharacter() {
        listOf(FLAG, THUMB_WITH_SKIN_TONE, FAMILY, OLD_CHINESE).forEach { character ->
            assertTagIsFound("$character\n$TAG")
        }
    }

    @Test
    fun aTagIsFoundBeforeAnEmoji() {
        assertTagIsFound("$TAG\n$GRIN")
        assertTagIsFound("$TAG\n${GRIN}end")
    }

    @Test
    fun aTagIsWholeWithAnEmojiInside() {
        val tag = "@var-edit-str{\"Age $GRIN\";age=\"4${GRIN}2\"}"
        assertTagIsFound(tag, tag)
        assertTagIsFound("$GRIN\n$tag\n$GRIN", tag)
    }

    @Test
    fun aTitleIsFoundAfterAnEmoji() {
        val text = "$GRIN\n# Title\nend"
        val title = parseNoteeBlocks(text).filterIsInstance<NoteeBlock.Title>().single()

        assertEquals("# Title", text.substring(title.start, title.end))
        assertEquals("Title", title.text)
    }

    @Test
    fun aTagIsFoundAfterHalfAnEmoji() {
        assertTagIsFound("lone high \uD83D $GRIN\n$TAG")
        assertTagIsFound("lone low \uDE00 $GRIN\n$TAG")
    }

    @Test
    fun aNoteOfSeveralPartsIsCutAtTheStartOfTheirLines() {
        val text = "# Title\n$TAG\n> quote\nplain /a/path 12\n--- end\n"

        assertParts(
            text,
            "title 1 'Title'",
            "tag '$TAG'",
            "quote 'quote'",
            "paragraph 'plain /a/path 12\n--- end'",
            "blank",
        )
    }
}

private const val GRIN = "😀"
private const val FLAG = "🇫🇷"
private const val THUMB_WITH_SKIN_TONE = "👍🏽"
private const val FAMILY = "👨‍👩‍👧"
private const val OLD_CHINESE = "𠮷"
