package com.melanoxy.noteelus.feature.shell.explorer

// How much of a cut row shows until Coller moves it
const val CUT_ROW_ALPHA = 0.4f

// What Copier or Couper remembered, for this run of the app only: not the system clipboard. Several
// rows when several were selected, in the order the rows showed
data class ExplorerClipboard(
    val elements: List<ExplorerElement>,
    val isCut: Boolean,
) {
    constructor(element: ExplorerElement, isCut: Boolean) : this(listOf(element), isCut)

    val element: ExplorerElement get() = elements.first()
}

// Rows are told by their key, which names their kind: a note, a folder and a container can share
// an id. A cut folder fades its notes, a cut container all it holds
fun ExplorerClipboard?.fades(element: ExplorerElement): Boolean {
    if (this == null || !isCut) return false
    return elements.any { cut ->
        element.key == cut.key || when (cut) {
            is ContainerElement -> element.container?.id == cut.id
            is FolderElement -> element is NoteElement && element.folderEntity?.id == cut.id
            is NoteElement -> false
        }
    }
}
