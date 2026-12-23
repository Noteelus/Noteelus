package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.core.platform.localOffsetAt
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

data class LocalDateTimeParts(
    val date: AgendaDate,
    val hour: Int,
    val minute: Int,
)

/**
 * Pure-Kotlin calendar date without platform/timezone library dependencies.
 * Uses Howard Hinnant's civil-from-days / days-from-civil algorithms for exact Gregorian math.
 */
data class AgendaDate(
    val year: Int,
    val month: Int,
    val day: Int,
) : Comparable<AgendaDate> {

    init {
        require(month in 1..12) { "Invalid month: $month" }
        require(day in 1..daysInMonth(year, month)) { "Invalid day $day for $year-$month" }
    }

    override fun compareTo(other: AgendaDate): Int {
        if (year != other.year) return year.compareTo(other.year)
        if (month != other.month) return month.compareTo(other.month)
        return day.compareTo(other.day)
    }

    fun toIso(): String = buildString(10) {
        append(year.toString().padStart(4, '0'))
        append('-')
        append(month.toString().padStart(2, '0'))
        append('-')
        append(day.toString().padStart(2, '0'))
    }

    fun toEpochDay(): Long {
        var y = year.toLong()
        val m = month.toLong()
        val d = day.toLong()
        if (m <= 2L) y -= 1L
        val era = (if (y >= 0L) y else y - 399L) / 400L
        val yoe = y - era * 400L
        val doy = (153L * (m + (if (m > 2L) -3L else 9L)) + 2L) / 5L + d - 1L
        val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
        return era * 146097L + doe - 719468L
    }

    fun plusDays(days: Int): AgendaDate = fromEpochDay(toEpochDay() + days.toLong())

    fun minusDays(days: Int): AgendaDate = fromEpochDay(toEpochDay() - days.toLong())

    /** 1 = Monday .. 7 = Sunday (ISO-8601). */
    val dayOfWeek: Int
        get() {
            // 1970-01-01 (epochDay 0) was Thursday (4).
            val zeroBased = MathFloorMod(toEpochDay() + 3L, 7L).toInt()
            return zeroBased + 1
        }

    /** Bitmask matching ISO day-of-week: Mon=1, Tue=2, ..., Sun=64. */
    val dayBit: Int
        get() = 1 shl (dayOfWeek - 1)

    fun weekStartMonday(): AgendaDate = minusDays(dayOfWeek - 1)

    fun weekDays(): List<AgendaDate> {
        val start = weekStartMonday()
        return List(7) { start.plusDays(it) }
    }

    /** Returns ISO-8601 `(weekYear, weekNumber)` where week 1 contains Jan 4. */
    fun isoWeekYearAndNumber(): Pair<Int, Int> {
        val thursday = weekStartMonday().plusDays(3)
        val weekYear = thursday.year
        val jan1 = AgendaDate(weekYear, 1, 1)
        val dayOfYearZeroBased = (thursday.toEpochDay() - jan1.toEpochDay()).toInt()
        val weekNumber = (dayOfYearZeroBased / 7) + 1
        return weekYear to weekNumber
    }

    fun weekNumber(): Int = isoWeekYearAndNumber().second

    fun isoWeekKey(): String {
        val (wYear, wNum) = isoWeekYearAndNumber()
        return "${wYear.toString().padStart(4, '0')}-W${wNum.toString().padStart(2, '0')}"
    }

    fun toLocalEpochMillis(hour: Int, minute: Int): Long {
        val utcApproxMs = toEpochDay() * MILLIS_PER_DAY +
            hour * MILLIS_PER_HOUR +
            minute * MILLIS_PER_MINUTE
        val firstOffset = localOffsetAt(Instant.fromEpochMilliseconds(utcApproxMs)).inWholeMilliseconds
        val candidate = utcApproxMs - firstOffset
        val refinedOffset = localOffsetAt(Instant.fromEpochMilliseconds(candidate)).inWholeMilliseconds
        return utcApproxMs - refinedOffset
    }

    companion object {
        private const val MILLIS_PER_MINUTE = 60_000L
        private const val MILLIS_PER_HOUR = 3_600_000L
        private const val MILLIS_PER_DAY = 86_400_000L

        fun fromEpochDay(epochDay: Long): AgendaDate {
            val z = epochDay + 719468L
            val era = (if (z >= 0L) z else z - 146096L) / 146097L
            val doe = z - era * 146097L
            val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
            var y = yoe + era * 400L
            val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
            val mp = (5L * doy + 2L) / 153L
            val d = doy - (153L * mp + 2L) / 5L + 1L
            val m = mp + (if (mp < 10L) 3L else -9L)
            if (m <= 2L) y += 1L
            return AgendaDate(y.toInt(), m.toInt(), d.toInt())
        }

        fun parse(iso: String?): AgendaDate? {
            if (iso == null || iso.length < 10) return null
            if (iso[4] != '-' || iso[7] != '-') return null
            val y = iso.substring(0, 4).toIntOrNull() ?: return null
            val m = iso.substring(5, 7).toIntOrNull() ?: return null
            val d = iso.substring(8, 10).toIntOrNull() ?: return null
            if (m !in 1..12 || d !in 1..daysInMonth(y, m)) return null
            return AgendaDate(y, m, d)
        }

        fun isLeapYear(year: Int): Boolean =
            (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)

        fun daysInMonth(year: Int, month: Int): Int = when (month) {
            1, 3, 5, 7, 8, 10, 12 -> 31
            4, 6, 9, 11 -> 30
            2 -> if (isLeapYear(year)) 29 else 28
            else -> 0
        }

        fun today(clock: Clock = Clock.System): AgendaDate =
            fromEpochMillisToLocalDateTime(clock.now().toEpochMilliseconds()).date

        fun fromEpochMillisToLocalDateTime(epochMs: Long): LocalDateTimeParts {
            val instant = Instant.fromEpochMilliseconds(epochMs)
            val shiftedMs = epochMs + localOffsetAt(instant).inWholeMilliseconds
            val epochDay = MathFloorDiv(shiftedMs, MILLIS_PER_DAY)
            val millisOfDay = MathFloorMod(shiftedMs, MILLIS_PER_DAY)
            val totalMinutes = (millisOfDay / MILLIS_PER_MINUTE).toInt()
            return LocalDateTimeParts(
                date = fromEpochDay(epochDay),
                hour = totalMinutes / 60,
                minute = totalMinutes % 60,
            )
        }

        fun formatRfc3339Utc(epochMs: Long): String {
            val epochDay = MathFloorDiv(epochMs, MILLIS_PER_DAY)
            val millisOfDay = MathFloorMod(epochMs, MILLIS_PER_DAY)
            val totalSeconds = (millisOfDay / 1000L).toInt()
            val hours = totalSeconds / 3600
            val minutes = (totalSeconds % 3600) / 60
            val seconds = totalSeconds % 60
            val date = fromEpochDay(epochDay)
            return "${date.toIso()}T${hours.twoDigits()}:${minutes.twoDigits()}:${seconds.twoDigits()}Z"
        }

        fun parseRfc3339EpochMillis(text: String): Long? {
            val trimmed = text.trim()
            if (trimmed.length < 20) return null
            val date = parse(trimmed.substring(0, 10)) ?: return null
            if (trimmed[10] != 'T' && trimmed[10] != 't') return null
            val hh = trimmed.substring(11, 13).toIntOrNull() ?: return null
            val mm = trimmed.substring(14, 16).toIntOrNull() ?: return null
            val ss = trimmed.substring(17, 19).toIntOrNull() ?: return null
            if (hh !in 0..23 || mm !in 0..59 || ss !in 0..60) return null

            var restIdx = 19
            if (restIdx < trimmed.length && trimmed[restIdx] == '.') {
                restIdx++
                while (restIdx < trimmed.length && trimmed[restIdx].isDigit()) restIdx++
            }
            if (restIdx >= trimmed.length) return null

            val offsetMillis = when (val tzChar = trimmed[restIdx]) {
                'Z', 'z' -> 0L
                '+', '-' -> {
                    val sign = if (tzChar == '+') 1L else -1L
                    val tzBody = trimmed.substring(restIdx + 1)
                    val colon = tzBody.indexOf(':')
                    val offH: Int
                    val offM: Int
                    if (colon >= 0) {
                        offH = tzBody.substring(0, colon).toIntOrNull() ?: return null
                        offM = tzBody.substring(colon + 1).take(2).toIntOrNull() ?: return null
                    } else if (tzBody.length >= 4) {
                        offH = tzBody.substring(0, 2).toIntOrNull() ?: return null
                        offM = tzBody.substring(2, 4).toIntOrNull() ?: return null
                    } else {
                        return null
                    }
                    sign * (offH * MILLIS_PER_HOUR + offM * MILLIS_PER_MINUTE)
                }
                else -> return null
            }

            val baseUtc = date.toEpochDay() * MILLIS_PER_DAY +
                hh * MILLIS_PER_HOUR +
                mm * MILLIS_PER_MINUTE +
                ss * 1000L
            return baseUtc - offsetMillis
        }

        fun formatTimeRange(startEpochMs: Long, endEpochMs: Long, allDay: Boolean): String {
            if (allDay) return ""
            val start = fromEpochMillisToLocalDateTime(startEpochMs)
            val end = fromEpochMillisToLocalDateTime(endEpochMs)
            val s = "${start.hour.twoDigits()}:${start.minute.twoDigits()}"
            val e = "${end.hour.twoDigits()}:${end.minute.twoDigits()}"
            return if (start.date == end.date && startEpochMs < endEpochMs) "$s – $e" else s
        }

        fun startTimeShort(startEpochMs: Long, allDay: Boolean): String {
            if (allDay) return ""
            val start = fromEpochMillisToLocalDateTime(startEpochMs)
            return "${start.hour.twoDigits()}:${start.minute.twoDigits()}"
        }

        private fun Int.twoDigits(): String = toString().padStart(2, '0')
    }
}

private fun MathFloorDiv(x: Long, y: Long): Long {
    var r = x / y
    if ((x xor y) < 0 && r * y != x) r--
    return r
}

private fun MathFloorMod(x: Long, y: Long): Long {
    val mod = x % y
    return if (mod != 0L && (x xor y) < 0) mod + y else mod
}

fun Int.isDaySelected(date: AgendaDate): Boolean = (this and date.dayBit) != 0
fun Int.toggleDayBit(dayOfWeek: Int): Int = this xor (1 shl (dayOfWeek - 1))
fun localOffsetMillisAt(epochMs: Long): Long = localOffsetAt(Instant.fromEpochMilliseconds(epochMs)).inWholeMilliseconds
fun oneHourLaterOffset(startEpochMs: Long): Long = startEpochMs + 1.hours.inWholeMilliseconds
