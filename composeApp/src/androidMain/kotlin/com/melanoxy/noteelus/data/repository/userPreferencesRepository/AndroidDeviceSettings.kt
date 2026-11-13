package com.melanoxy.noteelus.data.repository.userPreferencesRepository

import android.content.Context

// The settings of a phone kept out of the database, in SharedPreferences of their own
class AndroidDeviceSettings(context: Context) : DeviceSettings {
    private val preferences = context.applicationContext.getSharedPreferences("noteelus_settings", Context.MODE_PRIVATE)

    override fun boolean(key: String): Boolean? = if (preferences.contains(key)) preferences.getBoolean(key, false) else null

    override fun setBoolean(key: String, value: Boolean) {
        preferences.edit().putBoolean(key, value).apply()
    }
}
