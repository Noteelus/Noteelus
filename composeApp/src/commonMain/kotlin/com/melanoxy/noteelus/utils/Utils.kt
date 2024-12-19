package com.melanoxy.noteelus.utils

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.PlatformCategory
import com.melanoxy.noteelus.getPlatform
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

fun platformIsDesktop(): Boolean {
    return getPlatform().platformCategory == PlatformCategory.DESKTOP
}

fun TextRange.toIntRange(): IntRange {
    return IntRange(this.min, this.max -1)
}

@OptIn(ExperimentalUuidApi::class)
internal val randomUUID: String
    get() = Uuid.random().toString()

fun String.trimOneNewline(): String {
    var result = this
    // Remove one newline at start if present
    if (result.startsWith("\n")) {
        result = result.substring(1)
    } else if (result.startsWith("\r")) {
        result = result.substring(1)
    }

    // Remove one newline at end if present
    if (result.endsWith("\n")) {
        result = result.substring(0, result.length - 1)
    } else if (result.endsWith("\r")) {
        result = result.substring(0, result.length - 1)
    }

    return result
}