package com.melanoxy.noteelus.ui.components.items.searchBar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.font.FontWeight
import com.melanoxy.noteelus.core.database.model.isFindOrReplaceShortcut
import com.melanoxy.noteelus.core.notee.code.utils.SearchBarEditorUiState
import com.melanoxy.noteelus.core.designsystem.components.LeftRightSelector
import com.melanoxy.noteelus.core.designsystem.components.RoundedCornerCheckbox
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.CaretLeft
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.CaretRight
import com.melanoxy.noteelus.core.designsystem.theme.DefaultBarSize
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallPadding
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.searchbar_replace_all_hint
import com.melanoxy.noteelus.core.resources.searchbar_replace_hint
import org.jetbrains.compose.resources.stringResource

@Composable
fun SearchBarEditor(
    modifier: Modifier = Modifier,
    searchBarEditorUiState: SearchBarEditorUiState,
    takesTheFocus: Boolean
) {


    Column(
        modifier = modifier.onPreviewKeyEvent { event ->
            if (event.isFindOrReplaceShortcut()) {
                searchBarEditorUiState.onToggleSearchBar()
                true
            } else {
                false
            }
        }
    ) {

        var isReplaceChecked by remember { mutableStateOf(false) }

        Row(
            modifier = Modifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // ---- SEARCH ----
            NoteeSearchBar(
                modifier = Modifier
                    .padding(
                        horizontal = DefaultPadding,
                        vertical = SmallPadding
                    )
                    .weight(1f),
                noteeSearchBarUiState = searchBarEditorUiState.searchBarUiState,
                takesTheFocus = takesTheFocus
            )

            Row(
                modifier = Modifier.height(DefaultBarSize * 0.8f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {


                LeftRightSelector(
                    leftIcon = NoteeIconPack.CaretLeft,
                    leftLabel = "previousItemFound",
                    onLeftClick = { searchBarEditorUiState.onNavigateToNextOrPreviousFoundItemClicked(-1) },
                    rightIcon = NoteeIconPack.CaretRight,
                    rightLabel = "nextItemFound",
                    onRightClick = { searchBarEditorUiState.onNavigateToNextOrPreviousFoundItemClicked(1) }
                )

                RoundedCornerCheckbox(
                    isChecked = isReplaceChecked,
                    onValueChange = { isReplaceChecked = it },
                    modifier = Modifier.padding(start = DefaultPadding),
                    size = DefaultBarSize.value * 0.6f
                )

                Text(
                    text = stringResource(Res.string.searchbar_replace_hint),
                    modifier = Modifier.padding(horizontal = DefaultPadding),
                    style = NoteeStyle().copy(
                        fontWeight = FontWeight.Light
                    )
                )


            }

        }
// ---- REPLACE ----
        AnimatedVisibility(isReplaceChecked) {

            Row(
                modifier = Modifier.height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {

                LeftRightSelector(
                    modifier = Modifier.padding(DefaultPadding),
                    leftLabel = stringResource(Res.string.searchbar_replace_hint),
                    onLeftClick = searchBarEditorUiState.onReplaceClicked,
                    rightLabel = stringResource(Res.string.searchbar_replace_all_hint),
                    onRightClick = searchBarEditorUiState.onReplaceAllClicked
                )

                Text(
                    text = ":",
                    modifier = Modifier.padding(horizontal = DefaultPadding),
                    style = NoteeStyle().copy(
                        fontWeight = FontWeight.Normal
                    )
                )

                NoteeSearchBar(
                    modifier = Modifier.padding(
                        horizontal = DefaultPadding,
                        vertical = SmallPadding
                    ).weight(1f),
                    noteeSearchBarUiState = searchBarEditorUiState.replaceBarUiState,
                    // Shown by a tick on Replace: the user is about to type the replacement
                    takesTheFocus = isOpenedByTheUser()
                )



            }

        }

    }
}

// A bar slides in when the user opens it. A screen that comes back with it open, like the editor
// pane of a phone, shows it at once, until the user closes it. Opened again while it slides out,
// it is the same bar, opened again
@Composable
fun AnimatedVisibilityScope.isOpenedByTheUser(): Boolean {
    val isOpening = transition.targetState == EnterExitState.Visible
    var isShownAtOnce by remember { mutableStateOf(transition.currentState == EnterExitState.Visible) }
    LaunchedEffect(isOpening) { if (!isOpening) isShownAtOnce = false }
    return isOpening && !isShownAtOnce
}
