package com.melanoxy.noteelus.ui.components.utils

import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange

// The first move of the pointer past the slop, consumed so that the underlying click does not come;
// null when it lifts before
internal suspend fun AwaitPointerEventScope.awaitMoveBeyondTheSlop(down: PointerInputChange): PointerInputChange? {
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
internal suspend fun AwaitPointerEventScope.follow(id: PointerId, onMove: (PointerInputChange) -> Unit): Boolean {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == id } ?: return false
        if (!change.pressed) return true
        change.consume()
        onMove(change)
    }
}
