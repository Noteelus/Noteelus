package com.melanoxy.noteelus.data.lan

import com.melanoxy.noteelus.data.drive.STORED_NAME
import com.melanoxy.noteelus.data.drive.attachmentNamesOf
import com.melanoxy.noteelus.data.drive.md5Hex
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.holdsItsText
import com.melanoxy.noteelus.data.local.domain.entities.space.LAN_SPACE_ACCOUNT_SENTINEL
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.isLanSpace
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.SpacesTree
import com.melanoxy.noteelus.data.repository.noteRepository.LiveRemoteMergeResult
import com.melanoxy.noteelus.data.repository.noteRepository.LocalCursorLocation
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.services.FileStorageManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.io.encoding.Base64
import kotlin.time.Clock
import kotlin.time.Instant

private const val EDITOR_PATCH_THROTTLE_MS = 30L
private const val CURSOR_UPDATE_THROTTLE_MS = 35L
private const val REMOTE_DB_PERSIST_DEBOUNCE_MS = 180L
private const val STRUCTURE_SYNC_DEBOUNCE_MS = 200L
private const val FALLBACK_DIAL_AFTER_MS = 4_000L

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
) {
    private val spaceDao = database.spaceDao()
    private val containerDao = database.containerDao()
    private val folderDao = database.folderDao()
    private val noteDao = database.noteDao()
    private val sealedDao = database.sealedDao()
    private val sharedDao = database.sharedDriveDao()
    private val driveDao = database.driveDao()

    val discoveredPeersFlow: StateFlow<List<LanPeer>> = transport.discoveredPeers

    private val roomStatusByUuidState = MutableStateFlow<Map<String, LanRoomStatus>>(emptyMap())
    val roomStatusByUuidFlow: StateFlow<Map<String, LanRoomStatus>> = roomStatusByUuidState.asStateFlow()

    private val pendingInvitesState = MutableStateFlow<List<LanInvitePrompt>>(emptyList())
    val pendingInvitesFlow: StateFlow<List<LanInvitePrompt>> = pendingInvitesState.asStateFlow()

    private val remoteCursorsByKey = MutableStateFlow<Map<Pair<String, String>, LanRemoteCursor>>(emptyMap())
    private val remoteCursorsState = MutableStateFlow<List<LanRemoteCursor>>(emptyList())
    val remoteCursorsFlow: StateFlow<List<LanRemoteCursor>> = remoteCursorsState.asStateFlow()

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
    )

    private data class ChunkAccumulator(
        val totalChunks: Int,
        val chunks: MutableMap<Int, ByteArray> = mutableMapOf(),
    )

    private val sessionsMutex = Mutex()
    private val sessionsByRoom = mutableMapOf<String, MutableMap<String, PeerSession>>()
    private val roomMutexesMutex = Mutex()
    private val roomMutexes = mutableMapOf<String, Mutex>()

    private val attachmentMutex = Mutex()
    private val incomingAttachments = mutableMapOf<Pair<String, String>, ChunkAccumulator>()
    private val requestedAttachments = mutableSetOf<Pair<String, String>>()

    private val lastSyncedMd5ByNoteUuid = mutableMapOf<String, String>()
    private val lastSyncedContentByNoteUuid = mutableMapOf<String, String>()
    private val lastStructureHashByRoomUuid = mutableMapOf<String, String>()
    private val peerFirstNeededAtByRoomAndDevice = mutableMapOf<Pair<String, String>, Long>()

    private val persistMutex = Mutex()
    private val pendingRemotePersists = mutableMapOf<String, PendingRemotePersist>()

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

    private val backgroundJobs = mutableListOf<Job>()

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
                reconcilePeerConnections(peers)
            }
        }

        val editSignal = Channel<Pair<Long?, String>>(Channel.CONFLATED)
        backgroundJobs += scope.launch {
            noteRepository.noteEditorSession.editorStateFlow
                .map { Triple(it.noteId, it.textFieldValue.text, it.remoteRevision) }
                .distinctUntilChanged()
                .collect { (noteId, text, remoteRev) ->
                    val prev = lastObservedEditorState
                    val isLocalTextEdit = prev != null && prev.first == noteId && prev.second != text && prev.third == remoteRev
                    if (isLocalTextEdit && noteId != null) {
                        val meta = resolveLanNoteMeta(noteId)
                        if (meta != null) {
                            shiftRemoteCursorsForNote(meta.roomUuid, meta.noteUuid, prev.second, text)
                        }
                    }
                    lastObservedEditorState = Triple(noteId, text, remoteRev)
                    if (isLocalTextEdit || prev == null || prev.first != noteId) {
                        editSignal.trySend(noteId to text)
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
                val (noteId, text) = latest
                if (noteId != null) {
                    onLocalOpenNoteEdited(noteId, text)
                }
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
            noteRepository.getSpacesTreeFlow()
                .debounce(STRUCTURE_SYNC_DEBOUNCE_MS)
                .collect { tree ->
                    cachedOpenLanNoteMeta = null
                    cachedOpenNonLanNoteId = null
                    onSpacesTreeChanged(tree)
                }
        }
    }

    fun stop() {
        started = false
        backgroundJobs.forEach { it.cancel() }
        backgroundJobs.clear()
        clearAllRemoteCursors()
        lastBroadcastCursor = null
        lastBroadcastCursorRoomUuid = null
        cachedOpenLanNoteMeta = null
        cachedOpenNonLanNoteId = null
        scope.launch(NonCancellable) {
            flushAllPendingRemotePersists()
            sessionsMutex.withLock {
                sessionsByRoom.values.forEach { map ->
                    map.values.forEach { it.connection.close() }
                }
                sessionsByRoom.clear()
                roomStatusByUuidState.value = emptyMap()
            }
        }
        transport.stop()
    }

    suspend fun createLanSpace(
        name: String,
        accentColor: AccentColor? = null,
        invitePeer: LanPeer? = null,
    ): Long = withContext(NonCancellable) {
        val spaceId = noteRepository.createSpace(
            name = name,
            accentColor = accentColor,
            driveAccountEmail = LAN_SPACE_ACCOUNT_SENTINEL,
        )
        val space = spaceDao.spaceById(spaceId)!!
        noteRepository.createFolder(FolderEntity(name = defaultFolderName, spaceId = spaceId))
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

    suspend fun joinLanRoom(room: LanRoomAnnouncement, peer: LanPeer): Long = withContext(NonCancellable) {
        val now = clock.now().toEpochMilliseconds()
        val accent = room.accentColor?.let { raw -> runCatching { AccentColor.valueOf(raw) }.getOrNull() }
        val existing = spaceDao.spaceByUuid(room.roomUuid)
        val spaceId = if (existing != null) {
            if (existing.deletedAt != null) {
                spaceDao.restoreSpaceRow(existing.id, now)
            }
            if (!existing.isLanSpace) {
                spaceDao.setDriveAccountEmail(existing.id, LAN_SPACE_ACCOUNT_SENTINEL, now)
            }
            existing.id
        } else {
            noteRepository.createSpace(
                name = room.roomName,
                accentColor = accent,
                driveAccountEmail = LAN_SPACE_ACCOUNT_SENTINEL,
                uuid = room.roomUuid,
            )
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
                requestSnapshot = true,
            )
        }
        spaceId
    }

    suspend fun acceptInvite(invite: LanInvitePrompt): Long {
        val peer = discoveredPeersFlow.value.firstOrNull { it.deviceId == invite.hostDeviceId }
            ?: LanPeer(
                deviceId = invite.hostDeviceId,
                deviceName = invite.hostDeviceName,
                host = invite.host,
                port = invite.port,
            )
        val room = LanRoomAnnouncement(
            roomUuid = invite.roomUuid,
            roomName = invite.roomName,
            accentColor = invite.accentColor,
            hostDeviceId = invite.hostDeviceId,
        )
        return joinLanRoom(room, peer)
    }

    fun dismissInvite(roomUuid: String) {
        pendingInvitesState.update { list -> list.filterNot { it.roomUuid == roomUuid } }
    }

    suspend fun leaveLanSpace(spaceId: Long) = withContext(NonCancellable) {
        val space = spaceDao.spaceById(spaceId) ?: return@withContext
        if (!space.isLanSpace) return@withContext
        val remaining = spaceDao.liveSpaces()
        if (remaining.size <= 1) return@withContext

        closeSessionsForRoom(space.uuid)
        noteRepository.deleteSpace(spaceId)
        refreshCachedAnnouncements()
        transport.notifyRoomsChanged()
    }

    private suspend fun handleIncomingConnection(conn: LanConnection) {
        var session: PeerSession? = null
        var closedAfterFirst = false
        try {
            conn.incoming.collect { frame ->
                if (closedAfterFirst) return@collect
                val currentSession = session
                if (currentSession == null) {
                    when (val firstMsg = decodeLanMessage(frame)) {
                        is LanMessage.Invite -> {
                            closedAfterFirst = true
                            val alreadyJoined = spaceDao.spaceByUuid(firstMsg.roomUuid)
                                ?.takeIf { it.deletedAt == null && it.isLanSpace } != null
                            if (!alreadyJoined && firstMsg.hostDeviceId != transport.localDeviceId) {
                                val hostAddr = conn.remoteHost.ifBlank { "127.0.0.1" }
                                pendingInvitesState.update { current ->
                                    if (current.any { it.roomUuid == firstMsg.roomUuid }) current
                                    else current + LanInvitePrompt(
                                        roomUuid = firstMsg.roomUuid,
                                        roomName = firstMsg.roomName,
                                        accentColor = firstMsg.accentColor,
                                        hostDeviceId = firstMsg.hostDeviceId,
                                        hostDeviceName = firstMsg.hostDeviceName,
                                        host = hostAddr,
                                        port = firstMsg.hostTcpPort,
                                    )
                                }
                            }
                            conn.close()
                        }

                        is LanMessage.Hello -> {
                            if (firstMsg.deviceId == transport.localDeviceId) {
                                closedAfterFirst = true
                                conn.close()
                                return@collect
                            }
                            val space = spaceDao.spaceByUuid(firstMsg.roomUuid)
                                ?.takeIf { it.deletedAt == null && it.isLanSpace }
                            if (space == null) {
                                closedAfterFirst = true
                                conn.close()
                                return@collect
                            }
                            val created = PeerSession(
                                peerDeviceId = firstMsg.deviceId,
                                peerDeviceName = firstMsg.deviceName,
                                roomUuid = firstMsg.roomUuid,
                                connection = conn,
                                isOutbound = false,
                            )
                            if (!registerSession(created)) {
                                closedAfterFirst = true
                                return@collect
                            }
                            session = created
                            sendHello(created, space)
                            val snapshot = buildSnapshot(space)
                            conn.send(encodeLanMessage(snapshot))
                            sendLocalCursorToSession(created)
                        }

                        else -> {
                            closedAfterFirst = true
                            conn.close()
                        }
                    }
                } else {
                    val msg = decodeLanMessage(frame) ?: return@collect
                    handleSessionMessage(currentSession, msg)
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Connection closed or failed.
        } finally {
            session?.let { unregisterSession(it) }
            conn.close()
        }
    }

    private suspend fun reconcilePeerConnections(peers: List<LanPeer>) {
        val localSpaces = spaceDao.liveSpaces().filter { it.isLanSpace }
        if (localSpaces.isEmpty()) return
        val now = clock.now().toEpochMilliseconds()

        for (space in localSpaces) {
            val matchingPeers = peers.filter { p -> p.activeRooms.any { it.roomUuid == space.uuid } }
            for (peer in matchingPeers) {
                if (hasSession(space.uuid, peer.deviceId)) continue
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
                            requestSnapshot = true,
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
    ) {
        if (hasSession(roomUuid, peer.deviceId)) return
        val conn = transport.connect(peer.host, peer.port) ?: return
        val session = PeerSession(
            peerDeviceId = peer.deviceId,
            peerDeviceName = peer.deviceName,
            roomUuid = roomUuid,
            connection = conn,
            isOutbound = true,
        )
        if (!registerSession(session)) return
        try {
            val space = spaceDao.spaceByUuid(roomUuid)
            sendHello(
                session = session,
                roomName = space?.name ?: roomName,
                accentColor = space?.accentColor?.name ?: accentColor,
            )
            if (requestSnapshot) {
                conn.send(encodeLanMessage(LanMessage.SnapshotRequest(roomUuid)))
            }
            if (space != null) {
                conn.send(encodeLanMessage(buildSnapshot(space)))
            }
            sendLocalCursorToSession(session)
            runReadLoop(session)
        } catch (cancelled: CancellationException) {
            unregisterSession(session)
            conn.close()
            throw cancelled
        } catch (_: Exception) {
            unregisterSession(session)
            conn.close()
        }
    }

    private suspend fun runReadLoop(session: PeerSession) {
        try {
            session.connection.incoming.collect { frame ->
                val msg = decodeLanMessage(frame) ?: return@collect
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

            is LanMessage.SnapshotRequest -> {
                if (msg.roomUuid == session.roomUuid) {
                    val space = spaceDao.spaceByUuid(session.roomUuid)?.takeIf { it.deletedAt == null && it.isLanSpace }
                        ?: return
                    session.connection.send(encodeLanMessage(buildSnapshot(space)))
                }
            }

            is LanMessage.Snapshot -> {
                if (msg.roomUuid == session.roomUuid) {
                    applySnapshotOrDelta(
                        roomUuid = msg.roomUuid,
                        roomName = msg.roomName,
                        accentColor = msg.accentColor,
                        containers = msg.containers,
                        folders = msg.folders,
                        notes = msg.notes,
                        deleted = msg.deleted,
                        senderSession = session,
                    )
                }
            }

            is LanMessage.SpaceStructureDelta -> {
                if (msg.roomUuid == session.roomUuid && msg.senderDeviceId != transport.localDeviceId) {
                    applySnapshotOrDelta(
                        roomUuid = msg.roomUuid,
                        roomName = msg.roomName,
                        accentColor = msg.accentColor,
                        containers = msg.containers,
                        folders = msg.folders,
                        notes = msg.notes,
                        deleted = msg.deleted,
                        senderSession = session,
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
                    sendAttachmentChunks(session, msg.storedName)
                }
            }

            is LanMessage.AttachmentChunk -> {
                if (msg.roomUuid == session.roomUuid) {
                    receiveAttachmentChunk(msg)
                }
            }

            is LanMessage.Ping -> {
                session.connection.send(encodeLanMessage(LanMessage.Pong(msg.ts)))
            }

            is LanMessage.Pong -> Unit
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

    private suspend fun onLocalOpenNoteEdited(noteId: Long, liveText: String) {
        val meta = resolveLanNoteMeta(noteId) ?: return
        val newMd5 = md5Hex(liveText)
        val prevMd5 = lastSyncedMd5ByNoteUuid[meta.noteUuid]
        if (prevMd5 == newMd5) return

        val liveNote = sharedDao.noteById(noteId)
        val title = liveNote?.title ?: meta.title
        if (title != meta.title) {
            cachedOpenLanNoteMeta = meta.copy(title = title)
        }
        val editorState = noteRepository.noteEditorSession.editorStateFlow.value
        val localCursor = noteRepository.noteEditorSession.localCursorFlow.value
            ?.takeIf { it.noteId == noteId && it.fromPane && it.bufferId == editorState.bufferId }
        val selStart = (localCursor?.selectionStart ?: if (editorState.noteId == noteId) editorState.textFieldValue.selection.start else 0)
            .coerceIn(0, liveText.length)
        val selEnd = (localCursor?.selectionEnd ?: if (editorState.noteId == noteId) editorState.textFieldValue.selection.end else 0)
            .coerceIn(0, liveText.length)

        val nowMs = clock.now().toEpochMilliseconds()
        val updatedAt = maxOf(
            nowMs,
            liveNote?.updatedInstant?.toEpochMilliseconds() ?: 0L,
            noteRepository.noteEditorSession.lastLocalEditMillis,
        )
        val patch = LanMessage.NoteContentPatch(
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
        if (lastBroadcastCursor?.second == meta.noteUuid) {
            lastBroadcastCursorRoomUuid = meta.roomUuid
            lastBroadcastCursor = Triple(meta.roomUuid, meta.noteUuid, selStart to selEnd)
        }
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
        runCatching { session.connection.send(encodeLanMessage(msg)) }
    }

    private suspend fun onSpacesTreeChanged(tree: SpacesTree) {
        val lanBranches = tree.spaces.filter { it.space.isLanSpace && it.space.deletedAt == null }
        val announcements = lanBranches.map { branch ->
            LanRoomAnnouncement(
                roomUuid = branch.space.uuid,
                roomName = branch.space.name,
                accentColor = branch.space.accentColor?.name,
                hostDeviceId = transport.localDeviceId,
            )
        }
        val changedList = announcements != cachedAnnouncements
        cachedAnnouncements = announcements
        if (changedList) {
            transport.notifyRoomsChanged()
        }

        for (branch in lanBranches) {
            val sessions = roomSessions(branch.space.uuid)
            if (sessions.isEmpty()) continue
            val delta = buildDelta(branch.space)
            val hash = structureFingerprint(delta)
            if (lastStructureHashByRoomUuid[branch.space.uuid] == hash) continue
            lastStructureHashByRoomUuid[branch.space.uuid] = hash
            val bytes = encodeLanMessage(delta)
            for (s in sessions) {
                runCatching { s.connection.send(bytes) }
            }
        }
    }

    private suspend fun applyNoteContentPatch(patch: LanMessage.NoteContentPatch, senderSession: PeerSession) {
        val mutex = roomMutexFor(patch.roomUuid)
        var missingAttachments: Set<String> = emptySet()
        mutex.withLock {
            val senderName = patch.senderDeviceName?.takeIf { it.isNotBlank() } ?: senderSession.peerDeviceName
            val existing = sealedDao.noteByUuid(patch.noteUuid)?.takeIf {
                it.deletedAt == null && it.holdsItsText && !it.waitsForSeal
            }
            if (existing == null) {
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

            val cachedBase = lastSyncedContentByNoteUuid[patch.noteUuid]
            val preResolvedBase = when {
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
                    lastSyncedMd5ByNoteUuid[patch.noteUuid] = md5Hex(mergedText)
                    lastSyncedContentByNoteUuid[patch.noteUuid] = mergedText
                    shiftRemoteCursorsForNote(
                        roomUuid = patch.roomUuid,
                        noteUuid = patch.noteUuid,
                        oldText = mergeResult.previousText,
                        newText = mergedText,
                        excludeDeviceId = patch.senderDeviceId,
                    )
                    if (patch.cursorStart != null && patch.cursorEnd != null) {
                        val mappedStart = mapOffsetAcrossDiff(patch.content, mergedText, patch.cursorStart)
                        val mappedEnd = mapOffsetAcrossDiff(patch.content, mergedText, patch.cursorEnd)
                        upsertRemoteCursor(
                            LanRemoteCursor(
                                deviceId = patch.senderDeviceId,
                                deviceName = senderName,
                                roomUuid = patch.roomUuid,
                                noteUuid = patch.noteUuid,
                                selectionStart = mappedStart,
                                selectionEnd = mappedEnd,
                                colorIndex = lanPeerColorIndex(patch.senderDeviceId),
                                updatedAtMillis = patch.updatedAtMillis,
                            )
                        )
                    }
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
                    lastSyncedMd5ByNoteUuid[patch.noteUuid] = md5Hex(text)
                    lastSyncedContentByNoteUuid[patch.noteUuid] = text
                    if (patch.cursorStart != null && patch.cursorEnd != null) {
                        val mappedStart = mapOffsetAcrossDiff(patch.content, text, patch.cursorStart)
                        val mappedEnd = mapOffsetAcrossDiff(patch.content, text, patch.cursorEnd)
                        upsertRemoteCursor(
                            LanRemoteCursor(
                                deviceId = patch.senderDeviceId,
                                deviceName = senderName,
                                roomUuid = patch.roomUuid,
                                noteUuid = patch.noteUuid,
                                selectionStart = mappedStart,
                                selectionEnd = mappedEnd,
                                colorIndex = lanPeerColorIndex(patch.senderDeviceId),
                                updatedAtMillis = patch.updatedAtMillis,
                            )
                        )
                    }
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
                    lastSyncedMd5ByNoteUuid[patch.noteUuid] = md5Hex(mergedContent)
                    lastSyncedContentByNoteUuid[patch.noteUuid] = mergedContent
                    if (patch.cursorStart != null && patch.cursorEnd != null) {
                        val mappedStart = mapOffsetAcrossDiff(patch.content, mergedContent, patch.cursorStart)
                        val mappedEnd = mapOffsetAcrossDiff(patch.content, mergedContent, patch.cursorEnd)
                        upsertRemoteCursor(
                            LanRemoteCursor(
                                deviceId = patch.senderDeviceId,
                                deviceName = senderName,
                                roomUuid = patch.roomUuid,
                                noteUuid = patch.noteUuid,
                                selectionStart = mappedStart,
                                selectionEnd = mappedEnd,
                                colorIndex = lanPeerColorIndex(patch.senderDeviceId),
                                updatedAtMillis = patch.updatedAtMillis,
                            )
                        )
                    }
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
        requestMissingAttachments(senderSession, missingAttachments)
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
            return openState.textFieldValue.text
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
        val existing = sharedDao.noteById(noteId)?.takeIf { it.deletedAt == null && it.holdsItsText && !it.waitsForSeal } ?: return
        if (existing.content != content || existing.title != title) {
            sharedDao.updateNoteFromShared(
                id = existing.id,
                title = title,
                content = content,
                folderId = existing.folderId,
                containerId = existing.containerId,
                position = existing.position,
                deletedAt = null,
                updatedAt = updatedAt,
            )
        }
        noteRepository.noteEditorSession.markOpenNoteSaved(existing.id, content)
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
    ) {
        val mutex = roomMutexFor(roomUuid)
        val missingAttachments = linkedSetOf<String>()
        mutex.withLock {
            val space = spaceDao.spaceByUuid(roomUuid)?.takeIf { it.deletedAt == null && it.isLanSpace } ?: return@withLock
            val now = clock.now().toEpochMilliseconds()
            if (roomName.isNotBlank() && roomName != space.name) {
                spaceDao.rename(space.id, roomName, now)
            }
            accentColor?.let { raw -> runCatching { AccentColor.valueOf(raw) }.getOrNull() }?.let { accent ->
                if (space.accentColor != accent) spaceDao.setAccentColor(space.id, accent, now)
            }

            val deletedByKey = deleted.associateBy { it.kind to it.uuid }
            val containerIdByUuid = mutableMapOf<String, Long>()
            val folderIdByUuid = mutableMapOf<String, Long>()

            noteRepository.noteEditorSession.holdForDrive {
                for (dto in containers) {
                    val tomb = deletedByKey["container" to dto.uuid]
                    if (tomb != null && tomb.deletedAtMillis >= dto.updatedAtMillis) continue
                    val color = ContainerColor.entries.firstOrNull { it.name == dto.color } ?: ContainerColor.Grey
                    val existing = sealedDao.containerByUuid(dto.uuid)
                    val localId = if (existing != null) {
                        if (!existing.isEncrypted && dto.updatedAtMillis >= existing.updatedInstant.toEpochMilliseconds()) {
                            sharedDao.updateContainerFromShared(existing.id, dto.name, color, null, dto.updatedAtMillis)
                        }
                        existing.id
                    } else {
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
                    val tomb = deletedByKey["folder" to dto.uuid]
                    if (tomb != null && tomb.deletedAtMillis >= dto.updatedAtMillis) continue
                    val targetContainerId = dto.containerUuid?.let { uuid ->
                        containerIdByUuid[uuid] ?: sealedDao.containerByUuid(uuid)?.id
                    }
                    val targetSpaceId = if (targetContainerId == null) space.id else null
                    val existing = sealedDao.folderByUuid(dto.uuid)
                    val localId = if (existing != null) {
                        if (existing.sealedHead == null && !existing.waitsForSeal && dto.updatedAtMillis >= existing.updatedInstant.toEpochMilliseconds()) {
                            sharedDao.updateFolderFromShared(existing.id, dto.name, dto.position, null, dto.updatedAtMillis)
                        }
                        existing.id
                    } else {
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
                    val tomb = deletedByKey["note" to dto.uuid]
                    if (tomb != null && tomb.deletedAtMillis >= dto.updatedAtMillis) continue
                    val targetFolderId = dto.folderUuid?.let { uuid ->
                        folderIdByUuid[uuid] ?: sealedDao.folderByUuid(uuid)?.id
                    }
                    val targetContainerId = if (targetFolderId != null) null else dto.containerUuid?.let { uuid ->
                        containerIdByUuid[uuid] ?: sealedDao.containerByUuid(uuid)?.id
                    }
                    if (targetFolderId == null && targetContainerId == null) continue

                    val existing = sealedDao.noteByUuid(dto.uuid)
                    if (existing != null) {
                        if (!existing.holdsItsText || existing.waitsForSeal) continue
                        val openId = noteRepository.noteEditorSession.openNoteId
                        val localUpdatedMs = if (openId == existing.id) {
                            maxOf(existing.updatedInstant.toEpochMilliseconds(), noteRepository.noteEditorSession.lastLocalEditMillis)
                        } else {
                            existing.updatedInstant.toEpochMilliseconds()
                        }
                        val base = lastSyncedContentByNoteUuid[dto.uuid]
                        var resolvedText = existing.content
                        var resolvedTitle = existing.title
                        if (openId == existing.id) {
                            var capturedTitle = existing.title
                            val res = noteRepository.noteEditorSession.applyLiveRemoteMerge(
                                noteId = existing.id,
                                markSaved = true,
                            ) { currentText ->
                                val merged = if (existing.deletedAt != null) {
                                    dto.content
                                } else if (md5Hex(currentText) == md5Hex(dto.content)) {
                                    currentText
                                } else {
                                    mergeLanNoteText(
                                        base = base,
                                        mine = currentText,
                                        theirs = dto.content,
                                        mineUpdatedAt = localUpdatedMs,
                                        theirsUpdatedAt = dto.updatedAtMillis,
                                        myDeviceId = transport.localDeviceId,
                                        theirDeviceId = senderSession.peerDeviceId,
                                    )
                                }
                                capturedTitle = if (
                                    dto.title.isNotBlank() &&
                                    dto.title != existing.title &&
                                    (lastSyncedMd5ByNoteUuid[dto.uuid] == md5Hex(currentText) || dto.updatedAtMillis > localUpdatedMs)
                                ) {
                                    dto.title
                                } else {
                                    existing.title
                                }
                                merged
                            }
                            when (res) {
                                is LiveRemoteMergeResult.Applied -> {
                                    resolvedText = res.mergedText
                                    resolvedTitle = capturedTitle
                                    shiftRemoteCursorsForNote(roomUuid, dto.uuid, res.previousText, res.mergedText)
                                }
                                is LiveRemoteMergeResult.Unchanged -> {
                                    resolvedText = res.text
                                    resolvedTitle = capturedTitle
                                }
                                LiveRemoteMergeResult.NotOpen -> Unit
                            }
                        } else {
                            val currentText = existing.content
                            resolvedText = if (existing.deletedAt != null) {
                                dto.content
                            } else if (md5Hex(currentText) == md5Hex(dto.content)) {
                                currentText
                            } else {
                                mergeLanNoteText(
                                    base = base,
                                    mine = currentText,
                                    theirs = dto.content,
                                    mineUpdatedAt = localUpdatedMs,
                                    theirsUpdatedAt = dto.updatedAtMillis,
                                    myDeviceId = transport.localDeviceId,
                                    theirDeviceId = senderSession.peerDeviceId,
                                )
                            }
                            resolvedTitle = if (
                                dto.title.isNotBlank() &&
                                dto.title != existing.title &&
                                (lastSyncedMd5ByNoteUuid[dto.uuid] == md5Hex(currentText) || dto.updatedAtMillis > localUpdatedMs)
                            ) {
                                dto.title
                            } else {
                                existing.title
                            }
                        }
                        lastSyncedMd5ByNoteUuid[dto.uuid] = md5Hex(resolvedText)
                        lastSyncedContentByNoteUuid[dto.uuid] = resolvedText
                        val needsDbUpdate = resolvedText != existing.content ||
                            resolvedTitle != existing.title ||
                            existing.folderId != targetFolderId ||
                            existing.containerId != targetContainerId ||
                            existing.position != dto.position ||
                            existing.deletedAt != null
                        if (needsDbUpdate) {
                            persistMutex.withLock { pendingRemotePersists.remove(dto.uuid)?.job?.cancel() }
                            sharedDao.updateNoteFromShared(
                                id = existing.id,
                                title = resolvedTitle,
                                content = resolvedText,
                                folderId = targetFolderId,
                                containerId = targetContainerId,
                                position = dto.position,
                                deletedAt = null,
                                updatedAt = maxOf(localUpdatedMs, dto.updatedAtMillis),
                            )
                        }
                        missingAttachments += attachmentNamesOf(resolvedText)
                    } else {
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
                    when (tomb.kind) {
                        "note" -> {
                            val existing = sealedDao.noteByUuid(tomb.uuid) ?: continue
                            if (existing.deletedAt == null && tomb.deletedAtMillis > existing.updatedInstant.toEpochMilliseconds()) {
                                if (noteRepository.noteEditorSession.openNoteId == existing.id) {
                                    val openText = noteRepository.noteEditorSession.editorStateFlow.value.textFieldValue.text
                                    noteRepository.noteEditorSession.leaveOpenNote(existing.id, openText)
                                }
                                sharedDao.updateNoteFromShared(
                                    id = existing.id,
                                    title = existing.title,
                                    content = existing.content,
                                    folderId = existing.folderId,
                                    containerId = existing.containerId,
                                    position = existing.position,
                                    deletedAt = tomb.deletedAtMillis,
                                    updatedAt = tomb.deletedAtMillis,
                                )
                            }
                        }
                        "folder" -> {
                            val existing = sealedDao.folderByUuid(tomb.uuid) ?: continue
                            if (existing.deletedAt == null && existing.sealedHead == null && tomb.deletedAtMillis > existing.updatedInstant.toEpochMilliseconds()) {
                                sharedDao.allNotesInFolder(existing.id).forEach { n ->
                                    if (noteRepository.noteEditorSession.openNoteId == n.id) {
                                        val openText = noteRepository.noteEditorSession.editorStateFlow.value.textFieldValue.text
                                        noteRepository.noteEditorSession.leaveOpenNote(n.id, openText)
                                    }
                                    sharedDao.updateNoteFromShared(n.id, n.title, n.content, n.folderId, n.containerId, n.position, tomb.deletedAtMillis, tomb.deletedAtMillis)
                                }
                                sharedDao.updateFolderFromShared(existing.id, existing.name, existing.position, tomb.deletedAtMillis, tomb.deletedAtMillis)
                            }
                        }
                        "container" -> {
                            val existing = sealedDao.containerByUuid(tomb.uuid) ?: continue
                            if (existing.deletedAt == null && !existing.isEncrypted && tomb.deletedAtMillis > existing.updatedInstant.toEpochMilliseconds()) {
                                sharedDao.allNotesInContainer(existing.id).forEach { n ->
                                    if (noteRepository.noteEditorSession.openNoteId == n.id) {
                                        val openText = noteRepository.noteEditorSession.editorStateFlow.value.textFieldValue.text
                                        noteRepository.noteEditorSession.leaveOpenNote(n.id, openText)
                                    }
                                    sharedDao.updateNoteFromShared(n.id, n.title, n.content, n.folderId, n.containerId, n.position, tomb.deletedAtMillis, tomb.deletedAtMillis)
                                }
                                sharedDao.allFoldersInContainer(existing.id).forEach { f ->
                                    sharedDao.updateFolderFromShared(f.id, f.name, f.position, tomb.deletedAtMillis, tomb.deletedAtMillis)
                                }
                                sharedDao.updateContainerFromShared(existing.id, existing.name, existing.color, tomb.deletedAtMillis, tomb.deletedAtMillis)
                            }
                        }
                    }
                }

                val refreshedDelta = buildDelta(space)
                lastStructureHashByRoomUuid[roomUuid] = structureFingerprint(refreshedDelta)
            }
        }
        requestMissingAttachments(senderSession, missingAttachments)
    }

    private suspend fun buildSnapshot(space: SpaceEntity): LanMessage.Snapshot {
        val delta = buildDelta(space)
        return LanMessage.Snapshot(
            roomUuid = delta.roomUuid,
            roomName = delta.roomName,
            accentColor = delta.accentColor,
            containers = delta.containers,
            folders = delta.folders,
            notes = delta.notes,
            deleted = delta.deleted,
        )
    }

    private suspend fun buildDelta(space: SpaceEntity): LanMessage.SpaceStructureDelta {
        val allContainers = driveDao.allContainers().filter { it.spaceId == space.id && !it.isEncrypted }
        val containerById = allContainers.associateBy { it.id }
        val allFolders = driveDao.allFolders().filter {
            it.sealedHead == null && !it.waitsForSeal &&
                ((it.containerId == null && it.spaceId == space.id) || (it.containerId != null && it.containerId in containerById))
        }
        val folderById = allFolders.associateBy { it.id }
        val allNotes = driveDao.allNotes().mapNotNull { row -> sharedDao.noteById(row.id) }.filter { n ->
            n.holdsItsText && !n.waitsForSeal &&
                ((n.folderId != null && n.folderId in folderById) || (n.folderId == null && n.containerId != null && n.containerId in containerById))
        }

        val liveContainers = allContainers.filter { it.deletedAt == null }.map { c ->
            LanContainerDto(
                uuid = c.uuid,
                name = c.name,
                color = c.color.name,
                position = c.position,
                updatedAtMillis = c.updatedInstant.toEpochMilliseconds(),
            )
        }
        val liveFolders = allFolders.filter { it.deletedAt == null }.map { f ->
            LanFolderDto(
                uuid = f.uuid,
                name = f.name,
                containerUuid = f.containerId?.let { containerById[it]?.uuid },
                position = f.position,
                updatedAtMillis = f.updatedInstant.toEpochMilliseconds(),
            )
        }
        val openState = noteRepository.noteEditorSession.editorStateFlow.value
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
                updatedAtMillis = n.updatedInstant.toEpochMilliseconds(),
            )
        }
        val deleted = buildList {
            allContainers.filter { it.deletedAt != null }.forEach { c ->
                add(LanDeletedDto("container", c.uuid, c.deletedAt!!.toEpochMilliseconds()))
            }
            allFolders.filter { it.deletedAt != null }.forEach { f ->
                add(LanDeletedDto("folder", f.uuid, f.deletedAt!!.toEpochMilliseconds()))
            }
            allNotes.filter { it.deletedAt != null }.forEach { n ->
                add(LanDeletedDto("note", n.uuid, n.deletedAt!!.toEpochMilliseconds()))
            }
        }
        return LanMessage.SpaceStructureDelta(
            roomUuid = space.uuid,
            roomName = space.name,
            accentColor = space.accentColor?.name,
            containers = liveContainers,
            folders = liveFolders,
            notes = liveNotes,
            deleted = deleted,
            senderDeviceId = transport.localDeviceId,
        )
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

    private suspend fun requestMissingAttachments(session: PeerSession, names: Set<String>) {
        if (names.isEmpty()) return
        val mgr = storage ?: return
        val baseDir = mgr.getStoragePath()
        for (name in names) {
            if (!STORED_NAME.matches(name)) continue
            val path = "$baseDir/$name"
            val exists = runCatching { mgr.fileExists(path) }.getOrDefault(false)
            if (exists) continue
            val reqKey = session.roomUuid to name
            val shouldRequest = attachmentMutex.withLock {
                requestedAttachments.add(reqKey)
            }
            if (shouldRequest) {
                runCatching {
                    session.connection.send(encodeLanMessage(LanMessage.AttachmentRequest(session.roomUuid, name)))
                }
            }
        }
    }

    private suspend fun sendAttachmentChunks(session: PeerSession, storedName: String) {
        if (!STORED_NAME.matches(storedName)) return
        val mgr = storage ?: return
        val path = "${mgr.getStoragePath()}/$storedName"
        val size = runCatching { mgr.fileSize(path) }.getOrNull() ?: return
        if (size <= 0L || size > LAN_MAX_ATTACHMENT_BYTES) return
        val totalChunks = ((size + LAN_ATTACHMENT_CHUNK_BYTES - 1) / LAN_ATTACHMENT_CHUNK_BYTES).toInt().coerceAtLeast(1)
        var offset = 0L
        for (chunkIdx in 0 until totalChunks) {
            val len = minOf(LAN_ATTACHMENT_CHUNK_BYTES.toLong(), size - offset).toInt()
            val bytes = runCatching { mgr.readPiece(path, offset, len) }.getOrNull() ?: return
            offset += bytes.size
            val chunkMsg = LanMessage.AttachmentChunk(
                roomUuid = session.roomUuid,
                storedName = storedName,
                chunkIndex = chunkIdx,
                totalChunks = totalChunks,
                dataBase64 = Base64.encode(bytes),
            )
            session.connection.send(encodeLanMessage(chunkMsg))
        }
    }

    private suspend fun receiveAttachmentChunk(chunk: LanMessage.AttachmentChunk) {
        if (!STORED_NAME.matches(chunk.storedName)) return
        if (chunk.totalChunks <= 0 || chunk.chunkIndex !in 0 until chunk.totalChunks) return
        if (chunk.totalChunks.toLong() * LAN_ATTACHMENT_CHUNK_BYTES > LAN_MAX_ATTACHMENT_BYTES + LAN_ATTACHMENT_CHUNK_BYTES) return
        val mgr = storage ?: return
        val bytes = runCatching { Base64.decode(chunk.dataBase64) }.getOrNull() ?: return

        val completed: ByteArray? = attachmentMutex.withLock {
            val key = chunk.roomUuid to chunk.storedName
            val acc = incomingAttachments.getOrPut(key) { ChunkAccumulator(chunk.totalChunks) }
            if (acc.totalChunks != chunk.totalChunks) {
                incomingAttachments[key] = ChunkAccumulator(chunk.totalChunks).also { it.chunks[chunk.chunkIndex] = bytes }
                null
            } else {
                acc.chunks[chunk.chunkIndex] = bytes
                if (acc.chunks.size == acc.totalChunks) {
                    incomingAttachments.remove(key)
                    requestedAttachments.remove(key)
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
            runCatching { mgr.saveFileNamed(chunk.storedName, completed) }
        }
    }

    private suspend fun refreshCachedAnnouncements() {
        cachedAnnouncements = spaceDao.liveSpaces()
            .filter { it.isLanSpace }
            .map { s ->
                LanRoomAnnouncement(
                    roomUuid = s.uuid,
                    roomName = s.name,
                    accentColor = s.accentColor?.name,
                    hostDeviceId = transport.localDeviceId,
                )
            }
    }

    private suspend fun sendHello(session: PeerSession, space: SpaceEntity) {
        sendHello(session, space.name, space.accentColor?.name)
    }

    private suspend fun sendHello(session: PeerSession, roomName: String, accentColor: String?) {
        val hello = LanMessage.Hello(
            deviceId = transport.localDeviceId,
            deviceName = transport.localDeviceName,
            roomUuid = session.roomUuid,
            roomName = roomName,
            accentColor = accentColor,
            tcpPort = transport.tcpPort,
        )
        session.connection.send(encodeLanMessage(hello))
    }

    private suspend fun broadcastToRoom(roomUuid: String, frame: ByteArray) {
        val sessions = roomSessions(roomUuid)
        for (s in sessions) {
            runCatching { s.connection.send(frame) }
        }
    }

    private suspend fun roomSessions(roomUuid: String): List<PeerSession> = sessionsMutex.withLock {
        sessionsByRoom[roomUuid]?.values?.toList().orEmpty()
    }

    private suspend fun hasSession(roomUuid: String, peerDeviceId: String): Boolean = sessionsMutex.withLock {
        sessionsByRoom[roomUuid]?.containsKey(peerDeviceId) == true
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
            existing.connection.close()
        }
        map[session.peerDeviceId] = session
        updateRoomStatusLocked()
        true
    }

    private suspend fun unregisterSession(session: PeerSession) {
        sessionsMutex.withLock {
            val map = sessionsByRoom[session.roomUuid] ?: return@withLock
            if (map[session.peerDeviceId] === session) {
                map.remove(session.peerDeviceId)
                if (map.isEmpty()) sessionsByRoom.remove(session.roomUuid)
                updateRoomStatusLocked()
            }
        }
        removeRemoteCursor(session.roomUuid, session.peerDeviceId)
    }

    private suspend fun closeSessionsForRoom(roomUuid: String) {
        flushAllPendingRemotePersists()
        sessionsMutex.withLock {
            sessionsByRoom.remove(roomUuid)?.values?.forEach { it.connection.close() }
            updateRoomStatusLocked()
        }
        removeRemoteCursorsForRoom(roomUuid)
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
