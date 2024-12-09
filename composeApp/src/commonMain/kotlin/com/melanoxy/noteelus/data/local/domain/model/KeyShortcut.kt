package com.melanoxy.noteelus.data.local.domain.model

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

enum class KeyShortcut(
    val shortcutRule: (KeyEvent) -> Boolean
) {

    FIND({ event ->
        event.type == KeyEventType.KeyDown &&
                event.key == Key.F &&
                (event.isCtrlPressed || event.isMetaPressed)
    }),

    REPLACE({ event -> // todo for mac should be something else
        event.type == KeyEventType.KeyDown &&
                event.key == Key.H &&
                (event.isCtrlPressed || event.isMetaPressed)
    });

    companion object {
        fun fromKeyEvent(event: KeyEvent): KeyShortcut? {
            return entries.firstOrNull { it.shortcutRule(event) }
        }
    }

}

fun KeyEvent.toShortcut(): KeyShortcut? {
    return KeyShortcut.fromKeyEvent(this)
}