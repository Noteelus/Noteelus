package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.ui.components.items.composeViewItems.noteeTitle.NoteeTitleUiState

sealed class CompositionItem {

    abstract val index: Int

    data class Title(
        override val index: Int,
        val uiState: NoteeTitleUiState
    ) : CompositionItem ()

    data class Text(
        override val index: Int,
        val text: String // todo to annotatedString later
    ) : CompositionItem ()

}