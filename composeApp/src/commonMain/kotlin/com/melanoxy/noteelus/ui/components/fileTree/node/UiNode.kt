package com.melanoxy.noteelus.ui.components.fileTree.node

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.melanoxy.noteelus.ui.components.fileTree.BonsaiScope
import com.melanoxy.noteelus.ui.components.items.NoteeTooltipLook
import com.melanoxy.noteelus.ui.components.items.TooltipCard
import com.melanoxy.noteelus.ui.components.items.TooltipPlacement
import com.melanoxy.noteelus.ui.components.utils.clickable
import com.melanoxy.noteelus.ui.theme.Notee
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val TruncatedNameTooltipDelayMillis = 350L
private const val HoverBgEnterMillis = 90
private const val HoverBgExitMillis = 220
private const val HoverContentEnterMillis = 170
private const val HoverContentExitMillis = 260
private val LocalReportNameTruncated = compositionLocalOf<((Boolean) -> Unit)?> { null }
private val ZeroHoverProgress: State<Float> = mutableStateOf(0f)
private val LocalNodeHoverProgress = compositionLocalOf { ZeroHoverProgress }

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
    val hoverInteraction = remember(node.key) { MutableInteractionSource() }
    val isHovered by hoverInteraction.collectIsHoveredAsState()

    var isNameTruncated by remember(node.key) { mutableStateOf(false) }
    var isPointerOver by remember(node.key) { mutableStateOf(false) }
    var isPointerPressed by remember(node.key) { mutableStateOf(false) }
    val tooltipShown = remember(node.key) { MutableTransitionState(false) }
    val reportTruncated = remember(node.key) { { truncated: Boolean -> isNameTruncated = truncated } }
    LaunchedEffect(isNameTruncated, isPointerOver, isPointerPressed) {
        if (isNameTruncated && isPointerOver && !isPointerPressed) {
            delay(TruncatedNameTooltipDelayMillis)
            tooltipShown.targetState = true
        } else {
            tooltipShown.targetState = false
        }
    }

    val startIndent = style.nodeStartPadding?.invoke(node) ?: (node.depth * style.toggleIconSize)
    val selectedBg = style.nodeSelectedBackgroundColor
    val accentBar = style.nodeSelectedAccentBarColorFor(node)
    val isHighlighted = style.nodeIsHighlighted(node)
    val isEditing = style.isNodeEditing(node)
    val showHover = isHovered && !isEditing
    val hoverBgProgressState = animateFloatAsState(
        targetValue = if (showHover && !isHighlighted) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (showHover && !isHighlighted) HoverBgEnterMillis else HoverBgExitMillis,
            easing = FastOutSlowInEasing,
        ),
        label = "nodeHoverBg",
    )
    val hoverContentProgressState = animateFloatAsState(
        targetValue = if (showHover) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (showHover) HoverContentEnterMillis else HoverContentExitMillis,
            easing = FastOutSlowInEasing,
        ),
        label = "nodeHoverContent",
    )
    val selectionMod = when {
        !isHighlighted -> {
            val baseHoverColor = style.nodeHoverBackgroundColor
            Modifier
                .clip(style.nodeShape)
                .then(
                    if (baseHoverColor != Color.Transparent) {
                        Modifier.drawBehind {
                            val progress = hoverBgProgressState.value
                            if (progress <= 0.001f) return@drawBehind
                            val hoverColor = baseHoverColor.copy(alpha = baseHoverColor.alpha * progress)
                            if (style.nodeHoverUsesFadeGradient) {
                                val insetStart = (startIndent - 6.dp).coerceAtLeast(0.dp).toPx()
                                val pillWidth = (size.width - insetStart).coerceAtLeast(0f)
                                if (pillWidth <= 0f) return@drawBehind
                                val corner = 6.dp.toPx()
                                val isRtl = layoutDirection == LayoutDirection.Rtl
                                val pillLeft = if (isRtl) 0f else insetStart
                                val startX = if (isRtl) pillWidth else pillLeft
                                val endX = if (isRtl) 0f else size.width
                                drawRoundRect(
                                    brush = Brush.horizontalGradient(
                                        0.0f to hoverColor,
                                        0.48f to hoverColor,
                                        1.0f to Color.Transparent,
                                        startX = startX,
                                        endX = endX,
                                    ),
                                    topLeft = Offset(pillLeft, 0f),
                                    size = Size(pillWidth, size.height),
                                    cornerRadius = CornerRadius(corner, corner),
                                )
                            } else {
                                drawRect(hoverColor)
                            }
                        }
                    } else {
                        Modifier
                    }
                )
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

    val showsToggle = node is BranchNode || style.nodeShowsToggleSlot(node)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .then(rowModifier?.invoke(node) ?: Modifier)
            .onSecondaryPress(node) { position ->
                isPointerPressed = true
                onContextMenu?.invoke(node, position)
            }
            .hoverable(hoverInteraction)
            .then(selectionMod)
            .then(if (isEditing) Modifier else clickableNode(node))
            .requiredHeight(style.nodeRowHeightFor(node))
            .padding(style.nodePadding)
    ) {
        if (startIndent > 0.dp) Spacer(Modifier.width(startIndent))
        if (showsToggle) {
            ToggleIcon(node)
            Spacer(Modifier.width(2.dp))
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = (if (style.fillRowWidth) Modifier.weight(1f) else Modifier)
                .pointerInput(node.key) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val isTouch = event.changes.firstOrNull()?.type == PointerType.Touch
                            when (event.type) {
                                PointerEventType.Enter -> if (!isTouch) isPointerOver = true
                                PointerEventType.Move -> if (!isTouch && !isPointerPressed) isPointerOver = true
                                PointerEventType.Exit -> {
                                    isPointerOver = false
                                    isPointerPressed = false
                                }
                                PointerEventType.Press -> isPointerPressed = true
                                PointerEventType.Scroll -> isPointerOver = false
                            }
                        }
                    }
                },
        ) {
            CompositionLocalProvider(LocalNodeHoverProgress provides hoverContentProgressState) {
                with(node) {
                    iconComponent(node)
                    Box(if (style.fillRowWidth) Modifier.weight(1f) else Modifier) {
                        val customName = style.nodeNameContent
                        if (isEditing && customName != null) {
                            customName(node)
                        } else {
                            CompositionLocalProvider(LocalReportNameTruncated provides reportTruncated) {
                                nameComponent(node)
                            }
                            if (tooltipShown.currentState || tooltipShown.targetState) {
                                TruncatedNameTooltip(tooltipShown, node.name)
                            }
                        }
                    }
                }
            }
        }
        style.nodeTrailing?.invoke(this, node, isHovered)
    }
}

@Composable
private fun TruncatedNameTooltip(visibleState: MutableTransitionState<Boolean>, name: String) {
    val gap = with(LocalDensity.current) { NoteeTooltipLook.Gap.roundToPx() }
    val margin = with(LocalDensity.current) { NoteeTooltipLook.WindowMargin.roundToPx() }
    Popup(
        popupPositionProvider = remember(gap, margin) { TooltipPlacement(gap, margin) },
        properties = PopupProperties(focusable = false),
    ) {
        AnimatedVisibility(
            visibleState = visibleState,
            enter = fadeIn(tween(NoteeTooltipLook.FadeMillis)),
            exit = fadeOut(tween(0)),
        ) {
            TooltipCard(label = name, shortcut = null)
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
    node: Node<T>,
): Modifier =
    if (onClick == null && onLongClick == null && onDoubleClick == null) {
        Modifier // no click action, return a noop modifier
    } else if (onLongClick == null && onDoubleClick == null) {
        Modifier.clickable(showRipple = !style.nodeHoverUsesFadeGradient) { onClick?.invoke(node) }
    } else {
        // A double-click handler, even an empty one, makes every click wait out the double-click
        // timeout (300 ms) before it counts. Without one, a click counts at once
        Modifier.combinedClickable(
            interactionSource = remember(node.key) { MutableInteractionSource() },
            indication = if (style.nodeHoverUsesFadeGradient) null else LocalIndication.current,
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
        val baseTint = style.nodeIconTint(node) ?: style.nodeDefaultIconTint(node) ?: Notee.colors.textMuted
        val hoverTint = style.nodeHoverIconTint(node)
        val hoverProgressState = LocalNodeHoverProgress.current
        val tint = if (hoverTint != null && hoverTint != baseTint) {
            val progress = hoverProgressState.value
            if (progress > 0.001f) lerp(baseTint, hoverTint, progress) else baseTint
        } else {
            baseTint
        }
        val iconSlideMod = if (style.nodeHoverIconOffsetX != 0.dp) {
            Modifier.offset {
                val progress = hoverProgressState.value
                if (progress <= 0.001f) IntOffset.Zero
                else IntOffset((style.nodeHoverIconOffsetX.toPx() * progress).roundToInt(), 0)
            }
        } else Modifier
        if (badgeColor != null) {
            Box(
                modifier = iconSlideMod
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
                modifier = iconSlideMod.size(iconSize),
                contentDescription = style.nodeIconDescription(node),
                tint = tint,
            )
        }
    }
}

@Composable
internal fun <T> BonsaiScope<T>.DefaultNodeName(node: Node<T>) {
    // A long name is cut by an ellipsis at the explorer's edge, at a phone's width too
    val baseNameColor = style.nodeNameColor(node) ?: Notee.colors.text
    val hoverNameColor = style.nodeHoverNameColor(node)
    val hoverProgressState = LocalNodeHoverProgress.current
    val nameColor = if (hoverNameColor != null && hoverNameColor != baseNameColor) {
        val progress = hoverProgressState.value
        if (progress > 0.001f) lerp(baseNameColor, hoverNameColor, progress) else baseNameColor
    } else {
        baseNameColor
    }
    val nameSlideMod = if (style.nodeHoverNameOffsetX != 0.dp) {
        Modifier.offset {
            val progress = hoverProgressState.value
            if (progress <= 0.001f) IntOffset.Zero
            else IntOffset((style.nodeHoverNameOffsetX.toPx() * progress).roundToInt(), 0)
        }
    } else Modifier
    val reportTruncated = LocalReportNameTruncated.current
    BasicText(
        text = node.name,
        style = style.nameStyleOf(node).copy(color = nameColor),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { result ->
            reportTruncated?.invoke(
                result.hasVisualOverflow ||
                    (result.lineCount > 0 && result.isLineEllipsized(result.lineCount - 1))
            )
        },
        modifier = nameSlideMod.padding(start = style.nodeNameStartPadding)
    )
}
