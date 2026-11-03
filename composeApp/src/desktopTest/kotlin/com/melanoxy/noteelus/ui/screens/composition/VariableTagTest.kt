package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.ui.components.codeDetector.model.CodeLang
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.PrettifyParser
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.Prettify
import com.melanoxy.noteelus.ui.screens.editor.NASTY_VARIABLE_VALUES
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

private const val TAG = "@var-edit-str{\"Age\";age=\"42\"}"

class VariableTagTest {

    private val parser = PrettifyParser()

    private fun tagsIn(text: String): List<String> {
        return parser.parse(CodeLang.LogicNotee.langProvider!!, text)
            .filter { it.styleKeysString == Prettify.NR_LOGIC_KEY_TAG }
            .map { text.substring(it.offset, it.offset + it.length) }
    }

    private fun assertRoundTrips(value: String) {
        val tag = TAG.updateVariableValue(value)

        assertEquals(Triple("age", "Age", value), getVariableTagParameters(tag), "In $tag")
        assertEquals(listOf(tag), tagsIn("before\n$tag\nafter"), "A value must not end its tag")
        assertEquals(tag, tag.updateVariableValue(value), "Writing must be stable")
    }

    @Test
    fun nastyValuesRoundTrip() {
        NASTY_VARIABLE_VALUES.forEach(::assertRoundTrips)
    }

    @Test
    fun anyMixOfTheSpecialCharactersRoundTrips() {
        val pieces = listOf("\"", ";", "}", "{", "%", "22", "25", "7D", "=", "\\", " ", "\n", "a", "😀")
        val random = Random(1)

        repeat(5_000) {
            assertRoundTrips(List(random.nextInt(8)) { pieces.random(random) }.joinToString(""))
        }
    }

    @Test
    fun onlyWhatWouldEndTheValueIsEscaped() {
        assertEquals(
            "@var-edit-str{\"Age\";age=\"a;b%7D%22c%25\"}",
            TAG.updateVariableValue("a;b}\"c%")
        )
    }

    @Test
    fun writingKeepsTheRestOfTheTag() {
        assertEquals(
            "@var-ro-int{ \"My label\" ; my name = \"7\";other=\"8\" }",
            "@var-ro-int{ \"My label\" ; my name = \"6\";other=\"8\" }".updateVariableValue("7")
        )
    }

    @Test
    fun aLabelWithASemicolonIsNotTakenForTheVariable() {
        assertEquals(
            Triple("age", "a;b=c", "42"),
            getVariableTagParameters("@var-edit-str{\"a;b=c\";age=\"42\"}")
        )
    }

    @Test
    fun aValueWithoutQuotesGetsThemWhenWritten() {
        assertEquals(
            "@var-edit-str{Age;age=\"43\"}",
            "@var-edit-str{Age;age=42}".updateVariableValue("43")
        )
    }

    @Test
    fun aTagWithoutAVariableIsLeftAlone() {
        val tag = "@var-edit-str{\"no value\"}"

        assertEquals(tag, tag.updateVariableValue("43"))
        assertEquals(Triple("", "", ""), getVariableTagParameters(tag))
    }

    @Test
    fun aRawSemicolonInAnOlderValueIsReadWhole() {
        assertEquals(
            Triple("age", "Age", "a;b"),
            getVariableTagParameters("@var-edit-str{\"Age\";age=\"a;b\"}")
        )
    }
}
