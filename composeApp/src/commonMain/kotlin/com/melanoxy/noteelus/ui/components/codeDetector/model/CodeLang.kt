package com.melanoxy.noteelus.ui.components.codeDetector.model

import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.Prettify
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.lang.LangCosmeticNotee

enum class CodeLang(val langProvider: Prettify.LangProvider?, val value: List<String>) {
    Notee({ LangCosmeticNotee() }, LangCosmeticNotee.fileExtensions),
}