package com.melanoxy.noteelus.ui.components.fileTree.node

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.theme.Notee
import androidx.compose.ui.unit.times
import com.melanoxy.noteelus.ui.components.fileTree.BonsaiScope
import com.melanoxy.noteelus.ui.components.utils.clickable

@Composable
internal fun <T> BonsaiScope<T>.Node(
    node: Node<T>
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .then(if (style.fillRowWidth) Modifier.fillMaxWidth() else Modifier)
            .padding(vertical = 1.dp)
            .padding(start = node.depth * style.toggleIconSize)
            // Only below 1: alpha adds a layer, which could change the pixels of every other row
            .then(style.nodeAlpha(node).let { if (it < 1f) Modifier.alpha(it) else Modifier })
    ) {
        ToggleIcon(node)
        NodeContent(node, if (style.fillRowWidth) Modifier.weight(1f) else Modifier)
    }
}

@Composable
private fun <T> BonsaiScope<T>.ToggleIcon(
    node: Node<T>
) {
    val toggleIcon = style.toggleIcon(node) ?: return

    if (node is BranchNode) {
        val rotationDegrees by animateFloatAsState(
            if (node.isExpanded) style.toggleIconRotationDegrees else 0f
        )

        Image(
            painter = toggleIcon,
            contentDescription = if (node.isExpanded) "Collapse node" else "Expand node",
            colorFilter = style.toggleIconColorFilter,
            modifier = Modifier
                .clip(style.toggleShape)
                .clickable { expandableManager.toggleExpansion(node) }
                .size(style.nodeIconSize)
                .requiredSize(style.toggleIconSize)
                .pointerHoverIcon(PointerIcon.Hand)
                .rotate(rotationDegrees)
        )
    } else {
        Spacer(Modifier.size(style.nodeIconSize))
    }
}

@Composable
private fun <T> BonsaiScope<T>.NodeContent(
    node: Node<T>,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .run {
                if (node.isSelected.not()) clip(style.nodeShape)
                else background(style.nodeSelectedBackgroundColor, style.nodeShape)
            }
            .then(clickableNode(node))
            .padding(style.nodePadding)
            .requiredHeight(style.nodeIconSize)
    ) {
        with(node) {
            iconComponent(node)
            nameComponent(node)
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
    val (icon, colorFilter) = if (node is BranchNode && node.isExpanded) {
        style.nodeExpandedIcon(node) to style.nodeExpandedIconColorFilter
    } else {
        style.nodeCollapsedIcon(node) to style.nodeCollapsedIconColorFilter
    }

    if (icon != null) {
        Icon(
            painter = icon,
            modifier = Modifier.size(style.nodeIconSize).padding(end = style.nodeNameStartPadding),
            //colorFilter = colorFilter,
            contentDescription = style.nodeIconDescription(node),
        )
    }
}

@Composable
internal fun <T> BonsaiScope<T>.DefaultNodeName(node: Node<T>) {
    BasicText(
        text = node.name,
        style = style.nodeNameTextStyle.copy(color = Notee.colors.textDefault),
        modifier = Modifier.padding(start = style.nodeNameStartPadding)
    )
}
