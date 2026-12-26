package com.melanoxy.noteelus.core.designsystem.utils

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput

// The first move of the pointer past the slop, consumed so that the underlying click does not come;
// null when it lifts before (optionally consuming the up event on release without moving)
suspend fun AwaitPointerEventScope.awaitMoveBeyondTheSlop(
    down: PointerInputChange,
    pass: PointerEventPass = PointerEventPass.Main,
    consumeUp: Boolean = false,
): PointerInputChange? {
    while (true) {
        val change = awaitPointerEvent(pass).changes.firstOrNull { it.id == down.id } ?: return null
        if (!change.pressed) {
            if (consumeUp) change.consume()
            return null
        }
        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
            change.consume()
            return change
        }
    }
}

// True when the pointer stays down and does not move past the touch slop for the long-press delay,
// read without consuming, so that a tap or a scroll goes on as without it
suspend fun AwaitPointerEventScope.staysDownAndStill(
    down: PointerInputChange,
    timeoutMillis: Long = viewConfiguration.longPressTimeoutMillis,
    pass: PointerEventPass = PointerEventPass.Initial,
): Boolean =
    withTimeoutOrNull(timeoutMillis) {
        var staysDown = true
        while (staysDown) {
            val event = awaitPointerEvent(pass)
            val change = event.changes.firstOrNull { it.id == down.id }
            staysDown = event.changes.count { it.pressed } == 1 &&
                change != null && change.pressed &&
                (change.position - down.position).getDistance() <= viewConfiguration.touchSlop
        }
        false
    } == null

// Takes every event of this finger until it lifts, so that nothing under it reads a tap
suspend fun AwaitPointerEventScope.takeTheLift(
    down: PointerInputChange,
    pass: PointerEventPass = PointerEventPass.Main,
) {
    while (true) {
        val event = awaitPointerEvent(pass)
        if (event.type == PointerEventType.Press && event.changes.none { it.id == down.id }) return
        val change = event.changes.firstOrNull { it.id == down.id } ?: return
        change.consume()
        if (!change.pressed) return
    }
}

// Opens a touch long-press action (typically a context menu) on Initial pass and consumes the
// finger's release so child click targets never fire when the finger lifts
fun Modifier.onTouchLongPress(
    enabled: Boolean = true,
    key: Any? = Unit,
    onLongPress: (Offset) -> Unit,
): Modifier = if (!enabled) this else this.pointerInput(key) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.type != PointerEventType.Press) continue
            if (event.changes.count { it.pressed } != 1) continue
            val down = event.changes.firstOrNull { it.pressed } ?: continue
            if (down.type != PointerType.Touch) continue
            if (!staysDownAndStill(down)) continue
            onLongPress(down.position)
            takeTheLift(down, PointerEventPass.Initial)
        }
    }
}

// Follows the pointer until it lifts, true then, false when it goes away
suspend fun AwaitPointerEventScope.follow(id: PointerId, onMove: (PointerInputChange) -> Unit): Boolean {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == id } ?: return false
        if (!change.pressed) return true
        change.consume()
        onMove(change)
    }
}
