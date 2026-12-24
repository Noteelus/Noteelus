package com.melanoxy.noteelus.ui.screens.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.times
import com.melanoxy.noteelus.data.agenda.AgendaCalendarEventView
import com.melanoxy.noteelus.data.agenda.AgendaDate
import com.melanoxy.noteelus.data.agenda.inclusiveDateSpan
import com.melanoxy.noteelus.data.agenda.spanDayCount
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaCalendarEventCacheEntity
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.core.designsystem.icons.noteIconVector
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.time.Clock

data class DayTimelinePlacedEvent(
    val eventView: AgendaCalendarEventView,
    val startMin: Int,
    val endMin: Int,
    val columnIndex: Int,
    val columnCount: Int,
)

data class DayTimelineLayout(
    val allDayEvents: List<AgendaCalendarEventView>,
    val placedEvents: List<DayTimelinePlacedEvent>,
    val startHour: Int,
    val endHour: Int,
)

private data class ClampedDayEvent(
    val view: AgendaCalendarEventView,
    val startMin: Int,
    val endMin: Int,
)

fun formatClockTime(hour: Int, minute: Int): String =
    "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"

@Composable
fun rememberAgendaNowMillis(overrideNowMillis: Long? = null): Long {
    if (overrideNowMillis != null) return overrideNowMillis
    val state = produceState(initialValue = Clock.System.now().toEpochMilliseconds()) {
        while (true) {
            val now = Clock.System.now().toEpochMilliseconds()
            value = now
            val remainingMs = (60_000L - (now % 60_000L)).coerceAtLeast(1_000L) + 150L
            delay(remainingMs)
        }
    }
    return state.value
}

fun layoutDayTimelineEvents(
    date: AgendaDate,
    events: List<AgendaCalendarEventView>,
    defaultStartHour: Int = 8,
    defaultEndHour: Int = 21,
    includeHour: Int? = null,
): DayTimelineLayout {
    val allDay = events.filter { it.event.allDay }
    val dayStartMs = date.toLocalEpochMillis(0, 0)
    val dayEndMs = date.plusDays(1).toLocalEpochMillis(0, 0)
    val daySpanMin = 1440

    val timed = events.filter { !it.event.allDay }.mapNotNull { ev ->
        val sMs = ev.event.startEpochMs
        val eMs = max(ev.event.endEpochMs, sMs + 60_000L)
        if (eMs <= dayStartMs || sMs >= dayEndMs) return@mapNotNull null
        val startMin = if (sMs <= dayStartMs) 0 else ((sMs - dayStartMs) / 60_000L).toInt().coerceIn(0, daySpanMin - 15)
        val rawEndMin = if (eMs >= dayEndMs) daySpanMin else ((eMs - dayStartMs) / 60_000L).toInt().coerceIn(1, daySpanMin)
        val endMin = max(rawEndMin, startMin + 15).coerceAtMost(daySpanMin)
        ClampedDayEvent(ev, startMin, endMin)
    }.sortedWith(compareBy<ClampedDayEvent> { it.startMin }.thenByDescending { it.endMin })

    val earliestMin = timed.minOfOrNull { it.startMin }
    val latestMin = timed.maxOfOrNull { it.endMin }
    var startHour = if (earliestMin != null) min(defaultStartHour, earliestMin / 60).coerceIn(0, 23) else defaultStartHour
    var endHour = if (latestMin != null) max(defaultEndHour, (latestMin + 59) / 60).coerceIn(startHour + 1, 24) else defaultEndHour
    if (includeHour != null) {
        val clampedHour = includeHour.coerceIn(0, 23)
        startHour = min(startHour, clampedHour)
        endHour = max(endHour, (clampedHour + 1).coerceIn(startHour + 1, 24))
    }

    if (timed.isEmpty()) {
        return DayTimelineLayout(allDay, emptyList(), startHour, endHour)
    }

    // Group connected overlapping clusters so columnCount stays tight per cluster.
    val clusters = mutableListOf<MutableList<ClampedDayEvent>>()
    var currentCluster = mutableListOf<ClampedDayEvent>()
    var clusterEnd = -1
    for (item in timed) {
        if (currentCluster.isEmpty() || item.startMin < clusterEnd) {
            currentCluster.add(item)
            clusterEnd = max(clusterEnd, item.endMin)
        } else {
            clusters.add(currentCluster)
            currentCluster = mutableListOf(item)
            clusterEnd = item.endMin
        }
    }
    if (currentCluster.isNotEmpty()) clusters.add(currentCluster)

    val placed = mutableListOf<DayTimelinePlacedEvent>()
    for (cluster in clusters) {
        val colEnds = mutableListOf<Int>()
        val assignments = mutableListOf<Pair<ClampedDayEvent, Int>>()
        for (item in cluster) {
            var assigned = colEnds.indexOfFirst { it <= item.startMin }
            if (assigned < 0) {
                assigned = colEnds.size
                colEnds.add(item.endMin)
            } else {
                colEnds[assigned] = item.endMin
            }
            assignments.add(item to assigned)
        }
        val totalCols = colEnds.size.coerceAtLeast(1)
        for ((item, col) in assignments) {
            placed.add(
                DayTimelinePlacedEvent(
                    eventView = item.view,
                    startMin = item.startMin,
                    endMin = item.endMin,
                    columnIndex = col,
                    columnCount = totalCols,
                )
            )
        }
    }

    return DayTimelineLayout(
        allDayEvents = allDay,
        placedEvents = placed,
        startHour = startHour,
        endHour = endHour,
    )
}

@Composable
fun AgendaDayHourlyTimeline(
    date: AgendaDate,
    events: List<AgendaCalendarEventView>,
    isToday: Boolean,
    compact: Boolean,
    hourHeight: Dp,
    spaceById: Map<Long, SpaceEntity>,
    defaultAccent: AccentColor,
    onEditEvent: (AgendaCalendarEventView) -> Unit,
    onOpenNote: (Long) -> Unit,
    onHourClick: ((Int) -> Unit)? = null,
    nowMillis: Long? = null,
    focusTarget: AgendaCalendarFocusTarget? = null,
    hoverDelayMillis: Long = AgendaHoverInfoLook.DelayMillis,
    comfortable: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val effectiveNowMillis = rememberAgendaNowMillis(nowMillis)
    val currentNowParts = remember(effectiveNowMillis) { AgendaDate.fromEpochMillisToLocalDateTime(effectiveNowMillis) }
    val nowMin = currentNowParts.hour * 60 + currentNowParts.minute
    val nowHourForLayout = if (isToday && currentNowParts.date == date) currentNowParts.hour else null
    val layout = remember(date, events, nowHourForLayout) {
        layoutDayTimelineEvents(date, events, includeHour = nowHourForLayout)
    }
    val dateIso = remember(date) { date.toIso() }
    fun isEventFocused(ev: AgendaCalendarEventCacheEntity): Boolean {
        val target = focusTarget ?: return false
        if (target.dateIso != null && target.dateIso != dateIso) return false
        val targetEventId = target.eventId ?: return false
        if (ev.eventId != targetEventId) return false
        return target.calendarId == null || target.calendarId == ev.calendarId
    }
    val totalHours = layout.endHour - layout.startHour
    val totalHeight = hourHeight * totalHours
    val gutterWidth = when {
        compact -> 26.dp
        comfortable -> 46.dp
        else -> 40.dp
    }
    val gutterGap = if (compact) 6.dp else 8.dp
    val startBaseMin = layout.startHour * 60
    val endBaseMin = layout.endHour * 60
    val showNowLine = isToday && currentNowParts.date == date && nowMin in startBaseMin..endBaseMin

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
    ) {
        if (layout.allDayEvents.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                layout.allDayEvents.forEach { evView ->
                    val ev = evView.event
                    key(ev.accountEmail, ev.calendarId, ev.eventId) {
                        val interaction = remember { MutableInteractionSource() }
                        val isHovered by interaction.collectIsHoveredAsState()
                        val stripe = parseHexColorOrNull(evView.event.colorHex) ?: Notee.colors.accent
                        val focused = isEventFocused(ev)
                        val bringIntoView = remember(ev.eventId) { BringIntoViewRequester() }
                        LaunchedEffect(focused, focusTarget?.nonce) {
                            if (focused) bringIntoView.bringIntoView()
                        }
                        var titleTruncated by remember(ev.eventId, ev.title) { mutableStateOf(false) }
                        var noteBadgeHovered by remember(ev.eventId) { mutableStateOf(false) }
                        val (spanStart, spanEnd) = remember(ev.startEpochMs, ev.endEpochMs, ev.allDay) {
                            ev.inclusiveDateSpan()
                        }
                        val spanDays = remember(spanStart, spanEnd) {
                            (spanEnd.toEpochDay() - spanStart.toEpochDay() + 1L).toInt().coerceAtLeast(1)
                        }
                        val dayIndexInSpan = remember(date, spanStart, spanDays) {
                            (date.toEpochDay() - spanStart.toEpochDay() + 1L).toInt().coerceIn(1, spanDays)
                        }
                        val showHoverCard = titleTruncated || spanDays > 1 || !ev.location.isNullOrBlank() || (compact && evView.linkedNoteTitle != null)

                        AgendaHoverInfoBox(
                            enabled = showHoverCard,
                            suppressed = noteBadgeHovered,
                            delayMillis = hoverDelayMillis,
                            popupTestTag = "agenda_event_hover_${ev.eventId}",
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewRequester(bringIntoView),
                            popupContent = {
                                AgendaEventHoverCardContent(eventView = evView, stripeColor = stripe)
                            },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .testTag("agenda_timeline_event_${ev.eventId}")
                                    .clip(RoundedCornerShape(if (comfortable) 9.dp else 7.dp))
                                    .background(stripe.copy(alpha = if (focused) 0.28f else if (isHovered) 0.22f else 0.14f))
                                    .border(
                                        width = if (focused) 1.75.dp else 0.75.dp,
                                        color = if (focused) Notee.colors.accent else stripe.copy(alpha = if (isHovered) 0.70f else 0.35f),
                                        shape = RoundedCornerShape(if (comfortable) 9.dp else 7.dp),
                                    )
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(interactionSource = interaction, indication = null) { onEditEvent(evView) }
                                    .padding(
                                        horizontal = if (comfortable) 10.dp else 8.dp,
                                        vertical = if (comfortable) 8.dp else 5.dp,
                                    ),
                            ) {
                                Box(Modifier.width(if (comfortable) 3.5.dp else 3.dp).fillMaxHeight().clip(RoundedCornerShape(999.dp)).background(stripe))
                                Text(
                                    text = evView.event.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    onTextLayout = { titleTruncated = it.hasVisualOverflow },
                                    style = NoteeStyle().copy(
                                        fontSize = if (comfortable) 13.5.sp else 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Notee.colors.text,
                                    ),
                                    modifier = Modifier.weight(1f),
                                )
                                if (spanDays > 1) {
                                    Text(
                                        text = "$dayIndexInSpan/$spanDays",
                                        maxLines = 1,
                                        softWrap = false,
                                        style = NoteeStyle().copy(
                                            fontSize = if (comfortable) 11.5.sp else 9.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Notee.colors.textMuted,
                                        ),
                                    )
                                }
                                if (evView.linkedNoteTitle != null) {
                                    if (compact) {
                                        AgendaEventLinkedNoteIconBadge(
                                            title = evView.linkedNoteTitle!!,
                                            iconKey = evView.linkedNoteIcon,
                                            enabled = evView.linkedNoteId != null,
                                            accentBorderColor = stripe,
                                            onClick = { evView.linkedNoteId?.let(onOpenNote) },
                                            onHoveredChange = { noteBadgeHovered = it },
                                            modifier = Modifier.testTag("agenda_event_note_link_${ev.eventId}"),
                                        )
                                    } else {
                                        AgendaEventLinkedNoteChip(
                                            title = evView.linkedNoteTitle!!,
                                            iconKey = evView.linkedNoteIcon,
                                            enabled = evView.linkedNoteId != null,
                                            compact = false,
                                            accentBorderColor = stripe,
                                            onClick = { evView.linkedNoteId?.let(onOpenNote) },
                                            onHoveredChange = { noteBadgeHovered = it },
                                            modifier = Modifier
                                                .widthIn(max = 150.dp)
                                                .testTag("agenda_event_note_link_${ev.eventId}"),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Box(modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp)) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(totalHeight),
            ) {
            val contentStartX = gutterWidth + gutterGap
            val contentWidth = (maxWidth - contentStartX).coerceAtLeast(36.dp)

            // Hour grid rows + labels
            Column(modifier = Modifier.fillMaxSize()) {
                for (hour in layout.startHour until layout.endHour) {
                    key(hour) {
                        val slotInteraction = remember { MutableInteractionSource() }
                        val isSlotHovered by slotInteraction.collectIsHoveredAsState()
                        val label = if (compact) {
                            "${hour.toString().padStart(2, '0')}h"
                        } else {
                            "${hour.toString().padStart(2, '0')}:00"
                        }
                        val hideHourForNowLabel = showNowLine && !isSlotHovered && abs(hour * 60 - nowMin) <= 14
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(hourHeight),
                        ) {
                            Text(
                                text = label,
                                maxLines = 1,
                                softWrap = false,
                                textAlign = TextAlign.End,
                                style = NoteeStyle().copy(
                                    fontSize = when {
                                        compact -> 9.5.sp
                                        comfortable -> 12.sp
                                        else -> 10.5.sp
                                    },
                                    fontWeight = if (isSlotHovered) FontWeight.Medium else FontWeight.Normal,
                                    color = if (isSlotHovered) Notee.colors.text else Notee.colors.textHint.copy(alpha = 0.78f),
                                ),
                                modifier = Modifier
                                    .width(gutterWidth)
                                    .offset(y = (-5).dp)
                                    .alpha(if (hideHourForNowLabel) 0f else 1f),
                            )
                            HorizontalDivider(
                                color = Notee.colors.divider.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .padding(start = contentStartX)
                                    .align(Alignment.TopStart),
                            )
                            if (onHourClick != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(start = contentStartX, top = 2.dp, bottom = 2.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .then(
                                            if (isSlotHovered) {
                                                Modifier
                                                    .background(Notee.colors.text.copy(alpha = if (Notee.colors.isDark) 0.055f else 0.045f))
                                                    .border(
                                                        0.5.dp,
                                                        Notee.colors.border.copy(alpha = 0.65f),
                                                        RoundedCornerShape(6.dp),
                                                    )
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .clickable(interactionSource = slotInteraction, indication = null) { onHourClick(hour) },
                                ) {
                                    if (isSlotHovered) {
                                        Text(
                                            text = "+",
                                            maxLines = 1,
                                            softWrap = false,
                                            style = NoteeStyle().copy(
                                                fontSize = if (compact) 11.sp else 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = Notee.colors.textMuted,
                                            ),
                                            modifier = Modifier
                                                .align(Alignment.CenterStart)
                                                .padding(horizontal = if (compact) 7.dp else 9.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom closing hairline
            HorizontalDivider(
                color = Notee.colors.divider.copy(alpha = 0.45f),
                modifier = Modifier
                    .padding(start = contentStartX)
                    .align(Alignment.BottomStart),
            )

            // Timed events overlay
            layout.placedEvents.forEach { placed ->
                val evView = placed.eventView
                val ev = evView.event
                key(ev.accountEmail, ev.calendarId, ev.eventId) {
                    val cardInteraction = remember { MutableInteractionSource() }
                    val isCardHovered by cardInteraction.collectIsHoveredAsState()
                    val stripeColor = parseHexColorOrNull(ev.colorHex) ?: Notee.colors.accent
                    val spaceDot: Color? = null

                    val topDp = ((placed.startMin - startBaseMin) / 60f) * hourHeight
                    val rawHeightDp = ((placed.endMin - placed.startMin) / 60f) * hourHeight
                    val verticalInset = if (rawHeightDp >= 24.dp) 1.dp else 0.dp
                    val adjustedTopDp = topDp + verticalInset
                    val blockHeightDp = max(rawHeightDp.value - (verticalInset.value * 2f), if (compact) 24f else 30f).dp
                        .coerceAtMost((totalHeight - adjustedTopDp).coerceAtLeast(18.dp))

                    val gap = 3.dp
                    val colWidth = ((contentWidth - gap * (placed.columnCount - 1)) / placed.columnCount)
                        .coerceAtLeast(24.dp)
                    val xDp = contentStartX + (colWidth + gap) * placed.columnIndex

                    val startShort = AgendaDate.startTimeShort(ev.startEpochMs, ev.allDay)
                    val timeLabel = if (compact) startShort else AgendaDate.formatTimeRange(ev.startEpochMs, ev.endEpochMs, ev.allDay)
                    val isSingleLine = (compact && blockHeightDp < 40.dp) || (!compact && blockHeightDp < 34.dp)
                    val isTightMultiLine = !isSingleLine && blockHeightDp < 50.dp
                    val hasLinkedNote = evView.linkedNoteTitle != null
                    val showInlineNoteChip = hasLinkedNote && !isSingleLine && blockHeightDp >= (if (compact) 52.dp else 48.dp)
                    val showCompactNoteBadge = hasLinkedNote && !showInlineNoteChip
                    val verticalPad = when {
                        isSingleLine -> 3.dp
                        isTightMultiLine -> 4.dp
                        showInlineNoteChip && compact && blockHeightDp < 72.dp -> 5.dp
                        compact -> 7.dp
                        else -> 8.dp
                    }
                    val textSpacing = when {
                        isTightMultiLine -> 1.dp
                        compact -> 2.dp
                        else -> 3.dp
                    }
                    val cardCorner = if (isSingleLine) 6.dp else 8.dp
                    val focused = isEventFocused(ev)
                    val bringIntoView = remember(ev.eventId) { BringIntoViewRequester() }
                    LaunchedEffect(focused, focusTarget?.nonce) {
                        if (focused) bringIntoView.bringIntoView()
                    }
                    var titleTruncated by remember(ev.eventId, ev.title, colWidth, blockHeightDp) { mutableStateOf(false) }
                    var noteBadgeHovered by remember(ev.eventId) { mutableStateOf(false) }
                    val timedSpanDays = remember(ev.startEpochMs, ev.endEpochMs, ev.allDay) { ev.spanDayCount() }
                    val showHoverCard = titleTruncated || isSingleLine || compact || timedSpanDays > 1 || !ev.location.isNullOrBlank() || showCompactNoteBadge

                    val tintAlpha = if (Notee.colors.isDark) {
                        when {
                            focused -> 0.36f
                            isCardHovered -> 0.30f
                            else -> 0.22f
                        }
                    } else {
                        when {
                            focused -> 0.28f
                            isCardHovered -> 0.22f
                            else -> 0.14f
                        }
                    }
                    val borderAlpha = if (isCardHovered) 0.80f else 0.45f

                    AgendaHoverInfoBox(
                        enabled = showHoverCard,
                        suppressed = noteBadgeHovered,
                        delayMillis = hoverDelayMillis,
                        popupTestTag = "agenda_event_hover_${ev.eventId}",
                        modifier = Modifier
                            .offset(x = xDp, y = adjustedTopDp)
                            .width(colWidth)
                            .height(blockHeightDp)
                            .bringIntoViewRequester(bringIntoView),
                        popupContent = {
                            AgendaEventHoverCardContent(eventView = evView, stripeColor = stripeColor)
                        },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("agenda_timeline_event_${ev.eventId}")
                                .clip(RoundedCornerShape(cardCorner))
                                .background(Notee.colors.cardBg)
                                .background(stripeColor.copy(alpha = tintAlpha))
                                .border(
                                    width = if (focused) 1.75.dp else 0.75.dp,
                                    color = if (focused) Notee.colors.accent else stripeColor.copy(alpha = borderAlpha),
                                    shape = RoundedCornerShape(cardCorner),
                                )
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(interactionSource = cardInteraction, indication = null) { onEditEvent(evView) }
                                .padding(
                                    start = if (isSingleLine) 6.dp else if (compact) 8.dp else 10.dp,
                                    end = if (isSingleLine) 6.dp else if (compact) 9.dp else 11.dp,
                                    top = verticalPad,
                                    bottom = verticalPad,
                                ),
                            horizontalArrangement = Arrangement.spacedBy(if (isSingleLine) 6.dp else 8.dp),
                            verticalAlignment = if (isSingleLine) Alignment.CenterVertically else Alignment.Top,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(stripeColor),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(textSpacing),
                            ) {
                                if (isSingleLine) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = if (compact) "$timeLabel ${ev.title}" else "$timeLabel · ${ev.title}",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            onTextLayout = { titleTruncated = it.hasVisualOverflow },
                                            style = NoteeStyle().copy(
                                                fontSize = if (comfortable) 12.5.sp else 10.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = Notee.colors.text,
                                            ),
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (showCompactNoteBadge) {
                                            AgendaEventLinkedNoteIconBadge(
                                                title = evView.linkedNoteTitle!!,
                                                iconKey = evView.linkedNoteIcon,
                                                enabled = evView.linkedNoteId != null,
                                                accentBorderColor = stripeColor,
                                                onClick = { evView.linkedNoteId?.let(onOpenNote) },
                                                onHoveredChange = { noteBadgeHovered = it },
                                                modifier = Modifier.testTag("agenda_event_note_link_${ev.eventId}"),
                                            )
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = timeLabel,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = NoteeStyle().copy(
                                                fontSize = when {
                                                    compact -> 9.5.sp
                                                    comfortable -> 12.sp
                                                    else -> 10.5.sp
                                                },
                                                fontWeight = FontWeight.Medium,
                                                color = Notee.colors.textMuted,
                                            ),
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            if (showCompactNoteBadge) {
                                                AgendaEventLinkedNoteIconBadge(
                                                    title = evView.linkedNoteTitle!!,
                                                    iconKey = evView.linkedNoteIcon,
                                                    enabled = evView.linkedNoteId != null,
                                                    accentBorderColor = stripeColor,
                                                    onClick = { evView.linkedNoteId?.let(onOpenNote) },
                                                    onHoveredChange = { noteBadgeHovered = it },
                                                    modifier = Modifier.testTag("agenda_event_note_link_${ev.eventId}"),
                                                )
                                            }
                                            if (spaceDot != null) {
                                                Box(Modifier.size(5.dp).clip(CircleShape).background(spaceDot))
                                            }
                                        }
                                    }
                                    Text(
                                        text = ev.title,
                                        maxLines = if ((compact && blockHeightDp < 64.dp) || (showInlineNoteChip && compact && blockHeightDp < 78.dp)) 1 else 2,
                                        overflow = TextOverflow.Ellipsis,
                                        onTextLayout = { titleTruncated = it.hasVisualOverflow },
                                        style = NoteeStyle().copy(
                                            fontSize = when {
                                                compact -> 11.sp
                                                comfortable -> 14.sp
                                                else -> 12.sp
                                            },
                                            fontWeight = FontWeight.SemiBold,
                                            color = Notee.colors.text,
                                        ),
                                    )
                                    if (showInlineNoteChip) {
                                        AgendaEventLinkedNoteChip(
                                            title = evView.linkedNoteTitle!!,
                                            iconKey = evView.linkedNoteIcon,
                                            enabled = evView.linkedNoteId != null,
                                            compact = compact,
                                            accentBorderColor = stripeColor,
                                            onClick = { evView.linkedNoteId?.let(onOpenNote) },
                                            onHoveredChange = { noteBadgeHovered = it },
                                            modifier = Modifier.testTag("agenda_event_note_link_${ev.eventId}"),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Live subtle current-time indicator on Today
            if (showNowLine) {
                val nowY = ((nowMin - startBaseMin) / 60f) * hourHeight
                val rowHeight = 14.dp
                val nowRowY = (nowY - rowHeight / 2).coerceIn(-rowHeight / 2, (totalHeight - rowHeight / 2).coerceAtLeast(0.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(rowHeight)
                        .offset(y = nowRowY),
                ) {
                    Text(
                        text = formatClockTime(currentNowParts.hour, currentNowParts.minute),
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.End,
                        style = NoteeStyle().copy(
                            fontSize = when {
                                compact -> 8.5.sp
                                comfortable -> 11.sp
                                else -> 9.5.sp
                            },
                            lineHeight = when {
                                compact -> 9.sp
                                comfortable -> 12.sp
                                else -> 10.sp
                            },
                            lineHeightStyle = LineHeightStyle(
                                alignment = LineHeightStyle.Alignment.Center,
                                trim = LineHeightStyle.Trim.Both,
                            ),
                            fontWeight = FontWeight.Medium,
                            color = Notee.colors.accent.copy(alpha = 0.88f),
                        ),
                        modifier = Modifier.width(gutterWidth),
                    )
                    Spacer(Modifier.width((gutterGap - 2.dp).coerceAtLeast(0.dp)))
                    Box(Modifier.size(4.dp).clip(CircleShape).background(Notee.colors.accent.copy(alpha = 0.85f)))
                    Box(Modifier.weight(1f).height(1.dp).background(Notee.colors.accent.copy(alpha = 0.55f)))
                }
            }
            }
        }
    }
}

@Composable
internal fun AgendaEventLinkedNoteChip(
    title: String,
    iconKey: String?,
    enabled: Boolean,
    compact: Boolean,
    accentBorderColor: Color,
    onClick: () -> Unit,
    onHoveredChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    LaunchedEffect(hovered) { onHoveredChange(hovered) }
    DisposableEffect(Unit) { onDispose { onHoveredChange(false) } }
    NoteeTooltip(
        labelResourceId = null,
        label = title,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = modifier
                .clip(RoundedCornerShape(5.dp))
                .background(Notee.colors.cardBg.copy(alpha = if (hovered && enabled) 0.96f else 0.74f))
                .border(
                    0.5.dp,
                    if (hovered && enabled) Notee.colors.accent.copy(alpha = 0.75f) else accentBorderColor.copy(alpha = 0.35f),
                    RoundedCornerShape(5.dp),
                )
                .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
                .clickable(
                    enabled = enabled,
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                )
                .padding(horizontal = 5.dp, vertical = 2.dp),
        ) {
            Icon(
                imageVector = iconKey?.let(::noteIconVector) ?: ActionbarIconPack.FileDescription,
                contentDescription = null,
                tint = if (enabled) Notee.colors.accent else Notee.colors.textMuted,
                modifier = Modifier.size(if (compact) 10.dp else 11.dp),
            )
            Text(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(
                    fontSize = if (compact) 9.5.sp else 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (enabled) Notee.colors.accent else Notee.colors.textMuted,
                ),
            )
        }
    }
}

@Composable
internal fun AgendaEventLinkedNoteIconBadge(
    title: String,
    iconKey: String?,
    enabled: Boolean,
    accentBorderColor: Color,
    onClick: () -> Unit,
    onHoveredChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    LaunchedEffect(hovered) { onHoveredChange(hovered) }
    DisposableEffect(Unit) { onDispose { onHoveredChange(false) } }
    NoteeTooltip(
        labelResourceId = null,
        label = title,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .clip(RoundedCornerShape(5.dp))
                .background(Notee.colors.cardBg.copy(alpha = if (hovered && enabled) 0.96f else 0.74f))
                .border(
                    0.5.dp,
                    if (hovered && enabled) Notee.colors.accent.copy(alpha = 0.75f) else accentBorderColor.copy(alpha = 0.35f),
                    RoundedCornerShape(5.dp),
                )
                .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
                .clickable(
                    enabled = enabled,
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                )
                .padding(horizontal = 4.dp, vertical = 2.dp),
        ) {
            Icon(
                imageVector = iconKey?.let(::noteIconVector) ?: ActionbarIconPack.FileDescription,
                contentDescription = null,
                tint = if (enabled) Notee.colors.accent else Notee.colors.textMuted,
                modifier = Modifier.size(11.dp),
            )
        }
    }
}
