package com.melanoxy.noteelus.data.lan

import com.melanoxy.noteelus.core.crypto.ByteArrayRandomAccessSource
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.database.model.LanReceiveDestination
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.HEAD_ONLY
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.InMemoryLockStore
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepositoryImp
import com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.core.designsystem.theme.AppearanceState
import com.melanoxy.noteelus.testing.data.FakeLanTransport
import com.melanoxy.noteelus.testing.data.InMemoryLanNetwork
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import java.nio.file.Files
import kotlin.io.encoding.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class LanDirectTransferTest {

    private class DirectNode(
        val db: NoteeDatabase,
        val storage: InMemoryFileStorageManager,
        val repo: NoteRepositoryImp,
        val prefs: UserPreferencesRepositoryImp,
        val diskWriter: InMemoryLanDirectDiskWriter,
        val noteFiles: NoteFiles,
        val transport: LanTransport,
        val lanSpace: LanSpaceService,
        val direct: LanDirectTransferService,
        val events: MutableList<LanDirectTransferEvent>,
        val scope: CoroutineScope,
        val appLock: AppLock,
    ) : AutoCloseable {
        override fun close() {
            runBlocking {
                lanSpace.stopAndAwait()
                scope.coroutineContext[Job]?.cancelAndJoin()
            }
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
        diskWriter: InMemoryLanDirectDiskWriter = InMemoryLanDirectDiskWriter(),
        // Real files, and a real connection, for what only they can show
        folder: File? = null,
        transportIn: ((CoroutineScope) -> LanTransport)? = null,
    ): DirectNode {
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
        runBlocking {
            repo.ensureDefaultSpace("Personal")
            repo.createFolder(FolderEntity(name = "Notes"))
        }
        val deviceSettings = InMemoryDeviceSettings()
        val prefs = UserPreferencesRepositoryImp(db.userPreferencesDao(), deviceSettings)
        folder?.let { runBlocking { prefs.setLanReceiveDiskFolder(it.path) } }
        val noteFiles = NoteFiles(storage = storage, database = db)
        val lockStore = InMemoryLockStore()
        val appLock = AppLock(lockStore, null, scope, iterations = 1_000)
        val transport = transportIn?.invoke(scope) ?: FakeLanTransport(network, deviceId, name, port)
        val lanSpace = LanSpaceService(
            transport = transport,
            database = db,
            noteRepository = repo,
            scope = scope,
            storage = storage,
            noteFiles = noteFiles,
            roomKeyStore = InMemoryLockStore(),
            passwordIterations = 100_000,
        )
        val direct = LanDirectTransferService(
            transport = transport,
            database = db,
            noteRepository = repo,
            userPreferencesRepository = prefs,
            diskWriter = if (folder != null) DesktopLanDirectDiskWriter() else diskWriter,
            scope = scope,
            noteFiles = noteFiles,
            sources = StoredFileSources(storage, vault = null),
            appLock = appLock,
        )
        lanSpace.directIncomingHandler = direct
        val events = mutableListOf<LanDirectTransferEvent>()
        scope.launch {
            direct.eventsFlow.collect { synchronized(events) { events += it } }
        }
        lanSpace.start()
        runBlocking { waitUntil { transport.tcpPort != 0 && (transport as? FakeLanTransport)?.isStarted != false } }
        return DirectNode(db, storage, repo, prefs, diskWriter, noteFiles, transport, lanSpace, direct, events, scope, appLock)
            .also { toClose += it }
    }

    private suspend fun waitUntil(timeoutMs: Long = 5_000L, predicate: suspend () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!predicate()) delay(15L)
        }
    }

    private fun DirectNode.peerOf(): LanPeer = LanPeer(
        deviceId = transport.localDeviceId,
        deviceName = transport.localDeviceName,
        host = transport.localDeviceId,
        port = transport.tcpPort,
    )

    @Test
    fun fileSendAcceptToDiskSanitizesTraversalAndDeduplicatesCollisions() = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "alice", "Alice Mac", 7101)
        val bob = createNode(network, "bob", "Bob PC", 7102)
        val payload = ByteArray(400_000) { (it * 31 % 251).toByte() } // spans 2 chunks

        alice.direct.sendFiles(
            peer = bob.peerOf(),
            files = listOf(
                LanDirectOutgoingFile("../../evil/report.pdf") { ByteArrayRandomAccessSource(payload) }
            ),
        )

        waitUntil { bob.direct.pendingOffersFlow.value.size == 1 }
        val offer1 = bob.direct.pendingOffersFlow.value.first()
        assertEquals("report.pdf", offer1.files.single().displayName)
        bob.direct.acceptOffer(offer1.transferId, LanDirectAcceptTarget.Disk)

        waitUntil {
            synchronized(bob.events) { bob.events.any { it is LanDirectTransferEvent.ReceivedToDisk } } &&
                synchronized(alice.events) { alice.events.any { it is LanDirectTransferEvent.Sent } }
        }
        assertContentEquals(payload, bob.diskWriter.savedFiles["report.pdf"])

        // Send a second file with the same name -> saved as "report (2).pdf"
        val payload2 = "second version".encodeToByteArray()
        alice.direct.sendFiles(
            peer = bob.peerOf(),
            files = listOf(
                LanDirectOutgoingFile("report.pdf") { ByteArrayRandomAccessSource(payload2) }
            ),
        )
        waitUntil { bob.direct.pendingOffersFlow.value.size == 1 }
        bob.direct.acceptOffer(bob.direct.pendingOffersFlow.value.first().transferId, LanDirectAcceptTarget.Disk)
        waitUntil { bob.diskWriter.savedFiles.containsKey("report (2).pdf") }
        assertContentEquals(payload2, bob.diskWriter.savedFiles["report (2).pdf"])
    }

    @Test
    fun multiFileSendAcceptToNewNoteCreatesNoteWithEmbedsAndBytes() = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "alice", "Alice Mac", 7111)
        val bob = createNode(network, "bob", "Bob PC", 7112)
        val bytesA = "photo-a".encodeToByteArray()
        val bytesB = "doc-b".encodeToByteArray()

        alice.direct.sendFiles(
            peer = bob.peerOf(),
            files = listOf(
                LanDirectOutgoingFile("beach.jpg") { ByteArrayRandomAccessSource(bytesA) },
                LanDirectOutgoingFile("agenda.txt") { ByteArrayRandomAccessSource(bytesB) },
            ),
        )

        waitUntil { bob.direct.pendingOffersFlow.value.size == 1 }
        bob.direct.acceptOffer(bob.direct.pendingOffersFlow.value.first().transferId, LanDirectAcceptTarget.NewNote)

        waitUntil {
            synchronized(bob.events) { bob.events.any { it is LanDirectTransferEvent.ReceivedToNote } }
        }
        val received = synchronized(bob.events) {
            bob.events.filterIsInstance<LanDirectTransferEvent.ReceivedToNote>().first()
        }
        assertTrue(received.isNewNote)
        assertEquals(2, received.fileCount)
        val note = bob.db.noteDao().getNoteById(received.noteId).first()
        assertNotNull(note)
        assertTrue("![beach](" in note.content)
        assertTrue("![agenda](" in note.content)
        assertEquals(2, bob.storage.storedFileSizes().size)
    }

    @Test
    fun fileSendAcceptToCurrentNoteAppendsOrFallsBackToNewNote() = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "alice", "Alice Mac", 7121)
        val bob = createNode(network, "bob", "Bob PC", 7122)
        val place = bob.repo.defaultNotePlaceInActiveSpace(createFolderIfEmpty = true)!!
        val existingId = bob.repo.createNote(place = place, title = "Trip", content = "Day 1", uuid = "trip-note-uuid")
        bob.repo.noteEditorSession.openNote(existingId, withItsCaret = false)
        waitUntil { bob.repo.noteEditorSession.openNoteId == existingId }

        val bytes = "ticket-bytes".encodeToByteArray()
        alice.direct.sendFiles(
            peer = bob.peerOf(),
            files = listOf(LanDirectOutgoingFile("ticket.pdf") { ByteArrayRandomAccessSource(bytes) }),
        )
        waitUntil { bob.direct.pendingOffersFlow.value.size == 1 }
        bob.direct.acceptOffer(bob.direct.pendingOffersFlow.value.first().transferId, LanDirectAcceptTarget.CurrentNote)

        waitUntil {
            synchronized(bob.events) { bob.events.any { it is LanDirectTransferEvent.ReceivedToNote } }
        }
        val received = synchronized(bob.events) {
            bob.events.filterIsInstance<LanDirectTransferEvent.ReceivedToNote>().first()
        }
        assertFalse(received.isNewNote)
        assertEquals(existingId, received.noteId)
        val updated = bob.db.noteDao().getNoteById(existingId).first()!!
        assertTrue(updated.content.contains("Day 1"))
        assertTrue(updated.content.contains("![ticket]("))
    }

    @Test
    fun noteSendWithAttachmentImportsNoteAndRemapsStoredName() = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "alice", "Alice Mac", 7131)
        val bob = createNode(network, "bob", "Bob PC", 7132)
        val place = alice.repo.defaultNotePlaceInActiveSpace(createFolderIfEmpty = true)!!
        val attBytes = "image-payload-123".encodeToByteArray()
        val stored = alice.storage.saveFile("photo.png", attBytes)
        val storedName = stored.substringAfterLast('/')
        val noteId = alice.repo.createNote(
            place = place,
            title = "Shared Recipe",
            content = "Ingredients:\n![Cake]($storedName)",
            uuid = "recipe-uuid-1",
        )

        alice.direct.sendNote(bob.peerOf(), noteId)
        waitUntil { bob.direct.pendingOffersFlow.value.size == 1 }
        val offer = bob.direct.pendingOffersFlow.value.first()
        assertEquals(LanDirectKind.NOTE, offer.kind)
        assertEquals("Shared Recipe", offer.noteTitle)
        assertEquals(1, offer.files.size)
        bob.direct.acceptOffer(offer.transferId, LanDirectAcceptTarget.ImportNote)

        waitUntil {
            synchronized(bob.events) { bob.events.any { it is LanDirectTransferEvent.ReceivedToNote } } &&
                synchronized(alice.events) { alice.events.any { it is LanDirectTransferEvent.Sent } }
        }
        val received = synchronized(bob.events) {
            bob.events.filterIsInstance<LanDirectTransferEvent.ReceivedToNote>().first()
        }
        val imported = bob.db.noteDao().getNoteById(received.noteId).first()!!
        assertEquals("Shared Recipe", imported.title)
        assertTrue("Ingredients:" in imported.content)
        val bobFiles = bob.storage.storedFileSizes()
        assertEquals(1, bobFiles.size)
        val bobStoredName = bobFiles.keys.first()
        assertTrue("![Cake]($bobStoredName)" in imported.content)
        assertContentEquals(attBytes, bob.storage.readFile("${bob.storage.getStoragePath()}/$bobStoredName"))
    }

    @Test
    fun declineSendsZeroFileChunks() = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "alice", "Alice Mac", 7141)
        val bob = createNode(network, "bob", "Bob PC", 7142)
        network.clearRecordedFrames()

        val bytes = "secret-ish".encodeToByteArray()
        alice.direct.sendFiles(
            peer = bob.peerOf(),
            files = listOf(LanDirectOutgoingFile("notes.txt") { ByteArrayRandomAccessSource(bytes) }),
        )
        waitUntil { bob.direct.pendingOffersFlow.value.size == 1 }
        bob.direct.declineOffer(bob.direct.pendingOffersFlow.value.first().transferId)

        waitUntil {
            synchronized(alice.events) { alice.events.any { it is LanDirectTransferEvent.SendDeclined } }
        }
        val sentChunks = network.recordedFramesSnapshot().mapNotNull(::decodeLanMessage).filterIsInstance<LanMessage.DirectFileChunk>()
        assertTrue(sentChunks.isEmpty(), "No chunks should be sent when recipient declines")
        assertTrue(bob.diskWriter.savedFiles.isEmpty())
    }

    @Test
    fun autoAcceptSavesDirectlyAndPreferenceInvariantsHold() = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "alice", "Alice Mac", 7151)
        val bob = createNode(network, "bob", "Bob PC", 7152)

        // Default values: ask=true, destination=ASK
        assertTrue(bob.prefs.lanReceiveAskConfirmationFlow.value)
        assertEquals(LanReceiveDestination.ASK, bob.prefs.lanReceiveDestinationFlow.value)

        // Turning off ask while ASK is selected switches destination to DISK
        bob.prefs.setLanReceiveAskConfirmation(false)
        assertFalse(bob.prefs.lanReceiveAskConfirmationFlow.value)
        assertEquals(LanReceiveDestination.DISK, bob.prefs.lanReceiveDestinationFlow.value)

        // Picking ASK while ask is false turns ask back on
        bob.prefs.setLanReceiveDestination(LanReceiveDestination.ASK)
        assertTrue(bob.prefs.lanReceiveAskConfirmationFlow.value)

        // Auto-accept to Disk
        bob.prefs.setLanReceiveAskConfirmation(false)
        val bytes = "auto-saved".encodeToByteArray()
        alice.direct.sendFiles(
            peer = bob.peerOf(),
            files = listOf(LanDirectOutgoingFile("auto.txt") { ByteArrayRandomAccessSource(bytes) }),
        )
        waitUntil {
            synchronized(bob.events) { bob.events.any { it is LanDirectTransferEvent.ReceivedToDisk } }
        }
        assertTrue(bob.direct.pendingOffersFlow.value.isEmpty())
        assertContentEquals(bytes, bob.diskWriter.savedFiles["auto.txt"])
    }

    @Test
    fun lockedAppDeclinesIncomingAndKeychainNoteBlockedOnSend() = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "alice", "Alice Mac", 7161)
        val bob = createNode(network, "bob", "Bob PC", 7162)

        // Keychain note blocked
        val keychainContainerId = alice.db.containerDao().insert(
            ContainerEntity(name = "Passwords", isEncrypted = true, isKeychain = true, uuid = "kc-uuid-1")
        )
        val kcNoteId = alice.db.noteDao().insertLast(
            NoteEntity(
                folderId = null,
                containerId = keychainContainerId,
                title = "",
                content = "",
                uuid = "kc-note-1",
                sealedHead = byteArrayOf(1),
                sealedBody = HEAD_ONLY,
                creationInstant = Instant.fromEpochMilliseconds(0),
                updatedInstant = Instant.fromEpochMilliseconds(0),
            )
        )
        alice.direct.sendNote(bob.peerOf(), kcNoteId)
        waitUntil {
            synchronized(alice.events) {
                alice.events.any { it is LanDirectTransferEvent.SendFailed && it.reason == "keychain_blocked" }
            }
        }

        // Locked recipient declines with reason="locked"
        assertTrue(bob.appLock.setPassword("123456", lockNow = true))
        assertTrue(bob.appLock.state.value.isLocked)
        alice.direct.sendFiles(
            peer = bob.peerOf(),
            files = listOf(LanDirectOutgoingFile("file.txt") { ByteArrayRandomAccessSource("data".encodeToByteArray()) }),
        )
        waitUntil {
            synchronized(alice.events) {
                alice.events.any { it is LanDirectTransferEvent.SendDeclined && it.reason == "locked" }
            }
        }
        assertTrue(bob.direct.pendingOffersFlow.value.isEmpty())
    }

    @Test
    fun sanitizeLanDirectFileNameGuardsWindowsReservedNamesAndTraversal() {
        assertEquals("_CON.txt", sanitizeLanDirectFileName("CON.txt"))
        assertEquals("_nul", sanitizeLanDirectFileName("nul"))
        assertEquals("_COM1.LOG", sanitizeLanDirectFileName("com1.log".uppercase()))
        assertEquals("_LPT9", sanitizeLanDirectFileName("lpt9".uppercase()))
        assertEquals("a.txt", sanitizeLanDirectFileName("../../evil/a.txt"))
    }

    @Test
    fun duplicateTransferIdAndDuplicateFileIdAreRejectedWithoutClobbering() = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "alice", "Alice Mac", 7171)
        val bob = createNode(network, "bob", "Bob PC", 7172)

        val validConn = alice.transport.connect(bob.transport.localDeviceId, bob.transport.tcpPort)!!
        validConn.send(
            encodeLanMessage(
                LanMessage.DirectOffer(
                    transferId = "dup-tx",
                    senderDeviceId = alice.transport.localDeviceId,
                    senderDeviceName = "Alice Mac",
                    kind = LanDirectKind.FILE,
                    files = listOf(LanDirectFileMeta("f1", "original.txt", null, 4L)),
                    totalBytes = 4L,
                )
            )
        )
        waitUntil { bob.direct.pendingOffersFlow.value.size == 1 }

        // Duplicate transferId must be rejected with "duplicate" and preserve original offer
        val dupTxConn = alice.transport.connect(bob.transport.localDeviceId, bob.transport.tcpPort)!!
        var dupTxReason: String? = null
        val dupTxReader = alice.scope.launch {
            dupTxConn.incoming.collect { frame ->
                val resp = decodeLanMessage(frame) as? LanMessage.DirectResponse
                if (resp != null) dupTxReason = resp.reason
            }
        }
        dupTxConn.send(
            encodeLanMessage(
                LanMessage.DirectOffer(
                    transferId = "dup-tx",
                    senderDeviceId = alice.transport.localDeviceId,
                    senderDeviceName = "Alice Mac",
                    kind = LanDirectKind.FILE,
                    files = listOf(LanDirectFileMeta("f2", "hijack.txt", null, 4L)),
                    totalBytes = 4L,
                )
            )
        )
        waitUntil { dupTxReason != null }
        dupTxReader.cancel()
        assertEquals("duplicate", dupTxReason)
        assertEquals("original.txt", bob.direct.pendingOffersFlow.value.single().files.single().displayName)

        // Duplicate fileId inside a single offer must be rejected with "invalid"
        val dupFileConn = alice.transport.connect(bob.transport.localDeviceId, bob.transport.tcpPort)!!
        var dupFileReason: String? = null
        val dupFileReader = alice.scope.launch {
            dupFileConn.incoming.collect { frame ->
                val resp = decodeLanMessage(frame) as? LanMessage.DirectResponse
                if (resp != null) dupFileReason = resp.reason
            }
        }
        dupFileConn.send(
            encodeLanMessage(
                LanMessage.DirectOffer(
                    transferId = "bad-files-tx",
                    senderDeviceId = alice.transport.localDeviceId,
                    senderDeviceName = "Alice Mac",
                    kind = LanDirectKind.FILE,
                    files = listOf(
                        LanDirectFileMeta("same-id", "a.txt", null, 4L),
                        LanDirectFileMeta("same-id", "b.txt", null, 4L),
                    ),
                    totalBytes = 8L,
                )
            )
        )
        waitUntil { dupFileReason != null }
        dupFileReader.cancel()
        assertEquals("invalid", dupFileReason)

        validConn.close()
        dupTxConn.close()
        dupFileConn.close()
    }

    @Test
    fun chunkBeforeAcceptClosesConnectionAndDoesNotCorruptState() = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "alice", "Alice Mac", 7181)
        val bob = createNode(network, "bob", "Bob PC", 7182)

        val conn = alice.transport.connect(bob.transport.localDeviceId, bob.transport.tcpPort)!!
        conn.send(
            encodeLanMessage(
                LanMessage.DirectOffer(
                    transferId = "early-chunk-tx",
                    senderDeviceId = alice.transport.localDeviceId,
                    senderDeviceName = "Alice Mac",
                    kind = LanDirectKind.FILE,
                    files = listOf(LanDirectFileMeta("f1", "early.txt", null, 4L)),
                    totalBytes = 4L,
                )
            )
        )
        waitUntil { bob.direct.pendingOffersFlow.value.any { it.transferId == "early-chunk-tx" } }

        // Sending chunk before accept must drop session and clean pending offer
        conn.send(
            encodeLanMessage(
                LanMessage.DirectFileChunk(
                    transferId = "early-chunk-tx",
                    fileId = "f1",
                    chunkIndex = 0,
                    totalChunks = 1,
                    dataBase64 = Base64.encode("data".encodeToByteArray()),
                )
            )
        )
        waitUntil { bob.direct.pendingOffersFlow.value.isEmpty() }
        assertTrue(bob.diskWriter.savedFiles.isEmpty())
        conn.close()
    }

    @Test
    fun midTransferDisconnectAfterAcceptEmitsReceiveFailed() = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "alice", "Alice Mac", 7191)
        val bob = createNode(network, "bob", "Bob PC", 7192)

        val conn = alice.transport.connect(bob.transport.localDeviceId, bob.transport.tcpPort)!!
        var accepted = false
        val reader = alice.scope.launch {
            conn.incoming.collect { frame ->
                val resp = decodeLanMessage(frame) as? LanMessage.DirectResponse
                if (resp?.accepted == true) accepted = true
            }
        }
        conn.send(
            encodeLanMessage(
                LanMessage.DirectOffer(
                    transferId = "drop-tx",
                    senderDeviceId = alice.transport.localDeviceId,
                    senderDeviceName = "Alice Mac",
                    kind = LanDirectKind.FILE,
                    files = listOf(LanDirectFileMeta("f1", "cut.bin", null, 100L)),
                    totalBytes = 100L,
                )
            )
        )
        waitUntil { bob.direct.pendingOffersFlow.value.any { it.transferId == "drop-tx" } }
        bob.direct.acceptOffer("drop-tx", LanDirectAcceptTarget.Disk)
        waitUntil { accepted }

        // Drop socket before sending any chunks
        reader.cancel()
        conn.close()

        waitUntil {
            synchronized(bob.events) {
                bob.events.any { it is LanDirectTransferEvent.ReceiveFailed && it.transferId == "drop-tx" && it.reason == "disconnected" }
            }
        }
        assertTrue(bob.diskWriter.savedFiles.isEmpty())
    }

    // Bytes made as they are read: a file as long as one likes that is nowhere whole
    private class LongSource(override val size: Long) : RandomAccessByteSource {
        fun byteAt(position: Long): Byte = (position * 31 + position / 1_000_003).toByte()
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
            val count = minOf(length.toLong(), size - position).toInt()
            for (i in 0 until count) buffer[offset + i] = byteAt(position + i)
            return if (count <= 0) -1 else count
        }

        override fun close() {}
    }

    private fun temporaryFolder(): File = Files.createTempDirectory("noteelus-lan").toFile().canonicalFile
        .also { folder -> toClose += AutoCloseable { folder.deleteRecursively() } }

    @Test
    fun aFileTooBigForANoteGoesFromDiskToDisk() = runBlocking {
        val network = InMemoryLanNetwork()
        val folder = temporaryFolder()
        fun socketsIn(scope: CoroutineScope) = DesktopLanTransport(InMemoryDeviceSettings(), scope, enableUdpDiscovery = false)
        val alice = createNode(network, "alice", "Alice Mac", 0, transportIn = ::socketsIn)
        val bob = createNode(network, "bob", "Bob PC", 0, folder = folder, transportIn = ::socketsIn)
        // Even where files are to go into a note without asking
        bob.prefs.setLanReceiveDestination(LanReceiveDestination.NEW_NOTE)
        bob.prefs.setLanReceiveAskConfirmation(false)
        val film = LongSource(LAN_MAX_ATTACHMENT_BYTES + 5_000_001L)

        alice.direct.sendFiles(
            peer = LanPeer("bob", "Bob PC", "127.0.0.1", bob.transport.tcpPort),
            files = listOf(LanDirectOutgoingFile("film.mp4") { film }, LanDirectOutgoingFile("vide.txt") { ByteArrayRandomAccessSource(ByteArray(0)) }),
        )
        waitUntil(60_000) {
            synchronized(alice.events) { alice.events.any { it is LanDirectTransferEvent.Sent } } &&
                synchronized(bob.events) { bob.events.any { it is LanDirectTransferEvent.ReceivedToDisk } }
        }
        assertEquals(setOf("film.mp4", "vide.txt"), folder.list()!!.toSet())
        assertEquals(film.size, File(folder, "film.mp4").length())
        var position = 0L
        File(folder, "film.mp4").inputStream().buffered(1 shl 16).use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                for (i in 0 until count) if (buffer[i] != film.byteAt(position + i)) error("wrong at ${position + i}")
                position += count
            }
        }
        assertEquals(film.size, position)
    }

    @Test
    fun filesTheDiskHasNoRoomForAreRefusedBeforeTheyComeOver() = runBlocking {
        val network = InMemoryLanNetwork()
        val alice = createNode(network, "alice", "Alice Mac", 7201)
        val bob = createNode(network, "bob", "Bob PC", 7202, diskWriter = InMemoryLanDirectDiskWriter(freeBytes = 60_000_000L))
        network.clearRecordedFrames()
        alice.direct.sendFiles(bob.peerOf(), listOf(LanDirectOutgoingFile("film.mp4") { LongSource(4_000_000_000L) }))
        waitUntil { bob.direct.pendingOffersFlow.value.size == 1 }
        bob.direct.acceptOffer(bob.direct.pendingOffersFlow.value.first().transferId, LanDirectAcceptTarget.Disk)
        waitUntil {
            synchronized(alice.events) { alice.events.any { it is LanDirectTransferEvent.SendDeclined && it.reason == "no_space" } } &&
                synchronized(bob.events) { bob.events.any { it is LanDirectTransferEvent.ReceiveFailed && it.reason == "no_space" } }
        }
        assertTrue(network.recordedFramesSnapshot().mapNotNull(::decodeLanMessage).none { it is LanMessage.DirectFileChunk })
        waitUntil { bob.direct.activeTransfersFlow.value.isEmpty() && alice.direct.activeTransfersFlow.value.isEmpty() }
    }

    @Test
    fun aTransferCutOnTheWayLeavesNothingOnTheDisk() = runBlocking {
        val network = InMemoryLanNetwork()
        val folder = temporaryFolder()
        val alice = createNode(network, "alice", "Alice Mac", 7211)
        val bob = createNode(network, "bob", "Bob PC", 7212, folder = folder)
        val conn = alice.transport.connect(bob.transport.localDeviceId, bob.transport.tcpPort)!!
        val size = LAN_ATTACHMENT_CHUNK_BYTES + 10L
        conn.send(
            encodeLanMessage(
                LanMessage.DirectOffer("cut-tx", "alice", "Alice Mac", LanDirectKind.FILE, files = listOf(LanDirectFileMeta("f1", "cut.bin", null, size)), totalBytes = size)
            )
        )
        waitUntil { bob.direct.pendingOffersFlow.value.isNotEmpty() }
        bob.direct.acceptOffer("cut-tx", LanDirectAcceptTarget.Disk)
        waitUntil { bob.direct.activeTransfersFlow.value.isNotEmpty() }
        conn.send(encodeLanMessage(LanMessage.DirectFileChunk("cut-tx", "f1", 0, 2, Base64.encode(ByteArray(LAN_ATTACHMENT_CHUNK_BYTES)))))
        waitUntil { folder.listFiles()!!.any { it.length() == LAN_ATTACHMENT_CHUNK_BYTES.toLong() } }
        assertFalse(File(folder, "cut.bin").exists(), "a half file is shown as whole")
        conn.close()
        waitUntil { synchronized(bob.events) { bob.events.any { it is LanDirectTransferEvent.ReceiveFailed } } }
        assertEquals(emptyList(), folder.list()!!.toList())
    }

    // The sender of a long film hears nothing until its end: the connection used to be given up after
    // thirty seconds
    @Test
    fun aConnectionWaitsAsLongAsItIsTold() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val server = DesktopLanTransport(InMemoryDeviceSettings(), scope, enableUdpDiscovery = false)
        toClose += AutoCloseable { server.stop(); scope.cancel() }
        val accepted = mutableListOf<LanConnection>()
        scope.launch { server.incomingConnections.collect { synchronized(accepted) { accepted += it } } }
        delay(100)
        server.start { emptyList() }
        suspend fun isGivenUpAfter(silence: Int): Boolean {
            val conn = server.connect("127.0.0.1", server.tcpPort)!!
            conn.allowSilence(150)
            conn.allowSilence(silence)
            val reading = scope.launch { conn.incoming.collect {} }
            delay(600)
            return reading.isCompleted.also { conn.close() }
        }
        assertTrue(isGivenUpAfter(150))
        assertFalse(isGivenUpAfter(0))
    }
}
