package com.melanoxy.noteelus.core.designsystem.scroller

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * Defines how to scroll the scrollable component and how to display a scrollbar for it.
 *
 * The values of this interface are typically in pixels, but do not have to be.
 * It's possible to create an adapter with any scroll range of `Double` values.
 */
actual typealias ScrollbarAdapter = androidx.compose.foundation.v2.ScrollbarAdapter

/**
 * Create and [remember] [ScrollbarAdapter] for
 * scrollable container with the given instance [ScrollState].
 */
@Composable
actual fun rememberScrollbarAdapter(
    scrollState: ScrollState
): ScrollbarAdapter = androidx.compose.foundation.rememberScrollbarAdapter(scrollState)

/**
 * Create and [remember] [ScrollbarAdapter] for
 * lazy scrollable container with the given instance [LazyListState].
 */
@Composable
actual fun rememberScrollbarAdapter(
    scrollState: LazyListState,
): ScrollbarAdapter = androidx.compose.foundation.rememberScrollbarAdapter(scrollState)

/**
 * ScrollbarAdapter for Modifier.verticalScroll and Modifier.horizontalScroll
 *
 * [scrollState] is instance of [ScrollState] which is used by scrollable component
 */
actual fun ScrollbarAdapter(
    scrollState: ScrollState
): ScrollbarAdapter = androidx.compose.foundation.ScrollbarAdapter(scrollState)

/**
 * ScrollbarAdapter for lazy lists.
 *
 * [scrollState] is instance of [LazyListState] which is used by scrollable component
 */
actual fun ScrollbarAdapter(
    scrollState: LazyListState
): ScrollbarAdapter = androidx.compose.foundation.ScrollbarAdapter(scrollState)