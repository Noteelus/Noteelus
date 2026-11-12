package com.melanoxy.noteelus.ui.components.fileDrop

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile

// Files dragged from the system onto this element: the Finder's or the Explorer's. canDrop is asked
// when a drag of files comes in, and a false leaves the system's « not here » cursor. onMove and
// onDrop get the pointer in this element's own coordinates. A phone has no such drag: nothing there
expect fun Modifier.filesDropTarget(
    canDrop: () -> Boolean,
    onMove: (Offset) -> Unit,
    onExit: () -> Unit,
    onDrop: (files: List<PlatformFile>, at: Offset) -> Unit,
): Modifier

// What Cmd+V or Ctrl+V would paste that is no text: files copied in the Finder, or a picture
sealed interface ClipboardPaste {
    class Files(val files: List<PlatformFile>) : ClipboardPaste
    // A picture as a PNG, with the name it is saved under: the date it was pasted
    class Picture(val fileName: String, val png: ByteArray) : ClipboardPaste
}

// The system's clipboard, read when Cmd+V or Ctrl+V is pressed. Null when it holds text, or nothing
// a note takes as a file: the field then pastes as it always does
interface ClipboardAttachments {
    fun read(): ClipboardPaste?
}
