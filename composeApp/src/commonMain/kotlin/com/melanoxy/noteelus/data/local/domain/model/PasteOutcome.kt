package com.melanoxy.noteelus.data.local.domain.model

// What Coller did in the explorer, so that the explorer can say it in a sentence
enum class PasteOutcome {
    Pasted,
    AlreadyThere, // a cut item pasted where it already is: nothing changed
    SourceGone, // the item remembered was deleted since, or is in the Corbeille
    TargetGone, // the folder to paste into was deleted since
    // A copy of an encrypted container itself, which is not made (§5): nothing changed
    Encrypted,
    // Across the border (lot K4): a container it needs was locked meanwhile, nothing changed
    Locked,
    // Across the border: a note going into an encrypted container has a Drive conflict to settle
    // first (its rows hold both texts in clear), nothing changed
    ConflictsFirst,
    // Across the border: a note or a file of it does not open (damaged), nothing changed
    Damaged,
    // Across the border: a file could not be written where it goes (a full disk), nothing changed
    NoRoom,
    // Across the border: a sealed file is online-only and not yet present on this device
    FilesNotLocal,
    // Across the border: a row leaves an encrypted container without its password typed for this
    // action (the owner's decision of 14 November), nothing changed
    PasswordFirst,
    // Trying to move/copy a regular note into a Keychain container or vice versa
    KeychainBoundary,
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
