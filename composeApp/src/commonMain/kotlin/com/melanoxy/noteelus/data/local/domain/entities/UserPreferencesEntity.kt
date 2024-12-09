package com.melanoxy.noteelus.data.local.domain.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

const val USER_PREFERENCES_TABLE_NAME = "userPreferences"
const val USER_PREFERENCES_ID_ALIAS_FK = "userPreferencesId"

@Entity(tableName = USER_PREFERENCES_TABLE_NAME)
data class UserPreferencesEntity (
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val noteeIsAlwaysOnTop: Boolean,
    val isEditorStartInMinimalistMode: Boolean,
    val isEditorShowLineNumber: Boolean,
)