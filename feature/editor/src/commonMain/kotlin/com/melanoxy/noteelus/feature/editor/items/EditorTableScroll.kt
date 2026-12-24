package com.melanoxy.noteelus.feature.editor.items

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.notee.NoteeShownText
import com.melanoxy.noteelus.core.notee.NoteeWideTable
import kotlin.math.abs

// A table wider than the editor is shown cut to its width and scrolls sideways by columns, as a line
// too long scrolls in a terminal: the editor is one text field, whose lines cannot move on their own.
// The wheel with ⇧, or two fingers sideways on a trackpad, over the table; a finger dragged sideways
// over it on a phone. The rest of the note is not moved, and the line numbers stay

// How many columns one step of a wheel scrolls
private const val COLUMNS_PER_WHEEL_STEP = 3f

// What the scroll needs, as the editor was last composed: the width of a column, the table cut to
// the width under a point of the text (null when there is none), and what scrolls it. Plain fields,
// set at each composition: nothing is composed for them
internal class EditorTableScrollInput {
    var columnWidth = 0f
    var tableAt: (y: Float) -> NoteeWideTable? = { null }
    var onScroll: (table: NoteeWideTable, columns: Float) -> Unit = { _, _ -> }
}

internal fun Modifier.editorTableScroll(input: EditorTableScrollInput): Modifier {
    val currentTableAt = { y: Float -> input.tableAt(y) }
    val currentOnScroll = { table: NoteeWideTable, columns: Float -> input.onScroll(table, columns) }
    return this
        // The wheel and the trackpad: a move more sideways than up or down, or any with ⇧, is the
        // table's, and the editor does not scroll up or down with it
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.type != PointerEventType.Scroll) continue
                    val change = event.changes.firstOrNull() ?: continue
                    if (change.isConsumed) continue
                    val delta = change.scrollDelta
                    val isShift = event.keyboardModifiers.isShiftPressed
                    val sideways = when {
                        abs(delta.x) > abs(delta.y) -> delta.x
                        isShift -> if (delta.x != 0f) delta.x else delta.y
                        else -> 0f
                    }
                    if (sideways == 0f) continue
                    val table = currentTableAt(change.position.y) ?: continue
                    currentOnScroll(table, sideways * COLUMNS_PER_WHEEL_STEP)
                    change.consume()
                }
            }
        }
        // A finger: once it has gone further sideways than up or down, before a long press, the
        // drag is the table's. Up or down, a tap or a long press stay the editor's
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                if (down.type != PointerType.Touch) return@awaitEachGesture
                val table = currentTableAt(down.position.y) ?: return@awaitEachGesture
                var latest = table
                var moved = Offset.Zero
                var isDragging = false
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    if (!isDragging && change.isConsumed) break
                    val step = change.positionChange()
                    moved += step
                    if (!isDragging) {
                        if (change.uptimeMillis - down.uptimeMillis > viewConfiguration.longPressTimeoutMillis) break
                        if (abs(moved.y) > viewConfiguration.touchSlop && abs(moved.y) >= abs(moved.x)) break
                        if (abs(moved.x) > viewConfiguration.touchSlop && abs(moved.x) > abs(moved.y)) isDragging = true
                    }
                    if (isDragging) {
                        // The table as it is now, scrolled by the steps before
                        latest = currentTableAt(down.position.y)?.takeIf { it.rank == latest.rank } ?: latest
                        if (input.columnWidth > 0f) currentOnScroll(latest, -step.x / input.columnWidth)
                        change.consume()
                    }
                }
            }
        }
}

// The table cut to the editor's width under this point of the text, from the layout of the text shown
internal fun wideTableAt(layout: TextLayoutResult?, shown: NoteeShownText?, tables: List<NoteeWideTable>, y: Float): NoteeWideTable? {
    if (layout == null || tables.isEmpty() || layout.lineCount == 0) return null
    if (y < 0f || y > layout.size.height) return null
    val line = layout.getLineForVerticalPosition(y)
    val start = layout.getLineStart(line)
    val offset = shown?.toNote(start) ?: start
    return tables.firstOrNull { offset >= it.start && offset <= it.end }
}

// The edges of a table cut to the editor's width: a fade where more of it is on that side, and a thin
// bar under its last line, the part shown of its width lit. left is where the text starts. The fade
// is the background of each line, the caret's line its own, inside its outline
internal fun DrawScope.drawWideTableEdges(
    layout: TextLayoutResult,
    shown: NoteeShownText?,
    table: NoteeWideTable,
    left: Float,
    columnWidth: Float,
    background: Color,
    bar: Color,
    currentLine: Int,
    currentBackground: Color,
) {
    val length = layout.layoutInput.text.length
    val first = layout.getLineForOffset((shown?.toShown(table.start) ?: table.start).coerceIn(0, length))
    val last = layout.getLineForOffset((shown?.toShown(table.end) ?: table.end).coerceIn(0, length))
    val bottom = layout.getLineBottom(last)
    val right = left + table.columns * columnWidth
    val fade = 2.5f * columnWidth
    for (line in first..last) {
        val isCurrent = line == currentLine
        val colour = if (isCurrent) currentBackground else background
        val inset = if (isCurrent) 1f else 0f
        val top = layout.getLineTop(line) + inset
        val height = layout.getLineBottom(line) - inset - top
        if (table.scroll > 0) drawRect(
            Brush.horizontalGradient(listOf(colour, colour.copy(alpha = 0f)), startX = left + inset, endX = left + fade),
            topLeft = Offset(left + inset, top),
            size = Size(fade - inset, height),
        )
        if (table.scroll < table.maxScroll) drawRect(
            Brush.horizontalGradient(listOf(colour.copy(alpha = 0f), colour), startX = right - fade, endX = right + 1f),
            topLeft = Offset(right - fade, top),
            size = Size(fade + 1f, height),
        )
    }
    // The bar, at the foot of the last line
    val height = 2.dp.toPx()
    val y = bottom - height
    val width = right - left
    drawRoundRect(bar.copy(alpha = bar.alpha * 0.25f), Offset(left, y), Size(width, height), CornerRadius(height / 2))
    val thumbWidth = (width * table.columns / table.width).coerceAtLeast(height * 4)
    val thumbStart = left + (width - thumbWidth) * table.scroll / table.maxScroll.coerceAtLeast(1)
    drawRoundRect(bar, Offset(thumbStart, y), Size(thumbWidth, height), CornerRadius(height / 2))
}
