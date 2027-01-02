package com.melanoxy.noteelus.feature.pane.items.noteeTable

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.common.horizontalResizePointerIcon
import com.melanoxy.noteelus.core.common.verticalResizePointerIcon
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.notee.NOTEE_HEADER_ROW
import com.melanoxy.noteelus.core.notee.NOTEE_TABLE_MAX_COLUMN_WIDTH_DP
import com.melanoxy.noteelus.core.notee.NOTEE_TABLE_MAX_ROW_HEIGHT_DP
import com.melanoxy.noteelus.core.notee.NOTEE_TABLE_MIN_COLUMN_WIDTH_DP
import com.melanoxy.noteelus.core.notee.NOTEE_TABLE_MIN_ROW_HEIGHT_DP
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_table_resize_column
import com.melanoxy.noteelus.core.resources.composition_table_resize_row
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class TableResizeAxis { Column, Row }

// index is 0..columnCount-1 for Column, or NOTEE_HEADER_ROW (-1) / 0..rowCount-1 for Row
internal data class TableResizeEdge(
    val axis: TableResizeAxis,
    val index: Int,
)

internal data class ActiveTableResize(
    val edge: TableResizeEdge,
    val startSizePx: Int,
    val currentSizePx: Int,
    val applyToAll: Boolean = false,
)

internal data class PendingTableResize(
    val edge: TableResizeEdge,
    val targetSizePx: Int?,
    val prevColumnWidthsDp: List<Int?>,
    val prevHeaderHeightDp: Int?,
    val prevRowHeightsDp: List<Int?>,
    val applyToAll: Boolean = false,
)

private fun canApplyToAll(edge: TableResizeEdge): Boolean =
    edge.axis == TableResizeAxis.Column || edge.index != NOTEE_HEADER_ROW

@Stable
internal class TableResizeState {
    // Read ONLY by TableResizeCursorWrapper so toggling cursor never recomposes cells or restarts pointerInput
    var cursorAxis by mutableStateOf<TableResizeAxis?>(null)
    // Read ONLY inside DrawScope
    var hoveredEdge by mutableStateOf<TableResizeEdge?>(null)
    // Read ONLY inside MeasureScope and DrawScope
    var activeDrag by mutableStateOf<ActiveTableResize?>(null)
    // Read ONLY inside MeasureScope to hold the committed size until uiState reflects it
    var pendingCommit by mutableStateOf<PendingTableResize?>(null)
    var isCancelled: Boolean = false
    var pendingTimeoutJob: Job? = null

    val isDragging: Boolean get() = activeDrag != null

    fun setHover(edge: TableResizeEdge?) {
        if (hoveredEdge != edge) {
            hoveredEdge = edge
        }
        val nextCursor = edge?.axis
        if (cursorAxis != nextCursor) {
            cursorAxis = nextCursor
        }
    }

    fun clearPending() {
        pendingTimeoutJob?.cancel()
        pendingTimeoutJob = null
        pendingCommit = null
    }
}

// Wraps the table's outer Box so only this thin layer reacts to cursorAxis changes without
// restarting pointerInput or recomposing table cells.
@Composable
internal fun TableResizeCursorWrapper(
    resizeState: TableResizeState,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val axis = resizeState.cursorAxis
    val cursorModifier = when (axis) {
        TableResizeAxis.Column -> Modifier.pointerHoverIcon(horizontalResizePointerIcon(), overrideDescendants = true)
        TableResizeAxis.Row -> Modifier.pointerHoverIcon(verticalResizePointerIcon(), overrideDescendants = true)
        null -> Modifier
    }
    Box(modifier = modifier.then(cursorModifier)) {
        content()
    }
}

internal fun hitTestResizeEdge(
    at: Offset,
    boxWidth: Float,
    lines: GridLines,
    scrollValue: Int,
    activeGrip: Pair<Boolean, Int>?,
    density: Float,
): TableResizeEdge? {
    if (activeGrip != null) return null
    val cols = lines.columns
    val rows = lines.rows
    if (cols.size < 2 || rows.size < 2) return null

    // Keep row and column grip strips free so opening row/column menus stays effortless
    val topGripStripPx = 5f * density
    val leftGripStripPx = 7f * density

    val gridX = at.x + scrollValue
    val gridY = at.y
    val totalWidth = cols.last().toFloat()
    val totalHeight = rows.last().toFloat()

    val colHitHalfPx = 5f * density
    val rowHitHalfPx = 4f * density

    var bestColIdx = -1
    var bestColDist = Float.MAX_VALUE
    if (gridY >= topGripStripPx && gridY <= totalHeight) {
        val visibleMaxX = boxWidth + colHitHalfPx
        for (c in 0 until cols.size - 1) {
            val borderGridX = cols[c + 1].toFloat()
            val borderBoxX = borderGridX - scrollValue
            if (borderBoxX < -colHitHalfPx) continue
            if (borderBoxX > visibleMaxX) break
            val dist = abs(at.x - borderBoxX)
            if (dist <= colHitHalfPx && dist < bestColDist) {
                bestColDist = dist
                bestColIdx = c
            }
        }
    }

    var bestRowIdx = -2
    var bestRowDist = Float.MAX_VALUE
    if (gridX >= leftGripStripPx && gridX <= totalWidth) {
        val candidate = nearestRowBorderIndex(rows, gridY)
        if (candidate in 1..rows.lastIndex) {
            val dist = abs(gridY - rows[candidate].toFloat())
            if (dist <= rowHitHalfPx) {
                bestRowDist = dist
                bestRowIdx = candidate - 2 // idx 1 -> -1 (header), idx 2 -> 0 (first body row)
            }
        }
    }

    return when {
        bestColIdx >= 0 && bestRowIdx >= NOTEE_HEADER_ROW ->
            if (bestColDist <= bestRowDist) TableResizeEdge(TableResizeAxis.Column, bestColIdx)
            else TableResizeEdge(TableResizeAxis.Row, bestRowIdx)
        bestColIdx >= 0 -> TableResizeEdge(TableResizeAxis.Column, bestColIdx)
        bestRowIdx >= NOTEE_HEADER_ROW -> TableResizeEdge(TableResizeAxis.Row, bestRowIdx)
        else -> null
    }
}

// O(log N) lookup for the row border line index in 1..rows.lastIndex closest to y
private fun nearestRowBorderIndex(rows: IntArray, y: Float): Int {
    val last = rows.lastIndex
    if (last < 1) return -1
    var lo = 1
    var hi = last
    while (lo < hi) {
        val mid = (lo + hi) ushr 1
        if (rows[mid] < y) lo = mid + 1 else hi = mid
    }
    if (lo > 1 && abs(y - rows[lo - 1]) < abs(rows[lo] - y)) {
        return lo - 1
    }
    return lo
}

internal fun currentSizePxOf(edge: TableResizeEdge, lines: GridLines): Int = when (edge.axis) {
    TableResizeAxis.Column -> {
        val cols = lines.columns
        if (edge.index in 0 until cols.size - 1) (cols[edge.index + 1] - cols[edge.index]).coerceAtLeast(1) else 0
    }
    TableResizeAxis.Row -> {
        val gridRow = edge.index + 1 // header -1 -> 0, body r -> 1 + r
        val rows = lines.rows
        if (gridRow in 0 until rows.size - 1) (rows[gridRow + 1] - rows[gridRow]).coerceAtLeast(1) else 0
    }
}

private fun minMaxPxFor(axis: TableResizeAxis, density: Float): Pair<Int, Int> = when (axis) {
    TableResizeAxis.Column ->
        (NOTEE_TABLE_MIN_COLUMN_WIDTH_DP * density).roundToInt().coerceAtLeast(1) to
            (NOTEE_TABLE_MAX_COLUMN_WIDTH_DP * density).roundToInt()
    TableResizeAxis.Row ->
        (NOTEE_TABLE_MIN_ROW_HEIGHT_DP * density).roundToInt().coerceAtLeast(1) to
            (NOTEE_TABLE_MAX_ROW_HEIGHT_DP * density).roundToInt()
}

private fun hasCustomSize(edge: TableResizeEdge, uiState: NoteeTableUiState): Boolean = when (edge.axis) {
    TableResizeAxis.Column -> uiState.columnWidthsDp.getOrNull(edge.index) != null
    TableResizeAxis.Row ->
        if (edge.index == NOTEE_HEADER_ROW) uiState.headerHeightDp != null
        else uiState.rowHeightsDp.getOrNull(edge.index) != null
}

private fun schedulePendingResize(
    resizeState: TableResizeState,
    scope: CoroutineScope,
    edge: TableResizeEdge,
    targetSizePx: Int?,
    uiState: NoteeTableUiState,
    applyToAll: Boolean = false,
    onCommitResize: (NoteeTableAction) -> Unit,
    action: NoteeTableAction,
) {
    resizeState.pendingTimeoutJob?.cancel()
    val pending = PendingTableResize(
        edge = edge,
        targetSizePx = targetSizePx,
        prevColumnWidthsDp = uiState.columnWidthsDp,
        prevHeaderHeightDp = uiState.headerHeightDp,
        prevRowHeightsDp = uiState.rowHeightsDp,
        applyToAll = applyToAll,
    )
    resizeState.pendingCommit = pending
    resizeState.pendingTimeoutJob = scope.launch {
        delay(400L)
        if (resizeState.pendingCommit === pending) {
            resizeState.pendingCommit = null
            resizeState.pendingTimeoutJob = null
        }
    }
    onCommitResize(action)
}

private fun finishResizeDrag(
    edge: TableResizeEdge,
    clampedPx: Int,
    applyToAll: Boolean,
    density: Float,
    lines: GridLines,
    uiState: NoteeTableUiState,
    resizeState: TableResizeState,
    scope: CoroutineScope,
    onCommitResize: (NoteeTableAction) -> Unit,
) {
    when (edge.axis) {
        TableResizeAxis.Column -> {
            val finalDp = (clampedPx / density).roundToInt()
                .coerceIn(NOTEE_TABLE_MIN_COLUMN_WIDTH_DP, NOTEE_TABLE_MAX_COLUMN_WIDTH_DP)
            if (applyToAll) {
                val colCount = uiState.columns.size
                if (colCount == 0) return
                if (uiState.columnWidthsDp.size == colCount && uiState.columnWidthsDp.all { it == finalDp }) return
                val targetPx = (finalDp * density).roundToInt()
                schedulePendingResize(
                    resizeState = resizeState,
                    scope = scope,
                    edge = edge,
                    targetSizePx = targetPx,
                    uiState = uiState,
                    applyToAll = true,
                    onCommitResize = onCommitResize,
                    action = NoteeTableAction.ResizeAllColumns(finalDp),
                )
            } else {
                if (uiState.columnWidthsDp.getOrNull(edge.index) == finalDp) return
                val targetPx = (finalDp * density).roundToInt()
                schedulePendingResize(
                    resizeState = resizeState,
                    scope = scope,
                    edge = edge,
                    targetSizePx = targetPx,
                    uiState = uiState,
                    onCommitResize = onCommitResize,
                    action = NoteeTableAction.ResizeColumn(edge.index, finalDp),
                )
            }
        }
        TableResizeAxis.Row -> {
            val naturalH = lines.naturalRowHeightPx(edge.index)
            if (applyToAll && edge.index != NOTEE_HEADER_ROW) {
                if (naturalH > 0 && clampedPx <= naturalH) {
                    if (uiState.rowHeightsDp.none { it != null }) return
                    schedulePendingResize(
                        resizeState = resizeState,
                        scope = scope,
                        edge = edge,
                        targetSizePx = null,
                        uiState = uiState,
                        applyToAll = true,
                        onCommitResize = onCommitResize,
                        action = NoteeTableAction.ResizeAllRows(null),
                    )
                } else {
                    val rowCount = uiState.rows.size
                    if (rowCount == 0) return
                    val finalDp = (clampedPx / density).roundToInt()
                        .coerceIn(NOTEE_TABLE_MIN_ROW_HEIGHT_DP, NOTEE_TABLE_MAX_ROW_HEIGHT_DP)
                    if (uiState.rowHeightsDp.size == rowCount && uiState.rowHeightsDp.all { it == finalDp }) return
                    val targetPx = (finalDp * density).roundToInt()
                    schedulePendingResize(
                        resizeState = resizeState,
                        scope = scope,
                        edge = edge,
                        targetSizePx = targetPx,
                        uiState = uiState,
                        applyToAll = true,
                        onCommitResize = onCommitResize,
                        action = NoteeTableAction.ResizeAllRows(finalDp),
                    )
                }
            } else if (naturalH > 0 && clampedPx <= naturalH) {
                if (!hasCustomSize(edge, uiState)) return
                schedulePendingResize(
                    resizeState = resizeState,
                    scope = scope,
                    edge = edge,
                    targetSizePx = null,
                    uiState = uiState,
                    onCommitResize = onCommitResize,
                    action = NoteeTableAction.ResizeRow(edge.index, null),
                )
            } else {
                val finalDp = (clampedPx / density).roundToInt()
                    .coerceIn(NOTEE_TABLE_MIN_ROW_HEIGHT_DP, NOTEE_TABLE_MAX_ROW_HEIGHT_DP)
                val currentDp = if (edge.index == NOTEE_HEADER_ROW) uiState.headerHeightDp else uiState.rowHeightsDp.getOrNull(edge.index)
                if (currentDp == finalDp) return
                val targetPx = (finalDp * density).roundToInt()
                schedulePendingResize(
                    resizeState = resizeState,
                    scope = scope,
                    edge = edge,
                    targetSizePx = targetPx,
                    uiState = uiState,
                    onCommitResize = onCommitResize,
                    action = NoteeTableAction.ResizeRow(edge.index, finalDp),
                )
            }
        }
    }
}

private fun resetResizeEdge(
    edge: TableResizeEdge,
    applyToAll: Boolean,
    uiState: NoteeTableUiState,
    resizeState: TableResizeState,
    scope: CoroutineScope,
    onCommitResize: (NoteeTableAction) -> Unit,
) {
    val action = if (applyToAll && canApplyToAll(edge)) {
        when (edge.axis) {
            TableResizeAxis.Column -> {
                if (uiState.columnWidthsDp.none { it != null }) return
                NoteeTableAction.ResizeAllColumns(null)
            }
            TableResizeAxis.Row -> {
                if (uiState.rowHeightsDp.none { it != null }) return
                NoteeTableAction.ResizeAllRows(null)
            }
        }
    } else {
        if (!hasCustomSize(edge, uiState)) return
        when (edge.axis) {
            TableResizeAxis.Column -> NoteeTableAction.ResizeColumn(edge.index, null)
            TableResizeAxis.Row -> NoteeTableAction.ResizeRow(edge.index, null)
        }
    }
    schedulePendingResize(
        resizeState = resizeState,
        scope = scope,
        edge = edge,
        targetSizePx = null,
        uiState = uiState,
        applyToAll = applyToAll && canApplyToAll(edge),
        onCommitResize = onCommitResize,
        action = action,
    )
}

internal fun Modifier.tableBorderResize(
    lines: GridLines,
    scroll: ScrollState,
    pointerState: TablePointerState,
    resizeState: TableResizeState,
    scope: CoroutineScope,
    isEnabled: Boolean,
    latestUiState: () -> NoteeTableUiState,
    onCommitResize: (NoteeTableAction) -> Unit,
    onDragAway: () -> Unit,
): Modifier = if (!isEnabled) this else this
    .pointerInput(lines, resizeState, scroll) {
        val density = this.density
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val first = event.changes.firstOrNull() ?: continue
                if (first.type != PointerType.Mouse) continue
                if (resizeState.isDragging) continue
                when (event.type) {
                    PointerEventType.Enter, PointerEventType.Move -> {
                        val edge = hitTestResizeEdge(
                            at = first.position,
                            boxWidth = size.width.toFloat(),
                            lines = lines,
                            scrollValue = scroll.value,
                            activeGrip = pointerState.activeGrip,
                            density = density,
                        )
                        resizeState.setHover(edge)
                    }
                    PointerEventType.Exit -> {
                        if (!resizeState.isDragging) {
                            resizeState.setHover(null)
                        }
                    }
                }
            }
        }
    }
    .pointerInput(lines, resizeState, scroll, scope) {
        val density = this.density
        val dragSlopPx = 3f * density
        val doubleTapMs = viewConfiguration.doubleTapTimeoutMillis
        var lastClickEdge: TableResizeEdge? = null
        var lastClickTimeMs = 0L

        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.type != PointerType.Mouse || !currentEvent.buttons.isPrimaryPressed) {
                return@awaitEachGesture
            }
            val edge = hitTestResizeEdge(
                at = down.position,
                boxWidth = size.width.toFloat(),
                lines = lines,
                scrollValue = scroll.value,
                activeGrip = pointerState.activeGrip,
                density = density,
            ) ?: return@awaitEachGesture

            val startSizePx = currentSizePxOf(edge, lines)
            if (startSizePx <= 0) return@awaitEachGesture

            down.consume()
            onDragAway()
            pointerState.pointerCell = null
            resizeState.isCancelled = false
            resizeState.setHover(edge)

            val startPos = down.position
            val (minPx, maxPx) = minMaxPxFor(edge.axis, density)
            var isDragging = false
            var lastClampedPx = startSizePx
            var applyToAll = canApplyToAll(edge) && currentEvent.keyboardModifiers.isAltPressed
            var upTimeMs = down.uptimeMillis

            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                upTimeMs = change.uptimeMillis
                val nextApplyToAll = canApplyToAll(edge) && event.keyboardModifiers.isAltPressed
                if (!change.pressed) {
                    applyToAll = applyToAll || nextApplyToAll
                    change.consume()
                    break
                }
                if (resizeState.isCancelled) {
                    change.consume()
                    continue
                }
                val delta = if (edge.axis == TableResizeAxis.Column) {
                    change.position.x - startPos.x
                } else {
                    change.position.y - startPos.y
                }
                if (!isDragging && abs(delta) >= dragSlopPx) {
                    isDragging = true
                    applyToAll = nextApplyToAll
                    resizeState.activeDrag = ActiveTableResize(edge, startSizePx, lastClampedPx, applyToAll)
                }
                if (isDragging) {
                    val clampedPx = (startSizePx + delta.roundToInt()).coerceIn(minPx, maxPx)
                    if (clampedPx != lastClampedPx || nextApplyToAll != applyToAll) {
                        lastClampedPx = clampedPx
                        applyToAll = nextApplyToAll
                        resizeState.activeDrag = ActiveTableResize(edge, startSizePx, clampedPx, applyToAll)
                    }
                    change.consume()
                }
            }

            val wasCancelled = resizeState.isCancelled
            resizeState.isCancelled = false
            resizeState.activeDrag = null

            if (wasCancelled) return@awaitEachGesture

            val uiState = latestUiState()
            if (isDragging) {
                lastClickEdge = null
                finishResizeDrag(edge, lastClampedPx, applyToAll, density, lines, uiState, resizeState, scope, onCommitResize)
            } else {
                if (lastClickEdge == edge && upTimeMs - lastClickTimeMs <= doubleTapMs) {
                    lastClickEdge = null
                    val resetAll = canApplyToAll(edge) && (applyToAll || currentEvent.keyboardModifiers.isAltPressed)
                    resetResizeEdge(edge, resetAll, uiState, resizeState, scope, onCommitResize)
                } else {
                    lastClickEdge = edge
                    lastClickTimeMs = upTimeMs
                }
            }
        }
    }

@Composable
internal fun TableResizeOverlay(
    modifier: Modifier,
    lines: GridLines,
    scroll: ScrollState,
    resizeState: TableResizeState,
    scope: CoroutineScope,
    isTouch: Boolean,
    isEnabled: Boolean,
    editing: Pair<Int, Int>?,
    latestUiState: () -> NoteeTableUiState,
    onCommitResize: (NoteeTableAction) -> Unit,
) {
    val handleColor = Notee.colors.textMuted
    Box(
        modifier = modifier
            .clipToBounds()
            .drawBehind {
                val active = resizeState.activeDrag
                val edge = active?.edge ?: resizeState.hoveredEdge ?: return@drawBehind
                val cols = lines.columns
                val rows = lines.rows
                if (cols.size < 2 || rows.size < 2) return@drawBehind
                val isDragging = active != null
                val lineColor = handleColor.copy(alpha = if (isDragging) 0.85f else 0.45f)
                val lineThickness = 2.dp.toPx()
                val pillLong = 20.dp.toPx()
                val pillShort = 4.dp.toPx()
                val corner = CornerRadius(pillShort / 2f, pillShort / 2f)

                when (edge.axis) {
                    TableResizeAxis.Column -> {
                        if (edge.index !in 0 until cols.size - 1) return@drawBehind
                        val x = cols[edge.index + 1].toFloat() - scroll.value
                        if (x < -pillShort || x > size.width + pillShort) return@drawBehind
                        val totalH = rows.last().toFloat().coerceAtMost(size.height)
                        if (totalH <= 0f) return@drawBehind
                        drawRect(
                            color = lineColor,
                            topLeft = Offset(x - lineThickness / 2f, 0f),
                            size = Size(lineThickness, totalH),
                        )
                        val pillTop = ((totalH - pillLong) / 2f).coerceIn(0f, (totalH - pillLong).coerceAtLeast(0f))
                        drawRoundRect(
                            color = lineColor,
                            topLeft = Offset(x - pillShort / 2f, pillTop),
                            size = Size(pillShort, pillLong.coerceAtMost(totalH)),
                            cornerRadius = corner,
                        )
                    }
                    TableResizeAxis.Row -> {
                        val borderIdx = edge.index + 2
                        if (borderIdx !in 1..rows.lastIndex) return@drawBehind
                        val y = rows[borderIdx].toFloat()
                        if (y < -pillShort || y > size.height + pillShort) return@drawBehind
                        val visibleW = (cols.last().toFloat() - scroll.value).coerceIn(0f, size.width)
                        if (visibleW <= 0f) return@drawBehind
                        drawRect(
                            color = lineColor,
                            topLeft = Offset(0f, y - lineThickness / 2f),
                            size = Size(visibleW, lineThickness),
                        )
                        val pillLeft = ((visibleW - pillLong) / 2f).coerceIn(0f, (visibleW - pillLong).coerceAtLeast(0f))
                        drawRoundRect(
                            color = lineColor,
                            topLeft = Offset(pillLeft, y - pillShort / 2f),
                            size = Size(pillLong.coerceAtMost(visibleW), pillShort),
                            cornerRadius = corner,
                        )
                    }
                }
            },
    ) {
        if (isTouch && isEnabled && editing != null && editing.first >= NOTEE_HEADER_ROW) {
            val latestCommit by rememberUpdatedState(onCommitResize)
            val latestState by rememberUpdatedState(latestUiState)
            val colEdge = remember(editing.second) { TableResizeEdge(TableResizeAxis.Column, editing.second) }
            val rowEdge = remember(editing.first) { TableResizeEdge(TableResizeAxis.Row, editing.first) }
            val colLabel = stringResource(Res.string.composition_table_resize_column)
            val rowLabel = stringResource(Res.string.composition_table_resize_row)
            val density = androidx.compose.ui.platform.LocalDensity.current.density

            // Touch handle on the focused cell's right border (column width)
            Box(
                modifier = Modifier
                    .offset {
                        val cols = lines.columns
                        val rows = lines.rows
                        val col = editing.second
                        val gridRow = editing.first + 1
                        if (col !in 0 until cols.size - 1 || gridRow !in 0 until rows.size - 1) {
                            return@offset IntOffset(-10_000, -10_000)
                        }
                        val x = cols[col + 1] - scroll.value - 12.dp.roundToPx()
                        val y = (rows[gridRow] + rows[gridRow + 1]) / 2 - 22.dp.roundToPx()
                        IntOffset(x, y)
                    }
                    .size(width = 24.dp, height = 44.dp)
                    .pointerInput(colEdge, lines, resizeState, scope) {
                        var startSizePx = 0
                        var deltaPx = 0f
                        val (minPx, maxPx) = minMaxPxFor(TableResizeAxis.Column, density)
                        detectHorizontalDragGestures(
                            onDragStart = {
                                startSizePx = currentSizePxOf(colEdge, lines)
                                deltaPx = 0f
                                if (startSizePx > 0) {
                                    resizeState.activeDrag = ActiveTableResize(colEdge, startSizePx, startSizePx)
                                }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                if (startSizePx <= 0) return@detectHorizontalDragGestures
                                change.consume()
                                deltaPx += dragAmount
                                val clampedPx = (startSizePx + deltaPx.roundToInt()).coerceIn(minPx, maxPx)
                                resizeState.activeDrag = ActiveTableResize(colEdge, startSizePx, clampedPx)
                            },
                            onDragEnd = {
                                val current = resizeState.activeDrag?.currentSizePx ?: startSizePx
                                resizeState.activeDrag = null
                                if (startSizePx > 0) {
                                    finishResizeDrag(colEdge, current, false, density, lines, latestState(), resizeState, scope, latestCommit)
                                }
                            },
                            onDragCancel = {
                                resizeState.activeDrag = null
                            },
                        )
                    }
                    .pointerInput(colEdge, resizeState, scope) {
                        detectTapGestures(
                            onDoubleTap = {
                                resetResizeEdge(colEdge, false, latestState(), resizeState, scope, latestCommit)
                            },
                        )
                    }
                    .semantics { contentDescription = colLabel },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(width = 4.dp, height = 20.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(handleColor.copy(alpha = 0.8f)),
                )
            }

            // Touch handle on the focused cell's bottom border (row height)
            Box(
                modifier = Modifier
                    .offset {
                        val cols = lines.columns
                        val rows = lines.rows
                        val col = editing.second
                        val gridRow = editing.first + 1
                        if (col !in 0 until cols.size - 1 || gridRow !in 0 until rows.size - 1) {
                            return@offset IntOffset(-10_000, -10_000)
                        }
                        val x = (cols[col] + cols[col + 1]) / 2 - scroll.value - 22.dp.roundToPx()
                        val y = rows[gridRow + 1] - 12.dp.roundToPx()
                        IntOffset(x, y)
                    }
                    .size(width = 44.dp, height = 24.dp)
                    .pointerInput(rowEdge, lines, resizeState, scope) {
                        var startSizePx = 0
                        var deltaPx = 0f
                        val (minPx, maxPx) = minMaxPxFor(TableResizeAxis.Row, density)
                        detectVerticalDragGestures(
                            onDragStart = {
                                startSizePx = currentSizePxOf(rowEdge, lines)
                                deltaPx = 0f
                                if (startSizePx > 0) {
                                    resizeState.activeDrag = ActiveTableResize(rowEdge, startSizePx, startSizePx)
                                }
                            },
                            onVerticalDrag = { change, dragAmount ->
                                if (startSizePx <= 0) return@detectVerticalDragGestures
                                change.consume()
                                deltaPx += dragAmount
                                val clampedPx = (startSizePx + deltaPx.roundToInt()).coerceIn(minPx, maxPx)
                                resizeState.activeDrag = ActiveTableResize(rowEdge, startSizePx, clampedPx)
                            },
                            onDragEnd = {
                                val current = resizeState.activeDrag?.currentSizePx ?: startSizePx
                                resizeState.activeDrag = null
                                if (startSizePx > 0) {
                                    finishResizeDrag(rowEdge, current, false, density, lines, latestState(), resizeState, scope, latestCommit)
                                }
                            },
                            onDragCancel = {
                                resizeState.activeDrag = null
                            },
                        )
                    }
                    .pointerInput(rowEdge, resizeState, scope) {
                        detectTapGestures(
                            onDoubleTap = {
                                resetResizeEdge(rowEdge, false, latestState(), resizeState, scope, latestCommit)
                            },
                        )
                    }
                    .semantics { contentDescription = rowLabel },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(width = 20.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(handleColor.copy(alpha = 0.8f)),
                )
            }
        }
    }
}
