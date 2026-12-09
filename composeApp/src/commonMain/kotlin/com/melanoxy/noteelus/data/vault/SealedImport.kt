package com.melanoxy.noteelus.data.vault

import androidx.room3.withWriteTransaction
import com.melanoxy.noteelus.data.cipher.ByteSink
import com.melanoxy.noteelus.data.cipher.KeyFileFacts
import com.melanoxy.noteelus.data.drive.sealedFolderOf
import com.melanoxy.noteelus.data.drive.sealedNoteOf
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.sealed.ContainerKeyEntity
import com.melanoxy.noteelus.data.local.domain.model.containerColorOf
import com.melanoxy.noteelus.data.services.ZipProblem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okio.Path
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

// « Importer » of a zip that holds a sealed container's folder, as « Tout exporter » and the backup
// write it (SealedExport.kt; docs/design/encrypted-containers.md, lot K6): the container comes back
// LOCKED, with its key file, its sealed folders, notes and files exactly as exported. No byte of it
// is opened, so no password is asked: it opens with the password it had, or its recovery key. The
// only rows written are those a local encryption of a container Drive never saw would have left
// (its row, its key file, its sealed folders and notes): no sealedSync row, so Drive's pass sees a
// new sealed container and sends it as it sends one

// What came of one container folder
sealed interface SealedImportOutcome {
    // The container's name from its index.json, never a note's title
    val name: String

    data class Imported(override val name: String) : SealedImportOutcome

    // Its uuid is here already, open, locked or in the Corbeille: nothing of it came in
    data class AlreadyHere(override val name: String) : SealedImportOutcome

    // Nothing of it came in, and nothing was left half written
    data class Refused(override val name: String, val reason: SealedImportRefusal) : SealedImportOutcome
}

enum class SealedImportRefusal {
    NoKeyFile,
    KeyFileDamaged,
    NewerFormat,
    // A piece missing from its index or from the folder, a name that is no uuid, an index that does not
    // read, a piece that is cut or fails its CRC-32
    Incomplete,
    // A note or a folder of it is a row here already, in another container
    Clash,
    NoRoom,
    // iOS: no cipher here to tell a key file from damage
    Unavailable,
    Failed,
}

// One file of the folder: its size, its bytes whole (a text; refused when too big), or in pieces
class SealedPieceSource(val size: Long, val bytes: () -> ByteArray, val copyTo: (ByteSink) -> Unit)

// The files directly in one folder of a zip, by name, and its own name for the lines that say
// something of it before its index is read
class SealedFolderSource(
    val displayName: String,
    val pieces: Map<String, SealedPieceSource>,
    val zipDirPath: String = "",
)

private const val SEALED_FORMAT = 1
private const val INDEX_FILE = "index.json"
private const val FILE_HEADER = "NEF1"
// The header of a sealed file (28 bytes) and its one empty last chunk (the tag, 16)
private const val SMALLEST_SEALED_FILE = 44L
private const val LONGEST_NAME = 200
private const val CHUNK = 500

private val json = Json { ignoreUnknownKeys = true }

// A refusal found while reading, to leave by
private class Refuse(val reason: SealedImportRefusal) : Exception()

private class Folders(val uuids: List<String>, val notes: List<Pair<String, String?>>, val files: List<String>)

// A refusal is a value, nothing thrown to a caller: the explorer's snackbar says it. Never throws
// for a zip that is wrong, never opens a piece
suspend fun ContainerVault.importSealedContainer(folder: SealedFolderSource, spaceId: Long? = null): SealedImportOutcome {
    var name = folder.displayName
    if (cipher == null || files == null) return SealedImportOutcome.Refused(name, SealedImportRefusal.Unavailable)
    try {
        val index = withContext(Dispatchers.Default) { readIndex(folder) }
        name = index.index?.name?.let(::cleanName)?.ifEmpty { null } ?: name
        // The cheapest question first: a container here, whatever the rest of its folder is
        if (index.index != null && dao.containerByUuid(index.index.uuid) != null) return SealedImportOutcome.AlreadyHere(name)
        val checked = withContext(Dispatchers.Default) { checkFolder(folder, index) }
        if (isHereElsewhere(checked.folders)) return SealedImportOutcome.Refused(name, SealedImportRefusal.Clash)
        // Off the main thread: the files are inflated and written there, up to gigabytes (the check of K6)
        return withContext(NonCancellable + Dispatchers.Default) { turns.withLock { write(folder, checked, name, spaceId) } }
    } catch (refusal: Refuse) {
        return SealedImportOutcome.Refused(name, refusal.reason)
    } catch (e: CancellationException) {
        throw e
    } catch (e: ZipProblem) {
        // A piece of the zip that does not read: cut, a CRC-32 that does not hold, too big
        return SealedImportOutcome.Refused(name, SealedImportRefusal.Incomplete)
    } catch (e: okio.IOException) {
        return SealedImportOutcome.Refused(name, SealedImportRefusal.NoRoom)
    } catch (e: Exception) {
        return SealedImportOutcome.Refused(name, SealedImportRefusal.Failed)
    }
}

// What index.json said, or why it could not be read: its name still serves the line of a refusal
private class IndexRead(val index: SealedIndex?, val why: SealedImportRefusal?)

private fun readIndex(folder: SealedFolderSource): IndexRead {
    val piece = folder.pieces[INDEX_FILE] ?: return IndexRead(null, SealedImportRefusal.Incomplete)
    return try {
        val text = piece.bytes().decodeToString(throwOnInvalidSequence = true)
        val version = json.parseToJsonElement(text).jsonObject["v"]?.jsonPrimitive?.int
        when {
            version == null -> IndexRead(null, SealedImportRefusal.Incomplete)
            version > SEALED_FORMAT -> IndexRead(null, SealedImportRefusal.NewerFormat)
            else -> {
                val read = json.decodeFromString(SealedIndex.serializer(), text)
                if (read.kind != "sealed-container" || version != SEALED_FORMAT) IndexRead(null, SealedImportRefusal.Incomplete) else IndexRead(read, null)
            }
        }
    } catch (e: ZipProblem) {
        IndexRead(null, SealedImportRefusal.Incomplete)
    } catch (e: Exception) {
        IndexRead(null, SealedImportRefusal.Incomplete)
    }
}

// A name for a line: no control character, not too long
private fun cleanName(name: String): String = name.filterNot { it.isISOControl() }.trim().take(LONGEST_NAME)

private class Checked(val index: SealedIndex, val keyFile: String, val folders: Folders, val posters: List<String> = emptyList())

// Everything that can be told without writing anything: the key file, every name, the index against
// the folder both ways, every sealed piece read as one. A uuid is a canonical lower-case one, so that
// an upper-case twin cannot slip past « already here »
private fun ContainerVault.checkFolder(folder: SealedFolderSource, read: IndexRead): Checked {
    val pieces = folder.pieces
    val keyNames = pieces.keys.filter { it.endsWith(KEY_EXTENSION) }
    if (keyNames.isEmpty()) throw Refuse(SealedImportRefusal.NoKeyFile)
    read.why?.let { throw Refuse(it) }
    val index = checkNotNull(read.index)
    val uuid = index.uuid
    if (!isCanonical(uuid)) throw Refuse(SealedImportRefusal.Incomplete)
    // Only its own key file: one named for another container is none of its own
    if ("$uuid$KEY_EXTENSION" !in pieces) throw Refuse(SealedImportRefusal.NoKeyFile)
    if (keyNames.size > 1) throw Refuse(SealedImportRefusal.Incomplete)
    val keyFile = textOf(pieces.getValue("$uuid$KEY_EXTENSION"), SealedImportRefusal.KeyFileDamaged)
    when (val facts = keyFileFacts(keyFile)) {
        null -> throw Refuse(SealedImportRefusal.Unavailable)
        KeyFileFacts.Damaged -> throw Refuse(SealedImportRefusal.KeyFileDamaged)
        KeyFileFacts.NewerFormat -> throw Refuse(SealedImportRefusal.NewerFormat)
        // A key file of another container is damaged for this one, as the cipher reads it
        is KeyFileFacts.Whole -> if (facts.containerUuid != uuid) throw Refuse(SealedImportRefusal.KeyFileDamaged)
    }
    // A name of a piece is its uuid: anything else a piece-like file is damage, not a thing to skip
    val onDisk = mapOf(
        NOTE_EXTENSION to mutableSetOf<String>(),
        FOLDER_EXTENSION to mutableSetOf(),
        FILE_EXTENSION to mutableSetOf(),
        POSTER_EXTENSION to mutableSetOf(),
    )
    for (fileName in pieces.keys) {
        val extension = PIECE_EXTENSIONS.firstOrNull { fileName.endsWith(it) } ?: continue
        if (extension == KEY_EXTENSION) continue
        val stem = fileName.removeSuffix(extension)
        if (!isCanonical(stem)) throw Refuse(SealedImportRefusal.Incomplete)
        onDisk.getValue(extension) += stem
    }
    val folderUuids = index.folders
    val noteUuids = index.notes.map { it.uuid }
    if (listOf(folderUuids, noteUuids, index.files).any { list -> list.any { !isCanonical(it) } || list.toSet().size != list.size }) {
        throw Refuse(SealedImportRefusal.Incomplete)
    }
    if (index.notes.any { it.folder != null && it.folder !in folderUuids }) throw Refuse(SealedImportRefusal.Incomplete)
    if (folderUuids.toSet() != onDisk.getValue(FOLDER_EXTENSION) || noteUuids.toSet() != onDisk.getValue(NOTE_EXTENSION) ||
        index.files.toSet() != onDisk.getValue(FILE_EXTENSION)
    ) {
        throw Refuse(SealedImportRefusal.Incomplete)
    }
    for (fileUuid in index.files) if (pieces.getValue("$fileUuid$FILE_EXTENSION").size < SMALLEST_SEALED_FILE) throw Refuse(SealedImportRefusal.Incomplete)
    // Each folder and note reads as one, now: a piece that does not is found before a byte is written
    for (folderUuid in folderUuids) folderPieceOf(pieces.getValue("$folderUuid$FOLDER_EXTENSION"))
    for (noteUuid in noteUuids) notePieceOf(pieces.getValue("$noteUuid$NOTE_EXTENSION"))
    val posters = onDisk.getValue(POSTER_EXTENSION).sorted()
    return Checked(index, keyFile, Folders(folderUuids, index.notes.map { it.uuid to it.folder }, index.files), posters)
}

private const val KEY_EXTENSION = ".nkey"
private const val NOTE_EXTENSION = ".nnote"
private const val FOLDER_EXTENSION = ".nfolder"
private const val FILE_EXTENSION = ".nfile"
private const val POSTER_EXTENSION = ".nposter"
private val PIECE_EXTENSIONS = listOf(KEY_EXTENSION, NOTE_EXTENSION, FOLDER_EXTENSION, FILE_EXTENSION, POSTER_EXTENSION)

// A piece's text, UTF-8 or the refusal given
private fun textOf(piece: SealedPieceSource, otherwise: SealedImportRefusal): String =
    try {
        piece.bytes().decodeToString(throwOnInvalidSequence = true)
    } catch (e: ZipProblem) {
        throw e
    } catch (e: Exception) {
        throw Refuse(otherwise)
    }

private fun folderPieceOf(piece: SealedPieceSource): ByteArray {
    val text = textOf(piece, SealedImportRefusal.Incomplete)
    return sealedFolderOf(text)?.takeIf { it.isNotEmpty() } ?: throw Refuse(formatRefusal(text))
}

private fun notePieceOf(piece: SealedPieceSource): Pair<ByteArray, ByteArray> {
    val text = textOf(piece, SealedImportRefusal.Incomplete)
    val read = sealedNoteOf(text)?.takeIf { it.head.isNotEmpty() && it.body.isNotEmpty() } ?: throw Refuse(formatRefusal(text))
    return read.head to read.body
}

// A piece that does not read: of a newer format when its « v » says so, damaged otherwise
private fun formatRefusal(text: String): SealedImportRefusal {
    val version = runCatching { json.parseToJsonElement(text).jsonObject["v"]?.jsonPrimitive?.int }.getOrNull()
    return if (version != null && version > SEALED_FORMAT) SealedImportRefusal.NewerFormat else SealedImportRefusal.Incomplete
}

@OptIn(ExperimentalUuidApi::class)
private fun isCanonical(uuid: String): Boolean = runCatching { Uuid.parse(uuid).toString() == uuid }.getOrDefault(false)

// A folder or a note of it is a row of another container here (the unique indexes would refuse it
// in the middle of the transaction)
private suspend fun ContainerVault.isHereElsewhere(folders: Folders): Boolean {
    val folderUuids = folders.uuids
    val noteUuids = folders.notes.map { it.first }
    return folderUuids.chunked(CHUNK).any { dao.folderUuidsAmong(it).isNotEmpty() } ||
        noteUuids.chunked(CHUNK).any { dao.noteUuidsAmong(it).isNotEmpty() }
}

// In the vault's turn, inside no lock of the session: a container that is not here yet has no open
// note to save, and nothing of it can be locked, unlocked, encrypted or removed meanwhile. The files
// first, their mark on the disk before them (the container waits for them as after any sealed note
// that comes: a note may name a plain file this device holds, and its only copy would be that one),
// then one transaction; what was made is taken back when anything fails
private suspend fun ContainerVault.write(folder: SealedFolderSource, checked: Checked, name: String, spaceId: Long? = null): SealedImportOutcome {
    val files = checkNotNull(files)
    val index = checked.index
    val uuid = index.uuid
    if (dao.containerByUuid(uuid) != null) return SealedImportOutcome.AlreadyHere(name)
    val markWasThere = files.filesAreLeft(uuid)
    // sealed/ itself, made by the first import of a device that has no sealed file yet
    val sealedRoot = files.sealedFolder(uuid).parent
    val rootWasThere = sealedRoot != null && files.exists(sealedRoot)
    val made = mutableListOf<Path>()
    // A file that was there (a leftover of a cut run) is put aside, not written over: put back when
    // the import is taken back, so that a refusal leaves every file as it was (the check of K6)
    val asides = mutableListOf<Pair<Path, Path>>()
    fun takeBack() {
        made.forEach { runCatching { files.delete(it) } }
        asides.forEach { (path, aside) -> runCatching { files.putBack(aside, path) } }
        if (!markWasThere) runCatching { files.noFilesLeft(uuid) }
        runCatching { files.deleteFolderIfEmpty(files.sealedFolder(uuid)) }
        if (!rootWasThere && sealedRoot != null) runCatching { files.deleteFolderIfEmpty(sealedRoot) }
    }
    try {
        sealedNotesCome(uuid)
        for (fileUuid in index.files.sorted()) {
            val path = files.sealedFileOf(uuid, fileUuid)
            if (files.exists(path)) asides += path to files.putAside(path)
            made += path
            copyFile(files, folder.pieces.getValue("$fileUuid$FILE_EXTENSION"), path)
        }
        for (posterUuid in checked.posters) {
            val posterPiece = folder.pieces["$posterUuid$POSTER_EXTENSION"] ?: continue
            val posterPath = files.sealedPosterOf(uuid, posterUuid)
            if (files.exists(posterPath)) asides += posterPath to files.putAside(posterPath)
            made += posterPath
            files.writeWhole(posterPath) { sink ->
                val bytes = posterPiece.bytes()
                sink.write(bytes, 0, bytes.size)
            }
        }
        if (!insertRows(folder, checked, name, spaceId)) {
            takeBack()
            return SealedImportOutcome.AlreadyHere(name)
        }
        asides.forEach { (_, aside) -> runCatching { files.delete(aside) } }
        changed()
        return SealedImportOutcome.Imported(name)
    } catch (failure: Throwable) {
        takeBack()
        throw failure
    }
}

// A sealed file put in place whole, never a start of it: its header is looked at as it goes by
private fun copyFile(files: SealedFiles, piece: SealedPieceSource, path: Path) {
    files.writeWhole(path) { sink ->
        val header = ByteArray(FILE_HEADER.length)
        var seen = 0L
        piece.copyTo { buffer, offset, length ->
            if (seen < header.size) {
                val take = minOf(header.size - seen.toInt(), length)
                buffer.copyInto(header, seen.toInt(), offset, offset + take)
            }
            seen += length
            sink.write(buffer, offset, length)
        }
        if (seen < SMALLEST_SEALED_FILE || !header.contentEquals(FILE_HEADER.encodeToByteArray())) throw Refuse(SealedImportRefusal.Incomplete)
    }
}

// false when a container of this uuid came meanwhile (Drive's pass): nothing was written
private suspend fun ContainerVault.insertRows(folder: SealedFolderSource, checked: Checked, name: String, spaceId: Long? = null): Boolean {
    val index = checked.index
    val uuid = index.uuid
    val driveDao = database.driveDao()
    val now: Instant = Clock.System.now()
    return database.withWriteTransaction {
        // Read again inside: a container that came meanwhile (Drive's pass) is left alone
        if (dao.containerByUuid(uuid) != null) return@withWriteTransaction false
        // Its row first, encrypted from its first write: the database refuses a sealed row in a plain one
        val containerId = driveDao.insertContainer(
            ContainerEntity(
                name = name, color = containerColorOf(index.color), uuid = uuid, isEncrypted = true,
                isKeychain = index.keychain,
                position = driveDao.nextContainerPosition(spaceId), spaceId = spaceId, updatedInstant = now, creationInstant = now,
            )
        )
        dao.upsertKey(ContainerKeyEntity(uuid, checked.keyFile))
        // What Drive's pass still remembered of a container deleted for good here and brought back: its
        // rows of sealed items it had in sync, its conflicts (sealed bytes) and its folder to delete for
        // good go, so that it is a new container to the pass, whose notes are compared with Drive's and
        // never pushed over them as edits of a base this device no longer has. What it remembered of the
        // plain files of before an encryption (isOldPlainFile, the files to delete for good of kinds note
        // and folder) STAYS: they are what a local encryption leaves, and they are the only way those
        // files, readable on Drive, are deleted for good. The plain sync rows hold text and are not touched
        val accountKey = dao.accountKeyOfContainer(containerId).orEmpty()
        dao.deleteSealedSyncRowsButOldPlainFiles(uuid, accountKey)
        dao.deleteSealedConflictsOf(uuid, accountKey)
        dao.deleteStaleDeletionsOf(uuid, accountKey)
        // In the order of the index, which is the order of creation: that is the position they get
        val folderIds = mutableMapOf<String, Long>()
        checked.folders.uuids.forEachIndexed { position, folderUuid ->
            val head = folderPieceOf(folder.pieces.getValue("$folderUuid$FOLDER_EXTENSION"))
            folderIds[folderUuid] = dao.insertFolder(
                FolderEntity(
                    name = "", uuid = folderUuid, updatedInstant = EPOCH, creationInstant = EPOCH, position = position,
                    containerId = containerId, sealedHead = head,
                )
            )
        }
        val next = mutableMapOf<String?, Int>()
        for ((noteUuid, folderUuid) in checked.folders.notes) {
            val (head, body) = notePieceOf(folder.pieces.getValue("$noteUuid$NOTE_EXTENSION"))
            val position = next.getOrElse(folderUuid) { 0 }
            next[folderUuid] = position + 1
            dao.insertNote(
                NoteEntity(
                    folderId = folderUuid?.let { folderIds.getValue(it) }, containerId = if (folderUuid == null) containerId else null,
                    title = "", content = "", uuid = noteUuid, creationInstant = EPOCH, updatedInstant = EPOCH,
                    position = position, sealedHead = head, sealedBody = body,
                )
            )
        }
        true
    }
}

private val EPOCH = Instant.fromEpochMilliseconds(0)
