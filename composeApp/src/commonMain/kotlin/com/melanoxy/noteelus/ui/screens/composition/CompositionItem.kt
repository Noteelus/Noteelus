package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle.NoteeTitleUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable.NoteeVariableUiState
import org.jetbrains.compose.resources.StringResource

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
        val uiState: NoteeVariableUiState
    ) : CompositionItem ()

    // A ``` block: language is the word after the opening ```, empty when there is none
    data class Code(
        override val index: Int,
        val language: String,
        val code: String
    ) : CompositionItem ()

    // A part of the note that could not be shown: its text as typed, and why in a few words
    data class Error(
        override val index: Int,
        val raw: String,
        val reason: StringResource
    ) : CompositionItem ()

}