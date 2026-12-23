package com.melanoxy.noteelus.data.services

import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

// Compose cannot reach a share sheet on the Mac: the text goes to the clipboard, as it is. A mail
// has no subject there, so the title is left out
class ClipboardSharer : NoteSharer {

    override val copiesToClipboard = true

    override suspend fun shareText(subject: String, text: String) {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
    }
}
