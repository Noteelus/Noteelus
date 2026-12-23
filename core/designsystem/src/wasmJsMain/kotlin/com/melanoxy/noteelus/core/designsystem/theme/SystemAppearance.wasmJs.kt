package com.melanoxy.noteelus.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.melanoxy.noteelus.core.database.model.ThemeMode
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsSetWebAppearance(isDark: Boolean, themeColor: String): Unit = js(
    """
    (function() {
        try {
            document.documentElement.style.colorScheme = isDark ? 'dark' : 'light';
            var meta = document.querySelector('meta[name="theme-color"]');
            if (!meta) {
                meta = document.createElement('meta');
                meta.name = 'theme-color';
                document.head.appendChild(meta);
            }
            meta.content = themeColor;
        } catch (e) {}
    })()
    """
)

@Composable
actual fun SystemAppearance(themeMode: ThemeMode, isDark: Boolean) {
    LaunchedEffect(isDark) {
        jsSetWebAppearance(isDark, if (isDark) "#121316" else "#F7F8FA")
    }
}
