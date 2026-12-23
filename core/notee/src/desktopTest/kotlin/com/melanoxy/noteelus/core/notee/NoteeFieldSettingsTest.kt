package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The edits that give a ::var line new settings: only what differs is written, the value never
class NoteeFieldSettingsTest {

    private fun apply(line: String, to: NoteeFieldSettings): String? =
        noteeFieldSettingsEdits(line, to)?.let { line.withNoteeEdits(it) }

    private fun change(line: String, change: (NoteeFieldSettings) -> NoteeFieldSettings) =
        apply(line, change(noteeFieldSettingsOf(line)!!))

    @Test
    fun theSettingsAreRead() {
        assertEquals(NoteeFieldSettings("budget", "Budget", "num"), noteeFieldSettingsOf("::var[Budget]{budget=80}"))
        assertEquals(NoteeFieldSettings("v", "", "choice", listOf("a", "b c")), noteeFieldSettingsOf("::var{v=a options=a,\"b c\"}"))
        assertNull(noteeFieldSettingsOf("::var[Budget]"))
    }

    @Test
    fun nothingChangedWritesNothing() {
        val line = "::var-ro-num[Budget]{budget=80}"
        assertEquals(emptyList(), noteeFieldSettingsEdits(line, noteeFieldSettingsOf(line)!!))
    }

    @Test
    fun aLabelIsReplacedAddedOrRemoved() {
        assertEquals("::var[Reste]{budget=80}", change("::var[Budget]{budget=80}") { it.copy(label = "Reste") })
        assertEquals("::var[Reste]{budget=80}", change("::var{budget=80}") { it.copy(label = "Reste") })
        assertEquals("::var{budget=80}", change("::var[Budget]{budget=80}") { it.copy(label = "") })
        assertEquals("::var[**Gras** et [crochets]]{budget=80}", change("::var[Budget]{budget=80}") { it.copy(label = "**Gras** et [crochets]") })
    }

    @Test
    fun aLabelCanStartWithAMark() {
        assertEquals("::var[!Budget]{budget=Paul}", change("::var[Budget]{budget=Paul}") { it.copy(label = "!Budget") })
    }

    @Test
    fun aLabelThatWouldNotReadBackIsRefused() {
        assertNull(change("::var[Budget]{budget=80}") { it.copy(label = "a ] b") })
        assertNull(change("::var[Budget]{budget=80}") { it.copy(label = "a\nb") })
        // It would read as another field, v, whose label is x
        assertNull(change("::var[Budget]{budget=80}") { it.copy(label = "x]{v=2} [y") })
    }

    @Test
    fun aTypeReplacesTheLevelOrGoesLast() {
        assertEquals("::var-str{budget=80}", change("::var{budget=80}") { it.copy(type = "str") })
        assertEquals("::var-ro-bool{budget=80}", change("::var-ro-num{budget=80}") { it.copy(type = "bool") })
        assertEquals("::VAR-Edit-int[x]{a=1}", change("::VAR-Edit-NUM[x]{a=1}") { it.copy(type = "int") })
        assertEquals("::var-ro-int[Budget]{budget=80}", change("::var-ro[Budget]{budget=80}") { it.copy(type = "int") })
        assertEquals("::var-int[Budget]{budget=80}", change("::var[Budget]{budget=80}") { it.copy(type = "int") })
    }

    @Test
    fun theTypeAndTheLabelOfALineWithNeitherAreBothWritten() {
        assertEquals("::var-str[Reste]{budget=80}", change("::var{budget=80}") { it.copy(type = "str", label = "Reste") })
    }

    @Test
    fun theValueIsKeptWhateverTheType() {
        assertEquals("::var-num{v=abc}", change("::var-str{v=abc}") { it.copy(type = "num") })
        assertEquals("::var-bool{v=\"80\"}", change("::var{v=\"80\"}") { it.copy(type = "bool") })
        assertEquals("::var-str{v=12,50}", change("::var{v=12,50}") { it.copy(type = "str") })
    }

    @Test
    fun theValueFitsOrNot() {
        assertTrue(noteeValueFitsType("12,5", "num"))
        assertFalse(noteeValueFitsType("12,5", "int"))
        assertFalse(noteeValueFitsType("abc", "num"))
        assertTrue(noteeValueFitsType("TRUE", "bool"))
        assertFalse(noteeValueFitsType("1", "bool"))
        assertTrue(noteeValueFitsType("anything", "str"))
        assertTrue(noteeValueFitsType("anything", "choice"))
    }

    @Test
    fun aChoiceGetsItsOptions() {
        assertEquals(
            "::var-choice{ville=Lyon options=Lyon,Paris,\"Saint Étienne\"}",
            change("::var{ville=Lyon}") { it.copy(type = "choice", options = listOf("Lyon", "Paris", "Saint Étienne")) },
        )
        assertEquals(
            "::var-choice[Ville]{ville=Lyon options=Lyon,Paris}",
            change("::var[Ville]{ville=Lyon}") { it.copy(type = "choice", options = listOf("Lyon", "Paris")) },
        )
    }

    @Test
    fun theOptionsAreReplacedOrRemoved() {
        assertEquals("::var{v=a options=c,\"d e\"}", change("::var{v=a options=a,b}") { it.copy(options = listOf("c", "d e")) })
        assertEquals("::var-choice{v=a}", change("::var-choice{v=a options=a,b}") { it.copy(options = emptyList()) })
        assertEquals("::var-str{v=a}", change("::var{v=a options=a,b}") { it.copy(type = "str") })
        assertEquals("::var-num{v=1 w=2}", change("::var-choice{v=1 options=1,2 w=2}") { it.copy(type = "num") })
    }

    @Test
    fun anItemWithAQuoteIsEscaped() {
        val to = NoteeFieldSettings("v", "", "choice", listOf("l'école", "dit \"oui\""))
        val written = apply("::var-choice{v=a}", to)!!
        assertEquals(to.options, noteeFieldSettingsOf(written)!!.options)
    }

    @Test
    fun aNameIsRenamedOnlyIfItReads() {
        assertEquals("::var[Budget]{reste=80}", change("::var[Budget]{budget=80}") { it.copy(name = "reste") })
        assertEquals("::var{reste=80 options=a}", change("::var{budget=80 options=a}") { it.copy(name = "reste") })
        assertNull(change("::var{budget=80}") { it.copy(name = "mon budget") })
        assertNull(change("::var{budget=80}") { it.copy(name = "1a") })
        assertNull(change("::var{budget=80}") { it.copy(name = "") })
    }

    @Test
    fun everythingAtOnceKeepsTheRestOfTheLineAsItWas() {
        assertEquals(
            "::var-ro-choice[Fait ?]{fait=oui   options=a,b}",
            change("::var-ro-num[Budget]{budget=oui   options=x}") { it.copy(name = "fait", label = "Fait ?", type = "choice", options = listOf("a", "b")) },
        )
    }

    @Test
    fun aComputedValueIsKept() {
        assertEquals("::var[Reste]{reste=\${a + 1}}", change("::var[R]{reste=\${a + 1}}") { it.copy(type = "str", label = "Reste") })
    }

    @Test
    fun aLineWithoutAFieldGivesNothing() {
        assertNull(noteeFieldSettingsEdits("::var[Budget]", NoteeFieldSettings("a", "", "str")))
        assertNull(noteeFieldSettingsEdits("Budget", NoteeFieldSettings("a", "", "str")))
    }

    @Test
    fun readersOfAFieldAreCountedByName() {
        val note = "::var{budget=80}\n\n::var-hide{reste=\${budget - 5}}\n\nIl reste \$budget et \$Budget.\n\n```graph-line\nx: [1]\ny: [budget]\n```\n\nSans lien : \$autre"
        assertEquals(4, noteeFormulasReadingField(note, "budget"))
        assertEquals(0, noteeFormulasReadingField(note, "reste"))
        assertEquals(1, noteeFormulasReadingField(note, "AUTRE"))
        // budget.total reads the table budget, not the field of that name
        val table = "::var{budget=80}\n\nTable: Budget\n\n| total |\n|---|\n| 1 |\n\nIl reste \${budget.total}."
        assertEquals(0, noteeFormulasReadingField(table, "budget"))
    }
}
