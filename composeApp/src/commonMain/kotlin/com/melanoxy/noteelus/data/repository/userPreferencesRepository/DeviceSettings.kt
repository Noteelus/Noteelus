package com.melanoxy.noteelus.data.repository.userPreferencesRepository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

// The settings of this device kept out of the database, so that a new one never changes its
// schema: a few named values in a small store of the platform. Safe to call from any thread
interface DeviceSettings {
    // null while the setting was never written on this device
    fun boolean(key: String): Boolean?
    fun setBoolean(key: String, value: Boolean)

    // A small number, as the minutes after which the encrypted containers lock
    fun int(key: String): Int?
    fun setInt(key: String, value: Int)

    // A decimal factor, as the rendered pane's line spacing
    fun float(key: String): Float? = null
    fun setFloat(key: String, value: Float) {}
}

// For the tests and a platform with no store: what is written lasts as long as the app
class InMemoryDeviceSettings : DeviceSettings {
    private val values = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val numbers = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val floats = MutableStateFlow<Map<String, Float>>(emptyMap())
    override fun boolean(key: String): Boolean? = values.value[key]
    override fun setBoolean(key: String, value: Boolean) = values.update { it + (key to value) }
    override fun int(key: String): Int? = numbers.value[key]
    override fun setInt(key: String, value: Int) = numbers.update { it + (key to value) }
    override fun float(key: String): Float? = floats.value[key]
    override fun setFloat(key: String, value: Float) = floats.update { it + (key to value) }
}
