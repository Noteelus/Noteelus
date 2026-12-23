package com.melanoxy.noteelus.core.designsystem.theme

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.melanoxy.noteelus.core.database.model.ThemeMode

// The bars stay transparent over the app. The status bar's icons follow the theme: dark on the light
// theme, light on the dark. The navigation bar's follow the strip drawn under it (the bottom bar's
// colour while it is on screen, NavigationBarBackdrop): a dark strip in the light theme needs light
// icons. No scrim of the system's is laid over it for contrast
@Composable
actual fun SystemAppearance(themeMode: ThemeMode, isDark: Boolean) {
    val activity = LocalContext.current.findActivity() ?: return
    val backdrop = LocalNavigationBarBackdrop.current
    val density = LocalDensity.current
    // A change of the phone's configuration (night mode, three buttons or gestures, font size) makes the
    // window take back the bars' style of its theme: said again each time
    val configuration = LocalConfiguration.current
    LaunchedEffect(isDark, backdrop, density, configuration) {
        snapshotFlow { backdrop?.isDark(density, isDark) ?: isDark }.collect { navigationBarIsDark ->
            activity.enableEdgeToEdge(
                statusBarStyle = styleOf(isDark),
                navigationBarStyle = styleOf(navigationBarIsDark),
            )
            // enableEdgeToEdge leaves it off for these styles; said here so that it stays so
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) activity.window.isNavigationBarContrastEnforced = false
        }
    }
}

private fun styleOf(isDark: Boolean) =
    if (isDark) SystemBarStyle.dark(Color.TRANSPARENT)
    else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)

private tailrec fun Context.findActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
