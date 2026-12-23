package com.melanoxy.noteelus.data.notes.services

// The previous handler is the one that shows that the app stopped and ends it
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
