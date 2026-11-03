package com.melanoxy.noteelus.ui.components.codeDetector.prettify

import com.melanoxy.noteelus.ui.components.codeDetector.parser.ParseResult
import com.melanoxy.noteelus.ui.components.codeDetector.parser.Parser
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.Job
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.Prettify

class PrettifyParser(
) : Parser {

    private val prettify: Prettify = Prettify()

    override fun parse(fileExtension: String, content: String): List<ParseResult> =
        parse(prettify.getLexerForExtension(fileExtension), content)

    override fun parse(provider: Prettify.LangProvider, content: String): List<ParseResult> =
        parse(prettify.getLexerForLanguageProvider(provider), content)

    fun knowsLanguage(fileExtension: String): Boolean = prettify.hasLexerForExtension(fileExtension)

    private fun parse(lexer: Prettify.CreateSimpleLexer, content: String): List<ParseResult> {
        val job = Job(0, content)
        lexer.decorate(job)
        val decorations = job.decorations
        val returnList = ArrayList<ParseResult>()

        // apply style according to the style list
        var i = 0
        val iEnd = decorations.size
        while (i < iEnd) {
            val endPos = if (i + 2 < iEnd) decorations[i + 2] as Int else content.length
            val startPos = decorations[i] as Int
            returnList.add(
                ParseResult(startPos, endPos - startPos, listOf((decorations[i + 1] as String)))
            )
            i += 2
        }

        return returnList
    }
}