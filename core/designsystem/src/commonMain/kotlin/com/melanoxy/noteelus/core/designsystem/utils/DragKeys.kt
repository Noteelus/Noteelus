package com.melanoxy.noteelus.ui.components.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

// Esc during a drag of the explorer or of the pane, wherever the keys are. A drag leaves the keys
// where they were, in the editor or in a paragraph typed in, so that they are still there once it
// ends: Esc reaches it here, before whatever has them. Only when nothing has the keys does a drag
// take them, since a key then reaches nothing
internal class DragKeys {
    // Whether anything of the screen has the keys
    var hasFocus = false
    var isFallbackFocus = false
    val hasKeys: Boolean get() = hasFocus && !isFallbackFocus

    private class Drag(val isGoing: () -> Boolean, val cancel: () -> Unit)

    private val drags = mutableListOf<Drag>()

    fun register(isGoing: () -> Boolean, cancel: () -> Unit): () -> Unit {
        val drag = Drag(isGoing, cancel)
        drags += drag
        return { drags -= drag }
    }

    // Esc while a drag goes on cancels it, and goes no further
    fun onPreviewKey(isEsc: Boolean, isDown: Boolean): Boolean {
        if (!isEsc) return false
        val going = drags.firstOrNull { it.isGoing() } ?: return false
        if (isDown) going.cancel()
        return true
    }
}

internal val LocalDragKeys = staticCompositionLocalOf<DragKeys?> { null }

// Around everything a drag may start from and every place the keys may be
internal fun Modifier.dragKeysHome(keys: DragKeys): Modifier = this
    .onFocusChanged { keys.hasFocus = it.hasFocus }
    .onPreviewKeyEvent { event -> keys.onPreviewKey(event.key == Key.Escape, event.type == KeyEventType.KeyDown) }

// A drag that Esc cancels while it goes on, wherever the keys are
@Composable
internal fun RegisterDragEsc(keys: DragKeys?, isGoing: () -> Boolean, cancel: () -> Unit) {
    if (keys == null) return
    val going by rememberUpdatedState(isGoing)
    val cancelling by rememberUpdatedState(cancel)
    DisposableEffect(keys) {
        val unregister = keys.register({ going() }, { cancelling() })
        onDispose { unregister() }
    }
}
