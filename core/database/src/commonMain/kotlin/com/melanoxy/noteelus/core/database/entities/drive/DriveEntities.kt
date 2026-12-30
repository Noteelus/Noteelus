package com.melanoxy.noteelus.core.database.entities.drive

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import com.melanoxy.noteelus.core.database.model.MEDIA_STORAGE_LOCAL

// What Google Drive sync remembers, in tables of their own keyed by accountKey + uuid with no foreign key:
// a note deleted for good here loses its row, and the sync row left behind is what tells sync to
// delete it on Drive too. Times are epoch milliseconds.
// accountKey is "" for the main Google account and the account's lowercase email for secondary accounts.

// A note as it was at its last sync, on both sides at once. A side that differs from it changed
@Entity(tableName = "noteSync", primaryKeys = ["accountKey", "uuid"])
data class NoteSyncEntity(
    val uuid: String,
    val fileId: String, // the note's file on Drive
    val revision: String, // its content revision on Drive: another one means the text changed there
    val title: String,
    val content: String,
    val folderUuid: String, // the Drive folder it is in: its folder's uuid, or its container's
    val deleted: Boolean, // in the Corbeille
    val version: String = "", // its file's Drive `version` then, empty when not known: any change there, its title too
    @ColumnInfo(defaultValue = "")
    val accountKey: String = "",
    @ColumnInfo(defaultValue = "LOCAL")
    val mediaStorage: String = MEDIA_STORAGE_LOCAL,
    val icon: String? = null,
    val iconColor: String? = null,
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
@Entity(tableName = "folderSync", primaryKeys = ["accountKey", "uuid"])
data class FolderSyncEntity(
    val uuid: String,
    val fileId: String,
    val name: String,
    val deleted: Boolean,
    val containerUuid: String? = null, // null at the Space root
    val spaceUuid: String? = null, // owning Space when containerUuid is null
    @ColumnInfo(defaultValue = "")
    val accountKey: String = "",
)

// A container as it was at its last sync, the same way
@Entity(tableName = "containerSync", primaryKeys = ["accountKey", "uuid"])
data class ContainerSyncEntity(
    val uuid: String,
    val fileId: String,
    val name: String,
    val color: String,
    val deleted: Boolean,
    val spaceUuid: String? = null,
    @ColumnInfo(defaultValue = "")
    val accountKey: String = "",
)

// A Space as it was at its last sync
@Entity(tableName = "spaceSync", primaryKeys = ["accountKey", "uuid"])
data class SpaceSyncEntity(
    val uuid: String,
    val fileId: String,
    val name: String,
    val color: String, // AccentColor.name or "Default"
    @ColumnInfo(defaultValue = "0")
    val position: Int = 0,
    val deleted: Boolean,
    @ColumnInfo(defaultValue = "")
    val accountKey: String = "",
)

// A note changed on both sides since its last sync. Both texts are kept here, and sync leaves the
// note alone until the owner chooses. The Drive side has no file when Drive deleted the note for good
@Entity(tableName = "driveConflict", primaryKeys = ["accountKey", "noteUuid"])
data class DriveConflictEntity(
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
    @ColumnInfo(defaultValue = "")
    val accountKey: String = "",
)

// The « Noteelus » root folder on Google Drive per accountKey, plus its persistent Drive Changes API
// token and cache markers. Another rootFolderId means every sync row for that account is stale
@Entity(tableName = "driveAccountRoot")
data class DriveAccountRootEntity(
    @PrimaryKey
    val accountKey: String,
    val rootFolderId: String,
    val changePageToken: String? = null,
    @ColumnInfo(defaultValue = "0")
    val lastFullSyncMillis: Long = 0L,
    @ColumnInfo(defaultValue = "0")
    val attachmentsCacheSeeded: Boolean = false,
    val accountEmail: String? = null,
)

// Cached Google Drive file metadata per accountKey so incremental syncs via Changes API only fetch
// deltas instead of re-listing every item and attachment on every pass. Holds metadata only
// (never plaintext note content or container keys).
@Entity(
    tableName = "driveRemoteFile",
    primaryKeys = ["accountKey", "fileId"],
    indices = [Index(value = ["accountKey", "kind"])],
)
data class DriveRemoteFileEntity(
    val accountKey: String,
    val fileId: String,
    val kind: String,
    val name: String,
    val parentsJson: String,
    val trashed: Boolean,
    val revision: String,
    val version: String,
    val md5Checksum: String,
    val modifiedMillis: Long,
    val createdMillis: Long,
    val appPropertiesJson: String,
    val size: Long? = null,
    val thumbnailLink: String? = null,
)

// Tracks the per-account `explorer-order.json` manifest synced to Google Drive so manual explorer
// ordering of Spaces, Containers, Folders, and Notes converges with a 3-way merge and 0 idle I/O.
@Entity(tableName = "explorerOrderSync")
data class ExplorerOrderSyncEntity(
    @PrimaryKey
    val accountKey: String = "",
    val fileId: String = "",
    val revision: String = "",
    val snapshotJson: String = "",
)
