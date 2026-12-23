package com.melanoxy.noteelus.ui.components.codeDetector.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import com.melanoxy.noteelus.ui.components.codeDetector.parser.ParseResult
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.parser.Prettify
import com.melanoxy.noteelus.core.designsystem.theme.CanaryYellowColor
import com.melanoxy.noteelus.core.designsystem.theme.DefaultTextSize
import com.melanoxy.noteelus.core.designsystem.theme.ElectricBlueColor
import com.melanoxy.noteelus.core.designsystem.theme.IslandWhiteColor

abstract class CodeTheme(val colors: SyntaxColors) {

    private val colorMap = hashMapOf(
        Prettify.PR_TYPE to colors.type,
        Prettify.PR_KEYWORD to colors.keyword,
        Prettify.PR_LITERAL to colors.literal,
        Prettify.PR_COMMENT to colors.comment,
        Prettify.PR_STRING to colors.string,
        Prettify.PR_PUNCTUATION to colors.punctuation,
        Prettify.PR_PLAIN to colors.plain,
        Prettify.PR_TAG to colors.tag,
        Prettify.PR_DECLARATION to colors.declaration,
        Prettify.PR_SOURCE to colors.source,
        Prettify.PR_ATTRIB_NAME to colors.attrName,
        Prettify.PR_ATTRIB_VALUE to colors.attrValue,
        Prettify.PR_NOCODE to colors.nocode,
        //todo color for highlight or colorText in composeView
    )

    open fun createSearchHighlightStyle(): SpanStyle = SpanStyle( // todo theme ready
        color = Color(0xFF505050),
        background = CanaryYellowColor
    )

    fun createSelectedHighlightStyle(): SpanStyle = SpanStyle(
        color = IslandWhiteColor,
        fontSize = DefaultTextSize,
        background = ElectricBlueColor,
        shadow = androidx.compose.ui.graphics.Shadow(
            color = Color.Black,
            offset = androidx.compose.ui.geometry.Offset(2f, 1f),
            blurRadius = 0f
        )
    )

    open infix fun toSpanStyle(result: ParseResult): SpanStyle {
        return SpanStyle(color = colorMap[result.styleKeysString] ?: kotlin.run {
            Throwable("Missing color value for style key : ${result.styleKeysString}").printStackTrace()
            colors.nocode
        })
    }
}

enum class CodeThemeType {
    Default {
        override fun getTheme(): CodeTheme = DefaultTheme()
    },
    Monokai {
        override fun getTheme(): CodeTheme = MonokaiTheme()
    },
    NoteeLight {
        override fun getTheme(): CodeTheme = NoteeLightTheme()
    },
    NoteeDark {
        override fun getTheme(): CodeTheme = NoteeDarkTheme()
    };

    internal abstract fun getTheme() : CodeTheme
    private var _theme : CodeTheme? = null
    val theme : CodeTheme
        get() {
            if(_theme == null) _theme = getTheme()
            return _theme!!
        }
}