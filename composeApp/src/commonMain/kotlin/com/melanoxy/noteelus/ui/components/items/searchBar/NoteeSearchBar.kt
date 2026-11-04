package com.melanoxy.noteelus.ui.components.items.searchBar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.ui.components.items.RoundedCornerCheckbox
import com.melanoxy.noteelus.ui.theme.MaxPadding
import com.melanoxy.noteelus.ui.theme.DefaultBarSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.DefaultTextSize
import com.melanoxy.noteelus.ui.theme.EditorStyle
import com.melanoxy.noteelus.ui.theme.IconSize
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SteelBlueColor
import com.melanoxy.noteelus.utils.platformIsDesktop
import org.jetbrains.compose.resources.stringResource

@Composable
fun NoteeSearchBar(
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.secondary,
    noteeSearchBarUiState: NoteeSearchBarUiState,
    takesTheFocus: Boolean = false,
) {

    val searchQuery by noteeSearchBarUiState.searchFieldValueStateFlow.collectAsState()
    val searchOptionList = noteeSearchBarUiState.leadingIconSearchOptionListStateFlow?.collectAsState()
    val trailingHint = noteeSearchBarUiState.trailingHintStateFlow?.collectAsState()
    val interactionSource = remember { MutableInteractionSource() }
    val focusRequester = remember { FocusRequester() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    var isSearchOptionExpanded by remember { mutableStateOf(false) }


    // Only a bar the user opens takes the focus, which opens the keyboard of a phone. One that is
    // just there, in the closed drawer or in a pane that comes back, leaves it alone. A bar opened
    // again before it is gone is still this one, so it takes the focus each time it is asked to
    LaunchedEffect(takesTheFocus) {
        if (takesTheFocus) focusRequester.requestFocus()
    }

    if (platformIsDesktop() && searchQuery.isNotEmpty()) {
        NavigationBackHandler(
            rememberNavigationEventState(NavigationEventInfo.None),
            onBackCompleted = { noteeSearchBarUiState.onSearchBarTextFieldValueChange("") }
        )
    }


    Row(
        modifier = modifier
            .height(DefaultBarSize)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) accentColor else MaterialTheme.colorScheme.surfaceTint,
                shape = RoundedCornerShape(8.dp)
            )
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {

        noteeSearchBarUiState.leadingIcon?.let {

            Icon(
                imageVector = it,
                contentDescription = "Search",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.clickable{
                    isSearchOptionExpanded  = true
                    }
            )

            searchOptionList?.let {

                DropdownMenu(
                    expanded = isSearchOptionExpanded ,
                    onDismissRequest = { isSearchOptionExpanded  = false },
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    searchOptionList.value.forEach { searchOption ->
                        DropdownMenuItem(
                            onClick = {
                                searchOption.onCheckedChange()
                            },
                            modifier = Modifier.height(IconSize),
                            text = {

                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {

                                    Text(
                                        modifier = Modifier.padding(end = MaxPadding),
                                        text = stringResource(searchOption.searchOptionNameResourceId),
                                        style = NoteeStyle(),
                                    )

                                    RoundedCornerCheckbox(
                                        isChecked = searchOption.isChecked,
                                        onValueChange = { searchOption.onCheckedChange() },
                                        modifier = Modifier.padding(end = DefaultPadding),
                                        size = IconSize.value * 0.5f
                                    )

                                }
                            }
                        )
                    }
                }

            }

        }

        Box(
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            contentAlignment = Alignment.CenterStart
        ) {

            BasicTextField(
                value = searchQuery,
                onValueChange = noteeSearchBarUiState.onSearchBarTextFieldValueChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onPreviewKeyEvent { keyEvent ->
                        if (platformIsDesktop() && keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.Escape && searchQuery.isNotEmpty()) {
                            noteeSearchBarUiState.onSearchBarTextFieldValueChange("")
                            true
                        } else {
                            false
                        }
                    },
                singleLine = true,
                textStyle = EditorStyle(),
                interactionSource = interactionSource,
                decorationBox = { innerTextField ->

                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.CenterStart
                    ) {

                        if (searchQuery.isEmpty() && noteeSearchBarUiState.hintResourceId != null) {

                            Text(
                                modifier = Modifier,
                                text = stringResource(noteeSearchBarUiState.hintResourceId),
                                color = MaterialTheme.colorScheme.surfaceTint,
                                style = EditorStyle(),
                                maxLines = 1,
                            )

                        }

                        innerTextField()

                    }
                })
        }

        if (searchQuery.isNotEmpty()) {

            trailingHint?.let {
                Text(
                    text = it.value,
                    color = SteelBlueColor,
                    style = EditorStyle(),
                    fontSize = DefaultTextSize * 0.8f
                )
            }

            IconButton(
                onClick = {
                    noteeSearchBarUiState.onSearchBarTextFieldValueChange("") //reset the field
                          },
                modifier = Modifier.size(24.dp)
            ) {

                Icon(
                    imageVector = Icons.Default.Clear,
                    contentDescription = "Clear search",
                    tint = MaterialTheme.colorScheme.surfaceTint,
                    modifier = Modifier.size(16.dp)
                )

            }
        }
    }
}