package com.melanoxy.noteelus.data.local.domain.entities.container

import androidx.room3.ColumnInfo
import androidx.room3.ColumnTypeConverters
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import com.melanoxy.noteelus.data.local.database.converters.InstantConverter
import com.melanoxy.noteelus.data.local.domain.entities.space.SPACE_ID_ALIAS_FK
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid

const val CONTAINER_TABLE_NAME = "container"
const val CONTAINER_ID_ALIAS_FK = "containerId"

// The level above folders: it holds folders, and notes directly. It never holds another container
@Entity(
    tableName = CONTAINER_TABLE_NAME,
    foreignKeys = [
        ForeignKey(
            entity = SpaceEntity::class,
            parentColumns = ["id"],
            childColumns = [SPACE_ID_ALIAS_FK],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["uuid"], unique = true), Index(value = [SPACE_ID_ALIAS_FK])],
)
@ColumnTypeConverters(InstantConverter::class)
data class ContainerEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val color: ContainerColor = ContainerColor.Grey,
    val updatedInstant: Instant = Clock.System.now(),
    val uuid: String = Uuid.random().toString(), // identifies the container across devices, ids stay local
    val deletedAt: Instant? = null,
    val creationInstant: Instant = Clock.System.now(), // what the Date sort reads
    val position: Int = 0, // the manual order among the containers, on this device only
    // Its folders and notes are sealed (docs/design/encrypted-containers.md, §3). Its own row stays
    // in clear: only its name and its padlock show while it is locked
    @ColumnInfo(defaultValue = "0")
    val isEncrypted: Boolean = false,
    // A dedicated password-manager container ("Trousseau"): always encrypted (isEncrypted = true),
    // holds structured KeychainEntry JSON payloads rather than freeform Markdown notes.
    @ColumnInfo(defaultValue = "0")
    val isKeychain: Boolean = false,
    // Owning Space (null attaches to the default Space when created in isolated unit tests).
    val spaceId: Long? = null,
)
