package com.melanoxy.noteelus.ui.screens.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.melanoxy.noteelus.data.agenda.AgendaDate
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.agenda_today_pill
import org.jetbrains.compose.resources.stringResource

internal fun buildCalendarMonthGrid(year: Int, month: Int): List<List<AgendaDate>> {
    val firstOfMonth = AgendaDate(year, month, 1)
    val gridStart = firstOfMonth.weekStartMonday()
    return List(6) { weekIdx ->
        val monday = gridStart.plusDays(weekIdx * 7)
        List(7) { dayIdx -> monday.plusDays(dayIdx) }
    }
}

internal fun stepCalendarMonth(year: Int, month: Int, deltaMonths: Int): Pair<Int, Int> {
    val total = year * 12 + (month - 1) + deltaMonths
    val minTotal = 1900 * 12
    val clamped = total.coerceAtLeast(minTotal)
    val nextYear = clamped / 12
    val nextMonth = (clamped % 12) + 1
    return nextYear to nextMonth
}

internal enum class AgendaDateNavMode {
    Days,
    Months,
    Years,
}

@Composable
fun AgendaDateNavigatorPopover(
    currentWeekStart: AgendaDate,
    today: AgendaDate,
    onJumpToDate: (AgendaDate) -> Unit,
    onResetToday: () -> Unit,
    onDismiss: () -> Unit,
    selectedDate: AgendaDate? = null,
) {
    val yOffsetPx = with(LocalDensity.current) { 34.dp.roundToPx() }
    val shape = RoundedCornerShape(12.dp)

    Popup(
        alignment = Alignment.TopStart,
        offset = IntOffset(0, yOffsetPx),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        AgendaDateNavigatorContent(
            currentWeekStart = currentWeekStart,
            today = today,
            selectedDate = selectedDate,
            onJumpToDate = onJumpToDate,
            onResetToday = onResetToday,
            onDismiss = onDismiss,
            touchFriendly = false,
            modifier = Modifier
                .width(276.dp)
                .shadow(8.dp, shape)
                .clip(shape)
                .background(Notee.colors.menuBg)
                .border(0.5.dp, Notee.colors.menuBorder, shape),
        )
    }
}

@Composable
fun AgendaDateNavigatorDialog(
    currentWeekStart: AgendaDate,
    today: AgendaDate,
    onJumpToDate: (AgendaDate) -> Unit,
    onResetToday: () -> Unit,
    onDismiss: () -> Unit,
    selectedDate: AgendaDate? = null,
) {
    val density = LocalDensity.current
    val containerSize = LocalWindowInfo.current.containerSize
    val windowWidth = with(density) { containerSize.width.toDp() }
    val windowHeight = with(density) { containerSize.height.toDp() }
    val dialogWidth = if (windowWidth > 0.dp) min(windowWidth * 0.92f, 356.dp) else 336.dp
    val maxHeight = if (windowHeight > 0.dp) windowHeight * 0.85f else 560.dp
    val shape = RoundedCornerShape(16.dp)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        AgendaDateNavigatorContent(
            currentWeekStart = currentWeekStart,
            today = today,
            selectedDate = selectedDate,
            onJumpToDate = onJumpToDate,
            onResetToday = onResetToday,
            onDismiss = onDismiss,
            touchFriendly = true,
            modifier = Modifier
                .width(dialogWidth)
                .heightIn(max = maxHeight)
                .shadow(12.dp, shape)
                .clip(shape)
                .background(Notee.colors.dialogBg)
                .border(1.dp, Notee.colors.menuBorder, shape)
                .verticalScroll(rememberScrollState()),
        )
    }
}

@Composable
internal fun AgendaDateNavigatorContent(
    currentWeekStart: AgendaDate,
    today: AgendaDate,
    onJumpToDate: (AgendaDate) -> Unit,
    onResetToday: () -> Unit,
    onDismiss: () -> Unit,
    selectedDate: AgendaDate? = null,
    touchFriendly: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val anchorDate = remember(currentWeekStart, selectedDate) {
        selectedDate ?: currentWeekStart.plusDays(3)
    }
    var navYear by remember(currentWeekStart, selectedDate) { mutableIntStateOf(anchorDate.year) }
    var navMonth by remember(currentWeekStart, selectedDate) { mutableIntStateOf(anchorDate.month) }
    var yearPageStart by remember(currentWeekStart, selectedDate) { mutableIntStateOf(anchorDate.year - 4) }
    var mode by remember { mutableStateOf(AgendaDateNavMode.Days) }

    val contentPadding = if (touchFriendly) 14.dp else 10.dp
    val sectionSpacing = if (touchFriendly) 10.dp else 8.dp
    val navButtonSize = if (touchFriendly) 38.dp else 26.dp
    val navIconSize = if (touchFriendly) 20.dp else 16.dp
    val headerFontSize = if (touchFriendly) 14.sp else 12.sp
    val weekColWidth = if (touchFriendly) 34.dp else 26.dp
    val dayRowHeight = if (touchFriendly) 40.dp else 28.dp
    val dayCircleSize = if (touchFriendly) 32.dp else 24.dp
    val dayFontSize = if (touchFriendly) 13.5.sp else 11.5.sp
    val weekNumFontSize = if (touchFriendly) 11.5.sp else 10.sp
    val weekdayFontSize = if (touchFriendly) 11.5.sp else 10.5.sp
    val tileHeight = if (touchFriendly) 44.dp else 34.dp
    val tileFontSize = if (touchFriendly) 13.5.sp else 12.sp
    val todayButtonHeight = if (touchFriendly) 40.dp else 28.dp
    val todayFontSize = if (touchFriendly) 13.sp else 11.5.sp
    val swipeThresholdPx = with(LocalDensity.current) { 48.dp.toPx() }

    fun stepBackward() {
        when (mode) {
            AgendaDateNavMode.Days -> {
                val (y, m) = stepCalendarMonth(navYear, navMonth, -1)
                navYear = y
                navMonth = m
            }
            AgendaDateNavMode.Months -> navYear = (navYear - 1).coerceAtLeast(1900)
            AgendaDateNavMode.Years -> yearPageStart = (yearPageStart - 12).coerceAtLeast(1900)
        }
    }

    fun stepForward() {
        when (mode) {
            AgendaDateNavMode.Days -> {
                val (y, m) = stepCalendarMonth(navYear, navMonth, 1)
                navYear = y
                navMonth = m
            }
            AgendaDateNavMode.Months -> navYear += 1
            AgendaDateNavMode.Years -> yearPageStart += 12
        }
    }

    Column(
        modifier = modifier.padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(sectionSpacing),
    ) {
        // Navigation header: [<]  Month Year / Year / Year-Range  [>]
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (touchFriendly) 6.dp else 4.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(navButtonSize)
                    .clip(RoundedCornerShape(if (touchFriendly) 9.dp else 6.dp))
                    .background(if (touchFriendly) Notee.colors.insetBg else Color.Transparent)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { stepBackward() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = null,
                    tint = Notee.colors.textMuted,
                    modifier = Modifier.size(navIconSize),
                )
            }

            val headerTitle = when (mode) {
                AgendaDateNavMode.Days -> "${monthFullLabel(navMonth)} $navYear"
                AgendaDateNavMode.Months -> navYear.toString()
                AgendaDateNavMode.Years -> "$yearPageStart – ${yearPageStart + 11}"
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(navButtonSize)
                    .clip(RoundedCornerShape(if (touchFriendly) 9.dp else 6.dp))
                    .background(Notee.colors.insetBg)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable {
                        mode = when (mode) {
                            AgendaDateNavMode.Days -> AgendaDateNavMode.Months
                            AgendaDateNavMode.Months -> {
                                yearPageStart = (navYear - 4).coerceAtLeast(1900)
                                AgendaDateNavMode.Years
                            }
                            AgendaDateNavMode.Years -> AgendaDateNavMode.Days
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
            ) {
                Text(
                    text = headerTitle,
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle().copy(
                        fontSize = headerFontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = Notee.colors.text,
                    ),
                )
                if (mode != AgendaDateNavMode.Years) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        tint = Notee.colors.textMuted,
                        modifier = Modifier.size(if (touchFriendly) 16.dp else 14.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(navButtonSize)
                    .clip(RoundedCornerShape(if (touchFriendly) 9.dp else 6.dp))
                    .background(if (touchFriendly) Notee.colors.insetBg else Color.Transparent)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { stepForward() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = Notee.colors.textMuted,
                    modifier = Modifier.size(navIconSize),
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(currentWeekStart, selectedDate) {
                    var totalDragX = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { totalDragX = 0f },
                        onHorizontalDrag = { _, dragAmount -> totalDragX += dragAmount },
                        onDragEnd = {
                            if (totalDragX <= -swipeThresholdPx) {
                                stepForward()
                            } else if (totalDragX >= swipeThresholdPx) {
                                stepBackward()
                            }
                            totalDragX = 0f
                        },
                        onDragCancel = { totalDragX = 0f },
                    )
                },
            verticalArrangement = Arrangement.spacedBy(sectionSpacing),
        ) {
            when (mode) {
                AgendaDateNavMode.Days -> {
                    val grid = remember(navYear, navMonth) { buildCalendarMonthGrid(navYear, navMonth) }

                    // Weekday headers aligned with week-number column
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Spacer(Modifier.width(weekColWidth))
                        for (dow in 1..7) {
                            Text(
                                text = weekdayShortLabel(dow).take(1).uppercase(),
                                textAlign = TextAlign.Center,
                                style = NoteeStyle().copy(
                                    fontSize = weekdayFontSize,
                                    fontWeight = FontWeight.Medium,
                                    color = Notee.colors.textHint,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(if (touchFriendly) 4.dp else 2.dp)) {
                        grid.forEach { week ->
                            val rowMonday = week.first()
                            val isActiveWeek = rowMonday == currentWeekStart
                            val rowInteraction = remember(rowMonday) { MutableInteractionSource() }
                            val isRowHovered by rowInteraction.collectIsHoveredAsState()
                            val rowBg = when {
                                isActiveWeek -> Notee.colors.accent.copy(alpha = 0.13f)
                                isRowHovered -> Notee.colors.menuLit
                                else -> Color.Transparent
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(if (touchFriendly) 9.dp else 7.dp))
                                    .background(rowBg)
                                    .hoverable(rowInteraction),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // Clickable ISO week number jumps directly to that week
                                Box(
                                    modifier = Modifier
                                        .width(weekColWidth)
                                        .height(dayRowHeight)
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .clickable {
                                            onJumpToDate(rowMonday)
                                            onDismiss()
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = rowMonday.weekNumber().toString(),
                                        maxLines = 1,
                                        softWrap = false,
                                        style = NoteeStyle().copy(
                                            fontSize = weekNumFontSize,
                                            fontWeight = if (isActiveWeek) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isActiveWeek) Notee.colors.accent else Notee.colors.textHint,
                                        ),
                                    )
                                }

                                week.forEach { day ->
                                    val isTodayCell = day == today
                                    val isSelectedCell = selectedDate != null && day == selectedDate && !isTodayCell
                                    val isInMonth = day.month == navMonth
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(dayRowHeight)
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .clickable {
                                                onJumpToDate(day)
                                                onDismiss()
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(dayCircleSize)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        isTodayCell -> Notee.colors.accent
                                                        isSelectedCell -> Notee.colors.accent.copy(alpha = 0.14f)
                                                        else -> Color.Transparent
                                                    }
                                                )
                                                .then(
                                                    if (isSelectedCell) {
                                                        Modifier.border(1.5.dp, Notee.colors.accent, CircleShape)
                                                    } else {
                                                        Modifier
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = day.day.toString(),
                                                maxLines = 1,
                                                softWrap = false,
                                                style = NoteeStyle().copy(
                                                    fontSize = dayFontSize,
                                                    fontWeight = if (isTodayCell || isSelectedCell || isActiveWeek) FontWeight.SemiBold else FontWeight.Normal,
                                                    color = when {
                                                        isTodayCell -> Notee.colors.onAccent
                                                        isSelectedCell -> Notee.colors.accent
                                                        isInMonth -> Notee.colors.text
                                                        else -> Notee.colors.textHint.copy(alpha = 0.55f)
                                                    },
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AgendaDateNavMode.Months -> {
                    val gridGap = if (touchFriendly) 8.dp else 6.dp
                    Column(verticalArrangement = Arrangement.spacedBy(gridGap)) {
                        for (rowIdx in 0 until 4) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(gridGap),
                            ) {
                                for (colIdx in 0 until 3) {
                                    val m = rowIdx * 3 + colIdx + 1
                                    val isSelectedMonth = navYear == anchorDate.year && m == anchorDate.month
                                    val isTodayMonth = navYear == today.year && m == today.month && !isSelectedMonth
                                    val tileShape = RoundedCornerShape(if (touchFriendly) 10.dp else 8.dp)
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(tileHeight)
                                            .clip(tileShape)
                                            .background(if (isSelectedMonth) Notee.colors.accent.copy(alpha = 0.14f) else Notee.colors.insetBg)
                                            .then(
                                                if (isTodayMonth) {
                                                    Modifier.border(1.dp, Notee.colors.accent.copy(alpha = 0.45f), tileShape)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .clickable {
                                                navMonth = m
                                                mode = AgendaDateNavMode.Days
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = monthShortLabel(m).replaceFirstChar { it.uppercase() },
                                            maxLines = 1,
                                            softWrap = false,
                                            style = NoteeStyle().copy(
                                                fontSize = tileFontSize,
                                                fontWeight = if (isSelectedMonth || isTodayMonth) FontWeight.SemiBold else FontWeight.Medium,
                                                color = if (isSelectedMonth || isTodayMonth) Notee.colors.accent else Notee.colors.text,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                AgendaDateNavMode.Years -> {
                    val gridGap = if (touchFriendly) 8.dp else 6.dp
                    Column(verticalArrangement = Arrangement.spacedBy(gridGap)) {
                        for (rowIdx in 0 until 4) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(gridGap),
                            ) {
                                for (colIdx in 0 until 3) {
                                    val y = yearPageStart + rowIdx * 3 + colIdx
                                    val isSelectedYear = y == anchorDate.year
                                    val isTodayYear = y == today.year && !isSelectedYear
                                    val tileShape = RoundedCornerShape(if (touchFriendly) 10.dp else 8.dp)
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(tileHeight)
                                            .clip(tileShape)
                                            .background(if (isSelectedYear) Notee.colors.accent.copy(alpha = 0.14f) else Notee.colors.insetBg)
                                            .then(
                                                if (isTodayYear) {
                                                    Modifier.border(1.dp, Notee.colors.accent.copy(alpha = 0.45f), tileShape)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .clickable {
                                                navYear = y
                                                mode = AgendaDateNavMode.Months
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = y.toString(),
                                            maxLines = 1,
                                            softWrap = false,
                                            style = NoteeStyle().copy(
                                                fontSize = tileFontSize,
                                                fontWeight = if (isSelectedYear || isTodayYear) FontWeight.SemiBold else FontWeight.Medium,
                                                color = if (isSelectedYear || isTodayYear) Notee.colors.accent else Notee.colors.text,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = Notee.colors.divider)

        // Quick return to Today shortcut
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(todayButtonHeight)
                .clip(RoundedCornerShape(if (touchFriendly) 9.dp else 7.dp))
                .background(Notee.colors.insetBg)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable {
                    onResetToday()
                    onDismiss()
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "${stringResource(Res.string.agenda_today_pill)} · ${weekdayShortLabel(today.dayOfWeek)} ${today.day} ${monthShortLabel(today.month)}",
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(
                    fontSize = todayFontSize,
                    fontWeight = FontWeight.Medium,
                    color = Notee.colors.accent,
                ),
            )
        }
    }
}
