package com.melanoxy.noteelus.ui.screens.agenda

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.melanoxy.noteelus.data.agenda.AgendaCalendarEventView
import com.melanoxy.noteelus.data.agenda.AgendaCalendarSyncService
import com.melanoxy.noteelus.data.agenda.AgendaCalendarSyncStatus
import com.melanoxy.noteelus.data.agenda.AgendaDate
import com.melanoxy.noteelus.data.agenda.AgendaDesktopViewMode
import com.melanoxy.noteelus.data.agenda.AgendaGoogleTasksSyncService
import com.melanoxy.noteelus.data.agenda.AgendaMagnetInstanceView
import com.melanoxy.noteelus.data.agenda.AgendaMobileMode
import com.melanoxy.noteelus.data.agenda.AgendaPreferences
import com.melanoxy.noteelus.data.agenda.AgendaReminderService
import com.melanoxy.noteelus.data.agenda.AgendaRepository
import com.melanoxy.noteelus.data.agenda.AgendaResolvedAttachmentInfo
import com.melanoxy.noteelus.data.agenda.AgendaResolvedEventInfo
import com.melanoxy.noteelus.data.agenda.AgendaResolvedTaskInfo
import com.melanoxy.noteelus.data.agenda.AgendaTaskView
import com.melanoxy.noteelus.data.agenda.AgendaWeekSnapshot
import com.melanoxy.noteelus.data.agenda.CalendarAccountState
import com.melanoxy.noteelus.data.agenda.CalendarAuth
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.isLanSpace
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.semantic.buildAgendaPickerContextQuery
import com.melanoxy.noteelus.data.services.FileOpener
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.NoteFiles
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.data.vault.uuidPartOf
import com.melanoxy.noteelus.notee.format.StoredAttachment
import com.melanoxy.noteelus.notee.format.embed
import com.melanoxy.noteelus.utils.platformIsDesktop
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.compose.currentKoinScope

@Composable
fun AgendaScreen(
    mobileMode: AgendaMobileMode,
    onMobileModeChange: (AgendaMobileMode) -> Unit,
    onOpenNote: (Long) -> Unit,
    onOpenCalendarSettings: () -> Unit,
    onClose: () -> Unit,
    defaultAccent: AccentColor,
    modifier: Modifier = Modifier,
    repository: AgendaRepository = currentKoinScope().get(),
    preferences: AgendaPreferences = currentKoinScope().get(),
    calendarSync: AgendaCalendarSyncService = currentKoinScope().get(),
    calendarAuth: CalendarAuth? = currentKoinScope().getOrNull(),
    tasksSync: AgendaGoogleTasksSyncService? = currentKoinScope().getOrNull(),
    reminderService: AgendaReminderService? = currentKoinScope().getOrNull(),
    noteRepository: NoteRepository = currentKoinScope().get(),
    fileStorage: FileStorageManager? = currentKoinScope().getOrNull(),
    fileOpener: FileOpener? = currentKoinScope().getOrNull(),
    noteFiles: NoteFiles? = currentKoinScope().getOrNull(),
    vault: ContainerVault? = currentKoinScope().getOrNull(),
    isDesktop: Boolean = platformIsDesktop(),
    onSnapshotChanged: (AgendaWeekSnapshot) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val today = remember { AgendaDate.today() }
    var weekStart by remember { mutableStateOf(today.weekStartMonday()) }
    var selectedDateIso by remember { mutableStateOf(today.toIso()) }

    val spaces by remember(noteRepository) { noteRepository.spacesFlow }.collectAsState(emptyList())
    val activeSpaceId by remember(noteRepository) { noteRepository.activeSpaceIdFlow }.collectAsState()
    val desktopViewMode by preferences.desktopViewModeFlow.collectAsState()
    val stripOpen by preferences.stripOpenFlow.collectAsState()
    val boardHeightDp by preferences.boardHeightDpFlow.collectAsState()
    val syncStatus by calendarSync.syncState.collectAsState()
    val tasksNeedsReconnectEmails by (tasksSync?.needsReconnectEmails ?: MutableStateFlow(emptySet())).collectAsState()
    val calAccounts by (calendarAuth?.accounts ?: MutableStateFlow(emptyMap())).collectAsState()
    val calendarsByAccount by calendarSync.calendarsByAccount.collectAsState()
    val selectionRevision by preferences.selectedCalendarsRevisionFlow.collectAsState()
    val defaultGoogleRemindersEnabled by preferences.googleRemindersEnabledFlow.collectAsState()
    val appRemindersEnabled by preferences.appRemindersEnabledFlow.collectAsState()
    val defaultItemRemindersEnabled = defaultGoogleRemindersEnabled || appRemindersEnabled
    val pendingReminderNav by remember(reminderService) {
        reminderService?.pendingNavigation ?: MutableStateFlow(null)
    }.collectAsState()

    val liveSpaces = remember(spaces) { spaces.filterNot { it.isLanSpace } }
    val activeSpace = remember(liveSpaces, activeSpaceId) {
        liveSpaces.firstOrNull { it.id == activeSpaceId } ?: liveSpaces.firstOrNull()
    }
    val homeSpace = remember(liveSpaces) {
        liveSpaces.firstOrNull { it.driveAccountEmail.isNullOrBlank() } ?: liveSpaces.minByOrNull { it.id }
    }
    val allSpaceIds = remember(liveSpaces) { liveSpaces.map { it.id } }
    val primarySpaceId = homeSpace?.id ?: -1L
    val createNoteSpaceId = activeSpace?.id ?: primarySpaceId

    val connectedCalendarEmails = remember(calAccounts) {
        calAccounts.values
            .filterIsInstance<CalendarAccountState.Connected>()
            .map { it.email.lowercase() }
            .sorted()
    }
    val isCalendarConnected = connectedCalendarEmails.isNotEmpty()
    val writableCalendars = remember(calendarsByAccount, calAccounts, selectionRevision) {
        buildList {
            calAccounts.values.filterIsInstance<CalendarAccountState.Connected>().forEach { acc ->
                val selectedIds = preferences.selectedCalendarIds(acc.email)
                calendarsByAccount[acc.email.lowercase()].orEmpty()
                    .filter { it.writable && (selectedIds == null || it.id in selectedIds) }
                    .forEach { cal ->
                        add(
                            AgendaWritableCalendarOption(
                                accountEmail = acc.email,
                                calendarId = cal.id,
                                label = cal.summary,
                                colorHex = cal.colorHex,
                            )
                        )
                    }
            }
        }
    }

    LaunchedEffect(allSpaceIds, primarySpaceId, weekStart) {
        if (primarySpaceId > 0L) {
            repository.ensureDefaultTemplates(primarySpaceId)
            repository.cleanupDuplicateDefaultTemplates(allSpaceIds, primarySpaceId)
            repository.cleanupDuplicateTasks(allSpaceIds)
        }
        for (sid in allSpaceIds) {
            repository.ensureRecurringMagnetsForWeek(sid, weekStart)
        }
    }

    LaunchedEffect(connectedCalendarEmails, allSpaceIds, weekStart) {
        if (connectedCalendarEmails.isNotEmpty() && liveSpaces.isNotEmpty()) {
            calendarSync.syncForSpaces(liveSpaces, weekStart.plusDays(3))
        }
    }

    LaunchedEffect(connectedCalendarEmails, allSpaceIds) {
        if (connectedCalendarEmails.isNotEmpty() && liveSpaces.isNotEmpty()) {
            tasksSync?.syncForSpaces(liveSpaces)
        }
    }

    val snapshot by remember(repository, allSpaceIds, primarySpaceId, weekStart, today) {
        repository.observeWeekSnapshot(allSpaceIds, primarySpaceId, weekStart, today)
    }.collectAsState(
        initial = com.melanoxy.noteelus.data.agenda.AgendaWeekSnapshot(
            weekStart = weekStart,
            weekIso = weekStart.isoWeekKey(),
            templates = emptyList(),
            magnetInstancesByDay = emptyMap(),
            dayTasksByDay = emptyMap(),
            weeklyTasks = emptyList(),
            rolloverOpenTasks = emptyList(),
            rolloverDismissed = false,
            weeklyGoal = "",
            pinnedNotes = emptyList(),
            eventsByDay = emptyMap(),
        )
    )

    LaunchedEffect(snapshot) {
        onSnapshotChanged(snapshot)
    }

    val linkableNotes by remember(repository, allSpaceIds) {
        repository.observeLinkableNotes(allSpaceIds)
    }.collectAsState(emptyList())
    val linkableAttachments by remember(repository, allSpaceIds) {
        repository.observeLinkableAttachments(allSpaceIds)
    }.collectAsState(emptyList())
    val linkableEvents by remember(repository, allSpaceIds) {
        repository.observeLinkableEvents(allSpaceIds)
    }.collectAsState(emptyList())
    val linkableTasks by remember(repository, allSpaceIds) {
        repository.observeLinkableTasks(allSpaceIds)
    }.collectAsState(emptyList())
    val openAgendaAttachment: (AgendaResolvedAttachmentInfo) -> Unit = { attachment ->
        scope.launch {
            val containerUuid = attachment.containerUuid
            val targetPath = if (attachment.isSealed) {
                if (vault != null && containerUuid != null && vault.isOpen(containerUuid)) {
                    val uuid = uuidPartOf(attachment.storedName)
                    if (uuid != null && uuid in vault.sealedFilesHere(containerUuid)) {
                        vault.shownPathOf(containerUuid, attachment.storedName)
                    } else null
                } else null
            } else {
                fileStorage?.let { store ->
                    val candidate = "${store.getStoragePath()}/${attachment.storedName}"
                    if (runCatching { store.fileExists(candidate) }.getOrDefault(false)) candidate else null
                }
            }
            val opened = if (targetPath != null && fileOpener != null) {
                runCatching { fileOpener.open(targetPath) }.isSuccess
            } else {
                false
            }
            if (!opened) {
                attachment.hostNotes.firstOrNull { it.noteId != null }?.noteId?.let(onOpenNote)
            }
        }
    }
    val spacesTree by remember(noteRepository) { noteRepository.getSpacesTreeFlow() }.collectAsState(initial = null)
    val noteDestinations = remember(spacesTree, liveSpaces) {
        buildList<AgendaNoteDestination> {
            spacesTree?.spaces
                .orEmpty()
                .filterNot { it.space.isLanSpace }
                .forEach { branch ->
                    val sid = branch.space.id
                    branch.tree.folders.forEach { fb ->
                        add(
                            AgendaNoteDestination.ExistingPlace(
                                spaceId = sid,
                                place = NotePlace.Folder(fb.folder.id),
                                label = fb.folder.name,
                            ),
                        )
                    }
                    branch.tree.containers
                        .filterNot { it.isLocked }
                        .forEach { cb ->
                            cb.folders.forEach { fb ->
                                add(
                                    AgendaNoteDestination.ExistingPlace(
                                        spaceId = sid,
                                        place = NotePlace.Folder(fb.folder.id),
                                        label = fb.folder.name,
                                        parentContainerName = cb.container.name,
                                    ),
                                )
                            }
                            add(
                                AgendaNoteDestination.ExistingPlace(
                                    spaceId = sid,
                                    place = NotePlace.Container(cb.container.id),
                                    label = cb.container.name,
                                ),
                            )
                        }
                    if (branch.tree.folders.none { it.folder.name.equals("Agenda", ignoreCase = true) }) {
                        add(AgendaNoteDestination.CreateAgendaFolder(spaceId = sid))
                    }
                }
        }
    }

    suspend fun resolveOrCreatePlace(destination: AgendaNoteDestination): NotePlace = when (destination) {
        is AgendaNoteDestination.ExistingPlace -> destination.place
        is AgendaNoteDestination.CreateAgendaFolder -> {
            val folderId = noteRepository.createFolder(FolderEntity(name = "Agenda", spaceId = destination.spaceId))
            NotePlace.Folder(folderId)
        }
    }

    suspend fun createAndBindAgendaNote(
        title: String,
        destination: AgendaNoteDestination,
        targetDateIso: String?,
    ) {
        val resolvedPlace = resolveOrCreatePlace(destination)
        preferences.setLastNoteDestination(destination.spaceId, resolvedPlace)
        val noteId = noteRepository.createNewNote(resolvedPlace)
        if (noteId > 0L) {
            if (title.isNotBlank()) noteRepository.renameNote(noteId, title)
            val createdUuid = noteRepository.getNoteById(noteId).first()?.uuid
            if (createdUuid != null) {
                if (targetDateIso != null) {
                    repository.attachNoteToDay(destination.spaceId, targetDateIso, createdUuid)
                } else {
                    repository.pinNote(destination.spaceId, createdUuid)
                }
            }
            onOpenNote(noteId)
        }
    }

    suspend fun createAgendaNoteForTask(
        title: String,
        destination: AgendaNoteDestination,
        openCreatedNote: Boolean = true,
        linkAction: suspend (String) -> Unit = {},
    ): String? {
        val resolvedPlace = resolveOrCreatePlace(destination)
        preferences.setLastNoteDestination(destination.spaceId, resolvedPlace)
        val noteId = noteRepository.createNewNote(resolvedPlace)
        if (noteId <= 0L) return null
        if (title.isNotBlank()) noteRepository.renameNote(noteId, title)
        val createdUuid = noteRepository.getNoteById(noteId).first()?.uuid
        if (createdUuid != null) {
            linkAction(createdUuid)
        }
        if (openCreatedNote) {
            onOpenNote(noteId)
        }
        return createdUuid
    }

    suspend fun importAgendaAttachment(
        file: AgendaPickedLocalFile,
        target: AgendaAttachmentImportTarget,
    ): Pair<String, String>? {
        val (noteId, draftPlace) = when (target) {
            is AgendaAttachmentImportTarget.ExistingNote -> target.note.noteId to null
            is AgendaAttachmentImportTarget.NewNote -> {
                val resolvedPlace = resolveOrCreatePlace(target.destination)
                preferences.setLastNoteDestination(target.destination.spaceId, resolvedPlace)
                val createdId = noteRepository.createNewNote(resolvedPlace)
                if (createdId <= 0L) return null
                val finalTitle = target.title.trim().ifBlank { file.name.substringBeforeLast('.', file.name) }
                if (finalTitle.isNotBlank()) noteRepository.renameNote(createdId, finalTitle)
                createdId to resolvedPlace
            }
        }
        val pf = file.platformFile
        val ext = file.extension
        val stored = if (noteFiles != null) {
            val batch = noteFiles.batch(noteId = noteId, draftPlace = draftPlace, openText = null)
            val streamSize = if (pf != null && pf.supportsStreams()) runCatching { pf.getSize() }.getOrNull() else null
            if (pf != null && streamSize != null && streamSize >= 16L * 1024L * 1024L) {
                batch.storeStream(file.name, ext, streamSize, pf::getStream)
            } else {
                val bytes = file.fallbackBytes ?: pf?.readBytes() ?: return null
                batch.store(file.name, ext, bytes)
            }
        } else {
            val bytes = file.fallbackBytes ?: pf?.readBytes() ?: return null
            val filePath = fileStorage?.saveFile(fileName = file.name, data = bytes) ?: return null
            val storedName = filePath.substringAfterLast('/').substringAfterLast('\\')
            StoredAttachment(storedName = storedName, originalName = file.name)
        }
        noteRepository.appendOrPrependNoteContent(noteId, stored.embed, prepend = false)
        return stored.storedName to file.name
    }

    fun findTaskViewByUuid(taskUuid: String): AgendaTaskView? =
        (snapshot.boardTodoTasks +
            snapshot.boardWaitingTasks +
            snapshot.boardDoneTasks +
            snapshot.boardExpiredTasks +
            snapshot.boardArchivedTasks +
            snapshot.weeklyTasks +
            snapshot.rolloverOpenTasks +
            snapshot.dayTasksByDay.values.flatten())
            .firstOrNull { it.task.uuid == taskUuid }

    // Modal state
    var showEventDialog by remember { mutableStateOf(false) }
    var eventInitialDateIso by remember { mutableStateOf(selectedDateIso) }
    var eventInitialStartHour by remember { mutableStateOf(9) }
    var editingEventView by remember { mutableStateOf<AgendaCalendarEventView?>(null) }
    var promotingMagnet by remember { mutableStateOf<AgendaMagnetInstanceView?>(null) }
    var pendingLinkEventTarget by remember { mutableStateOf<Triple<String, String?, String>?>(null) }

    var showDayTaskDialogForDate by remember { mutableStateOf<String?>(null) }
    var showWeeklyTaskDialog by remember { mutableStateOf(false) }
    var addBoardTaskStatus by remember { mutableStateOf<AgendaBoardStatus?>(null) }
    var editingBoardTask by remember { mutableStateOf<AgendaTaskView?>(null) }
    var editingDayTask by remember { mutableStateOf<AgendaTaskView?>(null) }
    var editingMagnetDetail by remember { mutableStateOf<AgendaMagnetInstanceView?>(null) }
    var showWeeklyGoalDialog by remember { mutableStateOf(false) }
    var showMagnetManager by remember { mutableStateOf(false) }
    var showPinNotePicker by remember { mutableStateOf(false) }
    var attachingNoteForDateIso by remember { mutableStateOf<String?>(null) }
    var linkingTaskUuid by remember { mutableStateOf<String?>(null) }
    var linkingSubtaskTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    var focusNonce by remember { mutableStateOf(0L) }
    var calendarFocusTarget by remember { mutableStateOf<AgendaCalendarFocusTarget?>(null) }
    LaunchedEffect(calendarFocusTarget?.nonce) {
        val active = calendarFocusTarget ?: return@LaunchedEffect
        delay(2600L)
        if (calendarFocusTarget?.nonce == active.nonce) {
            calendarFocusTarget = null
        }
    }

    fun triggerCalendarFocus(
        date: AgendaDate? = null,
        eventId: String? = null,
        calendarId: String? = null,
        taskUuid: String? = null,
        subtaskId: String? = null,
        boardTaskUuid: String? = null,
    ) {
        if (date != null) {
            weekStart = date.weekStartMonday()
            selectedDateIso = date.toIso()
            if (!isDesktop && mobileMode != AgendaMobileMode.Day) {
                onMobileModeChange(AgendaMobileMode.Day)
            }
        } else if (boardTaskUuid != null) {
            if (!stripOpen) {
                preferences.setStripOpen(true)
            }
            if (!isDesktop && mobileMode != AgendaMobileMode.Week) {
                onMobileModeChange(AgendaMobileMode.Week)
            }
        }
        focusNonce += 1L
        calendarFocusTarget = AgendaCalendarFocusTarget(
            dateIso = date?.toIso(),
            eventId = eventId,
            calendarId = calendarId,
            taskUuid = taskUuid,
            subtaskId = subtaskId,
            boardTaskUuid = boardTaskUuid,
            nonce = focusNonce,
        )
    }

    LaunchedEffect(pendingReminderNav?.id) {
        val req = pendingReminderNav ?: return@LaunchedEffect
        val targetDate = AgendaDate.parse(req.dateIso)
        triggerCalendarFocus(
            date = targetDate,
            eventId = req.eventId,
            calendarId = req.calendarId,
            taskUuid = req.taskUuid,
            subtaskId = req.subtaskId,
        )
        reminderService?.consumeNavigation(req.id)
    }

    fun openTaskEditor(tv: AgendaTaskView) {
        if (tv.task.boardStatus != null || tv.task.dateIso == null) {
            editingBoardTask = tv
        } else {
            editingDayTask = tv
        }
    }

    val openLinkedEvent: (AgendaResolvedEventInfo) -> Unit = { ev ->
        val targetDate = AgendaDate.parse(ev.dateIso)
            ?: ev.startEpochMs.takeIf { it > 0L }?.let { ms ->
                if (ev.allDay) AgendaDate.fromEpochDay(ms / 86_400_000L)
                else AgendaDate.fromEpochMillisToLocalDateTime(ms).date
            }
        if (targetDate != null) {
            triggerCalendarFocus(
                date = targetDate,
                eventId = ev.eventId,
                calendarId = ev.calendarId.takeIf { it.isNotBlank() },
            )
        }
    }
    val editLinkedEvent: (AgendaResolvedEventInfo) -> Unit = { ev ->
        val entity = ev.eventEntity
            ?: linkableEvents.firstOrNull {
                it.eventId == ev.eventId && (ev.calendarId.isBlank() || it.calendarId == ev.calendarId)
            }?.eventEntity
        if (entity != null) {
            val resolvedDateIso = ev.dateIso.ifBlank {
                if (entity.allDay) AgendaDate.fromEpochDay(entity.startEpochMs / 86_400_000L).toIso()
                else AgendaDate.fromEpochMillisToLocalDateTime(entity.startEpochMs).date.toIso()
            }
            promotingMagnet = null
            pendingLinkEventTarget = null
            editingEventView = AgendaCalendarEventView(
                event = entity,
                linkedNoteId = ev.linkedNoteId,
                linkedNoteTitle = ev.linkedNoteTitle,
                linkedNoteUuid = ev.linkedNoteUuid,
                linkedNoteIcon = ev.linkedNoteIcon,
            )
            eventInitialDateIso = resolvedDateIso.ifBlank { selectedDateIso }
            showEventDialog = true
        }
    }
    val openLinkedTask: (AgendaResolvedTaskInfo) -> Unit = { linkedT ->
        val foundView = findTaskViewByUuid(linkedT.taskUuid)
        val directDateStr = foundView?.task?.dueDateIso
            ?: foundView?.task?.dateIso
            ?: linkedT.dueDateIso
            ?: linkedT.dateIso
        val firstScheduledSub = if (directDateStr == null) {
            foundView?.scheduledSubtasks?.firstOrNull { !it.subtask.done }
                ?: foundView?.scheduledSubtasks?.firstOrNull()
        } else {
            null
        }
        val targetDate = (directDateStr ?: firstScheduledSub?.subtask?.dueDateIso)?.let(AgendaDate::parse)
        if (targetDate != null) {
            triggerCalendarFocus(
                date = targetDate,
                taskUuid = linkedT.taskUuid,
                subtaskId = firstScheduledSub?.subtask?.id,
            )
        } else {
            triggerCalendarFocus(boardTaskUuid = linkedT.taskUuid)
        }
    }
    val editLinkedTask: (AgendaResolvedTaskInfo) -> Unit = { linkedT ->
        val foundView = findTaskViewByUuid(linkedT.taskUuid)
        if (foundView != null) {
            openTaskEditor(foundView)
        } else {
            scope.launch {
                val entity = repository.getTaskEntityByUuid(linkedT.taskUuid) ?: return@launch
                openTaskEditor(AgendaTaskView(task = entity, linkedNoteId = null, linkedNoteTitle = null))
            }
        }
    }

    val callbacks = remember(
        weekStart,
        primarySpaceId,
        activeSpace,
        allSpaceIds,
        liveSpaces,
        isDesktop,
        mobileMode,
        onMobileModeChange,
    ) {
        AgendaUiCallbacks(
            onClose = onClose,
            onShiftWeek = { delta ->
                val next = weekStart.plusDays(delta * 7)
                weekStart = next
                selectedDateIso = if (today in next.weekDays()) today.toIso() else next.toIso()
            },
            onResetToday = {
                weekStart = today.weekStartMonday()
                selectedDateIso = today.toIso()
            },
            onJumpToDate = { target ->
                triggerCalendarFocus(date = target)
            },
            onSelectDay = { iso -> selectedDateIso = iso },
            onSetDesktopViewMode = preferences::setDesktopViewMode,
            onToggleStripOpen = { preferences.setStripOpen(!stripOpen) },
            onSyncCalendar = {
                scope.launch {
                    calendarSync.syncForSpaces(liveSpaces, weekStart.plusDays(3), forceFullRefresh = true)
                    tasksSync?.syncForSpaces(liveSpaces)
                }
            },
            onReconnectGoogleTasks = {
                val targetEmail = tasksNeedsReconnectEmails.firstOrNull() ?: connectedCalendarEmails.firstOrNull()
                if (targetEmail != null && calendarAuth != null) {
                    scope.launch {
                        if (calendarAuth.connect(targetEmail)) {
                            tasksSync?.clearNeedsReconnect(targetEmail)
                            calendarSync.syncForSpaces(liveSpaces, weekStart.plusDays(3), forceFullRefresh = true)
                            tasksSync?.syncForSpaces(liveSpaces)
                        }
                    }
                } else {
                    onOpenCalendarSettings()
                }
            },
            onOpenCalendarSettings = onOpenCalendarSettings,
            onOpenNewEvent = { dateIso ->
                editingEventView = null
                promotingMagnet = null
                eventInitialDateIso = dateIso
                eventInitialStartHour = 9
                showEventDialog = true
            },
            onOpenNewEventAt = { dateIso, startHour ->
                editingEventView = null
                promotingMagnet = null
                eventInitialDateIso = dateIso
                eventInitialStartHour = startHour
                showEventDialog = true
            },
            onEditEvent = { ev ->
                editingEventView = ev
                promotingMagnet = null
                eventInitialDateIso = AgendaDate.fromEpochMillisToLocalDateTime(ev.event.startEpochMs).date.toIso()
                showEventDialog = true
            },
            onOpenAddDayTask = { dateIso -> showDayTaskDialogForDate = dateIso },
            onOpenAddWeeklyTask = { showWeeklyTaskDialog = true },
            onToggleTaskDone = { uuid -> scope.launch { repository.toggleTaskDone(uuid) } },
            onToggleTaskPriority = { uuid -> scope.launch { repository.toggleTaskPriority(uuid) } },
            onLinkNoteToTask = { uuid -> linkingTaskUuid = uuid },
            onUnlinkNoteFromTask = { uuid -> scope.launch { repository.linkNoteToTask(uuid, null) } },
            onDeleteTask = { uuid -> scope.launch { repository.deleteTask(uuid) } },
            onPlaceMagnet = { tmplUuid, dateIso ->
                if (primarySpaceId > 0L) {
                    scope.launch { repository.placeMagnet(primarySpaceId, tmplUuid, dateIso) }
                }
            },
            onToggleMagnetDone = { uuid -> scope.launch { repository.toggleMagnetDone(uuid) } },
            onEditMagnetDetail = { inst -> editingMagnetDetail = inst },
            onToggleMagnetRepeat = { inst ->
                scope.launch {
                    repository.setMagnetWeeklyRecurrence(inst.instance.uuid, inst.instance.recurrenceMask == 0)
                }
            },
            onPromoteMagnetToEvent = { inst ->
                editingEventView = null
                promotingMagnet = inst
                eventInitialDateIso = inst.instance.dateIso
                showEventDialog = true
            },
            onDeleteMagnetInstance = { uuid -> scope.launch { repository.deleteMagnetInstance(uuid) } },
            onOpenMagnetManager = { showMagnetManager = true },
            onEditWeeklyGoal = { showWeeklyGoalDialog = true },
            onRolloverPreviousWeek = {
                scope.launch { repository.rolloverPreviousWeek(allSpaceIds, weekStart) }
            },
            onDismissRollover = {
                scope.launch { repository.dismissRollover(allSpaceIds, weekStart.isoWeekKey()) }
            },
            onOpenPinNotePicker = { showPinNotePicker = true },
            onUnpinNote = { uuid -> scope.launch { repository.unpinNote(uuid) } },
            onOpenAttachDayNote = { dateIso -> attachingNoteForDateIso = dateIso },
            onDetachDayNote = { uuid -> scope.launch { repository.unpinNote(uuid) } },
            onOpenNote = onOpenNote,
            onQuickAddBoardTask = { title, status ->
                if (primarySpaceId > 0L) {
                    scope.launch {
                        repository.addBoardTask(
                            spaceId = primarySpaceId,
                            title = title,
                            status = status,
                            remindersEnabled = defaultItemRemindersEnabled,
                        )
                    }
                }
            },
            onOpenAddBoardTask = { status -> addBoardTaskStatus = status },
            onEditBoardTask = { taskView -> openTaskEditor(taskView) },
            onMoveBoardTaskStatus = { uuid, status ->
                scope.launch { repository.setBoardTaskStatus(uuid, status) }
            },
            onSetTaskDueDate = { uuid, dueDateIso ->
                scope.launch { repository.setTaskDueDate(uuid, dueDateIso) }
            },
            onArchiveAllDoneTasks = {
                scope.launch { repository.archiveAllDoneBoardTasks(allSpaceIds) }
            },
            onToggleBoardSubtask = { taskUuid, subtaskId ->
                scope.launch { repository.toggleTaskSubtask(taskUuid, subtaskId) }
            },
            onAddBoardSubtask = { taskUuid, title ->
                scope.launch { repository.addTaskSubtask(taskUuid, title) }
            },
            onRenameBoardSubtask = { taskUuid, subtaskId, newTitle ->
                scope.launch { repository.renameTaskSubtask(taskUuid, subtaskId, newTitle) }
            },
            onDeleteBoardSubtask = { taskUuid, subtaskId ->
                scope.launch { repository.deleteTaskSubtask(taskUuid, subtaskId) }
            },
            onReorderBoardSubtasks = { taskUuid, orderedSubtaskIds ->
                scope.launch { repository.reorderTaskSubtasks(taskUuid, orderedSubtaskIds) }
            },
            onSetSubtaskDueDate = { taskUuid, subtaskId, dueDateIso ->
                scope.launch { repository.setTaskSubtaskDueDate(taskUuid, subtaskId, dueDateIso) }
            },
            onLinkNoteToSubtask = { taskUuid, subtaskId ->
                linkingSubtaskTarget = taskUuid to subtaskId
            },
            onUnlinkNoteFromSubtask = { taskUuid, subtaskId ->
                scope.launch { repository.linkNoteToSubtask(taskUuid, subtaskId, null) }
            },
            onUnlinkAttachmentFromTask = { taskUuid ->
                scope.launch { repository.linkAttachmentToTask(taskUuid, null) }
            },
            onUnlinkAttachmentFromSubtask = { taskUuid, subtaskId ->
                scope.launch { repository.linkAttachmentToSubtask(taskUuid, subtaskId, null) }
            },
            onUnlinkEventFromTask = { taskUuid ->
                scope.launch { repository.linkEventToTask(taskUuid, null, null) }
            },
            onUnlinkTaskFromTask = { taskUuid ->
                scope.launch { repository.linkTaskToTask(taskUuid, null) }
            },
            onUnlinkEventFromSubtask = { taskUuid, subtaskId ->
                scope.launch { repository.linkEventToSubtask(taskUuid, subtaskId, null, null) }
            },
            onUnlinkTaskFromSubtask = { taskUuid, subtaskId ->
                scope.launch { repository.linkTaskToSubtask(taskUuid, subtaskId, null) }
            },
            onOpenAttachment = openAgendaAttachment,
            onOpenLinkedEvent = openLinkedEvent,
            onEditLinkedEvent = editLinkedEvent,
            onOpenLinkedTask = openLinkedTask,
            onEditLinkedTask = editLinkedTask,
            onFocusTaskInCalendar = { taskUuid, dateIso, subtaskId ->
                AgendaDate.parse(dateIso)?.let { date ->
                    triggerCalendarFocus(date = date, taskUuid = taskUuid, subtaskId = subtaskId)
                }
            },
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (isDesktop) {
            AgendaDesktopContent(
                snapshot = snapshot,
                today = today,
                selectedDateIso = selectedDateIso,
                viewMode = desktopViewMode,
                stripOpen = stripOpen,
                spaces = liveSpaces,
                activeSpace = activeSpace,
                defaultAccent = defaultAccent,
                syncStatus = syncStatus,
                isCalendarConnected = isCalendarConnected,
                callbacks = callbacks,
                focusTarget = calendarFocusTarget,
                tasksNeedsReconnect = tasksNeedsReconnectEmails.isNotEmpty(),
                boardHeightDp = boardHeightDp,
                onBoardHeightChange = preferences::setBoardHeightDp,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            AgendaMobileContent(
                snapshot = snapshot,
                today = today,
                selectedDateIso = selectedDateIso,
                mobileMode = mobileMode,
                onMobileModeChange = onMobileModeChange,
                spaces = liveSpaces,
                activeSpace = activeSpace,
                defaultAccent = defaultAccent,
                callbacks = callbacks,
                focusTarget = calendarFocusTarget,
                tasksNeedsReconnect = tasksNeedsReconnectEmails.isNotEmpty(),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    val dialogTargetSpace = activeSpace ?: homeSpace
    showDayTaskDialogForDate?.let { targetDateIso ->
        AgendaTaskDialog(
            defaultRemindersEnabled = defaultItemRemindersEnabled,
            linkableNotes = linkableNotes,
            linkableAttachments = linkableAttachments,
            linkableEvents = linkableEvents,
            linkableTasks = linkableTasks,
            spaces = liveSpaces,
            destinations = noteDestinations,
            initialSpaceId = createNoteSpaceId,
            lastSpaceId = preferences.lastNoteSpaceId(),
            lastPlace = preferences.lastNotePlace(),
            defaultAccent = defaultAccent,
            onOpenNote = onOpenNote,
            onOpenAttachment = openAgendaAttachment,
            onOpenEvent = openLinkedEvent,
            onEditEvent = editLinkedEvent,
            onOpenTask = openLinkedTask,
            onEditTask = editLinkedTask,
            onCreateNoteForSubtask = { noteTitle, destination ->
                createAgendaNoteForTask(noteTitle, destination, openCreatedNote = false)
            },
            onImportAttachmentForSubtask = { file, target -> importAgendaAttachment(file, target) },
            onDismiss = { showDayTaskDialogForDate = null },
            onSave = { title, priority, subtasks, remindersEnabled ->
                showDayTaskDialogForDate = null
                if (primarySpaceId > 0L) {
                    scope.launch {
                        repository.addDayTask(
                            spaceId = primarySpaceId,
                            dateIso = targetDateIso,
                            title = title,
                            priority = priority,
                            subtasks = subtasks,
                            remindersEnabled = remindersEnabled,
                        )
                    }
                }
            },
        )
    }

    editingDayTask?.let { tv ->
        AgendaTaskDialog(
            isEdit = true,
            initialTitle = tv.task.title,
            initialPriority = tv.task.priority,
            initialSubtasks = tv.subtasks,
            initialRemindersEnabled = tv.task.remindersEnabled,
            defaultRemindersEnabled = defaultItemRemindersEnabled,
            linkableNotes = linkableNotes,
            linkableAttachments = linkableAttachments,
            linkableEvents = linkableEvents,
            linkableTasks = linkableTasks,
            spaces = liveSpaces,
            destinations = noteDestinations,
            initialSpaceId = createNoteSpaceId,
            lastSpaceId = preferences.lastNoteSpaceId(),
            lastPlace = preferences.lastNotePlace(),
            defaultAccent = defaultAccent,
            onOpenNote = onOpenNote,
            onOpenAttachment = openAgendaAttachment,
            onOpenEvent = openLinkedEvent,
            onEditEvent = editLinkedEvent,
            onOpenTask = openLinkedTask,
            onEditTask = editLinkedTask,
            onCreateNoteForSubtask = { noteTitle, destination ->
                createAgendaNoteForTask(noteTitle, destination, openCreatedNote = false)
            },
            onImportAttachmentForSubtask = { file, target -> importAgendaAttachment(file, target) },
            onDismiss = { editingDayTask = null },
            onSave = { title, priority, subtasks, remindersEnabled ->
                editingDayTask = null
                scope.launch {
                    repository.updateDayTask(
                        taskUuid = tv.task.uuid,
                        title = title,
                        priority = priority,
                        subtasks = subtasks,
                        remindersEnabled = remindersEnabled,
                    )
                }
            },
        )
    }

    if (showWeeklyTaskDialog) {
        AgendaTaskDialog(
            defaultRemindersEnabled = defaultItemRemindersEnabled,
            linkableNotes = linkableNotes,
            linkableAttachments = linkableAttachments,
            linkableEvents = linkableEvents,
            linkableTasks = linkableTasks,
            spaces = liveSpaces,
            destinations = noteDestinations,
            initialSpaceId = createNoteSpaceId,
            lastSpaceId = preferences.lastNoteSpaceId(),
            lastPlace = preferences.lastNotePlace(),
            defaultAccent = defaultAccent,
            onOpenNote = onOpenNote,
            onOpenAttachment = openAgendaAttachment,
            onOpenEvent = openLinkedEvent,
            onEditEvent = editLinkedEvent,
            onOpenTask = openLinkedTask,
            onEditTask = editLinkedTask,
            onCreateNoteForSubtask = { noteTitle, destination ->
                createAgendaNoteForTask(noteTitle, destination, openCreatedNote = false)
            },
            onImportAttachmentForSubtask = { file, target -> importAgendaAttachment(file, target) },
            onDismiss = { showWeeklyTaskDialog = false },
            onSave = { title, _, subtasks, remindersEnabled ->
                showWeeklyTaskDialog = false
                if (primarySpaceId > 0L) {
                    scope.launch {
                        repository.addWeeklyTask(
                            spaceId = primarySpaceId,
                            weekIso = weekStart.isoWeekKey(),
                            title = title,
                            subtasks = subtasks,
                            remindersEnabled = remindersEnabled,
                        )
                    }
                }
            },
        )
    }

    addBoardTaskStatus?.let { initialStatus ->
        AgendaBoardTaskDialog(
            isEdit = false,
            today = today,
            weekDays = weekStart.weekDays(),
            initialStatus = initialStatus,
            defaultRemindersEnabled = defaultItemRemindersEnabled,
            linkableNotes = linkableNotes,
            linkableAttachments = linkableAttachments,
            linkableEvents = linkableEvents,
            linkableTasks = linkableTasks,
            spaces = liveSpaces,
            destinations = noteDestinations,
            initialSpaceId = createNoteSpaceId,
            lastSpaceId = preferences.lastNoteSpaceId(),
            lastPlace = preferences.lastNotePlace(),
            defaultAccent = defaultAccent,
            onOpenNote = onOpenNote,
            onOpenAttachment = openAgendaAttachment,
            onOpenEvent = openLinkedEvent,
            onEditEvent = editLinkedEvent,
            onOpenTask = openLinkedTask,
            onEditTask = editLinkedTask,
            onCreateNoteForSubtask = { noteTitle, destination ->
                createAgendaNoteForTask(noteTitle, destination, openCreatedNote = false)
            },
            onImportAttachmentForSubtask = { file, target -> importAgendaAttachment(file, target) },
            onDismiss = { addBoardTaskStatus = null },
            onSave = { title, priority, status, dueDateIso, subtasks, remindersEnabled ->
                addBoardTaskStatus = null
                if (primarySpaceId > 0L) {
                    scope.launch {
                        repository.addBoardTask(
                            spaceId = primarySpaceId,
                            title = title,
                            status = status,
                            priority = priority,
                            dueDateIso = dueDateIso,
                            subtasks = subtasks,
                            remindersEnabled = remindersEnabled,
                        )
                    }
                }
            },
        )
    }

    editingBoardTask?.let { tv ->
        val task = tv.task
        val initialStatus = AgendaBoardStatus.fromWire(task.boardStatus)
            ?: if (task.done) AgendaBoardStatus.DONE else AgendaBoardStatus.TODO
        AgendaBoardTaskDialog(
            isEdit = true,
            today = today,
            weekDays = weekStart.weekDays(),
            initialTitle = task.title,
            initialPriority = task.priority,
            initialStatus = initialStatus,
            initialDueDateIso = task.dueDateIso,
            initialSubtasks = tv.subtasks,
            initialRemindersEnabled = task.remindersEnabled,
            defaultRemindersEnabled = defaultItemRemindersEnabled,
            linkableNotes = linkableNotes,
            linkableAttachments = linkableAttachments,
            linkableEvents = linkableEvents,
            linkableTasks = linkableTasks,
            excludeTaskUuid = task.uuid,
            spaces = liveSpaces,
            destinations = noteDestinations,
            initialSpaceId = createNoteSpaceId,
            lastSpaceId = preferences.lastNoteSpaceId(),
            lastPlace = preferences.lastNotePlace(),
            defaultAccent = defaultAccent,
            onOpenNote = onOpenNote,
            onOpenAttachment = openAgendaAttachment,
            onOpenEvent = openLinkedEvent,
            onEditEvent = editLinkedEvent,
            onOpenTask = openLinkedTask,
            onEditTask = editLinkedTask,
            onCreateNoteForSubtask = { noteTitle, destination ->
                createAgendaNoteForTask(noteTitle, destination, openCreatedNote = false)
            },
            onImportAttachmentForSubtask = { file, target -> importAgendaAttachment(file, target) },
            onDismiss = { editingBoardTask = null },
            onSave = { title, priority, status, dueDateIso, subtasks, remindersEnabled ->
                editingBoardTask = null
                scope.launch {
                    repository.updateBoardTask(
                        taskUuid = task.uuid,
                        title = title,
                        priority = priority,
                        status = status,
                        dueDateIso = dueDateIso,
                        subtasks = subtasks,
                        remindersEnabled = remindersEnabled,
                    )
                }
            },
        )
    }

    if (showEventDialog && dialogTargetSpace != null) {
        val promotedTitle = promotingMagnet?.let { m ->
            val base = m.template?.label ?: "Magnet"
            if (m.instance.detail.isNotBlank()) "$base (${m.instance.detail})" else base
        } ?: pendingLinkEventTarget?.third.orEmpty()
        AgendaEventDialog(
            weekDays = weekStart.weekDays(),
            initialDateIso = eventInitialDateIso,
            existingEvent = editingEventView?.event,
            initialTitle = promotedTitle,
            initialNoteUuid = editingEventView?.linkedNoteUuid,
            initialStartHour = eventInitialStartHour,
            linkableNotes = linkableNotes,
            writableCalendars = writableCalendars,
            spaces = liveSpaces,
            defaultAccent = defaultAccent,
            defaultGoogleRemindersEnabled = defaultItemRemindersEnabled,
            onDismiss = {
                showEventDialog = false
                editingEventView = null
                promotingMagnet = null
                pendingLinkEventTarget = null
            },
            onOpenNote = { noteId ->
                showEventDialog = false
                editingEventView = null
                promotingMagnet = null
                pendingLinkEventTarget = null
                onOpenNote(noteId)
            },
            onSave = { draft, linkedNoteUuid, selectedCalendar ->
                val targetSpace = editingEventView?.event?.spaceId?.let { sid ->
                    liveSpaces.firstOrNull { it.id == sid }
                } ?: dialogTargetSpace
                val existing = editingEventView?.event
                val promoted = promotingMagnet
                val pendingLink = pendingLinkEventTarget
                showEventDialog = false
                editingEventView = null
                promotingMagnet = null
                pendingLinkEventTarget = null
                scope.launch {
                    val saved = calendarSync.createOrUpdateEvent(
                        space = targetSpace,
                        existingEvent = existing,
                        draft = draft,
                        calendarIdOverride = selectedCalendar?.calendarId,
                        accountEmailOverride = selectedCalendar?.accountEmail,
                    )
                    if (linkedNoteUuid != null) {
                        repository.linkNoteToCalendarEvent(targetSpace.id, saved.calendarId, saved.eventId, linkedNoteUuid)
                    } else if (existing != null) {
                        repository.linkNoteToCalendarEvent(targetSpace.id, saved.calendarId, saved.eventId, null)
                    }
                    if (promoted != null) {
                        repository.markMagnetPromoted(promoted.instance.uuid, saved.eventId)
                    }
                    if (pendingLink != null) {
                        val (targetTaskUuid, targetSubId, _) = pendingLink
                        if (targetSubId != null) {
                            repository.linkEventToSubtask(
                                taskUuid = targetTaskUuid,
                                subtaskId = targetSubId,
                                calendarId = saved.calendarId,
                                eventId = saved.eventId,
                                fallbackTitle = draft.title,
                            )
                        } else {
                            repository.linkEventToTask(
                                taskUuid = targetTaskUuid,
                                calendarId = saved.calendarId,
                                eventId = saved.eventId,
                            )
                        }
                    }
                }
            },
            onDelete = editingEventView?.let { ev ->
                {
                    showEventDialog = false
                    editingEventView = null
                    scope.launch { calendarSync.deleteEvent(ev.event) }
                }
            },
        )
    }

    editingMagnetDetail?.let { inst ->
        AgendaDetailDialog(
            initialDetail = inst.instance.detail,
            onDismiss = { editingMagnetDetail = null },
            onSave = { detail ->
                editingMagnetDetail = null
                scope.launch { repository.updateMagnetDetail(inst.instance.uuid, detail) }
            },
        )
    }

    if (showWeeklyGoalDialog) {
        AgendaWeeklyGoalDialog(
            initialGoal = snapshot.weeklyGoal,
            onDismiss = { showWeeklyGoalDialog = false },
            onSave = { goal ->
                showWeeklyGoalDialog = false
                if (primarySpaceId > 0L) {
                    scope.launch { repository.updateWeeklyGoal(primarySpaceId, weekStart.isoWeekKey(), goal) }
                }
            },
        )
    }

    if (showMagnetManager) {
        AgendaMagnetManagerDialog(
            templates = snapshot.templates,
            onDismiss = { showMagnetManager = false },
            onCreate = { label, iconKey, color, mask ->
                showMagnetManager = false
                if (primarySpaceId > 0L) {
                    scope.launch { repository.createMagnetTemplate(primarySpaceId, label, iconKey, color, mask) }
                }
            },
            onUpdate = { uuid, label, iconKey, color, mask ->
                showMagnetManager = false
                scope.launch { repository.updateMagnetTemplate(uuid, label, iconKey, color, mask) }
            },
            onDelete = { uuid ->
                scope.launch { repository.deleteMagnetTemplate(uuid) }
            },
        )
    }

    if (showPinNotePicker) {
        AgendaNotePickerDialog(
            notes = linkableNotes,
            spaces = liveSpaces,
            destinations = noteDestinations,
            initialSpaceId = createNoteSpaceId,
            lastSpaceId = preferences.lastNoteSpaceId(),
            lastPlace = preferences.lastNotePlace(),
            defaultAccent = defaultAccent,
            contextQuery = buildAgendaPickerContextQuery(primaryText = snapshot.weeklyGoal),
            onDismiss = { showPinNotePicker = false },
            onPick = { note ->
                showPinNotePicker = false
                scope.launch { repository.pinNote(note.spaceId, note.noteUuid) }
            },
            onCreateNewNote = { initialTitle, destination ->
                showPinNotePicker = false
                scope.launch { createAndBindAgendaNote(initialTitle, destination, targetDateIso = null) }
            },
        )
    }

    attachingNoteForDateIso?.let { targetDateIso ->
        val dayParts = snapshot.eventsByDay[targetDateIso].orEmpty().take(3).map { it.event.title } +
            snapshot.dayTasksByDay[targetDateIso].orEmpty().take(3).map { it.task.title }
        AgendaNotePickerDialog(
            notes = linkableNotes,
            spaces = liveSpaces,
            destinations = noteDestinations,
            initialSpaceId = createNoteSpaceId,
            lastSpaceId = preferences.lastNoteSpaceId(),
            lastPlace = preferences.lastNotePlace(),
            defaultAccent = defaultAccent,
            contextQuery = buildAgendaPickerContextQuery(
                primaryText = dayParts.firstOrNull(),
                extraParts = dayParts.drop(1),
            ),
            onDismiss = { attachingNoteForDateIso = null },
            onPick = { note ->
                attachingNoteForDateIso = null
                scope.launch { repository.attachNoteToDay(note.spaceId, targetDateIso, note.noteUuid) }
            },
            onCreateNewNote = { initialTitle, destination ->
                attachingNoteForDateIso = null
                scope.launch { createAndBindAgendaNote(initialTitle, destination, targetDateIso = targetDateIso) }
            },
        )
    }

    linkingTaskUuid?.let { taskUuid ->
        val taskView = findTaskViewByUuid(taskUuid)
        AgendaNotePickerDialog(
            notes = linkableNotes,
            attachments = linkableAttachments,
            events = linkableEvents,
            tasks = linkableTasks,
            excludeTaskUuid = taskUuid,
            spaces = liveSpaces,
            destinations = noteDestinations,
            initialSpaceId = createNoteSpaceId,
            lastSpaceId = preferences.lastNoteSpaceId(),
            lastPlace = preferences.lastNotePlace(),
            preferredHostNoteUuid = taskView?.task?.linkedNoteUuid,
            defaultAccent = defaultAccent,
            contextQuery = buildAgendaPickerContextQuery(
                primaryText = taskView?.task?.title,
                extraParts = taskView?.subtasks?.take(3)?.map { it.title }.orEmpty(),
            ),
            onDismiss = { linkingTaskUuid = null },
            onPick = { note ->
                linkingTaskUuid = null
                scope.launch { repository.linkNoteToTask(taskUuid, note.noteUuid) }
            },
            onPickAttachment = { att ->
                linkingTaskUuid = null
                scope.launch { repository.linkAttachmentToTask(taskUuid, att.storedName) }
            },
            onPickEvent = { ev ->
                linkingTaskUuid = null
                scope.launch { repository.linkEventToTask(taskUuid, ev.calendarId, ev.eventId) }
            },
            onPickTask = { targetTask ->
                linkingTaskUuid = null
                scope.launch { repository.linkTaskToTask(taskUuid, targetTask.uuid) }
            },
            onImportAttachment = { file, target ->
                linkingTaskUuid = null
                scope.launch {
                    val imported = importAgendaAttachment(file, target)
                    if (imported != null) {
                        repository.linkAttachmentToTask(taskUuid, imported.first)
                    }
                }
            },
            onCreateNewNote = { initialTitle, destination ->
                linkingTaskUuid = null
                scope.launch {
                    createAgendaNoteForTask(initialTitle, destination) { createdUuid ->
                        repository.linkNoteToTask(taskUuid, createdUuid)
                    }
                }
            },
            onCreateEvent = { initialQuery ->
                val defaultTitle = initialQuery.ifBlank { taskView?.task?.title.orEmpty() }
                val targetIso = taskView?.task?.dueDateIso ?: taskView?.task?.dateIso ?: selectedDateIso
                linkingTaskUuid = null
                editingEventView = null
                promotingMagnet = null
                pendingLinkEventTarget = Triple(taskUuid, null, defaultTitle)
                eventInitialDateIso = targetIso
                eventInitialStartHour = 9
                showEventDialog = true
            },
        )
    }

    linkingSubtaskTarget?.let { (taskUuid, subtaskId) ->
        val parentView = findTaskViewByUuid(taskUuid)
        val currentSub = parentView?.subtasks?.firstOrNull { it.id == subtaskId }
        val preferredHostUuid = currentSub?.linkedNoteUuid ?: parentView?.task?.linkedNoteUuid
        AgendaNotePickerDialog(
            notes = linkableNotes,
            attachments = linkableAttachments,
            events = linkableEvents,
            tasks = linkableTasks,
            excludeTaskUuid = taskUuid,
            spaces = liveSpaces,
            destinations = noteDestinations,
            initialSpaceId = createNoteSpaceId,
            lastSpaceId = preferences.lastNoteSpaceId(),
            lastPlace = preferences.lastNotePlace(),
            preferredHostNoteUuid = preferredHostUuid,
            defaultAccent = defaultAccent,
            contextQuery = buildAgendaPickerContextQuery(
                primaryText = currentSub?.title,
                secondaryText = parentView?.task?.title,
            ),
            onDismiss = { linkingSubtaskTarget = null },
            onPick = { note ->
                linkingSubtaskTarget = null
                scope.launch { repository.linkNoteToSubtask(taskUuid, subtaskId, note.noteUuid) }
            },
            onPickAttachment = { att ->
                linkingSubtaskTarget = null
                scope.launch { repository.linkAttachmentToSubtask(taskUuid, subtaskId, att.storedName, att.displayName) }
            },
            onPickEvent = { ev ->
                linkingSubtaskTarget = null
                scope.launch {
                    repository.linkEventToSubtask(taskUuid, subtaskId, ev.calendarId, ev.eventId, ev.title)
                }
            },
            onPickTask = { targetTask ->
                linkingSubtaskTarget = null
                scope.launch {
                    repository.linkTaskToSubtask(taskUuid, subtaskId, targetTask.uuid, targetTask.title)
                }
            },
            onImportAttachment = { file, target ->
                linkingSubtaskTarget = null
                scope.launch {
                    val imported = importAgendaAttachment(file, target)
                    if (imported != null) {
                        repository.linkAttachmentToSubtask(taskUuid, subtaskId, imported.first, imported.second)
                    }
                }
            },
            onCreateNewNote = { initialTitle, destination ->
                linkingSubtaskTarget = null
                scope.launch {
                    createAgendaNoteForTask(initialTitle, destination) { createdUuid ->
                        repository.linkNoteToSubtask(taskUuid, subtaskId, createdUuid)
                    }
                }
            },
            onCreateEvent = { initialQuery ->
                val defaultTitle = initialQuery.ifBlank { currentSub?.title.orEmpty() }
                val targetIso = currentSub?.dueDateIso
                    ?: parentView?.task?.dueDateIso
                    ?: parentView?.task?.dateIso
                    ?: selectedDateIso
                linkingSubtaskTarget = null
                editingEventView = null
                promotingMagnet = null
                pendingLinkEventTarget = Triple(taskUuid, subtaskId, defaultTitle)
                eventInitialDateIso = targetIso
                eventInitialStartHour = 9
                showEventDialog = true
            },
        )
    }
}
