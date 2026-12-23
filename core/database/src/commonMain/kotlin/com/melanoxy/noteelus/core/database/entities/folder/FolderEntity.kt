package com.melanoxy.noteelus.data.local.domain.entities.folder

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.ColumnTypeConverters
import com.melanoxy.noteelus.data.local.database.converters.InstantConverter
import com.melanoxy.noteelus.data.local.domain.entities.container.CONTAINER_ID_ALIAS_FK
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.SPACE_ID_ALIAS_FK
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid

const val FOLDER_TABLE_NAME = "folder"
const val FOLDER_ID_ALIAS_FK = "folderId"

// At a Space root, or in one container. Rows are only ever soft deleted while they hold a note, so the
// CASCADE never takes a note that is still wanted
@Entity(tableName =  FOLDER_TABLE_NAME,
    foreignKeys = [
        ForeignKey(
            entity = ContainerEntity::class,
            parentColumns = ["id"],
            childColumns = [CONTAINER_ID_ALIAS_FK],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = SpaceEntity::class,
            parentColumns = ["id"],
            childColumns = [SPACE_ID_ALIAS_FK],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["uuid"], unique = true),
        Index(value = [CONTAINER_ID_ALIAS_FK]),
        Index(value = [SPACE_ID_ALIAS_FK]),
    ],
)
@ColumnTypeConverters(
    InstantConverter::class
)
data class FolderEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val updatedInstant: Instant = Clock.System.now(),
    val uuid: String = Uuid.random().toString(), // identifies the folder across devices, ids stay local
    val deletedAt: Instant? = null,
    @ColumnInfo(defaultValue = "0")
    val creationInstant: Instant = Clock.System.now(), // what the Date sort reads
    @ColumnInfo(defaultValue = "0")
    val position: Int = 0, // the manual order among the folders of its level, on this device only
    val containerId: Long? = null, // null at the Space root
    // In an encrypted container: its name and creation date sealed, while name is "" and the dates
    // 0. A database trigger refuses any other row there (encrypted-containers.md, §3)
    val sealedHead: ByteArray? = null,
    // Kept aside in clear by Drive until its container's first unlock here, as a note can be (lot
    // K5): made here while the container was plain, it was not on Drive when another device
    // encrypted the container. Hidden, and sealed at that unlock
    @ColumnInfo(defaultValue = "0")
    val waitsForSeal: Boolean = false,
    // Owning Space when containerId is null (and kept null or synced when inside a container).
    val spaceId: Long? = null,
)
