package com.melanoxy.noteelus.data.lan

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.data.drive.AttachmentTransfer
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.isLanSpace
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.MoveDirection
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.allNotes
import com.melanoxy.noteelus.data.lock.InMemoryLockStore
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import com.melanoxy.noteelus.data.services.InMemoryFileStorageManager
import com.melanoxy.noteelus.data.services.NoteVersionHistoryStore
import com.melanoxy.noteelus.ui.theme.AppearanceState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.io.encoding.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.withTimeoutOrNull

class FakeClock(var nowMillis: Long) : Clock {
    override fun now(): Instant = Instant.fromEpochMilliseconds(nowMillis)
}

class InMemoryLanNetwork {
    private val transports = linkedMapOf<String, FakeLanTransport>()
    private val connections = mutableListOf<Pair<String, ChannelLanConnection>>()
    private val recordedFrames = mutableListOf<ByteArray>()

    @Synchronized
    fun clearRecordedFrames() {
        recordedFrames.clear()
    }

    @Synchronized
    fun recordedFramesSnapshot(): List<ByteArray> = recordedFrames.toList()

    @Synchronized
    fun recordFrame(frame: ByteArray) {
        recordedFrames += frame
    }

    // The devices these ids name are off the network: nobody sees or reaches them
    private var awayIds: Set<String> = emptySet()

    // Frames are taken by the sender's socket and never arrive, as when the Wi-Fi has just gone
    @Volatile
    var isLosingFrames = false

    @Synchronized
    fun setAway(vararg ids: String) {
        awayIds = ids.toSet()
        isLosingFrames = false
        val (cut, kept) = connections.partition { it.first in awayIds || it.second.peerId in awayIds }
        cut.forEach { (_, conn) -> conn.close() }
        connections.clear()
        connections += kept
        broadcastPeers()
    }

    @Synchronized
    fun register(transport: FakeLanTransport) {
        transports[transport.localDeviceId] = transport
        broadcastPeers()
    }

    @Synchronized
    fun broadcastPeers() {
        val now = System.currentTimeMillis()
        for ((id, target) in transports) {
            target.setPeers(
                transports.values
                    .filter { it.localDeviceId != id && it.isStarted && it.localDeviceId !in awayIds && id !in awayIds }
                    .map { peer ->
                        LanPeer(
                            deviceId = peer.localDeviceId,
                            deviceName = peer.localDeviceName,
                            host = peer.localDeviceId,
                            port = peer.tcpPort,
                            activeRooms = peer.currentRooms(),
                            lastSeenMillis = now,
                        )
                    }
            )
        }
    }

    @Synchronized
    fun dropAllConnections() {
        connections.forEach { (_, conn) -> conn.close() }
        connections.clear()
    }

    @Synchronized
    fun connect(host: String, port: Int, callerId: String = ""): Pair<LanConnection, LanConnection>? {
        val target = transports[host] ?: return null
        if (host in awayIds || callerId in awayIds) return null
        if (!target.isStarted || target.tcpPort != port) return null
        val aToB = Channel<ByteArray>(Channel.UNLIMITED)
        val bToA = Channel<ByteArray>(Channel.UNLIMITED)
        val clientSide = ChannelLanConnection("fake-$host", outbound = aToB, inbound = bToA, peerId = callerId, isLosing = ::isLosingFrames, onSend = ::recordFrame)
        val serverSide = ChannelLanConnection("fake-client", outbound = bToA, inbound = aToB, peerId = callerId, isLosing = ::isLosingFrames, onSend = ::recordFrame)
        connections += host to serverSide
        connections += host to clientSide
        target.acceptIncoming(serverSide)
        return clientSide to serverSide
    }

    private class ChannelLanConnection(
        override val remoteHost: String,
        private val outbound: Channel<ByteArray>,
        private val inbound: Channel<ByteArray>,
        val peerId: String,
        private val isLosing: () -> Boolean,
        private val onSend: (ByteArray) -> Unit = {},
    ) : LanConnection {
        override val incoming: Flow<ByteArray> = inbound.receiveAsFlow()
        override suspend fun send(frame: ByteArray) {
            // As a socket does, which writes in withContext
            currentCoroutineContext().ensureActive()
            onSend(frame)
            if (isLosing()) return
            outbound.send(frame)
        }

        override fun close() {
            outbound.close()
            inbound.close()
        }
    }
}

class FakeLanTransport(
    private val network: InMemoryLanNetwork,
    override val localDeviceId: String,
    override val localDeviceName: String,
    override val tcpPort: Int,
) : LanTransport {
    override val isSupported: Boolean = true
    var isStarted: Boolean = false
        private set

    private var roomsProvider: () -> List<LanRoomAnnouncement> = { emptyList() }
    private val peersState = MutableStateFlow<List<LanPeer>>(emptyList())
    override val discoveredPeers: StateFlow<List<LanPeer>> = peersState.asStateFlow()
    private val incomingFlow = MutableSharedFlow<LanConnection>(extraBufferCapacity = 32)
    override val incomingConnections: SharedFlow<LanConnection> = incomingFlow.asSharedFlow()

    override fun start(roomsProvider: () -> List<LanRoomAnnouncement>) {
        this.roomsProvider = roomsProvider
        isStarted = true
        network.register(this)
    }

    override fun stop() {
        isStarted = false
        network.broadcastPeers()
    }

    override fun notifyRoomsChanged() {
        network.broadcastPeers()
    }

    fun currentRooms(): List<LanRoomAnnouncement> = roomsProvider()
    fun setPeers(peers: List<LanPeer>) {
        peersState.value = peers
    }

    fun acceptIncoming(conn: LanConnection) {
        incomingFlow.tryEmit(conn)
    }

    override suspend fun connect(host: String, port: Int): LanConnection? {
        return network.connect(host, port, localDeviceId)?.first
    }
}

class LanSpaceSyncTest {

    private class PeerNode(
        val db: NoteeDatabase,
        val storage: InMemoryFileStorageManager,
        val repo: NoteRepositoryImp,
        val transport: FakeLanTransport,
        val service: LanSpaceService,
        val scope: CoroutineScope,
        val history: NoteVersionHistoryStore,
    ) : AutoCloseable {
        override fun close() {
            runBlocking { service.stopAndAwait() }
            // A query still running when the database closes crashes the test JVM in SQLite
            runBlocking { withTimeoutOrNull(5_000) { scope.coroutineContext[Job]?.cancelAndJoin() } }
            scope.cancel()
            db.close()
        }
    }

    private val toClose = mutableListOf<AutoCloseable>()

    @AfterTest
    fun tearDown() {
        toClose.forEach { it.close() }
        toClose.clear()
    }

    private fun createNode(
        network: InMemoryLanNetwork,
        deviceId: String,
        name: String,
        port: Int,
        clock: Clock = Clock.System,
        keepAliveIntervalMillis: Long = 10_000L,
        attachmentTimeoutMillis: Long = 20_000L,
    ): PeerNode {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val db = inMemoryNoteeDatabase()
        val storage = InMemoryFileStorageManager()
        val repo = NoteRepositoryImp(
            folderDao = db.folderDao(),
            noteDao = db.noteDao(),
            explorerOrderDao = db.explorerOrderDao(),
            trashDao = db.trashDao(),
            containerDao = db.containerDao(),
            applicationScope = scope,
            autosaveDebounceMillis = 60_000,
            appearanceState = AppearanceState(),
            spaceDao = db.spaceDao(),
        )
        val transport = FakeLanTransport(network, deviceId, name, port)
        val keyStore = InMemoryLockStore()
        val history = NoteVersionHistoryStore()
        val service = LanSpaceService(
            transport = transport,
            database = db,
            noteRepository = repo,
            scope = scope,
            storage = storage,
            clock = clock,
            roomKeyStore = keyStore,
            passwordIterations = 100_000,
            keepAliveIntervalMillis = keepAliveIntervalMillis,
            attachmentTimeoutMillis = attachmentTimeoutMillis,
            versionHistory = history,
        )
        service.start()
        return PeerNode(db, storage, repo, transport, service, scope, history).also { toClose += it }
    }

    private suspend fun waitUntil(
        timeoutMs: Long = 5_000L,
        onTimeout: (suspend () -> String)? = null,
        predicate: suspend () -> Boolean,
    ) {
        try {
            withTimeout(timeoutMs) {
                while (!predicate()) {
                    delay(20)
                }
            }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            val extra = onTimeout?.let { runCatching { it() }.getOrNull() }
            if (extra != null) throw AssertionError("Timeout after ${timeoutMs}ms: $extra", e)
            throw e
        }
    }

    @Test
    fun discoveryInviteJoinAndRealTimeBidirectionalAutoMergeWithCaretPreservation(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-a", "MacBook Pro", 5001)
        val bob = createNode(network, "dev-b", "Pixel 9", 5002)

        alice.repo.ensureDefaultSpace("Personal")
        bob.repo.ensureDefaultSpace("Personal")

        // Peer discovery finds Bob
        waitUntil { alice.service.discoveredPeersFlow.value.any { it.deviceId == "dev-b" } }
        val bobPeer = alice.service.discoveredPeersFlow.value.single { it.deviceId == "dev-b" }

        // Alice creates LAN Space & invites Bob
        val aliceSpaceId = alice.service.createLanSpace("Atelier LAN", AccentColor.Blue, invitePeer = bobPeer)
        val aliceSpace = alice.db.spaceDao().spaceById(aliceSpaceId)!!
        assertTrue(aliceSpace.isLanSpace)

        waitUntil { bob.service.pendingInvitesFlow.value.any { it.roomUuid == aliceSpace.uuid } }
        val invite = bob.service.pendingInvitesFlow.value.single { it.roomUuid == aliceSpace.uuid }

        // Bob accepts invite -> joins the exact same LAN Space UUID + default folder synced
        val bobSpaceId = bob.service.acceptInvite(invite)
        val bobSpace = bob.db.spaceDao().spaceById(bobSpaceId)!!
        assertEquals(aliceSpace.uuid, bobSpace.uuid)
        assertTrue(bobSpace.isLanSpace)

        waitUntil {
            (alice.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 1 &&
                (bob.service.roomStatusByUuidFlow.value[bobSpace.uuid]?.connectedCount ?: 0) == 1
        }
        waitUntil {
            bob.repo.getSpacesTreeFlow().first().spaces.any { s ->
                s.space.id == bobSpaceId && s.tree.folders.isNotEmpty()
            }
        }

        // Alice creates a note with 4 lines; Bob receives it in real time
        val aliceFolderId = alice.repo.getSpacesTreeFlow().first().spaces
            .first { it.space.id == aliceSpaceId }.tree.folders.first().folder.id
        val aliceNoteId = alice.repo.createNote(
            place = NotePlace.Folder(aliceFolderId),
            title = "Sprint Notes",
            content = "Line 1\nLine 2\nLine 3\nLine 4",
            uuid = "note-sprint-1",
        )
        alice.repo.openNoteAcrossSpaces(aliceNoteId)

        waitUntil {
            bob.repo.getSpacesTreeFlow().first().spaces
                .firstOrNull { it.space.id == bobSpaceId }?.tree?.allNotes()?.any { it.title == "Sprint Notes" } == true
        }
        val bobNote = bob.repo.getSpacesTreeFlow().first().spaces
            .first { it.space.id == bobSpaceId }.tree.allNotes().first { it.title == "Sprint Notes" }
        bob.repo.openNoteAcrossSpaces(bobNote.id)

        // Alice places her caret at the end of Line 4 and edits Line 4, while Bob edits Line 1 (concurrent patch)
        val aliceBuf = alice.repo.noteEditorSession.editorStateFlow.value.bufferId
        alice.repo.noteEditorSession.edit(aliceBuf) {
            val updated = "Line 1\nLine 2\nLine 3\nLine 4 (Alice)"
            it.copy(text = updated, selection = TextRange(updated.length))
        }
        delay(250) // let debounced patch arrive on Bob

        waitUntil {
            bob.db.noteDao().getNoteById(bobNote.id).first()?.content == "Line 1\nLine 2\nLine 3\nLine 4 (Alice)"
        }

        // Now Bob edits Line 1 while Alice's caret is at the end of Line 4 -> Alice's caret shifts smoothly!
        val bobBuf = bob.repo.noteEditorSession.editorStateFlow.value.bufferId
        bob.repo.noteEditorSession.edit(bobBuf) {
            it.copy(text = "Line 1 (Bob)\nLine 2\nLine 3\nLine 4 (Alice)")
        }

        val expectedConverged = "Line 1 (Bob)\nLine 2\nLine 3\nLine 4 (Alice)"
        waitUntil {
            alice.repo.noteEditorSession.editorStateFlow.value.textFieldValue.text == expectedConverged
        }
        assertEquals(
            TextRange(expectedConverged.length),
            alice.repo.noteEditorSession.editorStateFlow.value.textFieldValue.selection,
        )
        assertFalse("<<<<" in expectedConverged)
    }

    @Test
    fun structureSyncAttachmentsValidationAndGoogleDriveIsolation(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-a", "Mac", 5011)
        val bob = createNode(network, "dev-b", "Phone", 5012)

        alice.repo.ensureDefaultSpace("Personal")
        bob.repo.ensureDefaultSpace("Personal")
        val bobPeer = waitUntil { alice.service.discoveredPeersFlow.value.isNotEmpty() }.let {
            alice.service.discoveredPeersFlow.value.single()
        }

        val aliceSpaceId = alice.service.createLanSpace("Collab LAN", invitePeer = bobPeer)
        waitUntil { bob.service.pendingInvitesFlow.value.isNotEmpty() }
        val bobSpaceId = bob.service.acceptInvite(bob.service.pendingInvitesFlow.value.single())

        // Wait for connection + create container, folder, note + attachment on Alice
        waitUntil {
            bob.repo.getSpacesTreeFlow().first().spaces.any { it.space.id == bobSpaceId && it.tree.folders.isNotEmpty() }
        }
        val picName = "11111111-2222-3333-4444-555555555555.png"
        val picBytes = byteArrayOf(10, 20, 30, 40, 50)
        alice.storage.saveFileNamed(picName, picBytes)

        val cId = alice.db.containerDao().insertLast(ContainerEntity(name = "WorkBox", color = ContainerColor.Blue, spaceId = aliceSpaceId))
        val fId = alice.repo.createFolder(FolderEntity(name = "Specs", containerId = cId))
        val badName = "../secret.txt"
        val noteId = alice.repo.createNote(
            place = NotePlace.Folder(fId),
            title = "Assets",
            content = "![photo]($picName)\n![bad]($badName)",
            uuid = "note-assets-1",
        )

        // Verify Bob receives container, folder, note, AND attachment bytes (while ignoring ../secret.txt)
        waitUntil {
            bob.repo.getSpacesTreeFlow().first().spaces
                .firstOrNull { it.space.id == bobSpaceId }
                ?.tree?.containers?.firstOrNull { it.container.name == "WorkBox" }
                ?.folders?.firstOrNull { it.folder.name == "Specs" }
                ?.notes?.any { it.title == "Assets" } == true
        }
        waitUntil {
            bob.storage.fileExists("${bob.storage.getStoragePath()}/$picName")
        }
        assertContentEquals(picBytes, bob.storage.readFile("${bob.storage.getStoragePath()}/$picName"))
        assertFalse(bob.storage.fileExists("${bob.storage.getStoragePath()}/secret.txt"))

        // Verify complete Google Drive isolation: zero LAN Space rows leak into DriveDao!
        assertFalse(alice.db.driveDao().allSpaces().any { it.isLanSpace })
        assertFalse(alice.db.driveDao().allSpacesForAccount("").any { it.isLanSpace })
        val aliceNoteUuid = alice.db.noteDao().getNoteById(noteId).first()!!.uuid
        assertTrue(alice.db.driveDao().allNotesForAccount("").none { it.uuid == aliceNoteUuid })
        val aliceFolderUuid = alice.db.folderDao().getFolderById(fId).first()!!.uuid
        assertTrue(alice.db.driveDao().allFoldersForAccount("").none { it.uuid == aliceFolderUuid })
        val aliceContainerUuid = alice.db.containerDao().getContainerById(cId).first()!!.uuid
        assertTrue(alice.db.driveDao().allContainersForAccount("").none { it.uuid == aliceContainerUuid })
    }

    @Test
    fun desktopLanTransportLoopbackTcpFramingSmokeTest(): Unit = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val t1 = DesktopLanTransport(InMemoryDeviceSettings(), scope, enableUdpDiscovery = false)
        val t2 = DesktopLanTransport(InMemoryDeviceSettings(), scope, enableUdpDiscovery = false)
        try {
            t1.start { emptyList() }
            t2.start { emptyList() }
            assertTrue(t1.tcpPort in 1..65535)
            assertTrue(t2.tcpPort in 1..65535)

            val received = CompletableDeferred<LanMessage>()
            val collectorJob = scope.launch {
                val incomingConn = t1.incomingConnections.first()
                incomingConn.incoming.collect { frame ->
                    val decoded = decodeLanMessage(frame)
                    if (decoded != null && !received.isCompleted) {
                        received.complete(decoded)
                        incomingConn.send(encodeLanMessage(LanMessage.Pong(99L)))
                    }
                }
            }

            val outbound = assertNotNull(t2.connect("127.0.0.1", t1.tcpPort))
            val pong = CompletableDeferred<LanMessage>()
            val outboundJob = scope.launch {
                outbound.incoming.collect { frame ->
                    decodeLanMessage(frame)?.let { if (!pong.isCompleted) pong.complete(it) }
                }
            }

            outbound.send(encodeLanMessage(LanMessage.Ping(42L)))
            assertEquals(LanMessage.Ping(42L), withTimeout(3_000L) { received.await() })
            assertEquals(LanMessage.Pong(99L), withTimeout(3_000L) { pong.await() })

            outbound.close()
            outboundJob.cancel()
            collectorJob.cancel()
        } finally {
            t1.stop()
            t2.stop()
            scope.cancel()
        }
    }

    @Test
    fun realTimeRemoteCursorSyncSameLineMergeImePreservationAndLocalShift(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-a", "MacBook", 5021)
        val bob = createNode(network, "dev-b", "Pixel", 5022)

        alice.repo.ensureDefaultSpace("Personal")
        bob.repo.ensureDefaultSpace("Personal")

        waitUntil { alice.service.discoveredPeersFlow.value.any { it.deviceId == "dev-b" } }
        val bobPeer = alice.service.discoveredPeersFlow.value.single { it.deviceId == "dev-b" }
        val aliceSpaceId = alice.service.createLanSpace("Live Cursor LAN", invitePeer = bobPeer)
        val aliceSpace = alice.db.spaceDao().spaceById(aliceSpaceId)!!

        waitUntil { bob.service.pendingInvitesFlow.value.any { it.roomUuid == aliceSpace.uuid } }
        val bobSpaceId = bob.service.acceptInvite(bob.service.pendingInvitesFlow.value.single())

        waitUntil {
            bob.repo.getSpacesTreeFlow().first().spaces.any { s ->
                s.space.id == bobSpaceId && s.tree.folders.isNotEmpty()
            }
        }

        val aliceFolderId = alice.repo.getSpacesTreeFlow().first().spaces
            .first { it.space.id == aliceSpaceId }.tree.folders.first().folder.id
        val aliceNoteId = alice.repo.createNote(
            place = NotePlace.Folder(aliceFolderId),
            title = "Shared",
            content = "Alpha Bravo Charlie",
            uuid = "note-cursor-1",
        )
        alice.repo.openNoteAcrossSpaces(aliceNoteId)

        waitUntil {
            bob.repo.getSpacesTreeFlow().first().spaces
                .firstOrNull { it.space.id == bobSpaceId }?.tree?.allNotes()?.any { it.uuid == "note-cursor-1" } == true
        }
        val bobNote = bob.repo.getSpacesTreeFlow().first().spaces
            .first { it.space.id == bobSpaceId }.tree.allNotes().first { it.uuid == "note-cursor-1" }
        bob.repo.openNoteAcrossSpaces(bobNote.id)

        // Alice selects "Bravo" (6..11) in the source editor -> Bob receives Alice's live cursor & selection
        val aliceBuf = alice.repo.noteEditorSession.editorStateFlow.value.bufferId
        alice.repo.noteEditorSession.edit(aliceBuf) {
            it.copy(selection = TextRange(6, 11))
        }
        waitUntil {
            bob.service.remoteCursorsFlow.value.any {
                it.deviceId == "dev-a" && it.noteUuid == "note-cursor-1" && it.selectionStart == 6 && it.selectionEnd == 11
            }
        }

        // Bob has an active IME composition on "Charlie" (12..19) and types nothing yet;
        // Alice inserts "XYZ " at the very beginning (index 0) -> Bob's text merges cleanly,
        // Bob's IME composition shifts to 16..23 without being wiped, and Alice's cursor shifts with her edit.
        val bobBuf = bob.repo.noteEditorSession.editorStateFlow.value.bufferId
        bob.repo.noteEditorSession.edit(bobBuf) {
            it.copy(selection = TextRange(19), composition = TextRange(12, 19))
        }
        alice.repo.noteEditorSession.edit(aliceBuf) {
            val updated = "XYZ Alpha Bravo Charlie"
            it.copy(text = updated, selection = TextRange(4))
        }

        waitUntil {
            bob.repo.noteEditorSession.editorStateFlow.value.textFieldValue.text == "XYZ Alpha Bravo Charlie"
        }
        val bobAfterAliceEdit = bob.repo.noteEditorSession.editorStateFlow.value.textFieldValue
        assertEquals(TextRange(23), bobAfterAliceEdit.selection)
        assertEquals(TextRange(16, 23), bobAfterAliceEdit.composition)
        waitUntil {
            bob.service.remoteCursorsFlow.value.any {
                it.deviceId == "dev-a" && it.selectionStart == 4 && it.selectionEnd == 4
            }
        }

        // Now Bob moves his cursor via the rendered pane (`updatePaneCursor`) and types at the end of the SAME line
        // while Alice's cursor is at offset 4 -> Alice's view immediately shifts Bob's cursor or preserves hers!
        bob.repo.noteEditorSession.updatePaneCursor(bobBuf, 23, 23)
        waitUntil {
            alice.service.remoteCursorsFlow.value.any {
                it.deviceId == "dev-b" && it.selectionStart == 23 && it.selectionEnd == 23
            }
        }

        // Local typing before remote echo shifts Bob's stored cursor for Alice when Alice types before Bob's caret
        alice.repo.noteEditorSession.edit(aliceBuf) {
            val updated = "12345 XYZ Alpha Bravo Charlie"
            it.copy(text = updated, selection = TextRange(6))
        }
        waitUntil {
            alice.service.remoteCursorsFlow.value.firstOrNull { it.deviceId == "dev-b" }?.selectionEnd == 29
        }

        // Alice opens a different note -> Alice's cursor disappears from note-cursor-1 on Bob
        val otherNoteId = alice.repo.createNote(
            place = NotePlace.Folder(aliceFolderId),
            title = "Other",
            content = "Second",
            uuid = "note-cursor-2",
        )
        alice.repo.openNoteAcrossSpaces(otherNoteId)
        waitUntil {
            bob.service.remoteCursorsFlow.value.none { it.deviceId == "dev-a" && it.noteUuid == "note-cursor-1" }
        }

        // Bob disconnects -> Bob's cursor disappears immediately on Alice
        bob.service.stop()
        waitUntil {
            alice.service.remoteCursorsFlow.value.none { it.deviceId == "dev-b" }
        }
    }

    @Test
    fun attachmentTransferLifecycleRetryAndReconnectRecovery(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-att-a", "Mac", 5031)
        val bob = createNode(network, "dev-att-b", "Phone", 5032)

        alice.repo.ensureDefaultSpace("Personal")
        bob.repo.ensureDefaultSpace("Personal")
        waitUntil { alice.service.discoveredPeersFlow.value.any { it.deviceId == "dev-att-b" } }
        val bobPeer = alice.service.discoveredPeersFlow.value.single { it.deviceId == "dev-att-b" }

        val aliceSpaceId = alice.service.createLanSpace("Files LAN", invitePeer = bobPeer)
        val aliceSpace = alice.db.spaceDao().spaceById(aliceSpaceId)!!
        waitUntil { bob.service.pendingInvitesFlow.value.any { it.roomUuid == aliceSpace.uuid } }
        val bobSpaceId = bob.service.acceptInvite(bob.service.pendingInvitesFlow.value.single())

        waitUntil {
            bob.repo.getSpacesTreeFlow().first().spaces.any { it.space.id == bobSpaceId && it.tree.folders.isNotEmpty() }
        }

        // Alice references pic1 BEFORE saving its bytes -> Bob receives AttachmentUnavailable -> Failed
        val pic1 = "aaaaaaaa-1111-2222-3333-444444444444.png"
        val pic1Bytes = byteArrayOf(1, 2, 3, 4, 5, 6)
        val aliceFolderId = alice.repo.getSpacesTreeFlow().first().spaces
            .first { it.space.id == aliceSpaceId }.tree.folders.first().folder.id
        alice.repo.createNote(
            place = NotePlace.Folder(aliceFolderId),
            title = "Media Note",
            content = "![photo]($pic1)",
            uuid = "note-att-1",
        )

        waitUntil {
            bob.service.attachmentTransfersFlow.value[pic1] == AttachmentTransfer.Failed
        }
        val bobNote = bob.repo.getSpacesTreeFlow().first().spaces
            .first { it.space.id == bobSpaceId }.tree.allNotes().first { it.uuid == "note-att-1" }

        // Save bytes on Alice and explicitly retry on Bob -> transfer succeeds & increments localMediaVersionFlow
        alice.storage.saveFileNamed(pic1, pic1Bytes)
        val prevMediaVer = bob.service.localMediaVersionFlow.value
        bob.service.requestAttachmentForNote(bobNote.id, pic1, forceRetry = true)

        waitUntil {
            bob.storage.fileExists("${bob.storage.getStoragePath()}/$pic1") &&
                bob.service.attachmentTransfersFlow.value[pic1] == null &&
                bob.service.localMediaVersionFlow.value > prevMediaVer
        }
        assertContentEquals(pic1Bytes, bob.storage.readFile("${bob.storage.getStoragePath()}/$pic1"))

        // Now create pic2 unavailable, let it fail, put pic2 on Alice, drop & reconnect -> auto-recovers!
        val pic2 = "bbbbbbbb-1111-2222-3333-444444444444.png"
        val pic2Bytes = byteArrayOf(9, 8, 7, 6)
        alice.repo.createNote(
            place = NotePlace.Folder(aliceFolderId),
            title = "Media Note 2",
            content = "![photo2]($pic2)",
            uuid = "note-att-2",
        )
        waitUntil(onTimeout = {
            val bobNotes = bob.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == bobSpaceId }.tree.allNotes().map { it.uuid }
            "transfers=${bob.service.attachmentTransfersFlow.value}, bobNotes=$bobNotes, aliceConnected=${alice.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount}, bobConnected=${bob.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount}"
        }) {
            bob.service.attachmentTransfersFlow.value[pic2] == AttachmentTransfer.Failed
        }

        alice.storage.saveFileNamed(pic2, pic2Bytes)
        network.dropAllConnections()
        waitUntil {
            (bob.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 0 &&
                (alice.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 0
        }
        delay(10)
        // Trigger peer discovery broadcast to re-establish session
        network.broadcastPeers()
        waitUntil {
            bob.storage.fileExists("${bob.storage.getStoragePath()}/$pic2") &&
                bob.service.attachmentTransfersFlow.value[pic2] == null
        }
        assertContentEquals(pic2Bytes, bob.storage.readFile("${bob.storage.getStoragePath()}/$pic2"))
    }

    @Test
    fun folderMovesAndContainerNoteReorderSyncConverge(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-tree-a", "Mac", 5041)
        val bob = createNode(network, "dev-tree-b", "Phone", 5042)

        alice.repo.ensureDefaultSpace("Personal")
        bob.repo.ensureDefaultSpace("Personal")
        waitUntil { alice.service.discoveredPeersFlow.value.any { it.deviceId == "dev-tree-b" } }
        val bobPeer = alice.service.discoveredPeersFlow.value.single { it.deviceId == "dev-tree-b" }

        val aliceSpaceId = alice.service.createLanSpace("Tree LAN", invitePeer = bobPeer)
        val aliceSpace = alice.db.spaceDao().spaceById(aliceSpaceId)!!
        waitUntil { bob.service.pendingInvitesFlow.value.any { it.roomUuid == aliceSpace.uuid } }
        val bobSpaceId = bob.service.acceptInvite(bob.service.pendingInvitesFlow.value.single())

        waitUntil {
            bob.repo.getSpacesTreeFlow().first().spaces.any { it.space.id == bobSpaceId && it.tree.folders.isNotEmpty() }
        }

        val c1 = alice.db.containerDao().insertLast(ContainerEntity(name = "Box A", color = ContainerColor.Blue, spaceId = aliceSpaceId, uuid = "c-1"))
        val c2 = alice.db.containerDao().insertLast(ContainerEntity(name = "Box B", color = ContainerColor.Green, spaceId = aliceSpaceId, uuid = "c-2"))
        val rootFolderId = alice.repo.getSpacesTreeFlow().first().spaces
            .first { it.space.id == aliceSpaceId }.tree.folders.first().folder.id
        val rootFolderUuid = alice.db.folderDao().getFolderById(rootFolderId).first()!!.uuid
        val n1 = alice.repo.createNote(NotePlace.Folder(rootFolderId), "Note 1", "one", uuid = "n-1")
        val n2 = alice.repo.createNote(NotePlace.Folder(rootFolderId), "Note 2", "two", uuid = "n-2")

        waitUntil {
            val bobTree = bob.repo.getSpacesTreeFlow().first().spaces.firstOrNull { it.space.id == bobSpaceId }?.tree
            bobTree != null && bobTree.containers.size == 2 && bobTree.folders.firstOrNull()?.notes?.size == 2
        }

        // Move root folder INTO container c1, reorder containers (c2 before c1), and reorder notes (n2 before n1)
        alice.db.explorerOrderDao().moveFolderTo(rootFolderId, c1, kotlin.time.Clock.System.now())
        alice.repo.moveContainer(c2, MoveDirection.Up)
        alice.repo.moveNote(n2, MoveDirection.Up)

        waitUntil(onTimeout = {
            val bobTree = bob.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == bobSpaceId }.tree
            val aliceTree = alice.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == aliceSpaceId }.tree
            "aliceContainers=${aliceTree.containers.map { it.container.uuid to it.folders.map { f -> f.folder.uuid to f.notes.map { n -> n.uuid } } }}, " +
                "bobContainers=${bobTree.containers.map { it.container.uuid to it.folders.map { f -> f.folder.uuid to f.notes.map { n -> n.uuid } } }}, " +
                "bobRootFolders=${bobTree.folders.map { it.folder.uuid to it.notes.map { n -> n.uuid } }}"
        }) {
            val bobTree = bob.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == bobSpaceId }.tree
            val boxA = bobTree.containers.firstOrNull { it.container.uuid == "c-1" }
            val movedFolder = boxA?.folders?.firstOrNull { it.folder.uuid == rootFolderUuid }
            bobTree.folders.none { it.folder.uuid == rootFolderUuid } &&
                bobTree.containers.map { it.container.uuid } == listOf("c-2", "c-1") &&
                movedFolder?.notes?.map { it.uuid } == listOf("n-2", "n-1")
        }

        // Move folder BACK to root of LAN space
        alice.db.explorerOrderDao().moveFolderTo(rootFolderId, null, kotlin.time.Clock.System.now(), spaceId = aliceSpaceId)
        waitUntil {
            val bobTree = bob.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == bobSpaceId }.tree
            bobTree.folders.any { it.folder.uuid == rootFolderUuid } &&
                bobTree.containers.first { it.container.uuid == "c-1" }.folders.none { it.folder.uuid == rootFolderUuid }
        }
    }

    @Test
    fun deleteAndMutateWith60sClockSkewNeverResurrects(): Unit = runBlocking {
        val baseTime = System.currentTimeMillis()
        val aliceClock = FakeClock(baseTime + 60_000L) // Alice's clock is 60s ahead of Bob
        val bobClock = FakeClock(baseTime)
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-skew-a", "Mac", 5051, clock = aliceClock)
        val bob = createNode(network, "dev-skew-b", "Phone", 5052, clock = bobClock)

        alice.repo.ensureDefaultSpace("Personal")
        bob.repo.ensureDefaultSpace("Personal")
        waitUntil { alice.service.discoveredPeersFlow.value.any { it.deviceId == "dev-skew-b" } }
        val bobPeer = alice.service.discoveredPeersFlow.value.single { it.deviceId == "dev-skew-b" }

        val aliceSpaceId = alice.service.createLanSpace("Skew LAN", invitePeer = bobPeer)
        val aliceSpace = alice.db.spaceDao().spaceById(aliceSpaceId)!!
        waitUntil { bob.service.pendingInvitesFlow.value.any { it.roomUuid == aliceSpace.uuid } }
        val bobSpaceId = bob.service.acceptInvite(bob.service.pendingInvitesFlow.value.single())

        waitUntil {
            bob.repo.getSpacesTreeFlow().first().spaces.any { it.space.id == bobSpaceId && it.tree.folders.isNotEmpty() }
        }

        val aliceFolderId = alice.repo.getSpacesTreeFlow().first().spaces
            .first { it.space.id == aliceSpaceId }.tree.folders.first().folder.id
        alice.repo.createNote(NotePlace.Folder(aliceFolderId), "To Delete", "bye", uuid = "note-skew-del")
        alice.repo.createNote(NotePlace.Folder(aliceFolderId), "To Rename", "keep", uuid = "note-skew-ren")

        waitUntil {
            val notes = bob.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == bobSpaceId }.tree.allNotes()
            notes.any { it.uuid == "note-skew-del" } && notes.any { it.uuid == "note-skew-ren" }
        }

        val bobNotes = bob.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == bobSpaceId }.tree.allNotes()
        val bobDelNote = bobNotes.first { it.uuid == "note-skew-del" }
        val bobRenNote = bobNotes.first { it.uuid == "note-skew-ren" }

        // Bob (whose clock is 60s behind Alice) deletes one note and renames the other
        bob.repo.deleteNote(bobDelNote.id)
        bob.repo.renameNote(bobRenNote.id, "Renamed By Bob")

        waitUntil {
            val notes = alice.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == aliceSpaceId }.tree.allNotes()
            notes.none { it.uuid == "note-skew-del" } &&
                notes.firstOrNull { it.uuid == "note-skew-ren" }?.title == "Renamed By Bob"
        }

        // Alice triggers another tree change; deleted note must NEVER resurrect on either peer
        alice.repo.createNote(NotePlace.Folder(aliceFolderId), "Fresh Note", "hi", uuid = "note-skew-fresh")
        waitUntil {
            bob.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == bobSpaceId }.tree.allNotes()
                .any { it.uuid == "note-skew-fresh" }
        }
        delay(300)
        assertTrue(alice.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == aliceSpaceId }.tree.allNotes().none { it.uuid == "note-skew-del" })
        assertTrue(bob.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == bobSpaceId }.tree.allNotes().none { it.uuid == "note-skew-del" })
    }

    @Test
    fun leaveAndRejoinLanSpaceDoesNotWipeRoom(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-leave-a", "Mac", 5061)
        val bob = createNode(network, "dev-leave-b", "Phone", 5062)

        alice.repo.ensureDefaultSpace("Personal")
        bob.repo.ensureDefaultSpace("Personal")
        waitUntil { alice.service.discoveredPeersFlow.value.any { it.deviceId == "dev-leave-b" } }
        val bobPeer = alice.service.discoveredPeersFlow.value.single { it.deviceId == "dev-leave-b" }

        val aliceSpaceId = alice.service.createLanSpace("Rejoin LAN", invitePeer = bobPeer)
        val aliceSpace = alice.db.spaceDao().spaceById(aliceSpaceId)!!
        waitUntil { bob.service.pendingInvitesFlow.value.any { it.roomUuid == aliceSpace.uuid } }
        val bobSpaceId = bob.service.acceptInvite(bob.service.pendingInvitesFlow.value.single())

        waitUntil {
            bob.repo.getSpacesTreeFlow().first().spaces.any { it.space.id == bobSpaceId && it.tree.folders.isNotEmpty() }
        }
        val aliceFolderId = alice.repo.getSpacesTreeFlow().first().spaces
            .first { it.space.id == aliceSpaceId }.tree.folders.first().folder.id
        alice.repo.createNote(NotePlace.Folder(aliceFolderId), "Precious", "Must survive", uuid = "note-precious-1")

        waitUntil {
            bob.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == bobSpaceId }.tree.allNotes()
                .any { it.uuid == "note-precious-1" }
        }

        // Bob leaves the LAN Space, then rejoins it from Alice's peer announcement
        bob.service.leaveLanSpace(bobSpaceId)
        waitUntil {
            bob.db.spaceDao().liveSpaces().none { it.uuid == aliceSpace.uuid }
        }

        val alicePeer = bob.service.discoveredPeersFlow.value.single { it.deviceId == "dev-leave-a" }
        val roomAnnouncement = alicePeer.activeRooms.single { it.roomUuid == aliceSpace.uuid }
        val rejoinedSpaceId = bob.service.joinLanRoom(roomAnnouncement, alicePeer)

        waitUntil {
            bob.repo.getSpacesTreeFlow().first().spaces
                .firstOrNull { it.space.id == rejoinedSpaceId }?.tree?.allNotes()
                ?.any { it.uuid == "note-precious-1" && it.content == "Must survive" } == true
        }
        delay(300)
        // Alice's note is intact too!
        assertTrue(
            alice.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == aliceSpaceId }
                .tree.allNotes().any { it.uuid == "note-precious-1" && it.content == "Must survive" }
        )
    }

    @Test
    fun moveNoteOutOfLanSpaceToPersonalSpaceDoesNotStealBack(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-move-a", "Mac", 5071)
        val bob = createNode(network, "dev-move-b", "Phone", 5072)

        val personalSpace = alice.repo.ensureDefaultSpace("Personal")
        bob.repo.ensureDefaultSpace("Personal")
        waitUntil { alice.service.discoveredPeersFlow.value.any { it.deviceId == "dev-move-b" } }
        val bobPeer = alice.service.discoveredPeersFlow.value.single { it.deviceId == "dev-move-b" }

        val aliceSpaceId = alice.service.createLanSpace("MoveOut LAN", invitePeer = bobPeer)
        val aliceSpace = alice.db.spaceDao().spaceById(aliceSpaceId)!!
        waitUntil { bob.service.pendingInvitesFlow.value.any { it.roomUuid == aliceSpace.uuid } }
        val bobSpaceId = bob.service.acceptInvite(bob.service.pendingInvitesFlow.value.single())

        waitUntil {
            bob.repo.getSpacesTreeFlow().first().spaces.any { it.space.id == bobSpaceId && it.tree.folders.isNotEmpty() }
        }
        val aliceFolderId = alice.repo.getSpacesTreeFlow().first().spaces
            .first { it.space.id == aliceSpaceId }.tree.folders.first().folder.id
        val noteId = alice.repo.createNote(NotePlace.Folder(aliceFolderId), "Moving Out", "Bye LAN", uuid = "note-moveout-1")

        waitUntil {
            bob.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == bobSpaceId }.tree.allNotes()
                .any { it.uuid == "note-moveout-1" }
        }

        // Alice moves the note out of LAN Space into her Personal Space
        val moveRes = alice.repo.moveNoteToSpace(noteId, personalSpace.id, "copy")
        waitUntil(onTimeout = {
            val aliceLan = alice.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == aliceSpaceId }.tree.allNotes().map { it.uuid }
            val alicePersonal = alice.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == personalSpace.id }.tree.allNotes().map { it.uuid }
            val bobLan = bob.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == bobSpaceId }.tree.allNotes().map { it.uuid }
            "moveRes=$moveRes, aliceLan=$aliceLan, alicePersonal=$alicePersonal, bobLan=$bobLan"
        }) {
            bob.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == bobSpaceId }.tree.allNotes()
                .none { it.uuid == "note-moveout-1" }
        }

        // Bob makes a structural change in LAN Space -> Alice's note stays in Personal Space!
        val bobFolderId = bob.repo.getSpacesTreeFlow().first().spaces
            .first { it.space.id == bobSpaceId }.tree.folders.first().folder.id
        bob.repo.createNote(NotePlace.Folder(bobFolderId), "New In LAN", "hello", uuid = "note-stay-lan")
        waitUntil {
            alice.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == aliceSpaceId }.tree.allNotes()
                .any { it.uuid == "note-stay-lan" }
        }
        assertTrue(
            alice.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == personalSpace.id }
                .tree.allNotes().any { it.uuid == "note-moveout-1" }
        )
        assertTrue(
            alice.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == aliceSpaceId }
                .tree.allNotes().none { it.uuid == "note-moveout-1" }
        )
    }

    @Test
    fun rapidConcurrentEditsWithinThrottleDoNotOverwritePeerText(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-thr-a", "Mac", 5081)
        val bob = createNode(network, "dev-thr-b", "Phone", 5082)

        alice.repo.ensureDefaultSpace("Personal")
        bob.repo.ensureDefaultSpace("Personal")
        waitUntil { alice.service.discoveredPeersFlow.value.any { it.deviceId == "dev-thr-b" } }
        val bobPeer = alice.service.discoveredPeersFlow.value.single { it.deviceId == "dev-thr-b" }

        val aliceSpaceId = alice.service.createLanSpace("Throttle LAN", invitePeer = bobPeer)
        val aliceSpace = alice.db.spaceDao().spaceById(aliceSpaceId)!!
        waitUntil { bob.service.pendingInvitesFlow.value.any { it.roomUuid == aliceSpace.uuid } }
        val bobSpaceId = bob.service.acceptInvite(bob.service.pendingInvitesFlow.value.single())

        waitUntil {
            bob.repo.getSpacesTreeFlow().first().spaces.any { it.space.id == bobSpaceId && it.tree.folders.isNotEmpty() }
        }
        val aliceFolderId = alice.repo.getSpacesTreeFlow().first().spaces
            .first { it.space.id == aliceSpaceId }.tree.folders.first().folder.id
        val aliceNoteId = alice.repo.createNote(
            place = NotePlace.Folder(aliceFolderId),
            title = "Throttle",
            content = "Header\nFooter",
            uuid = "note-thr-1",
        )
        alice.repo.openNoteAcrossSpaces(aliceNoteId)

        waitUntil {
            bob.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == bobSpaceId }.tree.allNotes()
                .any { it.uuid == "note-thr-1" }
        }
        val bobNote = bob.repo.getSpacesTreeFlow().first().spaces
            .first { it.space.id == bobSpaceId }.tree.allNotes().first { it.uuid == "note-thr-1" }
        bob.repo.openNoteAcrossSpaces(bobNote.id)

        val aliceBuf = alice.repo.noteEditorSession.editorStateFlow.value.bufferId
        val bobBuf = bob.repo.noteEditorSession.editorStateFlow.value.bufferId

        // Bob types immediately before Alice sends a rapid local edit during throttle window
        bob.repo.noteEditorSession.edit(bobBuf) {
            it.copy(text = "BOB Header\nFooter", selection = TextRange(4))
        }
        alice.repo.noteEditorSession.edit(aliceBuf) {
            it.copy(text = "Header\nFooter ALICE", selection = TextRange("Header\nFooter ALICE".length))
        }

        waitUntil(
            timeoutMs = 5_000,
            onTimeout = {
                "alice=${alice.repo.noteEditorSession.editorStateFlow.value.textFieldValue.text} " +
                    "bob=${bob.repo.noteEditorSession.editorStateFlow.value.textFieldValue.text}"
            },
        ) {
            val a = alice.repo.noteEditorSession.editorStateFlow.value.textFieldValue.text
            val b = bob.repo.noteEditorSession.editorStateFlow.value.textFieldValue.text
            "BOB" in a && "ALICE" in a && a == b
        }
    }

    @Test
    fun flushForExitPersistsPendingRemoteEditsAndBroadcastsLocalEdits(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-exit-a", "Mac", 5091)
        val bob = createNode(network, "dev-exit-b", "Phone", 5092)

        alice.repo.ensureDefaultSpace("Personal")
        bob.repo.ensureDefaultSpace("Personal")
        waitUntil { alice.service.discoveredPeersFlow.value.any { it.deviceId == "dev-exit-b" } }
        val bobPeer = alice.service.discoveredPeersFlow.value.single { it.deviceId == "dev-exit-b" }

        val aliceSpaceId = alice.service.createLanSpace("Exit LAN", invitePeer = bobPeer)
        val aliceSpace = alice.db.spaceDao().spaceById(aliceSpaceId)!!
        waitUntil { bob.service.pendingInvitesFlow.value.any { it.roomUuid == aliceSpace.uuid } }
        val bobSpaceId = bob.service.acceptInvite(bob.service.pendingInvitesFlow.value.single())

        waitUntil {
            bob.repo.getSpacesTreeFlow().first().spaces.any { it.space.id == bobSpaceId && it.tree.folders.isNotEmpty() }
        }
        val aliceFolderId = alice.repo.getSpacesTreeFlow().first().spaces
            .first { it.space.id == aliceSpaceId }.tree.folders.first().folder.id
        val aliceNoteId = alice.repo.createNote(
            place = NotePlace.Folder(aliceFolderId),
            title = "Exit Note",
            content = "Start",
            uuid = "note-exit-lan-1",
        )
        alice.repo.openNoteAcrossSpaces(aliceNoteId)

        waitUntil {
            bob.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == bobSpaceId }.tree.allNotes()
                .any { it.uuid == "note-exit-lan-1" }
        }
        val bobNote = bob.repo.getSpacesTreeFlow().first().spaces
            .first { it.space.id == bobSpaceId }.tree.allNotes().first { it.uuid == "note-exit-lan-1" }

        // Alice edits and flushes for exit immediately; Bob flushes pending remote DB persist immediately
        val buf = alice.repo.noteEditorSession.editorStateFlow.value.bufferId
        alice.repo.noteEditorSession.edit(buf) { it.copy(text = "Start + local flush") }
        alice.service.flushForExit()

        waitUntil {
            bob.service.flushForExit()
            bob.db.noteDao().getNoteById(bobNote.id).first()?.content == "Start + local flush"
        }
    }

    @Test
    fun flushForExitWaitsForActiveAttachmentTransfers(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-att-a", "Mac", 5101)
        val bob = createNode(network, "dev-att-b", "Phone", 5102)

        alice.repo.ensureDefaultSpace("Personal")
        bob.repo.ensureDefaultSpace("Personal")
        waitUntil { alice.service.discoveredPeersFlow.value.any { it.deviceId == "dev-att-b" } }
        val bobPeer = alice.service.discoveredPeersFlow.value.single { it.deviceId == "dev-att-b" }

        val aliceSpaceId = alice.service.createLanSpace("Attachment Exit LAN", invitePeer = bobPeer)
        val aliceSpace = alice.db.spaceDao().spaceById(aliceSpaceId)!!
        waitUntil { bob.service.pendingInvitesFlow.value.any { it.roomUuid == aliceSpace.uuid } }
        val bobSpaceId = bob.service.acceptInvite(bob.service.pendingInvitesFlow.value.single())

        waitUntil {
            bob.repo.getSpacesTreeFlow().first().spaces.any { it.space.id == bobSpaceId && it.tree.folders.isNotEmpty() }
        }
        val aliceFolderId = alice.repo.getSpacesTreeFlow().first().spaces
            .first { it.space.id == aliceSpaceId }.tree.folders.first().folder.id

        val picName = "22222222-3333-4444-5555-666666666666.png"
        val picBytes = byteArrayOf(1, 3, 5, 7, 9)
        alice.storage.saveFileNamed(picName, picBytes)

        val writeStarted = CompletableDeferred<Unit>()
        val releaseWrite = CompletableDeferred<Unit>()
        bob.storage.beforeWrite = {
            writeStarted.complete(Unit)
            releaseWrite.await()
        }

        alice.repo.createNote(
            place = NotePlace.Folder(aliceFolderId),
            title = "Media",
            content = "![pic]($picName)",
            uuid = "note-att-exit-1",
        )

        withTimeout(3_000) { writeStarted.await() }
        assertEquals(AttachmentTransfer.Coming, bob.service.attachmentTransfersFlow.value[picName])

        val bobExitFinished = CompletableDeferred<Unit>()
        val flushJob = bob.scope.launch {
            bob.service.flushForExit()
            bobExitFinished.complete(Unit)
        }
        delay(100)
        assertFalse(bobExitFinished.isCompleted, "flushForExit must wait while LAN attachment transfer is active")

        releaseWrite.complete(Unit)
        withTimeout(3_000) {
            bobExitFinished.await()
            flushJob.join()
        }
        assertTrue(bob.storage.fileExists("${bob.storage.getStoragePath()}/$picName"))
        assertTrue(bob.service.attachmentTransfersFlow.value.isEmpty())
    }

    @Test
    fun joinLanRoomRefusesNonLanSpaceAndRejectsUnreferencedAttachmentRequest(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-sec-a", "Mac", 5201)
        val bob = createNode(network, "dev-sec-b", "Phone", 5202)

        alice.repo.ensureDefaultSpace("Personal")
        val bobDefault = bob.repo.ensureDefaultSpace("Personal")
        waitUntil { alice.service.discoveredPeersFlow.value.any { it.deviceId == "dev-sec-b" } }
        val bobPeer = alice.service.discoveredPeersFlow.value.single { it.deviceId == "dev-sec-b" }

        // Attempting to join a LAN room whose UUID matches an existing non-LAN Space must refuse cleanly.
        val hijackResult = bob.service.joinLanRoom(
            room = LanRoomAnnouncement(
                roomUuid = bobDefault.uuid,
                roomName = "Hijack",
                accentColor = null,
                hostDeviceId = "dev-sec-a",
            ),
            peer = bobPeer,
        )
        assertEquals(-1L, hijackResult)
        assertFalse(bob.db.spaceDao().spaceById(bobDefault.id)!!.isLanSpace)

        // Create a real LAN Space and connect Alice + Bob.
        val aliceSpaceId = alice.service.createLanSpace("RoomSec", invitePeer = bobPeer)
        val aliceSpace = alice.db.spaceDao().spaceById(aliceSpaceId)!!
        waitUntil { bob.service.pendingInvitesFlow.value.any { it.roomUuid == aliceSpace.uuid } }
        val bobSpaceId = bob.service.acceptInvite(bob.service.pendingInvitesFlow.value.single())
        waitUntil {
            bob.repo.getSpacesTreeFlow().first().spaces.any { it.space.id == bobSpaceId && it.tree.folders.isNotEmpty() }
        }

        // Put an unrelated file on Alice's disk NOT referenced by any note in the LAN room.
        val aliceFolderId = alice.repo.getSpacesTreeFlow().first().spaces
            .first { it.space.id == aliceSpaceId }.tree.folders.first().folder.id
        val seedId = alice.repo.createNote(NotePlace.Folder(aliceFolderId), "Seed", "hello", uuid = "note-sec-seed")
        waitUntil {
            bob.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == bobSpaceId }.tree.allNotes()
                .any { it.uuid == "note-sec-seed" }
        }
        val bobSeed = bob.repo.getSpacesTreeFlow().first().spaces.first { it.space.id == bobSpaceId }.tree.allNotes()
            .first { it.uuid == "note-sec-seed" }
        val secretFile = "99999999-aaaa-bbbb-cccc-dddddddddddd.png"
        alice.storage.saveFileNamed(secretFile, byteArrayOf(42, 43, 44))
        bob.service.requestAttachmentForNote(bobSeed.id, secretFile, forceRetry = true)

        // Bob's request for a non-room file must be rejected as Unavailable and never written to Bob's storage.
        delay(200)
        assertFalse(bob.storage.fileExists("${bob.storage.getStoragePath()}/$secretFile"))
        assertNotNull(alice.db.noteDao().getNoteById(seedId).first())
    }

    @Test
    fun renameLanSpaceSyncsAcrossPeersAndSurvivesReconnect(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-ren-a", "Mac", 5301)
        val bob = createNode(network, "dev-ren-b", "Phone", 5302)

        alice.repo.ensureDefaultSpace("Personal")
        bob.repo.ensureDefaultSpace("Personal")
        waitUntil { alice.service.discoveredPeersFlow.value.any { it.deviceId == "dev-ren-b" } }
        val bobPeer = alice.service.discoveredPeersFlow.value.single { it.deviceId == "dev-ren-b" }

        val aliceSpaceId = alice.service.createLanSpace("Initial LAN", invitePeer = bobPeer)
        val aliceSpace = alice.db.spaceDao().spaceById(aliceSpaceId)!!
        waitUntil { bob.service.pendingInvitesFlow.value.any { it.roomUuid == aliceSpace.uuid } }
        val bobSpaceId = bob.service.acceptInvite(bob.service.pendingInvitesFlow.value.single())

        waitUntil {
            (alice.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 1 &&
                (bob.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 1
        }

        // Alice renames the LAN Space -> Bob sees the new name & beacon updates
        alice.repo.renameSpace(aliceSpaceId, "Renamed Studio")
        waitUntil(
            onTimeout = {
                val aName = alice.db.spaceDao().spaceById(aliceSpaceId)?.name
                val bName = bob.db.spaceDao().spaceById(bobSpaceId)?.name
                val bRooms = bob.service.discoveredPeersFlow.value.flatMap { it.activeRooms }.map { it.roomUuid to it.roomName }
                "aliceName=$aName bobName=$bName bobDiscoveredRooms=$bRooms"
            }
        ) {
            bob.db.spaceDao().spaceById(bobSpaceId)?.name == "Renamed Studio" &&
                bob.service.discoveredPeersFlow.value.any { peer ->
                    peer.activeRooms.any { it.roomUuid == aliceSpace.uuid && it.roomName == "Renamed Studio" }
                }
        }

        // Simulate disconnect and reconnect -> stale name must not return
        network.dropAllConnections()
        waitUntil {
            (alice.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 0
        }
        network.broadcastPeers()
        waitUntil {
            (alice.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 1 &&
                (bob.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 1
        }
        delay(200)
        assertEquals("Renamed Studio", alice.db.spaceDao().spaceById(aliceSpaceId)?.name)
        assertEquals("Renamed Studio", bob.db.spaceDao().spaceById(bobSpaceId)?.name)
    }

    @Test
    fun passwordProtectedLanSpaceRejectsWrongPasswordAndEncryptsTraffic(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-pwd-a", "Mac", 5401)
        val bob = createNode(network, "dev-pwd-b", "Phone", 5402)
        val mallory = createNode(network, "dev-pwd-m", "Mallory", 5403)

        alice.repo.ensureDefaultSpace("Personal")
        bob.repo.ensureDefaultSpace("Personal")
        mallory.repo.ensureDefaultSpace("Personal")

        val aliceSpaceId = alice.service.createLanSpace("Secret LAN", password = "correct-horse-battery")
        val aliceSpace = alice.db.spaceDao().spaceById(aliceSpaceId)!!
        assertTrue(alice.service.isRoomProtected(aliceSpace.uuid))

        val aliceFolderId = alice.repo.getSpacesTreeFlow().first().spaces
            .first { it.space.id == aliceSpaceId }.tree.folders.first().folder.id
        alice.repo.createNote(
            place = NotePlace.Folder(aliceFolderId),
            title = "Classified",
            content = "TOP_SECRET_MARKER_XYZ",
            uuid = "note-secret-1",
        )

        waitUntil {
            bob.service.discoveredPeersFlow.value.any { peer ->
                peer.activeRooms.any { it.roomUuid == aliceSpace.uuid && it.requiresPassword }
            }
        }
        val alicePeerForBob = bob.service.discoveredPeersFlow.value.single { it.deviceId == "dev-pwd-a" }
        val room = alicePeerForBob.activeRooms.single { it.roomUuid == aliceSpace.uuid }

        // Wrong password is rejected cleanly without creating a local space
        val badResult = bob.service.verifyAndJoinLanRoom(room, alicePeerForBob, "wrong-password")
        assertEquals(LanJoinResult.WrongPassword, badResult)
        assertEquals(null, bob.db.spaceDao().spaceByUuid(aliceSpace.uuid))

        // Unauthenticated downgrade Hello without password auth must never receive notes
        val rawConn = mallory.transport.connect(alicePeerForBob.host, alicePeerForBob.port)!!
        rawConn.send(
            encodeLanMessage(
                LanMessage.Hello(
                    deviceId = "dev-pwd-m",
                    deviceName = "Mallory",
                    roomUuid = aliceSpace.uuid,
                    roomName = "Secret LAN",
                    tcpPort = 5403,
                    requiresPassword = false,
                )
            )
        )
        val receivedMessages = mutableListOf<LanMessage>()
        kotlinx.coroutines.withTimeoutOrNull(500) {
            rawConn.incoming.collect { frame ->
                decodeLanMessage(frame)?.let { receivedMessages += it }
            }
        }
        assertTrue(receivedMessages.none { it is LanMessage.Snapshot || it is LanMessage.SpaceStructureDelta })
        rawConn.close()

        // Correct password joins, receives notes, and all note frames on the wire are AES-GCM encrypted
        network.clearRecordedFrames()
        val okResult = bob.service.verifyAndJoinLanRoom(room, alicePeerForBob, "correct-horse-battery")
        assertTrue(okResult is LanJoinResult.Joined)
        val bobSpaceId = okResult.spaceId

        waitUntil {
            bob.repo.getSpacesTreeFlow().first().spaces
                .firstOrNull { it.space.id == bobSpaceId }?.tree?.allNotes()
                ?.any { it.content == "TOP_SECRET_MARKER_XYZ" } == true
        }
        val wireText = network.recordedFramesSnapshot().joinToString("\n") { it.decodeToString() }
        assertFalse("TOP_SECRET_MARKER_XYZ" in wireText, "Plaintext note content must not appear on the wire")

        // Drop connections and verify Bob reconnects automatically using persisted keystore credential
        network.dropAllConnections()
        waitUntil {
            (alice.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 0
        }
        network.broadcastPeers()
        waitUntil {
            (alice.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 1 &&
                (bob.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 1
        }
    }

    @Test
    fun changingAndRemovingLanSpacePasswordReauthenticatesAndUnlocksPeers(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-chg-a", "Mac", 5501)
        val bob = createNode(network, "dev-chg-b", "Phone", 5502)

        alice.repo.ensureDefaultSpace("Personal")
        bob.repo.ensureDefaultSpace("Personal")

        val aliceSpaceId = alice.service.createLanSpace("Team Room", password = "pw-1")
        val aliceSpace = alice.db.spaceDao().spaceById(aliceSpaceId)!!
        waitUntil {
            bob.service.discoveredPeersFlow.value.any { p -> p.activeRooms.any { it.roomUuid == aliceSpace.uuid } }
        }
        val alicePeer = bob.service.discoveredPeersFlow.value.single { it.deviceId == "dev-chg-a" }
        val room = alicePeer.activeRooms.single { it.roomUuid == aliceSpace.uuid }
        val joined = bob.service.verifyAndJoinLanRoom(room, alicePeer, "pw-1")
        assertTrue(joined is LanJoinResult.Joined)

        waitUntil {
            (alice.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 1 &&
                (bob.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 1
        }

        // Advance time slightly so passwordUpdatedAtMillis is strictly newer than pw-1
        delay(10)
        assertTrue(alice.service.setLanSpacePassword(aliceSpaceId, "pw-2"))

        // Bob is disconnected and prompted for the new password
        waitUntil {
            (bob.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 0 &&
                aliceSpace.uuid in bob.service.roomAuthRequiredByUuidFlow.value
        }

        assertEquals(LanJoinResult.WrongPassword, bob.service.unlockLanRoom(aliceSpace.uuid, "pw-1"))
        val unlocked = bob.service.unlockLanRoom(aliceSpace.uuid, "pw-2")
        assertTrue(unlocked is LanJoinResult.Joined)

        waitUntil {
            (alice.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 1 &&
                (bob.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 1 &&
                aliceSpace.uuid !in bob.service.roomAuthRequiredByUuidFlow.value
        }

        // Removing the password notifies Bob and restores open sync
        assertTrue(alice.service.setLanSpacePassword(aliceSpaceId, null))
        assertFalse(alice.service.isRoomProtected(aliceSpace.uuid))
        waitUntil {
            !bob.service.isRoomProtected(aliceSpace.uuid) &&
                (alice.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 1 &&
                (bob.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 1
        }
    }

    @Test
    fun passwordProtectedInviteFlowRequiresCorrectPassword(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-inv-a", "Mac", 5601)
        val bob = createNode(network, "dev-inv-b", "Phone", 5602)

        alice.repo.ensureDefaultSpace("Personal")
        bob.repo.ensureDefaultSpace("Personal")
        waitUntil { alice.service.discoveredPeersFlow.value.any { it.deviceId == "dev-inv-b" } }
        val bobPeer = alice.service.discoveredPeersFlow.value.single { it.deviceId == "dev-inv-b" }

        val aliceSpaceId = alice.service.createLanSpace("Invited Secret", invitePeer = bobPeer, password = "invite-pass")
        val aliceSpace = alice.db.spaceDao().spaceById(aliceSpaceId)!!

        waitUntil { bob.service.pendingInvitesFlow.value.any { it.roomUuid == aliceSpace.uuid } }
        val invite = bob.service.pendingInvitesFlow.value.single { it.roomUuid == aliceSpace.uuid }
        assertTrue(invite.requiresPassword)

        // Wrong password leaves invite pending
        assertEquals(LanJoinResult.WrongPassword, bob.service.acceptInviteWithPassword(invite, "nope"))
        assertTrue(bob.service.pendingInvitesFlow.value.any { it.roomUuid == aliceSpace.uuid })

        // Correct password accepts invite, clears prompt, and connects
        val ok = bob.service.acceptInviteWithPassword(invite, "invite-pass")
        assertTrue(ok is LanJoinResult.Joined)
        assertFalse(bob.service.pendingInvitesFlow.value.any { it.roomUuid == aliceSpace.uuid })
        waitUntil {
            (alice.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 1 &&
                (bob.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 1
        }
    }

    @Test
    fun renameLanSpaceWithClockSkewBehindPeerStillSyncsAndSurvivesRestart(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-skew-a", "Mac", 5701)
        val bob = createNode(network, "dev-skew-b", "Phone", 5702)

        alice.repo.ensureDefaultSpace("Personal")
        bob.repo.ensureDefaultSpace("Personal")
        waitUntil { alice.service.discoveredPeersFlow.value.any { it.deviceId == "dev-skew-b" } }
        val bobPeer = alice.service.discoveredPeersFlow.value.single { it.deviceId == "dev-skew-b" }

        val aliceSpaceId = alice.service.createLanSpace("Initial Skew", invitePeer = bobPeer)
        val aliceSpace = alice.db.spaceDao().spaceById(aliceSpaceId)!!
        waitUntil { bob.service.pendingInvitesFlow.value.any { it.roomUuid == aliceSpace.uuid } }
        val bobSpaceId = bob.service.acceptInvite(bob.service.pendingInvitesFlow.value.single())

        waitUntil {
            (alice.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 1 &&
                (bob.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 1
        }

        // Simulate Bob's clock being 60s ahead of Alice's wall clock when Bob renames the space.
        val futureTs = System.currentTimeMillis() + 60_000L
        bob.db.spaceDao().rename(bobSpaceId, "Future Bob Name", futureTs)
        waitUntil(
            onTimeout = {
                val a = alice.db.spaceDao().spaceById(aliceSpaceId)
                val b = bob.db.spaceDao().spaceById(bobSpaceId)
                "alice=${a?.name}@${a?.updatedInstant?.toEpochMilliseconds()} " +
                    "bob=${b?.name}@${b?.updatedInstant?.toEpochMilliseconds()} " +
                    "aConn=${alice.service.roomStatusByUuidFlow.value[aliceSpace.uuid]} " +
                    "bConn=${bob.service.roomStatusByUuidFlow.value[aliceSpace.uuid]}"
            }
        ) {
            alice.db.spaceDao().spaceById(aliceSpaceId)?.name == "Future Bob Name"
        }
        val tsAfterRemote = alice.db.spaceDao().spaceById(aliceSpaceId)!!.updatedInstant.toEpochMilliseconds()
        assertTrue(tsAfterRemote >= futureTs)

        // Alice renames locally using NoteRepository.renameSpace (wall clock is behind futureTs).
        alice.repo.renameSpace(aliceSpaceId, "Alice Overrides Future")
        val tsAfterLocalRename = alice.db.spaceDao().spaceById(aliceSpaceId)!!.updatedInstant.toEpochMilliseconds()
        assertTrue(
            tsAfterLocalRename > tsAfterRemote,
            "Local rename timestamp ($tsAfterLocalRename) must strictly exceed previous timestamp ($tsAfterRemote)",
        )

        waitUntil(
            onTimeout = {
                val a = alice.db.spaceDao().spaceById(aliceSpaceId)
                val b = bob.db.spaceDao().spaceById(bobSpaceId)
                val bRooms = bob.service.discoveredPeersFlow.value.flatMap { it.activeRooms }.map { it.roomName to it.roomMetaUpdatedAtMillis }
                "alice=${a?.name}@${a?.updatedInstant?.toEpochMilliseconds()} bob=${b?.name}@${b?.updatedInstant?.toEpochMilliseconds()} bRooms=$bRooms"
            }
        ) {
            bob.db.spaceDao().spaceById(bobSpaceId)?.name == "Alice Overrides Future" &&
                bob.service.discoveredPeersFlow.value.any { p ->
                    p.activeRooms.any {
                        it.roomUuid == aliceSpace.uuid &&
                            it.roomName == "Alice Overrides Future" &&
                            it.roomMetaUpdatedAtMillis >= tsAfterLocalRename
                    }
                }
        }

        // Restart Alice's service (clearing all in-memory sync state) and drop sockets -> name persists.
        alice.service.stopAndAwait()
        network.dropAllConnections()
        alice.service.start()
        network.broadcastPeers()

        waitUntil {
            (alice.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 1 &&
                (bob.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 1
        }
        delay(250)
        assertEquals("Alice Overrides Future", alice.db.spaceDao().spaceById(aliceSpaceId)?.name)
        assertEquals("Alice Overrides Future", bob.db.spaceDao().spaceById(bobSpaceId)?.name)
    }

    @Test
    fun renameLanSpaceHealsViaBeaconDriftAndLocalWinReply(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-heal-a", "Mac", 5801)
        val bob = createNode(network, "dev-heal-b", "Phone", 5802)

        alice.repo.ensureDefaultSpace("Personal")
        bob.repo.ensureDefaultSpace("Personal")
        waitUntil { alice.service.discoveredPeersFlow.value.any { it.deviceId == "dev-heal-b" } }
        val bobPeer = alice.service.discoveredPeersFlow.value.single { it.deviceId == "dev-heal-b" }

        val aliceSpaceId = alice.service.createLanSpace("Alpha Name", invitePeer = bobPeer)
        val aliceSpace = alice.db.spaceDao().spaceById(aliceSpaceId)!!
        waitUntil { bob.service.pendingInvitesFlow.value.any { it.roomUuid == aliceSpace.uuid } }
        val bobSpaceId = bob.service.acceptInvite(bob.service.pendingInvitesFlow.value.single())

        waitUntil {
            (alice.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 1 &&
                (bob.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 1
        }

        // Advance Alice to a newer name first.
        val newerTs = System.currentTimeMillis() + 10_000L
        alice.db.spaceDao().rename(aliceSpaceId, "Canonical Name", newerTs)
        waitUntil {
            bob.db.spaceDao().spaceById(bobSpaceId)?.name == "Canonical Name"
        }

        // Simulate Bob sending a stale SpaceStructureDelta with an older timestamp over a session ->
        // Alice must keep "Canonical Name" and reply with her winning delta so the stale peer heals.
        val staleTs = newerTs - 5_000L
        val charlie = createNode(network, "dev-heal-c", "iPad", 5803)
        charlie.repo.ensureDefaultSpace("Personal")
        waitUntil { charlie.service.discoveredPeersFlow.value.any { it.deviceId == "dev-heal-a" } }
        val alicePeerForCharlie = charlie.service.discoveredPeersFlow.value.single { it.deviceId == "dev-heal-a" }
        val rawConn = charlie.transport.connect(alicePeerForCharlie.host, alicePeerForCharlie.port)!!
        try {
            rawConn.send(
                encodeLanMessage(
                    LanMessage.Hello(
                        deviceId = "dev-heal-c",
                        deviceName = "iPad",
                        roomUuid = aliceSpace.uuid,
                        roomName = "Stale Peer Name",
                        tcpPort = 5803,
                        roomMetaUpdatedAtMillis = staleTs,
                    )
                )
            )
            // Drain initial Hello + Snapshot from Alice.
            val replies = mutableListOf<LanMessage>()
            val collectJob = launch {
                rawConn.incoming.collect { frame ->
                    decodeLanMessage(frame)?.let { synchronized(replies) { replies += it } }
                }
            }
            waitUntil { synchronized(replies) { replies.any { it is LanMessage.Snapshot } } }
            synchronized(replies) { replies.clear() }

            // Now push a stale delta with an older roomMetaUpdatedAtMillis.
            rawConn.send(
                encodeLanMessage(
                    LanMessage.SpaceStructureDelta(
                        roomUuid = aliceSpace.uuid,
                        roomName = "Stale Peer Name",
                        accentColor = null,
                        senderDeviceId = "dev-heal-c",
                        roomMetaUpdatedAtMillis = staleTs,
                    )
                )
            )
            waitUntil(
                onTimeout = {
                    val got = synchronized(replies) { replies.map { it.toString() } }
                    "alice=${alice.db.spaceDao().spaceById(aliceSpaceId)?.name} replies=$got"
                }
            ) {
                synchronized(replies) {
                    replies.any { it is LanMessage.SpaceStructureDelta && it.roomName == "Canonical Name" }
                }
            }
            collectJob.cancel()
        } finally {
            rawConn.close()
        }
        assertEquals("Canonical Name", alice.db.spaceDao().spaceById(aliceSpaceId)?.name)
        assertEquals("Canonical Name", bob.db.spaceDao().spaceById(bobSpaceId)?.name)

        // Simulate Bob restarting on a new ephemeral TCP port while Alice's old socket is still half-open.
        val bobRestartedTransport = FakeLanTransport(network, "dev-heal-b", "Phone", 5805)
        val bobRestartedService = LanSpaceService(
            transport = bobRestartedTransport,
            database = bob.db,
            noteRepository = bob.repo,
            scope = bob.scope,
            storage = bob.storage,
            roomKeyStore = InMemoryLockStore(),
            passwordIterations = 100_000,
        )
        bobRestartedService.start()
        try {
            network.broadcastPeers()
            alice.repo.renameSpace(aliceSpaceId, "Post Restart Port Name")
            waitUntil(
                onTimeout = {
                    val a = alice.db.spaceDao().spaceById(aliceSpaceId)?.name
                    val b = bob.db.spaceDao().spaceById(bobSpaceId)?.name
                    "alice=$a bob=$b"
                }
            ) {
                bob.db.spaceDao().spaceById(bobSpaceId)?.name == "Post Restart Port Name"
            }
        } finally {
            bobRestartedService.stopAndAwait()
        }
    }

    @Test
    fun renameLanSpaceUpdatesPendingInviteUnlockAndThreePeerRelay(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-rel-a", "Mac", 5901)
        val bob = createNode(network, "dev-rel-b", "iPad", 5902)
        val charlie = createNode(network, "dev-rel-c", "Phone", 5903)

        alice.repo.ensureDefaultSpace("Personal")
        bob.repo.ensureDefaultSpace("Personal")
        charlie.repo.ensureDefaultSpace("Personal")
        waitUntil { alice.service.discoveredPeersFlow.value.any { it.deviceId == "dev-rel-b" } }
        val bobPeer = alice.service.discoveredPeersFlow.value.single { it.deviceId == "dev-rel-b" }

        // 1) Host renames before Bob accepts the pending invite -> pendingInvitesFlow updates live.
        val aliceSpaceId = alice.service.createLanSpace("Draft Invite", invitePeer = bobPeer)
        val aliceSpace = alice.db.spaceDao().spaceById(aliceSpaceId)!!
        waitUntil { bob.service.pendingInvitesFlow.value.any { it.roomUuid == aliceSpace.uuid && it.roomName == "Draft Invite" } }

        alice.repo.renameSpace(aliceSpaceId, "Live Invite Name")
        waitUntil(
            onTimeout = {
                "invites=${bob.service.pendingInvitesFlow.value.map { it.roomUuid to it.roomName }}"
            }
        ) {
            bob.service.pendingInvitesFlow.value.any { it.roomUuid == aliceSpace.uuid && it.roomName == "Live Invite Name" }
        }
        val bobSpaceId = bob.service.acceptInvite(bob.service.pendingInvitesFlow.value.single { it.roomUuid == aliceSpace.uuid })
        assertEquals("Live Invite Name", bob.db.spaceDao().spaceById(bobSpaceId)?.name)

        // 2) Charlie joins the room too; Alice renames and all three peers converge (including relay).
        waitUntil { charlie.service.discoveredPeersFlow.value.any { p -> p.activeRooms.any { it.roomUuid == aliceSpace.uuid } } }
        val charlieAlicePeer = charlie.service.discoveredPeersFlow.value.first { p -> p.deviceId == "dev-rel-a" }
        val roomForCharlie = charlieAlicePeer.activeRooms.single { it.roomUuid == aliceSpace.uuid }
        val charlieSpaceId = charlie.service.joinLanRoom(roomForCharlie, charlieAlicePeer)
        waitUntil {
            (alice.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) == 2 &&
                (bob.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) >= 1 &&
                (charlie.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedCount ?: 0) >= 1
        }

        alice.repo.renameSpace(aliceSpaceId, "Three Peer Synced")
        waitUntil(
            onTimeout = {
                "alice=${alice.db.spaceDao().spaceById(aliceSpaceId)?.name} " +
                    "bob=${bob.db.spaceDao().spaceById(bobSpaceId)?.name} " +
                    "charlie=${charlie.db.spaceDao().spaceById(charlieSpaceId)?.name}"
            }
        ) {
            bob.db.spaceDao().spaceById(bobSpaceId)?.name == "Three Peer Synced" &&
                charlie.db.spaceDao().spaceById(charlieSpaceId)?.name == "Three Peer Synced"
        }

        // 3) Password-protected room renamed while Bob is locked out -> unlockLanRoom applies new name.
        delay(10)
        assertTrue(alice.service.setLanSpacePassword(aliceSpaceId, "lock-pw-1"))
        waitUntil(
            onTimeout = {
                "bobStatus=${bob.service.roomStatusByUuidFlow.value[aliceSpace.uuid]} " +
                    "authReq=${bob.service.roomAuthRequiredByUuidFlow.value.keys}"
            }
        ) {
            "Mac" !in bob.service.roomStatusByUuidFlow.value[aliceSpace.uuid]?.connectedPeerNames.orEmpty() &&
                aliceSpace.uuid in bob.service.roomAuthRequiredByUuidFlow.value
        }
        alice.repo.renameSpace(aliceSpaceId, "Renamed While Locked")
        waitUntil {
            alice.db.spaceDao().spaceById(aliceSpaceId)?.name == "Renamed While Locked"
        }
        val unlockResult = bob.service.unlockLanRoom(aliceSpace.uuid, "lock-pw-1")
        assertTrue(unlockResult is LanJoinResult.Joined)
        assertEquals("Renamed While Locked", unlockResult.roomName)
        assertEquals("Renamed While Locked", bob.db.spaceDao().spaceById(bobSpaceId)?.name)
    }

    @Test
    fun resetLanSpaceAccentColorToDefaultSyncsAcrossPeers(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-acc-a", "Mac", 5951)
        val bob = createNode(network, "dev-acc-b", "Phone", 5952)

        alice.repo.ensureDefaultSpace("Personal")
        bob.repo.ensureDefaultSpace("Personal")
        waitUntil { alice.service.discoveredPeersFlow.value.any { it.deviceId == "dev-acc-b" } }
        val bobPeer = alice.service.discoveredPeersFlow.value.single { it.deviceId == "dev-acc-b" }

        val aliceSpaceId = alice.service.createLanSpace("Color Room", accentColor = AccentColor.Coral, invitePeer = bobPeer)
        val aliceSpace = alice.db.spaceDao().spaceById(aliceSpaceId)!!
        waitUntil { bob.service.pendingInvitesFlow.value.any { it.roomUuid == aliceSpace.uuid } }
        val bobSpaceId = bob.service.acceptInvite(bob.service.pendingInvitesFlow.value.single())

        waitUntil {
            bob.db.spaceDao().spaceById(bobSpaceId)?.accentColor == AccentColor.Coral
        }

        alice.repo.setSpaceAccentColor(aliceSpaceId, AccentColor.Blue)
        waitUntil {
            bob.db.spaceDao().spaceById(bobSpaceId)?.accentColor == AccentColor.Blue
        }

        alice.repo.setSpaceAccentColor(aliceSpaceId, null)
        waitUntil(
            onTimeout = {
                "alice=${alice.db.spaceDao().spaceById(aliceSpaceId)?.accentColor} bob=${bob.db.spaceDao().spaceById(bobSpaceId)?.accentColor}"
            }
        ) {
            bob.db.spaceDao().spaceById(bobSpaceId)?.accentColor == null
        }
    }

    // A LAN Space shared by two peers, one note in it, both devices connected
    private class SharedNote(val roomUuid: String, val aliceSpaceId: Long, val aliceNoteId: Long, val bobNoteId: Long)

    private fun PeerNode.connectedCount(roomUuid: String): Int =
        service.roomStatusByUuidFlow.value[roomUuid]?.connectedCount ?: 0

    private suspend fun PeerNode.noteText(noteId: Long): String? = db.sharedDriveDao().noteById(noteId)?.content

    private fun PeerNode.openText(): String = repo.noteEditorSession.editorStateFlow.value.textFieldValue.text

    private fun PeerNode.type(text: String) {
        repo.noteEditorSession.edit(repo.noteEditorSession.editorStateFlow.value.bufferId) { it.copy(text = text) }
    }

    private suspend fun shareNote(alice: PeerNode, bob: PeerNode, content: String, noteUuid: String): SharedNote {
        alice.repo.ensureDefaultSpace("Personal")
        bob.repo.ensureDefaultSpace("Personal")
        val bobId = bob.transport.localDeviceId
        waitUntil { alice.service.discoveredPeersFlow.value.any { it.deviceId == bobId } }
        val bobPeer = alice.service.discoveredPeersFlow.value.single { it.deviceId == bobId }
        val aliceSpaceId = alice.service.createLanSpace("Shared LAN", invitePeer = bobPeer)
        val roomUuid = alice.db.spaceDao().spaceById(aliceSpaceId)!!.uuid
        waitUntil { bob.service.pendingInvitesFlow.value.any { it.roomUuid == roomUuid } }
        bob.service.acceptInvite(bob.service.pendingInvitesFlow.value.single { it.roomUuid == roomUuid })
        waitUntil { alice.connectedCount(roomUuid) == 1 && bob.connectedCount(roomUuid) == 1 }
        val folderId = alice.repo.getSpacesTreeFlow().first().spaces
            .first { it.space.id == aliceSpaceId }.tree.folders.first().folder.id
        val aliceNoteId = alice.repo.createNote(NotePlace.Folder(folderId), "Shared", content, uuid = noteUuid)
        waitUntil { bob.db.sealedDao().noteByUuid(noteUuid)?.content == content }
        return SharedNote(roomUuid, aliceSpaceId, aliceNoteId, bob.db.sealedDao().noteByUuid(noteUuid)!!.id)
    }

    private fun InMemoryLanNetwork.pingCount(): Int =
        recordedFramesSnapshot().count { decodeLanMessage(it) is LanMessage.Ping }

    @Test
    fun idleSessionSendsKeepAlivePingsUntilItCloses(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-ping-a", "Mac", 6001, keepAliveIntervalMillis = 40L)
        val bob = createNode(network, "dev-ping-b", "Phone", 6002, keepAliveIntervalMillis = 60_000L)
        val shared = shareNote(alice, bob, "Idle", "note-ping-1")

        network.clearRecordedFrames()
        waitUntil { network.pingCount() >= 3 }
        waitUntil { network.recordedFramesSnapshot().any { decodeLanMessage(it) is LanMessage.Pong } }
        assertEquals(1, alice.connectedCount(shared.roomUuid))

        bob.service.stopAndAwait()
        waitUntil { alice.connectedCount(shared.roomUuid) == 0 }
        delay(100)
        network.clearRecordedFrames()
        delay(200)
        assertEquals(0, network.pingCount())
    }

    private suspend fun assertBothEndWith(alice: PeerNode, bob: PeerNode, shared: SharedNote, expected: String) {
        waitUntil(
            onTimeout = { "alice=${alice.noteText(shared.aliceNoteId)} bob=${bob.noteText(shared.bobNoteId)}" },
        ) {
            alice.noteText(shared.aliceNoteId) == expected && bob.noteText(shared.bobNoteId) == expected
        }
        // A copy still on its way must not undo it
        delay(400)
        assertEquals(expected, alice.noteText(shared.aliceNoteId))
        assertEquals(expected, bob.noteText(shared.bobNoteId))
    }

    @Test
    fun editMadeAloneInTheOpenNoteSurvivesAPeerComingBackWithTheOldText(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-old-a", "Mac", 6011)
        val bob = createNode(network, "dev-old-b", "Phone", 6012)
        val shared = shareNote(alice, bob, "Old text", "note-old-1")
        alice.repo.openNoteAcrossSpaces(shared.aliceNoteId)
        waitUntil { alice.openText() == "Old text" }

        network.setAway("dev-old-b")
        waitUntil { alice.connectedCount(shared.roomUuid) == 0 && bob.connectedCount(shared.roomUuid) == 0 }
        alice.type("Old text, then")
        delay(100)
        alice.type("Old text, then more")
        delay(100)

        network.setAway()
        assertBothEndWith(alice, bob, shared, "Old text, then more")
        assertEquals("Old text, then more", alice.openText())

        // Live again: the exact old text typed back reaches Bob too
        alice.type("Old text")
        waitUntil { bob.noteText(shared.bobNoteId) == "Old text" }
    }

    @Test
    fun editMadeAloneInANoteSinceClosedSurvivesAPeerComingBackWithTheOldText(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-shut-a", "Mac", 6021)
        val bob = createNode(network, "dev-shut-b", "Phone", 6022)
        val shared = shareNote(alice, bob, "Old text", "note-shut-1")
        val otherId = alice.repo.createNote(
            NotePlace.Folder(alice.db.sharedDriveDao().noteById(shared.aliceNoteId)!!.folderId!!), "Other", "Other", uuid = "note-shut-2",
        )
        alice.repo.openNoteAcrossSpaces(shared.aliceNoteId)
        waitUntil { alice.openText() == "Old text" }

        network.setAway("dev-shut-b")
        waitUntil { alice.connectedCount(shared.roomUuid) == 0 && bob.connectedCount(shared.roomUuid) == 0 }
        alice.type("Newer text")
        delay(100)
        alice.repo.openNoteAcrossSpaces(otherId)
        waitUntil { alice.noteText(shared.aliceNoteId) == "Newer text" }

        network.setAway()
        assertBothEndWith(alice, bob, shared, "Newer text")
    }

    @Test
    fun editMadeAloneSurvivesARenameMadeOnThePeerMeanwhile(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-ren-a", "Mac", 6031)
        val bob = createNode(network, "dev-ren-b", "Phone", 6032)
        val shared = shareNote(alice, bob, "Old text", "note-ren-1")
        alice.repo.openNoteAcrossSpaces(shared.aliceNoteId)
        waitUntil { alice.openText() == "Old text" }

        network.setAway("dev-ren-b")
        waitUntil { alice.connectedCount(shared.roomUuid) == 0 && bob.connectedCount(shared.roomUuid) == 0 }
        alice.type("Newer text")
        delay(100)
        // Bob's row is the more recent one, its text the older one
        val row = bob.db.sharedDriveDao().noteById(shared.bobNoteId)!!
        bob.db.sharedDriveDao().updateNoteFromShared(
            row.id, "Renamed", row.content, row.folderId, row.containerId, row.position, null, System.currentTimeMillis() + 60_000,
        )

        network.setAway()
        assertBothEndWith(alice, bob, shared, "Newer text")
        assertEquals("Renamed", alice.db.sharedDriveDao().noteById(shared.aliceNoteId)?.title)
        assertEquals("Renamed", bob.db.sharedDriveDao().noteById(shared.bobNoteId)?.title)
    }

    @Test
    fun editsMadeApartOnBothSidesAreMergedOnReconnect(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-apart-a", "Mac", 6041)
        val bob = createNode(network, "dev-apart-b", "Phone", 6042)
        val shared = shareNote(alice, bob, "One\nTwo\nThree", "note-apart-1")
        alice.repo.openNoteAcrossSpaces(shared.aliceNoteId)
        bob.repo.openNoteAcrossSpaces(shared.bobNoteId)
        waitUntil { alice.openText() == "One\nTwo\nThree" && bob.openText() == "One\nTwo\nThree" }

        network.setAway("dev-apart-b")
        waitUntil { alice.connectedCount(shared.roomUuid) == 0 && bob.connectedCount(shared.roomUuid) == 0 }
        alice.type("One (Alice)\nTwo\nThree")
        delay(60)
        bob.type("One\nTwo\nThree (Bob)")
        delay(100)

        network.setAway()
        assertBothEndWith(alice, bob, shared, "One (Alice)\nTwo\nThree (Bob)")
    }

    @Test
    fun editTypedWhileTheConnectionWasDyingIsNotReplacedByTheOldText(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-die-a", "Mac", 6051)
        val bob = createNode(network, "dev-die-b", "Phone", 6052)
        val shared = shareNote(alice, bob, "Old text", "note-die-1")
        alice.repo.openNoteAcrossSpaces(shared.aliceNoteId)
        waitUntil { alice.openText() == "Old text" }

        network.isLosingFrames = true
        repeat(30) {
            alice.type("Old text $it")
            delay(40)
        }
        network.setAway("dev-die-b")
        waitUntil { alice.connectedCount(shared.roomUuid) == 0 && bob.connectedCount(shared.roomUuid) == 0 }

        network.setAway()
        assertBothEndWith(alice, bob, shared, "Old text 29")
    }

    @Test
    fun editSharedWithAThirdDeviceSurvivesAPeerComingBackWithTheOldText(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-tri-a", "Mac", 6061)
        val bob = createNode(network, "dev-tri-b", "Phone", 6062)
        val shared = shareNote(alice, bob, "Old text", "note-tri-1")
        val carol = createNode(network, "dev-tri-c", "Tablet", 6063)
        carol.repo.ensureDefaultSpace("Personal")
        waitUntil { carol.service.discoveredPeersFlow.value.any { p -> p.deviceId == "dev-tri-a" && p.activeRooms.any { it.roomUuid == shared.roomUuid } } }
        val alicePeer = carol.service.discoveredPeersFlow.value.single { it.deviceId == "dev-tri-a" }
        carol.service.joinLanRoom(alicePeer.activeRooms.single { it.roomUuid == shared.roomUuid }, alicePeer)
        waitUntil { carol.db.sealedDao().noteByUuid("note-tri-1")?.content == "Old text" }
        val carolNoteId = carol.db.sealedDao().noteByUuid("note-tri-1")!!.id
        alice.repo.openNoteAcrossSpaces(shared.aliceNoteId)
        waitUntil { alice.openText() == "Old text" }

        network.setAway("dev-tri-b")
        waitUntil { alice.connectedCount(shared.roomUuid) == 1 && bob.connectedCount(shared.roomUuid) == 0 }
        alice.type("Newer text")
        waitUntil { carol.noteText(carolNoteId) == "Newer text" }

        network.setAway()
        assertBothEndWith(alice, bob, shared, "Newer text")
        assertEquals("Newer text", carol.noteText(carolNoteId))
    }

    private suspend fun PeerNode.writeText(noteId: Long, text: String, updatedAt: Long) {
        val row = db.sharedDriveDao().noteById(noteId)!!
        db.sharedDriveDao().updateNoteFromShared(row.id, row.title, text, row.folderId, row.containerId, row.position, null, updatedAt)
    }

    @Test
    fun textReplacedWithoutACommonBaseIsKeptInTheVersionHistory(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-base-a", "Mac", 6071)
        val bob = createNode(network, "dev-base-b", "Phone", 6072)
        val shared = shareNote(alice, bob, "Old text", "note-base-1")

        // Both restarted: neither remembers the last text they shared
        network.setAway("dev-base-b")
        alice.service.stopAndAwait()
        bob.service.stopAndAwait()
        val now = System.currentTimeMillis()
        alice.writeText(shared.aliceNoteId, "Alice wrote this", now + 1_000)
        bob.writeText(shared.bobNoteId, "Bob wrote that later", now + 2_000)
        alice.service.start()
        bob.service.start()

        network.setAway()
        assertBothEndWith(alice, bob, shared, "Bob wrote that later")
        assertEquals(listOf("Alice wrote this"), alice.history.snapshotsFor("note-base-1").map { it.content })
        assertFalse(bob.history.hasSnapshots("note-base-1"))
    }

    @Test
    fun patchWithoutACommonBaseKeepsTheReplacedTextInTheVersionHistory(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-pat-a", "Mac", 6081)
        val bob = createNode(network, "dev-pat-b", "Phone", 6082)
        val shared = shareNote(alice, bob, "Shared text", "note-pat-1")
        val peer = alice.transport.connect("dev-pat-b", 6082)!!
        peer.send(encodeLanMessage(LanMessage.Hello("dev-pat-z", "Tablet", shared.roomUuid, "Shared LAN", tcpPort = 6083)))
        peer.send(
            encodeLanMessage(
                LanMessage.NoteContentPatch(
                    shared.roomUuid, "note-pat-1", "Shared", "Another text", "unknown", System.currentTimeMillis() + 5_000, "dev-pat-z",
                ),
            ),
        )
        waitUntil { bob.noteText(shared.bobNoteId) == "Another text" }
        assertEquals(listOf("Shared text"), bob.history.snapshotsFor("note-pat-1").map { it.content })
        peer.close()
    }

    @Test
    fun editsTypedOnBothSidesWhileTheConnectionWasDyingAreNotLost(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-both-a", "Mac", 6091)
        val bob = createNode(network, "dev-both-b", "Phone", 6092)
        val shared = shareNote(alice, bob, "Line", "note-both-1")
        alice.repo.openNoteAcrossSpaces(shared.aliceNoteId)
        bob.repo.openNoteAcrossSpaces(shared.bobNoteId)
        waitUntil { alice.openText() == "Line" && bob.openText() == "Line" }

        network.isLosingFrames = true
        alice.type("A Line")
        delay(100)
        network.setAway("dev-both-b")
        waitUntil { alice.connectedCount(shared.roomUuid) == 0 && bob.connectedCount(shared.roomUuid) == 0 }
        bob.type("Line B")
        delay(100)

        network.setAway()
        assertBothEndWith(alice, bob, shared, "A Line B")
    }

    @Test
    fun conflictingEditsTypedWhileTheConnectionWasDyingKeepTheReplacedOne(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-lww-a", "Mac", 6101)
        val bob = createNode(network, "dev-lww-b", "Phone", 6102)
        val shared = shareNote(alice, bob, "Line", "note-lww-1")
        alice.repo.openNoteAcrossSpaces(shared.aliceNoteId)
        bob.repo.openNoteAcrossSpaces(shared.bobNoteId)
        waitUntil { alice.openText() == "Line" && bob.openText() == "Line" }

        network.isLosingFrames = true
        alice.type("Alice wrote this")
        delay(100)
        bob.type("Bob wrote that later")
        delay(100)
        network.setAway("dev-lww-b")
        waitUntil { alice.connectedCount(shared.roomUuid) == 0 && bob.connectedCount(shared.roomUuid) == 0 }

        network.setAway()
        assertBothEndWith(alice, bob, shared, "Bob wrote that later")
        assertTrue(alice.history.snapshotsFor("note-lww-1").any { it.content == "Alice wrote this" })
    }

    private fun PeerNode.hasFile(name: String): Boolean = runBlocking { storage.fileExists("${storage.getStoragePath()}/$name") }

    @Test
    fun attachmentWaitingItsTurnDoesNotTimeOutWhileItsPeerSendsAnother(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-que-a", "Mac", 6111)
        val bob = createNode(network, "dev-que-b", "Phone", 6112, attachmentTimeoutMillis = 500L)
        val shared = shareNote(alice, bob, "Pictures", "note-que-1")
        val first = "aaaaaaaa-1111-2222-3333-555555555555.png"
        val queued = "bbbbbbbb-1111-2222-3333-555555555555.png"

        val peer = alice.transport.connect("dev-que-b", 6112)!!
        peer.send(encodeLanMessage(LanMessage.Hello("dev-que-z", "Tablet", shared.roomUuid, "Shared LAN", tcpPort = 6113)))
        peer.send(
            encodeLanMessage(
                LanMessage.NoteContentPatch(
                    shared.roomUuid, "note-que-1", "Shared", "![a]($first)\n![b]($queued)", "", System.currentTimeMillis() + 5_000, "dev-que-z",
                ),
            ),
        )
        waitUntil { bob.service.attachmentTransfersFlow.value.keys.containsAll(listOf(first, queued)) }
        // A long file first, over twice the time a request may stay silent
        repeat(10) { index ->
            peer.send(encodeLanMessage(LanMessage.AttachmentChunk(shared.roomUuid, first, index, 10, Base64.encode(byteArrayOf(index.toByte())))))
            delay(120)
        }
        peer.send(encodeLanMessage(LanMessage.AttachmentChunk(shared.roomUuid, queued, 0, 1, Base64.encode(byteArrayOf(7)))))
        waitUntil(onTimeout = { "transfers=${bob.service.attachmentTransfersFlow.value}" }) { bob.hasFile(first) && bob.hasFile(queued) }
        peer.close()
    }

    @Test
    fun attachmentIsAskedOfAnotherPeerWhenTheFirstStaysSilent(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-sil-a", "Mac", 6121)
        val bob = createNode(network, "dev-sil-b", "Phone", 6122, attachmentTimeoutMillis = 300L)
        val pic = "cccccccc-1111-2222-3333-555555555555.png"
        val shared = shareNote(alice, bob, "![a]($pic)", "note-sil-1")
        waitUntil { bob.service.attachmentTransfersFlow.value[pic] == AttachmentTransfer.Failed }
        alice.storage.saveFileNamed(pic, byteArrayOf(1, 2, 3))

        val peer = alice.transport.connect("dev-sil-b", 6122)!!
        peer.send(encodeLanMessage(LanMessage.Hello("dev-sil-z", "Tablet", shared.roomUuid, "Shared LAN", tcpPort = 6123)))
        waitUntil(onTimeout = { "transfers=${bob.service.attachmentTransfersFlow.value}" }) { bob.hasFile(pic) }
        peer.close()
    }

    @Test
    fun allNotesInSpaceReturnsEveryNoteOfThatSpaceOnly(): Unit = runBlocking {
        val node = createNode(InMemoryLanNetwork(), "dev-q-a", "Mac", 6131)
        val personalId = node.repo.ensureDefaultSpace("Personal").let { node.db.spaceDao().liveSpaces().first().id }
        val lanId = node.service.createLanSpace("Room")
        suspend fun fill(spaceId: Long, prefix: String) {
            val containerId = node.db.containerDao().insertLast(ContainerEntity(name = "Box", color = ContainerColor.Blue, spaceId = spaceId))
            val inSpace = node.repo.createFolder(FolderEntity(name = "Direct", spaceId = spaceId))
            val inContainer = node.repo.createFolder(FolderEntity(name = "Boxed", containerId = containerId))
            node.repo.createNote(NotePlace.Folder(inSpace), "a", "a", uuid = "$prefix-folder")
            val trashed = node.repo.createNote(NotePlace.Folder(inContainer), "b", "b", uuid = "$prefix-boxed")
            node.db.noteDao().upsert(NoteEntity(folderId = null, containerId = containerId, title = "c", content = "c", uuid = "$prefix-direct"))
            val row = node.db.sharedDriveDao().noteById(trashed)!!
            node.db.sharedDriveDao().updateNoteFromShared(row.id, row.title, row.content, row.folderId, row.containerId, row.position, 5L, 5L)
        }
        fill(personalId, "personal")
        fill(lanId, "lan")
        assertEquals(
            listOf("lan-folder", "lan-boxed", "lan-direct"),
            node.db.sharedDriveDao().allNotesInSpace(lanId).map { it.uuid },
        )
    }

    @Test
    fun editMadeInANoteOpenedAloneSurvivesARenameMadeOnThePeerMeanwhile(): Unit = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "dev-late-a", "Mac", 6141)
        val bob = createNode(network, "dev-late-b", "Phone", 6142)
        val shared = shareNote(alice, bob, "Old text", "note-late-1")

        // Opened only once Bob is gone: Alice remembers no text shared with him
        network.setAway("dev-late-b")
        waitUntil { alice.connectedCount(shared.roomUuid) == 0 && bob.connectedCount(shared.roomUuid) == 0 }
        alice.repo.openNoteAcrossSpaces(shared.aliceNoteId)
        waitUntil { alice.openText() == "Old text" }
        delay(300)
        alice.type("Newer text")
        delay(300)
        val row = bob.db.sharedDriveDao().noteById(shared.bobNoteId)!!
        bob.db.sharedDriveDao().updateNoteFromShared(
            row.id, "Renamed", row.content, row.folderId, row.containerId, row.position, null, System.currentTimeMillis() + 60_000,
        )

        network.setAway()
        assertBothEndWith(alice, bob, shared, "Newer text")
        assertEquals("Renamed", alice.db.sharedDriveDao().noteById(shared.aliceNoteId)?.title)
        assertEquals("Renamed", bob.db.sharedDriveDao().noteById(shared.bobNoteId)?.title)
    }
}
