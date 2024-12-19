package com.melanoxy.noteelus.ui.screens.composition

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.melanoxy.noteelus.data.repository.NoteRepository
import com.melanoxy.noteelus.ui.components.codeDetector.model.CodeLang
import com.melanoxy.noteelus.ui.components.codeDetector.prettify.PrettifyParser
import com.melanoxy.noteelus.utils.removeLineBreaks
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class CompositionViewModel  : ViewModel(), KoinComponent {

    // ---- DI ----
    private val noteRepository: NoteRepository by inject()

    private val logicParser = PrettifyParser()
    private val langProvider = CodeLang.LogicNotee.langProvider

    @OptIn(FlowPreview::class)
    val compositionUiState = CompositionUiState(
        demoListParseResult = noteRepository.currentNoteContentStateFlow
            .debounce(150) // Add debounce to be less aggressive
            .map { noteContentTextField ->
                try {
                    val text = noteContentTextField.text
                    logicParser.parse(langProvider!!,text).mapNotNull { parseResult ->
                        if (text.isEmpty() || parseResult.offset < 0 ||
                            parseResult.length < 0 ||
                            parseResult.offset + parseResult.length > text.length) {
                            null  // Skip invalid ranges
                        } else {
                            try {
                                "${text.substring(parseResult.offset, parseResult.offset + parseResult.length).removeLineBreaks()} : $parseResult"
                            } catch (e: Exception) {
                                null  // Skip if substring fails
                            }
                        }
                    }
                } catch (e: Exception) {
                    emptyList()  // Return empty list if any error occurs
                }
            }
            .distinctUntilChanged() // Only emit if the result actually changed
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())
    )





}