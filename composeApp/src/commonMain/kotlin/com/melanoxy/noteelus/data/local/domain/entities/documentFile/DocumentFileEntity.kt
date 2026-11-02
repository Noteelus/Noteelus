package com.melanoxy.noteelus.data.local.domain.entities.documentFile

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.ColumnTypeConverters
import com.melanoxy.noteelus.data.local.database.converters.ColorConverter
import com.melanoxy.noteelus.data.local.database.converters.InstantConverter
import kotlin.time.Clock
import kotlin.time.Instant

const val DOCUMENT_FILE_TABLE_NAME = "documentFile"
const val DOCUMENT_FILE_ID_ALIAS_FK = "documentFileId"

@Entity(tableName =  DOCUMENT_FILE_TABLE_NAME)
@ColumnTypeConverters(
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