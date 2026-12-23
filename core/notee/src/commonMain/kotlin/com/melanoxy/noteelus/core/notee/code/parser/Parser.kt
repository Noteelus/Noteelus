package com.melanoxy.noteelus.core.notee.code.parser
import com.melanoxy.noteelus.core.notee.code.prettify.parser.Prettify


interface Parser {
    fun parse(fileExtension: String, content: String): List<ParseResult>
    fun parse(provider: Prettify.LangProvider, content: String): List<ParseResult>
}