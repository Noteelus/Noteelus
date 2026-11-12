package com.melanoxy.noteelus.ui.components.fileTree

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.PinnableContainer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.fileTree.node.BranchNode
import com.melanoxy.noteelus.ui.components.fileTree.node.Node
import com.melanoxy.noteelus.ui.components.fileTree.tree.Tree
import com.melanoxy.noteelus.ui.theme.Notee
import kotlinx.coroutines.delay

// Drag and drop in the explorer's tree (lot E). A row is taken by a small move of the mouse, or by a
// long press of a finger, so that a click still opens it, a right click its menu and a touch still
// scrolls. It follows the pointer as a light copy while the tree stays where it is. Between two rows
// a line in the accent shows where it would land among the rows of its kind; a row that can take it
// lights up as a menu's entry does. Esc, or a drop where nothing can take it, moves nothing

// Where a dragged row would land: onto a folder or a container (null: the root's empty space), or
// beside a row of its kind, the line drawn at y in the list, indented to that row's depth
sealed interface ExplorerDrop {
    data class Into(val target: ExplorerElement?) : ExplorerDrop
    data class Beside(val neighbour: ExplorerElement, val isAfter: Boolean, val depth: Int = 0, val y: Float = 0f) : ExplorerDrop
}

// A closed folder or container the pointer rests on opens after this long
const val EXPLORER_DRAG_OPEN_MILLIS = 700L

// What can be dropped onto what: a note onto a folder or a container, a folder onto a container,
// never where it already is. A container goes in nothing, a folder in no folder
fun ExplorerElement.canTake(dragged: ExplorerElement): Boolean = when (dragged) {
    is NoteElement -> (this is FolderElement || this is ContainerElement) && notePlace != dragged.notePlace
    is FolderElement -> this is ContainerElement && dragged.container?.id != id
    is ContainerElement -> false
}

// The root's empty space takes a folder out of its container. A note is never at the root itself
fun ExplorerElement.canGoToTheRoot(): Boolean = this is FolderElement && container != null

// The landing under the pointer, at y in the list, among the rows shown in order. bounds gives a
// row's place in the list, null for a row not laid out. Over a row that can take it, its middle
// half drops into it and its quarters at the top and the bottom between rows; over another row,
// each half is the gap on its side. Under the last row is the root's empty space
fun explorerDropAt(
    y: Float,
    dragged: ExplorerElement,
    nodes: List<Node<ExplorerElement>>,
    bounds: (Node<ExplorerElement>) -> Rect?,
    listHeight: Float,
): ExplorerDrop? {
    val laidOut = nodes.indices.filter { bounds(nodes[it]) != null }
    val root = ExplorerDrop.Into(null).takeIf { dragged.canGoToTheRoot() }
    if (laidOut.isEmpty()) return root
    val index = laidOut.firstOrNull { y < bounds(nodes[it])!!.bottom }
        ?: return root.takeIf { y <= listHeight && laidOut.last() == nodes.lastIndex }
    val row = bounds(nodes[index])!!
    // The rows' own spacing, between two of them, is the gap there
    if (y < row.top) return gapAt(index, dragged, nodes, bounds)
    val content = nodes[index].content
    return if (content.key != dragged.key && content.canTake(dragged)) {
        when {
            y < row.top + row.height / 4 -> gapAt(index, dragged, nodes, bounds)
            y > row.bottom - row.height / 4 -> gapAt(index + 1, dragged, nodes, bounds)
            else -> ExplorerDrop.Into(content)
        }
    } else {
        gapAt(if (y < row.center.y) index else index + 1, dragged, nodes, bounds)
    }
}

// The gap above the row at index (the list's size: under the last row). It is before the row
// under it when that row is of the dragged kind, else after the row above it, or after the
// container or folder whose rows end there, the nearest first
private fun gapAt(
    index: Int,
    dragged: ExplorerElement,
    nodes: List<Node<ExplorerElement>>,
    bounds: (Node<ExplorerElement>) -> Rect?,
): ExplorerDrop.Beside? {
    val below = nodes.getOrNull(index)
    val above = nodes.getOrNull(index - 1)
    val y = below?.let(bounds)?.top ?: above?.let(bounds)?.bottom ?: return null
    if (below != null && below.content.isOfTheKindOf(dragged)) {
        return besideOrNull(dragged, nodes, index, isAfter = false, y)
    }
    var candidate = index - 1
    while (candidate >= 0) {
        val node = nodes[candidate]
        if (below != null && below.depth > node.depth) return null // the gap is inside this row's content
        if (node.content.isOfTheKindOf(dragged)) return besideOrNull(dragged, nodes, candidate, isAfter = true, y)
        candidate = parentIndexOf(nodes, candidate) ?: return null
    }
    return null
}

private fun ExplorerElement.isOfTheKindOf(other: ExplorerElement) = this::class == other::class

// Beside the row at index, unless the dragged row is that row or already its neighbour there
private fun besideOrNull(dragged: ExplorerElement, nodes: List<Node<ExplorerElement>>, index: Int, isAfter: Boolean, y: Float): ExplorerDrop.Beside? {
    val node = nodes[index]
    if (node.content.key == dragged.key) return null
    val neighbour = siblingOf(nodes, index, if (isAfter) 1 else -1)
    if (neighbour?.content?.key == dragged.key) return null
    return ExplorerDrop.Beside(node.content, isAfter, node.depth, y)
}

// The row of the same kind and the same parent just before (step -1) or after (step 1) the one at
// index, the content of open rows skipped
private fun siblingOf(nodes: List<Node<ExplorerElement>>, index: Int, step: Int): Node<ExplorerElement>? {
    val node = nodes[index]
    var other = index + step
    while (other in nodes.indices) {
        val candidate = nodes[other]
        if (candidate.depth < node.depth) return null
        if (candidate.depth == node.depth) return candidate.takeIf { it.content.isOfTheKindOf(node.content) }
        other += step
    }
    return null
}

private fun parentIndexOf(nodes: List<Node<ExplorerElement>>, index: Int): Int? {
    val depth = nodes[index].depth
    return (index - 1 downTo 0).firstOrNull { nodes[it].depth < depth }
}

// ---- THE DRAG ----

// The drag of the explorer, one at a time. The rows' places are read only by the drag, so they are
// no state; the pointer is read only where it is drawn, so that a move composes nothing again
@Stable
class ExplorerDrag {
    var tree: Tree<ExplorerElement>? = null
    var listCoordinates: LayoutCoordinates? = null
    var overlayCoordinates: LayoutCoordinates? = null
    val rows = HashMap<String, LayoutCoordinates>()
    var onDrop: (ExplorerElement, ExplorerDrop) -> Unit = { _, _ -> }

    var dragged by mutableStateOf<Node<ExplorerElement>?>(null)
        private set
    var drop by mutableStateOf<ExplorerDrop?>(null)
        private set
    var pointer by mutableStateOf(Offset.Zero)
        private set

    // Where the row was in the list and where the pointer was when it was taken
    var startRow = Offset.Zero
        private set
    var startPointer = Offset.Zero
        private set
    private var pin: PinnableContainer.PinnedHandle? = null

    val focus = FocusRequester()

    fun boundsOf(node: Node<ExplorerElement>): Rect? {
        val list = listCoordinates?.takeIf { it.isAttached } ?: return null
        val row = rows[node.key]?.takeIf { it.isAttached } ?: return null
        return list.localBoundingBoxOf(row, clipBounds = false)
    }

    fun start(node: Node<ExplorerElement>, pointer: Offset, pinnable: PinnableContainer?) {
        dragged = node
        startPointer = pointer
        startRow = boundsOf(node)?.topLeft ?: Offset.Zero
        pin = pinnable?.pin()
        moveTo(pointer)
    }

    fun moveTo(pointer: Offset) {
        this.pointer = pointer
        refresh()
    }

    // The rows moved under a still pointer, as when the list scrolls or a folder opens
    fun refresh() {
        val node = dragged ?: return
        val nodes = tree?.nodes ?: return
        val height = listCoordinates?.takeIf { it.isAttached }?.size?.height?.toFloat() ?: return
        val width = listCoordinates?.size?.width?.toFloat() ?: 0f
        drop = if (pointer.x < 0f || pointer.x > width) null
        else explorerDropAt(pointer.y, node.content, nodes, ::boundsOf, height)
    }

    // Lands where the line or the light shows, if anything shows
    fun finish() {
        val node = dragged
        val landing = drop
        end()
        if (node != null && landing != null) onDrop(node.content, landing)
    }

    // Nothing moves: Esc, or the gesture taken away
    fun end() {
        dragged = null
        drop = null
        pin?.release()
        pin = null
    }
}

// The list the rows are measured from, which takes Esc while a row is dragged
fun Modifier.explorerDragList(drag: ExplorerDrag): Modifier = this
    .onGloballyPositioned { drag.listCoordinates = it }
    .focusRequester(drag.focus)
    .onPreviewKeyEvent { event ->
        val isEsc = drag.dragged != null && event.key == Key.Escape
        if (isEsc && event.type == KeyEventType.KeyDown) drag.end()
        isEsc
    }
    .focusable(enabled = drag.dragged != null)

// One row: where it is, the gesture that takes it, dimmed while it is the one dragged and lit while
// it would take it. Both are drawn only then: a layer at rest would change the other rows' pixels
@Composable
fun Modifier.explorerDragRow(
    drag: ExplorerDrag,
    node: Node<ExplorerElement>,
    pinnable: PinnableContainer?,
    onLongPressLifted: (Node<ExplorerElement>) -> Unit,
): Modifier {
    val lit = Notee.colors.menuLit
    val corner = with(LocalDensity.current) { 4.dp.toPx() }
    return this
        .onGloballyPositioned { drag.rows[node.key] = it }
        .drawWithContent {
            if (drag.dragged === node) {
                drawContext.canvas.saveLayer(Rect(Offset.Zero, size), Paint().apply { alpha = CUT_ROW_ALPHA })
                drawContent()
                drawContext.canvas.restore()
            } else {
                drawContent()
            }
            if ((drag.drop as? ExplorerDrop.Into)?.target?.key == node.content.key) {
                // The pressed entry's tone, as a dragged row is held over it
                drawRoundRect(lit.copy(alpha = lit.alpha * 1.7f), cornerRadius = CornerRadius(corner))
            }
        }
        .pointerInput(drag, node) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val isTouch = down.type == PointerType.Touch
                if (!isTouch && !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
                // A finger first stays down for a long press: one that moves before scrolls, one
                // that lifts after it without moving opens the row's menu
                val moved = if (isTouch) {
                    if (!staysStillForALongPress(down)) return@awaitEachGesture
                    awaitMoveBeyondTheSlop(down) ?: run {
                        onLongPressLifted(node)
                        return@awaitEachGesture
                    }
                } else {
                    awaitMoveBeyondTheSlop(down) ?: return@awaitEachGesture
                }
                val inList = { position: Offset ->
                    val list = drag.listCoordinates?.takeIf { it.isAttached }
                    val row = drag.rows[node.key]?.takeIf { it.isAttached }
                    if (list != null && row != null) list.localPositionOf(row, position) else null
                }
                val start = inList(moved.position) ?: return@awaitEachGesture
                drag.start(node, start, pinnable)
                try {
                    val isUp = follow(moved.id) { change ->
                        if (drag.dragged === node) inList(change.position)?.let(drag::moveTo)
                    }
                    if (isUp && drag.dragged === node) drag.finish()
                } finally {
                    if (drag.dragged === node) drag.end()
                }
            }
        }
}

// True when the finger stays down and still for the long-press delay. Read without consuming, so
// that a tap or a scroll goes on as without it
private suspend fun AwaitPointerEventScope.staysStillForALongPress(down: PointerInputChange): Boolean =
    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        var isStill = true
        while (isStill) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
            isStill = change != null && change.pressed &&
                (change.position - down.position).getDistance() <= viewConfiguration.touchSlop
        }
        false
    } == null

// The first move of the pointer past the slop, consumed so that the row's click does not come;
// null when it lifts before. The row's own click may have taken the events: they are read anyway
private suspend fun AwaitPointerEventScope.awaitMoveBeyondTheSlop(down: PointerInputChange): PointerInputChange? {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return null
        if (!change.pressed) return null
        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
            change.consume()
            return change
        }
    }
}

// Follows the pointer until it lifts, true then, false when it goes away
private suspend fun AwaitPointerEventScope.follow(id: PointerId, onMove: (PointerInputChange) -> Unit): Boolean {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == id } ?: return false
        if (!change.pressed) return true
        change.consume()
        onMove(change)
    }
}

// ---- WHAT IT DRAWS ----

// Over the list: the line between rows, the light of the root's empty space, and the light copy of
// the row under the pointer
@Composable
internal fun BoxScope.ExplorerDragOverlay(drag: ExplorerDrag, scope: BonsaiScope<ExplorerElement>) {
    val node = drag.dragged ?: return
    val accent = Notee.colors.accent
    val lit = Notee.colors.menuLit
    val style = scope.style
    fun listOffset(): Offset {
        val here = drag.overlayCoordinates?.takeIf { it.isAttached } ?: return Offset.Zero
        val list = drag.listCoordinates?.takeIf { it.isAttached } ?: return Offset.Zero
        return here.localPositionOf(list, Offset.Zero)
    }
    Box(
        Modifier
            .matchParentSize()
            .onGloballyPositioned { drag.overlayCoordinates = it }
            .drawBehind {
                val origin = listOffset()
                val listSize = drag.listCoordinates?.takeIf { it.isAttached }?.size ?: return@drawBehind
                when (val drop = drag.drop) {
                    is ExplorerDrop.Beside -> {
                        // Where the icons of the rows of that depth start
                        val x = (style.toggleIconSize * drop.depth + style.nodeIconSize + 4.dp).toPx()
                        landingLine(accent, Offset(origin.x + x, origin.y + drop.y), origin.x + listSize.width - 12.dp.toPx())
                    }
                    is ExplorerDrop.Into -> if (drop.target == null) {
                        val last = drag.tree?.nodes?.lastOrNull()?.let(drag::boundsOf)
                        val top = (last?.bottom ?: 0f) + 2.dp.toPx()
                        val inset = 4.dp.toPx()
                        drawRoundRect(
                            lit,
                            topLeft = Offset(origin.x + inset, origin.y + top),
                            size = Size(listSize.width - inset * 2, listSize.height - top - inset),
                            cornerRadius = CornerRadius(6.dp.toPx()),
                        )
                    }
                    null -> Unit
                }
            }
    )
    // The light copy: the row's icon and name on a tooltip's card, where the row was taken, moved
    // as the pointer moves
    val shape = RoundedCornerShape(6.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .align(Alignment.TopStart)
            .graphicsLayer {
                val at = listOffset() + drag.startRow + (drag.pointer - drag.startPointer)
                translationX = at.x
                translationY = at.y
                alpha = 0.9f
                shadowElevation = 4.dp.toPx()
                this.shape = shape
                clip = true
            }
            .background(Notee.colors.menuBg, shape)
            .border(0.5.dp, Notee.colors.menuBorder, shape)
            .padding(style.nodePadding)
            .padding(end = 4.dp)
            .requiredHeight(style.nodeIconSize)
    ) {
        node.iconComponent.invoke(scope, node)
        node.nameComponent.invoke(scope, node)
    }
}

// The pane's landing line: a dot where it starts, then a thin line in the accent to the right
private fun DrawScope.landingLine(color: Color, start: Offset, endX: Float) {
    val dot = 3.dp.toPx()
    drawCircle(color, radius = dot, center = Offset(start.x + dot, start.y))
    drawLine(color, Offset(start.x + dot * 2, start.y), Offset(endX, start.y), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
}

// A closed folder or container lit for the pointer opens once it rests there; near the list's top or
// bottom the list scrolls, faster nearer the edge, and the landing follows the rows that come
@Composable
fun ExplorerDragEffects(drag: ExplorerDrag, tree: Tree<ExplorerElement>, listState: LazyListState) {
    val dragged = drag.dragged ?: return
    val litKey = (drag.drop as? ExplorerDrop.Into)?.target?.key
    LaunchedEffect(litKey) {
        if (litKey == null) return@LaunchedEffect
        delay(EXPLORER_DRAG_OPEN_MILLIS)
        val node = tree.nodes.firstOrNull { it.content.key == litKey } as? BranchNode ?: return@LaunchedEffect
        if (!node.isExpanded) {
            tree.expandNode(node)
            withFrameNanos { }
            withFrameNanos { }
            drag.refresh()
        }
    }
    val density = LocalDensity.current
    LaunchedEffect(dragged) {
        val edge = with(density) { 32.dp.toPx() }
        val fastest = with(density) { 10.dp.toPx() }
        while (true) {
            withFrameNanos { }
            val height = listState.layoutInfo.viewportSize.height.toFloat()
            val y = drag.pointer.y
            val step = when {
                y < edge -> -fastest * ((edge - y) / edge).coerceAtMost(1f)
                y > height - edge -> fastest * ((y - height + edge) / edge).coerceAtMost(1f)
                else -> 0f
            }
            if (step != 0f && listState.scrollBy(step) != 0f) drag.refresh()
        }
    }
}
