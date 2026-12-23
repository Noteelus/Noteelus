package com.melanoxy.noteelus.ui.components.items

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// What a tooltip keeps to (docs/design/menus.md, « Tooltips and icon buttons »)
internal object NoteeTooltipLook {
    const val DelayMillis = 500L // the pointer passing over a button on its way shows nothing
    const val FadeMillis = 100
    val Gap = 6.dp // between the button and the tooltip: it never touches nor covers it
    val WindowMargin = 6.dp // from the window's edges, where it shifts rather than be cut
    val CornerRadius = 6.dp
}

// The words that name a button, shown under it once the pointer has rested on it half a second, in
// the menus' family but quieter: their card and hairline, small words at a normal weight, the keys
// that do the same after them in the muted colour; a finger holding the button shows it too. It goes
// at once when the pointer leaves or presses, or the finger lifts. Under the button, above it when
// there is no room, centred on it and kept inside the window
@Composable
fun NoteeTooltip(
    modifier: Modifier = Modifier,
    labelResourceId: StringResource?,
    // A caret pointed at the button: the tooltip now keeps clear of it, so it has none. Kept so that
    // a caller can still say it wants none
    @Suppress("UNUSED_PARAMETER") isWithCaret: Boolean = false,
    shortcut: String? = null, // the keys that do the same, said after the label
    // The words already read, in place of labelResourceId, as a menu's button has them
    label: String? = null,
    contentAffectedByTooltip: @Composable () -> Unit,
) {
    if (labelResourceId == null && label == null) {
        contentAffectedByTooltip()
        return
    }

    var isPointerOver by remember { mutableStateOf(false) }
    var isPressed by remember { mutableStateOf(false) }
    // A finger has no hover: it holds the button, and the tooltip shows until it lifts
    var isTouchHeld by remember { mutableStateOf(false) }
    val shown = remember { MutableTransitionState(false) }
    LaunchedEffect(isPointerOver, isPressed, isTouchHeld) {
        if (isTouchHeld || (isPointerOver && !isPressed)) {
            delay(NoteeTooltipLook.DelayMillis)
            shown.targetState = true
        } else {
            // At once: no fade out, the next click must not meet the tooltip
            shown.targetState = false
        }
    }

    Box(
        modifier = modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    // Seen before the button takes it, without taking it
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val isTouch = event.changes.firstOrNull()?.type == PointerType.Touch
                    when (event.type) {
                        PointerEventType.Enter -> if (!isTouch) isPointerOver = true
                        PointerEventType.Exit -> { isPointerOver = false; isPressed = false; isTouchHeld = false }
                        PointerEventType.Press -> if (isTouch) isTouchHeld = true else isPressed = true
                        PointerEventType.Release -> if (isTouch) isTouchHeld = false
                    }
                }
            }
        }
    ) {
        contentAffectedByTooltip()
        if (shown.currentState || shown.targetState) {
            val gap = with(LocalDensity.current) { NoteeTooltipLook.Gap.roundToPx() }
            val margin = with(LocalDensity.current) { NoteeTooltipLook.WindowMargin.roundToPx() }
            Popup(
                popupPositionProvider = remember(gap, margin) { TooltipPlacement(gap, margin) },
                properties = PopupProperties(focusable = false),
            ) {
                AnimatedVisibility(
                    visibleState = shown,
                    enter = fadeIn(tween(NoteeTooltipLook.FadeMillis)),
                    exit = fadeOut(tween(0)),
                ) {
                    TooltipCard(label ?: stringResource(labelResourceId!!), shortcut)
                }
            }
        }
    }
}

// The tooltip's card: the menu's colours, its hairline and a soft shadow, small words
@Composable
internal fun TooltipCard(label: String, shortcut: String?) {
    val shape = RoundedCornerShape(NoteeTooltipLook.CornerRadius)
    val colors = Notee.colors
    Box(
        Modifier
            .widthIn(max = 280.dp)
            .shadow(4.dp, shape)
            .background(colors.menuBg, shape)
            .border(0.5.dp, colors.menuBorder, shape)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = buildAnnotatedString {
                append(label)
                if (shortcut != null) {
                    append("  ")
                    withStyle(SpanStyle(color = colors.textMuted)) { append(shortcut) }
                }
            },
            style = NoteeStyle().copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, color = colors.text),
        )
    }
}

// Under its button, or above it when the window has no room under it; centred on it, shifted to
// stay inside the window rather than be cut at its edge
internal class TooltipPlacement(private val gap: Int, private val margin: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val centred = anchorBounds.left + (anchorBounds.width - popupContentSize.width) / 2
        val x = centred.coerceAtMost(windowSize.width - margin - popupContentSize.width).coerceAtLeast(margin)
        val below = anchorBounds.bottom + gap
        val y = if (below + popupContentSize.height <= windowSize.height - margin) below
        else (anchorBounds.top - gap - popupContentSize.height).coerceAtLeast(margin)
        return IntOffset(x, y)
    }
}
