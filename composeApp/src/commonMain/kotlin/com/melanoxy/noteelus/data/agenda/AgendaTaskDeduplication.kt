package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaTaskEntity

internal fun AgendaTaskEntity.hasRichNoteelusData(): Boolean =
    AgendaSubtaskCodec.decode(subtasksJson).isNotEmpty() ||
        linkedNoteUuid != null ||
        linkedAttachmentName != null ||
        linkedEventId != null ||
        linkedTaskUuid != null

internal fun AgendaTaskEntity.isBareTask(): Boolean =
    !hasRichNoteelusData() && !priority

internal data class LocalTaskCleanupCandidate(
    val task: AgendaTaskEntity,
    val preserveRemoteForPhase2: Boolean,
)

/**
 * Finds bare local duplicate tasks, phantom top-level copies of active subtasks, and bare clones
 * older than a tombstone for the same normalized title.
 *
 * Rich tasks (subtasks, linked notes/attachments/events/tasks), priority tasks, and distinct dated
 * tasks with different due dates are never selected for deletion.
 */
internal fun findDuplicateBareTasks(
    allTasks: Collection<AgendaTaskEntity>,
    hasLiveRemoteMapping: (localKey: String) -> Boolean = { false },
    remoteUpdatedMsForTask: (taskUuid: String) -> Long = { 0L },
): List<LocalTaskCleanupCandidate> {
    if (allTasks.isEmpty()) return emptyList()

    val activeTasks = allTasks.filter { it.deletedAt == null }
    if (activeTasks.isEmpty()) return emptyList()

    val selectedUuids = HashSet<String>()
    val candidates = mutableListOf<LocalTaskCleanupCandidate>()

    fun select(task: AgendaTaskEntity, preserveRemoteForPhase2: Boolean) {
        if (selectedUuids.add(task.uuid)) {
            candidates += LocalTaskCleanupCandidate(task, preserveRemoteForPhase2)
        }
    }

    // 1. Bare top-level tasks mirroring any active subtask title
    data class ActiveSubtaskRef(
        val parent: AgendaTaskEntity,
        val subId: String,
        val subKey: String,
        val dueDateIso: String?,
    )
    val activeSubtasksByNormTitle = linkedMapOf<String, MutableList<ActiveSubtaskRef>>()
    for (task in activeTasks) {
        for (sub in AgendaSubtaskCodec.decode(task.subtasksJson)) {
            val normSubTitle = sub.title.trim().lowercase()
            if (normSubTitle.isNotEmpty()) {
                val subKey = "sub:${task.uuid}:${sub.id}"
                activeSubtasksByNormTitle.getOrPut(normSubTitle) { mutableListOf() }
                    .add(ActiveSubtaskRef(task, sub.id, subKey, sub.dueDateIso))
            }
        }
    }
    for (task in activeTasks) {
        if (!task.isBareTask()) continue
        val normTitle = task.title.trim().lowercase()
        val matchingSubs = activeSubtasksByNormTitle[normTitle].orEmpty()
        if (matchingSubs.isEmpty()) continue
        val anyDatedSubNeedsMapping = matchingSubs.any { it.dueDateIso != null && !hasLiveRemoteMapping(it.subKey) }
        select(task, preserveRemoteForPhase2 = anyDatedSubNeedsMapping)
    }

    // 2. Bare duplicates sharing the same normalized title (same due date or at least one undated)
    val remainingByTitle = activeTasks
        .filter { it.uuid !in selectedUuids && it.title.isNotBlank() }
        .groupBy { it.title.trim().lowercase() }
    for ((_, group) in remainingByTitle) {
        if (group.size <= 1) continue
        val ranked = group.sortedWith(
            compareByDescending<AgendaTaskEntity> { it.hasRichNoteelusData() }
                .thenByDescending { AgendaSubtaskCodec.decode(it.subtasksJson).size }
                .thenByDescending { it.priority }
                .thenByDescending { it.done || AgendaBoardStatus.fromWire(it.boardStatus) != AgendaBoardStatus.TODO }
                .thenByDescending { (it.dueDateIso ?: it.dateIso) != null }
                .thenByDescending { hasLiveRemoteMapping("task:${it.uuid}") }
                .thenBy { it.uuid }
        )
        val survivors = mutableListOf<AgendaTaskEntity>()
        for (candidate in ranked) {
            val candDone = candidate.done || AgendaBoardStatus.fromWire(candidate.boardStatus) == AgendaBoardStatus.DONE
            val candDue = candidate.dueDateIso ?: candidate.dateIso
            val matchingWinner = if (candidate.isBareTask()) {
                survivors.firstOrNull { winner ->
                    val winDone = winner.done || AgendaBoardStatus.fromWire(winner.boardStatus) == AgendaBoardStatus.DONE
                    val winDue = winner.dueDateIso ?: winner.dateIso
                    val stateCompatible = candDone == winDone || (winner.hasRichNoteelusData() && !candDone)
                    val dueCompatible = candDue == winDue || candDue == null || winDue == null
                    stateCompatible && dueCompatible
                }
            } else {
                null
            }
            if (matchingWinner != null) {
                val winnerNeedsRemote = !hasLiveRemoteMapping("task:${matchingWinner.uuid}")
                select(candidate, preserveRemoteForPhase2 = winnerNeedsRemote)
            } else {
                survivors.add(candidate)
            }
        }
    }

    // 3. Bare clones older than a tombstone for the same normalized title
    val latestTombstoneByTitle = linkedMapOf<String, Long>()
    for (task in allTasks) {
        val deletedAt = task.deletedAt ?: continue
        val normTitle = task.title.trim().lowercase()
        if (normTitle.isEmpty()) continue
        val prev = latestTombstoneByTitle[normTitle]
        if (prev == null || deletedAt > prev) {
            latestTombstoneByTitle[normTitle] = deletedAt
        }
    }
    for (task in activeTasks) {
        if (task.uuid in selectedUuids || !task.isBareTask()) continue
        val tombstoneDeletedAt = latestTombstoneByTitle[task.title.trim().lowercase()] ?: continue
        val isStaleLocal = task.updatedAt in 1L..tombstoneDeletedAt
        val isStaleRemote = remoteUpdatedMsForTask(task.uuid) in 1L..tombstoneDeletedAt
        if (isStaleLocal || isStaleRemote) {
            select(task, preserveRemoteForPhase2 = false)
        }
    }

    return candidates
}
