package com.melanoxy.noteelus.ui.components

import androidx.compose.material.DrawerState
import androidx.compose.material.DrawerValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarUiState
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionItem
import com.melanoxy.noteelus.ui.components.items.toolbar.ToolbarItem
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.TwoPaneEvent
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.TwoPaneLayoutUiState
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ArrowMoveDown
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ArrowMoveUp
import com.melanoxy.noteelus.ui.icons.actionbariconpack.BookmarkFilled
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ClipboardPaste
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Cut
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDownload
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileShredder
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileSymlink
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileTypeJpg
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileTypePdf
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Files
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Focus2
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FolderPlus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Save
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Selector
import com.melanoxy.noteelus.ui.icons.actionbariconpack.SelectorInverted
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Share
import com.melanoxy.noteelus.ui.icons.actionbariconpack.SquareArrowDown
import com.melanoxy.noteelus.ui.icons.actionbariconpack.SquareArrowUp
import com.melanoxy.noteelus.ui.icons.actionbariconpack.SquareChevronDown
import com.melanoxy.noteelus.ui.icons.actionbariconpack.SquareChevronUp
import com.melanoxy.noteelus.ui.icons.actionbariconpack.SquareRoundedArrowDown
import com.melanoxy.noteelus.ui.icons.actionbariconpack.SquareRoundedArrowUp
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.ui.theme.SteelBlueColor
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.action_item_bookmark_note
import noteelus.composeapp.generated.resources.action_item_delete_note
import noteelus.composeapp.generated.resources.action_item_download_note
import noteelus.composeapp.generated.resources.action_item_export_note_as_image
import noteelus.composeapp.generated.resources.action_item_export_note_as_pdf
import noteelus.composeapp.generated.resources.action_item_import_note
import noteelus.composeapp.generated.resources.action_item_save_note
import noteelus.composeapp.generated.resources.action_item_share_note
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
// Components: TWO PANE - DRAWER - ACTION BAR - SPLIT LAYOUT
class SharedComponentViewModel : ViewModel(), KoinComponent {

    private val noteeManager: NoteeManager by inject()

    // ---- TWO PANE ----

    //handle event for this screen
    private val _twoPaneLayoutEventMutableSharedFlow = MutableSharedFlow<TwoPaneEvent>()
    private val twoPaneLayoutEventSharedFlow = _twoPaneLayoutEventMutableSharedFlow.asSharedFlow()

    private val indexTwoPaneViewMutableStateFlow = MutableStateFlow(0)
    private val indexTwoPaneViewStateFlow = indexTwoPaneViewMutableStateFlow.asStateFlow()

    private val drawerStateMutableStateFlow = MutableStateFlow(DrawerState(DrawerValue.Closed))
    private val drawerStateStateFlow = drawerStateMutableStateFlow.asStateFlow()


    val twoPaneLayoutUiState= TwoPaneLayoutUiState(
        splitPosition = 0.8f,
        isOnMinimalistVersionStateFlow = noteeManager.isOnMinimalistVersionStateFlow,
        onSwipeDetected = ::togglePane,
        paneIndexStateFlow = indexTwoPaneViewStateFlow,
        drawerValueStateFlow = drawerStateStateFlow,
        twoPaneLayoutEventSharedFlow = twoPaneLayoutEventSharedFlow
    )


    // ---- ACTION BAR ----

    val actionBarUiState = ActionBarUiState(
        actionItems = listOf(
            ActionItem(
                imageVector = ActionbarIconPack.Save,
                labelResourceId = Res.string.action_item_save_note,
                onClick = { onActionClick(ActionBarAction.SaveCurrentNote) }
            ),
            ActionItem(
                imageVector = ActionbarIconPack.Dots,
                //labelResourceId = Res.string.action_item_dots_divider,
            ),
            ActionItem(
                imageVector = ActionbarIconPack.BookmarkFilled,
                labelResourceId = Res.string.action_item_bookmark_note,
                iconTint = SteelBlueColor,
                onClick = { onActionClick(ActionBarAction.BookmarkCurrentNote) }
            ),
            ActionItem(
                imageVector = ActionbarIconPack.FileShredder,
                labelResourceId = Res.string.action_item_delete_note,
                onClick = { onActionClick(ActionBarAction.DeleteCurrentNote) }
            ),
            ActionItem(
                imageVector = ActionbarIconPack.FileDownload,
                labelResourceId = Res.string.action_item_download_note,
                onClick = { onActionClick(ActionBarAction.DownloadCurrentNote) }
            ),
            ActionItem(
                imageVector = ActionbarIconPack.FileSymlink,
                labelResourceId = Res.string.action_item_import_note,
                onClick = { onActionClick(ActionBarAction.ImportNote) }
            ),
            ActionItem(
                imageVector = ActionbarIconPack.Dots,
                //labelResourceId = Res.string.action_item_dots_divider,
            ),
            ActionItem(
                imageVector = ActionbarIconPack.FileTypeJpg,
                labelResourceId = Res.string.action_item_export_note_as_image,
                onClick = { onActionClick(ActionBarAction.ExportCurrentNoteAsImage) }
            ),
            ActionItem(
                imageVector = ActionbarIconPack.FileTypePdf,
                labelResourceId = Res.string.action_item_export_note_as_pdf,
                onClick = { onActionClick(ActionBarAction.ExportCurrentNoteAsPdf) }
            ),
            ActionItem(
                imageVector = ActionbarIconPack.Share,
                labelResourceId = Res.string.action_item_share_note,
                onClick = { onActionClick(ActionBarAction.ShareCurrentNote) }
            ),
        ),
        explorerToolItem = listOf(
            ToolbarItem(
                icon = ActionbarIconPack.FolderPlus,
                action = { onActionClick(ActionBarAction.CreateNewFolder) }
            ),
            ToolbarItem(
                icon = ActionbarIconPack.Files,
                action = { onActionClick(ActionBarAction.CopyExplorerSelectedItem) }
            ),
            ToolbarItem(
                icon = ActionbarIconPack.Cut,
                action = { onActionClick(ActionBarAction.CutExplorerSelectedItem) }
            ),
            ToolbarItem(
                icon = ActionbarIconPack.ClipboardPaste,
                action = { onActionClick(ActionBarAction.PasteExplorerSelectedItem) }
            ),
            ToolbarItem(
                isSpacer = true,
            ),
            ToolbarItem(
                icon = ActionbarIconPack.Pencil,
                action = { onActionClick(ActionBarAction.EditExplorerSelectedItem) }
            ),
            ToolbarItem(
                icon = ActionbarIconPack.Trash,
                action = { onActionClick(ActionBarAction.DeleteExplorerSelectedItem) }
            ),
            ToolbarItem(
                icon = ActionbarIconPack.ArrowMoveUp,
                action = { onActionClick(ActionBarAction.CopyExplorerSelectedItem) }
            ),
            ToolbarItem(
                icon = ActionbarIconPack.ArrowMoveDown,
                action = { onActionClick(ActionBarAction.CutExplorerSelectedItem) }
            ),
            ToolbarItem(
                isSpacer = true,
            ),
            ToolbarItem(
                icon = ActionbarIconPack.Focus2,
                action = { onActionClick(ActionBarAction.SelectOpenedNote) }
            ),
            ToolbarItem(
                icon = ActionbarIconPack.Selector,
                action = { onActionClick(ActionBarAction.ExpandAllExplorerItems) }
            ),
            ToolbarItem(
                icon = ActionbarIconPack.SelectorInverted,
                action = { onActionClick(ActionBarAction.CollapseAllExplorerItems) }
            )
        ),
        onActionClick = ::onActionClick
    )

    fun onActionClick(actionBarAction: ActionBarAction) {

        when (actionBarAction) {
            is ActionBarAction.OnToggleSwitchViewButtonClicked -> togglePane()

            is ActionBarAction.OnToggleDrawerButtonClicked -> {
                viewModelScope.launch {
                    _twoPaneLayoutEventMutableSharedFlow.emit(TwoPaneEvent.OpenDrawer)
                }
            }



            else -> noteeManager.triggerCogTelSnackBar(actionBarAction.toString())

        }

    }

    private fun togglePane() {
        if (indexTwoPaneViewStateFlow.value == 0) indexTwoPaneViewMutableStateFlow.value = 1
        else indexTwoPaneViewMutableStateFlow.value = 0
    }


}