package com.melanoxy.noteelus.data.local.domain.entities.note

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.ColumnTypeConverters
import com.melanoxy.noteelus.data.local.database.converters.InstantConverter
import com.melanoxy.noteelus.data.local.domain.entities.container.CONTAINER_ID_ALIAS_FK
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FOLDER_ID_ALIAS_FK
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.MEDIA_STORAGE_LOCAL
import com.melanoxy.noteelus.data.local.domain.model.NoteIcon
import com.melanoxy.noteelus.data.local.domain.model.NoteMediaStorage
import com.melanoxy.noteelus.data.local.domain.model.noteIconColorOf
import com.melanoxy.noteelus.data.local.domain.model.noteIconOf
import com.melanoxy.noteelus.data.local.domain.model.noteMediaStorageOf
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid

const val NOTE_TABLE_NAME = "note"
const val NOTE_ID_ALIAS_FK = "noteId"

@Entity(tableName = NOTE_TABLE_NAME,
    foreignKeys = [
        ForeignKey(
            entity = FolderEntity::class,
            parentColumns = ["id"],
            childColumns = [FOLDER_ID_ALIAS_FK],
            onDelete = ForeignKey.CASCADE // we want note(s) be deleted with folder if needed
        ),
        ForeignKey(
            entity = ContainerEntity::class,
            parentColumns = ["id"],
            childColumns = [CONTAINER_ID_ALIAS_FK],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["uuid"], unique = true)],
)
@ColumnTypeConverters(
    InstantConverter::class
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    // Exactly one parent: a folder, or a container directly. A note in a folder never names the
    // folder's container, so a folder moved to another container moves no note row
    @ColumnInfo(index = true)
    val folderId: Long?,
    val title: String,
    val content: String,
    val creationInstant: Instant = Clock.System.now(),
    val updatedInstant: Instant = Clock.System.now(),
    val uuid: String = Uuid.random().toString(), // identifies the note across devices, ids stay local
    val deletedAt: Instant? = null,
    // On this device only, like the whole database: neither goes to Drive, and neither changes
    // updatedInstant, which sync reads as an edit
    @ColumnInfo(defaultValue = "0")
    val position: Int = 0, // the manual order in its folder, or among its container's direct notes
    @ColumnInfo(defaultValue = "0")
    val isFavorite: Boolean = false,
    @ColumnInfo(index = true)
    val containerId: Long? = null, // set only for a note directly in a container
    // In an encrypted container: the title and dates (the head) and the text (the body) sealed,
    // while title and content are "" and the dates 0. A database trigger refuses any other row
    // there. A copy the vault opened has sealedHead null; sealedBody is then HEAD_ONLY when only its
    // head was opened, so that it can never become the editor's text (encrypted-containers.md, §3)
    val sealedHead: ByteArray? = null,
    val sealedBody: ByteArray? = null,
    // Kept aside in clear by Drive until its container's first unlock here (lot K5)
    @ColumnInfo(defaultValue = "0")
    val waitsForSeal: Boolean = false,
    // Per-note attachment storage policy synced across devices via Drive: LOCAL or ONLINE_ONLY.
    @ColumnInfo(defaultValue = "LOCAL")
    val mediaStorage: String = MEDIA_STORAGE_LOCAL,
    // Per-note custom icon & optional accent colour tint, synced via Drive & sealed in NoteHead.
    val icon: String? = null,
    val iconColor: String? = null,
)

// The body of an opened copy whose text was not opened: the explorer's rows, the tabs. One shared
// instance, so that two such copies of one note compare equal
val HEAD_ONLY = ByteArray(0)

// A row as stored or a copy whose text was not opened: never a text to show or to save over
val NoteEntity.holdsItsText: Boolean get() = sealedHead == null && sealedBody == null

val NoteEntity.mediaStorageMode: NoteMediaStorage get() = noteMediaStorageOf(mediaStorage)

val NoteEntity.noteIcon: NoteIcon? get() = noteIconOf(icon)

val NoteEntity.noteIconColor: AccentColor? get() = noteIconColorOf(iconColor)