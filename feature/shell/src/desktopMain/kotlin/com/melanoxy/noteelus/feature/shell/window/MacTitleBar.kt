package com.melanoxy.noteelus.feature.shell.window

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowState
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
import com.melanoxy.noteelus.core.designsystem.trafficLightControls.WindowControlButton
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pin
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.PinFilled
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.MinimizeTraffic
import com.melanoxy.noteelus.core.resources.lock_padlock
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.TitaniumGrayColor
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.window_always_on_top
import com.melanoxy.noteelus.core.resources.window_control_button_maximize_minimize_composition_screen
import org.jetbrains.compose.resources.stringResource
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.core.platform.NoteeManager
import java.awt.Desktop
import java.awt.Frame
import java.awt.desktop.AppReopenedListener
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import javax.swing.SwingUtilities

// The height of the Mac's title bar, which the window's content now draws under
val MacTitleBarHeight = 28.dp
val MacUnifiedTitleBarHeight = 32.dp

// Réglages asked from the Mac's app menu (Cmd+,): nothing opens while the app is locked
fun requestSettingsUnlessLocked(lock: AppLock?, manager: NoteeManager) {
    if (lock?.state?.value?.isLocked != true) manager.requestSettings()
}

// Réglages asked from the tray gear button: open directly on the Capture section unless locked
fun requestSettingsAtCaptureUnlessLocked(lock: AppLock?, manager: NoteeManager) {
    if (lock?.state?.value?.isLocked != true) manager.requestSettingsAtCapture()
}

fun isMac(): Boolean = System.getProperty("os.name").lowercase().contains("mac")

// The Mac's title bar made transparent, so the app draws under it: the system keeps its three
// buttons with no centered window title text, and the app puts the pin at the right end
fun ComposeWindow.drawUnderTheMacTitleBar() {
    rootPane.putClientProperty("apple.awt.fullWindowContent", true)
    rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
    rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
}

// The band the title bar covers. macOS itself drags the window from it and zooms it on a double
// click, as the user set in System Settings, so the band only holds the pin at its right end
@Composable
fun MacTitleBar(
    isAlwaysOnTop: Boolean,
    onTogglePin: () -> Unit,
    modifier: Modifier = Modifier,
    // Before the padlock and the pin, at the right end: Drive's warning, when there is one
    beforePin: @Composable () -> Unit = {},
    onLock: (() -> Unit)? = null, // null where the app cannot be locked
    // Locked, the band is outside the lock screen and must offer nothing: no Drive warning, which
    // opens Réglages, no padlock, no pin. It stays an empty band, so the window does not move
    isLocked: Boolean = false,
    leftContent: @Composable RowScope.() -> Unit = {},
    height: Dp = MacTitleBarHeight,
    centerContent: (@Composable () -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        if (isLocked) return@Box
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                leftContent()
                if (centerContent != null) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 78.dp, end = 8.dp),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        centerContent()
                    }
                }
            }
            beforePin()
            // The buttons are 24 dp around their 16 dp icons: the icons stay where they were
            if (onLock != null) {
                TitleBarPadlock(onLock)
                Spacer(Modifier.width(2.dp))
            }
            TitleBarPin(isAlwaysOnTop = isAlwaysOnTop, onToggle = onTogglePin)
            Spacer(Modifier.width(6.dp))
        }
    }
}

// Leaves maximized Pretty view from the Mac's title bar, sitting just left of the padlock.
@Composable
fun TitleBarExitFullScreenPretty(onExit: () -> Unit) {
    val label = stringResource(Res.string.window_control_button_maximize_minimize_composition_screen)
    NoteeTooltip(labelResourceId = Res.string.window_control_button_maximize_minimize_composition_screen) {
        WindowControlButton(
            color = if (Notee.colors.isDark) Notee.colors.icon.copy(alpha = 0.45f) else TitaniumGrayColor,
            colorHover = Color(0xFFFF5F57),
            iconImageVector = NoteeIconPack.MinimizeTraffic,
            contentDescription = label,
            onClick = onExit,
            modifier = Modifier.size(24.dp),
            horizontalPadding = 0.dp,
        )
    }
}

// The padlock beside the pin, in its grey and size: locks the app at once. Both are the bars' icon
// buttons, lit softly around the icon under the pointer
@Composable
fun TitleBarPadlock(onLock: () -> Unit) {
    NoteeIconButton(
        icon = ActionbarIconPack.Lock,
        onClick = onLock,
        tooltip = Res.string.lock_padlock,
        tint = Notee.colors.icon.copy(alpha = 0.45f),
    )
}

// Filled while the window stays above the others, an outline otherwise, in the same grey
@Composable
fun TitleBarPin(isAlwaysOnTop: Boolean, onToggle: () -> Unit) {
    NoteeIconButton(
        icon = if (isAlwaysOnTop) ActionbarIconPack.PinFilled else ActionbarIconPack.Pin,
        onClick = onToggle,
        tooltip = Res.string.window_always_on_top,
        tint = Notee.colors.icon.copy(alpha = 0.45f),
        isSelected = isAlwaysOnTop,
    )
}

/**
 * Unminimizes the window from the Mac Dock, restores always-on-top if enabled, and brings it to
 * the front.
 */
fun reopenWindowFromDock(window: Frame, state: WindowState, isAlwaysOnTop: Boolean) {
    if (state.isMinimized) state.isMinimized = false
    if ((window.extendedState and Frame.ICONIFIED) != 0) {
        window.extendedState = window.extendedState and Frame.ICONIFIED.inv()
    }
    restoreAlwaysOnTopAndBringToFront(window, isAlwaysOnTop, requestForeground = true)
}

/** Drops always-on-top while minimized so macOS does not keep the miniaturized window floating. */
fun onWindowIconified(window: Frame) {
    if (window.isAlwaysOnTop) {
        window.isAlwaysOnTop = false
    }
}

/** Clears minimized state, restores always-on-top if enabled, and brings the window to the front. */
fun onWindowDeiconified(window: Frame, state: WindowState, isAlwaysOnTop: Boolean) {
    if (state.isMinimized) state.isMinimized = false
    restoreAlwaysOnTopAndBringToFront(window, isAlwaysOnTop, requestForeground = false)
}

private fun restoreAlwaysOnTopAndBringToFront(
    window: Frame,
    isAlwaysOnTop: Boolean,
    requestForeground: Boolean,
) {
    if (isAlwaysOnTop && !window.isAlwaysOnTop) {
        window.isAlwaysOnTop = true
    }
    if (requestForeground && Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.APP_REQUEST_FOREGROUND)) {
        runCatching { Desktop.getDesktop().requestForeground(false) }
    }
    window.toFront()
    window.requestFocus()
}

/**
 * Keeps minimize/deminimize and Mac Dock reopen clicks working properly when always-on-top is on.
 */
@Composable
fun ReopenFromTheMacDock(
    window: Frame,
    windowState: WindowState,
    isAlwaysOnTop: Boolean,
    onReopen: () -> Unit = {},
) {
    val currentAlwaysOnTop by rememberUpdatedState(isAlwaysOnTop)
    val latestOnReopen by rememberUpdatedState(onReopen)
    DisposableEffect(window, windowState) {
        val windowListener = object : WindowAdapter() {
            override fun windowIconified(e: WindowEvent?) {
                onWindowIconified(window)
            }

            override fun windowDeiconified(e: WindowEvent?) {
                onWindowDeiconified(window, windowState, currentAlwaysOnTop)
            }
        }
        window.addWindowListener(windowListener)

        val reopenListener = AppReopenedListener {
            val action = Runnable {
                latestOnReopen()
                reopenWindowFromDock(window, windowState, currentAlwaysOnTop)
            }
            if (SwingUtilities.isEventDispatchThread()) action.run() else SwingUtilities.invokeLater(action)
        }
        val desktop = if (Desktop.isDesktopSupported()) Desktop.getDesktop() else null
        runCatching { desktop?.addAppEventListener(reopenListener) }

        onDispose {
            window.removeWindowListener(windowListener)
            runCatching { desktop?.removeAppEventListener(reopenListener) }
        }
    }
}
