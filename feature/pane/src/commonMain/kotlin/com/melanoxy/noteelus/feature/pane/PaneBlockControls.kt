package com.melanoxy.noteelus.feature.pane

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
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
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
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeGalleryPlace
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.utils.notSystemGestures
import kotlin.math.roundToInt
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenu
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Plus
import com.melanoxy.noteelus.core.designsystem.theme.BigPadding
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeMinSize
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import kotlinx.coroutines.withTimeoutOrNull
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_insert_block
import com.melanoxy.noteelus.core.resources.composition_move_block
import org.jetbrains.compose.resources.stringResource

// The width of the pane's margin, where a block's handle and its + show
private val Gutter = BigPadding

// The gap between two blocks of the pane: its middle is where a + inserts and a block lands
private val BlockSpacing = MediumPadding

// The handles, the + and the landing line of the rendered pane, shared by all its blocks. A desktop
// shows a block's handle and + while the pointer is over it; a phone, on the block a long press
// selected. Nothing is written while a block is dragged, and only on a drop somewhere else
class PaneBlocks(val isTouch: Boolean) {

    var onMove: (itemKey: String, targetKey: String, after: Boolean, seen: String?) -> Unit = { _, _, _, _ -> }
    var onMovePiece: (itemKey: String, piece: PanePiece, target: PanePieceTarget, seen: String?) -> Unit = { _, _, _, _ -> }
    // The text the pane was built from last: a drag keeps the one of its start, and its drop moves
    // nothing once the pane was built from another, whose keys may name other blocks
    var builtText: () -> String? = { null }
    // « Insérer »: under the block with this key, or into a note with no block for null
    var onInsert: (itemKey: String?, kind: PaneInsertKind) -> Unit = { _, _ -> }
    var onDelete: (itemKey: String) -> Unit = {}
    // The words of « Insérer », once the pane has read them
    var insertLabels by mutableStateOf<PaneInsertLabels?>(null)
    // Those of the menu of a text being typed in, read when it opens
    var textLabels: PaneTextLabels? = null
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

    // Where the pane's list shows in the window, in pixels: read by a showing pill's layout only
    var listWindowBounds by mutableStateOf<Rect?>(null)

    // Where each block is laid out now. Only the drag reads it, so it is no state
    val bounds = HashMap<String, Rect>()

    // The rows of each block laid out now, a line or an item each, for a drag to land between them
    val rows = HashMap<String, PaneRows>()

    var hovered by mutableStateOf<String?>(null)
    var hoveredGap by mutableStateOf<String?>(null)
    var selected by mutableStateOf<String?>(null)

    // What the handle under the pointer moves, lit with a band. Read where the band is drawn only
    var lit by mutableStateOf<PaneLit?>(null)

    // The pane's menus: the block whose menu is open is lit, since its Monter and Descendre move it
    var menus: ItemMenuState? = null

    // The last block of the note's own list, which the menu under it writes after. Read where the
    // line it writes at is drawn
    var lastBlockKey: String? = null

    // Whether the pane writes into its note: not into a note of a newer Notee. Read by the gestures
    // under the last block
    var canInsert = true

    // Whether a gap's menu was asked for in this pane: its menu is composed from then on only, so
    // that drawing the pane composes nothing more until then
    var hasGapMenu by mutableStateOf(false)
        private set

    // Opens the menu of a gap, or the one under the last block, where the pointer is in the list
    fun openGapMenu(menuKey: String, depth: Int, downUptimeMillis: Long, at: Offset) {
        hasGapMenu = true
        menus?.requestOpen(menuKey, depth, downUptimeMillis, at)
    }

    // Whether the keys go to the pane now, where Esc cancels a drag
    var cardHasFocus = false
    var isFallbackFocus = false
    val hasFocus: Boolean get() = cardHasFocus && !isFallbackFocus

    // A block whose controls reach over the next one, as a picture's pill of sizes under it
    var raised by mutableStateOf<String?>(null)

    // The blocks of each section, by the section's key, as their frames last read them: files
    // dragged over a section land between its blocks
    val sections = HashMap<String, List<String>>()

    // The block whose picture is in crop mode: its handle and its + give way to the crop's own handles
    var cropped by mutableStateOf<String?>(null)

    // Set by a press on the selected block, so that a press anywhere else unselects it
    var isPressOnTheSelected = false

    var drag by mutableStateOf<PaneDrag?>(null)
        private set

    fun startDrag(key: String, groupId: String, group: List<String>, index: Int, pointerY: Float) {
        drag = PaneDrag(key, groupId, group, index, seen = builtText()).also { it.pointerY = pointerY }
    }

    // A drag by a handle, or by a finger that held a row: a piece of the block, or the whole of it
    // for none. An item's mark keeps its place under the pointer, so that its level follows the
    // pointer's left and right from the level it had
    fun startDrag(key: String, groupId: String, group: List<String>, index: Int, pointer: Offset, piece: PanePiece?) {
        val row = piece?.let { rows[key]?.rows?.getOrNull(it.index) }
        val left = (bounds[key]?.left ?: 0f) + (row?.left ?: 0f)
        // From now on what is lit is what moves; the handle it started on is left behind
        lit = null
        drag = PaneDrag(key, groupId, group, index, piece, takesEsc = true, seen = builtText()).also {
            it.pointerY = pointer.y
            it.pointerX = pointer.x
            it.grabX = pointer.x - left
        }
    }

    fun dragTo(pointerY: Float) {
        val current = drag ?: return
        current.pointerY = pointerY
        current.isOverPictures = false
        updateLanding(current)
    }

    fun dragTo(pointer: Offset) {
        drag?.pointerX = pointer.x
        dragTo(pointer.y)
    }

    // The block moves to where its line shows, if it shows one; a piece, to the gap or into the block
    // where it shows
    fun drop() {
        val current = drag ?: return
        drag = null
        val piece = current.piece
        if (piece != null) {
            val (gap, inside) = pieceLandingOf(current)
            val target = when {
                inside != null -> PanePieceTarget.Into(inside.key, inside.before, inside.level)
                gap == null -> return
                gap < current.group.size -> PanePieceTarget.NextTo(current.group[gap], after = false)
                else -> PanePieceTarget.NextTo(current.group.last(), after = true)
            }
            onMovePiece(current.key, piece, target, current.seen)
            return
        }
        val gap = landingOf(current) ?: return
        if (gap < current.group.size) onMove(current.key, current.group[gap], false, current.seen)
        else onMove(current.key, current.group.last(), true, current.seen)
    }

    // Where the drag would land now: between two blocks, or into one for a piece
    fun updateLanding(drag: PaneDrag) {
        if (drag.piece == null) {
            drag.landing = landingOf(drag)
            drag.inside = null
        } else {
            val (gap, inside) = pieceLandingOf(drag)
            drag.landing = gap
            drag.inside = inside
        }
    }

    // A line over a paragraph, or an item over a list, joins it at the nearest place between its
    // rows, its top and its bottom included, an item at the level the pointer's left and right
    // choose. Anywhere else, in a gap or over another block, it lands between two blocks as a block
    // does. Null where it is: just above or under itself, or at its own place at its own level
    private fun pieceLandingOf(drag: PaneDrag): Pair<Int?, PaneInside?> {
        val piece = drag.piece ?: return null to null
        val y = drag.pointerY
        for ((index, key) in drag.group.withIndex()) {
            val block = bounds[key] ?: continue
            if (y < block.top || y > block.bottom) continue
            val blockRows = rows[key]
            val span = spanOf(drag.group, index)
            if (blockRows != null && blockRows.isList == piece.isItem && span.first == span.last && blockRows.rows.isNotEmpty()) {
                return null to insideOf(drag, piece, key, block, blockRows)
            }
            break
        }
        // A paragraph of one line, or a list of one item, is its block: it lands where a block does
        return landingOf(drag, keepsItsOwnGaps = piece.count > 1) to null
    }

    private fun insideOf(drag: PaneDrag, piece: PanePiece, key: String, block: Rect, blockRows: PaneRows): PaneInside? {
        val shown = blockRows.rows
        val y = drag.pointerY - block.top
        val count = shown.size
        fun boundary(at: Int) = when (at) {
            0 -> shown[0].top
            count -> shown[count - 1].bottom
            else -> (shown[at - 1].bottom + shown[at].top) / 2
        }
        var before = (0..count).minBy { kotlin.math.abs(boundary(it) - y) }
        val isOwn = key == drag.key
        // Its own block changed under the drag: it lands nowhere in it
        if (isOwn && piece.index >= count) return null
        if (!piece.isItem) {
            if (isOwn && (before == piece.index || before == piece.index + 1)) return null
            return PaneInside(key, before, level = 0, y = boundary(before), x = shown[0].left)
        }
        val levels = shown.map { it.level }
        val last = if (isOwn) shown.getOrNull(piece.index)?.last ?: piece.index else -1
        // Over its own items, or just under them: its own place, where only its level can change
        if (isOwn && before in piece.index..last + 1) before = piece.index
        val taken = if (isOwn) last - piece.index + 1 else 0
        val rank = if (isOwn && before > last) before - taken else before
        val remaining = if (isOwn) levels.subList(0, piece.index) + levels.subList(last + 1, count) else levels
        val lowest = remaining.getOrNull(rank) ?: 0
        val deepest = minOf(7, (remaining.getOrNull(rank - 1) ?: -1) + 1)
        val step = blockRows.levelWidth.takeIf { it > 0f } ?: 1f
        val firstLevel = shown[0].left - shown[0].level * step
        val markX = drag.pointerX - drag.grabX - block.left
        val level = ((markX - firstLevel) / step).roundToInt().coerceIn(lowest, maxOf(lowest, deepest))
        if (isOwn && before == piece.index && level == levels[piece.index]) return null
        return PaneInside(key, before, level, y = boundary(before), x = firstLevel + level * step)
    }

    // What of the block with this key is lit now: during a drag, what moves; else what the handle
    // under the pointer moves, or the whole block while its menu is open. Read where it is drawn
    fun litOf(key: String): PaneLit? {
        val current = drag
        if (current != null) return if (current.key == key) PaneLit(key, current.piece) else null
        lit?.takeIf { it.key == key }?.let { return it }
        val menu = menus?.openMenu ?: return null
        // A list item's menu holds its list's Monter and Descendre
        return if (menu.key == key || menu.key.startsWith("$key item ")) PaneLit(key, null) else null
    }

    // Where what is lit is, in the pane's list, without the band's margin. For the tests
    fun litExtent(): Rect? {
        val key = drag?.key ?: lit?.key ?: menus?.openMenu?.key?.substringBefore(" item ") ?: return null
        val shown = litOf(key) ?: return null
        val block = bounds[key] ?: return null
        val extent = rows[key]?.extentOf(shown.piece, block.size) ?: if (shown.piece == null) Rect(Offset.Zero, block.size) else return null
        return extent.translate(block.topLeft)
    }

    // Esc during a drag by a handle: nothing moves
    fun cancelByKey(): Boolean {
        val current = drag?.takeIf { it.takesEsc } ?: return false
        if (drag === current) drag = null
        return true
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
        // Over the blocks of a section, the innermost one: its own blocks, its landing line at its indent
        val (groupId, blocksThere) = sectionUnder(pointer.y) ?: ("" to group)
        val current = drag?.takeIf { it.key == FILES_DRAG_KEY && it.groupId == groupId && it.group == blocksThere }
            ?: PaneDrag(FILES_DRAG_KEY, groupId = groupId, group = blocksThere, index = -1).also { drag = it }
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

    // The innermost open section whose blocks are at y, from half a gap above its first block to the
    // bottom of its last: under that the gap is the section's own, in the list that holds it
    private fun sectionUnder(y: Float): Pair<String, List<String>>? {
        var found: Pair<String, List<String>>? = null
        var height = Float.MAX_VALUE
        for ((id, keys) in sections) {
            val laid = keys.mapNotNull { bounds[it] }
            if (laid.isEmpty()) continue
            val top = laid.minOf { it.top } - blockSpacingPx / 2
            val bottom = laid.maxOf { it.bottom }
            if (y in top..bottom && bottom - top < height) {
                found = id to keys
                height = bottom - top
            }
        }
        return found
    }

    // The gap between two blocks, in the list's pixels, as the frames last measured it
    var blockSpacingPx = 0f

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
        // Under the last block of a section: after it, inside the section
        val after = current.group.lastOrNull()?.takeIf { gap == current.group.size && current.groupId.isNotEmpty() }
        return FilesLanding(gap?.let { current.group.getOrNull(it) }, afterKey = after)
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
        drag?.inside = null
    }

    // The gap of its list the pointer is nearest: 0 above the first block, the list's size under the
    // last. Null where the block already is, but for a line or an item taken out of its block, which
    // can stand just above or under it. Blocks scrolled away are not laid out: the pointer is never
    // near them
    fun landingOf(drag: PaneDrag, keepsItsOwnGaps: Boolean = false): Int? {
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
        if (drag.index < 0 || keepsItsOwnGaps) return landing
        val own = spanOf(drag.group, drag.index)
        return landing.takeIf { it < own.first || it > own.last + 1 }
    }
}

// The key of a drag of files from the system, which is no block of the pane
private const val FILES_DRAG_KEY = "\u0000files"

// Where files dropped on the pane land: above the block with this key, under the last for null, or
// into these pictures at the rank at
class FilesLanding(val beforeKey: String?, val pictures: NoteeGalleryPlace? = null, val at: Int = 0, val afterKey: String? = null)

// Pictures of the pane something can be dropped on: where its tiles are in the pane's list, and what
// a drop at a rank writes. A mosaic of several takes a picture alone dragged onto it; files dropped
// take a picture alone too, as the place of one tile. joinAt is the rank the dragged picture or the
// files would take, drawn in the accent, read only where it is drawn
class PaneGalleryTarget(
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

// A block being dragged by its handle, in its list of blocks, and the gap it would land in. A piece
// is one row of it, a line or an item, null for the whole block; it may land inside a block too.
// takesEsc for a drag by a handle or a held row, which Esc cancels; a picture has its own
class PaneDrag(
    val key: String,
    val groupId: String,
    val group: List<String>,
    val index: Int,
    val piece: PanePiece? = null,
    val takesEsc: Boolean = false,
    // The text the pane was built from when it started
    val seen: String? = null,
) {
    var pointerY by mutableFloatStateOf(0f)
    // Where the pointer is across the pane, and how far right of the item's mark it took it
    var pointerX = 0f
    var grabX = 0f
    var landing by mutableStateOf<Int?>(null)
    var inside by mutableStateOf<PaneInside?>(null)
    // Over pictures it would join instead, whose accent line shows: no line between the blocks then,
    // even as the pane scrolls under the pointer
    var isOverPictures = false
}

// A piece's place inside the block with key: before its row at before, at level for an item, and
// where its line shows, in the block's frame
class PaneInside(val key: String, val before: Int, val level: Int, val y: Float, val x: Float)

val LocalPaneBlocks = staticCompositionLocalOf<PaneBlocks?> { null }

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
val LocalPaneIsTouch = staticCompositionLocalOf<Boolean?> { null }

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

    // A drag by a handle or by a held row: the piece it takes, or the whole block for none
    fun start(pointer: Offset, piece: PanePiece?) {
        pinnable?.pin()?.let(pins::add)
        blocks.startDrag(key, groupId, group, index, pointer, piece)
    }

    fun to(pointerY: Float) = blocks.dragTo(pointerY)

    fun to(pointer: Offset) = blocks.dragTo(pointer)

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
    isNonTextBlock: Boolean = false,
    isTableBlock: Boolean = false,
    isClickSelectableNonTextBlock: Boolean = false,
    content: @Composable () -> Unit,
) {
    val blocks = LocalPaneBlocks.current
    val paneSelection = LocalPaneSelection.current
    if (blocks == null) {
        content()
        return
    }

    val drag = blocks.drag
    val isDragged = isMovable && drag?.key == key
    // The parts of one paragraph move as one block, and nothing goes between them
    val span = if (isMovable) blocks.spanOf(group, index) else index..index
    val joinsNext = index < span.last
    // A line or an item dragged out of it leaves the rest of the block as it is
    val isMoving = drag != null && drag.piece == null && (isDragged || drag.groupId == groupId && blocks.isOneBlock(drag.key, key))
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
    // A block in crop mode shows no handle and no +: the crop's corner handles are where they would be
    val isCropped by remember(blocks, key, group, span) {
        derivedStateOf { blocks.cropped?.let { it in group.subList(span.first, span.last + 1) } == true }
    }
    val showsHandle = isMovable && !isCropped && (isDragged || (drag == null && isPointedAt && !isAtThePlus))
    val showsPlus = isMovable && !isCropped && (isInsertMenuOpen || drag == null && !joinsNext && (if (blocks.isTouch) isPointedAt else isAtThePlus))
    // The fades are read where they are drawn, so that a fade draws the handle or the + again
    // without composing the block again at each of its frames
    val handleAlpha = animateFloatAsState(if (showsHandle) 1f else 0f)
    val plusAlpha = animateFloatAsState(if (showsPlus) 1f else 0f)
    val isHandleDrawn by remember { derivedStateOf { handleAlpha.value > 0f } }
    val isPlusDrawn by remember { derivedStateOf { plusAlpha.value > 0f } }
    val contentAlpha by animateFloatAsState(if (isMoving) 0.35f else 1f)
    val accent = Notee.colors.accent
    val litColor = Notee.colors.menuLit
    val cardColor = Notee.colors.cardBg

    // Its lines or its items, a handle each; none for the parts of a paragraph with pictures
    val rows = remember(blocks, key) { PaneRows() }
    val hasRows = isMovable && span.first == span.last

    val dragger = remember(blocks, key) { PaneBlockDragger(blocks, key) }
    // The gap's menu is deeper than the menu of the section the block is in
    val gapMenuDepth = (LocalPaneMenuScope.current?.depth ?: -1) + 1
    if (groupId.isNotEmpty() && isMovable) blocks.sections[groupId] = group
    blocks.blockSpacingPx = with(LocalDensity.current) { BlockSpacing.toPx() }
    dragger.pinnable = LocalPinnableContainer.current
    dragger.groupId = groupId
    dragger.group = group
    dragger.index = index

    // The same while the block's place in its list is the same: the menus of the block read it
    val moves = remember(blocks, key, group, span, isMovable) {
        PaneBlockMoves(
            up = if (isMovable && span.first > 0) ({ blocks.onMove(key, group[span.first - 1], false, null) }) else null,
            down = if (isMovable && span.last < group.lastIndex) ({ blocks.onMove(key, group[span.last + 1], true, null) }) else null,
        )
    }

    DisposableEffect(blocks, key) {
        blocks.rows[key] = rows
        onDispose {
            blocks.bounds.remove(key)
            if (blocks.rows[key] === rows) blocks.rows.remove(key)
            if (blocks.hovered == key) blocks.hovered = null
            if (blocks.hoveredGap == key) blocks.hoveredGap = null
            if (blocks.lit?.key == key) blocks.lit = null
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
                rows.frame = coordinates
                rows.update()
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
                            if (event.changes.count { it.pressed } != 1) continue
                            if (blocks.selected == key) blocks.isPressOnTheSelected = true
                            val down = event.changes.firstOrNull { it.pressed } ?: continue
                            if (paneSelection?.hasAnySelection == true) continue
                            // A line or an item a long press holds moves with the finger after it, as
                            // a picture does: its menu waits for the finger to lift without moving
                            val held = rows.pieceAt(down.position)
                            if (held != null) blocks.menus?.heldDown = down.uptimeMillis
                            // The long press that opens the item's menu selects the block too. The
                            // innermost block reads it last, so it is the one selected
                            if (!staysDownAndStill(down)) continue
                            if (blocks.menus?.suppressedDown == down.uptimeMillis) continue
                            blocks.selected = key
                            if (held != null) followHeldRow(blocks, key, rows, dragger, down, held)
                        } else when (event.type) {
                            // The parents read a move first, so the innermost block wins
                            PointerEventType.Enter, PointerEventType.Move -> blocks.hovered = key
                            PointerEventType.Exit -> if (blocks.hovered == key) blocks.hovered = null
                            PointerEventType.Press -> if (!event.buttons.isSecondaryPressed && isNonTextBlock && !isTableBlock && paneSelection != null) {
                                val down = event.changes.firstOrNull { it.pressed }
                                if (down != null && down.type == PointerType.Mouse && event.keyboardModifiers.isShiftPressed) {
                                    val built = paneSelection.builtProvider()
                                    val range = built?.itemRangeOf(key)
                                    if (built != null && range != null) {
                                        val anchor = paneSelection.currentAnchor(built)
                                        val targetOffset = if (range.first >= anchor.sourceOffset) {
                                            (range.last + 1).coerceAtMost(built.text.length)
                                        } else {
                                            range.first.coerceAtLeast(0)
                                        }
                                        blocks.menus?.suppressedDown = down.uptimeMillis
                                        paneSelection.extendTo(PaneSelectionPoint(targetOffset))
                                        down.consume()
                                    }
                                }
                            }
                        }
                    }
                }
            }
            .pointerInput(blocks, key, isMovable, isClickSelectableNonTextBlock, paneSelection) {
                if (blocks.isTouch || !isMovable || !isClickSelectableNonTextBlock || paneSelection == null) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        if (event.type == PointerEventType.Press &&
                            !event.buttons.isSecondaryPressed &&
                            !event.buttons.isTertiaryPressed &&
                            !event.keyboardModifiers.isShiftPressed &&
                            blocks.cropped != key
                        ) {
                            val down = event.changes.firstOrNull { it.pressed }
                            if (down != null &&
                                down.type == PointerType.Mouse &&
                                down.uptimeMillis != paneSelection.suppressSingleBlockPressUptime &&
                                !paneSelection.isDraggingSelection
                            ) {
                                paneSelection.selectBlock(key)
                            }
                        }
                    }
                }
            }
            .drawWithContent {
                if (isNonTextBlock && paneSelection?.isNonTextItemSelected(key) == true) {
                    drawPaneBand(Rect(Offset.Zero, size), accent.copy(alpha = 0.16f))
                }
                // Behind what the handle under the pointer, the drag or the open menu moves
                val shown = blocks.litOf(key)
                val extent = shown?.let { rows.extentOf(it.piece, size) }
                val current = blocks.drag
                val band = if (current != null) litColor.copy(alpha = litColor.alpha * 1.7f) else litColor
                if (extent != null) drawPaneBand(extent, band)
                drawContent()
                // The line or the item taken, faded as a block taken is
                if (extent != null && current?.key == key && current.piece != null) {
                    drawPaneBand(extent, cardColor.copy(alpha = 0.55f))
                    drawPaneBand(extent, band)
                }
                if (current != null && current.groupId == groupId) {
                    val landing = current.landing
                    if (landing == index) landingLine(accent, -BlockSpacing.toPx() / 2)
                    if (landing == group.size && index == group.lastIndex) landingLine(accent, size.height + BlockSpacing.toPx() / 2)
                    // Between two of its lines or items, or at its top or its bottom: a line without
                    // the dot, which a new block's line has, from where the text or the mark starts
                    current.inside?.takeIf { it.key == key }?.let { inside -> landingLine(accent, inside.y, startX = inside.x, hasADot = false) }
                } else if (isPlusHovered || isInsertMenuOpen || isMovable && !joinsNext && blocks.isGapMenuOpenUnder(key)) {
                    // Where the + or the gap's menu inserts, faintly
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
                // A right click opens the list of « Insérer » for that gap, deeper than the menu of the
                // section around it, which also hears it
                .pointerInput(blocks, key, gapMenuDepth) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                event.changes.firstOrNull()?.let { openGapMenu(blocks, key, rows.frame, gapMenuDepth, it) }
                            }
                        }
                    }
                }
                // A click in the gap that the + did not take: next to a picture, a line there. A finger
                // that stays still for a long press opens the list, and its lifting is taken: no line
                // is opened under it
                .pointerInput(blocks, key, group, index, gapMenuDepth) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val isShift = down.type == PointerType.Mouse && currentEvent.keyboardModifiers.isShiftPressed
                        val up = if (!blocks.isTouch) waitForUpOrCancellation() else {
                            val lifted = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { PaneLift(waitForUpOrCancellation()) }
                            if (lifted == null) {
                                openGapMenu(blocks, key, rows.frame, gapMenuDepth, down)
                                takeTheLift(down)
                                return@awaitEachGesture
                            }
                            lifted.up
                        } ?: return@awaitEachGesture
                        if (!up.isConsumed) {
                            if (isShift && paneSelection != null) {
                                val built = paneSelection.builtProvider()
                                val range = built?.itemRangeOf(key)
                                if (built != null && range != null) {
                                    paneSelection.extendTo(PaneSelectionPoint((range.last + 1).coerceAtMost(built.text.length)))
                                }
                            } else {
                                paneSelection?.clear()
                                blocks.onGapClicked(key, group.getOrNull(index + 1))
                            }
                        }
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
        } else if (!joinsNext) Box(
            modifier = Modifier
                .matchParentSize()
                .inGapBelow(BlockSpacing, Gutter)
                .pointerInput(blocks, key, gapMenuDepth) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                event.changes.firstOrNull()?.let { openGapMenu(blocks, key, rows.frame, gapMenuDepth, it) }
                            }
                        }
                    }
                }
                .pointerInput(blocks, key, group, index, gapMenuDepth) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val isSecondary = currentEvent.buttons.isSecondaryPressed || currentEvent.buttons.isTertiaryPressed
                        if (isSecondary) return@awaitEachGesture
                        val up = if (!blocks.isTouch) waitForUpOrCancellation() else {
                            val lifted = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { PaneLift(waitForUpOrCancellation()) }
                            if (lifted == null) {
                                openGapMenu(blocks, key, rows.frame, gapMenuDepth, down)
                                takeTheLift(down)
                                return@awaitEachGesture
                            }
                            lifted.up
                        } ?: return@awaitEachGesture
                        if (!up.isConsumed) {
                            paneSelection?.clear()
                            blocks.onGapClicked(key, group.getOrNull(index + 1))
                        }
                    }
                }
        ) else if (isMovable && blocks.isTouch) Box(
            modifier = Modifier
                .matchParentSize()
                .inGapBelow(BlockSpacing, Gutter)
                .pointerInput(blocks, key, group, index) {
                    awaitEachGesture {
                        awaitFirstDown()
                        val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                        if (!up.isConsumed) {
                            paneSelection?.clear()
                            blocks.onGapClicked(key, group.getOrNull(index + 1))
                        }
                    }
                }
        )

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
            CompositionLocalProvider(
                LocalPaneBlockMoves provides moves.takeIf { isMovable },
                LocalPaneBlockDragger provides dragger,
                LocalPaneRows provides rows.takeIf { hasRows },
            ) {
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
                .pointerInput(blocks, key, isMovable, paneSelection) {
                    if (!blocks.isTouch) {
                        awaitPointerEventScope {
                            while (true) {
                                when (awaitPointerEvent().type) {
                                    PointerEventType.Enter, PointerEventType.Move -> if (isMovable) blocks.hovered = key
                                    PointerEventType.Exit -> if (blocks.hovered == key) blocks.hovered = null
                                }
                            }
                        }
                    } else if (isMovable) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.type != PointerEventType.Press) continue
                                if (event.changes.count { it.pressed } != 1) continue
                                val down = event.changes.firstOrNull { it.pressed } ?: continue
                                if (down.type != PointerType.Touch) continue
                                if (staysDownAndStill(down)) {
                                    paneSelection?.clear()
                                    blocks.selected = key
                                    blocks.menus?.openBlockMenu(key)
                                    takeTheLift(down)
                                } else {
                                    val up = awaitPointerEvent(PointerEventPass.Main).changes.firstOrNull { it.id == down.id }
                                    if (up != null && !up.pressed && !up.isConsumed &&
                                        (up.position - down.position).getDistance() < viewConfiguration.touchSlop
                                    ) {
                                        paneSelection?.clear()
                                        blocks.selected = key
                                    }
                                }
                            }
                        }
                    }
                }
        ) {
            if (showsHandle || isHandleDrawn) {
                PaneBlockHandles(
                    blocks = blocks,
                    key = key,
                    dragger = dragger,
                    rows = rows,
                    hasRows = hasRows,
                    firstBaseline = { firstBaseline },
                    alpha = handleAlpha,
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
fun DrawScope.landingLine(color: Color, y: Float, startX: Float = 0f, hasADot: Boolean = true) {
    val stroke = 2.dp.toPx()
    val dot = 3.dp.toPx()
    if (hasADot) drawCircle(color, radius = dot, center = Offset(startX + dot, y))
    drawLine(color, Offset(startX + if (hasADot) dot * 2 else stroke / 2, y), Offset(size.width, y), strokeWidth = stroke, cap = StrokeCap.Round)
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

// The handles beside the block: one handle for a block of one row or of none, which moves its one
// line or item, or the whole block; else a handle per row and the grip of the whole block
@Composable
private fun BoxScope.PaneBlockHandles(
    blocks: PaneBlocks,
    key: String,
    dragger: PaneBlockDragger,
    rows: PaneRows,
    hasRows: Boolean,
    firstBaseline: () -> Int,
    alpha: State<Float>,
) {
    // Only how many rows there are is read here: where they are is read where they are placed
    val count by remember(rows) { derivedStateOf { rows.rows.size } }
    if (hasRows && count >= 2) {
        PaneRowHandles(blocks, key, dragger, rows, count, Modifier.fadedBy(alpha))
        return
    }
    val piece = if (hasRows && count == 1) PanePiece(rows.isList, 0, 1) else null
    PaneHandle(
        blocks = blocks, blockKey = key, dragger = dragger, piece = piece,
        label = stringResource(Res.string.composition_move_block),
        modifier = Modifier.align(Alignment.TopCenter).fadedBy(alpha).besideTheFirstLine(firstBaseline).size(width = Gutter, height = 20.dp),
    ) { isLit -> PaneBlockDots(isLit) }
}

// The six dots of a block's one handle, on a light background while lit
@Composable
private fun BoxScope.PaneBlockDots(isLit: Boolean) {
    val background by animateColorAsState(if (isLit) Notee.colors.insetBg else Color.Transparent)
    val dots by animateColorAsState(if (isLit) Notee.colors.textMuted else Notee.colors.textHint)
    Box(Modifier.matchParentSize().clip(RoundedCornerShape(CornerShapeMinSize)).background(background), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(width = 8.dp, height = 12.dp)) {
            val radius = 1.25.dp.toPx()
            for (column in 0..1) for (row in 0..2) {
                drawCircle(dots, radius, Offset(radius + column * (size.width - 2 * radius), radius + row * (size.height - 2 * radius) / 2))
            }
        }
    }
}

// A row a long press held on a phone: lit while the finger rests, then moved with the finger once it
// goes past the slop, and dropped where it lifts. A finger that lifts without moving opens the menu
// its long press asked for
private suspend fun AwaitPointerEventScope.followHeldRow(
    blocks: PaneBlocks,
    key: String,
    rows: PaneRows,
    dragger: PaneBlockDragger,
    down: PointerInputChange,
    held: PanePiece,
) {
    val lit = PaneLit(key, held)
    blocks.lit = lit
    val moved = awaitHeldMove(down)
    if (blocks.lit == lit) blocks.lit = null
    if (moved == null) {
        blocks.menus?.release(down.uptimeMillis)
        return
    }
    val list = blocks.listCoordinates?.takeIf { it.isAttached } ?: return
    val frame = rows.frame?.takeIf { it.isAttached } ?: return
    dragger.start(list.localPositionOf(frame, moved.position), held)
    try {
        val isUp = followHeld(moved) { change ->
            if (list.isAttached && frame.isAttached) dragger.to(list.localPositionOf(frame, change.position))
        }
        if (isUp) dragger.drop() else dragger.end()
    } finally {
        dragger.end()
    }
}

// The first move of the finger past the slop after its long press, taken from what is under it;
// null when it lifts before
private suspend fun AwaitPointerEventScope.awaitHeldMove(down: PointerInputChange): PointerInputChange? {
    while (true) {
        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: return null
        if (!change.pressed) return null
        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
            change.consume()
            return change
        }
    }
}

// Follows the finger until it lifts, true then, false when it goes away. What it does is the move's
// alone: neither a scroll nor a tap under it
private suspend fun AwaitPointerEventScope.followHeld(from: PointerInputChange, onMove: (PointerInputChange) -> Unit): Boolean {
    while (true) {
        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == from.id } ?: return false
        change.consume()
        if (!change.pressed) return true
        onMove(change)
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
    val entries = LocalPaneBlocks.current?.insertLabels?.let { paneInsertMenuEntries(it, onInsert) }.orEmpty()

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

// Opens the list of « Insérer » of the gap under the block with key, where the pointer is in the gap,
// which is laid out under the block's frame from the margin left of it
private fun Density.openGapMenu(blocks: PaneBlocks, key: String, frame: LayoutCoordinates?, depth: Int, down: PointerInputChange) {
    val placed = frame?.takeIf { it.isAttached } ?: return
    val list = blocks.listCoordinates?.takeIf { it.isAttached } ?: return
    val inFrame = Offset(down.position.x - Gutter.toPx(), down.position.y + placed.size.height)
    blocks.openGapMenu(paneGapMenuKey(key), depth, down.uptimeMillis, list.localPositionOf(placed, inFrame))
}

// How a finger's press in a gap ended before its long press: lifted, or null when a scroll took it
internal class PaneLift(val up: PointerInputChange?)

// Takes every event of this finger until it lifts, so that nothing under it reads a tap
internal suspend fun AwaitPointerEventScope.takeTheLift(down: PointerInputChange) {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return
        change.consume()
        if (!change.pressed) return
    }
}

// True when the pointer stays down and does not move past the touch slop for the long-press delay,
// read without consuming, so that a tap or a scroll goes on as without it
internal suspend fun AwaitPointerEventScope.staysDownAndStill(
    down: PointerInputChange,
    timeoutMillis: Long = viewConfiguration.longPressTimeoutMillis,
): Boolean =
    withTimeoutOrNull(timeoutMillis) {
        var staysDown = true
        while (staysDown) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id }
            staysDown = event.changes.count { it.pressed } == 1 &&
                change != null && change.pressed &&
                (change.position - down.position).getDistance() <= viewConfiguration.touchSlop
        }
        false
    } == null

// The pane's list of blocks: what their places are measured from. On a phone a press outside the
// selected block unselects it, once the blocks under the press have read it
internal fun Modifier.paneBlocksList(blocks: PaneBlocks): Modifier = this
    .onGloballyPositioned {
        blocks.listCoordinates = it
        blocks.listWindowBounds = it.boundsInWindow().takeIf { bounds -> bounds.height > 0f }
    }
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
            if (drag.isOverPictures) {
                drag.landing = null
                drag.inside = null
            } else blocks.updateLanding(drag)
        }
    }
}
