package com.melanoxy.noteelus.data.services

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsTimezoneOffsetMinutes(epochMillis: Double): Int = js("new Date(epochMillis).getTimezoneOffset()")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsLocalTimeZoneId(): String = js("(function() { try { return Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC'; } catch (e) { return 'UTC'; } })()")

// JS getTimezoneOffset() returns (UTC - local) in minutes, so local offset is negated.
internal actual fun localOffsetAt(instant: Instant): Duration =
    (-jsTimezoneOffsetMinutes(instant.toEpochMilliseconds().toDouble())).minutes

internal actual fun localTimeZoneId(): String = jsLocalTimeZoneId()
