package com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository

import android.content.Context
import com.melanoxy.noteelus.core.common.DeviceSettings

// The settings of a phone kept out of the database, in SharedPreferences of their own
class AndroidDeviceSettings(context: Context) : DeviceSettings {
    private val preferences = context.applicationContext.getSharedPreferences("noteelus_settings", Context.MODE_PRIVATE)

    override fun boolean(key: String): Boolean? = if (preferences.contains(key)) preferences.getBoolean(key, false) else null

    override fun setBoolean(key: String, value: Boolean) {
        preferences.edit().putBoolean(key, value).apply()
    }

    override fun int(key: String): Int? = if (preferences.contains(key)) preferences.getInt(key, 0) else null

    override fun setInt(key: String, value: Int) {
        preferences.edit().putInt(key, value).apply()
    }

    override fun float(key: String): Float? = if (preferences.contains(key)) preferences.getFloat(key, 0f) else null

    override fun setFloat(key: String, value: Float) {
        preferences.edit().putFloat(key, value).apply()
    }

    override fun long(key: String): Long? = if (preferences.contains(key)) preferences.getLong(key, 0L) else null

    override fun setLong(key: String, value: Long) {
        preferences.edit().putLong(key, value).apply()
    }

    override fun string(key: String): String? = if (preferences.contains(key)) preferences.getString(key, null) else null

    override fun setString(key: String, value: String) {
        preferences.edit().putString(key, value).apply()
    }
}
