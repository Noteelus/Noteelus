package com.melanoxy.noteelus.data.services

// Where Partager sends a note: the system's share sheet on a phone or an iPad, the clipboard on
// the Mac, a fake in the tests. Each platform binds its own in platformModule
interface NoteSharer {
    // True on the Mac, where nothing opens: the app says « Copié » instead
    val copiesToClipboard: Boolean

    suspend fun shareText(subject: String, text: String)
}
