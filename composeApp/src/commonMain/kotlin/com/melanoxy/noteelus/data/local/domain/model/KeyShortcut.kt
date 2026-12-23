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
import com.melanoxy.noteelus.core.common.PlatformOs
import com.melanoxy.noteelus.core.common.getPlatform

enum class KeyShortcut(
    val shortcutRule: (KeyEvent, PlatformOs) -> Boolean
) {

    // Not with Alt: Cmd+Option+F is Replace on the Mac
    FIND({ event, _ ->
        event.type == KeyEventType.KeyDown &&
                event.key == Key.F &&
                !event.isAltPressed &&
                !event.isShiftPressed &&
                (event.isCtrlPressed || event.isMetaPressed)
    }),

    // « Fichiers », the library of the notes' files: Shift+Cmd+F on the Mac, Ctrl+Shift+F elsewhere
    FILES({ event, os ->
        event.type == KeyEventType.KeyDown &&
                event.key == Key.F &&
                event.isShiftPressed &&
                !event.isAltPressed &&
                (if (os == PlatformOs.MAC) event.isMetaPressed && !event.isCtrlPressed else event.isCtrlPressed || event.isMetaPressed)
    }),

    // « Agenda », weekly planner & Google Calendar: Shift+Cmd+J on the Mac, Ctrl+Shift+J elsewhere
    AGENDA({ event, os ->
        event.type == KeyEventType.KeyDown &&
                event.key == Key.J &&
                event.isShiftPressed &&
                !event.isAltPressed &&
                (if (os == PlatformOs.MAC) event.isMetaPressed && !event.isCtrlPressed else event.isCtrlPressed || event.isMetaPressed)
    }),

    // « Carte des notes »: Shift+Cmd+G on the Mac, Ctrl+Shift+G elsewhere
    NOTES_MAP({ event, os ->
        event.type == KeyEventType.KeyDown &&
                event.key == Key.G &&
                event.isShiftPressed &&
                !event.isAltPressed &&
                (if (os == PlatformOs.MAC) event.isMetaPressed && !event.isCtrlPressed else event.isCtrlPressed || event.isMetaPressed)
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

    // Précédent and Suivant, the note open before and the one come back from, as a browser's: Cmd+[
    // and Cmd+] on the Mac and an iPad, where Option with an arrow moves the cursor by a word;
    // Alt+← and Alt+→ on Windows. None on Android, where Alt with an arrow goes to an end of the
    // line and the system's Back does it
    NAVIGATE_BACK({ event, os -> event.isHistoryKey(Key.LeftBracket, Key.DirectionLeft, os) }),

    NAVIGATE_FORWARD({ event, os -> event.isHistoryKey(Key.RightBracket, Key.DirectionRight, os) });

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

// The bracket with Cmd alone on the Mac and an iPad, the arrow with Alt alone on Windows. AltGr,
// which a French keyboard of Windows types [ and ] with, is Ctrl and Alt together: never taken
private fun KeyEvent.isHistoryKey(bracket: Key, arrow: Key, os: PlatformOs): Boolean {
    if (type != KeyEventType.KeyDown || isShiftPressed) return false
    return when (os) {
        PlatformOs.MAC, PlatformOs.IOS -> key == bracket && isMetaPressed && !isCtrlPressed && !isAltPressed
        PlatformOs.WINDOWS -> key == arrow && isAltPressed && !isCtrlPressed && !isMetaPressed
        PlatformOs.ANDROID -> false
    }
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
        KeyShortcut.FILES -> if (isMac) "⇧⌘F" else "Ctrl+Shift+F"
        KeyShortcut.AGENDA -> if (isMac) "⇧⌘J" else "Ctrl+Shift+J"
        KeyShortcut.NOTES_MAP -> if (isMac) "⇧⌘G" else "Ctrl+Shift+G"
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

// Select all: Cmd+A or Ctrl+A (both work on macOS too, as for Find, Undo and Redo)
fun KeyEvent.isSelectAllShortcut(): Boolean =
    type == KeyEventType.KeyDown &&
        key == Key.A &&
        !isAltPressed &&
        !isShiftPressed &&
        (isCtrlPressed || isMetaPressed)

// Copy, cut and paste shortcuts while a multi-block selection is active in the rendered pane
fun KeyEvent.isPaneSelectionKey(letter: Key): Boolean =
    type == KeyEventType.KeyDown &&
        key == letter &&
        !isAltPressed &&
        !isShiftPressed &&
        (isCtrlPressed || isMetaPressed)

fun KeyEvent.isFindOrReplaceShortcut(os: PlatformOs = platformOs): Boolean {
    val shortcut = toShortcut(os)
    return shortcut == KeyShortcut.FIND || shortcut == KeyShortcut.REPLACE
}

// Arc-style Space shortcuts: Ctrl+1..9 on macOS (Alt+1..9 elsewhere) jumps to Space N,
// and Ctrl+Alt+Left/Right cycles across Spaces when two or more exist.
fun spaceShortcutTarget(
    event: KeyEvent,
    os: PlatformOs = platformOs,
    currentIndex: Int,
    spaceCount: Int,
): Int? {
    if (spaceCount < 1) return null
    val digitIndex = when (event.key) {
        Key.One, Key.NumPad1 -> 0
        Key.Two, Key.NumPad2 -> 1
        Key.Three, Key.NumPad3 -> 2
        Key.Four, Key.NumPad4 -> 3
        Key.Five, Key.NumPad5 -> 4
        Key.Six, Key.NumPad6 -> 5
        Key.Seven, Key.NumPad7 -> 6
        Key.Eight, Key.NumPad8 -> 7
        Key.Nine, Key.NumPad9 -> 8
        else -> null
    }
    if (digitIndex != null && !event.isMetaPressed && !event.isShiftPressed) {
        val modMatches = if (os == PlatformOs.MAC) {
            event.isCtrlPressed && !event.isAltPressed
        } else {
            event.isAltPressed && !event.isCtrlPressed
        }
        if (modMatches && digitIndex < spaceCount) return digitIndex
    }
    if (spaceCount >= 2 && event.isCtrlPressed && event.isAltPressed && !event.isMetaPressed && !event.isShiftPressed) {
        val safeCurrent = currentIndex.coerceIn(0, spaceCount - 1)
        return when (event.key) {
            Key.DirectionLeft -> (safeCurrent - 1 + spaceCount) % spaceCount
            Key.DirectionRight -> (safeCurrent + 1) % spaceCount
            else -> null
        }
    }
    return null
}
