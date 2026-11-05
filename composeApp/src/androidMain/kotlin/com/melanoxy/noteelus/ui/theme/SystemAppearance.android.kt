package com.melanoxy.noteelus.ui.theme

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode

// The bars stay transparent over the app; their icons are dark on the light theme, light on the dark
@Composable
actual fun SystemAppearance(themeMode: ThemeMode, isDark: Boolean) {
    val activity = LocalContext.current.findActivity() ?: return
    LaunchedEffect(isDark) {
        val style = if (isDark) SystemBarStyle.dark(Color.TRANSPARENT)
        else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        activity.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
}

private tailrec fun Context.findActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
