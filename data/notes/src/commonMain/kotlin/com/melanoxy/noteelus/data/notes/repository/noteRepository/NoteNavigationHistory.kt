package com.melanoxy.noteelus.data.notes.repository.noteRepository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// How many notes Précédent can go back through: the oldest are forgotten past it
private const val HISTORY_SIZE = 50

// The notes opened in this run, in the order they were, as a browser keeps its pages: Précédent
// goes back to the note left, Suivant comes forward again, and a note opened from there forgets
// what was forward. Kept in memory only: a new run starts with none. The session writes it, under
// its lock, each time the open note changes; the screens read its state
class NoteNavigationHistory(private val size: Int = HISTORY_SIZE) {

    // byLink: the note was reached by a tap on a ::note chip of the note before it, where the
    // pane's arrow leads back to
    data class Entry(val noteId: Long, val byLink: Boolean = false)

    // back and forward have the nearest note last. current is null on a draft or an empty folder,
    // which is no place to come back to
    data class State(
        val back: List<Entry> = emptyList(),
        val current: Entry? = null,
        val forward: List<Entry> = emptyList(),
    ) {
        val canGoBack: Boolean get() = back.isNotEmpty()
        val canGoForward: Boolean get() = forward.isNotEmpty()

        // The note a link was followed from, while the note it led to is the open one
        val linkOrigin: Long? get() = if (current?.byLink == true) back.lastOrNull()?.noteId else null
    }

    private val mutableState = MutableStateFlow(State())
    val state: StateFlow<State> = mutableState.asStateFlow()

    // The open note changed, by anything but Précédent and Suivant. null for a draft
    fun opened(noteId: Long?, byLink: Boolean = false) {
        val before = mutableState.value
        if (noteId == before.current?.noteId) return
        mutableState.value = State(
            back = (before.back + listOfNotNull(before.current)).takeLast(size),
            // A link followed from a draft has no note to lead back to
            current = noteId?.let { Entry(it, byLink = byLink && before.current != null) },
        )
    }

    // The note Précédent opens, null when there is none
    val previous: Long? get() = mutableState.value.back.lastOrNull()?.noteId

    // The note Suivant opens
    val next: Long? get() = mutableState.value.forward.lastOrNull()?.noteId

    // Précédent opened the note before
    fun wentBack() {
        val before = mutableState.value
        val target = before.back.lastOrNull() ?: return
        mutableState.value = State(before.back.dropLast(1), target, (before.forward + listOfNotNull(before.current)).takeLast(size))
    }

    // Suivant opened the note after
    fun wentForward() {
        val before = mutableState.value
        val target = before.forward.lastOrNull() ?: return
        mutableState.value = State((before.back + listOfNotNull(before.current)).takeLast(size), target, before.forward.dropLast(1))
    }

    // Every note the history holds
    val noteIds: Set<Long> get() = mutableState.value.run { (back + listOfNotNull(current) + forward).map { it.noteId }.toSet() }

    // A note deleted is no place to go back to. The note opened right after it was reached from it:
    // its arrow would lead elsewhere, so it is no longer one a link led to. Two entries of one note
    // that the deleted one was between are one
    fun forget(noteId: Long) {
        val before = mutableState.value
        // In the order the notes were opened
        val timeline = before.back + listOfNotNull(before.current) + before.forward.asReversed()
        if (timeline.none { it.noteId == noteId }) return
        val told = timeline.mapIndexed { at, entry ->
            if (at > 0 && timeline[at - 1].noteId == noteId) entry.copy(byLink = false) else entry
        }
        fun List<Entry>.kept(): List<Entry> = filter { it.noteId != noteId }
            .fold(emptyList()) { kept, entry -> if (kept.lastOrNull()?.noteId == entry.noteId) kept else kept + entry }
        val current = before.current?.let { told[before.back.size] }?.takeIf { it.noteId != noteId }
        mutableState.value = State(
            back = told.take(before.back.size).kept().dropLastWhile { it.noteId == current?.noteId },
            current = current,
            forward = told.drop(timeline.size - before.forward.size).asReversed().kept().dropLastWhile { it.noteId == current?.noteId },
        )
    }
}
