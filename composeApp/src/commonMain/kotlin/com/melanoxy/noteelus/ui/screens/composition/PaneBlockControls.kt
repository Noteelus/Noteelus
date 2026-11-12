package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.toSize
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
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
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
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeGalleryPlace
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.components.utils.notSystemGestures
import kotlin.math.roundToInt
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
    var isOneBlock: (itemKey: String, otherKey: String) -> Boolean = { _, _ -> false }
    var onAddPicturesBeside: (write: (embeds: List<String>) -> Boolean) -> Unit = {}
    var onGapClicked: (aboveKey: String?, belowKey: String?) -> Unit = { _, _ -> }

    // The mosaics of the pane, which a picture alone dragged over joins. Only a drag reads them
    val galleries = HashMap<String, PaneGalleryTarget>()

    // The items of the list that show the block of the item at index: more than one for a paragraph
    // with pictures, whose text and pictures are items of their own
    fun spanOf(group: List<String>, index: Int): IntRange {
        var first = index
        while (first > 0 && isOneBlock(group[first - 1], group[index])) first--
        var last = index
        while (last < group.lastIndex && isOneBlock(group[last + 1], group[index])) last++
        return first..last
    }

    // The pane's list, which every position below is in: it never moves while its blocks scroll
    var listCoordinates: LayoutCoordinates? = null

    // Where each block is laid out now. Only the drag reads it, so it is no state
    val bounds = HashMap<String, Rect>()

    var hovered by mutableStateOf<String?>(null)
    var hoveredGap by mutableStateOf<String?>(null)
    var selected by mutableStateOf<String?>(null)

    // A block whose controls reach over the next one, as a picture's pill of sizes under it
    var raised by mutableStateOf<String?>(null)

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
        current.isOverPictures = false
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

    // Files dragged from the system over the pane: a drag of no block of the list, which shows the
    // same landing line between its blocks and scrolls the pane the same way. Over a picture or a
    // gallery, the accent line where they would join it shows instead, as for a picture dragged
    // onto a mosaic. Started once, then only its pointer moves, so that the blocks are not composed
    // again at each move
    fun dragFilesTo(group: List<String>, pointer: Offset) {
        val current = drag?.takeIf { it.key == FILES_DRAG_KEY && it.group == group }
            ?: PaneDrag(FILES_DRAG_KEY, groupId = "", group = group, index = -1).also { drag = it }
        current.pointerY = pointer.y
        val list = listCoordinates?.takeIf { it.isAttached }
        val onto = list?.let { coordinates -> galleries.values.firstOrNull { it.place() != null && it.contains(coordinates, pointer) } }
        if (filesTarget !== onto) filesTarget?.joinAt = null
        filesTarget = onto
        onto?.joinAt = list?.let { onto.rankAt(it, pointer) }
        current.isOverPictures = onto != null
        current.landing = if (onto == null) landingOf(current) else null
    }

    // The picture or the gallery the files dragged over the pane would join
    private var filesTarget: PaneGalleryTarget? = null

    // Where the files would land: above a block, under the last one for no block, or into the
    // pictures shown; and the drag ends. Null when no files drag is on
    fun dropFiles(): FilesLanding? {
        val current = drag?.takeIf { it.key == FILES_DRAG_KEY } ?: return null
        val onto = filesTarget
        val at = onto?.joinAt
        endFilesDrag()
        val pictures = onto?.place()
        if (pictures != null && at != null) return FilesLanding(beforeKey = null, pictures = pictures, at = at)
        val gap = landingOf(current)
        return FilesLanding(gap?.let { current.group.getOrNull(it) })
    }

    fun endFilesDrag() {
        if (drag?.key == FILES_DRAG_KEY) drag = null
        filesTarget?.joinAt = null
        filesTarget = null
    }

    // No line while the dragged block would go elsewhere than between two blocks, as into a mosaic
    fun hideLanding() {
        drag?.isOverPictures = true
        drag?.landing = null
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
        val nearest = gap ?: (lastLaidOut + 1).takeIf { lastLaidOut >= 0 } ?: return null
        // A gap between two parts of one paragraph is the gap above that paragraph
        val landing = if (nearest < drag.group.size) spanOf(drag.group, nearest).first else nearest
        // Files come from outside the list: every gap takes them
        if (drag.index < 0) return landing
        val own = spanOf(drag.group, drag.index)
        return landing.takeIf { it < own.first || it > own.last + 1 }
    }
}

// The key of a drag of files from the system, which is no block of the pane
private const val FILES_DRAG_KEY = "\u0000files"

// Where files dropped on the pane land: above the block with this key, under the last for null, or
// into these pictures at the rank at
internal class FilesLanding(val beforeKey: String?, val pictures: NoteeGalleryPlace? = null, val at: Int = 0)

// Pictures of the pane something can be dropped on: where its tiles are in the pane's list, and what
// a drop at a rank writes. A mosaic of several takes a picture alone dragged onto it; files dropped
// take a picture alone too, as the place of one tile. joinAt is the rank the dragged picture or the
// files would take, drawn in the accent, read only where it is drawn
internal class PaneGalleryTarget(
    val coordinates: () -> LayoutCoordinates?,
    val slots: () -> List<Rect>,
    val join: (picture: NoteeGalleryPlace, at: Int) -> Boolean,
    val isMosaic: Boolean = true,
    // Where its pictures are in the note, null when read-only
    val place: () -> NoteeGalleryPlace? = { null },
) {
    var joinAt by mutableStateOf<Int?>(null)

    // Whether a point of the pane's list is over its pictures
    fun contains(list: LayoutCoordinates, at: Offset): Boolean {
        val box = coordinates()?.takeIf { it.isAttached } ?: return false
        val local = box.localPositionOf(list, at)
        return local.x >= 0f && local.y >= 0f && local.x <= box.size.width && local.y <= box.size.height
    }

    // The rank a picture dropped at a point of the pane's list takes: before the place under the
    // pointer, or after it on its right half; the nearest place when it is in none. A picture alone
    // is one place, its whole box
    fun rankAt(list: LayoutCoordinates, at: Offset): Int? {
        val box = coordinates()?.takeIf { it.isAttached } ?: return null
        val local = box.localPositionOf(list, at)
        val places = slots().takeIf { isMosaic }.orEmpty().ifEmpty { listOf(Rect(Offset.Zero, box.size.toSize())) }
        val slot = places.indexOfFirst { it.contains(local) }.takeIf { it >= 0 }
            ?: places.indices.minByOrNull { (places[it].center - local).getDistance() } ?: return null
        return if (local.x > places[slot].center.x) slot + 1 else slot
    }
}

// A block being dragged by its handle, in its list of blocks, and the gap it would land in
internal class PaneDrag(val key: String, val groupId: String, val group: List<String>, val index: Int) {
    var pointerY by mutableFloatStateOf(0f)
    var landing by mutableStateOf<Int?>(null)
    // Over pictures it would join instead, whose accent line shows: no line between the blocks then,
    // even as the pane scrolls under the pointer
    var isOverPictures = false
}

internal val LocalPaneBlocks = staticCompositionLocalOf<PaneBlocks?> { null }

// Monter and Descendre for the item's menu: null at the top or the bottom of its list
internal class PaneBlockMoves(val up: (() -> Unit)?, val down: (() -> Unit)?)

internal val LocalPaneBlockMoves = staticCompositionLocalOf<PaneBlockMoves?> { null }

// Told each time a block of the pane is measured or drawn, for the test that measures the app's
// work. Always null in the app, which then adds nothing to the blocks
internal interface PaneBlockProbe {
    fun measured(key: String)
    fun drawn(key: String)
}

internal val LocalPaneBlockProbe = staticCompositionLocalOf<PaneBlockProbe?> { null }

// Handed the pane's blocks, for a test that drags files over them as the system does, which a test
// cannot. Always null in the app
internal val LocalPaneBlocksTaker = staticCompositionLocalOf<((PaneBlocks) -> Unit)?> { null }

// True for a test that plays a phone on the desktop: the pane's blocks are then a touch screen's.
// Always null in the app, which asks the platform
internal val LocalPaneIsTouch = staticCompositionLocalOf<Boolean?> { null }

private fun Modifier.probed(probe: PaneBlockProbe?, key: String): Modifier = if (probe == null) this else this
    .layout { measurable, constraints ->
        probe.measured(key)
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
    .drawWithContent {
        probe.drawn(key)
        drawContent()
    }

// A drag of one block, by its handle or by the block itself, as a picture is: the block stays
// composed while the list scrolls it out of sight, and its list and rank are read when it starts
internal class PaneBlockDragger(private val blocks: PaneBlocks, private val key: String) {
    var pinnable: PinnableContainer? = null
    var groupId = ""
    var group: List<String> = emptyList()
    var index = 0
    private val pins = mutableListOf<PinnableContainer.PinnedHandle>()

    val isDragging get() = blocks.drag?.key == key

    // The pane's list, where the pointer is followed
    val listCoordinates get() = blocks.listCoordinates

    fun start(pointerY: Float) {
        pinnable?.pin()?.let(pins::add)
        blocks.startDrag(key, groupId, group, index, pointerY)
    }

    fun to(pointerY: Float) = blocks.dragTo(pointerY)

    // The block moves to where its line shows, if it shows one
    fun drop() {
        if (isDragging) blocks.drop()
        end()
    }

    // Nothing moves: Esc, a drop outside the pane, or the gesture taken away
    fun end() {
        if (isDragging) blocks.cancelDrag()
        pins.forEach { it.release() }
        pins.clear()
    }
}

internal val LocalPaneBlockDragger = staticCompositionLocalOf<PaneBlockDragger?> { null }

// One block of the pane, in its list: groupId names the list, the section that holds it or empty,
// and group is the keys of its blocks in order. Outside the pane, as in an export, it is only its
// content
@Composable
internal fun PaneBlockFrame(
    key: String,
    groupId: String,
    group: List<String>,
    index: Int,
    // An empty line of the note is no block: it has no handle and no +, and nothing lands on it. It
    // is framed all the same, so that typing on it makes it a paragraph without a new field
    isMovable: Boolean = true,
    // A block whose first line is no line of text, as a picture, a graph or a table: its handle
    // stands where it would beside a paragraph's first line, never level with a text deep inside
    isTall: Boolean = false,
    content: @Composable () -> Unit,
) {
    val blocks = LocalPaneBlocks.current
    if (blocks == null) {
        content()
        return
    }

    val drag = blocks.drag
    val isDragged = isMovable && drag?.key == key
    // The parts of one paragraph move as one block, and nothing goes between them
    val span = if (isMovable) blocks.spanOf(group, index) else index..index
    val joinsNext = index < span.last
    val isMoving = isDragged || drag != null && drag.groupId == groupId && blocks.isOneBlock(drag.key, key)
    var isInsertMenuOpen by remember { mutableStateOf(false) }
    var firstBaseline by remember { mutableIntStateOf(-1) }
    val paragraphBaseline = if (isTall) rememberParagraphBaseline() else -1
    var isPlusHovered by remember { mutableStateOf(false) }
    // Each block reads only whether it is the one pointed at: the pointer going from one block to
    // the next composes those two again, not every block of the pane
    val isPointedAt by remember(blocks, key) {
        derivedStateOf { if (blocks.isTouch) blocks.selected == key else blocks.hovered == key }
    }
    // The gap under a section's last block is the gap under the section too: the section's gap
    // shows both +, the block's indented as the block is
    val isLastInSection = isMovable && groupId.isNotEmpty() && index == group.lastIndex
    val isGapPointedAt by remember(blocks, key, groupId, isLastInSection) {
        derivedStateOf { blocks.hoveredGap == key || isLastInSection && blocks.hoveredGap == groupId }
    }
    val isRaised by remember(blocks, key) { derivedStateOf { blocks.raised == key } }
    // The handle shows beside the block the pointer is over, and the + in the margin of the gap
    // under it, instead of the handle, while the pointer is in that gap. A phone shows both on the
    // block a long press selected, the + in the middle of the gap
    val isAtThePlus = !blocks.isTouch && (isGapPointedAt || isPlusHovered || isInsertMenuOpen)
    val showsHandle = isMovable && (isDragged || (drag == null && isPointedAt && !isAtThePlus))
    val showsPlus = isMovable && (isInsertMenuOpen || drag == null && !joinsNext && (if (blocks.isTouch) isPointedAt else isAtThePlus))
    // The fades are read where they are drawn, so that a fade draws the handle or the + again
    // without composing the block again at each of its frames
    val handleAlpha = animateFloatAsState(if (showsHandle) 1f else 0f)
    val plusAlpha = animateFloatAsState(if (showsPlus) 1f else 0f)
    val isHandleDrawn by remember { derivedStateOf { handleAlpha.value > 0f } }
    val isPlusDrawn by remember { derivedStateOf { plusAlpha.value > 0f } }
    val contentAlpha by animateFloatAsState(if (isMoving) 0.35f else 1f)
    val accent = Notee.colors.accent

    val dragger = remember(blocks, key) { PaneBlockDragger(blocks, key) }
    dragger.pinnable = LocalPinnableContainer.current
    dragger.groupId = groupId
    dragger.group = group
    dragger.index = index

    // The same while the block's place in its list is the same: the menus of the block read it
    val moves = remember(blocks, key, group, span, isMovable) {
        PaneBlockMoves(
            up = if (isMovable && span.first > 0) ({ blocks.onMove(key, group[span.first - 1], false) }) else null,
            down = if (isMovable && span.last < group.lastIndex) ({ blocks.onMove(key, group[span.last + 1], true) }) else null,
        )
    }

    DisposableEffect(blocks, key) {
        onDispose {
            blocks.bounds.remove(key)
            if (blocks.hovered == key) blocks.hovered = null
            if (blocks.hoveredGap == key) blocks.hoveredGap = null
            // A block that leaves the pane while it is dragged lands nowhere
            if (blocks.drag?.key == key) blocks.cancelDrag()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            // Over the block under it while its + shows, which reaches into that block
            .zIndex(if (showsPlus || isDragged || isRaised) 1f else 0f)
            .onGloballyPositioned { coordinates ->
                val list = blocks.listCoordinates
                if (isMovable && list != null && list.isAttached && coordinates.isAttached) {
                    blocks.bounds[key] = list.localBoundingBoxOf(coordinates, clipBounds = false)
                }
            }
            .pointerInput(blocks, key, isMovable) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (!isMovable) {
                            // Over an empty line, the pointer is over no block
                            if (!blocks.isTouch && event.type == PointerEventType.Enter) blocks.hovered = null
                        } else if (blocks.isTouch) {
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
        // The gap under the block, where its + shows. It holds nothing else, so it takes no click
        // from the blocks around it, and the block's own parts come before it: the + of a section's
        // last block is in that part. A paragraph has none between its text and its pictures
        if (!joinsNext && isMovable) Box(
            modifier = Modifier
                .matchParentSize()
                .inGapBelow(BlockSpacing, Gutter)
                .then(if (isLastInSection) Modifier else Modifier.pointerInput(blocks, key) {
                    awaitPointerEventScope {
                        while (true) {
                            when (awaitPointerEvent().type) {
                                PointerEventType.Enter -> blocks.hoveredGap = key
                                PointerEventType.Exit -> if (blocks.hoveredGap == key) blocks.hoveredGap = null
                            }
                        }
                    }
                })
                // A click in the gap that the + did not take: next to a picture, a line there
                .pointerInput(blocks, key, group, index) {
                    awaitEachGesture {
                        awaitFirstDown()
                        val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                        if (!up.isConsumed) blocks.onGapClicked(key, group.getOrNull(index + 1))
                    }
                }
        ) {
            if (showsPlus || isPlusDrawn) {
                PaneBlockPlus(
                    isMenuOpen = isInsertMenuOpen,
                    onMenuOpenChange = { isInsertMenuOpen = it },
                    onHoverChange = { isPlusHovered = it },
                    onInsert = { kind -> blocks.onInsert(key, kind) },
                    modifier = Modifier
                        .align(if (blocks.isTouch) Alignment.Center else Alignment.CenterStart)
                        .wrapContentSize(unbounded = true)
                        .fadedBy(plusAlpha),
                )
            }
        }

        Box(
            Modifier
                .graphicsLayer { alpha = contentAlpha }
                .probed(LocalPaneBlockProbe.current, key)
                // The baseline of the block's first line of text, which its handle stands level with
                .onGloballyPositioned { coordinates ->
                    firstBaseline = if (isTall) paragraphBaseline
                    else coordinates[FirstBaseline].takeIf { it != AlignmentLine.Unspecified } ?: -1
                }
        ) {
            CompositionLocalProvider(LocalPaneBlockMoves provides moves.takeIf { isMovable }, LocalPaneBlockDragger provides dragger) {
                content()
            }
        }

        // The margin beside the block: the pointer stays over the block there, on its way to the
        // handle. The block is told apart by its own bounds, so the margin says it too. It draws
        // nothing until the block is pointed at
        Box(
            modifier = Modifier
                .matchParentSize()
                .inGutter(Gutter)
                .pointerInput(blocks, key, isMovable) {
                    awaitPointerEventScope {
                        while (true) {
                            when (awaitPointerEvent().type) {
                                PointerEventType.Enter, PointerEventType.Move -> if (!blocks.isTouch && isMovable) blocks.hovered = key
                                PointerEventType.Exit -> if (blocks.hovered == key) blocks.hovered = null
                            }
                        }
                    }
                }
        ) {
            if (showsHandle || isHandleDrawn) {
                PaneBlockHandle(
                    blocks = blocks,
                    key = key,
                    dragger = dragger,
                    firstBaseline = { firstBaseline },
                    modifier = Modifier.align(Alignment.TopCenter).fadedBy(handleAlpha),
                )
            }
        }
    }
}

// The baseline of a paragraph's first line, in pixels: a tall block's handle stands level with it.
// The pill of a picture's sizes, under it, has a line of text that would otherwise pull it down
@Composable
private fun rememberParagraphBaseline(): Int {
    val measurer = rememberTextMeasurer(cacheSize = 1)
    val style = NoteeStyle().copy(fontWeight = FontWeight.Normal)
    return remember(measurer, style) { measurer.measure("A", style).firstBaseline.roundToInt() }
}

// What Modifier.alpha draws, a layer clipped to its bounds while it is not opaque, with the alpha
// read in the drawing alone
internal fun Modifier.fadedBy(alpha: State<Float>): Modifier = graphicsLayer {
    this.alpha = alpha.value
    clip = alpha.value != 1f
}

// A thin line in the accent across the block, at y from its top, with a dot where it starts. The
// editor draws it from startX, where its text starts beside the line numbers
internal fun DrawScope.landingLine(color: Color, y: Float, startX: Float = 0f) {
    val stroke = 2.dp.toPx()
    val dot = 3.dp.toPx()
    drawCircle(color, radius = dot, center = Offset(startX + dot, y))
    drawLine(color, Offset(startX + dot * 2, y), Offset(size.width, y), strokeWidth = stroke, cap = StrokeCap.Round)
}

// Lays this out in the margin left of its parent, as tall as the parent
private fun Modifier.inGutter(width: Dp) = layout { measurable, constraints ->
    val gutter = width.roundToPx()
    val placeable = measurable.measure(Constraints.fixed(gutter, constraints.maxHeight))
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(-gutter, 0) }
}

// Level with the block's first line of text: its middle is about two thirds of the way down to the
// baseline, for a line of text as for a title. A tall block, as a picture, gets a paragraph's
// baseline; another block without text has it in its middle when it is short, at its top else. The baseline is read while laid out, so
// that it moves the handle without composing it again
private fun Modifier.besideTheFirstLine(firstBaseline: () -> Int) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    val baseline = firstBaseline()
    val top = when {
        baseline > 0 -> (baseline * 0.65f - placeable.height / 2f).toInt().coerceAtLeast(0)
        constraints.maxHeight < 48.dp.roundToPx() -> (constraints.maxHeight - placeable.height) / 2
        else -> 2.dp.roundToPx()
    }
    layout(placeable.width, placeable.height) { placeable.place(0, top) }
}

// Lays this out in the gap under its parent, from the margin left of it to its right edge
private fun Modifier.inGapBelow(gap: Dp, margin: Dp) = layout { measurable, constraints ->
    val left = margin.roundToPx()
    val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth + left, gap.roundToPx()))
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(-left, constraints.maxHeight) }
}

// Six dots, which a drag moves the block by
@Composable
private fun PaneBlockHandle(
    blocks: PaneBlocks,
    key: String,
    dragger: PaneBlockDragger,
    firstBaseline: () -> Int,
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

    fun yInList(position: Offset): Float? {
        val list = blocks.listCoordinates ?: return null
        val here = coordinates?.takeIf { it.isAttached } ?: return null
        return list.localPositionOf(here, position).y
    }

    Box(
        modifier = modifier
            .besideTheFirstLine(firstBaseline)
            .size(width = Gutter, height = 20.dp)
            .clip(RoundedCornerShape(CornerShapeMinSize))
            .background(background)
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .onGloballyPositioned { coordinates = it }
            .semantics { contentDescription = label }
            // A phone's handle is at the screen's edge: a drag of it is the app's, never Back's
            .then(if (blocks.isTouch) Modifier.notSystemGestures() else Modifier)
            // The handle stands in the margin, out of its block's bounds: a finger that rests on it
            // keeps the block selected, or its handle would fade out under the finger, with the drag
            .pointerInput(blocks, key) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press && blocks.selected == key) blocks.isPressOnTheSelected = true
                    }
                }
            }
            .pointerInput(blocks, key) {
                try {
                    detectDragGestures(
                        onDragStart = { start ->
                            val y = yInList(start) ?: return@detectDragGestures
                            dragger.start(y)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            yInList(change.position)?.let(dragger::to)
                        },
                        onDragEnd = dragger::drop,
                        onDragCancel = dragger::end,
                    )
                } finally {
                    // The handle went away during a drag
                    dragger.end()
                }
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
    var isHovered by remember { mutableStateOf(false) }
    val isLit = isHovered || isMenuOpen
    val background by animateColorAsState(if (isLit) Notee.colors.accent else Notee.colors.cardBg)
    val tint by animateColorAsState(if (isLit) Notee.colors.onAccent else Notee.colors.textMuted)
    val label = stringResource(Res.string.composition_insert_block)
    DisposableEffect(Unit) {
        onDispose { onHoverChange(false) }
    }
    // In three groups: what is written (text, title, list), what holds data (table, graph, field),
    // what lays out the page (picture, section, divider)
    val entries = PaneInsertKind.entries.flatMap { kind ->
        val entry = NoteeMenuEntry.Action(label = stringResource(kind.label), icon = kind.icon, onClick = { onInsert(kind) })
        if (kind == PaneInsertKind.Table || kind == PaneInsertKind.Picture) listOf(NoteeMenuEntry.Divider, entry) else listOf(entry)
    }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(background)
                .border(1.dp, if (isLit) Color.Transparent else Notee.colors.borderSoft, CircleShape)
                .pointerHoverIcon(PointerIcon.Hand)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            when (awaitPointerEvent(PointerEventPass.Initial).type) {
                                PointerEventType.Enter -> { isHovered = true; onHoverChange(true) }
                                PointerEventType.Exit -> { isHovered = false; onHoverChange(false) }
                            }
                        }
                    }
                }
                .clickable(interactionSource = interactionSource, indication = null, role = Role.Button) { onMenuOpenChange(true) }
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Icon(ToolbarIconPack.Plus, contentDescription = null, tint = tint, modifier = Modifier.size(10.dp))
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
            drag.landing = if (drag.isOverPictures) null else blocks.landingOf(drag)
        }
    }
}
