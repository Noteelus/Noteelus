package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.melanoxy.noteelus.core.designsystem.theme.Notee

// A window of its own over the whole screen, under the system's bars, which the content keeps its
// controls clear of. Kept secure while the app's window is, so that a picture of an open container
// shows in no screenshot nor in the recent apps; its bars' icons follow the theme's backdrop (dark icons on
// the light one). In full screen mode, hides system bars, extends into display cutouts, keeps screen on
// while playing, and locks to the media's ideal orientation even when system rotation lock is active.
@Composable
internal actual fun NoteeFullWindow(
    onClose: () -> Unit,
    isFullScreen: Boolean,
    preferredOrientation: MediaFullScreenOrientation,
    keepScreenOn: Boolean,
    content: @Composable () -> Unit,
) {
    val activity = LocalContext.current.findActivity()
    val host = activity?.window
    val isDark = Notee.colors.isDark
    val initialOrientation = remember(activity) {
        activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
    var orientationApplied by remember(activity) { mutableStateOf(false) }
    val latestIsFullScreen by rememberUpdatedState(isFullScreen)

    LaunchedEffect(activity, isFullScreen, preferredOrientation) {
        noteeFullScreenOrientationProbe?.invoke(isFullScreen, preferredOrientation)
        if (activity == null) return@LaunchedEffect
        if (isFullScreen) {
            when (preferredOrientation) {
                MediaFullScreenOrientation.Landscape -> {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    orientationApplied = true
                }
                MediaFullScreenOrientation.Portrait -> {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    orientationApplied = true
                }
                MediaFullScreenOrientation.Unspecified -> Unit
            }
        } else if (orientationApplied) {
            activity.requestedOrientation = initialOrientation
            orientationApplied = false
        }
    }

    DisposableEffect(activity) {
        onDispose {
            if (latestIsFullScreen) {
                noteeFullScreenOrientationProbe?.invoke(false, MediaFullScreenOrientation.Unspecified)
            }
            if (orientationApplied) {
                activity?.requestedOrientation = initialOrientation
                orientationApplied = false
            }
            if (latestIsFullScreen && host != null) {
                WindowCompat.getInsetsController(host, host.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val view = LocalView.current
        val window = (view.parent as? DialogWindowProvider)?.window
        SideEffect {
            if (window != null) {
                window.setDimAmount(0f)
                window.setWindowAnimations(0)
                val isSecure = host != null && host.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0
                if (isSecure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                if (keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val attrs = window.attributes
                    attrs.layoutInDisplayCutoutMode = if (isFullScreen) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                        } else {
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                        }
                    } else {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                    }
                    window.attributes = attrs
                }
                WindowCompat.getInsetsController(window, view).apply {
                    if (isFullScreen) {
                        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        hide(WindowInsetsCompat.Type.systemBars())
                        isAppearanceLightStatusBars = false
                        isAppearanceLightNavigationBars = false
                    } else {
                        show(WindowInsetsCompat.Type.systemBars())
                        isAppearanceLightStatusBars = !isDark
                        isAppearanceLightNavigationBars = !isDark
                    }
                }
            }
        }
        content()
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
