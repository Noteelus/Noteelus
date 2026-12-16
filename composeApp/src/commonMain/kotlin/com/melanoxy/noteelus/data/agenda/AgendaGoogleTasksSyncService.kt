package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.data.drive.DriveAccount
import com.melanoxy.noteelus.data.drive.DriveAuth
import com.melanoxy.noteelus.data.drive.DriveException
import com.melanoxy.noteelus.data.local.dao.AgendaDao
import com.melanoxy.noteelus.data.local.dao.SpaceDao
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaGoogleTaskSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaTaskEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.isLanSpace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.uuid.Uuid

private const val DEFAULT_TASK_LIST_ID = "@default"
private const val IMPORT_COMPLETED_RETENTION_MS = 30L * 24 * 60 * 60 * 1000L

sealed interface AgendaGoogleTasksSyncStatus {
    data object Idle : AgendaGoogleTasksSyncStatus
    data object Syncing : AgendaGoogleTasksSyncStatus
    data class Synced(val atEpochMs: Long) : AgendaGoogleTasksSyncStatus
    data object NeedsReconnect : AgendaGoogleTasksSyncStatus
    data object Offline : AgendaGoogleTasksSyncStatus
    data class Error(val message: String) : AgendaGoogleTasksSyncStatus
}

class AgendaGoogleTasksSyncService(
    private val calendarAuth: CalendarAuth,
    private val driveAuth: DriveAuth,
    private val api: GoogleTasksApiClient,
    private val agendaDao: AgendaDao,
    private val spaceDao: SpaceDao,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.System,
    private val beforeSync: suspend () -> Unit = {},
    private val onLocalUpdated: () -> Unit = {},
    private val onMappingsChanged: () -> Unit = {},
    private val debounceMillis: Long = 2_500L,
) {
    private val syncMutex = Mutex()
    private var scheduledJob: Job? = null

    private val syncStateFlow = MutableStateFlow<AgendaGoogleTasksSyncStatus>(AgendaGoogleTasksSyncStatus.Idle)
    val syncState: StateFlow<AgendaGoogleTasksSyncStatus> = syncStateFlow.asStateFlow()

    private val needsReconnectEmailsFlow = MutableStateFlow<Set<String>>(emptySet())
    val needsReconnectEmails: StateFlow<Set<String>> = needsReconnectEmailsFlow.asStateFlow()

    fun scheduleSync() {
        scheduledJob?.cancel()
        scheduledJob = scope.launch {
            delay(debounceMillis)
            try {
                syncAllLiveSpaces()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
            }
        }
    }

    suspend fun syncAllLiveSpaces() {
        val spaces = spaceDao.liveSpaces().filterNot { it.isLanSpace }
        syncForSpaces(spaces)
    }

    suspend fun syncForSpaces(spaces: List<SpaceEntity>) = syncMutex.withLock {
        val liveSpaces = spaces.filterNot { it.isLanSpace }
        if (liveSpaces.isEmpty()) return@withLock

        val primaryEmail = when (val acc = driveAuth.account.value) {
            is DriveAccount.SignedIn -> acc.email
            is DriveAccount.MustReconnect -> acc.email
            else -> null
        }

        val homeSpace = liveSpaces.firstOrNull { it.driveAccountEmail.isNullOrBlank() }
            ?: liveSpaces.minByOrNull { it.id }
            ?: return@withLock

        val spacesByEmailKey = linkedMapOf<String, MutableList<SpaceEntity>>()
        val displayEmailByKey = linkedMapOf<String, String>()
        for (space in liveSpaces) {
            val email = space.driveAccountEmail?.takeIf { it.isNotBlank() } ?: primaryEmail ?: continue
            if (calendarAuth.stateFor(email) !is CalendarAccountState.Connected) continue
            val key = email.lowercase()
            displayEmailByKey.putIfAbsent(key, email)
            spacesByEmailKey.getOrPut(key) { mutableListOf() }.add(space)
        }

        if (spacesByEmailKey.isEmpty()) {
            val standalone = calendarAuth.accounts.value.values
                .filterIsInstance<CalendarAccountState.Connected>()
                .firstOrNull()
            if (standalone != null) {
                val key = standalone.email.lowercase()
                displayEmailByKey[key] = standalone.email
                spacesByEmailKey[key] = mutableListOf(homeSpace)
            }
        }

        if (spacesByEmailKey.isEmpty()) {
            syncStateFlow.value = AgendaGoogleTasksSyncStatus.Idle
            return@withLock
        }

        syncStateFlow.value = AgendaGoogleTasksSyncStatus.Syncing
        var anySynced = false
        var anyNeedsReconnect = false
        var anyError: Exception? = null

        try {
            // Pull Drive agenda.json (tasks, tombstones, and googleTaskMappings) before reconciling
            // with Google Tasks so another device's newly pushed tasks are never imported as duplicates.
            beforeSync()

            for ((emailKey, accountSpaces) in spacesByEmailKey) {
                val email = displayEmailByKey[emailKey] ?: emailKey
                try {
                    val fetched = syncAccount(email, accountSpaces)
                    if (fetched) {
                        needsReconnectEmailsFlow.value = needsReconnectEmailsFlow.value - emailKey
                        anySynced = true
                    } else {
                        needsReconnectEmailsFlow.value = needsReconnectEmailsFlow.value + emailKey
                        anyNeedsReconnect = true
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (offline: DriveException.Offline) {
                    throw offline
                } catch (e: Exception) {
                    anyError = e
                }
            }

            syncStateFlow.value = when {
                anyNeedsReconnect && !anySynced -> AgendaGoogleTasksSyncStatus.NeedsReconnect
                anyError != null && !anySynced -> AgendaGoogleTasksSyncStatus.Error(anyError.message ?: "Tasks sync error")
                anyNeedsReconnect -> AgendaGoogleTasksSyncStatus.NeedsReconnect
                else -> AgendaGoogleTasksSyncStatus.Synced(clock.now().toEpochMilliseconds())
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: DriveException.Offline) {
            syncStateFlow.value = AgendaGoogleTasksSyncStatus.Offline
        } catch (e: Exception) {
            syncStateFlow.value = AgendaGoogleTasksSyncStatus.Error(e.message ?: "Tasks sync error")
        }
    }

    fun clearNeedsReconnect(email: String) {
        needsReconnectEmailsFlow.value = needsReconnectEmailsFlow.value - email.lowercase()
    }

    suspend fun clearAccount(email: String) {
        agendaDao.deleteGoogleTaskSyncsForAccount(email)
        clearNeedsReconnect(email)
        if (needsReconnectEmailsFlow.value.isEmpty() && syncStateFlow.value is AgendaGoogleTasksSyncStatus.NeedsReconnect) {
            syncStateFlow.value = AgendaGoogleTasksSyncStatus.Idle
        }
    }

    private data class DesiredTaskSyncItem(
        val localKey: String,
        val spaceId: Long,
        val taskUuid: String,
        val subtaskId: String?,
        val title: String,
        val notes: String?,
        val dueIso: String?,
        val done: Boolean,
        val localUpdatedAt: Long,
    ) {
        fun toDraft() = GoogleTaskDraft(
            title = title,
            notes = notes,
            dueIso = dueIso,
            completed = done,
        )
    }

    private suspend fun syncAccount(
        email: String,
        spacesForAccount: List<SpaceEntity>,
    ): Boolean {
        val remoteTasks = try {
            api.listTasks(email, DEFAULT_TASK_LIST_ID)
        } catch (_: TasksScopeMissingException) {
            return false
        }

        val accountKey = email.lowercase()
        val now = clock.now().toEpochMilliseconds()
        val archiveCutoffMs = now - BOARD_DONE_ARCHIVE_AFTER_MS
        val remoteById = remoteTasks.associateBy { it.id }

        val allTasks = spacesForAccount.flatMap { agendaDao.allTasksForSpace(it.id) }
        val workingTasksByUuid = allTasks.associateBy { it.uuid }.toMutableMap()
        val mappingsByLocalKey = agendaDao.googleTaskSyncsForAccount(accountKey)
            .associateBy { it.localKey }
            .toMutableMap()
        var localChanged = false
        var mappingsChanged = false

        fun AgendaTaskEntity.hasRichNoteelusData(): Boolean =
            AgendaSubtaskCodec.decode(subtasksJson).isNotEmpty() ||
                linkedNoteUuid != null ||
                linkedAttachmentName != null ||
                linkedEventId != null ||
                linkedTaskUuid != null

        fun AgendaTaskEntity.isBareTask(): Boolean =
            !hasRichNoteelusData() && !priority

        fun hasLiveRemoteMapping(localKey: String): Boolean {
            val mapping = mappingsByLocalKey[localKey] ?: return false
            val remote = remoteById[mapping.googleTaskId] ?: return false
            return !remote.deleted && !remote.hidden
        }

        suspend fun softDeleteDuplicateTask(
            task: AgendaTaskEntity,
            preserveRemoteForPhase2: Boolean,
        ) {
            val deleted = task.copy(deletedAt = now, updatedAt = now)
            agendaDao.upsertTask(deleted)
            workingTasksByUuid[task.uuid] = deleted
            localChanged = true
            val localKey = "task:${task.uuid}"
            if (preserveRemoteForPhase2 && localKey in mappingsByLocalKey) {
                agendaDao.deleteGoogleTaskSync(accountKey, localKey)
                mappingsByLocalKey.remove(localKey)
                mappingsChanged = true
            }
        }

        // Phase 0a: If multiple local items share the same googleTaskId (e.g. merged from two devices),
        // keep the canonical winner and soft-delete any bare duplicate task instead of re-pushing it.
        val mappingsByRemoteId = mappingsByLocalKey.values.groupBy { it.googleTaskId }
        for ((_, sharedMappings) in mappingsByRemoteId) {
            if (sharedMappings.size <= 1) continue
            val ranked = sharedMappings.sortedWith(
                compareByDescending<AgendaGoogleTaskSyncEntity> { workingTasksByUuid[it.taskUuid]?.deletedAt == null }
                    .thenByDescending { it.subtaskId != null }
                    .thenByDescending { workingTasksByUuid[it.taskUuid]?.hasRichNoteelusData() == true }
                    .thenByDescending {
                        val t = workingTasksByUuid[it.taskUuid]
                        t != null && (t.done || AgendaBoardStatus.fromWire(t.boardStatus) != AgendaBoardStatus.TODO)
                    }
                    .thenBy { it.localKey }
            )
            val winner = ranked.first()
            for (loser in ranked.drop(1)) {
                agendaDao.deleteGoogleTaskSync(accountKey, loser.localKey)
                mappingsByLocalKey.remove(loser.localKey)
                mappingsChanged = true
                if (loser.subtaskId == null && loser.taskUuid != winner.taskUuid) {
                    val loserTask = workingTasksByUuid[loser.taskUuid]
                    if (loserTask != null && loserTask.deletedAt == null && loserTask.isBareTask()) {
                        val deleted = loserTask.copy(deletedAt = now, updatedAt = now)
                        agendaDao.upsertTask(deleted)
                        workingTasksByUuid[loserTask.uuid] = deleted
                        localChanged = true
                    }
                }
            }
        }

        // Phase 0b: Clean up bare top-level phantom tasks that mirror an existing active subtask.
        val activeSubtasksByNormTitle = linkedMapOf<String, MutableList<Pair<AgendaTaskEntity, String>>>()
        for (task in workingTasksByUuid.values) {
            if (task.deletedAt != null) continue
            for (sub in AgendaSubtaskCodec.decode(task.subtasksJson)) {
                val normSubTitle = sub.title.trim().lowercase()
                if (normSubTitle.isNotEmpty()) {
                    val subKey = "sub:${task.uuid}:${sub.id}"
                    activeSubtasksByNormTitle.getOrPut(normSubTitle) { mutableListOf() }.add(task to subKey)
                }
            }
        }
        for (task in workingTasksByUuid.values.toList()) {
            if (task.deletedAt != null || !task.isBareTask()) continue
            val normTitle = task.title.trim().lowercase()
            val matchingSubs = activeSubtasksByNormTitle[normTitle].orEmpty()
            if (matchingSubs.isEmpty()) continue
            val anyDatedSubNeedsMapping = matchingSubs.any { (parent, subKey) ->
                val subId = subKey.substringAfterLast(':')
                val sub = AgendaSubtaskCodec.decode(parent.subtasksJson).firstOrNull { it.id == subId }
                sub?.dueDateIso != null && !hasLiveRemoteMapping(subKey)
            }
            softDeleteDuplicateTask(task, preserveRemoteForPhase2 = anyDatedSubNeedsMapping)
        }

        // Phase 0c: Clean up bare local tasks that duplicate another active task with the same title
        // across this account's spaces (same due date or at least one undated; distinct dated tasks are kept).
        val activeByTitle = workingTasksByUuid.values
            .filter { it.deletedAt == null && it.title.isNotBlank() }
            .groupBy { it.title.trim().lowercase() }
        for ((_, group) in activeByTitle) {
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
                    softDeleteDuplicateTask(candidate, preserveRemoteForPhase2 = winnerNeedsRemote)
                } else {
                    survivors.add(candidate)
                }
            }
        }

        // Phase 0d: Clean up bare local clones resurrected from a remote Google Task older than
        // a local tombstone for the same title (e.g. deleted on Desktop before Android synced Drive).
        val latestTombstoneByTitle = linkedMapOf<String, Long>()
        for (task in workingTasksByUuid.values) {
            val deletedAt = task.deletedAt ?: continue
            val normTitle = task.title.trim().lowercase()
            if (normTitle.isEmpty()) continue
            val prev = latestTombstoneByTitle[normTitle]
            if (prev == null || deletedAt > prev) {
                latestTombstoneByTitle[normTitle] = deletedAt
            }
        }
        for (task in workingTasksByUuid.values.toList()) {
            if (task.deletedAt != null || !task.isBareTask()) continue
            val normTitle = task.title.trim().lowercase()
            val tombstoneDeletedAt = latestTombstoneByTitle[normTitle] ?: continue
            val mapping = mappingsByLocalKey["task:${task.uuid}"]
            val remoteUpdatedMs = mapping?.let { m ->
                remoteById[m.googleTaskId]?.updatedMs
                    ?.takeIf { it > 0L }
                    ?: m.lastSyncedRemoteUpdatedAt
            } ?: 0L
            val isStaleLocal = task.updatedAt in 1L..tombstoneDeletedAt
            val isStaleRemote = remoteUpdatedMs in 1L..tombstoneDeletedAt
            if (isStaleLocal || isStaleRemote) {
                softDeleteDuplicateTask(task, preserveRemoteForPhase2 = false)
            }
        }

        val existingMappings = mappingsByLocalKey.values.toList()
        val mappedLocalKeys = existingMappings.mapTo(HashSet(existingMappings.size)) { it.localKey }

        val desiredByLocalKey = linkedMapOf<String, DesiredTaskSyncItem>()
        val allActiveSubtaskTitles = HashSet<String>()
        for (task in workingTasksByUuid.values) {
            if (task.deletedAt != null) continue
            val isTaskDone = task.done || AgendaBoardStatus.fromWire(task.boardStatus) == AgendaBoardStatus.DONE
            val doneAt = task.completedAt ?: task.updatedAt
            val isArchived = isTaskDone && doneAt > 0L && doneAt < archiveCutoffMs

            val topKey = "task:${task.uuid}"
            if (!isArchived || topKey in mappedLocalKeys) {
                desiredByLocalKey[topKey] = DesiredTaskSyncItem(
                    localKey = topKey,
                    spaceId = task.spaceId,
                    taskUuid = task.uuid,
                    subtaskId = null,
                    title = task.title,
                    notes = null,
                    dueIso = task.dueDateIso ?: task.dateIso,
                    done = isTaskDone,
                    localUpdatedAt = task.updatedAt,
                )
            }

            val subtasks = AgendaSubtaskCodec.decode(task.subtasksJson)
            for (sub in subtasks) {
                val normSubTitle = sub.title.trim().lowercase()
                if (normSubTitle.isNotEmpty()) allActiveSubtaskTitles += normSubTitle
                val subDueIso = sub.dueDateIso ?: continue
                val subKey = "sub:${task.uuid}:${sub.id}"
                if (!isArchived || subKey in mappedLocalKeys) {
                    desiredByLocalKey[subKey] = DesiredTaskSyncItem(
                        localKey = subKey,
                        spaceId = task.spaceId,
                        taskUuid = task.uuid,
                        subtaskId = sub.id,
                        title = sub.title,
                        notes = task.title.takeIf { it.isNotBlank() },
                        dueIso = subDueIso,
                        done = sub.done,
                        localUpdatedAt = task.updatedAt,
                    )
                }
            }
        }

        val activeMappedRemoteIds = existingMappings.asSequence()
            .filter { m ->
                m.localKey in desiredByLocalKey &&
                    remoteById[m.googleTaskId]?.let { !it.deleted && !it.hidden } == true
            }
            .map { it.googleTaskId }
            .toHashSet()

        data class HandledEntry(
            val item: DesiredTaskSyncItem,
            val mapping: AgendaGoogleTaskSyncEntity,
        )

        val handledLocalKeys = HashSet<String>()
        val handledRemoteIds = HashSet<String>()
        val handledBySignature = linkedMapOf<Pair<String, String?>, HandledEntry>()
        val handledSubtasksByTitleAndParent = linkedMapOf<Pair<String, String>, HandledEntry>()
        val handledByTitle = linkedMapOf<String, MutableList<HandledEntry>>()

        fun recordHandledItem(
            title: String,
            dueIso: String?,
            notes: String?,
            item: DesiredTaskSyncItem,
            mapping: AgendaGoogleTaskSyncEntity,
        ) {
            val normTitle = title.trim().lowercase()
            if (normTitle.isEmpty()) return
            val entry = HandledEntry(item, mapping)
            val sigKey = normTitle to dueIso
            val existingSig = handledBySignature[sigKey]
            if (existingSig == null || existingSig.item.localKey == item.localKey) {
                handledBySignature[sigKey] = entry
            }
            val titleList = handledByTitle.getOrPut(normTitle) { mutableListOf() }
            val existingIdx = titleList.indexOfFirst { it.item.localKey == item.localKey }
            if (existingIdx >= 0) {
                titleList[existingIdx] = entry
            } else {
                titleList.add(entry)
            }
            val normNotes = notes?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            if (item.subtaskId != null && normNotes != null) {
                val subKey = normTitle to normNotes
                val existingSub = handledSubtasksByTitleAndParent[subKey]
                if (existingSub == null || existingSub.item.localKey == item.localKey) {
                    handledSubtasksByTitleAndParent[subKey] = entry
                }
            }
        }

        fun findSurvivingRemoteFor(desired: DesiredTaskSyncItem): GoogleTaskItem? {
            val desiredTitleNorm = desired.title.trim().lowercase()
            if (desiredTitleNorm.isEmpty()) return null
            val desiredNotesNorm = desired.notes?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            val candidates = remoteTasks.filter { r ->
                !r.deleted && !r.hidden && r.parent == null &&
                    r.id !in handledRemoteIds && r.id !in activeMappedRemoteIds &&
                    r.title.trim().lowercase() == desiredTitleNorm
            }
            if (candidates.isEmpty()) return null
            val exactDue = candidates.filter { it.dueIso == desired.dueIso }
            if (exactDue.isNotEmpty()) {
                return exactDue.filter { it.notes?.trim()?.lowercase()?.takeIf { n -> n.isNotEmpty() } == desiredNotesNorm }
                    .minByOrNull { it.id }
                    ?: exactDue.minByOrNull { it.id }
            }
            if (desired.subtaskId != null && desiredNotesNorm != null) {
                return candidates.filter { it.notes?.trim()?.lowercase()?.takeIf { n -> n.isNotEmpty() } == desiredNotesNorm }
                    .minByOrNull { it.id }
            }
            return null
        }

        // Phase 1: Reconcile existing mappings (prioritizing active desired items & subtasks on duplicate googleTaskId)
        val orderedMappings = existingMappings.sortedWith(
            compareByDescending<AgendaGoogleTaskSyncEntity> { it.localKey in desiredByLocalKey }
                .thenByDescending { it.subtaskId != null }
                .thenByDescending { maxOf(it.lastSyncedRemoteUpdatedAt, it.lastSyncedLocalUpdatedAt) }
        )
        val seenMappingRemoteIds = HashSet<String>()
        for (mapping in orderedMappings) {
            if (!seenMappingRemoteIds.add(mapping.googleTaskId)) {
                agendaDao.deleteGoogleTaskSync(accountKey, mapping.localKey)
                mappingsChanged = true
                continue
            }
            handledLocalKeys += mapping.localKey
            handledRemoteIds += mapping.googleTaskId
            val desired = desiredByLocalKey[mapping.localKey]
            val remote = remoteById[mapping.googleTaskId]

            if (desired == null) {
                if (remote != null && !remote.deleted) {
                    api.deleteTask(email, mapping.googleTaskId, mapping.taskListId)
                }
                agendaDao.deleteGoogleTaskSync(accountKey, mapping.localKey)
                mappingsChanged = true
                continue
            }

            if (remote == null || remote.deleted) {
                // If another active remote copy exists (e.g. concurrent deduplication), rebind instead of deleting locally.
                val surviving = findSurvivingRemoteFor(desired)
                if (surviving != null) {
                    handledRemoteIds += surviving.id
                    val finalRemote = if (
                        surviving.title != desired.title ||
                        surviving.completed != desired.done ||
                        surviving.notes != desired.notes ||
                        surviving.dueIso != desired.dueIso
                    ) {
                        api.patchTask(email, surviving.id, desired.toDraft(), mapping.taskListId)
                    } else {
                        surviving
                    }
                    val rebound = mapping.copy(
                        accountEmail = accountKey,
                        googleTaskId = surviving.id,
                        lastSyncedTitle = desired.title,
                        lastSyncedDueIso = desired.dueIso,
                        lastSyncedDone = desired.done,
                        lastSyncedLocalUpdatedAt = desired.localUpdatedAt,
                        lastSyncedRemoteUpdatedAt = maxOf(finalRemote.updatedMs, surviving.updatedMs),
                    )
                    agendaDao.upsertGoogleTaskSync(rebound)
                    mappingsChanged = true
                    recordHandledItem(desired.title, desired.dueIso, desired.notes, desired, rebound)
                    continue
                }

                val parent = workingTasksByUuid[mapping.taskUuid]
                if (parent != null && parent.deletedAt == null) {
                    if (mapping.subtaskId == null) {
                        val hasRichNoteelusData = AgendaSubtaskCodec.decode(parent.subtasksJson).isNotEmpty() ||
                            parent.linkedNoteUuid != null ||
                            parent.linkedAttachmentName != null ||
                            parent.linkedEventId != null ||
                            parent.linkedTaskUuid != null
                        if (!hasRichNoteelusData) {
                            val deleted = parent.copy(deletedAt = now, updatedAt = now)
                            agendaDao.upsertTask(deleted)
                            workingTasksByUuid[parent.uuid] = deleted
                            localChanged = true
                        }
                    } else {
                        val subtasks = AgendaSubtaskCodec.decode(parent.subtasksJson)
                        if (subtasks.any { it.id == mapping.subtaskId && it.dueDateIso != null }) {
                            val updatedSubtasks = subtasks.map { st ->
                                if (st.id == mapping.subtaskId) st.copy(dueDateIso = null) else st
                            }
                            val updatedParent = parent.copy(
                                subtasksJson = AgendaSubtaskCodec.encode(updatedSubtasks),
                                updatedAt = now,
                            )
                            agendaDao.upsertTask(updatedParent)
                            workingTasksByUuid[parent.uuid] = updatedParent
                            localChanged = true
                        }
                    }
                }
                agendaDao.deleteGoogleTaskSync(accountKey, mapping.localKey)
                mappingsChanged = true
                continue
            }

            val localDirty = desired.title != mapping.lastSyncedTitle ||
                desired.dueIso != mapping.lastSyncedDueIso ||
                desired.done != mapping.lastSyncedDone
            val remoteDirty = (remote.updatedMs > mapping.lastSyncedRemoteUpdatedAt) && (
                remote.title != mapping.lastSyncedTitle ||
                    remote.dueIso != mapping.lastSyncedDueIso ||
                    remote.completed != mapping.lastSyncedDone
                )

            if (localDirty && (!remoteDirty || desired.localUpdatedAt >= remote.updatedMs)) {
                val patched = api.patchTask(email, mapping.googleTaskId, desired.toDraft(), mapping.taskListId)
                val updatedMapping = mapping.copy(
                    accountEmail = accountKey,
                    lastSyncedTitle = desired.title,
                    lastSyncedDueIso = desired.dueIso,
                    lastSyncedDone = desired.done,
                    lastSyncedLocalUpdatedAt = desired.localUpdatedAt,
                    lastSyncedRemoteUpdatedAt = maxOf(patched.updatedMs, remote.updatedMs),
                )
                agendaDao.upsertGoogleTaskSync(updatedMapping)
                mappingsChanged = true
                recordHandledItem(desired.title, desired.dueIso, desired.notes, desired, updatedMapping)
            } else if (remoteDirty) {
                val parent = workingTasksByUuid[mapping.taskUuid]
                val nextLocalUpdatedAt = maxOf(now, remote.updatedMs)
                if (parent != null && parent.deletedAt == null) {
                    if (mapping.subtaskId == null) {
                        val cleanTitle = remote.title.trim().ifBlank { parent.title }
                        val nextStatus = when {
                            remote.completed -> AgendaBoardStatus.DONE.wire
                            AgendaBoardStatus.fromWire(parent.boardStatus) == AgendaBoardStatus.DONE -> AgendaBoardStatus.TODO.wire
                            parent.boardStatus == null && remote.dueIso == null -> AgendaBoardStatus.TODO.wire
                            else -> parent.boardStatus
                        }
                        val nextDateIso = if (parent.dateIso != null && nextStatus == null) remote.dueIso else null
                        val nextDueDateIso = if (nextStatus != null) remote.dueIso else parent.dueDateIso
                        val nextCompletedAt = if (remote.completed) {
                            parent.completedAt ?: remote.updatedMs.takeIf { it > 0L } ?: nextLocalUpdatedAt
                        } else {
                            null
                        }
                        val updatedParent = parent.copy(
                            title = cleanTitle,
                            done = remote.completed,
                            boardStatus = nextStatus,
                            dateIso = nextDateIso,
                            dueDateIso = nextDueDateIso,
                            completedAt = nextCompletedAt,
                            updatedAt = nextLocalUpdatedAt,
                        )
                        agendaDao.upsertTask(updatedParent)
                        workingTasksByUuid[parent.uuid] = updatedParent
                        localChanged = true
                    } else {
                        val subtasks = AgendaSubtaskCodec.decode(parent.subtasksJson)
                        var foundSub = false
                        val updatedSubtasks = subtasks.map { st ->
                            if (st.id == mapping.subtaskId) {
                                foundSub = true
                                val cleanTitle = remote.title.trim().ifBlank { st.title }
                                st.copy(
                                    title = cleanTitle,
                                    done = remote.completed,
                                    dueDateIso = remote.dueIso,
                                )
                            } else {
                                st
                            }
                        }
                        if (foundSub) {
                            val updatedParent = parent.copy(
                                subtasksJson = AgendaSubtaskCodec.encode(updatedSubtasks),
                                updatedAt = nextLocalUpdatedAt,
                            )
                            agendaDao.upsertTask(updatedParent)
                            workingTasksByUuid[parent.uuid] = updatedParent
                            localChanged = true
                        }
                    }
                }
                val updatedMapping = mapping.copy(
                    accountEmail = accountKey,
                    lastSyncedTitle = remote.title,
                    lastSyncedDueIso = remote.dueIso,
                    lastSyncedDone = remote.completed,
                    lastSyncedLocalUpdatedAt = nextLocalUpdatedAt,
                    lastSyncedRemoteUpdatedAt = remote.updatedMs,
                )
                agendaDao.upsertGoogleTaskSync(updatedMapping)
                mappingsChanged = true
                recordHandledItem(remote.title, remote.dueIso, desired.notes, desired, updatedMapping)
            } else {
                recordHandledItem(desired.title, desired.dueIso, desired.notes, desired, mapping)
            }
        }

        // Phase 2: Match, deduplicate (canonical smallest ID wins), or import unmapped remote tasks
        val defaultSpaceId = (
            spacesForAccount.firstOrNull { it.driveAccountEmail.isNullOrBlank() }
                ?: spacesForAccount.first()
            ).id

        val latestTombstoneDeletedAtByTitle = linkedMapOf<String, Long>()
        for (task in workingTasksByUuid.values) {
            val deletedAt = task.deletedAt ?: continue
            val normTitle = task.title.trim().lowercase()
            if (normTitle.isEmpty()) continue
            val prev = latestTombstoneDeletedAtByTitle[normTitle]
            if (prev == null || deletedAt > prev) {
                latestTombstoneDeletedAtByTitle[normTitle] = deletedAt
            }
        }

        val unmappedDesiredBySignature = linkedMapOf<Pair<String, String?>, MutableList<DesiredTaskSyncItem>>()
        val unmappedSubtasksByTitleAndParent = linkedMapOf<Pair<String, String>, MutableList<DesiredTaskSyncItem>>()
        val unmappedDesiredByTitle = linkedMapOf<String, MutableList<DesiredTaskSyncItem>>()
        for (desired in desiredByLocalKey.values) {
            if (desired.localKey in handledLocalKeys) continue
            val normTitle = desired.title.trim().lowercase()
            if (normTitle.isEmpty()) continue
            val sig = normTitle to desired.dueIso
            unmappedDesiredBySignature.getOrPut(sig) { mutableListOf() }.add(desired)
            unmappedDesiredByTitle.getOrPut(normTitle) { mutableListOf() }.add(desired)
            val normNotes = desired.notes?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            if (desired.subtaskId != null && normNotes != null) {
                unmappedSubtasksByTitleAndParent.getOrPut(normTitle to normNotes) { mutableListOf() }.add(desired)
            }
        }

        for (remote in remoteTasks.sortedBy { it.id }) {
            if (remote.id in handledRemoteIds) continue
            if (remote.deleted || remote.hidden || remote.parent != null || remote.title.isBlank()) continue
            if (remote.completed && remote.updatedMs > 0L && (now - remote.updatedMs) > IMPORT_COMPLETED_RETENTION_MS) {
                continue
            }

            val normTitle = remote.title.trim().lowercase()
            val normNotes = remote.notes?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            val sig = normTitle to remote.dueIso
            val matched = unmappedDesiredBySignature[sig]?.firstOrNull { it.localKey !in handledLocalKeys }
                ?: normNotes?.let { pn ->
                    unmappedSubtasksByTitleAndParent[normTitle to pn]?.firstOrNull { it.localKey !in handledLocalKeys }
                }
                ?: unmappedDesiredByTitle[normTitle]?.firstOrNull { item ->
                    item.localKey !in handledLocalKeys && (
                        item.subtaskId != null ||
                            item.dueIso == remote.dueIso ||
                            item.dueIso == null ||
                            remote.dueIso == null
                        )
                }
            if (matched != null) {
                handledLocalKeys += matched.localKey
                handledRemoteIds += remote.id
                val finalRemote = if (
                    remote.completed != matched.done ||
                    remote.notes != matched.notes ||
                    remote.dueIso != matched.dueIso
                ) {
                    api.patchTask(email, remote.id, matched.toDraft(), DEFAULT_TASK_LIST_ID)
                } else {
                    remote
                }
                val newMapping = AgendaGoogleTaskSyncEntity(
                    accountEmail = accountKey,
                    localKey = matched.localKey,
                    spaceId = matched.spaceId,
                    taskUuid = matched.taskUuid,
                    subtaskId = matched.subtaskId,
                    taskListId = DEFAULT_TASK_LIST_ID,
                    googleTaskId = remote.id,
                    lastSyncedTitle = matched.title,
                    lastSyncedDueIso = matched.dueIso,
                    lastSyncedDone = matched.done,
                    lastSyncedLocalUpdatedAt = matched.localUpdatedAt,
                    lastSyncedRemoteUpdatedAt = maxOf(finalRemote.updatedMs, remote.updatedMs),
                )
                agendaDao.upsertGoogleTaskSync(newMapping)
                mappingsChanged = true
                recordHandledItem(matched.title, matched.dueIso, matched.notes, matched, newMapping)
                continue
            }

            // Deduplicate remote Google Tasks that mirror an already-handled local task or subtask.
            // Canonical smallest googleTaskId always survives so concurrent devices converge on the same ID.
            val existingEntry = handledBySignature[sig]?.takeIf { entry ->
                normNotes == null || normNotes == entry.item.notes?.trim()?.lowercase()
            } ?: normNotes?.let { pn -> handledSubtasksByTitleAndParent[normTitle to pn] }
                ?: handledByTitle[normTitle]?.firstOrNull { entry ->
                    entry.item.subtaskId != null ||
                        entry.item.dueIso == remote.dueIso ||
                        entry.item.dueIso == null ||
                        remote.dueIso == null
                }

            if (existingEntry != null) {
                val currentRemoteId = existingEntry.mapping.googleTaskId
                if (remote.id < currentRemoteId) {
                    val item = existingEntry.item
                    val finalRemote = if (
                        remote.title != item.title ||
                        remote.completed != item.done ||
                        remote.notes != item.notes ||
                        remote.dueIso != item.dueIso
                    ) {
                        api.patchTask(email, remote.id, item.toDraft(), existingEntry.mapping.taskListId)
                    } else {
                        remote
                    }
                    val rebound = existingEntry.mapping.copy(
                        accountEmail = accountKey,
                        googleTaskId = remote.id,
                        lastSyncedTitle = item.title,
                        lastSyncedDueIso = item.dueIso,
                        lastSyncedDone = item.done,
                        lastSyncedLocalUpdatedAt = item.localUpdatedAt,
                        lastSyncedRemoteUpdatedAt = maxOf(finalRemote.updatedMs, remote.updatedMs),
                    )
                    agendaDao.upsertGoogleTaskSync(rebound)
                    api.deleteTask(email, currentRemoteId, existingEntry.mapping.taskListId)
                    recordHandledItem(item.title, item.dueIso, item.notes, item, rebound)
                    mappingsChanged = true
                } else {
                    api.deleteTask(email, remote.id, DEFAULT_TASK_LIST_ID)
                }
                handledRemoteIds += remote.id
                continue
            }

            // Never import an orphan remote copy of an undated local subtask as a top-level task.
            if (normTitle in allActiveSubtaskTitles) {
                api.deleteTask(email, remote.id, DEFAULT_TASK_LIST_ID)
                handledRemoteIds += remote.id
                continue
            }

            // Never resurrect a task that was already deleted in Noteelus after this Google Task's last edit.
            val tombstoneDeletedAt = latestTombstoneDeletedAtByTitle[normTitle]
            if (tombstoneDeletedAt != null && (remote.updatedMs == 0L || remote.updatedMs <= tombstoneDeletedAt)) {
                api.deleteTask(email, remote.id, DEFAULT_TASK_LIST_ID)
                handledRemoteIds += remote.id
                continue
            }

            val newUuid = Uuid.random().toString()
            val cleanTitle = remote.title.trim()
            val pos = agendaDao.nextTaskPosition(defaultSpaceId)
            val newTask = AgendaTaskEntity(
                uuid = newUuid,
                spaceId = defaultSpaceId,
                title = cleanTitle,
                done = remote.completed,
                position = pos,
                updatedAt = now,
                boardStatus = if (remote.completed) AgendaBoardStatus.DONE.wire else AgendaBoardStatus.TODO.wire,
                dueDateIso = remote.dueIso,
                completedAt = if (remote.completed) remote.updatedMs.takeIf { it > 0L } ?: now else null,
            )
            agendaDao.upsertTask(newTask)
            workingTasksByUuid[newUuid] = newTask
            val importedItem = DesiredTaskSyncItem(
                localKey = "task:$newUuid",
                spaceId = defaultSpaceId,
                taskUuid = newUuid,
                subtaskId = null,
                title = cleanTitle,
                notes = remote.notes?.trim()?.takeIf { it.isNotEmpty() },
                dueIso = remote.dueIso,
                done = remote.completed,
                localUpdatedAt = now,
            )
            val importedMapping = AgendaGoogleTaskSyncEntity(
                accountEmail = accountKey,
                localKey = importedItem.localKey,
                spaceId = defaultSpaceId,
                taskUuid = newUuid,
                subtaskId = null,
                taskListId = DEFAULT_TASK_LIST_ID,
                googleTaskId = remote.id,
                lastSyncedTitle = cleanTitle,
                lastSyncedDueIso = remote.dueIso,
                lastSyncedDone = remote.completed,
                lastSyncedLocalUpdatedAt = now,
                lastSyncedRemoteUpdatedAt = remote.updatedMs,
            )
            agendaDao.upsertGoogleTaskSync(importedMapping)
            handledLocalKeys += importedItem.localKey
            handledRemoteIds += remote.id
            recordHandledItem(cleanTitle, remote.dueIso, importedItem.notes, importedItem, importedMapping)
            localChanged = true
            mappingsChanged = true
        }

        // Phase 3: Push unmapped desired local items
        for (desired in desiredByLocalKey.values) {
            if (desired.localKey in handledLocalKeys) continue
            if (desired.title.isBlank()) continue
            val created = api.insertTask(email, desired.toDraft(), DEFAULT_TASK_LIST_ID)
            val createdMapping = AgendaGoogleTaskSyncEntity(
                accountEmail = accountKey,
                localKey = desired.localKey,
                spaceId = desired.spaceId,
                taskUuid = desired.taskUuid,
                subtaskId = desired.subtaskId,
                taskListId = DEFAULT_TASK_LIST_ID,
                googleTaskId = created.id,
                lastSyncedTitle = desired.title,
                lastSyncedDueIso = desired.dueIso,
                lastSyncedDone = desired.done,
                lastSyncedLocalUpdatedAt = desired.localUpdatedAt,
                lastSyncedRemoteUpdatedAt = created.updatedMs,
            )
            agendaDao.upsertGoogleTaskSync(createdMapping)
            handledLocalKeys += desired.localKey
            recordHandledItem(desired.title, desired.dueIso, desired.notes, desired, createdMapping)
            mappingsChanged = true
        }

        if (localChanged) {
            onLocalUpdated()
        } else if (mappingsChanged) {
            onMappingsChanged()
        }
        return true
    }
}
