package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Tests for round 2 source rewrites around line ends at style edges (class 1b), converted arrows
// (class 2), unbraced values (class 3), and backticks inside inline code (class 4).
class NoteeShownEditRewritesTest {

    private val values = mapOf(
        "pas" to "4",
        "prix" to "12",
        "qte" to "3",
        "valA" to "10",
        "budget" to "250",
        "total" to "100",
        "a" to "1",
        "a.b" to "2",
        "a[0]" to "3",
    )

    private fun valueOf(source: String) =
        values[source]?.let { NoteeShownValue(it, isChip = false) } ?: NoteeShownValue("#NOM?", isChip = true)

    private fun shownOf(source: String) = parseNoteeInline(source, ::valueOf).text

    private fun change(
        source: String,
        from: Int,
        to: Int,
        typed: String,
        keepsKind: (String) -> Boolean = ::readsAsNoteeParagraphs,
    ): String? =
        noteeSourceEditOf(source, from, to, typed, ::valueOf, keepsKind)?.let {
            source.replaceRange(it.start, it.end, it.text)
        }

    private fun typeAt(source: String, caret: Int, typed: String) = change(source, caret, caret, typed)

    private fun typeAtEnd(source: String, typed: String) = typeAt(source, shownOf(source).length, typed)

    private fun typeAfter(source: String, shown: String, typed: String) =
        typeAt(source, at(source, shown) + shown.length, typed)

    private fun replace(source: String, shown: String, typed: String) =
        at(source, shown).let { change(source, it, it + shown.length, typed) }

    private fun delete(source: String, shown: String) = replace(source, shown, "")

    private fun at(source: String, shown: String) =
        shownOf(source).indexOf(shown).also { check(it >= 0) { "« $shown » is not shown by $source" } }

    // ---- CLASS 1B: LINE ENDS AT THE LEFT EDGE OF A STYLE ----

    @Test
    fun lineEndAtLeftEdgeOfStyleMovesAfterOpeningMarkAndKeepsPrefixStyle() {
        assertEquals("Un \n*Zmot*", typeAt("Un *mot*", 3, "\nZ"))
        assertEquals("Un x\n*Zmot*", typeAt("Un *mot*", 3, "x\nZ"))
        assertEquals("Un \r\n*Zmot*", typeAt("Un *mot*", 3, "\r\nZ"))
        assertEquals("Un x\r\n*Zmot*", typeAt("Un *mot*", 3, "x\r\nZ"))

        assertEquals("Un \n**Zgras**", typeAt("Un **gras**", 3, "\nZ"))
        assertEquals("Un x\n**Zgras**", typeAt("Un **gras**", 3, "x\nZ"))
        assertEquals("Un \n~~Zbarré~~", typeAt("Un ~~barré~~", 3, "\nZ"))
        assertEquals("Un x\n:red[Zrouge]", typeAt("Un :red[rouge]", 3, "x\nZ"))
        assertEquals("en x\n:u[Zvert sauge]", typeAt("en :u[vert sauge]", 3, "x\nZ"))

        val nested = "**a *b c* d**"
        assertEquals("**a** \n***Zb c* d**", typeAt(nested, 2, "\nZ"))
        val nestedWithPrefix = typeAt(nested, 2, "x\nZ")
        assertEquals("**a x**\n***Zb c* d**", nestedWithPrefix)
        val stylesBefore = parseNoteeInline(nested, ::valueOf).styleKinds()
        val stylesAfter = parseNoteeInline(nestedWithPrefix!!, ::valueOf).styleKinds()
        assertEquals(stylesBefore[1], stylesAfter[2])
    }

    // ---- CLASS 2: LITERAL ARROW WHEN SURROUNDING SPACE GOES OR NON-SPACE TOUCHES ----

    @Test
    fun arrowTurnsLiteralWhenTouchedAndCodeArrowStaysUntouched() {
        val mixed = "`a -> b` s'affiche : Paris -> Lisbonne."
        val spaceBefore = at(mixed, "Paris →") + "Paris".length
        assertEquals("`a -> b` s'affiche : Paris→ Lisbonne.", change(mixed, spaceBefore, spaceBefore + 1, ""))
        assertEquals("`a -> b` s'affiche : Paris →Lisbonne.", change(mixed, spaceBefore + 2, spaceBefore + 3, ""))
        assertEquals("`a -> b` s'affiche : Paris x→ Lisbonne.", typeAt(mixed, spaceBefore + 1, "x"))
        assertEquals("`a -> b` s'affiche : Paris →x Lisbonne.", typeAfter(mixed, "Paris →", "x"))
        assertEquals("`a -> b` s'affiche : Paris xy→ Lisbonne.", typeAt(mixed, spaceBefore + 1, "xy"))
        assertEquals("`a -> b` s'affiche : Paris →bon Lisbonne.", typeAfter(mixed, "Paris →", "bon"))
        assertEquals("`a -> b` s'affiche : Parisz→ Lisbonne.", change(mixed, spaceBefore, spaceBefore + 1, "z"))
        assertEquals("`a -> b` s'affiche : Paris →isbonne.", delete(mixed, " L"))

        val boldArrow = "**Fernand Mondego** -> le comte de Morcerf"
        val boldSpace = at(boldArrow, "o →") + 1
        assertEquals("**Fernand Mondego**→ le comte de Morcerf", change(boldArrow, boldSpace, boldSpace + 1, ""))
        assertEquals("**Fernand Mondegox**→ le comte de Morcerf", change(boldArrow, boldSpace, boldSpace + 1, "x"))

        val rightBold = "a -> **b**"
        assertEquals("a →**xb**", change(rightBold, 3, 4, "x"))

        val directiveArrow = "Repeindre la chambre en :u[vert sauge] -> demander des échantillons"
        val dirSpace = at(directiveArrow, "e →") + 1
        assertEquals("Repeindre la chambre en :u[vert sauge]→ demander des échantillons", change(directiveArrow, dirSpace, dirSpace + 1, ""))

        val twoArrows = "a -> -> b"
        assertEquals("a →→ b", change(twoArrows, 3, 4, ""))
        assertEquals("a→ -> b", change(twoArrows, 1, 2, ""))
        assertEquals("a -> →x b", typeAt(twoArrows, 5, "x"))

        assertEquals("a x\nZ→ b", typeAt("a -> b", 2, "x\nZ"))
    }

    // ---- CLASS 3: DELIMITED ${NAME} WHEN WHAT FOLLOWS WOULD BE SWALLOWED ----

    @Test
    fun valueBracesWhenFollowingTextWouldExtendItsName() {
        val withDot = "Texte dedans avec \$pas."
        assertEquals("Texte dedans avec \${pas}x.", typeAfter(withDot, "4", "x"))
        assertEquals("Texte dedans avec \${pas}.x", typeAfter(withDot, ".", "x"))
        assertEquals("Texte dedans avec \${pas}bon.", typeAfter(withDot, "4", "bon"))

        val adjacent = "Adjacence : a\$prix\$qte*fin* 👍."
        assertEquals("Adjacence : a\$prix\${qte}fin* 👍.", delete(adjacent, "*"))
        assertEquals("Adjacence : a\${prix}x\$qte*fin* 👍.", typeAfter(adjacent, "a12", "x"))
        assertEquals("Adjacence : a\${prix}x*fin* 👍.", replace(adjacent, "3", "x"))
        assertEquals("Adjacence : a\$prix\${qte}x*fin* 👍.", typeAfter(adjacent, "a123", "x"))
        assertEquals("Adjacence : a\$prix\${qte}xy*fin* 👍.", typeAfter(adjacent, "a123", "xy"))
        assertEquals("Adjacence : a\${prix}ab*fin* 👍.", replace(adjacent, "3", "ab"))
        assertEquals("Adjacence : a\$prix\$qte(\\*fin* 👍.", typeAfter(adjacent, "a123", "("))
        assertEquals("\${pas}:hl[bmot]", replace("\$pas + :hl[mot]", " + ", "b"))

        assertEquals("Niveau 2 *italique* et \${budget}s", typeAtEnd("Niveau 2 *italique* et \$budget", "s"))

        val multiline = "Une ligne d'astuce avec *italique* et \$budget.\nDeuxième ligne du corps."
        assertEquals("Une ligne d'astuce avec *italique* et \${budget}.Deuxième ligne du corps.", delete(multiline, "\n"))
        val multilineCrlf = "Une ligne d'astuce avec *italique* et \$budget.\r\nDeuxième ligne du corps."
        assertEquals("Une ligne d'astuce avec *italique* et \${budget}.Deuxième ligne du corps.", delete(multilineCrlf, "\r\n"))

        assertEquals("Avec \${a.b}c", typeAtEnd("Avec \$a.b", "c"))
        assertEquals("Avec \$a[0]\\.b", typeAtEnd("Avec \$a[0]", ".b"))
        assertEquals("Avec \$a[0\\]", typeAtEnd("Avec \$a[0", "]"))
        assertEquals("**\${budget}k**", typeAtEnd("**\$budget**", "k"))
        assertEquals("\${a}**b**", delete("\$a **b**", " "))

        assertEquals("\${budget}x→ \$total", change("\$budget -> \$total", 3, 4, "x"))

        assertNull(typeAtEnd("5 \$", "b"))
        assertEquals("\\\$budgetk", typeAtEnd("\\\$budget", "k"))
        assertEquals("\\\$a et \${budget}k", typeAtEnd("\\\$a et \$budget", "k"))
    }

    // ---- CLASS 4: SHORTEST VALID FENCE WHEN A BACKTICK IS TYPED INSIDE CODE ----

    @Test
    fun codeSpanRewritesToSmallestUnusedFenceLength() {
        assertEquals("Niveau 4 ``co`de``", typeAfter("Niveau 4 `code`", "co", "`"))
        assertEquals("Action irréversible avec ``r`m``.", typeAt("Action irréversible avec `rm`.", shownOf("Action irréversible avec `rm`.").indexOf("rm") + 1, "`"))
        assertEquals("Sous ``co`ût``", typeAfter("Sous `coût`", "co", "`"))

        assertEquals("` ``a `", typeAt("`` `a ``", 1, "`"))
        assertEquals("`a``b`", typeAfter("`` a`b ``", "`", "`"))
        assertEquals("``  a`b  ``", typeAfter("`  ab  `", "a", "`"))

        assertEquals("`` puis ```a`b```", typeAfter("`` puis `ab`", "a", "`"))
        assertEquals("``a`d``", replace("`abcd`", "bc", "`"))

        assertEquals("\\``ab`", typeAt("`ab`", 0, "`"))
        assertEquals("`ab`\\`", typeAt("`ab`", 2, "`"))
        assertEquals("`axb`", typeAfter("`ab`", "a", "x"))
        assertEquals("``ab``", delete("``a`b``", "`"))
    }

    // ---- CLASS 5: TRAILING PUNCTUATION ESCAPED WHEN EDIT WOULD LET IT OPEN A MARK ----

    @Test
    fun trailingPunctuationAfterEditIsEscapedWhenNeeded() {
        val adjacent = "Adjacence : a\$prix\$qte*fin* 👍."
        for (punct in listOf("#", "$", "(", ")", "-", ":", ">", "[", "]", "~", "`", "{", "}", "|")) {
            assertEquals("Adjacence : a\$prix\$qte${punct}\\*fin* 👍.", typeAfter(adjacent, "a123", punct))
        }
        assertEquals("Adjacence : a\$prix\${qte}_\\*fin* 👍.", typeAfter(adjacent, "a123", "_"))
        // A typed \ is written \\ and the * after it stays escaped: \\ then \*
        assertEquals("Adjacence : a\$prix\$qte\\\\\\*fin* 👍.", typeAfter(adjacent, "a123", "\\"))

        assertEquals("a#\\**fin**", typeAfter("a**fin**", "a", "#"))
        assertEquals("a#\\*\\*\\*fin***", typeAfter("a***fin***", "a", "#"))
        assertEquals("a \\*fin*", delete("a x*fin*", "x"))
        assertEquals("a \\:red[b]", typeAfter("a:red[b]", "a", " "))
    }

    @Test
    fun statefulKeepsKindSeesReturnedRewriteLast() {
        fun assertKeepsKindMatchesResult(source: String, from: Int, to: Int, typed: String): String {
            var cached: String? = null
            var trueCalls = 0
            val result = change(source, from, to, typed) { candidate ->
                val ok = readsAsNoteeParagraphs(candidate)
                if (ok) {
                    cached = candidate
                    trueCalls++
                }
                ok
            }
            assertEquals(result, cached)
            assertTrue(trueCalls == 1)
            return result!!
        }

        assertEquals("Un x\n*Zmot*", assertKeepsKindMatchesResult("Un *mot*", 3, 3, "x\nZ"))
        assertEquals("Paris→ Lisbonne.", assertKeepsKindMatchesResult("Paris -> Lisbonne.", 5, 6, ""))
        assertEquals("avec \${pas}.x", assertKeepsKindMatchesResult("avec \$pas.", 7, 7, "x"))
        assertEquals("``co`de``", assertKeepsKindMatchesResult("`code`", 2, 2, "`"))

        val adjacent = "Adjacence : a\$prix\$qte*fin* 👍."
        val starAt = at(adjacent, "*fin*")
        assertEquals("Adjacence : a\$prix\${qte}fin* 👍.", assertKeepsKindMatchesResult(adjacent, starAt, starAt + 1, ""))
        assertEquals("Adjacence : a\$prix\$qte#\\*fin* 👍.", assertKeepsKindMatchesResult(adjacent, starAt, starAt, "#"))
        assertEquals("Adjacence : a\$prix\${qte}_\\*fin* 👍.", assertKeepsKindMatchesResult(adjacent, starAt, starAt, "_"))
    }
}
