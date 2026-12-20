package com.melanoxy.noteelus.data.vault

import androidx.room3.PooledConnection
import androidx.room3.useWriterConnection
import androidx.room3.withWriteTransaction
import com.melanoxy.noteelus.data.cipher.ContainerCipher
import com.melanoxy.noteelus.data.cipher.ContainerKey
import com.melanoxy.noteelus.data.cipher.FileOpening
import com.melanoxy.noteelus.data.cipher.FileReaderOpening
import com.melanoxy.noteelus.data.cipher.KeyFileChange
import com.melanoxy.noteelus.data.cipher.KeyFileFacts
import com.melanoxy.noteelus.data.cipher.KeyFileOpening
import com.melanoxy.noteelus.data.cipher.SealedFileReader
import com.melanoxy.noteelus.data.drive.DriveException
import com.melanoxy.noteelus.data.drive.sealedNoteFile
import com.melanoxy.noteelus.data.drive.sha256Hex
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import com.melanoxy.noteelus.data.local.domain.entities.sealed.DELETE_SEALED
import com.melanoxy.noteelus.data.local.domain.entities.sealed.SEALED_CONTAINER
import com.melanoxy.noteelus.data.local.domain.entities.sealed.SEALED_FOLDER
import com.melanoxy.noteelus.data.local.domain.entities.sealed.SEALED_KEY
import com.melanoxy.noteelus.data.local.domain.entities.sealed.SEALED_NOTE
import com.melanoxy.noteelus.data.cipher.NewContainerKey
import com.melanoxy.noteelus.data.cipher.PieceKind
import com.melanoxy.noteelus.data.cipher.PieceOpening
import com.melanoxy.noteelus.data.cipher.RecoveryKey
import com.melanoxy.noteelus.data.drive.attachmentNamesOf
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.HEAD_ONLY
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.sealed.ContainerKeyEntity
import com.melanoxy.noteelus.data.local.domain.entities.sealed.DriveDeleteForGoodEntity
import com.melanoxy.noteelus.data.local.domain.entities.sealed.SealedSyncEntity
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.MEDIA_STORAGE_LOCAL
import com.melanoxy.noteelus.data.local.domain.model.NoteMediaStorage
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import kotlin.uuid.Uuid
import com.melanoxy.noteelus.data.local.domain.model.PasteOutcome
import com.melanoxy.noteelus.data.local.dao.copyTitleOf
import com.melanoxy.noteelus.data.repository.noteRepository.ContainerLockedException
import com.melanoxy.noteelus.data.repository.noteRepository.Insertion
import com.melanoxy.noteelus.data.repository.noteRepository.LeftNote
import com.melanoxy.noteelus.data.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.data.repository.noteRepository.NoteOpening
import com.melanoxy.noteelus.data.repository.noteRepository.SealedNotes
import com.melanoxy.noteelus.data.repository.noteRepository.Writing
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import com.melanoxy.noteelus.data.services.AppDiagnostics
import com.melanoxy.noteelus.data.services.NoteVersionHistoryStore
import com.melanoxy.noteelus.data.lock.SystemAnswer
import com.melanoxy.noteelus.data.lock.SystemUnlock
import com.melanoxy.noteelus.data.lock.SystemUnlockKind
import com.melanoxy.noteelus.data.lock.UnavailableSystemUnlock
import com.melanoxy.noteelus.data.services.NoteeKeyStore
import com.melanoxy.noteelus.data.services.canKeepKeys
import com.melanoxy.noteelus.data.services.storageFileName
import com.melanoxy.noteelus.notee.NoteeKey
import com.melanoxy.noteelus.ui.screens.composition.apiAnswersFileName
import kotlin.io.encoding.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import com.melanoxy.noteelus.utils.IoDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Instant

// The minutes away after which the open containers lock (docs/design/encrypted-containers.md, §4);
// 0 is only when the app closes. 5 at first
val CONTAINER_LOCK_MINUTES = listOf(1, 5, 15, 0)
const val CONTAINER_LOCK_MINUTES_DEFAULT = 5
private const val LOCK_MINUTES_SETTING = "containers.lockAfterMinutes"

// A wrong password waits this long the first time, twice as long each time after, up to the most:
// per container, in memory, as the app lock's
private const val FIRST_WAIT_MILLIS = 1_000L
private const val LONGEST_WAIT_MILLIS = 30_000L

// Behind the app lock, how long before a lock that could not save its note is tried again
private const val LOCK_RETRY_MILLIS = 30_000L

const val VAULT_BIOMETRIC_KEYCHAIN_SERVICE = "com.melanoxy.noteelus.vault.biometric"
private const val BIOMETRIC_KEY_PREFIX = "vault_"

class VaultBiometricKeyStore(val store: NoteeKeyStore)

private val EPOCH = Instant.fromEpochMilliseconds(0)

// Which containers are open, and the files their encryption still has to seal. filesPaused: those
// « Arrêter » left, by container, for « Reprendre le chiffrement (12 fichiers) » while it is open
data class VaultState(
    val open: Set<String> = emptySet(),
    val filesLeft: Map<String, Int> = emptyMap(),
    val filesPaused: Map<String, Int> = emptyMap(),
    // How many pastes or drops have crossed the border of an encrypted container (lot K4): the pane
    // reads the open note again at each, its files being where its new side keeps them
    val crossings: Int = 0,
    // Containers enrolled for OS biometric/system unlock on this device
    val biometricContainers: Set<String> = emptySet(),
    // Incremented when an open container adopts another key in place (mergeInto), so collectors
    // combining VaultState with sealedConflictsFlow re-decrypt with the swapped key.
    val keySwaps: Int = 0,
)

// What a password, a recovery key or an encryption gave
sealed interface VaultAnswer {
    data object Done : VaultAnswer
    data class Wrong(val retryAtMillis: Long) : VaultAnswer
    data class Waiting(val retryAtMillis: Long) : VaultAnswer
    // Its key file, here: Drive's copy is lot K5's to try
    data object KeyFileDamaged : VaultAnswer
    data object NewerFormat : VaultAnswer
    // Removing the encryption: a row of it does not open, so nothing was removed
    data object RowsDamaged : VaultAnswer
    // Removing the encryption: some attachments are online-only or not yet local
    data object FilesNotLocal : VaultAnswer
    // Encrypting: a Drive conflict of it is to settle first
    data object ConflictsFirst : VaultAnswer
    // No cipher on this system (iOS)
    data object Unavailable : VaultAnswer
    // Not an encrypted container, or not one any more, or one already encrypted, or gone
    data object NotThere : VaultAnswer
}

// The answer of an encryption: the recovery key to show once
sealed interface Encryption {
    class Encrypted(val recoveryKey: RecoveryKey) : Encryption
    class Refused(val answer: VaultAnswer) : Encryption
}

data class FileRecoveryResult(
    val recovered: Int,
    val remainingDamaged: Int,
    val wrongCredentials: Boolean,
    val noCandidateKeys: Boolean,
)

// The key of an encryption made before anything is sealed, so that the dialog shows its recovery key
// and « Annuler » there encrypts nothing (lot K3). Its owner either hands it to encrypt, which then
// owns it, or discards it
class PreparedEncryption internal constructor(
    val containerId: Long,
    internal val made: NewContainerKey,
    internal val saveBiometric: Boolean = false,
) {
    val recoveryKey: RecoveryKey get() = made.recoveryKey

    // Once given to encrypt, the key may be the vault's: never wiped from here, never given twice
    @OptIn(kotlin.concurrent.atomics.ExperimentalAtomicApi::class)
    private val isHandedOver = kotlin.concurrent.atomics.AtomicBoolean(false)

    // Annuler, the dialog dismissed, the app lock: nothing was sealed, both keys are wiped
    fun discard() {
        if (handOver()) {
            made.key.wipe()
            made.recoveryKey.wipe()
        }
    }

    // true the first time only
    @OptIn(kotlin.concurrent.atomics.ExperimentalAtomicApi::class)
    internal fun handOver(): Boolean = isHandedOver.compareAndSet(false, true)

    override fun toString() = "PreparedEncryption($containerId)"
}

sealed interface Preparation {
    class Prepared(val encryption: PreparedEncryption) : Preparation
    class Refused(val answer: VaultAnswer) : Preparation
}

sealed interface SystemPreparation {
    class Prepared(val encryption: PreparedEncryption) : SystemPreparation
    data class NotVerified(val answer: SystemAnswer) : SystemPreparation
    data class Refused(val answer: VaultAnswer) : SystemPreparation
}

sealed interface SystemVaultAnswer {
    data object Done : SystemVaultAnswer
    data class NotVerified(val answer: SystemAnswer) : SystemVaultAnswer
    data class Refused(val answer: VaultAnswer) : SystemVaultAnswer
    data object StaleKey : SystemVaultAnswer
}

sealed interface SystemExitAnswer {
    class Granted(val pass: ExitPass) : SystemExitAnswer
    data class NotVerified(val answer: SystemAnswer) : SystemExitAnswer
    data class Refused(val answer: VaultAnswer) : SystemExitAnswer
    data object StaleKey : SystemExitAnswer
}

// Prepared atomic creation of an always-encrypted Keychain container ("Trousseau"):
// no ContainerEntity row exists in SQLite until commitKeychainCreation() runs.
class PreparedKeychainCreation internal constructor(
    val name: String,
    val color: ContainerColor,
    val spaceId: Long?,
    val uuid: String,
    internal val made: NewContainerKey,
    internal val saveBiometric: Boolean = false,
) {
    val recoveryKey: RecoveryKey get() = made.recoveryKey

    @OptIn(kotlin.concurrent.atomics.ExperimentalAtomicApi::class)
    private val isHandedOver = kotlin.concurrent.atomics.AtomicBoolean(false)

    fun discard() {
        if (handOver()) {
            made.key.wipe()
            made.recoveryKey.wipe()
        }
    }

    @OptIn(kotlin.concurrent.atomics.ExperimentalAtomicApi::class)
    internal fun handOver(): Boolean = isHandedOver.compareAndSet(false, true)
}

sealed interface KeychainPreparation {
    class Prepared(val creation: PreparedKeychainCreation) : KeychainPreparation
    class Refused(val answer: VaultAnswer) : KeychainPreparation
}

sealed interface SystemKeychainPreparation {
    class Prepared(val creation: PreparedKeychainCreation) : SystemKeychainPreparation
    data class NotVerified(val answer: SystemAnswer) : SystemKeychainPreparation
    data class Refused(val answer: VaultAnswer) : SystemKeychainPreparation
}

sealed interface KeychainCreation {
    class Created(val containerId: Long, val recoveryKey: RecoveryKey) : KeychainCreation
    class Refused(val answer: VaultAnswer) : KeychainCreation
}

// A container locking: its uuid and the rows it holds, for what has to forget them
class LockedContainer(val uuid: String, val containerId: Long?, val folderIds: Set<Long>, val noteIds: Set<Long>)

// The open keys of the encrypted containers, in memory only, and everything that seals or opens
// their rows and files (docs/design/encrypted-containers.md, §3 to §5). One per app. Every container
// starts locked: a key lives from its unlock to its lock, the app's end at the latest.
//
// Order of the locks, never the other way round: the session's (its order) first, then the
// database, then this vault's mutex. The mutex only ever guards the keys and the opened heads in
// memory and the cipher's work on them: no query and no call to the session runs under it, so that
// a transaction that needs it never waits on someone who waits on the database.
//
// The cipher is given, so that the tests run one with a small count; null where the system has
// none, which refuses every encryption and unlock
class ContainerVault(
    internal val cipher: ContainerCipher?,
    internal val database: NoteeDatabase,
    private val scope: CoroutineScope,
    internal val files: SealedFiles? = null,
    private val settings: DeviceSettings = InMemoryDeviceSettings(),
    private val clipboard: SystemClipboard? = null,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val systemUnlock: SystemUnlock = UnavailableSystemUnlock,
    private val biometricStore: NoteeKeyStore? = null,
    internal val versionHistory: NoteVersionHistoryStore? = null,
) : SealedNotes {

    internal val dao = database.sealedDao()
    private val noteDao = database.noteDao()

    // The session the lock saves and leaves the open note through, set by the repository
    var session: NoteEditorSession? = null

    private val mutex = Mutex()
    private val openingGuard = Mutex()
    private val openingPaths = mutableMapOf<String, Mutex>()
    private val keys = mutableMapOf<String, ContainerKey>()
    // Locking now: nothing of them opens any more, but what the lock saves is still sealed
    private val closing = mutableSetOf<String>()
    private val heads = mutableMapOf<String, CachedHead>()

    private val stateFlow = MutableStateFlow(VaultState(biometricContainers = storedBiometricContainers()))
    val state: StateFlow<VaultState> = stateFlow.asStateFlow()

    // The uuids of the rows of open containers whose head does not open: the explorer shows them
    // as damaged, the others open (lot K3 draws them)
    private val damagedFlow = MutableStateFlow<Set<String>>(emptySet())
    val damaged: StateFlow<Set<String>> = damagedFlow.asStateFlow()

    // Sealed attachment stored names/uuids (per container uuid) that failed authentication
    // (for example, old files left encrypted under a pre-merge key)
    private val damagedFilesFlow = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    val damagedFiles: StateFlow<Map<String, Set<String>>> = damagedFilesFlow.asStateFlow()

    fun reportDamagedFile(containerUuid: String, storedName: String) {
        damagedFilesFlow.update { current ->
            val existing = current[containerUuid].orEmpty()
            if (storedName in existing) current else current + (containerUuid to (existing + storedName))
        }
    }

    fun clearDamagedFile(containerUuid: String, storedNameOrUuid: String) {
        val targetUuid = uuidPartOf(storedNameOrUuid) ?: storedNameOrUuid
        damagedFilesFlow.update { current ->
            val existing = current[containerUuid] ?: return@update current
            val filtered = existing.filterNot { it == storedNameOrUuid || (uuidPartOf(it) ?: it) == targetUuid }.toSet()
            if (filtered.isEmpty()) current - containerUuid else current + (containerUuid to filtered)
        }
    }

    suspend fun canOpenSealedFile(containerUuid: String, fileUuid: String, path: okio.Path): Boolean {
        val cipher = cipher ?: return false
        val files = files ?: return false
        val key = mutex.withLock { keys[containerUuid]?.takeIf { containerUuid !in closing } } ?: return false
        return canOpenSealedWithKey(cipher, files, path, key, fileUuid)
    }

    private suspend fun canOpenSealedWithKey(
        cipher: ContainerCipher,
        files: SealedFiles,
        path: okio.Path,
        key: ContainerKey,
        fileUuid: String,
    ): Boolean = withContext(Dispatchers.Default) {
        val src = runCatching { files.openRandomAccess(path) }.getOrNull() ?: return@withContext false
        val res = runCatching { cipher.openFileReader(key, fileUuid, src) }.getOrNull()
        if (res is FileReaderOpening.Opened) {
            runCatching { res.reader.close() }
            true
        } else {
            if (res == null) runCatching { src.close() }
            false
        }
    }

    // A lock that could not be made, whoever asked for it (Verrouiller, the time away, the app
    // lock): its container stays open, and the screens say so (lot K3)
    private val lockRefusedFlow = MutableSharedFlow<ContainerEntity>(extraBufferCapacity = 8)
    val lockRefused: SharedFlow<ContainerEntity> = lockRefusedFlow.asSharedFlow()

    // One lock or unlock at a time
    internal val turns = Mutex()
    private val failures = mutableMapOf<String, Int>()
    private val retryAt = mutableMapOf<String, Long>()
    private val leftAtLock = mutableMapOf<String, LeftNote>()
    // When each container was opened: a clipboard filled before cannot hold anything of it
    private val openedAt = mutableMapOf<String, Long>()
    internal val filesJobs = mutableMapOf<String, Job>()
    // One files' job at a time: a job cancelled in the middle of a file still finishes that file
    // (a write is not cut), and the job that follows it (« Reprendre », a lock that could not be
    // made) would otherwise seal the same file beside it, both into the same part
    private val filesTurn = Mutex()
    // Containers whose encryption is being removed: no file is sealed into them meanwhile
    private val removing = mutableSetOf<String>()
    // Inside the mutex: the containers a save gave a file to seal since their files' job last read
    // their notes. That job then leaves their mark on the disk for the next one
    private val namedSince = mutableSetOf<String>()

    // Replaced whole at each change: a lock reads them while a screen adds or removes one
    @kotlin.concurrent.Volatile
    private var beforeLock = listOf<suspend (LockedContainer) -> Unit>()
    @kotlin.concurrent.Volatile
    private var afterLock = listOf<suspend (LockedContainer) -> Unit>()

    val isAvailable: Boolean get() = cipher != null

    // Whether any container is open: the window is kept secure, the crash log keeps no message
    val isAnyOpen: Boolean get() = stateFlow.value.open.isNotEmpty()

    fun isOpen(containerUuid: String): Boolean = containerUuid in stateFlow.value.open

    // Called at each lock, before the save (the focus leaving the pane) or after the key went (the
    // dialogs, the caches, the opened files). Gives what removes it, for a screen that goes
    fun onLock(beforeTheKeyGoes: Boolean = false, listener: suspend (LockedContainer) -> Unit): () -> Unit {
        if (beforeTheKeyGoes) beforeLock = beforeLock + listener else afterLock = afterLock + listener
        return {
            beforeLock = beforeLock - listener
            afterLock = afterLock - listener
        }
    }

    // ---- WHAT THE SESSION READS AND WRITES ----

    override suspend fun opening(note: NoteEntity): NoteOpening {
        if (note.waitsForSeal) return NoteOpening.Locked
        if (note.sealedHead == null && note.sealedBody == null) return NoteOpening.Opened(note)
        val container = dao.encryptedContainerOfNote(note.id) ?: return NoteOpening.Unreadable
        val row = dao.note(note.id) ?: return NoteOpening.Unreadable
        val key = mutex.withLock { keys[container.uuid]?.takeIf { container.uuid !in closing } } ?: return NoteOpening.Locked
        return fullCopy(key, row)?.let { NoteOpening.Opened(it) } ?: NoteOpening.Unreadable
    }

    override suspend fun headsOf(notes: List<NoteEntity>): List<NoteEntity> =
        openNotesOf(notes, excludeClosing = false, ::headCopy)

    // The same, the texts opened too: the open note's, the notes its ::note lines read. Those that
    // do not open are left out, as those of a locked container
    suspend fun fullOf(notes: List<NoteEntity>): List<NoteEntity> =
        openNotesOf(notes, excludeClosing = true, ::fullCopy)

    private suspend fun openNotesOf(
        notes: List<NoteEntity>,
        excludeClosing: Boolean,
        open: (ContainerKey, NoteEntity) -> NoteEntity?,
    ): List<NoteEntity> {
        if (notes.none { it.sealedHead != null || it.waitsForSeal }) return notes
        val places = dao.sealedPlaces(notes.filter { it.sealedHead != null }.map { it.id }).associate { it.noteId to it.containerUuid }
        return mutex.withLock {
            notes.mapNotNull { note ->
                when {
                    note.waitsForSeal -> null
                    note.sealedHead == null -> note
                    else -> places[note.id]?.takeIf { !excludeClosing || it !in closing }?.let { keys[it] }?.let { open(it, note) }
                }
            }
        }
    }

    // The folders of open containers with their names; those of locked ones left out
    // Those Drive keeps aside (waitsForSeal) are left out too, until they are sealed
    suspend fun foldersOf(folders: List<FolderEntity>): List<FolderEntity> {
        if (folders.none { it.sealedHead != null || it.waitsForSeal }) return folders
        val uuids = mutableMapOf<Long, String?>()
        for (folder in folders) {
            val containerId = folder.containerId ?: continue
            if (folder.sealedHead != null && containerId !in uuids) uuids[containerId] = dao.container(containerId)?.uuid
        }
        return mutex.withLock {
            folders.mapNotNull { folder ->
                if (folder.waitsForSeal) null
                else if (folder.sealedHead == null) folder
                else folder.containerId?.let { uuids[it] }?.let { keys[it] }?.let { folderCopy(it, folder) }
            }
        }
    }

    // The rows of the tree, those of encrypted containers opened or left out: one pass over the
    // tables the explorer reads, with no query more
    suspend fun treeRows(containers: List<ContainerEntity>, folders: List<FolderEntity>, notes: List<NoteEntity>): Pair<List<FolderEntity>, List<NoteEntity>> {
        val encrypted = containers.filter { it.isEncrypted }.associate { it.id to it.uuid }
        if (encrypted.isEmpty() && notes.none { it.waitsForSeal } && folders.none { it.waitsForSeal }) return folders to notes
        val containerOfFolder = folders.associate { it.id to it.containerId }
        return mutex.withLock {
            val openFolders = folders.mapNotNull { folder ->
                if (folder.waitsForSeal) return@mapNotNull null
                val uuid = encrypted[folder.containerId] ?: return@mapNotNull if (folder.sealedHead == null) folder else null
                keys[uuid]?.let { folderCopy(it, folder) }
            }
            val openNotes = notes.mapNotNull { note ->
                if (note.waitsForSeal) return@mapNotNull null
                val containerId = note.folderId?.let { containerOfFolder[it] } ?: note.containerId
                val uuid = encrypted[containerId] ?: return@mapNotNull if (note.sealedHead == null) note else null
                keys[uuid]?.let { headCopy(it, note) }
            }
            openFolders to openNotes
        }
    }

    /**
     * Decrypts note bodies in memory for all currently unlocked non-Keychain encrypted containers
     * so global search can scan their contents without persisting plaintext.
     */
    suspend fun openNonKeychainBodiesForSearch(): Map<Long, String> {
        val openUuids = mutex.withLock { (keys.keys - closing).toSet() }
        if (openUuids.isEmpty()) return emptyMap()
        val targetContainers = dao.encryptedContainers()
            .filter { it.deletedAt == null && !it.isKeychain && it.uuid in openUuids }
        if (targetContainers.isEmpty()) return emptyMap()
        val rowsByUuid = targetContainers.map { container ->
            val liveNotes = dao.notesOfContainer(container.id)
                .filter { it.deletedAt == null && !it.waitsForSeal }
            container.uuid to liveNotes
        }
        return mutex.withLock {
            val result = mutableMapOf<Long, String>()
            for ((uuid, rows) in rowsByUuid) {
                val key = keys[uuid]?.takeIf { uuid !in closing } ?: continue
                for (row in rows) {
                    if (row.sealedHead == null && row.sealedBody == null) {
                        result[row.id] = row.content
                    } else {
                        fullCopy(key, row)?.let { result[row.id] = it.content }
                    }
                }
            }
            result
        }
    }

    override suspend fun writeText(noteId: Long, text: String, nowMillis: Long): Writing {
        val container = dao.encryptedContainerOfNote(noteId) ?: return Writing.Plain
        if (container.isKeychain) return Writing.Sealed
        val row = dao.note(noteId) ?: return Writing.Sealed
        val key = keyOf(container.uuid) ?: throw ContainerLockedException()
        val head = openNoteHead(key, row) ?: throw IllegalStateException("the head of the note does not open")
        dao.writeSealedText(
            noteId,
            seal(key, PieceKind.NoteHead, row.uuid, head.copy(edited = nowMillis).bytes()),
            seal(key, PieceKind.NoteBody, row.uuid, text.encodeToByteArray()),
        )
        waitsForTheFilesOf(container, text)
        changed()
        return Writing.Sealed
    }

    override suspend fun insert(note: NoteEntity): Insertion {
        val container = containerOf(placeOf(note)) ?: return Insertion.Plain
        val key = keyOf(container.uuid) ?: return Insertion.Locked
        return Insertion.Sealed(noteDao.insertLast(sealedRow(key, note)).also { changed() }).also { waitsForTheFilesOf(container, note.content) }
    }

    // A text written into an encrypted container that names a file the container has no sealed copy
    // of (a line pasted from a plain note, whose file it now shares): the plain copy serves it until
    // its files' job runs again, and is the only copy it has. Said on the disk, so that nothing
    // deletes that plain copy meanwhile (plainCopyMayGo), the launch included
    private suspend fun waitsForTheFilesOf(container: ContainerEntity, text: String) {
        val files = files ?: return
        val waits = attachmentNamesOf(text).any { name ->
            files.sealedFile(container.uuid, name)?.let { !files.exists(it) } == true && files.exists(files.plainFile(name))
        }
        if (waits) mutex.withLock {
            namedSince += container.uuid
            runCatching { files.markFilesLeft(container.uuid) }
        }
    }

    // Sealed notes are about to be written into an encrypted container by Google Drive's pass (a note
    // or an edit made elsewhere, a crossing, the hand-off of an encryption made on another device):
    // their text may name a plain file this device holds and has no sealed copy of, as a line pasted
    // on a device that never had the file, or a container encrypted there before its files came
    // down. Only the key could tell. The container waits for its files as after a save
    // (waitsForTheFilesOf), said on the disk BEFORE the rows are written: until its next unlock,
    // whose files' job seals what its notes name, no plain copy it may need is deleted, by the
    // launch's clean-up either (docs/design/note-files.md, « What the review changed »)
    internal suspend fun sealedNotesCome(containerUuid: String) {
        val files = files ?: return
        mutex.withLock {
            namedSince += containerUuid
            runCatching { files.markFilesLeft(containerUuid) }
        }
    }

    // Rows have crossed the border: what shows a note's files reads them again
    internal fun crossed() = stateFlow.update { it.copy(crossings = it.crossings + 1) }

    // Whether the plain copy of a file may go: no plain note names it, and no encrypted container
    // still waits for it. A container whose files' job has not sealed everything (its mark is on the
    // disk) and that has no sealed copy of this file may name it in a sealed note: only its key
    // could tell, and the plain copy would be the only one that note has
    internal suspend fun plainCopyMayGo(storedName: String): Boolean {
        if (files == null) return false
        if (dao.aPlainNoteNames(storedName)) return false
        val uuid = uuidPartOf(storedName)
        if (uuid != null) {
            if (dao.conflictTexts().any { it.contains(uuid, ignoreCase = true) }) return false
            val openText = session?.editorStateFlow?.value?.textFieldValue?.text
            if (openText != null && openText.contains(uuid, ignoreCase = true)) return false
        }
        return !aContainerWaitsFor(storedName)
    }

    // For the launch's clean-up of the files no note names (docs/design/note-files.md): of these
    // plain files that no text in clear names, those that are not its to delete. One with a sealed
    // copy in an encrypted container here is the border's (deletePlainTwinsOfSealedFiles, by
    // plainCopyMayGo) and, on Drive, the sealed pass's, each under its own rules; one a container
    // still waits for (aContainerWaitsFor) may be the only copy a sealed note has
    internal suspend fun plainFilesTheBorderKeeps(storedNames: Collection<String>): Set<String> {
        val files = files ?: return storedNames.toSet()
        val containers = dao.encryptedContainers()
        if (containers.isEmpty() || storedNames.isEmpty()) return emptySet()
        val sealed = containers.associate { it.uuid to files.sealedFileUuids(it.uuid) }
        val waiting = containers.filter { files.filesAreLeft(it.uuid) }.map { it.uuid }
        val pendingMigration = containers.flatMapTo(mutableSetOf()) { files.pendingMigrationUuidsOf(it.uuid) }
        return storedNames.filterTo(mutableSetOf()) { name ->
            val uuid = uuidPartOf(name) ?: return@filterTo true
            uuid in pendingMigration || sealed.values.any { uuid in it } || waiting.any { uuid !in sealed.getValue(it) }
        }
    }

    // The second half of plainCopyMayGo, for a caller that knows already that no plain note names
    // the file (the launch's clean-up of the files no note names, docs/design/note-files.md)
    internal suspend fun aContainerWaitsFor(storedName: String): Boolean {
        val files = files ?: return true
        val uuid = uuidPartOf(storedName)
        return dao.encryptedContainers().any { container ->
            (uuid != null && uuid in files.pendingMigrationUuidsOf(container.uuid)) ||
                (files.filesAreLeft(container.uuid) && files.sealedFile(container.uuid, storedName)?.let(files::exists) != true)
        }
    }

    override suspend fun isLocked(place: NotePlace): Boolean {
        val container = containerOf(place) ?: return false
        return keyOf(container.uuid) == null
    }

    override suspend fun isKeychain(place: NotePlace): Boolean = containerOf(place)?.isKeychain == true

    // The open key of a container, during its lock too: what the lock saves is still sealed
    internal suspend fun keyOf(containerUuid: String): ContainerKey? = mutex.withLock { keys[containerUuid] }

    // Copies the open container key bytes for transient hand-off to Web's RAM-only stream-worker.js
    // (which derives a non-extractable file CryptoKey and immediately zeroes the transferred buffer).
    // Caller must wipe the returned ByteArray in a finally block.
    internal suspend fun copyContainerKeyBytes(containerUuid: String): ByteArray? =
        keyOf(containerUuid)?.withBytes { it.copyOf() }

    // The encrypted container of a place, null for a plain one
    suspend fun containerOf(place: NotePlace): ContainerEntity? = when (place) {
        is NotePlace.Folder -> dao.encryptedContainerOfFolder(place.folderId)
        is NotePlace.Container -> dao.container(place.containerId)?.takeIf { it.isEncrypted }
    }

    suspend fun containerOfNote(noteId: Long): ContainerEntity? = dao.encryptedContainerOfNote(noteId)

    // A note of a locked container by its uuid, for a link's chip that asks for its password: its
    // id and its container, nothing of what it says. null when it is not one
    suspend fun lockedNoteOf(uuid: String): Pair<Long, ContainerEntity>? {
        val note = noteDao.getNotesByUuidsFlow(listOf(uuid)).first().firstOrNull() ?: return null
        val container = dao.encryptedContainerOfNote(note.id)?.takeIf { !isOpen(it.uuid) } ?: return null
        return note.id to container
    }

    suspend fun containerOfFolder(folderId: Long): ContainerEntity? = dao.encryptedContainerOfFolder(folderId)

    // Deleted ones too
    suspend fun encryptedContainers(): List<ContainerEntity> = dao.encryptedContainers()

    fun encryptedContainersFlow() = dao.encryptedContainersFlow()

    // A note's row sealed under the key, its clear columns emptied: the title, the text and the
    // dates go into its head and body
    internal fun sealedRow(key: ContainerKey, note: NoteEntity): NoteEntity {
        val head = NoteHead(
            note.title,
            note.creationInstant.toEpochMilliseconds(),
            note.updatedInstant.toEpochMilliseconds(),
            note.mediaStorage,
            note.icon,
            note.iconColor,
        )
        return note.copy(
            title = "", content = "", creationInstant = EPOCH, updatedInstant = EPOCH,
            icon = null, iconColor = null,
            sealedHead = seal(key, PieceKind.NoteHead, note.uuid, head.bytes()),
            sealedBody = seal(key, PieceKind.NoteBody, note.uuid, note.content.encodeToByteArray()),
        )
    }

    internal fun sealedFolderRow(key: ContainerKey, folder: FolderEntity): FolderEntity {
        val head = FolderHead(folder.name, folder.creationInstant.toEpochMilliseconds(), folder.updatedInstant.toEpochMilliseconds())
        return folder.copy(name = "", creationInstant = EPOCH, updatedInstant = EPOCH, sealedHead = seal(key, PieceKind.FolderHead, folder.uuid, head.bytes()))
    }

    // ---- RENAME, NEW FOLDER, COPY ----

    // A rename of a sealed note, its head sealed again. false for a plain note, which the caller
    // renames itself. Called in the session's order, so that no save writes an older head over it.
    // Refused, nothing written, for a note of a locked container (a dialog confirmed as the lock
    // came) and for one whose head does not open: a new head would replace a damaged one, or one of
    // a newer Noteelus, with dates made up
    suspend fun renameNote(noteId: Long, title: String): Boolean {
        val container = dao.encryptedContainerOfNote(noteId) ?: return false
        val row = dao.note(noteId) ?: return true
        val key = keyOf(container.uuid) ?: return true
        val head = openNoteHead(key, row) ?: return true
        dao.writeSealedHead(noteId, seal(key, PieceKind.NoteHead, row.uuid, head.copy(title = title, edited = now()).bytes()))
        changed()
        return true
    }

    suspend fun setNoteMediaStorage(noteId: Long, mode: NoteMediaStorage): Boolean {
        val container = dao.encryptedContainerOfNote(noteId) ?: return false
        val row = dao.note(noteId) ?: return true
        val key = keyOf(container.uuid) ?: return true
        val head = openNoteHead(key, row) ?: return true
        dao.writeSealedHead(noteId, seal(key, PieceKind.NoteHead, row.uuid, head.copy(mediaStorage = mode.wireValue).bytes()))
        changed()
        return true
    }

    suspend fun setNoteIcon(noteId: Long, icon: String?, iconColor: String?): Boolean {
        val container = dao.encryptedContainerOfNote(noteId) ?: return false
        val row = dao.note(noteId) ?: return true
        val key = keyOf(container.uuid) ?: return true
        val head = openNoteHead(key, row) ?: return true
        dao.writeSealedHead(noteId, seal(key, PieceKind.NoteHead, row.uuid, head.copy(icon = icon, iconColor = iconColor).bytes()))
        changed()
        return true
    }

    suspend fun renameFolder(folderId: Long, name: String): Boolean {
        val container = dao.encryptedContainerOfFolder(folderId) ?: return false
        val row = dao.folder(folderId) ?: return true
        val key = keyOf(container.uuid) ?: return true
        val head = openFolderHead(key, row) ?: return true
        dao.writeSealedFolderHead(folderId, seal(key, PieceKind.FolderHead, row.uuid, head.copy(name = name, edited = now()).bytes()))
        changed()
        return true
    }

    // A new folder, sealed from its first write in an encrypted container. null for a plain place,
    // -1 with nothing written for a locked container: its row shows in the explorer, and « Nouveau
    // dossier » can be asked on it
    suspend fun insertFolder(folder: FolderEntity): Long? {
        val containerId = folder.containerId ?: return null
        val container = dao.container(containerId)?.takeIf { it.isEncrypted } ?: return null
        val key = keyOf(container.uuid) ?: return -1L
        return database.folderDao().insertLast(sealedFolderRow(key, folder)).also { changed() }
    }

    // A copy of a sealed note into its own container: opened, given its new uuid, title and dates,
    // and sealed again under them. null when the note does not open
    suspend fun copyOfNote(noteId: Long, into: NotePlace, title: (String) -> String, nowInstant: Instant, position: Int): NoteEntity? {
        val container = dao.encryptedContainerOfNote(noteId) ?: return null
        val row = dao.note(noteId) ?: return null
        val key = keyOf(container.uuid) ?: throw ContainerLockedException()
        val opened = fullCopy(key, row) ?: return null
        return run {
            sealedRow(
                key,
                NoteEntity(
                    folderId = (into as? NotePlace.Folder)?.folderId,
                    containerId = (into as? NotePlace.Container)?.containerId,
                    title = title(opened.title),
                    content = opened.content,
                    creationInstant = nowInstant,
                    updatedInstant = nowInstant,
                    position = position,
                    mediaStorage = opened.mediaStorage,
                    icon = opened.icon,
                    iconColor = opened.iconColor,
                ),
            )
        }
    }

    // A copy of a sealed folder's head, its new name and dates, for a copy of the folder
    suspend fun copyOfFolder(folderId: Long, name: (String) -> String, nowInstant: Instant, position: Int): FolderEntity? {
        val container = dao.encryptedContainerOfFolder(folderId) ?: return null
        val row = dao.folder(folderId) ?: return null
        val key = keyOf(container.uuid) ?: throw ContainerLockedException()
        val opened = openFolderHead(key, row) ?: return null
        return run {
            sealedFolderRow(
                key,
                FolderEntity(name = name(opened.name), updatedInstant = nowInstant, creationInstant = nowInstant, position = position, containerId = row.containerId),
            )
        }
    }

    // Coller of a copy inside one open encrypted container: sealed again under its new uuid
    suspend fun copyNote(noteId: Long, target: NotePlace, copySuffix: String, nowInstant: Instant): PasteOutcome {
        val order = database.explorerOrderDao()
        return database.withWriteTransaction {
            if (order.liveNote(noteId) == null) return@withWriteTransaction PasteOutcome.SourceGone
            if (!order.isLive(target)) return@withWriteTransaction PasteOutcome.TargetGone
            val copy = copyOfNote(noteId, target, { copyTitleOf(it, copySuffix) }, nowInstant, order.nextNotePosition(target))
                ?: return@withWriteTransaction PasteOutcome.SourceGone
            order.insertNote(copy)
            PasteOutcome.Pasted
        }.also { if (it == PasteOutcome.Pasted) changed() }
    }

    // Dupliquer of a sealed note: its copy beside it, last in its place
    suspend fun duplicateNote(noteId: Long, copySuffix: String, nowInstant: Instant): Long? {
        val order = database.explorerOrderDao()
        return database.withWriteTransaction {
            val source = order.liveNote(noteId) ?: return@withWriteTransaction null
            val place = placeOf(source)
            if (!order.isLive(place)) return@withWriteTransaction null
            val copy = copyOfNote(noteId, place, { copyTitleOf(it, copySuffix) }, nowInstant, order.nextNotePosition(place)) ?: return@withWriteTransaction null
            order.insertNote(copy)
        }?.also { changed() }
    }

    // A copy of a folder inside its own encrypted container, with a copy of each of its notes not
    // in the Corbeille, in their manual order, each sealed under its new uuid
    suspend fun copyFolder(folderId: Long, containerId: Long, copySuffix: String, nowInstant: Instant): PasteOutcome {
        val order = database.explorerOrderDao()
        return database.withWriteTransaction {
            if (order.liveFolder(folderId) == null) return@withWriteTransaction PasteOutcome.SourceGone
            if (order.liveContainer(containerId) == null) return@withWriteTransaction PasteOutcome.TargetGone
            val folder = copyOfFolder(folderId, { "$it $copySuffix" }, nowInstant, order.nextFolderPosition(containerId))
                ?: return@withWriteTransaction PasteOutcome.SourceGone
            val copyId = order.insertFolder(folder.copy(containerId = containerId))
            val target = NotePlace.Folder(copyId)
            order.notesOf(folderId).sortedWith(compareBy<NoteEntity> { it.position }.thenBy { it.id }).forEachIndexed { position, note ->
                copyOfNote(note.id, target, { it }, nowInstant, position)?.let { order.insertNote(it) }
            }
            PasteOutcome.Pasted
        }.also { if (it == PasteOutcome.Pasted) changed() }
    }

    // ---- UNLOCK ----

    suspend fun unlock(containerId: Long, password: CharArray): VaultAnswer {
        var unlocked: ContainerEntity? = null
        var sealedWaiting = false
        val answer = turns.withLock {
            val cipher = cipher ?: return@withLock VaultAnswer.Unavailable
            val container = dao.container(containerId)?.takeIf { it.isEncrypted } ?: return@withLock VaultAnswer.NotThere
            if (isOpen(container.uuid)) return@withLock VaultAnswer.Done
            waiting(container.uuid)?.let { return@withLock it }
            val (keyFile, opening) = withContext(Dispatchers.Default) {
                firstThatOpens(container.uuid) { cipher.openKeyFileSuspend(it, container.uuid, password) }
            } ?: return@withLock VaultAnswer.KeyFileDamaged
            answerOf(container.uuid, opening) { key ->
                adoptIfDrives(container.uuid, keyFile)
                sealedWaiting = opened(container, key)
                unlocked = container
            }
        }
        unlocked?.let { afterUnlock(it, didChange = sealedWaiting) }
        return answer
    }

    // « Utiliser la clé de secours »: the key opens it, and the new password replaces the old one
    suspend fun unlockWithRecoveryKey(containerId: Long, recoveryKey: RecoveryKey, newPassword: CharArray): VaultAnswer {
        var unlocked: ContainerEntity? = null
        val answer = turns.withLock {
            val cipher = cipher ?: return@withLock VaultAnswer.Unavailable
            val container = dao.container(containerId)?.takeIf { it.isEncrypted } ?: return@withLock VaultAnswer.NotThere
            waiting(container.uuid)?.let { return@withLock it }
            val change = withContext(Dispatchers.Default) {
                firstThatChanges(container.uuid) { cipher.resetPasswordSuspend(it, container.uuid, recoveryKey, newPassword, now()) }
            } ?: return@withLock VaultAnswer.KeyFileDamaged
            val wasOpen = isOpen(container.uuid)
            changeAnswerOf(container, change, open = true).also { if (it == VaultAnswer.Done && !wasOpen) unlocked = container }
        }
        unlocked?.let { afterUnlock(it, didChange = false) }
        return answer
    }

    // « Changer le mot de passe… »: only the key file changes; the container stays open or locked
    suspend fun changePassword(containerId: Long, current: CharArray, newPassword: CharArray): VaultAnswer = turns.withLock {
        val cipher = cipher ?: return@withLock VaultAnswer.Unavailable
        val container = dao.container(containerId)?.takeIf { it.isEncrypted } ?: return@withLock VaultAnswer.NotThere
        waiting(container.uuid)?.let { return@withLock it }
        val change = withContext(Dispatchers.Default) {
            firstThatChanges(container.uuid) { cipher.changePasswordSuspend(it, container.uuid, current, newPassword, now()) }
        } ?: return@withLock VaultAnswer.KeyFileDamaged
        changeAnswerOf(container, change, open = false)
    }

    // « Mot de passe oublié ? » in the same dialog: the recovery key in place of the current one
    suspend fun changePasswordWithRecoveryKey(containerId: Long, recoveryKey: RecoveryKey, newPassword: CharArray): VaultAnswer = turns.withLock {
        val cipher = cipher ?: return@withLock VaultAnswer.Unavailable
        val container = dao.container(containerId)?.takeIf { it.isEncrypted } ?: return@withLock VaultAnswer.NotThere
        waiting(container.uuid)?.let { return@withLock it }
        val change = withContext(Dispatchers.Default) {
            firstThatChanges(container.uuid) { cipher.resetPasswordSuspend(it, container.uuid, recoveryKey, newPassword, now()) }
        } ?: return@withLock VaultAnswer.KeyFileDamaged
        changeAnswerOf(container, change, open = false)
    }

    // ---- BIOMETRIC / SYSTEM UNLOCK (per-device key store) ----

    fun systemKind(): SystemUnlockKind? =
        if (cipher != null && biometricStore?.canKeepKeys == true) systemUnlock.kind() else null

    fun hasSystemUnlock(containerUuid: String): Boolean =
        systemKind() != null && biometricStore?.keyOf(biometricName(containerUuid)) != null

    // Enables system/biometric unlock on an already-open encrypted container after verifying the user
    suspend fun enableSystemUnlock(containerId: Long, reason: String): SystemAnswer {
        if (systemKind() == null) return SystemAnswer.Unavailable
        val container = dao.container(containerId)?.takeIf { it.isEncrypted } ?: return SystemAnswer.Unavailable
        val answer = systemUnlock.verify(reason)
        if (answer != SystemAnswer.Verified) return answer
        val saved = mutex.withLock {
            val openKey = keys[container.uuid]?.takeIf { container.uuid !in closing && container.uuid !in removing } ?: return@withLock false
            saveBiometricKey(container.uuid, openKey)
        }
        return if (saved) SystemAnswer.Verified else SystemAnswer.Unavailable
    }

    // Enrolls an open encrypted container after a successful password unlock/change (without prompting
    // again when the user explicitly opted in right after typing the password)
    fun disableSystemUnlock(containerUuid: String) {
        biometricStore?.delete(biometricName(containerUuid))
        stateFlow.update { state ->
            state.copy(biometricContainers = state.biometricContainers.filterNot { it.equals(containerUuid, ignoreCase = true) }.toSet())
        }
    }

    // Unlocks a locked container using OS biometric/system verification + device-stored container key
    suspend fun unlockWithSystem(containerId: Long, reason: String): SystemVaultAnswer {
        if (systemKind() == null) return SystemVaultAnswer.NotVerified(SystemAnswer.Unavailable)
        val existing = dao.container(containerId)?.takeIf { it.isEncrypted } ?: return SystemVaultAnswer.Refused(VaultAnswer.NotThere)
        if (isOpen(existing.uuid)) return SystemVaultAnswer.Done
        if (!hasSystemUnlock(existing.uuid)) return SystemVaultAnswer.NotVerified(SystemAnswer.Unavailable)
        val verification = systemUnlock.verify(reason)
        if (verification != SystemAnswer.Verified) return SystemVaultAnswer.NotVerified(verification)

        var unlocked: ContainerEntity? = null
        var sealedWaiting = false
        val answer: SystemVaultAnswer = turns.withLock {
            val cipher = cipher ?: return@withLock SystemVaultAnswer.Refused(VaultAnswer.Unavailable)
            val container = dao.container(containerId)?.takeIf { it.isEncrypted } ?: return@withLock SystemVaultAnswer.Refused(VaultAnswer.NotThere)
            if (isOpen(container.uuid)) return@withLock SystemVaultAnswer.Done
            when (val verified = verifyStoredBiometricKey(container.uuid, cipher)) {
                is BiometricKeyResult.Opened -> {
                    succeeded(container.uuid)
                    adoptIfDrives(container.uuid, verified.keyFile)
                    sealedWaiting = opened(container, verified.key)
                    unlocked = container
                    SystemVaultAnswer.Done
                }
                BiometricKeyResult.Stale -> SystemVaultAnswer.StaleKey
                is BiometricKeyResult.Refused -> SystemVaultAnswer.Refused(verified.answer)
            }
        }
        unlocked?.let { afterUnlock(it, didChange = sealedWaiting) }
        return answer
    }

    // Verifies the user via OS authentication + stored key to authorise moving/copying notes out
    suspend fun passToLeaveWithSystem(containerId: Long, reason: String, scope: ExitScope? = null): SystemExitAnswer {
        if (systemKind() == null) return SystemExitAnswer.NotVerified(SystemAnswer.Unavailable)
        val existing = dao.container(containerId)?.takeIf { it.isEncrypted } ?: return SystemExitAnswer.Refused(VaultAnswer.NotThere)
        if (!hasSystemUnlock(existing.uuid)) return SystemExitAnswer.NotVerified(SystemAnswer.Unavailable)
        val verification = systemUnlock.verify(reason)
        if (verification != SystemAnswer.Verified) return SystemExitAnswer.NotVerified(verification)

        return turns.withLock {
            val cipher = cipher ?: return@withLock SystemExitAnswer.Refused(VaultAnswer.Unavailable)
            val container = dao.container(containerId)?.takeIf { it.isEncrypted } ?: return@withLock SystemExitAnswer.Refused(VaultAnswer.NotThere)
            when (val verified = verifyStoredBiometricKey(container.uuid, cipher)) {
                is BiometricKeyResult.Opened -> {
                    succeeded(container.uuid)
                    adoptIfDrives(container.uuid, verified.keyFile)
                    verified.key.wipe()
                    val pass = mutex.withLock { ExitPass(container.uuid, now(), scope).also { passes += it } }
                    SystemExitAnswer.Granted(pass)
                }
                BiometricKeyResult.Stale -> SystemExitAnswer.StaleKey
                is BiometricKeyResult.Refused -> SystemExitAnswer.Refused(verified.answer)
            }
        }
    }

    // Permanently decrypts a container after OS biometric/system verification
    suspend fun removeEncryptionWithSystem(containerId: Long, reason: String, onVerified: () -> Unit = {}): SystemVaultAnswer {
        if (systemKind() == null) return SystemVaultAnswer.NotVerified(SystemAnswer.Unavailable)
        val existing = dao.container(containerId)?.takeIf { it.isEncrypted && !it.isKeychain } ?: return SystemVaultAnswer.Refused(VaultAnswer.NotThere)
        if (!hasSystemUnlock(existing.uuid)) return SystemVaultAnswer.NotVerified(SystemAnswer.Unavailable)
        val verification = systemUnlock.verify(reason)
        if (verification != SystemAnswer.Verified) return SystemVaultAnswer.NotVerified(verification)
        onVerified()

        return withContext(NonCancellable) {
            turns.withLock {
                val cipher = cipher ?: return@withLock SystemVaultAnswer.Refused(VaultAnswer.Unavailable)
                val container = dao.container(containerId)?.takeIf { it.isEncrypted && !it.isKeychain } ?: return@withLock SystemVaultAnswer.Refused(VaultAnswer.NotThere)
                when (val verified = verifyStoredBiometricKey(container.uuid, cipher)) {
                    is BiometricKeyResult.Opened -> {
                        succeeded(container.uuid)
                        adoptIfDrives(container.uuid, verified.keyFile)
                        when (val removed = removeWith(container, verified.key, ownsTheKey = true, isPlainOnDrive = false)) {
                            VaultAnswer.Done -> SystemVaultAnswer.Done
                            else -> SystemVaultAnswer.Refused(removed)
                        }
                    }
                    BiometricKeyResult.Stale -> SystemVaultAnswer.StaleKey
                    is BiometricKeyResult.Refused -> SystemVaultAnswer.Refused(verified.answer)
                }
            }
        }
    }

    // Recovers a container with its Recovery Key, sets a new user password, and binds OS biometric/system unlock
    suspend fun unlockWithRecoveryKeyAndPasswordWithSystem(
        containerId: Long,
        recoveryKey: RecoveryKey,
        newPassword: CharArray,
        reason: String,
        toChange: Boolean = false,
        atTheExit: Boolean = false,
        exitScope: ExitScope? = null,
    ): Pair<SystemVaultAnswer, ExitPass?> {
        if (systemKind() == null) return SystemVaultAnswer.NotVerified(SystemAnswer.Unavailable) to null
        val verification = systemUnlock.verify(reason)
        if (verification != SystemAnswer.Verified) return SystemVaultAnswer.NotVerified(verification) to null

        var unlocked: ContainerEntity? = null
        var pass: ExitPass? = null
        val result: SystemVaultAnswer = turns.withLock {
            val cipher = cipher ?: return@withLock SystemVaultAnswer.Refused(VaultAnswer.Unavailable)
            val container = dao.container(containerId)?.takeIf { it.isEncrypted } ?: return@withLock SystemVaultAnswer.Refused(VaultAnswer.NotThere)
            waiting(container.uuid)?.let { return@withLock SystemVaultAnswer.Refused(it) }
            val change = withContext(Dispatchers.Default) {
                firstThatChanges(container.uuid) { cipher.resetPasswordSuspend(it, container.uuid, recoveryKey, newPassword, now()) }
            } ?: return@withLock SystemVaultAnswer.Refused(VaultAnswer.KeyFileDamaged)
            when (change) {
                is KeyFileChange.Changed -> {
                    val saved = saveBiometricKey(container.uuid, change.key)
                    if (!saved) {
                        change.key.wipe()
                        return@withLock SystemVaultAnswer.Refused(VaultAnswer.Unavailable)
                    }
                    dao.upsertKey(ContainerKeyEntity(container.uuid, change.keyFile))
                    succeeded(container.uuid)
                    when {
                        toChange -> change.key.wipe()
                        atTheExit -> {
                            val wasOpen = isOpen(container.uuid)
                            if (!wasOpen) {
                                opened(container, change.key)
                                unlocked = container
                            } else {
                                change.key.wipe()
                            }
                            pass = mutex.withLock { ExitPass(container.uuid, now(), exitScope).also { passes += it } }
                        }
                        else -> {
                            val wasOpen = isOpen(container.uuid)
                            if (!wasOpen) {
                                opened(container, change.key)
                                unlocked = container
                            } else {
                                change.key.wipe()
                            }
                        }
                    }
                    changed()
                    SystemVaultAnswer.Done
                }
                KeyFileChange.Wrong -> SystemVaultAnswer.Refused(failed(container.uuid))
                KeyFileChange.Damaged -> SystemVaultAnswer.Refused(VaultAnswer.KeyFileDamaged)
                KeyFileChange.NewerFormat -> SystemVaultAnswer.Refused(VaultAnswer.NewerFormat)
            }
        }
        unlocked?.let { afterUnlock(it, didChange = false) }
        return result to pass
    }

    private sealed interface BiometricKeyResult {
        class Opened(val keyFile: String, val key: ContainerKey) : BiometricKeyResult
        data object Stale : BiometricKeyResult
        data class Refused(val answer: VaultAnswer) : BiometricKeyResult
    }

    private suspend fun verifyStoredBiometricKey(containerUuid: String, cipher: ContainerCipher): BiometricKeyResult {
        val stored = loadBiometricKey(containerUuid, cipher)
        if (stored == null) {
            disableSystemUnlock(containerUuid)
            return BiometricKeyResult.Stale
        }
        val match = try {
            withContext(Dispatchers.Default) {
                firstThatOpens(containerUuid) { cipher.verifyKey(it, stored) }
            }
        } finally {
            stored.wipe()
        } ?: return BiometricKeyResult.Refused(VaultAnswer.KeyFileDamaged)
        return when (val opening = match.second) {
            is KeyFileOpening.Opened -> BiometricKeyResult.Opened(match.first, opening.key)
            KeyFileOpening.Wrong -> {
                disableSystemUnlock(containerUuid)
                BiometricKeyResult.Stale
            }
            KeyFileOpening.Damaged -> BiometricKeyResult.Refused(VaultAnswer.KeyFileDamaged)
            KeyFileOpening.NewerFormat -> BiometricKeyResult.Refused(VaultAnswer.NewerFormat)
        }
    }

    private fun biometricName(containerUuid: String) = "$BIOMETRIC_KEY_PREFIX${containerUuid.lowercase()}"

    private fun storedBiometricContainers(): Set<String> = biometricStore?.keys().orEmpty()
        .filter { it.name.startsWith(BIOMETRIC_KEY_PREFIX) }
        .map { it.host }
        .toSet()

    private fun saveBiometricKey(containerUuid: String, key: ContainerKey): Boolean {
        val store = biometricStore ?: return false
        val encoded = key.withBytes { Base64.encode(it) }
        val secret = "key=$encoded"
        val saved = store.save(biometricName(containerUuid), NoteeKey(host = containerUuid, secret = secret))
        if (saved) {
            stateFlow.update { state ->
                val filtered = state.biometricContainers.filterNot { it.equals(containerUuid, ignoreCase = true) }
                state.copy(biometricContainers = (filtered + containerUuid).toSet())
            }
        }
        return saved
    }

    private fun loadBiometricKey(containerUuid: String, cipher: ContainerCipher): ContainerKey? {
        val record = biometricStore?.keyOf(biometricName(containerUuid))?.secret?.let(::readBiometricRecord) ?: return null
        val encoded = record["key"] ?: return null
        val bytes = runCatching { Base64.decode(encoded) }.getOrNull() ?: return null
        return runCatching { cipher.keyFromBytes(containerUuid, bytes) }.getOrElse {
            bytes.fill(0)
            null
        }
    }

    private fun readBiometricRecord(text: String): Map<String, String> =
        text.lines().mapNotNull { line ->
            val at = line.indexOf('=')
            if (at <= 0) null else line.substring(0, at) to line.substring(at + 1)
        }.toMap()

    // ---- THE PASSWORD AT THE EXIT (the owner's decision of 14 November, ExitPass.kt) ----

    // The passes given and not spent yet, by identity, inside the mutex
    private val passes = mutableSetOf<ExitPass>()

    // « Sortir de « Coffre » ? » answered: the password must open the key file (this device's, or the
    // one Drive brought, as the unlock tries them), with the unlock's own count of wrong tries and its
    // wait, so that nothing can be tried faster here. It opens nothing: the key it opened is wiped, the
    // pass is the proof, never a key (a locked container is opened by its unlock, as before)
    suspend fun passToLeave(containerId: Long, password: CharArray, scope: ExitScope? = null): ExitAnswer {
        var pass: ExitPass? = null
        val answer = turns.withLock {
            val cipher = cipher ?: return@withLock VaultAnswer.Unavailable
            val container = dao.container(containerId)?.takeIf { it.isEncrypted } ?: return@withLock VaultAnswer.NotThere
            waiting(container.uuid)?.let { return@withLock it }
            val (keyFile, opening) = withContext(Dispatchers.Default) {
                firstThatOpens(container.uuid) { cipher.openKeyFileSuspend(it, container.uuid, password) }
            } ?: return@withLock VaultAnswer.KeyFileDamaged
            answerOf(container.uuid, opening) { key ->
                adoptIfDrives(container.uuid, keyFile)
                key.wipe()
                pass = mutex.withLock { ExitPass(container.uuid, now(), scope).also { passes += it } }
            }
        }
        return ExitAnswer(answer, pass)
    }

    // « Utiliser la clé de secours » at the exit, as at the unlock: the key, then a new password that
    // replaces the old one (the owner leaves with a password he knows); then the pass
    suspend fun passWithRecoveryKey(containerId: Long, recoveryKey: RecoveryKey, newPassword: CharArray, scope: ExitScope? = null): ExitAnswer {
        val answer = unlockWithRecoveryKey(containerId, recoveryKey, newPassword)
        val uuid = dao.container(containerId)?.uuid
        val pass = if (answer == VaultAnswer.Done && uuid != null) mutex.withLock { ExitPass(uuid, now(), scope).also { passes += it } } else null
        return ExitAnswer(answer, pass)
    }

    // What spends them, the border or Drive's pass: every pass given is spent, needed or not. The
    // containers they were given for, those still good
    internal suspend fun spend(given: Collection<ExitPass>): Set<String> = spendEach(given).keys

    // The same, each good pass by its container: the border reads what each was asked for
    internal suspend fun spendEach(given: Collection<ExitPass>): Map<String, ExitPass> = mutex.withLock {
        given.filter { passes.remove(it) && now() - it.issuedAtMillis in 0..EXIT_PASS_MILLIS }.associateBy { it.containerUuid }
    }

    // ---- TWO ENCRYPTIONS OF ONE CONTAINER, MERGED (the owner's answer of 14 November: « fusionner ») ----

    // For the tests: called between two steps of a merge, so that a test can stop it there as a kill
    // would. Never set by the app
    internal var mergeStep: suspend (String) -> Unit = {}

    // This device encrypted a container another device had encrypted first, and Drive keeps the
    // first's key file (SealedDrivePass.secondEncryption). The merge seals this device's notes,
    // folders, sealed conflicts and files of it again under the first's key, through memory, all or
    // nothing, adopts the first's key file and drops its own: its own password and recovery key then
    // open nothing. The next sync sends its notes as edits, or as sealed conflicts where both devices
    // changed the same note. thisPassword: this device's password, needed while the container is
    // locked here (and tried on the first's key file when other is null: one entry for both);
    // otherPassword or otherRecovery: the first device's. Done: the container is open here, under
    // the first's key. In the vault's turn and the session's order, as a crossing of the border
    suspend fun mergeInto(
        containerId: Long,
        first: FirstKeyFile,
        thisPassword: CharArray?,
        otherPassword: CharArray?,
        otherRecovery: RecoveryKey?,
    ): MergeAnswer = withContext(NonCancellable) {
        var opened: ContainerEntity? = null
        val answer = turns.withLock {
            val cipher = cipher ?: return@withLock MergeAnswer.Refused(VaultAnswer.Unavailable)
            val container = dao.container(containerId)?.takeIf { it.isEncrypted } ?: return@withLock MergeAnswer.Refused(VaultAnswer.NotThere)
            waiting(container.uuid)?.let { return@withLock MergeAnswer.Waiting((it as VaultAnswer.Waiting).retryAtMillis) }
            val ownKeyFile = dao.key(container.uuid)?.keyFile ?: return@withLock MergeAnswer.Refused(VaultAnswer.KeyFileDamaged)
            // Two key files of one key: nothing to merge
            if (cipher.wrapTheSameKey(ownKeyFile, first.text) != false) return@withLock MergeAnswer.Refused(VaultAnswer.NotThere)
            val held = mutex.withLock { keys[container.uuid]?.takeIf { container.uuid !in closing } }
            // This device's key: the open one, or its password's
            val here: ContainerKey = held ?: run {
                val password = thisPassword ?: return@withLock MergeAnswer.WrongHere(0)
                val opening = withContext(Dispatchers.Default) { cipher.openKeyFileSuspend(ownKeyFile, container.uuid, password) }
                when (opening) {
                    is KeyFileOpening.Opened -> opening.key
                    KeyFileOpening.Wrong -> return@withLock (failed(container.uuid) as VaultAnswer.Wrong).let { MergeAnswer.WrongHere(it.retryAtMillis) }
                    KeyFileOpening.Damaged -> return@withLock MergeAnswer.Refused(VaultAnswer.KeyFileDamaged)
                    KeyFileOpening.NewerFormat -> return@withLock MergeAnswer.Refused(VaultAnswer.NewerFormat)
                }
            }
            fun drop() { if (held == null) here.wipe() }
            // The first device's key: its password, this device's when it opens both, or its recovery key
            val theirs = withContext(Dispatchers.Default) {
                when {
                    otherRecovery != null -> cipher.openKeyFile(first.text, container.uuid, otherRecovery)
                    else -> cipher.openKeyFileSuspend(first.text, container.uuid, otherPassword ?: thisPassword ?: CharArray(0))
                }
            }
            val firstKey = when (theirs) {
                is KeyFileOpening.Opened -> theirs.key
                KeyFileOpening.Wrong -> {
                    drop()
                    return@withLock MergeAnswer.WrongOther((failed(container.uuid) as VaultAnswer.Wrong).retryAtMillis)
                }
                KeyFileOpening.Damaged -> {
                    drop()
                    return@withLock MergeAnswer.Refused(VaultAnswer.KeyFileDamaged)
                }
                KeyFileOpening.NewerFormat -> {
                    drop()
                    return@withLock MergeAnswer.Refused(VaultAnswer.NewerFormat)
                }
            }
            succeeded(container.uuid)
            // Open here, the key in memory is the first's before the session's order lets a save go:
            // a save sealed under this device's key after the commit would never open again
            val written = try {
                val write: suspend () -> VaultAnswer = {
                    mergeRows(container, here, firstKey, first, ownKeyFile, swapsTheOpenKey = held != null)
                }
                val session = session
                if (session == null) write() else session.afterSavingTheOpenNote { write() }
            } catch (e: Exception) {
                // Committed and in memory already, it is the container's key now: kept
                if (mutex.withLock { keys[container.uuid] !== firstKey }) firstKey.wipe()
                drop()
                throw e
            }
            if (written != VaultAnswer.Done) {
                firstKey.wipe()
                drop()
                return@withLock MergeAnswer.Refused(written)
            }
            // The first's key is this container's now, in memory too; this device's goes. Open here
            // already, it stays open; locked, it opens, as after an unlock
            if (held == null) {
                drop()
                opened(container, firstKey)
                opened = container
            } else {
                runCatching { sealWaiting(container, firstKey) }
                changed()
            }
            MergeAnswer.Done
        }
        opened?.let { afterUnlock(it, didChange = true) }
        if (answer == MergeAnswer.Done) runCatching { cleanTheDatabase(vacuum = true) }
        answer
    }

    // Inside the turn and the session's order: the files sealed again beside the old ones, then every
    // row and the key file in one transaction, then the files put in place. A kill between two steps
    // ends whole at the next launch (finishMerges): before the commit the copies go, after it they
    // take the old ones' place
    // swapsTheOpenKey: open here, the key in memory becomes the first's as soon as the commit is made,
    // before the files' job starts again and before the session's order lets a save go
    private suspend fun mergeRows(
        container: ContainerEntity,
        here: ContainerKey,
        firstKey: ContainerKey,
        first: FirstKeyFile,
        ownKeyFile: String,
        swapsTheOpenKey: Boolean,
    ): VaultAnswer {
        val cipher = checkNotNull(cipher)
        val uuid = container.uuid
        // The files' job of it waits: it seals plain copies under the key it holds
        val wasRunning = filesJobs[uuid]?.isActive == true
        filesJobs.remove(uuid)?.cancelAndJoin()
        try {
            val files = files
            val fileUuids = files?.sealedFileUuids(uuid).orEmpty()
            // 1. Archive this device's old key file & write the merge mark before anything else
            files?.saveArchivedKeyFile(uuid, ownKeyFile, sha256Hex(ownKeyFile))
            files?.writeMergeMark(uuid, first.text)
            mergeStep("marked")
            // 2. Each file sealed again under the first's key, opened chunk by chunk and sealed as it
            // comes, never into a file in clear and never whole in memory (a 500 MB video on a phone:
            // a few chunks at a time, the review of the password at the exit and the merge)
            for (fileUuid in fileUuids) {
                val source = files!!.sealedFileOf(uuid, fileUuid)
                val opening = try {
                    resealStreaming(cipher, files, source, files.mergedFileOf(uuid, fileUuid), here, firstKey, fileUuid)
                } catch (e: okio.IOException) {
                    files.forgetMerge(uuid)
                    throw e
                }
                if (opening !is FileOpening.Opened) {
                    // Already sealed under firstKey (e.g. a remote file synced later or recovered earlier): leave intact
                    if (canOpenSealedWithKey(cipher, files, source, firstKey, fileUuid)) continue
                    files.forgetMerge(uuid)
                    return VaultAnswer.RowsDamaged
                }
                mergeStep("file")
            }
            for (posterUuid in files?.sealedPosterUuids(uuid).orEmpty()) {
                val posterPath = files!!.sealedPosterOf(uuid, posterUuid)
                val opened = runCatching {
                    val bytes = files.readBytes(posterPath)
                    (cipher.open(here, PieceKind.FilePoster, posterUuid, bytes) as? PieceOpening.Opened)?.bytes
                }.getOrNull() ?: continue
                val resealed = cipher.seal(firstKey, PieceKind.FilePoster, posterUuid, opened)
                opened.fill(0)
                files.writeWhole(files.mergedPosterOf(uuid, posterUuid)) { sink ->
                    sink.write(resealed, 0, resealed.size)
                }
            }
            // 3. Every row, its sealed conflicts and the key file, in one transaction
            val accountKey = dao.accountKeyOfContainer(container.id).orEmpty()
            val damaged = database.withWriteTransaction<Boolean> {
                this.requireSecureDelete()
                for (folder in dao.foldersOfContainer(container.id)) {
                    if (folder.sealedHead == null) continue
                    val head = openFolderHead(here, folder) ?: return@withWriteTransaction true
                    dao.putSealedFolderTwin(folder.id, seal(firstKey, PieceKind.FolderHead, folder.uuid, FolderHead(head.name, head.created, head.edited).bytes()), folder.deletedAt?.toEpochMilliseconds())
                }
                for (note in dao.notesOfContainer(container.id)) {
                    if (note.sealedHead == null) continue
                    val opened = fullCopy(here, note) ?: return@withWriteTransaction true
                    val sealed = sealedRow(firstKey, opened)
                    dao.putSealedTwin(note.id, checkNotNull(sealed.sealedHead), checkNotNull(sealed.sealedBody), note.deletedAt?.toEpochMilliseconds())
                }
                for (conflict in dao.sealedConflicts(accountKey).filter { it.containerUuid == uuid }) {
                    val head = open(here, PieceKind.NoteHead, conflict.noteUuid, conflict.theirHead) ?: return@withWriteTransaction true
                    val body = open(here, PieceKind.NoteBody, conflict.noteUuid, conflict.theirBody) ?: return@withWriteTransaction true
                    dao.upsertSealedConflict(
                        conflict.copy(
                            theirHead = seal(firstKey, PieceKind.NoteHead, conflict.noteUuid, head),
                            theirBody = seal(firstKey, PieceKind.NoteBody, conflict.noteUuid, body),
                        )
                    )
                }
                dao.upsertKey(ContainerKeyEntity(uuid, first.text))
                dao.upsertSealedSync(SealedSyncEntity(uuid, SEALED_KEY, uuid, fileId = first.fileId, revision = first.revision, bytesSha256 = sha256Hex(first.text), accountKey = accountKey))
                false
            }
            if (damaged) {
                files?.forgetMerge(uuid)
                return VaultAnswer.RowsDamaged
            }
            // The commit is made: the rows are under the first's key, whatever fails from here
            if (hasSystemUnlock(uuid)) {
                if (!saveBiometricKey(uuid, firstKey)) disableSystemUnlock(uuid)
            }
            if (swapsTheOpenKey) {
                mutex.withLock {
                    heads.keys.removeAll { it.startsWith("$uuid/") }
                    keys.remove(uuid)?.wipe()
                    keys[uuid] = firstKey
                }
                stateFlow.update { it.copy(keySwaps = it.keySwaps + 1) }
            }
            mergeStep("committed")
            // 4. The files in place, then the mark goes. A disk that refuses leaves them to the next
            // launch (finishMerges): nothing that fails from here may say the merge was not made
            try {
                files?.let { finishMerge(it, uuid) }
            } catch (e: okio.IOException) {
            }
            return VaultAnswer.Done
        } finally {
            if (wasRunning && isOpen(uuid)) startFilesJob(container)
        }
    }

    // After the commit: each file and poster sealed again takes its old one's place, then the mark goes
    private suspend fun finishMerge(files: SealedFiles, containerUuid: String) {
        val resealedFiles = files.mergedFiles(containerUuid)
        val resealedPosters = files.mergedPosters(containerUuid)
        files.markResealed(
            containerUuid,
            resealedFiles.map { it.name.removeSuffix(".nfile") } +
                resealedPosters.map { it.name.removeSuffix(".nposter") },
        )
        for (staged in resealedFiles) {
            files.putMergedInPlace(containerUuid, staged)
            mergeStep("in place")
        }
        for (stagedPoster in resealedPosters) {
            files.putMergedInPlace(containerUuid, stagedPoster)
        }
        files.forgetMerge(containerUuid)
    }

    // At launch: a merge a kill cut ends whole. Its mark names the key file it adopts: the database
    // holds a key file of that very key, the commit was made, the files sealed again take their place;
    // it holds this device's old key, nothing was committed, they go. By the key, not by the text: a
    // password changed here after a commit whose files the disk refused, or the first device's new
    // password adopted at an unlock, rewrap the same key in another text, and the copies under it
    // are then the only files that open (the review of the password at the exit and the merge). A key
    // file that cannot be read keeps them, to be told at a later turn
    internal suspend fun finishMerges() {
        val files = files ?: return
        for (uuid in files.sealedContainers()) {
            val mark = files.mergeMarkOf(uuid) ?: continue
            val held = dao.key(uuid)?.keyFile
            when (if (held == null) false else if (held == mark) true else cipher?.wrapTheSameKey(held, mark)) {
                true -> finishMerge(files, uuid)
                false -> files.forgetMerge(uuid)
                null -> {}
            }
        }
    }

    // A merge whose files the disk refused after its commit, ended at a later turn than the launch
    // (a phone is seldom launched again): in the vault's turn, never inside a merge on its way
    suspend fun finishMergesLeft() = turns.withLock { runCatching { finishMerges() } }

    // One sealed file opened under one key and sealed again under another as it is read: the opener
    // pushes each checked chunk into a channel of a few, the sealer pulls them, each on its own
    // thread. What is staged is the merge's copy only; a file whose end does not check (Damaged) is
    // thrown away by the caller with the merge's other copies. Each chunk is wiped once sealed
    internal suspend fun resealStreaming(
        cipher: ContainerCipher, files: SealedFiles, source: okio.Path, staged: okio.Path, from: ContainerKey, to: ContainerKey, fileUuid: String,
    ): FileOpening = withContext(IoDispatcher) {
        val sink = files.openedSink(staged)
        val opening = files.read(source) { input ->
            cipher.resealFile(from, to, fileUuid, input, sink)
        }
        if (opening is FileOpening.Opened) {
            sink.putInPlace()
        }
        opening
    }

    fun archivedKeyFilesOf(containerUuid: String): List<String> =
        files?.archivedKeyFiles(containerUuid).orEmpty()

    suspend fun scanDamagedFiles(
        containerUuid: String,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): Set<String> {
        val cipher = cipher ?: return emptySet()
        val files = files ?: return emptySet()
        val key = mutex.withLock { keys[containerUuid]?.takeIf { containerUuid !in closing } } ?: return emptySet()
        val damaged = withContext(Dispatchers.Default) {
            val found = mutableSetOf<String>()
            val fileUuids = files.sealedFileUuids(containerUuid)
            if (fileUuids.isNotEmpty()) onProgress(0, fileUuids.size)
            fileUuids.forEachIndexed { index, fileUuid ->
                val sealedFile = files.sealedFileOf(containerUuid, fileUuid)
                val source = runCatching { files.openRandomAccess(sealedFile) }.getOrNull()
                if (source != null) {
                    val opening = runCatching { cipher.openFileReader(key, fileUuid, source) }.getOrNull()
                    when (opening) {
                        is FileReaderOpening.Opened -> runCatching { opening.reader.close() }
                        FileReaderOpening.Damaged -> found += fileUuid
                        FileReaderOpening.NewerFormat -> Unit
                        null -> runCatching { source.close() }
                    }
                }
                onProgress(index + 1, fileUuids.size)
            }
            found
        }
        damagedFilesFlow.update { current ->
            val knownForContainer = current[containerUuid].orEmpty()
            val stillValidKnown = knownForContainer.filter { name ->
                val u = uuidPartOf(name) ?: name
                u in damaged
            }.toSet()
            val merged = stillValidKnown + damaged
            if (merged.isEmpty()) current - containerUuid else current + (containerUuid to merged)
        }
        return damaged
    }

    suspend fun recoverDamagedFiles(
        containerId: Long,
        passwords: List<CharArray>,
        recoveryKeys: List<RecoveryKey>,
        extraKeyFiles: List<String>,
        tryOtherOpenContainers: Boolean = true,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): FileRecoveryResult = withContext(NonCancellable) {
        turns.withLock {
            val cipher = cipher ?: return@withLock FileRecoveryResult(0, 0, wrongCredentials = false, noCandidateKeys = true)
            val files = files ?: return@withLock FileRecoveryResult(0, 0, wrongCredentials = false, noCandidateKeys = true)
            val container = dao.container(containerId)?.takeIf { it.isEncrypted }
                ?: return@withLock FileRecoveryResult(0, 0, wrongCredentials = false, noCandidateKeys = true)
            val uuid = container.uuid
            val currentKey = mutex.withLock { keys[uuid]?.takeIf { uuid !in closing } }
                ?: return@withLock FileRecoveryResult(0, 0, wrongCredentials = false, noCandidateKeys = true)
            val ownKeyFile = dao.key(uuid)?.keyFile

            val ownedKeys = mutableListOf<ContainerKey>()
            val borrowedKeys = mutableListOf<ContainerKey>()
            try {
                if (tryOtherOpenContainers) {
                    mutex.withLock {
                        keys.forEach { (otherUuid, otherKey) ->
                            if (otherUuid != uuid && otherUuid !in closing) borrowedKeys += otherKey
                        }
                    }
                }
                val otherContainerKeyFiles = dao.encryptedContainers()
                    .filter { it.uuid != uuid }
                    .mapNotNull { dao.key(it.uuid)?.keyFile }
                val rawCandidates = (files.archivedKeyFiles(uuid) + extraKeyFiles + otherContainerKeyFiles)
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .filter { candidate ->
                        ownKeyFile == null || cipher.wrapTheSameKey(ownKeyFile, candidate) != true
                    }

                var hadKeyFile = false
                var anyWrong = false
                withContext(Dispatchers.Default) {
                    for (candidateText in rawCandidates) {
                        val factUuid = (cipher.keyFileFacts(candidateText) as? KeyFileFacts.Whole)?.containerUuid ?: continue
                        hadKeyFile = true
                        var openedForCandidate = false
                        for (pw in passwords) {
                            if (pw.isEmpty()) continue
                            when (val opening = cipher.openKeyFileSuspend(candidateText, factUuid, pw)) {
                                is KeyFileOpening.Opened -> {
                                    ownedKeys += opening.key
                                    openedForCandidate = true
                                    break
                                }
                                KeyFileOpening.Wrong -> anyWrong = true
                                KeyFileOpening.Damaged, KeyFileOpening.NewerFormat -> Unit
                            }
                        }
                        if (!openedForCandidate) {
                            for (rk in recoveryKeys) {
                                when (val opening = cipher.openKeyFile(candidateText, factUuid, rk)) {
                                    is KeyFileOpening.Opened -> {
                                        ownedKeys += opening.key
                                        openedForCandidate = true
                                        break
                                    }
                                    KeyFileOpening.Wrong -> anyWrong = true
                                    KeyFileOpening.Damaged, KeyFileOpening.NewerFormat -> Unit
                                }
                            }
                        }
                    }
                }

                val candidateKeys = ownedKeys + borrowedKeys
                var recovered = 0
                val remaining = mutableSetOf<String>()
                val matchedOldKeys = mutableListOf<ContainerKey>()

                val fileUuids = files.sealedFileUuids(uuid)
                if (fileUuids.isNotEmpty()) onProgress(0, fileUuids.size)
                fileUuids.forEachIndexed { index, fileUuid ->
                    val sealedPath = files.sealedFileOf(uuid, fileUuid)
                    val isReadableNow = withContext(Dispatchers.Default) {
                        val src = runCatching { files.openRandomAccess(sealedPath) }.getOrNull() ?: return@withContext false
                        val res = runCatching { cipher.openFileReader(currentKey, fileUuid, src) }.getOrNull()
                        if (res is FileReaderOpening.Opened) {
                            runCatching { res.reader.close() }
                            true
                        } else {
                            if (res == null) runCatching { src.close() }
                            false
                        }
                    }
                    if (isReadableNow) {
                        clearDamagedFile(uuid, fileUuid)
                        onProgress(index + 1, fileUuids.size)
                        return@forEachIndexed
                    }

                    var recoveredFile = false
                    for (oldKey in candidateKeys) {
                        val canOpen = canOpenSealedWithKey(cipher, files, sealedPath, oldKey, fileUuid)
                        if (!canOpen) continue
                        val staged = files.mergedFileOf(uuid, fileUuid)
                        val opening = runCatching {
                            resealStreaming(cipher, files, sealedPath, staged, oldKey, currentKey, fileUuid)
                        }.getOrNull()
                        if (opening is FileOpening.Opened) {
                            files.putMergedInPlace(uuid, staged)
                            files.markResealed(uuid, listOf(fileUuid))
                            clearDamagedFile(uuid, fileUuid)
                            if (oldKey !in matchedOldKeys) matchedOldKeys += oldKey
                            recovered++
                            recoveredFile = true
                            break
                        }
                    }
                    if (!recoveredFile) remaining += fileUuid
                    onProgress(index + 1, fileUuids.size)
                }

                val keysForPosters = (matchedOldKeys + candidateKeys).distinct()
                val recoveredPosters = mutableSetOf<String>()
                if (keysForPosters.isNotEmpty()) {
                    withContext(Dispatchers.Default) {
                        for (posterUuid in files.sealedPosterUuids(uuid)) {
                            val posterPath = files.sealedPosterOf(uuid, posterUuid)
                            val sealedBytes = runCatching { files.readBytes(posterPath) }.getOrNull() ?: continue
                            if (cipher.open(currentKey, PieceKind.FilePoster, posterUuid, sealedBytes) is PieceOpening.Opened) continue
                            for (oldKey in keysForPosters) {
                                val opened = (cipher.open(oldKey, PieceKind.FilePoster, posterUuid, sealedBytes) as? PieceOpening.Opened)?.bytes
                                    ?: continue
                                val resealed = cipher.seal(currentKey, PieceKind.FilePoster, posterUuid, opened)
                                opened.fill(0)
                                val written = runCatching {
                                    files.writeWhole(posterPath) { sink -> sink.write(resealed, 0, resealed.size) }
                                    true
                                }.getOrDefault(false)
                                if (written) recoveredPosters += posterUuid
                                break
                            }
                        }
                    }
                }
                if (recoveredPosters.isNotEmpty()) {
                    files.markResealed(uuid, recoveredPosters)
                }

                damagedFilesFlow.update { current ->
                    if (remaining.isEmpty()) current - uuid else current + (uuid to remaining)
                }
                if (recovered > 0 || recoveredPosters.isNotEmpty()) changed()

                FileRecoveryResult(
                    recovered = recovered,
                    remainingDamaged = remaining.size,
                    wrongCredentials = recovered == 0 && anyWrong && candidateKeys.isEmpty(),
                    noCandidateKeys = candidateKeys.isEmpty() && !hadKeyFile,
                )
            } finally {
                ownedKeys.forEach { it.wipe() }
                if (files.mergeMarkOf(uuid) == null) {
                    runCatching { files.forgetMerge(uuid) }
                }
            }
        }
    }

    // The key files to try, the newer first: this device's, and the one Drive brought that has not
    // opened here yet (the password changed on another device). Their dates are claims, checked by
    // nothing before a password opens one: good for the order, never for throwing one away (the
    // rule of the review of K1). null when this device has none
    private suspend fun keyFilesToTry(containerUuid: String): List<String>? {
        val row = dao.key(containerUuid) ?: return null
        val pending = row.driveKeyFile ?: return listOf(row.keyFile)
        val cipher = cipher ?: return listOf(row.keyFile)
        fun changed(keyFile: String) = (cipher.keyFileFacts(keyFile) as? KeyFileFacts.Whole)?.changedMillis ?: Long.MIN_VALUE
        return listOf(row.keyFile, pending).sortedByDescending { changed(it) }
    }

    // The first key file that opens, with its opening; when none does, the most telling answer: a
    // wrong password before a newer format before a damaged file
    private suspend fun firstThatOpens(containerUuid: String, open: suspend (String) -> KeyFileOpening): Pair<String, KeyFileOpening>? {
        val keyFiles = keyFilesToTry(containerUuid) ?: return null
        val tried = mutableListOf<Pair<String, KeyFileOpening>>()
        for (keyFile in keyFiles) {
            val opening = open(keyFile)
            if (opening is KeyFileOpening.Opened) return keyFile to opening
            tried += keyFile to opening
        }
        return tried.minBy { (_, opening) -> listOf(KeyFileOpening.Wrong, KeyFileOpening.NewerFormat, KeyFileOpening.Damaged).indexOf(opening) }
    }

    private suspend fun firstThatChanges(containerUuid: String, change: suspend (String) -> KeyFileChange): KeyFileChange? {
        val keyFiles = keyFilesToTry(containerUuid) ?: return null
        val tried = mutableListOf<KeyFileChange>()
        for (keyFile in keyFiles) {
            val changed = change(keyFile)
            if (changed is KeyFileChange.Changed) return changed
            tried += changed
        }
        return tried.minBy { listOf(KeyFileChange.Wrong, KeyFileChange.NewerFormat, KeyFileChange.Damaged).indexOf(it) }
    }

    // The key file Drive brought opened here: it becomes this device's, the same text on both sides
    private suspend fun adoptIfDrives(containerUuid: String, opened: String) {
        val row = dao.key(containerUuid) ?: return
        if (row.driveKeyFile != opened) return
        val accountKey = dao.containerByUuid(containerUuid)?.let { dao.accountKeyOfContainer(it.id) }.orEmpty()
        dao.upsertKey(ContainerKeyEntity(containerUuid, opened))
        dao.setKeyRowSha(containerUuid, sha256Hex(opened), accountKey)
    }

    private suspend fun changeAnswerOf(container: ContainerEntity, change: KeyFileChange, open: Boolean): VaultAnswer = when (change) {
        is KeyFileChange.Changed -> {
            // A new key file: the one Drive brought is settled with it, the later wins on Drive
            dao.upsertKey(ContainerKeyEntity(container.uuid, change.keyFile))
            if (biometricStore?.keyOf(biometricName(container.uuid)) != null) {
                saveBiometricKey(container.uuid, change.key)
            }
            succeeded(container.uuid)
            if (open && !isOpen(container.uuid)) opened(container, change.key) else change.key.wipe()
            changed()
            VaultAnswer.Done
        }
        KeyFileChange.Wrong -> failed(container.uuid)
        KeyFileChange.Damaged -> VaultAnswer.KeyFileDamaged
        KeyFileChange.NewerFormat -> VaultAnswer.NewerFormat
    }

    private suspend fun answerOf(uuid: String, opening: KeyFileOpening, use: suspend (ContainerKey) -> Unit): VaultAnswer = when (opening) {
        is KeyFileOpening.Opened -> {
            succeeded(uuid)
            use(opening.key)
            VaultAnswer.Done
        }
        KeyFileOpening.Wrong -> failed(uuid)
        KeyFileOpening.Damaged -> VaultAnswer.KeyFileDamaged
        KeyFileOpening.NewerFormat -> VaultAnswer.NewerFormat
    }

    // After the unlock's turn: what waited for the container's key (Drive's conflicts, lot K5) runs
    // in the app's scope, never inside a turn of the vault or the session's order.
    // A read-only unlock does not dirty sealedChanges unless something was actually sealed/changed.
    private fun afterUnlock(container: ContainerEntity, didChange: Boolean = false) {
        if (didChange) changed()
        val listeners = unlockListeners
        if (listeners.isNotEmpty()) scope.launch { listeners.forEach { runCatching { it(container) } } }
    }

    @kotlin.concurrent.Volatile
    private var unlockListeners = listOf<suspend (ContainerEntity) -> Unit>()

    // Called once a container opened, out of the vault's turn. Gives what removes it
    fun onUnlock(listener: suspend (ContainerEntity) -> Unit): () -> Unit {
        unlockListeners = unlockListeners + listener
        return { unlockListeners = unlockListeners - listener }
    }

    // Counts what was sealed and written: Google Drive's sync after an edit follows it, as the plain
    // rows' dates, which stay 0 on a sealed row
    private val changesFlow = MutableStateFlow(0L)
    val sealedChanges: StateFlow<Long> = changesFlow.asStateFlow()

    internal fun changed() = changesFlow.update { it + 1 }

    // ---- GOOGLE DRIVE (lot K5) ----

    // What seals and opens the pieces of an open container, for Drive's sealed pass; null while it
    // is locked or locking. It holds the container's key, not a copy: a lock that comes meanwhile
    // wipes it, and what is asked of it then throws rather than calling anything damaged
    suspend fun openContainer(containerUuid: String): OpenContainer? {
        val cipher = cipher ?: return null
        val key = mutex.withLock { keys[containerUuid]?.takeIf { containerUuid !in closing && containerUuid !in removing } } ?: return null
        return OpenContainer(cipher, key)
    }

    // Where the sealed files are, for Drive's pass of the files
    val sealedFiles: SealedFiles? get() = files

    // The rows Drive kept aside in clear (waitsForSeal) sealed at the first unlock, inside its turn
    // and before anything shows it open: the folders first, then the notes.
    // Returns true when at least one waiting folder or note was sealed.
    internal suspend fun sealWaitingRows(container: ContainerEntity, key: ContainerKey): Boolean {
        val folders = dao.foldersOfContainer(container.id).filter { it.waitsForSeal }
        val notes = dao.notesOfContainer(container.id).filter { it.waitsForSeal }
        if (folders.isEmpty() && notes.isEmpty()) return false
        database.withWriteTransaction {
            this.requireSecureDelete()
            for (folder in folders) dao.sealWaitingFolder(folder.id, checkNotNull(sealedFolderRow(key, folder).sealedHead))
            for (note in notes) {
                val sealed = sealedRow(key, note)
                dao.sealWaitingNote(note.id, checkNotNull(sealed.sealedHead), checkNotNull(sealed.sealedBody))
            }
        }
        return true
    }

    internal suspend fun sealWaiting(container: ContainerEntity, key: ContainerKey): Boolean {
        val didSeal = if (session == null) {
            sealWaitingRows(container, key)
        } else {
            val folders = dao.foldersOfContainer(container.id).filter { it.waitsForSeal }
            val notes = dao.notesOfContainer(container.id).filter { it.waitsForSeal }
            if (folders.isEmpty() && notes.isEmpty()) false
            else session?.holdForSealing { sealWaitingRows(container, key) } ?: false
        }
        if (didSeal) runCatching { cleanTheDatabase(vacuum = true) }
        return didSeal
    }

    private fun waiting(uuid: String): VaultAnswer? = retryAt[uuid]?.takeIf { now() < it }?.let { VaultAnswer.Waiting(it) }

    private fun succeeded(uuid: String) {
        failures.remove(uuid)
        retryAt.remove(uuid)
    }

    private fun failed(uuid: String): VaultAnswer {
        val count = (failures[uuid] ?: 0) + 1
        failures[uuid] = count
        val wait = (FIRST_WAIT_MILLIS shl (count - 1).coerceAtMost(5)).coerceAtMost(LONGEST_WAIT_MILLIS)
        val at = now() + wait
        retryAt[uuid] = at
        return VaultAnswer.Wrong(at)
    }

    // The key kept, the container shown open, the note its lock left opened again, its files sealed.
    // Returns true if waiting clear rows were sealed during opening.
    private suspend fun opened(container: ContainerEntity, key: ContainerKey): Boolean {
        // A failure leaves them aside, hidden, for the next unlock
        val sealedWaiting = try {
            sealWaiting(container, key)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        // Then the sealed files no note of it names any more go, before anything of it shows open:
        // its lock left nothing of it in memory, so no Annuler can bring such a line back
        try {
            if (!isOpen(container.uuid)) withContext(Dispatchers.Default) { sweepSealedFiles(container, key) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
        mutex.withLock {
            keys[container.uuid]?.let { key.wipe() } ?: run {
                keys[container.uuid] = key
                openedAt[container.uuid] = now()
            }
        }
        stateFlow.update { it.copy(open = it.open + container.uuid) }
        leftAtLock.remove(container.uuid)?.let { left -> session?.reopenAfterUnlock(left) }
        startFilesJob(container)
        return sealedWaiting
    }

    // ---- LOCK ----

    // The lock of one container (§4), in this order: the pane lets go of what it was typing, the
    // open note or draft of it is saved and sealed and the editor leaves it, the clipboard is
    // emptied of what came from it, the key is zeroed, then what still shows of it closes. Nothing
    // typed is lost: the save seals before the key goes, in the session's order
    // false when the container stays open: the save of its open note failed (a full disk), and its
    // text is still in the editor, which a lock without its key could no longer write
    suspend fun lock(containerId: Long): Boolean {
        return dao.container(containerId)?.let { lock(it.uuid) } ?: true
    }

    suspend fun lockAll(): Boolean {
        var allLocked = true
        stateFlow.value.open.forEach { if (!lock(it)) allLocked = false }
        return allLocked
    }

    // With the app lock: asked again until every container is locked. A save that fails (a full
    // disk) leaves its container open, and behind the app lock nothing else would ask again before
    // the owner is back: the key would stay for as long as the app is locked. Cancelled when the
    // app lock opens (between two tries: a lock itself is never cut short)
    suspend fun lockAllUntilLocked(retryMillis: Long = LOCK_RETRY_MILLIS) {
        while (!lockAll()) delay(retryMillis)
    }

    // Never cut short by its caller: the session finishes its part in its own scope whatever
    // happens to the caller, so a lock cancelled half-way (the away timer's, when the owner comes
    // back as it fires) would zero the key and skip what follows: the opened files, Coil's
    // pictures, the dialog and the selection would stay
    private suspend fun lock(uuid: String): Boolean = withContext(NonCancellable) { lockInTurn(uuid) }

    private suspend fun lockInTurn(uuid: String): Boolean = turns.withLock {
        val container = dao.containerByUuid(uuid)
        val noteIds = container?.let { c -> dao.notesOfContainer(c.id).map { it.id }.toSet() } ?: emptySet()
        val folderIds = container?.let { c -> dao.foldersOfContainer(c.id).map { it.id }.toSet() } ?: emptySet()
        val isOpen = mutex.withLock { (uuid in keys).also { if (it) closing += uuid } }
        if (!isOpen) return@withLock true
        val locked = LockedContainer(uuid, container?.id, folderIds, noteIds)
        beforeLock.forEach { runCatching { it(locked) } }
        filesJobs.remove(uuid)?.cancel()
        val wipe: suspend () -> Unit = {
            runCatching { emptyTheClipboardOf(container) }
            mutex.withLock {
                keys.remove(uuid)?.wipe()
                closing -= uuid
                heads.keys.removeAll { it.startsWith("$uuid/") }
                // A password typed at its exit goes with the lock
                passes.removeAll { it.containerUuid == uuid }
            }
            stateFlow.update { it.copy(open = it.open - uuid, filesLeft = it.filesLeft - uuid, filesPaused = it.filesPaused - uuid) }
        }
        val left = try {
            val session = session
            if (session == null) {
                wipe()
                null
            } else {
                session.leaveContainer(
                    isInIt = { place -> containerOf(place)?.uuid == uuid },
                    isItsNote = { it in noteIds },
                    wipe = wipe,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The open note's text could not be sealed: the key stays, the container stays open,
            // nothing typed is lost, and its files' job goes on
            mutex.withLock { closing -= uuid }
            container?.let { startFilesJob(it) }
            container?.let { lockRefusedFlow.tryEmit(it) }
            return@withLock false
        }
        left?.let { leftAtLock[uuid] = it }
        damagedFilesFlow.update { it - uuid }
        afterLock.forEach { runCatching { it(locked) } }
        files?.let { runCatching { it.deleteFolder(it.openFolder(uuid)) } }
        true
    }

    // The clipboard is emptied if it holds a text of the container: a title, a name, or a piece of
    // a note's text. Where the system does not let the app read it, it is left as it is
    private suspend fun emptyTheClipboardOf(container: ContainerEntity?) {
        val clipboard = clipboard ?: return
        container ?: return
        val since = mutex.withLock { openedAt[container.uuid] } ?: 0L
        val copied = runCatching { clipboard.textCopiedSince(since) }.getOrNull()?.takeIf { it.isNotBlank() } ?: return
        val key = keyOf(container.uuid) ?: return
        val folders = dao.foldersOfContainer(container.id)
        val notes = dao.notesOfContainer(container.id)
        // What the pane copies is the text as shown, its marks gone (« **gras** » is copied
        // « gras »), its lines and spaces other than the note's: the letters and digits alone are
        // compared too
        val copiedLetters = lettersOf(copied)
        fun holds(text: String) = copied in text || (copiedLetters.isNotEmpty() && copiedLetters in lettersOf(text))
        val holdsIt = folders.any { folder -> openFolderHead(key, folder)?.name?.let(::holds) == true } ||
            notes.any { note ->
                val opened = fullCopy(key, note)
                opened != null && (holds(opened.content) || holds(opened.title))
            }
        if (holdsIt) runCatching { clipboard.clear() }
    }

    private fun lettersOf(text: String): String = text.filter { it.isLetterOrDigit() }

    // ---- AWAY ----

    private var awaySince: Long? = null
    private var awayJob: Job? = null

    // 1, 5 or 15 minutes away, or 0 for only at the app's end. Réglages' row is lot K3's
    var lockAfterMinutes: Int
        get() = settings.int(LOCK_MINUTES_SETTING)?.takeIf { it in CONTAINER_LOCK_MINUTES } ?: CONTAINER_LOCK_MINUTES_DEFAULT
        set(value) {
            if (value in CONTAINER_LOCK_MINUTES) settings.setInt(LOCK_MINUTES_SETTING, value)
        }

    // The same moments as the app lock's: the window lost the focus or the app went to the background
    fun wentAway() {
        val minutes = lockAfterMinutes
        cancelAway()
        if (minutes == 0 || !isAnyOpen) return
        awaySince = now()
        awayJob = scope.launch {
            delay(minutes * 60_000L)
            lockAll()
        }
    }

    // A phone may not run the delay while the app sleeps: the time away is checked again here
    fun cameBack() {
        val since = awaySince
        cancelAway()
        val minutes = lockAfterMinutes
        if (since != null && minutes > 0 && now() - since >= minutes * 60_000L) scope.launch { lockAll() }
    }

    private fun cancelAway() {
        awayJob?.cancel()
        awayJob = null
        awaySince = null
    }

    // ---- ENCRYPT ----

    // « Chiffrer ce conteneur… » (§5): one transaction seals every folder and note of it, those of
    // the Corbeille too, writes its key file and drops what Drive's plain sync kept of it in clear;
    // then the database's free pages and journal are cleaned, and its files are sealed one by one.
    // The container stays open. The recovery key is the caller's to show once and to wipe
    // In its turn, as a lock, an unlock or a removal: a removal that ran beside it would open the
    // files its job is sealing. And never cut short by its caller once the key is made: the session
    // seals in its own scope whatever happens to the caller, so a caller cancelled meanwhile (a
    // dialog closed) would wipe the key the rows are being sealed with, or leave a container sealed
    // with its recovery key never given, its journal not cleaned and its files in clear. Lot K3
    // must call it from a scope that outlives its dialog: the recovery key is given once, here
    suspend fun encrypt(containerId: Long, password: CharArray): Encryption = withContext(NonCancellable) {
        when (val preparation = prepareEncryption(containerId, password)) {
            is Preparation.Prepared -> encrypt(preparation.encryption)
            is Preparation.Refused -> Encryption.Refused(preparation.answer)
        }
    }

    // Whether a Drive conflict of one of its notes waits: « Chiffrer » is refused until it is settled
    suspend fun hasDriveConflicts(containerId: Long): Boolean =
        dao.conflictCount(dao.notesOfContainer(containerId).map { it.uuid }) > 0

    // The first half, for the dialog (lot K3): the key and its key file are made, nothing is
    // sealed. Its recovery key is shown, and only once the owner has it put away is the encryption
    // done, by encrypt(prepared); Annuler discards it. Refused at once for a container with a Drive
    // conflict, so that nobody keeps a recovery key for an encryption the next step would refuse
    suspend fun prepareEncryption(containerId: Long, password: CharArray): Preparation = withContext(NonCancellable) {
        val cipher = cipher ?: return@withContext Preparation.Refused(VaultAnswer.Unavailable)
        val container = dao.container(containerId)?.takeIf { !it.isEncrypted } ?: return@withContext Preparation.Refused(VaultAnswer.NotThere)
        if (dao.conflictCount(dao.notesOfContainer(container.id).map { it.uuid }) > 0) return@withContext Preparation.Refused(VaultAnswer.ConflictsFirst)
        val made = withContext(Dispatchers.Default) { cipher.newKeySuspend(container.uuid, password, now()) }
        Preparation.Prepared(PreparedEncryption(containerId, made))
    }

    // Prepares an encryption with both a user password and OS biometric/system unlock enrolled on this device
    suspend fun prepareEncryptionWithPasswordAndSystem(containerId: Long, password: CharArray, reason: String): SystemPreparation = withContext(NonCancellable) {
        val cipher = cipher ?: return@withContext SystemPreparation.Refused(VaultAnswer.Unavailable)
        if (systemKind() == null) return@withContext SystemPreparation.NotVerified(SystemAnswer.Unavailable)
        val container = dao.container(containerId)?.takeIf { !it.isEncrypted } ?: return@withContext SystemPreparation.Refused(VaultAnswer.NotThere)
        if (dao.conflictCount(dao.notesOfContainer(container.id).map { it.uuid }) > 0) return@withContext SystemPreparation.Refused(VaultAnswer.ConflictsFirst)
        val verification = systemUnlock.verify(reason)
        if (verification != SystemAnswer.Verified) return@withContext SystemPreparation.NotVerified(verification)
        val stillPlain = dao.container(containerId)?.takeIf { !it.isEncrypted } ?: return@withContext SystemPreparation.Refused(VaultAnswer.NotThere)
        val made = withContext(Dispatchers.Default) { cipher.newKeySuspend(stillPlain.uuid, password, now()) }
        SystemPreparation.Prepared(PreparedEncryption(containerId, made, saveBiometric = true))
    }

    // The second half: the prepared key seals the container, which then owns it. Its recovery key is
    // the one the dialog already showed. Refused, both keys are wiped
    suspend fun encrypt(prepared: PreparedEncryption): Encryption {
        val containerId = prepared.containerId
        val made = prepared.made
        // Discarded, or given already: nothing to seal with
        if (!prepared.handOver()) return Encryption.Refused(VaultAnswer.NotThere)
        return withContext(NonCancellable) {
            turns.withLock {
                val container = dao.container(containerId)?.takeIf { !it.isEncrypted && it.uuid.equals(made.key.containerUuid, ignoreCase = true) }
                if (container == null) {
                    made.key.wipe()
                    made.recoveryKey.wipe()
                    return@withLock Encryption.Refused(VaultAnswer.NotThere)
                }
                val session = session
                val outcome = try {
                    // Its files wait for their job from the moment its notes are sealed: said on the
                    // disk before, so that no kill falls between the two (a container not encrypted
                    // in the end has its folder under sealed/ deleted at the next launch). A disk
                    // that cannot take the mark fails the encryption, as one that cannot take the rows
                    files?.markFilesLeft(container.uuid)
                    if (session == null) sealAll(container, made.key, made.keyFile) else session.holdForSealing { sealAll(container, made.key, made.keyFile) }
                } catch (failure: Throwable) {
                    files?.let { runCatching { it.noFilesLeft(container.uuid); it.deleteFolderIfEmpty(it.sealedFolder(container.uuid)) } }
                    made.key.wipe()
                    made.recoveryKey.wipe()
                    throw failure
                }
                if (outcome != VaultAnswer.Done) {
                    files?.let { runCatching { it.noFilesLeft(container.uuid); it.deleteFolderIfEmpty(it.sealedFolder(container.uuid)) } }
                    made.key.wipe()
                    made.recoveryKey.wipe()
                    return@withLock Encryption.Refused(outcome)
                }
                if (prepared.saveBiometric) {
                    saveBiometricKey(container.uuid, made.key)
                }
                if (versionHistory != null) {
                    val notes = dao.notesOfContainer(container.id)
                    for (note in notes) {
                        runCatching { versionHistory.deleteForNote(note.uuid) }
                        runCatching { versionHistory.clearExternalConflictsForNote(note.uuid) }
                    }
                }
                // The rows are sealed and the key file is written: nothing that fails from here (a
                // disk too full for VACUUM) may lose the recovery key. What was not cleaned is
                // cleaned at the next launch (cleanUpFiles)
                runCatching { cleanTheDatabase(vacuum = true) }
                runCatching { deletePlainLeftovers(container) }
                startFilesJob(container)
                changed()
                Encryption.Encrypted(made.recoveryKey)
            }
        }
    }

    // Inside the session's order: the open note is saved, and the key is the vault's before any save
    // of it can run again
    private suspend fun sealAll(container: ContainerEntity, key: ContainerKey, keyFile: String): VaultAnswer {
        val answer = database.withWriteTransaction {
            this.requireSecureDelete()
            // Read again inside: a container encrypted or gone since is left alone
            val now = dao.container(container.id)?.takeIf { !it.isEncrypted } ?: return@withWriteTransaction VaultAnswer.NotThere
            val folders = dao.foldersOfContainer(now.id)
            val notes = dao.notesOfContainer(now.id)
            val noteUuids = notes.map { it.uuid }
            if (dao.conflictCount(noteUuids) > 0) return@withWriteTransaction VaultAnswer.ConflictsFirst
            val accountKey = dao.accountKeyOfContainer(now.id).orEmpty()
            // The container first: the database refuses a sealed row in a plain one
            dao.setEncrypted(now.id, true)
            dao.upsertKey(ContainerKeyEntity(now.uuid, keyFile))
            for (folder in folders) dao.sealFolder(folder.id, checkNotNull(sealedFolderRow(key, folder).sealedHead))
            val noteSyncRows = dao.noteSyncRowsOf(noteUuids, accountKey).associateBy { it.uuid }
            for (note in notes) {
                val sealed = sealedRow(key, note)
                val head = checkNotNull(sealed.sealedHead)
                val body = checkNotNull(sealed.sealedBody)
                dao.sealNote(note.id, head, body)
                attachmentNamesOf(note.content).forEach { if (!dao.aPlainNoteNames(it)) dao.deleteDocumentFileRows(it) }
                // What Drive had of it in clear: only the id and the revision stay, so that lot K5
                // deletes that file for good. When the sealed text is the very text of that file, the
                // SHA-256 of the sealed bytes too: a plain edit made on Drive since is then an edit of
                // this text, never a conflict with it
                noteSyncRows[note.uuid]?.takeIf { it.fileId.isNotEmpty() }?.let { row ->
                    val isItsText = row.title == note.title && row.content == note.content
                    dao.upsertSealedSync(
                        SealedSyncEntity(
                            note.uuid, SEALED_NOTE, now.uuid, fileId = row.fileId, revision = row.revision,
                            bytesSha256 = if (isItsText) sha256Hex(sealedNoteFile(head, body)) else null, isOldPlainFile = true,
                            plainVersion = row.version.ifEmpty { null },
                            accountKey = accountKey,
                        )
                    )
                }
            }
            val folderUuids = folders.map { it.uuid }
            dao.folderSyncRowsOf(folderUuids, accountKey).forEach { row ->
                dao.upsertSealedSync(SealedSyncEntity(row.uuid, SEALED_FOLDER, now.uuid, fileId = row.fileId, isOldPlainFile = true, accountKey = accountKey))
            }
            // Its folder on Drive is not deleted but turned sealed, once all of it is up (§6)
            dao.containerSyncRow(now.uuid, accountKey)?.let { row ->
                dao.upsertSealedSync(
                    SealedSyncEntity(
                        now.uuid, SEALED_CONTAINER, now.uuid, fileId = row.fileId, deleted = row.deleted, isOldPlainFile = true,
                        name = row.name, color = row.color, accountKey = accountKey,
                    )
                )
            }
            dao.deleteNoteSyncRows(noteUuids, accountKey)
            dao.deleteFolderSyncRows(folderUuids, accountKey)
            dao.deleteContainerSyncRow(now.uuid, accountKey)
            dao.deleteConflicts(noteUuids)
            VaultAnswer.Done
        }
        if (answer == VaultAnswer.Done) {
            mutex.withLock {
                keys[container.uuid] = key
                // Plain until now: whatever the clipboard holds may come from it
                openedAt[container.uuid] = 0L
            }
            stateFlow.update { it.copy(open = it.open + container.uuid) }
        }
        return answer
    }

    // The api answers and device-local plaintext snapshots of its notes were kept in clear: they go
    private suspend fun deletePlainLeftovers(container: ContainerEntity) {
        val files = files ?: return
        dao.notesOfContainer(container.id).forEach { note ->
            runCatching { files.delete(files.plainFile(apiAnswersFileName(note.id))) }
            runCatching { files.delete(files.noteSnapshotsFile(note.uuid)) }
        }
    }

    // ---- REMOVE THE ENCRYPTION ----

    // « Retirer le chiffrement… » (§5), its password asked: the files are opened first, the sealed
    // copies kept, then one transaction opens every row into its clear columns and drops the key
    // file, then the sealed copies go. A crash on the way leaves the container encrypted and whole:
    // its key file goes only once every file is open. All or nothing: a row that does not open
    // stops it before anything is written
    // Never cut short by its caller, as the encryption: the session opens the rows in its own scope
    suspend fun removeEncryption(containerId: Long, password: CharArray): VaultAnswer =
        withContext(NonCancellable) { removeEncryptionInTurn(containerId, password) }

    private suspend fun removeEncryptionInTurn(containerId: Long, password: CharArray): VaultAnswer = turns.withLock {
        val cipher = cipher ?: return@withLock VaultAnswer.Unavailable
        val container = dao.container(containerId)?.takeIf { it.isEncrypted && !it.isKeychain } ?: return@withLock VaultAnswer.NotThere
        waiting(container.uuid)?.let { return@withLock it }
        val (keyFile, opening) = withContext(Dispatchers.Default) {
            firstThatOpens(container.uuid) { cipher.openKeyFileSuspend(it, container.uuid, password) }
        } ?: return@withLock VaultAnswer.KeyFileDamaged
        val key = when (opening) {
            is KeyFileOpening.Opened -> opening.key.also { succeeded(container.uuid) }
            KeyFileOpening.Wrong -> return@withLock failed(container.uuid)
            KeyFileOpening.Damaged -> return@withLock VaultAnswer.KeyFileDamaged
            KeyFileOpening.NewerFormat -> return@withLock VaultAnswer.NewerFormat
        }
        adoptIfDrives(container.uuid, keyFile)
        removeWith(container, key, ownsTheKey = true, isPlainOnDrive = false)
    }

    suspend fun removeEncryptionWithRecoveryKey(containerId: Long, recoveryKey: RecoveryKey): VaultAnswer =
        withContext(NonCancellable) { removeEncryptionWithRecoveryKeyInTurn(containerId, recoveryKey) }

    private suspend fun removeEncryptionWithRecoveryKeyInTurn(containerId: Long, recoveryKey: RecoveryKey): VaultAnswer = turns.withLock {
        val cipher = cipher ?: return@withLock VaultAnswer.Unavailable
        val container = dao.container(containerId)?.takeIf { it.isEncrypted && !it.isKeychain } ?: return@withLock VaultAnswer.NotThere
        waiting(container.uuid)?.let { return@withLock it }
        val (keyFile, opening) = withContext(Dispatchers.Default) {
            firstThatOpens(container.uuid) { cipher.openKeyFile(it, container.uuid, recoveryKey) }
        } ?: return@withLock VaultAnswer.KeyFileDamaged
        val key = when (opening) {
            is KeyFileOpening.Opened -> opening.key.also { succeeded(container.uuid) }
            KeyFileOpening.Wrong -> return@withLock failed(container.uuid)
            KeyFileOpening.Damaged -> return@withLock VaultAnswer.KeyFileDamaged
            KeyFileOpening.NewerFormat -> return@withLock VaultAnswer.NewerFormat
        }
        adoptIfDrives(container.uuid, keyFile)
        removeWith(container, key, ownsTheKey = true, isPlainOnDrive = false)
    }

    // Google Drive (lot K5): another device removed the encryption, its folder is plain on Drive
    // already. The same removal here, with the key of the open container and no password, so that
    // what was sealed here and never sent becomes an edit or a conflict of the plain notes
    suspend fun openInPlaceForDrive(containerId: Long): VaultAnswer = withContext(NonCancellable) {
        turns.withLock {
            val container = dao.container(containerId)?.takeIf { it.isEncrypted && !it.isKeychain } ?: return@withLock VaultAnswer.NotThere
            val key = mutex.withLock { keys[container.uuid]?.takeIf { container.uuid !in closing } } ?: return@withLock VaultAnswer.NotThere
            removeWith(container, key, ownsTheKey = false, isPlainOnDrive = true)
        }
    }

    // Inside the turn. ownsTheKey: a key opened for this removal, wiped whatever happens; otherwise
    // the open container's, which stays if the removal is refused
    private suspend fun removeWith(container: ContainerEntity, key: ContainerKey, ownsTheKey: Boolean, isPlainOnDrive: Boolean): VaultAnswer {
        mutex.withLock { removing += container.uuid }
        val names: Set<String>
        // The plain copies this removal made: a removal refused (a row or a file that does not
        // open) takes them back, so that a container still encrypted, locked maybe, leaves none
        val putInClear = mutableListOf<okio.Path>()
        var isRemoved = false
        try {
            // The files' job stopped and waited for: it deletes plain copies
            filesJobs.remove(container.uuid)?.cancelAndJoin()
            stateFlow.update { it.copy(filesLeft = it.filesLeft - container.uuid, filesPaused = it.filesPaused - container.uuid) }
            // In the session's order, the open note saved first: no file can reach a note of it
            // between the reading of the names and the rows opened
            val session = session
            val removal: suspend () -> Pair<VaultAnswer, Set<String>> = {
                val containerRows = dao.notesOfContainer(container.id)
                if (containerRows.any { it.waitsForSeal } || dao.foldersOfContainer(container.id).any { it.waitsForSeal }) {
                    sealWaitingRows(container, key)
                }
                val refreshedRows = dao.notesOfContainer(container.id)
                val read = attachmentNamesOfContainer(container, key)
                val filesLocal = files
                val onlineOnlyUuids = filesLocal?.onlineOnlyUuidsOf(container.uuid).orEmpty()
                val pendingMigrationUuids = filesLocal?.pendingMigrationUuidsOf(container.uuid).orEmpty()
                val accountKey = dao.accountKeyOfContainer(container.id).orEmpty()
                val syncedToDrive = dao.sealedSyncRow(SEALED_CONTAINER, container.uuid, accountKey)?.fileId != null
                val hasMissingOrOnlineFile = !isPlainOnDrive && read != null && filesLocal != null && read.any { name ->
                    val plain = filesLocal.plainFile(name)
                    if (filesLocal.exists(plain)) return@any false
                    val uuid = uuidPartOf(name) ?: return@any false
                    val sealedFile = filesLocal.sealedFile(container.uuid, name)
                    uuid in onlineOnlyUuids || uuid in pendingMigrationUuids ||
                        (syncedToDrive && (sealedFile == null || !filesLocal.exists(sealedFile)))
                }
                when {
                    refreshedRows.any { it.waitsForSeal } -> VaultAnswer.RowsDamaged to emptySet()
                    refreshedRows.isNotEmpty() && dao.sealedConflictCount(refreshedRows.map { it.uuid }) > 0 ->
                        VaultAnswer.ConflictsFirst to emptySet()
                    read == null -> VaultAnswer.RowsDamaged to emptySet()
                    hasMissingOrOnlineFile -> VaultAnswer.FilesNotLocal to emptySet()
                    !openAllFiles(container, key, read, putInClear) -> VaultAnswer.RowsDamaged to emptySet()
                    else -> openAll(container, key, isPlainOnDrive) to read
                }
            }
            val (answer, opened) = if (session == null) removal() else session.holdForSealing { removal() }
            if (answer != VaultAnswer.Done) return answer
            isRemoved = true
            names = opened
        } finally {
            if (!isRemoved) files?.let { files -> putInClear.forEach { runCatching { files.delete(it) } } }
            if (ownsTheKey) key.wipe()
            mutex.withLock { removing -= container.uuid }
            // Its files' job, stopped for the removal, goes on when the container stays open
            if (!isRemoved && isOpen(container.uuid)) startFilesJob(container)
        }
        // Only the sealed copies whose plain one is there now: no file goes for good
        files?.let { files ->
            for (name in names) {
                val sealedFile = files.sealedFile(container.uuid, name) ?: continue
                if (files.exists(files.plainFile(name))) runCatching { files.delete(sealedFile) }
            }
            runCatching { files.noFilesLeft(container.uuid) }
            runCatching { files.deleteFolder(files.sealedFolder(container.uuid)) }
        }
        cleanTheDatabase(vacuum = false)
        disableSystemUnlock(container.uuid)
        changed()
        return VaultAnswer.Done
    }

    // ---- GOOGLE DRIVE'S HELPERS (lot K5) ----

    // What a key file says of itself, checked by nothing yet; null where there is no cipher
    fun keyFileFacts(keyFile: String): KeyFileFacts? = cipher?.keyFileFacts(keyFile)

    // Two key files of one container from two encryptions, not two passwords of one: Google Drive's
    // fallback for two devices that encrypted the same container (§6)
    fun wrapTheSameKey(one: String, other: String): Boolean? = cipher?.wrapTheSameKey(one, other)

    // A key file this version could open: never a damaged one sent to Drive
    fun isWholeKeyFile(keyFile: String): Boolean = keyFileFacts(keyFile) is KeyFileFacts.Whole

    // The journal and the free pages, once Drive wrote or dropped rows that held text
    suspend fun compact() {
        runCatching { cleanTheDatabase(vacuum = true) }
    }

    // The sealed files of a container no longer encrypted here, or gone
    fun forgetSealedFiles(containerUuid: String) {
        files?.let { files -> runCatching { files.deleteFolder(files.sealedFolder(containerUuid)) } }
    }

    // isPlainOnDrive: another device removed the encryption on Drive already; nothing of Drive is
    // left to do here but what the plain pass does
    private suspend fun openAll(container: ContainerEntity, key: ContainerKey, isPlainOnDrive: Boolean): VaultAnswer {
        val answer = database.withWriteTransaction {
            this.requireSecureDelete()
            val now = dao.container(container.id)?.takeIf { it.isEncrypted } ?: return@withWriteTransaction VaultAnswer.NotThere
            val folders = dao.foldersOfContainer(now.id).map { folder ->
                folder to (openFolderHead(key, folder) ?: return@withWriteTransaction VaultAnswer.RowsDamaged)
            }
            val notes = dao.notesOfContainer(now.id).map { note ->
                note to (fullCopy(key, note) ?: return@withWriteTransaction VaultAnswer.RowsDamaged)
            }
            // The container first: the database refuses a plain row in an encrypted one
            dao.setEncrypted(now.id, false)
            for ((folder, head) in folders) dao.openFolder(folder.id, head.name, head.created, head.edited)
            for ((note, opened) in notes) {
                dao.openNote(
                    note.id, opened.title, opened.content, opened.creationInstant.toEpochMilliseconds(),
                    opened.updatedInstant.toEpochMilliseconds(), opened.mediaStorage, opened.icon, opened.iconColor,
                )
            }
            // Drive, the mirror of the encryption (§6, lot K5): the sealed items Drive holds are
            // deleted for good once the plain ones are up into the same folder and it turned plain
            // again; the container's row stays until then, as what tells this device that its folder
            // is still sealed there. The old plain files of an encryption never finished on Drive
            // are matched again by their uuids, as on a first sync, and its folder never turned
            val accountKey = dao.accountKeyOfContainer(now.id).orEmpty()
            val rows = if (isPlainOnDrive) emptyList() else dao.sealedSyncRows(now.uuid, accountKey)
            val turned = rows.any { it.kind == SEALED_CONTAINER && !it.isOldPlainFile && it.fileId != null }
            rows.filter { it.kind != SEALED_CONTAINER && !it.isOldPlainFile }.forEach { row ->
                row.fileId?.let { dao.upsertDeleteForGood(DriveDeleteForGoodEntity(it, now.uuid, row.uuid, DELETE_SEALED, row.revision, accountKey = accountKey)) }
            }
            dao.deleteSealedItemRows(now.uuid, accountKey)
            if (!turned) dao.deleteSealedSyncRows(now.uuid, accountKey)
            // Old plain files still on Drive are its notes again: matched by uuid, never deleted
            dao.deleteOldPlainDeletions(now.uuid, accountKey)
            dao.deleteSealedConflicts(notes.map { it.first.uuid })
            dao.deleteKey(now.uuid)
            database.semanticVectorDao().deleteForContainer(now.uuid)
            VaultAnswer.Done
        }
        if (answer == VaultAnswer.Done) {
            mutex.withLock {
                keys.remove(container.uuid)?.wipe()
                heads.keys.removeAll { it.startsWith("${container.uuid}/") }
            }
            stateFlow.update { it.copy(open = it.open - container.uuid, filesLeft = it.filesLeft - container.uuid, filesPaused = it.filesPaused - container.uuid) }
            leftAtLock.remove(container.uuid)
        }
        return answer
    }

    // Every sealed file of its notes opened back into a plain file of its stored name, the sealed
    // copy kept until the rows are open. false when one is damaged
    private suspend fun openAllFiles(container: ContainerEntity, key: ContainerKey, names: Set<String>, putInClear: MutableList<okio.Path>): Boolean {
        val files = files ?: return true
        val cipher = cipher ?: return false
        return withContext(Dispatchers.Default) {
            names.all { name ->
                val uuid = uuidPartOf(name)
                if (uuid != null) {
                    val sealedPoster = files.sealedPosterOf(container.uuid, uuid)
                    val plainPoster = files.plainPosterFile(name)
                    if (files.exists(sealedPoster) && !files.exists(plainPoster)) {
                        runCatching {
                            val openedPoster = (cipher.open(key, PieceKind.FilePoster, uuid, files.readBytes(sealedPoster)) as? PieceOpening.Opened)?.bytes
                            if (openedPoster != null && openedPoster.isNotEmpty()) {
                                files.writeWhole(plainPoster) { sink -> sink.write(openedPoster, 0, openedPoster.size) }
                                putInClear += plainPoster
                            }
                        }
                    }
                }
                val sealedFile = files.sealedFile(container.uuid, name) ?: return@all true
                val plain = files.plainFile(name)
                if (!files.exists(sealedFile) || files.exists(plain)) return@all true
                val sink = files.openedSink(plain)
                val opening = try {
                    files.read(sealedFile) { source -> cipher.openFile(key, checkNotNull(uuid), source, sink) }
                } catch (e: CancellationException) {
                    sink.discard()
                    throw e
                } catch (_: Throwable) {
                    sink.discard()
                    return@all false
                }
                if (opening is FileOpening.Opened) {
                    try {
                        sink.putInPlace()
                        putInClear += plain
                        true
                    } catch (e: CancellationException) {
                        sink.discard()
                        throw e
                    } catch (_: Throwable) {
                        sink.discard()
                        false
                    }
                } else {
                    sink.discard()
                    false
                }
            }
        }
    }

    suspend fun hasOnlineOnlyFiles(containerUuid: String): Boolean {
        val files = files ?: return false
        return files.onlineOnlyUuidsOf(containerUuid).isNotEmpty()
    }

    internal suspend fun missingSealedFileUuids(containerUuid: String): Set<String> {
        val files = files ?: return emptySet()
        val missing = files.onlineOnlyUuidsOf(containerUuid).filterTo(linkedSetOf()) { uuid ->
            !files.exists(files.sealedFileOf(containerUuid, uuid))
        }
        val key = keyOf(containerUuid) ?: return missing
        val container = dao.containerByUuid(containerUuid) ?: return missing
        val names = attachmentNamesOfContainer(container, key).orEmpty()
        for (name in names) {
            val uuid = uuidPartOf(name) ?: continue
            if (!files.exists(files.plainFile(name)) && !files.exists(files.sealedFileOf(containerUuid, uuid))) {
                missing += uuid
            }
        }
        return missing
    }

    // The stored names its notes' texts hold, those of the Corbeille too; null when one does not open
    internal suspend fun attachmentNamesOfContainer(container: ContainerEntity, key: ContainerKey): Set<String>? {
        val names = mutableSetOf<String>()
        for (note in dao.notesOfContainer(container.id)) {
            val opened = fullCopy(key, note) ?: return null
            names += attachmentNamesOf(opened.content)
        }
        return names
    }

    // ---- FILES ----

    // The files' job of an open container: each file its notes name is sealed from its plain copy,
    // and the plain copy is deleted once the sealed one is whole and no plain note names it. Done
    // again at each unlock until nothing is left, so that a crash or « Arrêter » loses nothing:
    // meanwhile the plain copy serves
    internal fun startFilesJob(container: ContainerEntity) {
        val files = files ?: return
        val cipher = cipher ?: return
        filesJobs[container.uuid]?.cancel()
        stateFlow.update { it.copy(filesPaused = it.filesPaused - container.uuid) }
        filesJobs[container.uuid] = scope.launch(Dispatchers.Default) {
            try {
                filesTurn.withLock { sealTheFilesLeft(container, files, cipher) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A wiped key (the lock came) or a full disk: the rest is done at the next unlock,
                // or at « Reprendre le chiffrement » while the container stays open
                stateFlow.update { state ->
                    val left = state.filesLeft[container.uuid]?.takeIf { it > 0 }
                    state.copy(
                        filesLeft = state.filesLeft - container.uuid,
                        filesPaused = if (left != null && container.uuid in state.open) state.filesPaused + (container.uuid to left) else state.filesPaused,
                    )
                }
            }
        }
    }

    private suspend fun sealTheFilesLeft(container: ContainerEntity, files: SealedFiles, cipher: ContainerCipher) {
        val key = keyOf(container.uuid) ?: return
        // What a save names from here on is the next job's (waitsForTheFilesOf)
        mutex.withLock { namedSince -= container.uuid }
        val onlineOnly = files.onlineOnlyUuidsOf(container.uuid)
        val names = attachmentNamesOfContainer(container, key)?.toList() ?: return
        val left = names.filter { name ->
            val sealedFile = files.sealedFile(container.uuid, name) ?: return@filter false
            val uuid = uuidPartOf(name)
            val plainExists = files.exists(files.plainFile(name))
            if (!plainExists && !files.exists(sealedFile) && uuid != null && uuid !in onlineOnly) {
                files.markPendingMigration(container.uuid, listOf(uuid))
            }
            plainExists && (!files.exists(sealedFile) || plainCopyMayGo(name))
        }
        var count = left.size
        var sealedAny = false
        stateFlow.update { it.copy(filesLeft = it.filesLeft + (container.uuid to count)) }
        for (name in left) {
            currentCoroutineContext().ensureActive()
            val sealedFile = checkNotNull(files.sealedFile(container.uuid, name))
            val plain = files.plainFile(name)
            if (!files.exists(sealedFile)) {
                files.writeWhole(sealedFile) { sink -> files.read(plain) { source -> cipher.sealFile(key, checkNotNull(uuidPartOf(name)), source, sink) } }
                sealedAny = true
            }
            if (plainCopyMayGo(name)) files.delete(plain)
            migratePlainPosterAndCleanTemp(container.uuid, name)
            count--
            // Stopped meanwhile: « Arrêter » has taken the count, which is not written again
            currentCoroutineContext().ensureActive()
            stateFlow.update { it.copy(filesLeft = it.filesLeft + (container.uuid to count)) }
        }
        // Every file its notes named is sealed: the plain copies no longer serve it, unless a save
        // named another one meanwhile
        mutex.withLock { if (container.uuid !in namedSince) files.noFilesLeft(container.uuid) }
        stateFlow.update { it.copy(filesLeft = it.filesLeft - container.uuid) }
        if (sealedAny) changed()
    }

    // « Arrêter »: the rest is done at the next unlock, or at « Reprendre le chiffrement », which
    // the container's menu offers with the count left while it stays open
    fun stopFiles(containerUuid: String) {
        filesJobs.remove(containerUuid)?.cancel()
        stateFlow.update { state ->
            val left = state.filesLeft[containerUuid]?.takeIf { it > 0 }
            state.copy(
                filesLeft = state.filesLeft - containerUuid,
                filesPaused = if (left != null && containerUuid in state.open) state.filesPaused + (containerUuid to left) else state.filesPaused,
            )
        }
    }

    // « Reprendre le chiffrement »: the files' job again, for an open container
    suspend fun resumeFiles(containerId: Long) {
        val container = dao.container(containerId)?.takeIf { it.isEncrypted && isOpen(it.uuid) } ?: return
        startFilesJob(container)
    }

    // Waits for the files' job of a container, for the tests and the self-test
    // A job started again meanwhile (a lock that could not be made starts it again) is waited for too
    suspend fun filesDone(containerUuid: String) {
        while (true) {
            val job = filesJobs[containerUuid] ?: return
            job.join()
            if (filesJobs[containerUuid] === job) return
        }
    }

    // Until when a wrong password or a wrong recovery key makes this container wait, for a dialog
    // opened during the wait; null when nothing waits
    fun waitsUntil(containerUuid: String): Long? = retryAt[containerUuid]?.takeIf { now() < it }

    // A file added to a note of an encrypted container (Média, the paperclip, a drop, a paste):
    // sealed at once, never plain first. Its stored name, for the note's text; null for a note of
    // a plain container, whose file the caller stores itself
    // draftPlace is the place of a draft, which has no row yet: the empty folder of an encrypted
    // container, or the place the open note was deleted from. Its file is sealed there too, where
    // its first save will seal the note
    suspend fun sealNewFile(noteId: Long?, originalName: String, bytes: ByteArray, draftPlace: NotePlace? = null): String? =
        sealNewFileOrTwin(noteId, originalName, bytes, draftPlace, lookForTwin = false)?.storedName

    suspend fun sealNewFileFromStream(
        noteId: Long?,
        originalName: String,
        openSource: () -> com.melanoxy.noteelus.data.cipher.ByteSource,
        draftPlace: NotePlace? = null,
    ): AddedFile? {
        val container = (if (noteId != null) dao.encryptedContainerOfNote(noteId) else draftPlace?.let { containerOf(it) }) ?: return null
        val files = files ?: throw IllegalStateException("no folder for the sealed files")
        val cipher = cipher ?: throw IllegalStateException("no cipher on this system")
        val key = mutex.withLock { keys[container.uuid]?.takeIf { container.uuid !in removing } } ?: throw ContainerLockedException()
        val storedName = storageFileName(originalName)
        val uuid = checkNotNull(uuidPartOf(storedName))
        withContext(Dispatchers.Default) {
            try {
                files.writeWhole(checkNotNull(files.sealedFile(container.uuid, storedName))) { sink ->
                    val source = openSource()
                    try {
                        cipher.sealFile(key, uuid, source, sink)
                    } finally {
                        runCatching { (source as? AutoCloseable)?.close() }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (t: Throwable) {
                if (t !is ContainerLockedException) {
                    AppDiagnostics.recordError(
                        tag = "vault",
                        event = "seal_stream_failed",
                        details = "ext=${AppDiagnostics.safeExtensionOf(originalName)}",
                        throwable = t,
                    )
                }
                throw t
            }
        }
        return AddedFile(storedName, wasThere = false)
    }

    suspend fun sealNewFileFromSuspendStream(
        noteId: Long?,
        originalName: String,
        openSource: () -> com.melanoxy.noteelus.data.cipher.SuspendByteSource,
        draftPlace: NotePlace? = null,
    ): AddedFile? {
        val container = (if (noteId != null) dao.encryptedContainerOfNote(noteId) else draftPlace?.let { containerOf(it) }) ?: return null
        val files = files ?: throw IllegalStateException("no folder for the sealed files")
        val cipher = cipher ?: throw IllegalStateException("no cipher on this system")
        val key = mutex.withLock { keys[container.uuid]?.takeIf { container.uuid !in removing } } ?: throw ContainerLockedException()
        val storedName = storageFileName(originalName)
        val uuid = checkNotNull(uuidPartOf(storedName))
        withContext(Dispatchers.Default) {
            try {
                files.writeWholeSuspend(checkNotNull(files.sealedFile(container.uuid, storedName))) { sink ->
                    val source = openSource()
                    try {
                        cipher.sealFileSuspend(key, uuid, source, sink)
                    } finally {
                        runCatching { (source as? AutoCloseable)?.close() }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (t: Throwable) {
                if (t !is ContainerLockedException) {
                    AppDiagnostics.recordError(
                        tag = "vault",
                        event = "seal_stream_failed",
                        details = "ext=${AppDiagnostics.safeExtensionOf(originalName)}",
                        throwable = t,
                    )
                }
                throw t
            }
        }
        return AddedFile(storedName, wasThere = false)
    }

    // The same, unless the container holds a sealed file of these very bytes already: then no second
    // copy, the note's line names that one (docs/design/note-files.md). Only the container's own
    // folder is looked at, with its key already open, and nothing is written to find it
    suspend fun sealNewFileOrTwin(
        noteId: Long?,
        originalName: String,
        bytes: ByteArray,
        draftPlace: NotePlace? = null,
        lookForTwin: Boolean = true,
    ): AddedFile? {
        val container = (if (noteId != null) dao.encryptedContainerOfNote(noteId) else draftPlace?.let { containerOf(it) }) ?: return null
        val files = files ?: throw IllegalStateException("no folder for the sealed files")
        val cipher = cipher ?: throw IllegalStateException("no cipher on this system")
        val key = mutex.withLock { keys[container.uuid]?.takeIf { container.uuid !in removing } } ?: throw ContainerLockedException()
        if (lookForTwin) {
            val twin = withContext(Dispatchers.Default) { sealedTwinOf(files, cipher, container.uuid, key, bytes) }
            if (twin != null) return AddedFile(storedNameWithUuid(twin, originalName), wasThere = true)
        }
        val storedName = storageFileName(originalName)
        val uuid = checkNotNull(uuidPartOf(storedName))
        withContext(Dispatchers.Default) {
            files.writeWhole(checkNotNull(files.sealedFile(container.uuid, storedName))) { sink ->
                var at = 0
                cipher.sealFile(key, uuid, { buffer, offset, length ->
                    if (at >= bytes.size) -1 else minOf(length, bytes.size - at).also { bytes.copyInto(buffer, offset, at, at + it); at += it }
                }, sink)
            }
        }
        return AddedFile(storedName, wasThere = false)
    }

    // A sealed file of the container whose bytes, once opened, are these: its size first, from the
    // size the seal adds, then each one of that size opened chunk by chunk into a comparison that
    // stops at the first byte that differs. Nothing opened is kept or written
    private fun sealedTwinOf(files: SealedFiles, cipher: ContainerCipher, containerUuid: String, key: ContainerKey, bytes: ByteArray): String? {
        val size = sealedSizeOf(bytes.size.toLong())
        for (uuid in files.sealedFileUuids(containerUuid)) {
            val path = files.sealedFileOf(containerUuid, uuid)
            if (files.size(path) != size) continue
            val same = SameBytesSink(bytes)
            val opening = try {
                files.read(path) { source -> cipher.openFile(key, uuid, source, same) }
            } catch (_: NotTheSameBytes) {
                continue
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                continue // a file that cannot be read is no twin: a new copy is made
            }
            if (opening is FileOpening.Opened && same.isWhole) return uuid
        }
        return null
    }

    // Where the pane finds a file of a note: under sealed/ for a note of an encrypted container
    // once its sealed copy is there, the plain copy while the files' job has not sealed it yet
    fun shownPathOf(containerUuid: String?, storedName: String): String? {
        val files = files ?: return null
        if (containerUuid == null) return null
        val sealedFile = files.sealedFile(containerUuid, storedName) ?: return null
        return if (files.exists(sealedFile)) files.shownPath(containerUuid, storedName) else null
    }

    fun isSealedPath(path: String): Boolean = files?.let {
        it.sealedFileShownAt(path) != null || it.sealedPosterShownAt(path) != null
    } == true

    fun shownPosterPathOf(containerUuid: String?, storedName: String): String? {
        val files = files ?: return null
        if (containerUuid == null) return null
        val uuid = uuidPartOf(storedName) ?: return null
        return if (files.exists(files.sealedPosterOf(containerUuid, uuid))) {
            files.shownPosterPath(containerUuid, storedName)
        } else {
            null
        }
    }

    fun hasSealedPosterForShownPath(shownPath: String): Boolean {
        val (containerUuid, storedName) = files?.sealedFileShownAt(shownPath) ?: return false
        return shownPosterPathOf(containerUuid, storedName) != null
    }

    fun hasSealedPoster(containerUuid: String, storedName: String): Boolean =
        shownPosterPathOf(containerUuid, storedName) != null

    fun containerUuidOfShownPath(shownPath: String): String? = files?.sealedFileShownAt(shownPath)?.first

    fun sealedFilePathOf(shownPath: String): String? {
        val files = files ?: return null
        val (containerUuid, storedName) = files.sealedFileShownAt(shownPath) ?: return null
        return files.sealedFile(containerUuid, storedName)?.toString()
    }

    suspend fun deleteOpenedCopy(containerUuid: String, fileUuid: String) {
        val files = files ?: return
        runCatching { files.deleteOpenedCopies(containerUuid, fileUuid) }
    }

    internal fun openedFilePathOf(shownPath: String): okio.Path? {
        val files = files ?: return null
        val (containerUuid, storedName) = files.sealedFileShownAt(shownPath) ?: return null
        return files.openFolder(containerUuid) / storedName
    }

    internal suspend fun sealPlainStreamToSealedFile(
        containerUuid: String,
        fileUuid: String,
        expectedSize: Long?,
        download: suspend (suspend (ByteReadChannel) -> Unit) -> Unit,
    ): Boolean {
        val files = files ?: return false
        val cipher = cipher ?: return false
        val key = mutex.withLock { keys[containerUuid]?.takeIf { containerUuid !in closing && containerUuid !in removing } } ?: return false
        val target = files.sealedFileOf(containerUuid, fileUuid)
        if (files.exists(target)) return true
        val sink = files.openedSink(target)
        var totalPlainBytes = 0L
        return try {
            download { channel ->
                withContext(Dispatchers.Default) {
                    cipher.sealFileSuspend(
                        key = key,
                        fileUuid = fileUuid,
                        from = { buf, off, len ->
                            val n = channel.readAvailable(buf, off, len)
                            when {
                                n > 0 -> {
                                    totalPlainBytes += n
                                    n
                                }
                                n < 0 -> {
                                    channel.closedCause?.let { throw it }
                                    -1
                                }
                                else -> 0
                            }
                        },
                        to = sink,
                    )
                }
            }
            if (expectedSize != null && totalPlainBytes != expectedSize) {
                AppDiagnostics.recordError(
                    tag = "drive",
                    event = "migrate_plain_to_sealed_size_mismatch",
                    details = "expected=$expectedSize actual=$totalPlainBytes",
                )
                sink.discard()
                false
            } else {
                sink.putInPlace()
                true
            }
        } catch (cancelled: CancellationException) {
            sink.discard()
            throw cancelled
        } catch (failed: Exception) {
            sink.discard()
            if (failed is DriveException.Offline || failed is DriveException.Unauthorized) throw failed
            AppDiagnostics.recordError(
                tag = "drive",
                event = "migrate_plain_to_sealed_failed",
                details = "expected=$expectedSize",
                throwable = failed,
            )
            false
        }
    }

    internal suspend fun migratePlainPosterAndCleanTemp(containerUuid: String, storedName: String) {
        val files = files ?: return
        val uuid = uuidPartOf(storedName) ?: return
        val plainPoster = files.plainPosterFile(storedName)
        if (files.exists(plainPoster)) {
            if (!files.exists(files.sealedPosterOf(containerUuid, uuid))) {
                val rawBytes = runCatching { files.readBytes(plainPoster) }.getOrNull()
                if (rawBytes != null && rawBytes.isNotEmpty()) {
                    val marker = com.melanoxy.noteelus.data.services.readPosterMillisMarker(rawBytes)
                    saveSealedPoster(containerUuid, storedName, rawBytes, markDirty = false, posterMillis = marker)
                }
            }
            if (plainCopyMayGo(storedName)) runCatching { files.delete(plainPoster) }
        }
        if (plainCopyMayGo(storedName)) runCatching { files.delete(files.tempMediaFile(storedName)) }
    }

    suspend fun saveSealedPoster(
        containerUuid: String,
        storedName: String,
        jpegBytes: ByteArray,
        markDirty: Boolean = false,
        posterMillis: Long? = null,
    ): String? {
        val files = files ?: return null
        val cipher = cipher ?: return null
        val uuid = uuidPartOf(storedName) ?: return null
        val key = keyOf(containerUuid) ?: return null
        return withContext(Dispatchers.Default) {
            runCatching {
                val payload = if (posterMillis != null) {
                    com.melanoxy.noteelus.data.services.withPosterMillisMarker(jpegBytes, posterMillis)
                } else {
                    jpegBytes
                }
                val sealed = cipher.seal(key, PieceKind.FilePoster, uuid, payload)
                files.writeWhole(files.sealedPosterOf(containerUuid, uuid)) { sink ->
                    sink.write(sealed, 0, sealed.size)
                }
                if (posterMillis != null) {
                    files.rememberPosterMillis(containerUuid, uuid, posterMillis.coerceAtLeast(0L))
                } else {
                    files.forgetPosterMillis(containerUuid, listOf(uuid))
                }
                if (markDirty) {
                    files.markPosterDirty(containerUuid, uuid)
                }
                files.shownPosterPath(containerUuid, storedName)
            }.getOrNull()
        }
    }

    suspend fun sealedPosterMillisOf(containerUuid: String, storedName: String): Long? {
        val files = files ?: return null
        val cipher = cipher ?: return null
        val uuid = uuidPartOf(storedName) ?: return null
        val posterPath = files.sealedPosterOf(containerUuid, uuid)
        if (!files.exists(posterPath)) return null
        val cached = files.posterMillisMapOf(containerUuid)[uuid]
        if (cached != null) return cached.takeIf { it >= 0L }
        val key = keyOf(containerUuid) ?: return null
        return withContext(Dispatchers.Default) {
            runCatching {
                val sealedBytes = files.readBytes(posterPath)
                val opened = (cipher.open(key, PieceKind.FilePoster, uuid, sealedBytes) as? PieceOpening.Opened)?.bytes
                    ?: return@runCatching null
                val marker = com.melanoxy.noteelus.data.services.readPosterMillisMarker(opened)
                files.rememberPosterMillis(containerUuid, uuid, marker ?: -1L)
                marker
            }.getOrNull()
        }
    }

    suspend fun saveSealedPosterForShownPath(shownVideoPath: String, jpegBytes: ByteArray): String? {
        val (containerUuid, storedName) = files?.sealedFileShownAt(shownVideoPath) ?: return null
        return saveSealedPoster(containerUuid, storedName, jpegBytes)
    }

    suspend fun isSealedFilePresent(shownPath: String): Boolean {
        val files = files ?: return false
        val (containerUuid, storedName) = files.sealedFileShownAt(shownPath) ?: return false
        keyOf(containerUuid) ?: return false
        val sealedFile = files.sealedFile(containerUuid, storedName) ?: return false
        return files.exists(sealedFile)
    }

    // ---- THE GALLERY OF « UTILISER D'ANCIENS FICHIERS » (docs/design/files-gallery.md) ----

    // The texts and titles of an open container's live notes (the Corbeille's left out), opened in
    // memory only, for the library of the files (« Fichiers »): id, title, text. null while it is
    // locked or locking, or when the key goes meanwhile: nothing of a locked container is ever
    // listed. A note that does not open is left out
    suspend fun liveNotesOf(container: ContainerEntity): List<Triple<Long, String, String>>? {
        val key = mutex.withLock { keys[container.uuid]?.takeIf { container.uuid !in closing && container.uuid !in removing } } ?: return null
        return try {
            withContext(Dispatchers.Default) {
                dao.notesOfContainer(container.id).filter { it.deletedAt == null && !it.waitsForSeal }
                    .mapNotNull { note -> fullCopy(key, note)?.let { Triple(note.id, it.title, it.content) } }
            }.takeIf { isOpen(container.uuid) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null // the key wiped by a lock meanwhile
        }
    }

    // Trashed notes of an open encrypted container, opened in memory only, so « Fichiers » can
    // distinguish trash-only references from true 0-reference remnants without ever leaking locked
    // containers.
    suspend fun trashedNotesOf(container: ContainerEntity): List<Triple<Long, String, String>>? {
        val key = mutex.withLock { keys[container.uuid]?.takeIf { container.uuid !in closing && container.uuid !in removing } } ?: return null
        return try {
            withContext(Dispatchers.Default) {
                dao.notesOfContainer(container.id).filter { it.deletedAt != null && !it.waitsForSeal }
                    .mapNotNull { note -> fullCopy(key, note)?.let { Triple(note.id, it.title, it.content) } }
            }.takeIf { isOpen(container.uuid) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    // Fast header + final-chunk integrity check for a local sealed file of an open container.
    suspend fun isSealedFileHealthy(containerUuid: String, fileUuid: String): Boolean {
        val files = files ?: return false
        val path = files.sealedFileOf(containerUuid, fileUuid)
        if (!files.exists(path)) return false
        val damaged = damagedFiles.value[containerUuid].orEmpty()
        if (damaged.any { it == fileUuid || uuidPartOf(it) == fileUuid }) return false
        return canOpenSealedFile(containerUuid, fileUuid, path)
    }

    // Returns true if any currently locked encrypted container is still waiting to seal or migrate
    // plain files (so unreferenced remote plain files are never misclassified as plain remnants).
    suspend fun hasLockedWaitingContainers(): Boolean {
        val files = files ?: return true
        val open = stateFlow.value.open
        return dao.encryptedContainers().any { container ->
            container.uuid !in open && (
                files.filesAreLeft(container.uuid) || files.pendingMigrationUuidsOf(container.uuid).isNotEmpty()
            )
        }
    }

    // Deletes a local sealed file remnant of an open container only after verifying that neither
    // live nor trashed notes of that container reference it.
    suspend fun deleteLocalSealedRemnant(
        containerUuid: String,
        fileUuid: String,
        openNoteText: String? = null,
        markGoneForDrive: Boolean = true,
    ): Boolean {
        val files = files ?: return false
        val container = dao.containerByUuid(containerUuid)?.takeIf { it.isEncrypted } ?: return false
        if (!isOpen(containerUuid)) return false
        val live = liveNotesOf(container) ?: return false
        val trashed = trashedNotesOf(container) ?: return false
        val referenced = mutableSetOf<String>()
        live.forEach { uuidsIn(it.third, referenced) }
        trashed.forEach { uuidsIn(it.third, referenced) }
        if (openNoteText != null) uuidsIn(openNoteText, referenced)
        if (fileUuid in referenced) return false
        val sealedPath = files.sealedFileOf(containerUuid, fileUuid)
        val posterPath = files.sealedPosterOf(containerUuid, fileUuid)
        runCatching { files.delete(sealedPath) }
        runCatching { files.delete(posterPath) }
        runCatching { files.deleteOpenedCopies(containerUuid, fileUuid) }
        runCatching { files.forgetOnlineOnly(containerUuid, listOf(fileUuid)) }
        clearDamagedFile(containerUuid, fileUuid)
        if (markGoneForDrive) {
            runCatching { files.markGone(containerUuid, listOf(fileUuid)) }
        }
        return true
    }

    // The sealed files of a container on this device, by uuid: their size on the disk and when they
    // were written. Nothing of them is read
    fun sealedFilesHere(containerUuid: String): Map<String, Pair<Long, Long>> {
        val files = files ?: return emptyMap()
        return files.sealedFileUuids(containerUuid).associateWith { uuid ->
            val path = files.sealedFileOf(containerUuid, uuid)
            (files.size(path) ?: 0L) to (files.modifiedAt(path) ?: 0L)
        }
    }

    // A picture or sealed video poster, opened in memory only once the whole file is checked, for Coil:
    // never a file in clear. null while its container is locked, or when it is damaged
    suspend fun openPicture(path: String): ByteArray? = openPictureWithReason(path).first

    internal suspend fun openPictureWithReason(path: String): Pair<ByteArray?, String> {
        val files = files ?: return null to "no_files"
        val cipher = cipher ?: return null to "no_cipher"
        files.sealedPosterShownAt(path)?.let { (containerUuid, storedName) ->
            val key = keyOf(containerUuid) ?: return null to "poster_container_locked"
            val uuid = uuidPartOf(storedName) ?: return null to "poster_bad_uuid"
            val posterFile = files.sealedPosterOf(containerUuid, uuid)
            if (!files.exists(posterFile)) return null to "poster_missing"
            val result = withContext(Dispatchers.Default) {
                try {
                    val bytes = files.readBytes(posterFile)
                    when (val opened = cipher.open(key, PieceKind.FilePoster, uuid, bytes)) {
                        is PieceOpening.Opened -> opened.bytes to "ok"
                        PieceOpening.Damaged -> null to "poster_damaged(size=${bytes.size})"
                        PieceOpening.NewerFormat -> null to "poster_newer_format"
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    null to "poster_exception:${t::class.simpleName}:${t.message}"
                }
            }
            return if (result.first != null && keyOf(containerUuid) != null) result else (null to if (result.first != null) "locked_during_open" else result.second)
        }
        val (containerUuid, storedName) = files.sealedFileShownAt(path) ?: return null to "bad_shown_path"
        val key = keyOf(containerUuid) ?: return null to "container_locked"
        val sealedFile = files.sealedFile(containerUuid, storedName) ?: return null to "bad_sealed_path"
        if (!files.exists(sealedFile)) return null to "missing_sealed_file"
        val result = withContext(Dispatchers.Default) {
            try {
                when (val opened = files.read(sealedFile) { source -> cipher.openFileInMemory(key, checkNotNull(uuidPartOf(storedName)), source) }) {
                    is PieceOpening.Opened -> opened.bytes to "ok"
                    PieceOpening.Damaged -> {
                        val sz = files.size(sealedFile) ?: -1L
                        val head = runCatching {
                            val buf = ByteArray(8)
                            val n = files.read(sealedFile) { s -> s.read(buf, 0, buf.size) }
                            if (n > 0) buf.copyOf(n).joinToString("") { b ->
                                val v = b.toInt() and 0xFF
                                "0123456789abcdef"[v ushr 4].toString() + "0123456789abcdef"[v and 0xF]
                            } else "empty"
                        }.getOrDefault("err")
                        null to "damaged(size=$sz,head=$head)"
                    }
                    PieceOpening.NewerFormat -> null to "newer_format"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                null to "exception:${t::class.simpleName}:${t.message}"
            }
        }
        return if (result.first != null && keyOf(containerUuid) != null) result else (null to if (result.first != null) "locked_during_open" else result.second)
    }

    internal suspend fun openSealedBytesFromPath(
        containerUuid: String,
        sealedPath: okio.Path,
        storedName: String,
    ): ByteArray? {
        val files = files ?: return null
        val cipher = cipher ?: return null
        val fileUuid = uuidPartOf(storedName) ?: return null
        val key = keyOf(containerUuid) ?: return null
        return withContext(Dispatchers.Default) {
            runCatching {
                files.read(sealedPath) { source -> cipher.openFileInMemory(key, fileUuid, source) }
            }.getOrNull()?.let { (it as? PieceOpening.Opened)?.bytes }
        }?.takeIf { keyOf(containerUuid) != null }
    }

    // Random-access reader for a sealed file, opening one 64 KiB chunk at a time without writing
    // plaintext copies to open/. null while locked/closing, damaged, or unreadable
    suspend fun openSealedFileReader(path: String): SealedFileReader? {
        val files = files ?: return null
        val cipher = cipher ?: return null
        val (containerUuid, storedName) = files.sealedFileShownAt(path) ?: return null
        val key = mutex.withLock { keys[containerUuid]?.takeIf { containerUuid !in closing } } ?: return null
        val sealedFile = files.sealedFile(containerUuid, storedName) ?: return null
        val uuid = uuidPartOf(storedName)
        if (!files.exists(sealedFile)) {
            val onlineOnly = uuid != null && uuid in files.onlineOnlyUuidsOf(containerUuid)
            AppDiagnostics.recordError(
                tag = "vault",
                event = "open_reader_missing",
                details = "ext=${AppDiagnostics.safeExtensionOf(storedName)} onlineOnly=$onlineOnly",
            )
            return null
        }
        if (uuid == null) return null
        val ext = AppDiagnostics.safeExtensionOf(storedName)
        return withContext(Dispatchers.Default) {
            var source: com.melanoxy.noteelus.data.cipher.RandomAccessByteSource? = null
            runCatching {
                source = files.openRandomAccess(sealedFile)
                when (val opening = cipher.openFileReader(key, uuid, checkNotNull(source))) {
                    is FileReaderOpening.Opened -> opening.reader
                    FileReaderOpening.Damaged -> {
                        reportDamagedFile(containerUuid, storedName)
                        AppDiagnostics.recordError(
                            tag = "vault",
                            event = "open_reader_damaged",
                            details = "ext=$ext sealedSize=${files.size(sealedFile)}",
                        )
                        runCatching { source?.close() }
                        null
                    }
                    FileReaderOpening.NewerFormat -> {
                        AppDiagnostics.recordError(
                            tag = "vault",
                            event = "open_reader_newer_format",
                            details = "ext=$ext sealedSize=${files.size(sealedFile)}",
                        )
                        runCatching { source?.close() }
                        null
                    }
                }
            }.getOrElse { error ->
                if (error is CancellationException) throw error
                AppDiagnostics.recordError(
                    tag = "vault",
                    event = "open_reader_exception",
                    details = "ext=$ext sealedSize=${files.size(sealedFile)}",
                    throwable = error,
                )
                runCatching { source?.close() }
                null
            }
        }
    }

    // Random-access chunk reader over an arbitrary encrypted source (e.g. Google Drive Range stream)
    suspend fun openSealedFileReader(
        containerUuid: String,
        storedName: String,
        source: com.melanoxy.noteelus.data.cipher.RandomAccessByteSource,
    ): SealedFileReader? {
        val cipher = cipher ?: run {
            runCatching { source.close() }
            return null
        }
        val uuid = uuidPartOf(storedName) ?: run {
            runCatching { source.close() }
            return null
        }
        val key = mutex.withLock { keys[containerUuid]?.takeIf { containerUuid !in closing } } ?: run {
            runCatching { source.close() }
            return null
        }
        val ext = AppDiagnostics.safeExtensionOf(storedName)
        val sourceSize = runCatching { source.size }.getOrNull()
        return withContext(Dispatchers.Default) {
            runCatching {
                when (val opening = cipher.openFileReader(key, uuid, source)) {
                    is FileReaderOpening.Opened -> opening.reader
                    FileReaderOpening.Damaged -> {
                        reportDamagedFile(containerUuid, storedName)
                        AppDiagnostics.recordError(
                            tag = "vault",
                            event = "open_stream_reader_damaged",
                            details = "ext=$ext sealedSize=$sourceSize",
                        )
                        runCatching { source.close() }
                        null
                    }
                    FileReaderOpening.NewerFormat -> {
                        AppDiagnostics.recordError(
                            tag = "vault",
                            event = "open_stream_reader_newer_format",
                            details = "ext=$ext sealedSize=$sourceSize",
                        )
                        runCatching { source.close() }
                        null
                    }
                }
            }.getOrElse { error ->
                if (error is CancellationException) throw error
                AppDiagnostics.recordError(
                    tag = "vault",
                    event = "open_stream_reader_exception",
                    details = "ext=$ext sealedSize=$sourceSize",
                    throwable = error,
                )
                runCatching { source.close() }
                null
            }
        }
    }

    // A sound, a video or a file for another app, which need a path: opened into open/, which is
    // emptied when its note is left, at the lock, at the app's end and at each launch. The path of
    // the opened copy, the same path for a path that is not a sealed one; null when it does not open
    suspend fun openedCopyOf(path: String): String? {
        val files = files ?: return path
        val (containerUuid, storedName) = files.sealedFileShownAt(path) ?: return path
        val ext = AppDiagnostics.safeExtensionOf(storedName)
        val cipher = cipher ?: return null
        keyOf(containerUuid) ?: return null
        val sealedFile = files.sealedFile(containerUuid, storedName) ?: return null
        if (!files.exists(sealedFile)) {
            AppDiagnostics.recordError(
                tag = "vault",
                event = "opened_copy_missing",
                details = "ext=$ext",
            )
            return null
        }
        val opened = files.openFolder(containerUuid) / storedName
        if (files.exists(opened)) return opened.toString()
        val pathLock = openingGuard.withLock { openingPaths.getOrPut(opened.toString()) { Mutex() } }
        return pathLock.withLock {
            if (files.exists(opened)) return@withLock opened.toString()
            val currentKey = keyOf(containerUuid) ?: return@withLock null
            withContext(Dispatchers.Default) {
                val sink = files.openedSink(opened)
                val opening = runCatching {
                    files.read(sealedFile) { source ->
                        cipher.openFile(currentKey, checkNotNull(uuidPartOf(storedName)), source, sink)
                    }
                }.getOrElse { error ->
                    if (error is CancellationException) throw error
                    AppDiagnostics.recordError(
                        tag = "vault",
                        event = "opened_copy_exception",
                        details = "ext=$ext sealedSize=${files.size(sealedFile)}",
                        throwable = error,
                    )
                    sink.discard()
                    null
                }
                if (opening is FileOpening.Opened && keyOf(containerUuid) != null) {
                    val moveResult = runCatching {
                        opened.parent?.let { files.ensureFolder(it) }
                        sink.putInPlace()
                    }
                    if (moveResult.isSuccess) {
                        if (keyOf(containerUuid) == null) {
                            runCatching { files.delete(opened) }
                            null
                        } else {
                            opened.toString()
                        }
                    } else {
                        AppDiagnostics.recordError(
                            tag = "vault",
                            event = "opened_copy_move_failed",
                            details = "ext=$ext",
                            throwable = moveResult.exceptionOrNull(),
                        )
                        sink.discard()
                        null
                    }
                } else {
                    if (opening == FileOpening.Damaged || opening == FileOpening.NewerFormat) {
                        if (opening == FileOpening.Damaged) reportDamagedFile(containerUuid, storedName)
                        AppDiagnostics.recordError(
                            tag = "vault",
                            event = if (opening == FileOpening.Damaged) "opened_copy_damaged" else "opened_copy_newer_format",
                            details = "ext=$ext sealedSize=${files.size(sealedFile)}",
                        )
                    }
                    sink.discard()
                    null
                }
            }
        }
    }

    // Every opened copy at the app's end: a copy serves only the run it was opened in
    fun emptyOpenFolders() {
        files?.let { runCatching { it.emptyOpenFolders() } }
    }

    // When the open note changes: the copies of the other containers go. Those of the note's own
    // container stay, as its pane may be opening its sounds right now
    suspend fun emptyOpenFoldersBut(noteId: Long?) {
        val files = files ?: return
        val kept = noteId?.let { dao.encryptedContainerOfNote(it)?.uuid }
        runCatching { files.openContainers().filter { it != kept }.forEach { files.deleteFolder(files.openFolder(it)) } }
    }

    // At launch and at the app's end: no opened copy outlives a run, and the sealed files of a
    // container no longer encrypted, or gone for good, go
    // And the journal: an encryption cut between its transaction and its clean-up (the app killed,
    // a reader that kept the checkpoint busy) left the old pages, in clear, in the database's file
    // until some later checkpoint. They go here, before anything else is written
    suspend fun cleanUpFiles() {
        // A merge a kill cut, first: its files are the container's own
        runCatching { finishMerges() }
        val containers = dao.encryptedContainers()
        val encrypted = containers.map { it.uuid }.toSet()
        for (bioUuid in storedBiometricContainers()) {
            if (bioUuid !in encrypted) {
                runCatching { disableSystemUnlock(bioUuid) }
            }
        }
        if (encrypted.isNotEmpty()) runCatching { cleanTheDatabase(vacuum = false) }
        val files = files ?: return
        runCatching { files.emptyOpenFolders() }
        // The api answers of its notes, which the same cut encryption had not deleted yet: nothing
        // reads or writes them once the note is sealed, so nothing else would
        containers.forEach { container -> runCatching { deletePlainLeftovers(container) } }
        encrypted.forEach { uuid -> runCatching { files.deletePlainPartsOf(uuid) } }
        encrypted.forEach { uuid -> runCatching { files.deleteAsidesOf(uuid) } }
        files.sealedContainers().filter { it !in encrypted }.forEach { runCatching { files.deleteFolder(files.sealedFolder(it)) } }
        // What a crossing of the border (lot K4) killed in the middle left in clear
        runCatching { deletePlainTwinsOfSealedFiles() }
    }

    // ---- THE DATABASE'S LEFTOVERS ----

    // The pages the transaction freed are zeroed as it runs (secure_delete). The journal still holds
    // the old pages until a checkpoint, and VACUUM rewrites the file without the free ones, then
    // writes into the journal again. A checkpoint that a reader keeps busy is tried again
    internal suspend fun cleanTheDatabase(vacuum: Boolean) {
        checkpoint()
        if (vacuum) database.useWriterConnection { it.usePrepared("VACUUM") { statement -> statement.step() } }
        checkpoint()
    }

    private suspend fun checkpoint() {
        repeat(20) {
            val busy = database.useWriterConnection { connection ->
                connection.usePrepared("PRAGMA wal_checkpoint(TRUNCATE)") { statement -> if (statement.step()) statement.getLong(0) else 0L }
            }
            if (busy == 0L) return
            delay(50)
        }
    }

    // On the very connection the sealing transaction runs on
    internal suspend fun PooledConnection.requireSecureDelete() {
        val on = usePrepared("PRAGMA secure_delete") { statement -> statement.step() && statement.getLong(0) == 1L }
        check(on) { "secure_delete is off" }
    }

    // ---- OPENING PIECES ----

    // The clean-up of an encrypted container's files at its unlock (docs/design/note-files.md): a
    // sealed file none of its notes names (the Corbeille's included, and the other side of a Drive
    // conflict) goes, here and, through its mark, from Drive. A note or a conflict that does not
    // open stops it: nothing goes. Only its own folder is looked at: a plain copy, whatever its uuid,
    // is the launch's (plainCopyMayGo)
    private suspend fun sweepSealedFiles(container: ContainerEntity, key: ContainerKey) {
        val files = files ?: return
        val here = files.sealedFileUuids(container.uuid)
        val postersHere = files.sealedPosterUuids(container.uuid)
        val onlineOnly = files.onlineOnlyUuidsOf(container.uuid)
        if (here.isEmpty() && postersHere.isEmpty() && onlineOnly.isEmpty()) return
        val named = fileUuidsNamedIn(container, key) ?: return
        val gone = (here + onlineOnly + postersHere) - named
        if (gone.isNotEmpty()) {
            files.markGone(container.uuid, gone)
            for (uuid in gone) {
                runCatching { files.delete(files.sealedFileOf(container.uuid, uuid)) }
                runCatching { files.delete(files.sealedPosterOf(container.uuid, uuid)) }
            }
            files.forgetOnlineOnly(container.uuid, gone)
            files.forgetPendingMigration(container.uuid, gone)
            files.forgetSyncedPosterDriveIds(container.uuid, gone)
            files.forgetDirtyPosters(container.uuid, gone)
            files.forgetPosterMillis(container.uuid, gone)
        }
    }

    // Every uuid the texts of an encrypted container hold: its notes (the Corbeille's and those
    // kept aside in clear included) and the other side of its Drive conflicts. null when one of
    // them does not open: nothing can then be said of its files
    private suspend fun fileUuidsNamedIn(container: ContainerEntity, key: ContainerKey): Set<String>? {
        val named = mutableSetOf<String>()
        for (note in dao.notesOfContainer(container.id)) {
            val text = if (note.sealedHead == null) note.content else fullCopy(key, note)?.content ?: return null
            uuidsIn(text, named)
        }
        val accountKey = dao.accountKeyOfContainer(container.id).orEmpty()
        for (conflict in dao.sealedConflicts(accountKey).filter { it.containerUuid == container.uuid }) {
            if (conflict.theirBody.isEmpty()) continue
            val theirs = open(key, PieceKind.NoteBody, conflict.noteUuid, conflict.theirBody)?.let(::textOf) ?: return null
            uuidsIn(theirs, named)
        }
        return named
    }

    // For Google Drive's pass, before it takes from Drive a sealed file the unlock's clean-up
    // deleted here: what the container's texts name now, the editor's text and its Annuler steps
    // with them. null while it is locked (only its key can tell) or when a text does not open
    internal suspend fun fileUuidsNamedNowIn(containerUuid: String): Set<String>? {
        val container = dao.containerByUuid(containerUuid)?.takeIf { it.isEncrypted } ?: return null
        val key = keyOf(containerUuid) ?: return null
        val named = fileUuidsNamedIn(container, key)?.toMutableSet() ?: return null
        session?.editorStateFlow?.value?.let { open ->
            uuidsIn(open.textFieldValue.text, named)
            open.undoHistory.undoSteps.forEach { uuidsIn(it.text, named) }
            open.undoHistory.redoSteps.forEach { uuidsIn(it.text, named) }
        }
        return named
    }

    private class CachedHead(
        val bytes: ByteArray,
        val title: String?,
        val created: Long,
        val edited: Long,
        val mediaStorage: String = MEDIA_STORAGE_LOCAL,
        val icon: String? = null,
        val iconColor: String? = null,
    )

    internal fun seal(key: ContainerKey, kind: PieceKind, uuid: String, plain: ByteArray): ByteArray =
        checkNotNull(cipher) { "no cipher on this system" }.seal(key, kind, uuid, plain)

    internal fun open(key: ContainerKey, kind: PieceKind, uuid: String, sealed: ByteArray): ByteArray? =
        (checkNotNull(cipher) { "no cipher on this system" }.open(key, kind, uuid, sealed) as? PieceOpening.Opened)?.bytes

    internal fun openNoteHead(key: ContainerKey, note: NoteEntity): NoteHead? =
        note.sealedHead?.let { open(key, PieceKind.NoteHead, note.uuid, it) }?.let(::noteHeadOf)

    internal fun openFolderHead(key: ContainerKey, folder: FolderEntity): FolderHead? =
        folder.sealedHead?.let { open(key, PieceKind.FolderHead, folder.uuid, it) }?.let(::folderHeadOf)

    /**
     * Seals a semantic index payload for an unlocked, non-Keychain encrypted container.
     * Returns null if cipher is unavailable, container is not encrypted/is Keychain, or is locked.
     */
    suspend fun sealSemanticPiece(containerUuid: String, itemUuid: String, plain: ByteArray): ByteArray? {
        val cipher = cipher ?: return null
        val container = dao.containerByUuid(containerUuid)?.takeIf { it.isEncrypted && !it.isKeychain } ?: return null
        val key = keyOf(container.uuid) ?: return null
        return runCatching { cipher.seal(key, PieceKind.SemanticIndex, itemUuid, plain) }.getOrNull()
    }

    /**
     * Opens a sealed semantic index payload in RAM for an unlocked, non-Keychain encrypted container.
     * Returns null if locked, Keychain, damaged, or cipher unavailable.
     */
    suspend fun openSemanticPiece(containerUuid: String, itemUuid: String, sealed: ByteArray): ByteArray? {
        val cipher = cipher ?: return null
        val container = dao.containerByUuid(containerUuid)?.takeIf { it.isEncrypted && !it.isKeychain } ?: return null
        val key = keyOf(container.uuid) ?: return null
        return runCatching {
            (cipher.open(key, PieceKind.SemanticIndex, itemUuid, sealed) as? PieceOpening.Opened)?.bytes
        }.getOrNull()
    }

    // Inside the mutex. A head opened once is kept while its bytes stay the same: the tree is read
    // again at every save of any note
    private fun cachedHead(
        key: ContainerKey,
        cacheKey: String,
        bytes: ByteArray,
        opener: () -> NoteHead?,
    ): CachedHead {
        heads[cacheKey]?.takeIf { it.bytes.contentEquals(bytes) }?.let { return it }
        val opened = opener()
        val cached = CachedHead(
            bytes = bytes,
            title = opened?.title,
            created = opened?.created ?: 0,
            edited = opened?.edited ?: 0,
            mediaStorage = opened?.mediaStorage ?: MEDIA_STORAGE_LOCAL,
            icon = opened?.icon,
            iconColor = opened?.iconColor,
        )
        heads[cacheKey] = cached
        return cached
    }

    private fun markDamaged(uuid: String, isDamaged: Boolean) {
        if ((uuid in damagedFlow.value) != isDamaged) damagedFlow.update { if (isDamaged) it + uuid else it - uuid }
    }

    // A sealed note with its head opened, its text not: a row of the explorer. A head that does not
    // open shows with no title, marked damaged
    private fun headCopy(key: ContainerKey, note: NoteEntity): NoteEntity {
        val bytes = note.sealedHead ?: return note
        val head = cachedHead(key, "${key.containerUuid}/n/${note.uuid}", bytes) {
            openNoteHead(key, note)
        }
        markDamaged(note.uuid, head.title == null)
        return note.copy(
            title = head.title ?: "",
            creationInstant = Instant.fromEpochMilliseconds(head.created),
            updatedInstant = Instant.fromEpochMilliseconds(head.edited),
            mediaStorage = head.mediaStorage,
            icon = head.icon,
            iconColor = head.iconColor,
            sealedHead = null,
            sealedBody = HEAD_ONLY,
        )
    }

    // A sealed note opened whole, null when its head or its text does not open
    internal fun fullCopy(key: ContainerKey, note: NoteEntity): NoteEntity? {
        val head = openNoteHead(key, note) ?: return null
        val text = note.sealedBody?.let { open(key, PieceKind.NoteBody, note.uuid, it) }?.let(::textOf) ?: return null
        return note.copy(
            title = head.title,
            content = text,
            creationInstant = Instant.fromEpochMilliseconds(head.created),
            updatedInstant = Instant.fromEpochMilliseconds(head.edited),
            mediaStorage = head.mediaStorage,
            icon = head.icon,
            iconColor = head.iconColor,
            sealedHead = null,
            sealedBody = null,
        )
    }

    internal data class SealedNoteMediaEntry(
        val mode: com.melanoxy.noteelus.data.local.domain.model.NoteMediaStorage,
        val names: Set<String>,
        val deleted: Boolean,
    )

    // For an open encrypted container: returns per-note storage mode and attachment names,
    // or null if locked or any note fails to open. Used by DriveAttachments to respect per-note storage.
    internal suspend fun sealedMediaStorageEntries(containerUuid: String): List<SealedNoteMediaEntry>? {
        val container = dao.containerByUuid(containerUuid)?.takeIf { it.isEncrypted } ?: return null
        val key = keyOf(container.uuid) ?: return null
        val notes = dao.notesOfContainer(container.id).filter { !it.waitsForSeal }
        val entries = ArrayList<SealedNoteMediaEntry>(notes.size)
        val modeByNoteId = mutableMapOf<Long, com.melanoxy.noteelus.data.local.domain.model.NoteMediaStorage>()
        for (row in notes) {
            val opened = fullCopy(key, row) ?: return null
            val mode = com.melanoxy.noteelus.data.local.domain.model.noteMediaStorageOf(opened.mediaStorage)
            modeByNoteId[row.id] = mode
            val names = attachmentNamesOf(opened.content)
            if (names.isNotEmpty()) {
                entries += SealedNoteMediaEntry(
                    mode = mode,
                    names = names,
                    deleted = row.deletedAt != null,
                )
            }
        }
        session?.editorStateFlow?.value?.let { open ->
            val inContainer = when {
                open.containerId == container.id -> true
                open.folderId != null -> dao.folder(open.folderId)?.containerId == container.id
                else -> false
            }
            if (inContainer) {
                val liveNames = attachmentNamesOf(open.textFieldValue.text)
                if (liveNames.isNotEmpty()) {
                    entries += SealedNoteMediaEntry(
                        mode = open.noteId?.let { modeByNoteId[it] } ?: com.melanoxy.noteelus.data.local.domain.model.NoteMediaStorage.LOCAL,
                        names = liveNames,
                        deleted = false,
                    )
                }
            }
        }
        return entries
    }

    // Fast head-only check used on unlock to see whether Drive file eviction/poster rules may apply.
    internal suspend fun hasNonLocalMediaNotes(containerUuid: String): Boolean {
        val container = dao.containerByUuid(containerUuid)?.takeIf { it.isEncrypted } ?: return false
        val key = keyOf(container.uuid) ?: return false
        val notes = dao.notesOfContainer(container.id).filter { !it.waitsForSeal && it.deletedAt == null }
        if (notes.isEmpty()) return false
        return mutex.withLock {
            notes.any { row ->
                val storage = if (row.sealedHead != null) headCopy(key, row).mediaStorage else row.mediaStorage
                com.melanoxy.noteelus.data.local.domain.model.noteMediaStorageOf(storage) !=
                    com.melanoxy.noteelus.data.local.domain.model.NoteMediaStorage.LOCAL
            }
        }
    }

    private fun folderCopy(key: ContainerKey, folder: FolderEntity): FolderEntity {
        val bytes = folder.sealedHead ?: return folder
        val head = cachedHead(key, "${key.containerUuid}/f/${folder.uuid}", bytes) {
            openFolderHead(key, folder)?.let { NoteHead(it.name, it.created, it.edited) }
        }
        markDamaged(folder.uuid, head.title == null)
        return folder.copy(
            name = head.title ?: "",
            creationInstant = Instant.fromEpochMilliseconds(head.created),
            updatedInstant = Instant.fromEpochMilliseconds(head.edited),
            sealedHead = null,
        )
    }

    internal fun placeOf(note: NoteEntity): NotePlace =
        note.folderId?.let { NotePlace.Folder(it) } ?: NotePlace.Container(checkNotNull(note.containerId))

    // The whole of a container's rows, opened: for the tests' marker search and the self-test only
    internal suspend fun openedRowsOf(containerId: Long): Pair<List<FolderEntity>, List<NoteEntity>>? {
        val container = dao.container(containerId)?.takeIf { it.isEncrypted } ?: return null
        val key = keyOf(container.uuid) ?: return null
        val folders = dao.foldersOfContainer(containerId)
        val notes = dao.notesOfContainer(containerId)
        return folders.mapNotNull { folder -> openFolderHead(key, folder)?.let { folder.copy(name = it.name, sealedHead = null) } } to
            notes.mapNotNull { fullCopy(key, it) }
    }

    // ---- KEYCHAIN CONTAINERS ("TROUSSEAU") ----

    suspend fun keychainContainers(): List<ContainerEntity> = dao.keychainContainers()

    fun keychainContainersFlow() = dao.keychainContainersFlow()

    suspend fun isKeychainNote(noteId: Long): Boolean = dao.encryptedContainerOfNote(noteId)?.isKeychain == true

    suspend fun prepareKeychainCreation(
        name: String,
        color: ContainerColor,
        spaceId: Long?,
        password: CharArray,
    ): KeychainPreparation = withContext(NonCancellable) {
        val cipher = cipher ?: return@withContext KeychainPreparation.Refused(VaultAnswer.Unavailable)
        val uuid = Uuid.random().toString()
        val made = withContext(Dispatchers.Default) { cipher.newKeySuspend(uuid, password, now()) }
        KeychainPreparation.Prepared(PreparedKeychainCreation(name, color, spaceId, uuid, made))
    }

    suspend fun prepareKeychainCreationWithPasswordAndSystem(
        name: String,
        color: ContainerColor,
        spaceId: Long?,
        password: CharArray,
        reason: String,
    ): SystemKeychainPreparation = withContext(NonCancellable) {
        val cipher = cipher ?: return@withContext SystemKeychainPreparation.Refused(VaultAnswer.Unavailable)
        if (systemKind() == null) return@withContext SystemKeychainPreparation.NotVerified(SystemAnswer.Unavailable)
        val verification = systemUnlock.verify(reason)
        if (verification != SystemAnswer.Verified) return@withContext SystemKeychainPreparation.NotVerified(verification)
        val uuid = Uuid.random().toString()
        val made = withContext(Dispatchers.Default) { cipher.newKeySuspend(uuid, password, now()) }
        SystemKeychainPreparation.Prepared(
            PreparedKeychainCreation(name, color, spaceId, uuid, made, saveBiometric = true)
        )
    }

    suspend fun commitKeychainCreation(prepared: PreparedKeychainCreation): KeychainCreation {
        if (!prepared.handOver()) return KeychainCreation.Refused(VaultAnswer.NotThere)
        val made = prepared.made
        return withContext(NonCancellable) {
            turns.withLock {
                val nowMillis = now()
                val nowInstant = Instant.fromEpochMilliseconds(nowMillis)
                val containerId = try {
                    database.withWriteTransaction<Long> {
                        this.requireSecureDelete()
                        val driveDao = database.driveDao()
                        val insertedId = driveDao.insertContainer(
                            ContainerEntity(
                                name = prepared.name,
                                color = prepared.color,
                                uuid = prepared.uuid,
                                creationInstant = nowInstant,
                                updatedInstant = nowInstant,
                                position = driveDao.nextContainerPosition(prepared.spaceId),
                                isEncrypted = true,
                                isKeychain = true,
                                spaceId = prepared.spaceId,
                            )
                        )
                        dao.upsertKey(ContainerKeyEntity(prepared.uuid, made.keyFile))
                        insertedId
                    }
                } catch (failure: Throwable) {
                    made.key.wipe()
                    made.recoveryKey.wipe()
                    throw failure
                }
                mutex.withLock {
                    keys[prepared.uuid] = made.key
                    openedAt[prepared.uuid] = nowMillis
                }
                stateFlow.update { it.copy(open = it.open + prepared.uuid) }
                if (prepared.saveBiometric) {
                    saveBiometricKey(prepared.uuid, made.key)
                }
                changed()
                KeychainCreation.Created(containerId, made.recoveryKey)
            }
        }
    }

    // Returns all live decrypted entries inside an unlocked keychain container (null if locked or missing).
    suspend fun openKeychainNotes(containerId: Long): List<NoteEntity>? {
        val container = dao.container(containerId)?.takeIf { it.isEncrypted && it.isKeychain && it.deletedAt == null } ?: return null
        val key = keyOf(container.uuid) ?: return null
        return dao.notesOfContainer(containerId)
            .filter { it.deletedAt == null && !it.waitsForSeal }
            .mapNotNull { fullCopy(key, it) }
    }

    suspend fun openKeychainNote(noteId: Long): Pair<ContainerEntity, NoteEntity>? {
        val container = dao.encryptedContainerOfNote(noteId)?.takeIf { it.isKeychain && it.deletedAt == null } ?: return null
        val key = keyOf(container.uuid) ?: return null
        val row = dao.note(noteId)?.takeIf { it.deletedAt == null && !it.waitsForSeal } ?: return null
        val opened = fullCopy(key, row) ?: return null
        return container to opened
    }

    // Creates or updates a sealed keychain entry inside an unlocked keychain container.
    suspend fun saveKeychainEntry(
        containerId: Long,
        folderId: Long?,
        existingNoteId: Long?,
        title: String,
        content: String,
    ): Long? = turns.withLock {
        val container = dao.container(containerId)?.takeIf { it.isEncrypted && it.isKeychain && it.deletedAt == null } ?: return@withLock null
        val key = keyOf(container.uuid) ?: return@withLock null
        val nowMillis = now()
        val nowInstant = Instant.fromEpochMilliseconds(nowMillis)
        if (existingNoteId == null) {
            val row = NoteEntity(
                folderId = folderId,
                containerId = if (folderId == null) containerId else null,
                title = title,
                content = content,
                creationInstant = nowInstant,
                updatedInstant = nowInstant,
            )
            return@withLock noteDao.insertLast(sealedRow(key, row)).also { changed() }
        }
        val existingContainer = dao.encryptedContainerOfNote(existingNoteId) ?: return@withLock null
        if (existingContainer.id != containerId) return@withLock null
        val row = dao.note(existingNoteId)?.takeIf { it.deletedAt == null } ?: return@withLock null
        val existingHead = openNoteHead(key, row) ?: return@withLock null
        val newHead = NoteHead(
            title = title,
            created = existingHead.created,
            edited = nowMillis,
            mediaStorage = existingHead.mediaStorage,
            icon = existingHead.icon,
            iconColor = existingHead.iconColor,
        )
        dao.writeSealedText(
            existingNoteId,
            seal(key, PieceKind.NoteHead, row.uuid, newHead.bytes()),
            seal(key, PieceKind.NoteBody, row.uuid, content.encodeToByteArray()),
        )
        changed()
        existingNoteId
    }
}

// What the lock reads and empties of the system's clipboard: its text, where the system lets the
// app read it. Android does not while the app is in the background
interface SystemClipboard {
    fun text(): String?
    fun clear()

    // The recovery key's Copier (lot K3), marked as sensitive where the system hides such a text
    // from its own preview of what was copied (Android 13 and later)
    fun copy(text: String)

    // Copies a keychain secret with platform-concealed / transient markers when supported
    fun copySensitive(text: String) = copy(text)

    // Read only by the app in front (Android 10 and later): text() is then null in the background,
    // whatever the clipboard holds. Elsewhere null means it holds no text
    val isReadOnlyInFront: Boolean get() = false

    // What the lock compares: the text, but only when it was copied at or after that moment, where
    // the system tells when (Android, without announcing it). Older, it cannot hold anything of a
    // container opened since, and is not read at all: on Android 12 and later every read of a text
    // another app copied shows « Noteelus a collé depuis le presse-papiers »
    fun textCopiedSince(millis: Long): String? = text()
}
