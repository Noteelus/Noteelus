package com.melanoxy.noteelus.ui.screens.space

import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import com.melanoxy.noteelus.ui.components.items.pictureItem.PictureStateItem
import kotlinx.coroutines.flow.StateFlow

data class SpaceUiState(
    val title: String = "First Screen",
    val firstFileStateFlow: StateFlow<PictureStateItem?>,
)