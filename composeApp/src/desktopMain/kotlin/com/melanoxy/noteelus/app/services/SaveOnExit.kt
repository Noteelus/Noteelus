package com.melanoxy.noteelus.app.services

import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.NoteeManager
import com.melanoxy.noteelus.core.platform.letGoOfSounds
import com.melanoxy.noteelus.core.platform.letGoOfVideos
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncProgress
import com.melanoxy.noteelus.data.drive.DriveSyncStage
import com.melanoxy.noteelus.data.drive.SharedDriveService
import com.melanoxy.noteelus.data.lan.LanSpaceService
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.data.notes.services.keptLayout
import com.melanoxy.noteelus.data.notes.services.saveOpenNote
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.mp.KoinPlatform
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.Volatile

data class ExitSyncStatus(
    val remainingSeconds: Int,
    val progress: DriveSyncProgress?,
)

// The open note on the way out, then the window's layout. The red button saves before the window
// goes. Cmd+Q and the Dock's Quit end the JVM with System.exit, a kill with SIGTERM: they skip the
// window and the shutdown hook saves for them. The JVM runs the hook after the red button too, so
// only the first save runs: a second one would find nothing new, or on a stuck disk add its own
// 2 s to the exit
class SaveOnExit(
    // Before Koin has started there is no note to save
    private val noteEditorSession: () -> NoteEditorSession? = {
        KoinPlatform.getKoinOrNull()?.get<NoteRepository>()?.noteEditorSession
    },
    // Each change of the layout is written at once, but a window that has just moved waits to rest
    private val saveLayout: () -> Unit = {
        val koin = KoinPlatform.getKoinOrNull()
        val preferences = koin?.getOrNull<UserPreferencesRepository>()
        val noteeManager = koin?.getOrNull<NoteeManager>()
        val activeSpaceId = koin?.getOrNull<NoteRepository>()?.activeSpaceIdFlow?.value
        if (preferences != null && activeSpaceId != null && preferences.activeSpaceIdFlow.value != activeSpaceId) {
            runBlocking { withTimeoutOrNull(LAYOUT_SAVE_TIMEOUT_MILLIS) { preferences.setActiveSpaceId(activeSpaceId) } }
        }
        if (preferences != null && noteeManager != null) saveLayoutNow(preferences, noteeManager)
    },
    // What was just edited goes to Drive before the process ends, unless nothing changed here
    private val driveSync: () -> DriveSync? = {
        KoinPlatform.getKoinOrNull()?.getOrNull<DriveSync>()
    },
    // The files of encrypted containers opened for a player or another app: none outlives the run
    private val emptyOpenedCopies: () -> Unit = {
        KoinPlatform.getKoinOrNull()?.getOrNull<ContainerVault>()?.emptyOpenFolders()
    },
    // Shared Drive links & read-write contributions
    private val sharedDriveFlush: () -> (suspend () -> Unit)? = {
        KoinPlatform.getKoinOrNull()?.getOrNull<SharedDriveService>()?.let { it::flushForExit }
    },
    // Real-time LAN rooms: pending remote DB persists, throttled edits, and active attachment transfers
    private val lanSpaceFlush: () -> (suspend () -> Unit)? = {
        KoinPlatform.getKoinOrNull()?.getOrNull<LanSpaceService>()?.let { it::flushForExit }
    },
    // Stop and release any active audio/video playback immediately when quitting
    private val stopPlayback: () -> Unit = {
        stopDesktopPlayback()
        KoinPlatform.getKoinOrNull()?.getOrNull<com.melanoxy.noteelus.feature.comic.ComicLanLibraryManager>()?.shutdown()
    },
) {

    internal var dialogDelayMillis: Long = EXIT_SYNC_DIALOG_DELAY_MILLIS
    internal var windowCloseSyncTimeoutMillis: Long = DRIVE_SYNC_ON_WINDOW_CLOSE_TIMEOUT_MILLIS
    private val waitingForDrive = MutableStateFlow(false)
    val isWaitingForDrive: StateFlow<Boolean> = waitingForDrive.asStateFlow()
    private val exitSyncStatusFlow = MutableStateFlow<ExitSyncStatus?>(null)
    val exitSyncStatus: StateFlow<ExitSyncStatus?> = exitSyncStatusFlow.asStateFlow()

    private val stateLock = Any()
    @Volatile
    private var finished = false
    @Volatile
    private var closingWindow = false
    private var closeAttempt = 0
    private var activeFlushJob: Job? = null
    private var exitStatusJob: Job? = null
    private var exitWaitJob: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun saveLocalNow(): Boolean {
        val noteSaved = noteEditorSession()?.let { saveOpenNote(it) } != false
        saveLayout()
        return noteSaved
    }

    private val emptied = lazy {
        runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<com.melanoxy.noteelus.data.keychain.SecureClipboardController>()?.clearPendingIfMatches() }
        runCatching { emptyOpenedCopies() }
        runCatching { runBlocking { KoinPlatform.getKoinOrNull()?.getOrNull<FileStorageManager>()?.clearTempFiles() } }
    }

    private val saved = lazy {
        if (!finished) {
            val noteSaved = saveLocalNow()
            if (noteSaved && !finished) {
                flushSyncsForShutdownHook(driveSync(), sharedDriveFlush(), lanSpaceFlush())
            }
            finish()
        }
    }

    val shutdownHook = Thread { save() }

    // Called when the window closes or Cmd+Q is pressed. If Drive/Shared/LAN finish within
    // dialogDelayMillis (or have nothing to send), exits at once; otherwise shows the dialog
    // while sync finishes in the background
    fun closeWindow(exitApplication: () -> Unit) {
        val attempt = synchronized(stateLock) {
            if (closingWindow || finished) return
            closingWindow = true
            ++closeAttempt
        }
        runCatching { stopPlayback() }
        val noteSaved = saveLocalNow()
        val sync = if (noteSaved && !finished) driveSync() else null
        val sharedFlush = if (noteSaved && !finished) sharedDriveFlush() else null
        val lanFlush = if (noteSaved && !finished) lanSpaceFlush() else null
        if (sync == null && sharedFlush == null && lanFlush == null) {
            if (tryMarkFinished(attempt)) exitApplication()
            return
        }
        val drivePending = AtomicBoolean(sync != null)
        val sharedPending = AtomicBoolean(sharedFlush != null)
        val lanPending = AtomicBoolean(lanFlush != null)
        val flushJob = scope.async {
            withTimeoutOrNull(windowCloseSyncTimeoutMillis) {
                coroutineScope {
                    if (sync != null) {
                        launch {
                            try {
                                sync.flushForExit()
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                            } finally {
                                drivePending.set(false)
                            }
                        }
                    }
                    if (sharedFlush != null) {
                        launch {
                            try {
                                sharedFlush()
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                            } finally {
                                sharedPending.set(false)
                            }
                        }
                    }
                    if (lanFlush != null) {
                        launch {
                            try {
                                lanFlush()
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                            } finally {
                                lanPending.set(false)
                            }
                        }
                    }
                }
            }
        }
        synchronized(stateLock) { activeFlushJob = flushJob }
        val finishedFast = runBlocking {
            withTimeoutOrNull(dialogDelayMillis) {
                flushJob.await()
                true
            } != null
        }
        if (finishedFast) {
            if (tryMarkFinished(attempt)) exitApplication()
        } else {
            val deadlineMillis = System.currentTimeMillis() + windowCloseSyncTimeoutMillis
            fun currentStatus(): ExitSyncStatus {
                val remaining = kotlin.math.ceil((deadlineMillis - System.currentTimeMillis()) / 1000.0)
                    .toInt()
                    .coerceAtLeast(0)
                val progress = when {
                    drivePending.get() -> sync?.syncProgress?.value
                    sharedPending.get() -> DriveSyncProgress(DriveSyncStage.SharedLinks)
                    lanPending.get() -> DriveSyncProgress(DriveSyncStage.Lan)
                    else -> sync?.syncProgress?.value
                }
                return ExitSyncStatus(remainingSeconds = remaining, progress = progress)
            }
            val statusToShow = synchronized(stateLock) {
                if (!closingWindow || finished || closeAttempt != attempt) return
                currentStatus()
            }
            exitSyncStatusFlow.value = statusToShow
            waitingForDrive.value = true
            val statusJob = scope.launch {
                while (synchronized(stateLock) { closingWindow && closeAttempt == attempt && !finished }) {
                    exitSyncStatusFlow.value = currentStatus()
                    delay(250L)
                }
            }
            val waitJob = scope.launch {
                try {
                    flushJob.await()
                } catch (_: CancellationException) {
                    return@launch
                }
                if (tryMarkFinished(attempt)) exitApplication()
            }
            val keep = synchronized(stateLock) {
                if (closingWindow && closeAttempt == attempt && !finished) {
                    exitStatusJob = statusJob
                    exitWaitJob = waitJob
                    true
                } else {
                    false
                }
            }
            if (!keep) {
                statusJob.cancel()
                waitJob.cancel()
            }
        }
    }

    // « Annuler »: aborts closing so the user can keep working while any in-flight Drive flush finishes quietly
    fun cancelClose() {
        val jobs = synchronized(stateLock) {
            if (finished || !closingWindow) return
            closingWindow = false
            closeAttempt++
            val status = exitStatusJob
            val wait = exitWaitJob
            exitStatusJob = null
            exitWaitJob = null
            activeFlushJob = null
            status to wait
        }
        clearWaitOverlay(jobs.first, jobs.second)
    }

    // « Quitter sans attendre »: the open note is saved on this device already, the app exits now
    fun quitWithoutWaiting(exitApplication: () -> Unit) {
        val jobs = synchronized(stateLock) {
            if (finished) return
            finished = true
            closingWindow = false
            val flush = activeFlushJob
            val status = exitStatusJob
            val wait = exitWaitJob
            activeFlushJob = null
            exitStatusJob = null
            exitWaitJob = null
            Triple(flush, status, wait)
        }
        jobs.first?.cancel()
        runCatching { stopPlayback() }
        clearWaitOverlay(jobs.second, jobs.third)
        emptied.value
        exitApplication()
    }

    private fun tryMarkFinished(attempt: Int): Boolean {
        val jobs = synchronized(stateLock) {
            if (finished || !closingWindow || closeAttempt != attempt) return false
            finished = true
            closingWindow = false
            val status = exitStatusJob
            val wait = exitWaitJob
            activeFlushJob = null
            exitStatusJob = null
            exitWaitJob = null
            status to wait
        }
        runCatching { stopPlayback() }
        clearWaitOverlay(jobs.first, jobs.second)
        emptied.value
        return true
    }

    private fun finish() {
        val jobs = synchronized(stateLock) {
            finished = true
            closingWindow = false
            val status = exitStatusJob
            val wait = exitWaitJob
            activeFlushJob = null
            exitStatusJob = null
            exitWaitJob = null
            status to wait
        }
        runCatching { stopPlayback() }
        clearWaitOverlay(jobs.first, jobs.second)
        emptied.value
    }

    private fun clearWaitOverlay(statusJob: Job?, waitJob: Job?) {
        statusJob?.cancel()
        waitJob?.cancel()
        exitSyncStatusFlow.value = null
        waitingForDrive.value = false
    }

    fun save() {
        runCatching { stopPlayback() }
        saved.value
    }
}

private fun stopDesktopPlayback() {
    KoinPlatform.getKoinOrNull()?.getOrNull<NoteeManager>()?.requestStopPlayback()
    runCatching { letGoOfSounds() }
    runCatching { runBlocking { letGoOfVideos() } }
}

private fun flushSyncsForShutdownHook(
    driveSync: DriveSync?,
    sharedDriveFlush: (suspend () -> Unit)?,
    lanSpaceFlush: (suspend () -> Unit)?,
) {
    if (driveSync == null && sharedDriveFlush == null && lanSpaceFlush == null) return
    runBlocking {
        withTimeoutOrNull(DRIVE_SYNC_ON_SHUTDOWN_HOOK_TIMEOUT_MILLIS) {
            coroutineScope {
                if (driveSync != null) {
                    launch {
                        try {
                            driveSync.flushForExit()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                        }
                    }
                }
                if (sharedDriveFlush != null) {
                    launch {
                        try {
                            sharedDriveFlush()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                        }
                    }
                }
                if (lanSpaceFlush != null) {
                    launch {
                        try {
                            lanSpaceFlush()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        }
    }
}

// Before the layout was restored the window shows the defaults, which must not take its place
fun saveLayoutNow(preferences: UserPreferencesRepository, noteeManager: NoteeManager) {
    if (!noteeManager.isLayoutRestored) return
    val layout = noteeManager.keptLayout
    runBlocking {
        withTimeoutOrNull(LAYOUT_SAVE_TIMEOUT_MILLIS) { preferences.setLayout(layout.mode, layout.layout) }
    }
}

private const val LAYOUT_SAVE_TIMEOUT_MILLIS = 1_000L
private const val DRIVE_SYNC_ON_WINDOW_CLOSE_TIMEOUT_MILLIS = 60_000L
private const val DRIVE_SYNC_ON_SHUTDOWN_HOOK_TIMEOUT_MILLIS = 5_000L
internal const val EXIT_SYNC_DIALOG_DELAY_MILLIS = 150L
