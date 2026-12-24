package com.melanoxy.noteelus.data.lan

import kotlinx.coroutines.withContext
import com.melanoxy.noteelus.core.common.IoDispatcher
import com.melanoxy.noteelus.core.crypto.ByteArrayRandomAccessSource
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.crypto.SealedFileReader
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.platformFileSystem
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import kotlinx.coroutines.CancellationException
import okio.Path.Companion.toPath

// Opens a file the app keeps for a reader that takes it piece by piece, so that a long video never
// stands whole in memory: a plain one from its folder, a sealed one through its open container, one
// chunk at a time and never in clear on the disk, one that is only on Drive from Drive
class StoredFileSources(
    private val storage: FileStorageManager?,
    private val vault: ContainerVault?,
    private val driveSync: () -> DriveSync? = { null },
) {
    // path: where the file is shown to be, when the caller knows. noteId: the note that holds it,
    // whose container opens it. null when the file is nowhere, or its container is locked
    suspend fun open(storedName: String, noteId: Long?, path: String = ""): RandomAccessByteSource? {
        val containerUuid = noteId?.let { vault?.containerOfNote(it)?.uuid }
        return openIn(containerUuid, storedName, path)
    }

    // The same for a file whose encrypted container is known, null for a plain one
    suspend fun openIn(containerUuid: String?, storedName: String, path: String = ""): RandomAccessByteSource? {
        if (path.isNotEmpty()) openAt(path)?.let { return it }
        if (containerUuid != null) {
            vault?.shownPathOf(containerUuid, storedName)?.let { shown -> openAt(shown)?.let { return it } }
        } else {
            storage?.let { openAt("${it.getStoragePath()}/$storedName") }?.let { return it }
            storage?.takeIf { it.tempFileExists(storedName) }?.let { openAt("${it.getTempStoragePath()}/$storedName") }?.let { return it }
        }
        return orNull { driveSync()?.openVideoStream(storedName, containerUuid) }
    }

    private suspend fun openAt(path: String): RandomAccessByteSource? = orNull {
        val vault = vault
        if (vault?.isSealedPath(path) == true) return@orNull vault.openSealedFileReader(path)?.let(::OpenedFileSource)
        val file = path.toPath()
        if (platformFileSystem.metadataOrNull(file)?.isRegularFile == true) return@orNull PlainFileSource(platformFileSystem.openReadOnly(file))
        // A store that keeps its files elsewhere than on the disk
        storage?.takeIf { it.fileExists(path) }?.readFile(path)?.let(::ByteArrayRandomAccessSource)
    }

    private inline fun <T> orNull(open: () -> T?): T? = try {
        open()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }
}

private class OpenedFileSource(private val reader: SealedFileReader) : RandomAccessByteSource {
    override val size: Long = reader.size
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int = reader.readAt(position, buffer, offset, length)
    override fun close() = reader.close()
}

private class PlainFileSource(private val handle: okio.FileHandle) : RandomAccessByteSource {
    override val size: Long = try {
        handle.size()
    } catch (failure: Throwable) {
        handle.close()
        throw failure
    }

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int = handle.read(position, buffer, offset, length)
    override fun close() = handle.close()
}

// A file as the page of a share gives it: its size is read once now, and it is opened again for
// each download. null when it cannot be read
suspend fun lanSharedFileOf(displayName: String, open: suspend () -> RandomAccessByteSource?): LanSharedFile? = withContext(IoDispatcher) {
    val size = open()?.let { source -> source.size.also { source.close() } } ?: return@withContext null
    LanSharedFile(displayName, size, open)
}
