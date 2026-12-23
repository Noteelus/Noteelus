package com.melanoxy.noteelus.ui.components.items.toolbar

import androidx.compose.ui.graphics.vector.ImageVector
import com.melanoxy.noteelus.data.local.domain.model.KeyShortcut
import org.jetbrains.compose.resources.StringResource

data class ToolbarItem(
    val isSpacer: Boolean = false,
    val icon: ImageVector?= null,
    val labelResourceId: StringResource? = null,
    val action: (() -> Unit)? = null,
    val dropdownItems: List<DropDownItem>? = null,
    val isEnabled: Boolean = true,
    val shortcut: KeyShortcut? = null, // the keys that do the same, which a desktop tooltip names
    val onSelectCustomColorHex: ((String) -> Unit)? = null,
)
