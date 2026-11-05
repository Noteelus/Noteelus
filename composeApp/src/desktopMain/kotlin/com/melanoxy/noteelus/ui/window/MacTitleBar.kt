package com.melanoxy.noteelus.ui.window

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowScope
import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pin
import com.melanoxy.noteelus.ui.icons.actionbariconpack.PinFilled
import com.melanoxy.noteelus.ui.theme.StormGrayColor
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.window_always_on_top
import org.jetbrains.compose.resources.stringResource
import java.awt.Cursor
import java.awt.Frame

// The height of the Mac's title bar, which the window's content now draws under
val MacTitleBarHeight = 28.dp

fun isMac(): Boolean = System.getProperty("os.name").lowercase().contains("mac")

// The Mac's title bar made transparent, so the app draws under it: the system keeps its three
// buttons and the title, and the app puts the pin at the right end, where the owner wants it
fun ComposeWindow.drawUnderTheMacTitleBar() {
    rootPane.putClientProperty("apple.awt.fullWindowContent", true)
    rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
}

// The band the title bar covers: dragging it moves the window and a double click zooms it, as the
// system's own title bar did, and the pin sits at its right end
@Composable
fun WindowScope.MacTitleBar(
    isAlwaysOnTop: Boolean,
    onTogglePin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().height(MacTitleBarHeight)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WindowDraggableArea(
            modifier = Modifier.weight(1f).fillMaxHeight().pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    (window as? Frame)?.let { frame -> frame.extendedState = frame.extendedState xor Frame.MAXIMIZED_BOTH }
                })
            }
        ) {
            Box(Modifier.fillMaxSize())
        }
        TitleBarPin(isAlwaysOnTop = isAlwaysOnTop, onToggle = onTogglePin)
        Spacer(Modifier.width(10.dp))
    }
}

// Filled while the window stays above the others, an outline otherwise, in the same grey
@Composable
fun TitleBarPin(isAlwaysOnTop: Boolean, onToggle: () -> Unit) {
    val label = stringResource(Res.string.window_always_on_top)
    NoteeTooltip(labelResourceId = Res.string.window_always_on_top) {
        Icon(
            imageVector = if (isAlwaysOnTop) ActionbarIconPack.PinFilled else ActionbarIconPack.Pin,
            contentDescription = label,
            tint = StormGrayColor.copy(alpha = 0.45f),
            modifier = Modifier.size(16.dp)
                .semantics { selected = isAlwaysOnTop }
                .pointerHoverIcon(PointerIcon(Cursor(Cursor.HAND_CURSOR)))
                .clickable { onToggle() }
        )
    }
}
