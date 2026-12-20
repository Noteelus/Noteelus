package com.melanoxy.noteelus.data.vault

import com.melanoxy.noteelus.data.cipher.ByteSink
import com.melanoxy.noteelus.data.cipher.ByteSource
import com.melanoxy.noteelus.data.cipher.OpenedFileSink
import com.melanoxy.noteelus.data.cipher.RandomAccessByteSource
import com.melanoxy.noteelus.data.drive.SEALED_FILE_EXTENSION
import com.melanoxy.noteelus.data.drive.SEALED_POSTER_EXTENSION
import com.melanoxy.noteelus.data.services.platformFileSystem
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import okio.use
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

// Where the files of encrypted containers are kept in the app's data folder (docs/design/
// encrypted-containers.md, §3):
//
//   sealed/<container uuid>/<uuid>.nfile    a file sealed, named by the uuid part of its stored name
//   open/<container uuid>/<stored name>     a file opened for a player or another app, for a while
//
// A note's text keeps naming its file <uuid>.<ext>; the pane is given the path the file would have
// under sealed/ with that name, which no file has, and the readers open it from the .nfile beside
class SealedFiles(
    dataFolder: String,
    private val fileSystem: FileSystem = platformFileSystem,
    private val beforeDelete: (Path) -> Unit = {},
) {

    private val root = dataFolder.toPath()
    private val sealedRoot = root / "sealed"
    private val openRoot = root / "open"
    private val markLock = VaultLock()

    private class PathLockEntry {
        val lock = VaultLock()
        val mutex = Mutex()
        var waiters = 0
    }

    private val pathLocksGuard = VaultLock()
    private val pathLocks = mutableMapOf<Path, PathLockEntry>()

    private inline fun <T> withPathLock(path: Path, block: () -> T): T {
        val entry = pathLocksGuard.withLock {
            pathLocks.getOrPut(path) { PathLockEntry() }.also { it.waiters++ }
        }
        return try {
            entry.lock.withLock(block)
        } finally {
            pathLocksGuard.withLock {
                if (--entry.waiters == 0) pathLocks.remove(path)
            }
        }
    }

    private suspend inline fun <T> withPathMutex(path: Path, block: () -> T): T {
        val entry = pathLocksGuard.withLock {
            pathLocks.getOrPut(path) { PathLockEntry() }.also { it.waiters++ }
        }
        return try {
            entry.mutex.withLock { block() }
        } finally {
            pathLocksGuard.withLock {
                if (--entry.waiters == 0) pathLocks.remove(path)
            }
        }
    }

    fun plainFile(storedName: String): Path = root / storedName

    fun plainPosterFile(storedName: String): Path = root / "video-posters" / "$storedName.jpg"

    fun tempMediaFile(storedName: String): Path = root / "temp-media" / storedName

    fun noteSnapshotsFile(noteUuid: String): Path {
        val sanitized = noteUuid.trim().lowercase().replace(Regex("[^a-z0-9._-]"), "_")
        val key = sanitized.ifEmpty { "note" }.takeIf { it != "." && ".." !in it } ?: "note"
        return root / "note-snapshots" / "$key.json"
    }

    fun sealedFolder(containerUuid: String): Path = sealedRoot / containerUuid

    // null for a name that is not one the app gives a file: such a file is not one of a note's
    fun sealedFile(containerUuid: String, storedName: String): Path? =
        uuidPartOf(storedName)?.let { sealedFolder(containerUuid) / "$it.nfile" }

    // The path the pane is given for a sealed file: the folder of its container, its stored name
    fun shownPath(containerUuid: String, storedName: String): String = (sealedFolder(containerUuid) / storedName).toString()

    // The container and the stored name of a path shownPath gave, null for any other path
    fun sealedFileShownAt(path: String): Pair<String, String>? {
        val shown = path.toPath()
        val folder = shown.parent ?: return null
        if (folder.parent != sealedRoot ||
            shown.name.endsWith(SEALED_FILE_EXTENSION) ||
            shown.name.endsWith(SEALED_POSTER_EXTENSION) ||
            shown.name.endsWith(SEALED_POSTER_SHOWN_SUFFIX)
        ) return null
        if (uuidPartOf(shown.name) == null) return null
        return folder.name to shown.name
    }

    fun sealedPosterOf(containerUuid: String, uuid: String): Path =
        sealedFolder(containerUuid) / "$uuid$SEALED_POSTER_EXTENSION"

    fun sealedPosterUuids(containerUuid: String): Set<String> {
        val folder = sealedFolder(containerUuid)
        if (!fileSystem.exists(folder)) return emptySet()
        return fileSystem.list(folder).map { it.name }.filter { it.endsWith(SEALED_POSTER_EXTENSION) }
            .map { it.removeSuffix(SEALED_POSTER_EXTENSION) }
            .filter { uuidPartOf(it) == it }.toSet()
    }

    fun shownPosterPath(containerUuid: String, storedName: String): String =
        (sealedFolder(containerUuid) / "$storedName$SEALED_POSTER_SHOWN_SUFFIX").toString()

    fun sealedPosterShownAt(path: String): Pair<String, String>? {
        val shown = path.toPath()
        val folder = shown.parent ?: return null
        if (folder.parent != sealedRoot || !shown.name.endsWith(SEALED_POSTER_SHOWN_SUFFIX)) return null
        val storedName = shown.name.removeSuffix(SEALED_POSTER_SHOWN_SUFFIX)
        if (uuidPartOf(storedName) == null) return null
        return folder.name to storedName
    }

    fun openFolder(containerUuid: String): Path = openRoot / containerUuid

    fun ensureFolder(path: Path) {
        fileSystem.createDirectories(path)
    }

    fun deleteOpenedCopies(containerUuid: String, fileUuid: String) {
        val folder = openFolder(containerUuid)
        if (!fileSystem.exists(folder)) return
        fileSystem.list(folder)
            .filter { uuidPartOf(it.name) == fileUuid }
            .forEach { delete(it) }
    }

    fun exists(path: Path): Boolean = fileSystem.exists(path)

    fun delete(path: Path) {
        runCatching { beforeDelete(path) }
        fileSystem.delete(path, mustExist = false)
    }

    fun deleteFolder(path: Path) {
        runCatching { beforeDelete(path) }
        fileSystem.deleteRecursively(path, mustExist = false)
    }

    // Only when nothing is left in it
    fun deleteFolderIfEmpty(path: Path) {
        if (fileSystem.exists(path) && fileSystem.list(path).isEmpty()) fileSystem.delete(path, mustExist = false)
    }

    // Every container whose sealed files are here
    fun sealedContainers(): List<String> =
        if (fileSystem.exists(sealedRoot)) fileSystem.list(sealedRoot).map { it.name } else emptyList()

    // The uuids of a container's sealed files here, whole ones only (a part is not one): what Google
    // Drive's pass of the files compares with its listing (lot K5)
    fun sealedFileUuids(containerUuid: String): Set<String> {
        val folder = sealedFolder(containerUuid)
        if (!fileSystem.exists(folder)) return emptySet()
        return fileSystem.list(folder).map { it.name }.filter { it.endsWith(".nfile") }.map { it.removeSuffix(".nfile") }
            .filter { uuidPartOf(it) == it }.toSet()
    }

    fun sealedFileOf(containerUuid: String, uuid: String): Path = sealedFolder(containerUuid) / "$uuid.nfile"

    // ---- A MERGE OF TWO ENCRYPTIONS ON ITS WAY (ContainerVault.mergeInto) ----

    // Its mark holds the key file it adopts, written before anything else: the next launch tells by
    // it whether the database took that key file (the commit was made) or not
    private fun mergeMark(containerUuid: String): Path = sealedFolder(containerUuid) / MERGE_MARK

    private fun mergeFolder(containerUuid: String): Path = sealedFolder(containerUuid) / MERGE_FOLDER

    fun writeMergeMark(containerUuid: String, keyFile: String) = markLock.withLock {
        writeWhole(mergeMark(containerUuid)) { sink ->
            val bytes = keyFile.encodeToByteArray()
            sink.write(bytes, 0, bytes.size)
        }
    }

    fun mergeMarkOf(containerUuid: String): String? = markLock.withLock {
        mergeMark(containerUuid).takeIf { fileSystem.exists(it) }?.let { readBytes(it).decodeToString() }
    }

    // A file or poster sealed again under the adopted key, beside its old one until the commit
    fun mergedFileOf(containerUuid: String, uuid: String): Path = mergeFolder(containerUuid) / "$uuid.nfile"

    fun mergedFiles(containerUuid: String): List<Path> = mergeFolder(containerUuid).let { folder ->
        if (fileSystem.exists(folder)) fileSystem.list(folder).filter { it.name.endsWith(".nfile") } else emptyList()
    }

    fun mergedPosterOf(containerUuid: String, uuid: String): Path = mergeFolder(containerUuid) / "$uuid$SEALED_POSTER_EXTENSION"

    fun mergedPosters(containerUuid: String): List<Path> = mergeFolder(containerUuid).let { folder ->
        if (fileSystem.exists(folder)) fileSystem.list(folder).filter { it.name.endsWith(SEALED_POSTER_EXTENSION) } else emptyList()
    }

    fun putMergedInPlace(containerUuid: String, staged: Path) = fileSystem.atomicMove(staged, sealedFolder(containerUuid) / staged.name)

    // The merge over, or undone: its copies and its mark go
    fun forgetMerge(containerUuid: String) = markLock.withLock {
        fileSystem.deleteRecursively(mergeFolder(containerUuid), mustExist = false)
        fileSystem.delete(mergeMark(containerUuid), mustExist = false)
    }

    // Encrypted .nkey JSONs archived before merges/rotations so damaged files from an old key can
    // still be decrypted and recovered later with their password or recovery key
    private fun archivedKeysFolder(containerUuid: String): Path = sealedFolder(containerUuid) / ARCHIVED_KEYS_FOLDER

    fun saveArchivedKeyFile(containerUuid: String, keyFileText: String, sha256: String) = markLock.withLock {
        val target = archivedKeysFolder(containerUuid) / "$sha256.nkey"
        if (fileSystem.exists(target)) return
        writeWhole(target) { sink ->
            val bytes = keyFileText.encodeToByteArray()
            sink.write(bytes, 0, bytes.size)
        }
    }

    fun archivedKeyFiles(containerUuid: String): List<String> = markLock.withLock {
        val folder = archivedKeysFolder(containerUuid)
        if (!fileSystem.exists(folder)) return emptyList()
        return fileSystem.list(folder)
            .filter { it.name.endsWith(".nkey") }
            .mapNotNull { path -> runCatching { readBytes(path).decodeToString() }.getOrNull()?.takeIf { it.isNotBlank() } }
    }

    fun size(path: Path): Long? = fileSystem.metadataOrNull(path)?.size

    // When a sealed file was written here, for the gallery's order: nothing of it is read
    fun modifiedAt(path: Path): Long? = fileSystem.metadataOrNull(path)?.lastModifiedAtMillis

    // length bytes from offset, or fewer where the file ends
    fun readPiece(path: Path, offset: Long, length: Int): ByteArray = fileSystem.openReadOnly(path).use { handle ->
        val bytes = ByteArray(length)
        var read = 0
        while (read < length) {
            val count = handle.read(offset + read, bytes, read, length - read)
            if (count <= 0) break
            read += count
        }
        if (read == length) bytes else bytes.copyOf(read)
    }

    // The containers some of whose files are opened now
    fun openContainers(): List<String> =
        if (fileSystem.exists(openRoot)) fileSystem.list(openRoot).map { it.name } else emptyList()

    // The opened copies of every container, at launch and at the app's end
    fun emptyOpenFolders() {
        if (!fileSystem.exists(openRoot)) return
        runCatching { beforeDelete(openRoot) }
        fileSystem.deleteRecursively(openRoot, mustExist = false)
    }

    // What a removal of the encryption killed in the middle of a file left in the data folder: the
    // start of that file in clear, <stored name>.part, which no note names and nothing else would
    // ever delete. Only beside its sealed copy: a download cut short has a part too, of a plain file
    fun deletePlainPartsOf(containerUuid: String) {
        val folder = sealedFolder(containerUuid)
        if (!fileSystem.exists(folder)) return
        val sealedUuids = fileSystem.list(folder).filter { it.name.endsWith(".nfile") }.map { it.name.removeSuffix(".nfile") }.toSet()
        fileSystem.list(root)
            .filter { it.name.endsWith(".part") && uuidPartOf(it.name.removeSuffix(".part")) in sealedUuids }
            .forEach { fileSystem.delete(it, mustExist = false) }
    }

    // ---- THE FILES THAT STILL WAIT ----

    // A container whose files' job has not sealed every file its notes name: their plain copies
    // still serve it, and are the only ones it has. Said on the disk, beside its sealed files, so
    // that a launch knows it while the container is locked: nothing but its key could tell which
    // files its notes name (docs/design/encrypted-containers.md, « What the review of K4 changed »)
    private fun filesLeftMark(containerUuid: String): Path = sealedFolder(containerUuid) / FILES_LEFT_MARK

    fun markFilesLeft(containerUuid: String) = markLock.withLock {
        val mark = filesLeftMark(containerUuid)
        if (fileSystem.exists(mark)) return
        fileSystem.createDirectories(sealedFolder(containerUuid))
        fileSystem.write(mark) { }
    }

    fun noFilesLeft(containerUuid: String) = markLock.withLock {
        fileSystem.delete(filesLeftMark(containerUuid), mustExist = false)
    }

    fun filesAreLeft(containerUuid: String): Boolean = markLock.withLock {
        fileSystem.exists(filesLeftMark(containerUuid))
    }

    // ---- THE FILES NO NOTE NAMES ANY MORE (docs/design/note-files.md) ----

    // The uuids of the sealed files the clean-up of an open container deleted here: uuids only,
    // nothing of what they held. One line each: « <uuid> » until Drive's pass has taken it out of
    // Drive, « <uuid> told » after. It stays listed while no note of the container names it, so
    // that the pass never brings it down again: a device whose copy of the container is locked
    // cannot judge, and sends its own copy up again
    private fun filesGoneMark(containerUuid: String): Path = sealedFolder(containerUuid) / FILES_GONE_MARK

    // uuid to whether Drive was told
    private fun gone(containerUuid: String): Map<String, Boolean> = markLock.withLock {
        val mark = filesGoneMark(containerUuid)
        if (!fileSystem.exists(mark)) return emptyMap()
        return fileSystem.read(mark) { readUtf8() }.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }
            .associate { it.substringBefore(' ') to it.endsWith(GONE_TOLD) }
    }

    private fun writeGone(containerUuid: String, gone: Map<String, Boolean>) = markLock.withLock {
        if (gone.isEmpty()) fileSystem.delete(filesGoneMark(containerUuid), mustExist = false)
        else writeWhole(filesGoneMark(containerUuid)) { sink ->
            gone.entries.joinToString("\n") { (uuid, told) -> if (told) "$uuid$GONE_TOLD" else uuid }.encodeToByteArray().let { sink.write(it, 0, it.size) }
        }
    }

    fun goneUuidsOf(containerUuid: String): Set<String> = markLock.withLock { gone(containerUuid).keys }

    // Those Drive's pass has not taken out of Drive yet
    fun goneNotToldOf(containerUuid: String): Set<String> = markLock.withLock { gone(containerUuid).filterValues { !it }.keys }

    // Written whole before the files go, so that a file deleted here is always one Drive is told of
    fun markGone(containerUuid: String, uuids: Collection<String>) {
        if (uuids.isEmpty()) return
        markLock.withLock {
            writeGone(containerUuid, gone(containerUuid) + uuids.associateWith { false })
        }
    }

    fun goneTold(containerUuid: String, uuids: Collection<String>) {
        if (uuids.isEmpty()) return
        markLock.withLock {
            val gone = gone(containerUuid)
            writeGone(containerUuid, gone + uuids.filter { it in gone }.associateWith { true })
        }
    }

    fun forgetGone(containerUuid: String, uuids: Collection<String>) {
        if (uuids.isEmpty()) return
        markLock.withLock {
            writeGone(containerUuid, gone(containerUuid) - uuids.toSet())
        }
    }

    // ---- THE FILES RE-SEALED UNDER A NEW KEY (merge or recovery) ----
    // DriveAttachments uploads these locally re-encrypted .nfile copies and trashes older Drive copies
    private fun filesResealedMark(containerUuid: String): Path = sealedFolder(containerUuid) / FILES_RESEALED_MARK

    fun resealedUuidsOf(containerUuid: String): Set<String> = markLock.withLock {
        val mark = filesResealedMark(containerUuid)
        if (!fileSystem.exists(mark)) return emptySet()
        return fileSystem.read(mark) { readUtf8() }.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    private fun writeResealed(containerUuid: String, uuids: Set<String>) = markLock.withLock {
        if (uuids.isEmpty()) fileSystem.delete(filesResealedMark(containerUuid), mustExist = false)
        else writeWhole(filesResealedMark(containerUuid)) { sink ->
            uuids.joinToString("\n").encodeToByteArray().let { sink.write(it, 0, it.size) }
        }
    }

    fun markResealed(containerUuid: String, uuids: Collection<String>) {
        if (uuids.isEmpty()) return
        markLock.withLock {
            writeResealed(containerUuid, resealedUuidsOf(containerUuid) + uuids)
        }
    }

    fun forgetResealed(containerUuid: String, uuids: Collection<String>) {
        if (uuids.isEmpty()) return
        markLock.withLock {
            writeResealed(containerUuid, resealedUuidsOf(containerUuid) - uuids.toSet())
        }
    }

    // ---- THE FILES KEPT ONLINE-ONLY (UUIDs ONLY) ----
    // Persisted while the container is open so a locked sync pass does not re-download evicted media.
    private fun filesOnlineOnlyMark(containerUuid: String): Path = sealedFolder(containerUuid) / FILES_ONLINE_ONLY_MARK

    fun onlineOnlyUuidsOf(containerUuid: String): Set<String> = markLock.withLock {
        val mark = filesOnlineOnlyMark(containerUuid)
        if (!fileSystem.exists(mark)) return emptySet()
        return fileSystem.read(mark) { readUtf8() }.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    fun setOnlineOnlyUuids(containerUuid: String, uuids: Set<String>) = markLock.withLock {
        if (uuids.isEmpty()) fileSystem.delete(filesOnlineOnlyMark(containerUuid), mustExist = false)
        else writeWhole(filesOnlineOnlyMark(containerUuid)) { sink ->
            uuids.joinToString("\n").encodeToByteArray().let { sink.write(it, 0, it.size) }
        }
    }

    fun markOnlineOnly(containerUuid: String, uuids: Collection<String>) {
        if (uuids.isEmpty()) return
        markLock.withLock {
            setOnlineOnlyUuids(containerUuid, onlineOnlyUuidsOf(containerUuid) + uuids)
        }
    }

    fun forgetOnlineOnly(containerUuid: String, uuids: Collection<String>) {
        if (uuids.isEmpty()) return
        markLock.withLock {
            setOnlineOnlyUuids(containerUuid, onlineOnlyUuidsOf(containerUuid) - uuids.toSet())
        }
    }

    // ---- THE FILES PENDING REMOTE PLAIN -> SEALED MIGRATION (UUIDs ONLY) ----
    // Set when an online-only clear note moves into an encrypted container without a local plain copy;
    // keeps any plain twin protected until Drive sync downloads, seals, and uploads it into the container.
    private fun filesMigrateMark(containerUuid: String): Path = sealedFolder(containerUuid) / FILES_MIGRATE_MARK

    fun pendingMigrationUuidsOf(containerUuid: String): Set<String> = markLock.withLock {
        val mark = filesMigrateMark(containerUuid)
        if (!fileSystem.exists(mark)) return emptySet()
        return fileSystem.read(mark) { readUtf8() }.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    private fun writePendingMigration(containerUuid: String, uuids: Set<String>) = markLock.withLock {
        if (uuids.isEmpty()) fileSystem.delete(filesMigrateMark(containerUuid), mustExist = false)
        else writeWhole(filesMigrateMark(containerUuid)) { sink ->
            uuids.joinToString("\n").encodeToByteArray().let { sink.write(it, 0, it.size) }
        }
    }

    fun markPendingMigration(containerUuid: String, uuids: Collection<String>) {
        if (uuids.isEmpty()) return
        markLock.withLock {
            writePendingMigration(containerUuid, pendingMigrationUuidsOf(containerUuid) + uuids)
        }
    }

    fun forgetPendingMigration(containerUuid: String, uuids: Collection<String>) {
        if (uuids.isEmpty()) return
        markLock.withLock {
            writePendingMigration(containerUuid, pendingMigrationUuidsOf(containerUuid) - uuids.toSet())
        }
    }

    // ---- SYNCED REMOTE POSTER DRIVE IDs & LOCALLY UPDATED (DIRTY) POSTERS ----
    // Tracks which Drive fileId was last synced for each sealed video poster so another device
    // choosing a new preview frame ("Choisir l'aperçu") replaces the old cached poster on sync.
    private fun postersSyncMark(containerUuid: String): Path = sealedFolder(containerUuid) / FILES_POSTERS_SYNC_MARK
    private fun postersDirtyMark(containerUuid: String): Path = sealedFolder(containerUuid) / FILES_POSTERS_DIRTY_MARK
    private fun postersMillisMark(containerUuid: String): Path = sealedFolder(containerUuid) / FILES_POSTERS_MILLIS_MARK

    fun posterMillisMapOf(containerUuid: String): Map<String, Long> = markLock.withLock {
        val mark = postersMillisMark(containerUuid)
        if (!fileSystem.exists(mark)) return emptyMap()
        return fileSystem.read(mark) { readUtf8() }.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && '\t' in it }
            .mapNotNull { line ->
                val uuid = line.substringBefore('\t')
                val ms = line.substringAfter('\t').toLongOrNull() ?: return@mapNotNull null
                uuid to ms
            }
            .toMap()
    }

    private fun writePosterMillisMap(containerUuid: String, map: Map<String, Long>) = markLock.withLock {
        if (map.isEmpty()) fileSystem.delete(postersMillisMark(containerUuid), mustExist = false)
        else writeWhole(postersMillisMark(containerUuid)) { sink ->
            map.entries.joinToString("\n") { (u, ms) -> "$u\t$ms" }.encodeToByteArray().let { sink.write(it, 0, it.size) }
        }
    }

    fun rememberPosterMillis(containerUuid: String, uuid: String, atMillis: Long) = markLock.withLock {
        val current = posterMillisMapOf(containerUuid)
        if (current[uuid] == atMillis) return
        writePosterMillisMap(containerUuid, current + (uuid to atMillis))
    }

    fun forgetPosterMillis(containerUuid: String, uuids: Collection<String>) {
        if (uuids.isEmpty()) return
        markLock.withLock {
            val current = posterMillisMapOf(containerUuid)
            val next = current - uuids.toSet()
            if (next.size != current.size) writePosterMillisMap(containerUuid, next)
        }
    }

    fun syncedPosterDriveIdsOf(containerUuid: String): Map<String, String> = markLock.withLock {
        val mark = postersSyncMark(containerUuid)
        if (!fileSystem.exists(mark)) return emptyMap()
        return fileSystem.read(mark) { readUtf8() }.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && '\t' in it }
            .associate { line -> line.substringBefore('\t') to line.substringAfter('\t') }
    }

    private fun writeSyncedPosterDriveIds(containerUuid: String, map: Map<String, String>) = markLock.withLock {
        if (map.isEmpty()) fileSystem.delete(postersSyncMark(containerUuid), mustExist = false)
        else writeWhole(postersSyncMark(containerUuid)) { sink ->
            map.entries.joinToString("\n") { (u, id) -> "$u\t$id" }.encodeToByteArray().let { sink.write(it, 0, it.size) }
        }
    }

    fun rememberSyncedPosterDriveId(containerUuid: String, uuid: String, driveFileId: String) = markLock.withLock {
        val current = syncedPosterDriveIdsOf(containerUuid)
        if (current[uuid] == driveFileId) return
        writeSyncedPosterDriveIds(containerUuid, current + (uuid to driveFileId))
    }

    fun forgetSyncedPosterDriveIds(containerUuid: String, uuids: Collection<String>) {
        if (uuids.isEmpty()) return
        markLock.withLock {
            val current = syncedPosterDriveIdsOf(containerUuid)
            val next = current - uuids.toSet()
            if (next.size != current.size) writeSyncedPosterDriveIds(containerUuid, next)
        }
    }

    fun dirtyPosterUuidsOf(containerUuid: String): Set<String> = markLock.withLock {
        val mark = postersDirtyMark(containerUuid)
        if (!fileSystem.exists(mark)) return emptySet()
        return fileSystem.read(mark) { readUtf8() }.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    private fun writeDirtyPosters(containerUuid: String, uuids: Set<String>) = markLock.withLock {
        if (uuids.isEmpty()) fileSystem.delete(postersDirtyMark(containerUuid), mustExist = false)
        else writeWhole(postersDirtyMark(containerUuid)) { sink ->
            uuids.joinToString("\n").encodeToByteArray().let { sink.write(it, 0, it.size) }
        }
    }

    fun markPosterDirty(containerUuid: String, uuid: String) = markLock.withLock {
        val current = dirtyPosterUuidsOf(containerUuid)
        if (uuid in current) return
        writeDirtyPosters(containerUuid, current + uuid)
    }

    fun forgetDirtyPosters(containerUuid: String, uuids: Collection<String>) {
        if (uuids.isEmpty()) return
        markLock.withLock {
            val current = dirtyPosterUuidsOf(containerUuid)
            val next = current - uuids.toSet()
            if (next.size != current.size) writeDirtyPosters(containerUuid, next)
        }
    }

    // The uuids of the files sealed whole in a container's folder (its parts left out)
    fun sealedUuidsOf(containerUuid: String): List<String> {
        val folder = sealedFolder(containerUuid)
        if (!fileSystem.exists(folder)) return emptyList()
        return fileSystem.list(folder).map { it.name }.filter { it.endsWith(".nfile") }.map { it.removeSuffix(".nfile") }
    }

    // The stored names of the plain files of the data folder whose uuid part is one of these: only
    // names as the app writes them (storageFileName: the uuid in lower case, one plain extension or
    // none). Any other file that starts like one is not a note's, and is never touched
    fun plainNamesOf(uuids: Set<String>): List<String> {
        if (uuids.isEmpty() || !fileSystem.exists(root)) return emptyList()
        return fileSystem.list(root).filter { fileSystem.metadataOrNull(it)?.isRegularFile == true }.map { it.name }
            .filter { name ->
                val part = name.substringBefore('.')
                part in uuids && uuidPartOf(name) == part && (name == part || STORED_EXTENSION.matches(name.substring(part.length + 1)))
            }
    }

    fun readBytes(path: Path): ByteArray = fileSystem.read(path) { readByteArray() }

    // A file an import is about to write over, put aside and put back if the import is taken back,
    // so that a refusal leaves every file as it was (the check of K6). Only a leftover of a run that
    // was cut is ever there: no container of that uuid is here
    fun putAside(path: Path): Path = "$path.aside".toPath().also { fileSystem.atomicMove(path, it) }

    fun putBack(aside: Path, path: Path) = fileSystem.atomicMove(aside, path)

    // What an import killed after its transaction and before it deleted what it had put aside left
    fun deleteAsidesOf(containerUuid: String) {
        val folder = sealedFolder(containerUuid)
        if (fileSystem.exists(folder)) fileSystem.list(folder).filter { it.name.endsWith(".aside") }.forEach { fileSystem.delete(it, mustExist = false) }
    }

    // Written aside then put in place whole: a file cut by a crash or a full disk never shows as one
    fun <T> writeWhole(path: Path, write: (ByteSink) -> T): T = withPathLock(path) {
        path.parent?.let { fileSystem.createDirectories(it) }
        val part = "$path.part".toPath()
        try {
            val result = fileSystem.sink(part).buffer().use { sink -> write(ByteSink { buffer, offset, length -> sink.write(buffer, offset, length) }) }
            fileSystem.atomicMove(part, path)
            return@withPathLock result
        } catch (failure: Throwable) {
            fileSystem.delete(part, mustExist = false)
            throw failure
        }
    }

    suspend fun <T> writeWholeSuspend(path: Path, write: suspend (ByteSink) -> T): T = withPathMutex(path) {
        path.parent?.let { fileSystem.createDirectories(it) }
        val part = "$path.part".toPath()
        try {
            val result = fileSystem.sink(part).buffer().use { sink -> write(ByteSink { buffer, offset, length -> sink.write(buffer, offset, length) }) }
            fileSystem.atomicMove(part, path)
            result
        } catch (failure: Throwable) {
            fileSystem.delete(part, mustExist = false)
            throw failure
        }
    }

    fun <T> read(path: Path, read: (ByteSource) -> T): T =
        fileSystem.source(path).buffer().use { source -> read(ByteSource { buffer, offset, length -> source.read(buffer, offset, length) }) }

    suspend fun <T> readSuspend(path: Path, read: suspend (ByteSource) -> T): T =
        fileSystem.source(path).buffer().use { source -> read(ByteSource { buffer, offset, length -> source.read(buffer, offset, length) }) }

    fun openRandomAccess(path: Path): RandomAccessByteSource {
        val handle = fileSystem.openReadOnly(path)
        return object : RandomAccessByteSource {
            override val size: Long = try {
                handle.size()
            } catch (t: Throwable) {
                runCatching { handle.close() }
                throw t
            }

            override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int =
                handle.read(position, buffer, offset, length)

            override fun close() = handle.close()
        }
    }

    // A sink for an opened file that throws itself away: the cipher discards it on any refusal, so
    // that no start of a cut file is left in clear
    fun openedSink(path: Path): OpenedPartSink {
        path.parent?.let { fileSystem.createDirectories(it) }
        return OpenedPartSink(path)
    }

    @OptIn(ExperimentalUuidApi::class)
    inner class OpenedPartSink(private val path: Path) : OpenedFileSink {
        private val part = "$path.${Uuid.random()}.part".toPath()
        private val sink = fileSystem.sink(part).buffer()
        private var closed = false

        override fun write(buffer: ByteArray, offset: Int, length: Int) {
            sink.write(buffer, offset, length)
        }

        override fun discard() {
            close()
            fileSystem.delete(part, mustExist = false)
        }

        // How many bytes it holds so far, once closed: a download checks it against Drive's size
        fun written(): Long? {
            close()
            return fileSystem.metadataOrNull(part)?.size
        }

        // Once the cipher said the file is whole
        fun putInPlace() {
            close()
            fileSystem.atomicMove(part, path)
        }

        private fun close() {
            if (closed) return
            closed = true
            runCatching { sink.close() }
        }
    }
}

private const val FILES_LEFT_MARK = "files.left"
private const val FILES_GONE_MARK = "files.gone"
private const val GONE_TOLD = " told"

private val STORED_EXTENSION = Regex("[A-Za-z0-9]{1,16}")

// A name as storageFileName writes it: the uuid in lower case, then one plain extension or none.
// Nothing else of the data folder (the crash log, a .part, the api answers, the database) is ever a
// note's file
internal fun isAStoredName(name: String): Boolean {
    val part = name.substringBefore('.')
    return uuidPartOf(name) == part && (name == part || STORED_EXTENSION.matches(name.substring(part.length + 1)))
}

private val ANY_UUID = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")

// Every uuid a text holds, in lower case, wherever it is: a file whose uuid a text holds in any way
// is named by it. More than the embeds alone, so that a clean-up never takes a file a text still
// points at
internal fun uuidsIn(text: String, into: MutableSet<String>) {
    if ('-' !in text) return
    ANY_UUID.findAll(text).forEach { into += it.value.lowercase() }
}

// The size a file of size bytes has once sealed (SealedFileStream: a 28-byte header, then each
// 64 KiB chunk with its 16-byte tag, an empty file one empty chunk)
internal fun sealedSizeOf(size: Long): Long {
    val chunks = maxOf(1L, (size + 65_535L) / 65_536L)
    return 28L + size + 16L * chunks
}

// The uuid a stored name begins with, as storageFileName writes it, lower case: the associated
// data of the file's seal. null for any other name
@OptIn(ExperimentalUuidApi::class)
internal fun uuidPartOf(storedName: String): String? {
    val part = storedName.substringBefore('.')
    val uuid = runCatching { Uuid.parse(part) }.getOrNull() ?: return null
    return uuid.toString().takeIf { it == part.lowercase() }
}

private const val MERGE_MARK = "merge.key"
private const val MERGE_FOLDER = "merge"
private const val ARCHIVED_KEYS_FOLDER = "archived-keys"
private const val FILES_RESEALED_MARK = "files.resealed"
private const val FILES_ONLINE_ONLY_MARK = "files.online"
private const val FILES_MIGRATE_MARK = "files.migrate"
private const val FILES_POSTERS_SYNC_MARK = "posters.sync"
private const val FILES_POSTERS_DIRTY_MARK = "posters.dirty"
private const val FILES_POSTERS_MILLIS_MARK = "posters.ms"
private const val SEALED_POSTER_SHOWN_SUFFIX = ".poster.jpg"
