package com.melanoxy.noteelus.ui.components.fileTree.node

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import com.melanoxy.noteelus.ui.components.fileTree.BonsaiScope
import com.melanoxy.noteelus.ui.components.utils.clickable
import com.melanoxy.noteelus.ui.theme.Notee

@Composable
internal fun <T> BonsaiScope<T>.Node(
    node: Node<T>,
    index: Int = 0,
) {
    val topGap = style.nodeTopSpacing(index, node)
    val barColor = style.nodeBarColor(node)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .then(if (style.fillRowWidth) Modifier.fillMaxWidth() else Modifier)
            // Only below 1: alpha adds a layer, which could change the pixels of every other row
            .then(style.nodeAlpha(node).let { if (it < 1f) Modifier.alpha(it) else Modifier })
            .then(barColor?.let { Modifier.containerBar(it, 13.dp) } ?: Modifier)
            .then(if (topGap > 0.dp) Modifier.padding(top = topGap) else Modifier)
            .padding(vertical = 1.dp)
    ) {
        if (barColor != null) Spacer(Modifier.width(18.dp))
        NodeContent(node, if (style.fillRowWidth) Modifier.weight(1f) else Modifier)
    }
}

@Composable
private fun <T> BonsaiScope<T>.ToggleIcon(
    node: Node<T>
) {
    val toggleIcon = style.toggleIcon(node) ?: return
    val slotSize = maxOf(style.toggleIconSize, 18.dp)

    if (node is BranchNode) {
        val rotationDegrees by animateFloatAsState(
            if (node.isExpanded) style.toggleIconRotationDegrees else 0f
        )

        Box(
            modifier = Modifier
                .size(slotSize)
                .clip(style.toggleShape)
                .clickable { expandableManager.toggleExpansion(node) }
                .pointerHoverIcon(PointerIcon.Hand),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = toggleIcon,
                contentDescription = if (node.isExpanded) style.toggleCollapseDescription else style.toggleExpandDescription,
                colorFilter = style.toggleIconColorFilter,
                modifier = Modifier
                    .size(style.toggleIconSize)
                    .rotate(rotationDegrees)
            )
        }
    } else if (style.nodeShowsToggleSlot(node)) {
        Spacer(Modifier.size(slotSize))
    }
}

// The bar runs the whole height of the row, its padding included, so the bars of the rows below
// one another make one line. It sits under the container's caret
private fun Modifier.containerBar(color: Color, centerX: Dp): Modifier = drawBehind {
    val width = 2.dp.toPx()
    drawRect(color, topLeft = Offset(centerX.toPx() - width / 2, 0f), size = Size(width, size.height))
}

@Composable
private fun <T> BonsaiScope<T>.NodeContent(
    node: Node<T>,
    modifier: Modifier = Modifier,
) {
    // The row's menu is drawn over it, so that it opens where the pointer was in the row
    Box(modifier, propagateMinConstraints = true) {
        NodeRow(node)
        nodeMenu?.let { menu -> Box(Modifier.matchParentSize()) { menu(node) } }
    }
}

@Composable
private fun <T> BonsaiScope<T>.NodeRow(node: Node<T>) {
    // Read when the click comes: the handler is new at each composition, the input is not restarted
    val onContextMenu by rememberUpdatedState(onContextMenu)
    val hoverInteraction = remember { MutableInteractionSource() }
    val isHovered by hoverInteraction.collectIsHoveredAsState()

    val selectedBg = style.nodeSelectedBackgroundColor
    val accentBar = style.nodeSelectedAccentBarColorFor(node)
    val isHighlighted = style.nodeIsHighlighted(node)
    val selectionMod = when {
        !isHighlighted -> {
            if (isHovered && style.nodeHoverBackgroundColor != Color.Transparent) {
                Modifier.background(style.nodeHoverBackgroundColor, style.nodeShape).clip(style.nodeShape)
            } else {
                Modifier.clip(style.nodeShape)
            }
        }
        style.nodeSelectedAsRing(node) -> {
            Modifier.border(1.dp, accentBar ?: selectedBg, style.nodeShape).clip(style.nodeShape)
        }
        else -> {
            Modifier
                .background(selectedBg, style.nodeShape)
                .clip(style.nodeShape)
                .then(
                    if (accentBar != null && style.nodeShowsAccentBar(node)) Modifier.drawBehind {
                        val barW = 2.5.dp.toPx()
                        val vInset = 5.dp.toPx().coerceAtMost(size.height / 4f)
                        val x = 2.dp.toPx()
                        drawRoundRect(
                            color = accentBar,
                            topLeft = Offset(x, vInset),
                            size = Size(barW, (size.height - vInset * 2f).coerceAtLeast(2f)),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                        )
                    } else Modifier
                )
        }
    }

    val startIndent = style.nodeStartPadding?.invoke(node) ?: (node.depth * style.toggleIconSize)
    val showsToggle = node is BranchNode || style.nodeShowsToggleSlot(node)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .then(rowModifier?.invoke(node) ?: Modifier)
            .onSecondaryPress(node) { position -> onContextMenu?.invoke(node, position) }
            .hoverable(hoverInteraction)
            .then(selectionMod)
            .then(clickableNode(node))
            .requiredHeight(style.nodeRowHeightFor(node))
            .padding(style.nodePadding)
    ) {
        if (startIndent > 0.dp) Spacer(Modifier.width(startIndent))
        if (showsToggle) {
            ToggleIcon(node)
            Spacer(Modifier.width(2.dp))
        }
        with(node) {
            iconComponent(node)
            Box(if (style.fillRowWidth) Modifier.weight(1f) else Modifier) {
                nameComponent(node)
            }
        }
        style.nodeTrailing?.invoke(this, node, isHovered)
    }
}

// A right click, which the row's own click then does not see
private fun Modifier.onSecondaryPress(key: Any, onPress: (Offset) -> Unit): Modifier = pointerInput(key) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.type != PointerEventType.Press || !event.buttons.isSecondaryPressed) continue
            val down = event.changes.firstOrNull { it.pressed } ?: continue
            onPress(down.position)
            event.changes.forEach { it.consume() }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun <T> BonsaiScope<T>.clickableNode(
    node: Node<T>
): Modifier =
    if (onClick == null && onLongClick == null && onDoubleClick == null) {
        Modifier // no click action, return a noop modifier
    } else if (onLongClick == null && onDoubleClick == null) {
        Modifier.clickable { onClick?.invoke(node) }
    } else {
        // A double-click handler, even an empty one, makes every click wait out the double-click
        // timeout (300 ms) before it counts. Without one, a click counts at once
        Modifier.combinedClickable(
            onClick = { onClick?.invoke(node) },
            onDoubleClick = onDoubleClick?.let { handler -> { handler(node) } },
            onLongClick = onLongClick?.let { handler -> { handler(node) } }
        )
    }

@Composable
internal fun <T> BonsaiScope<T>.DefaultNodeIcon(node: Node<T>) {
    val (icon, _) = if (node is BranchNode && node.isExpanded) {
        style.nodeExpandedIcon(node) to style.nodeExpandedIconColorFilter
    } else {
        style.nodeCollapsedIcon(node) to style.nodeCollapsedIconColorFilter
    }

    if (icon != null) {
        val badgeColor = style.nodeIconBadgeColor(node)
        val iconSize = style.nodeIconSizeFor(node)
        val tint = style.nodeIconTint(node) ?: style.nodeDefaultIconTint(node) ?: Notee.colors.textMuted
        if (badgeColor != null) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(badgeColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = icon,
                    modifier = Modifier.size(iconSize),
                    contentDescription = style.nodeIconDescription(node),
                    tint = tint,
                )
            }
        } else {
            Icon(
                painter = icon,
                modifier = Modifier.size(iconSize),
                contentDescription = style.nodeIconDescription(node),
                tint = tint,
            )
        }
    }
}

@Composable
internal fun <T> BonsaiScope<T>.DefaultNodeName(node: Node<T>) {
    // A long name is cut by an ellipsis at the explorer's edge, at a phone's width too
    val nameColor = style.nodeNameColor(node) ?: Notee.colors.text
    BasicText(
        text = node.name,
        style = style.nameStyleOf(node).copy(color = nameColor),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = style.nodeNameStartPadding)
    )
}
