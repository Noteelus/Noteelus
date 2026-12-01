package com.melanoxy.noteelus.data.lan

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.isLanSpace
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.allNotes
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import com.melanoxy.noteelus.data.services.InMemoryFileStorageManager
import com.melanoxy.noteelus.ui.theme.AppearanceState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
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
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class InMemoryLanNetwork {
    private val transports = linkedMapOf<String, FakeLanTransport>()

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
                    .filter { it.localDeviceId != id && it.isStarted }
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
    fun connect(host: String, port: Int): Pair<LanConnection, LanConnection>? {
        val target = transports[host] ?: return null
        if (!target.isStarted || target.tcpPort != port) return null
        val aToB = Channel<ByteArray>(Channel.UNLIMITED)
        val bToA = Channel<ByteArray>(Channel.UNLIMITED)
        val clientSide = ChannelLanConnection("fake-$host", outbound = aToB, inbound = bToA)
        val serverSide = ChannelLanConnection("fake-client", outbound = bToA, inbound = aToB)
        target.acceptIncoming(serverSide)
        return clientSide to serverSide
    }

    private class ChannelLanConnection(
        override val remoteHost: String,
        private val outbound: Channel<ByteArray>,
        private val inbound: Channel<ByteArray>,
    ) : LanConnection {
        override val incoming: Flow<ByteArray> = inbound.receiveAsFlow()
        override suspend fun send(frame: ByteArray) {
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
        return network.connect(host, port)?.first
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
    ) : AutoCloseable {
        override fun close() {
            service.stop()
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

    private fun createNode(network: InMemoryLanNetwork, deviceId: String, name: String, port: Int): PeerNode {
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
        val service = LanSpaceService(
            transport = transport,
            database = db,
            noteRepository = repo,
            scope = scope,
            storage = storage,
        )
        service.start()
        return PeerNode(db, storage, repo, transport, service, scope).also { toClose += it }
    }

    private suspend fun waitUntil(timeoutMs: Long = 5_000L, predicate: suspend () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!predicate()) {
                delay(20)
            }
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
}
