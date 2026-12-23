package com.melanoxy.noteelus.core.notee

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private const val FIELD = "::var[Age]{age=42}"

// How the rendered pane cuts a note into parts. Each case is something a note holds, and what the
// pane must make of it
class NoteeBlockParserTest {

    // The parts of the text, in a few words each, with the text they cover when it says more. The
    // parts inside a container are between its { }, apart by " ; "
    private fun partsOf(text: String): List<String> = partsOf(text, parseNoteeBlocks(text))

    private fun partsOf(text: String, blocks: List<NoteeBlock>): List<String> = blocks.map { block ->
        val raw = text.substring(block.start, block.end)
        when (block) {
            is NoteeBlock.Container -> "container ${block.colons} ${block.name}" + (block.label?.let { " '$it'" } ?: "") +
                (if (block.attributes.isEmpty()) "" else " " + block.attributes.joinToString(" ", "{", "}") { it.name }) +
                " {" + partsOf(text, block.blocks).joinToString(" ; ") + "}"
            is NoteeBlock.ContainerCard -> "container card '$raw' ${block.problem}"
            is NoteeBlock.Title -> "title ${block.level} '${block.text}'"
            is NoteeBlock.Divider -> "divider"
            is NoteeBlock.Quote -> "quote '${block.text}'"
            is NoteeBlock.Table -> "table '$raw'"
            is NoteeBlock.Directive -> "directive '$raw'"
            is NoteeBlock.DirectiveError -> "card '$raw' ${block.problem}" + (if (block.args.isEmpty()) "" else " ${block.args}")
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
    fun aDirectiveInATitleIsPartOfItsText() {
        assertParts("# Hi $FIELD", "title 1 'Hi $FIELD'")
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

    // ---- LINE DIRECTIVES ----

    @Test
    fun aDirectiveAloneOnItsLineIsADirective() {
        assertParts(FIELD, "directive '$FIELD'")
        assertParts("before\n$FIELD\nafter", "paragraph 'before'", "directive '$FIELD'", "paragraph 'after'")
    }

    @Test
    fun aDirectiveHasANameInSmallLettersALabelAsTypedAndAttributes() {
        val directive = parseNoteeBlocks("::Var-RO-num[Budget *(€)*]{budget=80 options=a,b #x open .y}").single() as NoteeBlock.Directive

        assertEquals("var-ro-num", directive.name)
        assertEquals("Budget *(€)*", directive.label)
        assertEquals(
            listOf("budget" to "80", "options" to "a,b", "open" to null),
            directive.attributes.map { it.name to it.value?.text }
        )
    }

    @Test
    fun theLabelAndTheBracesCanBeLeftOutAndASpaceCanGoBeforeTheBraces() {
        listOf("::toc", "::var[A]", "::var{a=1}", "::var {a=1}", "::var[A] \t{a=1}", "::var[A]\u00A0{a=1}", "::var[]{}").forEach { line ->
            assertParts(line, "directive '$line'")
        }
    }

    @Test
    fun anIndentedDirectiveIsAParagraphAndTheSpacesAfterADirectiveAreLeftOutOfIt() {
        assertParts("  $FIELD", "paragraph '  $FIELD'")
        assertParts("\t$FIELD", "paragraph '\t$FIELD'")

        val text = "$FIELD \t"
        val directive = parseNoteeBlocks(text).single() as NoteeBlock.Directive
        assertEquals(FIELD, text.substring(directive.start, directive.end))
    }

    private fun valuesOf(line: String) = (parseNoteeBlocks(line).single() as NoteeBlock.Directive).attributes.map { it.value }

    @Test
    fun aValueIsOfTheKindItIsWrittenIn() {
        val values = valuesOf("::x{a=80 b=\"x y\" c=“x}” d=«  x  » e= f=\"Super U\",marché g=\${a + \"}\"} h=D:\\ i=}")

        assertEquals(
            listOf(
                NoteeValueKind.Bare to "80", NoteeValueKind.Quoted to "x y", NoteeValueKind.Quoted to "x}",
                NoteeValueKind.Quoted to "x", NoteeValueKind.Empty to "", NoteeValueKind.Mixed to "\"Super U\",marché",
                NoteeValueKind.Computed to "\${a + \"}\"}", NoteeValueKind.Bare to "D:\\", NoteeValueKind.Empty to "",
            ),
            values.map { it!!.kind to it.text }
        )
    }

    @Test
    fun spacesCanGoAroundTheEqualsAndAnEqualsAloneIsAnEmptyValue() {
        listOf("::var{budget = 80}", "::var{\u00A0budget\t=\u00A080 }").forEach { line ->
            assertEquals(listOf("80"), valuesOf(line).map { it?.text }, line)
        }
        assertEquals(listOf("", "Jean"), valuesOf("::var{nom= prenom=Jean}").map { it?.text })
        assertEquals(listOf("", "Jean"), valuesOf("::var{nom= prenom = Jean}").map { it?.text })
        assertEquals(listOf("Jean"), valuesOf("::var{nom= Jean}").map { it?.text })
    }

    @Test
    fun aStringKeepsWhatItEscapesAndAnyOtherBackslash() {
        assertEquals(
            listOf("a\"b", "C:\\Users", "a\\b", "a»b", "a”b", "C:\\Users\\Moi"),
            valuesOf("::x{a=\"a\\\"b\" b=\"C:\\Users\" c=“a\\\\b” d=«a\\»b» e=”a\\”b“ f=C:\\Users\\Moi}").map { it?.text }
        )
    }

    // What a field writes over: its value, quotes in, where the note holds it
    @Test
    fun aValueIsWhereItIsTyped() {
        val text = "\uFEFF# T\r\n::var[A]{a=1 b=\"x y\" c= d=e}"
        val values = parseNoteeBlocks(text).filterIsInstance<NoteeBlock.Directive>().single().attributes.map { it.value!! }

        assertEquals(listOf("1", "\"x y\"", "", "e"), values.map { text.substring(it.start, it.end) })
        assertEquals(text.indexOf("c=") + 2, values[2].start)
    }

    @Test
    fun aBracketOrABraceInsideALabelOrAStringDoesNotEndIt() {
        val line = "::var[a [b] \\] c]{a=\"x}y\" b=«]»}"
        assertParts(line, "directive '$line'")
    }

    @Test
    fun aDirectiveThatDoesNotReadIsACardOnItsLineAndTheNextLinesAreReadAsUsual() {
        assertParts(
            "::var[Age]{age=42\n# After\nend",
            "card '::var[Age]{age=42' UnclosedAttributes",
            "title 1 'After'",
            "paragraph 'end'"
        )
    }

    @Test
    fun eachCardSaysWhyItsLineIsNoDirective() {
        listOf(
            "::var[Pas fermé{budget=80}" to "UnclosedLabel",
            "::var[a]]" to "TextAfter",
            "::var[A]{a=1" to "UnclosedAttributes",
            "::var[A]{a=\${b" to "UnclosedAttributes",
            "::var[A]{a=\"x}" to "UnclosedQuote",
            "::var[Dossier]{d=\"D:\\\"}" to "UnclosedQuote",
            "::var[Budget]{budget=80} // à revoir" to "TextAfter",
            "::var[A]{a=1}::var[B]{b=2}" to "TextAfter",
            "::var-[A]{a=1}" to "TextAfter",
            "::var[Nb]{nb-personnes=3}" to "NotInAName [-]",
            "::x{a{b}c}" to "NotInAName [{]",
            "::x{a\"b\"}" to "NotInAName [\"]",
            "::var[Prix]{p=1 200}" to "NotAName [200]",
            "::var[Tel]{tel=06 12 34 56 78}" to "NotAName [12]",
            "::x{-a}" to "NotAName [-a]",
            "::var[A]{a=b{c}" to "NotInAValue [{]",
            "::var[A]{a=`b`}" to "NotInAValue [`]",
            "::var[A]{a=x»}" to "NotInAValue [»]",
            "::var[A]{a==b}" to "NotInAValue [=]",
            "::var[A]{a=\${b}c}" to "NotInAValue [c]",
        ).forEach { (line, problem) -> assertParts(line, "card '$line' $problem") }
    }

    // A directive holds one line: it never takes the lines after it
    @Test
    fun aStringEndsAtTheEndOfItsLine() {
        assertParts(
            "::var[A]{a=\"line\nbreak\"}\n# After",
            "card '::var[A]{a=\"line' UnclosedQuote",
            "paragraph 'break\"}'",
            "title 1 'After'"
        )
    }

    @Test
    fun aDirectiveOrItsCardInterruptsAParagraphAndEndsATable() {
        assertParts("a\n$FIELD\nb", "paragraph 'a'", "directive '$FIELD'", "paragraph 'b'")
        assertParts("a\n::var[A\nb", "paragraph 'a'", "card '::var[A' UnclosedLabel", "paragraph 'b'")
        assertParts("| a |\n|---|\n$FIELD", "table '| a |\n|---|'", "directive '$FIELD'")
    }

    @Test
    fun aLineWithoutALetterAfterItsTwoColonsIsText() {
        listOf("@ home", "@name", "mail@x{y}", "name{1}", "@{1}").forEach { assertParts(it, "paragraph '$it'") }
        listOf("::", ":: var", "::1[x]", "::-x", "::é[x]", "::_x", "a::b[1]", ":var[x]").forEach { line ->
            assertParts(line, "paragraph '$line'")
        }
    }

    // Nothing reads them any more: they are typed text, as any other
    @Test
    fun aTagOfBeforeNotee1IsAParagraph() {
        listOf("@var-edit-str{\"Age\";age=\"42\"}", "@var{\"Age\"; age = 42}", "@media-img{\"x.jpg\"}", "@x{a{b}c}").forEach { tag ->
            assertParts(tag, "paragraph '$tag'")
        }
        assertParts(
            "@var-edit-str{\"Age\";age=\"42\"\n# After\nend",
            "paragraph '@var-edit-str{\"Age\";age=\"42\"'", "title 1 'After'", "paragraph 'end'"
        )
        assertParts("@graph-xy{\"T\";\n\"P\" = [1]}\nafter", "paragraph '@graph-xy{\"T\";\n\"P\" = [1]}\nafter'")
    }

    @Test
    fun theDirectiveOfALineIsFoundFromWhereItStarts() {
        val text = "before\n$FIELD\r\nafter"
        val start = text.indexOf("::")

        assertEquals(start + FIELD.length, noteeDirectiveAt(text, start)?.end)
        assertEquals(1, noteeDirectiveAt("\uFEFF$FIELD", 1)?.start, "After a BOM")
        assertNull(noteeDirectiveAt(text, 0), "No directive starts there")
        assertNull(noteeDirectiveAt(text, start + 1), "Not at the start of its line")
        assertNull(noteeDirectiveAt("a $FIELD", 2), "In the middle of a line")
        assertNull(noteeDirectiveAt("\uFEFF$FIELD", 0), "Before the BOM")
        assertNull(noteeDirectiveAt(text, text.length + 3), "Past the end of the text")
        assertNull(noteeDirectiveAt("::var[A]{a=1", 0), "Its braces never close")
    }

    // Plain loops: a directive of any length or depth takes no room on the stack
    @Test
    fun aVeryLongOrDeepDirectiveIsReadOnASmallStack() {
        val lines = listOf(
            "::x[" + "[".repeat(5_000) + "]".repeat(5_001),
            "::x{" + (1..5_000).joinToString(" ") { "a$it=\"b\"" } + "}",
            "::x{a=" + "\"b\",".repeat(5_000) + "}",
            "::x{a=\${" + "{".repeat(5_000) + "}".repeat(5_001) + "}",
        )
        val failures = lines.mapNotNull { line ->
            var parts: List<String>? = null
            failureOnASmallStack { parts = partsOf(line).map { it.substringBefore(' ') } }
                ?.let { "'${line.take(12)}': $it" }
                ?: parts.takeIf { it != listOf("directive") }?.let { "'${line.take(12)}': $it" }
        }

        assertEquals(emptyList(), failures)
    }

    // ---- CONTAINERS ----

    // Conformance 21
    @Test
    fun aContainerHoldsTheBlocksBetweenItsOpenerAndItsCloser() {
        assertParts(
            ":::details[Titre]\n\n- a\n\n:::\naprès",
            "container 3 details 'Titre' {blank ; list - 'a' ; blank}",
            "paragraph 'après'"
        )
        assertParts(":::details[A]\n:::", "container 3 details 'A' {}")
    }

    @Test
    fun aContainerHasANameInSmallLettersALabelAsTypedAndAttributes() {
        assertParts(":::Details[Mon *titre*]{open}\nx\n:::", "container 3 details 'Mon *titre*' {open} {paragraph 'x'}")
        assertParts(":::details{open}\nx\n:::", "container 3 details {open} {paragraph 'x'}")
        assertParts(":::foo\nx\n:::", "container 3 foo {paragraph 'x'}")
        assertParts(":::details[A] {open}  \nx\n:::  ", "container 3 details 'A' {open} {paragraph 'x'}")
    }

    // Conformance 22: a typo never takes the rest of the note into a section
    @Test
    fun aContainerNeverClosedIsACardAndItsBlocksAreReadWhereTheyAre() {
        assertParts(
            ":::details[Notes]\n- farine\n# Étapes",
            "container card ':::details[Notes]' NeverClosed",
            "list - 'farine'",
            "title 1 'Étapes'"
        )
        // Conformance 24: one colon too many on a field
        assertParts(
            ":::var[Budget]{budget=80}\n# Dimanche",
            "container card ':::var[Budget]{budget=80}' NeverClosed",
            "title 1 'Dimanche'"
        )
    }

    // Conformance 28
    @Test
    fun aCloserWithNothingToCloseIsACard() {
        assertParts("texte\n:::\nsuite", "paragraph 'texte'", "container card ':::' NothingToClose", "paragraph 'suite'")
        assertParts(":::", "container card ':::' NothingToClose")
        assertParts("::::  ", "container card '::::  ' NothingToClose")
    }

    // Conformance 23 and 25: to nest, the outer one takes more colons
    @Test
    fun aCloserClosesTheInnermostContainerOpenedWithNoMoreColons() {
        assertParts(
            "::::details[Notes]\ntexte\n:::",
            "container card '::::details[Notes]' NeverClosed",
            "paragraph 'texte'",
            "container card ':::' NothingToClose"
        )
        assertParts(
            "::::details[A]\n:::details[B]\nx\n:::\ny\n::::",
            "container 4 details 'A' {container 3 details 'B' {paragraph 'x'} ; paragraph 'y'}"
        )
        // A longer closer closes a shorter opener
        assertParts(":::details[A]\nx\n:::::", "container 3 details 'A' {paragraph 'x'}")
        assertParts(
            ":::details[A]\n:::details[B]\nx\n:::\n:::",
            "container 3 details 'A' {container 3 details 'B' {paragraph 'x'}}"
        )
    }

    // The containers opened inside the one that closes, and still open, are cards: their blocks
    // stay where they are
    @Test
    fun theContainersStillOpenInsideOneThatClosesAreCards() {
        assertParts(
            ":::details[A]\n::::details[B]\nx\n:::\ny",
            "container 3 details 'A' {container card '::::details[B]' NeverClosed ; paragraph 'x'}",
            "paragraph 'y'"
        )
        assertParts(
            ":::a\n::::b\n:::::c\nx\n:::",
            "container 3 a {container card '::::b' NeverClosed ; container card ':::::c' NeverClosed ; paragraph 'x'}"
        )
    }

    // Conformance 26 and 27: a fence is read first, and a ::: line inside its body is code
    @Test
    fun aFenceInsideAContainerIsReadFirst() {
        assertParts(
            ":::details[Code]\n```kotlin\nfun main() {}\n:::\n# Dimanche",
            "container 3 details 'Code' {unclosed fence '```kotlin' ; paragraph 'fun main() {}'}",
            "title 1 'Dimanche'"
        )
        assertParts(
            ":::details[Doc]\n```markdown\n:::\n```\n:::",
            "container 3 details 'Doc' {code markdown ':::'}"
        )
        // A fence closed below the closer of its container runs to its own closer
        assertParts(
            ":::details[A]\n```\n:::\n```",
            "container card ':::details[A]' NeverClosed",
            "code  ':::'"
        )
    }

    // A ::: line is a part of its own: it ends the part above it
    @Test
    fun aContainerLineEndsTheParagraphTheListTheQuoteAndTheTableAboveIt() {
        assertParts("a\n:::details[A]\nb\n:::", "paragraph 'a'", "container 3 details 'A' {paragraph 'b'}")
        assertParts(":::details[A]\nb\n:::\nc", "container 3 details 'A' {paragraph 'b'}", "paragraph 'c'")
        assertParts(":::details[A]\n- b\n:::", "container 3 details 'A' {list - 'b'}")
        assertParts(":::details[A]\n> b\n:::", "container 3 details 'A' {quote 'b'}")
        assertParts(":::d[a|b]\n| a |\n|---|\n:::d|e", "container card ':::d[a|b]' NeverClosed", "table '| a |\n|---|'", "card ':::d|e' TextAfter")
        assertParts(":::details[A]\n| a |\n|---|\n:::", "container 3 details 'A' {table '| a |\n|---|'}")
    }

    // Lines of an item hold text only
    @Test
    fun anIndentedContainerLineIsText() {
        assertParts(" :::\n :::details[A]", "paragraph ' :::\n :::details[A]'")
        assertParts("- a\n  :::details[A]\n  :::", "list - 'a\n:::details[A]\n:::'")
    }

    @Test
    fun aLineOfColonsWithoutANameOrWithTextAfterItIsNoContainerLine() {
        listOf("::: x", ":::1", ":::-)", ":::é[x]", ":: :", "::").forEach { line -> assertParts(line, "paragraph '$line'") }
    }

    // As a ::name line, a :::name line that does not read is a card that says why, and opens nothing
    @Test
    fun anOpenerThatDoesNotReadIsACardThatSaysWhy() {
        assertParts(
            ":::details[Titre\nx\n:::",
            "card ':::details[Titre' UnclosedLabel",
            "paragraph 'x'",
            "container card ':::' NothingToClose"
        )
        assertParts(":::details[A] suite", "card ':::details[A] suite' TextAfter")
        assertParts(":::details{a-b}", "card ':::details{a-b}' NotInAName [-]")
    }

    // A ninth container inside eight is a card, and opens nothing: the closer after it closes the
    // eighth
    @Test
    fun containersAreEightDeepAtMost() {
        val openers = (9 downTo 1).map { ":".repeat(it + 2) + "a$it" }
        val text = (openers + "x" + (1..9).map { ":".repeat(it + 2) }).joinToString("\n")
        var parts = partsOf(text).single()
        repeat(8) { level ->
            assertTrue(parts.startsWith("container ${11 - level} a${9 - level} {"), "Level $level of '$parts'")
            parts = parts.substringAfter('{').removeSuffix("}")
        }
        assertEquals("container card ':::a1' TooDeep ; paragraph 'x' ; container card ':::' NothingToClose", parts)
    }

    // Conformance 29
    @Test
    fun threeThousandOpenersAreThreeThousandCardsOnASmallStack() {
        val text = List(3_000) { ":::a" }.joinToString("\n")
        var parts: List<String>? = null
        val failure = failureOnASmallStack { parts = partsOf(text) }

        assertNull(failure)
        assertEquals(List(8) { "container card ':::a' NeverClosed" } + List(2_992) { "container card ':::a' TooDeep" }, parts)
    }

    // The containers open sit on a list, never on the stack of the parser
    @Test
    fun threeThousandNestedContainersAreReadOnASmallStack() {
        val texts = listOf(
            (3_000 downTo 1).joinToString("\n") { ":".repeat(it + 2) + "a" } + "\nx\n" + (1..3_000).joinToString("\n") { ":".repeat(it + 2) },
            List(3_000) { ":::a\n" }.joinToString("") + "x\n" + List(3_000) { ":::\n" }.joinToString(""),
            List(3_000) { "::::a\n:::\n" }.joinToString(""),
        )
        val failures = texts.mapNotNull { text ->
            var depth = 0
            failureOnASmallStack {
                var blocks = parseNoteeBlocks(text)
                while (true) {
                    blocks = blocks.filterIsInstance<NoteeBlock.Container>().singleOrNull()?.blocks ?: break
                    depth++
                }
            }?.let { "'${text.take(12)}': $it" } ?: "'${text.take(12)}' is $depth deep".takeIf { depth > 8 }
        }

        assertEquals(emptyList(), failures)
    }

    // One forward pass: 4 times as many lines take about 4 times as long, never 16. The patterns of
    // section 4.5: never closed, pairs, mismatched colons, stray closers, nesting
    @Test
    fun aNoteOfContainersIsReadInATimeThatGrowsWithItsLength() {
        val patterns = listOf(":::a\nx\n", ":::a\nx\n:::\n", "::::a\nx\n:::\n", ":::\n", ":::a\n", "::::a\n:::b\n::::\n")
        val ratios = patterns.associateWith { pattern ->
            val ratio = ratioOfTimesToParse(pattern.repeat(5_000), pattern.repeat(20_000))
            // Measured once more when it runs over: another program can slow one measure down, not two
            ratio.takeIf { it < 6 } ?: ratioOfTimesToParse(pattern.repeat(5_000), pattern.repeat(20_000))
        }

        println("4 times as many lines of containers take ${ratios.values} times as long")
        assertTrue(ratios.values.all { it < 6 }, "4 times as many lines take $ratios times as long")
    }

    // Each line of a table is cut into its cells once: 4 times as many columns take about 4 times as
    // long, never 16
    @Test
    fun aTableIsReadInATimeThatGrowsWithItsWidth() {
        fun table(columns: Int) = "Table: t\n" + "| a ".repeat(columns) + "|\n" + "|:--".repeat(columns) + "|\n" +
            List(3) { "| =sum(t.a) ".repeat(columns) + "|" }.joinToString("\n")
        val ratio = ratioOfTimesToParse(table(2_000), table(8_000)).takeIf { it < 6 } ?: ratioOfTimesToParse(table(2_000), table(8_000))

        println("A table 4 times as wide takes $ratio times as long")
        assertTrue(ratio < 6, "A table 4 times as wide takes $ratio times as long")
    }

    // How many times as long the long text takes as the short one: the best of a few runs of each,
    // taken in turns once the JIT has made the parser fast for both
    private fun ratioOfTimesToParse(shortText: String, longText: String): Double {
        repeat(3) {
            parseNoteeBlocks(shortText)
            parseNoteeBlocks(longText)
        }
        var short = Double.MAX_VALUE
        var long = Double.MAX_VALUE
        repeat(11) {
            short = minOf(short, measure { parseNoteeBlocks(shortText) })
            long = minOf(long, measure { parseNoteeBlocks(longText) })
        }
        return long / short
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
    fun anItemLeavesOutItsMarkAndTheSpacesAfterIt() {
        assertParts("-   a  ", "list - 'a  '")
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

    // As ws+ in the grammar: any number of spaces go after the mark, and after the box
    @Test
    fun anyNumberOfSpacesGoAfterTheMarkAndAfterTheBox() {
        assertParts("-  [ ] pain\n- \t[x] fait\n-   b\n1.  [ ]   c", "list - [ ] 'pain' | - [x] 'fait' | - 'b' | 1. [ ] 'c'")
        val item = (parseNoteeBlocks("-  [ ] pain").single() as NoteeBlock.ItemList).items.single()
        assertEquals(4, item.box)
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
            "# t", "#### t", "---", "--- x", "| q", "> q", "|---|", "| a | b |", "```k", "```", FIELD,
            "@x{", "}", "\"", "{", "text", "C# x", "@a{1}@b{2}", "", "  ", "😀", "\r", "\uD83D",
            "::x{", "::var[", "{a=\"", "::", ":::d", "::var[A]{a=\"x y\"} t", "::y", "]", "=",
            "- a", "  - b", "1. c", "- [ ] d", "* [x]", "- ", "- - -", "* * *", "___", "\uFEFF",
            "a | b", "--- | ---", "|—-|", "`a|b`", "—-", "1) c", "123. x", "  x", "\t- y", "\u00A0", "\r\n", "#",
            ":::", "::::", ":::details[a]{open}", "::::d[x]", ":::a\n:::", ":::d[", "Table: t",
        )
        val random = Random(1)

        repeat(3_000) {
            val text = List(random.nextInt(12)) { pieces.random(random) }.joinToString(if (random.nextBoolean()) "\n" else "")
            assertCutInOrder(text, parseNoteeBlocks(text), from = if (text.startsWith('\uFEFF')) 1 else 0, to = text.length)
        }
    }

    // The blocks cover the text from from to to in order, and leave out only spaces. Inside a
    // container, its blocks cover the lines between its opener and its closer
    private fun assertCutInOrder(text: String, blocks: List<NoteeBlock>, from: Int, to: Int) {
        var covered = from
        blocks.forEach { block ->
            assertTrue(block.start in covered..block.end && block.end <= to, "$block in '$text'")
            assertTrue(text.substring(covered, block.start).isBlank(), "Left out before $block in '$text'")
            if (block is NoteeBlock.Container) {
                val openerEnd = text.indexOfAny(charArrayOf('\n', '\r'), block.start)
                val closerStart = maxOf(text.lastIndexOf('\n', block.end - 1), text.lastIndexOf('\r', block.end - 1)) + 1
                assertCutInOrder(text, block.blocks, openerEnd, closerStart)
            }
            covered = block.end
        }
        assertTrue(text.substring(covered, to).isBlank(), "Left out at the end of '$text'")
    }

    // ---- SPEED ----

    // What a long note of every day holds, with a field being typed near its top
    private fun longNote(lines: Int): String {
        val pattern = listOf(
            "# Courses de la semaine",
            "Voir le magasin ; et/ou le 03/11/2026, la phrase reste entière.",
            "Une deuxième ligne du paragraphe, avec C# et x | y.",
            "",
            "::var[Budget (€)]{budget=80}",
            "```graph-line Temps",
            "x: [1, 2, 3]",
            "y: [10, 12, 11]",
            "```",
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
        note[3] = "::var[En cours]{a=\"1"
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

    // A line that started a tag of before Notee 1 was read to the end of the note when its braces
    // never closed, so that thousands of them took a time that grew as the square of their number. A
    // directive is read on its own line only
    @Test
    fun sixteenThousandLinesOfAnUnclosedTagOrDirectiveAreParsedInLessThanFiftyMilliseconds() {
        val medians = listOf("@a{", "@var{\"x", "::x{", "::var[x", "::x{a=\"b").associateWith { line ->
            val text = List(16_000) { line }.joinToString("\n")
            val (median, first, slowest) = millisToParse(text)
            println("16,000 lines '$line': median $median ms, first run $first ms, slowest $slowest ms")
            median
        }

        assertTrue(medians.values.all { it < 50 }, "16,000 lines took $medians ms")
    }

    // ---- OFFSETS AFTER LONG CHARACTERS ----
    // A character that is not in the first Unicode plane takes two UTF-16 units, and every offset of
    // the app counts in units. These were PrettifyParserTest's checks of the old render language

    private fun assertDirectiveIsFound(text: String, directive: String = FIELD) {
        val found = parseNoteeBlocks(text).filterIsInstance<NoteeBlock.Directive>().map { text.substring(it.start, it.end) }
        assertEquals(listOf(directive), found, "In '$text'")
    }

    @Test
    fun aDirectiveIsFoundAfterAnEmoji() {
        assertDirectiveIsFound("$GRIN\n$FIELD")
        assertDirectiveIsFound("hello $GRIN\n\n$FIELD\nend")
        assertDirectiveIsFound("$GRIN$GRIN$GRIN\n$FIELD")
    }

    @Test
    fun aDirectiveIsFoundAfterEveryKindOfLongCharacter() {
        listOf(FLAG, THUMB_WITH_SKIN_TONE, FAMILY, OLD_CHINESE).forEach { character ->
            assertDirectiveIsFound("$character\n$FIELD")
        }
    }

    @Test
    fun aDirectiveIsFoundBeforeAnEmoji() {
        assertDirectiveIsFound("$FIELD\n$GRIN")
        assertDirectiveIsFound("$FIELD\n${GRIN}end")
    }

    @Test
    fun aDirectiveIsWholeWithAnEmojiInside() {
        val directive = "::var[Age $GRIN]{age=\"4${GRIN}2\"}"
        assertDirectiveIsFound(directive, directive)
        assertDirectiveIsFound("$GRIN\n$directive\n$GRIN", directive)
    }

    @Test
    fun aTitleIsFoundAfterAnEmoji() {
        val text = "$GRIN\n# Title\nend"
        val title = parseNoteeBlocks(text).filterIsInstance<NoteeBlock.Title>().single()

        assertEquals("# Title", text.substring(title.start, title.end))
        assertEquals("Title", title.text)
    }

    @Test
    fun aDirectiveIsFoundAfterHalfAnEmoji() {
        assertDirectiveIsFound("lone high \uD83D $GRIN\n$FIELD")
        assertDirectiveIsFound("lone low \uDE00 $GRIN\n$FIELD")
    }

    @Test
    fun aNoteOfSeveralPartsIsCutAtTheStartOfTheirLines() {
        val text = "# Title\n$FIELD\n> quote\nplain /a/path 12\n--- end\n"

        assertParts(
            text,
            "title 1 'Title'",
            "directive '$FIELD'",
            "quote 'quote'",
            "paragraph 'plain /a/path 12\n--- end'",
            "blank",
        )
    }
    // ---- THE READING THE PANE AND THE EDITOR'S HINTS SHARE ----

    // Each text gets its own reading: after another of the same length and the same hash ("Aa" and
    // "BB" hash alike), and again once five others were read and it is no longer kept
    @Test
    fun aSharedReadingIsAlwaysTheOneOfItsOwnText() {
        val first = "# Aa\n\n| Aa | b |\n|---|---|\n| 1 | 2 |\n\nTable: x\n\n| a |\n|---|\n| 3 |"
        val second = first.replace("Aa", "BB")
        assertEquals(first.hashCode(), second.hashCode())
        assertEquals(first.length, second.length)
        assertEquals(parseNoteeBlocks(first), noteeSharedBlocksOf(first))
        assertEquals(parseNoteeBlocks(second), noteeSharedBlocksOf(second))
        assertEquals(parseNoteeBlocks(first), noteeSharedBlocksOf(first))
        val hints = noteeBlocksAndHintsOf(first).second
        assertTrue(hints.isNotEmpty())
        (1..5).forEach { noteeSharedBlocksOf("# autre $it") }
        assertEquals(parseNoteeBlocks(first), noteeSharedBlocksOf(first))
        assertEquals(hints, noteeBlocksAndHintsOf(first).second)
        assertEquals(parseNoteeBlocks(second), noteeSharedBlocksOf(second))
        // The same text in another string is the same reading
        assertSame(noteeBlocksAndHintsOf(first), noteeBlocksAndHintsOf(String(first.toCharArray())))
    }

    // Two threads that ask for one text at once share one reading, made once: the second waits for
    // the first instead of reading it again, and neither waits for ever. A reading that failed is
    // made again by the next one that asks
    @Test
    fun twoThreadsShareOneReadingAndAFailedReadingIsMadeAgain() {
        val text = "# Deux fils\n\n- un\n- deux"
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val readings = AtomicInteger()
        noteeParseProbe = { length ->
            if (length == text.length) {
                readings.incrementAndGet()
                started.countDown()
                release.await(5, TimeUnit.SECONDS)
            }
        }
        val pool = Executors.newFixedThreadPool(2)
        try {
            val first = pool.submit<Pair<List<NoteeBlock>, List<NoteeEditorHint>>> { noteeBlocksAndHintsOf(text) }
            assertTrue(started.await(5, TimeUnit.SECONDS))
            val second = pool.submit<Pair<List<NoteeBlock>, List<NoteeEditorHint>>> { noteeBlocksAndHintsOf(text) }
            Thread.sleep(200)
            assertFalse(second.isDone, "the second waits for the first's reading")
            release.countDown()
            assertSame(first.get(5, TimeUnit.SECONDS), second.get(5, TimeUnit.SECONDS))
            assertEquals(1, readings.get())
        } finally {
            noteeParseProbe = null
            pool.shutdownNow()
        }
        assertEquals(parseNoteeBlocks(text), noteeSharedBlocksOf(text))

        val failing = "# Échoue une fois"
        var fails = 1
        noteeParseProbe = { length -> if (length == failing.length && fails-- > 0) throw IllegalStateException("une fois") }
        try {
            assertFailsWith<IllegalStateException> { noteeBlocksAndHintsOf(failing) }
            assertEquals(parseNoteeBlocks(failing), noteeSharedBlocksOf(failing))
        } finally {
            noteeParseProbe = null
        }
    }
}

private const val GRIN = "😀"
private const val FLAG = "🇫🇷"
private const val THUMB_WITH_SKIN_TONE = "👍🏽"
private const val FAMILY = "👨‍👩‍👧"
private const val OLD_CHINESE = "𠮷"
