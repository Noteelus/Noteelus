package com.melanoxy.noteelus.ui.screens.space

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.melanoxy.noteelus.data.repository.documentFileRepository.DocumentFileRepository
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import com.melanoxy.noteelus.ui.components.items.pictureItem.PictureStateItem
import com.melanoxy.noteelus.ui.navigation.Navigator
import com.melanoxy.noteelus.ui.navigation.NoteeScreen
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class SpaceViewModel : ViewModel(), KoinComponent {

    private val navigator: Navigator by inject()
    private val noteeManager: NoteeManager by inject()
    private val documentFileRepository : DocumentFileRepository by inject()
    private val fileStorageManager: FileStorageManager by inject()

    val uiState = SpaceUiState(
        firstFileStateFlow = documentFileRepository.getAllDocumentFilesFlow()
            .map { documentFile ->

                val firstFile = documentFile.firstOrNull()

                if (firstFile != null) {
                    PictureStateItem(
                        name = firstFile.fileName,
                        path = firstFile.filePath
                    )
                } else null

            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)
    )

    fun onNextScreen(screenIndex: Int) {

        viewModelScope.launch {

            when(screenIndex) {
                0 -> navigator.navigateTo(NoteeScreen.Editor.route)
                1 -> navigator.navigateTo(NoteeScreen.Main.route)
            }

        }

    }

 }