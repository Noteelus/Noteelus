package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.data.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.ui.screens.settings.getAppVersion
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.concurrent.Volatile
import kotlin.time.Clock

const val CRASH_LOG_FILE_NAME = "crash.log"
const val CRASH_LOG_MAX_BYTES = 64 * 1024
const val PENDING_CRASH_FILE_NAME = "pending-crash.log"
const val PENDING_CRASH_MAX_BYTES = 16 * 1024
private const val SAVE_ON_EXIT_TIMEOUT_MILLIS = 2_000L

// The last keys may still be waiting for the autosave. Bounded: closing must not hang on a stuck disk
fun saveOpenNote(noteEditorSession: NoteEditorSession): Boolean =
    runBlocking {
        withTimeoutOrNull(SAVE_ON_EXIT_TIMEOUT_MILLIS) {
            noteEditorSession.flush()
            true
        } != null
    }

// The newest crashes are at the end
internal fun keepCrashLogEnd(log: ByteArray): ByteArray {
    return log.copyOfRange(maxOf(0, log.size - CRASH_LOG_MAX_BYTES), log.size)
}

// Keeps the start of the latest crash (timestamp, version, OS, exception header, top stack frames)
internal fun capPendingCrashBytes(bytes: ByteArray): ByteArray {
    return if (bytes.size <= PENDING_CRASH_MAX_BYTES) bytes else bytes.copyOf(PENDING_CRASH_MAX_BYTES)
}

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

// Short, privacy-safe OS / runtime description for crash reports (safe on a dying thread)
expect fun crashSystemSummary(): String

// A stack trace with its messages taken out: each exception's class, « Caused by: » and
// « Suppressed: » with their classes, and the frames. A line that is none of these is a message's
// A frame is « at <a name with no space>(<its file>) » and nothing else: a line of a message that
// starts with « at » (a note's text quoted by an exception) is not one
private val FRAME = Regex("^\\s*(at [^\\s(]+\\(.*\\)|\\.\\.\\. \\d+ more)\\s*$")
private val HEADER = Regex("^(\\s*)(Caused by: |Suppressed: )?([\\w$.]+)(: .*)?$")

internal fun withoutMessages(trace: String): String {
    var isFirst = true
    var afterAFrame = true
    return trace.lines().mapNotNull { line ->
        when {
            FRAME.containsMatchIn(line) -> line.also { afterAFrame = true }
            isFirst || (afterAFrame && line.trimStart().let { it.startsWith("Caused by: ") || it.startsWith("Suppressed: ") }) -> {
                isFirst = false
                afterAFrame = false
                HEADER.find(line)?.let { "${it.groupValues[1]}${it.groupValues[2]}${it.groupValues[3]}" }
            }
            else -> null
        }
    }.joinToString("\n")
}
