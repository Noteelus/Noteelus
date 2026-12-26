package com.melanoxy.noteelus.feature.shell.explorer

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
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.input.pointer.isShiftPressed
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
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.PinnableContainer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.tree.BonsaiScope
import com.melanoxy.noteelus.core.designsystem.tree.node.BranchNode
import com.melanoxy.noteelus.core.designsystem.utils.awaitMoveBeyondTheSlop
import com.melanoxy.noteelus.core.designsystem.utils.follow
import com.melanoxy.noteelus.core.designsystem.tree.node.Node
import com.melanoxy.noteelus.core.designsystem.tree.tree.Tree
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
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
): ExplorerDrop? = explorerDropAt(y, listOf(dragged), nodes, bounds, listHeight)

// The same for several rows carried together, the first one's kind leading: a row that can take
// them all, the root's empty space if it takes them all, a gap between rows when they are of one
// kind and the neighbour is none of them
fun explorerDropAt(
    y: Float,
    carried: List<ExplorerElement>,
    nodes: List<Node<ExplorerElement>>,
    bounds: (Node<ExplorerElement>) -> Rect?,
    listHeight: Float,
): ExplorerDrop? {
    val dragged = carried.firstOrNull() ?: return null
    val laidOut = nodes.indices.filter { bounds(nodes[it]) != null }
    val root = ExplorerDrop.Into(null).takeIf { canTakeAll(null, carried) }
    if (laidOut.isEmpty()) return root
    val index = laidOut.firstOrNull { y < bounds(nodes[it])!!.bottom }
        ?: return root.takeIf { y <= listHeight && laidOut.last() == nodes.lastIndex }
    val row = bounds(nodes[index])!!
    val gap = { at: Int -> if (canGoBesideAll(carried)) gapAt(at, dragged, carried, nodes, bounds) else null }
    // The rows' own spacing, between two of them, is the gap there
    if (y < row.top) return gap(index)
    val content = nodes[index].content
    return if (canTakeAll(content, carried)) {
        when {
            y < row.top + row.height / 4 -> gap(index)
            y > row.bottom - row.height / 4 -> gap(index + 1)
            else -> ExplorerDrop.Into(content)
        }
    } else {
        gap(if (y < row.center.y) index else index + 1)
    }
}

// The gap above the row at index (the list's size: under the last row). It is before the row
// under it when that row is of the dragged kind, else after the row above it, or after the
// container or folder whose rows end there, the nearest first. Under a row carried too, the gap
// is after the row above it
private fun gapAt(
    index: Int,
    dragged: ExplorerElement,
    carried: List<ExplorerElement>,
    nodes: List<Node<ExplorerElement>>,
    bounds: (Node<ExplorerElement>) -> Rect?,
): ExplorerDrop.Beside? {
    val below = nodes.getOrNull(index)
    val above = nodes.getOrNull(index - 1)
    val y = below?.let(bounds)?.top ?: above?.let(bounds)?.bottom ?: return null
    val isSeveral = carried.size > 1
    if (below != null && below.content.isOfTheKindOf(dragged)) {
        val before = besideOrNull(dragged, carried, nodes, index, isAfter = false, y)
        if (before != null || !isSeveral || carried.none { it.key == below.content.key }) return before
    }
    var candidate = index - 1
    while (candidate >= 0) {
        val node = nodes[candidate]
        if (below != null && below.depth > node.depth) return null // the gap is inside this row's content
        if (node.content.isOfTheKindOf(dragged)) return besideOrNull(dragged, carried, nodes, candidate, isAfter = true, y)
        candidate = parentIndexOf(nodes, candidate) ?: return null
    }
    return null
}

private fun ExplorerElement.isOfTheKindOf(other: ExplorerElement) = this::class == other::class

// Beside the row at index, unless that row is carried, or the one dragged alone is already its
// neighbour there
private fun besideOrNull(dragged: ExplorerElement, carried: List<ExplorerElement>, nodes: List<Node<ExplorerElement>>, index: Int, isAfter: Boolean, y: Float): ExplorerDrop.Beside? {
    val node = nodes[index]
    if (carried.any { it.key == node.content.key }) return null
    if (carried.size == 1) {
        val neighbour = siblingOf(nodes, index, if (isAfter) 1 else -1)
        if (neighbour?.content?.key == dragged.key) return null
    }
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
    val spacePills = HashMap<Long, LayoutCoordinates>()
    var activeSpaceId: Long? = null
    var onDrop: (List<ExplorerElement>, ExplorerDrop) -> Unit = { _, _ -> }
    var onDropToSpace: (List<ExplorerElement>, Long) -> Unit = { _, _ -> }
    var externalCanvasCoords: LayoutCoordinates? = null
    var onDropToExternalCanvas: ((List<ExplorerElement>, Offset) -> Unit)? = null
    var externalCanvasLocalDropPos: Offset? by mutableStateOf(null)
        private set
    // The rows a drag started on this one carries: the selection when the row is in it
    var carriedFrom: (Node<ExplorerElement>) -> List<ExplorerElement> = { listOf(it.content) }

    var dragged by mutableStateOf<Node<ExplorerElement>?>(null)
        private set
    // The rows carried with it, the dragged one among them, in the order of the tree
    var carried by mutableStateOf<List<ExplorerElement>>(emptyList())
        private set
    var drop by mutableStateOf<ExplorerDrop?>(null)
        private set
    var targetSpaceId by mutableStateOf<Long?>(null)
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
        carried = carriedFrom(node).ifEmpty { listOf(node.content) }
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
        val listCoords = listCoordinates?.takeIf { it.isAttached } ?: return
        if (spacePills.isNotEmpty()) {
            val rootPointer = listCoords.localToRoot(pointer)
            val hoveredSpace = spacePills.entries.firstOrNull { (spaceId, coords) ->
                spaceId != activeSpaceId && coords.isAttached && coords.boundsInRoot().contains(rootPointer)
            }?.key
            if (hoveredSpace != null) {
                targetSpaceId = hoveredSpace
                drop = null
                return
            }
        }
        targetSpaceId = null
        val extCoords = externalCanvasCoords?.takeIf { it.isAttached }
        val extHandler = onDropToExternalCanvas
        if (extCoords != null && extHandler != null) {
            val rootPointer = listCoords.localToRoot(pointer)
            val bounds = extCoords.boundsInRoot()
            if (bounds.contains(rootPointer) && carried.any { it is NoteElement && it.container?.isKeychain != true }) {
                val origin = extCoords.localToRoot(Offset.Zero)
                externalCanvasLocalDropPos = Offset(rootPointer.x - origin.x, rootPointer.y - origin.y)
                drop = null
                return
            }
        }
        externalCanvasLocalDropPos = null
        val nodes = tree?.nodes ?: return
        val height = listCoords.size.height.toFloat()
        val width = listCoords.size.width.toFloat()
        drop = if (pointer.x < 0f || pointer.x > width) null
        else explorerDropAt(pointer.y, carried.ifEmpty { listOf(node.content) }, nodes, ::boundsOf, height)
    }

    // Lands where the line or the light shows, if anything shows
    fun finish() {
        val rows = carried
        val landing = drop
        val dropSpace = targetSpaceId
        val extDropPos = externalCanvasLocalDropPos
        val extHandler = onDropToExternalCanvas
        val isDragging = dragged != null
        end()
        if (isDragging && rows.isNotEmpty() && extDropPos != null && extHandler != null) {
            extHandler(rows, extDropPos)
        } else if (isDragging && rows.isNotEmpty() && dropSpace != null) {
            onDropToSpace(rows, dropSpace)
        } else if (isDragging && rows.isNotEmpty() && landing != null) {
            onDrop(rows, landing)
        }
    }

    // Nothing moves: Esc, or the gesture taken away
    fun end() {
        dragged = null
        carried = emptyList()
        drop = null
        targetSpaceId = null
        externalCanvasLocalDropPos = null
        pin?.release()
        pin = null
    }
}

val LocalExplorerDrag = compositionLocalOf<ExplorerDrag?> { null }

// The list the rows are measured from, which takes Esc while a row is dragged, and the selection's
// keys otherwise. It takes the focus when a click on a row does not take the user into a note
fun Modifier.explorerDragList(drag: ExplorerDrag, onKey: (KeyEvent) -> Boolean = { false }): Modifier = this
    .onGloballyPositioned { drag.listCoordinates = it }
    .focusRequester(drag.focus)
    .onPreviewKeyEvent { event ->
        val isEsc = drag.dragged != null && event.key == Key.Escape
        if (isEsc && event.type == KeyEventType.KeyDown) drag.end()
        isEsc || (drag.dragged == null && onKey(event))
    }
    .focusable()

// How much stronger than a menu's lit entry a selected row is: an icon button's hover
const val SELECTED_ROW_LIT = 1.3f

private val NoSelection: State<Set<String>> = mutableStateOf(emptySet())

// One row: where it is, the gesture that takes it, dimmed while it is the one dragged and lit while
// it would take it. Both are drawn only then: a layer at rest would change the other rows' pixels
@Composable
fun Modifier.explorerDragRow(
    drag: ExplorerDrag,
    node: Node<ExplorerElement>,
    pinnable: PinnableContainer?,
    onLongPressLifted: (Node<ExplorerElement>) -> Unit,
    // The rows selected together, read only where the row is drawn
    selection: State<Set<String>> = NoSelection,
    // A press with Cmd (Ctrl) or Shift: true when it was taken, and the row's own click then never comes
    onModifiedPress: (Node<ExplorerElement>, PointerKeyboardModifiers) -> Boolean = { _, _ -> false },
    // Inline title editing: pointer events stay inside the text field instead of dragging/selecting the row
    isEditing: (Node<ExplorerElement>) -> Boolean = { false },
): Modifier {
    val lit = Notee.colors.menuLit
    val corner = with(LocalDensity.current) { 4.dp.toPx() }
    return this
        .onGloballyPositioned { drag.rows[node.key] = it }
        .pointerInput(node) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.type != PointerEventType.Press || !event.buttons.isPrimaryPressed) continue
                    if (isEditing(node)) continue
                    val modifiers = event.keyboardModifiers
                    if (!modifiers.isCommandPressed() && !modifiers.isShiftPressed) continue
                    if (onModifiedPress(node, modifiers)) event.changes.forEach { it.consume() }
                }
            }
        }
        .drawWithContent {
            val key = node.content.key
            if (key in selection.value) {
                // A menu's lit entry, under the row; the open note's own mark is drawn over it
                drawRoundRect(lit.copy(alpha = lit.alpha * SELECTED_ROW_LIT), cornerRadius = CornerRadius(corner))
            }
            if (drag.dragged === node || (drag.dragged != null && drag.carried.any { it.key == key })) {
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
                if (isEditing(node)) return@awaitEachGesture
                val isTouch = down.type == PointerType.Touch
                if (!isTouch && !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
                // A finger first stays down for a long press: one that moves before scrolls, one
                // that lifts after it without moving opens the row's menu
                val moved = if (isTouch) {
                    if (!staysStillForALongPress(down)) return@awaitEachGesture
                    awaitMoveBeyondTheSlop(down, pass = PointerEventPass.Initial, consumeUp = true) ?: run {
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

// ---- WHAT IT DRAWS ----

// Over the list: the line between rows, the light of the root's empty space, and the light copy of
// the row under the pointer
@Composable
fun BoxScope.ExplorerDragOverlay(drag: ExplorerDrag, scope: BonsaiScope<ExplorerElement>) {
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
            .requiredHeight(maxOf(style.nodeIconSize, 22.dp))
    ) {
        node.iconComponent.invoke(scope, node)
        node.nameComponent.invoke(scope, node)
        // Several rows carried: how many, in a pill of the accent after the name
        val count = drag.carried.size
        if (count > 1) {
            Box(
                Modifier.padding(start = 6.dp).background(Notee.colors.accent, RoundedCornerShape(50))
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = count.toString(),
                    style = NoteeStyle().copy(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold),
                    color = Notee.colors.onAccent,
                    maxLines = 1,
                )
            }
        }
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
