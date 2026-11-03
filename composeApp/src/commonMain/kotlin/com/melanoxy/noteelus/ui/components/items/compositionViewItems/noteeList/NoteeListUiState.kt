package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeList

import androidx.compose.ui.text.AnnotatedString

data class NoteeListUiState(
    val items: List<NoteeListItemUiState>,
)

data class NoteeListItemUiState(
    val level: Int, // 0, or 1 when it is indented under the item above it
    val number: String?, // "1." as typed for a numbered item, null for a bullet
    val isChecked: Boolean?, // null when the item has no box
    val text: AnnotatedString,
    val onCheckedChange: (Boolean) -> Unit = {},
)
