package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeWhiteboard.NoteeWhiteboardPreview
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.icons.WhiteboardIcons
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.whiteboard_settings
import org.jetbrains.compose.resources.stringResource

internal class PaneWhiteboardPanels {
    var openKey by mutableStateOf<String?>(null)
}

internal val LocalPaneWhiteboardPanels = staticCompositionLocalOf<PaneWhiteboardPanels?> { null }

@Composable
internal fun paneWhiteboardMenuEntries(item: CompositionItem): List<NoteeMenuEntry> {
    val panels = LocalPaneWhiteboardPanels.current
    if (item !is CompositionItem.Whiteboard || item.uiState.settings == null || panels == null) return emptyList()
    return listOf(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.whiteboard_settings),
            icon = WhiteboardIcons.Whiteboard,
            onClick = { panels.openKey = item.key },
        ),
    )
}

@Composable
internal fun PaneWhiteboard(item: CompositionItem.Whiteboard, onEditInEditor: ((String) -> Unit)?) {
    val panels = LocalPaneWhiteboardPanels.current
    val settings = item.uiState.settings
    if (panels == null || settings == null) {
        NoteeWhiteboardPreview(uiState = item.uiState)
        return
    }
    val blocks = LocalPaneBlocks.current
    val isOpen = panels.openKey == item.key
    NoteeWhiteboardPreview(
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
