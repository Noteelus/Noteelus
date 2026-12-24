package com.melanoxy.noteelus

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeViewport
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.core.platform.clearAllWebStreams
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.database.model.DesktopLayout
import com.melanoxy.noteelus.core.database.model.LayoutMode
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.core.platform.NoteeManager
import com.melanoxy.noteelus.core.platform.installWebAudioUnlockHook
import com.melanoxy.noteelus.core.platform.installWebVideoUnlockHook
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.app.di.initKoin
import com.melanoxy.noteelus.app.web.WebAuthGate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatform
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsHideSplash(): Unit = js(
    "(function() { if (typeof window !== 'undefined' && typeof window.__noteelusHideSplash === 'function') window.__noteelusHideSplash(); })()"
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsInstallUnloadHooks(
    hasPendingChanges: () -> Boolean,
    onBeforeUnloadFlush: () -> Unit,
    onPageHideLock: () -> Unit,
): Unit = js(
    """
    (function() {
        if (typeof window === 'undefined') return;
        window.addEventListener('beforeunload', function(e) {
            try { onBeforeUnloadFlush(); } catch (_) {}
            try {
                if (hasPendingChanges()) {
                    e.preventDefault();
                    e.returnValue = '';
                }
            } catch (_) {}
        });
        document.addEventListener('visibilitychange', function() {
            try {
                if (document.visibilityState === 'hidden') {
                    onBeforeUnloadFlush();
                }
            } catch (_) {}
        });
        window.addEventListener('pagehide', function() {
            try { onPageHideLock(); } catch (_) {}
        });
    })()
    """
)

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    initKoin()
    val koin = KoinPlatform.getKoin()
    // Always open Noteelus Anywhere in Pretty View with top bar & collapsed rail (never Full Screen Pretty).
    koin.get<NoteeManager>().restoreLayout(
        mode = LayoutMode.Advanced,
        layout = DesktopLayout(isEditorFolded = true),
    )
    val driveAuth = koin.get<DriveAuth>()
    val driveSync = koin.get<DriveSync>()
    val noteRepository = koin.get<NoteRepository>()
    val vault = koin.getOrNull<ContainerVault>()
    val appScope = koin.get<CoroutineScope>()

    var hasUnsyncedChanges = false
    appScope.launch {
        var lastTextVersion = -1L
        noteRepository.noteEditorSession.editorStateFlow
            .map { it.noteId to it.textVersion }
            .distinctUntilChanged()
            .collect { (_, version) ->
                if (lastTextVersion != -1L && version != lastTextVersion) {
                    hasUnsyncedChanges = true
                }
                lastTextVersion = version
            }
    }
    appScope.launch {
        driveSync.state.collectLatest { state ->
            hasUnsyncedChanges = when (state) {
                is DriveSyncState.Syncing -> true
                is DriveSyncState.Synced -> runCatching { driveSync.hasPendingWork() }.getOrDefault(false)
                is DriveSyncState.Offline, is DriveSyncState.Error -> runCatching { driveSync.hasPendingWork() }.getOrDefault(false)
                else -> false
            }
        }
    }

    jsInstallUnloadHooks(
        hasPendingChanges = {
            hasUnsyncedChanges || driveSync.state.value is DriveSyncState.Syncing
        },
        onBeforeUnloadFlush = {
            appScope.launch { runCatching { driveSync.flush() } }
        },
        onPageHideLock = {
            runCatching { clearAllWebStreams() }
            appScope.launch { runCatching { vault?.lockAllUntilLocked() } }
        },
    )

    jsHideSplash()
    // Prime reusable HTML audio & video elements from the user's very first click/key press so
    // async Drive downloads + encrypted media decryption play immediately on the first Play tap.
    installWebAudioUnlockHook()
    installWebVideoUnlockHook()
    ComposeViewport(viewportContainerId = "ComposeTarget") {
        WebAuthGate(driveAuth = driveAuth) {
            LaunchedEffect(Unit) {
                driveSync.syncNow()
            }
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                App(
                    appConfiguration = AppConfiguration(
                        screenWidthInDp = maxWidth,
                        screenHeightInDp = maxHeight,
                    )
                )
            }
        }
    }
}
