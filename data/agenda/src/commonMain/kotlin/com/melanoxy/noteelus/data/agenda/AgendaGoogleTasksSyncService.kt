package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.drive.DriveException
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.database.dao.AgendaDao
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaGoogleTaskSyncEntity
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaSubtaskCodec
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaTaskEntity
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.database.entities.space.isLanSpace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.uuid.Uuid

private const val DEFAULT_TASK_LIST_ID = "@default"
private const val IMPORT_COMPLETED_RETENTION_MS = 30L * 24 * 60 * 60 * 1000L
private const val NOTEELUS_TAG_PREFIX = "[noteelus:"
private const val NOTEELUS_TAG_SUFFIX = "]"

sealed interface AgendaGoogleTasksSyncStatus {
    data object Idle : AgendaGoogleTasksSyncStatus
    data object Syncing : AgendaGoogleTasksSyncStatus
    data class Synced(val atEpochMs: Long) : AgendaGoogleTasksSyncStatus
    data object NeedsReconnect : AgendaGoogleTasksSyncStatus
    data object Offline : AgendaGoogleTasksSyncStatus
    data class Error(val message: String) : AgendaGoogleTasksSyncStatus
}

data class AgendaGoogleTasksSyncOutcome(
    val localChanged: Boolean = false,
    val mappingsChanged: Boolean = false,
)

internal fun extractNoteelusLocalKey(notes: String?): String? {
    if (notes.isNullOrBlank()) return null
    for (rawLine in notes.lineSequence()) {
        val line = rawLine.trim()
        if (line.startsWith(NOTEELUS_TAG_PREFIX) && line.endsWith(NOTEELUS_TAG_SUFFIX)) {
            val key = line.substring(NOTEELUS_TAG_PREFIX.length, line.length - NOTEELUS_TAG_SUFFIX.length).trim()
            if (key.startsWith("task:") || key.startsWith("sub:")) return key
        }
    }
    return null
}

internal fun extractTaskUuidFromLocalKey(localKey: String): String? = when {
    localKey.startsWith("task:") -> localKey.removePrefix("task:").takeIf { it.isNotBlank() }
    localKey.startsWith("sub:") -> localKey.removePrefix("sub:").substringBefore(':').takeIf { it.isNotBlank() }
    else -> null
}

internal fun formatNoteelusGoogleTaskNotes(
    localKey: String,
    parentTitle: String? = null,
    existingNotes: String? = null,
): String {
    val tag = "$NOTEELUS_TAG_PREFIX$localKey$NOTEELUS_TAG_SUFFIX"
    val cleanParent = parentTitle?.trim()?.takeIf { it.isNotEmpty() }
    if (cleanParent != null) {
        return "$cleanParent\n$tag"
    }
    val preservedUserLines = existingNotes
        ?.lineSequence()
        ?.filterNot { line ->
            val t = line.trim()
            t.startsWith(NOTEELUS_TAG_PREFIX) && t.endsWith(NOTEELUS_TAG_SUFFIX)
        }
        ?.joinToString("\n")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
    return if (preservedUserLines != null) "$preservedUserLines\n$tag" else tag
}

private fun AgendaTaskEntity.hasRichNoteelusData(): Boolean =
    AgendaSubtaskCodec.decode(subtasksJson).isNotEmpty() ||
        linkedNoteUuid != null ||
        linkedAttachmentName != null ||
        linkedEventId != null ||
        linkedTaskUuid != null

/**
 * Deterministic ID-based bidirectional sync between Noteelus Agenda tasks and Google Tasks.
 *
 * Identity relies strictly on `agenda_google_task_sync` mappings (synced via Drive) and an
 * explicit `[noteelus:<localKey>]` marker in Google Tasks `notes` — zero title-matching heuristics.
 */
class AgendaGoogleTasksSyncService(
    private val calendarAuth: CalendarAuth,
    private val driveAuth: DriveAuth,
    private val api: GoogleTasksApiClient,
    private val agendaDao: AgendaDao,
    private val clock: Clock = Clock.System,
    private val onLocalUpdated: () -> Unit = {},
    private val onMappingsChanged: () -> Unit = {},
    private val syncLog: AgendaSyncLog? = null,
) {
    private val syncMutex = Mutex()

    private val syncStateFlow = MutableStateFlow<AgendaGoogleTasksSyncStatus>(AgendaGoogleTasksSyncStatus.Idle)
    val syncState: StateFlow<AgendaGoogleTasksSyncStatus> = syncStateFlow.asStateFlow()

    private val needsReconnectEmailsFlow = MutableStateFlow<Set<String>>(emptySet())
    val needsReconnectEmails: StateFlow<Set<String>> = needsReconnectEmailsFlow.asStateFlow()

    suspend fun syncForSpaces(spaces: List<SpaceEntity>): AgendaGoogleTasksSyncOutcome = syncMutex.withLock {
        val liveSpaces = spaces.filterNot { it.isLanSpace }
        if (liveSpaces.isEmpty()) return@withLock AgendaGoogleTasksSyncOutcome()

        val primaryEmail = when (val acc = driveAuth.account.value) {
            is DriveAccount.SignedIn -> acc.email
            is DriveAccount.MustReconnect -> acc.email
            else -> null
        }

        val homeSpace = liveSpaces.firstOrNull { it.driveAccountEmail.isNullOrBlank() }
            ?: liveSpaces.minByOrNull { it.id }
            ?: return@withLock AgendaGoogleTasksSyncOutcome()

        val spacesByEmailKey = linkedMapOf<String, MutableList<SpaceEntity>>()
        val displayEmailByKey = linkedMapOf<String, String>()
        for (space in liveSpaces) {
            val email = space.driveAccountEmail?.takeIf { it.isNotBlank() } ?: primaryEmail ?: continue
            if (calendarAuth.stateFor(email) !is CalendarAccountState.Connected) continue
            val key = email.lowercase()
            if (key !in displayEmailByKey) displayEmailByKey[key] = email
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
            return@withLock AgendaGoogleTasksSyncOutcome()
        }

        syncStateFlow.value = AgendaGoogleTasksSyncStatus.Syncing
        var anySynced = false
        var anyNeedsReconnect = false
        var anyError: Exception? = null
        var anyLocalChanged = false
        var anyMappingsChanged = false

        try {
            for ((emailKey, accountSpaces) in spacesByEmailKey) {
                val email = displayEmailByKey[emailKey] ?: emailKey
                try {
                    val accountOutcome = syncAccount(email, accountSpaces)
                    if (accountOutcome == null) {
                        needsReconnectEmailsFlow.value = needsReconnectEmailsFlow.value + emailKey
                        anyNeedsReconnect = true
                    } else {
                        needsReconnectEmailsFlow.value = needsReconnectEmailsFlow.value - emailKey
                        anySynced = true
                        if (accountOutcome.localChanged) anyLocalChanged = true
                        if (accountOutcome.mappingsChanged) anyMappingsChanged = true
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (offline: DriveException.Offline) {
                    throw offline
                } catch (e: Exception) {
                    anyError = e
                    if (e !is DriveException.Offline && e !is DriveException.Unauthorized && e !is DriveException.Http && e !is TasksScopeMissingException) {
                        AppDiagnostics.recordError(
                            tag = "agenda",
                            event = "tasks_sync_unexpected",
                            throwable = e,
                            reportToTelemetry = true,
                        )
                    }
                    syncLog?.record(
                        AgendaSyncPhase.TASKS,
                        AgendaSyncOutcomeKind.ERROR,
                        "account=$email: ${e::class.simpleName}: ${e.message.orEmpty()}",
                    )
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
            syncLog?.record(AgendaSyncPhase.TASKS, AgendaSyncOutcomeKind.SKIP, "offline")
        } catch (e: Exception) {
            if (e !is DriveException.Unauthorized && e !is DriveException.Http && e !is TasksScopeMissingException) {
                AppDiagnostics.recordError(
                    tag = "agenda",
                    event = "tasks_sync_unexpected",
                    throwable = e,
                    reportToTelemetry = true,
                )
            }
            syncStateFlow.value = AgendaGoogleTasksSyncStatus.Error(e.message ?: "Tasks sync error")
            syncLog?.record(AgendaSyncPhase.TASKS, AgendaSyncOutcomeKind.ERROR, "${e::class.simpleName}: ${e.message.orEmpty()}")
        }
        AgendaGoogleTasksSyncOutcome(
            localChanged = anyLocalChanged,
            mappingsChanged = anyMappingsChanged,
        )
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
        val parentTitle: String?,
        val dueIso: String?,
        val done: Boolean,
        val localUpdatedAt: Long,
    ) {
        fun toDraft(existingRemoteNotes: String? = null) = GoogleTaskDraft(
            title = title,
            notes = formatNoteelusGoogleTaskNotes(
                localKey = localKey,
                parentTitle = parentTitle,
                existingNotes = existingRemoteNotes,
            ),
            dueIso = dueIso,
            completed = done,
        )
    }

    private suspend fun syncAccount(
        email: String,
        spacesForAccount: List<SpaceEntity>,
    ): AgendaGoogleTasksSyncOutcome? {
        val remoteTasks = try {
            api.listTasks(email, DEFAULT_TASK_LIST_ID)
        } catch (_: TasksScopeMissingException) {
            return null
        }

        val accountKey = email.lowercase()
        val now = clock.now().toEpochMilliseconds()
        val archiveCutoffMs = now - BOARD_DONE_ARCHIVE_AFTER_MS
        val remoteById = remoteTasks.associateBy { it.id }

        val allTasks = spacesForAccount.flatMap { agendaDao.allTasksForSpace(it.id) }
        val workingTasksByUuid = allTasks.associateBy { it.uuid }.toMutableMap()
        val existingMappings = agendaDao.googleTaskSyncsForAccount(accountKey)
        val mappedLocalKeys = existingMappings.mapTo(HashSet(existingMappings.size)) { it.localKey }

        var localChanged = false
        var mappingsChanged = false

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
                    parentTitle = null,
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
                        parentTitle = task.title.takeIf { it.isNotBlank() },
                        dueIso = subDueIso,
                        done = sub.done,
                        localUpdatedAt = sub.updatedAt.takeIf { it > 0L } ?: task.updatedAt,
                    )
                }
            }
        }

        val liveRemotesByTag = linkedMapOf<String, MutableList<GoogleTaskItem>>()
        for (remote in remoteTasks.sortedBy { it.id }) {
            if (remote.deleted || remote.hidden || remote.parent != null) continue
            val tagKey = extractNoteelusLocalKey(remote.notes) ?: continue
            liveRemotesByTag.getOrPut(tagKey) { mutableListOf() }.add(remote)
        }

        val handledLocalKeys = HashSet<String>()
        val handledRemoteIds = HashSet<String>()
        val handledMappingsByLocalKey = linkedMapOf<String, AgendaGoogleTaskSyncEntity>()

        // Phase 1: Reconcile existing mappings by exact googleTaskId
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
                // Rebind if another active remote copy carries the exact same [noteelus:<localKey>] ID tag.
                val survivingByTag = liveRemotesByTag[mapping.localKey]
                    ?.firstOrNull { it.id !in handledRemoteIds }
                if (survivingByTag != null) {
                    handledRemoteIds += survivingByTag.id
                    val draft = desired.toDraft(existingRemoteNotes = survivingByTag.notes)
                    val finalRemote = if (
                        survivingByTag.title != draft.title ||
                        survivingByTag.completed != draft.completed ||
                        survivingByTag.notes != draft.notes ||
                        survivingByTag.dueIso != draft.dueIso
                    ) {
                        api.patchTask(email, survivingByTag.id, draft, mapping.taskListId)
                    } else {
                        survivingByTag
                    }
                    val rebound = mapping.copy(
                        accountEmail = accountKey,
                        googleTaskId = survivingByTag.id,
                        lastSyncedTitle = desired.title,
                        lastSyncedDueIso = desired.dueIso,
                        lastSyncedDone = desired.done,
                        lastSyncedLocalUpdatedAt = desired.localUpdatedAt,
                        lastSyncedRemoteUpdatedAt = maxOf(finalRemote.updatedMs, survivingByTag.updatedMs),
                    )
                    agendaDao.upsertGoogleTaskSync(rebound)
                    handledMappingsByLocalKey[mapping.localKey] = rebound
                    mappingsChanged = true
                    continue
                }

                // Only propagate confirmed remote deletions (`remote.deleted == true`) that aren't superseded
                // by a newer local edit, and NEVER delete rich Noteelus tasks (subtasks or links).
                val confirmedRemoteDelete = remote != null && remote.deleted &&
                    (remote.updatedMs == 0L || remote.updatedMs >= desired.localUpdatedAt)
                val parent = workingTasksByUuid[mapping.taskUuid]
                if (confirmedRemoteDelete && parent != null && parent.deletedAt == null) {
                    if (mapping.subtaskId == null) {
                        if (!parent.hasRichNoteelusData()) {
                            val deleted = parent.copy(deletedAt = now, updatedAt = now)
                            agendaDao.upsertTask(deleted)
                            workingTasksByUuid[parent.uuid] = deleted
                            localChanged = true
                        }
                    } else {
                        val subtasks = AgendaSubtaskCodec.decodeRaw(parent.subtasksJson)
                        if (subtasks.any { it.deletedAt == null && it.id == mapping.subtaskId && it.dueDateIso != null }) {
                            val updatedSubtasks = subtasks.map { st ->
                                if (st.id == mapping.subtaskId) st.copy(dueDateIso = null, updatedAt = now) else st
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

            val localContentDirty = desired.title != mapping.lastSyncedTitle ||
                desired.dueIso != mapping.lastSyncedDueIso ||
                desired.done != mapping.lastSyncedDone
            val remoteDirty = (remote.updatedMs > mapping.lastSyncedRemoteUpdatedAt) && (
                remote.title != mapping.lastSyncedTitle ||
                    remote.dueIso != mapping.lastSyncedDueIso ||
                    remote.completed != mapping.lastSyncedDone
                )
            val needsTagPatch = extractNoteelusLocalKey(remote.notes) != mapping.localKey

            if (localContentDirty && (!remoteDirty || desired.localUpdatedAt >= remote.updatedMs)) {
                val patched = api.patchTask(
                    email,
                    mapping.googleTaskId,
                    desired.toDraft(existingRemoteNotes = remote.notes),
                    mapping.taskListId,
                )
                val updatedMapping = mapping.copy(
                    accountEmail = accountKey,
                    lastSyncedTitle = desired.title,
                    lastSyncedDueIso = desired.dueIso,
                    lastSyncedDone = desired.done,
                    lastSyncedLocalUpdatedAt = desired.localUpdatedAt,
                    lastSyncedRemoteUpdatedAt = maxOf(patched.updatedMs, remote.updatedMs),
                )
                agendaDao.upsertGoogleTaskSync(updatedMapping)
                handledMappingsByLocalKey[mapping.localKey] = updatedMapping
                mappingsChanged = true
            } else if (remoteDirty) {
                val parent = workingTasksByUuid[mapping.taskUuid]
                val nextLocalUpdatedAt = maxOf(now, remote.updatedMs)
                if (parent != null && parent.deletedAt == null) {
                    if (mapping.subtaskId == null) {
                        val cleanTitle = remote.title.trim().ifBlank { parent.title }
                        val nextStatus = when {
                            remote.completed -> AgendaBoardStatus.DONE.wire
                            AgendaBoardStatus.fromWire(parent.boardStatus) == AgendaBoardStatus.DONE -> AgendaBoardStatus.TODO.wire
                            parent.boardStatus == null -> AgendaBoardStatus.TODO.wire
                            else -> parent.boardStatus
                        }
                        val nextCompletedAt = if (remote.completed) {
                            parent.completedAt ?: remote.updatedMs.takeIf { it > 0L } ?: nextLocalUpdatedAt
                        } else {
                            null
                        }
                        val updatedParent = parent.copy(
                            title = cleanTitle,
                            done = remote.completed,
                            boardStatus = nextStatus,
                            dateIso = null,
                            weekIso = null,
                            dueDateIso = remote.dueIso,
                            completedAt = nextCompletedAt,
                            updatedAt = nextLocalUpdatedAt,
                        )
                        agendaDao.upsertTask(updatedParent)
                        workingTasksByUuid[parent.uuid] = updatedParent
                        localChanged = true
                    } else {
                        val subtasks = AgendaSubtaskCodec.decodeRaw(parent.subtasksJson)
                        var foundSub = false
                        val updatedSubtasks = subtasks.map { st ->
                            if (st.deletedAt == null && st.id == mapping.subtaskId) {
                                foundSub = true
                                val cleanTitle = remote.title.trim().ifBlank { st.title }
                                st.copy(
                                    title = cleanTitle,
                                    done = remote.completed,
                                    dueDateIso = remote.dueIso,
                                    updatedAt = nextLocalUpdatedAt,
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
                var finalRemoteUpdatedMs = remote.updatedMs
                if (needsTagPatch) {
                    val taggedDraft = GoogleTaskDraft(
                        title = remote.title,
                        notes = formatNoteelusGoogleTaskNotes(
                            localKey = mapping.localKey,
                            parentTitle = desired.parentTitle,
                            existingNotes = remote.notes,
                        ),
                        dueIso = remote.dueIso,
                        completed = remote.completed,
                    )
                    val patched = api.patchTask(email, mapping.googleTaskId, taggedDraft, mapping.taskListId)
                    finalRemoteUpdatedMs = maxOf(patched.updatedMs, remote.updatedMs)
                }
                val updatedMapping = mapping.copy(
                    accountEmail = accountKey,
                    lastSyncedTitle = remote.title,
                    lastSyncedDueIso = remote.dueIso,
                    lastSyncedDone = remote.completed,
                    lastSyncedLocalUpdatedAt = nextLocalUpdatedAt,
                    lastSyncedRemoteUpdatedAt = finalRemoteUpdatedMs,
                )
                agendaDao.upsertGoogleTaskSync(updatedMapping)
                handledMappingsByLocalKey[mapping.localKey] = updatedMapping
                mappingsChanged = true
            } else if (needsTagPatch) {
                val patched = api.patchTask(
                    email,
                    mapping.googleTaskId,
                    desired.toDraft(existingRemoteNotes = remote.notes),
                    mapping.taskListId,
                )
                val updatedMapping = mapping.copy(
                    accountEmail = accountKey,
                    lastSyncedRemoteUpdatedAt = maxOf(patched.updatedMs, remote.updatedMs),
                )
                agendaDao.upsertGoogleTaskSync(updatedMapping)
                handledMappingsByLocalKey[mapping.localKey] = updatedMapping
                mappingsChanged = true
            } else {
                handledMappingsByLocalKey[mapping.localKey] = mapping
            }
        }

        // Phase 2: Reconcile unmapped active remote tasks strictly by [noteelus:<localKey>] tag
        val defaultSpaceId = (
            spacesForAccount.firstOrNull { it.driveAccountEmail.isNullOrBlank() }
                ?: spacesForAccount.first()
            ).id

        for (remote in remoteTasks.sortedBy { it.id }) {
            if (remote.id in handledRemoteIds) continue
            if (remote.deleted || remote.hidden || remote.parent != null || remote.title.isBlank()) continue
            if (remote.completed && remote.updatedMs > 0L && (now - remote.updatedMs) > IMPORT_COMPLETED_RETENTION_MS) {
                continue
            }

            val tagKey = extractNoteelusLocalKey(remote.notes)
            if (tagKey != null) {
                // Case 2a: Already handled this Noteelus item -> duplicate concurrent push; canonical smallest googleTaskId wins.
                val existingMapping = handledMappingsByLocalKey[tagKey]
                val existingDesired = desiredByLocalKey[tagKey]
                if (existingMapping != null && existingDesired != null) {
                    if (remote.id < existingMapping.googleTaskId) {
                        val draft = existingDesired.toDraft(existingRemoteNotes = remote.notes)
                        val finalRemote = if (
                            remote.title != draft.title ||
                            remote.completed != draft.completed ||
                            remote.notes != draft.notes ||
                            remote.dueIso != draft.dueIso
                        ) {
                            api.patchTask(email, remote.id, draft, existingMapping.taskListId)
                        } else {
                            remote
                        }
                        val rebound = existingMapping.copy(
                            accountEmail = accountKey,
                            googleTaskId = remote.id,
                            lastSyncedTitle = existingDesired.title,
                            lastSyncedDueIso = existingDesired.dueIso,
                            lastSyncedDone = existingDesired.done,
                            lastSyncedLocalUpdatedAt = existingDesired.localUpdatedAt,
                            lastSyncedRemoteUpdatedAt = maxOf(finalRemote.updatedMs, remote.updatedMs),
                        )
                        agendaDao.upsertGoogleTaskSync(rebound)
                        api.deleteTask(email, existingMapping.googleTaskId, existingMapping.taskListId)
                        handledMappingsByLocalKey[tagKey] = rebound
                        mappingsChanged = true
                    } else {
                        api.deleteTask(email, remote.id, DEFAULT_TASK_LIST_ID)
                    }
                    handledRemoteIds += remote.id
                    continue
                }

                // Case 2b: Matches an active unmapped local Noteelus item -> bind cleanly by exact ID.
                if (existingDesired != null && tagKey !in handledLocalKeys) {
                    val draft = existingDesired.toDraft(existingRemoteNotes = remote.notes)
                    val finalRemote = if (
                        remote.title != draft.title ||
                        remote.completed != draft.completed ||
                        remote.notes != draft.notes ||
                        remote.dueIso != draft.dueIso
                    ) {
                        api.patchTask(email, remote.id, draft, DEFAULT_TASK_LIST_ID)
                    } else {
                        remote
                    }
                    val bound = AgendaGoogleTaskSyncEntity(
                        accountEmail = accountKey,
                        localKey = existingDesired.localKey,
                        spaceId = existingDesired.spaceId,
                        taskUuid = existingDesired.taskUuid,
                        subtaskId = existingDesired.subtaskId,
                        taskListId = DEFAULT_TASK_LIST_ID,
                        googleTaskId = remote.id,
                        lastSyncedTitle = existingDesired.title,
                        lastSyncedDueIso = existingDesired.dueIso,
                        lastSyncedDone = existingDesired.done,
                        lastSyncedLocalUpdatedAt = existingDesired.localUpdatedAt,
                        lastSyncedRemoteUpdatedAt = maxOf(finalRemote.updatedMs, remote.updatedMs),
                    )
                    agendaDao.upsertGoogleTaskSync(bound)
                    handledLocalKeys += existingDesired.localKey
                    handledRemoteIds += remote.id
                    handledMappingsByLocalKey[tagKey] = bound
                    mappingsChanged = true
                    continue
                }

                // Case 2c: Known Noteelus task UUID that was tombstoned or whose subtask was unscheduled/deleted -> remove remote copy.
                val taggedTaskUuid = extractTaskUuidFromLocalKey(tagKey)
                if (taggedTaskUuid != null && taggedTaskUuid in workingTasksByUuid) {
                    api.deleteTask(email, remote.id, DEFAULT_TASK_LIST_ID)
                    handledRemoteIds += remote.id
                    continue
                }

                // Case 2d: Tagged by another Noteelus device whose Drive sync hasn't arrived yet -> skip safely (never duplicate or delete).
                handledRemoteIds += remote.id
                continue
            }

            // Untagged remote Google Task: genuine task created directly in Google Tasks -> import as a unified board task.
            val newUuid = Uuid.random().toString()
            val cleanTitle = remote.title.trim()
            val pos = agendaDao.nextTaskPosition(defaultSpaceId)
            val newTask = AgendaTaskEntity(
                uuid = newUuid,
                spaceId = defaultSpaceId,
                dateIso = null,
                weekIso = null,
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

            val localKey = "task:$newUuid"
            val taggedRemote = api.patchTask(
                email,
                remote.id,
                GoogleTaskDraft(
                    title = cleanTitle,
                    notes = formatNoteelusGoogleTaskNotes(localKey = localKey, existingNotes = remote.notes),
                    dueIso = remote.dueIso,
                    completed = remote.completed,
                ),
                DEFAULT_TASK_LIST_ID,
            )
            val importedMapping = AgendaGoogleTaskSyncEntity(
                accountEmail = accountKey,
                localKey = localKey,
                spaceId = defaultSpaceId,
                taskUuid = newUuid,
                subtaskId = null,
                taskListId = DEFAULT_TASK_LIST_ID,
                googleTaskId = remote.id,
                lastSyncedTitle = cleanTitle,
                lastSyncedDueIso = remote.dueIso,
                lastSyncedDone = remote.completed,
                lastSyncedLocalUpdatedAt = now,
                lastSyncedRemoteUpdatedAt = maxOf(taggedRemote.updatedMs, remote.updatedMs),
            )
            agendaDao.upsertGoogleTaskSync(importedMapping)
            handledLocalKeys += localKey
            handledRemoteIds += remote.id
            handledMappingsByLocalKey[localKey] = importedMapping
            localChanged = true
            mappingsChanged = true
        }

        // Phase 3: Push unmapped desired local items with deterministic [noteelus:<localKey>] tags
        for (desired in desiredByLocalKey.values) {
            if (desired.localKey in handledLocalKeys) continue
            if (desired.title.isBlank()) continue
            val created = api.insertTask(email, desired.toDraft(existingRemoteNotes = null), DEFAULT_TASK_LIST_ID)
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
            handledMappingsByLocalKey[desired.localKey] = createdMapping
            mappingsChanged = true
        }

        syncLog?.record(
            AgendaSyncPhase.TASKS,
            AgendaSyncOutcomeKind.OK,
            "account=$email localChanged=$localChanged mappingsChanged=$mappingsChanged desired=${desiredByLocalKey.size}",
        )
        if (localChanged) {
            onLocalUpdated()
        } else if (mappingsChanged) {
            onMappingsChanged()
        }
        return AgendaGoogleTasksSyncOutcome(
            localChanged = localChanged,
            mappingsChanged = mappingsChanged,
        )
    }
}
