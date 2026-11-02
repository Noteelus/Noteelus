package com.melanoxy.noteelus.data.local.domain.entities.userPreferences

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.ColumnTypeConverters
import com.melanoxy.noteelus.Platform
import com.melanoxy.noteelus.data.local.database.converters.PlatformConverter

const val USER_PREFERENCES_TABLE_NAME = "userPreferences"
const val USER_PREFERENCES_ID_ALIAS_FK = "userPreferencesId"

@Entity(tableName = USER_PREFERENCES_TABLE_NAME)
@ColumnTypeConverters(
    PlatformConverter::class
)
data class UserPreferencesEntity (
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val noteeIsAlwaysOnTop: Boolean = false,
    val isEditorStartInMinimalistMode: Boolean = false,
    val isEditorShowLineNumber: Boolean = true,
    val grantRecordingPermissionTimeAsked: Int = 0,
    val platform: Platform? = null,
    val appVersionName:String? = null,
    val appVersionCode: Int = 0,
    val uniqueId:String? = null,
)