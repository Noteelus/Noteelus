package com.melanoxy.noteelus.ui.components.items

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// What the small icon buttons of the bars share (docs/design/menus.md, « Tooltips and icon
// buttons »): a square a little larger than the icon, rounded as a menu's lit entry, lit softly
// under the pointer, a little more while pressed, with a short fade
internal object NoteeIconButtonLook {
    val CornerRadius = 6.dp
    const val FadeMillis = 120
}

// The background of an icon button for this interaction source: nothing at rest, the menus' lit
// colour under the pointer, stronger while pressed
@Composable
internal fun iconButtonBackground(interactionSource: MutableInteractionSource): Color {
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val lit = Notee.colors.menuLit
    val target = when {
        isPressed -> lit.copy(alpha = lit.alpha * 2f)
        isHovered -> lit.copy(alpha = lit.alpha * 1.3f)
        else -> lit.copy(alpha = 0f)
    }
    return animateColorAsState(target, tween(NoteeIconButtonLook.FadeMillis)).value
}

// A square of size that a click acts on, its content centred, its tooltip under it. The content
// is drawn by the caller: an icon (NoteeIconButton) or an animated one
@Composable
fun NoteeIconButtonBox(
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    backgroundPadding: Dp = 0.dp,
    cornerRadius: Dp = (NoteeIconButtonLook.CornerRadius - backgroundPadding).coerceAtLeast(4.dp),
    label: String? = null, // what a screen reader says
    tooltip: StringResource? = null,
    shortcut: String? = null,
    isSelected: Boolean? = null,
    // A button the mouse alone reaches leaves Tab to the fields
    canFocus: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    NoteeTooltip(labelResourceId = tooltip, shortcut = shortcut) {
        Box(
            modifier = modifier
                .size(size)
                .hoverable(interactionSource)
                .pointerHoverIcon(PointerIcon.Hand)
                .focusProperties { this.canFocus = canFocus }
                .semantics {
                    if (label != null) contentDescription = label
                    if (isSelected != null) selected = isSelected
                }
                .then(
                    if (onClick != null) Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    ) else Modifier
                )
                .padding(backgroundPadding)
                .clip(shape)
                .background(iconButtonBackground(interactionSource)),
            contentAlignment = Alignment.Center,
            content = content,
        )
    }
}

// An icon button of the bars: the title band's padlock and pin, Drive's warning, the tab bar's
// buttons. Its tooltip, when it has one, names it; else label does
@Composable
fun NoteeIconButton(
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tooltip: StringResource? = null,
    label: String? = tooltip?.let { stringResource(it) },
    shortcut: String? = null,
    size: Dp = 24.dp,
    backgroundPadding: Dp = 0.dp,
    cornerRadius: Dp = (NoteeIconButtonLook.CornerRadius - backgroundPadding).coerceAtLeast(4.dp),
    iconSize: Dp = 16.dp,
    tint: Color = Notee.colors.icon.copy(alpha = 0.55f),
    isSelected: Boolean? = null,
    canFocus: Boolean = true,
) {
    NoteeIconButtonBox(
        onClick = onClick,
        modifier = modifier,
        size = size,
        backgroundPadding = backgroundPadding,
        cornerRadius = cornerRadius,
        label = label,
        tooltip = tooltip,
        shortcut = shortcut,
        isSelected = isSelected,
        canFocus = canFocus,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
    }
}
