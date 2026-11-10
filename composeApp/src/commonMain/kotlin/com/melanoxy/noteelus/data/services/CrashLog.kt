package com.melanoxy.noteelus.data.services

// Where appendToCrashLog writes on Android and the desktop. iOS writes none: it keeps crash
// reports of its own, so there the log reads as empty
private fun crashLogPath(storage: FileStorageManager): String {
    return "${storage.getStoragePath()}/$CRASH_LOG_FILE_NAME"
}

// The log as the About section shows it, or null when nothing has crashed
suspend fun FileStorageManager.readCrashLog(): String? {
    return readFile(crashLogPath(this))?.decodeToString()?.takeIf { it.isNotBlank() }
}

suspend fun FileStorageManager.clearCrashLog() {
    deleteFile(crashLogPath(this))
}
