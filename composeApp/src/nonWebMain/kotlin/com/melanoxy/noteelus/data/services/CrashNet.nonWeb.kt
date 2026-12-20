package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.data.repository.noteRepository.NoteEditorSession
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

private const val SAVE_ON_EXIT_TIMEOUT_MILLIS = 2_000L

// The last keys may still be waiting for the autosave. Bounded: closing must not hang on a stuck disk
actual fun saveOpenNote(noteEditorSession: NoteEditorSession): Boolean =
    runBlocking {
        withTimeoutOrNull(SAVE_ON_EXIT_TIMEOUT_MILLIS) {
            noteEditorSession.flush()
            true
        } != null
    }
