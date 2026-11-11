package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeList

import androidx.compose.ui.text.AnnotatedString
import com.melanoxy.noteelus.ui.screens.composition.NoteeShownEditing

data class NoteeListUiState(
    val items: List<NoteeListItemUiState>,
)

data class NoteeListItemUiState(
    val level: Int, // 0 to 7: how deep it is indented under the items above it
    val number: String?, // "1." or "1)" as typed for a numbered item, null for a bullet
    val isChecked: Boolean?, // null when the item has no box
    val text: AnnotatedString,
    val onCheckedChange: (Boolean) -> Unit = {},
    // What typing in it writes, null when it is read-only, as in a note of a newer version
    val editing: NoteeShownEditing? = null,
    // Two spaces more or fewer before its mark, from its menu: what Tab and Shift+Tab do on a keyboard
    val onIndent: ((isDeeper: Boolean) -> Unit)? = null,
    // The key of its own menu in the pane
    val menuKey: String = "",
)
