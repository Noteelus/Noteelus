package com.melanoxy.noteelus.data.local.domain.entities.folder

import androidx.compose.ui.graphics.Color
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverters
import com.melanoxy.noteelus.data.local.database.converters.ColorConverter
import com.melanoxy.noteelus.data.local.database.converters.InstantConverter
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

const val FOLDER_TABLE_NAME = "folder"
const val FOLDER_ID_ALIAS_FK = "folderId"

@Entity(tableName =  FOLDER_TABLE_NAME)
@TypeConverters(
    ColorConverter::class,
    InstantConverter::class
)
data class FolderEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val color: Color = Color.Unspecified,
    val updatedInstant: Instant = Clock.System.now(),
)