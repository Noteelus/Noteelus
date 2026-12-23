package com.melanoxy.noteelus.data.notes.services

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
