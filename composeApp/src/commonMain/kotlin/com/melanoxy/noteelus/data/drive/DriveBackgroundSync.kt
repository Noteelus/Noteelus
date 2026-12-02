package com.melanoxy.noteelus.data.drive

// Outcome of a background sync pass run outside the foreground UI (e.g. Android WorkManager).
enum class BackgroundSyncOutcome {
    Done, // synced cleanly, nothing to sync, or requires user action (e.g. MustReconnect)
    Retry, // transient failure (offline, rate limit, Drive/unexpected error): retry with backoff
}

// Platform scheduler that keeps a Drive sync alive after the app leaves the foreground or its
// process is killed (WorkManager on Android; no-op on platforms without a background worker).
interface DriveBackgroundSync {
    fun schedulePendingSync(includeFiles: Boolean = true)
    fun cancelPendingSync() {}
}

object NoOpDriveBackgroundSync : DriveBackgroundSync {
    override fun schedulePendingSync(includeFiles: Boolean) {}
}
