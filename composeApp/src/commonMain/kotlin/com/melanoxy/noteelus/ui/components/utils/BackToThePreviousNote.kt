package com.melanoxy.noteelus.ui.components.utils

import androidx.compose.runtime.Composable
import com.melanoxy.noteelus.data.repository.noteRepository.NoteNavigationHistory
import kotlinx.coroutines.flow.StateFlow

// Disabled: on mobile the system Back gesture leaves the app directly (after closing open overlays
// like the drawer, settings, or large media view) instead of stepping back through note history.
@Composable
fun BackGoesToThePreviousNote(isAPhone: Boolean, historyStateFlow: StateFlow<NoteNavigationHistory.State>, onBack: () -> Unit) = Unit
