package com.melanoxy.noteelus.data.keychain

import com.melanoxy.noteelus.core.platform.LinuxX11HotkeySpec
import com.melanoxy.noteelus.core.platform.LinuxX11Hotkeys
import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import java.awt.GraphicsEnvironment
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Registers a system-wide Quick-Fill shortcut (`Cmd+Shift+L` on macOS, `Ctrl+Shift+L` on Windows)
 * without requiring macOS Accessibility permissions for the hotkey itself.
 * Automatically disabled in headless/test/self-test/demo/perf-run environments.
 */
class DesktopGlobalHotkey(
    private val onTrigger: () -> Unit,
) {
    private val started = AtomicBoolean(false)
    private var stopAction: (() -> Unit)? = null

    fun start() {
        if (!started.compareAndSet(false, true)) return
        if (GraphicsEnvironment.isHeadless() || System.getProperty("noteelus.keystore") == "memory") return
        val os = System.getProperty("os.name").orEmpty().lowercase()
        when {
            "mac" in os -> startMac()
            "win" in os -> startWindows()
            "linux" in os -> stopAction = LinuxX11Hotkeys.start(
                specs = listOf(
                    LinuxX11HotkeySpec(
                        keyCode = java.awt.event.KeyEvent.VK_L,
                        x11ModMask = LinuxX11Hotkeys.controlShiftMask(),
                        onTrigger = onTrigger,
                    ),
                ),
                threadName = "Noteelus-GlobalHotkey-X11",
            )
        }
    }

    fun stop() {
        if (!started.compareAndSet(true, false)) return
        runCatching { stopAction?.invoke() }
        stopAction = null
    }

    private fun startMac() {
        runCatching {
            val carbon = CarbonLibrary.INSTANCE
            val spec = EventTypeSpec().apply {
                eventClass = K_EVENT_CLASS_KEYBOARD
                eventKind = K_EVENT_HOTKEY_PRESSED
            }
            val handlerProc = EventHandlerProc { _, event, _ ->
                var handled = false
                runCatching {
                    if (event != null) {
                        val hotKeyId = EventHotKeyID()
                        val err = carbon.GetEventParameter(
                            event,
                            K_EVENT_PARAM_DIRECT_OBJECT,
                            TYPE_EVENT_HOTKEY_ID,
                            null,
                            hotKeyId.size().toLong(),
                            null,
                            hotKeyId.pointer,
                        )
                        hotKeyId.read()
                        if (err == 0 && hotKeyId.signature == SIGNATURE_NTLS && hotKeyId.id == 1) {
                            onTrigger()
                            handled = true
                        }
                    }
                }
                if (handled) 0 else EVENT_NOT_HANDLED_ERR
            }
            val handlerRef = PointerByReference()
            val target = carbon.GetApplicationEventTarget() ?: return
            val installErr = carbon.InstallEventHandler(target, handlerProc, 1, spec, null, handlerRef)
            if (installErr != 0) return

            val hotKeyId = EventHotKeyID().apply {
                signature = SIGNATURE_NTLS
                id = 1
            }
            val hotKeyRef = PointerByReference()
            val regErr = carbon.RegisterEventHotKey(
                K_VK_ANSI_L,
                MAC_CMD_KEY or MAC_SHIFT_KEY,
                hotKeyId,
                target,
                0,
                hotKeyRef,
            )
            if (regErr != 0) {
                handlerRef.value?.let { carbon.RemoveEventHandler(it) }
                return
            }
            // Keep strong refs to callback & spec for lifetime of registration
            val keepHandler = handlerProc
            val keepSpec = spec
            stopAction = {
                hotKeyRef.value?.let { carbon.UnregisterEventHotKey(it) }
                handlerRef.value?.let { carbon.RemoveEventHandler(it) }
                keepHandler.hashCode()
                keepSpec.hashCode()
            }
        }
    }

    private fun startWindows() {
        val active = AtomicBoolean(true)
        val winThreadId = java.util.concurrent.atomic.AtomicInteger(0)
        val thread = Thread({
            runCatching {
                val user32 = User32.INSTANCE
                winThreadId.set(Kernel32.INSTANCE.GetCurrentThreadId())
                val ok = user32.RegisterHotKey(null, WIN_HOTKEY_ID, MOD_CONTROL or MOD_SHIFT or MOD_NOREPEAT, VK_L)
                if (!ok) return@Thread
                try {
                    val msg = WinUser.MSG()
                    while (active.get() && user32.GetMessage(msg, null, 0, 0) > 0) {
                        if (msg.message == WinUser.WM_HOTKEY && msg.wParam?.toInt() == WIN_HOTKEY_ID) {
                            onTrigger()
                        }
                    }
                } finally {
                    user32.UnregisterHotKey(null, WIN_HOTKEY_ID)
                }
            }
        }, "Noteelus-GlobalHotkey").apply {
            isDaemon = true
            start()
        }
        stopAction = {
            active.set(false)
            val tid = winThreadId.get()
            if (tid != 0) {
                User32.INSTANCE.PostThreadMessage(tid, WinUser.WM_QUIT, WinDef.WPARAM(0), WinDef.LPARAM(0))
            }
            thread.interrupt()
        }
    }

    @Structure.FieldOrder("signature", "id")
    open class EventHotKeyID : Structure(), Structure.ByValue {
        @JvmField var signature: Int = 0
        @JvmField var id: Int = 0
    }

    @Structure.FieldOrder("eventClass", "eventKind")
    open class EventTypeSpec : Structure() {
        @JvmField var eventClass: Int = 0
        @JvmField var eventKind: Int = 0
    }

    fun interface EventHandlerProc : Callback {
        fun invoke(nextHandler: Pointer?, event: Pointer?, userData: Pointer?): Int
    }

    private interface CarbonLibrary : Library {
        fun GetApplicationEventTarget(): Pointer?
        fun InstallEventHandler(
            target: Pointer,
            handler: EventHandlerProc,
            numTypes: Int,
            list: EventTypeSpec,
            userData: Pointer?,
            outRef: PointerByReference,
        ): Int
        fun RemoveEventHandler(handlerRef: Pointer): Int
        fun RegisterEventHotKey(
            hotKeyCode: Int,
            hotKeyModifiers: Int,
            hotKeyID: EventHotKeyID,
            target: Pointer,
            options: Int,
            outRef: PointerByReference,
        ): Int
        fun UnregisterEventHotKey(hotKeyRef: Pointer): Int
        fun GetEventParameter(
            inEvent: Pointer,
            inName: Int,
            inDesiredType: Int,
            outActualType: IntByReference?,
            inBufferSize: Long,
            outActualSize: Pointer?,
            outData: Pointer,
        ): Int

        companion object {
            val INSTANCE: CarbonLibrary by lazy {
                Native.load("/System/Library/Frameworks/Carbon.framework/Carbon", CarbonLibrary::class.java)
            }
        }
    }

    companion object {
        private const val SIGNATURE_NTLS = 0x4E544C53 // 'NTLS'
        private const val K_VK_ANSI_L = 0x25
        private const val MAC_CMD_KEY = 1 shl 8
        private const val MAC_SHIFT_KEY = 1 shl 9
        private const val K_EVENT_CLASS_KEYBOARD = 0x6B657962 // 'keyb'
        private const val K_EVENT_HOTKEY_PRESSED = 5
        private const val K_EVENT_PARAM_DIRECT_OBJECT = 0x2D2D2D2D // '----'
        private const val TYPE_EVENT_HOTKEY_ID = 0x686B6964 // 'hkid'
        private const val EVENT_NOT_HANDLED_ERR = -9874

        private const val WIN_HOTKEY_ID = 0x4E4C
        private const val MOD_CONTROL = 0x0002
        private const val MOD_SHIFT = 0x0004
        private const val MOD_NOREPEAT = 0x4000
        private const val VK_L = 0x4C
    }
}
