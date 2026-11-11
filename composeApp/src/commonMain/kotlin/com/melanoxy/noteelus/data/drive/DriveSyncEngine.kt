package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.local.dao.DriveDao
import com.melanoxy.noteelus.data.local.dao.SyncedNoteRow
import com.melanoxy.noteelus.data.local.domain.entities.drive.DriveConflictEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.FolderSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.NoteSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.repository.noteRepository.NoteEditorSession
import kotlin.time.Clock
import kotlin.time.Instant

const val DRIVE_ROOT_NAME = "Noteelus"
const val NOTE_FILE_EXTENSION = ".md" // as Tout exporter names them

// A folder in the Corbeille stays a folder on Drive, marked: Drive's own trash would take its
// notes with it. A folder deleted for good goes to Drive's trash, marked gone, so that no device
// takes it for a folder in the Corbeille
private const val FOLDER_DELETED = "deleted"
private const val FOLDER_GONE = "gone"

// When the note was last edited, by the device that sent it: Drive's own time is when it was sent,
// and « keep the most recent » is about the edits
private const val NOTE_EDITED_AT = "editedAt"

// A note on one side, what sync compares with its sync row
internal data class NoteState(val title: String, val content: String, val folderUuid: String, val deleted: Boolean)

internal data class FolderState(val name: String, val deleted: Boolean)

fun noteFileName(title: String) = title + NOTE_FILE_EXTENSION

fun noteTitleOf(fileName: String) = fileName.removeSuffix(NOTE_FILE_EXTENSION)

private object Clash

// Each part as the side that changed it left it, both sides' when they agree
private fun <T> mergedPart(base: T, local: T, drive: T): Any? = when {
    local == base -> drive
    drive == base -> local
    local == drive -> local
    else -> Clash
}

// Folders hold no text: their changes always go together. A name changed on both sides keeps this
// device's, and a folder renamed on one side stays out of the Corbeille
internal fun mergeFolderStates(base: FolderState, local: FolderState, drive: FolderState): FolderState {
    val name = mergedPart(base.name, local.name, drive.name).let { if (it === Clash) local.name else it as String }
    val trashedHere = !base.deleted && local.deleted && !drive.deleted
    val trashedThere = !base.deleted && drive.deleted && !local.deleted
    val renamedAgainst = (trashedHere && drive.name != base.name) || (trashedThere && local.name != base.name)
    return FolderState(name, (mergedPart(base.deleted, local.deleted, drive.deleted) as Boolean) && !renamedAgainst)
}

private fun SyncedNoteRow.state() = NoteState(title, content, folderUuid, deletedAt != null)

private fun NoteSyncEntity.state() = NoteState(title, content, folderUuid, deleted)

private val DriveFile.uuid: String? get() = appProperties[DRIVE_UUID]

private val DriveFile.editedAt: Long
    get() = appProperties[NOTE_EDITED_AT]?.toLongOrNull() ?: modifiedTime.toEpochMilliseconds()

private val DriveFile.folderState get() = FolderState(name, trashed || appProperties[FOLDER_DELETED] == "1")

// What sync can see of Drive in one listing: the folders of the « Noteelus » folder and the notes
// in them, by uuid. A note whose synced file sits elsewhere (moved by hand on Drive) is left alone
// on both sides: from there it could only look deleted. A file sync no longer knows, as in an old
// « Noteelus » folder, counts for nothing, so that the note goes to the new one
private class DriveTree(rootId: String, files: List<DriveFile>, noteFileIds: Map<String, String>, folderFileIds: Map<String, String>) {
    val folders: Map<String, DriveFile>
    val folderUuidOfFile: Map<String, String>
    val notes: Map<String, DriveFile>
    val elsewhere: Set<String>

    init {
        folders = files
            .filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_FOLDER && rootId in it.parents && it.appProperties[FOLDER_GONE] != "1" }
            .byUuid(folderFileIds)
        folderUuidOfFile = folders.entries.associate { (uuid, file) -> file.id to uuid }
        val noteFiles = files.filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_NOTE }
        notes = noteFiles.filter { file -> file.parents.any { it in folderUuidOfFile } }.byUuid(noteFileIds)
        elsewhere = noteFiles.filter { it.uuid != null && noteFileIds[it.uuid] == it.id }.mapNotNull { it.uuid }.toSet() - notes.keys
    }

    fun folderUuidOf(note: DriveFile): String = note.parents.firstNotNullOf { folderUuidOfFile[it] }

    // Two files with one uuid (a copy made on Drive): the one sync knows, otherwise the oldest
    private fun List<DriveFile>.byUuid(knownFileIds: Map<String, String>): Map<String, DriveFile> {
        return filter { it.uuid != null }.groupBy { it.uuid!! }.mapValues { (uuid, same) ->
            same.firstOrNull { it.id == knownFileIds[uuid] } ?: same.minBy { it.createdTime }
        }
    }
}

// One sync, both ways, by uuid. A side changed since the last sync is one that differs from the
// sync row; a note changed on both is set aside as a conflict and written on neither. Every change
// is saved in the sync rows as soon as Drive took it, so a sync cut anywhere picks up where it was
internal class DriveSyncEngine(
    private val drive: DriveClient,
    private val dao: DriveDao,
    private val session: NoteEditorSession,
    private val clock: Clock = Clock.System,
) {

    suspend fun syncOnce() {
        session.flush()
        val rootId = root()
        // The whole listing before anything is written: a deletion is only ever read from all of it
        val files = drive.listItems()
        val tree = DriveTree(
            rootId,
            files,
            dao.noteSyncRows().associate { it.uuid to it.fileId },
            dao.folderSyncRows().associate { it.uuid to it.fileId },
        )
        val createdFolders = syncFolders(rootId, tree)
        val deletedOnDrive = syncNotes(tree, tree.folders.mapValues { it.value.id } + createdFolders)
        finishFolders(tree, createdFolders.keys, deletedOnDrive)
    }

    private fun now(): Long = clock.now().toEpochMilliseconds()

    private suspend fun root(): String {
        val root = drive.findRoot() ?: drive.createFolder(DRIVE_ROOT_NAME, null, mapOf(DRIVE_KIND to DRIVE_KIND_ROOT))
        if (dao.rootFolderId() != root.id) dao.startOverWithRoot(root.id)
        return root.id
    }

    // ---- FOLDERS ----

    // The file ids of the folders it made
    private suspend fun syncFolders(rootId: String, tree: DriveTree): Map<String, String> {
        val created = mutableMapOf<String, String>()
        val locals = dao.allFolders().associateBy { it.uuid }
        val bases = dao.folderSyncRows().associateBy { it.uuid }
        for (uuid in locals.keys + bases.keys + tree.folders.keys) {
            val local = locals[uuid]
            val base = bases[uuid]
            val remote = tree.folders[uuid]
            when {
                // Deleted for good on one side: settled once the notes are, in finishFolders
                local == null -> if (base == null && remote != null) importFolder(uuid, remote)
                remote == null -> if (base == null) created[uuid] = createFolder(rootId, local)
                else -> mergeFolder(local, base, remote)
            }
        }
        return created
    }

    private suspend fun createFolder(rootId: String, local: FolderEntity): String {
        val deleted = local.deletedAt != null
        val properties = mapOf(DRIVE_KIND to DRIVE_KIND_FOLDER, DRIVE_UUID to local.uuid) + (if (deleted) mapOf(FOLDER_DELETED to "1") else emptyMap())
        val file = drive.createFolder(local.name, rootId, properties)
        dao.upsertFolderSyncRow(FolderSyncEntity(local.uuid, file.id, local.name, deleted))
        return file.id
    }

    private suspend fun importFolder(uuid: String, remote: DriveFile) {
        val state = remote.folderState
        dao.insertFolder(
            FolderEntity(
                name = state.name,
                uuid = uuid,
                deletedAt = if (state.deleted) remote.modifiedTime else null,
                updatedInstant = remote.modifiedTime,
                creationInstant = remote.createdTime,
                position = dao.nextFolderPosition(),
            )
        )
        dao.upsertFolderSyncRow(FolderSyncEntity(uuid, remote.id, state.name, state.deleted))
    }

    private suspend fun mergeFolder(local: FolderEntity, base: FolderSyncEntity?, remote: DriveFile) {
        val localState = FolderState(local.name, local.deletedAt != null)
        val driveState = remote.folderState
        // No sync row, from a sync cut before it was saved: this device's
        val merged = mergeFolderStates(base?.let { FolderState(it.name, it.deleted) } ?: driveState, localState, driveState)
        if (merged != localState) {
            val deletedAt = if (merged.deleted) now() else null
            val written = dao.updateFolderIfUnchanged(local.id, merged.name, deletedAt, now(), local.name, local.deletedAt?.toEpochMilliseconds())
            if (written == 0) return
        }
        if (merged != driveState) {
            drive.update(
                remote.id,
                name = merged.name,
                trashed = if (remote.trashed && !merged.deleted) false else null,
                appProperties = mapOf(FOLDER_DELETED to if (merged.deleted) "1" else null),
            )
        }
        val row = FolderSyncEntity(local.uuid, remote.id, merged.name, merged.deleted)
        if (row != base) dao.upsertFolderSyncRow(row)
    }

    // Folders deleted for good on one side, once their notes are settled. Never a folder that still
    // holds a note somewhere: it comes back instead, with its notes. One made in this sync is not in
    // the listing, read before it was
    private suspend fun finishFolders(tree: DriveTree, created: Set<String>, deletedOnDrive: Set<String>) {
        val locals = dao.allFolders().associateBy { it.uuid }
        for (base in dao.folderSyncRows().filter { it.uuid !in created }) {
            val local = locals[base.uuid]
            val remote = tree.folders[base.uuid]
            when {
                local == null && remote == null -> dao.deleteFolderSyncRow(base.uuid)
                local == null -> {
                    val holdsNotes = tree.notes.values.any { remote!!.id in it.parents && it.uuid !in deletedOnDrive }
                    if (!holdsNotes) drive.update(remote!!.id, trashed = true, appProperties = mapOf(FOLDER_GONE to "1"))
                    dao.deleteFolderSyncRow(base.uuid)
                }
                remote == null -> {
                    // One still holding a note goes to Drive again, at the next sync
                    dao.deleteFolderIfEmpty(local.id)
                    dao.deleteFolderSyncRow(base.uuid)
                }
            }
        }
        dao.restoreFoldersOfLiveNotes(now())
    }

    // ---- NOTES ----

    // folderFileIds: the folders on Drive now, by uuid. A note whose folder is not there waits for it
    private class Pass(val tree: DriveTree, val folderFileIds: Map<String, String>, val folderIds: Map<String, Long>) {
        val deletedOnDrive = mutableSetOf<String>()
    }

    private suspend fun syncNotes(tree: DriveTree, folderFileIds: Map<String, String>): Set<String> {
        val pass = Pass(tree, folderFileIds, dao.allFolders().associate { it.uuid to it.id })
        val locals = dao.allNotes().associateBy { it.uuid }
        val bases = dao.noteSyncRows().associateBy { it.uuid }
        val conflicts = dao.conflicts().associateBy { it.noteUuid }
        for (uuid in locals.keys + bases.keys + tree.notes.keys) {
            if (uuid in tree.elsewhere) continue
            val local = locals[uuid]
            if (uuid in conflicts) {
                val conflict = conflicts.getValue(uuid)
                val mergedByHand = conflict.mergingByHand && local != null && !hasConflictMarkers(local.content)
                if (!mergedByHand) continue
                // Its sync row is Drive's side already: the merged text goes as an edit made here
                dao.deleteConflict(uuid)
            }
            pass.syncNote(uuid, local, bases[uuid], tree.notes[uuid])
        }
        return pass.deletedOnDrive
    }

    private suspend fun Pass.syncNote(uuid: String, local: SyncedNoteRow?, base: NoteSyncEntity?, remote: DriveFile?) {
        when {
            base == null -> when {
                local != null && remote == null -> createNote(local)
                local == null && remote != null -> importNote(uuid, remote)
                // A uuid on both sides with no sync row: a sync cut before the row was saved
                local != null && remote != null -> {
                    val localState = local.state()
                    val driveState = driveState(remote, drive.download(remote.id))
                    when {
                        driveState == localState -> saveRow(uuid, remote, driveState)
                        driveState.content == localState.content -> push(uuid, localState, remote, driveState, local.updatedInstant)
                        else -> setAside(uuid, local, remote, driveState)
                    }
                }
            }
            local == null && remote == null -> dao.deleteNoteSyncRow(uuid)
            // Deleted for good here
            local == null -> {
                if (remote!!.revision == base.revision && driveState(remote, base.content) == base.state()) {
                    // Another device's edit since the listing: the note comes back at the next sync
                    if (changedSinceTheListing(remote)) return
                    drive.delete(remote.id)
                    dao.deleteNoteSyncRow(uuid)
                    deletedOnDrive += uuid
                } else {
                    // Changed on Drive since: it comes back rather than that change being lost
                    dao.deleteNoteSyncRow(uuid)
                    importNote(uuid, remote)
                }
            }
            // Deleted for good on Drive
            remote == null -> when {
                // In the Corbeille since Drive deleted it: it goes to Drive again only once restored or edited
                base.fileId.isEmpty() -> if (local.state() != base.state()) {
                    dao.deleteNoteSyncRow(uuid)
                    createNote(local)
                }
                local.state() == base.state() -> dropLocal(local)
                else -> setAsideGone(uuid, local, base)
            }
            else -> {
                val baseState = base.state()
                val localState = local.state()
                val contentChangedOnDrive = remote.revision != base.revision
                val localChanged = localState != baseState
                if (!localChanged && !contentChangedOnDrive && driveState(remote, base.content) == baseState) return
                val driveState = driveState(remote, if (contentChangedOnDrive) drive.download(remote.id) else base.content)
                val driveChanged = driveState != baseState
                // The owner's rule: changed on both sides is a conflict, whatever changed, unless
                // both sides ended up the same, as after a sync cut once Drive had taken the change
                val merged = when {
                    !driveChanged -> localState
                    !localChanged || localState == driveState -> driveState
                    else -> null
                }
                if (merged == null) {
                    setAside(uuid, local, remote, driveState)
                    return
                }
                val editedAt = when {
                    !driveChanged -> local.updatedInstant
                    !localChanged -> remote.editedAt
                    else -> maxOf(local.updatedInstant, remote.editedAt)
                }
                if (merged != localState && !pull(local, merged, editedAt)) return
                if (merged != driveState) push(uuid, merged, remote, driveState, editedAt) else saveRow(uuid, remote, merged)
            }
        }
    }

    private fun Pass.driveState(remote: DriveFile, content: String) =
        NoteState(noteTitleOf(remote.name), content, tree.folderUuidOf(remote), remote.trashed)

    private suspend fun saveRow(uuid: String, file: DriveFile, state: NoteState) {
        dao.upsertNoteSyncRow(NoteSyncEntity(uuid, file.id, file.revision, state.title, state.content, state.folderUuid, state.deleted))
    }

    private suspend fun Pass.createNote(local: SyncedNoteRow) {
        val state = local.state()
        val parent = folderFileIds[state.folderUuid] ?: return // its folder is not on Drive yet
        val properties = mapOf(DRIVE_KIND to DRIVE_KIND_NOTE, DRIVE_UUID to local.uuid, NOTE_EDITED_AT to local.updatedInstant.toString())
        val file = drive.createFile(noteFileName(state.title), parent, properties, state.content)
        val created = state.copy(deleted = false)
        saveRow(local.uuid, file, created)
        if (state.deleted) push(local.uuid, state, file, created, local.updatedInstant)
    }

    private suspend fun Pass.importNote(uuid: String, remote: DriveFile) {
        val folderUuid = tree.folderUuidOf(remote)
        val folderId = folderIds[folderUuid] ?: return
        val state = driveState(remote, drive.download(remote.id))
        dao.insertNote(
            NoteEntity(
                folderId = folderId,
                title = state.title,
                content = state.content,
                uuid = uuid,
                creationInstant = remote.createdTime,
                updatedInstant = Instant.fromEpochMilliseconds(remote.editedAt),
                deletedAt = if (state.deleted) remote.modifiedTime else null,
                position = dao.nextNotePosition(folderId),
            )
        )
        saveRow(uuid, remote, state)
    }

    // A text sent over one another device sent since the listing would be lost: the next sync
    // sees both changes instead
    private suspend fun changedSinceTheListing(remote: DriveFile): Boolean {
        val now = drive.revision(remote.id)
        return now != null && now != remote.revision
    }

    private suspend fun Pass.push(uuid: String, target: NoteState, remote: DriveFile, driveState: NoteState, editedAt: Long) {
        val parent = folderFileIds[target.folderUuid] ?: return
        if (target.content != driveState.content && changedSinceTheListing(remote)) return
        val moved = target.folderUuid != driveState.folderUuid
        val file = drive.update(
            remote.id,
            name = noteFileName(target.title).takeIf { target.title != driveState.title },
            trashed = target.deleted.takeIf { it != driveState.deleted },
            moveFrom = folderFileIds[driveState.folderUuid].takeIf { moved },
            moveTo = parent.takeIf { moved },
            content = target.content.takeIf { it != driveState.content },
            appProperties = mapOf(NOTE_EDITED_AT to editedAt.toString()),
        )
        saveRow(uuid, file, target)
    }

    // Drive's side into the note, only over what sync read: an edit made since, even keys not saved
    // yet, writes nothing, and the next sync sees both changes
    private suspend fun Pass.pull(read: SyncedNoteRow, target: NoteState, editedAt: Long): Boolean {
        val folderId = folderIds[target.folderUuid] ?: return false
        return session.holdForDrive { writeNote(read, target, folderId, editedAt) }
    }

    // Inside holdForDrive
    private suspend fun writeNote(read: SyncedNoteRow, target: NoteState, folderId: Long, editedAt: Long): Boolean {
        var content = read.content
        if (session.openNoteId == read.id) {
            if (target.deleted && read.deletedAt == null) {
                if (!session.leaveOpenNote(read.id, read.content)) return false
            } else if (target.content != read.content) {
                if (!session.replaceOpenText(read.id, read.content, target.content)) return false
                content = target.content // saved by the session
            }
        }
        val deletedAt = if (target.deleted) read.deletedAt ?: now() else null
        val written = dao.updateNoteIfUnchanged(
            read.id, target.title, target.content, folderId, deletedAt, editedAt,
            read.title, content, read.folderId, read.deletedAt,
        ) == 1
        if (written && folderId != read.folderId) session.noteMoved(read.id, folderId)
        return written
    }

    // Deleted for good on Drive, unchanged here: a note of the Corbeille goes for good too, a live
    // one only to the Corbeille, where the owner can still take it back. Its sync row then has no
    // file, so that it is not sent to Drive again while it stays there
    private suspend fun dropLocal(local: SyncedNoteRow) {
        if (local.deletedAt != null) {
            val deleted = session.holdForDrive { dao.deleteTrashedNoteIfUnchanged(local.id, local.title, local.content) == 1 }
            if (deleted) dao.deleteNoteSyncRow(local.uuid)
            return
        }
        val now = now()
        val trashed = session.holdForDrive {
            if (session.openNoteId == local.id && !session.leaveOpenNote(local.id, local.content)) return@holdForDrive false
            dao.updateNoteIfUnchanged(
                local.id, local.title, local.content, local.folderId, now, now,
                local.title, local.content, local.folderId, null,
            ) == 1
        }
        if (trashed) {
            dao.upsertNoteSyncRow(NoteSyncEntity(local.uuid, "", "", local.title, local.content, local.folderUuid, deleted = true))
        }
    }

    private suspend fun setAside(uuid: String, local: SyncedNoteRow, remote: DriveFile, driveState: NoteState) {
        dao.upsertConflict(
            DriveConflictEntity(
                noteUuid = uuid,
                localTitle = local.title,
                localText = local.content,
                localDeleted = local.deletedAt != null,
                localMillis = local.updatedInstant,
                driveFileId = remote.id,
                driveRevision = remote.revision,
                driveTitle = driveState.title,
                driveText = driveState.content,
                driveFolderUuid = driveState.folderUuid,
                driveDeleted = driveState.deleted,
                driveMillis = remote.editedAt,
            )
        )
    }

    // Edited here, deleted for good on Drive: Drive's side is the note as it was at its last sync
    private suspend fun setAsideGone(uuid: String, local: SyncedNoteRow, base: NoteSyncEntity) {
        dao.upsertConflict(
            DriveConflictEntity(
                noteUuid = uuid,
                localTitle = local.title,
                localText = local.content,
                localDeleted = local.deletedAt != null,
                localMillis = local.updatedInstant,
                driveFileId = null,
                driveRevision = base.revision,
                driveTitle = base.title,
                driveText = base.content,
                driveFolderUuid = base.folderUuid,
                driveDeleted = true,
                driveMillis = null,
            )
        )
    }

    // ---- CONFLICTS ----

    // Each choice only rewrites the sync row and drops the conflict: the next sync then sends or
    // brings the side kept, as for any change made on one side only
    suspend fun resolve(uuid: String, choice: ConflictChoice) {
        val conflict = dao.conflict(uuid) ?: return
        val local = dao.note(uuid)
        when (choice) {
            ConflictChoice.ThisDevice -> keepThisDevice(conflict)
            ConflictChoice.MostRecent -> {
                val localMillis = local?.updatedInstant ?: conflict.localMillis
                if ((conflict.driveMillis ?: Long.MIN_VALUE) > localMillis) keepDrive(conflict, local) else keepThisDevice(conflict)
            }
            ConflictChoice.MergeByHand -> if (local == null) keepDrive(conflict, null) else mergeByHand(conflict, local)
        }
    }

    // The sync row becomes Drive's side, so this device's note is the only change
    private suspend fun setRowToDriveSide(conflict: DriveConflictEntity) {
        val fileId = conflict.driveFileId
        if (fileId == null) {
            dao.deleteNoteSyncRow(conflict.noteUuid) // Drive has no file left: the note goes as a new one
        } else {
            dao.upsertNoteSyncRow(
                NoteSyncEntity(
                    conflict.noteUuid, fileId, conflict.driveRevision, conflict.driveTitle,
                    conflict.driveText, conflict.driveFolderUuid, conflict.driveDeleted,
                )
            )
        }
    }

    private suspend fun keepThisDevice(conflict: DriveConflictEntity) {
        setRowToDriveSide(conflict)
        dao.deleteConflict(conflict.noteUuid)
    }

    // The sync row becomes this device's note, with no revision Drive can have, so Drive's side is
    // the only change
    private suspend fun keepDrive(conflict: DriveConflictEntity, local: SyncedNoteRow?) {
        if (local == null) {
            dao.deleteNoteSyncRow(conflict.noteUuid) // gone here: Drive's comes back as a new note
        } else if (conflict.driveFileId == null && conflict.driveMillis == null) {
            dropLocal(local) // Drive's side is a deletion for good
        } else if (conflict.driveFileId == null) {
            // Its file went with an old « Noteelus » folder: Drive's text is only in the conflict
            if (!writeDriveSide(conflict)) return
            dao.deleteNoteSyncRow(conflict.noteUuid)
        } else {
            dao.upsertNoteSyncRow(
                NoteSyncEntity(
                    conflict.noteUuid, conflict.driveFileId.orEmpty(), "", local.title,
                    local.content, local.folderUuid, local.deletedAt != null,
                )
            )
        }
        dao.deleteConflict(conflict.noteUuid)
    }

    // Drive's side of the conflict into the note, as a download is. false when keys typed since win
    private suspend fun writeDriveSide(conflict: DriveConflictEntity): Boolean {
        val folderIds = dao.allFolders().associate { it.uuid to it.id }
        val target = NoteState(conflict.driveTitle, conflict.driveText, conflict.driveFolderUuid, conflict.driveDeleted)
        val written = session.holdForDrive {
            val read = dao.note(conflict.noteUuid) ?: return@holdForDrive false
            writeNote(read, target, folderIds[target.folderUuid] ?: read.folderId, conflict.driveMillis ?: now())
        }
        if (written) dao.restoreFoldersOfLiveNotes(now())
        return written
    }

    // Both texts in the note, out of the Corbeille, as one step that Annuler takes back. The
    // conflict stays, and sync leaves the note alone while a marker line is left
    private suspend fun mergeByHand(conflict: DriveConflictEntity, local: SyncedNoteRow) {
        val written = session.holdForDrive {
            val read = dao.note(local.uuid) ?: return@holdForDrive false
            // From the text as it is now, saved keys included: none is lost to the merge
            val text = mergeWithMarkers(read.content, conflict.driveText)
            var content = read.content
            if (session.openNoteId == read.id && text != read.content) {
                if (!session.replaceOpenText(read.id, read.content, text)) return@holdForDrive false
                content = text
            }
            dao.updateNoteIfUnchanged(
                read.id, read.title, text, read.folderId, null, now(),
                read.title, content, read.folderId, read.deletedAt,
            ) == 1
        }
        if (!written) return
        dao.restoreFoldersOfLiveNotes(now())
        setRowToDriveSide(conflict)
        dao.upsertConflict(conflict.copy(mergingByHand = true))
    }
}
