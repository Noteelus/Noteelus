@file:OptIn(InternalComposeUiApi::class)

package com.melanoxy.noteelus.data.local.domain.model

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import kotlin.test.Test
import kotlin.test.assertEquals

// Cmd on the Mac and an iPad, Ctrl elsewhere: either one works everywhere, as for Find
class KeyShortcutTest {

    private fun keyDown(
        key: Key,
        cmd: Boolean = false,
        ctrl: Boolean = false,
        shift: Boolean = false,
        alt: Boolean = false,
    ) = KeyEvent(key, KeyEventType.KeyDown, isMetaPressed = cmd, isCtrlPressed = ctrl, isShiftPressed = shift, isAltPressed = alt)

    @Test
    fun cmdOrCtrlWithZUndoes() {
        assertEquals(KeyShortcut.UNDO, keyDown(Key.Z, cmd = true).toShortcut())
        assertEquals(KeyShortcut.UNDO, keyDown(Key.Z, ctrl = true).toShortcut())
    }

    // Cmd+Y is a redo of the Mac's text field too: it must not reach it
    @Test
    fun cmdOrCtrlWithShiftZOrWithYRedoes() {
        assertEquals(KeyShortcut.REDO, keyDown(Key.Z, cmd = true, shift = true).toShortcut())
        assertEquals(KeyShortcut.REDO, keyDown(Key.Z, ctrl = true, shift = true).toShortcut())
        assertEquals(KeyShortcut.REDO, keyDown(Key.Y, ctrl = true).toShortcut())
        assertEquals(KeyShortcut.REDO, keyDown(Key.Y, cmd = true).toShortcut())
    }

    @Test
    fun zOrYWithoutCmdOrCtrlIsALetter() {
        assertEquals(null, keyDown(Key.Z).toShortcut())
        assertEquals(null, keyDown(Key.Z, shift = true).toShortcut())
        assertEquals(null, keyDown(Key.Y).toShortcut())
        assertEquals(null, keyDown(Key.Z, alt = true).toShortcut())
    }

    // The key down undoes once: the key up is left to the field, which does nothing with it
    @Test
    fun theKeyUpIsNoShortcut() {
        val keyUp = KeyEvent(Key.Z, KeyEventType.KeyUp, isMetaPressed = true, isCtrlPressed = true)
        assertEquals(null, keyUp.toShortcut())
    }

    // On the Mac, Alt+Backspace deletes the word before the cursor
    @Test
    fun altBackspaceStaysTheFieldsOnTheMac() {
        if (!System.getProperty("os.name").contains("Mac")) return
        assertEquals(null, keyDown(Key.Backspace, alt = true).toShortcut())
    }
}
