package com.melanoxy.noteelus.data.repository.userPreferencesRepository

import platform.Foundation.NSUserDefaults

// The settings of an iPhone kept out of the database, in the app's user defaults
class IosDeviceSettings : DeviceSettings {
    private val defaults = NSUserDefaults.standardUserDefaults

    override fun boolean(key: String): Boolean? = if (defaults.objectForKey(key) != null) defaults.boolForKey(key) else null

    override fun setBoolean(key: String, value: Boolean) = defaults.setBool(value, forKey = key)
}
