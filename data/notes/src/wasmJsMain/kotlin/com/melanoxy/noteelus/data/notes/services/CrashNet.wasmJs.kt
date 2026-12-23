package com.melanoxy.noteelus.data.notes.services

import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteEditorSession

actual fun saveOpenNote(noteEditorSession: NoteEditorSession): Boolean = false

actual fun chainUncaughtExceptionHandler(crashNet: CrashNet) {
    // Uncaught errors in the browser are observed by DevTools; nothing persisted on borrowed PCs.
}
