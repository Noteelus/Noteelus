package com.melanoxy.noteelus.data.services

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

actual fun crashSystemSummary(): String {
    val osName = System.getProperty("os.name")?.takeIf { it.isNotBlank() } ?: "Desktop"
    val osVersion = System.getProperty("os.version")?.takeIf { it.isNotBlank() }
    val arch = System.getProperty("os.arch")?.takeIf { it.isNotBlank() }
    val javaVersion = System.getProperty("java.version")?.takeIf { it.isNotBlank() }
    val osPart = listOfNotNull(osName, osVersion).joinToString(" ")
    val archPart = arch?.let { " ($it)" }.orEmpty()
    val javaPart = javaVersion?.let { ", Java $it" }.orEmpty()
    return "$osPart$archPart$javaPart"
}
