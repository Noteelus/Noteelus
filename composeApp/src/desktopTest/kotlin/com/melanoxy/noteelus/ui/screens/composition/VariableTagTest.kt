package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.notee.NoteeBlock
import com.melanoxy.noteelus.notee.noteeTagEnd
import com.melanoxy.noteelus.notee.parseNoteeBlocks
import com.melanoxy.noteelus.ui.screens.editor.NASTY_VARIABLE_VALUES
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

private const val TAG = "@var-edit-str{\"Age\";age=\"42\"}"

class VariableTagTest {

    // The tags the rendered pane finds in the text
    private fun tagsIn(text: String): List<String> {
        return parseNoteeBlocks(text)
            .filterIsInstance<NoteeBlock.Tag>()
            .map { text.substring(it.start, it.end) }
    }

    private fun assertRoundTrips(value: String) {
        val tag = TAG.updateVariableValue(value)

        assertEquals(Triple("age", "Age", value), getVariableTagParameters(tag), "In $tag")
        assertEquals(listOf(tag), tagsIn("before\n$tag\nafter"), "A value must not end its tag")
        assertEquals(tag.length, noteeTagEnd(tag, 0), "A field finds the end of its tag again")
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
