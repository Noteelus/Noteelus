package com.melanoxy.noteelus.notee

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
