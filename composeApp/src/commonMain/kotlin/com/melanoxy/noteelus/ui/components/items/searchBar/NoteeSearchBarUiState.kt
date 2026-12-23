package com.melanoxy.noteelus.ui.components.items.searchBar

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.melanoxy.noteelus.core.designsystem.theme.CoralOrangeColor
import com.melanoxy.noteelus.core.notee.code.utils.SearchOption
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.resources.StringResource

data class NoteeSearchBarUiState(
    val leadingIcon: ImageVector? = null,
    val leadingIconSearchOptionListStateFlow: StateFlow<List<SearchOption>>? = null,
    val hintResourceId: StringResource? = null,
    val trailingHintStateFlow: StateFlow<String>? = null,
    val searchFieldValueStateFlow: StateFlow<String>,
    val onSearchBarTextFieldValueChange : (String) -> Unit
)