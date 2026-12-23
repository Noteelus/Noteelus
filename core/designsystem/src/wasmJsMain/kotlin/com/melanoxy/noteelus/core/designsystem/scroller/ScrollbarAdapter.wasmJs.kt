package com.melanoxy.noteelus.core.designsystem.scroller

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable

actual typealias ScrollbarAdapter = androidx.compose.foundation.v2.ScrollbarAdapter

@Composable
actual fun rememberScrollbarAdapter(
    scrollState: ScrollState,
): ScrollbarAdapter = androidx.compose.foundation.rememberScrollbarAdapter(scrollState)

@Composable
actual fun rememberScrollbarAdapter(
    scrollState: LazyListState,
): ScrollbarAdapter = androidx.compose.foundation.rememberScrollbarAdapter(scrollState)

actual fun ScrollbarAdapter(
    scrollState: ScrollState,
): ScrollbarAdapter = androidx.compose.foundation.ScrollbarAdapter(scrollState)

actual fun ScrollbarAdapter(
    scrollState: LazyListState,
): ScrollbarAdapter = androidx.compose.foundation.ScrollbarAdapter(scrollState)
