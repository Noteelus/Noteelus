package com.melanoxy.noteelus.testing.data

import com.melanoxy.noteelus.core.crypto.ContainerCipher
import com.melanoxy.noteelus.core.crypto.platformCipherSuite
import com.melanoxy.noteelus.core.database.dao.SyncedNoteRow
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.UPLOAD_PIECE_BYTES
import com.melanoxy.noteelus.core.drive.driveHttpClient
import com.melanoxy.noteelus.data.drive.DriveConflict
import com.melanoxy.noteelus.data.drive.DriveSyncService
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.core.FakeDriveAuth
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager
import com.melanoxy.noteelus.core.platform.NoteVersionHistoryStore
import com.melanoxy.noteelus.data.notes.vault.SealedFiles
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlin.test.assertIs
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

// One device: its own database and repository, the real sync, and Drive through its own engine.
// Autosave waits long, so that only flush and sync write the open note
class SyncDevice(
    drive: FakeDrive,
    val database: NoteeDatabase = inMemoryNoteeDatabase(),
    val auth: FakeDriveAuth = FakeDriveAuth(),
    afterAnEdit: Duration = 5.seconds,
    syncHeld: () -> Boolean = { false },
    val storage: InMemoryFileStorageManager = InMemoryFileStorageManager(),
    filesAfterNotes: Boolean = false,
    pieceBytes: Int = UPLOAD_PIECE_BYTES,
    lookAgainFirst: Duration = 15.seconds,
    every: Duration = 5.minutes,
    // A vault of encrypted containers, with a cipher of a small count, its sealed files in a folder
    // of its own, and Drive's sealed pass, as the app always has. Without it the device is an app
    // from before lot K5: it never sees a sealed item
    encrypts: Boolean = true,
    forceOnlineOnlyMedia: Boolean = false,
) : AutoCloseable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val dataFolder: File? = if (encrypts) createTempDirectory("device").toFile() else null
    val sealedFiles: SealedFiles? = dataFolder?.let { SealedFiles(it.path) }
    val vault: ContainerVault? =
        if (encrypts) ContainerVault(ContainerCipher(checkNotNull(platformCipherSuite()), 1_000), database, scope, sealedFiles) else null
    val repository = NoteRepositoryImp(
        database.folderDao(), database.noteDao(), database.explorerOrderDao(), database.trashDao(), database.containerDao(), scope,
        autosaveDebounceMillis = 60_000, vault = vault, spaceDao = database.spaceDao(),
    )
    val session get() = repository.noteEditorSession
    val dao = database.driveDao()
    val versionHistory = NoteVersionHistoryStore(storage)
    val pauses = mutableListOf<Long>()
    var onCaptureVideoPoster: (suspend (filePath: String, storedName: String) -> Unit)? = null
    val sync = DriveSyncService(
        auth, DriveClient(driveHttpClient(drive.engine()), auth, pause = { pauses += it }, pieceBytes = pieceBytes), dao, session, scope, afterAnEdit = afterAnEdit, every = every, isHeld = syncHeld,
        storage = storage, filesAfterNotes = filesAfterNotes, lookAgainFirst = lookAgainFirst,
        vault = vault, database = if (encrypts) database else null, settlesAtUnlock = false,
        captureVideoPoster = { filePath, storedName -> onCaptureVideoPoster?.invoke(filePath, storedName) },
        versionHistory = versionHistory,
        forceOnlineOnlyMedia = forceOnlineOnlyMedia,
    )

    // A sync of the notes, then a pass of their files
    suspend fun syncedWithFiles() {
        synced()
        sync.syncFilesNow()
    }

    // A file kept on this device as the app keeps an attachment, by its stored name
    suspend fun file(name: String, bytes: ByteArray) {
        storage.saveFileNamed(name, bytes)
    }

    fun fileOrNull(name: String): ByteArray? = storage.files["${storage.getStoragePath()}/$name"]

    // What the owner of this device answers when a move out made on another device waits for the
    // container's password here (the owner's decision of 14 November): yes, with the password, after
    // each sync that leaves something waiting; no (Annuler); or nothing yet (asked later, by the test)
    enum class Exits { SaysYes, Refuses, AskedLater }

    var exits = Exits.SaysYes

    // The password typed here for every container something waits for, locked or open (a test's
    // owner opens the container to see the line; the yes itself opens nothing), then the sync that
    // follows it. The containers answered
    suspend fun sayYesToWhatWaits(password: String = CONTAINER_PASSWORD): List<String> {
        val vault = vault ?: return emptyList()
        return sync.takenOutEverywhere.mapNotNull { taken ->
            val pass = vault.passToLeave(taken.container.id, password.toCharArray()).pass ?: return@mapNotNull null
            if (sync.followOut(taken, pass)) taken.container.name else null
        }
    }

    suspend fun syncNow(): DriveSyncState {
        sync.syncNow()
        if (exits == Exits.SaysYes) sayYesToWhatWaits()
        return sync.state.value
    }

    // A sync that must end well, with what went wrong if it did not
    suspend fun synced() {
        val state = syncNow()
        assertIs<DriveSyncState.Synced>(state, "$state ${sync.lastUnexpected?.stackTraceToString().orEmpty()}")
    }

    suspend fun folder(name: String, containerId: Long? = null): Long =
        repository.createFolder(FolderEntity(name = name, containerId = containerId))

    suspend fun container(name: String, color: ContainerColor = ContainerColor.Grey): Long = repository.createContainer(name, color)

    // A note directly in a container
    suspend fun noteIn(containerId: Long, title: String, content: String): Long =
        database.noteDao().insertLast(NoteEntity(folderId = null, containerId = containerId, title = title, content = content))

    suspend fun containers(): List<ContainerEntity> = dao.allContainers().sortedBy { it.id }

    suspend fun note(folderId: Long, title: String, content: String): Long =
        database.noteDao().insertLast(NoteEntity(folderId = folderId, title = title, content = content))

    // An edit of a note that is not open, as the explorer's or the pane's writes are
    suspend fun edit(noteId: Long, content: String) {
        database.noteDao().updateContentNote(noteId, content, Clock.System.now().toEpochMilliseconds())
    }

    suspend fun notes(): List<SyncedNoteRow> = dao.allNotes().sortedBy { it.id }

    suspend fun note(title: String): SyncedNoteRow = notes().single { it.title == title }

    suspend fun noteOrNull(uuid: String): SyncedNoteRow? = dao.note(uuid)

    suspend fun liveNotes(): List<SyncedNoteRow> = notes().filter { it.deletedAt == null }

    suspend fun folders(): List<FolderEntity> = dao.allFolders().sortedBy { it.id }

    suspend fun conflicts(): List<DriveConflict> = sync.conflicts.first()

    private val fakeDrive = drive

    // The app quit and launched again: what this device holds on disk (its database, its files) and
    // nothing of what it held in memory (the vault's keys, Drive's approvals). The old one is not
    // closed: its database is the new one's
    fun restarted(): SyncDevice {
        scope.cancel()
        return SyncDevice(fakeDrive, database = database, auth = auth, storage = storage).also { it.exits = exits }
    }

    override fun close() {
        // A query still running when the database closes crashes the test JVM in SQLite
        runBlocking { withTimeoutOrNull(5_000) { scope.coroutineContext[Job]?.cancelAndJoin() } }
        scope.cancel()
        database.close()
        dataFolder?.deleteRecursively()
    }
}
