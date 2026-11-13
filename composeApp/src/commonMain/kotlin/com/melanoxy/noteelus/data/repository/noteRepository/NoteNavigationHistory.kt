package com.melanoxy.noteelus.data.repository.noteRepository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

private const val DEFAULT_MAX_HISTORY_SIZE = 50

/**
 * In-memory navigation history stack for note editor sessions.
 * Manages back and forward stacks of note IDs with standard browser-like navigation semantics.
 */
class NoteNavigationHistory(
    initialNoteId: Long? = null,
    private val maxHistorySize: Int = DEFAULT_MAX_HISTORY_SIZE,
) {
    data class State(
        val backStack: List<Long> = emptyList(),
        val forwardStack: List<Long> = emptyList(),
        val currentNoteId: Long? = null,
    )

    private val _state = MutableStateFlow(
        State(
            backStack = emptyList(),
            forwardStack = emptyList(),
            currentNoteId = initialNoteId,
        )
    )
    val state: StateFlow<State> = _state.asStateFlow()

    private val _canNavigateBack = MutableStateFlow(false)
    val canNavigateBack: StateFlow<Boolean> = _canNavigateBack.asStateFlow()

    private val _canNavigateForward = MutableStateFlow(false)
    val canNavigateForward: StateFlow<Boolean> = _canNavigateForward.asStateFlow()

    val currentNoteId: Long? get() = _state.value.currentNoteId
    val backStack: List<Long> get() = _state.value.backStack
    val forwardStack: List<Long> get() = _state.value.forwardStack

    init {
        syncFlows()
    }

    /**
     * Called when a note is opened by the user.
     * If [noteId] is the current note, this is a no-op.
     * Otherwise, pushes [currentNoteId] (if non-null) onto [backStack], sets [currentNoteId] to [noteId],
     * and clears [forwardStack].
     */
    fun onNoteOpened(noteId: Long) {
        _state.update { current ->
            if (current.currentNoteId == noteId) {
                return@update current
            }
            val newBackStack = if (current.currentNoteId != null) {
                (current.backStack + current.currentNoteId).takeLast(maxHistorySize)
            } else {
                current.backStack
            }
            current.copy(
                backStack = newBackStack,
                forwardStack = emptyList(),
                currentNoteId = noteId,
            )
        }
        syncFlows()
    }

    /**
     * Navigates back in history: pops the most recent note from [backStack],
     * pushes [currentNoteId] onto [forwardStack], and sets [currentNoteId] to the popped note.
     * Returns the popped note ID, or null if [backStack] was empty.
     */
    fun navigateBack(): Long? {
        var target: Long? = null
        _state.update { current ->
            val popped = current.backStack.lastOrNull()
            if (popped == null) {
                target = null
                return@update current
            }
            target = popped
            val newBackStack = current.backStack.dropLast(1)
            val newForwardStack = if (current.currentNoteId != null) {
                (current.forwardStack + current.currentNoteId).takeLast(maxHistorySize)
            } else {
                current.forwardStack
            }
            current.copy(
                backStack = newBackStack,
                forwardStack = newForwardStack,
                currentNoteId = popped,
            )
        }
        syncFlows()
        return target
    }

    /**
     * Navigates forward in history: pops the most recent note from [forwardStack],
     * pushes [currentNoteId] onto [backStack], and sets [currentNoteId] to the popped note.
     * Returns the popped note ID, or null if [forwardStack] was empty.
     */
    fun navigateForward(): Long? {
        var target: Long? = null
        _state.update { current ->
            val popped = current.forwardStack.lastOrNull()
            if (popped == null) {
                target = null
                return@update current
            }
            target = popped
            val newForwardStack = current.forwardStack.dropLast(1)
            val newBackStack = if (current.currentNoteId != null) {
                (current.backStack + current.currentNoteId).takeLast(maxHistorySize)
            } else {
                current.backStack
            }
            current.copy(
                backStack = newBackStack,
                forwardStack = newForwardStack,
                currentNoteId = popped,
            )
        }
        syncFlows()
        return target
    }

    /**
     * Removes [noteId] from both back and forward stacks (e.g. when a note is deleted).
     */
    fun onNoteDeleted(noteId: Long) {
        _state.update { current ->
            val newBack = current.backStack.filter { it != noteId }
            val newForward = current.forwardStack.filter { it != noteId }
            val newCurrent = if (current.currentNoteId == noteId) null else current.currentNoteId
            current.copy(
                backStack = newBack,
                forwardStack = newForward,
                currentNoteId = newCurrent,
            )
        }
        syncFlows()
    }

    /**
     * Clears all navigation history.
     */
    fun clear() {
        _state.value = State(
            backStack = emptyList(),
            forwardStack = emptyList(),
            currentNoteId = null,
        )
        syncFlows()
    }

    private fun syncFlows() {
        val s = _state.value
        _canNavigateBack.value = s.backStack.isNotEmpty()
        _canNavigateForward.value = s.forwardStack.isNotEmpty()
    }
}
