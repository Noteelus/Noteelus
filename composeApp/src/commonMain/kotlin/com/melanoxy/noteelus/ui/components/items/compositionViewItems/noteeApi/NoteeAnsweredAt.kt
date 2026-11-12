package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeApi

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.melanoxy.noteelus.ui.components.fileTree.explorerDateLabel
import kotlinx.coroutines.delay
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.time_hours_ago
import noteelus.composeapp.generated.resources.time_just_now
import noteelus.composeapp.generated.resources.time_minutes_ago
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.Instant

private const val MINUTE_MILLIS = 60_000L
private const val HOUR_MILLIS = 60 * MINUTE_MILLIS
private const val DAY_MILLIS = 24 * HOUR_MILLIS

// How long ago something arrived, as the app says it: « à l'instant », minutes, hours, then the
// date as the explorer writes it once a day has gone by
internal sealed interface NoteeAgo {
    data object JustNow : NoteeAgo
    data class Minutes(val count: Long) : NoteeAgo
    data class Hours(val count: Long) : NoteeAgo
    // With the time it was read at, which says whether the year is written
    data class Date(val at: Instant, val now: Instant) : NoteeAgo
}

internal fun noteeAgoOf(atMillis: Long, nowMillis: Long): NoteeAgo {
    // A clock set back shows the answer as just in, not in the future
    val since = (nowMillis - atMillis).coerceAtLeast(0)
    return when {
        since < MINUTE_MILLIS -> NoteeAgo.JustNow
        since < HOUR_MILLIS -> NoteeAgo.Minutes(since / MINUTE_MILLIS)
        since < DAY_MILLIS -> NoteeAgo.Hours(since / HOUR_MILLIS)
        else -> NoteeAgo.Date(Instant.fromEpochMilliseconds(atMillis), Instant.fromEpochMilliseconds(nowMillis))
    }
}

@Composable
internal fun noteeAgoText(ago: NoteeAgo): String = when (ago) {
    NoteeAgo.JustNow -> stringResource(Res.string.time_just_now)
    is NoteeAgo.Minutes -> stringResource(Res.string.time_minutes_ago, ago.count)
    is NoteeAgo.Hours -> stringResource(Res.string.time_hours_ago, ago.count)
    is NoteeAgo.Date -> explorerDateLabel(ago.at, ago.now)
}

// The text of atMillis, read again each half minute so that it ages while it shows. Only the text
// that reads it is composed again
@Composable
internal fun rememberNoteeAgo(atMillis: Long, now: () -> Long = { Clock.System.now().toEpochMilliseconds() }): NoteeAgo {
    val ago by produceState(noteeAgoOf(atMillis, now()), atMillis) {
        while (true) {
            value = noteeAgoOf(atMillis, now())
            delay(MINUTE_MILLIS / 2)
        }
    }
    return ago
}
