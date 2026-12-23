package com.melanoxy.noteelus.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.melanoxy.noteelus.core.database.model.ThemeMode
import platform.UIKit.UIApplication
import platform.UIKit.UIUserInterfaceStyle

// The window takes the style the user chose, so the status bar and the keyboard match; Système leaves
// it to the device, which isSystemInDarkTheme then reads
@Composable
actual fun SystemAppearance(themeMode: ThemeMode, isDark: Boolean) {
    LaunchedEffect(themeMode) {
        val style = when (themeMode) {
            ThemeMode.System -> UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
            ThemeMode.Light -> UIUserInterfaceStyle.UIUserInterfaceStyleLight
            ThemeMode.Dark -> UIUserInterfaceStyle.UIUserInterfaceStyleDark
        }
        @Suppress("DEPRECATION")
        UIApplication.sharedApplication.keyWindow?.overrideUserInterfaceStyle = style
    }
}
