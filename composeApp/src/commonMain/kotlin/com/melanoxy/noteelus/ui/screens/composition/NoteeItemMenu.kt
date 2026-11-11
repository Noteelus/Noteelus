package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpOffset
import kotlinx.coroutines.withTimeoutOrNull
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_menu_edit_in_editor
import org.jetbrains.compose.resources.stringResource

// Holds the item of the rendered pane whose menu is currently open
internal data class OpenItemMenu(
    val key: String,
    val depth: Int,
    val downUptimeMillis: Long,
    val offset: Offset,
)

// Coordinates open menus across nested containers so only the innermost menu opens
internal class ItemMenuState {
    var openMenu by mutableStateOf<OpenItemMenu?>(null)
        private set

    // Opens a menu unless a deeper item from the same gesture already opened its menu
    fun requestOpen(key: String, depth: Int, downUptimeMillis: Long, offset: Offset) {
        val current = openMenu
        if (current != null && current.downUptimeMillis == downUptimeMillis && current.depth > depth) {
            return
        }
        openMenu = OpenItemMenu(key, depth, downUptimeMillis, offset)
    }

    // Closes the menu when an entry is selected or dismissed
    fun close() {
        openMenu = null
    }
}

// Wraps a rendered pane item in a Box that detects secondary clicks and long presses without consuming events
@Composable
internal fun NoteeItemMenu(
    item: CompositionItem,
    onEditInEditor: (String) -> Unit,
    menus: ItemMenuState,
    depth: Int,
    content: @Composable () -> Unit,
) {
    val isOpen = menus.openMenu?.key == item.key
    val menuOffset = menus.openMenu?.offset ?: Offset.Zero
    val density = LocalDensity.current
    // A menu opens under its anchor, which is the whole item: go back up by the item's height so
    // that it opens at the pointer, also on a tall item
    var itemHeight by remember { mutableIntStateOf(0) }
    val dpOffset = remember(menuOffset, itemHeight, density) {
        with(density) { DpOffset(menuOffset.x.toDp(), (menuOffset.y - itemHeight).toDp()) }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { itemHeight = it.height }
            .pointerInput(item.key) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type != PointerEventType.Press) continue
                        val down = event.changes.firstOrNull { it.pressed } ?: continue
                        if (event.buttons.isSecondaryPressed || staysDownAndStill(down)) {
                            menus.requestOpen(item.key, depth, down.uptimeMillis, down.position)
                        }
                    }
                }
            }
    ) {
        content()

        DropdownMenu(
            expanded = isOpen,
            onDismissRequest = { menus.close() },
            offset = dpOffset,
        ) {
            DropdownMenuItem(
                text = {
                    Text(text = stringResource(Res.string.composition_menu_edit_in_editor))
                },
                onClick = {
                    menus.close()
                    onEditInEditor(item.key)
                }
            )
        }
    }
}

// True when the pointer stays down and does not move past the touch slop for the long-press delay.
// It reads the events without consuming them, so that a tap or a drag is handled as without it
private suspend fun AwaitPointerEventScope.staysDownAndStill(down: PointerInputChange): Boolean =
    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        var staysDown = true
        while (staysDown) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
            staysDown = change != null && change.pressed &&
                (change.position - down.position).getDistance() <= viewConfiguration.touchSlop
        }
        false
    } == null
