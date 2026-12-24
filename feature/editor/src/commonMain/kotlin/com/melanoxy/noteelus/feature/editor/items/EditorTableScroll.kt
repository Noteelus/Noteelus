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
private const val COLUMNS_PER_WHEEL_STEP = 2f
private const val AXIS_LOCK_TIMEOUT_MS = 160L

// Locks a wheel/trackpad gesture onto either the horizontal table axis or the vertical note axis
// with hysteresis so minor diagonal wobble never bounces between the two scrollers.
internal class TableScrollAxisLock {
    enum class Axis { None, Horizontal, Vertical }
    data class ScrollDecision(val consume: Boolean, val sideways: Float)

    private var lockedAxis = Axis.None
    private var lastMs = Long.MIN_VALUE

    fun decide(
        deltaX: Float,
        deltaY: Float,
        isShift: Boolean,
        nowMs: Long,
        overWideTable: Boolean,
    ): ScrollDecision {
        if (isShift) {
            if (!overWideTable) {
                lockedAxis = Axis.None
                return ScrollDecision(consume = false, sideways = 0f)
            }
            lockedAxis = Axis.Horizontal
            lastMs = nowMs
            val sideways = if (deltaX != 0f) deltaX else deltaY
            return ScrollDecision(consume = sideways != 0f, sideways = sideways)
        }
        if (lastMs == Long.MIN_VALUE || nowMs - lastMs > AXIS_LOCK_TIMEOUT_MS) {
            lockedAxis = Axis.None
        }
        lastMs = nowMs
        val ax = abs(deltaX)
        val ay = abs(deltaY)
        return when (lockedAxis) {
            Axis.None -> {
                if (overWideTable && ax > 0.001f && ax > ay * 1.25f) {
                    lockedAxis = Axis.Horizontal
                    ScrollDecision(consume = true, sideways = deltaX)
                } else {
                    lockedAxis = Axis.Vertical
                    ScrollDecision(consume = false, sideways = 0f)
                }
            }
            Axis.Horizontal -> {
                if (!overWideTable) {
                    lockedAxis = Axis.None
                    ScrollDecision(consume = false, sideways = 0f)
                } else if (ay > 0.6f && ay > ax * 3f) {
                    lockedAxis = Axis.Vertical
                    ScrollDecision(consume = false, sideways = 0f)
                } else {
                    ScrollDecision(consume = true, sideways = deltaX)
                }
            }
            Axis.Vertical -> {
                if (overWideTable && ax > 0.6f && ax > ay * 3f) {
                    lockedAxis = Axis.Horizontal
                    ScrollDecision(consume = true, sideways = deltaX)
                } else {
                    ScrollDecision(consume = false, sideways = 0f)
                }
            }
        }
    }
}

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
        // The wheel and the trackpad: locked to one axis per gesture so diagonal wobble never
        // leaks between the table's horizontal scroll and the note's vertical scroll.
        .pointerInput(Unit) {
            val axisLock = TableScrollAxisLock()
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.type != PointerEventType.Scroll) continue
                    val change = event.changes.firstOrNull() ?: continue
                    if (change.isConsumed) continue
                    val delta = change.scrollDelta
                    val table = currentTableAt(change.position.y)
                    val decision = axisLock.decide(
                        deltaX = delta.x,
                        deltaY = delta.y,
                        isShift = event.keyboardModifiers.isShiftPressed,
                        nowMs = change.uptimeMillis,
                        overWideTable = table != null,
                    )
                    if (table != null && decision.sideways != 0f) {
                        currentOnScroll(table, decision.sideways * COLUMNS_PER_WHEEL_STEP)
                    }
                    if (decision.consume) change.consume()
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
    viewportBottom: Float? = null,
) {
    val length = layout.layoutInput.text.length
    val first = layout.getLineForOffset((shown?.toShown(table.start) ?: table.start).coerceIn(0, length))
    val last = layout.getLineForOffset((shown?.toShown(table.end) ?: table.end).coerceIn(0, length))
    val tableTop = layout.getLineTop(first)
    val bottom = layout.getLineBottom(last)
    val right = left + table.columns * columnWidth
    val fade = 2.5f * columnWidth
    val showLeft = table.scroll > 0
    val showRight = table.scroll < table.maxScroll

    if (showLeft || showRight) {
        val leftBgBrush = if (showLeft) {
            Brush.horizontalGradient(listOf(background, background.copy(alpha = 0f)), startX = left, endX = left + fade)
        } else null
        val rightBgBrush = if (showRight) {
            Brush.horizontalGradient(listOf(background.copy(alpha = 0f), background), startX = right - fade, endX = right + 1f)
        } else null

        fun drawBand(top: Float, bandBottom: Float, inset: Float, leftBrush: Brush?, rightBrush: Brush?) {
            val h = bandBottom - top
            if (h <= 0f) return
            if (leftBrush != null) drawRect(leftBrush, topLeft = Offset(left + inset, top), size = Size(fade - inset, h))
            if (rightBrush != null) drawRect(rightBrush, topLeft = Offset(right - fade, top), size = Size(fade + 1f, h))
        }

        if (currentLine in first..last) {
            val curTop = layout.getLineTop(currentLine)
            val curBottom = layout.getLineBottom(currentLine)
            drawBand(tableTop, curTop, 0f, leftBgBrush, rightBgBrush)
            val leftCurBrush = if (showLeft) {
                Brush.horizontalGradient(listOf(currentBackground, currentBackground.copy(alpha = 0f)), startX = left + 1f, endX = left + fade)
            } else null
            val rightCurBrush = if (showRight) {
                Brush.horizontalGradient(listOf(currentBackground.copy(alpha = 0f), currentBackground), startX = right - fade, endX = right + 1f)
            } else null
            drawBand(curTop + 1f, curBottom - 1f, 1f, leftCurBrush, rightCurBrush)
            drawBand(curBottom, bottom, 0f, leftBgBrush, rightBgBrush)
        } else {
            drawBand(tableTop, bottom, 0f, leftBgBrush, rightBgBrush)
        }
    }
    // The bar, at the foot of the last line or pinned to the viewport bottom for tall wide tables
    val height = 2.dp.toPx()
    val rawBarBottom = if (viewportBottom != null && bottom > viewportBottom && tableTop < viewportBottom - height * 4) {
        viewportBottom
    } else {
        bottom
    }
    val y = (rawBarBottom - height).coerceAtLeast(tableTop)
    val width = right - left
    drawRoundRect(bar.copy(alpha = bar.alpha * 0.25f), Offset(left, y), Size(width, height), CornerRadius(height / 2))
    val thumbWidth = (width * table.columns / table.width).coerceAtLeast(height * 4)
    val thumbStart = left + (width - thumbWidth) * table.scroll / table.maxScroll.coerceAtLeast(1)
    drawRoundRect(bar, Offset(thumbStart, y), Size(thumbWidth, height), CornerRadius(height / 2))
}
