package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.data.repository.noteRepository.NoteEditorSession

actual fun saveOpenNote(noteEditorSession: NoteEditorSession): Boolean = false

actual fun chainUncaughtExceptionHandler(crashNet: CrashNet) {
    // Uncaught errors in the browser are observed by DevTools; nothing persisted on borrowed PCs.
}

actual fun crashSystemSummary(): String = "Web (wasmJs)"
