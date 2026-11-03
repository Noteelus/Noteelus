package com.melanoxy.noteelus.ui.components.codeDetector.prettify

import com.melanoxy.noteelus.ui.components.codeDetector.model.CodeLang
import com.melanoxy.noteelus.ui.components.codeDetector.parser.ParseResult
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.Prettify
import kotlin.test.Test
import kotlin.test.assertEquals

private const val GRIN = "😀"

// Text that is not in the first Unicode plane takes two UTF-16 units, the regex engine sees it as
// one code point and every other offset of the app counts in units. The rendered pane no longer
// goes through prettify: its checks are in NoteeBlockParserTest
class PrettifyParserTest {

    private val parser = PrettifyParser()

    private fun List<ParseResult>.textOf(text: String) =
        map { text.substring(it.offset, it.offset + it.length) to it.styleKeysString }

    @Test
    fun theColoringLanguageFindsItsTokensAfterAnEmoji() {
        val text = "$GRIN \"a string\""

        val strings = parser.parse(CodeLang.Notee.langProvider!!, text).textOf(text)
            .filter { it.second == Prettify.PR_STRING }

        assertEquals(listOf("\"a string\"" to Prettify.PR_STRING), strings)
    }

    @Test
    fun anotherLanguageFindsItsKeywordAfterAnEmoji() {
        val text = "$GRIN\nint x = 1;"

        val keywords = parser.parse("java", text).textOf(text).filter { it.second == Prettify.PR_KEYWORD }

        assertEquals(listOf("int" to Prettify.PR_KEYWORD), keywords)
    }
}
