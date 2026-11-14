package com.melanoxy.noteelus.notee

import java.io.File
import kotlin.system.measureTimeMillis
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Pure tests of noteeNameAt and noteeNameOccurrences: on both demo notes and a reference note at
// every caret offset, with RowNames scoping between a field and a column of the same name, linked
// notes, APIs, case and accents, escapes and code fences, and the 2,000-line speed bound
class NoteeNameHighlightTest {

    // Finds the n-th (0-based) occurrence of needle in text, or inside context when given
    private fun rangeOf(
        text: String,
        needle: String,
        context: String = needle,
        occurrence: Int = 0,
        isDefinition: Boolean = false,
    ): NoteeNameOccurrence {
        var searchFrom = 0
        var contextIndex = -1
        repeat(occurrence + 1) {
            contextIndex = text.indexOf(context, searchFrom)
            check(contextIndex >= 0) { "Context '$context' (#$occurrence) not found in text" }
            searchFrom = contextIndex + context.length
        }
        val offsetInContext = context.indexOf(needle)
        check(offsetInContext >= 0) { "Needle '$needle' not found in context '$context'" }
        val start = contextIndex + offsetInContext
        return NoteeNameOccurrence(start, start + needle.length, isDefinition)
    }

    // Checks every caret offset from 0 to text.length: noteeNameAt returns a token exactly when the
    // caret is in or touching a name occurrence, and noteeNameOccurrences returns the expected group
    private fun assertEveryCaretOffset(
        text: String,
        names: List<NoteeDefinedName>,
        groups: List<List<NoteeNameOccurrence>>,
        undefinedRanges: List<IntRange> = emptyList(),
    ) {
        val groupByRange = HashMap<IntRange, List<NoteeNameOccurrence>>()
        for (group in groups) {
            for (occ in group) {
                groupByRange[occ.start..occ.end] = group
            }
        }
        for (caret in 0..text.length) {
            val expectedGroup = groupByRange.entries.firstOrNull { caret in it.key }?.value
            val isUndefined = undefinedRanges.any { caret in it }
            val token = noteeNameAt(text, caret)
            when {
                expectedGroup != null -> {
                    assertNotNull(token, "Expected a name token at caret=$caret ('${text.take(caret).takeLast(12)}|${text.drop(caret).take(12)}')")
                    assertEquals(
                        expectedGroup,
                        noteeNameOccurrences(text, token, names),
                        "Occurrences mismatch at caret=$caret (token=$token)",
                    )
                }
                isUndefined -> {
                    assertNotNull(token, "Expected a name token for undefined name at caret=$caret")
                    assertEquals(
                        emptyList(),
                        noteeNameOccurrences(text, token, names),
                        "Undefined name at caret=$caret should have no occurrences",
                    )
                }
                else -> {
                    if (token != null) {
                        assertEquals(
                            emptyList(),
                            noteeNameOccurrences(text, token, names),
                            "Unexpected non-empty occurrences at prose caret=$caret (token=$token)",
                        )
                    }
                    assertNull(token, "Expected null token in prose at caret=$caret ('${text.take(caret).takeLast(12)}|${text.drop(caret).take(12)}')")
                }
            }
        }
    }

    private fun namesOf(text: String): List<NoteeDefinedName> =
        noteeValuesOf(parseNoteeBlocks(text)).definedNames()

    @Test
    fun demoNoteLaValiseAtEveryCaretOffset() {
        val text = File("src/commonMain/composeResources/files/demo/lisbonne-valise.md").readText()
        val names = namesOf(text)

        val soute = listOf(
            rangeOf(text, "soute", "{soute=false}", isDefinition = true),
            rangeOf(text, "soute", "if(soute,", isDefinition = false),
        )
        val bienvenue = listOf(
            rangeOf(text, "bienvenue", "{bienvenue=", isDefinition = true),
        )

        assertEveryCaretOffset(text, names, listOf(soute, bienvenue))
    }

    @Test
    fun demoNoteBudgetDuVoyageAtEveryCaretOffset() {
        val text = File("src/commonMain/composeResources/files/demo/lisbonne-budget.md").readText()
        val names = namesOf(text)

        val voyageurs = listOf(
            rangeOf(text, "voyageurs", "{voyageurs=2}", isDefinition = true),
            rangeOf(text, "voyageurs", "=par_personne * voyageurs", occurrence = 0, isDefinition = false),
            rangeOf(text, "voyageurs", "=chambre * nuits / voyageurs", isDefinition = false),
            rangeOf(text, "voyageurs", "=par_personne * voyageurs", occurrence = 1, isDefinition = false),
            rangeOf(text, "voyageurs", "=par_personne * voyageurs", occurrence = 2, isDefinition = false),
            rangeOf(text, "voyageurs", "=par_personne * voyageurs", occurrence = 3, isDefinition = false),
            rangeOf(text, "voyageurs", "\${coût / voyageurs}", isDefinition = false),
            rangeOf(text, "voyageurs", "coût / voyageurs / (nuits + 1)", isDefinition = false),
        )
        val nuits = listOf(
            rangeOf(text, "nuits", "{nuits=3}", isDefinition = true),
            rangeOf(text, "nuits", "=chambre * nuits / voyageurs", isDefinition = false),
            rangeOf(text, "nuits", "=chambre * nuits |", isDefinition = false),
            rangeOf(text, "nuits", "(nuits + 1)", isDefinition = false),
        )
        val chambre = listOf(
            rangeOf(text, "chambre", "{chambre=95}", isDefinition = true),
            rangeOf(text, "chambre", "=chambre * nuits / voyageurs", isDefinition = false),
            rangeOf(text, "chambre", "=chambre * nuits |", isDefinition = false),
        )
        val depenses = listOf(
            rangeOf(text, "Dépenses", "Table: Dépenses", isDefinition = true),
            rangeOf(text, "dépenses", "=sum(dépenses.par_personne)", isDefinition = false),
            rangeOf(text, "dépenses", "=sum(dépenses.total)", isDefinition = false),
            rangeOf(text, "dépenses", "\${sum(dépenses.total)}", isDefinition = false),
            rangeOf(text, "dépenses", "x: dépenses.poste", isDefinition = false),
            rangeOf(text, "dépenses", "y: dépenses.total", isDefinition = false),
        )
        val poste = listOf(
            rangeOf(text, "Poste", "| Poste |", isDefinition = true),
            rangeOf(text, "poste", "x: dépenses.poste", isDefinition = false),
        )
        val parPersonne = listOf(
            rangeOf(text, "Par personne (€)", "| Par personne (€) |", isDefinition = true),
            rangeOf(text, "par_personne", "=par_personne * voyageurs", occurrence = 0, isDefinition = false),
            rangeOf(text, "par_personne", "=par_personne * voyageurs", occurrence = 1, isDefinition = false),
            rangeOf(text, "par_personne", "=par_personne * voyageurs", occurrence = 2, isDefinition = false),
            rangeOf(text, "par_personne", "=par_personne * voyageurs", occurrence = 3, isDefinition = false),
            rangeOf(text, "par_personne", "=sum(dépenses.par_personne)", isDefinition = false),
        )
        val total = listOf(
            rangeOf(text, "Total (€)", "| Total (€) |", isDefinition = true),
            rangeOf(text, "total", "=sum(dépenses.total)", isDefinition = false),
            rangeOf(text, "total", "\${sum(dépenses.total)}", isDefinition = false),
            rangeOf(text, "total", "y: dépenses.total", isDefinition = false),
        )
        val cout = listOf(
            rangeOf(text, "coût", "{coût=", isDefinition = true),
            rangeOf(text, "coût", "\$coût €", isDefinition = false),
            rangeOf(text, "coût", "\${coût / voyageurs}", isDefinition = false),
            rangeOf(text, "coût", "round(coût / voyageurs", isDefinition = false),
        )
        val programme = listOf(
            rangeOf(text, "programme", "{programme=", isDefinition = true),
        )
        val bienvenue = listOf(
            rangeOf(text, "bienvenue", "{bienvenue=", isDefinition = true),
        )

        assertEveryCaretOffset(
            text,
            names,
            listOf(voyageurs, nuits, chambre, depenses, poste, parPersonne, total, cout, programme, bienvenue),
        )
    }

    @Test
    fun referenceNoteWithAllConstructsAtEveryCaretOffset() {
        val uuid = "e7f2880a-6950-4820-8328-3d3663528768"
        val text = """
            # Projet
            
            ::var[Budget initial]{budget=100}
            ::var{marge=${'$'}{Budget - sum(lots.reste)}}
            ::note[Suivi annuel]{suivi=$uuid}
            
            ```api meteo
            GET https://api.example.com/v1?b=${'$'}{budget}
            ```
            
            Table: Lots
            | Lot | Prévus | Passés | Reste |
            |:----|-------:|-------:|------:|
            | A | 10 | 4 | =prévus - passés |
            | **Total** | =sum(lots.prévus) | =sum(lots.passés) | =sum(lots.reste) |
            
            Reste ${'$'}marge sur ${'$'}{count(lots)} lots, voir ${'$'}{suivi.total} et ${'$'}{meteo.temp}.
        """.trimIndent()
        val names = namesOf(text)

        val budget = listOf(
            rangeOf(text, "budget", "{budget=100}", isDefinition = true),
            rangeOf(text, "Budget", "\${Budget - sum(lots.reste)}", isDefinition = false),
            rangeOf(text, "budget", "?b=\${budget}", isDefinition = false),
        )
        val marge = listOf(
            rangeOf(text, "marge", "{marge=", isDefinition = true),
            rangeOf(text, "marge", "\$marge sur", isDefinition = false),
        )
        val suivi = listOf(
            rangeOf(text, "suivi", "{suivi=$uuid}", isDefinition = true),
            rangeOf(text, "suivi", "\${suivi.total}", isDefinition = false),
        )
        val meteo = listOf(
            rangeOf(text, "meteo", "```api meteo", isDefinition = true),
            rangeOf(text, "meteo", "\${meteo.temp}", isDefinition = false),
        )
        val lots = listOf(
            rangeOf(text, "lots", "sum(lots.reste)}", isDefinition = false),
            rangeOf(text, "Lots", "Table: Lots", isDefinition = true),
            rangeOf(text, "lots", "=sum(lots.prévus)", isDefinition = false),
            rangeOf(text, "lots", "=sum(lots.passés)", isDefinition = false),
            rangeOf(text, "lots", "=sum(lots.reste)", isDefinition = false),
            rangeOf(text, "lots", "count(lots)", isDefinition = false),
        )
        val lot = listOf(
            rangeOf(text, "Lot", "| Lot |", isDefinition = true),
        )
        val prevus = listOf(
            rangeOf(text, "Prévus", "| Prévus |", isDefinition = true),
            rangeOf(text, "prévus", "=prévus - passés", isDefinition = false),
            rangeOf(text, "prévus", "=sum(lots.prévus)", isDefinition = false),
        )
        val passes = listOf(
            rangeOf(text, "Passés", "| Passés |", isDefinition = true),
            rangeOf(text, "passés", "=prévus - passés", isDefinition = false),
            rangeOf(text, "passés", "=sum(lots.passés)", isDefinition = false),
        )
        val reste = listOf(
            rangeOf(text, "reste", "sum(lots.reste)}", isDefinition = false),
            rangeOf(text, "Reste", "| Reste |", isDefinition = true),
            rangeOf(text, "reste", "=sum(lots.reste)", isDefinition = false),
        )

        val suiviTotal = rangeOf(text, "total", "\${suivi.total}")
        val meteoTemp = rangeOf(text, "temp", "\${meteo.temp}")

        assertEveryCaretOffset(
            text = text,
            names = names,
            groups = listOf(budget, marge, suivi, meteo, lots, lot, prevus, passes, reste),
            undefinedRanges = listOf(suiviTotal.start..suiviTotal.end, meteoTemp.start..meteoTemp.end),
        )
    }

    @Test
    fun fieldResteAndColumnResteStayApartInEveryScope() {
        val text = """
            ::var{reste=100}
            
            Table: Lots
            | Prévus | Reste |
            |-------:|------:|
            | 10 | =prévus + reste |
            
            Table: Autre
            | Qté | Calcul |
            |----:|-------:|
            | 2 | =qté + reste |
            
            En prose : ${'$'}reste et ${'$'}{reste + sum(lots.reste)}.
        """.trimIndent()
        val names = namesOf(text)

        val fieldReste = listOf(
            rangeOf(text, "reste", "{reste=100}", isDefinition = true),
            rangeOf(text, "reste", "=qté + reste", isDefinition = false),
            rangeOf(text, "reste", "\$reste et", isDefinition = false),
            rangeOf(text, "reste", "\${reste +", isDefinition = false),
        )
        val columnReste = listOf(
            rangeOf(text, "Reste", "| Reste |", isDefinition = true),
            rangeOf(text, "reste", "=prévus + reste", isDefinition = false),
            rangeOf(text, "reste", "lots.reste", isDefinition = false),
        )

        for (occ in fieldReste) {
            for (caret in occ.start..occ.end) {
                val token = assertNotNull(noteeNameAt(text, caret))
                assertEquals(fieldReste, noteeNameOccurrences(text, token, names))
            }
        }
        for (occ in columnReste) {
            for (caret in occ.start..occ.end) {
                val token = assertNotNull(noteeNameAt(text, caret))
                assertEquals(columnReste, noteeNameOccurrences(text, token, names))
            }
        }
    }

    @Test
    fun linkedNoteMemberDoesNotLightAFieldOfTheSameNameInThisNote() {
        val uuid = "e7f2880a-6950-4820-8328-3d3663528768"
        val text = """
            ::var{total=42}
            ::note[Suivi]{suivi=$uuid}
            
            Ce mois : ${'$'}total, l'an dernier : ${'$'}{suivi.total}.
        """.trimIndent()
        val names = listOf(
            NoteeDefinedName("total", NoteeDefinedKind.Field),
            NoteeDefinedName("suivi", NoteeDefinedKind.Link, keys = listOf("total")),
        )

        val fieldTotal = listOf(
            rangeOf(text, "total", "{total=42}", isDefinition = true),
            rangeOf(text, "total", "\$total,", isDefinition = false),
        )
        val linkSuivi = listOf(
            rangeOf(text, "suivi", "{suivi=$uuid}", isDefinition = true),
            rangeOf(text, "suivi", "\${suivi.total}", isDefinition = false),
        )
        val otherNoteTotal = rangeOf(text, "total", "\${suivi.total}")

        for (caret in otherNoteTotal.start..otherNoteTotal.end) {
            val token = assertNotNull(noteeNameAt(text, caret))
            assertEquals(emptyList(), noteeNameOccurrences(text, token, names))
        }
        for (occ in fieldTotal) {
            val token = assertNotNull(noteeNameAt(text, occ.start))
            assertEquals(fieldTotal, noteeNameOccurrences(text, token, names))
        }
        for (occ in linkSuivi) {
            val token = assertNotNull(noteeNameAt(text, occ.start))
            assertEquals(linkSuivi, noteeNameOccurrences(text, token, names))
        }
    }

    @Test
    fun caseAccentsUndefinedEscapesCodeFencesAndCaretBoundaries() {
        val text = """
            ::var{Budget=50}
            ::var{prévus=10}
            ::var{prevus=20}
            
            Prose budget et \${'$'}budget et ${'$'}typo et ${'$'}budget et ${'$'}{BUDGET + prévus - prevus}.
            
            ```kotlin
            val budget = 1
            println("${'$'}budget")
            ```
        """.trimIndent()
        val names = namesOf(text)

        val budgetOccurrences = listOf(
            rangeOf(text, "Budget", "{Budget=50}", isDefinition = true),
            rangeOf(text, "budget", "et \$budget et \${BUDGET", isDefinition = false),
            rangeOf(text, "BUDGET", "\${BUDGET +", isDefinition = false),
        )
        val prevusWithAccent = listOf(
            rangeOf(text, "prévus", "{prévus=10}", isDefinition = true),
            rangeOf(text, "prévus", "+ prévus -", isDefinition = false),
        )
        val prevusWithoutAccent = listOf(
            rangeOf(text, "prevus", "{prevus=20}", isDefinition = true),
            rangeOf(text, "prevus", "- prevus}", isDefinition = false),
        )

        // Caret boundaries on $budget: one before, at start, inside, at end, one after
        val use = budgetOccurrences[1]
        assertNull(noteeNameAt(text, use.start - 1)) // before $, one char before first char of name
        for (caret in use.start..use.end) {
            val token = assertNotNull(noteeNameAt(text, caret))
            assertEquals(budgetOccurrences, noteeNameOccurrences(text, token, names))
        }
        assertNull(noteeNameAt(text, use.end + 1))

        // Accents count: prévus and prevus never light each other
        assertEquals(
            prevusWithAccent,
            noteeNameOccurrences(text, assertNotNull(noteeNameAt(text, prevusWithAccent[0].start)), names),
        )
        assertEquals(
            prevusWithoutAccent,
            noteeNameOccurrences(text, assertNotNull(noteeNameAt(text, prevusWithoutAccent[0].start)), names),
        )

        // Undefined $typo lights nothing
        val typo = rangeOf(text, "typo", "\$typo")
        val typoToken = assertNotNull(noteeNameAt(text, typo.start))
        assertEquals(emptyList(), noteeNameOccurrences(text, typoToken, names))

        // Word in prose without $ and escaped \$budget light nothing
        val proseWord = rangeOf(text, "budget", "Prose budget")
        assertNull(noteeNameAt(text, proseWord.start + 2))
        val escaped = rangeOf(text, "budget", "\\\$budget")
        assertNull(noteeNameAt(text, escaped.start + 2))

        // Word and $interpolation inside ```kotlin fence light nothing
        val kotlinWord = rangeOf(text, "budget", "val budget")
        assertNull(noteeNameAt(text, kotlinWord.start + 2))
        val kotlinInterp = rangeOf(text, "budget", "\"\$budget\"")
        val kotlinToken = noteeNameAt(text, kotlinInterp.start + 2)
        if (kotlinToken != null) {
            assertEquals(emptyList(), noteeNameOccurrences(text, kotlinToken, names))
        }
    }

    @Test
    fun speedOnTwoThousandLineNoteIsUnderThreeHundredMilliseconds() {
        val builder = StringBuilder()
        builder.appendLine("::var[Budget]{budget=1000}")
        builder.appendLine("Table: Lots")
        builder.appendLine("| Lot | Prévus | Passés | Reste |")
        builder.appendLine("|:----|-------:|-------:|------:|")
        for (i in 1..200) {
            builder.appendLine("| Lot $i | ${i * 2} | $i | =prévus - passés |")
        }
        for (i in 1..1_800) {
            if (i % 50 == 0) {
                builder.appendLine("Ligne $i : il reste \$budget et \${sum(lots.reste) + budget}.")
            } else {
                builder.appendLine("Ligne $i de texte ordinaire dans la note pour mesurer la vitesse.")
            }
        }
        val text = builder.toString()
        assertTrue(text.lines().size >= 2_000)
        val names = namesOf(text)
        val caretInBudget = text.lastIndexOf("\$budget") + 3
        val caretInReste = text.lastIndexOf("lots.reste") + 6

        // Warm up once
        val warmToken = assertNotNull(noteeNameAt(text, caretInBudget))
        assertTrue(noteeNameOccurrences(text, warmToken, names).size > 30)

        val elapsed = measureTimeMillis {
            val token1 = assertNotNull(noteeNameAt(text, caretInBudget))
            val occ1 = noteeNameOccurrences(text, token1, names)
            assertEquals(1 + 36 * 2, occ1.size)

            val token2 = assertNotNull(noteeNameAt(text, caretInReste))
            val occ2 = noteeNameOccurrences(text, token2, names)
            assertEquals(1 + 36, occ2.size)
        }
        assertTrue(elapsed < 300, "Expected < 300 ms on 2,000-line note, took ${elapsed} ms")
    }
}
