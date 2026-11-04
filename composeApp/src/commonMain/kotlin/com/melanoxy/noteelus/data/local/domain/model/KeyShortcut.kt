package com.melanoxy.noteelus.data.local.domain.model

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.melanoxy.noteelus.PlatformOs
import com.melanoxy.noteelus.getPlatform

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
    }),

    // Cmd or Ctrl, as for Find: Cmd+Z on the Mac and an iPad, Ctrl+Z on Windows and Android. Each
    // key the text field would undo or redo with is taken here, so that its own history never acts
    UNDO({ event ->
        event.type == KeyEventType.KeyDown &&
                ((event.key == Key.Z && !event.isShiftPressed && (event.isCtrlPressed || event.isMetaPressed)) ||
                        (event.key == Key.Backspace && event.isAltPressed && undoesWithAltBackspace))
    }),

    REDO({ event ->
        event.type == KeyEventType.KeyDown &&
                ((event.key == Key.Z && event.isShiftPressed) || event.key == Key.Y) &&
                (event.isCtrlPressed || event.isMetaPressed)
    });

    companion object {
        fun fromKeyEvent(event: KeyEvent): KeyShortcut? {
            return entries.firstOrNull { it.shortcutRule(event) }
        }
    }

}

// The text field of Windows undoes with Alt+Backspace too. On the Mac it deletes the word before the
// cursor, and on Android the line before it
private val undoesWithAltBackspace by lazy { getPlatform().platformOs == PlatformOs.WINDOWS }

fun KeyEvent.toShortcut(): KeyShortcut? {
    return KeyShortcut.fromKeyEvent(this)
}