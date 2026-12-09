package com.melanoxy.noteelus.data.vault

import androidx.room3.withWriteTransaction
import com.melanoxy.noteelus.data.cipher.ByteSource
import com.melanoxy.noteelus.data.cipher.ContainerKey
import com.melanoxy.noteelus.data.cipher.FileOpening
import com.melanoxy.noteelus.data.cipher.PieceKind
import com.melanoxy.noteelus.data.cipher.PieceOpening
import com.melanoxy.noteelus.data.local.domain.entities.sealed.SEALED_CONTAINER
import com.melanoxy.noteelus.data.drive.attachmentNamesOf
import com.melanoxy.noteelus.data.local.dao.copyTitleOf
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.drive.sealedNoteFile
import com.melanoxy.noteelus.data.drive.sha256Hex
import com.melanoxy.noteelus.data.local.domain.entities.drive.FOLDER_SYNC_UNKNOWN_BASE
import com.melanoxy.noteelus.data.local.domain.entities.drive.FolderSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.NOTE_SYNC_UNKNOWN_BASE
import com.melanoxy.noteelus.data.local.domain.entities.drive.NoteSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.sealed.DELETE_CROSSED
import com.melanoxy.noteelus.data.local.domain.entities.sealed.DELETE_PLAIN_FOLDER
import com.melanoxy.noteelus.data.local.domain.entities.sealed.DELETE_PLAIN_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.sealed.DriveDeleteForGoodEntity
import com.melanoxy.noteelus.data.local.domain.entities.sealed.SEALED_FOLDER
import com.melanoxy.noteelus.data.local.domain.entities.sealed.SEALED_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.sealed.SealedSyncEntity
import com.melanoxy.noteelus.data.local.domain.model.BorderCrossing
import com.melanoxy.noteelus.data.local.domain.model.BorderExit
import com.melanoxy.noteelus.data.local.domain.model.ExplorerNeighbour
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.PasteOutcome
import com.melanoxy.noteelus.data.local.domain.model.PastedRow
import com.melanoxy.noteelus.data.local.domain.model.RowsPaste
import com.melanoxy.noteelus.data.local.domain.model.SortMode
import com.melanoxy.noteelus.data.local.domain.model.containerId
import com.melanoxy.noteelus.data.local.domain.model.folderId
import com.melanoxy.noteelus.data.local.domain.model.inExplorerOrder
import com.melanoxy.noteelus.data.local.domain.model.place
import com.melanoxy.noteelus.ui.screens.composition.apiAnswersFileName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Instant
import okio.IOException
import okio.Path

// The border of the encrypted containers (docs/design/encrypted-containers.md, §5, lot K4): Couper,
// Copier, Coller and the drags of the explorer, into an encrypted container, out of one, between two,
// one row or several. Everything it carries goes in ONE transaction, all or nothing:
//
//   1. in the vault's turn (no lock, unlock, encryption or removal meanwhile: the keys stay) and in
//      the session's order (the open note saved first, no save meanwhile), the files' jobs of the
//      containers it touches stopped: they delete plain copies;
//   2. the files the crossing notes name are made where they go first, the old copies kept: sealed
//      into the target (from the plain copy, or opened in memory from the other container's and
//      sealed again), or opened into a plain file. A refusal takes back every file it made;
//   3. one transaction writes every row: a note or a folder crossing changes its place and its
//      columns in one write, a folder first and then each of its notes, those of the Corbeille too.
//      What Drive kept of a row in clear goes with it (its sync row becomes a sealedSync row that
//      keeps only the old file, as the encryption does);
//   4. once committed, the old copies go: a plain file once no plain note names it, the other
//      container's sealed file once none of its notes names it and the new copy is there; the api
//      answers of a note gone in; then the database's journal and free pages (checkpoint, VACUUM).
//
// A kill between two steps leaves each row whole on one side: before the commit nothing moved and
// the files made are copies of files still there (a plain one is deleted at the next launch, see
// deletePlainTwinsOfSealedFiles, a sealed one waits); after it, every row is where it goes and its
// files are there, the old copies waiting for the next launch or the next unlock
class ContainerBorder(private val vault: ContainerVault) {

    private val database get() = vault.database
    private val dao get() = vault.dao
    private val border get() = database.borderDao()
    private val order get() = database.explorerOrderDao()

    // For the tests: called between two steps of a crossing, so that a test can stop it there as a
    // kill would. Never set by the app
    internal var step: suspend (String) -> Unit = {}

    // ---- WHAT IT WOULD DO ----

    // Whether rows cross the border, what is locked, and how many notes leave the encryption: asked
    // before anything moves, so that the explorer can ask for a password or a question first
    // Each encrypted container a row leaves (out, or into another one) is an exit, which asks for that
    // container's password (ExitPass.kt), with the notes that leave it. A locked container, the target
    // or one a row leaves, is opened by its own password first, as before; then the exits are asked
    suspend fun crossingOf(paste: RowsPaste): BorderCrossing {
        var crosses = false
        var locked: ContainerEntity? = null
        var leaving = 0
        var notes = 0
        var from: ContainerEntity? = null
        val exits = linkedMapOf<String, BorderExit>()
        for (row in paste.rows) {
            val source = sourceOf(row)
            val target = targetOf(row, paste)
            if (row !is PastedRow.Container && (source?.isKeychain == true) != (target?.isKeychain == true)) {
                return BorderCrossing.Refused(PasteOutcome.KeychainBoundary)
            }
            val carried = notesCarried(row, paste.isCut)
            notes += carried
            if (source?.uuid == target?.uuid) continue
            crosses = true
            locked = locked ?: listOfNotNull(target, source).firstOrNull { !vault.isOpen(it.uuid) }
            if (source != null) {
                val exit = exits[source.uuid] ?: BorderExit(source, 0, target)
                exits[source.uuid] = exit.copy(notes = exit.notes + carried)
            }
            if (source != null && target == null) {
                leaving += carried
                from = from ?: source
            }
        }
        return when {
            !crosses -> BorderCrossing.None
            locked != null -> BorderCrossing.Locked(locked)
            else -> BorderCrossing.Crosses(leaving, notes, from, exits.values.toList())
        }
    }

    // A note, or the notes of a folder: all of them when it moves (they follow it, those of the
    // Corbeille too), those not in the Corbeille when it is copied
    private suspend fun notesCarried(row: PastedRow, isCut: Boolean): Int = when (row) {
        is PastedRow.Note -> 1
        is PastedRow.Folder -> if (isCut) border.everyNoteOf(row.id).count { !it.waitsForSeal } else order.notesOf(row.id).size
        is PastedRow.Container -> 0
    }

    private suspend fun sourceOf(row: PastedRow): ContainerEntity? = when (row) {
        is PastedRow.Note -> dao.encryptedContainerOfNote(row.id)
        is PastedRow.Folder -> dao.encryptedContainerOfFolder(row.id)
        is PastedRow.Container -> null
    }

    private suspend fun targetOf(row: PastedRow, paste: RowsPaste): ContainerEntity? = when (row) {
        is PastedRow.Note -> paste.notePlace?.let { vault.containerOf(it) }
        is PastedRow.Folder -> paste.folderLevel?.let { id -> dao.container(id)?.takeIf { it.isEncrypted } }
        is PastedRow.Container -> null
    }

    // ---- DOING IT ----

    // Never cut short by its caller: the question's button or the view model's scope can be cancelled
    // half-way, and the files made before the transaction would stay without their rows
    // exits: the passes of the passwords typed for this action, spent here whatever happens
    suspend fun paste(paste: RowsPaste, copySuffix: String, now: Instant, exits: List<ExitPass> = emptyList()): PasteOutcome = withContext(NonCancellable) {
        vault.turns.withLock {
            val session = vault.session
            if (session == null) preCheckAndInTurn(paste, copySuffix, now, exits)
            else session.afterSavingTheOpenNote { preCheckAndInTurn(paste, copySuffix, now, exits) }
        }
    }

    private suspend fun preCheckAndInTurn(paste: RowsPaste, copySuffix: String, now: Instant, exits: List<ExitPass>): PasteOutcome {
        val prePlans = paste.rows.map { Planned(it, sourceOf(it), targetOf(it, paste)) }
        if (hasOutgoingMissingOnlineFile(prePlans, paste.isCut)) return PasteOutcome.FilesNotLocal
        val granted = vault.spendEach(exits)
        return inTurn(paste, copySuffix, now, granted)
    }

    private suspend fun hasOutgoingMissingOnlineFile(plans: List<Planned>, isCut: Boolean): Boolean {
        val files = vault.files ?: return false
        for (plan in plans.filter { it.crosses && it.from != null }) {
            val from = checkNotNull(plan.from)
            val key = vault.keyOf(from.uuid) ?: continue
            val notes = when (val row = plan.row) {
                is PastedRow.Note -> listOfNotNull(order.liveNote(row.id))
                is PastedRow.Folder -> if (isCut) border.everyNoteOf(row.id) else order.notesOf(row.id)
                is PastedRow.Container -> emptyList()
            }
            val onlineOnly = files.onlineOnlyUuidsOf(from.uuid)
            val pending = files.pendingMigrationUuidsOf(from.uuid)
            val accountKey = dao.accountKeyOfContainer(from.id).orEmpty()
            val syncedToDrive = dao.sealedSyncRow(SEALED_CONTAINER, from.uuid, accountKey)?.fileId != null
            for (note in notes.filter { !it.waitsForSeal }) {
                val opened = vault.fullCopy(key, note) ?: continue
                for (name in attachmentNamesOf(opened.content)) {
                    val uuid = uuidPartOf(name) ?: continue
                    val targetAlreadyHas = plan.to?.let { files.sealedFile(it.uuid, name)?.let(files::exists) }
                        ?: files.exists(files.plainFile(name))
                    if (targetAlreadyHas) continue
                    val source = files.sealedFile(from.uuid, name)?.takeIf { files.exists(it) }
                    if (source == null && (uuid in onlineOnly || uuid in pending || syncedToDrive)) {
                        return true
                    }
                }
            }
        }
        return false
    }

    // A note whose text crosses: its row, its title, text and dates opened in memory, where it is and
    // where it goes (null: a plain place)
    private class Crossing(val row: NoteEntity, val opened: NoteEntity, val from: ContainerEntity?, val to: ContainerEntity?, val isMove: Boolean)

    // A file one of them names, to carry from one side to the other
    private data class Carried(val name: String, val from: String?, val to: String?, val isMove: Boolean)

    // Refused inside the transaction: everything written is rolled back
    private class Refused(val outcome: PasteOutcome) : Exception()

    private class Planned(val row: PastedRow, val from: ContainerEntity?, val to: ContainerEntity?) {
        val crosses get() = from?.uuid != to?.uuid
    }

    private suspend fun inTurn(paste: RowsPaste, copySuffix: String, now: Instant, granted: Map<String, ExitPass>): PasteOutcome {
        // Planned again in the turn: what changed since the question counts
        val plans = paste.rows.map { Planned(it, sourceOf(it), targetOf(it, paste)) }
        if (plans.any { it.row !is PastedRow.Container && (it.from?.isKeychain == true) != (it.to?.isKeychain == true) }) {
            return PasteOutcome.KeychainBoundary
        }
        val involved = plans.flatMap { listOfNotNull(it.from, it.to) }.distinctBy { it.uuid }
        val keys = mutableMapOf<String, ContainerKey>()
        for (container in involved) keys[container.uuid] = vault.keyOf(container.uuid) ?: return PasteOutcome.Locked
        // No row leaves an encrypted container without its password typed for this action, whatever
        // asked for it (a paste, a drag, Déplacer, a call that crosses straight away), the container
        // open or not: the owner's decision of 14 November
        if (plans.any { plan -> plan.crosses && plan.from != null && plan.from.uuid !in granted }) return PasteOutcome.PasswordFirst
        // Each pass for the rows its question was asked for, and no more notes than it counted: not a
        // wider paste, not a folder that gained notes meanwhile (the review of the password at the exit)
        for ((uuid, pass) in granted) {
            val scope = pass.scope ?: continue
            val leaving = plans.filter { it.crosses && it.from?.uuid == uuid }
            if (leaving.any { it.row !in scope.rows }) return PasteOutcome.PasswordFirst
            if (leaving.sumOf { notesCarried(it.row, paste.isCut) } > scope.notes) return PasteOutcome.PasswordFirst
        }
        // The files' jobs of these containers wait for the crossing: they delete plain copies
        val running = involved.filter { vault.filesJobs[it.uuid]?.isActive == true }
        involved.forEach { vault.filesJobs.remove(it.uuid)?.cancelAndJoin() }
        try {
            return carry(paste, plans, keys, copySuffix, now)
        } finally {
            running.filter { vault.isOpen(it.uuid) }.forEach { vault.startFilesJob(it) }
        }
    }

    private suspend fun carry(paste: RowsPaste, plans: List<Planned>, keys: Map<String, ContainerKey>, copySuffix: String, now: Instant): PasteOutcome {
        // 1. The notes whose text crosses, opened in memory
        val crossing = mutableMapOf<Long, Crossing>()
        for (plan in plans.filter { it.crosses }) {
            val notes = when (val row = plan.row) {
                is PastedRow.Note -> {
                    val live = order.liveNote(row.id)
                    if (live != null && live.waitsForSeal && plan.from != null) {
                        vault.sealWaitingRows(plan.from, keys.getValue(plan.from.uuid))
                        val sealedLive = order.liveNote(row.id)
                        if (sealedLive?.waitsForSeal == true) return PasteOutcome.Damaged
                        listOfNotNull(sealedLive)
                    } else if (live?.waitsForSeal == true) {
                        return PasteOutcome.Damaged
                    } else {
                        listOfNotNull(live)
                    }
                }
                is PastedRow.Folder -> {
                    val allInFolder = border.everyNoteOf(row.id)
                    if (plan.from != null && allInFolder.any { it.waitsForSeal }) {
                        vault.sealWaitingRows(plan.from, keys.getValue(plan.from.uuid))
                    }
                    val updatedFolderNotes = if (paste.isCut) border.everyNoteOf(row.id) else order.notesOf(row.id)
                    if (updatedFolderNotes.any { it.waitsForSeal }) return PasteOutcome.Damaged
                    updatedFolderNotes
                }
                is PastedRow.Container -> emptyList()
            }
            for (note in notes) {
                val opened = plan.from?.let { vault.fullCopy(keys.getValue(it.uuid), note) ?: return PasteOutcome.Damaged } ?: note
                crossing[note.id] = Crossing(note, opened, plan.from, plan.to, paste.isCut)
            }
        }
        // 2. A note going into the encryption with a Drive conflict: the conflict's rows hold both
        // texts in clear, and the encryption refuses as much (§5)
        val goingIn = crossing.values.filter { it.isMove && it.from == null }.map { it.row.uuid }
        if (goingIn.isNotEmpty() && dao.conflictCount(goingIn) > 0) return PasteOutcome.ConflictsFirst
        // The same for a sealed note's conflict going out or to another container: its other side is
        // sealed under the key of the container it leaves, and dropped it would be lost (the crossing
        // on Drive, docs/design/encrypted-containers.md, « Decided while building the crossing on Drive »)
        val leaving = crossing.values.filter { it.isMove && it.from != null }.map { it.row.uuid }
        if (leaving.isNotEmpty() && dao.sealedConflictCount(leaving) > 0) return PasteOutcome.ConflictsFirst

        val carried = crossing.values.flatMap { c -> attachmentNamesOf(c.opened.content).map { Carried(it, c.from?.uuid, c.to?.uuid, c.isMove) } }.distinct()
        if (hasUnlocalCarriedFile(carried)) return PasteOutcome.FilesNotLocal
        val made = mutableListOf<Path>()
        val (outcome, sealedMutated) = try {
            // 3. The files where they go, the old copies kept
            // A file that cannot be written (a full disk) is a refusal like another: said, never thrown
            val allMade = try {
                makeTheFiles(carried, keys, made)
            } catch (e: IOException) {
                throw Refused(PasteOutcome.NoRoom)
            }
            if (!allMade) throw Refused(PasteOutcome.Damaged)
            // 4. Every row in one transaction
            database.withWriteTransaction<Pair<PasteOutcome, Boolean>> {
                with(vault) { this@withWriteTransaction.requireSecureDelete() }
                writeRows(paste, plans, crossing, keys, copySuffix, now)
            }
        } catch (refused: Refused) {
            made.forEach { runCatching { vault.files?.delete(it) } }
            return refused.outcome
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            made.forEach { runCatching { vault.files?.delete(it) } }
            throw e
        }
        step("committed")
        // 5. The old copies, once the rows are where they go. The rows have moved: nothing that fails
        // from here may say they did not (what it leaves is the next launch's, as after a kill)
        try {
            afterTheCommit(crossing.values, carried, keys)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Left for the launch's clean-up
        }
        // 6. The open note moved stays open there
        val session = vault.session
        if (session != null && paste.isCut) {
            for (plan in plans) {
                val row = plan.row
                if (row is PastedRow.Note && outcome == PasteOutcome.Pasted) paste.notePlace?.let { session.noteMoved(row.id, it) }
            }
        }
        // 7. The pane reads the open note again: its files are on its new side, the old copies gone
        if (outcome == PasteOutcome.Pasted && crossing.isNotEmpty()) vault.crossed()
        if (outcome == PasteOutcome.Pasted && sealedMutated) vault.changed()
        return outcome
    }

    private suspend fun hasUnlocalCarriedFile(carried: List<Carried>): Boolean {
        val files = vault.files ?: return false
        for (file in carried) {
            val fromUuid = file.from ?: continue
            val uuid = uuidPartOf(file.name) ?: continue
            val targetExists = file.to?.let { files.sealedFile(it, file.name)?.let(files::exists) }
                ?: files.exists(files.plainFile(file.name))
            if (targetExists) continue
            val source = files.sealedFile(fromUuid, file.name)?.takeIf { files.exists(it) }
            if (source != null) continue
            val onlineOnly = files.onlineOnlyUuidsOf(fromUuid)
            val pending = files.pendingMigrationUuidsOf(fromUuid)
            val container = dao.containerByUuid(fromUuid)
            val accountKey = container?.let { dao.accountKeyOfContainer(it.id) }.orEmpty()
            val syncedToDrive = dao.sealedSyncRow(SEALED_CONTAINER, fromUuid, accountKey)?.fileId != null
            if (uuid in onlineOnly || uuid in pending || syncedToDrive) return true
        }
        return false
    }

    // Each file made where it goes, before the rows move: false when one does not open (damaged).
    // What was made is in made, for a refusal to take back
    private suspend fun makeTheFiles(carried: List<Carried>, keys: Map<String, ContainerKey>, made: MutableList<Path>): Boolean {
        val files = vault.files ?: return true
        val cipher = vault.cipher ?: return carried.isEmpty()
        for (file in carried.distinctBy { Triple(it.name, it.from, it.to) }) {
            val uuid = uuidPartOf(file.name) ?: continue
            val plain = files.plainFile(file.name)
            val source = file.from?.let { files.sealedFile(it, file.name) }?.takeIf { files.exists(it) }
            val to = file.to
            if (to != null) {
                val target = files.sealedFile(to, file.name)
                if (target != null && !files.exists(target)) {
                    val key = keys.getValue(to)
                    val written = when {
                        source != null -> {
                            val opening = vault.resealStreaming(cipher, files, source, target, keys.getValue(checkNotNull(file.from)), key, uuid)
                            if (opening is FileOpening.Opened) {
                                made += target
                                true
                            } else {
                                runCatching { files.delete(target) }
                                false
                            }
                        }
                        files.exists(plain) -> withContext(Dispatchers.Default) {
                            files.writeWhole(target) { sink -> files.read(plain) { cipher.sealFile(key, uuid, it, sink) } }
                            made += target
                            true
                        }
                        else -> true
                    }
                    if (!written) return false
                }
                if (file.from != null) {
                    val sealedPoster = files.sealedPosterOf(checkNotNull(file.from), uuid)
                    val targetPoster = files.sealedPosterOf(to, uuid)
                    if (files.exists(sealedPoster) && !files.exists(targetPoster)) {
                        runCatching {
                            val opened = (cipher.open(keys.getValue(file.from), PieceKind.FilePoster, uuid, files.readBytes(sealedPoster)) as? PieceOpening.Opened)?.bytes
                            if (opened != null) {
                                try {
                                    val sealed = cipher.seal(keys.getValue(to), PieceKind.FilePoster, uuid, opened)
                                    files.writeWhole(targetPoster) { sink -> sink.write(sealed, 0, sealed.size) }
                                    made += targetPoster
                                } finally {
                                    opened.fill(0)
                                }
                            }
                        }
                    }
                }
            } else {
                if (!files.exists(plain) && source != null) {
                    val from = checkNotNull(file.from)
                    val opened = withContext(Dispatchers.Default) {
                        val sink = files.openedSink(plain)
                        val opening = runCatching { files.read(source) { cipher.openFile(keys.getValue(from), uuid, it, sink) } }.getOrElse {
                            sink.discard()
                            if (it is IOException) throw it
                            null
                        }
                        if (opening is FileOpening.Opened) {
                            sink.putInPlace()
                            true
                        } else {
                            sink.discard()
                            false
                        }
                    }
                    if (!opened) return false
                    made += plain
                }
                if (file.from != null) {
                    val sealedPoster = files.sealedPosterOf(checkNotNull(file.from), uuid)
                    val plainPoster = files.plainPosterFile(file.name)
                    if (files.exists(sealedPoster) && !files.exists(plainPoster)) {
                        runCatching {
                            val opened = (cipher.open(keys.getValue(file.from), PieceKind.FilePoster, uuid, files.readBytes(sealedPoster)) as? PieceOpening.Opened)?.bytes
                            if (opened != null) {
                                try {
                                    files.writeWhole(plainPoster) { sink -> sink.write(opened, 0, opened.size) }
                                    made += plainPoster
                                } finally {
                                    opened.fill(0)
                                }
                            }
                        }
                    }
                }
            }
            step("file")
        }
        return true
    }

    // ---- THE ROWS ----

    private suspend fun writeRows(
        paste: RowsPaste,
        plans: List<Planned>,
        crossing: Map<Long, Crossing>,
        keys: Map<String, ContainerKey>,
        copySuffix: String,
        now: Instant,
    ): Pair<PasteOutcome, Boolean> {
        var beside = paste.beside
        var moved = false
        var sealedMutated = false
        for (plan in plans) {
            val (outcome, mutated) = when (val row = plan.row) {
                is PastedRow.Container -> containerRow(row.id, paste.isCut, beside, copySuffix, now) to false
                is PastedRow.Folder -> folderRow(row.id, plan, paste, beside, crossing, keys, copySuffix, now)
                is PastedRow.Note -> noteRow(row.id, plan, paste, beside, crossing, keys, copySuffix, now)
            }
            when (outcome) {
                PasteOutcome.Pasted -> {
                    moved = true
                    if (mutated) sealedMutated = true
                }
                PasteOutcome.AlreadyThere -> Unit
                // Never by halves: a row gone, a target gone, a container that is not copied
                else -> throw Refused(outcome)
            }
            if (beside != null) beside = ExplorerNeighbour(plan.row.id, isAfter = true)
            step("row")
        }
        return (if (moved) PasteOutcome.Pasted else PasteOutcome.AlreadyThere) to sealedMutated
    }

    // As the repository's pasteContainer: a container goes beside another one, a plain one is copied
    private suspend fun containerRow(containerId: Long, isCut: Boolean, beside: ExplorerNeighbour?, copySuffix: String, now: Instant): PasteOutcome = when {
        isCut && beside != null -> order.moveContainerBeside(containerId, beside)
        isCut -> if (order.liveContainer(containerId) == null) PasteOutcome.SourceGone else PasteOutcome.AlreadyThere
        dao.container(containerId)?.isEncrypted == true -> PasteOutcome.Encrypted
        else -> order.copyContainer(containerId, copySuffix, now)
    }

    private suspend fun noteRow(
        noteId: Long,
        plan: Planned,
        paste: RowsPaste,
        beside: ExplorerNeighbour?,
        crossing: Map<Long, Crossing>,
        keys: Map<String, ContainerKey>,
        copySuffix: String,
        now: Instant,
    ): Pair<PasteOutcome, Boolean> {
        val target = paste.notePlace ?: return PasteOutcome.TargetGone to false
        if (!plan.crosses) {
            return when {
                paste.isCut -> {
                    val previousPlace = if (plan.from != null) order.liveNote(noteId)?.place else null
                    val outcome = order.moveNoteTo(noteId, target, now, beside)
                    val mutated = outcome == PasteOutcome.Pasted && plan.from != null && previousPlace != null && previousPlace != target
                    outcome to mutated
                }
                plan.from != null -> {
                    val outcome = sameContainerCopy(noteId, target, keys.getValue(plan.from.uuid), copySuffix, now)
                    outcome to (outcome == PasteOutcome.Pasted)
                }
                else -> order.copyNote(noteId, target, copySuffix, now) to false
            }
        }
        order.liveNote(noteId) ?: return PasteOutcome.SourceGone to false
        if (!order.isLive(target)) return PasteOutcome.TargetGone to false
        val c = crossing[noteId] ?: return PasteOutcome.SourceGone to false
        val toKey = plan.to?.let { keys.getValue(it.uuid) }
        if (paste.isCut) {
            placeNote(c, target, order.nextNotePosition(target), toKey, now)
            if (beside != null) order.moveNoteTo(noteId, target, now, beside)
        } else {
            val copy = NoteEntity(
                folderId = target.folderId,
                containerId = target.containerId,
                title = copyTitleOf(c.opened.title, copySuffix),
                content = c.opened.content,
                creationInstant = now,
                updatedInstant = now,
                position = order.nextNotePosition(target),
                mediaStorage = c.opened.mediaStorage,
                icon = c.opened.icon,
                iconColor = c.opened.iconColor,
            )
            order.insertNote(toKey?.let { vault.sealedRow(it, copy) } ?: copy)
        }
        return PasteOutcome.Pasted to true
    }

    // A copy inside one open encrypted container, as K2 makes it: sealed again under its new uuid
    private suspend fun sameContainerCopy(noteId: Long, target: NotePlace, key: ContainerKey, copySuffix: String, now: Instant): PasteOutcome {
        val source = order.liveNote(noteId) ?: return PasteOutcome.SourceGone
        if (!order.isLive(target)) return PasteOutcome.TargetGone
        val opened = vault.fullCopy(key, source) ?: return PasteOutcome.Damaged
        val copy = NoteEntity(
            folderId = target.folderId, containerId = target.containerId, title = copyTitleOf(opened.title, copySuffix), content = opened.content,
            creationInstant = now, updatedInstant = now, position = order.nextNotePosition(target),
            mediaStorage = opened.mediaStorage, icon = opened.icon, iconColor = opened.iconColor,
        )
        order.insertNote(vault.sealedRow(key, copy))
        return PasteOutcome.Pasted
    }

    // A note moved across: its place and its columns in one write, then what Drive kept of it
    private suspend fun placeNote(c: Crossing, target: NotePlace, position: Int, toKey: ContainerKey?, now: Instant) {
        val opened = c.opened
        val sourceAccountKey = border.accountKeyOfNoteUuid(c.row.uuid).orEmpty()
        if (toKey != null) {
            // Its head's edit date moves, as a plain note's does when it changes place
            val sealed = vault.sealedRow(toKey, opened.copy(updatedInstant = now))
            border.placeSealedNote(c.row.id, target.folderId, target.containerId, position, checkNotNull(sealed.sealedHead), checkNotNull(sealed.sealedBody))
            noteCrossed(c, sealed, sourceAccountKey, border.accountKeyOfNoteUuid(c.row.uuid).orEmpty())
        } else {
            border.placeOpenedNote(
                c.row.id, target.folderId, target.containerId, position, opened.title, opened.content,
                opened.creationInstant.toEpochMilliseconds(), now.toEpochMilliseconds(), opened.mediaStorage,
                opened.icon, opened.iconColor,
            )
            noteCrossed(c, null, sourceAccountKey, border.accountKeyOfNoteUuid(c.row.uuid).orEmpty())
        }
    }

    // A note of a folder moved across: it stays in its folder, only its columns change, its dates
    // kept as a plain note's are when its folder moves
    private suspend fun crossInPlace(c: Crossing, toKey: ContainerKey?, sourceAccountKey: String, targetAccountKey: String) {
        val opened = c.opened
        if (toKey != null) {
            val sealed = vault.sealedRow(toKey, opened)
            dao.sealNote(c.row.id, checkNotNull(sealed.sealedHead), checkNotNull(sealed.sealedBody))
            noteCrossed(c, sealed, sourceAccountKey, targetAccountKey)
        } else {
            dao.openNote(
                c.row.id, opened.title, opened.content, opened.creationInstant.toEpochMilliseconds(),
                opened.updatedInstant.toEpochMilliseconds(), opened.mediaStorage, opened.icon, opened.iconColor,
            )
            noteCrossed(c, null, sourceAccountKey, targetAccountKey)
        }
    }

    // What Drive kept of a note that crossed, for its next pass (§6, « A border crossing »: the new
    // side's file goes up first, then the old one is deleted for good if Drive still has the revision
    // remembered; otherwise its text is taken in):
    // - in, from a plain place: its noteSync row holds its title and text in clear; it becomes a
    //   sealedSync row that keeps only Drive's old file, its revision and its `version`, and the sum
    //   of the sealed bytes when they hold that very file's title and text, as the encryption does.
    //   The original names and legends of its files (documentFile) go too, once no plain note names
    //   them;
    // - out of an encrypted container, or between two: the sealed file it leaves waits in
    //   driveDeleteForGood (DELETE_CROSSED, the container it left), with its revision, until its new
    //   side is up; its sealedSync row goes. An old plain file still to delete follows it;
    // - back into the container it left before Drive saw it go: that file is its base again
    // When sourceAccountKey != targetAccountKey (cross-Drive move), each Drive account is independent:
    // the source account keeps its sync row and cleans up its remote copy as a removed note/item, while
    // the target account uploads the item fresh without cross-account fileIds.
    // sealed: the row as written into an encrypted container, null out of the encryption
    private suspend fun noteCrossed(c: Crossing, sealed: NoteEntity?, sourceAccountKey: String, targetAccountKey: String) {
        if (!c.isMove) return
        val uuid = c.row.uuid
        val from = c.from
        val to = c.to
        if (sourceAccountKey != targetAccountKey) {
            attachmentNamesOf(c.opened.content).forEach { name -> if (!dao.aPlainNoteNames(name)) dao.deleteDocumentFileRows(name) }
            return
        }
        if (from == null && to != null) {
            border.noteSyncRow(uuid, sourceAccountKey)?.takeIf { it.fileId.isNotEmpty() }?.let { row ->
                val asSynced = c.opened.title == row.title && c.opened.content == row.content
                val sha = sealed?.takeIf { asSynced }?.let { sha256Hex(sealedNoteFile(checkNotNull(it.sealedHead), checkNotNull(it.sealedBody))) }
                dao.upsertSealedSync(
                    SealedSyncEntity(
                        uuid, SEALED_NOTE, to.uuid, fileId = row.fileId, revision = row.revision, bytesSha256 = sha, isOldPlainFile = true,
                        plainVersion = row.version.ifEmpty { null }, accountKey = targetAccountKey,
                    )
                )
            }
            border.deleteNoteSyncRow(uuid, sourceAccountKey)
            attachmentNamesOf(c.opened.content).forEach { name -> if (!dao.aPlainNoteNames(name)) dao.deleteDocumentFileRows(name) }
        }
        if (from != null) leftSealed(uuid, SEALED_NOTE, from, to, sourceAccountKey)
        if (to != null) cameBackInto(uuid, SEALED_NOTE, to, targetAccountKey)
    }

    // A sealed item gone out of the container `from`, to another one or to a plain place (to null)
    private suspend fun leftSealed(uuid: String, kind: String, from: ContainerEntity, to: ContainerEntity?, accountKey: String) {
        val row = dao.sealedSyncRow(kind, uuid, accountKey)
        when {
            row == null -> Unit
            row.isOldPlainFile -> {
                if (to != null) dao.upsertSealedSync(row.copy(containerUuid = to.uuid, accountKey = accountKey)) else {
                    if (kind == SEALED_NOTE) row.fileId?.let { border.upsertNoteSyncRow(NoteSyncEntity(uuid, it, NOTE_SYNC_UNKNOWN_BASE, "", "", "", deleted = false, accountKey = accountKey)) }
                    if (kind == SEALED_FOLDER) row.fileId?.let { border.upsertFolderSyncRow(FolderSyncEntity(uuid, it, FOLDER_SYNC_UNKNOWN_BASE, deleted = false, accountKey = accountKey)) }
                    dao.deleteSealedSyncRow(kind, uuid, accountKey)
                }
            }
            else -> {
                row.fileId?.let { dao.upsertDeleteForGood(DriveDeleteForGoodEntity(it, from.uuid, uuid, DELETE_CROSSED, row.revision, row.bytesSha256, accountKey = accountKey)) }
                dao.deleteSealedSyncRow(kind, uuid, accountKey)
            }
        }
        // An old plain file of it still to delete goes with it to its new container
        if (to != null) {
            dao.deleteForGoodRowsOf(uuid, accountKey).filter { it.containerUuid == from.uuid && (it.kind == DELETE_PLAIN_NOTE || it.kind == DELETE_PLAIN_FOLDER) }
                .forEach { dao.upsertDeleteForGood(it.copy(containerUuid = to.uuid, accountKey = accountKey)) }
        }
    }

    // Back into the container it left before Drive saw it go: the file it left there is its base again,
    // and the next pass sends what changed over it (or sets it aside, changed there too). An old plain
    // file it holds meanwhile goes to the files to delete for good
    private suspend fun cameBackInto(uuid: String, kind: String, to: ContainerEntity, accountKey: String) {
        val left = dao.deleteForGoodRowsOf(uuid, accountKey).firstOrNull { it.kind == DELETE_CROSSED && it.containerUuid == to.uuid } ?: return
        dao.sealedSyncRow(kind, uuid, accountKey)?.takeIf { it.isOldPlainFile }?.let { old ->
            old.fileId?.let { fileId ->
                dao.upsertDeleteForGood(
                    DriveDeleteForGoodEntity(
                        fileId, to.uuid, uuid, if (kind == SEALED_NOTE) DELETE_PLAIN_NOTE else DELETE_PLAIN_FOLDER, old.revision, old.bytesSha256, old.plainVersion, accountKey = accountKey,
                    )
                )
            }
        }
        dao.deleteDeleteForGood(left.fileId, accountKey)
        dao.upsertSealedSync(SealedSyncEntity(uuid, kind, to.uuid, fileId = left.fileId, revision = left.revision, bytesSha256 = left.bytesSha256, accountKey = accountKey))
    }

    private suspend fun folderCrossed(folder: FolderEntity, from: ContainerEntity?, to: ContainerEntity?, sourceAccountKey: String, targetAccountKey: String) {
        if (sourceAccountKey != targetAccountKey) return
        if (from == null && to != null) {
            border.folderSyncRow(folder.uuid, sourceAccountKey)?.let { row ->
                dao.upsertSealedSync(SealedSyncEntity(folder.uuid, SEALED_FOLDER, to.uuid, fileId = row.fileId, isOldPlainFile = true, accountKey = targetAccountKey))
            }
            border.deleteFolderSyncRow(folder.uuid, sourceAccountKey)
        }
        if (from != null) leftSealed(folder.uuid, SEALED_FOLDER, from, to, sourceAccountKey)
        if (to != null) cameBackInto(folder.uuid, SEALED_FOLDER, to, targetAccountKey)
    }

    private suspend fun folderRow(
        folderId: Long,
        plan: Planned,
        paste: RowsPaste,
        beside: ExplorerNeighbour?,
        crossing: Map<Long, Crossing>,
        keys: Map<String, ContainerKey>,
        copySuffix: String,
        now: Instant,
    ): Pair<PasteOutcome, Boolean> {
        val containerId = paste.folderLevel
        if (!plan.crosses) {
            return when {
                paste.isCut -> order.moveFolderTo(folderId, containerId, now, beside, spaceId = paste.targetSpaceId) to false
                plan.from != null -> {
                    val outcome = vault.copyFolder(folderId, checkNotNull(containerId), copySuffix, now)
                    outcome to (outcome == PasteOutcome.Pasted)
                }
                else -> order.copyFolder(folderId, containerId, copySuffix, now, spaceId = paste.targetSpaceId) to false
            }
        }
        val folder = order.liveFolder(folderId) ?: return PasteOutcome.SourceGone to false
        if (containerId != null && order.liveContainer(containerId) == null) return PasteOutcome.TargetGone to false
        val targetSpaceId = if (containerId != null) null else (paste.targetSpaceId ?: plan.from?.spaceId ?: folder.spaceId)
        val fromKey = plan.from?.let { keys.getValue(it.uuid) }
        val toKey = plan.to?.let { keys.getValue(it.uuid) }
        val head = if (fromKey != null) vault.openFolderHead(fromKey, folder) ?: return PasteOutcome.Damaged to false
            else FolderHead(folder.name, folder.creationInstant.toEpochMilliseconds(), folder.updatedInstant.toEpochMilliseconds())
        val position = order.nextFolderPosition(containerId, targetSpaceId)
        if (paste.isCut) {
            val sourceAccountKey = border.accountKeyOfFolderUuid(folder.uuid).orEmpty()
            // The folder first, then each of its notes: the guard checks each row as it is written
            if (toKey != null) {
                val sealed = vault.seal(toKey, com.melanoxy.noteelus.data.cipher.PieceKind.FolderHead, folder.uuid, head.copy(edited = now.toEpochMilliseconds()).bytes())
                border.placeSealedFolder(folderId, checkNotNull(containerId), position, sealed)
            } else {
                border.placeOpenedFolder(folderId, containerId, position, head.name, head.created, now.toEpochMilliseconds(), spaceId = targetSpaceId)
            }
            val targetAccountKey = border.accountKeyOfFolderUuid(folder.uuid).orEmpty()
            folderCrossed(folder, plan.from, plan.to, sourceAccountKey, targetAccountKey)
            // Each of them was opened before the transaction; one that was not (nothing can add one
            // while the session's order is held) would stay sealed in a plain place, or plain in an
            // encrypted one, with no write for the guard to refuse: the whole action is refused
            for (note in border.everyNoteOf(folderId).filter { !it.waitsForSeal }) {
                crossInPlace(crossing[note.id] ?: throw Refused(PasteOutcome.SourceGone), toKey, sourceAccountKey, targetAccountKey)
            }
            if (beside != null) order.moveFolderTo(folderId, containerId, now, beside, spaceId = targetSpaceId)
        } else {
            val copy = FolderEntity(name = "${head.name} $copySuffix", updatedInstant = now, creationInstant = now, position = position, containerId = containerId, spaceId = targetSpaceId)
            val copyId = order.insertFolder(toKey?.let { vault.sealedFolderRow(it, copy) } ?: copy)
            order.notesOf(folderId).inExplorerOrder(SortMode.Manual).forEachIndexed { notePosition, note ->
                val c = crossing[note.id] ?: return@forEachIndexed
                val noteCopy = NoteEntity(
                    folderId = copyId, title = c.opened.title, content = c.opened.content,
                    creationInstant = now, updatedInstant = now, position = notePosition,
                    mediaStorage = c.opened.mediaStorage, icon = c.opened.icon, iconColor = c.opened.iconColor,
                )
                order.insertNote(toKey?.let { vault.sealedRow(it, noteCopy) } ?: noteCopy)
            }
        }
        return PasteOutcome.Pasted to true
    }

    // ---- ONCE COMMITTED ----

    // The old copies go once the new ones are there, never a file whose only copy it is
    private suspend fun afterTheCommit(crossing: Collection<Crossing>, carried: List<Carried>, keys: Map<String, ContainerKey>) {
        val files = vault.files
        if (files != null) {
            // A plain copy, once sealed where it went, named by no plain note any more, and waited
            // for by no other encrypted container (plainCopyMayGo); if no local plain copy exists,
            // mark the UUID as pending migration so Drive sync seals and deletes any plain twin.
            for (file in carried.filter { it.isMove && it.to != null }.distinctBy { it.name to it.to }) {
                val toUuid = checkNotNull(file.to)
                val sealed = files.sealedFile(toUuid, file.name) ?: continue
                val plain = files.plainFile(file.name)
                val uuid = uuidPartOf(file.name)
                if (files.exists(sealed)) {
                    if (files.exists(plain) && vault.plainCopyMayGo(file.name)) runCatching { files.delete(plain) }
                    vault.migratePlainPosterAndCleanTemp(toUuid, file.name)
                } else if (file.from == null && uuid != null) {
                    files.markPendingMigration(toUuid, listOf(uuid))
                }
            }
            step("plain copies")
            // The sealed copy of the container left, once none of its notes names it and the new copy
            // is there. Its opened copy for a player goes too
            for ((fromUuid, leaving) in carried.filter { it.isMove && it.from != null }.groupBy { checkNotNull(it.from) }) {
                val container = dao.containerByUuid(fromUuid) ?: continue
                val stillNamed = vault.attachmentNamesOfContainer(container, keys.getValue(fromUuid)) ?: continue
                for (file in leaving) {
                    if (file.name in stillNamed) continue
                    val old = files.sealedFile(fromUuid, file.name) ?: continue
                    val there = file.to?.let { to -> files.sealedFile(to, file.name)?.let(files::exists) } ?: files.exists(files.plainFile(file.name))
                    if (there) runCatching { files.delete(old) }
                    runCatching { files.delete(files.openFolder(fromUuid) / file.name) }
                }
            }
            step("sealed copies")
            // The api answers and device-local plaintext snapshots of a note gone into encryption were kept in clear
            crossing.filter { it.isMove && it.from == null && it.to != null }.forEach { c ->
                runCatching { files.delete(files.plainFile(apiAnswersFileName(c.row.id))) }
                runCatching { files.delete(files.noteSnapshotsFile(c.row.uuid)) }
                runCatching { vault.versionHistory?.deleteForNote(c.row.uuid) }
                runCatching { vault.versionHistory?.clearExternalConflictsForNote(c.row.uuid) }
            }
        }
        // The old pages of a text gone into the encryption: the journal and the free pages
        if (crossing.any { it.isMove && it.from == null && it.to != null }) runCatching { vault.cleanTheDatabase(vacuum = true) }
        step("cleaned")
    }
}

// At launch, in the vault's turn: a plain file whose sealed copy is whole in an encrypted container's
// folder (writeWhole puts it there only once whole), that no plain note names and that no other
// encrypted container still waits for (plainCopyMayGo: one whose files' job has not finished may
// name it in a sealed note, and have no other copy) is deleted. It is
// what a crossing, an encryption or a removal killed in the middle leaves in clear: the start of a
// move out (the file opened, the note still sealed), the end of a move in (the note sealed, its
// plain copy not deleted yet). In the turn, so that it can never meet a removal putting such a file
// in place for the rows it is about to open
internal suspend fun ContainerVault.deletePlainTwinsOfSealedFiles() = turns.withLock {
    val files = files ?: return@withLock
    val sealed = dao.encryptedContainers().flatMap { files.sealedUuidsOf(it.uuid) }.toSet()
    for (name in files.plainNamesOf(sealed)) {
        if (plainCopyMayGo(name)) runCatching { files.delete(files.plainFile(name)) }
    }
}
