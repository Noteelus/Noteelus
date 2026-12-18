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

    // A timestamp in epoch milliseconds, as the last update check time
    fun long(key: String): Long? = null
    fun setLong(key: String, value: Long) {}

    // A short text value, as a dismissed update version
    fun string(key: String): String? = null
    fun setString(key: String, value: String) {}

    // Groups multiple writes so file-backed stores can flush once after the block
    fun batch(block: DeviceSettings.() -> Unit) {
        block()
    }
}

// For the tests and a platform with no store: what is written lasts as long as the app
class InMemoryDeviceSettings : DeviceSettings {
    private val values = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val numbers = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val floats = MutableStateFlow<Map<String, Float>>(emptyMap())
    private val longs = MutableStateFlow<Map<String, Long>>(emptyMap())
    private val strings = MutableStateFlow<Map<String, String>>(emptyMap())
    override fun boolean(key: String): Boolean? = values.value[key]
    override fun setBoolean(key: String, value: Boolean) = values.update { it + (key to value) }
    override fun int(key: String): Int? = numbers.value[key]
    override fun setInt(key: String, value: Int) = numbers.update { it + (key to value) }
    override fun float(key: String): Float? = floats.value[key]
    override fun setFloat(key: String, value: Float) = floats.update { it + (key to value) }
    override fun long(key: String): Long? = longs.value[key]
    override fun setLong(key: String, value: Long) = longs.update { it + (key to value) }
    override fun string(key: String): String? = strings.value[key]
    override fun setString(key: String, value: String) = strings.update { it + (key to value) }
}
