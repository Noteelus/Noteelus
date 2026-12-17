package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaCalendarEventCacheEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaMagnetInstanceEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaMagnetTemplateEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaPinnedNoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaTaskEntity

data class AgendaMagnetInstanceView(
    val instance: AgendaMagnetInstanceEntity,
    val template: AgendaMagnetTemplateEntity?,
)

data class AgendaResolvedNoteInfo(
    val noteId: Long?,
    val title: String,
    val icon: String? = null,
)

data class AgendaResolvedAttachmentInfo(
    val storedName: String,
    val displayName: String,
    val extension: String,
    val isSealed: Boolean = false,
    val containerUuid: String? = null,
    val hostNotes: List<AgendaLinkedNoteRef> = emptyList(),
)

data class AgendaResolvedEventInfo(
    val calendarId: String,
    val eventId: String,
    val title: String,
    val dateIso: String,
    val startEpochMs: Long = 0L,
    val endEpochMs: Long = 0L,
    val allDay: Boolean = false,
    val colorHex: String? = null,
    val eventEntity: AgendaCalendarEventCacheEntity? = null,
    val linkedNoteId: Long? = null,
    val linkedNoteTitle: String? = null,
    val linkedNoteUuid: String? = null,
    val linkedNoteIcon: String? = null,
)

data class AgendaResolvedTaskInfo(
    val taskUuid: String,
    val title: String,
    val done: Boolean = false,
    val boardStatus: String? = null,
    val dueDateIso: String? = null,
    val dateIso: String? = null,
)

data class AgendaLinkedEventRef(
    val event: AgendaResolvedEventInfo,
    val fromSubtaskId: String? = null,
    val fromSubtaskTitle: String? = null,
)

data class AgendaLinkedTaskRef(
    val task: AgendaResolvedTaskInfo,
    val fromSubtaskId: String? = null,
    val fromSubtaskTitle: String? = null,
)

data class AgendaSubtaskView(
    val subtask: AgendaSubtask,
    val linkedNoteId: Long?,
    val linkedNoteTitle: String?,
    val linkedNoteIcon: String? = null,
    val linkedAttachment: AgendaResolvedAttachmentInfo? = null,
    val linkedEvent: AgendaResolvedEventInfo? = null,
    val linkedTask: AgendaResolvedTaskInfo? = null,
)

data class AgendaLinkedNoteRef(
    val noteUuid: String,
    val noteId: Long?,
    val title: String,
    val icon: String? = null,
    val fromSubtaskId: String? = null,
    val fromSubtaskTitle: String? = null,
    val fromAttachmentName: String? = null,
    val fromAttachmentLabel: String? = null,
)

data class AgendaScheduledSubtaskView(
    val parentTaskUuid: String,
    val parentTaskTitle: String,
    val parentTaskPriority: Boolean,
    val parentTaskBoardStatus: String?,
    val subtaskView: AgendaSubtaskView,
)

data class AgendaTaskView(
    val task: AgendaTaskEntity,
    val linkedNoteId: Long?,
    val linkedNoteTitle: String?,
    val linkedNoteIcon: String? = null,
    val resolvedSubtaskNotesByUuid: Map<String, AgendaResolvedNoteInfo> = emptyMap(),
    val linkedAttachment: AgendaResolvedAttachmentInfo? = null,
    val resolvedSubtaskAttachmentsByName: Map<String, AgendaResolvedAttachmentInfo> = emptyMap(),
    val linkedEvent: AgendaResolvedEventInfo? = null,
    val resolvedSubtaskEventsById: Map<String, AgendaResolvedEventInfo> = emptyMap(),
    val linkedTask: AgendaResolvedTaskInfo? = null,
    val resolvedSubtaskTasksByUuid: Map<String, AgendaResolvedTaskInfo> = emptyMap(),
) {
    val subtasks: List<AgendaSubtask> = AgendaSubtaskCodec.decode(task.subtasksJson)
    val subtaskViews: List<AgendaSubtaskView> = subtasks.map { subtask ->
        val resolved = subtask.linkedNoteUuid?.let { resolvedSubtaskNotesByUuid[it] }
        val rawAttName = subtask.linkedAttachmentName?.trim()?.takeIf { it.isNotEmpty() }
        val resolvedAtt = rawAttName?.let { stored ->
            resolvedSubtaskAttachmentsByName[stored.lowercase()]
                ?: AgendaResolvedAttachmentInfo(
                    storedName = stored,
                    displayName = subtask.linkedAttachmentLabel?.takeIf { it.isNotBlank() } ?: stored,
                    extension = stored.substringAfterLast('.', "").lowercase(),
                )
        }
        val rawEventId = subtask.linkedEventId?.trim()?.takeIf { it.isNotEmpty() }
        val resolvedEv = rawEventId?.let { evId ->
            val calKey = subtask.linkedEventCalendarId?.trim()?.takeIf { it.isNotEmpty() }
            (calKey?.let { resolvedSubtaskEventsById["$it|$evId"] } ?: resolvedSubtaskEventsById[evId])
                ?: subtask.linkedEventTitle?.takeIf { it.isNotBlank() }?.let { fallbackTitle ->
                    AgendaResolvedEventInfo(
                        calendarId = calKey ?: "",
                        eventId = evId,
                        title = fallbackTitle,
                        dateIso = subtask.dueDateIso.orEmpty(),
                    )
                }
        }
        val rawTaskUuid = subtask.linkedTaskUuid?.trim()?.takeIf { it.isNotEmpty() }
        val resolvedTask = rawTaskUuid?.let { tUuid ->
            resolvedSubtaskTasksByUuid[tUuid]
                ?: subtask.linkedTaskTitle?.takeIf { it.isNotBlank() }?.let { fallbackTitle ->
                    AgendaResolvedTaskInfo(
                        taskUuid = tUuid,
                        title = fallbackTitle,
                    )
                }
        }
        AgendaSubtaskView(
            subtask = subtask,
            linkedNoteId = resolved?.noteId,
            linkedNoteTitle = resolved?.title,
            linkedNoteIcon = resolved?.icon,
            linkedAttachment = resolvedAtt,
            linkedEvent = resolvedEv,
            linkedTask = resolvedTask,
        )
    }
    val subtaskCompletionPercent: Int? = AgendaSubtaskCodec.completionPercent(subtasks)

    val allLinkedNotes: List<AgendaLinkedNoteRef> = buildList {
        val seenUuids = hashSetOf<String>()
        val directUuid = task.linkedNoteUuid
        val directTitle = linkedNoteTitle
        if (!directUuid.isNullOrBlank() && directTitle != null && seenUuids.add(directUuid)) {
            add(
                AgendaLinkedNoteRef(
                    noteUuid = directUuid,
                    noteId = linkedNoteId,
                    title = directTitle,
                    icon = linkedNoteIcon,
                )
            )
        }
        val directAtt = linkedAttachment
        if (directAtt != null) {
            for (host in directAtt.hostNotes) {
                if (seenUuids.add(host.noteUuid)) {
                    add(
                        host.copy(
                            fromAttachmentName = directAtt.storedName,
                            fromAttachmentLabel = directAtt.displayName,
                        )
                    )
                }
            }
        }
        for (sv in subtaskViews) {
            val subNoteUuid = sv.subtask.linkedNoteUuid
            val subNoteTitle = sv.linkedNoteTitle
            if (!subNoteUuid.isNullOrBlank() && subNoteTitle != null && seenUuids.add(subNoteUuid)) {
                add(
                    AgendaLinkedNoteRef(
                        noteUuid = subNoteUuid,
                        noteId = sv.linkedNoteId,
                        title = subNoteTitle,
                        icon = sv.linkedNoteIcon,
                        fromSubtaskId = sv.subtask.id,
                        fromSubtaskTitle = sv.subtask.title,
                    )
                )
            }
            val subAtt = sv.linkedAttachment
            if (subAtt != null) {
                for (host in subAtt.hostNotes) {
                    if (seenUuids.add(host.noteUuid)) {
                        add(
                            host.copy(
                                fromSubtaskId = sv.subtask.id,
                                fromSubtaskTitle = sv.subtask.title,
                                fromAttachmentName = subAtt.storedName,
                                fromAttachmentLabel = subAtt.displayName,
                            )
                        )
                    }
                }
            }
        }
    }

    val allLinkedAttachments: List<AgendaResolvedAttachmentInfo> = buildList {
        val seenNames = hashSetOf<String>()
        linkedAttachment?.let { att ->
            if (seenNames.add(att.storedName.lowercase())) add(att)
        }
        for (sv in subtaskViews) {
            val att = sv.linkedAttachment ?: continue
            if (seenNames.add(att.storedName.lowercase())) add(att)
        }
    }

    val allLinkedEvents: List<AgendaLinkedEventRef> = buildList {
        val seenEventIds = hashSetOf<String>()
        linkedEvent?.let { ev ->
            if (seenEventIds.add(ev.eventId)) {
                add(AgendaLinkedEventRef(event = ev))
            }
        }
        for (sv in subtaskViews) {
            val ev = sv.linkedEvent ?: continue
            if (seenEventIds.add(ev.eventId)) {
                add(
                    AgendaLinkedEventRef(
                        event = ev,
                        fromSubtaskId = sv.subtask.id,
                        fromSubtaskTitle = sv.subtask.title,
                    )
                )
            }
        }
    }

    val allLinkedTasks: List<AgendaLinkedTaskRef> = buildList {
        val seenTaskUuids = hashSetOf<String>()
        linkedTask?.let { t ->
            if (seenTaskUuids.add(t.taskUuid)) {
                add(AgendaLinkedTaskRef(task = t))
            }
        }
        for (sv in subtaskViews) {
            val t = sv.linkedTask ?: continue
            if (seenTaskUuids.add(t.taskUuid)) {
                add(
                    AgendaLinkedTaskRef(
                        task = t,
                        fromSubtaskId = sv.subtask.id,
                        fromSubtaskTitle = sv.subtask.title,
                    )
                )
            }
        }
    }

    val scheduledSubtasks: List<AgendaSubtaskView> = subtaskViews
        .filter { !it.subtask.dueDateIso.isNullOrBlank() }
        .sortedBy { it.subtask.dueDateIso.orEmpty() }

    val nextSubtaskDueDateIso: String? = scheduledSubtasks
        .firstOrNull { !it.subtask.done }
        ?.subtask?.dueDateIso
        ?: scheduledSubtasks.firstOrNull()?.subtask?.dueDateIso

    val latestSubtaskDueDateIso: String? = scheduledSubtasks.lastOrNull()?.subtask?.dueDateIso
}

data class AgendaPinnedNoteView(
    val pinned: AgendaPinnedNoteEntity,
    val noteId: Long?,
    val title: String,
    val isLockedOrMissing: Boolean,
    val noteIcon: String? = null,
)

data class AgendaCalendarEventView(
    val event: AgendaCalendarEventCacheEntity,
    val linkedNoteId: Long?,
    val linkedNoteTitle: String?,
    val linkedNoteUuid: String? = null,
    val linkedNoteIcon: String? = null,
)

data class AgendaLinkableNote(
    val noteId: Long,
    val noteUuid: String,
    val spaceId: Long,
    val title: String,
)

data class AgendaLinkableAttachment(
    val storedName: String,
    val displayName: String,
    val extension: String,
    val spaceId: Long,
    val isSealed: Boolean = false,
    val containerUuid: String? = null,
    val legends: List<String> = emptyList(),
    val hostNotes: List<AgendaLinkableNote> = emptyList(),
)

data class AgendaLinkableEvent(
    val accountEmail: String,
    val calendarId: String,
    val eventId: String,
    val spaceId: Long,
    val title: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val allDay: Boolean,
    val colorHex: String? = null,
    val dateIso: String,
    val eventEntity: AgendaCalendarEventCacheEntity? = null,
)

data class AgendaLinkableTask(
    val uuid: String,
    val spaceId: Long,
    val title: String,
    val done: Boolean,
    val priority: Boolean,
    val boardStatus: String? = null,
    val dueDateIso: String? = null,
    val dateIso: String? = null,
    val weekIso: String? = null,
)

internal const val BOARD_DONE_ARCHIVE_AFTER_MS = 7L * 24 * 60 * 60 * 1000L

data class AgendaWeekSnapshot(
    val weekStart: AgendaDate,
    val weekIso: String,
    val templates: List<AgendaMagnetTemplateEntity>,
    val magnetInstancesByDay: Map<String, List<AgendaMagnetInstanceView>>,
    val dayTasksByDay: Map<String, List<AgendaTaskView>>,
    val weeklyTasks: List<AgendaTaskView> = emptyList(),
    val rolloverOpenTasks: List<AgendaTaskView> = emptyList(),
    val rolloverDismissed: Boolean = false,
    val weeklyGoal: String = "",
    val pinnedNotes: List<AgendaPinnedNoteView> = emptyList(),
    val dayNotesByDay: Map<String, List<AgendaPinnedNoteView>> = emptyMap(),
    val daySubtasksByDay: Map<String, List<AgendaScheduledSubtaskView>> = emptyMap(),
    val eventsByDay: Map<String, List<AgendaCalendarEventView>> = emptyMap(),
    val boardTodoTasks: List<AgendaTaskView> = emptyList(),
    val boardWaitingTasks: List<AgendaTaskView> = emptyList(),
    val boardDoneTasks: List<AgendaTaskView> = emptyList(),
    val boardExpiredTasks: List<AgendaTaskView> = emptyList(),
    val boardArchivedTasks: List<AgendaTaskView> = emptyList(),
)
