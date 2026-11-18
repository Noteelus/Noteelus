package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.data.vault.ContainerVault
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.mp.KoinPlatform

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
) {

    private val saved = lazy {
        val noteSaved = noteEditorSession()?.let { saveOpenNote(it) } != false
        saveLayout()
        if (noteSaved) driveSync()?.let { syncDriveNow(it) }
        runCatching { emptyOpenedCopies() }
    }

    val shutdownHook = Thread { save() }

    fun save() {
        saved.value
    }
}

fun syncDriveNow(driveSync: DriveSync) {
    runBlocking {
        withTimeoutOrNull(DRIVE_SYNC_ON_EXIT_TIMEOUT_MILLIS) {
            driveSync.flush()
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
private const val DRIVE_SYNC_ON_EXIT_TIMEOUT_MILLIS = 5_000L
