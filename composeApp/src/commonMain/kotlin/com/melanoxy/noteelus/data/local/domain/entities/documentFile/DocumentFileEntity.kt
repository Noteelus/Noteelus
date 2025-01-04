package com.melanoxy.noteelus.data.local.domain.entities.documentFile

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverters
import com.melanoxy.noteelus.data.local.database.converters.ColorConverter
import com.melanoxy.noteelus.data.local.database.converters.InstantConverter
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

const val DOCUMENT_FILE_TABLE_NAME = "documentFile"
const val DOCUMENT_FILE_ID_ALIAS_FK = "documentFileId"

@Entity(tableName =  DOCUMENT_FILE_TABLE_NAME)
@TypeConverters(
    InstantConverter::class
)
data class DocumentFileEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val filePath : String,
    val fileName: String,
    val fileExtension: String,
    val fileSize: Long?,
    val fileDescription: String? = null,
    val uploadedInstant: Instant = Clock.System.now(),
)