package com.melanoxy.noteelus.data.notes.services

import com.melanoxy.noteelus.core.platform.withoutMessages

// The JVM has no handler of its own, it prints the stack trace and only ends the thread
actual fun chainUncaughtExceptionHandler(crashNet: CrashNet) {
    val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        crashNet.record(throwable)
        StartupCrashGuard.onUncaughtException(throwable, redactMessages = crashNet.shouldRedactMessages())
        if (previousHandler != null) {
            previousHandler.uncaughtException(thread, throwable)
        } else if (crashNet.shouldRedactMessages()) {
            System.err.println(withoutMessages(throwable.stackTraceToString()))
        } else {
            throwable.printStackTrace()
        }
    }
}
