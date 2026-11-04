package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle.NoteeTitleUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable.NoteeVariableUiState

sealed class CompositionItem {

    abstract val index: Int

    data class Title(
        override val index: Int,
        val uiState: NoteeTitleUiState
    ) : CompositionItem ()

    data class Quote(
        override val index: Int,
        val quote: String // todo to annotatedString later
    ) : CompositionItem ()

    data class Divider(
        override val index: Int,
    ) : CompositionItem ()

    data class Text(
        override val index: Int,
        val text: String // todo to annotatedString later
    ) : CompositionItem ()

    data class Graph(
        override val index: Int,
        val uiState: NoteeGraphUiState
    ) : CompositionItem ()

    data class Variable(
        override val index: Int,
        val bufferId: Long, // the note it was read from, the only one its field writes to
        val uiState: NoteeVariableUiState
    ) : CompositionItem ()

}