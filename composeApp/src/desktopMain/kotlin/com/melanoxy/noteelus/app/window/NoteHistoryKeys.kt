package com.melanoxy.noteelus.app.window

import androidx.compose.ui.input.key.KeyEvent
import com.melanoxy.noteelus.core.common.PlatformOs
import com.melanoxy.noteelus.core.database.model.KeyShortcut
import com.melanoxy.noteelus.core.database.model.toShortcut
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.core.common.getPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

// Précédent and Suivant, taken at the window: wherever the keys are, and when nothing has them, as
// after a click on a link of the rendered pane, where a key reaches nothing of the screen. The
// window is outside App's gate: locked, they do nothing and no note changes behind the lock.
// True when the key was one of them and was taken
fun takeHistoryKeyUnlessLocked(
    event: KeyEvent,
    lock: AppLock?,
    session: NoteEditorSession,
    scope: CoroutineScope,
    os: PlatformOs = getPlatform().platformOs,
): Boolean = goThroughHistoryUnlessLocked(event.toShortcut(os), lock, session, scope)

// The same from a mouse with a back and a forward button, which AWT numbers 4 and 5
fun takeHistoryMouseButtonUnlessLocked(button: Int, lock: AppLock?, session: NoteEditorSession, scope: CoroutineScope): Boolean {
    val move = when (button) {
        4 -> KeyShortcut.NAVIGATE_BACK
        5 -> KeyShortcut.NAVIGATE_FORWARD
        else -> null
    }
    return goThroughHistoryUnlessLocked(move, lock, session, scope)
}

private fun goThroughHistoryUnlessLocked(move: KeyShortcut?, lock: AppLock?, session: NoteEditorSession, scope: CoroutineScope): Boolean {
    if (move != KeyShortcut.NAVIGATE_BACK && move != KeyShortcut.NAVIGATE_FORWARD) return false
    if (lock?.state?.value?.isLocked == true) return false
    scope.launch { if (move == KeyShortcut.NAVIGATE_BACK) session.navigateBack() else session.navigateForward() }
    return true
}

// « Fichiers », taken at the window too: Shift+Cmd+F (Ctrl+Shift+F on Windows) opens the library of
// the notes' files wherever the keys are. Locked, it does nothing
fun takeFilesKeyUnlessLocked(
    event: KeyEvent,
    lock: AppLock?,
    manager: com.melanoxy.noteelus.core.platform.NoteeManager?,
    os: PlatformOs = getPlatform().platformOs,
): Boolean {
    if (manager == null || event.toShortcut(os) != KeyShortcut.FILES) return false
    if (lock?.state?.value?.isLocked == true) return false
    manager.requestFilesLibrary()
    return true
}
