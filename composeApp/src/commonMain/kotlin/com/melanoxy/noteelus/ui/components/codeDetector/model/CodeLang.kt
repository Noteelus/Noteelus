package com.melanoxy.noteelus.ui.components.codeDetector.model

import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.Prettify
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.lang.LangNotee

enum class CodeLang(val langProvider: Prettify.LangProvider?, val value: List<String>) {
    Notee({ LangNotee() }, LangNotee.fileExtensions),
}