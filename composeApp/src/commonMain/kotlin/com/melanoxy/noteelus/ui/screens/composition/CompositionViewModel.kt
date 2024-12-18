package com.melanoxy.noteelus.ui.screens.composition

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.melanoxy.noteelus.data.repository.NoteRepository
import com.melanoxy.noteelus.utils.removeLineBreaks
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class CompositionViewModel  : ViewModel(), KoinComponent {

    // ---- DI ----
    private val noteRepository: NoteRepository by inject()

    val compositionUiState = CompositionUiState(
        demoListParseResult = noteRepository.parseResultListStateFlow.combine(
            noteRepository.currentNoteContentStateFlow
        ) { parseResultList, noteContentTextField ->
            try {
                val text = noteContentTextField.text
                parseResultList.mapNotNull { parseResult ->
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
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())
    )





}