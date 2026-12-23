package com.melanoxy.noteelus.ui.components.fileKit.core

import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.refTo
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toPath
import platform.Foundation.NSData
import platform.Foundation.NSDataReadingUncached
import platform.Foundation.NSError
import platform.Foundation.NSInputStream
import platform.Foundation.NSURL
import platform.Foundation.NSURLFileSizeKey
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.writeToURL
import platform.posix.memcpy

actual data class PlatformFile(
    val nsUrl: NSURL,
) {
    actual val name: String =
        nsUrl.lastPathComponent ?: ""

    actual val path: String? =
        nsUrl.absoluteString

    @OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
    actual suspend fun readBytes(): ByteArray = withContext(Dispatchers.IO) {
        memScoped {
            // Start accessing the security scoped resource
            nsUrl.startAccessingSecurityScopedResource()

            // Read the data
            val error: CPointer<ObjCObjectVar<NSError?>> = alloc<ObjCObjectVar<NSError?>>().ptr
            val nsData = NSData.dataWithContentsOfURL(nsUrl, NSDataReadingUncached, error)
                ?: throw IllegalStateException("Failed to read data from $nsUrl. Error: ${error.pointed.value}")

            // Stop accessing the security scoped resource
            nsUrl.stopAccessingSecurityScopedResource()

            // Copy the data to a ByteArray. An empty file has no first byte for refTo(0) to point
            // at, which throws
            if (nsData.length == 0UL) ByteArray(0) else ByteArray(nsData.length.toInt()).apply {
                memcpy(this.refTo(0), nsData.bytes, nsData.length)
            }
        }
    }

    actual fun getStream(): PlatformInputStream {
        return PlatformInputStream(NSInputStream(nsUrl))
    }

    actual suspend fun openRandomAccess(): RandomAccessByteSource? = withContext(Dispatchers.IO) {
        val accessed = nsUrl.startAccessingSecurityScopedResource()
        val filePath = nsUrl.path
        if (filePath == null) {
            if (accessed) nsUrl.stopAccessingSecurityScopedResource()
            return@withContext null
        }
        try {
            val handle = FileSystem.SYSTEM.openReadOnly(filePath.toPath())
            val totalSize = try {
                handle.size()
            } catch (t: Throwable) {
                runCatching { handle.close() }
                throw t
            }
            object : RandomAccessByteSource {
                override val size: Long = totalSize

                override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int =
                    handle.read(position, buffer, offset, length)

                override fun close() {
                    runCatching { handle.close() }
                    if (accessed) nsUrl.stopAccessingSecurityScopedResource()
                }
            }
        } catch (_: Throwable) {
            if (accessed) nsUrl.stopAccessingSecurityScopedResource()
            null
        }
    }

    @OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
    actual fun getSize(): Long? {
        memScoped {
            val valuePointer: CPointer<ObjCObjectVar<Any?>> = alloc<ObjCObjectVar<Any?>>().ptr
            val errorPointer: CPointer<ObjCObjectVar<NSError?>> =
                alloc<ObjCObjectVar<NSError?>>().ptr
            nsUrl.getResourceValue(valuePointer, NSURLFileSizeKey, errorPointer)
            return valuePointer.pointed.value as? Long?
        }
    }

    actual fun supportsStreams(): Boolean = true

    actual fun canWriteBack(): Boolean = nsUrl.isFileURL()

    @OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
    actual suspend fun writeText(text: String): Boolean = withContext(Dispatchers.IO) {
        if (!nsUrl.isFileURL()) return@withContext false
        val bytes = text.encodeToByteArray()
        val accessed = nsUrl.startAccessingSecurityScopedResource()
        try {
            val data = if (bytes.isEmpty()) {
                NSData()
            } else {
                bytes.usePinned { pinned ->
                    NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
                }
            }
            data.writeToURL(nsUrl, atomically = true)
        } catch (_: Throwable) {
            false
        } finally {
            if (accessed) nsUrl.stopAccessingSecurityScopedResource()
        }
    }
}

actual data class PlatformDirectory(
    val nsUrl: NSURL,
) {
    actual val path: String? =
        nsUrl.absoluteString
}
