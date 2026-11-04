package com.melanoxy.noteelus.data.local.domain.entities.note

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.ColumnTypeConverters
import com.melanoxy.noteelus.data.local.database.converters.InstantConverter
import com.melanoxy.noteelus.data.local.domain.entities.folder.FOLDER_ID_ALIAS_FK
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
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
    ],
    indices = [Index(value = ["uuid"], unique = true)],
)
@ColumnTypeConverters(
    InstantConverter::class
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(index = true)
    val folderId: Long, // foreign key
    val title: String,
    val content: String,
    val creationInstant: Instant = Clock.System.now(),
    val updatedInstant: Instant = Clock.System.now(),
    val uuid: String = Uuid.random().toString(), // identifies the note across devices, ids stay local
    val deletedAt: Instant? = null,
    // On this device only, like the whole database: neither goes to Drive, and neither changes
    // updatedInstant, which sync reads as an edit. The defaults are those of the migration to v3
    @ColumnInfo(defaultValue = "0")
    val position: Int = 0, // the manual order in its folder
    @ColumnInfo(defaultValue = "0")
    val isFavorite: Boolean = false,
)