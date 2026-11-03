package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.data.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import org.koin.mp.KoinPlatform

// The open note on the way out. The red button saves before the window goes. Cmd+Q and the Dock's
// Quit end the JVM with System.exit, a kill with SIGTERM: they skip the window and the shutdown
// hook saves for them. The JVM runs the hook after the red button too, so only the first save
// runs: a second one would find nothing new, or on a stuck disk add its own 2 s to the exit
class SaveOnExit(
    // Before Koin has started there is no note to save
    private val noteEditorSession: () -> NoteEditorSession? = {
        KoinPlatform.getKoinOrNull()?.get<NoteRepository>()?.noteEditorSession
    },
) {

    private val saved = lazy { noteEditorSession()?.let { saveOpenNote(it) } }

    val shutdownHook = Thread { save() }

    fun save() {
        saved.value
    }
}
