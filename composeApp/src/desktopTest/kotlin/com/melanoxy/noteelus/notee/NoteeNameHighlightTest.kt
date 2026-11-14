package com.melanoxy.noteelus.notee

import java.io.File
import kotlin.random.Random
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

    private data class RecordedNameKey(
        val table: String?,
        val name: String,
    )

    private class GeneratedNote(
        val text: String,
        val occurrencesByName: Map<RecordedNameKey, List<NoteeNameOccurrence>>,
        val proseOffsets: List<Int>,
        val formulas: List<String>,
    )

    private fun generateNote(seed: Int): GeneratedNote {
        val rng = Random(seed)
        val fieldPool = listOf("Budget", "Épargne", "Coût", "Réserve", "Marge", "Plafond", "Acompte", "Impôt", "Solde", "Taux_été")
        val tablePool = listOf("Lots", "Dépenses", "Achats", "Étapes", "Postes")
        val columnPool = listOf("Prévus", "Passés", "Tarif", "Quantité", "Montant", "Heures", "Écart", "Bonus")
        val linkPool = listOf("Suivi", "Bilan", "Annuel", "Archive", "Équipe")
        val linkKeyPool = listOf("total", "reste", "solde", "clé")
        val apiPool = listOf("meteo", "cours", "indice", "tarifs")
        val apiKeyPool = listOf("temp", "taux", "valeur")
        val uuid = "e7f2880a-6950-4820-8328-3d3663528768"

        val fields = fieldPool.shuffled(rng).take(rng.nextInt(2, 5))
        val tableName = tablePool.random(rng)
        val shuffledCols = columnPool.shuffled(rng)
        val col1 = shuffledCols[0]
        val col2 = shuffledCols[1]
        // Columns named as fields sometimes
        val col3 = if (rng.nextBoolean()) fields.first() else shuffledCols[2]
        val nonColumnField = fields.first { !it.equals(col3, ignoreCase = true) }
        val linkName = linkPool.random(rng)
        val linkKey = linkKeyPool.random(rng)
        val apiName = apiPool.random(rng)
        val apiKey = apiKeyPool.random(rng)

        fun varyCase(word: String): String = when (rng.nextInt(4)) {
            0 -> word
            1 -> word.lowercase()
            2 -> word.uppercase()
            else -> word.lowercase().replaceFirstChar { it.uppercaseChar() }
        }

        fun anotherCase(word: String): String =
            if (word == word.lowercase()) word.uppercase() else word.lowercase()

        val sb = StringBuilder()
        val recorded = LinkedHashMap<RecordedNameKey, MutableList<NoteeNameOccurrence>>()
        val proseOffsets = ArrayList<Int>()
        val formulas = ArrayList<String>()

        fun appendName(written: String, isDefinition: Boolean, table: String? = null) {
            val start = sb.length
            sb.append(written)
            val end = sb.length
            val key = RecordedNameKey(table?.lowercase(), written.lowercase())
            recorded.getOrPut(key) { ArrayList() } += NoteeNameOccurrence(start, end, isDefinition)
        }

        fun appendPlainProseLine(line: String) {
            val start = sb.length
            sb.append(line)
            val end = sb.length
            for (offset in start..end) {
                proseOffsets += offset
            }
            sb.append('\n')
        }

        val buildFieldsBlock: () -> Unit = {
            val f0Def = varyCase(fields[0])
            sb.append("::var[Libellé 0]{")
            appendName(f0Def, isDefinition = true)
            sb.append("=").append(rng.nextInt(10, 500)).append("}\n")

            val f1Def = varyCase(fields[1])
            sb.append("::var[Libellé 1]{")
            appendName(f1Def, isDefinition = true)
            if (rng.nextBoolean()) {
                val u0 = varyCase(fields[0])
                sb.append("=\${")
                appendName(u0, isDefinition = false)
                sb.append(" * 2}}\n")
                formulas += "$u0 * 2"
            } else {
                sb.append("=").append(rng.nextInt(10, 500)).append("}\n")
            }

            for (i in 2 until fields.size) {
                val fiDef = varyCase(fields[i])
                sb.append("::var[Libellé $i]{")
                appendName(fiDef, isDefinition = true)
                sb.append("=").append(rng.nextInt(10, 500)).append("}\n")
            }

            // Some fields written twice with another case (second ::var is definedTwice, not a definition)
            if (rng.nextBoolean()) {
                val dupName = anotherCase(f0Def)
                sb.append("::var[Doublon]{$dupName=").append(rng.nextInt(1, 99)).append("}\n")
            }
        }

        val buildLinkBlock: () -> Unit = {
            sb.append("::note[Note liée]{")
            appendName(varyCase(linkName), isDefinition = true)
            sb.append("=").append(uuid).append("}\n")
        }

        val buildApiBlock: () -> Unit = {
            sb.append("```api ")
            appendName(varyCase(apiName), isDefinition = true)
            sb.append('\n')
            val uField = varyCase(fields[0])
            sb.append("GET https://api.example.com/v1?b=\${")
            appendName(uField, isDefinition = false)
            sb.append("}\n```\n")
            formulas += uField
        }

        val buildTableBlock: () -> Unit = {
            sb.append("Table: ")
            appendName(varyCase(tableName), isDefinition = true)
            sb.append('\n')
            sb.append("| ")
            appendName(varyCase(col1), isDefinition = true, table = tableName)
            sb.append(" | ")
            appendName(varyCase(col2), isDefinition = true, table = tableName)
            sb.append(" | ")
            appendName(varyCase(col3), isDefinition = true, table = tableName)
            sb.append(" |\n")
            sb.append("|:---|---:|---:|\n")

            // Row 1: =col1 - col2
            val r1c1 = varyCase(col1)
            val r1c2 = varyCase(col2)
            sb.append("| ").append(rng.nextInt(10, 99)).append(" | ").append(rng.nextInt(1, 9)).append(" | =")
            appendName(r1c1, isDefinition = false, table = tableName)
            sb.append(" - ")
            appendName(r1c2, isDefinition = false, table = tableName)
            sb.append(" |\n")
            formulas += "$r1c1 - $r1c2"

            // Row 2: bare col3 (resolves to column inside table even when named as a field), bare field, and x.col
            val r2c3 = varyCase(col3)
            val r2Field = varyCase(nonColumnField)
            val r2Tab = varyCase(tableName)
            val r2Col1 = varyCase(col1)
            sb.append("| ").append(rng.nextInt(10, 99)).append(" | =")
            appendName(r2c3, isDefinition = false, table = tableName)
            sb.append(" + ")
            appendName(r2Field, isDefinition = false, table = null)
            sb.append(" | =")
            appendName(r2Tab, isDefinition = false, table = null)
            sb.append('.')
            appendName(r2Col1, isDefinition = false, table = tableName)
            sb.append(" |\n")
            formulas += "$r2c3 + $r2Field"
            formulas += "$r2Tab.$r2Col1"

            // Row 3: =sum(x.col)
            val r3Tab1 = varyCase(tableName)
            val r3Col2 = varyCase(col2)
            val r3Tab2 = varyCase(tableName)
            val r3Col3 = varyCase(col3)
            sb.append("| Total | =sum(")
            appendName(r3Tab1, isDefinition = false, table = null)
            sb.append('.')
            appendName(r3Col2, isDefinition = false, table = tableName)
            sb.append(") | =sum(")
            appendName(r3Tab2, isDefinition = false, table = null)
            sb.append('.')
            appendName(r3Col3, isDefinition = false, table = tableName)
            sb.append(") |\n")
            formulas += "sum($r3Tab1.$r3Col2)"
            formulas += "sum($r3Tab2.$r3Col3)"
        }

        val buildValueProseBlock: () -> Unit = {
            // Prose with $name, ${a + name * 2}, x.col, sum(x.col), link.key, api.key, and plain words without $
            val pStart = sb.length
            val plainWord = varyCase(fields[0])
            sb.append("Prose avec $plainWord puis ")
            for (offset in pStart..sb.length) proseOffsets += offset

            // Bare $name in prose (resolves to the field even when col3 shares its name)
            val bareField = varyCase(fields[0])
            sb.append('$')
            appendName(bareField, isDefinition = false, table = null)
            formulas += bareField

            val mid1Start = sb.length
            sb.append(" et ")
            for (offset in (mid1Start + 1)..sb.length) proseOffsets += offset

            // ${a + name * 2}
            val fA = varyCase(fields[0])
            val fB = varyCase(fields[1])
            sb.append("\${")
            appendName(fA, isDefinition = false, table = null)
            sb.append(" + ")
            appendName(fB, isDefinition = false, table = null)
            sb.append(" * 2}")
            formulas += "$fA + $fB * 2"

            val mid2Start = sb.length
            sb.append(" ainsi que ")
            for (offset in (mid2Start + 1)..sb.length) proseOffsets += offset

            // ${x.col} and ${sum(x.col)}
            val pTab1 = varyCase(tableName)
            val pCol1 = varyCase(col3)
            sb.append("\${")
            appendName(pTab1, isDefinition = false, table = null)
            sb.append('.')
            appendName(pCol1, isDefinition = false, table = tableName)
            sb.append("} et \${sum(")
            val pTab2 = varyCase(tableName)
            val pCol2 = varyCase(col1)
            appendName(pTab2, isDefinition = false, table = null)
            sb.append('.')
            appendName(pCol2, isDefinition = false, table = tableName)
            sb.append(")} et \${")
            formulas += "$pTab1.$pCol1"
            formulas += "sum($pTab2.$pCol2)"

            // ${link.key} and ${api.key}
            val pLink = varyCase(linkName)
            appendName(pLink, isDefinition = false, table = null)
            sb.append('.').append(linkKey).append("} et \${")
            val pApi = varyCase(apiName)
            appendName(pApi, isDefinition = false, table = null)
            sb.append('.').append(apiKey).append("}")
            formulas += "$pLink.$linkKey"
            formulas += "$pApi.$apiKey"

            val endStart = sb.length
            sb.append(" fin de ligne.")
            for (offset in (endStart + 1)..sb.length) proseOffsets += offset
            sb.append('\n')
        }

        val buildPlainProseBlock1: () -> Unit = {
            appendPlainProseLine(
                "Texte ordinaire : ${varyCase(fields[0])} ${varyCase(fields[1])} ${varyCase(col3)} ${varyCase(tableName)} ${varyCase(col1)} ${varyCase(col2)} ${varyCase(linkName)} ${varyCase(apiName)} sans signe.",
            )
        }

        val buildPlainProseBlock2: () -> Unit = {
            appendPlainProseLine(
                "Autre paragraphe avec ${anotherCase(fields[0])} et ${anotherCase(tableName)} et ${anotherCase(col1)} et ${anotherCase(linkName)} écrits en prose.",
            )
        }

        val blocks = listOf(
            buildFieldsBlock,
            buildLinkBlock,
            buildApiBlock,
            buildTableBlock,
            buildValueProseBlock,
            buildPlainProseBlock1,
            buildPlainProseBlock2,
        ).shuffled(rng)

        blocks.forEachIndexed { index, block ->
            if (index > 0) sb.append('\n')
            block()
        }

        return GeneratedNote(
            text = sb.toString(),
            occurrencesByName = recorded,
            proseOffsets = proseOffsets,
            formulas = formulas,
        )
    }

    @Test
    fun generatedNotesMatchRecordedDefinitionsUsesAndPlainProse() {
        for (seed in 1..200) {
            val generated = generateNote(seed)
            val text = generated.text
            val definedNames = noteeValuesOf(parseNoteeBlocks(text)).definedNames()
            val sampleRng = Random(seed)

            for ((key, expected) in generated.occurrencesByName) {
                assertTrue(expected.isNotEmpty(), "Seed $seed: empty recorded list for $key")
                for (i in expected.indices) {
                    val occ = expected[i]
                    assertTrue(occ.start < occ.end, "Seed $seed: empty range $occ for $key")
                    if (i > 0) {
                        assertTrue(
                            expected[i - 1].end < occ.start,
                            "Seed $seed: overlapping or unordered ranges ${expected[i - 1]} and $occ for $key",
                        )
                    }
                    assertTrue(
                        text.substring(occ.start, occ.end).equals(key.name, ignoreCase = true),
                        "Seed $seed: range text '${text.substring(occ.start, occ.end)}' does not match '${key.name}'",
                    )
                }

                val allCarets = expected.flatMap { occ -> (occ.start..occ.end).map { caret -> caret to occ } }
                val sampledCarets = allCarets.shuffled(sampleRng).take(5)
                for ((caret, expectedOcc) in sampledCarets) {
                    val token = assertNotNull(
                        noteeNameAt(text, caret),
                        "Seed $seed: expected name token at caret=$caret for $key",
                    )
                    assertTrue(
                        token.name.equals(key.name, ignoreCase = true),
                        "Seed $seed: expected token name '${key.name}', got '${token.name}' at caret=$caret",
                    )
                    assertEquals(expectedOcc.start, token.start, "Seed $seed: token start mismatch at caret=$caret")
                    assertEquals(expectedOcc.end, token.end, "Seed $seed: token end mismatch at caret=$caret")

                    val actual = noteeNameOccurrences(text, token, definedNames)
                    assertEquals(
                        expected,
                        actual,
                        "Seed $seed: occurrences mismatch for $key at caret=$caret",
                    )
                    for (i in actual.indices) {
                        val range = actual[i]
                        if (i > 0) assertTrue(actual[i - 1].end <= range.start, "Seed $seed: overlapping ranges in $actual")
                        assertTrue(
                            text.substring(range.start, range.end).equals(key.name, ignoreCase = true),
                            "Seed $seed: occurrence text '${text.substring(range.start, range.end)}' != '${key.name}'",
                        )
                    }
                }
            }

            for (caret in generated.proseOffsets) {
                assertNull(
                    noteeNameAt(text, caret),
                    "Seed $seed: expected null in plain prose at caret=$caret ('${text.take(caret).takeLast(12)}|${text.drop(caret).take(12)}')",
                )
            }
        }
    }

    private fun extractNoteFormulas(text: String): List<String> {
        val formulas = ArrayList<String>()
        val toSee = ArrayDeque<Iterator<NoteeBlock>>()
        toSee.addLast(parseNoteeBlocks(text).iterator())
        while (toSee.isNotEmpty()) {
            val iter = toSee.last()
            if (!iter.hasNext()) {
                toSee.removeLast()
                continue
            }
            when (val block = iter.next()) {
                is NoteeBlock.Container -> toSee.addLast(block.blocks.iterator())
                is NoteeBlock.Table -> {
                    for (row in block.rows) {
                        for (cell in row.cells) {
                            if (cell.isFormula) {
                                formulas += cell.text.substring(1)
                            } else {
                                for (site in findNoteeValues(text.substring(cell.start, cell.end))) {
                                    formulas += site.source
                                }
                            }
                        }
                    }
                }
                is NoteeBlock.Directive -> {
                    if (block.name.substringBefore('-').equals("var", ignoreCase = true)) {
                        val field = readNoteeField(block) as? NoteeField
                        if (field != null && field.value.kind == NoteeValueKind.Computed) {
                            formulas += field.value.text.removePrefix("\${").removeSuffix("}")
                        }
                    }
                }
                is NoteeBlock.Paragraph, is NoteeBlock.Title, is NoteeBlock.Quote, is NoteeBlock.ItemList -> {
                    for (site in findNoteeValues(text.substring(block.start, block.end))) {
                        formulas += site.source
                    }
                }
                else -> {}
            }
        }
        return formulas
    }

    private fun assertFormulaScannerMatchesLexer(source: String) {
        val parsed = readNoteeFormula(source)
        if (parsed.error != null) return

        val emitted = ArrayList<NoteeNameToken>()
        scanFormulaNames(
            source = source,
            baseOffset = 0,
            rowColumns = emptySet(),
            tableName = null,
            tableBlockStart = -1,
        ) { emitted += it }

        val topWords = emitted.filter { it.table == null }.map { it.name }
        assertEquals(
            parsed.names.map { it.name },
            topWords,
            "Top-level formula names mismatch for '$source'",
        )

        val scannedNames = ArrayList<NoteeFormulaName>()
        var i = 0
        while (i < emitted.size) {
            val tok = emitted[i]
            assertNull(tok.table, "Unexpected after-dot token '${tok.name}' without top-level prefix in '$source'")
            val next = emitted.getOrNull(i + 1)
            if (next != null && next.table != null) {
                assertEquals(tok.name, next.table, "After-dot prefix mismatch in '$source'")
                scannedNames += NoteeFormulaName(tok.name, next.name)
                i += 2
            } else {
                scannedNames += NoteeFormulaName(tok.name, null)
                i += 1
            }
        }
        assertEquals(
            parsed.names,
            scannedNames,
            "Formula names and after-dot keys mismatch for '$source'",
        )
    }

    @Test
    fun scanFormulaNamesMatchesReadNoteeFormulaOnDemoAndGeneratedNotes() {
        val valise = File("src/commonMain/composeResources/files/demo/lisbonne-valise.md").readText()
        val budget = File("src/commonMain/composeResources/files/demo/lisbonne-budget.md").readText()
        val demoFormulas = extractNoteFormulas(valise) + extractNoteFormulas(budget)
        assertTrue(demoFormulas.isNotEmpty())
        for (source in demoFormulas) {
            assertNull(readNoteeFormula(source).error, "Demo formula '$source' should read without error")
            assertFormulaScannerMatchesLexer(source)
        }

        for (seed in 1..200) {
            val generated = generateNote(seed)
            val allFormulas = generated.formulas + extractNoteFormulas(generated.text)
            assertTrue(allFormulas.isNotEmpty())
            for (source in allFormulas) {
                assertNull(readNoteeFormula(source).error, "Seed $seed formula '$source' should read without error")
                assertFormulaScannerMatchesLexer(source)
            }
        }
    }
}
