package com.melanoxy.noteelus.core.notee.code.model

import com.melanoxy.noteelus.core.notee.code.prettify.parser.Prettify
import com.melanoxy.noteelus.core.notee.code.prettify.lang.LangCosmeticNotee

enum class CodeLang(val langProvider: Prettify.LangProvider?, val value: List<String>) {
    Notee({ LangCosmeticNotee() }, LangCosmeticNotee.fileExtensions),
}