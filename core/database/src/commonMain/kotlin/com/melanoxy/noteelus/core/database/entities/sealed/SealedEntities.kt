package com.melanoxy.noteelus.data.local.domain.entities.sealed

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity

// The tables of encrypted containers (docs/design/encrypted-containers.md, §3). Nothing in them
// is a text: the key file only wraps the container's key, the others hold ids, sums and sealed bytes

@Entity(
    tableName = "containerKey",
    primaryKeys = ["containerUuid"],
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
    val containerUuid: String,
    val keyFile: String,
    val driveKeyFile: String? = null,
)

// The kinds of a sealedSync row
const val SEALED_CONTAINER = "container"
const val SEALED_KEY = "key"
const val SEALED_FOLDER = "folder"
const val SEALED_NOTE = "note"

// What Drive holds of one sealed item, compared by its bytes, never by its text (lot K5)
@Entity(tableName = "sealedSync", primaryKeys = ["accountKey", "kind", "uuid"])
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
    @ColumnInfo(defaultValue = "")
    val accountKey: String = "",
)

// A sealed note changed on both sides, or a plain text that came for it
@Entity(tableName = "sealedConflict", primaryKeys = ["accountKey", "noteUuid"])
data class SealedConflictEntity(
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
    @ColumnInfo(defaultValue = "")
    val accountKey: String = "",
)

// The files of Drive to delete for good, so that a sync cut goes on where it was (lot K5)
@Entity(tableName = "driveDeleteForGood", primaryKeys = ["accountKey", "fileId"])
data class DriveDeleteForGoodEntity(
    val fileId: String,
    val containerUuid: String? = null,
    val uuid: String? = null,
    val kind: String? = null, // one of the DELETE_ kinds below
    val revision: String? = null,
    val bytesSha256: String? = null,
    val plainVersion: String? = null,
    @ColumnInfo(defaultValue = "")
    val accountKey: String = "",
)

const val DELETE_PLAIN_NOTE = "note"
const val DELETE_PLAIN_FOLDER = "folder"
const val DELETE_SEALED = "sealed"
const val DELETE_CONTAINER = "container"
const val DELETE_CROSSED = "crossed"
