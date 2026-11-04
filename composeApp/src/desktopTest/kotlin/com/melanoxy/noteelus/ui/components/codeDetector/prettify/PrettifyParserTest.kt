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

    // A + starts no item of a list in Notee 1: « + de 50 personnes » is a sentence, and the editor
    // colours its + as the text around it. The marks of a list and of a style stay coloured
    @Test
    fun theColoringLanguageLeavesAPlusAsText() {
        val text = "+ de 50 personnes\n- [ ] *pain*"

        val marks = parser.parse(CodeLang.Notee.langProvider!!, text).textOf(text)
            .filter { it.second == Prettify.PR_TAG }.map { it.first }

        assertEquals(listOf("*", "*"), marks)
    }

    // A < means nothing in Notee 1, and <red::…> was the colour of before it: the editor colours them
    // as the text around them
    @Test
    fun theColoringLanguageLeavesAngleBracketsAsText() {
        val text = "à finir <red::avant midi> vite, et Map<K::V>"

        val styled = parser.parse(CodeLang.Notee.langProvider!!, text).textOf(text)
            .filter { it.second == Prettify.PR_PUNCTUATION }

        assertEquals(emptyList(), styled)
    }

    // The head of a directive is coloured as the @ of a tag was before Notee 1: its colons, its name
    // and the bracket after it. A : that opens no directive stays as the text around it
    @Test
    fun theColoringLanguageColoursTheHeadOfADirective() {
        val text = "::var[B]{b=1}\n::var-hide{r=1}\n:::details[T]\n# a :red[b]\nà :red[midi], 10:30, :smile:, https://x.org\n:::"

        val heads = parser.parse(CodeLang.Notee.langProvider!!, text).textOf(text)
            .filter { it.second == Prettify.PR_TYPE }.map { it.first }

        assertEquals(listOf("::var[", "::var-hide{", ":::details[", ":red["), heads)
    }

    @Test
    fun anotherLanguageFindsItsKeywordAfterAnEmoji() {
        val text = "$GRIN\nint x = 1;"

        val keywords = parser.parse("java", text).textOf(text).filter { it.second == Prettify.PR_KEYWORD }

        assertEquals(listOf("int" to Prettify.PR_KEYWORD), keywords)
    }

    // A string, a block comment or a regex literal is read without going deeper on the stack for each
    // of its characters: a thread of iOS has 512 KB, and there a stack overflow cannot be caught.
    // A small stack here makes the answer the same whatever the JIT has compiled yet
    @Test
    fun aLongStringCommentOrRegexIsReadOnASmallStack() {
        val long = "a".repeat(100_000)
        // A string that never closes, with each quote: over lines in Kotlin, sh and Python, on one
        // line in JSON
        val strings = listOf("default-code", "sh", "py", "json").flatMap { language ->
            listOf("\"", "'", "`", "'''", "\"\"\"").map { quote -> language to "x = $quote$long" }
        }
        val failures = (strings + listOf(
            "default-code" to "\"${"\\n".repeat(50_000)}\"", // a string of escapes
            "json" to "{\"image\": \"$long\"}", // a string that closes
            "default-code" to "x = /$long/", // a regex literal
            "default-code" to "x = /[$long]/", // a regex literal with a set
            "perl" to "x = /${"a\n".repeat(50_000)}/", // a regex literal over several lines
            "coffee" to "###$long", // a block comment
            "cs" to "@\"$long\"", // a verbatim string
        )).mapNotNull { (language, code) ->
            failureOnASmallStack { parser.parse(language, code) }?.let { "$language '${code.take(12)}': $it" }
        }

        assertEquals(emptyList(), failures)
    }

    // A number with _ between its digits, and the path of an #include, are read the same way on a
    // stack of any size: the review found that they overflowed one. The JVM reads the ../ of a path
    // without going deeper even with a greedy loop, so only Kotlin/Native would fail on those
    @Test
    fun aLongNumberOrIncludePathIsReadOnASmallStack() {
        val number = "1" + "_1".repeat(100_000)
        val paths = listOf("<" + "a/".repeat(100_000) + "b.h>", "<" + "ab/".repeat(100_000) + "cd.h>", "<" + "../".repeat(100_000) + "a.h>")
        val failures = (listOf("default-code" to "val x = $number") + listOf("default-code", "c").flatMap { language ->
            paths.map { path -> language to "#include $path" }
        }).mapNotNull { (language, code) ->
            var tokens: List<Pair<String, String>> = emptyList()
            failureOnASmallStack { tokens = parser.parse(language, code).textOf(code) }
                ?.let { "$language '${code.take(12)}': $it" }
                ?: tokens.takeIf { (number to Prettify.PR_LITERAL) !in it && paths.none { path -> (path to Prettify.PR_STRING) in it } }
                    ?.let { "$language '${code.take(12)}' is not one token" }
        }

        assertEquals(emptyList(), failures)
    }

    @Test
    fun aNumberIsOneToken() {
        listOf("1_000", "3_000_000L", "0x1F", "1.5e3", "12UL", "1_2_3.4e-5f").forEach { number ->
            assertEquals(listOf(number), literalsOf("val x = $number"), number)
        }
        // A _ that no digit follows ends the number
        assertEquals(listOf("1"), literalsOf("val x = 1__2"))
        assertEquals(listOf("1"), literalsOf("val x = 1_"))
    }

    // A one-letter file in a folder too: the rule of before gave back from the name of the last
    // folder, and found none in <a/b.h>
    @Test
    fun theFileOfAnIncludeIsOneString() {
        listOf(
            "<stdio.h>", "<vector>", "<sys/types.h>", "<a/b/cd.h>", "<../x/ab.h>", "<../../a.h>", "</usr/ab.hpp>",
            "<a-b/c-d/ef.h++>", "<a/b.h>",
        ).forEach { path ->
            val code = "#include $path"
            val strings = parser.parse("c", code).textOf(code).filter { it.second == Prettify.PR_STRING }.map { it.first }
            assertEquals(listOf(path), strings, path)
        }
    }

    private fun literalsOf(code: String) =
        parser.parse("default-code", code).textOf(code).filter { it.second == Prettify.PR_LITERAL }.map { it.first }

    private fun failureOnASmallStack(block: () -> Unit): Throwable? {
        var failure: Throwable? = null
        val thread = Thread(null, {
            try {
                block()
            } catch (t: Throwable) {
                failure = t
            }
        }, "small stack", 256L * 1024)
        thread.start()
        thread.join()
        return failure
    }
}
