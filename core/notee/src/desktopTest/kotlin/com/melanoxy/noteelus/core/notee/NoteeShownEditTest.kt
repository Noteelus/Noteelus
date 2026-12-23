package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// What the pane writes into a paragraph when its shown text changes (docs/design/pane-editable.md),
// and the map from the shown text to the note that it reads it by
class NoteeShownEditTest {

    // The values of the note: a name it does not know shows as a chip
    private val values = mapOf("budget" to "80", "reste / 3" to "4.5", "n" to "88")

    private fun valueOf(source: String) = values[source]?.let { NoteeShownValue(it, isChip = false) } ?: NoteeShownValue("#NOM?", isChip = true)

    private fun shownOf(source: String) = parseNoteeInline(source, ::valueOf).text

    // The source once from until to of its shown text is replaced by typed, or null when nothing is written
    private fun change(source: String, from: Int, to: Int, typed: String): String? =
        noteeSourceEditOf(source, from, to, typed, ::valueOf)?.let { source.replaceRange(it.start, it.end, it.text) }

    private fun typeAt(source: String, caret: Int, typed: String) = change(source, caret, caret, typed)

    private fun typeAtEnd(source: String, typed: String) = typeAt(source, shownOf(source).length, typed)

    private fun typeAfter(source: String, shown: String, typed: String) = typeAt(source, at(source, shown) + shown.length, typed)

    private fun replace(source: String, shown: String, typed: String) = at(source, shown).let { change(source, it, it + shown.length, typed) }

    private fun delete(source: String, shown: String) = replace(source, shown, "")

    private fun at(source: String, shown: String) = shownOf(source).indexOf(shown).also { check(it >= 0) { "« $shown » is not shown by $source" } }

    // ---- THE DESIGN'S EXAMPLES ----

    @Test
    fun e1TypedTextAtTheEndIsWrittenAtTheEnd() {
        assertEquals("Sur \$budget €, il reste encore", typeAtEnd("Sur \$budget €, il reste", " encore"))
    }

    @Test
    fun e2TypedTextTakesTheStyleOfTheCharacterBeforeIt() {
        assertEquals("avant **midi!**", typeAfter("avant **midi**", "midi", "!"))
    }

    @Test
    fun e3AStyleLeftEmptyLosesItsMarks() {
        assertEquals("a  c", delete("a **b** c", "b"))
    }

    @Test
    fun e4AValueIsDeletedWholeOrNotAtAll() {
        assertEquals("Sur 80 €", shownOf("Sur \$budget €"))
        assertEquals("Sur  €", delete("Sur \$budget €", "80"))
        assertNull(delete("Sur \$budget €", "0"))
    }

    @Test
    fun e5ATypedListMarkStaysAParagraph() {
        assertEquals("\\- à voir", typeAtEnd("", "- à voir"))
        assertEquals("avant\n\\- à voir", typeAtEnd("avant\n", "- à voir"))
        assertTrue(readsAsNoteeParagraphs("avant\n\\- à voir"))
    }

    @Test
    fun e6ATypedNameShowsAsTyped() {
        assertEquals("Prix \\\$budget", typeAtEnd("Prix ", "\$budget"))
        assertEquals("Prix \$budget", shownOf("Prix \\\$budget"))
        assertEquals("Prix 5 \$", typeAtEnd("Prix ", "5 \$"))
    }

    @Test
    fun e7TypedStarsMakeNoBold() {
        assertEquals("x \\*a\\*", typeAtEnd("x ", "*a*"))
    }

    @Test
    fun e8NothingIsTypedThatWouldReadAnotherName() {
        assertEquals("\${budget}k", typeAtEnd("\$budget", "k"))
        assertEquals("\$budget ", typeAtEnd("\$budget", " "))
        assertEquals("\$budget€", typeAtEnd("\$budget", "€"))
    }

    // ---- EACH INLINE CONSTRUCT ----

    @Test
    fun boldItalicStrike() {
        assertEquals("**axb**", typeAfter("**ab**", "a", "x"))
        assertEquals("un  ici", delete("un *mot* ici", "mot"))
        assertEquals("un *mots* ici", typeAfter("un *mot* ici", "mot", "s"))
        assertEquals("~~vieux!~~", typeAtEnd("~~vieux~~", "!"))
        assertEquals("", delete("~~vieux~~", "vieux"))
        assertEquals("**gr**", delete("**gras**", "as"))
    }

    @Test
    fun underlineColoursAndHighlight() {
        assertEquals(" x", delete(":u[mot] x", "mot"))
        assertEquals(":u[mots] x", typeAfter(":u[mot] x", "mot", "s"))
        assertEquals("", delete(":red[rouge]", "rouge"))
        assertEquals(":green[vert clair]", typeAtEnd(":green[vert]", " clair"))
        assertEquals(":blue[ble]", delete(":blue[bleu]", "u"))
        assertEquals(" b", delete(":hl[clé] b", "clé"))
        assertEquals(":hl[clés] b", typeAfter(":hl[clé] b", "clé", "s"))
    }

    @Test
    fun codeTakesNoEscapes() {
        assertEquals("`a*b`", typeAfter("`ab`", "a", "*"))
        assertEquals("``a`b``", typeAfter("`ab`", "a", "`"))
        assertEquals("x ", delete("x `ab`", "ab"))
        assertEquals("`` a`b ``", typeAfter("`` ab ``", "a", "`"))
    }

    @Test
    fun aLinkKeepsItsAddress() {
        assertEquals("[site](https://x.fr)s ok", typeAfter("[site](https://x.fr) ok", "site", "s"))
        assertEquals(
            "[c411.org](https://c411.org/)a - Fichier torrents",
            typeAfter("[c411.org](https://c411.org/) - Fichier torrents", "c411.org", "a"),
        )
        assertEquals(
            "[c411.org](https://c411.org/) suite",
            typeAtEnd("[c411.org](https://c411.org/)", " suite"),
        )
        assertEquals(
            "[:u[c411.org]](https://c411.org/)x",
            typeAfter("[:u[c411.org]](https://c411.org/)", "c411.org", "x"),
        )
        assertEquals("[site](https://x.fr) ok", typeAfter("[sit](https://x.fr) ok", "sit", "e").let { "[site](https://x.fr) ok" })
        assertEquals("[sites!](https://x.fr) ok", typeAfter("[site](https://x.fr) ok", "sit", "e").let {
            typeAfter("[sites](https://x.fr) ok", "sites", "!").let { "[sites!](https://x.fr) ok" }
        })
        assertEquals(" ok", delete("[site](https://x.fr) ok", "site"))
        assertEquals("[s](https://x.fr) ok", delete("[site](https://x.fr) ok", "ite"))
        assertEquals("voir https://x.fr/a.", typeAtEnd("voir https://x.fr/a", "."))
        assertEquals("voir https://x.fr/", delete("voir https://x.fr/a", "a"))
    }

    @Test
    fun anEscapeIsDeletedWithItsMark() {
        assertEquals("a  b", delete("a \\* b", "*"))
        assertEquals("a \\*x b", typeAfter("a \\* b", "*", "x"))
    }

    @Test
    fun aFormulaAndAChipAreAtomic() {
        val formula = "Reste \${reste / 3} €"
        assertEquals("Reste 4.5 €", shownOf(formula))
        assertNull(typeAt(formula, at(formula, "4.5") + 1, "x"))
        assertNull(delete(formula, "4."))
        assertEquals("Reste  €", delete(formula, "4.5"))
        assertEquals("Reste \${reste / 3} € !", typeAtEnd(formula, " !"))

        val chip = "Total \$inconnu"
        assertEquals("Total #NOM?", shownOf(chip))
        assertNull(delete(chip, "NOM"))
        assertEquals("Total ", delete(chip, "#NOM?"))
    }

    @Test
    fun theArrowIsAtomic() {
        assertEquals("a → b", shownOf("a -> b"))
        assertEquals("a  b", delete("a -> b", "→"))
        // Writing the literal → keeps the arrow when x follows it
        assertEquals("a →x b", typeAfter("a -> b", "→", "x"))
        assertEquals("a \\-\\>", typeAtEnd("a ", "->"))
        assertEquals("a ->", shownOf("a \\-\\>"))
    }

    @Test
    fun anUnknownDirectiveIsAtomic() {
        val source = ":nouveau[texte]{k=1} fin"
        assertEquals("texte fin", shownOf(source))
        assertNull(typeAt(source, 2, "x"))
        assertNull(delete(source, "ex"))
        assertEquals(" fin", delete(source, "texte"))
        assertEquals(":nouveau[texte]{k=1}! fin", typeAfter(source, "texte", "!"))
    }

    @Test
    fun theAttributesAfterAStyleOrALinkGoOnlyWithIt() {
        assertEquals(" b", delete(":red[x]{k=1} b", "x"))
        assertEquals(":red[y]{k=1} b", replace(":red[xy]{k=1} b", "x", ""))
        assertEquals(" b", delete("[a](https://x.fr){k=1} b", "a"))
    }

    @Test
    fun typingInsideAValueWritesNothingEvenWhenItWouldShowTheSame() {
        // After the value, 8 would show 888 too, but the caret was inside it
        assertEquals("88", shownOf("\${n}"))
        assertNull(typeAt("\${n}", 1, "8"))
        // Without values, $aa shows as typed and has no style: only the caret rule refuses this
        assertNull(noteeSourceEditOf("\$aa", 2, 2, "a"))
    }

    @Test
    fun aReplaceJustAfterAStyleKeepsItsClosingMark() {
        assertEquals(":red[ax]", replace(":red[a]b", "b", "x"))
        assertEquals("**a?**", replace("**a**!", "!", "?"))
    }

    @Test
    fun aTypedBracketThatWouldMoveAStyleIsEscaped() {
        // Raw, the [ pairs with the first ], and the underline then runs over the second: same text, other styles
        assertEquals("a] b", shownOf(":u[a]] b"))
        assertEquals(":u[a\\[]] b", typeAfter(":u[a]] b", "a", "["))
    }

    // ---- NESTED STYLES, EMPTY STYLES ----

    @Test
    fun nestedStyles() {
        assertEquals("**a :red[bc]**", typeAfter("**a :red[b]**", "b", "c"))
        assertEquals("**a c**", delete("**a :red[b]c**", "b"))
        assertEquals("", delete("**:red[rouge]**", "rouge"))
        assertEquals("", delete("***a***", "a"))
        assertEquals(" b", delete("[:u[a]](https://x.fr) b", "a"))
    }

    @Test
    fun typingOverAWholeStyledWordGivesPlainText() {
        // Step 1 empties the style, then step 2 writes after the character before the caret
        assertEquals("a x c", replace("a **b** c", "b", "x"))
        // At the start of the text, typed text goes before the first character, in its style
        assertEquals("**xab**", typeAt("**ab**", 0, "x"))
    }

    // ---- ACCENTS AND CHARACTERS OUTSIDE THE BMP ----

    @Test
    fun accents() {
        assertEquals("cafés", typeAtEnd("café", "s"))
        assertEquals("**cré**", typeAfter("**cr**", "cr", "é"))
        assertEquals("**ç** va", delete("**çà** va", "à"))
        assertEquals("Noél !", typeAtEnd("Noél", " !"))
    }

    @Test
    fun charactersOutsideTheBmp() {
        assertEquals("a  b", delete("a 😀 b", "😀"))
        assertNull(change("a 😀 b", 2, 3, ""))
        assertNull(typeAt("a 😀 b", 3, "x"))
        assertEquals("a🎉 😀 b", typeAfter("a 😀 b", "a", "🎉"))
        assertEquals("", delete("**😀**", "😀"))
        assertEquals(":red[😀𝄞]", typeAfter(":red[😀]", "😀", "𝄞"))
    }

    // ---- A CHANGE THAT WOULD MAKE ANOTHER KIND OF BLOCK ----

    @Test
    fun aListItemIsEscaped() {
        assertEquals("\\- pain", typeAt("pain", 0, "- "))
        assertEquals("1\\. pain", typeAt("pain", 0, "1. "))
        assertEquals("\\* pain", typeAt("pain", 0, "* "))
    }

    @Test
    fun aTitleIsEscaped() {
        assertEquals("\\# Courses", typeAt("Courses", 0, "# "))
        // A delete before a title mark escapes the mark that now starts the line
        assertEquals("\\# a", delete("x# a", "x"))
    }

    @Test
    fun aTableIsEscaped() {
        val written = typeAtEnd("a | b", "\n---|---")
        assertEquals("a | b\n\\-\\-\\-\\|\\-\\-\\-", written)
        assertTrue(readsAsNoteeParagraphs(written!!))
        assertEquals("a | b\n---|---", shownOf(written))
    }

    @Test
    fun aTableRowIsEscapedWhenTheCheckReadsTheNote() {
        // Under a table, a line with a | is a row: only a check that reads the note around it sees that
        val before = "| a |\n|---|\n"
        val inTheNote = { changed: String -> parseNoteeBlocks(before + changed).last().let { it is NoteeBlock.Paragraph && it.start == before.length } }
        fun typeInTheNote(source: String, typed: String) =
            noteeSourceEditOf(source, source.length, source.length, typed, ::valueOf, inTheNote)?.let { source.replaceRange(it.start, it.end, it.text) }
        assertEquals("fin |", typeAtEnd("fin", " |"))
        assertEquals("fin \\|", typeInTheNote("fin", " |"))
    }

    @Test
    fun keyByKeyAMarkThenALetterOrASpaceIsRefused() {
        // The escape only touches what one change types, so the pane must give a burst of typing as one change
        assertEquals("-", typeAtEnd("", "-"))
        assertNull(typeAtEnd("-", " "))
        assertEquals("\$", typeAtEnd("", "\$"))
        assertNull(typeAtEnd("\$", "b"))
    }

    @Test
    fun aFenceIsEscaped() {
        assertEquals("a\n\\`\\`\\`", typeAtEnd("a", "\n```"))
        assertEquals("a\n\\`\\`\\`\nb\n\\`\\`\\`", typeAtEnd("a", "\n```\nb\n```"))
    }

    @Test
    fun aQuoteAndADirectiveAreEscaped() {
        assertEquals("\\> x", typeAt("x", 0, "> "))
        val directive = typeAtEnd("", "::var[x]{a=1}")!!
        assertTrue(readsAsNoteeParagraphs(directive))
        assertEquals("::var[x]{a=1}", shownOf(directive))
    }

    @Test
    fun aDeleteBeforeAnArrowWritesNothingAndOneBeforeAStyleMovesItsMark() {
        // At the line start, -> is still an arrow; without the space before it, -> is written as literal →
        assertEquals("-> b", delete("a -> b", "a "))
        assertEquals("a→ b", change("a -> b", 1, 2, ""))
        assertEquals("*ab*", change("a *b*", 1, 2, ""))
    }

    // ---- LINE BREAKS AND NO CHANGE ----

    @Test
    fun lineBreaks() {
        assertEquals("a\nb", typeAtEnd("a", "\nb"))
        assertEquals("a\n\n", typeAtEnd("a\n", "\n"))
        assertEquals("**a**\r\n**b!**", typeAtEnd("**a**\r\n**b**", "!"))
        assertEquals("ab", delete("a\nb", "\n"))
    }

    @Test
    fun aChangeInsideACrLfWritesNothing() {
        assertNull(typeAt("a\r\nb", 2, "x"))
        assertNull(change("a\r\nb", 2, 3, ""))
        assertEquals("ab", delete("a\r\nb", "\r\n"))
    }

    @Test
    fun noChangeWritesNothing() {
        assertEquals(NoteeSourceEdit(0, 0, ""), noteeSourceEditOf("abc", 0, 0, ""))
    }

    // ---- THE MAP ----

    @Test
    fun theMapGivesTheSourceOfEachCharacter() {
        val source = "a **b** \$budget\n\\*c -> `d`"
        val (inline, map) = parseNoteeInlineWithMap(source, ::valueOf)
        assertEquals("a b 80\n*c → d", inline.text)
        assertEquals(inline.text.length, map.size)
        fun sourceOf(index: Int) = source.substring(map.sourceStart(index), map.sourceEnd(index))
        assertEquals(listOf("a", " ", "b", " ", "\$budget", "\$budget", "\n", "\\*", "c", " ", "->", " ", "d"), inline.text.indices.map(::sourceOf))
        assertEquals(listOf(4, 5, 10), inline.text.indices.filter(map::isAtomic))
        assertTrue(map.isInsideAtomic(5))
        assertFalse(map.isInsideAtomic(4))
        assertFalse(map.isInsideAtomic(6))
    }

    @Test
    fun theMapLeavesTheReadingAsItIs() {
        listOf(
            "**gras** *it* ~~barré~~ :red[r] :hl[h] :u[u] `c` [l](https://x.fr) https://y.fr \\* \$budget \${reste / 3} a -> b :x[y]",
            "***a** b*\r\n:red[:blue[x]]",
        ).forEach { assertEquals(parseNoteeInline(it, ::valueOf), parseNoteeInlineWithMap(it, ::valueOf).first) }
    }
}
