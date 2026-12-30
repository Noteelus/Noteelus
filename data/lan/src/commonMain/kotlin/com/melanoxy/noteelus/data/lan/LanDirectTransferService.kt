package com.melanoxy.noteelus.data.lan

import com.melanoxy.noteelus.core.database.model.LanReceiveDestination
import com.melanoxy.noteelus.data.drive.SharedDriveService
import com.melanoxy.noteelus.core.notee.attachmentNamesOf
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.platform.FileSaver
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import kotlin.io.encoding.Base64
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import com.melanoxy.noteelus.core.common.IoDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val OFFER_DECISION_TIMEOUT_MS = 90_000L
private const val COMPLETE_ACK_TIMEOUT_MS = 60_000L
private const val MAX_CHUNK_RAW_BYTES = LAN_ATTACHMENT_CHUNK_BYTES
private const val MAX_CONCURRENT_INCOMING_OFFERS = 8

// The receiver hears nothing while its user decides, nor when the sender's device is gone
private const val RECEIVER_SILENCE_MS = 120_000

// Left on the disk for the notes and the system once a transfer is saved
private const val FREE_BYTES_TO_KEEP = 50L * 1024 * 1024

// No file is this big: a guard for the sums of what another device declares
private const val MAX_DECLARED_FILE_BYTES = 1L shl 50

// How long a goodbye may wait for a connection that no longer takes anything
private const val CANCEL_NOTICE_TIMEOUT_MS = 1_000L

// open: anew at each call, for a reader that takes the file piece by piece. null when it cannot be read
class LanDirectOutgoingFile(
    val displayName: String,
    val storedName: String? = null,
    val open: suspend () -> RandomAccessByteSource?,
)

data class LanIncomingDirectOffer(
    val transferId: String,
    val senderDeviceId: String,
    val senderDeviceName: String,
    val kind: LanDirectKind,
    val noteTitle: String?,
    val files: List<LanDirectFileMeta>,
    val totalBytes: Long,
)

sealed interface LanDirectAcceptTarget {
    data object Disk : LanDirectAcceptTarget
    data object CurrentNote : LanDirectAcceptTarget
    data object NewNote : LanDirectAcceptTarget
    data object ImportNote : LanDirectAcceptTarget
}

data class LanDirectProgress(
    val transferId: String,
    val peerName: String,
    val label: String,
    val isOutgoing: Boolean,
    val bytesTransferred: Long,
    val totalBytes: Long,
    val waitingAcceptance: Boolean,
)

sealed interface LanDirectTransferEvent {
    data class Sent(val transferId: String, val peerName: String, val label: String, val fileCount: Int) : LanDirectTransferEvent
    data class SendDeclined(val transferId: String, val peerName: String, val reason: String?) : LanDirectTransferEvent
    data class SendFailed(val transferId: String, val peerName: String, val reason: String?) : LanDirectTransferEvent
    data class ReceivedToDisk(
        val transferId: String,
        val senderName: String,
        val savedNames: List<String>,
        val locationLabel: String,
    ) : LanDirectTransferEvent
    data class ReceivedToNote(
        val transferId: String,
        val senderName: String,
        val noteId: Long,
        val noteTitle: String,
        val isNewNote: Boolean,
        val fileCount: Int,
    ) : LanDirectTransferEvent
    data class ReceiveFailed(val transferId: String, val senderName: String, val reason: String?) : LanDirectTransferEvent
}

/**
 * One-shot peer-to-peer LAN file & note transfer service riding on [LanTransport].
 *
 * Incoming offers arrive through [LanSpaceService.directIncomingHandler] on the same TCP listener
 * socket as LAN Spaces without touching any cloud or database schema.
 */
class LanDirectTransferService(
    private val transport: LanTransport,
    private val database: NoteeDatabase,
    private val noteRepository: NoteRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val diskWriter: LanDirectDiskWriter,
    private val scope: CoroutineScope,
    private val noteFiles: NoteFiles? = null,
    private val sources: StoredFileSources? = null,
    private val vault: ContainerVault? = null,
    private val appLock: AppLock? = null,
    private val sharedDriveService: SharedDriveService? = null,
    private val fileSaver: FileSaver? = null,
) : LanDirectIncomingHandler {

    /**
     * Discovered LAN peers deduplicated by identity & endpoint so UDP beacon timestamps
     * do not trigger UI recompositions every 2 seconds.
     */
    val availablePeersFlow: StateFlow<List<LanPeer>> = transport.discoveredPeers
        .distinctUntilChangedBy { peers -> peers.map { Triple(it.deviceId, it.deviceName, it.host to it.port) } }
        .stateIn(scope, SharingStarted.Eagerly, transport.discoveredPeers.value)

    private val pendingOffersState = MutableStateFlow<List<LanIncomingDirectOffer>>(emptyList())
    val pendingOffersFlow: StateFlow<List<LanIncomingDirectOffer>> = pendingOffersState.asStateFlow()

    private val activeTransfersState = MutableStateFlow<List<LanDirectProgress>>(emptyList())
    val activeTransfersFlow: StateFlow<List<LanDirectProgress>> = activeTransfersState.asStateFlow()

    private val eventsMutable = MutableSharedFlow<LanDirectTransferEvent>(extraBufferCapacity = 32)
    val eventsFlow: SharedFlow<LanDirectTransferEvent> = eventsMutable.asSharedFlow()

    private val sessionsMutex = Mutex()
    private val incomingSessions = linkedMapOf<String, IncomingSession>()
    private val outgoingConnections = linkedMapOf<String, OutgoingHandle>()

    private data class OutgoingHandle(
        val conn: LanConnection,
        val job: Job,
    )

    private class OutgoingFile(val meta: LanDirectFileMeta, val open: suspend () -> RandomAccessByteSource?)

    // A file of an offer as it comes, its chunks in order. To the disk it is written as it comes;
    // into a note it waits in memory, which is why a note has a limit
    private class IncomingFile(val meta: LanDirectFileMeta) {
        var nextChunk = 0
        var receivedBytes = 0L
        var isComplete = false
        var diskFile: LanDiskFile? = null
        var bytes: ByteArray? = null
    }

    private class IncomingSession(
        val offer: LanMessage.DirectOffer,
        val conn: LanConnection,
        var decisionTimeoutJob: Job? = null,
    ) {
        val lock = Mutex()
        val filesById: Map<String, IncomingFile> = offer.files.associateTo(linkedMapOf()) { it.fileId to IncomingFile(it) }
        var accepted: Boolean = false
        var target: LanDirectAcceptTarget = LanDirectAcceptTarget.Disk
        var finished: Boolean = false
        var noteTitle: String = offer.noteTitle.orEmpty()
        var noteContent: String = ""
        var notePayloadReceived: Boolean = offer.kind != LanDirectKind.NOTE
        var totalReceivedBytes: Long = 0L

        // Under the lock. What came is forgotten, and nothing of it stays on the disk
        fun giveUp() {
            finished = true
            filesById.values.forEach { file ->
                file.diskFile?.discard()
                file.diskFile = null
                file.bytes = null
            }
        }
    }

    // A file received whole, out of its session's hands
    private class ReceivedFile(val meta: LanDirectFileMeta, val diskFile: LanDiskFile?, val bytes: ByteArray)

    fun diskFolderLabel(): String {
        val custom = userPreferencesRepository.lanReceiveDiskFolderFlow.value
        return if (diskWriter.canChooseFolder && !custom.isNullOrBlank()) custom else diskWriter.defaultFolderLabel()
    }

    suspend fun canAddToCurrentNote(): Pair<Boolean, String?> {
        val openId = noteRepository.noteEditorSession.openNoteId ?: return false to null
        val note = database.noteDao().getNoteById(openId).first() ?: return false to null
        if (note.deletedAt != null) return false to null
        val container = containerOf(note)
        if (container?.isKeychain == true) return false to null
        if (container?.isEncrypted == true && vault?.isOpen(container.uuid) != true) return false to null
        val readOnlyIds = sharedDriveService?.readOnlyNoteIdsFlow?.first() ?: emptySet()
        if (openId in readOnlyIds) return false to null
        return true to note.title.ifBlank { null }
    }

    fun sendFiles(peer: LanPeer, files: List<LanDirectOutgoingFile>): String? {
        if (files.isEmpty()) return null
        return launchOutgoing { transferId -> runOutgoingFiles(transferId, peer, files) }
    }

    fun sendNote(peer: LanPeer, noteId: Long): String =
        launchOutgoing { transferId -> runOutgoingNote(transferId, peer, noteId) }

    private fun launchOutgoing(block: suspend (transferId: String) -> Unit): String {
        val transferId = Uuid.random().toString()
        val job = scope.launch(Dispatchers.Default) { block(transferId) }
        job.invokeOnCompletion {
            scope.launch {
                sessionsMutex.withLock { outgoingConnections.remove(transferId) }
                removeProgress(transferId)
            }
        }
        return transferId
    }

    fun cancelTransfer(transferId: String) {
        scope.launch {
            val outgoing = sessionsMutex.withLock { outgoingConnections.remove(transferId) }
            if (outgoing != null) {
                sayCancelled(outgoing.conn, transferId)
                outgoing.conn.close()
                outgoing.job.cancel()
                removeProgress(transferId)
                return@launch
            }
            val incoming = sessionsMutex.withLock { incomingSessions.remove(transferId) }
            if (incoming != null) {
                incoming.decisionTimeoutJob?.cancel()
                incoming.lock.withLock { incoming.giveUp() }
                removePendingOffer(transferId)
                sayCancelled(incoming.conn, transferId)
                incoming.conn.close()
                removeProgress(transferId)
            }
        }
    }

    private suspend fun sayCancelled(conn: LanConnection, transferId: String) {
        withTimeoutOrNull(CANCEL_NOTICE_TIMEOUT_MS) {
            runCatching { conn.send(encodeLanMessage(LanMessage.DirectCancel(transferId, "cancelled"))) }
        }
    }

    fun acceptOffer(transferId: String, target: LanDirectAcceptTarget) {
        scope.launch(Dispatchers.Default) {
            val session = sessionsMutex.withLock { incomingSessions[transferId] } ?: return@launch
            val shouldStart = session.lock.withLock {
                if (session.accepted || session.finished) return@withLock false
                session.decisionTimeoutJob?.cancel()
                session.decisionTimeoutJob = null
                session.accepted = true
                session.target = targetFor(session.offer, target)
                true
            }
            if (!shouldStart) return@launch
            removePendingOffer(transferId)
            if (appLock?.state?.value?.isLocked == true) {
                rejectAndClose(session, "locked")
                return@launch
            }
            sendAcceptedResponse(session)
        }
    }

    // Files too big for a note go to the disk, whatever was chosen
    private fun targetFor(offer: LanMessage.DirectOffer, chosen: LanDirectAcceptTarget): LanDirectAcceptTarget = when {
        offer.kind == LanDirectKind.NOTE -> LanDirectAcceptTarget.ImportNote
        offer.files.fitInANote() -> chosen
        else -> LanDirectAcceptTarget.Disk
    }

    private suspend fun hasRoomFor(session: IncomingSession): Boolean {
        if (session.target != LanDirectAcceptTarget.Disk) return true
        val free = diskWriter.freeBytes(userPreferencesRepository.lanReceiveDiskFolderFlow.value) ?: return true
        return session.offer.totalBytes + FREE_BYTES_TO_KEEP <= free
    }

    private suspend fun sendAcceptedResponse(session: IncomingSession) {
        val transferId = session.offer.transferId
        if (!hasRoomFor(session)) {
            rejectAndClose(session, "no_space")
            eventsMutable.tryEmit(LanDirectTransferEvent.ReceiveFailed(transferId, session.offer.senderDeviceName, "no_space"))
            return
        }
        upsertProgress(
            LanDirectProgress(
                transferId = transferId,
                peerName = session.offer.senderDeviceName,
                label = offerLabel(session.offer),
                isOutgoing = false,
                bytesTransferred = 0L,
                totalBytes = session.offer.totalBytes,
                waitingAcceptance = false,
            )
        )
        val sent = runCatching {
            session.conn.send(encodeLanMessage(LanMessage.DirectResponse(transferId, accepted = true)))
        }.isSuccess
        if (!sent) {
            session.lock.withLock { session.giveUp() }
            cleanupIncoming(transferId, session)
            session.conn.close()
            eventsMutable.tryEmit(LanDirectTransferEvent.ReceiveFailed(transferId, session.offer.senderDeviceName, "disconnected"))
        }
    }

    fun declineOffer(transferId: String, reason: String = "declined") {
        scope.launch(Dispatchers.Default) {
            val session = sessionsMutex.withLock { incomingSessions.remove(transferId) } ?: return@launch
            session.decisionTimeoutJob?.cancel()
            session.lock.withLock { session.giveUp() }
            removePendingOffer(transferId)
            removeProgress(transferId)
            sendRejection(session.conn, transferId, reason)
            session.conn.close()
        }
    }

    override suspend fun onOffer(offer: LanMessage.DirectOffer, conn: LanConnection): Any? {
        if (offer.senderDeviceId == transport.localDeviceId) return null
        if (offer.transferId.isBlank() || offer.files.any { it.fileId.isBlank() }) {
            sendRejection(conn, offer.transferId, "invalid")
            return null
        }
        if (offer.files.size > LAN_MAX_DIRECT_FILE_COUNT ||
            offer.totalBytes < 0L ||
            offer.files.any { it.sizeBytes !in 0L..MAX_DECLARED_FILE_BYTES } ||
            (offer.kind == LanDirectKind.NOTE && !offer.files.fitInANote())
        ) {
            sendRejection(conn, offer.transferId, "too_large")
            return null
        }
        if (appLock?.state?.value?.isLocked == true) {
            sendRejection(conn, offer.transferId, "locked")
            return null
        }
        if (offer.kind == LanDirectKind.FILE && offer.files.isEmpty()) {
            sendRejection(conn, offer.transferId, "empty")
            return null
        }

        val sanitizedOffer = offer.copy(
            totalBytes = offer.files.sumOf { it.sizeBytes },
            files = offer.files.map { meta ->
                meta.copy(displayName = sanitizeLanDirectFileName(meta.displayName))
            },
        )
        if (sanitizedOffer.files.distinctBy { it.fileId }.size != sanitizedOffer.files.size) {
            sendRejection(conn, sanitizedOffer.transferId, "invalid")
            return null
        }

        val askConfirm = userPreferencesRepository.lanReceiveAskConfirmationFlow.value
        val session = IncomingSession(
            offer = sanitizedOffer,
            conn = conn,
        )
        if (!askConfirm) {
            session.accepted = true
            val preferred = when (userPreferencesRepository.lanReceiveDestinationFlow.value) {
                LanReceiveDestination.DISK, LanReceiveDestination.ASK -> LanDirectAcceptTarget.Disk
                LanReceiveDestination.CURRENT_NOTE -> LanDirectAcceptTarget.CurrentNote
                LanReceiveDestination.NEW_NOTE -> LanDirectAcceptTarget.NewNote
            }
            session.target = targetFor(sanitizedOffer, preferred)
        }

        val rejectReason = sessionsMutex.withLock {
            when {
                sanitizedOffer.transferId in incomingSessions -> "duplicate"
                incomingSessions.size >= MAX_CONCURRENT_INCOMING_OFFERS -> "busy"
                else -> {
                    incomingSessions[sanitizedOffer.transferId] = session
                    null
                }
            }
        }
        if (rejectReason != null) {
            sendRejection(conn, sanitizedOffer.transferId, rejectReason)
            return null
        }
        conn.allowSilence(RECEIVER_SILENCE_MS)

        if (!askConfirm) {
            scope.launch(Dispatchers.Default) { sendAcceptedResponse(session) }
            return session
        }

        session.decisionTimeoutJob = scope.launch {
            delay(OFFER_DECISION_TIMEOUT_MS)
            declineOffer(sanitizedOffer.transferId, reason = "timeout")
        }
        val prompt = LanIncomingDirectOffer(
            transferId = sanitizedOffer.transferId,
            senderDeviceId = sanitizedOffer.senderDeviceId,
            senderDeviceName = sanitizedOffer.senderDeviceName,
            kind = sanitizedOffer.kind,
            noteTitle = sanitizedOffer.noteTitle,
            files = sanitizedOffer.files,
            totalBytes = sanitizedOffer.totalBytes,
        )
        pendingOffersState.update { current ->
            if (current.any { it.transferId == prompt.transferId }) current else current + prompt
        }
        return session
    }

    override suspend fun onFrame(session: Any, message: LanMessage): Boolean {
        val inc = session as? IncomingSession ?: return false
        return when (message) {
            is LanMessage.DirectNotePayload -> {
                if (message.transferId != inc.offer.transferId || inc.offer.kind != LanDirectKind.NOTE) return false
                var rejected = false
                var ready = false
                inc.lock.withLock {
                    if (!inc.accepted || inc.finished) {
                        rejected = true
                        return@withLock
                    }
                    inc.noteTitle = message.title
                    inc.noteContent = message.content
                    inc.notePayloadReceived = true
                    ready = isAllReceivedLocked(inc)
                }
                if (rejected) return false
                if (ready) {
                    finalizeIncoming(inc)
                    false
                } else true
            }

            is LanMessage.DirectFileChunk -> {
                if (message.transferId != inc.offer.transferId) return false
                val file = inc.filesById[message.fileId] ?: return false
                val maxChunksForFile = file.meta.sizeBytes / MAX_CHUNK_RAW_BYTES + 2
                if (message.totalChunks <= 0 ||
                    message.totalChunks > maxChunksForFile ||
                    message.chunkIndex !in 0 until message.totalChunks
                ) {
                    return false
                }
                val chunkBytes = runCatching { Base64.decode(message.dataBase64) }.getOrNull() ?: return false
                if (chunkBytes.size > MAX_CHUNK_RAW_BYTES) return false

                var rejected = false
                var failure: String? = null
                var ready = false
                var bytesNow = 0L
                inc.lock.withLock {
                    if (!inc.accepted || inc.finished) {
                        rejected = true
                        return@withLock
                    }
                    failure = takeChunkLocked(inc, file, message, chunkBytes)
                    if (failure != null) {
                        inc.giveUp()
                        return@withLock
                    }
                    bytesNow = inc.totalReceivedBytes
                    ready = isAllReceivedLocked(inc)
                }
                if (rejected) return false
                failure?.let { reason ->
                    sendCompleteAndClose(inc, ok = false, error = reason)
                    eventsMutable.tryEmit(LanDirectTransferEvent.ReceiveFailed(inc.offer.transferId, inc.offer.senderDeviceName, reason))
                    return false
                }
                upsertProgress(
                    LanDirectProgress(
                        transferId = inc.offer.transferId,
                        peerName = inc.offer.senderDeviceName,
                        label = offerLabel(inc.offer),
                        isOutgoing = false,
                        bytesTransferred = bytesNow,
                        totalBytes = inc.offer.totalBytes,
                        waitingAcceptance = false,
                    )
                )
                if (ready) {
                    finalizeIncoming(inc)
                    false
                } else true
            }

            is LanMessage.DirectCancel -> {
                if (message.transferId != inc.offer.transferId) return false
                val wasReceiving = inc.lock.withLock { (inc.accepted && !inc.finished).also { inc.giveUp() } }
                cleanupIncoming(inc.offer.transferId, inc)
                if (wasReceiving) {
                    eventsMutable.tryEmit(LanDirectTransferEvent.ReceiveFailed(inc.offer.transferId, inc.offer.senderDeviceName, "cancelled"))
                }
                false
            }

            else -> true
        }
    }

    override suspend fun onClosed(session: Any) = withContext(NonCancellable) {
        val inc = session as? IncomingSession ?: return@withContext
        inc.decisionTimeoutJob?.cancel()
        val interrupted = inc.lock.withLock {
            val wasActive = inc.accepted && !inc.finished
            inc.giveUp()
            wasActive
        }
        val id = inc.offer.transferId
        sessionsMutex.withLock { incomingSessions.remove(id) }
        removePendingOffer(id)
        removeProgress(id)
        if (interrupted) {
            eventsMutable.tryEmit(LanDirectTransferEvent.ReceiveFailed(id, inc.offer.senderDeviceName, "disconnected"))
        }
    }

    // Why the transfer cannot go on; null when the chunk is taken. The connection keeps the order the
    // sender gives, file after file: a chunk out of its place comes from something else
    private suspend fun takeChunkLocked(
        inc: IncomingSession,
        file: IncomingFile,
        message: LanMessage.DirectFileChunk,
        chunkBytes: ByteArray,
    ): String? {
        val receivedBytes = file.receivedBytes + chunkBytes.size
        val isLast = message.chunkIndex == message.totalChunks - 1
        if (file.isComplete || message.chunkIndex != file.nextChunk) return "size_mismatch"
        if (receivedBytes > file.meta.sizeBytes || (isLast && receivedBytes != file.meta.sizeBytes)) return "size_mismatch"
        if (file.nextChunk == 0 && !makePlaceFor(inc.target, file)) return "disk_write_failed"
        val memory = file.bytes
        if (memory != null) {
            chunkBytes.copyInto(memory, destinationOffset = file.receivedBytes.toInt())
        } else {
            try {
                file.diskFile?.write(chunkBytes) ?: return "disk_write_failed"
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                return "disk_write_failed"
            }
        }
        file.nextChunk++
        file.receivedBytes = receivedBytes
        file.isComplete = isLast
        inc.totalReceivedBytes += chunkBytes.size
        return null
    }

    // Where the folder cannot be written, a file small enough is asked a place for once it is there
    private suspend fun makePlaceFor(target: LanDirectAcceptTarget, file: IncomingFile): Boolean {
        if (target == LanDirectAcceptTarget.Disk) {
            file.diskFile = diskWriter.createFile(file.meta.displayName, userPreferencesRepository.lanReceiveDiskFolderFlow.value)
            if (file.diskFile != null) return true
            if (fileSaver == null || !listOf(file.meta).fitInANote()) return false
        }
        file.bytes = ByteArray(file.meta.sizeBytes.toInt())
        return true
    }

    private fun isAllReceivedLocked(inc: IncomingSession): Boolean =
        inc.notePayloadReceived && inc.filesById.values.all { it.isComplete }

    private suspend fun finalizeIncoming(inc: IncomingSession) {
        val files = inc.lock.withLock {
            if (inc.finished) return
            val received = inc.filesById.values.map { ReceivedFile(it.meta, it.diskFile, it.bytes ?: ByteArray(0)) }
            // They are this function's now: whoever gives the session up finds nothing to throw away
            inc.filesById.values.forEach { file ->
                file.diskFile = null
                file.bytes = null
            }
            inc.finished = true
            received
        }

        val transferId = inc.offer.transferId
        val senderName = inc.offer.senderDeviceName
        val savedEvent: LanDirectTransferEvent = try {
            when {
                // Accepted before the lock, and no note is read or written for it: a long film whose
                // reception outlasts the lock's delay is kept
                inc.target == LanDirectAcceptTarget.Disk -> saveIncomingToDisk(transferId, senderName, files)
                appLock?.state?.value?.isLocked == true -> LanDirectTransferEvent.ReceiveFailed(transferId, senderName, "locked")
                inc.target == LanDirectAcceptTarget.CurrentNote -> saveIncomingToCurrentOrNewNote(transferId, senderName, files)
                inc.target == LanDirectAcceptTarget.NewNote -> saveIncomingToNewNote(transferId, senderName, files)
                else -> saveIncomingNote(transferId, senderName, inc.noteTitle, inc.noteContent, files)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            AppDiagnostics.recordError(
                tag = "lan-transfer",
                event = "receive_save_failed",
                throwable = e,
                reportToTelemetry = true,
            )
            LanDirectTransferEvent.ReceiveFailed(transferId, senderName, e.message ?: "save_failed")
        } finally {
            files.forEach { it.diskFile?.discard() }
        }

        val ok = savedEvent is LanDirectTransferEvent.ReceivedToDisk || savedEvent is LanDirectTransferEvent.ReceivedToNote
        val errReason = (savedEvent as? LanDirectTransferEvent.ReceiveFailed)?.reason
        sendCompleteAndClose(inc, ok = ok, error = errReason)
        cleanupIncoming(transferId, inc)
        eventsMutable.tryEmit(savedEvent)
    }

    private suspend fun saveIncomingToDisk(
        transferId: String,
        senderName: String,
        files: List<ReceivedFile>,
    ): LanDirectTransferEvent {
        val savedNames = mutableListOf<String>()
        var locationLabel = diskFolderLabel()
        for (file in files) {
            val name = file.meta.displayName
            if (file.diskFile != null) {
                val saved = file.diskFile.finish() ?: return LanDirectTransferEvent.ReceiveFailed(transferId, senderName, "disk_write_failed")
                savedNames += saved.savedName
                locationLabel = saved.locationLabel
            } else {
                val ext = name.substringAfterLast('.', "").ifBlank { "bin" }
                val base = name.substringBeforeLast('.').ifBlank { name }
                if (fileSaver?.saveFile(file.bytes, base, ext) != true) {
                    return LanDirectTransferEvent.ReceiveFailed(transferId, senderName, "disk_write_failed")
                }
                savedNames += name
            }
        }
        return LanDirectTransferEvent.ReceivedToDisk(transferId, senderName, savedNames, locationLabel)
    }

    private suspend fun storeIncomingEmbeds(
        batch: NoteFiles.Batch,
        files: List<ReceivedFile>,
    ): List<String> = files.map { file ->
        val name = file.meta.displayName
        val ext = name.substringAfterLast('.', "").ifBlank { "bin" }
        val stored = batch.store(name, ext, file.bytes)
        buildEmbedLine(name, stored.storedName)
    }

    private suspend fun saveIncomingToCurrentOrNewNote(
        transferId: String,
        senderName: String,
        files: List<ReceivedFile>,
    ): LanDirectTransferEvent {
        val (canAppend, _) = canAddToCurrentNote()
        if (!canAppend) return saveIncomingToNewNote(transferId, senderName, files)
        val openId = noteRepository.noteEditorSession.openNoteId ?: return saveIncomingToNewNote(transferId, senderName, files)
        val note = database.noteDao().getNoteById(openId).first() ?: return saveIncomingToNewNote(transferId, senderName, files)
        val nf = noteFiles ?: return LanDirectTransferEvent.ReceiveFailed(transferId, senderName, "storage_unavailable")
        val batch = nf.batch(noteId = openId, draftPlace = null, openText = null, legend = "")
        val snippet = storeIncomingEmbeds(batch, files).joinToString("\n")
        if (!noteRepository.appendOrPrependNoteContent(openId, snippet, prepend = false)) {
            return saveIncomingToNewNote(transferId, senderName, files)
        }
        return LanDirectTransferEvent.ReceivedToNote(
            transferId = transferId,
            senderName = senderName,
            noteId = openId,
            noteTitle = note.title,
            isNewNote = false,
            fileCount = files.size,
        )
    }

    private suspend fun saveIncomingToNewNote(
        transferId: String,
        senderName: String,
        files: List<ReceivedFile>,
    ): LanDirectTransferEvent {
        val nf = noteFiles ?: return LanDirectTransferEvent.ReceiveFailed(transferId, senderName, "storage_unavailable")
        val place = noteRepository.defaultNotePlaceInActiveSpace(createFolderIfEmpty = true)
            ?: return LanDirectTransferEvent.ReceiveFailed(transferId, senderName, "no_writable_space")
        val batch = nf.batch(noteId = null, draftPlace = place, openText = null, legend = "")
        val content = storeIncomingEmbeds(batch, files).joinToString("\n\n")
        val title = if (files.size == 1) {
            files[0].meta.displayName.substringBeforeLast('.').ifBlank { files[0].meta.displayName }
        } else {
            senderName.ifBlank { "LAN" }
        }
        val noteId = noteRepository.createNote(
            place = place,
            title = title,
            content = content,
            uuid = Uuid.random().toString(),
        )
        return LanDirectTransferEvent.ReceivedToNote(
            transferId = transferId,
            senderName = senderName,
            noteId = noteId,
            noteTitle = title,
            isNewNote = true,
            fileCount = files.size,
        )
    }

    private suspend fun saveIncomingNote(
        transferId: String,
        senderName: String,
        noteTitle: String,
        noteContent: String,
        files: List<ReceivedFile>,
    ): LanDirectTransferEvent {
        val place = noteRepository.defaultNotePlaceInActiveSpace(createFolderIfEmpty = true)
            ?: return LanDirectTransferEvent.ReceiveFailed(transferId, senderName, "no_writable_space")
        var updatedContent = noteContent
        if (files.isNotEmpty()) {
            val nf = noteFiles ?: return LanDirectTransferEvent.ReceiveFailed(transferId, senderName, "storage_unavailable")
            val batch = nf.batch(noteId = null, draftPlace = place, openText = null, legend = "")
            val renameMap = linkedMapOf<String, String>()
            for (file in files) {
                val ext = file.meta.displayName.substringAfterLast('.', "").ifBlank { "bin" }
                val stored = batch.store(file.meta.displayName, ext, file.bytes)
                val origStored = file.meta.storedName
                if (!origStored.isNullOrBlank() && origStored != stored.storedName) {
                    renameMap[origStored] = stored.storedName
                }
            }
            for ((oldName, newName) in renameMap) {
                updatedContent = updatedContent.replace(oldName, newName)
            }
        }
        val finalTitle = noteTitle.ifBlank { "Note" }
        val noteId = noteRepository.createNote(
            place = place,
            title = finalTitle,
            content = updatedContent,
            uuid = Uuid.random().toString(),
        )
        return LanDirectTransferEvent.ReceivedToNote(
            transferId = transferId,
            senderName = senderName,
            noteId = noteId,
            noteTitle = finalTitle,
            isNewNote = true,
            fileCount = files.size,
        )
    }

    private suspend fun runOutgoingFiles(
        transferId: String,
        peer: LanPeer,
        files: List<LanDirectOutgoingFile>,
    ) {
        if (files.size > LAN_MAX_DIRECT_FILE_COUNT) {
            eventsMutable.tryEmit(LanDirectTransferEvent.SendFailed(transferId, peer.deviceName, "too_large"))
            return
        }
        val prepared = files.map { file ->
            outgoingFileOf(file.displayName, file.storedName, file.open) ?: run {
                eventsMutable.tryEmit(LanDirectTransferEvent.SendFailed(transferId, peer.deviceName, "read_failed"))
                return
            }
        }
        val offer = LanMessage.DirectOffer(
            transferId = transferId,
            senderDeviceId = transport.localDeviceId,
            senderDeviceName = transport.localDeviceName,
            kind = LanDirectKind.FILE,
            noteTitle = null,
            files = prepared.map { it.meta },
            totalBytes = prepared.sumOf { it.meta.sizeBytes },
        )
        executeOutgoing(transferId, peer, offer, notePayload = null, files = prepared)
    }

    // Its size is read once now, and it is opened again when it is sent. null when it cannot be read
    private suspend fun outgoingFileOf(displayName: String, storedName: String?, open: suspend () -> RandomAccessByteSource?): OutgoingFile? {
        val shared = try {
            lanSharedFileOf(displayName, open)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        } ?: return null
        val meta = LanDirectFileMeta(
            fileId = Uuid.random().toString(),
            displayName = sanitizeLanDirectFileName(displayName),
            storedName = storedName,
            sizeBytes = shared.sizeBytes,
        )
        return OutgoingFile(meta, open)
    }

    private suspend fun runOutgoingNote(
        transferId: String,
        peer: LanPeer,
        noteId: Long,
    ) {
        val rawNote = database.noteDao().getNoteById(noteId).first()
        if (rawNote == null || rawNote.deletedAt != null) {
            eventsMutable.tryEmit(LanDirectTransferEvent.SendFailed(transferId, peer.deviceName, "note_missing"))
            return
        }
        val container = containerOf(rawNote)
        if (container?.isKeychain == true) {
            eventsMutable.tryEmit(LanDirectTransferEvent.SendFailed(transferId, peer.deviceName, "keychain_blocked"))
            return
        }
        if (container?.isEncrypted == true && vault?.isOpen(container.uuid) != true) {
            eventsMutable.tryEmit(LanDirectTransferEvent.SendFailed(transferId, peer.deviceName, "vault_locked"))
            return
        }
        val decryptedNote = noteRepository.withTheirTexts(listOf(rawNote)).firstOrNull() ?: rawNote
        val liveEditor = noteRepository.noteEditorSession.editorStateFlow.value
        val content = if (liveEditor.noteId == noteId) liveEditor.textFieldValue.text else decryptedNote.content
        val attachmentNames = attachmentNamesOf(content)
        if (attachmentNames.size > LAN_MAX_DIRECT_FILE_COUNT) {
            eventsMutable.tryEmit(LanDirectTransferEvent.SendFailed(transferId, peer.deviceName, "too_large"))
            return
        }
        val containerUuid = container?.uuid?.takeIf { container.isEncrypted }
        val prepared = attachmentNames.mapNotNull { storedName ->
            outgoingFileOf(storedName, storedName) { sources?.openIn(containerUuid, storedName) }
        }
        if (!prepared.map { it.meta }.fitInANote()) {
            eventsMutable.tryEmit(LanDirectTransferEvent.SendFailed(transferId, peer.deviceName, "too_large"))
            return
        }
        val notePayload = LanMessage.DirectNotePayload(
            transferId = transferId,
            title = decryptedNote.title,
            content = content,
        )
        val offer = LanMessage.DirectOffer(
            transferId = transferId,
            senderDeviceId = transport.localDeviceId,
            senderDeviceName = transport.localDeviceName,
            kind = LanDirectKind.NOTE,
            noteTitle = decryptedNote.title,
            files = prepared.map { it.meta },
            totalBytes = prepared.sumOf { it.meta.sizeBytes },
        )
        executeOutgoing(transferId, peer, offer, notePayload = notePayload, files = prepared)
    }

    private suspend fun containerOf(note: NoteEntity): ContainerEntity? =
        note.containerId?.let { database.containerDao().getContainerById(it).first() }
            ?: note.folderId?.let { database.folderDao().getFolderById(it).first()?.containerId }
                ?.let { database.containerDao().getContainerById(it).first() }

    private suspend fun executeOutgoing(
        transferId: String,
        peer: LanPeer,
        offer: LanMessage.DirectOffer,
        notePayload: LanMessage.DirectNotePayload?,
        files: List<OutgoingFile>,
    ) {
        val label = offerLabel(offer)
        val conn = transport.connect(peer.host, peer.port)
        if (conn == null) {
            eventsMutable.tryEmit(LanDirectTransferEvent.SendFailed(transferId, peer.deviceName, "unreachable"))
            return
        }
        // The other device says nothing from its answer to the end, however long the files are
        conn.allowSilence(0)
        val myJob = currentCoroutineContext()[Job]
        if (myJob != null) {
            sessionsMutex.withLock {
                outgoingConnections[transferId] = OutgoingHandle(conn, myJob)
            }
        }
        val responseDeferred = CompletableDeferred<LanMessage.DirectResponse?>()
        val completeDeferred = CompletableDeferred<LanMessage.DirectComplete?>()
        val readerJob = scope.launch(Dispatchers.Default) {
            try {
                conn.incoming.collect { frame ->
                    when (val msg = decodeLanMessage(frame)) {
                        is LanMessage.DirectResponse -> if (msg.transferId == transferId) responseDeferred.complete(msg)
                        is LanMessage.DirectComplete -> if (msg.transferId == transferId) completeDeferred.complete(msg)
                        is LanMessage.DirectCancel -> {
                            responseDeferred.complete(LanMessage.DirectResponse(transferId, accepted = false, reason = msg.reason ?: "cancelled"))
                            completeDeferred.complete(LanMessage.DirectComplete(transferId, ok = false, error = msg.reason ?: "cancelled"))
                        }
                        else -> Unit
                    }
                }
            } finally {
                if (!responseDeferred.isCompleted) responseDeferred.complete(null)
                if (!completeDeferred.isCompleted) completeDeferred.complete(null)
            }
        }
        try {
            upsertProgress(
                LanDirectProgress(
                    transferId = transferId,
                    peerName = peer.deviceName,
                    label = label,
                    isOutgoing = true,
                    bytesTransferred = 0L,
                    totalBytes = offer.totalBytes,
                    waitingAcceptance = true,
                )
            )
            conn.send(encodeLanMessage(offer))

            val response = withTimeoutOrNull(OFFER_DECISION_TIMEOUT_MS + 5_000L) {
                responseDeferred.await()
            }
            if (response == null) {
                eventsMutable.tryEmit(LanDirectTransferEvent.SendFailed(transferId, peer.deviceName, "timeout"))
                return
            }
            if (!response.accepted) {
                eventsMutable.tryEmit(LanDirectTransferEvent.SendDeclined(transferId, peer.deviceName, response.reason))
                return
            }

            if (notePayload != null) {
                conn.send(encodeLanMessage(notePayload))
            }

            var sentBytes = 0L
            for (file in files) {
                sendFile(conn, transferId, file, isRefused = { completeDeferred.isCompleted }) { count ->
                    sentBytes += count
                    upsertProgress(
                        LanDirectProgress(
                            transferId = transferId,
                            peerName = peer.deviceName,
                            label = label,
                            isOutgoing = true,
                            bytesTransferred = sentBytes,
                            totalBytes = offer.totalBytes,
                            waitingAcceptance = false,
                        )
                    )
                }
            }

            val complete = withTimeoutOrNull(COMPLETE_ACK_TIMEOUT_MS) {
                completeDeferred.await()
            }
            if (complete?.ok == true) {
                eventsMutable.tryEmit(LanDirectTransferEvent.Sent(transferId, peer.deviceName, label, files.size))
            } else {
                eventsMutable.tryEmit(LanDirectTransferEvent.SendFailed(transferId, peer.deviceName, complete?.error ?: "no_ack"))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            // The other device says why before it closes the connection
            val said = withTimeoutOrNull(CANCEL_NOTICE_TIMEOUT_MS) { completeDeferred.await() }?.error
            eventsMutable.tryEmit(LanDirectTransferEvent.SendFailed(transferId, peer.deviceName, said ?: e.message ?: "error"))
        } finally {
            readerJob.cancel()
            conn.close()
            sessionsMutex.withLock { outgoingConnections.remove(transferId) }
            removeProgress(transferId)
        }
    }

    // One chunk in memory at a time. isRefused: the other device has already said how it ends
    private suspend fun sendFile(
        conn: LanConnection,
        transferId: String,
        file: OutgoingFile,
        isRefused: () -> Boolean,
        onSent: (Int) -> Unit,
    ) {
        val size = file.meta.sizeBytes
        val totalChunks = ((size + MAX_CHUNK_RAW_BYTES - 1) / MAX_CHUNK_RAW_BYTES).toInt().coerceAtLeast(1)
        val source = withContext(IoDispatcher) { file.open() } ?: error("read_failed")
        source.use {
            for (chunkIndex in 0 until totalChunks) {
                if (isRefused()) return
                val start = chunkIndex.toLong() * MAX_CHUNK_RAW_BYTES
                val piece = ByteArray(minOf(MAX_CHUNK_RAW_BYTES.toLong(), size - start).toInt())
                withContext(IoDispatcher) {
                    var filled = 0
                    while (filled < piece.size) {
                        val count = source.readAt(start + filled, piece, filled, piece.size - filled)
                        if (count <= 0) error("read_failed")
                        filled += count
                    }
                }
                conn.send(
                    encodeLanMessage(
                        LanMessage.DirectFileChunk(
                            transferId = transferId,
                            fileId = file.meta.fileId,
                            chunkIndex = chunkIndex,
                            totalChunks = totalChunks,
                            dataBase64 = Base64.encode(piece),
                        )
                    )
                )
                onSent(piece.size)
            }
        }
    }

    private suspend fun sendRejection(conn: LanConnection, transferId: String, reason: String) {
        runCatching {
            conn.send(encodeLanMessage(LanMessage.DirectResponse(transferId, accepted = false, reason = reason)))
        }
        delay(40L)
    }

    private suspend fun rejectAndClose(session: IncomingSession, reason: String) {
        val id = session.offer.transferId
        session.lock.withLock { session.giveUp() }
        sessionsMutex.withLock { incomingSessions.remove(id) }
        removePendingOffer(id)
        removeProgress(id)
        sendRejection(session.conn, id, reason)
        session.conn.close()
    }

    private suspend fun sendCompleteAndClose(session: IncomingSession, ok: Boolean, error: String? = null) {
        runCatching {
            session.conn.send(encodeLanMessage(LanMessage.DirectComplete(session.offer.transferId, ok = ok, error = error)))
        }
        delay(40L)
        session.conn.close()
    }

    private suspend fun cleanupIncoming(transferId: String, session: IncomingSession) {
        session.decisionTimeoutJob?.cancel()
        sessionsMutex.withLock { incomingSessions.remove(transferId) }
        removePendingOffer(transferId)
        removeProgress(transferId)
    }

    private fun removePendingOffer(transferId: String) {
        pendingOffersState.update { list -> list.filterNot { it.transferId == transferId } }
    }

    private fun upsertProgress(progress: LanDirectProgress) {
        activeTransfersState.update { list ->
            val filtered = list.filterNot { it.transferId == progress.transferId }
            filtered + progress
        }
    }

    private fun removeProgress(transferId: String) {
        activeTransfersState.update { list -> list.filterNot { it.transferId == transferId } }
    }

    private fun offerLabel(offer: LanMessage.DirectOffer): String = when {
        offer.kind == LanDirectKind.NOTE -> offer.noteTitle?.takeIf { it.isNotBlank() } ?: "Note"
        offer.files.size == 1 -> offer.files[0].displayName
        else -> "${offer.files[0].displayName} (+${offer.files.size - 1})"
    }

    private fun buildEmbedLine(displayName: String, storedName: String): String {
        val alt = displayName
            .substringBeforeLast('.')
            .ifBlank { displayName }
            .replace("[", "(")
            .replace("]", ")")
        return "![$alt]($storedName)"
    }
}
