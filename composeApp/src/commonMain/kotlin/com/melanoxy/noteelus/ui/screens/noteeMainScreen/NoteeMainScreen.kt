package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.TwoPaneLayout
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBar
import com.melanoxy.noteelus.ui.components.SharedComponentViewModel
import com.melanoxy.noteelus.ui.components.explorer.Bonsai
import com.melanoxy.noteelus.ui.components.explorer.ExplorerBonsaiStyle
import com.melanoxy.noteelus.ui.components.explorer.ExplorerElement
import com.melanoxy.noteelus.ui.components.explorer.ExplorerEvent
import com.melanoxy.noteelus.ui.components.explorer.ExplorerTree
import com.melanoxy.noteelus.ui.components.explorer.tree.Tree
import com.melanoxy.noteelus.ui.components.items.LeftRightSelector
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarUiState
import com.melanoxy.noteelus.ui.components.items.searchBar.NoteeSearchBar
import com.melanoxy.noteelus.ui.components.items.searchBar.NoteeSearchBarUiState
import com.melanoxy.noteelus.ui.components.items.toolbar.ResponsiveToolbar
import com.melanoxy.noteelus.ui.components.items.toolbar.ResponsiveToolbarStyle
import com.melanoxy.noteelus.ui.components.scroller.DefaultToolbarScrollbarStyle
import com.melanoxy.noteelus.ui.components.scroller.ThumbStyle
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FolderSearch
import com.melanoxy.noteelus.ui.screens.editor.EditorScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorViewModel
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.CoralOrangeColor
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.CornerShapeMinSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.IconSize
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.SmallIconSize
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.ui.theme.SnowWhiteColor
import com.melanoxy.noteelus.ui.theme.SteelBlueColor
import com.melanoxy.noteelus.ui.theme.StormGrayColor
import com.melanoxy.noteelus.utils.platformIsDesktop
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.searchbar_search_hint

@Composable
fun NoteeMainScreen(
    editorViewModel: EditorViewModel, sharedComponentViewModel: SharedComponentViewModel
) {


    val actionBarUiState = sharedComponentViewModel.actionBarUiState

    TwoPaneLayout(modifier = Modifier.fillMaxSize(),
        twoPaneLayoutUiState = sharedComponentViewModel.twoPaneLayoutUiState,
        actionBarUiState = actionBarUiState.copy(explorerContent = {
            ExplorerContent(actionBarUiState)
        }),
        firstContent = {

            EditorScreen(
                editorUiState = editorViewModel.uiState,
                onEditorTextFieldValueChange = editorViewModel::onEditorTextFieldValueChange,
                onKeyShortcutPressed = editorViewModel::onKeyShortcutPressed
            )

        },
        secondContent = {

            Box(
                modifier = Modifier.fillMaxSize().background(Color(0xFFF5F5F5))
            ) {

                Text(
                    text = "Right Panel", modifier = Modifier.align(Alignment.Center)
                )

            }

        },

        actionBar = { actionBarUiState ->

            ActionBar(
                modifier = Modifier, actionBarUiState = actionBarUiState
            )

        })


}

@Composable
fun ExplorerContent(
    actionBarUiState: ActionBarUiState
) {

    val explorerElements by actionBarUiState.explorerElementsStateFlow.collectAsState()
    val explorerTree = ExplorerTree(explorerElements)


    LaunchedEffect(true) {

        actionBarUiState.explorerEventSharedFlow.collectLatest { event ->
            when (event) {
                ExplorerEvent.ExpandAllExplorerItems -> explorerTree.expandUntil(0) // we never expand the hook automatically
                ExplorerEvent.CollapseAllExplorerItems -> explorerTree.collapseAll()
                ExplorerEvent.UnselectNode -> explorerTree.clearSelection()
            }
        }

    }

    Row(
        modifier = Modifier.height(IntrinsicSize.Min)
            .padding(top = MediumPadding, bottom = DefaultPadding),
    ) {

        NoteeSearchBar(
            modifier = Modifier.weight(1f),
            accentColor = SteelBlueColor.copy(alpha = 0.8f),
            noteeSearchBarUiState = NoteeSearchBarUiState(leadingIcon = ActionbarIconPack.FolderSearch,
                leadingIconSearchOptionListStateFlow = null,
                hintResourceId = Res.string.searchbar_search_hint,
                trailingHintStateFlow = null,
                searchFieldValueStateFlow = MutableStateFlow(""),
                onSearchBarTextFieldValueChange = {}),
        )

        LeftRightSelector(modifier = Modifier.padding(SmallPadding),
            leftLabel = "Name",
            rightLabel = "Date",
            backgroundColor = SnowWhiteColor.copy(alpha = 0.4f),
            onLeftClick = {},
            onRightClick = { })

    }

    ResponsiveToolbar(
        modifier = Modifier.fillMaxWidth(),
        responsiveToolbarStyle = ResponsiveToolbarStyle(
            iconSize = if (platformIsDesktop()) SmallIconSize else IconSize,
            iconTint = StormGrayColor,
            spacerTint = MaterialTheme.colorScheme.outline,
            backgroundIconColor = SnowWhiteColor.copy(alpha = 0.4f),
            iconTintAccent = CoralOrangeColor,
            backgroundIconAccentColor = SnowWhiteColor,
            toolbarPadding = SmallPadding,
            backgroundToolbarColor = Color.Transparent,
            scrollbarStyle = DefaultToolbarScrollbarStyle().copy(
                thumbStyle = ThumbStyle(
                    shape = RoundedCornerShape(4.dp),
                    unhoverColor = CoralOrangeColor,
                    hoverColor = CoralOrangeColor,
                )
            )
        ),
        contentAlignment = Alignment.CenterEnd,
        items = actionBarUiState.explorerToolItem,
    )

    if(platformIsDesktop())
    HorizontalDivider(
        modifier = Modifier.fillMaxWidth().padding(DefaultPadding),
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        thickness = 1.dp
    )

    Box(
        modifier = Modifier.padding(bottom = MediumPadding)
    ) {

        BonsaiContent(
            modifier = Modifier.padding(top = DefaultPadding).let {
                    if (platformIsDesktop()) it.border(
                        1.dp, StormGrayColor.copy(alpha = 0.2f), RoundedCornerShape(
                            CornerShapeMinSize
                        )
                    ).background(SnowWhiteColor, RoundedCornerShape(CornerShapeMinSize)) else it
                }, tree = explorerTree, actionBarUiState = actionBarUiState
        )

    }

}

@Composable
fun BonsaiContent(
    modifier: Modifier,
    tree: Tree<ExplorerElement>,
    actionBarUiState: ActionBarUiState,
) {
    Bonsai(tree = tree, style = ExplorerBonsaiStyle(), modifier = modifier, onClick = {
        actionBarUiState.onActionClick(ActionBarAction.SelectExplorerItem(it.content))
        tree.clearSelection()
        tree.toggleSelection(it)
    })
}
