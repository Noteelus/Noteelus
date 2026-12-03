package com.melanoxy.noteelus.data.services

import platform.Foundation.NSProcessInfo
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.setUnhandledExceptionHook
import kotlin.native.terminateWithUnhandledException

// Records any unhandled Kotlin/Native exception before handing off to the previous hook or
// terminating with the exception as Kotlin/Native normally does
@OptIn(ExperimentalNativeApi::class)
actual fun chainUncaughtExceptionHandler(crashNet: CrashNet) {
    var previousHook: ((Throwable) -> Unit)? = null
    previousHook = setUnhandledExceptionHook { throwable ->
        crashNet.record(throwable)
        val previous = previousHook
        if (previous != null) {
            previous(throwable)
        } else {
            terminateWithUnhandledException(throwable)
        }
    }
}

actual fun crashSystemSummary(): String {
    val version = NSProcessInfo.processInfo.operatingSystemVersionString.takeIf { it.isNotBlank() }
    return if (version != null) "iOS $version" else "iOS"
}
