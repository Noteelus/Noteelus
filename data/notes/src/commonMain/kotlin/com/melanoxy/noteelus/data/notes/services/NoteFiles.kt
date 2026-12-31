package com.melanoxy.noteelus.data.notes.services

import com.melanoxy.noteelus.core.crypto.ByteSource
import com.melanoxy.noteelus.core.crypto.SuspendByteSource
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.database.entities.documentFile.DocumentFileEntity
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.addStandaloneLibraryFiles
import com.melanoxy.noteelus.core.platform.evictedLocalFiles
import com.melanoxy.noteelus.core.platform.removeStandaloneLibraryFiles
import com.melanoxy.noteelus.core.platform.standaloneLibraryFiles
import com.melanoxy.noteelus.core.platform.storageFileName
import com.melanoxy.noteelus.core.platform.storedExtensionOf
import com.melanoxy.noteelus.core.platform.unevictLocalFiles
import com.melanoxy.noteelus.core.platform.unpinLocalFiles
import com.melanoxy.noteelus.data.notes.repository.documentFileRepository.DocumentFileRepository
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.core.common.isAStoredName
import com.melanoxy.noteelus.core.common.uuidPartOf
import com.melanoxy.noteelus.core.common.uuidsIn
import com.melanoxy.noteelus.core.notee.format.StoredAttachment
import com.melanoxy.noteelus.core.filekit.core.PlatformInputStream
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.close
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import com.melanoxy.noteelus.core.platform.platformFileSystem
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okio.Path.Companion.toPath
import okio.buffer

// The files of the notes (docs/design/note-files.md): a file is kept once, and as long as a note
// names it. A file added with the very bytes of one the app holds already, on the same side of the
// border, is not copied again: the note's new line names that one. The launch deletes every plain
// file no text in clear names, and tells Drive through a list of the names it deleted
class NoteFiles(
    private val storage: FileStorageManager,
    database: NoteeDatabase,
    private val documentFiles: DocumentFileRepository? = null,
    private val vault: ContainerVault? = null,
    private val session: () -> NoteEditorSession? = { null },
) {

    private val dao = database.sealedDao()
    private val driveDao = database.driveDao()

    // The plain files stored or taken for a note in this run: the launch's clean-up never takes
    // them, even before their line is in the note. Read and written under the lock, which also holds
    // a file's save, so that the clean-up either deleted a file before it is taken, or leaves it
    private val keptThisRun = mutableSetOf<String>()
    private val lock = Mutex()

    // Files added to one note at once (a drop of several, the picker's choice, a paste): the same
    // bytes twice among them are one file too. openText is the note's text as the editor holds it,
    // whose lines may not be saved yet; legend is what « Joindre des fichiers » asked for
    fun batch(noteId: Long?, draftPlace: NotePlace?, openText: String?, legend: String = ""): Batch =
        Batch(noteId, draftPlace, openText, legend)

    inner class Batch internal constructor(
        private val noteId: Long?,
        private val draftPlace: NotePlace?,
        private val openText: String?,
        private val legend: String,
    ) {
        private val stored = mutableSetOf<String>()

        // The line's file: sealed at once for a note of an encrypted container (a twin looked for in
        // that container alone), plain otherwise (a twin looked for among the plain files a plain
        // note names). Each line keeps its own name and legend: originalName is the new file's
        suspend fun store(name: String, extension: String, bytes: ByteArray): StoredAttachment {
            vault?.sealNewFileOrTwin(noteId, name, bytes, draftPlace)?.let { return StoredAttachment(it.storedName, name) }
            plainTwinOf(name, bytes, openText, stored)?.let { twin -> return StoredAttachment(twin, name).also { stored += twin } }
            val filePath = lock.withLock {
                storage.saveFile(fileName = name, data = bytes).also { keptThisRun += storedNameOf(it) }
            }
            val storedName = storedNameOf(filePath)
            stored += storedName
            // Its original name, extension and legend, kept with the first copy only: a reused file
            // keeps the row of the line that brought it
            documentFiles?.createDocumentFileEntry(
                DocumentFileEntity(
                    filePath = filePath,
                    fileName = name,
                    fileExtension = extension,
                    fileSize = bytes.size.toLong(),
                    fileDescription = legend,
                )
            )
            return StoredAttachment(storedName = storedName, originalName = name)
        }

        suspend fun storeStream(
            name: String,
            extension: String,
            size: Long?,
            openStream: () -> PlatformInputStream,
        ): StoredAttachment = storeStreamFromSource(
            name = name,
            extension = extension,
            size = size,
            openSource = { platformInputByteSource(openStream()) },
        )

        suspend fun storeLocalFile(
            name: String,
            extension: String,
            localPath: String,
        ): StoredAttachment {
            val size = platformFileSystem.metadataOrNull(localPath.toPath())?.size
            return storeStreamFromSource(
                name = name,
                extension = extension,
                size = size,
                openSource = { okioFileByteSource(localPath) },
            )
        }

        private suspend fun storeStreamFromSource(
            name: String,
            extension: String,
            size: Long?,
            openSource: () -> SuspendByteSource,
        ): StoredAttachment {
            vault?.sealNewFileFromSuspendStream(
                noteId = noteId,
                originalName = name,
                openSource = openSource,
                draftPlace = draftPlace,
            )?.let { return StoredAttachment(it.storedName, name) }

            val storedName = storageFileName(name)
            val filePath = coroutineScope {
                val channel = ByteChannel(autoFlush = false)
                val producer = launch(Dispatchers.Default) {
                    val source = openSource()
                    try {
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = source.read(buf, 0, buf.size)
                            if (n <= 0) break
                            channel.writeFully(buf, 0, n)
                        }
                        channel.flushAndClose()
                    } catch (t: Throwable) {
                        channel.close(t)
                        throw t
                    } finally {
                        runCatching { (source as? AutoCloseable)?.close() }
                    }
                }
                try {
                    lock.withLock {
                        storage.saveFileNamed(fileName = storedName, data = channel, size = size).also {
                            keptThisRun += storedNameOf(it)
                        }
                    }
                } catch (t: Throwable) {
                    channel.close(t)
                    producer.cancel()
                    throw t
                }
            }
            stored += storedName
            val savedSize = size ?: storage.fileSize(filePath) ?: 0L
            documentFiles?.createDocumentFileEntry(
                DocumentFileEntity(
                    filePath = filePath,
                    fileName = name,
                    fileExtension = extension,
                    fileSize = savedSize,
                    fileDescription = legend,
                )
            )
            return StoredAttachment(storedName = storedName, originalName = name)
        }
    }

    private fun okioFileByteSource(localPath: String): SuspendByteSource {
        val buffered = platformFileSystem.source(localPath.toPath()).buffer()
        return object : SuspendByteSource, AutoCloseable {
            override suspend fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                if (length <= 0) return 0
                currentCoroutineContext().ensureActive()
                val n = buffered.read(buffer, offset, length)
                currentCoroutineContext().ensureActive()
                return n
            }

            override fun close() {
                buffered.close()
            }
        }
    }

    private fun platformInputByteSource(input: PlatformInputStream): SuspendByteSource = object : SuspendByteSource, AutoCloseable {
        override suspend fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length <= 0) return 0
            currentCoroutineContext().ensureActive()
            val read = if (offset == 0) {
                input.readInto(buffer, length)
            } else {
                val tmp = ByteArray(length)
                val n = input.readInto(tmp, length)
                if (n > 0) tmp.copyInto(buffer, offset, 0, n)
                n
            }
            currentCoroutineContext().ensureActive()
            return if (read <= 0) -1 else read
        }

        override fun close() {
            input.close()
        }
    }

    // Files another writer of this run puts in the storage folder before the note that names them
    // (the demo): the launch's clean-up leaves them
    suspend fun keep(storedNames: Collection<String>) {
        lock.withLock { keptThisRun += storedNames }
    }

    // Stores a file directly in the plain Files library without attaching it to any note.
    // Reuses an existing plain twin (deduplicating identical bytes) and persists it in the
    // standalone manifest so launch cleanup preserves it.
    suspend fun importStandaloneFile(
        name: String,
        extension: String,
        bytes: ByteArray,
    ): StoredAttachment {
        plainTwinOf(name, bytes, openText = null, ofThisBatch = emptySet())?.let { twin ->
            storage.addStandaloneLibraryFiles(listOf(twin))
            storage.forgetFilesGone(listOf(twin))
            return StoredAttachment(storedName = twin, originalName = name)
        }
        val filePath = lock.withLock {
            storage.saveFile(fileName = name, data = bytes).also { keptThisRun += storedNameOf(it) }
        }
        val storedName = storedNameOf(filePath)
        documentFiles?.createDocumentFileEntry(
            DocumentFileEntity(
                filePath = filePath,
                fileName = name,
                fileExtension = extension,
                fileSize = bytes.size.toLong(),
                fileDescription = "",
            )
        )
        storage.addStandaloneLibraryFiles(listOf(storedName))
        storage.forgetFilesGone(listOf(storedName))
        return StoredAttachment(storedName = storedName, originalName = name)
    }

    // Streams a large file directly into the plain Files library without attaching it to any note.
    suspend fun importStandaloneStream(
        name: String,
        extension: String,
        size: Long?,
        openStream: () -> PlatformInputStream,
    ): StoredAttachment {
        val storedName = storageFileName(name)
        val filePath = coroutineScope {
            val channel = ByteChannel(autoFlush = false)
            val producer = launch(Dispatchers.Default) {
                val source = platformInputByteSource(openStream())
                try {
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = source.read(buf, 0, buf.size)
                        if (n <= 0) break
                        channel.writeFully(buf, 0, n)
                    }
                    channel.flushAndClose()
                } catch (t: Throwable) {
                    channel.close(t)
                    throw t
                } finally {
                    runCatching { (source as? AutoCloseable)?.close() }
                }
            }
            try {
                lock.withLock {
                    storage.saveFileNamed(fileName = storedName, data = channel, size = size).also {
                        keptThisRun += storedNameOf(it)
                    }
                }
            } catch (t: Throwable) {
                producer.cancel()
                throw t
            }
        }
        val savedSize = size ?: storage.fileSize(filePath) ?: 0L
        documentFiles?.createDocumentFileEntry(
            DocumentFileEntity(
                filePath = filePath,
                fileName = name,
                fileExtension = extension,
                fileSize = savedSize,
                fileDescription = "",
            )
        )
        storage.addStandaloneLibraryFiles(listOf(storedName))
        storage.forgetFilesGone(listOf(storedName))
        return StoredAttachment(storedName = storedName, originalName = name)
    }

    // The gallery of « Utiliser d'anciens fichiers »: the files the notes name already, put into a
    // note with no copy (docs/design/files-gallery.md)
    val gallery: NoteFilesGallery by lazy { NoteFilesGallery(storage, dao, driveDao, documentFiles, vault, ::takeForNewLines) }

    // Deletes a plain remnant file locally (and optionally queues it for Drive deletion) only after
    // re-verifying that no live note, trashed note, open editor, conflict, or encrypted border holds it.
    suspend fun deleteLocalPlainRemnant(
        storedName: String,
        openNoteText: String? = null,
        markGoneForDrive: Boolean = true,
    ): Boolean {
        if (!isAStoredName(storedName)) return false
        val uuid = uuidPartOf(storedName) ?: return false
        if (storedName.lowercase() in storage.standaloneLibraryFiles().map { it.lowercase() }) return false
        if (dao.aNoteOfAPlainContainerNames(storedName)) return false
        if (openNoteText != null && openNoteText.contains(uuid, ignoreCase = true)) return false
        val conflictUuids = mutableSetOf<String>()
        dao.conflictTexts().forEach { uuidsIn(it, conflictUuids) }
        if (uuid in conflictUuids) return false
        if (vault?.plainFilesTheBorderKeeps(listOf(storedName)).orEmpty().isNotEmpty()) return false
        return deletePlainFileUnlocked(storedName, markGoneForDrive)
    }

    // Removes a file from the standalone library manifest and deletes it from disk if no live note,
    // trashed note, open editor, conflict, or encrypted border still references it.
    suspend fun deleteStandaloneLibraryFile(
        storedName: String,
        openNoteText: String? = null,
        markGoneForDrive: Boolean = true,
    ): Boolean {
        if (!isAStoredName(storedName)) return false
        val uuid = uuidPartOf(storedName) ?: return false
        storage.removeStandaloneLibraryFiles(listOf(storedName))
        if (dao.aNoteOfAPlainContainerNames(storedName)) return true
        if (openNoteText != null && openNoteText.contains(uuid, ignoreCase = true)) return true
        val conflictUuids = mutableSetOf<String>()
        dao.conflictTexts().forEach { uuidsIn(it, conflictUuids) }
        if (uuid in conflictUuids) return true
        if (vault?.plainFilesTheBorderKeeps(listOf(storedName)).orEmpty().isNotEmpty()) return true
        return deletePlainFileUnlocked(storedName, markGoneForDrive)
    }

    private suspend fun deletePlainFileUnlocked(storedName: String, markGoneForDrive: Boolean): Boolean {
        val deleted = lock.withLock {
            keptThisRun.remove(storedName)
            val path = pathOf(storedName)
            if (storage.fileExists(path)) {
                try {
                    storage.deleteFile(path)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    return@withLock false
                }
            }
            true
        }
        if (!deleted) return false
        runCatching { dao.deleteDocumentFileRows(storedName) }
        runCatching { storage.unevictLocalFiles(listOf(storedName)) }
        runCatching { storage.unpinLocalFiles(listOf(storedName)) }
        if (markGoneForDrive) {
            runCatching { storage.markFilesGone(listOf(storedName)) }
        }
        return true
    }

    // Plain files a new line of the gallery is about to name: those still here, taken under the lock
    // as a twin is, so that the launch's clean-up either deleted one before or leaves it
    private suspend fun takeForNewLines(storedNames: Collection<String>): Set<String> = lock.withLock {
        storedNames.filter { storage.fileExists(pathOf(it)) }.toSet().also { keptThisRun += it }
    }

    // ---- THE SAME BYTES ----

    // A plain file of the same size and extension, named by a note of a plain container (the
    // Corbeille's too), by the note being written or by a file of this batch, or stored for a plain
    // note in this run (its line may not be in any text yet) and waited for by no encrypted
    // container, whose bytes are these. Never another plain file: it may be a plain copy an
    // encrypted container waits for (the border), or one the launch is about to delete
    private suspend fun plainTwinOf(name: String, bytes: ByteArray, openText: String?, ofThisBatch: Set<String>): String? {
        val size = bytes.size.toLong()
        val extension = storedExtensionOf(name).lowercase()
        val standaloneLower = storage.standaloneLibraryFiles().mapTo(mutableSetOf()) { it.lowercase() }
        for ((stored, storedSize) in storage.storedFileSizes()) {
            if (storedSize != size || !isAStoredName(stored)) continue
            if (stored.substringAfter('.', "").lowercase() != extension) continue
            val named = stored in ofThisBatch ||
                stored.lowercase() in standaloneLower ||
                openText?.contains(stored, ignoreCase = true) == true ||
                dao.aNoteOfAPlainContainerNames(stored) ||
                (lock.withLock { stored in keptThisRun } && vault?.aContainerWaitsFor(stored) != true)
            if (!named || !sameBytes(pathOf(stored), bytes)) continue
            // Taken under the lock, once more there: the clean-up cannot take it any more
            if (lock.withLock { storage.fileExists(pathOf(stored)).also { if (it) keptThisRun += stored } }) return stored
        }
        return null
    }

    // The bytes of a stored file compared with these, a piece at a time: two files of one size
    // mostly differ in their first piece, and a whole read is only for the very same file
    private suspend fun sameBytes(path: String, bytes: ByteArray): Boolean {
        var offset = 0
        while (offset < bytes.size) {
            val piece = try {
                storage.readPiece(path, offset.toLong(), minOf(COMPARED_PIECE, bytes.size - offset))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } ?: return false
            if (piece.isEmpty()) return false
            for (index in piece.indices) if (piece[index] != bytes[offset + index]) return false
            offset += piece.size
        }
        return storage.fileSize(path) == bytes.size.toLong()
    }

    private fun pathOf(storedName: String) = "${storage.getStoragePath()}/$storedName"

    private fun storedNameOf(filePath: String) = filePath.substringAfterLast('/').substringAfterLast('\\')

    // ---- THE LAUNCH'S CLEAN-UP ----

    // Every plain file of the storage folder that no text in clear names goes: the notes not sealed
    // (the Corbeille's, and those Drive keeps aside, included), both sides of Drive's conflicts, the
    // open note, its Annuler and Rétablir steps, and the files taken in this run. A file an encrypted
    // container still waits for stays (plainCopyMayGo, the review of K4). In the vault's turn, then
    // the session's order, as the border: nothing crosses and nothing is saved meanwhile. Its names
    // go to the list Drive's pass deletes there, before they go here
    suspend fun cleanUpAtLaunch(): Set<String> {
        runCatching { storage.clearTempFiles() }
        val vault = vault
        return if (vault == null) inSessionOrder { sweep() } else vault.turns.withLock { inSessionOrder { sweep() } }
    }

    private suspend fun <T> inSessionOrder(block: suspend () -> T): T = session()?.holdForSealing(block) ?: block()

    private suspend fun sweep(): Set<String> {
        val onDisk = storage.storedFileSizes().keys.filter(::isAStoredName).toSet()
        val evicted = storage.evictedLocalFiles().filter(::isAStoredName)
        val documented = dao.allDocumentFilePaths().map(::storedNameOf).filter(::isAStoredName)
        val names = (onDisk + evicted + documented).distinct()
        // A database that holds no note at all judges nothing: one just emptied (an older version's,
        // wiped at this launch) knows none of the notes Drive is about to bring back, whose files
        // are here and may not all be on Drive yet. When in doubt, a file stays
        if (!dao.holdsANote()) return emptySet()
        val named = mutableSetOf<String>()
        dao.clearNoteTexts().forEach { uuidsIn(it, named) }
        dao.conflictTexts().forEach { uuidsIn(it, named) }
        session()?.editorStateFlow?.value?.let { open ->
            uuidsIn(open.textFieldValue.text, named)
            open.undoHistory.undoSteps.forEach { uuidsIn(it.text, named) }
            open.undoHistory.redoSteps.forEach { uuidsIn(it.text, named) }
        }
        val standaloneLower = storage.standaloneLibraryFiles().mapTo(mutableSetOf()) { it.lowercase() }
        val notNamed = names.filter { uuidPartOf(it) !in named && it.lowercase() !in standaloneLower }
        val borderKept = vault?.plainFilesTheBorderKeeps(notNamed).orEmpty()
        val keptSnapshot = lock.withLock { keptThisRun.toSet() }
        val protectedForPosters = named +
            (borderKept + keptSnapshot).mapNotNullTo(mutableSetOf()) { uuidPartOf(it) } +
            standaloneLower.mapNotNullTo(mutableSetOf()) { uuidPartOf(it) }
        runCatching { storage.prunePosterFiles(protectedForPosters) }
        if (names.isEmpty()) return emptySet()
        // Not those the border keeps: the plain copy of a file sealed in an encrypted container is
        // the border's to delete and Drive's sealed pass's to delete there, under their own rules,
        // and one a container may still need (its files' job not done, or sealed notes come from
        // Drive since its last unlock) is its only copy
        val unnamed = notNamed - borderKept
        if (unnamed.isEmpty()) return emptySet()
        // The list for Drive is written before any file goes: a kill between the two never leaves a
        // file deleted here that Drive is not told of. Those that stay after all leave the list
        val leaving = lock.withLock { unnamed.filterNot { it in keptThisRun } }
        if (leaving.isEmpty()) return emptySet()
        storage.markFilesGone(leaving)
        val gone = mutableSetOf<String>()
        for (name in leaving) {
            val handled = lock.withLock {
                if (name in keptThisRun) false
                else if (name in onDisk) {
                    try {
                        storage.deleteFile(pathOf(name))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        false
                    }
                } else {
                    true
                }
            }
            if (handled) {
                gone += name
            }
        }
        storage.forgetFilesGone(leaving - gone)
        if (gone.isNotEmpty()) {
            // Said again: a pass of Drive that ran meanwhile dropped the names of the files still here
            storage.markFilesGone(gone)
            gone.forEach { name ->
                runCatching { dao.deleteDocumentFileRows(name) }
            }
            runCatching { storage.unevictLocalFiles(gone) }
            runCatching { storage.unpinLocalFiles(gone) }
        }
        return gone
    }
}

// How much of a file is read at a time to compare it
private const val COMPARED_PIECE = 1024 * 1024

// ---- WHAT DRIVE IS TO DELETE ----

// The plain files the launch deleted, by stored name, until Drive's pass of the files has deleted
// them there too: a file in the storage folder, beside them, written whole
const val FILES_GONE_NAME = "files-gone.txt"

private val goneLock = Mutex()

suspend fun FileStorageManager.goneFileNames(): Set<String> = goneLock.withLock { readGone() }

suspend fun FileStorageManager.markFilesGone(names: Collection<String>) {
    if (names.isEmpty()) return
    goneLock.withLock { writeGone(readGone() + names) }
}

suspend fun FileStorageManager.forgetFilesGone(names: Collection<String>) {
    if (names.isEmpty()) return
    goneLock.withLock { writeGone(readGone() - names.toSet()) }
}

private suspend fun FileStorageManager.readGone(): Set<String> {
    val bytes = try {
        readFile("${getStoragePath()}/$FILES_GONE_NAME")
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    } ?: return emptySet()
    return bytes.decodeToString().lineSequence().map { it.trim() }.filter { isAStoredName(it) }.toSet()
}

private suspend fun FileStorageManager.writeGone(names: Set<String>) {
    if (names.isEmpty()) deleteFile("${getStoragePath()}/$FILES_GONE_NAME")
    else saveFileNamed(FILES_GONE_NAME, names.joinToString("\n").encodeToByteArray())
}
