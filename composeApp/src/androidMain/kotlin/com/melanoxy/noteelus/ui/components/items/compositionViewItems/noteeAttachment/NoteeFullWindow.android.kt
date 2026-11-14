package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.melanoxy.noteelus.ui.theme.Notee

// A window of its own over the whole screen, under the system's bars, which the content keeps its
// controls clear of. Kept secure while the app's window is, so that a picture of an open container
// shows in no screenshot nor in the recent apps; its bars' icons follow the theme's backdrop (dark icons on
// the light one)
@Composable
internal actual fun NoteeFullWindow(onClose: () -> Unit, content: @Composable () -> Unit) {
    val host = LocalContext.current.findActivity()?.window
    val isDark = Notee.colors.isDark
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
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !isDark
                    isAppearanceLightNavigationBars = !isDark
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
