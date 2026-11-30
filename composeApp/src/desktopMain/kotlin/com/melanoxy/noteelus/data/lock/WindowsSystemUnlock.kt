package com.melanoxy.noteelus.data.lock

import com.melanoxy.noteelus.ui.components.fileKit.core.platform.windows.util.GuidFixed
import com.sun.jna.Function
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.platform.win32.WinNT.HRESULT
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import com.sun.jna.win32.StdCallLibrary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.awt.Window

// WinRT Windows.Security.Credentials.UI.UserConsentVerifier via combase.dll + COM vtables.
// Keeps Windows Hello in-process (no PowerShell/child process), parenting the prompt to the
// focused Noteelus window when available.
class WindowsSystemUnlock : SystemUnlock {

    private interface Combase : StdCallLibrary {
        fun RoInitialize(initType: Int): HRESULT
        fun RoUninitialize()
        fun WindowsCreateString(sourceString: WString, length: Int, string: PointerByReference): HRESULT
        fun WindowsDeleteString(string: Pointer): HRESULT
        fun RoGetActivationFactory(activatableClassId: Pointer, iid: Pointer, factory: PointerByReference): HRESULT
    }

    private val combase: Combase? by lazy {
        runCatching { Native.load("combase", Combase::class.java) }.getOrNull()
    }

    override fun kind(): SystemUnlockKind? = runCatching {
        val lib = combase ?: return null
        withWinRt(lib) {
            val factory = activationFactory(lib, IID_STATICS) ?: return null
            var op: Pointer? = null
            try {
                val opRef = PointerByReference()
                if (vtableCall(factory, SLOT_CHECK_AVAILABILITY_ASYNC, opRef) < 0) return null
                op = opRef.value ?: return null
                val info = queryInterface(op, IID_ASYNC_INFO) ?: return null
                try {
                    val deadline = System.nanoTime() + AVAILABILITY_TIMEOUT_NANOS
                    while (true) {
                        val status = asyncStatus(info) ?: return null
                        if (status == ASYNC_COMPLETED) break
                        if (status != ASYNC_STARTED || System.nanoTime() >= deadline) return null
                        Thread.sleep(10)
                    }
                } finally {
                    release(info)
                }
                val result = IntByReference()
                if (vtableCall(op, SLOT_ASYNC_GET_RESULTS, result) < 0) return null
                windowsAvailabilityKind(result.value)
            } finally {
                if (op != null) release(op)
                release(factory)
            }
        }
    }.getOrNull()

    override suspend fun verify(reason: String): SystemAnswer {
        if (reason.isBlank()) return SystemAnswer.Unavailable
        val lib = combase ?: return SystemAnswer.Unavailable
        return withContext(Dispatchers.IO) {
            runCatching {
                withWinRt(lib) {
                    val reasonRef = PointerByReference()
                    if (lib.WindowsCreateString(WString(reason), reason.length, reasonRef).toInt() < 0) {
                        return@withWinRt SystemAnswer.Unavailable
                    }
                    val reasonHString = reasonRef.value ?: return@withWinRt SystemAnswer.Unavailable
                    var statics: Pointer? = null
                    var interop: Pointer? = null
                    var op: Pointer? = null
                    var info: Pointer? = null
                    try {
                        statics = activationFactory(lib, IID_STATICS)
                        interop = statics?.let { queryInterface(it, IID_INTEROP) }
                        val hwnd = activeWindowHandle()
                        val opRef = PointerByReference()
                        val started = if (interop != null && hwnd != null) {
                            val iidPtr = IID_ASYNC_OP_RESULT.apply { write() }.pointer
                            vtableCall(interop, SLOT_REQUEST_FOR_WINDOW_ASYNC, hwnd, reasonHString, iidPtr, opRef) >= 0 && opRef.value != null
                        } else {
                            false
                        }
                        if (!started) {
                            val factory = statics ?: return@withWinRt SystemAnswer.Unavailable
                            if (vtableCall(factory, SLOT_REQUEST_ASYNC, reasonHString, opRef) < 0) {
                                return@withWinRt SystemAnswer.Unavailable
                            }
                        }
                        op = opRef.value ?: return@withWinRt SystemAnswer.Unavailable
                        info = queryInterface(op, IID_ASYNC_INFO) ?: return@withWinRt SystemAnswer.Unavailable
                        try {
                            while (true) {
                                val status = asyncStatus(info) ?: return@withWinRt SystemAnswer.Unavailable
                                if (status == ASYNC_COMPLETED) break
                                if (status == ASYNC_CANCELED) return@withWinRt SystemAnswer.Cancelled
                                if (status != ASYNC_STARTED) return@withWinRt SystemAnswer.Unavailable
                                delay(POLL_MILLIS)
                            }
                        } catch (cancelled: CancellationException) {
                            runCatching { vtableCall(info, SLOT_ASYNC_CANCEL) }
                            throw cancelled
                        }
                        val result = IntByReference()
                        if (vtableCall(op, SLOT_ASYNC_GET_RESULTS, result) < 0) SystemAnswer.Unavailable
                        else windowsVerificationAnswer(result.value)
                    } finally {
                        if (info != null) runCatching { release(info) }
                        if (op != null) runCatching { release(op) }
                        if (interop != null) runCatching { release(interop) }
                        if (statics != null) runCatching { release(statics) }
                        runCatching { lib.WindowsDeleteString(reasonHString) }
                    }
                }
            }.getOrElse { failure ->
                if (failure is CancellationException) throw failure
                SystemAnswer.Unavailable
            }
        }
    }

    private inline fun <T> withWinRt(lib: Combase, block: () -> T): T {
        val hr = lib.RoInitialize(RO_INIT_MULTITHREADED).toInt()
        val shouldUninit = hr == S_OK || hr == S_FALSE
        if (hr < 0 && hr != RPC_E_CHANGED_MODE) {
            error("RoInitialize failed: 0x${hr.toUInt().toString(16)}")
        }
        return try {
            block()
        } finally {
            if (shouldUninit) runCatching { lib.RoUninitialize() }
        }
    }

    private fun activationFactory(lib: Combase, iid: GuidFixed.IID): Pointer? {
        val classRef = PointerByReference()
        if (lib.WindowsCreateString(WString(CLASS_ID), CLASS_ID.length, classRef).toInt() < 0) return null
        val classHString = classRef.value ?: return null
        return try {
            val out = PointerByReference()
            val iidPtr = iid.apply { write() }.pointer
            if (lib.RoGetActivationFactory(classHString, iidPtr, out).toInt() < 0) null else out.value
        } finally {
            lib.WindowsDeleteString(classHString)
        }
    }

    private fun queryInterface(comPtr: Pointer, iid: GuidFixed.IID): Pointer? {
        val out = PointerByReference()
        val iidPtr = iid.apply { write() }.pointer
        return if (vtableCall(comPtr, SLOT_QUERY_INTERFACE, iidPtr, out) < 0) null else out.value
    }

    private fun asyncStatus(infoPtr: Pointer): Int? {
        val status = IntByReference()
        return if (vtableCall(infoPtr, SLOT_ASYNC_GET_STATUS, status) < 0) null else status.value
    }

    private fun release(comPtr: Pointer) {
        vtableCall(comPtr, SLOT_RELEASE)
    }

    private fun vtableCall(comPtr: Pointer, slot: Int, vararg args: Any?): Int {
        val vtable = comPtr.getPointer(0)
        val fnPtr = vtable.getPointer(slot.toLong() * Native.POINTER_SIZE)
        val fn = Function.getFunction(fnPtr, Function.ALT_CONVENTION)
        return fn.invokeInt(arrayOf(comPtr, *args))
    }

    private fun activeWindowHandle(): Pointer? = runCatching {
        val window = Window.getWindows().firstOrNull { it.isFocused && it.isDisplayable }
            ?: Window.getWindows().firstOrNull { it.isShowing && it.isDisplayable }
            ?: return@runCatching null
        Native.getComponentPointer(window)
    }.getOrNull()

    private companion object {
        const val CLASS_ID = "Windows.Security.Credentials.UI.UserConsentVerifier"
        const val RO_INIT_MULTITHREADED = 1
        const val S_OK = 0
        const val S_FALSE = 1
        const val RPC_E_CHANGED_MODE = 0x80010106.toInt()
        const val POLL_MILLIS = 30L
        const val AVAILABILITY_TIMEOUT_NANOS = 2_000_000_000L

        const val ASYNC_STARTED = 0
        const val ASYNC_COMPLETED = 1
        const val ASYNC_CANCELED = 2

        const val SLOT_QUERY_INTERFACE = 0
        const val SLOT_RELEASE = 2
        const val SLOT_CHECK_AVAILABILITY_ASYNC = 6
        const val SLOT_REQUEST_ASYNC = 7
        const val SLOT_REQUEST_FOR_WINDOW_ASYNC = 6
        const val SLOT_ASYNC_GET_STATUS = 7
        const val SLOT_ASYNC_CANCEL = 9
        const val SLOT_ASYNC_GET_RESULTS = 8

        val IID_STATICS = GuidFixed.IID("{AF4F3F91-564C-4DDC-B8B5-973447627C65}")
        val IID_INTEROP = GuidFixed.IID("{39E050C3-4E74-441A-8DC0-B81104DF949C}")
        val IID_ASYNC_INFO = GuidFixed.IID("{00000036-0000-0000-C000-000000000046}")
        val IID_ASYNC_OP_RESULT = GuidFixed.IID("{FD596FFD-2318-558F-9DBE-D21DF43764A5}")
    }
}

// Windows.Security.Credentials.UI.UserConsentVerifierAvailability:
// 0 = Available, 4 = DeviceBusy -> Windows Hello can be asked
internal fun windowsAvailabilityKind(code: Int): SystemUnlockKind? = when (code) {
    0, 4 -> SystemUnlockKind.WindowsHello
    else -> null
}

// Windows.Security.Credentials.UI.UserConsentVerificationResult:
// 0 = Verified, 5 = RetriesExhausted, 6 = Canceled
internal fun windowsVerificationAnswer(code: Int): SystemAnswer = when (code) {
    0 -> SystemAnswer.Verified
    6 -> SystemAnswer.Cancelled
    5 -> SystemAnswer.Refused
    else -> SystemAnswer.Unavailable
}
