package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenu
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ArrowMoveDown
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ArrowMoveUp
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pencil
import kotlinx.coroutines.withTimeoutOrNull
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_menu_edit_in_editor
import noteelus.composeapp.generated.resources.composition_menu_move_down
import noteelus.composeapp.generated.resources.composition_menu_move_up
import org.jetbrains.compose.resources.stringResource

// The area of the rendered pane whose menu is open, where the pointer was, and the entries the text
// under the pointer gave at that moment: a press can clear a selection before the menu is drawn
internal data class OpenItemMenu(
    val key: String,
    val depth: Int,
    val downUptimeMillis: Long,
    val offset: Offset,
    val textEntries: List<NoteeMenuEntry> = emptyList(),
)

// Coordinates open menus across nested areas so only the innermost menu opens
internal class ItemMenuState {
    var openMenu by mutableStateOf<OpenItemMenu?>(null)
        private set

    // Opens a menu unless a deeper area from the same gesture already opened its menu
    fun requestOpen(
        key: String,
        depth: Int,
        downUptimeMillis: Long,
        offset: Offset,
        textEntries: List<NoteeMenuEntry> = emptyList(),
    ) {
        val current = openMenu
        if (current != null && current.downUptimeMillis == downUptimeMillis && current.depth > depth) {
            return
        }
        openMenu = OpenItemMenu(key, depth, downUptimeMillis, offset, textEntries)
    }

    // Closes the menu when an entry is selected or dismissed
    fun close() {
        openMenu = null
    }
}

// The text menus inside one area of the pane give their entries to the area's menu, so that a right
// click shows one menu. The desktop's text menu fills it (Copier when text is selected); nothing does
// on a phone, where the system's selection toolbar stays
class PaneTextMenus {
    private val sources = mutableListOf<() -> List<NoteeMenuEntry>>()

    fun add(source: () -> List<NoteeMenuEntry>) {
        sources += source
    }

    fun remove(source: () -> List<NoteeMenuEntry>) {
        sources -= source
    }

    // The entries of the first text that has something to offer now
    fun entriesNow(): List<NoteeMenuEntry> =
        sources.firstNotNullOfOrNull { source -> source().takeIf { it.isNotEmpty() } }.orEmpty()
}

val LocalPaneTextMenus = staticCompositionLocalOf<PaneTextMenus?> { null }

// The pane's menus and how deep the current area is, for an element that opens a menu of its own
internal class PaneMenuScope(val menus: ItemMenuState, val depth: Int)

internal val LocalPaneMenuScope = staticCompositionLocalOf<PaneMenuScope?> { null }

// Wraps a rendered pane item: its menu opens on a right click or a long press
@Composable
internal fun NoteeItemMenu(
    item: CompositionItem,
    onEditInEditor: (String) -> Unit,
    menus: ItemMenuState,
    depth: Int,
    content: @Composable () -> Unit,
) {
    PaneMenuBox(
        menus = menus,
        key = item.key,
        depth = depth,
        entries = paneItemMenuEntries(item, onEditInEditor),
        modifier = Modifier.fillMaxWidth(),
        content = content,
    )
}

// The entries of an item's menu. A lot that gives an item more to do adds them here, by the item's
// kind, above Modifier dans l'éditeur, which every item has
@Composable
internal fun paneItemMenuEntries(item: CompositionItem, onEditInEditor: (String) -> Unit): List<NoteeMenuEntry> {
    val editInEditor = NoteeMenuEntry.Action(
        label = stringResource(Res.string.composition_menu_edit_in_editor),
        icon = ActionbarIconPack.Pencil,
        onClick = { onEditInEditor(item.key) },
    )
    val own = emptyList<NoteeMenuEntry>()
    // Every block of the pane moves up or down in its list, as its handle drags it
    val moves = LocalPaneBlockMoves.current?.let { moves ->
        listOf(
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.composition_menu_move_up),
                icon = ActionbarIconPack.ArrowMoveUp,
                isEnabled = moves.up != null,
                onClick = { moves.up?.invoke() },
            ),
            NoteeMenuEntry.Action(
                label = stringResource(Res.string.composition_menu_move_down),
                icon = ActionbarIconPack.ArrowMoveDown,
                isEnabled = moves.down != null,
                onClick = { moves.down?.invoke() },
            ),
        )
    }.orEmpty()
    return listOf(own, moves, listOf(editInEditor)).filter { it.isNotEmpty() }
        .reduce { above, below -> above + NoteeMenuEntry.Divider + below }
}

// A part of an item with a menu of its own, as a table's row or a title's level: a right click on it
// opens its menu and not the item's. The key names it in the whole pane, as "table 0 row 2". Outside
// the pane's menus, as in an export, it is only its content
@Composable
internal fun PaneMenuArea(
    key: String,
    entries: List<NoteeMenuEntry>,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scope = LocalPaneMenuScope.current
    if (scope == null) {
        Box(modifier) { content() }
    } else {
        PaneMenuBox(scope.menus, key, scope.depth + 1, entries, modifier, content)
    }
}

// What the last open menu showed: the menu fades out with its entries, where it was
private class LastMenu(var value: OpenItemMenu? = null)

@Composable
private fun PaneMenuBox(
    menus: ItemMenuState,
    key: String,
    depth: Int,
    entries: List<NoteeMenuEntry>,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val textMenus = remember { PaneTextMenus() }
    val scope = remember(menus, depth) { PaneMenuScope(menus, depth) }
    val open = menus.openMenu?.takeIf { it.key == key }
    val last = remember { LastMenu() }
    if (open != null) last.value = open
    val shown = open ?: last.value
    val textEntries = shown?.textEntries.orEmpty()

    Box(
        modifier = modifier
            .pointerInput(key) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type != PointerEventType.Press) continue
                        val down = event.changes.firstOrNull { it.pressed } ?: continue
                        if (event.buttons.isSecondaryPressed) {
                            menus.requestOpen(key, depth, down.uptimeMillis, down.position, textMenus.entriesNow())
                            // The text inside opens no menu of its own: this one holds its entries
                            event.changes.forEach { it.consume() }
                        } else if (staysDownAndStill(down)) {
                            menus.requestOpen(key, depth, down.uptimeMillis, down.position, textMenus.entriesNow())
                        }
                    }
                }
            }
    ) {
        CompositionLocalProvider(
            LocalPaneTextMenus provides textMenus,
            LocalPaneMenuScope provides scope,
        ) {
            content()
        }

        NoteeMenu(
            expanded = open != null,
            onDismissRequest = { menus.close() },
            entries = if (textEntries.isEmpty()) entries else textEntries + NoteeMenuEntry.Divider + entries,
            at = shown?.offset ?: Offset.Zero,
        )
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
