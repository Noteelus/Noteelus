package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.local.dao.DriveDao
import com.melanoxy.noteelus.data.local.dao.SealedDao
import com.melanoxy.noteelus.data.local.domain.entities.sealed.SEALED_CONTAINER
import com.melanoxy.noteelus.data.local.domain.entities.sealed.SEALED_KEY
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.forgetFilesGone
import com.melanoxy.noteelus.data.services.goneFileNames
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.data.vault.SealedFiles
import com.melanoxy.noteelus.data.services.WrongSizeException
import com.melanoxy.noteelus.notee.noteeMapEmbedsIn
import com.melanoxy.noteelus.notee.readNoteeEmbeds
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

// The folder of « Noteelus » that holds the files of the notes, by their stored names
const val DRIVE_ATTACHMENTS_NAME = "Attachments"
internal const val LEGACY_DRIVE_ATTACHMENTS_NAME = "Pièces jointes"

// So many files go across at once: a large video never holds back the others for long
private const val FILES_AT_ONCE = 3

// The names the app gives the files it keeps (storageFileName): a random uuid and a plain
// extension. Nothing else of the data folder, as its crash log or its key files, is ever sent or
// written by a note that names it
internal val STORED_NAME = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}(\\.[A-Za-z0-9]{1,16})?")

// Where a file a note uses and this device lacks stands with Drive. A file in no state is not
// looked for on Drive, as without an account: the pane says it is not on this device
enum class AttachmentTransfer {
    Coming, // on Drive, on its way here
    Failed, // on Drive, its download failed: the next pass or Réessayer tries again
    NotOnDrive, // not on Drive yet, as a large video still going up from another device
}

// The stored names of the files a note's embeds use, ![légende](nom.ext): only names as the app
// stores them, never an address, a path or another file of the data folder
fun attachmentNamesOf(content: String): Set<String> {
    if ("![" !in content) return emptySet()
    val names = mutableSetOf<String>()
    for (line in content.lineSequence()) {
        if ("![" !in line) continue
        readNoteeEmbeds(line.removeSuffix("\r"))?.forEach { embed ->
            if (STORED_NAME.matches(embed.dest)) names += embed.dest
        }
    }
    noteeMapEmbedsIn(content).forEach { embed ->
        if (STORED_NAME.matches(embed.dest)) names += embed.dest
    }
    return names
}

// The files of the notes, after the notes: each one a note uses goes to Drive once, by its stored
// name, which is unique; each one a live note here lacks comes from Drive. Nothing is kept of it
// in the database: each pass compares the notes, this device's folder and Drive's listing, so a pass
// cut anywhere is finished by the next. Sync never deletes a file a note may still want: one this
// device deleted itself, named by no note any more, goes to Drive's own Corbeille (deleteWhatWentHere)
internal class DriveAttachments(
    private val drive: DriveClient,
    private val dao: DriveDao,
    private val storage: FileStorageManager,
    private val transfers: MutableStateFlow<Map<String, AttachmentTransfer>>,
    // The encrypted containers' files (lot K5)
    private val vault: ContainerVault? = null,
    private val sealedDao: SealedDao? = null,
    // A crossing of the border made elsewhere waits here (a key, a place): a note this device still
    // holds sealed may be plain on another device, which names the plain copy
    private val crossingsWait: () -> Boolean = { false },
    private val onForgetGone: suspend (Set<String>) -> Unit = { storage.forgetFilesGone(it) },
) {

    // Those of the note open on the screen, which go first. The pane asks for each missing file of
    // the note on its own: the names add up, and each pass keeps those still missing
    private val first = MutableStateFlow<Set<String>>(emptySet())

    // Set by each sync of the notes, taken by the pass of the files that follows it: only that one,
    // which has every note Drive held, takes a file out of « Attachments » or looks for one in
    // Drive's Corbeille. A pass the pane asks for, or one that looks again for a file, does neither
    private val notesJustSynced = MutableStateFlow(false)

    fun notesSynced() {
        notesJustSynced.value = true
    }

    suspend fun syncOnce() {
        val rootId = dao.rootFolderId() ?: return
        syncPlainFiles(rootId)
        syncSealedFiles()
    }

    // The sealed files of the encrypted containers, by listing (§6): a sealed file cannot be found
    // by reading notes while locked. Each one here and not in its container's folder on Drive goes
    // up, each one there and not here comes down, locked or not, as bytes no key opens; one goes on
    // Drive only with its container's folder, deleted for good. The plain copy in « Attachments »
    // of a file sealed on Drive now, that no plain note here names, is deleted for good: the one
    // exception to « sync never deletes a file »
    private suspend fun syncSealedFiles() {
        val files = vault?.sealedFiles ?: return
        val sealedDao = sealedDao ?: return
        val encrypted = sealedDao.encryptedContainers().map { it.uuid }.toSet()
        // A merge whose files the disk refused after its commit ends here if the disk now takes them
        vault?.finishMergesLeft()
        // Only where this device's key file is the one on Drive (sent or taken, its row says so). A
        // container another device encrypted first is kept out of Drive here (two encryptions of
        // one container): its sealed files would go into the other's folder, and the other's come
        // here, under a key that opens neither
        val rows = sealedDao.sealedSyncRowsOfKind(SEALED_CONTAINER).filter { it.uuid in encrypted && it.fileId != null }
            .filter { sealedDao.sealedSyncRow(SEALED_KEY, it.uuid)?.fileId != null }
            // A merge of two encryptions on its way, or cut and finished at the next launch: its files
            // are not all under one key yet
            .filter { files.mergeMarkOf(it.uuid) == null }
        if (rows.isEmpty()) return
        val onDrive = drive.listSealedFiles()
        // Only once its folder turned sealed: until then a device may still read the plain copy
        val sealedOnDrive = mutableSetOf<String>()
        for (row in rows) {
            val folderId = checkNotNull(row.fileId)
            val there = onDrive.filter { folderId in it.parents && it.appProperties[DRIVE_STORED_NAME] != null }
                .groupBy { it.appProperties.getValue(DRIVE_STORED_NAME) }
                .mapValues { (_, same) -> same.minWith(compareBy<DriveFile> { it.createdTime }.thenBy { it.id }) }
            val here = files.sealedFileUuids(row.uuid)
            // Those the container's clean-up deleted here at its unlock, no note of it naming them
            // (docs/design/note-files.md). They leave Drive only while the container is open here
            // and once more named by none of its texts: a note come from Drive since may name one,
            // and locked only the key can tell. Into Drive's own Corbeille, never for good, and
            // once: a device whose copy is locked cannot judge and sends its own up again, which
            // is then neither taken down here nor taken out of Drive again (that device's own
            // unlock does it). One a note names again comes down as any file there and not here
            val gone = files.goneUuidsOf(row.uuid)
            var notToTake = gone
            // The container's texts are read again only when one is still to tell Drive, or is on
            // Drive again: one told and gone from Drive costs nothing at each pass
            if (gone.any { it in there.keys } || files.goneNotToldOf(row.uuid).isNotEmpty()) {
                val named = vault?.fileUuidsNamedNowIn(row.uuid)
                if (named != null) {
                    files.forgetGone(row.uuid, gone intersect (named + here))
                    notToTake = gone - named - here
                    val toTell = files.goneNotToldOf(row.uuid)
                    onDrive.filter { folderId in it.parents && it.appProperties[DRIVE_STORED_NAME] in toTell }.forEach { drive.trash(it.id) }
                    files.goneTold(row.uuid, toTell)
                }
            }
            for (uuid in there.keys - here - notToTake) downloadSealed(files, row.uuid, uuid, there.getValue(uuid))
            val uploaded = (here - there.keys).filter { uploadSealed(files, row.uuid, it, folderId) }
            if (!row.isOldPlainFile) sealedOnDrive += there.keys + uploaded
        }
        // The plain twins of files sealed on Drive. Not while a crossing waits here: a note moved
        // out on another device may name one, and that copy is the only one a third device can read
        if (crossingsWait()) return
        for (plain in drive.listAttachments()) {
            val stored = plain.appProperties[DRIVE_STORED_NAME] ?: continue
            if (stored.substringBefore('.').lowercase() !in sealedOnDrive) continue
            if (sealedDao.aPlainNoteNames(stored)) continue
            drive.delete(plain.id)
        }
    }

    private suspend fun downloadSealed(files: SealedFiles, containerUuid: String, uuid: String, file: DriveFile) {
        val sink = files.openedSink(files.sealedFileOf(containerUuid, uuid))
        try {
            drive.downloadTo(file.id) { channel ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = channel.readAvailable(buffer, 0, buffer.size)
                    if (count < 0) break
                    if (count > 0) sink.write(buffer, 0, count)
                }
            }
            // A download cut short is never taken for the file: the next pass tries again
            if (file.size != null && sink.written() != file.size) sink.discard() else sink.putInPlace()
        } catch (cancelled: CancellationException) {
            sink.discard()
            throw cancelled
        } catch (failed: Exception) {
            sink.discard()
            if (failed is DriveException.Offline || failed is DriveException.Unauthorized) throw failed
        }
    }

    private suspend fun uploadSealed(files: SealedFiles, containerUuid: String, uuid: String, folderId: String): Boolean {
        return try {
            val path = files.sealedFileOf(containerUuid, uuid)
            val size = files.size(path) ?: return false
            drive.uploadFile(
                "$uuid$SEALED_FILE_EXTENSION", folderId,
                mapOf(DRIVE_KIND to DRIVE_KIND_SEALED_FILE, DRIVE_STORED_NAME to uuid),
                size, SEALED_MIME_TYPE,
            ) { offset, length -> files.readPiece(path, offset, length) }
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failed: Exception) {
            if (failed is DriveException.Offline || failed is DriveException.Unauthorized) throw failed
            false
        }
    }

    private suspend fun syncPlainFiles(rootId: String) {
        val notes = dao.allNotes()
        val wanted = mutableSetOf<String>() // by the live notes, to have here
        val used = mutableSetOf<String>() // by every note, the Corbeille's too, to have on Drive
        for (note in notes) {
            val names = attachmentNamesOf(note.content)
            used += names
            if (note.deletedAt == null) wanted += names
        }
        val afterTheNotes = notesJustSynced.value
        if (afterTheNotes) deleteWhatWentHere(used)
        // Nothing to ask Drive: no note has a file
        if (used.isEmpty()) {
            notesJustSynced.value = false
            transfers.value = emptyMap()
            return
        }
        val here = used.filterTo(mutableSetOf()) { isHere(it) }
        val live = oldestCopies(drive.listAttachments())
        // One a note names, that is neither here nor on Drive, may be in Drive's Corbeille: a device
        // that knew of no note naming it deleted it (docs/design/note-files.md). Taken back
        val lost = used - here - live.keys
        val onDrive = if (lost.isEmpty() || !afterTheNotes) live else live + takenBackFromDrivesCorbeille(lost)
        notesJustSynced.value = false
        val missing = wanted - here
        first.update { asked -> asked intersect missing }
        val downloads = missing.filter { it in onDrive }
        val uploads = (used intersect here) - onDrive.keys
        transfers.value = (missing - onDrive.keys).associateWith { AttachmentTransfer.NotOnDrive } +
            downloads.associateWith { AttachmentTransfer.Coming }
        val atOnce = Semaphore(FILES_AT_ONCE)
        // Those of the open note before any other
        val firstNames = first.value
        val (firstOnes, others) = downloads.partition { it in firstNames }
        coroutineScope {
            for (name in firstOnes) launch { atOnce.withPermit { download(name, onDrive.getValue(name)) } }
        }
        val folderId = if (uploads.isEmpty()) null else attachmentsFolder(rootId)
        coroutineScope {
            for (name in others) launch { atOnce.withPermit { download(name, onDrive.getValue(name)) } }
            // One upload at a time: each holds a piece of its file in memory, and a phone's
            // upload is what its network can carry anyway
            val oneUpload = Semaphore(1)
            if (folderId != null) for (name in uploads) launch { oneUpload.withPermit { atOnce.withPermit { upload(name, folderId) } } }
        }
    }

    // The plain files the launch deleted here because no note named them (docs/design/note-files.md)
    // go from Drive too, every copy of each, into Drive's own Corbeille (which Drive empties after
    // 30 days), never for good: a device whose note names one it never downloaded takes it back
    // from there (takenBackFromDrivesCorbeille). Only those this device deleted itself, never
    // « what no note here names »: a device that misses a note would delete a file others need.
    // One a note names again since (another device's, come with this sync) or that is here again
    // stays; a device that names it and holds it sends it up again, as any file a note uses and
    // Drive lacks. Not while a crossing of the border made elsewhere waits here: a note this device
    // still holds sealed may be plain on another, which names the plain copy (the names wait)
    private suspend fun deleteWhatWentHere(used: Set<String>) {
        val gone = storage.goneFileNames()
        if (gone.isEmpty() || crossingsWait()) return
        val usedLower = used.mapTo(mutableSetOf()) { it.lowercase() }
        // A conflict this sync has just shown keeps the files of both its sides
        for (conflict in dao.conflicts()) {
            (attachmentNamesOf(conflict.localText) + attachmentNamesOf(conflict.driveText)).forEach { usedLower += it.lowercase() }
        }
        val toDelete = gone.filter { it.lowercase() !in usedLower && !isHere(it) }.mapTo(mutableSetOf()) { it.lowercase() }
        if (toDelete.isNotEmpty()) {
            for (copy in drive.listAttachments()) {
                val stored = copy.appProperties[DRIVE_STORED_NAME] ?: continue
                if (stored.lowercase() in toDelete) drive.trash(copy.id)
            }
        }
        onForgetGone(gone)
    }

    // The copies of these names in Drive's Corbeille, taken out of it: the oldest of each
    private suspend fun takenBackFromDrivesCorbeille(names: Set<String>): Map<String, DriveFile> {
        val back = mutableMapOf<String, DriveFile>()
        for (copy in drive.listTrashedAttachments().sortedWith(compareBy<DriveFile> { it.createdTime }.thenBy { it.id })) {
            val stored = copy.appProperties[DRIVE_STORED_NAME] ?: continue
            if (stored !in names || stored in back) continue
            back[stored] = drive.trash(copy.id, trashed = false)
        }
        return back
    }

    // The files of a note just opened go before the others at the next pass
    fun wantFirst(names: Set<String>) {
        first.update { it + names }
    }

    // Those the pane asked for and still missing at the last pass: the files of a note on the screen
    val asked: Set<String> get() = first.value

    private fun pathOf(name: String) = "${storage.getStoragePath()}/$name"

    private suspend fun isHere(name: String): Boolean = try {
        storage.fileExists(pathOf(name))
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        false
    }

    private suspend fun attachmentsFolder(rootId: String): String {
        val existing = drive.findAttachmentsFolder(rootId)
        if (existing != null) {
            if (existing.name == LEGACY_DRIVE_ATTACHMENTS_NAME) {
                drive.rename(existing.id, DRIVE_ATTACHMENTS_NAME)
            }
            return existing.id
        }
        return drive.createFolder(DRIVE_ATTACHMENTS_NAME, rootId, mapOf(DRIVE_KIND to DRIVE_KIND_ATTACHMENTS)).id
    }

    // A download that fails says so in the pane and is tried again at the next pass. One cut by the
    // network stops the pass: the files left wait for the next one. One that came at another size
    // than Drive's is thrown away and tried once more at once
    private suspend fun download(name: String, file: DriveFile) {
        try {
            try {
                drive.downloadTo(file.id) { storage.saveFileNamed(name, it, file.size) }
            } catch (_: WrongSizeException) {
                drive.downloadTo(file.id) { storage.saveFileNamed(name, it, file.size) }
            }
            transfers.update { it - name }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failed: Exception) {
            transfers.update { it + (name to AttachmentTransfer.Failed) }
            if (failed is DriveException.Offline || failed is DriveException.Unauthorized) throw failed
        }
    }

    // A file that cannot be read here, or that Drive refused, waits for the next pass
    private suspend fun upload(name: String, folderId: String) {
        try {
            val path = pathOf(name)
            val size = storage.fileSize(path) ?: return
            drive.uploadFile(
                name, folderId,
                mapOf(DRIVE_KIND to DRIVE_KIND_ATTACHMENT, DRIVE_STORED_NAME to name),
                size, mimeTypeOf(name),
            ) { offset, length -> storage.readPiece(path, offset, length) ?: error("the file went while it went up") }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failed: Exception) {
            if (failed is DriveException.Offline || failed is DriveException.Unauthorized) throw failed
        }
    }
}

// Two devices that sent one file at the same moment leave two copies of it, with the same bytes:
// every device takes the oldest, and the same one when two were made in the same millisecond. The
// other copy is left where it is, as sync never deletes on Drive: a device that took it before
// the first copy showed in Drive's listing may still be reading it
internal fun oldestCopies(files: List<DriveFile>): Map<String, DriveFile> = files
    .filter { it.appProperties[DRIVE_STORED_NAME] != null }
    .groupBy { it.appProperties.getValue(DRIVE_STORED_NAME) }
    .mapValues { (_, same) -> same.minWith(compareBy<DriveFile> { it.createdTime }.thenBy { it.id }) }

// What Drive is told a file is, so that its site shows it; any other is plain bytes
internal fun mimeTypeOf(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "jpg", "jpeg" -> "image/jpeg"
    "png" -> "image/png"
    "gif" -> "image/gif"
    "webp" -> "image/webp"
    "heic" -> "image/heic"
    "mp3" -> "audio/mpeg"
    "wav" -> "audio/wav"
    "m4a", "aac" -> "audio/mp4"
    "mp4", "m4v" -> "video/mp4"
    "mov" -> "video/quicktime"
    "webm" -> "video/webm"
    "pdf" -> "application/pdf"
    else -> "application/octet-stream"
}
