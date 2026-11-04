package com.melanoxy.noteelus.data.services

import platform.Foundation.NSDate
import platform.Foundation.NSTimeZone
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.localTimeZone
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

internal actual fun localOffsetAt(instant: Instant): Duration {
    val date = NSDate.dateWithTimeIntervalSince1970(instant.epochSeconds.toDouble())
    return NSTimeZone.localTimeZone.secondsFromGMTForDate(date).seconds
}
