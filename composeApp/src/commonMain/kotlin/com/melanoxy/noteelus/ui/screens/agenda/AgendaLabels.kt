package com.melanoxy.noteelus.ui.screens.agenda

import androidx.compose.runtime.Composable
import com.melanoxy.noteelus.data.agenda.AgendaDate
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.ui.theme.containerSwatchOf
import androidx.compose.ui.graphics.Color
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.agenda_month_1
import noteelus.composeapp.generated.resources.agenda_month_10
import noteelus.composeapp.generated.resources.agenda_month_11
import noteelus.composeapp.generated.resources.agenda_month_12
import noteelus.composeapp.generated.resources.agenda_month_2
import noteelus.composeapp.generated.resources.agenda_month_3
import noteelus.composeapp.generated.resources.agenda_month_4
import noteelus.composeapp.generated.resources.agenda_month_5
import noteelus.composeapp.generated.resources.agenda_month_6
import noteelus.composeapp.generated.resources.agenda_month_7
import noteelus.composeapp.generated.resources.agenda_month_8
import noteelus.composeapp.generated.resources.agenda_month_9
import noteelus.composeapp.generated.resources.agenda_month_full_1
import noteelus.composeapp.generated.resources.agenda_month_full_10
import noteelus.composeapp.generated.resources.agenda_month_full_11
import noteelus.composeapp.generated.resources.agenda_month_full_12
import noteelus.composeapp.generated.resources.agenda_month_full_2
import noteelus.composeapp.generated.resources.agenda_month_full_3
import noteelus.composeapp.generated.resources.agenda_month_full_4
import noteelus.composeapp.generated.resources.agenda_month_full_5
import noteelus.composeapp.generated.resources.agenda_month_full_6
import noteelus.composeapp.generated.resources.agenda_month_full_7
import noteelus.composeapp.generated.resources.agenda_month_full_8
import noteelus.composeapp.generated.resources.agenda_month_full_9
import noteelus.composeapp.generated.resources.agenda_weekday_full_fri
import noteelus.composeapp.generated.resources.agenda_weekday_full_mon
import noteelus.composeapp.generated.resources.agenda_weekday_full_sat
import noteelus.composeapp.generated.resources.agenda_weekday_full_sun
import noteelus.composeapp.generated.resources.agenda_weekday_full_thu
import noteelus.composeapp.generated.resources.agenda_weekday_full_tue
import noteelus.composeapp.generated.resources.agenda_weekday_full_wed
import noteelus.composeapp.generated.resources.agenda_weekday_short_fri
import noteelus.composeapp.generated.resources.agenda_weekday_short_mon
import noteelus.composeapp.generated.resources.agenda_weekday_short_sat
import noteelus.composeapp.generated.resources.agenda_weekday_short_sun
import noteelus.composeapp.generated.resources.agenda_weekday_short_thu
import noteelus.composeapp.generated.resources.agenda_weekday_short_tue
import noteelus.composeapp.generated.resources.agenda_weekday_short_wed
import org.jetbrains.compose.resources.stringResource

@Composable
fun weekdayShortLabel(dayOfWeek: Int): String = stringResource(
    when (dayOfWeek) {
        1 -> Res.string.agenda_weekday_short_mon
        2 -> Res.string.agenda_weekday_short_tue
        3 -> Res.string.agenda_weekday_short_wed
        4 -> Res.string.agenda_weekday_short_thu
        5 -> Res.string.agenda_weekday_short_fri
        6 -> Res.string.agenda_weekday_short_sat
        else -> Res.string.agenda_weekday_short_sun
    }
)

@Composable
fun weekdayFullLabel(dayOfWeek: Int): String = stringResource(
    when (dayOfWeek) {
        1 -> Res.string.agenda_weekday_full_mon
        2 -> Res.string.agenda_weekday_full_tue
        3 -> Res.string.agenda_weekday_full_wed
        4 -> Res.string.agenda_weekday_full_thu
        5 -> Res.string.agenda_weekday_full_fri
        6 -> Res.string.agenda_weekday_full_sat
        else -> Res.string.agenda_weekday_full_sun
    }
)

@Composable
fun monthShortLabel(month: Int): String = stringResource(
    when (month) {
        1 -> Res.string.agenda_month_1
        2 -> Res.string.agenda_month_2
        3 -> Res.string.agenda_month_3
        4 -> Res.string.agenda_month_4
        5 -> Res.string.agenda_month_5
        6 -> Res.string.agenda_month_6
        7 -> Res.string.agenda_month_7
        8 -> Res.string.agenda_month_8
        9 -> Res.string.agenda_month_9
        10 -> Res.string.agenda_month_10
        11 -> Res.string.agenda_month_11
        else -> Res.string.agenda_month_12
    }
)

@Composable
fun monthFullLabel(month: Int): String = stringResource(
    when (month) {
        1 -> Res.string.agenda_month_full_1
        2 -> Res.string.agenda_month_full_2
        3 -> Res.string.agenda_month_full_3
        4 -> Res.string.agenda_month_full_4
        5 -> Res.string.agenda_month_full_5
        6 -> Res.string.agenda_month_full_6
        7 -> Res.string.agenda_month_full_7
        8 -> Res.string.agenda_month_full_8
        9 -> Res.string.agenda_month_full_9
        10 -> Res.string.agenda_month_full_10
        11 -> Res.string.agenda_month_full_11
        else -> Res.string.agenda_month_full_12
    }
)

@Composable
fun formatWeekRangeLabel(weekStart: AgendaDate): String {
    val weekEnd = weekStart.plusDays(6)
    val startMonth = monthShortLabel(weekStart.month)
    val endMonth = monthShortLabel(weekEnd.month)
    return if (weekStart.month == weekEnd.month) {
        "${weekStart.day} – ${weekEnd.day} $endMonth"
    } else {
        "${weekStart.day} $startMonth – ${weekEnd.day} $endMonth"
    }
}

@Composable
internal fun formatAgendaEventShortMeta(
    dateIso: String,
    startEpochMs: Long,
    endEpochMs: Long,
    allDay: Boolean,
): String {
    val date = AgendaDate.parse(dateIso)
    val dateLabel = if (date != null) "${date.day} ${monthShortLabel(date.month)}" else dateIso
    if (allDay || startEpochMs <= 0L) return dateLabel
    val startParts = AgendaDate.fromEpochMillisToLocalDateTime(startEpochMs)
    val startHm = "${startParts.hour.toString().padStart(2, '0')}:${startParts.minute.toString().padStart(2, '0')}"
    if (endEpochMs <= startEpochMs) return "$dateLabel · $startHm"
    val endParts = AgendaDate.fromEpochMillisToLocalDateTime(endEpochMs)
    val endHm = "${endParts.hour.toString().padStart(2, '0')}:${endParts.minute.toString().padStart(2, '0')}"
    return "$dateLabel · $startHm–$endHm"
}

fun magnetColorOf(colorName: String?): Color {
    val enumVal = ContainerColor.entries.firstOrNull { it.name == colorName } ?: ContainerColor.Grey
    return containerSwatchOf(enumVal)
}

fun parseHexColorOrNull(hex: String?): Color? {
    val clean = hex?.trim()?.removePrefix("#") ?: return null
    if (clean.length != 6) return null
    val rgb = clean.toLongOrNull(16) ?: return null
    return Color(0xFF000000L or rgb)
}
