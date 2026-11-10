package com.melanoxy.noteelus.notee.format

import androidx.compose.ui.text.TextRange

// The colours the toolbar offers for text coloring, written :red[text], :green[text], :blue[text].
enum class TextColor {
    Red,
    Green,
    Blue
}

// ---- Public functions for the inline mark buttons ----

// Toggles bold (**text**) around the selection or the word under the cursor.
fun TextAndSelection.toggleBold(): TextAndSelection =
    toggleInlineMark(this, MarkKind.Bold)

// Toggles italic (*text*) around the selection or the word under the cursor. Never _.
fun TextAndSelection.toggleItalic(): TextAndSelection =
    toggleInlineMark(this, MarkKind.Italic)

// Toggles strikethrough (~~text~~) around the selection or the word under the cursor.
fun TextAndSelection.toggleStrikethrough(): TextAndSelection =
    toggleInlineMark(this, MarkKind.Strikethrough)

// Toggles underline (:u[text]) around the selection or the word under the cursor.
fun TextAndSelection.toggleUnderline(): TextAndSelection =
    toggleInlineMark(this, MarkKind.Underline)

// Toggles highlight (:hl[text]) around the selection or the word under the cursor.
fun TextAndSelection.toggleHighlight(): TextAndSelection =
    toggleInlineMark(this, MarkKind.Highlight)

// Toggles text color (:red[text], etc.) around the selection or the word under the cursor.
fun TextAndSelection.toggleTextColor(color: TextColor): TextAndSelection =
    toggleInlineMark(this, MarkKind.Color(color))

// ---- Internal implementation ----

private sealed class MarkKind {
    data object Bold : MarkKind()
    data object Italic : MarkKind()
    data object Strikethrough : MarkKind()
    data object Underline : MarkKind()
    data object Highlight : MarkKind()
    data class Color(val color: TextColor) : MarkKind()
}

// A space in Notee: space, tab, no-break space, or narrow no-break space.
private fun Char.isNoteeSpace(): Boolean =
    this == ' ' || this == '\t' || this == '\u00A0' || this == '\u202F'

// Verifies that a directive opener (:name[) is preceded by line start or a non-word, non-escape character.
private fun isValidDirectiveOpener(text: String, colonOffset: Int): Boolean {
    if (colonOffset == 0) return true
    val before = text[colonOffset - 1]
    return !before.isLetterOrDigit() && before != ':' && before != '\\'
}

// Finds the maximal run of letter or digit characters around the cursor.
private fun findWordAt(text: String, cursor: Int): IntRange? {
    if (text.isEmpty()) return null
    if (cursor < text.length && text[cursor].isLetterOrDigit()) {
        var start = cursor
        while (start > 0 && text[start - 1].isLetterOrDigit()) start--
        var end = cursor
        while (end < text.length && text[end].isLetterOrDigit()) end++
        return start until end
    }
    if (cursor > 0 && text[cursor - 1].isLetterOrDigit()) {
        var start = cursor - 1
        while (start > 0 && text[start - 1].isLetterOrDigit()) start--
        var end = cursor
        while (end < text.length && text[end].isLetterOrDigit()) end++
        return start until end
    }
    return null
}

// Counts identical runs of 1 to 3 asterisks immediately hugging start..end on both sides.
// 2*3*4 style text is not treated as marks when preceded or followed by word characters.
private fun countStarsAround(text: String, start: Int, end: Int): Int {
    var left = 0
    while (start - 1 - left >= 0 && text[start - 1 - left] == '*') left++
    var right = 0
    while (end + right < text.length && text[end + right] == '*') right++
    if (left == right && left in 1..3) {
        val precededByWord = start - left > 0 && text[start - left - 1].isLetterOrDigit()
        val followedByWord = end + right < text.length && text[end + right].isLetterOrDigit()
        if (precededByWord || followedByWord) return 0
        return left
    }
    return 0
}

// Counts identical runs of 1 to 3 asterisks on both outer edges inside a selected text.
private fun countStarsInside(text: String): Int {
    var left = 0
    while (left < text.length && text[left] == '*') left++
    var right = 0
    while (right < text.length && text[text.length - 1 - right] == '*') right++
    if (left == right && left in 1..3 && text.length >= left * 2) {
        return left
    }
    return 0
}

// Expands a word's bounds to include any immediate inner marks (stars or tildes).
private fun findEnclosingRange(text: String, wordStart: Int, wordEnd: Int): Pair<Int, Int> {
    var start = wordStart
    var end = wordEnd
    val stars = countStarsAround(text, start, end)
    if (stars in 1..3) {
        start -= stars
        end += stars
    }
    if (start >= 2 && text.substring(start - 2, start) == "~~" &&
        end + 2 <= text.length && text.substring(end, end + 2) == "~~" &&
        text.getOrNull(start - 3) != '~' && text.getOrNull(end + 2) != '~'
    ) {
        start -= 2
        end += 2
    }
    return start to end
}

// Master dispatch function for toggling an inline mark.
private fun toggleInlineMark(target: TextAndSelection, kind: MarkKind): TextAndSelection {
    val text = target.text
    var selStart = minOf(target.selection.start, target.selection.end).coerceIn(0, text.length)
    var selEnd = maxOf(target.selection.start, target.selection.end).coerceIn(0, text.length)

    // Ensure surrogate pairs are never split
    if (selStart > 0 && selStart < text.length && text[selStart - 1].isHighSurrogate() && text[selStart].isLowSurrogate()) {
        selStart--
    }
    if (selEnd > 0 && selEnd < text.length && text[selEnd - 1].isHighSurrogate() && text[selEnd].isLowSurrogate()) {
        selEnd++
    }

    // Multiline selection check
    val selectedSlice = text.substring(selStart, selEnd)
    if ('\n' in selectedSlice || '\r' in selectedSlice) {
        return toggleMultiline(text, selStart, selEnd, kind)
    }

    // Collapsed cursor
    if (selStart == selEnd) {
        return toggleCollapsed(text, selStart, kind)
    }

    // A selected part that is only spaces behaves like the cursor at its start.
    if (selectedSlice.all { it.isNoteeSpace() }) {
        return toggleCollapsed(text, selStart, kind)
    }

    // Single-line selection with non-spaces:
    // 1. Trim spaces at both ends of the selected part
    var start = selStart
    var end = selEnd
    while (start < end && text[start].isNoteeSpace()) start++
    while (end > start && text[end - 1].isNoteeSpace()) end--

    // 2. Expand to word boundaries if adjacent to a letter or digit
    var lineStart = start
    while (lineStart > 0 && text[lineStart - 1] != '\n' && text[lineStart - 1] != '\r') lineStart--
    var lineEnd = end
    while (lineEnd < text.length && text[lineEnd] != '\n' && text[lineEnd] != '\r') lineEnd++

    if (start > lineStart && text[start - 1].isLetterOrDigit()) {
        while (start > lineStart && text[start - 1].isLetterOrDigit()) {
            start--
        }
    }
    if (end < lineEnd && text[end].isLetterOrDigit()) {
        while (end < lineEnd && text[end].isLetterOrDigit()) {
            end++
        }
    }

    // Ensure surrogate pairs are never split
    if (start > lineStart && start < lineEnd && text[start - 1].isHighSurrogate() && text[start].isLowSurrogate()) {
        start--
    }
    if (end > lineStart && end < lineEnd && text[end - 1].isHighSurrogate() && text[end].isLowSurrogate()) {
        end++
    }

    return toggleSingleLine(text, start, end, kind)
}

// Handles collapsed cursor: acts on word under cursor, removes empty mark, or inserts empty mark.
private fun toggleCollapsed(text: String, pos: Int, kind: MarkKind): TextAndSelection {
    // 1. Check if the cursor is sitting between the two halves of an empty mark.
    when (kind) {
        is MarkKind.Bold -> {
            var leftStars = 0
            while (pos - 1 - leftStars >= 0 && text[pos - 1 - leftStars] == '*') leftStars++
            var rightStars = 0
            while (pos + rightStars < text.length && text[pos + rightStars] == '*') rightStars++
            if (leftStars == rightStars && leftStars in 2..3) {
                // Removing bold from empty pair
                val newText = text.removeRange(pos, pos + 2).removeRange(pos - 2, pos)
                return TextAndSelection(newText, TextRange(pos - 2))
            }
        }
        is MarkKind.Italic -> {
            var leftStars = 0
            while (pos - 1 - leftStars >= 0 && text[pos - 1 - leftStars] == '*') leftStars++
            var rightStars = 0
            while (pos + rightStars < text.length && text[pos + rightStars] == '*') rightStars++
            if (leftStars == rightStars && (leftStars == 1 || leftStars == 3)) {
                // Removing italic from empty pair
                val newText = text.removeRange(pos, pos + 1).removeRange(pos - 1, pos)
                return TextAndSelection(newText, TextRange(pos - 1))
            } else if (leftStars == rightStars && leftStars == 2) {
                // Adding italic to empty bold pair gives ***|***
                val newText = text.substring(0, pos - 2) + "***" + "***" + text.substring(pos + 2)
                return TextAndSelection(newText, TextRange(pos + 1))
            }
        }
        is MarkKind.Strikethrough -> {
            if (pos >= 2 && pos + 2 <= text.length &&
                text.substring(pos - 2, pos) == "~~" && text.substring(pos, pos + 2) == "~~" &&
                text.getOrNull(pos - 3) != '~' && text.getOrNull(pos + 2) != '~'
            ) {
                val newText = text.removeRange(pos, pos + 2).removeRange(pos - 2, pos)
                return TextAndSelection(newText, TextRange(pos - 2))
            }
        }
        is MarkKind.Underline -> {
            if (pos >= 3 && pos < text.length && text.substring(pos - 3, pos) == ":u[" && text[pos] == ']' &&
                isValidDirectiveOpener(text, pos - 3)
            ) {
                val newText = text.removeRange(pos, pos + 1).removeRange(pos - 3, pos)
                return TextAndSelection(newText, TextRange(pos - 3))
            }
        }
        is MarkKind.Highlight -> {
            if (pos >= 4 && pos < text.length && text.substring(pos - 4, pos) == ":hl[" && text[pos] == ']' &&
                isValidDirectiveOpener(text, pos - 4)
            ) {
                val newText = text.removeRange(pos, pos + 1).removeRange(pos - 4, pos)
                return TextAndSelection(newText, TextRange(pos - 4))
            }
        }
        is MarkKind.Color -> {
            val targetColor = kind.color.name.lowercase()
            for (c in listOf("red", "green", "blue")) {
                val opener = ":$c["
                if (pos >= opener.length && pos < text.length &&
                    text.substring(pos - opener.length, pos) == opener && text[pos] == ']' &&
                    isValidDirectiveOpener(text, pos - opener.length)
                ) {
                    if (c == targetColor) {
                        // Same color removes it
                        val newText = text.removeRange(pos, pos + 1).removeRange(pos - opener.length, pos)
                        return TextAndSelection(newText, TextRange(pos - opener.length))
                    } else {
                        // Different color replaces the name only
                        val newOpener = ":$targetColor["
                        val newText = text.substring(0, pos - opener.length) + newOpener + text.substring(pos)
                        val delta = newOpener.length - opener.length
                        return TextAndSelection(newText, TextRange(pos + delta))
                    }
                }
            }
        }
    }

    // 2. Check if cursor is on a word.
    val wordRange = findWordAt(text, pos)
    if (wordRange == null) {
        // Outside a word: insert empty pair with cursor between the two halves.
        val (opener, closer) = when (kind) {
            is MarkKind.Bold -> "**" to "**"
            is MarkKind.Italic -> "*" to "*"
            is MarkKind.Strikethrough -> "~~" to "~~"
            is MarkKind.Underline -> ":u[" to "]"
            is MarkKind.Highlight -> ":hl[" to "]"
            is MarkKind.Color -> ":${kind.color.name.lowercase()}[" to "]"
        }
        val newText = text.substring(0, pos) + opener + closer + text.substring(pos)
        return TextAndSelection(newText, TextRange(pos + opener.length))
    }

    // 3. Word under cursor: apply or remove mark around the word.
    val wordStart = wordRange.first
    val wordEnd = wordRange.last + 1
    val (innerStart, innerEnd) = findEnclosingRange(text, wordStart, wordEnd)

    return when (kind) {
        is MarkKind.Bold -> {
            val stars = countStarsAround(text, wordStart, wordEnd)
            if (stars in 2..3) {
                // Remove bold (2 stars on each side)
                val newText = text.removeRange(wordEnd, wordEnd + 2).removeRange(wordStart - 2, wordStart)
                TextAndSelection(newText, TextRange(pos - 2))
            } else if (stars == 1) {
                // Italic is present: add 2 stars on each side to make it ***word***
                val newText = text.substring(0, wordStart - 1) + "***" + text.substring(wordStart, wordEnd) + "***" + text.substring(wordEnd + 1)
                TextAndSelection(newText, TextRange(pos + 2))
            } else {
                // Add bold
                val newText = text.substring(0, wordStart) + "**" + text.substring(wordStart, wordEnd) + "**" + text.substring(wordEnd)
                TextAndSelection(newText, TextRange(pos + 2))
            }
        }
        is MarkKind.Italic -> {
            val stars = countStarsAround(text, wordStart, wordEnd)
            if (stars == 1 || stars == 3) {
                // Remove italic (1 star on each side)
                val newText = text.removeRange(wordEnd, wordEnd + 1).removeRange(wordStart - 1, wordStart)
                TextAndSelection(newText, TextRange(pos - 1))
            } else if (stars == 2) {
                // Bold is present: add 1 star on each side to make it ***word***
                val newText = text.substring(0, wordStart - 2) + "***" + text.substring(wordStart, wordEnd) + "***" + text.substring(wordEnd + 2)
                TextAndSelection(newText, TextRange(pos + 1))
            } else {
                // Add italic
                val newText = text.substring(0, wordStart) + "*" + text.substring(wordStart, wordEnd) + "*" + text.substring(wordEnd)
                TextAndSelection(newText, TextRange(pos + 1))
            }
        }
        is MarkKind.Strikethrough -> {
            if (wordStart >= 2 && text.substring(wordStart - 2, wordStart) == "~~" &&
                wordEnd + 2 <= text.length && text.substring(wordEnd, wordEnd + 2) == "~~" &&
                text.getOrNull(wordStart - 3) != '~' && text.getOrNull(wordEnd + 2) != '~'
            ) {
                val newText = text.removeRange(wordEnd, wordEnd + 2).removeRange(wordStart - 2, wordStart)
                TextAndSelection(newText, TextRange(pos - 2))
            } else {
                val newText = text.substring(0, wordStart) + "~~" + text.substring(wordStart, wordEnd) + "~~" + text.substring(wordEnd)
                TextAndSelection(newText, TextRange(pos + 2))
            }
        }
        is MarkKind.Underline -> {
            if (innerStart >= 3 && text.substring(innerStart - 3, innerStart) == ":u[" &&
                text.getOrNull(innerEnd) == ']' && isValidDirectiveOpener(text, innerStart - 3)
            ) {
                val newText = text.removeRange(innerEnd, innerEnd + 1).removeRange(innerStart - 3, innerStart)
                TextAndSelection(newText, TextRange(pos - 3))
            } else {
                val newText = text.substring(0, innerStart) + ":u[" + text.substring(innerStart, innerEnd) + "]" + text.substring(innerEnd)
                TextAndSelection(newText, TextRange(pos + 3))
            }
        }
        is MarkKind.Highlight -> {
            if (innerStart >= 4 && text.substring(innerStart - 4, innerStart) == ":hl[" &&
                text.getOrNull(innerEnd) == ']' && isValidDirectiveOpener(text, innerStart - 4)
            ) {
                val newText = text.removeRange(innerEnd, innerEnd + 1).removeRange(innerStart - 4, innerStart)
                TextAndSelection(newText, TextRange(pos - 4))
            } else {
                val newText = text.substring(0, innerStart) + ":hl[" + text.substring(innerStart, innerEnd) + "]" + text.substring(innerEnd)
                TextAndSelection(newText, TextRange(pos + 4))
            }
        }
        is MarkKind.Color -> {
            val targetColor = kind.color.name.lowercase()
            var existingColor: String? = null
            var openerLen = 0
            for (c in listOf("red", "green", "blue")) {
                val len = c.length + 2
                if (innerStart >= len && text.substring(innerStart - len, innerStart) == ":$c[" &&
                    text.getOrNull(innerEnd) == ']' && isValidDirectiveOpener(text, innerStart - len)
                ) {
                    existingColor = c
                    openerLen = len
                    break
                }
            }

            if (existingColor == targetColor) {
                // Same color removes it
                val newText = text.removeRange(innerEnd, innerEnd + 1).removeRange(innerStart - openerLen, innerStart)
                TextAndSelection(newText, TextRange(pos - openerLen))
            } else if (existingColor != null) {
                // Different color replaces the name only
                val newOpener = ":$targetColor["
                val newText = text.substring(0, innerStart - openerLen) + newOpener + text.substring(innerStart)
                val delta = newOpener.length - openerLen
                TextAndSelection(newText, TextRange(pos + delta))
            } else {
                val newOpener = ":$targetColor["
                val newText = text.substring(0, innerStart) + newOpener + text.substring(innerStart, innerEnd) + "]" + text.substring(innerEnd)
                TextAndSelection(newText, TextRange(pos + newOpener.length))
            }
        }
    }
}

// Handles a non-empty selection on a single line.
private fun toggleSingleLine(text: String, selStart: Int, selEnd: Int, kind: MarkKind): TextAndSelection {
    val selected = text.substring(selStart, selEnd)

    return when (kind) {
        is MarkKind.Bold -> {
            val starsAround = countStarsAround(text, selStart, selEnd)
            val starsInside = countStarsInside(selected)

            if (starsAround in 2..3) {
                // Marks sit right around selection: remove bold
                val newText = text.removeRange(selEnd, selEnd + 2).removeRange(selStart - 2, selStart)
                TextAndSelection(newText, TextRange(selStart - 2, selEnd - 2))
            } else if (starsInside in 2..3) {
                // Selection covers marks themselves: remove bold
                val inner = selected.substring(2, selected.length - 2)
                val newText = text.substring(0, selStart) + inner + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart, selEnd - 4))
            } else if (starsAround == 1) {
                // Italic around selection: add bold -> ***«word»***
                val newText = text.substring(0, selStart - 1) + "***" + selected + "***" + text.substring(selEnd + 1)
                TextAndSelection(newText, TextRange(selStart + 2, selEnd + 2))
            } else if (starsInside == 1) {
                // Italic inside selection: wrap with ** -> «***word***»
                val newText = text.substring(0, selStart) + "**" + selected + "**" + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart, selEnd + 4))
            } else {
                // Add bold
                val newText = text.substring(0, selStart) + "**" + selected + "**" + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart + 2, selEnd + 2))
            }
        }
        is MarkKind.Italic -> {
            val starsAround = countStarsAround(text, selStart, selEnd)
            val starsInside = countStarsInside(selected)

            if (starsAround == 1 || starsAround == 3) {
                // Marks sit right around selection: remove italic
                val newText = text.removeRange(selEnd, selEnd + 1).removeRange(selStart - 1, selStart)
                TextAndSelection(newText, TextRange(selStart - 1, selEnd - 1))
            } else if (starsInside == 1 || starsInside == 3) {
                // Selection covers marks themselves: remove italic
                val inner = selected.substring(1, selected.length - 1)
                val newText = text.substring(0, selStart) + inner + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart, selEnd - 2))
            } else if (starsAround == 2) {
                // Bold around selection: add italic -> ***«word»***
                val newText = text.substring(0, selStart - 2) + "***" + selected + "***" + text.substring(selEnd + 2)
                TextAndSelection(newText, TextRange(selStart + 1, selEnd + 1))
            } else if (starsInside == 2) {
                // Bold inside selection: wrap with * -> «***word***»
                val newText = text.substring(0, selStart) + "*" + selected + "*" + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart, selEnd + 2))
            } else {
                // Add italic
                val newText = text.substring(0, selStart) + "*" + selected + "*" + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart + 1, selEnd + 1))
            }
        }
        is MarkKind.Strikethrough -> {
            val around = selStart >= 2 && text.substring(selStart - 2, selStart) == "~~" &&
                selEnd + 2 <= text.length && text.substring(selEnd, selEnd + 2) == "~~" &&
                text.getOrNull(selStart - 3) != '~' && text.getOrNull(selEnd + 2) != '~'
            val inside = selected.startsWith("~~") && selected.endsWith("~~") && selected.length >= 4 &&
                !selected.startsWith("~~~") && !selected.endsWith("~~~")

            if (around) {
                val newText = text.removeRange(selEnd, selEnd + 2).removeRange(selStart - 2, selStart)
                TextAndSelection(newText, TextRange(selStart - 2, selEnd - 2))
            } else if (inside) {
                val inner = selected.substring(2, selected.length - 2)
                val newText = text.substring(0, selStart) + inner + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart, selEnd - 4))
            } else {
                val newText = text.substring(0, selStart) + "~~" + selected + "~~" + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart + 2, selEnd + 2))
            }
        }
        is MarkKind.Underline -> {
            val around = selStart >= 3 && text.substring(selStart - 3, selStart) == ":u[" &&
                text.getOrNull(selEnd) == ']' && isValidDirectiveOpener(text, selStart - 3)
            val inside = selected.startsWith(":u[") && selected.endsWith("]") && selected.length >= 4

            if (around) {
                val newText = text.removeRange(selEnd, selEnd + 1).removeRange(selStart - 3, selStart)
                TextAndSelection(newText, TextRange(selStart - 3, selEnd - 3))
            } else if (inside) {
                val inner = selected.substring(3, selected.length - 1)
                val newText = text.substring(0, selStart) + inner + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart, selEnd - 4))
            } else {
                val newText = text.substring(0, selStart) + ":u[" + selected + "]" + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart + 3, selEnd + 3))
            }
        }
        is MarkKind.Highlight -> {
            val around = selStart >= 4 && text.substring(selStart - 4, selStart) == ":hl[" &&
                text.getOrNull(selEnd) == ']' && isValidDirectiveOpener(text, selStart - 4)
            val inside = selected.startsWith(":hl[") && selected.endsWith("]") && selected.length >= 5

            if (around) {
                val newText = text.removeRange(selEnd, selEnd + 1).removeRange(selStart - 4, selStart)
                TextAndSelection(newText, TextRange(selStart - 4, selEnd - 4))
            } else if (inside) {
                val inner = selected.substring(4, selected.length - 1)
                val newText = text.substring(0, selStart) + inner + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart, selEnd - 5))
            } else {
                val newText = text.substring(0, selStart) + ":hl[" + selected + "]" + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart + 4, selEnd + 4))
            }
        }
        is MarkKind.Color -> {
            val targetColor = kind.color.name.lowercase()
            var aroundColor: String? = null
            var aroundLen = 0
            for (c in listOf("red", "green", "blue")) {
                val len = c.length + 2
                if (selStart >= len && text.substring(selStart - len, selStart) == ":$c[" &&
                    text.getOrNull(selEnd) == ']' && isValidDirectiveOpener(text, selStart - len)
                ) {
                    aroundColor = c
                    aroundLen = len
                    break
                }
            }

            var insideColor: String? = null
            for (c in listOf("red", "green", "blue")) {
                val prefix = ":$c["
                if (selected.startsWith(prefix) && selected.endsWith("]") && selected.length >= prefix.length + 1) {
                    insideColor = c
                    break
                }
            }

            if (aroundColor != null) {
                if (aroundColor == targetColor) {
                    // Same color removes it
                    val newText = text.removeRange(selEnd, selEnd + 1).removeRange(selStart - aroundLen, selStart)
                    TextAndSelection(newText, TextRange(selStart - aroundLen, selEnd - aroundLen))
                } else {
                    // Different color replaces name
                    val newOpener = ":$targetColor["
                    val newText = text.substring(0, selStart - aroundLen) + newOpener + text.substring(selStart)
                    val delta = newOpener.length - aroundLen
                    TextAndSelection(newText, TextRange(selStart + delta, selEnd + delta))
                }
            } else if (insideColor != null) {
                val prefix = ":$insideColor["
                if (insideColor == targetColor) {
                    // Same color removes it
                    val inner = selected.substring(prefix.length, selected.length - 1)
                    val newText = text.substring(0, selStart) + inner + text.substring(selEnd)
                    TextAndSelection(newText, TextRange(selStart, selEnd - (prefix.length + 1)))
                } else {
                    // Different color replaces prefix
                    val newPrefix = ":$targetColor["
                    val inner = selected.substring(prefix.length)
                    val newSelected = newPrefix + inner
                    val newText = text.substring(0, selStart) + newSelected + text.substring(selEnd)
                    val delta = newPrefix.length - prefix.length
                    TextAndSelection(newText, TextRange(selStart, selEnd + delta))
                }
            } else {
                val opener = ":$targetColor["
                val newText = text.substring(0, selStart) + opener + selected + "]" + text.substring(selEnd)
                TextAndSelection(newText, TextRange(selStart + opener.length, selEnd + opener.length))
            }
        }
    }
}

// Checks if a slice of a single line has the mark sitting around it.
private fun isLinePartMarkedAround(text: String, start: Int, end: Int, kind: MarkKind): Boolean {
    return when (kind) {
        is MarkKind.Bold -> countStarsAround(text, start, end) in 2..3
        is MarkKind.Italic -> {
            val a = countStarsAround(text, start, end)
            a == 1 || a == 3
        }
        is MarkKind.Strikethrough -> {
            start >= 2 && text.substring(start - 2, start) == "~~" &&
                end + 2 <= text.length && text.substring(end, end + 2) == "~~" &&
                text.getOrNull(start - 3) != '~' && text.getOrNull(end + 2) != '~'
        }
        is MarkKind.Underline -> {
            start >= 3 && text.substring(start - 3, start) == ":u[" &&
                text.getOrNull(end) == ']' && isValidDirectiveOpener(text, start - 3)
        }
        is MarkKind.Highlight -> {
            start >= 4 && text.substring(start - 4, start) == ":hl[" &&
                text.getOrNull(end) == ']' && isValidDirectiveOpener(text, start - 4)
        }
        is MarkKind.Color -> {
            val cName = kind.color.name.lowercase()
            val opener = ":$cName["
            start >= opener.length && text.substring(start - opener.length, start) == opener &&
                text.getOrNull(end) == ']' && isValidDirectiveOpener(text, start - opener.length)
        }
    }
}

// Gets the span around start..end that includes the mark's opener and closer.
private fun getAroundSpan(text: String, start: Int, end: Int, kind: MarkKind): Pair<Int, Int> {
    return when (kind) {
        is MarkKind.Bold -> (start - 2) to (end + 2)
        is MarkKind.Italic -> (start - 1) to (end + 1)
        is MarkKind.Strikethrough -> (start - 2) to (end + 2)
        is MarkKind.Underline -> (start - 3) to (end + 1)
        is MarkKind.Highlight -> (start - 4) to (end + 1)
        is MarkKind.Color -> {
            val len = kind.color.name.lowercase().length + 2
            (start - len) to (end + 1)
        }
    }
}

// Unwraps the mark from inside slice.
private fun unwrapInside(slice: String, kind: MarkKind): String {
    return when (kind) {
        is MarkKind.Bold -> slice.substring(2, slice.length - 2)
        is MarkKind.Italic -> slice.substring(1, slice.length - 1)
        is MarkKind.Strikethrough -> slice.substring(2, slice.length - 2)
        is MarkKind.Underline -> slice.substring(3, slice.length - 1)
        is MarkKind.Highlight -> slice.substring(4, slice.length - 1)
        is MarkKind.Color -> {
            val len = kind.color.name.lowercase().length + 2
            slice.substring(len, slice.length - 1)
        }
    }
}

// Checks if a slice of a single line has the mark already (either around it or inside it).
private fun isLinePartMarked(text: String, start: Int, end: Int, kind: MarkKind): Boolean {
    val slice = text.substring(start, end)
    return when (kind) {
        is MarkKind.Bold -> {
            countStarsAround(text, start, end) in 2..3 || countStarsInside(slice) in 2..3
        }
        is MarkKind.Italic -> {
            val a = countStarsAround(text, start, end)
            val i = countStarsInside(slice)
            a == 1 || a == 3 || i == 1 || i == 3
        }
        is MarkKind.Strikethrough -> {
            isLinePartMarkedAround(text, start, end, kind) ||
                (slice.startsWith("~~") && slice.endsWith("~~") && slice.length >= 4 &&
                    !slice.startsWith("~~~") && !slice.endsWith("~~~"))
        }
        is MarkKind.Underline -> {
            isLinePartMarkedAround(text, start, end, kind) ||
                (slice.startsWith(":u[") && slice.endsWith("]") && slice.length >= 4)
        }
        is MarkKind.Highlight -> {
            isLinePartMarkedAround(text, start, end, kind) ||
                (slice.startsWith(":hl[") && slice.endsWith("]") && slice.length >= 5)
        }
        is MarkKind.Color -> {
            val cName = kind.color.name.lowercase()
            val opener = ":$cName["
            isLinePartMarkedAround(text, start, end, kind) ||
                (slice.startsWith(opener) && slice.endsWith("]") && slice.length >= opener.length + 1)
        }
    }
}

// Line segment representation in multiline processing.
private data class LineSegment(
    val lineStart: Int,
    val lineEnd: Int, // before line break
    val breakEnd: Int // after \r\n, \n, or \r
)

// Selected line representation in multiline processing.
private data class SelectedLine(
    val line: LineSegment,
    val partStart: Int,
    val partEnd: Int,
    val alreadyMarked: Boolean
)

// Line transformation info in multiline processing.
private data class LineTransform(
    val spanStart: Int,
    val spanEnd: Int,
    val newContent: String,
    val lengthDelta: Int
)

// Handles multiline selection: line by line, skipping empty/space-only lines.
private fun toggleMultiline(text: String, selStart: Int, selEnd: Int, kind: MarkKind): TextAndSelection {
    // Collect all lines in text
    val lines = mutableListOf<LineSegment>()
    var cursor = 0
    while (cursor <= text.length) {
        val lineStart = cursor
        while (cursor < text.length && text[cursor] != '\n' && text[cursor] != '\r') {
            cursor++
        }
        val lineEnd = cursor
        if (cursor < text.length && text[cursor] == '\r' && cursor + 1 < text.length && text[cursor + 1] == '\n') {
            cursor += 2
        } else if (cursor < text.length) {
            cursor++
        } else {
            cursor++
        }
        lines.add(LineSegment(lineStart, lineEnd, minOf(cursor, text.length)))
        if (cursor > text.length) break
    }

    // Determine non-empty selected parts with pre-marking trimming and word expansion
    val selectedLines = mutableListOf<SelectedLine>()
    for (line in lines) {
        val rawPartStart = maxOf(line.lineStart, selStart)
        val rawPartEnd = minOf(line.lineEnd, selEnd)
        if (rawPartStart < rawPartEnd) {
            val partText = text.substring(rawPartStart, rawPartEnd)
            if (!partText.all { it.isNoteeSpace() }) {
                // 1. Trim spaces at both ends of the selected part
                var trimStart = rawPartStart
                var trimEnd = rawPartEnd
                while (trimStart < trimEnd && text[trimStart].isNoteeSpace()) trimStart++
                while (trimEnd > trimStart && text[trimEnd - 1].isNoteeSpace()) trimEnd--

                // 2. Expand to word boundaries if adjacent to a letter or digit
                if (trimStart > line.lineStart && text[trimStart - 1].isLetterOrDigit()) {
                    while (trimStart > line.lineStart && text[trimStart - 1].isLetterOrDigit()) {
                        trimStart--
                    }
                }
                if (trimEnd < line.lineEnd && text[trimEnd].isLetterOrDigit()) {
                    while (trimEnd < line.lineEnd && text[trimEnd].isLetterOrDigit()) {
                        trimEnd++
                    }
                }

                // Ensure surrogate pairs are never split
                if (trimStart > line.lineStart && trimStart < line.lineEnd && text[trimStart - 1].isHighSurrogate() && text[trimStart].isLowSurrogate()) {
                    trimStart--
                }
                if (trimEnd > line.lineStart && trimEnd < line.lineEnd && text[trimEnd - 1].isHighSurrogate() && text[trimEnd].isLowSurrogate()) {
                    trimEnd++
                }

                val marked = isLinePartMarked(text, trimStart, trimEnd, kind)
                selectedLines.add(SelectedLine(line, trimStart, trimEnd, marked))
            }
        }
    }

    // If every non-empty selected line already has the mark, remove it from all of them;
    // otherwise add it where it is missing.
    val removeAll = selectedLines.isNotEmpty() && selectedLines.all { it.alreadyMarked }

    val (opener, closer) = when (kind) {
        is MarkKind.Bold -> "**" to "**"
        is MarkKind.Italic -> "*" to "*"
        is MarkKind.Strikethrough -> "~~" to "~~"
        is MarkKind.Underline -> ":u[" to "]"
        is MarkKind.Highlight -> ":hl[" to "]"
        is MarkKind.Color -> ":${kind.color.name.lowercase()}[" to "]"
    }

    val transforms = mutableMapOf<LineSegment, LineTransform>()
    var totalDelta = 0

    for (sl in selectedLines) {
        val partStart = sl.partStart
        val partEnd = sl.partEnd
        val slice = text.substring(partStart, partEnd)

        if (removeAll) {
            val around = isLinePartMarkedAround(text, partStart, partEnd, kind)
            if (around) {
                val (spanStart, spanEnd) = getAroundSpan(text, partStart, partEnd, kind)
                val delta = slice.length - (spanEnd - spanStart)
                transforms[sl.line] = LineTransform(
                    spanStart = spanStart,
                    spanEnd = spanEnd,
                    newContent = slice,
                    lengthDelta = delta
                )
                totalDelta += delta
            } else {
                val inner = unwrapInside(slice, kind)
                val delta = inner.length - slice.length
                transforms[sl.line] = LineTransform(
                    spanStart = partStart,
                    spanEnd = partEnd,
                    newContent = inner,
                    lengthDelta = delta
                )
                totalDelta += delta
            }
        } else if (!sl.alreadyMarked) {
            val newContent = opener + slice + closer
            val delta = opener.length + closer.length
            transforms[sl.line] = LineTransform(
                spanStart = partStart,
                spanEnd = partEnd,
                newContent = newContent,
                lengthDelta = delta
            )
            totalDelta += delta
        } else {
            // Already marked on this line when not removeAll: keep as-is
            transforms[sl.line] = LineTransform(
                spanStart = partStart,
                spanEnd = partEnd,
                newContent = slice,
                lengthDelta = 0
            )
        }
    }

    val sb = StringBuilder()
    var currentOffset = 0
    var newSelStart: Int? = null
    var newSelEnd: Int? = null

    for (line in lines) {
        val transform = transforms[line]
        if (transform != null) {
            sb.append(text.substring(currentOffset, transform.spanStart))
            val newContentStart = sb.length
            sb.append(transform.newContent)
            val newContentEnd = sb.length
            currentOffset = transform.spanEnd

            if (newSelStart == null) {
                newSelStart = newContentStart
            }
            newSelEnd = newContentEnd
        }
    }
    if (currentOffset < text.length) {
        sb.append(text.substring(currentOffset))
    }

    val finalSelStart = minOf(selStart, newSelStart ?: selStart)
    val finalSelEnd = maxOf(selEnd + totalDelta, newSelEnd ?: (selEnd + totalDelta))

    return TextAndSelection(
        sb.toString(),
        TextRange(finalSelStart.coerceIn(0, sb.length), finalSelEnd.coerceIn(finalSelStart, sb.length))
    )
}
