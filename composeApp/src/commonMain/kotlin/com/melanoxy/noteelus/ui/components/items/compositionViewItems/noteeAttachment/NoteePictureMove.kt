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
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import kotlin.math.abs

// The pictures of a gallery moved by themselves (lot 6g-4). A drag up or down moves the block, as
// its handle does: the pane's line shows where it lands, the pane scrolls near its edges, and the
// drop writes the move in one step of Annuler. A drag sideways in a gallery of several pictures
// changes their order instead, the picture under the pointer outlined. Esc, or a drop outside the
// pane or the gallery, moves nothing. A finger starts a move with a long press, so that a plain
// touch still scrolls; a click or a long press that does not move still does what it did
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
        .pointerInput(controls) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val isTouch = down.type == PointerType.Touch
                if (controls.cropping != null || !isTouch && !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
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
                val delta = moved.position - down.position
                val uiState = controls.uiState ?: return@awaitEachGesture
                val onOrder = uiState.onPictureOrder
                val isReorder = uiState.files.size > 1 && onOrder != null && abs(delta.x) > abs(delta.y)
                val dragger = controls.dragger
                if (!isReorder && dragger == null) return@awaitEachGesture
                controls.openMenu = null
                controls.isMoving = true
                try {
                    if (isReorder) {
                        val from = controls.tileAt(down.position) ?: return@awaitEachGesture
                        controls.reorderFrom = from
                        controls.reorderTarget = controls.tileAt(moved.position)
                        val isUp = follow(moved.id) { change ->
                            if (controls.isMoving) controls.reorderTarget = controls.tileAt(change.position)
                        }
                        val target = controls.reorderTarget
                        if (isUp && controls.isMoving && target != null && target != from) onOrder?.invoke(from, target)
                    } else {
                        val start = controls.inList(moved.position) ?: return@awaitEachGesture
                        requireNotNull(dragger).start(start.y)
                        var last = start
                        val isUp = follow(moved.id) { change ->
                            val at = controls.inList(change.position) ?: return@follow
                            last = at
                            if (dragger.isDragging) dragger.to(at.y)
                        }
                        if (isUp && controls.isMoving && controls.isInTheList(last)) dragger.drop() else dragger.end()
                    }
                } finally {
                    dragger?.end()
                    controls.isMoving = false
                    controls.reorderFrom = null
                    controls.reorderTarget = null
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

// One tile of the gallery: where it is, for the sideways move to find it, dimmed while it is the
// one moved, and outlined in the accent while it is where it would go
internal fun Modifier.noteePictureTileOf(controls: NoteePictureControls, index: Int): Modifier = this
    .onGloballyPositioned { controls.tiles[index] = it }
    .graphicsLayer { alpha = if (controls.reorderFrom == index && controls.isMoving) 0.45f else 1f }
    .drawWithContent {
        drawContent()
        val from = controls.reorderFrom
        if (controls.isMoving && from != null && from != index && controls.reorderTarget == index) {
            val stroke = 3.dp.toPx()
            drawRoundRect(
                color = controls.accent,
                topLeft = Offset(stroke / 2, stroke / 2),
                size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                // The theme's corners for pictures, which the gallery's own corners have
                cornerRadius = CornerRadius(CornerShapeInSize.toPx()),
                style = Stroke(stroke),
            )
        }
    }

// The tile under a point of the pictures' box, null outside every tile
private fun NoteePictureControls.tileAt(position: Offset): Int? {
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
