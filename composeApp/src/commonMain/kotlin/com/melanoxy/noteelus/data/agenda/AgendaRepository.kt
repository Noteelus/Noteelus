package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.data.local.dao.AgendaDao
import com.melanoxy.noteelus.data.local.dao.ContainerDao
import com.melanoxy.noteelus.data.local.dao.DocumentFileDao
import com.melanoxy.noteelus.data.local.dao.FolderDao
import com.melanoxy.noteelus.data.local.dao.NoteDao
import com.melanoxy.noteelus.data.local.domain.entities.documentFile.DocumentFileEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaCalendarEventCacheEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaEventNoteLinkEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaMagnetInstanceEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaMagnetTemplateEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaPinnedNoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaTaskEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaWeekMetaEntity
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.data.vault.isAStoredName
import com.melanoxy.noteelus.notee.noteeMapEmbedsIn
import com.melanoxy.noteelus.notee.readNoteeEmbeds
import com.melanoxy.noteelus.utils.getString
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.agenda_default_magnet_chores
import noteelus.composeapp.generated.resources.agenda_default_magnet_doctor
import noteelus.composeapp.generated.resources.agenda_default_magnet_focus
import noteelus.composeapp.generated.resources.agenda_default_magnet_groceries
import noteelus.composeapp.generated.resources.agenda_default_magnet_laundry
import noteelus.composeapp.generated.resources.agenda_default_magnet_remote
import noteelus.composeapp.generated.resources.agenda_default_magnet_restaurant
import noteelus.composeapp.generated.resources.agenda_default_magnet_sport
import noteelus.composeapp.generated.resources.agenda_encrypted_note_placeholder
import org.jetbrains.compose.resources.StringResource
import kotlin.time.Clock
import kotlin.uuid.Uuid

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

data class AgendaSubtaskView(
    val subtask: AgendaSubtask,
    val linkedNoteId: Long?,
    val linkedNoteTitle: String?,
    val linkedNoteIcon: String? = null,
    val linkedAttachment: AgendaResolvedAttachmentInfo? = null,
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
        AgendaSubtaskView(
            subtask = subtask,
            linkedNoteId = resolved?.noteId,
            linkedNoteTitle = resolved?.title,
            linkedNoteIcon = resolved?.icon,
            linkedAttachment = resolvedAtt,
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

internal const val BOARD_DONE_ARCHIVE_AFTER_MS = 7L * 24 * 60 * 60 * 1000L

data class AgendaWeekSnapshot(
    val weekStart: AgendaDate,
    val weekIso: String,
    val templates: List<AgendaMagnetTemplateEntity>,
    val magnetInstancesByDay: Map<String, List<AgendaMagnetInstanceView>>,
    val dayTasksByDay: Map<String, List<AgendaTaskView>>,
    val weeklyTasks: List<AgendaTaskView>,
    val rolloverOpenTasks: List<AgendaTaskView>,
    val rolloverDismissed: Boolean,
    val weeklyGoal: String,
    val pinnedNotes: List<AgendaPinnedNoteView>,
    val dayNotesByDay: Map<String, List<AgendaPinnedNoteView>> = emptyMap(),
    val daySubtasksByDay: Map<String, List<AgendaScheduledSubtaskView>> = emptyMap(),
    val eventsByDay: Map<String, List<AgendaCalendarEventView>>,
    val boardTodoTasks: List<AgendaTaskView> = emptyList(),
    val boardWaitingTasks: List<AgendaTaskView> = emptyList(),
    val boardDoneTasks: List<AgendaTaskView> = emptyList(),
    val boardExpiredTasks: List<AgendaTaskView> = emptyList(),
    val boardArchivedTasks: List<AgendaTaskView> = emptyList(),
)

private data class DefaultMagnetSeed(
    val key: String,
    val labelRes: StringResource,
    val fallbackLabel: String,
    val iconKey: String,
    val color: ContainerColor,
)

private val DEFAULT_MAGNET_SEEDS = listOf(
    DefaultMagnetSeed("sport", Res.string.agenda_default_magnet_sport, "Sport", "run", ContainerColor.Green),
    DefaultMagnetSeed("courses", Res.string.agenda_default_magnet_groceries, "Courses", "shopping_cart", ContainerColor.Gold),
    DefaultMagnetSeed("remote", Res.string.agenda_default_magnet_remote, "Télétravail", "home", ContainerColor.Blue),
    DefaultMagnetSeed("medecin", Res.string.agenda_default_magnet_doctor, "Médecin", "stethoscope", ContainerColor.Coral),
    DefaultMagnetSeed("lessive", Res.string.agenda_default_magnet_laundry, "Lessive", "laundry", ContainerColor.Violet),
    DefaultMagnetSeed("resto", Res.string.agenda_default_magnet_restaurant, "Resto", "utensils", ContainerColor.Coral),
    DefaultMagnetSeed("focus", Res.string.agenda_default_magnet_focus, "Focus", "target", ContainerColor.Blue),
    DefaultMagnetSeed("menage", Res.string.agenda_default_magnet_chores, "Ménage", "broom", ContainerColor.Grey),
)

class AgendaRepository(
    private val agendaDao: AgendaDao,
    private val noteDao: NoteDao,
    private val folderDao: FolderDao,
    private val containerDao: ContainerDao,
    private val vault: ContainerVault? = null,
    private val clock: Clock = Clock.System,
    private val onMutated: () -> Unit = {},
    private val documentFileDao: DocumentFileDao? = null,
) {

    private fun nowMs(): Long = clock.now().toEpochMilliseconds()

    suspend fun ensureDefaultTemplates(spaceId: Long) {
        if (spaceId <= 0L) return
        if (agendaDao.templateCountForSpace(spaceId) > 0) return
        val now = nowMs()
        val seeds = DEFAULT_MAGNET_SEEDS.mapIndexed { index, seed ->
            val label = runCatching { getString(seed.labelRes) }.getOrDefault(seed.fallbackLabel)
            AgendaMagnetTemplateEntity(
                uuid = "default:$spaceId:${seed.key}",
                spaceId = spaceId,
                label = label,
                iconKey = seed.iconKey,
                color = seed.color.name,
                position = index,
                defaultRecurrenceMask = 0,
                updatedAt = now,
                deletedAt = null,
            )
        }
        agendaDao.upsertTemplates(seeds)
    }

    suspend fun ensureRecurringMagnetsForWeek(spaceId: Long, weekStart: AgendaDate) {
        if (spaceId <= 0L) return
        val templates = agendaDao.allTemplatesForSpace(spaceId)
            .filter { it.deletedAt == null && it.defaultRecurrenceMask != 0 }
        if (templates.isEmpty()) return
        val days = weekStart.weekDays()
        val existingByUuid = agendaDao.allMagnetInstancesForSpace(spaceId).associateBy { it.uuid }
        val toInsert = mutableListOf<AgendaMagnetInstanceEntity>()
        val now = nowMs()
        for (template in templates) {
            for (day in days) {
                if (!template.defaultRecurrenceMask.isDaySelected(day)) continue
                val dateIso = day.toIso()
                val deterministicUuid = "rec:$spaceId:${template.uuid}:$dateIso"
                if (deterministicUuid in existingByUuid) continue
                toInsert += AgendaMagnetInstanceEntity(
                    uuid = deterministicUuid,
                    spaceId = spaceId,
                    templateUuid = template.uuid,
                    dateIso = dateIso,
                    detail = "",
                    done = false,
                    recurrenceMask = template.defaultRecurrenceMask,
                    promotedGoogleEventId = null,
                    position = template.position,
                    updatedAt = now,
                    deletedAt = null,
                )
            }
        }
        if (toInsert.isNotEmpty()) {
            agendaDao.upsertMagnetInstances(toInsert)
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun observeWeekSnapshot(
        spaceIds: List<Long>,
        primarySpaceId: Long,
        weekStart: AgendaDate,
        today: AgendaDate? = null,
    ): Flow<AgendaWeekSnapshot> {
        val safeIds = if (spaceIds.isEmpty()) listOf(-1L) else spaceIds
        val weekDays = weekStart.weekDays()
        val startIso = weekDays.first().toIso()
        val endIso = weekDays.last().toIso()
        val weekIso = weekStart.isoWeekKey()
        val prevStart = weekStart.minusDays(7)
        val prevEnd = weekStart.minusDays(1)
        val prevWeekIso = prevStart.isoWeekKey()
        val startMs = weekDays.first().toLocalEpochMillis(0, 0) - 86_400_000L
        val endMs = weekDays.last().plusDays(1).toLocalEpochMillis(23, 59) + 86_400_000L

        val vaultStateFlow: Flow<Set<String>> =
            vault?.state?.map { it.open } ?: flowOf(emptySet())
        val documentFilesFlow: Flow<List<DocumentFileEntity>> =
            documentFileDao?.getAllDocumentFilesFlow() ?: flowOf(emptyList())

        val agendaDataFlow = combine(
            agendaDao.observeTemplates(safeIds),
            agendaDao.observeMagnetInstancesInRange(safeIds, startIso, endIso),
            agendaDao.observeDayTasksInRange(safeIds, startIso, endIso),
            agendaDao.observeWeeklyTasks(safeIds, weekIso),
            agendaDao.observeOpenTasksInWeek(safeIds, prevStart.toIso(), prevEnd.toIso(), prevWeekIso),
            agendaDao.observeWeekMeta(safeIds, weekIso),
            agendaDao.observePinnedNotes(safeIds),
            agendaDao.observeDayNotesInRange(safeIds, startIso, endIso),
            agendaDao.observeCalendarEventsInRange(safeIds, startMs, endMs),
            agendaDao.observeEventNoteLinks(safeIds),
            agendaDao.observeBoardTasks(safeIds),
        ) { values ->
            AgendaRawTables(
                templates = values[0] as List<AgendaMagnetTemplateEntity>,
                instances = values[1] as List<AgendaMagnetInstanceEntity>,
                dayTasks = values[2] as List<AgendaTaskEntity>,
                weeklyTasks = values[3] as List<AgendaTaskEntity>,
                rolloverOpenTasks = values[4] as List<AgendaTaskEntity>,
                weekMetas = values[5] as List<AgendaWeekMetaEntity>,
                pinnedNotes = values[6] as List<AgendaPinnedNoteEntity>,
                dayNotes = values[7] as List<AgendaPinnedNoteEntity>,
                calendarEvents = values[8] as List<AgendaCalendarEventCacheEntity>,
                eventNoteLinks = values[9] as List<AgendaEventNoteLinkEntity>,
                boardTasks = values[10] as List<AgendaTaskEntity>,
            )
        }

        val notesGraphFlow = combine(
            containerDao.liveNotesFlow(),
            folderDao.getAllFoldersFlow(),
            containerDao.getAllContainersFlow(),
            documentFilesFlow,
            vaultStateFlow,
        ) { notes, folders, containers, docFiles, openUuids ->
            buildNotesGraph(notes, folders, containers, docFiles, openUuids)
        }

        return combine(agendaDataFlow, notesGraphFlow) { raw, graph ->
            val templateMap = raw.templates.associateBy { it.uuid }
            val instancesByDay = raw.instances
                .map { AgendaMagnetInstanceView(it, templateMap[it.templateUuid]) }
                .groupBy { it.instance.dateIso }

            val now = nowMs()
            val todayIso = (today ?: AgendaDate.fromEpochMillisToLocalDateTime(now).date).toIso()

            val boardTodo = mutableListOf<AgendaTaskView>()
            val boardWaiting = mutableListOf<AgendaTaskView>()
            val boardDone = mutableListOf<AgendaTaskView>()
            val boardExpired = mutableListOf<AgendaTaskView>()
            val boardArchived = mutableListOf<AgendaTaskView>()

            val mergedDayTasks = linkedMapOf<String, MutableList<AgendaTaskView>>()
            val seenDayTaskUuids = hashSetOf<String>()
            val mergedDaySubtasks = linkedMapOf<String, MutableList<AgendaScheduledSubtaskView>>()
            val seenDaySubtaskKeys = hashSetOf<String>()
            fun collectScheduledSubtasks(view: AgendaTaskView) {
                for (sv in view.subtaskViews) {
                    val subDate = sv.subtask.dueDateIso ?: continue
                    if (subDate < startIso || subDate > endIso) continue
                    val key = "${view.task.uuid}|${sv.subtask.id}"
                    if (!seenDaySubtaskKeys.add(key)) continue
                    mergedDaySubtasks.getOrPut(subDate) { mutableListOf() }.add(
                        AgendaScheduledSubtaskView(
                            parentTaskUuid = view.task.uuid,
                            parentTaskTitle = view.task.title,
                            parentTaskPriority = view.task.priority,
                            parentTaskBoardStatus = view.task.boardStatus,
                            subtaskView = sv,
                        )
                    )
                }
            }
            for (dayTask in raw.dayTasks) {
                val iso = dayTask.dateIso.orEmpty()
                seenDayTaskUuids += dayTask.uuid
                val view = toTaskView(dayTask, graph)
                mergedDayTasks.getOrPut(iso) { mutableListOf() }.add(view)
                collectScheduledSubtasks(view)
            }

            for (task in raw.boardTasks) {
                val status = AgendaBoardStatus.fromWire(task.boardStatus)
                    ?: if (task.done) AgendaBoardStatus.DONE else AgendaBoardStatus.TODO
                val isDone = task.done || status == AgendaBoardStatus.DONE
                val view = toTaskView(task, graph)
                val archived = if (isDone) {
                    val doneAt = task.completedAt ?: task.updatedAt
                    doneAt > 0L && (now - doneAt) > BOARD_DONE_ARCHIVE_AFTER_MS
                } else {
                    false
                }

                if (isDone) {
                    if (archived) boardArchived += view else boardDone += view
                } else if (task.dueDateIso != null && task.dueDateIso < todayIso) {
                    boardExpired += view
                } else if (status == AgendaBoardStatus.WAITING) {
                    boardWaiting += view
                } else {
                    boardTodo += view
                }

                if (!archived) {
                    collectScheduledSubtasks(view)
                }

                val dueIso = task.dueDateIso
                if (!archived && dueIso != null && dueIso >= startIso && dueIso <= endIso && task.uuid !in seenDayTaskUuids) {
                    seenDayTaskUuids += task.uuid
                    mergedDayTasks.getOrPut(dueIso) { mutableListOf() }.add(view)
                }
            }

            val dayTaskComparator = compareBy<AgendaTaskView>(
                { it.task.done },
                { !it.task.priority },
                { it.task.position },
                { it.task.updatedAt },
            )
            val dayTasksByDay = mergedDayTasks.mapValues { (_, list) -> list.sortedWith(dayTaskComparator) }
            val daySubtaskComparator = compareBy<AgendaScheduledSubtaskView>(
                { it.subtaskView.subtask.done },
                { !it.parentTaskPriority },
                { it.parentTaskTitle.lowercase() },
            )
            val daySubtasksByDay = mergedDaySubtasks.mapValues { (_, list) -> list.sortedWith(daySubtaskComparator) }

            val openBoardComparator = compareBy<AgendaTaskView>(
                { !it.task.priority },
                { it.task.dueDateIso == null },
                { it.task.dueDateIso.orEmpty() },
                { it.task.position },
                { -it.task.updatedAt },
            )
            val doneBoardComparator = compareByDescending<AgendaTaskView> { it.task.completedAt ?: it.task.updatedAt }
            val expiredBoardComparator = compareByDescending<AgendaTaskView> { it.task.dueDateIso.orEmpty() }
                .thenBy { !it.task.priority }
                .thenByDescending { it.task.updatedAt }

            val weeklyTasks = raw.weeklyTasks.map { toTaskView(it, graph) }
            val rolloverTasks = raw.rolloverOpenTasks.map { toTaskView(it, graph) }

            val primaryMeta = raw.weekMetas.firstOrNull { it.spaceId == primarySpaceId }
                ?: raw.weekMetas.firstOrNull()
            val allDismissed = raw.weekMetas.isNotEmpty() && raw.weekMetas.all { it.rolloverDismissed }

            val pinnedViews = raw.pinnedNotes.map { toPinnedView(it, graph) }
            val dayNotesByDay = raw.dayNotes
                .map { toPinnedView(it, graph) }
                .groupBy { it.pinned.dateIso.orEmpty() }

            val linksByEventKey = raw.eventNoteLinks.associateBy { "${it.spaceId}|${it.calendarId}|${it.eventId}" }
            val linksBySpaceAndEventId = raw.eventNoteLinks.associateBy { "${it.spaceId}|${it.eventId}" }
            val eventsByDay = linkedMapOf<String, MutableList<AgendaCalendarEventView>>()
            for (ev in raw.calendarEvents) {
                val link = linksByEventKey["${ev.spaceId}|${ev.calendarId}|${ev.eventId}"]
                    ?: linksBySpaceAndEventId["${ev.spaceId}|${ev.eventId}"]
                val resolved = link?.noteUuid?.let { graph.resolveNote(it) }
                for (day in weekDays) {
                    val dayEvent = eventOccurrenceOnDay(ev, day) ?: continue
                    val view = AgendaCalendarEventView(
                        event = dayEvent,
                        linkedNoteId = resolved?.noteId,
                        linkedNoteTitle = resolved?.title,
                        linkedNoteUuid = if (resolved != null) link.noteUuid else null,
                        linkedNoteIcon = resolved?.icon,
                    )
                    eventsByDay.getOrPut(day.toIso()) { mutableListOf() }.add(view)
                }
            }

            AgendaWeekSnapshot(
                weekStart = weekStart,
                weekIso = weekIso,
                templates = deduplicateDockTemplates(raw.templates, primarySpaceId),
                magnetInstancesByDay = instancesByDay,
                dayTasksByDay = dayTasksByDay,
                weeklyTasks = weeklyTasks,
                rolloverOpenTasks = rolloverTasks,
                rolloverDismissed = allDismissed,
                weeklyGoal = primaryMeta?.goalText.orEmpty(),
                pinnedNotes = pinnedViews,
                dayNotesByDay = dayNotesByDay,
                daySubtasksByDay = daySubtasksByDay,
                eventsByDay = eventsByDay,
                boardTodoTasks = boardTodo.sortedWith(openBoardComparator),
                boardWaitingTasks = boardWaiting.sortedWith(openBoardComparator),
                boardDoneTasks = boardDone.sortedWith(doneBoardComparator),
                boardExpiredTasks = boardExpired.sortedWith(expiredBoardComparator),
                boardArchivedTasks = boardArchived.sortedWith(doneBoardComparator),
            )
        }
    }

    fun observeLinkableNotes(spaceIds: List<Long>): Flow<List<AgendaLinkableNote>> {
        val allowed = spaceIds.toSet()
        val vaultStateFlow: Flow<Set<String>> =
            vault?.state?.map { it.open } ?: flowOf(emptySet())
        return combine(
            containerDao.liveNotesFlow(),
            folderDao.getAllFoldersFlow(),
            containerDao.getAllContainersFlow(),
            vaultStateFlow,
        ) { notes, folders, containers, openContainerUuids ->
            val unlockedNotesById = collectUnlockedSealedNotes(containers, openContainerUuids)
            val containerById = containers.associateBy { it.id }
            val folderById = folders.associateBy { it.id }
            notes.mapNotNull { note ->
                if (note.deletedAt != null) return@mapNotNull null
                val folder = note.folderId?.let { folderById[it] }
                val containerId = folder?.containerId ?: note.containerId
                val container = containerId?.let { containerById[it] }
                if (container?.isKeychain == true) return@mapNotNull null
                val isSealed = note.sealedHead != null || container?.isEncrypted == true
                if (isSealed && container?.uuid !in openContainerUuids) return@mapNotNull null
                val spaceId = container?.spaceId ?: folder?.spaceId ?: return@mapNotNull null
                if (spaceId !in allowed) return@mapNotNull null
                val title = resolveClearNoteTitle(note, isSealed, unlockedNotesById) ?: return@mapNotNull null
                AgendaLinkableNote(
                    noteId = note.id,
                    noteUuid = note.uuid,
                    spaceId = spaceId,
                    title = title,
                )
            }.sortedBy { it.title.lowercase() }
        }
    }

    fun observeLinkableAttachments(spaceIds: List<Long>): Flow<List<AgendaLinkableAttachment>> {
        val allowed = spaceIds.toSet()
        val vaultStateFlow: Flow<Set<String>> =
            vault?.state?.map { it.open } ?: flowOf(emptySet())
        val documentFilesFlow: Flow<List<DocumentFileEntity>> =
            documentFileDao?.getAllDocumentFilesFlow() ?: flowOf(emptyList())
        return combine(
            containerDao.liveNotesFlow(),
            folderDao.getAllFoldersFlow(),
            containerDao.getAllContainersFlow(),
            documentFilesFlow,
            vaultStateFlow,
        ) { notes, folders, containers, docFiles, openContainerUuids ->
            val graph = buildNotesGraph(notes, folders, containers, docFiles, openContainerUuids)
            graph.linkableAttachments(allowed)
        }
    }

    // ---- Template CRUD ----
    suspend fun createMagnetTemplate(
        spaceId: Long,
        label: String,
        iconKey: String,
        color: ContainerColor,
        defaultRecurrenceMask: Int = 0,
    ): String {
        val uuid = Uuid.random().toString()
        val existing = agendaDao.allTemplatesForSpace(spaceId).filter { it.deletedAt == null }
        val nextPos = (existing.maxOfOrNull { it.position } ?: -1) + 1
        agendaDao.upsertTemplate(
            AgendaMagnetTemplateEntity(
                uuid = uuid,
                spaceId = spaceId,
                label = label.trim(),
                iconKey = iconKey,
                color = color.name,
                position = nextPos,
                defaultRecurrenceMask = defaultRecurrenceMask,
                updatedAt = nowMs(),
            )
        )
        onMutated()
        return uuid
    }

    suspend fun updateMagnetTemplate(
        uuid: String,
        label: String,
        iconKey: String,
        color: ContainerColor,
        defaultRecurrenceMask: Int,
    ) {
        val current = agendaDao.templateByUuid(uuid) ?: return
        agendaDao.upsertTemplate(
            current.copy(
                label = label.trim(),
                iconKey = iconKey,
                color = color.name,
                defaultRecurrenceMask = defaultRecurrenceMask,
                updatedAt = nowMs(),
            )
        )
        onMutated()
    }

    suspend fun deleteMagnetTemplate(uuid: String) {
        val current = agendaDao.templateByUuid(uuid) ?: return
        val now = nowMs()
        agendaDao.upsertTemplate(current.copy(deletedAt = now, updatedAt = now))
        onMutated()
    }

    /** Soft-deletes unused seeded `default:<sid>:*` templates on secondary spaces so the global dock has no duplicates. */
    suspend fun cleanupDuplicateDefaultTemplates(allSpaceIds: List<Long>, primarySpaceId: Long) {
        if (primarySpaceId <= 0L) return
        val toDelete = mutableListOf<AgendaMagnetTemplateEntity>()
        val now = nowMs()
        for (sid in allSpaceIds) {
            if (sid <= 0L || sid == primarySpaceId) continue
            val prefix = "default:$sid:"
            val templates = agendaDao.allTemplatesForSpace(sid)
            if (templates.none { it.deletedAt == null && it.uuid.startsWith(prefix) }) continue
            val usedUuids = agendaDao.allMagnetInstancesForSpace(sid)
                .asSequence()
                .filter { it.deletedAt == null }
                .map { it.templateUuid }
                .toSet()
            templates.filter { it.deletedAt == null && it.uuid.startsWith(prefix) && it.uuid !in usedUuids }
                .forEach { tmpl -> toDelete += tmpl.copy(deletedAt = now, updatedAt = now) }
        }
        if (toDelete.isNotEmpty()) {
            agendaDao.upsertTemplates(toDelete)
            onMutated()
        }
    }

    // ---- Magnet Instance CRUD ----
    suspend fun placeMagnet(
        spaceId: Long,
        templateUuid: String,
        dateIso: String,
        detail: String = "",
    ): String {
        val date = AgendaDate.parse(dateIso)
        val dayBit = date?.dayBit ?: 0
        val template = agendaDao.templateByUuid(templateUuid)
        val deterministicUuid = "rec:$spaceId:$templateUuid:$dateIso"
        val existing = agendaDao.magnetInstanceByUuid(deterministicUuid)
        val uuid = if (existing == null || existing.deletedAt != null) {
            deterministicUuid
        } else {
            Uuid.random().toString()
        }
        val pos = agendaDao.nextMagnetInstancePosition(spaceId, dateIso)
        val now = nowMs()
        val newTmplMask = (template?.defaultRecurrenceMask ?: 0) or dayBit
        agendaDao.upsertMagnetInstance(
            AgendaMagnetInstanceEntity(
                uuid = uuid,
                spaceId = spaceId,
                templateUuid = templateUuid,
                dateIso = dateIso,
                detail = detail.trim(),
                done = false,
                recurrenceMask = newTmplMask,
                promotedGoogleEventId = null,
                position = pos,
                updatedAt = now,
                deletedAt = null,
            )
        )
        if (template != null && dayBit != 0) {
            if ((template.defaultRecurrenceMask and dayBit) == 0) {
                agendaDao.upsertTemplate(
                    template.copy(defaultRecurrenceMask = newTmplMask, updatedAt = now)
                )
            }
            untombstoneFutureRecurringInstances(spaceId, templateUuid, dateIso, dayBit, newTmplMask, now)
        }
        onMutated()
        return uuid
    }

    suspend fun magnetInstanceSpaceId(instanceUuid: String): Long? =
        agendaDao.magnetInstanceByUuid(instanceUuid)?.takeIf { it.deletedAt == null }?.spaceId

    suspend fun setMagnetDone(instanceUuid: String, done: Boolean) {
        val current = agendaDao.magnetInstanceByUuid(instanceUuid) ?: return
        if (current.done == done) return
        agendaDao.upsertMagnetInstance(current.copy(done = done, updatedAt = nowMs()))
        onMutated()
    }

    suspend fun toggleMagnetDone(instanceUuid: String) {
        val current = agendaDao.magnetInstanceByUuid(instanceUuid) ?: return
        agendaDao.upsertMagnetInstance(current.copy(done = !current.done, updatedAt = nowMs()))
        onMutated()
    }

    suspend fun updateMagnetDetail(instanceUuid: String, detail: String) {
        val current = agendaDao.magnetInstanceByUuid(instanceUuid) ?: return
        agendaDao.upsertMagnetInstance(current.copy(detail = detail.trim(), updatedAt = nowMs()))
        onMutated()
    }

    suspend fun setMagnetWeeklyRecurrence(instanceUuid: String, recurring: Boolean) {
        val current = agendaDao.magnetInstanceByUuid(instanceUuid) ?: return
        val date = AgendaDate.parse(current.dateIso) ?: return
        val newMask = if (recurring) current.recurrenceMask or date.dayBit else 0
        val now = nowMs()
        agendaDao.upsertMagnetInstance(current.copy(recurrenceMask = newMask, updatedAt = now))
        val template = agendaDao.templateByUuid(current.templateUuid)
        if (template != null) {
            val tmplMask = if (recurring) {
                template.defaultRecurrenceMask or date.dayBit
            } else {
                template.defaultRecurrenceMask and date.dayBit.inv()
            }
            agendaDao.upsertTemplate(template.copy(defaultRecurrenceMask = tmplMask, updatedAt = now))
            if (recurring) {
                untombstoneFutureRecurringInstances(
                    current.spaceId,
                    current.templateUuid,
                    current.dateIso,
                    date.dayBit,
                    tmplMask,
                    now,
                )
            }
        }
        if (!recurring) {
            tombstoneFutureUntouchedRecurringInstances(
                current.spaceId,
                current.templateUuid,
                current.dateIso,
                date.dayBit,
                now,
            )
        }
        onMutated()
    }

    suspend fun deleteMagnetInstance(instanceUuid: String) {
        val current = agendaDao.magnetInstanceByUuid(instanceUuid) ?: return
        val now = nowMs()
        agendaDao.upsertMagnetInstance(current.copy(deletedAt = now, updatedAt = now))
        if (current.recurrenceMask != 0) {
            val date = AgendaDate.parse(current.dateIso)
            if (date != null) {
                val template = agendaDao.templateByUuid(current.templateUuid)
                if (template != null && (template.defaultRecurrenceMask and date.dayBit) != 0) {
                    agendaDao.upsertTemplate(
                        template.copy(
                            defaultRecurrenceMask = template.defaultRecurrenceMask and date.dayBit.inv(),
                            updatedAt = now,
                        )
                    )
                }
                tombstoneFutureUntouchedRecurringInstances(
                    current.spaceId,
                    current.templateUuid,
                    current.dateIso,
                    date.dayBit,
                    now,
                )
            }
        }
        onMutated()
    }

    private suspend fun untombstoneFutureRecurringInstances(
        spaceId: Long,
        templateUuid: String,
        afterDateIso: String,
        dayBit: Int,
        recurrenceMask: Int,
        now: Long,
    ) {
        val toRestore = agendaDao.allMagnetInstancesForSpace(spaceId).filter { inst ->
            inst.uuid.startsWith("rec:") &&
                inst.templateUuid == templateUuid &&
                inst.deletedAt != null &&
                inst.dateIso > afterDateIso &&
                AgendaDate.parse(inst.dateIso)?.dayBit == dayBit
        }.map { inst ->
            inst.copy(
                deletedAt = null,
                done = false,
                recurrenceMask = recurrenceMask,
                updatedAt = now,
            )
        }
        if (toRestore.isNotEmpty()) {
            agendaDao.upsertMagnetInstances(toRestore)
        }
    }

    private suspend fun tombstoneFutureUntouchedRecurringInstances(
        spaceId: Long,
        templateUuid: String,
        afterDateIso: String,
        dayBit: Int,
        now: Long,
    ) {
        val toTombstone = agendaDao.allMagnetInstancesForSpace(spaceId).filter { inst ->
            inst.uuid.startsWith("rec:") &&
                inst.templateUuid == templateUuid &&
                inst.deletedAt == null &&
                inst.dateIso > afterDateIso &&
                AgendaDate.parse(inst.dateIso)?.dayBit == dayBit &&
                !inst.done &&
                inst.detail.isBlank()
        }.map { inst ->
            inst.copy(deletedAt = now, updatedAt = now)
        }
        if (toTombstone.isNotEmpty()) {
            agendaDao.upsertMagnetInstances(toTombstone)
        }
    }

    suspend fun markMagnetPromoted(instanceUuid: String, googleEventId: String) {
        val current = agendaDao.magnetInstanceByUuid(instanceUuid) ?: return
        val now = nowMs()
        agendaDao.upsertMagnetInstance(
            current.copy(
                promotedGoogleEventId = googleEventId,
                deletedAt = now,
                updatedAt = now,
            )
        )
        onMutated()
    }

    // ---- Task CRUD ----
    suspend fun addDayTask(
        spaceId: Long,
        dateIso: String,
        title: String,
        priority: Boolean = false,
        linkedNoteUuid: String? = null,
        subtasks: List<AgendaSubtask> = emptyList(),
    ): String {
        val uuid = Uuid.random().toString()
        val weekIso = AgendaDate.parse(dateIso)?.isoWeekKey()
        val pos = agendaDao.nextTaskPosition(spaceId)
        agendaDao.upsertTask(
            AgendaTaskEntity(
                uuid = uuid,
                spaceId = spaceId,
                dateIso = dateIso,
                weekIso = weekIso,
                title = title.trim(),
                done = false,
                priority = priority,
                linkedNoteUuid = linkedNoteUuid,
                position = pos,
                updatedAt = nowMs(),
                subtasksJson = AgendaSubtaskCodec.encode(subtasks),
            )
        )
        onMutated()
        return uuid
    }

    suspend fun addWeeklyTask(
        spaceId: Long,
        weekIso: String,
        title: String,
        linkedNoteUuid: String? = null,
        subtasks: List<AgendaSubtask> = emptyList(),
    ): String {
        val uuid = Uuid.random().toString()
        val pos = agendaDao.nextTaskPosition(spaceId)
        agendaDao.upsertTask(
            AgendaTaskEntity(
                uuid = uuid,
                spaceId = spaceId,
                dateIso = null,
                weekIso = weekIso,
                title = title.trim(),
                done = false,
                priority = false,
                linkedNoteUuid = linkedNoteUuid,
                position = pos,
                updatedAt = nowMs(),
                boardStatus = AgendaBoardStatus.TODO.wire,
                subtasksJson = AgendaSubtaskCodec.encode(subtasks),
            )
        )
        onMutated()
        return uuid
    }

    suspend fun addBoardTask(
        spaceId: Long,
        title: String,
        status: AgendaBoardStatus = AgendaBoardStatus.TODO,
        priority: Boolean = false,
        dueDateIso: String? = null,
        linkedNoteUuid: String? = null,
        subtasks: List<AgendaSubtask> = emptyList(),
    ): String {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return ""
        val uuid = Uuid.random().toString()
        val pos = agendaDao.nextTaskPosition(spaceId)
        val now = nowMs()
        val isDone = status == AgendaBoardStatus.DONE
        agendaDao.upsertTask(
            AgendaTaskEntity(
                uuid = uuid,
                spaceId = spaceId,
                dateIso = null,
                weekIso = null,
                title = cleanTitle,
                done = isDone,
                priority = priority,
                linkedNoteUuid = linkedNoteUuid,
                position = pos,
                updatedAt = now,
                boardStatus = status.wire,
                dueDateIso = dueDateIso,
                completedAt = if (isDone) now else null,
                subtasksJson = AgendaSubtaskCodec.encode(subtasks),
            )
        )
        onMutated()
        return uuid
    }

    suspend fun setBoardTaskStatus(taskUuid: String, status: AgendaBoardStatus) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        val now = nowMs()
        val isDone = status == AgendaBoardStatus.DONE
        agendaDao.upsertTask(
            current.copy(
                done = isDone,
                boardStatus = status.wire,
                completedAt = if (isDone) (current.completedAt ?: now) else null,
                updatedAt = now,
            )
        )
        onMutated()
    }

    suspend fun setTaskDueDate(taskUuid: String, dueDateIso: String?) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        val now = nowMs()
        val nextBoardStatus = current.boardStatus
            ?: if (current.dateIso == null) {
                if (current.done) AgendaBoardStatus.DONE.wire else AgendaBoardStatus.TODO.wire
            } else {
                null
            }
        agendaDao.upsertTask(
            current.copy(
                dueDateIso = dueDateIso,
                boardStatus = nextBoardStatus,
                updatedAt = now,
            )
        )
        onMutated()
    }

    suspend fun updateBoardTask(
        taskUuid: String,
        title: String,
        priority: Boolean,
        status: AgendaBoardStatus,
        dueDateIso: String?,
        subtasks: List<AgendaSubtask>? = null,
    ) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        val now = nowMs()
        val isDone = status == AgendaBoardStatus.DONE
        agendaDao.upsertTask(
            current.copy(
                title = cleanTitle,
                priority = priority,
                done = isDone,
                boardStatus = status.wire,
                dueDateIso = dueDateIso,
                completedAt = if (isDone) (current.completedAt ?: now) else null,
                subtasksJson = if (subtasks != null) AgendaSubtaskCodec.encode(subtasks) else current.subtasksJson,
                updatedAt = now,
            )
        )
        onMutated()
    }

    suspend fun toggleTaskSubtask(taskUuid: String, subtaskId: String) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        val existing = AgendaSubtaskCodec.decode(current.subtasksJson)
        if (existing.none { it.id == subtaskId }) return
        val updated = existing.map { item ->
            if (item.id == subtaskId) item.copy(done = !item.done) else item
        }
        agendaDao.upsertTask(
            current.copy(
                subtasksJson = AgendaSubtaskCodec.encode(updated),
                updatedAt = nowMs(),
            )
        )
        onMutated()
    }

    suspend fun addTaskSubtask(taskUuid: String, title: String): String {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return ""
        val current = agendaDao.taskByUuid(taskUuid) ?: return ""
        val existing = AgendaSubtaskCodec.decode(current.subtasksJson)
        val id = Uuid.random().toString()
        val updated = existing + AgendaSubtask(id = id, title = cleanTitle, done = false)
        agendaDao.upsertTask(
            current.copy(
                subtasksJson = AgendaSubtaskCodec.encode(updated),
                updatedAt = nowMs(),
            )
        )
        onMutated()
        return id
    }

    suspend fun renameTaskSubtask(taskUuid: String, subtaskId: String, newTitle: String) {
        val cleanTitle = newTitle.trim()
        if (cleanTitle.isEmpty()) return
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        val existing = AgendaSubtaskCodec.decode(current.subtasksJson)
        val target = existing.firstOrNull { it.id == subtaskId } ?: return
        if (target.title == cleanTitle) return
        val updated = existing.map { item ->
            if (item.id == subtaskId) item.copy(title = cleanTitle) else item
        }
        agendaDao.upsertTask(
            current.copy(
                subtasksJson = AgendaSubtaskCodec.encode(updated),
                updatedAt = nowMs(),
            )
        )
        onMutated()
    }

    suspend fun deleteTaskSubtask(taskUuid: String, subtaskId: String) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        val existing = AgendaSubtaskCodec.decode(current.subtasksJson)
        val updated = existing.filterNot { it.id == subtaskId }
        if (updated.size == existing.size) return
        agendaDao.upsertTask(
            current.copy(
                subtasksJson = AgendaSubtaskCodec.encode(updated),
                updatedAt = nowMs(),
            )
        )
        onMutated()
    }

    suspend fun reorderTaskSubtasks(taskUuid: String, orderedSubtaskIds: List<String>) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        val existing = AgendaSubtaskCodec.decode(current.subtasksJson)
        val reordered = AgendaSubtaskCodec.reorderByIds(existing, orderedSubtaskIds)
        if (reordered == existing) return
        agendaDao.upsertTask(
            current.copy(
                subtasksJson = AgendaSubtaskCodec.encode(reordered),
                updatedAt = nowMs(),
            )
        )
        onMutated()
    }

    suspend fun setTaskSubtaskDueDate(taskUuid: String, subtaskId: String, dueDateIso: String?) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        val existing = AgendaSubtaskCodec.decode(current.subtasksJson)
        val cleanDate = dueDateIso?.trim()?.takeIf { it.isNotEmpty() }
        val target = existing.firstOrNull { it.id == subtaskId } ?: return
        if (target.dueDateIso == cleanDate) return
        val updated = existing.map { item ->
            if (item.id == subtaskId) item.copy(dueDateIso = cleanDate) else item
        }
        agendaDao.upsertTask(
            current.copy(
                subtasksJson = AgendaSubtaskCodec.encode(updated),
                updatedAt = nowMs(),
            )
        )
        onMutated()
    }

    suspend fun linkNoteToSubtask(taskUuid: String, subtaskId: String, noteUuid: String?) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        val existing = AgendaSubtaskCodec.decode(current.subtasksJson)
        val cleanNoteUuid = noteUuid?.trim()?.takeIf { it.isNotEmpty() }
        val target = existing.firstOrNull { it.id == subtaskId } ?: return
        if (target.linkedNoteUuid == cleanNoteUuid) return
        val updated = existing.map { item ->
            if (item.id == subtaskId) item.copy(linkedNoteUuid = cleanNoteUuid) else item
        }
        agendaDao.upsertTask(
            current.copy(
                subtasksJson = AgendaSubtaskCodec.encode(updated),
                updatedAt = nowMs(),
            )
        )
        onMutated()
    }

    suspend fun linkAttachmentToSubtask(
        taskUuid: String,
        subtaskId: String,
        storedName: String?,
        label: String? = null,
    ) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        val existing = AgendaSubtaskCodec.decode(current.subtasksJson)
        val cleanName = storedName?.trim()?.takeIf { it.isNotEmpty() }
        val cleanLabel = if (cleanName != null) label?.trim()?.takeIf { it.isNotEmpty() } else null
        val target = existing.firstOrNull { it.id == subtaskId } ?: return
        if (target.linkedAttachmentName == cleanName && target.linkedAttachmentLabel == cleanLabel) return
        val updated = existing.map { item ->
            if (item.id == subtaskId) {
                item.copy(linkedAttachmentName = cleanName, linkedAttachmentLabel = cleanLabel)
            } else {
                item
            }
        }
        agendaDao.upsertTask(
            current.copy(
                subtasksJson = AgendaSubtaskCodec.encode(updated),
                updatedAt = nowMs(),
            )
        )
        onMutated()
    }

    suspend fun archiveAllDoneBoardTasks(spaceIds: List<Long>): Int {
        if (spaceIds.isEmpty()) return 0
        val doneTasks = agendaDao.activeDoneBoardTasks(spaceIds)
        if (doneTasks.isEmpty()) return 0
        val now = nowMs()
        val archivedAt = now - (BOARD_DONE_ARCHIVE_AFTER_MS + 60_000L)
        val updated = doneTasks.mapNotNull { task ->
            val existingDoneAt = task.completedAt ?: task.updatedAt
            if (existingDoneAt > 0L && (now - existingDoneAt) > BOARD_DONE_ARCHIVE_AFTER_MS) {
                null
            } else {
                task.copy(
                    done = true,
                    boardStatus = AgendaBoardStatus.DONE.wire,
                    completedAt = archivedAt,
                    updatedAt = now,
                )
            }
        }
        if (updated.isEmpty()) return 0
        agendaDao.upsertTasks(updated)
        onMutated()
        return updated.size
    }

    suspend fun taskSpaceId(taskUuid: String): Long? =
        agendaDao.taskByUuid(taskUuid)?.takeIf { it.deletedAt == null }?.spaceId

    suspend fun setTaskDone(taskUuid: String, done: Boolean) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        if (current.done == done) return
        toggleTaskDone(taskUuid)
    }

    suspend fun setTaskPriority(taskUuid: String, priority: Boolean) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        if (current.priority == priority) return
        agendaDao.upsertTask(current.copy(priority = priority, updatedAt = nowMs()))
        onMutated()
    }

    suspend fun toggleTaskDone(taskUuid: String) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        val now = nowMs()
        val nextDone = !current.done
        val isBoardTask = current.boardStatus != null || current.dateIso == null
        val nextBoardStatus = when {
            !isBoardTask -> current.boardStatus
            nextDone -> AgendaBoardStatus.DONE.wire
            AgendaBoardStatus.fromWire(current.boardStatus) == AgendaBoardStatus.DONE || current.boardStatus == null ->
                AgendaBoardStatus.TODO.wire
            else -> current.boardStatus
        }
        agendaDao.upsertTask(
            current.copy(
                done = nextDone,
                boardStatus = nextBoardStatus,
                completedAt = if (nextDone) now else null,
                updatedAt = now,
            )
        )
        onMutated()
    }

    suspend fun toggleTaskPriority(taskUuid: String) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        agendaDao.upsertTask(current.copy(priority = !current.priority, updatedAt = nowMs()))
        onMutated()
    }

    suspend fun updateTaskTitle(taskUuid: String, title: String) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        agendaDao.upsertTask(current.copy(title = title.trim(), updatedAt = nowMs()))
        onMutated()
    }

    suspend fun linkNoteToTask(taskUuid: String, noteUuid: String?) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        agendaDao.upsertTask(current.copy(linkedNoteUuid = noteUuid, updatedAt = nowMs()))
        onMutated()
    }

    suspend fun linkAttachmentToTask(taskUuid: String, storedName: String?) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        val cleanName = storedName?.trim()?.takeIf { it.isNotEmpty() }
        if (current.linkedAttachmentName == cleanName) return
        agendaDao.upsertTask(current.copy(linkedAttachmentName = cleanName, updatedAt = nowMs()))
        onMutated()
    }

    suspend fun deleteTask(taskUuid: String) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        val now = nowMs()
        agendaDao.upsertTask(current.copy(deletedAt = now, updatedAt = now))
        onMutated()
    }

    suspend fun rolloverPreviousWeek(spaceIds: List<Long>, currentWeekStart: AgendaDate): Int {
        if (spaceIds.isEmpty()) return 0
        val prevStart = currentWeekStart.minusDays(7)
        val prevEnd = currentWeekStart.minusDays(1)
        val targetWeekIso = currentWeekStart.isoWeekKey()
        val openTasks = agendaDao.openTasksInWeek(
            spaceIds = spaceIds,
            prevStartIso = prevStart.toIso(),
            prevEndIso = prevEnd.toIso(),
            prevWeekIso = prevStart.isoWeekKey(),
        )
        if (openTasks.isEmpty()) return 0
        val now = nowMs()
        val updated = openTasks.map { task ->
            task.copy(
                dateIso = null,
                weekIso = targetWeekIso,
                updatedAt = now,
            )
        }
        agendaDao.upsertTasks(updated)
        onMutated()
        return updated.size
    }

    suspend fun dismissRollover(spaceIds: List<Long>, weekIso: String) {
        val now = nowMs()
        for (spaceId in spaceIds) {
            val current = agendaDao.weekMeta(spaceId, weekIso)
            agendaDao.upsertWeekMeta(
                AgendaWeekMetaEntity(
                    spaceId = spaceId,
                    weekIso = weekIso,
                    goalText = current?.goalText.orEmpty(),
                    rolloverDismissed = true,
                    updatedAt = now,
                )
            )
        }
        onMutated()
    }

    // ---- Week Goal ----
    suspend fun updateWeeklyGoal(spaceId: Long, weekIso: String, goalText: String) {
        val current = agendaDao.weekMeta(spaceId, weekIso)
        agendaDao.upsertWeekMeta(
            AgendaWeekMetaEntity(
                spaceId = spaceId,
                weekIso = weekIso,
                goalText = goalText.trim(),
                rolloverDismissed = current?.rolloverDismissed ?: false,
                updatedAt = nowMs(),
            )
        )
        onMutated()
    }

    // ---- Pinned Notes & Standalone Day Notes ----
    suspend fun pinNote(spaceId: Long, noteUuid: String) {
        val existing = agendaDao.activePinnedNote(spaceId, noteUuid)
        if (existing != null) return
        val all = agendaDao.allPinnedNotesForSpace(spaceId).filter { it.deletedAt == null && it.dateIso == null }
        val nextPos = (all.maxOfOrNull { it.position } ?: -1) + 1
        agendaDao.upsertPinnedNote(
            AgendaPinnedNoteEntity(
                uuid = Uuid.random().toString(),
                spaceId = spaceId,
                noteUuid = noteUuid,
                dateIso = null,
                position = nextPos,
                updatedAt = nowMs(),
            )
        )
        onMutated()
    }

    suspend fun attachNoteToDay(spaceId: Long, dateIso: String, noteUuid: String): String {
        val existing = agendaDao.activeDayNote(spaceId, dateIso, noteUuid)
        if (existing != null) return existing.uuid
        val uuid = Uuid.random().toString()
        val nextPos = agendaDao.nextDayNotePosition(spaceId, dateIso)
        agendaDao.upsertPinnedNote(
            AgendaPinnedNoteEntity(
                uuid = uuid,
                spaceId = spaceId,
                noteUuid = noteUuid,
                dateIso = dateIso,
                position = nextPos,
                updatedAt = nowMs(),
            )
        )
        onMutated()
        return uuid
    }

    suspend fun unpinNote(pinnedUuid: String) {
        val current = agendaDao.pinnedNoteByUuid(pinnedUuid) ?: return
        val now = nowMs()
        agendaDao.upsertPinnedNote(current.copy(deletedAt = now, updatedAt = now))
        onMutated()
    }

    // ---- Event Note Link ----
    suspend fun linkNoteToCalendarEvent(
        spaceId: Long,
        calendarId: String,
        eventId: String,
        noteUuid: String?,
    ) {
        val existingLinks = agendaDao.activeEventNoteLinksByEventId(spaceId, eventId)
        val now = nowMs()
        if (noteUuid == null) {
            if (existingLinks.isNotEmpty()) {
                agendaDao.upsertEventNoteLinks(
                    existingLinks.map { it.copy(deletedAt = now, updatedAt = now) }
                )
                onMutated()
            }
            return
        }
        val primary = existingLinks.firstOrNull { it.calendarId == calendarId } ?: existingLinks.firstOrNull()
        val updatedLinks = buildList {
            if (primary != null) {
                add(primary.copy(calendarId = calendarId, noteUuid = noteUuid, updatedAt = now))
            } else {
                add(
                    AgendaEventNoteLinkEntity(
                        uuid = Uuid.random().toString(),
                        spaceId = spaceId,
                        calendarId = calendarId,
                        eventId = eventId,
                        noteUuid = noteUuid,
                        updatedAt = now,
                    )
                )
            }
            existingLinks.filter { it.uuid != primary?.uuid }.forEach { duplicate ->
                add(duplicate.copy(deletedAt = now, updatedAt = now))
            }
        }
        agendaDao.upsertEventNoteLinks(updatedLinks)
        onMutated()
    }

    private fun toTaskView(task: AgendaTaskEntity, graph: NotesAndAttachmentsGraph): AgendaTaskView {
        val resolved = task.linkedNoteUuid?.let { graph.resolveNote(it) }
        val subtasks = AgendaSubtaskCodec.decode(task.subtasksJson)
        val resolvedSubtaskNotesByUuid = buildMap {
            for (subtask in subtasks) {
                val noteUuid = subtask.linkedNoteUuid ?: continue
                if (noteUuid in this) continue
                val subResolved = graph.resolveNote(noteUuid) ?: continue
                put(
                    noteUuid,
                    AgendaResolvedNoteInfo(
                        noteId = subResolved.noteId,
                        title = subResolved.title,
                        icon = subResolved.icon,
                    )
                )
            }
        }
        val resolvedTaskAttachment = task.linkedAttachmentName
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { graph.resolveAttachment(it) }
        val resolvedSubtaskAttachmentsByName = buildMap {
            for (subtask in subtasks) {
                val attName = subtask.linkedAttachmentName?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                val key = attName.lowercase()
                if (key in this) continue
                put(key, graph.resolveAttachment(attName, fallbackLabel = subtask.linkedAttachmentLabel))
            }
        }
        return AgendaTaskView(
            task = task,
            linkedNoteId = resolved?.noteId,
            linkedNoteTitle = resolved?.title,
            linkedNoteIcon = resolved?.icon,
            resolvedSubtaskNotesByUuid = resolvedSubtaskNotesByUuid,
            linkedAttachment = resolvedTaskAttachment,
            resolvedSubtaskAttachmentsByName = resolvedSubtaskAttachmentsByName,
        )
    }

    private fun toPinnedView(pinned: AgendaPinnedNoteEntity, graph: NotesAndAttachmentsGraph): AgendaPinnedNoteView {
        val resolved = graph.resolveNote(pinned.noteUuid)
        return if (resolved == null) {
            AgendaPinnedNoteView(
                pinned = pinned,
                noteId = null,
                title = graph.encryptedPlaceholder,
                isLockedOrMissing = true,
                noteIcon = null,
            )
        } else {
            AgendaPinnedNoteView(
                pinned = pinned,
                noteId = resolved.noteId,
                title = resolved.title,
                isLockedOrMissing = resolved.isLocked,
                noteIcon = resolved.icon,
            )
        }
    }

    private suspend fun collectUnlockedSealedNotes(
        containers: List<ContainerEntity>,
        openContainerUuids: Set<String>,
    ): Map<Long, Pair<String, String>> {
        val targetVault = vault ?: return emptyMap()
        if (openContainerUuids.isEmpty()) return emptyMap()
        val result = mutableMapOf<Long, Pair<String, String>>()
        for (container in containers) {
            if (container.deletedAt != null || container.isKeychain || !container.isEncrypted) continue
            if (container.uuid !in openContainerUuids) continue
            targetVault.liveNotesOf(container)?.forEach { (id, title, content) ->
                result[id] = title to content
            }
        }
        return result
    }

    private fun resolveClearNoteTitle(
        note: NoteEntity,
        isSealed: Boolean,
        unlockedNotesById: Map<Long, Pair<String, String>>,
    ): String? {
        val unlocked = if (isSealed) unlockedNotesById[note.id] else null
        val titleSource = unlocked?.first ?: note.title
        val contentSource = unlocked?.second ?: note.content
        return titleSource.ifBlank { contentSource.lineSequence().firstOrNull()?.trim().orEmpty() }
            .takeIf { it.isNotBlank() }
    }

    private suspend fun buildNotesGraph(
        notes: List<NoteEntity>,
        folders: List<FolderEntity>,
        containers: List<ContainerEntity>,
        docFiles: List<DocumentFileEntity>,
        openContainerUuids: Set<String>,
    ): NotesAndAttachmentsGraph {
        val placeholder = runCatching { getString(Res.string.agenda_encrypted_note_placeholder) }
            .getOrDefault("Note chiffrée")
        val unlockedNotesById = collectUnlockedSealedNotes(containers, openContainerUuids)
        val containerById = containers.associateBy { it.id }
        val folderById = folders.associateBy { it.id }
        val docsByLowerName = docFiles.associateBy {
            it.filePath.substringAfterLast('/').substringAfterLast('\\').lowercase()
        }

        val liveNotesByUuid = mutableMapOf<String, NoteEntity>()
        val attachmentsByKey = linkedMapOf<String, IndexedAttachment>()

        for (note in notes) {
            if (note.deletedAt != null) continue
            liveNotesByUuid[note.uuid] = note
            val folder = note.folderId?.let { folderById[it] }
            val containerId = folder?.containerId ?: note.containerId
            val container = containerId?.let { containerById[it] }
            if (container?.isKeychain == true) continue
            val isSealed = note.sealedHead != null || container?.isEncrypted == true
            if (isSealed && container?.uuid !in openContainerUuids) continue
            val spaceId = container?.spaceId ?: folder?.spaceId ?: continue
            val unlocked = if (isSealed) unlockedNotesById[note.id] else null
            val content = unlocked?.second ?: if (isSealed) continue else note.content
            if ("![" !in content) continue
            val title = (unlocked?.first ?: note.title).ifBlank {
                content.lineSequence().firstOrNull()?.trim().orEmpty().ifBlank { "Note" }
            }
            val hostRecord = HostNoteRecord(
                noteUuid = note.uuid,
                noteId = note.id,
                spaceId = spaceId,
                title = title,
                icon = note.icon,
            )
            extractStoredEmbeds(content).forEach { (storedDest, alt) ->
                val key = storedDest.lowercase()
                val acc = attachmentsByKey.getOrPut(key) {
                    IndexedAttachment(
                        storedName = storedDest,
                        extension = storedDest.substringAfterLast('.', "").lowercase(),
                        isSealed = isSealed,
                        containerUuid = container?.uuid?.takeIf { isSealed },
                    )
                }
                val cleanAlt = alt.trim()
                if (cleanAlt.isNotEmpty()) acc.legends += cleanAlt
                acc.hostsByUuid.putIfAbsent(note.uuid, hostRecord)
            }
        }

        return NotesAndAttachmentsGraph(
            byUuid = liveNotesByUuid,
            folderById = folderById,
            containerById = containerById,
            unlockedNotesById = unlockedNotesById,
            docsByLowerName = docsByLowerName,
            attachmentsByKey = attachmentsByKey,
            openContainerUuids = openContainerUuids,
            encryptedPlaceholder = placeholder,
        )
    }

    private fun extractStoredEmbeds(content: String): List<Pair<String, String>> {
        val found = mutableListOf<Pair<String, String>>()
        for (line in content.lineSequence()) {
            if ("![" !in line) continue
            readNoteeEmbeds(line.removeSuffix("\r"))?.forEach { embed ->
                if (isAStoredName(embed.dest)) found += embed.dest to embed.alt
            }
        }
        noteeMapEmbedsIn(content).forEach { embed ->
            if (isAStoredName(embed.dest)) found += embed.dest to embed.alt
        }
        return found
    }

    private fun eventOccurrenceOnDay(
        ev: AgendaCalendarEventCacheEntity,
        day: AgendaDate,
    ): AgendaCalendarEventCacheEntity? {
        if (ev.accountEmail.isEmpty() && !ev.recurrenceRule.isNullOrBlank()) {
            return localRecurringOccurrenceOnDay(ev, day)
        }
        return if (eventCoversDate(ev, day)) ev else null
    }

    private fun eventCoversDate(ev: AgendaCalendarEventCacheEntity, date: AgendaDate): Boolean {
        if (ev.allDay) {
            // Google Calendar all-day events use UTC midnight-to-midnight exclusive end.
            val startDate = AgendaDate.fromEpochDay(ev.startEpochMs / 86_400_000L)
            val exclusiveEndDate = AgendaDate.fromEpochDay(ev.endEpochMs / 86_400_000L)
            return date >= startDate && date < exclusiveEndDate
        }
        val dayStartMs = date.toLocalEpochMillis(0, 0)
        val dayEndMs = date.plusDays(1).toLocalEpochMillis(0, 0)
        return ev.startEpochMs < dayEndMs && ev.endEpochMs > dayStartMs
    }

    private class AgendaRawTables(
        val templates: List<AgendaMagnetTemplateEntity>,
        val instances: List<AgendaMagnetInstanceEntity>,
        val dayTasks: List<AgendaTaskEntity>,
        val weeklyTasks: List<AgendaTaskEntity>,
        val rolloverOpenTasks: List<AgendaTaskEntity>,
        val weekMetas: List<AgendaWeekMetaEntity>,
        val pinnedNotes: List<AgendaPinnedNoteEntity>,
        val dayNotes: List<AgendaPinnedNoteEntity>,
        val calendarEvents: List<AgendaCalendarEventCacheEntity>,
        val eventNoteLinks: List<AgendaEventNoteLinkEntity>,
        val boardTasks: List<AgendaTaskEntity>,
    )

    private class ResolvedNote(
        val noteId: Long?,
        val title: String,
        val isLocked: Boolean,
        val icon: String? = null,
    )

    private class HostNoteRecord(
        val noteUuid: String,
        val noteId: Long,
        val spaceId: Long,
        val title: String,
        val icon: String?,
    )

    private class IndexedAttachment(
        val storedName: String,
        val extension: String,
        val isSealed: Boolean,
        val containerUuid: String?,
    ) {
        val legends = LinkedHashSet<String>()
        val hostsByUuid = LinkedHashMap<String, HostNoteRecord>()
    }

    private class NotesAndAttachmentsGraph(
        private val byUuid: Map<String, NoteEntity>,
        private val folderById: Map<Long, FolderEntity>,
        private val containerById: Map<Long, ContainerEntity>,
        private val unlockedNotesById: Map<Long, Pair<String, String>>,
        private val docsByLowerName: Map<String, DocumentFileEntity>,
        private val attachmentsByKey: Map<String, IndexedAttachment>,
        private val openContainerUuids: Set<String>,
        val encryptedPlaceholder: String,
    ) {
        fun resolveNote(uuid: String): ResolvedNote? {
            val note = byUuid[uuid] ?: return null
            val folder = note.folderId?.let { folderById[it] }
            val containerId = folder?.containerId ?: note.containerId
            val container = containerId?.let { containerById[it] }
            if (container?.isKeychain == true) return null
            val isSealed = note.sealedHead != null || container?.isEncrypted == true
            val isLocked = isSealed && container?.uuid !in openContainerUuids
            if (isLocked) {
                return ResolvedNote(noteId = null, title = encryptedPlaceholder, isLocked = true, icon = null)
            }
            val unlocked = if (isSealed) unlockedNotesById[note.id] else null
            val titleSource = unlocked?.first ?: note.title
            val contentSource = unlocked?.second ?: note.content
            val title = titleSource.ifBlank {
                contentSource.lineSequence().firstOrNull()?.trim().orEmpty().ifBlank { "Note" }
            }
            return ResolvedNote(noteId = note.id, title = title, isLocked = false, icon = note.icon)
        }

        fun resolveAttachment(storedName: String, fallbackLabel: String? = null): AgendaResolvedAttachmentInfo {
            val key = storedName.lowercase()
            val entry = attachmentsByKey[key]
            val docRow = docsByLowerName[key]
            val displayName = docRow?.fileName?.takeIf { it.isNotBlank() }
                ?: entry?.legends?.firstOrNull { it.isNotBlank() }
                ?: fallbackLabel?.takeIf { it.isNotBlank() }
                ?: entry?.storedName
                ?: storedName
            val hosts = entry?.hostsByUuid?.values?.map { host ->
                AgendaLinkedNoteRef(
                    noteUuid = host.noteUuid,
                    noteId = host.noteId,
                    title = host.title,
                    icon = host.icon,
                )
            }.orEmpty()
            return AgendaResolvedAttachmentInfo(
                storedName = entry?.storedName ?: storedName,
                displayName = displayName,
                extension = entry?.extension ?: storedName.substringAfterLast('.', "").lowercase(),
                isSealed = entry?.isSealed ?: false,
                containerUuid = entry?.containerUuid,
                hostNotes = hosts,
            )
        }

        fun linkableAttachments(allowedSpaceIds: Set<Long>): List<AgendaLinkableAttachment> {
            return attachmentsByKey.entries.mapNotNull { (key, entry) ->
                val filteredHosts = entry.hostsByUuid.values.filter { it.spaceId in allowedSpaceIds }
                if (filteredHosts.isEmpty()) return@mapNotNull null
                val docRow = docsByLowerName[key]
                val displayName = docRow?.fileName?.takeIf { it.isNotBlank() }
                    ?: entry.legends.firstOrNull { it.isNotBlank() }
                    ?: entry.storedName
                AgendaLinkableAttachment(
                    storedName = entry.storedName,
                    displayName = displayName,
                    extension = entry.extension,
                    spaceId = filteredHosts.first().spaceId,
                    isSealed = entry.isSealed,
                    containerUuid = entry.containerUuid,
                    legends = entry.legends.toList(),
                    hostNotes = filteredHosts.map { host ->
                        AgendaLinkableNote(
                            noteId = host.noteId,
                            noteUuid = host.noteUuid,
                            spaceId = host.spaceId,
                            title = host.title,
                        )
                    },
                )
            }.sortedBy { it.displayName.lowercase() }
        }
    }
}

internal fun deduplicateDockTemplates(
    templates: List<AgendaMagnetTemplateEntity>,
    primarySpaceId: Long,
): List<AgendaMagnetTemplateEntity> {
    if (templates.size <= 1) return templates
    val result = mutableListOf<AgendaMagnetTemplateEntity>()
    val defaultIndexByKey = linkedMapOf<String, Int>()
    val seenCustomUuids = hashSetOf<String>()
    for (tmpl in templates) {
        if (tmpl.uuid.startsWith("default:")) {
            val key = tmpl.uuid.substringAfterLast(':')
            val existingIdx = defaultIndexByKey[key]
            if (existingIdx == null) {
                defaultIndexByKey[key] = result.size
                result += tmpl
            } else {
                val existing = result[existingIdx]
                val preferNew = (tmpl.spaceId == primarySpaceId && existing.spaceId != primarySpaceId) ||
                    ((tmpl.spaceId == primarySpaceId) == (existing.spaceId == primarySpaceId) && tmpl.updatedAt > existing.updatedAt)
                if (preferNew) result[existingIdx] = tmpl
            }
        } else if (seenCustomUuids.add(tmpl.uuid)) {
            result += tmpl
        }
    }
    return result
}

internal fun localRecurringOccurrenceOnDay(
    ev: AgendaCalendarEventCacheEntity,
    day: AgendaDate,
): AgendaCalendarEventCacheEntity? {
    val recurrence = AgendaEventRecurrence.fromRrule(ev.recurrenceRule)
    val originDate: AgendaDate
    val startHour: Int
    val startMin: Int
    val durationMs: Long
    if (ev.allDay) {
        originDate = AgendaDate.fromEpochDay(ev.startEpochMs / 86_400_000L)
        startHour = 0
        startMin = 0
        val spanDays = ((ev.endEpochMs - ev.startEpochMs) / 86_400_000L).coerceAtLeast(1L)
        durationMs = spanDays * 86_400_000L
    } else {
        val parts = AgendaDate.fromEpochMillisToLocalDateTime(ev.startEpochMs)
        originDate = parts.date
        startHour = parts.hour
        startMin = parts.minute
        durationMs = (ev.endEpochMs - ev.startEpochMs).coerceAtLeast(15 * 60_000L)
    }

    if (day < originDate) return null
    val matches = when (recurrence) {
        AgendaEventRecurrence.None -> day == originDate
        AgendaEventRecurrence.Daily -> true
        AgendaEventRecurrence.Weekdays -> day.dayOfWeek in 1..5
        AgendaEventRecurrence.Weekly -> day.dayOfWeek == originDate.dayOfWeek
        AgendaEventRecurrence.Monthly -> day.day == originDate.day.coerceAtMost(AgendaDate.daysInMonth(day.year, day.month))
        AgendaEventRecurrence.Yearly -> {
            day.month == originDate.month && day.day == originDate.day.coerceAtMost(AgendaDate.daysInMonth(day.year, day.month))
        }
    }
    if (!matches) return null
    if (day == originDate) return ev

    val newStartMs: Long
    val newEndMs: Long
    if (ev.allDay) {
        newStartMs = day.toEpochDay() * 86_400_000L
        newEndMs = newStartMs + durationMs
    } else {
        newStartMs = day.toLocalEpochMillis(startHour, startMin)
        newEndMs = newStartMs + durationMs
    }
    return ev.copy(startEpochMs = newStartMs, endEpochMs = newEndMs)
}
