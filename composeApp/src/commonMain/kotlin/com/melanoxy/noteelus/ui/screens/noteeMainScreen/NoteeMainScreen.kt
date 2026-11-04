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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.TwoPaneLayout
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBar
import com.melanoxy.noteelus.ui.components.SharedComponentViewModel
import com.melanoxy.noteelus.ui.components.fileKit.InitFileKit
import com.melanoxy.noteelus.ui.components.fileTree.Bonsai
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerBonsaiStyle
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerElement
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerEvent
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerTree
import com.melanoxy.noteelus.ui.components.fileTree.node.BranchNode
import com.melanoxy.noteelus.ui.components.fileTree.node.Node
import com.melanoxy.noteelus.ui.components.fileTree.tree.Tree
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
import com.melanoxy.noteelus.ui.screens.composition.CompositionScreen
import com.melanoxy.noteelus.ui.screens.composition.CompositionViewModel
import com.melanoxy.noteelus.ui.screens.editor.EditorScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorViewModel
import com.melanoxy.noteelus.ui.theme.CoralOrangeColor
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
import noteelus.composeapp.generated.resources.explorer_sort_by_date
import noteelus.composeapp.generated.resources.explorer_sort_by_name
import noteelus.composeapp.generated.resources.searchbar_search_hint
import org.jetbrains.compose.resources.stringResource

@Composable
fun NoteeMainScreen(
    editorViewModel: EditorViewModel,
    compositionViewModel: CompositionViewModel,
    sharedComponentViewModel: SharedComponentViewModel,
) {


    val actionBarUiState = sharedComponentViewModel.actionBarUiState
    val compositionUiState = compositionViewModel.compositionUiState
    val isFullScreen by compositionUiState.isFullScreenStateFlow.collectAsStateWithLifecycle()

    // Full screen is the rendered pane alone, until its button or Esc on the desktop. The notes stay
    // under it as they are, out of sight: the editor comes back scrolled where the user left it. A
    // note out of sight takes no key, so the focus leaves it
    val focusManager = LocalFocusManager.current
    LaunchedEffect(isFullScreen) {
        if (isFullScreen) focusManager.clearFocus()
    }

    // The save dialog of Télécharger needs it on Android, whichever pane is shown
    InitFileKit()

    Box(modifier = Modifier.fillMaxSize()) {

        TwoPaneLayout(modifier = Modifier.fillMaxSize().hiddenWhile(isFullScreen),
            twoPaneLayoutUiState = sharedComponentViewModel.twoPaneLayoutUiState,
            actionBarUiState = actionBarUiState.copy(explorerContent = {
                ExplorerContent(actionBarUiState)
            }),
            firstContent = {

                EditorScreen(
                    editorUiState = editorViewModel.editorUiState,
                    onEditorTextFieldValueChange = editorViewModel::onEditorTextFieldValueChange,
                    onKeyShortcutPressed = editorViewModel::onKeyShortcutPressed
                )

            },
            secondContent = {

                CompositionScreen(
                    compositionUiState = compositionUiState
                )

            },

            actionBar = { actionBarUiState ->

                ActionBar(
                    modifier = Modifier, actionBarUiState = actionBarUiState
                )

            })

        if (isFullScreen) {

            NavigationBackHandler(
                rememberNavigationEventState(NavigationEventInfo.None),
                onBackCompleted = compositionUiState.onLeaveFullScreen
            )

            CompositionScreen(compositionUiState = compositionUiState)
        }

    }

}

// Measured as when it is shown, so that nothing in it changes, but neither placed, so neither drawn
// nor clicked, nor read out
private fun Modifier.hiddenWhile(isHidden: Boolean): Modifier =
    then(if (isHidden) Modifier.clearAndSetSemantics {} else Modifier)
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            layout(placeable.width, placeable.height) { if (!isHidden) placeable.place(0, 0) }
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
            leftLabel = stringResource(Res.string.explorer_sort_by_name),
            rightLabel = stringResource(Res.string.explorer_sort_by_date),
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

    // The highlight lives in the tree and the ViewModel follows it, so Trash acts on what is seen.
    // A row that goes away, collapsed or deleted, takes the selection with it
    LaunchedEffect(tree) {
        snapshotFlow { tree.selectedNodes.singleOrNull()?.content }.collect {
            actionBarUiState.onActionClick(ActionBarAction.ExplorerHighlightChanged(it))
        }
    }

    val selectNode: (Node<ExplorerElement>) -> Unit = {
        actionBarUiState.onActionClick(ActionBarAction.SelectExplorerItem(it.content))
        tree.clearSelection()
        tree.selectNode(it)
    }

    Bonsai(
        tree = tree,
        style = ExplorerBonsaiStyle(),
        modifier = modifier,
        onClick = { node ->
            selectNode(node)
            if (node is BranchNode) {
                tree.toggleExpansion(node)
            }
        },
        onLongClick = selectNode
    )
}
