package com.melanoxy.noteelus.core.platform

// Where appendToCrashLog writes across Android, Desktop, and iOS
private fun crashLogPath(storage: FileStorageManager): String {
    return "${storage.getStoragePath()}/$CRASH_LOG_FILE_NAME"
}

private fun pendingCrashPath(storage: FileStorageManager): String {
    return "${storage.getStoragePath()}/$PENDING_CRASH_FILE_NAME"
}

// The log as the About section shows it, or null when nothing has crashed
suspend fun FileStorageManager.readCrashLog(): String? {
    return readFile(crashLogPath(this))?.decodeToString()?.takeIf { it.isNotBlank() }
}

suspend fun FileStorageManager.clearCrashLog() {
    deleteFile(crashLogPath(this))
    clearPendingCrashReport()
}

// The latest uncaught crash awaiting user action on restart, or null when already handled
suspend fun FileStorageManager.readPendingCrashReport(): String? {
    return readFile(pendingCrashPath(this))?.decodeToString()?.takeIf { it.isNotBlank() }
}

suspend fun FileStorageManager.clearPendingCrashReport() {
    deleteFile(pendingCrashPath(this))
}
