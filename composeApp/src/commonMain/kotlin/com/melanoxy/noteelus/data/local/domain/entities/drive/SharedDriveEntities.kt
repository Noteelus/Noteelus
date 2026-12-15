package com.melanoxy.noteelus.data.local.domain.entities.drive

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

const val SHARED_KIND_NOTE = "note"
const val SHARED_KIND_FOLDER = "folder"
const val SHARED_KIND_CONTAINER = "container"

const val SHARED_MODE_READ_ONLY = "read_only"
const val SHARED_MODE_READ_WRITE = "read_write"
const val SHARED_MODE_UNIVERSAL = "universal"

// An item (note, folder, or container) owned by this user and shared publicly on Google Drive via a manifest.
@Entity(tableName = "sharedOut", primaryKeys = ["accountKey", "itemKind", "itemUuid"])
data class SharedOutEntity(
    val accountKey: String = "",
    val itemKind: String, // SHARED_KIND_NOTE | SHARED_KIND_FOLDER | SHARED_KIND_CONTAINER
    val itemUuid: String,
    val driveFileId: String,
    val manifestFileId: String,
    val shareUrl: String,
    val sharedAttachmentIdsCsv: String = "",
    val sharedAtMillis: Long,
    @ColumnInfo(defaultValue = "'read_only'")
    val accessMode: String = SHARED_MODE_READ_ONLY,
    @ColumnInfo(defaultValue = "''")
    val collaboratorManifestIdsCsv: String = "",
)

// A public Google Drive manifest (or standalone file) connected in « Partagés avec moi ».
@Entity(
    tableName = "sharedLink",
    indices = [Index(value = ["manifestFileId"], unique = true)],
)
data class SharedLinkEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val manifestFileId: String,
    val kind: String, // SHARED_KIND_NOTE | SHARED_KIND_FOLDER | SHARED_KIND_CONTAINER
    val title: String,
    val ownerEmail: String? = null,
    val localContainerId: Long? = null,
    val localFolderId: Long? = null,
    val localNoteId: Long? = null,
    val lastSyncedAtMillis: Long? = null,
    val lastError: String? = null,
    @ColumnInfo(defaultValue = "'read_only'")
    val accessMode: String = SHARED_MODE_READ_ONLY,
    val contributorManifestFileId: String? = null,
)

// Baseline per remote item inside a connected SharedLinkEntity for incremental updates and 3-way auto-merge.
@Entity(tableName = "sharedRemoteItem", primaryKeys = ["sharedLinkId", "remoteKey"])
data class SharedRemoteItemEntity(
    val sharedLinkId: Long,
    val remoteKey: String,
    val kind: String, // SHARED_KIND_NOTE | SHARED_KIND_FOLDER
    val localId: Long,
    val title: String,
    val revision: String = "",
    val updatedAtMillis: Long = 0L,
    @ColumnInfo(defaultValue = "''")
    val baseContentMd5: String = "",
    @ColumnInfo(defaultValue = "''")
    val baseContent: String = "",
)
