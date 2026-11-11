package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.PinnableContainer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenu
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.icons.ToolbarIconPack
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Plus
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.CornerShapeMinSize
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.Notee
import kotlinx.coroutines.withTimeoutOrNull
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_insert_block
import noteelus.composeapp.generated.resources.composition_move_block
import org.jetbrains.compose.resources.stringResource

// The width of the pane's margin, where a block's handle and its + show
private val Gutter = BigPadding

// The gap between two blocks of the pane: its middle is where a + inserts and a block lands
private val BlockSpacing = MediumPadding

// The handles, the + and the landing line of the rendered pane, shared by all its blocks. A desktop
// shows a block's handle and + while the pointer is over it; a phone, on the block a long press
// selected. Nothing is written while a block is dragged, and only on a drop somewhere else
internal class PaneBlocks(val isTouch: Boolean) {

    var onMove: (itemKey: String, targetKey: String, after: Boolean) -> Unit = { _, _, _ -> }
    var onInsert: (itemKey: String, kind: PaneInsertKind) -> Unit = { _, _ -> }

    // The pane's list, which every position below is in: it never moves while its blocks scroll
    var listCoordinates: LayoutCoordinates? = null

    // Where each block is laid out now. Only the drag reads it, so it is no state
    val bounds = HashMap<String, Rect>()

    var hovered by mutableStateOf<String?>(null)
    var selected by mutableStateOf<String?>(null)

    // Set by a press on the selected block, so that a press anywhere else unselects it
    var isPressOnTheSelected = false

    var drag by mutableStateOf<PaneDrag?>(null)
        private set

    fun startDrag(key: String, groupId: String, group: List<String>, index: Int, pointerY: Float) {
        drag = PaneDrag(key, groupId, group, index).also { it.pointerY = pointerY }
    }

    fun dragTo(pointerY: Float) {
        val current = drag ?: return
        current.pointerY = pointerY
        current.landing = landingOf(current)
    }

    // The block moves to where its line shows, if it shows one
    fun drop() {
        val current = drag ?: return
        drag = null
        val gap = landingOf(current) ?: return
        if (gap < current.group.size) onMove(current.key, current.group[gap], false)
        else onMove(current.key, current.group.last(), true)
    }

    fun cancelDrag() {
        drag = null
    }

    // The gap of its list the pointer is nearest: 0 above the first block, the list's size under the
    // last. Null where the block already is. Blocks scrolled away are not laid out: the pointer is
    // never near them
    fun landingOf(drag: PaneDrag): Int? {
        var lastLaidOut = -1
        var gap: Int? = null
        for ((index, key) in drag.group.withIndex()) {
            val block = bounds[key] ?: continue
            lastLaidOut = index
            if (drag.pointerY < block.center.y) {
                gap = index
                break
            }
        }
        val landing = gap ?: (lastLaidOut + 1).takeIf { lastLaidOut >= 0 } ?: return null
        return landing.takeIf { it != drag.index && it != drag.index + 1 }
    }
}

// A block being dragged by its handle, in its list of blocks, and the gap it would land in
internal class PaneDrag(val key: String, val groupId: String, val group: List<String>, val index: Int) {
    var pointerY by mutableFloatStateOf(0f)
    var landing by mutableStateOf<Int?>(null)
}

internal val LocalPaneBlocks = staticCompositionLocalOf<PaneBlocks?> { null }

// Monter and Descendre for the item's menu: null at the top or the bottom of its list
internal class PaneBlockMoves(val up: (() -> Unit)?, val down: (() -> Unit)?)

internal val LocalPaneBlockMoves = staticCompositionLocalOf<PaneBlockMoves?> { null }

// One block of the pane, in its list: groupId names the list, the section that holds it or empty,
// and group is the keys of its blocks in order. Outside the pane, as in an export, it is only its
// content
@Composable
internal fun PaneBlockFrame(
    key: String,
    groupId: String,
    group: List<String>,
    index: Int,
    content: @Composable () -> Unit,
) {
    val blocks = LocalPaneBlocks.current
    if (blocks == null) {
        content()
        return
    }

    val drag = blocks.drag
    val isDragged = drag?.key == key
    var isInsertMenuOpen by remember { mutableStateOf(false) }
    var isPlusHovered by remember { mutableStateOf(false) }
    var isGapHovered by remember { mutableStateOf(false) }
    val isPointedAt = if (blocks.isTouch) blocks.selected == key else blocks.hovered == key
    // The handle shows beside the block the pointer is over, and the + in the gap under it while
    // the pointer is in that gap. A phone shows both on the block a long press selected
    val showsHandle = isDragged || (drag == null && isPointedAt)
    val showsPlus = isInsertMenuOpen || drag == null && (if (blocks.isTouch) isPointedAt else isGapHovered || isPlusHovered)
    val handleAlpha by animateFloatAsState(if (showsHandle) 1f else 0f)
    val plusAlpha by animateFloatAsState(if (showsPlus) 1f else 0f)
    val contentAlpha by animateFloatAsState(if (isDragged) 0.35f else 1f)
    val accent = Notee.colors.accent

    val moves = PaneBlockMoves(
        up = if (index > 0) ({ blocks.onMove(key, group[index - 1], false) }) else null,
        down = if (index < group.lastIndex) ({ blocks.onMove(key, group[index + 1], true) }) else null,
    )

    DisposableEffect(blocks, key) {
        onDispose {
            blocks.bounds.remove(key)
            if (blocks.hovered == key) blocks.hovered = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            // Over the block under it while its + shows, which reaches into that block
            .zIndex(if (showsPlus || isDragged) 1f else 0f)
            .onGloballyPositioned { coordinates ->
                val list = blocks.listCoordinates
                if (list != null && list.isAttached && coordinates.isAttached) {
                    blocks.bounds[key] = list.localBoundingBoxOf(coordinates, clipBounds = false)
                }
            }
            .pointerInput(blocks, key) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (blocks.isTouch) {
                            if (event.type != PointerEventType.Press) continue
                            if (blocks.selected == key) blocks.isPressOnTheSelected = true
                            val down = event.changes.firstOrNull { it.pressed } ?: continue
                            // The long press that opens the item's menu selects the block too. The
                            // innermost block reads it last, so it is the one selected
                            if (staysDownAndStill(down)) blocks.selected = key
                        } else when (event.type) {
                            // The parents read a move first, so the innermost block wins
                            PointerEventType.Enter, PointerEventType.Move -> blocks.hovered = key
                            PointerEventType.Exit -> if (blocks.hovered == key) blocks.hovered = null
                        }
                    }
                }
            }
            .drawWithContent {
                drawContent()
                val current = blocks.drag
                if (current != null && current.groupId == groupId) {
                    val landing = current.landing
                    if (landing == index) landingLine(accent, -BlockSpacing.toPx() / 2)
                    if (landing == group.size && index == group.lastIndex) landingLine(accent, size.height + BlockSpacing.toPx() / 2)
                } else if (isPlusHovered || isInsertMenuOpen) {
                    // Where the + inserts, faintly
                    landingLine(accent.copy(alpha = 0.4f), size.height + BlockSpacing.toPx() / 2)
                }
            }
    ) {
        Box(Modifier.graphicsLayer { alpha = contentAlpha }) {
            CompositionLocalProvider(LocalPaneBlockMoves provides moves) {
                content()
            }
        }

        // The margin beside the block: the pointer stays over the block there, on its way to the
        // handle. It draws nothing until the block is pointed at
        Box(
            modifier = Modifier
                .matchParentSize()
                .inGutter(Gutter)
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
        ) {
            if (showsHandle || handleAlpha > 0f) {
                PaneBlockHandle(
                    blocks = blocks,
                    key = key,
                    groupId = groupId,
                    group = group,
                    index = index,
                    modifier = Modifier.align(Alignment.TopCenter).alpha(handleAlpha),
                )
            }
        }

        // The gap under the block, where its + shows. It holds nothing else, so it takes no click
        // from the blocks around it
        Box(
            modifier = Modifier
                .matchParentSize()
                .inGapBelow(BlockSpacing)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            when (awaitPointerEvent().type) {
                                PointerEventType.Enter -> isGapHovered = true
                                PointerEventType.Exit -> isGapHovered = false
                            }
                        }
                    }
                }
        ) {
            if (showsPlus || plusAlpha > 0f) {
                PaneBlockPlus(
                    isMenuOpen = isInsertMenuOpen,
                    onMenuOpenChange = { isInsertMenuOpen = it },
                    onHoverChange = { isPlusHovered = it },
                    onInsert = { kind -> blocks.onInsert(key, kind) },
                    modifier = Modifier.align(Alignment.Center).wrapContentSize(unbounded = true).alpha(plusAlpha),
                )
            }
        }
    }
}

// A thin line in the accent across the block, at y from its top, with a dot where it starts
private fun DrawScope.landingLine(color: Color, y: Float) {
    val stroke = 2.dp.toPx()
    val dot = 3.dp.toPx()
    drawCircle(color, radius = dot, center = Offset(dot, y))
    drawLine(color, Offset(dot * 2, y), Offset(size.width, y), strokeWidth = stroke, cap = StrokeCap.Round)
}

// Lays this out in the margin left of its parent, as tall as the parent
private fun Modifier.inGutter(width: Dp) = layout { measurable, constraints ->
    val gutter = width.roundToPx()
    val placeable = measurable.measure(Constraints.fixed(gutter, constraints.maxHeight))
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(-gutter, 0) }
}

// Level with a short block, as a line of text or a title, and at the top of a taller one
private fun Modifier.besideTheFirstLine() = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    val top = if (constraints.maxHeight < 48.dp.roundToPx()) (constraints.maxHeight - placeable.height) / 2 else 2.dp.roundToPx()
    layout(placeable.width, placeable.height) { placeable.place(0, top) }
}

// Lays this out in the gap under its parent, as wide as the parent
private fun Modifier.inGapBelow(gap: Dp) = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth, gap.roundToPx()))
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, constraints.maxHeight) }
}

// Six dots, which a drag moves the block by
@Composable
private fun PaneBlockHandle(
    blocks: PaneBlocks,
    key: String,
    groupId: String,
    group: List<String>,
    index: Int,
    modifier: Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isDragged = blocks.drag?.key == key
    val isLit = isHovered || isDragged
    val background by animateColorAsState(if (isLit) Notee.colors.insetBg else Color.Transparent)
    val dots by animateColorAsState(if (isLit) Notee.colors.textMuted else Notee.colors.textHint)
    val label = stringResource(Res.string.composition_move_block)
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // A dragged block stays composed while the list scrolls it out of sight, so the drag goes on
    val pinnable = LocalPinnableContainer.current
    val pins = remember { mutableListOf<PinnableContainer.PinnedHandle>() }

    fun yInList(position: Offset): Float? {
        val list = blocks.listCoordinates ?: return null
        val here = coordinates?.takeIf { it.isAttached } ?: return null
        return list.localPositionOf(here, position).y
    }

    Box(
        modifier = modifier
            .besideTheFirstLine()
            .size(width = Gutter, height = 20.dp)
            .clip(RoundedCornerShape(CornerShapeMinSize))
            .background(background)
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .onGloballyPositioned { coordinates = it }
            .semantics { contentDescription = label }
            .pointerInput(blocks, key, groupId, group, index) {
                detectDragGestures(
                    onDragStart = { start ->
                        val y = yInList(start) ?: return@detectDragGestures
                        pinnable?.pin()?.let(pins::add)
                        blocks.startDrag(key, groupId, group, index, y)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        yInList(change.position)?.let(blocks::dragTo)
                    },
                    onDragEnd = {
                        blocks.drop()
                        pins.forEach { it.release() }
                        pins.clear()
                    },
                    onDragCancel = {
                        blocks.cancelDrag()
                        pins.forEach { it.release() }
                        pins.clear()
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(width = 8.dp, height = 12.dp)) {
            val radius = 1.25.dp.toPx()
            for (column in 0..1) for (row in 0..2) {
                drawCircle(dots, radius, Offset(radius + column * (size.width - 2 * radius), radius + row * (size.height - 2 * radius) / 2))
            }
        }
    }
}

// The + in the gap under a block: it opens what the toolbar inserts, written under the block
@Composable
private fun PaneBlockPlus(
    isMenuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    onHoverChange: (Boolean) -> Unit,
    onInsert: (PaneInsertKind) -> Unit,
    modifier: Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isLit = isHovered || isMenuOpen
    val background by animateColorAsState(if (isLit) Notee.colors.accent else Notee.colors.cardBg)
    val tint by animateColorAsState(if (isLit) Notee.colors.onAccent else Notee.colors.textMuted)
    val label = stringResource(Res.string.composition_insert_block)
    DisposableEffect(isLit) {
        onHoverChange(isLit)
        onDispose { onHoverChange(false) }
    }
    val entries = PaneInsertKind.entries.map { kind ->
        NoteeMenuEntry.Action(label = stringResource(kind.label), icon = kind.icon, onClick = { onInsert(kind) })
    }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(background)
                .border(1.dp, if (isLit) Color.Transparent else Notee.colors.borderSoft, CircleShape)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(interactionSource = interactionSource, indication = null, role = Role.Button) { onMenuOpenChange(true) }
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Icon(ToolbarIconPack.Plus, contentDescription = null, tint = tint, modifier = Modifier.size(12.dp))
        }
        NoteeMenu(
            expanded = isMenuOpen,
            onDismissRequest = { onMenuOpenChange(false) },
            entries = entries,
            at = null,
        )
    }
}

// True when the pointer stays down and does not move past the touch slop for the long-press delay,
// read without consuming, so that a tap or a scroll goes on as without it
private suspend fun AwaitPointerEventScope.staysDownAndStill(down: PointerInputChange): Boolean =
    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        var staysDown = true
        while (staysDown) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
            staysDown = change != null && change.pressed &&
                (change.position - down.position).getDistance() <= viewConfiguration.touchSlop
        }
        false
    } == null

// The pane's list of blocks: what their places are measured from. On a phone a press outside the
// selected block unselects it, once the blocks under the press have read it
internal fun Modifier.paneBlocksList(blocks: PaneBlocks): Modifier = this
    .onGloballyPositioned { blocks.listCoordinates = it }
    .pointerInput(blocks) {
        if (!blocks.isTouch) return@pointerInput
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type != PointerEventType.Press) continue
                blocks.isPressOnTheSelected = false
                awaitPointerEvent(PointerEventPass.Main)
                if (!blocks.isPressOnTheSelected) blocks.selected = null
            }
        }
    }

// While a block is dragged near the top or the bottom of the pane, the pane scrolls, faster nearer
// the edge, and the landing line follows the blocks that come
@Composable
internal fun PaneBlocksAutoScroll(blocks: PaneBlocks, state: LazyListState) {
    val drag = blocks.drag ?: return
    val density = LocalDensity.current
    LaunchedEffect(drag) {
        val edge = with(density) { 56.dp.toPx() }
        val fastest = with(density) { 16.dp.toPx() }
        while (true) {
            withFrameNanos { }
            val height = state.layoutInfo.viewportSize.height.toFloat()
            val y = drag.pointerY
            val step = when {
                y < edge -> -fastest * ((edge - y) / edge).coerceAtMost(1f)
                y > height - edge -> fastest * ((y - height + edge) / edge).coerceAtMost(1f)
                else -> 0f
            }
            if (step != 0f) state.scrollBy(step)
            drag.landing = blocks.landingOf(drag)
        }
    }
}
