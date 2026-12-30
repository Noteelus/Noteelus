package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.core.drive.DRIVE_AGENDA_FILE_NAME
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_AGENDA
import com.melanoxy.noteelus.core.drive.DRIVE_UUID
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.DriveException
import com.melanoxy.noteelus.core.drive.DriveFile
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaEventNoteLinkEntity
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaGoogleTaskSyncEntity
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaMagnetInstanceEntity
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaMagnetTemplateEntity
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaPinnedNoteEntity
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaSubtaskCodec
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaTaskEntity
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaWeekMetaEntity
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.database.entities.space.isLanSpace
import com.melanoxy.noteelus.core.database.entities.space.syncUuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock

private const val AGENDA_SCHEMA_VERSION = 2
private const val TOMBSTONE_RETENTION_MILLIS = 90L * 24 * 60 * 60 * 1000L
private const val MAX_UPLOAD_CONFLICT_RETRIES = 2

data class AgendaDriveSyncOutcome(
    val syncedSpaces: Int = 0,
    val skippedOrFailed: Boolean = false,
    val localChanged: Boolean = false,
)

@Serializable
data class AgendaMagnetTemplateDto(
    val uuid: String,
    val label: String,
    val iconKey: String,
    val color: String,
    val position: Int = 0,
    val defaultRecurrenceMask: Int = 0,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

@Serializable
data class AgendaMagnetInstanceDto(
    val uuid: String,
    val templateUuid: String,
    val dateIso: String,
    val detail: String = "",
    val done: Boolean = false,
    val recurrenceMask: Int = 0,
    val promotedGoogleEventId: String? = null,
    val position: Int = 0,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

@Serializable
data class AgendaTaskDto(
    val uuid: String,
    val dateIso: String? = null,
    val weekIso: String? = null,
    val title: String,
    val done: Boolean = false,
    val priority: Boolean = false,
    val linkedNoteUuid: String? = null,
    val linkedAttachmentName: String? = null,
    val linkedEventCalendarId: String? = null,
    val linkedEventId: String? = null,
    val linkedTaskUuid: String? = null,
    val position: Int = 0,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    val boardStatus: String? = null,
    val dueDateIso: String? = null,
    val completedAt: Long? = null,
    val subtasksJson: String? = null,
    val remindersEnabled: Boolean = false,
)

@Serializable
data class AgendaWeekMetaDto(
    val weekIso: String,
    val goalText: String = "",
    val rolloverDismissed: Boolean = false,
    val updatedAt: Long = 0L,
)

@Serializable
data class AgendaPinnedNoteDto(
    val uuid: String,
    val noteUuid: String,
    val dateIso: String? = null,
    val position: Int = 0,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

@Serializable
data class AgendaEventNoteLinkDto(
    val uuid: String,
    val calendarId: String,
    val eventId: String,
    val noteUuid: String,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

@Serializable
data class AgendaGoogleTaskMappingDto(
    val accountEmail: String,
    val localKey: String,
    val taskUuid: String,
    val subtaskId: String? = null,
    val taskListId: String = "@default",
    val googleTaskId: String,
    val lastSyncedTitle: String = "",
    val lastSyncedDueIso: String? = null,
    val lastSyncedDone: Boolean = false,
    val lastSyncedLocalUpdatedAt: Long = 0L,
    val lastSyncedRemoteUpdatedAt: Long = 0L,
)

@Serializable
data class AgendaDrivePayload(
    val schemaVersion: Int = AGENDA_SCHEMA_VERSION,
    val templates: List<AgendaMagnetTemplateDto> = emptyList(),
    val magnetInstances: List<AgendaMagnetInstanceDto> = emptyList(),
    val tasks: List<AgendaTaskDto> = emptyList(),
    val weekMetas: List<AgendaWeekMetaDto> = emptyList(),
    val pinnedNotes: List<AgendaPinnedNoteDto> = emptyList(),
    val eventNoteLinks: List<AgendaEventNoteLinkDto> = emptyList(),
    val googleTaskMappings: List<AgendaGoogleTaskMappingDto> = emptyList(),
)

private fun AgendaTaskDto.normalizedUnified(): AgendaTaskDto {
    val effectiveDue = dueDateIso?.takeIf { it.isNotBlank() } ?: dateIso?.takeIf { it.isNotBlank() }
    val effectiveStatus = AgendaBoardStatus.fromWire(boardStatus)?.wire
        ?: if (done) AgendaBoardStatus.DONE.wire else AgendaBoardStatus.TODO.wire
    return copy(
        dateIso = null,
        weekIso = null,
        boardStatus = effectiveStatus,
        dueDateIso = effectiveDue,
    )
}

/**
 * Deterministic per-element Last-Write-Wins merge (`updatedAt` descending, tombstone wins ties)
 * with subtask-level merge for concurrent edits on live tasks and automatic pruning of dead mappings.
 */
fun mergeAgendaPayloads(
    local: AgendaDrivePayload,
    remote: AgendaDrivePayload,
): AgendaDrivePayload {
    val mergedTasks = mergeTaskDtos(
        local.tasks.map { it.normalizedUnified() },
        remote.tasks.map { it.normalizedUnified() },
    )
    val deletedTaskUuids = mergedTasks.asSequence()
        .filter { it.deletedAt != null }
        .map { it.uuid }
        .toHashSet()
    val activeTaskUuids = mergedTasks.asSequence()
        .filter { it.deletedAt == null }
        .map { it.uuid }
        .toHashSet()
    val mergedMappings = mergeByKey(
        local.googleTaskMappings.map { it.copy(accountEmail = it.accountEmail.lowercase()) },
        remote.googleTaskMappings.map { it.copy(accountEmail = it.accountEmail.lowercase()) },
        keyOf = { "${it.accountEmail.lowercase()}|${it.localKey}" },
        updatedAtOf = { maxOf(it.lastSyncedRemoteUpdatedAt, it.lastSyncedLocalUpdatedAt) },
        isDeleted = { false },
    ).filter { it.taskUuid !in deletedTaskUuids && (mergedTasks.isEmpty() || it.taskUuid in activeTaskUuids) }
    return AgendaDrivePayload(
        schemaVersion = maxOf(local.schemaVersion, remote.schemaVersion, AGENDA_SCHEMA_VERSION),
        templates = mergeByKey(
            local.templates,
            remote.templates,
            keyOf = { it.uuid },
            updatedAtOf = { it.updatedAt },
            isDeleted = { it.deletedAt != null },
        ),
        magnetInstances = mergeByKey(
            local.magnetInstances,
            remote.magnetInstances,
            keyOf = { it.uuid },
            updatedAtOf = { it.updatedAt },
            isDeleted = { it.deletedAt != null },
        ),
        tasks = mergedTasks,
        weekMetas = mergeByKey(
            local.weekMetas,
            remote.weekMetas,
            keyOf = { it.weekIso },
            updatedAtOf = { it.updatedAt },
            isDeleted = { false },
        ),
        pinnedNotes = mergeByKey(
            local.pinnedNotes,
            remote.pinnedNotes,
            keyOf = { it.uuid },
            updatedAtOf = { it.updatedAt },
            isDeleted = { it.deletedAt != null },
        ),
        eventNoteLinks = mergeByKey(
            local.eventNoteLinks,
            remote.eventNoteLinks,
            keyOf = { it.uuid },
            updatedAtOf = { it.updatedAt },
            isDeleted = { it.deletedAt != null },
        ),
        googleTaskMappings = mergedMappings,
    )
}

private fun mergeTaskDtos(
    local: List<AgendaTaskDto>,
    remote: List<AgendaTaskDto>,
): List<AgendaTaskDto> {
    val merged = linkedMapOf<String, AgendaTaskDto>()
    for (item in local) merged[item.uuid] = item
    for (rem in remote) {
        val loc = merged[rem.uuid]
        if (loc == null) {
            merged[rem.uuid] = rem
            continue
        }
        val takeRemote = when {
            rem.updatedAt > loc.updatedAt -> true
            rem.updatedAt < loc.updatedAt -> false
            rem.deletedAt != null && loc.deletedAt == null -> true
            else -> false
        }
        val winner = if (takeRemote) rem else loc
        // When both devices hold active versions, merge subtasks per subtask ID so concurrent edits survive.
        merged[rem.uuid] = if (loc.deletedAt == null && rem.deletedAt == null && loc.subtasksJson != rem.subtasksJson) {
            val mergedSubtasks = AgendaSubtaskCodec.mergeSubtasksJson(
                localRaw = loc.subtasksJson,
                remoteRaw = rem.subtasksJson,
                localParentUpdatedAt = loc.updatedAt,
                remoteParentUpdatedAt = rem.updatedAt,
            )
            winner.copy(
                subtasksJson = mergedSubtasks,
                updatedAt = maxOf(loc.updatedAt, rem.updatedAt),
            )
        } else {
            winner
        }
    }
    return merged.values.toList()
}

private inline fun <T> mergeByKey(
    local: List<T>,
    remote: List<T>,
    keyOf: (T) -> String,
    updatedAtOf: (T) -> Long,
    isDeleted: (T) -> Boolean,
): List<T> {
    val merged = linkedMapOf<String, T>()
    for (item in local) merged[keyOf(item)] = item
    for (item in remote) {
        val key = keyOf(item)
        val existing = merged[key]
        if (existing == null) {
            merged[key] = item
        } else {
            val remoteTime = updatedAtOf(item)
            val localTime = updatedAtOf(existing)
            val takeRemote = when {
                remoteTime > localTime -> true
                remoteTime < localTime -> false
                isDeleted(item) && !isDeleted(existing) -> true
                else -> false
            }
            if (takeRemote) merged[key] = item
        }
    }
    return merged.values.toList()
}

private val agendaJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

class AgendaDriveSyncService(
    private val auth: DriveAuth,
    private val drive: DriveClient,
    private val database: NoteeDatabase,
    private val clock: Clock = Clock.System,
    private val isHeld: () -> Boolean = { false },
    private val syncLog: AgendaSyncLog? = null,
) {
    private val agendaDao = database.agendaDao()
    private val driveDao = database.driveDao()
    private val spaceDao = database.spaceDao()
    private val syncMutex = Mutex()

    suspend fun syncAllAccounts(): AgendaDriveSyncOutcome = syncMutex.withLock {
        if (isHeld()) {
            syncLog?.record(AgendaSyncPhase.DRIVE_PULL, AgendaSyncOutcomeKind.SKIP, "held by AppLock")
            return@withLock AgendaDriveSyncOutcome(skippedOrFailed = true)
        }
        val spaces = spaceDao.liveSpaces().filterNot { it.isLanSpace }
        if (spaces.isEmpty()) return@withLock AgendaDriveSyncOutcome()

        val primaryAccount = auth.account.value
        val primaryEmail = (primaryAccount as? DriveAccount.SignedIn)?.email

        var syncedSpaces = 0
        var anySkippedOrFailed = false
        var anyLocalChanged = false

        for (space in spaces) {
            val targetEmail = space.driveAccountEmail?.takeIf { it.isNotBlank() }
            val usesPrimary = targetEmail == null || (primaryEmail != null && targetEmail.equals(primaryEmail, ignoreCase = true))
            val (accountKey, accountAuth) = if (usesPrimary) {
                when (primaryAccount) {
                    is DriveAccount.SignedIn -> "" to auth
                    is DriveAccount.MustReconnect -> {
                        syncLog?.record(AgendaSyncPhase.DRIVE_PULL, AgendaSyncOutcomeKind.SKIP, "primary Drive must reconnect")
                        anySkippedOrFailed = true
                        continue
                    }
                    else -> continue // Drive not signed in -> standalone local mode
                }
            } else {
                val secAuth = auth.authForSecondary(targetEmail)
                if (secAuth == null) continue
                when (secAuth.account.value) {
                    is DriveAccount.SignedIn -> targetEmail.lowercase() to secAuth
                    is DriveAccount.MustReconnect -> {
                        syncLog?.record(AgendaSyncPhase.DRIVE_PULL, AgendaSyncOutcomeKind.SKIP, "secondary Drive $targetEmail must reconnect")
                        anySkippedOrFailed = true
                        continue
                    }
                    else -> continue
                }
            }
            try {
                val outcome = syncSpaceWithAccount(space, accountKey, accountAuth)
                syncedSpaces += outcome.syncedSpaces
                if (outcome.skippedOrFailed) anySkippedOrFailed = true
                if (outcome.localChanged) anyLocalChanged = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                anySkippedOrFailed = true
                if (e !is DriveException.Offline && e !is DriveException.Unauthorized && e !is DriveException.Http) {
                    AppDiagnostics.recordError(
                        tag = "agenda",
                        event = "drive_sync_unexpected",
                        throwable = e,
                        reportToTelemetry = true,
                    )
                }
                syncLog?.record(
                    AgendaSyncPhase.DRIVE_PULL,
                    AgendaSyncOutcomeKind.ERROR,
                    "space=${space.id}: ${e::class.simpleName}: ${e.message.orEmpty()}",
                )
            }
        }
        AgendaDriveSyncOutcome(
            syncedSpaces = syncedSpaces,
            skippedOrFailed = anySkippedOrFailed,
            localChanged = anyLocalChanged,
        )
    }

    private suspend fun syncSpaceWithAccount(
        space: SpaceEntity,
        accountKey: String,
        accountAuth: DriveAuth,
    ): AgendaDriveSyncOutcome {
        val spaceSync = driveDao.spaceSyncRows(accountKey).firstOrNull { it.uuid == space.syncUuid }
        val spaceFolderId = spaceSync?.fileId?.takeIf { it.isNotBlank() }
        if (spaceFolderId == null) {
            syncLog?.record(AgendaSyncPhase.DRIVE_PULL, AgendaSyncOutcomeKind.SKIP, "space=${space.id} folder not yet synced")
            return AgendaDriveSyncOutcome(skippedOrFailed = true)
        }
        val accountDrive = if (accountKey.isEmpty()) drive else drive.withAuth(accountAuth)

        val cutoff = clock.now().toEpochMilliseconds() - TOMBSTONE_RETENTION_MILLIS
        agendaDao.purgeDeletedTemplates(space.id, cutoff)
        agendaDao.purgeDeletedMagnetInstances(space.id, cutoff)
        agendaDao.purgeDeletedTasks(space.id, cutoff)
        agendaDao.purgeDeletedPinnedNotes(space.id, cutoff)
        agendaDao.purgeDeletedEventNoteLinks(space.id, cutoff)

        var anyLocalChanged = false
        for (attempt in 0..MAX_UPLOAD_CONFLICT_RETRIES) {
            val localPayload = readLocalPayload(space.id, cutoff)
            val remoteFiles: List<DriveFile> = accountDrive.listAgendaFiles(spaceFolderId)
            val canonicalFile: DriveFile? = remoteFiles.firstOrNull()
            val duplicateFiles: List<DriveFile> = if (remoteFiles.size > 1) remoteFiles.drop(1) else emptyList()

            var remotePayload: AgendaDrivePayload? = null
            var canonicalPayload: AgendaDrivePayload? = null
            for ((index, file) in remoteFiles.withIndex()) {
                val raw = accountDrive.download(file.id)
                val decoded = runCatching { agendaJson.decodeFromString<AgendaDrivePayload>(raw) }.getOrNull()
                if (decoded == null) {
                    syncLog?.record(AgendaSyncPhase.DRIVE_PULL, AgendaSyncOutcomeKind.ERROR, "corrupt agenda.json id=${file.id}")
                    continue
                }
                if (index == 0) canonicalPayload = decoded
                remotePayload = if (remotePayload == null) decoded else mergeAgendaPayloads(remotePayload, decoded)
            }

            if (remotePayload == null && localPayload.isEmpty()) {
                return AgendaDriveSyncOutcome(syncedSpaces = 1)
            }

            val merged = if (remotePayload != null) {
                mergeAgendaPayloads(localPayload, remotePayload)
            } else {
                localPayload
            }

            if (merged != localPayload) {
                writeMergedToLocal(space.id, merged)
                anyLocalChanged = true
            }

            val needsUpload = canonicalFile == null || merged != canonicalPayload || duplicateFiles.isNotEmpty()
            if (!needsUpload) {
                syncLog?.record(AgendaSyncPhase.DRIVE_PULL, AgendaSyncOutcomeKind.OK, "space=${space.id} up-to-date")
                return AgendaDriveSyncOutcome(syncedSpaces = 1, localChanged = anyLocalChanged)
            }

            // Optimistic revision check right before uploading so concurrent device writes trigger a re-merge instead of clobbering.
            if (canonicalFile != null && canonicalFile.revision.isNotBlank()) {
                val latestRev = accountDrive.revision(canonicalFile.id)
                if (latestRev != null && latestRev != canonicalFile.revision && attempt < MAX_UPLOAD_CONFLICT_RETRIES) {
                    syncLog?.record(
                        AgendaSyncPhase.DRIVE_PUSH,
                        AgendaSyncOutcomeKind.CONFLICT_RETRY,
                        "space=${space.id} revision changed (${canonicalFile.revision} -> $latestRev), re-merging",
                    )
                    continue
                }
            }

            val encoded = agendaJson.encodeToString(AgendaDrivePayload.serializer(), merged)
            val props = mapOf(
                DRIVE_KIND to DRIVE_KIND_AGENDA,
                DRIVE_UUID to space.syncUuid,
            )
            if (canonicalFile == null) {
                accountDrive.createFile(
                    name = DRIVE_AGENDA_FILE_NAME,
                    parentId = spaceFolderId,
                    appProperties = props,
                    content = encoded,
                    mimeType = "application/json",
                )
            } else {
                accountDrive.update(
                    fileId = canonicalFile.id,
                    appProperties = props,
                    content = encoded,
                    mimeType = "application/json",
                )
            }
            for (extra in duplicateFiles) {
                runCatching { accountDrive.trash(extra.id) }
                    .onFailure { err ->
                        syncLog?.record(AgendaSyncPhase.DRIVE_PUSH, AgendaSyncOutcomeKind.ERROR, "trash dup ${extra.id}: ${err.message}")
                    }
            }
            syncLog?.record(
                AgendaSyncPhase.DRIVE_PUSH,
                AgendaSyncOutcomeKind.OK,
                "space=${space.id} tasks=${merged.tasks.count { it.deletedAt == null }} mappings=${merged.googleTaskMappings.size}",
            )
            return AgendaDriveSyncOutcome(syncedSpaces = 1, localChanged = anyLocalChanged)
        }
        return AgendaDriveSyncOutcome(syncedSpaces = 1, localChanged = anyLocalChanged)
    }

    private suspend fun readLocalPayload(spaceId: Long, tombstoneCutoffMs: Long): AgendaDrivePayload {
        val localTasks = agendaDao.allTasksForSpace(spaceId)
        val activeTaskUuids = localTasks.asSequence()
            .filter { it.deletedAt == null }
            .map { it.uuid }
            .toHashSet()
        return AgendaDrivePayload(
            schemaVersion = AGENDA_SCHEMA_VERSION,
            templates = agendaDao.allTemplatesForSpace(spaceId).map {
                AgendaMagnetTemplateDto(
                    uuid = it.uuid,
                    label = it.label,
                    iconKey = it.iconKey,
                    color = it.color,
                    position = it.position,
                    defaultRecurrenceMask = it.defaultRecurrenceMask,
                    updatedAt = it.updatedAt,
                    deletedAt = it.deletedAt,
                )
            },
            magnetInstances = agendaDao.allMagnetInstancesForSpace(spaceId).map {
                AgendaMagnetInstanceDto(
                    uuid = it.uuid,
                    templateUuid = it.templateUuid,
                    dateIso = it.dateIso,
                    detail = it.detail,
                    done = it.done,
                    recurrenceMask = it.recurrenceMask,
                    promotedGoogleEventId = it.promotedGoogleEventId,
                    position = it.position,
                    updatedAt = it.updatedAt,
                    deletedAt = it.deletedAt,
                )
            },
            tasks = localTasks.map {
                val prunedSubtasks = it.subtasksJson?.let { raw ->
                    AgendaSubtaskCodec.encode(AgendaSubtaskCodec.decodeRaw(raw), pruneTombstonesBeforeMs = tombstoneCutoffMs)
                }
                AgendaTaskDto(
                    uuid = it.uuid,
                    dateIso = null,
                    weekIso = null,
                    title = it.title,
                    done = it.done,
                    priority = it.priority,
                    linkedNoteUuid = it.linkedNoteUuid,
                    linkedAttachmentName = it.linkedAttachmentName,
                    linkedEventCalendarId = it.linkedEventCalendarId,
                    linkedEventId = it.linkedEventId,
                    linkedTaskUuid = it.linkedTaskUuid,
                    position = it.position,
                    updatedAt = it.updatedAt,
                    deletedAt = it.deletedAt,
                    boardStatus = AgendaBoardStatus.fromWire(it.boardStatus)?.wire
                        ?: if (it.done) AgendaBoardStatus.DONE.wire else AgendaBoardStatus.TODO.wire,
                    dueDateIso = it.dueDateIso?.takeIf { d -> d.isNotBlank() } ?: it.dateIso?.takeIf { d -> d.isNotBlank() },
                    completedAt = it.completedAt,
                    subtasksJson = prunedSubtasks,
                    remindersEnabled = it.remindersEnabled,
                )
            },
            weekMetas = agendaDao.allWeekMetasForSpace(spaceId).map {
                AgendaWeekMetaDto(
                    weekIso = it.weekIso,
                    goalText = it.goalText,
                    rolloverDismissed = it.rolloverDismissed,
                    updatedAt = it.updatedAt,
                )
            },
            pinnedNotes = agendaDao.allPinnedNotesForSpace(spaceId).map {
                AgendaPinnedNoteDto(
                    uuid = it.uuid,
                    noteUuid = it.noteUuid,
                    dateIso = it.dateIso,
                    position = it.position,
                    updatedAt = it.updatedAt,
                    deletedAt = it.deletedAt,
                )
            },
            eventNoteLinks = agendaDao.allEventNoteLinksForSpace(spaceId).map {
                AgendaEventNoteLinkDto(
                    uuid = it.uuid,
                    calendarId = it.calendarId,
                    eventId = it.eventId,
                    noteUuid = it.noteUuid,
                    updatedAt = it.updatedAt,
                    deletedAt = it.deletedAt,
                )
            },
            googleTaskMappings = agendaDao.googleTaskSyncsForSpace(spaceId)
                .filter { it.taskUuid in activeTaskUuids }
                .map {
                    AgendaGoogleTaskMappingDto(
                        accountEmail = it.accountEmail.lowercase(),
                        localKey = it.localKey,
                        taskUuid = it.taskUuid,
                        subtaskId = it.subtaskId,
                        taskListId = it.taskListId,
                        googleTaskId = it.googleTaskId,
                        lastSyncedTitle = it.lastSyncedTitle,
                        lastSyncedDueIso = it.lastSyncedDueIso,
                        lastSyncedDone = it.lastSyncedDone,
                        lastSyncedLocalUpdatedAt = it.lastSyncedLocalUpdatedAt,
                        lastSyncedRemoteUpdatedAt = it.lastSyncedRemoteUpdatedAt,
                    )
                },
        )
    }

    private suspend fun writeMergedToLocal(spaceId: Long, payload: AgendaDrivePayload) {
        if (payload.templates.isNotEmpty()) {
            agendaDao.upsertTemplates(
                payload.templates.map {
                    AgendaMagnetTemplateEntity(
                        uuid = it.uuid,
                        spaceId = spaceId,
                        label = it.label,
                        iconKey = it.iconKey,
                        color = it.color,
                        position = it.position,
                        defaultRecurrenceMask = it.defaultRecurrenceMask,
                        updatedAt = it.updatedAt,
                        deletedAt = it.deletedAt,
                    )
                }
            )
        }
        if (payload.magnetInstances.isNotEmpty()) {
            agendaDao.upsertMagnetInstances(
                payload.magnetInstances.map {
                    AgendaMagnetInstanceEntity(
                        uuid = it.uuid,
                        spaceId = spaceId,
                        templateUuid = it.templateUuid,
                        dateIso = it.dateIso,
                        detail = it.detail,
                        done = it.done,
                        recurrenceMask = it.recurrenceMask,
                        promotedGoogleEventId = it.promotedGoogleEventId,
                        position = it.position,
                        updatedAt = it.updatedAt,
                        deletedAt = it.deletedAt,
                    )
                }
            )
        }
        if (payload.tasks.isNotEmpty()) {
            agendaDao.upsertTasks(
                payload.tasks.map { raw ->
                    val unified = raw.normalizedUnified()
                    AgendaTaskEntity(
                        uuid = unified.uuid,
                        spaceId = spaceId,
                        dateIso = null,
                        weekIso = null,
                        title = unified.title,
                        done = unified.done,
                        priority = unified.priority,
                        linkedNoteUuid = unified.linkedNoteUuid,
                        linkedAttachmentName = unified.linkedAttachmentName,
                        linkedEventCalendarId = unified.linkedEventCalendarId,
                        linkedEventId = unified.linkedEventId,
                        linkedTaskUuid = unified.linkedTaskUuid,
                        position = unified.position,
                        updatedAt = unified.updatedAt,
                        deletedAt = unified.deletedAt,
                        boardStatus = unified.boardStatus,
                        dueDateIso = unified.dueDateIso,
                        completedAt = unified.completedAt,
                        subtasksJson = unified.subtasksJson,
                        remindersEnabled = unified.remindersEnabled,
                    )
                }
            )
            // Remove stale local Google Task mappings for tasks tombstoned on another device.
            for (task in payload.tasks) {
                if (task.deletedAt != null) {
                    agendaDao.deleteGoogleTaskSyncsForTask(spaceId, task.uuid)
                }
            }
        }
        if (payload.weekMetas.isNotEmpty()) {
            agendaDao.upsertWeekMetas(
                payload.weekMetas.map {
                    AgendaWeekMetaEntity(
                        spaceId = spaceId,
                        weekIso = it.weekIso,
                        goalText = it.goalText,
                        rolloverDismissed = it.rolloverDismissed,
                        updatedAt = it.updatedAt,
                    )
                }
            )
        }
        if (payload.pinnedNotes.isNotEmpty()) {
            agendaDao.upsertPinnedNotes(
                payload.pinnedNotes.map {
                    AgendaPinnedNoteEntity(
                        uuid = it.uuid,
                        spaceId = spaceId,
                        noteUuid = it.noteUuid,
                        dateIso = it.dateIso,
                        position = it.position,
                        updatedAt = it.updatedAt,
                        deletedAt = it.deletedAt,
                    )
                }
            )
        }
        if (payload.eventNoteLinks.isNotEmpty()) {
            agendaDao.upsertEventNoteLinks(
                payload.eventNoteLinks.map {
                    AgendaEventNoteLinkEntity(
                        uuid = it.uuid,
                        spaceId = spaceId,
                        calendarId = it.calendarId,
                        eventId = it.eventId,
                        noteUuid = it.noteUuid,
                        updatedAt = it.updatedAt,
                        deletedAt = it.deletedAt,
                    )
                }
            )
        }
        if (payload.googleTaskMappings.isNotEmpty()) {
            val activeTaskUuids = payload.tasks.asSequence()
                .filter { it.deletedAt == null }
                .map { it.uuid }
                .toHashSet()
            val validMappings = payload.googleTaskMappings
                .filter { it.taskUuid in activeTaskUuids && it.googleTaskId.isNotBlank() }
                .map {
                    AgendaGoogleTaskSyncEntity(
                        accountEmail = it.accountEmail.lowercase(),
                        localKey = it.localKey,
                        spaceId = spaceId,
                        taskUuid = it.taskUuid,
                        subtaskId = it.subtaskId,
                        taskListId = it.taskListId,
                        googleTaskId = it.googleTaskId,
                        lastSyncedTitle = it.lastSyncedTitle,
                        lastSyncedDueIso = it.lastSyncedDueIso,
                        lastSyncedDone = it.lastSyncedDone,
                        lastSyncedLocalUpdatedAt = it.lastSyncedLocalUpdatedAt,
                        lastSyncedRemoteUpdatedAt = it.lastSyncedRemoteUpdatedAt,
                    )
                }
            if (validMappings.isNotEmpty()) {
                agendaDao.upsertGoogleTaskSyncs(validMappings)
            }
        }
    }

    private fun AgendaDrivePayload.isEmpty(): Boolean =
        templates.isEmpty() &&
            magnetInstances.isEmpty() &&
            tasks.isEmpty() &&
            weekMetas.isEmpty() &&
            pinnedNotes.isEmpty() &&
            eventNoteLinks.isEmpty() &&
            googleTaskMappings.isEmpty()
}
