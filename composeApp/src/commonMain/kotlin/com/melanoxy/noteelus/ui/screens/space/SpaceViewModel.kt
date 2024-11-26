package com.melanoxy.noteelus.ui.screens.space

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.ui.components.navigation.Navigator
import com.melanoxy.noteelus.ui.components.navigation.NoteeScreen
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class SpaceViewModel : ViewModel(), KoinComponent {

    private val navigator: Navigator by inject()
    private val noteeManager: NoteeManager by inject()

    val uiState = SpaceUiState()

    fun onNextScreen(screenIndex: Int) {

        viewModelScope.launch {

            when(screenIndex) {
                0 -> navigator.navigateTo(NoteeScreen.Editor.route)
                1 -> navigator.navigateTo(NoteeScreen.Main.route)
            }

        }

    }

 }