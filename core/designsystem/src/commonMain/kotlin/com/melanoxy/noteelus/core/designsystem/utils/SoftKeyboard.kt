package com.melanoxy.noteelus.core.designsystem.utils

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo

// Whether the soft keyboard is open, or null where there is none, like on desktop
val LocalIsSoftKeyboardOpen = compositionLocalOf<Boolean?> { null }

// Which soft keyboard is in use, read when asked: switching to another one, like Google Voice
// Typing, closes the one open before the next opens. Null where the platform does not tell
val LocalSoftKeyboardInUse = compositionLocalOf<() -> String?> { { null } }

// For the platforms with a soft keyboard: it is open while it covers the bottom of the window.
// Android passes the bottom it is going to, so a keyboard closed by Back is closed at once, not
// at the end of its slide. Derived, so that the frames of its animation do not recompose the app
@Composable
fun ProvideSoftKeyboard(
    ime: WindowInsets = WindowInsets.ime,
    keyboardInUse: () -> String? = { null },
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val isOpen by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    CompositionLocalProvider(
        LocalIsSoftKeyboardOpen provides isOpen,
        LocalSoftKeyboardInUse provides keyboardInUse,
        content = content
    )
}

// A phone on its side with the keyboard up has about 80 dp left for everything above it: the
// editor needs them all, so its toolbar and the bottom bar give way while the keyboard is open
@Composable
fun keyboardLeavesNoRoom(): Boolean {
    val isOpen = LocalIsSoftKeyboardOpen.current == true
    val density = LocalDensity.current.density
    return isOpen && LocalWindowInfo.current.containerSize.height / density < 480f
}
