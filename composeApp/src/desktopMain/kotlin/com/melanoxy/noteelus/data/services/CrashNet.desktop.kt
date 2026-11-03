package com.melanoxy.noteelus.data.services

// The JVM has no handler of its own, it prints the stack trace and only ends the thread
actual fun chainUncaughtExceptionHandler(crashNet: CrashNet) {
    val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        crashNet.record(throwable)
        if (previousHandler != null) {
            previousHandler.uncaughtException(thread, throwable)
        } else {
            throwable.printStackTrace()
        }
    }
}
