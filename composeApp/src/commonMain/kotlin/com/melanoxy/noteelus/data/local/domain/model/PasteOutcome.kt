package com.melanoxy.noteelus.data.local.domain.model

// What Coller did in the explorer, so that the explorer can say it in a sentence
enum class PasteOutcome {
    Pasted,
    AlreadyThere, // a cut item pasted where it already is: nothing changed
    SourceGone, // the item remembered was deleted since, or is in the Corbeille
    TargetGone, // the folder to paste into was deleted since
    // Across the border of an encrypted container, or a copy of one: nothing changed. Lot K4 crosses it
    Encrypted,
}

// Where a row dragged between two rows of the explorer lands: just before or just after this row
// of its own kind, at that row's level. Named by its neighbour, not by a rank, so that a filter
// that hides rows, or the sort the drop freezes, cannot send it elsewhere
data class ExplorerNeighbour(val id: Long, val isAfter: Boolean)

// The ids in order with id put beside its neighbour, or null when the neighbour is not among them
internal fun List<Long>.withPlacedBeside(id: Long, neighbour: ExplorerNeighbour): List<Long>? {
    val others = filter { it != id }
    val anchor = others.indexOf(neighbour.id).takeIf { it >= 0 } ?: return null
    return others.toMutableList().apply { add(anchor + if (neighbour.isAfter) 1 else 0, id) }
}
