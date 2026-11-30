package com.melanoxy.noteelus.data.local.domain.entities.drive

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

const val SHARED_KIND_NOTE = "note"
const val SHARED_KIND_FOLDER = "folder"
const val SHARED_KIND_CONTAINER = "container"

const val SHARED_ROLE_READER = "reader"
const val SHARED_ROLE_WRITER = "writer"

// An item (note, folder, or container) owned by this user and shared publicly on Google Drive.
@Entity(tableName = "sharedOut", primaryKeys = ["accountKey", "itemKind", "itemUuid"])
data class SharedOutEntity(
    val accountKey: String = "",
    val itemKind: String, // SHARED_KIND_NOTE | SHARED_KIND_FOLDER | SHARED_KIND_CONTAINER
    val itemUuid: String,
    val driveFileId: String,
    val role: String, // SHARED_ROLE_READER | SHARED_ROLE_WRITER
    val shareUrl: String,
    val sharedAtMillis: Long,
)

// A Google Drive note, folder, or container shared by someone else and connected in « Partagés avec moi ».
@Entity(
    tableName = "sharedLink",
    indices = [Index(value = ["driveFileId"], unique = true)],
)
data class SharedLinkEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val driveFileId: String,
    val kind: String, // SHARED_KIND_NOTE | SHARED_KIND_FOLDER | SHARED_KIND_CONTAINER
    val title: String,
    val ownerEmail: String? = null,
    val canEdit: Boolean = false,
    @ColumnInfo(defaultValue = "")
    val accountKey: String = "",
    val localContainerId: Long? = null,
    val localFolderId: Long? = null,
    val localNoteId: Long? = null,
    val lastSyncedAtMillis: Long? = null,
    val lastError: String? = null,
)

// 3-way sync baseline per remote item inside a connected SharedLinkEntity.
@Entity(tableName = "sharedRemoteItem", primaryKeys = ["sharedLinkId", "driveFileId"])
data class SharedRemoteItemEntity(
    val sharedLinkId: Long,
    val driveFileId: String,
    val kind: String, // SHARED_KIND_NOTE | SHARED_KIND_FOLDER | SHARED_KIND_CONTAINER
    val localId: Long,
    val parentFileId: String? = null,
    val title: String,
    val content: String = "",
    val revision: String = "",
    val version: String = "",
    val deleted: Boolean = false,
)
