package com.melanoxy.noteelus.ui.screens.space

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBoxStateItem
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Hash
import com.melanoxy.noteelus.ui.navigation.Navigator
import com.melanoxy.noteelus.ui.navigation.NoteeScreen
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.dialog_box_title_folder_name
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class SpaceViewModel : ViewModel(), KoinComponent {

    private val navigator: Navigator by inject()
    private val noteeManager: NoteeManager by inject()

    val uiState = SpaceUiState()

    fun onNextScreen(screenIndex: Int) {

        noteeManager.triggerNoteeDialogBox(
            NoteeDialogBoxStateItem(
                topCenterImageVector = ActionbarIconPack.Hash,
                dialogTitleResourceId = Res.string.dialog_box_title_folder_name,
                dialogTextResourceId = null,
                dismissTextResourceId = null,

            )
        )

        /*viewModelScope.launch {

            when(screenIndex) {
                0 -> navigator.navigateTo(NoteeScreen.Editor.route)
                1 -> navigator.navigateTo(NoteeScreen.Main.route)
            }

        }*/

    }

 }