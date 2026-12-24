package com.melanoxy.noteelus.ui.screens.agenda

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.melanoxy.noteelus.data.agenda.AgendaCalendarEventView
import com.melanoxy.noteelus.data.agenda.AgendaDate
import com.melanoxy.noteelus.data.agenda.inclusiveDateSpan
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.core.designsystem.icons.noteIconVector
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import kotlinx.coroutines.delay
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.agenda_all_day
import com.melanoxy.noteelus.core.resources.agenda_event_days_count
import org.jetbrains.compose.resources.stringResource

internal object AgendaHoverInfoLook {
    const val DelayMillis = 320L
    const val FadeMillis = 100
    val Gap = 6.dp
    val WindowMargin = 6.dp
    val CornerRadius = 8.dp
}

/**
 * Non-interactive hover card shown when a calendar item is truncated or hides details
 * (such as end time, location, linked note, or magnet detail). Observes pointer events on
 * [PointerEventPass.Initial] without consuming them and hides immediately on press or exit.
 */
@Composable
internal fun AgendaHoverInfoBox(
    enabled: Boolean,
    suppressed: Boolean = false,
    delayMillis: Long = AgendaHoverInfoLook.DelayMillis,
    popupTestTag: String = "agenda_hover_info_card",
    modifier: Modifier = Modifier,
    popupContent: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    var isPointerOver by remember { mutableStateOf(false) }
    var isPressed by remember { mutableStateOf(false) }
    val shown = remember { MutableTransitionState(false) }

    LaunchedEffect(enabled, suppressed, isPointerOver, isPressed, delayMillis) {
        if (enabled && !suppressed && isPointerOver && !isPressed) {
            if (delayMillis > 0L) delay(delayMillis)
            shown.targetState = true
        } else {
            shown.targetState = false
        }
    }

    Box(
        modifier = modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val isTouch = event.changes.firstOrNull()?.type == PointerType.Touch
                    if (isTouch) continue
                    when (event.type) {
                        PointerEventType.Enter -> isPointerOver = true
                        PointerEventType.Exit -> {
                            isPointerOver = false
                            isPressed = false
                        }
                        PointerEventType.Press -> isPressed = true
                    }
                }
            }
        }
    ) {
        content()
        if (enabled && !suppressed && !isPressed && (shown.currentState || shown.targetState)) {
            val gap = with(LocalDensity.current) { AgendaHoverInfoLook.Gap.roundToPx() }
            val margin = with(LocalDensity.current) { AgendaHoverInfoLook.WindowMargin.roundToPx() }
            Popup(
                popupPositionProvider = remember(gap, margin) { AgendaHoverInfoPlacement(gap, margin) },
                properties = PopupProperties(focusable = false),
            ) {
                AnimatedVisibility(
                    visibleState = shown,
                    enter = fadeIn(tween(AgendaHoverInfoLook.FadeMillis)),
                    exit = fadeOut(tween(0)),
                ) {
                    val shape = RoundedCornerShape(AgendaHoverInfoLook.CornerRadius)
                    Box(
                        modifier = Modifier
                            .testTag(popupTestTag)
                            .widthIn(min = 140.dp, max = 280.dp)
                            .shadow(6.dp, shape)
                            .background(Notee.colors.menuBg, shape)
                            .border(0.5.dp, Notee.colors.menuBorder, shape)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        popupContent()
                    }
                }
            }
        }
    }
}

@Composable
internal fun AgendaEventHoverCardContent(
    eventView: AgendaCalendarEventView,
    stripeColor: Color,
) {
    val ev = eventView.event
    val (spanStart, spanEnd) = remember(ev.startEpochMs, ev.endEpochMs, ev.allDay) {
        ev.inclusiveDateSpan()
    }
    val spanDays = (spanEnd.toEpochDay() - spanStart.toEpochDay() + 1L).toInt().coerceAtLeast(1)
    val timeLabel = if (spanDays > 1) {
        val showYear = spanStart.year != spanEnd.year
        val startStr = "${spanStart.day} ${monthShortLabel(spanStart.month)}${if (showYear) " ${spanStart.year}" else ""}"
        val endStr = "${spanEnd.day} ${monthShortLabel(spanEnd.month)}${if (showYear) " ${spanEnd.year}" else ""}"
        if (ev.allDay) {
            "$startStr → $endStr · ${stringResource(Res.string.agenda_event_days_count, spanDays)}"
        } else {
            val sTime = AgendaDate.startTimeShort(ev.startEpochMs, false)
            val eTime = AgendaDate.startTimeShort(ev.endEpochMs, false)
            "$startStr $sTime → $endStr $eTime"
        }
    } else if (ev.allDay) {
        stringResource(Res.string.agenda_all_day)
    } else {
        AgendaDate.formatTimeRange(ev.startEpochMs, ev.endEpochMs, ev.allDay)
    }
    val location = ev.location?.trim()?.takeIf { it.isNotEmpty() }

    Row(
        modifier = Modifier.height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(999.dp))
                .background(stripeColor),
        )
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = ev.title,
                style = NoteeStyle().copy(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Notee.colors.text,
                ),
            )
            Text(
                text = timeLabel,
                style = NoteeStyle().copy(
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Notee.colors.textMuted,
                ),
            )
            if (location != null) {
                Text(
                    text = location,
                    style = NoteeStyle().copy(
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = Notee.colors.textMuted,
                    ),
                )
            }
            if (eventView.linkedNoteTitle != null) {
                AgendaHoverMetaLine(
                    icon = eventView.linkedNoteIcon?.let(::noteIconVector) ?: ActionbarIconPack.FileDescription,
                    text = eventView.linkedNoteTitle!!,
                    tint = Notee.colors.accent,
                )
            }
        }
    }
}

@Composable
internal fun AgendaSimpleHoverCardContent(
    title: String,
    subtitle: String? = null,
    accentColor: Color? = null,
    metaLines: List<Triple<ImageVector, String, Color>> = emptyList(),
) {
    Row(
        modifier = Modifier.height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (accentColor != null) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(accentColor),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = title,
                style = NoteeStyle().copy(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Notee.colors.text,
                ),
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = NoteeStyle().copy(
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = Notee.colors.textMuted,
                    ),
                )
            }
            metaLines.forEach { (icon, text, tint) ->
                AgendaHoverMetaLine(icon = icon, text = text, tint = tint)
            }
        }
    }
}

@Composable
private fun AgendaHoverMetaLine(
    icon: ImageVector,
    text: String,
    tint: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(11.dp),
        )
        Text(
            text = text,
            style = NoteeStyle().copy(
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium,
                color = tint,
            ),
        )
    }
}

private class AgendaHoverInfoPlacement(
    private val gap: Int,
    private val margin: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val belowY = anchorBounds.bottom + gap
        val aboveY = anchorBounds.top - gap - popupContentSize.height
        val centredX = anchorBounds.left + (anchorBounds.width - popupContentSize.width) / 2
        val clampedX = centredX
            .coerceAtMost((windowSize.width - margin - popupContentSize.width).coerceAtLeast(margin))
            .coerceAtLeast(margin)

        if (belowY + popupContentSize.height <= windowSize.height - margin) {
            return IntOffset(clampedX, belowY)
        }
        if (aboveY >= margin) {
            return IntOffset(clampedX, aboveY)
        }

        // Tall anchor fallback: place beside it (right, then left) so we never cover the hovered item
        val rightX = anchorBounds.right + gap
        val leftX = anchorBounds.left - gap - popupContentSize.width
        val clampedY = anchorBounds.top
            .coerceAtMost((windowSize.height - margin - popupContentSize.height).coerceAtLeast(margin))
            .coerceAtLeast(margin)
        if (rightX + popupContentSize.width <= windowSize.width - margin) {
            return IntOffset(rightX, clampedY)
        }
        if (leftX >= margin) {
            return IntOffset(leftX, clampedY)
        }
        return IntOffset(clampedX, belowY.coerceAtMost((windowSize.height - margin - popupContentSize.height).coerceAtLeast(margin)).coerceAtLeast(margin))
    }
}
