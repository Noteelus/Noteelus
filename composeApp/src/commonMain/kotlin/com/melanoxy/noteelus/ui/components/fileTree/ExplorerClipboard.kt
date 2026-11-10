package com.melanoxy.noteelus.ui.components.fileTree

// How much of a cut row shows until Coller moves it
const val CUT_ROW_ALPHA = 0.4f

// What Copier or Couper remembered, for this run of the app only: not the system clipboard
data class ExplorerClipboard(
    val element: ExplorerElement,
    val isCut: Boolean,
)

// A note and a folder can share an id, so the kind is compared too. A cut folder fades its notes
fun ExplorerClipboard?.fades(element: ExplorerElement): Boolean {
    if (this == null || !isCut) return false
    return when (val cut = this.element) {
        is FolderElement -> element.folderEntity.id == cut.id
        is NoteElement -> element is NoteElement && element.id == cut.id
        else -> false
    }
}
