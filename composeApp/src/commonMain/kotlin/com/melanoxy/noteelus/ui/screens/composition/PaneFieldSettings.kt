package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable.NoteeFieldSettingsDialog
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable.NoteeFieldSettingsUiState
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Variable
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_field_settings
import org.jetbrains.compose.resources.stringResource

// The settings dialog of the field that is open, if one is: one at a time. It is drawn by the screen,
// outside the list of items, since the app's dialog measures the room around it
internal class PaneFieldDialogs {
    var open by mutableStateOf<NoteeFieldSettingsUiState?>(null)
}

internal val LocalPaneFieldDialogs = staticCompositionLocalOf<PaneFieldDialogs?> { null }

// The entry a field adds to its item's menu: « Réglages du champ » opens its dialog
@Composable
internal fun paneFieldMenuEntries(item: CompositionItem): List<NoteeMenuEntry> {
    val dialogs = LocalPaneFieldDialogs.current
    val settings = (item as? CompositionItem.Variable)?.uiState?.settings
    if (settings == null || dialogs == null) return emptyList()
    return listOf(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.composition_field_settings),
            icon = ToolbarIconPack.Variable,
            onClick = { dialogs.open = settings },
        )
    )
}

// The dialog of the open field, where the screen draws its dialogs
@Composable
internal fun PaneFieldDialogHost(dialogs: PaneFieldDialogs) {
    dialogs.open?.let { settings -> NoteeFieldSettingsDialog(state = settings, onDismiss = { dialogs.open = null }) }
}
