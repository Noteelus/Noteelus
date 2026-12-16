package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.data.drive.DRIVE_AGENDA_FILE_NAME
import com.melanoxy.noteelus.data.drive.DRIVE_KIND
import com.melanoxy.noteelus.data.drive.DRIVE_KIND_AGENDA
import com.melanoxy.noteelus.data.drive.DRIVE_UUID
import com.melanoxy.noteelus.data.drive.DriveAccount
import com.melanoxy.noteelus.data.drive.DriveAuth
import com.melanoxy.noteelus.data.drive.DriveClient
import com.melanoxy.noteelus.data.drive.DriveFile
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaEventNoteLinkEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaGoogleTaskSyncEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaMagnetInstanceEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaMagnetTemplateEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaPinnedNoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaTaskEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaWeekMetaEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.isLanSpace
import com.melanoxy.noteelus.data.local.domain.entities.space.syncUuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock

private const val AGENDA_SCHEMA_VERSION = 1
private const val TOMBSTONE_RETENTION_MILLIS = 90L * 24 * 60 * 60 * 1000L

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

/**
 * Deterministic per-element Last-Write-Wins merge (`updatedAt` descending, tombstone wins ties).
 */
fun mergeAgendaPayloads(
    local: AgendaDrivePayload,
    remote: AgendaDrivePayload,
): AgendaDrivePayload = AgendaDrivePayload(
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
    tasks = mergeByKey(
        local.tasks,
        remote.tasks,
        keyOf = { it.uuid },
        updatedAtOf = { it.updatedAt },
        isDeleted = { it.deletedAt != null },
    ),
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
    googleTaskMappings = mergeByKey(
        local.googleTaskMappings.map { it.copy(accountEmail = it.accountEmail.lowercase()) },
        remote.googleTaskMappings.map { it.copy(accountEmail = it.accountEmail.lowercase()) },
        keyOf = { "${it.accountEmail.lowercase()}|${it.localKey}" },
        updatedAtOf = { maxOf(it.lastSyncedRemoteUpdatedAt, it.lastSyncedLocalUpdatedAt) },
        isDeleted = { false },
    ),
)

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
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.System,
    private val isHeld: () -> Boolean = { false },
    private val debounceMillis: Long = 2_000L,
) {
    private val agendaDao = database.agendaDao()
    private val driveDao = database.driveDao()
    private val spaceDao = database.spaceDao()
    private val syncMutex = Mutex()
    private var scheduledJob: Job? = null

    fun scheduleSync() {
        scheduledJob?.cancel()
        scheduledJob = scope.launch {
            delay(debounceMillis)
            try {
                syncAllAccounts()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    suspend fun syncAllAccounts() = syncMutex.withLock {
        if (isHeld()) return@withLock
        val spaces = spaceDao.liveSpaces().filterNot { it.isLanSpace }
        if (spaces.isEmpty()) return@withLock

        val primaryAccount = auth.account.value
        val primaryEmail = (primaryAccount as? DriveAccount.SignedIn)?.email

        for (space in spaces) {
            val targetEmail = space.driveAccountEmail?.takeIf { it.isNotBlank() }
            val (accountKey, accountAuth) = if (targetEmail == null || (primaryEmail != null && targetEmail.equals(primaryEmail, ignoreCase = true))) {
                if (primaryAccount !is DriveAccount.SignedIn) continue
                "" to auth
            } else {
                val secAuth = auth.authForSecondary(targetEmail) ?: continue
                if (secAuth.account.value !is DriveAccount.SignedIn) continue
                targetEmail.lowercase() to secAuth
            }
            syncSpaceWithAccount(space, accountKey, accountAuth)
        }
    }

    private suspend fun syncSpaceWithAccount(
        space: SpaceEntity,
        accountKey: String,
        accountAuth: DriveAuth,
    ) {
        val spaceSync = driveDao.spaceSyncRows(accountKey).firstOrNull { it.uuid == space.syncUuid } ?: return
        val spaceFolderId = spaceSync.fileId.takeIf { it.isNotBlank() } ?: return
        val accountDrive = if (accountKey.isEmpty()) drive else drive.withAuth(accountAuth)

        val cutoff = clock.now().toEpochMilliseconds() - TOMBSTONE_RETENTION_MILLIS
        agendaDao.purgeDeletedTemplates(space.id, cutoff)
        agendaDao.purgeDeletedMagnetInstances(space.id, cutoff)
        agendaDao.purgeDeletedTasks(space.id, cutoff)
        agendaDao.purgeDeletedPinnedNotes(space.id, cutoff)
        agendaDao.purgeDeletedEventNoteLinks(space.id, cutoff)

        val localPayload = readLocalPayload(space.id)

        val remoteFile: DriveFile? = accountDrive.listAgendaFiles(spaceFolderId).firstOrNull()

        val remotePayload: AgendaDrivePayload? = remoteFile?.let { file ->
            val raw = runCatching { accountDrive.download(file.id) }.getOrNull() ?: return@let null
            runCatching { agendaJson.decodeFromString<AgendaDrivePayload>(raw) }.getOrNull()
        }

        if (remotePayload == null && localPayload.isEmpty()) return

        val merged = if (remotePayload != null) {
            mergeAgendaPayloads(localPayload, remotePayload)
        } else {
            localPayload
        }

        if (merged != localPayload) {
            writeMergedToLocal(space.id, merged)
        }

        if (remoteFile == null || merged != remotePayload) {
            val encoded = agendaJson.encodeToString(AgendaDrivePayload.serializer(), merged)
            val props = mapOf(
                DRIVE_KIND to DRIVE_KIND_AGENDA,
                DRIVE_UUID to space.syncUuid,
            )
            if (remoteFile == null) {
                accountDrive.createFile(
                    name = DRIVE_AGENDA_FILE_NAME,
                    parentId = spaceFolderId,
                    appProperties = props,
                    content = encoded,
                    mimeType = "application/json",
                )
            } else {
                accountDrive.update(
                    fileId = remoteFile.id,
                    appProperties = props,
                    content = encoded,
                    mimeType = "application/json",
                )
            }
        }
    }

    private suspend fun readLocalPayload(spaceId: Long): AgendaDrivePayload {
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
                AgendaTaskDto(
                    uuid = it.uuid,
                    dateIso = it.dateIso,
                    weekIso = it.weekIso,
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
                    boardStatus = it.boardStatus,
                    dueDateIso = it.dueDateIso,
                    completedAt = it.completedAt,
                    subtasksJson = it.subtasksJson,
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
                payload.tasks.map {
                    val normalizedBoardStatus = when {
                        it.boardStatus != null -> it.boardStatus
                        it.dateIso == null -> if (it.done) AgendaBoardStatus.DONE.wire else AgendaBoardStatus.TODO.wire
                        else -> null
                    }
                    val normalizedCompletedAt = when {
                        it.completedAt != null -> it.completedAt
                        it.done && normalizedBoardStatus != null -> it.updatedAt
                        else -> null
                    }
                    AgendaTaskEntity(
                        uuid = it.uuid,
                        spaceId = spaceId,
                        dateIso = it.dateIso,
                        weekIso = it.weekIso,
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
                        boardStatus = normalizedBoardStatus,
                        dueDateIso = it.dueDateIso,
                        completedAt = normalizedCompletedAt,
                        subtasksJson = it.subtasksJson,
                        remindersEnabled = it.remindersEnabled,
                    )
                }
            )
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
