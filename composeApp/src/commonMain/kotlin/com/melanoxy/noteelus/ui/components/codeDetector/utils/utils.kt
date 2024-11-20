package com.melanoxy.noteelus.ui.components.codeDetector.utils

import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.StylePattern

internal fun MutableList<StylePattern>.new(
    tokenStyle: String,
    regExp: Regex,
    shortcutChars: String? = null,
) = add(
    StylePattern(
        tokenStyle = tokenStyle,
        regExp = regExp,
        shortcutChars = shortcutChars
    )
)
