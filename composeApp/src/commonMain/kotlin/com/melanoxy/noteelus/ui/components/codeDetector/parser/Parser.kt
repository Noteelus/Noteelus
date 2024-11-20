package com.melanoxy.noteelus.ui.components.codeDetector.parser
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.Prettify


interface Parser {
    fun parse(fileExtension: String, content: String): List<ParseResult>
    fun parse(provider: Prettify.LangProvider, content: String): List<ParseResult>
}