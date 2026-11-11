package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.local.dao.DriveDao
import com.melanoxy.noteelus.data.local.domain.entities.drive.DriveConflictEntity
import com.melanoxy.noteelus.data.repository.noteRepository.NoteEditorSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

// Google Drive sync as the screens see it. Every sync and every choice runs off the main thread,
// one at a time
class DriveSyncService(
    private val auth: DriveAuth,
    drive: DriveClient,
    private val dao: DriveDao,
    session: NoteEditorSession,
    private val scope: CoroutineScope, // as long as the app lives
    private val context: CoroutineContext = Dispatchers.Default,
    private val clock: Clock = Clock.System,
    private val afterAnEdit: Duration = 5.seconds, // shorter only in tests
    private val every: Duration = 5.minutes,
    // True while no account may sync, as the lock's wait for the account that resets its password:
    // another one that signs in there must not get the notes in the moment before it is signed out
    private val isHeld: () -> Boolean = { false },
) : DriveSync {

    private val engine = DriveSyncEngine(drive, dao, session, clock)
    private val oneAtATime = Mutex()
    private var started = false

    // The last failure no sync expected, for the tests: the state alone says nothing of it
    internal var lastUnexpected: Exception? = null

    private val stateFlow = MutableStateFlow<DriveSyncState>(DriveSyncState.Off)
    override val state: StateFlow<DriveSyncState> = stateFlow.asStateFlow()

    override val conflicts: Flow<List<DriveConflict>> = dao.conflictsFlow().map { conflicts ->
        conflicts.map { it.toDriveConflict(dao.note(it.noteUuid)?.id) }
    }

    override val folderId: Flow<String?> = dao.rootFolderIdFlow()

    @OptIn(FlowPreview::class)
    override fun start() {
        if (started) return // the app's screen can be made again, Android's on a rotation
        started = true
        scope.launch(context) {
            launch { auth.account.collect { syncNow() } }
            launch { dao.changes().drop(1).debounce(afterAnEdit).collect { syncNow() } }
            launch {
                while (true) {
                    delay(every)
                    syncNow()
                }
            }
        }
    }

    override suspend fun syncNow() {
        withContext(context) {
            oneAtATime.withLock {
                if (isHeld()) return@withLock
                val account = auth.account.value
                if (account !is DriveAccount.SignedIn) {
                    stateFlow.value = if (account is DriveAccount.MustReconnect) DriveSyncState.Error(DriveSyncError.MustReconnect) else DriveSyncState.Off
                    return@withLock
                }
                stateFlow.value = DriveSyncState.Syncing
                stateFlow.value = try {
                    engine.syncOnce()
                    DriveSyncState.Synced(clock.now())
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: DriveException.Offline) {
                    DriveSyncState.Offline
                } catch (_: DriveException.Unauthorized) {
                    DriveSyncState.Error(DriveSyncError.MustReconnect)
                } catch (refused: DriveException.Http) {
                    DriveSyncState.Error(if (refused.isRateLimit) DriveSyncError.RateLimited else DriveSyncError.Drive)
                } catch (unexpected: Exception) {
                    // Never shown or logged: its message can hold a note's text. The next sync starts over
                    lastUnexpected = unexpected
                    DriveSyncState.Error(DriveSyncError.Unexpected)
                }
            }
        }
    }

    override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {
        withContext(context) {
            oneAtATime.withLock { engine.resolve(conflict.noteUuid, choice) }
        }
        syncNow()
    }
}

private fun DriveConflictEntity.toDriveConflict(noteId: Long?) = DriveConflict(
    noteUuid = noteUuid,
    noteId = noteId,
    thisDevice = ConflictSide(localTitle, localText, localDeleted, Instant.fromEpochMilliseconds(localMillis)),
    drive = ConflictSide(driveTitle, driveText, driveDeleted, driveMillis?.let(Instant::fromEpochMilliseconds)),
    driveDeletedForGood = driveFileId == null && driveMillis == null,
    mergingByHand = mergingByHand,
)
