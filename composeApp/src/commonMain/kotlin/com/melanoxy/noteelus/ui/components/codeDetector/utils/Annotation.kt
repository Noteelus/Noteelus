package com.melanoxy.noteelus.ui.components.codeDetector.utils

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.ui.components.codeDetector.model.CodeLang
import com.melanoxy.noteelus.ui.components.codeDetector.parser.ParseResult
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.PrettifyParser
import com.melanoxy.noteelus.ui.components.codeDetector.theme.CodeTheme

fun List<ParseResult>.toAnnotatedString(theme: CodeTheme, source: String): AnnotatedString = AnnotatedString(
    text = source,
    spanStyles = map {
        AnnotatedString.Range(theme toSpanStyle it, it.offset, it.offset + it.length)
    }
)

fun parseCodeAsAnnotatedString(
    parser: PrettifyParser,
    theme: CodeTheme,
    lang: String,
    code: String
): AnnotatedString = parser.parse(lang, code).toAnnotatedString(theme, code)

fun parseCodeAsAnnotatedString(
    parser: PrettifyParser,
    theme: CodeTheme,
    lang: CodeLang,
    code: String
): AnnotatedString = lang.langProvider?.let {
    parser.parse(it, code).toAnnotatedString(theme, code)
} ?: parseCodeAsAnnotatedString(
    parser = parser,
    theme = theme,
    lang = lang.value.first(),
    code = code,
)

data class SearchHighlightResult(
    val annotatedString: AnnotatedString,
    val matchCount: Int,
    val matchPositions: List<TextRange>  // Store positions for future reference
)

fun highlightSearchText(
    baseAnnotatedString: AnnotatedString,
    searchText: String,
    theme: CodeTheme,
    selectedMatchIndex: Int = 0
): SearchHighlightResult {
    if (searchText.isBlank()) return SearchHighlightResult(
        baseAnnotatedString,
        matchCount = 0,
        matchPositions = emptyList()
    )

    val text = baseAnnotatedString.text
    val highlightSpans = mutableListOf<AnnotatedString.Range<SpanStyle>>()
    val matchPositions = mutableListOf<TextRange>()

    var startIndex = 0
    var currentMatch = 0

    while (true) {
        startIndex = text.indexOf(searchText, startIndex, ignoreCase = true)
        if (startIndex == -1) break

        val endIndex = startIndex + searchText.length
        val range = TextRange(startIndex, endIndex)
        matchPositions.add(range)

        // Apply different style for selected match
        val style = if (currentMatch == selectedMatchIndex) {
            theme.createSelectedHighlightStyle()
        } else {
            theme.createSearchHighlightStyle()
        }

        highlightSpans.add(
            AnnotatedString.Range(
                style,
                startIndex,
                endIndex
            )
        )

        startIndex = endIndex
        currentMatch++
    }

    return SearchHighlightResult(
        annotatedString = AnnotatedString(
            text = baseAnnotatedString.text,
            spanStyles = baseAnnotatedString.spanStyles + highlightSpans
        ),
        matchCount = currentMatch,
        matchPositions = matchPositions
    )
}

/*fun highlightSearchText(
    baseAnnotatedString: AnnotatedString,
    searchText: String,
    theme: CodeTheme  // Add theme parameter
): AnnotatedString {

    if (searchText.isBlank()) return baseAnnotatedString

    val text = baseAnnotatedString.text
    val highlightSpans = mutableListOf<AnnotatedString.Range<SpanStyle>>()

    var startIndex = 0
    while (true) {
        startIndex = text.indexOf(searchText, startIndex, ignoreCase = true)
        if (startIndex == -1) break

        val endIndex = startIndex + searchText.length
        highlightSpans.add(
            AnnotatedString.Range(
                theme.createSearchHighlightStyle(),  // Now we can access the style through theme
                startIndex,
                endIndex
            )
        )
        startIndex = endIndex
    }

    return AnnotatedString(
        text = baseAnnotatedString.text,
        spanStyles = baseAnnotatedString.spanStyles + highlightSpans
    )
}*/

