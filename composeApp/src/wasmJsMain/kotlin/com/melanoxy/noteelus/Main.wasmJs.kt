package com.melanoxy.noteelus

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeViewport
import com.melanoxy.noteelus.data.drive.DriveAuth
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.DesktopLayout
import com.melanoxy.noteelus.data.local.domain.model.LayoutMode
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.di.initKoin
import com.melanoxy.noteelus.ui.web.WebAuthGate
import kotlinx.coroutines.CoroutineScope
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
    val vault = koin.getOrNull<ContainerVault>()
    val appScope = koin.get<CoroutineScope>()

    jsInstallUnloadHooks(
        hasPendingChanges = {
            val s = driveSync.state.value
            s is DriveSyncState.Syncing
        },
        onBeforeUnloadFlush = {
            appScope.launch { runCatching { driveSync.flush() } }
        },
        onPageHideLock = {
            appScope.launch { runCatching { vault?.lockAllUntilLocked() } }
        },
    )

    jsHideSplash()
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
