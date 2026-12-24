package com.melanoxy.noteelus.core.filekit.core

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
import platform.Foundation.NSFileCoordinator
import platform.Foundation.NSInputStream
import platform.Foundation.NSNumber
import platform.Foundation.NSStreamStatusError
import platform.Foundation.NSURL
import platform.Foundation.NSURLFileSizeKey
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.writeToURL
import platform.posix.memcpy

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun <T> coordinateReading(nsUrl: NSURL, block: (NSURL) -> T): T {
    if (!nsUrl.isFileURL()) return block(nsUrl)
    val coordinator = NSFileCoordinator(filePresenter = null)
    var hasResult = false
    var result: T? = null
    var blockFailure: Throwable? = null
    memScoped {
        val errorPtr = alloc<ObjCObjectVar<NSError?>>().ptr
        coordinator.coordinateReadingItemAtURL(
            url = nsUrl,
            options = 0u,
            error = errorPtr,
        ) { coordinatedUrl ->
            if (coordinatedUrl != null) {
                try {
                    result = block(coordinatedUrl)
                    hasResult = true
                } catch (t: Throwable) {
                    blockFailure = t
                }
            }
        }
    }
    blockFailure?.let { throw it }
    if (hasResult) {
        @Suppress("UNCHECKED_CAST")
        return result as T
    }
    // Fall back to direct access when filecoordinationd declines/fails to coordinate
    // (for example, uncoordinated temp URLs in standalone simulator test runners).
    // Missing or unreadable files still throw inside block(nsUrl).
    return block(nsUrl)
}

actual data class PlatformFile(
    val nsUrl: NSURL,
) {
    actual val name: String =
        nsUrl.lastPathComponent ?: ""

    actual val path: String? =
        nsUrl.absoluteString

    @OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
    actual suspend fun readBytes(): ByteArray = withContext(Dispatchers.IO) {
        val accessed = nsUrl.startAccessingSecurityScopedResource()
        try {
            coordinateReading(nsUrl) { targetUrl ->
                memScoped {
                    val error: CPointer<ObjCObjectVar<NSError?>> = alloc<ObjCObjectVar<NSError?>>().ptr
                    val nsData = NSData.dataWithContentsOfURL(targetUrl, NSDataReadingUncached, error)
                        ?: throw IllegalStateException("Failed to read data from $targetUrl. Error: ${error.pointed.value}")

                    // Copy the data to a ByteArray. An empty file has no first byte for refTo(0) to point
                    // at, which throws
                    if (nsData.length == 0UL) ByteArray(0) else ByteArray(nsData.length.toInt()).apply {
                        memcpy(this.refTo(0), nsData.bytes, nsData.length)
                    }
                }
            }
        } finally {
            if (accessed) nsUrl.stopAccessingSecurityScopedResource()
        }
    }

    actual fun getStream(): PlatformInputStream {
        val accessed = nsUrl.startAccessingSecurityScopedResource()
        val stream = try {
            coordinateReading(nsUrl) { targetUrl ->
                val s = NSInputStream(targetUrl)
                s.open()
                if (s.streamStatus == NSStreamStatusError) {
                    val msg = s.streamError?.localizedDescription ?: "unknown error"
                    s.close()
                    throw IllegalStateException("Failed to open stream for $targetUrl: $msg")
                }
                s
            }
        } catch (t: Throwable) {
            if (accessed) nsUrl.stopAccessingSecurityScopedResource()
            throw t
        }
        return PlatformInputStream(
            nsInputStream = stream,
            onClose = if (accessed) ({ nsUrl.stopAccessingSecurityScopedResource() }) else null,
        )
    }

    actual suspend fun openRandomAccess(): RandomAccessByteSource? = withContext(Dispatchers.IO) {
        val accessed = nsUrl.startAccessingSecurityScopedResource()
        try {
            val filePath = coordinateReading(nsUrl) { it.path }
            if (filePath == null) {
                if (accessed) nsUrl.stopAccessingSecurityScopedResource()
                return@withContext null
            }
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
        val accessed = nsUrl.startAccessingSecurityScopedResource()
        return try {
            memScoped {
                val valuePointer: CPointer<ObjCObjectVar<Any?>> = alloc<ObjCObjectVar<Any?>>().ptr
                val errorPointer: CPointer<ObjCObjectVar<NSError?>> =
                    alloc<ObjCObjectVar<NSError?>>().ptr
                nsUrl.getResourceValue(valuePointer, NSURLFileSizeKey, errorPointer)
                (valuePointer.pointed.value as? Long)
                    ?: (valuePointer.pointed.value as? NSNumber)?.longValue
            }
        } finally {
            if (accessed) nsUrl.stopAccessingSecurityScopedResource()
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
