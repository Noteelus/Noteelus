package com.melanoxy.noteelus.data.local.database.converters

import androidx.room.TypeConverter
import com.melanoxy.noteelus.Platform
import kotlinx.serialization.json.Json

// Type converters
class PlatformConverter {
    private val json = Json

    @TypeConverter
    fun fromPlatform(platform: Platform): String {
        return json.encodeToString(Platform.serializer(), platform)
    }

    @TypeConverter
    fun toPlatform(platformString: String): Platform {
        val data = json.decodeFromString(Platform.serializer(), platformString)
        return data

    }
}