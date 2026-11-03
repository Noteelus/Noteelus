package com.melanoxy.noteelus.ui.components.utils

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity

// Whether the soft keyboard is open, or null where there is none, like on desktop
val LocalIsSoftKeyboardOpen = compositionLocalOf<Boolean?> { null }

// For the platforms with a soft keyboard: it is open while it covers the bottom of the window.
// Derived, so that the frames of its animation do not recompose the app
@Composable
fun ProvideSoftKeyboard(content: @Composable () -> Unit) {
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val isOpen by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    CompositionLocalProvider(LocalIsSoftKeyboardOpen provides isOpen, content = content)
}
