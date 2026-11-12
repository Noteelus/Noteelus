package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.MosaicGap
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteeMosaicArrangement
import com.melanoxy.noteelus.ui.screens.composition.PaneGalleryTarget
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize

// How far past the mosaic's top or bottom edge a picture dragged out of it goes alone
private val OutOfTheMosaic = 16.dp

// The pictures of a gallery moved by themselves. In a mosaic a picture is dragged to another place,
// the others sliding to make room and the dragged one outlined in the accent where it would go;
// dragged past the mosaic's top or bottom edge it goes alone above or under the gallery, an accent
// line there. A picture alone dragged up or down moves its block, as its handle does: the pane's
// line shows where it lands, and over a mosaic it joins it at the place shown. Each drop is one
// step of Annuler. Esc, or a drop outside the pane, moves nothing. A finger starts a move with a long
// press, so that a plain touch still scrolls; a click or a long press that does not move still does
// what it did
internal fun Modifier.noteePictureMove(controls: NoteePictureControls?): Modifier =
    if (controls == null) this else this
        .onGloballyPositioned { controls.picturesCoordinates = it }
        .focusRequester(controls.moveFocus)
        .onPreviewKeyEvent { event ->
            val isEsc = controls.isMoving && event.key == Key.Escape
            if (isEsc && event.type == KeyEventType.KeyDown) controls.cancelMove()
            isEsc
        }
        .focusable(enabled = controls.isMoving)
        .drawWithContent {
            drawContent()
            // Where a picture taken out of the mosaic lands, and where one joining it goes
            val edge = controls.outEdge
            if (controls.isMoving && edge != null) {
                val gap = OutOfTheMosaic.toPx() / 2
                landingLine(controls.accent, if (edge) -gap else size.height + gap)
            }
            controls.galleryTarget?.joinAt?.let { at -> joinLine(controls.accent, controls.rim, controls.slots, at) }
        }
        .pointerInput(controls) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val isTouch = down.type == PointerType.Touch
                if (controls.cropping != null || controls.framing != null || !isTouch && !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
                // A long press on the pictures opens no menu at once: a menu open would take the
                // moves that follow. A right click still opens it
                controls.menus?.heldDown = down.uptimeMillis
                // A finger first stays down for a long press: one that moves before scrolls. One
                // that lifts after it without moving opens the menu of the picture under it
                val moved = if (isTouch) {
                    if (awaitLongPressOrCancellation(down.id) == null) return@awaitEachGesture
                    awaitMoveAfter(down) ?: run {
                        controls.tileAt(down.position)?.let { index ->
                            controls.pointed = index
                            controls.isTapped = true
                            controls.blocks?.selected = controls.itemKey
                            controls.openMenu = index
                        }
                        return@awaitEachGesture
                    }
                } else {
                    awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
                }
                val uiState = controls.uiState ?: return@awaitEachGesture
                val isMosaic = uiState.files.size > 1 && uiState.onPictureOrder != null && uiState.onTakeOut != null
                val dragger = controls.dragger
                if (!isMosaic && dragger == null) return@awaitEachGesture
                controls.openMenu = null
                controls.isMoving = true
                try {
                    if (isMosaic) {
                        val from = controls.slotAt(down.position) ?: return@awaitEachGesture
                        controls.reorderFrom = from
                        controls.dragTo(from, moved.position, outMargin = OutOfTheMosaic.toPx())
                        val isUp = follow(moved.id) { change ->
                            if (controls.isMoving) controls.dragTo(from, change.position, outMargin = OutOfTheMosaic.toPx())
                        }
                        val target = controls.reorderTarget
                        val edge = controls.outEdge
                        val isWritten = when {
                            !isUp || !controls.isMoving -> false
                            edge != null -> uiState.onTakeOut?.invoke(from, edge) == true
                            target != null && target != from -> uiState.onPictureOrder?.invoke(from, target) == true
                            else -> false
                        }
                        // The mosaic keeps the new order until the note it wrote is read
                        if (isWritten && edge == null) controls.settled = controls.arrangement
                    } else {
                        val start = controls.inList(moved.position) ?: return@awaitEachGesture
                        requireNotNull(dragger).start(start.y)
                        var last = start
                        val isUp = follow(moved.id) { change ->
                            val at = controls.inList(change.position) ?: return@follow
                            last = at
                            if (!dragger.isDragging) return@follow
                            // Over a mosaic, the place it would take there instead of the pane's line
                            val target = controls.galleryAt(at)
                            controls.joinTo(target, at)
                            if (target == null) dragger.to(at.y) else controls.blocks?.hideLanding()
                        }
                        val target = controls.joining
                        val at = target?.joinAt
                        val picture = uiState.gallery
                        when {
                            !isUp || !controls.isMoving || !controls.isInTheList(last) -> dragger.end()
                            target != null && at != null && picture != null -> {
                                dragger.end()
                                target.join(picture, at)
                            }
                            else -> dragger.drop()
                        }
                    }
                } finally {
                    dragger?.end()
                    controls.joinTo(null, Offset.Zero)
                    controls.isMoving = false
                    controls.reorderFrom = null
                    controls.reorderTarget = null
                    controls.outEdge = null
                    if (controls.settled == null) controls.arrangement = null
                }
            }
        }

// The first move of the finger past the slop, after its long press; null when it lifts before
private suspend fun AwaitPointerEventScope.awaitMoveAfter(down: PointerInputChange): PointerInputChange? {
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

// The picture at from dragged to a point of the mosaic: past its top or bottom edge it would go out,
// else it takes the place under the pointer, the others in the order that leaves
private fun NoteePictureControls.dragTo(from: Int, at: Offset, outMargin: Float) {
    val height = picturesCoordinates?.takeIf { it.isAttached }?.size?.height?.toFloat() ?: return
    outEdge = when {
        at.y < -outMargin -> true
        at.y > height + outMargin -> false
        else -> null
    }
    val target = if (outEdge != null) null else slotAt(at)
    reorderTarget = target
    val count = uiState?.files?.size ?: return
    arrangement = if (target == null || target == from) null
    else NoteeMosaicArrangement(order = (0 until count).toMutableList().apply { add(target, removeAt(from)) }, files = uiState?.files.orEmpty())
}

// The place of the mosaic at rest under a point of the pictures' box, or the nearest one: the
// places do not move while the others slide, so that the place under the pointer stays the same
private fun NoteePictureControls.slotAt(position: Offset): Int? {
    val slots = slots.takeIf { it.isNotEmpty() } ?: return tileAt(position)
    slots.indexOfFirst { it.contains(position) }.takeIf { it >= 0 }?.let { return it }
    return slots.indices.minByOrNull { (slots[it].center - position).getDistance() }
}

// A mosaic of the pane under a point of its list, other than this one
private fun NoteePictureControls.galleryAt(at: Offset): PaneGalleryTarget? {
    val list = dragger?.listCoordinates?.takeIf { it.isAttached } ?: return null
    return blocks?.galleries?.entries?.firstOrNull { (key, target) ->
        val box = target.coordinates()?.takeIf { it.isAttached } ?: return@firstOrNull false
        val local = box.localPositionOf(list, at)
        key != itemKey && local.x >= 0f && local.y >= 0f && local.x <= box.size.width && local.y <= box.size.height
    }?.value
}

// The mosaic the dragged picture would join, and its rank there: before the place under the
// pointer, or after it on its right half
private fun NoteePictureControls.joinTo(target: PaneGalleryTarget?, at: Offset) {
    if (joining != target) joining?.joinAt = null
    joining = target
    if (target == null) return
    val list = dragger?.listCoordinates?.takeIf { it.isAttached } ?: return
    val box = target.coordinates()?.takeIf { it.isAttached } ?: return
    val local = box.localPositionOf(list, at)
    val slots = target.slots()
    val slot = slots.indexOfFirst { it.contains(local) }.takeIf { it >= 0 }
        ?: slots.indices.minByOrNull { (slots[it].center - local).getDistance() } ?: return
    target.joinAt = if (local.x > slots[slot].center.x) slot + 1 else slot
}

// One tile of the gallery: where it is, for the move to find it, and while it is the one dragged,
// faded and outlined in the accent at the place it would take
internal fun Modifier.noteePictureTileOf(controls: NoteePictureControls, index: Int): Modifier = this
    .onGloballyPositioned { controls.tiles[index] = it }
    // The outline is drawn over the faded picture, at its full colour
    .drawWithContent {
        drawContent()
        if (controls.isMoving && controls.reorderFrom == index && controls.outEdge == null) {
            val stroke = 3.dp.toPx()
            drawRoundRect(
                color = controls.accent,
                topLeft = Offset(stroke / 2, stroke / 2),
                size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                // The theme's corners for pictures, which the tiles have
                cornerRadius = CornerRadius(CornerShapeInSize.toPx()),
                style = Stroke(stroke),
            )
        }
    }
    .graphicsLayer { alpha = if (controls.reorderFrom == index && controls.isMoving) 0.6f else 1f }

// A thin line in the accent across the mosaic, at y from its top, with a dot where it starts: the
// pane's landing line
private fun DrawScope.landingLine(color: Color, y: Float) {
    val stroke = 2.dp.toPx()
    val dot = 3.dp.toPx()
    drawCircle(color, radius = dot, center = Offset(dot, y))
    drawLine(color, Offset(dot * 2, y), Offset(size.width, y), strokeWidth = stroke, cap = StrokeCap.Round)
}

// A line in the accent down the gap where a picture joins the mosaic: before the place at, or after
// the last one
private fun DrawScope.joinLine(color: Color, rim: Color, slots: List<Rect>, at: Int) {
    val slot = slots.getOrNull(at) ?: slots.lastOrNull() ?: return
    val gap = MosaicGap.toPx()
    val x = (if (at < slots.size) slot.left - gap / 2 else slot.right + gap / 2).coerceIn(0f, size.width)
    val top = Offset(x, slot.top + 6.dp.toPx())
    val bottom = Offset(x, slot.bottom - 6.dp.toPx())
    // A rim of the card's colour, so that the line reads over any picture
    drawLine(rim, top, bottom, strokeWidth = 7.dp.toPx(), cap = StrokeCap.Round)
    drawLine(color, top, bottom, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
}

// The tile under a point of the pictures' box, null outside every tile
internal fun NoteePictureControls.tileAt(position: Offset): Int? {
    val box = picturesCoordinates?.takeIf { it.isAttached } ?: return null
    return tiles.entries.firstOrNull { (_, tile) -> tile.isAttached && box.localBoundingBoxOf(tile, clipBounds = false).contains(position) }?.key
}

// A point of the pictures' box in the pane's list
private fun NoteePictureControls.inList(position: Offset): Offset? {
    val list = dragger?.listCoordinates?.takeIf { it.isAttached } ?: return null
    val box = picturesCoordinates?.takeIf { it.isAttached } ?: return null
    return list.localPositionOf(box, position)
}

private fun NoteePictureControls.isInTheList(at: Offset): Boolean {
    val list = dragger?.listCoordinates?.takeIf { it.isAttached } ?: return false
    return at.x >= 0f && at.y >= 0f && at.x <= list.size.width && at.y <= list.size.height
}
