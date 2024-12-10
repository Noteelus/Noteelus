package com.melanoxy.noteelus.data.local.domain.entities.note

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import androidx.room.TypeConverters
import com.melanoxy.noteelus.data.local.database.converters.InstantConverter
import com.melanoxy.noteelus.data.local.domain.entities.folder.FOLDER_ID_ALIAS_FK
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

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
)
@TypeConverters(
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
)