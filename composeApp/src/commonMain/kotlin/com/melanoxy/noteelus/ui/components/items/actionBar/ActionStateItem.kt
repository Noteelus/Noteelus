package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.StringResource

enum class ActionPanelSlot {
    Direct,
    InExplorerToolbar,
    ExportMenu,
    Share,
}

data class ActionStateItem(
    val imageVector: ImageVector,
    val labelResourceId: StringResource? = null,
    // Under the icon in the phone drawer, where the full label would not fit
    val shortLabelResourceId: StringResource? = null,
    val iconTint: Color? = null,
    // A place of the app (« Fichiers ») rather than an action on the open note: the bars give it a
    // place of its own (FilesEntry.kt)
    val isAPlace: Boolean = false,
    val panelSlot: ActionPanelSlot = ActionPanelSlot.Direct,
    val onClick: (() -> Unit)? = null
)
