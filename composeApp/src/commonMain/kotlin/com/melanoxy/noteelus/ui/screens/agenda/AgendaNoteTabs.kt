package com.melanoxy.noteelus.ui.screens.agenda

import com.melanoxy.noteelus.data.agenda.AgendaTaskView
import com.melanoxy.noteelus.data.agenda.AgendaWeekSnapshot
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.SpacesTree
import com.melanoxy.noteelus.data.local.domain.model.allNotes
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteTabStateItem

data class AgendaTabNoteSeed(
    val noteId: Long,
    val title: String,
    val icon: String? = null,
)

/**
 * Aggregates every note referenced by the Agenda week snapshot (events, day notes,
 * day tasks, scheduled subtasks, active board tasks, weekly tasks, un-dismissed rollover
 * tasks, and pinned notes) in deterministic visual order, deduplicated by [AgendaTabNoteSeed.noteId].
 */
fun collectAgendaTabNotes(snapshot: AgendaWeekSnapshot): List<AgendaTabNoteSeed> {
    val result = mutableListOf<AgendaTabNoteSeed>()
    val seenNoteIds = hashSetOf<Long>()

    fun addNote(noteId: Long?, title: String?, icon: String?) {
        val id = noteId ?: return
        val cleanTitle = title?.trim().orEmpty()
        if (cleanTitle.isEmpty()) return
        if (!seenNoteIds.add(id)) return
        result += AgendaTabNoteSeed(
            noteId = id,
            title = cleanTitle,
            icon = icon,
        )
    }

    fun addTaskNotes(tasks: List<AgendaTaskView>) {
        for (tv in tasks) {
            for (ref in tv.allLinkedNotes) {
                addNote(ref.noteId, ref.title, ref.icon)
            }
        }
    }

    for (day in snapshot.weekStart.weekDays()) {
        val iso = day.toIso()
        for (ev in snapshot.eventsByDay[iso].orEmpty()) {
            addNote(ev.linkedNoteId, ev.linkedNoteTitle, ev.linkedNoteIcon)
        }
        for (nv in snapshot.dayNotesByDay[iso].orEmpty()) {
            if (!nv.isLockedOrMissing) {
                addNote(nv.noteId, nv.title, nv.noteIcon)
            }
        }
        addTaskNotes(snapshot.dayTasksByDay[iso].orEmpty())
        for (st in snapshot.daySubtasksByDay[iso].orEmpty()) {
            val sv = st.subtaskView
            addNote(sv.linkedNoteId, sv.linkedNoteTitle, sv.linkedNoteIcon)
        }
    }

    addTaskNotes(snapshot.boardTodoTasks)
    addTaskNotes(snapshot.boardWaitingTasks)
    addTaskNotes(snapshot.boardExpiredTasks)
    addTaskNotes(snapshot.boardDoneTasks)
    addTaskNotes(snapshot.weeklyTasks)
    if (!snapshot.rolloverDismissed) {
        addTaskNotes(snapshot.rolloverOpenTasks)
    }

    for (pv in snapshot.pinnedNotes) {
        if (!pv.isLockedOrMissing) {
            addNote(pv.noteId, pv.title, pv.noteIcon)
        }
    }

    return result
}

/**
 * Builds the tab items shown in the Agenda side-note panel, detached from the classic
 * folder/container sibling hierarchy. When the currently open note is outside the Agenda
 * aggregation, only that single open note is prepended at index 0.
 */
fun buildAgendaNoteTabItems(
    snapshot: AgendaWeekSnapshot?,
    selectedNoteId: Long?,
    spacesTree: SpacesTree?,
    fallbackSelectedTab: NoteTabStateItem?,
    readOnlyNoteIds: Set<Long>,
): List<NoteTabStateItem> {
    val noteById: Map<Long, NoteEntity> = buildMap {
        for (branch in spacesTree?.spaces.orEmpty()) {
            for (note in branch.tree.allNotes()) {
                put(note.id, note)
            }
        }
    }

    val agendaItems = snapshot?.let(::collectAgendaTabNotes).orEmpty().map { seed ->
        val liveNote = noteById[seed.noteId]
        NoteTabStateItem(
            index = 0,
            noteId = seed.noteId,
            title = liveNote?.title?.takeIf { it.isNotBlank() } ?: seed.title,
            selected = selectedNoteId == seed.noteId,
            isFavorite = liveNote?.isFavorite ?: false,
            icon = liveNote?.icon ?: seed.icon,
            isReadOnly = seed.noteId in readOnlyNoteIds,
        )
    }

    val combined = if (selectedNoteId != null && agendaItems.none { it.noteId == selectedNoteId }) {
        val liveSelected = noteById[selectedNoteId]
        val matchingFallback = fallbackSelectedTab?.takeIf { it.noteId == selectedNoteId }
        val openFallbackItem = when {
            liveSelected != null -> NoteTabStateItem(
                index = 0,
                noteId = selectedNoteId,
                title = liveSelected.title.takeIf { it.isNotBlank() }
                    ?: matchingFallback?.title.orEmpty(),
                selected = true,
                isFavorite = liveSelected.isFavorite,
                icon = liveSelected.icon ?: matchingFallback?.icon,
                isReadOnly = selectedNoteId in readOnlyNoteIds,
            )
            matchingFallback != null -> matchingFallback.copy(
                index = 0,
                selected = true,
                isReadOnly = selectedNoteId in readOnlyNoteIds,
            )
            else -> null
        }
        if (openFallbackItem != null) listOf(openFallbackItem) + agendaItems else agendaItems
    } else {
        agendaItems
    }

    return combined.mapIndexed { idx, item -> item.copy(index = idx) }
}
