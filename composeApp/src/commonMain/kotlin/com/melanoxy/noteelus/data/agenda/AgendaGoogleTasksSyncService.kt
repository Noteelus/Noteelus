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
    private val onLocalUpdated: () -> Unit = {},
    private val onMappingsChanged: () -> Unit = {},
    private val debounceMillis: Long = 1_500L,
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
        val existingMappings = agendaDao.googleTaskSyncsForAccount(accountKey)
        val mappedLocalKeys = existingMappings.mapTo(HashSet(existingMappings.size)) { it.localKey }

        val allTasks = spacesForAccount.flatMap { agendaDao.allTasksForSpace(it.id) }
        val workingTasksByUuid = allTasks.associateBy { it.uuid }.toMutableMap()
        var localChanged = false
        var mappingsChanged = false

        // Phase 0: Heal phantom standalone top-level tasks previously imported from duplicate Google Tasks of a subtask
        val remoteActiveCountBySig = HashMap<Pair<String, String?>, Int>()
        for (remote in remoteTasks) {
            if (remote.deleted || remote.hidden || remote.parent != null || remote.title.isBlank()) continue
            val sig = remote.title.trim().lowercase() to remote.dueIso
            remoteActiveCountBySig[sig] = (remoteActiveCountBySig[sig] ?: 0) + 1
        }
        val activeSubtaskKeys = HashSet<Triple<Long, String, String>>()
        for (task in workingTasksByUuid.values) {
            if (task.deletedAt != null || task.done || AgendaBoardStatus.fromWire(task.boardStatus) == AgendaBoardStatus.DONE) continue
            for (sub in AgendaSubtaskCodec.decode(task.subtasksJson)) {
                val due = sub.dueDateIso?.takeIf { it.isNotBlank() } ?: continue
                val titleNorm = sub.title.trim().lowercase()
                if (!sub.done && titleNorm.isNotEmpty()) {
                    activeSubtaskKeys += Triple(task.spaceId, titleNorm, due)
                }
            }
        }
        if (activeSubtaskKeys.isNotEmpty()) {
            for (task in workingTasksByUuid.values.toList()) {
                if (task.deletedAt != null || task.done || task.priority) continue
                if (AgendaBoardStatus.fromWire(task.boardStatus) == AgendaBoardStatus.DONE) continue
                val due = task.dueDateIso?.takeIf { it.isNotBlank() } ?: task.dateIso?.takeIf { it.isNotBlank() } ?: continue
                val titleNorm = task.title.trim().lowercase()
                if (titleNorm.isEmpty()) continue
                if (Triple(task.spaceId, titleNorm, due) !in activeSubtaskKeys) continue
                val isBareTask = AgendaSubtaskCodec.decode(task.subtasksJson).isEmpty() &&
                    task.linkedNoteUuid == null &&
                    task.linkedAttachmentName == null &&
                    task.linkedEventId == null &&
                    task.linkedTaskUuid == null
                if (!isBareTask) continue
                val isGoogleTasksArtifact = "task:${task.uuid}" in mappedLocalKeys ||
                    (remoteActiveCountBySig[titleNorm to due] ?: 0) >= 2
                if (!isGoogleTasksArtifact) continue
                val deleted = task.copy(deletedAt = now, updatedAt = now)
                agendaDao.upsertTask(deleted)
                workingTasksByUuid[task.uuid] = deleted
                localChanged = true
            }
        }

        val desiredByLocalKey = linkedMapOf<String, DesiredTaskSyncItem>()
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

        val remoteById = remoteTasks.associateBy { it.id }
        val handledLocalKeys = HashSet<String>()
        val handledRemoteIds = HashSet<String>()
        val handledBySignature = linkedMapOf<Pair<String, String?>, DesiredTaskSyncItem>()
        val handledSubtasksByTitleAndParent = linkedMapOf<Pair<String, String>, DesiredTaskSyncItem>()

        fun recordHandledItem(title: String, dueIso: String?, notes: String?, item: DesiredTaskSyncItem) {
            val normTitle = title.trim().lowercase()
            if (normTitle.isEmpty()) return
            handledBySignature.putIfAbsent(normTitle to dueIso, item)
            val normNotes = notes?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            if (item.subtaskId != null && normNotes != null) {
                handledSubtasksByTitleAndParent.putIfAbsent(normTitle to normNotes, item)
            }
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
                val parent = workingTasksByUuid[mapping.taskUuid]
                if (parent != null && parent.deletedAt == null) {
                    if (mapping.subtaskId == null) {
                        val deleted = parent.copy(deletedAt = now, updatedAt = now)
                        agendaDao.upsertTask(deleted)
                        workingTasksByUuid[parent.uuid] = deleted
                        localChanged = true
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

            if (mapping.accountEmail != accountKey) {
                agendaDao.deleteGoogleTaskSync(mapping.accountEmail, mapping.localKey)
                mappingsChanged = true
            }

            if (localDirty && (!remoteDirty || desired.localUpdatedAt >= remote.updatedMs)) {
                val patched = api.patchTask(email, mapping.googleTaskId, desired.toDraft(), mapping.taskListId)
                agendaDao.upsertGoogleTaskSync(
                    mapping.copy(
                        accountEmail = accountKey,
                        lastSyncedTitle = desired.title,
                        lastSyncedDueIso = desired.dueIso,
                        lastSyncedDone = desired.done,
                        lastSyncedLocalUpdatedAt = desired.localUpdatedAt,
                        lastSyncedRemoteUpdatedAt = maxOf(patched.updatedMs, remote.updatedMs),
                    )
                )
                mappingsChanged = true
                recordHandledItem(desired.title, desired.dueIso, desired.notes, desired)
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
                agendaDao.upsertGoogleTaskSync(
                    mapping.copy(
                        accountEmail = accountKey,
                        lastSyncedTitle = remote.title,
                        lastSyncedDueIso = remote.dueIso,
                        lastSyncedDone = remote.completed,
                        lastSyncedLocalUpdatedAt = nextLocalUpdatedAt,
                        lastSyncedRemoteUpdatedAt = remote.updatedMs,
                    )
                )
                mappingsChanged = true
                recordHandledItem(remote.title, remote.dueIso, desired.notes, desired)
            } else {
                if (mapping.accountEmail != accountKey) {
                    agendaDao.upsertGoogleTaskSync(mapping.copy(accountEmail = accountKey))
                }
                recordHandledItem(desired.title, desired.dueIso, desired.notes, desired)
            }
        }

        // Phase 2: Match, deduplicate, or import unmapped remote tasks
        val defaultSpaceId = (
            spacesForAccount.firstOrNull { it.driveAccountEmail.isNullOrBlank() }
                ?: spacesForAccount.first()
            ).id

        val unmappedDesiredBySignature = linkedMapOf<Pair<String, String?>, MutableList<DesiredTaskSyncItem>>()
        val unmappedSubtasksByTitleAndParent = linkedMapOf<Pair<String, String>, MutableList<DesiredTaskSyncItem>>()
        for (desired in desiredByLocalKey.values) {
            if (desired.localKey in handledLocalKeys) continue
            val normTitle = desired.title.trim().lowercase()
            val sig = normTitle to desired.dueIso
            unmappedDesiredBySignature.getOrPut(sig) { mutableListOf() }.add(desired)
            val normNotes = desired.notes?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            if (desired.subtaskId != null && normNotes != null) {
                unmappedSubtasksByTitleAndParent.getOrPut(normTitle to normNotes) { mutableListOf() }.add(desired)
            }
        }

        for (remote in remoteTasks) {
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
                agendaDao.upsertGoogleTaskSync(
                    AgendaGoogleTaskSyncEntity(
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
                )
                mappingsChanged = true
                recordHandledItem(matched.title, matched.dueIso, matched.notes, matched)
                continue
            }

            // Deduplicate remote Google Tasks that mirror an already-handled local task or subtask
            // (e.g., concurrent Mac + Android sync or stale subtask duplicate) instead of re-importing as a duplicate.
            val existingHandled = handledBySignature[sig]
            val isDuplicateOfHandled = existingHandled != null &&
                (normNotes == null || normNotes == existingHandled.notes?.trim()?.lowercase())
            val isDriftedSubtaskDuplicate = normNotes != null &&
                (normTitle to normNotes) in handledSubtasksByTitleAndParent
            if (isDuplicateOfHandled || isDriftedSubtaskDuplicate) {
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
            agendaDao.upsertGoogleTaskSync(
                AgendaGoogleTaskSyncEntity(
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
            )
            handledLocalKeys += importedItem.localKey
            handledRemoteIds += remote.id
            recordHandledItem(cleanTitle, remote.dueIso, importedItem.notes, importedItem)
            localChanged = true
            mappingsChanged = true
        }

        // Phase 3: Push unmapped desired local items
        for (desired in desiredByLocalKey.values) {
            if (desired.localKey in handledLocalKeys) continue
            if (desired.title.isBlank()) continue
            val created = api.insertTask(email, desired.toDraft(), DEFAULT_TASK_LIST_ID)
            agendaDao.upsertGoogleTaskSync(
                AgendaGoogleTaskSyncEntity(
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
            )
            handledLocalKeys += desired.localKey
            recordHandledItem(desired.title, desired.dueIso, desired.notes, desired)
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
