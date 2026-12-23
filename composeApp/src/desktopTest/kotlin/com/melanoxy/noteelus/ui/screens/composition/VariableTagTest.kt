package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeDirectiveProblem
import com.melanoxy.noteelus.core.notee.NoteeField
import com.melanoxy.noteelus.core.notee.NoteeFieldCard
import com.melanoxy.noteelus.core.notee.noteeFieldValueOf
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.readNoteeField
import com.melanoxy.noteelus.ui.screens.editor.NASTY_VARIABLE_VALUES
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.fail

// A field before a text is typed into it: without quotes, in each kind of quotes, and with a type
private val STARTS = listOf("::var[T]{t=x}", "::var[T]{t=\"x\"}", "::var[T]{t=“x”}", "::var[T]{t=«x»}", "::var-str[T]{t=x}")

// How a ::var line reads as a field, and what the field writes into it
class VariableTagTest {

    private fun readingOf(line: String) = readNoteeField(parseNoteeBlocks(line).single() as NoteeBlock.Directive)

    private fun fieldOf(line: String) = readingOf(line) as? NoteeField ?: fail("No field in '$line': ${readingOf(line)}")

    // The line once value is typed into its field, or null when the field writes nothing
    private fun written(line: String, value: String): String? {
        val field = fieldOf(line)
        return noteeFieldValueOf(line, value)?.let { line.replaceRange(field.value.start, field.value.end, it) }
    }

    // The directives the rendered pane finds in the text
    private fun directivesIn(text: String) =
        parseNoteeBlocks(text).filterIsInstance<NoteeBlock.Directive>().map { text.substring(it.start, it.end) }

    private fun assertRoundTrips(start: String, value: String) {
        val line = written(start, value) ?: fail("'$value' is not written into '$start'")

        // A directive holds one line
        assertEquals(value.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' '), fieldOf(line).value.text, "In $line")
        assertEquals(fieldOf(start).type, fieldOf(line).type, "The type of $line")
        assertEquals(listOf(line), directivesIn("before\n$line\nafter"), "A value must not end its line")
        assertEquals(line, written(line, value), "Writing must be stable")
    }

    @Test
    fun nastyValuesRoundTrip() {
        STARTS.forEach { start -> NASTY_VARIABLE_VALUES.forEach { assertRoundTrips(start, it) } }
    }

    @Test
    fun anyMixOfTheSpecialCharactersRoundTrips() {
        val pieces = listOf(
            "\"", ";", "}", "{", "%", "22", "25", "7D", "=", "\\", " ", "\n", "a", "😀", "“", "”", "«", "»", "]", "\$", "`",
        )
        val random = Random(1)

        repeat(5_000) {
            assertRoundTrips(STARTS.random(random), List(random.nextInt(8)) { pieces.random(random) }.joinToString(""))
        }
    }

    // ---- WHAT A FIELD READS ----

    @Test
    fun aFieldIsTheFirstNameAndValueAndItsLabelItsNameWhenThereIsNone() {
        val field = fieldOf("::var[Âge (ans)]{flag âge=42 options=a,b}")
        assertEquals(listOf("âge", "Âge (ans)", "42"), listOf(field.name, field.label, field.value.text))

        assertEquals("options", fieldOf("::var{options=a,b m=a}").label)
    }

    @Test
    fun theLevelsOfAFieldGoInAnyOrderAndAnyCaseAndAnUnknownOneIsLeftOut() {
        listOf("::var-ro-int{n=4}", "::var-INT-Ro{n=4}", "::VAR-x-int-ro-edit{n=4}").forEach { line ->
            assertEquals("ro int", fieldOf(line).let { "${it.mode} ${it.type}" }, line)
        }
        assertEquals("edit num", fieldOf("::var{n=4}").let { "${it.mode} ${it.type}" })
    }

    // Each value as typed, and the type it gives a field without a type level: frozen forever
    @Test
    fun theTypeOfAFieldComesFromItsValue() {
        listOf(
            "cp=06000" to "str", "tel=0612345678" to "str", "r=0" to "num", "p=0,5" to "num", "p=-1.20" to "num",
            "p=−3" to "num", "budget=12,50" to "num", "fait=True" to "bool", "fait=false" to "bool", "c=\"80\"" to "str",
            "rdv=2026-11-03" to "str", "h=10:30" to "str", "tva=20%" to "str", "p=1." to "str", "nom=" to "str",
            "t=\"1 L\" options=\"0,5 L\",\"1 L\"" to "choice", "m=x options=a,b" to "choice",
        ).forEach { (attributes, type) ->
            assertEquals(type, fieldOf("::var[A]{$attributes}").type, attributes)
        }
        assertEquals("num", fieldOf("::var-num[A]{n=\"8\"}").type)
    }

    @Test
    fun aComputedValueIsReadOnly() {
        assertEquals("ro", fieldOf("::var-edit[Reste]{reste=\${budget - 5}}").mode)
        assertEquals("ro", fieldOf("::var[Reste]{reste=\${budget - 5}}").mode)
    }

    // As the reference note writes it: a value that is only there to be used elsewhere
    @Test
    fun aHiddenComputedValueStaysHidden() {
        assertEquals("hide", fieldOf("::var-hide{reste=\${budget - sum(courses.total)}}").mode)
        assertEquals("hide", fieldOf("::var-num-HIDE{reste=\${budget - 5}}").mode)
    }

    @Test
    fun aWordAfterAValueWithoutQuotesIsIgnored() {
        assertEquals(listOf("Paul"), fieldOf("::var[Nom]{nom=Jean Paul}").ignoredWords)
        assertEquals(listOf("Paul", "Marie"), fieldOf("::var[Nom]{nom=Jean Paul Marie x=1 y}").ignoredWords)
        assertEquals(emptyList(), fieldOf("::var[Nom]{nom=\"Jean\" Paul}").ignoredWords)
        assertEquals(emptyList(), fieldOf("::var[Nom]{nom=Jean x=1 Paul}").ignoredWords)
    }

    @Test
    fun aVarWithoutAValueOrWithQuotesInsideItsValueIsACard() {
        assertEquals(NoteeFieldCard(NoteeDirectiveProblem.NoField), readingOf("::var[no value]"))
        assertEquals(NoteeFieldCard(NoteeDirectiveProblem.NoField), readingOf("::var{open}"))
        assertEquals(NoteeFieldCard(NoteeDirectiveProblem.QuotesInsideValue, listOf("nom")), readingOf("::var[Nom]{nom=\"Jean\"Paul}"))
    }

    // ---- WHAT A FIELD WRITES ----

    @Test
    fun aNumberKeepsTheDecimalSeparatorOfItsValue() {
        assertEquals("::var[B]{budget=95}", written("::var[B]{budget=80}", "95"))
        assertEquals("::var[B]{budget=13,5}", written("::var[B]{budget=12,50}", "13.5"))
        assertEquals("::var[B]{budget=13.5}", written("::var[B]{budget=12.50}", "13,5"))
        assertEquals("::var[B]{budget=12.5}", written("::var[B]{budget=80}", "12,5"))
    }

    @Test
    fun aFieldWritesNothingItsTypeCannotTake() {
        listOf("", "abc", "1 200", "12,", "06000", "1.2.3").forEach { assertNull(written("::var[B]{budget=80}", it), it) }
        listOf("4,5", "", "x").forEach { assertNull(written("::var-edit-int[N]{n=4}", it), it) }
        assertNull(written("::var[F]{fait=True}", "oui"))
    }

    @Test
    fun aWholeNumberAndAYesOrNoAreWrittenAsTheirTypeWritesThem() {
        assertEquals("::var-int[N]{n=5}", written("::var-int[N]{n=4}", "5"))
        assertEquals("::var[F]{fait=false}", written("::var[F]{fait=True}", "FALSE"))
    }

    @Test
    fun aComputedOrReadOnlyValueIsNeverWritten() {
        assertNull(written("::var[R]{r=\${a}}", "5"))
        assertNull(written("::var-ro[A]{a=1}", "2"))
        assertNull(written("::var-hide[A]{a=1}", "2"))
    }

    @Test
    fun aValueWithoutQuotesKeepsNoneWhenItReadsBackTheSame() {
        assertEquals("::var[Age]{age=43}", written("::var[Age]{age=42}", "43"))
        assertEquals("::var[Nom]{nom=Marie}", written("::var[Nom]{nom=Paul}", "Marie"))
        assertEquals("::var[Nom]{nom=06000}", written("::var[Nom]{nom=Paul}", "06000"))
        assertEquals("::var-str[T]{t=80}", written("::var-str[T]{t=x}", "80"))
        assertEquals("::var[Nom]{nom=Paul}", written("::var[Nom]{nom=}", "Paul"))
        assertEquals("::var[Nom]{nom=Paul prenom=Jean}", written("::var[Nom]{nom= prenom=Jean}", "Paul"))
        assertEquals("::var[Nom]{nom=}", written("::var[Nom]{nom=Paul}", ""))
    }

    // Or the field would become a number, a yes/no, two attributes, or lose its value
    @Test
    fun aValueWithoutQuotesGetsThemWhenItWouldNotReadBackTheSame() {
        assertEquals("::var[Nom]{nom=\"80\"}", written("::var[Nom]{nom=Paul}", "80"))
        assertEquals("::var[Code postal]{cp=\"63000\"}", written("::var[Code postal]{cp=06000}", "63000"))
        assertEquals("::var[Nom]{nom=\"true\"}", written("::var[Nom]{nom=Paul}", "true"))
        assertEquals("::var[Nom]{nom=\"Jean Paul\"}", written("::var[Nom]{nom=Paul}", "Jean Paul"))
        assertEquals("::var[Nom]{nom = \"prenom=Jean\"}", written("::var[Nom]{nom = Paul}", "prenom=Jean"))
        assertEquals("::var[Nom]{nom=\"\" x}", written("::var[Nom]{nom=Paul x}", ""))
        assertEquals("::var[Dossier]{d=\"D:\\\\\"}", written("::var[Dossier]{d=x}", "D:\\"))
    }

    @Test
    fun aValueInQuotesKeepsItsQuotes() {
        assertEquals("::var[Nom]{nom=“Marie”}", written("::var[Nom]{nom=“Jean Paul”}", "Marie"))
        assertEquals("::var[Nom]{nom=”Marie“}", written("::var[Nom]{nom=”Jean“}", "Marie"))
        assertEquals("::var[Code]{c=\"81\"}", written("::var[Code]{c=\"80\"}", "81"))
        assertEquals("::var[Nom]{nom=\"\"}", written("::var[Nom]{nom=\"Jean\"}", ""))
    }

    @Test
    fun onlyABackslashAndTheQuotesThatWouldCloseTheValueAreEscaped() {
        val value = "a\\b\"c“d”e«f»g"
        assertEquals("::var[A]{a=\"a\\\\b\\\"c\\“d\\”e«f»g\"}", written("::var[A]{a=\"x\"}", value))
        assertEquals("::var[A]{a=«a\\\\b\"c“d”e«f\\»g»}", written("::var[A]{a=«x»}", value))
        assertEquals("::var[Nom]{nom=«a\\»}b»}", written("::var[Nom]{nom=«Jean»}", "a»}b"))
    }

    // The spaces just inside « » are left out when it is read
    @Test
    fun aValueWithSpacesAtItsEndsIsWrittenInQuotesThatKeepThem() {
        assertEquals("::var[A]{a=\" a \"}", written("::var[A]{a=«x»}", " a "))
    }

    @Test
    fun aLineBreakIsWrittenAsASpace() {
        assertEquals("::var[A]{a=\"12 rue X 63000 Clermont\"}", written("::var[A]{a=\"x\"}", "12 rue X\n63000 Clermont"))
        assertEquals("::var[A]{a=\"a b c\"}", written("::var[A]{a=\"x\"}", "a\r\nb\rc"))
    }

    @Test
    fun writingKeepsTheRestOfTheLine() {
        assertEquals(
            "::Var-INT[My *label*] { my_name = 7 other=\"8\" #x }",
            written("::Var-INT[My *label*] { my_name = 6 other=\"8\" #x }", "7")
        )
    }

    // A percent escape of before Notee 1 is three characters, as any other
    @Test
    fun nothingIsDecoded() {
        assertEquals("a%22b%7D", fieldOf("::var[Nom]{nom=\"a%22b%7D\"}").value.text)
        assertEquals("::var[Nom]{nom=%22}", written("::var[Nom]{nom=Paul}", "%22"))
    }
}
