package com.melanoxy.noteelus.ui.components.items.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.melanoxy.noteelus.ui.components.utils.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import com.melanoxy.noteelus.ui.screens.settings.SettingsAccentDots
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import com.melanoxy.noteelus.PlatformOs
import com.melanoxy.noteelus.getPlatform
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.Notee
import kotlin.math.roundToInt

// One line of a menu of the app. The pane's menus (items, rows, columns, titles, pictures) and the
// desktop's text menus are lists of these, so they all look like the toolbar's menu
sealed interface NoteeMenuEntry {

    // A shortcut is the keys that do the same, as « ⌘C »; a destructive entry, as Supprimer, is red
    data class Action(
        val label: String,
        val icon: ImageVector? = null,
        val shortcut: String? = null,
        val isDestructive: Boolean = false,
        val isEnabled: Boolean = true,
        val onClick: () -> Unit,
    ) : NoteeMenuEntry

    // Opens its own entries beside it, as the toolbar's overflow does
    data class SubMenu(
        val label: String,
        val icon: ImageVector? = null,
        val entries: List<NoteeMenuEntry>,
    ) : NoteeMenuEntry

    // A row of colour dots, as Réglages' accents: the one in use ringed in its own colour, null when
    // none is. With a label, the dots follow it on the entry's line, as the explorer's « Couleur »;
    // without, they are a line of their own, as in a table's « Couleur » sub-menu. Choosing one
    // closes the menu, as an entry does
    data class Swatches(
        val label: String? = null,
        val icon: ImageVector? = null,
        val swatches: List<Pair<Color, String>>, // each colour and its name, for a screen reader
        val selectedIndex: Int?,
        val onSelect: (Int) -> Unit,
    ) : NoteeMenuEntry

    data object Divider : NoteeMenuEntry
}

// The keys of a shortcut as a menu names them: Cmd's symbol on the Mac, Ctrl elsewhere. Copy, cut
// and paste are not KeyShortcuts, since the text fields handle those keys themselves
fun commandKeysName(letter: Char): String =
    if (getPlatform().platformOs == PlatformOs.MAC) "⌘$letter" else "Ctrl+$letter"

// A menu of the app. With at, it opens where the pointer was, in the coordinates of its parent, as
// a right click's menu does; without, it opens under its parent, as a button's menu does. Choosing
// an entry closes it first, then does what the entry says
@Composable
fun NoteeMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    entries: List<NoteeMenuEntry>,
    at: Offset? = null,
    isFocusable: Boolean = true,
) {
    if (at == null) {
        NoteeMenuPopup(expanded, onDismissRequest, onDismissRequest, entries, isFocusable)
    } else {
        // A point at the pointer is the anchor: the menu opens below it, or above it near the
        // bottom of the window, as Material's menu does with any anchor
        Box(Modifier.pointAt(at)) {
            NoteeMenuPopup(expanded, onDismissRequest, onDismissRequest, entries, isFocusable)
        }
    }
}

// A box of no size at a point of its parent, whatever size its parent asks for
private fun Modifier.pointAt(at: Offset): Modifier = layout { measurable, constraints ->
    val point = measurable.measure(Constraints.fixed(0, 0))
    layout(constraints.minWidth, constraints.minHeight) {
        point.place(at.x.roundToInt(), at.y.roundToInt())
    }
}

// Material's menu, kept in the composition only while its popup is on the screen, fading in, open or
// fading out, and started afresh at each opening. A menu closed before it had finished fading in
// drops its popup at once, and its animation, cut short, leaves the menu set to open: kept, it would
// show its popup again by itself at its next drawing, to fade it out, and the popup would take the
// keys. Every menu of the app goes through this one, never through DropdownMenu itself
@Composable
fun NoteeDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    properties: PopupProperties = PopupProperties(focusable = true),
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    content: @Composable ColumnScope.() -> Unit,
) {
    var isPopupShown by remember { mutableStateOf(false) }
    if (!expanded && !isPopupShown) return

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        properties = properties,
        containerColor = containerColor,
    ) {
        DisposableEffect(Unit) {
            isPopupShown = true
            onDispose { isPopupShown = false }
        }
        content()
    }
}

@Composable
private fun NoteeMenuPopup(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onChosen: () -> Unit,
    entries: List<NoteeMenuEntry>,
    isFocusable: Boolean,
) {
    var openSubMenu by remember { mutableStateOf<Int?>(null) }

    NoteeDropdownMenu(
        expanded = expanded,
        onDismissRequest = {
            openSubMenu = null
            onDismissRequest()
        },
        properties = PopupProperties(focusable = isFocusable),
    ) {
        entries.forEachIndexed { index, entry ->
            when (entry) {
                is NoteeMenuEntry.Action -> NoteeMenuItem(
                    label = entry.label,
                    icon = entry.icon,
                    isEnabled = entry.isEnabled,
                    shortcut = entry.shortcut,
                    isDestructive = entry.isDestructive,
                    onClick = {
                        openSubMenu = null
                        onChosen()
                        entry.onClick()
                    }
                )

                is NoteeMenuEntry.SubMenu -> Box {
                    NoteeMenuItem(
                        label = entry.label,
                        icon = entry.icon,
                        onClick = { openSubMenu = index },
                        trailingIcon = {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                    )
                    // The sub-menu opens at the entry's right edge, level with it
                    Box(Modifier.matchParentSize()) {
                        Box(Modifier.align(Alignment.TopEnd).size(0.dp)) {
                            NoteeMenuPopup(
                                expanded = openSubMenu == index,
                                onDismissRequest = { openSubMenu = null },
                                onChosen = {
                                    openSubMenu = null
                                    onChosen()
                                },
                                entries = entry.entries,
                                isFocusable = isFocusable,
                            )
                        }
                    }
                }

                is NoteeMenuEntry.Swatches -> NoteeMenuSwatches(entry) { index ->
                    openSubMenu = null
                    onChosen()
                    entry.onSelect(index)
                }

                NoteeMenuEntry.Divider -> HorizontalDivider(
                    modifier = Modifier.padding(vertical = DefaultPadding),
                    color = Notee.colors.divider
                )
            }
        }
    }
}

// A Swatches entry with its label is laid out as a menu item is: the same padding, height, icon and
// label, the dots at the right
@Composable
private fun NoteeMenuSwatches(entry: NoteeMenuEntry.Swatches, onSelect: (Int) -> Unit) {
    val label = entry.label
    if (label == null) NoteeMenuSwatchDots(entry, onSelect) else Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .padding(MenuDefaults.DropdownMenuItemContentPadding),
    ) {
        entry.icon?.let {
            Icon(imageVector = it, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(end = BigPadding),
        )
        SettingsAccentDots(entry.swatches, entry.selectedIndex ?: -1, onSelect)
    }
}

// The dots of a Swatches entry without a label, at the menu's own inner margins and as high as an
// entry, so that they sit level with the entry that opened them. A dot the pointer is on, or that
// has the keyboard's focus, is ringed faintly in its colour; the one in use fully
@Composable
private fun NoteeMenuSwatchDots(entry: NoteeMenuEntry.Swatches, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        entry.swatches.forEachIndexed { index, (color, name) ->
            val interactionSource = remember { MutableInteractionSource() }
            val isHovered by interactionSource.collectIsHoveredAsState()
            val isFocused by interactionSource.collectIsFocusedAsState()
            val isLit = index == entry.selectedIndex
            val ring = when {
                isLit -> color
                isHovered || isFocused -> color.copy(alpha = 0.45f)
                else -> Color.Transparent
            }
            Box(
                Modifier.size(22.dp)
                    .border(1.5.dp, ring, CircleShape)
                    .padding(3.5.dp)
                    .clip(CircleShape)
                    .background(color)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .hoverable(interactionSource)
                    .semantics { selected = isLit; contentDescription = name }
                    .clickable(interactionSource = interactionSource, role = Role.Button) { onSelect(index) }
            )
        }
    }
}

// One entry: its icon in the accent, its label, and at the right its shortcut or an arrow. The
// toolbar's menu draws its entries with it too. A lit entry is the one Enter takes, in a menu the
// keys go through while the focus stays in a text, as the editor's suggestions
@Composable
internal fun NoteeMenuItem(
    label: String,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    isEnabled: Boolean = true,
    shortcut: String? = null,
    isDestructive: Boolean = false,
    isLit: Boolean = false,
    onClick: () -> Unit,
    trailingIcon: @Composable (() -> Unit)? = null
) {
    DropdownMenuItem(
        // Lit as Material lights an entry the keyboard has reached: its focus layer, a tenth of its text
        modifier = if (isLit) Modifier.background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.1f)) else Modifier,
        enabled = isEnabled,
        text = {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(label)
                if (shortcut != null) Text(
                    text = shortcut,
                    modifier = Modifier.padding(start = BigPadding),
                    color = Notee.colors.textMuted
                )
                trailingIcon?.invoke()
            }
        },
        onClick = onClick,
        leadingIcon = icon?.let { vector ->
            {
                Icon(
                    imageVector = vector,
                    contentDescription = null,
                    tint = if (isDestructive) Notee.colors.error else iconTint ?: MaterialTheme.colorScheme.primary
                )
            }
        },
        colors = if (isDestructive) {
            MenuDefaults.itemColors(textColor = Notee.colors.error, leadingIconColor = Notee.colors.error)
        } else {
            MenuDefaults.itemColors()
        }
    )
}
