package com.melanoxy.noteelus.core.designsystem.window

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.common.window.TabletModePreference
import com.melanoxy.noteelus.core.common.window.platformFollowsTheWindow
import com.melanoxy.noteelus.core.common.window.platformWindowClass
import com.melanoxy.noteelus.core.common.window.windowClassOf

// How the screens arrange themselves, from the room the app's window gives. Where nothing provides
// it (a test mounting one screen), the platform's own class
val LocalWindowClass = compositionLocalOf { platformWindowClass() }

// Measures the app's window, once at the root. Derived, so that this wrapper composes its content
// again only on a change of class (the Android and iOS roots still pass each new size to App)
@Composable
fun ProvideWindowClass(preference: TabletModePreference, content: @Composable () -> Unit) {
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val windowClass by remember(windowInfo, density, preference) {
        derivedStateOf {
            val size = windowInfo.containerSize
            // Nothing is measured before the first layout
            if (size.width <= 0 || size.height <= 0) {
                platformWindowClass()
            } else {
                with(density) {
                    windowClassOf(
                        widthDp = size.width.toDp().value,
                        heightDp = size.height.toDp().value,
                        followsTheWindow = platformFollowsTheWindow(),
                        isDesktopCategory = platformIsDesktop(),
                        preference = preference,
                    )
                }
            }
        }
    }
    CompositionLocalProvider(LocalWindowClass provides windowClass, content = content)
}
