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
import com.melanoxy.noteelus.core.platform.FileSaver
import com.melanoxy.noteelus.core.platform.FileStorageManager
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
private const val COMPLETE_ACK_TIMEOUT_MS = 30_000L
private const val MAX_CHUNK_RAW_BYTES = LAN_ATTACHMENT_CHUNK_BYTES
private const val MAX_CONCURRENT_INCOMING_OFFERS = 8

data class LanDirectOutgoingFile(
    val displayName: String,
    val storedName: String? = null,
    val sizeBytes: Long,
    val readBytes: suspend () -> ByteArray?,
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
    data class WaitingForPeer(val transferId: String, val peerName: String, val label: String) : LanDirectTransferEvent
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
    private val storage: FileStorageManager? = null,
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

    private class IncomingSession(
        val offer: LanMessage.DirectOffer,
        val conn: LanConnection,
        val metaByFileId: Map<String, LanDirectFileMeta>,
        var decisionTimeoutJob: Job? = null,
    ) {
        val lock = Mutex()
        var accepted: Boolean = false
        var target: LanDirectAcceptTarget = LanDirectAcceptTarget.Disk
        var finished: Boolean = false
        var noteTitle: String = offer.noteTitle.orEmpty()
        var noteContent: String = ""
        var notePayloadReceived: Boolean = offer.kind != LanDirectKind.NOTE
        val chunksByFileId = linkedMapOf<String, MutableMap<Int, ByteArray>>()
        val totalChunksByFileId = linkedMapOf<String, Int>()
        val receivedBytesByFileId = linkedMapOf<String, Long>()
        val completedFileIds = linkedSetOf<String>()
        var totalReceivedBytes: Long = 0L
    }

    private data class FinalizePayload(
        val target: LanDirectAcceptTarget,
        val noteTitle: String,
        val noteContent: String,
        val files: List<Pair<LanDirectFileMeta, ByteArray>>,
    )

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
                runCatching { outgoing.conn.send(encodeLanMessage(LanMessage.DirectCancel(transferId, "cancelled"))) }
                outgoing.conn.close()
                outgoing.job.cancel()
                removeProgress(transferId)
                return@launch
            }
            val incoming = sessionsMutex.withLock { incomingSessions.remove(transferId) }
            if (incoming != null) {
                incoming.decisionTimeoutJob?.cancel()
                incoming.lock.withLock {
                    incoming.finished = true
                    incoming.chunksByFileId.clear()
                }
                removePendingOffer(transferId)
                runCatching { incoming.conn.send(encodeLanMessage(LanMessage.DirectCancel(transferId, "cancelled"))) }
                incoming.conn.close()
                removeProgress(transferId)
            }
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
                session.target = if (session.offer.kind == LanDirectKind.NOTE) LanDirectAcceptTarget.ImportNote else target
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

    private suspend fun sendAcceptedResponse(session: IncomingSession) {
        val transferId = session.offer.transferId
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
            session.lock.withLock {
                session.finished = true
                session.chunksByFileId.clear()
            }
            cleanupIncoming(transferId, session)
            session.conn.close()
            eventsMutable.tryEmit(LanDirectTransferEvent.ReceiveFailed(transferId, session.offer.senderDeviceName, "disconnected"))
        }
    }

    fun declineOffer(transferId: String, reason: String = "declined") {
        scope.launch(Dispatchers.Default) {
            val session = sessionsMutex.withLock { incomingSessions.remove(transferId) } ?: return@launch
            session.decisionTimeoutJob?.cancel()
            session.lock.withLock {
                session.finished = true
                session.chunksByFileId.clear()
            }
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
            offer.totalBytes > LAN_MAX_DIRECT_TOTAL_BYTES ||
            offer.files.any { it.sizeBytes < 0L || it.sizeBytes > LAN_MAX_ATTACHMENT_BYTES }
        ) {
            sendRejection(conn, offer.transferId, "too_large")
            return null
        }
        val declaredSum = offer.files.sumOf { it.sizeBytes }
        if (declaredSum > LAN_MAX_DIRECT_TOTAL_BYTES) {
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
            totalBytes = maxOf(offer.totalBytes, declaredSum),
            files = offer.files.map { meta ->
                meta.copy(displayName = sanitizeLanDirectFileName(meta.displayName))
            },
        )
        val metaById = sanitizedOffer.files.associateBy { it.fileId }
        if (metaById.size != sanitizedOffer.files.size) {
            sendRejection(conn, sanitizedOffer.transferId, "invalid")
            return null
        }

        val askConfirm = userPreferencesRepository.lanReceiveAskConfirmationFlow.value
        val session = IncomingSession(
            offer = sanitizedOffer,
            conn = conn,
            metaByFileId = metaById,
        )
        if (!askConfirm) {
            session.accepted = true
            session.target = if (sanitizedOffer.kind == LanDirectKind.NOTE) {
                LanDirectAcceptTarget.ImportNote
            } else {
                when (userPreferencesRepository.lanReceiveDestinationFlow.value) {
                    LanReceiveDestination.DISK, LanReceiveDestination.ASK -> LanDirectAcceptTarget.Disk
                    LanReceiveDestination.CURRENT_NOTE -> LanDirectAcceptTarget.CurrentNote
                    LanReceiveDestination.NEW_NOTE -> LanDirectAcceptTarget.NewNote
                }
            }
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
                val meta = inc.metaByFileId[message.fileId] ?: return false
                val maxChunksForFile = ((meta.sizeBytes / MAX_CHUNK_RAW_BYTES) + 2).toInt().coerceAtLeast(1)
                if (message.totalChunks <= 0 ||
                    message.totalChunks > maxChunksForFile ||
                    message.chunkIndex !in 0 until message.totalChunks
                ) {
                    return false
                }
                val chunkBytes = runCatching { Base64.decode(message.dataBase64) }.getOrNull() ?: return false
                if (chunkBytes.size > MAX_CHUNK_RAW_BYTES) return false

                var rejected = false
                var overflow = false
                var ready = false
                var bytesNow = 0L
                inc.lock.withLock {
                    if (!inc.accepted || inc.finished) {
                        rejected = true
                        return@withLock
                    }
                    val existingTotal = inc.totalChunksByFileId[message.fileId]
                    if (existingTotal != null && existingTotal != message.totalChunks) {
                        overflow = true
                        return@withLock
                    }
                    inc.totalChunksByFileId[message.fileId] = message.totalChunks
                    val map = inc.chunksByFileId.getOrPut(message.fileId) { linkedMapOf() }
                    if (message.chunkIndex !in map) {
                        val fileBytes = (inc.receivedBytesByFileId[message.fileId] ?: 0L) + chunkBytes.size.toLong()
                        val totalBytes = inc.totalReceivedBytes + chunkBytes.size.toLong()
                        if (fileBytes > meta.sizeBytes || totalBytes > LAN_MAX_DIRECT_TOTAL_BYTES) {
                            overflow = true
                            return@withLock
                        }
                        map[message.chunkIndex] = chunkBytes
                        inc.receivedBytesByFileId[message.fileId] = fileBytes
                        inc.totalReceivedBytes = totalBytes
                    }
                    bytesNow = inc.totalReceivedBytes
                    if (map.size == message.totalChunks) {
                        inc.completedFileIds += message.fileId
                    }
                    ready = isAllReceivedLocked(inc)
                }
                if (rejected) return false
                if (overflow) {
                    inc.lock.withLock {
                        inc.finished = true
                        inc.chunksByFileId.clear()
                    }
                    sendCompleteAndClose(inc, ok = false, error = "size_mismatch")
                    eventsMutable.tryEmit(LanDirectTransferEvent.ReceiveFailed(inc.offer.transferId, inc.offer.senderDeviceName, "size_mismatch"))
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
                inc.lock.withLock {
                    inc.finished = true
                    inc.chunksByFileId.clear()
                }
                cleanupIncoming(inc.offer.transferId, inc)
                false
            }

            else -> true
        }
    }

    override suspend fun onClosed(session: Any) {
        val inc = session as? IncomingSession ?: return
        inc.decisionTimeoutJob?.cancel()
        val interrupted = inc.lock.withLock {
            val wasActive = inc.accepted && !inc.finished
            inc.finished = true
            inc.chunksByFileId.clear()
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

    private fun isAllReceivedLocked(inc: IncomingSession): Boolean {
        if (!inc.notePayloadReceived) return false
        return inc.metaByFileId.keys.all { it in inc.completedFileIds }
    }

    private suspend fun finalizeIncoming(inc: IncomingSession) {
        val payload = inc.lock.withLock {
            if (inc.finished) return
            inc.finished = true
            val files = inc.offer.files.map { meta ->
                val chunkMap = inc.chunksByFileId[meta.fileId].orEmpty()
                val totalChunks = inc.totalChunksByFileId[meta.fileId] ?: 0
                meta to assembleChunks(chunkMap, totalChunks)
            }
            inc.chunksByFileId.clear()
            FinalizePayload(inc.target, inc.noteTitle, inc.noteContent, files)
        }

        val transferId = inc.offer.transferId
        val senderName = inc.offer.senderDeviceName
        val savedEvent: LanDirectTransferEvent = try {
            if (appLock?.state?.value?.isLocked == true) {
                LanDirectTransferEvent.ReceiveFailed(transferId, senderName, "locked")
            } else {
                when (payload.target) {
                    LanDirectAcceptTarget.Disk -> saveIncomingToDisk(transferId, senderName, payload.files)
                    LanDirectAcceptTarget.CurrentNote -> saveIncomingToCurrentOrNewNote(transferId, senderName, payload.files)
                    LanDirectAcceptTarget.NewNote -> saveIncomingToNewNote(transferId, senderName, payload.files)
                    LanDirectAcceptTarget.ImportNote -> saveIncomingNote(transferId, senderName, payload.noteTitle, payload.noteContent, payload.files)
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            LanDirectTransferEvent.ReceiveFailed(transferId, senderName, e.message ?: "save_failed")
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
        files: List<Pair<LanDirectFileMeta, ByteArray>>,
    ): LanDirectTransferEvent {
        val customFolder = userPreferencesRepository.lanReceiveDiskFolderFlow.value
        val savedNames = mutableListOf<String>()
        var locationLabel = diskFolderLabel()
        for ((meta, bytes) in files) {
            val saved = diskWriter.saveFile(meta.displayName, bytes, customFolder)
            if (saved != null) {
                savedNames += saved.savedName
                locationLabel = saved.locationLabel
            } else if (fileSaver != null) {
                val ext = meta.displayName.substringAfterLast('.', "").ifBlank { "bin" }
                val base = meta.displayName.substringBeforeLast('.').ifBlank { meta.displayName }
                if (fileSaver.saveFile(bytes, base, ext)) {
                    savedNames += meta.displayName
                } else {
                    return LanDirectTransferEvent.ReceiveFailed(transferId, senderName, "disk_write_failed")
                }
            } else {
                return LanDirectTransferEvent.ReceiveFailed(transferId, senderName, "disk_write_failed")
            }
        }
        return LanDirectTransferEvent.ReceivedToDisk(transferId, senderName, savedNames, locationLabel)
    }

    private suspend fun storeIncomingEmbeds(
        batch: NoteFiles.Batch,
        files: List<Pair<LanDirectFileMeta, ByteArray>>,
    ): List<String> = files.map { (meta, bytes) ->
        val ext = meta.displayName.substringAfterLast('.', "").ifBlank { "bin" }
        val stored = batch.store(meta.displayName, ext, bytes)
        buildEmbedLine(meta.displayName, stored.storedName)
    }

    private suspend fun saveIncomingToCurrentOrNewNote(
        transferId: String,
        senderName: String,
        files: List<Pair<LanDirectFileMeta, ByteArray>>,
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
        files: List<Pair<LanDirectFileMeta, ByteArray>>,
    ): LanDirectTransferEvent {
        val nf = noteFiles ?: return LanDirectTransferEvent.ReceiveFailed(transferId, senderName, "storage_unavailable")
        val place = noteRepository.defaultNotePlaceInActiveSpace(createFolderIfEmpty = true)
            ?: return LanDirectTransferEvent.ReceiveFailed(transferId, senderName, "no_writable_space")
        val batch = nf.batch(noteId = null, draftPlace = place, openText = null, legend = "")
        val content = storeIncomingEmbeds(batch, files).joinToString("\n\n")
        val title = if (files.size == 1) {
            files[0].first.displayName.substringBeforeLast('.').ifBlank { files[0].first.displayName }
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
        files: List<Pair<LanDirectFileMeta, ByteArray>>,
    ): LanDirectTransferEvent {
        val place = noteRepository.defaultNotePlaceInActiveSpace(createFolderIfEmpty = true)
            ?: return LanDirectTransferEvent.ReceiveFailed(transferId, senderName, "no_writable_space")
        var updatedContent = noteContent
        if (files.isNotEmpty()) {
            val nf = noteFiles ?: return LanDirectTransferEvent.ReceiveFailed(transferId, senderName, "storage_unavailable")
            val batch = nf.batch(noteId = null, draftPlace = place, openText = null, legend = "")
            val renameMap = linkedMapOf<String, String>()
            for ((meta, bytes) in files) {
                val ext = meta.displayName.substringAfterLast('.', "").ifBlank { "bin" }
                val stored = batch.store(meta.displayName, ext, bytes)
                val origStored = meta.storedName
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
        val prepared = mutableListOf<Pair<LanDirectFileMeta, ByteArray>>()
        var totalBytes = 0L
        for (file in files) {
            if (file.sizeBytes > LAN_MAX_ATTACHMENT_BYTES) {
                eventsMutable.tryEmit(LanDirectTransferEvent.SendFailed(transferId, peer.deviceName, "too_large"))
                return
            }
            val bytes = withContext(IoDispatcher) { file.readBytes() }
            if (bytes == null) {
                eventsMutable.tryEmit(LanDirectTransferEvent.SendFailed(transferId, peer.deviceName, "read_failed"))
                return
            }
            if (bytes.size > LAN_MAX_ATTACHMENT_BYTES) {
                eventsMutable.tryEmit(LanDirectTransferEvent.SendFailed(transferId, peer.deviceName, "too_large"))
                return
            }
            totalBytes += bytes.size.toLong()
            if (totalBytes > LAN_MAX_DIRECT_TOTAL_BYTES) {
                eventsMutable.tryEmit(LanDirectTransferEvent.SendFailed(transferId, peer.deviceName, "too_large"))
                return
            }
            val meta = LanDirectFileMeta(
                fileId = Uuid.random().toString(),
                displayName = sanitizeLanDirectFileName(file.displayName),
                storedName = file.storedName,
                sizeBytes = bytes.size.toLong(),
            )
            prepared += meta to bytes
        }
        val offer = LanMessage.DirectOffer(
            transferId = transferId,
            senderDeviceId = transport.localDeviceId,
            senderDeviceName = transport.localDeviceName,
            kind = LanDirectKind.FILE,
            noteTitle = null,
            files = prepared.map { it.first },
            totalBytes = totalBytes,
        )
        executeOutgoing(transferId, peer, offer, notePayload = null, files = prepared)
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
        val prepared = mutableListOf<Pair<LanDirectFileMeta, ByteArray>>()
        var totalBytes = 0L
        if (attachmentNames.size > LAN_MAX_DIRECT_FILE_COUNT) {
            eventsMutable.tryEmit(LanDirectTransferEvent.SendFailed(transferId, peer.deviceName, "too_large"))
            return
        }
        for (storedName in attachmentNames) {
            val bytes = withContext(IoDispatcher) { readAttachmentBytesForNote(container?.uuid, container?.isEncrypted == true, storedName) }
            if (bytes == null) continue
            if (bytes.size > LAN_MAX_ATTACHMENT_BYTES) {
                eventsMutable.tryEmit(LanDirectTransferEvent.SendFailed(transferId, peer.deviceName, "too_large"))
                return
            }
            totalBytes += bytes.size.toLong()
            if (totalBytes > LAN_MAX_DIRECT_TOTAL_BYTES) {
                eventsMutable.tryEmit(LanDirectTransferEvent.SendFailed(transferId, peer.deviceName, "too_large"))
                return
            }
            val meta = LanDirectFileMeta(
                fileId = Uuid.random().toString(),
                displayName = sanitizeLanDirectFileName(storedName),
                storedName = storedName,
                sizeBytes = bytes.size.toLong(),
            )
            prepared += meta to bytes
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
            files = prepared.map { it.first },
            totalBytes = totalBytes,
        )
        executeOutgoing(transferId, peer, offer, notePayload = notePayload, files = prepared)
    }

    private suspend fun containerOf(note: NoteEntity): ContainerEntity? =
        note.containerId?.let { database.containerDao().getContainerById(it).first() }
            ?: note.folderId?.let { database.folderDao().getFolderById(it).first()?.containerId }
                ?.let { database.containerDao().getContainerById(it).first() }

    private suspend fun readAttachmentBytesForNote(
        containerUuid: String?,
        isEncrypted: Boolean,
        storedName: String,
    ): ByteArray? {
        if (isEncrypted && containerUuid != null && vault != null) {
            val sealedFile = vault.sealedFiles?.sealedFile(containerUuid, storedName) ?: return null
            return vault.openSealedBytesFromPath(containerUuid, sealedFile, storedName)
        }
        val mgr = storage ?: return null
        val path = "${mgr.getStoragePath()}/$storedName"
        return if (mgr.fileExists(path)) mgr.readFile(path) else null
    }

    private suspend fun executeOutgoing(
        transferId: String,
        peer: LanPeer,
        offer: LanMessage.DirectOffer,
        notePayload: LanMessage.DirectNotePayload?,
        files: List<Pair<LanDirectFileMeta, ByteArray>>,
    ) {
        val label = offerLabel(offer)
        val conn = transport.connect(peer.host, peer.port)
        if (conn == null) {
            eventsMutable.tryEmit(LanDirectTransferEvent.SendFailed(transferId, peer.deviceName, "unreachable"))
            return
        }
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
            eventsMutable.tryEmit(LanDirectTransferEvent.WaitingForPeer(transferId, peer.deviceName, label))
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
            for ((meta, bytes) in files) {
                val totalChunks = if (bytes.isEmpty()) 1 else (bytes.size + MAX_CHUNK_RAW_BYTES - 1) / MAX_CHUNK_RAW_BYTES
                for (chunkIdx in 0 until totalChunks) {
                    val start = chunkIdx * MAX_CHUNK_RAW_BYTES
                    val end = minOf(start + MAX_CHUNK_RAW_BYTES, bytes.size)
                    val slice = if (bytes.isEmpty()) ByteArray(0) else bytes.copyOfRange(start, end)
                    val chunk = LanMessage.DirectFileChunk(
                        transferId = transferId,
                        fileId = meta.fileId,
                        chunkIndex = chunkIdx,
                        totalChunks = totalChunks,
                        dataBase64 = Base64.encode(slice),
                    )
                    conn.send(encodeLanMessage(chunk))
                    sentBytes += slice.size.toLong()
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
            eventsMutable.tryEmit(LanDirectTransferEvent.SendFailed(transferId, peer.deviceName, e.message ?: "error"))
        } finally {
            readerJob.cancel()
            conn.close()
            sessionsMutex.withLock { outgoingConnections.remove(transferId) }
            removeProgress(transferId)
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
        session.lock.withLock {
            session.finished = true
            session.chunksByFileId.clear()
        }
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

    private fun assembleChunks(chunks: Map<Int, ByteArray>, totalChunks: Int): ByteArray {
        if (totalChunks <= 0) return ByteArray(0)
        var size = 0
        for (i in 0 until totalChunks) {
            size += chunks[i]?.size ?: 0
        }
        val out = ByteArray(size)
        var pos = 0
        for (i in 0 until totalChunks) {
            val part = chunks[i] ?: continue
            part.copyInto(out, destinationOffset = pos)
            pos += part.size
        }
        return out
    }
}
