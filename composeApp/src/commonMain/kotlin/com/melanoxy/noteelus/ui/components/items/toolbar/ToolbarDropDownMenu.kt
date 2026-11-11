package com.melanoxy.noteelus.ui.components.items.toolbar

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.window.PopupProperties
import com.melanoxy.noteelus.ui.components.items.menu.NoteeDropdownMenu
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuItem
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun ToolbarDropDownMenu(
    isExpanded: Boolean,
    onExpandChange: (Boolean) -> Unit,
    directAccessToSubMenu: Boolean = false,
    isFocusable: Boolean = true, // false leaves the focus where it was, in the note
    toolbarItems: List<ToolbarItem>
) {
    var expandedSubmenuIndex by remember { mutableStateOf<Int?>(null) }

    NoteeDropdownMenu(
        expanded = isExpanded,
        onDismissRequest = { onExpandChange(false) },
        properties = PopupProperties(focusable = isFocusable),
        containerColor = MaterialTheme.colorScheme.primaryContainer
    ) {

        toolbarItems.forEachIndexed { index, item ->

            if (item.isSpacer) return@forEachIndexed // Skip spacer items

            when {
                // Items with submenu (both direct access and nested)
                item.dropdownItems != null -> {

                    if (directAccessToSubMenu) { // Direct access to submenu from toolbar
                        item.dropdownItems.forEach { dropdownItem ->
                            MenuItemContent(
                                label = dropdownItem.labelResourceId,
                                icon = dropdownItem.icon,
                                iconTint = dropdownItem.iconTint,
                                onClick = {
                                    dropdownItem.action()
                                    onExpandChange(false)
                                }
                            )
                        }
                    } else { // Toolbar item(s) + submenu from overflow menu

                        Box {

                            MenuItemContent(
                                label = item.labelResourceId!!,
                                icon = item.icon,
                                onClick = { expandedSubmenuIndex = index },
                                trailingIcon = {
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null
                                    )
                                }
                            )

                            NoteeDropdownMenu(
                                expanded = expandedSubmenuIndex == index,
                                onDismissRequest = { expandedSubmenuIndex = null },
                                properties = PopupProperties(focusable = isFocusable),
                                modifier = Modifier.align(Alignment.CenterEnd),
                                containerColor = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                item.dropdownItems.forEach { subItem ->
                                    MenuItemContent(
                                        label = subItem.labelResourceId,
                                        icon = subItem.icon,
                                        iconTint = subItem.iconTint,
                                        onClick = {
                                            subItem.action()
                                            onExpandChange(false)
                                            expandedSubmenuIndex = null
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                // Simple toolbar item from overflow menu
                else -> {
                    MenuItemContent(
                        label = item.labelResourceId!!,
                        icon = item.icon,
                        isEnabled = item.isEnabled,
                        onClick = {
                            item.action?.invoke()
                            onExpandChange(false)
                        }
                    )
                }
            }
        }
    }
}

// The toolbar's entries are the app's menu entries, with the label of their resource
@Composable
private fun MenuItemContent(
    label: StringResource,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    isEnabled: Boolean = true,
    onClick: () -> Unit,
    trailingIcon: @Composable (() -> Unit)? = null
) {
    NoteeMenuItem(
        label = stringResource(label),
        icon = icon,
        iconTint = iconTint,
        isEnabled = isEnabled,
        onClick = onClick,
        trailingIcon = trailingIcon
    )
}
