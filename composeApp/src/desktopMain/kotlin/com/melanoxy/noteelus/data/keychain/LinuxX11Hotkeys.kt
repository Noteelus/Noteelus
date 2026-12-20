package com.melanoxy.noteelus.data.keychain

import com.melanoxy.noteelus.data.capture.CaptureShortcutAction
import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLong
import com.sun.jna.Pointer
import java.awt.event.KeyEvent
import java.util.concurrent.atomic.AtomicBoolean

internal data class LinuxX11HotkeySpec(
    val keyCode: Int,
    val x11ModMask: Int,
    val onTrigger: () -> Unit,
)

/**
 * Lightweight X11 global hotkey listener using JNA `libX11.so.6`.
 * - Installs a no-op X error handler around grabs so conflicting global shortcuts never abort the JVM.
 * - Grabs all 4 CapsLock/NumLock modifier combinations (`0`, `LockMask`, `Mod2Mask`, `LockMask|Mod2Mask`).
 * - Polls `XPending` on a daemon thread so [stop] exits immediately without blocking in `XNextEvent`.
 * - Returns `null` gracefully on pure Wayland or when `libX11.so.6` is unavailable.
 */
internal object LinuxX11Hotkeys {
    private const val MOD_SHIFT = 1 shl 0
    private const val MOD_LOCK = 1 shl 1 // CapsLock
    private const val MOD_CONTROL = 1 shl 2
    private const val MOD_ALT = 1 shl 3 // Mod1Mask
    private const val MOD_NUM = 1 shl 4 // Mod2Mask
    private const val MOD_IGNORED_MASK = MOD_LOCK or MOD_NUM
    private const val GRAB_MODE_ASYNC = 1
    private const val KEY_PRESS = 2
    private const val KEY_PRESS_MASK = 1L shl 0
    private const val XEVENT_BUFFER_BYTES = 192L // >= sizeof(XEvent) on x86_64/arm64 (192 bytes)
    private const val POLL_INTERVAL_MS = 25L

    private val lockVariants = intArrayOf(0, MOD_LOCK, MOD_NUM, MOD_LOCK or MOD_NUM)

    // Strong reference so GC never collects the global Xlib error handler callback.
    @Volatile
    private var installedErrorHandler: XErrorHandler? = null

    fun isAvailable(): Boolean {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        if ("linux" !in os) return false
        return !System.getenv("DISPLAY").isNullOrBlank()
    }

    fun toX11Modifiers(captureMask: Int): Int {
        var m = 0
        if ((captureMask and (CaptureShortcutAction.MOD_PRIMARY or CaptureShortcutAction.MOD_CTRL)) != 0) m = m or MOD_CONTROL
        if ((captureMask and CaptureShortcutAction.MOD_ALT) != 0) m = m or MOD_ALT
        if ((captureMask and CaptureShortcutAction.MOD_SHIFT) != 0) m = m or MOD_SHIFT
        return m
    }

    fun controlShiftMask(): Int = MOD_CONTROL or MOD_SHIFT

    fun jvmKeyCodeToX11KeySym(code: Int): Long? = when (code) {
        in KeyEvent.VK_A..KeyEvent.VK_Z -> (0x0061 + (code - KeyEvent.VK_A)).toLong()
        in KeyEvent.VK_0..KeyEvent.VK_9 -> (0x0030 + (code - KeyEvent.VK_0)).toLong()
        in KeyEvent.VK_F1..KeyEvent.VK_F12 -> (0xFFBE + (code - KeyEvent.VK_F1)).toLong()
        KeyEvent.VK_SPACE -> 0x0020L
        KeyEvent.VK_ESCAPE -> 0xFF1BL
        else -> null
    }

    fun start(
        specs: List<LinuxX11HotkeySpec>,
        threadName: String,
    ): (() -> Unit)? {
        if (specs.isEmpty() || !isAvailable()) return null
        val x11 = runCatching { X11Lib.INSTANCE }.getOrNull() ?: return null
        val active = AtomicBoolean(true)

        val thread = Thread({
            var display: Pointer? = null
            val grabbed = mutableListOf<Triple<Int, Int, () -> Unit>>()
            try {
                // Keep JVM safe from BadAccess when another client already holds a shortcut.
                val safeHandler = XErrorHandler { _, _ -> 0 }
                installedErrorHandler = safeHandler
                runCatching { x11.XSetErrorHandler(safeHandler) }

                display = x11.XOpenDisplay(null) ?: return@Thread
                val root = x11.XDefaultRootWindow(display)
                x11.XSelectInput(display, root, NativeLong(KEY_PRESS_MASK))

                for (spec in specs) {
                    val keySym = jvmKeyCodeToX11KeySym(spec.keyCode) ?: continue
                    val keyCode = x11.XKeysymToKeycode(display, NativeLong(keySym)).toInt() and 0xFF
                    if (keyCode == 0) continue
                    for (variant in lockVariants) {
                        x11.XGrabKey(
                            display,
                            keyCode,
                            spec.x11ModMask or variant,
                            root,
                            0,
                            GRAB_MODE_ASYNC,
                            GRAB_MODE_ASYNC,
                        )
                    }
                    grabbed += Triple(keyCode, spec.x11ModMask, spec.onTrigger)
                }
                if (grabbed.isEmpty()) return@Thread
                x11.XSync(display, 0)

                val eventBuf = Memory(XEVENT_BUFFER_BYTES)
                while (active.get()) {
                    while (active.get() && x11.XPending(display) > 0) {
                        eventBuf.clear()
                        x11.XNextEvent(display, eventBuf)
                        val type = eventBuf.getInt(0)
                        if (type == KEY_PRESS) {
                            // XKeyEvent layout on 64-bit Linux: type(0), serial(8), send_event(16), display(24),
                            // window(32), root(40), subwindow(48), time(56), x(64), y(68), x_root(72), y_root(76),
                            // state(80), keycode(84).
                            val stateOffset = if (Native.POINTER_SIZE == 8) 80L else 48L
                            val keycodeOffset = stateOffset + 4L
                            val state = eventBuf.getInt(stateOffset) and MOD_IGNORED_MASK.inv()
                            val code = eventBuf.getInt(keycodeOffset) and 0xFF
                            grabbed.firstOrNull { (kc, mod, _) -> kc == code && mod == state }?.let { (_, _, cb) ->
                                runCatching { cb() }
                            }
                        }
                    }
                    if (active.get()) {
                        try {
                            Thread.sleep(POLL_INTERVAL_MS)
                        } catch (_: InterruptedException) {
                            break
                        }
                    }
                }
            } catch (_: Throwable) {
                // Gracefully degrade if X11 display closes or libX11 behaves unexpectedly.
            } finally {
                val d = display
                if (d != null) {
                    runCatching {
                        val root = x11.XDefaultRootWindow(d)
                        for ((kc, mod, _) in grabbed) {
                            for (variant in lockVariants) {
                                x11.XUngrabKey(d, kc, mod or variant, root)
                            }
                        }
                        x11.XSync(d, 0)
                        x11.XCloseDisplay(d)
                    }
                }
            }
        }, threadName).apply {
            isDaemon = true
            start()
        }

        return {
            active.set(false)
            thread.interrupt()
        }
    }

    private fun interface XErrorHandler : Callback {
        fun invoke(display: Pointer?, event: Pointer?): Int
    }

    private interface X11Lib : Library {
        fun XOpenDisplay(displayName: String?): Pointer?
        fun XCloseDisplay(display: Pointer): Int
        fun XDefaultRootWindow(display: Pointer): NativeLong
        fun XKeysymToKeycode(display: Pointer, keysym: NativeLong): Byte
        fun XGrabKey(
            display: Pointer,
            keycode: Int,
            modifiers: Int,
            grabWindow: NativeLong,
            ownerEvents: Int,
            pointerMode: Int,
            keyboardMode: Int,
        ): Int
        fun XUngrabKey(
            display: Pointer,
            keycode: Int,
            modifiers: Int,
            grabWindow: NativeLong,
        ): Int
        fun XSelectInput(display: Pointer, window: NativeLong, eventMask: NativeLong): Int
        fun XPending(display: Pointer): Int
        fun XNextEvent(display: Pointer, eventReturn: Pointer): Int
        fun XSync(display: Pointer, discard: Int): Int
        fun XSetErrorHandler(handler: XErrorHandler?): Pointer?

        companion object {
            val INSTANCE: X11Lib by lazy {
                Native.load("X11", X11Lib::class.java)
            }
        }
    }
}
