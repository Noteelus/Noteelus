package com.melanoxy.noteelus.data.drive

import androidx.room3.withWriteTransaction
import com.melanoxy.noteelus.core.crypto.SealedNoteBytes
import com.melanoxy.noteelus.core.crypto.md5Hex
import com.melanoxy.noteelus.core.crypto.sealedFolderOf
import com.melanoxy.noteelus.core.crypto.sealedNoteOf
import com.melanoxy.noteelus.core.database.dao.DriveDao
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.drive.DriveConflictEntity
import com.melanoxy.noteelus.core.database.entities.drive.FolderSyncEntity
import com.melanoxy.noteelus.core.database.entities.drive.NOTE_SYNC_UNKNOWN_BASE
import com.melanoxy.noteelus.core.database.entities.drive.NoteSyncEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.sealed.DELETE_CROSSED
import com.melanoxy.noteelus.core.database.entities.sealed.DELETE_PLAIN_FOLDER
import com.melanoxy.noteelus.core.database.entities.sealed.DELETE_PLAIN_NOTE
import com.melanoxy.noteelus.core.database.entities.sealed.DriveDeleteForGoodEntity
import com.melanoxy.noteelus.core.database.entities.sealed.SEALED_FOLDER
import com.melanoxy.noteelus.core.database.entities.sealed.SEALED_NOTE
import com.melanoxy.noteelus.core.database.entities.sealed.SealedConflictEntity
import com.melanoxy.noteelus.core.database.entities.sealed.SealedSyncEntity
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.containerId
import com.melanoxy.noteelus.core.database.model.folderId
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_FOLDER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_NOTE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_FOLDER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_NOTE
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.DriveFile
import com.melanoxy.noteelus.core.drive.NOTE_CONTENT_MD5
import com.melanoxy.noteelus.core.drive.NOTE_ICON
import com.melanoxy.noteelus.core.drive.NOTE_ICON_COLOR
import com.melanoxy.noteelus.core.drive.NOTE_MEDIA_STORAGE
import com.melanoxy.noteelus.core.drive.NOTE_SYNC_ID
import com.melanoxy.noteelus.core.drive.changedSinceTheListing
import com.melanoxy.noteelus.core.drive.itemUuid
import com.melanoxy.noteelus.core.drive.kind
import com.melanoxy.noteelus.core.drive.toRemoteEntity
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.notes.vault.OpenContainer
import com.melanoxy.noteelus.data.notes.vault.OpenedFolder
import com.melanoxy.noteelus.data.notes.vault.OpenedNote

private val NoteEntity.here: NotePlace get() = folderId?.let { NotePlace.Folder(it) } ?: NotePlace.Container(checkNotNull(containerId))

// A crossing of the border made on another device, taken from Drive (docs/design/encrypted-
// containers.md, « Decided while building the crossing on Drive »). The device that moved a note or
// a folder (into an encrypted container, out of one, or between two) sends its new side first, then
// deletes the old side's file for good. Here, a note or a folder whose own side's file is gone from
// Drive while Drive holds it on another side has crossed: it is found in the listing before the plain
// pass (so that neither pass takes it for one deleted on Drive), and taken in the sealed pass, once
// the plain pass and the sealed pass brought the places it goes to. While its own side's file is still
// on Drive nothing is taken: that device has not finished, or waits to take in an edit made here.
//
// Unchanged here since its last sync, it takes Drive's new side as it is: sealed bytes moved as they
// are, or a plain text that came in clear, so no key is needed. Changed here, the change is kept:
// - going in, kept aside in clear (waitsForSeal) with Drive's twin as a conflict against its plain
//   base, as §6's hand-off does; sealed at once when the container is open here, else at its unlock;
// - going out, opened into clear in its plain place; the plain pass then makes it an edit or a
//   conflict with Drive's text;
// - between two, opened and sealed again under the new container's key, with Drive's twin as a
//   conflict.
// Those two need the key of the container it leaves (and of the one it goes to): locked, the note
// stays where it is, out of both passes, until the unlock. A folder crosses with all its notes in one
// write, or waits with them
// What waits here for a container's password, taken out of it on another device: the notes (those of
// a folder taken out too), and by uuid the Drive file each crossing goes to, as it was seen (its id,
// its revision and its version: stampOf). isWhole: the encryption of the whole container was removed
// elsewhere
class TakenOut(val notes: Set<String> = emptySet(), val files: Map<String, String> = emptyMap(), val isWhole: Boolean = false)

// A Drive file as a question showed it: another content, name, place or property since is another
// file to the owner's yes (the review of the password at the exit: a yes bound to the id alone let
// someone who writes the account change the text between the yes and the sync that takes it)
internal fun stampOf(file: DriveFile): String = "${file.id}@${file.revision}@${file.version}"

internal class DriveCrossings(
    private val drive: DriveClient,
    private val database: NoteeDatabase,
    private val session: NoteEditorSession,
    private val vault: ContainerVault,
    accountDriveDao: DriveDao = database.driveDao(),
    private val accountKey: String = "",
    private val now: () -> Long,
) {
    private val rawSealedDao = database.sealedDao()
    private val driveDao = accountDriveDao
    private val dao = if (accountKey.isEmpty() && accountDriveDao !is AccountDriveDao) {
        rawSealedDao
    } else {
        AccountSealedDao(
            rawSealedDao,
            accountDriveDao as? AccountDriveDao ?: AccountDriveDao(database.driveDao(), accountKey),
            accountKey,
        )
    }
    private val border = if (accountKey.isEmpty() && accountDriveDao !is AccountDriveDao) {
        database.borderDao()
    } else {
        AccountBorderDao(database.borderDao(), accountKey)
    }

    // Where Drive holds an item now: in a plain place (containerUuid null) or in an encrypted
    // container's folder. lost: this device's own side's files, when two devices moved it each to
    // its side before either saw the other's move: the side made first wins on every device, the
    // other's change is kept as a change (an edit or a conflict) and its files go
    // back: the only file Drive holds of it is the sealed one this device left when it moved it out
    // and had still to delete: its new side is gone from Drive (another device took it there and
    // away again), so it comes back from that file, its text here kept as a change
    class Seen(val file: DriveFile, val containerUuid: String?, val lost: List<Pair<DriveFile, String?>> = emptyList(), val back: Boolean = false) {
        val asAChange: Boolean get() = lost.isNotEmpty() || back
    }

    // Found before the plain pass, taken in the sealed pass
    private var notes: Map<String, Seen> = emptyMap()
    private var folders: Map<String, Seen> = emptyMap()

    // The plain file of each note on Drive: the one this device's sync knows, otherwise the oldest
    private var plainSides: Map<String, DriveFile> = emptyMap()
    private var plainFiles: Map<String, List<DriveFile>> = emptyMap()

    // Every uuid Drive holds on some side, to tell a note never sent from one on its way elsewhere
    private var onDrive: Set<String> = emptySet()

    // The encrypted containers each sealed note is in on Drive, by uuid, and its file in each
    private var sealedSides: Map<String, Set<String>> = emptyMap()
    private var sealedFiles: Map<Pair<String, String>, DriveFile> = emptyMap()

    private var rootId = ""
    private var validRoots: Set<String> = emptySet()
    private var spaceContext: DriveSpaceContext = DriveSpaceContext.Legacy

    // What waits (a key, a place not here yet): left out of both passes this sync
    val waitingNotes = mutableSetOf<String>()
    val waitingFolders = mutableSetOf<String>()

    val crossingNotes: Set<String> get() = notes.keys
    val crossingFolders: Set<String> get() = folders.keys

    // ---- A MOVE OUT MADE ELSEWHERE WAITS FOR THE PASSWORD HERE (the owner's decision of 14 November) ----

    // A note or a folder another device took out of an encrypted container is never opened, nor its
    // clear text taken for its truth, on Drive's word: it stays sealed where it is, out of both
    // passes (waitingNotes, waitingFolders), its sealed file kept, until the owner typed that
    // container's password here for it. So someone who can write the Drive account, and forges a
    // plain file for a sealed note (its sealed file deleted, or a createdTime made older), gets
    // nothing decrypted or sent in clear from this device. By container uuid: what waits, as the
    // last pass found it
    private val waitingForThePassword = mutableMapOf<String, TakenOut>()
    val takenOut = kotlinx.coroutines.flow.MutableStateFlow<Map<String, TakenOut>>(emptyMap())

    // What the owner said yes to, with the password: by uuid, the plain file Drive held when he was
    // asked, as the question showed it (stampOf). Another file since (made again, forged after), or
    // the same file changed since (its text rewritten between the yes and the sync), asks again
    private val approved = mutableMapOf<String, String>()

    // The password was typed here for what waits of this container, as the question showed it
    // (shown: TakenOut.files of then): followed at the next pass. What the question did not show, or
    // what changed since, waits and is asked again
    fun approve(containerUuid: String, shown: Map<String, String>) {
        val waiting = takenOut.value[containerUuid] ?: return
        approved += shown.filter { (uuid, stamp) -> waiting.files[uuid] == stamp }
    }

    private fun isApproved(uuid: String, seen: Seen): Boolean = approved[uuid] == stampOf(seen.file)

    // A folder: its own file and the plain file of each of its notes Drive holds in clear, as shown
    private fun isApprovedFolder(uuid: String, seen: Seen, notes: List<NoteEntity>): Boolean =
        isApproved(uuid, seen) && plainSidesOf(notes).all { (note, stamp) -> approved[note] == stamp }

    private fun plainSidesOf(notes: List<NoteEntity>): Map<String, String> =
        notes.mapNotNull { note -> this.notes[note.uuid]?.takeIf { it.containerUuid == null }?.let { note.uuid to stampOf(it.file) } }.toMap()

    private suspend fun awaitThePassword(from: ContainerEntity, uuid: String, seen: Seen, notes: Collection<String>, alsoShown: Map<String, String> = emptyMap()) {
        val was = waitingForThePassword[from.uuid] ?: TakenOut()
        waitingForThePassword[from.uuid] = TakenOut(was.notes + notes, was.files + alsoShown + (uuid to stampOf(seen.file)), was.isWhole)
    }

    // The encryption of a whole container removed elsewhere: followed only with its password too
    internal fun awaitThePasswordForAll(container: ContainerEntity, notes: Collection<String>, folder: DriveFile) {
        waitingForThePassword[container.uuid] = TakenOut(notes.toSet(), mapOf(container.uuid to stampOf(folder)), isWhole = true)
    }

    internal fun isApprovedWhole(container: ContainerEntity, folder: DriveFile): Boolean = approved[container.uuid] == stampOf(folder)

    internal fun followed(uuid: String) {
        approved -= uuid
    }

    // A sync begins: what waits is found again
    internal fun startPass() {
        waitingForThePassword.clear()
    }

    // ---- FOUND, BEFORE THE PLAIN PASS ----

    // unsealing: the folders of containers whose encryption this device removed, still sealed on
    // Drive: their plain items are the plain side, their sealed ones are on their way out
    suspend fun find(
        rootId: String,
        files: List<DriveFile>,
        tree: SealedTree,
        unsealing: Collection<DriveFile>,
        validRoots: Set<String> = setOf(rootId),
        spaceContext: DriveSpaceContext = DriveSpaceContext.Legacy,
    ) {
        this.rootId = rootId
        this.validRoots = validRoots
        this.spaceContext = spaceContext
        val containers = driveDao.allContainers()
        val encrypted = containers.filter { it.isEncrypted }.associateBy { it.uuid }
        val plainHere = containers.filter { !it.isEncrypted }.map { it.uuid }.toSet()
        // The plain side: the plain containers (never one encrypted here: its plain files are what
        // the encryption still has to delete), their folders and the root's, their notes
        val plainContainers = files.filter {
            it.kind == DRIVE_KIND_CONTAINER && it.parents.any { p -> p in validRoots } && it.appProperties[FOLDER_GONE] != "1" && it.itemUuid !in encrypted
        }.map { it.id }.toSet() + unsealing.map { it.id }
        val plainFolderFiles = files.filter { file ->
            file.kind == DRIVE_KIND_FOLDER && file.appProperties[FOLDER_GONE] != "1" && file.parents.any { it in plainContainers || it in validRoots }
        }
        val plainParents = plainContainers + plainFolderFiles.map { it.id }
        val plainNoteFiles = files.filter { file -> file.kind == DRIVE_KIND_NOTE && file.parents.any { it in plainParents } }
        val plainNotes = plainNoteFiles.filter { it.itemUuid != null }.groupBy { it.itemUuid!! }
        val plainFolders = plainFolderFiles.filter { it.itemUuid != null }.groupBy { it.itemUuid!! }
        // The sealed side: the folders of containers encrypted here, or not here yet. Never one plain
        // here: its sealed items are a removal made here, or an encryption made elsewhere not handed
        // off yet
        val known = dao.sealedSyncRowsOfKind(SEALED_NOTE).associate { it.uuid to it.fileId } + dao.sealedSyncRowsOfKind(SEALED_FOLDER).associate { it.uuid to it.fileId }
        val sealedNotes = mutableMapOf<String, MutableList<Seen>>()
        val sealedFolders = mutableMapOf<String, MutableList<Seen>>()
        for ((uuid, folder) in tree.sealedContainers) {
            if (uuid in plainHere) continue
            tree.sealedOf(folder.id, DRIVE_KIND_SEALED_NOTE, known).forEach { (item, file) -> sealedNotes.getOrPut(item) { mutableListOf() } += Seen(file, uuid) }
            tree.sealedOf(folder.id, DRIVE_KIND_SEALED_FOLDER, known).forEach { (item, file) -> sealedFolders.getOrPut(item) { mutableListOf() } += Seen(file, uuid) }
        }
        onDrive = plainNotes.keys + plainFolders.keys + sealedNotes.keys + sealedFolders.keys
        sealedSides = sealedNotes.mapValues { (_, seen) -> seen.mapNotNull { it.containerUuid }.toSet() }
        sealedFiles = sealedNotes.flatMap { (uuid, seen) -> seen.mapNotNull { one -> one.containerUuid?.let { (uuid to it) to one.file } } }.toMap()
        // This device's own crossings, on their way: what it still has to delete on Drive
        val deletions = dao.deleteForGoodRows()
        val oldRows = (dao.sealedSyncRowsOfKind(SEALED_NOTE) + dao.sealedSyncRowsOfKind(SEALED_FOLDER)).filter { it.isOldPlainFile }
        val mine = deletions.mapNotNull { it.uuid }.toSet() + oldRows.map { it.uuid }
        // Its own files this device still has to delete, stale by its own knowledge: the sealed file
        // a note left here, as it left it (written since, another device made it the note's file
        // again), and the old plain file of a note moved in here. Never a side to cross to
        val leftHere = deletions.filter { it.kind == DELETE_CROSSED }.associate { it.fileId to it.revision }
        val oldPlainHere = deletions.filter { it.kind == DELETE_PLAIN_NOTE || it.kind == DELETE_PLAIN_FOLDER }.map { it.fileId }.toSet() + oldRows.mapNotNull { it.fileId }
        fun isLeftHere(file: DriveFile) = file.id in leftHere && leftHere[file.id].let { it == null || it == file.revision }
        // What this device's sync remembers of each item on its own side: a crossing is taken only
        // once that very file is gone from Drive. An item with no such row was never sent from
        // here on its side: nothing of it can have crossed elsewhere
        val sealedRows = (dao.sealedSyncRowsOfKind(SEALED_NOTE) + dao.sealedSyncRowsOfKind(SEALED_FOLDER)).filter { !it.isOldPlainFile && it.fileId != null }
            .associate { (it.kind to it.uuid) to (it.containerUuid to it.fileId) }
        val plainRows = driveDao.noteSyncRows().filter { it.fileId.isNotEmpty() }.associate { it.uuid to it.fileId } + driveDao.folderSyncRows().associate { it.uuid to it.fileId }
        plainFiles = plainNotes
        plainSides = plainNotes.mapValues { (uuid, same) -> same.firstOrNull { it.id == plainRows[uuid] } ?: same.minWith(compareBy<DriveFile> { it.createdTime }.thenBy { it.id }) }
        // The file it remembers on its own side, null when it has none
        fun remembered(uuid: String, kind: String, sealedIn: String?): String? =
            if (sealedIn == null) plainRows[uuid] else sealedRows[kind to uuid]?.takeIf { it.first == sealedIn }?.second

        // Where Drive holds it on another side than here: the oldest such file.
        // - Nothing of its uuid left on its own side: it crossed, on another device. Even an item
        //   this device moved here itself and whose old file it had still to delete: another device
        //   took its new side and moved it on. Never to a file this device knows stale; with only
        //   the sealed file it left itself on Drive, it comes back from that one (`back`).
        // - Its own side's file still on Drive: nothing has crossed (the device that moves it has
        //   not finished), unless that very file is the younger: two devices moved it each to its
        //   side, and the first one's move wins. Another file of its uuid on its own side (made by a
        //   device that moved it there and back while this one was away) is no race: this device's
        //   own pass meets it by its uuid
        fun seen(uuid: String, sealedIn: String?, plain: Map<String, List<DriveFile>>, sealed: Map<String, List<Seen>>, kind: String): Seen? {
            val known = remembered(uuid, kind, sealedIn) ?: return null
            val there = sealed[uuid].orEmpty()
            val own = if (sealedIn == null) plain[uuid].orEmpty() else there.filter { it.containerUuid == sealedIn }.map { it.file }
            val others = (if (sealedIn == null) emptyList() else plain[uuid].orEmpty().map { Seen(it, null) }) + there.filter { it.containerUuid != sealedIn }
            val order = compareBy<DriveFile> { it.createdTime }.thenBy { it.id }
            val live = others.filter { !isLeftHere(it.file) && it.file.id !in oldPlainHere }
            if (own.isEmpty()) {
                live.minWithOrNull { x, y -> order.compare(x.file, y.file) }?.let { return it }
                return others.filter { isLeftHere(it.file) }.minWithOrNull { x, y -> order.compare(x.file, y.file) }?.let { Seen(it.file, it.containerUuid, back = true) }
            }
            if (uuid in mine) return null
            val its = own.firstOrNull { it.id == known } ?: return null
            val oldest = live.minWithOrNull { x, y -> order.compare(x.file, y.file) } ?: return null
            return if (order.compare(oldest.file, its) < 0) Seen(oldest.file, oldest.containerUuid, own.map { it to sealedIn }) else null
        }

        val foundNotes = mutableMapOf<String, Seen>()
        val foundFolders = mutableMapOf<String, Seen>()
        val encryptedIds = encrypted.values.associateBy { it.id }
        val foldersHere = driveDao.allFolders()
        val sealedFolderIds = foldersHere.filter { it.containerId in encryptedIds }.associate { it.id to encryptedIds.getValue(checkNotNull(it.containerId)).uuid }
        for (folder in foldersHere) {
            if (folder.waitsForSeal) continue
            seen(folder.uuid, sealedFolderIds[folder.id], plainFolders, sealedFolders, SEALED_FOLDER)?.let { foundFolders[folder.uuid] = it }
        }
        val notesHere = containers.flatMap { container -> dao.notesOfContainer(container.id).map { it to container.uuid.takeIf { container.isEncrypted } } } +
            foldersHere.filter { it.containerId == null }.flatMap { folder -> border.everyNoteOf(folder.id).map { it to null } }
        for ((note, sealedIn) in notesHere) {
            if (note.waitsForSeal) continue
            seen(note.uuid, sealedIn, plainNotes, sealedNotes, SEALED_NOTE)?.let { foundNotes[note.uuid] = it }
        }
        notes = foundNotes
        folders = foundFolders
        waitingNotes.clear()
        waitingFolders.clear()
        // Before the plain pass, so that it sees the note where Drive holds it: a text changed here
        // is then an edit, not a conflict with a move. A place the plain pass has still to bring (a
        // folder made on the other device) is there at the next sync
        leaveFoldersGoingIn(tree)
    }

    // A note of a plain folder that goes into an encrypted container, which Drive holds in clear
    // somewhere else: the device that moved the folder took the note out of it first. It leaves the
    // folder here too, for the place Drive holds it in, with its text as it is here. Left in it, the
    // folder would wait for the note (its own side is on Drive), and the note, changed here, for its
    // folder, which is no longer on Drive: neither would ever go (the property test's seed 48)
    private suspend fun leaveFoldersGoingIn(tree: SealedTree) {
        for ((uuid, seen) in folders) {
            if (seen.containerUuid == null) continue
            val folder = dao.folderByUuid(uuid)?.takeIf { it.sealedHead == null && !it.waitsForSeal } ?: continue
            if (dao.encryptedContainerOfFolder(folder.id) != null) continue
            for (note in border.everyNoteOf(folder.id)) {
                if (note.uuid in notes || note.waitsForSeal || note.sealedHead != null) continue
                val (place, placeUuid) = plainSides[note.uuid]?.let { plainPlaceOf(it, tree) } ?: continue
                if (place == note.here) continue
                val moved = session.holdForDrive {
                    database.withWriteTransaction {
                        val now = dao.note(note.id)
                        if (now == null || !now.isAsRead(note)) false else {
                            border.movePlainNote(now.id, place.folderId, place.containerId, driveDao.nextNotePosition(place))
                            // Its place is Drive's now: only what else changed here is left to send
                            border.noteSyncRow(now.uuid)?.let { driveDao.upsertNoteSyncRow(it.copy(folderUuid = placeUuid)) }
                            true
                        }
                    }
                }
                if (moved) session.noteMoved(note.id, place)
            }
        }
    }

    // ---- TAKEN, IN THE SEALED PASS ----

    // After the plain pass and the containers Drive brought sealed: the places a crossing goes to are
    // here now, or it waits
    suspend fun take(tree: SealedTree) {
        // The notes that go with a folder that crosses: in it on Drive, on its new side
        val withFolders = mutableMapOf<String, MutableSet<String>>()
        for ((uuid, seen) in folders) {
            val local = dao.folderByUuid(uuid) ?: continue
            withFolders[uuid] = border.everyNoteOf(local.id).filter { note -> notes[note.uuid]?.let { goesWith(it, uuid, seen) } == true }.map { it.uuid }.toMutableSet()
        }
        val carried = withFolders.values.flatten().toSet()
        // A note of a sealed folder that leaves its container, which stays in that container on
        // Drive: out of the folder, to the container's root, as the device that moved the folder puts
        // a note it did not know of
        for ((uuid, seen) in folders) {
            val local = dao.folderByUuid(uuid) ?: continue
            val from = dao.encryptedContainerOfFolder(local.id)?.takeIf { it.uuid != seen.containerUuid } ?: continue
            for (note in border.everyNoteOf(local.id)) {
                if (note.uuid in carried || note.uuid in notes || note.waitsForSeal) continue
                if (from.uuid !in sealedSides[note.uuid].orEmpty()) continue
                toTheRoot(note, from)
            }
        }
        // The others first, so that one leaving a folder that crosses is out of it before it goes
        for ((uuid, seen) in notes) {
            if (uuid in carried) continue
            val local = dao.noteByUuid(uuid) ?: continue
            if (!takeNote(local, seen, tree)) waitingNotes += uuid
        }
        // A folder that waits holds back the notes that go with it; the others of it sync as they
        // are (one moved out of it on Drive leaves it, and the folder goes at a later pass)
        for ((uuid, seen) in folders) {
            val local = dao.folderByUuid(uuid) ?: continue
            if (!takeFolder(local, border.everyNoteOf(local.id), seen, tree)) {
                waitingFolders += uuid
                waitingNotes += withFolders[uuid].orEmpty()
            }
        }
        if (notes.isNotEmpty() || folders.isNotEmpty()) vault.compact()
        publishTakenOut()
    }

    // What waits for a password here, as this pass found it (the encryptions removed elsewhere were
    // found before it, in the same sync)
    internal fun publishTakenOut() {
        takenOut.value = waitingForThePassword.toMap()
    }

    private suspend fun toTheRoot(read: NoteEntity, container: ContainerEntity) {
        val place = NotePlace.Container(container.id)
        session.holdForDrive {
            val now = dao.note(read.id)
            if (now != null && now.isAsRead(read)) {
                border.placeSealedNoteAt(now.id, null, container.id, driveDao.nextNotePosition(place), checkNotNull(now.sealedHead), checkNotNull(now.sealedBody), now.deletedAt?.toEpochMilliseconds())
                session.noteMoved(now.id, place)
            }
        }
    }

    // A note in the folder on the folder's new side of Drive
    private fun goesWith(note: Seen, folderUuid: String, folder: Seen): Boolean =
        if (folder.containerUuid != null) note.containerUuid == folder.containerUuid && note.file.noteFolder == folderUuid
        else note.containerUuid == null && folder.file.id in note.file.parents

    private suspend fun takeNote(local: NoteEntity, seen: Seen, tree: SealedTree): Boolean {
        val from = dao.encryptedContainerOfNote(local.id)
        val to = seen.containerUuid
        return when {
            from == null && to != null -> noteIn(local, seen)
            // Out to a plain place: only once the password of the container it leaves was typed
            // here for it, whether it changed here or not (the owner's decision of 14 November)
            from != null && to == null -> if (!isApproved(local.uuid, seen)) {
                awaitThePassword(from, local.uuid, seen, listOf(local.uuid))
                false
            } else {
                noteOut(local, from, seen, tree).also { if (it) followed(local.uuid) }
            }
            from != null && to != null -> noteBetween(local, from, seen)
            else -> false
        }
    }

    // The open note that crosses, a draft of a folder that crosses, saved and left first
    private suspend fun <T> leaving(noteIds: Set<Long>, folderIds: Set<Long>, write: suspend () -> T): T = session.leaveForDrive(
        isLeaving = { noteId, place -> noteId in noteIds || (place is NotePlace.Folder && place.folderId in folderIds) },
        isItsNote = { it in noteIds },
        write = write,
    )

    private suspend fun placeIn(container: ContainerEntity, folderUuid: String?): NotePlace? {
        if (folderUuid == null) return NotePlace.Container(container.id)
        val folder = dao.folderByUuid(folderUuid)?.takeIf { it.containerId == container.id } ?: return null
        return NotePlace.Folder(folder.id)
    }

    // A plain note's place here from its file's parent on Drive, with that place's uuid: a plain
    // folder or container here, never one of an encrypted container
    private suspend fun plainPlaceOf(file: DriveFile, tree: SealedTree): Pair<NotePlace, String>? {
        for (parent in file.parents) {
            val drives = tree.byId[parent] ?: continue
            val uuid = drives.itemUuid ?: continue
            when (drives.kind) {
                DRIVE_KIND_FOLDER -> dao.folderByUuid(uuid)?.takeIf { folder ->
                    folder.sealedHead == null && !folder.waitsForSeal && folder.containerId?.let { dao.container(it)?.isEncrypted } != true
                }?.let { return NotePlace.Folder(it.id) to uuid }
                DRIVE_KIND_CONTAINER, DRIVE_KIND_SEALED_CONTAINER -> dao.containerByUuid(uuid)?.takeIf { !it.isEncrypted }?.let { return NotePlace.Container(it.id) to uuid }
            }
        }
        return null
    }

    private suspend fun encryptedHere(uuid: String?): ContainerEntity? = uuid?.let { dao.containerByUuid(it) }?.takeIf { it.isEncrypted }

    private suspend fun parentUuidOf(note: NoteEntity): String? = note.folderId?.let { dao.folder(it)?.uuid }

    // A sealed note as its last sync left it: nothing sealed, moved or trashed since, no conflict
    private suspend fun isUnchanged(note: NoteEntity, container: ContainerEntity): Boolean {
        val row = dao.sealedSyncRow(SEALED_NOTE, note.uuid) ?: return false
        return !row.isOldPlainFile && row.containerUuid == container.uuid && row.fileId != null && note.sealedHead != null &&
            note.sha() == row.bytesSha256 && parentUuidOf(note) == row.parentUuid && (note.deletedAt != null) == row.deleted &&
            dao.sealedConflict(note.uuid) == null
    }

    // A plain note as its last sync left it
    private suspend fun isUnchanged(note: NoteEntity): Boolean {
        val base = border.noteSyncRow(note.uuid) ?: return false
        val folderUuid = note.folderId?.let { dao.folder(it)?.uuid } ?: note.containerId?.let { dao.container(it)?.uuid }
        return base.fileId.isNotEmpty() && base.title == note.title && base.content == note.content && base.folderUuid == folderUuid &&
            base.deleted == (note.deletedAt != null)
    }

    // The same row as read: nothing written meanwhile
    private fun NoteEntity.isAsRead(read: NoteEntity): Boolean =
        sealedHead.contentEquals(read.sealedHead) && sealedBody.contentEquals(read.sealedBody) && title == read.title && content == read.content &&
            folderId == read.folderId && containerId == read.containerId && deletedAt == read.deletedAt && waitsForSeal == read.waitsForSeal

    private fun FolderEntity.isAsRead(read: FolderEntity): Boolean =
        sealedHead.contentEquals(read.sealedHead) && name == read.name && containerId == read.containerId && deletedAt == read.deletedAt &&
            waitsForSeal == read.waitsForSeal

    private fun trashedAt(note: NoteEntity, trashed: Boolean): Long? = if (trashed) note.deletedAt?.toEpochMilliseconds() ?: now() else null

    // ---- ONE NOTE ----

    // Into an encrypted container: Drive's twin over a note unchanged here, kept aside otherwise
    private suspend fun noteIn(local: NoteEntity, seen: Seen): Boolean {
        val to = encryptedHere(seen.containerUuid) ?: return false
        if (placeIn(to, seen.file.noteFolder) == null) return false
        val twin = sealedNoteOf(drive.download(seen.file.id)) ?: return false
        vault.sealedNotesCome(to.uuid)
        val done = leaving(setOf(local.id), emptySet()) {
            database.withWriteTransaction {
                val now = dao.note(local.id)
                if (now == null || now.sealedHead != null || now.waitsForSeal || dao.encryptedContainerOfNote(now.id) != null) false
                else writeIn(now, to, checkNotNull(placeIn(to, seen.file.noteFolder)), seen.file, twin, seen.asAChange).also { queueLost(seen, to) }
            }
        }
        if (done) sealIfOpen(to)
        return done
    }

    // Inside the transaction. lost: this device's own move lost the race, its text is a change
    private suspend fun writeIn(now: NoteEntity, to: ContainerEntity, place: NotePlace, file: DriveFile, twin: SealedNoteBytes, lost: Boolean): Boolean {
        val uuid = now.uuid
        val drives = SealedSyncEntity(uuid, SEALED_NOTE, to.uuid, file.noteFolder, file.id, file.revision, twin.sha(), file.trashed)
        val position = driveDao.nextNotePosition(place)
        if (!lost && isUnchanged(now)) {
            border.placeSealedNoteAt(now.id, place.folderId, place.containerId, position, twin.head, twin.body, trashedAt(now, file.trashed))
            dao.deleteNoteSyncRows(listOf(uuid))
        } else {
            // Its plain sync row stays, the base the unlock compares Drive's twin with (§6's hand-off)
            border.placeWaitingNote(now.id, place.folderId, place.containerId, position)
            dao.upsertSealedConflict(
                SealedConflictEntity(
                    uuid, to.uuid, file.id, file.revision, drives.bytesSha256, file.noteFolder, file.trashed,
                    twin.head, twin.body, file.noteFolder, file.trashed, plainBase = true,
                )
            )
        }
        dao.upsertSealedSync(drives)
        // A plain conflict holds both texts in clear
        dao.deleteConflicts(listOf(uuid))
        return true
    }

    // Out to a plain place: Drive's clear text over a note unchanged here; changed, it is opened
    // (its container open) and the plain pass compares it with Drive's
    private suspend fun noteOut(local: NoteEntity, from: ContainerEntity, seen: Seen, tree: SealedTree): Boolean {
        val file = seen.file
        val (place, placeUuid) = plainPlaceOf(file, tree) ?: return false
        val unchanged = !seen.asAChange && isUnchanged(local, from)
        val text = if (unchanged) drive.download(file.id) else null
        val opened = if (unchanged) null else openedOf(local, from) ?: return false
        return leaving(setOf(local.id), emptySet()) {
            database.withWriteTransaction {
                val now = dao.note(local.id)
                if (now == null || !now.isAsRead(local)) false else {
                    writeOut(now, place, placeUuid, file, text, opened)
                    queueLost(seen, null)
                    true
                }
            }
        }
    }

    private suspend fun openedOf(note: NoteEntity, container: ContainerEntity): OpenedNote? {
        val open = vault.openContainer(container.uuid) ?: return null
        return open.openNote(note.uuid, note.sealedHead ?: return null, note.sealedBody ?: return null)
    }

    // Inside the transaction. text: Drive's, for a note unchanged here; opened: this device's otherwise
    private suspend fun writeOut(now: NoteEntity, place: NotePlace, placeUuid: String, file: DriveFile?, text: String?, opened: OpenedNote?) {
        val position = driveDao.nextNotePosition(place)
        if (opened == null) {
            val drives = checkNotNull(file)
            val title = noteTitleOf(drives.name)
            val icon = drives.appProperties[NOTE_ICON]?.takeIf { it.isNotBlank() }
            val iconColor = drives.appProperties[NOTE_ICON_COLOR]?.takeIf { it.isNotBlank() }
            val mediaStorage = drives.appProperties[NOTE_MEDIA_STORAGE]?.takeIf { it.isNotBlank() } ?: now.mediaStorage
            border.placeOpenedNoteAt(
                now.id, place.folderId, place.containerId, position, title, checkNotNull(text),
                drives.createdTime.toEpochMilliseconds(), drives.editedMillis, trashedAt(now, drives.trashed),
                mediaStorage = mediaStorage, icon = icon, iconColor = iconColor,
            )
            driveDao.upsertNoteSyncRow(
                NoteSyncEntity(
                    now.uuid, drives.id, drives.revision, title, text, placeUuid, drives.trashed, drives.version,
                    mediaStorage = mediaStorage, icon = icon, iconColor = iconColor,
                )
            )
        } else {
            border.placeOpenedNoteAt(
                now.id, place.folderId, place.containerId, position, opened.title, opened.text, opened.created, opened.edited,
                now.deletedAt?.toEpochMilliseconds(), icon = opened.icon, iconColor = opened.iconColor,
            )
            dao.deleteNoteSyncRows(listOf(now.uuid))
        }
        dao.deleteSealedSyncRow(SEALED_NOTE, now.uuid)
        dao.deleteSealedConflict(now.uuid)
    }

    // Between two encrypted containers: Drive's twin over a note unchanged here; changed, opened
    // and sealed again under the new key, Drive's twin its conflict (both containers open)
    private suspend fun noteBetween(local: NoteEntity, from: ContainerEntity, seen: Seen): Boolean {
        val to = encryptedHere(seen.containerUuid) ?: return false
        if (placeIn(to, seen.file.noteFolder) == null) return false
        val twin = sealedNoteOf(drive.download(seen.file.id)) ?: return false
        val unchanged = !seen.asAChange && isUnchanged(local, from)
        val mine = if (unchanged) null else resealed(local, from, to) ?: return false
        vault.sealedNotesCome(to.uuid)
        return leaving(setOf(local.id), emptySet()) {
            database.withWriteTransaction {
                val now = dao.note(local.id)
                if (now == null || !now.isAsRead(local)) false else {
                    writeBetween(now, to, checkNotNull(placeIn(to, seen.file.noteFolder)), seen.file, twin, mine)
                    queueLost(seen, to)
                    true
                }
            }
        }
    }

    private suspend fun resealed(note: NoteEntity, from: ContainerEntity, to: ContainerEntity): SealedNoteBytes? {
        val opened = openedOf(note, from) ?: return null
        val open = vault.openContainer(to.uuid) ?: return null
        return open.sealNote(note.uuid, opened)
    }

    // Inside the transaction. mine: this device's text sealed under the new key, when it changed here
    private suspend fun writeBetween(now: NoteEntity, to: ContainerEntity, place: NotePlace, file: DriveFile, twin: SealedNoteBytes, mine: SealedNoteBytes?) {
        val uuid = now.uuid
        val position = driveDao.nextNotePosition(place)
        val drives = SealedSyncEntity(uuid, SEALED_NOTE, to.uuid, file.noteFolder, file.id, file.revision, twin.sha(), file.trashed)
        if (mine == null) {
            border.placeSealedNoteAt(now.id, place.folderId, place.containerId, position, twin.head, twin.body, trashedAt(now, file.trashed))
            dao.deleteSealedConflict(uuid)
        } else {
            border.placeSealedNoteAt(now.id, place.folderId, place.containerId, position, mine.head, mine.body, now.deletedAt?.toEpochMilliseconds())
            dao.upsertSealedConflict(
                SealedConflictEntity(uuid, to.uuid, file.id, file.revision, drives.bytesSha256, file.noteFolder, file.trashed, twin.head, twin.body, file.noteFolder, file.trashed)
            )
        }
        dao.upsertSealedSync(drives)
    }

    // ---- ONE FOLDER, WITH ALL ITS NOTES ----

    private suspend fun takeFolder(local: FolderEntity, notes: List<NoteEntity>, seen: Seen, tree: SealedTree): Boolean {
        if (local.waitsForSeal || notes.any { it.waitsForSeal }) return false
        val from = dao.encryptedContainerOfFolder(local.id)
        val to = seen.containerUuid
        return when {
            from == null && to != null -> folderIn(local, notes, seen)
            // Out, with all its notes: only once the password was typed here for it, as a note's
            from != null && to == null -> if (!isApprovedFolder(local.uuid, seen, notes)) {
                awaitThePassword(from, local.uuid, seen, notes.map { it.uuid }, plainSidesOf(notes))
                false
            } else {
                folderOut(local, from, notes, seen, tree).also { if (it) (notes.map { n -> n.uuid } + local.uuid).forEach { u -> followed(u) } }
            }
            from != null && to != null -> folderBetween(local, from, notes, seen)
            else -> false
        }
    }

    // Drive's twin of a note that goes with its folder, and whether its text here is a change to keep
    private class Twin(val file: DriveFile, val bytes: SealedNoteBytes, val asAChange: Boolean)

    // The twin of each note of a folder going into `to`, by uuid: null when one cannot go now (its own
    // side still on Drive, a place not here, a file that does not read). A note Drive does not hold
    // anywhere (never sent, or deleted there) is only here: it has no twin and follows the folder
    private suspend fun twinsIn(
        folder: FolderEntity,
        notes: List<NoteEntity>,
        to: ContainerEntity,
        lostPlainFolderIds: Set<String> = emptySet(),
    ): Map<String, Twin>? {
        val twins = mutableMapOf<String, Twin>()
        suspend fun twin(file: DriveFile, asAChange: Boolean): Twin? {
            val folderUuid = file.noteFolder
            if (folderUuid != folder.uuid && placeIn(to, folderUuid) == null) return null
            return Twin(file, sealedNoteOf(drive.download(file.id)) ?: return null, asAChange)
        }
        // A note of it whose own side is still on Drive, and not as the younger of a race, waits
        for (note in notes) {
            val seen = this.notes[note.uuid]
            val there = sealedFiles[note.uuid to to.uuid]
            when {
                seen != null && seen.containerUuid == to.uuid -> twins[note.uuid] = twin(seen.file, seen.asAChange) ?: return null
                // No crossing of its own (its sync knows no file of it on its side: written out here
                // with nothing of Drive's to compare it with, its folder gone from Drive before the
                // plain pass could send it) while Drive holds it in the very container its folder
                // goes to: it goes with the folder, its text here kept as a change. Left to wait, it
                // waited for a file the plain pass could never make, and the folder with it
                seen == null && there != null && plainSides[note.uuid] == null -> twins[note.uuid] = twin(there, asAChange = true) ?: return null
                // Note whose only presence on Drive is plain file(s) inside a losing plain folder from
                // this folder race: it follows the folder into `to` and its losing plain file is queued for deletion
                seen == null && there == null && sealedSides[note.uuid].isNullOrEmpty() &&
                    lostPlainFolderIds.isNotEmpty() &&
                    plainFiles[note.uuid].orEmpty().let { files -> files.isNotEmpty() && files.all { f -> f.parents.any { it in lostPlainFolderIds } } } -> Unit
                note.uuid in onDrive -> return null
            }
        }
        return twins
    }

    private suspend fun notePlaceIn(to: ContainerEntity, folder: FolderEntity, file: DriveFile?): NotePlace =
        file?.noteFolder?.takeIf { it != folder.uuid }?.let { placeIn(to, it) } ?: if (file != null && file.noteFolder == null) NotePlace.Container(to.id) else NotePlace.Folder(folder.id)

    private suspend fun notesAsRead(folder: FolderEntity, notes: List<NoteEntity>): Boolean {
        val now = border.everyNoteOf(folder.id)
        return now.size == notes.size && now.all { note -> notes.firstOrNull { it.id == note.id }?.let { read -> note.isAsRead(read) } == true }
    }

    private suspend fun folderIn(local: FolderEntity, notes: List<NoteEntity>, seen: Seen): Boolean {
        val to = encryptedHere(seen.containerUuid) ?: return false
        val head = sealedFolderOf(drive.download(seen.file.id)) ?: return false
        val lostPlainFolderIds = seen.lost.filter { it.first.kind == DRIVE_KIND_FOLDER }.map { it.first.id }.toSet()
        val twins = twinsIn(local, notes, to, lostPlainFolderIds) ?: return false
        val file = seen.file
        vault.sealedNotesCome(to.uuid)
        val done = leaving(notes.map { it.id }.toSet(), setOf(local.id)) {
            database.withWriteTransaction {
                val current = dao.folder(local.id)
                if (current == null || !current.isAsRead(local) || !notesAsRead(local, notes)) false else {
                    val base = border.folderSyncRow(local.uuid)
                    val unchanged = !seen.asAChange && base != null && base.name == current.name && base.deleted == (current.deletedAt != null)
                    val position = driveDao.nextFolderPosition(to.id)
                    if (unchanged) {
                        val deletedAt = if (file.isMarkedDeleted) current.deletedAt?.toEpochMilliseconds() ?: now() else null
                        border.placeSealedFolderAt(current.id, to.id, position, head, deletedAt)
                    } else {
                        border.placeWaitingFolder(current.id, to.id, position)
                    }
                    dao.upsertSealedSync(SealedSyncEntity(local.uuid, SEALED_FOLDER, to.uuid, fileId = file.id, revision = file.revision, bytesSha256 = folderSha(head), deleted = file.isMarkedDeleted))
                    dao.deleteFolderSyncRows(listOf(local.uuid))
                    queueLost(seen, to)
                    for (note in notes) {
                        val written = checkNotNull(dao.note(note.id))
                        val twin = twins[note.uuid]
                        if (twin != null) {
                            writeIn(written, to, notePlaceIn(to, current, twin.file), twin.file, twin.bytes, twin.asAChange)
                            this@DriveCrossings.notes[note.uuid]?.let { queueLost(it, to) }
                        } else {
                            val syncRow = border.noteSyncRow(written.uuid)
                            if (lostPlainFolderIds.isNotEmpty()) {
                                for (plain in plainFiles[written.uuid].orEmpty()) {
                                    if (plain.parents.any { it in lostPlainFolderIds }) {
                                        val matched = syncRow?.takeIf { it.fileId == plain.id }
                                        dao.upsertDeleteForGood(
                                            DriveDeleteForGoodEntity(
                                                fileId = plain.id,
                                                containerUuid = to.uuid,
                                                uuid = written.uuid,
                                                kind = DELETE_PLAIN_NOTE,
                                                revision = matched?.revision,
                                                plainVersion = matched?.version,
                                            ),
                                        )
                                    }
                                }
                            }
                            dao.setNoteWaiting(written.id)
                            dao.deleteNoteSyncRows(listOf(written.uuid))
                            dao.deleteConflicts(listOf(written.uuid))
                        }
                    }
                    true
                }
            }
        }
        if (done) sealIfOpen(to)
        return done
    }

    private suspend fun folderOut(local: FolderEntity, from: ContainerEntity, notes: List<NoteEntity>, seen: Seen, tree: SealedTree): Boolean {
        val file = seen.file
        // Its container on Drive: a plain one here, or a Space/Drive root
        val parentId = file.parents.firstOrNull() ?: return false
        val isRootParent = parentId in validRoots
        val container = if (isRootParent) null else tree.byId[parentId]?.itemUuid?.let { dao.containerByUuid(it) }?.takeIf { !it.isEncrypted } ?: return false
        val containerId = container?.id
        val containerUuid = container?.uuid
        val spaceUuid = if (isRootParent) spaceContext.remoteSpaceUuidOf(file) else null
        val spaceId = if (isRootParent) spaceContext.localSpaceIdForRemoteUuid(spaceUuid) else null
        // Each note: Drive's clear text when unchanged here, opened otherwise
        val open = vault.openContainer(from.uuid)
        val goes = mutableMapOf<Long, Triple<Pair<NotePlace?, String?>, Pair<DriveFile, String>?, OpenedNote?>>()
        for (note in notes) {
            val s = this.notes[note.uuid]
            when {
                s != null && s.containerUuid == null -> {
                    val inIt = file.id in s.file.parents
                    val place = if (inIt) null to local.uuid else plainPlaceOf(s.file, tree)?.let { it.first to it.second } ?: return false
                    if (!s.asAChange && isUnchanged(note, from)) goes[note.id] = Triple(place, s.file to drive.download(s.file.id), null)
                    else goes[note.id] = Triple(place, null, open?.openNote(note.uuid, note.sealedHead ?: return false, note.sealedBody ?: return false) ?: return false)
                }
                note.uuid in onDrive -> return false
                else -> goes[note.id] = Triple(null to local.uuid, null, open?.openNote(note.uuid, note.sealedHead ?: return false, note.sealedBody ?: return false) ?: return false)
            }
        }
        val row = dao.sealedSyncRow(SEALED_FOLDER, local.uuid)
        val unchanged = !seen.asAChange && row != null && !row.isOldPlainFile && row.containerUuid == from.uuid &&
            folderSha(checkNotNull(local.sealedHead)) == row.bytesSha256 && (local.deletedAt != null) == row.deleted
        val driveDeleted = file.trashed || file.isMarkedDeleted
        val head = if (unchanged) OpenedFolder(file.name, file.createdTime.toEpochMilliseconds(), file.modifiedTime.toEpochMilliseconds())
            else open?.openFolder(local.uuid, checkNotNull(local.sealedHead)) ?: return false
        return leaving(notes.map { it.id }.toSet(), setOf(local.id)) {
            database.withWriteTransaction {
                val current = dao.folder(local.id)
                if (current == null || !current.isAsRead(local) || !notesAsRead(local, notes)) false else {
                    val deletedAt = if (unchanged) (if (driveDeleted) current.deletedAt?.toEpochMilliseconds() ?: now() else null) else current.deletedAt?.toEpochMilliseconds()
                    border.placeOpenedFolderAt(current.id, containerId, driveDao.nextFolderPosition(containerId, spaceId), head.name, head.created, head.edited, deletedAt, spaceId)
                    driveDao.upsertFolderSyncRow(FolderSyncEntity(local.uuid, file.id, file.name, driveDeleted, containerUuid, spaceUuid))
                    dao.deleteSealedSyncRow(SEALED_FOLDER, local.uuid)
                    queueLost(seen, null)
                    for (note in notes) {
                        val (place, drives, opened) = goes.getValue(note.id)
                        val written = checkNotNull(dao.note(note.id))
                        writeOut(written, place.first ?: NotePlace.Folder(current.id), checkNotNull(place.second), drives?.first, drives?.second, opened)
                        this@DriveCrossings.notes[note.uuid]?.let { queueLost(it, null) }
                    }
                    true
                }
            }
        }
    }

    private suspend fun folderBetween(local: FolderEntity, from: ContainerEntity, notes: List<NoteEntity>, seen: Seen): Boolean {
        val to = encryptedHere(seen.containerUuid) ?: return false
        val file = seen.file
        val twinHead = sealedFolderOf(drive.download(file.id)) ?: return false
        val twins = twinsIn(local, notes, to) ?: return false
        // Changed here, or only here: sealed again under the new key, both containers open
        val mine = mutableMapOf<Long, SealedNoteBytes>()
        for (note in notes) {
            if (twins[note.uuid]?.asAChange == false && isUnchanged(note, from)) continue
            mine[note.id] = resealed(note, from, to) ?: return false
        }
        val row = dao.sealedSyncRow(SEALED_FOLDER, local.uuid)
        val unchanged = !seen.asAChange && row != null && !row.isOldPlainFile && row.containerUuid == from.uuid &&
            folderSha(checkNotNull(local.sealedHead)) == row.bytesSha256 && (local.deletedAt != null) == row.deleted
        val head = if (unchanged) twinHead else {
            val opened = vault.openContainer(from.uuid)?.openFolder(local.uuid, checkNotNull(local.sealedHead)) ?: return false
            vault.openContainer(to.uuid)?.sealFolder(local.uuid, opened) ?: return false
        }
        vault.sealedNotesCome(to.uuid)
        return leaving(notes.map { it.id }.toSet(), setOf(local.id)) {
            database.withWriteTransaction {
                val current = dao.folder(local.id)
                if (current == null || !current.isAsRead(local) || !notesAsRead(local, notes)) false else {
                    val deletedAt = if (unchanged) (if (file.isMarkedDeleted) current.deletedAt?.toEpochMilliseconds() ?: now() else null) else current.deletedAt?.toEpochMilliseconds()
                    border.placeSealedFolderAt(current.id, to.id, driveDao.nextFolderPosition(to.id), head, deletedAt)
                    dao.upsertSealedSync(
                        SealedSyncEntity(local.uuid, SEALED_FOLDER, to.uuid, fileId = file.id, revision = file.revision, bytesSha256 = folderSha(twinHead), deleted = file.isMarkedDeleted)
                    )
                    queueLost(seen, to)
                    for (note in notes) {
                        val written = checkNotNull(dao.note(note.id))
                        val twin = twins[note.uuid]
                        this@DriveCrossings.notes[note.uuid]?.let { queueLost(it, to) }
                        if (twin != null) writeBetween(written, to, notePlaceIn(to, current, twin.file), twin.file, twin.bytes, mine[note.id])
                        else {
                            // Only here: sealed again where it is, sent as a new note
                            val sealed = mine.getValue(note.id)
                            border.placeSealedNoteAt(written.id, current.id, null, written.position, sealed.head, sealed.body, written.deletedAt?.toEpochMilliseconds())
                            dao.deleteSealedSyncRow(SEALED_NOTE, written.uuid)
                            dao.deleteSealedConflict(written.uuid)
                        }
                    }
                    true
                }
            }
        }
    }

    // The files of this device's own side when its move lost the race: inside the transaction, to
    // delete for good as its own crossings' old files are (a plain one through `to`'s step 3)
    private suspend fun queueLost(seen: Seen, to: ContainerEntity?) {
        for ((file, container) in seen.lost) {
            val uuid = file.itemUuid ?: continue
            when (file.kind) {
                DRIVE_KIND_SEALED_NOTE, DRIVE_KIND_SEALED_FOLDER -> dao.upsertDeleteForGood(DriveDeleteForGoodEntity(file.id, container, uuid, DELETE_CROSSED, file.revision))
                DRIVE_KIND_NOTE -> to?.let { dao.upsertDeleteForGood(DriveDeleteForGoodEntity(file.id, it.uuid, uuid, DELETE_PLAIN_NOTE, file.revision, null, file.version)) }
                DRIVE_KIND_FOLDER -> to?.let { dao.upsertDeleteForGood(DriveDeleteForGoodEntity(file.id, it.uuid, uuid, DELETE_PLAIN_FOLDER)) }
            }
        }
    }

    // ---- KEPT ASIDE, SEALED WHEN OPEN ----

    // The rows kept aside of an open container sealed now, in the session's order, as the unlock
    // does: a crossing taken while it is open. Nothing shows them meanwhile
    suspend fun sealIfOpen(container: ContainerEntity) {
        val open = vault.openContainer(container.uuid) ?: return
        sealWaiting(container, open)
    }

    suspend fun sealWaiting(container: ContainerEntity, open: OpenContainer) {
        val waitingFolders = dao.foldersOfContainer(container.id).filter { it.waitsForSeal }
        val waitingNotes = dao.notesOfContainer(container.id).filter { it.waitsForSeal }
        if (waitingFolders.isEmpty() && waitingNotes.isEmpty()) return
        session.holdForSealing {
            database.withWriteTransaction {
                with(vault) { this@withWriteTransaction.requireSecureDelete() }
                for (folder in waitingFolders) {
                    val now = dao.folder(folder.id)?.takeIf { it.waitsForSeal } ?: continue
                    val head = open.sealFolder(now.uuid, OpenedFolder(now.name, now.creationInstant.toEpochMilliseconds(), now.updatedInstant.toEpochMilliseconds()))
                    dao.sealWaitingFolder(now.id, head)
                }
                for (note in waitingNotes) {
                    val now = dao.note(note.id)?.takeIf { it.waitsForSeal } ?: continue
                    val sealed = open.sealNote(
                        now.uuid,
                        OpenedNote(
                            now.title, now.content, now.creationInstant.toEpochMilliseconds(),
                            now.updatedInstant.toEpochMilliseconds(), now.mediaStorage, now.icon, now.iconColor,
                        ),
                    )
                    dao.sealWaitingNote(now.id, sealed.head, sealed.body)
                }
            }
        }
        vault.compact()
    }

    // ---- THIS DEVICE'S OWN CROSSINGS: THE OLD SEALED FILE ----

    // A note or a folder this device moved out of an encrypted container, or between two: the
    // sealed file it left goes for good once its new side is up on Drive (a plain file, or a sealed
    // one in the container it went to), and only at the revision this device knew. Changed there
    // since (another device sealed an edit before it learned of the move), its text is taken in
    // first: opened with the key of the container it left, and set beside the note as a conflict
    // (equal texts just go). Locked, it waits
    suspend fun finishMine(tree: SealedTree, isOnDrive: (String?) -> Boolean) {
        this.isOnDrive = isOnDrive
        for (deletion in dao.deleteForGoodRows().filter { it.kind == DELETE_CROSSED }) {
            val file = tree.byId[deletion.fileId]
            val uuid = deletion.uuid
            if (file == null || uuid == null) {
                dao.deleteDeleteForGood(deletion.fileId)
                continue
            }
            val asLeft = deletion.revision != null && file.revision == deletion.revision
            when (file.kind) {
                DRIVE_KIND_SEALED_FOLDER -> {
                    val local = dao.folderByUuid(uuid)
                    if (local != null && isItsOwnFile(SEALED_FOLDER, uuid, deletion.fileId)) {
                        dao.deleteDeleteForGood(deletion.fileId)
                        continue
                    }
                    if (local != null && !isUpElsewhere(local, deletion.containerUuid, deletion.fileId)) continue
                    // A folder holds no text: it goes once its new side is up
                    deleteForGood(deletion.fileId)
                }
                DRIVE_KIND_SEALED_NOTE -> {
                    val local = dao.noteByUuid(uuid)
                    when {
                        // Deleted for good here: it goes too, unless changed there since (it comes back)
                        local == null -> if (asLeft) deleteForGood(deletion.fileId) else dao.deleteDeleteForGood(deletion.fileId)
                        // Back where it was, that very file its own again (not through the border)
                        isItsOwnFile(SEALED_NOTE, uuid, deletion.fileId) -> dao.deleteDeleteForGood(deletion.fileId)
                        !isUpElsewhere(local, deletion.containerUuid, deletion.fileId) -> Unit
                        asLeft -> if (!drive.changedSinceTheListing(file)) deleteForGood(deletion.fileId)
                        takeIn(local, file, deletion.containerUuid, tree) -> deleteForGood(deletion.fileId)
                    }
                }
                else -> dao.deleteDeleteForGood(deletion.fileId)
            }
        }
    }

    private suspend fun deleteForGood(fileId: String) {
        drive.delete(fileId)
        driveDao.deleteRemoteFiles(listOf(fileId))
        dao.deleteDeleteForGood(fileId)
    }

    private var isOnDrive: (String?) -> Boolean = { false }

    // Its new side up on Drive: plain, its file sent; sealed elsewhere, its file there. The file
    // itself, in the listing or made in this sync: a row alone could name one gone since
    // Sealed again in the container it left, with that very file as its row's: the record is stale
    private suspend fun isItsOwnFile(kind: String, uuid: String, fileId: String): Boolean =
        dao.sealedSyncRow(kind, uuid)?.let { !it.isOldPlainFile && it.fileId == fileId } == true

    // A note sealed again in the container it left (back by another way than the border: a crossing
    // taken from Drive, the race, a folder's notes put at the root) with another file of its own:
    // the one left is a stale duplicate, and goes as any old side
    private suspend fun isUpElsewhere(note: NoteEntity, left: String?, leftFile: String): Boolean {
        val container = dao.encryptedContainerOfNote(note.id)
        if (container == null) return isOnDrive(border.noteSyncRow(note.uuid)?.fileId)
        val row = dao.sealedSyncRow(SEALED_NOTE, note.uuid) ?: return false
        return row.containerUuid == container.uuid && !row.isOldPlainFile && isOnDrive(row.fileId) && (container.uuid != left || row.fileId != leftFile)
    }

    private suspend fun isUpElsewhere(folder: FolderEntity, left: String?, leftFile: String): Boolean {
        val container = dao.encryptedContainerOfFolder(folder.id)
        if (container == null) return isOnDrive(border.folderSyncRow(folder.uuid)?.fileId)
        val row = dao.sealedSyncRow(SEALED_FOLDER, folder.uuid) ?: return false
        return row.containerUuid == container.uuid && !row.isOldPlainFile && isOnDrive(row.fileId) && (container.uuid != left || row.fileId != leftFile)
    }

    // The old sealed file changed since this device moved the note: its text beside the note, the
    // container it left open. true once taken in (or equal), and the file may go
    private suspend fun takeIn(local: NoteEntity, file: DriveFile, left: String?, tree: SealedTree): Boolean {
        val from = left?.let { vault.openContainer(it) } ?: return false
        val bytes = sealedNoteOf(drive.download(file.id)) ?: return false
        val theirs = from.openNote(local.uuid, bytes.head, bytes.body) ?: return false
        val container = dao.encryptedContainerOfNote(local.id)
        if (container == null) {
            // Plain now: Drive's plain file takes their text, as the side of a plain conflict. The
            // conflict is recorded first, then their text goes over the file: a cut between the two
            // leaves the conflict (the plain pass then leaves the note alone) and this step is done
            // again. The other way round, a cut once Drive had taken their text left no conflict,
            // and the next pass read their text as an edit of a note unchanged here: this device's
            // own text was gone, from here and from Drive
            if (theirs.title == local.title && theirs.text == local.content) return true
            val row = border.noteSyncRow(local.uuid)?.takeIf { it.fileId.isNotEmpty() && it.revision != NOTE_SYNC_UNKNOWN_BASE } ?: return false
            val recorded = driveDao.conflict(local.uuid)
            // Another conflict of it is open: after the owner's choice
            if (recorded != null && (recorded.driveTitle != theirs.title || recorded.driveText != theirs.text)) return false
            fun conflict(revision: String) = DriveConflictEntity(
                noteUuid = local.uuid,
                localTitle = local.title,
                localText = local.content,
                localDeleted = local.deletedAt != null,
                localMillis = local.updatedInstant.toEpochMilliseconds(),
                driveFileId = row.fileId,
                driveRevision = revision,
                driveTitle = theirs.title,
                driveText = theirs.text,
                driveFolderUuid = row.folderUuid,
                driveDeleted = row.deleted,
                driveMillis = theirs.edited,
            )
            // Not in the listing: made or written by this very sync, as its row says
            val listed = tree.byId[row.fileId]
            if (listed != null && listed.revision != row.revision) {
                // Written since this device's last sync of it: by this step, cut once Drive had taken
                // their text; or by another device, and the plain pass has it once the owner chose
                if (recorded == null || noteTitleOf(listed.name) != theirs.title || drive.download(listed.id) != theirs.text) return false
                driveDao.upsertConflict(conflict(listed.revision))
                return true
            }
            if (recorded == null) driveDao.upsertConflict(conflict(row.revision))
            if (drive.revision(row.fileId) != row.revision) return false
            val sent = drive.update(
                row.fileId, name = noteFileName(theirs.title), content = theirs.text,
                appProperties = mapOf(
                    NOTE_EDITED_AT to theirs.edited.toString(),
                    NOTE_CONTENT_MD5 to md5Hex(theirs.text),
                    NOTE_SYNC_ID to nextNoteSyncId(listed ?: drive.fileMetadata(row.fileId)),
                ),
            )
            driveDao.upsertRemoteFiles(listOf(sent.toRemoteEntity(accountKey)))
            driveDao.upsertConflict(conflict(sent.revision))
            return true
        }
        val to = vault.openContainer(container.uuid) ?: return false
        val mine = to.openNote(local.uuid, local.sealedHead ?: return false, local.sealedBody ?: return false) ?: return false
        if (mine.title == theirs.title && mine.text == theirs.text) return true
        if (dao.sealedConflict(local.uuid) != null) return false
        val row = dao.sealedSyncRow(SEALED_NOTE, local.uuid) ?: return false
        val sealed = to.sealNote(local.uuid, theirs)
        dao.upsertSealedConflict(
            SealedConflictEntity(
                local.uuid, container.uuid, row.fileId, row.revision, row.bytesSha256, row.parentUuid, row.deleted,
                sealed.head, sealed.body, parentUuidOf(local), file.trashed,
            )
        )
        return true
    }
}
