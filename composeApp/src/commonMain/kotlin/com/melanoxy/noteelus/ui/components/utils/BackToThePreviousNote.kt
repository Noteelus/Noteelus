package com.melanoxy.noteelus.ui.components.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.data.repository.noteRepository.NoteNavigationHistory
import kotlinx.coroutines.flow.StateFlow

// A phone's Back goes to the note that was open before this one, until there is none: Back then
// leaves the app as before. Composed after BackAtTheRootLeaves and before the drawer, the toolbar's
// menus and the pane alone, so that each of them takes Back first. Not on a desktop, where Esc is
// Back: Esc must never change the note, and Précédent has its keys there
@Composable
fun BackGoesToThePreviousNote(isAPhone: Boolean, historyStateFlow: StateFlow<NoteNavigationHistory.State>, onBack: () -> Unit) {
    if (!isAPhone) return
    val history by historyStateFlow.collectAsStateWithLifecycle()
    val current by rememberUpdatedState(onBack)
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = history.canGoBack,
        onBackCompleted = { current() },
    )
}
