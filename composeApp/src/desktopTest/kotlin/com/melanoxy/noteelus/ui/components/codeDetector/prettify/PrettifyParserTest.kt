package com.melanoxy.noteelus.ui.components.codeDetector.prettify

import com.melanoxy.noteelus.ui.components.codeDetector.model.CodeLang
import com.melanoxy.noteelus.ui.components.codeDetector.parser.ParseResult
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.Prettify
import kotlin.test.Test
import kotlin.test.assertEquals

private const val GRIN = "😀"
private const val FLAG = "🇫🇷"
private const val THUMB_WITH_SKIN_TONE = "👍🏽"
private const val FAMILY = "👨‍👩‍👧"
private const val OLD_CHINESE = "𠮷"
private const val TAG = "@var-edit-str{\"Age\";age=\"42\"}"

// Text that is not in the first Unicode plane takes two UTF-16 units, the regex engine sees it as
// one code point and every other offset of the app counts in units
class PrettifyParserTest {

    private val parser = PrettifyParser()

    private fun logicTokens(text: String) = parser.parse(CodeLang.LogicNotee.langProvider!!, text)

    private fun List<ParseResult>.textOf(text: String) =
        map { text.substring(it.offset, it.offset + it.length) to it.styleKeysString }

    private fun assertTagIsFound(text: String, tag: String = TAG) {
        val found = logicTokens(text).textOf(text).filter { it.second == Prettify.NR_LOGIC_KEY_TAG }
        assertEquals(listOf(tag to Prettify.NR_LOGIC_KEY_TAG), found)
    }

    @Test
    fun aTagIsFoundAfterAnEmoji() {
        assertTagIsFound("$GRIN\n$TAG")
        assertTagIsFound("hello $GRIN\n\n$TAG\nend")
        assertTagIsFound("$GRIN$GRIN$GRIN $TAG")
    }

    @Test
    fun aTagIsFoundAfterEveryKindOfLongCharacter() {
        listOf(FLAG, THUMB_WITH_SKIN_TONE, FAMILY, OLD_CHINESE).forEach { character ->
            assertTagIsFound("$character\n$TAG")
        }
    }

    @Test
    fun aTagIsFoundBeforeAnEmoji() {
        assertTagIsFound("$TAG $GRIN")
        assertTagIsFound("$TAG$GRIN\nend")
    }

    @Test
    fun aTagIsWholeWithAnEmojiInside() {
        val tag = "@var-edit-str{\"Age $GRIN\";age=\"4${GRIN}2\"}"
        assertTagIsFound(tag, tag)
        assertTagIsFound("$GRIN\n$tag\n$GRIN", tag)
    }

    @Test
    fun aTitleIsFoundAfterAnEmoji() {
        val text = "$GRIN\n# Title\nend"

        val titles = logicTokens(text).textOf(text).filter { it.second == Prettify.NR_LOGIC_KEY_TITLE }

        assertEquals(listOf("# Title" to Prettify.NR_LOGIC_KEY_TITLE), titles)
    }

    @Test
    fun aTagIsFoundAfterHalfAnEmoji() {
        assertTagIsFound("lone high \uD83D $GRIN\n$TAG")
        assertTagIsFound("lone low \uDE00 $GRIN\n$TAG")
    }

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

    // Written down from the code before the fix: without a long character nothing may move
    @Test
    fun plainTextGivesTheSameTokensAsBefore() {
        val text = "# Title\n$TAG\n| quote\nplain /a/path 12\n--- end\n"

        assertEquals(
            listOf(
                "# Title" to Prettify.NR_LOGIC_KEY_TITLE,
                "\n" to Prettify.PR_PLAIN,
                TAG to Prettify.NR_LOGIC_KEY_TAG,
                "\n" to Prettify.PR_PLAIN,
                "| quote" to Prettify.NR_LOGIC_KEY_QUOTE,
                "\nplain " to Prettify.PR_PLAIN,
                "/a/path" to Prettify.NR_LOGIC_KEY_PATH_LINK,
                " 12\n" to Prettify.PR_PLAIN,
                "--- end" to Prettify.NR_LOGIC_DIVIDER,
                "\n" to Prettify.PR_PLAIN,
            ),
            logicTokens(text).textOf(text)
        )
    }
}
