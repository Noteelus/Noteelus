package com.melanoxy.noteelus.core.designsystem.utils

import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange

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

// Follows the pointer until it lifts, true then, false when it goes away
suspend fun AwaitPointerEventScope.follow(id: PointerId, onMove: (PointerInputChange) -> Unit): Boolean {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == id } ?: return false
        if (!change.pressed) return true
        change.consume()
        onMove(change)
    }
}
