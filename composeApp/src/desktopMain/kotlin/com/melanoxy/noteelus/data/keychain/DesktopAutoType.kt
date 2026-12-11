package com.melanoxy.noteelus.data.keychain

import com.melanoxy.noteelus.ui.components.fileKit.core.platform.mac.foundation.Foundation
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.BaseTSD
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import java.awt.GraphicsEnvironment

/**
 * Captures the previously focused OS window/app before Quick-Fill opens, restores focus,
 * and types Unicode text / Tab / Enter directly via CGEvent (macOS) or SendInput (Windows).
 */
object DesktopAutoType {
    private val os = System.getProperty("os.name").orEmpty().lowercase()
    private val isMac = "mac" in os
    private val isWindows = "win" in os

    @Volatile private var previousMacPid: Int = -1
    @Volatile private var previousWinHwnd: WinDef.HWND? = null

    fun capturePreviousTarget() {
        if (GraphicsEnvironment.isHeadless() || System.getProperty("noteelus.keystore") == "memory") return
        when {
            isMac -> runCatching {
                NativeLibrary.getInstance("/System/Library/Frameworks/AppKit.framework/AppKit")
                val ws = Foundation.invoke("NSWorkspace", "sharedWorkspace")
                val front = Foundation.invoke(ws, "frontmostApplication")
                if (!Foundation.isNil(front)) {
                    val pid = Foundation.invoke(front, "processIdentifier").toInt()
                    val selfPid = ProcessHandle.current().pid().toInt()
                    if (pid > 0 && pid != selfPid) {
                        previousMacPid = pid
                    }
                }
            }
            isWindows -> runCatching {
                val hwnd = User32.INSTANCE.GetForegroundWindow()
                if (hwnd != null) previousWinHwnd = hwnd
            }
        }
    }

    fun isMacAccessibilityGranted(): Boolean {
        if (!isMac || GraphicsEnvironment.isHeadless() || System.getProperty("noteelus.keystore") == "memory") return false
        return runCatching { ApplicationServices.INSTANCE.AXIsProcessTrusted() }.getOrDefault(false)
    }

    fun requestMacAccessibilityPermission() {
        if (!isMac || GraphicsEnvironment.isHeadless() || System.getProperty("noteelus.keystore") == "memory") return
        runCatching {
            val yes = Foundation.invoke("NSNumber", "numberWithBool:", 1)
            val key = Foundation.nsString("AXTrustedCheckOptionPrompt")
            val dict = Foundation.invoke("NSDictionary", "dictionaryWithObject:forKey:", yes, key)
            ApplicationServices.INSTANCE.AXIsProcessTrustedWithOptions(Pointer(dict.toLong()))
        }
    }

    fun autoTypeCredentials(username: String, password: String, pressEnter: Boolean = false): Boolean {
        if (GraphicsEnvironment.isHeadless() || System.getProperty("noteelus.keystore") == "memory") return false
        return when {
            isMac -> typeMac {
                if (username.isNotEmpty()) {
                    sendMacText(username)
                    if (password.isNotEmpty()) {
                        Thread.sleep(25)
                        sendMacVirtualKey(K_VK_TAB)
                        Thread.sleep(25)
                    }
                }
                if (password.isNotEmpty()) {
                    sendMacText(password)
                    if (pressEnter) {
                        Thread.sleep(25)
                        sendMacVirtualKey(K_VK_RETURN)
                    }
                }
            }
            isWindows -> typeWindows {
                if (username.isNotEmpty()) {
                    sendWinText(username)
                    if (password.isNotEmpty()) {
                        Thread.sleep(20)
                        sendWinVirtualKey(VK_TAB)
                        Thread.sleep(20)
                    }
                }
                if (password.isNotEmpty()) {
                    sendWinText(password)
                    if (pressEnter) {
                        Thread.sleep(20)
                        sendWinVirtualKey(VK_RETURN)
                    }
                }
            }
            else -> false
        }
    }

    fun autoTypeText(text: String): Boolean {
        if (text.isEmpty() || GraphicsEnvironment.isHeadless() || System.getProperty("noteelus.keystore") == "memory") return false
        return when {
            isMac -> typeMac { sendMacText(text) }
            isWindows -> typeWindows { sendWinText(text) }
            else -> false
        }
    }

    fun pasteIntoPreviousTarget(): Boolean {
        if (GraphicsEnvironment.isHeadless() || System.getProperty("noteelus.keystore") == "memory") return false
        return when {
            isMac -> typeMac { sendMacCommandCombo(K_VK_ANSI_V) }
            isWindows -> typeWindows { sendWinCtrlCombo(VK_V) }
            else -> false
        }
    }

    fun copySelectionFromPreviousTarget(): String? {
        if (GraphicsEnvironment.isHeadless() || System.getProperty("noteelus.keystore") == "memory") return null
        val toolkit = java.awt.Toolkit.getDefaultToolkit()
        val clipboard = toolkit.systemClipboard
        val previous = runCatching {
            if (clipboard.isDataFlavorAvailable(java.awt.datatransfer.DataFlavor.stringFlavor)) {
                clipboard.getData(java.awt.datatransfer.DataFlavor.stringFlavor) as? String
            } else null
        }.getOrNull()
        val sentinel = "__noteelus_sel_${System.nanoTime()}__"
        runCatching { clipboard.setContents(java.awt.datatransfer.StringSelection(sentinel), null) }
        val sent = when {
            isMac -> typeMac { sendMacCommandCombo(K_VK_ANSI_C) }
            isWindows -> typeWindows { sendWinCtrlCombo(VK_C) }
            else -> false
        }
        if (!sent) {
            if (previous != null) runCatching { clipboard.setContents(java.awt.datatransfer.StringSelection(previous), null) }
            return null
        }
        Thread.sleep(140)
        val captured = runCatching {
            if (clipboard.isDataFlavorAvailable(java.awt.datatransfer.DataFlavor.stringFlavor)) {
                (clipboard.getData(java.awt.datatransfer.DataFlavor.stringFlavor) as? String)?.takeIf { it != sentinel }
            } else null
        }.getOrNull()
        if (previous != null) {
            runCatching { clipboard.setContents(java.awt.datatransfer.StringSelection(previous), null) }
        }
        return captured
    }

    private inline fun typeMac(block: () -> Unit): Boolean {
        if (!isMacAccessibilityGranted()) return false
        return runCatching {
            val pid = previousMacPid
            if (pid > 0) {
                NativeLibrary.getInstance("/System/Library/Frameworks/AppKit.framework/AppKit")
                val app = Foundation.invoke("NSRunningApplication", "runningApplicationWithProcessIdentifier:", pid)
                if (!Foundation.isNil(app)) {
                    Foundation.invoke(app, "activateWithOptions:", 2L) // NSApplicationActivateIgnoringOtherApps
                }
                Thread.sleep(180)
            }
            block()
            true
        }.getOrDefault(false)
    }

    private fun sendMacText(text: String) {
        val cg = CoreGraphics.INSTANCE
        for (ch in text) {
            val arr = charArrayOf(ch)
            val down = cg.CGEventCreateKeyboardEvent(null, 0, true) ?: continue
            val up = cg.CGEventCreateKeyboardEvent(null, 0, false)
            try {
                cg.CGEventKeyboardSetUnicodeString(down, 1L, arr)
                cg.CGEventPost(K_CG_HID_EVENT_TAP, down)
                if (up != null) {
                    cg.CGEventKeyboardSetUnicodeString(up, 1L, arr)
                    cg.CGEventPost(K_CG_HID_EVENT_TAP, up)
                }
            } finally {
                cg.CFRelease(down)
                if (up != null) cg.CFRelease(up)
            }
            Thread.sleep(4)
        }
    }

    private fun sendMacVirtualKey(keyCode: Short) {
        val cg = CoreGraphics.INSTANCE
        val down = cg.CGEventCreateKeyboardEvent(null, keyCode, true) ?: return
        val up = cg.CGEventCreateKeyboardEvent(null, keyCode, false)
        try {
            cg.CGEventPost(K_CG_HID_EVENT_TAP, down)
            if (up != null) cg.CGEventPost(K_CG_HID_EVENT_TAP, up)
        } finally {
            cg.CFRelease(down)
            if (up != null) cg.CFRelease(up)
        }
    }

    private fun sendMacCommandCombo(keyCode: Short) {
        val cg = CoreGraphics.INSTANCE
        val down = cg.CGEventCreateKeyboardEvent(null, keyCode, true) ?: return
        val up = cg.CGEventCreateKeyboardEvent(null, keyCode, false)
        try {
            cg.CGEventSetFlags(down, K_CG_EVENT_FLAG_MASK_COMMAND)
            cg.CGEventPost(K_CG_HID_EVENT_TAP, down)
            if (up != null) {
                cg.CGEventSetFlags(up, K_CG_EVENT_FLAG_MASK_COMMAND)
                cg.CGEventPost(K_CG_HID_EVENT_TAP, up)
            }
        } finally {
            cg.CFRelease(down)
            if (up != null) cg.CFRelease(up)
        }
    }

    private inline fun typeWindows(block: () -> Unit): Boolean = runCatching {
        val hwnd = previousWinHwnd
        if (hwnd != null) {
            User32.INSTANCE.SetForegroundWindow(hwnd)
            Thread.sleep(150)
        }
        block()
        true
    }.getOrDefault(false)

    private fun sendWinText(text: String) {
        val user32 = User32.INSTANCE
        for (ch in text) {
            val inputs = WinUser.INPUT().toArray(2) as Array<WinUser.INPUT>
            inputs[0].type = WinDef.DWORD(WinUser.INPUT.INPUT_KEYBOARD.toLong())
            inputs[0].input.setType("ki")
            inputs[0].input.ki.wVk = WinDef.WORD(0)
            inputs[0].input.ki.wScan = WinDef.WORD(ch.code.toLong())
            inputs[0].input.ki.dwFlags = WinDef.DWORD(KEYEVENTF_UNICODE.toLong())
            inputs[0].input.ki.dwExtraInfo = BaseTSD.ULONG_PTR(0)

            inputs[1].type = WinDef.DWORD(WinUser.INPUT.INPUT_KEYBOARD.toLong())
            inputs[1].input.setType("ki")
            inputs[1].input.ki.wVk = WinDef.WORD(0)
            inputs[1].input.ki.wScan = WinDef.WORD(ch.code.toLong())
            inputs[1].input.ki.dwFlags = WinDef.DWORD((KEYEVENTF_UNICODE or WinUser.KEYBDINPUT.KEYEVENTF_KEYUP).toLong())
            inputs[1].input.ki.dwExtraInfo = BaseTSD.ULONG_PTR(0)

            user32.SendInput(WinDef.DWORD(2), inputs, inputs[0].size())
            Thread.sleep(3)
        }
    }

    private fun sendWinVirtualKey(vk: Int) {
        val user32 = User32.INSTANCE
        val inputs = WinUser.INPUT().toArray(2) as Array<WinUser.INPUT>
        inputs[0].type = WinDef.DWORD(WinUser.INPUT.INPUT_KEYBOARD.toLong())
        inputs[0].input.setType("ki")
        inputs[0].input.ki.wVk = WinDef.WORD(vk.toLong())
        inputs[0].input.ki.dwFlags = WinDef.DWORD(0)

        inputs[1].type = WinDef.DWORD(WinUser.INPUT.INPUT_KEYBOARD.toLong())
        inputs[1].input.setType("ki")
        inputs[1].input.ki.wVk = WinDef.WORD(vk.toLong())
        inputs[1].input.ki.dwFlags = WinDef.DWORD(WinUser.KEYBDINPUT.KEYEVENTF_KEYUP.toLong())

        user32.SendInput(WinDef.DWORD(2), inputs, inputs[0].size())
    }

    private fun sendWinCtrlCombo(vk: Int) {
        val user32 = User32.INSTANCE
        val inputs = WinUser.INPUT().toArray(4) as Array<WinUser.INPUT>
        val keyUp = WinUser.KEYBDINPUT.KEYEVENTF_KEYUP.toLong()
        fun fill(idx: Int, code: Int, flags: Long) {
            inputs[idx].type = WinDef.DWORD(WinUser.INPUT.INPUT_KEYBOARD.toLong())
            inputs[idx].input.setType("ki")
            inputs[idx].input.ki.wVk = WinDef.WORD(code.toLong())
            inputs[idx].input.ki.dwFlags = WinDef.DWORD(flags)
        }
        fill(0, VK_CONTROL, 0)
        fill(1, vk, 0)
        fill(2, vk, keyUp)
        fill(3, VK_CONTROL, keyUp)
        user32.SendInput(WinDef.DWORD(4), inputs, inputs[0].size())
    }

    private interface ApplicationServices : Library {
        fun AXIsProcessTrusted(): Boolean
        fun AXIsProcessTrustedWithOptions(options: Pointer?): Boolean

        companion object {
            val INSTANCE: ApplicationServices by lazy {
                Native.load("/System/Library/Frameworks/ApplicationServices.framework/ApplicationServices", ApplicationServices::class.java)
            }
        }
    }

    private interface CoreGraphics : Library {
        fun CGEventCreateKeyboardEvent(source: Pointer?, virtualKey: Short, keyDown: Boolean): Pointer?
        fun CGEventSetFlags(event: Pointer, flags: Long)
        fun CGEventKeyboardSetUnicodeString(event: Pointer, stringLength: Long, unicodeString: CharArray)
        fun CGEventPost(tap: Int, event: Pointer)
        fun CFRelease(cf: Pointer)

        companion object {
            val INSTANCE: CoreGraphics by lazy {
                Native.load("/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics", CoreGraphics::class.java)
            }
        }
    }

    private const val K_CG_HID_EVENT_TAP = 0
    private const val K_CG_EVENT_FLAG_MASK_COMMAND = 0x00100000L
    private const val K_VK_TAB: Short = 0x30
    private const val K_VK_RETURN: Short = 0x24
    private const val K_VK_ANSI_C: Short = 0x08
    private const val K_VK_ANSI_V: Short = 0x09
    private const val KEYEVENTF_UNICODE = 0x0004
    private const val VK_TAB = 0x09
    private const val VK_RETURN = 0x0D
    private const val VK_CONTROL = 0x11
    private const val VK_C = 0x43
    private const val VK_V = 0x56
}
