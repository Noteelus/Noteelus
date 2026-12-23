package com.melanoxy.noteelus.ui.components.items.menu

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import com.melanoxy.noteelus.ui.components.items.colorPicker.NoteeAddColorDot
import com.melanoxy.noteelus.ui.components.items.colorPicker.NoteeCustomColorPickerCard
import com.melanoxy.noteelus.core.designsystem.theme.LocalCustomColorPalette
import com.melanoxy.noteelus.core.designsystem.theme.colorToHex
import com.melanoxy.noteelus.core.designsystem.theme.hexToArgb
import com.melanoxy.noteelus.core.common.normalizeHexColor
import com.melanoxy.noteelus.core.designsystem.theme.parseHexColor
import com.melanoxy.noteelus.core.designsystem.theme.swatchBorderColor
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import com.melanoxy.noteelus.core.common.PlatformCategory
import com.melanoxy.noteelus.core.common.PlatformOs
import com.melanoxy.noteelus.core.common.getPlatform
import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// One line of a menu of the app. The pane's menus (items, rows, columns, titles, pictures), the
// explorer's, the toolbar's and the desktop's text menus are lists of these, so they all look alike
sealed interface NoteeMenuEntry {

    // A shortcut is the keys that do the same, as « ⌘C »; a destructive entry, as Supprimer, is red.
    // An icon with a tint of its own keeps it, as the toolbar's text colours
    data class Action(
        val label: String,
        val icon: ImageVector? = null,
        val shortcut: String? = null,
        val isDestructive: Boolean = false,
        val isEnabled: Boolean = true,
        val iconTint: Color? = null,
        val dotColor: Color? = null,
        val trailingAction: TrailingAction? = null,
        val onClick: () -> Unit,
    ) : NoteeMenuEntry {
        data class TrailingAction(
            val icon: ImageVector,
            val label: String,
            val isDestructive: Boolean = false,
            val visibleOnHoverOnly: Boolean = true,
            val dismissOnClick: Boolean = true,
            val testTag: String? = null,
            val onClick: () -> Unit,
        )
    }

    // Opens its own entries beside it, when the pointer rests on it or on a click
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
        val selectedCustomHex: String? = null,
        val onSelectCustomHex: ((String) -> Unit)? = null,
    ) : NoteeMenuEntry

    // A row of icon buttons, as the toolbar's marks at the top of a selection's menu: each one names
    // itself and its keys in a tooltip. Choosing one closes the menu, as an entry does
    data class Buttons(val buttons: List<Button>) : NoteeMenuEntry {
        data class Button(val label: String, val icon: ImageVector, val shortcut: String? = null, val onClick: () -> Unit)
    }

    data object Divider : NoteeMenuEntry
}

private val NoteeMenuEntry.icon: ImageVector?
    get() = when (this) {
        is NoteeMenuEntry.Action -> icon
        is NoteeMenuEntry.SubMenu -> icon
        is NoteeMenuEntry.Swatches -> icon
        // Its icons are its own: the words of the other entries keep their place
        is NoteeMenuEntry.Buttons -> null
        NoteeMenuEntry.Divider -> null
    }

// The keys of a shortcut as a menu names them: Cmd's symbol on the Mac, Ctrl elsewhere. Copy, cut
// and paste are not KeyShortcuts, since the text fields handle those keys themselves
fun commandKeysName(letter: Char): String =
    if (getPlatform().platformOs == PlatformOs.MAC) "⌘$letter" else "Ctrl+$letter"

// ---- THE LOOK ----

// What changes between a pointer and a finger: a pointer is precise, so a desktop's entries are as
// compact as its other lists; a finger needs a target of 48 dp and larger words
@Immutable
internal class NoteeMenuSizes(
    val entryHeight: Dp,
    val labelSize: TextUnit,
    val shortcutSize: TextUnit,
    val iconSize: Dp,
    val dotSize: Dp, // a colour dot with its ring
    val maxWidth: Dp, // longer words end in « … »
)

internal val PointerMenuSizes = NoteeMenuSizes(
    entryHeight = 32.dp, labelSize = 13.sp, shortcutSize = 12.sp, iconSize = 16.dp, dotSize = 22.dp, maxWidth = 300.dp,
)
internal val TouchMenuSizes = NoteeMenuSizes(
    entryHeight = 48.dp, labelSize = 15.sp, shortcutSize = 13.sp, iconSize = 20.dp, dotSize = 26.dp, maxWidth = 320.dp,
)

internal val LocalNoteeMenuSizes = staticCompositionLocalOf {
    if (getPlatform().platformCategory == PlatformCategory.MOBILE) TouchMenuSizes else PointerMenuSizes
}

// The measures every menu shares, in both themes and on every platform (docs/design/menus.md)
internal object NoteeMenuLook {
    val CornerRadius = 10.dp // Réglages' cards
    val Inset = 4.dp // between the container's edge and a lit entry, on every side
    val LitRadius = CornerRadius - Inset // so that a lit entry's corners follow the container's
    val EntryPadding = 10.dp // inside an entry, before its icon and after its last word
    val IconGap = 10.dp
    val MinWidth = 180.dp
    val Border = 0.5.dp // Réglages' hairline
    val Shadow = 8.dp
    // A long menu scrolls rather than touch the window's top and bottom. Material keeps a menu 48 dp
    // from both edges when it can, and a menu taller than that fell back to the window's very top,
    // under a phone's status bar: it is cut short of that, with a little to spare
    val WindowMargin = 50.dp
    val TouchTarget = 44.dp // the least a finger's target is, in each direction
    val HoverDelayMillis = 120L // the pointer passing over a sub-menu's entry on its way opens nothing
    val SubMenuCloseDelayMillis = 40L // brief diagonal grace before closing an open sub-menu when moving to another row
}

// The style of a menu's words: Inter, as the rest of the app, at Réglages' weight
@Composable
private fun menuText(size: TextUnit, color: Color, weight: FontWeight = FontWeight.Normal): TextStyle =
    NoteeStyle().copy(fontSize = size, lineHeight = size * 1.3f, fontWeight = weight, color = color, letterSpacing = 0.sp)

// Material keeps 8 dp above the first entry and under the last: a menu of the app keeps its inset
// on every side, so that a lit entry sits as far from each edge of the container
private fun Modifier.insetVertically(): Modifier = layout { measurable, constraints ->
    val extra = (8.dp - NoteeMenuLook.Inset).roundToPx()
    val placeable = measurable.measure(
        constraints.copy(
            minHeight = constraints.minHeight + extra * 2,
            maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight + extra * 2 else Constraints.Infinity,
        )
    )
    layout(placeable.width, (placeable.height - extra * 2).coerceAtLeast(0)) { placeable.place(0, -extra) }
}

// ---- THE MENU ----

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

// The container of every menu of the app: Material's popup, which places it, moves the focus with
// the arrows and fades it in, in the app's own card. It is kept in the composition only while its
// popup is on the screen, fading in, open or fading out, and started afresh at each opening. A menu
// closed before it had finished fading in drops its popup at once, and its animation, cut short,
// leaves the menu set to open: kept, it would show its popup again by itself at its next drawing, to
// fade it out, and the popup would take the keys. Every menu of the app goes through this one,
// never through DropdownMenu itself
@Composable
fun NoteeDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    properties: PopupProperties = PopupProperties(focusable = true),
    content: @Composable ColumnScope.() -> Unit,
) {
    var isPopupShown by remember { mutableStateOf(false) }
    if (!expanded && !isPopupShown) return

    val sizes = LocalNoteeMenuSizes.current
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val maxHeight = (windowHeight - NoteeMenuLook.WindowMargin * 2).coerceAtLeast(sizes.entryHeight * 3)
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        // As wide as its longest entry, between these two
        modifier = modifier
            .widthIn(min = NoteeMenuLook.MinWidth, max = sizes.maxWidth)
            .heightIn(max = maxHeight)
            .insetVertically(),
        offset = offset,
        properties = properties,
        shape = RoundedCornerShape(NoteeMenuLook.CornerRadius),
        containerColor = Notee.colors.menuBg,
        tonalElevation = 0.dp,
        shadowElevation = NoteeMenuLook.Shadow,
        border = BorderStroke(NoteeMenuLook.Border, Notee.colors.menuBorder),
    ) {
        DisposableEffect(Unit) {
            isPopupShown = true
            onDispose { isPopupShown = false }
        }
        content()
    }
}

// A line between two groups of entries, as Réglages' between two rows
@Composable
internal fun NoteeMenuDivider(onHover: (Boolean) -> Unit = {}) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    LaunchedEffect(isHovered) { onHover(isHovered) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .hoverable(interactionSource)
            .padding(horizontal = NoteeMenuLook.Inset + NoteeMenuLook.EntryPadding, vertical = NoteeMenuLook.Inset),
    ) {
        HorizontalDivider(
            thickness = NoteeMenuLook.Border,
            color = Notee.colors.menuBorder,
        )
    }
}

// A menu's entries, its sub-menus beside it. A sub-menu opens when the pointer rests on its entry,
// on a click, or on → from the keys; ← or Esc closes it
@Composable
private fun NoteeMenuPopup(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onChosen: () -> Unit,
    entries: List<NoteeMenuEntry>,
    isFocusable: Boolean,
    isSubMenu: Boolean = false,
) {
    var openSubMenu by remember { mutableStateOf<Int?>(null) }
    var openCustomPickers by remember { mutableIntStateOf(0) }
    // A sub-menu opened by a click or the keys takes them; one the pointer opened leaves them here
    // and lets the pointer go on over this menu: an open popup that takes the keys holds the pointer
    // too, and the pointer could no longer close it by resting on another entry
    var subMenuTakesKeys by remember { mutableStateOf(false) }
    // The entry the pointer rests on: once it has stayed there a moment, its sub-menu opens, or the
    // sub-menu of another entry closes quickly without resetting while sweeping across rows
    var hovered by remember { mutableStateOf<Int?>(null) }
    val hoveringOtherEntry = openSubMenu != null && hovered != null && hovered != openSubMenu
    LaunchedEffect(openSubMenu, hoveringOtherEntry) {
        if (!hoveringOtherEntry) return@LaunchedEffect
        delay(NoteeMenuLook.SubMenuCloseDelayMillis)
        val current = hovered
        if (current != null && current != openSubMenu) {
            subMenuTakesKeys = false
            openSubMenu = current.takeIf { entries.getOrNull(it) is NoteeMenuEntry.SubMenu }
        }
    }
    LaunchedEffect(hovered) {
        val index = hovered ?: return@LaunchedEffect
        if (entries.getOrNull(index) !is NoteeMenuEntry.SubMenu) return@LaunchedEffect
        if (openSubMenu == index) return@LaunchedEffect
        delay(NoteeMenuLook.HoverDelayMillis)
        subMenuTakesKeys = false
        openSubMenu = index
    }
    // When one entry has an icon or dot, the words of all of them start at the same place
    val reservesIcon = entries.any { it.icon != null || (it as? NoteeMenuEntry.Action)?.dotColor != null }
    val reservesTrailing = entries.any { (it as? NoteeMenuEntry.Action)?.trailingAction != null }

    NoteeDropdownMenu(
        expanded = expanded,
        onDismissRequest = {
            openSubMenu = null
            onDismissRequest()
        },
        // A sub-menu's first entry is level with the entry that opened it
        offset = if (isSubMenu) DpOffset(0.dp, -(NoteeMenuLook.Inset + NoteeMenuLook.Border)) else DpOffset(0.dp, 0.dp),
        modifier = if (isSubMenu) Modifier.onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft) {
                onDismissRequest()
                true
            } else false
        } else Modifier,
        properties = PopupProperties(focusable = isFocusable || openCustomPickers > 0),
    ) {
        entries.forEachIndexed { index, entry ->
            val onHover = { isOver: Boolean ->
                if (isOver) hovered = index else if (hovered == index) hovered = null
            }
            when (entry) {
                is NoteeMenuEntry.Action -> NoteeMenuItem(
                    label = entry.label,
                    icon = entry.icon,
                    iconTint = entry.iconTint,
                    dotColor = entry.dotColor,
                    isEnabled = entry.isEnabled,
                    shortcut = entry.shortcut,
                    isDestructive = entry.isDestructive,
                    reservesIcon = reservesIcon,
                    trailingAction = entry.trailingAction,
                    reservesTrailing = reservesTrailing,
                    onHover = onHover,
                    onTrailingClick = entry.trailingAction?.let { trailing ->
                        {
                            if (trailing.dismissOnClick) {
                                openSubMenu = null
                                onChosen()
                            }
                            trailing.onClick()
                        }
                    },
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
                        hasSubMenu = true,
                        isLit = openSubMenu == index,
                        reservesIcon = reservesIcon,
                        onHover = onHover,
                        onClick = {
                            subMenuTakesKeys = true
                            openSubMenu = index
                        },
                    )
                    // The sub-menu opens at the entry's right edge, level with it
                    Box(Modifier.matchParentSize()) {
                        Box(Modifier.align(Alignment.TopEnd).size(0.dp)) {
                            if (openSubMenu == index) {
                                NoteeMenuPopup(
                                    expanded = true,
                                    onDismissRequest = { openSubMenu = null },
                                    onChosen = {
                                        openSubMenu = null
                                        onChosen()
                                    },
                                    entries = entry.entries,
                                    isFocusable = isFocusable && subMenuTakesKeys,
                                    isSubMenu = true,
                                )
                            }
                        }
                    }
                }

                is NoteeMenuEntry.Swatches -> NoteeMenuSwatches(
                    entry = entry,
                    reservesIcon = reservesIcon,
                    onHover = onHover,
                    onSelect = { index ->
                        openSubMenu = null
                        onChosen()
                        entry.onSelect(index)
                    },
                    onSelectCustom = { hex ->
                        openSubMenu = null
                        onChosen()
                        entry.onSelectCustomHex?.invoke(hex)
                    },
                    onCustomPickerVisibilityChanged = { visible ->
                        openCustomPickers = (openCustomPickers + if (visible) 1 else -1).coerceAtLeast(0)
                    },
                )

                is NoteeMenuEntry.Buttons -> NoteeMenuButtons(entry, onHover) { button ->
                    openSubMenu = null
                    onChosen()
                    button.onClick()
                }

                NoteeMenuEntry.Divider -> NoteeMenuDivider(onHover)
            }
        }
    }
}

// A Swatches entry with its label is laid out as an entry is: the same height, icon and label, the
// dots at the right. Without, the dots start where the words of the entries do. With a finger the
// dots are too many to be 44 dp each on one line: they wrap, under the label if there is one
@Composable
private fun NoteeMenuSwatches(
    entry: NoteeMenuEntry.Swatches,
    reservesIcon: Boolean,
    onHover: (Boolean) -> Unit,
    onSelect: (Int) -> Unit,
    onSelectCustom: (String) -> Unit,
    onCustomPickerVisibilityChanged: (Boolean) -> Unit = {},
) {
    val sizes = LocalNoteeMenuSizes.current
    val palette = LocalCustomColorPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var showCustomPicker by remember { mutableStateOf(false) }
    DisposableEffect(showCustomPicker) {
        if (showCustomPicker) onCustomPickerVisibilityChanged(true)
        onDispose {
            if (showCustomPicker) onCustomPickerVisibilityChanged(false)
        }
    }
    LaunchedEffect(isHovered) { onHover(isHovered) }
    val label = entry.label
    val onOpenCustomPicker: (() -> Unit)? = if (entry.onSelectCustomHex != null) {
        { showCustomPicker = !showCustomPicker }
    } else {
        null
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (sizes.entryHeight >= NoteeMenuLook.TouchTarget) {
            Column(Modifier.fillMaxWidth().padding(horizontal = NoteeMenuLook.Inset)) {
                if (label != null) Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().height(sizes.entryHeight).padding(horizontal = NoteeMenuLook.EntryPadding),
                ) {
                    MenuIconSlot(entry.icon, Notee.colors.textMuted, reservesIcon)
                    Text(text = label, style = menuText(sizes.labelSize, Notee.colors.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.padding(start = if (label == null && reservesIcon) sizes.iconSize + NoteeMenuLook.IconGap else 0.dp)) {
                    NoteeMenuSwatchDots(entry, onSelect, onSelectCustom, onOpenCustomPicker)
                }
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = sizes.entryHeight)
                    .hoverable(interactionSource)
                    .padding(horizontal = NoteeMenuLook.Inset)
                    // The dot's ring is 3.5 dp out from its colour: the colour lines up with the words
                    .padding(start = if (label == null) NoteeMenuLook.EntryPadding - 3.5.dp else NoteeMenuLook.EntryPadding, end = NoteeMenuLook.EntryPadding - 3.5.dp, top = 2.dp, bottom = 2.dp),
            ) {
                if (label != null) {
                    MenuIconSlot(entry.icon, Notee.colors.textMuted, reservesIcon)
                    Text(
                        text = label,
                        style = menuText(sizes.labelSize, Notee.colors.text),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 16.dp),
                    )
                } else if (reservesIcon) {
                    Spacer(Modifier.width(sizes.iconSize + NoteeMenuLook.IconGap))
                }
                NoteeMenuSwatchDots(entry, onSelect, onSelectCustom, onOpenCustomPicker)
            }
        }
        if (showCustomPicker && entry.onSelectCustomHex != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = NoteeMenuLook.Inset + 4.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                NoteeCustomColorPickerCard(
                    initialHex = normalizeHexColor(entry.selectedCustomHex),
                    savedColors = palette.colors,
                    onSelectSaved = { hex ->
                        showCustomPicker = false
                        onSelectCustom(hex)
                    },
                    onRemoveSaved = palette.removeColor,
                    onConfirm = { hex ->
                        val saved = palette.addColor(hex) ?: hex
                        showCustomPicker = false
                        onSelectCustom(saved)
                    },
                    onCancel = { showCustomPicker = false },
                )
            }
        }
    }
}

// The dots of a Swatches entry. A dot the pointer is on, or that has the keyboard's focus, is
// ringed faintly in its colour; the one in use fully. With a finger each dot's target is a square of
// 44 dp around it, and the dots wrap
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteeMenuSwatchDots(
    entry: NoteeMenuEntry.Swatches,
    onSelect: (Int) -> Unit,
    onSelectCustom: (String) -> Unit,
    onOpenCustomPicker: (() -> Unit)?,
) {
    val sizes = LocalNoteeMenuSizes.current
    val palette = LocalCustomColorPalette.current
    val isTouch = sizes.entryHeight >= NoteeMenuLook.TouchTarget
    val normalizedSelected = remember(entry.selectedCustomHex) { normalizeHexColor(entry.selectedCustomHex) }
    val builtInHexes = remember(entry.swatches) { entry.swatches.map { colorToHex(it.first) }.toSet() }
    val extraHexes = if (onOpenCustomPicker == null) {
        emptyList()
    } else {
        buildList {
            palette.colors.forEach { if (it !in builtInHexes) add(it) }
            if (normalizedSelected != null && normalizedSelected !in builtInHexes && normalizedSelected !in this) {
                add(normalizedSelected)
            }
        }
    }
    val dots: @Composable () -> Unit = {
        entry.swatches.forEachIndexed { index, (color, name) ->
            val interactionSource = remember { MutableInteractionSource() }
            val isHovered by interactionSource.collectIsHoveredAsState()
            val isFocused by interactionSource.collectIsFocusedAsState()
            val isLit = normalizedSelected == null && index == entry.selectedIndex
            val ring = when {
                isLit -> color
                isHovered || isFocused -> color.copy(alpha = 0.45f)
                else -> Color.Transparent
            }
            val dot = Modifier.size(sizes.dotSize)
                .border(1.5.dp, ring, CircleShape)
                .padding(3.5.dp)
                .clip(CircleShape)
                .background(color)
            if (isTouch) Box(
                Modifier.size(NoteeMenuLook.TouchTarget)
                    .hoverable(interactionSource)
                    .semantics { selected = isLit; contentDescription = name }
                    .clickable(interactionSource = interactionSource, indication = null, role = Role.Button) { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) { Box(dot) } else Box(
                dot
                    .pointerHoverIcon(PointerIcon.Hand)
                    .hoverable(interactionSource)
                    .semantics { selected = isLit; contentDescription = name }
                    .clickable(interactionSource = interactionSource, indication = null, role = Role.Button) { onSelect(index) }
            )
        }
        if (onOpenCustomPicker != null) {
            extraHexes.forEach { hex ->
                val color = parseHexColor(hex) ?: return@forEach
                val argb = hexToArgb(hex) ?: return@forEach
                val interactionSource = remember { MutableInteractionSource() }
                val isHovered by interactionSource.collectIsHoveredAsState()
                val isFocused by interactionSource.collectIsFocusedAsState()
                val isLit = normalizedSelected == hex
                val ring = when {
                    isLit -> color
                    isHovered || isFocused -> color.copy(alpha = 0.45f)
                    else -> Color.Transparent
                }
                val dot = Modifier.size(sizes.dotSize)
                    .border(1.5.dp, ring, CircleShape)
                    .padding(3.5.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(0.75.dp, swatchBorderColor(argb), CircleShape)
                if (isTouch) Box(
                    Modifier.size(NoteeMenuLook.TouchTarget)
                        .hoverable(interactionSource)
                        .semantics { selected = isLit; contentDescription = hex }
                        .clickable(interactionSource = interactionSource, indication = null, role = Role.Button) { onSelectCustom(hex) },
                    contentAlignment = Alignment.Center,
                ) { Box(dot) } else Box(
                    dot
                        .pointerHoverIcon(PointerIcon.Hand)
                        .hoverable(interactionSource)
                        .pointerInput(hex) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                        event.changes.forEach { it.consume() }
                                        palette.removeColor(hex)
                                    }
                                }
                            }
                        }
                        .semantics { selected = isLit; contentDescription = hex }
                        .clickable(interactionSource = interactionSource, indication = null, role = Role.Button) { onSelectCustom(hex) }
                )
            }
            if (isTouch) Box(
                Modifier.size(NoteeMenuLook.TouchTarget),
                contentAlignment = Alignment.Center,
            ) {
                NoteeAddColorDot(size = sizes.dotSize, onClick = onOpenCustomPicker)
            } else {
                NoteeAddColorDot(size = sizes.dotSize, onClick = onOpenCustomPicker)
            }
        }
    }
    if (isTouch || extraHexes.isNotEmpty() || onOpenCustomPicker != null) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(if (isTouch) 0.dp else 2.dp),
            verticalArrangement = Arrangement.spacedBy(if (isTouch) 0.dp else 2.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
            modifier = if (isTouch) Modifier else Modifier.widthIn(max = sizes.maxWidth - 40.dp),
        ) { dots() }
    } else Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { dots() }
}

// A Buttons entry: its buttons side by side on the line of an entry, the first icon where the icons
// of the entries under it are. Each is lit as an entry is, its icon in the accent, and names itself
// in a tooltip once the pointer rests on it. With a finger each is a target of 44 dp, and they wrap
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteeMenuButtons(entry: NoteeMenuEntry.Buttons, onHover: (Boolean) -> Unit, onClick: (NoteeMenuEntry.Buttons.Button) -> Unit) {
    val sizes = LocalNoteeMenuSizes.current
    val isTouch = sizes.entryHeight >= NoteeMenuLook.TouchTarget
    val side = if (isTouch) NoteeMenuLook.TouchTarget else sizes.entryHeight - NoteeMenuLook.Inset
    // The icon in the middle of its button stands where an entry's icon does
    val start = NoteeMenuLook.Inset + NoteeMenuLook.EntryPadding - (side - sizes.iconSize) / 2
    val buttons: @Composable () -> Unit = {
        entry.buttons.forEach { button -> NoteeMenuButton(button, side, onHover) { onClick(button) } }
    }
    val modifier = Modifier.fillMaxWidth().padding(start = start, end = start)
    if (isTouch) FlowRow(modifier) { buttons() } else Row(
        modifier = modifier.height(sizes.entryHeight),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { buttons() }
}

@Composable
private fun NoteeMenuButton(button: NoteeMenuEntry.Buttons.Button, side: Dp, onHover: (Boolean) -> Unit, onClick: () -> Unit) {
    val sizes = LocalNoteeMenuSizes.current
    val colors = Notee.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    LaunchedEffect(isHovered) { onHover(isHovered) }
    val isLit = isHovered || isFocused || isPressed
    val band = when {
        isPressed -> colors.menuLit.copy(alpha = colors.menuLit.alpha * 1.7f)
        isLit -> colors.menuLit
        else -> Color.Transparent
    }
    NoteeTooltip(labelResourceId = null, label = button.label, shortcut = button.shortcut) {
        Box(
            modifier = Modifier
                .size(side)
                .clip(RoundedCornerShape(NoteeMenuLook.LitRadius))
                .hoverable(interactionSource)
                .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick)
                .background(band)
                .semantics { contentDescription = button.label },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = button.icon,
                contentDescription = null,
                tint = if (isLit) colors.accent else colors.textMuted,
                modifier = Modifier.size(sizes.iconSize),
            )
        }
    }
}

// The icon or colour dot at the left of an entry, or the room for one when another entry of the menu has one
@Composable
private fun MenuIconSlot(
    icon: ImageVector?,
    tint: Color,
    reserves: Boolean,
    dotColor: Color? = null,
) {
    val sizes = LocalNoteeMenuSizes.current
    when {
        icon != null -> Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(sizes.iconSize))
        dotColor != null -> Box(Modifier.size(sizes.iconSize), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(if (sizes.entryHeight >= NoteeMenuLook.TouchTarget) 8.dp else 7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
        reserves -> Spacer(Modifier.width(sizes.iconSize))
        else -> return
    }
    Spacer(Modifier.width(NoteeMenuLook.IconGap))
}

// One entry: its icon, its label, and at the right its shortcut or the arrow of its sub-menu.
//
// It is lit, in a rounded band inset from the container's edges, while the pointer is on it, while
// it has the keyboard's focus, while a sub-menu it opened is open, or when isLit says so: the entry
// Enter takes in a menu the keys go through while the focus stays in a text, as the editor's
// suggestions. A lit entry's icon takes the accent; a destructive entry is red, lit in a red band.
//
// isChecked makes it a choice that stays, as a search option: ✓ in the icon's place when it is on,
// and choosing it leaves the menu open
@Composable
internal fun NoteeMenuItem(
    label: String,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    dotColor: Color? = null,
    isEnabled: Boolean = true,
    shortcut: String? = null,
    isDestructive: Boolean = false,
    isLit: Boolean = false,
    hasSubMenu: Boolean = false,
    isChecked: Boolean? = null,
    reservesIcon: Boolean = false,
    trailingAction: NoteeMenuEntry.Action.TrailingAction? = null,
    reservesTrailing: Boolean = false,
    onHover: (Boolean) -> Unit = {},
    // A hint in place of the keys that may be long (a note's folder): never wider, with an ellipsis
    shortcutMaxWidth: Dp? = null,
    onTrailingClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val sizes = LocalNoteeMenuSizes.current
    val colors = Notee.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val trailingInteraction = remember { MutableInteractionSource() }
    val isTrailingHovered by trailingInteraction.collectIsHoveredAsState()
    val isTrailingFocused by trailingInteraction.collectIsFocusedAsState()
    val isTrailingPressed by trailingInteraction.collectIsPressedAsState()
    LaunchedEffect(isHovered || isTrailingHovered) { onHover(isHovered || isTrailingHovered) }
    val shows = isEnabled && (
        isLit || isHovered || isFocused || isPressed ||
            isTrailingHovered || isTrailingFocused || isTrailingPressed
        )
    val isTouch = sizes.entryHeight >= NoteeMenuLook.TouchTarget
    val trailingButtonSize = if (isTouch) NoteeMenuLook.TouchTarget else 24.dp
    val trailingIconSize = if (isTouch) sizes.iconSize else 14.dp

    val band = when {
        !shows -> Color.Transparent
        isDestructive -> colors.error.copy(alpha = if (isPressed) 0.16f else 0.10f)
        isPressed -> colors.menuLit.copy(alpha = colors.menuLit.alpha * 1.7f)
        else -> colors.menuLit
    }
    val disabled = colors.text.copy(alpha = 0.38f)
    val labelColor = when {
        !isEnabled -> disabled
        isDestructive -> colors.error
        else -> colors.text
    }
    val iconColor = when {
        !isEnabled -> iconTint?.copy(alpha = 0.38f) ?: disabled
        isDestructive -> colors.error
        iconTint != null -> iconTint
        shows -> colors.accent
        else -> colors.textMuted
    }

    val action = Modifier.clip(RoundedCornerShape(NoteeMenuLook.LitRadius)).let { clipped ->
        if (isChecked != null) clipped.toggleable(
            value = isChecked,
            enabled = isEnabled,
            role = Role.Checkbox,
            interactionSource = interactionSource,
            indication = null,
            onValueChange = { onClick() },
        ) else clipped.clickable(
            enabled = isEnabled,
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
        )
    }

    Box(
        Modifier
            .fillMaxWidth()
            .height(sizes.entryHeight)
            .padding(horizontal = NoteeMenuLook.Inset)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .hoverable(interactionSource)
                // → opens the sub-menu, as a click does
                .onPreviewKeyEvent { event ->
                    if (hasSubMenu && event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight) {
                        onClick()
                        true
                    } else false
                }
                .then(action)
                .background(band)
                .padding(
                    start = NoteeMenuLook.EntryPadding,
                    end = if (reservesTrailing && !isTouch) 4.dp else NoteeMenuLook.EntryPadding,
                ),
        ) {
            if (isChecked != null) {
                MenuIconSlot(if (isChecked) Icons.Filled.Check else null, if (isEnabled) colors.accent else disabled, reserves = true)
            } else {
                MenuIconSlot(
                    icon = icon,
                    tint = iconColor,
                    reserves = reservesIcon,
                    dotColor = dotColor?.copy(alpha = if (isEnabled) dotColor.alpha else dotColor.alpha * 0.38f),
                )
            }
            Text(
                text = label,
                style = menuText(sizes.labelSize, labelColor),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (shortcut != null) Text(
                text = shortcut,
                style = menuText(sizes.shortcutSize, if (isEnabled) colors.textMuted else disabled),
                maxLines = 1,
                overflow = if (shortcutMaxWidth != null) TextOverflow.Ellipsis else TextOverflow.Clip,
                modifier = Modifier.padding(start = 24.dp).let { if (shortcutMaxWidth != null) it.widthIn(max = shortcutMaxWidth) else it },
            )
            if (hasSubMenu) Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = if (shows) colors.text else colors.textMuted,
                modifier = Modifier.padding(start = 16.dp).size(sizes.iconSize),
            )
            if (reservesTrailing) {
                Spacer(Modifier.width(8.dp))
                val showTrailing = trailingAction != null && isEnabled && (
                    !trailingAction.visibleOnHoverOnly || isTouch || isHovered ||
                        isTrailingHovered || isTrailingFocused || isTrailingPressed
                    )
                if (showTrailing && trailingAction != null) {
                    val trailingLit = isTrailingHovered || isTrailingFocused || isTrailingPressed
                    val trailingBg = when {
                        !trailingLit -> Color.Transparent
                        trailingAction.isDestructive -> colors.error.copy(alpha = if (isTrailingPressed) 0.22f else 0.14f)
                        else -> colors.menuLit
                    }
                    val trailingTint = when {
                        !trailingLit -> colors.textMuted
                        trailingAction.isDestructive -> colors.error
                        else -> colors.accent
                    }
                    NoteeTooltip(labelResourceId = null, label = trailingAction.label) {
                        Box(
                            modifier = Modifier
                                .size(trailingButtonSize)
                                .clip(RoundedCornerShape(NoteeMenuLook.LitRadius))
                                .background(trailingBg)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .hoverable(trailingInteraction)
                                .clickable(
                                    interactionSource = trailingInteraction,
                                    indication = null,
                                    role = Role.Button,
                                ) {
                                    onTrailingClick?.invoke() ?: trailingAction.onClick()
                                }
                                .semantics {
                                    contentDescription = trailingAction.label
                                    trailingAction.testTag?.let { testTag = it }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = trailingAction.icon,
                                contentDescription = null,
                                tint = trailingTint,
                                modifier = Modifier.size(trailingIconSize),
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.width(trailingButtonSize))
                }
            }
        }
    }
}
