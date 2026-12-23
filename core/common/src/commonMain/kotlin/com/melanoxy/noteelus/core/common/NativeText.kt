package com.melanoxy.noteelus.core.common

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

sealed class NativeText {
    abstract suspend fun toTextString(): String

    data class StringText(val text: String) : NativeText() {
        override suspend fun toTextString(): String = text
    }

    data class ResourceText(val resourceId: StringResource) : NativeText() {
        override suspend fun toTextString(): String = getString(resourceId)
    }


}

@Composable
fun NativeText.asComposableString(): String = when (this) {
    is NativeText.StringText -> text
    is NativeText.ResourceText -> stringResource(resourceId)
}