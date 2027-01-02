package com.melanoxy.noteelus.feature.editor.items.localai

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.core.notee.format.TextAndSelection
import com.melanoxy.noteelus.data.notes.repository.noteRepository.LocalCursorLocation
import com.melanoxy.noteelus.data.notes.repository.noteRepository.PaneEditLocation
import kotlin.math.abs

/**
 * Resolves the active source [TextRange] for Local AI actions in both WYSIWYG Pane mode and
 * raw-source Editor mode:
 *  1. Live [paneSelection] returned by `paneFocus()?.flushAndSelectionRange()` takes precedence.
 *  2. If Pane focus just dropped (e.g. a focusable toolbar menu opened), falls back to the last
 *     Pane cursor/selection recorded for the same [bufferId] while [lastPaneEdit] is still active.
 *  3. For draft notes (`noteId == null`), falls back to [lastPaneEdit]'s collapsed offset.
 *  4. Otherwise uses the raw editor's [editorSelection].
 */
internal fun resolveActiveSelectionRange(
    paneSelection: TextRange?,
    localCursor: LocalCursorLocation?,
    lastPaneEdit: PaneEditLocation?,
    bufferId: Long,
    editorSelection: TextRange,
    textLength: Int,
): TextRange {
    val safeLen = textLength.coerceAtLeast(0)
    fun clamp(range: TextRange): TextRange {
        val min = range.min.coerceIn(0, safeLen)
        val max = range.max.coerceIn(min, safeLen)
        return TextRange(min, max)
    }
    if (paneSelection != null) return clamp(paneSelection)
    val matchingPaneEdit = lastPaneEdit?.takeIf { it.bufferId == bufferId }
    if (matchingPaneEdit != null) {
        val paneCursor = localCursor?.takeIf { it.bufferId == bufferId && it.fromPane }
        if (paneCursor != null) {
            return clamp(TextRange(paneCursor.selectionStart, paneCursor.selectionEnd))
        }
        return clamp(TextRange(matchingPaneEdit.selectionStart, matchingPaneEdit.offset))
    }
    return clamp(editorSelection)
}

/**
 * Returns the inclusive source [IntRange] of the active non-blank selection, or the enclosing
 * paragraph around the caret when the selection is collapsed. Returns `null` when [text] is blank
 * or a non-collapsed selection contains only whitespace.
 */
internal fun currentRangeOrParagraph(text: String, selection: TextRange): IntRange? {
    if (text.isBlank()) return null
    val minSel = selection.min.coerceIn(0, text.length)
    val maxSel = selection.max.coerceIn(0, text.length)
    if (maxSel > minSel) {
        return if (text.substring(minSel, maxSel).isNotBlank()) minSel until maxSel else null
    }
    // If the caret sits on a blank line or past EOF, snap to the nearest preceding non-blank
    // character (or forward if only blank lines precede the caret, e.g. leading blank lines).
    var anchor = minSel
    fun isOnBlankLine(pos: Int): Boolean {
        val p = pos.coerceIn(0, text.length)
        var lineStart = p
        while (lineStart > 0 && text[lineStart - 1] != '\n' && text[lineStart - 1] != '\r') lineStart--
        var lineEnd = p
        while (lineEnd < text.length && text[lineEnd] != '\n' && text[lineEnd] != '\r') lineEnd++
        for (i in lineStart until lineEnd) {
            if (!text[i].isWhitespace()) return false
        }
        return true
    }
    if (anchor >= text.length || isOnBlankLine(anchor)) {
        var back = (anchor - 1).coerceAtMost(text.lastIndex)
        while (back >= 0 && text[back].isWhitespace()) back--
        if (back >= 0) {
            anchor = back
        } else {
            var fwd = anchor.coerceAtLeast(0)
            while (fwd < text.length && text[fwd].isWhitespace()) fwd++
            if (fwd < text.length) anchor = fwd
        }
    }
    fun isBlankLineBefore(idx: Int): Boolean {
        if (idx <= 0 || text[idx - 1] != '\n') return false
        var p = idx - 2
        if (p >= 0 && text[p] == '\r') p--
        while (p >= 0 && (text[p] == ' ' || text[p] == '\t')) p--
        return p < 0 || text[p] == '\n'
    }
    fun isBlankLineAt(idx: Int): Boolean {
        var p = idx
        if (p < text.length && text[p] == '\r') p++
        if (p >= text.length || text[p] != '\n') return false
        p++
        while (p < text.length && (text[p] == ' ' || text[p] == '\t')) p++
        if (p < text.length && text[p] == '\r') p++
        return p >= text.length || text[p] == '\n'
    }
    var start = anchor
    while (start > 0 && !isBlankLineBefore(start)) start--
    var end = anchor
    while (end < text.length && !isBlankLineAt(end)) end++
    val slice = text.substring(start, end)
    return if (slice.isNotBlank()) start until end else (0 until text.length)
}

/**
 * Verifies that [snippet] still occupies [originalRange] in [currentText], and if concurrent edits
 * shifted offsets while a Local AI dialog was open, relocates the occurrence of [snippet] whose
 * start index is closest to `originalRange.first`. Returns `null` when [snippet] is empty or no
 * longer present so callers never corrupt unrelated text.
 */
internal fun relocateSnippetRange(
    currentText: String,
    originalRange: IntRange,
    snippet: String,
): IntRange? {
    if (snippet.isEmpty()) return null
    val s = originalRange.first
    val e = originalRange.last + 1
    if (s >= 0 && e <= currentText.length && e - s == snippet.length &&
        currentText.regionMatches(s, snippet, 0, snippet.length)
    ) {
        return s until e
    }
    var bestIdx = -1
    var bestDist = Long.MAX_VALUE
    var searchFrom = 0
    while (searchFrom <= currentText.length - snippet.length) {
        val found = currentText.indexOf(snippet, searchFrom)
        if (found < 0) break
        val dist = abs(found.toLong() - originalRange.first.toLong())
        if (dist < bestDist) {
            bestDist = dist
            bestIdx = found
            if (dist == 0L) break
        }
        searchFrom = found + 1
    }
    return if (bestIdx >= 0) bestIdx until (bestIdx + snippet.length) else null
}

internal fun applySnippetReplacement(
    current: TextAndSelection,
    originalRange: IntRange,
    snippet: String,
    replacement: String,
): TextAndSelection {
    val target = relocateSnippetRange(current.text, originalRange, snippet) ?: return current
    val s = target.first
    val e = target.last + 1
    val next = current.text.substring(0, s) + replacement + current.text.substring(e)
    return TextAndSelection(next, TextRange(s + replacement.length))
}

internal fun applyBilingualInsertion(
    current: TextAndSelection,
    originalRange: IntRange,
    snippet: String,
    translated: String,
): TextAndSelection {
    val target = relocateSnippetRange(current.text, originalRange, snippet) ?: return current
    val e = target.last + 1
    val quoted = translated.lines().joinToString("\n") { "> $it" }
    val insertion = "\n$quoted"
    val next = current.text.substring(0, e) + insertion + current.text.substring(e)
    return TextAndSelection(next, TextRange(e + insertion.length))
}

internal fun applyInsertBelow(
    current: TextAndSelection,
    originalRange: IntRange,
    snippet: String,
    generated: String,
): TextAndSelection {
    val target = relocateSnippetRange(current.text, originalRange, snippet) ?: return current
    val e = target.last + 1
    val insertion = "\n\n$generated"
    val next = current.text.substring(0, e) + insertion + current.text.substring(e)
    return TextAndSelection(next, TextRange(e + insertion.length))
}
