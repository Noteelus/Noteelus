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

fun String.removeLineBreaks(): String {
    return this.replace("\n", " ")
        .replace("\r", " ")
        //.replace(System.lineSeparator(), " ")
        .trim()
}