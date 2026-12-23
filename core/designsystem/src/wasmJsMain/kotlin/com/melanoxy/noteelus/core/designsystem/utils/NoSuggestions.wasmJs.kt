package com.melanoxy.noteelus.core.designsystem.utils

import androidx.compose.runtime.Composable

@Composable
actual fun NoSuggestions(content: @Composable () -> Unit) {
    content()
}
