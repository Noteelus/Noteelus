package com.melanoxy.noteelus.core.designsystem.window

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import java.awt.GraphicsEnvironment
import java.awt.MouseInfo

// A toast in the bottom right corner of the screen under the pointer, which never takes focus.
// content receives the modifier that sizes its card and draws the shadow
@Composable
fun DesktopCornerToastWindow(
    title: String,
    width: Dp,
    height: Dp,
    cornerRadius: Dp,
    positionKey: Any,
    appearance: UserPreferencesEntity,
    onDismiss: () -> Unit,
    content: @Composable (Modifier) -> Unit,
) {
    val toastPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 20.dp)
    val pos = remember(positionKey) {
        val bounds = runCatching {
            val pointerLoc = MouseInfo.getPointerInfo()?.location
            val env = GraphicsEnvironment.getLocalGraphicsEnvironment()
            val screen = env.screenDevices.firstOrNull { dev ->
                pointerLoc != null && dev.defaultConfiguration.bounds.contains(pointerLoc)
            } ?: env.defaultScreenDevice
            screen.defaultConfiguration.bounds
        }.getOrNull() ?: java.awt.Rectangle(0, 0, 1440, 900)
        WindowPosition(
            (bounds.x + bounds.width - width.value.toInt() - 4).dp,
            (bounds.y + bounds.height - height.value.toInt() - 12).dp,
        )
    }
    val state = rememberWindowState(position = pos, size = DpSize(width, height))
    Window(
        onCloseRequest = onDismiss,
        visible = true,
        title = title,
        undecorated = true,
        transparent = true,
        resizable = false,
        alwaysOnTop = true,
        focusable = false,
        state = state,
    ) {
        NoteeTheme(
            themeMode = appearance.themeMode,
            darkBackground = appearance.darkBackground,
            accent = appearance.accentColor,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(toastPadding),
            ) {
                content(
                    Modifier
                        .fillMaxSize()
                        .captureWindowShadow(
                            cornerRadius = cornerRadius,
                            isDark = Notee.colors.isDark,
                            ambientSigma = 7.dp,
                            ambientOffsetY = 4.dp,
                            contactSigma = 2.5.dp,
                            contactOffsetY = 1.5.dp,
                        ),
                )
            }
        }
    }
}
