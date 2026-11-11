package com.melanoxy.noteelus.ui.components.fileTree

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.ui.components.items.NoteeOutlinedTextField
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ClipboardPaste
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Cut
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Files
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FolderPlus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Palette
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.ui.icons.noteeiconpack.FilePlus2
import com.melanoxy.noteelus.ui.screens.settings.SettingsAccentDots
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.containerSwatchOf
import kotlinx.coroutines.flow.MutableStateFlow
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.container_color_grey
import noteelus.composeapp.generated.resources.explorer_menu_color
import noteelus.composeapp.generated.resources.explorer_menu_new_note
import noteelus.composeapp.generated.resources.explorer_tool_copy
import noteelus.composeapp.generated.resources.explorer_tool_cut
import noteelus.composeapp.generated.resources.explorer_tool_delete
import noteelus.composeapp.generated.resources.explorer_tool_new_folder
import noteelus.composeapp.generated.resources.explorer_tool_paste
import noteelus.composeapp.generated.resources.explorer_tool_rename
import noteelus.composeapp.generated.resources.dialog_box_hint_container_name
import noteelus.composeapp.generated.resources.settings_accent_blue
import noteelus.composeapp.generated.resources.settings_accent_coral
import noteelus.composeapp.generated.resources.settings_accent_gold
import noteelus.composeapp.generated.resources.settings_accent_green
import noteelus.composeapp.generated.resources.settings_accent_violet
import org.jetbrains.compose.resources.stringResource

// The colours a container can take, in ContainerColor's order, each with its name
@Composable
fun containerSwatches(): List<Pair<Color, String>> = ContainerColor.entries.map { color ->
    containerSwatchOf(color) to stringResource(
        when (color) {
            ContainerColor.Coral -> Res.string.settings_accent_coral
            ContainerColor.Blue -> Res.string.settings_accent_blue
            ContainerColor.Green -> Res.string.settings_accent_green
            ContainerColor.Violet -> Res.string.settings_accent_violet
            ContainerColor.Gold -> Res.string.settings_accent_gold
            ContainerColor.Grey -> Res.string.container_color_grey
        }
    )
}

// Nouveau conteneur's dialog: the name, then the colour dots under it
@Composable
fun ContainerNameAndColorFields(name: MutableStateFlow<String>, color: MutableStateFlow<ContainerColor>) {
    val chosen by color.collectAsState()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        NoteeOutlinedTextField(
            textFieldValueMutableStateFlow = name,
            labelResourceId = Res.string.dialog_box_hint_container_name,
        )
        Column(Modifier.padding(top = MediumPadding)) {
            SettingsAccentDots(containerSwatches(), ContainerColor.entries.indexOf(chosen)) { color.value = ContainerColor.entries[it] }
        }
    }
}

// The menu of a row, on a right click or a long press: what the row can do. Each entry acts on
// that row, whatever the highlight was before
@Composable
fun explorerMenuEntries(
    element: ExplorerElement,
    hasSomethingToPaste: Boolean,
    onAction: (ActionBarAction) -> Unit,
): List<NoteeMenuEntry> {
    fun on(action: ActionBarAction): () -> Unit = {
        onAction(ActionBarAction.ExplorerHighlightChanged(element))
        onAction(action)
    }
    val rename = NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_rename), ActionbarIconPack.Pencil, onClick = on(ActionBarAction.EditExplorerSelectedItem))
    val newNote = NoteeMenuEntry.Action(
        stringResource(Res.string.explorer_menu_new_note), NoteeIconPack.FilePlus2,
        onClick = on(ActionBarAction.CreateNewNoteIn(element.notePlace)),
    )
    val clipboard = listOf(
        NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_copy), ActionbarIconPack.Files, onClick = on(ActionBarAction.CopyExplorerSelectedItem)),
        NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_cut), ActionbarIconPack.Cut, onClick = on(ActionBarAction.CutExplorerSelectedItem)),
        NoteeMenuEntry.Action(
            stringResource(Res.string.explorer_tool_paste), ActionbarIconPack.ClipboardPaste,
            isEnabled = hasSomethingToPaste, onClick = on(ActionBarAction.PasteExplorerSelectedItem),
        ),
    )
    val delete = NoteeMenuEntry.Action(
        stringResource(Res.string.explorer_tool_delete), ActionbarIconPack.Trash,
        isDestructive = true, onClick = on(ActionBarAction.DeleteExplorerSelectedItem),
    )
    val own: List<NoteeMenuEntry> = when (element) {
        is ContainerElement -> listOf(
            rename,
            NoteeMenuEntry.Swatches(
                label = stringResource(Res.string.explorer_menu_color),
                icon = ActionbarIconPack.Palette,
                swatches = containerSwatches(),
                selectedIndex = ContainerColor.entries.indexOf(element.containerEntity.color),
                onSelect = { onAction(ActionBarAction.SetContainerColor(element.id, ContainerColor.entries[it])) },
            ),
            NoteeMenuEntry.Divider,
            NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_new_folder), ActionbarIconPack.FolderPlus, onClick = on(ActionBarAction.CreateNewFolder)),
            newNote,
        )
        is FolderElement -> listOf(rename, NoteeMenuEntry.Divider, newNote)
        is NoteElement -> listOf(rename)
    }
    return own + NoteeMenuEntry.Divider + clipboard + NoteeMenuEntry.Divider + delete
}
