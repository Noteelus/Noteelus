package com.melanoxy.noteelus.data.services

import platform.Foundation.NSDate
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSTimeZone
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.localTimeZone
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

// No heap to ask: an eighth of the device's memory, well under what iOS lets an app keep
internal actual fun memoryForAnImport(): Long = (NSProcessInfo.processInfo.physicalMemory / 8u).toLong()

internal actual fun localOffsetAt(instant: Instant): Duration {
    val date = NSDate.dateWithTimeIntervalSince1970(instant.epochSeconds.toDouble())
    return NSTimeZone.localTimeZone.secondsFromGMTForDate(date).seconds
}

internal actual fun localTimeZoneId(): String = NSTimeZone.localTimeZone.name
