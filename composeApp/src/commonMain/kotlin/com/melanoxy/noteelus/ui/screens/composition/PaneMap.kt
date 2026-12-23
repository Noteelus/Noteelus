package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeMap.NoteeMap
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.World
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_map_settings
import org.jetbrains.compose.resources.stringResource

// Which map of the pane has its settings panel open: one at a time, by the item's key
internal class PaneMapPanels {
    var openKey by mutableStateOf<String?>(null)
}

internal val LocalPaneMapPanels = staticCompositionLocalOf<PaneMapPanels?> { null }

// The entry a map adds to its item's context menu: « Réglages de la carte » opens its settings panel
@Composable
internal fun paneMapMenuEntries(item: CompositionItem): List<NoteeMenuEntry> {
    val panels = LocalPaneMapPanels.current
    if (item !is CompositionItem.Map || item.uiState.settings == null || panels == null) return emptyList()
    return listOf(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.composition_map_settings),
            icon = ToolbarIconPack.World,
            onClick = { panels.openKey = item.key },
        ),
    )
}

@Composable
internal fun PaneMap(item: CompositionItem.Map, onEditInEditor: ((String) -> Unit)?) {
    val panels = LocalPaneMapPanels.current
    val settings = item.uiState.settings
    if (panels == null || settings == null) {
        NoteeMap(uiState = item.uiState)
        return
    }
    val blocks = LocalPaneBlocks.current
    val isOpen = panels.openKey == item.key
    NoteeMap(
        uiState = item.uiState,
        isSettingsOpen = isOpen,
        onSettingsOpenChange = { open ->
            if (open) panels.openKey = item.key
            else if (panels.openKey == item.key) panels.openKey = null
        },
        onEditData = {
            panels.openKey = null
            onEditInEditor?.invoke(item.key)
        },
        onDelete = blocks?.let { b ->
            {
                panels.openKey = null
                b.onDelete(item.key)
            }
        },
    )
}
