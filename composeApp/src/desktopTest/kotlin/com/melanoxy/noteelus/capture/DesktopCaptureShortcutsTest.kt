package com.melanoxy.noteelus.capture

import com.melanoxy.noteelus.data.capture.CaptureShortcutAction
import com.melanoxy.noteelus.data.capture.DesktopCaptureSettings
import com.melanoxy.noteelus.data.capture.DesktopGlobalHotkeyRegistry
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import java.awt.event.KeyEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class DesktopCaptureShortcutsTest {

    @Test
    fun formatShortcutLabelUsesMacControlOrderAndWindowsAltOrder() {
        assertEquals(
            "⌃⇧4",
            DesktopGlobalHotkeyRegistry.formatShortcutLabel(
                KeyEvent.VK_4,
                CaptureShortcutAction.MOD_CTRL or CaptureShortcutAction.MOD_SHIFT,
                isMac = true,
            ),
        )
        assertEquals(
            "⌃⌥⇧⌘K",
            DesktopGlobalHotkeyRegistry.formatShortcutLabel(
                KeyEvent.VK_K,
                CaptureShortcutAction.MOD_CTRL or
                    CaptureShortcutAction.MOD_ALT or
                    CaptureShortcutAction.MOD_SHIFT or
                    CaptureShortcutAction.MOD_PRIMARY,
                isMac = true,
            ),
        )
        assertEquals(
            "Ctrl+Alt+Shift+4",
            DesktopGlobalHotkeyRegistry.formatShortcutLabel(
                KeyEvent.VK_4,
                CaptureShortcutAction.MOD_PRIMARY or
                    CaptureShortcutAction.MOD_ALT or
                    CaptureShortcutAction.MOD_SHIFT,
                isMac = false,
            ),
        )
    }

    @Test
    fun defaultCaptureShortcutsAvoidMacNativeAndBrowserConflicts() {
        val macSettings = DesktopCaptureSettings(InMemoryDeviceSettings(), isMacOs = true)
        val macSnap = macSettings.toSnapshot(0, emptyList())
        val byActionMac = macSnap.shortcuts.associate { it.action to it.displayLabel }
        assertEquals("⌃⇧2", byActionMac[CaptureShortcutAction.SCREENSHOT_AREA])
        assertEquals("⌃⇧3", byActionMac[CaptureShortcutAction.SCROLL_SCREENSHOT])
        assertEquals("⌃⇧4", byActionMac[CaptureShortcutAction.VIDEO_CAPTURE])
        assertEquals("⌃⇧N", byActionMac[CaptureShortcutAction.TEXT_CAPTURE])
        assertEquals("⌃⇧W", byActionMac[CaptureShortcutAction.WEBCLIP])
        assertEquals("⌃⇧V", byActionMac[CaptureShortcutAction.CLIPBOARD_HISTORY])
        assertFalse(byActionMac.values.any { it.contains("⌘") })

        val winSettings = DesktopCaptureSettings(InMemoryDeviceSettings(), isMacOs = false)
        val winSnap = winSettings.toSnapshot(0, emptyList())
        val byActionWin = winSnap.shortcuts.associate { it.action to it.displayLabel }
        assertEquals("Ctrl+Alt+Shift+2", byActionWin[CaptureShortcutAction.SCREENSHOT_AREA])
        assertEquals("Ctrl+Alt+Shift+4", byActionWin[CaptureShortcutAction.VIDEO_CAPTURE])
        assertEquals("Ctrl+Alt+Shift+V", byActionWin[CaptureShortcutAction.CLIPBOARD_HISTORY])
    }

    @Test
    fun migratesV1DefaultBindingsWhilePreservingCustomUserShortcuts() {
        val raw = InMemoryDeviceSettings()
        // Simulate legacy v1 persistence: VIDEO_CAPTURE kept default Cmd+Shift+4, WEBCLIP customized to Cmd+Opt+K
        raw.setInt("capture.shortcut.video_capture.keyCode", KeyEvent.VK_4)
        raw.setInt("capture.shortcut.video_capture.mods", CaptureShortcutAction.LEGACY_V1_DEFAULT_MODS)
        raw.setInt("capture.shortcut.webclip.keyCode", KeyEvent.VK_K)
        raw.setInt(
            "capture.shortcut.webclip.mods",
            CaptureShortcutAction.MOD_PRIMARY or CaptureShortcutAction.MOD_ALT,
        )

        val migrated = DesktopCaptureSettings(raw, isMacOs = true)
        val snap = migrated.toSnapshot(0, emptyList()).shortcuts.associateBy { it.action }

        assertEquals("⌃⇧4", snap[CaptureShortcutAction.VIDEO_CAPTURE]?.displayLabel)
        assertEquals("⌥⌘K", snap[CaptureShortcutAction.WEBCLIP]?.displayLabel)
    }
}
