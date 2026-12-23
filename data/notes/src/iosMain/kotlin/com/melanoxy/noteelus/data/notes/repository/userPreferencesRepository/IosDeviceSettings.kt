package com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository

import com.melanoxy.noteelus.core.common.DeviceSettings
import platform.Foundation.NSUserDefaults

// The settings of an iPhone kept out of the database, in the app's user defaults
class IosDeviceSettings : DeviceSettings {
    private val defaults = NSUserDefaults.standardUserDefaults

    override fun boolean(key: String): Boolean? = if (defaults.objectForKey(key) != null) defaults.boolForKey(key) else null

    override fun setBoolean(key: String, value: Boolean) = defaults.setBool(value, forKey = key)

    override fun int(key: String): Int? = if (defaults.objectForKey(key) != null) defaults.integerForKey(key).toInt() else null

    override fun setInt(key: String, value: Int) = defaults.setInteger(value.toLong(), forKey = key)

    override fun float(key: String): Float? = if (defaults.objectForKey(key) != null) defaults.floatForKey(key) else null

    override fun setFloat(key: String, value: Float) = defaults.setFloat(value, forKey = key)

    override fun long(key: String): Long? = defaults.stringForKey(key)?.toLongOrNull()
        ?: if (defaults.objectForKey(key) != null) defaults.integerForKey(key).toLong() else null

    override fun setLong(key: String, value: Long) = defaults.setObject(value.toString(), forKey = key)

    override fun string(key: String): String? = defaults.stringForKey(key)

    override fun setString(key: String, value: String) = defaults.setObject(value, forKey = key)
}
