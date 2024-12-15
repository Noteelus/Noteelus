package com.melanoxy.noteelus.utils

import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString

sealed class NativeText {
    abstract suspend fun toTextString(): String

    data class StringText(val text: String) : NativeText() {
        override suspend fun toTextString(): String = text
    }

    data class ResourceText(val resourceId: StringResource) : NativeText() {
        override suspend fun toTextString(): String = getString(resourceId)
    }


}