package com.melanoxy.noteelus.ui.components.items.searchBar

import org.jetbrains.compose.resources.StringResource

data class SearchOption(
    val optionType: SearchOptionType,
    val searchOptionNameResourceId: StringResource,
    val isChecked: Boolean,
    val onCheckedChange: () -> Unit
)

enum class SearchOptionType {
    IGNORE_CASE,
    CYCLE_SEARCH,
    CONTAINS,
    START_WITH,
    FULL_WORD,
}
