package com.melanoxy.noteelus.core.notee.code.utils

import com.melanoxy.noteelus.core.notee.code.prettify.parser.StylePattern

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
