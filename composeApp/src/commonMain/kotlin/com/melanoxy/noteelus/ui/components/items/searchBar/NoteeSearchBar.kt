package com.melanoxy.noteelus.ui.components.items.searchBar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.theme.DefaultBarSize
import com.melanoxy.noteelus.ui.theme.DefaultTextSize
import com.melanoxy.noteelus.ui.theme.EditorStyle
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.ui.theme.SteelBlueColor
import org.jetbrains.compose.resources.stringResource

@Composable
fun NoteeSearchBar(
    modifier: Modifier = Modifier,
    noteeSearchBarUiState: NoteeSearchBarUiState,
) {

    val searchQuery by noteeSearchBarUiState.searchFieldValueStateFlow.collectAsState()
    val trailingHint = noteeSearchBarUiState.trailingHintStateFlow?.collectAsState()
    val interactionSource = remember { MutableInteractionSource() }
    val focusRequester = remember { FocusRequester() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    LaunchedEffect(Unit) {
            focusRequester.requestFocus() // initial request focus on show
    }


    Row(
        modifier = modifier
            .height(DefaultBarSize)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceTint,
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
                modifier = Modifier.fillMaxHeight().wrapContentHeight()
                    .padding(SmallPadding)
            )
        }

        Box(
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            contentAlignment = Alignment.CenterStart
        ) {

            BasicTextField(
                value = searchQuery,
                onValueChange = noteeSearchBarUiState.onSearchBarTextFieldValueChange,
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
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
                                style = EditorStyle()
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