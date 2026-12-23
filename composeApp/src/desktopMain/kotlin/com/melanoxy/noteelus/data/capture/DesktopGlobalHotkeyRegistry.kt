package com.melanoxy.noteelus.data.capture

import com.melanoxy.noteelus.core.platform.CaptureShortcutAction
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
import java.awt.event.KeyEvent
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.swing.SwingUtilities

data class HotkeyBinding(
    val id: Int,
    val keyCode: Int,
    val modifiersMask: Int,
    val onTrigger: () -> Unit,
)

internal class SingleKeyHotkeyStack(
    private val registerOsHotkey: (onTrigger: () -> Unit) -> (() -> Unit)?,
) {
    private data class Entry(val id: Long, val onTrigger: () -> Unit)

    private val lock = Any()
    private val listeners = mutableListOf<Entry>()
    private val suspensionTokens = mutableSetOf<Long>()
    private var nextListenerId = 1L
    private var nextTokenId = 1L
    private var stopOs: (() -> Unit)? = null

    fun register(onTrigger: () -> Unit): () -> Unit {
        val id: Long
        synchronized(lock) {
            id = nextListenerId++
            listeners += Entry(id, onTrigger)
            syncLocked()
        }
        val removed = AtomicBoolean(false)
        return {
            if (removed.compareAndSet(false, true)) {
                synchronized(lock) {
                    listeners.removeAll { it.id == id }
                    syncLocked()
                }
            }
        }
    }

    fun acquireSuspensionToken(): Long = synchronized(lock) {
        val token = nextTokenId++
        suspensionTokens += token
        syncLocked()
        token
    }

    fun releaseSuspensionToken(token: Long) {
        synchronized(lock) {
            if (suspensionTokens.remove(token)) {
                syncLocked()
            }
        }
    }

    fun dispatchTop() {
        val top = synchronized(lock) {
            if (suspensionTokens.isNotEmpty()) null else listeners.lastOrNull()?.onTrigger
        }
        top?.invoke()
    }

    internal fun activeListenerCount(): Int = synchronized(lock) { listeners.size }
    internal fun isSuspended(): Boolean = synchronized(lock) { suspensionTokens.isNotEmpty() }

    private fun syncLocked() {
        val shouldRegister = listeners.isNotEmpty() && suspensionTokens.isEmpty()
        if (shouldRegister && stopOs == null) {
            stopOs = runCatching { registerOsHotkey(::dispatchTop) }.getOrNull()
        } else if (!shouldRegister && stopOs != null) {
            val stop = stopOs
            stopOs = null
            runCatching { stop?.invoke() }
        }
    }
}

class DesktopGlobalHotkeyRegistry(
    private val macVkResolver: ((Int) -> Int?)? = null,
) {
    private val lock = Any()
    private val bindings = ConcurrentHashMap<Int, HotkeyBinding>()
    private var stopPlatform: (() -> Unit)? = null

    fun setBindings(newBindings: List<HotkeyBinding>) {
        synchronized(lock) {
            stopPlatform?.invoke()
            stopPlatform = null
            bindings.clear()
            newBindings.forEach { bindings[it.id] = it }
            if (bindings.isEmpty()) return
            if (GraphicsEnvironment.isHeadless() || System.getProperty("noteelus.keystore") == "memory") return
            val os = System.getProperty("os.name").orEmpty().lowercase()
            stopPlatform = when {
                "mac" in os -> startMac(newBindings)
                "win" in os -> startWindows(newBindings)
                "linux" in os -> startLinux(newBindings)
                else -> null
            }
        }
    }

    fun stopAll() {
        synchronized(lock) {
            runCatching { stopPlatform?.invoke() }
            stopPlatform = null
            bindings.clear()
        }
    }

    private fun startMac(list: List<HotkeyBinding>): (() -> Unit)? = runCatching {
        val carbon = CarbonLib.INSTANCE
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
                    if (err == 0 && hotKeyId.signature == SIGNATURE_NTLC) {
                        bindings[hotKeyId.id]?.let { b ->
                            SwingUtilities.invokeLater { b.onTrigger() }
                            handled = true
                        }
                    }
                }
            }
            if (handled) 0 else EVENT_NOT_HANDLED_ERR
        }
        val handlerRef = PointerByReference()
        val target = carbon.GetApplicationEventTarget() ?: return null
        if (carbon.InstallEventHandler(target, handlerProc, 1, spec, null, handlerRef) != 0) return null

        val registeredRefs = mutableListOf<Pointer>()
        for (binding in list) {
            val macVk = resolveMacVirtualKey(binding.keyCode, macVkResolver) ?: continue
            val mods = toMacModifiers(binding.modifiersMask)
            val idStruct = EventHotKeyID().apply {
                signature = SIGNATURE_NTLC
                id = binding.id
            }
            val hkRef = PointerByReference()
            val err = carbon.RegisterEventHotKey(macVk, mods, idStruct, target, 0, hkRef)
            if (err == 0) {
                hkRef.value?.let { registeredRefs += it }
            }
        }

        val keepHandler = handlerProc
        val keepSpec = spec
        return@runCatching {
            registeredRefs.forEach { runCatching { carbon.UnregisterEventHotKey(it) } }
            handlerRef.value?.let { runCatching { carbon.RemoveEventHandler(it) } }
            keepHandler.hashCode()
            keepSpec.hashCode()
            Unit
        }
    }.getOrNull()

    private fun startWindows(list: List<HotkeyBinding>): (() -> Unit)? {
        val active = AtomicBoolean(true)
        val winThreadId = AtomicInteger(0)
        val thread = Thread({
            runCatching {
                val user32 = User32.INSTANCE
                winThreadId.set(Kernel32.INSTANCE.GetCurrentThreadId())
                val registeredIds = mutableListOf<Int>()
                for (binding in list) {
                    val mods = toWinModifiers(binding.modifiersMask) or MOD_NOREPEAT
                    if (user32.RegisterHotKey(null, binding.id, mods, binding.keyCode)) {
                        registeredIds += binding.id
                    }
                }
                if (registeredIds.isEmpty()) return@Thread
                try {
                    val msg = WinUser.MSG()
                    while (active.get() && user32.GetMessage(msg, null, 0, 0) > 0) {
                        if (msg.message == WinUser.WM_HOTKEY) {
                            val id = msg.wParam?.toInt() ?: -1
                            bindings[id]?.let { b ->
                                SwingUtilities.invokeLater { b.onTrigger() }
                            }
                        }
                    }
                } finally {
                    registeredIds.forEach { user32.UnregisterHotKey(null, it) }
                }
            }
        }, "Noteelus-CaptureHotkeys").apply {
            isDaemon = true
            start()
        }
        return {
            active.set(false)
            val tid = winThreadId.get()
            if (tid != 0) {
                User32.INSTANCE.PostThreadMessage(tid, WinUser.WM_QUIT, WinDef.WPARAM(0), WinDef.LPARAM(0))
            }
            thread.interrupt()
        }
    }

    private fun startLinux(list: List<HotkeyBinding>): (() -> Unit)? {
        val specs = list.map { binding ->
            com.melanoxy.noteelus.core.platform.LinuxX11HotkeySpec(
                keyCode = binding.keyCode,
                x11ModMask = com.melanoxy.noteelus.core.platform.LinuxX11Hotkeys.toX11Modifiers(binding.modifiersMask),
                onTrigger = { SwingUtilities.invokeLater { binding.onTrigger() } },
            )
        }
        return com.melanoxy.noteelus.core.platform.LinuxX11Hotkeys.start(
            specs = specs,
            threadName = "Noteelus-CaptureHotkeys-X11",
        )
    }

    private fun toMacModifiers(mask: Int): Int {
        var m = 0
        if ((mask and CaptureShortcutAction.MOD_PRIMARY) != 0) m = m or MAC_CMD_KEY
        if ((mask and CaptureShortcutAction.MOD_CTRL) != 0) m = m or MAC_CONTROL_KEY
        if ((mask and CaptureShortcutAction.MOD_SHIFT) != 0) m = m or MAC_SHIFT_KEY
        if ((mask and CaptureShortcutAction.MOD_ALT) != 0) m = m or MAC_OPTION_KEY
        return m
    }

    private fun toWinModifiers(mask: Int): Int {
        var m = 0
        if ((mask and (CaptureShortcutAction.MOD_PRIMARY or CaptureShortcutAction.MOD_CTRL)) != 0) m = m or MOD_CONTROL
        if ((mask and CaptureShortcutAction.MOD_ALT) != 0) m = m or MOD_ALT
        if ((mask and CaptureShortcutAction.MOD_SHIFT) != 0) m = m or MOD_SHIFT
        return m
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

    private interface CarbonLib : Library {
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
            val INSTANCE: CarbonLib by lazy {
                Native.load("/System/Library/Frameworks/Carbon.framework/Carbon", CarbonLib::class.java)
            }
        }
    }

    companion object {
        private const val SIGNATURE_NTLC = 0x4E544C43 // 'NTLC'
        private const val SIGNATURE_NTLE = 0x4E544C45 // 'NTLE'
        private const val SIGNATURE_NTLS = 0x4E544C53 // 'NTLS'
        private const val K_EVENT_CLASS_KEYBOARD = 0x6B657962 // 'keyb'
        private const val K_EVENT_HOTKEY_PRESSED = 5
        private const val K_EVENT_PARAM_DIRECT_OBJECT = 0x2D2D2D2D // '----'
        private const val TYPE_EVENT_HOTKEY_ID = 0x686B6964 // 'hkid'
        private const val EVENT_NOT_HANDLED_ERR = -9874

        private const val MAC_CMD_KEY = 1 shl 8
        private const val MAC_SHIFT_KEY = 1 shl 9
        private const val MAC_OPTION_KEY = 1 shl 11
        private const val MAC_CONTROL_KEY = 1 shl 12

        private const val MOD_ALT = 0x0001
        private const val MOD_CONTROL = 0x0002
        private const val MOD_SHIFT = 0x0004
        private const val MOD_NOREPEAT = 0x4000

        private val escapeStack = SingleKeyHotkeyStack { onTrigger ->
            registerSingleKeyListener(
                macKeyCode = 0x35,
                macSignature = SIGNATURE_NTLE,
                macId = 1,
                winKeyCode = KeyEvent.VK_ESCAPE,
                winId = 9001,
                threadName = "Noteelus-EscHotkey",
                onTrigger = onTrigger,
            )
        }

        private val spaceStack = SingleKeyHotkeyStack { onTrigger ->
            registerSingleKeyListener(
                macKeyCode = 0x31,
                macSignature = SIGNATURE_NTLS,
                macId = 2,
                winKeyCode = KeyEvent.VK_SPACE,
                winId = 9002,
                threadName = "Noteelus-SpaceHotkey",
                onTrigger = onTrigger,
            )
        }

        fun registerEscapeKeyListener(onEscape: () -> Unit): () -> Unit =
            escapeStack.register(onEscape)

        fun registerSpaceKeyListener(onSpace: () -> Unit): () -> Unit =
            spaceStack.register(onSpace)

        fun acquireEscapeSuspensionToken(): Long =
            escapeStack.acquireSuspensionToken()

        fun releaseEscapeSuspensionToken(token: Long) =
            escapeStack.releaseSuspensionToken(token)

        private fun registerSingleKeyListener(
            macKeyCode: Int,
            macSignature: Int,
            macId: Int,
            winKeyCode: Int,
            winId: Int,
            threadName: String,
            onTrigger: () -> Unit,
        ): (() -> Unit)? {
            if (GraphicsEnvironment.isHeadless() || System.getProperty("noteelus.keystore") == "memory") {
                return null
            }
            val os = System.getProperty("os.name").orEmpty().lowercase()
            return when {
                "mac" in os -> registerMacSingleKeyListener(macKeyCode, macSignature, macId, onTrigger)
                "win" in os -> registerWinSingleKeyListener(winKeyCode, winId, threadName, onTrigger)
                "linux" in os -> com.melanoxy.noteelus.core.platform.LinuxX11Hotkeys.start(
                    specs = listOf(
                        com.melanoxy.noteelus.core.platform.LinuxX11HotkeySpec(
                            keyCode = winKeyCode,
                            x11ModMask = 0,
                            onTrigger = { SwingUtilities.invokeLater { onTrigger() } },
                        ),
                    ),
                    threadName = "$threadName-X11",
                )
                else -> null
            }
        }

        private fun registerMacSingleKeyListener(
            keyCode: Int,
            signature: Int,
            hotkeyId: Int,
            onTrigger: () -> Unit,
        ): (() -> Unit)? = runCatching<(() -> Unit)?> {
            val carbon = CarbonLib.INSTANCE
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
                        if (err == 0 && hotKeyId.signature == signature && hotKeyId.id == hotkeyId) {
                            SwingUtilities.invokeLater { onTrigger() }
                            handled = true
                        }
                    }
                }
                if (handled) 0 else EVENT_NOT_HANDLED_ERR
            }
            val handlerRef = PointerByReference()
            val target = carbon.GetApplicationEventTarget() ?: return@runCatching null
            if (carbon.InstallEventHandler(target, handlerProc, 1, spec, null, handlerRef) != 0) {
                return@runCatching null
            }
            val idStruct = EventHotKeyID().apply {
                this.signature = signature
                id = hotkeyId
            }
            val hkRef = PointerByReference()
            val err = carbon.RegisterEventHotKey(keyCode, 0, idStruct, target, 0, hkRef)
            if (err != 0) {
                handlerRef.value?.let { runCatching { carbon.RemoveEventHandler(it) } }
                return@runCatching null
            }
            val keepHandler = handlerProc
            val keepSpec = spec
            val stop: () -> Unit = {
                hkRef.value?.let { runCatching { carbon.UnregisterEventHotKey(it) } }
                handlerRef.value?.let { runCatching { carbon.RemoveEventHandler(it) } }
                keepHandler.hashCode()
                keepSpec.hashCode()
            }
            stop
        }.getOrNull()

        private fun registerWinSingleKeyListener(
            winKeyCode: Int,
            winId: Int,
            threadName: String,
            onTrigger: () -> Unit,
        ): () -> Unit {
            val active = AtomicBoolean(true)
            val winThreadId = AtomicInteger(0)
            val thread = Thread({
                runCatching {
                    val user32 = User32.INSTANCE
                    winThreadId.set(Kernel32.INSTANCE.GetCurrentThreadId())
                    if (!active.get()) return@Thread
                    if (!user32.RegisterHotKey(null, winId, MOD_NOREPEAT, winKeyCode)) {
                        return@Thread
                    }
                    try {
                        val msg = WinUser.MSG()
                        while (active.get() && user32.GetMessage(msg, null, 0, 0) > 0) {
                            if (msg.message == WinUser.WM_HOTKEY && msg.wParam?.toInt() == winId) {
                                SwingUtilities.invokeLater { onTrigger() }
                            }
                        }
                    } finally {
                        user32.UnregisterHotKey(null, winId)
                    }
                }
            }, threadName).apply {
                isDaemon = true
                start()
            }
            return {
                active.set(false)
                val tid = winThreadId.get()
                if (tid != 0) {
                    runCatching {
                        User32.INSTANCE.PostThreadMessage(tid, WinUser.WM_QUIT, WinDef.WPARAM(0), WinDef.LPARAM(0))
                    }
                }
                thread.interrupt()
            }
        }

        fun formatShortcutLabel(keyCode: Int, modifiersMask: Int, isMac: Boolean): String {
            val keyText = KeyEvent.getKeyText(keyCode).uppercase()
            if (isMac) {
                return buildString {
                    if ((modifiersMask and CaptureShortcutAction.MOD_CTRL) != 0) append('⌃')
                    if ((modifiersMask and CaptureShortcutAction.MOD_ALT) != 0) append('⌥')
                    if ((modifiersMask and CaptureShortcutAction.MOD_SHIFT) != 0) append('⇧')
                    if ((modifiersMask and CaptureShortcutAction.MOD_PRIMARY) != 0) append('⌘')
                    append(keyText)
                }
            }
            val parts = mutableListOf<String>()
            if ((modifiersMask and (CaptureShortcutAction.MOD_PRIMARY or CaptureShortcutAction.MOD_CTRL)) != 0) parts += "Ctrl"
            if ((modifiersMask and CaptureShortcutAction.MOD_ALT) != 0) parts += "Alt"
            if ((modifiersMask and CaptureShortcutAction.MOD_SHIFT) != 0) parts += "Shift"
            parts += keyText
            return parts.joinToString("+")
        }

        internal fun resolveMacVirtualKey(
            code: Int,
            macVkResolver: ((Int) -> Int?)? = null,
        ): Int? = if (code in KeyEvent.VK_A..KeyEvent.VK_Z) {
            macVkResolver?.invoke(code) ?: jvmKeyCodeToMacVk(code)
        } else {
            jvmKeyCodeToMacVk(code)
        }

        internal fun resolveAwtShortcutKeyCode(awtEvent: KeyEvent): Int? {
            normalizeAwtKeyCodeToJvm(awtEvent.keyCode)?.let { return it }
            val ext = awtEvent.extendedKeyCode
            if ((ext and 0x01000000) != 0) {
                mapShortcutCharToJvm((ext and 0x00FFFFFF).toChar())?.let { return it }
            }
            val ch = awtEvent.keyChar
            if (ch != KeyEvent.CHAR_UNDEFINED) {
                mapShortcutCharToJvm(ch)?.let { return it }
            }
            return null
        }

        private fun normalizeAwtKeyCodeToJvm(code: Int): Int? = when (code) {
            in KeyEvent.VK_A..KeyEvent.VK_Z -> code
            in KeyEvent.VK_0..KeyEvent.VK_9 -> code
            in KeyEvent.VK_NUMPAD0..KeyEvent.VK_NUMPAD9 -> KeyEvent.VK_0 + (code - KeyEvent.VK_NUMPAD0)
            in KeyEvent.VK_F1..KeyEvent.VK_F12 -> code
            KeyEvent.VK_SPACE -> KeyEvent.VK_SPACE
            KeyEvent.VK_AMPERSAND -> KeyEvent.VK_1
            KeyEvent.VK_QUOTEDBL -> KeyEvent.VK_3
            KeyEvent.VK_QUOTE -> KeyEvent.VK_4
            KeyEvent.VK_LEFT_PARENTHESIS -> KeyEvent.VK_5
            KeyEvent.VK_EXCLAMATION_MARK -> KeyEvent.VK_8
            else -> null
        }

        internal fun jvmKeyCodeToMacVk(code: Int): Int? = when (code) {
            KeyEvent.VK_A -> 0x00
            KeyEvent.VK_B -> 0x0B
            KeyEvent.VK_C -> 0x08
            KeyEvent.VK_D -> 0x02
            KeyEvent.VK_E -> 0x0E
            KeyEvent.VK_F -> 0x03
            KeyEvent.VK_G -> 0x05
            KeyEvent.VK_H -> 0x04
            KeyEvent.VK_I -> 0x22
            KeyEvent.VK_J -> 0x26
            KeyEvent.VK_K -> 0x28
            KeyEvent.VK_L -> 0x25
            KeyEvent.VK_M -> 0x2E
            KeyEvent.VK_N -> 0x2D
            KeyEvent.VK_O -> 0x1F
            KeyEvent.VK_P -> 0x23
            KeyEvent.VK_Q -> 0x0C
            KeyEvent.VK_R -> 0x0F
            KeyEvent.VK_S -> 0x01
            KeyEvent.VK_T -> 0x11
            KeyEvent.VK_U -> 0x20
            KeyEvent.VK_V -> 0x09
            KeyEvent.VK_W -> 0x0D
            KeyEvent.VK_X -> 0x07
            KeyEvent.VK_Y -> 0x10
            KeyEvent.VK_Z -> 0x06
            KeyEvent.VK_0 -> 0x1D
            KeyEvent.VK_1 -> 0x12
            KeyEvent.VK_2 -> 0x13
            KeyEvent.VK_3 -> 0x14
            KeyEvent.VK_4 -> 0x15
            KeyEvent.VK_5 -> 0x17
            KeyEvent.VK_6 -> 0x16
            KeyEvent.VK_7 -> 0x1A
            KeyEvent.VK_8 -> 0x1C
            KeyEvent.VK_9 -> 0x19
            KeyEvent.VK_SPACE -> 0x31
            KeyEvent.VK_F1 -> 0x7A
            KeyEvent.VK_F2 -> 0x78
            KeyEvent.VK_F3 -> 0x63
            KeyEvent.VK_F4 -> 0x76
            KeyEvent.VK_F5 -> 0x60
            KeyEvent.VK_F6 -> 0x61
            KeyEvent.VK_F7 -> 0x62
            KeyEvent.VK_F8 -> 0x64
            KeyEvent.VK_F9 -> 0x65
            KeyEvent.VK_F10 -> 0x6D
            KeyEvent.VK_F11 -> 0x67
            KeyEvent.VK_F12 -> 0x6F
            KeyEvent.VK_ESCAPE -> 0x35
            else -> null
        }
    }
}
