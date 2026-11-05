package com.melanoxy.noteelus.data.local.domain.entities.userPreferences

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.ColumnTypeConverters
import com.melanoxy.noteelus.Platform
import com.melanoxy.noteelus.data.local.database.converters.PlatformConverter
import com.melanoxy.noteelus.data.local.domain.model.SortMode

const val USER_PREFERENCES_TABLE_NAME = "userPreferences"
const val USER_PREFERENCES_ID_ALIAS_FK = "userPreferencesId"

// The size of the text, as a factor of the size it has today: what the slider of Réglages offers
const val TEXT_SCALE_DEFAULT = 1.0f
val TEXT_SCALE_RANGE = 0.8f..1.6f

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
    // The defaults are those of a fresh install, and of the migration to version 3
    @ColumnInfo(defaultValue = "Manual")
    val sortMode: SortMode = SortMode.Manual,
    @ColumnInfo(defaultValue = "1")
    val reopenLastNoteAtLaunch: Boolean = true,
    val lastOpenNoteId: Long? = null, // may name a note deleted since
    // On this device only. The default is that of the migration to version 4
    @ColumnInfo(defaultValue = "1.0")
    val textScale: Float = TEXT_SCALE_DEFAULT,
)