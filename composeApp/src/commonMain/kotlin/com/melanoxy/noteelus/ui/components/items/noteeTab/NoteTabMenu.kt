package com.melanoxy.noteelus.ui.components.items.noteeTab

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenu
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Bookmark
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.BookmarkFilled
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FilesPlus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FolderSearch
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Icons
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.explorer_menu_duplicate
import com.melanoxy.noteelus.core.resources.explorer_menu_icon
import com.melanoxy.noteelus.core.resources.explorer_tool_delete
import com.melanoxy.noteelus.core.resources.explorer_tool_rename
import com.melanoxy.noteelus.core.resources.tab_menu_add_favourite
import com.melanoxy.noteelus.core.resources.tab_menu_remove_favourite
import com.melanoxy.noteelus.core.resources.tab_menu_reveal
import org.jetbrains.compose.resources.stringResource

// What a tab's menu does to its note: the explorer's rename, duplicate and delete, its favourite,
// and showing it in the explorer. Closing a tab is not there: a tab is a note of the open folder, and the app
// has no tab to close yet
enum class NoteTabMenuAction { Rename, ChangeIcon, ToggleFavourite, Reveal, Duplicate, Delete }

// The explorer's action that does it to that note
fun NoteTabMenuAction.forNote(noteId: Long): ActionBarAction = when (this) {
    NoteTabMenuAction.Rename -> ActionBarAction.RenameNote(noteId)
    NoteTabMenuAction.ChangeIcon -> ActionBarAction.OpenNoteIconPicker(listOf(noteId))
    NoteTabMenuAction.ToggleFavourite -> ActionBarAction.ToggleFavouriteNote(noteId)
    NoteTabMenuAction.Reveal -> ActionBarAction.RevealNote(noteId)
    NoteTabMenuAction.Duplicate -> ActionBarAction.DuplicateNote(noteId)
    NoteTabMenuAction.Delete -> ActionBarAction.DeleteNote(noteId)
}

// The entries of a tab's menu, in two groups, Supprimer last
@Composable
internal fun noteTabMenuEntries(tab: NoteTabStateItem, onAction: (NoteTabMenuAction) -> Unit): List<NoteeMenuEntry> = listOf(
    NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_rename), ActionbarIconPack.Pencil) { onAction(NoteTabMenuAction.Rename) },
    NoteeMenuEntry.Action(stringResource(Res.string.explorer_menu_icon), ActionbarIconPack.Icons) { onAction(NoteTabMenuAction.ChangeIcon) },
    NoteeMenuEntry.Action(
        stringResource(if (tab.isFavorite) Res.string.tab_menu_remove_favourite else Res.string.tab_menu_add_favourite),
        if (tab.isFavorite) ActionbarIconPack.BookmarkFilled else ActionbarIconPack.Bookmark,
    ) { onAction(NoteTabMenuAction.ToggleFavourite) },
    NoteeMenuEntry.Action(stringResource(Res.string.tab_menu_reveal), ActionbarIconPack.FolderSearch) { onAction(NoteTabMenuAction.Reveal) },
    NoteeMenuEntry.Action(stringResource(Res.string.explorer_menu_duplicate), ActionbarIconPack.FilesPlus) { onAction(NoteTabMenuAction.Duplicate) },
    NoteeMenuEntry.Divider,
    NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_delete), ActionbarIconPack.Trash, isDestructive = true) {
        onAction(NoteTabMenuAction.Delete)
    },
)

// A tab and its menu, which opens where a right click or a finger's long press was. Neither
// chooses the tab: the open note stays the open one
@Composable
internal fun TabWithMenu(
    tab: NoteTabStateItem,
    onAction: ((NoteTabMenuAction) -> Unit)?,
    onMenuOpening: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    if (onAction == null) {
        content()
        return
    }
    var isOpen by remember { mutableStateOf(false) }
    // Kept while the menu fades out
    var at by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.onTabMenuGesture { onMenuOpening?.invoke(); at = it; isOpen = true }) {
        content()
        Box(Modifier.matchParentSize()) {
            NoteeMenu(
                expanded = isOpen,
                onDismissRequest = { isOpen = false },
                entries = noteTabMenuEntries(tab, onAction),
                at = at,
            )
        }
    }
}

// A right click, or a finger held still for the long press: seen before the tab's own click, and
// taken from it, so that the tab is not chosen
private fun Modifier.onTabMenuGesture(onMenu: (Offset) -> Unit): Modifier = pointerInput(Unit) {
    // Every press is looked at, as the pane's menus do: the first down of a gesture is the primary
    // button's only
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val down = event.changes.firstOrNull()
            if (event.type != PointerEventType.Press || down == null) continue
            if (event.buttons.isSecondaryPressed) {
                down.consume()
                onMenu(down.position)
            } else if (down.type == PointerType.Touch) {
                val isHeld = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) return@withTimeoutOrNull false
                        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) return@withTimeoutOrNull false
                    }
                    @Suppress("UNREACHABLE_CODE")
                    false
                } == null
                if (isHeld) {
                    onMenu(down.position)
                    // The finger's lift does not choose the tab
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) break
                    }
                }
            }
        }
    }
}
