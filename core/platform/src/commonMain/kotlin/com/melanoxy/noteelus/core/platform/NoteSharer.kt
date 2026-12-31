package com.melanoxy.noteelus.core.platform

// Where Partager sends a note: the system's share sheet on a phone or an iPad, the clipboard on
// the Mac, a fake in the tests. Each platform binds its own in platformModule
interface NoteSharer {
    // True on the Mac, where nothing opens: the app says « Copié » instead
    val copiesToClipboard: Boolean

    // True when the platform provides a native system share / Open-in sheet for files
    val supportsFileShare: Boolean get() = false

    suspend fun shareText(subject: String, text: String)

    suspend fun shareFile(fileName: String, mimeType: String, bytes: ByteArray) {
        throw UnsupportedOperationException("File sharing is not supported on this platform")
    }
}
