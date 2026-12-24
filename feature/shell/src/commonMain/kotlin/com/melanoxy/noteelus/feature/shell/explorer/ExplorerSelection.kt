package com.melanoxy.noteelus.feature.shell.explorer

import androidx.compose.runtime.Composable
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import com.melanoxy.noteelus.core.common.PlatformOs
import com.melanoxy.noteelus.core.database.model.ExplorerNeighbour
import com.melanoxy.noteelus.core.database.model.NotesTree
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.core.database.model.PastedRow
import com.melanoxy.noteelus.core.database.model.RowsPaste
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.core.common.getPlatform
import com.melanoxy.noteelus.core.common.isApple
import com.melanoxy.noteelus.core.designsystem.tree.node.BranchNode
import com.melanoxy.noteelus.core.designsystem.tree.node.Node
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.explorer_rows_containers
import com.melanoxy.noteelus.core.resources.explorer_rows_folders
import com.melanoxy.noteelus.core.resources.explorer_rows_items
import com.melanoxy.noteelus.core.resources.explorer_rows_notes
import org.jetbrains.compose.resources.PluralStringResource
import com.melanoxy.noteelus.core.common.getPluralString
import org.jetbrains.compose.resources.pluralStringResource

// Several rows of the explorer taken together (row « M » of the backlog). The selection is a set of
// row keys beside the highlight: empty, the explorer acts on the highlighted row as before; else on
// the rows of the set, as the rows show them

// Cmd on the Mac and an iPad, where Ctrl+click is a right click, Ctrl elsewhere
fun PointerKeyboardModifiers.isCommandPressed(): Boolean =
    if (getPlatform().platformOs.isApple) isMetaPressed else isCtrlPressed || isMetaPressed

fun KeyEvent.isCommandPressed(os: PlatformOs = getPlatform().platformOs): Boolean =
    if (os.isApple) isMetaPressed && !isCtrlPressed else isCtrlPressed || isMetaPressed

// Every row of the tree, each before what it holds
fun List<ExplorerElement>.allRows(): List<ExplorerElement> = flatMap { listOf(it) + it.children.orEmpty().allRows() }

// The rows of these keys in the order of the tree, a row left out when its container or folder is
// taken too: it goes wherever that one goes, and is counted once
fun selectedRowsOf(tree: NotesTree, keys: Set<String>): List<ExplorerElement> =
    selectedRowsOf(explorerElementsOf(tree), keys)

fun selectedRowsOf(elements: List<ExplorerElement>, keys: Set<String>): List<ExplorerElement> {
    if (keys.isEmpty()) return emptyList()
    return elements.allRows().filter { row ->
        row.key in keys && row.container?.id?.let(::containerKey) !in keys &&
            (row as? NoteElement)?.folderEntity?.id?.let(::folderKey) !in keys
    }
}

// Cmd+click: the row joins the selection or leaves it. The first one starts from the highlighted row
fun toggledSelection(keys: Set<String>, key: String, highlighted: String?): Set<String> {
    val start = if (keys.isEmpty()) setOfNotNull(highlighted) else keys
    return if (key in start) start - key else start + key
}

// Shift+click: the rows shown from the last one clicked to this one, both included
fun rangeSelection(nodes: List<Node<ExplorerElement>>, anchor: String?, key: String): Set<String> {
    val keys = nodes.map { it.content.key }
    val to = keys.indexOf(key)
    val from = anchor?.let(keys::indexOf)?.takeIf { it >= 0 } ?: to
    if (to < 0) return emptySet()
    return keys.subList(minOf(from, to), maxOf(from, to) + 1).toSet()
}

// Cmd+A: the rows of the open folder or container last clicked, or else every row shown beside the
// one last clicked, in its folder or container, or at the root
fun siblingSelection(nodes: List<Node<ExplorerElement>>, key: String?): Set<String> {
    val index = nodes.indexOfFirst { it.content.key == key }
    if (index < 0) return emptySet()
    val clicked = nodes[index]
    if (clicked is BranchNode && clicked.isExpanded) {
        val held = nodes.drop(index + 1).takeWhile { it.depth > clicked.depth }.filter { it.depth == clicked.depth + 1 }
        if (held.isNotEmpty()) return held.map { it.content.key }.toSet()
    }
    val depth = clicked.depth
    var first = index
    while (first > 0 && nodes[first - 1].depth >= depth) first--
    var last = index
    while (last < nodes.lastIndex && nodes[last + 1].depth >= depth) last++
    return (first..last).filter { nodes[it].depth == depth }.map { nodes[it].content.key }.toSet()
}

// What the rows can be told by in a word: all notes, all folders, all containers, or of mixed kinds
private fun List<ExplorerElement>.countWord(): PluralStringResource = when {
    all { it is NoteElement } -> Res.plurals.explorer_rows_notes
    all { it is FolderElement } -> Res.plurals.explorer_rows_folders
    all { it is ContainerElement } -> Res.plurals.explorer_rows_containers
    else -> Res.plurals.explorer_rows_items
}

// « 5 notes », « 3 éléments »
@Composable
fun explorerRowsCount(rows: List<ExplorerElement>): String = pluralStringResource(rows.countWord(), rows.size, rows.size)

suspend fun explorerRowsCountOf(rows: List<ExplorerElement>): String = getPluralString(rows.countWord(), rows.size, rows.size)

// ---- MOVES ----

// Whether every row can go into the target (null: the root's empty space), each kind where its kind
// may go, and one at least is not there already. One that cannot means none goes: never by halves
fun canTakeAll(target: ExplorerElement?, rows: List<ExplorerElement>): Boolean {
    if (rows.isEmpty() || rows.any { it.key == target?.key }) return false
    return if (target == null) {
        rows.all { it is FolderElement } && rows.any { it.canGoToTheRoot() }
    } else {
        rows.all { row ->
            when (row) {
                is NoteElement -> target is FolderElement || target is ContainerElement
                is FolderElement -> target is ContainerElement
                is ContainerElement -> false
            }
        } && rows.any { target.canTake(it) }
    }
}

// Between two rows, rows of one kind only: the line stands among the rows of that kind
fun canGoBesideAll(rows: List<ExplorerElement>): Boolean = rows.isNotEmpty() && rows.all { it::class == rows.first()::class }

// The rows moved where the drop shows, each through the call a single move makes, so each is one
// change for Drive as a single one is. Between two rows the first lands beside the neighbour, each
// next one after the one before, so they keep their order. The outcome is the first that was no
// move: a row gone, or the target gone; Pasted when each moved or was already there
suspend fun moveExplorerRows(repository: NoteRepository, rows: List<ExplorerElement>, drop: ExplorerDrop, copySuffix: String): PasteOutcome {
    val besideDrop = drop as? ExplorerDrop.Beside
    val into = (drop as? ExplorerDrop.Into)?.target
    if (besideDrop == null && !canTakeAll(into, rows)) return PasteOutcome.AlreadyThere
    if (besideDrop != null && !canGoBesideAll(rows)) return PasteOutcome.AlreadyThere
    var beside = besideDrop?.let { ExplorerNeighbour(it.neighbour.id, it.isAfter) }
    val neighbour = besideDrop?.neighbour
    var moved = false
    for (row in rows) {
        val outcome = when (row) {
            is ContainerElement -> if (beside == null) PasteOutcome.AlreadyThere
                else repository.pasteContainer(row.id, isCut = true, copySuffix, beside)
            is FolderElement -> repository.pasteFolder(row.id, isCut = true, copySuffix, neighbour?.container?.id ?: into?.folderLevel, beside)
            is NoteElement -> {
                val place = (neighbour ?: into)?.notePlace ?: return PasteOutcome.TargetGone
                repository.pasteNote(row.id, place, isCut = true, copySuffix, beside)
            }
        }
        when (outcome) {
            PasteOutcome.Pasted -> moved = true
            PasteOutcome.AlreadyThere -> Unit
            PasteOutcome.SourceGone, PasteOutcome.TargetGone, PasteOutcome.Encrypted, PasteOutcome.Locked, PasteOutcome.ConflictsFirst,
                PasteOutcome.Damaged, PasteOutcome.NoRoom, PasteOutcome.FilesNotLocal, PasteOutcome.PasswordFirst, PasteOutcome.KeychainBoundary -> return outcome
        }
        if (beside != null) beside = ExplorerNeighbour(row.id, isAfter = true)
    }
    return if (moved) PasteOutcome.Pasted else PasteOutcome.AlreadyThere
}

// The rows as the data knows them, for the border of the encrypted containers (lot K4)
fun ExplorerElement.pastedRow(): PastedRow = when (this) {
    is ContainerElement -> PastedRow.Container(id)
    is FolderElement -> PastedRow.Folder(id)
    is NoteElement -> PastedRow.Note(id)
}

// Coller of the rows remembered, onto the highlighted row: a note into its place, a folder at its level
fun explorerRowsPaste(rows: List<ExplorerElement>, target: ExplorerElement?, isCut: Boolean, targetSpaceId: Long? = null): RowsPaste =
    RowsPaste(rows.map { it.pastedRow() }, isCut, target?.notePlace, target?.folderLevel, targetSpaceId = targetSpaceId)

// A drag or Déplacer, as moveExplorerRows places them; null when the drop takes none of them
fun explorerRowsPaste(rows: List<ExplorerElement>, drop: ExplorerDrop): RowsPaste? {
    val besideDrop = drop as? ExplorerDrop.Beside
    val into = (drop as? ExplorerDrop.Into)?.target
    if (besideDrop == null && !canTakeAll(into, rows)) return null
    if (besideDrop != null && !canGoBesideAll(rows)) return null
    val neighbour = besideDrop?.neighbour
    return RowsPaste(
        rows = rows.map { it.pastedRow() },
        isCut = true,
        notePlace = (neighbour ?: into)?.notePlace,
        folderLevel = neighbour?.container?.id ?: into?.folderLevel,
        beside = besideDrop?.let { ExplorerNeighbour(it.neighbour.id, it.isAfter) },
    )
}
