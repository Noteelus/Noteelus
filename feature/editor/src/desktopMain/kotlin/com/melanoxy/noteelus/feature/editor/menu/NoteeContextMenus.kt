@file:OptIn(ExperimentalFoundationApi::class)

package com.melanoxy.noteelus.feature.editor.menu

import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenu
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.menu.commandKeysName
import com.melanoxy.noteelus.feature.editor.items.LocalEditorTextMenus

import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.ContextMenuRepresentation
import androidx.compose.foundation.ContextMenuState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalContextMenuRepresentation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.LocalTextContextMenu
import androidx.compose.foundation.text.TextContextMenu
import androidx.compose.foundation.text.TextContextMenuArea
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ClipboardPaste
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Cut
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Files
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.SelectAll
import com.melanoxy.noteelus.feature.pane.LocalPaneTextMenus
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.menu_text_copy
import com.melanoxy.noteelus.core.resources.menu_text_cut
import com.melanoxy.noteelus.core.resources.menu_text_paste
import com.melanoxy.noteelus.core.resources.menu_text_select_all
import org.jetbrains.compose.resources.stringResource

// Compose's own menus on the desktop take the app's look and language: the editor's, the fields',
// the selectable texts'. Set once at the root of the window
@Composable
fun ProvideNoteeContextMenus(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalContextMenuRepresentation provides NoteeContextMenuRepresentation,
        LocalTextContextMenu provides NoteeTextContextMenu,
        content = content,
    )
}

// An entry of Compose's menus that carries the app's icon and shortcut
internal class NoteeContextMenuItem(
    label: String,
    val icon: ImageVector?,
    val shortcut: String?,
    onClick: () -> Unit,
) : ContextMenuItem(label, onClick)

// An entry of Compose's menus that carries any NoteeMenuEntry (submenus, dividers, destructive rows)
internal class NoteeEntryContextMenuItem(val entry: NoteeMenuEntry) : ContextMenuItem("", {})

private fun ContextMenuItem.toEntry(): NoteeMenuEntry = when (this) {
    is NoteeEntryContextMenuItem -> entry
    is NoteeContextMenuItem -> NoteeMenuEntry.Action(label, icon, shortcut, onClick = onClick)
    else -> NoteeMenuEntry.Action(label, onClick = onClick)
}

// What the last open menu showed: the menu fades out with its entries, where it was
private class LastContextMenu(var at: Offset = Offset.Zero, var entries: List<NoteeMenuEntry> = emptyList())

// Any of Compose's menus, drawn as the app's menu where the right click was
internal object NoteeContextMenuRepresentation : ContextMenuRepresentation {
    @Composable
    override fun Representation(state: ContextMenuState, items: () -> List<ContextMenuItem>) {
        val status = state.status
        val last = remember { LastContextMenu() }
        if (status is ContextMenuState.Status.Open) {
            last.at = status.rect.topLeft
            last.entries = items().map { it.toEntry() }
        }
        NoteeMenu(
            expanded = status is ContextMenuState.Status.Open,
            onDismissRequest = { state.status = ContextMenuState.Status.Closed },
            entries = last.entries,
            at = last.at,
        )
    }
}

// The labels of the text entries, in the app's language
private class TextMenuLabels(val cut: String, val copy: String, val paste: String, val selectAll: String)

@Composable
private fun textMenuLabels() = TextMenuLabels(
    cut = stringResource(Res.string.menu_text_cut),
    copy = stringResource(Res.string.menu_text_copy),
    paste = stringResource(Res.string.menu_text_paste),
    selectAll = stringResource(Res.string.menu_text_select_all),
)

// The entries a text offers now, those it can do only. Tout sélectionner is left out in the pane,
// whose menu holds the item's entries too
private fun textEntries(manager: TextContextMenu.TextManager, labels: TextMenuLabels, withSelectAll: Boolean) =
    listOfNotNull(
        entry({ manager.cut }, labels.cut, ActionbarIconPack.Cut, 'X'),
        entry({ manager.copy }, labels.copy, ActionbarIconPack.Files, 'C'),
        entry({ manager.paste }, labels.paste, ActionbarIconPack.ClipboardPaste, 'V'),
        if (withSelectAll) entry({ manager.selectAll }, labels.selectAll, ActionbarIconPack.SelectAll, 'A') else null,
    )

// Paste asks the system's clipboard whether it holds text, and the system may refuse to open it: the
// entry is then left out, and the menu still opens
private fun entry(action: () -> TextContextMenu.Action?, label: String, icon: ImageVector, letter: Char): NoteeMenuEntry.Action? =
    runCatching(action).getOrNull()?.takeIf { it.enabled }?.let { available ->
        NoteeMenuEntry.Action(label, icon, commandKeysName(letter), onClick = available.execute)
    }

// The menu of a selectable text or a text field. In the rendered pane, the area's menu holds its
// entries and it opens none of its own, so a right click there shows one menu
internal object NoteeTextContextMenu : TextContextMenu {
    @Composable
    override fun Area(textManager: TextContextMenu.TextManager, state: ContextMenuState, content: @Composable () -> Unit) {
        val labels = textMenuLabels()
        val paneMenus = LocalPaneTextMenus.current
        if (paneMenus != null) {
            val latestLabels by rememberUpdatedState(labels)
            val source = remember(textManager, paneMenus) {
                {
                    textEntries(textManager, latestLabels, withSelectAll = false).map { item ->
                        if (item.label == latestLabels.paste) {
                            item.copy(onClick = { if (!paneMenus.handlePaste()) item.onClick() })
                        } else {
                            item
                        }
                    }
                }
            }
            DisposableEffect(paneMenus, source) {
                paneMenus.add(source)
                onDispose { paneMenus.remove(source) }
            }
            // The same box as Compose's own menu area, so that the text is laid out as before
            Box(propagateMinConstraints = true) { content() }
        } else {
            val editorMenus = LocalEditorTextMenus.current
            TextContextMenuArea(
                textManager = textManager,
                items = {
                    buildList {
                        textEntries(textManager, labels, withSelectAll = true).forEach { entry ->
                            add(NoteeContextMenuItem(entry.label, entry.icon, entry.shortcut, entry.onClick))
                        }
                        val extra = editorMenus?.invoke().orEmpty()
                        if (extra.isNotEmpty()) {
                            add(NoteeEntryContextMenuItem(NoteeMenuEntry.Divider))
                            extra.forEach { add(NoteeEntryContextMenuItem(it)) }
                        }
                    }
                },
                state = state,
                content = content,
            )
        }
    }
}
