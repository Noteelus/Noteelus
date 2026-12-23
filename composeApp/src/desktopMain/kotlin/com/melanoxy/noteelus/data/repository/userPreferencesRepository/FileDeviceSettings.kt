package com.melanoxy.noteelus.data.repository.userPreferencesRepository

import com.melanoxy.noteelus.core.common.DeviceSettings
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties

// The settings of a computer kept out of the database, in a small properties file beside it. A file
// that cannot be read is as if empty; each write replaces it whole, so that a crash in the middle
// leaves the one before
class FileDeviceSettings(
    private val file: File,
    private val onFlush: () -> Unit = {},
) : DeviceSettings {
    private val lock = Any()
    private var batchDepth = 0
    private var batchDirty = false
    private val properties by lazy {
        Properties().apply { runCatching { if (file.isFile) file.inputStream().use(::load) } }
    }

    override fun boolean(key: String): Boolean? = synchronized(lock) { properties.getProperty(key)?.toBooleanStrictOrNull() }

    override fun setBoolean(key: String, value: Boolean) = write(key, value.toString())

    override fun int(key: String): Int? = synchronized(lock) { properties.getProperty(key)?.toIntOrNull() }

    override fun setInt(key: String, value: Int) = write(key, value.toString())

    override fun float(key: String): Float? = synchronized(lock) { properties.getProperty(key)?.toFloatOrNull()?.takeIf { !it.isNaN() } }

    override fun setFloat(key: String, value: Float) = write(key, value.toString())

    override fun long(key: String): Long? = synchronized(lock) { properties.getProperty(key)?.toLongOrNull() }

    override fun setLong(key: String, value: Long) = write(key, value.toString())

    override fun string(key: String): String? = synchronized(lock) { properties.getProperty(key) }

    override fun setString(key: String, value: String) = write(key, value)

    override fun batch(block: DeviceSettings.() -> Unit) = synchronized(lock) {
        batchDepth++
        try {
            block()
        } finally {
            batchDepth--
            if (batchDepth == 0 && batchDirty) {
                batchDirty = false
                flushToDisk()
            }
        }
    }

    private fun write(key: String, value: String) = synchronized(lock) {
        if (properties.getProperty(key) == value) return
        properties.setProperty(key, value)
        if (batchDepth > 0) {
            batchDirty = true
        } else {
            flushToDisk()
        }
    }

    private fun flushToDisk() {
        onFlush()
        runCatching {
            file.parentFile?.mkdirs()
            val written = File(file.parentFile, "${file.name}.tmp")
            written.outputStream().use { properties.store(it, null) }
            try {
                Files.move(written.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: AtomicMoveNotSupportedException) {
                // A disk that cannot swap two files in one step: the setting is kept all the same
                Files.move(written.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }
}
