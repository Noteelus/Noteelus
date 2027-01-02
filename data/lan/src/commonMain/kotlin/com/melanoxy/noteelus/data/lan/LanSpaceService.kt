package com.melanoxy.noteelus.data.lan

import com.melanoxy.noteelus.core.common.diffEditSpan
import com.melanoxy.noteelus.core.common.mapOffsetAcrossDiff
import com.melanoxy.noteelus.core.common.mapOffsetThroughSpan
import com.melanoxy.noteelus.data.drive.AttachmentTransfer
import com.melanoxy.noteelus.core.common.STORED_NAME
import com.melanoxy.noteelus.core.notee.attachmentNamesOf
import com.melanoxy.noteelus.core.crypto.md5Hex
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.note.holdsItsText
import com.melanoxy.noteelus.core.database.entities.space.LAN_SPACE_ACCOUNT_SENTINEL
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.database.entities.space.isLanSpace
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.SpacesTree
import com.melanoxy.noteelus.data.notes.lock.InMemoryLockStore
import com.melanoxy.noteelus.data.notes.repository.noteRepository.LiveRemoteMergeResult
import com.melanoxy.noteelus.data.notes.repository.noteRepository.LocalCursorLocation
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.core.platform.NoteSnapshotReason
import com.melanoxy.noteelus.core.platform.NoteVersionHistoryStore
import com.melanoxy.noteelus.core.platform.NoteeKeyStore
import com.melanoxy.noteelus.core.notee.format.hasPendingImports
import com.melanoxy.noteelus.core.notee.format.stripPendingImportEmbeds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import com.melanoxy.noteelus.core.common.IoDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import kotlin.io.encoding.Base64
import kotlin.time.Clock
import kotlin.time.Instant

private const val EDITOR_PATCH_THROTTLE_MS = 30L
private const val CURSOR_UPDATE_THROTTLE_MS = 35L
private const val REMOTE_DB_PERSIST_DEBOUNCE_MS = 180L
private const val STRUCTURE_SYNC_DEBOUNCE_MS = 200L
private const val FALLBACK_DIAL_AFTER_MS = 4_000L
private const val ATTACHMENT_REQUEST_TIMEOUT_MS = 20_000L
private const val SNAPSHOT_REQUEST_COOLDOWN_MS = 1_000L
private const val MAX_SEEN_TEXTS_PER_NOTE = 1_024
private const val META_RESYNC_COOLDOWN_MS = 3_000L
private const val MAX_META_RESYNC_ATTEMPTS = 2
private const val AUTH_HANDSHAKE_TIMEOUT_MS = 10_000L
// Well under the 30 s read timeout of the sockets, so that an idle room keeps its connection
private const val KEEP_ALIVE_INTERVAL_MS = 10_000L
private const val AUTH_REJECT_DELAY_MS = 250L
private const val MAX_PENDING_LAN_INVITES = 20
private const val MAX_CONCURRENT_SEMANTIC_QUERIES = 2

/**
 * Receives incoming one-shot direct LAN file/note transfers routed from [LanSpaceService].
 */
interface LanDirectIncomingHandler {
    suspend fun onOffer(offer: LanMessage.DirectOffer, conn: LanConnection): Any?
    suspend fun onFrame(session: Any, message: LanMessage): Boolean
    suspend fun onClosed(session: Any)
}

/**
 * Synchronous real-time LAN Working Space engine.
 *
 * Strictly isolated from Google Drive sync via `LAN_SPACE_ACCOUNT_SENTINEL`: items inside a
 * LAN Space are synced directly over local sockets with discovered peers and never uploaded to Drive.
 */
class LanSpaceService(
    private val transport: LanTransport,
    private val database: NoteeDatabase,
    private val noteRepository: NoteRepository,
    private val scope: CoroutineScope,
    private val storage: FileStorageManager? = null,
    private val clock: Clock = Clock.System,
    private val defaultFolderName: String = "Notes",
    private val noteFiles: NoteFiles? = null,
    private val versionHistory: NoteVersionHistoryStore? = null,
    private val roomKeyStore: NoteeKeyStore = InMemoryLockStore(),
    private val passwordIterations: Int = LAN_ROOM_PBKDF2_ITERATIONS,
    private val keepAliveIntervalMillis: Long = KEEP_ALIVE_INTERVAL_MS,
    private val attachmentTimeoutMillis: Long = ATTACHMENT_REQUEST_TIMEOUT_MS,
    private val comicStateRepository: com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicStateRepository? = null,
) {
    private val spaceDao = database.spaceDao()
    private val containerDao = database.containerDao()
    private val folderDao = database.folderDao()
    private val noteDao = database.noteDao()
    private val sealedDao = database.sealedDao()
    private val sharedDao = database.sharedDriveDao()
    private val driveDao = database.driveDao()

    val discoveredPeersFlow: StateFlow<List<LanPeer>> = transport.discoveredPeers

    var directIncomingHandler: LanDirectIncomingHandler? = null

    private val roomStatusByUuidState = MutableStateFlow<Map<String, LanRoomStatus>>(emptyMap())
    val roomStatusByUuidFlow: StateFlow<Map<String, LanRoomStatus>> = roomStatusByUuidState.asStateFlow()

    private val pendingInvitesState = MutableStateFlow<List<LanInvitePrompt>>(emptyList())
    val pendingInvitesFlow: StateFlow<List<LanInvitePrompt>> = pendingInvitesState.asStateFlow()

    private val protectedRoomUuidsState = MutableStateFlow<Set<String>>(emptySet())
    val protectedRoomUuidsFlow: StateFlow<Set<String>> = protectedRoomUuidsState.asStateFlow()

    private val roomAuthRequiredByUuidState = MutableStateFlow<Map<String, LanRoomAuthRequired>>(emptyMap())
    val roomAuthRequiredByUuidFlow: StateFlow<Map<String, LanRoomAuthRequired>> = roomAuthRequiredByUuidState.asStateFlow()

    fun isRoomProtected(roomUuid: String): Boolean = roomUuid in protectedRoomUuidsState.value

    private val remoteCursorsByKey = MutableStateFlow<Map<Pair<String, String>, LanRemoteCursor>>(emptyMap())
    private val remoteCursorsState = MutableStateFlow<List<LanRemoteCursor>>(emptyList())
    val remoteCursorsFlow: StateFlow<List<LanRemoteCursor>> = remoteCursorsState.asStateFlow()

    private val attachmentTransfersState = MutableStateFlow<Map<String, AttachmentTransfer>>(emptyMap())
    val attachmentTransfersFlow: StateFlow<Map<String, AttachmentTransfer>> = attachmentTransfersState.asStateFlow()

    private val incomingAttachmentCountState = MutableStateFlow(0)
    private val outgoingAttachmentCountState = MutableStateFlow(0)

    private val localMediaVersionState = MutableStateFlow(0L)
    val localMediaVersionFlow: StateFlow<Long> = localMediaVersionState.asStateFlow()
    private val semanticQuerySemaphore = Semaphore(MAX_CONCURRENT_SEMANTIC_QUERIES)

    private data class LanNoteMeta(
        val noteId: Long,
        val noteUuid: String,
        val roomUuid: String,
        val title: String,
    )

    private data class PendingRemotePersist(
        val noteId: Long,
        val noteUuid: String,
        val title: String,
        val content: String,
        val updatedAt: Long,
        val job: Job,
    )

    private data class PeerSession(
        val peerDeviceId: String,
        val peerDeviceName: String,
        val roomUuid: String,
        val connection: LanConnection,
        val isOutbound: Boolean,
        val cipher: LanSessionCipher? = null,
        val peerTcpPort: Int = 0,
    ) {
        @kotlin.concurrent.Volatile
        var keepAliveJob: Job? = null

        fun close() {
            keepAliveJob?.cancel()
            connection.close()
        }

        suspend fun sendFrame(plainFrame: ByteArray) {
            if (cipher != null) {
                cipher.sendEncrypted(connection, plainFrame)
            } else {
                connection.send(plainFrame)
            }
        }

        suspend fun sendMessage(msg: LanMessage) {
            sendFrame(encodeLanMessage(msg))
        }
    }

    private data class PendingIncomingAuth(
        val hello: LanMessage.Hello,
        val space: SpaceEntity,
        val credential: LanRoomCredential,
        val serverNonce: String,
        val timeoutJob: Job?,
    )

    private enum class OutboundAuthPhase {
        AWAITING_CHALLENGE,
        AWAITING_RESULT,
        AUTHENTICATED,
    }

    private sealed interface ProbeOutcome {
        // credential: null when the room asks for no password
        data class Accepted(
            val credential: LanRoomCredential?,
            val roomName: String?,
            val accentColor: String?,
            val roomMetaUpdatedAtMillis: Long,
        ) : ProbeOutcome

        data object WrongPassword : ProbeOutcome
        data object PeerUnreachable : ProbeOutcome
        data object Failed : ProbeOutcome
    }

    private data class ChunkAccumulator(
        val totalChunks: Int,
        val chunks: MutableMap<Int, ByteArray> = mutableMapOf(),
    )

    private data class ActiveAttachmentRequest(
        val roomUuid: String,
        val storedName: String,
        val assignedPeerId: String,
        val triedPeerIds: MutableSet<String> = mutableSetOf(),
        var timeoutJob: Job? = null,
    )

    private data class SyncedContainer(
        val name: String,
        val color: String,
        val position: Int,
        val deletedAt: Long?,
        val logicalTs: Long,
    )

    private data class SyncedFolder(
        val name: String,
        val containerUuid: String?,
        val position: Int,
        val deletedAt: Long?,
        val logicalTs: Long,
    )

    private data class SyncedNote(
        val title: String,
        val folderUuid: String?,
        val containerUuid: String?,
        val position: Int,
        val deletedAt: Long?,
        val logicalTs: Long,
    )

    private data class SyncedRoomSnapshot(
        val containers: Map<String, SyncedContainer> = emptyMap(),
        val folders: Map<String, SyncedFolder> = emptyMap(),
        val notes: Map<String, SyncedNote> = emptyMap(),
        val roomName: String = "",
        val accentColor: String? = null,
        val roomMetaLogicalTs: Long = 0L,
    )

    private val sessionsMutex = Mutex()
    private val sessionsByRoom = mutableMapOf<String, MutableMap<String, PeerSession>>()
    private val inFlightDials = mutableSetOf<Pair<String, String>>()
    private val roomMutexesMutex = Mutex()
    private val roomMutexes = mutableMapOf<String, Mutex>()
    private val pendingInitialJoinRoomUuids = mutableSetOf<String>()

    private val attachmentMutex = Mutex()
    private val attachmentSendSemaphore = Semaphore(3)
    private val incomingAttachments = mutableMapOf<Pair<String, String>, ChunkAccumulator>()
    private val activeAttachmentRequests = mutableMapOf<Pair<String, String>, ActiveAttachmentRequest>()
    private val attachmentTransfersByRoom = mutableMapOf<String, MutableMap<String, AttachmentTransfer>>()

    private val lastSyncedMd5ByNoteUuid = mutableMapOf<String, String>()
    private val lastSyncedContentByNoteUuid = mutableMapOf<String, String>()
    private val recentContentByNoteUuid = mutableMapOf<String, LinkedHashMap<String, String>>()
    // The md5 of the texts a note has had here, far more of them than recentContentByNoteUuid keeps whole
    private val seenMd5sByNoteUuid = mutableMapOf<String, LinkedHashSet<String>>()
    // The last text typed here and sent: a connection that was dying may never have delivered it
    private val lastSentEditMd5ByNoteUuid = mutableMapOf<String, String>()
    private val lastStructureHashByRoomUuid = mutableMapOf<String, String>()
    private val roomLogicalClock = mutableMapOf<String, Long>()
    private val lastSyncedStructureByRoom = mutableMapOf<String, SyncedRoomSnapshot>()
    private val roomDepartureTombstones = mutableMapOf<String, MutableMap<Pair<String, String>, Long>>()
    private data class MetaResyncState(
        val signature: String,
        val lastSentAt: Long,
        val attempts: Int,
    )

    private val lastSnapshotRequestAtByRoom = mutableMapOf<String, Long>()
    private val lastSnapshotReqAtByRoomAndPeer = mutableMapOf<Pair<String, String>, Long>()
    private val metaResyncStateByRoomAndPeer = mutableMapOf<Pair<String, String>, MetaResyncState>()
    private val lastLocalWinReplyKeyByRoomAndPeer = mutableMapOf<Pair<String, String>, Pair<String, String>>()
    private val peerFirstNeededAtByRoomAndDevice = mutableMapOf<Pair<String, String>, Long>()

    private val persistMutex = Mutex()
    private val pendingRemotePersists = mutableMapOf<String, PendingRemotePersist>()

    @kotlin.concurrent.Volatile
    var semanticQueryEmbedder: (suspend (String) -> Pair<String, ByteArray>?)? = null
    private val semanticRelayMutex = Mutex()
    private val pendingSemanticRelay = HashMap<String, CompletableDeferred<Pair<String, ByteArray>?>>()
    private var semanticRelaySeq = 0L

    /**
     * Asks any authenticated LAN peer (e.g., Desktop running EmbeddingGemma 2) to embed [query]
     * into a quantized 256D vector so mobile devices can run full semantic search over synced
     * Room vectors with zero on-device ML runtime.
     */
    suspend fun requestRemoteQueryEmbedding(
        query: String,
        timeoutMs: Long = 1_500L,
    ): Pair<String, ByteArray>? {
        val trimmed = query.trim()
        if (trimmed.length < 2) return null
        val sessions = sessionsMutex.withLock {
            sessionsByRoom.values.flatMap { it.values }.distinctBy { it.peerDeviceId }
        }
        if (sessions.isEmpty()) return null

        val deferred = CompletableDeferred<Pair<String, ByteArray>?>()
        val reqId = semanticRelayMutex.withLock {
            semanticRelaySeq++
            val id = "${transport.localDeviceId}-$semanticRelaySeq"
            pendingSemanticRelay[id] = deferred
            id
        }
        return try {
            val req = LanMessage.SemanticQueryRequest(requestId = reqId, query = trimmed)
            for (session in sessions) {
                runCatching { session.sendMessage(req) }
            }
            withTimeoutOrNull(timeoutMs) { deferred.await() }
        } finally {
            semanticRelayMutex.withLock { pendingSemanticRelay.remove(reqId) }
        }
    }

    @kotlin.concurrent.Volatile
    private var cachedOpenLanNoteMeta: LanNoteMeta? = null

    @kotlin.concurrent.Volatile
    private var cachedOpenNonLanNoteId: Long? = null

    @kotlin.concurrent.Volatile
    private var lastObservedEditorState: Triple<Long?, String, Long>? = null

    @kotlin.concurrent.Volatile
    private var lastBroadcastCursor: Triple<String, String?, Pair<Int, Int>>? = null

    @kotlin.concurrent.Volatile
    private var lastBroadcastCursorRoomUuid: String? = null

    @kotlin.concurrent.Volatile
    private var cachedAnnouncements: List<LanRoomAnnouncement> = emptyList()

    @kotlin.concurrent.Volatile
    private var started = false

    @kotlin.concurrent.Volatile
    private var localEditSignal: Channel<Long>? = null

    private val backgroundJobs = mutableListOf<Job>()

    private fun recordRecentContentLocked(noteUuid: String, content: String): String {
        val md5 = md5Hex(content)
        val map = recentContentByNoteUuid.getOrPut(noteUuid) { LinkedHashMap() }
        map.remove(md5)
        map[md5] = content
        while (map.size > 24) {
            val eldest = map.entries.first().key
            map.remove(eldest)
        }
        val seen = seenMd5sByNoteUuid.getOrPut(noteUuid) { LinkedHashSet() }
        seen.remove(md5)
        seen += md5
        while (seen.size > MAX_SEEN_TEXTS_PER_NOTE) seen.remove(seen.first())
        return md5
    }

    @OptIn(FlowPreview::class)
    fun start() {
        if (started || !transport.isSupported) return
        started = true

        backgroundJobs += scope.launch {
            refreshCachedAnnouncements()
            transport.start { cachedAnnouncements }
        }

        backgroundJobs += scope.launch {
            transport.incomingConnections.collect { conn ->
                launch { handleIncomingConnection(conn) }
            }
        }

        backgroundJobs += scope.launch {
            transport.discoveredPeers.collect { peers ->
                try {
                    reconcilePeerConnections(peers)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                }
            }
        }

        val editSignal = Channel<Long>(Channel.CONFLATED)
        localEditSignal = editSignal
        backgroundJobs += scope.launch {
            noteRepository.noteEditorSession.editorStateFlow
                .map { Triple(it.noteId, it.textFieldValue.text, it.remoteRevision) }
                .distinctUntilChanged()
                .collect { (noteId, text, remoteRev) ->
                    val prev = lastObservedEditorState
                    val isNoteSwitch = prev == null || prev.first != noteId
                    val isLocalTextEdit = prev != null && prev.first == noteId && prev.second != text && prev.third == remoteRev
                    if (isLocalTextEdit && noteId != null) {
                        val meta = resolveLanNoteMeta(noteId)
                        if (meta != null) {
                            persistMutex.withLock { pendingRemotePersists.remove(meta.noteUuid)?.job?.cancel() }
                            shiftRemoteCursorsForNote(meta.roomUuid, meta.noteUuid, prev.second, text)
                        }
                    }
                    lastObservedEditorState = Triple(noteId, text, remoteRev)
                    if (isNoteSwitch && noteId != null) {
                        val state = noteRepository.noteEditorSession.editorStateFlow.value
                        val meta = resolveLanNoteMeta(noteId)
                        if (meta != null) {
                            roomMutexFor(meta.roomUuid).withLock {
                                recordRecentContentLocked(meta.noteUuid, text)
                                // With nobody connected, the text may hold edits no peer has: not a base
                                if (state.noteId == noteId && text == state.savedText && roomSessions(meta.roomUuid).isNotEmpty()) {
                                    val md5 = md5Hex(text)
                                    if (meta.noteUuid !in lastSyncedMd5ByNoteUuid) lastSyncedMd5ByNoteUuid[meta.noteUuid] = md5
                                    if (meta.noteUuid !in lastSyncedContentByNoteUuid) lastSyncedContentByNoteUuid[meta.noteUuid] = text
                                }
                            }
                            if (state.noteId == noteId && text != state.savedText && !hasPendingImports(text)) {
                                editSignal.trySend(noteId)
                            }
                        }
                    } else if (isLocalTextEdit && noteId != null && !hasPendingImports(text)) {
                        editSignal.trySend(noteId)
                    }
                }
        }
        backgroundJobs += scope.launch {
            var lastSentAt = 0L
            for (item in editSignal) {
                var latest = item
                val elapsed = clock.now().toEpochMilliseconds() - lastSentAt
                if (elapsed < EDITOR_PATCH_THROTTLE_MS) {
                    delay(EDITOR_PATCH_THROTTLE_MS - elapsed)
                    while (true) {
                        latest = editSignal.tryReceive().getOrNull() ?: break
                    }
                }
                onLocalOpenNoteEdited(latest)
                lastSentAt = clock.now().toEpochMilliseconds()
            }
        }

        val cursorSignal = Channel<LocalCursorLocation?>(Channel.CONFLATED)
        backgroundJobs += scope.launch {
            noteRepository.noteEditorSession.localCursorFlow
                .collect { cursor ->
                    cursorSignal.trySend(cursor)
                }
        }
        backgroundJobs += scope.launch {
            var lastSentAt = 0L
            for (item in cursorSignal) {
                var latest = item
                val elapsed = clock.now().toEpochMilliseconds() - lastSentAt
                if (elapsed < CURSOR_UPDATE_THROTTLE_MS) {
                    delay(CURSOR_UPDATE_THROTTLE_MS - elapsed)
                    while (true) {
                        val next = cursorSignal.tryReceive().getOrNull() ?: break
                        latest = next
                    }
                }
                onLocalCursorChanged(latest)
                lastSentAt = clock.now().toEpochMilliseconds()
            }
        }

        backgroundJobs += scope.launch {
            noteRepository.getSpacesMetadataTreeFlow()
                .debounce(STRUCTURE_SYNC_DEBOUNCE_MS)
                .collect { tree ->
                    cachedOpenLanNoteMeta = null
                    cachedOpenNonLanNoteId = null
                    try {
                        onSpacesTreeChanged(tree)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                    }
                }
        }
    }

    fun stop() {
        stopBackgroundWork()
        scope.launch(NonCancellable) {
            cleanupOnStop()
        }
        transport.stop()
    }

    internal suspend fun stopAndAwait() {
        stopBackgroundWork()
        withContext(NonCancellable) {
            cleanupOnStop()
        }
        transport.stop()
    }

    private fun stopBackgroundWork() {
        started = false
        localEditSignal?.close()
        localEditSignal = null
        backgroundJobs.forEach { it.cancel() }
        backgroundJobs.clear()
        clearAllRemoteCursors()
        lastBroadcastCursor = null
        lastBroadcastCursorRoomUuid = null
        cachedOpenLanNoteMeta = null
        cachedOpenNonLanNoteId = null
    }

    suspend fun flushForExit() {
        flushAllPendingRemotePersists()

        if (started) {
            val openNoteId = noteRepository.noteEditorSession.editorStateFlow.value.noteId
            if (openNoteId != null) {
                try {
                    onLocalOpenNoteEdited(openNoteId)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                }
            }
            val activeRoomUuids = sessionsMutex.withLock {
                sessionsByRoom.filterValues { it.isNotEmpty() }.keys.toList()
            }
            for (roomUuid in activeRoomUuids) {
                val sessions = roomSessions(roomUuid)
                if (sessions.isEmpty()) continue
                val deltaToSend: LanMessage.SpaceStructureDelta? = roomMutexFor(roomUuid).withLock {
                    val space = spaceDao.spaceByUuid(roomUuid)?.takeIf { it.deletedAt == null && it.isLanSpace }
                        ?: return@withLock null
                    val delta = buildDeltaLocked(space)
                    val hash = structureFingerprint(delta)
                    if (lastStructureHashByRoomUuid[roomUuid] == hash) return@withLock null
                    lastStructureHashByRoomUuid[roomUuid] = hash
                    delta
                }
                if (deltaToSend != null) {
                    val bytes = encodeLanMessage(deltaToSend)
                    for (s in sessions) {
                        try {
                            s.sendFrame(bytes)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        }

        val lockedMutexes = roomMutexesMutex.withLock { roomMutexes.values.filter { it.isLocked } }
        for (mutex in lockedMutexes) {
            mutex.withLock {}
        }

        flushAllPendingRemotePersists()

        if (incomingAttachmentCountState.value > 0 || outgoingAttachmentCountState.value > 0) {
            combine(incomingAttachmentCountState, outgoingAttachmentCountState) { inc, out -> inc + out }
                .first { it == 0 }
        }
    }

    private suspend fun cleanupOnStop() {
        flushAllPendingRemotePersists()
        attachmentMutex.withLock {
            activeAttachmentRequests.values.forEach { it.timeoutJob?.cancel() }
            activeAttachmentRequests.clear()
            incomingAttachments.clear()
            attachmentTransfersByRoom.clear()
            publishAttachmentTransfersLocked()
        }
        sessionsMutex.withLock {
            sessionsByRoom.values.forEach { map ->
                map.values.forEach { it.close() }
            }
            sessionsByRoom.clear()
            inFlightDials.clear()
            roomStatusByUuidState.value = emptyMap()
        }
        roomAuthRequiredByUuidState.value = emptyMap()
        protectedRoomUuidsState.value = emptySet()
        pendingInitialJoinRoomUuids.clear()
        lastSyncedMd5ByNoteUuid.clear()
        lastSyncedContentByNoteUuid.clear()
        recentContentByNoteUuid.clear()
        seenMd5sByNoteUuid.clear()
        lastSentEditMd5ByNoteUuid.clear()
        lastStructureHashByRoomUuid.clear()
        roomLogicalClock.clear()
        lastSyncedStructureByRoom.clear()
        roomDepartureTombstones.clear()
        lastSnapshotRequestAtByRoom.clear()
        lastSnapshotReqAtByRoomAndPeer.clear()
        metaResyncStateByRoomAndPeer.clear()
        lastLocalWinReplyKeyByRoomAndPeer.clear()
        peerFirstNeededAtByRoomAndDevice.clear()
    }

    suspend fun isNoteInLanSpace(noteId: Long): Boolean = resolveLanNoteMeta(noteId) != null

    fun requestAttachmentForNote(noteId: Long, storedName: String, forceRetry: Boolean = false) {
        if (!STORED_NAME.matches(storedName)) return
        scope.launch {
            val meta = resolveLanNoteMeta(noteId) ?: return@launch
            requestMissingAttachments(
                roomUuid = meta.roomUuid,
                names = setOf(storedName),
                preferredSession = null,
                forceRetry = forceRetry,
            )
        }
    }

    suspend fun createLanSpace(
        name: String,
        accentColor: AccentColor? = null,
        invitePeer: LanPeer? = null,
        password: String? = null,
    ): Long = withContext(NonCancellable) {
        val spaceId = noteRepository.createSpace(
            name = name,
            accentColor = accentColor,
            driveAccountEmail = LAN_SPACE_ACCOUNT_SENTINEL,
        )
        val space = spaceDao.spaceById(spaceId)!!
        noteRepository.createFolder(FolderEntity(name = defaultFolderName, spaceId = spaceId))

        val trimmedPassword = password?.takeIf { it.isNotEmpty() }
        if (trimmedPassword != null) {
            val nowMs = clock.now().toEpochMilliseconds()
            val cred = withContext(Dispatchers.Default) {
                deriveLanRoomCredential(
                    roomUuid = space.uuid,
                    password = trimmedPassword,
                    iterations = passwordIterations,
                    updatedAtMillis = nowMs,
                )
            }
            saveLanRoomCredential(roomKeyStore, cred)
        }

        refreshCachedAnnouncements()
        transport.notifyRoomsChanged()

        if (invitePeer != null) {
            scope.launch {
                val conn = transport.connect(invitePeer.host, invitePeer.port) ?: return@launch
                try {
                    val invite = LanMessage.Invite(
                        roomUuid = space.uuid,
                        roomName = space.name,
                        accentColor = space.accentColor?.name,
                        hostDeviceId = transport.localDeviceId,
                        hostDeviceName = transport.localDeviceName,
                        hostTcpPort = transport.tcpPort,
                        requiresPassword = trimmedPassword != null,
                        roomMetaUpdatedAtMillis = space.updatedInstant.toEpochMilliseconds(),
                    )
                    conn.send(encodeLanMessage(invite))
                } finally {
                    delay(150L)
                    conn.close()
                }
            }
        }
        spaceId
    }

    suspend fun setLanSpacePassword(spaceId: Long, newPassword: String?): Boolean = withContext(NonCancellable) {
        val space = spaceDao.spaceById(spaceId)?.takeIf { it.deletedAt == null && it.isLanSpace }
            ?: return@withContext false
        val trimmed = newPassword?.takeIf { it.isNotEmpty() }
        if (trimmed == null) {
            val update = LanMessage.RoomSecurityUpdate(
                roomUuid = space.uuid,
                requiresPassword = false,
                updatedAtMillis = roomMutexFor(space.uuid).withLock { nextRoomTimestampLocked(space.uuid) },
                senderDeviceId = transport.localDeviceId,
            )
            val sessions = roomSessions(space.uuid)
            if (sessions.isNotEmpty()) {
                val bytes = encodeLanMessage(update)
                for (s in sessions) {
                    runCatching { s.sendFrame(bytes) }
                }
                delay(100L)
            }
            deleteLanRoomCredential(roomKeyStore, space.uuid)
            closeSessionsForRoom(space.uuid)
            roomAuthRequiredByUuidState.update { it - space.uuid }
            refreshCachedAnnouncements()
            transport.notifyRoomsChanged()
            reconcilePeerConnections(discoveredPeersFlow.value)
            true
        } else {
            val nowMs = clock.now().toEpochMilliseconds()
            val cred = withContext(Dispatchers.Default) {
                deriveLanRoomCredential(
                    roomUuid = space.uuid,
                    password = trimmed,
                    iterations = passwordIterations,
                    updatedAtMillis = nowMs,
                )
            }
            if (!saveLanRoomCredential(roomKeyStore, cred)) {
                return@withContext false
            }
            closeSessionsForRoom(space.uuid)
            roomAuthRequiredByUuidState.update { it - space.uuid }
            refreshCachedAnnouncements()
            transport.notifyRoomsChanged()
            true
        }
    }

    suspend fun joinLanRoom(room: LanRoomAnnouncement, peer: LanPeer): Long = withContext(NonCancellable) {
        val now = clock.now().toEpochMilliseconds()
        val accent = AccentColor.fromWire(room.accentColor)
        val existing = spaceDao.spaceByUuid(room.roomUuid)
        var sendLocalSnapshot = false
        val spaceId = if (existing != null) {
            if (!existing.isLanSpace) {
                return@withContext -1L
            }
            val wasDeleted = existing.deletedAt != null
            if (wasDeleted) {
                spaceDao.hardDeleteSpaceContents(existing.id)
                spaceDao.restoreSpaceRow(existing.id, now)
                spaceDao.rename(existing.id, room.roomName, room.roomMetaUpdatedAtMillis)
                spaceDao.setAccentColor(existing.id, accent, room.roomMetaUpdatedAtMillis)
                clearRoomSyncState(room.roomUuid)
                roomMutexFor(room.roomUuid).withLock {
                    pendingInitialJoinRoomUuids += room.roomUuid
                }
            } else {
                sendLocalSnapshot = true
            }
            existing.id
        } else {
            clearRoomSyncState(room.roomUuid)
            roomMutexFor(room.roomUuid).withLock {
                pendingInitialJoinRoomUuids += room.roomUuid
            }
            val createdId = noteRepository.createSpace(
                name = room.roomName,
                accentColor = accent,
                driveAccountEmail = LAN_SPACE_ACCOUNT_SENTINEL,
                uuid = room.roomUuid,
            )
            spaceDao.rename(createdId, room.roomName, room.roomMetaUpdatedAtMillis)
            createdId
        }
        pendingInvitesState.update { list -> list.filterNot { it.roomUuid == room.roomUuid } }
        refreshCachedAnnouncements()
        transport.notifyRoomsChanged()

        scope.launch {
            dialPeerForRoom(
                roomUuid = room.roomUuid,
                roomName = room.roomName,
                accentColor = room.accentColor,
                peer = peer,
                requestSnapshot = !sendLocalSnapshot,
                sendLocalSnapshot = sendLocalSnapshot,
            )
        }
        spaceId
    }

    private fun resolveLatestRoomForInvite(invite: LanInvitePrompt): Pair<LanRoomAnnouncement, LanPeer> {
        val matching = discoveredPeersFlow.value.flatMap { peer ->
            peer.activeRooms
                .filter { it.roomUuid == invite.roomUuid }
                .map { it to peer }
        }
        val best = matching.maxWithOrNull(
            compareBy<Pair<LanRoomAnnouncement, LanPeer>>(
                { it.first.roomMetaUpdatedAtMillis },
                { if (it.second.deviceId == invite.hostDeviceId) 1 else 0 },
            )
        )
        val peer = best?.second ?: LanPeer(
            deviceId = invite.hostDeviceId,
            deviceName = invite.hostDeviceName,
            host = invite.host,
            port = invite.port,
        )
        val announced = best?.first
        val room = if (announced != null && announced.roomMetaUpdatedAtMillis >= invite.roomMetaUpdatedAtMillis) {
            LanRoomAnnouncement(
                roomUuid = invite.roomUuid,
                roomName = announced.roomName.ifBlank { invite.roomName },
                accentColor = if (announced.roomMetaUpdatedAtMillis > invite.roomMetaUpdatedAtMillis) {
                    announced.accentColor
                } else {
                    announced.accentColor ?: invite.accentColor
                },
                hostDeviceId = announced.hostDeviceId,
                requiresPassword = announced.requiresPassword,
                roomMetaUpdatedAtMillis = announced.roomMetaUpdatedAtMillis,
                passwordUpdatedAtMillis = announced.passwordUpdatedAtMillis,
            )
        } else {
            LanRoomAnnouncement(
                roomUuid = invite.roomUuid,
                roomName = invite.roomName,
                accentColor = invite.accentColor,
                hostDeviceId = invite.hostDeviceId,
                requiresPassword = invite.requiresPassword,
                roomMetaUpdatedAtMillis = invite.roomMetaUpdatedAtMillis,
            )
        }
        return room to peer
    }

    suspend fun acceptInvite(invite: LanInvitePrompt): Long {
        val (room, peer) = resolveLatestRoomForInvite(invite)
        return joinLanRoom(room, peer)
    }

    suspend fun verifyAndJoinLanRoom(
        room: LanRoomAnnouncement,
        peer: LanPeer,
        password: String,
    ): LanJoinResult = withContext(NonCancellable) {
        when (val probe = probePeerPassword(room.roomUuid, room.roomName, peer, password)) {
            is ProbeOutcome.Accepted -> {
                if (!keepProbedCredential(room.roomUuid, probe.credential)) {
                    return@withContext LanJoinResult.Failed
                }
                roomAuthRequiredByUuidState.update { it - room.roomUuid }
                val effectiveName = probe.roomName?.takeIf { it.isNotBlank() } ?: room.roomName
                val resolvedRoom = room.copy(
                    roomName = effectiveName,
                    accentColor = probe.accentColor ?: room.accentColor,
                    requiresPassword = probe.credential != null,
                    roomMetaUpdatedAtMillis = maxOf(room.roomMetaUpdatedAtMillis, probe.roomMetaUpdatedAtMillis),
                )
                val spaceId = joinLanRoom(resolvedRoom, peer)
                if (spaceId <= 0L) LanJoinResult.Failed else LanJoinResult.Joined(spaceId, effectiveName)
            }

            ProbeOutcome.WrongPassword -> LanJoinResult.WrongPassword
            ProbeOutcome.PeerUnreachable -> LanJoinResult.PeerUnreachable
            ProbeOutcome.Failed -> LanJoinResult.Failed
        }
    }

    suspend fun acceptInviteWithPassword(invite: LanInvitePrompt, password: String): LanJoinResult {
        val (room, peer) = resolveLatestRoomForInvite(invite)
        return verifyAndJoinLanRoom(room, peer, password)
    }

    private suspend fun keepProbedCredential(roomUuid: String, credential: LanRoomCredential?): Boolean {
        if (credential != null) return saveLanRoomCredential(roomKeyStore, credential)
        deleteLanRoomCredential(roomKeyStore, roomUuid)
        return true
    }

    private suspend fun applyProbeRoomMeta(
        space: SpaceEntity,
        peerDeviceId: String,
        probeRoomName: String?,
        probeAccentColor: String?,
        probeMetaUpdatedAtMillis: Long,
    ): SpaceEntity {
        val localMetaTs = space.updatedInstant.toEpochMilliseconds()
        if (probeMetaUpdatedAtMillis > 0L && isRemoteNewer(probeMetaUpdatedAtMillis, localMetaTs, peerDeviceId)) {
            val effectiveName = probeRoomName?.takeIf { it.isNotBlank() } ?: space.name
            val probeAccent = AccentColor.fromWire(probeAccentColor)
            var changed = false
            if (effectiveName != space.name) {
                spaceDao.rename(space.id, effectiveName, probeMetaUpdatedAtMillis)
                changed = true
            }
            if ((probeAccentColor == null || probeAccent != null) && probeAccent != space.accentColor) {
                spaceDao.setAccentColor(space.id, probeAccent, probeMetaUpdatedAtMillis)
                changed = true
            }
            if (!changed && probeMetaUpdatedAtMillis > localMetaTs) {
                spaceDao.advanceUpdatedInstant(space.id, probeMetaUpdatedAtMillis)
            }
            return spaceDao.spaceById(space.id) ?: space
        }
        if (probeMetaUpdatedAtMillis > localMetaTs) {
            spaceDao.advanceUpdatedInstant(space.id, probeMetaUpdatedAtMillis)
            return spaceDao.spaceById(space.id) ?: space
        }
        return space
    }

    suspend fun unlockLanRoom(roomUuid: String, password: String): LanJoinResult = withContext(NonCancellable) {
        val space = spaceDao.spaceByUuid(roomUuid)?.takeIf { it.deletedAt == null && it.isLanSpace }
            ?: return@withContext LanJoinResult.Failed
        val authReq = roomAuthRequiredByUuidState.value[roomUuid]
        val peer = discoveredPeersFlow.value.firstOrNull { p ->
            p.activeRooms.any { it.roomUuid == roomUuid } || p.deviceId == authReq?.peerDeviceId
        } ?: authReq?.takeIf { it.peerHost.isNotBlank() && it.peerPort > 0 }?.let { req ->
            LanPeer(
                deviceId = req.peerDeviceId,
                deviceName = req.peerDeviceName,
                host = req.peerHost,
                port = req.peerPort,
            )
        } ?: return@withContext LanJoinResult.PeerUnreachable

        when (val probe = probePeerPassword(roomUuid, space.name, peer, password)) {
            is ProbeOutcome.Accepted -> {
                if (!keepProbedCredential(roomUuid, probe.credential)) {
                    return@withContext LanJoinResult.Failed
                }
                val refreshedSpace = applyProbeRoomMeta(
                    space = space,
                    peerDeviceId = peer.deviceId,
                    probeRoomName = probe.roomName,
                    probeAccentColor = probe.accentColor,
                    probeMetaUpdatedAtMillis = probe.roomMetaUpdatedAtMillis,
                )
                roomAuthRequiredByUuidState.update { it - roomUuid }
                refreshCachedAnnouncements()
                transport.notifyRoomsChanged()
                scope.launch {
                    dialPeerForRoom(
                        roomUuid = roomUuid,
                        roomName = refreshedSpace.name,
                        accentColor = refreshedSpace.accentColor?.name,
                        peer = peer,
                        requestSnapshot = true,
                        sendLocalSnapshot = true,
                    )
                }
                LanJoinResult.Joined(refreshedSpace.id, refreshedSpace.name)
            }

            ProbeOutcome.WrongPassword -> LanJoinResult.WrongPassword
            ProbeOutcome.PeerUnreachable -> LanJoinResult.PeerUnreachable
            ProbeOutcome.Failed -> LanJoinResult.Failed
        }
    }

    private suspend fun probePeerPassword(
        roomUuid: String,
        roomName: String,
        peer: LanPeer,
        password: String,
    ): ProbeOutcome {
        val conn = transport.connect(peer.host, peer.port) ?: return ProbeOutcome.PeerUnreachable
        val clientNonce = generateLanNonceBase64()
        return try {
            withTimeoutOrNull(AUTH_HANDSHAKE_TIMEOUT_MS) {
                var challenge: LanMessage.AuthChallenge? = null
                var derivedCred: LanRoomCredential? = null
                var outcome: ProbeOutcome? = null

                conn.send(
                    encodeLanMessage(
                        LanMessage.Hello(
                            deviceId = transport.localDeviceId,
                            deviceName = transport.localDeviceName,
                            roomUuid = roomUuid,
                            roomName = roomName,
                            tcpPort = transport.tcpPort,
                            clientNonce = clientNonce,
                            requiresPassword = true,
                            verifyOnly = true,
                        )
                    )
                )

                conn.incoming.collect { frame ->
                    if (outcome != null) return@collect
                    val msg = decodeLanMessage(frame) ?: return@collect
                    when (msg) {
                        is LanMessage.AuthChallenge -> {
                            if (msg.roomUuid != roomUuid) {
                                outcome = ProbeOutcome.Failed
                                conn.close()
                                return@collect
                            }
                            challenge = msg
                            val salt = runCatching { Base64.decode(msg.saltBase64) }.getOrNull()
                            if (salt == null || salt.size !in 16..64 || msg.iterations !in 100_000..600_000) {
                                outcome = ProbeOutcome.Failed
                                conn.close()
                                return@collect
                            }
                            val nowMs = clock.now().toEpochMilliseconds()
                            val cred = withContext(Dispatchers.Default) {
                                deriveLanRoomCredential(
                                    roomUuid = roomUuid,
                                    password = password,
                                    salt = salt,
                                    iterations = msg.iterations,
                                    updatedAtMillis = msg.passwordUpdatedAtMillis.takeIf { it > 0L } ?: nowMs,
                                )
                            }
                            derivedCred = cred
                            val proof = computeLanAuthProofBase64(
                                roomKey = cred.keyBytes(),
                                role = "client",
                                roomUuid = roomUuid,
                                deviceId = transport.localDeviceId,
                                firstNonce = msg.serverNonce,
                                secondNonce = clientNonce,
                            ) ?: run {
                                outcome = ProbeOutcome.Failed
                                conn.close()
                                return@collect
                            }
                            conn.send(
                                encodeLanMessage(
                                    LanMessage.AuthResponse(
                                        roomUuid = roomUuid,
                                        proofBase64 = proof,
                                        clientNonce = clientNonce,
                                    )
                                )
                            )
                        }

                        is LanMessage.AuthResult -> {
                            if (msg.roomUuid != roomUuid) {
                                outcome = ProbeOutcome.Failed
                                conn.close()
                                return@collect
                            }
                            if (!msg.accepted) {
                                outcome = ProbeOutcome.WrongPassword
                                conn.close()
                                return@collect
                            }
                            if (msg.reason == "open") {
                                outcome = ProbeOutcome.Accepted(
                                    credential = null,
                                    roomName = msg.roomName,
                                    accentColor = msg.accentColor,
                                    roomMetaUpdatedAtMillis = msg.roomMetaUpdatedAtMillis,
                                )
                                conn.close()
                                return@collect
                            }
                            val cred = derivedCred
                            val ch = challenge
                            if (cred == null || ch == null) {
                                outcome = ProbeOutcome.Failed
                                conn.close()
                                return@collect
                            }
                            val serverOk = verifyLanAuthProof(
                                roomKey = cred.keyBytes(),
                                role = "server",
                                roomUuid = roomUuid,
                                deviceId = peer.deviceId,
                                firstNonce = clientNonce,
                                secondNonce = ch.serverNonce,
                                candidateBase64 = msg.serverProofBase64,
                            )
                            outcome = if (serverOk) {
                                ProbeOutcome.Accepted(
                                    credential = cred,
                                    roomName = msg.roomName,
                                    accentColor = msg.accentColor,
                                    roomMetaUpdatedAtMillis = msg.roomMetaUpdatedAtMillis,
                                )
                            } else {
                                ProbeOutcome.Failed
                            }
                            conn.close()
                        }

                        is LanMessage.Hello -> {
                            if (msg.roomUuid == roomUuid && !msg.requiresPassword) {
                                outcome = ProbeOutcome.Accepted(
                                    credential = null,
                                    roomName = msg.roomName,
                                    accentColor = msg.accentColor,
                                    roomMetaUpdatedAtMillis = msg.roomMetaUpdatedAtMillis,
                                )
                                conn.close()
                            }
                        }

                        else -> {
                            outcome = ProbeOutcome.Failed
                            conn.close()
                        }
                    }
                }
                outcome ?: ProbeOutcome.Failed
            } ?: ProbeOutcome.PeerUnreachable
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            ProbeOutcome.Failed
        } finally {
            conn.close()
        }
    }

    fun dismissInvite(roomUuid: String) {
        pendingInvitesState.update { list -> list.filterNot { it.roomUuid == roomUuid } }
    }

    suspend fun leaveLanSpace(spaceId: Long) = withContext(NonCancellable) {
        val space = spaceDao.spaceById(spaceId) ?: return@withContext
        if (!space.isLanSpace) return@withContext
        val remaining = spaceDao.liveSpaces()
        if (remaining.size <= 1) return@withContext

        val noteUuidsToClean = sharedDao.allNotesInSpace(space.id).map { it.uuid }
        closeSessionsForRoom(space.uuid)
        clearRoomSyncState(space.uuid)
        deleteLanRoomCredential(roomKeyStore, space.uuid)
        roomAuthRequiredByUuidState.update { it - space.uuid }
        noteRepository.deleteSpace(spaceId)
        spaceDao.hardDeleteSpaceData(spaceId)
        noteUuidsToClean.forEach { uuid -> runCatching { versionHistory?.deleteForNote(uuid) } }
        refreshCachedAnnouncements()
        transport.notifyRoomsChanged()
    }

    private suspend fun handleIncomingConnection(conn: LanConnection) {
        var session: PeerSession? = null
        var pendingAuth: PendingIncomingAuth? = null
        var directSession: Any? = null
        var closed = false
        try {
            conn.incoming.collect { frame ->
                if (closed) return@collect
                val currentDirect = directSession
                if (currentDirect != null) {
                    val handler = directIncomingHandler
                    val msg = decodeLanMessage(frame)
                    if (handler == null || msg == null || !handler.onFrame(currentDirect, msg)) {
                        closed = true
                        conn.close()
                    }
                    return@collect
                }
                val currentSession = session
                val currentPending = pendingAuth
                when {
                    currentSession == null && currentPending == null -> {
                        when (val firstMsg = decodeLanMessage(frame)) {
                            is LanMessage.DirectOffer -> {
                                val handler = directIncomingHandler
                                val createdDirect = handler?.onOffer(firstMsg, conn)
                                if (createdDirect == null) {
                                    closed = true
                                    conn.close()
                                } else {
                                    directSession = createdDirect
                                }
                            }

                            is LanMessage.Invite -> {
                                closed = true
                                val existingSpace = spaceDao.spaceByUuid(firstMsg.roomUuid)
                                val alreadyJoined = existingSpace
                                    ?.takeIf { (it.deletedAt == null && it.isLanSpace) || !it.isLanSpace } != null
                                if (!alreadyJoined && firstMsg.hostDeviceId != transport.localDeviceId) {
                                    val hostAddr = conn.remoteHost.ifBlank { "127.0.0.1" }
                                    pendingInvitesState.update { current ->
                                        if (current.any { it.roomUuid == firstMsg.roomUuid } || current.size >= MAX_PENDING_LAN_INVITES) current
                                        else current + LanInvitePrompt(
                                            roomUuid = firstMsg.roomUuid,
                                            roomName = firstMsg.roomName,
                                            accentColor = firstMsg.accentColor,
                                            hostDeviceId = firstMsg.hostDeviceId,
                                            hostDeviceName = firstMsg.hostDeviceName,
                                            host = hostAddr,
                                            port = firstMsg.hostTcpPort,
                                            requiresPassword = firstMsg.requiresPassword,
                                            roomMetaUpdatedAtMillis = firstMsg.roomMetaUpdatedAtMillis,
                                        )
                                    }
                                }
                                conn.close()
                            }

                            is LanMessage.Hello -> {
                                if (firstMsg.deviceId == transport.localDeviceId) {
                                    closed = true
                                    conn.close()
                                    return@collect
                                }
                                val space = spaceDao.spaceByUuid(firstMsg.roomUuid)
                                    ?.takeIf { it.deletedAt == null && it.isLanSpace }
                                if (space == null) {
                                    closed = true
                                    conn.close()
                                    return@collect
                                }
                                val cred = loadLanRoomCredential(roomKeyStore, space.uuid)
                                if (cred != null) {
                                    val serverNonce = generateLanNonceBase64()
                                    val timeoutJob = scope.launch {
                                        delay(AUTH_HANDSHAKE_TIMEOUT_MS)
                                        conn.close()
                                    }
                                    pendingAuth = PendingIncomingAuth(
                                        hello = firstMsg,
                                        space = space,
                                        credential = cred,
                                        serverNonce = serverNonce,
                                        timeoutJob = timeoutJob,
                                    )
                                    conn.send(
                                        encodeLanMessage(
                                            LanMessage.AuthChallenge(
                                                roomUuid = space.uuid,
                                                serverNonce = serverNonce,
                                                saltBase64 = cred.saltBase64,
                                                iterations = cred.iterations,
                                                passwordUpdatedAtMillis = cred.updatedAtMillis,
                                            )
                                        )
                                    )
                                    return@collect
                                }

                                if (firstMsg.verifyOnly) {
                                    closed = true
                                    conn.send(
                                        encodeLanMessage(
                                            LanMessage.AuthResult(
                                                roomUuid = space.uuid,
                                                accepted = true,
                                                reason = "open",
                                                roomName = space.name,
                                                accentColor = space.accentColor?.name,
                                                roomMetaUpdatedAtMillis = space.updatedInstant.toEpochMilliseconds(),
                                            )
                                        )
                                    )
                                    delay(100L)
                                    conn.close()
                                    return@collect
                                }

                                if (firstMsg.requiresPassword) {
                                    closed = true
                                    conn.close()
                                    return@collect
                                }

                                val created = PeerSession(
                                    peerDeviceId = firstMsg.deviceId,
                                    peerDeviceName = firstMsg.deviceName,
                                    roomUuid = firstMsg.roomUuid,
                                    connection = conn,
                                    isOutbound = false,
                                    peerTcpPort = firstMsg.tcpPort,
                                )
                                if (!registerSession(created)) {
                                    closed = true
                                    return@collect
                                }
                                session = created
                                sendHello(created, space)
                                sendFirstSnapshot(created, space)
                            }

                            else -> {
                                closed = true
                                conn.close()
                            }
                        }
                    }

                    currentSession == null && currentPending != null -> {
                        currentPending.timeoutJob?.cancel()
                        pendingAuth = null
                        val authResp = decodeLanMessage(frame) as? LanMessage.AuthResponse
                        if (authResp == null || authResp.roomUuid != currentPending.space.uuid) {
                            closed = true
                            conn.close()
                            return@collect
                        }
                        val validClient = verifyLanAuthProof(
                            roomKey = currentPending.credential.keyBytes(),
                            role = "client",
                            roomUuid = currentPending.space.uuid,
                            deviceId = currentPending.hello.deviceId,
                            firstNonce = currentPending.serverNonce,
                            secondNonce = authResp.clientNonce,
                            candidateBase64 = authResp.proofBase64,
                        )
                        if (!validClient) {
                            closed = true
                            delay(AUTH_REJECT_DELAY_MS)
                            runCatching {
                                conn.send(
                                    encodeLanMessage(
                                        LanMessage.AuthResult(
                                            roomUuid = currentPending.space.uuid,
                                            accepted = false,
                                            reason = "wrong_password",
                                        )
                                    )
                                )
                            }
                            delay(50L)
                            conn.close()
                            return@collect
                        }

                        val freshSpace = spaceDao.spaceByUuid(currentPending.space.uuid)
                            ?.takeIf { it.deletedAt == null && it.isLanSpace }
                        if (freshSpace == null) {
                            closed = true
                            conn.close()
                            return@collect
                        }
                        val serverProof = computeLanAuthProofBase64(
                            roomKey = currentPending.credential.keyBytes(),
                            role = "server",
                            roomUuid = freshSpace.uuid,
                            deviceId = transport.localDeviceId,
                            firstNonce = authResp.clientNonce,
                            secondNonce = currentPending.serverNonce,
                        )
                        if (serverProof == null) {
                            closed = true
                            conn.close()
                            return@collect
                        }
                        conn.send(
                            encodeLanMessage(
                                LanMessage.AuthResult(
                                    roomUuid = freshSpace.uuid,
                                    accepted = true,
                                    serverProofBase64 = serverProof,
                                    roomName = freshSpace.name,
                                    accentColor = freshSpace.accentColor?.name,
                                    roomMetaUpdatedAtMillis = freshSpace.updatedInstant.toEpochMilliseconds(),
                                )
                            )
                        )
                        if (currentPending.hello.verifyOnly) {
                            closed = true
                            delay(100L)
                            conn.close()
                            return@collect
                        }

                        val cipher = LanSessionCipher.create(
                            roomKey = currentPending.credential.keyBytes(),
                            roomUuid = freshSpace.uuid,
                            clientNonce = authResp.clientNonce,
                            serverNonce = currentPending.serverNonce,
                            isClient = false,
                        )
                        if (cipher == null) {
                            closed = true
                            conn.close()
                            return@collect
                        }
                        val created = PeerSession(
                            peerDeviceId = currentPending.hello.deviceId,
                            peerDeviceName = currentPending.hello.deviceName,
                            roomUuid = freshSpace.uuid,
                            connection = conn,
                            isOutbound = false,
                            cipher = cipher,
                            peerTcpPort = currentPending.hello.tcpPort,
                        )
                        if (!registerSession(created)) {
                            closed = true
                            return@collect
                        }
                        session = created
                        sendFirstSnapshot(created, freshSpace)
                    }

                    currentSession != null -> {
                        val plainFrame = if (currentSession.cipher != null) {
                            currentSession.cipher.open(frame) ?: run {
                                closed = true
                                conn.close()
                                return@collect
                            }
                        } else {
                            frame
                        }
                        val msg = decodeLanMessage(plainFrame) ?: return@collect
                        handleSessionMessage(currentSession, msg)
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Connection closed or failed.
        } finally {
            pendingAuth?.timeoutJob?.cancel()
            directSession?.let { directIncomingHandler?.onClosed(it) }
            session?.let { unregisterSession(it) }
            conn.close()
        }
    }

    private suspend fun reconcilePeerConnections(peers: List<LanPeer>) {
        if (pendingInvitesState.value.isNotEmpty()) {
            pendingInvitesState.update { current ->
                var changed = false
                val updated = current.map { invite ->
                    val best = peers.flatMap { p ->
                        p.activeRooms
                            .filter { it.roomUuid == invite.roomUuid }
                            .map { it to p }
                    }.maxWithOrNull(
                        compareBy<Pair<LanRoomAnnouncement, LanPeer>>(
                            { it.first.roomMetaUpdatedAtMillis },
                            { if (it.second.deviceId == invite.hostDeviceId) 1 else 0 },
                        )
                    ) ?: return@map invite
                    val (announced, hostPeer) = best
                    if (announced.roomMetaUpdatedAtMillis < invite.roomMetaUpdatedAtMillis) {
                        return@map invite
                    }
                    val nextName = announced.roomName.ifBlank { invite.roomName }
                    val nextAccent = if (announced.roomMetaUpdatedAtMillis > invite.roomMetaUpdatedAtMillis) {
                        announced.accentColor
                    } else {
                        announced.accentColor ?: invite.accentColor
                    }
                    val nextInvite = invite.copy(
                        roomName = nextName,
                        accentColor = nextAccent,
                        hostDeviceId = hostPeer.deviceId,
                        hostDeviceName = hostPeer.deviceName,
                        host = hostPeer.host,
                        port = hostPeer.port,
                        requiresPassword = announced.requiresPassword,
                        roomMetaUpdatedAtMillis = announced.roomMetaUpdatedAtMillis,
                    )
                    if (nextInvite != invite) changed = true
                    nextInvite
                }
                if (changed) updated else current
            }
        }

        val localSpaces = spaceDao.liveSpaces().filter { it.isLanSpace }
        if (localSpaces.isEmpty()) return
        val now = clock.now().toEpochMilliseconds()

        for (space in localSpaces) {
            val matchingPeers = peers.filter { p -> p.activeRooms.any { it.roomUuid == space.uuid } }
            val localCred = loadLanRoomCredential(roomKeyStore, space.uuid)
            for (peer in matchingPeers) {
                val roomAnnouncement = peer.activeRooms.firstOrNull { it.roomUuid == space.uuid }
                if (roomAnnouncement != null && roomAnnouncement.requiresPassword && (
                        localCred == null ||
                            (roomAnnouncement.passwordUpdatedAtMillis > 0L && roomAnnouncement.passwordUpdatedAtMillis > localCred.updatedAtMillis)
                        )
                ) {
                    recordAuthRequired(
                        roomUuid = space.uuid,
                        roomName = space.name,
                        peer = peer,
                        saltBase64 = "",
                        iterations = 0,
                    )
                    continue
                }
                if (localCred != null && roomAnnouncement != null && (
                        !roomAnnouncement.requiresPassword ||
                            (roomAnnouncement.passwordUpdatedAtMillis > 0L && roomAnnouncement.passwordUpdatedAtMillis < localCred.updatedAtMillis)
                        )
                ) {
                    continue
                }
                if (space.uuid in roomAuthRequiredByUuidState.value) continue
                val existingSession = currentSession(space.uuid, peer.deviceId)
                if (existingSession != null && existingSession.peerTcpPort > 0 && peer.port > 0 && existingSession.peerTcpPort != peer.port) {
                    unregisterSession(existingSession)
                    existingSession.connection.close()
                } else if (existingSession != null) {
                    if (roomAnnouncement != null && roomAnnouncement.roomMetaUpdatedAtMillis > 0L && (
                            roomAnnouncement.roomName != space.name || roomAnnouncement.accentColor != space.accentColor?.name
                            )
                    ) {
                        val key = space.uuid to peer.deviceId
                        val messageToSend: LanMessage? = roomMutexFor(space.uuid).withLock {
                            val localMetaTs = maxOf(
                                space.updatedInstant.toEpochMilliseconds(),
                                lastSyncedStructureByRoom[space.uuid]?.roomMetaLogicalTs ?: 0L,
                            )
                            if (isRemoteNewer(roomAnnouncement.roomMetaUpdatedAtMillis, localMetaTs, peer.deviceId)) {
                                val lastReq = lastSnapshotReqAtByRoomAndPeer[key] ?: 0L
                                if (now - lastReq >= SNAPSHOT_REQUEST_COOLDOWN_MS) {
                                    lastSnapshotReqAtByRoomAndPeer[key] = now
                                    LanMessage.SnapshotRequest(space.uuid)
                                } else null
                            } else if (localMetaTs > roomAnnouncement.roomMetaUpdatedAtMillis || (
                                    localMetaTs == roomAnnouncement.roomMetaUpdatedAtMillis && transport.localDeviceId > peer.deviceId
                                    )
                            ) {
                                val signature = "${roomAnnouncement.roomName}|${roomAnnouncement.accentColor}|${space.name}|${space.accentColor?.name}"
                                val prevResync = metaResyncStateByRoomAndPeer[key]
                                val canSend = prevResync == null ||
                                    prevResync.signature != signature ||
                                    (prevResync.attempts < MAX_META_RESYNC_ATTEMPTS && now - prevResync.lastSentAt >= META_RESYNC_COOLDOWN_MS)
                                if (canSend) {
                                    val nextAttempts = if (prevResync?.signature == signature) prevResync.attempts + 1 else 1
                                    metaResyncStateByRoomAndPeer[key] = MetaResyncState(signature, now, nextAttempts)
                                    spaceDao.spaceByUuid(space.uuid)
                                        ?.takeIf { it.deletedAt == null && it.isLanSpace }
                                        ?.let { buildDeltaLocked(it) }
                                } else null
                            } else null
                        }
                        if (messageToSend != null) {
                            sendMessageOrDisconnect(existingSession, messageToSend)
                        }
                    }
                    continue
                }
                if (hasSessionOrDialing(space.uuid, peer.deviceId)) continue
                val key = space.uuid to peer.deviceId
                val firstSeen = peerFirstNeededAtByRoomAndDevice.getOrPut(key) { now }
                val shouldDial = transport.localDeviceId < peer.deviceId || (now - firstSeen >= FALLBACK_DIAL_AFTER_MS)
                if (shouldDial) {
                    scope.launch {
                        dialPeerForRoom(
                            roomUuid = space.uuid,
                            roomName = space.name,
                            accentColor = space.accentColor?.name,
                            peer = peer,
                            requestSnapshot = false,
                            sendLocalSnapshot = true,
                        )
                    }
                }
            }
        }
    }

    private suspend fun dialPeerForRoom(
        roomUuid: String,
        roomName: String,
        accentColor: String?,
        peer: LanPeer,
        requestSnapshot: Boolean,
        sendLocalSnapshot: Boolean = true,
    ) {
        if (!beginDial(roomUuid, peer.deviceId)) return
        val conn = try {
            transport.connect(peer.host, peer.port)
        } catch (cancelled: CancellationException) {
            endDial(roomUuid, peer.deviceId)
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if (conn == null) {
            endDial(roomUuid, peer.deviceId)
            return
        }

        val localCred = loadLanRoomCredential(roomKeyStore, roomUuid)
        if (localCred == null) {
            val session = PeerSession(
                peerDeviceId = peer.deviceId,
                peerDeviceName = peer.deviceName,
                roomUuid = roomUuid,
                connection = conn,
                isOutbound = true,
                peerTcpPort = peer.port,
            )
            if (!registerSession(session)) {
                endDial(roomUuid, peer.deviceId)
                return
            }
            endDial(roomUuid, peer.deviceId)
            try {
                val space = spaceDao.spaceByUuid(roomUuid)?.takeIf { it.deletedAt == null && it.isLanSpace }
                sendHello(
                    session = session,
                    roomName = space?.name ?: roomName,
                    accentColor = space?.accentColor?.name ?: accentColor,
                    roomMetaUpdatedAtMillis = space?.updatedInstant?.toEpochMilliseconds() ?: 0L,
                )
                if (space != null && sendLocalSnapshot) {
                    sendFirstSnapshot(session, space)
                } else {
                    if (requestSnapshot) {
                        session.sendMessage(LanMessage.SnapshotRequest(roomUuid))
                    }
                    sendLocalCursorToSession(session)
                }
                runReadLoop(session, peer)
            } catch (cancelled: CancellationException) {
                unregisterSession(session)
                conn.close()
                throw cancelled
            } catch (_: Exception) {
                unregisterSession(session)
                conn.close()
            }
            return
        }

        var session: PeerSession? = null
        var phase = OutboundAuthPhase.AWAITING_CHALLENGE
        var serverNonce = ""
        var challengeSalt = ""
        var challengeIterations = 0
        val clientNonce = generateLanNonceBase64()
        val handshakeTimeoutJob = scope.launch {
            delay(AUTH_HANDSHAKE_TIMEOUT_MS)
            if (phase != OutboundAuthPhase.AUTHENTICATED) {
                conn.close()
            }
        }
        try {
            val space = spaceDao.spaceByUuid(roomUuid)?.takeIf { it.deletedAt == null && it.isLanSpace }
            conn.send(
                encodeLanMessage(
                    LanMessage.Hello(
                        deviceId = transport.localDeviceId,
                        deviceName = transport.localDeviceName,
                        roomUuid = roomUuid,
                        roomName = space?.name ?: roomName,
                        accentColor = space?.accentColor?.name ?: accentColor,
                        tcpPort = transport.tcpPort,
                        clientNonce = clientNonce,
                        requiresPassword = true,
                        roomMetaUpdatedAtMillis = space?.updatedInstant?.toEpochMilliseconds() ?: 0L,
                    )
                )
            )
            conn.incoming.collect { rawFrame ->
                when (phase) {
                    OutboundAuthPhase.AWAITING_CHALLENGE -> {
                        val msg = decodeLanMessage(rawFrame)
                        if (msg !is LanMessage.AuthChallenge || msg.roomUuid != roomUuid) {
                            conn.close()
                            return@collect
                        }
                        challengeSalt = msg.saltBase64
                        challengeIterations = msg.iterations
                        serverNonce = msg.serverNonce
                        if (msg.saltBase64 != localCred.saltBase64 || msg.iterations != localCred.iterations) {
                            if (msg.passwordUpdatedAtMillis == 0L || msg.passwordUpdatedAtMillis >= localCred.updatedAtMillis) {
                                recordAuthRequired(roomUuid, space?.name ?: roomName, peer, msg.saltBase64, msg.iterations)
                            }
                            conn.close()
                            return@collect
                        }
                        val clientProof = computeLanAuthProofBase64(
                            roomKey = localCred.keyBytes(),
                            role = "client",
                            roomUuid = roomUuid,
                            deviceId = transport.localDeviceId,
                            firstNonce = msg.serverNonce,
                            secondNonce = clientNonce,
                        )
                        if (clientProof == null) {
                            conn.close()
                            return@collect
                        }
                        phase = OutboundAuthPhase.AWAITING_RESULT
                        conn.send(
                            encodeLanMessage(
                                LanMessage.AuthResponse(
                                    roomUuid = roomUuid,
                                    proofBase64 = clientProof,
                                    clientNonce = clientNonce,
                                )
                            )
                        )
                    }

                    OutboundAuthPhase.AWAITING_RESULT -> {
                        val msg = decodeLanMessage(rawFrame)
                        if (msg !is LanMessage.AuthResult || msg.roomUuid != roomUuid) {
                            conn.close()
                            return@collect
                        }
                        if (!msg.accepted) {
                            recordAuthRequired(roomUuid, space?.name ?: roomName, peer, challengeSalt, challengeIterations)
                            conn.close()
                            return@collect
                        }
                        val serverOk = verifyLanAuthProof(
                            roomKey = localCred.keyBytes(),
                            role = "server",
                            roomUuid = roomUuid,
                            deviceId = peer.deviceId,
                            firstNonce = clientNonce,
                            secondNonce = serverNonce,
                            candidateBase64 = msg.serverProofBase64,
                        )
                        if (!serverOk) {
                            conn.close()
                            return@collect
                        }
                        val cipher = LanSessionCipher.create(
                            roomKey = localCred.keyBytes(),
                            roomUuid = roomUuid,
                            clientNonce = clientNonce,
                            serverNonce = serverNonce,
                            isClient = true,
                        )
                        if (cipher == null) {
                            conn.close()
                            return@collect
                        }
                        val created = PeerSession(
                            peerDeviceId = peer.deviceId,
                            peerDeviceName = peer.deviceName,
                            roomUuid = roomUuid,
                            connection = conn,
                            isOutbound = true,
                            cipher = cipher,
                            peerTcpPort = peer.port,
                        )
                        if (!registerSession(created)) {
                            conn.close()
                            return@collect
                        }
                        endDial(roomUuid, peer.deviceId)
                        session = created
                        phase = OutboundAuthPhase.AUTHENTICATED
                        handshakeTimeoutJob.cancel()
                        roomAuthRequiredByUuidState.update { it - roomUuid }

                        val currentSpace = spaceDao.spaceByUuid(roomUuid)?.takeIf { it.deletedAt == null && it.isLanSpace }
                        if (currentSpace != null && sendLocalSnapshot) {
                            sendFirstSnapshot(created, currentSpace)
                        } else {
                            if (requestSnapshot) {
                                created.sendMessage(LanMessage.SnapshotRequest(roomUuid))
                            }
                            sendLocalCursorToSession(created)
                        }
                    }

                    OutboundAuthPhase.AUTHENTICATED -> {
                        val activeSession = session ?: return@collect
                        val cipher = activeSession.cipher ?: return@collect
                        val plainFrame = cipher.open(rawFrame) ?: run {
                            conn.close()
                            return@collect
                        }
                        val msg = decodeLanMessage(plainFrame) ?: return@collect
                        handleSessionMessage(activeSession, msg)
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Connection closed or failed.
        } finally {
            handshakeTimeoutJob.cancel()
            endDial(roomUuid, peer.deviceId)
            session?.let { unregisterSession(it) }
            conn.close()
        }
    }

    private fun recordAuthRequired(
        roomUuid: String,
        roomName: String,
        peer: LanPeer,
        saltBase64: String,
        iterations: Int,
    ) {
        roomAuthRequiredByUuidState.update { current ->
            current + (
                roomUuid to LanRoomAuthRequired(
                    roomUuid = roomUuid,
                    roomName = roomName,
                    peerDeviceId = peer.deviceId,
                    peerDeviceName = peer.deviceName,
                    peerHost = peer.host,
                    peerPort = peer.port,
                    saltBase64 = saltBase64,
                    iterations = iterations,
                )
            )
        }
    }

    private suspend fun runReadLoop(session: PeerSession, peer: LanPeer? = null) {
        var firstFrame = true
        try {
            session.connection.incoming.collect { frame ->
                val plainFrame = if (session.cipher != null) {
                    session.cipher.open(frame) ?: run {
                        session.connection.close()
                        return@collect
                    }
                } else {
                    frame
                }
                val msg = decodeLanMessage(plainFrame) ?: return@collect
                if (firstFrame && session.cipher == null && msg is LanMessage.AuthChallenge && msg.roomUuid == session.roomUuid) {
                    firstFrame = false
                    val discoveredPeer = peer ?: discoveredPeersFlow.value.firstOrNull { it.deviceId == session.peerDeviceId }
                    val spaceName = spaceDao.spaceByUuid(session.roomUuid)?.name.orEmpty()
                    recordAuthRequired(
                        roomUuid = session.roomUuid,
                        roomName = spaceName,
                        peer = discoveredPeer ?: LanPeer(
                            deviceId = session.peerDeviceId,
                            deviceName = session.peerDeviceName,
                            host = session.connection.remoteHost,
                            port = 0,
                        ),
                        saltBase64 = msg.saltBase64,
                        iterations = msg.iterations,
                    )
                    session.connection.close()
                    return@collect
                }
                firstFrame = false
                handleSessionMessage(session, msg)
            }
        } finally {
            unregisterSession(session)
            session.connection.close()
        }
    }

    private suspend fun handleSessionMessage(session: PeerSession, msg: LanMessage) {
        when (msg) {
            is LanMessage.Hello -> Unit

            is LanMessage.Invite -> Unit

            is LanMessage.AuthChallenge -> Unit

            is LanMessage.AuthResponse -> Unit

            is LanMessage.AuthResult -> Unit

            is LanMessage.DirectOffer,
            is LanMessage.DirectResponse,
            is LanMessage.DirectNotePayload,
            is LanMessage.DirectFileChunk,
            is LanMessage.DirectComplete,
            is LanMessage.DirectCancel -> Unit

            is LanMessage.RoomSecurityUpdate -> {
                if (session.cipher != null && !msg.requiresPassword && msg.roomUuid == session.roomUuid) {
                    deleteLanRoomCredential(roomKeyStore, msg.roomUuid)
                    roomAuthRequiredByUuidState.update { it - msg.roomUuid }
                    closeSessionsForRoom(msg.roomUuid)
                    refreshCachedAnnouncements()
                    transport.notifyRoomsChanged()
                    scope.launch {
                        delay(50L)
                        reconcilePeerConnections(discoveredPeersFlow.value)
                    }
                }
            }

            is LanMessage.SnapshotRequest -> {
                if (msg.roomUuid == session.roomUuid) {
                    val space = spaceDao.spaceByUuid(session.roomUuid)?.takeIf { it.deletedAt == null && it.isLanSpace }
                        ?: return
                    val snapshot = roomMutexFor(session.roomUuid).withLock {
                        buildSnapshotLocked(space)
                    }
                    session.sendMessage(snapshot)
                }
            }

            is LanMessage.Snapshot -> {
                if (msg.roomUuid == session.roomUuid) {
                    if (msg.comicStates.isNotEmpty()) {
                        comicStateRepository?.mergeRemoteDtos(msg.comicStates.map { it.toComicDto() })
                    }
                    if (msg.comicActivity.isNotEmpty()) {
                        comicStateRepository?.mergeRemoteActivityDtos(msg.comicActivity.map { it.toComicActivityDto() })
                    }
                    applySnapshotOrDelta(
                        roomUuid = msg.roomUuid,
                        roomName = msg.roomName,
                        accentColor = msg.accentColor,
                        containers = msg.containers,
                        folders = msg.folders,
                        notes = msg.notes,
                        deleted = msg.deleted,
                        senderSession = session,
                        roomMetaUpdatedAtMillis = msg.roomMetaUpdatedAtMillis,
                        isSnapshot = true,
                    )
                }
            }

            is LanMessage.SpaceStructureDelta -> {
                if (msg.roomUuid == session.roomUuid && msg.senderDeviceId != transport.localDeviceId) {
                    if (msg.comicStates.isNotEmpty()) {
                        comicStateRepository?.mergeRemoteDtos(msg.comicStates.map { it.toComicDto() })
                    }
                    if (msg.comicActivity.isNotEmpty()) {
                        comicStateRepository?.mergeRemoteActivityDtos(msg.comicActivity.map { it.toComicActivityDto() })
                    }
                    applySnapshotOrDelta(
                        roomUuid = msg.roomUuid,
                        roomName = msg.roomName,
                        accentColor = msg.accentColor,
                        containers = msg.containers,
                        folders = msg.folders,
                        notes = msg.notes,
                        deleted = msg.deleted,
                        senderSession = session,
                        roomMetaUpdatedAtMillis = msg.roomMetaUpdatedAtMillis,
                    )
                }
            }

            is LanMessage.NoteContentPatch -> {
                if (msg.roomUuid == session.roomUuid && msg.senderDeviceId != transport.localDeviceId) {
                    applyNoteContentPatch(msg, session)
                }
            }

            is LanMessage.NoteCursorUpdate -> {
                if (msg.roomUuid == session.roomUuid && msg.senderDeviceId != transport.localDeviceId) {
                    applyRemoteCursorUpdate(msg, session)
                }
            }

            is LanMessage.AttachmentRequest -> {
                if (msg.roomUuid == session.roomUuid) {
                    scope.launch(IoDispatcher) {
                        sendAttachmentChunks(session, msg.storedName)
                    }
                }
            }

            is LanMessage.AttachmentChunk -> {
                if (msg.roomUuid == session.roomUuid) {
                    receiveAttachmentChunk(msg, session.peerDeviceId)
                }
            }

            is LanMessage.AttachmentUnavailable -> {
                if (msg.roomUuid == session.roomUuid) {
                    handleAttachmentUnavailable(session, msg)
                }
            }

            is LanMessage.Ping -> {
                session.sendMessage(LanMessage.Pong(msg.ts))
            }

            is LanMessage.Pong -> Unit

            is LanMessage.SemanticQueryRequest -> {
                val embedder = semanticQueryEmbedder
                if (embedder != null && semanticQuerySemaphore.tryAcquire()) {
                    scope.launch(Dispatchers.Default) {
                        val result = try {
                            runCatching { embedder(msg.query) }.getOrNull()
                        } finally {
                            semanticQuerySemaphore.release()
                        }
                        val res = if (result != null) {
                            LanMessage.SemanticQueryResponse(
                                requestId = msg.requestId,
                                modelVersion = result.first,
                                vectorB64 = Base64.encode(result.second),
                            )
                        } else {
                            LanMessage.SemanticQueryResponse(requestId = msg.requestId)
                        }
                        runCatching { session.sendMessage(res) }
                    }
                }
            }

            is LanMessage.SemanticQueryResponse -> {
                val ver = msg.modelVersion?.takeIf { it.isNotBlank() }
                val vec = msg.vectorB64?.let { runCatching { Base64.decode(it) }.getOrNull() }
                if (ver != null && vec != null) {
                    val deferred = semanticRelayMutex.withLock { pendingSemanticRelay.remove(msg.requestId) }
                    deferred?.complete(ver to vec)
                }
            }
        }
    }

    private suspend fun resolveLanNoteMeta(noteId: Long): LanNoteMeta? {
        cachedOpenLanNoteMeta?.takeIf { it.noteId == noteId }?.let { return it }
        if (cachedOpenNonLanNoteId == noteId) return null
        val note = sharedDao.noteById(noteId)?.takeIf { it.deletedAt == null && it.holdsItsText && !it.waitsForSeal }
        if (note == null) {
            cachedOpenNonLanNoteId = noteId
            return null
        }
        val folder = note.folderId?.let { sharedDao.folderById(it) }
        val containerId = note.containerId ?: folder?.containerId
        val container = containerId?.let { sharedDao.containerById(it) }
        if (container?.isEncrypted == true) {
            cachedOpenNonLanNoteId = noteId
            return null
        }
        val spaceId = container?.spaceId ?: folder?.spaceId
        val space = spaceId?.let { spaceDao.spaceById(it) }?.takeIf { it.isLanSpace && it.deletedAt == null }
        if (space == null) {
            cachedOpenNonLanNoteId = noteId
            return null
        }
        val meta = LanNoteMeta(
            noteId = noteId,
            noteUuid = note.uuid,
            roomUuid = space.uuid,
            title = note.title,
        )
        cachedOpenNonLanNoteId = null
        cachedOpenLanNoteMeta = meta
        return meta
    }

    private suspend fun onLocalOpenNoteEdited(noteId: Long) {
        val meta = resolveLanNoteMeta(noteId) ?: return
        persistMutex.withLock { pendingRemotePersists.remove(meta.noteUuid)?.job?.cancel() }
        val patch = roomMutexFor(meta.roomUuid).withLock {
            val editorState = noteRepository.noteEditorSession.editorStateFlow.value
            if (editorState.noteId != noteId) return@withLock null
            val liveText = editorState.textFieldValue.text
            val newMd5 = md5Hex(liveText)
            val prevMd5 = lastSyncedMd5ByNoteUuid[meta.noteUuid]
            if (prevMd5 == newMd5) return@withLock null
            // Nobody to send it to: the base stays the last text shared with a peer, for the merge
            // with the copy that peer brings back
            if (roomSessions(meta.roomUuid).isEmpty()) {
                recordRecentContentLocked(meta.noteUuid, liveText)
                return@withLock null
            }

            val liveNote = sharedDao.noteById(noteId)
            val title = liveNote?.title ?: meta.title
            if (title != meta.title) {
                cachedOpenLanNoteMeta = meta.copy(title = title)
            }
            val localCursor = noteRepository.noteEditorSession.localCursorFlow.value
                ?.takeIf { it.noteId == noteId && it.fromPane && it.bufferId == editorState.bufferId }
            val selStart = (localCursor?.selectionStart ?: editorState.textFieldValue.selection.start)
                .coerceIn(0, liveText.length)
            val selEnd = (localCursor?.selectionEnd ?: editorState.textFieldValue.selection.end)
                .coerceIn(0, liveText.length)

            val nowMs = clock.now().toEpochMilliseconds()
            val updatedAt = maxOf(
                nowMs,
                liveNote?.updatedInstant?.toEpochMilliseconds() ?: 0L,
                noteRepository.noteEditorSession.lastLocalEditMillis,
            )
            val built = LanMessage.NoteContentPatch(
                roomUuid = meta.roomUuid,
                noteUuid = meta.noteUuid,
                title = title,
                content = liveText,
                baseContentMd5 = prevMd5 ?: md5Hex(liveNote?.content ?: liveText),
                updatedAtMillis = updatedAt,
                senderDeviceId = transport.localDeviceId,
                cursorStart = selStart,
                cursorEnd = selEnd,
                senderDeviceName = transport.localDeviceName,
            )
            lastSyncedMd5ByNoteUuid[meta.noteUuid] = newMd5
            lastSyncedContentByNoteUuid[meta.noteUuid] = liveText
            lastSentEditMd5ByNoteUuid[meta.noteUuid] = newMd5
            recordRecentContentLocked(meta.noteUuid, liveText)
            if (lastBroadcastCursor?.second == meta.noteUuid) {
                lastBroadcastCursorRoomUuid = meta.roomUuid
                lastBroadcastCursor = Triple(meta.roomUuid, meta.noteUuid, selStart to selEnd)
            }
            built
        } ?: return
        broadcastToRoom(meta.roomUuid, encodeLanMessage(patch))
    }

    private suspend fun onLocalCursorChanged(cursor: LocalCursorLocation?) {
        val meta = cursor?.let { resolveLanNoteMeta(it.noteId) }
        val prevRoomUuid = lastBroadcastCursorRoomUuid
        if (meta == null) {
            if (prevRoomUuid != null) {
                val leaveMsg = LanMessage.NoteCursorUpdate(
                    roomUuid = prevRoomUuid,
                    noteUuid = null,
                    senderDeviceId = transport.localDeviceId,
                    senderDeviceName = transport.localDeviceName,
                    updatedAtMillis = clock.now().toEpochMilliseconds(),
                )
                lastBroadcastCursorRoomUuid = null
                lastBroadcastCursor = null
                broadcastToRoom(prevRoomUuid, encodeLanMessage(leaveMsg))
            }
            return
        }
        if (prevRoomUuid != null && prevRoomUuid != meta.roomUuid) {
            val leaveMsg = LanMessage.NoteCursorUpdate(
                roomUuid = prevRoomUuid,
                noteUuid = null,
                senderDeviceId = transport.localDeviceId,
                senderDeviceName = transport.localDeviceName,
                updatedAtMillis = clock.now().toEpochMilliseconds(),
            )
            broadcastToRoom(prevRoomUuid, encodeLanMessage(leaveMsg))
        }
        val state = noteRepository.noteEditorSession.editorStateFlow.value
        val text = if (state.noteId == cursor.noteId) state.textFieldValue.text else return
        if (hasPendingImports(text)) return
        val start = cursor.selectionStart.coerceIn(0, text.length)
        val end = cursor.selectionEnd.coerceIn(0, text.length)
        val key = Triple(meta.roomUuid, meta.noteUuid, start to end)
        if (lastBroadcastCursor == key) return
        lastBroadcastCursor = key
        lastBroadcastCursorRoomUuid = meta.roomUuid
        val msg = LanMessage.NoteCursorUpdate(
            roomUuid = meta.roomUuid,
            noteUuid = meta.noteUuid,
            selectionStart = start,
            selectionEnd = end,
            contentMd5 = md5Hex(text),
            senderDeviceId = transport.localDeviceId,
            senderDeviceName = transport.localDeviceName,
            updatedAtMillis = clock.now().toEpochMilliseconds(),
        )
        broadcastToRoom(meta.roomUuid, encodeLanMessage(msg))
    }

    private suspend fun sendLocalCursorToSession(session: PeerSession) {
        val cursor = noteRepository.noteEditorSession.localCursorFlow.value ?: return
        val meta = resolveLanNoteMeta(cursor.noteId) ?: return
        if (meta.roomUuid != session.roomUuid) return
        val state = noteRepository.noteEditorSession.editorStateFlow.value
        val text = if (state.noteId == cursor.noteId) state.textFieldValue.text else return
        if (hasPendingImports(text)) return
        val msg = LanMessage.NoteCursorUpdate(
            roomUuid = meta.roomUuid,
            noteUuid = meta.noteUuid,
            selectionStart = cursor.selectionStart.coerceIn(0, text.length),
            selectionEnd = cursor.selectionEnd.coerceIn(0, text.length),
            contentMd5 = md5Hex(text),
            senderDeviceId = transport.localDeviceId,
            senderDeviceName = transport.localDeviceName,
            updatedAtMillis = clock.now().toEpochMilliseconds(),
        )
        runCatching { session.sendMessage(msg) }
    }

    private suspend fun onSpacesTreeChanged(tree: SpacesTree) {
        val lanBranches = tree.spaces.filter { it.space.isLanSpace && it.space.deletedAt == null }
        val freshSpaces = mutableMapOf<String, SpaceEntity>()
        val metaTsByRoomUuid = mutableMapOf<String, Long>()

        for (branch in lanBranches) {
            val roomUuid = branch.space.uuid
            val pending = roomMutexFor(roomUuid).withLock {
                val space = spaceDao.spaceByUuid(roomUuid)?.takeIf { it.deletedAt == null && it.isLanSpace }
                    ?: return@withLock null
                val delta = buildDeltaLocked(space)
                val updatedSpace = spaceDao.spaceById(space.id) ?: space
                freshSpaces[roomUuid] = updatedSpace
                metaTsByRoomUuid[roomUuid] = maxOf(
                    updatedSpace.updatedInstant.toEpochMilliseconds(),
                    delta.roomMetaUpdatedAtMillis,
                )
                val sessions = roomSessions(roomUuid)
                if (sessions.isEmpty()) return@withLock null
                val hash = structureFingerprint(delta)
                if (lastStructureHashByRoomUuid[roomUuid] == hash) return@withLock null
                lastStructureHashByRoomUuid[roomUuid] = hash
                Triple(delta, hash, sessions)
            }
            if (pending != null) {
                val (deltaToSend, sentHash, sessions) = pending
                val bytes = encodeLanMessage(deltaToSend)
                var deliveredCount = 0
                for (s in sessions) {
                    if (sendFrameOrDisconnect(s, bytes)) {
                        deliveredCount++
                    }
                }
                if (deliveredCount == 0) {
                    roomMutexFor(roomUuid).withLock {
                        if (lastStructureHashByRoomUuid[roomUuid] == sentHash) {
                            lastStructureHashByRoomUuid.remove(roomUuid)
                        }
                    }
                }
            }
        }

        val announcements = announcementsOf(lanBranches.map { freshSpaces[it.space.uuid] ?: it.space }, metaTsByRoomUuid)
        val changedList = announcements != cachedAnnouncements
        cachedAnnouncements = announcements
        if (changedList) {
            transport.notifyRoomsChanged()
        }
    }

    private suspend fun applyNoteContentPatch(patch: LanMessage.NoteContentPatch, senderSession: PeerSession) {
        val mutex = roomMutexFor(patch.roomUuid)
        var missingAttachments: Set<String> = emptySet()
        var requestSnapshot = false
        var broadcastMergedNoteId: Long? = null
        mutex.withLock {
            val space = spaceDao.spaceByUuid(patch.roomUuid)?.takeIf { it.deletedAt == null && it.isLanSpace }
                ?: return@withLock
            val senderName = patch.senderDeviceName?.takeIf { it.isNotBlank() } ?: senderSession.peerDeviceName
            val existing = sealedDao.noteByUuid(patch.noteUuid)?.takeIf {
                it.deletedAt == null && it.holdsItsText && !it.waitsForSeal
            }
            if (existing == null) {
                val now = clock.now().toEpochMilliseconds()
                val lastReq = lastSnapshotRequestAtByRoom[patch.roomUuid] ?: 0L
                if (now - lastReq >= SNAPSHOT_REQUEST_COOLDOWN_MS) {
                    lastSnapshotRequestAtByRoom[patch.roomUuid] = now
                    requestSnapshot = true
                }
                if (patch.cursorStart != null && patch.cursorEnd != null) {
                    upsertRemoteCursor(
                        LanRemoteCursor(
                            deviceId = patch.senderDeviceId,
                            deviceName = senderName,
                            roomUuid = patch.roomUuid,
                            noteUuid = patch.noteUuid,
                            selectionStart = patch.cursorStart.coerceAtLeast(0),
                            selectionEnd = patch.cursorEnd.coerceAtLeast(0),
                            colorIndex = lanPeerColorIndex(patch.senderDeviceId),
                            updatedAtMillis = patch.updatedAtMillis,
                        )
                    )
                }
                return@withLock
            }
            if (resolveNoteSpaceId(existing) != space.id) return@withLock
            observeRoomTimestampLocked(patch.roomUuid, patch.updatedAtMillis)

            val recentByMd5 = recentContentByNoteUuid[patch.noteUuid]
            val cachedBase = lastSyncedContentByNoteUuid[patch.noteUuid]
            val preResolvedBase = when {
                recentByMd5 != null && patch.baseContentMd5 in recentByMd5 -> recentByMd5[patch.baseContentMd5]
                cachedBase != null && md5Hex(cachedBase) == patch.baseContentMd5 -> cachedBase
                md5Hex(existing.content) == patch.baseContentMd5 -> existing.content
                else -> null
            }
            val openUpdatedMs = maxOf(
                existing.updatedInstant.toEpochMilliseconds(),
                noteRepository.noteEditorSession.lastLocalEditMillis,
            )

            val mergeResult = noteRepository.noteEditorSession.applyLiveRemoteMerge(
                noteId = existing.id,
                markSaved = false,
            ) { currentText ->
                val currentMd5 = md5Hex(currentText)
                val patchMd5 = md5Hex(patch.content)
                if (currentMd5 == patchMd5) {
                    currentText
                } else {
                    val baseText = preResolvedBase ?: if (currentMd5 == patch.baseContentMd5) currentText else null
                    mergeLanNoteText(
                        base = baseText,
                        mine = currentText,
                        theirs = patch.content,
                        mineUpdatedAt = openUpdatedMs,
                        theirsUpdatedAt = patch.updatedAtMillis,
                        myDeviceId = transport.localDeviceId,
                        theirDeviceId = patch.senderDeviceId,
                    )
                }
            }

            when (mergeResult) {
                is LiveRemoteMergeResult.Applied -> {
                    val mergedText = mergeResult.mergedText
                    val mergedTitle = if (
                        patch.title.isNotBlank() &&
                        patch.title != existing.title &&
                        (md5Hex(mergeResult.previousText) == patch.baseContentMd5 || patch.updatedAtMillis > openUpdatedMs)
                    ) {
                        patch.title
                    } else {
                        existing.title
                    }
                    recordRecentContentLocked(patch.noteUuid, mergeResult.previousText)
                    recordRecentContentLocked(patch.noteUuid, patch.content)
                    recordRecentContentLocked(patch.noteUuid, mergedText)
                    val hasBase = preResolvedBase != null || md5Hex(mergeResult.previousText) == patch.baseContentMd5
                    if (!hasBase && mergedText == patch.content) keepReplacedTextLocked(existing, mergeResult.previousText)
                    if (mergedText == patch.content) {
                        lastSyncedMd5ByNoteUuid[patch.noteUuid] = md5Hex(mergedText)
                        lastSyncedContentByNoteUuid[patch.noteUuid] = mergedText
                    } else {
                        lastSyncedMd5ByNoteUuid[patch.noteUuid] = md5Hex(patch.content)
                        lastSyncedContentByNoteUuid[patch.noteUuid] = patch.content
                        broadcastMergedNoteId = existing.id
                    }
                    shiftRemoteCursorsForNote(
                        roomUuid = patch.roomUuid,
                        noteUuid = patch.noteUuid,
                        oldText = mergeResult.previousText,
                        newText = mergedText,
                        excludeDeviceId = patch.senderDeviceId,
                    )
                    showPatchCursor(patch, senderName, mergedText)
                    val updatedAt = maxOf(clock.now().toEpochMilliseconds(), patch.updatedAtMillis)
                    if (mergedTitle != existing.title) {
                        persistRemoteNoteNow(existing.id, patch.noteUuid, mergedTitle, mergedText, updatedAt)
                    } else {
                        schedulePersistRemoteNote(existing.id, patch.noteUuid, mergedTitle, mergedText, updatedAt)
                    }
                    missingAttachments = attachmentNamesOf(mergedText)
                }

                is LiveRemoteMergeResult.Unchanged -> {
                    val text = mergeResult.text
                    recordRecentContentLocked(patch.noteUuid, patch.content)
                    recordRecentContentLocked(patch.noteUuid, text)
                    lastSyncedMd5ByNoteUuid[patch.noteUuid] = md5Hex(text)
                    lastSyncedContentByNoteUuid[patch.noteUuid] = text
                    showPatchCursor(patch, senderName, text)
                    if (patch.title.isNotBlank() && patch.title != existing.title && patch.updatedAtMillis > openUpdatedMs) {
                        val updatedAt = maxOf(clock.now().toEpochMilliseconds(), patch.updatedAtMillis)
                        persistRemoteNoteNow(existing.id, patch.noteUuid, patch.title, text, updatedAt)
                    }
                    missingAttachments = attachmentNamesOf(text)
                }

                LiveRemoteMergeResult.NotOpen -> {
                    val currentText = existing.content
                    val currentMd5 = md5Hex(currentText)
                    val patchMd5 = md5Hex(patch.content)
                    val localUpdatedMs = existing.updatedInstant.toEpochMilliseconds()
                    val mergedContent = if (currentMd5 == patchMd5) {
                        currentText
                    } else {
                        val baseText = preResolvedBase ?: if (currentMd5 == patch.baseContentMd5) currentText else null
                        mergeLanNoteText(
                            base = baseText,
                            mine = currentText,
                            theirs = patch.content,
                            mineUpdatedAt = localUpdatedMs,
                            theirsUpdatedAt = patch.updatedAtMillis,
                            myDeviceId = transport.localDeviceId,
                            theirDeviceId = patch.senderDeviceId,
                        )
                    }
                    val mergedTitle = if (
                        patch.title.isNotBlank() &&
                        patch.title != existing.title &&
                        (patch.baseContentMd5 == currentMd5 || patch.updatedAtMillis > localUpdatedMs)
                    ) {
                        patch.title
                    } else {
                        existing.title
                    }
                    recordRecentContentLocked(patch.noteUuid, patch.content)
                    recordRecentContentLocked(patch.noteUuid, mergedContent)
                    lastSyncedMd5ByNoteUuid[patch.noteUuid] = md5Hex(mergedContent)
                    lastSyncedContentByNoteUuid[patch.noteUuid] = mergedContent
                    showPatchCursor(patch, senderName, mergedContent)
                    val hasBase = preResolvedBase != null || currentMd5 == patch.baseContentMd5
                    if (!hasBase && mergedContent != currentText) keepReplacedTextLocked(existing, currentText)
                    if (mergedContent != existing.content || mergedTitle != existing.title) {
                        persistRemoteNoteNow(
                            noteId = existing.id,
                            noteUuid = patch.noteUuid,
                            title = mergedTitle,
                            content = mergedContent,
                            updatedAt = maxOf(clock.now().toEpochMilliseconds(), patch.updatedAtMillis),
                        )
                    }
                    missingAttachments = attachmentNamesOf(mergedContent)
                }
            }
        }
        broadcastMergedNoteId?.let { localEditSignal?.trySend(it) }
        if (requestSnapshot) {
            runCatching { senderSession.sendMessage(LanMessage.SnapshotRequest(patch.roomUuid)) }
        }
        requestMissingAttachments(patch.roomUuid, missingAttachments, preferredSession = senderSession)
    }

    // The sender's cursor, its offsets in the patch's text moved to those of the text shown here
    private fun showPatchCursor(patch: LanMessage.NoteContentPatch, senderName: String, shownText: String) {
        if (patch.cursorStart == null || patch.cursorEnd == null) return
        upsertRemoteCursor(
            LanRemoteCursor(
                deviceId = patch.senderDeviceId,
                deviceName = senderName,
                roomUuid = patch.roomUuid,
                noteUuid = patch.noteUuid,
                selectionStart = mapOffsetAcrossDiff(patch.content, shownText, patch.cursorStart),
                selectionEnd = mapOffsetAcrossDiff(patch.content, shownText, patch.cursorEnd),
                colorIndex = lanPeerColorIndex(patch.senderDeviceId),
                updatedAtMillis = patch.updatedAtMillis,
            )
        )
    }

    private suspend fun applyRemoteCursorUpdate(msg: LanMessage.NoteCursorUpdate, session: PeerSession) {
        val noteUuid = msg.noteUuid
        if (noteUuid == null) {
            removeRemoteCursor(msg.roomUuid, msg.senderDeviceId)
            return
        }
        val currentText = currentTextForNoteUuid(noteUuid)
        val rawStart = msg.selectionStart.coerceAtLeast(0)
        val rawEnd = msg.selectionEnd.coerceAtLeast(0)
        val (mappedStart, mappedEnd) = if (currentText != null) {
            if (msg.contentMd5.isNotBlank() && md5Hex(currentText) == msg.contentMd5) {
                rawStart.coerceIn(0, currentText.length) to rawEnd.coerceIn(0, currentText.length)
            } else {
                val base = lastSyncedContentByNoteUuid[noteUuid]
                if (base != null && md5Hex(base) == msg.contentMd5) {
                    mapOffsetAcrossDiff(base, currentText, rawStart) to mapOffsetAcrossDiff(base, currentText, rawEnd)
                } else {
                    rawStart.coerceIn(0, currentText.length) to rawEnd.coerceIn(0, currentText.length)
                }
            }
        } else {
            rawStart to rawEnd
        }
        upsertRemoteCursor(
            LanRemoteCursor(
                deviceId = msg.senderDeviceId,
                deviceName = msg.senderDeviceName.ifBlank { session.peerDeviceName },
                roomUuid = msg.roomUuid,
                noteUuid = noteUuid,
                selectionStart = mappedStart,
                selectionEnd = mappedEnd,
                colorIndex = lanPeerColorIndex(msg.senderDeviceId),
                updatedAtMillis = msg.updatedAtMillis.takeIf { it > 0L } ?: clock.now().toEpochMilliseconds(),
            )
        )
    }

    private suspend fun currentTextForNoteUuid(noteUuid: String): String? {
        val meta = cachedOpenLanNoteMeta?.takeIf { it.noteUuid == noteUuid }
        val openState = noteRepository.noteEditorSession.editorStateFlow.value
        if (meta != null && openState.noteId == meta.noteId) {
            val raw = openState.textFieldValue.text
            return if (hasPendingImports(raw)) stripPendingImportEmbeds(raw) else raw
        }
        return lastSyncedContentByNoteUuid[noteUuid] ?: sealedDao.noteByUuid(noteUuid)?.takeIf { it.holdsItsText }?.content
    }

    private fun upsertRemoteCursor(cursor: LanRemoteCursor) {
        remoteCursorsByKey.update { map ->
            map + ((cursor.roomUuid to cursor.deviceId) to cursor)
        }
        remoteCursorsState.value = remoteCursorsByKey.value.values.toList()
    }

    private fun removeRemoteCursor(roomUuid: String, deviceId: String) {
        remoteCursorsByKey.update { map ->
            val key = roomUuid to deviceId
            if (key !in map) map else map - key
        }
        remoteCursorsState.value = remoteCursorsByKey.value.values.toList()
    }

    private fun removeRemoteCursorsForRoom(roomUuid: String) {
        remoteCursorsByKey.update { map ->
            if (map.keys.none { it.first == roomUuid }) map else map.filterKeys { it.first != roomUuid }
        }
        remoteCursorsState.value = remoteCursorsByKey.value.values.toList()
    }

    private fun clearAllRemoteCursors() {
        remoteCursorsByKey.value = emptyMap()
        remoteCursorsState.value = emptyList()
    }

    private fun shiftRemoteCursorsForNote(
        roomUuid: String,
        noteUuid: String,
        oldText: String,
        newText: String,
        excludeDeviceId: String? = null,
    ) {
        if (oldText == newText) return
        val span = diffEditSpan(oldText, newText) ?: return
        var changed = false
        remoteCursorsByKey.update { map ->
            val updated = map.toMutableMap()
            for ((key, cursor) in map) {
                if (cursor.roomUuid == roomUuid && cursor.noteUuid == noteUuid && cursor.deviceId != excludeDeviceId) {
                    val s = mapOffsetThroughSpan(span, cursor.selectionStart, newText.length)
                    val e = mapOffsetThroughSpan(span, cursor.selectionEnd, newText.length)
                    if (s != cursor.selectionStart || e != cursor.selectionEnd) {
                        updated[key] = cursor.copy(selectionStart = s, selectionEnd = e)
                        changed = true
                    }
                }
            }
            if (changed) updated else map
        }
        if (changed) {
            remoteCursorsState.value = remoteCursorsByKey.value.values.toList()
        }
    }

    private suspend fun schedulePersistRemoteNote(
        noteId: Long,
        noteUuid: String,
        title: String,
        content: String,
        updatedAt: Long,
    ) {
        persistMutex.withLock {
            pendingRemotePersists.remove(noteUuid)?.job?.cancel()
            val job = scope.launch {
                delay(REMOTE_DB_PERSIST_DEBOUNCE_MS)
                val toWrite = persistMutex.withLock {
                    pendingRemotePersists[noteUuid]?.takeIf { it.content == content && it.title == title }?.also {
                        pendingRemotePersists.remove(noteUuid)
                    }
                } ?: return@launch
                writeRemoteNoteToDb(toWrite.noteId, toWrite.title, toWrite.content, toWrite.updatedAt)
            }
            pendingRemotePersists[noteUuid] = PendingRemotePersist(noteId, noteUuid, title, content, updatedAt, job)
        }
    }

    private suspend fun persistRemoteNoteNow(
        noteId: Long,
        noteUuid: String,
        title: String,
        content: String,
        updatedAt: Long,
    ) {
        persistMutex.withLock {
            pendingRemotePersists.remove(noteUuid)?.job?.cancel()
        }
        writeRemoteNoteToDb(noteId, title, content, updatedAt)
    }

    private suspend fun flushAllPendingRemotePersists() {
        val pending = persistMutex.withLock {
            val list = pendingRemotePersists.values.toList()
            pendingRemotePersists.clear()
            list.forEach { it.job.cancel() }
            list
        }
        for (item in pending) {
            runCatching { writeRemoteNoteToDb(item.noteId, item.title, item.content, item.updatedAt) }
        }
    }

    private suspend fun writeRemoteNoteToDb(noteId: Long, title: String, content: String, updatedAt: Long) {
        noteRepository.noteEditorSession.holdForDrive {
            val existing = sharedDao.noteById(noteId)?.takeIf { it.deletedAt == null && it.holdsItsText && !it.waitsForSeal } ?: return@holdForDrive
            val existingUpdatedMs = existing.updatedInstant.toEpochMilliseconds()
            val finalContent = if (existing.content != content && existingUpdatedMs > updatedAt) {
                mergeLanNoteText(
                    base = null,
                    mine = existing.content,
                    theirs = content,
                    mineUpdatedAt = existingUpdatedMs,
                    theirsUpdatedAt = updatedAt,
                    myDeviceId = transport.localDeviceId,
                    theirDeviceId = "remote",
                )
            } else {
                content
            }
            val finalTitle = if (existing.title != title && existingUpdatedMs > updatedAt) existing.title else title
            if (existing.content != finalContent || existing.title != finalTitle) {
                sharedDao.updateNoteFromShared(
                    id = existing.id,
                    title = finalTitle,
                    content = finalContent,
                    folderId = existing.folderId,
                    containerId = existing.containerId,
                    position = existing.position,
                    deletedAt = null,
                    updatedAt = maxOf(updatedAt, existingUpdatedMs),
                )
            }
            val openState = noteRepository.noteEditorSession.editorStateFlow.value
            if (openState.noteId == existing.id && openState.textFieldValue.text == finalContent) {
                noteRepository.noteEditorSession.markOpenNoteSaved(existing.id, finalContent)
            }
        }
    }

    private suspend fun applySnapshotOrDelta(
        roomUuid: String,
        roomName: String,
        accentColor: String?,
        containers: List<LanContainerDto>,
        folders: List<LanFolderDto>,
        notes: List<LanNoteDto>,
        deleted: List<LanDeletedDto>,
        senderSession: PeerSession,
        roomMetaUpdatedAtMillis: Long = 0L,
        isSnapshot: Boolean = false,
    ) {
        val mutex = roomMutexFor(roomUuid)
        var keptOpenNoteId: Long? = null
        val keptPatchesToSend = mutableListOf<LanMessage.NoteContentPatch>()
        val missingAttachments = linkedSetOf<String>()
        var spaceMetaChanged = false
        var replyDeltaToSender: LanMessage.SpaceStructureDelta? = null
        var relayDeltaToOthers: LanMessage.SpaceStructureDelta? = null
        mutex.withLock {
            val space = spaceDao.spaceByUuid(roomUuid)?.takeIf { it.deletedAt == null && it.isLanSpace } ?: return@withLock
            val now = clock.now().toEpochMilliseconds()
            val prevSynced = lastSyncedStructureByRoom[roomUuid]
            val isInitialJoin = pendingInitialJoinRoomUuids.remove(roomUuid)
            observeRoomTimestampLocked(roomUuid, roomMetaUpdatedAtMillis)
            val localMetaTs = maxOf(
                space.updatedInstant.toEpochMilliseconds(),
                prevSynced?.roomMetaLogicalTs ?: 0L,
            )
            val remoteMetaWins = (isInitialJoin && roomMetaUpdatedAtMillis >= localMetaTs) || if (roomMetaUpdatedAtMillis > 0L) {
                isRemoteNewer(roomMetaUpdatedAtMillis, localMetaTs, senderSession.peerDeviceId)
            } else {
                prevSynced == null
            }
            val targetAccent = AccentColor.fromWire(accentColor)
            val accentCanApply = (accentColor == null && roomMetaUpdatedAtMillis > 0L) || targetAccent != null
            var anyLocalWon = false
            var replyableLocalWon = false
            var remoteStructureApplied = false

            if (remoteMetaWins) {
                val effectiveTs = roomMetaUpdatedAtMillis.takeIf { it > 0L } ?: now
                if (roomName.isNotBlank() && roomName != space.name) {
                    spaceDao.rename(space.id, roomName, effectiveTs)
                    spaceMetaChanged = true
                }
                if (accentCanApply && space.accentColor != targetAccent) {
                    spaceDao.setAccentColor(space.id, targetAccent, effectiveTs)
                    spaceMetaChanged = true
                }
                if (!spaceMetaChanged && effectiveTs > space.updatedInstant.toEpochMilliseconds()) {
                    spaceDao.advanceUpdatedInstant(space.id, effectiveTs)
                }
            } else if (
                (roomName.isNotBlank() && roomName != space.name) ||
                (accentCanApply && targetAccent != space.accentColor)
            ) {
                anyLocalWon = true
                replyableLocalWon = true
            }

            val deletedByKey = deleted.associateBy { it.kind to it.uuid }
            val departures = roomDepartureTombstones.getOrPut(roomUuid) { mutableMapOf() }
            val remoteTsByKey = mutableMapOf<Pair<String, String>, Long>()
            val containerIdByUuid = mutableMapOf<String, Long>()
            val folderIdByUuid = mutableMapOf<String, Long>()
            // holdForDrive first saves the open note, which dates its row now: its text is only as
            // recent as its last edit, the date the peer was sent
            val unsavedOpenNoteId = noteRepository.noteEditorSession.editorStateFlow.value
                .takeIf { isSnapshot && it.textFieldValue.text != it.savedText }?.noteId

            noteRepository.noteEditorSession.holdForDrive {
                for (dto in containers) {
                    observeRoomTimestampLocked(roomUuid, dto.updatedAtMillis)
                    val tomb = deletedByKey["container" to dto.uuid]
                    if (tomb != null && tomb.deletedAtMillis >= dto.updatedAtMillis) continue
                    val localDep = departures["container" to dto.uuid]
                    if (localDep != null && localDep >= dto.updatedAtMillis) {
                        anyLocalWon = true
                        replyableLocalWon = true
                        continue
                    }
                    val color = ContainerColor.fromWire(dto.color)
                    val existing = sealedDao.containerByUuid(dto.uuid)
                    val localId = if (existing != null) {
                        if (existing.spaceId != null && existing.spaceId != space.id) {
                            anyLocalWon = true
                            continue
                        }
                        val localTs = maxOf(
                            existing.updatedInstant.toEpochMilliseconds(),
                            existing.deletedAt?.toEpochMilliseconds() ?: 0L,
                            prevSynced?.containers?.get(dto.uuid)?.logicalTs ?: 0L,
                        )
                        val remoteWins = isRemoteNewer(dto.updatedAtMillis, localTs, senderSession.peerDeviceId)
                        if (existing.deletedAt != null && !remoteWins) {
                            anyLocalWon = true
                            if (!existing.isEncrypted) replyableLocalWon = true
                            continue
                        }
                        val differsLocally = existing.deletedAt != null ||
                            existing.name != dto.name ||
                            existing.color != color ||
                            existing.position != dto.position
                        if (differsLocally) {
                            if (!existing.isEncrypted && remoteWins) {
                                sharedDao.updateContainerFromLan(
                                    id = existing.id,
                                    name = dto.name,
                                    color = color,
                                    position = dto.position,
                                    deletedAt = null,
                                    updatedAt = dto.updatedAtMillis,
                                )
                                departures.remove("container" to dto.uuid)
                                remoteTsByKey["container" to dto.uuid] = dto.updatedAtMillis
                                remoteStructureApplied = true
                            } else if (!remoteWins) {
                                anyLocalWon = true
                                if (!existing.isEncrypted) replyableLocalWon = true
                            }
                        }
                        existing.id
                    } else {
                        departures.remove("container" to dto.uuid)
                        remoteTsByKey["container" to dto.uuid] = dto.updatedAtMillis
                        remoteStructureApplied = true
                        containerDao.insert(
                            ContainerEntity(
                                name = dto.name,
                                color = color,
                                position = dto.position,
                                spaceId = space.id,
                                isEncrypted = false,
                                uuid = dto.uuid,
                                creationInstant = Instant.fromEpochMilliseconds(dto.updatedAtMillis.coerceAtLeast(1L)),
                                updatedInstant = Instant.fromEpochMilliseconds(dto.updatedAtMillis.coerceAtLeast(1L)),
                            )
                        )
                    }
                    containerIdByUuid[dto.uuid] = localId
                }

                for (dto in folders) {
                    observeRoomTimestampLocked(roomUuid, dto.updatedAtMillis)
                    val tomb = deletedByKey["folder" to dto.uuid]
                    if (tomb != null && tomb.deletedAtMillis >= dto.updatedAtMillis) continue
                    val localDep = departures["folder" to dto.uuid]
                    if (localDep != null && localDep >= dto.updatedAtMillis) {
                        anyLocalWon = true
                        replyableLocalWon = true
                        continue
                    }
                    val targetContainerId = dto.containerUuid?.let { uuid ->
                        containerIdByUuid[uuid]
                            ?: sealedDao.containerByUuid(uuid)?.takeIf { it.spaceId == space.id }?.id
                    }
                    if (dto.containerUuid != null && targetContainerId == null) continue
                    val targetSpaceId = if (targetContainerId == null) space.id else null
                    val existing = sealedDao.folderByUuid(dto.uuid)
                    val localId = if (existing != null) {
                        val existingSpaceId = resolveFolderSpaceId(existing)
                        if (existingSpaceId != null && existingSpaceId != space.id) {
                            anyLocalWon = true
                            continue
                        }
                        val localTs = maxOf(
                            existing.updatedInstant.toEpochMilliseconds(),
                            existing.deletedAt?.toEpochMilliseconds() ?: 0L,
                            prevSynced?.folders?.get(dto.uuid)?.logicalTs ?: 0L,
                        )
                        val remoteWins = isRemoteNewer(dto.updatedAtMillis, localTs, senderSession.peerDeviceId)
                        if (existing.deletedAt != null && !remoteWins) {
                            anyLocalWon = true
                            if (existing.sealedHead == null && !existing.waitsForSeal) replyableLocalWon = true
                            continue
                        }
                        val differsLocally = existing.deletedAt != null ||
                            existing.name != dto.name ||
                            existing.containerId != targetContainerId ||
                            existing.spaceId != targetSpaceId ||
                            existing.position != dto.position
                        if (differsLocally) {
                            if (existing.sealedHead == null && !existing.waitsForSeal && remoteWins) {
                                sharedDao.updateFolderFromLan(
                                    id = existing.id,
                                    name = dto.name,
                                    containerId = targetContainerId,
                                    spaceId = targetSpaceId,
                                    position = dto.position,
                                    deletedAt = null,
                                    updatedAt = dto.updatedAtMillis,
                                )
                                departures.remove("folder" to dto.uuid)
                                remoteTsByKey["folder" to dto.uuid] = dto.updatedAtMillis
                                remoteStructureApplied = true
                            } else if (!remoteWins) {
                                anyLocalWon = true
                                if (existing.sealedHead == null && !existing.waitsForSeal) replyableLocalWon = true
                            }
                        }
                        existing.id
                    } else {
                        departures.remove("folder" to dto.uuid)
                        remoteTsByKey["folder" to dto.uuid] = dto.updatedAtMillis
                        remoteStructureApplied = true
                        folderDao.upsert(
                            FolderEntity(
                                name = dto.name,
                                containerId = targetContainerId,
                                spaceId = targetSpaceId,
                                position = dto.position,
                                uuid = dto.uuid,
                                creationInstant = Instant.fromEpochMilliseconds(dto.updatedAtMillis.coerceAtLeast(1L)),
                                updatedInstant = Instant.fromEpochMilliseconds(dto.updatedAtMillis.coerceAtLeast(1L)),
                            )
                        )
                    }
                    folderIdByUuid[dto.uuid] = localId
                }

                for (dto in notes) {
                    observeRoomTimestampLocked(roomUuid, dto.updatedAtMillis)
                    val tomb = deletedByKey["note" to dto.uuid]
                    if (tomb != null && tomb.deletedAtMillis >= dto.updatedAtMillis) continue
                    val localDep = departures["note" to dto.uuid]
                    if (localDep != null && localDep >= dto.updatedAtMillis) {
                        anyLocalWon = true
                        replyableLocalWon = true
                        continue
                    }
                    val targetFolderId = dto.folderUuid?.let { uuid ->
                        folderIdByUuid[uuid]
                            ?: sealedDao.folderByUuid(uuid)?.takeIf { resolveFolderSpaceId(it) == space.id }?.id
                    }
                    val targetContainerId = if (targetFolderId != null) null else dto.containerUuid?.let { uuid ->
                        containerIdByUuid[uuid]
                            ?: sealedDao.containerByUuid(uuid)?.takeIf { it.spaceId == space.id }?.id
                    }
                    if (targetFolderId == null && targetContainerId == null) continue

                    val existing = sealedDao.noteByUuid(dto.uuid)
                    if (existing != null) {
                        val existingSpaceId = resolveNoteSpaceId(existing)
                        if (existingSpaceId != null && existingSpaceId != space.id) {
                            anyLocalWon = true
                            continue
                        }
                        if (!existing.holdsItsText || existing.waitsForSeal) continue
                        val openId = noteRepository.noteEditorSession.openNoteId
                        val localUpdatedMs = if (openId == existing.id && unsavedOpenNoteId == existing.id) {
                            noteRepository.noteEditorSession.lastLocalEditMillis
                        } else if (openId == existing.id) {
                            maxOf(existing.updatedInstant.toEpochMilliseconds(), noteRepository.noteEditorSession.lastLocalEditMillis)
                        } else {
                            existing.updatedInstant.toEpochMilliseconds()
                        }
                        val localStructuralTs = maxOf(
                            localUpdatedMs,
                            existing.deletedAt?.toEpochMilliseconds() ?: 0L,
                            prevSynced?.notes?.get(dto.uuid)?.logicalTs ?: 0L,
                        )
                        val remoteStructuralWins = isRemoteNewer(dto.updatedAtMillis, localStructuralTs, senderSession.peerDeviceId)
                        if (existing.deletedAt != null && !remoteStructuralWins) {
                            anyLocalWon = true
                            replyableLocalWon = true
                            continue
                        }
                        val base = lastSyncedContentByNoteUuid[dto.uuid]
                        fun mergeWith(currentText: String) = mergeIncomingNoteLocked(
                            existing = existing,
                            dto = dto,
                            currentText = currentText,
                            base = base,
                            localUpdatedMs = localUpdatedMs,
                            localStructuralTs = localStructuralTs,
                            remoteStructuralWins = remoteStructuralWins,
                            peerDeviceId = senderSession.peerDeviceId,
                            isSnapshot = isSnapshot,
                        )
                        var previousText = existing.content
                        var resolved = MergedIncomingNote(existing.content, existing.title)
                        if (openId == existing.id) {
                            var captured = resolved
                            val res = noteRepository.noteEditorSession.applyLiveRemoteMerge(
                                noteId = existing.id,
                                markSaved = true,
                            ) { currentText -> mergeWith(currentText).also { captured = it }.text }
                            when (res) {
                                is LiveRemoteMergeResult.Applied -> {
                                    previousText = res.previousText
                                    resolved = captured
                                    shiftRemoteCursorsForNote(roomUuid, dto.uuid, res.previousText, res.mergedText)
                                }
                                is LiveRemoteMergeResult.Unchanged -> {
                                    previousText = res.text
                                    resolved = captured
                                }
                                LiveRemoteMergeResult.NotOpen -> Unit
                            }
                        } else {
                            resolved = mergeWith(existing.content)
                        }
                        val resolvedText = resolved.text
                        val resolvedTitle = resolved.title
                        val resolvedFolderId = if (existing.deletedAt != null || remoteStructuralWins) targetFolderId else existing.folderId
                        val resolvedContainerId = if (existing.deletedAt != null || remoteStructuralWins) targetContainerId else existing.containerId
                        val resolvedPosition = if (existing.deletedAt != null || remoteStructuralWins) dto.position else existing.position
                        if (!remoteStructuralWins && (
                                existing.folderId != targetFolderId ||
                                    existing.containerId != targetContainerId ||
                                    existing.position != dto.position ||
                                    existing.title != dto.title
                                )
                        ) {
                            anyLocalWon = true
                            replyableLocalWon = true
                        }
                        recordRecentContentLocked(dto.uuid, previousText)
                        recordRecentContentLocked(dto.uuid, dto.content)
                        recordRecentContentLocked(dto.uuid, resolvedText)
                        if (resolved.dropsLocalText) keepReplacedTextLocked(existing, previousText)
                        // The text the peer holds, even when another one was kept here
                        lastSyncedMd5ByNoteUuid[dto.uuid] = md5Hex(dto.content)
                        lastSyncedContentByNoteUuid[dto.uuid] = dto.content
                        if (resolved.isAheadOfPeer && !hasPendingImports(resolvedText)) {
                            if (openId == existing.id) {
                                keptOpenNoteId = existing.id
                            } else {
                                keptPatchesToSend += LanMessage.NoteContentPatch(
                                    roomUuid = roomUuid,
                                    noteUuid = dto.uuid,
                                    title = resolvedTitle,
                                    content = resolvedText,
                                    baseContentMd5 = md5Hex(dto.content),
                                    updatedAtMillis = maxOf(localStructuralTs, dto.updatedAtMillis),
                                    senderDeviceId = transport.localDeviceId,
                                    senderDeviceName = transport.localDeviceName,
                                )
                            }
                        }
                        val needsDbUpdate = resolvedText != existing.content ||
                            resolvedTitle != existing.title ||
                            existing.folderId != resolvedFolderId ||
                            existing.containerId != resolvedContainerId ||
                            existing.position != resolvedPosition ||
                            existing.deletedAt != null
                        if (needsDbUpdate) {
                            persistMutex.withLock { pendingRemotePersists.remove(dto.uuid)?.job?.cancel() }
                            sharedDao.updateNoteFromShared(
                                id = existing.id,
                                title = resolvedTitle,
                                content = resolvedText,
                                folderId = resolvedFolderId,
                                containerId = resolvedContainerId,
                                position = resolvedPosition,
                                deletedAt = null,
                                updatedAt = maxOf(existing.updatedInstant.toEpochMilliseconds(), localStructuralTs, dto.updatedAtMillis),
                            )
                            remoteStructureApplied = true
                        }
                        if (existing.deletedAt != null || remoteStructuralWins) {
                            departures.remove("note" to dto.uuid)
                            remoteTsByKey["note" to dto.uuid] = dto.updatedAtMillis
                        }
                        missingAttachments += attachmentNamesOf(resolvedText)
                    } else {
                        departures.remove("note" to dto.uuid)
                        remoteTsByKey["note" to dto.uuid] = dto.updatedAtMillis
                        remoteStructureApplied = true
                        recordRecentContentLocked(dto.uuid, dto.content)
                        lastSyncedMd5ByNoteUuid[dto.uuid] = md5Hex(dto.content)
                        lastSyncedContentByNoteUuid[dto.uuid] = dto.content
                        noteDao.upsert(
                            NoteEntity(
                                folderId = targetFolderId,
                                containerId = targetContainerId,
                                title = dto.title,
                                content = dto.content,
                                position = dto.position,
                                uuid = dto.uuid,
                                creationInstant = Instant.fromEpochMilliseconds(dto.updatedAtMillis.coerceAtLeast(1L)),
                                updatedInstant = Instant.fromEpochMilliseconds(dto.updatedAtMillis.coerceAtLeast(1L)),
                            )
                        )
                        missingAttachments += attachmentNamesOf(dto.content)
                    }
                }

                for (tomb in deleted) {
                    observeRoomTimestampLocked(roomUuid, tomb.deletedAtMillis)
                    when (tomb.kind) {
                        "note" -> {
                            val existing = sealedDao.noteByUuid(tomb.uuid)
                            if (existing == null) {
                                departures["note" to tomb.uuid] = maxOf(departures["note" to tomb.uuid] ?: 0L, tomb.deletedAtMillis)
                                continue
                            }
                            val existingSpaceId = resolveNoteSpaceId(existing)
                            if (existingSpaceId != null && existingSpaceId != space.id) {
                                anyLocalWon = true
                                continue
                            }
                            val openEditMs = if (noteRepository.noteEditorSession.openNoteId == existing.id) {
                                noteRepository.noteEditorSession.lastLocalEditMillis
                            } else 0L
                            val localTs = maxOf(
                                existing.updatedInstant.toEpochMilliseconds(),
                                existing.deletedAt?.toEpochMilliseconds() ?: 0L,
                                openEditMs,
                                prevSynced?.notes?.get(tomb.uuid)?.logicalTs ?: 0L,
                            )
                            if (existing.deletedAt == null && isRemoteNewer(tomb.deletedAtMillis, localTs, senderSession.peerDeviceId)) {
                                trashNoteFromPeer(existing, tomb.deletedAtMillis)
                                remoteTsByKey["note" to tomb.uuid] = tomb.deletedAtMillis
                                remoteStructureApplied = true
                            } else if (existing.deletedAt == null) {
                                anyLocalWon = true
                                if (existing.holdsItsText && !existing.waitsForSeal) replyableLocalWon = true
                            }
                        }
                        "folder" -> {
                            val existing = sealedDao.folderByUuid(tomb.uuid)
                            if (existing == null) {
                                departures["folder" to tomb.uuid] = maxOf(departures["folder" to tomb.uuid] ?: 0L, tomb.deletedAtMillis)
                                continue
                            }
                            val existingSpaceId = resolveFolderSpaceId(existing)
                            if (existingSpaceId != null && existingSpaceId != space.id) {
                                anyLocalWon = true
                                continue
                            }
                            val localTs = maxOf(
                                existing.updatedInstant.toEpochMilliseconds(),
                                existing.deletedAt?.toEpochMilliseconds() ?: 0L,
                                prevSynced?.folders?.get(tomb.uuid)?.logicalTs ?: 0L,
                            )
                            if (existing.deletedAt == null && existing.sealedHead == null && isRemoteNewer(tomb.deletedAtMillis, localTs, senderSession.peerDeviceId)) {
                                sharedDao.allNotesInFolder(existing.id).forEach { n ->
                                    trashNoteFromPeer(n, tomb.deletedAtMillis)
                                    remoteTsByKey["note" to n.uuid] = tomb.deletedAtMillis
                                }
                                sharedDao.updateFolderFromLan(existing.id, existing.name, existing.containerId, existing.spaceId, existing.position, tomb.deletedAtMillis, tomb.deletedAtMillis)
                                remoteTsByKey["folder" to tomb.uuid] = tomb.deletedAtMillis
                                remoteStructureApplied = true
                            } else if (existing.deletedAt == null) {
                                anyLocalWon = true
                                if (existing.sealedHead == null && !existing.waitsForSeal) replyableLocalWon = true
                            }
                        }
                        "container" -> {
                            val existing = sealedDao.containerByUuid(tomb.uuid)
                            if (existing == null) {
                                departures["container" to tomb.uuid] = maxOf(departures["container" to tomb.uuid] ?: 0L, tomb.deletedAtMillis)
                                continue
                            }
                            if (existing.spaceId != null && existing.spaceId != space.id) {
                                anyLocalWon = true
                                continue
                            }
                            val localTs = maxOf(
                                existing.updatedInstant.toEpochMilliseconds(),
                                existing.deletedAt?.toEpochMilliseconds() ?: 0L,
                                prevSynced?.containers?.get(tomb.uuid)?.logicalTs ?: 0L,
                            )
                            if (existing.deletedAt == null && !existing.isEncrypted && isRemoteNewer(tomb.deletedAtMillis, localTs, senderSession.peerDeviceId)) {
                                sharedDao.allNotesInContainer(existing.id).forEach { n ->
                                    trashNoteFromPeer(n, tomb.deletedAtMillis)
                                    remoteTsByKey["note" to n.uuid] = tomb.deletedAtMillis
                                }
                                sharedDao.allFoldersInContainer(existing.id).forEach { f ->
                                    sharedDao.allNotesInFolder(f.id).forEach { n ->
                                        trashNoteFromPeer(n, tomb.deletedAtMillis)
                                        remoteTsByKey["note" to n.uuid] = tomb.deletedAtMillis
                                    }
                                    sharedDao.updateFolderFromLan(f.id, f.name, f.containerId, f.spaceId, f.position, tomb.deletedAtMillis, tomb.deletedAtMillis)
                                    remoteTsByKey["folder" to f.uuid] = tomb.deletedAtMillis
                                }
                                sharedDao.updateContainerFromLan(existing.id, existing.name, existing.color, existing.position, tomb.deletedAtMillis, tomb.deletedAtMillis)
                                remoteTsByKey["container" to tomb.uuid] = tomb.deletedAtMillis
                                remoteStructureApplied = true
                            } else if (existing.deletedAt == null) {
                                anyLocalWon = true
                                if (!existing.isEncrypted) replyableLocalWon = true
                            }
                        }
                    }
                }

                val refreshedSpace = spaceDao.spaceById(space.id) ?: space
                val effectiveMetaTs = if (remoteMetaWins && roomMetaUpdatedAtMillis > 0L) {
                    maxOf(localMetaTs, roomMetaUpdatedAtMillis)
                } else {
                    localMetaTs
                }
                val incomingDelta = LanMessage.SpaceStructureDelta(
                    roomUuid = roomUuid,
                    roomName = roomName,
                    accentColor = accentColor,
                    containers = containers,
                    folders = folders,
                    notes = notes,
                    deleted = deleted,
                    senderDeviceId = senderSession.peerDeviceId,
                    roomMetaUpdatedAtMillis = roomMetaUpdatedAtMillis,
                )
                val refreshedDelta = refreshSyncedSnapshotAfterApplyLocked(
                    space = refreshedSpace,
                    prevSynced = prevSynced,
                    remoteTsByKey = remoteTsByKey,
                    incomingDelta = incomingDelta,
                    metaLogicalTs = effectiveMetaTs,
                )
                val incomingHash = structureFingerprint(incomingDelta)
                val refreshedHash = structureFingerprint(refreshedDelta)
                if (!anyLocalWon && refreshedHash == incomingHash) {
                    lastStructureHashByRoomUuid[roomUuid] = refreshedHash
                }
                if (replyableLocalWon && refreshedHash != incomingHash) {
                    val replyKey = roomUuid to senderSession.peerDeviceId
                    val pair = incomingHash to refreshedHash
                    if (lastLocalWinReplyKeyByRoomAndPeer[replyKey] != pair) {
                        lastLocalWinReplyKeyByRoomAndPeer[replyKey] = pair
                        replyDeltaToSender = refreshedDelta
                    }
                }
                if (spaceMetaChanged || remoteStructureApplied) {
                    relayDeltaToOthers = refreshedDelta
                }
            }
        }
        if (spaceMetaChanged) {
            refreshCachedAnnouncements()
            transport.notifyRoomsChanged()
        }
        keptOpenNoteId?.let { localEditSignal?.trySend(it) }
        for (patch in keptPatchesToSend) sendMessageOrDisconnect(senderSession, patch)
        if (replyDeltaToSender != null) {
            sendMessageOrDisconnect(senderSession, replyDeltaToSender)
        }
        if (relayDeltaToOthers != null) {
            val others = roomSessions(roomUuid).filter { it !== senderSession }
            if (others.isNotEmpty()) {
                val frame = encodeLanMessage(relayDeltaToOthers)
                for (peerSession in others) {
                    sendFrameOrDisconnect(peerSession, frame)
                }
            }
        }
        requestMissingAttachments(roomUuid, missingAttachments, preferredSession = senderSession)
    }

    // Inside holdForDrive only
    private suspend fun trashNoteFromPeer(note: NoteEntity, deletedAtMillis: Long) {
        persistMutex.withLock { pendingRemotePersists.remove(note.uuid)?.job?.cancel() }
        val session = noteRepository.noteEditorSession
        if (session.openNoteId == note.id) session.leaveOpenNote(note.id, session.editorStateFlow.value.textFieldValue.text)
        sharedDao.updateNoteFromShared(
            id = note.id,
            title = note.title,
            content = note.content,
            folderId = note.folderId,
            containerId = note.containerId,
            position = note.position,
            deletedAt = deletedAtMillis,
            updatedAt = deletedAtMillis,
        )
    }

    private data class MergedIncomingNote(
        val text: String,
        val title: String,
        // The peer's text is the last one shared with it, or was merged with the one here: it lacks
        // what was typed here while it was away
        val isAheadOfPeer: Boolean = false,
        // The peer's text replaces one that it may never have had
        val dropsLocalText: Boolean = false,
    )

    // What a note becomes when a peer sends its whole copy of it, currentText being its text here.
    // isSnapshot: the first exchange of a connection, where the peer's copy may be an old one
    private fun mergeIncomingNoteLocked(
        existing: NoteEntity,
        dto: LanNoteDto,
        currentText: String,
        base: String?,
        localUpdatedMs: Long,
        localStructuralTs: Long,
        remoteStructuralWins: Boolean,
        peerDeviceId: String,
        isSnapshot: Boolean,
    ): MergedIncomingNote {
        val isDeleted = existing.deletedAt != null
        val takesTitle = isDeleted || remoteStructuralWins ||
            (!isSnapshot && lastSyncedMd5ByNoteUuid[dto.uuid] == md5Hex(currentText))
        val title = if (dto.title.isNotBlank() && takesTitle) dto.title else existing.title
        if (isDeleted || currentText == dto.content) return MergedIncomingNote(dto.content, title)
        // An old copy: a text this note has already moved on from, or one that is not newer than an
        // unedited text here. The base says nothing of it, mergeLanNoteText would take it
        val isSeenHere = md5Hex(dto.content) in seenMd5sByNoteUuid[dto.uuid].orEmpty()
        val isOldCopy = isSnapshot && dto.content != base && (isSeenHere || (currentText == base && !remoteStructuralWins))
        // The peer is told of a text typed since: a rename made there meanwhile gives its old text
        // the later date, and it would refuse this one for good. An unedited text here is not sent,
        // the peer may have gone back to its own on purpose
        if (isOldCopy) return MergedIncomingNote(currentText, title, isAheadOfPeer = isSeenHere && currentText != base)
        val merged = mergeLanNoteText(
            base = base,
            mine = currentText,
            theirs = dto.content,
            // The clock the snapshot's own dates follow, so that both sides decide alike
            mineUpdatedAt = if (isSnapshot) localStructuralTs else localUpdatedMs,
            theirsUpdatedAt = dto.updatedAtMillis,
            myDeviceId = transport.localDeviceId,
            theirDeviceId = peerDeviceId,
        )
        return MergedIncomingNote(
            text = merged,
            title = title,
            isAheadOfPeer = isSnapshot && base != null && currentText != base && merged != dto.content,
            dropsLocalText = merged == dto.content &&
                (base == null || (isSnapshot && currentText == base && lastSentEditMd5ByNoteUuid[dto.uuid] == md5Hex(currentText))),
        )
    }

    // A whole text about to be replaced by a peer's, with no merge: its version history gives it back.
    // It is no base either for the patches that follow, which were not made from it
    private suspend fun keepReplacedTextLocked(note: NoteEntity, text: String) {
        recentContentByNoteUuid[note.uuid]?.remove(md5Hex(text))
        if (text.isBlank()) return
        try {
            versionHistory?.recordSnapshot(
                noteUuid = note.uuid,
                title = note.title,
                content = text,
                noteUpdatedMillis = note.updatedInstant.toEpochMilliseconds(),
                savedAtMillis = clock.now().toEpochMilliseconds(),
                reason = NoteSnapshotReason.CONFLICT_MERGE,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A full disk must not stop the sync
        }
    }

    private suspend fun buildSnapshotLocked(space: SpaceEntity): LanMessage.Snapshot {
        val delta = buildDeltaLocked(space)
        return LanMessage.Snapshot(
            roomUuid = delta.roomUuid,
            roomName = delta.roomName,
            accentColor = delta.accentColor,
            containers = delta.containers,
            folders = delta.folders,
            notes = delta.notes,
            deleted = delta.deleted,
            roomMetaUpdatedAtMillis = delta.roomMetaUpdatedAtMillis,
            comicStates = delta.comicStates,
            comicActivity = delta.comicActivity,
        )
    }

    private suspend fun buildDeltaLocked(
        space: SpaceEntity,
        updateSyncedSnapshot: Boolean = true,
    ): LanMessage.SpaceStructureDelta {
        val allContainers = driveDao.allContainers().filter { it.spaceId == space.id && !it.isEncrypted }
        val containerById = allContainers.associateBy { it.id }
        val allFolders = driveDao.allFolders().filter {
            it.sealedHead == null && !it.waitsForSeal &&
                ((it.containerId == null && it.spaceId == space.id) || (it.containerId != null && it.containerId in containerById))
        }
        val folderById = allFolders.associateBy { it.id }
        val allNotes = syncableNotesOf(space, folderById.keys, containerById.keys)

        val prev = lastSyncedStructureByRoom[space.uuid]
        val departures = roomDepartureTombstones.getOrPut(space.uuid) { mutableMapOf() }

        val nextContainers = mutableMapOf<String, SyncedContainer>()
        val containerLogicalTsByUuid = mutableMapOf<String, Long>()
        for (c in allContainers) {
            val rawTs = maxOf(c.updatedInstant.toEpochMilliseconds(), c.deletedAt?.toEpochMilliseconds() ?: 0L)
            val prevC = prev?.containers?.get(c.uuid)
            val cDeletedAt = c.deletedAt?.toEpochMilliseconds()
            val wasDeparted = departures.containsKey("container" to c.uuid)
            val changed = prev != null && (
                prevC == null || wasDeparted ||
                    prevC.name != c.name || prevC.color != c.color.name ||
                    prevC.position != c.position || prevC.deletedAt != cDeletedAt
                )
            val logicalTs = if (changed) {
                nextRoomTimestampLocked(space.uuid, rawTs)
            } else {
                maxOf(rawTs, prevC?.logicalTs ?: 0L).also { observeRoomTimestampLocked(space.uuid, it) }
            }
            if (cDeletedAt == null) departures.remove("container" to c.uuid)
            nextContainers[c.uuid] = SyncedContainer(c.name, c.color.name, c.position, cDeletedAt, logicalTs)
            containerLogicalTsByUuid[c.uuid] = logicalTs
        }

        val nextFolders = mutableMapOf<String, SyncedFolder>()
        val folderLogicalTsByUuid = mutableMapOf<String, Long>()
        for (f in allFolders) {
            val rawTs = maxOf(f.updatedInstant.toEpochMilliseconds(), f.deletedAt?.toEpochMilliseconds() ?: 0L)
            val prevF = prev?.folders?.get(f.uuid)
            val fContainerUuid = f.containerId?.let { containerById[it]?.uuid }
            val fDeletedAt = f.deletedAt?.toEpochMilliseconds()
            val wasDeparted = departures.containsKey("folder" to f.uuid)
            val changed = prev != null && (
                prevF == null || wasDeparted ||
                    prevF.name != f.name || prevF.containerUuid != fContainerUuid ||
                    prevF.position != f.position || prevF.deletedAt != fDeletedAt
                )
            val logicalTs = if (changed) {
                nextRoomTimestampLocked(space.uuid, rawTs)
            } else {
                maxOf(rawTs, prevF?.logicalTs ?: 0L).also { observeRoomTimestampLocked(space.uuid, it) }
            }
            if (fDeletedAt == null) departures.remove("folder" to f.uuid)
            nextFolders[f.uuid] = SyncedFolder(f.name, fContainerUuid, f.position, fDeletedAt, logicalTs)
            folderLogicalTsByUuid[f.uuid] = logicalTs
        }

        val openState = noteRepository.noteEditorSession.editorStateFlow.value
        val nextNotes = mutableMapOf<String, SyncedNote>()
        val noteLogicalTsByUuid = mutableMapOf<String, Long>()
        for (n in allNotes) {
            val openEditMs = if (openState.noteId == n.id) noteRepository.noteEditorSession.lastLocalEditMillis else 0L
            val rawTs = maxOf(n.updatedInstant.toEpochMilliseconds(), n.deletedAt?.toEpochMilliseconds() ?: 0L, openEditMs)
            val prevN = prev?.notes?.get(n.uuid)
            val nFolderUuid = n.folderId?.let { folderById[it]?.uuid }
            val nContainerUuid = if (nFolderUuid != null) null else n.containerId?.let { containerById[it]?.uuid }
            val nDeletedAt = n.deletedAt?.toEpochMilliseconds()
            val wasDeparted = departures.containsKey("note" to n.uuid)
            val changed = prev != null && (
                prevN == null || wasDeparted ||
                    prevN.title != n.title || prevN.folderUuid != nFolderUuid ||
                    prevN.containerUuid != nContainerUuid || prevN.position != n.position ||
                    prevN.deletedAt != nDeletedAt
                )
            val logicalTs = if (changed) {
                nextRoomTimestampLocked(space.uuid, rawTs)
            } else {
                maxOf(rawTs, prevN?.logicalTs ?: 0L).also { observeRoomTimestampLocked(space.uuid, it) }
            }
            if (nDeletedAt == null) departures.remove("note" to n.uuid)
            nextNotes[n.uuid] = SyncedNote(n.title, nFolderUuid, nContainerUuid, n.position, nDeletedAt, logicalTs)
            noteLogicalTsByUuid[n.uuid] = logicalTs
        }

        prev?.containers?.keys?.forEach { uuid ->
            if (uuid !in nextContainers) {
                departures.getOrPut("container" to uuid) { nextRoomTimestampLocked(space.uuid) }
            }
        }
        prev?.folders?.keys?.forEach { uuid ->
            if (uuid !in nextFolders) {
                departures.getOrPut("folder" to uuid) { nextRoomTimestampLocked(space.uuid) }
            }
        }
        prev?.notes?.keys?.forEach { uuid ->
            if (uuid !in nextNotes) {
                departures.getOrPut("note" to uuid) { nextRoomTimestampLocked(space.uuid) }
            }
        }

        val rawMetaTs = space.updatedInstant.toEpochMilliseconds()
        val metaChanged = prev != null && (prev.roomName != space.name || prev.accentColor != space.accentColor?.name)
        val metaLogicalTs = if (metaChanged) {
            nextRoomTimestampLocked(space.uuid, rawMetaTs)
        } else {
            maxOf(rawMetaTs, prev?.roomMetaLogicalTs ?: 0L).also { observeRoomTimestampLocked(space.uuid, it) }
        }

        if (updateSyncedSnapshot) {
            if (metaLogicalTs > rawMetaTs) {
                spaceDao.advanceUpdatedInstant(space.id, metaLogicalTs)
            }
            lastSyncedStructureByRoom[space.uuid] = SyncedRoomSnapshot(
                containers = nextContainers,
                folders = nextFolders,
                notes = nextNotes,
                roomName = space.name,
                accentColor = space.accentColor?.name,
                roomMetaLogicalTs = metaLogicalTs,
            )
        }

        val liveContainers = allContainers.filter { it.deletedAt == null }.map { c ->
            LanContainerDto(
                uuid = c.uuid,
                name = c.name,
                color = c.color.name,
                position = c.position,
                updatedAtMillis = containerLogicalTsByUuid.getValue(c.uuid),
            )
        }
        val liveFolders = allFolders.filter { it.deletedAt == null }.map { f ->
            LanFolderDto(
                uuid = f.uuid,
                name = f.name,
                containerUuid = f.containerId?.let { containerById[it]?.uuid },
                position = f.position,
                updatedAtMillis = folderLogicalTsByUuid.getValue(f.uuid),
            )
        }
        val liveNotes = allNotes.filter { it.deletedAt == null }.map { n ->
            val effectiveContent = if (openState.noteId == n.id) openState.textFieldValue.text else n.content
            LanNoteDto(
                uuid = n.uuid,
                title = n.title,
                content = effectiveContent,
                contentMd5 = md5Hex(effectiveContent),
                folderUuid = n.folderId?.let { folderById[it]?.uuid },
                containerUuid = n.containerId?.let { containerById[it]?.uuid },
                position = n.position,
                updatedAtMillis = noteLogicalTsByUuid.getValue(n.uuid),
            )
        }
        val deletedMap = linkedMapOf<Pair<String, String>, Long>()
        allContainers.filter { it.deletedAt != null }.forEach { c ->
            deletedMap["container" to c.uuid] = containerLogicalTsByUuid.getValue(c.uuid)
        }
        allFolders.filter { it.deletedAt != null }.forEach { f ->
            deletedMap["folder" to f.uuid] = folderLogicalTsByUuid.getValue(f.uuid)
        }
        allNotes.filter { it.deletedAt != null }.forEach { n ->
            deletedMap["note" to n.uuid] = noteLogicalTsByUuid.getValue(n.uuid)
        }
        for ((key, ts) in departures) {
            deletedMap[key] = maxOf(deletedMap[key] ?: 0L, ts)
        }
        val deletedList = deletedMap.map { (key, ts) ->
            LanDeletedDto(key.first, key.second, ts)
        }
        val comicStates = comicStateRepository?.exportPlainDtos()?.map { it.toLanComicDto() }.orEmpty()
        val comicActivity = comicStateRepository?.exportPlainActivityDtos()?.map { it.toLanComicActivityDto() }.orEmpty()
        return LanMessage.SpaceStructureDelta(
            roomUuid = space.uuid,
            roomName = space.name,
            accentColor = space.accentColor?.name,
            containers = liveContainers,
            folders = liveFolders,
            notes = liveNotes,
            deleted = deletedList,
            senderDeviceId = transport.localDeviceId,
            roomMetaUpdatedAtMillis = metaLogicalTs,
            comicStates = comicStates,
            comicActivity = comicActivity,
        )
    }

    private suspend fun refreshSyncedSnapshotAfterApplyLocked(
        space: SpaceEntity,
        prevSynced: SyncedRoomSnapshot?,
        remoteTsByKey: Map<Pair<String, String>, Long>,
        incomingDelta: LanMessage.SpaceStructureDelta,
        metaLogicalTs: Long,
    ): LanMessage.SpaceStructureDelta {
        val allContainers = driveDao.allContainers().filter { it.spaceId == space.id && !it.isEncrypted }
        val containerById = allContainers.associateBy { it.id }
        val allFolders = driveDao.allFolders().filter {
            it.sealedHead == null && !it.waitsForSeal &&
                ((it.containerId == null && it.spaceId == space.id) || (it.containerId != null && it.containerId in containerById))
        }
        val folderById = allFolders.associateBy { it.id }
        val allNotes = syncableNotesOf(space, folderById.keys, containerById.keys)

        val incomingContainerUuids = if (prevSynced == null) incomingDelta.containers.mapTo(HashSet()) { it.uuid } else emptySet()
        val incomingFolderUuids = if (prevSynced == null) incomingDelta.folders.mapTo(HashSet()) { it.uuid } else emptySet()
        val incomingNoteUuids = if (prevSynced == null) incomingDelta.notes.mapTo(HashSet()) { it.uuid } else emptySet()
        val incomingDeletedKeys = if (prevSynced == null) incomingDelta.deleted.mapTo(HashSet()) { it.kind to it.uuid } else emptySet()

        val nextContainers = prevSynced?.containers?.toMutableMap() ?: mutableMapOf()
        for (c in allContainers) {
            val key = "container" to c.uuid
            if (key !in remoteTsByKey && c.uuid !in incomingContainerUuids && key !in incomingDeletedKeys) continue
            val rawTs = maxOf(c.updatedInstant.toEpochMilliseconds(), c.deletedAt?.toEpochMilliseconds() ?: 0L)
            val logicalTs = maxOf(
                rawTs,
                prevSynced?.containers?.get(c.uuid)?.logicalTs ?: 0L,
                remoteTsByKey[key] ?: 0L,
            )
            observeRoomTimestampLocked(space.uuid, logicalTs)
            nextContainers[c.uuid] = SyncedContainer(c.name, c.color.name, c.position, c.deletedAt?.toEpochMilliseconds(), logicalTs)
        }

        val nextFolders = prevSynced?.folders?.toMutableMap() ?: mutableMapOf()
        for (f in allFolders) {
            val key = "folder" to f.uuid
            if (key !in remoteTsByKey && f.uuid !in incomingFolderUuids && key !in incomingDeletedKeys) continue
            val rawTs = maxOf(f.updatedInstant.toEpochMilliseconds(), f.deletedAt?.toEpochMilliseconds() ?: 0L)
            val fContainerUuid = f.containerId?.let { containerById[it]?.uuid }
            val logicalTs = maxOf(
                rawTs,
                prevSynced?.folders?.get(f.uuid)?.logicalTs ?: 0L,
                remoteTsByKey[key] ?: 0L,
            )
            observeRoomTimestampLocked(space.uuid, logicalTs)
            nextFolders[f.uuid] = SyncedFolder(f.name, fContainerUuid, f.position, f.deletedAt?.toEpochMilliseconds(), logicalTs)
        }

        val openState = noteRepository.noteEditorSession.editorStateFlow.value
        val nextNotes = prevSynced?.notes?.toMutableMap() ?: mutableMapOf()
        for (n in allNotes) {
            val key = "note" to n.uuid
            if (key !in remoteTsByKey && n.uuid !in incomingNoteUuids && key !in incomingDeletedKeys) continue
            val openEditMs = if (openState.noteId == n.id) noteRepository.noteEditorSession.lastLocalEditMillis else 0L
            val rawTs = maxOf(n.updatedInstant.toEpochMilliseconds(), n.deletedAt?.toEpochMilliseconds() ?: 0L, openEditMs)
            val nFolderUuid = n.folderId?.let { folderById[it]?.uuid }
            val nContainerUuid = if (nFolderUuid != null) null else n.containerId?.let { containerById[it]?.uuid }
            val logicalTs = maxOf(
                rawTs,
                prevSynced?.notes?.get(n.uuid)?.logicalTs ?: 0L,
                remoteTsByKey[key] ?: 0L,
            )
            observeRoomTimestampLocked(space.uuid, logicalTs)
            nextNotes[n.uuid] = SyncedNote(n.title, nFolderUuid, nContainerUuid, n.position, n.deletedAt?.toEpochMilliseconds(), logicalTs)
        }
        observeRoomTimestampLocked(space.uuid, metaLogicalTs)
        lastSyncedStructureByRoom[space.uuid] = SyncedRoomSnapshot(
            containers = nextContainers,
            folders = nextFolders,
            notes = nextNotes,
            roomName = space.name,
            accentColor = space.accentColor?.name,
            roomMetaLogicalTs = metaLogicalTs,
        )
        return buildDeltaLocked(space, updateSyncedSnapshot = false)
    }

    private suspend fun collectSpaceAttachmentNamesLocked(space: SpaceEntity): Set<String> {
        val allContainers = driveDao.allContainers().filter { it.spaceId == space.id && !it.isEncrypted && it.deletedAt == null }
        val containerById = allContainers.associateBy { it.id }
        val allFolders = driveDao.allFolders().filter {
            it.deletedAt == null && it.sealedHead == null && !it.waitsForSeal &&
                ((it.containerId == null && it.spaceId == space.id) || (it.containerId != null && it.containerId in containerById))
        }
        val folderById = allFolders.associateBy { it.id }
        val openState = noteRepository.noteEditorSession.editorStateFlow.value
        val names = linkedSetOf<String>()
        syncableNotesOf(space, folderById.keys, containerById.keys).forEach { n ->
            if (n.deletedAt == null) {
                val text = if (openState.noteId == n.id) openState.textFieldValue.text else n.content
                names += attachmentNamesOf(text)
            }
        }
        return names
    }

    // The notes of a room that go to its peers, read in one query, those of its given folders and containers
    private suspend fun syncableNotesOf(space: SpaceEntity, folderIds: Set<Long>, containerIds: Set<Long>): List<NoteEntity> =
        sharedDao.allNotesInSpace(space.id).filter { n ->
            n.holdsItsText && !n.waitsForSeal &&
                if (n.folderId != null) n.folderId in folderIds else n.containerId != null && n.containerId in containerIds
        }

    private suspend fun resolveFolderSpaceId(folder: FolderEntity): Long? {
        val containerId = folder.containerId
        return if (containerId != null) sharedDao.containerById(containerId)?.spaceId else folder.spaceId
    }

    private suspend fun resolveNoteSpaceId(note: NoteEntity): Long? {
        val folder = note.folderId?.let { sharedDao.folderById(it) }
        val containerId = note.containerId ?: folder?.containerId
        return if (containerId != null) sharedDao.containerById(containerId)?.spaceId else folder?.spaceId
    }

    private fun observeRoomTimestampLocked(roomUuid: String, ts: Long) {
        val cur = roomLogicalClock[roomUuid] ?: 0L
        if (ts > cur) roomLogicalClock[roomUuid] = ts
    }

    private fun nextRoomTimestampLocked(roomUuid: String, rawTs: Long = 0L): Long {
        val now = clock.now().toEpochMilliseconds()
        val prev = roomLogicalClock[roomUuid] ?: 0L
        return maxOf(rawTs, now, prev + 1L).also { roomLogicalClock[roomUuid] = it }
    }

    private fun isRemoteNewer(remoteTs: Long, localTs: Long, remoteDeviceId: String): Boolean =
        remoteTs > localTs || (remoteTs == localTs && remoteDeviceId > transport.localDeviceId)

    private suspend fun clearRoomSyncState(roomUuid: String) {
        roomMutexFor(roomUuid).withLock {
            lastStructureHashByRoomUuid.remove(roomUuid)
            roomLogicalClock.remove(roomUuid)
            lastSyncedStructureByRoom.remove(roomUuid)
            roomDepartureTombstones.remove(roomUuid)
            lastSnapshotRequestAtByRoom.remove(roomUuid)
            lastSnapshotReqAtByRoomAndPeer.keys.removeAll { it.first == roomUuid }
            metaResyncStateByRoomAndPeer.keys.removeAll { it.first == roomUuid }
            lastLocalWinReplyKeyByRoomAndPeer.keys.removeAll { it.first == roomUuid }
            peerFirstNeededAtByRoomAndDevice.keys.removeAll { it.first == roomUuid }
            pendingInitialJoinRoomUuids.remove(roomUuid)
        }
    }

    private fun structureFingerprint(delta: LanMessage.SpaceStructureDelta): String = buildString {
        append(delta.roomName).append('|').append(delta.accentColor).append('|')
        delta.containers.sortedBy { it.uuid }.forEach { c ->
            append("C:").append(c.uuid).append(':').append(c.name).append(':').append(c.color).append(':').append(c.position).append(';')
        }
        delta.folders.sortedBy { it.uuid }.forEach { f ->
            append("F:").append(f.uuid).append(':').append(f.name).append(':').append(f.containerUuid).append(':').append(f.position).append(';')
        }
        delta.notes.sortedBy { it.uuid }.forEach { n ->
            val contentToken = if (lastSyncedMd5ByNoteUuid[n.uuid] == n.contentMd5) "~" else n.contentMd5
            append("N:").append(n.uuid).append(':').append(n.title).append(':').append(contentToken).append(':').append(n.folderUuid).append(':').append(n.containerUuid).append(':').append(n.position).append(';')
        }
        delta.deleted.sortedBy { "${it.kind}:${it.uuid}" }.forEach { d ->
            append("D:").append(d.kind).append(':').append(d.uuid).append(':').append(d.deletedAtMillis).append(';')
        }
    }

    private suspend fun requestMissingAttachments(
        roomUuid: String,
        names: Set<String>,
        preferredSession: PeerSession? = null,
        forceRetry: Boolean = false,
    ) {
        if (names.isEmpty()) return
        val mgr = storage ?: return
        val baseDir = mgr.getStoragePath()
        val sessions = roomSessions(roomUuid)
        for (name in names) {
            if (!STORED_NAME.matches(name)) continue
            val path = "$baseDir/$name"
            val exists = runCatching { mgr.fileExists(path) }.getOrDefault(false)
            if (exists) {
                attachmentMutex.withLock {
                    val key = roomUuid to name
                    activeAttachmentRequests.remove(key)?.timeoutJob?.cancel()
                    incomingAttachments.remove(key)
                    setRoomTransferLocked(roomUuid, name, null)
                }
                continue
            }
            val orderedSessions = buildList {
                if (preferredSession != null && preferredSession.roomUuid == roomUuid) add(preferredSession)
                sessions.forEach { s -> if (s.peerDeviceId != preferredSession?.peerDeviceId) add(s) }
            }
            if (orderedSessions.isEmpty()) continue

            val key = roomUuid to name
            val targetSession: PeerSession? = attachmentMutex.withLock {
                val active = activeAttachmentRequests[key]
                if (active != null && !forceRetry) {
                    return@withLock null
                }
                val currentStatus = attachmentTransfersByRoom[roomUuid]?.get(name)
                if (currentStatus == AttachmentTransfer.Failed && !forceRetry) {
                    return@withLock null
                }
                active?.timeoutJob?.cancel()
                incomingAttachments.remove(key)
                val chosen = orderedSessions.first()
                val req = ActiveAttachmentRequest(
                    roomUuid = roomUuid,
                    storedName = name,
                    assignedPeerId = chosen.peerDeviceId,
                    triedPeerIds = mutableSetOf(chosen.peerDeviceId),
                )
                req.timeoutJob = launchAttachmentTimeout(roomUuid, name, chosen.peerDeviceId)
                activeAttachmentRequests[key] = req
                setRoomTransferLocked(roomUuid, name, AttachmentTransfer.Coming)
                chosen
            }
            if (targetSession != null) {
                val sent = runCatching {
                    targetSession.sendMessage(LanMessage.AttachmentRequest(roomUuid, name))
                }.isSuccess
                if (!sent) {
                    failOverOrFailAttachmentRequest(roomUuid, name, targetSession.peerDeviceId)
                }
            }
        }
    }

    private fun launchAttachmentTimeout(roomUuid: String, storedName: String, peerDeviceId: String): Job =
        scope.launch {
            delay(attachmentTimeoutMillis)
            // In a job of its own: it cancels this one, and could then send nothing to the next peer
            scope.launch { failOverOrFailAttachmentRequest(roomUuid, storedName, peerDeviceId) }
        }

    private suspend fun failOverOrFailAttachmentRequest(
        roomUuid: String,
        storedName: String,
        failedPeerId: String,
    ) {
        val sessions = roomSessions(roomUuid)
        val key = roomUuid to storedName
        val nextSession: PeerSession? = attachmentMutex.withLock {
            val active = activeAttachmentRequests[key] ?: return@withLock null
            if (active.assignedPeerId != failedPeerId) return@withLock null
            active.timeoutJob?.cancel()
            incomingAttachments.remove(key)
            active.triedPeerIds += failedPeerId
            val candidate = sessions.firstOrNull { it.peerDeviceId !in active.triedPeerIds }
            if (candidate == null) {
                activeAttachmentRequests.remove(key)
                setRoomTransferLocked(roomUuid, storedName, AttachmentTransfer.Failed)
                null
            } else {
                active.triedPeerIds += candidate.peerDeviceId
                val updated = active.copy(
                    assignedPeerId = candidate.peerDeviceId,
                    timeoutJob = launchAttachmentTimeout(roomUuid, storedName, candidate.peerDeviceId),
                )
                activeAttachmentRequests[key] = updated
                setRoomTransferLocked(roomUuid, storedName, AttachmentTransfer.Coming)
                candidate
            }
        }
        if (nextSession != null) {
            val sent = runCatching {
                nextSession.sendMessage(LanMessage.AttachmentRequest(roomUuid, storedName))
            }.isSuccess
            if (!sent) {
                failOverOrFailAttachmentRequest(roomUuid, storedName, nextSession.peerDeviceId)
            }
        }
    }

    private suspend fun handleAttachmentUnavailable(session: PeerSession, msg: LanMessage.AttachmentUnavailable) {
        failOverOrFailAttachmentRequest(msg.roomUuid, msg.storedName, session.peerDeviceId)
    }

    private suspend fun sendAttachmentChunks(session: PeerSession, storedName: String) {
        if (!STORED_NAME.matches(storedName)) {
            runCatching {
                session.sendMessage(LanMessage.AttachmentUnavailable(session.roomUuid, storedName, "invalid"))
            }
            return
        }
        val roomSpace = spaceDao.spaceByUuid(session.roomUuid)?.takeIf { it.deletedAt == null && it.isLanSpace }
        val roomNames = roomSpace?.let { roomMutexFor(session.roomUuid).withLock { collectSpaceAttachmentNamesLocked(it) } }.orEmpty()
        if (storedName !in roomNames) {
            runCatching {
                session.sendMessage(LanMessage.AttachmentUnavailable(session.roomUuid, storedName, "not-in-room"))
            }
            return
        }
        val mgr = storage ?: run {
            runCatching {
                session.sendMessage(LanMessage.AttachmentUnavailable(session.roomUuid, storedName, "no-storage"))
            }
            return
        }
        outgoingAttachmentCountState.update { it + 1 }
        try {
            attachmentSendSemaphore.withPermit {
                val path = "${mgr.getStoragePath()}/$storedName"
                val size = runCatching { mgr.fileSize(path) }.getOrNull()
                if (size == null || size <= 0L || size > LAN_MAX_ATTACHMENT_BYTES) {
                    runCatching {
                        session.sendMessage(LanMessage.AttachmentUnavailable(session.roomUuid, storedName, "missing-or-too-large"))
                    }
                    return@withPermit
                }
                val totalChunks = ((size + LAN_ATTACHMENT_CHUNK_BYTES - 1) / LAN_ATTACHMENT_CHUNK_BYTES).toInt().coerceAtLeast(1)
                var offset = 0L
                for (chunkIdx in 0 until totalChunks) {
                    val len = minOf(LAN_ATTACHMENT_CHUNK_BYTES.toLong(), size - offset).toInt()
                    val bytes = runCatching { mgr.readPiece(path, offset, len) }.getOrNull()
                    if (bytes == null) {
                        runCatching {
                            session.sendMessage(LanMessage.AttachmentUnavailable(session.roomUuid, storedName, "read-failed"))
                        }
                        return@withPermit
                    }
                    offset += bytes.size
                    val chunkMsg = LanMessage.AttachmentChunk(
                        roomUuid = session.roomUuid,
                        storedName = storedName,
                        chunkIndex = chunkIdx,
                        totalChunks = totalChunks,
                        dataBase64 = Base64.encode(bytes),
                    )
                    val sent = runCatching { session.sendMessage(chunkMsg) }.isSuccess
                    if (!sent) return@withPermit
                    if (chunkIdx + 1 < totalChunks) yield()
                }
            }
        } finally {
            outgoingAttachmentCountState.update { (it - 1).coerceAtLeast(0) }
        }
    }

    private suspend fun receiveAttachmentChunk(chunk: LanMessage.AttachmentChunk, senderDeviceId: String) {
        if (!STORED_NAME.matches(chunk.storedName)) return
        if (chunk.totalChunks <= 0 || chunk.chunkIndex !in 0 until chunk.totalChunks) return
        if (chunk.totalChunks.toLong() * LAN_ATTACHMENT_CHUNK_BYTES > LAN_MAX_ATTACHMENT_BYTES + LAN_ATTACHMENT_CHUNK_BYTES) return
        val mgr = storage ?: return
        val bytes = runCatching { Base64.decode(chunk.dataBase64) }.getOrNull() ?: return
        if (bytes.size > LAN_ATTACHMENT_CHUNK_BYTES) return

        val key = chunk.roomUuid to chunk.storedName
        val completed: ByteArray? = attachmentMutex.withLock {
            // A peer sends a few files at a time: while its chunks come, those still queued there wait too
            for ((requestKey, request) in activeAttachmentRequests) {
                if (requestKey != key && request.assignedPeerId != senderDeviceId) continue
                request.timeoutJob?.cancel()
                request.timeoutJob = launchAttachmentTimeout(request.roomUuid, request.storedName, request.assignedPeerId)
            }
            if (key !in activeAttachmentRequests) return@withLock null
            val acc = incomingAttachments.getOrPut(key) { ChunkAccumulator(chunk.totalChunks) }
            if (acc.totalChunks != chunk.totalChunks) {
                incomingAttachments[key] = ChunkAccumulator(chunk.totalChunks).also { it.chunks[chunk.chunkIndex] = bytes }
                null
            } else {
                acc.chunks[chunk.chunkIndex] = bytes
                val runningTotal = acc.chunks.values.sumOf { it.size.toLong() }
                if (runningTotal > LAN_MAX_ATTACHMENT_BYTES) {
                    incomingAttachments.remove(key)
                    activeAttachmentRequests.remove(key)?.timeoutJob?.cancel()
                    setRoomTransferLocked(chunk.roomUuid, chunk.storedName, AttachmentTransfer.Failed)
                    return@withLock null
                }
                if (acc.chunks.size == acc.totalChunks) {
                    incomingAttachments.remove(key)
                    val totalSize = (0 until acc.totalChunks).sumOf { acc.chunks[it]?.size ?: 0 }
                    val merged = ByteArray(totalSize)
                    var pos = 0
                    for (idx in 0 until acc.totalChunks) {
                        val part = acc.chunks[idx] ?: return@withLock null
                        part.copyInto(merged, pos)
                        pos += part.size
                    }
                    merged
                } else {
                    null
                }
            }
        }
        if (completed != null) {
            val saved = withContext(IoDispatcher) {
                runCatching {
                    val destPath = "${mgr.getStoragePath()}/${chunk.storedName}"
                    if (runCatching { mgr.fileExists(destPath) }.getOrDefault(false)) return@runCatching true
                    noteFiles?.keep(listOf(chunk.storedName))
                    mgr.saveFileNamed(chunk.storedName, completed)
                }.isSuccess
            }
            attachmentMutex.withLock {
                activeAttachmentRequests.remove(key)?.timeoutJob?.cancel()
                if (saved) {
                    setRoomTransferLocked(chunk.roomUuid, chunk.storedName, null)
                } else {
                    setRoomTransferLocked(chunk.roomUuid, chunk.storedName, AttachmentTransfer.Failed)
                }
            }
            if (saved) {
                localMediaVersionState.update { it + 1L }
            }
        }
    }

    private fun setRoomTransferLocked(roomUuid: String, storedName: String, state: AttachmentTransfer?) {
        val roomMap = attachmentTransfersByRoom.getOrPut(roomUuid) { mutableMapOf() }
        if (state == null) {
            roomMap.remove(storedName)
            if (roomMap.isEmpty()) attachmentTransfersByRoom.remove(roomUuid)
        } else {
            roomMap[storedName] = state
        }
        publishAttachmentTransfersLocked()
    }

    private fun publishAttachmentTransfersLocked() {
        val merged = mutableMapOf<String, AttachmentTransfer>()
        for (roomMap in attachmentTransfersByRoom.values) {
            for ((name, status) in roomMap) {
                val existing = merged[name]
                if (existing == null || status == AttachmentTransfer.Coming) {
                    merged[name] = status
                }
            }
        }
        attachmentTransfersState.value = merged
        incomingAttachmentCountState.value = activeAttachmentRequests.size
    }

    private suspend fun onPeerDisconnectedAttachments(roomUuid: String, peerDeviceId: String) {
        val affectedNames = attachmentMutex.withLock {
            activeAttachmentRequests.entries
                .filter { it.key.first == roomUuid && it.value.assignedPeerId == peerDeviceId }
                .map { it.key.second }
        }
        for (name in affectedNames) {
            failOverOrFailAttachmentRequest(roomUuid, name, peerDeviceId)
        }
    }

    private suspend fun clearAttachmentsForRoom(roomUuid: String) {
        attachmentMutex.withLock {
            val keys = activeAttachmentRequests.keys.filter { it.first == roomUuid }
            for (k in keys) {
                activeAttachmentRequests.remove(k)?.timeoutJob?.cancel()
            }
            incomingAttachments.keys.removeAll { it.first == roomUuid }
            attachmentTransfersByRoom.remove(roomUuid)
            publishAttachmentTransfersLocked()
        }
    }

    private suspend fun refreshCachedAnnouncements() {
        cachedAnnouncements = announcementsOf(spaceDao.liveSpaces().filter { it.isLanSpace })
    }

    // Also tells protectedRoomUuidsFlow which of these rooms have a password
    private suspend fun announcementsOf(
        spaces: List<SpaceEntity>,
        metaTsByRoomUuid: Map<String, Long> = emptyMap(),
    ): List<LanRoomAnnouncement> {
        val protectedUuids = linkedSetOf<String>()
        val announcements = spaces.map { space ->
            val cred = loadLanRoomCredential(roomKeyStore, space.uuid)
            if (cred != null) protectedUuids += space.uuid
            LanRoomAnnouncement(
                roomUuid = space.uuid,
                roomName = space.name,
                accentColor = space.accentColor?.name,
                hostDeviceId = transport.localDeviceId,
                requiresPassword = cred != null,
                roomMetaUpdatedAtMillis = maxOf(space.updatedInstant.toEpochMilliseconds(), metaTsByRoomUuid[space.uuid] ?: 0L),
                passwordUpdatedAtMillis = cred?.updatedAtMillis ?: 0L,
            )
        }
        protectedRoomUuidsState.value = protectedUuids
        return announcements
    }

    private suspend fun sendFirstSnapshot(session: PeerSession, space: SpaceEntity) {
        val (snapshot, localAttachments) = roomMutexFor(space.uuid).withLock {
            buildSnapshotLocked(space) to collectSpaceAttachmentNamesLocked(space)
        }
        session.sendMessage(snapshot)
        sendLocalCursorToSession(session)
        requestMissingAttachments(space.uuid, localAttachments, preferredSession = session, forceRetry = true)
    }

    private suspend fun sendHello(session: PeerSession, space: SpaceEntity) {
        sendHello(
            session = session,
            roomName = space.name,
            accentColor = space.accentColor?.name,
            roomMetaUpdatedAtMillis = space.updatedInstant.toEpochMilliseconds(),
        )
    }

    private suspend fun sendHello(
        session: PeerSession,
        roomName: String,
        accentColor: String?,
        roomMetaUpdatedAtMillis: Long = 0L,
    ) {
        val hello = LanMessage.Hello(
            deviceId = transport.localDeviceId,
            deviceName = transport.localDeviceName,
            roomUuid = session.roomUuid,
            roomName = roomName,
            accentColor = accentColor,
            tcpPort = transport.tcpPort,
            roomMetaUpdatedAtMillis = roomMetaUpdatedAtMillis,
        )
        session.sendMessage(hello)
    }

    private suspend fun sendFrameOrDisconnect(session: PeerSession, frame: ByteArray): Boolean = try {
        session.sendFrame(frame)
        true
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        unregisterSession(session)
        session.connection.close()
        false
    }

    private suspend fun sendMessageOrDisconnect(session: PeerSession, msg: LanMessage): Boolean =
        sendFrameOrDisconnect(session, encodeLanMessage(msg))

    private suspend fun broadcastToRoom(roomUuid: String, frame: ByteArray) {
        val sessions = roomSessions(roomUuid)
        for (s in sessions) {
            sendFrameOrDisconnect(s, frame)
        }
    }

    private suspend fun roomSessions(roomUuid: String): List<PeerSession> = sessionsMutex.withLock {
        sessionsByRoom[roomUuid]?.values?.toList().orEmpty()
    }

    private suspend fun currentSession(roomUuid: String, peerDeviceId: String): PeerSession? = sessionsMutex.withLock {
        sessionsByRoom[roomUuid]?.get(peerDeviceId)
    }

    private suspend fun hasSessionOrDialing(roomUuid: String, peerDeviceId: String): Boolean = sessionsMutex.withLock {
        sessionsByRoom[roomUuid]?.containsKey(peerDeviceId) == true || (roomUuid to peerDeviceId) in inFlightDials
    }

    private suspend fun beginDial(roomUuid: String, peerDeviceId: String): Boolean = sessionsMutex.withLock {
        if (sessionsByRoom[roomUuid]?.containsKey(peerDeviceId) == true) return@withLock false
        inFlightDials.add(roomUuid to peerDeviceId)
    }

    private suspend fun endDial(roomUuid: String, peerDeviceId: String) {
        sessionsMutex.withLock {
            inFlightDials.remove(roomUuid to peerDeviceId)
        }
    }

    private suspend fun registerSession(session: PeerSession): Boolean = sessionsMutex.withLock {
        val map = sessionsByRoom.getOrPut(session.roomUuid) { mutableMapOf() }
        val existing = map[session.peerDeviceId]
        if (existing != null && existing.connection !== session.connection) {
            if (existing.isOutbound != session.isOutbound) {
                val localShouldBeOutbound = transport.localDeviceId < session.peerDeviceId
                if (session.isOutbound != localShouldBeOutbound) {
                    session.connection.close()
                    return@withLock false
                }
            }
            existing.close()
        }
        map[session.peerDeviceId] = session
        session.keepAliveJob = launchKeepAlive(session)
        updateRoomStatusLocked()
        true
    }

    // Both read loops take 30 s without a frame for a dead socket: a Ping, and the Pong it brings
    // back, keep the two sides of an idle room open. A failed send only closes the connection, and
    // the read loop then ends the session
    private fun launchKeepAlive(session: PeerSession): Job = scope.launch {
        while (true) {
            delay(keepAliveIntervalMillis)
            try {
                session.sendMessage(LanMessage.Ping(clock.now().toEpochMilliseconds()))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                session.connection.close()
                return@launch
            }
        }
    }

    private suspend fun unregisterSession(session: PeerSession) {
        session.keepAliveJob?.cancel()
        val removed = sessionsMutex.withLock {
            val map = sessionsByRoom[session.roomUuid] ?: return@withLock false
            if (map[session.peerDeviceId] === session) {
                map.remove(session.peerDeviceId)
                if (map.isEmpty()) sessionsByRoom.remove(session.roomUuid)
                updateRoomStatusLocked()
                true
            } else {
                false
            }
        }
        if (removed) {
            val key = session.roomUuid to session.peerDeviceId
            roomMutexFor(session.roomUuid).withLock {
                lastSnapshotReqAtByRoomAndPeer.remove(key)
                metaResyncStateByRoomAndPeer.remove(key)
                lastLocalWinReplyKeyByRoomAndPeer.remove(key)
            }
            removeRemoteCursor(session.roomUuid, session.peerDeviceId)
            onPeerDisconnectedAttachments(session.roomUuid, session.peerDeviceId)
        }
    }

    private suspend fun closeSessionsForRoom(roomUuid: String) {
        flushAllPendingRemotePersists()
        sessionsMutex.withLock {
            sessionsByRoom.remove(roomUuid)?.values?.forEach { it.close() }
            updateRoomStatusLocked()
        }
        removeRemoteCursorsForRoom(roomUuid)
        clearAttachmentsForRoom(roomUuid)
    }

    private fun updateRoomStatusLocked() {
        roomStatusByUuidState.value = sessionsByRoom.mapValues { (roomUuid, peers) ->
            LanRoomStatus(
                roomUuid = roomUuid,
                connectedPeerNames = peers.values.map { it.peerDeviceName }.distinct(),
            )
        }
    }

    private suspend fun roomMutexFor(roomUuid: String): Mutex = roomMutexesMutex.withLock {
        roomMutexes.getOrPut(roomUuid) { Mutex() }
    }
}
