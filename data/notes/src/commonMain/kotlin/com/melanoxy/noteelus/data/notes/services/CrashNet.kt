package com.melanoxy.noteelus.data.notes.services

import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.crashSystemSummary
import com.melanoxy.noteelus.core.platform.withoutMessages
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.core.common.getAppVersion
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlin.concurrent.Volatile
import kotlin.time.Clock

// The last keys may still be waiting for the autosave. Bounded: closing must not hang on a stuck disk
expect fun saveOpenNote(noteEditorSession: NoteEditorSession): Boolean

// Where an uncaught exception goes on its way out: its stack trace to a small log in the app's own
// folder, then the open note to the database if it can still get there. The app then dies as it
// would have without this
class CrashNet(
    private val fileStorageManager: FileStorageManager,
    // While an encrypted container is open, an exception's messages may hold its text: only the
    // classes and the frames are written then (docs/design/encrypted-containers.md, §3)
    private val keepsNoMessage: () -> Boolean = { false },
    private val appVersion: () -> String = { getAppVersion() },
    private val systemSummary: () -> String = { crashSystemSummary() },
    private val noteEditorSession: () -> NoteEditorSession, // asked for only once it has crashed
) {

    // The coroutine handler and the thread handler can both see one crash
    @Volatile
    private var lastCrash: Throwable? = null

    // Thrown again, the exception goes on to the thread handler as if this were not here
    val coroutineExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        record(throwable)
        throw throwable
    }

    internal fun shouldRedactMessages(): Boolean = runCatching { keepsNoMessage() }.getOrDefault(true)

    // On a dying thread: nothing in here may throw, and the save does not wait for long
    fun record(throwable: Throwable) {
        if (throwable === lastCrash) return
        lastCrash = throwable

        val entry = runCatching {
            val trace = if (shouldRedactMessages()) {
                withoutMessages(throwable.stackTraceToString())
            } else {
                throwable.stackTraceToString()
            }
            val version = runCatching { appVersion() }.getOrNull()?.takeIf { it.isNotBlank() } ?: "?"
            val system = runCatching { systemSummary() }.getOrNull()?.takeIf { it.isNotBlank() } ?: "?"
            "${Clock.System.now()}\nNoteelus $version — $system\n$trace\n"
        }.getOrNull()

        if (entry != null) {
            try {
                fileStorageManager.appendToCrashLog(entry)
            } catch (_: Throwable) {
            }
            try {
                fileStorageManager.writePendingCrashReport(entry)
            } catch (_: Throwable) {
            }
        }

        try {
            saveOpenNote(noteEditorSession())
        } catch (_: Throwable) {
        }
    }
}

// Has the thread handler record a crash, then hand it to the handler that was there before
expect fun chainUncaughtExceptionHandler(crashNet: CrashNet)
