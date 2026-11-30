package com.melanoxy.noteelus.data.lan

import com.melanoxy.noteelus.data.drive.STORED_NAME
import com.melanoxy.noteelus.data.drive.attachmentNamesOf
import com.melanoxy.noteelus.data.drive.autoMergeSharedNoteText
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
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.services.FileStorageManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.io.encoding.Base64
import kotlin.time.Clock
import kotlin.time.Instant

private const val EDITOR_PATCH_DEBOUNCE_MS = 150L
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

        backgroundJobs += scope.launch {
            noteRepository.noteEditorSession.editorStateFlow
                .map { it.noteId to it.textFieldValue.text }
                .distinctUntilChanged()
                .debounce(EDITOR_PATCH_DEBOUNCE_MS)
                .collect { (noteId, text) ->
                    if (noteId != null) {
                        onLocalOpenNoteEdited(noteId, text)
                    }
                }
        }

        backgroundJobs += scope.launch {
            noteRepository.getSpacesTreeFlow()
                .debounce(STRUCTURE_SYNC_DEBOUNCE_MS)
                .collect { tree ->
                    onSpacesTreeChanged(tree)
                }
        }
    }

    fun stop() {
        started = false
        backgroundJobs.forEach { it.cancel() }
        backgroundJobs.clear()
        scope.launch(NonCancellable) {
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

    private suspend fun onLocalOpenNoteEdited(noteId: Long, liveText: String) {
        val note = sharedDao.noteById(noteId)?.takeIf { it.deletedAt == null && it.holdsItsText && !it.waitsForSeal } ?: return
        val folder = note.folderId?.let { sharedDao.folderById(it) }
        val containerId = note.containerId ?: folder?.containerId
        val container = containerId?.let { sharedDao.containerById(it) }
        if (container?.isEncrypted == true) return
        val spaceId = container?.spaceId ?: folder?.spaceId ?: return
        val space = spaceDao.spaceById(spaceId)?.takeIf { it.isLanSpace && it.deletedAt == null } ?: return

        val newMd5 = md5Hex(liveText)
        val prevMd5 = lastSyncedMd5ByNoteUuid[note.uuid]
        if (prevMd5 == newMd5) return

        val patch = LanMessage.NoteContentPatch(
            roomUuid = space.uuid,
            noteUuid = note.uuid,
            title = note.title,
            content = liveText,
            baseContentMd5 = prevMd5 ?: md5Hex(note.content),
            updatedAtMillis = maxOf(clock.now().toEpochMilliseconds(), note.updatedInstant.toEpochMilliseconds()),
            senderDeviceId = transport.localDeviceId,
        )
        lastSyncedMd5ByNoteUuid[note.uuid] = newMd5
        lastSyncedContentByNoteUuid[note.uuid] = liveText
        broadcastToRoom(space.uuid, encodeLanMessage(patch))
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
            noteRepository.noteEditorSession.holdForDrive {
                val existing = sealedDao.noteByUuid(patch.noteUuid)?.takeIf {
                    it.deletedAt == null && it.holdsItsText && !it.waitsForSeal
                } ?: return@holdForDrive

                val openNoteId = noteRepository.noteEditorSession.openNoteId
                val currentText = if (openNoteId == existing.id) {
                    noteRepository.noteEditorSession.editorStateFlow.value.textFieldValue.text
                } else {
                    existing.content
                }
                val currentMd5 = md5Hex(currentText)
                val patchMd5 = md5Hex(patch.content)
                if (currentMd5 == patchMd5 && existing.title == patch.title) {
                    lastSyncedMd5ByNoteUuid[patch.noteUuid] = currentMd5
                    lastSyncedContentByNoteUuid[patch.noteUuid] = currentText
                    return@holdForDrive
                }

                val cachedBase = lastSyncedContentByNoteUuid[patch.noteUuid]
                val baseText = when {
                    cachedBase != null && md5Hex(cachedBase) == patch.baseContentMd5 -> cachedBase
                    patch.baseContentMd5 == currentMd5 -> currentText
                    md5Hex(existing.content) == patch.baseContentMd5 -> existing.content
                    else -> null
                }

                val localUpdatedMs = existing.updatedInstant.toEpochMilliseconds()
                val mergedContent = autoMergeSharedNoteText(
                    base = baseText,
                    mine = currentText,
                    theirs = patch.content,
                    mineUpdatedAt = localUpdatedMs,
                    theirsUpdatedAt = patch.updatedAtMillis,
                )
                val mergedTitle = if (
                    patch.title.isNotBlank() &&
                    patch.title != existing.title &&
                    (patch.baseContentMd5 == currentMd5 || patch.updatedAtMillis > localUpdatedMs)
                ) {
                    patch.title
                } else {
                    existing.title
                }
                val mergedMd5 = md5Hex(mergedContent)
                lastSyncedMd5ByNoteUuid[patch.noteUuid] = mergedMd5
                lastSyncedContentByNoteUuid[patch.noteUuid] = mergedContent

                if (mergedContent != currentText && openNoteId == existing.id) {
                    noteRepository.noteEditorSession.applyLiveRemoteText(existing.id, currentText, mergedContent)
                }
                if (mergedContent != existing.content || mergedTitle != existing.title) {
                    sharedDao.updateNoteFromShared(
                        id = existing.id,
                        title = mergedTitle,
                        content = mergedContent,
                        folderId = existing.folderId,
                        containerId = existing.containerId,
                        position = existing.position,
                        deletedAt = null,
                        updatedAt = maxOf(clock.now().toEpochMilliseconds(), patch.updatedAtMillis),
                    )
                }
                missingAttachments = attachmentNamesOf(mergedContent)
            }
        }
        requestMissingAttachments(senderSession, missingAttachments)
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
                        val currentText = if (openId == existing.id) {
                            noteRepository.noteEditorSession.editorStateFlow.value.textFieldValue.text
                        } else {
                            existing.content
                        }
                        val localUpdatedMs = existing.updatedInstant.toEpochMilliseconds()
                        val mergedContent = if (existing.deletedAt != null) {
                            dto.content
                        } else if (md5Hex(currentText) == md5Hex(dto.content)) {
                            currentText
                        } else {
                            val base = lastSyncedContentByNoteUuid[dto.uuid]
                            autoMergeSharedNoteText(
                                base = base,
                                mine = currentText,
                                theirs = dto.content,
                                mineUpdatedAt = localUpdatedMs,
                                theirsUpdatedAt = dto.updatedAtMillis,
                            )
                        }
                        val mergedTitle = if (
                            dto.title.isNotBlank() &&
                            dto.title != existing.title &&
                            (lastSyncedMd5ByNoteUuid[dto.uuid] == md5Hex(currentText) || dto.updatedAtMillis > localUpdatedMs)
                        ) {
                            dto.title
                        } else {
                            existing.title
                        }
                        lastSyncedMd5ByNoteUuid[dto.uuid] = md5Hex(mergedContent)
                        lastSyncedContentByNoteUuid[dto.uuid] = mergedContent
                        if (mergedContent != currentText && openId == existing.id) {
                            noteRepository.noteEditorSession.applyLiveRemoteText(existing.id, currentText, mergedContent)
                        }
                        sharedDao.updateNoteFromShared(
                            id = existing.id,
                            title = mergedTitle,
                            content = mergedContent,
                            folderId = targetFolderId,
                            containerId = targetContainerId,
                            position = dto.position,
                            deletedAt = null,
                            updatedAt = maxOf(localUpdatedMs, dto.updatedAtMillis),
                        )
                        missingAttachments += attachmentNamesOf(mergedContent)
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
        val liveNotes = allNotes.filter { it.deletedAt == null }.map { n ->
            LanNoteDto(
                uuid = n.uuid,
                title = n.title,
                content = n.content,
                contentMd5 = md5Hex(n.content),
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
            append("N:").append(n.uuid).append(':').append(n.title).append(':').append(n.contentMd5).append(':').append(n.folderUuid).append(':').append(n.containerUuid).append(':').append(n.position).append(';')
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
    }

    private suspend fun closeSessionsForRoom(roomUuid: String) {
        sessionsMutex.withLock {
            sessionsByRoom.remove(roomUuid)?.values?.forEach { it.connection.close() }
            updateRoomStatusLocked()
        }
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
