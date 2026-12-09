package com.melanoxy.noteelus.data.local.domain.model

import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity

// A row of Coller or of a drop of the explorer, as the data knows it
sealed interface PastedRow {
    val id: Long

    data class Note(override val id: Long) : PastedRow
    data class Folder(override val id: Long) : PastedRow
    data class Container(override val id: Long) : PastedRow
}

// Coller or a drop of several rows, taken as one action: the notes go to notePlace, the folders to
// the container folderLevel (null: the root), a container beside the others. beside: a drop between
// two rows, the first lands beside that neighbour and each next one after the one before
data class RowsPaste(
    val rows: List<PastedRow>,
    val isCut: Boolean,
    val notePlace: NotePlace?,
    val folderLevel: Long?,
    val beside: ExplorerNeighbour? = null,
    val targetSpaceId: Long? = null,
)

// What a paste or a drop would do at the border of the encrypted containers (docs/design/encrypted-
// containers.md, §5), so that the explorer asks what it must before anything moves
sealed interface BorderCrossing {
    // No row crosses it: the paste of before K4, row after row
    data object None : BorderCrossing

    // A container it needs is locked, the target or the one a row comes from: its password first
    data class Locked(val container: ContainerEntity) : BorderCrossing

    // Rows cross it, all in one transaction. leaving: the notes that will no longer be encrypted, out
    // of notes carried in all (« 2 des 5 notes sortent de « Coffre » »); from: the encrypted container
    // the first of them leaves, null when none leaves. exits: each encrypted container a row leaves,
    // to a plain place or into another one, whose password is asked first (the owner's decision of
    // 14 November), in the order of the rows
    data class Crosses(val leaving: Int, val notes: Int, val from: ContainerEntity?, val exits: List<BorderExit> = emptyList()) : BorderCrossing

    // Blocked before asking for any password (e.g. mixing regular notes and Keychain entries)
    data class Refused(val outcome: PasteOutcome) : BorderCrossing
}

// An encrypted container that rows leave: the notes that leave it (0 for an empty folder, whose name
// leaves it all the same), and the encrypted container they go into, null for a plain place
data class BorderExit(val from: ContainerEntity, val notes: Int, val into: ContainerEntity?)
