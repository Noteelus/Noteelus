package com.melanoxy.noteelus.ui.components.fileTree.node

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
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
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_node_collapse
import noteelus.composeapp.generated.resources.a11y_node_expand
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun <T> BonsaiScope<T>.Node(
    node: Node<T>
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .then(if (style.fillRowWidth) Modifier.fillMaxWidth() else Modifier)
            .then(style.nodeBarColor(node)?.let { Modifier.containerBar(it, style.nodeIconSize / 2) } ?: Modifier)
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
            contentDescription = stringResource(if (node.isExpanded) Res.string.a11y_node_collapse else Res.string.a11y_node_expand),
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
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .then(rowModifier?.invoke(node) ?: Modifier)
            .onSecondaryPress(node) { position -> onContextMenu?.invoke(node, position) }
            .run {
                if (node.isSelected.not()) clip(style.nodeShape)
                else if (style.nodeSelectedAsRing(node)) border(1.5.dp, style.nodeSelectedBackgroundColor, style.nodeShape).clip(style.nodeShape)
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
            tint = style.nodeIconTint(node) ?: LocalContentColor.current,
        )
    }
}

@Composable
internal fun <T> BonsaiScope<T>.DefaultNodeName(node: Node<T>) {
    // A long name is cut by an ellipsis at the explorer's edge, at a phone's width too
    BasicText(
        text = node.name,
        style = style.nameStyleOf(node).copy(color = Notee.colors.textDefault),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = style.nodeNameStartPadding)
    )
}
