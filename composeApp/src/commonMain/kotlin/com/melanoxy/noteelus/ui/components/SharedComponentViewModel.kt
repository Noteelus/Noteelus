package com.melanoxy.noteelus.ui.components

import androidx.compose.material.DrawerState
import androidx.compose.material.DrawerValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.TwoPaneEvent
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.TwoPaneLayoutUiState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
// Components: DRAWER - ACTION BAR - SPLIT LAYOUT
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


    // ---- ACTION BAR ACTIONS ----


    fun onActionClick(actionBarAction: ActionBarAction) {

        when (actionBarAction) {
            is ActionBarAction.OnToggleSwitchViewButtonClicked -> togglePane()

            is ActionBarAction.OnToggleDrawerButtonClicked -> {
                viewModelScope.launch {
                    _twoPaneLayoutEventMutableSharedFlow.emit(TwoPaneEvent.OpenDrawer)
                }
            }
        }

    }

    private fun togglePane() {
        if (indexTwoPaneViewStateFlow.value == 0) indexTwoPaneViewMutableStateFlow.value = 1
        else indexTwoPaneViewMutableStateFlow.value = 0
    }


}