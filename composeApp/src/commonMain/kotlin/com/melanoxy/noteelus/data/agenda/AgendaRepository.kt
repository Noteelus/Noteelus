package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.data.local.dao.AgendaDao
import com.melanoxy.noteelus.data.local.dao.ContainerDao
import com.melanoxy.noteelus.data.local.dao.DocumentFileDao
import com.melanoxy.noteelus.data.local.dao.FolderDao
import com.melanoxy.noteelus.data.local.dao.NoteDao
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
import com.melanoxy.noteelus.data.local.domain.entities.documentFile.DocumentFileEntity
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.core.common.getString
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
import org.jetbrains.compose.resources.StringResource
import kotlin.time.Clock
import kotlin.uuid.Uuid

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
        val startMs = weekDays.first().toLocalEpochMillis(0, 0) - 86_400_000L
        val endMs = weekDays.last().plusDays(1).toLocalEpochMillis(23, 59) + 86_400_000L

        val vaultStateFlow: Flow<Set<String>> =
            vault?.state?.map { it.open } ?: flowOf(emptySet())
        val documentFilesFlow: Flow<List<DocumentFileEntity>> =
            documentFileDao?.getAllDocumentFilesFlow() ?: flowOf(emptyList())

        val agendaDataFlow = combine(
            agendaDao.observeTemplates(safeIds),
            agendaDao.observeMagnetInstancesInRange(safeIds, startIso, endIso),
            agendaDao.observeWeekMeta(safeIds, weekIso),
            agendaDao.observePinnedNotes(safeIds),
            agendaDao.observeDayNotesInRange(safeIds, startIso, endIso),
            agendaDao.observeCalendarEventsInRange(safeIds, startMs, endMs),
            agendaDao.observeEventNoteLinks(safeIds),
            agendaDao.observeAllCalendarEvents(safeIds),
            agendaDao.observeAllActiveTasks(safeIds),
        ) { values ->
            AgendaRawTables(
                templates = values[0] as List<AgendaMagnetTemplateEntity>,
                instances = values[1] as List<AgendaMagnetInstanceEntity>,
                weekMetas = values[2] as List<AgendaWeekMetaEntity>,
                pinnedNotes = values[3] as List<AgendaPinnedNoteEntity>,
                dayNotes = values[4] as List<AgendaPinnedNoteEntity>,
                calendarEvents = values[5] as List<AgendaCalendarEventCacheEntity>,
                eventNoteLinks = values[6] as List<AgendaEventNoteLinkEntity>,
                allCalendarEvents = values[7] as List<AgendaCalendarEventCacheEntity>,
                allActiveTasks = values[8] as List<AgendaTaskEntity>,
            )
        }

        val notesGraphFlow = combine(
            containerDao.liveNotesFlow(),
            folderDao.getAllFoldersFlow(),
            containerDao.getAllContainersFlow(),
            documentFilesFlow,
            vaultStateFlow,
        ) { notes, folders, containers, docFiles, openUuids ->
            buildNotesAndAttachmentsGraph(vault, notes, folders, containers, docFiles, openUuids)
        }

        return combine(agendaDataFlow, notesGraphFlow) { raw, graph ->
            val templateMap = raw.templates.associateBy { it.uuid }
            val instancesByDay = raw.instances
                .map { AgendaMagnetInstanceView(it, templateMap[it.templateUuid]) }
                .groupBy { it.instance.dateIso }

            val now = nowMs()
            val todayIso = (today ?: AgendaDate.fromEpochMillisToLocalDateTime(now).date).toIso()
            val linksByEventKey = raw.eventNoteLinks.associateBy { "${it.spaceId}|${it.calendarId}|${it.eventId}" }
            val linksBySpaceAndEventId = raw.eventNoteLinks.associateBy { "${it.spaceId}|${it.eventId}" }
            val dedupedAllEvents = deduplicateCalendarEvents(raw.allCalendarEvents)
            val allAliasIdsByCanonical = dedupedAllEvents.aliasEventIds.entries
                .groupBy(keySelector = { it.value }, valueTransform = { it.key })
            val eventsLookup = buildAgendaEventsLookup(
                events = dedupedAllEvents.events,
                linksByEventKey = linksByEventKey,
                linksBySpaceAndEventId = linksBySpaceAndEventId,
                aliasIdsByCanonical = allAliasIdsByCanonical,
                graph = graph,
            )
            val tasksByUuid = raw.allActiveTasks.associateBy { it.uuid }

            val boardTodo = mutableListOf<AgendaTaskView>()
            val boardWaiting = mutableListOf<AgendaTaskView>()
            val boardDone = mutableListOf<AgendaTaskView>()
            val boardExpired = mutableListOf<AgendaTaskView>()
            val boardArchived = mutableListOf<AgendaTaskView>()

            val mergedDayTasks = linkedMapOf<String, MutableList<AgendaTaskView>>()
            val mergedDaySubtasks = linkedMapOf<String, MutableList<AgendaScheduledSubtaskView>>()
            val seenDaySubtaskKeys = hashSetOf<String>()

            // Unified task model: every active task belongs to a board column AND appears on its due day in the calendar.
            for (task in raw.allActiveTasks) {
                val effectiveDueIso = task.dueDateIso?.takeIf { it.isNotBlank() } ?: task.dateIso?.takeIf { it.isNotBlank() }
                val status = AgendaBoardStatus.fromWire(task.boardStatus)
                    ?: if (task.done) AgendaBoardStatus.DONE else AgendaBoardStatus.TODO
                val isDone = task.done || status == AgendaBoardStatus.DONE
                val view = toAgendaTaskView(task, graph, eventsLookup, tasksByUuid)
                val archived = if (isDone) {
                    val doneAt = task.completedAt ?: task.updatedAt
                    doneAt > 0L && (now - doneAt) > BOARD_DONE_ARCHIVE_AFTER_MS
                } else {
                    false
                }

                if (isDone) {
                    if (archived) boardArchived += view else boardDone += view
                } else if (effectiveDueIso != null && effectiveDueIso < todayIso) {
                    boardExpired += view
                } else if (status == AgendaBoardStatus.WAITING) {
                    boardWaiting += view
                } else {
                    boardTodo += view
                }

                if (!archived) {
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
                                parentTaskBoardStatus = status.wire,
                                subtaskView = sv,
                            )
                        )
                    }
                    if (effectiveDueIso != null && effectiveDueIso >= startIso && effectiveDueIso <= endIso) {
                        mergedDayTasks.getOrPut(effectiveDueIso) { mutableListOf() }.add(view)
                    }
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
                { (it.task.dueDateIso ?: it.task.dateIso) == null },
                { (it.task.dueDateIso ?: it.task.dateIso).orEmpty() },
                { it.task.position },
                { -it.task.updatedAt },
            )
            val doneBoardComparator = compareByDescending<AgendaTaskView> { it.task.completedAt ?: it.task.updatedAt }
            val expiredBoardComparator = compareByDescending<AgendaTaskView> { (it.task.dueDateIso ?: it.task.dateIso).orEmpty() }
                .thenBy { !it.task.priority }
                .thenByDescending { it.task.updatedAt }

            val primaryMeta = raw.weekMetas.firstOrNull { it.spaceId == primarySpaceId }
                ?: raw.weekMetas.firstOrNull()
            val allDismissed = raw.weekMetas.isNotEmpty() && raw.weekMetas.all { it.rolloverDismissed }

            val pinnedViews = raw.pinnedNotes.map { toAgendaPinnedView(it, graph) }
            val dayNotesByDay = raw.dayNotes
                .map { toAgendaPinnedView(it, graph) }
                .groupBy { it.pinned.dateIso.orEmpty() }

            val dedupedWeekEvents = deduplicateCalendarEvents(raw.calendarEvents)
            val droppedAliasIdsByCanonical = dedupedWeekEvents.aliasEventIds.entries
                .groupBy(keySelector = { it.value }, valueTransform = { it.key })
            val eventsByDay = linkedMapOf<String, MutableList<AgendaCalendarEventView>>()
            for (ev in dedupedWeekEvents.events) {
                val link = linksByEventKey["${ev.spaceId}|${ev.calendarId}|${ev.eventId}"]
                    ?: linksBySpaceAndEventId["${ev.spaceId}|${ev.eventId}"]
                    ?: droppedAliasIdsByCanonical[ev.eventId]
                        ?.firstNotNullOfOrNull { aliasId -> linksBySpaceAndEventId["${ev.spaceId}|$aliasId"] }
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
                weeklyTasks = emptyList(),
                rolloverOpenTasks = emptyList(),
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
            val unlockedNotesById = collectUnlockedSealedNotes(vault, containers, openContainerUuids)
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
            val graph = buildNotesAndAttachmentsGraph(vault, notes, folders, containers, docFiles, openContainerUuids)
            graph.linkableAttachments(allowed)
        }
    }

    fun observeLinkableEvents(spaceIds: List<Long>): Flow<List<AgendaLinkableEvent>> {
        val safeIds = if (spaceIds.isEmpty()) listOf(-1L) else spaceIds
        return agendaDao.observeAllCalendarEvents(safeIds).map { raw ->
            val deduped = deduplicateCalendarEvents(raw).events
            val todayStartMs = AgendaDate.fromEpochMillisToLocalDateTime(nowMs()).date.toLocalEpochMillis(0, 0)
            deduped.map { ev ->
                val dateIso = if (ev.allDay) {
                    AgendaDate.fromEpochDay(ev.startEpochMs / 86_400_000L).toIso()
                } else {
                    AgendaDate.fromEpochMillisToLocalDateTime(ev.startEpochMs).date.toIso()
                }
                AgendaLinkableEvent(
                    accountEmail = ev.accountEmail,
                    calendarId = ev.calendarId,
                    eventId = ev.eventId,
                    spaceId = ev.spaceId,
                    title = ev.title,
                    startEpochMs = ev.startEpochMs,
                    endEpochMs = ev.endEpochMs,
                    allDay = ev.allDay,
                    colorHex = ev.colorHex,
                    dateIso = dateIso,
                    eventEntity = ev,
                )
            }.sortedWith(
                compareBy<AgendaLinkableEvent>(
                    { it.startEpochMs < todayStartMs },
                    { if (it.startEpochMs >= todayStartMs) it.startEpochMs else -it.startEpochMs },
                    { it.title.lowercase() },
                )
            )
        }
    }

    fun observeLinkableTasks(spaceIds: List<Long>): Flow<List<AgendaLinkableTask>> {
        val safeIds = if (spaceIds.isEmpty()) listOf(-1L) else spaceIds
        return agendaDao.observeAllActiveTasks(safeIds).map { raw ->
            val now = nowMs()
            raw.mapNotNull { task ->
                val status = AgendaBoardStatus.fromWire(task.boardStatus)
                    ?: if (task.done) AgendaBoardStatus.DONE else AgendaBoardStatus.TODO
                val isDone = task.done || status == AgendaBoardStatus.DONE
                val doneAt = task.completedAt ?: task.updatedAt
                if (isDone && doneAt > 0L && (now - doneAt) > BOARD_DONE_ARCHIVE_AFTER_MS) {
                    return@mapNotNull null
                }
                val effectiveDue = task.dueDateIso ?: task.dateIso
                AgendaLinkableTask(
                    uuid = task.uuid,
                    spaceId = task.spaceId,
                    title = task.title,
                    done = isDone,
                    priority = task.priority,
                    boardStatus = status.wire,
                    dueDateIso = effectiveDue,
                    dateIso = null,
                    weekIso = null,
                )
            }.sortedWith(
                compareBy<AgendaLinkableTask>(
                    { it.done },
                    { !it.priority },
                    { it.dueDateIso ?: "9999-12-31" },
                    { it.title.lowercase() },
                )
            )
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
                untombstoneFutureRecurringInstances(current.spaceId, current.templateUuid, current.dateIso, date.dayBit, tmplMask, now)
            }
        }
        if (!recurring) {
            tombstoneFutureUntouchedRecurringInstances(current.spaceId, current.templateUuid, current.dateIso, date.dayBit, now)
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
                tombstoneFutureUntouchedRecurringInstances(current.spaceId, current.templateUuid, current.dateIso, date.dayBit, now)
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
            inst.copy(deletedAt = null, done = false, recurrenceMask = recurrenceMask, updatedAt = now)
        }
        if (toRestore.isNotEmpty()) agendaDao.upsertMagnetInstances(toRestore)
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
        if (toTombstone.isNotEmpty()) agendaDao.upsertMagnetInstances(toTombstone)
    }

    suspend fun markMagnetPromoted(instanceUuid: String, googleEventId: String) {
        val current = agendaDao.magnetInstanceByUuid(instanceUuid) ?: return
        val now = nowMs()
        agendaDao.upsertMagnetInstance(
            current.copy(promotedGoogleEventId = googleEventId, deletedAt = now, updatedAt = now)
        )
        onMutated()
    }

    // ---- Unified Task CRUD ----
    suspend fun addDayTask(
        spaceId: Long,
        dateIso: String,
        title: String,
        priority: Boolean = false,
        linkedNoteUuid: String? = null,
        subtasks: List<AgendaSubtask> = emptyList(),
        remindersEnabled: Boolean = false,
    ): String = addBoardTask(
        spaceId = spaceId,
        title = title,
        status = AgendaBoardStatus.TODO,
        priority = priority,
        dueDateIso = dateIso,
        linkedNoteUuid = linkedNoteUuid,
        subtasks = subtasks,
        remindersEnabled = remindersEnabled,
    )

    suspend fun addWeeklyTask(
        spaceId: Long,
        @Suppress("UNUSED_PARAMETER") weekIso: String,
        title: String,
        linkedNoteUuid: String? = null,
        subtasks: List<AgendaSubtask> = emptyList(),
        remindersEnabled: Boolean = false,
    ): String = addBoardTask(
        spaceId = spaceId,
        title = title,
        status = AgendaBoardStatus.TODO,
        priority = false,
        dueDateIso = null,
        linkedNoteUuid = linkedNoteUuid,
        subtasks = subtasks,
        remindersEnabled = remindersEnabled,
    )

    suspend fun addBoardTask(
        spaceId: Long,
        title: String,
        status: AgendaBoardStatus = AgendaBoardStatus.TODO,
        priority: Boolean = false,
        dueDateIso: String? = null,
        linkedNoteUuid: String? = null,
        subtasks: List<AgendaSubtask> = emptyList(),
        remindersEnabled: Boolean = false,
    ): String {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return ""
        val uuid = Uuid.random().toString()
        val pos = agendaDao.nextTaskPosition(spaceId)
        val now = nowMs()
        val isDone = status == AgendaBoardStatus.DONE
        val stampedSubtasks = subtasks.map { st ->
            st.copy(updatedAt = st.updatedAt.takeIf { it > 0L } ?: now, deletedAt = null)
        }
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
                dueDateIso = dueDateIso?.trim()?.takeIf { it.isNotEmpty() },
                completedAt = if (isDone) now else null,
                subtasksJson = AgendaSubtaskCodec.encode(stampedSubtasks),
                remindersEnabled = remindersEnabled,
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
                dateIso = null,
                weekIso = null,
                dueDateIso = current.dueDateIso ?: current.dateIso,
                completedAt = if (isDone) (current.completedAt ?: now) else null,
                updatedAt = now,
            )
        )
        onMutated()
    }

    suspend fun setTaskDueDate(taskUuid: String, dueDateIso: String?) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        val now = nowMs()
        val status = AgendaBoardStatus.fromWire(current.boardStatus)
            ?: if (current.done) AgendaBoardStatus.DONE else AgendaBoardStatus.TODO
        agendaDao.upsertTask(
            current.copy(
                dateIso = null,
                weekIso = null,
                dueDateIso = dueDateIso?.trim()?.takeIf { it.isNotEmpty() },
                boardStatus = status.wire,
                updatedAt = now,
            )
        )
        onMutated()
    }

    suspend fun getTaskEntityByUuid(taskUuid: String): AgendaTaskEntity? =
        agendaDao.taskByUuid(taskUuid)?.takeIf { it.deletedAt == null }

    suspend fun updateDayTask(
        taskUuid: String,
        title: String,
        priority: Boolean,
        subtasks: List<AgendaSubtask>? = null,
        remindersEnabled: Boolean? = null,
    ) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        val status = AgendaBoardStatus.fromWire(current.boardStatus)
            ?: if (current.done) AgendaBoardStatus.DONE else AgendaBoardStatus.TODO
        updateBoardTask(
            taskUuid = taskUuid,
            title = title,
            priority = priority,
            status = status,
            dueDateIso = current.dueDateIso ?: current.dateIso,
            subtasks = subtasks,
            remindersEnabled = remindersEnabled,
        )
    }

    suspend fun updateBoardTask(
        taskUuid: String,
        title: String,
        priority: Boolean,
        status: AgendaBoardStatus,
        dueDateIso: String?,
        subtasks: List<AgendaSubtask>? = null,
        remindersEnabled: Boolean? = null,
    ) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        val now = nowMs()
        val isDone = status == AgendaBoardStatus.DONE
        val nextSubtasksJson = if (subtasks != null) {
            encodeSubtaskListDiff(current.subtasksJson, subtasks, now)
        } else {
            current.subtasksJson
        }
        agendaDao.upsertTask(
            current.copy(
                title = cleanTitle,
                priority = priority,
                done = isDone,
                dateIso = null,
                weekIso = null,
                boardStatus = status.wire,
                dueDateIso = dueDateIso?.trim()?.takeIf { it.isNotEmpty() },
                completedAt = if (isDone) (current.completedAt ?: now) else null,
                subtasksJson = nextSubtasksJson,
                remindersEnabled = remindersEnabled ?: current.remindersEnabled,
                updatedAt = now,
            )
        )
        onMutated()
    }

    private suspend fun mutateSingleSubtask(
        taskUuid: String,
        subtaskId: String,
        transform: (AgendaSubtask, Long) -> AgendaSubtask?,
    ) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        val raw = AgendaSubtaskCodec.decodeRaw(current.subtasksJson)
        val now = nowMs()
        var changed = false
        val updated = raw.map { item ->
            if (item.deletedAt == null && item.id == subtaskId) {
                val next = transform(item, now)
                if (next != null && next != item) {
                    changed = true
                    next
                } else {
                    item
                }
            } else {
                item
            }
        }
        if (!changed) return
        agendaDao.upsertTask(
            current.copy(
                subtasksJson = AgendaSubtaskCodec.encode(updated),
                updatedAt = now,
            )
        )
        onMutated()
    }

    private fun encodeSubtaskListDiff(
        existingRawJson: String?,
        newActiveSubtasks: List<AgendaSubtask>,
        now: Long,
    ): String? {
        val existingRaw = AgendaSubtaskCodec.decodeRaw(existingRawJson)
        val existingById = existingRaw.associateBy { it.id }
        val newIds = newActiveSubtasks.mapTo(HashSet(newActiveSubtasks.size)) { it.id }
        val merged = ArrayList<AgendaSubtask>(newActiveSubtasks.size + existingRaw.size)
        for (incoming in newActiveSubtasks) {
            val prev = existingById[incoming.id]
            val normalizedIncoming = incoming.copy(deletedAt = null)
            val contentChanged = prev == null || prev.deletedAt != null ||
                prev.copy(updatedAt = 0L, deletedAt = null) != normalizedIncoming.copy(updatedAt = 0L, deletedAt = null)
            merged += normalizedIncoming.copy(
                updatedAt = if (contentChanged) now else prev.updatedAt,
            )
        }
        // Preserve existing tombstones and tombstone any removed active subtask so Drive merge deletes it cleanly.
        for (prev in existingRaw) {
            if (prev.id in newIds) continue
            if (prev.deletedAt != null) {
                merged += prev
            } else {
                merged += prev.copy(deletedAt = now, updatedAt = now)
            }
        }
        return AgendaSubtaskCodec.encode(merged)
    }

    suspend fun toggleTaskSubtask(taskUuid: String, subtaskId: String) =
        mutateSingleSubtask(taskUuid, subtaskId) { item, now -> item.copy(done = !item.done, updatedAt = now) }

    suspend fun addTaskSubtask(taskUuid: String, title: String): String {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return ""
        val current = agendaDao.taskByUuid(taskUuid) ?: return ""
        val now = nowMs()
        val existingRaw = AgendaSubtaskCodec.decodeRaw(current.subtasksJson)
        val id = Uuid.random().toString()
        val updated = existingRaw + AgendaSubtask(
            id = id,
            title = cleanTitle,
            done = false,
            remindersEnabled = current.remindersEnabled,
            updatedAt = now,
        )
        agendaDao.upsertTask(
            current.copy(
                subtasksJson = AgendaSubtaskCodec.encode(updated),
                updatedAt = now,
            )
        )
        onMutated()
        return id
    }

    suspend fun renameTaskSubtask(taskUuid: String, subtaskId: String, newTitle: String) {
        val cleanTitle = newTitle.trim()
        if (cleanTitle.isEmpty()) return
        mutateSingleSubtask(taskUuid, subtaskId) { item, now ->
            if (item.title == cleanTitle) null else item.copy(title = cleanTitle, updatedAt = now)
        }
    }

    suspend fun deleteTaskSubtask(taskUuid: String, subtaskId: String) =
        mutateSingleSubtask(taskUuid, subtaskId) { item, now -> item.copy(deletedAt = now, updatedAt = now) }

    suspend fun setTaskSubtasks(taskUuid: String, subtasks: List<AgendaSubtask>) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        val now = nowMs()
        agendaDao.upsertTask(
            current.copy(
                subtasksJson = encodeSubtaskListDiff(current.subtasksJson, subtasks, now),
                updatedAt = now,
            )
        )
        onMutated()
    }

    suspend fun reorderTaskSubtasks(taskUuid: String, orderedSubtaskIds: List<String>) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        val existingRaw = AgendaSubtaskCodec.decodeRaw(current.subtasksJson)
        val active = existingRaw.filter { it.deletedAt == null }
        val tombstones = existingRaw.filter { it.deletedAt != null }
        val reordered = AgendaSubtaskCodec.reorderByIds(active, orderedSubtaskIds)
        if (reordered == active) return
        agendaDao.upsertTask(
            current.copy(
                subtasksJson = AgendaSubtaskCodec.encode(reordered + tombstones),
                updatedAt = nowMs(),
            )
        )
        onMutated()
    }

    suspend fun setTaskSubtaskDueDate(taskUuid: String, subtaskId: String, dueDateIso: String?) {
        val cleanDate = dueDateIso?.trim()?.takeIf { it.isNotEmpty() }
        mutateSingleSubtask(taskUuid, subtaskId) { item, now ->
            if (item.dueDateIso == cleanDate) null else item.copy(dueDateIso = cleanDate, updatedAt = now)
        }
    }

    suspend fun linkNoteToSubtask(taskUuid: String, subtaskId: String, noteUuid: String?) {
        val cleanNoteUuid = noteUuid?.trim()?.takeIf { it.isNotEmpty() }
        mutateSingleSubtask(taskUuid, subtaskId) { item, now ->
            if (item.linkedNoteUuid == cleanNoteUuid) null else item.copy(linkedNoteUuid = cleanNoteUuid, updatedAt = now)
        }
    }

    suspend fun linkAttachmentToSubtask(
        taskUuid: String,
        subtaskId: String,
        storedName: String?,
        label: String? = null,
    ) {
        val cleanName = storedName?.trim()?.takeIf { it.isNotEmpty() }
        val cleanLabel = if (cleanName != null) label?.trim()?.takeIf { it.isNotEmpty() } else null
        mutateSingleSubtask(taskUuid, subtaskId) { item, now ->
            if (item.linkedAttachmentName == cleanName && item.linkedAttachmentLabel == cleanLabel) null
            else item.copy(linkedAttachmentName = cleanName, linkedAttachmentLabel = cleanLabel, updatedAt = now)
        }
    }

    suspend fun linkEventToSubtask(
        taskUuid: String,
        subtaskId: String,
        calendarId: String?,
        eventId: String?,
        fallbackTitle: String? = null,
    ) {
        val cleanEventId = eventId?.trim()?.takeIf { it.isNotEmpty() }
        val cleanCalendarId = if (cleanEventId != null) calendarId?.trim()?.takeIf { it.isNotEmpty() } else null
        val cleanTitle = if (cleanEventId != null) fallbackTitle?.trim()?.takeIf { it.isNotEmpty() } else null
        mutateSingleSubtask(taskUuid, subtaskId) { item, now ->
            if (item.linkedEventCalendarId == cleanCalendarId &&
                item.linkedEventId == cleanEventId &&
                item.linkedEventTitle == cleanTitle
            ) null else item.copy(
                linkedEventCalendarId = cleanCalendarId,
                linkedEventId = cleanEventId,
                linkedEventTitle = cleanTitle,
                updatedAt = now,
            )
        }
    }

    suspend fun linkTaskToSubtask(
        taskUuid: String,
        subtaskId: String,
        targetTaskUuid: String?,
        fallbackTitle: String? = null,
    ) {
        val cleanTargetUuid = targetTaskUuid?.trim()?.takeIf { it.isNotEmpty() && it != taskUuid }
        val cleanTitle = if (cleanTargetUuid != null) fallbackTitle?.trim()?.takeIf { it.isNotEmpty() } else null
        mutateSingleSubtask(taskUuid, subtaskId) { item, now ->
            if (item.linkedTaskUuid == cleanTargetUuid && item.linkedTaskTitle == cleanTitle) null
            else item.copy(linkedTaskUuid = cleanTargetUuid, linkedTaskTitle = cleanTitle, updatedAt = now)
        }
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
        val nextBoardStatus = when {
            nextDone -> AgendaBoardStatus.DONE.wire
            AgendaBoardStatus.fromWire(current.boardStatus) == AgendaBoardStatus.DONE || current.boardStatus == null ->
                AgendaBoardStatus.TODO.wire
            else -> current.boardStatus
        }
        agendaDao.upsertTask(
            current.copy(
                done = nextDone,
                boardStatus = nextBoardStatus,
                dateIso = null,
                weekIso = null,
                dueDateIso = current.dueDateIso ?: current.dateIso,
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

    suspend fun linkEventToTask(taskUuid: String, calendarId: String?, eventId: String?) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        val cleanEventId = eventId?.trim()?.takeIf { it.isNotEmpty() }
        val cleanCalendarId = if (cleanEventId != null) calendarId?.trim()?.takeIf { it.isNotEmpty() } else null
        if (current.linkedEventCalendarId == cleanCalendarId && current.linkedEventId == cleanEventId) return
        agendaDao.upsertTask(
            current.copy(
                linkedEventCalendarId = cleanCalendarId,
                linkedEventId = cleanEventId,
                updatedAt = nowMs(),
            )
        )
        onMutated()
    }

    suspend fun linkTaskToTask(taskUuid: String, targetTaskUuid: String?) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        val cleanTargetUuid = targetTaskUuid?.trim()?.takeIf { it.isNotEmpty() && it != taskUuid }
        if (current.linkedTaskUuid == cleanTargetUuid) return
        agendaDao.upsertTask(current.copy(linkedTaskUuid = cleanTargetUuid, updatedAt = nowMs()))
        onMutated()
    }

    suspend fun deleteTask(taskUuid: String) {
        val current = agendaDao.taskByUuid(taskUuid) ?: return
        val now = nowMs()
        agendaDao.upsertTask(current.copy(deletedAt = now, updatedAt = now))
        onMutated()
    }

    suspend fun rolloverPreviousWeek(spaceIds: List<Long>, currentWeekStart: AgendaDate): Int = 0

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

    private class AgendaRawTables(
        val templates: List<AgendaMagnetTemplateEntity>,
        val instances: List<AgendaMagnetInstanceEntity>,
        val weekMetas: List<AgendaWeekMetaEntity>,
        val pinnedNotes: List<AgendaPinnedNoteEntity>,
        val dayNotes: List<AgendaPinnedNoteEntity>,
        val calendarEvents: List<AgendaCalendarEventCacheEntity>,
        val eventNoteLinks: List<AgendaEventNoteLinkEntity>,
        val allCalendarEvents: List<AgendaCalendarEventCacheEntity> = emptyList(),
        val allActiveTasks: List<AgendaTaskEntity> = emptyList(),
    )
}
