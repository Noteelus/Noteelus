package com.melanoxy.noteelus.data.local.domain.entities.space

import androidx.room3.ColumnInfo
import androidx.room3.ColumnTypeConverters
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import com.melanoxy.noteelus.data.local.database.converters.InstantConverter
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid

const val SPACE_TABLE_NAME = "space"
const val SPACE_ID_ALIAS_FK = "spaceId"

// Fixed UUID for the default Space created on fresh install or migrated from schema v10,
// so two devices migrating or running demo notes independently map to one Space on Drive.
const val DEFAULT_SPACE_UUID = "00000000-0000-4000-8000-000000000001"

// Internal sentinel Space holding materialized read-only « Partagés avec moi » items.
// Excluded from user Space lists and from personal Google Drive sync.
const val SHARED_WITH_ME_SPACE_UUID = "00000000-0000-4000-8000-000000000002"
const val SHARED_WITH_ME_ACCOUNT_SENTINEL = "__shared_with_me__"
const val LAN_SPACE_ACCOUNT_SENTINEL = "__lan_space__"

val SpaceEntity.isLanSpace: Boolean
    get() = driveAccountEmail == LAN_SPACE_ACCOUNT_SENTINEL

val SpaceEntity.displayDriveAccountEmail: String?
    get() = driveAccountEmail?.takeUnless {
        it == LAN_SPACE_ACCOUNT_SENTINEL || it == SHARED_WITH_ME_ACCOUNT_SENTINEL
    }

val SpaceEntity.syncUuid: String
    get() = remoteUuid ?: uuid

// Top level of the hierarchy above containers and root folders (docs/design/spaces.md).
// accentColor == null inherits Réglages > Apparence > Couleur d'accent.
// driveAccountEmail == null inherits the main Google Drive account from Réglages > Google Drive.
@Entity(
    tableName = SPACE_TABLE_NAME,
    indices = [Index(value = ["uuid"], unique = true)],
)
@ColumnTypeConverters(InstantConverter::class)
data class SpaceEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val accentColor: AccentColor? = null,
    val driveAccountEmail: String? = null,
    val lastOpenNoteId: Long? = null,
    @ColumnInfo(defaultValue = "0")
    val position: Int = 0,
    val uuid: String = Uuid.random().toString(),
    @ColumnInfo(defaultValue = "NULL")
    val remoteUuid: String? = null,
    val creationInstant: Instant = Clock.System.now(),
    val updatedInstant: Instant = Clock.System.now(),
    val deletedAt: Instant? = null,
)
