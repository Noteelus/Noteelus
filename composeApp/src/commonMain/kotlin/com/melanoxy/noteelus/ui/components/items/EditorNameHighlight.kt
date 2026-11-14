package com.melanoxy.noteelus.ui.components.items

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.notee.NoteeDefinedName
import com.melanoxy.noteelus.notee.NoteeNameOccurrence
import com.melanoxy.noteelus.notee.NoteeNameToken
import com.melanoxy.noteelus.notee.NoteeShownText
import com.melanoxy.noteelus.notee.noteeNameAt
import com.melanoxy.noteelus.notee.noteeNameOccurrences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class HighlightedOccurrences(
    val text: String,
    val token: NoteeNameToken,
    val occurrences: List<NoteeNameOccurrence>,
)

// Holds and draws the occurrences of the defined name under the caret in the raw editor.
// The state is read only in the draw phase so that moving the caret or typing in prose never
// recomposes the editor field
// The colour the name under the caret is lit with: the text's
internal var NAME_HIGHLIGHT_TINT: (com.melanoxy.noteelus.ui.theme.NoteeColors) -> Color = { it.text }

// How strongly the name under the caret is lit where it is used, and where it is defined
private const val NAME_USE_ALPHA_DARK = 0.14f
private const val NAME_USE_ALPHA_LIGHT = 0.09f
private const val NAME_DEF_ALPHA_DARK = 0.24f
private const val NAME_DEF_ALPHA_LIGHT = 0.16f

internal class EditorNameHighlight {
    private val state = mutableStateOf<HighlightedOccurrences?>(null)
    private var current: HighlightedOccurrences? = null

    private var lastText: String = ""
    private var lastSelection: TextRange = TextRange.Zero
    private var lastFocused: Boolean = false

    private var cachedNamesText: String? = null
    private var cachedNames: List<NoteeDefinedName>? = null
    private var job: Job? = null

    private fun setHighlight(next: HighlightedOccurrences?) {
        if (current === next) return
        current = next
        state.value = next
    }

    private fun clear() {
        job?.cancel()
        job = null
        setHighlight(null)
    }

    fun update(
        value: TextFieldValue,
        isFocused: Boolean,
        namesOf: (suspend (String) -> List<NoteeDefinedName>)?,
        scope: CoroutineScope,
    ) {
        val text = value.text
        val selection = value.selection
        if (text === lastText && selection == lastSelection && isFocused == lastFocused) return
        lastText = text
        lastSelection = selection
        lastFocused = isFocused

        if (!isFocused || namesOf == null || !selection.collapsed) {
            clear()
            return
        }

        val token = noteeNameAt(text, selection.start)
        if (token == null) {
            clear()
            return
        }

        val held = current
        if (held != null && held.text == text && sameTarget(held.token, token)) {
            job?.cancel()
            job = null
            return
        }
        if (held != null && held.text != text) {
            setHighlight(null)
        }

        job?.cancel()
        val readyNames = if (cachedNamesText == text) cachedNames else null
        job = scope.launch(Dispatchers.Default) {
            val names = readyNames ?: namesOf(text)
            val occurrences = noteeNameOccurrences(text, token, names)
            withContext(Dispatchers.Main.immediate) {
                if (lastText == text && lastFocused && lastSelection.collapsed) {
                    cachedNamesText = text
                    cachedNames = names
                    val latestToken = noteeNameAt(text, lastSelection.start)
                    if (latestToken != null && sameTarget(latestToken, token)) {
                        setHighlight(
                            if (occurrences.isEmpty()) null
                            else HighlightedOccurrences(text, latestToken, occurrences),
                        )
                    }
                }
            }
        }
    }

    fun draw(
        scope: DrawScope,
        layout: TextLayoutResult,
        shown: NoteeShownText?,
        value: TextFieldValue,
        isFocused: Boolean,
        linePaddingPx: Float,
        tint: Color,
        isDark: Boolean,
    ) {
        val active = state.value?.takeIf {
            isFocused && value.selection.collapsed && it.text == value.text
        } ?: return
        val shownLength = layout.layoutInput.text.length
        if (shownLength == 0) return

        // A tint of the text's own colour, as an IDE lights a name: the accent's, which it was, merged
        // with the names, which the editor writes in a colour close to it (the owner, 14 November)
        val useFill = tint.copy(alpha = if (isDark) NAME_USE_ALPHA_DARK else NAME_USE_ALPHA_LIGHT)
        val defFill = tint.copy(alpha = if (isDark) NAME_DEF_ALPHA_DARK else NAME_DEF_ALPHA_LIGHT)
        val defUnderline = tint.copy(alpha = if (isDark) 0.55f else 0.45f)
        val radius = CornerRadius(4f, 4f)

        for (occ in active.occurrences) {
            if (occ.start >= occ.end || occ.start < 0 || occ.end > active.text.length) continue
            // Map by the first and last visible character of the range so folded parts, inline
            // results after the name, and table alignment padding spaces stay outside the highlight
            var first = occ.start
            if (shown != null) {
                while (first < occ.end && shown.isHidden(first)) first++
                if (first >= occ.end) continue
            }
            var last = occ.end - 1
            if (shown != null) {
                while (last > first && shown.isHidden(last)) last--
            }
            val shownStart = (shown?.startToShown(first) ?: first).coerceIn(0, shownLength)
            val shownEnd = ((shown?.startToShown(last) ?: last) + 1).coerceIn(0, shownLength)
            if (shownStart >= shownEnd) continue

            val startLine = layout.getLineForOffset(shownStart)
            val endLine = layout.getLineForOffset((shownEnd - 1).coerceAtLeast(shownStart))
            for (line in startLine..endLine) {
                val segStart = if (line == startLine) shownStart else layout.getLineStart(line)
                val segEnd = if (line == endLine) shownEnd else layout.getLineEnd(line, visibleEnd = true)
                if (segStart >= segEnd) continue
                val x1 = layout.getHorizontalPosition(segStart, usePrimaryDirection = true)
                val x2 = layout.getHorizontalPosition(segEnd, usePrimaryDirection = true)
                val left = (linePaddingPx + minOf(x1, x2)).coerceAtLeast(linePaddingPx)
                val right = (linePaddingPx + maxOf(x1, x2)).coerceAtMost(scope.size.width)
                if (right <= left) continue
                val top = layout.getLineTop(line)
                val bottom = layout.getLineBottom(line)
                if (bottom <= top) continue
                scope.drawRoundRect(
                    color = if (occ.isDefinition) defFill else useFill,
                    topLeft = Offset(left, top),
                    size = Size(right - left, bottom - top),
                    cornerRadius = radius,
                )
                if (occ.isDefinition) {
                    val y = bottom - 1f
                    scope.drawLine(
                        color = defUnderline,
                        start = Offset(left + 1f, y),
                        end = Offset((right - 1f).coerceAtLeast(left + 1f), y),
                        strokeWidth = 1.5f,
                    )
                }
            }
        }
    }

    private fun sameTarget(a: NoteeNameToken, b: NoteeNameToken): Boolean {
        if (!a.name.equals(b.name, ignoreCase = true)) return false
        val aIsCol = a.table != null || a.tableBlockStart >= 0
        val bIsCol = b.table != null || b.tableBlockStart >= 0
        if (aIsCol != bIsCol) return false
        if (!aIsCol) return true
        if (a.table != null && b.table != null) return a.table.equals(b.table, ignoreCase = true)
        return a.tableBlockStart >= 0 && a.tableBlockStart == b.tableBlockStart
    }
}
