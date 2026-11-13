package com.melanoxy.noteelus.data.local.domain.entities.drive

import androidx.room3.Entity
import androidx.room3.PrimaryKey

// What Google Drive sync remembers, in tables of their own keyed by uuid with no foreign key: a
// note deleted for good here loses its row, and the sync row left behind is what tells sync to
// delete it on Drive too. Times are epoch milliseconds

// A note as it was at its last sync, on both sides at once. A side that differs from it changed
@Entity(tableName = "noteSync")
data class NoteSyncEntity(
    @PrimaryKey
    val uuid: String,
    val fileId: String, // the note's file on Drive
    val revision: String, // its content revision on Drive: another one means the text changed there
    val title: String,
    val content: String,
    val folderUuid: String, // the Drive folder it is in: its folder's uuid, or its container's
    val deleted: Boolean, // in the Corbeille
    val version: String = "", // its file's Drive `version` then, empty when not known: any change there, its title too
)

// The revision of a note's row that keeps only its file on Drive, not what it held: a note moved
// into an encrypted container and out again before Drive saw it go in. Its row went with the move in
// (it held its text in clear); its file is its own all the same. The plain pass reads such a row as
// none (both sides compared), and a move in again finds the file it has to take in and delete
const val NOTE_SYNC_UNKNOWN_BASE = "?"

// The same for a folder moved in and out again before Drive saw it go in: the name of a row that
// keeps only its Drive folder. No folder is named so (the explorer refuses an empty name, and this is
// not one a keyboard types)
const val FOLDER_SYNC_UNKNOWN_BASE = "\u0000"

// A folder as it was at its last sync, the same way
@Entity(tableName = "folderSync")
data class FolderSyncEntity(
    @PrimaryKey
    val uuid: String,
    val fileId: String,
    val name: String,
    val deleted: Boolean,
    val containerUuid: String? = null, // null at the root
)

// A container as it was at its last sync, the same way
@Entity(tableName = "containerSync")
data class ContainerSyncEntity(
    @PrimaryKey
    val uuid: String,
    val fileId: String,
    val name: String,
    val color: String,
    val deleted: Boolean,
)

// A note changed on both sides since its last sync. Both texts are kept here, and sync leaves the
// note alone until the owner chooses. The Drive side has no file when Drive deleted the note for good
@Entity(tableName = "driveConflict")
data class DriveConflictEntity(
    @PrimaryKey
    val noteUuid: String,
    val localTitle: String,
    val localText: String,
    val localDeleted: Boolean,
    val localMillis: Long,
    val driveFileId: String?,
    val driveRevision: String,
    val driveTitle: String,
    val driveText: String,
    val driveFolderUuid: String,
    val driveDeleted: Boolean,
    val driveMillis: Long?, // null when the file is gone, its time with it
    val mergingByHand: Boolean = false, // the merged text is in the note, its markers not all gone yet
)

// One row: the « Noteelus » folder the sync rows belong to. Another one means every sync row is stale
@Entity(tableName = "driveState")
data class DriveStateEntity(
    @PrimaryKey
    val id: Int = 1,
    val rootFolderId: String,
)
