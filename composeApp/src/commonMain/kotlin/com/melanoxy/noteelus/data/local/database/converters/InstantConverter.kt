package com.melanoxy.noteelus.data.local.database.converters

import androidx.room3.ColumnTypeConverter
import kotlin.time.Instant

class InstantConverter {
    @ColumnTypeConverter
    fun fromTimestamp(instant: Instant): Long {
        return instant.toEpochMilliseconds()
    }

    @ColumnTypeConverter
    fun toTimestamp(value: Long): Instant {
        return Instant.fromEpochMilliseconds(value)
    }
}