package com.melanoxy.noteelus.core.database.entities.comic

import androidx.room3.Entity

@Entity(
    tableName = "comic_reading_activity",
    primaryKeys = ["dateIso", "deviceId"],
)
data class ComicReadingActivityEntity(
    val dateIso: String,
    val deviceId: String,
    val pagesRead: Int = 0,
    val volumesFinished: Int = 0,
    val updatedAt: Long = 0L,
)
