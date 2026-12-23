package com.melanoxy.noteelus.core.notee.format

import androidx.compose.ui.text.TextRange

// Toolbar buttons that insert or toggle a construct in Notee 1

// -----------------------------------------------------------------------------
// 1. toggleCode
// -----------------------------------------------------------------------------

fun TextAndSelection.toggleCode(): TextAndSelection {
    val min = selection.min.coerceIn(0, text.length)
    val max = selection.max.coerceIn(0, text.length)
    val nl = detectNewline(text)

    // Check if toggling an existing fenced code block off
    val curLineStart = lineStart(text, min)
    val curLineEnd = lineEnd(text, min)
    val curLine = text.substring(curLineStart, curLineEnd)

    // Fence lines pair in order from top of text (1st opens, 2nd closes, 3rd opens...).
    // Decide whether the cursor's fence line is an opener or a closer by counting fence lines above it.
    if (curLine.startsWith("```")) {
        val fenceRemoval = tryRemoveFencedCode(text, min)
        if (fenceRemoval != null) return fenceRemoval
    }

    // Check if the whole block is selected
    if (min < max) {
        val selStartLine = lineStart(text, min)
        val firstLine = text.substring(selStartLine, lineEnd(text, selStartLine))
        if (firstLine.startsWith("```")) {
            val fenceRemoval = tryRemoveFencedCode(text, selStartLine)
            if (fenceRemoval != null) return fenceRemoval
        }
    }

    // When the selection end is at column 0 of a line, and selection is not empty,
    // the last selected line is the previous one.
    val effectiveMax = if (min < max && max > 0 && lineStart(text, max) == max) max - 1 else max
    val selectedText = text.substring(min, effectiveMax)
    val isMultiLine = selectedText.contains('\n') || selectedText.contains('\r')
    val isCurLineEmpty = curLineStart == curLineEnd

    if (isMultiLine || (selection.collapsed && isCurLineEmpty)) {
        if (selection.collapsed && isCurLineEmpty) {
            val block = "```$nl```"
            val ins = insertBlockUnderCursor(text, min, block)
            val cursor = ins.blockStartOffset + 3
            return TextAndSelection(ins.newText, TextRange(cursor, cursor))
        }

        // Multi-line selection: place ``` before first line and after last line
        val firstLineStart = lineStart(text, min)
        val lastLineEnd = lineEnd(text, effectiveMax)
        val content = text.substring(firstLineStart, lastLineEnd)
        val prefix = text.substring(0, firstLineStart)
        val suffix = text.substring(lastLineEnd)
        val newText = prefix + "```$nl" + content + "$nl```" + suffix
        val cursor = firstLineStart + 3
        return TextAndSelection(newText, TextRange(cursor, cursor))
    }

    // Within one line: inline code with backticks
    // Check if selection is surrounded by backticks
    if (min > 0 && max < text.length && text[min - 1] == '`' && text[max] == '`') {
        val newText = text.substring(0, min - 1) + text.substring(min, max) + text.substring(max + 1)
        return TextAndSelection(newText, TextRange(min - 1, max - 1))
    }
    // Check if selection includes backticks
    if (max - min >= 2 && text[min] == '`' && text[max - 1] == '`') {
        val inner = text.substring(min + 1, max - 1)
        val newText = text.substring(0, min) + inner + text.substring(max)
        return TextAndSelection(newText, TextRange(min, min + inner.length))
    }

    // The cursor is inside a span only if the number of backticks before it on its line is odd
    val ticksBefore = text.substring(curLineStart, min).count { it == '`' }
    if (ticksBefore % 2 == 1) {
        val tickBefore = text.lastIndexOf('`', min - 1)
        val tickAfter = text.indexOf('`', min)
        if (tickBefore >= curLineStart && tickAfter in 0 until curLineEnd) {
            val newText = text.substring(0, tickBefore) +
                text.substring(tickBefore + 1, tickAfter) +
                text.substring(tickAfter + 1)
            val newCursor = (min - 1).coerceIn(tickBefore, tickBefore + (tickAfter - tickBefore - 1))
            return TextAndSelection(newText, TextRange(newCursor, newCursor))
        }
    }

    // Adding inline code
    if (!selection.collapsed) {
        val selected = text.substring(min, max)
        val newText = text.substring(0, min) + "`" + selected + "`" + text.substring(max)
        return TextAndSelection(newText, TextRange(min + 1, max + 1))
    }

    // Collapsed cursor in word
    val wordRange = findWordAt(text, min)
    if (wordRange != null) {
        val word = text.substring(wordRange.start, wordRange.end)
        val newText = text.substring(0, wordRange.start) + "`" + word + "`" + text.substring(wordRange.end)
        val newCursor = min + 1
        return TextAndSelection(newText, TextRange(newCursor, newCursor))
    }

    // Outside word: empty pair `` with cursor between
    val newText = text.substring(0, min) + "``" + text.substring(min)
    return TextAndSelection(newText, TextRange(min + 1, min + 1))
}

private data class FenceLine(val lineStart: Int, val lineEnd: Int, val nextLineStart: Int)

private fun findAllFences(text: String): List<FenceLine> {
    val fences = mutableListOf<FenceLine>()
    var pos = 0
    while (pos < text.length) {
        val lStart = lineStart(text, pos)
        val lEnd = lineEnd(text, pos)
        if (text.substring(lStart, lEnd).startsWith("```")) {
            fences.add(FenceLine(lStart, lEnd, nextLineStart(text, lEnd)))
        }
        pos = nextLineStart(text, lEnd)
    }
    return fences
}

private fun tryRemoveFencedCode(text: String, offset: Int): TextAndSelection? {
    val fences = findAllFences(text)
    if (fences.size < 2) return null

    val targetStart = lineStart(text, offset)
    val idx = fences.indexOfFirst { it.lineStart == targetStart }
    if (idx < 0) return null

    val opener: FenceLine
    val closer: FenceLine
    if (idx % 2 == 0) {
        opener = fences[idx]
        closer = fences.getOrNull(idx + 1) ?: return null
    } else {
        opener = fences[idx - 1]
        closer = fences[idx]
    }

    val hasContent = opener.nextLineStart < closer.lineStart
    val contentText = if (hasContent) {
        val raw = text.substring(opener.nextLineStart, closer.lineStart)
        if (raw.endsWith("\r\n")) raw.removeSuffix("\r\n")
        else if (raw.endsWith("\n")) raw.removeSuffix("\n")
        else raw
    } else {
        ""
    }

    val prefix = text.substring(0, opener.lineStart)
    val suffix = text.substring(closer.lineEnd)
    val restored = prefix + contentText + suffix
    val curPos = opener.lineStart.coerceIn(0, restored.length)
    return TextAndSelection(restored, TextRange(curPos, curPos))
}

// -----------------------------------------------------------------------------
// 2. insertGraph
// -----------------------------------------------------------------------------

fun TextAndSelection.insertGraph(title: String): TextAndSelection {
    val min = selection.min.coerceIn(0, text.length)
    val nl = detectNewline(text)
    val block = "```graph-line $title$nl" +
        "x: [1, 2, 3]$nl" +
        "y: [8, 12, 16]$nl" +
        "```"
    val ins = insertBlockUnderCursor(text, min, block)
    val titleStart = ins.blockStartOffset + "```graph-line ".length
    val titleEnd = titleStart + title.length
    return TextAndSelection(ins.newText, TextRange(titleStart, titleEnd))
}

fun TextAndSelection.insertMap(title: String): TextAndSelection {
    val min = selection.min.coerceIn(0, text.length)
    val nl = detectNewline(text)
    val block = "```map-3d $title$nl" +
        "```"
    val ins = insertBlockUnderCursor(text, min, block)
    val titleStart = ins.blockStartOffset + "```map-3d ".length
    val titleEnd = titleStart + title.length
    return TextAndSelection(ins.newText, TextRange(titleStart, titleEnd))
}

fun TextAndSelection.insertWhiteboard(title: String, storedFileName: String): TextAndSelection {
    val min = selection.min.coerceIn(0, text.length)
    val nl = detectNewline(text)
    val block = com.melanoxy.noteelus.core.notee.formatNoteeBoardFence(
        isStandalone = false,
        title = title,
        storedFileName = storedFileName,
        linkedNoteUuid = null,
        heightDp = com.melanoxy.noteelus.core.notee.whiteboard.WHITEBOARD_DEFAULT_HEIGHT_DP,
        newline = nl,
    )
    val ins = insertBlockUnderCursor(text, min, block)
    val titleStart = ins.blockStartOffset + "```board ".length
    val titleEnd = titleStart + title.length
    return TextAndSelection(ins.newText, TextRange(titleStart, titleEnd))
}

fun TextAndSelection.insertLinkedWhiteboard(title: String, noteUuid: String): TextAndSelection {
    val min = selection.min.coerceIn(0, text.length)
    val nl = detectNewline(text)
    val block = com.melanoxy.noteelus.core.notee.formatNoteeBoardFence(
        isStandalone = false,
        title = title,
        storedFileName = null,
        linkedNoteUuid = noteUuid,
        heightDp = com.melanoxy.noteelus.core.notee.whiteboard.WHITEBOARD_DEFAULT_HEIGHT_DP,
        newline = nl,
    )
    val ins = insertBlockUnderCursor(text, min, block)
    val endPos = (ins.blockStartOffset + block.length).coerceIn(0, ins.newText.length)
    return TextAndSelection(ins.newText, TextRange(endPos, endPos))
}

// -----------------------------------------------------------------------------
// 3. insertField
// -----------------------------------------------------------------------------

fun TextAndSelection.insertField(label: String, baseName: String): TextAndSelection {
    val min = selection.min.coerceIn(0, text.length)
    val name = resolveFieldName(text, baseName)
    val directive = "::var[$label]{$name=}"
    val ins = insertBlockUnderCursor(text, min, directive)
    val eqPos = ins.newText.indexOf('=', ins.blockStartOffset) + 1
    return TextAndSelection(ins.newText, TextRange(eqPos, eqPos))
}

private fun findUsedFieldNames(text: String): Set<String> {
    val used = mutableSetOf<String>()
    var pos = 0
    while (pos < text.length) {
        val varIdx = text.indexOf("::var", pos)
        if (varIdx < 0) break
        val end = lineEnd(text, varIdx)
        val braceIdx = text.indexOf('{', varIdx)
        if (braceIdx in 0 until end) {
            var i = braceIdx + 1
            while (i < end && text[i].isWhitespace()) i++
            val nameStart = i
            while (i < end && text[i] != '=' && text[i] != '}' && !text[i].isWhitespace()) i++
            if (i < end && text[i] == '=') {
                val name = text.substring(nameStart, i).trim()
                if (name.isNotEmpty()) {
                    used.add(name.lowercase())
                }
            }
        }
        pos = nextLineStart(text, end)
    }
    return used
}

private fun resolveFieldName(text: String, baseName: String): String {
    val used = findUsedFieldNames(text)
    if (baseName.lowercase() !in used) return baseName
    var num = 2
    while (true) {
        val candidate = "$baseName$num"
        if (candidate.lowercase() !in used) return candidate
        num++
    }
}

// -----------------------------------------------------------------------------
// 5. toggleDetailsSection
// -----------------------------------------------------------------------------

fun TextAndSelection.toggleDetailsSection(title: String): TextAndSelection {
    val min = selection.min.coerceIn(0, text.length)
    val max = selection.max.coerceIn(0, text.length)
    val nl = detectNewline(text)

    // Removal only from the opening or the closing line
    val curLineStart = lineStart(text, min)
    val curLineEnd = lineEnd(text, min)
    val curLine = text.substring(curLineStart, curLineEnd)
    val isOpener = curLine.startsWith(":::details")
    val isCloser = curLine.startsWith(":::") && !curLine.startsWith(":::details")

    if (isOpener || isCloser) {
        val detailsRemoval = tryRemoveDetailsSection(text, min)
        if (detailsRemoval != null) return detailsRemoval
    }

    val opener = ":::details[$title]"
    val closer = ":::"

    if (!selection.collapsed) {
        val effectiveMax = if (min < max && max > 0 && lineStart(text, max) == max) max - 1 else max
        val selStartLine = lineStart(text, min)
        val selEndLine = lineEnd(text, effectiveMax)
        val content = text.substring(selStartLine, selEndLine)
        val replacement = "$opener$nl$content$nl$closer"
        val prefix = text.substring(0, selStartLine)
        val suffix = text.substring(selEndLine)
        val newText = prefix + replacement + suffix
        val contentStart = selStartLine + opener.length + nl.length
        val contentEnd = contentStart + content.length
        return TextAndSelection(newText, TextRange(contentStart, contentEnd))
    }

    // Collapsed cursor
    val block = "$opener$nl$nl$closer"
    val ins = insertBlockUnderCursor(text, min, block)
    val cursor = ins.blockStartOffset + opener.length + nl.length
    return TextAndSelection(ins.newText, TextRange(cursor, cursor))
}

private fun tryRemoveDetailsSection(text: String, min: Int): TextAndSelection? {
    val curLineStart = lineStart(text, min)
    val curLineEnd = lineEnd(text, min)
    val line = text.substring(curLineStart, curLineEnd)

    val openerStart: Int
    val openerEnd: Int
    val closerStart: Int
    val closerEnd: Int

    when {
        line.startsWith(":::details") -> {
            openerStart = curLineStart
            openerEnd = nextLineStart(text, curLineEnd)
            val cl = findMatchingCloser(text, openerEnd) ?: return null
            closerStart = cl
            closerEnd = lineEnd(text, cl)
        }
        line.startsWith(":::") -> {
            closerStart = curLineStart
            closerEnd = curLineEnd
            val op = findMatchingOpener(text, curLineStart) ?: return null
            openerStart = op
            openerEnd = nextLineStart(text, lineEnd(text, op))
        }
        else -> return null
    }

    val hasContent = openerEnd < closerStart
    val contentText = if (hasContent) {
        val raw = text.substring(openerEnd, closerStart)
        if (raw.endsWith("\r\n")) raw.removeSuffix("\r\n")
        else if (raw.endsWith("\n")) raw.removeSuffix("\n")
        else raw
    } else {
        ""
    }

    val prefix = text.substring(0, openerStart)
    val suffix = text.substring(closerEnd)
    val restored = prefix + contentText + suffix
    val curPos = openerStart.coerceIn(0, restored.length)
    return TextAndSelection(restored, TextRange(curPos, curPos))
}

private fun findMatchingCloser(text: String, from: Int): Int? {
    var depth = 0
    var pos = from
    while (pos < text.length) {
        val lStart = lineStart(text, pos)
        val lEnd = lineEnd(text, pos)
        val l = text.substring(lStart, lEnd)
        if (l.startsWith(":::details")) {
            depth++
        } else if (l.startsWith(":::") && !l.startsWith(":::details")) {
            if (depth == 0) {
                return lStart
            }
            depth--
        }
        pos = nextLineStart(text, lEnd)
    }
    return null
}

private fun findMatchingOpener(text: String, from: Int): Int? {
    var depth = 0
    var pos = from
    while (pos > 0) {
        val prevLineEnd = if (pos > 1 && text[pos - 1] == '\n' && text[pos - 2] == '\r') pos - 2 else pos - 1
        val lStart = lineStart(text, prevLineEnd)
        val lEnd = lineEnd(text, prevLineEnd)
        val l = text.substring(lStart, lEnd)
        if (l.startsWith(":::") && !l.startsWith(":::details")) {
            depth++
        } else if (l.startsWith(":::details")) {
            if (depth == 0) {
                return lStart
            }
            depth--
        }
        pos = lStart
    }
    return null
}

// -----------------------------------------------------------------------------
// 6. insertTableOrRow
// -----------------------------------------------------------------------------

fun TextAndSelection.insertTableOrRow(column1: String, column2: String): TextAndSelection {
    val min = selection.min.coerceIn(0, text.length)
    val nl = detectNewline(text)

    // Check if cursor is inside a table
    val tableInfo = findTableAt(text, min)
    if (tableInfo != null) {
        val emptyRow = "|" + "  |".repeat(tableInfo.columnCount)
        val curLineEnd = lineEnd(text, min)

        // When on header row, insert after delimiter row, never between header and delimiter
        val nextStart = nextLineStart(text, curLineEnd)
        val insertAfterEnd = if (nextStart < text.length &&
            isDelimiterRow(text.substring(nextStart, lineEnd(text, nextStart))) > 0
        ) {
            lineEnd(text, nextStart)
        } else {
            curLineEnd
        }

        val afterStart = nextLineStart(text, insertAfterEnd)
        val newText = if (afterStart < text.length) {
            text.substring(0, afterStart) + emptyRow + nl + text.substring(afterStart)
        } else {
            text.substring(0, insertAfterEnd) + nl + emptyRow
        }
        val cursor = if (afterStart < text.length) afterStart + 2 else insertAfterEnd + nl.length + 2
        return TextAndSelection(newText, TextRange(cursor, cursor))
    }

    // Outside a table: insert 2-column table with 1 empty row under cursor's line
    val table = "| $column1 | $column2 |$nl" +
        "|---|---|$nl" +
        "|  |  |"
    val ins = insertBlockUnderCursor(text, min, table)
    val col1Start = ins.blockStartOffset + 2
    val col1End = col1Start + column1.length
    return TextAndSelection(ins.newText, TextRange(col1Start, col1End))
}

private data class TableAt(val columnCount: Int)

private fun findTableAt(text: String, offset: Int): TableAt? {
    val curLineStart = lineStart(text, offset)
    val curLineEnd = lineEnd(text, offset)
    val curLine = text.substring(curLineStart, curLineEnd)

    if (!curLine.contains('|')) return null

    // Check if current line is a delimiter row
    val curDelim = isDelimiterRow(curLine)
    if (curDelim > 0) return TableAt(curDelim)

    // Check if next line is a delimiter row (so current line is header)
    val nextStart = nextLineStart(text, curLineEnd)
    if (nextStart < text.length) {
        val nextEnd = lineEnd(text, nextStart)
        val nextDelim = isDelimiterRow(text.substring(nextStart, nextEnd))
        if (nextDelim > 0) return TableAt(nextDelim)
    }

    // Scan upwards for delimiter row
    var pos = curLineStart
    while (pos > 0) {
        val prevLineEnd = if (pos > 1 && text[pos - 1] == '\n' && text[pos - 2] == '\r') pos - 2 else pos - 1
        val lStart = lineStart(text, prevLineEnd)
        val lEnd = lineEnd(text, prevLineEnd)
        val line = text.substring(lStart, lEnd)
        if (line.isEmpty() || !line.contains('|')) break
        val delim = isDelimiterRow(line)
        if (delim > 0) return TableAt(delim)
        pos = lStart
    }

    return null
}

private fun isDelimiterRow(line: String): Int {
    val trimmed = line.trim()
    if (!trimmed.contains('|')) return 0
    val cells = splitTableCells(trimmed)
    if (cells.isEmpty()) return 0
    val allDelim = cells.all { cell ->
        val c = cell.trim()
        val dashes = c.filter { it == '-' || it == '—' || it == '–' }
        dashes.isNotEmpty() && c.all { it == '-' || it == '—' || it == '–' || it == ':' || it.isWhitespace() }
    }
    return if (allDelim) cells.size else 0
}

private fun splitTableCells(line: String): List<String> {
    var s = line.trim()
    if (s.startsWith('|')) s = s.substring(1)
    if (s.endsWith('|')) s = s.substring(0, s.length - 1)
    return s.split('|')
}

// -----------------------------------------------------------------------------
// Common Utilities
// -----------------------------------------------------------------------------

internal fun detectNewline(text: String): String =
    if (text.contains("\r\n")) "\r\n" else "\n"

private fun lineStart(text: String, offset: Int): Int {
    val idx = offset.coerceIn(0, text.length)
    var start = idx
    while (start > 0 && text[start - 1] != '\n' && text[start - 1] != '\r') {
        start--
    }
    return start
}

private fun lineEnd(text: String, offset: Int): Int {
    val idx = offset.coerceIn(0, text.length)
    var end = idx
    while (end < text.length && text[end] != '\n' && text[end] != '\r') {
        end++
    }
    return end
}

private fun nextLineStart(text: String, offset: Int): Int {
    val end = lineEnd(text, offset)
    if (end >= text.length) return text.length
    return if (text[end] == '\r' && end + 1 < text.length && text[end + 1] == '\n') {
        end + 2
    } else {
        end + 1
    }
}

private fun findWordAt(text: String, offset: Int): TextRange? {
    if (text.isEmpty()) return null
    val idx = offset.coerceIn(0, text.length)
    if (idx in text.indices && text[idx].isLetterOrDigit()) {
        var start = idx
        while (start > 0 && text[start - 1].isLetterOrDigit()) start--
        var end = idx
        while (end < text.length && text[end].isLetterOrDigit()) end++
        return TextRange(start, end)
    }
    if (idx > 0 && text[idx - 1].isLetterOrDigit()) {
        var start = idx - 1
        while (start > 0 && text[start - 1].isLetterOrDigit()) start--
        return TextRange(start, idx)
    }
    return null
}

private data class BlockInsertion(
    val newText: String,
    val blockStartOffset: Int
)

private fun insertBlockUnderCursor(text: String, cursorOffset: Int, blockContent: String): BlockInsertion {
    val nl = detectNewline(text)
    val curLineStart = lineStart(text, cursorOffset)
    val curLineEnd = lineEnd(text, cursorOffset)
    val isCurLineEmpty = curLineStart == curLineEnd

    if (isCurLineEmpty) {
        val prefix = text.substring(0, curLineStart)
        val suffix = text.substring(curLineEnd)
        val newText = prefix + blockContent + suffix
        return BlockInsertion(newText, curLineStart)
    }

    val nextStart = nextLineStart(text, curLineEnd)
    return if (nextStart < text.length) {
        val prefix = text.substring(0, nextStart)
        val suffix = text.substring(nextStart)
        val newText = prefix + blockContent + nl + suffix
        BlockInsertion(newText, nextStart)
    } else {
        val prefix = text.substring(0, curLineEnd)
        val newText = prefix + nl + blockContent
        BlockInsertion(newText, prefix.length + nl.length)
    }
}
