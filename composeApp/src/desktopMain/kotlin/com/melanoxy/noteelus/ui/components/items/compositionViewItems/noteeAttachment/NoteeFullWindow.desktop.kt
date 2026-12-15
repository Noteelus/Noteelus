package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState

internal class DesktopWindowFullScreenController(private val windowState: WindowState) {
    private var previousPlacement: WindowPlacement? = null

    fun enterFullScreen() {
        if (windowState.placement != WindowPlacement.Fullscreen) {
            previousPlacement = windowState.placement
            windowState.placement = WindowPlacement.Fullscreen
        }
    }

    fun exitFullScreen() {
        val restore = previousPlacement ?: return
        previousPlacement = null
        if (windowState.placement == WindowPlacement.Fullscreen) {
            windowState.placement = restore
        }
    }
}

internal val LocalDesktopWindowFullScreenController = staticCompositionLocalOf<DesktopWindowFullScreenController?> { null }

// A layer of the window itself, over everything it shows
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal actual fun NoteeFullWindow(
    onClose: () -> Unit,
    isFullScreen: Boolean,
    preferredOrientation: MediaFullScreenOrientation,
    keepScreenOn: Boolean,
    content: @Composable () -> Unit,
) {
    val controller = LocalDesktopWindowFullScreenController.current
    val latestIsFullScreen by rememberUpdatedState(isFullScreen)

    LaunchedEffect(controller, isFullScreen, preferredOrientation) {
        noteeFullScreenOrientationProbe?.invoke(isFullScreen, preferredOrientation)
        if (isFullScreen) {
            controller?.enterFullScreen()
        } else {
            controller?.exitFullScreen()
        }
    }

    DisposableEffect(controller) {
        onDispose {
            if (latestIsFullScreen) {
                noteeFullScreenOrientationProbe?.invoke(false, MediaFullScreenOrientation.Unspecified)
            }
            controller?.exitFullScreen()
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
