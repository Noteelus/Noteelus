package com.melanoxy.noteelus.data.notes.services

import com.melanoxy.noteelus.core.database.entities.userPreferences.keptDesktopLayout
import com.melanoxy.noteelus.core.database.entities.userPreferences.keptLayoutMode
import com.melanoxy.noteelus.core.database.model.DesktopLayout
import com.melanoxy.noteelus.core.database.model.LayoutMode
import com.melanoxy.noteelus.core.platform.NoteeManager
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

// A window dragged or resized is written once it rests, not at each step of the drag
internal const val WINDOW_SETTLE_MILLIS = 400L

// The desktop layout as the preferences keep it
data class KeptLayout(val mode: LayoutMode, val layout: DesktopLayout)

// Once main() or this has restored the layout: from then on it is the one to keep
val NoteeManager.keptLayout: KeptLayout get() = KeptLayout(layoutModeStateFlow.value, desktopLayout)

// The layout the preferences kept, unless main() has already restored it before the window opened
suspend fun NoteeManager.restoreLayoutFrom(preferences: UserPreferencesRepository) {
    if (isLayoutRestored) return
    val kept = preferences.userPreferencesFlow.first()
    restoreLayout(kept.keptLayoutMode, kept.keptDesktopLayout)
}

// Restores the kept layout, then writes each change of it as it comes, so that a crash loses
// nothing; a move or a resize of the window once it rests. The way out writes what is left
// (SaveOnExit). For the desktop only: a phone shows one view at a time
suspend fun keepTheLayout(preferences: UserPreferencesRepository, noteeManager: NoteeManager) {
    noteeManager.restoreLayoutFrom(preferences)
    var written = noteeManager.keptLayout
    noteeManager.keptLayoutFlow().distinctUntilChanged().collectLatest { now ->
        if (now == written) return@collectLatest
        val onlyTheWindowMoved = now.copy(layout = now.layout.copy(window = null)) ==
            written.copy(layout = written.layout.copy(window = null))
        if (onlyTheWindowMoved) delay(WINDOW_SETTLE_MILLIS)
        preferences.setLayout(now.mode, now.layout)
        written = now
    }
}

private fun NoteeManager.keptLayoutFlow(): Flow<KeptLayout> = combine(
    layoutModeStateFlow,
    splitPositionStateFlow,
    combine(isSecondScreenToFoldStateFlow, isFirstScreenToFoldStateFlow, ::Pair),
    windowBoundsStateFlow,
) { mode, split, (folded, editorFolded), window ->
    KeptLayout(mode, DesktopLayout(split, isExplorerOpen = false, isPaneFolded = folded, window = window, isEditorFolded = editorFolded))
}
