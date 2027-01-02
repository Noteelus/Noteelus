package com.melanoxy.noteelus.core.notee

import com.melanoxy.noteelus.core.notee.format.PENDING_IMPORT_PREFIX

// Visual metadata and non-destructive folds for tables in the raw editor:
// - Background colour tags (`{bg=...}`) fold away while cell tints paint the background behind text.
// - Web URLs and image/file targets inside Markdown links/embeds (`[label](target)` / `![alt](target)`)
//   fold to `(…)` inside table cells when the label/alt is non-empty.
// - Checkbox cells (`[ ]` / `[x]` / `[X]`) expose bounds for subtle pill drawing without altering text.

data class NoteeEditorTableCellVisual(
    val start: Int,          // note offset immediately after opening '|'
    val end: Int,            // note offset immediately before closing '|'
    val background: NoteeColor?,
    val checkbox: Boolean?,  // false = [ ], true = [x]/[X], null otherwise
    val checkboxStart: Int = -1, // note offset of '[' when checkbox != null
)

data class NoteeEditorTableRowVisual(
    val lineStart: Int,
    val lineEnd: Int,
    val isHeader: Boolean,
    val isDelimiter: Boolean,
    val bodyRowIndex: Int, // -1 for header/delimiter, 0..N-1 for body rows
    val cells: List<NoteeEditorTableCellVisual>,
)

data class NoteeEditorTableVisual(
    val start: Int,
    val end: Int,
    val rows: List<NoteeEditorTableRowVisual>,
)

fun noteeEditorTableVisualsOf(text: String): List<NoteeEditorTableVisual> {
    if ('|' !in text) return emptyList()
    val tables = noteeEditorTablesOf(text)
    if (tables.isEmpty()) return emptyList()
    val lines = EditorLines(text)
    val result = ArrayList<NoteeEditorTableVisual>(tables.size)
    var lineCursor = 0
    for (table in tables) {
        while (lineCursor < lines.count && lines.start(lineCursor) < table.start) lineCursor++
        if (lineCursor >= lines.count || lines.start(lineCursor) != table.start) continue
        val rows = ArrayList<NoteeEditorTableRowVisual>()
        var tableLineIdx = 0
        var l = lineCursor
        while (l < lines.count && lines.end(l) <= table.end) {
            val lineStart = lines.start(l)
            val lineEnd = lines.end(l)
            val isHeader = tableLineIdx == 0
            val isDelimiter = tableLineIdx == 1
            val bodyRowIndex = if (tableLineIdx >= 2) tableLineIdx - 2 else -1
            val cuts = closedTableRowCells(text, lineStart, lineEnd)
            if (cuts != null) {
                val cells = ArrayList<NoteeEditorTableCellVisual>(cuts.size)
                for ((cStart, cEnd) in cuts) {
                    val absStart = lineStart + cStart
                    val absEnd = lineStart + cEnd
                    if (isDelimiter) {
                        cells += NoteeEditorTableCellVisual(absStart, absEnd, background = null, checkbox = null)
                    } else {
                        val textStart = trimSpacesStart(text, absStart, absEnd)
                        val textEnd = trimSpacesEnd(text, textStart, absEnd)
                        val settings = noteeCellSettingsOf(text, textStart, textEnd, isHeader = isHeader)
                        val contentEnd = if (settings != null) trimSpacesEnd(text, textStart, settings.start) else textEnd
                        var checkbox: Boolean? = null
                        var checkboxStart = -1
                        if (contentEnd - textStart == 3 && text[textStart] == '[' && text[textStart + 2] == ']') {
                            when (text[textStart + 1]) {
                                ' ' -> { checkbox = false; checkboxStart = textStart }
                                'x', 'X' -> { checkbox = true; checkboxStart = textStart }
                            }
                        }
                        cells += NoteeEditorTableCellVisual(
                            start = absStart,
                            end = absEnd,
                            background = settings?.background,
                            checkbox = checkbox,
                            checkboxStart = checkboxStart,
                        )
                    }
                }
                rows += NoteeEditorTableRowVisual(
                    lineStart = lineStart,
                    lineEnd = lineEnd,
                    isHeader = isHeader,
                    isDelimiter = isDelimiter,
                    bodyRowIndex = bodyRowIndex,
                    cells = cells,
                )
            }
            tableLineIdx++
            l++
        }
        if (rows.isNotEmpty()) {
            result += NoteeEditorTableVisual(table.start, table.end, rows)
        }
        lineCursor = l
    }
    return result
}

fun noteeTableDecorFoldsOf(text: String): List<NoteeFold> {
    if ('|' !in text) return emptyList()
    val tables = noteeEditorTablesOf(text)
    if (tables.isEmpty()) return emptyList()
    val lines = EditorLines(text)
    val folds = ArrayList<NoteeFold>()
    var lineCursor = 0
    for (table in tables) {
        while (lineCursor < lines.count && lines.start(lineCursor) < table.start) lineCursor++
        if (lineCursor >= lines.count || lines.start(lineCursor) != table.start) continue
        var tableLineIdx = 0
        var l = lineCursor
        while (l < lines.count && lines.end(l) <= table.end) {
            if (tableLineIdx != 1) {
                val lineStart = lines.start(l)
                val lineEnd = lines.end(l)
                val cuts = closedTableRowCells(text, lineStart, lineEnd)
                if (cuts != null) {
                    for ((cStart, cEnd) in cuts) {
                        val absStart = lineStart + cStart
                        val absEnd = lineStart + cEnd
                        val textStart = trimSpacesStart(text, absStart, absEnd)
                        val textEnd = trimSpacesEnd(text, textStart, absEnd)
                        val settings = noteeCellSettingsOf(text, textStart, textEnd, isHeader = (tableLineIdx == 0))
                        val bgFold = if (settings != null && (settings.background != null || settings.widthDp != null || settings.heightDp != null) && !settings.hasIgnoredKeys) {
                            var foldStart = settings.start
                            if (settings.start > textStart) {
                                while (foldStart > textStart && text[foldStart - 1] == ' ') foldStart--
                            }
                            NoteeFold(
                                start = foldStart,
                                end = settings.end,
                                shown = "",
                                idStart = settings.start,
                                idEnd = settings.end,
                                areaStart = foldStart,
                                kind = NoteeFoldKind.TableBg,
                            )
                        } else null
                        val contentEnd = bgFold?.start ?: textEnd
                        collectTableTargetFolds(text, textStart, contentEnd, folds)
                        if (bgFold != null) folds += bgFold
                    }
                }
            }
            tableLineIdx++
            l++
        }
        lineCursor = l
    }
    return folds
}

// Compresses stored-UUID file/image embeds that live inside non-delimiter table rows (with non-empty
// alt/label text) to `(…)`, preserving the original human filename as a hover tooltip while keeping
// `kind = Identifier` so click-to-unfold, double-click copy, and the UUID guard work unchanged.
fun noteeCompactTableIdentifierFolds(text: String, idFolds: List<NoteeFold>): List<NoteeFold> {
    if (idFolds.isEmpty() || '|' !in text) return idFolds
    val tables = noteeEditorTablesOf(text)
    if (tables.isEmpty()) return idFolds
    val lines = EditorLines(text)
    val rowRanges = ArrayList<IntRange>()
    var lineCursor = 0
    for (table in tables) {
        while (lineCursor < lines.count && lines.start(lineCursor) < table.start) lineCursor++
        if (lineCursor >= lines.count || lines.start(lineCursor) != table.start) continue
        var tableLineIdx = 0
        var l = lineCursor
        while (l < lines.count && lines.end(l) <= table.end) {
            if (tableLineIdx != 1) {
                rowRanges += lines.start(l)..lines.end(l)
            }
            tableLineIdx++
            l++
        }
        lineCursor = l
    }
    if (rowRanges.isEmpty()) return idFolds
    var rangeIdx = 0
    var changed = false
    val out = ArrayList<NoteeFold>(idFolds.size)
    for (fold in idFolds) {
        while (rangeIdx < rowRanges.size && rowRanges[rangeIdx].last < fold.start) rangeIdx++
        val row = rowRanges.getOrNull(rangeIdx)
        val inTableRow = row != null && fold.start in row.first..row.last && fold.end <= row.last
        val isFileFold = fold.start >= 2 && fold.start < text.length && text[fold.start] == '(' && text[fold.start - 1] == ']'
        if (inTableRow && isFileFold && row != null && hasNonEmptyBracketLabel(text, row.first, fold.start - 1)) {
            val tip = fold.shown.removePrefix("(").removeSuffix(")").takeIf { it.isNotEmpty() }
            out += fold.copy(shown = "(…)", tooltip = tip)
            changed = true
        } else {
            out += fold
        }
    }
    return if (changed) out else idFolds
}

private fun hasNonEmptyBracketLabel(text: String, lineStart: Int, closeBracket: Int): Boolean {
    var depth = 0
    var i = closeBracket - 1
    while (i >= lineStart) {
        val ch = text[i]
        val escaped = i > lineStart && text[i - 1] == '\\'
        if (!escaped) {
            if (ch == ']') {
                depth++
            } else if (ch == '[') {
                if (depth == 0) return closeBracket > i + 1
                depth--
            }
        }
        i--
    }
    return false
}

private fun closedTableRowCells(text: String, lineStart: Int, lineEnd: Int): List<Pair<Int, Int>>? {
    if (lineStart >= lineEnd || text[lineStart] != '|') return null
    val cuts = noteeTableLineCells(text, lineStart, lineEnd)
    if (cuts.isEmpty() || cuts.first().first != 1) return null
    val lineLen = lineEnd - lineStart
    val lastEnd = cuts.last().second
    if (lastEnd >= lineLen || text[lineStart + lastEnd] != '|') return null
    for (i in lastEnd + 1 until lineLen) {
        val ch = text[lineStart + i]
        if (!ch.isNoteeSpace() || ch == '\t') return null
    }
    return cuts
}

private fun trimSpacesStart(text: String, start: Int, end: Int): Int {
    var i = start
    while (i < end && text[i].isNoteeSpace()) i++
    return i
}

private fun trimSpacesEnd(text: String, start: Int, end: Int): Int {
    var i = end
    while (i > start && text[i - 1].isNoteeSpace()) i--
    return i
}

private fun collectTableTargetFolds(text: String, from: Int, to: Int, folds: MutableList<NoteeFold>) {
    var p = from
    while (p < to) {
        val ch = text[p]
        if (ch == '\\') {
            p += 2
            continue
        }
        if (ch == '`') {
            var e = p + 1
            while (e < to && text[e] != '`') e++
            p = if (e < to) e + 1 else to
            continue
        }
        if (ch == '[') {
            val closeBracket = findMatchingLinkBracket(text, p, to)
            if (closeBracket > p + 1 && closeBracket + 1 < to && text[closeBracket + 1] == '(') {
                val targetStart = closeBracket + 2
                val closeParen = findLinkClosingParen(text, targetStart, to)
                if (closeParen - targetStart > 1 &&
                    !hasQuoteOrWhitespace(text, targetStart, closeParen) &&
                    !isStoredUuidOrPendingTarget(text, targetStart, closeParen)
                ) {
                    folds += NoteeFold(
                        start = closeBracket + 1,
                        end = closeParen + 1,
                        shown = "(…)",
                        idStart = targetStart,
                        idEnd = closeParen,
                        areaStart = closeBracket + 1,
                        kind = NoteeFoldKind.TableUrl,
                    )
                    p = closeParen + 1
                    continue
                }
            }
        }
        p++
    }
}

private fun findMatchingLinkBracket(text: String, open: Int, to: Int): Int {
    var i = open + 1
    while (i < to) {
        val ch = text[i]
        if (ch == '\\') {
            i += 2
            continue
        }
        if (ch == '[') return -1
        if (ch == ']') return i
        i++
    }
    return -1
}

private fun findLinkClosingParen(text: String, start: Int, to: Int): Int {
    var depth = 0
    var i = start
    while (i < to) {
        val ch = text[i]
        if (ch.isWhitespace() || ch == '"') return -1
        if (ch == '(') {
            depth++
        } else if (ch == ')') {
            if (depth == 0) return i
            depth--
        }
        i++
    }
    return -1
}

private fun hasQuoteOrWhitespace(text: String, start: Int, end: Int): Boolean {
    for (i in start until end) {
        val ch = text[i]
        if (ch.isWhitespace() || ch == '"') return true
    }
    return false
}

// Stored UUID targets (`<uuid>`, `<uuid>.<ext>`, or `~pending-import-<id>[.<ext>]`) are owned by
// `noteeFoldsOf` and compacted separately by `noteeCompactTableIdentifierFolds`, so they remain
// visible when "Afficher les identifiants" is enabled.
private fun isStoredUuidOrPendingTarget(text: String, start: Int, end: Int): Boolean {
    if (text.startsWith(PENDING_IMPORT_PREFIX, start)) {
        var digitEnd = start + PENDING_IMPORT_PREFIX.length
        while (digitEnd < end && text[digitEnd] in '0'..'9') digitEnd++
        if (digitEnd > start + PENDING_IMPORT_PREFIX.length) {
            if (digitEnd == end) return true
            if (text[digitEnd] == '.' && end - digitEnd in 2..17) {
                var ok = true
                for (i in digitEnd + 1 until end) {
                    val c = text[i]
                    if (!(c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9')) { ok = false; break }
                }
                if (ok) return true
            }
        }
    }
    val len = end - start
    if (len < 36) return false
    if (!isNoteeUuid(text.substring(start, start + 36))) return false
    if (len == 36) return true
    if (text[start + 36] != '.') return false
    val extLen = len - 37
    if (extLen !in 1..10) return false
    for (i in start + 37 until end) if (!text[i].isLetterOrDigit()) return false
    return true
}
