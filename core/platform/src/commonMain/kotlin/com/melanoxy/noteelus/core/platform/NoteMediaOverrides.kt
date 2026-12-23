package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.core.common.isAStoredName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// Per-attachment local overrides for notes on this device:
// - pinned: files inside an ONLINE_ONLY note explicitly downloaded locally by the user
// - evicted: files inside a LOCAL note explicitly removed locally by the user (kept on Drive)
internal const val MEDIA_LOCAL_PINS_FILE = "media-local-pins.txt"
internal const val MEDIA_LOCAL_EVICTS_FILE = "media-local-evicts.txt"
internal const val STANDALONE_LIBRARY_FILES_FILE = "library-standalone-files.txt"

private val overridesLock = Mutex()

internal suspend fun FileStorageManager.pinnedLocalFiles(): Set<String> =
    overridesLock.withLock { readStoredList(MEDIA_LOCAL_PINS_FILE) }

internal suspend fun FileStorageManager.pinLocalFiles(names: Collection<String>) {
    val clean = names.filter(::isAStoredName).toSet()
    if (clean.isEmpty()) return
    overridesLock.withLock {
        writeStoredList(MEDIA_LOCAL_PINS_FILE, readStoredList(MEDIA_LOCAL_PINS_FILE) + clean)
        val evicts = readStoredList(MEDIA_LOCAL_EVICTS_FILE)
        val nextEvicts = evicts - clean
        if (nextEvicts.size != evicts.size) writeStoredList(MEDIA_LOCAL_EVICTS_FILE, nextEvicts)
    }
}

internal suspend fun FileStorageManager.unpinLocalFiles(names: Collection<String>) {
    val clean = names.filter(::isAStoredName).toSet()
    if (clean.isEmpty()) return
    overridesLock.withLock {
        val pins = readStoredList(MEDIA_LOCAL_PINS_FILE)
        val next = pins - clean
        if (next.size != pins.size) writeStoredList(MEDIA_LOCAL_PINS_FILE, next)
    }
}

internal suspend fun FileStorageManager.evictedLocalFiles(): Set<String> =
    overridesLock.withLock { readStoredList(MEDIA_LOCAL_EVICTS_FILE) }

internal suspend fun FileStorageManager.evictLocalFiles(names: Collection<String>) {
    val clean = names.filter(::isAStoredName).toSet()
    if (clean.isEmpty()) return
    overridesLock.withLock {
        writeStoredList(MEDIA_LOCAL_EVICTS_FILE, readStoredList(MEDIA_LOCAL_EVICTS_FILE) + clean)
        val pins = readStoredList(MEDIA_LOCAL_PINS_FILE)
        val nextPins = pins - clean
        if (nextPins.size != pins.size) writeStoredList(MEDIA_LOCAL_PINS_FILE, nextPins)
    }
}

internal suspend fun FileStorageManager.unevictLocalFiles(names: Collection<String>) {
    val clean = names.filter(::isAStoredName).toSet()
    if (clean.isEmpty()) return
    overridesLock.withLock {
        val evicts = readStoredList(MEDIA_LOCAL_EVICTS_FILE)
        val next = evicts - clean
        if (next.size != evicts.size) writeStoredList(MEDIA_LOCAL_EVICTS_FILE, next)
    }
}

internal suspend fun FileStorageManager.standaloneLibraryFiles(): Set<String> =
    overridesLock.withLock { readStoredList(STANDALONE_LIBRARY_FILES_FILE) }

internal suspend fun FileStorageManager.addStandaloneLibraryFiles(names: Collection<String>) {
    val clean = names.filter(::isAStoredName).toSet()
    if (clean.isEmpty()) return
    overridesLock.withLock {
        writeStoredList(STANDALONE_LIBRARY_FILES_FILE, readStoredList(STANDALONE_LIBRARY_FILES_FILE) + clean)
    }
}

internal suspend fun FileStorageManager.removeStandaloneLibraryFiles(names: Collection<String>) {
    val dropLower = names.filter(::isAStoredName).mapTo(mutableSetOf()) { it.lowercase() }
    if (dropLower.isEmpty()) return
    overridesLock.withLock {
        val current = readStoredList(STANDALONE_LIBRARY_FILES_FILE)
        val next = current.filterTo(mutableSetOf()) { it.lowercase() !in dropLower }
        if (next.size != current.size) writeStoredList(STANDALONE_LIBRARY_FILES_FILE, next)
    }
}

private suspend fun FileStorageManager.readStoredList(fileName: String): Set<String> {
    val bytes = try {
        readFile("${getStoragePath()}/$fileName")
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    } ?: return emptySet()
    return bytes.decodeToString().lineSequence().map { it.trim() }.filter { isAStoredName(it) }.toSet()
}

private suspend fun FileStorageManager.writeStoredList(fileName: String, names: Set<String>) {
    if (names.isEmpty()) deleteFile("${getStoragePath()}/$fileName")
    else saveFileNamed(fileName, names.sorted().joinToString("\n").encodeToByteArray())
}
