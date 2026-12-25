package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteeShownEditStylesTest {

    private val values = mapOf("budget" to "250", "n" to "88")

    private fun valueOf(source: String): NoteeShownValue =
        values[source]?.let { NoteeShownValue(it, isChip = false) } ?: NoteeShownValue("#NOM?", isChip = true)

    private fun shownOf(source: String): String = parseNoteeInline(source, ::valueOf).text

    private fun change(
        source: String,
        from: Int,
        to: Int,
        typed: String,
        keepsKind: (String) -> Boolean = ::readsAsNoteeParagraphs,
    ): String? = noteeSourceEditOf(source, from, to, typed, ::valueOf, keepsKind)
        ?.let { source.replaceRange(it.start, it.end, it.text) }

    // Example 1 from holes.md: highlight directive with space/letter edits at the opening edge
    @Test
    fun example1HighlightEdgeEdits() {
        val source = "Niveau 5 :hl[sur]"
        assertEquals("Niveau 5 sur", shownOf(source))

        // Backspace at caret 9
        val backspaced = change(source, 8, 9, "")
        assertEquals("Niveau :hl[5sur]", backspaced)
        assertEquals("Niveau 5sur", shownOf(backspaced!!))

        // Delete at caret 8
        assertEquals("Niveau :hl[5sur]", change(source, 8, 9, ""))

        // Letter x and paste xy at caret 9
        val withX = change(source, 9, 9, "x")
        assertEquals("Niveau 5 :hl[xsur]", withX)
        assertEquals("Niveau 5 xsur", shownOf(withX!!))

        val withXy = change(source, 9, 9, "xy")
        assertEquals("Niveau 5 :hl[xysur]", withXy)
        assertEquals("Niveau 5 xysur", shownOf(withXy!!))

        // Replace s (9..10) by ab
        val replacedS = change(source, 9, 10, "ab")
        assertEquals("Niveau 5 :hl[abur]", replacedS)
        assertEquals("Niveau 5 abur", shownOf(replacedS!!))

        // Replace space (8..9) by ab
        val replacedSpace = change(source, 8, 9, "ab")
        assertEquals("Niveau :hl[5absur]", replacedSpace)
        assertEquals("Niveau 5absur", shownOf(replacedSpace!!))

        // Delete-surrounding around caret 9 (8..10)
        val deleteSurrounding = change(source, 8, 10, "")
        assertEquals("Niveau :hl[5ur]", deleteSurrounding)
        assertEquals("Niveau 5ur", shownOf(deleteSurrounding!!))
    }

    // Example 2 from holes.md: bold mark with the same operations at caret 8/9
    @Test
    fun example2BoldEdgeEdits() {
        val source = "Niveau 1 **gras**"
        assertEquals("Niveau 1 gras", shownOf(source))

        assertEquals("Niveau **1gras**", change(source, 8, 9, ""))
        assertEquals("Niveau 1 **xgras**", change(source, 9, 9, "x"))
        assertEquals("Niveau 1 **xygras**", change(source, 9, 9, "xy"))
        assertEquals("Niveau 1 **abras**", change(source, 9, 10, "ab"))
        assertEquals("Niveau **1abgras**", change(source, 8, 9, "ab"))
        assertEquals("Niveau **1ras**", change(source, 8, 10, ""))
    }

    // Example 3 from holes.md: directive with letter, : and \ at its opening edge
    @Test
    fun example3ColorDirectiveWithLetterColonAndBackslash() {
        val source = "Citation :red[port]"
        assertEquals("Citation port", shownOf(source))

        assertEquals("Citation :red[xport]", change(source, 9, 9, "x"))

        val withColon = change(source, 9, 9, ":")
        assertEquals("Citation :red[:port]", withColon)
        assertEquals("Citation :port", shownOf(withColon!!))

        val withBackslash = change(source, 9, 9, "\\")
        assertEquals("Citation :red[\\port]", withBackslash)
        assertEquals("Citation \\port", shownOf(withBackslash!!))

        // Also check when punctuation inside the directive would itself be escaped by raw backslash
        val withPunctInside = "Citation :red[!port]"
        val withBackslashBeforePunct = change(withPunctInside, 9, 9, "\\")
        assertEquals("Citation :red[\\\\!port]", withBackslashBeforePunct)
        assertEquals("Citation \\!port", shownOf(withBackslashBeforePunct!!))

        // Deleting the space joins the whole word before the directive into red
        assertEquals(":red[Citationport]", change(source, 8, 9, ""))
    }

    // Example 4 from holes.md: backspace before bold inside a two-line block with a value
    @Test
    fun example4QuoteBackspaceBeforeBoldKeepsValue() {
        val source = "Première ligne citée\nDeuxième ligne avec **gras** et \$budget."
        val shown = shownOf(source)
        assertEquals("Première ligne citée\nDeuxième ligne avec gras et 250.", shown)
        assertEquals('g', shown[41])

        val result = change(source, 40, 41, "")
        assertEquals("Première ligne citée\nDeuxième ligne **avecgras** et \$budget.", result)
        assertEquals("Première ligne citée\nDeuxième ligne avecgras et 250.", shownOf(result!!))
    }

    // Example 5 from holes.md: delete after italic moves closing mark right without touching value or next line
    @Test
    fun example5DeleteAfterItalicMovesClosingMarkRight() {
        val source = "Une ligne d'astuce avec *italique* et \$budget.\nDeuxième ligne du corps."
        val shown = shownOf(source)
        assertEquals("Une ligne d'astuce avec italique et 250.\nDeuxième ligne du corps.", shown)
        assertEquals(' ', shown[32])

        val result = change(source, 32, 33, "")
        assertEquals("Une ligne d'astuce avec *italiqueet* \$budget.\nDeuxième ligne du corps.", result)
        assertEquals("Une ligne d'astuce avec italiqueet 250.\nDeuxième ligne du corps.", shownOf(result!!))
    }

    // Example 6 from holes.md: delete after strike moves closing ~~ right
    @Test
    fun example6DeleteAfterStrikeMovesClosingMarkRight() {
        val source = "~~Réserver la salle du 24~~ la réunion se fera en visio"
        val shown = shownOf(source)
        assertEquals(' ', shown[23])

        val result = change(source, 23, 24, "")
        assertEquals("~~Réserver la salle du 24la~~ réunion se fera en visio", result)
        assertEquals("Réserver la salle du 24la réunion se fera en visio", shownOf(result!!))
    }

    // Example 7 from holes.md: opening brackets typed at the end of a styled run land outside the marks
    @Test
    fun example7OpeningBracketsAtRunEndGoOutsideTheStyle() {
        val sources = listOf(
            "*Ce qui est rayé est réglé.*",
            "Premier **un**",
            "Case cochée ~~finie~~",
            "Section **pliée**",
        )
        for (source in sources) {
            val end = shownOf(source).length
            for (punct in listOf("(", "[", "{")) {
                val result = change(source, end, end, punct)
                assertEquals(source + punct, result)
                val stylesAfter = parseNoteeInline(result!!, ::valueOf).styleKinds()
                assertTrue(stylesAfter.last().isEmpty(), "Expected $punct outside styles in $result")
            }
        }
    }

    // Example 8 from holes.md: letter, paste and autocorrect at/into bold with trailing comma
    @Test
    fun example8BoldWithLetterPasteAndAutocorrect() {
        val source = "du **texte**,"
        assertEquals("du **xtexte**,", change(source, 3, 3, "x"))
        assertEquals("du **xytexte**,", change(source, 3, 3, "xy"))
        assertEquals("du **taexte**,", change(source, 4, 4, "a"))
        assertEquals("du **txyexte**,", change(source, 4, 4, "xy"))
        assertEquals("du **motexte**,", change(source, 3, 4, "mot"))
    }

    // Example 9 from holes.md: replace first letter inside italic
    @Test
    fun example9ReplaceFirstLetterInItalic() {
        assertEquals("Sous *abatin*", change("Sous *matin*", 5, 6, "ab"))
    }

    @Test
    fun exactExpectedSourcesForStyleMovesAndB1Ordering() {
        assertEquals("*ab*", change("a *b*", 1, 2, ""))
        assertEquals("*italiqueet*", change("*italique* et", 8, 9, ""))
        assertEquals("**dutexte**,", change("du **texte**,", 2, 3, ""))

        // B1 tries outside most styles first, then inner boundaries nearest to insertAt
        assertEquals(":red[**a**](b", change(":red[**a**]b", 1, 1, "("))
        assertEquals("y **:red[xa]**", change("y **:red[a]**", 2, 2, "x"))

        // Nested style move keeps enclosing style intact
        assertEquals(":hl[*ab*]", change(":hl[*a* b]", 1, 2, ""))
        assertEquals("**:red[ab] c**", change("**a :red[b] c**", 1, 2, ""))
    }

    @Test
    fun dropStyleWhenNeitherMarkCanMoveWithinLimit() {
        val tail = "b".repeat(65)
        val dropped = change("**a** $tail", 1, 2, "")
        assertEquals("a$tail", dropped)

        val wrappedDropped = change(":hl[**a** $tail]", 1, 2, "")
        assertEquals(":hl[a$tail]", wrappedDropped)
        val stylesAfter = parseNoteeInline(wrappedDropped!!, ::valueOf).styleKinds()
        assertTrue(stylesAfter.all { NoteeSpan.Highlight::class in it && NoteeSpan.Bold::class !in it })
    }

    @Test
    fun moveStopsAtLineEndAndDoesNotSplitAtomicValues() {
        // Line break blocks moving ** left onto the previous line's trailing space, so ** drops
        val tail = "c".repeat(65)
        val withLineBreak = " \n**b** $tail"
        assertEquals(" \nb$tail", change(withLineBreak, 3, 4, ""))

        // Moving :hl[ left over an atomic $budget treats the whole value as one unit
        val atomicSource = "\$budget :hl[-a]"
        assertEquals("250 -a", shownOf(atomicSource))
        val movedOverAtomic = change(atomicSource, 3, 4, "")
        assertEquals(":hl[\$budget-a]", movedOverAtomic)
        assertEquals("250-a", shownOf(movedOverAtomic!!))
    }

    @Test
    fun phaseACasesStayByteForByteIdentical() {
        assertEquals("avant **midi!**", change("avant **midi**", 10, 10, "!"))
        assertEquals("a  c", change("a **b** c", 2, 3, ""))
        assertEquals("\\- à voir", change("", 0, 0, "- à voir"))
        assertEquals("avant\n\\- à voir", change("avant\n", 6, 6, "- à voir"))
        assertEquals("Prix \\\$budget", change("Prix ", 5, 5, "\$budget"))
        assertEquals("x \\*a\\*", change("x ", 2, 2, "*a*"))
        assertEquals("**axb**", change("**ab**", 1, 1, "x"))
        assertEquals("un *mots* ici", change("un *mot* ici", 6, 6, "s"))
        assertEquals(":hl[clés] b", change(":hl[clé] b", 3, 3, "s"))
        assertEquals("[site](https://x.fr)s ok", change("[site](https://x.fr) ok", 4, 4, "s"))
        assertEquals("[sites](https://x.fr) ok", change("[site](https://x.fr) ok", 3, 4, "es"))
        assertEquals("``a`b``", change("`ab`", 1, 1, "`"))
    }

    @Test
    fun moveContiguousMarkGroupTogether() {
        val redBold = "Styles : :u[souligné] et :red[**gras rouge**]"
        val spaceBeforeRedBold = shownOf(redBold).indexOf("gras rouge") - 1
        val movedRedBold = change(redBold, spaceBeforeRedBold, spaceBeforeRedBold + 1, "")
        assertEquals("Styles : :u[souligné] :red[**etgras rouge**]", movedRedBold)
        val redBoldKinds = parseNoteeInline(movedRedBold!!, ::valueOf).styleKinds()
        val etAt = shownOf(movedRedBold).indexOf("etgras")
        assertEquals(setOf<Any>(NoteeColor.Red, NoteeSpan.Bold::class), redBoldKinds[etAt])
        assertEquals(setOf<Any>(NoteeColor.Red, NoteeSpan.Bold::class), redBoldKinds[etAt + 1])

        assertEquals(
            "Styles : :u[souligné] :red[**etxygras rouge**]",
            change(redBold, spaceBeforeRedBold, spaceBeforeRedBold + 1, "xy"),
        )
        assertEquals(
            "Styles : :u[souligné] :red[**etras rouge**]",
            change(redBold, spaceBeforeRedBold, spaceBeforeRedBold + 2, ""),
        )

        val boldItalic = "donne ***les deux*** et"
        val spaceBeforeBoldItalic = shownOf(boldItalic).indexOf("les deux") - 1
        val movedBoldItalic = change(boldItalic, spaceBeforeBoldItalic, spaceBeforeBoldItalic + 1, "")
        assertEquals("***donneles deux*** et", movedBoldItalic)
        assertEquals(
            setOf<Any>(NoteeSpan.Bold::class, NoteeSpan.Italic::class),
            parseNoteeInline(movedBoldItalic!!, ::valueOf).styleKinds()[0],
        )
        assertEquals("***donnexyles deux*** et", change(boldItalic, spaceBeforeBoldItalic, spaceBeforeBoldItalic + 1, "xy"))
        assertEquals("***donnees deux*** et", change(boldItalic, spaceBeforeBoldItalic, spaceBeforeBoldItalic + 2, ""))

        val spaceAfterBoldItalic = shownOf(boldItalic).indexOf(" et")
        assertEquals("donne ***les deuxet***", change(boldItalic, spaceAfterBoldItalic, spaceAfterBoldItalic + 1, ""))
        assertEquals("donne ***les deuet***", change(boldItalic, spaceAfterBoldItalic - 1, spaceAfterBoldItalic + 1, ""))

        assertEquals(":hl[***Etmot***]", change("Et :hl[***mot***]", 2, 3, ""))
        val nested = ":hl[avant :red[**mot**]]"
        val nestedSpace = shownOf(nested).indexOf("mot") - 1
        assertEquals(":hl[:red[**avantmot**]]", change(nested, nestedSpace, nestedSpace + 1, ""))
    }

    @Test
    fun dropContiguousMarkGroupOnlyAsLastResort() {
        val head = "a".repeat(65)
        assertEquals("${head}mot", change("$head ***mot***", 65, 66, ""))
        assertEquals("${head}mot", change("$head :red[**mot**]", 65, 66, ""))

        val wrapped = ":u[$head ***mot***]"
        val wrappedDropped = change(wrapped, 65, 66, "")
        assertEquals(":u[${head}mot]", wrappedDropped)
        val stylesAfter = parseNoteeInline(wrappedDropped!!, ::valueOf).styleKinds()
        assertTrue(stylesAfter.all { NoteeSpan.Underline::class in it && NoteeSpan.Bold::class !in it && NoteeSpan.Italic::class !in it })
    }

    @Test
    fun statefulKeepsKindSeesReturnedChangedLast() {
        // Simulates noteePaneTextEditOf caching the changed string every time keepsKind returns true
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
            }!!
            assertEquals(1, trueCalls)
            assertEquals(result, cached)
            return result
        }

        assertEquals("**axb**", assertKeepsKindMatchesResult("**ab**", 1, 1, "x"))
        assertEquals("Niveau 1 **xgras**", assertKeepsKindMatchesResult("Niveau 1 **gras**", 9, 9, "x"))
        assertEquals("Niveau :hl[5sur]", assertKeepsKindMatchesResult("Niveau 5 :hl[sur]", 8, 9, ""))
        assertEquals("Premier **un**(", assertKeepsKindMatchesResult("Premier **un**", 10, 10, "("))
        val tail = "b".repeat(65)
        assertEquals("a$tail", assertKeepsKindMatchesResult("**a** $tail", 1, 2, ""))
        assertEquals("***donneles deux*** et", assertKeepsKindMatchesResult("donne ***les deux*** et", 5, 6, ""))
        val head = "a".repeat(65)
        assertEquals("${head}mot", assertKeepsKindMatchesResult("$head ***mot***", 65, 66, ""))

        var rejectedSeen = false
        val refused = change("Niveau 1 **gras**", 9, 9, "x") {
            rejectedSeen = true
            false
        }
        assertNull(refused)
        assertTrue(rejectedSeen)
    }

    @Test
    fun spaceAtEndOfDirectiveOrCodeEscapesStyle() {
        assertEquals(":hl[29/12/2026] ", change(":hl[29/12/2026]", 10, 10, " "))
        assertEquals("`code` ", change("`code`", 4, 4, " "))
        assertEquals(":hl[29/12/2026] suite", change(":hl[29/12/2026]suite", 10, 10, " "))
        assertEquals(":hl[clés] b", change(":hl[clé] b", 3, 3, "s"))
    }
}
