package com.melanoxy.noteelus.data.local.database.converters

import androidx.room3.ColumnTypeConverter
import com.melanoxy.noteelus.core.common.Platform
import kotlinx.serialization.json.Json

// Type converters
class PlatformConverter {
    private val json = Json

    @ColumnTypeConverter
    fun fromPlatform(platform: Platform): String {
        return json.encodeToString(Platform.serializer(), platform)
    }

    @ColumnTypeConverter
    fun toPlatform(platformString: String): Platform {
        val data = json.decodeFromString(Platform.serializer(), platformString)
        return data

    }
}