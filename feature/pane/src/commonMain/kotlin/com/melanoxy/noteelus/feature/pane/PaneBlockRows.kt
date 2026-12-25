package com.melanoxy.noteelus.feature.pane

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import com.melanoxy.noteelus.core.designsystem.utils.LocalDragKeys
import com.melanoxy.noteelus.core.designsystem.utils.RegisterDragEsc
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.utils.notSystemGestures
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeMinSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_move_block
import com.melanoxy.noteelus.core.resources.composition_move_item
import com.melanoxy.noteelus.core.resources.composition_move_line
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

// The rows of a block that a handle each moves, as the owner asked on 12 November: the lines of a
// paragraph and the items of a list. Each is where it is in its block's frame, so that scrolling the
// pane changes none of them. They are read where the handles are placed and where the band is drawn,
// never while composing: the handles' layer composes again only when their count changes

// One row: from its top to its bottom, the middle of its first line where its handle stands, where
// its text starts, or its mark for an item, its level, and the last row it takes: an item takes the
// items under it
data class PaneRow(
    val top: Float,
    val bottom: Float,
    val lineCenter: Float,
    val left: Float,
    val level: Int = 0,
    val last: Int,
)

// What a handle under the pointer, or a drag, or a menu open lights: the whole block for no piece
data class PaneLit(val key: String, val piece: PanePiece?)

// The rows of one block, as the paragraph or the list inside its frame last laid them out
class PaneRows {
    // The frame they are measured in
    var frame: LayoutCoordinates? = null

    var isList = false

    var rows by mutableStateOf<List<PaneRow>>(emptyList())
        private set

    // A paragraph: how many lines its part of the note has, its text as laid out, and where it is.
    // A text that shows another count of lines shows no line handles
    var paragraphLines = 0
    private var layout: TextLayoutResult? = null
    private var text: LayoutCoordinates? = null

    // A list: each item's row, each item's level and how far a level indents
    var levels: List<Int> = emptyList()
    var levelWidth = 0f
    private val items = HashMap<Int, LayoutCoordinates>()

    // The rows typed in now: a long press there selects their text, as in any field, and moves nothing
    private val editing = HashSet<Int>()

    fun laidOut(layout: TextLayoutResult) {
        this.layout = layout
        update()
    }

    fun placed(coordinates: LayoutCoordinates) {
        text = coordinates
        update()
    }

    fun placeItem(index: Int, coordinates: LayoutCoordinates) {
        items[index] = coordinates
        update()
    }

    fun forgetItem(index: Int, coordinates: LayoutCoordinates?) {
        if (items[index] === coordinates) items.remove(index)
        update()
    }

    fun setEditing(index: Int, isEditing: Boolean) {
        if (isEditing) editing += index else editing -= index
    }

    // The rows as they are laid out now. Equal rows change nothing: the state keeps the old ones
    fun update() {
        rows = if (isList) listRows() else paragraphRows()
    }

    // The piece a press at this point of the frame holds: the row under it, null where none is or
    // where its text is typed in
    fun pieceAt(position: Offset): PanePiece? {
        val all = rows
        val index = all.indices.firstOrNull { position.y < hitBottomOf(it) } ?: return null
        if (index in editing || !isList && editing.isNotEmpty()) return null
        return PanePiece(isList, index, all.size)
    }

    // Where the area of the row at index ends: halfway to the next row, the block's end for the last.
    // The rows may have changed before the handles that read them are composed again: a row that is
    // gone has an empty area
    fun hitBottomOf(index: Int): Float {
        val all = rows
        return when {
            index > all.lastIndex -> 0f
            index == all.lastIndex -> Float.MAX_VALUE
            else -> (all[index].bottom + all[index + 1].top) / 2
        }
    }

    fun hitTopOf(index: Int): Float {
        val all = rows
        return when {
            index > all.lastIndex -> 0f
            index <= 0 -> 0f
            else -> (all[index - 1].bottom + all[index].top) / 2
        }
    }

    // What a handle moves, in the frame: the whole block for no piece, else the row's lines and the
    // rows it takes, from where its text or its mark starts
    fun extentOf(piece: PanePiece?, size: Size): Rect? {
        if (piece == null) return Rect(Offset.Zero, size)
        val all = rows
        val row = all.getOrNull(piece.index) ?: return null
        val last = all.getOrNull(row.last) ?: row
        return Rect(row.left, row.top, size.width, last.bottom)
    }

    // Each line of the note's paragraph, from the line ends of the shown text, a value's own left out
    private fun paragraphRows(): List<PaneRow> {
        val laidOut = layout ?: return emptyList()
        val placed = text?.takeIf { it.isAttached } ?: return emptyList()
        val frame = frame?.takeIf { it.isAttached } ?: return emptyList()
        if (paragraphLines < 1) return emptyList()
        val shown = laidOut.layoutInput.text
        val values = shown.getStringAnnotations(NOTEE_ATOMIC_TAG, 0, shown.length)
        val starts = mutableListOf(0)
        val ends = mutableListOf<Int>()
        var at = 0
        while (at < shown.length) {
            val char = shown[at]
            if ((char == '\n' || char == '\r') && values.none { at >= it.start && at < it.end }) {
                ends += at
                at += if (char == '\r' && shown.getOrNull(at + 1) == '\n') 2 else 1
                starts += at
            } else at++
        }
        ends += shown.length
        if (starts.size != paragraphLines) return emptyList()
        val origin = frame.localPositionOf(placed, Offset.Zero)
        return starts.indices.map { line ->
            val first = laidOut.getLineForOffset(starts[line])
            val last = laidOut.getLineForOffset(maxOf(starts[line], ends[line] - 1))
            val top = origin.y + laidOut.getLineTop(first)
            val baseline = origin.y + laidOut.getLineBaseline(first)
            PaneRow(
                top = top,
                bottom = origin.y + laidOut.getLineBottom(last),
                lineCenter = top + (baseline - top) * 0.65f,
                left = origin.x,
                last = line,
            )
        }
    }

    // Each item's row, from the start of its mark; an item takes the deeper items under it
    private fun listRows(): List<PaneRow> {
        val frame = frame?.takeIf { it.isAttached } ?: return emptyList()
        val count = levels.size
        return (0 until count).map { index ->
            val row = items[index]?.takeIf { it.isAttached } ?: return emptyList()
            val box = frame.localBoundingBoxOf(row, clipBounds = false)
            val baseline = row[FirstBaseline].takeIf { it != AlignmentLine.Unspecified }?.toFloat()
            var last = index
            while (last + 1 < count && levels[last + 1] > levels[index]) last++
            PaneRow(
                top = box.top,
                bottom = box.bottom,
                lineCenter = box.top + if (baseline != null) baseline * 0.65f else box.height / 2,
                left = box.left,
                level = levels[index],
                last = last,
            )
        }
    }
}

// The rows of the block a paragraph or a list is framed in, null outside the pane's blocks
internal val LocalPaneRows = staticCompositionLocalOf<PaneRows?> { null }

// The width of the grip of the whole block, at the left of the margin; the rows' handles take the rest
internal val GripWidth = 4.dp

// The band in the menus' lit tone behind what a handle moves, a little larger than it
internal fun DrawScope.drawPaneBand(extent: Rect, color: Color) {
    val outside = 4.dp.toPx()
    val above = 2.dp.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(extent.left - outside, extent.top - above),
        size = Size(extent.width + outside * 2, extent.height + above * 2),
        cornerRadius = CornerRadius(6.dp.toPx()),
    )
}

// The handles beside a block of several rows: the grip of the whole block along its left, and one
// handle per row, level with its first line. Each handle's area runs halfway to the next one, so
// that the pointer going down the margin goes from one to the next and the band never goes out
@Composable
internal fun BoxScope.PaneRowHandles(blocks: PaneBlocks, blockKey: String, dragger: PaneBlockDragger, rows: PaneRows, count: Int, modifier: Modifier) {
    Box(modifier.matchParentSize()) {
        PaneHandle(
            blocks = blocks, blockKey = blockKey, dragger = dragger, piece = null,
            label = stringResource(Res.string.composition_move_block),
            modifier = Modifier.alongTheRows(rows, GripWidth),
        ) { isLit -> PaneGripBar(isLit) }
        val label = stringResource(if (rows.isList) Res.string.composition_move_item else Res.string.composition_move_line)
        for (index in 0 until count) key(index) {
            val piece = remember(rows.isList, index, count) { PanePiece(rows.isList, index, count) }
            PaneHandle(
                blocks = blocks, blockKey = blockKey, dragger = dragger, piece = piece, label = label,
                modifier = Modifier.inTheRow(rows, index, left = GripWidth),
            ) { isLit -> PaneHandleDots(isLit, Modifier.levelWithTheRow(rows, index)) }
        }
    }
}

// The grip's place: the margin's left, from the first row's top to the last row's bottom
private fun Modifier.alongTheRows(rows: PaneRows, width: Dp) = layout { measurable, constraints ->
    val all = rows.rows
    val top = all.firstOrNull()?.top ?: 0f
    val bottom = all.lastOrNull()?.bottom ?: constraints.maxHeight.toFloat()
    val placeable = measurable.measure(Constraints.fixed(width.roundToPx(), (bottom - top).roundToInt().coerceAtLeast(0)))
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, top.roundToInt()) }
}

// A row handle's area: right of the grip, halfway to the rows around it
private fun Modifier.inTheRow(rows: PaneRows, index: Int, left: Dp) = layout { measurable, constraints ->
    val top = rows.hitTopOf(index).roundToInt()
    val bottom = rows.hitBottomOf(index).coerceAtMost(constraints.maxHeight.toFloat()).roundToInt()
    val start = left.roundToPx()
    val placeable = measurable.measure(Constraints.fixed((constraints.maxWidth - start).coerceAtLeast(0), (bottom - top).coerceAtLeast(0)))
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(start, top) }
}

// The dots of a row's handle, level with its first line inside its area
private fun Modifier.levelWithTheRow(rows: PaneRows, index: Int) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    val row = rows.rows.getOrNull(index)
    val center = if (row == null) placeable.height / 2f else row.lineCenter - rows.hitTopOf(index)
    val top = (center - placeable.height / 2f).roundToInt().coerceIn(0, (constraints.maxHeight - placeable.height).coerceAtLeast(0))
    // At the start of the area: its dots end as far from the text as a block handle's
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, top) }
}

// One handle: what is drawn in it lit while the pointer is on it or it is dragged, and, beside it,
// the band behind what it moves. A drag of it moves its piece, or the whole block for none
@Composable
internal fun PaneHandle(
    blocks: PaneBlocks,
    blockKey: String,
    dragger: PaneBlockDragger,
    piece: PanePiece?,
    label: String,
    modifier: Modifier,
    content: @Composable BoxScope.(isLit: Boolean) -> Unit,
) {
    var isHovered by remember { mutableStateOf(false) }
    val lit = remember(blockKey, piece) { PaneLit(blockKey, piece) }
    val isDragged by remember(blocks, blockKey, piece) {
        derivedStateOf { blocks.drag?.let { it.key == blockKey && it.piece == piece } == true }
    }
    val placed = remember { arrayOfNulls<LayoutCoordinates>(1) }
    // A handle that goes from the screen under the pointer, as its block fading out, tells no exit
    DisposableEffect(blocks, lit) { onDispose { if (blocks.lit == lit) blocks.lit = null } }

    fun inList(position: Offset): Offset? {
        val list = blocks.listCoordinates?.takeIf { it.isAttached } ?: return null
        val here = placed[0]?.takeIf { it.isAttached } ?: return null
        return list.localPositionOf(here, position)
    }

    Box(
        modifier = modifier
            .pointerHoverIcon(PointerIcon.Hand)
            .onGloballyPositioned { placed[0] = it }
            .semantics { contentDescription = label }
            // A phone's handle is at the screen's edge: a drag of it is the app's, never Back's
            .then(if (blocks.isTouch) Modifier.notSystemGestures() else Modifier)
            // The handle stands in the margin, out of its block's bounds: a finger that rests on it
            // keeps the block selected, or its handle would fade out under the finger, with the drag
            .pointerInput(blocks, blockKey, lit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        when (event.type) {
                            PointerEventType.Press -> if (blocks.selected == blockKey) blocks.isPressOnTheSelected = true
                            PointerEventType.Enter -> {
                                isHovered = true
                                if (!blocks.isTouch) blocks.lit = lit
                            }
                            PointerEventType.Exit -> {
                                isHovered = false
                                if (blocks.lit == lit) blocks.lit = null
                            }
                        }
                    }
                }
            }
            .pointerInput(blocks, blockKey, piece) {
                try {
                    detectDragGestures(
                        onDragStart = { start -> inList(start)?.let { dragger.start(it, piece) } },
                        onDrag = { change, _ ->
                            change.consume()
                            inList(change.position)?.let(dragger::to)
                        },
                        onDragEnd = dragger::drop,
                        onDragCancel = dragger::end,
                    )
                } finally {
                    // The handle went away during a drag
                    dragger.end()
                }
            }
            .then(
                if (!blocks.isTouch) Modifier else Modifier.pointerInput(blocks, blockKey) {
                    val slop = viewConfiguration.touchSlop
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type != PointerEventType.Press) continue
                            val down = event.changes.firstOrNull { it.pressed } ?: continue
                            if (down.type != PointerType.Touch) continue
                            val up = waitForUpOrCancellation(pass = PointerEventPass.Main)
                            if (up != null && !dragger.isDragging && (up.position - down.position).getDistance() < slop) {
                                blocks.menus?.openBlockMenu(blockKey)
                            }
                        }
                    }
                }
            ),
    ) {
        content(isHovered && !blocks.isTouch || isDragged)
    }
}

// Six dots, with a light background while lit
@Composable
internal fun PaneHandleDots(isLit: Boolean, modifier: Modifier = Modifier) {
    val background by animateColorAsState(if (isLit) Notee.colors.insetBg else Color.Transparent)
    val dots by animateColorAsState(if (isLit) Notee.colors.textMuted else Notee.colors.textHint)
    // Smaller than a block's, so that the handles of lines one under the other stay apart
    Box(
        modifier = modifier.size(width = 10.dp, height = 16.dp).clip(RoundedCornerShape(CornerShapeMinSize)).background(background),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(width = 6.dp, height = 9.dp)) {
            val radius = 1.dp.toPx()
            for (column in 0..1) for (row in 0..2) {
                drawCircle(dots, radius, Offset(radius + column * (size.width - 2 * radius), radius + row * (size.height - 2 * radius) / 2))
            }
        }
    }
}

// The grip of the whole block: a thin bar along its rows, thicker and darker while lit
@Composable
private fun BoxScope.PaneGripBar(isLit: Boolean) {
    val color by animateColorAsState(if (isLit) Notee.colors.textMuted else Notee.colors.textHint.copy(alpha = 0.8f))
    Box(
        Modifier
            .align(Alignment.Center)
            .fillMaxHeight()
            .width(if (isLit) 3.dp else 2.dp)
            .clip(RoundedCornerShape(50))
            .background(color)
    )
}

// Esc during a drag by a handle reaches the pane wherever the keys are, the editor or a paragraph
// typed in, which keep them through the drag. Only when nothing has the keys does the pane take
// them; without the screen's DragKeys, whenever the pane has none
@Composable
internal fun PaneDragFocus(
    blocks: PaneBlocks,
    takesFallbackKeys: Boolean = false,
    fallbackBufferId: Long? = null,
    isSearchBarVisible: Boolean = false,
    hasMultiSelection: Boolean = false,
    otherHasFocus: () -> Boolean = { false },
) {
    val keys = LocalDragKeys.current
    RegisterDragEsc(keys, isGoing = { blocks.drag?.takesEsc == true }, cancel = { blocks.cancelByKey() })
    val drag = blocks.drag
    val takesTheKeys = drag?.takesEsc == true
    val focus = remember { FocusRequester() }
    fun hasRealKeys() = if (keys != null) keys.hasKeys else blocks.hasFocus || otherHasFocus()
    Box(
        Modifier
            .size(0.dp)
            .focusProperties { canFocus = takesTheKeys || takesFallbackKeys }
            .focusRequester(focus)
            .onFocusChanged { state ->
                blocks.isFallbackFocus = state.isFocused
                keys?.isFallbackFocus = state.isFocused
            }
            .focusTarget()
    )
    LaunchedEffect(drag, takesFallbackKeys, fallbackBufferId, isSearchBarVisible, hasMultiSelection) {
        if (!takesTheKeys && !takesFallbackKeys) return@LaunchedEffect
        if (hasMultiSelection) return@LaunchedEffect
        if (!takesTheKeys) withFrameNanos { }
        if (!isSearchBarVisible && !hasRealKeys()) runCatching { focus.requestFocus() }
    }
}
