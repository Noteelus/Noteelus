package com.melanoxy.noteelus.ui.components.items.lock

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember

// Where the screens were scrolled when the lock took them away, or the rendered pane alone took the
// split's place. Either takes them out of the composition, and with them the scroll states; App
// keeps this above the lock, so the same note comes back where it was. Nothing is kept otherwise: a
// screen left any other way starts from its top
class KeptScroll {
    // Set by App while the app is locked, before the screens leave the composition
    var isLocking = false
    // Set by the main screen while the pane is shown alone (the desktop's mode Rendu)
    var isShowingThePaneAlone = false

    private val kept = mutableMapOf<String, Pair<Int, Int>>()

    fun keep(key: String, first: Int, second: Int = 0) {
        if (isLocking || isShowingThePaneAlone) kept[key] = first to second
    }

    fun take(key: String): Pair<Int, Int>? = kept.remove(key)

    // What the split left stays for its return from the pane alone
    fun clear() {
        if (!isShowingThePaneAlone) kept.clear()
    }
}

// The default keeps nothing: a screen outside App (a test of one screen) is never locked
val LocalKeptScroll = compositionLocalOf { KeptScroll() }

@Composable
fun rememberKeptScrollState(key: String): ScrollState {
    val kept = LocalKeptScroll.current
    val state = rememberScrollState(remember { kept.take(key)?.first ?: 0 })
    DisposableEffect(state) { onDispose { kept.keep(key, state.value) } }
    return state
}

@Composable
fun rememberKeptLazyListState(key: String): LazyListState {
    val kept = LocalKeptScroll.current
    val at = remember { kept.take(key) }
    val state = rememberLazyListState(at?.first ?: 0, at?.second ?: 0)
    DisposableEffect(state) { onDispose { kept.keep(key, state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) } }
    return state
}
