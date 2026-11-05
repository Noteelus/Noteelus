package com.melanoxy.noteelus.ui.components.fileTree

import kotlin.time.Clock
import kotlin.time.Instant

// The date beside a row while the explorer is sorted by Date: the day, the short month in the
// device's language, the year when it is not this one, then the time. « 5 nov. 08:36 »
fun explorerDateLabel(instant: Instant, now: Instant = Clock.System.now()): String {
    val millis = instant.toEpochMilliseconds()
    val withYear = localYearOf(millis) != localYearOf(now.toEpochMilliseconds())
    return formatLocalDate(millis, if (withYear) "d MMM yyyy HH:mm" else "d MMM HH:mm")
}

// In the device's time zone and language; the pattern is a Unicode date pattern
expect fun formatLocalDate(epochMillis: Long, pattern: String): String

expect fun localYearOf(epochMillis: Long): Int
