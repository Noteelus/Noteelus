package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenu
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_table_column_grip
import com.melanoxy.noteelus.core.resources.composition_table_row_grip
import org.jetbrains.compose.resources.stringResource

// The grip of a row, on the table's left border, and of a column, on its top border: a click opens
// the row's or the column's menu, which is otherwise behind a right click. Each lies in the padding
// of the cells beside it (8 dp across, 4 dp above), so it covers no text, takes no room and moves nothing. Nothing shows at
// rest: the grips of the row and the column the pointer is on, or that have the focus, fade in. The
// grid's lines place them. The one grip hovered or with its menu open (true is a row's) stays shown
@Composable
internal fun TableGrips(
    modifier: Modifier,
    lines: GridLines,
    scroll: ScrollState,
    rowCount: Int,
    columnCount: Int,
    focusedRow: Int?,
    pointedRow: Int?,
    focusedColumn: Int?,
    pointedColumn: Int?,
    active: Pair<Boolean, Int>?,
    onActiveChange: (grip: Pair<Boolean, Int>, isActive: Boolean) -> Unit,
    rowEntries: @Composable (Int) -> List<NoteeMenuEntry>,
    columnEntries: @Composable (Int) -> List<NoteeMenuEntry>,
    isTouch: Boolean = false,
) {
    // A finger's grip is as long as a touch target along its border; across, it stays in the cells'
    // padding, where it covers no text
    val long = if (isTouch) TouchGripLong else GripLong

    // Only mount grips that are currently shown, active, or still fading out — never 142+ idle
    // animated composables across a large table.
    val shownGrips = buildSet(6) {
        for (row in listOfNotNull(focusedRow, pointedRow, active?.takeIf { it.first }?.second)) {
            if (row in 0 until rowCount && (tableGripIsShown(row, focusedRow, pointedRow, isTouch) || active == (true to row))) {
                add(true to row)
            }
        }
        for (column in listOfNotNull(focusedColumn, pointedColumn, active?.takeIf { !it.first }?.second)) {
            if (column in 0 until columnCount && (tableGripIsShown(column, focusedColumn, pointedColumn, isTouch) || active == (false to column))) {
                add(false to column)
            }
        }
    }
    var fadingGrips by remember { mutableStateOf<Set<Pair<Boolean, Int>>>(emptySet()) }
    val validFading = fadingGrips.filterTo(HashSet()) { (isRow, idx) ->
        idx in 0 until (if (isRow) rowCount else columnCount)
    }
    val allGrips = validFading + shownGrips
    if (allGrips != fadingGrips && (shownGrips.isNotEmpty() || fadingGrips.isNotEmpty())) {
        LaunchedEffect(shownGrips, rowCount, columnCount) {
            fadingGrips = validFading + shownGrips
        }
    }
    if (allGrips.isEmpty()) return

    // Cut at the grid's edges, so that a column scrolled away shows no grip
    Box(modifier.clipToBounds()) {
        for (id in allGrips) {
            val isRow = id.first
            val index = id.second
            val isShown = id in shownGrips
            key(id) {
                TableGrip(
                    isRow = isRow,
                    long = long,
                    isShown = isShown,
                    onActiveChange = { onActiveChange(id, it) },
                    onFadedOut = {
                        if (id in fadingGrips) fadingGrips = fadingGrips - id
                    },
                    entries = { if (isRow) rowEntries(index) else columnEntries(index) },
                    modifier = Modifier.offset {
                        if (isRow) {
                            // Body row r is the line r + 1 of the grid: the header is the first
                            val top = lines.rows.getOrNull(index + 1) ?: 0
                            val bottom = lines.rows.getOrNull(index + 2) ?: top
                            IntOffset(0, (top + bottom - long.roundToPx()) / 2)
                        } else {
                            val left = lines.columns.getOrNull(index) ?: 0
                            val right = lines.columns.getOrNull(index + 1) ?: left
                            IntOffset((left + right - long.roundToPx()) / 2 - scroll.value, 0)
                        }
                    },
                )
            }
        }
    }
}

// A grip shows for the row or the column of the cell with the focus, and with a mouse for the one the
// pointer is on. A finger has no hover: a phone shows the focused cell's alone
internal fun tableGripIsShown(index: Int, focused: Int?, pointed: Int?, isTouch: Boolean) =
    index == focused || !isTouch && index == pointed

private val GripLong = 20.dp

// The least a finger's target is, along the border the grip lies on
internal val TouchGripLong = 44.dp

private class GripMenuEntriesHolder(var value: List<NoteeMenuEntry> = emptyList())

@Composable
private fun TableGrip(
    isRow: Boolean,
    long: Dp,
    isShown: Boolean,
    onActiveChange: (Boolean) -> Unit,
    onFadedOut: () -> Unit,
    entries: @Composable () -> List<NoteeMenuEntry>,
    modifier: Modifier,
) {
    val alpha by animateFloatAsState(if (isShown) 1f else 0f)
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var isMenuOpen by remember { mutableStateOf(false) }
    val isLit = isHovered || isMenuOpen
    // The block handle's dots, in the accent where the pointer is
    val color by animateColorAsState(if (isLit) Notee.colors.accent else Notee.colors.textHint)
    val label = stringResource(if (isRow) Res.string.composition_table_row_grip else Res.string.composition_table_column_grip)
    LaunchedEffect(isShown, isMenuOpen, alpha) {
        if (!isShown && !isMenuOpen && alpha == 0f) onFadedOut()
    }
    if (!isShown && !isMenuOpen && alpha == 0f) return
    // The pointer leaves the grid on its way to the grip: the table keeps the grip while it is held
    LaunchedEffect(isLit) { onActiveChange(isLit) }
    DisposableEffect(Unit) { onDispose { onActiveChange(false) } }

    val entriesHolder = remember { GripMenuEntriesHolder() }
    val menuEntries = if (isMenuOpen) entries().also { entriesHolder.value = it } else entriesHolder.value

    Box(
        modifier = modifier
            .alpha(alpha)
            .size(
                width = if (isRow) 6.dp else long,
                height = if (isRow) long else 4.dp,
            )
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button) { isMenuOpen = true }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = if (isRow) 2.dp else 12.dp, height = if (isRow) 12.dp else 2.dp)
                .clip(CircleShape)
                .background(color)
        )
        NoteeMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }, entries = menuEntries, at = null)
    }
}
