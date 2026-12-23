package com.melanoxy.noteelus.ui.components.items.toolbar

import androidx.compose.runtime.Composable
import com.melanoxy.noteelus.data.local.domain.model.keysName
import com.melanoxy.noteelus.core.common.getPlatform
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenu
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.common.platformIsDesktop
import org.jetbrains.compose.resources.stringResource

// The toolbar's menus are the app's menu: under a button, the entries of a drop-down (Couleur's
// colours, directAccessToSubMenu), or under « ⋮ » the buttons that did not fit, with the keys that
// do the same on the desktop, as their tooltips name them
@Composable
fun ToolbarDropDownMenu(
    isExpanded: Boolean,
    onExpandChange: (Boolean) -> Unit,
    directAccessToSubMenu: Boolean = false,
    isFocusable: Boolean = true, // false leaves the focus where it was, in the note
    toolbarItems: List<ToolbarItem>
) {
    val entries = toolbarItems.filterNot { it.isSpacer }.flatMap { item ->
        val dropdownItems = item.dropdownItems
        val customColorHex = item.onSelectCustomColorHex
        val mappedEntries: List<NoteeMenuEntry> = if (dropdownItems != null) {
            buildList {
                addAll(dropdownItems.map { it.toEntry() })
                if (customColorHex != null) {
                    add(NoteeMenuEntry.Divider)
                    add(
                        NoteeMenuEntry.Swatches(
                            swatches = emptyList(),
                            selectedIndex = null,
                            onSelect = {},
                            onSelectCustomHex = customColorHex,
                        )
                    )
                }
            }
        } else emptyList()
        when {
            dropdownItems != null && directAccessToSubMenu -> mappedEntries
            dropdownItems != null -> listOf(
                NoteeMenuEntry.SubMenu(
                    label = stringResource(item.labelResourceId!!),
                    icon = item.icon,
                    entries = mappedEntries,
                )
            )
            else -> listOf(
                NoteeMenuEntry.Action(
                    label = stringResource(item.labelResourceId!!),
                    icon = item.icon,
                    shortcut = item.shortcut?.takeIf { platformIsDesktop() }?.keysName(getPlatform().platformOs),
                    isEnabled = item.isEnabled,
                    onClick = { item.action?.invoke() },
                )
            )
        }
    }
    NoteeMenu(
        expanded = isExpanded,
        onDismissRequest = { onExpandChange(false) },
        entries = entries,
        isFocusable = isFocusable,
    )
}

@Composable
private fun DropDownItem.toEntry() = NoteeMenuEntry.Action(
    label = stringResource(labelResourceId),
    icon = icon,
    iconTint = iconTint,
    onClick = action,
)
