package com.melanoxy.noteelus.ui.screens.composition

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.melanoxy.noteelus.data.repository.NoteRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class CompositionViewModel  : ViewModel(), KoinComponent {

    // ---- DI ----
    private val noteRepository: NoteRepository by inject()

    val compositionUiState = CompositionUiState(
        demoListParseResult = noteRepository.parseResultListStateFlow.map { parseResultList ->
            parseResultList.map { it.toString() }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())
    )




}