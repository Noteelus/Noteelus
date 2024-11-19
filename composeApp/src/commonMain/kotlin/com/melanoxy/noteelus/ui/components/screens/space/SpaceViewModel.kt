package com.melanoxy.noteelus.ui.components.screens.space

import androidx.lifecycle.ViewModel
import com.melanoxy.noteelus.ui.components.navigation.Navigator
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class SpaceViewModel : ViewModel(), KoinComponent {
    private val navigator: Navigator by inject()
    val uiState = SpaceUiState()

    fun onNextScreen() {
        /*viewModelScope.launch {
            navigator.navigateTo(NoteeScreen.Editor.route)
        }*/
    }

 }