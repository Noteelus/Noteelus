package com.melanoxy.noteelus.core.notee.format

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.core.notee.isNoteeBoxMark
import com.melanoxy.noteelus.core.notee.isNoteeSpace

// Sets or removes a heading mark on every line touched by the selection. Level 1, 2 or 3 writes
// #, ## or ###; level 0 removes any heading mark. Repeating the same level returns to Normal.
// Quoted lines keep their quote prefix in front of the heading mark.
fun TextAndSelection.setHeading(level: Int): TextAndSelection {
    val rawStart = selection.start
    val rawEnd = selection.end
    val selStart = minOf(rawStart, rawEnd)
    val selEnd = maxOf(rawStart, rawEnd)
    val isCollapsed = selStart == selEnd

    val allLines = splitLines(text)
    val touchedLines = findTouchedLines(allLines, selStart, selEnd, isCollapsed)
    val nonListLines = touchedLines.filterNot { line ->
        val quoteLen = quotePrefixLength(text, line.start, line.contentEnd)
        isListOrTaskLine(text, line.start + quoteLen, line.contentEnd)
    }

    if (nonListLines.isEmpty()) {
        return normalizeSelection(this)
    }

    val targetLevel = if (level in 1..6) level else 0
    val allAlreadyHaveTargetLevel = targetLevel > 0 && nonListLines.all { line ->
        val quoteLen = quotePrefixLength(text, line.start, line.contentEnd)
        headingLevel(text, line.start + quoteLen, line.contentEnd) == targetLevel
    }

    val edits = mutableListOf<LineEdit>()
    for (line in nonListLines) {
        val quoteLen = quotePrefixLength(text, line.start, line.contentEnd)
        val markStart = line.start + quoteLen
        val currentLevel = headingLevel(text, markStart, line.contentEnd)
        val currentMarkLen = headingMarkLength(text, markStart, line.contentEnd)

        if (targetLevel == 0 || allAlreadyHaveTargetLevel) {
            // Revert to Normal: remove heading mark if present
            if (currentMarkLen > 0) {
                edits += LineEdit(markStart, currentMarkLen, "")
            }
        } else {
            // Apply target heading level
            val newMark = "#".repeat(targetLevel) + " "
            if (currentLevel != targetLevel) {
                edits += LineEdit(markStart, currentMarkLen, newMark)
            }
        }
    }

    return applyEdits(text, edits, selStart, selEnd, isCollapsed)
}

// Toggles > at the start of every line touched by the selection. If every touched line starts with
// >, removes > from each; otherwise adds > to lines that lack it. Empty lines get > with no space.
fun TextAndSelection.toggleQuote(): TextAndSelection {
    val rawStart = selection.start
    val rawEnd = selection.end
    val selStart = minOf(rawStart, rawEnd)
    val selEnd = maxOf(rawStart, rawEnd)
    val isCollapsed = selStart == selEnd

    val allLines = splitLines(text)
    val touchedLines = findTouchedLines(allLines, selStart, selEnd, isCollapsed)

    if (touchedLines.isEmpty()) {
        return normalizeSelection(this)
    }

    val allStartWithQuote = touchedLines.all { line ->
        line.contentEnd > line.start && text[line.start] == '>'
    }

    val edits = mutableListOf<LineEdit>()
    for (line in touchedLines) {
        val startsWithQuote = line.contentEnd > line.start && text[line.start] == '>'
        if (allStartWithQuote) {
            // Remove one > and the single space after it (if any)
            val hasSpace = line.start + 1 < line.contentEnd && text[line.start + 1].isNoteeSpace()
            val removeCount = if (hasSpace) 2 else 1
            edits += LineEdit(line.start, removeCount, "")
        } else if (!startsWithQuote) {
            // Add > to lines that lack it; empty line gets > alone with no space
            val isEmpty = line.start == line.contentEnd
            val addText = if (isEmpty) ">" else "> "
            edits += LineEdit(line.start, 0, addText)
        }
    }

    return applyEdits(text, edits, selStart, selEnd, isCollapsed)
}

// Toggles - [ ] at the start of each line, preserving line indentation. Removes existing boxes
// (- [ ], - [x], - [X]); transforms - text into - [ ] text. Empty lines stay empty on several lines.
// Quoted lines keep their quote prefix in front of the checkbox mark.
fun TextAndSelection.toggleCheckbox(): TextAndSelection {
    val rawStart = selection.start
    val rawEnd = selection.end
    val selStart = minOf(rawStart, rawEnd)
    val selEnd = maxOf(rawStart, rawEnd)
    val isCollapsed = selStart == selEnd

    val allLines = splitLines(text)
    val touchedLines = findTouchedLines(allLines, selStart, selEnd, isCollapsed)

    if (touchedLines.isEmpty()) {
        return normalizeSelection(this)
    }

    val edits = mutableListOf<LineEdit>()
    if (touchedLines.size == 1) {
        // Single line: cursor or single-line selection
        val line = touchedLines.single()
        val quoteLen = quotePrefixLength(text, line.start, line.contentEnd)
        val afterQuote = line.start + quoteLen
        val indent = indentationLength(text, afterQuote, line.contentEnd)
        val afterIndent = afterQuote + indent
        val isBlank = afterIndent >= line.contentEnd

        if (isBlank) {
            // Empty line or whitespace-only line: insert - [ ]
            edits += LineEdit(afterIndent, 0, "- [ ] ")
        } else {
            val boxLen = boxPrefixLength(text, afterIndent, line.contentEnd)
            if (boxLen > 0) {
                // Line has a box: remove the box and dash
                edits += LineEdit(afterIndent, boxLen, "")
            } else {
                val dashLen = dashPrefixLength(text, afterIndent, line.contentEnd)
                if (dashLen > 0) {
                    // Replace - with - [ ]
                    edits += LineEdit(afterIndent, dashLen, "- [ ] ")
                } else {
                    // Plain text: insert - [ ]
                    edits += LineEdit(afterIndent, 0, "- [ ] ")
                }
            }
        }
    } else {
        // Multi-line selection: empty lines stay empty
        val nonBlankLines = touchedLines.filter { line ->
            val quoteLen = quotePrefixLength(text, line.start, line.contentEnd)
            val indent = indentationLength(text, line.start + quoteLen, line.contentEnd)
            line.start + quoteLen + indent < line.contentEnd
        }

        val allNonBlankHaveBox = nonBlankLines.isNotEmpty() && nonBlankLines.all { line ->
            val quoteLen = quotePrefixLength(text, line.start, line.contentEnd)
            val indent = indentationLength(text, line.start + quoteLen, line.contentEnd)
            boxPrefixLength(text, line.start + quoteLen + indent, line.contentEnd) > 0
        }

        for (line in nonBlankLines) {
            val quoteLen = quotePrefixLength(text, line.start, line.contentEnd)
            val indent = indentationLength(text, line.start + quoteLen, line.contentEnd)
            val afterIndent = line.start + quoteLen + indent
            val boxLen = boxPrefixLength(text, afterIndent, line.contentEnd)

            if (allNonBlankHaveBox) {
                // Remove all boxes
                edits += LineEdit(afterIndent, boxLen, "")
            } else if (boxLen == 0) {
                // Add a box to each line that lacks one
                val dashLen = dashPrefixLength(text, afterIndent, line.contentEnd)
                if (dashLen > 0) {
                    edits += LineEdit(afterIndent, dashLen, "- [ ] ")
                } else {
                    edits += LineEdit(afterIndent, 0, "- [ ] ")
                }
            }
        }
    }

    return applyEdits(text, edits, selStart, selEnd, isCollapsed)
}

// ---- HELPERS ----

// A single modification on a line: at editOffset in the original text, removedLen characters are
// replaced by addedText
private data class LineEdit(
    val editOffset: Int,
    val removedLen: Int,
    val addedText: String,
)

// The bounds of a single line in the text
private data class LineSpan(
    val index: Int,
    val start: Int,
    val contentEnd: Int,
    val breakEnd: Int,
)

// Cuts the text into lines, recording offsets for content and line endings
private fun splitLines(text: String): List<LineSpan> {
    val firstStart = if (text.startsWith('\uFEFF')) 1 else 0
    if (text.isEmpty() || (text.length == 1 && firstStart == 1)) {
        return listOf(LineSpan(0, firstStart, firstStart, text.length))
    }
    val lines = mutableListOf<LineSpan>()
    var lineStart = firstStart
    var i = firstStart
    var lineIndex = 0
    while (i < text.length) {
        if (text[i] == '\r' || text[i] == '\n') {
            val contentEnd = i
            val breakEnd = if (text[i] == '\r' && text.getOrNull(i + 1) == '\n') i + 2 else i + 1
            lines += LineSpan(lineIndex++, lineStart, contentEnd, breakEnd)
            lineStart = breakEnd
            i = breakEnd
        } else {
            i++
        }
    }
    if (lineStart <= text.length) {
        lines += LineSpan(lineIndex, lineStart, text.length, text.length)
    }
    return lines
}

// Finds which lines the selection touches (or the cursor's line when collapsed)
private fun findTouchedLines(
    lines: List<LineSpan>,
    selStart: Int,
    selEnd: Int,
    isCollapsed: Boolean,
): List<LineSpan> {
    if (lines.isEmpty()) return emptyList()

    if (isCollapsed) {
        val target = lines.lastOrNull { it.start <= selStart } ?: lines.first()
        return listOf(target)
    }

    val touched = lines.filter { line ->
        selStart < line.breakEnd && selEnd > line.start
    }
    return if (touched.isNotEmpty()) touched else listOf(lines.lastOrNull { it.start <= selStart } ?: lines.first())
}

// How many quote marks and trailing spaces start the line (>, > >, >>)
private fun quotePrefixLength(text: String, start: Int, end: Int): Int {
    var i = start
    while (i < end && text[i] == '>') {
        i++
        if (i < end && text[i] == ' ') {
            i++
        }
    }
    return i - start
}

// How many spaces or tabs start the line
private fun indentationLength(text: String, start: Int, end: Int): Int {
    var i = start
    while (i < end && (text[i] == ' ' || text[i] == '\t')) i++
    return i - start
}

// How many # start this line as a heading (1 to 6), 0 if not a heading
private fun headingLevel(text: String, start: Int, end: Int): Int {
    var i = start
    while (i < end && text[i] == '#') i++
    val count = i - start
    return if (count in 1..6 && (i == end || text[i].isNoteeSpace())) count else 0
}

// Length of the heading prefix (#s plus single trailing space) to remove or replace
private fun headingMarkLength(text: String, start: Int, end: Int): Int {
    var i = start
    while (i < end && text[i] == '#') i++
    val count = i - start
    return when {
        count in 1..6 && i < end && text[i].isNoteeSpace() -> count + 1
        count in 1..6 && i == end -> count
        else -> 0
    }
}

// Whether a line is a list item or task line (- , * , 1. , 1) , - [ ])
private fun isListOrTaskLine(text: String, start: Int, end: Int): Boolean {
    val indent = indentationLength(text, start, end)
    val i = start + indent
    if (i >= end) return false

    if (isDivider(text, i, end)) return false

    if ((text[i] == '-' || text[i] == '*') && i + 1 < end && text[i + 1].isNoteeSpace()) {
        return true
    }

    var d = i
    while (d < end && text[d] in '0'..'9') d++
    val digits = d - i
    if (digits in 1..3 && d < end && (text[d] == '.' || text[d] == ')') && d + 1 < end && text[d + 1].isNoteeSpace()) {
        return true
    }

    return false
}

// Whether a line is a divider (---, ***, ___, - - -)
private fun isDivider(text: String, start: Int, end: Int): Boolean {
    val first = text[start]
    if (first != '-' && first != '*' && first != '_' && first != '—' && first != '–') return false
    val baseMark = if (first in "-—–") '-' else first
    var count = 0
    var idx = start
    while (idx < end) {
        val c = text[idx]
        if (!c.isNoteeSpace()) {
            val mark = if (c in "-—–") '-' else c
            if (mark != baseMark) return false
            count += if (c == '—' || c == '–') 2 else 1
        }
        idx++
    }
    return count >= 3
}

// Length of an existing task box prefix like - [ ] , - [x] , - [X]
private fun boxPrefixLength(text: String, from: Int, end: Int): Int {
    if (from >= end) return 0
    if (text[from] != '-' && text[from] != '*') return 0
    var i = from + 1
    if (i >= end || !text[i].isNoteeSpace()) return 0
    i++
    while (i < end && text[i].isNoteeSpace()) i++
    if (i + 2 >= end || text[i] != '[' || !text[i + 1].isNoteeBoxMark() || text[i + 2] != ']') return 0
    i += 3
    if (i < end && text[i].isNoteeSpace()) i++
    return i - from
}

// Length of a list dash marker - and its trailing space
private fun dashPrefixLength(text: String, from: Int, end: Int): Int {
    if (from >= end) return 0
    if (text[from] != '-' && text[from] != '*') return 0
    if (isDivider(text, from, end)) return 0
    return if (from + 1 < end && text[from + 1].isNoteeSpace()) 2 else 0
}

// Applies edits in linear time and shifts the selection to cover the same text
private fun applyEdits(
    originalText: String,
    edits: List<LineEdit>,
    selStart: Int,
    selEnd: Int,
    isCollapsed: Boolean,
): TextAndSelection {
    if (edits.isEmpty()) {
        return normalizeSelection(TextAndSelection(originalText, TextRange(selStart, selEnd)))
    }

    val sortedEdits = edits.sortedBy { it.editOffset }
    val newText = buildString {
        var lastOldPos = 0
        for (edit in sortedEdits) {
            append(originalText, lastOldPos, edit.editOffset)
            append(edit.addedText)
            lastOldPos = edit.editOffset + edit.removedLen
        }
        append(originalText, lastOldPos, originalText.length)
    }

    val newStart = mapOffset(selStart, sortedEdits, isEndBound = false)
    val newEnd = if (isCollapsed) newStart else mapOffset(selEnd, sortedEdits, isEndBound = true)

    val safeStart = sanitizeIndex(newText, newStart)
    val safeEnd = sanitizeIndex(newText, newEnd)
    return TextAndSelection(newText, TextRange(minOf(safeStart, safeEnd), maxOf(safeStart, safeEnd)))
}

// Maps an offset in originalText to its new position after edits
private fun mapOffset(
    pos: Int,
    edits: List<LineEdit>,
    isEndBound: Boolean,
): Int {
    var delta = 0
    for (edit in edits) {
        val changeStart = edit.editOffset
        val changeEnd = edit.editOffset + edit.removedLen

        if (pos < changeStart) {
            break
        } else if (pos > changeEnd) {
            delta += edit.addedText.length - edit.removedLen
        } else {
            return if (edit.removedLen == 0) {
                if (pos == changeStart && !isEndBound) {
                    changeStart + delta + edit.addedText.length
                } else {
                    changeStart + delta
                }
            } else {
                if (pos == changeStart) {
                    changeStart + delta
                } else {
                    changeStart + delta + edit.addedText.length
                }
            }
        }
    }
    return pos + delta
}

// Ensures an index never lands in the middle of a surrogate pair
private fun sanitizeIndex(text: String, index: Int): Int {
    val clamped = index.coerceIn(0, text.length)
    return if (clamped > 0 && clamped < text.length && text[clamped - 1].isHighSurrogate() && text[clamped].isLowSurrogate()) {
        clamped - 1
    } else {
        clamped
    }
}

// Normalizes reversed selection to start <= end
private fun normalizeSelection(target: TextAndSelection): TextAndSelection {
    val s = minOf(target.selection.start, target.selection.end)
    val e = maxOf(target.selection.start, target.selection.end)
    return if (target.selection.start == s && target.selection.end == e) target else target.copy(selection = TextRange(s, e))
}
