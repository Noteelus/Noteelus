package com.melanoxy.noteelus.data.local.domain.entities.sealed

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.PrimaryKey
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity

// The tables of encrypted containers (docs/design/encrypted-containers.md, §3). Nothing in them
// is a text: the key file only wraps the container's key, the others hold ids, sums and sealed bytes

// A container's key file. It goes with the container's row deleted for good, never before: the
// last row of the container, deleted or not, still needs it to open.
// driveKeyFile: a key file Drive brought that differs from this one and has not opened here yet
// (the password changed on another device). It replaces keyFile only once it opens here (the rule
// of the review of K1); until then both are kept and the unlock tries the newer first
@Entity(
    tableName = "containerKey",
    foreignKeys = [
        ForeignKey(
            entity = ContainerEntity::class,
            parentColumns = ["uuid"],
            childColumns = ["containerUuid"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ContainerKeyEntity(
    @PrimaryKey
    val containerUuid: String,
    val keyFile: String,
    val driveKeyFile: String? = null,
)

// The kinds of a sealedSync row
const val SEALED_CONTAINER = "container"
const val SEALED_KEY = "key"
const val SEALED_FOLDER = "folder"
const val SEALED_NOTE = "note"

// What Drive holds of one sealed item, compared by its bytes, never by its text (lot K5): here the
// SHA-256 of its sealed bytes, its parent and whether it is deleted; on Drive its revision, parent
// and trash, as they were at the last sync. One row per kind and uuid: the key file has its
// container's uuid.
//
// isOldPlainFile: the base is still a plain file of before the encryption, fileId and revision
// being that file's. For a note, bytesSha256 is then the SHA-256 of the sealed bytes the encryption
// wrote, and only when they held the very text of that plain file: a plain edit made there since
// is then a clean edit (lot K5, « Decided while building K5 »).
//
// The container's row: fileId is its Drive folder, name, color and deleted the base of its clear
// parts. isOldPlainFile is true while that folder is still a plain container on Drive (the turn to
// sealed-container to make). For a container plain here, the row means the reverse: its folder on
// Drive is still sealed, the removal of its encryption to finish there
@Entity(tableName = "sealedSync", primaryKeys = ["kind", "uuid"])
data class SealedSyncEntity(
    val uuid: String,
    val kind: String, // note, folder, container, key
    val containerUuid: String,
    val parentUuid: String? = null, // a note's folder, null directly in its container
    val fileId: String? = null,
    val revision: String? = null,
    val bytesSha256: String? = null, // of the bytes last synced
    val deleted: Boolean = false,
    val isOldPlainFile: Boolean = false,
    val name: String? = null, // a container's
    val color: String? = null, // a container's
    val plainVersion: String? = null, // an old plain note's: its file's Drive `version` at its last sync
)

// A sealed note changed on both sides, or a plain text that came for it: only sealed bytes, never a
// text (lot K5). It waits for its container to be open, then both sides are opened in memory.
// their*: the other side, sealed under the container's key. drive*: what the note's sync row
// becomes once the owner chose, so that the side kept is the only change left: Drive's sealed file
// as it is now. plainBase: the other side is a sealed twin Drive held while this device kept the
// note aside in clear (it held the container in clear): settled at the unlock against that plain
// base, which its noteSync row keeps until then
@Entity(tableName = "sealedConflict")
data class SealedConflictEntity(
    @PrimaryKey
    val noteUuid: String,
    val containerUuid: String,
    val driveFileId: String?,
    val driveRevision: String?,
    val driveSha256: String?,
    val driveParentUuid: String?,
    val driveDeleted: Boolean,
    val theirHead: ByteArray,
    val theirBody: ByteArray,
    val theirParentUuid: String?,
    val theirDeleted: Boolean,
    @ColumnInfo(defaultValue = "0")
    val mergingByHand: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val plainBase: Boolean = false,
)

// The files of Drive to delete for good, so that a sync cut goes on where it was (lot K5). Those of
// a container wait for its folder's turn: no device ever sees it without its notes. revision: a
// plain note's as it was last synced; another one means a device edited it in clear since, and its
// text is taken in before the file goes. bytesSha256: see SealedSyncEntity.isOldPlainFile
@Entity(tableName = "driveDeleteForGood")
data class DriveDeleteForGoodEntity(
    @PrimaryKey
    val fileId: String,
    val containerUuid: String? = null,
    val uuid: String? = null,
    val kind: String? = null, // one of the DELETE_ kinds below
    val revision: String? = null,
    val bytesSha256: String? = null,
    // A plain note's Drive `version` as last synced: deleted unopened only at that very version
    val plainVersion: String? = null,
)

// What a file to delete for good is: an old plain note or folder of an encryption or of a move into
// an encrypted container, a sealed item of a removed encryption, a container's whole folder, the
// sealed file a note or folder left behind when it moved out of its encrypted container (containerUuid
// the one it left; it goes once the new side is up on Drive)
const val DELETE_PLAIN_NOTE = "note"
const val DELETE_PLAIN_FOLDER = "folder"
const val DELETE_SEALED = "sealed"
const val DELETE_CONTAINER = "container"
const val DELETE_CROSSED = "crossed"
