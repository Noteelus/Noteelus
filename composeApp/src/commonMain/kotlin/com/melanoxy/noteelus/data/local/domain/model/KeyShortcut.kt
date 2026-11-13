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
    val shortcutRule: (KeyEvent, PlatformOs) -> Boolean
) {

    // Not with Alt: Cmd+Option+F is Replace on the Mac
    FIND({ event, _ ->
        event.type == KeyEventType.KeyDown &&
                event.key == Key.F &&
                !event.isAltPressed &&
                (event.isCtrlPressed || event.isMetaPressed)
    }),

    // Cmd+Option+F on the Mac, where Cmd+H hides the app and Ctrl+H deletes the letter before the
    // cursor. Ctrl+H elsewhere
    REPLACE({ event, os ->
        event.type == KeyEventType.KeyDown &&
                if (os == PlatformOs.MAC) {
                    event.key == Key.F && event.isMetaPressed && event.isAltPressed
                } else {
                    event.key == Key.H && (event.isCtrlPressed || event.isMetaPressed)
                }
    }),

    // Cmd or Ctrl, as for Find: Cmd+Z on the Mac and an iPad, Ctrl+Z on Windows and Android. Each
    // key the text field would undo or redo with is taken here, so that its own history never acts.
    // The text field of Windows undoes with Alt+Backspace too. On the Mac it deletes the word before
    // the cursor, and on Android the line before it
    UNDO({ event, os ->
        event.type == KeyEventType.KeyDown &&
                ((event.key == Key.Z && !event.isShiftPressed && (event.isCtrlPressed || event.isMetaPressed)) ||
                        (event.key == Key.Backspace && event.isAltPressed && os == PlatformOs.WINDOWS))
    }),

    REDO({ event, _ ->
        event.type == KeyEventType.KeyDown &&
                ((event.key == Key.Z && event.isShiftPressed) || event.key == Key.Y) &&
                (event.isCtrlPressed || event.isMetaPressed)
    }),

    BOLD({ event, os -> event.isFormatKey(Key.B, os) }),

    ITALIC({ event, os -> event.isFormatKey(Key.I, os) }),

    UNDERLINE({ event, os -> event.isFormatKey(Key.U, os) }),

    // The link field, as in most editors: Cmd+K on the Mac, Ctrl+K elsewhere
    LINK({ event, os -> event.isFormatKey(Key.K, os) }),

    NAVIGATE_BACK({ event, os ->
        event.type == KeyEventType.KeyDown &&
                if (os == PlatformOs.MAC || os == PlatformOs.IOS) {
                    event.key == Key.LeftBracket &&
                            event.isMetaPressed &&
                            !event.isCtrlPressed &&
                            !event.isAltPressed &&
                            !event.isShiftPressed
                } else {
                    event.key == Key.DirectionLeft &&
                            event.isAltPressed &&
                            !event.isCtrlPressed &&
                            !event.isMetaPressed &&
                            !event.isShiftPressed
                }
    }),

    NAVIGATE_FORWARD({ event, os ->
        event.type == KeyEventType.KeyDown &&
                if (os == PlatformOs.MAC || os == PlatformOs.IOS) {
                    event.key == Key.RightBracket &&
                            event.isMetaPressed &&
                            !event.isCtrlPressed &&
                            !event.isAltPressed &&
                            !event.isShiftPressed
                } else {
                    event.key == Key.DirectionRight &&
                            event.isAltPressed &&
                            !event.isCtrlPressed &&
                            !event.isMetaPressed &&
                            !event.isShiftPressed
                }
    });

    companion object {
        fun fromKeyEvent(event: KeyEvent, platformOs: PlatformOs): KeyShortcut? {
            return entries.firstOrNull { it.shortcutRule(event, platformOs) }
        }
    }

}

// The letter with Cmd on the Mac, where Ctrl+B moves the cursor back one letter in any text field.
// With Ctrl or Cmd elsewhere, as for Find: Ctrl on Windows and with the keyboard of a phone, Cmd too
// on an iPad
private fun KeyEvent.isFormatKey(letter: Key, os: PlatformOs): Boolean {
    val withTheCommandKey = if (os == PlatformOs.MAC) isMetaPressed && !isCtrlPressed else isCtrlPressed || isMetaPressed
    return type == KeyEventType.KeyDown && key == letter && withTheCommandKey && !isShiftPressed && !isAltPressed
}

private val platformOs by lazy { getPlatform().platformOs }

fun KeyEvent.toShortcut(os: PlatformOs = platformOs): KeyShortcut? {
    return KeyShortcut.fromKeyEvent(this, os)
}

// The keys as a tooltip names them: with the symbols of the Mac there, with Ctrl elsewhere
fun KeyShortcut.keysName(os: PlatformOs = platformOs): String {
    val isMac = os == PlatformOs.MAC
    return when (this) {
        KeyShortcut.FIND -> if (isMac) "⌘F" else "Ctrl+F"
        KeyShortcut.REPLACE -> if (isMac) "⌥⌘F" else "Ctrl+H"
        KeyShortcut.UNDO -> if (isMac) "⌘Z" else "Ctrl+Z"
        KeyShortcut.REDO -> if (isMac) "⇧⌘Z" else "Ctrl+Y"
        KeyShortcut.BOLD -> if (isMac) "⌘B" else "Ctrl+B"
        KeyShortcut.ITALIC -> if (isMac) "⌘I" else "Ctrl+I"
        KeyShortcut.UNDERLINE -> if (isMac) "⌘U" else "Ctrl+U"
        KeyShortcut.LINK -> if (isMac) "⌘K" else "Ctrl+K"
        KeyShortcut.NAVIGATE_BACK -> if (isMac) "⌘[" else "Alt+←"
        KeyShortcut.NAVIGATE_FORWARD -> if (isMac) "⌘]" else "Alt+→"
    }
}

// Paste, with the keys of Bold and the others: no shortcut of the app, as a field pastes text itself.
// The note takes it first only when files or a picture are copied
fun KeyEvent.isPasteKey(os: PlatformOs = platformOs): Boolean = isFormatKey(Key.V, os)
