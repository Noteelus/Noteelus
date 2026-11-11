package com.melanoxy.noteelus.ui.window

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pin
import com.melanoxy.noteelus.ui.icons.actionbariconpack.PinFilled
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Lock
import noteelus.composeapp.generated.resources.lock_padlock
import com.melanoxy.noteelus.ui.theme.Notee
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.window_always_on_top
import org.jetbrains.compose.resources.stringResource
import java.awt.Cursor
import kotlinx.coroutines.flow.first
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.services.NoteeManager

// The height of the Mac's title bar, which the window's content now draws under
val MacTitleBarHeight = 28.dp

// Réglages asked from the Mac's app menu (Cmd+,): nothing opens while the app is locked
fun requestSettingsUnlessLocked(lock: AppLock?, manager: NoteeManager) {
    if (lock?.state?.value?.isLocked != true) manager.requestSettings()
}

fun isMac(): Boolean = System.getProperty("os.name").lowercase().contains("mac")

// The Mac's title bar made transparent, so the app draws under it: the system keeps its three
// buttons and the title, and the app puts the pin at the right end, where the owner wants it
fun ComposeWindow.drawUnderTheMacTitleBar() {
    rootPane.putClientProperty("apple.awt.fullWindowContent", true)
    rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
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
) {
    Row(
        modifier = modifier.fillMaxWidth().height(MacTitleBarHeight)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.weight(1f))
        if (isLocked) return@Row
        beforePin()
        if (onLock != null) {
            TitleBarPadlock(onLock)
            Spacer(Modifier.width(10.dp))
        }
        TitleBarPin(isAlwaysOnTop = isAlwaysOnTop, onToggle = onTogglePin)
        Spacer(Modifier.width(10.dp))
    }
}

// The padlock beside the pin, in its grey and size: locks the app at once
@Composable
fun TitleBarPadlock(onLock: () -> Unit) {
    val label = stringResource(Res.string.lock_padlock)
    NoteeTooltip(labelResourceId = Res.string.lock_padlock) {
        Icon(
            imageVector = ActionbarIconPack.Lock,
            contentDescription = label,
            tint = Notee.colors.icon.copy(alpha = 0.45f),
            modifier = Modifier.size(16.dp)
                .pointerHoverIcon(PointerIcon(Cursor(Cursor.HAND_CURSOR)))
                .clickable { onLock() }
        )
    }
}

// The pin's click: it reads the stored value when it acts, not the one on screen
suspend fun UserPreferencesRepository.toggleAlwaysOnTop() =
    setAlwaysOnTop(!userPreferencesFlow.first().noteeIsAlwaysOnTop)

// Filled while the window stays above the others, an outline otherwise, in the same grey
@Composable
fun TitleBarPin(isAlwaysOnTop: Boolean, onToggle: () -> Unit) {
    val label = stringResource(Res.string.window_always_on_top)
    NoteeTooltip(labelResourceId = Res.string.window_always_on_top) {
        Icon(
            imageVector = if (isAlwaysOnTop) ActionbarIconPack.PinFilled else ActionbarIconPack.Pin,
            contentDescription = label,
            tint = Notee.colors.icon.copy(alpha = 0.45f),
            modifier = Modifier.size(16.dp)
                .semantics { selected = isAlwaysOnTop }
                .pointerHoverIcon(PointerIcon(Cursor(Cursor.HAND_CURSOR)))
                .clickable { onToggle() }
        )
    }
}
