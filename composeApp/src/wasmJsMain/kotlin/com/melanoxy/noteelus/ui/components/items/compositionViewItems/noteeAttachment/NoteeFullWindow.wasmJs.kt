package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsRequestFullscreen(): Unit = js(
    "(function() { try { var el = document.documentElement; if (el && el.requestFullscreen && !document.fullscreenElement) { el.requestFullscreen().catch(function(){}); } } catch (e) {} })()"
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsExitFullscreen(): Unit = js(
    "(function() { try { if (document.fullscreenElement && document.exitFullscreen) { document.exitFullscreen().catch(function(){}); } } catch (e) {} })()"
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal actual fun NoteeFullWindow(
    onClose: () -> Unit,
    isFullScreen: Boolean,
    preferredOrientation: MediaFullScreenOrientation,
    keepScreenOn: Boolean,
    content: @Composable () -> Unit,
) {
    LaunchedEffect(isFullScreen) {
        if (isFullScreen) jsRequestFullscreen() else jsExitFullscreen()
    }
    DisposableEffect(Unit) {
        onDispose {
            if (isFullScreen) jsExitFullscreen()
        }
    }
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            usePlatformInsets = false,
            scrimColor = Color.Transparent,
            animateTransition = false,
        ),
        content = content,
    )
}
