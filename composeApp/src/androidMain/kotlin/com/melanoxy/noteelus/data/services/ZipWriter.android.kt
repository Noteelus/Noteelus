package com.melanoxy.noteelus.data.services

import java.util.TimeZone
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

// The app's heap, not the phone's memory: past it Android kills the app
internal actual fun memoryForAnImport(): Long = Runtime.getRuntime().let { it.maxMemory() - (it.totalMemory() - it.freeMemory()) }

internal actual fun localOffsetAt(instant: Instant): Duration {
    return TimeZone.getDefault().getOffset(instant.toEpochMilliseconds()).milliseconds
}

internal actual fun localTimeZoneId(): String = TimeZone.getDefault().id
