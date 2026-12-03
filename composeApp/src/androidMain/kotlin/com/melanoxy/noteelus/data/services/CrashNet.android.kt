package com.melanoxy.noteelus.data.services

import android.os.Build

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

actual fun crashSystemSummary(): String {
    val abi = Build.SUPPORTED_ABIS.firstOrNull()?.takeIf { it.isNotBlank() }?.let { ", $it" }.orEmpty()
    return "Android ${Build.VERSION.RELEASE ?: "?"} (API ${Build.VERSION.SDK_INT}$abi)"
}
