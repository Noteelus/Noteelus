package com.melanoxy.noteelus.core.database.entities.comic

import androidx.room3.Entity
import androidx.room3.PrimaryKey

@Entity(tableName = "comic_reading_state")
data class ComicReadingStateEntity(
    @PrimaryKey val storedName: String,
    val currentPage: Int = 0,
    val pageCount: Int = 0,
    val isRead: Boolean = false,
    val lastReadAt: Long = 0L,
    val bookmarksJson: String = "[]",
    val isComicPdf: Boolean = false,
    val titleOverride: String? = null,
    val seriesOverride: String? = null,
    val issueNumberOverride: String? = null,
    val readingDirectionOverride: String? = null, // "LTR", "RTL", or null (auto)
    val doublePageOffsetOverride: Int? = null,
    val isFavorite: Boolean = false,
    val summaryOverride: String? = null,
    val writerOverride: String? = null,
    val pencillerOverride: String? = null,
    val publisherOverride: String? = null,
    val yearOverride: Int? = null,
    val genreOverride: String? = null,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)
