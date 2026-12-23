package com.melanoxy.noteelus.notee

import com.melanoxy.noteelus.core.notee.NoteeData
import com.melanoxy.noteelus.core.notee.NoteeEditorResult
import com.melanoxy.noteelus.core.notee.NoteeEditorResults
import com.melanoxy.noteelus.core.notee.NoteeResultWay
import com.melanoxy.noteelus.core.notee.NoteeShownResult
import com.melanoxy.noteelus.core.notee.NoteeShownValue
import com.melanoxy.noteelus.core.notee.NoteeTableAligner
import com.melanoxy.noteelus.core.notee.noteeEditorResultsOf
import com.melanoxy.noteelus.core.notee.noteeShownNumber
import com.melanoxy.noteelus.core.notee.noteeValuesOf
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// What the editor shows beside the formulas of a note: the values the pane computed, found again at
// their formulas, and moved with what is typed until they are computed again
class NoteeEditorResultsTest {

    private val note = """
        # Refonte du site

        Table: Lots
        | Lot | Responsable | Prévus (j) | Passés (j) | Reste (j) | État |
        |:----|:------------|-----------:|-----------:|----------:|:----:|
        | Maquettes | Inès | 12 | 12 | =prévus - passés | Fini {bg=green} |
        | API de réservation | Karim | 25 | 19 | =prévus - passés | En cours {bg=blue} |
        | Paiement | Léa | 15 | 6 | =prévus - passés | En retard {bg=red} |
        | Tests | Karim | 10 | 0 | =prévus - passés | À faire |
        | **Total** | | =sum(lots.prévus) | =sum(lots.passés) | =sum(lots.reste) | |

        ::var[Personnes]{personnes=3}
        ::var-hide{chacun=${'$'}{sum(lots.reste) / personnes}}

        Il reste **${'$'}{sum(lots.reste)} jours** de travail : à ${'$'}personnes, ${'$'}chacun jours chacun, ${'$'}{1 / 0} et `${'$'}{pas ici}`.
    """.trimIndent()

    private fun resultsOf(text: String): List<NoteeEditorResult> {
        val blocks = parseNoteeBlocks(text)
        val values = noteeValuesOf(blocks)
        val shown = { value: NoteeData -> when (value) {
            is NoteeData.Number -> noteeShownNumber(value)
            is NoteeData.Text -> value.text
            else -> value.toString()
        } }
        return noteeEditorResultsOf(text, blocks, values, shown) { source ->
            when (val value = values.valueOfFormula(source)) {
                is NoteeData.Error -> NoteeShownValue("${value.problem.code} explained", isChip = true)
                else -> NoteeShownValue(shown(value), isChip = false)
            }
        }
    }

    @Test
    fun eachFormulaHasItsResultAtItsEnd() {
        val results = resultsOf(note)
        fun at(result: NoteeEditorResult) = note.substring(result.start, result.end) to result.text
        assertEquals(
            listOf(
                "=prévus - passés" to "0", "=prévus - passés" to "6", "=prévus - passés" to "9", "=prévus - passés" to "10",
                "=sum(lots.prévus)" to "62", "=sum(lots.passés)" to "37", "=sum(lots.reste)" to "25",
                "::var-hide{chacun=\${sum(lots.reste) / personnes}}" to "8,33",
                "\${sum(lots.reste)}" to "25", "\$personnes" to "3", "\$chacun" to "8,33", "\${1 / 0}" to "#DIV/0",
            ),
            results.map(::at),
        )
        // A cell's formula and a ${'$'}name take what is typed at their end; a ${'$'}{…} and a line do not
        assertEquals(listOf(true, true, true, true, true, true, true, false, false, true, true, false), results.map { it.isOpenAtEnd })
        assertEquals(listOf("#DIV/0"), results.filter { it.isError }.map { it.text })
        // The formula in code is no formula
        assertTrue(results.none { "pas ici" in note.substring(it.start, it.end) })
    }

    // What a key costs in a note of 50 formulas, 25 in a table and 25 in its text, on top of the
    // pane's own build: finding the results again in that build, and in the editor moving them with
    // the key, lining the table up with them and colouring them. Printed, never asserted
    @Test
    fun whatAKeyCostsInANoteOf50Formulas() {
        val rows = (1..25).joinToString("\n") { "| Jour $it | ${it % 9} | 40 | =heures * tarif |" }
        val prose = (1..25).joinToString("\n\n") { "Semaine $it : \${sum(heures.montant) / $it} € pour \$personnes, et du texte autour pour faire une ligne." }
        var text = "# Heures\n\n::var[Personnes]{personnes=3}\n\nTable: heures\n| Jour | Heures | Tarif | Montant |\n|---|---:|---:|---:|\n$rows\n\n$prose\n"
        val blocks = parseNoteeBlocks(text)
        val values = noteeValuesOf(blocks)
        val inline = HashMap<String, NoteeShownValue>()
        fun inlineOf(source: String) = inline.getOrPut(source) { NoteeShownValue(values.valueOfFormula(source).let { if (it is NoteeData.Number) noteeShownNumber(it) else it.toString() }, isChip = false) }
        val found = noteeEditorResultsOf(text, blocks, values, { if (it is NoteeData.Number) noteeShownNumber(it) else it.toString() }, ::inlineOf)
        assertEquals(75, found.size) // 25 cells, 25 ${…} and 25 $personnes

        val pane = mutableListOf<Long>()
        repeat(200) {
            val start = System.nanoTime()
            noteeEditorResultsOf(text, blocks, values, { if (it is NoteeData.Number) noteeShownNumber(it) else it.toString() }, ::inlineOf)
            pane += System.nanoTime() - start
        }

        val results = NoteeEditorResults(1, text, found)
        val aligner = NoteeTableAligner()
        val editor = mutableListOf<Long>()
        val style = androidx.compose.ui.text.SpanStyle(color = androidx.compose.ui.graphics.Color.Gray)
        fun shownResults(now: String) = results.resultsFor(now).map { NoteeShownResult(it.start, it.end, " → ${it.text}", it.isError, !it.isOpenAtEnd, NoteeResultWay.After) }
        aligner.viewOf(text, 120, shownResults(text))
        // A key in the text, then a key in a cell of the table, a hundred times each
        var place = text.indexOf("du texte autour")
        repeat(100) {
            text = text.substring(0, place) + "a" + text.substring(place)
            place++
            val start = System.nanoTime()
            val shown = aligner.viewOf(text, 120, shownResults(text)).shown!!
            com.melanoxy.noteelus.ui.components.items.shownAnnotated(androidx.compose.ui.text.AnnotatedString(text), shown, style, style)
            editor += System.nanoTime() - start
        }
        place = text.indexOf("| Jour 12") + 9
        repeat(100) {
            text = text.substring(0, place) + "b" + text.substring(place)
            place++
            val start = System.nanoTime()
            val shown = aligner.viewOf(text, 120, shownResults(text)).shown!!
            com.melanoxy.noteelus.ui.components.items.shownAnnotated(androidx.compose.ui.text.AnnotatedString(text), shown, style, style)
            editor += System.nanoTime() - start
        }
        pane.sort()
        editor.sort()
        println(
            "A note of ${text.length} characters, 75 results: found again in the pane's build in ${pane[pane.size / 2] / 1_000} µs at the median; " +
                "in the editor, a key moves, lines up and colours them in ${editor[editor.size / 2] / 1_000} µs at the median, ${editor[editor.size * 9 / 10] / 1_000} µs at the 90th percentile"
        )
    }

    @Test
    fun aNoteWithoutAFormulaHasNoResult() {
        assertEquals(emptyList(), resultsOf("# Courses\n\n| a | b |\n|---|---|\n| 1 | 2 |\n\nDu pain, 5 \$ le kilo."))
    }

    @Test
    fun theResultsMoveWithWhatIsTypedAndThoseOfAFormulaChangedWaitForTheirNewValue() {
        val results = NoteeEditorResults(1, note, resultsOf(note))
        // Typed before the table: all move
        val before = "Note : $note"
        assertEquals(results.results.map { it.start + 7 }, results.resultsFor(before).map { it.start })
        // Typed at the end of the first formula: its result waits, the others are where they were or moved
        val firstEnd = results.results.first().end
        val typing = note.substring(0, firstEnd) + "x" + note.substring(firstEnd)
        val moved = results.resultsFor(typing)
        assertEquals(results.results.size - 1, moved.size)
        assertEquals(results.results.drop(1).map { it.start + 1 }, moved.map { it.start })
        // Typed just after a ${'$'}{…}: it keeps its result, before what is typed
        val braced = results.results.first { note.substring(it.start, it.end) == "\${sum(lots.reste)}" }
        val after = note.substring(0, braced.end) + "!" + note.substring(braced.end)
        assertTrue(results.resultsFor(after).any { it.start == braced.start && it.end == braced.end && it.text == "25" })
        // Typed just after a ${'$'}name: it is another name now, and waits
        val name = results.results.first { note.substring(it.start, it.end) == "\$personnes" }
        val longer = note.substring(0, name.end) + "s" + note.substring(name.end)
        assertTrue(results.resultsFor(longer).none { it.start == name.start })
        // The same text: the same list
        assertTrue(results.resultsFor(typing) === results.resultsFor(typing))
    }
}
