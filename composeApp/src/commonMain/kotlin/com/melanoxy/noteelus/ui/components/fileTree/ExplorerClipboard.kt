package com.melanoxy.noteelus.ui.components.fileTree

// How much of a cut row shows until Coller moves it
const val CUT_ROW_ALPHA = 0.4f

// What Copier or Couper remembered, for this run of the app only: not the system clipboard
data class ExplorerClipboard(
    val element: ExplorerElement,
    val isCut: Boolean,
)

// Rows are told by their key, which names their kind: a note, a folder and a container can share
// an id. A cut folder fades its notes, a cut container all it holds
fun ExplorerClipboard?.fades(element: ExplorerElement): Boolean {
    if (this == null || !isCut) return false
    if (element.key == this.element.key) return true
    return when (val cut = this.element) {
        is ContainerElement -> element.container?.id == cut.id
        is FolderElement -> element is NoteElement && element.folderEntity?.id == cut.id
        is NoteElement -> false
    }
}
