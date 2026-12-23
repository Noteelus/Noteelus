package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeKeys

import com.melanoxy.noteelus.core.platform.NoteeKeyInfo

// The keys of this device, as the dialog of the keys shows them: each name and the one host it is
// sent to, never a secret. name and host fill the form in when a note asked for a key it lacks
data class NoteeKeysUiState(
    val canKeepKeys: Boolean,
    val keys: List<NoteeKeyInfo>,
    val name: String = "",
    val host: String = "",
    // Whether the last key typed could not be kept, as when a keyring stays locked
    val saveFailed: Boolean = false,
    // Keeps the secret typed under that name, for that host only. It goes to the store of the device
    // and to no state of the screen
    val onSave: (name: String, host: String, secret: String) -> Unit,
    val onDelete: (name: String) -> Unit,
    val onDismiss: () -> Unit,
)
