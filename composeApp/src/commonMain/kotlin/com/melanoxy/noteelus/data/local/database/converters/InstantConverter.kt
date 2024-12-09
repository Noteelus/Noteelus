package com.melanoxy.noteelus.data.local.database.converters

import androidx.room.TypeConverter
import kotlinx.datetime.Instant

class InstantConverter {
    @TypeConverter
    fun fromTimestamp(instant: Instant): Long {
        return instant.toEpochMilliseconds()
    }

    @TypeConverter
    fun toTimestamp(value: Long): Instant {
        return Instant.fromEpochMilliseconds(value)
    }
}