package com.melanoxy.noteelus.feature.pane.items.noteeTable

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import com.melanoxy.noteelus.core.common.PlatformOs
import com.melanoxy.noteelus.core.common.getPlatform
import com.melanoxy.noteelus.core.common.isApple
import com.melanoxy.noteelus.core.notee.NoteeCellRect
import com.melanoxy.noteelus.core.notee.NoteeColor
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.menu.commandKeysName
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowBarToDown
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ClipboardPaste
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Cut
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Files
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Eraser
import kotlinx.coroutines.withTimeoutOrNull
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_table_clear
import com.melanoxy.noteelus.core.resources.composition_table_clear_keys
import com.melanoxy.noteelus.core.resources.composition_table_fill_down
import com.melanoxy.noteelus.core.resources.menu_text_copy
import com.melanoxy.noteelus.core.resources.menu_text_cut
import com.melanoxy.noteelus.core.resources.menu_text_paste
import org.jetbrains.compose.resources.stringResource

// Where the grid's columns and rows start, as it last laid them out, in its own pixels, each list
// ending where the grid ends. A point is read as a cell by them, and the selection is drawn on them.
// The header is the grid's first row
internal class GridLines {
    var columns = IntArray(1)
    var rows = IntArray(1)
    // Natural content heights (before custom row minHeight), indexed by grid row (0 = header, 1+r = body row r)
    var naturalRowHeights = IntArray(0)

    fun naturalRowHeightPx(row: Int): Int {
        val gridRow = row + 1
        return naturalRowHeights.getOrNull(gridRow) ?: 0
    }

    // The body cell under a point, or near it: a drag past the grid's edge reaches its last cell. The
    // header is no body cell: null over it, unless near, where it is the first row
    fun bodyCellAt(point: Offset, isNear: Boolean = false): Pair<Int, Int>? {
        val columnCount = columns.size - 1
        val rowCount = rows.size - 2 // the header is not a body row
        if (columnCount <= 0 || rowCount <= 0) return null
        val isInside = point.x >= 0 && point.x < columns.last() && point.y >= rows[1] && point.y < rows.last()
        if (!isNear && !isInside) return null
        val column = (columns.indexOfLast { it <= point.x }).coerceIn(0, columnCount - 1)
        val row = (rows.indexOfLast { it <= point.y } - 1).coerceIn(0, rowCount - 1)
        return row to column
    }
}

// The rectangle of cells the person selects: from the cell it started at, which keeps the focus,
// to the cell it reaches
internal data class CellSelection(val anchor: Pair<Int, Int>, val end: Pair<Int, Int>) {
    val rect get() = NoteeCellRect.between(anchor, end)
    val isOneCell get() = anchor == end

    // The same rectangle inside a table of this many rows and columns, null when its anchor left it
    fun within(rows: Int, columns: Int): CellSelection? =
        if (anchor.first >= rows || anchor.second >= columns) null
        else copy(end = end.first.coerceAtMost(rows - 1) to end.second.coerceAtMost(columns - 1))
}

// What starts and grows a selection on the grid. With a mouse, a drag that leaves its first cell,
// or a press with Shift, which reaches from the cell with the focus. With a finger, a long press
// selects its cell and a drag after it grows the selection: the drag alone scrolls the pane. Once
// selecting, the pointer's moves are taken, so that the text under it and the pane do not move. A
// right click outside the selection ends it
internal fun Modifier.cellSelection(
    lines: GridLines,
    isEnabled: Boolean,
    selection: () -> CellSelection?,
    focused: () -> Pair<Int, Int>?,
    onSelect: (CellSelection, isTouch: Boolean) -> Unit,
    onEnd: () -> Unit,
    onDragAway: () -> Unit,
    isResizing: () -> Boolean = { false },
): Modifier = if (!isEnabled) this else pointerInput(lines) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (down.isConsumed || isResizing()) return@awaitEachGesture
        val event = currentEvent
        val cell = lines.bodyCellAt(down.position)
        if (event.buttons.isSecondaryPressed) {
            if (cell == null || selection()?.rect?.contains(cell) != true) onEnd()
            return@awaitEachGesture
        }
        if (cell == null) return@awaitEachGesture
        val isTouch = down.type == PointerType.Touch
        var anchor = cell
        var isSelecting = false
        if (!isTouch && event.keyboardModifiers.isShiftPressed) {
            anchor = selection()?.anchor ?: focused()?.takeIf { it.first >= 0 } ?: cell
            onSelect(CellSelection(anchor, cell), false)
            down.consume()
            isSelecting = true
        } else if (isTouch) {
            // Preserve native text selection handles and Paste inside an actively focused cell.
            if (focused() == cell) return@awaitEachGesture
            // Null once the press stayed down and still for the long press's delay
            val isLetGo = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                    if (change == null || !change.pressed || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                }
                true
            }
            if (isLetGo != null) return@awaitEachGesture
            if (focused() == cell) return@awaitEachGesture
            // A long press inside the selection opens its menu over the whole of it. The finger's
            // lift is taken, or the cell would read it as a tap and end the selection
            if (selection()?.rect?.contains(cell) == true) {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()
                    if (!change.pressed) break
                }
                return@awaitEachGesture
            }
            onSelect(CellSelection(anchor, anchor), true)
            isSelecting = true
        }
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
                if (isSelecting) change.consume()
                break
            }
            val at = lines.bodyCellAt(change.position, isNear = true) ?: break
            if (at != anchor || isSelecting) {
                // The row's menu a long press opened goes once the drag reaches another cell
                if (at != anchor) onDragAway()
                if (!isSelecting || selection()?.end != at) onSelect(CellSelection(anchor, at), isTouch)
                isSelecting = true
            }
            if (isSelecting) change.consume()
        }
    }
}

// The selection over the cells, as a spreadsheet draws it: a tint of the accent and one outline
// around the whole rectangle, inside the grid's rounded edge. The outline follows a corner of the
// grid where it meets one, or the grid's cut would take a piece of it. Nothing is drawn without one
internal fun Modifier.cellSelectionDrawn(lines: GridLines, selection: () -> CellSelection?, accent: Color, width: Dp, corner: Dp): Modifier =
    drawWithContent {
        drawContent()
        val rect = selection()?.rect ?: return@drawWithContent
        if (rect.right + 1 >= lines.columns.size || rect.bottom + 2 >= lines.rows.size) return@drawWithContent
        val left = lines.columns[rect.left].toFloat()
        val right = lines.columns[rect.right + 1].toFloat()
        val top = lines.rows[rect.top + 1].toFloat()
        val bottom = lines.rows[rect.bottom + 2].toFloat()
        val stroke = width.toPx()
        drawRect(accent.copy(alpha = 0.12f), Offset(left, top), Size(right - left, bottom - top))
        // The header is the grid's top row, so only its bottom corners can be reached
        val isBottom = rect.bottom + 2 == lines.rows.lastIndex
        val round = CornerRadius((corner.toPx() - stroke / 2).coerceAtLeast(0f))
        val outline = RoundRect(
            left = left + stroke / 2, top = top + stroke / 2, right = right - stroke / 2, bottom = bottom - stroke / 2,
            bottomLeftCornerRadius = if (isBottom && rect.left == 0) round else CornerRadius.Zero,
            bottomRightCornerRadius = if (isBottom && rect.right + 1 == lines.columns.lastIndex) round else CornerRadius.Zero,
        )
        drawPath(Path().apply { addRoundRect(outline) }, accent, style = Stroke(stroke))
    }

// Cmd on the Mac and an iPad, where Ctrl+D deletes the next letter, Ctrl elsewhere, as for the format
// keys
internal fun KeyEvent.isCommandKey(letter: Key, os: PlatformOs = getPlatform().platformOs): Boolean {
    val withTheCommandKey = if (os.isApple) isMetaPressed && !isCtrlPressed else isCtrlPressed || isMetaPressed
    return key == letter && withTheCommandKey && !isShiftPressed && !isAltPressed
}

// Whether text pasted into a cell is cells: a spreadsheet's copy holds a tab or a line end
internal fun String.isCells() = any { it == '\t' || it == '\n' || it == '\r' }

// The keys that do nothing to a selection on their own, as Shift on its way to an arrow
internal val MODIFIER_KEYS = setOf(
    Key.ShiftLeft, Key.ShiftRight, Key.CtrlLeft, Key.CtrlRight, Key.MetaLeft, Key.MetaRight, Key.AltLeft, Key.AltRight,
)

// The entries of a selection's menu, above its row's
@Composable
internal fun cellSelectionMenuEntries(
    selection: CellSelection,
    onCopy: (NoteeCellRect) -> Unit,
    onCut: (NoteeCellRect) -> Unit,
    onPaste: (Pair<Int, Int>) -> Unit,
    onFillDown: (NoteeCellRect) -> Unit,
    onClear: (NoteeCellRect) -> Unit,
    colours: List<NoteeColor?>,
    onColour: (NoteeCellRect, NoteeColor?) -> Unit,
): List<NoteeMenuEntry> {
    val rect = selection.rect
    val clearKeys = if (getPlatform().platformOs.isApple) "⌫" else stringResource(Res.string.composition_table_clear_keys)
    return listOf(
        NoteeMenuEntry.Action(stringResource(Res.string.menu_text_copy), ActionbarIconPack.Files, commandKeysName('C')) { onCopy(rect) },
        NoteeMenuEntry.Action(stringResource(Res.string.menu_text_cut), ActionbarIconPack.Cut, commandKeysName('X')) { onCut(rect) },
        NoteeMenuEntry.Action(stringResource(Res.string.menu_text_paste), ActionbarIconPack.ClipboardPaste, commandKeysName('V')) {
            onPaste(rect.top to rect.left)
        },
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.composition_table_fill_down),
            icon = ActionbarIconPack.ArrowBarToDown,
            shortcut = commandKeysName('D'),
            isEnabled = rect.bottom > rect.top,
        ) { onFillDown(rect) },
        NoteeMenuEntry.Action(stringResource(Res.string.composition_table_clear), ToolbarIconPack.Eraser, clearKeys) { onClear(rect) },
        tableColourEntry(colours) { colour -> onColour(rect, colour) },
    )
}
