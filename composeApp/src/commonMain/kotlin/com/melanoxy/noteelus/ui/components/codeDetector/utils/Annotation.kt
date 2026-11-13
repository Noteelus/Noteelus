package com.melanoxy.noteelus.ui.components.codeDetector.utils

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import com.melanoxy.noteelus.ui.components.codeDetector.model.CodeLang
import com.melanoxy.noteelus.ui.components.codeDetector.parser.ParseResult
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.PrettifyParser
import com.melanoxy.noteelus.ui.components.codeDetector.theme.CodeTheme
import com.melanoxy.noteelus.ui.components.items.searchBar.SearchOption
import com.melanoxy.noteelus.ui.components.items.searchBar.SearchOptionType

fun List<ParseResult>.toAnnotatedString(theme: CodeTheme, source: String): AnnotatedString =
    AnnotatedString(text = source, spanStyles = map {
        AnnotatedString.Range(theme toSpanStyle it, it.offset, it.offset + it.length)
    })

fun parseCodeAsAnnotatedString(
    parser: PrettifyParser, theme: CodeTheme, lang: String, code: String
): AnnotatedString = parser.parse(lang, code).toAnnotatedString(theme, code)

fun parseCodeAsAnnotatedString(
    parser: PrettifyParser,
    theme: CodeTheme,
    lang: CodeLang,
    code: String,
    onCodeParsed: (List<ParseResult>) -> Unit = {}
): AnnotatedString = lang.langProvider?.let {
    parser.parse(it, code).also(onCodeParsed).toAnnotatedString(theme, code)
} ?: parseCodeAsAnnotatedString(
    parser = parser,
    theme = theme,
    lang = lang.value.first(),
    code = code,
)


// Visual hint for search in editor

data class SearchHighlightResult(
    val annotatedString: AnnotatedString,
    val matchPositions: List<TextRange>
)

fun highlightSearchText(
    baseAnnotatedString: AnnotatedString,
    searchOptions: List<SearchOption>,
    searchText: String,
    theme: CodeTheme,
    selectedMatchIndex: Int = 0,
    isHidden: (start: Int, end: Int) -> Boolean = { _, _ -> false },
): SearchHighlightResult {

    if (searchText.isBlank()) return SearchHighlightResult(
        baseAnnotatedString, matchPositions = emptyList()
    )

    val text = baseAnnotatedString.text
    val highlightSpans = mutableListOf<AnnotatedString.Range<SpanStyle>>()
    val matchPositions = mutableListOf<TextRange>()

    // Extract search options
    val ignoreCase =
        searchOptions.find { it.optionType == SearchOptionType.IGNORE_CASE }?.isChecked ?: true
    val contains =
        searchOptions.find { it.optionType == SearchOptionType.CONTAINS }?.isChecked ?: true
    val startWith =
        searchOptions.find { it.optionType == SearchOptionType.START_WITH }?.isChecked ?: false
    val fullWord =
        searchOptions.find { it.optionType == SearchOptionType.FULL_WORD }?.isChecked ?: false

    var startIndex = 0
    var currentMatch = 0

    while (true) {
        val nextMatch = findNextMatch(
            text = text,
            searchText = searchText,
            startIndex = startIndex,
            ignoreCase = ignoreCase,
            contains = contains,
            startWith = startWith,
            fullWord = fullWord
        ) ?: break

        val (matchStart, matchEnd) = nextMatch

        // If START_WITH is enabled and we're not at the start of a word, skip this match
        if (startWith && matchStart > 0 && !text[matchStart - 1].isWhitespace()) {
            startIndex = matchEnd
            continue
        }
        // A match in what the editor does not show, as a folded identifier, is none
        if (isHidden(matchStart, matchEnd)) {
            startIndex = matchStart + 1
            continue
        }

        val range = TextRange(matchStart, matchEnd)
        matchPositions.add(range)

        // Apply different style for selected match
        val style = if (currentMatch == selectedMatchIndex) {
            theme.createSelectedHighlightStyle()
        } else {
            theme.createSearchHighlightStyle()
        }

        highlightSpans.add(
            AnnotatedString.Range(
                style, matchStart, matchEnd
            )
        )

        startIndex = matchEnd
        currentMatch++
    }

    // append keeps the annotations of the base, such as a fenced block's band
    return SearchHighlightResult(
        annotatedString = buildAnnotatedString {
            append(baseAnnotatedString)
            highlightSpans.forEach { addStyle(it.item, it.start, it.end) }
        }, matchPositions = matchPositions
    )
}

private fun findNextMatch(
    text: String,
    searchText: String,
    startIndex: Int,
    ignoreCase: Boolean,
    contains: Boolean,
    startWith: Boolean,
    fullWord: Boolean
): Pair<Int, Int>? {

    var currentIndex = startIndex

    while (currentIndex < text.length) {

        val remainingText = text.substring(currentIndex)

        val searchResult = if (ignoreCase) {
            remainingText.indexOf(searchText, ignoreCase = true)
        } else {
            remainingText.indexOf(searchText)
        }

        if (searchResult == -1) {
            return null
        }

        val matchStart = currentIndex + searchResult
        val matchEnd = matchStart + searchText.length

        // Check if the match meets our criteria
        val isValidMatch = when {
            fullWord -> {
                val beforeChar = if (matchStart > 0) text[matchStart - 1] else ' '
                val afterChar = if (matchEnd < text.length) text[matchEnd] else ' '
                !beforeChar.isLetterOrDigit() && !afterChar.isLetterOrDigit()
            }

            startWith -> {
                matchStart == 0 || text[matchStart - 1].isWhitespace()
            }

            contains -> true
            else -> false
        }

        if (isValidMatch) {
            return Pair(matchStart, matchEnd)
        }

        currentIndex = matchStart + 1
    }

    return null
}

