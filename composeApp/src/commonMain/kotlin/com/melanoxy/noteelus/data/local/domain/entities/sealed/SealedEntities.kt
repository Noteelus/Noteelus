package com.melanoxy.noteelus.data.local.domain.entities.sealed

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.PrimaryKey
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity

// The tables of encrypted containers (docs/design/encrypted-containers.md, §3). Nothing in them
// is a text: the key file only wraps the container's key, the others hold ids and sums

// A container's key file. It goes with the container's row deleted for good, never before: the
// last row of the container, deleted or not, still needs it to open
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
)

// What Drive holds of one sealed item, compared by its bytes, never by its text (lot K5). The
// encryption writes one per item Drive had in clear, marked isOldPlainFile, so that its file can
// be deleted for good on Drive
@Entity(tableName = "sealedSync")
data class SealedSyncEntity(
    @PrimaryKey
    val uuid: String,
    val kind: String, // note, folder, file, key
    val containerUuid: String,
    val parentUuid: String? = null,
    val fileId: String? = null,
    val revision: String? = null,
    val bytesSha256: String? = null, // of the bytes last synced
    val deleted: Boolean = false,
    val isOldPlainFile: Boolean = false, // the base is still a plain file of before the encryption
)

// A sealed note changed on both sides: Drive's file and revision only, no text (lot K5)
@Entity(tableName = "sealedConflict")
data class SealedConflictEntity(
    @PrimaryKey
    val noteUuid: String,
    val driveFileId: String,
    val driveRevision: String,
)

// The plain files of Drive to delete for good, so that a sync cut goes on where it was (lot K5)
@Entity(tableName = "driveDeleteForGood")
data class DriveDeleteForGoodEntity(
    @PrimaryKey
    val fileId: String,
)
