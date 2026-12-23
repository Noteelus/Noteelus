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
import com.sun.jna.ptr.IntByReference
import java.awt.Component
import java.awt.Container
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.KeyboardFocusManager
import java.awt.Toolkit
import java.awt.Window
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.lang.ref.WeakReference
import java.util.concurrent.TimeUnit
import javax.swing.SwingUtilities

enum class AutoTypePasteResult {
    Pasted,
    NeedsMacAccessibility,
    Failed,
}

/**
 * Captures the previously focused OS window/app before Quick-Fill or Clipboard Popover opens,
 * restores focus (including back to Noteelus's own window when the cursor was inside Noteelus),
 * and types Unicode text / Tab / Enter or pastes directly via CGEvent (macOS), SendInput (Windows),
 * or synthetic AWT / xdotool (Linux).
 */
object DesktopAutoType {
    private val os = System.getProperty("os.name").orEmpty().lowercase()
    private val isMac = "mac" in os
    private val isWindows = "win" in os
    private val isLinux = !isMac && !isWindows

    private val overlayWindowTitles = setOf(
        "Noteelus Tray",
        "Noteelus Sélection",
        "Aperçu capture",
        "Noteelus Toast",
        "Enregistrement Noteelus",
        "Noteelus Compte à rebours",
        "Capture texte Noteelus",
        "Noteelus Presse-papiers",
        "Éditer la vidéo",
        "Annoter la capture",
        "Aperçu presse-papiers",
        "Aperçu presse-papiers étendu",
        "Noteelus Webclip",
        "Noteelus Scroll Capture",
        "Noteelus Scroll Border",
        "Noteelus Agenda Reminder",
        "Noteelus MCP Activity",
        "Noteelus Capture",
        "Noteelus Quick-Fill",
    )
    private val ignoredWindowsShellClasses = setOf(
        "Shell_TrayWnd",
        "Shell_SecondaryTrayWnd",
        "NotifyIconOverflowWindow",
        "TaskListThumbnailWnd",
        "Progman",
        "WorkerW",
        "Windows.UI.Core.CoreWindow",
    )

    internal fun isOverlayWindowTitle(title: String?): Boolean {
        if (title.isNullOrEmpty()) return false
        return title in overlayWindowTitles || title.startsWith("Noteelus Sélection")
    }

    @Volatile private var previousMacPid: Int = -1
    @Volatile private var previousWinHwnd: WinDef.HWND? = null
    @Volatile private var previousLinuxWindowId: String? = null
    @Volatile private var previousTargetIsSelf: Boolean = false
    @Volatile private var previousSelfWindow: WeakReference<Window>? = null

    private fun hasCapturedTarget(): Boolean =
        previousTargetIsSelf || previousMacPid > 0 || previousWinHwnd != null || !previousLinuxWindowId.isNullOrBlank()

    private fun hasFocusedOverlayWindow(): Boolean {
        val kfm = KeyboardFocusManager.getCurrentKeyboardFocusManager()
        val active = kfm.activeWindow ?: kfm.focusedWindow
        if (active != null && active.isShowing && active.isClipboardOverlayWindow()) return true
        return Window.getWindows().any { it.isShowing && it.isFocused && it.isClipboardOverlayWindow() }
    }

    fun capturePreviousTarget() {
        if (GraphicsEnvironment.isHeadless() || System.getProperty("noteelus.keystore") == "memory") return
        // If one of our own capture/tray overlays currently holds focus (e.g. opening Palette or
        // Quick Note while the Tray Popover is open), keep the original external/main target.
        if (hasFocusedOverlayWindow() && hasCapturedTarget()) return
        val selfPid = ProcessHandle.current().pid().toInt()
        val activeSelfWin = findActiveNoteelusWindow()
        when {
            isMac -> runCatching {
                NativeLibrary.getInstance("/System/Library/Frameworks/AppKit.framework/AppKit")
                val ws = Foundation.invoke("NSWorkspace", "sharedWorkspace")
                val front = Foundation.invoke(ws, "frontmostApplication")
                if (!Foundation.isNil(front)) {
                    val pid = Foundation.invoke(front, "processIdentifier").toInt()
                    if (pid == selfPid) {
                        previousTargetIsSelf = true
                        previousMacPid = selfPid
                        previousSelfWindow = (activeSelfWin ?: findFallbackNoteelusFrame())?.let(::WeakReference)
                    } else if (pid > 0) {
                        previousTargetIsSelf = false
                        previousMacPid = pid
                        previousSelfWindow = null
                    }
                }
            }
            isWindows -> runCatching {
                val hwnd = resolveWindowsTargetHwnd()
                if (hwnd != null) {
                    val pidRef = IntByReference()
                    User32.INSTANCE.GetWindowThreadProcessId(hwnd, pidRef)
                    if (pidRef.value == selfPid) {
                        previousTargetIsSelf = true
                        previousWinHwnd = hwnd
                        previousSelfWindow = (activeSelfWin ?: findFallbackNoteelusFrame())?.let(::WeakReference)
                    } else {
                        previousTargetIsSelf = false
                        previousWinHwnd = hwnd
                        previousSelfWindow = null
                    }
                }
            }
            isLinux -> {
                if (activeSelfWin != null) {
                    previousTargetIsSelf = true
                    previousLinuxWindowId = null
                    previousSelfWindow = WeakReference(activeSelfWin)
                } else {
                    previousTargetIsSelf = false
                    previousSelfWindow = null
                    previousLinuxWindowId = captureLinuxActiveWindowId()
                }
            }
        }
    }

    private fun Window.isClipboardOverlayWindow(): Boolean {
        val title = when (this) {
            is Frame -> this.title
            is java.awt.Dialog -> this.title
            else -> null
        }
        return isOverlayWindowTitle(title)
    }

    private fun findActiveNoteelusWindow(): Window? {
        val kfm = KeyboardFocusManager.getCurrentKeyboardFocusManager()
        val active = kfm.activeWindow ?: kfm.focusedWindow
        if (active != null && active.isShowing && !active.isClipboardOverlayWindow()) return active
        return Window.getWindows().firstOrNull { it.isShowing && it.isFocused && !it.isClipboardOverlayWindow() }
    }

    private fun findFallbackNoteelusFrame(): Window? =
        Window.getWindows().firstOrNull { it is Frame && it.isShowing && !it.isClipboardOverlayWindow() }

    private fun resolveWindowsTargetHwnd(): WinDef.HWND? {
        val fg = User32.INSTANCE.GetForegroundWindow()
        if (fg != null && !isIgnoredWindowsShellWindow(fg, strictScan = false)) return fg
        var found: WinDef.HWND? = null
        User32.INSTANCE.EnumWindows(
            WinUser.WNDENUMPROC { hwnd, _ ->
                if (hwnd != null && User32.INSTANCE.IsWindowVisible(hwnd) && !isIgnoredWindowsShellWindow(hwnd, strictScan = true)) {
                    found = hwnd
                    false
                } else {
                    true
                }
            },
            null,
        )
        return found ?: fg
    }

    private fun isIgnoredWindowsShellWindow(hwnd: WinDef.HWND, strictScan: Boolean): Boolean {
        val clsBuf = CharArray(128)
        val clsLen = User32.INSTANCE.GetClassName(hwnd, clsBuf, clsBuf.size)
        if (clsLen > 0) {
            val cls = String(clsBuf, 0, clsLen)
            if (cls in ignoredWindowsShellClasses) return true
        }
        val titleBuf = CharArray(128)
        val titleLen = User32.INSTANCE.GetWindowText(hwnd, titleBuf, titleBuf.size)
        if (titleLen > 0) {
            val title = String(titleBuf, 0, titleLen)
            if (isOverlayWindowTitle(title)) return true
        }
        if (strictScan) {
            val exStyle = runCatching { User32.INSTANCE.GetWindowLong(hwnd, WinUser.GWL_EXSTYLE) }.getOrDefault(0)
            if ((exStyle and (WS_EX_TOOLWINDOW or WS_EX_NOACTIVATE)) != 0) return true
            if (isWindowsCloaked(hwnd)) return true
            val rect = WinDef.RECT()
            if (runCatching { User32.INSTANCE.GetWindowRect(hwnd, rect) }.getOrDefault(false)) {
                if (rect.right <= rect.left || rect.bottom <= rect.top) return true
            }
        }
        return false
    }

    private fun isWindowsCloaked(hwnd: WinDef.HWND): Boolean {
        val cloaked = IntByReference(0)
        val hr = runCatching { Dwmapi.INSTANCE.DwmGetWindowAttribute(hwnd, DWMWA_CLOAKED, cloaked, 4) }.getOrDefault(-1)
        return hr == 0 && cloaked.value != 0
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
            isLinux -> typeLinux {
                var ok = true
                if (username.isNotEmpty()) {
                    ok = sendLinuxText(username) && ok
                    if (password.isNotEmpty()) {
                        Thread.sleep(25)
                        ok = sendLinuxKey("Tab") && ok
                        Thread.sleep(25)
                    }
                }
                if (password.isNotEmpty()) {
                    ok = sendLinuxText(password) && ok
                    if (pressEnter) {
                        Thread.sleep(25)
                        ok = sendLinuxKey("Return") && ok
                    }
                }
                ok
            }
            else -> false
        }
    }

    fun autoTypeText(text: String): Boolean {
        if (text.isEmpty() || GraphicsEnvironment.isHeadless() || System.getProperty("noteelus.keystore") == "memory") return false
        return when {
            isMac -> typeMac { sendMacText(text) }
            isWindows -> typeWindows { sendWinText(text) }
            isLinux -> typeLinux { sendLinuxText(text) }
            else -> false
        }
    }

    fun pasteIntoPreviousTarget(): Boolean =
        pasteIntoPreviousTargetDetailed() == AutoTypePasteResult.Pasted

    fun pasteIntoPreviousTargetDetailed(): AutoTypePasteResult {
        if (GraphicsEnvironment.isHeadless() || System.getProperty("noteelus.keystore") == "memory") {
            return AutoTypePasteResult.Failed
        }
        // Let the closing tray popover / palette release focus cleanly before pasting
        Thread.sleep(90)
        if (previousTargetIsSelf) {
            return pasteIntoSelfWindow()
        }
        return when {
            isMac -> {
                if (!isMacAccessibilityGranted()) AutoTypePasteResult.NeedsMacAccessibility
                else if (typeMac { sendMacCommandCombo(K_VK_ANSI_V) }) AutoTypePasteResult.Pasted
                else AutoTypePasteResult.Failed
            }
            isWindows -> {
                if (typeWindows { sendWinCtrlCombo(VK_V) }) AutoTypePasteResult.Pasted
                else AutoTypePasteResult.Failed
            }
            isLinux -> {
                if (typeLinux { pasteLinuxExternal() }) AutoTypePasteResult.Pasted
                else AutoTypePasteResult.Failed
            }
            else -> AutoTypePasteResult.Failed
        }
    }

    private fun pasteIntoSelfWindow(): AutoTypePasteResult {
        val targetWin = previousSelfWindow?.get()?.takeIf { it.isShowing } ?: findFallbackNoteelusFrame()
        if (targetWin != null) {
            runCatching {
                SwingUtilities.invokeAndWait {
                    targetWin.toFront()
                    targetWin.requestFocus()
                    findKeyListeningDescendant(targetWin)?.requestFocusInWindow()
                }
            }
            waitForSelfWindowFocus(targetWin, timeoutMs = 260L)
        }
        return when {
            isMac -> {
                if (isMacAccessibilityGranted() && typeMac { sendMacCommandCombo(K_VK_ANSI_V) }) {
                    AutoTypePasteResult.Pasted
                } else if (dispatchSyntheticAwtPaste(targetWin, isMacMeta = true)) {
                    AutoTypePasteResult.Pasted
                } else {
                    AutoTypePasteResult.NeedsMacAccessibility
                }
            }
            isWindows -> {
                if (typeWindows { sendWinCtrlCombo(VK_V) }) AutoTypePasteResult.Pasted
                else if (dispatchSyntheticAwtPaste(targetWin, isMacMeta = false)) AutoTypePasteResult.Pasted
                else AutoTypePasteResult.Failed
            }
            else -> {
                if (dispatchSyntheticAwtPaste(targetWin, isMacMeta = false)) AutoTypePasteResult.Pasted
                else AutoTypePasteResult.Failed
            }
        }
    }

    private fun waitForSelfWindowFocus(targetWin: Window, timeoutMs: Long) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            var ready = false
            runCatching {
                SwingUtilities.invokeAndWait {
                    val owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner
                    val ownerWin = owner?.let { SwingUtilities.getWindowAncestor(it) ?: (it as? Window) }
                    ready = targetWin.isFocused && owner != null && ownerWin === targetWin &&
                        !ownerWin.isClipboardOverlayWindow()
                }
            }
            if (ready) return
            Thread.sleep(20)
        }
    }

    internal fun resolveAwtPasteTarget(
        window: Window?,
        focusOwner: Component? = KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner,
    ): Component? {
        if (focusOwner != null && focusOwner !is Window) {
            val ownerWin = SwingUtilities.getWindowAncestor(focusOwner)
            val overlay = ownerWin?.isClipboardOverlayWindow() == true
            val matchesWindow = window == null || ownerWin === window
            if (!overlay && matchesWindow && focusOwner.keyListeners.isNotEmpty()) {
                return focusOwner
            }
        }
        if (window != null && !window.isClipboardOverlayWindow()) {
            findKeyListeningDescendant(window)?.let { return it }
            if (window.keyListeners.isNotEmpty()) return window
        }
        if (focusOwner != null && focusOwner !is Window) {
            val ownerWin = SwingUtilities.getWindowAncestor(focusOwner)
            if (ownerWin?.isClipboardOverlayWindow() != true && (window == null || ownerWin === window) && focusOwner.isFocusable) {
                return focusOwner
            }
        }
        return null
    }

    private fun findKeyListeningDescendant(container: Container): Component? {
        for (child in container.components) {
            if (!child.isVisible) continue
            if (child !is Window && child.isFocusable && child.keyListeners.isNotEmpty()) {
                return child
            }
            if (child is Container) {
                findKeyListeningDescendant(child)?.let { return it }
            }
        }
        return null
    }

    private fun dispatchSyntheticAwtPaste(window: Window?, isMacMeta: Boolean): Boolean {
        var dispatched = false
        runCatching {
            SwingUtilities.invokeAndWait {
                val target = resolveAwtPasteTarget(window) ?: return@invokeAndWait
                if (!target.isFocusOwner) {
                    target.requestFocusInWindow()
                }
                val mods = if (isMacMeta) InputEvent.META_DOWN_MASK else InputEvent.CTRL_DOWN_MASK
                val keyChar = if (isMacMeta) 'v' else '\u0016'
                val now = System.currentTimeMillis()
                val queue = Toolkit.getDefaultToolkit().systemEventQueue
                queue.postEvent(KeyEvent(target, KeyEvent.KEY_PRESSED, now, mods, KeyEvent.VK_V, keyChar, KeyEvent.KEY_LOCATION_STANDARD))
                queue.postEvent(KeyEvent(target, KeyEvent.KEY_RELEASED, now + 10L, mods, KeyEvent.VK_V, keyChar, KeyEvent.KEY_LOCATION_STANDARD))
                dispatched = true
            }
        }
        return dispatched
    }

    private fun isWaylandSession(): Boolean =
        !System.getenv("WAYLAND_DISPLAY").isNullOrBlank()

    private fun captureLinuxActiveWindowId(): String? {
        if (!com.melanoxy.noteelus.data.services.isOnThePath("xdotool")) return null
        return runCatching {
            val proc = ProcessBuilder("xdotool", "getactivewindow")
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
            val out = proc.inputStream.bufferedReader(Charsets.UTF_8).readText().trim()
            if (proc.waitFor(2, TimeUnit.SECONDS) && proc.exitValue() == 0 && out.all { it.isDigit() } && out.isNotEmpty()) {
                out
            } else null
        }.getOrNull()
    }

    private inline fun typeLinux(block: () -> Boolean): Boolean {
        val winId = previousLinuxWindowId
        if (!winId.isNullOrBlank() && com.melanoxy.noteelus.data.services.isOnThePath("xdotool")) {
            runCatching {
                ProcessBuilder("xdotool", "windowactivate", "--sync", winId)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start()
                    .waitFor(3, TimeUnit.SECONDS)
            }
            Thread.sleep(100)
        }
        return runCatching(block).getOrDefault(false)
    }

    private fun sendLinuxText(text: String): Boolean {
        if (text.isEmpty()) return true
        if (isWaylandSession() && com.melanoxy.noteelus.data.services.isOnThePath("wtype")) {
            val proc = ProcessBuilder("wtype", "-")
                .redirectErrorStream(true)
                .start()
            runCatching {
                proc.outputStream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            }
            if (proc.waitFor(5, TimeUnit.SECONDS) && proc.exitValue() == 0) return true
        }
        if (com.melanoxy.noteelus.data.services.isOnThePath("xdotool")) {
            val proc = ProcessBuilder("xdotool", "type", "--clearmodifiers", "--delay", "4", "--file", "-")
                .redirectErrorStream(true)
                .start()
            runCatching {
                proc.outputStream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            }
            return proc.waitFor(8, TimeUnit.SECONDS) && proc.exitValue() == 0
        }
        return false
    }

    private fun sendLinuxKey(keyName: String): Boolean {
        if (isWaylandSession() && com.melanoxy.noteelus.data.services.isOnThePath("wtype")) {
            val proc = ProcessBuilder("wtype", "-k", keyName)
                .redirectErrorStream(true)
                .start()
            if (proc.waitFor(3, TimeUnit.SECONDS) && proc.exitValue() == 0) return true
        }
        if (com.melanoxy.noteelus.data.services.isOnThePath("xdotool")) {
            val proc = ProcessBuilder("xdotool", "key", "--clearmodifiers", keyName)
                .redirectErrorStream(true)
                .start()
            return proc.waitFor(3, TimeUnit.SECONDS) && proc.exitValue() == 0
        }
        return false
    }

    private fun pasteLinuxExternal(): Boolean = runCatching {
        if (isWaylandSession() && com.melanoxy.noteelus.data.services.isOnThePath("wtype")) {
            val proc = ProcessBuilder("wtype", "-M", "ctrl", "-k", "v", "-m", "ctrl")
                .redirectErrorStream(true)
                .start()
            if (proc.waitFor(3, TimeUnit.SECONDS) && proc.exitValue() == 0) return true
        }
        val proc = ProcessBuilder("xdotool", "key", "--clearmodifiers", "ctrl+v")
            .redirectErrorStream(true)
            .start()
        proc.waitFor(3, TimeUnit.SECONDS) && proc.exitValue() == 0
    }.getOrDefault(false)

    private fun copyLinuxExternal(): Boolean = runCatching {
        if (isWaylandSession() && com.melanoxy.noteelus.data.services.isOnThePath("wtype")) {
            val proc = ProcessBuilder("wtype", "-M", "ctrl", "-k", "c", "-m", "ctrl")
                .redirectErrorStream(true)
                .start()
            if (proc.waitFor(3, TimeUnit.SECONDS) && proc.exitValue() == 0) return true
        }
        val proc = ProcessBuilder("xdotool", "key", "--clearmodifiers", "ctrl+c")
            .redirectErrorStream(true)
            .start()
        proc.waitFor(3, TimeUnit.SECONDS) && proc.exitValue() == 0
    }.getOrDefault(false)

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
            isLinux -> typeLinux { copyLinuxExternal() }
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
        val keyUp = WinUser.KEYBDINPUT.KEYEVENTF_KEYUP.toLong()
        // Release physically held Shift/Alt (e.g. after Shift+Enter in clipboard palette) so Ctrl+V
        // is not delivered as Ctrl+Shift+V or Ctrl+Alt+V.
        val heldModifiers = listOf(VK_SHIFT, VK_LSHIFT, VK_RSHIFT, VK_MENU, VK_LMENU, VK_RMENU).filter { mod ->
            (user32.GetAsyncKeyState(mod).toInt() and 0x8000) != 0
        }
        val total = heldModifiers.size + 4
        val inputs = WinUser.INPUT().toArray(total) as Array<WinUser.INPUT>
        fun fill(idx: Int, code: Int, flags: Long) {
            inputs[idx].type = WinDef.DWORD(WinUser.INPUT.INPUT_KEYBOARD.toLong())
            inputs[idx].input.setType("ki")
            inputs[idx].input.ki.wVk = WinDef.WORD(code.toLong())
            inputs[idx].input.ki.dwFlags = WinDef.DWORD(flags)
        }
        var idx = 0
        for (mod in heldModifiers) {
            fill(idx++, mod, keyUp)
        }
        fill(idx++, VK_CONTROL, 0)
        fill(idx++, vk, 0)
        fill(idx++, vk, keyUp)
        fill(idx, VK_CONTROL, keyUp)
        user32.SendInput(WinDef.DWORD(total.toLong()), inputs, inputs[0].size())
    }

    private interface Dwmapi : Library {
        fun DwmGetWindowAttribute(
            hwnd: WinDef.HWND,
            dwAttribute: Int,
            pvAttribute: IntByReference,
            cbAttribute: Int,
        ): Int

        companion object {
            val INSTANCE: Dwmapi by lazy {
                Native.load("dwmapi", Dwmapi::class.java)
            }
        }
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
    private const val VK_SHIFT = 0x10
    private const val VK_CONTROL = 0x11
    private const val VK_MENU = 0x12
    private const val VK_LSHIFT = 0xA0
    private const val VK_RSHIFT = 0xA1
    private const val VK_LMENU = 0xA4
    private const val VK_RMENU = 0xA5
    private const val VK_C = 0x43
    private const val VK_V = 0x56
    private const val WS_EX_TOOLWINDOW = 0x00000080
    private const val WS_EX_NOACTIVATE = 0x08000000
    private const val DWMWA_CLOAKED = 14
}
