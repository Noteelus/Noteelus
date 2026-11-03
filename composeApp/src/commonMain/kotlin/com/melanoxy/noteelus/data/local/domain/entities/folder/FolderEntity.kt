package com.melanoxy.noteelus.data.local.domain.entities.folder

import androidx.compose.ui.graphics.Color
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.ColumnTypeConverters
import com.melanoxy.noteelus.data.local.database.converters.ColorConverter
import com.melanoxy.noteelus.data.local.database.converters.InstantConverter
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid

const val FOLDER_TABLE_NAME = "folder"
const val FOLDER_ID_ALIAS_FK = "folderId"

@Entity(tableName =  FOLDER_TABLE_NAME,
    indices = [Index(value = ["uuid"], unique = true)],
)
@ColumnTypeConverters(
    ColorConverter::class,
    InstantConverter::class
)
data class FolderEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val color: Color = Color.Unspecified,
    val updatedInstant: Instant = Clock.System.now(),
    val uuid: String = Uuid.random().toString(), // identifies the folder across devices, ids stay local
    val deletedAt: Instant? = null,
)