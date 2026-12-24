package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeApi

import org.jetbrains.compose.resources.StringResource

// An api of the note as the pane draws it: its name, the host it asks, and how its last answer on
// this device went. A tap on ↻ asks again. Never its keys: they are only in what is sent
data class NoteeApiUiState(
    val name: String,
    val host: String,
    // What its last answer gives: nothing yet, a value, or why it gives none
    val status: NoteeApiStatus,
    val onRefresh: () -> Unit,
    // When its last good answer arrived, in epoch milliseconds, null before any
    val receivedAt: Long? = null,
    // Opens the keys of this device, null on a device that keeps none
    val onKeys: (() -> Unit)? = null,
)

sealed interface NoteeApiStatus {
    data object Waiting : NoteeApiStatus
    data object Answered : NoteeApiStatus
    data class Failed(val text: StringResource, val args: List<String> = emptyList()) : NoteeApiStatus
}
