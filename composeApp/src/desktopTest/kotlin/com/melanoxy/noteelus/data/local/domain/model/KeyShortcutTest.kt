@file:OptIn(InternalComposeUiApi::class)

package com.melanoxy.noteelus.data.local.domain.model

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import com.melanoxy.noteelus.PlatformOs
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
        assertEquals(null, keyDown(Key.Backspace, alt = true).toShortcut(PlatformOs.MAC))
        assertEquals(KeyShortcut.UNDO, keyDown(Key.Backspace, alt = true).toShortcut(PlatformOs.WINDOWS))
    }

    // ---- BOLD, ITALIC, UNDERLINE ----

    @Test
    fun cmdWithBIOrUFormatsOnTheMac() {
        assertEquals(KeyShortcut.BOLD, keyDown(Key.B, cmd = true).toShortcut(PlatformOs.MAC))
        assertEquals(KeyShortcut.ITALIC, keyDown(Key.I, cmd = true).toShortcut(PlatformOs.MAC))
        assertEquals(KeyShortcut.UNDERLINE, keyDown(Key.U, cmd = true).toShortcut(PlatformOs.MAC))
    }

    // Ctrl+B moves the cursor back one letter in any text field of the Mac
    @Test
    fun ctrlWithBIOrUStaysTheFieldsOnTheMac() {
        assertEquals(null, keyDown(Key.B, ctrl = true).toShortcut(PlatformOs.MAC))
        assertEquals(null, keyDown(Key.I, ctrl = true).toShortcut(PlatformOs.MAC))
        assertEquals(null, keyDown(Key.U, ctrl = true).toShortcut(PlatformOs.MAC))
    }

    // Ctrl on Windows and with the keyboard of a phone or an iPad. Cmd too, as for Find: an iPad
    // user types it
    @Test
    fun ctrlOrCmdWithBIOrUFormatsElsewhere() {
        listOf(PlatformOs.WINDOWS, PlatformOs.ANDROID, PlatformOs.IOS).forEach { os ->
            assertEquals(KeyShortcut.BOLD, keyDown(Key.B, ctrl = true).toShortcut(os), "$os")
            assertEquals(KeyShortcut.ITALIC, keyDown(Key.I, ctrl = true).toShortcut(os), "$os")
            assertEquals(KeyShortcut.UNDERLINE, keyDown(Key.U, ctrl = true).toShortcut(os), "$os")
            assertEquals(KeyShortcut.BOLD, keyDown(Key.B, cmd = true).toShortcut(os), "$os")
        }
    }

    @Test
    fun bIOrUWithShiftOrAltOrNothingIsNoFormat() {
        PlatformOs.entries.forEach { os ->
            listOf(Key.B, Key.I, Key.U).forEach { key ->
                assertEquals(null, keyDown(key).toShortcut(os), "$key on $os")
                assertEquals(null, keyDown(key, cmd = true, ctrl = true, shift = true).toShortcut(os), "$key on $os")
                assertEquals(null, keyDown(key, cmd = true, ctrl = true, alt = true).toShortcut(os), "$key on $os")
            }
        }
    }

    // The link field: Cmd+K on the Mac, where Ctrl+K deletes to the end of the line, Ctrl+K elsewhere
    @Test
    fun cmdKOnTheMacAndCtrlKElsewhereOpenTheLinkField() {
        assertEquals(KeyShortcut.LINK, keyDown(Key.K, cmd = true).toShortcut(PlatformOs.MAC))
        assertEquals(null, keyDown(Key.K, ctrl = true).toShortcut(PlatformOs.MAC))
        assertEquals(KeyShortcut.LINK, keyDown(Key.K, ctrl = true).toShortcut(PlatformOs.WINDOWS))
        assertEquals(null, keyDown(Key.K).toShortcut(PlatformOs.WINDOWS))
    }

    // ---- FIND AND REPLACE ----

    // Cmd+H hides the app on the Mac, and Ctrl+H deletes the letter before the cursor there
    @Test
    fun cmdOptionFReplacesOnTheMac() {
        assertEquals(KeyShortcut.REPLACE, keyDown(Key.F, cmd = true, alt = true).toShortcut(PlatformOs.MAC))
        assertEquals(KeyShortcut.FIND, keyDown(Key.F, cmd = true).toShortcut(PlatformOs.MAC))
        assertEquals(null, keyDown(Key.H, cmd = true).toShortcut(PlatformOs.MAC))
        assertEquals(null, keyDown(Key.H, ctrl = true).toShortcut(PlatformOs.MAC))
    }

    // Whatever the order the rules are tried in
    @Test
    fun replaceOnTheMacNeedsOption() {
        assertEquals(false, KeyShortcut.REPLACE.shortcutRule(keyDown(Key.F, cmd = true), PlatformOs.MAC))
        assertEquals(false, KeyShortcut.FIND.shortcutRule(keyDown(Key.F, cmd = true, alt = true), PlatformOs.MAC))
    }

    @Test
    fun ctrlHReplacesElsewhere() {
        listOf(PlatformOs.WINDOWS, PlatformOs.ANDROID, PlatformOs.IOS).forEach { os ->
            assertEquals(KeyShortcut.REPLACE, keyDown(Key.H, ctrl = true).toShortcut(os), "$os")
            assertEquals(KeyShortcut.FIND, keyDown(Key.F, ctrl = true).toShortcut(os), "$os")
        }
    }

    // ---- WHAT A TOOLTIP SAYS ----

    @Test
    fun aTooltipNamesTheKeysOfItsPlatform() {
        assertEquals("⌘B", KeyShortcut.BOLD.keysName(PlatformOs.MAC))
        assertEquals("⌘I", KeyShortcut.ITALIC.keysName(PlatformOs.MAC))
        assertEquals("⌘U", KeyShortcut.UNDERLINE.keysName(PlatformOs.MAC))
        assertEquals("⌘Z", KeyShortcut.UNDO.keysName(PlatformOs.MAC))
        assertEquals("⇧⌘Z", KeyShortcut.REDO.keysName(PlatformOs.MAC))
        assertEquals("Ctrl+B", KeyShortcut.BOLD.keysName(PlatformOs.WINDOWS))
        assertEquals("Ctrl+I", KeyShortcut.ITALIC.keysName(PlatformOs.WINDOWS))
        assertEquals("Ctrl+U", KeyShortcut.UNDERLINE.keysName(PlatformOs.WINDOWS))
        assertEquals("Ctrl+Z", KeyShortcut.UNDO.keysName(PlatformOs.WINDOWS))
        assertEquals("Ctrl+Y", KeyShortcut.REDO.keysName(PlatformOs.WINDOWS))
    }

    // ---- NAVIGATE BACK & FORWARD ----

    @Test
    fun cmdBracketsNavigateOnMac() {
        assertEquals(KeyShortcut.NAVIGATE_BACK, keyDown(Key.LeftBracket, cmd = true).toShortcut(PlatformOs.MAC))
        assertEquals(KeyShortcut.NAVIGATE_FORWARD, keyDown(Key.RightBracket, cmd = true).toShortcut(PlatformOs.MAC))
    }

    @Test
    fun altArrowsNavigateOnWindowsAndAndroid() {
        listOf(PlatformOs.WINDOWS, PlatformOs.ANDROID).forEach { os ->
            assertEquals(KeyShortcut.NAVIGATE_BACK, keyDown(Key.DirectionLeft, alt = true).toShortcut(os), "$os back")
            assertEquals(KeyShortcut.NAVIGATE_FORWARD, keyDown(Key.DirectionRight, alt = true).toShortcut(os), "$os forward")
        }
    }

    @Test
    fun altArrowsDoNotNavigateOnMac() {
        // On Mac, Alt+Left/Right jumps words in text fields
        assertEquals(null, keyDown(Key.DirectionLeft, alt = true).toShortcut(PlatformOs.MAC))
        assertEquals(null, keyDown(Key.DirectionRight, alt = true).toShortcut(PlatformOs.MAC))
    }

    @Test
    fun cmdBracketsDoNotNavigateOnWindows() {
        assertEquals(null, keyDown(Key.LeftBracket, cmd = true).toShortcut(PlatformOs.WINDOWS))
        assertEquals(null, keyDown(Key.RightBracket, cmd = true).toShortcut(PlatformOs.WINDOWS))
    }

    @Test
    fun navigationShortcutsRequireExactModifiers() {
        // Extra modifiers (Shift, Ctrl) invalidate shortcut
        assertEquals(null, keyDown(Key.LeftBracket, cmd = true, shift = true).toShortcut(PlatformOs.MAC))
        assertEquals(null, keyDown(Key.LeftBracket, cmd = true, ctrl = true).toShortcut(PlatformOs.MAC))
        assertEquals(null, keyDown(Key.DirectionLeft, alt = true, shift = true).toShortcut(PlatformOs.WINDOWS))
        assertEquals(null, keyDown(Key.DirectionLeft, alt = true, ctrl = true).toShortcut(PlatformOs.WINDOWS))

        // Bare keys without modifiers
        assertEquals(null, keyDown(Key.LeftBracket).toShortcut(PlatformOs.MAC))
        assertEquals(null, keyDown(Key.DirectionLeft).toShortcut(PlatformOs.WINDOWS))
    }

    @Test
    fun navigationKeysNamesMatchPlatformConventions() {
        assertEquals("⌘[", KeyShortcut.NAVIGATE_BACK.keysName(PlatformOs.MAC))
        assertEquals("⌘]", KeyShortcut.NAVIGATE_FORWARD.keysName(PlatformOs.MAC))
        assertEquals("Alt+←", KeyShortcut.NAVIGATE_BACK.keysName(PlatformOs.WINDOWS))
        assertEquals("Alt+→", KeyShortcut.NAVIGATE_FORWARD.keysName(PlatformOs.WINDOWS))
    }
}
