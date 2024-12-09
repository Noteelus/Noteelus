package com.melanoxy.noteelus.data.local.domain.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import androidx.room.TypeConverters
import com.melanoxy.noteelus.data.local.database.converters.InstantConverter
import com.melanoxy.noteelus.data.local.domain.entities.note.NOTE_ID_ALIAS_FK
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

const val HOOK_TABLE_NAME = "hook"
const val HOOK_ID_ALIAS_FK = "hookId"

@Entity(tableName = HOOK_TABLE_NAME,
    foreignKeys = [
        ForeignKey(
            entity = NoteEntity::class,
            parentColumns = ["id"],
            childColumns = [NOTE_ID_ALIAS_FK],
            onDelete = ForeignKey.CASCADE // we want hook(s) be deleted with note if needed
        ),
    ],
)
@TypeConverters(
    InstantConverter::class
)
data class HookEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(index = true)
    val noteId: Long, // foreign key
    val name: String,
    val position: String,
    val updatedInstant: Instant = Clock.System.now(),
)