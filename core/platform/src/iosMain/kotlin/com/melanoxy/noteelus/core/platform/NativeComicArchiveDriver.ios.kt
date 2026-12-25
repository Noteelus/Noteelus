@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.melanoxy.noteelus.core.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.Foundation.NSData

private const val MAX_IOS_COMIC_PAGE_BYTES = 64 * 1024 * 1024 // 64 MiB per page image cap
private const val MAX_IOS_COMIC_INFO_BYTES = 2 * 1024 * 1024 // 2 MiB ComicInfo.xml cap

/**
 * Swift-implemented handle to an opened native `.cbr` (RAR4/RAR5) or `.cb7` (7-Zip) archive on iOS.
 */
interface IosNativeComicArchiveHandle {
    val entryPaths: List<String>
    fun extractEntry(entryPath: String, maxBytes: Int): NSData?
    fun close()
}

/**
 * Swift-implemented bridge registered at iOS app startup (backed by `Unrar.swift` for RAR4/RAR5
 * and `SWCompression` for 7-Zip).
 */
interface IosNativeComicArchiveBridge {
    fun supportsFormat(formatExtension: String): Boolean
    fun openPath(path: String, formatExtension: String): IosNativeComicArchiveHandle?
    fun openData(data: NSData, formatExtension: String): IosNativeComicArchiveHandle?
}

object IosNativeComicArchiveRegistry {
    @kotlin.concurrent.Volatile
    var bridge: IosNativeComicArchiveBridge? = null
        private set

    fun register(bridge: IosNativeComicArchiveBridge) {
        this.bridge = bridge
    }
}

/**
 * iOS [NativeComicArchiveDriver] delegating `.cbr` and `.cb7` decoding to the native Swift bridge
 * registered via [IosNativeComicArchiveRegistry].
 */
object IosNativeComicArchiveDriver : NativeComicArchiveDriver {

    override fun supportsFormat(format: ComicFormat): Boolean {
        if (format != ComicFormat.CBR && format != ComicFormat.CB7) return false
        return IosNativeComicArchiveRegistry.bridge?.supportsFormat(format.extension) == true
    }

    override suspend fun openPath(path: String, format: ComicFormat): ComicBookSession? =
        withContext(Dispatchers.Default) {
            val bridge = IosNativeComicArchiveRegistry.bridge ?: return@withContext null
            if (!bridge.supportsFormat(format.extension) || path.isBlank()) return@withContext null
            val handle = runCatching { bridge.openPath(path, format.extension) }.getOrNull()
                ?: return@withContext null
            buildSession(handle, format)
        }

    override suspend fun openBytes(bytes: ByteArray, format: ComicFormat): ComicBookSession? =
        withContext(Dispatchers.Default) {
            val bridge = IosNativeComicArchiveRegistry.bridge ?: return@withContext null
            if (!bridge.supportsFormat(format.extension) || bytes.isEmpty()) return@withContext null
            val handle = runCatching { bridge.openData(bytes.toNSData(), format.extension) }.getOrNull()
                ?: return@withContext null
            buildSession(handle, format)
        }

    private fun buildSession(
        handle: IosNativeComicArchiveHandle,
        format: ComicFormat,
    ): ComicBookSession? {
        val rawEntries = handle.entryPaths
        val infoEntry = rawEntries.firstOrNull { isComicInfoXmlEntry(it) }
        val metadata = infoEntry?.let { path ->
            runCatching {
                handle.extractEntry(path, MAX_IOS_COMIC_INFO_BYTES)
                    ?.toByteArray()
                    ?.let { parseComicInfoXml(it) }
            }.getOrNull()
        }
        val imageEntries = rawEntries
            .filter { isComicImageEntry(it) }
            .sortedWith(ComicEntryNaturalComparator)
        if (imageEntries.isEmpty()) {
            runCatching { handle.close() }
            return null
        }
        val pages = buildComicPageEntries(imageEntries, metadata)
        return EntryComicBookSession(
            format = format,
            pages = pages,
            metadata = metadata,
            readEntryBytes = { idx ->
                handle.extractEntry(imageEntries[idx], MAX_IOS_COMIC_PAGE_BYTES)?.toByteArray()
            },
            closeArchive = {
                runCatching { handle.close() }
            },
        )
    }
}

actual fun createNativeComicArchiveDriver(): NativeComicArchiveDriver = IosNativeComicArchiveDriver
